package dev.couchplay.shared

import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.data.sources.StreamMetadataParser
import dev.couchplay.shared.data.sources.TorBoxProvider
import dev.couchplay.shared.model.AudioLanguageFilter
import dev.couchplay.shared.model.Episode
import dev.couchplay.shared.model.EpisodeKey
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.Season
import dev.couchplay.shared.model.ShowProgressResolver
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.WatchProgress
import dev.couchplay.shared.model.WatchedIndex
import dev.couchplay.shared.ui.LibraryStatusFilter
import dev.couchplay.shared.ui.LibraryTypeFilter
import dev.couchplay.shared.ui.screens.resolveSmartDefaultLibrarySelection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TvAndGlobalFeaturesTest {

    private fun sampleShowDetail(): MediaDetail {
        val item = MediaItem(
            id = "tt0903747",
            sourceId = "src_tmdb",
            type = MediaType.SERIES,
            title = "Breaking Bad",
            year = 2008,
            imdbId = "tt0903747",
            tmdbId = "1396",
            simklId = 11738L,
        )
        return MediaDetail(
            item = item,
            seasons = listOf(
                Season(
                    number = 0,
                    name = "Specials",
                    episodes = listOf(
                        Episode("s0e1", 0, 1, "Behind the Scenes", released = "2008-01-01"),
                    ),
                ),
                Season(
                    number = 1,
                    name = "Season 1",
                    episodes = listOf(
                        Episode("s1e1", 1, 1, "Pilot", released = "2008-01-20"),
                        Episode("s1e2", 1, 2, "Cat's in the Bag...", released = "2008-01-27"),
                    ),
                ),
                Season(
                    number = 2,
                    name = "Season 2",
                    episodes = listOf(
                        Episode("s2e1", 2, 1, "Seven Thirty-Seven", released = "2009-03-08"),
                        Episode("s2e2", 2, 2, "Grilled", released = "2009-03-15"),
                    ),
                ),
                Season(
                    number = 3,
                    name = "Season 3",
                    episodes = listOf(
                        Episode("s3e1", 3, 1, "No Mas", released = "2010-03-21"),
                        Episode("s3e2", 3, 2, "Caballo sin Nombre", released = "2010-03-28"),
                        Episode("s3e3", 3, 3, "Unaired Bonus", released = "2099-01-01"),
                    ),
                ),
            ),
        )
    }

    @Test
    fun simklEpisodeSyncHydratesCheckmarksActiveSeasonAndHidesPartialShowWatchedBadge() {
        val simklJson = """
            {
              "movies": [],
              "shows": [
                {
                  "status": "watching",
                  "last_watched_at": "2026-12-01T20:00:00Z",
                  "last_watched": "S02E02",
                  "next_to_watch": "S03E01",
                  "watched_episodes_count": 4,
                  "total_episodes_count": 6,
                  "not_aired_episodes_count": 0,
                  "show": {
                    "title": "Breaking Bad",
                    "year": 2008,
                    "ids": { "simkl": 11738, "imdb": "tt0903747", "tmdb": "1396" }
                  },
                  "seasons": [
                    { "number": 1, "episodes": [{ "number": 1 }, { "number": 2 }] },
                    { "number": 2, "episodes": [{ "number": 1 }, { "number": 2 }] }
                  ]
                }
              ],
              "anime": []
            }
        """.trimIndent()

        val client = SimklClient()
        val parsed = client.parseUnifiedAllItemsJson(simklJson)
        assertTrue(parsed.success)

        val detail = sampleShowDetail()
        val res = ShowProgressResolver.resolve(
            detail = detail,
            allProgress = emptyList(),
            watchedIndex = parsed.completedIndex,
            todayIso = "2026-12-06",
        )

        // Seasons 1 & 2 fully watched -> green checkmarks on S1 & S2, NOT S3
        assertEquals(setOf(1, 2), res.watchedSeasonNumbers)
        assertTrue(EpisodeKey(1, 1) in res.watchedEpisodeKeys)
        assertTrue(EpisodeKey(1, 2) in res.watchedEpisodeKeys)
        assertTrue(EpisodeKey(2, 1) in res.watchedEpisodeKeys)
        assertTrue(EpisodeKey(2, 2) in res.watchedEpisodeKeys)
        assertFalse(EpisodeKey(3, 1) in res.watchedEpisodeKeys)

        // Show is partially watched -> show-level Watched badge MUST NOT appear
        assertFalse(res.isFullyWatched)

        // Auto-select Season 3 and display Play S3 E1
        assertEquals(3, res.activeSeasonNumber)
        assertEquals(3, res.targetSeason)
        assertEquals(1, res.targetEpisode)
        assertFalse(res.isResume)
        assertEquals("Play S3 E1", res.primaryButtonLabel(MediaType.SERIES, isFrench = false))
        assertEquals("Lire S3 E1", res.primaryButtonLabel(MediaType.SERIES, isFrench = true))
    }

    @Test
    fun showWatchedBadgeAppearsOnlyWhen100PercentOfAiredRegularEpisodesAreWatched() {
        val detail = sampleShowDetail()
        // Mark ALL aired regular episodes (S1 E1-2, S2 E1-2, S3 E1-2) watched.
        // Season 0 (Specials) and S3 E3 (unaired 2099-01-01) remain unwatched!
        val localProgress = listOf(
            WatchProgress("tt0903747", MediaType.SERIES, "Breaking Bad", season = 1, episode = 1, positionMs = 1000, durationMs = 1000, completed = true),
            WatchProgress("tt0903747", MediaType.SERIES, "Breaking Bad", season = 1, episode = 2, positionMs = 1000, durationMs = 1000, completed = true),
            WatchProgress("tt0903747", MediaType.SERIES, "Breaking Bad", season = 2, episode = 1, positionMs = 1000, durationMs = 1000, completed = true),
            WatchProgress("tt0903747", MediaType.SERIES, "Breaking Bad", season = 2, episode = 2, positionMs = 1000, durationMs = 1000, completed = true),
            WatchProgress("tt0903747", MediaType.SERIES, "Breaking Bad", season = 3, episode = 1, positionMs = 1000, durationMs = 1000, completed = true),
            WatchProgress("tt0903747", MediaType.SERIES, "Breaking Bad", season = 3, episode = 2, positionMs = 1000, durationMs = 1000, completed = true),
        )

        val res = ShowProgressResolver.resolve(
            detail = detail,
            allProgress = localProgress,
            watchedIndex = WatchedIndex.EMPTY,
            todayIso = "2026-12-06",
        )

        assertTrue(res.isFullyWatched, "100% of aired regular episodes watched must show show-level Watched badge")
        assertEquals(setOf(1, 2, 3), res.watchedSeasonNumbers)
        assertFalse(0 in res.watchedSeasonNumbers)
    }

    @Test
    fun resumeMidEpisodeAndNeverStartedDynamicCtaLabels() {
        val detail = sampleShowDetail()

        val neverStarted = ShowProgressResolver.resolve(detail, emptyList(), WatchedIndex.EMPTY, "2026-12-06")
        assertEquals(1, neverStarted.activeSeasonNumber)
        assertFalse(neverStarted.isResume)
        assertEquals("Play S1 E1", neverStarted.primaryButtonLabel(MediaType.SERIES, false))

        val midEpisode = listOf(
            WatchProgress(
                canonicalId = "tt0903747",
                mediaType = MediaType.SERIES,
                title = "Breaking Bad",
                episodeTitle = "Caballo sin Nombre",
                season = 3,
                episode = 2,
                positionMs = 1_250_000L,
                durationMs = 2_800_000L,
                completed = false,
                updatedAtMs = 5000L,
            ),
        )
        val resuming = ShowProgressResolver.resolve(detail, midEpisode, WatchedIndex.EMPTY, "2026-12-06")
        assertTrue(resuming.isResume)
        assertEquals(3, resuming.activeSeasonNumber)
        assertEquals(3, resuming.targetSeason)
        assertEquals(2, resuming.targetEpisode)
        assertEquals(1_250_000L, resuming.resumePositionMs)
        assertEquals("Resume S3 E2", resuming.primaryButtonLabel(MediaType.SERIES, false))
        assertEquals("Reprendre S3 E2", resuming.primaryButtonLabel(MediaType.SERIES, true))
        assertFalse(resuming.isFullyWatched)
    }

    @Test
    fun smartLibraryDefaultTabSkipsEmptyMoviesWhenTvShowsHasItems() {
        val tvShow = MediaItem("tt1", "src_tmdb", MediaType.SERIES, "Severance")
        val (status1, type1) = resolveSmartDefaultLibrarySelection(
            currentStatus = LibraryStatusFilter.WATCHLIST,
            currentType = LibraryTypeFilter.MOVIES,
            watchlistItems = listOf(tvShow),
            watchedItems = emptyList(),
            favoritesItems = emptyList(),
            upcomingItems = emptyList(),
            showAnimePill = true,
            showDocPill = true,
            allowStatusSwitch = true,
        )
        assertEquals(LibraryStatusFilter.WATCHLIST, status1)
        assertEquals(LibraryTypeFilter.TV_SHOWS, type1)

        // When Watchlist is completely empty but Watched has TV Shows, skip to Watched -> TV Shows
        val (status2, type2) = resolveSmartDefaultLibrarySelection(
            currentStatus = LibraryStatusFilter.WATCHLIST,
            currentType = LibraryTypeFilter.MOVIES,
            watchlistItems = emptyList(),
            watchedItems = listOf(tvShow),
            favoritesItems = emptyList(),
            upcomingItems = emptyList(),
            showAnimePill = true,
            showDocPill = true,
            allowStatusSwitch = true,
        )
        assertEquals(LibraryStatusFilter.WATCHED, status2)
        assertEquals(LibraryTypeFilter.TV_SHOWS, type2)
    }

    @Test
    fun audioLanguageFilterKeepsEnFrOnlyPrioritizesVfqAndFallsBackGracefully() {
        data class FakeAudio(val id: Int, val lang: String, val label: String, val selected: Boolean = false)

        val tracks = listOf(
            FakeAudio(1, "es", "Spanish 5.1"),
            FakeAudio(2, "de", "German 5.1"),
            FakeAudio(3, "eng", "English Atmos", selected = true),
            FakeAudio(4, "fre", "French VFF 5.1"),
            FakeAudio(5, "fr-CA", "French VFQ 5.1"),
            FakeAudio(6, "ja", "Japanese 2.0"),
        )

        val filteredFr = AudioLanguageFilter.filterAndSortAudioTracks(
            tracks = tracks,
            preferredLanguage = "fr",
            languageOf = { it.lang },
            labelOf = { it.label },
            isSelected = { it.selected },
        )
        assertEquals(listOf(5, 4, 3), filteredFr.map { it.id })

        val autoPickFr = AudioLanguageFilter.pickPreferredAudioTrack(
            tracks = tracks,
            preferredLanguage = "fr",
            languageOf = { it.lang },
            labelOf = { it.label },
        )
        assertNotNull(autoPickFr)
        assertEquals(5, autoPickFr.id)

        val autoPickEn = AudioLanguageFilter.pickPreferredAudioTrack(
            tracks = tracks,
            preferredLanguage = "en",
            languageOf = { it.lang },
            labelOf = { it.label },
        )
        assertNotNull(autoPickEn)
        assertEquals(3, autoPickEn.id)

        // Graceful fallback when zero EN/FR tracks exist
        val nonEnFr = listOf(
            FakeAudio(10, "ja", "Japanese 5.1", selected = true),
            FakeAudio(11, "ko", "Korean 5.1", selected = false),
        )
        val fallback = AudioLanguageFilter.filterAndSortAudioTracks(
            tracks = nonEnFr,
            preferredLanguage = "fr",
            languageOf = { it.lang },
            labelOf = { it.label },
            isSelected = { it.selected },
        )
        assertEquals(listOf(10), fallback.map { it.id })
    }

    @Test
    fun streamRankingPrioritizesVfqThenFrenchThenMultiWhenFrenchPreferredAndDetectsLanguages() {
        val enStream = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "s_en",
                providerId = "torbox",
                providerName = "Torrentio",
                title = "[TB+] 4K",
                description = "Movie.2025.2160p.WEB-DL.ENGLISH.5.1.12.0 GB",
                url = "https://cdn.example/en.mkv",
            ),
            0,
        )
        val multiStream = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "s_multi",
                providerId = "torbox",
                providerName = "Torrentio",
                title = "[TB+] 1080p",
                description = "Movie.2025.1080p.MULTI.WEB-DL.5.1.4.2 GB",
                url = "https://cdn.example/multi.mkv",
            ),
            1,
        )
        val vffStream = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "s_vff",
                providerId = "torbox",
                providerName = "Torrentio",
                title = "[TB+] 1080p",
                description = "Movie.2025.1080p.TRUEFRENCH.VFF.5.1.4.0 GB",
                url = "https://cdn.example/vff.mkv",
            ),
            2,
        )
        val vfqStream = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "s_vfq",
                providerId = "torbox",
                providerName = "Comet",
                title = "[TB+] 1080p",
                description = "Movie.2025.1080p.MULTI.VFQ.5.1.3.8 GB",
                url = "https://cdn.example/vfq.mkv",
            ),
            3,
        )

        val all = listOf(enStream, multiStream, vffStream, vfqStream)

        // French preferred -> VFQ wins first!
        val pickFr = StreamMetadataParser.pickBestStreamForPreferredQuality(all, "1080p", preferredLanguage = "fr")
        assertEquals("s_vfq", pickFr?.id)

        // Without VFQ -> VFF/TRUEFRENCH wins ahead of MULTI and EN
        val pickFrNoVfq = StreamMetadataParser.pickBestStreamForPreferredQuality(
            listOf(enStream, multiStream, vffStream),
            "1080p",
            preferredLanguage = "fr",
        )
        assertEquals("s_vff", pickFrNoVfq?.id)

        // Without VFQ/VFF -> MULTI wins ahead of EN-only
        val pickFrMulti = StreamMetadataParser.pickBestStreamForPreferredQuality(
            listOf(enStream, multiStream),
            "1080p",
            preferredLanguage = "fr",
        )
        assertEquals("s_multi", pickFrMulti?.id)

        // English preferred -> English / Multi prioritized over French-only
        val rankedEn = TorBoxProvider.rankStreams(listOf(vffStream, enStream), preferredLanguage = "en")
        assertEquals("s_en", rankedEn.first().id)

        // Details page available languages detection
        val langsAll = StreamMetadataParser.detectAvailableLanguages(all)
        assertEquals("EN • FR", langsAll.badgeLabel)
        assertTrue(langsAll.hasVfq)

        // VOSTFR must NOT falsely flag French audio
        val vostfrOnly = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "s_vostfr",
                providerId = "torbox",
                providerName = "Torrentio",
                title = "[TB+] 1080p",
                description = "Show.S01E01.1080p.VOSTFR.ENGLISH.2.0 GB",
                url = "https://cdn.example/vostfr.mkv",
            ),
            4,
        )
        val langsVostfr = StreamMetadataParser.detectAvailableLanguages(listOf(vostfrOnly))
        assertEquals("EN", langsVostfr.badgeLabel)
        assertFalse(langsVostfr.hasFrench)
    }

    @Test
    fun unreleasedEpisodeDetectionHandlesNullTbaStatusesAndUnstartedShows() {
        val today = "2026-10-09"
        val futureEp = Episode("s1e1", 1, 1, "Pilot", released = "2026-10-14")
        val pastEp = Episode("s1e1_past", 1, 1, "Pilot", released = "2025-05-01")
        val tbaEp = Episode("s1e2_tba", 1, 2, "TBA", released = null)
        val blankTbaEp = Episode("s1e3_tba", 1, 3, "TBA Blank", released = "   ")

        val plannedDetail = MediaDetail(
            item = MediaItem("tmdb:100", "src_tmdb", MediaType.SERIES, "Upcoming Show", releaseDate = null),
            seasons = listOf(Season(1, "Season 1", listOf(tbaEp, blankTbaEp))),
            showStatus = "Planned",
        )
        assertTrue(ShowProgressResolver.isEpisodeUnreleased(futureEp, plannedDetail, isWatched = false, todayIso = today))
        assertFalse(ShowProgressResolver.isEpisodeUnreleased(pastEp, plannedDetail, isWatched = false, todayIso = today))
        assertTrue(ShowProgressResolver.isEpisodeUnreleased(tbaEp, plannedDetail, isWatched = false, todayIso = today))
        assertTrue(ShowProgressResolver.isEpisodeUnreleased(blankTbaEp, plannedDetail, isWatched = false, todayIso = today))
        assertFalse(ShowProgressResolver.isEpisodeUnreleased(tbaEp, plannedDetail, isWatched = true, todayIso = today))

        for (status in listOf("Planned", "In Production", "Pilot", "Returning Series")) {
            val d = plannedDetail.copy(showStatus = status)
            assertTrue(
                ShowProgressResolver.isEpisodeUnreleased(tbaEp, d, isWatched = false, todayIso = today),
                "TBA episode should be unreleased for status=$status",
            )
        }

        val nullFirstAirDetail = MediaDetail(
            item = MediaItem("tmdb:101", "src_tmdb", MediaType.SERIES, "Mystery Show", releaseDate = null, year = null),
            seasons = listOf(Season(1, "Season 1", listOf(tbaEp))),
            showStatus = null,
        )
        assertTrue(ShowProgressResolver.isEpisodeUnreleased(tbaEp, nullFirstAirDetail, isWatched = false, todayIso = today))

        val endedDetail = MediaDetail(
            item = MediaItem("tmdb:102", "src_tmdb", MediaType.SERIES, "Old Show", releaseDate = "2018-01-01", year = 2018),
            seasons = listOf(Season(1, "Season 1", listOf(tbaEp))),
            showStatus = "Ended",
        )
        assertFalse(ShowProgressResolver.isEpisodeUnreleased(tbaEp, endedDetail, isWatched = false, todayIso = today))

        // Unstarted upcoming TBA show must resolve target as unreleased
        val unstartedRes = ShowProgressResolver.resolve(plannedDetail, emptyList(), WatchedIndex.EMPTY, todayIso = today)
        assertTrue(unstartedRes.isTargetUnreleased)
        assertEquals(1, unstartedRes.targetSeason)
        assertEquals(2, unstartedRes.targetEpisode)
        assertEquals(null, unstartedRes.targetAirDateIso)

        // Started show whose next unwatched episode is future/unreleased must resolve target as unreleased
        val partialDetail = MediaDetail(
            item = MediaItem("tmdb:103", "src_tmdb", MediaType.SERIES, "Airing Show", releaseDate = "2026-09-01", year = 2026),
            seasons = listOf(Season(1, "Season 1", listOf(pastEp, Episode("s1e2", 1, 2, "Next", released = "2026-10-14")))),
            showStatus = "Returning Series",
        )
        val watchedEp1 = listOf(
            WatchProgress("tmdb:103", MediaType.SERIES, "Airing Show", season = 1, episode = 1, positionMs = 1000, durationMs = 1000, completed = true),
        )
        val partialRes = ShowProgressResolver.resolve(partialDetail, watchedEp1, WatchedIndex.EMPTY, todayIso = today)
        assertTrue(partialRes.isTargetUnreleased)
        assertEquals(1, partialRes.targetSeason)
        assertEquals(2, partialRes.targetEpisode)
        assertEquals("2026-10-14", partialRes.targetAirDateIso)

        // EN / FR badge and hero button formatting
        assertEquals("In 5 days", ShowProgressResolver.formatUnreleasedEpisodeBadge("2026-10-14", isFrench = false, todayIso = today))
        assertEquals("Dans 5 jours", ShowProgressResolver.formatUnreleasedEpisodeBadge("2026-10-14", isFrench = true, todayIso = today))
        assertEquals("In 1 day", ShowProgressResolver.formatUnreleasedEpisodeBadge("2026-10-10", isFrench = false, todayIso = today))
        assertEquals("Dans 1 jour", ShowProgressResolver.formatUnreleasedEpisodeBadge("2026-10-10", isFrench = true, todayIso = today))
        assertEquals("Releases Oct 24, 2026", ShowProgressResolver.formatUnreleasedEpisodeBadge("2026-10-24", isFrench = false, todayIso = today))
        assertEquals("Sort le 24 oct. 2026", ShowProgressResolver.formatUnreleasedEpisodeBadge("2026-10-24", isFrench = true, todayIso = today))
        assertEquals("Not Released • TBA", ShowProgressResolver.formatUnreleasedEpisodeBadge(null, isFrench = false, todayIso = today))
        assertEquals("Pas encore sorti • À venir", ShowProgressResolver.formatUnreleasedEpisodeBadge(null, isFrench = true, todayIso = today))

        assertEquals("S1 E1 • Releases Oct 14", ShowProgressResolver.formatUpcomingHeroButtonLabel(1, 1, "2026-10-14", isFrench = false))
        assertEquals("S1 E1 • Sort le 14 oct.", ShowProgressResolver.formatUpcomingHeroButtonLabel(1, 1, "2026-10-14", isFrench = true))
        assertEquals("Coming Soon • TBA", ShowProgressResolver.formatUpcomingHeroButtonLabel(1, 1, null, isFrench = false))
        assertEquals("Bientôt • À venir", ShowProgressResolver.formatUpcomingHeroButtonLabel(1, 1, null, isFrench = true))
    }

    @Test
    fun alertToastSplittingAndVariantInferenceCoverEnAndFrNotifications() {
        val ipSplit = dev.couchplay.shared.ui.components.splitAlertToastMessage(
            "IP protection unavailable right now — connected directly",
        )
        assertEquals("IP protection unavailable right now" to "Connected directly", ipSplit)

        val wlSplit = dev.couchplay.shared.ui.components.splitAlertToastMessage(
            "Added to Watchlist · The Expanse",
        )
        assertEquals("Added to Watchlist" to "The Expanse", wlSplit)

        val explicitSplit = dev.couchplay.shared.ui.components.splitAlertToastMessage(
            "Title here",
            explicitDescription = "Details here",
        )
        assertEquals("Title here" to "Details here", explicitSplit)

        val plainSplit = dev.couchplay.shared.ui.components.splitAlertToastMessage("List hidden")
        assertEquals("List hidden" to null, plainSplit)

        val simklSyncedEn = dev.couchplay.shared.ui.components.splitAlertToastMessage(
            "Synced Simkl (1 watching · 2 release alerts)",
        )
        assertEquals("Synced Simkl" to "1 watching · 2 release alerts", simklSyncedEn)

        val simklSyncedFr = dev.couchplay.shared.ui.components.splitAlertToastMessage(
            "Simkl synchronisé (1 en cours · 2 alertes de sorties)",
        )
        assertEquals("Simkl synchronisé" to "1 en cours · 2 alertes de sorties", simklSyncedFr)

        val parenNoMidSplit = dev.couchplay.shared.ui.components.splitAlertToastMessage(
            "Marked \"Invasion\" as watched (synced to Simkl)",
        )
        assertEquals("Marked \"Invasion\" as watched (synced to Simkl)" to null, parenNoMidSplit)

        // Variant inference EN & FR
        assertEquals(
            dev.couchplay.shared.ui.components.AlertToastVariant.WARNING,
            dev.couchplay.shared.ui.components.inferAlertToastVariant("IP protection unavailable right now — connected directly"),
        )
        assertEquals(
            dev.couchplay.shared.ui.components.AlertToastVariant.WARNING,
            dev.couchplay.shared.ui.components.inferAlertToastVariant("Protection IP indisponible — connexion directe"),
        )
        assertEquals(
            dev.couchplay.shared.ui.components.AlertToastVariant.WARNING,
            dev.couchplay.shared.ui.components.inferAlertToastVariant("This episode hasn't released yet"),
        )
        assertEquals(
            dev.couchplay.shared.ui.components.AlertToastVariant.WARNING,
            dev.couchplay.shared.ui.components.inferAlertToastVariant("Cet épisode n'est pas encore sorti"),
        )
        assertEquals(
            dev.couchplay.shared.ui.components.AlertToastVariant.SUCCESS,
            dev.couchplay.shared.ui.components.inferAlertToastVariant("Added to Watchlist · The Expanse"),
        )
        assertEquals(
            dev.couchplay.shared.ui.components.AlertToastVariant.SUCCESS,
            dev.couchplay.shared.ui.components.inferAlertToastVariant("Ajouté à la liste à voir · The Expanse"),
        )
        assertEquals(
            dev.couchplay.shared.ui.components.AlertToastVariant.INFO,
            dev.couchplay.shared.ui.components.inferAlertToastVariant("Removed from Watchlist · The Expanse"),
        )
        assertEquals(
            dev.couchplay.shared.ui.components.AlertToastVariant.INFO,
            dev.couchplay.shared.ui.components.inferAlertToastVariant("Retiré de « Favorites »"),
        )
        assertEquals(
            dev.couchplay.shared.ui.components.AlertToastVariant.ERROR,
            dev.couchplay.shared.ui.components.inferAlertToastVariant("Could not update Simkl list."),
        )
        assertEquals(
            dev.couchplay.shared.ui.components.AlertToastVariant.ERROR,
            dev.couchplay.shared.ui.components.inferAlertToastVariant("Échec vérification TorBox : invalid key"),
        )
    }
}
