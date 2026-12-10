// Copyright (C) 2026 Don PELY
// SPDX-License-Identifier: GPL-3.0-or-later

package isdm.app.ui.screens.settings

/**
 * The copyable bug-report summary (Settings > Advanced > Copy diagnostics).
 *
 * Deliberately boring: version, platform, download counts by status, and the log
 * files' names/sizes. It never receives URLs, cookies, headers or file names, so
 * nothing private can leak into a pasted report by construction.
 */
object Diagnostics {

    fun build(
        version: String,
        osName: String,
        osArch: String,
        javaVersion: String,
        javaVendor: String,
        configDir: String,
        logFolder: String?,
        logFiles: List<Pair<String, Long>>,
        counts: Map<String, Int>,
    ): String = buildString {
        appendLine("ISDM diagnostics")
        appendLine("Version: $version")
        appendLine("OS: $osName ($osArch)")
        appendLine("Java: $javaVendor $javaVersion")
        appendLine("Config folder: $configDir")
        appendLine("Log folder: ${logFolder ?: "not available"}")
        appendLine("Downloads: ${counts.toSortedMap().entries.joinToString(", ") { (status, count) -> "$status=$count" }}")
        logFiles.firstOrNull()?.let { (name, size) ->
            appendLine("Latest log: $name ($size bytes)")
        }
        logFiles.drop(1).take(4).forEach { (name, size) ->
            appendLine("Log: $name ($size bytes)")
        }
    }.trimEnd()
}
