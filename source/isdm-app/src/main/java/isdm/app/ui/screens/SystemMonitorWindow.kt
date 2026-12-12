package isdm.app.ui.screens

import isdm.app.ui.components.GlassFrame

import isdm.app.I8N.text
import isdm.app.monitor.ProcessEntry
import isdm.app.monitor.ProcessSampler
import isdm.app.monitor.SystemMonitor
import isdm.app.ui.components.AppTheme
import isdm.app.utils.ScaledEmptyBorder
import isdm.app.utils.mainWindowOnScreen
import isdm.app.utils.px
import isdm.app.utils.scaledSize
import isdm.app.utils.windowIconImages
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Dimension
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GridLayout
import java.awt.RenderingHints
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.BorderFactory
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JList
import javax.swing.JPanel
import javax.swing.JProgressBar
import javax.swing.JScrollPane
import javax.swing.JTabbedPane
import javax.swing.JTable
import javax.swing.ListSelectionModel
import javax.swing.Timer
import javax.swing.UIManager
import javax.swing.table.AbstractTableModel
import javax.swing.table.TableRowSorter

/**
 * System Monitor: processes, memory and performance in one window, refreshed every
 * second from [SystemMonitor] (JDK APIs only). Each page has its own bright accent
 * color ([AppTheme.monitorProcesses] etc.); opened from the main menu ([SingleWindows]
 * keeps one copy); the poller stops when the window closes.
 */
