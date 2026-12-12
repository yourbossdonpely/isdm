package isdm.app.ui.screens

import isdm.app.ui.components.GlassFrame

import isdm.app.AppContext
import isdm.app.I8N.text
import isdm.app.ui.components.AppTheme
import isdm.app.update.UpdateChecker
import isdm.app.utils.RemixIcon
import isdm.app.utils.ScaledEmptyBorder
import isdm.app.utils.SingleWindows
import isdm.app.utils.WEBSITE_URL
import isdm.app.utils.createIcon
import isdm.app.utils.logoIcon
import isdm.app.utils.openInDefaultBrowser
import isdm.app.utils.px
import isdm.app.utils.scaledInsets
import isdm.app.utils.shownWindow
import isdm.app.utils.windowIconImages
import java.awt.*
import javax.swing.*

/**
 * Not modal (docs/windows-and-modality.md): nothing here needs to hold up the rest of the app. Open it
 * with [open]; a null [owner] (macOS app menu while ISDM is in the tray) makes it a window of its own.
 */
class AboutDialog private constructor(owner: Window?) : JDialog(owner) {

    companion object {
        /** Opens About, or brings the open one forward. Owned by [parent]'s window while that is on screen. EDT only. */
        fun open(parent: Component?) = SingleWindows.show(AboutDialog::class) { AboutDialog(shownWindow(parent)) }

        private const val GITHUB_REPO_URL = "https://github.com/yourbossdonpely/ISDM"
    }

    init {
        setSize(400.px, 380.px)
        title = "About ISDM"
        if (owner == null) iconImages = windowIconImages
        defaultCloseOperation = DISPOSE_ON_CLOSE
        isResizable = false

        val panel = JPanel(GridBagLayout()).apply {
            border = ScaledEmptyBorder(30, 40, 30, 40)
        }

        val logoIcon = try {
            logoIcon(96.px)
        } catch (e: Exception) {
            null
        }

        val logoLabel = JLabel(logoIcon).apply {
            alignmentX = Component.CENTER_ALIGNMENT
        }

        val version = UpdateChecker.loadConfig()?.currentVersion ?: ""
        val appName = JLabel("Internet Supreme Download Manager by Don PELY $version".trim()).apply {
            font = font.deriveFont(Font.PLAIN, 16f.px)
            horizontalAlignment = SwingConstants.CENTER
        }

        val copyright = JLabel("© 2026 Don PELY · GPL-3.0-or-later").apply {
            font = font.deriveFont(Font.PLAIN, 13f.px)
            horizontalAlignment = SwingConstants.CENTER
        }

        val website = JLabel("github.com/yourbossdonpely/ISDM").apply {
            horizontalAlignment = SwingConstants.CENTER
            foreground = UIManager.getColor("ProgressBar.foreground")
            cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            addMouseListener(object : java.awt.event.MouseAdapter() {
                override fun mouseClicked(e: java.awt.event.MouseEvent) {
                    openInDefaultBrowser(GITHUB_REPO_URL)
                }
            })
        }

        val githubLink = githubStarLink()

        val gc = GridBagConstraints().apply {
            gridx = 0; gridy = GridBagConstraints.RELATIVE
            fill = GridBagConstraints.HORIZONTAL
            anchor = GridBagConstraints.CENTER
            insets = scaledInsets(6, 0, 6, 0)
            weightx = 1.0
        }

        panel.add(logoLabel, gc)
        panel.add(appName, gc)
        panel.add(copyright, gc)
        panel.add(githubLink, gc.apply { insets = scaledInsets(14, 0, 14, 0) })
        panel.add(website, gc.apply { insets = scaledInsets(6, 0, 6, 0) })

        contentPane.add(panel)
        //pack()
        setLocationRelativeTo(owner)
        GlassFrame.installDialog(this)
    }

    /** The GitHub mark and "Star on GitHub", opening the repository; muted, and in the accent color on hover. */
    private fun githubStarLink(): JLabel {
        val muted = UIManager.getColor("Label.disabledForeground")
        val normal = createIcon(RemixIcon.GITHUB_FILL, 18, muted)
        val hover = createIcon(RemixIcon.GITHUB_FILL, 18, AppTheme.accent)
        return JLabel(text("ABOUT_STAR_GITHUB"), normal, SwingConstants.CENTER).apply {
            iconTextGap = 6.px
            foreground = muted
            toolTipText = GITHUB_REPO_URL
            cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            addMouseListener(object : java.awt.event.MouseAdapter() {
                override fun mouseClicked(e: java.awt.event.MouseEvent) {
                    if (SwingUtilities.isLeftMouseButton(e)) openInDefaultBrowser(GITHUB_REPO_URL)
                }

                override fun mouseEntered(e: java.awt.event.MouseEvent) {
                    icon = hover
                    foreground = AppTheme.accentText
                }

                override fun mouseExited(e: java.awt.event.MouseEvent) {
                    icon = normal
                    foreground = muted
                }
            })
        }
    }
}
