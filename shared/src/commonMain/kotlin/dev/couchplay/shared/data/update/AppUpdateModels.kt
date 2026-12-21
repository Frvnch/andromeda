package dev.couchplay.shared.data.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Structured change categories shown in Andromeda's "What's New" update prompt.
 */
enum class ReleaseChangeCategory(val key: String) {
    FEATURE("feature"),
    OPTION("option"),
    PERFORMANCE("performance"),
    UI("ui"),
    FIX("fix"),
    ;

    fun label(isFrench: Boolean): String = when (this) {
        FEATURE -> if (isFrench) "Nouveauté" else "New Feature"
        OPTION -> if (isFrench) "Nouvelle option" else "New Option"
        PERFORMANCE -> "Performance"
        UI -> if (isFrench) "Interface" else "UI & Design"
        FIX -> if (isFrench) "Correctif" else "Bug Fix"
    }

    companion object {
        fun fromKey(raw: String): ReleaseChangeCategory? = when (raw.trim().lowercase()) {
            "feature", "feat", "new", "new_feature" -> FEATURE
            "option", "opt", "setting", "new_option" -> OPTION
            "performance", "perf", "speed" -> PERFORMANCE
            "ui", "design", "interface", "ux" -> UI
            "fix", "bug", "bugfix", "bug_fix", "hotfix" -> FIX
            else -> null
        }
    }
}

@Serializable
data class ReleaseChangeItem(
    val category: String = "fix",
    val en: String = "",
    val fr: String = "",
    val text: String = "",
) {
    fun resolvedCategory(): ReleaseChangeCategory =
        ReleaseChangeCategory.fromKey(category) ?: ReleaseChangeCategory.FIX

    fun localizedDescription(isFrench: Boolean): String {
        val preferred = if (isFrench) fr.trim() else en.trim()
        return preferred.ifBlank { en.trim() }.ifBlank { text.trim() }.ifBlank { fr.trim() }
    }
}

@Serializable
data class PlatformReleaseArtifact(
    val url: String = "",
    val downloadUrl: String = "",
    val dmgUrl: String = "",
    val installerUrl: String = "",
    val latestUrl: String = "",
    val version: String = "",
    val versionCode: Int = 0,
    val sha256: String = "",
    val signature: String = "",
    val sizeBytes: Long = 0L,
    val dmgSizeBytes: Long = 0L,
) {
    fun primaryDownloadUrl(): String =
        downloadUrl.trim()
            .ifBlank { url.trim() }
            .ifBlank { installerUrl.trim() }

    fun directFallbackUrl(): String =
        dmgUrl.trim()
            .ifBlank { installerUrl.trim() }
            .ifBlank { latestUrl.trim() }
            .ifBlank { primaryDownloadUrl() }

    fun isDownloadable(): Boolean {
        val u = primaryDownloadUrl()
        return isSafeDownloadUrl(u)
    }

    fun mergedWith(fallback: PlatformReleaseArtifact?): PlatformReleaseArtifact {
        if (fallback == null) return this
        return copy(
            url = url.ifBlank { fallback.url },
            downloadUrl = downloadUrl.ifBlank { fallback.downloadUrl.ifBlank { fallback.url } },
            dmgUrl = dmgUrl.ifBlank { fallback.dmgUrl },
            installerUrl = installerUrl.ifBlank { fallback.installerUrl },
            latestUrl = latestUrl.ifBlank { fallback.latestUrl },
            version = version.ifBlank { fallback.version },
            versionCode = if (versionCode > 0) versionCode else fallback.versionCode,
            sha256 = sha256.ifBlank { fallback.sha256 },
            signature = signature.ifBlank { fallback.signature },
            sizeBytes = if (sizeBytes > 0L) sizeBytes else fallback.sizeBytes,
            dmgSizeBytes = if (dmgSizeBytes > 0L) dmgSizeBytes else fallback.dmgSizeBytes,
        )
    }

    companion object {
        fun isSafeDownloadUrl(raw: String): Boolean {
            val u = raw.trim()
            return u.startsWith("https://") ||
                u.startsWith("http://127.0.0.1") ||
                u.startsWith("http://localhost")
        }
    }
}

@Serializable
data class ReleasePlatformsDto(
    val mac: PlatformReleaseArtifact? = null,
    val windows: PlatformReleaseArtifact? = null,
    val androidTv: PlatformReleaseArtifact? = null,
    @SerialName("darwin-aarch64")
    val darwinAarch64: PlatformReleaseArtifact? = null,
    @SerialName("darwin-x86_64")
    val darwinX86_64: PlatformReleaseArtifact? = null,
    @SerialName("windows-x86_64")
    val windowsX86_64: PlatformReleaseArtifact? = null,
)

