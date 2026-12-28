package dev.couchplay.shared.model

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlin.concurrent.Volatile

@Serializable
enum class MediaType {
    MOVIE,
    SERIES,
}

enum class SourceCapability {
    CATALOG,
    SEARCH,
    META,
    STREAMS,
    SUBTITLES,
}

@Immutable
@Serializable
data class MediaItem(
    val id: String,
    val sourceId: String,
    val type: MediaType,
    val title: String,
    val year: Int? = null,
    val rating: Double? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val logoUrl: String? = null,
    val overview: String = "",
    val genres: List<String> = emptyList(),
    val imdbId: String? = null,
    val tmdbId: String? = null,
    val simklId: Long? = null,
    val runtimeMinutes: Int? = null,
    val trailerYoutubeId: String? = null,
    val releaseDate: String? = null,
    val isUnreleased: Boolean = false,
    val badgeLabel: String? = null,
    val isNewSeason: Boolean = false,
    val isAnime: Boolean = false,
    val isDocumentary: Boolean = false,
    val isLiveEvent: Boolean = false,
    val isLiveNow: Boolean = false,
    val sportCategory: String? = null,
    val startTimeEpochMs: Long? = null,
    val startTimeLabel: String? = null,
    val playlistRank: Int? = null,
    val originalLanguage: String? = null,
    val lastWatchedAt: String? = null,
    val addedToListAt: String? = null,
    val upcomingSeason: Int = 0,
    val upcomingEpisode: Int = 0,
    val movieRewatchIds: Set<Long> = emptySet(),
) {
    val isNewEpisode: Boolean get() = type == MediaType.SERIES && !isUnreleased && upcomingEpisode > 1

    fun sameMovie(other: MediaItem): Boolean = type == MediaType.MOVIE && other.type == type &&
        (canonicalKey() == other.canonicalKey() ||
            (!imdbId.isNullOrBlank() && imdbId == other.imdbId) ||
            (!tmdbId.isNullOrBlank() && tmdbId == other.tmdbId) ||
            (simklId != null && simklId > 0L && simklId == other.simklId))

    fun sameSeries(other: MediaItem): Boolean = type == MediaType.SERIES && other.type == type &&
        ((simklId != null && simklId > 0 && simklId == other.simklId) ||
            (!imdbId.isNullOrBlank() && imdbId == other.imdbId) ||
            (!tmdbId.isNullOrBlank() && tmdbId == other.tmdbId) || canonicalKey() == other.canonicalKey())

    fun canonicalKey(): String = when {
        !imdbId.isNullOrBlank() -> imdbId
        !tmdbId.isNullOrBlank() -> "tmdb:$tmdbId"
        else -> id
    }

    fun isAnimationGenre(): Boolean =
        genres.any { it.equals("Animation", ignoreCase = true) }
}

// This planned TMDB entry can be incorrectly matched to streams for the original film.
internal const val WAR_MACHINE_SEQUEL_TMDB_ID = "1707175"

@Serializable
data class HiddenCatalogRule(
    val id: String = "",
    val tmdbId: String = "",
    val imdbId: String = "",
    val title: String = "",
    val mediaType: String = "", // "" (any) | "movie" | "series"
    val reason: String = "",
    val createdAt: Long = 0L,
    val builtIn: Boolean = false,
)

/**
 * Global catalog blocklist combining built-in placeholder exclusions with live rules synced
 * from Andromeda Cloud (`/v1/catalog/hidden-titles`), so admins can remove unwanted entries
 * across TMDB, Simkl, Search, and Recommendations without shipping a client app update.
 */
object HiddenCatalogRegistry {
    private val builtInRules: List<HiddenCatalogRule> = listOf(
        HiddenCatalogRule(
            id = "builtin_war_machine_sequel",
            tmdbId = WAR_MACHINE_SEQUEL_TMDB_ID,
            title = "Untitled War Machine Sequel",
            mediaType = "movie",
            reason = "Planned placeholder entry",
            builtIn = true,
        ),
        HiddenCatalogRule(
            id = "builtin_helldivers_2028",
            title = "Helldivers",
            reason = "Far-future unreleased placeholder",
            builtIn = true,
        ),
    )