class SystemMonitorWindow : JFrame() {
    private val sampler = ProcessSampler()
    private val procModel = ProcessTableModel()
    private val procTable = JTable(procModel).apply {
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION)
        autoCreateRowSorter = true
        (rowSorter as? TableRowSorter<*>)?.setSortKeys(
            listOf(javax.swing.RowSorter.SortKey(4, javax.swing.SortOrder.DESCENDING)),
        )
    }
    private val procCount = JLabel().apply {
        font = font.deriveFont(Font.BOLD, 12f.px)
        foreground = AppTheme.monitorProcesses
    }
    private val memUsedBar = JProgressBar(0, 1000).apply {
        foreground = AppTheme.monitorMemory
    }
    private val memLabels = LinkedHashMap<String, JLabel>()
    private val memTopHeader = JLabel().apply {
        font = font.deriveFont(Font.BOLD, 12f.px)
        foreground = AppTheme.monitorMemory
    }
    private val topModel = javax.swing.DefaultListModel<String>()
    private val cpuGraph = HistoryGraph(AppTheme.monitorPerformance, AppTheme.progressTrack)
    private val memGraph = HistoryGraph(AppTheme.monitorMemory, AppTheme.progressTrack)
    private val cpuNow = JLabel().apply { foreground = AppTheme.monitorPerformance }
    private val memNow = JLabel().apply { foreground = AppTheme.monitorMemory }
    private val timer = Timer(1000) { refresh() }

    init {
        title = text("SM_TITLE")
        iconImages = windowIconImages
        defaultCloseOperation = DISPOSE_ON_CLOSE
        // Gold band across the top edge.
        rootPane.border = BorderFactory.createMatteBorder(3.px, 0, 0, 0, AppTheme.accent)

        val tabs = JTabbedPane().apply {
            addTab(text("SM_TAB_PROCESSES"), processTab())
            addTab(text("SM_TAB_MEMORY"), memoryTab())
            addTab(text("SM_TAB_PERFORMANCE"), perfTab())
        }
        val btnClose = JButton(text("LBL_CLOSE")).apply { addActionListener { dispose() } }
        rootPane.defaultButton = btnClose
        val footer = JPanel(BorderLayout()).apply {
            border = ScaledEmptyBorder(0, 14, 12, 14)
            add(Box.createHorizontalBox().apply {
                add(Box.createHorizontalGlue())
                add(btnClose)
            })
        }
        contentPane.layout = BorderLayout()
        contentPane.add(tabs, BorderLayout.CENTER)
        contentPane.add(footer, BorderLayout.SOUTH)
        size = scaledSize(760, 520)
        setLocationRelativeTo(mainWindowOnScreen())

        refresh()
        timer.start()
        addWindowListener(object : WindowAdapter() {
            override fun windowClosed(e: WindowEvent) {
                timer.stop()
            }
        })
        GlassFrame.installDialog(this)
    }

    /** Full-width 3px strip in a page's accent color. */
    private fun band(color: Color) = JPanel().apply {
        background = color
        preferredSize = Dimension(0, 3.px)
        maximumSize = Dimension(Int.MAX_VALUE, 3.px)
    }

    private fun processTab(): JPanel {
        val widths = intArrayOf(70, 170, 110, 70, 90, 150, 320)
        widths.forEachIndexed { i, w -> procTable.columnModel.getColumn(i).preferredWidth = w.px }
        return JPanel(BorderLayout()).apply {
            add(band(AppTheme.monitorProcesses), BorderLayout.NORTH)
            add(JPanel(BorderLayout()).apply {
                border = ScaledEmptyBorder(8, 10, 8, 10)
                add(procCount.apply { border = ScaledEmptyBorder(0, 0, 6, 0) }, BorderLayout.NORTH)
                add(JScrollPane(procTable), BorderLayout.CENTER)
            }, BorderLayout.CENTER)
        }
    }

    private fun memoryTab(): JPanel {
        memUsedBar.preferredSize = scaledSize(200, 14)
        memTopHeader.text = text("SM_MEM_TOP")
        val grid = JPanel(GridLayout(0, 2, 12.px, 6.px)).apply {
            border = ScaledEmptyBorder(14, 16, 6, 16)
        }
        listOf(
            "SM_MEM_TOTAL" to true, "SM_MEM_USED" to true,
            "SM_MEM_FREE" to true, "SM_MEM_SWAP" to false,
        ).forEach { (key, _) ->
            grid.add(JLabel(text(key)))
            grid.add(JLabel("–").also { memLabels[key] = it })
        }
        return JPanel(BorderLayout()).apply {
            add(band(AppTheme.monitorMemory), BorderLayout.NORTH)
            add(JPanel(BorderLayout()).apply {
                add(grid, BorderLayout.NORTH)
                add(JPanel(BorderLayout()).apply {
                    border = ScaledEmptyBorder(6, 16, 6, 16)
                    add(memUsedBar, BorderLayout.CENTER)
                }, BorderLayout.CENTER)
                add(JPanel(BorderLayout()).apply {
                    border = ScaledEmptyBorder(6, 16, 14, 16)
                    add(memTopHeader, BorderLayout.NORTH)
                    add(JScrollPane(JList(topModel)), BorderLayout.CENTER)
                }, BorderLayout.SOUTH)
            }, BorderLayout.CENTER)
        }
    }

    private fun perfTab(): JPanel {
        fun row(label: JLabel, graph: HistoryGraph): JPanel = JPanel(BorderLayout(0, 4.px)).apply {
            border = ScaledEmptyBorder(10, 16, 10, 16)
            label.font = label.font.deriveFont(Font.BOLD, 12f.px)
            add(label, BorderLayout.NORTH)
            graph.preferredSize = scaledSize(200, 150)
            add(graph, BorderLayout.CENTER)
        }
        return JPanel(BorderLayout()).apply {
            add(band(AppTheme.monitorPerformance), BorderLayout.NORTH)
            add(JPanel(GridLayout(2, 1)).apply {
                add(row(cpuNow, cpuGraph))
                add(row(memNow, memGraph))
            }, BorderLayout.CENTER)
        }
    }

    /** One poll of everything; cheap enough (<50 ms) to run on the EDT like the torrent poller. */
    private fun refresh() {
        val rows = sampler.sample().sortedByDescending { it.cpuMillis }
        procCount.text = text("SM_PROCESSES_COUNT").format(rows.size)
        val selectedPid = procTable.selectedRow
            .takeIf { it >= 0 }?.let { procTable.convertRowIndexToModel(it) }
            ?.let { procModel.rows.getOrNull(it)?.pid }
        procModel.rows = rows
        selectedPid?.let { pid ->
            rows.indexOfFirst { it.pid == pid }.takeIf { it >= 0 }?.let { model ->
                procTable.setRowSelectionInterval(
                    procTable.convertRowIndexToView(model), procTable.convertRowIndexToView(model),
                )
            }
        }
        SystemMonitor.memory()?.let { mem ->
            memLabels["SM_MEM_TOTAL"]?.text = SystemMonitor.formatBytes(mem.totalBytes)
            memLabels["SM_MEM_USED"]?.text = SystemMonitor.formatBytes(mem.usedBytes)
            memLabels["SM_MEM_FREE"]?.text = SystemMonitor.formatBytes(mem.freeBytes)
            memLabels["SM_MEM_SWAP"]?.text =
                "${SystemMonitor.formatBytes(mem.swapTotalBytes - mem.swapFreeBytes)} / " +
                SystemMonitor.formatBytes(mem.swapTotalBytes)
            memUsedBar.value = if (mem.usedFraction.isNaN()) 0 else (mem.usedFraction * 1000).toInt()
            memGraph.add(if (mem.usedFraction.isNaN()) 0.0 else mem.usedFraction)
            memNow.text = "${text("SM_PERF_MEM")}: ${SystemMonitor.formatPercent(mem.usedFraction * 100)}"
        }
        topModel.clear()
        rows.take(8).forEach {
            topModel.addElement(
                "${it.name} — ${it.pid} — ${SystemMonitor.formatCpuTime(it.cpuMillis)}",
            )
        }
        val cpu = SystemMonitor.cpu()
        val load = if (cpu.systemLoad.isNaN()) 0.0 else cpu.systemLoad
        cpuGraph.add(load)
        cpuNow.text = "${text("SM_PERF_CPU")}: ${SystemMonitor.formatPercent(cpu.systemLoad * 100)}"
    }

    private inner class ProcessTableModel : AbstractTableModel() {
        var rows: List<ProcessEntry> = emptyList()
            set(value) {
                field = value
                fireTableDataChanged()
            }

        private val columns = arrayOf(
            text("SM_COL_PID"), text("SM_COL_NAME"), text("SM_COL_USER"), text("SM_COL_CPU"),
            text("SM_COL_CPU_TIME"), text("SM_COL_STARTED"), text("SM_COL_COMMAND"),
        )

        override fun getRowCount() = rows.size
        override fun getColumnCount() = columns.size
        override fun getColumnName(column: Int) = columns[column]
        override fun getColumnClass(column: Int): Class<*> = when (column) {
            0 -> java.lang.Long::class.java
            3 -> java.lang.Double::class.java
            else -> String::class.java
        }

        override fun isCellEditable(rowIndex: Int, columnIndex: Int) = false
        override fun getValueAt(rowIndex: Int, columnIndex: Int): Any {
            val e = rows[rowIndex]
            return when (columnIndex) {
                0 -> e.pid
                1 -> e.name
                2 -> e.user ?: "–"
                3 -> e.cpuPercent
                4 -> SystemMonitor.formatCpuTime(e.cpuMillis)
                5 -> SystemMonitor.formatInstant(e.startedMillis)
                else -> e.command ?: "–"
            }
        }
    }

    /** Last-60-samples history line with a translucent fill, in its page's accent color. */
    private inner class HistoryGraph(private val line: Color, private val track: Color) : JPanel() {
        private val samples = ArrayDeque<Double>(61)

        fun add(fraction: Double) {
            samples.addLast(fraction.coerceIn(0.0, 1.0))
            while (samples.size > 60) samples.removeFirst()
            repaint()
        }

        override fun paintComponent(g: Graphics) {
            super.paintComponent(g)
            val g2 = g.create() as Graphics2D
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g2.color = track
            g2.fillRect(0, 0, width, height)
            g2.color = UIManager.getColor("Component.borderColor") ?: Color.GRAY
            listOf(0.25, 0.5, 0.75).forEach { f ->
                val y = (height * (1 - f)).toInt()
                g2.drawLine(0, y, width, y)
            }
            if (samples.size < 2) {
                g2.dispose()
                return
            }
            g2.color = Color(line.red, line.green, line.blue, 64)
            g2.fillPolygon(
                (samples.indices.map { i -> i.toDouble() / (60 - 1) * width } + width.toDouble() + 0.0)
                    .map { it.toInt() }.toIntArray(),
                (samples.map { (height - 2) - it * (height - 4) } + height.toDouble() + height.toDouble())
                    .map { it.toInt() }.toIntArray(),
                samples.size + 2,
            )
            g2.color = line
            g2.drawPolyline(
                samples.indices.map { i -> (i.toDouble() / (60 - 1) * width).toInt() }.toIntArray(),
                samples.map { ((height - 2) - it * (height - 4)).toInt() }.toIntArray(),
                samples.size,
            )
            g2.dispose()
        }
    }
}
