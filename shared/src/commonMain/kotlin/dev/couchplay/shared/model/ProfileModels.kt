package dev.couchplay.shared.model

import dev.couchplay.shared.data.update.UpdateCheckPersistence
import dev.couchplay.shared.platform.currentTimeMillis
import kotlinx.serialization.Serializable

@Serializable
enum class SourceType {
    STREMIO_ADDON,
    JELLYFIN,
    TORBOX,
    DEMO,
}

@Serializable
enum class ContentCategory {
    MOVIES,
    TV_SERIES,
    ANIME,
    DOCUMENTARY,
    LIVE_SPORTS,
    ANIMATION,
}

@Serializable
enum class CustomRowMediaType {
    MOVIES,
    TV_SHOWS,
    BOTH,
}

@Serializable
data class CustomHomeRow(
    val id: String,
    val title: String,
    val mediaType: CustomRowMediaType = CustomRowMediaType.BOTH,
    val genreId: Int? = null,
    val quebecOnly: Boolean = false,
    val streamingProviderId: String? = null,
    val moodPresetId: String? = null,
    val sortOption: String = "MOST_POPULAR",
)

@Serializable
enum class NotificationFrequency {
    INSTANT,
    FREQUENT,
    DAILY,
    QUIET,
}

@Serializable
enum class AppNotificationCategory {
    NEW_EPISODE,
    NEW_FILM_RELEASE,
    WATCH_PARTY,
    FUN_RECOMMENDATION,
    ADMIN_UPDATE,
}

@Serializable
data class NotificationPreferences(
    val frequency: NotificationFrequency = NotificationFrequency.FREQUENT,
    val enableNewEpisodes: Boolean = true,
    val enableNewFilmReleases: Boolean = true,
    val enableWatchParty: Boolean = true,
    val enableFunRecommendations: Boolean = true,
    val enableAdminUpdates: Boolean = true,
) {
    fun isCategoryEnabled(category: AppNotificationCategory): Boolean = when (category) {
        AppNotificationCategory.NEW_EPISODE -> enableNewEpisodes
        AppNotificationCategory.NEW_FILM_RELEASE -> enableNewFilmReleases
        AppNotificationCategory.WATCH_PARTY -> enableWatchParty
        AppNotificationCategory.FUN_RECOMMENDATION -> enableFunRecommendations
        AppNotificationCategory.ADMIN_UPDATE -> enableAdminUpdates
    }
}

@Serializable
data class AppNotificationItem(
    val id: String,
    val category: AppNotificationCategory,
    val title: String,
    val subtitle: String = "",
    val body: String = "",
    val badgeLabel: String = "",
    val posterUrl: String? = null,
    val mediaItem: MediaItem? = null,
    val createdAtMs: Long = currentTimeMillis(),
    val isReleased: Boolean = true,
)

@Serializable
data class SavedAccentSwatchOverride(
    val slotIndex: Int,
    val name: String,
    val hex: String,
)

@Serializable
data class SavedSimklListRef(
    val listId: Long,
    val sourceUrl: String = "",
    val title: String = "",
    val addedAtMs: Long = currentTimeMillis(),
)

