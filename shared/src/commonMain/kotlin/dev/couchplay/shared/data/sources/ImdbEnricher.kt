package dev.couchplay.shared.data.sources

import dev.couchplay.shared.data.storage.LocalProfileStore
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.platform.urlEncode
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Automatic TMDB + IMDb metadata enricher backed by:
 * 1) TMDB Stremio engine (`tmdb.elfhosted.com/meta/{type}/{id}.json`) for ratings,
 *    full descriptions, high-res backdrops/logos, episode thumbnails, and official trailers
 * 2) Official IMDb Suggestion CDN (`v2.sg.media-imdb.com`) for global MOVIEmeter/TVmeter popularity
 *    search ranking, IMDb `tt...` ID resolution, and fallback posters.
 */
class ImdbEnricher(
    private val http: HttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val tmdb = StremioAddonProvider(
        id = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
        name = "TMDB",
        rawBaseUrl = LocalProfileStore.BUILTIN_TMDB_BASE_URL,
        http = http,
    )
    private val tmdbFr = StremioAddonProvider(
        id = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
        name = "TMDB",
        rawBaseUrl = LocalProfileStore.localizedTmdbAddonUrl(LocalProfileStore.BUILTIN_TMDB_BASE_URL, "fr-FR"),
        http = http,
    )
    private val detailCache = HashMap<String, MediaDetail>()
    private val imdbSuggestionPosterCache = HashMap<String, String>()

    fun clearCaches() {
        detailCache.clear()
    }

    suspend fun enrichDetail(
        item: MediaItem,
        baseDetail: MediaDetail? = null,
        langTag: String = "en-US",
    ): MediaDetail = withContext(Dispatchers.Default) {
        val currentItem = baseDetail?.item ?: item
        val isFrench = langTag.startsWith("fr", ignoreCase = true)
        val cacheKey = "$langTag:${currentItem.type}:${currentItem.canonicalKey()}:${currentItem.title.lowercase()}"
        detailCache[cacheKey]?.let { cached ->
            return@withContext mergeDetails(baseDetail ?: MediaDetail(currentItem), cached, preferIncomingText = isFrench)
        }

        // 1. Resolve IMDb tt-ID & official IMDb poster via v2.sg.media-imdb.com if missing
        var resolvedImdbId = currentItem.imdbId?.takeIf { it.startsWith("tt") }
            ?: currentItem.id.takeIf { it.startsWith("tt") }
        var imdbCdnPoster: String? = null

        val lookupQuery = resolvedImdbId ?: currentItem.title.trim()
        if (lookupQuery.isNotBlank()) {
            val suggestion = fetchImdbSuggestion(lookupQuery, currentItem.type, currentItem.year)
            if (suggestion != null) {
                if (resolvedImdbId == null && suggestion.imdbId.startsWith("tt")) {
                    resolvedImdbId = suggestion.imdbId
                }
                if (!suggestion.posterUrl.isNullOrBlank()) {
                    imdbCdnPoster = suggestion.posterUrl
                    imdbSuggestionPosterCache[suggestion.imdbId] = suggestion.posterUrl
                }
            }
        }

        // 2. Fetch full TMDB metadata (supports both tmdb:<id> and tt... IMDb IDs), episodes & trailers.
        // In French mode, always ensure we query the French-configured TMDB endpoint when we have an ID.
        val needsTmdbFetch = isFrench ||
            baseDetail == null ||
            currentItem.imdbId.isNullOrBlank() ||
            currentItem.overview.isBlank() ||
            currentItem.logoUrl.isNullOrBlank() ||
            (currentItem.type == MediaType.SERIES && baseDetail.seasons.isEmpty()) ||
            (currentItem.trailerYoutubeId.isNullOrBlank() && baseDetail.trailers.isEmpty())

        val tmdbProvider = if (isFrench) tmdbFr else tmdb
        val tmdbDetail = if (needsTmdbFetch) {
            val queryItem = when {
                currentItem.id.startsWith("tmdb:") || !currentItem.tmdbId.isNullOrBlank() -> currentItem
                !resolvedImdbId.isNullOrBlank() -> currentItem.copy(id = resolvedImdbId, imdbId = resolvedImdbId)
                else -> null
            }
            if (queryItem != null) {
                var fetched = runCatching { tmdbProvider.getDetail(queryItem) }.getOrNull()
                if (fetched == null && isFrench && !resolvedImdbId.isNullOrBlank() && queryItem.id != resolvedImdbId) {
                    fetched = runCatching {
                        tmdbProvider.getDetail(queryItem.copy(id = resolvedImdbId, imdbId = resolvedImdbId))
                    }.getOrNull()
                }
                // Graceful per-field English fallback if French detail returned nothing
                if (fetched == null && isFrench) {
                    fetched = runCatching { tmdb.getDetail(queryItem) }.getOrNull()
                }
                fetched
            } else {
                null
            }
        } else {
            null
        }

        val combined = buildMergedDetail(
            base = baseDetail ?: MediaDetail(currentItem),
            imdbDetail = tmdbDetail,
            resolvedImdbId = resolvedImdbId ?: tmdbDetail?.item?.imdbId,
            imdbCdnPoster = imdbCdnPoster,
            preferIncomingText = isFrench && tmdbDetail != null,
        )
        detailCache[cacheKey] = combined
        combined
    }

    data class ImdbSearchHit(
        val item: MediaItem,
        val rank: Int,
        val position: Int,
    )

    private data class ImdbSuggestion(
        val imdbId: String,
        val posterUrl: String?,
    )

    suspend fun searchSuggestions(
        query: String,
        mediaType: MediaType? = null,
    ): List<ImdbSearchHit> = withContext(Dispatchers.Default) {
        try {
            val clean = query.lowercase().replace(Regex("[^a-z0-9 ]"), " ").trim()
            val first = clean.firstOrNull { it.isLetterOrDigit() } ?: return@withContext emptyList()
            val encoded = urlEncode(clean.take(40)).replace("+", "_")
            val url = "https://v2.sg.media-imdb.com/suggestion/$first/$encoded.json"
            val resp = http.get(url) {
                header("Accept", "application/json")
                header("User-Agent", "Andromeda/1.0.0")
            }
            if (!resp.status.isSuccess()) return@withContext emptyList()
            parseSearchSuggestionsJson(resp.bodyAsText(), mediaType)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    internal fun parseSearchSuggestionsJson(
        body: String,
        mediaType: MediaType? = null,
    ): List<ImdbSearchHit> {
        return try {
            val root = json.parseToJsonElement(body).jsonObject
            val arr = root["d"]?.jsonArray ?: return emptyList()
            val hits = ArrayList<ImdbSearchHit>()
            for ((idx, el) in arr.withIndex()) {
                val o = el.jsonObject
                val id = o["id"]?.jsonPrimitive?.contentOrNull ?: continue
                if (!id.startsWith("tt")) continue
                val title = o["l"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                val qid = o["qid"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
                if (qid in NON_VIDEO_QIDS) continue

                val resolvedType = when {
                    qid == "tvmovie" || qid == "movie" || qid == "feature" || qid == "short" || qid == "video" -> MediaType.MOVIE
                    qid.contains("tv") || qid.contains("series") -> MediaType.SERIES
                    else -> MediaType.MOVIE
                }
                if (mediaType != null && resolvedType != mediaType) continue

                val year = o["y"]?.jsonPrimitive?.intOrNull?.takeIf { it > 1880 }
                val todayYear = dev.couchplay.shared.platform.isoUtcNow().take(4).toIntOrNull() ?: 2026
                val rank = o["rank"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 } ?: Int.MAX_VALUE
                val imdbImg = o["i"]?.jsonObject?.get("imageUrl")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val posterUrl = imdbImg ?: "https://images.metahub.space/poster/medium/$id/img"
                val backdropUrl = "https://images.metahub.space/background/medium/$id/img"
                val logoUrl = "https://images.metahub.space/logo/medium/$id/img"

                hits.add(
                    ImdbSearchHit(
                        item = MediaItem(
                            id = id,
                            sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                            type = resolvedType,
                            title = title,
                            year = year,
                            posterUrl = posterUrl,
                            backdropUrl = backdropUrl,
                            logoUrl = logoUrl,
                            imdbId = id,
                            isUnreleased = year != null && year > todayYear,
                        ),
                        rank = rank,
                        position = idx,
                    ),
                )
            }
            hits
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private suspend fun fetchImdbSuggestion(
        query: String,
        mediaType: MediaType,
        year: Int?,
    ): ImdbSuggestion? {
        return try {
            val clean = query.lowercase().replace(Regex("[^a-z0-9 ]"), " ").trim()
            val first = clean.firstOrNull { it.isLetterOrDigit() } ?: return null
            val encoded = urlEncode(clean.take(40)).replace("+", "_")
            val url = "https://v2.sg.media-imdb.com/suggestion/$first/$encoded.json"
            val resp = http.get(url) {
                header("Accept", "application/json")
                header("User-Agent", "Andromeda/1.0.0")
            }
            if (!resp.status.isSuccess()) return null
            val root = json.parseToJsonElement(resp.bodyAsText()).jsonObject
            val arr = root["d"]?.jsonArray ?: return null
            val candidates = arr.mapNotNull { el ->
                val o = el.jsonObject
                val id = o["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                if (!id.startsWith("tt")) return@mapNotNull null
                val qid = o["qid"]?.jsonPrimitive?.contentOrNull?.lowercase() ?: ""
                val y = o["y"]?.jsonPrimitive?.intOrNull
                val img = o["i"]?.jsonObject?.get("imageUrl")?.jsonPrimitive?.contentOrNull
                Triple(id, Triple(qid, y, img), o)
            }
            val best = candidates.firstOrNull { (id, meta, _) ->
                val (qid, y, _) = meta
                val typeOk = when (mediaType) {
                    MediaType.SERIES -> qid.contains("tv") || qid.contains("series") || qid.isEmpty()
                    MediaType.MOVIE -> qid.contains("movie") || qid.contains("feature") || qid.isEmpty()
                }
                val yearOk = year == null || y == null || kotlin.math.abs(y - year) <= 1
                id == query || (typeOk && yearOk)
            } ?: candidates.firstOrNull()

            best?.let { (id, meta, _) ->
                ImdbSuggestion(imdbId = id, posterUrl = meta.third)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun buildMergedDetail(
        base: MediaDetail,
        imdbDetail: MediaDetail?,
        resolvedImdbId: String?,
        imdbCdnPoster: String?,
        preferIncomingText: Boolean = false,
    ): MediaDetail {
        val b = base.item
        val m = imdbDetail?.item
        val mergedTitle = if (preferIncomingText && !m?.title.isNullOrBlank()) m!!.title else b.title
        val mergedOverview = if (preferIncomingText) {
            m?.overview?.takeIf { it.isNotBlank() } ?: b.overview
        } else {
            b.overview.ifBlank { m?.overview.orEmpty() }
        }
        val mergedGenres = if (preferIncomingText && !m?.genres.isNullOrEmpty()) {
            m!!.genres
        } else {
            b.genres.ifEmpty { m?.genres.orEmpty() }
        }
        val mergedItem = b.copy(
            title = mergedTitle,
            imdbId = b.imdbId ?: resolvedImdbId ?: m?.imdbId,
            tmdbId = b.tmdbId?.takeIf { it.isNotBlank() } ?: m?.tmdbId?.takeIf { it.isNotBlank() },
            rating = b.rating?.takeIf { it > 0.0 } ?: m?.rating,
            year = b.year ?: m?.year,
            runtimeMinutes = b.runtimeMinutes ?: m?.runtimeMinutes,
            posterUrl = b.posterUrl?.takeIf { it.isNotBlank() } ?: m?.posterUrl ?: imdbCdnPoster,
            backdropUrl = b.backdropUrl?.takeIf { it.isNotBlank() } ?: m?.backdropUrl ?: imdbCdnPoster ?: b.posterUrl,
            logoUrl = b.logoUrl?.takeIf { it.isNotBlank() } ?: m?.logoUrl,
            overview = mergedOverview,
            genres = mergedGenres,
            trailerYoutubeId = b.trailerYoutubeId ?: m?.trailerYoutubeId ?: imdbDetail?.trailers?.firstOrNull()?.youtubeId,
            releaseDate = b.releaseDate ?: m?.releaseDate,
            isUnreleased = b.isUnreleased || (m?.isUnreleased == true),
            badgeLabel = b.badgeLabel ?: m?.badgeLabel,
        )
        val mergedSeasons = if (preferIncomingText && !imdbDetail?.seasons.isNullOrEmpty()) {
            // Merge French episode titles/descriptions over base episodes while preserving any missing fields from base
            val baseByKey = base.seasons.flatMap { it.episodes }.associateBy { it.season to it.episode }
            imdbDetail!!.seasons.map { frSeason ->
                frSeason.copy(
                    episodes = frSeason.episodes.map { frEp ->
                        val fallbackEp = baseByKey[frEp.season to frEp.episode]
                        frEp.copy(
                            title = frEp.title.ifBlank { fallbackEp?.title.orEmpty() },
                            overview = frEp.overview.ifBlank { fallbackEp?.overview.orEmpty() },
                            thumbnailUrl = frEp.thumbnailUrl ?: fallbackEp?.thumbnailUrl,
                            released = frEp.released ?: fallbackEp?.released,
                            runtimeMinutes = frEp.runtimeMinutes ?: fallbackEp?.runtimeMinutes,
                        )
                    },
                )
            }
        } else {
            base.seasons.ifEmpty { imdbDetail?.seasons.orEmpty() }
        }
        return MediaDetail(
            item = mergedItem,
            seasons = mergedSeasons,
            cast = base.cast.ifEmpty { imdbDetail?.cast.orEmpty() },
            director = base.director ?: imdbDetail?.director,
            certification = base.certification ?: imdbDetail?.certification,
            trailers = base.trailers.ifEmpty { imdbDetail?.trailers.orEmpty() },
            showStatus = base.showStatus ?: imdbDetail?.showStatus,
        )
    }

    private fun mergeDetails(
        base: MediaDetail,
        cached: MediaDetail,
        preferIncomingText: Boolean = false,
    ): MediaDetail =
        buildMergedDetail(base, cached, cached.item.imdbId, cached.item.posterUrl, preferIncomingText = preferIncomingText)

    companion object {
        private val NON_VIDEO_QIDS = setOf("videogame", "podcastseries", "podcastepisode", "musicvideo")
    }
}
