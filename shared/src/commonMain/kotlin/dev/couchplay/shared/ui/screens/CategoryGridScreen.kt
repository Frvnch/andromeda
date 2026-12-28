package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.data.sources.DiscoverSortOption
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.ui.CategoryGridUiState
import dev.couchplay.shared.ui.LocalBrowseViewStateStore
import dev.couchplay.shared.ui.components.AndromedaIcons
import dev.couchplay.shared.ui.components.PixelStarsBackground
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.RequestInitialFocusEffect
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.tvGridColumnVerticalNav
import dev.couchplay.shared.ui.components.rememberTopLockedTvBringIntoViewSpec
import dev.couchplay.shared.ui.i18n.AppStrings
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.rememberCardRestoreFocusRequester
import dev.couchplay.shared.ui.rememberPendingFocusKeyFor
import dev.couchplay.shared.ui.rememberPersistentLazyGridState
import dev.couchplay.shared.ui.theme.CouchColors

/**
 * Reusable full-grid Category / "More" screen opened by every horizontal carousel's `More` button.
 * - Preserves scroll position and D-pad card focus when opening Details and pressing Back.
 * - Supports live sorting and infinite pagination for TMDB / AniList / Home rows, as well as
 *   full expanded grids for fixed-list carousels (Simkl Recommendations, Upcoming & Airing Next).
 */
@Composable
fun CategoryGridScreen(
    uiState: CategoryGridUiState,
    onSortChanged: (DiscoverSortOption) -> Unit,
    onLoadNextPage: () -> Unit,
    onOpenDetail: (MediaItem) -> Unit,
    onBack: () -> Unit,
    topStartInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val spec = uiState.spec ?: return
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val viewStateStore = LocalBrowseViewStateStore.current
    val pageKey = "cat_grid_${spec.id}"
    val gridState = rememberPersistentLazyGridState(key = pageKey, itemCount = uiState.items.size)
    val pendingFocusKey = rememberPendingFocusKeyFor(pageKey)
    val initialGridFocus = remember { FocusRequester() }
    val backBtnFocus = remember { FocusRequester() }

    RequestInitialFocusEffect(
        focusRequester = if (uiState.items.isNotEmpty()) initialGridFocus else backBtnFocus,
        enabled = isTv && pendingFocusKey == null,
        key = "${spec.id}:${uiState.items.isNotEmpty()}",
    )

    Box(modifier = modifier.fillMaxSize()) {
        PixelStarsBackground(intensity = 0.08f)

        val horizontalPad = dev.couchplay.shared.ui.components.TvSafeSpacing.horizontalMargin(isTv, desktopDefault = 44.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = if (isTv) 27.dp else 34.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = horizontalPad + topStartInset, end = horizontalPad),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    TvActionButton(
                        label = strings.backBtn,
                        leadingIcon = AndromedaIcons.BackArrow,
                        compact = true,
                        modifier = Modifier.focusRequester(backBtnFocus),
                        onClick = onBack,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (spec.eyebrow.isNotBlank()) {
                            Text(
                                text = spec.eyebrow.uppercase(),
                                color = Color(0xFFE50914),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.3.sp,
                            )
                        }
                        Text(
                            text = spec.title,
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 28.sp),
                            color = Color.White,
                        )
                        val metaSub = spec.subtitle ?: if (uiState.items.isNotEmpty()) {
                            val unit = if (uiState.items.size == 1) strings.titlesCountSingular else strings.titlesCountPlural
                            "${uiState.items.size} $unit"
                        } else {
                            null
                        }
                        if (!metaSub.isNullOrBlank()) {
                            Text(
                                text = metaSub,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CouchColors.TextSecondary,
                            )
                        }
                    }
                }

                if (spec.supportsSorting) {
                    TvActionButton(
                        label = discoverSortLabel(uiState.sortOption, strings),
                        leadingIcon = Icons.Rounded.FilterList,
                        compact = true,
                        onClick = {
                            val entries = DiscoverSortOption.entries
                            val next = entries[(entries.indexOf(uiState.sortOption) + 1) % entries.size]
                            onSortChanged(next)
                        },
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(
                color = Color(0x14FFFFFF),
                modifier = Modifier.padding(horizontal = horizontalPad),
            )
            Spacer(Modifier.height(16.dp))

            when {
                uiState.loading && uiState.items.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                }
                uiState.items.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(strings.noTitlesAvailable, color = CouchColors.TextSecondary)
                }
                else -> {
                    val gridNav = dev.couchplay.shared.ui.components.rememberTvGridColumnNavigator(gridState)
                    dev.couchplay.shared.ui.components.ProvideTopLockedTvBringIntoViewSpec(
                        isAtTop = { gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0 },
                    ) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(172.dp),
                        contentPadding = PaddingValues(start = horizontalPad, end = horizontalPad, top = 4.dp, bottom = 48.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                    ) {
                        itemsIndexed(
                            items = uiState.items,
                            key = { _, m -> "${m.type}:${m.canonicalKey()}" },
                            contentType = { _, _ -> "poster_card" },
                        ) { index, media ->
                            if (spec.supportsPagination && uiState.hasMore && index >= uiState.items.size - 6 && !uiState.loading && !uiState.loadingMore) {
                                LaunchedEffect(uiState.items.size, uiState.currentPage) {
                                    onLoadNextPage()
                                }
                            }
                            val cardKey = "card_${media.type}:${media.canonicalKey()}"
                            val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                            val itemFocus = dev.couchplay.shared.ui.components.rememberTvGridItemFocusRequester(
                                navigator = gridNav,
                                gridIndex = index,
                                externalRequester = restoreFocus ?: if (index == 0) initialGridFocus else null,
                            )
                            VerticalDiscoverPosterCard(
                                item = media,
                                focusRequester = itemFocus,
                                modifier = Modifier.tvGridColumnVerticalNav(
                                    enabled = isTv,
                                    navigator = gridNav,
                                    gridIndex = index,
                                    firstCardGridIndex = 0,
                                    cardCount = uiState.items.size,
                                ),
                                onClick = {
                                    viewStateStore.saveScrollPosition(
                                        pageKey,
                                        gridState.firstVisibleItemIndex,
                                        gridState.firstVisibleItemScrollOffset,
                                    )
                                    viewStateStore.recordClickedCard(pageKey, cardKey)
                                    onOpenDetail(media)
                                },
                            )
                        }

                        if (spec.supportsPagination && uiState.hasMore) {
                            item(key = "category_load_more", span = { GridItemSpan(maxLineSpan) }, contentType = "load_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (uiState.loadingMore) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    } else {
                                        TvActionButton(
                                            label = strings.loadMoreBtn,
                                            compact = true,
                                            onClick = onLoadNextPage,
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

fun discoverSortLabel(option: DiscoverSortOption, strings: AppStrings): String = when (option) {
    DiscoverSortOption.MOST_POPULAR -> strings.sortMostPopular
    DiscoverSortOption.TOP_RATED -> strings.sortTopRated
    DiscoverSortOption.TRENDING -> strings.sortTrending
    DiscoverSortOption.NEWEST -> strings.sortNewest
    DiscoverSortOption.SHORTEST_RUNTIME -> strings.sortShortestRuntime
    DiscoverSortOption.TITLE_AZ -> strings.sortTitleAz
}
