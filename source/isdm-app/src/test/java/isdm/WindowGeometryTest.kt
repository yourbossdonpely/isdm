package isdm

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeFalse
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import isdm.app.AppConfig
import isdm.app.AppContext
import isdm.app.utils.SavedGeometry
import isdm.app.utils.ScreenInfo
import isdm.app.utils.WindowGeometry
import isdm.app.utils.clearedIconified
import isdm.core.util.AtomicIO
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import javax.swing.JFrame

/**
 * Window memory: what is recorded, what survives a restart, and what an old file reads as.
 * Frame tests never show a window (bounds and state apply just as well unshown); pure
 * encode/decode/merge tests run headless too.
 */
class WindowGeometryTest {

    private lateinit var dir: File

    private val screen = ScreenInfo("screen0", Rectangle(0, 0, 1920, 1080), Rectangle(0, 0, 1920, 1040), 1.0)
    private val screens = listOf(screen)

    private fun geometry(
        normal: Rectangle = Rectangle(100, 100, 800, 500),
        maximized: Boolean = false,
        minimized: Boolean = false,
    ) = SavedGeometry(screen.id, Rectangle(screen.bounds), screen.scale, 1f, normal, maximized, minimized)

    @BeforeEach
    fun setup() {
        dir = Files.createTempDirectory("xdm-window-geometry").toFile()
        AppContext.configDir = dir.absolutePath
        AppContext.config = AppConfig(dir.absolutePath)
        WindowGeometry.resetForTest()
    }

    @AfterEach
    fun tearDown() {
        WindowGeometry.resetForTest()
        dir.deleteRecursively()
    }

    private fun roundTrip(map: Map<String, SavedGeometry>): Map<String, SavedGeometry> {
        val bytes = ByteArrayOutputStream().also { WindowGeometry.encode(DataOutputStream(it), map) }.toByteArray()
        return DataInputStream(ByteArrayInputStream(bytes)).use { WindowGeometry.decode(it) }
    }

    @Test
    fun `v2 round trip keeps maximized and minimized`() {
        val map = mapOf("main" to geometry(maximized = true, minimized = true))

        assertEquals(map, roundTrip(map))
    }

    @Test
    fun `v1 file reads with minimized false`() {
        // Hand-built v1 record: every field of v2 except the trailing minimized boolean.
        val bytes = ByteArrayOutputStream().also { out ->
            DataOutputStream(out).apply {
                writeInt(1)
                writeInt(1)
                writeUTF("main")
                writeUTF(screen.id)
                writeInt(0); writeInt(0); writeInt(1920); writeInt(1080)
                writeDouble(1.0)
                writeFloat(1f)
                writeInt(100); writeInt(100); writeInt(800); writeInt(500)
                writeBoolean(true)
            }
        }.toByteArray()
        val map = DataInputStream(ByteArrayInputStream(bytes)).use { WindowGeometry.decode(it) }

        assertEquals(mapOf("main" to geometry(maximized = true, minimized = false)), map)
    }

    @Test
    fun `unknown version reads as empty`() {
        val bytes = ByteArrayOutputStream().also { DataOutputStream(it).writeInt(99) }.toByteArray()
        val map = DataInputStream(ByteArrayInputStream(bytes)).use { WindowGeometry.decode(it) }

        assertTrue(map.isEmpty(), "an unknown version must fall back to defaults, not crash")
    }

    @Test
    fun `damaged sizes are dropped`() {
        val map = mapOf(
            "good" to geometry(),
            "bad" to geometry(normal = Rectangle(0, 0, 0, 0)),
        )

        assertEquals(mapOf("good" to geometry()), roundTrip(map))
    }

    @Test
    fun `iconified capture keeps normal bounds and marks minimized`() {
        val previous = geometry()

        val updated = WindowGeometry.nextRecord(previous, Frame.ICONIFIED, Rectangle(0, 0, 160, 40), screens, 1f)

        assertEquals(previous.normal, updated?.normal)
        assertTrue(updated?.minimized == true)
        assertFalse(updated?.maximized == true)
    }

