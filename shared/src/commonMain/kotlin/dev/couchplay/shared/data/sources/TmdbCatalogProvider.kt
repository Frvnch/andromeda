package dev.couchplay.shared.data.sources

import dev.couchplay.shared.data.cloud.CloudAccountClient
import dev.couchplay.shared.data.storage.LocalProfileStore
import dev.couchplay.shared.model.CastMember
import dev.couchplay.shared.model.CatalogRow
import dev.couchplay.shared.model.ContentCategory
import dev.couchplay.shared.model.CustomHomeRow
import dev.couchplay.shared.model.CustomRowMediaType
import dev.couchplay.shared.model.HiddenCatalogRegistry
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.WAR_MACHINE_SEQUEL_TMDB_ID
import dev.couchplay.shared.model.isFutureUnreleased
import dev.couchplay.shared.model.isHiddenCatalogPlaceholder
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.MovieCollectionInfo
import dev.couchplay.shared.model.PersonFilmography
import dev.couchplay.shared.model.Season
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.model.WatchedIndex
import dev.couchplay.shared.platform.createPlatformHttpClient
import dev.couchplay.shared.platform.currentTimeMillis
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
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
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
import kotlinx.serialization.json.put
import kotlin.math.abs

enum class DiscoverMediaFilter {
    ALL,
    MOVIES,
    TV_SHOWS,
    NETWORKS_STUDIOS,
}

enum class DiscoverSortOption(val movieParam: String, val tvParam: String) {
    MOST_POPULAR("popularity.desc", "popularity.desc"),
    TOP_RATED("vote_average.desc", "vote_average.desc"),
    TRENDING("popularity.desc", "popularity.desc"),
    NEWEST("primary_release_date.desc", "first_air_date.desc"),
    SHORTEST_RUNTIME("popularity.desc", "popularity.desc"),
    TITLE_AZ("title.asc", "name.asc"),
}

enum class DiscoverMoodFilter(val id: String) {
    UNDER_95_MINS("under_95"),
    ACCLAIMED_8_PLUS("acclaimed_8"),
    HIDDEN_GEMS("hidden_gems"),
}

enum class DiscoverDecadeFilter(
    val id: String,
    val label: String,
    val startDate: String,
    val endDate: String,
    val startYear: Int,
    val endYear: Int,
) {
    D_2020S("decade_2020s", "2020s", "2020-01-01", "2029-12-31", 2020, 2029),
    D_2010S("decade_2010s", "2010s", "2010-01-01", "2019-12-31", 2010, 2019),
    D_2000S("decade_2000s", "2000s", "2000-01-01", "2009-12-31", 2000, 2009),
    D_1990S("decade_90s", "90s", "1990-01-01", "1999-12-31", 1990, 1999),
    D_1980S("decade_80s", "80s", "1980-01-01", "1989-12-31", 1980, 1989),
}

data class StreamingServiceChip(
    val id: String,
    val name: String,
    val tmdbProviderIds: String,
    val watchRegion: String = "CA",
    val accentHex: Long,
    val monogram: String = "",
)

data class DiscoverCountryOption(
    val code: String,
    val nameEn: String,
    val nameFr: String,
)

data class DiscoverLanguageOption(
    val code: String,
    val nameEn: String,
    val nameFr: String,
)

sealed interface DiscoverYearFilter {
    val cacheKey: String
    val startDate: String?
    val endDate: String?
    val startYear: Int?
    val endYear: Int?

    data class ExactYear(val year: Int) : DiscoverYearFilter {
        override val cacheKey: String = "y_$year"
        override val startDate: String = "$year-01-01"
        override val endDate: String = "$year-12-31"
        override val startYear: Int = year
        override val endYear: Int = year
    }

    data class Decade(val decadeStart: Int) : DiscoverYearFilter {
        override val cacheKey: String = "d_${decadeStart}s"
        override val startDate: String = "$decadeStart-01-01"
        override val endDate: String = "${decadeStart + 9}-12-31"
        override val startYear: Int = decadeStart
        override val endYear: Int = decadeStart + 9
    }

    data object Before1970 : DiscoverYearFilter {
        override val cacheKey: String = "before_1970"
        override val startDate: String? = null
        override val endDate: String = "1969-12-31"
        override val startYear: Int? = null
        override val endYear: Int = 1969
    }
}

enum class BrandKind {
    NETWORK,
    STUDIO,
}

enum class BrandMediaFilter {
    ALL,
    MOVIES,
    TV_SHOWS,
}

data class BrandEntity(
    val id: String,
    val name: String,
    val kind: BrandKind,
    val tmdbNetworkId: Int? = null,
    val extraTmdbNetworkIds: List<Int> = emptyList(),
    val tmdbWatchProviderId: Int? = null,
    val extraTmdbWatchProviderIds: List<Int> = emptyList(),
    val tmdbCompanyId: Int? = null,
    val extraTmdbCompanyIds: List<Int> = emptyList(),
    val tvQuery: Map<String, String> = emptyMap(),
    val movieQuery: Map<String, String> = emptyMap(),
    val streamingCatalogSlug: String? = null,
    val justWatchPackages: List<String> = emptyList(),
    val wikidataQid: String? = null,
    val accentHex: Long,
    val monogram: String,
    val tintLogoWhite: Boolean = true,
) {
    val effectiveTvQuery: Map<String, String>
        get() {
            if (tvQuery.isNotEmpty()) return tvQuery
            return when {
                kind == BrandKind.NETWORK && tmdbNetworkId != null -> {
                    val ids = (listOf(tmdbNetworkId) + extraTmdbNetworkIds).distinct()
                    mapOf("with_networks" to ids.joinToString("|"))
                }
                tmdbWatchProviderId != null -> {
                    val ids = (listOf(tmdbWatchProviderId) + extraTmdbWatchProviderIds).distinct()
                    mapOf(
                        "with_watch_providers" to ids.joinToString("|"),
                        "watch_region" to "US",
                        "with_watch_monetization_types" to "flatrate",
                    )
                }
                tmdbCompanyId != null -> {
                    val ids = (listOf(tmdbCompanyId) + extraTmdbCompanyIds).distinct()
                    mapOf("with_companies" to ids.joinToString("|"))
                }
                else -> emptyMap()
            }
        }

    val effectiveMovieQuery: Map<String, String>
        get() {
            if (movieQuery.isNotEmpty()) return movieQuery
            // Never send with_networks to /discover/movie!
            return when {
                kind == BrandKind.STUDIO && tmdbCompanyId != null -> {
                    val ids = (listOf(tmdbCompanyId) + extraTmdbCompanyIds).distinct()
                    mapOf("with_companies" to ids.joinToString("|"))
                }
                tmdbWatchProviderId != null -> {
                    val ids = (listOf(tmdbWatchProviderId) + extraTmdbWatchProviderIds).distinct()
                    mapOf(
                        "with_watch_providers" to ids.joinToString("|"),
                        "watch_region" to "US",
                        "with_watch_monetization_types" to "flatrate",
                    )
                }
                tmdbCompanyId != null -> {
                    val ids = (listOf(tmdbCompanyId) + extraTmdbCompanyIds).distinct()
                    mapOf("with_companies" to ids.joinToString("|"))
                }
                else -> emptyMap()
            }
        }

    val supportsMovies: Boolean get() = effectiveMovieQuery.isNotEmpty()
    val supportsTv: Boolean get() = effectiveTvQuery.isNotEmpty()

    val supportsMoviesAndTv: Boolean
        get() = supportsMovies && supportsTv

    val defaultMediaFilter: BrandMediaFilter
        get() = when {
            kind == BrandKind.STUDIO && supportsMovies -> BrandMediaFilter.MOVIES
            supportsMovies && supportsTv -> BrandMediaFilter.ALL
            supportsTv -> BrandMediaFilter.TV_SHOWS
            else -> BrandMediaFilter.MOVIES
        }
}

data class TmdbGenreChip(
    val id: Int,
    val nameEn: String,
    val nameFr: String,
    val elfhostedName: String,
)

/**
 * Live TMDB Catalog engine powering:
 * - Home "Trending Today" Hero Carousel + Home thematic rows
 * - Movies (8 rows), TV Series (7 rows), Documentaries (6 rows) with 12-24h page-depth rotation (pages 1..5)
 * - Discover Live TMDB Catalog (24 genres, All/Movies/TV Shows/Networks & Studios, sorting, infinite pagination)
 * - Automatic IMDb daily dataset rating overlay via Andromeda Cloud (`/v1/ratings/imdb`)
 *
 * Uses Andromeda Cloud's authenticated `/v1/tmdb/...` v3 proxy when configured, with seamless
 * fallback to `tmdb.elfhosted.com` so browsing works with zero manual key setup.
 */
