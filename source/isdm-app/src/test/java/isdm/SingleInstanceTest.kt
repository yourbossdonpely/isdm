package isdm

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import isdm.app.AppConfig
import isdm.app.AppContext
import isdm.capture.CapturedVideoTracker
import isdm.app.IAppInstance
import isdm.integration.BrowserIntegration
import java.io.File
import java.lang.reflect.Proxy
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Single-instance handling. The integration port is the lock: whoever binds it is ISDM, a second
 * launch hands its arguments over and exits, and a port held by something else is a hard failure
 * rather than a silently half-started app.
 */
class SingleInstanceTest {

    private lateinit var dir: File
    private val shown = AtomicInteger()
    private val strays = mutableListOf<ServerSocket>()

    @BeforeEach
    fun setup() {
        dir = Files.createTempDirectory("xdm-single-instance").toFile()
        AppContext.configDir = dir.absolutePath
        AppContext.config = AppConfig(dir.absolutePath)
        AppContext.videoTracker = CapturedVideoTracker()
        // /show raises the window and then falls through to the usual /sync reply, so the app
        // facade has to be there; count how often it is asked to show itself.
        AppContext.app = Proxy.newProxyInstance(
            IAppInstance::class.java.classLoader, arrayOf(IAppInstance::class.java)
        ) { _, method, _ ->
            if (method.name == "showAppWindow") shown.incrementAndGet()
            null
        } as IAppInstance
    }

    @AfterEach
    fun tearDown() {
        releaseAcquiredPort()
        strays.forEach { runCatching { it.close() } }
        dir.deleteRecursively()
    }

    // BrowserIntegration is an object, so the socket a test acquires has to be given back before
    // the next one runs.
    private fun releaseAcquiredPort() {
        val field = BrowserIntegration::class.java.getDeclaredField("serverSocket").apply { isAccessible = true }
        (field.get(BrowserIntegration) as ServerSocket?)?.let { runCatching { it.close() } }
        field.set(BrowserIntegration, null)
    }

    private fun freePort(): Int = ServerSocket(0).use { it.localPort }

    /** A listener that is not ISDM: it accepts and hangs up without answering. */
    private fun rudeListener(port: Int): ServerSocket =
        ServerSocket().apply {
            bind(InetSocketAddress("127.0.0.1", port))
            strays.add(this)
            Thread {
                while (!isClosed) {
                    runCatching { accept().close() }
                }
            }.apply { isDaemon = true }.start()
        }

    @Test
    fun freePortIsAcquiredAndHeld() {
        val port = freePort()
        assertEquals(BrowserIntegration.Acquired.Primary, BrowserIntegration.acquire(emptyArray(), port))

        // Holding it means holding it: nothing else can bind while we are primary.
        val second = runCatching { ServerSocket().apply { bind(InetSocketAddress("127.0.0.1", port)) } }
        second.getOrNull()?.close()
        assertTrue(second.isFailure, "the port should still be held by the primary instance")
    }

    @Test
    fun secondLaunchHandsOverAndIsToldToExit() {
        val port = freePort()
        assertEquals(BrowserIntegration.Acquired.Primary, BrowserIntegration.acquire(emptyArray(), port))
        BrowserIntegration.serve()

        val outcome = BrowserIntegration.acquire(arrayOf("isdm-app://launch"), port)

        assertEquals(BrowserIntegration.Acquired.AnotherInstance, outcome)
        assertEquals(1, shown.get(), "the running instance should have been asked to show itself")
    }

    @Test
    fun portHeldByAnotherProgramIsReported() {
        val port = freePort()
        rudeListener(port)

        assertEquals(BrowserIntegration.Acquired.PortTaken, BrowserIntegration.acquire(emptyArray(), port))
        assertEquals(0, shown.get(), "nothing should have been asked to show a window")
    }

