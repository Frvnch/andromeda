package dev.couchplay.shared.data.sources

import dev.couchplay.shared.model.CatalogRow
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.platform.createPlatformHttpClient
import dev.couchplay.shared.platform.currentTimeMillis
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Exclusive Anime metadata & catalog provider backed by the public AniList GraphQL API
 * (`https://graphql.anilist.co` — zero API key required).
 *
 * Implements SPEC §6 Anime rows with 12–24h page-depth rotation, single-request batched
 * GraphQL loading, TTL caching, 429 rate-limit backoff, and near-infinite pagination:
 * 1. Airing This Season
 * 2. All-Time Popular
 * 3. Top Rated
 * 4. Action & Shonen
 * 5. Fantasy & Isekai
 * 6. Slice of Life & Romance
 * 7. Anime Movies
 */
class AniListProvider(
    private val http: HttpClient = createPlatformHttpClient(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val requestMutex = Mutex()
    private val cacheMutex = Mutex()
    private var lastRequestAtMs: Long = 0L

    private data class CachedRows(val savedAtMs: Long, val rows: List<CatalogRow>)
    private data class CachedPage(val savedAtMs: Long, val items: List<MediaItem>)

    private val categoryRowsCache = HashMap<String, CachedRows>()
    private val rowPageCache = HashMap<String, CachedPage>()
    private val homeRowCache = HashMap<String, Pair<Long, CatalogRow>>()

    suspend fun clearCaches() {
        cacheMutex.withLock {
            categoryRowsCache.clear()
            rowPageCache.clear()
            homeRowCache.clear()
        }
    }

    data class AnimeRowSpec(
        val id: String,
        val titleEn: String,
        val titleFr: String,
        val filterClause: String,
        val sortClause: String,
        val maxRotationPages: Int = 5,
    )

    val rowSpecs: List<AnimeRowSpec> = listOf(
        AnimeRowSpec(
            id = "anime_airing_season",
            titleEn = "Airing This Season",
            titleFr = "En cours cette saison",
            filterClause = "status: RELEASING",
            sortClause = "[POPULARITY_DESC, TRENDING_DESC]",
            maxRotationPages = 3,
        ),
        AnimeRowSpec(
            id = "anime_all_time_popular",
            titleEn = "All-Time Popular",
            titleFr = "Populaires de tous les temps",
            filterClause = "averageScore_greater: 68",
            sortClause = "[POPULARITY_DESC]",
            maxRotationPages = 5,
        ),
        AnimeRowSpec(
            id = "anime_top_rated",
            titleEn = "Top Rated",
            titleFr = "Les mieux notés",
            filterClause = "averageScore_greater: 78",
            sortClause = "[SCORE_DESC]",
            maxRotationPages = 5,
        ),
        AnimeRowSpec(
            id = "anime_action_shonen",
            titleEn = "Action & Shonen",
            titleFr = "Action & Shonen",
            filterClause = """genre_in: ["Action", "Adventure"], averageScore_greater: 68""",
            sortClause = "[POPULARITY_DESC]",
            maxRotationPages = 5,
        ),
        AnimeRowSpec(
            id = "anime_fantasy_isekai",
            titleEn = "Fantasy & Isekai",
            titleFr = "Fantastique & Isekai",
            filterClause = """genre: "Fantasy", tag_in: ["Isekai", "Magic", "Swordplay"], averageScore_greater: 66""",
            sortClause = "[POPULARITY_DESC]",
            maxRotationPages = 5,
        ),
        AnimeRowSpec(
            id = "anime_slice_of_life_romance",
            titleEn = "Slice of Life & Romance",
            titleFr = "Tranche de vie & Romance",
            filterClause = """genre_in: ["Slice of Life", "Romance"], averageScore_greater: 68""",
            sortClause = "[POPULARITY_DESC]",
            maxRotationPages = 5,
        ),
        AnimeRowSpec(
            id = "anime_movies",
            titleEn = "Anime Movies",
            titleFr = "Films d'animation japonais",
            filterClause = "format: MOVIE, averageScore_greater: 68",
            sortClause = "[POPULARITY_DESC]",
            maxRotationPages = 5,
        ),
    )

    private fun currentRotationBucket12h(): Int =
        (currentTimeMillis() / (12L * 60L * 60L * 1000L)).toInt()

    /**
     * Deterministic 12-hour rotation bucket across pages 1..maxPages so rows stay fresh
     * across visits without flickering mid-session.
     */
    fun rotatedPageFor(rowId: String, maxPages: Int, shuffleNonce: Int = 0): Int {
        val bucket12h = currentRotationBucket12h()
        val hash = (rowId.hashCode() * 31) xor (bucket12h * 17) xor (shuffleNonce * 13)
        val safeHash = if (hash == Int.MIN_VALUE) 0 else kotlin.math.abs(hash)
        return (safeHash % maxPages.coerceAtLeast(1)) + 1
    }

    /**
     * Loads all 7 Anime category rows in a SINGLE batched aliased GraphQL request to avoid
     * AniList burst rate limits (HTTP 429), with 15-minute TTL caching and per-row fallback.
     * Any row returning 0 items is omitted (never renders an empty row).
     */
    suspend fun loadAnimeCategoryRows(
        isFrench: Boolean = false,
        shuffleNonce: Int = 0,
    ): List<CatalogRow> = withContext(Dispatchers.Default) {
        val bucket = currentRotationBucket12h()
        val cacheKey = "${if (isFrench) "fr" else "en"}:$bucket:$shuffleNonce"
        val now = currentTimeMillis()

        cacheMutex.withLock {
            categoryRowsCache[cacheKey]?.takeIf { now - it.savedAtMs < CACHE_TTL_MS && it.rows.isNotEmpty() }
                ?.let { return@withContext it.rows }
        }

        val pageBySpec = rowSpecs.associate { spec ->
            spec.id to rotatedPageFor(spec.id, spec.maxRotationPages, shuffleNonce)
        }

        // Batch all 7 rows into ONE GraphQL POST using field aliases (r0..r6)
        val batchedMap = runCatching {
            queryBatchedRows(rowSpecs, pageBySpec, perPage = 22)
        }.getOrDefault(emptyMap())

        val rows = ArrayList<CatalogRow>(rowSpecs.size)
        for (spec in rowSpecs) {
            val page = pageBySpec[spec.id] ?: 1
            var items = batchedMap[spec.id].orEmpty()
            // If batched response missed a row (or rotated page was empty), retry sequentially with throttling
            if (items.isEmpty()) {
                items = runCatching { queryAniListRow(spec, page = page, perPage = 22) }.getOrDefault(emptyList())
                if (items.isEmpty() && page > 1) {
                    items = runCatching { queryAniListRow(spec, page = 1, perPage = 22) }.getOrDefault(emptyList())
                }
            }
            if (items.isNotEmpty()) {
                cacheMutex.withLock {
                    rowPageCache["${spec.id}:$page"] = CachedPage(currentTimeMillis(), items)
                }
                rows.add(
                    CatalogRow(
                        id = spec.id,
                        title = if (isFrench) spec.titleFr else spec.titleEn,
                        sourceId = SOURCE_ID,
                        items = items,
                        mediaType = if (spec.id == "anime_movies") MediaType.MOVIE else MediaType.SERIES,
                    ),
                )
            }
        }

        if (rows.isNotEmpty()) {
            cacheMutex.withLock {
                categoryRowsCache[cacheKey] = CachedRows(currentTimeMillis(), rows)
            }
        }
        rows
    }

    suspend fun loadAnimeRowPage(
        rowId: String,
        page: Int,
        perPage: Int = 22,
        sortOverride: DiscoverSortOption? = null,
    ): List<MediaItem> {
        val spec = rowSpecs.firstOrNull { it.id == rowId } ?: return emptyList()
        val safePage = page.coerceAtLeast(1)
        val sortKey = sortOverride?.name ?: "default"
        val pageKey = "$rowId:$safePage:$sortKey"
        val now = currentTimeMillis()
        cacheMutex.withLock {
            rowPageCache[pageKey]?.takeIf { now - it.savedAtMs < CACHE_TTL_MS && it.items.isNotEmpty() }
                ?.let { return it.items }
        }
        val effectiveSpec = if (sortOverride != null) {
            spec.copy(sortClause = aniListSortClauseFor(sortOverride))
        } else {
            spec
        }
        val items = runCatching { queryAniListRow(effectiveSpec, page = safePage, perPage = perPage) }
            .getOrDefault(emptyList())
        if (items.isNotEmpty()) {
            cacheMutex.withLock {
                rowPageCache[pageKey] = CachedPage(currentTimeMillis(), items)
            }
        }
        return items
    }

    internal fun aniListSortClauseFor(sortOption: DiscoverSortOption): String = when (sortOption) {
        DiscoverSortOption.MOST_POPULAR, DiscoverSortOption.SHORTEST_RUNTIME -> "[POPULARITY_DESC]"
        DiscoverSortOption.TOP_RATED -> "[SCORE_DESC]"
        DiscoverSortOption.TRENDING -> "[TRENDING_DESC]"
        DiscoverSortOption.NEWEST -> "[START_DATE_DESC]"
        DiscoverSortOption.TITLE_AZ -> "[TITLE_ENGLISH]"
    }

    suspend fun loadHomeAnimeRow(isFrench: Boolean = false, shuffleNonce: Int = 0): CatalogRow? {
        val bucket = currentRotationBucket12h()
        val cacheKey = "${if (isFrench) "fr" else "en"}:$bucket:$shuffleNonce"
        val now = currentTimeMillis()
        cacheMutex.withLock {
            homeRowCache[cacheKey]?.takeIf { now - it.first < CACHE_TTL_MS }?.let { return it.second }
        }
        val spec = rowSpecs.first()
        val page = rotatedPageFor("home_anime", 3, shuffleNonce)
        val items = runCatching { queryAniListRow(spec, page = page, perPage = 18) }.getOrDefault(emptyList())
        if (items.isEmpty()) return null
        val row = CatalogRow(
            id = dev.couchplay.shared.model.UserPreferences.ROW_ANIME,
            title = if (isFrench) "Anime populaires" else "Popular Anime",
            sourceId = SOURCE_ID,
            items = items,
            mediaType = MediaType.SERIES,
        )
        cacheMutex.withLock { homeRowCache[cacheKey] = currentTimeMillis() to row }
        return row
    }

    suspend fun loadFlagshipAnimeArtwork(): Pair<String?, String?> {
        val items = loadAnimeRowPage(rowSpecs[1].id, page = 1, perPage = 4)
        val first = items.firstOrNull { !it.backdropUrl.isNullOrBlank() } ?: items.firstOrNull()
        return first?.backdropUrl to first?.posterUrl
    }

    suspend fun searchAnime(query: String, limit: Int = 18): List<MediaItem> = withContext(Dispatchers.Default) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext emptyList()
        val gql = """
            query (${'$'}search: String, ${'$'}perPage: Int) {
              Page(page: 1, perPage: ${'$'}perPage) {
                media(type: ANIME, search: ${'$'}search, isAdult: false, sort: [SEARCH_MATCH, POPULARITY_DESC]) {
                  $MEDIA_FIELDS
                }
              }
            }
        """.trimIndent()
        val variables = buildJsonObject {
            put("search", q)
            put("perPage", limit)
        }
        runCatching { executeGraphQlSinglePage(gql, variables) }.getOrDefault(emptyList())
    }

    private suspend fun queryBatchedRows(
        specs: List<AnimeRowSpec>,
        pageBySpec: Map<String, Int>,
        perPage: Int,
    ): Map<String, List<MediaItem>> {
        val aliasSelections = specs.mapIndexed { idx, spec ->
            val page = (pageBySpec[spec.id] ?: 1).coerceAtLeast(1)
            """
              r$idx: Page(page: $page, perPage: $perPage) {
                media(type: ANIME, isAdult: false, ${spec.filterClause}, sort: ${spec.sortClause}) {
                  $MEDIA_FIELDS
                }
              }
            """.trimIndent()
        }.joinToString("\n")
        val gql = "query {\n$aliasSelections\n}"
        val raw = executeGraphQlRaw(gql, buildJsonObject {}) ?: return emptyMap()
        return parseBatchedMediaPages(raw, specs)
    }

    internal fun parseBatchedMediaPages(rawJson: String, specs: List<AnimeRowSpec> = rowSpecs): Map<String, List<MediaItem>> = try {
        val dataObj = (json.parseToJsonElement(rawJson) as? JsonObject)?.get("data") as? JsonObject
            ?: return emptyMap()
        val out = LinkedHashMap<String, List<MediaItem>>(specs.size)
        specs.forEachIndexed { idx, spec ->
            val mediaArr = (dataObj["r$idx"] as? JsonObject)?.get("media") as? JsonArray ?: return@forEachIndexed
            val items = mediaArr.mapNotNull { el ->
                (el as? JsonObject)?.let { node -> runCatching { parseMediaNode(node) }.getOrNull() }
            }.distinctBy { it.canonicalKey() }
            if (items.isNotEmpty()) out[spec.id] = items
        }
        out
    } catch (_: Throwable) {
        emptyMap()
    }

    private suspend fun queryAniListRow(spec: AnimeRowSpec, page: Int, perPage: Int): List<MediaItem> =
        withContext(Dispatchers.Default) {
            val gql = """
                query (${'$'}page: Int, ${'$'}perPage: Int) {
                  Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                    media(type: ANIME, isAdult: false, ${spec.filterClause}, sort: ${spec.sortClause}) {
                      $MEDIA_FIELDS
                    }
                  }
                }
            """.trimIndent()
            val variables = buildJsonObject {
                put("page", page)
                put("perPage", perPage)
            }
            executeGraphQlSinglePage(gql, variables)
        }

    private suspend fun executeGraphQlSinglePage(query: String, variables: JsonObject): List<MediaItem> {
        val raw = executeGraphQlRaw(query, variables) ?: return emptyList()
        return parseMediaPage(raw)
    }

    /**
     * Serialized, rate-limit-aware GraphQL POST executor.
     * Spaces outgoing AniList requests and backs off cleanly on HTTP 429 using Retry-After.
     */
    private suspend fun executeGraphQlRaw(query: String, variables: JsonObject): String? {
        val payload = json.encodeToString(
            buildJsonObject {
                put("query", query)
                put("variables", variables)
            },
        )
        return requestMutex.withLock {
            var attempt = 0
            while (attempt < 3) {
                val elapsed = currentTimeMillis() - lastRequestAtMs
                if (lastRequestAtMs > 0L && elapsed < MIN_REQUEST_GAP_MS) {
                    delay(MIN_REQUEST_GAP_MS - elapsed)
                }
                val resp = runCatching {
                    http.post(ANILIST_URL) {
                        contentType(ContentType.Application.Json)
                        header("Accept", "application/json")
                        header("User-Agent", "Andromeda/2.0")
                        setBody(payload)
                    }
                }.getOrNull()
                lastRequestAtMs = currentTimeMillis()

                if (resp == null) {
                    attempt++
                    delay(500L * attempt)
                    continue
                }
                if (resp.status.value == 429) {
                    val retrySec = resp.headers["Retry-After"]?.toLongOrNull()?.coerceIn(1L, 5L)
                        ?: (attempt + 1L) * 2L
                    delay(retrySec * 1000L)
                    attempt++
                    continue
                }
                if (!resp.status.isSuccess()) return@withLock null
                return@withLock resp.bodyAsText()
            }
            null
        }
    }

    internal fun parseMediaPage(rawJson: String): List<MediaItem> = try {
        val root = json.parseToJsonElement(rawJson) as? JsonObject ?: return emptyList()
        val mediaArr = ((root["data"] as? JsonObject)?.get("Page") as? JsonObject)?.get("media") as? JsonArray
            ?: return emptyList()
        mediaArr.mapNotNull { el ->
            (el as? JsonObject)?.let { node -> runCatching { parseMediaNode(node) }.getOrNull() }
        }
    } catch (_: Throwable) {
        emptyList()
    }

    private fun parseMediaNode(node: JsonObject): MediaItem? {
        val aniId = node["id"]?.jsonPrimitive?.intOrNull ?: return null
        val titleObj = node["title"] as? JsonObject
        val title = titleObj?.get("english")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: titleObj?.get("romaji")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: titleObj?.get("native")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return null

        val format = node["format"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val mediaType = if (format.equals("MOVIE", ignoreCase = true)) MediaType.MOVIE else MediaType.SERIES
        val year = node["seasonYear"]?.jsonPrimitive?.intOrNull
            ?: (node["startDate"] as? JsonObject)?.get("year")?.jsonPrimitive?.intOrNull
        val avgScore = node["averageScore"]?.jsonPrimitive?.intOrNull
        val rating = avgScore?.let { (it / 10.0) }
        val cover = node["coverImage"] as? JsonObject
        val posterUrl = cover?.get("extraLarge")?.jsonPrimitive?.contentOrNull
            ?: cover?.get("large")?.jsonPrimitive?.contentOrNull
        val bannerUrl = node["bannerImage"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val rawDesc = node["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val overview = rawDesc
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .trim()
        val genres = (node["genres"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            .orEmpty()
            .let { if (it.any { g -> g.equals("Anime", true) }) it else it + "Anime" }
        val duration = node["duration"]?.jsonPrimitive?.intOrNull
        val trailerObj = node["trailer"] as? JsonObject
        val trailerYoutubeId = if (trailerObj?.get("site")?.jsonPrimitive?.contentOrNull.equals("youtube", true)) {
            trailerObj?.get("id")?.jsonPrimitive?.contentOrNull
        } else {
            null
        }
        val status = node["status"]?.jsonPrimitive?.contentOrNull.orEmpty()

        return MediaItem(
            id = "anilist:$aniId",
            sourceId = SOURCE_ID,
            type = mediaType,
            title = title,
            year = year,
            rating = rating,
            posterUrl = posterUrl,
            backdropUrl = bannerUrl ?: posterUrl,
            overview = overview,
            genres = genres,
            runtimeMinutes = duration,
            trailerYoutubeId = trailerYoutubeId,
            isAnime = true,
            originalLanguage = "ja",
            badgeLabel = if (status.equals("RELEASING", true)) "AIRING" else null,
        )
    }

    companion object {
        const val SOURCE_ID = "src_anilist"
        private const val ANILIST_URL = "https://graphql.anilist.co"
        private const val CACHE_TTL_MS = 15L * 60L * 1000L
        private const val MIN_REQUEST_GAP_MS = 350L

        private const val MEDIA_FIELDS = """
            id
            format
            status
            seasonYear
            startDate { year }
            averageScore
            duration
            bannerImage
            description(asHtml: false)
            genres
            title { english romaji native }
            coverImage { extraLarge large }
            trailer { id site }
        """
    }
}