    @Volatile
    private var dynamicRulesSnapshot: List<HiddenCatalogRule> = emptyList()

    private val _dynamicRules = MutableStateFlow<List<HiddenCatalogRule>>(emptyList())
    val dynamicRules: StateFlow<List<HiddenCatalogRule>> = _dynamicRules.asStateFlow()

    fun updateDynamicRules(rules: List<HiddenCatalogRule>) {
        val cleaned = rules.filter {
            it.tmdbId.isNotBlank() || it.imdbId.isNotBlank() || it.title.isNotBlank()
        }
        dynamicRulesSnapshot = cleaned
        _dynamicRules.value = cleaned
    }

    fun allRules(): List<HiddenCatalogRule> = builtInRules + dynamicRulesSnapshot

    fun matches(item: MediaItem): Boolean = matchesRaw(
        type = item.type,
        tmdbId = item.tmdbId ?: item.id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:"),
        imdbId = item.imdbId ?: item.id.takeIf { it.startsWith("tt") },
        title = item.title,
    )

    fun matchesRaw(
        type: MediaType?,
        tmdbId: String?,
        imdbId: String?,
        title: String?,
    ): Boolean {
        val cleanTmdb = tmdbId?.trim()?.removePrefix("tmdb:")?.takeIf { it.isNotBlank() }
        val cleanImdb = imdbId?.trim()?.lowercase()?.takeIf { it.startsWith("tt") }
        val cleanTitle = title?.trim()?.takeIf { it.isNotBlank() }
        for (rule in allRules()) {
            val ruleType = rule.mediaType.trim().lowercase()
            if (ruleType.isNotEmpty() && type != null) {
                val typeMatches = when (ruleType) {
                    "movie" -> type == MediaType.MOVIE
                    "series", "tv" -> type == MediaType.SERIES
                    else -> true
                }
                if (!typeMatches) continue
            }
            val ruleTmdb = rule.tmdbId.trim().removePrefix("tmdb:")
            if (ruleTmdb.isNotEmpty() && cleanTmdb != null && ruleTmdb == cleanTmdb) return true
            val ruleImdb = rule.imdbId.trim().lowercase()
            if (ruleImdb.isNotEmpty() && cleanImdb != null && ruleImdb == cleanImdb) return true
            val ruleTitle = rule.title.trim()
            if (ruleTitle.isNotEmpty() && cleanTitle != null && ruleTitle.equals(cleanTitle, ignoreCase = true)) {
                return true
            }
        }
        return false
    }
}

internal fun MediaItem.isHiddenCatalogPlaceholder(): Boolean =
    HiddenCatalogRegistry.matches(this)

internal fun MediaItem.isFutureUnreleased(todayIso: String): Boolean {
    if (isUnreleased) return true
    if (isNewEpisode || isNewSeason) return false
    val rd = releaseDate?.takeIf { it.length == 10 }
    if (rd != null && todayIso.length == 10 && rd > todayIso) return true
    val todayYear = todayIso.take(4).toIntOrNull()
    if (rd == null && year != null && todayYear != null && year > todayYear) return true
    return false
}

internal fun isFutureUnreleasedTestBridge(item: MediaItem, todayIso: String): Boolean =
    item.isFutureUnreleased(todayIso)

@Immutable
@Serializable
data class Episode(
    val id: String,
    val season: Int,
    val episode: Int,
    val title: String,
    val overview: String = "",
    val thumbnailUrl: String? = null,
    val released: String? = null,
    val runtimeMinutes: Int? = null,
)

@Serializable
data class Season(
    val number: Int,
    val name: String,
    val episodes: List<Episode>,
)

@Serializable
data class TrailerInfo(
    val youtubeId: String,
    val title: String = "Official Trailer",
)

@Serializable
enum class MediaSegmentType {
    RECAP,
    INTRO,
    CREDITS,
    PREVIEW,
}

@Serializable
data class MediaSegment(
    val type: MediaSegmentType,
    val startMs: Long,
    val endMs: Long,
)

