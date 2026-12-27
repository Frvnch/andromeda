package dev.couchplay.shared.data.update

import dev.couchplay.shared.data.cloud.CloudAccountClient
import dev.couchplay.shared.platform.createPlatformHttpClient
import dev.couchplay.shared.platform.currentTimeMillis
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

sealed interface ManifestFetchResult {
    data class Success(val manifest: ReleaseManifest, val sourceUrl: String = "") : ManifestFetchResult
    data class Failure(val reason: String, val offlineOrNetwork: Boolean = true) : ManifestFetchResult
}

sealed interface UpdateEvaluation {
    data object UpToDate : UpdateEvaluation
    data class UpdateAvailable(
        val manifest: ReleaseManifest,
        val artifact: PlatformReleaseArtifact,
    ) : UpdateEvaluation
    data class MissingPlatformPackage(
        val manifest: ReleaseManifest,
    ) : UpdateEvaluation
}

/**
 * Fetches & evaluates Andromeda's cloud release manifest (`latest.json`).
 * - Always cache-busts (`?t=<ms>` + `Cache-Control: no-store, no-cache`) so stale CDN entries are never read.
 * - Falls back seamlessly from Andromeda Cloud -> GitHub Releases -> GitHub Pages if any host is stale or offline.
 * - Compares integer `versionCode` cleanly with semver fallback (`X.Y.Z`).
 */
