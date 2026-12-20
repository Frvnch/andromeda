package dev.couchplay.shared.data.sources

import dev.couchplay.shared.data.cloud.SportsAddonDto
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.platform.createPlatformHttpClient
import dev.couchplay.shared.platform.currentTimeMillis
import dev.couchplay.shared.platform.formatEpochDateTime
import dev.couchplay.shared.platform.urlEncode
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Live Sports engine powered by Admin-configured Stremio Add-on(s):
 * - Enforces the strict 8-sport whitelist: Hockey, Basketball, Football (American Football),
 *   Motorsports, MMA & Boxing, Baseball, Tennis, and Soccer (upstream Football -> Soccer).
 * - Filters out all non-sports live streams (news, TV channels, entertainment, misc) and
 *   all replays / VODs / highlights / rebroadcasts.
 * - Queries `/stream/{type}/{id}.json` preserving `behaviorHints.proxyHeaders.request`
 *   (`Referer`, `User-Agent`) for playback & backend stream proxying.
 */
class LiveSportsProvider(
    private val http: HttpClient = createPlatformHttpClient(),
    private val fetchTextOverride: (suspend (String) -> String?)? = null,
    private val probeStreamOverride: (suspend (StreamSource) -> StreamProbeResult)? = null,
) {
    private val json = Json { ignoreUnknownKeys = true }

    data class LiveEventProviderOption(
        val addonId: String,
        val displayName: String,
        val isPrimary: Boolean,
    )

    data class StreamProbeResult(
        val working: Boolean,
        val latencyMs: Long = Long.MAX_VALUE,
    )

    data class SportCategoryPill(
        val id: String,
        val label: String,
        val liveCount: Int,
        val totalCount: Int,
    )

    data class LiveSportsSnapshot(
        val configured: Boolean = false,
        val pills: List<SportCategoryPill> = emptyList(),
        val allEvents: List<MediaItem> = emptyList(),
    ) {
        fun liveNowFor(sportId: String): List<MediaItem> =
            eventsFor(sportId).filter { it.isLiveNow }

        fun upcomingTodayFor(sportId: String): List<MediaItem> =
            eventsFor(sportId).filter { !it.isLiveNow }

        fun eventsFor(sportId: String): List<MediaItem> =
            if (sportId == ALL_SPORTS_ID) allEvents
            else allEvents.filter { it.sportCategory.equals(sportId, ignoreCase = true) }
    }

    private data class AddonEventRef(
        val addonId: String,
        val addonName: String,
        val addonBaseUrl: String,
        val stremioType: String,
        val stremioId: String,
    )

    private data class FetchedEvent(
        val item: MediaItem,
        val ref: AddonEventRef,
    )

    private data class CachedRawStreams(
        val fetchedAtMs: Long,
        val streams: List<StreamSource>,
    )

    private var eventRefCache: Map<String, List<AddonEventRef>> = emptyMap()
    private val rawStreamsMutex = Mutex()
    private val rawStreamsCache = HashMap<String, CachedRawStreams>()
    private val catalogFetchGate = Semaphore(8)

    suspend fun loadSportsSnapshot(addons: List<SportsAddonDto>): LiveSportsSnapshot =
        withContext(Dispatchers.Default) {
            val active = addons.filter { it.enabled && it.manifestUrl.isNotBlank() }
            if (active.isEmpty()) {
                return@withContext LiveSportsSnapshot(configured = false)
            }

            // Preserve configured addon order (first addon = primary, subsequent addons = backup)
            val fetchedEvents = coroutineScope {
                active.map { addon ->
                    async {
                        runCatching { fetchAddonEvents(addon) }.getOrDefault(emptyList())
                    }
                }.awaitAll().flatten()
            }

            val merged = mergeMatchedEvents(fetchedEvents)
            eventRefCache = merged.associate { it.item.id to it.refs }
            val deduped = merged.map { it.item }

            if (deduped.isEmpty()) {
                return@withContext LiveSportsSnapshot(configured = true, pills = emptyList(), allEvents = emptyList())
            }

            val groupedBySport = LinkedHashMap<String, MutableList<MediaItem>>()
            for (ev in deduped) {
                val sport = ev.sportCategory?.takeIf { it in ALLOWED_SPORTS_SET } ?: continue
                groupedBySport.getOrPut(sport) { ArrayList() }.add(ev)
            }

            val orderedSports = buildList {
                // Strictly emit ONLY the 8 whitelisted sports in canonical order
                for (canonical in CANONICAL_SPORTS) {
                    val list = groupedBySport[canonical].orEmpty()
                    if (list.isNotEmpty()) {
                        add(
                            SportCategoryPill(
                                id = canonical,
                                label = canonical,
                                liveCount = list.count { it.isLiveNow },
                                totalCount = list.size,
                            ),
                        )
                    }
                }
            }

            LiveSportsSnapshot(
                configured = true,
                pills = orderedSports,
                allEvents = deduped.filter { it.sportCategory in ALLOWED_SPORTS_SET },
            )
        }

    fun getProvidersForEvent(event: MediaItem): List<LiveEventProviderOption> {
        val refs = eventRefCache[event.id].orEmpty()
        if (refs.isEmpty()) return emptyList()
        val seen = HashSet<String>()
        val out = ArrayList<LiveEventProviderOption>()
        for (ref in refs) {
            if (!seen.add(ref.addonId)) continue
            out.add(
                LiveEventProviderOption(
                    addonId = ref.addonId,
                    displayName = shortProviderLabel(ref.addonName),
                    isPrimary = out.isEmpty(),
                ),
            )
        }
        return out
    }

    /**
     * Fetches, EN/FR-filters, and optionally live-probes & condenses streams for a SINGLE provider
     * (identified by [addonId]) on [event].
     */
    suspend fun loadStreamsForEventProvider(
        event: MediaItem,
        addonId: String,
        preferredLanguage: String = "en",
        probeHealth: Boolean = true,
        maxCondensed: Int = MAX_CONDENSED_STREAMS_PER_PROVIDER,
    ): List<StreamSource> = withContext(Dispatchers.Default) {
        val refs = eventRefCache[event.id].orEmpty().filter { it.addonId == addonId }
        if (refs.isEmpty()) return@withContext emptyList()

        val rawList = coroutineScope {
            refs.map { ref ->
                async {
                    fetchRawEnFrStreamsForRef(ref)
                }
            }.awaitAll().flatten()
        }

        val uniqueEnFr = rawList.distinctBy { it.url }
        if (uniqueEnFr.isEmpty()) return@withContext emptyList()

        // Pre-rank and cap how many candidates we probe so health checks stay fast (< 3s)
        val preRanked = uniqueEnFr
            .mapIndexed { idx, s -> StreamMetadataParser.enrichLiveSportStream(s, idx) }
            .sortedWith(liveStreamRankComparator(preferredLanguage))
        val toProbe = preRanked.take(MAX_PROBE_CANDIDATES_PER_PROVIDER)

        val workingWithLatency: List<Pair<StreamSource, Long>> = if (probeHealth) {
            val gate = Semaphore(6)
            coroutineScope {
                toProbe.map { st ->
                    async {
                        gate.withPermit {
                            val res = probeLiveStream(st)
                            if (res.working) st to res.latencyMs else null
                        }
                    }
                }.awaitAll().filterNotNull()
            }
        } else {
            toProbe.mapIndexed { idx, st -> st to idx.toLong() }
        }

        val condensed = condenseLiveStreams(
            candidates = workingWithLatency,
            preferredLanguage = preferredLanguage,
            maxStreams = maxCondensed,
        )
        // Re-number cleanly 1..N after filtering and condensing
        condensed.mapIndexed { idx, st ->
            StreamMetadataParser.enrichLiveSportStream(st, idx)
        }
    }

    suspend fun loadStreamsForEvent(
        event: MediaItem,
        preferredLanguage: String = "en",
        probeHealth: Boolean = false,
    ): List<StreamSource> = withContext(Dispatchers.Default) {
        val providers = getProvidersForEvent(event)
        if (providers.isEmpty()) return@withContext emptyList()

        val perProvider = coroutineScope {
            providers.map { prov ->
                async {
                    loadStreamsForEventProvider(
                        event = event,
                        addonId = prov.addonId,
                        preferredLanguage = preferredLanguage,
                        probeHealth = probeHealth,
                    )
                }
            }.awaitAll()
        }
        val seenUrls = HashSet<String>()
        perProvider.flatten().filter { seenUrls.add(it.url) }
    }

    suspend fun probeLiveStream(stream: StreamSource): StreamProbeResult {
        probeStreamOverride?.let { return runCatching { it(stream) }.getOrDefault(StreamProbeResult(false)) }
        val startMs = currentTimeMillis()
        val ok = withTimeoutOrNull(3_500L) {
            try {
                val resp = http.get(stream.url) {
                    header("User-Agent", stream.headers["User-Agent"] ?: stream.headers["user-agent"] ?: "Andromeda/2.0")
                    stream.headers.forEach { (k, v) ->
                        if (!k.equals("User-Agent", ignoreCase = true) && v.isNotBlank()) {
                            header(k, v)
                        }
                    }
                    if (!stream.isHls && !stream.url.contains(".m3u8", ignoreCase = true)) {
                        header(HttpHeaders.Range, "bytes=0-1023")
                    }
                }
                if (!resp.status.isSuccess()) return@withTimeoutOrNull false
                val contentType = resp.headers[HttpHeaders.ContentType]?.lowercase().orEmpty()
                if (contentType.contains("text/html")) return@withTimeoutOrNull false

                val isHlsPlaylist = stream.isHls ||
                    stream.url.contains(".m3u8", ignoreCase = true) ||
                    contentType.contains("mpegurl")
                if (!isHlsPlaylist) {
                    return@withTimeoutOrNull true
                }

                val playlist = runCatching { resp.bodyAsText() }.getOrDefault("")
                if (!playlist.contains("#EXTM3U", ignoreCase = true)) return@withTimeoutOrNull false
                val firstEntry = playlist.lineSequence()
                    .map { it.trim() }
                    .firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
                    ?: return@withTimeoutOrNull false

                // Verify the first media segment / variant URL actually returns 2xx (catches 403/404 upstream segments)
                val resolvedNext = resolveRelativeUrl(stream.url, firstEntry) ?: return@withTimeoutOrNull true
                val segResp = withTimeoutOrNull(2_500L) {
                    http.get(resolvedNext) {
                        header("User-Agent", stream.headers["User-Agent"] ?: stream.headers["user-agent"] ?: "Andromeda/2.0")
                        stream.headers.forEach { (k, v) ->
                            if (!k.equals("User-Agent", ignoreCase = true) && v.isNotBlank()) {
                                header(k, v)
                            }
                        }
                        if (!resolvedNext.contains(".m3u8", ignoreCase = true)) {
                            header(HttpHeaders.Range, "bytes=0-1023")
                        }
                    }
                } ?: return@withTimeoutOrNull false
                if (!segResp.status.isSuccess()) return@withTimeoutOrNull false
                val segCt = segResp.headers[HttpHeaders.ContentType]?.lowercase().orEmpty()
                !segCt.contains("text/html")
            } catch (_: Throwable) {
                false
            }
        } ?: false
        val elapsed = (currentTimeMillis() - startMs).coerceAtLeast(1L)
        return StreamProbeResult(working = ok, latencyMs = if (ok) elapsed else Long.MAX_VALUE)
    }

    suspend fun searchEvents(addons: List<SportsAddonDto>, query: String): List<MediaItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty() || addons.none { it.enabled }) return emptyList()
        val snap = loadSportsSnapshot(addons)
        return snap.allEvents.filter { ev ->
            ev.title.lowercase().contains(q) ||
                ev.overview.lowercase().contains(q) ||
                (ev.sportCategory?.lowercase()?.contains(q) == true)
        }
    }

    private suspend fun fetchRawEnFrStreamsForRef(ref: AddonEventRef): List<StreamSource> {
        val cacheKey = "${ref.addonId}::${ref.stremioType}::${ref.stremioId}"
        val now = currentTimeMillis()
        rawStreamsMutex.withLock {
            rawStreamsCache[cacheKey]?.takeIf { (now - it.fetchedAtMs) < RAW_STREAMS_CACHE_TTL_MS }?.let {
                return it.streams
            }
        }
        val url = "${ref.addonBaseUrl}/stream/${urlEncode(ref.stremioType)}/${urlEncode(ref.stremioId)}.json"
        val body = withTimeoutOrNull(6_500L) { getText(url) } ?: return emptyList()
        val parsed = parseStreamsJson(body, ref.addonId, shortProviderLabel(ref.addonName))
            .distinctBy { it.url }
            .filter { isEnglishOrFrenchLiveStream(it.title, it.description) }
        // Only cache non-empty results so transient empty / rate-limit responses are never sticky
        if (parsed.isNotEmpty()) {
            rawStreamsMutex.withLock {
                rawStreamsCache[cacheKey] = CachedRawStreams(fetchedAtMs = now, streams = parsed)
            }
        }
        return parsed
    }

    private suspend fun fetchAddonEvents(addon: SportsAddonDto): List<FetchedEvent> {
        val baseUrl = StremioAddonProvider.normalizeAddonBaseUrl(addon.manifestUrl)
        val manifestBody = getText("$baseUrl/manifest.json") ?: return emptyList()
        val manifestObj = runCatching { json.parseToJsonElement(manifestBody).jsonObject }.getOrNull()
            ?: return emptyList()
        val manifestName = manifestObj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val addonDisplayName = cleanAddonDisplayName(addon.name.ifBlank { manifestName })
            .ifBlank { "Live Sports" }
        val catalogs = manifestObj["catalogs"]?.jsonArray ?: return emptyList()

        // Filter out non-sports / replay catalogs BEFORE applying the cap so addons with many
        // replay catalogs (e.g. Nuvio) never drop Hockey, Football, MMA, etc.
        val relevantCatalogs = catalogs.mapNotNull { catEl ->
            val cat = runCatching { catEl.jsonObject }.getOrNull() ?: return@mapNotNull null
            val cType = cat["type"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val cId = cat["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val cName = cat["name"]?.jsonPrimitive?.contentOrNull ?: cId
            if (isNonSportsOrReplayCatalog("$cId $cName $cType")) return@mapNotNull null
            val isAllowedSportOrGeneric =
                normalizeSportNameOrNull("$cId $cName") != null ||
                    isGenericSportsBucket(cName) ||
                    isGenericSportsBucket(cId.substringAfterLast('_'))
            if (!isAllowedSportOrGeneric && catalogs.size > 4) return@mapNotNull null
            Triple(cat, cType, cId to cName)
        }.take(20)

        return coroutineScope {
            relevantCatalogs.map { (cat, cType, idAndName) ->
                val (cId, cName) = idAndName
                async {
                    val genres = ArrayList<String>()
                    cat["extra"]?.jsonArray?.forEach { ex ->
                        val exObj = ex.jsonObject
                        if (exObj["name"]?.jsonPrimitive?.contentOrNull == "genre") {
                            exObj["options"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }?.let {
                                genres.addAll(it)
                            }
                        }
                    }

                    if (genres.isNotEmpty() && genres.size <= 16) {
                        val relevantGenres = genres.filter { g ->
                            !isNonSportsOrReplayCatalog(g) &&
                                (normalizeSportNameOrNull(g) != null || isGenericSportsBucket(g))
                        }
                        if (relevantGenres.isNotEmpty()) {
                            coroutineScope {
                                relevantGenres.map { g ->
                                    async {
                                        val catUrl = "$baseUrl/catalog/${urlEncode(cType)}/${urlEncode(cId)}/genre=${urlEncode(g)}.json"
                                        val body = getText(catUrl) ?: return@async emptyList()
                                        parseSportsMetas(body, addon.id, addonDisplayName, baseUrl, cType, catalogHint = g)
                                    }
                                }.awaitAll().flatten()
                            }
                        } else {
                            emptyList()
                        }
                    } else {
                        val catUrl = "$baseUrl/catalog/${urlEncode(cType)}/${urlEncode(cId)}.json"
                        val body = getText(catUrl) ?: return@async emptyList()
                        parseSportsMetas(body, addon.id, addonDisplayName, baseUrl, cType, catalogHint = cName)
                    }
                }
            }.awaitAll().flatten()
        }
    }

    private fun parseSportsMetas(
        body: String,
        addonId: String,
        addonName: String,
        baseUrl: String,
        stremioType: String,
        catalogHint: String,
    ): List<FetchedEvent> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val metas = root["metas"]?.jsonArray ?: return emptyList()
        val nowMs = currentTimeMillis()

        return metas.mapNotNull { el ->
            val m = el.jsonObject
            val rawId = m["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = m["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val desc = m["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val releaseInfo = m["releaseInfo"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val poster = m["poster"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
            val bg = m["background"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
            val genres = m["genres"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()

            // Strictly filter out replays, highlights, VODs, and 24/7 or non-sports TV/news/entertainment channels
            if (isReplayOrVodMeta(m, name, desc, releaseInfo, genres, rawId, catalogHint)) {
                return@mapNotNull null
            }
            if (isNonSportsChannel(name, desc, genres, catalogHint, releaseInfo, rawId)) {
                return@mapNotNull null
            }

            val sport = resolveAllowedSport(
                genres = genres,
                catalogHint = catalogHint,
                title = name,
                description = desc,
            ) ?: return@mapNotNull null

            // Enforce Major North American Pro Leagues + Major Soccer + International/Countries/Olympics
            // (drops foreign minor hockey/basketball like Liiga/KHL/Serie A2, college/G-League/PWHL,
            // obscure soccer leagues, and non-match studio shows like NHL On The Fly / NFL Network).
            if (!isAllowedMajorLeagueOrInternationalEvent(
                    sport = sport,
                    title = name,
                    description = desc,
                    genres = genres,
                    catalogHint = catalogHint,
                )
            ) {
                return@mapNotNull null
            }

            val detectedLeague = detectCanonicalLeagueLabel(
                sport = sport,
                title = name,
                description = desc,
                genres = genres,
            )

            val startEpoch = parseStartEpochMs(m, releaseInfo, desc)
            // Drop finished / stale events that started more than 4 hours ago unless explicitly marked LIVE
            val explicitlyLive = Regex("\\b(LIVE|IN PROGRESS|NOW PLAYING|ON AIR)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn("$name $releaseInfo") || name.contains("🔴")
            if (startEpoch != null && !explicitlyLive && (nowMs - startEpoch) > 4L * 60L * 60L * 1000L) {
                return@mapNotNull null
            }

            val isLiveNow = detectLiveStatus(name, desc, releaseInfo, startEpoch, nowMs)
            val cleanTitle = cleanEventTitle(name)
            val startLabel = startEpoch?.let { formatEpochDateTime(it) }
                ?: releaseInfo.takeIf { it.isNotBlank() }

            val itemId = "sports::$addonId::$stremioType::$rawId"
            val ref = AddonEventRef(
                addonId = addonId,
                addonName = addonName,
                addonBaseUrl = baseUrl,
                stremioType = stremioType,
                stremioId = rawId,
            )

            FetchedEvent(
                item = MediaItem(
                    id = itemId,
                    sourceId = addonId,
                    type = MediaType.MOVIE,
                    title = cleanTitle,
                    posterUrl = poster ?: bg,
                    backdropUrl = bg ?: poster,
                    overview = desc,
                    genres = listOfNotNull(sport, detectedLeague).distinct(),
                    isLiveEvent = true,
                    isLiveNow = isLiveNow,
                    sportCategory = sport,
                    startTimeEpochMs = startEpoch,
                    startTimeLabel = startLabel,
                    badgeLabel = if (isLiveNow) "LIVE" else startLabel,
                ),
                ref = ref,
            )
        }
    }

    private data class MergedEvent(
        val item: MediaItem,
        val refs: List<AddonEventRef>,
    )

    private fun mergeMatchedEvents(fetched: List<FetchedEvent>): List<MergedEvent> {
        if (fetched.isEmpty()) return emptyList()

        data class EventBucket(
            val sport: String,
            val events: MutableList<FetchedEvent>,
            val matchSignature: EventMatchSignature,
        )

        val bucketsBySport = LinkedHashMap<String, MutableList<EventBucket>>()
        val orderedBuckets = ArrayList<EventBucket>()

        for (ev in fetched) {
            val sport = ev.item.sportCategory ?: continue
            val sig = buildEventMatchSignature(sport, ev.item.title)
            val sportBuckets = bucketsBySport.getOrPut(sport) { ArrayList() }
            val existing = sportBuckets.firstOrNull { signaturesMatch(it.matchSignature, sig) }
            if (existing != null) {
                existing.events.add(ev)
            } else {
                val bucket = EventBucket(sport = sport, events = mutableListOf(ev), matchSignature = sig)
                sportBuckets.add(bucket)
                orderedBuckets.add(bucket)
            }
        }

        return orderedBuckets.map { bucket ->
            val group = bucket.events
            val primary = group.first().item
            val isLiveNow = group.any { it.item.isLiveNow }
            val startEpoch = primary.startTimeEpochMs ?: group.mapNotNull { it.item.startTimeEpochMs }.minOrNull()
            val startLabel = primary.startTimeLabel ?: group.firstNotNullOfOrNull { it.item.startTimeLabel }
            // Prefer Sports Streams broadcast thumbnails (cdn.highfly.to) by default over auto-generated posters
            val preferredArtSource = group.firstOrNull {
                isPreferredThumbnailSource(it.ref.addonName, it.item.backdropUrl, it.item.posterUrl)
            }?.item
            val bestBackdrop = preferredArtSource?.backdropUrl
                ?: preferredArtSource?.posterUrl
                ?: primary.backdropUrl
                ?: group.firstNotNullOfOrNull { it.item.backdropUrl }
                ?: primary.posterUrl
                ?: group.firstNotNullOfOrNull { it.item.posterUrl }
            val bestPoster = preferredArtSource?.posterUrl
                ?: preferredArtSource?.backdropUrl
                ?: primary.posterUrl
                ?: group.firstNotNullOfOrNull { it.item.posterUrl }
                ?: bestBackdrop
            val bestOverview = primary.overview.ifBlank { group.firstOrNull { it.item.overview.isNotBlank() }?.item?.overview.orEmpty() }
            val bestGenres = group.flatMap { it.item.genres }.distinct().ifEmpty { primary.genres }

            // Deduplicate addon refs while keeping primary addon first and capping at 2 refs per addon
            val seenRefKeys = HashSet<String>()
            val perAddonCount = HashMap<String, Int>()
            val refs = ArrayList<AddonEventRef>()
            for (fe in group) {
                val r = fe.ref
                val rk = "${r.addonId}::${r.stremioType}::${r.stremioId}"
                if (!seenRefKeys.add(rk)) continue
                val count = perAddonCount[r.addonId] ?: 0
                if (count >= 2) continue
                perAddonCount[r.addonId] = count + 1
                refs.add(r)
            }

            MergedEvent(
                item = primary.copy(
                    posterUrl = bestPoster,
                    backdropUrl = bestBackdrop,
                    overview = bestOverview,
                    genres = bestGenres,
                    isLiveNow = isLiveNow,
                    startTimeEpochMs = startEpoch,
                    startTimeLabel = startLabel,
                    badgeLabel = if (isLiveNow) "LIVE" else startLabel,
                ),
                refs = refs,
            )
        }
    }

    private fun parseStreamsJson(body: String, addonId: String, addonName: String): List<StreamSource> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val arr = root["streams"]?.jsonArray ?: return emptyList()
        val out = ArrayList<StreamSource>()
        arr.forEachIndexed { idx, el ->
            val s = el.jsonObject
            val streamUrl = s["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
                ?: return@forEachIndexed
            val sName = s["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val sTitle = s["title"]?.jsonPrimitive?.contentOrNull
                ?: s["description"]?.jsonPrimitive?.contentOrNull
                ?: ""

            if (isPlaceholderOrConfigureStream(streamUrl, sName, sTitle)) {
                return@forEachIndexed
            }

            // Extract behaviorHints.proxyHeaders.request (Referer, User-Agent, etc.)
            val headers = LinkedHashMap<String, String>()
            val proxyHeadersObj = s["behaviorHints"]?.jsonObject
                ?.get("proxyHeaders")?.jsonObject
                ?.get("request")?.jsonObject
            proxyHeadersObj?.forEach { (hk, hv) ->
                hv.jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() }?.let { headers[hk] = it }
            }

            val rawSource = StreamSource(
                id = "live_${addonId}_$idx",
                providerId = addonId,
                providerName = addonName.ifBlank { "Live Sports" },
                title = sName.ifBlank { "Stream ${idx + 1}" },
                description = sTitle,
                url = streamUrl,
                headers = headers,
                isHls = streamUrl.contains(".m3u8", ignoreCase = true),
                isLive = true,
                isDirectPlayable = true,
            )
            if (!isReplayText("$sName $sTitle")) {
                out.add(rawSource)
            }
        }
        return out
    }

    private fun parseStartEpochMs(meta: JsonObject, releaseInfo: String = "", desc: String = ""): Long? {
        val ts = meta["timestamp"]?.jsonPrimitive?.longOrNull
            ?: meta["startTime"]?.jsonPrimitive?.longOrNull
        if (ts != null && ts > 0L) {
            return if (ts < 10_000_000_000L) ts * 1000L else ts
        }
        return parseUtcDateTimeStringToEpochMs(releaseInfo)
            ?: parseUtcDateTimeStringToEpochMs(desc)
    }

    private fun detectLiveStatus(
        title: String,
        desc: String,
        releaseInfo: String,
        startEpochMs: Long?,
        nowMs: Long,
    ): Boolean {
        val headerText = "$title $releaseInfo"
        if (Regex("\\b(LIVE|LIVE NOW|IN PROGRESS|NOW PLAYING|ON AIR)\\b", RegexOption.IGNORE_CASE).containsMatchIn(headerText) ||
            title.contains("🔴")
        ) {
            return true
        }
        if (startEpochMs != null) {
            // Started within the last 3.5 hours and not in the future (allow 10m pre-game buffer)
            val preGameMs = 10L * 60L * 1000L
            return startEpochMs <= (nowMs + preGameMs) && (nowMs - startEpochMs) <= 210L * 60L * 1000L
        }
        val text = "$title $desc $releaseInfo"
        if (Regex("\\b(LIVE NOW|IN PROGRESS|ON AIR)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
            return true
        }
        // Any event carrying a scheduled time/date string without LIVE is upcoming, not live
        if (Regex("""\b\d{1,2}:\d{2}\b|\bUTC\b|\bEST\b|\bEDT\b|\bPST\b|\bGMT\b""", RegexOption.IGNORE_CASE).containsMatchIn(releaseInfo)) {
            return false
        }
        return !Regex("\\b(UPCOMING|SCHEDULED|STARTS AT|TOMORROW)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
    }

    private suspend fun getText(url: String): String? {
        fetchTextOverride?.let { return runCatching { it(url) }.getOrNull() }
        return catalogFetchGate.withPermit {
            for (attempt in 0..1) {
                val body = try {
                    withTimeoutOrNull(7_000L) {
                        val resp = http.get(url) {
                            header("Accept", "application/json")
                            header("User-Agent", "Andromeda/2.0")
                        }
                        if (resp.status.isSuccess()) resp.bodyAsText() else null
                    }
                } catch (_: Throwable) {
                    null
                }
                if (body != null) return@withPermit body
                if (attempt == 0) delay(250L)
            }
            null
        }
    }

    internal data class EventMatchSignature(
        val sport: String,
        val normalizedFull: String,
        val sides: Pair<Set<String>, Set<String>>?,
    )

    companion object {
        const val ALL_SPORTS_ID = "all"
        const val MAX_PROBE_CANDIDATES_PER_PROVIDER = 12
        const val MAX_CONDENSED_STREAMS_PER_PROVIDER = 6
        private const val RAW_STREAMS_CACHE_TTL_MS = 45_000L

        private val UTC_DISPLAY_DATE_REGEX = Regex(
            """\b(\d{1,2})\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+(\d{4})(?:\s*[·•,\-–—]\s*|\s+)(\d{1,2}):(\d{2})\s*UTC\b""",
            RegexOption.IGNORE_CASE,
        )

        private val ISO_UTC_DATE_REGEX = Regex(
            """\b(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})(?::(\d{2}))?Z?\b""",
        )

        private fun monthNameToNumber(short: String): Int? = when (short.lowercase().take(3)) {
            "jan" -> 1
            "feb" -> 2
            "mar" -> 3
            "apr" -> 4
            "may" -> 5
            "jun" -> 6
            "jul" -> 7
            "aug" -> 8
            "sep" -> 9
            "oct" -> 10
            "nov" -> 11
            "dec" -> 12
            else -> null
        }

        private fun utcYmdHmToEpochMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long? {
            if (year < 1970 || month !in 1..12 || day !in 1..31 || hour !in 0..23 || minute !in 0..59) return null
            // Howard Hinnant civil-from-days inverse algorithm (exact proleptic Gregorian UTC days since 1970-01-01)
            val y = year - if (month <= 2) 1 else 0
            val era = if (y >= 0) y / 400 else (y - 399) / 400
            val yoe = y - era * 400
            val mPrime = month + if (month > 2) -3 else 9
            val doy = (153 * mPrime + 2) / 5 + day - 1
            val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
            val daysSinceEpoch = era * 146_097L + doe - 719_468L
            return ((daysSinceEpoch * 86_400L) + hour * 3_600L + minute * 60L) * 1000L
        }

        internal fun parseUtcDateTimeStringToEpochMs(raw: String): Long? {
            if (raw.isBlank()) return null
            UTC_DISPLAY_DATE_REGEX.find(raw)?.let { m ->
                val day = m.groupValues[1].toIntOrNull() ?: return@let
                val month = monthNameToNumber(m.groupValues[2]) ?: return@let
                val year = m.groupValues[3].toIntOrNull() ?: return@let
                val hour = m.groupValues[4].toIntOrNull() ?: return@let
                val minute = m.groupValues[5].toIntOrNull() ?: return@let
                return utcYmdHmToEpochMs(year, month, day, hour, minute)
            }
            ISO_UTC_DATE_REGEX.find(raw)?.let { m ->
                val year = m.groupValues[1].toIntOrNull() ?: return@let
                val month = m.groupValues[2].toIntOrNull() ?: return@let
                val day = m.groupValues[3].toIntOrNull() ?: return@let
                val hour = m.groupValues[4].toIntOrNull() ?: return@let
                val minute = m.groupValues[5].toIntOrNull() ?: return@let
                return utcYmdHmToEpochMs(year, month, day, hour, minute)
            }
            return null
        }

        internal fun isPreferredThumbnailSource(
            addonName: String,
            backdropUrl: String?,
            posterUrl: String?,
        ): Boolean {
            val hasArt = !backdropUrl.isNullOrBlank() || !posterUrl.isNullOrBlank()
            if (!hasArt) return false
            if (addonName.contains("sports stream", ignoreCase = true)) return true
            val urls = "${backdropUrl.orEmpty()} ${posterUrl.orEmpty()}".lowercase()
            return urls.contains("highfly.to")
        }

        val CANONICAL_SPORTS = listOf(
            "Hockey",
            "Basketball",
            "Football",
            "Motorsports",
            "MMA & Boxing",
            "Baseball",
            "Tennis",
            "Soccer",
        )

        val ALLOWED_SPORTS_SET: Set<String> = CANONICAL_SPORTS.toSet()

        private val EXPLICIT_EN_FR_LANGUAGE_REGEX = Regex(
            """\b(english|french|fran[cç]ais|vfq|qu[eé]bec|tva\s*sports?|rds\d?)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val NON_EN_FR_LANGUAGE_REGEX = Regex(
            """\b(spanish|espa[nñ]ol|latino|castellano|portuguese|portugu[eê]s|german|deutsch|italian|italiano|dutch|nederlands|arabic|polish|polski|turkish|t[uü]rk[cç]e|russian|greek|swedish|norwegian|danish|finnish|romanian|hungarian|czech|slovak|croatian|serbian|bulgarian|ukrainian|japanese|korean|chinese|mandarin|hindi|vietnamese|thai|indonesian|hebrew|persian|farsi)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val NON_EN_FR_REGION_TAG_REGEX = Regex(
            """(?:^|[\s·|\[(])(ES|MX|PT|BR|DE|AT|IT|NL|PL|TR|RU|GR|SE|NO|DK|FI|RO|HU|CZ|SK|HR|RS|BG|UA|JP|KR|CN|HI|IN|AR|CL|CO|PE|UY|EC|VE|BO|PY|LATAM|ESP|DEU|GER|ITA|NLD|POL|TUR|RUS|GRE|SWE|NOR|DEN|BRA|POR|ARA|SPA)(?:\s*[:|\]•·\-]|\s+(?:DAZN|SKY|BEIN|MOVISTAR|ZIGGO|CANAL|SPORT|TUDN|PREMIERE|VIASAT|VIAP?LAY|ELEVEN|NOVA|COSMOTE|DIGI|MATCH|SETANTA|ESPN))""",
        )

        private val NON_EN_FR_FLAGS = listOf(
            "🇪🇸", "🇲🇽", "🇵🇹", "🇧🇷", "🇩🇪", "🇦🇹", "🇮🇹", "🇳🇱", "🇵🇱", "🇹🇷",
            "🇷🇺", "🇬🇷", "🇸🇪", "🇳🇴", "🇩🇰", "🇫🇮", "🇷🇴", "🇭🇺", "🇨🇿", "🇸🇰",
            "🇭🇷", "🇷🇸", "🇧🇬", "🇺🇦", "🇯🇵", "🇰🇷", "🇨🇳", "🇮🇳", "🇦🇷", "🇨🇱",
            "🇨🇴", "🇵🇪", "🇸🇦", "🇦🇪", "🇪🇬", "🇮🇱", "🇻🇳", "🇹🇭", "🇮🇩",
        )

        fun shortProviderLabel(raw: String): String {
            val cleaned = cleanAddonDisplayName(raw)
            if (cleaned.isBlank()) return "Live Sports"
            return when {
                cleaned.contains("nuvio", ignoreCase = true) -> "Nuvio"
                cleaned.contains("sports stream", ignoreCase = true) -> "Sports Streams"
                else -> cleaned
            }
        }

        /**
         * Strictly keeps English and French live sports streams and filters out foreign-language
         * broadcasts (Spanish, German, Italian, Portuguese, Arabic, Polish, Turkish, Dutch, etc.).
         */
        fun isEnglishOrFrenchLiveStream(name: String, description: String): Boolean {
            val combined = "$name $description"
            val upper = combined.uppercase()
            val hasExplicitEnFr = EXPLICIT_EN_FR_LANGUAGE_REGEX.containsMatchIn(combined)
            if (NON_EN_FR_LANGUAGE_REGEX.containsMatchIn(combined) && !hasExplicitEnFr) {
                return false
            }
            val hasForeignFlag = NON_EN_FR_FLAGS.any { combined.contains(it) }
            if (hasForeignFlag && !hasExplicitEnFr) {
                return false
            }
            if (NON_EN_FR_REGION_TAG_REGEX.containsMatchIn(upper) && !hasExplicitEnFr) {
                return false
            }
            return true
        }

        private fun qualityRank(qualityTag: String): Int = when (StreamMetadataParser.normalizeQuality(qualityTag)) {
            "4K" -> 0
            "1080p" -> 1
            "720p" -> 2
            "HD" -> 3
            "480p" -> 4
            "360p" -> 5
            else -> 3
        }

        private fun fpsRank(fpsTag: String): Int = when {
            fpsTag.contains("60") -> 0
            fpsTag.contains("50") -> 1
            fpsTag.contains("30") -> 2
            else -> 2
        }

        internal fun liveStreamRankComparator(preferredLanguage: String): Comparator<StreamSource> =
            compareBy<StreamSource>(
                { StreamMetadataParser.languagePreferenceRank(it, preferredLanguage) },
                { qualityRank(it.qualityTag) },
                { fpsRank(it.fpsTag) },
            )

        internal fun condenseLiveStreams(
            candidates: List<Pair<StreamSource, Long>>,
            preferredLanguage: String,
            maxStreams: Int = MAX_CONDENSED_STREAMS_PER_PROVIDER,
        ): List<StreamSource> {
            if (candidates.isEmpty()) return emptyList()
            val sorted = candidates.sortedWith(
                compareBy<Pair<StreamSource, Long>>(
                    { StreamMetadataParser.languagePreferenceRank(it.first, preferredLanguage) },
                    { qualityRank(it.first.qualityTag) },
                    { fpsRank(it.first.fpsTag) },
                    { it.second },
                ),
            )
            // Keep distinct URLs, and avoid piling up redundant identical quality/language/host duplicates
            val seenUrls = HashSet<String>()
            val bucketCounts = HashMap<String, Int>()
            val out = ArrayList<StreamSource>()
            for ((stream, _) in sorted) {
                if (!seenUrls.add(stream.url)) continue
                val hostKey = stream.url.substringAfter("://", "").substringBefore('/').lowercase()
                val dedupeBucket = "${stream.providerId}|${stream.audioLanguage}|${stream.qualityTag}|$hostKey"
                val count = bucketCounts[dedupeBucket] ?: 0
                if (count >= 2) continue
                bucketCounts[dedupeBucket] = count + 1
                out.add(stream)
                if (out.size >= maxStreams) break
            }
            return out
        }

        internal fun resolveRelativeUrl(baseUrl: String, relative: String): String? {
            val clean = relative.trim()
            if (clean.isEmpty()) return null
            if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
                return clean
            }
            val schemeEnd = baseUrl.indexOf("://")
            if (schemeEnd < 0) return null
            val pathStart = baseUrl.indexOf('/', schemeEnd + 3)
            val origin = if (pathStart >= 0) baseUrl.substring(0, pathStart) else baseUrl
            if (clean.startsWith("//")) {
                val scheme = baseUrl.substring(0, schemeEnd)
                return "$scheme:$clean"
            }
            if (clean.startsWith("/")) {
                return "$origin$clean"
            }
            val cleanBase = baseUrl.substringBefore('?').substringBefore('#')
            val lastSlash = cleanBase.lastIndexOf('/')
            val baseDir = if (lastSlash > schemeEnd + 2) cleanBase.substring(0, lastSlash + 1) else "$origin/"
            return "$baseDir$clean"
        }

        private val REPLAY_VOD_REGEX = Regex(
            """\b(replays?|re-?runs?|rebroadcasts?|full\s+(match|game|event|fight|race)\s+replay|(match|game|event|fight|race)\s+replay|highlights?|extended\s+highlights|condensed\s+(game|match)|vod|on[\s-]?demand|archived?|recaps?|encore|classic\s+(match|game|fight|race))\b""",
            RegexOption.IGNORE_CASE,
        )

        private val NON_SPORTS_CATALOG_REGEX = Regex(
            """\b(news|tv\s*channels?|live\s*tv|entertainment|movies?|cinema|series|shows?|kids?|music|documentary|lifestyle|drama|comedy|variety|radio|replays?|vod|highlights?|24/7|other|misc|miscellaneous|politics|weather|business)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val NON_SPORTS_CHANNEL_REGEX = Regex(
            """\b(cnn|bbc\s*news|fox\s*news|msnbc|sky\s*news|cnbc|bloomberg|al\s*jazeera|euronews|france\s*24|lci|bfm\s*tv|tva\s*nouvelles|rdi|hbo|showtime|netflix|disney\s*channel|cartoon\s*network|nickelodeon|mtv|vh1|discovery\s*channel|history\s*channel|national\s*geographic|tlc|bravo|amc|syfy|lifetime|hallmark|24/7\s*channel)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val AMERICAN_FOOTBALL_SIGNAL_REGEX = Regex(
            """\b(american[\s_-]*football|nfl|ncaaf|ncaa\s*football|college\s*football|cfb|cfl|ufl|xfl|super\s*bowl|gridiron|redzone|red\s*zone)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val LEADING_LIVE_PREFIX_REGEX = Regex(
            """^(?:\[?(?:live|live\s+now|in\s+progress|hd|fhd|4k)\]?\s*[:\-–—|]*\s*)+""",
            RegexOption.IGNORE_CASE,
        )

        private val LEADING_LEAGUE_PREFIX_REGEX = Regex(
            """^(?:nhl|nba|wnba|nfl|mlb|ufc|mma|f1|pwhl|mls|epl|ucl|ncaab|ncaaf|atp|wta)\s*[:\-–—|]\s*""",
            RegexOption.IGNORE_CASE,
        )

        private val MATCHUP_SPLIT_REGEX = Regex(
            """\s+(?:vs\.?|v\.?|at|@)\s+""",
            RegexOption.IGNORE_CASE,
        )

        private val IGNORED_TEAM_TOKENS = setOf("the", "fc", "cf", "sc", "ac", "bc", "de", "club")
        private val DIVISION_GUARD_TOKENS = setOf("w", "women", "womens", "ladies", "u19", "u20", "u21", "u23")

        fun cleanAddonDisplayName(raw: String): String {
            val trimmed = raw.trim()
            val idx = trimmed.indexOfFirst { it.isLetterOrDigit() }
            return (if (idx >= 0) trimmed.substring(idx) else trimmed).trim()
        }

        fun cleanEventTitle(raw: String): String {
            var cleaned = raw.trim()
            val firstAlnum = cleaned.indexOfFirst { it.isLetterOrDigit() || it == '(' || it == '[' }
            if (firstAlnum > 0) cleaned = cleaned.substring(firstAlnum).trim()
            cleaned = cleaned.replace(LEADING_LIVE_PREFIX_REGEX, "").trim()
            return cleaned.ifBlank { raw.trim() }
        }

        internal fun isPlaceholderOrConfigureStream(url: String, name: String, title: String): Boolean {
            val cleanUrl = url.trim().lowercase()
            if (cleanUrl.endsWith("/configure") ||
                cleanUrl.contains("/configure?") ||
                cleanUrl.contains("/configure#") ||
                cleanUrl.endsWith("/health") ||
                cleanUrl.contains("/health?") ||
                cleanUrl.startsWith("https://www.google.com") ||
                cleanUrl.startsWith("http://www.google.com") ||
                cleanUrl.startsWith("https://google.com")
            ) {
                return true
            }
            val text = "$name $title".lowercase()
            if (text.contains("please reinstall") ||
                text.contains("reinstall the addon") ||
                text.contains("/configure") ||
                text.contains("rate limit") ||
                text.contains("too many stream requests") ||
                text.contains("no sources exist") ||
                text.contains("no sources have been scheduled") ||
                text.contains("upgrade to premium") ||
                text.contains("upgrade to watch") ||
                name.contains("🔒") ||
                title.contains("🔒")
            ) {
                return true
            }
            return false
        }

        private fun tokenizeTeamSide(rawSide: String): Set<String> {
            val normalized = rawSide.lowercase()
                .replace("'", "")
                .replace(Regex("""[^a-z0-9]+"""), " ")
                .trim()
            if (normalized.isEmpty()) return emptySet()
            return normalized.split(' ')
                .filter { it.isNotEmpty() && it !in IGNORED_TEAM_TOKENS }
                .toSet()
        }

        internal fun buildEventMatchSignature(sport: String, title: String): EventMatchSignature {
            val stripped = cleanEventTitle(title)
                .replace(LEADING_LEAGUE_PREFIX_REGEX, "")
                .trim()
            val parts = stripped.split(MATCHUP_SPLIT_REGEX)
            val sides = if (parts.size == 2) {
                val left = tokenizeTeamSide(parts[0])
                val right = tokenizeTeamSide(parts[1])
                if (left.isNotEmpty() && right.isNotEmpty()) left to right else null
            } else {
                null
            }
            val normalizedFull = if (sides != null) {
                val s1 = sides.first.sorted().joinToString(" ")
                val s2 = sides.second.sorted().joinToString(" ")
                if (s1 <= s2) "$s1|$s2" else "$s2|$s1"
            } else {
                stripped.lowercase()
                    .replace("'", "")
                    .replace(Regex("""[^a-z0-9]+"""), " ")
                    .trim()
            }
            return EventMatchSignature(sport = sport, normalizedFull = normalizedFull, sides = sides)
        }

        private fun teamSideMatches(a: Set<String>, b: Set<String>): Boolean {
            if (a.isEmpty() || b.isEmpty()) return false
            if (a == b) return true
            val guardA = a.intersect(DIVISION_GUARD_TOKENS)
            val guardB = b.intersect(DIVISION_GUARD_TOKENS)
            if (guardA != guardB) return false
            val smaller = if (a.size <= b.size) a else b
            val larger = if (a.size <= b.size) b else a
            if (!larger.containsAll(smaller)) return false
            val meaningful = smaller.filterNot { it in DIVISION_GUARD_TOKENS }
            if (meaningful.isEmpty()) return false
            if (meaningful.size == 1 && meaningful.first().length < 4) return false
            return true
        }

        internal fun signaturesMatch(a: EventMatchSignature, b: EventMatchSignature): Boolean {
            if (!a.sport.equals(b.sport, ignoreCase = true)) return false
            if (a.normalizedFull == b.normalizedFull && a.normalizedFull.isNotBlank()) return true
            val sa = a.sides ?: return false
            val sb = b.sides ?: return false
            return (teamSideMatches(sa.first, sb.first) && teamSideMatches(sa.second, sb.second)) ||
                (teamSideMatches(sa.first, sb.second) && teamSideMatches(sa.second, sb.first))
        }

        fun isReplayText(text: String): Boolean =
            text.isNotBlank() && REPLAY_VOD_REGEX.containsMatchIn(text)

        fun isReplayOrVodMeta(
            meta: JsonObject,
            title: String,
            desc: String,
            releaseInfo: String,
            genres: List<String>,
            rawId: String,
            catalogHint: String,
        ): Boolean {
            if (meta["isReplay"]?.jsonPrimitive?.contentOrNull.equals("true", ignoreCase = true)) return true
            if (meta["vod"]?.jsonPrimitive?.contentOrNull.equals("true", ignoreCase = true)) return true
            if (meta["isVod"]?.jsonPrimitive?.contentOrNull.equals("true", ignoreCase = true)) return true
            if (meta["isLive"]?.jsonPrimitive?.contentOrNull.equals("false", ignoreCase = true)) return true
            val status = meta["status"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
            if (status in setOf("replay", "vod", "ended", "finished", "final", "archived")) return true
            val combined = "$title $desc $releaseInfo ${genres.joinToString(" ")} $rawId $catalogHint"
            return isReplayText(combined)
        }

        fun isNonSportsOrReplayCatalog(label: String): Boolean {
            val l = label.trim()
            if (l.isEmpty()) return false
            if (isReplayText(l)) return true
            if (normalizeSportNameOrNull(l) != null) return false
            return NON_SPORTS_CATALOG_REGEX.containsMatchIn(l)
        }

        private fun isGenericSportsBucket(label: String): Boolean {
            val l = cleanAddonDisplayName(label).lowercase()
            return l in setOf(
                "live",
                "live now",
                "sports",
                "live sports",
                "college sports",
                "events",
                "live events",
                "all",
                "all sports",
                "today",
                "upcoming",
            )
        }

        private val STATIC_SPORTS_CHANNEL_TITLE_REGEX = Regex(
            """^\s*(?:🔴\s*)?(?:live\s*:\s*)?(?:oftv|sport\s*tv|sporttv|nba\s*tv|nhl\s*network|nfl\s*network|mlb\s*network|sky\s+sports|bein\s+sports|tnt\s+sports?|tsn\s*\d|sportsnet\b|espn\s*(?:\d|news|fc|u|deportes)|dazn\s*\d|canal\+\s*sport|rds\s*\d?|tva\s*sports|v\s*sport|super\s*tennis|tennis\s+channel|ziggo\s+sport|laliga\s*tv|golazo\s+network)\b""",
            RegexOption.IGNORE_CASE,
        )

        private fun isNonSportsChannel(
            title: String,
            desc: String,
            genres: List<String>,
            catalogHint: String,
            releaseInfo: String = "",
            rawId: String = "",
        ): Boolean {
            // Drop 24/7 static TV network feeds (e.g. "📺 NBA TV", "OFTV", "Sport TV NBA", leaf IPTV channels)
            // so the Live Sports grid shows real live & upcoming matches rather than dead 24/7 channels.
            if (releaseInfo.trim().equals("24/7", ignoreCase = true)) return true
            if (title.trim().startsWith("📺")) return true
            if (desc.contains("Live IPTV Recording", ignoreCase = true)) return true
            val idLower = rawId.lowercase()
            if (idLower.startsWith("leaf:") || idLower.contains("_ch_")) return true
            if (!MATCHUP_SPLIT_REGEX.containsMatchIn(title) && STATIC_SPORTS_CHANNEL_TITLE_REGEX.containsMatchIn(title)) {
                return true
            }

            val combined = "$title $desc"
            if (NON_SPORTS_CHANNEL_REGEX.containsMatchIn(combined)) return true
            val nonSportGenreHit = genres.any { g ->
                normalizeSportNameOrNull(g) == null && NON_SPORTS_CATALOG_REGEX.containsMatchIn(g)
            }
            if (nonSportGenreHit && normalizeSportNameOrNull(combined) == null) return true
            if (NON_SPORTS_CATALOG_REGEX.containsMatchIn(catalogHint) && normalizeSportNameOrNull(combined) == null) {
                return true
            }
            return false
        }

        /**
         * Resolves an event's sport strictly into one of the 8 allowed sports, or returns null
         * so non-whitelisted sports and non-sports items are dropped completely.
         *
         * Upstream naming mapping:
         * - Upstream "American Football" (and NFL/NCAAF/CFL/etc.) -> "Football"
         * - Upstream "Football" (association football) -> "Soccer"
         */
        fun resolveAllowedSport(
            genres: List<String>,
            catalogHint: String,
            title: String,
            description: String,
        ): String? {
            val titleAndDesc = "$title $description"
            // Explicit American Football cue in title/description overrides ambiguous upstream "Football" genre
            if (AMERICAN_FOOTBALL_SIGNAL_REGEX.containsMatchIn(titleAndDesc)) {
                return "Football"
            }
            for (g in genres) {
                val mapped = normalizeSportNameOrNull(g)
                if (mapped != null) return mapped
            }
            val fromTitle = normalizeSportNameOrNull(titleAndDesc)
            if (fromTitle != null) return fromTitle
            val fromCatalog = normalizeSportNameOrNull(catalogHint)
            if (fromCatalog != null) return fromCatalog
            return null
        }

        private val STUDIO_SHOW_REGEX = Regex(
            """^\s*(?:🔴\s*)?(?:live\s*:\s*)?(?:nhl\s+on\s+the\s+fly|nhl\s+tonight|nhl\s+network|nba\s+tv|nba\s+gametime|nfl\s+network|mlb\s+network|mlb\s+tonight|espn\s*fc|sportscenter|first\s+take|get\s+up|around\s+the\s+horn|pardon\s+the\s+interruption)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val INTERNATIONAL_TOURNAMENT_REGEX = Regex(
            """\b(olympics?|olympic\s+games|iihf|world\s+juniors?|world\s+championship|4\s+nations|four\s+nations|fifa\s+world\s+cup|world\s+cup|uefa\s+euro|euro\s+20\d{2}|copa\s+am[eé]rica|nations\s+league|concacaf\s+gold\s+cup|fiba|world\s+baseball\s+classic|wbc|premier\s*12|davis\s+cup|billie\s+jean\s+king\s+cup|united\s+cup|international\s+friendly|international)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val EXCLUDED_HOCKEY_LEAGUE_REGEX = Regex(
            """\b(liiga|sm[\s-]?liiga|khl|mhl|vhl|shl|hockeyallsvenskan|del\b|del2|pwhl|ahl|echl|ohl|whl|qmjhl|chl|ncaa|ncaah|college|extraliga|national\s+league|swiss\s+league|icehl|eihl|ligue\s+magnus|alps\s+hockey|mestis|spengler|asia\s+league|ebel)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val EXCLUDED_BASKETBALL_LEAGUE_REGEX = Regex(
            """\b(ncaa|ncaab|ncaam|ncaaw|college|march\s+madness|g[\s-]?league|gleague|serie\s*a2|serie\s*a\s+basket|euroleague|eurocup|liga\s+acb|liga\s+endesa|\bacb\b|\bbbl\b|\blnb\b|pro\s*a|\bnbl\b|\bcba\b|\bkbl\b|b\.?league|vtb|aba\s+league|adriatic|basketball\s+champions\s+league|bsl|lnbp)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val EXCLUDED_FOOTBALL_LEAGUE_REGEX = Regex(
            """\b(ncaa|ncaaf|college|cfb|fcs|fbs|high\s+school|\belf\b|\bxfl\b|\bufl\b|bowl\s+game)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val EXCLUDED_BASEBALL_LEAGUE_REGEX = Regex(
            """\b(ncaa|college|milb|minor\s+league|triple[\s-]?a|double[\s-]?a|\bnpb\b|\bkbo\b|\bcpbl\b|lidom|\blmp\b|\blmb\b|\babl\b)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val MAJOR_SOCCER_LEAGUE_REGEX = Regex(
            """\b(premier\s+league|\bepl\b|english\s+premier|la\s*liga|laliga|spanish\s+la\s+liga|serie\s+a(?!2)|italian\s+serie\s+a|(?<!2\.\s)bundesliga(?!\s*2)|ligue\s+1(?!\s*2)|\bmls\b|major\s+league\s+soccer|champions\s+league|\bucl\b|europa\s+league|\buel\b|fifa\s+world\s+cup|world\s+cup|uefa\s+euro|euro\s+20\d{2}|copa\s+am[eé]rica|nations\s+league|concacaf\s+gold\s+cup|olympics?)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val EXCLUDED_SOCCER_LEAGUE_REGEX = Regex(
            """\b(saudi|a[\s-]?league|australia|turkish|s[uü]per\s*lig|romania|liga\s+i\b|segunda|serie\s*b|serie\s*c|efl\s+championship|sky\s+bet\s+championship|english\s+championship|efl\s+league\s+(one|two)|ligue\s+2|2\.\s*bundesliga|bundesliga\s+2|primeira\s+liga|portugal|liga\s+placard|eredivisie|scottish|j[\s-]?league|k[\s-]?league|csl|chinese\s+super|indian\s+super|greek|belgian|pro\s+league|austrian|swiss|polish|ekstraklasa|danish|superliga|allsvenskan|eliteserien|brasileir|liga\s+mx|argentina|primera\s+divisi|testimonial|farewell|legends\s+xi|futsal|reserves|u19|u21)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val NHL_TEAM_CUE_REGEX = Regex(
            """\b(nhl|stanley\s*cup|bruins|sabres|red\s+wings|panthers|canadiens|senators|lightning|maple\s+leafs|hurricanes|blue\s+jackets|devils|islanders|rangers|flyers|penguins|capitals|blackhawks|avalanche|stars|wild|predators|blues|mammoth|utah\s+hc|jets|ducks|flames|oilers|kings|sharks|kraken|canucks|golden\s+knights)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val NBA_WNBA_TEAM_CUE_REGEX = Regex(
            """\b(nba|wnba|hawks|celtics|nets|hornets|bulls|cavaliers|mavericks|nuggets|pistons|warriors|rockets|pacers|clippers|lakers|grizzlies|heat|bucks|timberwolves|pelicans|knicks|thunder|magic|76ers|sixers|suns|trail\s+blazers|blazers|kings|spurs|raptors|jazz|wizards|liberty|aces|lynx|fever|storm|mercury|mystics|sky|wings|sparks|dream|valkyries)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val NFL_CFL_TEAM_CUE_REGEX = Regex(
            """\b(nfl|cfl|redzone|red\s*zone|super\s*bowl|cardinals|falcons|ravens|bills|panthers|bears|bengals|browns|cowboys|broncos|lions|packers|texans|colts|jaguars|chiefs|raiders|chargers|rams|dolphins|vikings|patriots|saints|giants|jets|eagles|steelers|49ers|seahawks|buccaneers|titans|commanders|argonauts|alouettes|tiger-cats|redblacks|blue\s+bombers|roughriders|stampeders|elks|bc\s+lions)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val MLB_TEAM_CUE_REGEX = Regex(
            """\b(mlb|world\s*series|diamondbacks|braves|orioles|red\s+sox|cubs|white\s+sox|reds|guardians|rockies|tigers|astros|royals|angels|dodgers|marlins|brewers|twins|mets|yankees|athletics|phillies|pirates|padres|giants|mariners|cardinals|rays|rangers|blue\s+jays|nationals)\b""",
            RegexOption.IGNORE_CASE,
        )

        internal fun isAllowedMajorLeagueOrInternationalEvent(
            sport: String,
            title: String,
            description: String,
            genres: List<String>,
            catalogHint: String,
        ): Boolean {
            if (STUDIO_SHOW_REGEX.containsMatchIn(title)) return false

            val leagueAndMeta = "${genres.joinToString(" ")} $description $catalogHint"
            val combined = "$title $leagueAndMeta"

            // Country vs Country (e.g. "Canada vs Sweden") and Olympics / World Cup / IIHF / FIBA are ALWAYS kept
            val countryPair = EspnSportsDirectory.matchedCountryPairForTitle(title)
            val isCountryMatchup = countryPair.first != null && countryPair.second != null
            val isInternationalEvent = isCountryMatchup || INTERNATIONAL_TOURNAMENT_REGEX.containsMatchIn(combined)

            return when (sport) {
                "Hockey" -> {
                    if (isInternationalEvent) return true
                    if (EXCLUDED_HOCKEY_LEAGUE_REGEX.containsMatchIn(combined)) return false
                    // Keep only NHL (plus international/country handled above)
                    Regex("""\bnhl\b""", RegexOption.IGNORE_CASE).containsMatchIn(leagueAndMeta) ||
                        NHL_TEAM_CUE_REGEX.containsMatchIn(title)
                }

                "Basketball" -> {
                    if (isInternationalEvent) return true
                    if (EXCLUDED_BASKETBALL_LEAGUE_REGEX.containsMatchIn(combined)) return false
                    // Keep only NBA & WNBA (plus international/country handled above)
                    Regex("""\b(nba|wnba)\b""", RegexOption.IGNORE_CASE).containsMatchIn(leagueAndMeta) ||
                        NBA_WNBA_TEAM_CUE_REGEX.containsMatchIn(title)
                }

                "Football" -> {
                    if (isInternationalEvent) return true
                    if (EXCLUDED_FOOTBALL_LEAGUE_REGEX.containsMatchIn(combined)) return false
                    // Keep only NFL & CFL
                    Regex("""\b(nfl|cfl)\b""", RegexOption.IGNORE_CASE).containsMatchIn(leagueAndMeta) ||
                        NFL_CFL_TEAM_CUE_REGEX.containsMatchIn(title)
                }

                "Baseball" -> {
                    if (isInternationalEvent) return true
                    if (EXCLUDED_BASEBALL_LEAGUE_REGEX.containsMatchIn(combined)) return false
                    Regex("""\bmlb\b""", RegexOption.IGNORE_CASE).containsMatchIn(leagueAndMeta) ||
                        MLB_TEAM_CUE_REGEX.containsMatchIn(title)
                }

                "Soccer" -> {
                    if (isCountryMatchup) return true
                    if (EXCLUDED_SOCCER_LEAGUE_REGEX.containsMatchIn(combined)) return false
                    if (isInternationalEvent) return true
                    MAJOR_SOCCER_LEAGUE_REGEX.containsMatchIn(combined)
                }

                // MMA & Boxing (includes UFC, Boxing, MMA, WWE, AEW), Motorsports, and Tennis stay open
                else -> true
            }
        }

        internal fun detectCanonicalLeagueLabel(
            sport: String,
            title: String,
            description: String,
            genres: List<String>,
        ): String? {
            val combined = "$title ${genres.joinToString(" ")} $description".lowercase()
            return when {
                combined.contains("olympic") -> "Olympics"
                combined.contains("iihf") || combined.contains("world juniors") -> "IIHF"
                combined.contains("4 nations") || combined.contains("four nations") -> "4 Nations"
                combined.contains("world cup") -> "World Cup"
                combined.contains("uefa euro") || Regex("""\beuro\s+20\d{2}\b""").containsMatchIn(combined) -> "UEFA Euro"
                combined.contains("copa america") || combined.contains("copa américa") -> "Copa América"
                combined.contains("fiba") -> "FIBA"
                combined.contains("world baseball classic") || Regex("""\bwbc\b""").containsMatchIn(combined) -> "WBC"
                sport == "Hockey" && (combined.contains("nhl") || NHL_TEAM_CUE_REGEX.containsMatchIn(title)) -> "NHL"
                sport == "Basketball" && combined.contains("wnba") -> "WNBA"
                sport == "Basketball" && (combined.contains("nba") || NBA_WNBA_TEAM_CUE_REGEX.containsMatchIn(title)) -> "NBA"
                sport == "Football" && Regex("""\bcfl\b""").containsMatchIn(combined) -> "CFL"
                sport == "Football" && (combined.contains("nfl") || NFL_CFL_TEAM_CUE_REGEX.containsMatchIn(title)) -> "NFL"
                sport == "Baseball" && (combined.contains("mlb") || MLB_TEAM_CUE_REGEX.containsMatchIn(title)) -> "MLB"
                sport == "Soccer" && (combined.contains("champions league") || Regex("""\bucl\b""").containsMatchIn(combined)) -> "Champions League"
                sport == "Soccer" && (combined.contains("europa league") || Regex("""\buel\b""").containsMatchIn(combined)) -> "Europa League"
                sport == "Soccer" && (combined.contains("premier league") || Regex("""\bepl\b""").containsMatchIn(combined)) -> "Premier League"
                sport == "Soccer" && (combined.contains("la liga") || combined.contains("laliga")) -> "La Liga"
                sport == "Soccer" && combined.contains("serie a") -> "Serie A"
                sport == "Soccer" && combined.contains("bundesliga") -> "Bundesliga"
                sport == "Soccer" && combined.contains("ligue 1") -> "Ligue 1"
                sport == "Soccer" && Regex("""\bmls\b""").containsMatchIn(combined) -> "MLS"
                sport == "MMA & Boxing" && Regex("""\bufc\b""").containsMatchIn(combined) -> "UFC"
                sport == "MMA & Boxing" && Regex("""\b(wwe|smackdown|nxt|wrestlemania|summerslam|royal\s+rumble)\b|\braw\s*#""").containsMatchIn(combined) -> "WWE"
                sport == "MMA & Boxing" && Regex("""\b(aew|dynamite|collision|rampage|all\s+out)\b""").containsMatchIn(combined) -> "AEW"
                sport == "MMA & Boxing" && Regex("""\bpfl\b""").containsMatchIn(combined) -> "PFL"
                sport == "MMA & Boxing" && combined.contains("bellator") -> "Bellator"
                sport == "MMA & Boxing" && combined.contains("njpw") -> "NJPW"
                sport == "MMA & Boxing" && combined.contains("boxing") -> "Boxing"
                sport == "MMA & Boxing" -> "MMA"
                sport == "Motorsports" && Regex("""\b(f1|formula\s*1|formula\s*one)\b""").containsMatchIn(combined) -> "F1"
                sport == "Motorsports" && combined.contains("nascar") -> "NASCAR"
                sport == "Motorsports" && combined.contains("motogp") -> "MotoGP"
                sport == "Motorsports" && combined.contains("indycar") -> "IndyCar"
                sport == "Tennis" && Regex("""\batp\b""").containsMatchIn(combined) -> "ATP"
                sport == "Tennis" && Regex("""\bwta\b""").containsMatchIn(combined) -> "WTA"
                sport == "Tennis" && combined.contains("wimbledon") -> "Wimbledon"
                sport == "Tennis" && (combined.contains("roland garros") || combined.contains("french open")) -> "Roland Garros"
                sport == "Tennis" && combined.contains("us open") -> "US Open"
                sport == "Tennis" && combined.contains("australian open") -> "Australian Open"
                else -> {
                    val cp = EspnSportsDirectory.matchedCountryPairForTitle(title)
                    if (cp.first != null && cp.second != null) "International" else null
                }
            }
        }

        fun normalizeSportNameOrNull(raw: String): String? {
            val l = raw.replace('_', ' ').trim().lowercase()
            if (l.isBlank()) return null
            return when {
                // American Football MUST be checked before upstream "Football" -> "Soccer"
                AMERICAN_FOOTBALL_SIGNAL_REGEX.containsMatchIn(l) -> "Football"
                Regex("""\b(hockey|nhl|ahl|khl|iihf|pwhl|whl|ohl|qmjhl|stanley\s*cup|liiga)\b""").containsMatchIn(l) -> "Hockey"
                Regex("""\b(basketball|nba|wnba|ncaab|ncaam|ncaaw|euroleague|fiba|march\s*madness)\b""").containsMatchIn(l) -> "Basketball"
                Regex("""\b(motor[\s_-]*sports?|f1|formula\s*1|formula\s*one|formula\s*2|formula\s*3|formula\s*e|nascar|motogp|moto2|moto3|indycar|wrc|wec|le\s*mans|superbike|wsbk|imsa|supercars|grand\s*prix|auto\s*racing|motor\s*racing)\b""").containsMatchIn(l) -> "Motorsports"
                Regex("""\b(ufc|mma|boxing|bellator|pfl|bkfc|one\s*championship|cage\s*warriors|fight\s*night|mixed\s*martial\s*arts|combat\s*sports|wwe|aew|njpw|wrestling|smackdown|dynamite|collision|\bnxt\b)\b""").containsMatchIn(l) -> "MMA & Boxing"
                Regex("""\b(baseball|mlb|milb|npb|kbo|world\s*series|college\s*baseball|world\s*baseball\s*classic)\b""").containsMatchIn(l) -> "Baseball"
                Regex("""\b(tennis|atp|wta|wimbledon|roland\s*garros|french\s*open|australian\s*open|davis\s*cup|united\s*cup)\b""").containsMatchIn(l) -> "Tennis"
                // Upstream "Football" (association football) -> "Soccer"
                l == "football" ||
                    Regex("""\b(soccer|football|premier\s*league|epl|champions\s*league|ucl|europa\s*league|conference\s*league|mls|la\s*liga|laliga|serie\s*a|bundesliga|ligue\s*1|ligue\s*2|uefa|fifa|fa\s*cup|carabao\s*cup|efl|eredivisie|primeira\s*liga|liga\s*mx|copa\s*america|copa\s*libertadores|world\s*cup|nwsl|wsl|concacaf|scottish\s*premiership)\b""").containsMatchIn(l) -> "Soccer"
                else -> null
            }
        }

        fun normalizeSportName(raw: String): String =
            normalizeSportNameOrNull(raw) ?: ""
    }
}
