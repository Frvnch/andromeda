package dev.couchplay.shared.data.simkl

import dev.couchplay.shared.data.storage.LocalProfileStore
import dev.couchplay.shared.model.EpisodeKey
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.ShowWatchedHistory
import dev.couchplay.shared.model.WatchedIndex
import dev.couchplay.shared.model.WatchedTitleRecord
import dev.couchplay.shared.model.WatchStatus
import dev.couchplay.shared.model.isFutureUnreleased
import dev.couchplay.shared.model.isHiddenCatalogPlaceholder
import dev.couchplay.shared.platform.createPlatformHttpClient
import dev.couchplay.shared.platform.currentTimeMillis
import dev.couchplay.shared.platform.isoUtcNow
import dev.couchplay.shared.platform.localDateIsoToday
import dev.couchplay.shared.platform.urlEncode
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

@Serializable
data class SimklWatchingShow(
    val simklId: Long,
    val title: String,
    val normalizedTitle: String,
    val year: Int = 0,
    val lastSeason: Int = 0,
    val lastEpisode: Int = 0,
    val nextSeason: Int = 0,
    val nextEpisode: Int = 0,
    val runtimeMin: Int = 0,
    val lastWatchedAt: String = "",
    val isActiveRewatch: Boolean = false,
    val rewatchId: Long = 0L,
    val imdbId: String? = null,
    val tmdbId: String? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val hasUnwatchedEpisodes: Boolean = true,
    val watchedEpisodesCount: Int = 0,
) {
    fun toMediaItem(): MediaItem {
        val canonicalId = imdbId?.takeIf { it.startsWith("tt") } ?: tmdbId?.let { "tmdb:$it" } ?: "simkl_$simklId"
        val badge = when {
            nextSeason > 0 && nextEpisode > 0 ->
                "NEXT · S$nextSeason E${nextEpisode.toString().padStart(2, '0')}"
            lastSeason > 0 && lastEpisode > 0 ->
                "S$lastSeason E${lastEpisode.toString().padStart(2, '0')}"
            else -> "WATCHING"
        }
        return MediaItem(
            id = canonicalId,
            sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
            type = MediaType.SERIES,
            title = title,
            year = year.takeIf { it > 1900 },
            posterUrl = posterUrl ?: imdbId?.let { "https://images.metahub.space/poster/medium/$it/img" },
            backdropUrl = backdropUrl ?: imdbId?.let { "https://images.metahub.space/background/medium/$it/img" },
            logoUrl = imdbId?.let { "https://images.metahub.space/logo/medium/$it/img" },
            imdbId = imdbId,
            tmdbId = tmdbId,
            simklId = simklId.takeIf { it > 0L },
            runtimeMinutes = runtimeMin.takeIf { it > 0 },
            badgeLabel = badge,
        )
    }

    fun continueWatchingItem(upcoming: List<MediaItem>, today: String): MediaItem? {
        val media = toMediaItem()
        val next = upcoming.firstOrNull { it.sameSeries(media) && !it.releaseDate.isNullOrBlank() }
        if (next != null && next.releaseDate!! > today) {
            if (next.isUnreleased || next.isNewSeason || next.upcomingSeason > lastSeason && lastSeason > 0) return null
            if (next.isNewEpisode && (lastEpisode > 0 || watchedEpisodesCount > 0) &&
                (lastEpisode == 0 || lastEpisode + 1 == next.upcomingEpisode)) {
                return media.copy(releaseDate = next.releaseDate, upcomingSeason = next.upcomingSeason,
                    upcomingEpisode = next.upcomingEpisode)
            }
        }
        // A cached date can pass before the next SIMKL refresh.
        if (next != null && next.releaseDate!! <= today && next.upcomingSeason > 0 &&
            (next.upcomingSeason > lastSeason || next.upcomingSeason == lastSeason && next.upcomingEpisode > lastEpisode)) {
            return media.copy(upcomingSeason = next.upcomingSeason, upcomingEpisode = next.upcomingEpisode)
        }
        return media.takeIf { hasUnwatchedEpisodes || isActiveRewatch }
    }

    fun undatedSeasonItem(upcoming: List<MediaItem>, today: String): MediaItem? {
        if (hasUnwatchedEpisodes || isActiveRewatch || watchedEpisodesCount <= 0) return null
        if (upcoming.any { it.sameSeries(toMediaItem()) && it.releaseDate.orEmpty() > today }) return null
        return toMediaItem().copy(isNewSeason = true, releaseDate = null, badgeLabel = null)
    }

    fun dismissedFromHome(item: MediaItem, dismissed: Map<String, Long>): Boolean {
        // Explicit SIMKL card removals include the show ID. A removed local resume
        // point shouldn't suppress a separate reminder for the next scheduled episode.
        if (simklId > 0 && "simkl_$simklId" in dismissed) return true
        if (item.isNewEpisode && item.releaseDate != null) return false
        val key = title.lowercase().replace(Regex("[^a-z0-9]"), "")
        return item.canonicalKey() in dismissed || imdbId in dismissed ||
            "tmdb:$tmdbId" in dismissed || (key.length >= 3 && "title:$key" in dismissed)
    }

    fun nextEpisodeSummary(): String = when {
        nextSeason > 0 && nextEpisode > 0 ->
            "Next · S$nextSeason E${nextEpisode.toString().padStart(2, '0')}"
        lastSeason > 0 && lastEpisode > 0 ->
            "Last watched · S$lastSeason E${lastEpisode.toString().padStart(2, '0')}"
        else -> "Watching on Simkl"
    }
}

@Serializable
data class SimklCandidate(
    val simklId: Long = 0L,
    val isShow: Boolean = true,
    val title: String = "",
    val episodeTitle: String = "",
    val year: Int = 0,
    val season: Int = 0,
    val episode: Int = 0,
    val rewatchId: Long = 0L,
    val isLikelyRewatch: Boolean = false,
    val imdbId: String? = null,
    val tmdbId: String? = null,
    val isAnime: Boolean = false,
    val movieRewatchAtMs: Long? = null,
    val episodeRewatchAtMs: Long? = null,
    val seriesRewatchEpisodes: Set<EpisodeKey> = emptySet(),
) {
    val explicitRewatchAtMs get() = movieRewatchAtMs ?: episodeRewatchAtMs

    fun dedupeKey(): String {
        val base = when {
            simklId > 0L -> "id:$simklId"
            !imdbId.isNullOrBlank() -> "imdb:${imdbId.trim().lowercase()}"
            !tmdbId.isNullOrBlank() -> "tmdb:${tmdbId.trim()}"
            else -> "t:${SimklClient.normalizeTitle(title)}"
        }
        return if (seriesRewatchEpisodes.isNotEmpty()) {
            val episodes = seriesRewatchEpisodes.sorted().joinToString(",") { "${it.season}.${it.episode}" }
            "tv:$base:full-rewatch:$episodeRewatchAtMs:$episodes"
        } else if (isShow && season > 0 && episode > 0) {
            "tv:$base:s${season}e$episode" + (episodeRewatchAtMs?.let { ":rewatch:$it" } ?: "")
        } else {
            (if (isShow) "tv:" else "mv:") + base + (movieRewatchAtMs?.let { ":rewatch:$it" } ?: "")
        }
    }

    fun subtitleLabel(): String = buildString {
        if (isShow && season > 0 && episode > 0) {
            append("S$season · E${episode.toString().padStart(2, '0')}")
            if (episodeTitle.isNotBlank()) append(" · $episodeTitle")
        } else if (isShow) {
            append("TV Show")
        } else {
            append("Movie")
            if (year > 1900) append(" · $year")
        }
    }
}

data class SimklDeviceAuthSession(
    val deviceCode: String = "",
    val userCode: String = "",
    val verificationUri: String = "https://simkl.com/pin",
    val verificationUriComplete: String = "",
    val expiresAtMs: Long = 0L,
    val intervalSec: Int = 5,
    val isLegacyV1: Boolean = false,
    val error: String = "",
) {
    val qrTargetUrl: String
        get() = verificationUriComplete.ifBlank { verificationUri.ifBlank { "https://simkl.com/pin" } }
}

enum class SimklPollStatus {
    PENDING,
    SLOW_DOWN,
    SUCCESS,
    DENIED,
    EXPIRED,
    ERROR,
}

data class SimklPollResult(
    val status: SimklPollStatus,
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresInSec: Long = 604800L,
    val message: String = "",
)

data class LocalWatchedMovieSync(
    val title: String,
    val simklId: Long? = null,
    val imdbId: String? = null,
    val tmdbId: Long? = null,
    val watchedAtIso: String,
)

data class LocalWatchedEpisodeSync(
    val season: Int,
    val episode: Int,
    val watchedAtIso: String,
)

data class LocalWatchedShowSync(
    val title: String,
    val simklId: Long? = null,
    val imdbId: String? = null,
    val tmdbId: Long? = null,
    val markWholeShow: Boolean = false,
    val watchedAtIso: String,
    val episodes: List<LocalWatchedEpisodeSync> = emptyList(),
)

enum class SimklMarkStatus {
    OK,
    QUEUED_OFFLINE,
    NOT_SIGNED_IN,
    ERROR,
}

data class SimklListMutationResult(
    val ok: Boolean,
    val list: SimklCustomList? = null,
    val httpCode: Int = 0,
    val errorMessage: String = "",
    val requiresProOrV2: Boolean = false,
)

data class SimklMarkResult(
    val status: SimklMarkStatus,
    val retryAfterMs: Long = 0,
    val isRewatch: Boolean = false,
    val message: String = "",
    val confirmedRewatchId: Long? = null,
    val rewatchComplete: Boolean = false,
    val rewatchTooSoon: Boolean = false,
)

@Serializable
data class SimklUserStats(
    val moviesWatched: Int = 0,
    val episodesWatched: Int = 0,
    val totalHoursWatched: Int = 0,
)

@Serializable
data class SimklActivitiesSnapshot(
    val all: String = "",
    val settingsAll: String = "",
    val tvShowsAll: String = "",
    val tvShowsRemoved: String = "",
    val animeAll: String = "",
    val animeRemoved: String = "",
    val moviesAll: String = "",
    val moviesRemoved: String = "",
    val customListsAll: String = "",
    val customListsRegular: String = "",
    val customListsFavorites: String = "",
) {
    val isEmpty: Boolean
        get() = all.isBlank()

    fun hasWatchlistChangesSince(prev: SimklActivitiesSnapshot): Boolean =
        prev.isEmpty ||
            tvShowsAll != prev.tvShowsAll ||
            tvShowsRemoved != prev.tvShowsRemoved ||
            animeAll != prev.animeAll ||
            animeRemoved != prev.animeRemoved ||
            moviesAll != prev.moviesAll ||
            moviesRemoved != prev.moviesRemoved

    fun hasRemovedItemsSince(prev: SimklActivitiesSnapshot): Boolean =
        !prev.isEmpty && (
            tvShowsRemoved != prev.tvShowsRemoved ||
                animeRemoved != prev.animeRemoved ||
                moviesRemoved != prev.moviesRemoved
            )

    fun hasFavoritesChangedSince(prev: SimklActivitiesSnapshot): Boolean =
        prev.isEmpty ||
            customListsFavorites != prev.customListsFavorites ||
            (customListsFavorites.isBlank() && customListsAll != prev.customListsAll)

    fun hasCustomListsChangedSince(prev: SimklActivitiesSnapshot): Boolean =
        prev.isEmpty ||
            customListsRegular != prev.customListsRegular ||
            (customListsRegular.isBlank() && customListsAll != prev.customListsAll)

    fun hasSettingsChangedSince(prev: SimklActivitiesSnapshot): Boolean =
        prev.isEmpty || settingsAll != prev.settingsAll
}

data class SimklActivitiesResult(
    val success: Boolean = false,
    val httpStatus: Int = 0,
    val authExpired: Boolean = false,
    val rateLimited: Boolean = false,
    val isDailyQuotaExceeded: Boolean = false,
    val retryAfterSec: Long = 0L,
    val errorMessage: String = "",
    val snapshot: SimklActivitiesSnapshot = SimklActivitiesSnapshot(),
)

data class SimklUnifiedSyncResult(
    val success: Boolean = false,
    val httpStatus: Int = 0,
    val authExpired: Boolean = false,
    val rateLimited: Boolean = false,
    val isDailyQuotaExceeded: Boolean = false,
    val retryAfterSec: Long = 0L,
    val errorMessage: String = "",
    val watchingShows: List<SimklWatchingShow> = emptyList(),
    val planToWatch: SimklPlanToWatch = SimklPlanToWatch(),
    val completedIndex: WatchedIndex = WatchedIndex.EMPTY,
    val library: SimklLibraryBundle = SimklLibraryBundle(),
    val showWatchedHistories: List<ShowWatchedHistory> = emptyList(),
    val touchedCanonicalKeys: Set<String> = emptySet(),
)

@Serializable
data class SimklTrackedItem(
    val listStatus: String,
    val mediaStatus: String = "",
    val nextToWatchCode: String = "",
    val nextToWatchDate: String? = null,
    val totalEpisodes: Int = 0,
    val notAiredEpisodes: Int = 0,
    val watchedEpisodes: Int = 0,
    val item: MediaItem,
)

@Serializable
data class SimklUpcomingCacheEntry(
    val key: String,
    val checkedAtMs: Long,
    val releaseDate: String? = null,
    val season: Int = 0,
    val episode: Int = 0,
    val isEnded: Boolean = false,
    val isUnreleased: Boolean = false,
    val isNewSeason: Boolean = false,
    val imdbId: String? = null,
    val tmdbId: String? = null,
    val genres: List<String> = emptyList(),
)

@Serializable
data class SimklCustomList(
    val id: Long,
    val name: String,
    val description: String = "",
    val sourceUrl: String = "",
    val coverUrl: String? = null,
    val previewPosters: List<String> = emptyList(),
    val itemsCount: Int = 0,
    val items: List<MediaItem> = emptyList(),
    val isOwnedByUser: Boolean = false,
    val isManuallyAdded: Boolean = false,
    val mediaTypeHint: String = "",
    val authorName: String = "",
    val updatedAt: String = "",
)

data class SimklListFetchResult(
    val list: SimklCustomList? = null,
    val errorMessage: String = "",
    val requiresAuthOrPro: Boolean = false,
)

@Serializable
data class SimklSeriesRewatch(
    val item: MediaItem,
    val id: Long,
    val episodes: Set<EpisodeKey> = emptySet(),
    val completed: Boolean,
)

internal fun mergeSeriesRewatches(
    previous: List<SimklSeriesRewatch>, incoming: List<SimklSeriesRewatch>,
): List<SimklSeriesRewatch> = (previous + incoming).groupBy { it.id }.values.map { rows ->
    rows.last().copy(episodes = rows.flatMap { it.episodes }.toSet())
}

data class SimklLibraryBundle(
    val watched: List<MediaItem> = emptyList(),
    val watchlist: List<MediaItem> = emptyList(),
    val watching: List<MediaItem> = emptyList(),
    val upcoming: List<MediaItem> = emptyList(),
    val favoriteMovies: List<MediaItem> = emptyList(),
    val favoriteShows: List<MediaItem> = emptyList(),
    val collection: List<MediaItem> = emptyList(),
    val customLists: List<SimklCustomList> = emptyList(),
    val episodesCount: Int = 0,
    val trackedUpcomingCandidates: List<SimklTrackedItem> = emptyList(),
    val dropped: List<MediaItem> = emptyList(),
    val movieRewatchesLoaded: Boolean = false,
    val seriesRewatches: List<SimklSeriesRewatch> = emptyList(),
) {
    val allFavorites: List<MediaItem> get() = favoriteMovies + favoriteShows
}

data class SimklRecommendations(
    val movies: List<MediaItem> = emptyList(),
    val shows: List<MediaItem> = emptyList(),
) {
    val combined: List<MediaItem> get() {
        val out = ArrayList<MediaItem>(movies.size + shows.size)
        val max = maxOf(movies.size, shows.size)
        for (i in 0 until max) {
            if (i < movies.size) out.add(movies[i])
            if (i < shows.size) out.add(shows[i])
        }
        return out
    }
    val isEmpty: Boolean get() = movies.isEmpty() && shows.isEmpty()
}

data class SimklPlanToWatch(
    val movies: List<MediaItem> = emptyList(),
    val shows: List<MediaItem> = emptyList(),
) {
    val isEmpty: Boolean get() = movies.isEmpty() && shows.isEmpty()
}

data class SimklReleaseNotification(
    val id: String,
    val mediaItem: MediaItem,
    val title: String,
    val subtitle: String,
    val airDateIso: String,
    val airDateLabel: String,
    val isReleased: Boolean,
    val season: Int = 0,
    val episode: Int = 0,
)