class AppUpdateClient(
    private val http: HttpClient = createPlatformHttpClient(),
    private val fetchJsonOverride: (suspend (String) -> String)? = null,
    private val nowMsProvider: () -> Long = { currentTimeMillis() },
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun resolveManifestUrl(cloudBaseUrl: String, overrideUrl: String? = null): String {
        val explicit = overrideUrl?.trim().orEmpty()
        if (explicit.isNotEmpty()) return explicit
        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl)
            .ifBlank { CloudAccountClient.DEFAULT_CLOUD_BASE_URL }
        return "$base/releases/latest.json"
    }

    fun resolveManifestUrls(cloudBaseUrl: String, overrideUrl: String? = null): List<String> {
        val explicit = overrideUrl?.trim().orEmpty()
        if (explicit.isNotEmpty()) return listOf(explicit)
        val primary = resolveManifestUrl(cloudBaseUrl, null)
        return listOf(
            primary,
            GITHUB_LATEST_MANIFEST_URL,
            GITHUB_PAGES_MANIFEST_URL,
        ).distinct()
    }

    suspend fun fetchLatestManifest(manifestUrl: String): ManifestFetchResult = withContext(Dispatchers.Default) {
        if (manifestUrl.isBlank()) {
            return@withContext ManifestFetchResult.Failure("No update server URL configured.", offlineOrNetwork = false)
        }
        val bustedUrl = appendCacheBuster(manifestUrl, nowMsProvider())
        try {
            val body = if (fetchJsonOverride != null) {
                fetchJsonOverride.invoke(bustedUrl)
            } else {
                val response = http.get(bustedUrl) {
                    header("Accept", "application/json")
                    header("Cache-Control", "no-store, no-cache, must-revalidate")
                    header("Pragma", "no-cache")
                }
                if (!response.status.isSuccess()) {
                    return@withContext ManifestFetchResult.Failure(
                        reason = "Update server returned HTTP ${response.status.value}",
                        offlineOrNetwork = response.status.value >= 500,
                    )
                }
                response.bodyAsText()
            }
            val manifest = json.decodeFromString<ReleaseManifest>(body)
            if (manifest.version.isBlank() && manifest.versionCode <= 0) {
                return@withContext ManifestFetchResult.Failure(
                    reason = "Release manifest is missing version metadata.",
                    offlineOrNetwork = false,
                )
            }
            ManifestFetchResult.Success(manifest, sourceUrl = manifestUrl)
        } catch (t: Throwable) {
            ManifestFetchResult.Failure(
                reason = t.message?.takeIf { it.isNotBlank() } ?: "Unable to reach update server.",
                offlineOrNetwork = true,
            )
        }
    }

    /**
     * Queries candidate manifest endpoints in priority order and selects the freshest manifest
     * that actually contains a downloadable package for [platform] (falling back to the freshest
     * valid manifest if no endpoint has a binary attached yet).
     */
    suspend fun fetchBestManifest(
        manifestUrls: List<String>,
        platform: UpdatePlatform,
    ): ManifestFetchResult {
        if (manifestUrls.isEmpty()) {
            return ManifestFetchResult.Failure("No update server URL configured.", offlineOrNetwork = false)
        }
        var bestWithArtifact: ManifestFetchResult.Success? = null
        var bestAny: ManifestFetchResult.Success? = null
        var lastFailure: ManifestFetchResult.Failure? = null

        for (candidate in manifestUrls) {
            when (val res = fetchLatestManifest(candidate)) {
                is ManifestFetchResult.Failure -> {
                    if (lastFailure == null || !res.offlineOrNetwork) {
                        lastFailure = res
                    }
                }
                is ManifestFetchResult.Success -> {
                    val m = res.manifest
                    val hasArtifact = m.artifactFor(platform)?.isDownloadable() == true
                    if (bestAny == null || isStrictlyNewerManifest(m, bestAny.manifest, platform)) {
                        bestAny = res
                    }
                    if (hasArtifact) {
                        if (bestWithArtifact == null || isStrictlyNewerManifest(m, bestWithArtifact.manifest, platform) ||
                            suppliesDeltasForSameArtifact(m, bestWithArtifact.manifest, platform)
                        ) {
                            bestWithArtifact = res
                        }
                    }
                }
            }
        }
        return bestWithArtifact
            ?: bestAny
            ?: lastFailure
            ?: ManifestFetchResult.Failure("Unable to reach update server.", offlineOrNetwork = true)
    }

    companion object {
        const val GITHUB_RELEASES_LATEST_PAGE: String =
            "https://github.com/Frvnch/andromeda/releases/latest"
        const val GITHUB_LATEST_MANIFEST_URL: String =
            "https://github.com/Frvnch/andromeda/releases/latest/download/latest.json"
        const val GITHUB_PAGES_MANIFEST_URL: String =
            "https://frvnch.github.io/andromeda/latest.json"

        // Check every hour on cold start (still respects 36h "Later" snooze per versionCode)
        const val AUTO_CHECK_INTERVAL_MS: Long = 60L * 60L * 1000L
        const val SNOOZE_DURATION_MS: Long = 36L * 60L * 60L * 1000L

        fun appendCacheBuster(url: String, timestampMs: Long): String {
            val trimmed = url.trim()
            if (trimmed.isEmpty()) return trimmed
            val sep = if ('?' in trimmed) '&' else '?'
            return "${trimmed}${sep}t=$timestampMs"
        }

        fun shouldRunAutoCheck(persistence: UpdateCheckPersistence, nowMs: Long): Boolean {
            if (persistence.lastAutoCheckMs <= 0L) return true
            return (nowMs - persistence.lastAutoCheckMs) >= AUTO_CHECK_INTERVAL_MS
        }

        fun isSnoozed(persistence: UpdateCheckPersistence, candidateVersionCode: Int, nowMs: Long): Boolean {
            return persistence.snoozedVersionCode == candidateVersionCode &&
                persistence.snoozedUntilMs > nowMs
        }

        fun compareSemver(a: String, b: String): Int {
            val pa = parseSemverParts(a)
            val pb = parseSemverParts(b)
            if (pa == null || pb == null) return 0
            for (i in 0..2) {
                if (pa[i] != pb[i]) return pa[i].compareTo(pb[i])
            }
            return 0
        }

        private fun parseSemverParts(raw: String): IntArray? {
            val clean = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-").substringBefore("+")
            val parts = clean.split(".")
            if (parts.isEmpty()) return null
            val major = parts.getOrNull(0)?.toIntOrNull() ?: return null
            val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val patch = parts.getOrNull(2)?.toIntOrNull() ?: 0
            return intArrayOf(major, minor, patch)
        }

        fun isRemoteNewer(
            remoteVersionCode: Int,
            remoteVersionName: String,
            installedVersionCode: Int,
            installedVersionName: String = "",
        ): Boolean {
            if (remoteVersionCode > 0 && installedVersionCode > 0) {
                if (remoteVersionCode > installedVersionCode) return true
                if (remoteVersionCode < installedVersionCode) return false
                // Equal versionCode: fall back to semver if both are valid
                if (remoteVersionName.isNotBlank() && installedVersionName.isNotBlank()) {
                    return compareSemver(remoteVersionName, installedVersionName) > 0
                }
                return false
            }
            if (remoteVersionName.isNotBlank() && installedVersionName.isNotBlank()) {
                return compareSemver(remoteVersionName, installedVersionName) > 0
            }
            return remoteVersionCode > installedVersionCode
        }

        private fun suppliesDeltasForSameArtifact(
            candidate: ReleaseManifest,
            existing: ReleaseManifest,
            platform: UpdatePlatform,
        ): Boolean {
            val better = candidate.artifactFor(platform) ?: return false
            val current = existing.artifactFor(platform) ?: return false
            return current.deltas.isEmpty() && better.deltas.isNotEmpty() && better.sha256.isNotBlank() &&
                better.sha256 == current.sha256 &&
                candidate.effectiveVersionCode(platform) == existing.effectiveVersionCode(platform)
        }

        private fun isStrictlyNewerManifest(
            candidate: ReleaseManifest,
            existing: ReleaseManifest,
            platform: UpdatePlatform,
        ): Boolean {
            return isRemoteNewer(
                remoteVersionCode = candidate.effectiveVersionCode(platform),
                remoteVersionName = candidate.effectiveVersion(platform),
                installedVersionCode = existing.effectiveVersionCode(platform),
                installedVersionName = existing.effectiveVersion(platform),
            )
        }

        fun evaluateUpdate(
            manifest: ReleaseManifest,
            installedVersionCode: Int,
            installedVersionName: String = "",
            platform: UpdatePlatform,
        ): UpdateEvaluation {
            val newer = isRemoteNewer(
                remoteVersionCode = manifest.effectiveVersionCode(platform),
                remoteVersionName = manifest.effectiveVersion(platform),
                installedVersionCode = installedVersionCode,
                installedVersionName = installedVersionName,
            )
            if (!newer) return UpdateEvaluation.UpToDate
            val artifact = manifest.artifactFor(platform)
            if (artifact == null || !artifact.isDownloadable()) {
                return UpdateEvaluation.MissingPlatformPackage(manifest)
            }
            return UpdateEvaluation.UpdateAvailable(manifest, artifact)
        }

        fun resolveInstallableUpdate(
            manifest: ReleaseManifest,
            installedVersionCode: Int,
            platform: UpdatePlatform,
            installedVersionName: String = "",
        ): PlatformReleaseArtifact? {
            return when (val eval = evaluateUpdate(manifest, installedVersionCode, installedVersionName, platform)) {
                is UpdateEvaluation.UpdateAvailable -> eval.artifact
                else -> null
            }
        }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 MB"
            val mb = bytes.toDouble() / (1024.0 * 1024.0)
            return if (mb >= 1.0) {
                val tenths = kotlin.math.round(mb * 10.0).toLong()
                "${tenths / 10}.${tenths % 10} MB"
            } else {
                val kb = (bytes / 1024L).coerceAtLeast(1L)
                "$kb KB"
            }
        }
    }
}