/**
 * Cloud-hosted release manifest (`latest.json`) supporting BOTH Andromeda's structured
 * categorized EN/FR metadata AND standard native desktop updater schema keys
 * (`version`, `notes`, `pub_date`, `platforms.darwin-aarch64`, `platforms.windows-x86_64`,
 * plus `platforms.mac`, `platforms.windows`, and `platforms.androidTv`).
 */
@Serializable
data class ReleaseManifest(
    val version: String = "",
    val versionCode: Int = 0,
    val pub_date: String = "",
    val silent: Boolean = false,
    val notes: String = "",
    val changes: List<ReleaseChangeItem> = emptyList(),
    val platforms: ReleasePlatformsDto = ReleasePlatformsDto(),
) {
    fun resolvedChanges(): List<ReleaseChangeItem> {
        val structured = changes.filter { it.localizedDescription(false).isNotBlank() }
        if (structured.isNotEmpty()) return structured
        return parseTaggedNotes(notes)
    }

    fun artifactFor(platform: UpdatePlatform): PlatformReleaseArtifact? = when (platform) {
        UpdatePlatform.MAC -> {
            val archFallback = platforms.darwinAarch64 ?: platforms.darwinX86_64
            platforms.mac?.mergedWith(archFallback) ?: archFallback
        }
        UpdatePlatform.WINDOWS -> {
            val archFallback = platforms.windowsX86_64
            platforms.windows?.mergedWith(archFallback) ?: archFallback
        }
        UpdatePlatform.ANDROID_TV -> platforms.androidTv
    }

    fun effectiveVersion(platform: UpdatePlatform): String {
        val platArtifact = artifactFor(platform)
        val platCode = platArtifact?.versionCode ?: 0
        val platVer = platArtifact?.version?.trim().orEmpty()
        if (versionCode > 0 && platCode in 1 until versionCode && version.isNotBlank()) {
            return version.trim()
        }
        return platVer.takeIf { it.isNotBlank() } ?: version.trim()
    }

    fun effectiveVersionCode(platform: UpdatePlatform): Int {
        val platCode = artifactFor(platform)?.versionCode ?: 0
        return when {
            platCode > 0 && versionCode > 0 -> maxOf(platCode, versionCode)
            platCode > 0 -> platCode
            else -> versionCode
        }
    }

    /**
     * Generates a concise highlight summary pill from the categories included in this release.
     */
    fun summaryHighlightTag(isFrench: Boolean): String {
        val cats = resolvedChanges().map { it.resolvedCategory() }.toSet()
        if (cats.isEmpty()) {
            return if (isFrench) "Mise à jour disponible" else "Update Available"
        }
        val hasFeature = ReleaseChangeCategory.FEATURE in cats
        val hasOption = ReleaseChangeCategory.OPTION in cats
        val hasPerf = ReleaseChangeCategory.PERFORMANCE in cats
        val hasUi = ReleaseChangeCategory.UI in cats
        val hasFix = ReleaseChangeCategory.FIX in cats

        return when {
            hasFeature && hasPerf -> if (isFrench) "Nouveautés & Performance" else "New Features & Performance"
            hasFeature && hasUi -> if (isFrench) "Nouveautés & Interface" else "New Features & Design"
            hasFeature && hasOption -> if (isFrench) "Nouveautés & Options" else "New Features & Options"
            hasFeature && hasFix -> if (isFrench) "Nouveautés & Correctifs" else "New Features & Fixes"
            hasFeature -> if (isFrench) "Nouvelles fonctionnalités" else "New Features"
            hasPerf && hasUi -> if (isFrench) "Performance & Interface" else "Performance & Design"
            hasPerf && hasFix -> if (isFrench) "Performance & Stabilité" else "Performance & Stability"
            hasPerf -> if (isFrench) "Améliorations de performance" else "Performance Boost"
            hasOption && hasUi -> if (isFrench) "Options & Interface" else "New Options & Design"
            hasOption && hasFix -> if (isFrench) "Options & Correctifs" else "New Options & Fixes"
            hasOption -> if (isFrench) "Nouvelles options" else "New Options"
            hasUi && hasFix -> if (isFrench) "Interface & Stabilité" else "Design & Stability"
            hasUi -> if (isFrench) "Interface & Design" else "UI & Design Refresh"
            else -> if (isFrench) "Correctifs & Stabilité" else "Bug Fixes & Stability"
        }
    }

    companion object {
        private val TAGGED_LINE_REGEX = Regex("""^\[([a-zA-Z_-]+)]\s*(.+)$""")

        fun parseTaggedNotes(rawNotes: String): List<ReleaseChangeItem> {
            if (rawNotes.isBlank()) return emptyList()
            val out = mutableListOf<ReleaseChangeItem>()
            for (rawLine in rawNotes.lines()) {
                val cleaned = rawLine.trim().removePrefix("- ").removePrefix("* ").removePrefix("• ").trim()
                if (cleaned.isEmpty()) continue
                val m = TAGGED_LINE_REGEX.matchEntire(cleaned)
                if (m != null) {
                    val cat = ReleaseChangeCategory.fromKey(m.groupValues[1]) ?: ReleaseChangeCategory.FIX
                    val desc = m.groupValues[2].trim()
                    if (desc.isNotEmpty()) {
                        out += ReleaseChangeItem(category = cat.key, en = desc, text = desc)
                    }
                } else {
                    out += ReleaseChangeItem(category = ReleaseChangeCategory.FIX.key, en = cleaned, text = cleaned)
                }
            }
            return out
        }
    }
}

