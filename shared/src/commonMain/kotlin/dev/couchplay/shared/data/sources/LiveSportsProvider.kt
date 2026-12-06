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
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Live Sports engine powered by Admin-configured Stremio Add-on(s) (SPEC §7 & §12.5):
 * - Reads sport catalogs & genres dynamically from each connected add-on's `manifest.json`.
 * - Maps events into clean sport pills (`All Sports`, `Hockey`, `Basketball`, `Football`,
 *   `Soccer`, `Motorsport`, `MMA & Boxing`, `Baseball`, `Tennis`, plus any add-on category).
 * - Splits events into `Live Now` (with live count badge per pill) & `Upcoming Today` (local TZ).
 * - Queries `/stream/{type}/{id}.json` preserving `behaviorHints.proxyHeaders.request`
 *   (`Referer`, `User-Agent`) for playback & backend stream proxying.
 */
class LiveSportsProvider(
    private val http: HttpClient = createPlatformHttpClient(),
) {
    private val json = Json { ignoreUnknownKeys = true }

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
        val addonBaseUrl: String,
        val stremioType: String,
        val stremioId: String,
    )

    private val eventRefCache = HashMap<String, AddonEventRef>()

    suspend fun loadSportsSnapshot(addons: List<SportsAddonDto>): LiveSportsSnapshot =
        withContext(Dispatchers.Default) {
            val active = addons.filter { it.enabled && it.manifestUrl.isNotBlank() }
            if (active.isEmpty()) {
                return@withContext LiveSportsSnapshot(configured = false)
            }

            val fetchedEvents = coroutineScope {
                active.map { addon ->
                    async {
                        runCatching { fetchAddonEvents(addon) }.getOrDefault(emptyList())
                    }
                }.awaitAll().flatten()
            }

            val deduped = fetchedEvents.distinctBy { "${it.sportCategory}:${it.title.lowercase()}" }
            if (deduped.isEmpty()) {
                return@withContext LiveSportsSnapshot(configured = true, pills = emptyList(), allEvents = emptyList())
            }

            val groupedBySport = LinkedHashMap<String, MutableList<MediaItem>>()
            for (ev in deduped) {
                val sport = ev.sportCategory?.takeIf { it.isNotBlank() } ?: "Sports"
                groupedBySport.getOrPut(sport) { ArrayList() }.add(ev)
            }

            val orderedSports = buildList {
                // Canonical order first, then any extra add-on categories
                for (canonical in CANONICAL_SPORTS) {
                    val matchKey = groupedBySport.keys.firstOrNull { it.equals(canonical, ignoreCase = true) }
                    if (matchKey != null) {
                        val list = groupedBySport[matchKey].orEmpty()
                        if (list.isNotEmpty()) {
                            add(
                                SportCategoryPill(
                                    id = matchKey,
                                    label = matchKey,
                                    liveCount = list.count { it.isLiveNow },
                                    totalCount = list.size,
                                ),
                            )
                        }
                    }
                }
                for ((sport, list) in groupedBySport) {
                    if (list.isNotEmpty() && none { it.id.equals(sport, ignoreCase = true) }) {
                        add(
                            SportCategoryPill(
                                id = sport,
                                label = sport,
                                liveCount = list.count { it.isLiveNow },
                                totalCount = list.size,
                            ),
                        )
                    }
                }
            }

            val allPill = SportCategoryPill(
                id = ALL_SPORTS_ID,
                label = "All Sports",
                liveCount = deduped.count { it.isLiveNow },
                totalCount = deduped.size,
            )

            LiveSportsSnapshot(
                configured = true,
                pills = listOf(allPill) + orderedSports,
                allEvents = deduped,
            )
        }

    suspend fun loadStreamsForEvent(event: MediaItem): List<StreamSource> = withContext(Dispatchers.Default) {
        val ref = eventRefCache[event.id] ?: parseRefFromId(event.id) ?: return@withContext emptyList()
        val url = "${ref.addonBaseUrl}/stream/${urlEncode(ref.stremioType)}/${urlEncode(ref.stremioId)}.json"
        val body = getText(url) ?: return@withContext emptyList()
        parseStreamsJson(body, event.sourceId)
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

    private suspend fun fetchAddonEvents(addon: SportsAddonDto): List<MediaItem> {
        val baseUrl = StremioAddonProvider.normalizeAddonBaseUrl(addon.manifestUrl)
        val manifestBody = getText("$baseUrl/manifest.json") ?: return emptyList()
        val manifestObj = runCatching { json.parseToJsonElement(manifestBody).jsonObject }.getOrNull()
            ?: return emptyList()
        val catalogs = manifestObj["catalogs"]?.jsonArray ?: return emptyList()

        val allItems = ArrayList<MediaItem>()
        for (catEl in catalogs.take(12)) {
            val cat = catEl.jsonObject
            val cType = cat["type"]?.jsonPrimitive?.contentOrNull ?: continue
            val cId = cat["id"]?.jsonPrimitive?.contentOrNull ?: continue
            val cName = cat["name"]?.jsonPrimitive?.contentOrNull ?: cId

            val genres = ArrayList<String>()
            cat["extra"]?.jsonArray?.forEach { ex ->
                val exObj = ex.jsonObject
                if (exObj["name"]?.jsonPrimitive?.contentOrNull == "genre") {
                    exObj["options"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }?.let {
                        genres.addAll(it)
                    }
                }
            }

            if (genres.isNotEmpty() && genres.size <= 10) {
                // Fetch each sport genre catalog so sport classification is exact
                coroutineScope {
                    genres.map { g ->
                        async {
                            val catUrl = "$baseUrl/catalog/${urlEncode(cType)}/${urlEncode(cId)}/genre=${urlEncode(g)}.json"
                            val body = getText(catUrl) ?: return@async emptyList()
                            parseSportsMetas(body, addon.id, baseUrl, cType, defaultSport = normalizeSportName(g))
                        }
                    }.awaitAll().flatten()
                }.let { allItems.addAll(it) }
            } else {
                val catUrl = "$baseUrl/catalog/${urlEncode(cType)}/${urlEncode(cId)}.json"
                val body = getText(catUrl) ?: continue
                allItems.addAll(parseSportsMetas(body, addon.id, baseUrl, cType, defaultSport = normalizeSportName(cName)))
            }
        }
        return allItems
    }

    private fun parseSportsMetas(
        body: String,
        addonId: String,
        baseUrl: String,
        stremioType: String,
        defaultSport: String,
    ): List<MediaItem> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val metas = root["metas"]?.jsonArray ?: return emptyList()
        val nowMs = currentTimeMillis()

        return metas.mapNotNull { el ->
            val m = el.jsonObject
            val rawId = m["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = m["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val desc = m["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val poster = m["poster"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
            val bg = m["background"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
            val genres = m["genres"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()

            val sport = genres.firstOrNull()?.let { normalizeSportName(it) }
                ?: inferSportFromText("$name $desc $defaultSport")
            val startEpoch = parseStartEpochMs(m)
            val isLiveNow = detectLiveStatus(name, desc, startEpoch, nowMs)
            val startLabel = startEpoch?.let { formatEpochDateTime(it) }
                ?: m["releaseInfo"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

            val itemId = "sports::$addonId::$stremioType::$rawId"
            eventRefCache[itemId] = AddonEventRef(baseUrl, stremioType, rawId)

            MediaItem(
                id = itemId,
                sourceId = addonId,
                type = MediaType.MOVIE,
                title = name,
                posterUrl = poster ?: bg,
                backdropUrl = bg ?: poster,
                overview = desc,
                genres = listOf(sport),
                isLiveEvent = true,
                isLiveNow = isLiveNow,
                sportCategory = sport,
                startTimeEpochMs = startEpoch,
                startTimeLabel = startLabel,
                badgeLabel = if (isLiveNow) "LIVE" else startLabel,
            )
        }
    }

    private fun parseStreamsJson(body: String, addonId: String): List<StreamSource> {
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
                providerName = "Live Sports",
                title = sName.ifBlank { "Stream ${idx + 1}" },
                description = sTitle,
                url = streamUrl,
                headers = headers,
                isHls = streamUrl.contains(".m3u8", ignoreCase = true),
                isLive = true,
                isDirectPlayable = true,
            )
            out.add(StreamMetadataParser.enrichLiveSportStream(rawSource, out.size))
        }
        return out
    }

    private fun parseStartEpochMs(meta: JsonObject): Long? {
        val ts = meta["timestamp"]?.jsonPrimitive?.longOrNull
            ?: meta["startTime"]?.jsonPrimitive?.longOrNull
        if (ts != null && ts > 0L) {
            return if (ts < 10_000_000_000L) ts * 1000L else ts
        }
        return null
    }

    private fun detectLiveStatus(title: String, desc: String, startEpochMs: Long?, nowMs: Long): Boolean {
        val text = "$title $desc"
        if (Regex("\\b(LIVE|IN PROGRESS|NOW PLAYING|ON AIR)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) ||
            text.contains("🔴")
        ) {
            return true
        }
        if (startEpochMs != null) {
            // Started within the last 4 hours and not in the future
            return startEpochMs <= nowMs && (nowMs - startEpochMs) <= 4L * 60L * 60L * 1000L
        }
        return !Regex("\\b(UPCOMING|SCHEDULED|STARTS AT|TOMORROW)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
    }

    private fun parseRefFromId(itemId: String): AddonEventRef? = null

    private suspend fun getText(url: String): String? = try {
        val resp = http.get(url) {
            header("Accept", "application/json")
            header("User-Agent", "Andromeda/2.0")
        }
        if (resp.status.isSuccess()) resp.bodyAsText() else null
    } catch (_: Throwable) {
        null
    }

    companion object {
        const val ALL_SPORTS_ID = "all"

        val CANONICAL_SPORTS = listOf(
            "Hockey",
            "Basketball",
            "Football",
            "Soccer",
            "Motorsport",
            "MMA & Boxing",
            "Baseball",
            "Tennis",
        )

        fun normalizeSportName(raw: String): String {
            val l = raw.trim().lowercase()
            return when {
                l.contains("nhl") || l.contains("hockey") -> "Hockey"
                l.contains("nba") || l.contains("wnba") || l.contains("ncaa basketball") || l.contains("basketball") -> "Basketball"
                l.contains("nfl") || l.contains("american football") || l.contains("cfb") || l == "football" -> "Football"
                l.contains("soccer") || l.contains("premier league") || l.contains("champions league") || l.contains("mls") || l.contains("la liga") || l.contains("serie a") || l.contains("bundesliga") || l.contains("uefa") || l.contains("fifa") -> "Soccer"
                l.contains("f1") || l.contains("formula") || l.contains("nascar") || l.contains("motogp") || l.contains("motorsport") || l.contains("racing") -> "Motorsport"
                l.contains("ufc") || l.contains("mma") || l.contains("boxing") || l.contains("fight") || l.contains("wwe") -> "MMA & Boxing"
                l.contains("mlb") || l.contains("baseball") -> "Baseball"
                l.contains("atp") || l.contains("wta") || l.contains("tennis") -> "Tennis"
                l.isBlank() || l == "live" || l == "sports" || l == "channels" || l == "events" -> "Sports"
                else -> raw.trim().replaceFirstChar { it.uppercase() }
            }
        }

        private fun inferSportFromText(text: String): String = normalizeSportName(text)
    }
}
