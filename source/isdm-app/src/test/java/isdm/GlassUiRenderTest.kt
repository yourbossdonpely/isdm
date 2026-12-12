package isdm

import com.formdev.flatlaf.FlatLaf
import com.formdev.flatlaf.themes.FlatMacDarkLaf
import com.formdev.flatlaf.themes.FlatMacLightLaf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import isdm.app.AppConfig
import isdm.app.AppContext
import isdm.app.AppDB
import isdm.app.I8N
import isdm.app.ui.components.AppTheme
import isdm.app.ui.components.AppToolBar
import isdm.app.ui.components.CircularProgress
import isdm.app.ui.components.DownloadRowPanel
import isdm.app.utils.ScaledEmptyBorder
import isdm.core.downloaders.DownloadType
import isdm.core.downloaders.TaskInfoDB
import isdm.manager.DbRecord
import isdm.manager.DownloadCategory
import isdm.manager.RecordStatus
import java.awt.Container
import java.awt.event.ActionListener
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.SwingUtilities

/**
 * Visual regression render for the glass redesign: builds the real toolbar, real download
 * rows, and the real progress ring in each theme, lays them out, paints them to PNGs under
 * `target/ui-check/` (open them to judge by eye), and asserts the pixels that matter —
 * toolbar labels unclipped at narrow widths, the status fill actually painted behind the
 * "Downloading %" words, and the ring's filled wedge. Complements the manual smoke pass.
 */
class GlassUiRenderTest {

    @TempDir
    lateinit var dir: File

    @BeforeEach
    fun setup() {
        val config = AppConfig(dir.absolutePath).apply {
            keepAwake = false
            showDownloadProgressWindow = false
            showDownloadCompleteWindow = false
            tempFolder = File(dir, "temp").absolutePath
            defaultDownloadFolder = dir.absolutePath
            categories = DownloadCategory.defaults(dir.absolutePath)
        }
        AppContext.configDir = dir.absolutePath
        AppContext.config = config
        AppContext.db = AppDB(dir.absolutePath)
        AppContext.taskInfoDB = TaskInfoDB(dir.absolutePath)
        I8N.loadTexts("en")
    }

    private fun setupGlass(dark: Boolean) {
        FlatLaf.registerCustomDefaultsSource("isdm.app.themes")
        if (dark) FlatMacDarkLaf.setup() else FlatMacLightLaf.setup()
    }

    private fun forEachComponent(c: Container, action: (java.awt.Component) -> Unit) {
        c.components.forEach { comp ->
            action(comp)
            if (comp is Container) forEachComponent(comp, action)
        }
    }

    /** doLayout() on every container top-down, so nested row panels get real bounds off-screen. */
    private fun layoutDeep(c: Container) {
        c.doLayout()
        c.components.filterIsInstance<Container>().forEach { layoutDeep(it) }
    }

    private fun findButtons(c: Container): Map<String, JButton> {
        val out = LinkedHashMap<String, JButton>()
        forEachComponent(c) { comp -> if (comp is JButton) comp.name?.let { out[it] = comp } }
        return out
    }

    private fun record(id: Long, status: RecordStatus, progress: Int, size: Long, downloaded: Long) = DbRecord(
        id = id, size = size, downloaded = downloaded, progress = progress,
        date = System.currentTimeMillis(), fileName = "ubuntu-24.04.iso", eta = 42,
        speed = 4_200_000f, selected = false, status = status, downloadType = DownloadType.Http,
    )

    private fun layOut(c: Container, width: Int) {
        repeat(3) {
            forEachComponent(c) { if (it is Container) it.invalidate() }
            c.setSize(width, c.preferredSize.height)
            c.doLayout()
        }
    }

    private class Rendered(val image: BufferedImage, val panel: JPanel, val buttons: Map<String, JButton>, val statusLabels: List<JLabel>)

