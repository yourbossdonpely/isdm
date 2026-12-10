package isdm.app.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import isdm.app.AppContext
import isdm.core.network.http.impl.HttpClientImpl
import isdm.core.util.Logger
import java.io.InputStream

/**
 * Bundled update configuration, read from `/app-version.json` on the classpath.
 *
 * - [currentVersion]  the version this build identifies itself as.
 * - [updateCheckUrl]  endpoint that returns release info: the GitHub releases list (which, unlike
 *                     `/releases/latest`, includes pre-releases) or a single release object.
 * - [downloadUrl]     page opened as a fallback when no installable asset matches this machine.
 */
@Serializable
data class AppVersionConfig(
    val currentVersion: String,
    val updateCheckUrl: String,
    val downloadUrl: String
)

/** A file attached to a GitHub release (the `assets` array). */
@Serializable
data class GithubAsset(
    val name: String = "",
    val browser_download_url: String = "",
    val size: Long = 0
)

/**
 * Subset of a GitHub release we care about: the version, its flags, and the attached
 * installer files the in-app updater picks from.
 */
@Serializable
internal data class GithubRelease(
    val tag_name: String = "",
    val name: String = "",
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    val assets: List<GithubAsset> = emptyList()
)

/** A release version found by the check; [isPreRelease] is GitHub's flag or a `-suffix` on the tag. */
internal data class ReleaseVersion(val version: String, val isPreRelease: Boolean, val assets: List<GithubAsset>)

/**
 * Result handed to the UI when a newer release is found. [assetName]/[assetUrl] name the
 * installer for this machine when one matches, else null and the UI falls back to [downloadUrl].
 */
data class UpdateInfo(
    val latestVersion: String,
    val downloadUrl: String,
    val isPreRelease: Boolean,
    val assetName: String? = null,
    val assetUrl: String? = null,
    val checksumsUrl: String? = null
)

object UpdateChecker {

    /**
     * The three honest outcomes of a check. Conflating "could not ask" with "nothing newer"
     * is how a rate-limited machine was told it was up to date while a release sat published.
     */
    sealed interface CheckOutcome {
        data class Found(val info: UpdateInfo) : CheckOutcome
        data class UpToDate(val currentVersion: String) : CheckOutcome
        data class Failed(val reason: String) : CheckOutcome
    }

    private val json = Json { ignoreUnknownKeys = true }

    /** Loads the bundled [AppVersionConfig], or null if it is missing/invalid. */
    fun loadConfig(): AppVersionConfig? {
        return try {
            val stream: InputStream? = UpdateChecker::class.java.getResourceAsStream("/app-version.json")
            if (stream == null) {
                Logger.info("UPDATE", "app-version.json not found on classpath")
                return null
            }
            stream.use { json.decodeFromString<AppVersionConfig>(it.readBytes().decodeToString()) }
        } catch (e: Exception) {
            Logger.error("UPDATE", "Failed to read app-version.json", e)
            null
        }
    }

    /**
     * Checks for a newer release on a background thread. [callback] is invoked
     * with an [UpdateInfo] when a newer version exists, or with null otherwise
     * (no update / network failure / config missing). The callback runs on the
     * background thread; marshal to the EDT in the UI layer.
     */
    fun checkForUpdate(callback: (UpdateInfo?) -> Unit) {
        checkForUpdateDetailed { outcome -> callback((outcome as? CheckOutcome.Found)?.info) }
    }

    /** Like [checkForUpdate] but keeps failure distinct from up-to-date (the manual menu check). */
    fun checkForUpdateDetailed(callback: (CheckOutcome) -> Unit) {
        Thread {
            callback(runCatching { check() }.getOrElse {
                Logger.error("UPDATE", "Update check failed", it)
                CheckOutcome.Failed("the update check failed (${it.message ?: "unknown error"})")
            })
        }.apply {
            isDaemon = true
            name = "xdm-update-checker"
        }.start()
    }