@Serializable
data class MultiSourceRatings(
    val fallback: Boolean = true,
    val imdbScore: Double? = null,
    val imdbVotes: Int? = null,
    val rtCritics: Int? = null,
    val rtAudience: Int? = null,
    val metacriticScore: Int? = null,
    val tmdbScore: Double? = null,
) {
    fun hasAnyExtraRating(): Boolean =
        imdbScore != null || rtCritics != null || rtAudience != null || metacriticScore != null
}

@Immutable
@Serializable
data class CastMember(
    val id: Int,
    val name: String,
    val role: String = "",
    val profileUrl: String? = null,
    val isDirectorOrCreator: Boolean = false,
)

@Serializable
data class MovieCollectionInfo(
    val id: Int,
    val name: String,
    val parts: List<MediaItem> = emptyList(),
)

@Serializable
data class PersonFilmography(
    val id: Int,
    val name: String,
    val knownForDepartment: String = "",
    val birthday: String? = null,
    val placeOfBirth: String? = null,
    val biography: String = "",
    val profileUrl: String? = null,
    val knownFor: List<MediaItem> = emptyList(),
    val movies: List<MediaItem> = emptyList(),
    val series: List<MediaItem> = emptyList(),
)

@Serializable
data class MediaDetail(
    val item: MediaItem,
    val seasons: List<Season> = emptyList(),
    val cast: List<String> = emptyList(),
    val director: String? = null,
    val certification: String? = null,
    val trailers: List<TrailerInfo> = emptyList(),
    val castMembers: List<CastMember> = emptyList(),
    val collection: MovieCollectionInfo? = null,
    val similarItems: List<MediaItem> = emptyList(),
    val showStatus: String? = null,
)

@Serializable
data class SubtitleTrackOption(
    val id: String,
    val language: String,
    val label: String,
    val url: String,
    val mimeType: String = "text/vtt",
)

@Serializable
data class StreamSource(
    val id: String,
    val providerId: String,
    val providerName: String,
    val title: String,
    val description: String = "",
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val qualityTag: String = "",
    val sizeTag: String = "",
    val codecTag: String = "",
    val isHls: Boolean = false,
    val isLive: Boolean = false,
    val isDirectPlayable: Boolean = true,
    val externalSubtitles: List<SubtitleTrackOption> = emptyList(),
    // Parsed clean UI metadata (Spec §11.2)
    val displayServerName: String = "",
    val serverGroupKey: String = "",
    val isCached: Boolean = false,
    val audioLanguage: String = "",
    val audioChannels: String = "",
    val hdrTag: String = "",
    val fpsTag: String = "",
    val seeders: Int? = null,
    val hasSubtitles: Boolean = false,
    val forcedSubtitlesLabel: String = "",
    val torboxCloudKind: String = "",
    val torboxContainerId: Long = 0L,
    val torboxFileId: Long = 0L,
    val isTorBox: Boolean = false,
    val isCamRip: Boolean = false,
    val isTrailerOrClip: Boolean = false,
    val hasExplicitCleanSource: Boolean = false,
    val hasTrustedDigitalSource: Boolean = false,
)

