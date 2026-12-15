package dev.couchplay.shared.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.couchplay.shared.data.sources.DiscoverDecadeFilter
import dev.couchplay.shared.data.sources.DiscoverMediaFilter
import dev.couchplay.shared.data.sources.DiscoverMoodFilter
import dev.couchplay.shared.data.sources.DiscoverSortOption
import dev.couchplay.shared.data.sources.TmdbCatalogProvider
import dev.couchplay.shared.model.ContentCategory
import dev.couchplay.shared.model.CustomHomeRow
import dev.couchplay.shared.model.CustomRowMediaType
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.platform.currentTimeMillis
import dev.couchplay.shared.ui.i18n.AppStrings
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.screens.discoverSortLabel
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent

data class BuiltinHomeRowMeta(
    val id: String,
    val titleEn: String,
    val titleFr: String,
    val isContinueWatching: Boolean = false,
    val requiredCategory: ContentCategory? = null,
)

val BUILTIN_HOME_ROWS = listOf(
    BuiltinHomeRowMeta(UserPreferences.ROW_CONTINUE_WATCHING, "Currently Watching", "En cours de lecture", isContinueWatching = true),
    BuiltinHomeRowMeta(UserPreferences.ROW_SIMKL_RECOMMENDATIONS, "Recommended For You", "Recommandé pour vous"),
    BuiltinHomeRowMeta(UserPreferences.ROW_UPCOMING_AIRING, "Upcoming & Airing Next", "À venir & Prochains épisodes"),
    BuiltinHomeRowMeta(UserPreferences.ROW_TRENDING_MOVIES, "Trending Movies", "Films tendances", requiredCategory = ContentCategory.MOVIES),
    BuiltinHomeRowMeta(UserPreferences.ROW_TRENDING_SERIES, "Trending TV Shows", "Séries TV tendances", requiredCategory = ContentCategory.TV_SERIES),
    BuiltinHomeRowMeta(UserPreferences.ROW_TOP_RATED, "Top Rated Masterpieces", "Chefs-d'œuvre les mieux notés"),
    BuiltinHomeRowMeta(UserPreferences.ROW_SCI_FI, "Sci-Fi & Future Universes", "Sci-Fi & Univers futurs"),
    BuiltinHomeRowMeta(UserPreferences.ROW_ACTION, "High-Octane Action", "Action intense"),
    BuiltinHomeRowMeta(UserPreferences.ROW_ANIMATION, "Animated Worlds", "Mondes animés", requiredCategory = ContentCategory.ANIMATION),
    BuiltinHomeRowMeta(UserPreferences.ROW_ANIME, "Popular Anime", "Anime populaires", requiredCategory = ContentCategory.ANIME),
    BuiltinHomeRowMeta(UserPreferences.ROW_DOCUMENTARY, "Documentaries", "Documentaires", requiredCategory = ContentCategory.DOCUMENTARY),
)

private sealed interface EditableHomeRowEntry {
    val id: String
    data class Builtin(val meta: BuiltinHomeRowMeta, val hidden: Boolean) : EditableHomeRowEntry {
        override val id: String = meta.id
    }
    data class Custom(val row: CustomHomeRow) : EditableHomeRowEntry {
        override val id: String = row.id
    }
}

@Composable
fun HomeCustomizeModal(
    preferences: UserPreferences,
    onUpdatePreferences: (UserPreferences) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC06070B))
            .onPreviewKeyEvent { ev ->
                if ((ev.key == Key.Escape || ev.key == Key.Back) && ev.type == KeyEventType.KeyDown) {
                    onDismiss()
                    true
                } else {
                    false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 32.dp, vertical = 28.dp)
                .widthIn(max = 780.dp)
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF10121A))
                .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(20.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = strings.homeCustomizeTitle,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    Text(
                        text = strings.homeCustomizeSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CouchColors.TextSecondary,
                    )
                }
                TvIconCircleButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = strings.closeBtn,
                    sizeDp = 34,
                    onClick = onDismiss,
                )
            }

            HorizontalDivider(color = Color(0x16FFFFFF))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                HomeCustomizeContent(
                    preferences = preferences,
                    onUpdatePreferences = onUpdatePreferences,
                )
            }
        }
    }
}

