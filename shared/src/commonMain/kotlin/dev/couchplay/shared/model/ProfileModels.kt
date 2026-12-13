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
data class UserPreferences(
    val contentLanguage: String = "en", // "en" | "fr"
    val uiLanguage: String = "en",      // "en" | "fr"
    val enabledCategories: Set<ContentCategory> = ContentCategory.entries.toSet(),
    val homeRowOrder: List<String> = DEFAULT_HOME_ROW_ORDER,
    val preferencesCompleted: Boolean = false,
    /** Null inherits platform default (ON for Android TV / Chromecast, OFF for Mac desktop). */
    val reduceAnimations: Boolean? = null,
    /** Optional Discover filter chip for Quebec French cinema (OFF by default). */
    val showQuebecFilmsFilter: Boolean = false,
    val enabledLiveSports: Set<String> = DEFAULT_ENABLED_LIVE_SPORTS,
    val favoriteSportsCountry: String? = null,
    val favoriteSportsTeamIds: Set<String> = emptySet(),
    val updatedAtMs: Long = currentTimeMillis(),
) {
    fun isCategoryEnabled(category: ContentCategory): Boolean = category in enabledCategories

    fun effectiveReduceAnimations(isTv: Boolean): Boolean = reduceAnimations ?: isTv

    fun tmdbLanguageTag(): String =
        if (uiLanguage.equals("fr", ignoreCase = true) || contentLanguage.equals("fr", ignoreCase = true)) {
            "fr-CA"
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
data class SubtitleStyleConfig(
    val fontSizeSp: Float = 24f,
    val textColorArgb: Long = 0xFFFFFFFF,
    val edgeType: Int = 1, // 0=none, 1=outline, 2=dropShadow
    val bgOpacity: Float = 0.35f,
    val bottomMarginPct: Float = 0.08f,
    val syncOffsetMs: Long = 0L,
)

@Serializable
data class PlayerSettings(
    val subtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig(),
    val preferredAudioLang: String = "eng",
    val preferredSubLang: String = "eng",
    val defaultSpeed: Float = 1.0f,
    val autoPlayNext: Boolean = true,
    val autoPlayCountdownSec: Int = 10,
    val suggestionsWhenPaused: Boolean = true,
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
    val clientIdStored: Boolean = false,
    val connected: Boolean = false,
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