    private fun check(): CheckOutcome {
        val config = loadConfig()
            ?: return CheckOutcome.Failed("the bundled update configuration is missing")
        return checkWithConfig(config)
    }

    /**
     * [check] against an explicit [config] and [fetch]; the seam the tests drive with stub
     * fetchers instead of the network. When the GitHub API refuses (its unauthenticated
     * rate limit answers 403 from shared IPs all day), [fetchLatestTag] falls back to the
     * non-API `/releases/latest` redirect for its tag and the standard asset names are
     * synthesized — a rate-limited machine still finds its update.
     */
    internal fun checkWithConfig(
        config: AppVersionConfig,
        fetch: (String) -> String? = { fetchReleases(it) },
        fetchLatestTag: (AppVersionConfig) -> String? = { fetchLatestTagFromGitHub(it) },
        probeText: (String) -> String? = { fetchTextUrl(it) },
    ): CheckOutcome {
        val body = fetch(config.updateCheckUrl)
        if (body != null) {
            // The API answered: only its failure (transport, HTTP error, rate limit) falls back.
            val latest = newestRelease(body) ?: return CheckOutcome.UpToDate(config.currentVersion)
            return if (compareVersions(latest.version, config.currentVersion) > 0) {
                Logger.info("UPDATE", "Newer version available: ${latest.version}" +
                        "${if (latest.isPreRelease) " (pre-release)" else ""} (current ${config.currentVersion})")
                CheckOutcome.Found(foundInfo(config, latest.version, latest.isPreRelease, latest.assets))
            } else {
                Logger.info("UPDATE", "Already up to date (current ${config.currentVersion}, latest ${latest.version})")
                CheckOutcome.UpToDate(config.currentVersion)
            }
        } else {
            Logger.info("UPDATE", "Update check via the GitHub API failed; trying the latest-release fallback")
        }

        val tag = fetchLatestTag(config)?.trim()?.takeIf { it.isNotEmpty() }
            ?: return CheckOutcome.Failed("could not reach the update server (network error or GitHub rate limit)")
        return if (compareVersions(tag, config.currentVersion) > 0) {
            Logger.info("UPDATE", "Newer version via fallback: $tag (current ${config.currentVersion})")
            val base = githubRepoBase(config.updateCheckUrl) ?: return CheckOutcome.Failed("could not work out the download location")
            val assets = synthesizedAssets(tag, base)
            val dir = "$base/releases/download/$tag"
            val checksumsUrl = "$dir/SHA256SUMS.txt".takeIf { probeText(it) != null }
            CheckOutcome.Found(
                foundInfo(
                    config, tag, splitVersion(tag).second.isNotEmpty(), assets,
                    checksumsUrlOverride = checksumsUrl, useOverrideChecksums = true,
                )
            )
        } else {
            Logger.info("UPDATE", "Already up to date via fallback (current ${config.currentVersion}, latest $tag)")
            CheckOutcome.UpToDate(config.currentVersion)
        }
    }

    private fun foundInfo(
        config: AppVersionConfig,
        versionTag: String,
        isPreRelease: Boolean,
        assets: List<GithubAsset>,
        checksumsUrlOverride: String? = null,
        useOverrideChecksums: Boolean = false,
    ): UpdateInfo {
        val asset = UpdateInstaller.selectAsset(assets.map { it.name to it.browser_download_url })
        if (asset == null) {
            Logger.info("UPDATE", "No installable asset for this machine; update opens the download page")
        }
        val checksumsUrl = if (useOverrideChecksums) checksumsUrlOverride else assets.firstOrNull {
            it.name.equals("SHA256SUMS.txt", ignoreCase = true) && it.browser_download_url.isNotBlank()
        }?.browser_download_url
        return UpdateInfo(
            latestVersion = versionTag.trim().removePrefix("v").removePrefix("V"),
            downloadUrl = config.downloadUrl,
            isPreRelease = isPreRelease,
            assetName = asset?.first,
            assetUrl = asset?.second,
            checksumsUrl = checksumsUrl,
        )
    }