    /**
     * The instance that answered the probe goes away before the handover request. Without the
     * retry this launch would exit and leave the user with no ISDM at all.
     */
    @Test
    fun instanceThatDiesDuringHandoverLetsThisLaunchTakeOver() {
        val port = freePort()
        val probed = CountDownLatch(1)
        val listener = ServerSocket().apply { bind(InetSocketAddress("127.0.0.1", port)) }
        strays.add(listener)
        Thread {
            runCatching {
                // Answer the /sync probe convincingly, then vanish.
                listener.accept().use { answerLikeXdm(it) }
                listener.close()
                probed.countDown()
            }
        }.apply { isDaemon = true }.start()

        val outcome = BrowserIntegration.acquire(emptyArray(), port)

        assertTrue(probed.await(5, TimeUnit.SECONDS), "the fake instance was never probed")
        assertEquals(BrowserIntegration.Acquired.Primary, outcome)
    }

    private fun answerLikeXdm(socket: Socket) {
        socket.getInputStream().read(ByteArray(4096))
        val body = """{"enabled":true,"fileExts":[],"instanceId":"fake"}"""
        val response = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\n" +
                "Content-Length: ${body.toByteArray(StandardCharsets.UTF_8).size}\r\nConnection: close\r\n\r\n$body"
        socket.getOutputStream().apply {
            write(response.toByteArray(StandardCharsets.UTF_8))
            flush()
        }
    }

    /**
     * A first instance between bind() and serve(): the port is bound, so TCP accepts, but
     * nothing answers until the UI is up. The second launch must wait it out and hand over,
     * not report "another program".
     */
    @Test
    fun startingInstanceThatIsSilentAtFirstIsHandedOverTo() {
        val port = freePort()
        val listener = ServerSocket().apply { bind(InetSocketAddress("127.0.0.1", port)) }
        strays.add(listener)
        Thread {
            runCatching {
                // First probe: accept and stay silent past its read timeout, like the
                // pre-serve() backlog. Later probes are answered like a running ISDM.
                listener.accept().use { Thread.sleep(2200) }
                listener.accept().use { answerLikeXdm(it) }
                listener.accept().use { answerShow(it) }
            }
        }.apply { isDaemon = true }.start()

        assertEquals(BrowserIntegration.Acquired.AnotherInstance, BrowserIntegration.acquire(emptyArray(), port))
    }

    /**
     * Patience for silent ports must not slow down a definitive answer: something that
     * accepts and hangs up (or answers non-ISDM bytes) is foreign, and fails fast.
     */
    @Test
    fun foreignHolderFailsFast() {
        val port = freePort()
        rudeListener(port)

        val start = System.nanoTime()
        val outcome = BrowserIntegration.acquire(emptyArray(), port)
        val elapsedMs = (System.nanoTime() - start) / 1_000_000

        assertEquals(BrowserIntegration.Acquired.PortTaken, outcome)
        assertTrue(elapsedMs < 6000, "a definitive foreign holder must fail fast, took ${elapsedMs}ms")
    }

    /**
     * Patience is bounded: a holder that never answers (a silent foreign listener, not a
     * starting ISDM) is still reported, after the patience window — never hung on forever.
     */
    @Test
    fun silentForeverHolderIsReportedAfterPatience() {
        val port = freePort()
        val listener = ServerSocket().apply { bind(InetSocketAddress("127.0.0.1", port)) }
        strays.add(listener)
        Thread {
            while (!listener.isClosed) {
                runCatching { listener.accept().use { Thread.sleep(10_000) } }
            }
        }.apply { isDaemon = true }.start()

        val start = System.nanoTime()
        val outcome = BrowserIntegration.acquire(emptyArray(), port, silentPatienceMs = 1200)
        val elapsedMs = (System.nanoTime() - start) / 1_000_000

        assertEquals(BrowserIntegration.Acquired.PortTaken, outcome)
        assertTrue(elapsedMs < 8000, "patience must bound the wait, took ${elapsedMs}ms")
    }

    private fun answerShow(socket: Socket) {
        socket.getInputStream().read(ByteArray(4096))
        val body = "{}"
        val response = "HTTP/1.1 200 OK\r\n" +
                "Content-Length: ${body.toByteArray(StandardCharsets.UTF_8).size}\r\nConnection: close\r\n\r\n$body"
        socket.getOutputStream().apply {
            write(response.toByteArray(StandardCharsets.UTF_8))
            flush()
        }
    }
}