class TmdbCatalogProvider(
    private val http: HttpClient = createPlatformHttpClient(),
    private val cloudClient: CloudAccountClient = CloudAccountClient(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val fallbackAddon = StremioAddonProvider(
        id = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
        name = "TMDB",
        rawBaseUrl = LocalProfileStore.BUILTIN_TMDB_URL,
        http = http,
    )
    private val fallbackAddonFr = StremioAddonProvider(
        id = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
        name = "TMDB",
        rawBaseUrl = LocalProfileStore.localizedTmdbAddonUrl(LocalProfileStore.BUILTIN_TMDB_URL, "fr-FR"),
        http = http,
    )
    private fun fallbackAddonFor(lang: String): StremioAddonProvider =
        if (lang.startsWith("fr", ignoreCase = true)) fallbackAddonFr else fallbackAddon
    private val cinemetaAddon = StremioAddonProvider(
        id = "cinemeta_doc_verified",
        name = "Cinemeta",
        rawBaseUrl = "https://v3-cinemeta.strem.io",
        http = http,
    )

    // Cache resolved TMDB /3/search/keyword IDs so numeric IDs are NEVER guessed or hardcoded
    private val keywordCacheMutex = Mutex()
    private val resolvedKeywordIdCache = LinkedHashMap<String, Int?>()
    private val docPoolCacheMutex = Mutex()
    private var cachedCinemetaDocPool: Pair<Long, List<MediaItem>>? = null
    private data class CursorPagedPool(
        val savedAtMs: Long,
        val items: List<MediaItem>,
        val endCursor: String?,
        val hasNextPage: Boolean,
    )

    data class PagedMediaResult(
        val items: List<MediaItem>,
        val hasMore: Boolean,
    )

    data class DetailExtrasResult(
        val tmdbId: String? = null,
        val runtimeMinutes: Int? = null,
        val castMembers: List<CastMember> = emptyList(),
        val collection: MovieCollectionInfo? = null,
        val similarItems: List<MediaItem> = emptyList(),
        val showStatus: String? = null,
        val firstAirDate: String? = null,
        val isTheatricalOnly: Boolean = false,
        val theatricalHomeRelease: TheatricalMovieHomeReleaseInfo = TheatricalMovieHomeReleaseInfo(),
    )

    private val theatricalHomeReleaseCacheMutex = Mutex()
    private val theatricalHomeReleaseCache = LinkedHashMap<String, TheatricalMovieHomeReleaseInfo>()

    private val brandLogoCacheMutex = Mutex()
    private val brandLogoUrlCache = HashMap<String, String>()
    private val brandFallbackCacheMutex = Mutex()
    private val brandFallbackCatalogCache = LinkedHashMap<String, Pair<Long, List<MediaItem>>>()
    private val quebecFallbackCacheMutex = Mutex()
    private val quebecFallbackCache = LinkedHashMap<String, CursorPagedPool>()
    private val detailExtrasCacheMutex = Mutex()
    private val detailExtrasCache = LinkedHashMap<String, DetailExtrasResult>()
    private val movieDetailBackdropCacheMutex = Mutex()
    private val movieDetailBackdropCache = LinkedHashMap<String, List<String>>()
    private val collectionCacheMutex = Mutex()
    private val collectionCache = LinkedHashMap<String, MovieCollectionInfo>()
    private val personCacheMutex = Mutex()
    private val personFilmographyCache = LinkedHashMap<String, PersonFilmography>()
    private val expectedRuntimeCacheMutex = Mutex()
    private val expectedRuntimeCache = LinkedHashMap<String, Int>()

    private fun <K, V> putBounded(map: LinkedHashMap<K, V>, key: K, value: V, maxSize: Int) {
        if (map.containsKey(key)) {
            map.remove(key)
        } else {
            while (map.size >= maxSize) {
                val oldest = map.keys.firstOrNull() ?: break
                map.remove(oldest)
            }
        }
        map[key] = value
    }

    suspend fun trimReloadableCaches() {
        docPoolCacheMutex.withLock { cachedCinemetaDocPool = null }
        brandFallbackCacheMutex.withLock { brandFallbackCatalogCache.clear() }
        quebecFallbackCacheMutex.withLock { quebecFallbackCache.clear() }
        detailExtrasCacheMutex.withLock { detailExtrasCache.clear() }
        movieDetailBackdropCacheMutex.withLock { movieDetailBackdropCache.clear() }
        collectionCacheMutex.withLock { collectionCache.clear() }
        personCacheMutex.withLock { personFilmographyCache.clear() }
    }

    suspend fun clearLanguageCaches() {
        brandFallbackCacheMutex.withLock { brandFallbackCatalogCache.clear() }
        quebecFallbackCacheMutex.withLock { quebecFallbackCache.clear() }
        detailExtrasCacheMutex.withLock { detailExtrasCache.clear() }
        movieDetailBackdropCacheMutex.withLock { movieDetailBackdropCache.clear() }
        collectionCacheMutex.withLock { collectionCache.clear() }
        personCacheMutex.withLock { personFilmographyCache.clear() }
    }

    data class CategoryRowDef(
        val id: String,
        val titleEn: String,
        val titleFr: String,
        val mediaType: MediaType,
        val tmdbPath: String,
        val tmdbQuery: Map<String, String> = emptyMap(),
        val fallbackGenre: String? = null,
        val requiresAnimation: Boolean = false,
        val isDocumentary: Boolean = false,
        val maxRotationPages: Int = 5,
        val tmdbKeywordNames: List<String> = emptyList(),
        val secondaryTmdbGenreAnd: String? = null,
        val excludeTmdbGenres: List<String> = emptyList(),
    )

    val movieRowDefs: List<CategoryRowDef> = listOf(
        CategoryRowDef("mov_trending", "Trending Now", "Tendances du moment", MediaType.MOVIE, "/trending/movie/week", maxRotationPages = 3),
        CategoryRowDef("mov_new_digital", "New Digital Releases", "Nouveautés numériques", MediaType.MOVIE, "/discover/movie", mapOf("with_release_type" to "4", "sort_by" to "popularity.desc", "vote_count.gte" to "25"), maxRotationPages = 3),
        CategoryRowDef("mov_top_rated", "Top Rated", "Les mieux notés", MediaType.MOVIE, "/discover/movie", mapOf("sort_by" to "vote_average.desc", "vote_count.gte" to "500"), maxRotationPages = 5),
        CategoryRowDef("mov_critically_acclaimed", "Critically Acclaimed", "Acclamés par la critique", MediaType.MOVIE, "/discover/movie", mapOf("sort_by" to "vote_average.desc", "vote_count.gte" to "1500", "vote_average.gte" to "7.6"), fallbackGenre = "Drama"),
        CategoryRowDef("mov_action_thriller", "Action & Thriller", "Action & Thriller", MediaType.MOVIE, "/discover/movie", mapOf("with_genres" to "28,53", "vote_count.gte" to "200"), fallbackGenre = "Action"),
        CategoryRowDef("mov_scifi_fantasy", "Sci-Fi & Fantasy", "Science-Fiction & Fantastique", MediaType.MOVIE, "/discover/movie", mapOf("with_genres" to "878,14", "vote_count.gte" to "200"), fallbackGenre = "Science Fiction"),
        CategoryRowDef("mov_comedy", "Comedy", "Comédie", MediaType.MOVIE, "/discover/movie", mapOf("with_genres" to "35", "vote_count.gte" to "200"), fallbackGenre = "Comedy"),
        CategoryRowDef("mov_family_animation", "Family & Animation", "Famille & Animation", MediaType.MOVIE, "/discover/movie", mapOf("with_genres" to "10751,16", "vote_count.gte" to "150"), fallbackGenre = "Animation", requiresAnimation = true),
        CategoryRowDef("mov_horror_mystery", "Horror & Mystery", "Horreur & Mystère", MediaType.MOVIE, "/discover/movie", mapOf("with_genres" to "27,9648", "vote_count.gte" to "150"), fallbackGenre = "Horror"),
    )

    val tvRowDefs: List<CategoryRowDef> = listOf(
        CategoryRowDef("tv_trending", "Trending Now", "Tendances du moment", MediaType.SERIES, "/trending/tv/week", maxRotationPages = 3),
        CategoryRowDef("tv_airing_this_week", "Airing This Week", "Diffusées cette semaine", MediaType.SERIES, "/tv/on_the_air", maxRotationPages = 3),
        CategoryRowDef("tv_top_dramas", "Top Rated", "Les mieux notées", MediaType.SERIES, "/discover/tv", mapOf("sort_by" to "vote_average.desc", "vote_count.gte" to "250"), fallbackGenre = "Drama"),
        CategoryRowDef("tv_critically_acclaimed", "Critically Acclaimed", "Acclamées par la critique", MediaType.SERIES, "/discover/tv", mapOf("sort_by" to "vote_average.desc", "vote_count.gte" to "500", "vote_average.gte" to "8.0"), fallbackGenre = "Drama"),
        CategoryRowDef("tv_scifi_fantasy", "Sci-Fi & Fantasy", "Science-Fiction & Fantastique", MediaType.SERIES, "/discover/tv", mapOf("with_genres" to "10765", "vote_count.gte" to "150"), fallbackGenre = "Sci-Fi & Fantasy"),
        CategoryRowDef("tv_crime_mystery", "Crime & Mystery", "Crime & Mystère", MediaType.SERIES, "/discover/tv", mapOf("with_genres" to "80,9648", "vote_count.gte" to "150"), fallbackGenre = "Crime"),
        CategoryRowDef("tv_comedy_sitcoms", "Comedy & Sitcoms", "Comédies & Sitcoms", MediaType.SERIES, "/discover/tv", mapOf("with_genres" to "35", "vote_count.gte" to "150"), fallbackGenre = "Comedy"),
        CategoryRowDef("tv_miniseries", "Miniseries / Limited Series", "Mini-séries", MediaType.SERIES, "/discover/tv", mapOf("with_type" to "2", "sort_by" to "vote_average.desc", "vote_count.gte" to "100"), fallbackGenre = "Drama"),
    )

    /**
     * Strictly filtered Documentary sub-categories (SPEC §6 + Bug 3 fix):
     * - Always enforces Documentary genre `99` via `,` (AND) logic — NEVER `|` (OR) in `with_genres`.
     * - Resolves real TMDB keyword IDs dynamically via `/3/search/keyword` (cached; never hardcoded/guessed).
     * - Never maps Science & Tech to Sci-Fi (`878`) — explicitly excludes `878`.
     * - Never falls back to unfiltered generic `with_genres=99` for topic rows.
     */
    val documentaryRowDefs: List<CategoryRowDef> = listOf(
        CategoryRowDef(
            id = "doc_trending",
            titleEn = "Trending Documentaries",
            titleFr = "Documentaires tendances",
            mediaType = MediaType.MOVIE,
            tmdbPath = "/discover/movie",
            tmdbQuery = mapOf("with_genres" to "99", "sort_by" to "popularity.desc", "vote_count.gte" to "40"),
            isDocumentary = true,
            maxRotationPages = 3,
        ),
        CategoryRowDef(
            id = "doc_true_crime",
            titleEn = "True Crime",
            titleFr = "Affaires criminelles",
            mediaType = MediaType.SERIES,
            tmdbPath = "/discover/tv",
            tmdbQuery = mapOf("with_genres" to "99,80", "sort_by" to "popularity.desc"),
            isDocumentary = true,
            maxRotationPages = 3,
            tmdbKeywordNames = listOf("true crime", "serial killer", "murder", "crime"),
            secondaryTmdbGenreAnd = "99,80",
        ),
        CategoryRowDef(
            id = "doc_nature_wildlife",
            titleEn = "Nature & Wildlife",
            titleFr = "Nature & Faune",
            mediaType = MediaType.MOVIE,
            tmdbPath = "/discover/movie",
            tmdbQuery = mapOf("with_genres" to "99", "sort_by" to "popularity.desc"),
            isDocumentary = true,
            maxRotationPages = 3,
            tmdbKeywordNames = listOf("nature", "wildlife", "animals", "ocean", "earth"),
            excludeTmdbGenres = listOf("80"),
        ),
        CategoryRowDef(
            id = "doc_history_bio",
            titleEn = "History & Biographies",
            titleFr = "Histoire & Biographies",
            mediaType = MediaType.MOVIE,
            tmdbPath = "/discover/movie",
            tmdbQuery = mapOf("with_genres" to "99,36", "sort_by" to "popularity.desc"),
            isDocumentary = true,
            maxRotationPages = 3,
            tmdbKeywordNames = listOf("biography", "history", "historical", "world war"),
            secondaryTmdbGenreAnd = "99,36",
            excludeTmdbGenres = listOf("80"),
        ),
        CategoryRowDef(
            id = "doc_science_tech",
            titleEn = "Science & Tech",
            titleFr = "Science & Technologie",
            mediaType = MediaType.MOVIE,
            tmdbPath = "/discover/movie",
            tmdbQuery = mapOf("with_genres" to "99", "sort_by" to "popularity.desc"),
            isDocumentary = true,
            maxRotationPages = 3,
            tmdbKeywordNames = listOf("science", "technology", "space", "astronomy", "physics", "artificial intelligence"),
            excludeTmdbGenres = listOf("878", "80"),
        ),
        CategoryRowDef(
            id = "doc_sports",
            titleEn = "Sports",
            titleFr = "Sports",
            mediaType = MediaType.MOVIE,
            tmdbPath = "/discover/movie",
            tmdbQuery = mapOf("with_genres" to "99", "sort_by" to "popularity.desc"),
            isDocumentary = true,
            maxRotationPages = 3,
            tmdbKeywordNames = listOf("sports", "athlete", "football", "basketball", "hockey", "formula 1", "olympics"),
            excludeTmdbGenres = listOf("80"),
        ),
    )

    fun rotatedPageFor(rowId: String, maxPages: Int, shuffleNonce: Int = 0): Int {
        // Rotate every hour (instead of every 12h) so Home and Discover rows stay noticeably fresher.
        val bucket1h = (currentTimeMillis() / (60L * 60L * 1000L)).toInt()
        val hash = (rowId.hashCode() * 31) xor (bucket1h * 19) xor (shuffleNonce * 13)
        val safeHash = if (hash == Int.MIN_VALUE) 0 else abs(hash)
        return (safeHash % maxPages.coerceAtLeast(1)) + 1
    }

    suspend fun loadTrendingTodayHero(
        cloudBaseUrl: String,
        prefs: UserPreferences,
    ): List<MediaItem> = withContext(Dispatchers.Default) {
        val lang = prefs.tmdbLanguageTag()
        val v3 = fetchTmdbV3List(
            cloudBaseUrl = cloudBaseUrl,
            path = "/trending/all/day",
            params = mapOf("language" to lang, "page" to "1"),
            defaultType = null,
        )
        val raw = if (v3.isNotEmpty()) {
            v3
        } else {
            val addon = fallbackAddonFor(lang)
            val mov = runCatching { addon.getCatalogPage("tmdb.top", MediaType.MOVIE, null, 0) }.getOrDefault(emptyList())
            val tv = runCatching { addon.getCatalogPage("tmdb.top", MediaType.SERIES, null, 0) }.getOrDefault(emptyList())
            interleaveLists(mov, tv)
        }
        val filtered = filterByPreferences(raw, prefs)
            .filter { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }
            .distinctBy { "${it.type}:${it.canonicalKey()}" }
            .take(8)
        overlayImdbRatings(cloudBaseUrl, filtered)
    }

    suspend fun loadCategoryRows(
        category: ContentCategory,
        cloudBaseUrl: String,
        prefs: UserPreferences,
        shuffleNonce: Int = 0,
        providerId: String? = null,
    ): List<CatalogRow> = coroutineScope {
        if (category == ContentCategory.DOCUMENTARY) {
            return@coroutineScope loadDocumentaryRows(cloudBaseUrl, prefs, shuffleNonce)
        }
        val isFrench = prefs.uiLanguage.equals("fr", ignoreCase = true)
        val selectedProvider = providerId?.let { streamingServiceById(it) }
        val defs = when (category) {
            ContentCategory.MOVIES -> movieRowDefs.filter {
                !it.requiresAnimation || prefs.isCategoryEnabled(ContentCategory.ANIMATION)
            }
            ContentCategory.TV_SERIES -> tvRowDefs
            else -> emptyList()
        }

        if (selectedProvider != null && (category == ContentCategory.MOVIES || category == ContentCategory.TV_SERIES)) {
            val mediaType = if (category == ContentCategory.MOVIES) MediaType.MOVIE else MediaType.SERIES
            val mediaFilter = if (category == ContentCategory.MOVIES) DiscoverMediaFilter.MOVIES else DiscoverMediaFilter.TV_SHOWS
            val providerDefs = listOf(
                Triple(
                    "provider_${selectedProvider.id}_${mediaType.name.lowercase()}_popular",
                    if (isFrench) "Populaire sur ${selectedProvider.name}" else "Popular on ${selectedProvider.name}",
                    DiscoverSortOption.MOST_POPULAR,
                ),
                Triple(
                    "provider_${selectedProvider.id}_${mediaType.name.lowercase()}_top_rated",
                    if (isFrench) "Mieux notés sur ${selectedProvider.name}" else "Top Rated on ${selectedProvider.name}",
                    DiscoverSortOption.TOP_RATED,
                ),
                Triple(
                    "provider_${selectedProvider.id}_${mediaType.name.lowercase()}_newest",
                    if (isFrench) "Nouveautés sur ${selectedProvider.name}" else "New on ${selectedProvider.name}",
                    DiscoverSortOption.NEWEST,
                ),
            )
            return@coroutineScope providerDefs.map { (id, title, sort) ->
                async {
                    val items = loadDiscoverCatalogPaged(
                        mediaFilter = mediaFilter,
                        sortOption = sort,
                        genreId = null,
                        page = 1,
                        cloudBaseUrl = cloudBaseUrl,
                        prefs = prefs,
                        providerId = selectedProvider.id,
                    ).items
                    if (items.isEmpty()) null else CatalogRow(
                        id = id,
                        title = title,
                        sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                        items = items,
                        mediaType = mediaType,
                    )
                }
            }.awaitAll().filterNotNull()
        }

        val rowsDef = defs.map { def ->
            async {
                val page = rotatedPageFor(def.id, def.maxRotationPages, shuffleNonce)
                val items = loadCategoryRowPage(def, page, cloudBaseUrl, prefs)
                if (items.isEmpty()) null else CatalogRow(
                    id = def.id,
                    title = if (isFrench) def.titleFr else def.titleEn,
                    sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                    items = items,
                    mediaType = def.mediaType,
                )
            }
        }

        // Rotating Streaming Charts (2 services rotating per 12h bucket)
        val streamingChartDefs = if (category == ContentCategory.MOVIES || category == ContentCategory.TV_SERIES) {
            val mediaType = if (category == ContentCategory.MOVIES) MediaType.MOVIE else MediaType.SERIES
            val mediaFilter = if (category == ContentCategory.MOVIES) DiscoverMediaFilter.MOVIES else DiscoverMediaFilter.TV_SHOWS
            val startIdx = (rotatedPageFor("streaming_charts_${category.name}", PRIMARY_STREAMING_SERVICES.size, shuffleNonce) - 1)
                .coerceIn(0, PRIMARY_STREAMING_SERVICES.lastIndex)
            val chosenServices = listOf(
                PRIMARY_STREAMING_SERVICES[startIdx],
                PRIMARY_STREAMING_SERVICES[(startIdx + 1) % PRIMARY_STREAMING_SERVICES.size],
            )
            chosenServices.map { service ->
                async {
                    val items = loadDiscoverCatalogPaged(
                        mediaFilter = mediaFilter,
                        sortOption = DiscoverSortOption.MOST_POPULAR,
                        genreId = null,
                        page = 1,
                        cloudBaseUrl = cloudBaseUrl,
                        prefs = prefs,
                        providerId = service.id,
                    ).items
                    if (items.isEmpty()) null else CatalogRow(
                        id = "streaming_chart_${mediaType.name.lowercase()}_${service.id}",
                        title = if (isFrench) "Top sur ${service.name}" else "Top on ${service.name}",
                        sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                        items = items,
                        mediaType = mediaType,
                    )
                }
            }
        } else {
            emptyList()
        }

        val baseRows = rowsDef.awaitAll().filterNotNull()
        val chartRows = streamingChartDefs.awaitAll().filterNotNull()
        if (chartRows.isEmpty()) {
            baseRows
        } else {
            // Insert rotating streaming charts right after Trending / New Digital / Top Rated
            val insertAt = minOf(3, baseRows.size)
            baseRows.take(insertAt) + chartRows + baseRows.drop(insertAt)
        }
    }

    /**
     * Loads all 6 Documentary rows with strict category isolation and cross-row deduplication:
     * 1) When TMDB v3 proxy (`/v1/tmdb/...`) is live & configured: dynamically resolves & caches
     *    real TMDB keyword IDs via `/3/search/keyword` and queries `/discover/movie` + `/discover/tv`
     *    with strict `with_genres=99` (`,` AND logic). Never pads topic rows with generic docs.
     * 2) When TMDB v3 proxy is unconfigured: classifies IMDb-genre-verified Documentaries from
     *    Cinemeta strictly by sub-genre + non-ambiguous topic patterns (zero generic padding).
     * 3) Deduplicates titles across all 6 rows so the same title never repeats across categories.
     */
    suspend fun loadDocumentaryRows(
        cloudBaseUrl: String,
        prefs: UserPreferences,
        shuffleNonce: Int = 0,
    ): List<CatalogRow> = withContext(Dispatchers.Default) {
        val isFrench = prefs.uiLanguage.equals("fr", ignoreCase = true)
        val excludeAnim = !prefs.isCategoryEnabled(ContentCategory.ANIMATION)

        // Probe TMDB v3 availability with Trending Documentaries first (avoids 6x 503 if unconfigured)
        val trendingDef = documentaryRowDefs.first()
        val trendingPage = rotatedPageFor(trendingDef.id, trendingDef.maxRotationPages, shuffleNonce)
        val tmdbTrending = fetchDocumentaryTmdbRow(trendingDef, trendingPage, cloudBaseUrl, prefs)

        val rawByRowId: Map<String, List<MediaItem>> = if (tmdbTrending.isNotEmpty()) {
            coroutineScope {
                val others = documentaryRowDefs.drop(1).map { def ->
                    async {
                        val page = rotatedPageFor(def.id, def.maxRotationPages, shuffleNonce)
                        def.id to fetchDocumentaryTmdbRow(def, page, cloudBaseUrl, prefs)
                    }
                }.awaitAll().toMap()
                buildMap {
                    put(trendingDef.id, tmdbTrending)
                    putAll(others)
                }
            }
        } else {
            // Strict zero-key fallback: never dump unfiltered generic documentaries into topic rows
            val pool = loadVerifiedDocumentaryPool(excludeAnim)
            val bucket = (currentTimeMillis() / (12L * 60L * 60L * 1000L)).toInt()
            val rotOffset = abs((bucket * 7) xor (shuffleNonce * 13))
            classifyDocumentaryPoolByRow(pool, rotationOffset = rotOffset, perRowLimit = 20)
        }

        // Cross-row deduplication: allocate specific topic rows FIRST so Trending never steals
        // flagship True Crime / Sports / Nature / Science / History titles, then preserve display order.
        val allocationOrder = listOf(
            "doc_true_crime",
            "doc_sports",
            "doc_science_tech",
            "doc_nature_wildlife",
            "doc_history_bio",
            "doc_trending",
        )
        val seenAcrossRows = HashSet<String>()
        val dedupedByRowId = HashMap<String, List<MediaItem>>()
        for (rowId in allocationOrder) {
            val candidates = rawByRowId[rowId].orEmpty()
                .let { list -> if (excludeAnim) list.filterNot { it.isAnimationGenre() } else list }
            val unique = ArrayList<MediaItem>(candidates.size)
            for (item in candidates) {
                val key = "${item.type}:${item.canonicalKey()}"
                if (seenAcrossRows.add(key)) {
                    unique.add(item.copy(isDocumentary = true))
                }
            }
            dedupedByRowId[rowId] = overlayImdbRatings(cloudBaseUrl, unique)
        }

        documentaryRowDefs.mapNotNull { def ->
            val items = dedupedByRowId[def.id].orEmpty()
            if (items.isEmpty()) null else CatalogRow(
                id = def.id,
                title = if (isFrench) def.titleFr else def.titleEn,
                sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                items = items,
                mediaType = def.mediaType,
            )
        }
    }

    suspend fun loadDocumentaryRowMorePage(
        rowId: String,
        page: Int,
        cloudBaseUrl: String,
        prefs: UserPreferences,
        existingKeys: Set<String>,
        sortOverride: DiscoverSortOption? = null,
    ): List<MediaItem> = withContext(Dispatchers.Default) {
        val def = documentaryRowDefs.firstOrNull { it.id == rowId } ?: return@withContext emptyList()
        val excludeAnim = !prefs.isCategoryEnabled(ContentCategory.ANIMATION)
        val tmdbItems = fetchDocumentaryTmdbRow(def, page.coerceAtLeast(1), cloudBaseUrl, prefs, sortOverride)
        val candidates = if (tmdbItems.isNotEmpty()) {
            tmdbItems
        } else {
            val pool = loadVerifiedDocumentaryPool(excludeAnim, extraSkipOffset = (page - 1).coerceAtLeast(0) * 50)
            val classified = classifyDocumentaryPoolByRow(pool, rotationOffset = 0, perRowLimit = 40)[rowId].orEmpty()
            if (sortOverride != null) sortItemsLocally(classified, sortOverride) else classified
        }
        val filtered = candidates
            .let { list -> if (excludeAnim) list.filterNot { it.isAnimationGenre() } else list }
            .filter { "${it.type}:${it.canonicalKey()}" !in existingKeys }
            .distinctBy { "${it.type}:${it.canonicalKey()}" }
            .map { it.copy(isDocumentary = true) }
        val rated = overlayImdbRatings(cloudBaseUrl, filtered)
        if (sortOverride != null && sortOverride != DiscoverSortOption.MOST_POPULAR && sortOverride != DiscoverSortOption.TRENDING) {
            sortItemsLocally(rated, sortOverride)
        } else {
            rated
        }
    }

    /**
     * Queries TMDB `/discover/movie` and `/discover/tv` for a Documentary row using strict
     * `with_genres=99` (`,` AND logic) and dynamically resolved `/3/search/keyword` IDs.
     * NEVER pads topic rows with unfiltered generic documentaries.
     */
    private suspend fun fetchDocumentaryTmdbRow(
        def: CategoryRowDef,
        page: Int,
        cloudBaseUrl: String,
        prefs: UserPreferences,
        sortOverride: DiscoverSortOption? = null,
    ): List<MediaItem> = coroutineScope {
        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl)
        if (base.isBlank()) return@coroutineScope emptyList()

        val lang = prefs.tmdbLanguageTag()
        val p = page.coerceAtLeast(1).toString()
        val withoutGenres = buildList {
            addAll(def.excludeTmdbGenres)
            if (!prefs.isCategoryEnabled(ContentCategory.ANIMATION) && !def.requiresAnimation) add("16")
        }.distinct().joinToString(",")

        fun applyDocSort(params: LinkedHashMap<String, String>, type: MediaType) {
            if (sortOverride != null) {
                applyDiscoverSortParams(params, type, sortOverride, isScoped = true)
            } else {
                params["sort_by"] = "popularity.desc"
            }
        }

        if (def.id == "doc_trending") {
            val movieParams = LinkedHashMap<String, String>().apply {
                put("with_genres", "99")
                put("vote_count.gte", "40")
                put("language", lang)
                put("page", p)
                if (withoutGenres.isNotBlank()) put("without_genres", withoutGenres)
                applyDocSort(this, MediaType.MOVIE)
            }
            val tvParams = LinkedHashMap<String, String>().apply {
                put("with_genres", "99")
                put("vote_count.gte", "25")
                put("language", lang)
                put("page", p)
                if (withoutGenres.isNotBlank()) put("without_genres", withoutGenres)
                applyDocSort(this, MediaType.SERIES)
            }
            val mDef = async { fetchTmdbV3List(cloudBaseUrl, "/discover/movie", movieParams, MediaType.MOVIE) }
            val tDef = async { fetchTmdbV3List(cloudBaseUrl, "/discover/tv", tvParams, MediaType.SERIES) }
            return@coroutineScope interleaveLists(mDef.await(), tDef.await())
                .distinctBy { "${it.type}:${it.canonicalKey()}" }
                .map { it.copy(isDocumentary = true) }
        }

        // Resolve real TMDB keyword IDs via /3/search/keyword (cached; never hardcoded)
        val resolvedKeywordIds = if (def.tmdbKeywordNames.isNotEmpty()) {
            resolveTmdbKeywordIds(cloudBaseUrl, def.tmdbKeywordNames)
        } else {
            emptyList()
        }

        val deferreds = ArrayList<kotlinx.coroutines.Deferred<List<MediaItem>>>()

        // 1) Strict Documentary AND secondary genre (e.g., 99,80 for True Crime; 99,36 for History)
        if (!def.secondaryTmdbGenreAnd.isNullOrBlank()) {
            val genreAnd = def.secondaryTmdbGenreAnd
            val tvGenreParams = LinkedHashMap<String, String>().apply {
                put("with_genres", genreAnd)
                put("language", lang)
                put("page", p)
                if (withoutGenres.isNotBlank()) put("without_genres", withoutGenres)
                applyDocSort(this, MediaType.SERIES)
            }
            val movGenreParams = LinkedHashMap<String, String>().apply {
                put("with_genres", genreAnd)
                put("language", lang)
                put("page", p)
                if (withoutGenres.isNotBlank()) put("without_genres", withoutGenres)
                applyDocSort(this, MediaType.MOVIE)
            }
            if (def.mediaType == MediaType.SERIES) {
                deferreds.add(async { fetchTmdbV3List(cloudBaseUrl, "/discover/tv", tvGenreParams, MediaType.SERIES) })
                deferreds.add(async { fetchTmdbV3List(cloudBaseUrl, "/discover/movie", movGenreParams, MediaType.MOVIE) })
            } else {
                deferreds.add(async { fetchTmdbV3List(cloudBaseUrl, "/discover/movie", movGenreParams, MediaType.MOVIE) })
                deferreds.add(async { fetchTmdbV3List(cloudBaseUrl, "/discover/tv", tvGenreParams, MediaType.SERIES) })
            }
        }

        // 2) Strict Documentary (`with_genres=99`) + verified TMDB keyword IDs (`with_keywords=id1|id2|...`)
        if (resolvedKeywordIds.isNotEmpty()) {
            val kwParam = resolvedKeywordIds.joinToString("|")
            val movKwParams = LinkedHashMap<String, String>().apply {
                put("with_genres", "99")
                put("with_keywords", kwParam)
                put("language", lang)
                put("page", p)
                if (withoutGenres.isNotBlank()) put("without_genres", withoutGenres)
                applyDocSort(this, MediaType.MOVIE)
            }
            val tvKwParams = LinkedHashMap<String, String>().apply {
                put("with_genres", "99")
                put("with_keywords", kwParam)
                put("language", lang)
                put("page", p)
                if (withoutGenres.isNotBlank()) put("without_genres", withoutGenres)
                applyDocSort(this, MediaType.SERIES)
            }
            if (def.mediaType == MediaType.SERIES) {
                deferreds.add(async { fetchTmdbV3List(cloudBaseUrl, "/discover/tv", tvKwParams, MediaType.SERIES) })
                deferreds.add(async { fetchTmdbV3List(cloudBaseUrl, "/discover/movie", movKwParams, MediaType.MOVIE) })
            } else {
                deferreds.add(async { fetchTmdbV3List(cloudBaseUrl, "/discover/movie", movKwParams, MediaType.MOVIE) })
                deferreds.add(async { fetchTmdbV3List(cloudBaseUrl, "/discover/tv", tvKwParams, MediaType.SERIES) })
            }
        }

        val lists = deferreds.awaitAll().filter { it.isNotEmpty() }
        if (lists.isEmpty()) return@coroutineScope emptyList()
        var merged = lists.first()
        for (i in 1 until lists.size) {
            merged = interleaveLists(merged, lists[i])
        }
        merged
            .distinctBy { "${it.type}:${it.canonicalKey()}" }
            .map { it.copy(isDocumentary = true) }
    }

    /**
     * Resolves real TMDB keyword IDs via `/3/search/keyword` (proxied through `/v1/tmdb/search/keyword`)
     * and caches every lookup so numeric keyword IDs are NEVER guessed or hardcoded.
     */
    suspend fun resolveTmdbKeywordIds(
        cloudBaseUrl: String,
        keywordNames: List<String>,
    ): List<Int> = coroutineScope {
        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl)
        if (base.isBlank()) return@coroutineScope emptyList()

        keywordNames.map { rawName ->
            async {
                val clean = rawName.trim().lowercase()
                if (clean.isEmpty()) return@async null
                val cacheKey = "$base::$clean"
                keywordCacheMutex.withLock {
                    if (resolvedKeywordIdCache.containsKey(cacheKey)) {
                        return@async resolvedKeywordIdCache[cacheKey]
                    }
                }
                val id = runCatching {
                    val url = "$base/v1/tmdb/search/keyword?query=${urlEncode(clean)}&page=1"
                    val resp = http.get(url) { header("Accept", "application/json") }
                    if (!resp.status.isSuccess()) null else parseTmdbKeywordSearchId(resp.bodyAsText(), clean)
                }.getOrNull()
                keywordCacheMutex.withLock {
                    putBounded(resolvedKeywordIdCache, cacheKey, id, 64)
                }
                id
            }
        }.awaitAll().filterNotNull().distinct()
    }

    internal fun parseTmdbKeywordSearchId(body: String, targetKeyword: String): Int? = try {
        val root = json.parseToJsonElement(body).jsonObject
        val results = root["results"]?.jsonArray ?: return null
        val normTarget = targetKeyword.trim().lowercase()
        var exactId: Int? = null
        var fallbackId: Int? = null
        for (el in results) {
            val obj = el.jsonObject
            val id = obj["id"]?.jsonPrimitive?.intOrNull ?: continue
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase() ?: continue
            if (name == normTarget) {
                exactId = id
                break
            }
            if (fallbackId == null && (name.contains(normTarget) || normTarget.contains(name))) {
                fallbackId = id
            }
        }
        exactId ?: fallbackId
    } catch (_: Throwable) {
        null
    }

    private suspend fun loadVerifiedDocumentaryPool(
        excludeAnim: Boolean,
        extraSkipOffset: Int = 0,
    ): List<MediaItem> = coroutineScope {
        val now = currentTimeMillis()
        if (extraSkipOffset == 0) {
            docPoolCacheMutex.withLock {
                cachedCinemetaDocPool?.takeIf { now - it.first < DOC_POOL_CACHE_TTL_MS && it.second.isNotEmpty() }
                    ?.let { cached ->
                        return@coroutineScope if (excludeAnim) cached.second.filterNot { it.isAnimationGenre() } else cached.second
                    }
            }
        }

        val skips = if (extraSkipOffset == 0) listOf(0, 50, 100, 150, 200) else listOf(extraSkipOffset, extraSkipOffset + 50)
        val movieDefs = skips.map { skip ->
            async { runCatching { cinemetaAddon.getCatalogPage("top", MediaType.MOVIE, "Documentary", skip) }.getOrDefault(emptyList()) }
        }
        val seriesDefs = skips.map { skip ->
            async { runCatching { cinemetaAddon.getCatalogPage("top", MediaType.SERIES, "Documentary", skip) }.getOrDefault(emptyList()) }
        }
        val movies = movieDefs.awaitAll().flatten()
        val series = seriesDefs.awaitAll().flatten()

        // Strictly require "Documentary" in genres so non-documentaries never slip in
        val verified = interleaveLists(movies, series)
            .filter { item -> item.genres.any { it.equals("Documentary", ignoreCase = true) } }
            .distinctBy { "${it.type}:${it.canonicalKey()}" }
            .map { it.copy(isDocumentary = true) }

        if (extraSkipOffset == 0 && verified.isNotEmpty()) {
            docPoolCacheMutex.withLock {
                cachedCinemetaDocPool = currentTimeMillis() to verified
            }
        }
        if (excludeAnim) verified.filterNot { it.isAnimationGenre() } else verified
    }

    /**
     * Strictly classifies IMDb-genre-verified documentaries into the 6 Documentary sub-categories.
     * - Never pads topic rows with unrelated generic documentaries.
     * - Deduplicates across all 6 rows so no title appears in two categories.
     */
    internal fun classifyDocumentaryPoolByRow(
        pool: List<MediaItem>,
        rotationOffset: Int = 0,
        perRowLimit: Int = 20,
    ): Map<String, List<MediaItem>> {
        if (pool.isEmpty()) return emptyMap()
        val rotatedPool = if (rotationOffset > 0 && pool.size > 12) {
            val shift = (rotationOffset % 4) * 3
            pool.drop(shift) + pool.take(shift)
        } else {
            pool
        }

        fun MediaItem.hasGenre(g: String): Boolean = genres.any { it.equals(g, ignoreCase = true) }
        fun MediaItem.searchBlob(): String = "$title $overview"

        val used = HashSet<String>()
        fun takeMatches(tier1: (MediaItem) -> Boolean, tier2: ((MediaItem) -> Boolean)? = null): List<MediaItem> {
            val out = ArrayList<MediaItem>(perRowLimit)
            for (pred in listOfNotNull(tier1, tier2)) {
                for (item in rotatedPool) {
                    val key = "${item.type}:${item.canonicalKey()}"
                    if (key in used) continue
                    if (pred(item)) {
                        used.add(key)
                        out.add(item)
                        if (out.size >= perRowLimit) return out
                    }
                }
            }
            return out
        }

        val trueCrime = takeMatches(
            tier1 = { it.hasGenre("Crime") },
            tier2 = { !it.hasGenre("Sport") && !it.hasGenre("War") && DOC_RX_TRUE_CRIME.containsMatchIn(it.searchBlob()) },
        )
        val sports = takeMatches(
            tier1 = { it.hasGenre("Sport") || DOC_RX_SPORTS.containsMatchIn(it.searchBlob()) },
        )
        val science = takeMatches(
            tier1 = {
                !it.hasGenre("Crime") && !it.hasGenre("Sport") && !it.hasGenre("War") &&
                    !it.hasGenre("Comedy") && !it.hasGenre("Music") &&
                    !DOC_RX_NATURE_EXCLUDE_FROM_SCIENCE.containsMatchIn(it.searchBlob()) &&
                    DOC_RX_SCIENCE_TECH.containsMatchIn(it.searchBlob())
            },
        )
        val nature = takeMatches(
            tier1 = {
                !it.hasGenre("Crime") && !it.hasGenre("Sport") && !it.hasGenre("War") && (
                    DOC_RX_NATURE_STRONG.containsMatchIn(it.searchBlob()) ||
                        DOC_RX_NATURE_ANIMAL.containsMatchIn(it.title) ||
                        (
                            !DOC_RX_NATURE_FALSE_POSITIVE.containsMatchIn(it.searchBlob()) &&
                                DOC_RX_NATURE_ANIMAL.findAll(it.searchBlob()).map { m -> m.value.lowercase() }.distinct().count() >= 2
                            )
                    )
            },
        )
        val history = takeMatches(
            tier1 = { !it.hasGenre("Crime") && !it.hasGenre("Sport") && (it.hasGenre("History") || it.hasGenre("Biography")) },
            tier2 = { !it.hasGenre("Crime") && !it.hasGenre("Sport") && DOC_RX_HISTORY_BIO.containsMatchIn(it.searchBlob()) },
        )
        val trending = takeMatches(
            tier1 = { true },
        )

        return mapOf(
            "doc_trending" to trending,
            "doc_true_crime" to trueCrime,
            "doc_nature_wildlife" to nature,
            "doc_history_bio" to history,
            "doc_science_tech" to science,
            "doc_sports" to sports,
        )
    }

    suspend fun loadCategoryRowPage(
        def: CategoryRowDef,
        page: Int,
        cloudBaseUrl: String,
        prefs: UserPreferences,
        sortOverride: DiscoverSortOption? = null,
    ): List<MediaItem> = withContext(Dispatchers.Default) {
        if (def.isDocumentary) {
            return@withContext loadDocumentaryRowMorePage(def.id, page, cloudBaseUrl, prefs, emptySet(), sortOverride)
        }
        val params = LinkedHashMap<String, String>()
        params.putAll(def.tmdbQuery)
        if (def.id == "mov_new_digital") {
            val today = localDateIsoToday()
            params["primary_release_date.gte"] = subtractDaysIso(today, 90)
            params["primary_release_date.lte"] = today
        }
        params["language"] = prefs.tmdbLanguageTag()
        params["page"] = page.coerceAtLeast(1).toString()

        val effectivePath = when {
            sortOverride == DiscoverSortOption.TRENDING && def.tmdbQuery["with_genres"] == null && def.tmdbQuery["with_type"] == null ->
                if (def.mediaType == MediaType.SERIES) "/trending/tv/week" else "/trending/movie/week"
            sortOverride != null && (def.tmdbPath.startsWith("/trending/") || def.tmdbPath == "/tv/on_the_air") && sortOverride != DiscoverSortOption.TRENDING ->
                if (def.mediaType == MediaType.SERIES) "/discover/tv" else "/discover/movie"
            else -> def.tmdbPath
        }

        if (effectivePath.startsWith("/discover/")) {
            if (sortOverride != null) {
                applyDiscoverSortParams(params, def.mediaType, sortOverride, isScoped = def.tmdbQuery.isNotEmpty())
            }
            if (!prefs.isCategoryEnabled(ContentCategory.ANIMATION) && !def.requiresAnimation) {
                params["without_genres"] = "16"
            }
        }

        val v3Items = fetchTmdbV3List(cloudBaseUrl, effectivePath, params, def.mediaType)

        val raw = if (v3Items.isNotEmpty()) {
            v3Items
        } else {
            val langTag = prefs.tmdbLanguageTag()
            val addon = fallbackAddonFor(langTag)
            val localizedGenre = if (langTag.startsWith("fr", ignoreCase = true) && def.fallbackGenre != null) {
                DISCOVER_GENRES.firstOrNull {
                    it.elfhostedName.equals(def.fallbackGenre, ignoreCase = true) ||
                        it.nameEn.equals(def.fallbackGenre, ignoreCase = true)
                }?.nameFr ?: def.fallbackGenre
            } else {
                def.fallbackGenre
            }
            val skip = ((page - 1).coerceAtLeast(0)) * 20
            val fallback = runCatching {
                addon.getCatalogPage("tmdb.top", def.mediaType, localizedGenre, skip)
            }.getOrDefault(emptyList())
            val baseFallback = if (fallback.isEmpty() && skip > 0) {
                runCatching { addon.getCatalogPage("tmdb.top", def.mediaType, localizedGenre, 0) }.getOrDefault(emptyList())
            } else {
                fallback
            }
            if (sortOverride != null) sortItemsLocally(baseFallback, sortOverride) else baseFallback
        }

        val filtered = if (!prefs.isCategoryEnabled(ContentCategory.ANIMATION) && !def.requiresAnimation) {
            raw.filterNot { it.isAnimationGenre() }
        } else {
            raw
        }.distinctBy { "${it.type}:${it.canonicalKey()}" }

        overlayImdbRatings(cloudBaseUrl, filtered)
    }

    /**
     * Paginates Home catalog rows (Popular, Top Rated, Recently Released) with real TMDB v3 queries
     * and Stremio skip fallback so clicking "More" on Home carousels loads pages 2, 3, 4+ of the exact row.
     */
    suspend fun loadHomeCatalogRowPage(
        rowId: String,
        mediaType: MediaType,
        page: Int,
        cloudBaseUrl: String,
        prefs: UserPreferences,
        sortOverride: DiscoverSortOption? = null,
    ): List<MediaItem> = withContext(Dispatchers.Default) {
        val defaultSort = when {
            rowId == "discovery_recent_movies" || rowId == "discovery_recent_shows" -> DiscoverSortOption.NEWEST
            rowId.endsWith("_imdbRating") -> DiscoverSortOption.TOP_RATED
            else -> DiscoverSortOption.MOST_POPULAR
        }
        val effectiveSort = sortOverride ?: defaultSort
        val excludeAnim = !prefs.isCategoryEnabled(ContentCategory.ANIMATION)
        val lang = prefs.tmdbLanguageTag()
        val p = page.coerceAtLeast(1).toString()

        val items = fetchDiscoverSingleType(
            cloudBaseUrl = cloudBaseUrl,
            type = mediaType,
            sortOption = effectiveSort,
            genreChip = null,
            page = p,
            lang = lang,
            excludeAnim = excludeAnim,
            fallbackCatalogId = when {
                rowId == "discovery_recent_movies" || rowId == "discovery_recent_shows" -> "tmdb.latest"
                else -> "tmdb.top"
            },
        )
        val cleaned = (if (excludeAnim) items.filterNot { it.isAnimationGenre() } else items)
            .distinctBy { "${it.type}:${it.canonicalKey()}" }
        overlayImdbRatings(cloudBaseUrl, cleaned)
    }

    suspend fun loadHeroBackdrops(item: MediaItem, cloudBaseUrl: String): List<String> =
        withContext(Dispatchers.Default) {
            val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl)
            val id = item.tmdbId?.toLongOrNull() ?: return@withContext emptyList()
            if (base.isBlank() || id <= 0) return@withContext emptyList()
            val kind = if (item.type == MediaType.SERIES) "tv" else "movie"
            try {
                val response = http.get("$base/v1/tmdb/$kind/$id/images?include_image_language=null")
                if (response.status.isSuccess()) parseHeroBackdrops(response.bodyAsText()) else emptyList()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
        }

    /**
     * Fetches and caches up to 8 high-resolution landscape stills for a movie's Details hero
     * preview carousel (`GET /movie/{movieId}/images?include_image_language=null,en,fr`),
     * prioritizing clean textless backdrops first and always starting on [MediaItem.backdropUrl].
     */
    suspend fun loadMovieDetailBackdrops(item: MediaItem, cloudBaseUrl: String): List<String> =
        withContext(Dispatchers.Default) {
            val primary = item.backdropUrl?.takeIf { it.isNotBlank() }
            if (item.type != MediaType.MOVIE) return@withContext listOfNotNull(primary)
            val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl)
            val id = item.tmdbId?.toLongOrNull()
                ?: item.id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")?.toLongOrNull()
                ?: return@withContext listOfNotNull(primary)
            if (base.isBlank() || id <= 0L) return@withContext listOfNotNull(primary)
            val cacheKey = "$id:${primary.orEmpty()}"
            movieDetailBackdropCacheMutex.withLock { movieDetailBackdropCache[cacheKey] }?.let {
                return@withContext it
            }
            try {
                val response = http.get("$base/v1/tmdb/movie/$id/images?include_image_language=null,en,fr")
                if (response.status.isSuccess()) {
                    val parsed = parseMovieDetailBackdrops(response.bodyAsText(), primary)
                    movieDetailBackdropCacheMutex.withLock {
                        putBounded(movieDetailBackdropCache, cacheKey, parsed, 24)
                    }
                    parsed
                } else {
                    listOfNotNull(primary)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                listOfNotNull(primary)
            }
        }

    /**
     * Fetches and caches crisp official TMDB logo URLs via `/network/{id}` and `/company/{id}`
     * for every brand in [STREAMING_NETWORKS] and [FILM_STUDIOS].
     */
    suspend fun loadBrandLogos(cloudBaseUrl: String): Map<String, String> = withContext(Dispatchers.Default) {
        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl)
        if (base.isBlank()) return@withContext emptyMap()
        val allBrands = STREAMING_NETWORKS + FILM_STUDIOS
        val cachedSnapshot = brandLogoCacheMutex.withLock { HashMap(brandLogoUrlCache) }
        val missing = allBrands.filter { it.id !in cachedSnapshot }
        if (missing.isEmpty()) return@withContext cachedSnapshot

        coroutineScope {
            val fetched = missing.map { brand ->
                async {
                    val path = when {
                        brand.kind == BrandKind.NETWORK && brand.tmdbNetworkId != null -> "/network/${brand.tmdbNetworkId}"
                        brand.tmdbCompanyId != null -> "/company/${brand.tmdbCompanyId}"
                        else -> null
                    } ?: return@async null
                    val logoUrl = runCatching {
                        val resp = http.get("$base/v1/tmdb$path") { header("Accept", "application/json") }
                        if (!resp.status.isSuccess()) return@runCatching null
                        parseTmdbLogoUrl(resp.bodyAsText())
                    }.getOrNull()
                    if (logoUrl != null) brand.id to logoUrl else null
                }
            }.awaitAll().filterNotNull()

            brandLogoCacheMutex.withLock {
                fetched.forEach { (id, url) -> brandLogoUrlCache[id] = url }
                HashMap(brandLogoUrlCache)
            }
        }
    }

    internal fun parseTmdbLogoUrl(body: String): String? = try {
        val obj = json.parseToJsonElement(body).jsonObject
        val logoPath = obj["logo_path"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("/") }
            ?: return null
        "https://image.tmdb.org/t/p/w500$logoPath"
    } catch (_: Throwable) {
        null
    }

    /**
     * Builds TMDB v3 query parameters for a brand and media type, strictly enforcing:
     * - Separate `tvQuery` vs `movieQuery` (never combining `with_networks`, `with_companies`, and `with_watch_providers`)
     * - Pipe (`|`) OR separators for multi-IDs (never comma `,` AND)
     * - Never sending `with_networks` to `/discover/movie`
     * - Always passing `watch_region=US` whenever `with_watch_providers` is present
     */
    internal fun buildBrandDiscoverParams(
        brand: BrandEntity,
        mediaType: MediaType,
        sortOption: DiscoverSortOption,
        page: Int,
        lang: String,
        excludeAnim: Boolean,
        hidePre1995: Boolean = false,
    ): LinkedHashMap<String, String>? {
        val baseQuery = if (mediaType == MediaType.SERIES) brand.effectiveTvQuery else brand.effectiveMovieQuery
        if (baseQuery.isEmpty()) return null
        return LinkedHashMap<String, String>().apply {
            put("language", lang)
            put("page", page.coerceAtLeast(1).toString())
            baseQuery.forEach { (k, v) ->
                if (mediaType == MediaType.MOVIE && k == "with_networks") return@forEach
                put(k, v)
            }
            if (containsKey("with_watch_providers") && !containsKey("watch_region")) {
                put("watch_region", "US")
            }
            if (excludeAnim) put("without_genres", "16")
            applyDiscoverSortParams(this, mediaType, sortOption, isScoped = true)
            if (hidePre1995) {
                val gteKey = if (mediaType == MediaType.SERIES) "first_air_date.gte" else "primary_release_date.gte"
                val cur = this[gteKey]
                if (cur == null || cur < "1995-01-01") put(gteKey, "1995-01-01")
            }
        }
    }

    /**
     * Loads a dedicated Network or Studio catalog page from TMDB (`tvQuery` / `movieQuery`)
     * with real sorting, relaxed-filter retries, and live zero-key fallbacks (Streaming Catalogs,
     * JustWatch GraphQL, and Wikidata SPARQL) so every single brand reliably returns titles.
     */
    suspend fun loadBrandCatalog(
        brand: BrandEntity,
        mediaFilter: BrandMediaFilter,
        sortOption: DiscoverSortOption,
        page: Int,
        cloudBaseUrl: String,
        prefs: UserPreferences,
    ): List<MediaItem> = loadBrandCatalogPaged(brand, mediaFilter, sortOption, page, cloudBaseUrl, prefs).items

    suspend fun loadBrandCatalogPaged(
        brand: BrandEntity,
        mediaFilter: BrandMediaFilter,
        sortOption: DiscoverSortOption,
        page: Int,
        cloudBaseUrl: String,
        prefs: UserPreferences,
    ): PagedMediaResult = withContext(Dispatchers.Default) {
        val lang = prefs.tmdbLanguageTag()
        val safePage = page.coerceAtLeast(1)
        val excludeAnim = !prefs.isCategoryEnabled(ContentCategory.ANIMATION)

        // Automatically snap unsupported media filters to the brand's supported media type
        val effectiveFilter = when (mediaFilter) {
            BrandMediaFilter.MOVIES -> if (brand.supportsMovies) BrandMediaFilter.MOVIES else brand.defaultMediaFilter
            BrandMediaFilter.TV_SHOWS -> if (brand.supportsTv) BrandMediaFilter.TV_SHOWS else brand.defaultMediaFilter
            BrandMediaFilter.ALL -> when {
                brand.supportsMoviesAndTv -> BrandMediaFilter.ALL
                brand.supportsTv -> BrandMediaFilter.TV_SHOWS
                else -> BrandMediaFilter.MOVIES
            }
        }

        suspend fun fetchBrandTmdbSingle(type: MediaType): TmdbV3PageResponse {
            val params = buildBrandDiscoverParams(brand, type, sortOption, safePage, lang, excludeAnim, prefs.hideMoviesBefore1995)
                ?: return TmdbV3PageResponse(emptyList(), hasMore = false, succeeded = true)
            val path = if (type == MediaType.SERIES) "/discover/tv" else "/discover/movie"
            var res = fetchTmdbV3PageRaw(cloudBaseUrl, path, params, type)

            // Retry 1: relax date/monetization constraints if a strict filter returned 0 results
            if (res.items.isEmpty() && (params.containsKey("air_date.gte") || params.containsKey("primary_release_date.gte") || params.containsKey("with_watch_monetization_types"))) {
                val relaxed = LinkedHashMap(params).apply {
                    remove("air_date.gte")
                    remove("with_watch_monetization_types")
                    val gteKey = if (type == MediaType.SERIES) "first_air_date.gte" else "primary_release_date.gte"
                    if (prefs.hideMoviesBefore1995) {
                        put(gteKey, "1995-01-01")
                    } else if (type == MediaType.MOVIE) {
                        remove(gteKey)
                    }
                }
                res = fetchTmdbV3PageRaw(cloudBaseUrl, path, relaxed, type)
            }
            // Retry 2: relax vote_count floor for smaller networks/studios in Top Rated / A-Z / Newest
            if (res.items.isEmpty() && params.containsKey("vote_count.gte")) {
                val relaxed = LinkedHashMap(params).apply {
                    remove("air_date.gte")
                    remove("with_watch_monetization_types")
                    remove("vote_count.gte")
                    val gteKey = if (type == MediaType.SERIES) "first_air_date.gte" else "primary_release_date.gte"
                    if (prefs.hideMoviesBefore1995) {
                        put(gteKey, "1995-01-01")
                    } else if (type == MediaType.MOVIE) {
                        remove(gteKey)
                    }
                }
                res = fetchTmdbV3PageRaw(cloudBaseUrl, path, relaxed, type)
            }
            // Retry 3: if a streaming network's TV query used with_networks and returned 0, try its watch_provider query
            if (res.items.isEmpty() && type == MediaType.SERIES && brand.tmdbWatchProviderId != null && params.containsKey("with_networks")) {
                val provIds = (listOf(brand.tmdbWatchProviderId) + brand.extraTmdbWatchProviderIds).distinct().joinToString("|")
                val provParams = LinkedHashMap<String, String>().apply {
                    put("language", lang)
                    put("page", safePage.toString())
                    put("with_watch_providers", provIds)
                    put("watch_region", "US")
                    if (excludeAnim) put("without_genres", "16")
                    applyDiscoverSortParams(this, MediaType.SERIES, sortOption, isScoped = true)
                    remove("air_date.gte")
                    remove("vote_count.gte")
                    if (prefs.hideMoviesBefore1995) {
                        val cur = this["first_air_date.gte"]
                        if (cur == null || cur < "1995-01-01") put("first_air_date.gte", "1995-01-01")
                    }
                }
                res = fetchTmdbV3PageRaw(cloudBaseUrl, "/discover/tv", provParams, MediaType.SERIES)
            }
            return res
        }

        suspend fun fetchBrandSingleWithFallback(type: MediaType): PagedMediaResult {
            val tmdbRes = fetchBrandTmdbSingle(type)
            if (tmdbRes.items.isNotEmpty() || tmdbRes.succeeded) {
                return PagedMediaResult(tmdbRes.items, tmdbRes.hasMore)
            }
            return fetchBrandFallbackCatalogPaged(brand, type, sortOption, safePage, lang)
        }

        val paged = when (effectiveFilter) {
            BrandMediaFilter.MOVIES -> fetchBrandSingleWithFallback(MediaType.MOVIE)
            BrandMediaFilter.TV_SHOWS -> fetchBrandSingleWithFallback(MediaType.SERIES)
            BrandMediaFilter.ALL -> coroutineScope {
                val tvDef = async { fetchBrandSingleWithFallback(MediaType.SERIES) }
                val movDef = async { fetchBrandSingleWithFallback(MediaType.MOVIE) }
                val tv = tvDef.await()
                val mov = movDef.await()
                val merged = if (brand.kind == BrandKind.NETWORK) interleaveLists(tv.items, mov.items) else interleaveLists(mov.items, tv.items)
                val finalItems = if (sortOption == DiscoverSortOption.TOP_RATED ||
                    sortOption == DiscoverSortOption.NEWEST ||
                    sortOption == DiscoverSortOption.TITLE_AZ
                ) {
                    sortItemsLocally(merged, sortOption)
                } else {
                    merged
                }
                PagedMediaResult(items = finalItems, hasMore = tv.hasMore || mov.hasMore)
            }
        }

        val cleaned = filterByPreferences(
            if (excludeAnim) paged.items.filterNot { it.isAnimationGenre() } else paged.items,
            prefs,
        ).distinctBy { "${it.type}:${it.canonicalKey()}" }
        val rated = overlayImdbRatings(cloudBaseUrl, cleaned)
        val sorted = if (sortOption == DiscoverSortOption.TOP_RATED) {
            sortItemsLocally(rated, sortOption)
        } else {
            rated
        }
        PagedMediaResult(items = sorted, hasMore = paged.hasMore && sorted.isNotEmpty())
    }

    /**
     * Zero-key live fallback catalog for Networks & Studios when TMDB v3 proxy is unconfigured:
     * 1) Streaming Networks -> Streaming Catalogs Stremio addon (`nfx`, `hbm`, `atp`, `dnp`, `amp`, `hlu`, `pmp`, `pcp`, `sst`)
     *    + JustWatch public US GraphQL (`fxn`, `acp`, `amc`, `mxx`, etc.)
     * 2) Film Studios -> Wikidata SPARQL (`P272` production company / `P750` distributor) with IMDb IDs & Metahub artwork
     */
    private suspend fun fetchBrandFallbackCatalogPaged(
        brand: BrandEntity,
        type: MediaType,
        sortOption: DiscoverSortOption,
        page: Int,
        lang: String = "en-US",
    ): PagedMediaResult {
        val cacheKey = "$lang::${brand.id}::${type.name}"
        val now = currentTimeMillis()
        val cachedPool = brandFallbackCacheMutex.withLock {
            brandFallbackCatalogCache[cacheKey]?.takeIf { now - it.first < DOC_POOL_CACHE_TTL_MS && it.second.isNotEmpty() }?.second
        }

        val fullPool = cachedPool ?: run {
            val loaded = when (brand.kind) {
                BrandKind.NETWORK -> {
                    val isFr = lang.startsWith("fr", ignoreCase = true)
                    val fromJustWatch = if (isFr && brand.justWatchPackages.isNotEmpty()) {
                        fetchJustWatchNetworkCatalog(brand.justWatchPackages, type, lang)
                    } else {
                        emptyList()
                    }
                    if (fromJustWatch.isNotEmpty()) {
                        fromJustWatch
                    } else {
                        val fromAddon = brand.streamingCatalogSlug?.let { slug ->
                            fetchStreamingCatalogAddon(slug, type)
                        }.orEmpty()
                        if (fromAddon.isNotEmpty()) {
                            fromAddon
                        } else if (brand.justWatchPackages.isNotEmpty()) {
                            fetchJustWatchNetworkCatalog(brand.justWatchPackages, type, lang)
                        } else {
                            emptyList()
                        }
                    }
                }
                BrandKind.STUDIO -> {
                    brand.wikidataQid?.let { qid ->
                        fetchWikidataStudioCatalog(qid, type)
                    }.orEmpty()
                }
            }.distinctBy { "${it.type}:${it.canonicalKey()}" }

            if (loaded.isNotEmpty()) {
                brandFallbackCacheMutex.withLock {
                    putBounded(brandFallbackCatalogCache, cacheKey, currentTimeMillis() to loaded, 12)
                }
            }
            loaded
        }

        if (fullPool.isEmpty()) return PagedMediaResult(emptyList(), hasMore = false)
        val sorted = sortItemsLocally(fullPool, sortOption)
        val pageSize = 20
        val startIdx = (page - 1).coerceAtLeast(0) * pageSize
        if (startIdx >= sorted.size) return PagedMediaResult(emptyList(), hasMore = false)
        val endIdx = minOf(startIdx + pageSize, sorted.size)
        return PagedMediaResult(
            items = sorted.subList(startIdx, endIdx),
            hasMore = endIdx < sorted.size,
        )
    }

    private suspend fun fetchStreamingCatalogAddon(slug: String, type: MediaType): List<MediaItem> = runCatching {
        val seg = if (type == MediaType.SERIES) "series" else "movie"
        val url = "https://7a82163c306e-stremio-netflix-catalog-addon.baby-beamup.club/$slug/catalog/$seg/$slug.json"
        val resp = http.get(url) { header("Accept", "application/json") }
        if (!resp.status.isSuccess()) return@runCatching emptyList()
        val root = json.parseToJsonElement(resp.bodyAsText()).jsonObject
        val metas = root["metas"]?.jsonArray ?: return@runCatching emptyList()
        metas.mapNotNull { el ->
            val m = el as? JsonObject ?: return@mapNotNull null
            val rawId = m["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = m["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val imdbId = m["imdb_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
                ?: rawId.takeIf { it.startsWith("tt") }
            val poster = StremioAddonProvider.upgradePosterUrl(m["poster"]?.jsonPrimitive?.contentOrNull)
                ?: imdbId?.let { "https://images.metahub.space/poster/medium/$it/img" }
                ?: return@mapNotNull null
            val backdrop = StremioAddonProvider.cleanImageUrl(m["background"]?.jsonPrimitive?.contentOrNull)
                ?: imdbId?.let { "https://images.metahub.space/background/medium/$it/img" }
                ?: poster
            val logo = StremioAddonProvider.cleanImageUrl(m["logo"]?.jsonPrimitive?.contentOrNull)
                ?: imdbId?.let { "https://images.metahub.space/logo/medium/$it/img" }
            val yearStr = m["releaseInfo"]?.jsonPrimitive?.contentOrNull ?: m["year"]?.jsonPrimitive?.contentOrNull
            val year = Regex("\\d{4}").find(yearStr.orEmpty())?.value?.toIntOrNull()
            val rating = m["imdbRating"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.takeIf { it > 0.0 }
            val genres = ((m["genres"] as? JsonArray) ?: (m["genre"] as? JsonArray))
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
            MediaItem(
                id = imdbId ?: rawId,
                sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                type = type,
                title = title,
                year = year,
                rating = rating,
                posterUrl = poster,
                backdropUrl = backdrop,
                logoUrl = logo,
                overview = m["description"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                genres = genres,
                imdbId = imdbId,
                isDocumentary = genres.any { it.equals("Documentary", ignoreCase = true) },
            )
        }
    }.getOrDefault(emptyList())

    private suspend fun fetchJustWatchNetworkCatalog(
        packages: List<String>,
        type: MediaType,
        lang: String = "en-US",
    ): List<MediaItem> = runCatching {
        val objType = if (type == MediaType.SERIES) "SHOW" else "MOVIE"
        val isFr = lang.startsWith("fr", ignoreCase = true)
        val jwCountry = if (isFr) "CA" else "US"
        val jwLang = if (isFr) "fr" else "en"
        val queryStr = """query GetPopular(${'$'}country: Country!, ${'$'}filter: TitleFilter) {
            popularTitles(country: ${'$'}country, first: 60, filter: ${'$'}filter) {
                edges {
                    node {
                        id
                        objectType
                        content(country: ${'$'}country, language: "$jwLang") {
                            title
                            shortDescription
                            originalReleaseYear
                            posterUrl
                            externalIds { imdbId tmdbId }
                            scoring { imdbScore }
                            genres { shortName }
                        }
                    }
                }
            }
        }"""
        val body = buildJsonObject {
            put("query", queryStr)
            put(
                "variables",
                buildJsonObject {
                    put("country", jwCountry)
                    put(
                        "filter",
                        buildJsonObject {
                            put("packages", buildJsonArray { packages.forEach { add(JsonPrimitive(it)) } })
                            put("objectTypes", buildJsonArray { add(JsonPrimitive(objType)) })
                        },
                    )
                },
            )
        }.toString()
        val resp = http.post("https://apis.justwatch.com/graphql") {
            contentType(ContentType.Application.Json)
            header("Accept", "application/json")
            setBody(body)
        }
        if (!resp.status.isSuccess()) return@runCatching emptyList()
        val root = json.parseToJsonElement(resp.bodyAsText()).jsonObject
        val edges = root["data"]?.jsonObject?.get("popularTitles")?.jsonObject?.get("edges")?.jsonArray
            ?: return@runCatching emptyList()
        edges.mapNotNull { el ->
            val node = (el as? JsonObject)?.get("node") as? JsonObject ?: return@mapNotNull null
            val content = node["content"] as? JsonObject ?: return@mapNotNull null
            val title = content["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val extIds = content["externalIds"] as? JsonObject
            val imdbId = extIds?.get("imdbId")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
            val tmdbId = extIds?.get("tmdbId")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            if (imdbId == null && tmdbId == null) return@mapNotNull null
            val jwPoster = content["posterUrl"]?.jsonPrimitive?.contentOrNull?.let { path ->
                "https://images.justwatch.com" + path.replace("{profile}", "s592").replace("{format}", "jpg")
            }
            val poster = imdbId?.let { "https://images.metahub.space/poster/medium/$it/img" } ?: jwPoster ?: return@mapNotNull null
            val backdrop = imdbId?.let { "https://images.metahub.space/background/medium/$it/img" } ?: poster
            val logo = imdbId?.let { "https://images.metahub.space/logo/medium/$it/img" }
            val year = content["originalReleaseYear"]?.jsonPrimitive?.intOrNull
            val rating = (content["scoring"] as? JsonObject)?.get("imdbScore")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
            val rawGenres = (content["genres"] as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.get("shortName")?.jsonPrimitive?.contentOrNull }
                .orEmpty()
            val mappedGenres = rawGenres.mapNotNull { JUSTWATCH_GENRE_MAP[it.lowercase()] }
            MediaItem(
                id = imdbId ?: "tmdb:$tmdbId",
                sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                type = type,
                title = title,
                year = year,
                rating = rating,
                posterUrl = poster,
                backdropUrl = backdrop,
                logoUrl = logo,
                overview = content["shortDescription"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                genres = mappedGenres,
                imdbId = imdbId,
                tmdbId = tmdbId,
                isDocumentary = mappedGenres.any { it.equals("Documentary", ignoreCase = true) },
            )
        }
    }.getOrDefault(emptyList())

    private suspend fun fetchWikidataStudioCatalog(qid: String, type: MediaType): List<MediaItem> = runCatching {
        val searchQueries = if (type == MediaType.SERIES) {
            listOf(
                "haswbstatement:P272=$qid haswbstatement:P31=Q5398426",
                "haswbstatement:P750=$qid haswbstatement:P31=Q5398426",
            )
        } else {
            buildList {
                add("haswbstatement:P272=$qid haswbstatement:P31=Q11424")
                add("haswbstatement:P750=$qid haswbstatement:P31=Q11424")
                if (qid == "Q127552") { // Pixar animated feature films
                    add("haswbstatement:P272=$qid haswbstatement:P31=Q202866")
                }
            }
        }

        val qids = coroutineScope {
            searchQueries.map { q ->
                async {
                    runCatching {
                        val url = "https://www.wikidata.org/w/api.php?action=query&list=search&srlimit=35&format=json&srsearch=${urlEncode(q)}"
                        val resp = http.get(url) {
                            header("Accept", "application/json")
                            header("User-Agent", "AndromedaApp/1.0 (https://andromeda.app)")
                        }
                        if (!resp.status.isSuccess()) return@runCatching emptyList()
                        val root = json.parseToJsonElement(resp.bodyAsText()).jsonObject
                        val arr = root["query"]?.jsonObject?.get("search")?.jsonArray ?: return@runCatching emptyList()
                        arr.mapNotNull { it.jsonObject["title"]?.jsonPrimitive?.contentOrNull?.takeIf { id -> id.startsWith("Q") } }
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten().distinct().take(50)
        }
        if (qids.isEmpty()) return@runCatching emptyList()

        val entitiesUrl = "https://www.wikidata.org/w/api.php?action=wbgetentities&props=labels|claims&languages=en&format=json&ids=${urlEncode(qids.joinToString("|"))}"
        val entResp = http.get(entitiesUrl) {
            header("Accept", "application/json")
            header("User-Agent", "AndromedaApp/1.0 (https://andromeda.app)")
        }
        if (!entResp.status.isSuccess()) return@runCatching emptyList()
        val entRoot = json.parseToJsonElement(entResp.bodyAsText()).jsonObject
        val entities = entRoot["entities"] as? JsonObject ?: return@runCatching emptyList()

        qids.mapNotNull { entityQid ->
            val ent = entities[entityQid] as? JsonObject ?: return@mapNotNull null
            val labels = ent["labels"] as? JsonObject
            val title = (labels?.get("en") as? JsonObject)?.get("value")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val claims = ent["claims"] as? JsonObject ?: return@mapNotNull null
            val p345 = claims["P345"] as? JsonArray ?: return@mapNotNull null
            val imdbId = p345.firstOrNull()?.let { claimEl ->
                (claimEl as? JsonObject)
                    ?.get("mainsnak")?.let { it as? JsonObject }
                    ?.get("datavalue")?.let { it as? JsonObject }
                    ?.get("value")?.jsonPrimitive?.contentOrNull
            }?.takeIf { it.startsWith("tt") } ?: return@mapNotNull null
            val p577 = claims["P577"] as? JsonArray
            val year = p577?.firstOrNull()?.let { claimEl ->
                (claimEl as? JsonObject)
                    ?.get("mainsnak")?.let { it as? JsonObject }
                    ?.get("datavalue")?.let { it as? JsonObject }
                    ?.get("value")?.let { it as? JsonObject }
                    ?.get("time")?.jsonPrimitive?.contentOrNull
                    ?.trimStart('+')
                    ?.take(4)
                    ?.toIntOrNull()
            }
            MediaItem(
                id = imdbId,
                sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                type = type,
                title = title,
                year = year,
                posterUrl = "https://images.metahub.space/poster/medium/$imdbId/img",
                backdropUrl = "https://images.metahub.space/background/medium/$imdbId/img",
                logoUrl = "https://images.metahub.space/logo/medium/$imdbId/img",
                imdbId = imdbId,
            )
        }
    }.getOrDefault(emptyList())

    suspend fun loadDiscoverCatalog(
        mediaFilter: DiscoverMediaFilter,
        sortOption: DiscoverSortOption,
        genreId: Int?,
        page: Int,
        cloudBaseUrl: String,
        prefs: UserPreferences,
        quebecOnly: Boolean = false,
        providerId: String? = null,
        moodFilter: DiscoverMoodFilter? = null,
        decadeFilter: DiscoverDecadeFilter? = null,
        yearFilter: DiscoverYearFilter? = null,
        countryCode: String? = null,
        languageCode: String? = null,
        minRating: Double? = null,
    ): List<MediaItem> = loadDiscoverCatalogPaged(
        mediaFilter = mediaFilter,
        sortOption = sortOption,
        genreId = genreId,
        page = page,
        cloudBaseUrl = cloudBaseUrl,
        prefs = prefs,
        quebecOnly = quebecOnly,
        providerId = providerId,
        moodFilter = moodFilter,
        decadeFilter = decadeFilter,
        yearFilter = yearFilter,
        countryCode = countryCode,
        languageCode = languageCode,
        minRating = minRating,
    ).items

    suspend fun loadDiscoverCatalogPaged(
        mediaFilter: DiscoverMediaFilter,
        sortOption: DiscoverSortOption,
        genreId: Int?,
        page: Int,
        cloudBaseUrl: String,
        prefs: UserPreferences,
        quebecOnly: Boolean = false,
        providerId: String? = null,
        moodFilter: DiscoverMoodFilter? = null,
        decadeFilter: DiscoverDecadeFilter? = null,
        yearFilter: DiscoverYearFilter? = null,
        countryCode: String? = null,
        languageCode: String? = null,
        minRating: Double? = null,
    ): PagedMediaResult = withContext(Dispatchers.Default) {
        val lang = prefs.tmdbLanguageTag()
        val p = page.coerceAtLeast(1).toString()
        val effectiveQuebec = quebecOnly &&
            (mediaFilter == DiscoverMediaFilter.MOVIES || mediaFilter == DiscoverMediaFilter.TV_SHOWS)
        val normalizedGenreId = if (effectiveQuebec) null else normalizeGenreIdForMediaFilter(genreId, mediaFilter)
        val genreChip = normalizedGenreId?.let { id -> DISCOVER_GENRES.firstOrNull { it.id == id } }
        val excludeAnim = !prefs.isCategoryEnabled(ContentCategory.ANIMATION) && normalizedGenreId != 16
        val brandEntity = findBrandById(providerId)
        val provider = if (brandEntity == null) providerId?.let { streamingServiceById(it) } else null
        val effectiveMood = if (moodFilter == DiscoverMoodFilter.UNDER_95_MINS && mediaFilter == DiscoverMediaFilter.TV_SHOWS) {
            null
        } else {
            moodFilter
        }
        val effectiveYearFilter = yearFilter ?: decadeFilter?.let { DiscoverYearFilter.Decade(it.startYear) }

        val paged = when (mediaFilter) {
            DiscoverMediaFilter.MOVIES -> fetchDiscoverSingleTypePaged(
                cloudBaseUrl = cloudBaseUrl,
                type = MediaType.MOVIE,
                sortOption = sortOption,
                genreChip = genreChip,
                page = p,
                lang = lang,
                excludeAnim = excludeAnim,
                quebecOnly = effectiveQuebec,
                provider = provider,
                brand = brandEntity,
                moodFilter = effectiveMood,
                yearFilter = effectiveYearFilter,
                countryCode = countryCode,
                languageCode = languageCode,
                minRating = minRating,
                hidePre1995 = prefs.hideMoviesBefore1995,
            )
            DiscoverMediaFilter.TV_SHOWS -> fetchDiscoverSingleTypePaged(
                cloudBaseUrl = cloudBaseUrl,
                type = MediaType.SERIES,
                sortOption = sortOption,
                genreChip = genreChip,
                page = p,
                lang = lang,
                excludeAnim = excludeAnim,
                quebecOnly = effectiveQuebec,
                provider = provider,
                brand = brandEntity,
                moodFilter = effectiveMood,
                yearFilter = effectiveYearFilter,
                countryCode = countryCode,
                languageCode = languageCode,
                minRating = minRating,
                hidePre1995 = prefs.hideMoviesBefore1995,
            )
            DiscoverMediaFilter.NETWORKS_STUDIOS -> PagedMediaResult(emptyList(), hasMore = false)
            DiscoverMediaFilter.ALL -> if (effectiveMood == DiscoverMoodFilter.UNDER_95_MINS ||
                sortOption == DiscoverSortOption.SHORTEST_RUNTIME
            ) {
                fetchDiscoverSingleTypePaged(
                    cloudBaseUrl = cloudBaseUrl,
                    type = MediaType.MOVIE,
                    sortOption = sortOption,
                    genreChip = genreChip,
                    page = p,
                    lang = lang,
                    excludeAnim = excludeAnim,
                    provider = provider,
                    brand = brandEntity,
                    moodFilter = effectiveMood,
                    yearFilter = effectiveYearFilter,
                    countryCode = countryCode,
                    languageCode = languageCode,
                    minRating = minRating,
                    hidePre1995 = prefs.hideMoviesBefore1995,
                )
            } else coroutineScope {
                val mDef = async {
                    if (brandEntity != null && !brandEntity.supportsMovies) {
                        PagedMediaResult(emptyList(), hasMore = false)
                    } else {
                        fetchDiscoverSingleTypePaged(
                            cloudBaseUrl = cloudBaseUrl,
                            type = MediaType.MOVIE,
                            sortOption = sortOption,
                            genreChip = genreChip,
                            page = p,
                            lang = lang,
                            excludeAnim = excludeAnim,
                            provider = provider,
                            brand = brandEntity,
                            moodFilter = effectiveMood,
                            yearFilter = effectiveYearFilter,
                            countryCode = countryCode,
                            languageCode = languageCode,
                            minRating = minRating,
                            hidePre1995 = prefs.hideMoviesBefore1995,
                        )
                    }
                }
                val tDef = async {
                    if (brandEntity != null && !brandEntity.supportsTv) {
                        PagedMediaResult(emptyList(), hasMore = false)
                    } else {
                        fetchDiscoverSingleTypePaged(
                            cloudBaseUrl = cloudBaseUrl,
                            type = MediaType.SERIES,
                            sortOption = sortOption,
                            genreChip = genreChip,
                            page = p,
                            lang = lang,
                            excludeAnim = excludeAnim,
                            provider = provider,
                            brand = brandEntity,
                            moodFilter = effectiveMood,
                            yearFilter = effectiveYearFilter,
                            countryCode = countryCode,
                            languageCode = languageCode,
                            minRating = minRating,
                            hidePre1995 = prefs.hideMoviesBefore1995,
                        )
                    }
                }
                val mRes = mDef.await()
                val tRes = tDef.await()
                val merged = if (brandEntity?.kind == BrandKind.STUDIO) {
                    interleaveLists(mRes.items, tRes.items)
                } else {
                    interleaveLists(tRes.items, mRes.items)
                }
                val finalItems = if (sortOption == DiscoverSortOption.TOP_RATED ||
                    sortOption == DiscoverSortOption.NEWEST ||
                    sortOption == DiscoverSortOption.TITLE_AZ ||
                    sortOption == DiscoverSortOption.SHORTEST_RUNTIME
                ) {
                    sortItemsLocally(merged, sortOption)
                } else {
                    merged
                }
                PagedMediaResult(items = finalItems, hasMore = mRes.hasMore || tRes.hasMore)
            }
        }

        val basePrefs = if (normalizedGenreId == 16 && !prefs.isCategoryEnabled(ContentCategory.ANIMATION)) {
            prefs.copy(enabledCategories = prefs.enabledCategories + ContentCategory.ANIMATION)
        } else {
            prefs
        }
        val cleaned = filterByPreferences(
            if (excludeAnim) paged.items.filterNot { it.isAnimationGenre() } else paged.items,
            basePrefs,
        ).distinctBy { "${it.type}:${it.canonicalKey()}" }
        val rated = overlayImdbRatings(cloudBaseUrl, cleaned)
        val finalList = if ((sortOption == DiscoverSortOption.TOP_RATED && mediaFilter == DiscoverMediaFilter.ALL) ||
            sortOption == DiscoverSortOption.SHORTEST_RUNTIME
        ) {
            sortItemsLocally(rated, sortOption)
        } else {
            rated
        }
        PagedMediaResult(items = finalList, hasMore = paged.hasMore && finalList.isNotEmpty())
    }

    /**
     * Loads a dynamic user-created Custom Home Row using its saved filter/provider/mood/sort config.
     */
    suspend fun loadCustomHomeRow(
        row: CustomHomeRow,
        cloudBaseUrl: String,
        prefs: UserPreferences,
        page: Int = 1,
    ): PagedMediaResult {
        val mediaFilter = when (row.mediaType) {
            CustomRowMediaType.MOVIES -> DiscoverMediaFilter.MOVIES
            CustomRowMediaType.TV_SHOWS -> DiscoverMediaFilter.TV_SHOWS
            CustomRowMediaType.BOTH -> DiscoverMediaFilter.ALL
        }
        val sort = DiscoverSortOption.entries.firstOrNull { it.name == row.sortOption }
            ?: DiscoverSortOption.MOST_POPULAR
        val mood = DiscoverMoodFilter.entries.firstOrNull { it.id == row.moodPresetId }
        val decade = DiscoverDecadeFilter.entries.firstOrNull { it.id == row.moodPresetId }
        val effectiveQuebec = row.quebecOnly && prefs.showQuebecFilmsFilter && mediaFilter != DiscoverMediaFilter.ALL
        return loadDiscoverCatalogPaged(
            mediaFilter = mediaFilter,
            sortOption = sort,
            genreId = if (effectiveQuebec) null else row.genreId,
            page = page,
            cloudBaseUrl = cloudBaseUrl,
            prefs = prefs,
            quebecOnly = effectiveQuebec,
            providerId = row.streamingProviderId,
            moodFilter = mood,
            decadeFilter = decade,
        )
    }

    /**
     * Generates 0-2 dynamic "Because You Watched [Title]" shelves powered by TMDB
     * `/movie/{id}/recommendations` and `/tv/{id}/recommendations`.
     * - Rotates broadly across the user's watched/favorite/watching pool using an hourly + session seed.
     * - Samples across multiple TMDB pages and filters out already-watched & recently shown items.
     * - Dynamically omits the row on some discovery slots when `!forceShow` so it rotates naturally
     *   with other discovery rows instead of appearing as a mandatory permanent shelf every visit.
     */
    suspend fun loadBecauseYouWatchedRows(
        seeds: List<MediaItem>,
        cloudBaseUrl: String,
        prefs: UserPreferences,
        watchedIndex: WatchedIndex,
        maxRows: Int = 2,
        shuffleNonce: Int = 0,
        recentlyUsedSeedKeys: Set<String> = emptySet(),
        recentlyShownItemKeys: Set<String> = emptySet(),
        forceShow: Boolean = false,
    ): List<CatalogRow> = withContext(Dispatchers.Default) {
        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl)
        if (base.isBlank() || seeds.isEmpty()) return@withContext emptyList()
        val lang = prefs.tmdbLanguageTag()
        val isFrench = prefs.uiLanguage.equals("fr", ignoreCase = true)
        val bucketHour = currentTimeMillis() / (60L * 60L * 1000L)

        val candidates = selectDynamicBywSeeds(
            seeds = seeds,
            shuffleNonce = shuffleNonce,
            recentlyUsedSeedKeys = recentlyUsedSeedKeys,
            maxCandidates = maxRows * 3,
            bucketHour = bucketHour,
            forceShow = forceShow,
        )
        if (candidates.isEmpty()) return@withContext emptyList()

        val rng = kotlin.random.Random((bucketHour * 97L) xor (shuffleNonce * 1_301L))
        val todayIso = localDateIsoToday()

        val built = coroutineScope {
            candidates.map { seed ->
                async {
                    val tmdbId = resolveNumericTmdbId(base, seed, lang) ?: return@async null
                    val endpoint = if (seed.type == MediaType.SERIES) {
                        "/tv/$tmdbId/recommendations"
                    } else {
                        "/movie/$tmdbId/recommendations"
                    }
                    // Always start on page 1 (TMDB's most closely related picks); only fetch page 2 when thin.
                    val page1 = fetchTmdbV3ScoredList(
                        cloudBaseUrl = base,
                        path = endpoint,
                        params = mapOf("language" to lang, "page" to "1"),
                        defaultType = seed.type,
                    )
                    val prefiltered1 = page1.filter { (item, _) ->
                        filterByPreferences(listOf(item), prefs).isNotEmpty() &&
                            !watchedIndex.isWatched(item) &&
                            !item.isHiddenCatalogPlaceholder() &&
                            !item.isFutureUnreleased(todayIso) &&
                            !item.backdropUrl.isNullOrBlank() &&
                            item.canonicalKey() != seed.canonicalKey()
                    }
                    val combinedScored = if (prefiltered1.size < 12) {
                        val page2 = fetchTmdbV3ScoredList(
                            cloudBaseUrl = base,
                            path = endpoint,
                            params = mapOf("language" to lang, "page" to "2"),
                            defaultType = seed.type,
                        )
                        val prefiltered2 = page2.filter { (item, _) ->
                            filterByPreferences(listOf(item), prefs).isNotEmpty() &&
                                !watchedIndex.isWatched(item) &&
                                !item.isHiddenCatalogPlaceholder() &&
                                !item.isFutureUnreleased(todayIso) &&
                                !item.backdropUrl.isNullOrBlank() &&
                                item.canonicalKey() != seed.canonicalKey()
                        }
                        (prefiltered1 + prefiltered2).distinctBy { "${it.first.type}:${it.first.canonicalKey()}" }
                    } else {
                        prefiltered1.distinctBy { "${it.first.type}:${it.first.canonicalKey()}" }
                    }

                    val combined = selectRelevantRecommendations(
                        candidates = combinedScored,
                        recentlyShownKeys = recentlyShownItemKeys,
                        rng = rng,
                        limit = 20,
                        minRating = 6.3,
                        minVotes = if (seed.type == MediaType.SERIES) 60 else 120,
                    )

                    // Only emit when a seed yields strong unwatched recommendations.
                    if (combined.size < 5) return@async null
                    val rated = overlayImdbRatings(base, combined)
                    CatalogRow(
                        id = "byw_${seed.type.name.lowercase()}_${seed.canonicalKey()}",
                        title = if (isFrench) {
                            "Parce que vous avez regardé ${seed.title}"
                        } else {
                            "Because You Watched ${seed.title}"
                        },
                        sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                        items = rated,
                        mediaType = seed.type,
                    )
                }
            }.awaitAll().filterNotNull()
        }
        built.take(maxRows)
    }

    /**
     * Fetches a relevant recommendation pool from the user's seed titles (always page 1 first,
     * with quality/vote floors and tiered soft rotation) plus at most 25% popular trending picks
     * interleaved gently so Home discovery stays tailored without feeling completely random.
     */
    suspend fun loadRotatedHomeRecommendations(
        seeds: List<MediaItem>,
        cloudBaseUrl: String,
        prefs: UserPreferences,
        watchedIndex: WatchedIndex,
        shuffleNonce: Int = 0,
        recentlyShownKeys: Set<String> = emptySet(),
        limit: Int = 20,
    ): List<MediaItem> = withContext(Dispatchers.Default) {
        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl)
        if (base.isBlank()) return@withContext emptyList()
        val lang = prefs.tmdbLanguageTag()
        val bucketHour = currentTimeMillis() / (60L * 60L * 1000L)
        val rng = kotlin.random.Random((bucketHour * 53L) xor (shuffleNonce * 2_003L))
        val trendingPage = (abs((bucketHour.toInt() * 3) xor shuffleNonce) % 2) + 1
        val todayIso = localDateIsoToday()

        val uniqueSeeds = seeds
            .filter { it.title.isNotBlank() && !it.isLiveEvent }
            .distinctBy { "${it.type}:${it.canonicalKey()}" }
        val topSeeds = uniqueSeeds.take(12).shuffled(rng)
        val olderSeeds = uniqueSeeds.drop(12).take(18).shuffled(rng)
        val chosenSeeds = (topSeeds.take(2) + olderSeeds.take(2) + topSeeds.drop(2))
            .distinctBy { "${it.type}:${it.canonicalKey()}" }
            .take(4)

        val (seedBatches, trendingPool) = coroutineScope {
            val seedDefs = chosenSeeds.map { seed ->
                async {
                    val tmdbId = resolveNumericTmdbId(base, seed, lang) ?: return@async emptyList<Pair<MediaItem, Int>>()
                    val ep = if (seed.type == MediaType.SERIES) "/tv/$tmdbId/recommendations" else "/movie/$tmdbId/recommendations"
                    fetchTmdbV3ScoredList(base, ep, mapOf("language" to lang, "page" to "1"), seed.type)
                }
            }
            val movieTrend = async {
                fetchTmdbV3ScoredList(base, "/trending/movie/week", mapOf("language" to lang, "page" to trendingPage.toString()), MediaType.MOVIE)
            }
            val tvTrend = async {
                fetchTmdbV3ScoredList(base, "/trending/tv/week", mapOf("language" to lang, "page" to trendingPage.toString()), MediaType.SERIES)
            }
            seedDefs.map { it.await() } to (movieTrend.await() + tvTrend.await())
        }

        val personalizedFiltered = seedBatches.flatten()
            .filter { (item, _) ->
                filterByPreferences(listOf(item), prefs).isNotEmpty() &&
                    !watchedIndex.isWatched(item) &&
                    !item.isHiddenCatalogPlaceholder() &&
                    !item.isFutureUnreleased(todayIso) &&
                    !item.backdropUrl.isNullOrBlank()
            }
            .distinctBy { "${it.first.type}:${it.first.canonicalKey()}" }

        val personalizedSelected = selectRelevantRecommendations(
            candidates = personalizedFiltered,
            recentlyShownKeys = recentlyShownKeys,
            rng = rng,
            limit = limit,
            minRating = 6.4,
            minVotes = 80,
        )
        val personalizedKeys = personalizedSelected.map { "${it.type}:${it.canonicalKey()}" }.toSet()

        // Cap trending discovery sprinkling at <= 25% of row (max 5 items) unless personalized pool is tiny
        val maxTrending = if (personalizedSelected.size >= 12) (limit / 4).coerceAtMost(5) else (limit - personalizedSelected.size).coerceAtLeast(0)
        val trendingFiltered = trendingPool
            .filter { (item, votes) ->
                "${item.type}:${item.canonicalKey()}" !in personalizedKeys &&
                    filterByPreferences(listOf(item), prefs).isNotEmpty() &&
                    !watchedIndex.isWatched(item) &&
                    !item.isHiddenCatalogPlaceholder() &&
                    !item.isFutureUnreleased(todayIso) &&
                    !item.backdropUrl.isNullOrBlank() &&
                    votes >= 250 &&
                    (item.rating == null || item.rating >= 6.8)
            }
            .distinctBy { "${it.first.type}:${it.first.canonicalKey()}" }
        val trendingSelected = selectRelevantRecommendations(
            candidates = trendingFiltered,
            recentlyShownKeys = recentlyShownKeys,
            rng = rng,
            limit = maxTrending,
            minRating = 6.8,
            minVotes = 250,
        )

        val merged = ArrayList<MediaItem>(limit)
        val core = personalizedSelected.toMutableList()
        val spice = trendingSelected.toMutableList()
        var idx = 0
        while (merged.size < limit && (core.isNotEmpty() || spice.isNotEmpty())) {
            if (idx >= 3 && idx % 4 == 3 && spice.isNotEmpty()) {
                merged.add(spice.removeAt(0))
            } else if (core.isNotEmpty()) {
                merged.add(core.removeAt(0))
            } else if (spice.isNotEmpty()) {
                merged.add(spice.removeAt(0))
            }
            idx++
        }
        overlayImdbRatings(base, merged.take(limit))
    }

    /**
     * Fetches TMDB Details extras for a movie or TV show (localized & cached):
     * - Clickable Cast & Director/Creator list with portraits (`w185`)
     * - Movie Franchise Collection (`belongs_to_collection` -> `/collection/{id}`) sorted chronologically
     * - "More like this" recommendations + similar titles
     */
    suspend fun loadDetailExtras(
        item: MediaItem,
        cloudBaseUrl: String,
        prefs: UserPreferences,
    ): DetailExtrasResult = withContext(Dispatchers.Default) {
        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl).ifBlank {
            CloudAccountClient.DEFAULT_CLOUD_BASE_URL
        }
        if (base.isBlank() || item.isLiveEvent) return@withContext DetailExtrasResult()
        val lang = prefs.tmdbLanguageTag()
        val isFrench = lang.startsWith("fr", ignoreCase = true)
        val tmdbId = resolveNumericTmdbId(base, item, lang) ?: return@withContext DetailExtrasResult()
        val cacheKey = "$lang:${item.type}:$tmdbId"
        detailExtrasCacheMutex.withLock { detailExtrasCache[cacheKey] }?.let { return@withContext it }

        val path = if (item.type == MediaType.SERIES) "/tv/$tmdbId" else "/movie/$tmdbId"
        val append = if (item.type == MediaType.SERIES) {
            "credits,recommendations,similar"
        } else {
            "credits,recommendations,similar,release_dates"
        }
        val detailObj = fetchTmdbJsonObject(
            "$base/v1/tmdb$path?append_to_response=$append&language=${urlEncode(lang)}",
        ) ?: return@withContext DetailExtrasResult(tmdbId = tmdbId)

        // 1. Cast & Director/Creator list (Director/Creator included right in the Cast tab)
        val castMembers = ArrayList<CastMember>()
        val seenPersonIds = HashSet<Int>()

        if (item.type == MediaType.SERIES) {
            detailObj["created_by"]?.jsonArray?.forEach { el ->
                val obj = el.jsonObject
                val pid = obj["id"]?.jsonPrimitive?.intOrNull ?: return@forEach
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (name.isBlank() || !seenPersonIds.add(pid)) return@forEach
                val profilePath = obj["profile_path"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                castMembers.add(
                    CastMember(
                        id = pid,
                        name = name,
                        role = if (isFrench) "Créateur" else "Creator",
                        profileUrl = profilePath?.let { "https://image.tmdb.org/t/p/w185$it" },
                        isDirectorOrCreator = true,
                    ),
                )
            }
        } else {
            detailObj["credits"]?.jsonObject?.get("crew")?.jsonArray?.forEach { el ->
                val obj = el.jsonObject
                val job = obj["job"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (!job.equals("Director", ignoreCase = true)) return@forEach
                val pid = obj["id"]?.jsonPrimitive?.intOrNull ?: return@forEach
                val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (name.isBlank() || !seenPersonIds.add(pid)) return@forEach
                val profilePath = obj["profile_path"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                castMembers.add(
                    CastMember(
                        id = pid,
                        name = name,
                        role = if (isFrench) "Réalisateur" else "Director",
                        profileUrl = profilePath?.let { "https://image.tmdb.org/t/p/w185$it" },
                        isDirectorOrCreator = true,
                    ),
                )
            }
        }

        detailObj["credits"]?.jsonObject?.get("cast")?.jsonArray?.take(28)?.forEach { el ->
            val obj = el.jsonObject
            val pid = obj["id"]?.jsonPrimitive?.intOrNull ?: return@forEach
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (name.isBlank() || !seenPersonIds.add(pid)) return@forEach
            val character = obj["character"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val profilePath = obj["profile_path"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            castMembers.add(
                CastMember(
                    id = pid,
                    name = name,
                    role = character,
                    profileUrl = profilePath?.let { "https://image.tmdb.org/t/p/w185$it" },
                    isDirectorOrCreator = false,
                ),
            )
        }

        // 2. Movie Franchise Collection (belongs_to_collection -> /collection/{id})
        var collectionInfo: MovieCollectionInfo? = null
        if (item.type == MediaType.MOVIE) {
            val colObj = detailObj["belongs_to_collection"] as? JsonObject
            val colId = colObj?.get("id")?.jsonPrimitive?.intOrNull
            if (colId != null && colId > 0) {
                val colCacheKey = "$lang:$colId"
                collectionInfo = collectionCacheMutex.withLock { collectionCache[colCacheKey] }
                    ?: run {
                        val fetchedCol = fetchTmdbJsonObject(
                            "$base/v1/tmdb/collection/$colId?language=${urlEncode(lang)}",
                        )
                        val colName = fetchedCol?.get("name")?.jsonPrimitive?.contentOrNull?.trim()
                            ?: colObj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        val parts = fetchedCol?.get("parts")?.jsonArray?.mapNotNull { el ->
                            parseTmdbV3Item(el.jsonObject, MediaType.MOVIE)
                        }.orEmpty()
                            .distinctBy { it.tmdbId ?: it.id }
                            .sortedWith(
                                compareBy<MediaItem>(
                                    { it.releaseDate.isNullOrBlank() },
                                    { it.releaseDate ?: "9999-99-99" },
                                    { it.year ?: Int.MAX_VALUE },
                                ),
                            )
                        if (colName.isNotBlank() && parts.size >= 2) {
                            val builtCol = MovieCollectionInfo(
                                id = colId,
                                name = colName,
                                parts = overlayImdbRatings(base, parts),
                            )
                            collectionCacheMutex.withLock { putBounded(collectionCache, colCacheKey, builtCol, 16) }
                            builtCol
                        } else {
                            null
                        }
                    }
            }
        }

        // 3. "More like this" (recommendations + similar, deduplicated & excluding current title)
        val recItems = detailObj["recommendations"]?.jsonObject?.get("results")?.jsonArray?.mapNotNull { el ->
            parseTmdbV3Item(el.jsonObject, item.type)
        }.orEmpty()
        val simItems = detailObj["similar"]?.jsonObject?.get("results")?.jsonArray?.mapNotNull { el ->
            parseTmdbV3Item(el.jsonObject, item.type)
        }.orEmpty()
        val combinedSimilar = filterByPreferences(recItems + simItems, prefs)
            .filterNot { it.tmdbId == tmdbId || it.canonicalKey() == item.canonicalKey() }
            .filter { !it.posterUrl.isNullOrBlank() }
            .distinctBy { it.tmdbId ?: it.canonicalKey() }
            .take(24)
        val ratedSimilar = if (combinedSimilar.isNotEmpty()) {
            overlayImdbRatings(base, combinedSimilar)
        } else {
            emptyList()
        }

        val runtimeMinutes = if (item.type == MediaType.SERIES) {
            val epRunTimes = detailObj["episode_run_time"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.intOrNull?.takeIf { m -> m > 0 } }
                .orEmpty()
            if (epRunTimes.isNotEmpty()) {
                epRunTimes.average().toInt().takeIf { it > 0 }
            } else {
                detailObj["last_episode_to_air"]?.jsonObject
                    ?.get("runtime")?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
            }
        } else {
            detailObj["runtime"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
        }

        val showStatus = detailObj["status"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        val firstAirDate = (if (item.type == MediaType.SERIES) detailObj["first_air_date"] else detailObj["release_date"])
            ?.jsonPrimitive?.contentOrNull?.trim()?.take(10)?.takeIf { it.length == 10 }
        val theatricalHomeRelease = if (item.type == MediaType.MOVIE) {
            parseTheatricalHomeReleaseInfo(
                releaseDatesObj = detailObj["release_dates"]?.jsonObject,
                fallbackReleaseDate = firstAirDate ?: item.releaseDate,
                todayIso = localDateIsoToday(),
            )
        } else {
            TheatricalMovieHomeReleaseInfo()
        }
        val isTheatricalOnly = theatricalHomeRelease.isTheatricalOnly

        val result = DetailExtrasResult(
            tmdbId = tmdbId,
            runtimeMinutes = runtimeMinutes,
            castMembers = castMembers,
            collection = collectionInfo,
            similarItems = ratedSimilar,
            showStatus = showStatus,
            firstAirDate = firstAirDate,
            isTheatricalOnly = isTheatricalOnly,
            theatricalHomeRelease = theatricalHomeRelease,
        )
        detailExtrasCacheMutex.withLock { putBounded(detailExtrasCache, cacheKey, result, 24) }
        result
    }

    /**
     * Resolves expected VOD runtime in seconds using already-loaded metadata first, then
     * TMDB movie / episode / show runtime endpoints with in-memory caching.
     * Returns null for Live Sports or when TMDB metadata is unavailable.
     */
    suspend fun resolveExpectedRuntimeSec(
        item: MediaItem,
        detail: MediaDetail?,
        season: Int,
        episode: Int,
        cloudBaseUrl: String,
        prefs: UserPreferences,
    ): Int? = withContext(Dispatchers.Default) {
        if (item.isLiveEvent) return@withContext null

        val isSeries = item.type == MediaType.SERIES
        if (!isSeries) {
            (detail?.item?.runtimeMinutes ?: item.runtimeMinutes)?.takeIf { it > 0 }?.let {
                return@withContext it * 60
            }
        } else if (season > 0 && episode > 0) {
            detail?.seasons
                ?.firstOrNull { it.number == season }
                ?.episodes
                ?.firstOrNull { it.episode == episode }
                ?.runtimeMinutes
                ?.takeIf { it > 0 }
                ?.let { return@withContext it * 60 }
        }

        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl).ifBlank {
            CloudAccountClient.DEFAULT_CLOUD_BASE_URL
        }
        if (base.isNotBlank()) {
            val lang = prefs.tmdbLanguageTag()
            val tmdbId = resolveNumericTmdbId(base, detail?.item ?: item, lang)
            if (!tmdbId.isNullOrBlank()) {
                if (!isSeries) {
                    val mKey = "movie:$tmdbId"
                    expectedRuntimeCacheMutex.withLock { expectedRuntimeCache[mKey] }?.let {
                        return@withContext it * 60
                    }
                    val obj = fetchTmdbJsonObject("$base/v1/tmdb/movie/$tmdbId?language=en-US")
                    val mins = obj?.get("runtime")?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
                    if (mins != null) {
                        expectedRuntimeCacheMutex.withLock { putBounded(expectedRuntimeCache, mKey, mins, 64) }
                        return@withContext mins * 60
                    }
                } else {
                    if (season > 0 && episode > 0) {
                        val epKey = "tv:$tmdbId:S${season}E${episode}"
                        expectedRuntimeCacheMutex.withLock { expectedRuntimeCache[epKey] }?.let {
                            return@withContext it * 60
                        }
                        val epObj = fetchTmdbJsonObject(
                            "$base/v1/tmdb/tv/$tmdbId/season/$season/episode/$episode?language=en-US",
                        )
                        val epMins = epObj?.get("runtime")?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
                        if (epMins != null) {
                            expectedRuntimeCacheMutex.withLock { putBounded(expectedRuntimeCache, epKey, epMins, 64) }
                            return@withContext epMins * 60
                        }
                    }
                    val showKey = "tv_show:$tmdbId"
                    expectedRuntimeCacheMutex.withLock { expectedRuntimeCache[showKey] }?.let {
                        return@withContext it * 60
                    }
                    val showObj = fetchTmdbJsonObject("$base/v1/tmdb/tv/$tmdbId?language=en-US")
                    val runTimes = showObj?.get("episode_run_time")?.jsonArray
                        ?.mapNotNull { it.jsonPrimitive.intOrNull?.takeIf { m -> m > 0 } }
                        .orEmpty()
                    val showMins = runTimes.firstOrNull()
                        ?: showObj?.get("last_episode_to_air")?.jsonObject
                            ?.get("runtime")?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
                    if (showMins != null) {
                        expectedRuntimeCacheMutex.withLock { putBounded(expectedRuntimeCache, showKey, showMins, 64) }
                        return@withContext showMins * 60
                    }
                }
            }
        }

        (detail?.item?.runtimeMinutes ?: item.runtimeMinutes)?.takeIf { it > 0 }?.times(60)
    }

    private val missingPortraitCacheMutex = Mutex()
    private val missingPortraitCache = HashMap<Int, String>()

    /**
     * Resolves missing cast/director portraits using TMDB person images and TMDB person search
     * (zero Simkl API calls). Results (including misses) are cached in memory up to 400 entries.
     */
    suspend fun resolveMissingCastPortraits(
        missingMembers: List<CastMember>,
        cloudBaseUrl: String,
    ): Map<Int, String> = withContext(Dispatchers.Default) {
        if (missingMembers.isEmpty()) return@withContext emptyMap()
        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl).ifBlank {
            CloudAccountClient.DEFAULT_CLOUD_BASE_URL
        }
        if (base.isBlank()) return@withContext emptyMap()

        val resolved = LinkedHashMap<Int, String>()
        val uncached = ArrayList<CastMember>()
        missingPortraitCacheMutex.withLock {
            for (member in missingMembers) {
                if (member.id <= 0 || member.name.isBlank()) continue
                val cached = missingPortraitCache[member.id]
                if (cached != null) {
                    if (cached.isNotBlank()) resolved[member.id] = cached
                } else {
                    uncached.add(member)
                }
            }
        }
        if (uncached.isEmpty()) return@withContext resolved

        val targets = uncached
            .sortedByDescending { it.isDirectorOrCreator }
            .distinctBy { it.id }
            .take(4)
        val sem = Semaphore(3)

        fun normalizeTmdbProfilePath(raw: String?): String? {
            val clean = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
            val path = if (clean.startsWith("/")) clean else "/$clean"
            return "https://image.tmdb.org/t/p/w185$path"
        }

        val fetched = coroutineScope {
            targets.map { member ->
                async {
                    sem.withPermit {
                        var url: String? = null
                        val personObj = fetchTmdbJsonObject(
                            "$base/v1/tmdb/person/${member.id}?append_to_response=images",
                        )
                        url = normalizeTmdbProfilePath(personObj?.get("profile_path")?.jsonPrimitive?.contentOrNull)
                        if (url == null) {
                            val profiles = (personObj?.get("images") as? JsonObject)
                                ?.get("profiles") as? JsonArray
                            val firstPath = profiles
                                ?.firstOrNull()
                                ?.let { (it as? JsonObject)?.get("file_path")?.jsonPrimitive?.contentOrNull }
                            url = normalizeTmdbProfilePath(firstPath)
                        }
                        if (url == null) {
                            val searchObj = fetchTmdbJsonObject(
                                "$base/v1/tmdb/search/person?query=${urlEncode(member.name.trim())}&page=1",
                            )
                            val results = searchObj?.get("results") as? JsonArray
                            val exactNorm = member.name.trim().lowercase()
                            val hit = results?.firstOrNull { el ->
                                val obj = el as? JsonObject ?: return@firstOrNull false
                                val n = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase()
                                val p = obj["profile_path"]?.jsonPrimitive?.contentOrNull
                                n == exactNorm && !p.isNullOrBlank()
                            } as? JsonObject
                            url = normalizeTmdbProfilePath(hit?.get("profile_path")?.jsonPrimitive?.contentOrNull)
                        }
                        member.id to url.orEmpty()
                    }
                }
            }.awaitAll()
        }

        missingPortraitCacheMutex.withLock {
            if (missingPortraitCache.size > 400) {
                missingPortraitCache.clear()
            }
            for ((id, url) in fetched) {
                missingPortraitCache[id] = url
                if (url.isNotBlank()) {
                    resolved[id] = url
                }
            }
        }
        resolved
    }

    /**
     * Fetches TMDB Person Filmography (`/person/{id}?append_to_response=combined_credits`),
     * localized with English biography fallback when French bio is empty, and deduplicated
     * Known For / Movies / Series lists sorted by popularity & vote count.
     */
    suspend fun loadPersonFilmography(
        personId: Int,
        cloudBaseUrl: String,
        prefs: UserPreferences,
    ): PersonFilmography? = withContext(Dispatchers.Default) {
        if (personId <= 0) return@withContext null
        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl).ifBlank {
            CloudAccountClient.DEFAULT_CLOUD_BASE_URL
        }
        if (base.isBlank()) return@withContext null
        val lang = prefs.tmdbLanguageTag()
        val isFrench = lang.startsWith("fr", ignoreCase = true)
        val cacheKey = "$lang:$personId"
        personCacheMutex.withLock { personFilmographyCache[cacheKey] }?.let { return@withContext it }

        val obj = fetchTmdbJsonObject(
            "$base/v1/tmdb/person/$personId?append_to_response=combined_credits&language=${urlEncode(lang)}",
        ) ?: return@withContext null

        val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (name.isBlank()) return@withContext null
        val department = obj["known_for_department"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val birthday = obj["birthday"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        val placeOfBirth = obj["place_of_birth"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        val profilePath = obj["profile_path"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        var bio = obj["biography"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()

        // English fallback if French biography is empty
        if (bio.isBlank() && isFrench) {
            val enObj = fetchTmdbJsonObject("$base/v1/tmdb/person/$personId?language=en-US")
            bio = enObj?.get("biography")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        }

        val creditsObj = obj["combined_credits"] as? JsonObject
        val castArr = creditsObj?.get("cast")?.jsonArray.orEmpty()
        val crewArr = creditsObj?.get("crew")?.jsonArray.orEmpty()

        data class ScoredCredit(val item: MediaItem, val score: Double, val voteCount: Int)
        val byKey = LinkedHashMap<String, ScoredCredit>()

        fun ingestCreditArray(arr: List<kotlinx.serialization.json.JsonElement>, isCrew: Boolean) {
            for (el in arr) {
                val c = el as? JsonObject ?: continue
                if (isCrew) {
                    val job = c["job"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val relevantJob = job.equals("Director", ignoreCase = true) ||
                        job.equals("Creator", ignoreCase = true) ||
                        job.equals("Writer", ignoreCase = true) ||
                        job.equals("Screenplay", ignoreCase = true) ||
                        job.equals("Executive Producer", ignoreCase = true) ||
                        job.equals("Producer", ignoreCase = true)
                    if (!relevantJob) continue
                }
                val parsed = parseTmdbV3Item(c, defaultType = null) ?: continue
                if (parsed.posterUrl.isNullOrBlank()) continue
                val pop = c["popularity"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                val votes = c["vote_count"]?.jsonPrimitive?.intOrNull ?: 0
                val score = (votes.coerceAtMost(5000) * 0.25) + (pop * 4.0) + ((parsed.rating ?: 0.0) * 3.0)
                val key = "${parsed.type}:${parsed.tmdbId ?: parsed.id}"
                val existing = byKey[key]
                if (existing == null || score > existing.score) {
                    byKey[key] = ScoredCredit(parsed, score, votes)
                }
            }
        }

        if (department.equals("Directing", ignoreCase = true)) {
            ingestCreditArray(crewArr, isCrew = true)
            ingestCreditArray(castArr, isCrew = false)
        } else {
            ingestCreditArray(castArr, isCrew = false)
            ingestCreditArray(crewArr, isCrew = true)
        }

        val allSorted = byKey.values
            .sortedWith(compareByDescending<ScoredCredit> { it.score }.thenByDescending { it.voteCount })
            .map { it.item }

        val knownFor = allSorted.take(24)
        val movies = allSorted.filter { it.type == MediaType.MOVIE }.take(60)
        val series = allSorted.filter { it.type == MediaType.SERIES }.take(60)

        val result = PersonFilmography(
            id = personId,
            name = name,
            knownForDepartment = department,
            birthday = birthday,
            placeOfBirth = placeOfBirth,
            biography = bio,
            profileUrl = profilePath?.let { "https://image.tmdb.org/t/p/w342$it" },
            knownFor = knownFor,
            movies = movies,
            series = series,
        )
        personCacheMutex.withLock { putBounded(personFilmographyCache, cacheKey, result, 16) }
        result
    }

    /**
     * Checks TMDB `/movie/{id}/release_dates` for a movie's digital/theatrical streaming release date
     * (type 4 = Digital, type 3 = Theatrical) in US/CA/FR to power Watchlist New Film Releases alerts.
     */
    suspend fun resolveMovieDigitalReleaseDate(
        item: MediaItem,
        cloudBaseUrl: String,
        langTag: String,
    ): String? = withContext(Dispatchers.Default) {
        if (item.type != MediaType.MOVIE) return@withContext null
        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl).ifBlank {
            CloudAccountClient.DEFAULT_CLOUD_BASE_URL
        }
        if (base.isBlank()) return@withContext null
        val tmdbId = resolveNumericTmdbId(base, item, langTag) ?: return@withContext null
        val obj = fetchTmdbJsonObject("$base/v1/tmdb/movie/$tmdbId/release_dates") ?: return@withContext null
        val results = obj["results"]?.jsonArray ?: return@withContext null
        val preferredRegions = listOf("CA", "US", "FR", "GB")
        var bestDigital: String? = null
        for (region in preferredRegions) {
            val regionObj = results.firstOrNull {
                it.jsonObject["iso_3166_1"]?.jsonPrimitive?.contentOrNull.equals(region, ignoreCase = true)
            }?.jsonObject ?: continue
            val dates = regionObj["release_dates"]?.jsonArray ?: continue
            val digitalDate = dates.firstOrNull {
                it.jsonObject["type"]?.jsonPrimitive?.intOrNull == 4
            }?.jsonObject?.get("release_date")?.jsonPrimitive?.contentOrNull?.take(10)
            if (!digitalDate.isNullOrBlank()) {
                bestDigital = digitalDate
                break
            }
        }
        bestDigital ?: item.releaseDate?.take(10)
    }

    /**
     * Checks whether a movie is currently in theaters only (released theatrically within the last
     * 150 days, with NO Digital [type 4], Physical/Blu-Ray [type 5], or TV [type 6] release on or
     * before today). Reuses cached detail extras when available.
     */
    suspend fun resolveTheatricalHomeReleaseInfo(
        item: MediaItem,
        cloudBaseUrl: String,
        langTag: String,
    ): TheatricalMovieHomeReleaseInfo = withContext(Dispatchers.Default) {
        if (item.type != MediaType.MOVIE || item.isUnreleased || item.isLiveEvent) {
            return@withContext TheatricalMovieHomeReleaseInfo()
        }
        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl).ifBlank {
            CloudAccountClient.DEFAULT_CLOUD_BASE_URL
        }
        if (base.isBlank()) return@withContext TheatricalMovieHomeReleaseInfo()
        val tmdbId = resolveNumericTmdbId(base, item, langTag)
            ?: return@withContext TheatricalMovieHomeReleaseInfo()
        theatricalHomeReleaseCacheMutex.withLock { theatricalHomeReleaseCache[tmdbId] }
            ?.let { return@withContext it }
        val cacheKey = "$langTag:${item.type}:$tmdbId"
        detailExtrasCacheMutex.withLock { detailExtrasCache[cacheKey] }?.let { cached ->
            theatricalHomeReleaseCacheMutex.withLock {
                putBounded(theatricalHomeReleaseCache, tmdbId, cached.theatricalHomeRelease, 64)
            }
            return@withContext cached.theatricalHomeRelease
        }
        val obj = fetchTmdbJsonObject("$base/v1/tmdb/movie/$tmdbId/release_dates")
            ?: return@withContext TheatricalMovieHomeReleaseInfo()
        val info = parseTheatricalHomeReleaseInfo(obj, item.releaseDate, localDateIsoToday())
        theatricalHomeReleaseCacheMutex.withLock { putBounded(theatricalHomeReleaseCache, tmdbId, info, 64) }
        info
    }

    suspend fun checkMovieTheatricalOnly(
        item: MediaItem,
        cloudBaseUrl: String,
        langTag: String,
    ): Boolean = resolveTheatricalHomeReleaseInfo(item, cloudBaseUrl, langTag).isTheatricalOnly

    /**
     * Multi-page over-sampled pre-search trending pool (no artificial `.take(8)` cap).
     * Fetches pages 1–2 of Movies and TV Shows before applying preference and artwork filtering.
     */
    suspend fun loadPreSearchTrending(
        cloudBaseUrl: String,
        prefs: UserPreferences,
        targetCount: Int = 40,
    ): List<MediaItem> = withContext(Dispatchers.Default) {
        val lang = prefs.tmdbLanguageTag()
        val excludeAnim = !prefs.isCategoryEnabled(ContentCategory.ANIMATION)
        val moviesEnabled = prefs.isCategoryEnabled(ContentCategory.MOVIES)
        val showsEnabled = prefs.isCategoryEnabled(ContentCategory.TV_SERIES)

        val collected = ArrayList<MediaItem>(targetCount + 12)
        val seen = HashSet<String>()
        for (page in 1..3) {
            if (collected.size >= targetCount) break
            val (mov, tv) = coroutineScope {
                val mDef = async {
                    if (moviesEnabled) {
                        fetchDiscoverSingleType(cloudBaseUrl, MediaType.MOVIE, DiscoverSortOption.TRENDING, null, page.toString(), lang, excludeAnim)
                    } else {
                        emptyList()
                    }
                }
                val tDef = async {
                    if (showsEnabled) {
                        fetchDiscoverSingleType(cloudBaseUrl, MediaType.SERIES, DiscoverSortOption.TRENDING, null, page.toString(), lang, excludeAnim)
                    } else {
                        emptyList()
                    }
                }
                mDef.await() to tDef.await()
            }
            val batch = filterByPreferences(interleaveLists(mov, tv), prefs)
                .filter { !it.posterUrl.isNullOrBlank() || !it.backdropUrl.isNullOrBlank() }
            for (item in batch) {
                if (seen.add("${item.type}:${item.canonicalKey()}")) {
                    collected.add(item)
                }
            }
        }
        overlayImdbRatings(cloudBaseUrl, collected)
    }

    /**
     * Builds full-density recommended carousels for the Search tab:
     * - Over-samples multiple pages (pages 1..3) BEFORE filtering (watched exclusion, Animation toggle,
     *   enabled categories, valid artwork) and automatically backfills whenever duplicates or filters shrink a row.
     * - Targets 20 unique cards per carousel (minimum 18–20+) with smart cross-row deduplication that never
     *   starves lower rows.
     * - Hides any row cleanly only if it genuinely has 0 valid items after backfilling.
     */
    suspend fun loadSearchRecommendedRows(
        cloudBaseUrl: String,
        prefs: UserPreferences,
        simklConnected: Boolean,
        simklRecMovies: List<MediaItem>,
        simklRecShows: List<MediaItem>,
        watchedIndex: WatchedIndex = WatchedIndex.EMPTY,
        filterType: MediaType? = null,
        targetPerRow: Int = 20,
    ): List<CatalogRow> = withContext(Dispatchers.Default) {
        val isFrench = prefs.uiLanguage.equals("fr", ignoreCase = true)
        val lang = prefs.tmdbLanguageTag()
        val excludeAnim = !prefs.isCategoryEnabled(ContentCategory.ANIMATION)
        val allowMovies = prefs.isCategoryEnabled(ContentCategory.MOVIES) && (filterType == null || filterType == MediaType.MOVIE)
        val allowShows = prefs.isCategoryEnabled(ContentCategory.TV_SERIES) && (filterType == null || filterType == MediaType.SERIES)

        fun MediaItem.hasValidArtwork(): Boolean =
            !posterUrl.isNullOrBlank() || !backdropUrl.isNullOrBlank()

        fun isValidCandidate(item: MediaItem, excludeWatched: Boolean): Boolean {
            if (!item.hasValidArtwork()) return false
            if (filterType != null && item.type != filterType) return false
            if (excludeWatched && watchedIndex.isWatched(item)) return false
            return true
        }

        val usedKeys = HashSet<String>()

        suspend fun fillRow(
            initialSeeds: List<MediaItem>,
            excludeWatched: Boolean,
            fetchPage: suspend (Int) -> List<MediaItem>,
        ): List<MediaItem> {
            val out = ArrayList<MediaItem>(targetPerRow)
            fun ingest(items: List<MediaItem>) {
                val filtered = filterByPreferences(items, prefs)
                for (item in filtered) {
                    if (!isValidCandidate(item, excludeWatched)) continue
                    val key = "${item.type}:${item.canonicalKey()}"
                    if (usedKeys.add(key)) {
                        out.add(item)
                        if (out.size >= targetPerRow) return
                    }
                }
            }

            ingest(initialSeeds)
            var page = 1
            while (out.size < targetPerRow && page <= 4) {
                val batch = fetchPage(page)
                if (batch.isEmpty()) break
                ingest(batch)
                page++
            }
            // If watched exclusion was very aggressive (heavy Simkl user), backfill remaining slots with unwatched-preferred popular items
            if (out.size < targetPerRow && excludeWatched) {
                var fbPage = 1
                while (out.size < targetPerRow && fbPage <= 3) {
                    val batch = filterByPreferences(fetchPage(fbPage), prefs)
                    if (batch.isEmpty()) break
                    for (item in batch) {
                        if (!item.hasValidArtwork()) continue
                        if (filterType != null && item.type != filterType) continue
                        val key = "${item.type}:${item.canonicalKey()}"
                        if (usedKeys.add(key)) {
                            out.add(item)
                            if (out.size >= targetPerRow) break
                        }
                    }
                    fbPage++
                }
            }
            return overlayImdbRatings(cloudBaseUrl, out)
        }

        // Pre-fetch page 1 pools concurrently so Search loads fast while still over-sampling on demand
        val pools = coroutineScope {
            val tm = async { if (allowMovies) fetchDiscoverSingleType(cloudBaseUrl, MediaType.MOVIE, DiscoverSortOption.TRENDING, null, "1", lang, excludeAnim) else emptyList() }
            val tt = async { if (allowShows) fetchDiscoverSingleType(cloudBaseUrl, MediaType.SERIES, DiscoverSortOption.TRENDING, null, "1", lang, excludeAnim) else emptyList() }
            val pm = async { if (allowMovies) fetchDiscoverSingleType(cloudBaseUrl, MediaType.MOVIE, DiscoverSortOption.MOST_POPULAR, null, "1", lang, excludeAnim) else emptyList() }
            val pt = async { if (allowShows) fetchDiscoverSingleType(cloudBaseUrl, MediaType.SERIES, DiscoverSortOption.MOST_POPULAR, null, "1", lang, excludeAnim) else emptyList() }
            val rm = async { if (allowMovies) fetchDiscoverSingleType(cloudBaseUrl, MediaType.MOVIE, DiscoverSortOption.TOP_RATED, null, "1", lang, excludeAnim) else emptyList() }
            val rt = async { if (allowShows) fetchDiscoverSingleType(cloudBaseUrl, MediaType.SERIES, DiscoverSortOption.TOP_RATED, null, "1", lang, excludeAnim) else emptyList() }
            listOf(tm.await(), tt.await(), pm.await(), pt.await(), rm.await(), rt.await())
        }
        val p1TrendMov = pools[0]
        val p1TrendTv = pools[1]
        val p1PopMov = pools[2]
        val p1PopTv = pools[3]
        val p1TopMov = pools[4]
        val p1TopTv = pools[5]

        val rows = ArrayList<CatalogRow>(4)

        // Row 1: Recommended For You (Simkl personalized blended + unwatched backfill) OR Trending Now
        val recSeeds = when (filterType) {
            MediaType.MOVIE -> simklRecMovies
            MediaType.SERIES -> simklRecShows
            null -> interleaveLists(simklRecMovies, simklRecShows)
        }
        val row1Items = fillRow(
            initialSeeds = recSeeds,
            excludeWatched = simklConnected,
        ) { page ->
            if (page == 1) {
                interleaveLists(p1TrendMov, p1TrendTv)
            } else {
                coroutineScope {
                    val m = async { if (allowMovies) fetchDiscoverSingleType(cloudBaseUrl, MediaType.MOVIE, DiscoverSortOption.TRENDING, null, page.toString(), lang, excludeAnim) else emptyList() }
                    val t = async { if (allowShows) fetchDiscoverSingleType(cloudBaseUrl, MediaType.SERIES, DiscoverSortOption.TRENDING, null, page.toString(), lang, excludeAnim) else emptyList() }
                    interleaveLists(m.await(), t.await())
                }
            }
        }
        if (row1Items.isNotEmpty()) {
            rows.add(
                CatalogRow(
                    id = "search_recommended",
                    title = if (simklConnected) {
                        if (isFrench) "Recommandé pour vous" else "Recommended For You"
                    } else {
                        if (isFrench) "Tendances du moment" else "Trending Now"
                    },
                    sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                    items = row1Items,
                    mediaType = filterType ?: MediaType.MOVIE,
                ),
            )
        }

        // Row 2: Popular Movies (if Movies allowed)
        if (allowMovies) {
            val movieItems = fillRow(
                initialSeeds = p1PopMov,
                excludeWatched = false,
            ) { page ->
                fetchDiscoverSingleType(cloudBaseUrl, MediaType.MOVIE, DiscoverSortOption.MOST_POPULAR, null, (page + 1).toString(), lang, excludeAnim)
            }
            if (movieItems.isNotEmpty()) {
                rows.add(
                    CatalogRow(
                        id = "search_popular_movies",
                        title = if (isFrench) "Films populaires" else "Popular Movies",
                        sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                        items = movieItems,
                        mediaType = MediaType.MOVIE,
                    ),
                )
            }
        }

        // Row 3: Popular TV Shows (if Shows allowed)
        if (allowShows) {
            val showItems = fillRow(
                initialSeeds = p1PopTv,
                excludeWatched = false,
            ) { page ->
                fetchDiscoverSingleType(cloudBaseUrl, MediaType.SERIES, DiscoverSortOption.MOST_POPULAR, null, (page + 1).toString(), lang, excludeAnim)
            }
            if (showItems.isNotEmpty()) {
                rows.add(
                    CatalogRow(
                        id = "search_popular_shows",
                        title = if (isFrench) "Séries TV populaires" else "Popular TV Shows",
                        sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                        items = showItems,
                        mediaType = MediaType.SERIES,
                    ),
                )
            }
        }

        // Row 4: Top Rated Picks (blended or filtered by type, deduped cleanly against rows 1..3)
        val topRatedItems = fillRow(
            initialSeeds = interleaveLists(p1TopMov, p1TopTv),
            excludeWatched = false,
        ) { page ->
            coroutineScope {
                val m = async { if (allowMovies) fetchDiscoverSingleType(cloudBaseUrl, MediaType.MOVIE, DiscoverSortOption.TOP_RATED, null, (page + 1).toString(), lang, excludeAnim) else emptyList() }
                val t = async { if (allowShows) fetchDiscoverSingleType(cloudBaseUrl, MediaType.SERIES, DiscoverSortOption.TOP_RATED, null, (page + 1).toString(), lang, excludeAnim) else emptyList() }
                interleaveLists(m.await(), t.await())
            }
        }
        if (topRatedItems.isNotEmpty()) {
            rows.add(
                CatalogRow(
                    id = "search_top_rated",
                    title = if (isFrench) "Les mieux notés" else "Top Rated Picks",
                    sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                    items = topRatedItems,
                    mediaType = filterType ?: MediaType.MOVIE,
                ),
            )
        }

        rows
    }

    suspend fun loadMoreSearchRowPage(
        rowId: String,
        page: Int,
        cloudBaseUrl: String,
        prefs: UserPreferences,
        existingKeys: Set<String>,
        filterType: MediaType? = null,
    ): List<MediaItem> = withContext(Dispatchers.Default) {
        val lang = prefs.tmdbLanguageTag()
        val excludeAnim = !prefs.isCategoryEnabled(ContentCategory.ANIMATION)
        val allowMovies = prefs.isCategoryEnabled(ContentCategory.MOVIES) && (filterType == null || filterType == MediaType.MOVIE)
        val allowShows = prefs.isCategoryEnabled(ContentCategory.TV_SERIES) && (filterType == null || filterType == MediaType.SERIES)
        val p = page.coerceAtLeast(1).toString()

        val raw = when (rowId) {
            "search_popular_movies" -> if (allowMovies) {
                fetchDiscoverSingleType(cloudBaseUrl, MediaType.MOVIE, DiscoverSortOption.MOST_POPULAR, null, p, lang, excludeAnim)
            } else {
                emptyList()
            }
            "search_popular_shows" -> if (allowShows) {
                fetchDiscoverSingleType(cloudBaseUrl, MediaType.SERIES, DiscoverSortOption.MOST_POPULAR, null, p, lang, excludeAnim)
            } else {
                emptyList()
            }
            "search_top_rated" -> coroutineScope {
                val m = async { if (allowMovies) fetchDiscoverSingleType(cloudBaseUrl, MediaType.MOVIE, DiscoverSortOption.TOP_RATED, null, p, lang, excludeAnim) else emptyList() }
                val t = async { if (allowShows) fetchDiscoverSingleType(cloudBaseUrl, MediaType.SERIES, DiscoverSortOption.TOP_RATED, null, p, lang, excludeAnim) else emptyList() }
                interleaveLists(m.await(), t.await())
            }
            else -> coroutineScope {
                val m = async { if (allowMovies) fetchDiscoverSingleType(cloudBaseUrl, MediaType.MOVIE, DiscoverSortOption.TRENDING, null, p, lang, excludeAnim) else emptyList() }
                val t = async { if (allowShows) fetchDiscoverSingleType(cloudBaseUrl, MediaType.SERIES, DiscoverSortOption.TRENDING, null, p, lang, excludeAnim) else emptyList() }
                interleaveLists(m.await(), t.await())
            }
        }

        val cleaned = filterByPreferences(raw, prefs)
            .filter { (!it.posterUrl.isNullOrBlank() || !it.backdropUrl.isNullOrBlank()) && (filterType == null || it.type == filterType) }
            .filter { "${it.type}:${it.canonicalKey()}" !in existingKeys }
            .distinctBy { "${it.type}:${it.canonicalKey()}" }
        overlayImdbRatings(cloudBaseUrl, cleaned)
    }

    suspend fun overlayImdbRatings(cloudBaseUrl: String, items: List<MediaItem>): List<MediaItem> {
        if (cloudBaseUrl.isBlank() || items.isEmpty()) return items
        val ids = items.mapNotNull { it.imdbId?.takeIf { id -> id.startsWith("tt") } }.distinct()
        if (ids.isEmpty()) return items
        val ratings = runCatching { cloudClient.lookupImdbRatings(cloudBaseUrl, ids) }.getOrDefault(emptyMap())
        if (ratings.isEmpty()) return items
        return items.map { item ->
            val hit = item.imdbId?.let { ratings[it] }
            if (hit != null && hit.rating > 0.0) item.copy(rating = hit.rating) else item
        }
    }

    private suspend fun fetchDiscoverSingleType(
        cloudBaseUrl: String,
        type: MediaType,
        sortOption: DiscoverSortOption,
        genreChip: TmdbGenreChip?,
        page: String,
        lang: String,
        excludeAnim: Boolean,
        fallbackCatalogId: String = "tmdb.top",
        quebecOnly: Boolean = false,
    ): List<MediaItem> = fetchDiscoverSingleTypePaged(
        cloudBaseUrl = cloudBaseUrl,
        type = type,
        sortOption = sortOption,
        genreChip = genreChip,
        page = page,
        lang = lang,
        excludeAnim = excludeAnim,
        fallbackCatalogId = fallbackCatalogId,
        quebecOnly = quebecOnly,
    ).items

    private suspend fun fetchDiscoverSingleTypePaged(
        cloudBaseUrl: String,
        type: MediaType,
        sortOption: DiscoverSortOption,
        genreChip: TmdbGenreChip?,
        page: String,
        lang: String,
        excludeAnim: Boolean,
        fallbackCatalogId: String = "tmdb.top",
        quebecOnly: Boolean = false,
        provider: StreamingServiceChip? = null,
        brand: BrandEntity? = null,
        moodFilter: DiscoverMoodFilter? = null,
        yearFilter: DiscoverYearFilter? = null,
        countryCode: String? = null,
        languageCode: String? = null,
        minRating: Double? = null,
        hidePre1995: Boolean = false,
    ): PagedMediaResult {
        if (brand != null) {
            val brandQuery = if (type == MediaType.SERIES) brand.effectiveTvQuery else brand.effectiveMovieQuery
            if (brandQuery.isEmpty()) return PagedMediaResult(emptyList(), hasMore = false)
        }
        if (hidePre1995 && yearFilter?.endYear != null && yearFilter.endYear!! < 1995) {
            return PagedMediaResult(emptyList(), hasMore = false)
        }
        val isQuebec = quebecOnly && (type == MediaType.MOVIE || type == MediaType.SERIES)
        val effectiveGenreChip = if (isQuebec) null else genreChip
        // Never send Movie-only genre IDs to /discover/tv or TV-only genre IDs to /discover/movie
        val resolvedGenreParam = effectiveGenreChip?.let { resolveDiscoverGenreParam(it.id, type) }
        if (effectiveGenreChip != null && resolvedGenreParam == null) {
            return PagedMediaResult(emptyList(), hasMore = false)
        }
        val hasExtraFilters = provider != null ||
            brand != null ||
            moodFilter != null ||
            yearFilter != null ||
            !countryCode.isNullOrBlank() ||
            !languageCode.isNullOrBlank() ||
            minRating != null
        val path = when {
            isQuebec -> if (type == MediaType.SERIES) "/discover/tv" else "/discover/movie"
            sortOption == DiscoverSortOption.TRENDING && effectiveGenreChip == null && !hasExtraFilters ->
                if (type == MediaType.SERIES) "/trending/tv/week" else "/trending/movie/week"
            type == MediaType.SERIES -> "/discover/tv"
            else -> "/discover/movie"
        }
        val params = LinkedHashMap<String, String>().apply {
            put("language", lang)
            put("page", page)
            if (path.startsWith("/discover/")) {
                if (isQuebec) {
                    // Genuine Quebec cinema & TV: CA origin + strict 2-letter ISO 639-1 fr original language,
                    // popularity.desc default, no conflicting genre ID or high vote_count floor.
                    put("with_origin_country", "CA")
                    put("with_original_language", "fr")
                    put(
                        "sort_by",
                        when (sortOption) {
                            DiscoverSortOption.MOST_POPULAR, DiscoverSortOption.TRENDING, DiscoverSortOption.SHORTEST_RUNTIME -> "popularity.desc"
                            DiscoverSortOption.TOP_RATED -> "vote_average.desc"
                            DiscoverSortOption.NEWEST ->
                                if (type == MediaType.SERIES) "first_air_date.desc" else "primary_release_date.desc"
                            DiscoverSortOption.TITLE_AZ ->
                                if (type == MediaType.SERIES) "name.asc" else "title.asc"
                        },
                    )
                    if (sortOption == DiscoverSortOption.NEWEST) {
                        put(
                            if (type == MediaType.SERIES) "first_air_date.lte" else "primary_release_date.lte",
                            localDateIsoToday(),
                        )
                    }
                    if (type == MediaType.MOVIE && sortOption == DiscoverSortOption.TOP_RATED) {
                        put("vote_count.gte", "10")
                    }
                } else {
                    applyDiscoverSortParams(this, type, sortOption, isScoped = effectiveGenreChip != null || hasExtraFilters)
                    if (resolvedGenreParam != null) put("with_genres", resolvedGenreParam)
                }
                if (brand != null) {
                    val brandQuery = if (type == MediaType.SERIES) brand.effectiveTvQuery else brand.effectiveMovieQuery
                    putAll(brandQuery)
                } else if (provider != null) {
                    put("with_watch_providers", provider.tmdbProviderIds)
                    put("watch_region", provider.watchRegion)
                    put("with_watch_monetization_types", "flatrate")
                }
                if (!isQuebec && !countryCode.isNullOrBlank()) {
                    put("with_origin_country", countryCode)
                }
                if (!isQuebec && !languageCode.isNullOrBlank()) {
                    put("with_original_language", languageCode)
                }
                if (minRating != null && minRating > 0.0) {
                    put("vote_average.gte", minRating.toString())
                    val minVotes = when {
                        minRating >= 8.0 -> 250
                        minRating >= 7.0 -> 150
                        else -> 80
                    }
                    val existing = this["vote_count.gte"]?.toIntOrNull() ?: 0
                    if (existing < minVotes) put("vote_count.gte", minVotes.toString())
                }
                when (moodFilter) {
                    DiscoverMoodFilter.UNDER_95_MINS -> if (type == MediaType.MOVIE) {
                        put("with_runtime.lte", "95")
                        put("with_runtime.gte", "40")
                        if (!containsKey("vote_count.gte")) put("vote_count.gte", "50")
                    }
                    DiscoverMoodFilter.ACCLAIMED_8_PLUS -> {
                        put("vote_average.gte", "8.0")
                        val existing = this["vote_count.gte"]?.toIntOrNull() ?: 0
                        if (existing < 250) put("vote_count.gte", "250")
                    }
                    DiscoverMoodFilter.HIDDEN_GEMS -> {
                        put("vote_average.gte", "7.5")
                        put("vote_count.gte", "80")
                        put("vote_count.lte", "1200")
                    }
                    null -> Unit
                }
                if (yearFilter != null) {
                    val gteKey = if (type == MediaType.SERIES) "first_air_date.gte" else "primary_release_date.gte"
                    val lteKey = if (type == MediaType.SERIES) "first_air_date.lte" else "primary_release_date.lte"
                    yearFilter.startDate?.let { put(gteKey, it) }
                    yearFilter.endDate?.let { put(lteKey, it) }
                }
                if (hidePre1995) {
                    val gteKey = if (type == MediaType.SERIES) "first_air_date.gte" else "primary_release_date.gte"
                    val cur = this[gteKey]
                    if (cur == null || cur < "1995-01-01") put(gteKey, "1995-01-01")
                }
                if (excludeAnim) put("without_genres", "16")
            }
        }
        var v3 = fetchTmdbV3PageRaw(cloudBaseUrl, path, params, type)
        if (v3.items.isEmpty() && sortOption == DiscoverSortOption.TRENDING && path.startsWith("/discover/")) {
            params.remove("air_date.gte")
            val gteKey = if (type == MediaType.SERIES) "first_air_date.gte" else "primary_release_date.gte"
            if (hidePre1995) {
                params[gteKey] = "1995-01-01"
            } else if (type == MediaType.MOVIE) {
                params.remove(gteKey)
            }
            v3 = fetchTmdbV3PageRaw(cloudBaseUrl, path, params, type)
        }
        if (v3.items.isEmpty() && isQuebec && (params.containsKey("vote_count.gte") || params.containsKey("without_genres"))) {
            params.remove("vote_count.gte")
            params.remove("primary_release_date.lte")
            params.remove("first_air_date.lte")
            params.remove("without_genres")
            val gteKey = if (type == MediaType.SERIES) "first_air_date.gte" else "primary_release_date.gte"
            if (hidePre1995) {
                params[gteKey] = "1995-01-01"
            } else if (type == MediaType.MOVIE) {
                params.remove(gteKey)
            }
            v3 = fetchTmdbV3PageRaw(cloudBaseUrl, path, params, type)
        }
        return when {
            v3.succeeded -> PagedMediaResult(items = v3.items, hasMore = v3.hasMore)
            isQuebec -> fetchQuebecFallbackPaged(type, page.toIntOrNull() ?: 1, sortOption, lang)
            brand != null -> fetchBrandFallbackCatalogPaged(brand, type, sortOption, page.toIntOrNull() ?: 1, lang)
            provider != null || !countryCode.isNullOrBlank() || !languageCode.isNullOrBlank() ->
                PagedMediaResult(emptyList(), hasMore = false)
            else -> {
                var fb = fetchFallbackDiscover(type, effectiveGenreChip, page.toIntOrNull() ?: 1, sortOption, fallbackCatalogId, lang)
                if (minRating != null && minRating > 0.0) {
                    fb = fb.filter { (it.rating ?: 0.0) >= minRating }.ifEmpty { fb }
                }
                if (moodFilter == DiscoverMoodFilter.ACCLAIMED_8_PLUS) {
                    fb = fb.filter { (it.rating ?: 0.0) >= 8.0 }.ifEmpty { fb }
                } else if (moodFilter == DiscoverMoodFilter.HIDDEN_GEMS) {
                    fb = fb.filter { (it.rating ?: 0.0) >= 7.5 }.ifEmpty { fb }
                }
                if (yearFilter != null) {
                    fb = fb.filter { item ->
                        val y = item.year ?: return@filter false
                        val afterStart = yearFilter.startYear?.let { y >= it } ?: true
                        val beforeEnd = yearFilter.endYear?.let { y <= it } ?: true
                        afterStart && beforeEnd
                    }
                }
                PagedMediaResult(items = fb, hasMore = fb.size >= 12)
            }
        }
    }

    /**
     * Zero-key cursor-paginated fallback for Québécois (Movies) & Télé Québécoise (TV Shows)
     * when the Worker TMDB v3 proxy is not configured (503). Uses JustWatch GraphQL `after`
     * cursor pagination across Quebec French broadcasters (TVA+, TV5 Unis, Télé-Québec),
     * loading additional pages on demand whenever `Load More` / `Charger plus` is clicked.
     */
    private suspend fun fetchQuebecFallbackPaged(
        type: MediaType,
        page: Int,
        sortOption: DiscoverSortOption,
        lang: String,
    ): PagedMediaResult {
        val pageSize = 20
        val neededCount = page.coerceAtLeast(1) * pageSize
        val cacheKey = "quebec:$lang:${type.name}"
        val now = currentTimeMillis()

        var pool = quebecFallbackCacheMutex.withLock {
            quebecFallbackCache[cacheKey]?.takeIf { now - it.savedAtMs < DOC_POOL_CACHE_TTL_MS }
        } ?: CursorPagedPool(savedAtMs = now, items = emptyList(), endCursor = null, hasNextPage = true)

        val objType = if (type == MediaType.SERIES) "SHOW" else "MOVIE"
        val jwLang = if (lang.startsWith("fr", ignoreCase = true)) "fr" else "en"
        val englishLeadWords = setOf("the", "into", "beau", "blood", "war", "you're", "in", "a", "my", "our", "last", "dark")
        val frenchHintRegex = Regex("[àâçéèêëîïôùûüœ]|\\b(le|la|les|l'|un|une|des|du|de|d'|au|aux|québec|montréal|cœur|galère|gars|secours|galaxie|souche|affaire|déclin|démantèlement|entends|c'est|chez|sans|pour|dans|sur|jeune|nuit|petite|fille|démons|mars|bons|ours|marécages)\\b", RegexOption.IGNORE_CASE)

        var fetchesThisCall = 0
        while (pool.items.size < neededCount && pool.hasNextPage && fetchesThisCall < 3) {
            fetchesThisCall++
            val batch = runCatching {
                val queryStr = """query GetQuebec(${'$'}after: String, ${'$'}filter: TitleFilter) {
                    popularTitles(country: CA, first: 60, after: ${'$'}after, filter: ${'$'}filter) {
                        pageInfo { endCursor hasNextPage }
                        edges {
                            node {
                                id
                                objectType
                                content(country: CA, language: "$jwLang") {
                                    title
                                    originalTitle
                                    shortDescription
                                    originalReleaseYear
                                    posterUrl
                                    externalIds { imdbId tmdbId }
                                    scoring { imdbScore tmdbScore }
                                    genres { shortName }
                                }
                                frContent: content(country: CA, language: "fr") {
                                    title
                                }
                            }
                        }
                    }
                }"""
                val body = buildJsonObject {
                    put("query", queryStr)
                    put(
                        "variables",
                        buildJsonObject {
                            if (pool.endCursor != null) {
                                put("after", pool.endCursor)
                            }
                            put(
                                "filter",
                                buildJsonObject {
                                    put("objectTypes", buildJsonArray { add(JsonPrimitive(objType)) })
                                    put("productionCountries", buildJsonArray { add(JsonPrimitive("CA")) })
                                    put(
                                        "packages",
                                        buildJsonArray {
                                            listOf("tva", "tvu", "teq").forEach { add(JsonPrimitive(it)) }
                                        },
                                    )
                                },
                            )
                        },
                    )
                }.toString()
                val resp = http.post("https://apis.justwatch.com/graphql") {
                    contentType(ContentType.Application.Json)
                    header("Accept", "application/json")
                    setBody(body)
                }
                if (!resp.status.isSuccess()) return@runCatching null
                val root = json.parseToJsonElement(resp.bodyAsText()).jsonObject
                val pop = root["data"]?.jsonObject?.get("popularTitles")?.jsonObject ?: return@runCatching null
                val pageInfo = pop["pageInfo"]?.jsonObject
                val nextCursor = pageInfo?.get("endCursor")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val hasNext = pageInfo?.get("hasNextPage")?.jsonPrimitive?.contentOrNull == "true" &&
                    nextCursor != null && nextCursor != pool.endCursor
                val edges = pop["edges"]?.jsonArray ?: return@runCatching Triple(emptyList<MediaItem>(), nextCursor, false)

                val parsed = edges.mapNotNull { el ->
                    val node = (el as? JsonObject)?.get("node") as? JsonObject ?: return@mapNotNull null
                    val content = node["content"] as? JsonObject ?: return@mapNotNull null
                    val frTitle = (node["frContent"] as? JsonObject)?.get("title")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val title = content["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val origTitle = content["originalTitle"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val extIds = content["externalIds"] as? JsonObject
                    val imdbId = extIds?.get("imdbId")?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
                    val tmdbId = extIds?.get("tmdbId")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    if (imdbId == null && tmdbId == null) return@mapNotNull null

                    val jwPoster = content["posterUrl"]?.jsonPrimitive?.contentOrNull?.let { path ->
                        "https://images.justwatch.com" + path.replace("{profile}", "s592").replace("{format}", "jpg")
                    }
                    val poster = jwPoster ?: imdbId?.let { "https://images.metahub.space/poster/medium/$it/img" } ?: return@mapNotNull null
                    val backdrop = imdbId?.let { "https://images.metahub.space/background/medium/$it/img" } ?: poster
                    val logo = imdbId?.let { "https://images.metahub.space/logo/medium/$it/img" }
                    val year = content["originalReleaseYear"]?.jsonPrimitive?.intOrNull
                    val scoring = content["scoring"] as? JsonObject
                    val rating = scoring?.get("imdbScore")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
                        ?: scoring?.get("tmdbScore")?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
                    val rawGenres = (content["genres"] as? JsonArray)
                        ?.mapNotNull { (it as? JsonObject)?.get("shortName")?.jsonPrimitive?.contentOrNull }
                        .orEmpty()
                    val mappedGenres = rawGenres.mapNotNull { JUSTWATCH_GENRE_MAP[it.lowercase()] }

                    val origLower = origTitle.lowercase()
                    val frLower = frTitle.lowercase()
                    val firstOrigWord = origLower.substringBefore(' ').trim()
                    val looksFrenchOriginal = origTitle.isBlank() ||
                        frenchHintRegex.containsMatchIn(origTitle) ||
                        (frLower.isNotBlank() && origLower == frLower && firstOrigWord !in englishLeadWords)

                    Pair(
                        looksFrenchOriginal,
                        MediaItem(
                            id = tmdbId?.let { "tmdb:$it" } ?: imdbId ?: return@mapNotNull null,
                            sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                            type = type,
                            title = title,
                            year = year,
                            rating = rating,
                            posterUrl = poster,
                            backdropUrl = backdrop,
                            logoUrl = logo,
                            overview = content["shortDescription"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                            genres = mappedGenres,
                            imdbId = imdbId,
                            tmdbId = tmdbId,
                            isDocumentary = mappedGenres.any { it.equals("Documentary", ignoreCase = true) },
                            originalLanguage = if (looksFrenchOriginal) "fr" else null,
                        ),
                    )
                }
                val frenchOnly = parsed.filter { it.first }.map { it.second }
                val batchItems = if (frenchOnly.size >= 4) frenchOnly else parsed.map { it.second }
                Triple(batchItems, nextCursor, hasNext)
            }.getOrNull() ?: break

            val (batchItems, nextCursor, hasNext) = batch
            val combined = (pool.items + batchItems).distinctBy { "${it.type}:${it.canonicalKey()}" }
            pool = CursorPagedPool(
                savedAtMs = currentTimeMillis(),
                items = combined,
                endCursor = nextCursor,
                hasNextPage = hasNext,
            )
            quebecFallbackCacheMutex.withLock {
                putBounded(quebecFallbackCache, cacheKey, pool, 12)
            }
            if (batchItems.isEmpty() && !hasNext) break
        }

        if (pool.items.isEmpty()) return PagedMediaResult(emptyList(), hasMore = false)
        val sorted = if (sortOption == DiscoverSortOption.MOST_POPULAR || sortOption == DiscoverSortOption.TRENDING) {
            pool.items
        } else {
            sortItemsLocally(pool.items, sortOption)
        }
        val startIdx = (page.coerceAtLeast(1) - 1) * pageSize
        if (startIdx >= sorted.size) return PagedMediaResult(emptyList(), hasMore = false)
        val endIdx = minOf(startIdx + pageSize, sorted.size)
        return PagedMediaResult(
            items = sorted.subList(startIdx, endIdx),
            hasMore = endIdx < sorted.size || pool.hasNextPage,
        )
    }

    internal fun applyDiscoverSortParams(
        params: MutableMap<String, String>,
        type: MediaType,
        sortOption: DiscoverSortOption,
        isScoped: Boolean = false,
        todayIso: String = localDateIsoToday(),
    ) {
        val isTv = type == MediaType.SERIES
        params["sort_by"] = if (isTv) sortOption.tvParam else sortOption.movieParam
        when (sortOption) {
            DiscoverSortOption.MOST_POPULAR -> {
                // Pure popularity.desc with no restrictive date window
            }
            DiscoverSortOption.TOP_RATED -> {
                // Vote floor prevents obscure 1-vote titles from polluting Top Rated
                val floor = if (isTv) "100" else "200"
                val existing = params["vote_count.gte"]?.toIntOrNull() ?: 0
                if (existing < floor.toInt()) {
                    params["vote_count.gte"] = floor
                }
            }
            DiscoverSortOption.TRENDING -> {
                // For scoped /discover queries where /trending isn't available, window to recent buzz
                val recentIso = subtractDaysIso(todayIso, 180)
                if (isTv) {
                    params["air_date.gte"] = recentIso
                } else {
                    params["primary_release_date.gte"] = recentIso
                }
                if (isScoped && !params.containsKey("vote_count.gte")) {
                    params["vote_count.gte"] = "20"
                }
            }
            DiscoverSortOption.NEWEST -> {
                if (isTv) {
                    params["first_air_date.lte"] = todayIso
                    params["vote_count.gte"] = "10"
                } else {
                    params["primary_release_date.lte"] = todayIso
                    params["vote_count.gte"] = "15"
                }
            }
            DiscoverSortOption.SHORTEST_RUNTIME -> {
                if (!isTv) {
                    params["with_runtime.gte"] = "40"
                    params["with_runtime.lte"] = "105"
                    val existing = params["vote_count.gte"]?.toIntOrNull() ?: 0
                    if (existing < 100) params["vote_count.gte"] = "100"
                }
            }
            DiscoverSortOption.TITLE_AZ -> {
                params["vote_count.gte"] = if (isTv) "30" else "50"
            }
        }
    }

    private suspend fun fetchFallbackDiscover(
        type: MediaType,
        genreChip: TmdbGenreChip?,
        page: Int,
        sortOption: DiscoverSortOption = DiscoverSortOption.MOST_POPULAR,
        defaultCatalogId: String = "tmdb.top",
        lang: String = "en-US",
    ): List<MediaItem> {
        val skip = ((page - 1).coerceAtLeast(0)) * 20
        val catalogId = when (sortOption) {
            DiscoverSortOption.TRENDING -> "tmdb.trending"
            DiscoverSortOption.NEWEST -> "tmdb.latest"
            else -> defaultCatalogId
        }
        val isFr = lang.startsWith("fr", ignoreCase = true)
        val addon = fallbackAddonFor(lang)
        val fallbackGenreNameEn = genreChip?.let { resolveFallbackGenreName(it, type) }
        val fallbackGenreName = if (isFr && genreChip != null) {
            // tmdb.elfhosted.com fr-FR catalog expects French genre names (e.g. "Comédie", "Aventure")
            when {
                genreChip.id == 10759 && type == MediaType.SERIES -> "Action & Adventure"
                genreChip.id == 10765 && type == MediaType.SERIES -> "Sci-Fi & Fantastique"
                else -> genreChip.nameFr
            }
        } else {
            fallbackGenreNameEn
        }
        var raw = runCatching {
            addon.getCatalogPage(catalogId, type, fallbackGenreName, skip)
        }.getOrDefault(emptyList())
        if (raw.isEmpty() && catalogId != "tmdb.top") {
            raw = runCatching {
                addon.getCatalogPage("tmdb.top", type, fallbackGenreName, skip)
            }.getOrDefault(emptyList())
        }
        if (raw.isEmpty() && skip > 0) {
            raw = runCatching {
                addon.getCatalogPage("tmdb.top", type, fallbackGenreName, 0)
            }.getOrDefault(emptyList())
        }
        // Secondary fallback to Cloudflare-cached Cinemeta catalog when Cloud TMDB is unavailable
        // and tmdb.elfhosted.com is rate-limited or unreachable (prevents empty Discover on Android TV).
        if (raw.isEmpty()) {
            val cinemetaGenre = fallbackGenreNameEn
            raw = runCatching {
                cinemetaAddon.getCatalogPage("top", type, cinemetaGenre, skip)
            }.getOrDefault(emptyList())
            if (raw.isEmpty() && skip > 0) {
                raw = runCatching {
                    cinemetaAddon.getCatalogPage("top", type, cinemetaGenre, 0)
                }.getOrDefault(emptyList())
            }
            if (raw.isEmpty() && cinemetaGenre != null) {
                val unfiltered = runCatching {
                    cinemetaAddon.getCatalogPage("top", type, null, 0)
                }.getOrDefault(emptyList())
                val needle = cinemetaGenre.lowercase()
                raw = unfiltered.filter { item ->
                    item.genres.any { g ->
                        val low = g.lowercase()
                        low == needle || low.contains(needle) || needle.contains(low)
                    }
                }
            }
        }
        return sortItemsLocally(raw, sortOption)
    }

    data class LocalizedSearchHit(
        val item: MediaItem,
        val originalTitle: String? = null,
    )

    data class LocalizedDetailOverlay(
        val tmdbId: String,
        val title: String? = null,
        val overview: String? = null,
    )

    /**
     * Searches TMDB v3 via Andromeda Cloud's `/v1/tmdb/search/...` proxy using the user's
     * localized TMDB language tag (`fr-CA` in French mode, `en-US` in English mode).
     * Enables searching by localized titles (e.g. "La Guerre des étoiles", "Les Évadés",
     * "Interstellaire") and returns localized titles + synopses plus `originalTitle` for
     * clean cross-provider deduplication.
     */
    suspend fun searchLocalized(
        cloudBaseUrl: String,
        query: String,
        mediaType: MediaType?,
        prefs: UserPreferences,
    ): List<LocalizedSearchHit> {
        val cleanQuery = query.trim()
        if (cleanQuery.length < 2) return emptyList()
        val langTag = prefs.tmdbLanguageTag()
        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl).ifBlank {
            CloudAccountClient.DEFAULT_CLOUD_BASE_URL
        }
        val v3Hits = if (base.isNotBlank()) {
            val path = when (mediaType) {
                MediaType.MOVIE -> "/search/movie"
                MediaType.SERIES -> "/search/tv"
                null -> "/search/multi"
            }
            val params = mapOf(
                "query" to cleanQuery,
                "language" to langTag,
                "include_adult" to "false",
                "page" to "1",
            )
            try {
                val qs = params.entries.joinToString("&") { (k, v) -> "${urlEncode(k)}=${urlEncode(v)}" }
                val resp = http.get("$base/v1/tmdb$path?$qs") {
                    header("Accept", "application/json")
                }
                if (!resp.status.isSuccess()) {
                    emptyList()
                } else {
                    val root = json.parseToJsonElement(resp.bodyAsText()).jsonObject
                    val arr = root["results"]?.jsonArray ?: JsonArray(emptyList())
                    arr.mapNotNull { el ->
                        val obj = el.jsonObject
                        val item = parseTmdbV3Item(obj, mediaType) ?: return@mapNotNull null
                        if (mediaType != null && item.type != mediaType) return@mapNotNull null
                        val origTitle = (if (item.type == MediaType.SERIES) obj["original_name"] else obj["original_title"])
                            ?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                        LocalizedSearchHit(item = item, originalTitle = origTitle)
                    }
                }
            } catch (_: Throwable) {
                emptyList()
            }
        } else {
            emptyList()
        }
        if (v3Hits.isNotEmpty()) return v3Hits

        // Zero-key fallback: query localized tmdb.elfhosted.com (fr-FR when French is active)
        return runCatching {
            fallbackAddonFor(langTag).search(cleanQuery, mediaType)
                .map { LocalizedSearchHit(item = it, originalTitle = null) }
        }.getOrDefault(emptyList())
    }

    /**
     * Fetches localized French title & overview from TMDB v3 (`fr-FR`, falling back per-field
     * to `en-US` only when a French overview is blank) for Movie/TV Details pages.
     */
    suspend fun fetchLocalizedDetailOverlay(
        cloudBaseUrl: String,
        item: MediaItem,
        prefs: UserPreferences,
    ): LocalizedDetailOverlay? {
        val langTag = prefs.tmdbLanguageTag()
        if (!langTag.startsWith("fr", ignoreCase = true)) return null
        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl).ifBlank {
            CloudAccountClient.DEFAULT_CLOUD_BASE_URL
        }
        if (base.isBlank()) return null

        val resolvedTmdbId = resolveNumericTmdbId(base, item, langTag) ?: return null
        val tmdbType = if (item.type == MediaType.SERIES) "tv" else "movie"

        val primaryObj = fetchTmdbJsonObject("$base/v1/tmdb/$tmdbType/$resolvedTmdbId?language=${urlEncode(langTag)}")
            ?: return null
        var title = (if (item.type == MediaType.SERIES) primaryObj["name"] else primaryObj["title"])
            ?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        var overview = primaryObj["overview"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }

        // Per-field fallback to en-US if a specific title has an empty French overview rather than showing blank text.
        if (overview.isNullOrBlank() || title.isNullOrBlank()) {
            val enObj = fetchTmdbJsonObject("$base/v1/tmdb/$tmdbType/$resolvedTmdbId?language=en-US")
            if (enObj != null) {
                if (title.isNullOrBlank()) {
                    title = (if (item.type == MediaType.SERIES) enObj["name"] else enObj["title"])
                        ?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                }
                if (overview.isNullOrBlank()) {
                    overview = enObj["overview"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                }
            }
        }

        if (title.isNullOrBlank() && overview.isNullOrBlank()) return null
        return LocalizedDetailOverlay(
            tmdbId = resolvedTmdbId,
            title = title,
            overview = overview,
        )
    }

    /**
     * Localizes TV show season names, episode titles, and episode synopses from TMDB v3 (`fr-CA`).
     * Preserves all episode IDs, thumbnails, release dates, and runtimes from the primary provider.
     */
    suspend fun localizeSeasons(
        cloudBaseUrl: String,
        tmdbId: String,
        seasons: List<Season>,
        prefs: UserPreferences,
        preferredSeasonNumber: Int? = null,
    ): List<Season> {
        val langTag = prefs.tmdbLanguageTag()
        if (!langTag.startsWith("fr", ignoreCase = true)) return seasons
        val cleanId = tmdbId.removePrefix("tmdb:").trim()
        if (cleanId.isEmpty() || !cleanId.all { it.isDigit() } || seasons.isEmpty()) return seasons
        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl).ifBlank {
            CloudAccountClient.DEFAULT_CLOUD_BASE_URL
        }
        if (base.isBlank()) return seasons

        // Prioritize the active season and cap concurrent season fetches to keep long-running shows snappy.
        val targetSeasonNums = buildList {
            if (preferredSeasonNumber != null && seasons.any { it.number == preferredSeasonNumber }) {
                add(preferredSeasonNumber)
            }
            for (s in seasons) {
                if (s.number > 0 && s.number !in this) {
                    add(s.number)
                }
                if (size >= 12) break
            }
        }.toSet()

        val localizedBySeasonNum = coroutineScope {
            seasons
                .filter { it.number in targetSeasonNums }
                .map { season ->
                    async {
                        val obj = fetchTmdbJsonObject(
                            "$base/v1/tmdb/tv/$cleanId/season/${season.number}?language=${urlEncode(langTag)}",
                        ) ?: return@async null
                        val frSeasonName = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                        val epMap = HashMap<Int, Pair<String?, String?>>()
                        obj["episodes"]?.jsonArray?.forEach { epEl ->
                            val epObj = epEl.jsonObject
                            val epNum = epObj["episode_number"]?.jsonPrimitive?.intOrNull ?: return@forEach
                            val epName = epObj["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                            val epOverview = epObj["overview"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                            epMap[epNum] = epName to epOverview
                        }
                        if (frSeasonName == null && epMap.isEmpty()) return@async null
                        val updatedEpisodes = season.episodes.map { ep ->
                            val tr = epMap[ep.episode] ?: return@map ep
                            ep.copy(
                                title = tr.first ?: ep.title,
                                overview = tr.second ?: ep.overview,
                            )
                        }
                        season.number to season.copy(
                            name = frSeasonName ?: season.name,
                            episodes = updatedEpisodes,
                        )
                    }
                }
                .awaitAll()
                .filterNotNull()
                .toMap()
        }

        if (localizedBySeasonNum.isEmpty()) return seasons
        return seasons.map { s -> localizedBySeasonNum[s.number] ?: s }
    }

    private suspend fun resolveNumericTmdbId(
        base: String,
        item: MediaItem,
        langTag: String,
    ): String? {
        item.tmdbId?.removePrefix("tmdb:")?.trim()?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }?.let {
            return it
        }
        item.id.removePrefix("tmdb:").trim().takeIf { it.isNotEmpty() && it.all(Char::isDigit) }?.let {
            return it
        }
        val imdb = item.imdbId?.trim()?.takeIf { it.startsWith("tt") }
            ?: item.id.trim().takeIf { it.startsWith("tt") }
            ?: return null
        val findObj = fetchTmdbJsonObject(
            "$base/v1/tmdb/find/${urlEncode(imdb)}?external_source=imdb_id&language=${urlEncode(langTag)}",
        ) ?: return null
        val bucketKey = if (item.type == MediaType.SERIES) "tv_results" else "movie_results"
        val fallbackKey = if (item.type == MediaType.SERIES) "movie_results" else "tv_results"
        val firstMatch = findObj[bucketKey]?.jsonArray?.firstOrNull()?.jsonObject
            ?: findObj[fallbackKey]?.jsonArray?.firstOrNull()?.jsonObject
            ?: return null
        return firstMatch["id"]?.jsonPrimitive?.intOrNull?.toString()
    }

    private suspend fun fetchTmdbJsonObject(url: String): JsonObject? = try {
        val resp = http.get(url) {
            header("Accept", "application/json")
        }
        if (!resp.status.isSuccess()) null
        else json.parseToJsonElement(resp.bodyAsText()).jsonObject
    } catch (_: Throwable) {
        null
    }

    private suspend fun fetchTmdbV3List(
        cloudBaseUrl: String,
        path: String,
        params: Map<String, String>,
        defaultType: MediaType?,
    ): List<MediaItem> = fetchTmdbV3Page(cloudBaseUrl, path, params, defaultType).items

    private data class TmdbV3PageResponse(
        val items: List<MediaItem>,
        val hasMore: Boolean,
        val succeeded: Boolean,
    )

    private suspend fun fetchTmdbV3ScoredList(
        cloudBaseUrl: String,
        path: String,
        params: Map<String, String>,
        defaultType: MediaType?,
    ): List<Pair<MediaItem, Int>> {
        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl).ifBlank {
            CloudAccountClient.DEFAULT_CLOUD_BASE_URL
        }
        if (base.isBlank()) return emptyList()
        return try {
            val qs = params.entries.joinToString("&") { (k, v) -> "${urlEncode(k)}=${urlEncode(v)}" }
            val url = "$base/v1/tmdb$path" + if (qs.isNotBlank()) "?$qs" else ""
            val resp = http.get(url) {
                header("Accept", "application/json")
            }
            if (!resp.status.isSuccess()) return emptyList()
            val root = json.parseToJsonElement(resp.bodyAsText()).jsonObject
            val arr = root["results"]?.jsonArray ?: return emptyList()
            arr.mapNotNull { el ->
                val obj = el.jsonObject
                val item = parseTmdbV3Item(obj, defaultType) ?: return@mapNotNull null
                val votes = obj["vote_count"]?.jsonPrimitive?.intOrNull ?: 0
                item to votes
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private suspend fun fetchTmdbV3PageRaw(
        cloudBaseUrl: String,
        path: String,
        params: Map<String, String>,
        defaultType: MediaType?,
    ): TmdbV3PageResponse {
        val base = CloudAccountClient.normalizeBaseUrl(cloudBaseUrl).ifBlank {
            CloudAccountClient.DEFAULT_CLOUD_BASE_URL
        }
        if (base.isBlank()) return TmdbV3PageResponse(emptyList(), hasMore = false, succeeded = false)
        return try {
            val qs = params.entries.joinToString("&") { (k, v) -> "${urlEncode(k)}=${urlEncode(v)}" }
            val url = "$base/v1/tmdb$path" + if (qs.isNotBlank()) "?$qs" else ""
            val resp = http.get(url) {
                header("Accept", "application/json")
            }
            if (!resp.status.isSuccess()) {
                return TmdbV3PageResponse(emptyList(), hasMore = false, succeeded = false)
            }
            val body = resp.bodyAsText()
            val root = json.parseToJsonElement(body).jsonObject
            val items = parseTmdbV3Results(body, defaultType)
            val currentPage = root["page"]?.jsonPrimitive?.intOrNull ?: (params["page"]?.toIntOrNull() ?: 1)
            val totalPages = root["total_pages"]?.jsonPrimitive?.intOrNull ?: currentPage
            TmdbV3PageResponse(
                items = items,
                hasMore = items.isNotEmpty() && currentPage < totalPages,
                succeeded = true,
            )
        } catch (_: Throwable) {
            TmdbV3PageResponse(emptyList(), hasMore = false, succeeded = false)
        }
    }

    private suspend fun fetchTmdbV3Page(
        cloudBaseUrl: String,
        path: String,
        params: Map<String, String>,
        defaultType: MediaType?,
    ): PagedMediaResult = fetchTmdbV3PageRaw(cloudBaseUrl, path, params, defaultType).let {
        PagedMediaResult(items = it.items, hasMore = it.hasMore)
    }

    internal fun parseTmdbV3Results(body: String, defaultType: MediaType?): List<MediaItem> = try {
        val root = json.parseToJsonElement(body).jsonObject
        val arr = root["results"]?.jsonArray ?: return emptyList()
        arr.mapNotNull { el -> parseTmdbV3Item(el.jsonObject, defaultType) }
    } catch (_: Throwable) {
        emptyList()
    }

    private fun parseTmdbV3Item(obj: JsonObject, defaultType: MediaType?): MediaItem? {
        val tmdbIdNum = obj["id"]?.jsonPrimitive?.intOrNull ?: return null
        val mediaTypeStr = obj["media_type"]?.jsonPrimitive?.contentOrNull
        if (mediaTypeStr.equals("person", ignoreCase = true)) return null
        val type = when {
            mediaTypeStr.equals("tv", ignoreCase = true) -> MediaType.SERIES
            mediaTypeStr.equals("movie", ignoreCase = true) -> MediaType.MOVIE
            defaultType != null -> defaultType
            obj["first_air_date"] != null -> MediaType.SERIES
            else -> MediaType.MOVIE
        }
        val title = (if (type == MediaType.SERIES) obj["name"] else obj["title"])?.jsonPrimitive?.contentOrNull
            ?: obj["title"]?.jsonPrimitive?.contentOrNull
            ?: obj["name"]?.jsonPrimitive?.contentOrNull
            ?: return null
        if (HiddenCatalogRegistry.matchesRaw(type, tmdbIdNum.toString(), null, title)) return null
        val releaseDate = (if (type == MediaType.SERIES) obj["first_air_date"] else obj["release_date"])
            ?.jsonPrimitive?.contentOrNull?.takeIf { it.length >= 4 }
        val releaseDateIso = releaseDate?.takeIf { it.length == 10 }
        val year = releaseDate?.take(4)?.toIntOrNull()
        val todayIso = localDateIsoToday()
        val todayYear = todayIso.take(4).toIntOrNull()
        val isUnreleased = (releaseDateIso != null && releaseDateIso > todayIso) ||
            (releaseDateIso == null && year != null && todayYear != null && year > todayYear)
        val voteAvg = obj["vote_average"]?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
        val posterPath = obj["poster_path"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("/") }
        val backdropPath = obj["backdrop_path"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("/") }
        val overview = obj["overview"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val origLang = obj["original_language"]?.jsonPrimitive?.contentOrNull
        val genreIds = obj["genre_ids"]?.jsonArray?.mapNotNull { it.jsonPrimitive.intOrNull }.orEmpty()
        val genres = genreIds.mapNotNull { GENRE_ID_TO_NAME[it] }
        val isDoc = 99 in genreIds
        val isAnime = (16 in genreIds) && origLang.equals("ja", ignoreCase = true)

        return MediaItem(
            id = "tmdb:$tmdbIdNum",
            sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
            type = type,
            title = title,
            year = year,
            rating = voteAvg,
            posterUrl = posterPath?.let { "https://image.tmdb.org/t/p/w342$it" },
            backdropUrl = backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" },
            overview = overview,
            genres = genres,
            tmdbId = tmdbIdNum.toString(),
            releaseDate = releaseDateIso,
            isUnreleased = isUnreleased,
            isDocumentary = isDoc,
            isAnime = isAnime,
            originalLanguage = origLang,
        )
    }

    companion object {
        private const val DOC_POOL_CACHE_TTL_MS = 15L * 60L * 1000L

        private val DOC_RX_TRUE_CRIME = Regex(
            """\b(true crime|serial killer|murder|homicide|killer|killers|cartel|mafia|mobster|heist|kidnap|abduct|cult leader|fraud|scam|scammer|conman|prison|inmate|murder trial|forensic|cold case|unsolved|disappearance|gangster|drug lord|convicted)\b""",
            RegexOption.IGNORE_CASE,
        )
        private val DOC_RX_NATURE_STRONG = Regex(
            """\b(wildlife|planet earth|our planet|blue planet|frozen planet|green planet|living planet|natural world|natural history|mother nature|nature documentary|coral reef|rainforest|savanna|national park|ecosystem|marine life|safari|wilderness|antarctica|arctic|david attenborough|my octopus|free willy|march of the penguins|grizzly man|blackfish|seascape|life on earth|earth at night|tiny world|prehistoric planet|life in color|dynasties|wilderness)\b""",
            RegexOption.IGNORE_CASE,
        )
        private val DOC_RX_NATURE_ANIMAL = Regex(
            """\b(ocean|oceans|animal|animals|jungle|whale|whales|shark|sharks|birds|lion|lions|tiger|tigers|elephant|elephants|polar bear|grizzly|wolves|species|dinosaur|dinosaurs|mammals|predators|chimpanzee|gorilla|penguin|penguins|dolphin|dolphins|octopus|forest|glacier|volcano)\b""",
            RegexOption.IGNORE_CASE,
        )
        private val DOC_RX_NATURE_FALSE_POSITIVE = Regex(
            """\b(trainer|festival|circus|renaissance|kettle-corn)\b""",
            RegexOption.IGNORE_CASE,
        )
        private val DOC_RX_NATURE_EXCLUDE_FROM_SCIENCE = Regex(
            """\b(planet earth|our planet|blue planet|attenborough|wildlife)\b""",
            RegexOption.IGNORE_CASE,
        )
        private val DOC_RX_SCIENCE_TECH = Regex(
            """\b(science|scientific|technology|astronomy|cosmos|universe|astrophysics|physics|quantum|biology|genetics|dna|evolution|artificial intelligence|robotics|robot|silicon valley|algorithm|astronaut|mars|telescope|black hole|neuroscience|human brain|engineering|mathematics|spacecraft|rocket|solar system|galaxy|nasa|apollo|spacetime|microchip|biotech|deepmind|alphago|cern|collider|nova|horizon|climate science|computer science|pirate bay|tech billionaire|tesla|spacex)\b""",
            RegexOption.IGNORE_CASE,
        )
        private val DOC_RX_SPORTS = Regex(
            """\b(formula 1|f1|nfl|nba|nhl|mlb|ufc|boxing|boxer|heavyweight|soccer|football|basketball|hockey|olympics|olympic|athlete|athletes|championship|world cup|marathon|tennis|golf|baseball|motorsport|grand prix|wrestling|wwe|skateboard|surfing|surfer|cycling|tour de france|quarterback|premier league|champions league|free solo|mountaineer|rock climbing|super bowl|nba finals|wimbledon|mike tyson|michael jordan|muhammad ali|ayrton senna|maradona|pele|messi|ronaldo|roger federer|rafael nadal|serena williams|the last dance)\b""",
            RegexOption.IGNORE_CASE,
        )
        private val DOC_RX_HISTORY_BIO = Regex(
            """\b(world war|wwii|ww2|ww1|empire|ancient|dynasty|president|revolution|civil war|historical|history|holocaust|vietnam war|cold war|medieval|roman empire|pharaoh|nazi|hitler|kennedy|lincoln|titanic|chernobyl|biography|biographical|memoir)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val JUSTWATCH_GENRE_MAP = mapOf(
            "act" to "Action",
            "ani" to "Animation",
            "cmy" to "Comedy",
            "crm" to "Crime",
            "doc" to "Documentary",
            "drm" to "Drama",
            "fnt" to "Fantasy",
            "hst" to "History",
            "hrr" to "Horror",
            "fml" to "Family",
            "msc" to "Music",
            "trl" to "Thriller",
            "rma" to "Romance",
            "scf" to "Science Fiction",
            "spt" to "Sport",
            "war" to "War",
            "wsn" to "Western",
            "rly" to "Reality",
        )

        val STREAMING_NETWORKS: List<BrandEntity> = listOf(
            BrandEntity(
                id = "net_netflix",
                name = "Netflix",
                kind = BrandKind.NETWORK,
                tmdbNetworkId = 213,
                tmdbWatchProviderId = 8,
                tvQuery = mapOf("with_networks" to "213"),
                movieQuery = mapOf("with_watch_providers" to "8", "watch_region" to "US", "with_watch_monetization_types" to "flatrate"),
                streamingCatalogSlug = "nfx",
                justWatchPackages = listOf("nfx"),
                accentHex = 0xFFE50914,
                monogram = "N",
                tintLogoWhite = false,
            ),
            BrandEntity(
                id = "net_apple_tv",
                name = "Apple TV+",
                kind = BrandKind.NETWORK,
                tmdbNetworkId = 2552,
                tmdbWatchProviderId = 350,
                tvQuery = mapOf("with_networks" to "2552"),
                movieQuery = mapOf("with_watch_providers" to "350", "watch_region" to "US", "with_watch_monetization_types" to "flatrate"),
                streamingCatalogSlug = "atp",
                justWatchPackages = listOf("atp"),
                accentHex = 0xFFE2E8F0,
                monogram = "tv+",
                tintLogoWhite = true,
            ),
            BrandEntity(
                id = "net_hbo_max",
                name = "HBO / Max",
                kind = BrandKind.NETWORK,
                tmdbNetworkId = 49,
                extraTmdbNetworkIds = listOf(3186),
                tmdbWatchProviderId = 1899,
                extraTmdbWatchProviderIds = listOf(384),
                tvQuery = mapOf("with_networks" to "49|3186"),
                movieQuery = mapOf("with_watch_providers" to "1899|384", "watch_region" to "US", "with_watch_monetization_types" to "flatrate"),
                streamingCatalogSlug = "hbm",
                justWatchPackages = listOf("mxx"),
                accentHex = 0xFF8B5CF6,
                monogram = "HBO",
                tintLogoWhite = true,
            ),
            BrandEntity(
                id = "net_disney_plus",
                name = "Disney+",
                kind = BrandKind.NETWORK,
                tmdbNetworkId = 2739,
                tmdbWatchProviderId = 337,
                tvQuery = mapOf("with_networks" to "2739"),
                movieQuery = mapOf("with_watch_providers" to "337", "watch_region" to "US", "with_watch_monetization_types" to "flatrate"),
                streamingCatalogSlug = "dnp",
                justWatchPackages = listOf("dnp"),
                accentHex = 0xFF2563EB,
                monogram = "D+",
                tintLogoWhite = true,
            ),
            BrandEntity(
                id = "net_prime_video",
                name = "Prime Video",
                kind = BrandKind.NETWORK,
                tmdbNetworkId = 1024,
                tmdbWatchProviderId = 9,
                tvQuery = mapOf("with_networks" to "1024"),
                movieQuery = mapOf("with_watch_providers" to "9", "watch_region" to "US", "with_watch_monetization_types" to "flatrate"),
                streamingCatalogSlug = "amp",
                justWatchPackages = listOf("amp"),
                accentHex = 0xFF00A8E1,
                monogram = "prime",
                tintLogoWhite = false,
            ),
            BrandEntity(
                id = "net_hulu",
                name = "Hulu",
                kind = BrandKind.NETWORK,
                tmdbNetworkId = 453,
                tmdbWatchProviderId = 15,
                tvQuery = mapOf("with_networks" to "453"),
                movieQuery = mapOf("with_watch_providers" to "15", "watch_region" to "US", "with_watch_monetization_types" to "flatrate"),
                streamingCatalogSlug = "hlu",
                justWatchPackages = listOf("hlu"),
                accentHex = 0xFF1CE783,
                monogram = "hulu",
                tintLogoWhite = false,
            ),
            BrandEntity(
                id = "net_paramount_plus",
                name = "Paramount+",
                kind = BrandKind.NETWORK,
                tmdbNetworkId = 4330,
                tmdbWatchProviderId = 2303,
                extraTmdbWatchProviderIds = listOf(2616, 531),
                tvQuery = mapOf("with_networks" to "4330"),
                movieQuery = mapOf("with_watch_providers" to "2303|2616|531", "watch_region" to "US", "with_watch_monetization_types" to "flatrate"),
                streamingCatalogSlug = "pmp",
                justWatchPackages = listOf("ppp", "ppe"),
                accentHex = 0xFF0064FF,
                monogram = "P+",
                tintLogoWhite = false,
            ),
            BrandEntity(
                id = "net_peacock",
                name = "Peacock",
                kind = BrandKind.NETWORK,
                tmdbNetworkId = 3353,
                tmdbWatchProviderId = 386,
                extraTmdbWatchProviderIds = listOf(387),
                tvQuery = mapOf("with_networks" to "3353"),
                movieQuery = mapOf("with_watch_providers" to "386|387", "watch_region" to "US", "with_watch_monetization_types" to "flatrate"),
                streamingCatalogSlug = "pcp",
                justWatchPackages = listOf("pct", "pcp"),
                accentHex = 0xFFF59E0B,
                monogram = "peacock",
                tintLogoWhite = false,
            ),
            BrandEntity(
                id = "net_fx",
                name = "FX",
                kind = BrandKind.NETWORK,
                tmdbNetworkId = 88,
                tvQuery = mapOf("with_networks" to "88"),
                movieQuery = emptyMap(),
                justWatchPackages = listOf("fxn"),
                accentHex = 0xFFE5E7EB,
                monogram = "FX",
                tintLogoWhite = true,
            ),
            BrandEntity(
                id = "net_amc",
                name = "AMC",
                kind = BrandKind.NETWORK,
                tmdbNetworkId = 174,
                tvQuery = mapOf("with_networks" to "174"),
                movieQuery = emptyMap(),
                justWatchPackages = listOf("acp", "amc"),
                accentHex = 0xFF38BDF8,
                monogram = "AMC",
                tintLogoWhite = true,
            ),
            BrandEntity(
                id = "net_showtime",
                name = "Showtime",
                kind = BrandKind.NETWORK,
                tmdbNetworkId = 67,
                tvQuery = mapOf("with_networks" to "67"),
                movieQuery = emptyMap(),
                streamingCatalogSlug = "sst",
                justWatchPackages = listOf("ppp"),
                accentHex = 0xFFE50914,
                monogram = "SHO",
                tintLogoWhite = false,
            ),
        )

        val FILM_STUDIOS: List<BrandEntity> = listOf(
            BrandEntity(
                id = "studio_a24",
                name = "A24",
                kind = BrandKind.STUDIO,
                tmdbCompanyId = 41077,
                tvQuery = mapOf("with_companies" to "41077"),
                movieQuery = mapOf("with_companies" to "41077"),
                wikidataQid = "Q16248298",
                accentHex = 0xFFE5E7EB,
                monogram = "A24",
                tintLogoWhite = true,
            ),
            BrandEntity(
                id = "studio_marvel",
                name = "Marvel Studios",
                kind = BrandKind.STUDIO,
                tmdbCompanyId = 420,
                tvQuery = mapOf("with_companies" to "420|38679"),
                movieQuery = mapOf("with_companies" to "420"),
                wikidataQid = "Q367466",
                accentHex = 0xFFED1D24,
                monogram = "MARVEL",
                tintLogoWhite = false,
            ),
            BrandEntity(
                id = "studio_warner",
                name = "Warner Bros.",
                kind = BrandKind.STUDIO,
                tmdbCompanyId = 174,
                tvQuery = mapOf("with_companies" to "174|1957"),
                movieQuery = mapOf("with_companies" to "174"),
                wikidataQid = "Q126399",
                accentHex = 0xFF3B82F6,
                monogram = "WB",
                tintLogoWhite = false,
            ),
            BrandEntity(
                id = "studio_universal",
                name = "Universal Pictures",
                kind = BrandKind.STUDIO,
                tmdbCompanyId = 33,
                tvQuery = mapOf("with_companies" to "33|26727"),
                movieQuery = mapOf("with_companies" to "33"),
                wikidataQid = "Q168383",
                accentHex = 0xFF60A5FA,
                monogram = "UNI",
                tintLogoWhite = true,
            ),
            BrandEntity(
                id = "studio_paramount",
                name = "Paramount Pictures",
                kind = BrandKind.STUDIO,
                tmdbCompanyId = 4,
                tvQuery = mapOf("with_companies" to "4|9223|228633"),
                movieQuery = mapOf("with_companies" to "4"),
                wikidataQid = "Q159846",
                accentHex = 0xFF2563EB,
                monogram = "PAR",
                tintLogoWhite = false,
            ),
            BrandEntity(
                id = "studio_sony",
                name = "Sony / Columbia",
                kind = BrandKind.STUDIO,
                tmdbCompanyId = 5,
                extraTmdbCompanyIds = listOf(34),
                tvQuery = mapOf("with_companies" to "5|34|11073"),
                movieQuery = mapOf("with_companies" to "5|34"),
                wikidataQid = "Q186941",
                accentHex = 0xFF94A3B8,
                monogram = "SONY",
                tintLogoWhite = true,
            ),
            BrandEntity(
                id = "studio_pixar",
                name = "Pixar",
                kind = BrandKind.STUDIO,
                tmdbCompanyId = 3,
                tvQuery = mapOf("with_companies" to "3"),
                movieQuery = mapOf("with_companies" to "3"),
                wikidataQid = "Q127552",
                accentHex = 0xFF38BDF8,
                monogram = "PIXAR",
                tintLogoWhite = true,
            ),
            BrandEntity(
                id = "studio_lucasfilm",
                name = "Lucasfilm",
                kind = BrandKind.STUDIO,
                tmdbCompanyId = 1,
                tvQuery = mapOf("with_companies" to "1"),
                movieQuery = mapOf("with_companies" to "1"),
                wikidataQid = "Q242446",
                accentHex = 0xFFF5C518,
                monogram = "LF",
                tintLogoWhite = true,
            ),
            BrandEntity(
                id = "studio_lionsgate",
                name = "Lionsgate",
                kind = BrandKind.STUDIO,
                tmdbCompanyId = 1632,
                extraTmdbCompanyIds = listOf(35),
                tvQuery = mapOf("with_companies" to "1632|35|28523|224800"),
                movieQuery = mapOf("with_companies" to "1632|35"),
                wikidataQid = "Q515869",
                accentHex = 0xFFF97316,
                monogram = "LG",
                tintLogoWhite = true,
            ),
            BrandEntity(
                id = "studio_blumhouse",
                name = "Blumhouse",
                kind = BrandKind.STUDIO,
                tmdbCompanyId = 3172,
                tvQuery = mapOf("with_companies" to "3172|68884"),
                movieQuery = mapOf("with_companies" to "3172"),
                wikidataQid = "Q16984664",
                accentHex = 0xFFDC2626,
                monogram = "BH",
                tintLogoWhite = true,
            ),
        )

        fun sortItemsLocally(items: List<MediaItem>, sortOption: DiscoverSortOption): List<MediaItem> = when (sortOption) {
            DiscoverSortOption.MOST_POPULAR, DiscoverSortOption.TRENDING -> items.toList()
            DiscoverSortOption.TOP_RATED -> items.sortedWith(
                compareByDescending<MediaItem> { it.rating ?: -1.0 }
                    .thenByDescending { it.year ?: 0 }
                    .thenBy { it.title.lowercase() },
            )
            DiscoverSortOption.NEWEST -> items.sortedWith(
                compareByDescending<MediaItem> {
                    it.releaseDate?.takeIf { d -> d.length >= 4 } ?: it.year?.let { y -> "$y-01-01" } ?: ""
                }
                    .thenByDescending { it.rating ?: 0.0 }
                    .thenBy { it.title.lowercase() },
            )
            DiscoverSortOption.SHORTEST_RUNTIME -> items.sortedWith(
                compareBy<MediaItem> { it.runtimeMinutes?.takeIf { m -> m > 0 } ?: Int.MAX_VALUE }
                    .thenByDescending { it.rating ?: 0.0 }
                    .thenBy { it.title.lowercase() },
            )
            DiscoverSortOption.TITLE_AZ -> items.sortedWith(
                compareBy<MediaItem> { it.title.lowercase() }
                    .thenByDescending { it.year ?: 0 },
            )
        }

        internal fun subtractDaysIso(todayIso: String, days: Int): String {
            val parts = todayIso.split("-")
            var y = parts.getOrNull(0)?.toIntOrNull() ?: return "2025-01-01"
            var m = parts.getOrNull(1)?.toIntOrNull() ?: return "2025-01-01"
            var d = parts.getOrNull(2)?.toIntOrNull() ?: return "2025-01-01"
            var remaining = days.coerceAtLeast(0)
            while (remaining > 0) {
                if (d > remaining) {
                    d -= remaining
                    remaining = 0
                } else {
                    remaining -= d
                    m -= 1
                    if (m < 1) {
                        m = 12
                        y -= 1
                    }
                    d = when (m) {
                        1, 3, 5, 7, 8, 10, 12 -> 31
                        4, 6, 9, 11 -> 30
                        2 -> if ((y % 4 == 0 && y % 100 != 0) || (y % 400 == 0)) 29 else 28
                        else -> 30
                    }
                }
            }
            val mm = m.toString().padStart(2, '0')
            val dd = d.toString().padStart(2, '0')
            return "$y-$mm-$dd"
        }

        val STREAMING_SERVICES: List<StreamingServiceChip> = listOf(
            StreamingServiceChip("netflix", "Netflix", "8", "CA", 0xFFE50914, "N"),
            StreamingServiceChip("prime_video", "Prime Video", "119", "CA", 0xFF00A8E1, "P"),
            StreamingServiceChip("disney_plus", "Disney+", "337", "CA", 0xFF113CCF, "D+"),
            StreamingServiceChip("max", "HBO Max", "1899|384", "CA", 0xFF002BE7, "M"),
            StreamingServiceChip("apple_tv", "Apple TV+", "350", "CA", 0xFF2A2D38, "TV+"),
            StreamingServiceChip("crave", "Crave", "230", "CA", 0xFF00B4D8, "CR"),
            StreamingServiceChip("hulu", "Hulu", "15", "US", 0xFF1CE783, "H"),
            StreamingServiceChip("paramount_plus", "Paramount+", "531|2303|2616", "CA", 0xFF0064FF, "P+"),
            StreamingServiceChip("peacock", "Peacock", "386", "US", 0xFF1C1E26, "PK"),
            StreamingServiceChip("crunchyroll", "Crunchyroll", "283", "CA", 0xFFF47521, "CR"),
            StreamingServiceChip("starz", "Starz", "43", "CA", 0xFF141820, "SZ"),
            StreamingServiceChip("amc_plus", "AMC+", "526", "CA", 0xFF0F766E, "AMC"),
            StreamingServiceChip("mgm_plus", "MGM+", "583", "CA", 0xFFD97706, "MGM"),
            StreamingServiceChip("tubi", "Tubi", "73", "CA", 0xFF7C3AED, "TB"),
            StreamingServiceChip("shudder", "Shudder", "99", "CA", 0xFF991B1B, "SH"),
            StreamingServiceChip("britbox", "BritBox", "151", "CA", 0xFF0284C7, "BB"),
            StreamingServiceChip("mubi", "MUBI", "11", "CA", 0xFF1D4ED8, "MB"),
            StreamingServiceChip("criterion", "Criterion", "258", "CA", 0xFF374151, "CC"),
            StreamingServiceChip("discovery_plus", "Discovery+", "520", "CA", 0xFF2563EB, "D+"),
            StreamingServiceChip("pluto_tv", "Pluto TV", "300", "CA", 0xFFCA8A04, "PL"),
        )

        val PRIMARY_STREAMING_SERVICES: List<StreamingServiceChip> = STREAMING_SERVICES.take(6)

        val DISCOVER_COUNTRIES: List<DiscoverCountryOption> = listOf(
            DiscoverCountryOption("US", "United States", "États-Unis"),
            DiscoverCountryOption("CA", "Canada", "Canada"),
            DiscoverCountryOption("GB", "United Kingdom", "Royaume-Uni"),
            DiscoverCountryOption("FR", "France", "France"),
            DiscoverCountryOption("KR", "South Korea", "Corée du Sud"),
            DiscoverCountryOption("JP", "Japan", "Japon"),
            DiscoverCountryOption("IN", "India", "Inde"),
            DiscoverCountryOption("DE", "Germany", "Allemagne"),
            DiscoverCountryOption("ES", "Spain", "Espagne"),
            DiscoverCountryOption("IT", "Italy", "Italie"),
            DiscoverCountryOption("AU", "Australia", "Australie"),
            DiscoverCountryOption("MX", "Mexico", "Mexique"),
            DiscoverCountryOption("BR", "Brazil", "Brésil"),
            DiscoverCountryOption("CN", "China", "Chine"),
            DiscoverCountryOption("HK", "Hong Kong", "Hong Kong"),
            DiscoverCountryOption("TW", "Taiwan", "Taïwan"),
            DiscoverCountryOption("TH", "Thailand", "Thaïlande"),
            DiscoverCountryOption("TR", "Turkey", "Turquie"),
            DiscoverCountryOption("SE", "Sweden", "Suède"),
            DiscoverCountryOption("DK", "Denmark", "Danemark"),
            DiscoverCountryOption("NO", "Norway", "Norvège"),
            DiscoverCountryOption("NL", "Netherlands", "Pays-Bas"),
            DiscoverCountryOption("IE", "Ireland", "Irlande"),
            DiscoverCountryOption("PL", "Poland", "Pologne"),
        )

        val DISCOVER_LANGUAGES: List<DiscoverLanguageOption> = listOf(
            DiscoverLanguageOption("en", "English", "Anglais"),
            DiscoverLanguageOption("fr", "French", "Français"),
            DiscoverLanguageOption("es", "Spanish", "Espagnol"),
            DiscoverLanguageOption("ja", "Japanese", "Japonais"),
            DiscoverLanguageOption("ko", "Korean", "Coréen"),
            DiscoverLanguageOption("de", "German", "Allemand"),
            DiscoverLanguageOption("it", "Italian", "Italien"),
            DiscoverLanguageOption("pt", "Portuguese", "Portugais"),
            DiscoverLanguageOption("hi", "Hindi", "Hindi"),
            DiscoverLanguageOption("zh", "Chinese", "Chinois"),
            DiscoverLanguageOption("sv", "Swedish", "Suédois"),
            DiscoverLanguageOption("da", "Danish", "Danois"),
            DiscoverLanguageOption("no", "Norwegian", "Norvégien"),
            DiscoverLanguageOption("tr", "Turkish", "Turc"),
        )

        fun streamingServiceById(id: String?): StreamingServiceChip? =
            id?.let { needle -> STREAMING_SERVICES.firstOrNull { it.id.equals(needle, ignoreCase = true) } }

        fun findBrandById(id: String?): BrandEntity? =
            id?.let { needle -> (STREAMING_NETWORKS + FILM_STUDIOS).firstOrNull { it.id.equals(needle, ignoreCase = true) } }

        val DISCOVER_GENRES: List<TmdbGenreChip> = listOf(
            TmdbGenreChip(10759, "Action & Adventure", "Action & Aventure", "Action & Adventure"),
            TmdbGenreChip(28, "Action", "Action", "Action"),
            TmdbGenreChip(12, "Adventure", "Aventure", "Adventure"),
            TmdbGenreChip(16, "Animation", "Animation", "Animation"),
            TmdbGenreChip(35, "Comedy", "Comédie", "Comedy"),
            TmdbGenreChip(80, "Crime", "Crime", "Crime"),
            TmdbGenreChip(99, "Documentary", "Documentaire", "Documentary"),
            TmdbGenreChip(18, "Drama", "Drame", "Drama"),
            TmdbGenreChip(10751, "Family", "Famille", "Family"),
            TmdbGenreChip(14, "Fantasy", "Fantastique", "Fantasy"),
            TmdbGenreChip(36, "History", "Histoire", "History"),
            TmdbGenreChip(27, "Horror", "Horreur", "Horror"),
            TmdbGenreChip(10762, "Kids", "Enfants", "Kids"),
            TmdbGenreChip(10402, "Music", "Musique", "Music"),
            TmdbGenreChip(9648, "Mystery", "Mystère", "Mystery"),
            TmdbGenreChip(10763, "News", "Actualités", "News"),
            TmdbGenreChip(10764, "Reality", "Télé-réalité", "Reality"),
            TmdbGenreChip(10749, "Romance", "Romance", "Romance"),
            TmdbGenreChip(878, "Science Fiction", "Science-Fiction", "Science Fiction"),
            TmdbGenreChip(10765, "Sci-Fi & Fantasy", "Sci-Fi & Fantastique", "Sci-Fi & Fantasy"),
            TmdbGenreChip(10766, "Soap", "Feuilleton", "Soap"),
            TmdbGenreChip(10767, "Talk", "Talk-show", "Talk"),
            TmdbGenreChip(53, "Thriller", "Thriller", "Thriller"),
            TmdbGenreChip(10752, "War", "Guerre", "War"),
            TmdbGenreChip(10768, "War & Politics", "Guerre & Politique", "War & Politics"),
            TmdbGenreChip(37, "Western", "Western", "Western"),
        )

        private val MOVIE_ONLY_GENRE_IDS = setOf(28, 12, 14, 36, 27, 10402, 10749, 878, 53, 10752)
        private val TV_ONLY_GENRE_IDS = setOf(10759, 10762, 10763, 10764, 10765, 10766, 10767, 10768)
        private val SHARED_MOVIE_TV_GENRE_IDS = setOf(16, 35, 80, 99, 18, 10751, 9648, 37)

        val VALID_TMDB_MOVIE_GENRE_IDS = MOVIE_ONLY_GENRE_IDS + SHARED_MOVIE_TV_GENRE_IDS
        val VALID_TMDB_TV_GENRE_IDS = TV_ONLY_GENRE_IDS + SHARED_MOVIE_TV_GENRE_IDS

        /**
         * Returns the strictly valid TMDB genre chips for the active Discover media filter.
         * Ensures Movie-only genres never appear under TV Shows and TV-only genres never appear under Movies.
         */
        fun genresForMediaFilter(mediaFilter: DiscoverMediaFilter): List<TmdbGenreChip> = when (mediaFilter) {
            DiscoverMediaFilter.MOVIES -> DISCOVER_GENRES.filter { it.id in VALID_TMDB_MOVIE_GENRE_IDS }
            DiscoverMediaFilter.TV_SHOWS -> DISCOVER_GENRES.filter { it.id in VALID_TMDB_TV_GENRE_IDS }
            else -> DISCOVER_GENRES
        }

        /**
         * Maps or clears a selected genre ID when switching between Movies / TV Shows / All so an
         * incompatible genre ID is never carried across endpoints.
         */
        fun normalizeGenreIdForMediaFilter(genreId: Int?, mediaFilter: DiscoverMediaFilter): Int? {
            if (genreId == null) return null
            return when (mediaFilter) {
                DiscoverMediaFilter.MOVIES -> when (genreId) {
                    in VALID_TMDB_MOVIE_GENRE_IDS -> genreId
                    10759 -> 28 // Action & Adventure -> Action
                    10765 -> 878 // Sci-Fi & Fantasy -> Science Fiction
                    10768 -> 10752 // War & Politics -> War
                    else -> null // Kids, Reality, Talk, News, Soap -> fall back to All
                }
                DiscoverMediaFilter.TV_SHOWS -> when (genreId) {
                    in VALID_TMDB_TV_GENRE_IDS -> genreId
                    28, 12 -> 10759 // Action / Adventure -> Action & Adventure
                    878, 14 -> 10765 // Science Fiction / Fantasy -> Sci-Fi & Fantasy
                    10752 -> 10768 // War -> War & Politics
                    else -> null // Horror, Romance, Thriller, History, Music -> fall back to All
                }
                DiscoverMediaFilter.ALL -> genreId
                DiscoverMediaFilter.NETWORKS_STUDIOS -> null
            }
        }

        /**
         * Resolves a genre chip ID into a strictly valid TMDB `with_genres` parameter for `/discover/movie`
         * or `/discover/tv`. Returns `null` when no valid equivalent exists for that endpoint so callers
         * skip the query instead of sending an invalid ID that TMDB ignores (returning unfiltered shows).
         */
        fun resolveDiscoverGenreParam(genreId: Int, type: MediaType): String? = when (type) {
            MediaType.MOVIE -> when (genreId) {
                in VALID_TMDB_MOVIE_GENRE_IDS -> genreId.toString()
                10759 -> "28|12"
                10765 -> "878|14"
                10768 -> "10752"
                else -> null
            }
            MediaType.SERIES -> when (genreId) {
                in VALID_TMDB_TV_GENRE_IDS -> genreId.toString()
                28, 12 -> "10759"
                878, 14 -> "10765"
                10752 -> "10768"
                else -> null
            }
        }

        internal fun resolveFallbackGenreName(genreChip: TmdbGenreChip, type: MediaType): String = when (type) {
            MediaType.SERIES -> when (genreChip.id) {
                28, 12, 10759 -> "Action & Adventure"
                878, 14, 10765 -> "Sci-Fi & Fantasy"
                10752, 10768 -> "War & Politics"
                else -> genreChip.elfhostedName
            }
            MediaType.MOVIE -> when (genreChip.id) {
                10759 -> "Action"
                10765 -> "Science Fiction"
                10762 -> "Family"
                10768 -> "War"
                else -> genreChip.elfhostedName
            }
        }

        private val GENRE_ID_TO_NAME: Map<Int, String> = DISCOVER_GENRES.associate { it.id to it.nameEn } + mapOf(
            10770 to "TV Movie",
        )

        /**
         * Enforces SPEC §3 strict visibility rules across Home, recommendations, carousels,
         * Movies, and TV Series (never applied to explicit Search results!).
         */
        fun filterByPreferences(items: List<MediaItem>, prefs: UserPreferences): List<MediaItem> =
            items.filter { item ->
                if (item.isHiddenCatalogPlaceholder()) return@filter false
                if (prefs.hideMoviesBefore1995 && !item.isLiveEvent && item.year != null && item.year < 1995) {
                    return@filter false
                }
                if (!prefs.isCategoryEnabled(ContentCategory.ANIMATION) && item.isAnimationGenre()) {
                    return@filter false
                }
                if (item.isLiveEvent && !prefs.isCategoryEnabled(ContentCategory.LIVE_SPORTS)) {
                    return@filter false
                }
                if (item.isAnime && !prefs.isCategoryEnabled(ContentCategory.ANIME)) {
                    return@filter false
                }
                if (item.isDocumentary && !prefs.isCategoryEnabled(ContentCategory.DOCUMENTARY)) {
                    return@filter false
                }
                if (!item.isLiveEvent && !item.isAnime && !item.isDocumentary) {
                    if (item.type == MediaType.MOVIE && !prefs.isCategoryEnabled(ContentCategory.MOVIES)) {
                        return@filter false
                    }
                    if (item.type == MediaType.SERIES && !prefs.isCategoryEnabled(ContentCategory.TV_SERIES)) {
                        return@filter false
                    }
                }
                true
            }

        private fun interleaveLists(a: List<MediaItem>, b: List<MediaItem>): List<MediaItem> {
            val out = ArrayList<MediaItem>(a.size + b.size)
            val max = maxOf(a.size, b.size)
            for (i in 0 until max) {
                if (i < a.size) out.add(a[i])
                if (i < b.size) out.add(b[i])
            }
            return out
        }
    }
}

// Keep TMDB's ranking, skipping localized title art and small or non-widescreen images.
internal fun parseHeroBackdrops(body: String): List<String> {
    val images = Json.parseToJsonElement(body).jsonObject["backdrops"] as? JsonArray ?: return emptyList()
    return images.asSequence().mapNotNull { entry ->
        val image = entry as? JsonObject ?: return@mapNotNull null
        val width = image["width"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
        val height = image["height"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
        if (width < 1920 || height < 1080 || abs(width.toDouble() / height - 16.0 / 9) > 0.02 ||
            image["iso_639_1"]?.jsonPrimitive?.contentOrNull != null) return@mapNotNull null
        val path = image["file_path"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
        if (!path.startsWith("/") || !path.endsWith(".jpg")) return@mapNotNull null
        // This Brand New Day source frame itself cuts off the actor above the nose.
        if (path == "/qeQJx07rK2xm8SD2sJxFKhE7gs0.jpg") return@mapNotNull null
        "https://image.tmdb.org/t/p/w1280$path"
    }.distinct().take(6).toList()
}

private fun extractTmdbFilePathKey(urlOrPath: String?): String? {
    val clean = urlOrPath?.trim()?.takeIf { it.isNotBlank() } ?: return null
    val idx = clean.lastIndexOf('/')
    if (idx < 0 || idx >= clean.lastIndex) return null
    return clean.substring(idx).substringBefore('?').lowercase()
}

/**
 * Parses TMDB `GET /movie/{movieId}/images?include_image_language=null,en,fr` backdrops for
 * the Movie Details auto-rotating preview carousel:
 * - Prioritizes clean textless backdrops (`iso_639_1 == null` / blank) strictly ahead of `en`/`fr`.
 * - Keeps high-resolution landscape stills (`width >= 1280`, aspect >= 1.5).
 * - Deduplicates against [primaryBackdropUrl] by file path, always puts primary at index 0,
 *   and caps total pool to 8 backdrops.
 */
internal fun parseMovieDetailBackdrops(body: String, primaryBackdropUrl: String?): List<String> {
    val out = ArrayList<String>(8)
    val seenPathKeys = HashSet<String>()
    val cleanPrimary = primaryBackdropUrl?.trim()?.takeIf { it.isNotBlank() }
        ?.let { dev.couchplay.shared.model.TmdbImageUrls.capBackdropUrl(it) }
    if (cleanPrimary != null) {
        out.add(cleanPrimary)
        extractTmdbFilePathKey(cleanPrimary)?.let { seenPathKeys.add(it) }
    }
    val images = runCatching {
        Json.parseToJsonElement(body).jsonObject["backdrops"] as? JsonArray
    }.getOrNull() ?: return out

    data class BackdropCandidate(val url: String, val pathKey: String, val textless: Boolean, val voteAvg: Double, val width: Int)

    val candidates = images.mapNotNull { entry ->
        val obj = entry as? JsonObject ?: return@mapNotNull null
        val width = obj["width"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
        val height = obj["height"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
        if (width < 1280 || height <= 0 || width <= height || (width.toDouble() / height) < 1.5) return@mapNotNull null
        val filePath = obj["file_path"]?.jsonPrimitive?.contentOrNull?.trim() ?: return@mapNotNull null
        if (!filePath.startsWith("/") || !(filePath.endsWith(".jpg", ignoreCase = true) || filePath.endsWith(".png", ignoreCase = true))) {
            return@mapNotNull null
        }
        if (filePath == "/qeQJx07rK2xm8SD2sJxFKhE7gs0.jpg") return@mapNotNull null
        val pathKey = filePath.lowercase()
        val lang = obj["iso_639_1"]?.jsonPrimitive?.contentOrNull?.trim()
        val textless = lang.isNullOrBlank() || lang.equals("null", ignoreCase = true)
        val voteAvg = obj["vote_average"]?.jsonPrimitive?.doubleOrNull ?: 0.0
        BackdropCandidate(
            url = "https://image.tmdb.org/t/p/w1280$filePath",
            pathKey = pathKey,
            textless = textless,
            voteAvg = voteAvg,
            width = width,
        )
    }.sortedWith(
        compareByDescending<BackdropCandidate> { it.textless }
            .thenByDescending { it.voteAvg }
            .thenByDescending { it.width },
    )

    for (cand in candidates) {
        if (out.size >= 8) break
        if (seenPathKeys.add(cand.pathKey)) {
            out.add(cand.url)
        }
    }
    return out
}

/**
 * Selects varied "Because You Watched" seed titles across a broad pool of the user's
 * watched/favorite/watching titles using an hourly + session shuffle seed.
 * Returns an empty list on discovery-only rotation slots when `!forceShow` so BYW
 * rotates naturally instead of being permanently pinned on every Home visit.
 */
internal fun selectDynamicBywSeeds(
    seeds: List<MediaItem>,
    shuffleNonce: Int,
    recentlyUsedSeedKeys: Set<String> = emptySet(),
    maxCandidates: Int = 6,
    bucketHour: Long = currentTimeMillis() / (60L * 60L * 1000L),
    forceShow: Boolean = false,
): List<MediaItem> {
    val valid = seeds
        .filter { it.title.isNotBlank() && !it.isLiveEvent }
        .distinctBy { "${it.type}:${it.canonicalKey()}" }
        .take(30)
    if (valid.isEmpty()) return emptyList()

    // Rotate BYW naturally with other discovery rows rather than forcing it every single visit.
    if (!forceShow && recentlyUsedSeedKeys.isNotEmpty()) {
        val slot = abs((bucketHour.toInt() * 7) xor (shuffleNonce * 13)) % 3
        if (slot == 0) return emptyList()
    }

    val rng = kotlin.random.Random((bucketHour * 31L) xor (shuffleNonce * 997L))
    val fresh = valid.filterNot { it.canonicalKey() in recentlyUsedSeedKeys }.shuffled(rng)
    val pool = if (fresh.isNotEmpty()) {
        fresh
    } else if (forceShow) {
        valid.shuffled(rng)
    } else {
        // When all seeds were just shown and row isn't mandatory, let other discovery rows breathe.
        return emptyList()
    }
    return pool.take(maxCandidates.coerceAtLeast(1))
}

/**
 * Keeps recommendations tightly aligned with relevance and quality:
 * - Filters out low-vote / low-rating noise (relaxing gracefully only if < minOf(limit, 6) match).
 * - Uses tiered soft rotation (gentle shuffle within top 8, then next 8) instead of a full random shuffle
 *   so the most closely related picks always lead the row.
 */
internal fun selectRelevantRecommendations(
    candidates: List<Pair<MediaItem, Int>>,
    recentlyShownKeys: Set<String> = emptySet(),
    rng: kotlin.random.Random = kotlin.random.Random(0),
    limit: Int = 20,
    minRating: Double = 6.3,
    minVotes: Int = 100,
): List<MediaItem> {
    if (candidates.isEmpty() || limit <= 0) return emptyList()
    val deduped = candidates.distinctBy { "${it.first.type}:${it.first.canonicalKey()}" }
    val strict = deduped.filter { (item, votes) ->
        votes >= minVotes && (item.rating == null || item.rating >= minRating)
    }
    val relaxed = if (strict.size >= minOf(limit, 6)) {
        strict
    } else {
        val medium = deduped.filter { (item, votes) ->
            votes >= (minVotes / 2) && (item.rating == null || item.rating >= (minRating - 0.5))
        }
        if (medium.size >= minOf(limit, 6)) medium else deduped
    }
    val items = relaxed.map { it.first }
    val unseen = items.filterNot { "${it.type}:${it.canonicalKey()}" in recentlyShownKeys }
    val seen = items.filter { "${it.type}:${it.canonicalKey()}" in recentlyShownKeys }
    val tier1 = unseen.take(8).shuffled(rng)
    val tier2 = unseen.drop(8).take(8).shuffled(rng)
    val tier3 = unseen.drop(16)
    return (tier1 + tier2 + tier3 + seen.shuffled(rng))
        .distinctBy { "${it.type}:${it.canonicalKey()}" }
        .take(limit)
}

enum class HomeReleaseKind {
    STREAMING,
    DVD,
}

data class TheatricalMovieHomeReleaseInfo(
    val isTheatricalOnly: Boolean = false,
    val nextHomeReleaseDate: String? = null,
    val nextHomeReleaseKind: HomeReleaseKind? = null,
)

/**
 * Parses TMDB `release_dates` to determine whether a movie is currently in theaters only
 * (opened theatrically within the last 150 days with NO Digital [4], Physical/DVD [5], or TV [6]
 * release on or before [todayIso]), and if so, returns the earliest upcoming Streaming (type 4) or
 * DVD/Blu-ray (type 5) release date when announced (or null when TBD).
 */
internal fun parseTheatricalHomeReleaseInfo(
    releaseDatesObj: JsonObject?,
    fallbackReleaseDate: String?,
    todayIso: String,
): TheatricalMovieHomeReleaseInfo {
    if (todayIso.length < 10) return TheatricalMovieHomeReleaseInfo()
    fun approxDay(iso: String): Int? {
        if (iso.length < 10) return null
        val y = iso.substring(0, 4).toIntOrNull() ?: return null
        val m = iso.substring(5, 7).toIntOrNull() ?: return null
        val d = iso.substring(8, 10).toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return y * 365 + (m - 1) * 30 + d
    }
    val todayDays = approxDay(todayIso) ?: return TheatricalMovieHomeReleaseInfo()
    var hasHomeRelease = false
    var earliestTheatrical: String? = null
    val preferredRegions = setOf("CA", "US", "FR", "GB")
    var prefStreamingDate: String? = null
    var anyStreamingDate: String? = null
    var prefDvdDate: String? = null
    var anyDvdDate: String? = null

    val results = releaseDatesObj?.get("results")?.jsonArray
    if (results != null) {
        for (regionEl in results) {
            val regionObj = regionEl as? JsonObject ?: continue
            val iso = regionObj["iso_3166_1"]?.jsonPrimitive?.contentOrNull?.uppercase().orEmpty()
            val isPreferred = iso in preferredRegions
            val dates = regionObj["release_dates"]?.jsonArray ?: continue
            for (dEl in dates) {
                val dObj = dEl as? JsonObject ?: continue
                val type = dObj["type"]?.jsonPrimitive?.intOrNull ?: continue
                val date = dObj["release_date"]?.jsonPrimitive?.contentOrNull?.take(10)
                    ?.takeIf { it.length == 10 } ?: continue
                if (date <= todayIso) {
                    when (type) {
                        4, 5, 6 -> hasHomeRelease = true
                        2, 3 -> {
                            if (earliestTheatrical == null || date < earliestTheatrical!!) {
                                earliestTheatrical = date
                            }
                        }
                    }
                } else {
                    when (type) {
                        4 -> {
                            if (anyStreamingDate == null || date < anyStreamingDate!!) anyStreamingDate = date
                            if (isPreferred && (prefStreamingDate == null || date < prefStreamingDate!!)) {
                                prefStreamingDate = date
                            }
                        }
                        5 -> {
                            if (anyDvdDate == null || date < anyDvdDate!!) anyDvdDate = date
                            if (isPreferred && (prefDvdDate == null || date < prefDvdDate!!)) {
                                prefDvdDate = date
                            }
                        }
                    }
                }
            }
        }
    }
    if (hasHomeRelease) return TheatricalMovieHomeReleaseInfo(isTheatricalOnly = false)
    val effectiveTheatrical = earliestTheatrical
        ?: fallbackReleaseDate?.take(10)?.takeIf { it.length == 10 && it <= todayIso }
        ?: return TheatricalMovieHomeReleaseInfo(isTheatricalOnly = false)
    val relDays = approxDay(effectiveTheatrical) ?: return TheatricalMovieHomeReleaseInfo(isTheatricalOnly = false)
    if ((todayDays - relDays) !in 0..150) return TheatricalMovieHomeReleaseInfo(isTheatricalOnly = false)

    val streamDate = prefStreamingDate ?: anyStreamingDate
    val dvdDate = prefDvdDate ?: anyDvdDate
    val (nextDate, nextKind) = when {
        streamDate != null && dvdDate != null -> {
            if (streamDate <= dvdDate) streamDate to HomeReleaseKind.STREAMING else dvdDate to HomeReleaseKind.DVD
        }
        streamDate != null -> streamDate to HomeReleaseKind.STREAMING
        dvdDate != null -> dvdDate to HomeReleaseKind.DVD
        else -> null to null
    }
    return TheatricalMovieHomeReleaseInfo(
        isTheatricalOnly = true,
        nextHomeReleaseDate = nextDate,
        nextHomeReleaseKind = nextKind,
    )
}

internal fun isTheatricalOnlyReleaseDates(
    releaseDatesObj: JsonObject?,
    fallbackReleaseDate: String?,
    todayIso: String,
): Boolean = parseTheatricalHomeReleaseInfo(releaseDatesObj, fallbackReleaseDate, todayIso).isTheatricalOnly
