package dev.couchplay.shared.data.sources

import dev.couchplay.shared.data.cloud.SportsAddonDto
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LiveSportsProviderTest {

    @Test
    fun mergesMatchedGamesAcrossPrimaryAndBackupAddonsAndCombinesStreamsInPriorityOrder() = runBlocking {
        val nuvioBase = "https://nuvio.test"
        val highflyBase = "https://highfly.test"

        val responses = mapOf(
            "$nuvioBase/manifest.json" to """
                {
                  "id": "nuvio.sports",
                  "name": "🏆 Nuvio Live Sports",
                  "catalogs": [
                    { "type": "tv", "id": "nuvio_sports_live", "name": "🔴 Live Now" },
                    { "type": "tv", "id": "nuvio_sports_replays_1", "name": "Replays Football" },
                    { "type": "tv", "id": "nuvio_sports_replays_2", "name": "Replays Hockey" },
                    { "type": "tv", "id": "nuvio_sports_hockey", "name": "🏒 Hockey" }
                  ]
                }
            """.trimIndent(),
            "$nuvioBase/catalog/tv/nuvio_sports_live.json" to """
                {
                  "metas": [
                    {
                      "id": "nuvio_cowboys_rams",
                      "type": "tv",
                      "name": "🔴 LIVE: Dallas Cowboys vs Los Angeles Rams",
                      "genres": ["AMERICAN_FOOTBALL"],
                      "releaseInfo": "LIVE",
                      "poster": "https://nuviosports.xyz/img/match?title=cowboys",
                      "description": "NFL"
                    },
                    {
                      "id": "nuvio_broncos_raiders",
                      "type": "tv",
                      "name": "🔴 LIVE: Denver Broncos at Las Vegas Raiders",
                      "genres": ["AMERICAN_FOOTBALL"],
                      "releaseInfo": "LIVE",
                      "description": "NFL"
                    },
                    {
                      "id": "nuvio_oftv_dead",
                      "type": "tv",
                      "name": "🔴 LIVE: OFTV Basketball",
                      "genres": ["BASKETBALL"],
                      "releaseInfo": "LIVE",
                      "description": "NBA"
                    },
                    {
                      "id": "nuvio_sport_vavoo_ch_nba_tv",
                      "type": "tv",
                      "name": "📺 NBA TV",
                      "genres": ["BASKETBALL"],
                      "releaseInfo": "24/7"
                    }
                  ]
                }
            """.trimIndent(),
            "$nuvioBase/catalog/tv/nuvio_sports_hockey.json" to """
                {
                  "metas": [
                    {
                      "id": "nuvio_leafs_bruins",
                      "type": "tv",
                      "name": "🔴 LIVE: Maple Leafs vs Bruins",
                      "genres": ["HOCKEY"],
                      "releaseInfo": "LIVE",
                      "description": "NHL"
                    }
                  ]
                }
            """.trimIndent(),
            "$highflyBase/manifest.json" to """
                {
                  "id": "community.sports.fly",
                  "name": "Sports Streams",
                  "catalogs": [
                    { "type": "sport", "id": "sports_american_football", "name": "American Football" },
                    { "type": "sport", "id": "sports_hockey", "name": "Hockey" }
                  ]
                }
            """.trimIndent(),
            "$highflyBase/catalog/sport/sports_american_football.json" to """
                {
                  "metas": [
                    {
                      "id": "hf_cowboys_rams",
                      "type": "sport",
                      "name": "Dallas Cowboys vs. Los Angeles Rams",
                      "genres": ["American Football", "NFL"],
                      "releaseInfo": "LIVE",
                      "poster": "https://cdn.highfly.to/posters/cowboys.png",
                      "background": "https://cdn.highfly.to/posters/custom/cowboys_bg.png"
                    },
                    {
                      "id": "hf_raiders_broncos",
                      "type": "sport",
                      "name": "Las Vegas Raiders vs Denver Broncos",
                      "genres": ["American Football", "NFL"],
                      "releaseInfo": "LIVE"
                    },
                    {
                      "id": "hf_future_game",
                      "type": "sport",
                      "name": "Buffalo Bills vs Miami Dolphins",
                      "genres": ["American Football", "NFL"],
                      "releaseInfo": "20 Dec 2030 · 23:00 UTC"
                    }
                  ]
                }
            """.trimIndent(),
            "$highflyBase/catalog/sport/sports_hockey.json" to """
                {
                  "metas": [
                    {
                      "id": "hf_leafs_bruins",
                      "type": "sport",
                      "name": "Toronto Maple Leafs vs Boston Bruins",
                      "genres": ["Hockey", "NHL"],
                      "releaseInfo": "LIVE"
                    }
                  ]
                }
            """.trimIndent(),
            "$nuvioBase/stream/tv/nuvio_cowboys_rams.json" to """
                {
                  "streams": [
                    { "name": "Direct Stream", "title": "DAZN DE 1080p German 🇩🇪 [DE • German]", "url": "https://cdn.nuvio.test/cowboys_de.m3u8" },
                    { "name": "Direct Stream", "title": "FOX 1080p 60fps English (Dead)", "url": "https://cdn.nuvio.test/cowboys_dead.m3u8" },
                    { "name": "Direct Stream", "title": "FOX 1080p 60fps English", "url": "https://cdn.nuvio.test/cowboys1.m3u8" }
                  ]
                }
            """.trimIndent(),
            "$highflyBase/stream/sport/hf_cowboys_rams.json" to """
                {
                  "streams": [
                    { "name": "Please reinstall the addon", "title": "Visit sports.highfly.to/configure", "url": "https://sports.highfly.to/configure" },
                    { "name": "Leaf (Strong) · ES: MOVISTAR", "title": "1080p Spanish", "url": "https://cdn.highfly.test/cowboys_es.m3u8" },
                    { "name": "HighFly HD", "title": "1080p English", "url": "https://cdn.highfly.test/cowboys_backup.m3u8" }
                  ]
                }
            """.trimIndent(),
            "$nuvioBase/stream/tv/nuvio_broncos_raiders.json" to """
                {
                  "streams": [
                    { "name": "Direct Stream", "title": "CBS 1080p English", "url": "https://cdn.nuvio.test/broncos.m3u8" }
                  ]
                }
            """.trimIndent(),
            "$nuvioBase/stream/tv/nuvio_oftv_dead.json" to """{ "streams": [] }""",
            "$nuvioBase/stream/tv/nuvio_leafs_bruins.json" to """{ "streams": [] }""",
            "$highflyBase/stream/sport/hf_leafs_bruins.json" to """
                {
                  "streams": [
                    { "name": "Sportsnet HD", "title": "720p English", "url": "https://cdn.highfly.test/leafs.m3u8" }
                  ]
                }
            """.trimIndent(),
        )

        val provider = LiveSportsProvider(
            fetchTextOverride = { url -> responses[url] },
            probeStreamOverride = { st ->
                LiveSportsProvider.StreamProbeResult(
                    working = !st.url.contains("dead"),
                    latencyMs = 120L,
                )
            },
        )
        val addons = listOf(
            SportsAddonDto(id = "addon_nuvio", manifestUrl = "$nuvioBase/manifest.json", name = "🏆 Nuvio Live Sports", enabled = true),
            SportsAddonDto(id = "addon_hf", manifestUrl = "$highflyBase/manifest.json", name = "Sports Streams", enabled = true),
        )

        val snap = provider.loadSportsSnapshot(addons)
        // 3 live events with EN/FR streams (Cowboys/Rams, Broncos/Raiders, Leafs/Bruins) + 1 upcoming (Bills/Dolphins)
        // OFTV (0 streams) and 📺 NBA TV (24/7 channel) MUST be hidden!
        assertEquals(4, snap.allEvents.size, "Expected 4 valid events, got: ${snap.allEvents.map { "${it.title}(live=${it.isLiveNow})" }}")
        assertTrue(snap.allEvents.none { it.title.contains("OFTV") })
        assertTrue(snap.allEvents.none { it.title.contains("NBA TV") })
        val bills = snap.allEvents.first { it.title.contains("Bills") }
        assertFalse(bills.isLiveNow, "Future UTC game must be Upcoming, not Live Now")

        val cowboys = snap.allEvents.first { it.title.contains("Cowboys") }
        assertEquals("Dallas Cowboys vs Los Angeles Rams", cowboys.title)
        // Sports Streams broadcast thumbnail preferred by default over Nuvio auto-generated poster
        assertEquals("https://cdn.highfly.to/posters/custom/cowboys_bg.png", cowboys.backdropUrl)

        // Separate provider options exposed cleanly as "Nuvio" and "Sports Streams"
        val providers = provider.getProvidersForEvent(cowboys)
        assertEquals(listOf("Nuvio", "Sports Streams"), providers.map { it.displayName })

        // Per-provider fetch filters non-EN/FR AND drops dead streams via health probe
        val nuvioOnly = provider.loadStreamsForEventProvider(cowboys, "addon_nuvio", probeHealth = true)
        assertEquals(1, nuvioOnly.size)
        assertEquals("Nuvio · Stream 1 — EN", nuvioOnly[0].displayServerName)
        assertEquals("https://cdn.nuvio.test/cowboys1.m3u8", nuvioOnly[0].url)

        val highflyOnly = provider.loadStreamsForEventProvider(cowboys, "addon_hf", probeHealth = true)
        assertEquals(1, highflyOnly.size)
        assertEquals("Sports Streams · Stream 1 — EN", highflyOnly[0].displayServerName)
        assertEquals("https://cdn.highfly.test/cowboys_backup.m3u8", highflyOnly[0].url)

        // Leafs is matched across both Nuvio & Sports Streams without spamming /stream/ on catalog load
        // (avoids triggering Sports Streams rate limits); stream fetch cleanly falls back to Sports Streams!
        val leafs = snap.allEvents.first { it.title.contains("Maple Leafs") }
        assertEquals(listOf("Nuvio", "Sports Streams"), provider.getProvidersForEvent(leafs).map { it.displayName })
        val leafsStreams = provider.loadStreamsForEvent(leafs, probeHealth = true)
        assertEquals(1, leafsStreams.size)
        assertEquals("Sports Streams · Stream 1 — EN", leafsStreams[0].displayServerName)
        assertEquals("https://cdn.highfly.test/leafs.m3u8", leafsStreams[0].url)
    }

    @Test
    fun filtersOutNonEnglishAndNonFrenchLiveStreams() {
        assertTrue(LiveSportsProvider.isEnglishOrFrenchLiveStream("Leaf (Strong) · CA: TVA SPORTS", "1280x720"))
        assertTrue(LiveSportsProvider.isEnglishOrFrenchLiveStream("Leaf (Strong) · CA EN: SPORTSNET 360", "1280x720"))
        assertTrue(LiveSportsProvider.isEnglishOrFrenchLiveStream("Direct Stream", "FOX Sports 2 · US 🇺🇸 [US • English]"))
        assertTrue(LiveSportsProvider.isEnglishOrFrenchLiveStream("Direct Stream", "ESPN 3 · CL 🇺🇸 [US • English]"))
        assertTrue(LiveSportsProvider.isEnglishOrFrenchLiveStream("Leaf (Strong) · FR: BEIN SPORTS 1", "1080p French"))
        assertFalse(LiveSportsProvider.isEnglishOrFrenchLiveStream("Leaf (Strong) · ES: MOVISTAR", "1080p"))
        assertFalse(LiveSportsProvider.isEnglishOrFrenchLiveStream("Leaf (Strong) · DE: SKY SPORT", "1080p"))
        assertFalse(LiveSportsProvider.isEnglishOrFrenchLiveStream("Leaf (Strong) · PL: CANAL+ SPORT", "1080p"))
        assertFalse(LiveSportsProvider.isEnglishOrFrenchLiveStream("Leaf (Strong) · AR: BEIN SPORTS", "1080p"))
        assertFalse(LiveSportsProvider.isEnglishOrFrenchLiveStream("Direct Stream", "DAZN 1 🇮🇹 [IT • Italian]"))
        assertFalse(LiveSportsProvider.isEnglishOrFrenchLiveStream("Direct Stream", "TUDN 🇲🇽 [MX • Spanish]"))
    }

    @Test
    fun matchupSignaturesAvoidFalseMerges() {
        val rams = LiveSportsProvider.buildEventMatchSignature("Football", "Dallas Cowboys vs Los Angeles Rams")
        val chargers = LiveSportsProvider.buildEventMatchSignature("Football", "Dallas Cowboys vs Los Angeles Chargers")
        assertFalse(LiveSportsProvider.signaturesMatch(rams, chargers))

        val hockeySpain = LiveSportsProvider.buildEventMatchSignature("Hockey", "Spain vs Netherlands")
        val soccerSpain = LiveSportsProvider.buildEventMatchSignature("Soccer", "Spain vs Netherlands")
        assertFalse(LiveSportsProvider.signaturesMatch(hockeySpain, soccerSpain))

        val womens = LiveSportsProvider.buildEventMatchSignature("Hockey", "Toronto Sceptres W vs Boston Fleet W")
        val mens = LiveSportsProvider.buildEventMatchSignature("Hockey", "Toronto Maple Leafs vs Boston Bruins")
        assertFalse(LiveSportsProvider.signaturesMatch(womens, mens))

        val flipped1 = LiveSportsProvider.buildEventMatchSignature("Basketball", "🔴 LIVE: Phoenix Suns vs. Memphis Grizzlies")
        val flipped2 = LiveSportsProvider.buildEventMatchSignature("Basketball", "Memphis Grizzlies @ Phoenix Suns")
        assertTrue(LiveSportsProvider.signaturesMatch(flipped1, flipped2))
    }

    @Test
    fun normalizesUnderscoredSportIdsAndFiltersConfigurePlaceholders() {
        assertEquals("Football", LiveSportsProvider.normalizeSportNameOrNull("AMERICAN_FOOTBALL"))
        assertEquals("Football", LiveSportsProvider.normalizeSportNameOrNull("sports_american_football"))
        assertEquals("Motorsports", LiveSportsProvider.normalizeSportNameOrNull("sports_motor_sports"))
        assertEquals("Nuvio Live Sports", LiveSportsProvider.cleanAddonDisplayName("🏆 Nuvio Live Sports"))
        assertTrue(
            LiveSportsProvider.isPlaceholderOrConfigureStream(
                url = "https://sports.highfly.to/configure",
                name = "Please reinstall the addon",
                title = "Visit sports.highfly.to/configure",
            ),
        )
        assertTrue(
            LiveSportsProvider.isPlaceholderOrConfigureStream(
                url = "https://sports.highfly.to/health",
                name = "No Sources Exist",
                title = "No sources have been scheduled for this event yet.",
            ),
        )
        assertTrue(
            LiveSportsProvider.isPlaceholderOrConfigureStream(
                url = "https://www.google.com",
                name = "🔒 Leaf (Strong) · UK: PREMIER SPORT 2",
                title = "1920x1080 · 🔒 Upgrade to Premium",
            ),
        )
        assertTrue(
            LiveSportsProvider.isPlaceholderOrConfigureStream(
                url = "https://sports.highfly.to/configure",
                name = "Rate limit reached",
                title = "Too many stream requests in a short time. Please wait 4 min",
            ),
        )
        assertFalse(
            LiveSportsProvider.isPlaceholderOrConfigureStream(
                url = "https://papacito.cfd/m3u/414068/live.m3u8",
                name = "Leaf (Strong) · CA EN: SPORTSNET 360",
                title = "1280x720 · Stereo · ~4.5 Mbps",
            ),
        )

        val tvaStream = StreamMetadataParser.enrichLiveSportStream(
            dev.couchplay.shared.model.StreamSource(
                id = "tva_1",
                providerId = "addon_hf",
                providerName = "Sports Streams",
                title = "Leaf (Strong) · CA: TVA SPORTS",
                description = "1280x720 · 59.94fps",
                url = "https://papacito.cfd/m3u/498806/live.m3u8",
                isLive = true,
            ),
            0,
        )
        assertEquals("Sports Streams · Stream 1 — FR", tvaStream.displayServerName)
        assertEquals("720p", tvaStream.qualityTag)
        assertEquals("60fps", tvaStream.fpsTag)
    }

    @Test
    fun matchesLeftAndRightTeamsInTitleOrderAndResolvesLeagueLogos() {
        val det = EspnTeam(
            id = "Hockey::nhl::5",
            sportId = "Hockey",
            league = "NHL",
            leagueSlug = "nhl",
            displayName = "Detroit Red Wings",
            shortName = "Red Wings",
            location = "Detroit",
            abbreviation = "DET",
            logoUrl = "https://a.espncdn.com/i/teamlogos/nhl/500/det.png",
            countryCode = "US",
            primaryColorHex = "C8102E",
            darkLogoUrl = "https://a.espncdn.com/i/teamlogos/nhl/500-dark/det.png",
        )
        val tbl = EspnTeam(
            id = "Hockey::nhl::20",
            sportId = "Hockey",
            league = "NHL",
            leagueSlug = "nhl",
            displayName = "Tampa Bay Lightning",
            shortName = "Lightning",
            location = "Tampa Bay",
            abbreviation = "TBL",
            logoUrl = "https://a.espncdn.com/i/teamlogos/nhl/500/tb.png",
            countryCode = "US",
            primaryColorHex = "002868",
            darkLogoUrl = "https://a.espncdn.com/i/teamlogos/nhl/500-dark/tb.png",
        )
        val ev = dev.couchplay.shared.model.MediaItem(
            id = "test_ev",
            sourceId = "addon_hf",
            type = dev.couchplay.shared.model.MediaType.MOVIE,
            title = "Tampa Bay Lightning vs Detroit Red Wings",
            sportCategory = "Hockey",
            isLiveEvent = true,
        )
        // Even though Detroit is listed first in sportTeams, Tampa Bay is on the left of the title!
        val (left, right) = EspnSportsDirectory.matchedTeamPairForEvent(ev, listOf(det, tbl))
        assertEquals("TBL", left?.abbreviation)
        assertEquals("DET", right?.abbreviation)

        assertEquals("https://a.espncdn.com/i/teamlogos/leagues/500-dark/nhl.png", EspnSportsDirectory.leagueLogoUrlFor("nhl"))
        assertEquals("https://a.espncdn.com/i/teamlogos/leagues/500-dark/nba.png", EspnSportsDirectory.leagueLogoUrlFor("nba"))
        assertEquals("https://a.espncdn.com/i/teamlogos/leagues/500-dark/nfl.png", EspnSportsDirectory.leagueLogoUrlFor("nfl"))
        assertEquals("https://a.espncdn.com/i/leaguelogos/soccer/500-dark/23.png", EspnSportsDirectory.leagueLogoUrlFor("eng.1"))
        assertEquals("https://a.espncdn.com/i/teamlogos/leagues/500-dark/wwe.png", EspnSportsDirectory.leagueLogoUrlFor(null, "WWE"))
        assertEquals("https://a.espncdn.com/i/teamlogos/leagues/500-dark/aew.png", EspnSportsDirectory.leagueLogoUrlFor(null, "AEW"))
        assertEquals("https://a.espncdn.com/i/teamlogos/leagues/500/ufc.png", EspnSportsDirectory.leagueLogoUrlFor(null, "UFC"))
        assertEquals("https://a.espncdn.com/i/teamlogos/leagues/500-dark/f1.png", EspnSportsDirectory.leagueLogoUrlFor(null, "F1"))
        assertEquals("https://a.espncdn.com/i/leaguelogos/soccer/500-dark/67.png", EspnSportsDirectory.leagueLogoUrlFor(null, "Olympics"))
    }

    @Test
    fun matchesCountryPairsForFlagThumbnailsAndEnforcesMajorLeagueFilter() {
        // Country vs Country matchups resolve FlagCDN URLs in exact Left-vs-Right order
        val (ca, se) = EspnSportsDirectory.matchedCountryPairForTitle("Canada vs Sweden")
        assertEquals("CAN", ca?.ioc3)
        assertEquals("https://flagcdn.com/w320/ca.png", ca?.flagUrl)
        assertEquals("SWE", se?.ioc3)
        assertEquals("https://flagcdn.com/w320/se.png", se?.flagUrl)

        val (us, fi) = EspnSportsDirectory.matchedCountryPairForTitle("Team USA vs Finland U20")
        assertEquals("USA", us?.ioc3)
        assertEquals("FIN", fi?.ioc3)

        // Pro club matchups do NOT false-match as countries
        val (noLeft, noRight) = EspnSportsDirectory.matchedCountryPairForTitle("Montreal Canadiens vs Toronto Maple Leafs")
        assertEquals(null, noLeft)
        assertEquals(null, noRight)

        // Hockey: NHL + Countries/Olympics kept; Liiga, KHL, PWHL, studio shows removed
        assertTrue(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Hockey", "Detroit Red Wings vs Tampa Bay Lightning", "NHL", listOf("Hockey", "NHL"), "Hockey"))
        assertTrue(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Hockey", "Canada vs Sweden", "IIHF World Juniors", listOf("Hockey"), "Hockey"))
        assertTrue(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Hockey", "Men's Ice Hockey Final", "Olympic Games", listOf("Hockey"), "Hockey"))
        assertFalse(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Hockey", "TPS Turku vs Kärpät", "", listOf("Hockey", "Liiga"), "Hockey"))
        assertFalse(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Hockey", "Russia KHL/MHL", "", listOf("HOCKEY"), "Hockey"))
        assertFalse(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Hockey", "Toronto Sceptres W vs San Jose Sea Lions W", "League: PWHL Women", listOf("HOCKEY"), "Hockey"))
        assertFalse(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Hockey", "🔴 LIVE: NHL On The Fly", "League: NHL", listOf("HOCKEY"), "Hockey"))

        // Basketball: NBA / WNBA / Countries kept; NCAA, G League, Serie A2 removed
        assertTrue(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Basketball", "Toronto Raptors vs Houston Rockets", "NBA", listOf("Basketball", "NBA"), "Basketball"))
        assertTrue(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Basketball", "USA vs France", "FIBA", listOf("Basketball"), "Basketball"))
        assertFalse(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Basketball", "Virginia vs Connecticut", "NCAA Basketball", listOf("Basketball", "NCAA Basketball"), "Basketball"))
        assertFalse(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Basketball", "Laketown Squadron vs Santa Cruz Warriors", "League: NBA G League", listOf("BASKETBALL"), "Basketball"))
        assertFalse(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Basketball", "Avellino Basket vs Libertas Livorno", "League: Serie A2", listOf("BASKETBALL"), "Basketball"))

        // Football: NFL / RedZone / CFL kept; College Football & NFL Network removed
        assertTrue(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Football", "NFL RedZone", "NFL", listOf("American Football", "NFL"), "American Football"))
        assertFalse(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Football", "Middle Tennessee vs Appalachian State", "", listOf("American Football", "College Football"), "American Football"))
        assertFalse(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Football", "🔴 LIVE: NFL Network", "League: NFL", listOf("AMERICAN_FOOTBALL"), "American Football"))

        // Soccer: Major European + MLS + World Cup/Countries kept; Saudi, Australia, Romania, Turkey, Segunda, Portugal, Friendlies removed
        assertTrue(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Soccer", "Athletic Bilbao vs Real Betis", "", listOf("Football", "La Liga"), "Football"))
        assertTrue(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Soccer", "France vs Argentina", "FIFA World Cup", listOf("Football"), "Football"))
        assertFalse(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Soccer", "Al-Riyadh vs Al-Hilal", "", listOf("Football", "Saudi Pro League"), "Football"))
        assertFalse(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Soccer", "Trabzonspor vs Kocaelispor", "", listOf("Football", "Turkish Super Lig"), "Football"))
        assertFalse(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Soccer", "Universitatea Craiova vs Oțelul Galați", "", listOf("Football", "Romania Liga I"), "Football"))
        assertFalse(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Soccer", "Santa Clara vs Vitória de Guimarães", "", listOf("Football", "Portugal Primeira Liga"), "Football"))
        assertFalse(LiveSportsProvider.isAllowedMajorLeagueOrInternationalEvent("Soccer", "Boca Juniors Legends XI vs Carlos Tevez Friends XI", "Carlos Tevez Farewell Friendly", listOf("FOOTBALL"), "Football"))

        // MMA & Boxing includes UFC, Boxing, WWE, AEW
        assertEquals("MMA & Boxing", LiveSportsProvider.normalizeSportNameOrNull("WWE"))
        assertEquals("MMA & Boxing", LiveSportsProvider.normalizeSportNameOrNull("AEW"))
        assertEquals("WWE", LiveSportsProvider.detectCanonicalLeagueLabel("MMA & Boxing", "RAW #1753", "", listOf("Fight", "WWE")))
        assertEquals("AEW", LiveSportsProvider.detectCanonicalLeagueLabel("MMA & Boxing", "Dynamite #377 Holiday Bash", "", listOf("Fight", "AEW")))
        assertEquals("JM", EspnSportsDirectory.computeMonogram("Jarrell Miller"))
        assertEquals("Jarrell Miller" to "Tony Yoka", EspnSportsDirectory.splitMatchupSides("Jarrell Miller vs Tony Yoka"))
    }
}