class SimklClient(
    private val http: HttpClient = createPlatformHttpClient(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val personPortraitCacheMutex = kotlinx.coroutines.sync.Mutex()
    private val personPortraitCache = HashMap<Int, String>()

    internal fun hydratePersonPortraitCache(entries: Map<Int, String>) {
        entries.forEach { (id, url) ->
            if (id > 0) personPortraitCache[id] = url
        }
    }

    internal suspend fun snapshotPersonPortraitCache(): Map<Int, String> =
        personPortraitCacheMutex.withLock { HashMap(personPortraitCache) }

    private data class CachedItemMeta(
        val genres: List<String>,
        val isDocumentary: Boolean,
        val releaseDate: String? = null,
    )

    private val metaCache = HashMap<String, CachedItemMeta>()

    /**
     * Enriches Simkl library items (which omit `genres` and far-future release dates on `/sync/all-items`)
     * with real genres (including TMDB genre ID 99 / IMDb "Documentary") and exact release dates.
     * Uses bounded concurrency + in-memory session caching so repeated calls are instantaneous.
     */
    suspend fun enrichItemsMetadata(
        items: List<MediaItem>,
        todayIso: String = localDateIsoToday(),
    ): List<MediaItem> = withContext(Dispatchers.Default) {
        if (items.isEmpty()) return@withContext items
        val sem = Semaphore(8)
        coroutineScope {
            items.map { item ->
                async {
                    val imdb = item.imdbId?.takeIf { it.startsWith("tt") } ?: return@async item
                    val cacheKey = "${item.type}:$imdb"
                    val cached = metaCache[cacheKey]
                    val meta = cached ?: sem.withPermit {
                        fetchCinemetaGenresAndDate(item.type, imdb)?.also { metaCache[cacheKey] = it }
                    }
                    if (meta == null) return@async item
                    val nextGenres = if (item.genres.isNotEmpty()) item.genres else meta.genres
                    val isDoc = item.isDocumentary || meta.isDocumentary ||
                        nextGenres.any { it.equals("Documentary", ignoreCase = true) }
                    val relDate = item.releaseDate ?: meta.releaseDate
                    val futureRelease = relDate != null && relDate.length == 10 && relDate > todayIso
                    item.copy(
                        genres = nextGenres,
                        isDocumentary = isDoc,
                        releaseDate = relDate,
                        isUnreleased = item.isUnreleased || futureRelease,
                    )
                }
            }.awaitAll()
        }
    }

    private suspend fun fetchCinemetaGenresAndDate(type: MediaType, imdbId: String): CachedItemMeta? {
        val seg = if (type == MediaType.SERIES) "series" else "movie"
        val resp = executeHttp("GET", "https://v3-cinemeta.strem.io/meta/$seg/$imdbId.json", null, null, null, null)
        if (resp.ioError || resp.code !in 200..299 || resp.body.isBlank()) return null
        return try {
            val root = json.parseToJsonElement(resp.body) as? JsonObject ?: return null
            val meta = root["meta"] as? JsonObject ?: return null
            val genres = (meta["genres"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
            val isDoc = genres.any { it.equals("Documentary", ignoreCase = true) }
            val released = meta["released"]?.jsonPrimitive?.contentOrNull?.take(10)?.takeIf { it.length == 10 }
            CachedItemMeta(genres = genres, isDocumentary = isDoc, releaseDate = released)
        } catch (_: Throwable) {
            null
        }
    }

    private data class HttpResp(
        val code: Int,
        val body: String,
        val ioError: Boolean = false,
        val errMsg: String = "",
        val retryAfterSec: Long = 0L,
    )

    suspend fun startDeviceAuth(clientId: String): SimklDeviceAuthSession = withContext(Dispatchers.Default) {
        val cleanId = sanitizeClientId(clientId)
        if (cleanId.isBlank()) {
            return@withContext SimklDeviceAuthSession(error = "Add your Simkl Client ID first.")
        }
        val form = "client_id=${urlEncode(cleanId)}&scope=${urlEncode(SCOPE)}"
        val v2Resp = postForm("$API_BASE/oauth2/device", form, cleanId)
        if (v2Resp.ioError) {
            return@withContext SimklDeviceAuthSession(error = "Could not reach Simkl: ${v2Resp.errMsg}")
        }
        val v2Session = parseV2DeviceAuthResponse(v2Resp.code, v2Resp.body)
        if (v2Session.error.isEmpty() && v2Session.userCode.isNotEmpty()) {
            return@withContext v2Session
        }

        // Automatic fallback for legacy Simkl V1 Client IDs (`GET /oauth/pin`) when `/oauth2/device` rejects
        // the client (400/401/403/412). If V1 also rejects, return a clear diagnostic telling the user
        // whether they picked the wrong App Type or pasted an invalid Client ID.
        if (v2Resp.code in setOf(400, 401, 403, 412)) {
            val v1Resp = executeHttp(
                method = "GET",
                url = "$API_BASE/oauth/pin?client_id=${urlEncode(cleanId)}",
                contentTypeStr = null,
                body = null,
                clientId = cleanId,
                bearerToken = null,
            )
            if (!v1Resp.ioError) {
                val v1Session = parseV1PinInitResponse(v1Resp.code, v1Resp.body)
                if (v1Session.error.isEmpty() && v1Session.userCode.isNotEmpty()) {
                    return@withContext v1Session
                }
                return@withContext SimklDeviceAuthSession(
                    error = formatPinAuthError(v2Resp.code, v2Resp.body, v1Resp.code, v1Resp.body),
                )
            }
        }
        v2Session
    }

    internal fun parseV2DeviceAuthResponse(
        httpCode: Int,
        body: String,
        nowMs: Long = currentTimeMillis(),
    ): SimklDeviceAuthSession = try {
        val obj = json.parseToJsonElement(body.ifBlank { "{}" }).jsonObject
        val dCode = obj["device_code"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val uCode = obj["user_code"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (httpCode in 200..299 && dCode.isNotEmpty() && uCode.isNotEmpty()) {
            val uri = obj["verification_uri"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.ifBlank { null }
                ?: DEFAULT_PIN_URL
            val uriComplete = obj["verification_uri_complete"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.ifBlank { null }
                ?: "$uri?user_code=${urlEncode(uCode)}"
            val expIn = obj["expires_in"]?.jsonPrimitive?.intOrNull ?: 900
            val interval = maxOf(5, obj["interval"]?.jsonPrimitive?.intOrNull ?: 5)
            SimklDeviceAuthSession(
                deviceCode = dCode,
                userCode = uCode,
                verificationUri = uri,
                verificationUriComplete = uriComplete,
                expiresAtMs = nowMs + expIn * 1000L,
                intervalSec = interval,
                isLegacyV1 = false,
            )
        } else {
            val desc = obj["error_description"]?.jsonPrimitive?.contentOrNull
                ?: obj["message"]?.jsonPrimitive?.contentOrNull
                ?: obj["error"]?.jsonPrimitive?.contentOrNull
                ?: "HTTP $httpCode"
            SimklDeviceAuthSession(error = "Simkl rejected auth ($httpCode): $desc")
        }
    } catch (t: Throwable) {
        SimklDeviceAuthSession(error = "Auth error: ${t.message}")
    }

    internal fun parseV1PinInitResponse(
        httpCode: Int,
        body: String,
        nowMs: Long = currentTimeMillis(),
    ): SimklDeviceAuthSession = try {
        val obj = json.parseToJsonElement(body.ifBlank { "{}" }).jsonObject
        val result = obj["result"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val uCode = obj["user_code"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (httpCode in 200..299 && result.equals("OK", ignoreCase = true) && uCode.isNotEmpty()) {
            val rawUrl = obj["verification_url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val baseUri = if (rawUrl.startsWith("http")) {
                rawUrl.substringBefore("?").removeSuffix("/$uCode").ifBlank { DEFAULT_PIN_URL }
            } else {
                DEFAULT_PIN_URL
            }
            val completeUri = when {
                rawUrl.startsWith("http") && rawUrl.contains(uCode, ignoreCase = true) -> rawUrl
                else -> "${baseUri.trimEnd('/')}/${urlEncode(uCode)}"
            }
            val expIn = obj["expires_in"]?.jsonPrimitive?.intOrNull ?: 900
            val interval = maxOf(5, obj["interval"]?.jsonPrimitive?.intOrNull ?: 5)
            SimklDeviceAuthSession(
                deviceCode = uCode,
                userCode = uCode,
                verificationUri = baseUri,
                verificationUriComplete = completeUri,
                expiresAtMs = nowMs + expIn * 1000L,
                intervalSec = interval,
                isLegacyV1 = true,
            )
        } else {
            val desc = obj["message"]?.jsonPrimitive?.contentOrNull
                ?: obj["error"]?.jsonPrimitive?.contentOrNull
                ?: "HTTP $httpCode"
            SimklDeviceAuthSession(error = "Simkl V1 PIN failed ($httpCode): $desc")
        }
    } catch (t: Throwable) {
        SimklDeviceAuthSession(error = "Auth error: ${t.message}")
    }

    internal fun formatPinAuthError(
        v2Code: Int,
        v2Body: String,
        v1Code: Int,
        v1Body: String,
    ): String {
        val v2Obj = runCatching { json.parseToJsonElement(v2Body.ifBlank { "{}" }).jsonObject }.getOrNull()
        val v1Obj = runCatching { json.parseToJsonElement(v1Body.ifBlank { "{}" }).jsonObject }.getOrNull()
        val v2Err = v2Obj?.get("error")?.jsonPrimitive?.contentOrNull.orEmpty()
        val v2Desc = v2Obj?.get("error_description")?.jsonPrimitive?.contentOrNull
            ?: v2Obj?.get("message")?.jsonPrimitive?.contentOrNull
            ?: ""
        val v1Err = v1Obj?.get("error")?.jsonPrimitive?.contentOrNull.orEmpty()
        val v1Desc = v1Obj?.get("message")?.jsonPrimitive?.contentOrNull.orEmpty()

        val isWrongV2AppType = v1Desc.contains("OAuth 2.0", ignoreCase = true) ||
            v1Desc.contains("oauth2/device", ignoreCase = true) ||
            v2Err.equals("unauthorized_client", ignoreCase = true) ||
            v2Desc.contains("device", ignoreCase = true) && v2Desc.contains("not", ignoreCase = true)
        if (isWrongV2AppType) {
            return "This Simkl app is not set to \"TV, devices & command line\". Create a new app at simkl.com/settings/developer, choose \"TV, devices & command line\" (no Redirect URI), and paste its Client ID."
        }

        val isUnknownClient = v2Err.equals("invalid_client", ignoreCase = true) ||
            v1Err.equals("client_id_failed", ignoreCase = true) ||
            v2Desc.contains("client_id", ignoreCase = true)
        if (isUnknownClient) {
            return "Simkl did not recognize this Client ID. Double-check that you copied the full Client ID (not Client Secret) from simkl.com/settings/developer."
        }

        val detail = v2Desc.ifBlank { v2Err }.ifBlank { v1Desc }.ifBlank { "HTTP $v2Code" }
        return "Simkl rejected PIN request ($v2Code): $detail"
    }

    suspend fun pollDeviceToken(
        clientId: String,
        deviceCode: String,
        isLegacyV1: Boolean = false,
    ): SimklPollResult = withContext(Dispatchers.Default) {
        val cleanId = sanitizeClientId(clientId)
        if (isLegacyV1) {
            val resp = executeHttp(
                method = "GET",
                url = "$API_BASE/oauth/pin/${urlEncode(deviceCode.trim())}?client_id=${urlEncode(cleanId)}",
                contentTypeStr = null,
                body = null,
                clientId = cleanId,
                bearerToken = null,
            )
            if (resp.ioError) {
                return@withContext SimklPollResult(SimklPollStatus.PENDING, message = "Waiting (network retry)...")
            }
            return@withContext parseV1PinPollResponse(resp.code, resp.body)
        }
        val form = "grant_type=${urlEncode("urn:ietf:params:oauth:grant-type:device_code")}" +
            "&client_id=${urlEncode(cleanId)}&device_code=${urlEncode(deviceCode.trim())}"
        val resp = postForm("$API_BASE/oauth2/token", form, cleanId)
        if (resp.ioError) {
            return@withContext SimklPollResult(SimklPollStatus.PENDING, message = "Waiting (network retry)...")
        }
        parseV2TokenPollResponse(resp.code, resp.body)
    }

    internal fun parseV2TokenPollResponse(httpCode: Int, body: String): SimklPollResult = try {
        val obj = json.parseToJsonElement(body.ifBlank { "{}" }).jsonObject
        val at = obj["access_token"]?.jsonPrimitive?.contentOrNull ?: ""
        if (httpCode in 200..299 && at.isNotEmpty()) {
            SimklPollResult(
                status = SimklPollStatus.SUCCESS,
                accessToken = at,
                refreshToken = obj["refresh_token"]?.jsonPrimitive?.contentOrNull ?: "",
                expiresInSec = obj["expires_in"]?.jsonPrimitive?.longOrNull ?: 604800L,
                message = "Connected to Simkl!",
            )
        } else {
            when (obj["error"]?.jsonPrimitive?.contentOrNull ?: "") {
                "authorization_pending" -> SimklPollResult(SimklPollStatus.PENDING, message = "Enter code at simkl.com/pin...")
                "slow_down" -> SimklPollResult(SimklPollStatus.SLOW_DOWN, message = "Polling slower...")
                "access_denied" -> SimklPollResult(SimklPollStatus.DENIED, message = "Authorization denied on Simkl.")
                "expired_token" -> SimklPollResult(SimklPollStatus.EXPIRED, message = "PIN expired. Generate a new code.")
                else -> SimklPollResult(
                    SimklPollStatus.ERROR,
                    message = obj["error_description"]?.jsonPrimitive?.contentOrNull ?: "HTTP $httpCode",
                )
            }
        }
    } catch (_: Throwable) {
        SimklPollResult(SimklPollStatus.PENDING, message = "Polling...")
    }

    internal fun parseV1PinPollResponse(httpCode: Int, body: String): SimklPollResult = try {
        val obj = json.parseToJsonElement(body.ifBlank { "{}" }).jsonObject
        val result = obj["result"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val at = obj["access_token"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (httpCode in 200..299 && result.equals("OK", ignoreCase = true) && at.isNotEmpty()) {
            SimklPollResult(
                status = SimklPollStatus.SUCCESS,
                accessToken = at,
                refreshToken = "",
                expiresInSec = 0L,
                message = "Connected to Simkl!",
            )
        } else {
            val msg = obj["message"]?.jsonPrimitive?.contentOrNull.orEmpty()
            when {
                msg.contains("pending", ignoreCase = true) ->
                    SimklPollResult(SimklPollStatus.PENDING, message = "Enter code at simkl.com/pin...")
                msg.contains("expired", ignoreCase = true) || msg.contains("not found", ignoreCase = true) ->
                    SimklPollResult(SimklPollStatus.EXPIRED, message = "PIN expired. Generate a new code.")
                msg.contains("denied", ignoreCase = true) ->
                    SimklPollResult(SimklPollStatus.DENIED, message = "Authorization denied on Simkl.")
                httpCode == 429 ->
                    SimklPollResult(SimklPollStatus.SLOW_DOWN, message = "Polling slower...")
                else ->
                    SimklPollResult(SimklPollStatus.PENDING, message = msg.ifBlank { "Enter code at simkl.com/pin..." })
            }
        }
    } catch (_: Throwable) {
        SimklPollResult(SimklPollStatus.PENDING, message = "Polling...")
    }

    suspend fun refreshAccessToken(clientId: String, refreshToken: String): SimklPollResult = withContext(Dispatchers.Default) {
        val cleanId = sanitizeClientId(clientId)
        val cleanRefresh = sanitizeClientId(refreshToken)
        val form = "grant_type=refresh_token&client_id=${urlEncode(cleanId)}&refresh_token=${urlEncode(cleanRefresh)}"
        val resp = postForm("$API_BASE/oauth2/token", form, cleanId)
        if (resp.ioError || resp.code !in 200..299) {
            return@withContext SimklPollResult(SimklPollStatus.ERROR, message = "Refresh failed (${resp.code})")
        }
        val obj = json.parseToJsonElement(resp.body.ifBlank { "{}" }).jsonObject
        val at = obj["access_token"]?.jsonPrimitive?.contentOrNull ?: ""
        if (at.isEmpty()) {
            SimklPollResult(SimklPollStatus.ERROR, message = "Empty token on refresh")
        } else {
            SimklPollResult(
                status = SimklPollStatus.SUCCESS,
                accessToken = at,
                refreshToken = obj["refresh_token"]?.jsonPrimitive?.contentOrNull ?: cleanRefresh,
                expiresInSec = obj["expires_in"]?.jsonPrimitive?.longOrNull ?: 604800L,
            )
        }
    }

    suspend fun revokeToken(clientId: String, token: String) = withContext(Dispatchers.Default) {
        val cleanId = sanitizeClientId(clientId)
        val cleanToken = sanitizeClientId(token)
        if (cleanId.isBlank() || cleanToken.isBlank()) return@withContext
        val form = "token=${urlEncode(cleanToken)}&client_id=${urlEncode(cleanId)}"
        runCatching { postForm("$API_BASE/oauth2/revoke", form, cleanId) }
    }

    data class AccountSettings(val userId: Long?, val username: String, val plan: String?)

    suspend fun fetchAccountSettings(clientId: String, accessToken: String): AccountSettings? = withContext(Dispatchers.Default) {
        if (clientId.isBlank() || accessToken.isBlank()) return@withContext null
        val response = executeHttp("GET", "$API_BASE/users/settings", null, null, clientId, accessToken)
        if (response.ioError || response.code !in 200..299) return@withContext null
        runCatching {
            val root = json.parseToJsonElement(response.body).jsonObject
            val account = root["account"]?.jsonObject
            val user = root["user"]?.jsonObject
            AccountSettings(
                userId = account?.get("id")?.jsonPrimitive?.longOrNull
                    ?: user?.get("id")?.jsonPrimitive?.longOrNull
                    ?: user?.get("ids")?.jsonObject?.get("simkl")?.jsonPrimitive?.longOrNull,
                username = user?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty(),
                plan = account?.get("type")?.jsonPrimitive?.contentOrNull?.lowercase(),
            )
        }.getOrNull()
    }

    suspend fun fetchWatchingShows(clientId: String, accessToken: String): List<SimklWatchingShow> =
        withContext(Dispatchers.Default) {
            val url = "$API_BASE/sync/all-items/shows/watching?allow_rewatch=yes&extended=full&episode_watched_at=yes"
            val resp = executeHttp("GET", url, null, null, clientId, accessToken)
            if (resp.ioError || resp.code !in 200..299) return@withContext emptyList()
            parseWatchingShowsJson(resp.body)
        }

    suspend fun fetchPlanToWatch(clientId: String, accessToken: String): SimklPlanToWatch =
        withContext(Dispatchers.Default) {
            if (clientId.isBlank() || accessToken.isBlank()) return@withContext SimklPlanToWatch()
            coroutineScope {
                val moviesDef = async {
                    val resp = executeHttp(
                        "GET",
                        "$API_BASE/sync/all-items/movies/plantowatch?extended=full",
                        null,
                        null,
                        clientId,
                        accessToken,
                    )
                    if (!resp.ioError && resp.code in 200..299) parsePlanToWatchMoviesJson(resp.body) else emptyList()
                }
                val showsDef = async {
                    val resp = executeHttp(
                        "GET",
                        "$API_BASE/sync/all-items/shows/plantowatch?extended=full",
                        null,
                        null,
                        clientId,
                        accessToken,
                    )
                    if (!resp.ioError && resp.code in 200..299) parsePlanToWatchShowsJson(resp.body, "shows") else emptyList()
                }
                val animeDef = async {
                    val resp = executeHttp(
                        "GET",
                        "$API_BASE/sync/all-items/anime/plantowatch?extended=full",
                        null,
                        null,
                        clientId,
                        accessToken,
                    )
                    if (!resp.ioError && resp.code in 200..299) parsePlanToWatchShowsJson(resp.body, "anime") else emptyList()
                }
                val movies = moviesDef.await()
                val shows = (showsDef.await() + animeDef.await())
                    .distinctBy { it.canonicalKey() }
                SimklPlanToWatch(movies = movies, shows = shows)
            }
        }

    suspend fun fetchCompletedWatchedIndex(clientId: String, accessToken: String): WatchedIndex =
        withContext(Dispatchers.Default) {
            if (clientId.isBlank() || accessToken.isBlank()) return@withContext WatchedIndex.EMPTY
            coroutineScope {
                val moviesDef = async {
                    val resp = executeHttp(
                        "GET",
                        "$API_BASE/sync/all-items/movies/completed?extended=full",
                        null,
                        null,
                        clientId,
                        accessToken,
                    )
                    if (!resp.ioError && resp.code in 200..299) {
                        parseCompletedItemsJson(resp.body, arrayKey = "movies", entryKey = "movie", mediaType = MediaType.MOVIE)
                    } else {
                        emptyList()
                    }
                }
                val showsDef = async {
                    val resp = executeHttp(
                        "GET",
                        "$API_BASE/sync/all-items/shows/completed?extended=full",
                        null,
                        null,
                        clientId,
                        accessToken,
                    )
                    if (!resp.ioError && resp.code in 200..299) {
                        parseCompletedItemsJson(resp.body, arrayKey = "shows", entryKey = "show", mediaType = MediaType.SERIES)
                    } else {
                        emptyList()
                    }
                }
                val animeDef = async {
                    val resp = executeHttp(
                        "GET",
                        "$API_BASE/sync/all-items/anime/completed?extended=full",
                        null,
                        null,
                        clientId,
                        accessToken,
                    )
                    if (!resp.ioError && resp.code in 200..299) {
                        parseCompletedItemsJson(resp.body, arrayKey = "anime", entryKey = "show", mediaType = MediaType.SERIES)
                    } else {
                        emptyList()
                    }
                }
                WatchedIndex.fromRecords(moviesDef.await() + showsDef.await() + animeDef.await())
            }
        }

    internal fun parseCompletedItemsJson(
        body: String,
        arrayKey: String,
        entryKey: String,
        mediaType: MediaType,
    ): List<WatchedTitleRecord> = try {
        val root = json.parseToJsonElement(body).jsonObject
        val arr = root[arrayKey]?.jsonArray ?: return emptyList()
        val out = ArrayList<WatchedTitleRecord>(arr.size)
        for (el in arr) {
            val entry = el.jsonObject
            val statusStr = entry["status"]?.jsonPrimitive?.contentOrNull
            if (statusStr != null && !statusStr.equals("completed", ignoreCase = true)) continue
            val media = entry[entryKey]?.jsonObject
                ?: entry["movie"]?.jsonObject
                ?: entry["show"]?.jsonObject
                ?: continue
            val title = media["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
            val ids = media["ids"]?.jsonObject
            val simklId = ids?.get("simkl")?.jsonPrimitive?.longOrNull
                ?: ids?.get("simkl_id")?.jsonPrimitive?.longOrNull
                ?: 0L
            val imdbId = ids?.get("imdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
            val tmdbId = ids?.get("tmdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val year = media["year"]?.jsonPrimitive?.intOrNull?.takeIf { it > 1900 }
            out.add(
                WatchedTitleRecord(
                    type = mediaType,
                    title = title,
                    year = year,
                    imdbId = imdbId,
                    tmdbId = tmdbId,
                    simklId = simklId.takeIf { it > 0L },
                    canonicalId = imdbId ?: if (simklId > 0L) "simkl_$simklId" else null,
                ),
            )
        }
        out
    } catch (_: Throwable) {
        emptyList()
    }

    /**
     * Cross-references the user's tracked Simkl shows (Watching + Plan to Watch) and movies (Plan to Watch)
     * against Simkl's live release calendars (`data.simkl.in/calendar/...`) to surface real release alerts
     * right in Andromeda's top header bell and dedicated Simkl tab.
     */
    data class CalendarSyncBundle(
        val enrichedPlanToWatch: SimklPlanToWatch,
        val enrichedWatchlist: List<MediaItem> = emptyList(),
        val releaseNotifications: List<SimklReleaseNotification>,
    )

    suspend fun syncCalendarsForUserLists(
        watchingShows: List<SimklWatchingShow>,
        planToWatch: SimklPlanToWatch,
        libraryWatchlist: List<MediaItem> = emptyList(),
        todayIso: String = localDateIsoToday(),
    ): CalendarSyncBundle = withContext(Dispatchers.Default) {
        if (watchingShows.isEmpty() && planToWatch.isEmpty && libraryWatchlist.isEmpty()) {
            return@withContext CalendarSyncBundle(planToWatch, libraryWatchlist, emptyList())
        }
        coroutineScope {
            val tvDef = async {
                val r = executeHttp("GET", "https://data.simkl.in/calendar/tv.json", null, null, null, null)
                if (!r.ioError && r.code in 200..299) r.body else ""
            }
            val animeDef = async {
                val r = executeHttp("GET", "https://data.simkl.in/calendar/anime.json", null, null, null, null)
                if (!r.ioError && r.code in 200..299) r.body else ""
            }
            val moviesDef = async {
                val r = executeHttp("GET", "https://data.simkl.in/calendar/movie_release.json", null, null, null, null)
                if (!r.ioError && r.code in 200..299) r.body else ""
            }
            val tvJson = tvDef.await()
            val animeJson = animeDef.await()
            val movieJson = moviesDef.await()
            val notifications = matchReleaseNotifications(
                watchingShows = watchingShows,
                planToWatch = planToWatch,
                tvCalendarJson = tvJson,
                animeCalendarJson = animeJson,
                movieCalendarJson = movieJson,
                todayIso = todayIso,
            )
            val enrichedPtw = annotatePlanToWatchUpcoming(
                planToWatch = planToWatch,
                tvCalendarJson = tvJson,
                animeCalendarJson = animeJson,
                movieCalendarJson = movieJson,
                todayIso = todayIso,
            )
            val enrichedWl = annotateWatchlistUpcoming(
                items = libraryWatchlist,
                tvCalendarJson = tvJson,
                animeCalendarJson = animeJson,
                movieCalendarJson = movieJson,
                todayIso = todayIso,
            )
            CalendarSyncBundle(
                enrichedPlanToWatch = enrichedPtw,
                enrichedWatchlist = enrichedWl,
                releaseNotifications = notifications,
            )
        }
    }

    suspend fun fetchWatchingCalendar(items: List<MediaItem>, todayIso: String): List<MediaItem> =
        coroutineScope {
            suspend fun fetchCalendar(kind: String): String {
                val response = executeHttp("GET", "https://data.simkl.in/calendar/$kind.json", null, null, null, null)
                return if (!response.ioError && response.code in 200..299) response.body else ""
            }
            val tv = async { if (items.any { !it.isAnime }) fetchCalendar("tv") else "" }
            val anime = async { if (items.any { it.isAnime }) fetchCalendar("anime") else "" }
            val dates = buildUpcomingShowAirDateMap(tv.await(), anime.await(), todayIso)
            items.mapNotNull { item ->
                val next = findReturningShowAirDate(item, dates) ?: return@mapNotNull null
                if (next.season < 1 || next.episode < 1) return@mapNotNull null
                item.copy(
                    releaseDate = next.airDateIso,
                    upcomingSeason = next.season,
                    upcomingEpisode = next.episode,
                    isUnreleased = false,
                    isNewSeason = next.episode == 1,
                )
            }
        }

    internal fun restoreWatchingSchedule(
        shows: List<SimklWatchingShow>,
        watching: List<MediaItem>,
        savedSchedule: List<MediaItem>,
        cache: Map<String, SimklUpcomingCacheEntry>,
        todayIso: String = localDateIsoToday(),
    ): List<MediaItem> {
        val hydrated = savedSchedule.map { item ->
            val entry = cache[upcomingCacheKey(item)]
            if (entry == null || entry.releaseDate != item.releaseDate) item else item.copy(
                upcomingSeason = entry.season,
                upcomingEpisode = entry.episode,
                isNewSeason = item.isNewSeason && entry.episode <= 1,
            )
        }
        val restored = shows.mapNotNull { show ->
            val media = show.toMediaItem()
            val item = watching.firstOrNull { it.sameSeries(media) } ?: media
            val entry = cache[upcomingCacheKey(item)] ?: return@mapNotNull null
            // A dated episode is useful even if the metadata refresh TTL elapsed while the app was closed.
            if (entry.season < show.lastSeason ||
                entry.season == show.lastSeason && entry.episode <= show.lastEpisode
            ) return@mapNotNull null
            buildUpcomingItemFromCacheEntry(SimklTrackedItem("watching", item = item), entry, todayIso)
        }
        return mergeWatchingSchedule(hydrated, restored)
    }

    internal fun mergeWatchingSchedule(saved: List<MediaItem>, updated: List<MediaItem>): List<MediaItem> =
        sortUpcomingChronologically(
            saved.filterNot { old -> updated.any { it.sameSeries(old) } } + updated,
            excludeMissingDates = false,
        )

    internal fun annotateWatchlistUpcoming(
        items: List<MediaItem>,
        tvCalendarJson: String,
        animeCalendarJson: String,
        movieCalendarJson: String,
        todayIso: String = localDateIsoToday(),
    ): List<MediaItem> {
        if (items.isEmpty()) return emptyList()
        val discovery = dev.couchplay.shared.data.sources.DiscoveryFeedProvider(http)
        val mainIndex = discovery.buildUpcomingIndex(movieCalendarJson, tvCalendarJson, todayIso)
        val animeIndex = if (animeCalendarJson.isNotBlank()) {
            discovery.buildUpcomingIndex("", animeCalendarJson, todayIso)
        } else {
            null
        }
        val returningMap = buildUpcomingShowAirDateMap(tvCalendarJson, animeCalendarJson, todayIso)

        return items.map { item ->
            var tagged = discovery.annotateUpcoming(item, todayIso, mainIndex)
            if (!tagged.isUnreleased && animeIndex != null) {
                tagged = discovery.annotateUpcoming(tagged, todayIso, animeIndex)
            }
            if (tagged.type == MediaType.SERIES && !tagged.isUnreleased) {
                val nextAir = findReturningShowAirDate(tagged, returningMap)
                if (nextAir != null) {
                    val isSeasonOnePremiere = nextAir.season == 1 && nextAir.episode == 1 &&
                        (tagged.year == null || tagged.year >= (todayIso.take(4).toIntOrNull() ?: 2026))
                    tagged = tagged.copy(
                        releaseDate = nextAir.airDateIso,
                        isUnreleased = isSeasonOnePremiere,
                        isNewSeason = !isSeasonOnePremiere && nextAir.episode <= 1,
                        upcomingSeason = nextAir.season,
                        upcomingEpisode = nextAir.episode,
                        imdbId = tagged.imdbId ?: nextAir.imdbId,
                        tmdbId = tagged.tmdbId ?: nextAir.tmdbId,
                    )
                }
            }
            tagged
        }
    }

    private data class UpcomingShowAir(
        val airDateIso: String,
        val season: Int,
        val episode: Int,
        val imdbId: String? = null,
        val tmdbId: String? = null,
    )

    private fun buildUpcomingShowAirDateMap(
        tvCalendarJson: String,
        animeCalendarJson: String,
        todayIso: String,
    ): Map<String, UpcomingShowAir> {
        val out = HashMap<String, UpcomingShowAir>()
        fun scan(raw: String) {
            if (raw.isBlank()) return
            val arr = runCatching { json.parseToJsonElement(raw).jsonArray }.getOrNull() ?: return
            for (el in arr) {
                val obj = el as? JsonObject ?: continue
                val airDate = (obj["date"]?.jsonPrimitive?.contentOrNull
                    ?: obj["release_date"]?.jsonPrimitive?.contentOrNull
                    ?: "").take(10)
                if (airDate.length != 10 || airDate <= todayIso) continue
                val epObj = obj["episode"] as? JsonObject
                val season = epObj?.get("season")?.jsonPrimitive?.intOrNull ?: 0
                val episode = epObj?.get("episode")?.jsonPrimitive?.intOrNull ?: 0
                val ids = obj["ids"] as? JsonObject
                val imdbId = ids?.get("imdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
                val tmdbId = ids?.get("tmdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val simklId = ids?.get("simkl_id")?.jsonPrimitive?.longOrNull
                    ?: ids?.get("simkl")?.jsonPrimitive?.longOrNull
                    ?: 0L
                val title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val entry = UpcomingShowAir(airDate, season, episode, imdbId, tmdbId)

                fun putIfEarlier(key: String) {
                    val prev = out[key]
                    if (prev == null || entry.airDateIso < prev.airDateIso) out[key] = entry
                }
                if (imdbId != null) putIfEarlier("imdb:$imdbId")
                if (tmdbId != null) putIfEarlier("tmdb:$tmdbId")
                if (simklId > 0L) putIfEarlier("simkl:$simklId")
                val nt = normalizeTitle(title)
                if (nt.isNotBlank()) putIfEarlier("title:$nt")
            }
        }
        scan(tvCalendarJson)
        scan(animeCalendarJson)
        return out
    }

    private fun findReturningShowAirDate(
        item: MediaItem,
        map: Map<String, UpcomingShowAir>,
    ): UpcomingShowAir? {
        item.imdbId?.takeIf { it.startsWith("tt") }?.let { map["imdb:$it"]?.let { m -> return m } }
        item.tmdbId?.takeIf { it.isNotBlank() }?.let { map["tmdb:$it"]?.let { m -> return m } }
        item.simklId?.takeIf { it > 0L }?.let { map["simkl:$it"]?.let { m -> return m } }
        val nt = normalizeTitle(item.title)
        if (nt.isNotBlank()) map["title:$nt"]?.let { return it }
        return null
    }

    internal fun annotatePlanToWatchUpcoming(
        planToWatch: SimklPlanToWatch,
        tvCalendarJson: String,
        animeCalendarJson: String,
        movieCalendarJson: String,
        todayIso: String = localDateIsoToday(),
    ): SimklPlanToWatch {
        return SimklPlanToWatch(
            movies = annotateWatchlistUpcoming(planToWatch.movies, tvCalendarJson, animeCalendarJson, movieCalendarJson, todayIso),
            shows = annotateWatchlistUpcoming(planToWatch.shows, tvCalendarJson, animeCalendarJson, movieCalendarJson, todayIso),
        )
    }

    suspend fun fetchReleaseNotifications(
        watchingShows: List<SimklWatchingShow>,
        planToWatch: SimklPlanToWatch,
        todayIso: String = localDateIsoToday(),
    ): List<SimklReleaseNotification> =
        syncCalendarsForUserLists(watchingShows, planToWatch, todayIso = todayIso).releaseNotifications

    internal fun matchReleaseNotifications(
        watchingShows: List<SimklWatchingShow>,
        planToWatch: SimklPlanToWatch,
        tvCalendarJson: String,
        animeCalendarJson: String,
        movieCalendarJson: String,
        todayIso: String,
    ): List<SimklReleaseNotification> {
        val trackedShowSimklIds = HashSet<Long>()
        val trackedShowImdbIds = HashSet<String>()
        val trackedShowTitles = HashSet<String>()

        watchingShows.forEach { s ->
            if (s.simklId > 0L) trackedShowSimklIds.add(s.simklId)
            s.imdbId?.takeIf { it.startsWith("tt") }?.let { trackedShowImdbIds.add(it) }
            if (s.normalizedTitle.isNotBlank()) trackedShowTitles.add(s.normalizedTitle)
        }
        planToWatch.shows.forEach { s ->
            s.id.removePrefix("simkl_").toLongOrNull()?.let { trackedShowSimklIds.add(it) }
            s.imdbId?.takeIf { it.startsWith("tt") }?.let { trackedShowImdbIds.add(it) }
            val nt = normalizeTitle(s.title)
            if (nt.isNotBlank()) trackedShowTitles.add(nt)
        }

        val trackedMovieSimklIds = HashSet<Long>()
        val trackedMovieImdbIds = HashSet<String>()
        val trackedMovieTitles = HashSet<String>()
        planToWatch.movies.forEach { m ->
            m.id.removePrefix("simkl_").toLongOrNull()?.let { trackedMovieSimklIds.add(it) }
            m.imdbId?.takeIf { it.startsWith("tt") }?.let { trackedMovieImdbIds.add(it) }
            val nt = normalizeTitle(m.title)
            if (nt.isNotBlank()) trackedMovieTitles.add(nt)
        }

        val out = ArrayList<SimklReleaseNotification>()

        fun scanEpisodeCalendar(raw: String) {
            if (raw.isBlank()) return
            val arr = runCatching { json.parseToJsonElement(raw).jsonArray }.getOrNull() ?: return
            for (el in arr) {
                val o = el.jsonObject
                val title = o["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                val ids = o["ids"]?.jsonObject
                val sid = ids?.get("simkl_id")?.jsonPrimitive?.longOrNull
                    ?: ids?.get("simkl")?.jsonPrimitive?.longOrNull
                    ?: 0L
                val imdbId = ids?.get("imdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
                val tmdbId = ids?.get("tmdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val normT = normalizeTitle(title)
                val matches = (sid > 0L && sid in trackedShowSimklIds) ||
                    (imdbId != null && imdbId in trackedShowImdbIds) ||
                    (normT.isNotBlank() && normT in trackedShowTitles)
                if (!matches) continue

                val airDateIso = (o["date"]?.jsonPrimitive?.contentOrNull
                    ?: o["release_date"]?.jsonPrimitive?.contentOrNull
                    ?: "").take(10)
                if (airDateIso.length != 10) continue

                val epObj = o["episode"]?.jsonObject
                val sNum = epObj?.get("season")?.jsonPrimitive?.intOrNull ?: 0
                val eNum = epObj?.get("episode")?.jsonPrimitive?.intOrNull ?: 0
                val isReleased = airDateIso <= todayIso
                val label = when {
                    airDateIso == todayIso -> "Aired Today"
                    isReleased -> "Out ${dev.couchplay.shared.data.sources.DiscoveryFeedProvider.formatShortDate(airDateIso)}"
                    else -> "Airs ${dev.couchplay.shared.data.sources.DiscoveryFeedProvider.formatShortDate(airDateIso)}"
                }
                val sub = if (sNum > 0 && eNum > 0) {
                    "S$sNum · E${eNum.toString().padStart(2, '0')}"
                } else {
                    "New Episode"
                }
                val posterSlug = o["poster"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val canonicalId = imdbId ?: if (sid > 0L) "simkl_$sid" else "simkl_$normT"
                val mediaItem = MediaItem(
                    id = canonicalId,
                    sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                    type = MediaType.SERIES,
                    title = title,
                    year = airDateIso.take(4).toIntOrNull(),
                    posterUrl = posterSlug?.let { "https://simkl.in/posters/${it}_m.jpg" }
                        ?: imdbId?.let { "https://images.metahub.space/poster/medium/$it/img" },
                    backdropUrl = imdbId?.let { "https://images.metahub.space/background/medium/$it/img" },
                    logoUrl = imdbId?.let { "https://images.metahub.space/logo/medium/$it/img" },
                    imdbId = imdbId,
                    tmdbId = tmdbId,
                    releaseDate = airDateIso,
                    isUnreleased = !isReleased,
                    badgeLabel = sub,
                )
                out.add(
                    SimklReleaseNotification(
                        id = "tv_${canonicalId}_${sNum}_${eNum}_$airDateIso",
                        mediaItem = mediaItem,
                        title = title,
                        subtitle = sub,
                        airDateIso = airDateIso,
                        airDateLabel = label,
                        isReleased = isReleased,
                        season = sNum,
                        episode = eNum,
                    ),
                )
            }
        }

        fun scanMovieCalendar(raw: String) {
            if (raw.isBlank()) return
            val arr = runCatching { json.parseToJsonElement(raw).jsonArray }.getOrNull() ?: return
            for (el in arr) {
                val o = el.jsonObject
                val title = o["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                val ids = o["ids"]?.jsonObject
                val sid = ids?.get("simkl_id")?.jsonPrimitive?.longOrNull
                    ?: ids?.get("simkl")?.jsonPrimitive?.longOrNull
                    ?: 0L
                val imdbId = ids?.get("imdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
                val tmdbId = ids?.get("tmdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val normT = normalizeTitle(title)
                val matches = (sid > 0L && sid in trackedMovieSimklIds) ||
                    (imdbId != null && imdbId in trackedMovieImdbIds) ||
                    (normT.isNotBlank() && normT in trackedMovieTitles)
                if (!matches) continue

                val relDate = (o["release_date"]?.jsonPrimitive?.contentOrNull
                    ?: o["date"]?.jsonPrimitive?.contentOrNull
                    ?: "").take(10)
                if (relDate.length != 10) continue

                val isReleased = relDate <= todayIso
                val label = when {
                    relDate == todayIso -> "Out Today"
                    isReleased -> "Released ${dev.couchplay.shared.data.sources.DiscoveryFeedProvider.formatShortDate(relDate)}"
                    else -> "Releases ${dev.couchplay.shared.data.sources.DiscoveryFeedProvider.formatShortDate(relDate)}"
                }
                val posterSlug = o["poster"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val canonicalId = imdbId ?: if (sid > 0L) "simkl_$sid" else "simkl_$normT"
                val mediaItem = MediaItem(
                    id = canonicalId,
                    sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                    type = MediaType.MOVIE,
                    title = title,
                    year = relDate.take(4).toIntOrNull(),
                    posterUrl = posterSlug?.let { "https://simkl.in/posters/${it}_m.jpg" }
                        ?: imdbId?.let { "https://images.metahub.space/poster/medium/$it/img" },
                    backdropUrl = imdbId?.let { "https://images.metahub.space/background/medium/$it/img" },
                    logoUrl = imdbId?.let { "https://images.metahub.space/logo/medium/$it/img" },
                    imdbId = imdbId,
                    tmdbId = tmdbId,
                    releaseDate = relDate,
                    isUnreleased = !isReleased,
                )
                out.add(
                    SimklReleaseNotification(
                        id = "mv_${canonicalId}_$relDate",
                        mediaItem = mediaItem,
                        title = title,
                        subtitle = "Movie Release",
                        airDateIso = relDate,
                        airDateLabel = label,
                        isReleased = isReleased,
                    ),
                )
            }
        }

        scanEpisodeCalendar(tvCalendarJson)
        scanEpisodeCalendar(animeCalendarJson)
        scanMovieCalendar(movieCalendarJson)

        // Collapse strictly to 1 notification/card per show or movie (never repeat the same show per episode)
        val perTitle = out
            .groupBy { "${it.mediaItem.type}:${it.mediaItem.canonicalKey()}" }
            .values
            .mapNotNull { group ->
                val releasedGroup = group.filter { it.isReleased }
                if (releasedGroup.isNotEmpty()) {
                    val best = releasedGroup.maxWithOrNull(
                        compareBy<SimklReleaseNotification> { it.airDateIso }
                            .thenBy { it.season }
                            .thenBy { it.episode },
                    ) ?: return@mapNotNull null
                    if (releasedGroup.size > 1 && best.mediaItem.type == MediaType.SERIES) {
                        val multiSub = "${releasedGroup.size} New Episodes · ${best.subtitle}"
                        best.copy(
                            id = "grp_${best.mediaItem.type}_${best.mediaItem.canonicalKey()}_${best.airDateIso}",
                            subtitle = multiSub,
                            mediaItem = best.mediaItem.copy(badgeLabel = "${releasedGroup.size} NEW EPS"),
                        )
                    } else {
                        best.copy(id = "grp_${best.mediaItem.type}_${best.mediaItem.canonicalKey()}_${best.airDateIso}")
                    }
                } else {
                    val soonest = group.minWithOrNull(
                        compareBy<SimklReleaseNotification> { it.airDateIso }
                            .thenBy { it.season }
                            .thenBy { it.episode },
                    ) ?: return@mapNotNull null
                    soonest.copy(id = "grp_${soonest.mediaItem.type}_${soonest.mediaItem.canonicalKey()}_${soonest.airDateIso}")
                }
            }

        val released = perTitle.filter { it.isReleased }.sortedByDescending { it.airDateIso }
        val upcoming = perTitle.filter { !it.isReleased }.sortedBy { it.airDateIso }
        return (released + upcoming).take(30)
    }

    internal fun parsePlanToWatchMoviesJson(body: String): List<MediaItem> =
        parsePlanToWatchArray(body, arrayKey = "movies", entryKey = "movie", mediaType = MediaType.MOVIE)

    internal fun parsePlanToWatchShowsJson(body: String, arrayKey: String = "shows"): List<MediaItem> =
        parsePlanToWatchArray(body, arrayKey = arrayKey, entryKey = "show", mediaType = MediaType.SERIES)

    private fun parsePlanToWatchArray(
        body: String,
        arrayKey: String,
        entryKey: String,
        mediaType: MediaType,
    ): List<MediaItem> {
        return try {
            val root = json.parseToJsonElement(body).jsonObject
            val arr = root[arrayKey]?.jsonArray ?: return emptyList()
            val parsed = ArrayList<Pair<String, MediaItem>>()
            for (el in arr) {
                val entry = el.jsonObject
                val statusStr = entry["status"]?.jsonPrimitive?.contentOrNull
                if (statusStr != null && !statusStr.equals("plantowatch", ignoreCase = true)) continue
                val media = entry[entryKey]?.jsonObject
                    ?: entry["show"]?.jsonObject
                    ?: entry["movie"]?.jsonObject
                    ?: continue
                val title = media["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                val ids = media["ids"]?.jsonObject
                val simklId = ids?.get("simkl")?.jsonPrimitive?.longOrNull
                    ?: ids?.get("simkl_id")?.jsonPrimitive?.longOrNull
                    ?: 0L
                val imdbId = ids?.get("imdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
                val tmdbId = ids?.get("tmdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val year = media["year"]?.jsonPrimitive?.intOrNull?.takeIf { it > 1900 }
                val releasedIso = (media["released"]?.jsonPrimitive?.contentOrNull
                    ?: media["release_date"]?.jsonPrimitive?.contentOrNull
                    ?: media["first_aired"]?.jsonPrimitive?.contentOrNull
                    ?: "").take(10).takeIf { it.length == 10 }
                val mediaStatus = media["status"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
                val todayIso = localDateIsoToday()
                val todayYear = todayIso.take(4).toIntOrNull() ?: 2026
                val isUnreleased = when {
                    releasedIso != null -> releasedIso > todayIso
                    mediaStatus in UNRELEASED_SIMKL_STATUSES -> true
                    year != null && year > todayYear -> true
                    else -> false
                }
                val posterSlug = media["poster"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val posterUrl = posterSlug?.let { "https://simkl.in/posters/${it}_m.jpg" }
                    ?: imdbId?.let { "https://images.metahub.space/poster/medium/$it/img" }
                val backdropUrl = imdbId?.let { "https://images.metahub.space/background/medium/$it/img" }
                val logoUrl = imdbId?.let { "https://images.metahub.space/logo/medium/$it/img" }
                val rating = entry["user_rating"]?.jsonPrimitive?.doubleOrNull
                    ?: media["ratings"]?.jsonObject?.get("imdb")?.jsonObject?.get("rating")?.jsonPrimitive?.doubleOrNull
                val addedAt = entry["added_to_watchlist_at"]?.jsonPrimitive?.contentOrNull
                    ?: entry["last_watched_at"]?.jsonPrimitive?.contentOrNull
                    ?: ""
                val canonicalId = imdbId ?: if (simklId > 0L) "simkl_$simklId" else "simkl_${normalizeTitle(title)}"

                parsed.add(
                    addedAt to MediaItem(
                        id = canonicalId,
                        sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                        type = mediaType,
                        title = title,
                        year = year,
                        posterUrl = posterUrl,
                        backdropUrl = backdropUrl,
                        logoUrl = logoUrl,
                        rating = if (isUnreleased) null else rating,
                        imdbId = imdbId,
                        tmdbId = tmdbId,
                        simklId = simklId.takeIf { it > 0L },
                        releaseDate = releasedIso,
                        isUnreleased = isUnreleased,
                        isAnime = (arrayKey == "anime"),
                    ),
                )
            }
            parsed
                .sortedByDescending { it.first }
                .map { it.second }
                .distinctBy { it.canonicalKey() }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    internal fun parseWatchingShowsJson(body: String): List<SimklWatchingShow> = try {
        val root = json.parseToJsonElement(body).jsonObject
        val arr = root["shows"]?.jsonArray ?: return emptyList()
        val deduped = HashMap<Long, SimklWatchingShow>()
        for (el in arr) {
            val item = el.jsonObject
            val rawStatus = item["status"]?.jsonPrimitive?.contentOrNull?.lowercase()
            if (rawStatus != null && rawStatus != "watching") continue
            val show = item["show"]?.jsonObject ?: continue
            val idsObj = show["ids"]?.jsonObject
            val sid = idsObj?.get("simkl")?.jsonPrimitive?.longOrNull ?: 0L
            if (sid <= 0L) continue
            val title = show["title"]?.jsonPrimitive?.contentOrNull ?: continue
            val year = show["year"]?.jsonPrimitive?.intOrNull ?: 0
            val imdbId = idsObj?.get("imdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
            val tmdbId = idsObj?.get("tmdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val posterSlug = show["poster"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            val posterUrl = posterSlug?.let { "https://simkl.in/posters/${it}_m.jpg" }
                ?: imdbId?.let { "https://images.metahub.space/poster/medium/$it/img" }
            val backdropUrl = imdbId?.let { "https://images.metahub.space/background/medium/$it/img" }
            val lastWatchedAt = item["last_watched_at"]?.jsonPrimitive?.contentOrNull ?: ""
            val rewatchId = item["rewatch_id"]?.jsonPrimitive?.longOrNull ?: 0L
            val isActiveRewatch = rewatchId > 0L ||
                item["is_rewatch"]?.jsonPrimitive?.contentOrNull == "true" ||
                item["rewatch_status"]?.jsonPrimitive?.contentOrNull.equals("active", true)
            val runtimeMin = show["runtime"]?.jsonPrimitive?.intOrNull ?: 0

            val (lastS0, lastE0) = parseSimklSe(item["last_watched"]?.jsonPrimitive?.contentOrNull)
            var lastS = lastS0
            var lastE = lastE0
            val (maxS, maxE) = findMaxEpisodeInSeasons(item["seasons"]?.jsonArray)
            if (maxS > 0 && (lastS <= 0 || isActiveRewatch)) {
                lastS = maxS
                lastE = maxE
            }
            val rawNextStr = item["next_to_watch"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val hasExplicitNullNext = item.containsKey("next_to_watch") && rawNextStr.isEmpty()
            val watchedCount = item["watched_episodes_count"]?.jsonPrimitive?.intOrNull ?: 0
            val totalCount = item["total_episodes_count"]?.jsonPrimitive?.intOrNull ?: 0
            val notAiredCount = item["not_aired_episodes_count"]?.jsonPrimitive?.intOrNull ?: 0
            val airedCount = (totalCount - notAiredCount).coerceAtLeast(0)
            // Simkl sets next_to_watch=null whenever all AIRED episodes are watched (even when future
            // seasons exist in total_episodes_count / not_aired_episodes_count).
            val hasUnwatched = when {
                isActiveRewatch -> true
                rawNextStr.isNotEmpty() -> true
                hasExplicitNullNext -> false
                else -> airedCount > 0 && watchedCount < airedCount
            }

            var (nextS, nextE) = parseSimklSe(rawNextStr)
            if (nextS <= 0 && hasUnwatched) {
                if (lastS > 0 && lastE > 0) {
                    nextS = lastS
                    nextE = lastE + 1
                } else if (isActiveRewatch) {
                    nextS = 1
                    nextE = if (watchedCount > 0) watchedCount + 1 else 1
                }
            }
            val ws = SimklWatchingShow(
                simklId = sid,
                title = title,
                normalizedTitle = normalizeTitle(title),
                year = year,
                lastSeason = lastS,
                lastEpisode = lastE,
                nextSeason = nextS,
                nextEpisode = nextE,
                runtimeMin = runtimeMin,
                lastWatchedAt = lastWatchedAt,
                isActiveRewatch = isActiveRewatch,
                rewatchId = rewatchId,
                imdbId = imdbId,
                tmdbId = tmdbId,
                posterUrl = posterUrl,
                backdropUrl = backdropUrl,
                hasUnwatchedEpisodes = hasUnwatched,
                watchedEpisodesCount = watchedCount,
            )
            val existing = deduped[sid]
            if (existing == null ||
                (ws.isActiveRewatch && !existing.isActiveRewatch) ||
                (ws.isActiveRewatch == existing.isActiveRewatch && ws.lastWatchedAt > existing.lastWatchedAt)
            ) {
                deduped[sid] = ws
            }
        }
        deduped.values.sortedByDescending { it.lastWatchedAt }
    } catch (_: Throwable) {
        emptyList()
    }

    suspend fun resolveCandidate(
        clientId: String,
        accessToken: String,
        item: MediaItem,
        season: Int,
        episode: Int,
        episodeTitle: String,
        watchingCache: List<SimklWatchingShow>,
        isRewatch: Boolean = false,
    ): SimklCandidate? = withContext(Dispatchers.Default) {
        val isShow = item.type == MediaType.SERIES
        val normTitle = normalizeTitle(item.title)
        val effectiveSimkl = item.simklId?.takeIf { it > 0L }
        val effectiveImdb = item.imdbId?.trim()?.takeIf { it.startsWith("tt", ignoreCase = true) }
            ?: item.id.trim().takeIf { it.startsWith("tt", ignoreCase = true) }
        val effectiveTmdb = item.tmdbId?.trim()?.takeIf { it.all(Char::isDigit) && it.isNotBlank() }
            ?: item.id.trim().takeIf { it.startsWith("tmdb:", ignoreCase = true) }
                ?.removePrefix("tmdb:")?.trim()?.takeIf { it.all(Char::isDigit) && it.isNotBlank() }

        val localMatch = watchingCache.firstOrNull { ws ->
            (effectiveSimkl != null && ws.simklId == effectiveSimkl) ||
                (!effectiveImdb.isNullOrBlank() && ws.imdbId?.equals(effectiveImdb, ignoreCase = true) == true) ||
                (!effectiveTmdb.isNullOrBlank() && ws.tmdbId == effectiveTmdb)
        } ?: watchingCache.firstOrNull { ws ->
            ws.normalizedTitle == normTitle &&
                (item.year == null || ws.year <= 1900 || ws.year == item.year)
        }

        var resolvedId = effectiveSimkl ?: localMatch?.simklId ?: 0L
        // Simkl's POST /sync/history resolves external imdb/tmdb IDs server-side without pre-searching,
        // so only call /search/$endpoint when we lack every reliable identifier (avoids 429 bursts).
        if (resolvedId <= 0L && effectiveImdb.isNullOrBlank() && effectiveTmdb.isNullOrBlank() &&
            clientId.isNotBlank() && item.title.isNotBlank()
        ) {
            val endpoint = if (isShow) "tv" else "movie"
            val resp = executeHttp(
                "GET",
                "$API_BASE/search/$endpoint?q=${urlEncode(item.title)}&limit=10&client_id=${urlEncode(clientId)}",
                null,
                null,
                clientId,
                accessToken.ifBlank { null },
            )
            if (!resp.ioError && resp.code in 200..299) {
                resolvedId = parseBestTitleMatch(resp.body, normTitle, item.year ?: 0)
            }
        }

        if (resolvedId <= 0L && effectiveImdb.isNullOrBlank() && effectiveTmdb.isNullOrBlank() && item.title.isBlank()) {
            return@withContext null
        }

        val likelyRewatch = if (isShow && localMatch != null && season > 0 && episode > 0 && localMatch.lastSeason > 0) {
            season < localMatch.lastSeason || (season == localMatch.lastSeason && episode <= localMatch.lastEpisode)
        } else {
            false
        }

        SimklCandidate(
            simklId = resolvedId,
            isShow = isShow,
            title = item.title,
            episodeTitle = episodeTitle,
            year = item.year ?: 0,
            season = if (isShow) season else 0,
            episode = if (isShow) episode else 0,
            rewatchId = localMatch?.rewatchId ?: 0L,
            isLikelyRewatch = likelyRewatch || isRewatch,
            imdbId = effectiveImdb ?: localMatch?.imdbId,
            tmdbId = effectiveTmdb ?: localMatch?.tmdbId,
            isAnime = item.isAnime,
        )
    }

    suspend fun markWatched(
        clientId: String,
        accessToken: String,
        candidate: SimklCandidate,
    ): Pair<SimklMarkResult, String?> = withContext(Dispatchers.Default) {
        if (clientId.isBlank() || accessToken.isBlank()) {
            return@withContext SimklMarkResult(SimklMarkStatus.NOT_SIGNED_IN, message = "Connect Simkl in Settings first") to null
        }
        val payload = buildHistoryPayloadJson(candidate, candidate.explicitRewatchAtMs?.let {
            dev.couchplay.shared.platform.isoUtcFromEpochMs(it)
        } ?: isoUtcNow())
        val endpoint = if (candidate.isShow || candidate.movieRewatchAtMs != null)
            "$API_BASE/sync/history?allow_rewatch=yes" else "$API_BASE/sync/history"
        val resp = executeHttp(
            "POST",
            endpoint,
            "application/json",
            payload,
            clientId,
            accessToken,
        )
        if (resp.ioError || resp.code == 429 || isWriteLockRateLimit(resp.code, resp.body) || resp.code >= 500) {
            val queuedMsg = when {
                isDailyQuotaLimit(resp.code, resp.body) -> "Simkl daily API limit reached — queued"
                resp.code == 429 -> "Simkl rate limit — queued for sync"
                else -> "Offline — queued for Simkl"
            }
            val retryMs = historyBackoffMs(resp.code, resp.body, resp.retryAfterSec)
            return@withContext SimklMarkResult(SimklMarkStatus.QUEUED_OFFLINE, retryAfterMs = retryMs, message = queuedMsg) to payload
        }
        if (resp.code !in 200..299) {
            return@withContext SimklMarkResult(SimklMarkStatus.ERROR, message = "Simkl HTTP ${resp.code}") to null
        }
        if (candidate.explicitRewatchAtMs != null) return@withContext parseMovieRewatchResult(resp.body, candidate.isShow) to null
        val bodyLow = resp.body.lowercase()
        val proBlocked = bodyLow.contains("\"pro_required\"")
        val tooSoon = bodyLow.contains("\"too_soon\"")
        val rewatch = !proBlocked && !tooSoon && (
            bodyLow.contains("\"rewatch_status\":\"rewatch\"") ||
                bodyLow.contains("\"rewatch_status\":\"active\"") ||
                bodyLow.contains("\"rewatch_status\":\"completed\"") ||
                (candidate.isLikelyRewatch && !bodyLow.contains("\"first_watch\""))
            )
        val label = if (candidate.isShow && candidate.season > 0 && candidate.episode > 0) {
            "${candidate.title} S${candidate.season} E${candidate.episode}"
        } else {
            candidate.title
        }
        val msg = when {
            proBlocked -> "Rewatch needs Simkl PRO ($label)"
            tooSoon -> "Already watched <2d ago ($label)"
            rewatch -> "Rewatch +1 · $label"
            else -> "Marked $label watched"
        }
        SimklMarkResult(SimklMarkStatus.OK, isRewatch = rewatch, message = msg) to null
    }

    internal fun parseMovieRewatchResult(body: String, episode: Boolean = false): SimklMarkResult {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
        val added = root?.get("added") as? JsonObject
        val rows = (added?.get("statuses") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject } +
            (root?.get("errors") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val responses = rows.flatMap { row -> listOfNotNull(row["response"] as? JsonObject, row) } + listOfNotNull(root)
        fun field(obj: JsonObject, key: String) = (obj[key] as? JsonPrimitive)?.contentOrNull
        val confirmed = responses.firstNotNullOfOrNull { response ->
            val status = field(response, "rewatch_status")
            val id = field(response, "rewatch_id")?.toLongOrNull()?.takeIf { it > 0 }
            if (id != null && (status == "completed" || episode && status in setOf("active", "closed"))) {
                SimklMarkResult(SimklMarkStatus.OK, isRewatch = true, confirmedRewatchId = id,
                    rewatchComplete = status == "completed")
            } else null
        }
        if (confirmed != null) return confirmed
        val reasons = responses.flatMap { listOfNotNull(field(it, "rewatch_status"), field(it, "code")) }.toSet()
        if ("too_soon" in reasons) return SimklMarkResult(SimklMarkStatus.ERROR, rewatchTooSoon = true)
        val message = when {
            "pro_required" in reasons -> "SIMKL rewatches require PRO or VIP."
            "first_watch" in reasons || "not_eligible" in reasons ->
                "SIMKL did not find an eligible previous watch to rewatch."
            added != null && field(added, if (episode) "episodes" else "movies") == "0" ->
                "SIMKL did not add a rewatch for that date. Check that it is at least 48 hours after the previous viewing."
            else -> "SIMKL did not confirm a new rewatch for this date."
        }
        return SimklMarkResult(SimklMarkStatus.ERROR, message = message)
    }

    suspend fun removeFromWatching(
        clientId: String,
        accessToken: String,
        simklId: Long,
        imdbId: String? = null,
    ): Boolean = withContext(Dispatchers.Default) {
        if (clientId.isBlank() || accessToken.isBlank()) return@withContext false
        if (simklId <= 0L && imdbId.isNullOrBlank()) return@withContext false
        val payload = buildMoveToListPayloadJson(simklId = simklId, imdbId = imdbId, targetList = "hold")
        val resp = executeHttp(
            "POST",
            "$API_BASE/sync/add-to-list",
            "application/json",
            payload,
            clientId,
            accessToken,
        )
        !resp.ioError && resp.code in 200..299
    }

    internal fun buildMoveToListPayloadJson(
        simklId: Long,
        imdbId: String? = null,
        targetList: String = "hold",
    ): String {
        val root = buildJsonObject {
            put(
                "shows",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("to", targetList)
                            put(
                                "ids",
                                buildJsonObject {
                                    if (simklId > 0L) put("simkl", simklId)
                                    if (!imdbId.isNullOrBlank()) put("imdb", imdbId)
                                },
                            )
                        },
                    )
                },
            )
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    internal fun buildItemSyncPayloadJson(
        item: MediaItem,
        resolvedSimklId: Long? = null,
        toList: String? = null,
    ): String {
        val bucketKey = when {
            item.type == MediaType.MOVIE -> "movies"
            item.isAnime -> "anime"
            else -> "shows"
        }
        val effectiveSimkl = resolvedSimklId?.takeIf { it > 0L } ?: item.simklId?.takeIf { it > 0L }
        val effectiveImdb = item.imdbId?.takeIf { it.startsWith("tt", ignoreCase = true) }
            ?: item.id.takeIf { it.startsWith("tt", ignoreCase = true) }
        val effectiveTmdb = item.tmdbId?.toLongOrNull()?.takeIf { it > 0L }
            ?: item.id.takeIf { it.startsWith("tmdb:", ignoreCase = true) }
                ?.removePrefix("tmdb:")?.toLongOrNull()?.takeIf { it > 0L }
        val root = buildJsonObject {
            put(
                bucketKey,
                buildJsonArray {
                    add(
                        buildJsonObject {
                            if (!toList.isNullOrBlank()) put("to", toList)
                            if (item.title.isNotBlank()) put("title", item.title)
                            item.year?.takeIf { it > 1900 }?.let { put("year", it) }
                            val hasIds = effectiveSimkl != null || !effectiveImdb.isNullOrBlank() || effectiveTmdb != null
                            if (hasIds) {
                                put(
                                    "ids",
                                    buildJsonObject {
                                        if (effectiveSimkl != null) put("simkl", effectiveSimkl)
                                        if (!effectiveImdb.isNullOrBlank()) put("imdb", effectiveImdb)
                                        if (effectiveTmdb != null) put("tmdb", effectiveTmdb)
                                    },
                                )
                            }
                        },
                    )
                },
            )
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    suspend fun setListStatus(clientId: String, token: String, item: MediaItem, status: WatchStatus): Boolean {
        if (status !in WatchStatus.options(item.type)) return false
        val payload = buildItemSyncPayloadJson(item, toList = status.simklName)
        val response = executeHttp("POST", "$API_BASE/sync/add-to-list", "application/json", payload, clientId, token)
        return !response.ioError && response.code in 200..299
    }

    suspend fun removeWatchedHistory(
        clientId: String,
        accessToken: String,
        item: MediaItem,
        resolvedSimklId: Long? = null,
    ): Boolean = withContext(Dispatchers.Default) {
        if (clientId.isBlank() || accessToken.isBlank()) return@withContext false
        val payload = buildItemSyncPayloadJson(item = item, resolvedSimklId = resolvedSimklId)
        var resp = executeHttp(
            "POST",
            "$API_BASE/sync/history/remove",
            "application/json",
            payload,
            clientId,
            accessToken,
        )
        if (isDailyQuotaLimit(resp.code, resp.body)) {
            return@withContext false
        }
        if (resp.code == 429 || isWriteLockRateLimit(resp.code, resp.body)) {
            val waitMs = if (resp.code == 400) 1_200L else resp.retryAfterSec.coerceIn(1L, 3L) * 1_000L
            delay(waitMs)
            resp = executeHttp(
                "POST",
                "$API_BASE/sync/history/remove",
                "application/json",
                payload,
                clientId,
                accessToken,
            )
        }
        !resp.ioError && resp.code in 200..299
    }

    suspend fun addToWatchlist(
        clientId: String,
        accessToken: String,
        item: MediaItem,
        resolvedSimklId: Long? = null,
    ): Boolean = withContext(Dispatchers.Default) {
        if (clientId.isBlank() || accessToken.isBlank()) return@withContext false
        val payload = buildItemSyncPayloadJson(item = item, resolvedSimklId = resolvedSimklId, toList = "plantowatch")
        var resp = executeHttp(
            "POST",
            "$API_BASE/sync/add-to-list",
            "application/json",
            payload,
            clientId,
            accessToken,
        )
        if (isDailyQuotaLimit(resp.code, resp.body)) {
            return@withContext false
        }
        if (resp.code == 429 || isWriteLockRateLimit(resp.code, resp.body)) {
            val waitMs = if (resp.code == 400) 1_200L else resp.retryAfterSec.coerceIn(1L, 3L) * 1_000L
            delay(waitMs)
            resp = executeHttp(
                "POST",
                "$API_BASE/sync/add-to-list",
                "application/json",
                payload,
                clientId,
                accessToken,
            )
        }
        !resp.ioError && resp.code in 200..299
    }

    suspend fun removeFromWatchlist(
        clientId: String,
        accessToken: String,
        item: MediaItem,
        resolvedSimklId: Long? = null,
    ): Boolean = removeWatchedHistory(clientId, accessToken, item, resolvedSimklId)

    suspend fun setFavorite(
        clientId: String,
        accessToken: String,
        item: MediaItem,
        add: Boolean,
        resolvedSimklId: Long? = null,
    ): Boolean = withContext(Dispatchers.Default) {
        if (clientId.isBlank() || accessToken.isBlank()) return@withContext false
        val payload = buildItemSyncPayloadJson(item = item, resolvedSimklId = resolvedSimklId)
        val endpoint = if (add) "$API_BASE/lists/favorites" else "$API_BASE/lists/favorites/remove"
        val resp = executeHttp(
            "POST",
            endpoint,
            "application/json",
            payload,
            clientId,
            accessToken,
        )
        !resp.ioError && resp.code in 200..299
    }

    internal fun parseCreateCustomListResponse(
        body: String,
        fallbackName: String,
        fallbackDescription: String = "",
    ): SimklCustomList? = runCatching {
        val root = json.parseToJsonElement(body) as? JsonObject ?: return@runCatching null
        val listObj = (root["list"] as? JsonObject) ?: root
        val id = listObj["id"].asSafeLongOrNull()?.takeIf { it > 0L } ?: return@runCatching null
        val name = listObj["name"].asSafeStringOrNull()?.takeIf { it.isNotBlank() } ?: fallbackName.trim()
        val desc = extractListDescription(listObj["description"]).ifBlank { fallbackDescription.trim() }
        val updatedAt = listObj["updated_at"].asSafeStringOrNull().orEmpty()
        SimklCustomList(
            id = id,
            name = name,
            description = desc,
            sourceUrl = "https://simkl.com/list/$id",
            updatedAt = updatedAt,
            itemsCount = (listObj["counts"] as? JsonObject)?.get("items").asSafeIntOrNull() ?: 0,
            isOwnedByUser = true,
        )
    }.getOrNull()

    suspend fun createCustomList(
        clientId: String,
        accessToken: String,
        name: String,
        description: String = "",
        privacy: String = "public",
    ): SimklListMutationResult = withContext(Dispatchers.Default) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            return@withContext SimklListMutationResult(ok = false, errorMessage = "List name is required.")
        }
        if (clientId.isBlank() || accessToken.isBlank()) {
            return@withContext SimklListMutationResult(ok = false, errorMessage = "Connect Simkl first.")
        }
        val normalizedPrivacy = when (privacy.trim().lowercase()) {
            "private", "unlisted" -> privacy.trim().lowercase()
            else -> "public"
        }
        val cidParam = urlEncode(sanitizeClientId(clientId))
        val body = buildJsonObject {
            put("name", cleanName)
            if (description.trim().isNotEmpty()) put("description", description.trim())
            put("privacy", normalizedPrivacy)
        }.toString()
        val resp = executeHttp(
            "POST",
            "$API_BASE/lists?client_id=$cidParam&app-name=Andromeda&app-version=1.5",
            "application/json",
            body,
            clientId,
            accessToken,
        )
        if (resp.ioError) {
            return@withContext SimklListMutationResult(
                ok = false,
                errorMessage = resp.errMsg.ifBlank { "Could not reach Simkl." },
            )
        }
        if (resp.code == 401 || resp.code == 403) {
            return@withContext SimklListMutationResult(
                ok = false,
                httpCode = resp.code,
                requiresProOrV2 = true,
                errorMessage = "Simkl requires an Auth V2 token and Simkl PRO/VIP account to create custom lists via API (HTTP ${resp.code}).",
            )
        }
        if (resp.code !in 200..299) {
            return@withContext SimklListMutationResult(
                ok = false,
                httpCode = resp.code,
                errorMessage = "Simkl returned HTTP ${resp.code} creating list.",
            )
        }
        val created = parseCreateCustomListResponse(resp.body, cleanName, description)
            ?: return@withContext SimklListMutationResult(
                ok = false,
                httpCode = resp.code,
                errorMessage = "Simkl created list but response could not be parsed.",
            )
        SimklListMutationResult(ok = true, list = created, httpCode = resp.code)
    }

    suspend fun setCustomListItem(
        clientId: String,
        accessToken: String,
        listId: Long,
        item: MediaItem,
        add: Boolean,
        resolvedSimklId: Long? = null,
    ): SimklListMutationResult = withContext(Dispatchers.Default) {
        if (listId <= 0L) {
            return@withContext SimklListMutationResult(ok = false, errorMessage = "Invalid list ID.")
        }
        if (clientId.isBlank() || accessToken.isBlank()) {
            return@withContext SimklListMutationResult(ok = false, errorMessage = "Connect Simkl first.")
        }
        val cidParam = urlEncode(sanitizeClientId(clientId))
        val appParams = "client_id=$cidParam&app-name=Andromeda&app-version=1.5"
        val endpoint = if (add) {
            "$API_BASE/lists/$listId/items?$appParams"
        } else {
            "$API_BASE/lists/$listId/items/remove?$appParams"
        }
        val payload = buildItemSyncPayloadJson(item = item, resolvedSimklId = resolvedSimklId)
        val resp = executeHttp("POST", endpoint, "application/json", payload, clientId, accessToken)
        if (resp.ioError) {
            return@withContext SimklListMutationResult(
                ok = false,
                errorMessage = resp.errMsg.ifBlank { "Could not reach Simkl." },
            )
        }
        if (resp.code == 401 || resp.code == 403) {
            return@withContext SimklListMutationResult(
                ok = false,
                httpCode = resp.code,
                requiresProOrV2 = true,
                errorMessage = "Simkl requires an Auth V2 token and Simkl PRO/VIP account to edit custom lists via API (HTTP ${resp.code}).",
            )
        }
        if (resp.code !in 200..299) {
            return@withContext SimklListMutationResult(
                ok = false,
                httpCode = resp.code,
                errorMessage = "Simkl returned HTTP ${resp.code} updating list.",
            )
        }
        SimklListMutationResult(ok = true, httpCode = resp.code)
    }

    internal suspend fun postQueuedPayload(clientId: String, accessToken: String, payload: String, remove: Boolean = false, allowRewatch: Boolean = true): Long =
        withContext(Dispatchers.Default) {
            val resp = executeHttp(
                "POST",
                when {
                    remove -> "$API_BASE/sync/history/remove"
                    allowRewatch -> "$API_BASE/sync/history?allow_rewatch=yes"
                    else -> "$API_BASE/sync/history"
                },
                "application/json",
                payload,
                clientId,
                accessToken,
            )
            val backoff = historyBackoffMs(resp.code, resp.body, resp.retryAfterSec)
            when {
                !resp.ioError && resp.code in 200..299 -> 0L
                remove && !resp.ioError && resp.code in 400..499 && backoff == 0L -> -1L
                else -> backoff.coerceAtLeast(60_000L)
            }
        }

    internal fun buildBatchHistoryPayloadJson(
        movies: List<LocalWatchedMovieSync>,
        shows: List<LocalWatchedShowSync>,
    ): String {
        val root = buildJsonObject {
            if (movies.isNotEmpty()) {
                put(
                    "movies",
                    buildJsonArray {
                        for (mv in movies) {
                            add(
                                buildJsonObject {
                                    if (mv.title.isNotBlank()) put("title", mv.title)
                                    put("watched_at", mv.watchedAtIso)
                                    put(
                                        "ids",
                                        buildJsonObject {
                                            mv.simklId?.takeIf { it > 0L }?.let { put("simkl", it) }
                                            mv.imdbId?.takeIf { it.isNotBlank() }?.let { put("imdb", it) }
                                            mv.tmdbId?.takeIf { it > 0L }?.let { put("tmdb", it) }
                                        },
                                    )
                                },
                            )
                        }
                    },
                )
            }
            if (shows.isNotEmpty()) {
                put(
                    "shows",
                    buildJsonArray {
                        for (sh in shows) {
                            add(
                                buildJsonObject {
                                    if (sh.title.isNotBlank()) put("title", sh.title)
                                    put(
                                        "ids",
                                        buildJsonObject {
                                            sh.simklId?.takeIf { it > 0L }?.let { put("simkl", it) }
                                            sh.imdbId?.takeIf { it.isNotBlank() }?.let { put("imdb", it) }
                                            sh.tmdbId?.takeIf { it > 0L }?.let { put("tmdb", it) }
                                        },
                                    )
                                    if (sh.markWholeShow || sh.episodes.isEmpty()) {
                                        put("watched_at", sh.watchedAtIso)
                                    } else {
                                        val bySeason = sh.episodes
                                            .groupBy { it.season }
                                            .entries
                                            .sortedBy { it.key }
                                        put(
                                            "seasons",
                                            buildJsonArray {
                                                for ((seasonNum, eps) in bySeason) {
                                                    add(
                                                        buildJsonObject {
                                                            put("number", seasonNum)
                                                            put(
                                                                "episodes",
                                                                buildJsonArray {
                                                                    for (ep in eps.sortedBy { it.episode }) {
                                                                        add(
                                                                            buildJsonObject {
                                                                                put("number", ep.episode)
                                                                                put("watched_at", ep.watchedAtIso)
                                                                            },
                                                                        )
                                                                    }
                                                                },
                                                            )
                                                        },
                                                    )
                                                }
                                            },
                                        )
                                    }
                                },
                            )
                        }
                    },
                )
            }
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    suspend fun pushBatchWatchedHistory(
        clientId: String,
        accessToken: String,
        movies: List<LocalWatchedMovieSync>,
        shows: List<LocalWatchedShowSync>,
    ): Boolean = withContext(Dispatchers.Default) {
        if (movies.isEmpty() && shows.isEmpty()) return@withContext true
        if (clientId.isBlank() || accessToken.isBlank()) return@withContext false

        val movieChunks = movies.chunked(50)
        val showChunks = shows.chunked(50)
        for (chunk in movieChunks) {
            val payload = buildBatchHistoryPayloadJson(movies = chunk, shows = emptyList())
            val resp = executeHttp(
                "POST",
                "$API_BASE/sync/history",
                "application/json",
                payload,
                clientId,
                accessToken,
            )
            if (resp.ioError || resp.code !in 200..299) return@withContext false
        }
        for (chunk in showChunks) {
            val payload = buildBatchHistoryPayloadJson(movies = emptyList(), shows = chunk)
            val resp = executeHttp(
                "POST",
                "$API_BASE/sync/history",
                "application/json",
                payload,
                clientId,
                accessToken,
            )
            if (resp.ioError || resp.code !in 200..299) return@withContext false
        }
        true
    }

    internal fun buildHistoryPayloadJson(candidate: SimklCandidate, watchedAtIso: String?): String {
        val root = buildJsonObject {
            val tmdbLong = candidate.tmdbId?.trim()?.toLongOrNull()?.takeIf { it > 0L }
            val cleanImdb = candidate.imdbId?.trim()?.takeIf { it.startsWith("tt", ignoreCase = true) }
            val ids = buildJsonObject {
                if (candidate.simklId > 0L) put("simkl", candidate.simklId)
                if (!cleanImdb.isNullOrBlank()) put("imdb", cleanImdb)
                if (tmdbLong != null) put("tmdb", tmdbLong)
            }
            val bucketKey = when {
                candidate.isShow && candidate.isAnime -> "anime"
                candidate.isShow -> "shows"
                else -> "movies"
            }
            val episodes = candidate.seriesRewatchEpisodes.ifEmpty {
                setOfNotNull(EpisodeKey(candidate.season, candidate.episode)
                    .takeIf { it.season > 0 && it.episode > 0 })
            }
            if (candidate.isShow && episodes.isNotEmpty()) {
                put(bucketKey, buildJsonArray {
                    add(buildJsonObject {
                        if (candidate.title.isNotBlank()) put("title", candidate.title)
                        if (candidate.year > 1900) put("year", candidate.year)
                        put("ids", ids)
                        if (candidate.rewatchId > 0L) put("rewatch_id", candidate.rewatchId)
                        if (candidate.episodeRewatchAtMs != null) put("is_rewatch", true)
                        if (candidate.seriesRewatchEpisodes.isNotEmpty() && watchedAtIso != null) put("watched_at", watchedAtIso)
                        put("seasons", buildJsonArray {
                            for ((season, seasonEpisodes) in episodes.sorted().groupBy { it.season }) {
                                add(buildJsonObject {
                                    put("number", season)
                                    put("episodes", buildJsonArray {
                                        for (episode in seasonEpisodes) add(buildJsonObject {
                                            put("number", episode.episode)
                                            if (watchedAtIso != null) put("watched_at", watchedAtIso)
                                        })
                                    })
                                })
                            }
                        })
                    })
                })
            } else if (candidate.isShow) {
                put(
                    bucketKey,
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                if (candidate.title.isNotBlank()) put("title", candidate.title)
                                if (candidate.year > 1900) put("year", candidate.year)
                                put("ids", ids)
                                if (candidate.rewatchId > 0L) put("rewatch_id", candidate.rewatchId)
                                if (watchedAtIso != null) put("watched_at", watchedAtIso)
                            },
                        )
                    },
                )
            } else {
                put(
                    bucketKey,
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                if (candidate.title.isNotBlank()) put("title", candidate.title)
                                if (candidate.year > 1900) put("year", candidate.year)
                                put("ids", ids)
                                if (candidate.movieRewatchAtMs != null) put("is_rewatch", true)
                                if (watchedAtIso != null) put("watched_at", watchedAtIso)
                            },
                        )
                    },
                )
            }
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    private fun parseFirstSimklIdFromArray(body: String, expectShow: Boolean): Long {
        return try {
            val arr = json.parseToJsonElement(body).jsonArray
            for (el in arr) {
                val obj = el.jsonObject
                val type = obj["type"]?.jsonPrimitive?.contentOrNull?.lowercase()
                if (expectShow && type == "movie") continue
                if (!expectShow && (type == "show" || type == "tv" || type == "anime")) continue
                val inner = obj["show"]?.jsonObject
                    ?: obj["tv"]?.jsonObject
                    ?: obj["anime"]?.jsonObject
                    ?: obj["movie"]?.jsonObject
                    ?: obj
                val idsObj = inner["ids"]?.jsonObject
                val sid = idsObj?.get("simkl")?.jsonPrimitive?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
                    ?: idsObj?.get("simkl_id")?.jsonPrimitive?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
                    ?: 0L
                if (sid > 0L) return sid
            }
            0L
        } catch (_: Throwable) {
            0L
        }
    }

    private fun parseBestTitleMatch(body: String, normQuery: String, year: Int): Long = try {
        val arr = json.parseToJsonElement(body).jsonArray
        var bestId = 0L
        var bestScore = Int.MIN_VALUE
        for (i in 0 until arr.size) {
            val obj = arr[i].jsonObject
            val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: continue
            val sid = obj["ids"]?.jsonObject?.get("simkl_id")?.jsonPrimitive?.longOrNull
                ?: obj["ids"]?.jsonObject?.get("simkl")?.jsonPrimitive?.longOrNull
                ?: 0L
            if (sid <= 0L) continue
            val normHit = normalizeTitle(title)
            var score = 40 - i * 5
            if (normHit == normQuery) score += 50
            else if (normHit.startsWith(normQuery) || normQuery.startsWith(normHit)) score += 25
            val hitYear = obj["year"]?.jsonPrimitive?.intOrNull ?: 0
            if (year > 1900 && hitYear == year) score += 20
            if (score > bestScore) {
                bestScore = score
                bestId = sid
            }
        }
        bestId
    } catch (_: Throwable) {
        0L
    }

    suspend fun fetchUserId(clientId: String, accessToken: String): Long? =
        fetchAccountSettings(clientId, accessToken)?.userId

    suspend fun fetchUserStats(
        clientId: String,
        accessToken: String,
        knownUserId: Long? = null,
    ): SimklUserStats =
        withContext(Dispatchers.Default) {
            val userId = knownUserId ?: fetchUserId(clientId, accessToken) ?: return@withContext SimklUserStats()
            val statsResp = executeHttp("GET", "$API_BASE/users/$userId/stats", null, null, clientId, accessToken)
            if (statsResp.ioError || statsResp.code !in 200..299) return@withContext SimklUserStats()
            parseUserStatsJson(statsResp.body)
        }

    internal fun parseUserStatsJson(body: String): SimklUserStats = try {
        val root = json.parseToJsonElement(body).jsonObject
        val totalMins = root["total_mins"]?.jsonPrimitive?.longOrNull ?: 0L
        val moviesObj = root["movies"]?.jsonObject
        val tvObj = root["tv"]?.jsonObject
        val animeObj = root["anime"]?.jsonObject

        val moviesWatched = moviesObj?.get("completed")?.jsonObject?.get("count")?.jsonPrimitive?.intOrNull
            ?: moviesObj?.get("total_mins")?.jsonPrimitive?.intOrNull?.let { 0 }
            ?: 0
        val tvEps = tvObj?.get("watched_episodes_count")?.jsonPrimitive?.intOrNull
            ?: tvObj?.get("completed")?.jsonObject?.get("watched_episodes_count")?.jsonPrimitive?.intOrNull
            ?: (
                (tvObj?.get("watching")?.jsonObject?.get("watched_episodes_count")?.jsonPrimitive?.intOrNull ?: 0) +
                    (tvObj?.get("completed")?.jsonObject?.get("watched_episodes_count")?.jsonPrimitive?.intOrNull ?: 0) +
                    (tvObj?.get("hold")?.jsonObject?.get("watched_episodes_count")?.jsonPrimitive?.intOrNull ?: 0)
                )
        val animeEps = animeObj?.get("watched_episodes_count")?.jsonPrimitive?.intOrNull
            ?: (
                (animeObj?.get("watching")?.jsonObject?.get("watched_episodes_count")?.jsonPrimitive?.intOrNull ?: 0) +
                    (animeObj?.get("completed")?.jsonObject?.get("watched_episodes_count")?.jsonPrimitive?.intOrNull ?: 0) +
                    (animeObj?.get("hold")?.jsonObject?.get("watched_episodes_count")?.jsonPrimitive?.intOrNull ?: 0)
                )
        val hours = (totalMins / 60L).toInt().coerceAtLeast(0)
        SimklUserStats(
            moviesWatched = moviesWatched.coerceAtLeast(0),
            episodesWatched = (tvEps + animeEps).coerceAtLeast(0),
            totalHoursWatched = hours,
        )
    } catch (_: Throwable) {
        SimklUserStats()
    }

    /**
     * Phase-2 lightweight activity check (`GET /sync/activities`).
     * Always call before `/sync/all-items` so unchanged accounts stop after 1 tiny request.
     */
    suspend fun fetchActivities(
        clientId: String,
        accessToken: String,
    ): SimklActivitiesResult = withContext(Dispatchers.Default) {
        if (clientId.isBlank() || accessToken.isBlank()) {
            return@withContext SimklActivitiesResult(
                success = false,
                authExpired = true,
                errorMessage = "Missing Simkl credentials",
            )
        }
        val url = "$API_BASE/sync/activities?client_id=${urlEncode(clientId)}"
        val resp = executeHttp("GET", url, null, null, clientId, accessToken)
        if (resp.ioError) {
            return@withContext SimklActivitiesResult(
                success = false,
                httpStatus = 0,
                errorMessage = resp.errMsg.ifBlank { "Network error contacting Simkl" },
            )
        }
        if (resp.code == 401) {
            return@withContext SimklActivitiesResult(
                success = false,
                httpStatus = 401,
                authExpired = true,
                errorMessage = "Simkl session expired — Reconnect",
            )
        }
        if (resp.code == 429) {
            val isDaily = isDailyQuotaLimit(resp.code, resp.body)
            return@withContext SimklActivitiesResult(
                success = false,
                httpStatus = 429,
                rateLimited = true,
                isDailyQuotaExceeded = isDaily,
                retryAfterSec = resp.retryAfterSec.coerceAtLeast(if (isDaily) 900L else 60L),
                errorMessage = if (isDaily) "Simkl daily API limit reached" else "Simkl API rate limit reached",
            )
        }
        if (resp.code !in 200..299) {
            return@withContext SimklActivitiesResult(
                success = false,
                httpStatus = resp.code,
                errorMessage = "Simkl returned HTTP ${resp.code}",
            )
        }
        val snap = parseActivitiesJson(resp.body)
        SimklActivitiesResult(success = true, httpStatus = resp.code, snapshot = snap)
    }

    internal fun parseActivitiesJson(body: String): SimklActivitiesSnapshot {
        if (body.isBlank()) return SimklActivitiesSnapshot()
        return runCatching {
            val root = json.parseToJsonElement(body).jsonObject
            fun str(obj: JsonObject?, key: String): String =
                obj?.get(key)?.let { el -> (el as? JsonPrimitive)?.contentOrNull }.orEmpty().trim()
            val settings = root["settings"] as? JsonObject
            val tvShows = root["tv_shows"] as? JsonObject
            val anime = root["anime"] as? JsonObject
            val movies = root["movies"] as? JsonObject
            val customLists = (root["custom_lists"] as? JsonObject)?.get("lists") as? JsonObject
            SimklActivitiesSnapshot(
                all = str(root, "all"),
                settingsAll = str(settings, "all"),
                tvShowsAll = str(tvShows, "all"),
                tvShowsRemoved = str(tvShows, "removed_from_list"),
                animeAll = str(anime, "all"),
                animeRemoved = str(anime, "removed_from_list"),
                moviesAll = str(movies, "all"),
                moviesRemoved = str(movies, "removed_from_list"),
                customListsAll = str(customLists, "all"),
                customListsRegular = str(customLists, "regular"),
                customListsFavorites = str(customLists, "favorites"),
            )
        }.getOrDefault(SimklActivitiesSnapshot())
    }

    /**
     * Lightweight deletion-reconciliation ID list (`GET /sync/all-items/?extended=simkl_ids_only`).
     * Only called when `/sync/activities` reports a `removed_from_list` timestamp change.
     */
    suspend fun fetchAllSimklIds(
        clientId: String,
        accessToken: String,
    ): Set<Long>? = withContext(Dispatchers.Default) {
        if (clientId.isBlank() || accessToken.isBlank()) return@withContext null
        val url = "$API_BASE/sync/all-items/?extended=simkl_ids_only&client_id=${urlEncode(clientId)}"
        val resp = executeHttp("GET", url, null, null, clientId, accessToken)
        if (resp.ioError || resp.code !in 200..299 || resp.body.isBlank()) return@withContext null
        parseSimklIdsOnlyJson(resp.body)
    }

    internal fun parseSimklIdsOnlyJson(body: String): Set<Long> {
        if (body.isBlank()) return emptySet()
        return runCatching {
            val root = json.parseToJsonElement(body).jsonObject
            val out = LinkedHashSet<Long>()
            for (key in listOf("movies", "shows", "anime")) {
                val arr = root[key] as? JsonArray ?: continue
                for (el in arr) {
                    val obj = el as? JsonObject ?: continue
                    val node = (obj["movie"] as? JsonObject) ?: (obj["show"] as? JsonObject) ?: obj
                    val ids = node["ids"] as? JsonObject ?: continue
                    val sid = ids["simkl"]?.jsonPrimitive?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
                        ?: ids["simkl_id"]?.jsonPrimitive?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
                        ?: 0L
                    if (sid > 0L) out.add(sid)
                }
            }
            out
        }.getOrDefault(emptySet())
    }

    internal fun mergeUnifiedDelta(
        prevWatchingShows: List<SimklWatchingShow>,
        prevPlanToWatch: SimklPlanToWatch,
        prevLibrary: SimklLibraryBundle,
        prevShowHistories: List<ShowWatchedHistory>,
        delta: SimklUnifiedSyncResult,
    ): SimklUnifiedSyncResult {
        val touched = delta.touchedCanonicalKeys
        val touchedSimklIds = LinkedHashSet<Long>()
        fun collectItemId(item: MediaItem) {
            item.simklId?.takeIf { it > 0L }?.let { touchedSimklIds.add(it) }
            item.id.removePrefix("simkl_").toLongOrNull()?.takeIf { it > 0L }?.let { touchedSimklIds.add(it) }
        }
        delta.watchingShows.forEach { if (it.simklId > 0L) touchedSimklIds.add(it.simklId) }
        delta.library.watched.forEach(::collectItemId)
        delta.library.watchlist.forEach(::collectItemId)
        delta.library.watching.forEach(::collectItemId)
        delta.library.collection.forEach(::collectItemId)
        delta.library.trackedUpcomingCandidates.forEach { collectItemId(it.item) }
        for (key in touched) {
            val idx = key.indexOf(":simkl_")
            if (idx >= 0) {
                key.substring(idx + 7).toLongOrNull()?.takeIf { it > 0L }?.let { touchedSimklIds.add(it) }
            }
        }

        fun isTouchedItem(item: MediaItem): Boolean =
            "${item.type}:${item.canonicalKey()}" in touched ||
                (item.simklId != null && item.simklId > 0L && item.simklId in touchedSimklIds)

        fun isTouchedWatching(s: SimklWatchingShow): Boolean =
            (s.simklId > 0L && s.simklId in touchedSimklIds) ||
                (s.imdbId != null && "${MediaType.SERIES}:${s.imdbId}" in touched)

        val priorMovies = prevLibrary.watched.filter { it.type == MediaType.MOVIE }
            .associateBy { it.simklId?.let { id -> "simkl:$id" } ?: it.canonicalKey() }
        val deltaWatched = delta.library.watched.map { item ->
            val prior = if (item.type == MediaType.MOVIE) priorMovies[item.simklId?.let { "simkl:$it" } ?: item.canonicalKey()] else null
            if (prior == null) item else item.copy(
                movieRewatchIds = prior.movieRewatchIds + item.movieRewatchIds,
                lastWatchedAt = item.lastWatchedAt ?: prior.lastWatchedAt,
            )
        }
        val mergedWatched = (prevLibrary.watched.filterNot(::isTouchedItem) + deltaWatched)
            .sortedWith(
                compareBy<MediaItem> { if (it.lastWatchedAt.isNullOrBlank()) 1 else 0 }
                    .thenByDescending { it.lastWatchedAt.orEmpty() }
                    .thenBy { it.title.lowercase() },
            )
            .distinctBy { "${it.type}:${it.canonicalKey()}" }

        val mergedWatchlist = (prevLibrary.watchlist.filterNot(::isTouchedItem) + delta.library.watchlist)
            .distinctBy { "${it.type}:${it.canonicalKey()}" }
            .sortedWith(
                compareBy<MediaItem> { if (it.addedToListAt.isNullOrBlank()) 1 else 0 }
                    .thenByDescending { it.addedToListAt.orEmpty() }
                    .thenBy { it.title.lowercase() },
            )

        val mergedWatching = (prevLibrary.watching.filterNot(::isTouchedItem) + delta.library.watching)
            .distinctBy { "${it.type}:${it.canonicalKey()}" }

        val mergedCollection = (prevLibrary.collection.filterNot(::isTouchedItem) + delta.library.collection)
            .distinctBy { "${it.type}:${it.canonicalKey()}" }

        val mergedWatchingShows = (prevWatchingShows.filterNot(::isTouchedWatching) + delta.watchingShows)
            .distinctBy { it.simklId }
            .sortedByDescending { it.lastWatchedAt }

        val mergedPlanToWatch = SimklPlanToWatch(
            movies = (prevPlanToWatch.movies.filterNot(::isTouchedItem) + delta.planToWatch.movies)
                .distinctBy { it.canonicalKey() },
            shows = (prevPlanToWatch.shows.filterNot(::isTouchedItem) + delta.planToWatch.shows)
                .distinctBy { it.canonicalKey() },
        )

        val mergedTrackedCandidates = (prevLibrary.trackedUpcomingCandidates.filterNot { isTouchedItem(it.item) } + delta.library.trackedUpcomingCandidates)
            .distinctBy { "${it.item.type}:${it.item.canonicalKey()}" }

        val untouchedHistories = prevShowHistories.filterNot { history ->
            val key = history.imdbId ?: history.canonicalId ?: history.simklId?.let { "simkl_$it" }
            "SERIES:$key" in touched || history.simklId in touchedSimklIds
        }
        val mergedShowHistories = WatchedIndex.mergeShowHistories(untouchedHistories, delta.showWatchedHistories)
        val mergedLibrary = SimklLibraryBundle(
            seriesRewatches = mergeSeriesRewatches(prevLibrary.seriesRewatches, delta.library.seriesRewatches),
            dropped = (prevLibrary.dropped.filterNot(::isTouchedItem) + delta.library.dropped).distinctBy { it.canonicalKey() },
            watched = mergedWatched,
            watchlist = mergedWatchlist,
            watching = mergedWatching,
            upcoming = prevLibrary.upcoming,
            favoriteMovies = prevLibrary.favoriteMovies,
            favoriteShows = prevLibrary.favoriteShows,
            collection = mergedCollection,
            customLists = prevLibrary.customLists,
            episodesCount = maxOf(prevLibrary.episodesCount, mergedShowHistories.sumOf { it.watchedEpisodes.size }),
            trackedUpcomingCandidates = mergedTrackedCandidates,
        )
        val mergedCompletedIndex = buildDefensiveWatchedIndex(
            base = delta.completedIndex,
            library = mergedLibrary,
            watchingShows = mergedWatchingShows,
            showHistories = mergedShowHistories,
        )
        return SimklUnifiedSyncResult(
            success = true,
            httpStatus = 200,
            watchingShows = mergedWatchingShows,
            planToWatch = mergedPlanToWatch,
            completedIndex = mergedCompletedIndex,
            library = mergedLibrary,
            showWatchedHistories = mergedShowHistories,
            touchedCanonicalKeys = touched,
        )
    }

    internal fun pruneDeletedSimklIds(
        result: SimklUnifiedSyncResult,
        validSimklIds: Set<Long>,
    ): SimklUnifiedSyncResult {
        fun extractSimklId(item: MediaItem): Long? =
            item.simklId?.takeIf { it > 0L }
                ?: item.id.removePrefix("simkl_").toLongOrNull()?.takeIf { it > 0L }

        fun keepItem(item: MediaItem): Boolean =
            extractSimklId(item)?.let { it in validSimklIds } ?: true

        val prunedShows = result.watchingShows.filter { it.simklId <= 0L || it.simklId in validSimklIds }
        val prunedPtw = SimklPlanToWatch(
            movies = result.planToWatch.movies.filter(::keepItem),
            shows = result.planToWatch.shows.filter(::keepItem),
        )
        val prunedLib = result.library.copy(
            watched = result.library.watched.filter(::keepItem),
            watchlist = result.library.watchlist.filter(::keepItem),
            watching = result.library.watching.filter(::keepItem),
            collection = result.library.collection.filter(::keepItem),
            trackedUpcomingCandidates = result.library.trackedUpcomingCandidates.filter { keepItem(it.item) },
        )
        val prunedHistories = result.showWatchedHistories.filter {
            it.simklId == null || it.simklId <= 0L || it.simklId in validSimklIds
        }
        val prunedCompleted = buildDefensiveWatchedIndex(
            base = WatchedIndex.EMPTY,
            library = prunedLib,
            watchingShows = prunedShows,
            showHistories = prunedHistories,
        )
        return result.copy(
            watchingShows = prunedShows,
            planToWatch = prunedPtw,
            library = prunedLib,
            showWatchedHistories = prunedHistories,
            completedIndex = prunedCompleted,
        )
    }

    /**
     * Unified single-request baseline sync (`GET /sync/all-items/?extended=full&episode_watched_at=yes&allow_rewatch=yes`)
     * that fetches movies, shows, and anime across ALL statuses in ONE HTTP call instead of 10 redundant calls,
     * dramatically reducing Simkl API quota usage while explicitly surfacing HTTP 401 (expired token) and
     * HTTP 429 (rate limit / Retry-After). Never sends `date_from` when [dateFromIso] is null/blank.
     */
    suspend fun fetchUnifiedAllItems(
        clientId: String,
        accessToken: String,
        dateFromIso: String? = null,
    ): SimklUnifiedSyncResult = withContext(Dispatchers.Default) {
        if (clientId.isBlank() || accessToken.isBlank()) {
            return@withContext SimklUnifiedSyncResult(
                success = false,
                authExpired = true,
                errorMessage = "Missing Simkl credentials",
            )
        }
        val baseUrl = "$API_BASE/sync/all-items/?extended=full&episode_watched_at=yes&allow_rewatch=yes&client_id=${urlEncode(clientId)}"
        val fullUrl = if (!dateFromIso.isNullOrBlank()) {
            "$baseUrl&date_from=${urlEncode(dateFromIso)}"
        } else {
            baseUrl
        }
        val resp = executeHttp("GET", fullUrl, null, null, clientId, accessToken)
        if (resp.ioError) {
            return@withContext SimklUnifiedSyncResult(
                success = false,
                httpStatus = 0,
                errorMessage = resp.errMsg.ifBlank { "Network error contacting Simkl" },
            )
        }
        if (resp.code == 401) {
            return@withContext SimklUnifiedSyncResult(
                success = false,
                httpStatus = 401,
                authExpired = true,
                errorMessage = "Simkl session expired — Reconnect",
            )
        }
        if (resp.code == 429) {
            val isDaily = isDailyQuotaLimit(resp.code, resp.body)
            return@withContext SimklUnifiedSyncResult(
                success = false,
                httpStatus = 429,
                rateLimited = true,
                isDailyQuotaExceeded = isDaily,
                retryAfterSec = resp.retryAfterSec.coerceAtLeast(if (isDaily) 900L else 60L),
                errorMessage = if (isDaily) "Simkl daily API limit reached" else "Simkl API rate limit reached",
            )
        }
        if (resp.code !in 200..299) {
            return@withContext SimklUnifiedSyncResult(
                success = false,
                httpStatus = resp.code,
                errorMessage = "Simkl returned HTTP ${resp.code}",
            )
        }
        parseUnifiedAllItemsJson(resp.body)
    }

    suspend fun fetchShowsEpisodeHistory(
        clientId: String,
        accessToken: String,
    ): List<ShowWatchedHistory> = withContext(Dispatchers.Default) {
        if (clientId.isBlank() || accessToken.isBlank()) return@withContext emptyList()
        coroutineScope {
            val showsDef = async {
                val url = "$API_BASE/sync/all-items/shows?extended=full&episode_watched_at=yes&allow_rewatch=yes&client_id=${urlEncode(clientId)}"
                val resp = executeHttp("GET", url, null, null, clientId, accessToken)
                if (!resp.ioError && resp.code in 200..299) parseShowWatchedHistoriesJson(resp.body, "shows") else emptyList()
            }
            val animeDef = async {
                val url = "$API_BASE/sync/all-items/anime?extended=full&episode_watched_at=yes&allow_rewatch=yes&client_id=${urlEncode(clientId)}"
                val resp = executeHttp("GET", url, null, null, clientId, accessToken)
                if (!resp.ioError && resp.code in 200..299) parseShowWatchedHistoriesJson(resp.body, "anime") else emptyList()
            }
            WatchedIndex.mergeShowHistories(showsDef.await(), animeDef.await())
        }
    }

    internal fun parseShowWatchedHistoriesJson(
        body: String,
        arrayKey: String = "shows",
    ): List<ShowWatchedHistory> {
        if (body.isBlank()) return emptyList()
        return try {
            val root = json.parseToJsonElement(body).jsonObject
            val arr = root[arrayKey]?.jsonArray ?: return emptyList()
            val out = ArrayList<ShowWatchedHistory>(arr.size)
            for (el in arr) {
                val entry = el as? JsonObject ?: continue
                val status = entry["status"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
                val show = (entry["show"] as? JsonObject) ?: continue
                val idsObj = show["ids"] as? JsonObject
                val sid = idsObj?.get("simkl")?.jsonPrimitive?.longOrNull
                    ?: idsObj?.get("simkl_id")?.jsonPrimitive?.longOrNull
                    ?: 0L
                val imdbId = idsObj?.get("imdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
                val tmdbId = idsObj?.get("tmdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val title = show["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (title.isBlank() && sid <= 0L && imdbId == null && tmdbId == null) continue
                val year = show["year"]?.jsonPrimitive?.intOrNull?.takeIf { it > 1900 }
                val lastWatchedAt = entry["last_watched_at"]?.jsonPrimitive?.contentOrNull.orEmpty()

                val watchedEps = LinkedHashSet<EpisodeKey>()
                // Standard Simkl seasons[].episodes[] structure
                val seasonsArr = entry["seasons"] as? JsonArray
                if (seasonsArr != null) {
                    for (sEl in seasonsArr) {
                        val sObj = sEl as? JsonObject ?: continue
                        val sn = sObj["number"]?.jsonPrimitive?.intOrNull
                            ?: if (arrayKey == "anime") 1 else 0
                        if (sn <= 0) continue
                        val epsArr = sObj["episodes"] as? JsonArray ?: continue
                        for (eEl in epsArr) {
                            val en = when (eEl) {
                                is JsonObject -> eEl["number"]?.jsonPrimitive?.intOrNull ?: 0
                                else -> runCatching { eEl.jsonPrimitive.intOrNull ?: 0 }.getOrDefault(0)
                            }
                            if (en > 0) {
                                watchedEps.add(EpisodeKey(sn, en))
                            }
                        }
                    }
                }
                // Some Simkl anime entries list watched episodes flat under top-level "episodes"
                val flatEpsArr = entry["episodes"] as? JsonArray
                if (flatEpsArr != null) {
                    for (eEl in flatEpsArr) {
                        val en = when (eEl) {
                            is JsonObject -> eEl["number"]?.jsonPrimitive?.intOrNull ?: 0
                            else -> runCatching { eEl.jsonPrimitive.intOrNull ?: 0 }.getOrDefault(0)
                        }
                        if (en > 0) {
                            watchedEps.add(EpisodeKey(1, en))
                        }
                    }
                }

                val (parsedLastS, parsedLastE) = parseSimklSe(entry["last_watched"]?.jsonPrimitive?.contentOrNull)
                val maxEpKey = watchedEps.maxOrNull()
                val lastS = if (parsedLastS > 0) parsedLastS else (maxEpKey?.season ?: 0)
                val lastE = if (parsedLastS > 0) parsedLastE else (maxEpKey?.episode ?: 0)

                val rawNextStr = entry["next_to_watch"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val hasExplicitNullNext = entry.containsKey("next_to_watch") && rawNextStr.isEmpty()
                val (nextS, nextE) = parseSimklSe(rawNextStr)

                val watchedCount = entry["watched_episodes_count"]?.jsonPrimitive?.intOrNull ?: watchedEps.size
                val totalCount = entry["total_episodes_count"]?.jsonPrimitive?.intOrNull ?: 0
                val notAiredCount = entry["not_aired_episodes_count"]?.jsonPrimitive?.intOrNull ?: 0
                val airedCount = (totalCount - notAiredCount).coerceAtLeast(0)

                val allAiredCompleted = status == "completed" ||
                    (status == "watching" && hasExplicitNullNext && watchedCount > 0 && (airedCount == 0 || watchedCount >= airedCount))

                if (watchedEps.isEmpty() && !allAiredCompleted && lastS <= 0 && nextS <= 0) continue

                val canon = imdbId ?: tmdbId?.let { "tmdb:$it" } ?: if (sid > 0L) "simkl_$sid" else null
                out.add(
                    ShowWatchedHistory(
                        simklId = sid.takeIf { it > 0L },
                        imdbId = imdbId,
                        tmdbId = tmdbId,
                        canonicalId = canon,
                        title = title,
                        year = year,
                        watchedEpisodes = watchedEps,
                        allAiredCompleted = allAiredCompleted,
                        lastSeason = lastS,
                        lastEpisode = lastE,
                        nextSeason = nextS,
                        nextEpisode = nextE,
                        lastWatchedAt = lastWatchedAt,
                    ),
                )
            }
            WatchedIndex.mergeShowHistories(emptyList(), out)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    internal fun parseUnifiedAllItemsJson(body: String): SimklUnifiedSyncResult {
        if (body.isBlank()) return SimklUnifiedSyncResult(success = true, httpStatus = 200)
        return try {
            val parsedMovies = parseAllStatusItems(body, "movies", "movie", MediaType.MOVIE, isAnime = false)
            val parsedShows = parseAllStatusItems(body, "shows", "show", MediaType.SERIES, isAnime = false)
            val parsedAnime = parseAllStatusItems(body, "anime", "show", MediaType.SERIES, isAnime = true)

            val seriesSessions = (parsedShows + parsedAnime).mapNotNull { it.seriesRewatch }
            val allEntries = parsedMovies.filterNot { it.isMovieRewatch } +
                (parsedShows + parsedAnime).filter { it.seriesRewatch == null }
            val movieSessions = parsedMovies.filter { it.movieRewatchId != null }
                .groupBy { it.item.simklId?.let { id -> "simkl:$id" } ?: it.item.canonicalKey() }
            val watched = (allEntries.filter { it.status == "completed" }.map { it.item } +
                movieSessions.values.map { it.first().item.copy(lastWatchedAt = null) })
                .map { item ->
                    if (item.type == MediaType.MOVIE) item.copy(movieRewatchIds = movieSessions[
                        item.simklId?.let { "simkl:$it" } ?: item.canonicalKey()
                    ].orEmpty().mapNotNull { it.movieRewatchId }.toSet())
                    else item
                }
                .sortedWith(
                    compareBy<MediaItem> { if (it.lastWatchedAt.isNullOrBlank()) 1 else 0 }
                        .thenByDescending { it.lastWatchedAt.orEmpty() }
                        .thenBy { it.title.lowercase() },
                )
                .distinctBy { "${it.type}:${it.canonicalKey()}" }
            val watchlist = allEntries
                .filter { it.status == "plantowatch" || it.status == "hold" }
                .map { it.item }
                .distinctBy { "${it.type}:${it.canonicalKey()}" }
                .sortedWith(
                    compareBy<MediaItem> { if (it.addedToListAt.isNullOrBlank()) 1 else 0 }
                        .thenByDescending { it.addedToListAt.orEmpty() }
                        .thenBy { it.title.lowercase() },
                )
            val watchingItems = allEntries.filter { it.status == "watching" }.map { it.item }
            val collection = allEntries.filter { it.status in setOf("watching", "completed", "hold") }.map { it.item }
            val epCount = allEntries.sumOf { it.watchedEpisodes }

            // Extract active watching shows (same rich season/episode metadata as /sync/all-items/shows/watching)
            val watchingShows = parseWatchingShowsJson(body)

            // Extract Plan-To-Watch shelves cleanly
            val ptwMovies = parsedMovies.filter { it.status == "plantowatch" }.map { it.item }
            val ptwShows = (parsedShows + parsedAnime)
                .filter { it.status == "plantowatch" }
                .map { it.item }
                .distinctBy { it.canonicalKey() }
            val planToWatch = SimklPlanToWatch(movies = ptwMovies, shows = ptwShows)

            // Extract Completed WatchedIndex + per-episode watched histories across shows & anime
            val showWatchedHistories = WatchedIndex.mergeShowHistories(
                parseShowWatchedHistoriesJson(body, "shows"),
                parseShowWatchedHistoriesJson(body, "anime"),
            )
            val completedRecords = buildList {
                addAll(parseCompletedItemsJson(body, "movies", "movie", MediaType.MOVIE))
                addAll(parseCompletedItemsJson(body, "shows", "show", MediaType.SERIES))
                addAll(parseCompletedItemsJson(body, "anime", "show", MediaType.SERIES))
            }
            val completedIndex = WatchedIndex.fromRecords(
                records = completedRecords,
                showHistories = showWatchedHistories,
            )

            val statusPriority = mapOf("watching" to 0, "plantowatch" to 1, "completed" to 2)
            val trackedCandidates = allEntries
                .filter { entry ->
                    when (entry.item.type) {
                        MediaType.MOVIE -> entry.status == "plantowatch"
                        MediaType.SERIES -> entry.status in UPCOMING_SHOW_LIST_STATUSES &&
                            entry.tracked.mediaStatus !in ENDED_SHOW_STATUSES
                    }
                }
                .sortedBy { statusPriority[it.status] ?: 9 }
                .distinctBy { "${it.item.type}:${it.item.canonicalKey()}" }
                .map { it.tracked }

            val touchedKeys = buildSet {
                allEntries.forEach { add("${it.item.type}:${it.item.canonicalKey()}") }
                watchingShows.forEach {
                    add("${MediaType.SERIES}:${it.imdbId ?: "simkl_${it.simklId}"}")
                    if (it.simklId > 0L) add("${MediaType.SERIES}:simkl_${it.simklId}")
                }
            }

            SimklUnifiedSyncResult(
                success = true,
                httpStatus = 200,
                watchingShows = watchingShows,
                planToWatch = planToWatch,
                completedIndex = completedIndex,
                library = SimklLibraryBundle(
                    watched = watched,
                    seriesRewatches = mergeSeriesRewatches(emptyList(), seriesSessions),
                    watchlist = watchlist,
                    watching = watchingItems,
                    dropped = allEntries.filter { it.status in setOf("dropped", "notinteresting") }.map { it.item },
                    collection = collection,
                    episodesCount = epCount,
                    trackedUpcomingCandidates = trackedCandidates,
                ),
                showWatchedHistories = showWatchedHistories,
                touchedCanonicalKeys = touchedKeys,
            )
        } catch (t: Throwable) {
            SimklUnifiedSyncResult(
                success = false,
                httpStatus = 200,
                errorMessage = "Failed to parse Simkl library response: ${t.message}",
            )
        }
    }

    suspend fun fetchLibraryBundle(clientId: String, accessToken: String): SimklLibraryBundle =
        withContext(Dispatchers.Default) {
            if (clientId.isBlank() || accessToken.isBlank()) return@withContext SimklLibraryBundle()
            coroutineScope {
                val unifiedDef = async { fetchUnifiedAllItems(clientId, accessToken) }
                val favoritesDef = async { fetchRealFavoritesLists(clientId, accessToken) }
                val unified = unifiedDef.await()
                val (favMovies, favShows) = favoritesDef.await()
                unified.library.copy(
                    favoriteMovies = favMovies,
                    favoriteShows = favShows,
                )
            }
        }

    /**
     * Fetches the authenticated user's REAL Simkl Favorites lists ("Favorite Movies" & "Favorite TV Shows")
     * via `GET /lists/user/{userId}` and `GET /lists/{listId}`.
     *
     * Never falls back to `/sync/ratings`, watchlist, history, or trending — only real items
     * from the user's actual Simkl favorite playlists are returned in exact `user_position` order.
     */
    suspend fun fetchRealFavoritesLists(
        clientId: String,
        accessToken: String,
        knownUserId: Long? = null,
    ): Pair<List<MediaItem>, List<MediaItem>> = withContext(Dispatchers.Default) {
        val userId = knownUserId ?: fetchUserId(clientId, accessToken) ?: return@withContext emptyList<MediaItem>() to emptyList()
        val cidParam = urlEncode(sanitizeClientId(clientId))
        val listsResp = executeHttp(
            "GET",
            "$API_BASE/lists/user/$userId?limit=50&client_id=$cidParam&app-name=Andromeda&app-version=1.5",
            null,
            null,
            clientId,
            accessToken,
        )
        if (listsResp.ioError || listsResp.code !in 200..299) {
            return@withContext emptyList<MediaItem>() to emptyList()
        }
        val favDescriptors = parseFavoriteListDescriptors(listsResp.body)
        if (favDescriptors.isEmpty()) {
            return@withContext emptyList<MediaItem>() to emptyList()
        }

        val movieLists = favDescriptors.filter { it.mediaType == MediaType.MOVIE }
        val showLists = favDescriptors.filter { it.mediaType == MediaType.SERIES }

        coroutineScope {
            val movieDeferreds = movieLists.map { desc ->
                async { fetchSingleFavoriteListItems(clientId, accessToken, desc) }
            }
            val showDeferreds = showLists.map { desc ->
                async { fetchSingleFavoriteListItems(clientId, accessToken, desc) }
            }

            val rawMovies = movieDeferreds.map { it.await() }.flatten()
                .distinctBy { it.canonicalKey() }
                .mapIndexed { idx, item -> item.copy(playlistRank = idx + 1, badgeLabel = "#${idx + 1}") }

            val rawShows = showDeferreds.map { it.await() }.flatten()
                .distinctBy { it.canonicalKey() }
                .mapIndexed { idx, item -> item.copy(playlistRank = idx + 1, badgeLabel = "#${idx + 1}") }

            rawMovies to rawShows
        }
    }

    internal data class SimklFavoriteListDescriptor(
        val id: Long,
        val name: String,
        val mediaType: MediaType,
        val isAnime: Boolean,
    )

    internal fun parseFavoriteListDescriptors(body: String): List<SimklFavoriteListDescriptor> {
        if (body.isBlank()) return emptyList()
        return try {
            val root = json.parseToJsonElement(body).jsonObject
            if (root["error"] != null) return emptyList()
            val arr = root["lists"]?.jsonArray ?: return emptyList()
            arr.mapNotNull { el ->
                val obj = el.jsonObject
                val listType = obj["type"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
                if (listType != "favorite" && listType != "favorites") return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val rawMediaType = obj["media_type"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
                val (mediaType, isAnime) = when {
                    rawMediaType.startsWith("movie") -> MediaType.MOVIE to false
                    rawMediaType == "anime" -> MediaType.SERIES to true
                    rawMediaType == "tv" || rawMediaType.startsWith("show") -> MediaType.SERIES to false
                    name.lowercase().contains("movie") -> MediaType.MOVIE to false
                    else -> MediaType.SERIES to name.lowercase().contains("anime")
                }
                SimklFavoriteListDescriptor(id = id, name = name, mediaType = mediaType, isAnime = isAnime)
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private suspend fun fetchSingleFavoriteListItems(
        clientId: String,
        accessToken: String,
        desc: SimklFavoriteListDescriptor,
    ): List<MediaItem> {
        val all = ArrayList<Pair<Int, MediaItem>>()
        var page = 1
        var totalPages = 1
        while (page <= totalPages && page <= 5) {
            val resp = executeHttp(
                "GET",
                "$API_BASE/lists/${desc.id}?page=$page&limit=50",
                null,
                null,
                clientId,
                accessToken,
            )
            if (resp.ioError || resp.code !in 200..299) break
            val parsed = parseFavoriteListPageJson(resp.body, desc.mediaType, desc.isAnime, startOffset = all.size)
            if (parsed.isPremiumBlocked) break
            all.addAll(parsed.items)
            totalPages = parsed.totalPages.coerceAtLeast(1)
            page++
        }
        return all
            .sortedBy { it.first }
            .map { it.second }
            .distinctBy { it.canonicalKey() }
            .mapIndexed { idx, item -> item.copy(playlistRank = idx + 1, badgeLabel = "#${idx + 1}") }
    }

    internal data class ParsedFavoriteListPage(
        val items: List<Pair<Int, MediaItem>>,
        val totalPages: Int = 1,
        val isPremiumBlocked: Boolean = false,
    )

    internal fun parseFavoriteListPageJson(
        body: String,
        defaultMediaType: MediaType,
        defaultIsAnime: Boolean = false,
        startOffset: Int = 0,
    ): ParsedFavoriteListPage {
        if (body.isBlank()) return ParsedFavoriteListPage(emptyList())
        return try {
            val root = json.parseToJsonElement(body).jsonObject
            if (root["error"] != null) {
                return ParsedFavoriteListPage(emptyList(), isPremiumBlocked = true)
            }
            val pagination = root["pagination"]?.jsonObject
            val totalPages = pagination?.get("total_pages")?.jsonPrimitive?.intOrNull
                ?: pagination?.get("pages_count")?.jsonPrimitive?.intOrNull
                ?: 1
            val arr = root["items"]?.jsonArray ?: return ParsedFavoriteListPage(emptyList(), totalPages)
            val out = ArrayList<Pair<Int, MediaItem>>(arr.size)
            arr.forEachIndexed { idx, el ->
                val obj = el.jsonObject
                // Simkl /lists/{id} returns media fields at the top level of each item;
                // also support nested movie/show/anime wrappers for forward compatibility.
                val nestedMovie = obj["movie"] as? JsonObject
                val nestedShow = obj["show"] as? JsonObject
                val nestedAnime = obj["anime"] as? JsonObject
                val mediaObj = nestedMovie ?: nestedShow ?: nestedAnime ?: obj

                val rawType = (obj["type"] ?: mediaObj["type"])?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
                val itemMediaType = when {
                    nestedMovie != null || rawType == "movie" || rawType == "movies" -> MediaType.MOVIE
                    nestedShow != null || nestedAnime != null || rawType == "tv" || rawType == "show" || rawType == "shows" || rawType == "anime" -> MediaType.SERIES
                    else -> defaultMediaType
                }
                val itemIsAnime = defaultIsAnime || nestedAnime != null || rawType == "anime"
                val position = obj["user_position"]?.jsonPrimitive?.intOrNull
                    ?: obj["position"]?.jsonPrimitive?.intOrNull
                    ?: (startOffset + idx + 1)

                val item = parseSimklMediaObj(mediaObj, itemMediaType, itemIsAnime) ?: return@forEachIndexed
                out.add(position to item.copy(playlistRank = position, badgeLabel = "#$position"))
            }
            ParsedFavoriteListPage(items = out, totalPages = totalPages)
        } catch (_: Throwable) {
            ParsedFavoriteListPage(emptyList())
        }
    }

    internal data class ParsedCustomListPage(
        val items: List<Pair<Int, MediaItem>>,
        val name: String = "",
        val description: String = "",
        val coverUrl: String? = null,
        val itemsCount: Int = 0,
        val mediaTypeHint: String = "",
        val authorName: String = "",
        val updatedAt: String = "",
        val totalPages: Int = 1,
        val isPremiumBlocked: Boolean = false,
    )

    private fun resolveSimklImageUrl(raw: String?): String? {
        val clean = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return if (clean.startsWith("http://") || clean.startsWith("https://")) {
            clean
        } else {
            "https://simkl.in/posters/${clean.removePrefix("/")}_m.jpg"
        }
    }

    private fun JsonElement?.asSafeStringOrNull(): String? =
        (this as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

    private fun JsonElement?.asSafeLongOrNull(): Long? =
        (this as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.trim()?.toLongOrNull() }

    private fun JsonElement?.asSafeIntOrNull(): Int? =
        (this as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.trim()?.toIntOrNull() }

    /**
     * Simkl's official `/lists/user/{userId}` and `/lists/{id}` return `description` as
     * `{ "short": string|null, "full": string|null }`, while older/custom payloads may use a plain string.
     */
    private fun extractListDescription(el: JsonElement?): String = when (el) {
        is JsonPrimitive -> el.asSafeStringOrNull().orEmpty()
        is JsonObject -> el["short"].asSafeStringOrNull()
            ?: el["full"].asSafeStringOrNull()
            ?: ""
        else -> ""
    }

    internal fun parseUserCustomListDescriptors(body: String): List<SimklCustomList> {
        if (body.isBlank()) return emptyList()
        return try {
            val parsedEl = json.parseToJsonElement(body)
            val arr = when (parsedEl) {
                is JsonArray -> parsedEl
                is JsonObject -> {
                    if (parsedEl["error"] != null) return emptyList()
                    (parsedEl["lists"] as? JsonArray) ?: (parsedEl["data"] as? JsonArray) ?: return emptyList()
                }
                else -> return emptyList()
            }
            arr.mapNotNull { el ->
                runCatching {
                    val obj = el as? JsonObject ?: return@runCatching null
                    val listType = obj["type"].asSafeStringOrNull()?.lowercase().orEmpty()
                    if (listType == "favorite" || listType == "favorites") return@runCatching null
                    val id = obj["id"].asSafeLongOrNull()
                        ?: (obj["ids"] as? JsonObject)?.get("simkl").asSafeLongOrNull()
                        ?: return@runCatching null
                    val role = obj["role"].asSafeStringOrNull()?.lowercase().orEmpty()
                    val name = obj["name"].asSafeStringOrNull()
                        ?: obj["title"].asSafeStringOrNull()
                        ?: "Simkl List #$id"
                    val description = extractListDescription(obj["description"])
                    val countsObj = obj["counts"] as? JsonObject
                    val itemsCount = countsObj?.get("items").asSafeIntOrNull()
                        ?: obj["items_count"].asSafeIntOrNull()
                        ?: obj["count"].asSafeIntOrNull()
                        ?: 0
                    val mediaTypeHint = obj["media_type"].asSafeStringOrNull().orEmpty()
                    val datesObj = obj["dates"] as? JsonObject
                    val updatedAt = obj["updated_at"].asSafeStringOrNull()
                        ?: datesObj?.get("updated").asSafeStringOrNull()
                        ?: ""
                    val authorName = (obj["user"] as? JsonObject)?.get("name").asSafeStringOrNull()
                        ?: obj["author"].asSafeStringOrNull()
                        ?: ""
                    val slug = obj["slug"].asSafeStringOrNull().orEmpty()
                    val rawUrl = obj["url"].asSafeStringOrNull().orEmpty()
                    val sourceUrl = when {
                        rawUrl.startsWith("http") -> rawUrl
                        slug.isNotBlank() -> "https://simkl.com/list/$id/$slug"
                        else -> "https://simkl.com/list/$id"
                    }
                    val coverUrl = resolveSimklImageUrl(
                        obj["poster"].asSafeStringOrNull()
                            ?: obj["cover"].asSafeStringOrNull()
                            ?: obj["image"].asSafeStringOrNull(),
                    )
                    val previewPosters = (obj["top_items"] as? JsonArray)
                        ?.mapNotNull { topEl ->
                            runCatching {
                                val topObj = topEl as? JsonObject ?: return@runCatching null
                                val inner = (topObj["movie"] as? JsonObject)
                                    ?: (topObj["show"] as? JsonObject)
                                    ?: (topObj["anime"] as? JsonObject)
                                    ?: topObj
                                resolveSimklImageUrl(inner["poster"].asSafeStringOrNull())
                                    ?: (inner["ids"] as? JsonObject)
                                        ?.get("imdb").asSafeStringOrNull()
                                        ?.takeIf { it.startsWith("tt") }
                                        ?.let { "https://images.metahub.space/poster/medium/$it/img" }
                            }.getOrNull()
                        }
                        ?.distinct()
                        ?.take(4)
                        .orEmpty()
                    SimklCustomList(
                        id = id,
                        name = name,
                        description = description,
                        sourceUrl = sourceUrl,
                        coverUrl = coverUrl,
                        previewPosters = previewPosters,
                        itemsCount = itemsCount,
                        isOwnedByUser = role.isBlank() || role == "owner",
                        mediaTypeHint = mediaTypeHint,
                        authorName = authorName,
                        updatedAt = updatedAt,
                    )
                }.getOrNull()
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    internal fun parseCustomListPageJson(
        body: String,
        listId: Long,
        fallbackName: String = "",
        sourceUrl: String = "",
        startOffset: Int = 0,
    ): ParsedCustomListPage {
        if (body.isBlank()) return ParsedCustomListPage(emptyList(), name = fallbackName)
        return try {
            val root = json.parseToJsonElement(body).jsonObject
            val errStr = root["error"].asSafeStringOrNull()?.lowercase().orEmpty()
            if (root["error"] != null || errStr.contains("premium_only")) {
                return ParsedCustomListPage(
                    items = emptyList(),
                    name = fallbackName,
                    isPremiumBlocked = true,
                )
            }
            val meta = (root["list"] as? JsonObject) ?: root
            val name = meta["name"].asSafeStringOrNull()
                ?: meta["title"].asSafeStringOrNull()
                ?: fallbackName.ifBlank { "Simkl List #$listId" }
            val description = extractListDescription(meta["description"])
            val coverUrl = resolveSimklImageUrl(
                meta["poster"].asSafeStringOrNull()
                    ?: meta["cover"].asSafeStringOrNull()
                    ?: meta["image"].asSafeStringOrNull(),
            )
            val mediaTypeHint = meta["media_type"].asSafeStringOrNull().orEmpty()
            val authorName = (meta["user"] as? JsonObject)?.get("name").asSafeStringOrNull()
                ?: (root["user"] as? JsonObject)?.get("name").asSafeStringOrNull()
                ?: meta["author"].asSafeStringOrNull()
                ?: ""
            val metaDates = meta["dates"] as? JsonObject
            val updatedAt = meta["updated_at"].asSafeStringOrNull()
                ?: metaDates?.get("updated").asSafeStringOrNull()
                ?: ""
            val defaultType = when {
                mediaTypeHint.startsWith("movie", ignoreCase = true) -> MediaType.MOVIE
                else -> MediaType.SERIES
            }
            val defaultIsAnime = mediaTypeHint.equals("anime", ignoreCase = true)
            val pagination = root["pagination"] as? JsonObject
            val totalPages = pagination?.get("total_pages").asSafeIntOrNull()
                ?: pagination?.get("pages_count").asSafeIntOrNull()
                ?: 1
            val arr = (root["items"] as? JsonArray) ?: (meta["items"] as? JsonArray)
            val parsedItems = ArrayList<Pair<Int, MediaItem>>(arr?.size ?: 0)
            arr?.forEachIndexed { idx, el ->
                runCatching {
                    val obj = el as? JsonObject ?: return@runCatching
                    val nestedMovie = obj["movie"] as? JsonObject
                    val nestedShow = obj["show"] as? JsonObject
                    val nestedAnime = obj["anime"] as? JsonObject
                    val mediaObj = nestedMovie ?: nestedShow ?: nestedAnime ?: obj
                    val rawType = (obj["type"] ?: mediaObj["type"]).asSafeStringOrNull()?.lowercase().orEmpty()
                    val itemMediaType = when {
                        nestedMovie != null || rawType == "movie" || rawType == "movies" -> MediaType.MOVIE
                        nestedShow != null || nestedAnime != null || rawType == "tv" || rawType == "show" || rawType == "shows" || rawType == "anime" -> MediaType.SERIES
                        else -> defaultType
                    }
                    val itemIsAnime = defaultIsAnime || nestedAnime != null || rawType == "anime"
                    val position = obj["user_position"].asSafeIntOrNull()
                        ?: obj["position"].asSafeIntOrNull()
                        ?: (startOffset + idx + 1)
                    val item = parseSimklMediaObj(mediaObj, itemMediaType, itemIsAnime) ?: return@runCatching
                    parsedItems.add(position to item.copy(playlistRank = position))
                }
            }
            val countsObj = meta["counts"] as? JsonObject
            val itemsCount = countsObj?.get("items").asSafeIntOrNull()
                ?: meta["items_count"].asSafeIntOrNull()
                ?: pagination?.get("total_items").asSafeIntOrNull()
                ?: pagination?.get("total").asSafeIntOrNull()
                ?: parsedItems.size
            ParsedCustomListPage(
                items = parsedItems,
                name = name,
                description = description,
                coverUrl = coverUrl,
                itemsCount = itemsCount,
                mediaTypeHint = mediaTypeHint,
                authorName = authorName,
                updatedAt = updatedAt,
                totalPages = totalPages,
                isPremiumBlocked = false,
            )
        } catch (_: Throwable) {
            ParsedCustomListPage(emptyList(), name = fallbackName)
        }
    }

    suspend fun fetchUserCustomLists(
        clientId: String,
        accessToken: String,
        knownUserId: Long? = null,
        existingLists: List<SimklCustomList> = emptyList(),
    ): List<SimklCustomList> = withContext(Dispatchers.Default) {
        if (clientId.isBlank() || accessToken.isBlank()) return@withContext emptyList()
        val userId = knownUserId ?: fetchUserId(clientId, accessToken) ?: return@withContext emptyList()
        val cidParam = urlEncode(sanitizeClientId(clientId))
        val appParams = "client_id=$cidParam&app-name=Andromeda&app-version=1.5"
        val descriptorMap = LinkedHashMap<Long, SimklCustomList>()
        var page = 1
        var totalPages = 1
        while (page <= totalPages && page <= 3) {
            // Pull owned, followed/saved, and collaborative lists on the user's Simkl account
            var listsResp = executeHttp(
                "GET",
                "$API_BASE/lists/user/$userId?limit=50&page=$page&followed=true&collaborants=true&$appParams",
                null,
                null,
                clientId,
                accessToken,
            )
            if (listsResp.ioError || listsResp.code !in 200..299) {
                listsResp = executeHttp(
                    "GET",
                    "$API_BASE/lists/user/$userId?limit=50&page=$page&$appParams",
                    null,
                    null,
                    clientId,
                    accessToken,
                )
            }
            if (listsResp.ioError || listsResp.code !in 200..299) break
            var pageDescs = parseUserCustomListDescriptors(listsResp.body)
            if (pageDescs.isEmpty() && page == 1) {
                val fallbackResp = executeHttp(
                    "GET",
                    "$API_BASE/lists/user/$userId?limit=50&$appParams",
                    null,
                    null,
                    clientId,
                    accessToken,
                )
                if (!fallbackResp.ioError && fallbackResp.code in 200..299) {
                    pageDescs = parseUserCustomListDescriptors(fallbackResp.body)
                }
            }
            pageDescs.forEach { d -> descriptorMap.putIfAbsent(d.id, d) }
            val nextTotal = runCatching {
                val root = json.parseToJsonElement(listsResp.body) as? JsonObject
                val pag = root?.get("pagination") as? JsonObject
                pag?.get("total_pages").asSafeIntOrNull()
                    ?: pag?.get("pages_count").asSafeIntOrNull()
                    ?: 1
            }.getOrDefault(1)
            totalPages = nextTotal.coerceAtLeast(1)
            if (pageDescs.isEmpty()) break
            page++
        }
        val descriptors = descriptorMap.values.toList()
        if (descriptors.isEmpty()) return@withContext emptyList()
        val existingById = existingLists.associateBy { it.id }
        descriptors.map { desc ->
            val existing = existingById[desc.id]
            if (existing != null &&
                desc.updatedAt.isNotBlank() &&
                existing.updatedAt == desc.updatedAt &&
                existing.items.isNotEmpty()
            ) {
                existing.copy(
                    name = desc.name.ifBlank { existing.name },
                    description = desc.description.ifBlank { existing.description },
                    coverUrl = desc.coverUrl ?: existing.coverUrl,
                    isOwnedByUser = desc.isOwnedByUser,
                )
            } else {
                val res = fetchCustomListById(
                    listId = desc.id,
                    sourceUrl = desc.sourceUrl,
                    clientId = clientId,
                    accessToken = accessToken,
                    fallbackName = desc.name,
                    isOwnedByUser = desc.isOwnedByUser,
                    isManuallyAdded = false,
                )
                val loaded = res.list
                if (loaded != null && loaded.items.isNotEmpty()) {
                    loaded.copy(
                        description = loaded.description.ifBlank { desc.description },
                        coverUrl = loaded.coverUrl ?: desc.coverUrl,
                        previewPosters = loaded.previewPosters.ifEmpty { desc.previewPosters },
                        itemsCount = maxOf(loaded.itemsCount, desc.itemsCount, loaded.items.size),
                        mediaTypeHint = loaded.mediaTypeHint.ifBlank { desc.mediaTypeHint },
                        authorName = loaded.authorName.ifBlank { desc.authorName },
                        updatedAt = loaded.updatedAt.ifBlank { desc.updatedAt },
                        isOwnedByUser = desc.isOwnedByUser,
                    )
                } else {
                    // Keep full descriptor metadata even when /lists/{id} requires PRO/VIP
                    desc
                }
            }
        }
    }

    suspend fun fetchCustomListById(
        listId: Long,
        sourceUrl: String = "",
        clientId: String,
        accessToken: String,
        fallbackName: String = "",
        isOwnedByUser: Boolean = false,
        isManuallyAdded: Boolean = false,
    ): SimklListFetchResult = withContext(Dispatchers.Default) {
        val normalizedUrl = sourceUrl.trim().ifBlank { "https://simkl.com/list/$listId" }
        var premiumBlocked = false
        var authIssue = false
        var lastError = ""
        val all = ArrayList<Pair<Int, MediaItem>>()
        var metaName = fallbackName
        var metaDesc = ""
        var metaCover: String? = null
        var metaCount = 0
        var metaMediaHint = ""
        var metaAuthor = ""
        var metaUpdated = ""

        if (clientId.isNotBlank() && accessToken.isNotBlank()) {
            val cidParam = urlEncode(sanitizeClientId(clientId))
            var page = 1
            var totalPages = 1
            while (page <= totalPages && page <= 5) {
                val resp = executeHttp(
                    "GET",
                    "$API_BASE/lists/$listId?page=$page&limit=50&client_id=$cidParam&app-name=Andromeda&app-version=1.5",
                    null,
                    null,
                    clientId,
                    accessToken,
                )
                if (resp.ioError) {
                    lastError = resp.errMsg.ifBlank { "Network error contacting Simkl" }
                    break
                }
                if (resp.code == 401 || resp.code == 403) {
                    authIssue = true
                    lastError = "Simkl requires an Auth V2 / Pro account to read this list API (HTTP ${resp.code})."
                    break
                }
                if (resp.code !in 200..299) {
                    lastError = "Simkl returned HTTP ${resp.code} for list #$listId."
                    break
                }
                val parsed = parseCustomListPageJson(
                    body = resp.body,
                    listId = listId,
                    fallbackName = metaName,
                    sourceUrl = normalizedUrl,
                    startOffset = all.size,
                )
                if (parsed.isPremiumBlocked) {
                    premiumBlocked = true
                    lastError = "Simkl requires a Pro/VIP token to read custom list items via the API."
                    break
                }
                if (page == 1) {
                    metaName = parsed.name.ifBlank { metaName }
                    metaDesc = parsed.description
                    metaCover = parsed.coverUrl
                    metaCount = parsed.itemsCount
                    metaMediaHint = parsed.mediaTypeHint
                    metaAuthor = parsed.authorName
                    metaUpdated = parsed.updatedAt
                }
                all.addAll(parsed.items)
                totalPages = parsed.totalPages.coerceAtLeast(1)
                page++
            }
        } else {
            authIssue = true
            lastError = "Connect Simkl in Settings → Library to fetch Simkl list items."
        }

        val items = all
            .sortedBy { it.first }
            .map { it.second }
            .distinctBy { "${it.type}:${it.canonicalKey()}" }
            .mapIndexed { idx, item -> item.copy(playlistRank = idx + 1) }

        if (items.isNotEmpty() || (!premiumBlocked && !authIssue && lastError.isBlank())) {
            val previews = items.mapNotNull { it.posterUrl?.takeIf { u -> u.isNotBlank() } }.distinct().take(4)
            return@withContext SimklListFetchResult(
                list = SimklCustomList(
                    id = listId,
                    name = metaName.ifBlank { "Simkl List #$listId" },
                    description = metaDesc,
                    sourceUrl = normalizedUrl,
                    coverUrl = metaCover,
                    previewPosters = previews,
                    itemsCount = maxOf(metaCount, items.size),
                    items = items,
                    isOwnedByUser = isOwnedByUser,
                    isManuallyAdded = isManuallyAdded,
                    mediaTypeHint = metaMediaHint,
                    authorName = metaAuthor,
                    updatedAt = metaUpdated,
                ),
            )
        }

        // Lightweight public HTML fallback when API requires Auth V2 / Pro or user isn't connected.
        val htmlFallback = if (normalizedUrl.startsWith("https://simkl.com/") || normalizedUrl.startsWith("http://simkl.com/")) {
            runCatching { fetchPublicSimklListHtmlMetadata(listId, normalizedUrl, fallbackName, isManuallyAdded) }.getOrNull()
        } else {
            null
        }
        if (htmlFallback != null) {
            return@withContext SimklListFetchResult(list = htmlFallback)
        }

        SimklListFetchResult(
            list = null,
            errorMessage = lastError.ifBlank { "Could not load Simkl list #$listId." },
            requiresAuthOrPro = premiumBlocked || authIssue,
        )
    }

    private suspend fun fetchPublicSimklListHtmlMetadata(
        listId: Long,
        url: String,
        fallbackName: String,
        isManuallyAdded: Boolean,
    ): SimklCustomList? {
        val resp = http.get(url) {
            header("User-Agent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
            header("Accept", "text/html,application/xhtml+xml")
        }
        if (resp.status.value !in 200..299) return null
        val html = resp.bodyAsText()
        if (html.isBlank()) return null
        val ogTitle = Regex("""<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)
            ?.replace("&amp;", "&")?.replace("&#039;", "'")?.replace("&quot;", "\"")
            ?.trim()
        val tagTitle = Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)
            ?.substringBefore(" - Simkl")
            ?.substringBefore(" | Simkl")
            ?.replace("&amp;", "&")?.replace("&#039;", "'")?.replace("&quot;", "\"")
            ?.trim()
        val ogImage = Regex("""<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.startsWith("http") }
        val posterMatches = Regex("""https://simkl\.in/posters/[A-Za-z0-9/_-]+_m\.jpg""", RegexOption.IGNORE_CASE)
            .findAll(html)
            .map { it.value }
            .distinct()
            .take(4)
            .toList()
        val resolvedName = ogTitle?.takeIf { it.isNotBlank() && !it.equals("SIMKL", ignoreCase = true) }
            ?: tagTitle?.takeIf { it.isNotBlank() && !it.equals("SIMKL", ignoreCase = true) }
            ?: fallbackName.ifBlank { return null }
        if (ogImage == null && posterMatches.isEmpty()) return null
        return SimklCustomList(
            id = listId,
            name = resolvedName,
            sourceUrl = url,
            coverUrl = ogImage,
            previewPosters = posterMatches,
            itemsCount = 0,
            items = emptyList(),
            isOwnedByUser = false,
            isManuallyAdded = isManuallyAdded,
        )
    }

    private data class SimklStatusEntry(
        val status: String,
        val userRating: Int,
        val watchedEpisodes: Int,
        val item: MediaItem,
        val tracked: SimklTrackedItem,
        val movieRewatchId: Long? = null,
        val isMovieRewatch: Boolean = false,
        val seriesRewatch: SimklSeriesRewatch? = null,
    )

    private fun parseAllStatusItems(
        body: String,
        arrayKey: String,
        entryKey: String,
        mediaType: MediaType,
        isAnime: Boolean,
    ): List<SimklStatusEntry> {
        if (body.isBlank()) return emptyList()
        return try {
            val root = json.parseToJsonElement(body).jsonObject
            val arr = root[arrayKey]?.jsonArray ?: return emptyList()
            val todayIso = localDateIsoToday()
            val todayYear = todayIso.take(4).toIntOrNull() ?: 2026
            arr.mapNotNull { el ->
                val entry = el as? JsonObject ?: return@mapNotNull null
                val status = entry["status"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
                val userRating = entry["user_rating"]?.jsonPrimitive?.intOrNull ?: 0
                val watchedEps = entry["watched_episodes_count"]?.jsonPrimitive?.intOrNull ?: 0
                val totalEps = entry["total_episodes_count"]?.jsonPrimitive?.intOrNull ?: 0
                val notAiredEps = entry["not_aired_episodes_count"]?.jsonPrimitive?.intOrNull ?: 0
                val nextToWatchCode = entry["next_to_watch"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                val ntwInfo = entry["next_to_watch_info"] as? JsonObject
                val nextToWatchDate = (ntwInfo?.get("date")?.jsonPrimitive?.contentOrNull
                    ?: ntwInfo?.get("aired")?.jsonPrimitive?.contentOrNull
                    ?: ntwInfo?.get("air_date")?.jsonPrimitive?.contentOrNull
                    ?: "").take(10).takeIf { isValidIsoDate(it) }
                val media = (entry[entryKey] as? JsonObject)
                    ?: (entry["movie"] as? JsonObject)
                    ?: (entry["show"] as? JsonObject)
                    ?: return@mapNotNull null
                val rawLastWatchedAt = entry["last_watched_at"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    ?: if (mediaType == MediaType.SERIES) findMaxEpisodeWatchedAt(entry["seasons"] as? JsonArray) else null
                val rawAddedToListAt = entry["added_to_watchlist_at"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    ?: entry["added_at"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    ?: rawLastWatchedAt
                val baseItem = parseSimklMediaObj(media, mediaType, isAnime) ?: return@mapNotNull null
                val releasedIso = (media["released"]?.jsonPrimitive?.contentOrNull
                    ?: media["release_date"]?.jsonPrimitive?.contentOrNull
                    ?: media["first_aired"]?.jsonPrimitive?.contentOrNull
                    ?: "").take(10).takeIf { isValidIsoDate(it) }
                val mediaStatus = (media["status"]?.jsonPrimitive?.contentOrNull
                    ?: entry["show_status"]?.jsonPrimitive?.contentOrNull
                    ?: "").lowercase().trim()
                val allUnairedSeries = mediaType == MediaType.SERIES && totalEps > 0 && notAiredEps >= totalEps && watchedEps == 0
                val isUnreleased = when {
                    releasedIso != null -> releasedIso > todayIso
                    mediaStatus in UNRELEASED_SIMKL_STATUSES -> true
                    allUnairedSeries -> true
                    baseItem.year != null && baseItem.year > todayYear -> true
                    else -> false
                }
                val item = baseItem.copy(
                    releaseDate = releasedIso ?: baseItem.releaseDate,
                    isUnreleased = isUnreleased,
                    isNewSeason = false,
                    rating = if (isUnreleased) null else baseItem.rating,
                    lastWatchedAt = rawLastWatchedAt,
                    addedToListAt = rawAddedToListAt,
                )
                val tracked = SimklTrackedItem(
                    listStatus = status,
                    mediaStatus = mediaStatus,
                    nextToWatchCode = nextToWatchCode,
                    nextToWatchDate = nextToWatchDate,
                    totalEpisodes = totalEps,
                    notAiredEpisodes = notAiredEps,
                    watchedEpisodes = watchedEps,
                    item = item,
                )
                val isMovieRewatch = mediaType == MediaType.MOVIE &&
                    entry["is_rewatch"]?.jsonPrimitive?.contentOrNull == "true"
                val movieRewatchId = if (isMovieRewatch &&
                    entry["rewatch_status"]?.jsonPrimitive?.contentOrNull == "completed") {
                    entry["rewatch_id"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0 }
                } else null
                val sessionId = entry["rewatch_id"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0 }
                val seriesRewatch = if (mediaType == MediaType.SERIES && sessionId != null &&
                    entry["is_rewatch"]?.jsonPrimitive?.contentOrNull == "true") {
                    val keys = (entry["seasons"] as? JsonArray).orEmpty().flatMap { rawSeason ->
                        val season = rawSeason.jsonObject["number"]?.jsonPrimitive?.intOrNull ?: 0
                        (rawSeason.jsonObject["episodes"] as? JsonArray).orEmpty().mapNotNull { rawEpisode ->
                            rawEpisode.jsonObject["number"]?.jsonPrimitive?.intOrNull
                                ?.takeIf { season > 0 && it > 0 }?.let { EpisodeKey(season, it) }
                        }
                    }.toSet()
                    SimklSeriesRewatch(item, sessionId, keys, entry["rewatch_status"]?.jsonPrimitive?.contentOrNull == "completed")
                } else null
                SimklStatusEntry(status, userRating, watchedEps, item, tracked, movieRewatchId, isMovieRewatch, seriesRewatch)
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    internal data class SimklEpisodeAir(
        val airDateIso: String,
        val season: Int,
        val episode: Int,
        val hasAnyAiredRegularEpisode: Boolean = false,
    )

    internal data class SimklDetailUpcoming(
        val airDateIso: String? = null,
        val season: Int = 0,
        val episode: Int = 0,
        val isEnded: Boolean = false,
        val imdbId: String? = null,
        val tmdbId: String? = null,
        val genres: List<String> = emptyList(),
    )

    /**
     * Immediately applies any fresh cached upcoming resolutions so Library > Upcoming renders
     * instantaneously on app launch while background resolution refreshes any stale or newly added titles.
     */
    fun applyCachedUpcomingResolutions(
        candidates: List<SimklTrackedItem>,
        cache: Map<String, SimklUpcomingCacheEntry>,
        todayIso: String = localDateIsoToday(),
        nowMs: Long = currentTimeMillis(),
    ): List<MediaItem> {
        if (candidates.isEmpty() || cache.isEmpty()) return emptyList()
        val resolved = candidates.mapNotNull { cand ->
            val key = upcomingCacheKey(cand.item)
            val entry = cache[key] ?: return@mapNotNull null
            if ((nowMs - entry.checkedAtMs) >= UPCOMING_CACHE_TTL_MS) return@mapNotNull null
            if (entry.releaseDate != null && entry.releaseDate <= todayIso) return@mapNotNull null
            buildUpcomingItemFromCacheEntry(cand, entry, todayIso)
        }
        return sortUpcomingChronologically(resolved, excludeMissingDates = false)
            .distinctBy { "${it.type}:${it.canonicalKey()}" }
    }

    /**
     * Dynamically resolves upcoming movies and returning/unreleased TV shows & anime across the user's
     * Simkl `plantowatch`, `watching`, and `completed` lists with zero hardcoded IDs and no lookahead cutoff.
     *
     * TV/Anime fallback chain:
     * 1. Simkl `GET /tv/episodes/{simkl_id}` (or `/anime/episodes/{simkl_id}`) — earliest regular ep (`season >= 1`) with `date > today`
     * 2. Simkl `next_to_watch_info.date` or `GET /tv/{simkl_id}?extended=full` (or `/anime/{simkl_id}?extended=full`)
     * 3. TMDB fallback (`next_episode_to_air.air_date`, future `first_air_date`, or earliest future `seasons[].air_date`)
     *
     * Movies (`plantowatch`): Simkl release date (`all-items` / calendar / `GET /movies/{simkl_id}?extended=full`) + TMDB `release_date > today`.
     */
    suspend fun resolveUpcomingLibraryItems(
        candidates: List<SimklTrackedItem>,
        clientId: String,
        cloudBaseUrl: String = "",
        existingCache: Map<String, SimklUpcomingCacheEntry> = emptyMap(),
        forceRefresh: Boolean = false,
        todayIso: String = localDateIsoToday(),
        nowMs: Long = currentTimeMillis(),
    ): Pair<List<MediaItem>, Map<String, SimklUpcomingCacheEntry>> = withContext(Dispatchers.Default) {
        if (candidates.isEmpty()) return@withContext emptyList<MediaItem>() to existingCache

        val normalizedCloudBase = dev.couchplay.shared.data.cloud.CloudAccountClient.normalizeBaseUrl(cloudBaseUrl)
        val sem = Semaphore(6)
        val nextCache = HashMap<String, SimklUpcomingCacheEntry>(existingCache)

        val resolvedPairs = coroutineScope {
            candidates.map { cand ->
                async {
                    val key = upcomingCacheKey(cand.item)
                    val cached = existingCache[key]
                    val cacheFresh = cached != null &&
                        (nowMs - cached.checkedAtMs) < UPCOMING_CACHE_TTL_MS &&
                        (cached.releaseDate == null || cached.releaseDate > todayIso) &&
                        (!forceRefresh || cached.isEnded)

                    val entry = if (cacheFresh && cached != null) {
                        cached
                    } else {
                        sem.withPermit {
                            resolveSingleTrackedUpcoming(
                                cand = cand,
                                key = key,
                                clientId = clientId,
                                cloudBaseUrl = normalizedCloudBase,
                                todayIso = todayIso,
                                nowMs = nowMs,
                            )
                        }
                    }
                    entry to buildUpcomingItemFromCacheEntry(cand, entry, todayIso)
                }
            }.awaitAll()
        }

        val items = ArrayList<MediaItem>()
        for ((entry, mediaItem) in resolvedPairs) {
            nextCache[entry.key] = entry
            if (mediaItem != null) items.add(mediaItem)
        }

        // Prune expired cache entries older than 7 days to keep local cache compact
        val pruneCutoff = nowMs - (7L * 24L * 60L * 60L * 1000L)
        nextCache.entries.removeAll { it.value.checkedAtMs < pruneCutoff }

        val sorted = sortUpcomingChronologically(
            items.distinctBy { "${it.type}:${it.canonicalKey()}" },
            excludeMissingDates = false,
        )
        sorted to nextCache
    }

    private suspend fun resolveSingleTrackedUpcoming(
        cand: SimklTrackedItem,
        key: String,
        clientId: String,
        cloudBaseUrl: String,
        todayIso: String,
        nowMs: Long,
    ): SimklUpcomingCacheEntry {
        val item = cand.item
        val todayYear = todayIso.take(4).toIntOrNull() ?: 2026

        if (item.type == MediaType.MOVIE) {
            return resolveSingleUpcomingMovie(cand, key, clientId, cloudBaseUrl, todayIso, todayYear, nowMs)
        }

        // Definitively ended or canceled shows cannot have future episodes
        if (cand.mediaStatus in ENDED_SHOW_STATUSES) {
            return SimklUpcomingCacheEntry(key = key, checkedAtMs = nowMs, isEnded = true)
        }

        val simklId = item.simklId?.takeIf { it > 0L }
            ?: item.id.removePrefix("simkl_").toLongOrNull()?.takeIf { it > 0L }
        var resolvedImdb = item.imdbId
        var resolvedTmdb = item.tmdbId
        var resolvedGenres = item.genres

        // Step 1: Simkl per-show episodes endpoint (Cloudflare-cached by Simkl ID)
        if (simklId != null && clientId.isNotBlank()) {
            val seg = if (item.isAnime) "anime" else "tv"
            val epResp = executeHttp(
                method = "GET",
                url = "$API_BASE/$seg/episodes/$simklId?client_id=${urlEncode(clientId)}",
                contentTypeStr = null,
                body = null,
                clientId = clientId,
                bearerToken = null,
            )
            if (!epResp.ioError && epResp.code in 200..299 && epResp.body.isNotBlank()) {
                val earliest = parseEarliestUpcomingEpisode(epResp.body, isAnime = item.isAnime, todayIso = todayIso)
                if (earliest != null) {
                    val (isUnreleased, isNewSeason) = classifyUpcomingEpisodeBadge(
                        season = earliest.season,
                        episode = earliest.episode,
                        hasAiredRegularEpisode = earliest.hasAnyAiredRegularEpisode || cand.watchedEpisodes > 0,
                    )
                    return SimklUpcomingCacheEntry(
                        key = key,
                        checkedAtMs = nowMs,
                        releaseDate = earliest.airDateIso,
                        season = earliest.season,
                        episode = earliest.episode,
                        isUnreleased = isUnreleased,
                        isNewSeason = isNewSeason,
                        imdbId = resolvedImdb,
                        tmdbId = resolvedTmdb,
                        genres = resolvedGenres,
                    )
                }
            }
        }

        // Step 2a: next_to_watch_info.date if present and in the future
        if (cand.nextToWatchDate != null && cand.nextToWatchDate > todayIso) {
            val (ntwS, ntwE) = parseSimklSe(cand.nextToWatchCode)
            val effS = if (ntwS >= 1) ntwS else if (cand.watchedEpisodes > 0) 2 else 1
            val effE = if (ntwE >= 1) ntwE else 1
            val (isUnreleased, isNewSeason) = classifyUpcomingEpisodeBadge(
                season = effS,
                episode = effE,
                hasAiredRegularEpisode = cand.watchedEpisodes > 0,
            )
            return SimklUpcomingCacheEntry(
                key = key,
                checkedAtMs = nowMs,
                releaseDate = cand.nextToWatchDate,
                season = effS,
                episode = effE,
                isUnreleased = isUnreleased,
                isNewSeason = isNewSeason,
                imdbId = resolvedImdb,
                tmdbId = resolvedTmdb,
                genres = resolvedGenres,
            )
        }

        // Step 2b: Simkl show detail endpoint GET /tv/{simkl_id} (or /anime/{simkl_id})
        if (simklId != null && clientId.isNotBlank()) {
            val seg = if (item.isAnime) "anime" else "tv"
            val detailResp = executeHttp(
                method = "GET",
                url = "$API_BASE/$seg/$simklId?extended=full&client_id=${urlEncode(clientId)}",
                contentTypeStr = null,
                body = null,
                clientId = clientId,
                bearerToken = null,
            )
            if (!detailResp.ioError && detailResp.code in 200..299 && detailResp.body.isNotBlank()) {
                val parsed = parseSimklShowDetailUpcoming(detailResp.body, todayIso)
                if (resolvedImdb == null) resolvedImdb = parsed.imdbId
                if (resolvedTmdb == null) resolvedTmdb = parsed.tmdbId
                if (resolvedGenres.isEmpty() && parsed.genres.isNotEmpty()) resolvedGenres = parsed.genres
                if (parsed.isEnded) {
                    return SimklUpcomingCacheEntry(
                        key = key,
                        checkedAtMs = nowMs,
                        isEnded = true,
                        imdbId = resolvedImdb,
                        tmdbId = resolvedTmdb,
                        genres = resolvedGenres,
                    )
                }
                if (parsed.airDateIso != null && parsed.airDateIso > todayIso) {
                    val effS = parsed.season.coerceAtLeast(1)
                    val effE = parsed.episode.coerceAtLeast(1)
                    val (isUnreleased, isNewSeason) = classifyUpcomingEpisodeBadge(
                        season = effS,
                        episode = effE,
                        hasAiredRegularEpisode = cand.watchedEpisodes > 0,
                    )
                    return SimklUpcomingCacheEntry(
                        key = key,
                        checkedAtMs = nowMs,
                        releaseDate = parsed.airDateIso,
                        season = effS,
                        episode = effE,
                        isUnreleased = isUnreleased,
                        isNewSeason = isNewSeason,
                        imdbId = resolvedImdb,
                        tmdbId = resolvedTmdb,
                        genres = resolvedGenres,
                    )
                }
            }
        }

        // Step 3: TMDB fallback (`next_episode_to_air.air_date`, future `first_air_date`, or earliest future `seasons[].air_date`)
        if (cloudBaseUrl.isNotBlank() && !resolvedTmdb.isNullOrBlank()) {
            val tmdbResp = executeHttp(
                method = "GET",
                url = "$cloudBaseUrl/v1/tmdb/tv/${urlEncode(resolvedTmdb)}?language=en-US",
                contentTypeStr = null,
                body = null,
                clientId = null,
                bearerToken = null,
            )
            if (!tmdbResp.ioError && tmdbResp.code in 200..299 && tmdbResp.body.isNotBlank()) {
                val parsed = parseTmdbTvUpcoming(tmdbResp.body, todayIso)
                if (resolvedGenres.isEmpty() && parsed.genres.isNotEmpty()) resolvedGenres = parsed.genres
                if (parsed.isEnded) {
                    return SimklUpcomingCacheEntry(
                        key = key,
                        checkedAtMs = nowMs,
                        isEnded = true,
                        imdbId = resolvedImdb,
                        tmdbId = resolvedTmdb,
                        genres = resolvedGenres,
                    )
                }
                if (parsed.airDateIso != null && parsed.airDateIso > todayIso) {
                    val effS = parsed.season.coerceAtLeast(1)
                    val effE = parsed.episode.coerceAtLeast(1)
                    val (isUnreleased, isNewSeason) = classifyUpcomingEpisodeBadge(
                        season = effS,
                        episode = effE,
                        hasAiredRegularEpisode = cand.watchedEpisodes > 0,
                    )
                    return SimklUpcomingCacheEntry(
                        key = key,
                        checkedAtMs = nowMs,
                        releaseDate = parsed.airDateIso,
                        season = effS,
                        episode = effE,
                        isUnreleased = isUnreleased,
                        isNewSeason = isNewSeason,
                        imdbId = resolvedImdb,
                        tmdbId = resolvedTmdb,
                        genres = resolvedGenres,
                    )
                }
            }
        }

        // No confirmed future date found across all 3 tiers:
        // Only retain genuine TBA unreleased Season 1 watchlist shows (pushed to the very end after dated items).
        val isGenuineTbaUnreleased = cand.listStatus == "plantowatch" &&
            cand.watchedEpisodes == 0 &&
            (cand.mediaStatus in UNRELEASED_SIMKL_STATUSES || (item.year != null && item.year > todayYear))
        return SimklUpcomingCacheEntry(
            key = key,
            checkedAtMs = nowMs,
            releaseDate = null,
            isUnreleased = isGenuineTbaUnreleased,
            isNewSeason = false,
            imdbId = resolvedImdb,
            tmdbId = resolvedTmdb,
            genres = resolvedGenres,
        )
    }

    private suspend fun resolveSingleUpcomingMovie(
        cand: SimklTrackedItem,
        key: String,
        clientId: String,
        cloudBaseUrl: String,
        todayIso: String,
        todayYear: Int,
        nowMs: Long,
    ): SimklUpcomingCacheEntry {
        val item = cand.item
        var resolvedImdb = item.imdbId
        var resolvedTmdb = item.tmdbId
        var resolvedGenres = item.genres

        // Fast path: already have a valid ISO release date from Simkl all-items / calendar
        val existingDate = item.releaseDate?.takeIf { isValidIsoDate(it) }
        if (existingDate != null) {
            return SimklUpcomingCacheEntry(
                key = key,
                checkedAtMs = nowMs,
                releaseDate = existingDate.takeIf { it > todayIso },
                isUnreleased = existingDate > todayIso,
                isNewSeason = false,
                imdbId = resolvedImdb,
                tmdbId = resolvedTmdb,
                genres = resolvedGenres,
            )
        }

        // Skip querying detail APIs for clearly older catalog movies on the user's watchlist
        val plausiblyUpcoming = item.isUnreleased ||
            cand.mediaStatus in UNRELEASED_SIMKL_STATUSES ||
            item.year == null ||
            item.year >= todayYear
        if (!plausiblyUpcoming) {
            return SimklUpcomingCacheEntry(key = key, checkedAtMs = nowMs)
        }

        val simklId = item.simklId?.takeIf { it > 0L }
            ?: item.id.removePrefix("simkl_").toLongOrNull()?.takeIf { it > 0L }
        var simklDate: String? = null

        // Step 1: Simkl movie detail endpoint
        if (simklId != null && clientId.isNotBlank()) {
            val resp = executeHttp(
                method = "GET",
                url = "$API_BASE/movies/$simklId?extended=full&client_id=${urlEncode(clientId)}",
                contentTypeStr = null,
                body = null,
                clientId = clientId,
                bearerToken = null,
            )
            if (!resp.ioError && resp.code in 200..299 && resp.body.isNotBlank()) {
                val parsed = parseSimklMovieDetailUpcoming(resp.body, todayIso)
                if (resolvedImdb == null) resolvedImdb = parsed.imdbId
                if (resolvedTmdb == null) resolvedTmdb = parsed.tmdbId
                if (resolvedGenres.isEmpty() && parsed.genres.isNotEmpty()) resolvedGenres = parsed.genres
                simklDate = parsed.airDateIso
                if (simklDate != null && simklDate > todayIso) {
                    return SimklUpcomingCacheEntry(
                        key = key,
                        checkedAtMs = nowMs,
                        releaseDate = simklDate,
                        isUnreleased = true,
                        isNewSeason = false,
                        imdbId = resolvedImdb,
                        tmdbId = resolvedTmdb,
                        genres = resolvedGenres,
                    )
                }
            }
        }

        // Step 2: TMDB movie detail fallback (`release_date > today`)
        if (cloudBaseUrl.isNotBlank() && !resolvedTmdb.isNullOrBlank()) {
            val tmdbResp = executeHttp(
                method = "GET",
                url = "$cloudBaseUrl/v1/tmdb/movie/${urlEncode(resolvedTmdb)}?language=en-US",
                contentTypeStr = null,
                body = null,
                clientId = null,
                bearerToken = null,
            )
            if (!tmdbResp.ioError && tmdbResp.code in 200..299 && tmdbResp.body.isNotBlank()) {
                val parsed = parseTmdbMovieUpcoming(tmdbResp.body, todayIso)
                if (resolvedGenres.isEmpty() && parsed.genres.isNotEmpty()) resolvedGenres = parsed.genres
                val tmdbDate = parsed.airDateIso
                if (tmdbDate != null) {
                    return SimklUpcomingCacheEntry(
                        key = key,
                        checkedAtMs = nowMs,
                        releaseDate = tmdbDate.takeIf { it > todayIso },
                        isUnreleased = tmdbDate > todayIso,
                        isNewSeason = false,
                        imdbId = resolvedImdb,
                        tmdbId = resolvedTmdb,
                        genres = resolvedGenres,
                    )
                }
            }
        }

        // If Simkl already reported a past release date, it's released
        if (simklDate != null && simklDate <= todayIso) {
            return SimklUpcomingCacheEntry(
                key = key,
                checkedAtMs = nowMs,
                imdbId = resolvedImdb,
                tmdbId = resolvedTmdb,
                genres = resolvedGenres,
            )
        }

        val isGenuineTba = cand.mediaStatus in UNRELEASED_SIMKL_STATUSES || (item.year != null && item.year > todayYear)
        return SimklUpcomingCacheEntry(
            key = key,
            checkedAtMs = nowMs,
            releaseDate = null,
            isUnreleased = isGenuineTba,
            isNewSeason = false,
            imdbId = resolvedImdb,
            tmdbId = resolvedTmdb,
            genres = resolvedGenres,
        )
    }

    private fun buildUpcomingItemFromCacheEntry(
        cand: SimklTrackedItem,
        entry: SimklUpcomingCacheEntry,
        todayIso: String,
    ): MediaItem? {
        if (entry.isEnded) return null
        val validFutureDate = entry.releaseDate?.takeIf { isValidIsoDate(it) && it > todayIso }
        if (validFutureDate == null && !entry.isUnreleased) return null
        val nextGenres = if (cand.item.genres.isNotEmpty()) cand.item.genres else entry.genres
        val isDoc = cand.item.isDocumentary || nextGenres.any { it.equals("Documentary", ignoreCase = true) }
        val isUnreleased = entry.isUnreleased
        val isNewSeason = entry.isNewSeason && !isUnreleased && entry.episode <= 1
        return cand.item.copy(
            releaseDate = validFutureDate,
            upcomingSeason = entry.season,
            upcomingEpisode = entry.episode,
            isUnreleased = isUnreleased,
            isNewSeason = isNewSeason,
            imdbId = cand.item.imdbId ?: entry.imdbId,
            tmdbId = cand.item.tmdbId ?: entry.tmdbId,
            genres = nextGenres,
            isDocumentary = isDoc,
            rating = if (isUnreleased) null else cand.item.rating,
            playlistRank = null,
            badgeLabel = null,
        )
    }

    internal fun parseEarliestUpcomingEpisode(
        body: String,
        isAnime: Boolean,
        todayIso: String,
    ): SimklEpisodeAir? = try {
        val arr = json.parseToJsonElement(body).jsonArray
        var earliest: SimklEpisodeAir? = null
        var hasAnyAired = false
        for (el in arr) {
            val obj = el as? JsonObject ?: continue
            val epType = obj["type"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            if (epType == "special") continue
            val season = obj["season"]?.jsonPrimitive?.intOrNull ?: if (isAnime) 1 else 0
            if (season < 1) continue
            val episode = obj["episode"]?.jsonPrimitive?.intOrNull ?: 1
            val airedFlag = obj["aired"]?.jsonPrimitive?.contentOrNull.equals("true", ignoreCase = true)
            val dateIso = (obj["date"]?.jsonPrimitive?.contentOrNull ?: "").take(10)
            if (airedFlag || (isValidIsoDate(dateIso) && dateIso <= todayIso)) {
                hasAnyAired = true
                continue
            }
            if (!isValidIsoDate(dateIso) || dateIso <= todayIso) continue
            if (earliest == null ||
                dateIso < earliest.airDateIso ||
                (dateIso == earliest.airDateIso && (season < earliest.season || (season == earliest.season && episode < earliest.episode)))
            ) {
                earliest = SimklEpisodeAir(
                    airDateIso = dateIso,
                    season = season,
                    episode = episode.coerceAtLeast(1),
                )
            }
        }
        earliest?.copy(hasAnyAiredRegularEpisode = hasAnyAired)
    } catch (_: Throwable) {
        null
    }

    internal fun parseSimklShowDetailUpcoming(
        body: String,
        todayIso: String,
    ): SimklDetailUpcoming = try {
        val obj = json.parseToJsonElement(body).jsonObject
        val status = obj["status"]?.jsonPrimitive?.contentOrNull?.lowercase()?.trim().orEmpty()
        val ids = obj["ids"] as? JsonObject
        val imdbId = ids?.get("imdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
        val tmdbId = ids?.get("tmdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val genres = (obj["genres"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
        if (status in ENDED_SHOW_STATUSES) {
            SimklDetailUpcoming(isEnded = true, imdbId = imdbId, tmdbId = tmdbId, genres = genres)
        } else {
            val nextEp = obj["next_episode"] as? JsonObject
            val nextEpDate = (nextEp?.get("date")?.jsonPrimitive?.contentOrNull ?: "").take(10)
                .takeIf { isValidIsoDate(it) && it > todayIso }
            if (nextEpDate != null) {
                val s = nextEp?.get("season")?.jsonPrimitive?.intOrNull?.coerceAtLeast(1) ?: 1
                val e = nextEp?.get("episode")?.jsonPrimitive?.intOrNull?.coerceAtLeast(1) ?: 1
                SimklDetailUpcoming(
                    airDateIso = nextEpDate,
                    season = s,
                    episode = e,
                    imdbId = imdbId,
                    tmdbId = tmdbId,
                    genres = genres,
                )
            } else {
                val firstAired = (obj["first_aired"]?.jsonPrimitive?.contentOrNull
                    ?: obj["released"]?.jsonPrimitive?.contentOrNull
                    ?: "").take(10).takeIf { isValidIsoDate(it) && it > todayIso }
                SimklDetailUpcoming(
                    airDateIso = firstAired,
                    season = if (firstAired != null) 1 else 0,
                    episode = if (firstAired != null) 1 else 0,
                    imdbId = imdbId,
                    tmdbId = tmdbId,
                    genres = genres,
                )
            }
        }
    } catch (_: Throwable) {
        SimklDetailUpcoming()
    }

    internal fun parseSimklMovieDetailUpcoming(
        body: String,
        todayIso: String,
    ): SimklDetailUpcoming = try {
        val obj = json.parseToJsonElement(body).jsonObject
        val ids = obj["ids"] as? JsonObject
        val imdbId = ids?.get("imdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
        val tmdbId = ids?.get("tmdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val genres = (obj["genres"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
        val relDate = (obj["released"]?.jsonPrimitive?.contentOrNull
            ?: obj["release_date"]?.jsonPrimitive?.contentOrNull
            ?: "").take(10).takeIf { isValidIsoDate(it) }
        SimklDetailUpcoming(
            airDateIso = relDate,
            imdbId = imdbId,
            tmdbId = tmdbId,
            genres = genres,
        )
    } catch (_: Throwable) {
        SimklDetailUpcoming()
    }

    internal fun parseTmdbTvUpcoming(
        body: String,
        todayIso: String,
    ): SimklDetailUpcoming = try {
        val obj = json.parseToJsonElement(body).jsonObject
        val status = obj["status"]?.jsonPrimitive?.contentOrNull?.lowercase()?.trim().orEmpty()
        val genres = (obj["genres"] as? JsonArray)
            ?.mapNotNull { (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull }
            .orEmpty()
        if (status in ENDED_SHOW_STATUSES) {
            SimklDetailUpcoming(isEnded = true, genres = genres)
        } else {
            val nextEp = obj["next_episode_to_air"] as? JsonObject
            val nextAir = (nextEp?.get("air_date")?.jsonPrimitive?.contentOrNull ?: "").take(10)
                .takeIf { isValidIsoDate(it) && it > todayIso }
            if (nextAir != null) {
                val s = nextEp?.get("season_number")?.jsonPrimitive?.intOrNull?.coerceAtLeast(1) ?: 1
                val e = nextEp?.get("episode_number")?.jsonPrimitive?.intOrNull?.coerceAtLeast(1) ?: 1
                SimklDetailUpcoming(airDateIso = nextAir, season = s, episode = e, genres = genres)
            } else {
                val firstAir = (obj["first_air_date"]?.jsonPrimitive?.contentOrNull ?: "").take(10)
                    .takeIf { isValidIsoDate(it) && it > todayIso }
                if (firstAir != null) {
                    SimklDetailUpcoming(airDateIso = firstAir, season = 1, episode = 1, genres = genres)
                } else {
                    // Fallback: scan seasons[] for earliest future regular season air_date
                    var bestSeasonDate: String? = null
                    var bestSeasonNum = 0
                    val seasons = obj["seasons"] as? JsonArray
                    seasons?.forEach { el ->
                        val sObj = el as? JsonObject ?: return@forEach
                        val sNum = sObj["season_number"]?.jsonPrimitive?.intOrNull ?: 0
                        if (sNum < 1) return@forEach
                        val sDate = (sObj["air_date"]?.jsonPrimitive?.contentOrNull ?: "").take(10)
                        if (!isValidIsoDate(sDate) || sDate <= todayIso) return@forEach
                        if (bestSeasonDate == null || sDate < bestSeasonDate!! || (sDate == bestSeasonDate && sNum < bestSeasonNum)) {
                            bestSeasonDate = sDate
                            bestSeasonNum = sNum
                        }
                    }
                    SimklDetailUpcoming(
                        airDateIso = bestSeasonDate,
                        season = bestSeasonNum,
                        episode = if (bestSeasonDate != null) 1 else 0,
                        genres = genres,
                    )
                }
            }
        }
    } catch (_: Throwable) {
        SimklDetailUpcoming()
    }

    internal fun parseTmdbMovieUpcoming(
        body: String,
        todayIso: String,
    ): SimklDetailUpcoming = try {
        val obj = json.parseToJsonElement(body).jsonObject
        val genres = (obj["genres"] as? JsonArray)
            ?.mapNotNull { (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull }
            .orEmpty()
        val relDate = (obj["release_date"]?.jsonPrimitive?.contentOrNull ?: "").take(10)
            .takeIf { isValidIsoDate(it) }
        SimklDetailUpcoming(airDateIso = relDate, genres = genres)
    } catch (_: Throwable) {
        SimklDetailUpcoming()
    }

    internal fun classifyUpcomingEpisodeBadge(
        season: Int,
        episode: Int,
        hasAiredRegularEpisode: Boolean,
    ): Pair<Boolean, Boolean> {
        // S01E01 (or Season 1 with no aired regular episodes yet) -> UNRELEASED
        // Only a returning season premiere gets the season tag.
        return if (season <= 1 && (episode <= 1 || !hasAiredRegularEpisode)) {
            true to false
        } else {
            false to (episode <= 1)
        }
    }

    internal fun upcomingCacheKey(item: MediaItem): String {
        val prefix = when {
            item.type == MediaType.MOVIE -> "movie"
            item.isAnime -> "anime"
            else -> "tv"
        }
        val idPart = item.simklId?.takeIf { it > 0L }?.toString()
            ?: item.tmdbId?.takeIf { it.isNotBlank() }?.let { "tmdb_$it" }
            ?: item.imdbId?.takeIf { it.startsWith("tt") }
            ?: item.canonicalKey()
        return "$prefix:$idPart"
    }

    /**
     * Fetches personalized Movie & TV Show recommendations via Simkl API based on the user's
     * watched & top-rated library (rotates across seeds every 12h or on manual reshuffle).
     * Strictly excludes every movie and TV show the user has already watched (matching
     * across simkl_id, tmdb_id, imdb_id, canonicalId, and title+year) and over-samples
     * candidates before filtering so the row stays full.
     */
    suspend fun fetchPersonalizedRecommendations(
        clientId: String,
        accessToken: String,
        watchingShows: List<SimklWatchingShow>,
        library: SimklLibraryBundle,
        watchedIndex: WatchedIndex = WatchedIndex.EMPTY,
        shuffleNonce: Int = 0,
        recentlyShownKeys: Set<String> = emptySet(),
    ): SimklRecommendations = withContext(Dispatchers.Default) {
        if (clientId.isBlank() || accessToken.isBlank()) return@withContext SimklRecommendations()
        // Rotate hourly (not every 12h) and seed-shuffle across the full user history pool.
        val bucket1h = currentTimeMillis() / (60L * 60L * 1000L)
        val rng = kotlin.random.Random((bucket1h * 37L) xor (shuffleNonce * 997L))

        val effectiveWatched = buildDefensiveWatchedIndex(watchedIndex, library, watchingShows)

        val movieSeeds = run {
            val prioritized = (library.favoriteMovies + library.watched.filter { it.type == MediaType.MOVIE })
                .distinctBy { it.canonicalKey() }
            val topRecent = prioritized.take(10).shuffled(rng)
            val broader = prioritized.drop(10).take(20).shuffled(rng)
            (topRecent.take(3) + broader.take(3) + topRecent.drop(3)).distinctBy { it.canonicalKey() }
        }
        val showSeeds = run {
            val prioritized = (library.favoriteShows + watchingShows.map { it.toMediaItem() } + library.watched.filter { it.type == MediaType.SERIES })
                .distinctBy { it.canonicalKey() }
            val topRecent = prioritized.take(10).shuffled(rng)
            val broader = prioritized.drop(10).take(20).shuffled(rng)
            (topRecent.take(3) + broader.take(3) + topRecent.drop(3)).distinctBy { it.canonicalKey() }
        }

        // Over-sample from up to 6 weighted movie seeds and 6 weighted show seeds
        val chosenMovies = movieSeeds.take(6)
        val chosenShows = showSeeds.take(6)

        val (rawMovieBatches, rawShowBatches) = coroutineScope {
            val movDefs = chosenMovies.map { seed ->
                async { fetchSimklRelated(clientId, accessToken, seed, isShow = false) }
            }
            val showDefs = chosenShows.map { seed ->
                async { fetchSimklRelated(clientId, accessToken, seed, isShow = true) }
            }
            val mLists = movDefs.map { it.await() }
            val sLists = showDefs.map { it.await() }
            mLists to sLists
        }

        val todayIso = localDateIsoToday()
        fun rankByConsensusAndQuality(
            batches: List<List<MediaItem>>,
            limit: Int = 24,
        ): List<MediaItem> {
            val counts = LinkedHashMap<String, Int>()
            val firstRank = LinkedHashMap<String, Int>()
            val byKey = LinkedHashMap<String, MediaItem>()
            for (batch in batches) {
                val filtered = filterOutWatched(batch, effectiveWatched)
                    .filterNot { it.isHiddenCatalogPlaceholder() || it.isFutureUnreleased(todayIso) }
                val withLandscape = filtered.filter { !it.backdropUrl.isNullOrBlank() }
                val usable = if (withLandscape.size >= 4) withLandscape else filtered
                usable.forEachIndexed { idx, item ->
                    val k = item.canonicalKey()
                    counts[k] = (counts[k] ?: 0) + 1
                    firstRank.putIfAbsent(k, idx)
                    byKey.putIfAbsent(k, item)
                }
            }
            val ranked = byKey.values.sortedWith(
                compareByDescending<MediaItem> { counts[it.canonicalKey()] ?: 0 }
                    .thenByDescending { (it.rating ?: 0.0) >= 6.3 }
                    .thenBy { firstRank[it.canonicalKey()] ?: Int.MAX_VALUE }
                    .thenByDescending { it.rating ?: 0.0 },
            )
            val strong = ranked.filter { (it.rating ?: 7.0) >= 6.3 }
            val pool = if (strong.size >= 8) strong else ranked
            // Tiered soft rotation: keep top-consensus picks at the front with gentle reordering
            val unseen = pool.filterNot { "${it.type}:${it.canonicalKey()}" in recentlyShownKeys }
            val seen = pool.filter { "${it.type}:${it.canonicalKey()}" in recentlyShownKeys }
            val tier1 = unseen.take(8).shuffled(rng)
            val tier2 = unseen.drop(8).take(16).shuffled(rng)
            val tier3 = unseen.drop(24)
            return (tier1 + tier2 + tier3 + seen.shuffled(rng))
                .distinctBy { it.canonicalKey() }
                .take(limit)
        }

        fun filterTrendingFallback(raw: List<MediaItem>): List<MediaItem> {
            val released = filterOutWatched(raw, effectiveWatched)
                .filterNot { it.isHiddenCatalogPlaceholder() || it.isFutureUnreleased(todayIso) }
            val withLandscape = released.filter { !it.backdropUrl.isNullOrBlank() }
            val base = if (withLandscape.size >= 6) withLandscape else released
            return base.filter { (it.rating ?: 7.0) >= 6.6 }.ifEmpty { base }
        }

        val rankedMovies = rankByConsensusAndQuality(rawMovieBatches, 24)
        val rankedShows = rankByConsensusAndQuality(rawShowBatches, 24)

        // Only backfill with Simkl trending when fewer than 10 personalized matches exist (capped so trending never dominates)
        val finalMovies = if (rankedMovies.size >= 10) {
            rankedMovies
        } else {
            val trendingM = filterTrendingFallback(fetchSimklTrending(clientId, isShow = false))
                .take((16 - rankedMovies.size).coerceIn(0, 6))
            (rankedMovies + trendingM).distinctBy { it.canonicalKey() }.take(24)
        }
        val finalShows = if (rankedShows.size >= 10) {
            rankedShows
        } else {
            val trendingS = filterTrendingFallback(fetchSimklTrending(clientId, isShow = true))
                .take((16 - rankedShows.size).coerceIn(0, 6))
            (rankedShows + trendingS).distinctBy { it.canonicalKey() }.take(24)
        }

        SimklRecommendations(movies = finalMovies, shows = finalShows)
    }

    internal fun buildDefensiveWatchedIndex(
        base: WatchedIndex,
        library: SimklLibraryBundle,
        watchingShows: List<SimklWatchingShow>,
        showHistories: List<ShowWatchedHistory> = emptyList(),
    ): WatchedIndex {
        val extra = ArrayList<WatchedTitleRecord>(library.watched.size + watchingShows.size)
        for (item in library.watched) {
            extra.add(
                WatchedTitleRecord(
                    type = item.type,
                    title = item.title,
                    year = item.year,
                    imdbId = item.imdbId,
                    tmdbId = item.tmdbId,
                    simklId = item.simklId,
                    canonicalId = item.id,
                ),
            )
        }
        for (show in watchingShows) {
            if (!show.hasUnwatchedEpisodes && show.watchedEpisodesCount > 0) {
                extra.add(
                    WatchedTitleRecord(
                        type = MediaType.SERIES,
                        title = show.title,
                        year = show.year.takeIf { it > 1900 },
                        imdbId = show.imdbId,
                        tmdbId = show.tmdbId,
                        simklId = show.simklId.takeIf { it > 0L },
                        canonicalId = show.imdbId ?: "simkl_${show.simklId}",
                    ),
                )
            }
        }
        return base + WatchedIndex.fromRecords(extra, showHistories = showHistories)
    }

    internal fun filterOutWatched(items: List<MediaItem>, watchedIndex: WatchedIndex): List<MediaItem> =
        items.filterNot { watchedIndex.isWatched(it) }

    private suspend fun fetchSimklRelated(
        clientId: String,
        accessToken: String,
        seed: MediaItem,
        isShow: Boolean,
    ): List<MediaItem> {
        val idParam = seed.imdbId?.takeIf { it.startsWith("tt") }
            ?: seed.id.removePrefix("simkl_").takeIf { it.all(Char::isDigit) }
            ?: return emptyList()
        val segment = if (isShow) "tv" else "movies"
        val resp = executeHttp("GET", "$API_BASE/$segment/$idParam?extended=full", null, null, clientId, null)
        if (resp.ioError || resp.code !in 200..299) return emptyList()
        return try {
            val root = json.parseToJsonElement(resp.body).jsonObject
            val recs = root["users_recommendations"]?.jsonArray ?: return emptyList()
            val mediaType = if (isShow) MediaType.SERIES else MediaType.MOVIE
            recs.mapNotNull { el -> parseSimklMediaObj(el.jsonObject, mediaType, seed.isAnime) }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * Fetches fallback portrait URLs from Simkl for cast/director members whose TMDB
     * `profile_path` was null. Results (and confirmed misses as `""`) are cached in memory
     * per TMDB person ID so repeat visits never re-hit the API. Fails silently on errors.
     */
    suspend fun fetchFallbackCastPortraits(
        mediaType: MediaType,
        imdbId: String?,
        tmdbId: String?,
        title: String,
        missingMembers: List<dev.couchplay.shared.model.CastMember>,
        clientId: String,
        accessToken: String? = null,
    ): Map<Int, String> = withContext(Dispatchers.Default) {
        if (missingMembers.isEmpty() || clientId.isBlank()) return@withContext emptyMap()
        val resolved = LinkedHashMap<Int, String>()
        val toLookup = ArrayList<dev.couchplay.shared.model.CastMember>()
        personPortraitCacheMutex.withLock {
            for (member in missingMembers) {
                if (member.id <= 0 || member.name.isBlank()) continue
                val cached = personPortraitCache[member.id]
                if (cached != null) {
                    if (cached.isNotBlank()) resolved[member.id] = cached
                } else {
                    toLookup.add(member)
                }
            }
        }
        if (toLookup.isEmpty()) return@withContext resolved

        val segment = if (mediaType == MediaType.SERIES) "tv" else "movies"
        val cleanImdb = imdbId?.trim()?.takeIf { it.startsWith("tt") }
        val cleanTmdb = tmdbId?.trim()?.takeIf { it.all(Char::isDigit) && it.isNotBlank() }

        val titlePortraitMap = LinkedHashMap<String, String>()
        val idParam = cleanImdb ?: run {
            if (cleanTmdb != null) {
                val searchResp = executeHttp(
                    "GET",
                    "$API_BASE/search/id?tmdb=$cleanTmdb&client_id=${urlEncode(clientId)}",
                    null,
                    null,
                    clientId,
                    accessToken,
                )
                if (!searchResp.ioError && searchResp.code in 200..299) {
                    runCatching {
                        val arr = json.parseToJsonElement(searchResp.body).jsonArray
                        val first = arr.firstOrNull()?.jsonObject
                        val node = first?.get("movie")?.jsonObject ?: first?.get("show")?.jsonObject ?: first
                        node?.get("ids")?.jsonObject?.get("simkl")?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.all(Char::isDigit) && it.isNotBlank() }
                    }.getOrNull()
                } else null
            } else null
        }

        if (idParam != null) {
            val resp = executeHttp(
                "GET",
                "$API_BASE/$segment/$idParam?extended=full",
                null,
                null,
                clientId,
                accessToken,
            )
            if (!resp.ioError && resp.code in 200..299) {
                titlePortraitMap.putAll(parseSimklCastPortraitMap(resp.body))
            }
        }

        val stillMissing = ArrayList<dev.couchplay.shared.model.CastMember>()
        for (member in toLookup) {
            val matched = titlePortraitMap[normalizeTitle(member.name)]
            if (!matched.isNullOrBlank()) {
                resolved[member.id] = matched
            } else {
                stillMissing.add(member)
            }
        }

        // Targeted fallback for directors / top cast members not in title cast payload (capped at 4 requests)
        val personSearchTargets = stillMissing
            .sortedByDescending { it.isDirectorOrCreator }
            .take(4)
        val personHits = coroutineScope {
            personSearchTargets.map { member ->
                async {
                    val q = urlEncode(member.name.trim())
                    val resp = executeHttp(
                        "GET",
                        "$API_BASE/search/person?q=$q&limit=3&client_id=${urlEncode(clientId)}",
                        null,
                        null,
                        clientId,
                        accessToken,
                    )
                    if (!resp.ioError && resp.code in 200..299) {
                        val map = parseSimklCastPortraitMap(resp.body)
                        val url = map[normalizeTitle(member.name)]
                        member.id to url
                    } else {
                        member.id to null
                    }
                }
            }.awaitAll()
        }

        val newlyCached = HashMap<Int, String>()
        for (member in toLookup) {
            resolved[member.id]?.let { newlyCached[member.id] = it }
        }
        for ((pid, url) in personHits) {
            if (!url.isNullOrBlank()) {
                resolved[pid] = url
                newlyCached[pid] = url
            } else if (pid !in newlyCached) {
                newlyCached[pid] = ""
            }
        }
        // Cache remaining misses from title lookup so we don't re-hit Simkl on repeat opens
        for (member in stillMissing) {
            if (member.id !in newlyCached) newlyCached[member.id] = ""
        }
        personPortraitCacheMutex.withLock {
            personPortraitCache.putAll(newlyCached)
        }
        resolved
    }

    private suspend fun fetchSimklTrending(clientId: String, isShow: Boolean): List<MediaItem> {
        val segment = if (isShow) "tv" else "movies"
        val resp = executeHttp("GET", "$API_BASE/$segment/trending/?extended=overview", null, null, clientId, null)
        if (resp.ioError || resp.code !in 200..299) return emptyList()
        return try {
            val arr = json.parseToJsonElement(resp.body).jsonArray
            val mediaType = if (isShow) MediaType.SERIES else MediaType.MOVIE
            arr.mapNotNull { el -> parseSimklMediaObj(el.jsonObject, mediaType, false) }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun parseSimklMediaObj(media: JsonObject, mediaType: MediaType, isAnime: Boolean): MediaItem? {
        val title = media["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val ids = media["ids"] as? JsonObject
        val simklId = ids?.get("simkl")?.jsonPrimitive?.longOrNull
            ?: ids?.get("simkl_id")?.jsonPrimitive?.longOrNull
            ?: 0L
        val imdbId = ids?.get("imdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
        val tmdbId = ids?.get("tmdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val year = media["year"]?.jsonPrimitive?.intOrNull?.takeIf { it > 1900 }
        val releaseDateIso = (
            media["released"]?.jsonPrimitive?.contentOrNull
                ?: media["release_date"]?.jsonPrimitive?.contentOrNull
                ?: media["first_aired"]?.jsonPrimitive?.contentOrNull
            )?.take(10)?.takeIf { it.length == 10 && it[4] == '-' && it[7] == '-' }
        val todayIso = localDateIsoToday()
        val todayYear = todayIso.take(4).toIntOrNull()
        val isUnreleased = (releaseDateIso != null && releaseDateIso > todayIso) ||
            (releaseDateIso == null && year != null && todayYear != null && year > todayYear)
        val posterSlug = media["poster"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val fanartSlug = media["fanart"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val genres = (media["genres"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
        val ratingsObj = media["ratings"] as? JsonObject
        val rating = (ratingsObj?.get("imdb") as? JsonObject)?.get("rating")?.jsonPrimitive?.doubleOrNull
            ?: (ratingsObj?.get("simkl") as? JsonObject)?.get("rating")?.jsonPrimitive?.doubleOrNull
        val canonicalId = imdbId ?: tmdbId?.let { "tmdb:$it" } ?: if (simklId > 0L) "simkl_$simklId" else "simkl_${normalizeTitle(title)}"

        val isDoc = genres.any { it.equals("Documentary", ignoreCase = true) }

        return MediaItem(
            id = canonicalId,
            sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
            type = mediaType,
            title = title,
            year = year,
            rating = rating,
            posterUrl = posterSlug?.let { "https://simkl.in/posters/${it}_m.jpg" }
                ?: imdbId?.let { "https://images.metahub.space/poster/medium/$it/img" },
            backdropUrl = fanartSlug?.let { "https://simkl.in/fanart/${it}_medium.jpg" }
                ?: imdbId?.let { "https://images.metahub.space/background/medium/$it/img" },
            logoUrl = imdbId?.let { "https://images.metahub.space/logo/medium/$it/img" },
            overview = media["overview"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            genres = genres,
            imdbId = imdbId,
            tmdbId = tmdbId,
            simklId = simklId.takeIf { it > 0L },
            releaseDate = releaseDateIso,
            isUnreleased = isUnreleased,
            isAnime = isAnime,
            isDocumentary = isDoc,
        )
    }

    private fun <T> rotateSublist(list: List<T>, offset: Int, count: Int): List<T> {
        if (list.isEmpty()) return emptyList()
        val n = list.size
        val start = offset % n
        val out = ArrayList<T>(minOf(count, n))
        for (i in 0 until minOf(count, n)) {
            out.add(list[(start + i) % n])
        }
        return out
    }

    private suspend fun postForm(url: String, formBody: String, clientId: String): HttpResp =
        executeHttp("POST", url, "application/x-www-form-urlencoded", formBody, clientId, null)

    private suspend fun executeHttp(
        method: String,
        url: String,
        contentTypeStr: String?,
        body: String?,
        clientId: String?,
        bearerToken: String?,
    ): HttpResp = try {
        val cleanClientId = clientId?.let(::sanitizeClientId).orEmpty()
        val cleanBearer = bearerToken?.let(::sanitizeClientId).orEmpty()
        val finalUrl = normalizeSimklRequestUrl(url, cleanClientId)
        val attachBearer = cleanBearer.isNotEmpty() && !isPublicCloudflareCachedSimklUrl(finalUrl)
        val resp = if (method == "POST") {
            http.post(finalUrl) {
                header("User-Agent", USER_AGENT)
                header("Accept", "application/json")
                if (cleanClientId.isNotEmpty()) header("simkl-api-key", cleanClientId)
                if (attachBearer) header("Authorization", "Bearer $cleanBearer")
                contentType(
                    if (contentTypeStr == "application/x-www-form-urlencoded") {
                        ContentType.Application.FormUrlEncoded
                    } else {
                        ContentType.Application.Json
                    },
                )
                setBody(body ?: "")
            }
        } else {
            http.get(finalUrl) {
                header("User-Agent", USER_AGENT)
                header("Accept", "application/json")
                if (cleanClientId.isNotEmpty()) header("simkl-api-key", cleanClientId)
                if (attachBearer) header("Authorization", "Bearer $cleanBearer")
            }
        }
        val retryAfter = resp.headers["Retry-After"]?.trim()?.toLongOrNull() ?: 0L
        HttpResp(resp.status.value, resp.bodyAsText(), retryAfterSec = retryAfter)
    } catch (t: Throwable) {
        HttpResp(0, "", ioError = true, errMsg = t.message ?: "Network error")
    }

    companion object {
        private const val API_BASE = "https://api.simkl.com"
        const val DEFAULT_PIN_URL = "https://simkl.com/pin"
        const val DEVELOPER_SETTINGS_URL = "https://simkl.com/settings/developer"
        private const val USER_AGENT = "Andromeda/1.5"
        private const val SCOPE = "media:read media:write"
        private val PUBLIC_CACHED_SIMKL_REGEX =
            Regex("^https://api\\.simkl\\.com/(movies|tv|anime)/", RegexOption.IGNORE_CASE)

        internal fun isPublicCloudflareCachedSimklUrl(url: String): Boolean =
            url.startsWith("https://data.simkl.in/") ||
                PUBLIC_CACHED_SIMKL_REGEX.containsMatchIn(url)

        internal fun normalizeSimklRequestUrl(url: String, cleanClientId: String): String {
            if (!url.startsWith(API_BASE)) return url
            val params = ArrayList<String>(3)
            if (cleanClientId.isNotEmpty() && !url.contains("client_id=", ignoreCase = true)) {
                params.add("client_id=${urlEncode(cleanClientId)}")
            }
            if (!url.contains("app-name=", ignoreCase = true)) {
                params.add("app-name=andromeda")
                params.add("app-version=1.5")
            }
            if (params.isEmpty()) return url
            val sep = if (url.contains('?')) '&' else '?'
            return url + sep + params.joinToString("&")
        }

        internal fun historyBackoffMs(code: Int, body: String, retryAfterSec: Long): Long = when {
            isDailyQuotaLimit(code, body) -> retryAfterSec.coerceAtLeast(900L) * 1000L
            code == 429 || isWriteLockRateLimit(code, body) -> retryAfterSec.coerceAtLeast(60L) * 1000L
            else -> 0L
        }

        internal fun isDailyQuotaLimit(httpCode: Int, body: String): Boolean =
            httpCode == 429 && (
                body.contains("user_limit_exceeded", ignoreCase = true) ||
                    body.contains("app_limit_exceeded", ignoreCase = true)
                )

        internal fun isWriteLockRateLimit(httpCode: Int, body: String): Boolean =
            httpCode == 400 && body.contains("RATE_LIMIT", ignoreCase = true)

        fun sanitizeClientId(raw: String): String =
            raw.filterNot { it.isWhitespace() || it.isISOControl() || it == '\u200B' || it == '\uFEFF' }

        fun parseSimklListInput(raw: String): Pair<Long, String>? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            if (trimmed.all(Char::isDigit)) {
                val id = trimmed.toLongOrNull()?.takeIf { it > 0L } ?: return null
                return id to "https://simkl.com/list/$id"
            }
            val cleanUrl = trimmed.substringBefore("?").substringBefore("#").trimEnd('/')
            val userListMatch = Regex("""(?i)simkl\.com/[^/]+/list/(\d+)(?:/.*)?$""").find(cleanUrl)
            if (userListMatch != null) {
                val id = userListMatch.groupValues[1].toLongOrNull()?.takeIf { it > 0L } ?: return null
                val normalized = if (cleanUrl.startsWith("http")) cleanUrl else "https://$cleanUrl"
                return id to normalized
            }
            val apiListMatch = Regex("""(?i)api\.simkl\.com/lists/(\d+)$""").find(cleanUrl)
            if (apiListMatch != null) {
                val id = apiListMatch.groupValues[1].toLongOrNull()?.takeIf { it > 0L } ?: return null
                return id to "https://simkl.com/list/$id"
            }
            val shortListMatch = Regex("""(?i)simkl\.com/lists?/(\d+)(?:/.*)?$""").find(cleanUrl)
            if (shortListMatch != null) {
                val id = shortListMatch.groupValues[1].toLongOrNull()?.takeIf { it > 0L } ?: return null
                val normalized = if (cleanUrl.startsWith("http")) cleanUrl else "https://$cleanUrl"
                return id to normalized
            }
            return null
        }

        private fun findMaxEpisodeWatchedAt(seasons: JsonArray?): String? {
            if (seasons == null) return null
            var latest: String? = null
            for (sEl in seasons) {
                val sObj = sEl as? JsonObject ?: continue
                val eps = sObj["episodes"] as? JsonArray ?: continue
                for (eEl in eps) {
                    val eObj = eEl as? JsonObject ?: continue
                    val ts = eObj["watched_at"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() } ?: continue
                    if (latest == null || ts > latest) latest = ts
                }
            }
            return latest
        }
        private const val UPCOMING_CACHE_TTL_MS = 18L * 60L * 60L * 1000L
        private val PAT_SE = Regex("(?i)S(\\d{1,2})E(\\d{1,3})")
        private val PAT_ISO_DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        private val UPCOMING_SHOW_LIST_STATUSES = setOf("plantowatch", "watching", "completed")
        private val ENDED_SHOW_STATUSES = setOf("ended", "canceled", "cancelled")
        private val UNRELEASED_SIMKL_STATUSES = setOf(
            "planned", "in production", "post production", "upcoming", "rumored", "tba", "announced",
        )

        fun isValidIsoDate(s: String?): Boolean {
            if (s == null || s.length != 10 || !PAT_ISO_DATE.matches(s)) return false
            val m = s.substring(5, 7).toIntOrNull() ?: return false
            val d = s.substring(8, 10).toIntOrNull() ?: return false
            return m in 1..12 && d in 1..31
        }

        fun sortUpcomingChronologically(
            items: List<MediaItem>,
            excludeMissingDates: Boolean = false,
        ): List<MediaItem> {
            val base = if (excludeMissingDates) {
                items.filter { isValidIsoDate(it.releaseDate) }
            } else {
                items
            }
            return base.sortedWith(
                compareBy<MediaItem> { it.releaseDate?.takeIf { d -> isValidIsoDate(d) } ?: "9999-12-31" }
                    .thenBy { it.year ?: Int.MAX_VALUE }
                    .thenBy { it.title.lowercase() },
            )
        }

        internal fun normalizeSimklPortraitUrl(raw: String?): String? {
            val clean = raw?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) } ?: return null
            return when {
                clean.startsWith("https://") || clean.startsWith("http://") -> clean
                clean.startsWith("//") -> "https:$clean"
                clean.startsWith("/avatars/") || clean.startsWith("/posters/") || clean.startsWith("/people/") ->
                    "https://simkl.in$clean"
                clean.startsWith("/") && (clean.endsWith(".jpg", true) || clean.endsWith(".png", true) || clean.endsWith(".webp", true)) ->
                    "https://image.tmdb.org/t/p/w185$clean"
                else -> "https://simkl.in/avatars/${clean.removePrefix("/")}_512.jpg"
            }
        }

        private val portraitJson = Json { ignoreUnknownKeys = true }

        /**
         * Extracts normalized-name -> full portrait URL mappings from Simkl movie/show extended
         * JSON payloads or `/search/person` responses.
         */
        internal fun parseSimklCastPortraitMap(body: String): Map<String, String> {
            val out = LinkedHashMap<String, String>()
            val root = runCatching { portraitJson.parseToJsonElement(body) }.getOrNull()
                ?: return out

            fun inspectPersonObject(obj: JsonObject) {
                val nested = (obj["person"] as? JsonObject) ?: obj
                val name = nested["name"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?: obj["name"]?.jsonPrimitive?.contentOrNull?.trim()
                    ?: return
                val norm = normalizeTitle(name)
                if (norm.isBlank() || norm in out) return
                val rawImg = listOf("image", "photo", "avatar", "portrait", "thumb", "picture", "profile_path", "poster")
                    .firstNotNullOfOrNull { key ->
                        nested[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                            ?: obj[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    }
                val url = normalizeSimklPortraitUrl(rawImg)
                if (!url.isNullOrBlank()) out[norm] = url
            }

            fun walk(el: JsonElement, depth: Int) {
                if (depth > 4) return
                when (el) {
                    is JsonArray -> el.forEach { child ->
                        if (child is JsonObject) {
                            inspectPersonObject(child)
                            walk(child, depth + 1)
                        }
                    }
                    is JsonObject -> {
                        listOf("cast", "actors", "directors", "crew", "people", "results").forEach { key ->
                            el[key]?.let { walk(it, depth + 1) }
                        }
                    }
                    else -> Unit
                }
            }

            walk(root, 0)
            return out
        }

        fun normalizeTitle(s: String?): String =
            (s ?: "").lowercase().replace(Regex("[^a-z0-9]"), "")

        fun parseSimklSe(s: String?): Pair<Int, Int> {
            if (s.isNullOrBlank()) return 0 to 0
            val m = PAT_SE.find(s) ?: return 0 to 0
            return (m.groupValues[1].toIntOrNull() ?: 0) to (m.groupValues[2].toIntOrNull() ?: 0)
        }

        private fun findMaxEpisodeInSeasons(seasons: JsonArray?): Pair<Int, Int> {
            if (seasons == null) return 0 to 0
            var maxS = 0
            var maxE = 0
            for (sEl in seasons) {
                val sObj = sEl.jsonObject
                val sn = sObj["number"]?.jsonPrimitive?.intOrNull ?: 0
                val eps = sObj["episodes"]?.jsonArray ?: continue
                if (sn <= 0) continue
                for (eEl in eps) {
                    val en = eEl.jsonObject["number"]?.jsonPrimitive?.intOrNull ?: 0
                    if (sn > maxS || (sn == maxS && en > maxE)) {
                        maxS = sn
                        maxE = en
                    }
                }
            }
            return maxS to maxE
        }

        fun shouldTriggerCompletionPrompt(
            positionMs: Long,
            durationMs: Long,
            accumulatedPlayMs: Long,
            thresholdPct: Int,
        ): Boolean {
            if (durationMs < 180_000L) return false
            val pct = ((positionMs * 100L) / durationMs).toInt().coerceIn(0, 100)
            val nearEndByRemaining = durationMs >= 15L * 60_000L && (durationMs - positionMs) <= 90_000L
            val reachedPct = pct >= thresholdPct
            if (!reachedPct && !nearEndByRemaining) return false
            return accumulatedPlayMs >= 120_000L || positionMs >= (durationMs * 85L / 100L)
        }
    }
}