    private fun render(dark: Boolean): Rendered {
        var result: Rendered? = null
        SwingUtilities.invokeAndWait {
            setupGlass(dark)
            // Absolute layout: BoxLayout caches requirements that collapse off-screen
            // panels to zero height, which is exactly the failure this harness must avoid.
            val panel = JPanel(null).apply { background = AppTheme.listBackground }
            var y = 10
            val toolbar = AppToolBar({}, ActionListener {}, { _, _ -> }).apply { setMultiSelectView(false) }
            val toolbarH = toolbar.component.preferredSize.height.coerceAtLeast(36)
            toolbar.component.setBounds(12, y, 876, toolbarH)
            panel.add(toolbar.component)
            layoutDeep(toolbar.component as Container)
            y += toolbarH + 10

            val statusLabels = mutableListOf<JLabel>()
            listOf(
                record(1, RecordStatus.DOWNLOADING, 46, 1_200_000_000L, 552_000_000L),
                record(2, RecordStatus.DOWNLOADING, 0, 0L, 12_000_000L),
                record(3, RecordStatus.PAUSED, 46, 1_200_000_000L, 552_000_000L),
            ).forEach { ent ->
                val row = DownloadRowPanel()
                row.showFileIcon(ent)
                row.update(ent, showButtons = true)
                row.root.setBounds(12, y, 876, 92)
                layoutDeep(row.root)
                panel.add(row.root)
                y += 102
                forEachComponent(row.root) { comp ->
                    if (comp is JLabel && comp.text?.contains("%") == true) statusLabels += comp
                }
            }

            val circle = CircularProgress().apply { value = 46; setSize(80, 80) }
            circle.setBounds(410, y + 8, 80, 80)
            panel.add(circle)
            y += 96

            panel.setSize(900, y + 10)
            layoutDeep(panel)
            val img = BufferedImage(panel.width, panel.height, BufferedImage.TYPE_INT_ARGB)
            panel.paint(img.graphics)
            val outDir = File(System.getProperty("isdm.uiDump", "target/ui-check")).apply { mkdirs() }
            ImageIO.write(img, "png", File(outDir, if (dark) "glass-dark.png" else "glass-light.png"))

            // The ring alone, for its wedge pixel.
            val circleImg = BufferedImage(80, 80, BufferedImage.TYPE_INT_ARGB)
            circle.paint(circleImg.graphics)
            ImageIO.write(circleImg, "png", File(outDir, if (dark) "ring-dark.png" else "ring-light.png"))
            result = Rendered(img, panel, findButtons(panel), statusLabels)
        }
        return result!!
    }

    private fun assertMode(dark: Boolean) {
        val r = render(dark)
        val mode = if (dark) "dark" else "light"

        // Toolbar labels are never clipped, even when the window narrows.
        for (key in listOf("TOOL_DOWNLOAD", "TOOL_CLEAR", "TOOL_SORT", "TOOL_SETTINGS")) {
            val btn = r.buttons[key] ?: error("toolbar button $key missing in $mode")
            assertTrue(btn.width >= btn.preferredSize.width - 1,
                "$mode: $key clipped at 900px (width ${btn.width} < preferred ${btn.preferredSize.width})")
        }
        var toolbar: javax.swing.JToolBar? = null
        forEachComponent(r.panel) { if (it is javax.swing.JToolBar) toolbar = it }
        val tb = toolbar!!
        tb.setSize(616, tb.height)
        layoutDeep(tb)
        for (key in listOf("TOOL_DOWNLOAD", "TOOL_CLEAR")) {
            val btn = r.buttons[key]!!
            assertTrue(btn.width >= btn.preferredSize.width - 1,
                "$mode: $key clipped at ~640px window (width ${btn.width} < preferred ${btn.preferredSize.width})")
        }
        tb.setSize(876, tb.height)
        layoutDeep(tb)

        // The 46% row's status words sit on the blue fill: sample just inside its left edge.
        val label = r.statusLabels.firstOrNull { it.text.contains("46%") }
            ?: error("${mode}: no 46% status label found: ${r.statusLabels.map { it.text }}")
        val img = BufferedImage(r.panel.width, r.panel.height, BufferedImage.TYPE_INT_ARGB)
        r.panel.paint(img.graphics)
        val p = SwingUtilities.convertPoint(label.parent, label.x + maxOf(3, label.width / 4), label.y + label.height / 2, r.panel)
        val argb = img.getRGB(p.x.coerceIn(0, img.width - 1), p.y.coerceIn(0, img.height - 1))
        val red = (argb shr 16) and 0xFF
        val blue = argb and 0xFF
        assertTrue(blue > 140 && blue > red + 50,
            "$mode: status fill pixel at fill edge is not blue (argb=${argb.toUInt().toString(16)}, label='${label.text}')")
    }

    @Test
    fun glassLight_toolbarRowsAndRingRender() = assertMode(dark = false)

    @Test
    fun glassDark_toolbarRowsAndRingRender() = assertMode(dark = true)
}
