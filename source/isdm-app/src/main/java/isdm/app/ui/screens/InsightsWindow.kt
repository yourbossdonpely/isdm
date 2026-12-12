package isdm.app.ui.screens

import isdm.app.ui.components.GlassFrame

import isdm.app.AppContext
import isdm.app.I8N.text
import isdm.app.insights.BigFile
import isdm.app.insights.CategoryShare
import isdm.app.insights.DayBytes
import isdm.app.insights.Insights
import isdm.app.monitor.SystemMonitor
import isdm.app.ui.components.AppTheme
import isdm.app.ui.components.CategoryStyle
import isdm.app.utils.ScaledEmptyBorder
import isdm.app.utils.mainWindowOnScreen
import isdm.app.utils.px
import isdm.app.utils.scaledSize
import isdm.app.utils.windowIconImages
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Dimension
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GridLayout
import java.awt.RenderingHints
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.Icon
import javax.swing.JButton
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JFileChooser
import javax.swing.JScrollPane
import javax.swing.JTable
import javax.swing.ListSelectionModel
import javax.swing.Timer
import javax.swing.UIManager
import javax.swing.table.AbstractTableModel

/**
 * Download Insights: a dense TMOG-style summary dashboard — lifetime stat cards,
 * a live speed graph, per-day volume bars, a category donut and the biggest files.
 * Aggregates come from [Insights] over the stored records; the live graph samples
 * current speeds every second. Opened from the main menu ([SingleWindows] keeps one
 * copy); the poller stops when the window closes.
 */
class InsightsWindow : JFrame() {
    private val totalValue = statValue(AppTheme.accentText)
    private val filesValue = statValue(CategoryStyle.SKY)
    private val finishedValue = statValue(CategoryStyle.EMERALD)
    private val activeValue = statValue(CategoryStyle.VIOLET)
    private val failedValue = statValue(CategoryStyle.RED)
    private val liveGraph = LiveGraph()
    private val liveNow = JLabel().apply {
        font = font.deriveFont(Font.BOLD, 20f.px)
        foreground = AppTheme.accentText
    }
    private val bars = BarChart()
    private val donut = DonutChart()
    private val legend = JPanel().apply { layout = BoxLayout(this, BoxLayout.Y_AXIS) }
    private val bigModel = BigTableModel()
    private val timer = Timer(1000) { refresh(liveOnly = true) }

    init {
        title = text("SM_INSIGHTS_TITLE")
        iconImages = windowIconImages
        defaultCloseOperation = DISPOSE_ON_CLOSE
        // Gold band across the top edge.
        rootPane.border = BorderFactory.createMatteBorder(3.px, 0, 0, 0, AppTheme.accent)

        val body = JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = ScaledEmptyBorder(12, 14, 12, 14)
        }
        body.add(statCards())
        body.add(Box.createVerticalStrut(10.px))
        body.add(livePanel())
        body.add(Box.createVerticalStrut(10.px))
        body.add(JPanel(GridLayout(1, 2, 10.px, 0)).apply {
            add(chartCard(text("SM_PER_DAY"), bars))
            add(chartCard(text("SM_BY_CATEGORY"), JPanel(BorderLayout()).apply {
                add(donut, BorderLayout.CENTER)
                add(legend, BorderLayout.SOUTH)
            }))
        })
        body.add(Box.createVerticalStrut(10.px))
        body.add(chartCard(text("SM_BIGGEST"), JScrollPane(JTable(bigModel).apply {
            setSelectionMode(ListSelectionModel.SINGLE_SELECTION)
            rowHeight = 22.px
            preferredScrollableViewportSize = scaledSize(200, 22 * 6)
        })))
        val btnExport = JButton(text("LBL_EXPORT_CSV")).apply { addActionListener { exportCsv() } }
        val btnClose = JButton(text("LBL_CLOSE")).apply { addActionListener { dispose() } }
        rootPane.defaultButton = btnClose
        contentPane.layout = BorderLayout()
        contentPane.add(JScrollPane(body).apply { border = null }, BorderLayout.CENTER)
        contentPane.add(JPanel(BorderLayout()).apply {
            border = ScaledEmptyBorder(0, 14, 12, 14)
            add(Box.createHorizontalBox().apply {
                add(Box.createHorizontalGlue())
                add(btnExport)
                add(Box.createHorizontalStrut(8.px))
                add(btnClose)
            })
        }, BorderLayout.SOUTH)
        size = scaledSize(880, 680)
        setLocationRelativeTo(mainWindowOnScreen())

