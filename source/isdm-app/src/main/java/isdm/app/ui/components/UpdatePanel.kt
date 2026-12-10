package isdm.app.ui.components

import isdm.app.update.UpdateChecker
import isdm.app.update.UpdateInfo
import isdm.app.update.UpdateInstaller
import isdm.app.utils.RemixIcon
import isdm.app.utils.openInDefaultBrowser
import isdm.app.utils.scaledInsets
import isdm.app.utils.scaledSize
import java.awt.Dimension
import java.awt.GridBagConstraints
import java.io.File
import javax.swing.JProgressBar
import javax.swing.SwingUtilities

/**
 * A slim banner shown at the bottom of the main window when a newer release is
 * available. Hidden by default; [showUpdate] arms it. The button downloads the
 * matching installer inside the app, then asks for a restart to install it — the
 * browser only opens as a fallback when no installer fits this machine (or the
 * download keeps failing). Must be mutated on the EDT, except [startDownload]'s
 * worker thread which marshals back for every UI touch.
 */
class UpdatePanel : BannerPanel(RemixIcon.INSTALL_FILL, "BTN_UPDATE_NOW", "BTN_UPDATE_DISMISS") {

    private enum class State { IDLE, AVAILABLE, DOWNLOADING, READY }

    private var info: UpdateInfo? = null
    private var state = State.IDLE
    private var installer: File? = null

    /** The version whose banner the user tucked away; a later automatic check stays hidden for it. */
    private var dismissedVersion: String? = null

    /** The loading bar under the message: determinate when the installer size is known, sweeping otherwise. */
    private val progressBar = JProgressBar(0, 100).apply {
        isVisible = false
        foreground = AppTheme.goldGlow
        background = AppTheme.progressTrack
        preferredSize = scaledSize(60, 6)
        minimumSize = Dimension(0, 0)
    }

    init {
        actionButton.apply {
            text = "Update"
            toolTipText = "Download and install the update inside ISDM"
            addActionListener { onAction() }
        }
        badgeLabel.apply {
            text = "Pre-release"
            toolTipText = "This is a pre-release (beta) build and may be less stable"
        }
        // Second row spanning the whole banner: the download/install progress bar.
        add(progressBar, GridBagConstraints().apply {
            gridx = 0
            gridy = 1
            gridwidth = 4
            weightx = 1.0
            fill = GridBagConstraints.HORIZONTAL
            insets = scaledInsets(6, 0, 2, 0)
        })
    }

    private fun setProgressVisible(visible: Boolean, indeterminate: Boolean = true, value: Int = 0) {
        progressBar.isVisible = visible
        progressBar.isIndeterminate = visible && indeterminate
        if (!indeterminate) progressBar.value = value.coerceIn(0, 100)
    }

    override fun dismissed() {
        dismissedVersion = info?.latestVersion
        super.dismissed()
    }

    /**
     * Shows the banner for [newInfo] and arms the button: in-app download when the
     * release carries an installer for this machine, else the download page.
     */
    fun showUpdate(newInfo: UpdateInfo) {
        // A re-check landing mid-download or with an installer ready must not clobber either.
        if (state == State.DOWNLOADING || state == State.READY) return
        // The version the user tucked away stays tucked until they check by hand.
        if (dismissedVersion == newInfo.latestVersion && info?.latestVersion == newInfo.latestVersion) return
        info = newInfo
        installer = null
        state = State.AVAILABLE
        messageLabel.text = if (newInfo.isPreRelease) {
            "A new pre-release version (${newInfo.latestVersion}) of ISDM is available."
        } else {
            "A new version (${newInfo.latestVersion}) of ISDM is available."
        }
        actionButton.text = "Update"
        actionButton.isEnabled = true
        badgeLabel.isVisible = newInfo.isPreRelease
        setShown(true)
        // Self-update flow: a found update downloads itself in the background (the bottom
        // bar shows it loading), then the button asks to restart and install. Machines with
        // no matching installer keep the manual fallback button above.
        if (newInfo.assetUrl != null && newInfo.assetName != null) {
            downloadInBackground(newInfo.assetUrl, newInfo.assetName, newInfo.latestVersion, newInfo.checksumsUrl)
        }
    }

    /** Menu entry point: starts the pending download, if one waits. EDT only. */
    fun startDownload() {
        if (state == State.AVAILABLE) {
            onAction()
        }
    }