    /** The standard asset names a release of [tag] carries, under its download directory. */
    internal fun synthesizedAssets(tag: String, repoBase: String): List<GithubAsset> {
        val version = tag.trim().removePrefix("v").removePrefix("V")
        val dir = "$repoBase/releases/download/$tag"
        return listOf(
            "ISDM-$version.msi", "ISDM-$version.exe",
            "isdm-app-$version-arm64.dmg", "isdm-app-$version-x64.dmg",
            "ISDM-$version.amd64.deb", "ISDM-$version.x86_64.rpm",
            "ISDM-$version-arch-x64.pkg.tar.zst",
            "ISDM-$version-linux-x64.tar.gz", "ISDM-$version-linux-x64.flatpak",
        ).map { GithubAsset(it, "$dir/$it", 0) }
    }

    /** `https://github.com/<owner>/<repo>` from an api.github.com releases URL (or a github.com one). */
    internal fun githubRepoBase(updateCheckUrl: String): String? {
        val url = updateCheckUrl.toHttpUrlOrNull() ?: return null
        val segments = url.pathSegments
        val reposAt = segments.indexOf("repos")
        return when {
            reposAt >= 0 && reposAt + 2 < segments.size ->
                "https://github.com/${segments[reposAt + 1]}/${segments[reposAt + 2]}"
            url.host == "github.com" && segments.size >= 2 ->
                "https://github.com/${segments[0]}/${segments[1]}"
            else -> null
        }
    }

    /**
     * The latest release tag from the plain web redirect (`/releases/latest` → `/releases/tag/<tag>`),
     * which is not subject to the API's unauthenticated rate limit.
     */
    private fun fetchLatestTagFromGitHub(config: AppVersionConfig): String? {
        val base = githubRepoBase(config.updateCheckUrl) ?: return null
        val clientConfig = AppContext.config
        val client = HttpClientImpl(
            1, clientConfig.toProxy(), readTimeoutSeconds = 10,
            proxyUser = clientConfig.proxyUser, proxyPassword = clientConfig.proxyPass,
        )
        return try {
            client.getResponse("$base/releases/latest", mapOf("User-Agent" to listOf("ISDM-Update-Checker")), null, null)
                .getOrThrow().use { response ->
                    if (response.statusCode !in 200..299) {
                        Logger.info("UPDATE", "Latest-release fallback HTTP ${response.statusCode}")
                        null
                    } else {
                        response.finalUrl?.substringAfter("/tag/")?.substringBefore('/')?.substringBefore('?')
                            ?.takeIf { it.isNotBlank() }
                    }
                }
        } catch (e: Exception) {
            Logger.error("UPDATE", "Latest-release fallback failed", e)
            null
        } finally {
            client.close()
        }
    }

    private fun fetchTextUrl(url: String): String? {
        val config = AppContext.config
        val client = HttpClientImpl(
            1, config.toProxy(), readTimeoutSeconds = 10,
            proxyUser = config.proxyUser, proxyPassword = config.proxyPass,
        )
        return try {
            client.getResponse(url, mapOf("User-Agent" to listOf("ISDM-Update-Checker")), null, null)
                .getOrThrow().use { response ->
                    if (response.statusCode !in 200..299) null
                    else response.inputStream.readBytes().decodeToString()
                }
        } catch (e: Exception) {
            Logger.info("UPDATE", "Update text fetch failed for $url: ${e.message}")
            null
        } finally {
            client.close()
        }
    }

