package dev.couchplay.shared.model

import kotlinx.serialization.Serializable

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
) {
    fun canonicalKey(): String = when {
        !imdbId.isNullOrBlank() -> imdbId
        !tmdbId.isNullOrBlank() -> "tmdb:$tmdbId"
        else -> id
    }

    fun isAnimationGenre(): Boolean =
        genres.any { it.equals("Animation", ignoreCase = true) }
}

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
data class MediaDetail(
    val item: MediaItem,
    val seasons: List<Season> = emptyList(),
    val cast: List<String> = emptyList(),
    val director: String? = null,
    val certification: String? = null,
    val trailers: List<TrailerInfo> = emptyList(),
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

@Serializable
data class CatalogRow(
    val id: String,
    val title: String,
    val sourceId: String,
    val items: List<MediaItem>,
    val mediaType: MediaType? = null,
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
) {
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

        fun fromRecords(records: Iterable<WatchedTitleRecord>): WatchedIndex {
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
            )
        }
    }
}
