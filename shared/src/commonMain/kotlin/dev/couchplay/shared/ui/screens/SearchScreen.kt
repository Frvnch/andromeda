package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.data.cloud.AiSearchBannerState
import dev.couchplay.shared.data.cloud.AiSearchMode
import dev.couchplay.shared.model.CatalogRow
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.platform.rememberPlatformImeController
import dev.couchplay.shared.ui.LocalBrowseViewStateStore
import dev.couchplay.shared.ui.NavTab
import dev.couchplay.shared.ui.components.PixelStarsBackground
import dev.couchplay.shared.ui.components.FluidShelfSection
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.LocalTvBrowseNavCoordinator
import dev.couchplay.shared.ui.components.PosterCard
import dev.couchplay.shared.ui.components.tvGridColumnVerticalNav
import dev.couchplay.shared.ui.components.RegisterTvTextEditBackHandler
import dev.couchplay.shared.ui.components.SegmentedPillRow
import dev.couchplay.shared.ui.components.isTvSelectKey
import dev.couchplay.shared.ui.components.matteSurface
import dev.couchplay.shared.ui.components.rememberTopLockedTvBringIntoViewSpec
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.rememberCardRestoreFocusRequester
import dev.couchplay.shared.ui.rememberPendingFocusKeyFor
import dev.couchplay.shared.ui.rememberPersistentLazyGridState
import dev.couchplay.shared.ui.rememberPersistentLazyListState
import dev.couchplay.shared.ui.theme.CouchColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(
    query: String,
    filterType: MediaType? = null,
    results: List<MediaItem>,
    preSearchItems: List<MediaItem> = emptyList(),
    preSearchRows: List<CatalogRow> = emptyList(),
    preSearchLoading: Boolean = false,
    simklConnected: Boolean = false,
    loading: Boolean,
    aiSearchLoading: Boolean = false,
    aiSearchBanner: AiSearchBannerState? = null,
    onQueryChange: (String, MediaType?) -> Unit,
    onSubmitSearch: (String, MediaType?) -> Unit = { q, t -> onQueryChange(q, t) },
    onAiSearch: (String, MediaType?) -> Unit = { q, t -> onSubmitSearch(q, t) },
    onLoadMorePreSearchRow: (String) -> Unit = {},
    onOpenDetail: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val scope = rememberCoroutineScope()
    val viewStateStore = LocalBrowseViewStateStore.current
    val navCoordinator = LocalTvBrowseNavCoordinator.current
    val pageKey = "tab_${NavTab.SEARCH.name}"
    val pendingFocusKey = rememberPendingFocusKeyFor(pageKey)
    var inputFocused by remember { mutableStateOf(false) }

    // Android TV Click-to-Edit state (unused on Mac Desktop)
    var tvEditing by remember { mutableStateOf(false) }
    var tvHadInputFocus by remember(tvEditing) { mutableStateOf(false) }
    var tvImeSettled by remember(tvEditing) { mutableStateOf(false) }
    var tvSelectDownArmed by remember { mutableStateOf(false) }
    var tvRestoreContainerFocus by remember { mutableStateOf(false) }
    var tvMoveToResultsAfterEdit by remember { mutableStateOf(false) }
    var tvFocusResultsWhenReady by remember { mutableStateOf(false) }
    var tvFieldValue by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
    if (tvFieldValue.text != query) {
        tvFieldValue = TextFieldValue(query, TextRange(query.length))
    }
    val tvSearchBoxFocus = remember { FocusRequester() }
    val tvInputFocus = remember { FocusRequester() }
    val firstResultOrRowFocus = remember { FocusRequester() }
    val tvSearchInteraction = remember { MutableInteractionSource() }
    val imeController = rememberPlatformImeController()

    if (isTv) {
        DisposableEffect(navCoordinator, tvSearchBoxFocus) {
            navCoordinator.firstContentFocusRequester = tvSearchBoxFocus
            onDispose {
                if (navCoordinator.firstContentFocusRequester === tvSearchBoxFocus) {
                    navCoordinator.firstContentFocusRequester = null
                }
            }
        }
        RegisterTvTextEditBackHandler(isEditing = tvEditing) {
            imeController.hideSoftKeyboard()
            tvRestoreContainerFocus = true
            tvEditing = false
        }
        LaunchedEffect(tvEditing) {
            if (tvEditing) {
                tvFocusResultsWhenReady = false
                tvFieldValue = TextFieldValue(query, TextRange(query.length))
                // Wait for BasicTextField to attach to the composition tree before requesting focus & IME.
                withFrameNanos { }
                runCatching { tvInputFocus.requestFocus() }
                withFrameNanos { }
                imeController.showSoftKeyboard()
                delay(120L)
                if (tvEditing) {
                    runCatching { tvInputFocus.requestFocus() }
                    imeController.showSoftKeyboard()
                }
                delay(280L)
                if (tvEditing) {
                    tvImeSettled = true
                }
            } else {
                imeController.hideSoftKeyboard()
                if (tvMoveToResultsAfterEdit) {
                    tvMoveToResultsAfterEdit = false
                    withFrameNanos { }
                    val moved = runCatching { firstResultOrRowFocus.requestFocus(); true }.getOrDefault(false)
                    if (!moved) {
                        delay(60L)
                        val retried = runCatching { firstResultOrRowFocus.requestFocus(); true }.getOrDefault(false)
                        if (!retried) {
                            runCatching { tvSearchBoxFocus.requestFocus() }
                            if (query.trim().length >= 2) {
                                tvFocusResultsWhenReady = true
                            }
                        }
                    }
                } else if (tvRestoreContainerFocus) {
                    tvRestoreContainerFocus = false
                    withFrameNanos { }
                    runCatching { tvSearchBoxFocus.requestFocus() }
                    delay(55L)
                    runCatching { tvSearchBoxFocus.requestFocus() }
                }
            }
        }
        LaunchedEffect(tvFocusResultsWhenReady, loading, aiSearchLoading, results.size, tvEditing) {
            if (tvFocusResultsWhenReady && !tvEditing && !loading && !aiSearchLoading) {
                tvFocusResultsWhenReady = false
                if (results.isNotEmpty()) {
                    withFrameNanos { }
                    val moved = runCatching { firstResultOrRowFocus.requestFocus(); true }.getOrDefault(false)
                    if (!moved) {
                        delay(60L)
                        runCatching { firstResultOrRowFocus.requestFocus() }
                    }
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        PixelStarsBackground(intensity = 0.12f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = if (isTv) 72.dp else 82.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 48.dp)) {
            Text(strings.searchTitle, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isTv) {
                            Modifier
                                .onFocusChanged { state ->
                                    if (state.hasFocus) navCoordinator.scrollToTop()
                                }
                                .onPreviewKeyEvent { ev ->
                                    if (tvEditing || ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when (ev.key) {
                                        Key.DirectionUp -> navCoordinator.focusTopNav()
                                        Key.DirectionDown -> runCatching {
                                            firstResultOrRowFocus.requestFocus()
                                            true
                                        }.getOrDefault(false)
                                        else -> false
                                    }
                                }
                        } else {
                            Modifier
                        },
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (!isTv) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .background(if (inputFocused) Color(0xFF404040) else Color(0xFF252525), RoundedCornerShape(15.dp))
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = CouchColors.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = strings.searchPlaceholder,
                                    color = CouchColors.TextMuted,
                                    fontSize = 14.sp,
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { onQueryChange(it, filterType) },
                                singleLine = true,
                                textStyle = TextStyle(color = CouchColors.TextPrimary, fontSize = 14.5.sp),
                                cursorBrush = SolidColor(Color.White),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = { onSubmitSearch(query, filterType) },
                                    onDone = { onSubmitSearch(query, filterType) },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { inputFocused = it.isFocused }
                                    .onPreviewKeyEvent { ev ->
                                        if (
                                            ev.type == KeyEventType.KeyDown &&
                                            (ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                                        ) {
                                            onSubmitSearch(query, filterType)
                                            true
                                        } else {
                                            false
                                        }
                                    },
                            )
                        }
                        if (query.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x24FFFFFF))
                                    .clickable { onQueryChange("", filterType) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = strings.clearBtn,
                                    tint = CouchColors.TextPrimary,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val searchFill = when {
                            tvEditing -> Color(0xFF505050)
                            inputFocused -> Color(0xFF414141)
                            else -> Color(0xFF252525)
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(searchFill)
                                .then(
                                    if (!tvEditing) {
                                        Modifier
                                            .focusRequester(tvSearchBoxFocus)
                                            .onFocusChanged {
                                                inputFocused = it.isFocused
                                                if (!it.isFocused) tvSelectDownArmed = false
                                            }
                                            .onPreviewKeyEvent { ev ->
                                                if (!isTvSelectKey(ev.key)) return@onPreviewKeyEvent false
                                                when (ev.type) {
                                                    KeyEventType.KeyDown -> {
                                                        tvSelectDownArmed = true
                                                        true
                                                    }
                                                    KeyEventType.KeyUp -> {
                                                        val shouldOpen = tvSelectDownArmed
                                                        tvSelectDownArmed = false
                                                        if (shouldOpen) {
                                                            tvEditing = true
                                                        }
                                                        true
                                                    }
                                                    else -> false
                                                }
                                            }
                                            .clickable(
                                                interactionSource = tvSearchInteraction,
                                                indication = null,
                                            ) {
                                                tvEditing = true
                                            }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = if (inputFocused || tvEditing) Color.White else CouchColors.TextMuted,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (!tvEditing) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = if (query.isEmpty()) {
                                                strings.searchPlaceholderExtended
                                            } else {
                                                query
                                            },
                                            color = if (query.isEmpty()) CouchColors.TextMuted else CouchColors.TextPrimary,
                                            fontSize = 14.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (inputFocused) {
                                            Text(
                                                text = strings.searchTvOkHint,
                                                color = CouchColors.TextSecondary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0x24FFFFFF))
                                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                } else {
                                    if (query.isEmpty()) {
                                        Text(
                                            text = strings.searchInputPrompt,
                                            color = CouchColors.TextMuted,
                                            fontSize = 14.sp,
                                        )
                                    }
                                    BasicTextField(
                                        value = tvFieldValue,
                                        onValueChange = { nextVal ->
                                            tvFieldValue = nextVal
                                            if (nextVal.text != query) {
                                                onQueryChange(nextVal.text, filterType)
                                            }
                                        },
                                        singleLine = true,
                                        textStyle = TextStyle(color = CouchColors.TextPrimary, fontSize = 14.5.sp),
                                        cursorBrush = SolidColor(Color.White),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(
                                            onSearch = {
                                                val submitted = tvFieldValue.text
                                                onSubmitSearch(submitted, filterType)
                                                imeController.hideSoftKeyboard()
                                                if (submitted.trim().length >= 2) {
                                                    tvMoveToResultsAfterEdit = true
                                                } else {
                                                    tvRestoreContainerFocus = true
                                                }
                                                tvEditing = false
                                            },
                                            onDone = {
                                                val submitted = tvFieldValue.text
                                                onSubmitSearch(submitted, filterType)
                                                imeController.hideSoftKeyboard()
                                                if (submitted.trim().length >= 2) {
                                                    tvMoveToResultsAfterEdit = true
                                                } else {
                                                    tvRestoreContainerFocus = true
                                                }
                                                tvEditing = false
                                            },
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(tvInputFocus)
                                            .onFocusChanged { state ->
                                                if (state.isFocused) {
                                                    tvHadInputFocus = true
                                                    imeController.showSoftKeyboard()
                                                } else if (tvHadInputFocus && tvImeSettled) {
                                                    tvRestoreContainerFocus = true
                                                    tvEditing = false
                                                    imeController.hideSoftKeyboard()
                                                }
                                            }
                                            .onPreviewKeyEvent { ev ->
                                                if (ev.key == Key.Back || ev.key == Key.Escape) {
                                                    if (ev.type == KeyEventType.KeyDown || ev.type == KeyEventType.KeyUp) {
                                                        imeController.hideSoftKeyboard()
                                                        tvRestoreContainerFocus = true
                                                        tvEditing = false
                                                    }
                                                    true
                                                } else if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) {
                                                    imeController.hideSoftKeyboard()
                                                    tvMoveToResultsAfterEdit = true
                                                    tvEditing = false
                                                    true
                                                } else {
                                                    false
                                                }
                                            },
                                    )
                                }
                            }
                        }

                        if (query.isNotEmpty() && !tvEditing) {
                            FocusableSurface(
                                onClick = { onQueryChange("", filterType) },
                                modifier = Modifier.size(38.dp),
                                shape = CircleShape,
                                containerColor = Color(0xCC121215),
                                focusedContainerColor = Color.White,
                                scaleOnFocus = 1.06f,
                                contentAlignment = Alignment.Center,
                            ) { highlighted ->
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = strings.searchClearDesc,
                                    tint = if (highlighted) CouchColors.BgVoid else CouchColors.TextPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }

                val aiPillActive = aiSearchLoading || aiSearchBanner != null
                val canRunAiSearch = query.trim().length >= 2
                FocusableSurface(
                    onClick = {
                        if (canRunAiSearch) {
                            viewStateStore.resetScrollPositionsWithPrefix(pageKey)
                            if (isTv) tvFocusResultsWhenReady = true
                            onAiSearch(query, filterType)
                        } else if (isTv) {
                            tvEditing = true
                        }
                    },
                    modifier = Modifier.height(if (isTv) 44.dp else 40.dp),
                    shape = RoundedCornerShape(22.dp),
                    containerColor = when {
                        aiPillActive -> CouchColors.SurfaceElevated
                        canRunAiSearch -> Color(0xCC18181D)
                        else -> Color(0x99121215)
                    },
                    focusedContainerColor = Color.White,
                    scaleOnFocus = if (isTv) 1.04f else 1.02f,
                    contentAlignment = Alignment.Center,
                ) { highlighted ->
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        if (aiSearchLoading) {
                            CircularProgressIndicator(
                                color = if (highlighted) CouchColors.BgVoid else CouchColors.AccentStarlight,
                                strokeWidth = 1.8.dp,
                                modifier = Modifier.size(14.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = when {
                                    highlighted -> CouchColors.BgVoid
                                    aiPillActive -> CouchColors.AccentStarlight
                                    canRunAiSearch -> CouchColors.AccentStarlight.copy(alpha = 0.9f)
                                    else -> CouchColors.TextMuted
                                },
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        Text(
                            text = strings.searchAiPill,
                            color = when {
                                highlighted -> CouchColors.BgVoid
                                canRunAiSearch || aiPillActive -> CouchColors.TextPrimary
                                else -> CouchColors.TextMuted
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }

                SegmentedPillRow(
                    options = listOf(
                        null to strings.discoverAll,
                        MediaType.MOVIE to strings.navMovies,
                        MediaType.SERIES to strings.discoverTvShows,
                    ),
                    selected = filterType,
                    onSelect = { next ->
                        viewStateStore.resetScrollPositionsWithPrefix(pageKey)
                        onQueryChange(query, next)
                    },
                )
            }

            if (query.trim().length >= 2 && (aiSearchLoading || aiSearchBanner != null)) {
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (aiSearchLoading) {
                        CircularProgressIndicator(
                            color = CouchColors.AccentStarlight,
                            strokeWidth = 1.8.dp,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = strings.searchAiLoading,
                            color = CouchColors.TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else if (aiSearchBanner != null) {
                        val bannerText = when {
                            aiSearchBanner.mode == AiSearchMode.TYPO_FIX &&
                                !aiSearchBanner.correctedQuery.isNullOrBlank() ->
                                strings.searchAiTypoBannerTemplate.replace("{q}", aiSearchBanner.correctedQuery)
                            else ->
                                strings.searchAiMatchesBannerTemplate.replace("{q}", aiSearchBanner.query)
                        }
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = CouchColors.AccentStarlight,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = bannerText,
                            color = CouchColors.TextSecondary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            } else {
                Spacer(Modifier.height(22.dp))
            }
            }

            when {
                loading || (results.isEmpty() && aiSearchLoading) -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(
                            color = if (aiSearchLoading) CouchColors.AccentStarlight else Color.White.copy(alpha = 0.72f),
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(28.dp),
                        )
                        if (aiSearchLoading) {
                            Text(
                                text = strings.searchAiLoading,
                                color = CouchColors.TextSecondary,
                                fontSize = 13.5.sp,
                            )
                        }
                    }
                }
                query.trim().length < 2 -> {
                    val displayedRows = remember(preSearchRows, preSearchItems, filterType, simklConnected) {
                        val baseRows = if (preSearchRows.isNotEmpty()) {
                            preSearchRows.mapNotNull { row ->
                                val filtered = if (filterType == null) row.items else row.items.filter { it.type == filterType }
                                if (filtered.isEmpty()) null else row.copy(items = filtered)
                            }
                        } else {
                            val filtered = if (filterType == null) preSearchItems else preSearchItems.filter { it.type == filterType }
                            if (filtered.isEmpty()) {
                                emptyList()
                            } else {
                                listOf(
                                    CatalogRow(
                                        id = "search_recommended",
                                        title = if (simklConnected) strings.searchRecommendedForYou else strings.searchTrendingNow,
                                        sourceId = "src_tmdb",
                                        items = filtered,
                                        mediaType = filterType ?: MediaType.MOVIE,
                                    ),
                                )
                            }
                        }
                        baseRows
                    }
                    when {
                        preSearchLoading && displayedRows.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                color = Color.White.copy(alpha = 0.72f),
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        displayedRows.isNotEmpty() -> {
                            val preListKey = "${pageKey}::pre_rows"
                            val preListState = rememberPersistentLazyListState(key = preListKey, itemCount = displayedRows.size)
                            DisposableEffect(navCoordinator, preListState, isTv) {
                                val scrollTopHandler: () -> Unit = {
                                    if (isTv && (preListState.firstVisibleItemIndex != 0 || preListState.firstVisibleItemScrollOffset != 0)) {
                                        scope.launch { preListState.scrollToItem(0, 0) }
                                    }
                                }
                                navCoordinator.onScrollToTop = scrollTopHandler
                                onDispose {
                                    if (navCoordinator.onScrollToTop === scrollTopHandler) navCoordinator.onScrollToTop = null
                                }
                            }
                            LaunchedEffect(preListState, navCoordinator) {
                                snapshotFlow {
                                    preListState.firstVisibleItemIndex == 0 && preListState.firstVisibleItemScrollOffset <= 40
                                }.collect { atTop ->
                                    if (atTop) navCoordinator.onScrolledToTop?.invoke()
                                    else navCoordinator.onScrolledBelowTop?.invoke()
                                }
                            }
                            dev.couchplay.shared.ui.components.ProvideTopLockedTvBringIntoViewSpec(
                                isAtTop = { preListState.firstVisibleItemIndex == 0 && preListState.firstVisibleItemScrollOffset == 0 },
                            ) {
                            LazyColumn(
                                state = preListState,
                                contentPadding = PaddingValues(bottom = 48.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                itemsIndexed(
                                    items = displayedRows,
                                    key = { _, it -> it.id },
                                    contentType = { _, _ -> "poster_shelf" },
                                ) { rowIndex, row ->
                                    FluidShelfSection(
                                        title = row.title,
                                        topPadding = if (rowIndex == 0) 4.dp else 26.dp,
                                        horizontalPadding = 48.dp,
                                        itemSpacing = 18.dp,
                                        shelfStateKey = "${pageKey}::row_${row.id}",
                                        onUpFromRow = if (isTv && rowIndex == 0) {
                                            { runCatching { tvSearchBoxFocus.requestFocus(); true }.getOrDefault(false) }
                                        } else {
                                            null
                                        },
                                    ) {
                                        itemsIndexed(
                                            items = row.items,
                                            key = { _, item -> "${row.id}_${item.type}:${item.canonicalKey()}" },
                                            contentType = { _, _ -> "poster_card" },
                                        ) { index, item ->
                                            if (index >= row.items.size - 4) {
                                                LaunchedEffect(row.id, row.items.size) {
                                                    onLoadMorePreSearchRow(row.id)
                                                }
                                            }
                                            val cardKey = "pre_${row.id}_${item.type}:${item.canonicalKey()}"
                                            val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                                            val effectiveFocus = restoreFocus ?: if (rowIndex == 0 && index == 0) firstResultOrRowFocus else null
                                            PosterCard(
                                                item = item,
                                                focusRequester = effectiveFocus,
                                                onClick = {
                                                    viewStateStore.saveScrollPosition(
                                                        preListKey,
                                                        preListState.firstVisibleItemIndex,
                                                        preListState.firstVisibleItemScrollOffset,
                                                    )
                                                    viewStateStore.recordClickedCard(pageKey, cardKey)
                                                    onOpenDetail(item)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            }
                        }
                        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = strings.searchPlaceholder,
                                style = MaterialTheme.typography.bodyLarge,
                                color = CouchColors.TextMuted,
                            )
                        }
                    }
                }
                results.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(strings.searchNoMatchesTemplate.replace("{q}", query), style = MaterialTheme.typography.bodyLarge)
                }
                else -> {
                    val resGridKey = "${pageKey}::res"
                    val resGridState = rememberPersistentLazyGridState(key = resGridKey, itemCount = results.size)
                    DisposableEffect(navCoordinator, resGridState, isTv) {
                        val scrollTopHandler: () -> Unit = {
                            if (isTv && (resGridState.firstVisibleItemIndex != 0 || resGridState.firstVisibleItemScrollOffset != 0)) {
                                scope.launch { resGridState.scrollToItem(0, 0) }
                            }
                        }
                        navCoordinator.onScrollToTop = scrollTopHandler
                        onDispose {
                            if (navCoordinator.onScrollToTop === scrollTopHandler) navCoordinator.onScrollToTop = null
                        }
                    }
                    LaunchedEffect(resGridState, navCoordinator) {
                        snapshotFlow {
                            resGridState.firstVisibleItemIndex == 0 && resGridState.firstVisibleItemScrollOffset <= 40
                        }.collect { atTop ->
                            if (atTop) navCoordinator.onScrolledToTop?.invoke()
                            else navCoordinator.onScrolledBelowTop?.invoke()
                        }
                    }
                    val resGridNav = dev.couchplay.shared.ui.components.rememberTvGridColumnNavigator(resGridState)
                    dev.couchplay.shared.ui.components.ProvideTopLockedTvBringIntoViewSpec(
                        isAtTop = { resGridState.firstVisibleItemIndex == 0 && resGridState.firstVisibleItemScrollOffset == 0 },
                    ) {
                    LazyVerticalGrid(
                        state = resGridState,
                        columns = GridCells.Adaptive(248.dp),
                        contentPadding = PaddingValues(
                            start = 48.dp,
                            end = 48.dp,
                            top = if (isTv) 10.dp else 0.dp,
                            bottom = 40.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        itemsIndexed(
                            items = results,
                            key = { _, it -> "${it.type}:${it.id}" },
                            contentType = { _, _ -> "poster_card" },
                        ) { index, item ->
                            val cardKey = "res_${item.type}:${item.canonicalKey()}"
                            val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                            val effectiveFocus = dev.couchplay.shared.ui.components.rememberTvGridItemFocusRequester(
                                navigator = resGridNav,
                                gridIndex = index,
                                externalRequester = restoreFocus ?: if (index == 0) firstResultOrRowFocus else null,
                            )
                            Box(
                                modifier = Modifier.tvGridColumnVerticalNav(
                                    enabled = isTv,
                                    navigator = resGridNav,
                                    gridIndex = index,
                                    firstCardGridIndex = 0,
                                    cardCount = results.size,
                                ),
                            ) {
                            PosterCard(
                                item = item,
                                cardWidth = null,
                                focusRequester = effectiveFocus,
                                onClick = {
                                    viewStateStore.saveScrollPosition(
                                        resGridKey,
                                        resGridState.firstVisibleItemIndex,
                                        resGridState.firstVisibleItemScrollOffset,
                                    )
                                    viewStateStore.recordClickedCard(pageKey, cardKey)
                                    onOpenDetail(item)
                                },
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
