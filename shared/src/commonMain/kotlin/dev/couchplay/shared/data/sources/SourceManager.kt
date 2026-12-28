package dev.couchplay.shared.data.sources

import dev.couchplay.shared.data.cloud.IpRelayConfig
import dev.couchplay.shared.data.storage.LocalProfileStore
import dev.couchplay.shared.model.CatalogRow
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.isHiddenCatalogPlaceholder
import dev.couchplay.shared.model.MediaSourceConfig
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.SourceType
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.SubtitleLanguageFilter
import dev.couchplay.shared.model.SubtitleTrackOption
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.platform.KeyValueSecretStore
import dev.couchplay.shared.platform.createPlatformHttpClient
import io.ktor.client.HttpClient
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

class SourceManager(
    private val secretStore: KeyValueSecretStore,
    private val http: HttpClient = createPlatformHttpClient(),
    private val defaultRelay: () -> IpRelayConfig? = { null },
) {
    private val detailCache = HashMap<String, MediaItem>()
    private val imdbEnricher = ImdbEnricher(http)
    private val discoveryProvider = DiscoveryFeedProvider(http)

    fun clearLanguageCaches() {
        detailCache.clear()
        imdbEnricher.clearCaches()
    }

    private fun buildProviders(
        configs: List<MediaSourceConfig>,
        langTag: String = "en-US",
        relayConfig: IpRelayConfig? = defaultRelay(),
    ): List<MediaSourceProvider> {
        return configs
            .filter { it.enabled }
            .sortedBy { it.sortOrder }
            .mapNotNull { cfg ->
                when (cfg.type) {
                    SourceType.STREMIO_ADDON -> StremioAddonProvider(
                        id = cfg.id,
                        name = cfg.name,
                        rawBaseUrl = LocalProfileStore.localizedTmdbAddonUrl(cfg.baseUrl, langTag),
                        http = http,
                        relayConfig = relayConfig,
                    )
                    SourceType.JELLYFIN -> JellyfinProvider(
                        id = cfg.id,
                        name = cfg.name,
                        rawBaseUrl = cfg.baseUrl,
                        userId = cfg.jellyfinUserId,
                        accessToken = secretStore.getSecret(cfg.jellyfinTokenKey),
                        http = http,
                    )
                    SourceType.TORBOX -> TorBoxProvider(
                        id = cfg.id,
                        name = cfg.name,
                        apiKey = secretStore.getSecret(cfg.torboxTokenKey),
                        http = http,
                        relayConfig = relayConfig,
                    )
                    SourceType.DEMO -> null
                }
            }
    }

    suspend fun loadHomeCatalogRows(
        configs: List<MediaSourceConfig>,
        cloudBaseUrl: String = "",
        prefs: UserPreferences = UserPreferences(),
    ): List<CatalogRow> = coroutineScope {
        val providers = buildProviders(configs, langTag = prefs.tmdbLanguageTag())
        val providerRowsDef = providers.map { p ->
            async { runCatching { p.getCatalogRows() }.getOrDefault(emptyList()) }
        }
        val discoveryDef = async {
            runCatching {
                discoveryProvider.loadDiscoveryRows(cloudBaseUrl = cloudBaseUrl, prefs = prefs)
            }.getOrDefault(DiscoveryFeedProvider.DiscoveryRows())
        }

        val allProviderRows = providerRowsDef.awaitAll().flatten()
        val discovery = discoveryDef.await()

        val annotatedRows = allProviderRows.map { row ->
            row.copy(items = row.items.filterNot { it.isHiddenCatalogPlaceholder() }.map { discoveryProvider.annotateUpcoming(it) })
        }

        val popularRows = annotatedRows.filter {
            it.id.endsWith("_top") ||
                it.id.endsWith("_tmdb.top") ||
                it.title.startsWith("Popular", ignoreCase = true)
        }
        val topRatedRows = annotatedRows.filter { it.id.endsWith("_imdbRating") }
        val customRows = annotatedRows.filter { it !in popularRows && it !in topRatedRows }

        // Remove unreleased titles from Popular rows so they never masquerade as released titles;
        // keep discovery.comingSoon cleanly driven by high-anticipation Upcoming & Airing Next results.
        val cleanPopularRows = popularRows.mapNotNull { row ->
            val releasedOnly = row.items.filterNot { it.isUnreleased }
            if (releasedOnly.isEmpty()) null else row.copy(items = releasedOnly)
        }
        val mergedComingSoon = discovery.comingSoon

        buildList {
            addAll(cleanPopularRows)
            discovery.recentlyReleasedMovies?.let { add(it) }
            discovery.recentlyReleasedShows?.let { add(it) }
            mergedComingSoon?.let { add(it) }
            addAll(customRows)
            addAll(topRatedRows)
        }.distinctBy { it.id }
    }

    suspend fun loadCatalogItems(
        configs: List<MediaSourceConfig>,
        mediaType: MediaType,
        genre: String? = null,
        skip: Int = 0,
        langTag: String = "en-US",
    ): List<MediaItem> = coroutineScope {
        val upcomingDef = async { runCatching { discoveryProvider.ensureUpcomingIndex() }.getOrNull() }
        val providers = buildProviders(configs, langTag = langTag)
        val rawItems = providers.map { p ->
            async {
                val catId = if (p is StremioAddonProvider) {
                    val m = p.fetchManifest()
                    val tStr = if (mediaType == MediaType.SERIES) "series" else "movie"
                    m?.catalogs?.firstOrNull { it.type == tStr && (it.id == "tmdb.top" || it.id == "top") }?.id
                        ?: m?.catalogs?.firstOrNull { it.type == tStr }?.id
                        ?: "tmdb.top"
                } else {
                    "default"
                }
                runCatching { p.getCatalogPage(catId, mediaType, genre, skip) }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten().distinctBy { "${it.type}:${it.canonicalKey()}" }
        upcomingDef.await()
        rawItems.filterNot { it.isHiddenCatalogPlaceholder() }.map { discoveryProvider.annotateUpcoming(it) }
    }

    suspend fun searchAll(
        configs: List<MediaSourceConfig>,
        query: String,
        mediaType: MediaType? = null,
        langTag: String = "en-US",
        skipBuiltInTmdb: Boolean = false,
    ): List<MediaItem> = coroutineScope {
        val upcomingDef = async {
            kotlinx.coroutines.withTimeoutOrNull(1_200L) {
                runCatching { discoveryProvider.ensureUpcomingIndex() }.getOrNull()
            }
        }
        val effectiveConfigs = if (skipBuiltInTmdb) {
            configs.filterNot {
                it.baseUrl.contains("tmdb.elfhosted.com", ignoreCase = true) ||
                    (LocalProfileStore.isBuiltInCatalogSource(it) && it.baseUrl.contains("tmdb", ignoreCase = true))
            }
        } else {
            configs
        }
        val providers = buildProviders(effectiveConfigs, langTag = langTag)
        val imdbDef = async {
            kotlinx.coroutines.withTimeoutOrNull(1_800L) {
                runCatching { imdbEnricher.searchSuggestions(query, mediaType) }.getOrDefault(emptyList())
            }.orEmpty()
        }
        val providerDefs = providers.map { p ->
            async {
                kotlinx.coroutines.withTimeoutOrNull(1_800L) {
                    runCatching { p.search(query, mediaType) }.getOrDefault(emptyList())
                }.orEmpty()
            }
        }
        val imdbHits = imdbDef.await()
        val providerLists = providerDefs.awaitAll()
        upcomingDef.await()
        rankSearchResults(query = query, imdbHits = imdbHits, providerLists = providerLists)
            .filterNot { it.isHiddenCatalogPlaceholder() }
            .map { discoveryProvider.annotateUpcoming(it) }
    }

    suspend fun enrichItem(
        configs: List<MediaSourceConfig>,
        item: MediaItem,
        langTag: String = "en-US",
    ): MediaItem {
        val key = "$langTag:${item.type}:${item.canonicalKey()}"
        detailCache[key]?.let { return it }
        if (!langTag.startsWith("fr", ignoreCase = true) &&
            item.rating != null && item.overview.isNotBlank() &&
            !item.logoUrl.isNullOrBlank() && !item.trailerYoutubeId.isNullOrBlank()
        ) {
            detailCache[key] = item
            return item
        }
        val detail = loadDetail(configs, item, langTag = langTag)
        val merged = detail.item
        detailCache[key] = merged
        return merged
    }

    suspend fun loadDetail(
        configs: List<MediaSourceConfig>,
        item: MediaItem,
        langTag: String = "en-US",
    ): MediaDetail {
        val providers = buildProviders(configs, langTag = langTag)
        val primary = providers.firstOrNull { it.id == item.sourceId }
        var fetched: MediaDetail? = null
        if (primary != null) {
            fetched = runCatching { primary.getDetail(item) }.getOrNull()
        }
        if (fetched == null) {
            for (p in providers) {
                fetched = runCatching { p.getDetail(item) }.getOrNull()
                if (fetched != null) break
            }
        }
        val enriched = imdbEnricher.enrichDetail(item, fetched, langTag = langTag)
        return enriched.copy(item = discoveryProvider.annotateUpcoming(enriched.item))
    }

    suspend fun loadStreams(
        configs: List<MediaSourceConfig>,
        item: MediaItem,
        season: Int = 0,
        episode: Int = 0,
        relayConfig: IpRelayConfig? = defaultRelay(),
    ): List<StreamSource> = coroutineScope {
        if (item.isHiddenCatalogPlaceholder()) return@coroutineScope emptyList()
        // Resolve IMDb tt-ID automatically for TMDB/Simkl items so Stremio stream addons always match
        val resolvedItem = if (item.imdbId.isNullOrBlank()) {
            runCatching { imdbEnricher.enrichDetail(item).item }.getOrDefault(item)
        } else {
            item
        }
        val providers = buildProviders(configs, relayConfig = relayConfig)
        val combined = providers.map { p ->
            async { runCatching { p.getStreams(resolvedItem, season, episode) }.getOrDefault(emptyList()) }
        }.awaitAll().flatten()
        val tagged = combined.map { s ->
            if (s.isLive) s else s.copy(isTorBox = TorBoxProvider.isTorBoxStream(s))
        }
        val noErrors = tagged.filterNot { TorBoxProvider.isErrorPlaceholderStream(it) }
        val nonDownloadingDirect = noErrors.filter {
            it.isDirectPlayable && !TorBoxProvider.isUncachedOrDownloadingTorBoxStream(it)
        }
        val filtered = if (nonDownloadingDirect.isNotEmpty()) {
            noErrors.filterNot { TorBoxProvider.isUncachedOrDownloadingTorBoxStream(it) }
        } else {
            noErrors.map { s ->
                if (TorBoxProvider.isUncachedOrDownloadingTorBoxStream(s)) s.copy(isCached = false) else s
            }
        }
        val plausible = StreamMetadataParser.filterPlausibleStreams(filtered, resolvedItem)
        val reconciled = StreamMetadataParser.reconcileStealthCamStreams(plausible, resolvedItem)
        val camFiltered = StreamMetadataParser.filterCamRipStreams(reconciled)
        StreamMetadataParser.assignSpaceServerNames(TorBoxProvider.rankStreams(camFiltered))
    }

    suspend fun loadExternalSubtitles(
        configs: List<MediaSourceConfig>,
        item: MediaItem,
        season: Int = 0,
        episode: Int = 0,
    ): List<SubtitleTrackOption> = coroutineScope {
        val resolvedItem = if (item.imdbId.isNullOrBlank()) {
            runCatching { imdbEnricher.enrichDetail(item).item }.getOrDefault(item)
        } else {
            item
        }
        val providers = buildProviders(configs).toMutableList()
        val hasOpenSubs = configs.any { it.enabled && it.baseUrl.contains("opensubtitles", ignoreCase = true) }
        if (!hasOpenSubs) {
            providers.add(
                StremioAddonProvider(
                    id = "builtin_opensubtitles_v3",
                    name = "OpenSubtitles v3",
                    rawBaseUrl = "https://opensubtitles-v3.strem.io",
                    http = http,
                    skipManifestCheck = true,
                ),
            )
        }
        val raw = providers.map { p ->
            async { runCatching { p.getSubtitles(resolvedItem, season, episode) }.getOrDefault(emptyList()) }
        }.awaitAll().flatten()

        SubtitleLanguageFilter.filterAndSortExternalSubtitles(raw)
    }

    companion object {
        private fun normalizeSearchKey(s: String): String =
            s.lowercase().replace(Regex("[^a-z0-9]"), "")

        /**
         * Combines official IMDb global popularity signals (MOVIEmeter/TVmeter rank) with
         * active provider search hits so the most popular matching title always surfaces first.
         */
        internal fun rankSearchResults(
            query: String,
            imdbHits: List<ImdbEnricher.ImdbSearchHit>,
            providerLists: List<List<MediaItem>>,
        ): List<MediaItem> {
            val normQuery = normalizeSearchKey(query)
            if (normQuery.isEmpty()) return emptyList()

            val mergedByKey = LinkedHashMap<String, MediaItem>()
            val imdbRankByKey = HashMap<String, Int>()
            val imdbPosByKey = HashMap<String, Int>()
            val bestProviderPosByKey = HashMap<String, Int>()

            for (hit in imdbHits) {
                val key = "${hit.item.type}:${hit.item.canonicalKey()}"
                mergedByKey[key] = hit.item
                imdbRankByKey[key] = hit.rank
                imdbPosByKey[key] = hit.position
            }

            for (list in providerLists) {
                list.forEachIndexed { idx, item ->
                    val key = "${item.type}:${item.canonicalKey()}"
                    val existing = mergedByKey[key]
                    if (existing == null) {
                        mergedByKey[key] = item
                    } else {
                        // Prefer richer metadata from provider (rating, overview, genres, releaseDate, unreleased status)
                        mergedByKey[key] = existing.copy(
                            posterUrl = existing.posterUrl?.takeIf { it.isNotBlank() } ?: item.posterUrl,
                            backdropUrl = item.backdropUrl?.takeIf { it.isNotBlank() } ?: existing.backdropUrl,
                            logoUrl = item.logoUrl?.takeIf { it.isNotBlank() } ?: existing.logoUrl,
                            overview = item.overview.ifBlank { existing.overview },
                            rating = item.rating?.takeIf { it > 0.0 } ?: existing.rating,
                            year = existing.year ?: item.year,
                            genres = item.genres.ifEmpty { existing.genres },
                            tmdbId = existing.tmdbId ?: item.tmdbId,
                            releaseDate = item.releaseDate ?: existing.releaseDate,
                            isUnreleased = existing.isUnreleased || item.isUnreleased,
                        )
                    }
                    val prevPos = bestProviderPosByKey[key]
                    if (prevPos == null || idx < prevPos) {
                        bestProviderPosByKey[key] = idx
                    }
                }
            }

            return mergedByKey.entries
                .sortedByDescending { (key, item) ->
                    val normTitle = normalizeSearchKey(item.title)
                    var score = when {
                        normTitle == normQuery -> 4200
                        normTitle.startsWith(normQuery) -> 2800
                        normTitle.contains(normQuery) -> 1400
                        else -> 400
                    }

                    val rank = imdbRankByKey[key]
                    if (rank != null && rank < Int.MAX_VALUE) {
                        score += (6000.0 / (1.0 + kotlin.math.ln(rank.toDouble() + 1.0))).toInt()
                        score += when {
                            rank <= 500 -> 2400
                            rank <= 2500 -> 1800
                            rank <= 10_000 -> 1100
                            rank <= 30_000 -> 500
                            else -> 0
                        }
                        val imdbPos = imdbPosByKey[key] ?: 10
                        score += maxOf(0, 800 - imdbPos * 100)
                    }

                    val provPos = bestProviderPosByKey[key]
                    if (provPos != null) {
                        score += maxOf(0, 500 - provPos * 20)
                    }

                    item.rating?.takeIf { it > 0.0 }?.let { r ->
                        score += (r * 45.0).toInt()
                    }

                    if (!item.posterUrl.isNullOrBlank()) {
                        score += 250
                    }

                    score
                }
                .map { it.value }
        }
    }
}
