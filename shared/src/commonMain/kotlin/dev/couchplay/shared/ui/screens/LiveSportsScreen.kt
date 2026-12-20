package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsHockey
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.couchplay.shared.data.sources.EspnSportsDirectory
import dev.couchplay.shared.data.sources.EspnTeam
import dev.couchplay.shared.data.sources.LiveSportsProvider
import dev.couchplay.shared.data.sources.SportsCountryEntity
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.platform.formatEpochDateTime
import dev.couchplay.shared.ui.LocalBrowseViewStateStore
import dev.couchplay.shared.ui.NavTab
import dev.couchplay.shared.ui.components.CrtWarpBackground
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalDesktopScrollAxisLock
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.LocalTvBrowseNavCoordinator
import dev.couchplay.shared.ui.components.ResilientCardImage
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.TvDialogWrapper
import dev.couchplay.shared.ui.components.TvModalFocusEffect
import dev.couchplay.shared.ui.components.fluidHorizontalWheelScroll
import dev.couchplay.shared.ui.components.rememberOptimizedImageModel
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.rememberCardRestoreFocusRequester
import dev.couchplay.shared.ui.rememberPendingFocusKeyFor
import dev.couchplay.shared.ui.rememberPersistentLazyGridState
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import kotlinx.coroutines.launch

private sealed interface LiveTeamFilter {
    data object AllTeams : LiveTeamFilter
    data object Favorites : LiveTeamFilter
    data object Country : LiveTeamFilter
    data class SpecificTeam(val teamId: String) : LiveTeamFilter
}

/**
 * Live Sports Tab redesigned to mirror the Discover tab:
 * - Header: clean Live Sports title (zero red live-count dots) + Settings helper note & shortcut + Refresh.
 * - Top bar: User's enabled sports from the strict 8-sport whitelist.
 * - Second row (team sports only): All Teams | Favorites | [Country Name] | ESPN logo-only team pills.
 *   Hidden completely for Motorsports, MMA & Boxing, and Tennis.
 * - Movie-sized Live Event cards matching Discover's exact 2:3 poster grid density.
 */