    /**
     * Picks the highest-versioned release from a GitHub response [body]: either the releases list or a
     * single release object (`/releases/latest`). Drafts are skipped; null if nothing usable is found.
     */
    internal fun newestRelease(body: String): ReleaseVersion? {
        val element = json.parseToJsonElement(body)
        val items: List<JsonElement> = if (element is JsonArray) element else listOf(element)
        return items
            .mapNotNull { runCatching { json.decodeFromJsonElement<GithubRelease>(it) }.getOrNull() }
            .filterNot { it.draft }
            .mapNotNull { release ->
                val tag = release.tag_name.ifBlank { release.name }.trim()
                if (tag.isEmpty()) null
                else ReleaseVersion(tag, release.prerelease || splitVersion(tag).second.isNotEmpty(), release.assets)
            }
            .maxWithOrNull { a, b -> compareVersions(a.version, b.version) }
    }

    /**
     * Through OkHttp and the shared TLS context like every download, and through the configured proxy.
     * Never trust-all and never a login prompt: it is a background fetch the user did not start.
     */
    private fun fetchReleases(url: String): String? {
        val config = AppContext.config
        val client = HttpClientImpl(
            1, config.toProxy(), readTimeoutSeconds = 10,
            proxyUser = config.proxyUser, proxyPassword = config.proxyPass,
        )
        try {
            // GitHub's API rejects requests without a User-Agent.
            val headers = mapOf(
                "User-Agent" to listOf("ISDM-Update-Checker"),
                "Accept" to listOf("application/vnd.github+json"),
            )
            return client.getResponse(url, headers, null, null).getOrThrow().use { response ->
                if (response.statusCode !in 200..299) {
                    Logger.info("UPDATE", "Update check HTTP ${response.statusCode}")
                    null
                } else {
                    response.inputStream.readBytes().decodeToString()
                }
            }
        } finally {
            client.close()
        }
    }

    /**
     * Compares two versions semver-style (an optional leading `v` is ignored).
     * Returns > 0 if [v1] is newer than [v2], < 0 if older, 0 if equal.
     *
     * The dotted numeric core is compared first. With equal cores a release beats a pre-release
     * (`9.1.0` > `9.1.0-rc.1`); two pre-releases compare their suffix piece by piece, numbers
     * numerically (`beta.2` < `beta.10`) and text alphabetically (`alpha` < `beta` < `rc`).
     */
    fun compareVersions(v1: String, v2: String): Int {
        val (coreA, preA) = splitVersion(v1)
        val (coreB, preB) = splitVersion(v2)
        for (i in 0 until maxOf(coreA.size, coreB.size)) {
            val x = coreA.getOrElse(i) { 0 }
            val y = coreB.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        when {
            preA.isEmpty() && preB.isEmpty() -> return 0
            preA.isEmpty() -> return 1
            preB.isEmpty() -> return -1
        }
        for (i in 0 until minOf(preA.size, preB.size)) {
            val c = comparePreReleasePart(preA[i], preB[i])
            if (c != 0) return c
        }
        return preA.size.compareTo(preB.size)
    }

    /** Numeric parts sort before text parts, as in semver. */
    private fun comparePreReleasePart(a: String, b: String): Int {
        val x = a.toIntOrNull()
        val y = b.toIntOrNull()
        return when {
            x != null && y != null -> x.compareTo(y)
            x != null -> -1
            y != null -> 1
            else -> a.compareTo(b, ignoreCase = true)
        }
    }

    /**
     * Splits `v9.1.0-beta.2` into its numeric core `[9, 1, 0]` and pre-release parts `[beta, 2]`.
     * Build metadata (`+...`) is dropped.
     */
    internal fun splitVersion(v: String): Pair<List<Int>, List<String>> {
        val s = v.trim().removePrefix("v").removePrefix("V").substringBefore('+')
        val dash = s.indexOf('-')
        val core = if (dash < 0) s else s.substring(0, dash)
        val pre = if (dash < 0) "" else s.substring(dash + 1)
        return core.split('.').mapNotNull { part -> part.takeWhile { it.isDigit() }.toIntOrNull() } to
                pre.split('.', '-', '_').filter { it.isNotEmpty() }
    }
}
