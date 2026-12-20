package dev.couchplay.shared.data.sources

import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.platform.InMemoryFileStore
import dev.couchplay.shared.platform.TextFileStore
import dev.couchplay.shared.platform.createPlatformHttpClient
import dev.couchplay.shared.platform.currentTimeMillis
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class EspnTeam(
    val id: String,
    val sportId: String,
    val league: String,
    val leagueSlug: String,
    val displayName: String,
    val shortName: String,
    val location: String,
    val abbreviation: String,
    val logoUrl: String,
    val countryCode: String,
    val primaryColorHex: String = "",
    val alternateColorHex: String = "",
    val darkLogoUrl: String = "",
)

data class SportsCountryEntity(
    val iso2: String,
    val ioc3: String,
    val displayName: String,
    val primaryColorHex: String,
    val alternateColorHex: String,
    val aliases: List<String> = emptyList(),
) {
    val flagUrl: String get() = "https://flagcdn.com/w320/$iso2.png"
}

data class AthleteVisual(
    val displayName: String,
    val monogram: String,
    val photoUrl: String? = null,
    val flagUrl: String? = null,
)

@Serializable
private data class EspnTeamsCachePayload(
    val version: Int = EspnSportsDirectory.CACHE_SCHEMA_VERSION,
    val fetchedAtMs: Long = 0L,
    val teams: List<EspnTeam> = emptyList(),
)

data class SportsCountryOption(
    val code: String,
    val nameEn: String,
    val nameFr: String,
    val keywords: List<String>,
)

/**
 * Fetches and caches pro sports team directories and logos from ESPN's keyless public JSON API:
 * `https://site.api.espn.com/apis/site/v2/sports/{sport}/{league}/teams`
 *
 * - Strictly aligned with Andromeda's 5 team sports: Hockey, Basketball, Football (NFL/CFL),
 *   Baseball, and Soccer.
 * - Persists results locally via [TextFileStore] with a 7-day TTL so Settings & Live Sports
 *   team pickers open instantaneously without hammering ESPN.
 */
