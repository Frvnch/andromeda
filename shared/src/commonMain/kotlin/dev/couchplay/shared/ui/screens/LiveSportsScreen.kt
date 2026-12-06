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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SportsHockey
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.couchplay.shared.data.sources.LiveSportsProvider
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.ui.LocalBrowseViewStateStore
import dev.couchplay.shared.ui.NavTab
import dev.couchplay.shared.ui.components.CrtWarpBackground
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalDesktopScrollAxisLock
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.TvDialogWrapper
import dev.couchplay.shared.ui.components.TvModalFocusEffect
import dev.couchplay.shared.ui.components.fluidHorizontalWheelScroll
import dev.couchplay.shared.ui.components.rememberOptimizedImageModel
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.rememberCardRestoreFocusRequester
import dev.couchplay.shared.ui.rememberPendingFocusKeyFor
import dev.couchplay.shared.ui.rememberPersistentLazyListState
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.launch

/**
 * Live Sports Tab powered by Admin-configured Stremio Add-on(s) (SPEC §7):
 * - Step 1: Horizontal Sport Selector pills with active live-event count badges (empty sports hidden)
 * - Step 2: Live Now (red LIVE badge) & Upcoming Today (local timezone), hiding empty sections
 * - Clicking an event queries /stream/{type}/{id}.json and auto-plays (if 1 stream) or opens clean Stream Picker
 */
