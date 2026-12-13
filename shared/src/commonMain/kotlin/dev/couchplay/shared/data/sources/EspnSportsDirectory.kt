package dev.couchplay.shared.data.sources

import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.platform.InMemoryFileStore
import dev.couchplay.shared.platform.TextFileStore
import dev.couchplay.shared.platform.createPlatformHttpClient
import dev.couchplay.shared.platform.currentTimeMillis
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
                val deduped = fetched
                    .filter { it.logoUrl.startsWith("http") && it.displayName.isNotBlank() }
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
        internal const val CACHE_SCHEMA_VERSION = 1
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
            // Hockey
            LeagueSpec(UserPreferences.SPORT_HOCKEY, "hockey", "nhl", "NHL", "US"),
            // Basketball
            LeagueSpec(UserPreferences.SPORT_BASKETBALL, "basketball", "nba", "NBA", "US"),
            LeagueSpec(UserPreferences.SPORT_BASKETBALL, "basketball", "wnba", "WNBA", "US"),
            // Football (American Football)
            LeagueSpec(UserPreferences.SPORT_FOOTBALL, "football", "nfl", "NFL", "US"),
            LeagueSpec(UserPreferences.SPORT_FOOTBALL, "football", "cfl", "CFL", "CA"),
            // Baseball
            LeagueSpec(UserPreferences.SPORT_BASEBALL, "baseball", "mlb", "MLB", "US"),
            // Soccer (Association Football)
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "eng.1", "Premier League", "GB"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "esp.1", "La Liga", "ES"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "ita.1", "Serie A", "IT"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "ger.1", "Bundesliga", "DE"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "fra.1", "Ligue 1", "FR"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "usa.1", "MLS", "US"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "mex.1", "Liga MX", "MX"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "ned.1", "Eredivisie", "NL"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "por.1", "Primeira Liga", "PT"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "bra.1", "Brasileirão", "BR"),
            LeagueSpec(UserPreferences.SPORT_SOCCER, "soccer", "arg.1", "Liga Profesional", "AR"),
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
            "golden state warriors" to listOf("dubs"),
            "philadelphia 76ers" to listOf("sixers"),
            "dallas mavericks" to listOf("mavs"),
            "minnesota timberwolves" to listOf("wolves"),
            "san francisco 49ers" to listOf("niners"),
            "tampa bay buccaneers" to listOf("bucs"),
            "new england patriots" to listOf("pats"),
            "paris saint-germain" to listOf("psg", "paris sg"),
            "manchester united" to listOf("man utd", "man united"),
            "manchester city" to listOf("man city"),
            "tottenham hotspur" to listOf("spurs", "tottenham"),
            "fc barcelona" to listOf("barca", "barcelona"),
            "bayern munich" to listOf("fc bayern", "bayern munchen"),
            "borussia dortmund" to listOf("bvb", "dortmund"),
            "atletico madrid" to listOf("atleti", "atletico de madrid"),
            "inter milan" to listOf("internazionale", "inter"),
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

        fun matchedTeamsForEvent(event: MediaItem, sportTeams: List<EspnTeam>): List<EspnTeam> {
            val out = ArrayList<EspnTeam>(2)
            for (team in sportTeams) {
                if (matchesEvent(team, event)) {
                    out.add(team)
                    if (out.size >= 2) break
                }
            }
            return out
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