class EspnSportsDirectory(
    private val cacheStore: TextFileStore = InMemoryFileStore(),
    private val http: HttpClient = createPlatformHttpClient(),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val mutex = Mutex()
    private val athleteMutex = Mutex()
    private val athleteCache = HashMap<String, AthleteVisual>()
    private var memoryTeams: List<EspnTeam> = emptyList()
    private var memoryFetchedAtMs: Long = 0L

    private data class LeagueSpec(
        val sportId: String,
        val espnSport: String,
        val espnLeague: String,
        val leagueLabel: String,
        val defaultCountryCode: String,
    )

    fun readCachedSnapshotImmediate(): List<EspnTeam> {
        if (memoryTeams.isNotEmpty()) return memoryTeams
        val raw = runCatching { cacheStore.readText() }.getOrNull() ?: return emptyList()
        val parsed = runCatching { json.decodeFromString<EspnTeamsCachePayload>(raw) }.getOrNull()
            ?: return emptyList()
        if (parsed.version == CACHE_SCHEMA_VERSION && parsed.teams.isNotEmpty()) {
            memoryTeams = parsed.teams
            memoryFetchedAtMs = parsed.fetchedAtMs
            return parsed.teams
        }
        return emptyList()
    }

    suspend fun loadTeams(forceRefresh: Boolean = false): List<EspnTeam> = withContext(Dispatchers.Default) {
        mutex.withLock {
            val now = currentTimeMillis()
            if (memoryTeams.isEmpty()) {
                readCachedSnapshotImmediate()
            }
            val cacheFresh = memoryTeams.isNotEmpty() &&
                memoryFetchedAtMs > 0L &&
                (now - memoryFetchedAtMs) < CACHE_TTL_MS
            if (!forceRefresh && cacheFresh) {
                return@withLock memoryTeams
            }

            val fetched = coroutineScope {
                LEAGUE_SPECS.map { spec ->
                    async { runCatching { fetchLeagueTeams(spec) }.getOrDefault(emptyList()) }
                }.awaitAll().flatten()
            }

            if (fetched.isNotEmpty()) {
                // Keep domestic league entries ahead of UEFA Champions/Europa League duplicates
                val deduped = fetched
                    .filter { it.logoUrl.startsWith("http") && it.displayName.isNotBlank() }
                    .distinctBy { "${it.sportId.lowercase()}::${normalizeSearchText(it.displayName)}" }
                    .distinctBy { it.id }
                    .sortedWith(
                        compareBy<EspnTeam>(
                            { UserPreferences.ALLOWED_LIVE_SPORTS.indexOf(it.sportId).let { idx -> if (idx < 0) 99 else idx } },
                            { it.league },
                            { it.displayName.lowercase() },
                        ),
                    )
                memoryTeams = deduped
                memoryFetchedAtMs = now
                runCatching {
                    cacheStore.writeText(
                        json.encodeToString(
                            EspnTeamsCachePayload(
                                version = CACHE_SCHEMA_VERSION,
                                fetchedAtMs = now,
                                teams = deduped,
                            ),
                        ),
                    )
                }
                return@withLock deduped
            }

            memoryTeams
        }
    }

    /**
     * Resolves an athlete's official headshot & nationality flag for individual sports
     * (MMA, Boxing, Tennis, Motorsports) using ESPN's public athlete search API with a
     * Wikipedia REST summary portrait fallback, cached in-memory per session.
     */
    suspend fun resolveAthleteVisual(rawName: String, sportId: String? = null): AthleteVisual =
        withContext(Dispatchers.Default) {
            val cleanName = rawName.trim()
                .replace(Regex("""\s*\([^)]*\)\s*"""), " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
            val monogram = computeMonogram(cleanName)
            if (cleanName.length < 2) {
                return@withContext AthleteVisual(displayName = cleanName, monogram = monogram)
            }
            val cacheKey = "${sportId.orEmpty().lowercase()}::${normalizeSearchText(cleanName)}"
            athleteMutex.withLock {
                athleteCache[cacheKey]?.let { return@withContext it }
            }

            var photoUrl: String? = null
            var flagUrl: String? = null

            // 1. ESPN public athlete search API -> transparent PNG headshot + country flag
            val espnSearchUrl =
                "https://site.web.api.espn.com/apis/common/v3/search?limit=5&type=player&query=${urlEncode(cleanName)}"
            val espnBody = runCatching {
                val resp = http.get(espnSearchUrl) {
                    header("Accept", "application/json")
                    header("User-Agent", "Andromeda/2.0")
                }
                if (resp.status.isSuccess()) resp.bodyAsText() else null
            }.getOrNull()

            if (!espnBody.isNullOrBlank()) {
                val items = runCatching {
                    json.parseToJsonElement(espnBody).jsonObject["items"]?.jsonArray
                }.getOrNull().orEmpty()
                val preferredSports = when (sportId) {
                    UserPreferences.SPORT_MMA_BOXING -> setOf("mma", "boxing")
                    UserPreferences.SPORT_TENNIS -> setOf("tennis")
                    UserPreferences.SPORT_MOTORSPORTS -> setOf("racing")
                    else -> emptySet()
                }
                val normTarget = normalizeSearchText(cleanName)
                val targetLast = normTarget.substringAfterLast(' ')
                val picked = items.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
                    .sortedByDescending { obj ->
                        val itemSport = obj["sport"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
                        val itemName = normalizeSearchText(obj["displayName"]?.jsonPrimitive?.contentOrNull.orEmpty())
                        var score = 0
                        if (itemSport in preferredSports) score += 100
                        if (itemName == normTarget) score += 80
                        else if (targetLast.length >= 3 && itemName.endsWith(targetLast)) score += 40
                        score
                    }
                    .firstOrNull { obj ->
                        val itemSport = obj["sport"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
                        val itemName = normalizeSearchText(obj["displayName"]?.jsonPrimitive?.contentOrNull.orEmpty())
                        val sportOk = preferredSports.isEmpty() || itemSport in preferredSports
                        val nameOk = itemName == normTarget ||
                            (targetLast.length >= 4 && containsWordPhrase(itemName, targetLast))
                        sportOk && nameOk
                    }

                if (picked != null) {
                    val aid = picked["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val espnSport = picked["sport"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase().orEmpty()
                    flagUrl = picked["flag"]?.jsonObject?.get("href")?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.startsWith("http") }
                    if (aid.isNotBlank() && espnSport in setOf("mma", "tennis", "boxing", "racing")) {
                        val candidateHeadshot = "https://a.espncdn.com/i/headshots/$espnSport/players/full/$aid.png"
                        val exists = runCatching {
                            http.get(candidateHeadshot) {
                                header("User-Agent", "Andromeda/2.0")
                            }.status.isSuccess()
                        }.getOrDefault(false)
                        if (exists) photoUrl = candidateHeadshot
                    }
                }
            }

            // 2. Wikipedia REST Summary API fallback (covers boxers, WWE/AEW, non-UFC fighters, etc.)
            if (photoUrl == null && cleanName.contains(' ')) {
                val wikiSlug = urlEncode(cleanName.replace(' ', '_'))
                val wikiUrl = "https://en.wikipedia.org/api/rest_v1/page/summary/$wikiSlug"
                val wikiBody = runCatching {
                    val resp = http.get(wikiUrl) {
                        header("Accept", "application/json")
                        header("User-Agent", "Andromeda/2.0 (https://github.com/Frvnch/andromeda)")
                    }
                    if (resp.status.isSuccess()) resp.bodyAsText() else null
                }.getOrNull()
                if (!wikiBody.isNullOrBlank()) {
                    val wikiObj = runCatching { json.parseToJsonElement(wikiBody).jsonObject }.getOrNull()
                    val desc = wikiObj?.get("description")?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
                    val looksAthlete = desc.isBlank() || listOf(
                        "boxer", "fighter", "martial artist", "wrestler", "tennis", "driver", "racer",
                        "athlete", "youtuber", "kickboxer", "heavyweight", "welterweight", "lightweight",
                        "middleweight", "featherweight", "bantamweight", "flyweight", "sports",
                    ).any { desc.contains(it) }
                    if (looksAthlete) {
                        photoUrl = wikiObj?.get("thumbnail")?.jsonObject?.get("source")?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.startsWith("http") }
                    }
                }
            }

            val resolved = AthleteVisual(
                displayName = cleanName,
                monogram = monogram,
                photoUrl = photoUrl,
                flagUrl = flagUrl,
            )
            athleteMutex.withLock {
                athleteCache[cacheKey] = resolved
            }
            resolved
        }

    private suspend fun fetchLeagueTeams(spec: LeagueSpec): List<EspnTeam> {
        val url = "https://site.api.espn.com/apis/site/v2/sports/${spec.espnSport}/${spec.espnLeague}/teams?limit=500"
        val body = try {
            val resp = http.get(url) {
                header("Accept", "application/json")
                header("User-Agent", "Andromeda/2.0")
            }
            if (resp.status.isSuccess()) resp.bodyAsText() else null
        } catch (_: Throwable) {
            null
        } ?: return emptyList()

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val sportsArr = root["sports"]?.jsonArray ?: return emptyList()
        val out = ArrayList<EspnTeam>()

        for (sportEl in sportsArr) {
            val leaguesArr = sportEl.jsonObject["leagues"]?.jsonArray ?: continue
            for (leagueEl in leaguesArr) {
                val teamsArr = leagueEl.jsonObject["teams"]?.jsonArray ?: continue
                for (entryEl in teamsArr) {
                    val t = entryEl.jsonObject["team"]?.jsonObject ?: entryEl.jsonObject
                    val rawId = t["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
                    val displayName = t["displayName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    if (displayName.isBlank()) continue
                    val shortName = t["shortDisplayName"]?.jsonPrimitive?.contentOrNull?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?: t["name"]?.jsonPrimitive?.contentOrNull?.trim()
                        ?: displayName
                    val location = t["location"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val abbr = t["abbreviation"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    val logos = t["logos"]?.jsonArray
                    val logoUrl = pickBestLogoUrl(logos) ?: continue
                    val darkLogoUrl = pickDarkLogoUrl(logos).orEmpty()
                    val primaryColorHex = normalizeHexColor(t["color"]?.jsonPrimitive?.contentOrNull)
                    val alternateColorHex = normalizeHexColor(t["alternateColor"]?.jsonPrimitive?.contentOrNull)

                    val countryCode = inferTeamCountryCode(
                        spec = spec,
                        displayName = displayName,
                        location = location,
                        abbreviation = abbr,
                    )

                    out.add(
                        EspnTeam(
                            id = "${spec.sportId}::${spec.espnLeague}::$rawId",
                            sportId = spec.sportId,
                            league = spec.leagueLabel,
                            leagueSlug = spec.espnLeague,
                            displayName = displayName,
                            shortName = shortName,
                            location = location,
                            abbreviation = abbr,
                            logoUrl = logoUrl,
                            countryCode = countryCode,
                            primaryColorHex = primaryColorHex,
                            alternateColorHex = alternateColorHex,
                            darkLogoUrl = darkLogoUrl,
                        ),
                    )
                }
            }
        }
        return out
    }

    private fun pickBestLogoUrl(logos: kotlinx.serialization.json.JsonArray?): String? {
        if (logos == null || logos.isEmpty()) return null
        var bestDefault: String? = null
        var fallback: String? = null
        for (el in logos) {
            val obj = el.jsonObject
            val href = obj["href"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
            if (!href.startsWith("http")) continue
            if (fallback == null) fallback = href
            val rels = obj["rel"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull?.lowercase() }.orEmpty()
            if ("default" in rels && "full" in rels) return href
            if ("default" in rels && bestDefault == null) bestDefault = href
        }
        return bestDefault ?: fallback
    }

    private fun pickDarkLogoUrl(logos: kotlinx.serialization.json.JsonArray?): String? {
        if (logos == null || logos.isEmpty()) return null
        var darkFallback: String? = null
        for (el in logos) {
            val obj = el.jsonObject
            val href = obj["href"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
            if (!href.startsWith("http")) continue
            val rels = obj["rel"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull?.lowercase() }.orEmpty()
            if ("dark" in rels && "full" in rels) return href
            if ("dark" in rels && darkFallback == null) darkFallback = href
        }
        return darkFallback
    }

    private fun normalizeHexColor(raw: String?): String {
        val clean = raw?.trim()?.removePrefix("#")?.uppercase().orEmpty()
        return if (clean.length == 6 && clean.all { it in '0'..'9' || it in 'A'..'F' }) clean else ""
    }

    private fun inferTeamCountryCode(
        spec: LeagueSpec,
        displayName: String,
        location: String,
        abbreviation: String,
    ): String {
        val norm = normalizeSearchText("$displayName $location")
        if (spec.espnLeague in NORTH_AMERICAN_MIXED_LEAGUES) {
            if (CANADIAN_PRO_CITIES.any { norm.contains(it) }) return "CA"
            return "US"
        }
        if (spec.espnLeague == "fifa.world") {
            for (c in COUNTRY_OPTIONS) {
                if (c.keywords.any { kw -> norm == kw || norm.startsWith("$kw ") || norm.contains(" $kw") }) {
                    return c.code
                }
            }
        }
        return spec.defaultCountryCode
    }

    companion object {
        internal const val CACHE_SCHEMA_VERSION = 3
        private const val CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L

        private val NORTH_AMERICAN_MIXED_LEAGUES = setOf("nhl", "nba", "wnba", "mlb", "usa.1")

        private val CANADIAN_PRO_CITIES = listOf(
            "montreal",
            "toronto",
            "ottawa",
            "winnipeg",
            "calgary",
            "edmonton",
            "vancouver",
            "quebec",
            "canadiens",
            "maple leafs",
            "raptors",
            "blue jays",
            "whitecaps",
            "cf montreal",
        )

        private val LEAGUE_SPECS = listOf(
            // Hockey (NHL + International countries handled via COUNTRY_ENTITIES)
            LeagueSpec(UserPreferences.SPORT_HOCKEY, "hockey", "nhl", "NHL", "US"),
            // Basketball (NBA / WNBA)
            LeagueSpec(UserPreferences.SPORT_BASKETBALL, "basketball", "nba", "NBA", "US"),
            LeagueSpec(UserPreferences.SPORT_BASKETBALL, "basketball", "wnba", "WNBA", "US"),
            // Football (American Football: NFL / CFL)
            LeagueSpec(UserPreferences.SPORT_FOOTBALL, "football", "nfl", "NFL", "US"),
            LeagueSpec(UserPreferences.SPORT_FOOTBALL, "football", "cfl", "CFL", "CA"),
            // Baseball (MLB)
            LeagueSpec(UserPreferences.SPORT_BASEBALL, "baseball", "mlb", "MLB", "US"),
            // Soccer (Major Leagues + UEFA Champions/Europa League + FIFA World Cup)
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "eng.1", "Premier League", "GB"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "esp.1", "La Liga", "ES"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "ita.1", "Serie A", "IT"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "ger.1", "Bundesliga", "DE"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "fra.1", "Ligue 1", "FR"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "usa.1", "MLS", "US"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "uefa.champions", "Champions League", "EU"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "uefa.europa", "Europa League", "EU"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "fifa.world", "FIFA World Cup", "INTL"),
        )

        /**
         * Comprehensive international/Olympic country directory powered by FlagCDN (`flagcdn.com/w320/{iso2}.png`)
         * with official national jersey/flag primary & alternate colors for uniform Country vs Country
         * broadcast thumbnails across Hockey, Basketball, Soccer, Baseball, and Olympics.
         */
        val COUNTRY_ENTITIES: List<SportsCountryEntity> = listOf(
            SportsCountryEntity("ca", "CAN", "Canada", "D80621", "111111", listOf("canada", "team canada", "can")),
            SportsCountryEntity("us", "USA", "United States", "002868", "BF0A30", listOf("united states", "usa", "u s a", "team usa", "usmnt", "uswnt")),
            SportsCountryEntity("se", "SWE", "Sweden", "006AA7", "FECC02", listOf("sweden", "sverige", "tre kronor", "swe")),
            SportsCountryEntity("fi", "FIN", "Finland", "003580", "1F4E8C", listOf("finland", "suomi", "fin")),
            SportsCountryEntity("cz", "CZE", "Czechia", "11457E", "D7141A", listOf("czechia", "czech republic", "czech", "cze")),
            SportsCountryEntity("sk", "SVK", "Slovakia", "0B4EA2", "EE1C25", listOf("slovakia", "svk")),
            SportsCountryEntity("ch", "SUI", "Switzerland", "D52B1E", "7A1410", listOf("switzerland", "suisse", "schweiz", "sui")),
            SportsCountryEntity("de", "GER", "Germany", "1D1D21", "DD0000", listOf("germany", "deutschland", "ger")),
            SportsCountryEntity("fr", "FRA", "France", "002395", "ED2939", listOf("france", "les bleus", "fra")),
            SportsCountryEntity("gb-eng", "ENG", "England", "C8102E", "012169", listOf("england", "eng")),
            SportsCountryEntity("gb-sct", "SCO", "Scotland", "005EB8", "0A2240", listOf("scotland", "sco")),
            SportsCountryEntity("gb-wls", "WAL", "Wales", "C8102E", "00AB39", listOf("wales", "wal")),
            SportsCountryEntity("gb", "GBR", "Great Britain", "012169", "C8102E", listOf("great britain", "united kingdom", "team gb", "gbr")),
            SportsCountryEntity("ie", "IRL", "Ireland", "169B62", "FF883E", listOf("ireland", "republic of ireland", "irl")),
            SportsCountryEntity("es", "ESP", "Spain", "AA151B", "F1BF00", listOf("spain", "espana", "esp")),
            SportsCountryEntity("it", "ITA", "Italy", "0064AA", "009246", listOf("italy", "italia", "ita")),
            SportsCountryEntity("pt", "POR", "Portugal", "006600", "FF0000", listOf("portugal", "por")),
            SportsCountryEntity("nl", "NED", "Netherlands", "F36C21", "21468B", listOf("netherlands", "holland", "ned")),
            SportsCountryEntity("be", "BEL", "Belgium", "E30613", "222226", listOf("belgium", "belgique", "bel")),
            SportsCountryEntity("dk", "DEN", "Denmark", "C60C30", "7C081E", listOf("denmark", "danmark", "den")),
            SportsCountryEntity("no", "NOR", "Norway", "BA0C2F", "00205B", listOf("norway", "norge", "nor")),
            SportsCountryEntity("at", "AUT", "Austria", "ED2939", "242429", listOf("austria", "osterreich", "aut")),
            SportsCountryEntity("lv", "LAT", "Latvia", "9E3039", "5E1B22", listOf("latvia", "lat")),
            SportsCountryEntity("pl", "POL", "Poland", "DC143C", "7A0C22", listOf("poland", "polska", "pol")),
            SportsCountryEntity("hr", "CRO", "Croatia", "FF0000", "171796", listOf("croatia", "hrvatska", "cro")),
            SportsCountryEntity("rs", "SRB", "Serbia", "C6363C", "0C4076", listOf("serbia", "srb")),
            SportsCountryEntity("ua", "UKR", "Ukraine", "0057B7", "FFD700", listOf("ukraine", "ukr")),
            SportsCountryEntity("ru", "RUS", "Russia", "D52B1E", "0039A6", listOf("russia", "rus")),
            SportsCountryEntity("kz", "KAZ", "Kazakhstan", "00AFCA", "FEC50C", listOf("kazakhstan", "kaz")),
            SportsCountryEntity("si", "SLO", "Slovenia", "005DA4", "ED1C24", listOf("slovenia", "slo")),
            SportsCountryEntity("hu", "HUN", "Hungary", "CE2939", "477050", listOf("hungary", "hun")),
            SportsCountryEntity("ro", "ROU", "Romania", "002B7F", "FCD116", listOf("romania", "rou")),
            SportsCountryEntity("gr", "GRE", "Greece", "0D5EAF", "0A3A6E", listOf("greece", "gre")),
            SportsCountryEntity("tr", "TUR", "Turkey", "E30A17", "7F050D", listOf("turkey", "turkiye", "tur")),
            SportsCountryEntity("br", "BRA", "Brazil", "009C3B", "FFDF00", listOf("brazil", "brasil", "bra")),
            SportsCountryEntity("ar", "ARG", "Argentina", "75AADB", "1A3E6B", listOf("argentina", "arg")),
            SportsCountryEntity("mx", "MEX", "Mexico", "006847", "CE1126", listOf("mexico", "mex")),
            SportsCountryEntity("uy", "URU", "Uruguay", "0038A8", "5CBFEB", listOf("uruguay", "uru")),
            SportsCountryEntity("co", "COL", "Colombia", "FCD116", "003893", listOf("colombia", "col")),
            SportsCountryEntity("cl", "CHI", "Chile", "D52B1E", "0039A6", listOf("chile", "chi")),
            SportsCountryEntity("ec", "ECU", "Ecuador", "034EA2", "FFD100", listOf("ecuador", "ecu")),
            SportsCountryEntity("pe", "PER", "Peru", "D91023", "7D0A15", listOf("peru", "per")),
            SportsCountryEntity("py", "PAR", "Paraguay", "D52B1E", "0038A8", listOf("paraguay", "par")),
            SportsCountryEntity("ve", "VEN", "Venezuela", "7A172B", "00247D", listOf("venezuela", "ven")),
            SportsCountryEntity("cr", "CRC", "Costa Rica", "002B7F", "CE1126", listOf("costa rica", "crc")),
            SportsCountryEntity("pa", "PAN", "Panama", "DA121A", "072357", listOf("panama", "pan")),
            SportsCountryEntity("jm", "JAM", "Jamaica", "009B3A", "FED100", listOf("jamaica", "jam")),
            SportsCountryEntity("jp", "JPN", "Japan", "002F6C", "BC002D", listOf("japan", "jpn")),
            SportsCountryEntity("kr", "KOR", "South Korea", "CD2E3A", "0047A0", listOf("south korea", "korea republic", "korea", "kor")),
            SportsCountryEntity("cn", "CHN", "China", "DE2910", "8E1A0A", listOf("china", "china pr", "chn")),
            SportsCountryEntity("au", "AUS", "Australia", "00843D", "FFCD00", listOf("australia", "aus")),
            SportsCountryEntity("nz", "NZL", "New Zealand", "16161A", "00247D", listOf("new zealand", "nzl")),
            SportsCountryEntity("za", "RSA", "South Africa", "007749", "FFB81C", listOf("south africa", "rsa")),
            SportsCountryEntity("ma", "MAR", "Morocco", "C1272D", "006233", listOf("morocco", "mar")),
            SportsCountryEntity("sn", "SEN", "Senegal", "00853F", "E31B23", listOf("senegal", "sen")),
            SportsCountryEntity("eg", "EGY", "Egypt", "CE1126", "1F1F24", listOf("egypt", "egy")),
            SportsCountryEntity("ng", "NGA", "Nigeria", "008751", "004D2E", listOf("nigeria", "nga")),
            SportsCountryEntity("ci", "CIV", "Ivory Coast", "F77F00", "009E60", listOf("ivory coast", "cote d ivoire", "civ")),
            SportsCountryEntity("cm", "CMR", "Cameroon", "007A5E", "CE1126", listOf("cameroon", "cmr")),
            SportsCountryEntity("gh", "GHA", "Ghana", "CE1126", "006B3F", listOf("ghana", "gha")),
            SportsCountryEntity("dz", "ALG", "Algeria", "006233", "D21034", listOf("algeria", "alg")),
            SportsCountryEntity("tn", "TUN", "Tunisia", "E70013", "8A000B", listOf("tunisia", "tun")),
            SportsCountryEntity("sa", "KSA", "Saudi Arabia", "006C35", "004220", listOf("saudi arabia", "ksa")),
            SportsCountryEntity("qa", "QAT", "Qatar", "8A1538", "4D0B1F", listOf("qatar", "qat")),
            SportsCountryEntity("ir", "IRN", "Iran", "239F40", "DA0000", listOf("iran", "irn")),
            SportsCountryEntity("pr", "PUR", "Puerto Rico", "0050F0", "ED0000", listOf("puerto rico", "pur")),
            SportsCountryEntity("do", "DOM", "Dominican Republic", "002D62", "CE1126", listOf("dominican republic", "dom")),
            SportsCountryEntity("cu", "CUB", "Cuba", "002A8F", "CF142B", listOf("cuba", "cub")),
            SportsCountryEntity("tw", "TPE", "Chinese Taipei", "000095", "FE0000", listOf("chinese taipei", "taiwan", "tpe")),
            SportsCountryEntity("is", "ISL", "Iceland", "02529C", "DC1E35", listOf("iceland", "isl")),
            SportsCountryEntity("lt", "LTU", "Lithuania", "006A44", "C1272D", listOf("lithuania", "ltu")),
            SportsCountryEntity("ee", "EST", "Estonia", "0072CE", "1C1C22", listOf("estonia", "est")),
            SportsCountryEntity("il", "ISR", "Israel", "0038B8", "002270", listOf("israel", "isr")),
        )

        val COUNTRY_OPTIONS = listOf(
            SportsCountryOption("CA", "Canada", "Canada", listOf("canada", "canadian", "canadien", "montreal", "toronto", "vancouver", "ottawa", "calgary", "edmonton", "winnipeg", "quebec", "cfl")),
            SportsCountryOption("US", "United States", "États-Unis", listOf("united states", "usa", "usmnt", "uswnt", "team usa")),
            SportsCountryOption("FR", "France", "France", listOf("france", "french", "ligue 1", "psg", "paris saint-germain", "marseille", "lyon", "monaco", "lille")),
            SportsCountryOption("GB", "United Kingdom", "Royaume-Uni", listOf("united kingdom", "england", "scotland", "wales", "premier league", "manchester", "liverpool", "arsenal", "chelsea", "tottenham")),
            SportsCountryOption("ES", "Spain", "Espagne", listOf("spain", "espana", "la liga", "real madrid", "barcelona", "atletico madrid", "sevilla", "valencia")),
            SportsCountryOption("DE", "Germany", "Allemagne", listOf("germany", "deutschland", "bundesliga", "bayern", "dortmund", "leipzig", "leverkusen")),
            SportsCountryOption("IT", "Italy", "Italie", listOf("italy", "italia", "serie a", "juventus", "ac milan", "inter milan", "napoli", "roma", "lazio")),
            SportsCountryOption("MX", "Mexico", "Mexique", listOf("mexico", "mexican", "liga mx", "guadalajara", "club america", "monterrey", "tigres", "cruz azul")),
            SportsCountryOption("BR", "Brazil", "Brésil", listOf("brazil", "brasil", "brasileirao", "flamengo", "palmeiras", "corinthians", "sao paulo", "santos")),
            SportsCountryOption("AR", "Argentina", "Argentine", listOf("argentina", "boca juniors", "river plate", "racing club", "independiente")),
            SportsCountryOption("NL", "Netherlands", "Pays-Bas", listOf("netherlands", "holland", "dutch", "eredivisie", "ajax", "psv", "feyenoord")),
            SportsCountryOption("PT", "Portugal", "Portugal", listOf("portugal", "primeira liga", "benfica", "porto", "sporting cp")),
            SportsCountryOption("BE", "Belgium", "Belgique", listOf("belgium", "belgique", "anderlecht", "club brugge")),
            SportsCountryOption("CH", "Switzerland", "Suisse", listOf("switzerland", "suisse", "young boys", "basel")),
            SportsCountryOption("AU", "Australia", "Australie", listOf("australia", "aussie")),
            SportsCountryOption("JP", "Japan", "Japon", listOf("japan", "japon")),
        )

        private val GENERIC_TOKENS = setOf(
            "fc", "cf", "sc", "ac", "as", "rc", "cd", "ud", "sd", "sv", "bv", "vfb", "vfl", "tsg",
            "city", "united", "real", "inter", "sporting", "athletic", "atletico", "club", "racing",
            "olympique", "stade", "union", "dynamo", "galaxy", "new", "los", "san", "saint", "st",
            "de", "la", "el", "al", "fc", "red", "blue", "white", "black", "gold", "golden", "royal",
            "state", "york", "angeles", "bay", "north", "south", "east", "west", "central", "metro",
        )

        private val TEAM_ALIASES: Map<String, List<String>> = mapOf(
            "montreal canadiens" to listOf("habs", "canadiens de montreal", "ch"),
            "toronto maple leafs" to listOf("leafs"),
            "ottawa senators" to listOf("sens"),
            "washington capitals" to listOf("caps"),
            "pittsburgh penguins" to listOf("pens"),
            "colorado avalanche" to listOf("avs"),
            "tampa bay lightning" to listOf("bolts"),
            "utah mammoth" to listOf("utah hockey club", "utah hc", "mammoth"),
            "st louis blues" to listOf("st. louis blues", "blues"),
            "golden state warriors" to listOf("dubs"),
            "philadelphia 76ers" to listOf("sixers"),
            "dallas mavericks" to listOf("mavs"),
            "minnesota timberwolves" to listOf("wolves"),
            "san francisco 49ers" to listOf("niners"),
            "tampa bay buccaneers" to listOf("bucs"),
            "new england patriots" to listOf("pats"),
            "paris saint-germain" to listOf("psg", "paris sg"),
            "olympique de marseille" to listOf("marseille", "om"),
            "olympique lyonnais" to listOf("lyon", "ol"),
            "as monaco" to listOf("monaco"),
            "manchester united" to listOf("man utd", "man united"),
            "manchester city" to listOf("man city"),
            "newcastle united" to listOf("newcastle"),
            "nottingham forest" to listOf("forest"),
            "west ham united" to listOf("west ham"),
            "brighton hove albion" to listOf("brighton"),
            "aston villa" to listOf("villa"),
            "tottenham hotspur" to listOf("spurs", "tottenham"),
            "fc barcelona" to listOf("barca", "barcelona"),
            "athletic club" to listOf("athletic bilbao", "bilbao"),
            "real betis" to listOf("betis"),
            "real sociedad" to listOf("sociedad"),
            "celta vigo" to listOf("celta", "celta de vigo"),
            "bayern munich" to listOf("fc bayern", "bayern munchen"),
            "borussia dortmund" to listOf("bvb", "dortmund"),
            "bayer leverkusen" to listOf("leverkusen"),
            "rb leipzig" to listOf("leipzig"),
            "eintracht frankfurt" to listOf("frankfurt"),
            "atletico madrid" to listOf("atleti", "atletico de madrid"),
            "inter milan" to listOf("internazionale", "inter"),
            "ac milan" to listOf("milan"),
            "as roma" to listOf("roma"),
            "ss lazio" to listOf("lazio"),
            "ssc napoli" to listOf("napoli"),
            "juventus" to listOf("juve"),
            "wolverhampton wanderers" to listOf("wolves"),
            "cf montreal" to listOf("montreal impact", "impact de montreal"),
            "toronto fc" to listOf("tfc"),
            "vancouver whitecaps" to listOf("whitecaps"),
        )

        fun countryOptionFor(code: String?): SportsCountryOption? =
            code?.let { c -> COUNTRY_OPTIONS.firstOrNull { it.code.equals(c, ignoreCase = true) } }

        fun countryDisplayName(code: String?, isFrench: Boolean): String? {
            val opt = countryOptionFor(code) ?: return null
            return if (isFrench) opt.nameFr else opt.nameEn
        }

        fun matchesQuery(team: EspnTeam, rawQuery: String): Boolean {
            val q = normalizeSearchText(rawQuery)
            if (q.isBlank()) return true
            val hay = normalizeSearchText("${team.displayName} ${team.shortName} ${team.location} ${team.abbreviation} ${team.league} ${team.sportId}")
            if (hay.contains(q)) return true
            val aliases = TEAM_ALIASES[normalizeSearchText(team.displayName)].orEmpty()
            return aliases.any { it.contains(q) }
        }

        fun matchesEvent(team: EspnTeam, event: MediaItem): Boolean {
            if (!event.sportCategory.equals(team.sportId, ignoreCase = true)) return false
            val text = normalizeSearchText("${event.title} ${event.overview}")
            if (text.isBlank()) return false

            val fullNorm = normalizeSearchText(team.displayName)
            if (fullNorm.length >= 4 && containsWordPhrase(text, fullNorm)) return true

            val shortNorm = normalizeSearchText(team.shortName)
            if (shortNorm.length >= 4 && shortNorm !in GENERIC_TOKENS && containsWordPhrase(text, shortNorm)) {
                return true
            }

            val locNorm = normalizeSearchText(team.location)
            // For soccer clubs like "Arsenal", "Liverpool", "Chelsea", "Juventus", location == club name
            if (team.sportId == UserPreferences.SPORT_SOCCER &&
                locNorm.length >= 5 &&
                locNorm !in GENERIC_TOKENS &&
                containsWordPhrase(text, locNorm)
            ) {
                return true
            }

            TEAM_ALIASES[fullNorm]?.forEach { alias ->
                if (alias.length >= 3 && containsWordPhrase(text, alias)) return true
            }

            // Abbreviation match in score/matchup titles like "MTL vs BOS" or "LAL @ GSW"
            val abbr = team.abbreviation.trim().uppercase()
            if (abbr.length >= 3) {
                val abbrRegex = Regex("""(?<![A-Z0-9])${Regex.escape(abbr)}(?![A-Z0-9])""")
                if (abbrRegex.containsMatchIn(event.title)) return true
            }

            return false
        }

        fun matchesCountryEvent(
            countryCode: String,
            event: MediaItem,
            sportTeams: List<EspnTeam>,
        ): Boolean {
            val countryTeams = sportTeams.filter { it.countryCode.equals(countryCode, ignoreCase = true) }
            if (countryTeams.any { matchesEvent(it, event) }) return true

            val option = countryOptionFor(countryCode) ?: return false
            val text = normalizeSearchText("${event.title} ${event.overview}")
            return option.keywords.any { kw -> kw.length >= 3 && containsWordPhrase(text, kw) }
        }

        private val EVENT_SIDE_SPLIT_REGEX = Regex("""\s+(?:vs\.?|v\.?|at|@)\s+""", RegexOption.IGNORE_CASE)
        private val COUNTRY_NOISE_TOKENS_REGEX = Regex(
            """\b(team|men|mens|women|womens|w|u17|u18|u19|u20|u21|u23|olympic|olympics|xi|national|iihf|fiba|fifa)\b""",
            RegexOption.IGNORE_CASE,
        )

        fun splitMatchupSides(rawTitle: String): Pair<String, String>? {
            val cleanTitle = LiveSportsProvider.cleanEventTitle(rawTitle)
                .replace(Regex("""^(?:nhl|nba|wnba|nfl|cfl|mlb|ufc|mma|boxing|wwe|aew|f1|mls|epl|ucl|uel|iihf|fiba|atp|wta)\s*[:\-–—|]\s*""", RegexOption.IGNORE_CASE), "")
                .trim()
            val sides = cleanTitle.split(EVENT_SIDE_SPLIT_REGEX)
            if (sides.size != 2) return null
            val left = sides[0].trim()
            val right = sides[1].trim()
            if (left.isBlank() || right.isBlank()) return null
            return left to right
        }

        fun computeMonogram(name: String): String {
            val words = name.trim()
                .split(Regex("""[\s\-']+"""))
                .filter { it.isNotBlank() && it.first().isLetterOrDigit() }
            return when {
                words.isEmpty() -> "?"
                words.size == 1 -> words[0].take(2).uppercase()
                else -> "${words.first().first()}${words.last().first()}".uppercase()
            }
        }

        fun matchCountrySide(rawSide: String): SportsCountryEntity? {
            val cleaned = normalizeSearchText(rawSide.replace(COUNTRY_NOISE_TOKENS_REGEX, " "))
            if (cleaned.isBlank()) return null
            // Exact match on displayName or alias (avoids false positives like "Montreal Canadiens" matching Canada)
            for (c in COUNTRY_ENTITIES) {
                val dn = normalizeSearchText(c.displayName)
                if (cleaned == dn) return c
                if (c.aliases.any { cleaned == it }) return c
            }
            return null
        }

        /**
         * Matches Country vs Country matchups (e.g. "Canada vs Sweden", "Team USA vs Finland U20",
         * "France vs Argentina") in exact Left-vs-Right order so FlagCDN flags and national colors
         * render in the uniform Andromeda 50/50 split broadcast thumbnail.
         */
        fun matchedCountryPairForTitle(rawTitle: String): Pair<SportsCountryEntity?, SportsCountryEntity?> {
            val (leftRaw, rightRaw) = splitMatchupSides(rawTitle) ?: return null to null
            val left = matchCountrySide(leftRaw)
            val right = matchCountrySide(rightRaw)
            if (left != null && right != null && left.iso2 != right.iso2) {
                return left to right
            }
            return null to null
        }

        fun matchedCountryPairForEvent(event: MediaItem): Pair<SportsCountryEntity?, SportsCountryEntity?> =
            matchedCountryPairForTitle(event.title)

        fun leagueLogoUrlFor(
            leagueSlug: String?,
            leagueLabel: String? = null,
            sportId: String? = null,
            eventTitle: String = "",
            eventOverview: String = "",
        ): String? {
            val slug = leagueSlug?.trim()?.lowercase().orEmpty()
            val label = leagueLabel?.trim()?.lowercase().orEmpty()
            val contextLower = "$label $eventTitle $eventOverview".lowercase()
            return when {
                slug == "nhl" || label == "nhl" -> "https://a.espncdn.com/i/teamlogos/leagues/500-dark/nhl.png"
                slug == "nba" || label == "nba" -> "https://a.espncdn.com/i/teamlogos/leagues/500-dark/nba.png"
                slug == "wnba" || label == "wnba" -> "https://a.espncdn.com/i/teamlogos/leagues/500-dark/wnba.png"
                slug == "nfl" || label == "nfl" -> "https://a.espncdn.com/i/teamlogos/leagues/500-dark/nfl.png"
                slug == "mlb" || label == "mlb" -> "https://a.espncdn.com/i/teamlogos/leagues/500-dark/mlb.png"
                slug == "usa.1" || label == "mls" -> "https://a.espncdn.com/i/teamlogos/leagues/500/mls.png"
                slug == "eng.1" || label.contains("premier league") -> "https://a.espncdn.com/i/leaguelogos/soccer/500-dark/23.png"
                slug == "esp.1" || label.contains("la liga") -> "https://a.espncdn.com/i/leaguelogos/soccer/500-dark/15.png"
                slug == "ita.1" || label.contains("serie a") -> "https://a.espncdn.com/i/leaguelogos/soccer/500-dark/12.png"
                slug == "ger.1" || label.contains("bundesliga") -> "https://a.espncdn.com/i/leaguelogos/soccer/500-dark/10.png"
                slug == "fra.1" || label.contains("ligue 1") -> "https://a.espncdn.com/i/leaguelogos/soccer/500-dark/9.png"
                slug == "uefa.champions" || contextLower.contains("champions league") || contextLower.contains("ucl") ->
                    "https://a.espncdn.com/i/leaguelogos/soccer/500-dark/2.png"
                slug == "uefa.europa" || contextLower.contains("europa league") || contextLower.contains("uel") ->
                    "https://a.espncdn.com/i/leaguelogos/soccer/500-dark/2310.png"
                contextLower.contains("olympic") ->
                    "https://a.espncdn.com/i/leaguelogos/soccer/500-dark/67.png"
                slug == "fifa.world" || contextLower.contains("world cup") ->
                    "https://a.espncdn.com/i/leaguelogos/soccer/500-dark/4.png"
                contextLower.contains("uefa euro") || Regex("""\beuro\s*20\d{2}\b""").containsMatchIn(contextLower) ->
                    "https://a.espncdn.com/i/leaguelogos/soccer/500/74.png"
                contextLower.contains("copa america") ->
                    "https://a.espncdn.com/i/leaguelogos/soccer/500/83.png"
                contextLower.contains("fiba") ->
                    "https://a.espncdn.com/i/teamlogos/leagues/500/fiba.png"
                contextLower.contains("ufc") ->
                    "https://a.espncdn.com/i/teamlogos/leagues/500/ufc.png"
                Regex("""\bpfl\b""").containsMatchIn(contextLower) ->
                    "https://a.espncdn.com/i/teamlogos/leagues/500-dark/pfl.png"
                Regex("""\b(wwe|smackdown|nxt|wrestlemania|summerslam|royal rumble)\b|\braw\s*#""").containsMatchIn(contextLower) ->
                    "https://a.espncdn.com/i/teamlogos/leagues/500-dark/wwe.png"
                Regex("""\b(aew|dynamite|collision|rampage|all out|double or nothing)\b""").containsMatchIn(contextLower) ->
                    "https://a.espncdn.com/i/teamlogos/leagues/500-dark/aew.png"
                Regex("""\b(f1|formula\s*1|formula\s*one)\b""").containsMatchIn(contextLower) ->
                    "https://a.espncdn.com/i/teamlogos/leagues/500-dark/f1.png"
                sportId.equals(UserPreferences.SPORT_HOCKEY, ignoreCase = true) && contextLower.contains("nhl") ->
                    "https://a.espncdn.com/i/teamlogos/leagues/500-dark/nhl.png"
                sportId.equals(UserPreferences.SPORT_BASKETBALL, ignoreCase = true) && contextLower.contains("nba") ->
                    "https://a.espncdn.com/i/teamlogos/leagues/500-dark/nba.png"
                sportId.equals(UserPreferences.SPORT_FOOTBALL, ignoreCase = true) && contextLower.contains("nfl") ->
                    "https://a.espncdn.com/i/teamlogos/leagues/500-dark/nfl.png"
                sportId.equals(UserPreferences.SPORT_BASEBALL, ignoreCase = true) && contextLower.contains("mlb") ->
                    "https://a.espncdn.com/i/teamlogos/leagues/500-dark/mlb.png"
                else -> null
            }
        }

        private fun scoreTeamMatchInText(team: EspnTeam, rawText: String, normText: String): Int {
            if (normText.isBlank()) return 0
            val fullNorm = normalizeSearchText(team.displayName)
            if (fullNorm.length >= 4 && containsWordPhrase(normText, fullNorm)) {
                return 100 + fullNorm.length
            }
            val shortNorm = normalizeSearchText(team.shortName)
            if (shortNorm.length >= 4 && shortNorm !in GENERIC_TOKENS && containsWordPhrase(normText, shortNorm)) {
                return 80 + shortNorm.length
            }
            val locNorm = normalizeSearchText(team.location)
            if (team.sportId == UserPreferences.SPORT_SOCCER &&
                locNorm.length >= 5 &&
                locNorm !in GENERIC_TOKENS &&
                containsWordPhrase(normText, locNorm)
            ) {
                return 70 + locNorm.length
            }
            var bestAlias = 0
            TEAM_ALIASES[fullNorm]?.forEach { alias ->
                if (alias.length >= 3 && containsWordPhrase(normText, alias)) {
                    bestAlias = maxOf(bestAlias, 75 + alias.length)
                }
            }
            if (bestAlias > 0) return bestAlias
            val abbr = team.abbreviation.trim().uppercase()
            if (abbr.length >= 3) {
                val abbrRegex = Regex("""(?<![A-Z0-9])${Regex.escape(abbr)}(?![A-Z0-9])""")
                if (abbrRegex.containsMatchIn(rawText)) return 50
            }
            return 0
        }

        /**
         * Matches the exact Left vs Right teams from an event title (preserving Left/Right side order)
         * so custom broadcast thumbnails always put Team 1 on the left and Team 2 on the right.
         */
        fun matchedTeamPairForEvent(event: MediaItem, sportTeams: List<EspnTeam>): Pair<EspnTeam?, EspnTeam?> {
            val eligible = sportTeams.filter { it.sportId.equals(event.sportCategory, ignoreCase = true) }
            if (eligible.isEmpty()) return null to null

            val cleanTitle = LiveSportsProvider.cleanEventTitle(event.title)
            val sides = cleanTitle.split(EVENT_SIDE_SPLIT_REGEX)
            if (sides.size == 2) {
                val leftRaw = sides[0].trim()
                val rightRaw = sides[1].trim()
                val leftNorm = normalizeSearchText(leftRaw)
                val rightNorm = normalizeSearchText(rightRaw)

                val leftTeam = eligible
                    .map { it to scoreTeamMatchInText(it, leftRaw, leftNorm) }
                    .filter { it.second > 0 }
                    .maxByOrNull { it.second }
                    ?.first

                val rightTeam = eligible
                    .filter { it.id != leftTeam?.id }
                    .map { it to scoreTeamMatchInText(it, rightRaw, rightNorm) }
                    .filter { it.second > 0 }
                    .maxByOrNull { it.second }
                    ?.first

                if (leftTeam != null || rightTeam != null) {
                    return leftTeam to rightTeam
                }
            }

            // Fallback: scan full title/overview directly
            val fallback = ArrayList<EspnTeam>(2)
            for (team in eligible) {
                if (matchesEvent(team, event)) {
                    fallback.add(team)
                    if (fallback.size >= 2) break
                }
            }
            return fallback.getOrNull(0) to fallback.getOrNull(1)
        }

        fun matchedTeamsForEvent(event: MediaItem, sportTeams: List<EspnTeam>): List<EspnTeam> {
            val pair = matchedTeamPairForEvent(event, sportTeams)
            return listOfNotNull(pair.first, pair.second)
        }

        private fun containsWordPhrase(haystack: String, needle: String): Boolean {
            val regex = Regex("""(?<![a-z0-9])${Regex.escape(needle)}(?![a-z0-9])""")
            return regex.containsMatchIn(haystack)
        }

        fun normalizeSearchText(input: String): String {
            val sb = StringBuilder(input.length)
            for (ch in input.lowercase()) {
                when (ch) {
                    'á', 'à', 'â', 'ä', 'ã', 'å' -> sb.append('a')
                    'é', 'è', 'ê', 'ë' -> sb.append('e')
                    'í', 'ì', 'î', 'ï' -> sb.append('i')
                    'ó', 'ò', 'ô', 'ö', 'õ', 'ø' -> sb.append('o')
                    'ú', 'ù', 'û', 'ü' -> sb.append('u')
                    'ñ' -> sb.append('n')
                    'ç' -> sb.append('c')
                    'ý', 'ÿ' -> sb.append('y')
                    'ß' -> sb.append("ss")
                    else -> if (ch.isLetterOrDigit() || ch == ' ') sb.append(ch) else sb.append(' ')
                }
            }
            return sb.toString().replace(Regex("\\s+"), " ").trim()
        }
    }
}
