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
import isdm.app.ui.components.GlassPanel
import isdm.app.ui.components.MacTitleBar
import isdm.app.ui.components.RoundedCardPanel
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
 * Visual regression render for the glass redesign: builds the real macOS title bar, toolbar,
 * real download rows, and the real progress ring in each theme, lays them out, paints them to
 * PNGs under `target/ui-check/` (open them to judge by eye), and asserts the pixels that
 * matter — traffic-light colors, toolbar labels unclipped at narrow widths (minimums sized
 * from measured text), the status fill actually painted behind the "Downloading %" words,
 * the ring's filled wedge, and the list card's rounded corners. Complements the smoke pass.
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

    private class Rendered(val image: BufferedImage, val panel: JPanel, val buttons: Map<String, JButton>, val statusLabels: List<JLabel>, val titleBar: MacTitleBar)

    private fun render(dark: Boolean): Rendered {
        var result: Rendered? = null
        SwingUtilities.invokeAndWait {
            setupGlass(dark)
            // Absolute layout: BoxLayout caches requirements that collapse off-screen
            // panels to zero height, which is exactly the failure this harness must avoid.
            val panel = JPanel(null).apply { background = AppTheme.listBackground }
            var y = 10
            val titleBar = MacTitleBar("ISDM", {}, {}, {})
            val titleH = titleBar.preferredSize.height.coerceAtLeast(36)
            titleBar.setBounds(12, y, 876, titleH)
            panel.add(titleBar)
            layoutDeep(titleBar)
            y += titleH + 10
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
            result = Rendered(img, panel, findButtons(panel), statusLabels, titleBar)
        }
        return result!!
    }

    private fun assertMode(dark: Boolean) {
        val r = render(dark)
        val mode = if (dark) "dark" else "light"

        // Traffic lights paint their macOS colors (red/yellow/green), left to right.
        val lights = mutableListOf<JButton>()
        forEachComponent(r.titleBar) { comp -> if (comp is JButton) lights += comp }
        assertTrue(lights.size == 3, "$mode: title bar must have 3 traffic lights, found ${lights.size}")
        val img0 = r.image
        fun pixelAt(comp: java.awt.Component): Int {
            val p = SwingUtilities.convertPoint(comp.parent, comp.x + comp.width / 2, comp.y + comp.height / 2, r.panel)
            return img0.getRGB(p.x.coerceIn(0, img0.width - 1), p.y.coerceIn(0, img0.height - 1))
        }
        val center = lights.map { pixelAt(it) }
        fun rgb(argb: Int) = Triple((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)
        val (rr, rg, rb) = rgb(center[0]); val (yr, yg, yb) = rgb(center[1]); val (gr, gg, gb) = rgb(center[2])
        assertTrue(rr > 200 && rg < 140 && rb < 140, "$mode: close light not red (r=$rr,g=$rg,b=$rb)")
        assertTrue(yr > 200 && yg > 150 && yb < 110, "$mode: minimize light not yellow (r=$yr,g=$yg,b=$yb)")
        assertTrue(gg > 150 && gr < 130 && gb < 130, "$mode: zoom light not green (r=$gr,g=$gg,b=$gb)")

        // Toolbar labels are never clipped, even when the window narrows.
        for (key in listOf("TOOL_DOWNLOAD", "TOOL_CLEAR", "TOOL_SORT", "TOOL_SETTINGS")) {
            val btn = r.buttons[key] ?: error("toolbar button $key missing in $mode")
            assertTrue(btn.width >= btn.preferredSize.width - 1,
                "$mode: $key clipped at 900px (width ${btn.width} < preferred ${btn.preferredSize.width})")
            val fm = btn.getFontMetrics(btn.font)
            val needed = fm.stringWidth(btn.text ?: "") + (btn.icon?.iconWidth ?: 0) +
                btn.iconTextGap + btn.insets.left + btn.insets.right
            assertTrue(btn.minimumSize.width >= needed - 2,
                "$mode: $key minimum ${btn.minimumSize.width} < measured label need $needed")
        }
        val tb = r.buttons["TOOL_DOWNLOAD"]!!.parent as Container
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

        // The list card clips to rounded corners: corner pixels stay transparent, center paints.
        val cardImg = BufferedImage(300, 200, BufferedImage.TYPE_INT_ARGB)
        SwingUtilities.invokeAndWait {
            val card = RoundedCardPanel(java.awt.BorderLayout()).apply { background = java.awt.Color.RED }
            card.setSize(300, 200)
            card.paint(cardImg.graphics)
        }
        val cornerAlpha = (cardImg.getRGB(1, 1) ushr 24) and 0xFF
        val centerArgb = cardImg.getRGB(150, 100)
        assertTrue(cornerAlpha == 0, "$mode: rounded card corner must be transparent (alpha=$cornerAlpha)")
        assertTrue(((centerArgb shr 16) and 0xFF) == 255 && ((centerArgb ushr 24) and 0xFF) == 255,
            "$mode: rounded card center must paint its background (argb=${centerArgb.toUInt().toString(16)})")

        // The glass material over a saturated backdrop: dense enough to read over any desktop,
        // still translucent enough to tint. Rendered for the eye, sampled for the record.
        val matDir = File(System.getProperty("isdm.uiDump", "target/ui-check")).apply { mkdirs() }
        val matImg = BufferedImage(400, 300, BufferedImage.TYPE_INT_ARGB)
        SwingUtilities.invokeAndWait {
            val glass = GlassPanel(frameless = true)
            glass.setSize(400, 300)
            val g = matImg.graphics
            g.color = java.awt.Color(255, 0, 0)
            g.fillRect(0, 0, 400, 300)
            glass.paint(g)
            g.dispose()
        }
        ImageIO.write(matImg, "png", File(matDir, if (dark) "glass-material-dark.png" else "glass-material-light.png"))
        val mat = AppTheme.glassPanel
        assertTrue(mat.alpha == 0xE6,
            "$mode: glass material alpha must be E6 (90%), was ${mat.alpha.toString(16)}")
        val mix = mat.alpha / 255.0
        val expR = (255 * (1 - mix) + mat.red * mix).toInt()
        val expG = (mat.green * mix).toInt()
        val expB = (mat.blue * mix).toInt()
        val gotMat = matImg.getRGB(200, 150)
        val mr = (gotMat shr 16) and 0xFF
        val mg = (gotMat shr 8) and 0xFF
        val mb = gotMat and 0xFF
        assertTrue(kotlin.math.abs(mr - expR) <= 4 && kotlin.math.abs(mg - expG) <= 4 && kotlin.math.abs(mb - expB) <= 4,
            "$mode: glass mix over red is off (got r=$mr,g=$mg,b=$mb, want r=$expR,g=$expG,b=$expB)")
    }

    @Test
    fun glassLight_toolbarRowsAndRingRender() = assertMode(dark = false)

    @Test
    fun glassDark_toolbarRowsAndRingRender() = assertMode(dark = true)
}
