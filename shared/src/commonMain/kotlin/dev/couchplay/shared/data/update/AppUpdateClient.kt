package dev.couchplay.shared.data.update

import dev.couchplay.shared.data.cloud.CloudAccountClient
import dev.couchplay.shared.platform.createPlatformHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

sealed interface ManifestFetchResult {
    data class Success(val manifest: ReleaseManifest) : ManifestFetchResult
    data class Failure(val reason: String, val offlineOrNetwork: Boolean = true) : ManifestFetchResult
}

/**
 * Fetches & evaluates Andromeda's cloud release manifest (`latest.json`).
 * Performs integer `versionCode` comparisons, 24-hour startup throttling, and 36-hour snoozing.
 */
class AppUpdateClient(
    private val http: HttpClient = createPlatformHttpClient(),
    private val fetchJsonOverride: (suspend (String) -> String)? = null,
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

    suspend fun fetchLatestManifest(manifestUrl: String): ManifestFetchResult = withContext(Dispatchers.Default) {
        if (manifestUrl.isBlank()) {
            return@withContext ManifestFetchResult.Failure("No update server URL configured.", offlineOrNetwork = false)
        }
        try {
            val body = if (fetchJsonOverride != null) {
                fetchJsonOverride.invoke(manifestUrl)
            } else {
                val response = http.get(manifestUrl) {
                    header("Accept", "application/json")
                    header("Cache-Control", "no-cache")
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
            if (manifest.version.isBlank() || manifest.versionCode <= 0) {
                return@withContext ManifestFetchResult.Failure(
                    reason = "Release manifest is missing version metadata.",
                    offlineOrNetwork = false,
                )
            }
            ManifestFetchResult.Success(manifest)
        } catch (t: Throwable) {
            ManifestFetchResult.Failure(
                reason = t.message?.takeIf { it.isNotBlank() } ?: "Unable to reach update server.",
                offlineOrNetwork = true,
            )
        }
    }

    companion object {
        const val AUTO_CHECK_INTERVAL_MS: Long = 24L * 60L * 60L * 1000L
        const val SNOOZE_DURATION_MS: Long = 36L * 60L * 60L * 1000L

        fun shouldRunAutoCheck(persistence: UpdateCheckPersistence, nowMs: Long): Boolean {
            if (persistence.lastAutoCheckMs <= 0L) return true
            return (nowMs - persistence.lastAutoCheckMs) >= AUTO_CHECK_INTERVAL_MS
        }

        fun isSnoozed(persistence: UpdateCheckPersistence, candidateVersionCode: Int, nowMs: Long): Boolean {
            return persistence.snoozedVersionCode == candidateVersionCode &&
                persistence.snoozedUntilMs > nowMs
        }

        fun resolveInstallableUpdate(
            manifest: ReleaseManifest,
            installedVersionCode: Int,
            platform: UpdatePlatform,
        ): PlatformReleaseArtifact? {
            if (manifest.versionCode <= installedVersionCode) return null
            val artifact = manifest.artifactFor(platform) ?: return null
            if (!artifact.isDownloadable()) return null
            return artifact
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