    @Test
    fun `iconified maximized keeps maximized and marks minimized`() {
        val previous = geometry(maximized = true)

        val updated = WindowGeometry.nextRecord(
            previous, Frame.ICONIFIED or Frame.MAXIMIZED_BOTH, Rectangle(0, 0, 1920, 1040), screens, 1f
        )

        assertEquals(previous.normal, updated?.normal)
        assertTrue(updated?.maximized == true)
        assertTrue(updated?.minimized == true)
    }

    @Test
    fun `normal capture after un-minimize clears minimized`() {
        val previous = geometry(minimized = true)

        val updated = WindowGeometry.nextRecord(previous, Frame.NORMAL, Rectangle(120, 120, 800, 500), screens, 1f)

        assertEquals(Rectangle(120, 120, 800, 500), updated?.normal)
        assertFalse(updated?.minimized == true)
    }

    @Test
    fun `restore applies saved bounds and minimized without showing`() {
        assumeFalse(GraphicsEnvironment.isHeadless())
        // Staged on the real primary screen (whatever this machine has), so placement is the
        // identity and the assert is exact; cross-screen math lives in WindowPlacementTest.
        val target = WindowGeometry.primaryScreenForTest()
        assumeTrue(target != null && target.workArea.width >= 800 && target.workArea.height >= 500)
        target!!
        val normal = Rectangle(
            target.workArea.x + (target.workArea.width - 800) / 2,
            target.workArea.y + (target.workArea.height - 500) / 2,
            800, 500,
        )
        val staged = SavedGeometry(
            target.id, Rectangle(target.bounds), target.scale,
            com.formdev.flatlaf.util.UIScale.getUserScaleFactor(), normal,
            maximized = false, minimized = true,
        )
        AtomicIO.writeTransacted("window-geometry.dat", dir.absolutePath) {
            WindowGeometry.encode(it, mapOf("main" to staged))
        }

        val frame = JFrame()
        try {
            WindowGeometry.restore(frame, "main", 800, 500)

            assertEquals(normal, frame.bounds)
            assertTrue(frame.extendedState and Frame.ICONIFIED != 0, "a minimized quit reopens minimized")
        } finally {
            frame.dispose()
        }
    }

    @Test
    fun `restore applies maximized on the saved screen`() {
        assumeFalse(GraphicsEnvironment.isHeadless())
        AtomicIO.writeTransacted("window-geometry.dat", dir.absolutePath) {
            WindowGeometry.encode(it, mapOf("main" to geometry(maximized = true)))
        }

        val frame = JFrame()
        try {
            WindowGeometry.restore(frame, "main", 800, 500)

            assertTrue(
                frame.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH,
                "a maximized quit reopens maximized"
            )
        } finally {
            frame.dispose()
        }
    }

    @Test
    fun `restore seeds defaults so an immediate maximize is remembered`() {
        assumeFalse(GraphicsEnvironment.isHeadless())

        val frame = JFrame()
        try {
            WindowGeometry.restore(frame, "main", 800, 500)

            // Fresh profile: no file, defaults applied — and a record seeded, so maximizing
            // before any normal capture still has something to build on.
            val seeded = WindowGeometry.peek("main")
            assertNotNull(seeded)
            assertEquals(frame.bounds, seeded?.normal)
            assertFalse(seeded?.maximized == true)
            assertFalse(seeded?.minimized == true)
            // The merge a maximize capture performs on a same-screen record keeps working:
            val previous = geometry(normal = Rectangle(frame.bounds))
            val maximized = WindowGeometry.nextRecord(previous, Frame.MAXIMIZED_BOTH, frame.bounds, screens, 1f)
            assertTrue(maximized?.maximized == true)
            assertEquals(Rectangle(frame.bounds), maximized?.normal)
        } finally {
            frame.dispose()
        }
    }

    @Test
    fun `no record without restore or capture`() {
        assertNull(WindowGeometry.peek("main"))
    }

    @Test
    fun `clearedIconified drops only the minimized bit`() {
        assertEquals(Frame.MAXIMIZED_BOTH, clearedIconified(Frame.ICONIFIED or Frame.MAXIMIZED_BOTH))
        assertEquals(Frame.NORMAL, clearedIconified(Frame.ICONIFIED))
        assertEquals(Frame.NORMAL, clearedIconified(Frame.NORMAL))
    }
}