enum class UpdatePlatform {
    MAC,
    WINDOWS,
    ANDROID_TV,
}

@Serializable
data class UpdateCheckPersistence(
    val lastAutoCheckMs: Long = 0L,
    val snoozedVersionCode: Int = 0,
    val snoozedUntilMs: Long = 0L,
)

enum class UpdateInstallPhase {
    AVAILABLE,
    DOWNLOADING,
    VERIFYING,
    NEEDS_PERMISSION,
    INSTALLING,
    INSTALLED_GUIDED,
    ERROR,
}

data class AppUpdateUiState(
    val installedVersionName: String = "1.0.0",
    val installedVersionCode: Int = 3,
    val checking: Boolean = false,
    val lastCheckedMs: Long = 0L,
    val lastCheckMessage: String? = null,
    val lastCheckIsError: Boolean = false,
    val modalVisible: Boolean = false,
    val availableManifest: ReleaseManifest? = null,
    val targetArtifact: PlatformReleaseArtifact? = null,
    val fallbackDownloadUrl: String? = null,
    val phase: UpdateInstallPhase = UpdateInstallPhase.AVAILABLE,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val statusDetail: String = "",
    val errorMessage: String? = null,
    val guidedInstallMessage: String? = null,
) {
    val hasInstallableUpdate: Boolean
        get() = availableManifest != null && targetArtifact != null

    val progressFraction: Float?
        get() = if (totalBytes > 0L) {
            (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }

    val isBusy: Boolean
        get() = phase == UpdateInstallPhase.DOWNLOADING ||
            phase == UpdateInstallPhase.VERIFYING ||
            phase == UpdateInstallPhase.INSTALLING
}

data class UpdateProgressEvent(
    val phase: UpdateInstallPhase,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val detail: String = "",
)

sealed interface UpdateInstallOutcome {
    data class InstalledOrLaunched(val guidedMessage: String? = null) : UpdateInstallOutcome
    data object NeedsInstallPermission : UpdateInstallOutcome
    data class Error(val message: String, val fallbackUrl: String? = null) : UpdateInstallOutcome
}

interface PlatformAppUpdater {
    val platform: UpdatePlatform
    val installedVersionName: String
    val installedVersionCode: Int
    val manifestUrlOverride: String?
        get() = null
    val updatePublicKeySpkiB64: String?
        get() = null

    fun canInstallPackagesDirectly(): Boolean = true
    fun hasPendingDownloadedPackage(): Boolean = false
    fun openUnknownSourcesPermissionSettings(): Boolean = false
    fun openExternalUrl(url: String): Boolean = false

    suspend fun downloadAndInstall(
        manifest: ReleaseManifest,
        artifact: PlatformReleaseArtifact,
        onProgress: (UpdateProgressEvent) -> Unit,
    ): UpdateInstallOutcome

    /**
     * Optional desktop-only silent background update staging:
     * downloads and cryptographically verifies the package in the background with zero UI prompts,
     * ready to apply automatically on app exit via [applyStagedSilentUpdateOnExit].
     */
    suspend fun stageSilentUpdate(
        manifest: ReleaseManifest,
        artifact: PlatformReleaseArtifact,
    ): Boolean = false

    /**
     * Launches the detached swap/installer for a previously staged silent update when the app exits.
     * Safe to invoke from both window close and JVM shutdown hooks (implementations must be idempotent).
     */
    fun applyStagedSilentUpdateOnExit(): Boolean = false

    suspend fun resumeInstallAfterPermission(
        onProgress: (UpdateProgressEvent) -> Unit,
    ): UpdateInstallOutcome = UpdateInstallOutcome.Error("No downloaded update is waiting to install.")
}

object NoOpPlatformAppUpdater : PlatformAppUpdater {
    override val platform: UpdatePlatform = UpdatePlatform.MAC
    override val installedVersionName: String = "1.0.0"
    override val installedVersionCode: Int = 3

    override suspend fun downloadAndInstall(
        manifest: ReleaseManifest,
        artifact: PlatformReleaseArtifact,
        onProgress: (UpdateProgressEvent) -> Unit,
    ): UpdateInstallOutcome = UpdateInstallOutcome.Error("In-app updates are unavailable in this environment.")
}