        refresh(liveOnly = false)
        timer.start()
        addWindowListener(object : WindowAdapter() {
            override fun windowClosed(e: WindowEvent) {
                timer.stop()
            }
        })
        GlassFrame.installDialog(this)
    }

    private fun statValue(color: Color) = JLabel("–").apply {
        font = font.deriveFont(Font.BOLD, 20f.px)
        foreground = color
    }

    private fun statCard(title: String, value: JLabel, hue: Color) = JPanel(BorderLayout()).apply {
        background = UIManager.getColor("Panel.background")
        border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(UIManager.getColor("Component.borderColor") ?: Color.GRAY),
            ScaledEmptyBorder(10, 12, 10, 12),
        )
        add(JPanel().apply {
            background = hue
            preferredSize = Dimension(3.px, 0)
        }, BorderLayout.WEST)
        add(JPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            isOpaque = false
            add(value.apply { alignmentX = 0f })
            add(JLabel(title.uppercase()).apply {
                font = font.deriveFont(Font.BOLD, 10f.px)
                foreground = AppTheme.listInfoForeground
                alignmentX = 0f
            })
        }, BorderLayout.CENTER)
    }

    private fun statCards() = JPanel(GridLayout(1, 5, 10.px, 0)).apply {
        add(statCard(text("SM_TOTAL_DOWNLOADED"), totalValue, AppTheme.accent))
        add(statCard(text("SM_FILES"), filesValue, CategoryStyle.SKY))
        add(statCard(text("SM_FINISHED"), finishedValue, CategoryStyle.EMERALD))
        add(statCard(text("SM_ACTIVE_NOW"), activeValue, CategoryStyle.VIOLET))
        add(statCard(text("SM_FAILED"), failedValue, CategoryStyle.RED))
    }

    /** Writes the whole history as CSV wherever the user points the file chooser. */
    private fun exportCsv() {
        val chooser = JFileChooser().apply {
            dialogTitle = text("LBL_EXPORT_CSV")
            selectedFile = java.io.File("isdm-insights.csv")
        }
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return
        val target = chooser.selectedFile
        val records = runCatching { AppContext.db.findAll { true } }.getOrDefault(emptyList())
        runCatching { target.writeText(Insights.toCsv(records), Charsets.UTF_8) }
            .onFailure { javax.swing.JOptionPane.showMessageDialog(this, it.message, text("LBL_ERROR"),
                javax.swing.JOptionPane.ERROR_MESSAGE) }
            .onSuccess { javax.swing.JOptionPane.showMessageDialog(this, target.absolutePath, text("LBL_EXPORT_CSV"),
                javax.swing.JOptionPane.INFORMATION_MESSAGE) }
    }

    private fun livePanel() = JPanel(BorderLayout(0, 4.px)).apply {
        border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(UIManager.getColor("Component.borderColor") ?: Color.GRAY),
            ScaledEmptyBorder(10, 12, 10, 12),
        )
        add(JPanel(BorderLayout()).apply {
            isOpaque = false
            add(JLabel(text("SM_LIVE_SPEED").uppercase()).apply {
                font = font.deriveFont(Font.BOLD, 10f.px)
                foreground = AppTheme.listInfoForeground
            }, BorderLayout.WEST)
            add(liveNow, BorderLayout.EAST)
        }, BorderLayout.NORTH)
        liveGraph.preferredSize = scaledSize(200, 110)
        add(liveGraph, BorderLayout.CENTER)
    }

    private fun chartCard(title: String, content: Component) = JPanel(BorderLayout(0, 6.px)).apply {
        border = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(UIManager.getColor("Component.borderColor") ?: Color.GRAY),
            ScaledEmptyBorder(10, 12, 10, 12),
        )
        add(JLabel(title.uppercase()).apply {
            font = font.deriveFont(Font.BOLD, 10f.px)
            foreground = AppTheme.listInfoForeground
        }, BorderLayout.NORTH)
        add(content, BorderLayout.CENTER)
    }

    private fun refresh(liveOnly: Boolean) {
        val records = runCatching { AppContext.db.findAll { true } }.getOrDefault(emptyList())
        val speed = Insights.liveSpeed(records)
        liveGraph.add(speed.toDouble())
        liveNow.text = if (speed > 0) "${SystemMonitor.formatBytes(speed.toLong())}/s" else "–"
        if (liveOnly) return
        val totals = Insights.totals(records)
        totalValue.text = SystemMonitor.formatBytes(totals.bytes)
        filesValue.text = totals.files.toString()
        finishedValue.text = totals.finished.toString()
        activeValue.text = totals.active.toString()
        val failures = Insights.failures(records)
        failedValue.text = (failures.count + failures.batchFiles).toString()
        bars.values = Insights.bytesPerDay(records, 14)
        val shares = Insights.byCategory(records, AppContext.config.categories)
        donut.shares = shares.map { it.bytes to categoryHue(it.categoryId) }
        legend.removeAll()
        shares.take(6).forEach {
            legend.add(JLabel("${it.name} — ${SystemMonitor.formatBytes(it.bytes)} (${it.count})").apply {
                icon = DotIcon(categoryHue(it.categoryId), 10.px)
                border = ScaledEmptyBorder(2, 0, 2, 0)
            })
        }
        legend.revalidate()
        bigModel.rows = Insights.biggest(records)
    }

    private fun categoryHue(id: String?): Color =
        AppContext.config.categories.firstOrNull { it.id == id }?.let { AppTheme.categoryColor(it) }
            ?: AppTheme.tileHue(null)

    private inner class BigTableModel : AbstractTableModel() {
        var rows: List<BigFile> = emptyList()
            set(value) {
                field = value
                fireTableDataChanged()
            }

        private val columns = arrayOf("#", text("PROP_NAME"), text("PROP_SIZE"), text("PROP_DATE"))
        override fun getRowCount() = rows.size
        override fun getColumnCount() = columns.size
        override fun getColumnName(column: Int) = columns[column]
        override fun isCellEditable(rowIndex: Int, columnIndex: Int) = false
        override fun getValueAt(rowIndex: Int, columnIndex: Int): Any {
            val f = rows[rowIndex]
            return when (columnIndex) {
                0 -> rowIndex + 1
                1 -> f.name
                2 -> SystemMonitor.formatBytes(f.bytes)
                else -> SystemMonitor.formatInstant(f.date)
            }
        }
    }

    /** Live line that rescales to its own max, TMOG-meter style, in gold. */
    private inner class LiveGraph : JPanel() {
        private val samples = ArrayDeque<Double>(61)

        fun add(value: Double) {
            samples.addLast(value.coerceAtLeast(0.0))
            while (samples.size > 60) samples.removeFirst()
            repaint()
        }

        override fun paintComponent(g: Graphics) {
            super.paintComponent(g)
            val g2 = g.create() as Graphics2D
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.color = AppTheme.progressTrack
            g2.fillRect(0, 0, width, height)
            if (samples.size < 2) {
                g2.dispose()
                return
            }
            val max = (samples.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
            val gold = AppTheme.goldGlow
            val xs = samples.indices.map { i -> i.toDouble() / 59 * width }
            val ys = samples.map { (height - 2) - it / max * (height - 4) }
            g2.color = Color(gold.red, gold.green, gold.blue, 64)
            g2.fillPolygon(
                (xs + width.toDouble() + 0.0).map { it.toInt() }.toIntArray(),
                (ys + height.toDouble() + height.toDouble()).map { it.toInt() }.toIntArray(),
                samples.size + 2,
            )
            g2.color = gold
            g2.drawPolyline(xs.map { it.toInt() }.toIntArray(), ys.map { it.toInt() }.toIntArray(), samples.size)
            g2.dispose()
        }
    }

    /** Per-day bars cycling the category hues, brightest on the max day. */
    private inner class BarChart : JPanel() {
        var values: List<DayBytes> = emptyList()
            set(value) {
                field = value
                repaint()
            }

        private val hues = listOf(
            CategoryStyle.VIOLET, CategoryStyle.RED, CategoryStyle.SKY,
            CategoryStyle.EMERALD, CategoryStyle.AMBER, CategoryStyle.GOLD,
        )
        private val dayFormat = SimpleDateFormat("EEE d", Locale.getDefault())

        override fun paintComponent(g: Graphics) {
            super.paintComponent(g)
            if (values.isEmpty()) return
            val max = values.maxOf { it.bytes }.coerceAtLeast(1)
            val g2 = g.create() as Graphics2D
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            val n = values.size
            val gap = 6.px
            val bw = ((width - gap * (n + 1)).coerceAtLeast(n) / n.toDouble())
            val labelH = 20.px
            values.forEachIndexed { i, d ->
                val h = ((height - labelH - 8.px) * d.bytes / max.toDouble())
                val x = gap + i * (bw + gap)
                val y = height - labelH - h
                g2.color = hues[i % hues.size]
                g2.fillRoundRect(x.toInt(), y.toInt(), bw.toInt().coerceAtLeast(2), h.toInt().coerceAtLeast(0), 4.px, 4.px)
                if (d.bytes == max && max > 0) {
                    g2.color = AppTheme.listTitle
                    g2.font = g2.font.deriveFont(Font.BOLD, 10f.px)
                    val s = SystemMonitor.formatBytes(d.bytes)
                    g2.drawString(s, (x + bw / 2 - g2.fontMetrics.stringWidth(s) / 2).toInt(), (y - 4.px).toInt().coerceAtLeast(10.px))
                }
                g2.color = AppTheme.listInfoForeground
                g2.font = g2.font.deriveFont(9f.px)
                val s = dayFormat.format(Date(d.dayStartMillis))
                g2.drawString(s, (x + bw / 2 - g2.fontMetrics.stringWidth(s) / 2).toInt(), height - 6.px)
            }
            g2.dispose()
        }

        override fun getPreferredSize(): Dimension = scaledSize(200, 170)
    }

    /** Category donut in theme category colors with the total in the middle. */
    private inner class DonutChart : JPanel() {
        var shares: List<Pair<Long, Color>> = emptyList()
            set(value) {
                field = value
                repaint()
            }

        override fun paintComponent(g: Graphics) {
            super.paintComponent(g)
            val total = shares.sumOf { it.first }
            if (total <= 0) return
            val g2 = g.create() as Graphics2D
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            val side = minOf(width, height) - 16.px
            val x = (width - side) / 2
            val y = (height - side) / 2
            var start = 90
            shares.forEach { (bytes, color) ->
                val sweep = (bytes.toDouble() / total * 360).toInt().coerceAtLeast(1)
                g2.color = color
                g2.fillArc(x, y, side, side, start, -sweep)
                start -= sweep
            }
            g2.color = background
            val hole = (side * 0.62).toInt()
            g2.fillOval(x + (side - hole) / 2, y + (side - hole) / 2, hole, hole)
            g2.color = AppTheme.listTitle
            g2.font = g2.font.deriveFont(Font.BOLD, 14f.px)
            val s = SystemMonitor.formatBytes(total)
            g2.drawString(
                s, (width - g2.fontMetrics.stringWidth(s)) / 2,
                height / 2 + g2.fontMetrics.ascent / 2 - 2.px,
            )
            g2.dispose()
        }

        override fun getPreferredSize(): Dimension = scaledSize(200, 170)
    }

    private class DotIcon(private val color: Color, private val size: Int) : Icon {
        override fun getIconWidth() = size
        override fun getIconHeight() = size
        override fun paintIcon(c: Component?, g: Graphics, x: Int, y: Int) {
            (g.create() as? Graphics2D)?.apply {
                setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                color = this@DotIcon.color
                fillOval(x, y, size, size)
                dispose()
            }
        }
    }
}
