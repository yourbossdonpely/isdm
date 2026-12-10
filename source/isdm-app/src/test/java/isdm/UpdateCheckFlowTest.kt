package isdm

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import isdm.app.update.AppVersionConfig
import isdm.app.update.UpdateChecker

class UpdateCheckFlowTest {
    private val config = AppVersionConfig(
        currentVersion = "9.0.12",
        updateCheckUrl = "https://api.github.com/repos/yourbossdonpely/ISDM/releases?per_page=20",
        downloadUrl = "https://example.invalid/download"
    )

    private fun releasesJson(vararg releases: String) = "[${releases.joinToString(",")}]"

    private fun release(tag: String, draft: Boolean = false, prerelease: Boolean = false) = """
        {"tag_name": "$tag", "prerelease": $prerelease, "draft": $draft, "assets": [
            {"name": "ISDM-9.0.12.msi", "browser_download_url": "https://example.invalid/ISDM.msi", "size": 1},
            {"name": "isdm-app-9.0.12-arm64.dmg", "browser_download_url": "https://example.invalid/ISDM.dmg", "size": 1},
            {"name": "ISDM-9.0.12.amd64.deb", "browser_download_url": "https://example.invalid/ISDM.deb", "size": 1},
            {"name": "SHA256SUMS.txt", "browser_download_url": "https://example.invalid/SHA256SUMS.txt", "size": 1}
        ]}
    """.trimIndent()

    @Test
    fun newerReleaseYieldsInstallerForThisMachine() {
        val outcome = UpdateChecker.checkWithConfig(config, fetch = { releasesJson(release("v9.1.0-isdm")) })
        val info = (outcome as? UpdateChecker.CheckOutcome.Found)?.info
            ?: throw AssertionError("expected an update to 9.1.0, was $outcome")
        assertEquals("9.1.0-isdm", info.latestVersion, "version")
        // Asset picking itself is covered per-OS in UpdateInstallerTest; here any pick must be ours.
        assertTrue(info.assetUrl == null || info.assetUrl.startsWith("https://example.invalid/ISDM"),
            "installer picked: ${info.assetUrl}")
        assertEquals("https://example.invalid/SHA256SUMS.txt", info.checksumsUrl, "checksums found")
        assertTrue(info.isPreRelease, "tag suffix marks pre-releases")
    }

    @Test
    fun olderReleasesAndDraftsYieldNothing() {
        assertTrue(
            UpdateChecker.checkWithConfig(config, fetch = { releasesJson(release("v9.0.12"), release("v0.4.0-isdm")) })
                is UpdateChecker.CheckOutcome.UpToDate,
            "nothing newer"
        )
        assertTrue(
            UpdateChecker.checkWithConfig(config, fetch = { releasesJson(release("v9.2.0-isdm", draft = true)) })
                is UpdateChecker.CheckOutcome.UpToDate,
            "drafts skipped"
        )
    }

    /**
     * The GitHub API refuses unauthenticated callers past its rate limit (403): that failure
     * must not read as "up to date". The fallback asks the non-API latest-release redirect
     * for its tag and synthesizes the same asset names the release carries.
     */
    @Test
    fun apiFailureFallsBackToLatestTag() {
        val outcome = UpdateChecker.checkWithConfig(
            config,
            fetch = { null },
            fetchLatestTag = { "v10.0.0-isdm" },
            probeText = { "0".repeat(64) + "  ISDM-10.0.0.msi" },
        )
        val info = (outcome as? UpdateChecker.CheckOutcome.Found)?.info
            ?: throw AssertionError("expected a fallback update, was $outcome")
        assertEquals("10.0.0-isdm", info.latestVersion, "fallback version")
        assertTrue(
            info.checksumsUrl?.endsWith("/v10.0.0-isdm/SHA256SUMS.txt") == true,
            "checksums URL synthesized: ${info.checksumsUrl}"
        )
        assertTrue(
            info.assetName == null || info.assetName.endsWith(".msi") || info.assetName.endsWith(".dmg") ||
                info.assetName.endsWith(".deb") || info.assetName.endsWith(".rpm") || info.assetName.endsWith(".pkg.tar.zst"),
            "synthesized installer for this machine: ${info.assetName}"
        )
    }

    @Test
    fun apiAndFallbackFailureIsFailedNotUpToDate() {
        val outcome = UpdateChecker.checkWithConfig(config, fetch = { null }, fetchLatestTag = { null })
        assertTrue(outcome is UpdateChecker.CheckOutcome.Failed, "both paths down must report failure, was $outcome")
    }

    @Test
    fun fallbackSameVersionIsUpToDate() {
        val outcome = UpdateChecker.checkWithConfig(config, fetch = { null }, fetchLatestTag = { "v9.0.12" })
        assertTrue(outcome is UpdateChecker.CheckOutcome.UpToDate, "fallback tag is current, was $outcome")
    }
}