    private fun onAction() {
        when (state) {
            State.AVAILABLE -> {
                val pending = info ?: return
                if (pending.assetUrl == null || pending.assetName == null) {
                    if (pending.downloadUrl.isNotBlank()) openInDefaultBrowser(pending.downloadUrl)
                    return
                }
                downloadInBackground(pending.assetUrl, pending.assetName, pending.latestVersion, pending.checksumsUrl)
            }
            State.READY -> askRestartAndInstall()
            State.IDLE, State.DOWNLOADING -> {}
        }
    }

    private fun downloadInBackground(url: String, name: String, version: String, checksumsUrl: String?) {
        state = State.DOWNLOADING
        actionButton.isEnabled = false
        actionButton.text = "Downloading…"
        messageLabel.text = "Downloading ISDM $version…"
        setProgressVisible(true, indeterminate = true)
        Thread({
            val file = UpdateInstaller.downloadInstaller(url, name, checksumsUrl) { downloaded, total ->
                SwingUtilities.invokeLater {
                    if (state == State.DOWNLOADING) {
                        if (total != null && total > 0) {
                            val percent = (downloaded * 100 / total).toInt()
                            messageLabel.text = "Downloading ISDM $version… $percent%"
                            setProgressVisible(true, indeterminate = false, value = percent)
                        } else {
                            messageLabel.text = "Downloading ISDM $version… ${downloaded / 1024} KB"
                            setProgressVisible(true, indeterminate = true)
                        }
                    }
                }
            }
            SwingUtilities.invokeLater {
                if (file != null) {
                    installer = file
                    state = State.READY
                    setProgressVisible(false)
                    messageLabel.text = "ISDM $version is downloaded and ready to install."
                    actionButton.text = "Restart to install"
                    actionButton.isEnabled = true
                    setShown(true)
                } else if (state == State.DOWNLOADING) {
                    state = State.AVAILABLE
                    setProgressVisible(false)
                    messageLabel.text = "The update download failed. Check your connection and retry."
                    actionButton.text = "Retry"
                    actionButton.isEnabled = true
                    setShown(true)
                }
            }
        }, "isdm-update-download").apply { isDaemon = true }.start()
    }

    private fun askRestartAndInstall() {
        val file = installer ?: return
        val version = info?.latestVersion ?: return
        val window = SwingUtilities.getWindowAncestor(this)
        if (!MessageBox.confirm(window, "ISDM", "Restart ISDM now to install version $version?")) {
            return
        }
        state = State.DOWNLOADING
        actionButton.isEnabled = false
        messageLabel.text = "Installing ISDM $version…"
        setProgressVisible(true, indeterminate = true)
        Thread({
            val ok = UpdateInstaller.installAndRestart(file)
            // Success never returns here (the process exits); anything landing here failed.
            if (!ok) {
                SwingUtilities.invokeLater {
                    state = State.READY
                    setProgressVisible(false)
                    installer = file
                    messageLabel.text = "Could not start the installer. " +
                            "Run it by hand: ${file.absolutePath}"
                    actionButton.text = "Retry"
                    actionButton.isEnabled = true
                }
            }
        }, "isdm-update-install").apply { isDaemon = true }.start()
    }

    /**
     * Re-checks on demand (menu). A found update flows back through [showUpdate] (and
     * auto-downloads); up-to-date and failure are reported distinctly — a failed check
     * (offline, rate-limited) must never say "up to date".
     */
    fun checkNow() {
        if (state == State.DOWNLOADING || state == State.READY) {
            setShown(true)
            return
        }
        dismissedVersion = null
        UpdateChecker.checkForUpdateDetailed { outcome ->
            SwingUtilities.invokeLater {
                val window = SwingUtilities.getWindowAncestor(this)
                when (outcome) {
                    is UpdateChecker.CheckOutcome.Found -> showUpdate(outcome.info)
                    is UpdateChecker.CheckOutcome.UpToDate ->
                        MessageBox.show(window, "ISDM", "You're up to date (version ${outcome.currentVersion}).")
                    is UpdateChecker.CheckOutcome.Failed ->
                        MessageBox.show(
                            window, "ISDM",
                            "Could not check for updates right now (${outcome.reason}). " +
                                "Check your connection and try again later."
                        )
                }
            }
        }
    }
}