@Serializable
data class StreamServerGroup(
    val groupKey: String,
    val displayName: String,
    val isCached: Boolean,
    val audioLanguage: String = "",
    val audioChannels: String = "",
    val hdrTag: String = "",
    val fpsTag: String = "",
    val seeders: Int? = null,
    val hasSubtitles: Boolean = false,
    val forcedSubtitlesLabel: String = "",
    val isCamRip: Boolean = false,
    val variants: List<StreamSource>,
) {
    val availableQualities: List<String>
        get() = variants.map { it.qualityTag.ifBlank { "Auto" } }.distinct()

    fun bestVariantFor(preferredQuality: String): StreamSource {
        val rankOrder = listOf("4K", "1080p", "720p", "480p", "360p")
        val normalized = preferredQuality.trim()
        if (normalized.isEmpty() || normalized.equals("Auto", ignoreCase = true) ||
            normalized.startsWith("Auto", ignoreCase = true)
        ) {
            for (q in rankOrder) {
                variants.firstOrNull { it.qualityTag.equals(q, ignoreCase = true) }?.let { return it }
            }
            return variants.first()
        }
        val targetIdx = rankOrder.indexOfFirst { it.equals(normalized, ignoreCase = true) }
        if (targetIdx >= 0) {
            variants.firstOrNull { it.qualityTag.equals(normalized, ignoreCase = true) }?.let { return it }
            // Fallback to next lower, then higher
            for (i in (targetIdx + 1) until rankOrder.size) {
                variants.firstOrNull { it.qualityTag.equals(rankOrder[i], ignoreCase = true) }?.let { return it }
            }
            for (i in (targetIdx - 1) downTo 0) {
                variants.firstOrNull { it.qualityTag.equals(rankOrder[i], ignoreCase = true) }?.let { return it }
            }
        }
        return variants.first()
    }
}

@Immutable
@Serializable
data class CatalogRow(
    val id: String,
    val title: String,
    val sourceId: String,
    val items: List<MediaItem>,
    val mediaType: MediaType? = null,
)

@Immutable
@Serializable
data class EpisodeKey(
    val season: Int,
    val episode: Int,
) : Comparable<EpisodeKey> {
    override fun compareTo(other: EpisodeKey): Int =
        compareValuesBy(this, other, { it.season }, { it.episode })
}

@Serializable
data class ShowWatchedHistory(
    val simklId: Long? = null,
    val imdbId: String? = null,
    val tmdbId: String? = null,
    val canonicalId: String? = null,
    val title: String = "",
    val year: Int? = null,
    val watchedEpisodes: Set<EpisodeKey> = emptySet(),
    val allAiredCompleted: Boolean = false,
    val lastSeason: Int = 0,
    val lastEpisode: Int = 0,
    val nextSeason: Int = 0,
    val nextEpisode: Int = 0,
    val lastWatchedAt: String = "",
)

@Serializable
data class WatchedTitleRecord(
    val type: MediaType,
    val title: String,
    val year: Int? = null,
    val imdbId: String? = null,
    val tmdbId: String? = null,
    val simklId: Long? = null,
    val canonicalId: String? = null,
)

/**
 * Fast O(1) lookup index of movies & shows the user has already watched (from Simkl completed/caught-up
 * + local Andromeda watch completion history). Keeps Movies and Series strictly separated so a movie
 * never falsely marks a TV show of the same name (or vice versa), and guards title matches by year.
 */
