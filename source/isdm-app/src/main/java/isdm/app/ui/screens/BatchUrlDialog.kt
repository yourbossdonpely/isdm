package isdm.app.ui.screens

import isdm.app.ui.components.GlassFrame

import isdm.app.BatchRequest
import isdm.app.BatchRequestItem
import isdm.app.I8N.text
import isdm.app.ui.components.MessageBox
import isdm.app.utils.ScaledEmptyBorder
import isdm.app.utils.px
import isdm.app.utils.sameWidth
import isdm.app.utils.scaledSize
import isdm.app.utils.shownWindow
import isdm.app.utils.validateURL
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.Window
import javax.swing.Box
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JDialog
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextArea

/**
 * First step of "Batch download" from the menu: the user types or pastes links, one per line. OK
 * opens the [BatchDownloadDialog] with the valid ones. *
 * Not modal (docs/windows-and-modality.md): nothing waits on it, and a modal one blocked every other
 * window, the browser's new-download windows included. One open at a time ([isdm.app.utils.SingleWindows]).
 */
class BatchUrlDialog(private val owner: Window?) : JDialog(owner) {
    private val txtUrls = JTextArea()

    init {
        title = text("MENU_BATCH_DOWNLOAD")
        defaultCloseOperation = DISPOSE_ON_CLOSE
        isResizable = true

        val content = JPanel(BorderLayout(0, 6.px)).apply {
            border = ScaledEmptyBorder(10, 10, 10, 10)
            add(JLabel(text("BATCH_URLS_HINT")), BorderLayout.NORTH)
            add(JScrollPane(txtUrls), BorderLayout.CENTER)
        }
        contentPane.add(content, BorderLayout.CENTER)
        contentPane.add(buttonPanel(), BorderLayout.SOUTH)
        size = scaledSize(560, 380)
        setLocationRelativeTo(owner)
        GlassFrame.installDialog(this)
    }

    private fun buttonPanel(): JPanel {
        val btnOk = JButton(text("BTN_OK")).apply { addActionListener { onOk() } }
        val btnCancel = JButton(text("ND_CANCEL")).apply { addActionListener { dispose() } }
        sameWidth(btnOk, btnCancel)
        return JPanel().apply {
            layout = BoxLayout(this, BoxLayout.X_AXIS)
            border = ScaledEmptyBorder(0, 10, 10, 10)
            add(Box.createHorizontalGlue())
            add(btnCancel)
            add(Box.createRigidArea(scaledSize(10, 0)))
            add(btnOk)
        }
    }

    private fun onOk() {
        val urls = parseUrls(txtUrls.text)
        if (urls.isEmpty()) {
            MessageBox.show(this, text("MENU_BATCH_DOWNLOAD"), text("BATCH_URLS_NONE"))
            return
        }
        dispose()
        BatchDownloadDialog(shownWindow(owner), BatchRequest(items = urls.map { BatchRequestItem(it) }, fromBrowser = false))
            .isVisible = true
    }

    companion object {
        /** The valid links in [text], one per line, each once, in order. */
        fun parseUrls(text: String): List<String> =
            text.lines().map { it.trim() }.filter { it.isNotEmpty() && validateURL(it) }.distinct()
    }
}