@Composable
fun LiveSportsScreen(
    snapshot: LiveSportsProvider.LiveSportsSnapshot,
    selectedSportIdState: String? = null,
    onSelectSportId: (String) -> Unit = {},
    loading: Boolean,
    canAccessAdmin: Boolean,
    onRefresh: () -> Unit,
    onOpenAdminSettings: () -> Unit,
    onFetchEventStreams: suspend (MediaItem) -> List<StreamSource>,
    onPlayLiveStream: (event: MediaItem, chosen: StreamSource, all: List<StreamSource>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val scope = rememberCoroutineScope()
    val viewStateStore = LocalBrowseViewStateStore.current
    val pageKey = "tab_${NavTab.LIVE_SPORTS.name}"
    val pendingFocusKey = rememberPendingFocusKeyFor(pageKey)
    val listState = rememberPersistentLazyListState(key = pageKey, itemCount = snapshot.allEvents.size + 2)

    val selectedSportId = remember(snapshot.pills, selectedSportIdState) {
        snapshot.pills.firstOrNull { it.id == selectedSportIdState }?.id
            ?: snapshot.pills.firstOrNull { it.id == selectedOrDefault(snapshot) }?.id
            ?: LiveSportsProvider.ALL_SPORTS_ID
    }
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
        CrtWarpBackground(intensity = 0.09f)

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
                            .background(Color(0x22FF3B5C)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SportsHockey,
                            contentDescription = null,
                            tint = Color(0xFFFF4D6D),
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
                    )
                    if (canAccessAdmin) {
                        TvActionButton(
                            label = "Configure in Settings → Admin",
                            primary = true,
                            onClick = onOpenAdminSettings,
                        )
                    }
                }
            }
            return
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = if (isTv) 72.dp else 80.dp, bottom = 52.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            // Header + Refresh
            item(key = "sports_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 44.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = strings.sportsTitle,
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 28.sp),
                            color = Color.White,
                        )
                        Text(
                            text = "${snapshot.allEvents.count { it.isLiveNow }} Live Now · ${snapshot.allEvents.count { !it.isLiveNow }} Upcoming Today",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CouchColors.TextSecondary,
                        )
                    }
                    TvActionButton(
                        label = if (loading) "Refreshing..." else "Refresh",
                        leadingIcon = Icons.Rounded.Refresh,
                        compact = true,
                        onClick = onRefresh,
                    )
                }
            }

            // Step 1 — Horizontal Sport Selector Pills (with active live count badges)
            if (snapshot.pills.isNotEmpty()) {
                item(key = "sports_pills") {
                    val pillListState = rememberLazyListState()
                    val axisLock = LocalDesktopScrollAxisLock.current
                    LazyRow(
                        state = pillListState,
                        userScrollEnabled = !axisLock.enabled,
                        contentPadding = PaddingValues(horizontal = 44.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fluidHorizontalWheelScroll(pillListState, axisLock),
                    ) {
                        items(snapshot.pills, key = { it.id }) { pill ->
                            val selected = selectedSportId == pill.id
                            FocusableSurface(
                                onClick = { onSelectSportId(pill.id) },
                                shape = RoundedCornerShape(999.dp),
                                containerColor = if (selected) Color.White else Color(0xFF171923),
                                focusedContainerColor = Color.White,
                                border = BorderStroke(1.dp, if (selected) Color.White else Color(0x20FFFFFF)),
                                focusedBorder = BorderStroke(2.dp, CouchColors.AccentStarlight),
                                scaleOnFocus = 1.04f,
                            ) { focused ->
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = if (pill.id == LiveSportsProvider.ALL_SPORTS_ID) strings.sportsAll else pill.label,
                                        color = if (selected || focused) CouchColors.BgVoid else Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.5.sp,
                                    )
                                    if (pill.liveCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(Color(0xFFE50914))
                                                .padding(horizontal = 7.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = "${pill.liveCount}",
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (loading && snapshot.allEvents.isEmpty()) {
                item(key = "sports_loading") {
                    Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
                    }
                }
            } else {
                val liveNow = snapshot.liveNowFor(selectedSportId)
                val upcoming = snapshot.upcomingTodayFor(selectedSportId)

                if (liveNow.isEmpty() && upcoming.isEmpty()) {
                    item(key = "sports_empty") {
                        Box(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.Center) {
                            Text(strings.sportsEmptyTitle, color = CouchColors.TextSecondary)
                        }
                    }
                }

                // Step 2A — Live Now Section (hidden if empty)
                if (liveNow.isNotEmpty()) {
                    item(key = "sports_live_header") {
                        Row(
                            modifier = Modifier.padding(horizontal = 44.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFE50914)),
                            )
                            Text(
                                text = strings.sportsLiveNow,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                            )
                        }
                    }
                    items(liveNow.chunked(3), key = { row -> "live_${row.first().id}" }) { rowEvents ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 44.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            rowEvents.forEach { ev ->
                                val cardKey = "live_${ev.id}"
                                val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                                LiveSportEventCard(
                                    event = ev,
                                    focusRequester = restoreFocus,
                                    onClick = {
                                        viewStateStore.saveScrollPosition(pageKey, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
                                        viewStateStore.recordClickedCard(pageKey, cardKey)
                                        onEventClick(ev)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(3 - rowEvents.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }

                // Step 2B — Upcoming Today Section (hidden if empty)
                if (upcoming.isNotEmpty()) {
                    item(key = "sports_upcoming_header") {
                        Row(
                            modifier = Modifier.padding(horizontal = 44.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Schedule, null, tint = CouchColors.AccentNebula, modifier = Modifier.size(18.dp))
                            Text(
                                text = strings.sportsUpcomingToday,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                            )
                        }
                    }
                    items(upcoming.chunked(3), key = { row -> "up_${row.first().id}" }) { rowEvents ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 44.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            rowEvents.forEach { ev ->
                                val cardKey = "up_${ev.id}"
                                val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                                LiveSportEventCard(
                                    event = ev,
                                    focusRequester = restoreFocus,
                                    onClick = {
                                        viewStateStore.saveScrollPosition(pageKey, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
                                        viewStateStore.recordClickedCard(pageKey, cardKey)
                                        onEventClick(ev)
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(3 - rowEvents.size) { Spacer(Modifier.weight(1f)) }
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
                                Text(activeEv.title, style = MaterialTheme.typography.bodyMedium, color = CouchColors.TextSecondary, maxLines = 1)
                            }
                            FocusableSurface(
                                onClick = { pickerEvent = null },
                                modifier = Modifier.size(34.dp).focusRequester(closeFocus),
                                shape = CircleShape,
                                containerColor = Color(0x18FFFFFF),
                                focusedContainerColor = Color.White,
                                contentAlignment = Alignment.Center,
                            ) { focused ->
                                Icon(Icons.Rounded.Close, "Close", tint = if (focused) CouchColors.BgVoid else Color.White, modifier = Modifier.size(18.dp))
                            }
                        }

                        when {
                            pickerLoading -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
                            }
                            pickerStreams.isEmpty() -> Text(
                                text = "No live streams returned by the add-on for this match right now.",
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
fun LiveSportEventCard(
    event: MediaItem,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    val art = event.backdropUrl ?: event.posterUrl
    val model = rememberOptimizedImageModel(art, tvWidthPx = 480, tvHeightPx = 270)

    FocusableSurface(
        onClick = onClick,
        modifier = modifier
            .aspectRatio(16f / 9f)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
        shape = RoundedCornerShape(14.dp),
        containerColor = Color(0xFF151824),
        focusedContainerColor = Color(0xFF202536),
        border = BorderStroke(1.dp, if (event.isLiveNow) Color(0x55E50914) else Color(0x1AFFFFFF)),
        focusedBorder = BorderStroke(2.dp, Color.White),
        scaleOnFocus = 1.03f,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (model != null) {
                AsyncImage(
                    model = model,
                    contentDescription = event.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color(0x40090A0E),
                            0.55f to Color(0x8A090A0E),
                            1.0f to Color(0xF0090A0E),
                        ),
                    ),
            )

            // Top row: LIVE or start time + sport badge
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (event.isLiveNow) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFFE50914))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text("● LIVE", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
                    }
                } else if (!event.startTimeLabel.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xCC111420))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(event.startTimeLabel, color = CouchColors.AccentNebula, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                event.sportCategory?.let { sport ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xAA0D0F16))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(sport, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            // Bottom title
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = event.title,
                    color = Color.White,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun selectedOrDefault(snapshot: LiveSportsProvider.LiveSportsSnapshot): String =
    snapshot.pills.firstOrNull()?.id ?: LiveSportsProvider.ALL_SPORTS_ID
