package dev.couchplay.shared.data.sources

import dev.couchplay.shared.data.cloud.CloudAccountClient
import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.data.storage.LocalProfileStore
import dev.couchplay.shared.model.CatalogRow
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.platform.localDateIsoToday
import dev.couchplay.shared.platform.urlEncode
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Curated live discovery rows requiring zero API keys:
 * - Recently Released Movies & TV Shows (TMDB `tmdb.latest` catalogs)
 * - Coming Soon (Simkl public release calendars + future TMDB current-year titles)
 */
class DiscoveryFeedProvider(
    private val http: HttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true }

    data class DiscoveryRows(
        val recentlyReleasedMovies: CatalogRow? = null,
        val recentlyReleasedShows: CatalogRow? = null,
        val comingSoon: CatalogRow? = null,
    )

    data class UpcomingEntry(
        val releaseDate: String,
        val imdbId: String? = null,
        val tmdbId: String? = null,
    )

    data class UpcomingReleaseIndex(
        val moviesByImdb: Map<String, UpcomingEntry> = emptyMap(),
        val moviesByTmdb: Map<String, UpcomingEntry> = emptyMap(),
        val moviesByTitle: Map<String, UpcomingEntry> = emptyMap(),
        val showsByImdb: Map<String, UpcomingEntry> = emptyMap(),
        val showsByTmdb: Map<String, UpcomingEntry> = emptyMap(),
        val showsByTitle: Map<String, UpcomingEntry> = emptyMap(),
    ) {
        val isEmpty: Boolean
            get() = moviesByImdb.isEmpty() && moviesByTmdb.isEmpty() && moviesByTitle.isEmpty() &&
                showsByImdb.isEmpty() && showsByTmdb.isEmpty() && showsByTitle.isEmpty()

        fun findMatch(item: MediaItem): UpcomingEntry? {
            val byImdb = if (item.type == MediaType.SERIES) showsByImdb else moviesByImdb
            val byTmdb = if (item.type == MediaType.SERIES) showsByTmdb else moviesByTmdb
            val byTitle = if (item.type == MediaType.SERIES) showsByTitle else moviesByTitle

            item.imdbId?.takeIf { it.startsWith("tt") }?.let { byImdb[it]?.let { m -> return m } }
            item.id.takeIf { it.startsWith("tt") }?.let { byImdb[it]?.let { m -> return m } }

            val tmdbKey = item.tmdbId?.takeIf { it.isNotBlank() }
                ?: item.id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")
            if (tmdbKey != null) {
                byTmdb[tmdbKey]?.let { return it }
            }

            val normTitle = SimklClient.normalizeTitle(item.title)
            if (normTitle.isNotBlank()) {
                val titleHit = byTitle[normTitle]
                if (titleHit != null) {
                    val relYear = titleHit.releaseDate.take(4).toIntOrNull()
                    // Guard against matching an older movie/show with the same title (e.g., 1984 Dune vs 2026 Dune)
                    if (item.year == null || relYear == null || item.year >= relYear) {
                        return titleHit
                    }
                }
            }
            return null
        }
    }

    private var cachedUpcomingIndex: UpcomingReleaseIndex = UpcomingReleaseIndex()

    suspend fun ensureUpcomingIndex(todayIso: String = localDateIsoToday()): UpcomingReleaseIndex =
        withContext(Dispatchers.Default) {
            if (!cachedUpcomingIndex.isEmpty) return@withContext cachedUpcomingIndex
            coroutineScope {
                val moviesRawDef = async { getText("https://data.simkl.in/calendar/movie_release.json").orEmpty() }
                val tvRawDef = async { getText("https://data.simkl.in/calendar/tv.json").orEmpty() }
                val idx = buildUpcomingIndex(
                    movieCalendarJson = moviesRawDef.await(),
                    tvCalendarJson = tvRawDef.await(),
                    todayIso = todayIso,
                )
                if (!idx.isEmpty) cachedUpcomingIndex = idx
                cachedUpcomingIndex
            }
        }

    fun annotateUpcoming(
        item: MediaItem,
        todayIso: String = localDateIsoToday(),
        index: UpcomingReleaseIndex = cachedUpcomingIndex,
    ): MediaItem {
        val todayYear = todayIso.take(4).toIntOrNull() ?: 2026
        val matched = index.findMatch(item)
        val effectiveDate = item.releaseDate?.takeIf { it.length == 10 } ?: matched?.releaseDate
        val unreleased = item.isUnreleased ||
            (effectiveDate != null && effectiveDate > todayIso) ||
            (effectiveDate == null && item.year != null && item.year > todayYear) ||
            matched != null
        if (!unreleased && matched == null) return item
        return item.copy(
            isUnreleased = unreleased,
            releaseDate = effectiveDate,
            imdbId = item.imdbId ?: matched?.imdbId,
            tmdbId = item.tmdbId ?: matched?.tmdbId,
        )
    }

    suspend fun loadDiscoveryRows(
        todayIso: String = localDateIsoToday(),
        cloudBaseUrl: String = "",
        prefs: UserPreferences = UserPreferences(),
    ): DiscoveryRows =
        withContext(Dispatchers.Default) {
            val tmdbBase = LocalProfileStore.BUILTIN_TMDB_BASE_URL
            val tomorrowIso = nextDayIso(todayIso)
            val isFrench = prefs.uiLanguage.equals("fr", ignoreCase = true)
            coroutineScope {
                val recentMoviesDef = async {
                    getText("$tmdbBase/catalog/movie/tmdb.latest.json")
                        ?.let { parseTmdbCatalogSplit(it, MediaType.MOVIE, todayIso, isFrench) }
                        ?: (emptyList<MediaItem>() to emptyList())
                }
                val recentShowsDef = async {
                    getText("$tmdbBase/catalog/series/tmdb.latest.json")
                        ?.let { parseTmdbCatalogSplit(it, MediaType.SERIES, todayIso, isFrench) }
                        ?: (emptyList<MediaItem>() to emptyList())
                }
                val simklMoviesRawDef = async {
                    getText("https://data.simkl.in/calendar/movie_release.json").orEmpty()
                }
                val simklTvRawDef = async {
                    getText("https://data.simkl.in/calendar/tv.json").orEmpty()
                }
                val tmdbAnticipatedDef = async {
                    loadTmdbAnticipatedUpcoming(
                        cloudBaseUrl = cloudBaseUrl,
                        todayIso = todayIso,
                        tomorrowIso = tomorrowIso,
                        prefs = prefs,
                    )
                }

                val (rawRecentMovies, _) = recentMoviesDef.await()
                val (rawRecentShows, _) = recentShowsDef.await()
                val simklMoviesRaw = simklMoviesRawDef.await()
                val simklTvRaw = simklTvRawDef.await()
                val (tmdbUpcomingMovies, tmdbUpcomingTv) = tmdbAnticipatedDef.await()

                val upcomingIndex = buildUpcomingIndex(simklMoviesRaw, simklTvRaw, todayIso)
                if (!upcomingIndex.isEmpty) cachedUpcomingIndex = upcomingIndex

                val simklUpcomingMovies = parseSimklCalendarMovies(simklMoviesRaw, todayIso, isFrench)
                val simklUpcomingTv = parseSimklCalendarTv(simklTvRaw, todayIso, isFrench)

                val taggedRecentMovies = rawRecentMovies.map { annotateUpcoming(it, todayIso, upcomingIndex) }
                val taggedRecentShows = rawRecentShows.map { annotateUpcoming(it, todayIso, upcomingIndex) }

                val releasedMovies = taggedRecentMovies.filterNot { it.isUnreleased }
                val releasedShows = taggedRecentShows.filterNot { it.isUnreleased }

                // Prioritize high-anticipation upcoming movies (Simkl anticipated + TMDB popularity.desc)
                // and high-anticipation premieres & returning hit shows (never unranked tmdb.latest filler).
                val mergedMovies = (simklUpcomingMovies + tmdbUpcomingMovies)
                    .distinctBy { it.canonicalKey() }
                val mergedTv = (tmdbUpcomingTv + simklUpcomingTv)
                    .distinctBy { it.canonicalKey() }

                val blendedUpcoming = mergeComingSoon(
                    anticipatedMovies = mergedMovies,
                    anticipatedTv = mergedTv,
                )
                val enrichedUpcoming = enrichUpcomingGenres(blendedUpcoming.take(28))
                val filteredUpcoming = TmdbCatalogProvider.filterByPreferences(enrichedUpcoming, prefs)
                // Keep popularity/anticipation selection intact, drop TBA/missing dates, then strictly sort
                // the final candidates in ascending chronological order (closest upcoming date -> latest).
                val sortedUpcoming = finalizeUpcomingRow(
                    candidates = filteredUpcoming,
                    todayIso = todayIso,
                    limit = 24,
                )

                DiscoveryRows(
                    recentlyReleasedMovies = releasedMovies.takeIf { it.isNotEmpty() }?.let {
                        CatalogRow(
                            id = "discovery_recent_movies",
                            title = if (isFrench) "Films récents" else "Recently Released Movies",
                            sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                            items = it.take(24),
                            mediaType = MediaType.MOVIE,
                        )
                    },
                    recentlyReleasedShows = releasedShows.takeIf { it.isNotEmpty() }?.let {
                        CatalogRow(
                            id = "discovery_recent_shows",
                            title = if (isFrench) "Séries TV récentes" else "Recently Released TV Shows",
                            sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                            items = it.take(24),
                            mediaType = MediaType.SERIES,
                        )
                    },
                    comingSoon = sortedUpcoming.takeIf { it.isNotEmpty() }?.let {
                        CatalogRow(
                            id = "discovery_coming_soon",
                            title = if (isFrench) "À venir & Prochains épisodes" else "Upcoming & Airing Next",
                            sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                            items = it,
                            mediaType = MediaType.MOVIE,
                        )
                    },
                )
            }
        }

    /**
     * Queries TMDB v3 `/discover/movie` and `/discover/tv` via Andromeda Cloud proxy when configured,
     * targeting popular, high-anticipation future movies (with backdrop), Season 1 premieres,
     * and returning hit TV shows (`vote_count.gte=100` + verified `next_episode_to_air`).
     */
    internal suspend fun loadTmdbAnticipatedUpcoming(
        cloudBaseUrl: String,
        todayIso: String,
        tomorrowIso: String,
        prefs: UserPreferences,
    ): Pair<List<MediaItem>, List<MediaItem>> {
        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl)
        if (base.isBlank()) return emptyList<MediaItem>() to emptyList()
        val lang = prefs.tmdbLanguageTag()
        val isFrench = prefs.uiLanguage.equals("fr", ignoreCase = true)

        return coroutineScope {
            val moviesDef = async {
                val url = "$base/v1/tmdb/discover/movie" +
                    "?primary_release_date.gte=${urlEncode(tomorrowIso)}" +
                    "&sort_by=popularity.desc&include_adult=false&language=${urlEncode(lang)}&page=1"
                getText(url)?.let { parseTmdbUpcomingMovies(it, todayIso, isFrench) }.orEmpty()
            }
            val newShowsDef = async {
                val url = "$base/v1/tmdb/discover/tv" +
                    "?first_air_date.gte=${urlEncode(tomorrowIso)}" +
                    "&sort_by=popularity.desc&include_adult=false&language=${urlEncode(lang)}&page=1"
                getText(url)?.let { parseTmdbUpcomingNewShows(it, todayIso, isFrench) }.orEmpty()
            }
            val returningShowsDef = async {
                val url = "$base/v1/tmdb/discover/tv" +
                    "?air_date.gte=${urlEncode(tomorrowIso)}" +
                    "&first_air_date.lte=${urlEncode(todayIso)}" +
                    "&vote_count.gte=100&sort_by=popularity.desc&include_adult=false&language=${urlEncode(lang)}&page=1"
                val candidates = getText(url)?.let { parseTmdbReturningShowCandidates(it) }.orEmpty()
                verifyReturningShowsNextEpisode(base, candidates.take(12), tomorrowIso, lang)
            }

            val movies = moviesDef.await()
            val shows = (returningShowsDef.await() + newShowsDef.await())
                .distinctBy { it.canonicalKey() }
            movies to shows
        }
    }

    internal fun parseTmdbUpcomingMovies(body: String, todayIso: String, isFrench: Boolean = false): List<MediaItem> = try {
        val root = json.parseToJsonElement(body) as? JsonObject ?: return emptyList()
        val results = root["results"] as? JsonArray ?: return emptyList()
        results.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val tmdbId = obj["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val backdropPath = obj["backdrop_path"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("/") }
                ?: return@mapNotNull null
            val releaseDate = obj["release_date"]?.jsonPrimitive?.contentOrNull?.take(10)
                ?.takeIf { it.length == 10 && it > todayIso } ?: return@mapNotNull null
            val popularity = obj["popularity"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            if (popularity < MIN_TMDB_UPCOMING_POPULARITY) return@mapNotNull null
            val posterPath = obj["poster_path"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("/") }
            val genreIds = (obj["genre_ids"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.intOrNull }.orEmpty()
            val genres = genreIds.mapNotNull { TMDB_GENRE_NAMES[it] }
            val origLang = obj["original_language"]?.jsonPrimitive?.contentOrNull
            MediaItem(
                id = "tmdb:$tmdbId",
                sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                type = MediaType.MOVIE,
                title = title,
                year = releaseDate.take(4).toIntOrNull(),
                posterUrl = posterPath?.let { "https://image.tmdb.org/t/p/w342$it" },
                backdropUrl = "https://image.tmdb.org/t/p/w1280$backdropPath",
                overview = obj["overview"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank {
                    if (isFrench) "Sortie le ${formatShortDate(releaseDate, true)}" else "Releasing ${formatShortDate(releaseDate)}"
                },
                genres = genres,
                tmdbId = tmdbId.toString(),
                releaseDate = releaseDate,
                isUnreleased = true,
                isNewSeason = false,
                isDocumentary = 99 in genreIds,
                isAnime = (16 in genreIds) && origLang.equals("ja", ignoreCase = true),
                originalLanguage = origLang,
            )
        }
    } catch (_: Throwable) {
        emptyList()
    }

    internal fun parseTmdbUpcomingNewShows(body: String, todayIso: String, isFrench: Boolean = false): List<MediaItem> = try {
        val root = json.parseToJsonElement(body) as? JsonObject ?: return emptyList()
        val results = root["results"] as? JsonArray ?: return emptyList()
        results.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val tmdbId = obj["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val title = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val backdropPath = obj["backdrop_path"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("/") }
                ?: return@mapNotNull null
            val firstAir = obj["first_air_date"]?.jsonPrimitive?.contentOrNull?.take(10)
                ?.takeIf { it.length == 10 && it > todayIso } ?: return@mapNotNull null
            val popularity = obj["popularity"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            if (popularity < MIN_TMDB_UPCOMING_POPULARITY) return@mapNotNull null
            val posterPath = obj["poster_path"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("/") }
            val genreIds = (obj["genre_ids"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.intOrNull }.orEmpty()
            val genres = genreIds.mapNotNull { TMDB_GENRE_NAMES[it] }
            val origLang = obj["original_language"]?.jsonPrimitive?.contentOrNull
            MediaItem(
                id = "tmdb:$tmdbId",
                sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                type = MediaType.SERIES,
                title = title,
                year = firstAir.take(4).toIntOrNull(),
                posterUrl = posterPath?.let { "https://image.tmdb.org/t/p/w342$it" },
                backdropUrl = "https://image.tmdb.org/t/p/w1280$backdropPath",
                overview = obj["overview"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank {
                    if (isFrench) "Première le ${formatShortDate(firstAir, true)}" else "Premiering ${formatShortDate(firstAir)}"
                },
                genres = genres,
                tmdbId = tmdbId.toString(),
                releaseDate = firstAir,
                isUnreleased = true,
                isNewSeason = false,
                isDocumentary = 99 in genreIds,
                isAnime = (16 in genreIds) && origLang.equals("ja", ignoreCase = true),
                originalLanguage = origLang,
            )
        }
    } catch (_: Throwable) {
        emptyList()
    }

    private fun parseTmdbReturningShowCandidates(body: String): List<MediaItem> = try {
        val root = json.parseToJsonElement(body) as? JsonObject ?: return emptyList()
        val results = root["results"] as? JsonArray ?: return emptyList()
        results.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val tmdbId = obj["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val title = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val backdropPath = obj["backdrop_path"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("/") }
                ?: return@mapNotNull null
            val voteCount = obj["vote_count"]?.jsonPrimitive?.intOrNull ?: 0
            val popularity = obj["popularity"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            if (voteCount < 100 || popularity < MIN_TMDB_UPCOMING_POPULARITY) return@mapNotNull null
            val posterPath = obj["poster_path"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("/") }
            val genreIds = (obj["genre_ids"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.intOrNull }.orEmpty()
            val genres = genreIds.mapNotNull { TMDB_GENRE_NAMES[it] }
            val origLang = obj["original_language"]?.jsonPrimitive?.contentOrNull
            MediaItem(
                id = "tmdb:$tmdbId",
                sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                type = MediaType.SERIES,
                title = title,
                year = obj["first_air_date"]?.jsonPrimitive?.contentOrNull?.take(4)?.toIntOrNull(),
                posterUrl = posterPath?.let { "https://image.tmdb.org/t/p/w342$it" },
                backdropUrl = "https://image.tmdb.org/t/p/w1280$backdropPath",
                overview = obj["overview"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                genres = genres,
                tmdbId = tmdbId.toString(),
                isDocumentary = 99 in genreIds,
                isAnime = (16 in genreIds) && origLang.equals("ja", ignoreCase = true),
                originalLanguage = origLang,
            )
        }
    } catch (_: Throwable) {
        emptyList()
    }

    private suspend fun verifyReturningShowsNextEpisode(
        base: String,
        candidates: List<MediaItem>,
        tomorrowIso: String,
        lang: String,
    ): List<MediaItem> = coroutineScope {
        val sem = Semaphore(6)
        candidates.map { candidate ->
            async {
                val tid = candidate.tmdbId ?: return@async null
                val raw = sem.withPermit {
                    getText("$base/v1/tmdb/tv/$tid?language=${urlEncode(lang)}")
                } ?: return@async null
                val root = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return@async null
                val nextEp = root["next_episode_to_air"] as? JsonObject ?: return@async null
                val airDate = nextEp["air_date"]?.jsonPrimitive?.contentOrNull?.take(10)
                    ?.takeIf { it.length == 10 && it >= tomorrowIso } ?: return@async null
                val seasonNum = nextEp["season_number"]?.jsonPrimitive?.intOrNull ?: 0
                val episodeNum = nextEp["episode_number"]?.jsonPrimitive?.intOrNull ?: 0
                val isNewSeason = episodeNum <= 1 && (seasonNum > 1 || (root["number_of_seasons"]?.jsonPrimitive?.intOrNull ?: 0) > 1)
                candidate.copy(
                    releaseDate = airDate,
                    isNewSeason = isNewSeason,
                    isUnreleased = !isNewSeason && episodeNum <= 1,
                    upcomingSeason = seasonNum,
                    upcomingEpisode = episodeNum,
                    badgeLabel = null,
                )
            }
        }.awaitAll().filterNotNull()
    }

    private val upcomingGenreCache = HashMap<String, List<String>>()

    private suspend fun enrichUpcomingGenres(items: List<MediaItem>): List<MediaItem> = coroutineScope {
        val sem = Semaphore(8)
        items.map { item ->
            async {
                if (item.genres.isNotEmpty()) return@async item
                val imdb = item.imdbId?.takeIf { it.startsWith("tt") } ?: return@async item
                val key = "${item.type}:$imdb"
                val genres = upcomingGenreCache[key] ?: sem.withPermit {
                    val seg = if (item.type == MediaType.SERIES) "series" else "movie"
                    val body = getText("https://v3-cinemeta.strem.io/meta/$seg/$imdb.json") ?: return@withPermit emptyList()
                    runCatching {
                        val meta = (json.parseToJsonElement(body) as? JsonObject)?.get("meta") as? JsonObject
                        (meta?.get("genres") as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                    }.getOrDefault(emptyList()).also { if (it.isNotEmpty()) upcomingGenreCache[key] = it }
                }
                if (genres.isEmpty()) item else item.copy(
                    genres = genres,
                    isDocumentary = item.isDocumentary || genres.any { it.equals("Documentary", ignoreCase = true) },
                )
            }
        }.awaitAll()
    }

    /**
     * Splits a TMDB catalog response (`tmdb.latest` or `tmdb.year`) into (recentlyReleased, comingSoon).
     */
    internal fun parseTmdbCatalogSplit(
        body: String,
        mediaType: MediaType,
        todayIso: String,
        isFrench: Boolean = false,
    ): Pair<List<MediaItem>, List<MediaItem>> {
        return try {
            val root = json.parseToJsonElement(body).jsonObject
            val metas = root["metas"]?.jsonArray ?: return emptyList<MediaItem>() to emptyList()
            val released = ArrayList<Triple<Boolean, String, MediaItem>>()
            val future = ArrayList<Pair<String, MediaItem>>()

            for (el in metas) {
                val obj = el.jsonObject
                val id = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "tmdb:no-content" }
                    ?: continue
                val title = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                val poster = StremioAddonProvider.upgradePosterUrl(obj["poster"]?.jsonPrimitive?.contentOrNull)
                    ?: continue
                val imdbId = obj["imdb_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
                    ?: id.takeIf { it.startsWith("tt") }
                val tmdbId = obj["moviedb_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")
                val backdrop = StremioAddonProvider.cleanImageUrl(obj["background"]?.jsonPrimitive?.contentOrNull)
                    ?: imdbId?.let { "https://images.metahub.space/background/medium/$it/img" }
                    ?: poster
                val logo = StremioAddonProvider.cleanImageUrl(obj["logo"]?.jsonPrimitive?.contentOrNull)
                    ?: imdbId?.let { "https://images.metahub.space/logo/medium/$it/img" }
                val releasedIso = obj["released"]?.jsonPrimitive?.contentOrNull?.take(10) ?: ""
                val year = releasedIso.take(4).toIntOrNull()
                    ?: Regex("\\d{4}").find(obj["releaseInfo"]?.jsonPrimitive?.contentOrNull.orEmpty())?.value?.toIntOrNull()
                val rating = obj["imdbRating"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.takeIf { it > 0.0 }
                val overview = obj["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val genres = obj["genres"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()

                val todayYear = todayIso.take(4).toIntOrNull() ?: 2026
                val isFuture = (releasedIso.length == 10 && releasedIso > todayIso) ||
                    (releasedIso.isBlank() && year != null && year > todayYear)
                val item = MediaItem(
                    id = id,
                    sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                    type = mediaType,
                    title = title,
                    year = year,
                    posterUrl = poster,
                    backdropUrl = backdrop,
                    logoUrl = logo,
                    overview = if (isFuture && overview.isBlank()) {
                        if (releasedIso.length == 10) {
                            if (isFrench) "Sortie le ${formatShortDate(releasedIso, true)}" else "Coming ${formatShortDate(releasedIso)}"
                        } else {
                            if (isFrench) "Bientôt" else "Coming Soon"
                        }
                    } else {
                        overview
                    },
                    rating = rating,
                    genres = genres,
                    imdbId = imdbId,
                    tmdbId = tmdbId,
                    releaseDate = releasedIso.takeIf { it.length == 10 },
                    isUnreleased = isFuture,
                )

                if (isFuture) {
                    future.add(releasedIso to item)
                } else {
                    val hasRating = rating != null
                    released.add(Triple(hasRating, releasedIso, item))
                }
            }

            // Show rated recent titles first (descending release date), then newest unrated titles
            val sortedReleased = released
                .sortedWith(
                    compareByDescending<Triple<Boolean, String, MediaItem>> { it.first }
                        .thenByDescending { it.second },
                )
                .map { it.third }
                .distinctBy { it.canonicalKey() }

            val sortedFuture = future
                .sortedBy { it.first }
                .map { it.second }
                .distinctBy { it.canonicalKey() }

            sortedReleased to sortedFuture
        } catch (_: Throwable) {
            emptyList<MediaItem>() to emptyList()
        }
    }

    internal fun buildUpcomingIndex(
        movieCalendarJson: String,
        tvCalendarJson: String,
        todayIso: String,
    ): UpcomingReleaseIndex {
        val moviesByImdb = HashMap<String, UpcomingEntry>()
        val moviesByTmdb = HashMap<String, UpcomingEntry>()
        val moviesByTitle = HashMap<String, UpcomingEntry>()
        val showsByImdb = HashMap<String, UpcomingEntry>()
        val showsByTmdb = HashMap<String, UpcomingEntry>()
        val showsByTitle = HashMap<String, UpcomingEntry>()

        if (movieCalendarJson.isNotBlank()) {
            runCatching { json.parseToJsonElement(movieCalendarJson).jsonArray }.getOrNull()?.forEach { el ->
                val obj = el.jsonObject
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@forEach
                val releaseDate = (obj["release_date"]?.jsonPrimitive?.contentOrNull
                    ?: obj["date"]?.jsonPrimitive?.contentOrNull
                    ?: "").take(10)
                if (releaseDate.length != 10 || releaseDate <= todayIso) return@forEach
                val ids = obj["ids"]?.jsonObject
                val imdbId = ids?.get("imdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
                val tmdbId = ids?.get("tmdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val entry = UpcomingEntry(releaseDate = releaseDate, imdbId = imdbId, tmdbId = tmdbId)
                if (imdbId != null) moviesByImdb[imdbId] = entry
                if (tmdbId != null) moviesByTmdb[tmdbId] = entry
                val nt = SimklClient.normalizeTitle(title)
                if (nt.isNotBlank() && nt !in moviesByTitle) moviesByTitle[nt] = entry
            }
        }

        if (tvCalendarJson.isNotBlank()) {
            runCatching { json.parseToJsonElement(tvCalendarJson).jsonArray }.getOrNull()?.forEach { el ->
                val obj = el.jsonObject
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@forEach
                val premiereDate = resolveUpcomingTvPremiereDate(obj, todayIso) ?: return@forEach
                val ids = obj["ids"]?.jsonObject
                val imdbId = ids?.get("imdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
                val tmdbId = ids?.get("tmdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val entry = UpcomingEntry(releaseDate = premiereDate, imdbId = imdbId, tmdbId = tmdbId)
                if (imdbId != null && imdbId !in showsByImdb) showsByImdb[imdbId] = entry
                if (tmdbId != null && tmdbId !in showsByTmdb) showsByTmdb[tmdbId] = entry
                val nt = SimklClient.normalizeTitle(title)
                if (nt.isNotBlank() && nt !in showsByTitle) showsByTitle[nt] = entry
            }
        }

        return UpcomingReleaseIndex(
            moviesByImdb = moviesByImdb,
            moviesByTmdb = moviesByTmdb,
            moviesByTitle = moviesByTitle,
            showsByImdb = showsByImdb,
            showsByTmdb = showsByTmdb,
            showsByTitle = showsByTitle,
        )
    }

    private fun resolveUpcomingTvPremiereDate(obj: kotlinx.serialization.json.JsonObject, todayIso: String): String? {
        val rawRel = obj["release_date"]?.jsonPrimitive?.contentOrNull?.take(10).orEmpty()
        if (rawRel.length == 10) {
            return rawRel.takeIf { it > todayIso }
        }
        // Simkl often leaves release_date=null for unreleased new shows (e.g. Harry Potter) and sets date on S1E1.
        val ep = obj["episode"]?.jsonObject
        val season = ep?.get("season")?.jsonPrimitive?.intOrNull ?: 0
        val episode = ep?.get("episode")?.jsonPrimitive?.intOrNull ?: 0
        val airDate = obj["date"]?.jsonPrimitive?.contentOrNull?.take(10).orEmpty()
        return if (season == 1 && episode == 1 && airDate.length == 10 && airDate > todayIso) {
            airDate
        } else {
            null
        }
    }

    private fun computeSimklAnticipationScore(obj: kotlinx.serialization.json.JsonObject): Long {
        val ratings = obj["ratings"]?.jsonObject
        val simklVotes = ratings?.get("simkl")?.jsonObject?.get("votes")?.jsonPrimitive?.longOrNull ?: 0L
        val imdbVotes = ratings?.get("imdb")?.jsonObject?.get("votes")?.jsonPrimitive?.longOrNull ?: 0L
        val rank = obj["rank"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 } ?: 0
        val hasImdb = !obj["ids"]?.jsonObject?.get("imdb")?.jsonPrimitive?.contentOrNull.isNullOrBlank()
        // Simkl sets rank=0 for major unreleased blockbusters (Avengers: Doomsday, Dune: Part Three, Harry Potter)
        // while tracking anticipation in ratings.simkl.votes. Prioritize votes strongly!
        val voteScore = simklVotes * 25_000L + imdbVotes * 200L
        val rankScore = when {
            rank in 1..2_500 -> (50_000L - rank * 10L)
            rank in 2_501..25_000 -> (20_000L - (rank - 2_500) / 2L)
            rank > 25_000 -> 1_500L
            else -> 0L
        }
        val imdbBonus = if (hasImdb) 500L else 0L
        return voteScore + rankScore + imdbBonus
    }

    internal fun parseSimklCalendarMovies(body: String, todayIso: String, isFrench: Boolean = false): List<MediaItem> {
        return try {
            val arr = json.parseToJsonElement(body).jsonArray
            val candidates = ArrayList<Triple<Long, String, MediaItem>>()
            for (el in arr) {
                val obj = el.jsonObject
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                val releaseDate = (obj["release_date"]?.jsonPrimitive?.contentOrNull
                    ?: obj["date"]?.jsonPrimitive?.contentOrNull
                    ?: "").take(10)
                if (releaseDate.length != 10 || releaseDate <= todayIso) continue
                val posterSlug = obj["poster"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                val ids = obj["ids"]?.jsonObject
                val simklId = ids?.get("simkl_id")?.jsonPrimitive?.longOrNull
                    ?: ids?.get("simkl")?.jsonPrimitive?.longOrNull
                    ?: 0L
                val imdbId = ids?.get("imdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
                    ?: continue // Require IMDb ID so a real 16:9 backdrop exists and obscure/unlisted titles are excluded
                val tmdbId = ids?.get("tmdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val ratings = obj["ratings"] as? JsonObject
                val simklVotes = (ratings?.get("simkl") as? JsonObject)?.get("votes")?.jsonPrimitive?.longOrNull ?: 0L
                val imdbVotes = (ratings?.get("imdb") as? JsonObject)?.get("votes")?.jsonPrimitive?.longOrNull ?: 0L
                val rank = obj["rank"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 } ?: 0
                // Exclude random/obscure movies with zero anticipation signals
                val isAnticipated = simklVotes >= 2L || imdbVotes >= 100L || rank in 1..25_000
                if (!isAnticipated) continue
                val score = computeSimklAnticipationScore(obj)
                val year = releaseDate.take(4).toIntOrNull()
                val canonicalId = imdbId

                val item = MediaItem(
                    id = canonicalId,
                    sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                    type = MediaType.MOVIE,
                    title = title,
                    year = year,
                    posterUrl = "https://simkl.in/posters/${posterSlug}_m.jpg",
                    backdropUrl = "https://images.metahub.space/background/medium/$imdbId/img",
                    logoUrl = "https://images.metahub.space/logo/medium/$imdbId/img",
                    overview = if (isFrench) {
                        "Sortie le ${formatShortDate(releaseDate, true)}"
                    } else {
                        "Releasing ${formatShortDate(releaseDate)}"
                    },
                    rating = null,
                    imdbId = imdbId,
                    tmdbId = tmdbId,
                    simklId = simklId.takeIf { it > 0L },
                    releaseDate = releaseDate,
                    isUnreleased = true,
                    isNewSeason = false,
                )
                candidates.add(Triple(score, releaseDate, item))
            }
            candidates
                .sortedWith(
                    compareByDescending<Triple<Long, String, MediaItem>> { it.first }
                        .thenBy { it.second },
                )
                .map { it.third }
                .distinctBy { it.canonicalKey() }
                .take(20)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    internal fun parseSimklCalendarTv(body: String, todayIso: String, isFrench: Boolean = false): List<MediaItem> {
        return try {
            val arr = json.parseToJsonElement(body).jsonArray
            val candidates = ArrayList<Triple<Long, String, MediaItem>>()
            for (el in arr) {
                val obj = el.jsonObject
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                val epObj = obj["episode"]?.jsonObject
                val epSeason = epObj?.get("season")?.jsonPrimitive?.intOrNull ?: 0
                val epNum = epObj?.get("episode")?.jsonPrimitive?.intOrNull ?: 0
                val epAirDate = obj["date"]?.jsonPrimitive?.contentOrNull?.take(10).orEmpty()

                val isReturningSeason = epSeason > 1 && epNum == 1 && epAirDate.length == 10 && epAirDate >= todayIso
                val premiereDate = resolveUpcomingTvPremiereDate(obj, todayIso)
                    ?: if (isReturningSeason) epAirDate else null
                    ?: continue
                val posterSlug = obj["poster"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                val ids = obj["ids"]?.jsonObject
                val simklId = ids?.get("simkl_id")?.jsonPrimitive?.longOrNull
                    ?: ids?.get("simkl")?.jsonPrimitive?.longOrNull
                    ?: 0L
                val imdbId = ids?.get("imdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
                    ?: continue // Require IMDb ID so a real 16:9 backdrop exists
                val tmdbId = ids?.get("tmdb")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val ratings = obj["ratings"] as? JsonObject
                val simklVotes = (ratings?.get("simkl") as? JsonObject)?.get("votes")?.jsonPrimitive?.longOrNull ?: 0L
                val imdbVotes = (ratings?.get("imdb") as? JsonObject)?.get("votes")?.jsonPrimitive?.longOrNull ?: 0L
                val rank = obj["rank"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 } ?: 0
                // Exclude random/obscure TV shows: require strong popularity for returning seasons and genuine anticipation for S1 premieres
                val isHighAnticipation = if (isReturningSeason) {
                    simklVotes >= 50L || imdbVotes >= 500L || rank in 1..15_000
                } else {
                    simklVotes >= 5L || imdbVotes >= 100L || rank in 1..25_000
                }
                if (!isHighAnticipation) continue
                val score = computeSimklAnticipationScore(obj)
                val year = premiereDate.take(4).toIntOrNull()
                val canonicalId = imdbId

                val item = MediaItem(
                    id = canonicalId,
                    sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                    type = MediaType.SERIES,
                    title = title,
                    year = year,
                    posterUrl = "https://simkl.in/posters/${posterSlug}_m.jpg",
                    backdropUrl = "https://images.metahub.space/background/medium/$imdbId/img",
                    logoUrl = "https://images.metahub.space/logo/medium/$imdbId/img",
                    overview = if (isReturningSeason) {
                        if (isFrench) {
                            "Saison $epSeason de retour le ${formatShortDate(premiereDate, true)}"
                        } else {
                            "Season $epSeason returning ${formatShortDate(premiereDate)}"
                        }
                    } else {
                        if (isFrench) {
                            "Première le ${formatShortDate(premiereDate, true)}"
                        } else {
                            "Premiering ${formatShortDate(premiereDate)}"
                        }
                    },
                    rating = null,
                    imdbId = imdbId,
                    tmdbId = tmdbId,
                    simklId = simklId.takeIf { it > 0L },
                    releaseDate = premiereDate,
                    isUnreleased = !isReturningSeason && premiereDate > todayIso,
                    isNewSeason = isReturningSeason,
                    badgeLabel = null,
                )
                candidates.add(Triple(score, premiereDate, item))
            }
            candidates
                .sortedWith(
                    compareByDescending<Triple<Long, String, MediaItem>> { it.first }
                        .thenBy { it.second },
                )
                .map { it.third }
                .distinctBy { it.canonicalKey() }
                .take(16)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun mergeComingSoon(
        anticipatedMovies: List<MediaItem>,
        anticipatedTv: List<MediaItem>,
    ): List<MediaItem> {
        val merged = ArrayList<MediaItem>()
        // Interleave top anticipated movies and returning/premiering hit shows (2 movies : 2 shows)
        var mi = 0
        var ti = 0
        while ((mi < anticipatedMovies.size || ti < anticipatedTv.size) && merged.size < 30) {
            repeat(2) {
                if (mi < anticipatedMovies.size) merged.add(anticipatedMovies[mi++])
            }
            repeat(2) {
                if (ti < anticipatedTv.size) merged.add(anticipatedTv[ti++])
            }
        }
        return merged.distinctBy { "${it.type}:${it.canonicalKey()}" }
    }

    /**
     * Finalizes the Home "Upcoming & Airing Next" candidates after anticipation filtering:
     * excludes TBA/missing or already-past dates, caps to [limit] top-anticipated titles, and sorts
     * strictly in ascending chronological order (closest upcoming YYYY-MM-DD date -> latest).
     */
    internal fun finalizeUpcomingRow(
        candidates: List<MediaItem>,
        todayIso: String = localDateIsoToday(),
        limit: Int = 24,
    ): List<MediaItem> {
        val validUpcoming = candidates
            .distinctBy { "${it.type}:${it.canonicalKey()}" }
            .filter { item ->
                val rel = item.releaseDate
                SimklClient.isValidIsoDate(rel) && (rel ?: "") >= todayIso
            }
            .take(limit)
        return SimklClient.sortUpcomingChronologically(
            items = validUpcoming,
            excludeMissingDates = true,
        )
    }

    private suspend fun getText(url: String): String? = try {
        val resp = http.get(url) {
            header("Accept", "application/json")
            header("User-Agent", "Andromeda/1.0.0")
        }
        if (resp.status.isSuccess()) resp.bodyAsText() else null
    } catch (_: Throwable) {
        null
    }

    companion object {
        private const val MIN_TMDB_UPCOMING_POPULARITY = 12.0

        private val TMDB_GENRE_NAMES: Map<Int, String> = mapOf(
            28 to "Action", 12 to "Adventure", 16 to "Animation", 35 to "Comedy",
            80 to "Crime", 99 to "Documentary", 18 to "Drama", 10751 to "Family",
            14 to "Fantasy", 36 to "History", 27 to "Horror", 10402 to "Music",
            9648 to "Mystery", 10749 to "Romance", 878 to "Science Fiction",
            53 to "Thriller", 10752 to "War", 37 to "Western",
            10759 to "Action & Adventure", 10762 to "Kids", 10763 to "News",
            10764 to "Reality", 10765 to "Sci-Fi & Fantasy", 10766 to "Soap",
            10767 to "Talk", 10768 to "War & Politics",
        )

        private val MONTHS = arrayOf(
            "Jan", "Feb", "Mar", "Apr", "May", "Jun",
            "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
        )

        private val MONTHS_FR = arrayOf(
            "janv.", "févr.", "mars", "avr.", "mai", "juin",
            "juil.", "août", "sept.", "oct.", "nov.", "déc.",
        )

        fun nextDayIso(isoDate: String): String {
            if (isoDate.length < 10) return isoDate
            var y = isoDate.substring(0, 4).toIntOrNull() ?: return isoDate
            var m = isoDate.substring(5, 7).toIntOrNull() ?: return isoDate
            var d = isoDate.substring(8, 10).toIntOrNull() ?: return isoDate
            val leap = (y % 4 == 0 && y % 100 != 0) || (y % 400 == 0)
            val daysInMonth = when (m) {
                1, 3, 5, 7, 8, 10, 12 -> 31
                4, 6, 9, 11 -> 30
                2 -> if (leap) 29 else 28
                else -> 30
            }
            d++
            if (d > daysInMonth) {
                d = 1
                m++
                if (m > 12) {
                    m = 1
                    y++
                }
            }
            return "${y.toString().padStart(4, '0')}-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
        }

        fun formatShortDate(isoDate: String, isFrench: Boolean = false): String {
            if (isoDate.length < 10) return isoDate
            val y = isoDate.substring(0, 4)
            val m = isoDate.substring(5, 7).toIntOrNull() ?: return isoDate
            val d = isoDate.substring(8, 10).toIntOrNull() ?: return isoDate
            if (isFrench) {
                val monFr = MONTHS_FR.getOrNull(m - 1) ?: return isoDate
                return "$d $monFr $y"
            }
            val mon = MONTHS.getOrNull(m - 1) ?: return isoDate
            return "$mon $d, $y"
        }

        fun formatCompactMonthDay(isoDate: String?, isFrench: Boolean = false): String? {
            if (isoDate == null || isoDate.length < 10) return null
            val m = isoDate.substring(5, 7).toIntOrNull() ?: return null
            val d = isoDate.substring(8, 10).toIntOrNull() ?: return null
            if (isFrench) {
                val monFr = MONTHS_FR.getOrNull(m - 1)?.uppercase() ?: return null
                return "$d $monFr"
            }
            val mon = MONTHS.getOrNull(m - 1)?.uppercase() ?: return null
            return "$mon $d"
        }
    }
}
