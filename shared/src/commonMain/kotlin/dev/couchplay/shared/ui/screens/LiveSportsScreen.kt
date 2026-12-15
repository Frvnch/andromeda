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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    onFetchEventStreams: suspend (MediaItem) -> List<StreamSource>,
    onPlayLiveStream: (event: MediaItem, chosen: StreamSource, all: List<StreamSource>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val scope = rememberCoroutineScope()
    val viewStateStore = LocalBrowseViewStateStore.current
    val navCoordinator = LocalTvBrowseNavCoordinator.current
    val topSportFocus = remember { FocusRequester() }
    val pageKey = "tab_${NavTab.LIVE_SPORTS.name}"
    val pendingFocusKey = rememberPendingFocusKeyFor(pageKey)
    val sportListState = rememberLazyListState()
    val teamListState = rememberLazyListState()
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
        DisposableEffect(navCoordinator, sportListState, teamListState) {
            val unregister = navCoordinator.registerCarouselReset {
                if (sportListState.firstVisibleItemIndex != 0 || sportListState.firstVisibleItemScrollOffset != 0) {
                    scope.launch { runCatching { sportListState.scrollToItem(0, 0) } }
                }
                if (teamListState.firstVisibleItemIndex != 0 || teamListState.firstVisibleItemScrollOffset != 0) {
                    scope.launch { runCatching { teamListState.scrollToItem(0, 0) } }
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
    var pickerStreams by remember { mutableStateOf<List<StreamSource>>(emptyList()) }
    var pickerLoading by remember { mutableStateOf(false) }

    fun onEventClick(event: MediaItem) {
        pickerEvent = event
        pickerStreams = emptyList()
        pickerLoading = true
        scope.launch {
            val streams = onFetchEventStreams(event)
            pickerLoading = false
            if (streams.size == 1) {
                pickerEvent = null
                onPlayLiveStream(event, streams.first(), streams)
            } else {
                pickerStreams = streams
            }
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
                        .background(Color(0xE612141E))
                        .border(1.dp, Color(0x18FFFFFF), RoundedCornerShape(22.dp))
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
                            tint = CouchColors.AccentStarlight,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = strings.sportsEyebrow,
                            color = CouchColors.AccentStarlight,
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
                            containerColor = if (selected) Color.White else Color(0xFF171923),
                            focusedContainerColor = Color.White,
                            border = BorderStroke(1.dp, if (selected) Color.White else Color(0x20FFFFFF)),
                            focusedBorder = BorderStroke(if (isTv) 2.5.dp else 1.5.dp, CouchColors.AccentStarlight),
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

            // Second Row — Team Filter Bar (Team Sports ONLY: Hockey, Basketball, Football, Baseball, Soccer)
            // Completely hidden for Motorsports, MMA & Boxing, and Tennis.
            if (isTeamSport) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 44.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val selectedTeamName = remember(teamFilter, sportTeams) {
                        (teamFilter as? LiveTeamFilter.SpecificTeam)?.let { sel ->
                            sportTeams.firstOrNull { it.id == sel.teamId }?.displayName
                        }
                    }
                    FocusedTeamCaptionText(
                        focusedCaptionState = focusedTeamCaptionState,
                        selectedTeamName = selectedTeamName,
                        fallbackLabel = strings.sportsAllTeams.uppercase(),
                    )
                    if (!isTv && sportTeams.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TeamBarScrollArrow(Icons.Rounded.ChevronLeft) {
                                scope.launch {
                                    val target = (teamListState.firstVisibleItemIndex - 6).coerceAtLeast(0)
                                    teamListState.animateScrollToItem(target)
                                }
                            }
                            TeamBarScrollArrow(Icons.Rounded.ChevronRight) {
                                scope.launch {
                                    val maxIdx = (sportTeams.size + 3).coerceAtLeast(0)
                                    val target = (teamListState.firstVisibleItemIndex + 6).coerceAtMost(maxIdx)
                                    teamListState.animateScrollToItem(target)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Exact Tab Order: All Teams | Favorites | [Country Name] | Individual ESPN Team Logos
                LazyRow(
                    state = teamListState,
                    userScrollEnabled = !axisLock.enabled,
                    contentPadding = PaddingValues(
                        start = 44.dp,
                        end = 44.dp,
                        top = if (isTv) 4.dp else 2.dp,
                        bottom = if (isTv) 4.dp else 2.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .fluidHorizontalWheelScroll(teamListState, axisLock),
                ) {
                    // 1. All Teams
                    item(key = "team_filter_all", contentType = "team_chip") {
                        TeamFilterTextChip(
                            label = strings.sportsAllTeams,
                            selected = teamFilter is LiveTeamFilter.AllTeams,
                            onClick = { teamFilter = LiveTeamFilter.AllTeams },
                            onFocusChange = { if (it) focusedTeamCaptionState.value = null },
                        )
                    }
                    // 2. Favorites
                    item(key = "team_filter_favorites", contentType = "team_chip") {
                        TeamFilterTextChip(
                            label = strings.sportsFavorites,
                            selected = teamFilter is LiveTeamFilter.Favorites,
                            onClick = { teamFilter = LiveTeamFilter.Favorites },
                            onFocusChange = { if (it) focusedTeamCaptionState.value = null },
                        )
                    }
                    // 3. [Country Name] (only if user selected a favorite country in Settings)
                    if (!favoriteCountryLabel.isNullOrBlank()) {
                        item(key = "team_filter_country", contentType = "team_chip") {
                            TeamFilterTextChip(
                                label = favoriteCountryLabel,
                                selected = teamFilter is LiveTeamFilter.Country,
                                onClick = { teamFilter = LiveTeamFilter.Country },
                                onFocusChange = { if (it) focusedTeamCaptionState.value = null },
                            )
                        }
                    }
                    // 4. Individual ESPN Team Logos (logo-only compact pills)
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

                Spacer(Modifier.height(14.dp))
            }

            // Content Grid (exact Movie-card density matching DiscoverScreen)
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
                        columns = GridCells.Adaptive(if (isTv) 260.dp else 280.dp),
                        contentPadding = PaddingValues(start = 44.dp, end = 44.dp, top = 4.dp, bottom = 44.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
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
                                val matchedTeams = remember(ev.id, sportTeams) {
                                    if (sportTeams.isEmpty()) emptyList()
                                    else EspnSportsDirectory.matchedTeamsForEvent(ev, sportTeams)
                                }
                                LiveSportEventCard(
                                    event = ev,
                                    matchedTeams = matchedTeams,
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
                                val matchedTeams = remember(ev.id, sportTeams) {
                                    if (sportTeams.isEmpty()) emptyList()
                                    else EspnSportsDirectory.matchedTeamsForEvent(ev, sportTeams)
                                }
                                LiveSportEventCard(
                                    event = ev,
                                    matchedTeams = matchedTeams,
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

        // Clean Live Stream Picker Modal (focus-trapped; focuses first stream once loaded)
        pickerEvent?.let { activeEv ->
            TvDialogWrapper(
                onDismissRequest = { pickerEvent = null },
                overlayId = "live_stream_picker",
            ) {
                val closeFocus = remember { FocusRequester() }
                val firstStreamFocus = remember { FocusRequester() }
                val targetFocus = if (!pickerLoading && pickerStreams.isNotEmpty()) firstStreamFocus else closeFocus
                TvModalFocusEffect(targetFocus, key = "${pickerLoading}_${pickerStreams.size}")
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xA606070B))
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF141620))
                            .border(1.dp, Color(0x1EFFFFFF), RoundedCornerShape(20.dp))
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.sportsPickStream, style = MaterialTheme.typography.titleLarge, color = Color.White)
                                Text(cleanLiveSportTitle(activeEv.title), style = MaterialTheme.typography.bodyMedium, color = CouchColors.TextSecondary, maxLines = 1)
                            }
                            FocusableSurface(
                                onClick = { pickerEvent = null },
                                modifier = Modifier.size(34.dp).focusRequester(closeFocus),
                                shape = CircleShape,
                                containerColor = Color(0x18FFFFFF),
                                focusedContainerColor = Color.White,
                                contentAlignment = Alignment.Center,
                            ) { focused ->
                                Icon(Icons.Rounded.Close, strings.closeBtn, tint = if (focused) CouchColors.BgVoid else Color.White, modifier = Modifier.size(18.dp))
                            }
                        }

                        when {
                            pickerLoading -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
                            }
                            pickerStreams.isEmpty() -> Text(
                                text = strings.sportsNoStreamsReturned,
                                color = CouchColors.TextSecondary,
                            )
                            else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                pickerStreams.forEachIndexed { idx, st ->
                                    FocusableSurface(
                                        onClick = {
                                            pickerEvent = null
                                            onPlayLiveStream(activeEv, st, pickerStreams)
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(if (idx == 0) Modifier.focusRequester(firstStreamFocus) else Modifier),
                                        shape = RoundedCornerShape(12.dp),
                                        containerColor = Color(0xFF1B1E2B),
                                        focusedContainerColor = Color(0xFF282D40),
                                        border = BorderStroke(1.dp, Color(0x18FFFFFF)),
                                        focusedBorder = BorderStroke(2.dp, Color.White),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(st.displayServerName.ifBlank { st.title }, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                                Text(st.description, color = CouchColors.TextSecondary, fontSize = 12.sp)
                                            }
                                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(20.dp))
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
    onClick: () -> Unit,
    onFocusChange: (Boolean) -> Unit = {},
) {
    val isTv = LocalIsTvDevice.current
    FocusableSurface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        containerColor = if (selected) Color.White else Color(0xFF171923),
        focusedContainerColor = Color.White,
        border = BorderStroke(1.dp, if (selected) Color.White else Color(0x1FFFFFFF)),
        focusedBorder = BorderStroke(if (isTv) 2.5.dp else 1.5.dp, Color.White),
        scaleOnFocus = 1.03f,
        onFocusedChange = onFocusChange,
    ) { focused ->
        Text(
            text = label,
            color = if (selected || focused) CouchColors.BgVoid else CouchColors.TextSecondary,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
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
    FocusableSurface(
        onClick = onClick,
        modifier = Modifier
            .size(38.dp)
            .semantics { contentDescription = "${team.displayName} (${team.league})" },
        shape = RoundedCornerShape(10.dp),
        containerColor = if (selected) Color(0x33FFFFFF) else Color(0xFF171923),
        focusedContainerColor = Color(0xFF282C3E),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) CouchColors.AccentStarlight else Color(0x1FFFFFFF),
        ),
        focusedBorder = BorderStroke(if (isTv) 2.5.dp else 2.dp, Color.White),
        scaleOnFocus = 1.08f,
        showGlassSheen = false,
        recomposeContentOnFocus = false,
        contentAlignment = Alignment.Center,
        onFocusedChange = onFocusedChange,
    ) {
        val logoModel = rememberOptimizedImageModel(team.logoUrl, tvWidthPx = 76, tvHeightPx = 76)
        AsyncImage(
            model = logoModel,
            contentDescription = team.displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(5.dp),
        )
    }
}

@Composable
private fun TeamBarScrollArrow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    FocusableSurface(
        onClick = onClick,
        modifier = Modifier.size(28.dp),
        shape = CircleShape,
        containerColor = Color(0xFF171923),
        focusedContainerColor = Color.White,
        border = BorderStroke(1.dp, Color(0x20FFFFFF)),
        focusedBorder = BorderStroke(1.5.dp, Color.White),
        contentAlignment = Alignment.Center,
    ) { focused ->
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (focused) CouchColors.BgVoid else CouchColors.TextSecondary,
            modifier = Modifier.size(16.dp),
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
 * Horizontal 16:9 landscape Live Sports event card matching sports broadcast thumbnails
 * (uncropped team logos, VS banner, league badge, crisp focus highlight, zero red dots).
 */
@Composable
fun LiveSportEventCard(
    event: MediaItem,
    onClick: () -> Unit,
    matchedTeams: List<EspnTeam> = emptyList(),
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val displayTitle = remember(event.title) { cleanLiveSportTitle(event.title) }
    var backdropFailed by remember(event.id, event.backdropUrl) { mutableStateOf(false) }
    var posterFailed by remember(event.id, event.posterUrl) { mutableStateOf(false) }
    // Prefer landscape backdropUrl first for 16:9 cards, falling back cleanly to posterUrl
    val art = when {
        !backdropFailed && !event.backdropUrl.isNullOrBlank() -> event.backdropUrl
        !posterFailed && !event.posterUrl.isNullOrBlank() -> event.posterUrl
        else -> null
    }
    val cardFocusedState = remember { mutableStateOf(false) }
    val localizedStartTime = remember(event.startTimeEpochMs, event.startTimeLabel, strings.isFrench) {
        event.startTimeEpochMs?.let { formatEpochDateTime(it, strings.isFrench) }
            ?: event.startTimeLabel
    }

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
                containerColor = Color(0xFF151722),
                focusedContainerColor = Color(0xFF1E2130),
                border = BorderStroke(1.dp, Color(0x16FFFFFF)),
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
                                0.0f to Color(0xFF1B2032),
                                0.6f to Color(0xFF121521),
                                1.0f to Color(0xFF0B0D14),
                            ),
                        ),
                ) {
                    if (art != null) {
                        ResilientCardImage(
                            url = art,
                            contentDescription = displayTitle,
                            tvWidthPx = 480,
                            tvHeightPx = 270,
                            contentScale = ContentScale.Crop,
                            onFinalError = {
                                if (!backdropFailed && art == event.backdropUrl) {
                                    backdropFailed = true
                                } else {
                                    posterFailed = true
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color(0x18090A0E),
                                        0.7f to Color(0x30090A0E),
                                        1.0f to Color(0xB8090A0E),
                                    ),
                                ),
                        )
                    } else if (matchedTeams.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            matchedTeams.take(2).forEach { team ->
                                val teamLogoModel = rememberOptimizedImageModel(team.logoUrl, tvWidthPx = 112, tvHeightPx = 112)
                                AsyncImage(
                                    model = teamLogoModel,
                                    contentDescription = team.displayName,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(52.dp),
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = displayTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = CouchColors.TextPrimary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    // Top-left subtle status tag (zero red dots)
                    val topTag = when {
                        event.isLiveNow -> strings.sportsLiveBadge
                        !localizedStartTime.isNullOrBlank() -> localizedStartTime
                        else -> null
                    }
                    if (!topTag.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xD90A0B0F))
                                .border(
                                    0.75.dp,
                                    if (event.isLiveNow) Color(0x99F5C518) else Color(0x33FFFFFF),
                                    RoundedCornerShape(6.dp),
                                )
                                .padding(horizontal = 7.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = topTag,
                                color = if (event.isLiveNow) CouchColors.AccentStarlight else CouchColors.TextPrimary,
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
            )
            val sportLabel = event.sportCategory?.let { strings.sportLabel(it) }.orEmpty()
            val statusLabel = if (event.isLiveNow) strings.sportsLiveNow else (localizedStartTime ?: strings.sportsUpcomingBadge)
            val metaLine = listOf(statusLabel, sportLabel).filter { it.isNotBlank() }.joinToString(" · ")
            if (metaLine.isNotBlank()) {
                Text(
                    text = metaLine,
                    color = CouchColors.TextMuted,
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
) {
    val focused = focusedState.value
    Text(
        text = title,
        color = if (focused) CouchColors.FocusWhite else Color.White.copy(alpha = 0.90f),
        fontSize = 13.5.sp,
        fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        lineHeight = 17.sp,
    )
}