data class WatchedIndex(
    val movieImdbIds: Set<String> = emptySet(),
    val movieTmdbIds: Set<String> = emptySet(),
    val movieSimklIds: Set<Long> = emptySet(),
    val movieCanonicalIds: Set<String> = emptySet(),
    val movieTitleYears: Set<String> = emptySet(),
    val movieYearlessTitles: Set<String> = emptySet(),
    val showImdbIds: Set<String> = emptySet(),
    val showTmdbIds: Set<String> = emptySet(),
    val showSimklIds: Set<Long> = emptySet(),
    val showCanonicalIds: Set<String> = emptySet(),
    val showTitleYears: Set<String> = emptySet(),
    val showYearlessTitles: Set<String> = emptySet(),
    val showHistories: List<ShowWatchedHistory> = emptyList(),
) {
    fun showHistoryFor(item: MediaItem): ShowWatchedHistory? {
        if (item.type != MediaType.SERIES || showHistories.isEmpty()) return null
        val itemImdb = item.imdbId?.takeIf { it.startsWith("tt") } ?: item.id.takeIf { it.startsWith("tt") }
        val itemTmdb = item.tmdbId?.takeIf { it.isNotBlank() }
            ?: item.id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")
        val itemSimkl = item.simklId?.takeIf { it > 0L }
            ?: item.id.removePrefix("simkl_tv_").removePrefix("simkl_").toLongOrNull()?.takeIf { it > 0L }
        val itemCanon = item.canonicalKey()
        val itemNormTitle = normalizeTitleKey(item.title)

        val matched = showHistories.filter { h ->
            val hImdb = h.imdbId?.takeIf { it.startsWith("tt") } ?: h.canonicalId?.takeIf { it.startsWith("tt") }
            val hTmdb = h.tmdbId?.takeIf { it.isNotBlank() }
                ?: h.canonicalId?.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")
            val hSimkl = h.simklId?.takeIf { it > 0L }
                ?: h.canonicalId?.removePrefix("simkl_tv_")?.removePrefix("simkl_")?.toLongOrNull()?.takeIf { it > 0L }
            val hNorm = normalizeTitleKey(h.title)
            when {
                itemImdb != null && hImdb != null && itemImdb.equals(hImdb, ignoreCase = true) -> true
                itemTmdb != null && hTmdb != null && itemTmdb == hTmdb -> true
                itemSimkl != null && hSimkl != null && itemSimkl == hSimkl -> true
                !h.canonicalId.isNullOrBlank() && (h.canonicalId == item.id || h.canonicalId == itemCanon) -> true
                itemNormTitle.isNotBlank() && hNorm.isNotBlank() && itemNormTitle == hNorm -> {
                    val iy = item.year
                    val hy = h.year
                    if (iy != null && hy != null && iy > 1900 && hy > 1900) {
                        kotlin.math.abs(iy - hy) <= 1
                    } else {
                        itemNormTitle.length >= 4
                    }
                }
                else -> false
            }
        }
        if (matched.isEmpty()) return null
        if (matched.size == 1) return matched.first()

        val mergedEps = LinkedHashSet<EpisodeKey>()
        var allCompleted = false
        var bestLastS = 0
        var bestLastE = 0
        var bestNextS = 0
        var bestNextE = 0
        var bestLastAt = ""
        var simklId: Long? = null
        var imdbId: String? = null
        var tmdbId: String? = null
        var canonId: String? = null
        var title = ""
        var year: Int? = null

        for (h in matched) {
            mergedEps.addAll(h.watchedEpisodes)
            if (h.allAiredCompleted) allCompleted = true
            if (h.lastSeason > bestLastS || (h.lastSeason == bestLastS && h.lastEpisode > bestLastE)) {
                bestLastS = h.lastSeason
                bestLastE = h.lastEpisode
            }
            if (h.nextSeason > 0 && h.nextEpisode > 0 &&
                (bestNextS == 0 || h.lastWatchedAt >= bestLastAt)
            ) {
                bestNextS = h.nextSeason
                bestNextE = h.nextEpisode
            }
            if (h.lastWatchedAt > bestLastAt) bestLastAt = h.lastWatchedAt
            if (simklId == null && h.simklId != null && h.simklId > 0L) simklId = h.simklId
            if (imdbId == null && !h.imdbId.isNullOrBlank()) imdbId = h.imdbId
            if (tmdbId == null && !h.tmdbId.isNullOrBlank()) tmdbId = h.tmdbId
            if (canonId == null && !h.canonicalId.isNullOrBlank()) canonId = h.canonicalId
            if (title.isBlank() && h.title.isNotBlank()) title = h.title
            if (year == null && h.year != null) year = h.year
        }
        return ShowWatchedHistory(
            simklId = simklId,
            imdbId = imdbId,
            tmdbId = tmdbId,
            canonicalId = canonId,
            title = title,
            year = year,
            watchedEpisodes = mergedEps,
            allAiredCompleted = allCompleted,
            lastSeason = bestLastS,
            lastEpisode = bestLastE,
            nextSeason = bestNextS,
            nextEpisode = bestNextE,
            lastWatchedAt = bestLastAt,
        )
    }

    fun watchedEpisodesFor(item: MediaItem): Set<EpisodeKey> =
        showHistoryFor(item)?.watchedEpisodes.orEmpty()

    fun isEpisodeWatched(
        item: MediaItem,
        season: Int,
        episode: Int,
        isUnaired: Boolean = false,
    ): Boolean {
        if (season <= 0 || episode <= 0) return false
        val history = showHistoryFor(item) ?: return false
        if (EpisodeKey(season, episode) in history.watchedEpisodes) return true
        return history.allAiredCompleted && !isUnaired
    }

    fun withWatchedEpisode(item: MediaItem, season: Int, episode: Int): WatchedIndex {
        if (item.type != MediaType.SERIES || season <= 0 || episode <= 0) return this
        val record = ShowWatchedHistory(
            simklId = item.simklId,
            imdbId = item.imdbId,
            tmdbId = item.tmdbId,
            canonicalId = item.canonicalKey(),
            title = item.title,
            year = item.year,
            watchedEpisodes = setOf(EpisodeKey(season, episode)),
            lastSeason = season,
            lastEpisode = episode,
        )
        return copy(showHistories = mergeShowHistories(showHistories, listOf(record)))
    }
    fun isWatched(item: MediaItem): Boolean {
        if (item.isUnreleased) return false
        val isSeries = item.type == MediaType.SERIES
        val imdbSet = if (isSeries) showImdbIds else movieImdbIds
        val tmdbSet = if (isSeries) showTmdbIds else movieTmdbIds
        val simklSet = if (isSeries) showSimklIds else movieSimklIds
        val canonSet = if (isSeries) showCanonicalIds else movieCanonicalIds
        val titleYearSet = if (isSeries) showTitleYears else movieTitleYears
        val yearlessSet = if (isSeries) showYearlessTitles else movieYearlessTitles

        val imdb = item.imdbId?.takeIf { it.startsWith("tt") } ?: item.id.takeIf { it.startsWith("tt") }
        if (imdb != null && imdb in imdbSet) return true

        val tmdb = item.tmdbId?.takeIf { it.isNotBlank() }
            ?: item.id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")
        if (tmdb != null && tmdb in tmdbSet) return true

        val simkl = item.simklId?.takeIf { it > 0L }
            ?: item.id.removePrefix("simkl_tv_").removePrefix("simkl_").toLongOrNull()?.takeIf { it > 0L }
        if (simkl != null && simkl in simklSet) return true

        if (item.id in canonSet) return true

        val normTitle = normalizeTitleKey(item.title)
        if (normTitle.isNotBlank()) {
            val y = item.year
            if (y != null && y > 1900) {
                if ("$normTitle:$y" in titleYearSet ||
                    "$normTitle:${y - 1}" in titleYearSet ||
                    "$normTitle:${y + 1}" in titleYearSet
                ) {
                    return true
                }
                if (normTitle.length >= 5 && normTitle in yearlessSet) return true
            } else if (normTitle.length >= 5 && normTitle in yearlessSet) {
                return true
            }
        }
        return false
    }

    operator fun plus(other: WatchedIndex): WatchedIndex = WatchedIndex(
        movieImdbIds = movieImdbIds + other.movieImdbIds,
        movieTmdbIds = movieTmdbIds + other.movieTmdbIds,
        movieSimklIds = movieSimklIds + other.movieSimklIds,
        movieCanonicalIds = movieCanonicalIds + other.movieCanonicalIds,
        movieTitleYears = movieTitleYears + other.movieTitleYears,
        movieYearlessTitles = movieYearlessTitles + other.movieYearlessTitles,
        showImdbIds = showImdbIds + other.showImdbIds,
        showTmdbIds = showTmdbIds + other.showTmdbIds,
        showSimklIds = showSimklIds + other.showSimklIds,
        showCanonicalIds = showCanonicalIds + other.showCanonicalIds,
        showTitleYears = showTitleYears + other.showTitleYears,
        showYearlessTitles = showYearlessTitles + other.showYearlessTitles,
        showHistories = mergeShowHistories(showHistories, other.showHistories),
    )

    fun without(item: MediaItem): WatchedIndex {
        val imdb = item.imdbId?.takeIf { it.startsWith("tt") } ?: item.id.takeIf { it.startsWith("tt") }
        val tmdb = item.tmdbId?.takeIf { it.isNotBlank() }
            ?: item.id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")
        val simkl = item.simklId?.takeIf { it > 0L }
            ?: item.id.removePrefix("simkl_tv_").removePrefix("simkl_").toLongOrNull()?.takeIf { it > 0L }
        val canonKeys = setOfNotNull(item.id, item.canonicalKey().takeIf { it.isNotBlank() })
        val normTitle = normalizeTitleKey(item.title)
        val tyKeys = buildSet {
            val y = item.year
            if (normTitle.isNotBlank() && y != null && y > 1900) {
                add("$normTitle:$y")
                add("$normTitle:${y - 1}")
                add("$normTitle:${y + 1}")
            }
        }
        return if (item.type == MediaType.SERIES) {
            copy(
                showImdbIds = if (imdb != null) showImdbIds - imdb else showImdbIds,
                showTmdbIds = if (tmdb != null) showTmdbIds - tmdb else showTmdbIds,
                showSimklIds = if (simkl != null) showSimklIds - simkl else showSimklIds,
                showCanonicalIds = showCanonicalIds - canonKeys,
                showTitleYears = showTitleYears - tyKeys,
                showYearlessTitles = if (normTitle.isNotBlank()) showYearlessTitles - normTitle else showYearlessTitles,
                showHistories = showHistories.filterNot { h ->
                    val hImdb = h.imdbId?.takeIf { it.startsWith("tt") }
                    val hTmdb = h.tmdbId?.takeIf { it.isNotBlank() }
                    val hSimkl = h.simklId?.takeIf { it > 0L }
                    val hNorm = normalizeTitleKey(h.title)
                    (imdb != null && hImdb != null && imdb.equals(hImdb, ignoreCase = true)) ||
                        (tmdb != null && hTmdb != null && tmdb == hTmdb) ||
                        (simkl != null && hSimkl != null && simkl == hSimkl) ||
                        (!h.canonicalId.isNullOrBlank() && h.canonicalId in canonKeys) ||
                        (normTitle.isNotBlank() && hNorm == normTitle)
                },
            )
        } else {
            copy(
                movieImdbIds = if (imdb != null) movieImdbIds - imdb else movieImdbIds,
                movieTmdbIds = if (tmdb != null) movieTmdbIds - tmdb else movieTmdbIds,
                movieSimklIds = if (simkl != null) movieSimklIds - simkl else movieSimklIds,
                movieCanonicalIds = movieCanonicalIds - canonKeys,
                movieTitleYears = movieTitleYears - tyKeys,
                movieYearlessTitles = if (normTitle.isNotBlank()) movieYearlessTitles - normTitle else movieYearlessTitles,
            )
        }
    }

    companion object {
        val EMPTY = WatchedIndex()

        fun normalizeTitleKey(title: String?): String =
            (title ?: "").lowercase().replace(Regex("[^a-z0-9]"), "")

        fun mergeShowHistories(
            first: List<ShowWatchedHistory>,
            second: List<ShowWatchedHistory>,
        ): List<ShowWatchedHistory> {
            if (first.isEmpty()) return second
            if (second.isEmpty()) return first
            val byKey = LinkedHashMap<String, ShowWatchedHistory>()
            fun keyFor(h: ShowWatchedHistory): String = when {
                !h.imdbId.isNullOrBlank() -> "imdb:${h.imdbId.lowercase()}"
                h.simklId != null && h.simklId > 0L -> "simkl:${h.simklId}"
                !h.tmdbId.isNullOrBlank() -> "tmdb:${h.tmdbId}"
                !h.canonicalId.isNullOrBlank() -> "cid:${h.canonicalId.lowercase()}"
                else -> "title:${normalizeTitleKey(h.title)}:${h.year ?: 0}"
            }
            fun insert(h: ShowWatchedHistory) {
                val k = keyFor(h)
                val prev = byKey[k]
                if (prev == null) {
                    byKey[k] = h
                } else {
                    val useHForNext = h.nextSeason > 0 && h.nextEpisode > 0 &&
                        (prev.nextSeason == 0 || h.lastWatchedAt >= prev.lastWatchedAt)
                    val maxLast = if (h.lastSeason > prev.lastSeason ||
                        (h.lastSeason == prev.lastSeason && h.lastEpisode > prev.lastEpisode)
                    ) {
                        h.lastSeason to h.lastEpisode
                    } else {
                        prev.lastSeason to prev.lastEpisode
                    }
                    byKey[k] = ShowWatchedHistory(
                        simklId = prev.simklId ?: h.simklId,
                        imdbId = prev.imdbId ?: h.imdbId,
                        tmdbId = prev.tmdbId ?: h.tmdbId,
                        canonicalId = prev.canonicalId ?: h.canonicalId,
                        title = prev.title.ifBlank { h.title },
                        year = prev.year ?: h.year,
                        watchedEpisodes = prev.watchedEpisodes + h.watchedEpisodes,
                        allAiredCompleted = prev.allAiredCompleted || h.allAiredCompleted,
                        lastSeason = maxLast.first,
                        lastEpisode = maxLast.second,
                        nextSeason = if (useHForNext) h.nextSeason else prev.nextSeason,
                        nextEpisode = if (useHForNext) h.nextEpisode else prev.nextEpisode,
                        lastWatchedAt = maxOf(prev.lastWatchedAt, h.lastWatchedAt),
                    )
                }
            }
            first.forEach(::insert)
            second.forEach(::insert)
            return byKey.values.toList()
        }

        fun fromRecords(
            records: Iterable<WatchedTitleRecord>,
            showHistories: List<ShowWatchedHistory> = emptyList(),
        ): WatchedIndex {
            val mImdb = HashSet<String>()
            val mTmdb = HashSet<String>()
            val mSimkl = HashSet<Long>()
            val mCanon = HashSet<String>()
            val mTY = HashSet<String>()
            val mYL = HashSet<String>()
            val sImdb = HashSet<String>()
            val sTmdb = HashSet<String>()
            val sSimkl = HashSet<Long>()
            val sCanon = HashSet<String>()
            val sTY = HashSet<String>()
            val sYL = HashSet<String>()

            for (r in records) {
                val isSeries = r.type == MediaType.SERIES
                val imdbSet = if (isSeries) sImdb else mImdb
                val tmdbSet = if (isSeries) sTmdb else mTmdb
                val simklSet = if (isSeries) sSimkl else mSimkl
                val canonSet = if (isSeries) sCanon else mCanon
                val tySet = if (isSeries) sTY else mTY
                val ylSet = if (isSeries) sYL else mYL

                r.imdbId?.takeIf { it.startsWith("tt") }?.let { imdbSet.add(it) }
                r.tmdbId?.takeIf { it.isNotBlank() }?.let { tmdbSet.add(it) }
                r.simklId?.takeIf { it > 0L }?.let { simklSet.add(it) }
                r.canonicalId?.takeIf { it.isNotBlank() }?.let { cid ->
                    canonSet.add(cid)
                    if (cid.startsWith("tt")) imdbSet.add(cid)
                    if (cid.startsWith("tmdb:")) tmdbSet.add(cid.removePrefix("tmdb:"))
                    cid.removePrefix("simkl_tv_").removePrefix("simkl_").toLongOrNull()?.takeIf { it > 0L }?.let {
                        simklSet.add(it)
                    }
                }
                val nt = normalizeTitleKey(r.title)
                if (nt.isNotBlank()) {
                    val y = r.year
                    if (y != null && y > 1900) {
                        tySet.add("$nt:$y")
                    } else if (nt.length >= 5) {
                        ylSet.add(nt)
                    }
                }
            }
            return WatchedIndex(
                movieImdbIds = mImdb,
                movieTmdbIds = mTmdb,
                movieSimklIds = mSimkl,
                movieCanonicalIds = mCanon,
                movieTitleYears = mTY,
                movieYearlessTitles = mYL,
                showImdbIds = sImdb,
                showTmdbIds = sTmdb,
                showSimklIds = sSimkl,
                showCanonicalIds = sCanon,
                showTitleYears = sTY,
                showYearlessTitles = sYL,
                showHistories = showHistories,
            )
        }
    }
}
