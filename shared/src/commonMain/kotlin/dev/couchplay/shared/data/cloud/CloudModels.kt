package dev.couchplay.shared.data.cloud

import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaSourceConfig
import dev.couchplay.shared.model.PlayerSettings
import dev.couchplay.shared.model.SimklProfileConfig
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.model.WatchProgress
import dev.couchplay.shared.model.HiddenCatalogRule
import kotlinx.serialization.Serializable

@Serializable
data class CloudProfileSnapshot(
    val playerSettings: PlayerSettings = PlayerSettings(),
    val preferences: UserPreferences = UserPreferences(),
    val progress: List<WatchProgress> = emptyList(),
    val simkl: SimklProfileConfig = SimklProfileConfig(),
    val customSources: List<MediaSourceConfig> = emptyList(),
)

@Serializable
data class SportsAddonDto(
    val id: String,
    val manifestUrl: String,
    val name: String,
    val version: String = "",
    val iconUrl: String? = null,
    val description: String = "",
    val enabled: Boolean = true,
    val resources: List<String> = emptyList(),
    val types: List<String> = emptyList(),
    val catalogCount: Int = 0,
    val catalogNames: List<String> = emptyList(),
    val supportsCatalog: Boolean = false,
    val supportsStream: Boolean = false,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class SportsManifestPreview(
    val manifestUrl: String,
    val name: String,
    val version: String = "",
    val iconUrl: String? = null,
    val description: String = "",
    val resources: List<String> = emptyList(),
    val types: List<String> = emptyList(),
    val catalogCount: Int = 0,
    val catalogNames: List<String> = emptyList(),
    val supportsCatalog: Boolean = false,
    val supportsStream: Boolean = false,
)

@Serializable
data class ImdbRatingDto(
    val rating: Double,
    val votes: Int = 0,
)

data class RuntimeConfigResult(
    val success: Boolean,
    val streamRoutingMode: String = "direct", // "direct" | "proxied"
    val hasTmdbKey: Boolean = false,
    val sportsAddons: List<SportsAddonDto> = emptyList(),
    val error: String = "",
)

data class AdminSportsAddonsResult(
    val success: Boolean,
    val manifest: SportsManifestPreview? = null,
    val sportsAddons: List<SportsAddonDto> = emptyList(),
    val error: String = "",
)

data class SignStreamResult(
    val success: Boolean,
    val proxiedUrl: String = "",
    val expiresInSec: Int = 0,
    val error: String = "",
    val statusCode: Int = 0,
)

data class BatchSignStreamsResult(
    val success: Boolean,
    val proxiedUrls: List<String?> = emptyList(),
    val expiresInSec: Int = 0,
    val error: String = "",
    val statusCode: Int = 0,
)

@Serializable
data class CloudSimklSecrets(
    val clientId: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAt: String = "",
) {
    val hasAny: Boolean
        get() = clientId.isNotBlank() || accessToken.isNotBlank() || refreshToken.isNotBlank()
}

@Serializable
data class AdminManagedUser(
    val id: String,
    val username: String,
    val avatarId: String? = null,
    val avatarColorHex: String = "#8AB4F8",
    val avatarImageUrl: String? = null,
    val status: String = "active", // "active" | "revoked"
    val role: String = "viewer",
    val usernameChangedAt: Long? = null,
    val canHostWatchParty: Boolean = false,
    val createdAt: Long = 0L,
    val lastCodeGeneratedAt: Long? = null,
    val lastRedeemedAt: Long? = null,
    val lastSyncedAt: Long? = null,
    val hasSimklConnected: Boolean = false,
    val simklUsername: String = "",
    val activeCode: String? = null,
    val latestCodeMasked: String? = null,
    val latestCodeUsed: Boolean = false,
    val latestCodeUsedAt: Long? = null,
    val latestCodeRevoked: Boolean = false,
)

@Serializable
data class CloudRedeemedUserInfo(
    val id: String,
    val username: String,
    val avatarId: String? = null,
    val avatarColorHex: String = "#8AB4F8",
    val avatarImageUrl: String? = null,
    val usernameChangedAt: Long? = null,
    val canHostWatchParty: Boolean = false,
    val lastCodeGeneratedAt: Long? = null,
    val lastSyncedAt: Long? = null,
)

data class AdminLoginResult(
    val success: Boolean,
    val adminToken: String = "",
    val hasTorboxKey: Boolean = false,
    val torboxUpdatedAt: Long? = null,
    val error: String = "",
)

@Serializable
data class CodeRequestItem(
    val id: String,
    val requesterName: String,
    val requestType: String = "new", // "new" | "returning"
    val note: String = "",
    val deviceName: String = "",
    val status: String = "pending",
    val createdAt: Long = 0L,
    val resolvedAt: Long? = null,
)

@Serializable
data class NotificationConfigDto(
    val enabled: Boolean = false,
    val channel: String = "none", // "webpush" | "sms" | "none"
    val subscribedCount: Int = 0,
    val deviceLabels: List<String> = emptyList(),
    val phoneSetupUrl: String = "",
    val ntfyTopic: String = "",
    val ntfyServerUrl: String = "",
)

data class AdminOverviewResult(
    val success: Boolean,
    val hasTorboxKey: Boolean = false,
    val torboxUpdatedAt: Long? = null,
    val hasTmdbKey: Boolean = false,
    val streamRoutingMode: String = "direct",
    val sportsAddons: List<SportsAddonDto> = emptyList(),
    val imdbRatingsLastSync: Long? = null,
    val notifications: NotificationConfigDto = NotificationConfigDto(),
    val pendingRequests: List<CodeRequestItem> = emptyList(),
    val users: List<AdminManagedUser> = emptyList(),
    val announcements: List<AdminAnnouncementDto> = emptyList(),
    val hiddenTitles: List<HiddenCatalogRule> = emptyList(),
    val feedbackUnreadCount: Int = 0,
    val feedbackOpenCount: Int = 0,
    val unauthorized: Boolean = false,
    val error: String = "",
)

@Serializable
data class FeedbackReportDto(
    val id: String,
    val userId: String = "",
    val username: String = "",
    val profileName: String = "",
    val category: String = "other",      // "bug" | "playback" | "live_sports" | "feature" | "other"
    val subject: String = "",
    val message: String = "",
    val platform: String = "android-tv", // "android-tv" | "macos" | "windows"
    val appVersion: String = "",
    val appLanguage: String = "en",
    val status: String = "open",         // "open" | "in_progress" | "resolved"
    val isRead: Boolean = false,
    val adminNote: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class FeedbackLatestSummaryDto(
    val id: String,
    val username: String = "",
    val profileName: String = "",
    val category: String = "other",
    val subject: String = "",
    val platform: String = "android-tv",
    val appVersion: String = "",
    val createdAt: Long = 0L,
)

data class SubmitFeedbackResult(
    val success: Boolean,
    val report: FeedbackReportDto? = null,
    val rateLimited: Boolean = false,
    val error: String = "",
)

data class AdminFeedbackListResult(
    val success: Boolean,
    val reports: List<FeedbackReportDto> = emptyList(),
    val unreadCount: Int = 0,
    val openCount: Int = 0,
    val activeCount: Int = -1,
    val resolvedCount: Int = -1,
    val totalCount: Int = 0,
    val unauthorized: Boolean = false,
    val error: String = "",
)

data class AdminFeedbackUnreadResult(
    val success: Boolean,
    val unreadCount: Int = 0,
    val openCount: Int = 0,
    val latestReport: FeedbackLatestSummaryDto? = null,
    val unauthorized: Boolean = false,
    val error: String = "",
)

data class AdminFeedbackMutateResult(
    val success: Boolean,
    val report: FeedbackReportDto? = null,
    val unreadCount: Int = 0,
    val openCount: Int = 0,
    val activeCount: Int = -1,
    val resolvedCount: Int = -1,
    val unauthorized: Boolean = false,
    val error: String = "",
)

data class AdminFeedbackToastState(
    val report: FeedbackLatestSummaryDto,
    val unreadCount: Int,
)

data class SubmitCodeRequestResult(
    val success: Boolean,
    val requestId: String = "",
    val notifiedPhone: Boolean = false,
    val message: String = "",
    val error: String = "",
)

data class AdminApproveRequestResult(
    val success: Boolean,
    val code: String = "",
    val user: AdminManagedUser? = null,
    val isExistingUser: Boolean = false,
    val error: String = "",
)

data class AdminNotificationSetupResult(
    val success: Boolean,
    val notifications: NotificationConfigDto = NotificationConfigDto(),
    val error: String = "",
)

data class AdminCreateUserResult(
    val success: Boolean,
    val code: String = "",
    val user: AdminManagedUser? = null,
    val error: String = "",
)

data class AdminGenerateCodeResult(
    val success: Boolean,
    val code: String = "",
    val lastCodeGeneratedAt: Long? = null,
    val user: AdminManagedUser? = null,
    val error: String = "",
)

data class RedeemInviteResult(
    val success: Boolean,
    val sessionToken: String = "",
    val isReturningUser: Boolean = false,
    val user: CloudRedeemedUserInfo? = null,
    val torboxApiKey: String = "",
    val profileState: CloudProfileSnapshot = CloudProfileSnapshot(),
    val simklSecrets: CloudSimklSecrets = CloudSimklSecrets(),
    val errorCode: String = "",
    val error: String = "",
)

data class PullCloudStateResult(
    val success: Boolean,
    val user: CloudRedeemedUserInfo? = null,
    val torboxApiKey: String = "",
    val profileState: CloudProfileSnapshot = CloudProfileSnapshot(),
    val simklSecrets: CloudSimklSecrets = CloudSimklSecrets(),
    val sessionRevoked: Boolean = false,
    val error: String = "",
)

data class CloudActionResult(
    val success: Boolean,
    val timestampMs: Long? = null,
    val error: String = "",
)

data class AdminUiState(
    val signedIn: Boolean = false,
    val loading: Boolean = false,
    val cloudBaseUrl: String = "",
    val hasTorboxKey: Boolean = false,
    val torboxUpdatedAt: Long? = null,
    val hasTmdbKey: Boolean = false,
    val streamRoutingMode: String = "direct", // "direct" | "proxied"
    val sportsAddons: List<SportsAddonDto> = emptyList(),
    val sportsAddonPreview: SportsManifestPreview? = null,
    val sportsAddonVerifying: Boolean = false,
    val imdbRatingsLastSync: Long? = null,
    val notifications: NotificationConfigDto = NotificationConfigDto(),
    val pendingRequests: List<CodeRequestItem> = emptyList(),
    val users: List<AdminManagedUser> = emptyList(),
    val announcements: List<AdminAnnouncementDto> = emptyList(),
    val announcementsLoading: Boolean = false,
    val hiddenTitles: List<HiddenCatalogRule> = emptyList(),
    val hiddenTitlesLoading: Boolean = false,
    val feedbackReports: List<FeedbackReportDto> = emptyList(),
    val feedbackLoading: Boolean = false,
    val feedbackUnreadCount: Int = 0,
    val feedbackOpenCount: Int = 0,
    val feedbackActiveCount: Int = 0,
    val feedbackResolvedCount: Int = 0,
    val feedbackFilterStatus: String = "all",
    val feedbackUnreadOnly: Boolean = false,
    val latestGeneratedCode: String? = null,
    val latestGeneratedForUsername: String? = null,
    val errorMessage: String = "",
    val statusMessage: String = "",
)

data class SeriesGraphEpisodeRating(
    val season: Int,
    val episode: Int,
    val rating: Double,
    val votes: Int = 0,
)

data class SeriesGraphAttribution(
    val text: String = "Series Graph",
    val icon: String = "",
    val url: String = "",
    val required: Boolean = true,
)

data class SeriesGraphShowRatings(
    val tmdbId: Int? = null,
    val notFound: Boolean = false,
    val showRating: Double? = null,
    val showVotes: Int = 0,
    val episodes: List<SeriesGraphEpisodeRating> = emptyList(),
    val attribution: SeriesGraphAttribution? = null,
) {
    private val lookupMap: Map<Long, SeriesGraphEpisodeRating> by lazy {
        episodes.associateBy { (it.season.toLong() shl 32) or (it.episode.toLong() and 0xFFFFFFFFL) }
    }

    fun ratingFor(season: Int, episode: Int): SeriesGraphEpisodeRating? =
        lookupMap[(season.toLong() shl 32) or (episode.toLong() and 0xFFFFFFFFL)]
}

enum class AiSearchMode {
    TYPO_FIX,
    RECOMMENDATIONS,
}

data class AiSearchResult(
    val mode: AiSearchMode = AiSearchMode.RECOMMENDATIONS,
    val correctedQuery: String? = null,
    val results: List<MediaItem> = emptyList(),
    val fallback: Boolean = false,
)

data class AiSearchBannerState(
    val mode: AiSearchMode,
    val query: String,
    val correctedQuery: String? = null,
)

@Serializable
data class UserFeedbackUpdateDto(
    val id: String,
    val category: String = "other",
    val subject: String = "",
    val status: String = "open",
    val adminNote: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class AdminAnnouncementDto(
    val id: String,
    val title: String,
    val message: String,
    val createdBy: String = "Admin",
    val createdAt: Long = 0L,
)

data class UpdateUsernameResult(
    val success: Boolean,
    val username: String = "",
    val usernameChangedAt: Long? = null,
    val nextAllowedAt: Long? = null,
    val remainingDays: Int = 0,
    val cooldownActive: Boolean = false,
    val error: String = "",
)

data class AdminUpdateUserResult(
    val success: Boolean,
    val user: AdminManagedUser? = null,
    val error: String = "",
)

data class AdminAnnouncementCreateResult(
    val success: Boolean,
    val announcement: AdminAnnouncementDto? = null,
    val error: String = "",
)
