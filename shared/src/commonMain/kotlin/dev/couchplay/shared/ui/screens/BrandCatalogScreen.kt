package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.data.sources.BrandKind
import dev.couchplay.shared.data.sources.BrandMediaFilter
import dev.couchplay.shared.data.sources.DiscoverSortOption
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.ui.BrandCatalogUiState
import dev.couchplay.shared.ui.LocalBrowseViewStateStore
import dev.couchplay.shared.ui.components.AndromedaIcons
import dev.couchplay.shared.ui.components.BrandLogoAssets
import dev.couchplay.shared.ui.components.BrandLogoImage
import dev.couchplay.shared.ui.components.PixelStarsBackground
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.RequestInitialFocusEffect
import dev.couchplay.shared.ui.components.SegmentedPillRow
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.tvGridColumnVerticalNav
import dev.couchplay.shared.ui.components.rememberTopLockedTvBringIntoViewSpec
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.rememberCardRestoreFocusRequester
import dev.couchplay.shared.ui.rememberPendingFocusKeyFor
import dev.couchplay.shared.ui.rememberPersistentLazyGridState
import dev.couchplay.shared.ui.theme.CouchColors

/**
 * Dedicated drill-down catalog page for any Streaming Network (e.g., Netflix, HBO/Max, Apple TV+)
 * or Film Studio (e.g., A24, Marvel Studios, Pixar) selected from Discover > Networks & Studios.
 */
@Composable
fun BrandCatalogScreen(
    uiState: BrandCatalogUiState,
    logoUrl: String?,
    onFilterChanged: (BrandMediaFilter, DiscoverSortOption) -> Unit,
    onLoadNextPage: () -> Unit,
    onOpenDetail: (MediaItem) -> Unit,
    onBack: () -> Unit,
    topStartInset: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val brand = uiState.brand ?: return
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val viewStateStore = LocalBrowseViewStateStore.current
    val pageKey = "brand_${brand.id}"
    val gridState = rememberPersistentLazyGridState(key = pageKey, itemCount = uiState.items.size)
    val pendingFocusKey = rememberPendingFocusKeyFor(pageKey)
    val accentColor = Color(brand.accentHex)
    val hasLocalLogo = remember(brand.id) { BrandLogoAssets.drawableFor(brand.id) != null }
    val initialBrandFocus = remember { FocusRequester() }
    val backBtnFocus = remember { FocusRequester() }

    RequestInitialFocusEffect(
        focusRequester = if (uiState.items.isNotEmpty()) initialBrandFocus else backBtnFocus,
        enabled = isTv && pendingFocusKey == null,
        key = "${brand.id}:${uiState.items.isNotEmpty()}",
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
                    // Brand Logo Emblem + Title
                    if (hasLocalLogo || !logoUrl.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .height(46.dp)
                                .widthIn(min = 76.dp, max = 148.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CouchColors.SurfaceDark)
                                .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            BrandLogoImage(
                                brand = brand,
                                remoteLogoUrl = logoUrl,
                                maxWidth = 118.dp,
                                maxHeight = 28.dp,
                                compact = true,
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (brand.kind == BrandKind.NETWORK) {
                                strings.brandNetworkEyebrow
                            } else {
                                strings.brandStudioEyebrow
                            },
                            color = accentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.3.sp,
                        )
                        Text(
                            text = brand.name,
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 28.sp),
                            color = Color.White,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (brand.supportsMoviesAndTv) {
                        SegmentedPillRow(
                            options = listOf(
                                BrandMediaFilter.ALL to strings.discoverAll,
                                BrandMediaFilter.MOVIES to strings.discoverMovies,
                                BrandMediaFilter.TV_SHOWS to strings.discoverTvShows,
                            ),
                            selected = uiState.mediaFilter,
                            onSelect = { nextFilter ->
                                onFilterChanged(nextFilter, uiState.sortOption)
                            },
                        )
                    }
                    TvActionButton(
                        label = discoverSortLabel(uiState.sortOption, strings),
                        leadingIcon = Icons.Rounded.FilterList,
                        compact = true,
                        onClick = {
                            val entries = DiscoverSortOption.entries
                            val next = entries[(entries.indexOf(uiState.sortOption) + 1) % entries.size]
                            onFilterChanged(uiState.mediaFilter, next)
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
                    Text(
                        text = strings.noBrandTitlesTemplate.replace("{brand}", brand.name),
                        color = CouchColors.TextSecondary,
                    )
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
                            if (uiState.hasMore && index >= uiState.items.size - 6 && !uiState.loading && !uiState.loadingMore) {
                                LaunchedEffect(uiState.items.size, uiState.currentPage) {
                                    onLoadNextPage()
                                }
                            }
                            val cardKey = "card_${media.type}:${media.canonicalKey()}"
                            val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                            val itemFocus = dev.couchplay.shared.ui.components.rememberTvGridItemFocusRequester(
                                navigator = gridNav,
                                gridIndex = index,
                                externalRequester = restoreFocus ?: if (index == 0) initialBrandFocus else null,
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

                        if (uiState.hasMore) {
                            item(key = "brand_load_more", span = { GridItemSpan(maxLineSpan) }, contentType = "load_more") {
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
