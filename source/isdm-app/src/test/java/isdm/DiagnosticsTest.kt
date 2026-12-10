package isdm

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import isdm.app.ui.screens.settings.Diagnostics

/**
 * The copyable diagnostics summary (Settings > Advanced): enough to reproduce a bug report
 * — version, platform, download counts, log files — and nothing private: no URLs, cookies
 * or headers ever enter the builder.
 */
class DiagnosticsTest {

    @Test
    fun summaryCarriesVersionCountsAndLogsWithoutPrivateData() {
        val text = Diagnostics.build(
            version = "10.0.0",
            osName = "Windows 11",
            osArch = "amd64",
            javaVersion = "25.0.5",
            javaVendor = "BellSoft",
            configDir = "/home/test/.isdm",
            logFolder = "/home/test/.isdm/logs",
            logFiles = listOf("xdm-20261210-010101-000.log" to 12345L),
            counts = mapOf("FINISHED" to 3, "ERROR" to 1, "PAUSED" to 2),
        )
        assertTrue("10.0.0" in text, "version missing: $text")
        assertTrue("Windows 11" in text && "25.0.5" in text, "platform missing: $text")
        assertTrue("ERROR=1" in text && "FINISHED=3" in text && "PAUSED=2" in text, "counts missing: $text")
        assertTrue("xdm-20261210-010101-000.log" in text, "latest log missing: $text")
        assertFalse("http" in text.lowercase(), "diagnostics must not carry URLs: $text")
        assertFalse("cookie" in text.lowercase(), "diagnostics must not carry cookies: $text")
    }
}
