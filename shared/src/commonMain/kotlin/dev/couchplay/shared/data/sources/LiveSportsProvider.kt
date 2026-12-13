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
        for (catEl in catalogs.take(16)) {
            val cat = catEl.jsonObject
            val cType = cat["type"]?.jsonPrimitive?.contentOrNull ?: continue
            val cId = cat["id"]?.jsonPrimitive?.contentOrNull ?: continue
            val cName = cat["name"]?.jsonPrimitive?.contentOrNull ?: cId
            if (isNonSportsOrReplayCatalog("$cId $cName $cType")) continue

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
                // Only fetch genres that map to our 8 whitelisted sports (or generic live-event buckets)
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
                                parseSportsMetas(body, addon.id, baseUrl, cType, catalogHint = g)
                            }
                        }.awaitAll().flatten()
                    }.let { allItems.addAll(it) }
                }
            } else {
                val catUrl = "$baseUrl/catalog/${urlEncode(cType)}/${urlEncode(cId)}.json"
                val body = getText(catUrl) ?: continue
                allItems.addAll(parseSportsMetas(body, addon.id, baseUrl, cType, catalogHint = cName))
            }
        }
        return allItems
    }

    private fun parseSportsMetas(
        body: String,
        addonId: String,
        baseUrl: String,
        stremioType: String,
        catalogHint: String,
    ): List<MediaItem> {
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

            // Strictly filter out replays, highlights, VODs, and non-sports TV/news/entertainment channels
            if (isReplayOrVodMeta(m, name, desc, releaseInfo, genres, rawId, catalogHint)) {
                return@mapNotNull null
            }
            if (isNonSportsChannel(name, desc, genres, catalogHint)) {
                return@mapNotNull null
            }

            val sport = resolveAllowedSport(
                genres = genres,
                catalogHint = catalogHint,
                title = name,
                description = desc,
            ) ?: return@mapNotNull null

            val startEpoch = parseStartEpochMs(m)
            // Drop finished / stale events that started more than 6 hours ago
            if (startEpoch != null && (nowMs - startEpoch) > 6L * 60L * 60L * 1000L) {
                return@mapNotNull null
            }

            val isLiveNow = detectLiveStatus(name, desc, releaseInfo, startEpoch, nowMs)
            val cleanTitle = name.replace(Regex("^\\s*(?:🔴|●|•)+\\s*"), "").trim().ifBlank { name.trim() }
            val startLabel = startEpoch?.let { formatEpochDateTime(it) }
                ?: releaseInfo.takeIf { it.isNotBlank() }

            val itemId = "sports::$addonId::$stremioType::$rawId"
            eventRefCache[itemId] = AddonEventRef(baseUrl, stremioType, rawId)

            MediaItem(
                id = itemId,
                sourceId = addonId,
                type = MediaType.MOVIE,
                title = cleanTitle,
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
            if (!isReplayText("$sName $sTitle")) {
                out.add(StreamMetadataParser.enrichLiveSportStream(rawSource, out.size))
            }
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

    private fun detectLiveStatus(
        title: String,
        desc: String,
        releaseInfo: String,
        startEpochMs: Long?,
        nowMs: Long,
    ): Boolean {
        val text = "$title $desc $releaseInfo"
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
            "Motorsports",
            "MMA & Boxing",
            "Baseball",
            "Tennis",
            "Soccer",
        )

        val ALLOWED_SPORTS_SET: Set<String> = CANONICAL_SPORTS.toSet()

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
            """\b(american\s*football|nfl|ncaaf|ncaa\s*football|college\s*football|cfb|cfl|ufl|xfl|super\s*bowl|gridiron|redzone|red\s*zone)\b""",
            RegexOption.IGNORE_CASE,
        )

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
            val l = label.trim().lowercase()
            return l in setOf("live", "sports", "live sports", "events", "live events", "all", "all sports", "today", "upcoming")
        }

        private fun isNonSportsChannel(
            title: String,
            desc: String,
            genres: List<String>,
            catalogHint: String,
        ): Boolean {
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

        fun normalizeSportNameOrNull(raw: String): String? {
            val l = raw.trim().lowercase()
            if (l.isBlank()) return null
            return when {
                // American Football MUST be checked before upstream "Football" -> "Soccer"
                AMERICAN_FOOTBALL_SIGNAL_REGEX.containsMatchIn(l) -> "Football"
                Regex("""\b(hockey|nhl|ahl|khl|iihf|pwhl|whl|ohl|qmjhl|stanley\s*cup)\b""").containsMatchIn(l) -> "Hockey"
                Regex("""\b(basketball|nba|wnba|ncaab|ncaam|ncaaw|euroleague|fiba|march\s*madness)\b""").containsMatchIn(l) -> "Basketball"
                Regex("""\b(motorsports?|f1|formula\s*1|formula\s*one|formula\s*2|formula\s*3|formula\s*e|nascar|motogp|moto2|moto3|indycar|wrc|wec|le\s*mans|superbike|wsbk|imsa|supercars|grand\s*prix|auto\s*racing|motor\s*racing)\b""").containsMatchIn(l) -> "Motorsports"
                Regex("""\b(ufc|mma|boxing|bellator|pfl|bkfc|one\s*championship|cage\s*warriors|fight\s*night|mixed\s*martial\s*arts|combat\s*sports)\b""").containsMatchIn(l) -> "MMA & Boxing"
                Regex("""\b(baseball|mlb|milb|npb|kbo|world\s*series|college\s*baseball)\b""").containsMatchIn(l) -> "Baseball"
                Regex("""\b(tennis|atp|wta|wimbledon|roland\s*garros|french\s*open|australian\s*open|davis\s*cup)\b""").containsMatchIn(l) -> "Tennis"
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