@Serializable
data class UserPreferences(
    val localMovieWatchDates: Map<String, Set<Long>> = emptyMap(),
    val localEpisodeRewatchDates: Map<String, Set<Long>> = emptyMap(),
    val localWatchStatuses: Map<String, WatchStatus> = emptyMap(),
    val caughtUpDates: Map<String, String> = emptyMap(),
    val contentLanguage: String = "en", // "en" | "fr"
    val uiLanguage: String = "en",      // "en" | "fr"
    val enabledCategories: Set<ContentCategory> = ContentCategory.entries.toSet(),
    // A navigation preference only. Provider sessions and the LIVE library stay on device.
    val showLiveTab: Boolean = true,
    val liveLibrary: LiveLibrary? = null,
    val homeRowOrder: List<String> = DEFAULT_HOME_ROW_ORDER,
    val hiddenHomeRowIds: Set<String> = emptySet(),
    val customHomeRows: List<CustomHomeRow> = emptyList(),
    val addedSimklLists: List<SavedSimklListRef> = emptyList(),
    val hiddenSimklListIds: Set<Long> = emptySet(),
    val notificationPreferences: NotificationPreferences = NotificationPreferences(),
    val readAppNotificationIds: Set<String> = emptySet(),
    val clearedAppNotificationIds: Set<String> = emptySet(),
    val preferencesCompleted: Boolean = false,
    /** Null inherits platform default (ON for Android TV / Chromecast, OFF for Mac desktop). */
    val reduceAnimations: Boolean? = null,
    /** Optional Discover filter chip for Quebec French cinema (OFF by default). */
    val showQuebecFilmsFilter: Boolean = false,
    /** Hides movies and TV shows released before 1995 across Home, Discover, Brands, and recommendations (Search unaffected). */
    val hideMoviesBefore1995: Boolean = false,
    /** Routes TorBox API, Torrentio/Comet lookups, and TorBox video streams via Andromeda's Cloudflare Worker. */
    val hideIpEnabled: Boolean = true,
    val enabledLiveSports: Set<String> = DEFAULT_ENABLED_LIVE_SPORTS,
    val favoriteSportsCountry: String? = null,
    val favoriteSportsTeamIds: Set<String> = emptySet(),
    /** Selected vibrant UI accent hex (Solar Amber default; Crimson, Violet, Emerald, Amber, Cyan, White). */
    val accentColorHex: String = "#F59E0B",
    /** User-saved named accent swatches replacing quick-swatch slots (revertable per slot or all). */
    val customAccentSwatches: List<SavedAccentSwatchOverride> = emptyList(),
    /** Cloud-synced tombstones for titles explicitly removed from Continue Watching (key -> dismissedAtMs). */
    val dismissedContinueWatching: Map<String, Long> = emptyMap(),
    val updatedAtMs: Long = currentTimeMillis(),
) {
    fun isCategoryEnabled(category: ContentCategory): Boolean = category in enabledCategories

    fun effectiveReduceAnimations(isTv: Boolean): Boolean = reduceAnimations ?: isTv

    fun tmdbLanguageTag(): String =
        if (uiLanguage.equals("fr", ignoreCase = true) || contentLanguage.equals("fr", ignoreCase = true)) {
            "fr-FR"
        } else {
            "en-US"
        }

    fun normalizedEnabledLiveSports(): Set<String> =
        enabledLiveSports.mapNotNull { raw ->
            when {
                raw.equals("Motorsport", ignoreCase = true) || raw.equals("Motorsports", ignoreCase = true) -> "Motorsports"
                else -> ALLOWED_LIVE_SPORTS.firstOrNull { it.equals(raw, ignoreCase = true) }
            }
        }.toSet()

    fun orderedEnabledLiveSports(): List<String> {
        val enabled = normalizedEnabledLiveSports()
        return ALLOWED_LIVE_SPORTS.filter { it in enabled }
    }

    companion object {
        const val SPORT_HOCKEY = "Hockey"
        const val SPORT_BASKETBALL = "Basketball"
        const val SPORT_FOOTBALL = "Football"
        const val SPORT_MOTORSPORTS = "Motorsports"
        const val SPORT_MMA_BOXING = "MMA & Boxing"
        const val SPORT_BASEBALL = "Baseball"
        const val SPORT_TENNIS = "Tennis"
        const val SPORT_SOCCER = "Soccer"

        val ALLOWED_LIVE_SPORTS = listOf(
            SPORT_HOCKEY,
            SPORT_BASKETBALL,
            SPORT_FOOTBALL,
            SPORT_MOTORSPORTS,
            SPORT_MMA_BOXING,
            SPORT_BASEBALL,
            SPORT_TENNIS,
            SPORT_SOCCER,
        )

        val TEAM_LIVE_SPORTS = setOf(
            SPORT_HOCKEY,
            SPORT_BASKETBALL,
            SPORT_FOOTBALL,
            SPORT_BASEBALL,
            SPORT_SOCCER,
        )

        val DEFAULT_ENABLED_LIVE_SPORTS = ALLOWED_LIVE_SPORTS.toSet()

        const val ROW_CONTINUE_WATCHING = "home_continue_watching"
        const val ROW_SIMKL_RECOMMENDATIONS = "home_simkl_recommendations"
        const val ROW_LIVE_SPORTS_NOW = "home_live_sports_now"
        const val ROW_UPCOMING_AIRING = "home_upcoming_airing"
        const val ROW_TRENDING_MOVIES = "home_trending_movies"
        const val ROW_TRENDING_SERIES = "home_trending_series"
        const val ROW_TOP_RATED = "home_top_rated"
        const val ROW_SCI_FI = "home_scifi_fantasy"
        const val ROW_ACTION = "home_action_thriller"
        const val ROW_ANIMATION = "home_animation"
        const val ROW_ANIME = "home_anime"
        const val ROW_DOCUMENTARY = "home_documentary"

        val DEFAULT_HOME_ROW_ORDER = listOf(
            ROW_CONTINUE_WATCHING,
            ROW_SIMKL_RECOMMENDATIONS,
            ROW_UPCOMING_AIRING,
            ROW_TRENDING_MOVIES,
            ROW_TRENDING_SERIES,
            ROW_TOP_RATED,
            ROW_SCI_FI,
            ROW_ACTION,
            ROW_ANIMATION,
            ROW_ANIME,
            ROW_DOCUMENTARY,
        )
    }
}