@Composable
fun LiveSportsScreen(
    snapshot: LiveSportsProvider.LiveSportsSnapshot,
    preferences: UserPreferences = UserPreferences(),
    espnTeams: List<EspnTeam> = emptyList(),
    selectedSportIdState: String? = null,
    onSelectSportId: (String) -> Unit = {},
    loading: Boolean,
    canAccessAdmin: Boolean,
    onRefresh: () -> Unit,
    onOpenLiveSportsSettings: () -> Unit = {},
    onOpenAdminSettings: () -> Unit,
    onGetEventProviders: (MediaItem) -> List<LiveSportsProvider.LiveEventProviderOption>,
    onLaunchLiveEvent: (event: MediaItem, preferredAddonId: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val accent = LocalAndromedaAccent.current
    val isTv = LocalIsTvDevice.current
    val scope = rememberCoroutineScope()
    val viewStateStore = LocalBrowseViewStateStore.current
    val navCoordinator = LocalTvBrowseNavCoordinator.current
    val topSportFocus = remember { FocusRequester() }
    val pageKey = "tab_${NavTab.LIVE_SPORTS.name}"
    val pendingFocusKey = rememberPendingFocusKeyFor(pageKey)
    val sportListState = rememberLazyListState()
    val teamGridState = rememberLazyGridState()
    val axisLock = LocalDesktopScrollAxisLock.current

    DisposableEffect(navCoordinator, topSportFocus) {
        navCoordinator.firstContentFocusRequester = topSportFocus
        onDispose {
            if (navCoordinator.firstContentFocusRequester === topSportFocus) {
                navCoordinator.firstContentFocusRequester = null
            }
        }
    }

    if (isTv) {
        DisposableEffect(navCoordinator, sportListState, teamGridState) {
            val unregister = navCoordinator.registerCarouselReset {
                if (sportListState.firstVisibleItemIndex != 0 || sportListState.firstVisibleItemScrollOffset != 0) {
                    scope.launch { runCatching { sportListState.scrollToItem(0, 0) } }
                }
                if (teamGridState.firstVisibleItemIndex != 0 || teamGridState.firstVisibleItemScrollOffset != 0) {
                    scope.launch { runCatching { teamGridState.scrollToItem(0, 0) } }
                }
            }
            onDispose { unregister() }
        }
    }

    val enabledSports = remember(preferences.enabledLiveSports) {
        preferences.orderedEnabledLiveSports()
    }

    val selectedSportId = remember(enabledSports, selectedSportIdState) {
        enabledSports.firstOrNull { it.equals(selectedSportIdState, ignoreCase = true) }
            ?: enabledSports.firstOrNull()
    }

    val isTeamSport = selectedSportId != null && selectedSportId in UserPreferences.TEAM_LIVE_SPORTS
    var teamFilter by remember(selectedSportId) { mutableStateOf<LiveTeamFilter>(LiveTeamFilter.AllTeams) }
    val focusedTeamCaptionState = remember(selectedSportId) { mutableStateOf<String?>(null) }

    val favoriteCountryCode = preferences.favoriteSportsCountry?.takeIf { it.isNotBlank() }
    val favoriteCountryLabel = remember(favoriteCountryCode, strings.isFrench) {
        EspnSportsDirectory.countryDisplayName(favoriteCountryCode, strings.isFrench)
    }

    // If the user cleared their favorite country in Settings while on the Country tab, fall back cleanly
    LaunchedEffect(favoriteCountryCode, teamFilter) {
        if (teamFilter is LiveTeamFilter.Country && favoriteCountryCode == null) {
            teamFilter = LiveTeamFilter.AllTeams
        }
    }

    val sportEvents = remember(snapshot.allEvents, selectedSportId) {
        if (selectedSportId == null) emptyList()
        else snapshot.eventsFor(selectedSportId)
    }

    val sportTeams = remember(espnTeams, selectedSportId, preferences.favoriteSportsTeamIds, sportEvents) {
        if (selectedSportId == null || selectedSportId !in UserPreferences.TEAM_LIVE_SPORTS) {
            emptyList()
        } else {
            val forSport = espnTeams.filter { it.sportId.equals(selectedSportId, ignoreCase = true) }
            val favIds = preferences.favoriteSportsTeamIds
            val playingIds = if (sportEvents.isEmpty()) {
                emptySet()
            } else {
                forSport.filter { team -> sportEvents.any { ev -> EspnSportsDirectory.matchesEvent(team, ev) } }
                    .mapTo(HashSet()) { it.id }
            }
            forSport.sortedWith(
                compareByDescending<EspnTeam> { it.id in favIds }
                    .thenByDescending { it.id in playingIds }
                    .thenBy { it.displayName.lowercase() },
            )
        }
    }

    val favoriteTeamsForSport = remember(sportTeams, preferences.favoriteSportsTeamIds) {
        sportTeams.filter { it.id in preferences.favoriteSportsTeamIds }
    }

    val filteredEvents = remember(sportEvents, teamFilter, isTeamSport, favoriteTeamsForSport, favoriteCountryCode, sportTeams) {
        if (!isTeamSport) {
            sportEvents
        } else {
            when (val filter = teamFilter) {
                is LiveTeamFilter.AllTeams -> sportEvents
                is LiveTeamFilter.Favorites -> {
                    if (favoriteTeamsForSport.isEmpty()) emptyList()
                    else sportEvents.filter { ev ->
                        favoriteTeamsForSport.any { team -> EspnSportsDirectory.matchesEvent(team, ev) }
                    }
                }
                is LiveTeamFilter.Country -> {
                    val code = favoriteCountryCode
                    if (code.isNullOrBlank()) sportEvents
                    else sportEvents.filter { ev ->
                        EspnSportsDirectory.matchesCountryEvent(code, ev, sportTeams)
                    }
                }
                is LiveTeamFilter.SpecificTeam -> {
                    val chosenTeam = sportTeams.firstOrNull { it.id == filter.teamId }
                    if (chosenTeam == null) sportEvents
                    else sportEvents.filter { ev -> EspnSportsDirectory.matchesEvent(chosenTeam, ev) }
                }
            }
        }
    }

    val liveNowEvents = remember(filteredEvents) { filteredEvents.filter { it.isLiveNow } }
    val upcomingEvents = remember(filteredEvents) { filteredEvents.filter { !it.isLiveNow } }

    var pickerEvent by remember { mutableStateOf<MediaItem?>(null) }
    var pickerProviders by remember { mutableStateOf<List<LiveSportsProvider.LiveEventProviderOption>>(emptyList()) }

    fun onEventClick(event: MediaItem) {
        val providers = onGetEventProviders(event)
        if (providers.size >= 2) {
            pickerEvent = event
            pickerProviders = providers
        } else {
            onLaunchLiveEvent(event, providers.firstOrNull()?.addonId)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        CrtWarpBackground(intensity = 0.08f)

        if (!snapshot.configured && !loading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 48.dp, vertical = if (isTv) 24.dp else 124.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(CouchColors.GlassElevated)
                        .border(1.dp, CouchColors.GlassRimSoft, RoundedCornerShape(22.dp))
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color(0x22FFFFFF)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SportsHockey,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Text(
                        text = strings.sportsUnconfiguredTitle,
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp),
                        color = Color.White,
                    )
                    Text(
                        text = strings.sportsUnconfiguredBody,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CouchColors.TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvActionButton(
                            label = strings.sportsCustomizeBtn,
                            leadingIcon = Icons.Rounded.Settings,
                            compact = true,
                            onClick = onOpenLiveSportsSettings,
                        )
                        if (canAccessAdmin) {
                            TvActionButton(
                                label = strings.sportsConfigureInAdminBtn,
                                primary = true,
                                compact = true,
                                onClick = onOpenAdminSettings,
                            )
                        }
                    }
                }
            }
            return
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = if (isTv) 72.dp else 80.dp),
        ) {
            // Header row mirroring DiscoverScreen (clean title + subtle Settings notice + quick-jump button + Refresh)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 44.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SportsHockey,
                            contentDescription = null,
                            tint = accent.primary,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = strings.sportsEyebrow,
                            color = accent.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                        )
                    }
                    Text(
                        text = strings.sportsTitle,
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 30.sp),
                        color = Color.White,
                    )
                    Text(
                        text = strings.sportsSettingsHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CouchColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = if (isTv) {
                        Modifier
                            .onFocusChanged { state ->
                                if (state.hasFocus) navCoordinator.scrollToTop()
                            }
                            .onPreviewKeyEvent { ev ->
                                if (ev.key == Key.DirectionUp && ev.type == KeyEventType.KeyDown) {
                                    navCoordinator.focusTopNav()
                                } else {
                                    false
                                }
                            }
                    } else {
                        Modifier
                    },
                ) {
                    TvActionButton(
                        label = strings.sportsCustomizeBtn,
                        leadingIcon = Icons.Rounded.Settings,
                        compact = true,
                        onClick = onOpenLiveSportsSettings,
                    )
                    TvActionButton(
                        label = if (loading) strings.sportsRefreshingBtn else strings.sportsRefreshBtn,
                        leadingIcon = Icons.Rounded.Refresh,
                        compact = true,
                        onClick = onRefresh,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Top Bar — User's enabled Sports from the 8-sport whitelist (zero red dots or counts)
            if (enabledSports.isNotEmpty()) {
                LazyRow(
                    state = sportListState,
                    userScrollEnabled = !axisLock.enabled,
                    contentPadding = PaddingValues(
                        start = 44.dp,
                        end = 44.dp,
                        top = if (isTv) 4.dp else 2.dp,
                        bottom = if (isTv) 4.dp else 2.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .fluidHorizontalWheelScroll(sportListState, axisLock)
                        .then(
                            if (isTv) {
                                Modifier
                                    .onFocusChanged { state ->
                                        if (state.hasFocus) navCoordinator.scrollToTop()
                                    }
                                    .onPreviewKeyEvent { ev ->
                                        if (ev.key == Key.DirectionUp && ev.type == KeyEventType.KeyDown) {
                                            navCoordinator.focusTopNav()
                                        } else {
                                            false
                                        }
                                    }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    items(enabledSports, key = { "sport_tab_$it" }) { sportId ->
                        val selected = selectedSportId == sportId
                        val isAnchor = selected || (selectedSportId == null && sportId == enabledSports.firstOrNull())
                        FocusableSurface(
                            onClick = { onSelectSportId(sportId) },
                            modifier = if (isAnchor) Modifier.focusRequester(topSportFocus) else Modifier,
                            shape = RoundedCornerShape(999.dp),
                            containerColor = if (selected) Color.White else CouchColors.SurfaceDark,
                            focusedContainerColor = Color.White,
                            border = BorderStroke(1.dp, if (selected) Color.White else CouchColors.GlassRimSoft),
                            focusedBorder = BorderStroke(if (isTv) 2.5.dp else 1.5.dp, accent.primary),
                            scaleOnFocus = 1.03f,
                        ) { focused ->
                            Text(
                                text = strings.sportLabel(sportId),
                                color = if (selected || focused) CouchColors.BgVoid else CouchColors.TextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(
                color = Color(0x14FFFFFF),
                modifier = Modifier.padding(horizontal = 44.dp),
            )
            Spacer(Modifier.height(10.dp))

            // Main Split Workspace: Large Live Sports Event Grid on the Left + Vertical Team & Filter Rail on the Right
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                // Left Pane: Event Cards Grid (uses full vertical height for larger, cleaner broadcast cards)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    when {
                        enabledSports.isEmpty() -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(strings.sportsAllDisabledTitle, color = CouchColors.TextSecondary)
                                    TvActionButton(
                                        label = strings.sportsCustomizeBtn,
                                        leadingIcon = Icons.Rounded.Settings,
                                        primary = true,
                                        compact = true,
                                        onClick = onOpenLiveSportsSettings,
                                    )
                                }
                            }
                        }

                        loading && snapshot.allEvents.isEmpty() -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                            }
                        }

                        liveNowEvents.isEmpty() && upcomingEvents.isEmpty() -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    val emptyMsg = when {
                                        teamFilter is LiveTeamFilter.Favorites && favoriteTeamsForSport.isEmpty() ->
                                            strings.sportsNoFavoriteTeamsTitle
                                        teamFilter !is LiveTeamFilter.AllTeams ->
                                            strings.sportsNoMatchingEventsTitle
                                        else -> strings.sportsEmptyTitle
                                    }
                                    Text(emptyMsg, color = CouchColors.TextSecondary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (teamFilter !is LiveTeamFilter.AllTeams) {
                                            TvActionButton(
                                                label = strings.sportsShowAllTeamsBtn,
                                                primary = true,
                                                compact = true,
                                                onClick = { teamFilter = LiveTeamFilter.AllTeams },
                                            )
                                        }
                                        if (teamFilter is LiveTeamFilter.Favorites && favoriteTeamsForSport.isEmpty()) {
                                            TvActionButton(
                                                label = strings.sportsCustomizeBtn,
                                                leadingIcon = Icons.Rounded.Settings,
                                                compact = true,
                                                onClick = onOpenLiveSportsSettings,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            val gridState = rememberPersistentLazyGridState(
                                key = "${pageKey}::${selectedSportId.orEmpty()}",
                                itemCount = liveNowEvents.size + upcomingEvents.size + 2,
                            )
                            DisposableEffect(navCoordinator, gridState, isTv) {
                                val scrollTopHandler: () -> Unit = {
                                    if (isTv && (gridState.firstVisibleItemIndex != 0 || gridState.firstVisibleItemScrollOffset != 0)) {
                                        scope.launch { gridState.scrollToItem(0, 0) }
                                    }
                                }
                                navCoordinator.onScrollToTop = scrollTopHandler
                                onDispose {
                                    if (navCoordinator.onScrollToTop === scrollTopHandler) navCoordinator.onScrollToTop = null
                                }
                            }
                            LaunchedEffect(gridState, navCoordinator) {
                                snapshotFlow {
                                    gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset <= 40
                                }.collect { atTop ->
                                    if (atTop) navCoordinator.onScrolledToTop?.invoke()
                                    else navCoordinator.onScrolledBelowTop?.invoke()
                                }
                            }

                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Adaptive(if (isTv) 290.dp else 310.dp),
                                contentPadding = PaddingValues(
                                    start = 44.dp,
                                    end = if (isTeamSport) 20.dp else 44.dp,
                                    top = 6.dp,
                                    bottom = 44.dp,
                                ),
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalArrangement = Arrangement.spacedBy(24.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                if (liveNowEvents.isNotEmpty()) {
                                    item(key = "hdr_live_now", span = { GridItemSpan(maxLineSpan) }, contentType = "section_header") {
                                        Text(
                                            text = strings.sportsLiveNow,
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White,
                                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
                                        )
                                    }
                                    items(
                                        items = liveNowEvents,
                                        key = { "live_${it.id}" },
                                        contentType = { "sport_event" },
                                    ) { ev ->
                                        val cardKey = "live_${ev.id}"
                                        val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                                        val matchedPair = remember(ev.id, sportTeams) {
                                            if (sportTeams.isEmpty()) null to null
                                            else EspnSportsDirectory.matchedTeamPairForEvent(ev, sportTeams)
                                        }
                                        LiveSportEventCard(
                                            event = ev,
                                            leftTeam = matchedPair.first,
                                            rightTeam = matchedPair.second,
                                            focusRequester = restoreFocus,
                                            onClick = {
                                                viewStateStore.saveScrollPosition(
                                                    "${pageKey}::${selectedSportId.orEmpty()}",
                                                    gridState.firstVisibleItemIndex,
                                                    gridState.firstVisibleItemScrollOffset,
                                                )
                                                viewStateStore.recordClickedCard(pageKey, cardKey)
                                                onEventClick(ev)
                                            },
                                        )
                                    }
                                }

                                if (upcomingEvents.isNotEmpty()) {
                                    item(key = "hdr_upcoming", span = { GridItemSpan(maxLineSpan) }, contentType = "section_header") {
                                        Text(
                                            text = strings.sportsUpcomingToday,
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White,
                                            modifier = Modifier.padding(
                                                top = if (liveNowEvents.isNotEmpty()) 14.dp else 2.dp,
                                                bottom = 2.dp,
                                            ),
                                        )
                                    }
                                    items(
                                        items = upcomingEvents,
                                        key = { "up_${it.id}" },
                                        contentType = { "sport_event" },
                                    ) { ev ->
                                        val cardKey = "up_${ev.id}"
                                        val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                                        val matchedPair = remember(ev.id, sportTeams) {
                                            if (sportTeams.isEmpty()) null to null
                                            else EspnSportsDirectory.matchedTeamPairForEvent(ev, sportTeams)
                                        }
                                        LiveSportEventCard(
                                            event = ev,
                                            leftTeam = matchedPair.first,
                                            rightTeam = matchedPair.second,
                                            focusRequester = restoreFocus,
                                            onClick = {
                                                viewStateStore.saveScrollPosition(
                                                    "${pageKey}::${selectedSportId.orEmpty()}",
                                                    gridState.firstVisibleItemIndex,
                                                    gridState.firstVisibleItemScrollOffset,
                                                )
                                                viewStateStore.recordClickedCard(pageKey, cardKey)
                                                onEventClick(ev)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Right Pane: Vertical Team & Country Filter Rail (Team Sports ONLY: Hockey, Basketball, Football, Baseball, Soccer)
                // Completely hidden for Motorsports, MMA & Boxing, and Tennis.
                if (isTeamSport) {
                    val selectedTeamName = remember(teamFilter, sportTeams) {
                        (teamFilter as? LiveTeamFilter.SpecificTeam)?.let { sel ->
                            sportTeams.firstOrNull { it.id == sel.teamId }?.displayName
                        }
                    }
                    Column(
                        modifier = Modifier
                            .padding(end = 44.dp, top = 6.dp, bottom = 24.dp)
                            .width(if (isTv) 252.dp else 284.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(18.dp))
                            .background(CouchColors.GlassDark)
                            .border(1.dp, CouchColors.GlassRimSoft, RoundedCornerShape(18.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Vertical Filter Stack: All Teams | Favorites | [Country Name]
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            TeamFilterTextChip(
                                label = strings.sportsAllTeams,
                                selected = teamFilter is LiveTeamFilter.AllTeams,
                                fullWidth = true,
                                onClick = { teamFilter = LiveTeamFilter.AllTeams },
                                onFocusChange = { if (it) focusedTeamCaptionState.value = null },
                            )
                            TeamFilterTextChip(
                                label = strings.sportsFavorites,
                                selected = teamFilter is LiveTeamFilter.Favorites,
                                fullWidth = true,
                                onClick = { teamFilter = LiveTeamFilter.Favorites },
                                onFocusChange = { if (it) focusedTeamCaptionState.value = null },
                            )
                            if (!favoriteCountryLabel.isNullOrBlank()) {
                                TeamFilterTextChip(
                                    label = favoriteCountryLabel,
                                    selected = teamFilter is LiveTeamFilter.Country,
                                    fullWidth = true,
                                    onClick = { teamFilter = LiveTeamFilter.Country },
                                    onFocusChange = { if (it) focusedTeamCaptionState.value = null },
                                )
                            }
                        }

                        HorizontalDivider(color = Color(0x16FFFFFF))

                        FocusedTeamCaptionText(
                            focusedCaptionState = focusedTeamCaptionState,
                            selectedTeamName = selectedTeamName,
                            fallbackLabel = strings.sportsAllTeams.uppercase(),
                        )

                        // Vertical 4-column Team Logo Grid (fits all 32 NHL/NFL/NBA/MLB teams cleanly without horizontal overflow)
                        LazyVerticalGrid(
                            state = teamGridState,
                            columns = GridCells.Fixed(4),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(top = 2.dp, bottom = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) {
                            items(
                                items = sportTeams,
                                key = { "team_logo_${it.id}" },
                                contentType = { "team_logo" },
                            ) { team ->
                                val isSelected = (teamFilter as? LiveTeamFilter.SpecificTeam)?.teamId == team.id
                                TeamLogoFilterPill(
                                    team = team,
                                    selected = isSelected,
                                    onClick = {
                                        teamFilter = if (isSelected) {
                                            LiveTeamFilter.AllTeams
                                        } else {
                                            LiveTeamFilter.SpecificTeam(team.id)
                                        }
                                    },
                                    onFocusedChange = { focused ->
                                        focusedTeamCaptionState.value = if (focused) "${team.displayName} · ${team.league}" else null
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pure OLED Black + Solar Amber Provider Picker Modal (Choose Provider -> Nuvio / Sports Streams)
        pickerEvent?.let { activeEv ->
            TvDialogWrapper(
                onDismissRequest = { pickerEvent = null },
                overlayId = "live_provider_picker",
            ) {
                val closeFocus = remember { FocusRequester() }
                val firstProviderFocus = remember { FocusRequester() }
                val targetFocus = if (pickerProviders.isNotEmpty()) firstProviderFocus else closeFocus
                TvModalFocusEffect(targetFocus, key = "${activeEv.id}_${pickerProviders.size}")
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xC8000000))
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 500.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(CouchColors.BgDeep)
                            .border(1.dp, CouchColors.GlassRimSoft, RoundedCornerShape(20.dp))
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = strings.sportsChooseProvider,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = CouchColors.TextPrimary,
                                )
                                Text(
                                    text = cleanLiveSportTitle(activeEv.title),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CouchColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            FocusableSurface(
                                onClick = { pickerEvent = null },
                                modifier = Modifier.size(34.dp).focusRequester(closeFocus),
                                shape = CircleShape,
                                containerColor = CouchColors.SurfaceElevated,
                                focusedContainerColor = Color.White,
                                border = BorderStroke(1.dp, CouchColors.GlassRimSoft),
                                focusedBorder = BorderStroke(1.5.dp, accent.primary),
                                contentAlignment = Alignment.Center,
                            ) { focused ->
                                Icon(
                                    Icons.Rounded.Close,
                                    strings.closeBtn,
                                    tint = if (focused) CouchColors.BgVoid else CouchColors.TextPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        HorizontalDivider(color = CouchColors.GlassRimSoft)

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            pickerProviders.forEachIndexed { idx, prov ->
                                val backupNames = pickerProviders
                                    .filter { it.addonId != prov.addonId }
                                    .joinToString(", ") { it.displayName }
                                val subtitle = if (backupNames.isNotBlank()) {
                                    strings.sportsProviderBackupHintTemplate.replace("{backup}", backupNames)
                                } else {
                                    strings.sportsProviderOnlySourceHint
                                }
                                FocusableSurface(
                                    onClick = {
                                        pickerEvent = null
                                        onLaunchLiveEvent(activeEv, prov.addonId)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (idx == 0) Modifier.focusRequester(firstProviderFocus) else Modifier),
                                    shape = RoundedCornerShape(14.dp),
                                    containerColor = CouchColors.SurfaceDark,
                                    focusedContainerColor = CouchColors.SurfaceElevated,
                                    border = BorderStroke(1.dp, CouchColors.GlassRimSoft),
                                    focusedBorder = BorderStroke(2.dp, accent.primary),
                                    scaleOnFocus = 1.02f,
                                ) { focused ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp, vertical = 15.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Text(
                                                text = prov.displayName,
                                                color = if (focused) Color.White else CouchColors.TextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = subtitle,
                                                color = CouchColors.TextSecondary,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(if (focused) accent.primary else CouchColors.SurfaceElevated),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = if (focused) accent.onPrimary else accent.primary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamFilterTextChip(
    label: String,
    selected: Boolean,
    fullWidth: Boolean = false,
    onClick: () -> Unit,
    onFocusChange: (Boolean) -> Unit = {},
) {
    val isTv = LocalIsTvDevice.current
    val accent = LocalAndromedaAccent.current
    FocusableSurface(
        onClick = onClick,
        modifier = if (fullWidth) Modifier.fillMaxWidth() else Modifier,
        shape = RoundedCornerShape(if (fullWidth) 10.dp else 999.dp),
        containerColor = if (selected) Color.White else CouchColors.SurfaceDark,
        focusedContainerColor = Color.White,
        border = BorderStroke(1.dp, if (selected) Color.White else CouchColors.GlassRimSoft),
        focusedBorder = BorderStroke(if (isTv) 2.5.dp else 1.5.dp, accent.primary),
        scaleOnFocus = if (fullWidth) 1.02f else 1.03f,
        onFocusedChange = onFocusChange,
    ) { focused ->
        Text(
            text = label,
            color = if (selected || focused) CouchColors.BgVoid else CouchColors.TextSecondary,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun TeamLogoFilterPill(
    team: EspnTeam,
    selected: Boolean,
    onClick: () -> Unit,
    onFocusedChange: (Boolean) -> Unit,
) {
    val isTv = LocalIsTvDevice.current
    val accent = LocalAndromedaAccent.current
    FocusableSurface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .semantics { contentDescription = "${team.displayName} (${team.league})" },
        shape = RoundedCornerShape(12.dp),
        containerColor = if (selected) Color(0x28FFFFFF) else CouchColors.SurfaceDark,
        focusedContainerColor = CouchColors.SurfaceElevated,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) accent.primary else CouchColors.GlassRimSoft,
        ),
        focusedBorder = BorderStroke(if (isTv) 2.5.dp else 2.dp, Color.White),
        scaleOnFocus = 1.06f,
        showGlassSheen = false,
        recomposeContentOnFocus = false,
        contentAlignment = Alignment.Center,
        onFocusedChange = onFocusedChange,
    ) {
        val logoModel = rememberOptimizedImageModel(team.logoUrl, tvWidthPx = 108, tvHeightPx = 108)
        AsyncImage(
            model = logoModel,
            contentDescription = team.displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(7.dp),
        )
    }
}

/**
 * Strips any raw leading red-dot emoji (`🔴`) from upstream sports add-on titles so
 * Live Sports cards stay consistent with Andromeda's no-red-dot layout.
 */
internal fun cleanLiveSportTitle(raw: String): String =
    raw.replace(Regex("^\\s*(?:🔴|●|•)+\\s*"), "").trim().ifBlank { raw.trim() }

/**
 * Horizontal 16:9 landscape Live Sports event card:
 * - Team sports (Hockey, Basketball, Football, Baseball, Soccer): renders Andromeda's uniform
 *   50/50 split broadcast thumbnail using FlagCDN country flags (for Country vs Country / Olympics)
 *   or official ESPN team colors + dark logos + dark league medallion (for Pro Team vs Team).
 * - Individual sports (MMA & Boxing, Motorsports, Tennis) and unmatched specials (e.g. NFL RedZone):
 *   renders the normal provider thumbnail cleanly (preferring Sports Streams artwork when available).
 * - Upcoming events across ALL sports are visibly grayed out (desaturated + dimmed) with an explicit
 *   `UPCOMING · [time]` badge so LIVE NOW cards stand out immediately.
 */
@Composable
fun LiveSportEventCard(
    event: MediaItem,
    onClick: () -> Unit,
    leftTeam: EspnTeam? = null,
    rightTeam: EspnTeam? = null,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val accent = LocalAndromedaAccent.current
    val isTv = LocalIsTvDevice.current
    val isUpcoming = !event.isLiveNow
    val displayTitle = remember(event.title) { cleanLiveSportTitle(event.title) }
    var backdropFailed by remember(event.id, event.backdropUrl) { mutableStateOf(false) }
    var posterFailed by remember(event.id, event.posterUrl) { mutableStateOf(false) }
    val cardFocusedState = remember { mutableStateOf(false) }
    val localizedStartTime = remember(event.startTimeEpochMs, event.startTimeLabel, strings.isFrench) {
        event.startTimeEpochMs?.let { formatEpochDateTime(it, strings.isFrench) }
            ?: event.startTimeLabel
    }
    val isTeamSportEvent = remember(event.sportCategory) {
        event.sportCategory != null && event.sportCategory in UserPreferences.TEAM_LIVE_SPORTS
    }
    val countryPair = remember(event.id, displayTitle, isTeamSportEvent) {
        if (isTeamSportEvent) EspnSportsDirectory.matchedCountryPairForTitle(displayTitle)
        else null to null
    }
    val detectedLeague = remember(event.id, event.genres, event.sportCategory, displayTitle, event.overview) {
        event.genres.firstOrNull { !it.equals(event.sportCategory, ignoreCase = true) }
            ?: leftTeam?.league?.takeIf { it.isNotBlank() }
            ?: rightTeam?.league?.takeIf { it.isNotBlank() }
            ?: LiveSportsProvider.detectCanonicalLeagueLabel(
                sport = event.sportCategory.orEmpty(),
                title = displayTitle,
                description = event.overview,
                genres = event.genres,
            )
            ?: event.sportCategory.orEmpty()
    }
    val providerArtUrl = when {
        !backdropFailed && !event.backdropUrl.isNullOrBlank() -> event.backdropUrl
        !posterFailed && !event.posterUrl.isNullOrBlank() -> event.posterUrl
        else -> null
    }
    val imgFilter = if (isUpcoming) UPCOMING_GRAYSCALE_FILTER else null
    val imgAlpha = if (isUpcoming) 0.68f else 1f

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        ) {
            FocusableSurface(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
                shape = RoundedCornerShape(12.dp),
                containerColor = CouchColors.SurfaceDark,
                focusedContainerColor = CouchColors.SurfaceElevated,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isUpcoming) Color(0x16FFFFFF) else CouchColors.GlassRimSoft,
                ),
                focusedBorder = BorderStroke(if (isTv) 3.dp else 2.5.dp, Color.White),
                scaleOnFocus = 1.04f,
                recomposeContentOnFocus = false,
                onFocusedChange = { cardFocusedState.value = it },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color(0xFF1A1A1E),
                                0.6f to Color(0xFF111114),
                                1.0f to Color(0xFF09090B),
                            ),
                        ),
                ) {
                    when {
                        // 1. Country vs Country in Team Sports (Hockey/Soccer/Basketball/Baseball/Olympics) -> FlagCDN split card
                        isTeamSportEvent && countryPair.first != null && countryPair.second != null -> {
                            LiveSportCountryBroadcastThumbnail(
                                leftCountry = countryPair.first!!,
                                rightCountry = countryPair.second!!,
                                leagueLabel = detectedLeague,
                                sportId = event.sportCategory,
                                eventTitle = displayTitle,
                                eventOverview = event.overview,
                                isUpcoming = isUpcoming,
                                isTv = isTv,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        // 2. Pro Team vs Pro Team -> ESPN official team colors + dark logos + league medallion
                        isTeamSportEvent && leftTeam != null && rightTeam != null -> {
                            LiveSportBroadcastThumbnail(
                                leftTeam = leftTeam,
                                rightTeam = rightTeam,
                                leagueOverride = detectedLeague,
                                eventTitle = displayTitle,
                                eventOverview = event.overview,
                                isUpcoming = isUpcoming,
                                isTv = isTv,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        // 3. MMA & Boxing, Motorsports, Tennis, and non-team specials -> Normal provider thumbnail
                        providerArtUrl != null -> {
                            AsyncImage(
                                model = rememberOptimizedImageModel(providerArtUrl, tvWidthPx = 480, tvHeightPx = 270),
                                contentDescription = displayTitle,
                                contentScale = ContentScale.Crop,
                                colorFilter = imgFilter,
                                onError = {
                                    if (!backdropFailed && providerArtUrl == event.backdropUrl) {
                                        backdropFailed = true
                                    } else {
                                        posterFailed = true
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .alpha(imgAlpha),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0.0f to Color(0x14000000),
                                            0.68f to Color(0x28000000),
                                            1.0f to Color(0xA8000000),
                                        ),
                                    ),
                            )
                        }

                        // 4. Clean minimal fallback only if provider returned no image at all
                        else -> {
                            val fallbackLeagueLogo = remember(detectedLeague, event.sportCategory, displayTitle, event.overview) {
                                EspnSportsDirectory.leagueLogoUrlFor(
                                    leagueSlug = null,
                                    leagueLabel = detectedLeague,
                                    sportId = event.sportCategory,
                                    eventTitle = displayTitle,
                                    eventOverview = event.overview,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (fallbackLeagueLogo != null) {
                                        AsyncImage(
                                            model = rememberOptimizedImageModel(fallbackLeagueLogo, tvWidthPx = 96, tvHeightPx = 96),
                                            contentDescription = null,
                                            contentScale = ContentScale.Fit,
                                            colorFilter = imgFilter,
                                            modifier = Modifier.size(44.dp).alpha(imgAlpha),
                                        )
                                    }
                                    Text(
                                        text = displayTitle,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = CouchColors.TextPrimary.copy(alpha = if (isUpcoming) 0.62f else 0.92f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }

                    // Frosted dark veil on upcoming cards so LIVE NOW cards visually pop ahead of Upcoming
                    if (isUpcoming) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0x42000000)),
                        )
                    }

                    // Top-left status tag: crisp dynamic accent "LIVE" vs clearly-labeled grayed "UPCOMING · [time]"
                    val topTag = when {
                        event.isLiveNow -> strings.sportsLiveBadge
                        !localizedStartTime.isNullOrBlank() -> "${strings.sportsUpcomingBadge} · $localizedStartTime"
                        else -> strings.sportsUpcomingBadge
                    }
                    if (topTag.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isUpcoming) Color(0xE6141418) else Color(0xDE09090B))
                                .border(
                                    0.75.dp,
                                    if (event.isLiveNow) accent.primary.copy(alpha = 0.72f) else Color(0x36FFFFFF),
                                    RoundedCornerShape(6.dp),
                                )
                                .padding(horizontal = 7.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = topTag,
                                color = if (event.isLiveNow) accent.primary else Color(0xFFB4B4BE),
                                fontSize = 9.5.sp,
                                lineHeight = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.4.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            LiveSportEventTitleText(
                title = displayTitle,
                focusedState = cardFocusedState,
                isUpcoming = isUpcoming,
            )
            val sportLabel = event.sportCategory?.let { strings.sportLabel(it) }.orEmpty()
            val statusLabel = if (event.isLiveNow) strings.sportsLiveNow else (localizedStartTime ?: strings.sportsUpcomingBadge)
            val metaLine = listOf(statusLabel, detectedLeague.ifBlank { sportLabel }).filter { it.isNotBlank() }.joinToString(" · ")
            if (metaLine.isNotBlank()) {
                Text(
                    text = metaLine,
                    color = if (isUpcoming) CouchColors.TextMuted.copy(alpha = 0.68f) else CouchColors.TextMuted,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FocusedTeamCaptionText(
    focusedCaptionState: State<String?>,
    selectedTeamName: String?,
    fallbackLabel: String,
) {
    val activeTeamCaption = focusedCaptionState.value ?: selectedTeamName
    Text(
        text = activeTeamCaption ?: fallbackLabel,
        color = if (activeTeamCaption != null) Color.White else CouchColors.TextMuted,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun LiveSportEventTitleText(
    title: String,
    focusedState: State<Boolean>,
    isUpcoming: Boolean = false,
) {
    val focused = focusedState.value
    Text(
        text = title,
        color = when {
            focused -> CouchColors.FocusWhite
            isUpcoming -> Color.White.copy(alpha = 0.56f)
            else -> Color.White.copy(alpha = 0.92f)
        },
        fontSize = 13.5.sp,
        fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        lineHeight = 17.sp,
    )
}

private val UPCOMING_GRAYSCALE_FILTER: ColorFilter = ColorFilter.colorMatrix(
    ColorMatrix().apply { setToSaturation(0.14f) },
)

private fun parseEspnHexColor(hex: String): Color? {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6) return null
    val rgb = clean.toLongOrNull(16) ?: return null
    return Color((0xFF000000L or rgb).toInt())
}

private fun broadcastRichColor(base: Color): Color {
    // Keep team colors deep & broadcast-rich so logos always pop cleanly on OLED displays
    val lum = 0.2126f * base.red + 0.7152f * base.green + 0.0722f * base.blue
    return when {
        lum > 0.65f -> Color(
            red = (base.red * 0.42f).coerceIn(0f, 1f),
            green = (base.green * 0.42f).coerceIn(0f, 1f),
            blue = (base.blue * 0.42f).coerceIn(0f, 1f),
            alpha = 1f,
        )
        lum > 0.40f -> Color(
            red = (base.red * 0.58f).coerceIn(0f, 1f),
            green = (base.green * 0.58f).coerceIn(0f, 1f),
            blue = (base.blue * 0.58f).coerceIn(0f, 1f),
            alpha = 1f,
        )
        lum < 0.06f -> Color(
            red = (base.red + 0.10f).coerceIn(0f, 1f),
            green = (base.green + 0.10f).coerceIn(0f, 1f),
            blue = (base.blue + 0.12f).coerceIn(0f, 1f),
            alpha = 1f,
        )
        else -> Color(
            red = (base.red * 0.76f).coerceIn(0f, 1f),
            green = (base.green * 0.76f).coerceIn(0f, 1f),
            blue = (base.blue * 0.76f).coerceIn(0f, 1f),
            alpha = 1f,
        )
    }
}

private fun applyUpcomingDesaturation(color: Color, isUpcoming: Boolean): Color {
    if (!isUpcoming) return color
    val lum = (0.2126f * color.red + 0.7152f * color.green + 0.0722f * color.blue).coerceIn(0.08f, 0.34f)
    val sat = 0.14f
    val dim = 0.76f
    return Color(
        red = ((lum + (color.red - lum) * sat) * dim).coerceIn(0.06f, 0.28f),
        green = ((lum + (color.green - lum) * sat) * dim).coerceIn(0.06f, 0.28f),
        blue = ((lum + (color.blue - lum) * sat) * dim).coerceIn(0.07f, 0.30f),
        alpha = 1f,
    )
}

private fun colorDistance(a: Color, b: Color): Float {
    val dr = a.red - b.red
    val dg = a.green - b.green
    val db = a.blue - b.blue
    return kotlin.math.sqrt(dr * dr + dg * dg + db * db)
}

private fun resolvePairColors(
    leftPrimaryHex: String,
    leftAltHex: String,
    rightPrimaryHex: String,
    rightAltHex: String,
    isUpcoming: Boolean,
): Pair<Color, Color> {
    val defaultLeft = Color(0xFF14294A)
    val defaultRight = Color(0xFF4A161E)

    val leftPrimary = parseEspnHexColor(leftPrimaryHex)
    val leftAlt = parseEspnHexColor(leftAltHex)
    val leftBase = broadcastRichColor(leftPrimary ?: leftAlt ?: defaultLeft)

    val rightPrimary = parseEspnHexColor(rightPrimaryHex)
    val rightAlt = parseEspnHexColor(rightAltHex)
    var rightBase = broadcastRichColor(rightPrimary ?: rightAlt ?: defaultRight)

    // If both sides share nearly identical primary colors (e.g., two red or two blue teams),
    // switch the right half to its alternate color or a clean charcoal contrast.
    if (colorDistance(leftBase, rightBase) < 0.22f) {
        val altCand = rightAlt?.let { broadcastRichColor(it) }
        rightBase = if (altCand != null && colorDistance(leftBase, altCand) >= 0.22f) {
            altCand
        } else {
            Color(0xFF1C1C22)
        }
    }
    return applyUpcomingDesaturation(leftBase, isUpcoming) to applyUpcomingDesaturation(rightBase, isUpcoming)
}

@Composable
private fun BroadcastHalfBackground(
    baseColor: Color,
    watermark: String,
    isTv: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    0.0f to baseColor.copy(
                        red = (baseColor.red * 1.15f).coerceIn(0f, 1f),
                        green = (baseColor.green * 1.15f).coerceIn(0f, 1f),
                        blue = (baseColor.blue * 1.15f).coerceIn(0f, 1f),
                    ),
                    0.55f to baseColor,
                    1.0f to baseColor.copy(
                        red = (baseColor.red * 0.68f).coerceIn(0f, 1f),
                        green = (baseColor.green * 0.68f).coerceIn(0f, 1f),
                        blue = (baseColor.blue * 0.68f).coerceIn(0f, 1f),
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (watermark.isNotBlank()) {
            Text(
                text = watermark.uppercase(),
                color = Color.White.copy(alpha = 0.08f),
                fontSize = if (isTv) 48.sp else 54.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-1.5).sp,
                maxLines = 1,
                softWrap = false,
            )
        }
        content()
    }
}

@Composable
private fun BroadcastCenterMedallionAndFooter(
    leagueLogoUrl: String?,
    leagueLabel: String,
    fallbackCode: String,
    isInternational: Boolean = false,
    isUpcoming: Boolean,
    isTv: Boolean,
) {
    val centerBadgeSize = if (isTv) 42.dp else 46.dp
    val imgFilter = if (isUpcoming) UPCOMING_GRAYSCALE_FILTER else null
    val imgAlpha = if (isUpcoming) 0.68f else 1f

    // Subtle bottom vignette for crisp readability of corner league label
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.68f to Color.Transparent,
                    1.0f to Color(0x6E000000),
                ),
            ),
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Centered Official League / Promotion Logo Medallion
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(centerBadgeSize)
                .clip(CircleShape)
                .background(Color(0xDE09090B))
                .border(1.dp, Color(if (isUpcoming) 0x24FFFFFF else 0x38FFFFFF), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (leagueLogoUrl != null) {
                AsyncImage(
                    model = rememberOptimizedImageModel(leagueLogoUrl, tvWidthPx = 96, tvHeightPx = 96),
                    contentDescription = leagueLabel,
                    contentScale = ContentScale.Fit,
                    colorFilter = imgFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(7.dp)
                        .alpha(imgAlpha),
                )
            } else if (isInternational || leagueLabel.equals("International", ignoreCase = true)) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = leagueLabel.ifBlank { "International" },
                    tint = Color.White.copy(alpha = if (isUpcoming) 0.62f else 0.92f),
                    modifier = Modifier.size(if (isTv) 22.dp else 25.dp),
                )
            } else {
                Text(
                    text = fallbackCode.ifBlank { "VS" }.take(5).uppercase(),
                    color = Color.White.copy(alpha = if (isUpcoming) 0.65f else 0.95f),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp,
                    maxLines = 1,
                )
            }
        }

        // Subtle bottom-left league tag
        if (leagueLabel.isNotBlank()) {
            Text(
                text = leagueLabel.uppercase(),
                color = Color.White.copy(alpha = if (isUpcoming) 0.48f else 0.76f),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            )
        }
    }
}

/**
 * Mode 1: Uniform 50/50 split Country vs Country broadcast thumbnail powered by FlagCDN
 * (e.g. Canada vs Sweden, USA vs Finland, France vs Argentina, Olympics / IIHF / World Cup).
 */
@Composable
private fun LiveSportCountryBroadcastThumbnail(
    leftCountry: SportsCountryEntity,
    rightCountry: SportsCountryEntity,
    leagueLabel: String,
    sportId: String?,
    eventTitle: String,
    eventOverview: String,
    isUpcoming: Boolean,
    isTv: Boolean,
    modifier: Modifier = Modifier,
) {
    val (leftColor, rightColor) = remember(leftCountry.iso2, rightCountry.iso2, isUpcoming) {
        resolvePairColors(
            leftPrimaryHex = leftCountry.primaryColorHex,
            leftAltHex = leftCountry.alternateColorHex,
            rightPrimaryHex = rightCountry.primaryColorHex,
            rightAltHex = rightCountry.alternateColorHex,
            isUpcoming = isUpcoming,
        )
    }
    val leagueLogoUrl = remember(leagueLabel, sportId, eventTitle, eventOverview) {
        EspnSportsDirectory.leagueLogoUrlFor(
            leagueSlug = null,
            leagueLabel = leagueLabel,
            sportId = sportId,
            eventTitle = eventTitle,
            eventOverview = eventOverview,
        )
    }
    val flagWidth = if (isTv) 72.dp else 80.dp
    val flagHeight = if (isTv) 48.dp else 54.dp
    val imgFilter = if (isUpcoming) UPCOMING_GRAYSCALE_FILTER else null
    val imgAlpha = if (isUpcoming) 0.68f else 1f

    Box(modifier = modifier) {
        Row(modifier = Modifier.fillMaxSize()) {
            BroadcastHalfBackground(
                baseColor = leftColor,
                watermark = leftCountry.ioc3,
                isTv = isTv,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                Box(
                    modifier = Modifier
                        .padding(end = 14.dp)
                        .size(width = flagWidth, height = flagHeight)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color(0x33000000))
                        .border(1.2.dp, Color(0x44FFFFFF), RoundedCornerShape(7.dp)),
                ) {
                    AsyncImage(
                        model = rememberOptimizedImageModel(leftCountry.flagUrl, tvWidthPx = 200, tvHeightPx = 140),
                        contentDescription = leftCountry.displayName,
                        contentScale = ContentScale.Crop,
                        colorFilter = imgFilter,
                        modifier = Modifier.fillMaxSize().alpha(imgAlpha),
                    )
                }
            }

            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(Color(0x33FFFFFF)))

            BroadcastHalfBackground(
                baseColor = rightColor,
                watermark = rightCountry.ioc3,
                isTv = isTv,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                Box(
                    modifier = Modifier
                        .padding(start = 14.dp)
                        .size(width = flagWidth, height = flagHeight)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color(0x33000000))
                        .border(1.2.dp, Color(0x44FFFFFF), RoundedCornerShape(7.dp)),
                ) {
                    AsyncImage(
                        model = rememberOptimizedImageModel(rightCountry.flagUrl, tvWidthPx = 200, tvHeightPx = 140),
                        contentDescription = rightCountry.displayName,
                        contentScale = ContentScale.Crop,
                        colorFilter = imgFilter,
                        modifier = Modifier.fillMaxSize().alpha(imgAlpha),
                    )
                }
            }
        }

        BroadcastCenterMedallionAndFooter(
            leagueLogoUrl = leagueLogoUrl,
            leagueLabel = leagueLabel.ifBlank { "INTERNATIONAL" },
            fallbackCode = "",
            isInternational = true,
            isUpcoming = isUpcoming,
            isTv = isTv,
        )
    }
}

/**
 * Mode 2: Uniform 50/50 split Pro Team broadcast thumbnail powered by ESPN Team Colors, Dark Logos & League Logos.
 */
@Composable
private fun LiveSportBroadcastThumbnail(
    leftTeam: EspnTeam,
    rightTeam: EspnTeam,
    leagueOverride: String = "",
    eventTitle: String,
    eventOverview: String = "",
    isUpcoming: Boolean = false,
    isTv: Boolean,
    modifier: Modifier = Modifier,
) {
    val (leftColor, rightColor) = remember(
        leftTeam.id,
        rightTeam.id,
        leftTeam.primaryColorHex,
        rightTeam.primaryColorHex,
        isUpcoming,
    ) {
        resolvePairColors(
            leftPrimaryHex = leftTeam.primaryColorHex,
            leftAltHex = leftTeam.alternateColorHex,
            rightPrimaryHex = rightTeam.primaryColorHex,
            rightAltHex = rightTeam.alternateColorHex,
            isUpcoming = isUpcoming,
        )
    }
    val leagueLabel = remember(leagueOverride, leftTeam.league, rightTeam.league) {
        leagueOverride.ifBlank { leftTeam.league.ifBlank { rightTeam.league } }
    }
    val leagueLogoUrl = remember(leftTeam.leagueSlug, rightTeam.leagueSlug, leagueLabel, leftTeam.sportId, eventTitle, eventOverview) {
        EspnSportsDirectory.leagueLogoUrlFor(
            leagueSlug = leftTeam.leagueSlug.ifBlank { rightTeam.leagueSlug },
            leagueLabel = leagueLabel,
            sportId = leftTeam.sportId,
            eventTitle = eventTitle,
            eventOverview = eventOverview,
        )
    }
    val leftLogoUrl = remember(leftTeam.darkLogoUrl, leftTeam.logoUrl) {
        leftTeam.darkLogoUrl.ifBlank { leftTeam.logoUrl }
    }
    val rightLogoUrl = remember(rightTeam.darkLogoUrl, rightTeam.logoUrl) {
        rightTeam.darkLogoUrl.ifBlank { rightTeam.logoUrl }
    }
    val logoSize = if (isTv) 68.dp else 76.dp
    val imgFilter = if (isUpcoming) UPCOMING_GRAYSCALE_FILTER else null
    val imgAlpha = if (isUpcoming) 0.68f else 1f

    Box(modifier = modifier) {
        Row(modifier = Modifier.fillMaxSize()) {
            BroadcastHalfBackground(
                baseColor = leftColor,
                watermark = leftTeam.abbreviation,
                isTv = isTv,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                AsyncImage(
                    model = rememberOptimizedImageModel(leftLogoUrl, tvWidthPx = 160, tvHeightPx = 160),
                    contentDescription = leftTeam.displayName,
                    contentScale = ContentScale.Fit,
                    colorFilter = imgFilter,
                    modifier = Modifier
                        .padding(end = 14.dp)
                        .size(logoSize)
                        .alpha(imgAlpha),
                )
            }

            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(Color(0x33FFFFFF)))

            BroadcastHalfBackground(
                baseColor = rightColor,
                watermark = rightTeam.abbreviation,
                isTv = isTv,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                AsyncImage(
                    model = rememberOptimizedImageModel(rightLogoUrl, tvWidthPx = 160, tvHeightPx = 160),
                    contentDescription = rightTeam.displayName,
                    contentScale = ContentScale.Fit,
                    colorFilter = imgFilter,
                    modifier = Modifier
                        .padding(start = 14.dp)
                        .size(logoSize)
                        .alpha(imgAlpha),
                )
            }
        }

        BroadcastCenterMedallionAndFooter(
            leagueLogoUrl = leagueLogoUrl,
            leagueLabel = leagueLabel,
            fallbackCode = leagueLabel.ifBlank { "VS" }.take(4),
            isUpcoming = isUpcoming,
            isTv = isTv,
        )
    }
}