@Composable
fun HomeCustomizeContent(
    preferences: UserPreferences,
    onUpdatePreferences: (UserPreferences) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val accent = LocalAndromedaAccent.current
    var showBuilder by remember { mutableStateOf(false) }

    val customById = remember(preferences.customHomeRows) {
        preferences.customHomeRows.associateBy { it.id }
    }
    val allOrderedIds = remember(preferences.homeRowOrder, preferences.customHomeRows) {
        (preferences.homeRowOrder + UserPreferences.DEFAULT_HOME_ROW_ORDER + preferences.customHomeRows.map { it.id })
            .distinct()
    }
    val baseEntries = remember(allOrderedIds, preferences.hiddenHomeRowIds, preferences.enabledCategories, customById) {
        allOrderedIds.mapNotNull { id ->
            val custom = customById[id]
            if (custom != null) {
                EditableHomeRowEntry.Custom(custom)
            } else {
                val meta = BUILTIN_HOME_ROWS.firstOrNull { it.id == id } ?: return@mapNotNull null
                if (meta.requiredCategory != null && !preferences.isCategoryEnabled(meta.requiredCategory)) {
                    return@mapNotNull null
                }
                EditableHomeRowEntry.Builtin(meta, hidden = id in preferences.hiddenHomeRowIds)
            }
        }
    }

    // Live drag-to-reorder state for desktop (macOS & Windows)
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var workingOrderIds by remember { mutableStateOf<List<String>>(baseEntries.map { it.id }) }
    val rowHeights = remember { mutableStateMapOf<String, Int>() }
    val latestPreferences by rememberUpdatedState(preferences)
    val latestOnUpdate by rememberUpdatedState(onUpdatePreferences)

    // TV D-pad focus tracking: follow the moved row's Up/Down button after swapping
    val upFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val downFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    var pendingTvFocus by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    LaunchedEffect(baseEntries, draggingId) {
        if (draggingId == null) {
            workingOrderIds = baseEntries.map { it.id }
        }
    }

    val entryById = remember(baseEntries) { baseEntries.associateBy { it.id } }
    val entries = remember(workingOrderIds, entryById, baseEntries) {
        if (draggingId == null) {
            baseEntries
        } else {
            val ordered = workingOrderIds.mapNotNull { entryById[it] }
            val remaining = baseEntries.filter { it.id !in workingOrderIds }
            ordered + remaining
        }
    }

    LaunchedEffect(entries, pendingTvFocus) {
        val target = pendingTvFocus ?: return@LaunchedEffect
        val (rowId, preferUp) = target
        val newIdx = entries.indexOfFirst { it.id == rowId }
        if (newIdx >= 0) {
            withFrameNanos { }
            val canGoUp = newIdx > 0
            val canGoDown = newIdx < entries.lastIndex
            val requester = when {
                preferUp && canGoUp -> upFocusRequesters[rowId]
                !preferUp && canGoDown -> downFocusRequesters[rowId]
                canGoUp -> upFocusRequesters[rowId]
                canGoDown -> downFocusRequesters[rowId]
                else -> null
            }
            runCatching { requester?.requestFocus() }
        }
        pendingTvFocus = null
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Top action bar: + Add Custom Row & Restore Defaults
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TvActionButton(
                label = strings.homeAddCustomRowBtn,
                leadingIcon = Icons.Rounded.Add,
                primary = !showBuilder,
                compact = true,
                onClick = { showBuilder = !showBuilder },
            )
            TvActionButton(
                label = strings.homeRestoreDefaultsBtn,
                leadingIcon = Icons.Rounded.Restore,
                compact = true,
                onClick = {
                    showBuilder = false
                    onUpdatePreferences(
                        preferences.copy(
                            homeRowOrder = UserPreferences.DEFAULT_HOME_ROW_ORDER,
                            hiddenHomeRowIds = emptySet(),
                            customHomeRows = emptyList(),
                        ),
                    )
                },
            )
        }

        if (showBuilder) {
            CustomRowBuilderCard(
                preferences = preferences,
                strings = strings,
                onCancel = { showBuilder = false },
                onCreate = { newRow ->
                    val nextCustom = preferences.customHomeRows + newRow
                    val nextOrder = (preferences.homeRowOrder + UserPreferences.DEFAULT_HOME_ROW_ORDER + newRow.id).distinct()
                    onUpdatePreferences(
                        preferences.copy(
                            homeRowOrder = nextOrder,
                            customHomeRows = nextCustom,
                        ),
                    )
                    showBuilder = false
                },
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            entries.forEachIndexed { idx, entry ->
                key(entry.id) {
                    val isDragging = draggingId == entry.id
                    val isHidden = entry is EditableHomeRowEntry.Builtin && entry.hidden
                    val title = when (entry) {
                        is EditableHomeRowEntry.Builtin -> if (strings.isFrench) entry.meta.titleFr else entry.meta.titleEn
                        is EditableHomeRowEntry.Custom -> entry.row.title
                    }
                    val subtitle: String? = when (entry) {
                        is EditableHomeRowEntry.Builtin -> if (entry.hidden) strings.homeRowHiddenBadge else null
                        is EditableHomeRowEntry.Custom -> buildCustomRowSummary(entry.row, strings)
                    }

                    val dragModifier = if (!isTv) {
                        Modifier.pointerInput(entry.id) {
                            detectDragGestures(
                                onDragStart = {
                                    workingOrderIds = entries.map { it.id }
                                    draggingId = entry.id
                                    dragOffsetY = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetY += dragAmount.y
                                    val curList = workingOrderIds.toMutableList()
                                    val curIdx = curList.indexOf(entry.id)
                                    if (curIdx >= 0) {
                                        if (dragOffsetY > 0f && curIdx < curList.lastIndex) {
                                            val nextH = (rowHeights[curList[curIdx + 1]] ?: 56).toFloat()
                                            if (dragOffsetY > nextH * 0.55f) {
                                                val swapped = curList[curIdx + 1]
                                                curList[curIdx + 1] = curList[curIdx]
                                                curList[curIdx] = swapped
                                                workingOrderIds = curList
                                                dragOffsetY -= nextH
                                            }
                                        } else if (dragOffsetY < 0f && curIdx > 0) {
                                            val prevH = (rowHeights[curList[curIdx - 1]] ?: 56).toFloat()
                                            if (dragOffsetY < -prevH * 0.55f) {
                                                val swapped = curList[curIdx - 1]
                                                curList[curIdx - 1] = curList[curIdx]
                                                curList[curIdx] = swapped
                                                workingOrderIds = curList
                                                dragOffsetY += prevH
                                            }
                                        }
                                    }
                                },
                                onDragEnd = {
                                    val finalOrder = workingOrderIds
                                    draggingId = null
                                    dragOffsetY = 0f
                                    val missing = UserPreferences.DEFAULT_HOME_ROW_ORDER.filterNot { it in finalOrder }
                                    latestOnUpdate(latestPreferences.copy(homeRowOrder = finalOrder + missing))
                                },
                                onDragCancel = {
                                    draggingId = null
                                    dragOffsetY = 0f
                                },
                            )
                        }
                    } else {
                        Modifier
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 10f else 0f)
                            .onSizeChanged { rowHeights[entry.id] = it.height }
                            .graphicsLayer {
                                if (isDragging) {
                                    translationY = dragOffsetY
                                    scaleX = 1.015f
                                    scaleY = 1.015f
                                }
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isDragging) Color(0xFF1A1A22) else Color.Transparent)
                            .then(
                                if (isDragging) {
                                    Modifier.border(1.5.dp, accent.primary, RoundedCornerShape(10.dp))
                                } else {
                                    Modifier
                                },
                            )
                            .then(dragModifier)
                            .padding(horizontal = if (isDragging) 8.dp else 2.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (!isTv) {
                            Icon(
                                imageVector = Icons.Rounded.DragIndicator,
                                contentDescription = if (strings.isFrench) "Glisser pour réordonner" else "Drag to reorder",
                                tint = if (isDragging) accent.primary else CouchColors.TextMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            text = "${idx + 1}",
                            color = if (isDragging) accent.primary else CouchColors.TextMuted,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.width(22.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = title,
                                    color = if (isHidden) CouchColors.TextMuted else Color.White,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (entry is EditableHomeRowEntry.Custom) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(accent.primary.copy(alpha = 0.20f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = strings.homeRowCustomBadge,
                                            color = accent.primary,
                                            fontSize = 10.sp,
                                            lineHeight = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                            if (!subtitle.isNullOrBlank()) {
                                Text(
                                    text = subtitle,
                                    color = CouchColors.TextMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            when (entry) {
                                is EditableHomeRowEntry.Builtin -> {
                                    CustomizeIconButton(
                                        icon = if (entry.hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (entry.hidden) strings.homeRowShowBtn else strings.homeRowHideBtn,
                                        tint = if (entry.hidden) CouchColors.TextMuted else Color.White,
                                        onClick = {
                                            val nextHidden = if (entry.hidden) {
                                                preferences.hiddenHomeRowIds - entry.id
                                            } else {
                                                preferences.hiddenHomeRowIds + entry.id
                                            }
                                            onUpdatePreferences(preferences.copy(hiddenHomeRowIds = nextHidden))
                                        },
                                    )
                                }
                                is EditableHomeRowEntry.Custom -> {
                                    CustomizeIconButton(
                                        icon = Icons.Rounded.DeleteOutline,
                                        contentDescription = strings.homeRowRemoveBtn,
                                        tint = Color(0xFFFF6B72),
                                        onClick = {
                                            onUpdatePreferences(
                                                preferences.copy(
                                                    customHomeRows = preferences.customHomeRows.filterNot { it.id == entry.id },
                                                    homeRowOrder = preferences.homeRowOrder.filterNot { it == entry.id },
                                                ),
                                            )
                                        },
                                    )
                                }
                            }

                            if (isTv) {
                                val upRequester = remember(entry.id) {
                                    upFocusRequesters.getOrPut(entry.id) { FocusRequester() }
                                }
                                val downRequester = remember(entry.id) {
                                    downFocusRequesters.getOrPut(entry.id) { FocusRequester() }
                                }
                                CustomizeIconButton(
                                    icon = Icons.Rounded.ArrowUpward,
                                    contentDescription = "Move Up",
                                    enabled = idx > 0,
                                    modifier = Modifier.focusRequester(upRequester),
                                    onClick = {
                                        val mutable = entries.map { it.id }.toMutableList()
                                        val tmp = mutable[idx - 1]
                                        mutable[idx - 1] = mutable[idx]
                                        mutable[idx] = tmp
                                        val missing = UserPreferences.DEFAULT_HOME_ROW_ORDER.filterNot { it in mutable }
                                        pendingTvFocus = entry.id to true
                                        onUpdatePreferences(preferences.copy(homeRowOrder = mutable + missing))
                                    },
                                )
                                CustomizeIconButton(
                                    icon = Icons.Rounded.ArrowDownward,
                                    contentDescription = "Move Down",
                                    enabled = idx < entries.lastIndex,
                                    modifier = Modifier.focusRequester(downRequester),
                                    onClick = {
                                        val mutable = entries.map { it.id }.toMutableList()
                                        val tmp = mutable[idx + 1]
                                        mutable[idx + 1] = mutable[idx]
                                        mutable[idx] = tmp
                                        val missing = UserPreferences.DEFAULT_HOME_ROW_ORDER.filterNot { it in mutable }
                                        pendingTvFocus = entry.id to false
                                        onUpdatePreferences(preferences.copy(homeRowOrder = mutable + missing))
                                    },
                                )
                            }
                        }
                    }
                    if (idx < entries.lastIndex) {
                        HorizontalDivider(color = Color(0x10FFFFFF))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomRowBuilderCard(
    preferences: UserPreferences,
    strings: AppStrings,
    onCancel: () -> Unit,
    onCreate: (CustomHomeRow) -> Unit,
) {
    var mediaType by remember { mutableStateOf(CustomRowMediaType.BOTH) }
    var selectedGenreId by remember { mutableStateOf<Int?>(null) }
    var quebecOnly by remember { mutableStateOf(false) }
    var selectedProviderId by remember { mutableStateOf<String?>(null) }
    var selectedMoodPresetId by remember { mutableStateOf<String?>(null) }
    var selectedSort by remember { mutableStateOf(DiscoverSortOption.MOST_POPULAR) }
    var customTitle by remember { mutableStateOf("") }
    var titleManuallyEdited by remember { mutableStateOf(false) }

    val availableGenres = remember(mediaType) {
        val mf = when (mediaType) {
            CustomRowMediaType.MOVIES -> DiscoverMediaFilter.MOVIES
            CustomRowMediaType.TV_SHOWS -> DiscoverMediaFilter.TV_SHOWS
            CustomRowMediaType.BOTH -> DiscoverMediaFilter.ALL
        }
        TmdbCatalogProvider.genresForMediaFilter(mf).take(14)
    }

    val suggestedTitle = remember(
        mediaType,
        selectedGenreId,
        quebecOnly,
        selectedProviderId,
        selectedMoodPresetId,
        selectedSort,
        strings.isFrench,
    ) {
        suggestCustomRowTitle(
            mediaType = mediaType,
            genreId = selectedGenreId,
            quebecOnly = quebecOnly,
            providerId = selectedProviderId,
            moodPresetId = selectedMoodPresetId,
            sort = selectedSort,
            strings = strings,
        )
    }

    val displayedTitle = if (titleManuallyEdited) customTitle else suggestedTitle

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF161924))
            .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(14.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = strings.homeAddCustomRowBtn,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
        )

        // Row Title
        OutlinedTextField(
            value = displayedTitle,
            onValueChange = {
                customTitle = it
                titleManuallyEdited = it.isNotBlank()
            },
            label = { Text(strings.homeCustomRowTitleLabel, color = CouchColors.TextSecondary) },
            placeholder = { Text(strings.homeCustomRowTitlePlaceholder, color = CouchColors.TextMuted) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color.White,
                unfocusedBorderColor = Color(0x33FFFFFF),
                cursorColor = Color.White,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        // Media Type
        BuilderSectionLabel(strings.homeCustomRowMediaTypeLabel)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                CustomRowMediaType.BOTH to strings.homeCustomRowBoth,
                CustomRowMediaType.MOVIES to strings.discoverMovies,
                CustomRowMediaType.TV_SHOWS to strings.discoverTvShows,
            ).forEach { (mt, label) ->
                BuilderChip(
                    label = label,
                    selected = mediaType == mt,
                    onClick = {
                        mediaType = mt
                        if (mt == CustomRowMediaType.TV_SHOWS && selectedMoodPresetId == DiscoverMoodFilter.UNDER_95_MINS.id) {
                            selectedMoodPresetId = null
                        }
                        if (mt == CustomRowMediaType.TV_SHOWS && selectedSort == DiscoverSortOption.SHORTEST_RUNTIME) {
                            selectedSort = DiscoverSortOption.MOST_POPULAR
                        }
                        if (mt == CustomRowMediaType.BOTH) quebecOnly = false
                        val mf = when (mt) {
                            CustomRowMediaType.MOVIES -> DiscoverMediaFilter.MOVIES
                            CustomRowMediaType.TV_SHOWS -> DiscoverMediaFilter.TV_SHOWS
                            CustomRowMediaType.BOTH -> DiscoverMediaFilter.ALL
                        }
                        selectedGenreId = TmdbCatalogProvider.normalizeGenreIdForMediaFilter(selectedGenreId, mf)
                    },
                )
            }
        }

        // Streaming Service
        BuilderSectionLabel(strings.homeCustomRowProviderLabel)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BuilderChip(
                label = strings.homeCustomRowAny,
                selected = selectedProviderId == null,
                onClick = { selectedProviderId = null },
            )
            TmdbCatalogProvider.PRIMARY_STREAMING_SERVICES.forEach { svc ->
                BuilderChip(
                    label = svc.name,
                    selected = selectedProviderId == svc.id,
                    onClick = { selectedProviderId = if (selectedProviderId == svc.id) null else svc.id },
                )
            }
        }

        // Genre (including Quebecois if enabled)
        BuilderSectionLabel(strings.homeCustomRowFilterLabel)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BuilderChip(
                label = strings.homeCustomRowAny,
                selected = selectedGenreId == null && !quebecOnly,
                onClick = {
                    selectedGenreId = null
                    quebecOnly = false
                },
            )
            if (preferences.showQuebecFilmsFilter && mediaType != CustomRowMediaType.BOTH) {
                BuilderChip(
                    label = if (mediaType == CustomRowMediaType.TV_SHOWS) strings.discoverQuebecTv else strings.discoverQuebecFilms,
                    selected = quebecOnly,
                    onClick = {
                        quebecOnly = !quebecOnly
                        if (quebecOnly) selectedGenreId = null
                    },
                )
            }
            availableGenres.forEach { genre ->
                BuilderChip(
                    label = if (strings.isFrench) genre.nameFr else genre.nameEn,
                    selected = !quebecOnly && selectedGenreId == genre.id,
                    onClick = {
                        quebecOnly = false
                        selectedGenreId = if (selectedGenreId == genre.id) null else genre.id
                    },
                )
            }
        }

        // Mood / Decade
        BuilderSectionLabel(strings.homeCustomRowMoodLabel)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BuilderChip(
                label = strings.homeCustomRowAny,
                selected = selectedMoodPresetId == null,
                onClick = { selectedMoodPresetId = null },
            )
            if (mediaType != CustomRowMediaType.TV_SHOWS) {
                BuilderChip(
                    label = strings.discoverMoodUnder95,
                    selected = selectedMoodPresetId == DiscoverMoodFilter.UNDER_95_MINS.id,
                    onClick = {
                        selectedMoodPresetId = if (selectedMoodPresetId == DiscoverMoodFilter.UNDER_95_MINS.id) null else DiscoverMoodFilter.UNDER_95_MINS.id
                    },
                )
            }
            BuilderChip(
                label = strings.discoverMoodAcclaimed,
                selected = selectedMoodPresetId == DiscoverMoodFilter.ACCLAIMED_8_PLUS.id,
                onClick = {
                    selectedMoodPresetId = if (selectedMoodPresetId == DiscoverMoodFilter.ACCLAIMED_8_PLUS.id) null else DiscoverMoodFilter.ACCLAIMED_8_PLUS.id
                },
            )
            BuilderChip(
                label = strings.discoverMoodHiddenGems,
                selected = selectedMoodPresetId == DiscoverMoodFilter.HIDDEN_GEMS.id,
                onClick = {
                    selectedMoodPresetId = if (selectedMoodPresetId == DiscoverMoodFilter.HIDDEN_GEMS.id) null else DiscoverMoodFilter.HIDDEN_GEMS.id
                },
            )
            DiscoverDecadeFilter.entries.forEach { dec ->
                BuilderChip(
                    label = dec.label,
                    selected = selectedMoodPresetId == dec.id,
                    onClick = {
                        selectedMoodPresetId = if (selectedMoodPresetId == dec.id) null else dec.id
                    },
                )
            }
        }

        // Sort Order
        BuilderSectionLabel(strings.homeCustomRowSortLabel)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val sortChoices = buildList {
                add(DiscoverSortOption.MOST_POPULAR)
                add(DiscoverSortOption.NEWEST)
                add(DiscoverSortOption.TOP_RATED)
                if (mediaType != CustomRowMediaType.TV_SHOWS) add(DiscoverSortOption.SHORTEST_RUNTIME)
            }
            sortChoices.forEach { opt ->
                BuilderChip(
                    label = discoverSortLabel(opt, strings),
                    selected = selectedSort == opt,
                    onClick = { selectedSort = opt },
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TvActionButton(
                label = strings.homeCustomRowCancelBtn,
                compact = true,
                onClick = onCancel,
            )
            Spacer(Modifier.width(10.dp))
            TvActionButton(
                label = strings.homeCustomRowSaveBtn,
                primary = true,
                compact = true,
                onClick = {
                    val finalTitle = displayedTitle.trim().ifBlank { suggestedTitle }
                    val row = CustomHomeRow(
                        id = "custom_row_${currentTimeMillis()}",
                        title = finalTitle,
                        mediaType = mediaType,
                        genreId = if (quebecOnly) null else selectedGenreId,
                        quebecOnly = quebecOnly,
                        streamingProviderId = selectedProviderId,
                        moodPresetId = selectedMoodPresetId,
                        sortOption = selectedSort.name,
                    )
                    onCreate(row)
                },
            )
        }
    }
}

@Composable
private fun BuilderSectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        color = CouchColors.TextMuted,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.9.sp,
    )
}

@Composable
private fun BuilderChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FocusableSurface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        containerColor = if (selected) Color.White else Color(0xFF1F2333),
        focusedContainerColor = Color.White,
        border = BorderStroke(1.dp, if (selected) Color.White else Color(0x22FFFFFF)),
        focusedBorder = BorderStroke(1.5.dp, Color.White),
        scaleOnFocus = 1.03f,
    ) { focused ->
        Text(
            text = label,
            color = if (selected || focused) CouchColors.BgVoid else CouchColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun CustomizeIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean = true,
    tint: Color = Color.White,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    FocusableSurface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(32.dp),
        shape = CircleShape,
        containerColor = if (enabled) Color(0xFF1A1D2A) else Color(0xFF11131C),
        focusedContainerColor = Color.White,
        border = BorderStroke(1.dp, if (enabled) Color(0x22FFFFFF) else Color(0x0EFFFFFF)),
        focusedBorder = BorderStroke(1.5.dp, Color.White),
        contentAlignment = Alignment.Center,
    ) { focused ->
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> Color(0x40FFFFFF)
                focused -> CouchColors.BgVoid
                else -> tint
            },
            modifier = Modifier.size(16.dp),
        )
    }
}

private fun suggestCustomRowTitle(
    mediaType: CustomRowMediaType,
    genreId: Int?,
    quebecOnly: Boolean,
    providerId: String?,
    moodPresetId: String?,
    sort: DiscoverSortOption,
    strings: AppStrings,
): String {
    val parts = ArrayList<String>()
    if (quebecOnly) {
        parts.add(if (mediaType == CustomRowMediaType.TV_SHOWS) strings.discoverQuebecTv else strings.discoverQuebecFilms)
    } else if (genreId != null) {
        val chip = TmdbCatalogProvider.DISCOVER_GENRES.firstOrNull { it.id == genreId }
        if (chip != null) parts.add(if (strings.isFrench) chip.nameFr else chip.nameEn)
    }
    moodPresetId?.let { mid ->
        when (mid) {
            DiscoverMoodFilter.UNDER_95_MINS.id -> parts.add(strings.discoverMoodUnder95)
            DiscoverMoodFilter.ACCLAIMED_8_PLUS.id -> parts.add(strings.discoverMoodAcclaimed)
            DiscoverMoodFilter.HIDDEN_GEMS.id -> parts.add(strings.discoverMoodHiddenGems)
            else -> DiscoverDecadeFilter.entries.firstOrNull { it.id == mid }?.let { parts.add(it.label) }
        }
    }
    if (parts.isEmpty()) {
        parts.add(discoverSortLabel(sort, strings))
    }
    val typeSuffix = when (mediaType) {
        CustomRowMediaType.MOVIES -> strings.discoverMovies
        CustomRowMediaType.TV_SHOWS -> strings.discoverTvShows
        CustomRowMediaType.BOTH -> null
    }
    if (typeSuffix != null && !quebecOnly) {
        parts.add(typeSuffix)
    }
    val providerName = TmdbCatalogProvider.streamingServiceById(providerId)?.name
    val base = parts.joinToString(" ")
    return if (providerName != null) {
        if (strings.isFrench) "$base sur $providerName" else "$base on $providerName"
    } else {
        base
    }
}

private fun buildCustomRowSummary(row: CustomHomeRow, strings: AppStrings): String {
    val tags = ArrayList<String>()
    tags.add(
        when (row.mediaType) {
            CustomRowMediaType.MOVIES -> strings.discoverMovies
            CustomRowMediaType.TV_SHOWS -> strings.discoverTvShows
            CustomRowMediaType.BOTH -> strings.homeCustomRowBoth
        },
    )
    TmdbCatalogProvider.streamingServiceById(row.streamingProviderId)?.let { tags.add(it.name) }
    if (row.quebecOnly) {
        tags.add(if (row.mediaType == CustomRowMediaType.TV_SHOWS) strings.discoverQuebecTv else strings.discoverQuebecFilms)
    } else if (row.genreId != null) {
        TmdbCatalogProvider.DISCOVER_GENRES.firstOrNull { it.id == row.genreId }?.let {
            tags.add(if (strings.isFrench) it.nameFr else it.nameEn)
        }
    }
    row.moodPresetId?.let { mid ->
        when (mid) {
            DiscoverMoodFilter.UNDER_95_MINS.id -> tags.add(strings.discoverMoodUnder95)
            DiscoverMoodFilter.ACCLAIMED_8_PLUS.id -> tags.add(strings.discoverMoodAcclaimed)
            DiscoverMoodFilter.HIDDEN_GEMS.id -> tags.add(strings.discoverMoodHiddenGems)
            else -> DiscoverDecadeFilter.entries.firstOrNull { it.id == mid }?.let { tags.add(it.label) }
        }
    }
    return tags.joinToString(" · ")
}
