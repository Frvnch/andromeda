package dev.couchplay.shared

import dev.couchplay.shared.data.cloud.CloudAccountClient
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.data.sources.DiscoverMediaFilter
import dev.couchplay.shared.data.sources.DiscoverSortOption
import dev.couchplay.shared.data.sources.StremioAddonProvider
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.WatchedIndex
import dev.couchplay.shared.model.WatchedTitleRecord
import dev.couchplay.shared.platform.DohDnsParser
import dev.couchplay.shared.ui.DiscoverUiState
import dev.couchplay.shared.ui.components.CardQuickActionId
import dev.couchplay.shared.ui.components.QuickActionsKeyGate
import dev.couchplay.shared.ui.components.TvLongPressState
import dev.couchplay.shared.ui.components.buildCardQuickActions
import dev.couchplay.shared.ui.components.optimizeTmdbUrlForTv
import dev.couchplay.shared.ui.i18n.EnglishStrings
import dev.couchplay.shared.ui.i18n.FrenchStrings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TvFixesAndQuickActionsTest {

    @Test
    fun shortPressFiresClickOnlyAndNeverLongClick() = runTest {
        var now = 1_000L
        val state = TvLongPressState(holdThresholdMs = 500L, nowMs = { now })
        var shortClicks = 0
        var longClicks = 0

        assertTrue(state.onSelectKeyDown(this) { longClicks++ })
        advanceTimeBy(200L)
        now += 200L
        assertTrue(state.onSelectKeyUp { shortClicks++ })
        advanceTimeBy(600L)
        runCurrent()

        assertEquals(1, shortClicks, "Short OK/Select press must open details")
        assertEquals(0, longClicks, "Short press must never trigger long-press menu")
    }

    @Test
    fun longPressViaTimerCancelsShortClickOnRelease() = runTest {
        var now = 1_000L
        val state = TvLongPressState(holdThresholdMs = 500L, nowMs = { now })
        var shortClicks = 0
        var longClicks = 0

        state.onSelectKeyDown(this) { longClicks++ }
        advanceTimeBy(500L)
        runCurrent()
        now += 500L

        assertEquals(1, longClicks, "Holding OK/Select for 500ms must open quick-actions menu")
        assertTrue(state.longPressTriggered)

        // Repeated KeyDown while still held must not fire a second time
        state.onSelectKeyDown(this) { longClicks++ }
        assertEquals(1, longClicks)

        // Releasing OK/Select after long-press must NOT open Details underneath
        state.onSelectKeyUp { shortClicks++ }
        assertEquals(0, shortClicks, "Releasing OK/Select after long-press must cancel short click")
    }

    @Test
    fun longPressViaRepeatedKeyDownCancelsShortClickOnRelease() = runTest {
        var now = 1_000L
        val state = TvLongPressState(holdThresholdMs = 500L, nowMs = { now })
        var shortClicks = 0
        var longClicks = 0

        state.onSelectKeyDown(this) { longClicks++ }
        now += 250L
        state.onSelectKeyDown(this) { longClicks++ }
        assertEquals(0, longClicks)

        now += 260L
        state.onSelectKeyDown(this) { longClicks++ }
        assertEquals(1, longClicks)

        state.onSelectKeyUp { shortClicks++ }
        assertEquals(0, shortClicks)
    }

    @Test
    fun cancelOnFocusLossOrDpadAbortsPendingLongPress() = runTest {
        val state = TvLongPressState(holdThresholdMs = 500L)
        var shortClicks = 0
        var longClicks = 0

        state.onSelectKeyDown(this) { longClicks++ }
        advanceTimeBy(250L)
        state.cancel()
        advanceTimeBy(500L)
        runCurrent()

        // Stray KeyUp after cancel must be ignored
        state.onSelectKeyUp { shortClicks++ }
        assertEquals(0, longClicks)
        assertEquals(0, shortClicks)
    }

    @Test
    fun quickActionsKeyGateSwallowsHeldRepeatsAndReleaseWithoutClickingTopOption() {
        var now = 1_000L
        var externalHold = true
        val gate = QuickActionsKeyGate(
            nowMs = { now },
            initialGuardMs = 300L,
            isHoldActiveExternally = { externalHold },
            clearExternalHold = { externalHold = false },
        )

        // User keeps holding OK after modal opens -> Android sends repeated KeyDown events
        now = 1_060L
        assertTrue(gate.onKeyEvent(Key.DirectionCenter, KeyEventType.KeyDown, isRepeat = true))
        now = 1_120L
        assertTrue(gate.onKeyEvent(Key.DirectionCenter, KeyEventType.KeyDown, isRepeat = true))
        now = 1_600L
        assertTrue(gate.onKeyEvent(Key.DirectionCenter, KeyEventType.KeyDown, isRepeat = true))
        assertFalse(gate.freshPressArmed, "Repeated KeyDown must NEVER arm a click")

        // User finally releases OK -> KeyUp must be swallowed so top option is NOT clicked
        now = 1_650L
        assertTrue(gate.onKeyEvent(Key.DirectionCenter, KeyEventType.KeyUp, isRepeat = false))
        assertTrue(gate.initialHoldCleared)
        assertFalse(externalHold)

        // User navigates down with D-pad -> must pass through immediately
        now = 1_720L
        assertFalse(gate.onKeyEvent(Key.DirectionDown, KeyEventType.KeyDown, isRepeat = false))
        assertFalse(gate.onKeyEvent(Key.DirectionDown, KeyEventType.KeyUp, isRepeat = false))

        // User presses OK freshly on chosen item -> KeyDown + KeyUp must pass through to trigger action
        now = 1_800L
        assertFalse(gate.onKeyEvent(Key.DirectionCenter, KeyEventType.KeyDown, isRepeat = false))
        assertTrue(gate.freshPressArmed)
        now = 1_860L
        assertFalse(gate.onKeyEvent(Key.DirectionCenter, KeyEventType.KeyUp, isRepeat = false))
        assertFalse(gate.freshPressArmed)
    }

    @Test
    fun quickActionsKeyGateAllowsImmediateClickWhenActivityWindowHandledRelease() {
        var now = 2_000L
        var externalHold = true
        val gate = QuickActionsKeyGate(
            nowMs = { now },
            initialGuardMs = 300L,
            isHoldActiveExternally = { externalHold },
            clearExternalHold = { externalHold = false },
        )

        // Activity window caught the release KeyUp and cleared externalHold
        now = 2_080L
        externalHold = false

        // User immediately taps OK on the modal -> fresh KeyDown + KeyUp must succeed
        now = 2_120L
        assertFalse(gate.onKeyEvent(Key.DirectionCenter, KeyEventType.KeyDown, isRepeat = false))
        assertTrue(gate.freshPressArmed)
        now = 2_170L
        assertFalse(gate.onKeyEvent(Key.DirectionCenter, KeyEventType.KeyUp, isRepeat = false))
    }

    @Test
    fun currentlyWatchingQuickActionsMirrorMacPcSimklException() {
        val localCwActions = buildCardQuickActions(
            isWatched = false,
            isInWatchlist = false,
            isInFavorites = false,
            canRemoveFromCurrentlyWatching = true,
            isUnreleased = false,
            strings = EnglishStrings,
        )
        assertTrue(
            localCwActions.any { it.id == CardQuickActionId.REMOVE_FROM_CURRENTLY_WATCHING },
            "Local Continue Watching card must show 'Remove from Currently Watching'",
        )

        val simklCwActions = buildCardQuickActions(
            isWatched = false,
            isInWatchlist = true,
            isInFavorites = true,
            canRemoveFromCurrentlyWatching = false,
            isUnreleased = false,
            strings = EnglishStrings,
        )
        assertFalse(
            simklCwActions.any { it.id == CardQuickActionId.REMOVE_FROM_CURRENTLY_WATCHING },
            "Simkl-synced Currently Watching card must NOT show 'Remove from Currently Watching' (matches Mac/PC)",
        )
        assertEquals("Remove from Watchlist", simklCwActions.first { it.id == CardQuickActionId.TOGGLE_WATCHLIST }.label)
        assertEquals("Remove from Favorites", simklCwActions.first { it.id == CardQuickActionId.TOGGLE_FAVORITE }.label)
    }

    @Test
    fun simklSyncPayloadAndWatchedIndexRemovalWorkCleanly() {
        val client = SimklClient()
        val movie = MediaItem(
            id = "tt0133093",
            sourceId = "src_tmdb",
            type = MediaType.MOVIE,
            title = "The Matrix",
            year = 1999,
            imdbId = "tt0133093",
            tmdbId = "603",
        )
        val payload = client.buildItemSyncPayloadJson(movie, toList = "plantowatch")
        assertTrue(payload.contains("\"movies\""))
        assertTrue(payload.contains("\"to\":\"plantowatch\""))
        assertTrue(payload.contains("\"imdb\":\"tt0133093\""))
        assertTrue(payload.contains("\"tmdb\":603"))

        val watched = WatchedIndex.fromRecords(
            listOf(
                WatchedTitleRecord(
                    type = MediaType.MOVIE,
                    title = "The Matrix",
                    year = 1999,
                    imdbId = "tt0133093",
                    tmdbId = "603",
                ),
            ),
        )
        assertTrue(watched.isWatched(movie))
        val afterUnmark = watched.without(movie)
        assertFalse(afterUnmark.isWatched(movie), "Unmarking watched must clear watched state immediately")
    }

    @Test
    fun librarySyncButtonLabelsAreLocalized() {
        assertEquals("Sync", EnglishStrings.librarySyncBtn)
        assertEquals("Syncing...", EnglishStrings.librarySyncingBtn)
        assertEquals("Synchroniser", FrenchStrings.librarySyncBtn)
        assertEquals("Synchronisation...", FrenchStrings.librarySyncingBtn)
    }

    @Test
    fun discoverDefaultStateAndSingularGenreParsingWork() {
        val defaults = DiscoverUiState()
        assertEquals(DiscoverMediaFilter.ALL, defaults.mediaFilter)
        assertEquals(DiscoverSortOption.MOST_POPULAR, defaults.sortOption)
        assertEquals(null, defaults.selectedGenreId)

        val provider = StremioAddonProvider(id = "src_tmdb", name = "TMDB", rawBaseUrl = "https://tmdb.elfhosted.com")
        val sampleJson = """
            {"metas":[
              {"id":"tmdb:1300968","name":"Sample Movie","genre":["Science Fiction","Action"],"poster":"https://image.tmdb.org/t/p/w342/abc.jpg","background":"https://image.tmdb.org/t/p/w1280/bg.jpg","imdbRating":"7.7","year":"2026","type":"movie"}
            ]}
        """.trimIndent()
        val parsed = provider.parseMetasArray(sampleJson, MediaType.MOVIE)
        assertEquals(1, parsed.size)
        assertEquals(listOf("Science Fiction", "Action"), parsed.first().genres)
    }

    @Test
    fun tvImageUrlDownsamplingProducesValidTmdbBuckets() {
        assertEquals(
            "https://image.tmdb.org/t/p/w342/abc.jpg",
            optimizeTmdbUrlForTv("https://image.tmdb.org/t/p/original/abc.jpg", tvWidthPx = 340),
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w500/bg.jpg",
            optimizeTmdbUrlForTv("https://image.tmdb.org/t/p/w1280/bg.jpg", tvWidthPx = 420),
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w185/small.jpg",
            optimizeTmdbUrlForTv("https://image.tmdb.org/t/p/w185/small.jpg", tvWidthPx = 420),
        )
    }

    @Test
    fun cloudBaseUrlNormalizationStripsAccidentalInternalSpaces() {
        assertEquals(
            "https://andromeda-cloud.andromeda-cinema.workers.dev",
            CloudAccountClient.normalizeBaseUrl("https:// andromeda-cloud.andromeda-cinema.workers.dev/ "),
        )
        assertEquals(
            "https://andromeda-cloud.andromeda-cinema.workers.dev",
            CloudAccountClient.normalizeBaseUrl(" \u200Bandromeda-cloud.andromeda-cinema.workers.dev/\n"),
        )
    }

    @Test
    fun dohDnsParserFiltersSinkholesAndClassifiesHostsCleanly() {
        assertTrue(DohDnsParser.isPublicDomainForDoh("andromeda-cloud.andromeda-cinema.workers.dev"))
        assertFalse(DohDnsParser.isPublicDomainForDoh("1.1.1.1"))
        assertFalse(DohDnsParser.isPublicDomainForDoh("192.168.4.1"))
        assertFalse(DohDnsParser.isPublicDomainForDoh("localhost"))
        assertFalse(DohDnsParser.isPublicDomainForDoh("chromecast.local"))

        val sampleDoh = """
            {"Status":0,"Answer":[
              {"name":"andromeda-cloud.andromeda-cinema.workers.dev","type":5,"TTL":200,"data":"alias.example."},
              {"name":"andromeda-cloud.andromeda-cinema.workers.dev","type":1,"TTL":180,"data":"0.0.0.0"},
              {"name":"andromeda-cloud.andromeda-cinema.workers.dev","type":1,"TTL":253,"data":"172.64.80.1"},
              {"name":"andromeda-cloud.andromeda-cinema.workers.dev","type":1,"TTL":120,"data":"127.0.0.1"}
            ]}
        """.trimIndent()
        val parsed = DohDnsParser.parseIpv4Answers(sampleDoh)
        assertEquals(listOf("172.64.80.1"), parsed.ipv4Addresses)
        assertEquals(253L, parsed.minTtlSeconds)
    }
}