@Serializable
data class UserProfile(
    val id: String,
    val name: String,
    val avatarId: String? = null,
    val avatarColorHex: String = "#FFAC30",
    val avatarImagePath: String? = null,
    val isOwner: Boolean = false,
    val isAdmin: Boolean = false,
    val canHostWatchParty: Boolean = false,
    val usernameChangedAt: Long? = null,
    val cloudUserId: String? = null,
    val lastCloudSyncMs: Long = 0L,
    val createdAtMs: Long = currentTimeMillis(),
    val updatedAtMs: Long = currentTimeMillis(),
)

@Serializable
data class WatchProgress(
    val canonicalId: String,
    val mediaType: MediaType,
    val title: String,
    val episodeTitle: String = "",
    val season: Int = 0,
    val episode: Int = 0,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val completed: Boolean = false,
    val isRewatch: Boolean = false,
    val rewatchStartedAtMs: Long = 0L,
    val previouslyWatched: Boolean = false,
    val sourceId: String = "",
    val streamUrlHint: String = "",
    val imdbId: String? = null,
    val tmdbId: String? = null,
    val updatedAtMs: Long = currentTimeMillis(),
) {
    fun progressFraction(): Float {
        if (durationMs <= 0L) return 0f
        return (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    fun itemProgressKey(): String = if (mediaType == MediaType.SERIES && season > 0 && episode > 0) {
        "$canonicalId:S${season}E${episode}"
    } else {
        canonicalId
    }
}

@Serializable
data class ShowTrackPreference(
    val audioLang: String? = null,
    val audioLabelHint: String? = null,
    val subtitleLang: String? = null,
    val subtitlesOff: Boolean = false,
    val preferredStreamId: String? = null,
    val preferredServerGroupKey: String? = null,
    val preferredQuality: String? = null,
)

@Serializable
data class SubtitleStyleConfig(
    val fontSizeSp: Float = 18f, // Small default
    val textColorArgb: Long = 0xFFFFFFFF, // White default
    val edgeType: Int = 1, // 0=none, 1=outline, 2=dropShadow
    val bgOpacity: Float = 0.35f, // Soft default
    val bottomMarginPct: Float = 0.08f,
    val syncOffsetMs: Long = 0L,
    val oneLineSubtitles: Boolean = true, // One-line default ON
)

@Serializable
data class PlayerSettings(
    val subtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig(),
    val preferredAudioLang: String = "eng",
    val preferredSubLang: String = "off",
    val defaultSpeed: Float = 1.0f,
    val autoPlayNext: Boolean = true,
    val autoPlayCountdownSec: Int = 10,
    val suggestionsWhenPaused: Boolean = true,
    /** Desktop (macOS/Windows) shows the Pause X-Ray Cast Strip by default; Android TV gates it behind this toggle (default OFF). */
    val showPauseCastStripOnTv: Boolean = false,
    /** Per-show Audio & Subtitle memory keyed by show canonical/tmdb ID (global default applies first when absent). */
    val showTrackMemory: Map<String, ShowTrackPreference> = emptyMap(),
    val preferredQuality: String = "1080p", // "4K" | "1080p" | "720p" | "480p" | "360p"
    val accentColorHex: String = "#E50914",
    val updatedAtMs: Long = currentTimeMillis(),
)

@Serializable
data class MediaSourceConfig(
    val id: String,
    val type: SourceType,
    val name: String,
    val baseUrl: String,
    val enabled: Boolean = true,
    val priority: Int = 100,
    val jellyfinUserId: String = "",
    val jellyfinTokenKey: String = "",
    val torboxTokenKey: String = "",
    val torboxUserEmail: String = "",
    val sortOrder: Int = 0,
    val updatedAtMs: Long = currentTimeMillis(),
)

@Serializable
data class SimklProfileConfig(
    val enabled: Boolean = false,
    val autoMark: Boolean = false,
    val thresholdPct: Int = 85,
    val autoDismissSec: Int = 20,
    val username: String = "",
    val accountPlan: String? = null,
    val clientIdStored: Boolean = false,
    val connected: Boolean = false,
    val localWatchedBackfilledAtMs: Long = 0L,
    val updatedAtMs: Long = currentTimeMillis(),
)

@Serializable
data class ProfileDataState(
    val profile: UserProfile,
    val progress: List<WatchProgress> = emptyList(),
    val playerSettings: PlayerSettings = PlayerSettings(),
    val preferences: UserPreferences = UserPreferences(),
    val sources: List<MediaSourceConfig> = emptyList(),
    val simkl: SimklProfileConfig = SimklProfileConfig(),
)

@Serializable
data class AppStoreRoot(
    val version: Int = 2,
    val activeProfileId: String = "",
    val profiles: List<ProfileDataState> = emptyList(),
    val onboardingCompleted: Boolean = true,
    val cloudBaseUrl: String = "",
    val preservedGlobalSources: List<MediaSourceConfig> = emptyList(),
    val updateCheck: UpdateCheckPersistence = UpdateCheckPersistence(),
)
