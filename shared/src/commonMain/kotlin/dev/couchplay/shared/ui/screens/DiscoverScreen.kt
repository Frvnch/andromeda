package dev.couchplay.shared.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import dev.couchplay.shared.platform.serviceLogoBitmap
import dev.couchplay.shared.ui.components.isCamOnlyItem
import dev.couchplay.shared.ui.components.ratingsFor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import dev.couchplay.shared.data.sources.BrandEntity
import dev.couchplay.shared.data.sources.DiscoverDecadeFilter
import dev.couchplay.shared.data.sources.DiscoverMediaFilter
import dev.couchplay.shared.data.sources.DiscoverMoodFilter
import dev.couchplay.shared.data.sources.DiscoverSortOption
import dev.couchplay.shared.data.sources.DiscoverYearFilter
import dev.couchplay.shared.data.sources.StreamingServiceChip
import dev.couchplay.shared.data.sources.TmdbCatalogProvider
import dev.couchplay.shared.model.CatalogRow
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.platform.formatOneDecimal
import dev.couchplay.shared.ui.DiscoverUiState
import dev.couchplay.shared.ui.LocalBrowseViewStateStore
import dev.couchplay.shared.ui.NavTab
import dev.couchplay.shared.ui.components.AndromedaTag
import dev.couchplay.shared.ui.components.AndromedaTagMark
import dev.couchplay.shared.ui.components.AndromedaTagTone
import dev.couchplay.shared.ui.components.BrandLogoAssets
import dev.couchplay.shared.ui.components.BrandLogoImage
import dev.couchplay.shared.ui.components.PixelStarsBackground
import dev.couchplay.shared.ui.components.FocusableSurface
import dev.couchplay.shared.ui.components.WatchedCheckBadge
import dev.couchplay.shared.ui.components.LocalCardQuickActions
import dev.couchplay.shared.ui.components.LocalDesktopScrollAxisLock
import dev.couchplay.shared.ui.components.LocalIsTvDevice
import dev.couchplay.shared.ui.components.LocalTvBrowseNavCoordinator
import dev.couchplay.shared.ui.components.LocalWatchedIndex
import dev.couchplay.shared.ui.components.ResilientCardImage
import dev.couchplay.shared.ui.components.SegmentedPillRow
import dev.couchplay.shared.ui.components.TvActionButton
import dev.couchplay.shared.ui.components.tvGridColumnVerticalNav
import dev.couchplay.shared.ui.components.TvPivotBringIntoViewSpec
import dev.couchplay.shared.ui.components.fluidHorizontalWheelScroll
import dev.couchplay.shared.ui.components.rememberTopLockedTvBringIntoViewSpec
import dev.couchplay.shared.ui.i18n.LocalAppStrings
import dev.couchplay.shared.ui.rememberCardRestoreFocusRequester
import dev.couchplay.shared.ui.rememberPendingFocusKeyFor
import dev.couchplay.shared.ui.rememberPersistentLazyGridState
import dev.couchplay.shared.ui.theme.CouchColors
import dev.couchplay.shared.ui.theme.LocalAndromedaAccent
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.imageResource
import dev.seyfarth.tablericons.TablerIcons
import dev.seyfarth.tablericons.outlined.ChevronRight as TablerChevronRight
import dev.seyfarth.tablericons.outlined.Check as TablerCheck

/**
 * CineLite Live TMDB Catalog Discover Tab (SPEC §8, matches 02-discover-catalog.png):
 * - Header: LIVE TMDB CATALOG eyebrow + All Movies & TV Shows + subtitle
 * - Top-right: Media-type pill switcher (All | Movies | TV Shows | Networks & Studios) + Sort cycle
 * - Genre filter strip: 24 TMDB genres + All Genres + left/right scroll arrow buttons
 * - Infinite vertical poster grid with title, IMDb star rating, year, and Movie/Series label
 */
private enum class OpenDiscoverDropdown {
    SORT,
    GENRE,
    YEAR,
    SERVICE,
    COUNTRY,
    RATING,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverScreen(
    uiState: DiscoverUiState,
    items: List<MediaItem>,
    becauseYouWatchedRows: List<CatalogRow> = emptyList(),
    brandLogos: Map<String, String> = emptyMap(),
    loading: Boolean,
    showQuebecFilmsSetting: Boolean = false,
    onFilterChanged: (
        DiscoverMediaFilter,
        DiscoverSortOption,
        Int?,
        Boolean,
        String?,
        DiscoverMoodFilter?,
        DiscoverYearFilter?,
        String?,
        String?,
        Double?,
    ) -> Unit,
    onToggleUnwatchedOnly: (Boolean) -> Unit = {},
    onEnsureLoaded: () -> Unit = {},
    onLoadNextPage: () -> Unit,
    onOpenBrand: (BrandEntity) -> Unit,
    onOpenDetail: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val isTv = LocalIsTvDevice.current
    val scope = rememberCoroutineScope()
    val viewStateStore = LocalBrowseViewStateStore.current
    val navCoordinator = LocalTvBrowseNavCoordinator.current
    val topFilterFocus = remember { FocusRequester() }
    val genreFilterFocus = remember { FocusRequester() }
    var openDropdown by remember { mutableStateOf<OpenDiscoverDropdown?>(null) }

    DisposableEffect(navCoordinator, genreFilterFocus) {
        navCoordinator.firstContentFocusRequester = genreFilterFocus
        onDispose {
            if (navCoordinator.firstContentFocusRequester === genreFilterFocus) {
                navCoordinator.firstContentFocusRequester = null
            }
        }
    }

    val mediaFilter = if (uiState.mediaFilter == DiscoverMediaFilter.NETWORKS_STUDIOS) {
        DiscoverMediaFilter.ALL
    } else {
        uiState.mediaFilter
    }
    val sortOption = uiState.sortOption
    val selectedGenreId = uiState.selectedGenreId
    val quebecOnly = uiState.quebecOnly && showQuebecFilmsSetting
    val selectedProviderId = uiState.selectedProviderId
    val selectedMood = uiState.selectedMood
    val selectedYearFilter = uiState.selectedYearFilter
    val selectedCountryCode = uiState.selectedCountryCode
    val selectedLanguageCode = uiState.selectedLanguageCode
    val selectedMinRating = uiState.selectedMinRating
    val unwatchedOnly = uiState.unwatchedOnly
    val watchedIndex = LocalWatchedIndex.current
    val visibleItems = remember(items, unwatchedOnly, watchedIndex) {
        if (unwatchedOnly) items.filterNot { watchedIndex.isWatched(it) } else items
    }
    val hasActiveFilter = selectedGenreId != null ||
        quebecOnly ||
        selectedProviderId != null ||
        selectedMood != null ||
        selectedYearFilter != null ||
        !selectedCountryCode.isNullOrBlank() ||
        !selectedLanguageCode.isNullOrBlank() ||
        selectedMinRating != null
    val activeBywRow = remember(becauseYouWatchedRows, mediaFilter, hasActiveFilter) {
        if (hasActiveFilter) null
        else becauseYouWatchedRows.firstOrNull { row ->
            row.items.isNotEmpty() && when (mediaFilter) {
                DiscoverMediaFilter.MOVIES -> row.mediaType == MediaType.MOVIE
                DiscoverMediaFilter.TV_SHOWS -> row.mediaType == MediaType.SERIES
                else -> true
            }
        }
    }
    val showQuebecFilmsFilter = showQuebecFilmsSetting &&
        (mediaFilter == DiscoverMediaFilter.MOVIES || mediaFilter == DiscoverMediaFilter.ALL)
    val showQuebecTvFilter = showQuebecFilmsSetting &&
        mediaFilter == DiscoverMediaFilter.TV_SHOWS
    val displayedGenres = remember(mediaFilter) {
        TmdbCatalogProvider.genresForMediaFilter(mediaFilter)
    }

    // Guarantee Discover automatically triggers an initial load if mounted with empty items
    var autoLoadRequestedForKey by remember { mutableStateOf<String?>(null) }
    val filterLoadKey = "${mediaFilter.name}:${sortOption.name}:${selectedGenreId ?: "all"}:$quebecOnly:${selectedProviderId ?: "all"}:${selectedMood?.id ?: "none"}:${selectedYearFilter?.cacheKey ?: "any"}:${selectedCountryCode ?: "any"}:${selectedLanguageCode ?: "any"}:${selectedMinRating ?: "any"}"
    LaunchedEffect(filterLoadKey, items.isEmpty(), loading) {
        if (items.isEmpty() && !loading && autoLoadRequestedForKey != filterLoadKey) {
            autoLoadRequestedForKey = filterLoadKey
            onEnsureLoaded()
        } else if (items.isNotEmpty() && autoLoadRequestedForKey == filterLoadKey) {
            autoLoadRequestedForKey = null
        }
    }

    val pageKey = "tab_${NavTab.DISCOVER.name}"
    val pendingFocusKey = rememberPendingFocusKeyFor(pageKey)
    val axisLock = LocalDesktopScrollAxisLock.current

    fun triggerReload(
        nextFilter: DiscoverMediaFilter = mediaFilter,
        nextSort: DiscoverSortOption = sortOption,
        nextGenre: Int? = selectedGenreId,
        nextQuebec: Boolean = quebecOnly,
        nextProvider: String? = selectedProviderId,
        nextMood: DiscoverMoodFilter? = selectedMood,
        nextYear: DiscoverYearFilter? = selectedYearFilter,
        nextCountry: String? = selectedCountryCode,
        nextLanguage: String? = selectedLanguageCode,
        nextMinRating: Double? = selectedMinRating,
    ) {
        val effectiveQuebec = nextQuebec && showQuebecFilmsSetting &&
            (nextFilter == DiscoverMediaFilter.MOVIES || nextFilter == DiscoverMediaFilter.TV_SHOWS)
        val effectiveGenre = if (effectiveQuebec) null else nextGenre
        val effectiveMood = if (nextMood == DiscoverMoodFilter.UNDER_95_MINS && nextFilter == DiscoverMediaFilter.TV_SHOWS) {
            null
        } else {
            nextMood
        }
        val effectiveSort = if (nextSort == DiscoverSortOption.SHORTEST_RUNTIME && nextFilter == DiscoverMediaFilter.TV_SHOWS) {
            DiscoverSortOption.MOST_POPULAR
        } else {
            nextSort
        }
        onFilterChanged(
            nextFilter,
            effectiveSort,
            effectiveGenre,
            effectiveQuebec,
            nextProvider,
            effectiveMood,
            nextYear,
            nextCountry,
            nextLanguage,
            nextMinRating,
        )
    }

    val genrePillLabel = when {
        quebecOnly && mediaFilter == DiscoverMediaFilter.TV_SHOWS -> strings.discoverQuebecTv
        quebecOnly -> strings.discoverQuebecFilms
        selectedGenreId != null -> displayedGenres.firstOrNull { it.id == selectedGenreId }?.let {
            if (strings.isFrench) it.nameFr else it.nameEn
        } ?: strings.discoverPillGenre
        else -> strings.discoverPillGenre
    }
    val yearPillLabel = when (selectedYearFilter) {
        is DiscoverYearFilter.ExactYear -> selectedYearFilter.year.toString()
        is DiscoverYearFilter.Decade -> "${selectedYearFilter.decadeStart}s"
        is DiscoverYearFilter.Before1970 -> strings.discoverBefore1970
        null -> strings.discoverPillYear
    }
    val servicePillLabel = TmdbCatalogProvider.findBrandById(selectedProviderId)?.name
        ?: TmdbCatalogProvider.streamingServiceById(selectedProviderId)?.name
        ?: strings.discoverPillService
    val countryPillLabel = selectedCountryCode?.let { code ->
        TmdbCatalogProvider.DISCOVER_COUNTRIES.firstOrNull { it.code == code }?.let {
            if (strings.isFrench) it.nameFr else it.nameEn
        }
    } ?: strings.discoverPillCountry
    val ratingPillLabel = when {
        selectedMood == DiscoverMoodFilter.HIDDEN_GEMS -> strings.discoverMoodHiddenGems
        selectedMood == DiscoverMoodFilter.UNDER_95_MINS -> strings.discoverMoodUnder95
        selectedMinRating != null -> "${selectedMinRating.toInt()}+"
        else -> strings.discoverPillRating
    }

    val horizontalPad = dev.couchplay.shared.ui.components.TvSafeSpacing.horizontalMargin(isTv, desktopDefault = 44.dp)
    Box(modifier = modifier.fillMaxSize()) {
        PixelStarsBackground(intensity = 0.08f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = if (isTv) 80.dp else 80.dp),
        ) {
            // Header row: Left title + Right All | Movies | TV Shows & Sort controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = LocalAndromedaAccent.current.primary,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = strings.discoverEyebrow,
                            color = LocalAndromedaAccent.current.primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                        )
                    }
                    Text(
                        text = strings.discoverHeading,
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 30.sp),
                        color = Color.White,
                    )
                    Text(
                        text = strings.discoverSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CouchColors.TextSecondary,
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
                    SegmentedPillRow(
                        options = listOf(
                            DiscoverMediaFilter.ALL to strings.discoverAll,
                            DiscoverMediaFilter.MOVIES to strings.discoverMovies,
                            DiscoverMediaFilter.TV_SHOWS to strings.discoverTvShows,
                        ),
                        selected = mediaFilter,
                        onSelect = { next ->
                            openDropdown = null
                            val preserveQuebec = quebecOnly && showQuebecFilmsSetting &&
                                (next == DiscoverMediaFilter.MOVIES || next == DiscoverMediaFilter.TV_SHOWS)
                            val nextGenre = if (preserveQuebec) {
                                null
                            } else {
                                TmdbCatalogProvider.normalizeGenreIdForMediaFilter(selectedGenreId, next)
                            }
                            triggerReload(
                                nextFilter = next,
                                nextGenre = nextGenre,
                                nextQuebec = preserveQuebec,
                            )
                        },
                        activeItemFocusRequester = topFilterFocus,
                    )
                    val availableSorts = DiscoverSortOption.entries.filter {
                        mediaFilter != DiscoverMediaFilter.TV_SHOWS || it != DiscoverSortOption.SHORTEST_RUNTIME
                    }
                    DiscoverDropdownPill(
                        label = discoverSortLabel(sortOption, strings),
                        active = false,
                        expanded = openDropdown == OpenDiscoverDropdown.SORT,
                        onToggle = {
                            if (isTv) {
                                openDropdown = null
                                val current = availableSorts.indexOf(sortOption).coerceAtLeast(0)
                                triggerReload(nextSort = availableSorts[(current + 1) % availableSorts.size])
                            } else {
                                openDropdown = if (openDropdown == OpenDiscoverDropdown.SORT) null else OpenDiscoverDropdown.SORT
                            }
                        },
                        onDismiss = { openDropdown = null },
                    ) {
                        Column(Modifier.width(214.dp)) {
                            availableSorts.forEach { choice ->
                                DropdownOptionCell(discoverSortLabel(choice, strings), choice == sortOption, onClick = {
                                    openDropdown = null
                                    triggerReload(nextSort = choice)
                                })
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(
                color = Color(0x14FFFFFF),
                modifier = Modifier.padding(horizontal = horizontalPad),
            )
            Spacer(Modifier.height(12.dp))

            // Sleek Dropdown Filter Pill Bar (Genre, Year, Service, Country, Language, Rating + Unwatched Only)
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad)
                    .then(
                        if (isTv) {
                            Modifier.onPreviewKeyEvent { ev ->
                                if (openDropdown == null && ev.key == Key.DirectionUp && ev.type == KeyEventType.KeyDown) {
                                    runCatching { topFilterFocus.requestFocus(); true }
                                        .getOrElse { navCoordinator.focusTopNav() }
                                } else {
                                    false
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // 1. Genre dropdown pill
                DiscoverDropdownPill(
                    label = genrePillLabel,
                    active = selectedGenreId != null || quebecOnly,
                    expanded = openDropdown == OpenDiscoverDropdown.GENRE,
                    triggerModifier = Modifier.focusRequester(genreFilterFocus),
                    onToggle = {
                        openDropdown = if (openDropdown == OpenDiscoverDropdown.GENRE) null else OpenDiscoverDropdown.GENRE
                    },
                    onDismiss = { if (openDropdown == OpenDiscoverDropdown.GENRE) openDropdown = null },
                ) {
                    GenreDropdownContent(
                        genres = displayedGenres,
                        selectedGenreId = selectedGenreId,
                        quebecOnly = quebecOnly,
                        showQuebecFilms = showQuebecFilmsFilter,
                        showQuebecTv = showQuebecTvFilter,
                        mediaFilter = mediaFilter,
                        onSelectAny = {
                            openDropdown = null
                            triggerReload(nextGenre = null, nextQuebec = false)
                        },
                        onSelectQuebec = { targetFilter ->
                            openDropdown = null
                            triggerReload(
                                nextFilter = targetFilter,
                                nextGenre = null,
                                nextQuebec = true,
                                nextCountry = null,
                                nextLanguage = null,
                            )
                        },
                        onSelectGenre = { gid ->
                            openDropdown = null
                            triggerReload(nextGenre = gid, nextQuebec = false)
                        },
                    )
                }

                // 2. Year dropdown pill
                DiscoverDropdownPill(
                    label = yearPillLabel,
                    active = selectedYearFilter != null,
                    expanded = openDropdown == OpenDiscoverDropdown.YEAR,
                    onToggle = {
                        openDropdown = if (openDropdown == OpenDiscoverDropdown.YEAR) null else OpenDiscoverDropdown.YEAR
                    },
                    onDismiss = { if (openDropdown == OpenDiscoverDropdown.YEAR) openDropdown = null },
                ) {
                    YearDropdownContent(
                        selectedYearFilter = selectedYearFilter,
                        onSelect = { nextYear ->
                            openDropdown = null
                            triggerReload(nextYear = nextYear)
                        },
                    )
                }

                // 3. Service dropdown pill (replaces Networks & Studios tab)
                DiscoverDropdownPill(
                    label = servicePillLabel,
                    active = selectedProviderId != null,
                    expanded = openDropdown == OpenDiscoverDropdown.SERVICE,
                    onToggle = {
                        openDropdown = if (openDropdown == OpenDiscoverDropdown.SERVICE) null else OpenDiscoverDropdown.SERVICE
                    },
                    onDismiss = { if (openDropdown == OpenDiscoverDropdown.SERVICE) openDropdown = null },
                ) {
                    ServiceDropdownContent(
                        selectedProviderId = selectedProviderId,
                        onSelect = { provId ->
                            openDropdown = null
                            triggerReload(nextProvider = provId)
                        },
                    )
                }

                // 4. Country dropdown pill
                DiscoverDropdownPill(
                    label = countryPillLabel,
                    active = !selectedCountryCode.isNullOrBlank(),
                    expanded = openDropdown == OpenDiscoverDropdown.COUNTRY,
                    onToggle = {
                        openDropdown = if (openDropdown == OpenDiscoverDropdown.COUNTRY) null else OpenDiscoverDropdown.COUNTRY
                    },
                    onDismiss = { if (openDropdown == OpenDiscoverDropdown.COUNTRY) openDropdown = null },
                ) {
                    CountryDropdownContent(
                        selectedCode = selectedCountryCode,
                        onSelect = { code ->
                            openDropdown = null
                            triggerReload(nextCountry = code, nextQuebec = false)
                        },
                    )
                }

                // 5. Rating dropdown pill (Any, 6+, 7+, 8+, Hidden Gems, Under 95 mins)
                DiscoverDropdownPill(
                    label = ratingPillLabel,
                    active = selectedMinRating != null || selectedMood != null,
                    expanded = openDropdown == OpenDiscoverDropdown.RATING,
                    onToggle = {
                        openDropdown = if (openDropdown == OpenDiscoverDropdown.RATING) null else OpenDiscoverDropdown.RATING
                    },
                    onDismiss = { if (openDropdown == OpenDiscoverDropdown.RATING) openDropdown = null },
                ) {
                    RatingDropdownContent(
                        selectedMinRating = selectedMinRating,
                        selectedMood = selectedMood,
                        showUnder95 = mediaFilter != DiscoverMediaFilter.TV_SHOWS,
                        onSelectRating = { minR ->
                            openDropdown = null
                            triggerReload(nextMinRating = minR, nextMood = null)
                        },
                        onSelectMood = { mood ->
                            openDropdown = null
                            triggerReload(nextMinRating = null, nextMood = mood)
                        },
                    )
                }

                // 7. Unwatched Only toggle pill
                GenreChipButton(
                    label = strings.discoverUnwatchedOnly,
                    selected = unwatchedOnly,
                    onClick = {
                        openDropdown = null
                        onToggleUnwatchedOnly(!unwatchedOnly)
                    },
                )

                // Quick Reset pill when any filter is active
                if (hasActiveFilter || unwatchedOnly) {
                    FocusableSurface(
                        onClick = {
                            openDropdown = null
                            if (unwatchedOnly) onToggleUnwatchedOnly(false)
                            triggerReload(
                                nextGenre = null,
                                nextQuebec = false,
                                nextProvider = null,
                                nextMood = null,
                                nextYear = null,
                                nextCountry = null,
                                nextLanguage = null,
                                nextMinRating = null,
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        containerColor = Color(0x22FFFFFF),
                        focusedContainerColor = Color.White,
                        scaleOnFocus = 1.03f,
                    ) { focused ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                tint = if (focused) CouchColors.BgVoid else Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = strings.discoverResetFilters,
                                color = if (focused) CouchColors.BgVoid else Color.White.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            when {
                loading && visibleItems.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                }
                visibleItems.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(strings.discoverNoResults, color = CouchColors.TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (unwatchedOnly && uiState.hasMore && items.isNotEmpty()) {
                                TvActionButton(
                                    label = strings.loadMoreBtn,
                                    primary = true,
                                    compact = true,
                                    onClick = onLoadNextPage,
                                )
                            } else {
                                TvActionButton(
                                    label = strings.retryBtn,
                                    primary = true,
                                    compact = true,
                                    onClick = {
                                        autoLoadRequestedForKey = null
                                        triggerReload()
                                    },
                                )
                            }
                            if (mediaFilter != DiscoverMediaFilter.ALL ||
                                sortOption != DiscoverSortOption.MOST_POPULAR ||
                                hasActiveFilter ||
                                unwatchedOnly
                            ) {
                                TvActionButton(
                                    label = strings.discoverResetFilters,
                                    compact = true,
                                    onClick = {
                                        autoLoadRequestedForKey = null
                                        if (unwatchedOnly) onToggleUnwatchedOnly(false)
                                        triggerReload(
                                            nextFilter = DiscoverMediaFilter.ALL,
                                            nextSort = DiscoverSortOption.MOST_POPULAR,
                                            nextGenre = null,
                                            nextQuebec = false,
                                            nextProvider = null,
                                            nextMood = null,
                                            nextYear = null,
                                            nextCountry = null,
                                            nextLanguage = null,
                                            nextMinRating = null,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
                else -> {
                    val gridState = rememberPersistentLazyGridState(key = pageKey, itemCount = visibleItems.size)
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
                    LaunchedEffect(filterLoadKey) {
                        val saved = viewStateStore.getScrollPosition(pageKey)
                        if (saved.index == 0 && saved.offset == 0 &&
                            (gridState.firstVisibleItemIndex != 0 || gridState.firstVisibleItemScrollOffset != 0)
                        ) {
                            gridState.scrollToItem(0, 0)
                        }
                    }
                    val gridNav = dev.couchplay.shared.ui.components.rememberTvGridColumnNavigator(gridState)
                    val firstCardGridIndex = if (activeBywRow != null) 1 else 0
                    dev.couchplay.shared.ui.components.ProvideTopLockedTvBringIntoViewSpec(
                        isAtTop = { gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0 },
                    ) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(172.dp),
                        contentPadding = PaddingValues(start = horizontalPad, end = horizontalPad, top = 4.dp, bottom = 44.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
                    ) {
                        if (activeBywRow != null) {
                            item(key = "discover_byw_${activeBywRow.id}", span = { GridItemSpan(maxLineSpan) }, contentType = "byw_shelf") {
                                val bywItems = remember(activeBywRow.items, unwatchedOnly, watchedIndex) {
                                    if (unwatchedOnly) activeBywRow.items.filterNot { watchedIndex.isWatched(it) } else activeBywRow.items
                                }
                                if (bywItems.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text(
                                            text = activeBywRow.title,
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White,
                                        )
                                        val bywListState = rememberLazyListState()
                                        dev.couchplay.shared.ui.components.ProvideTvPivotRowBringIntoViewSpec {
                                        LazyRow(
                                            state = bywListState,
                                            userScrollEnabled = !axisLock.enabled,
                                            contentPadding = PaddingValues(horizontal = horizontalPad),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            modifier = Modifier
                                                .layout { measurable, constraints ->
                                                    val padPx = horizontalPad.roundToPx()
                                                    val fullWidth = (constraints.maxWidth + padPx * 2).coerceAtLeast(0)
                                                    val placeable = measurable.measure(
                                                        constraints.copy(minWidth = fullWidth, maxWidth = fullWidth),
                                                    )
                                                    layout(constraints.maxWidth, placeable.height) {
                                                        placeable.placeRelative(-padPx, 0)
                                                    }
                                                }
                                                .fluidHorizontalWheelScroll(bywListState, axisLock),
                                        ) {
                                            items(
                                                items = bywItems.take(16),
                                                key = { "byw_${it.type}:${it.canonicalKey()}" },
                                                contentType = { "poster_card" },
                                            ) { media ->
                                                VerticalDiscoverPosterCard(
                                                    item = media,
                                                    onClick = { onOpenDetail(media) },
                                                    modifier = Modifier.width(152.dp),
                                                )
                                            }
                                        }
                                        }
                                        HorizontalDivider(color = Color(0x14FFFFFF), modifier = Modifier.padding(top = 6.dp))
                                    }
                                }
                            }
                        }
                        itemsIndexed(
                            items = visibleItems,
                            key = { _, m -> "${m.type}:${m.canonicalKey()}" },
                            contentType = { _, _ -> "poster_card" },
                        ) { index, media ->
                            if (uiState.hasMore && index >= visibleItems.size - 6 && !loading && !uiState.loadingMore) {
                                LaunchedEffect(visibleItems.size, filterLoadKey) { onLoadNextPage() }
                            }
                            val cardKey = "card_${media.type}:${media.canonicalKey()}"
                            val gridIdx = firstCardGridIndex + index
                            val restoreFocus = rememberCardRestoreFocusRequester(pageKey, cardKey, pendingFocusKey)
                            val itemFocus = dev.couchplay.shared.ui.components.rememberTvGridItemFocusRequester(
                                navigator = gridNav,
                                gridIndex = gridIdx,
                                externalRequester = restoreFocus,
                            )
                            VerticalDiscoverPosterCard(
                                item = media,
                                focusRequester = itemFocus,
                                modifier = Modifier.tvGridColumnVerticalNav(
                                    enabled = isTv,
                                    navigator = gridNav,
                                    gridIndex = gridIdx,
                                    firstCardGridIndex = firstCardGridIndex,
                                    cardCount = visibleItems.size,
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
                            item(key = "discover_load_more", span = { GridItemSpan(maxLineSpan) }, contentType = "load_more") {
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

@Composable
internal fun DiscoverDropdownPill(
    label: String,
    active: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onDismiss: () -> Unit,
    triggerModifier: Modifier = Modifier,
    triggerHeight: Dp = 36.dp,
    compact: Boolean = false,
    actionColors: Boolean = false,
    dropdownContent: @Composable () -> Unit,
) {
    var anchorBottom by remember { mutableIntStateOf(0) }
    Box(if (compact) Modifier.onGloballyPositioned { anchorBottom = it.boundsInWindow().bottom.toInt() } else Modifier) {
        FocusableSurface(
            onClick = onToggle,
            modifier = triggerModifier,
            shape = RoundedCornerShape(14.dp),
            containerColor = when {
                actionColors -> dev.couchplay.shared.ui.components.SecondaryActionBackground
                active || expanded -> Color(0xFF393639)
                else -> Color(0xFF252325)
            },
            focusedContainerColor = if (actionColors) dev.couchplay.shared.ui.components.SecondaryActionFocusedBackground else Color(0xFF3E3C3E),
            scaleOnFocus = 1f,
        ) { focused ->
            val fg = if (active || expanded || focused) Color.White else CouchColors.TextSecondary
            val labelFontSize = 12.5.sp
            // Center the chevron on the letters rather than on the font's line box.
            val labelCenterFromBaseline = with(LocalDensity.current) { (labelFontSize * 0.36f).roundToPx() }
            Box(
                modifier = Modifier.height(triggerHeight),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = if (compact) 10.dp else 17.5.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = label,
                        color = fg,
                        fontSize = labelFontSize,
                        fontWeight = if (active || expanded) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier.alignBy { it[FirstBaseline] - labelCenterFromBaseline },
                    )
                    Icon(
                        imageVector = TablerIcons.Outlined.TablerChevronRight,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(15.dp).rotate(if (expanded) -90f else 90f)
                            .alignBy { it.measuredHeight / 2 },
                    )
                }
            }
        }

        if (expanded) {
            val isTv = LocalIsTvDevice.current
            // Android popups have their own window. Keep the TV's 1360dp layout
            // scale from the trigger instead of using the system display density.
            val anchorDensity = LocalDensity.current
            val windowHeight = LocalWindowInfo.current.containerSize.height
            val gap = with(anchorDensity) { (if (compact) 4.dp else 6.dp).roundToPx() }
            val compactMaxHeight = with(anchorDensity) {
                (windowHeight - anchorBottom - gap).toDp().coerceIn(44.dp, 380.dp)
            }
            val panel: @Composable () -> Unit = {
                CompositionLocalProvider(LocalDensity provides if (isTv) anchorDensity else LocalDensity.current) {
                    val menuFocus = remember { FocusRequester() }
                    val shape = RoundedCornerShape(if (compact) 12.dp else 16.dp)
                    Box(
                        modifier = Modifier
                            .then(if (isTv && !compact) Modifier.heightIn(max = 380.dp).focusRequester(menuFocus) else Modifier)
                            .clip(shape)
                            .background(Color(0xFF211E24))
                            .border(1.dp, Color(0x28FFFFFF), shape)
                            .padding(if (compact) 4.dp else if (isTv) 8.dp else 10.dp),
                    ) {
                        if (compact) {
                            Column(Modifier.width(IntrinsicSize.Max).heightIn(max = compactMaxHeight - 8.dp)
                                .verticalScroll(rememberScrollState())) {
                                dropdownContent()
                            }
                        } else {
                            dropdownContent()
                        }
                    }
                    LaunchedEffect(isTv, compact) {
                        if (isTv && !compact) menuFocus.requestFocus()
                    }
                }
            }
            if (compact) {
                val below = remember(gap) {
                    object : PopupPositionProvider {
                        override fun calculatePosition(
                            anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection,
                            popupContentSize: IntSize,
                        ): IntOffset {
                            val x = if (layoutDirection == LayoutDirection.Ltr) anchorBounds.left
                                else anchorBounds.right - popupContentSize.width
                            return IntOffset(
                                x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
                                anchorBounds.bottom + gap,
                            )
                        }
                    }
                }
                Popup(
                    popupPositionProvider = below,
                    onDismissRequest = onDismiss,
                    properties = PopupProperties(focusable = true, clippingEnabled = false),
                    content = panel,
                )
            } else {
                Popup(
                    alignment = Alignment.TopStart,
                    offset = IntOffset(0, with(anchorDensity) { triggerHeight.roundToPx() } + gap),
                    onDismissRequest = onDismiss,
                    properties = PopupProperties(focusable = true),
                    content = panel,
                )
            }
        }
    }
}

@Composable
internal fun DropdownOptionCell(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showSelectionIcon: Boolean = true,
    compact: Boolean = false,
) {
    val isTv = LocalIsTvDevice.current
    FocusableSurface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        containerColor = if (selected) Color(0xFF393639) else Color.Transparent,
        focusedContainerColor = Color(0xFF3E3C3E),
        scaleOnFocus = 1f,
    ) { _ ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact || isTv) 8.dp else 10.dp,
                    vertical = if (compact) 5.dp else if (isTv) 6.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = label,
                    color = if (selected) Color.White else Color.White.copy(alpha = 0.82f),
                    fontSize = if (isTv) 12.sp else 13.sp,
                    lineHeight = if (isTv) 16.sp else androidx.compose.ui.unit.TextUnit.Unspecified,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected && showSelectionIcon) {
                Icon(
                    imageVector = TablerIcons.Outlined.TablerCheck,
                    contentDescription = null,
                    tint = CouchColors.TextPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun GenreDropdownContent(
    genres: List<dev.couchplay.shared.data.sources.TmdbGenreChip>,
    selectedGenreId: Int?,
    quebecOnly: Boolean,
    showQuebecFilms: Boolean,
    showQuebecTv: Boolean,
    mediaFilter: DiscoverMediaFilter,
    onSelectAny: () -> Unit,
    onSelectQuebec: (DiscoverMediaFilter) -> Unit,
    onSelectGenre: (Int) -> Unit,
) {
    val strings = LocalAppStrings.current
    val columns = 3
    val entries = buildList<Triple<String, Boolean, () -> Unit>> {
        add(Triple(strings.discoverAnyGenre, selectedGenreId == null && !quebecOnly, onSelectAny))
        if (showQuebecFilms) {
            add(Triple(strings.discoverQuebecFilms, quebecOnly && mediaFilter == DiscoverMediaFilter.MOVIES) {
                onSelectQuebec(DiscoverMediaFilter.MOVIES)
            })
        }
        if (showQuebecTv) {
            add(Triple(strings.discoverQuebecTv, quebecOnly && mediaFilter == DiscoverMediaFilter.TV_SHOWS) {
                onSelectQuebec(DiscoverMediaFilter.TV_SHOWS)
            })
        }
        genres.forEach { g ->
            add(Triple(if (strings.isFrench) g.nameFr else g.nameEn, !quebecOnly && selectedGenreId == g.id) {
                onSelectGenre(g.id)
            })
        }
    }
    Column(
        modifier = Modifier
            .width(462.dp)
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        entries.chunked(columns).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { (lbl, sel, act) ->
                    DropdownOptionCell(
                        label = lbl,
                        selected = sel,
                        onClick = act,
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun YearDropdownContent(
    selectedYearFilter: DiscoverYearFilter?,
    onSelect: (DiscoverYearFilter?) -> Unit,
) {
    val strings = LocalAppStrings.current
    val decades = listOf(2020, 2010, 2000, 1990, 1980, 1970)
    var activeDecade by remember(selectedYearFilter) {
        val init = when (selectedYearFilter) {
            is DiscoverYearFilter.Decade -> selectedYearFilter.decadeStart
            is DiscoverYearFilter.ExactYear -> ((selectedYearFilter.year / 10) * 10).coerceIn(1970, 2020)
            else -> 2020
        }
        mutableStateOf(init)
    }
    val yearsInDecade = remember(activeDecade) {
        val maxYear = if (activeDecade == 2020) 2026 else activeDecade + 9
        (maxYear downTo activeDecade).toList()
    }

    Column(
        modifier = Modifier.width(330.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Decade tabs across the top
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            decades.forEach { dec ->
                val isTab = activeDecade == dec
                FocusableSurface(
                    onClick = { activeDecade = dec },
                    shape = RoundedCornerShape(8.dp),
                    containerColor = if (isTab) Color(0x28FFFFFF) else Color.Transparent,
                    focusedContainerColor = Color(0x38FFFFFF),
                ) { _ ->
                    Text(
                        text = "${dec}s",
                        color = if (isTab) Color.White else CouchColors.TextMuted,
                        fontSize = 12.sp,
                        fontWeight = if (isTab) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                }
            }
        }

        HorizontalDivider(color = Color(0x18FFFFFF))

        // "All 2020s" button
        DropdownOptionCell(
            label = "${strings.discoverAllDecadePrefix} ${activeDecade}s",
            selected = selectedYearFilter == DiscoverYearFilter.Decade(activeDecade),
            onClick = { onSelect(DiscoverYearFilter.Decade(activeDecade)) },
        )

        // 3-column year grid
        yearsInDecade.chunked(3).forEach { rowYears ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                rowYears.forEach { yr ->
                    DropdownOptionCell(
                        label = yr.toString(),
                        selected = selectedYearFilter == DiscoverYearFilter.ExactYear(yr),
                        onClick = { onSelect(DiscoverYearFilter.ExactYear(yr)) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(3 - rowYears.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        HorizontalDivider(color = Color(0x18FFFFFF))

        // Bottom row: Before 1970 + Any year
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DropdownOptionCell(
                label = strings.discoverBefore1970,
                selected = selectedYearFilter == DiscoverYearFilter.Before1970,
                onClick = { onSelect(DiscoverYearFilter.Before1970) },
                modifier = Modifier.weight(1f),
            )
            DropdownOptionCell(
                label = strings.discoverAnyYear,
                selected = selectedYearFilter == null,
                onClick = { onSelect(null) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ServiceDropdownContent(
    selectedProviderId: String?,
    onSelect: (String?) -> Unit,
) {
    val strings = LocalAppStrings.current
    val networks = remember {
        TmdbCatalogProvider.STREAMING_NETWORKS.filter { BrandLogoAssets.drawableFor(it.id) != null }
    }
    val studios = remember {
        TmdbCatalogProvider.FILM_STUDIOS.filter { BrandLogoAssets.drawableFor(it.id) != null }
    }
    Column(
        modifier = Modifier
            .width(600.dp)
            .heightIn(max = 460.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        DropdownOptionCell(
            label = strings.discoverAnyService,
            selected = selectedProviderId == null,
            onClick = { onSelect(null) },
        )

        if (networks.isNotEmpty()) {
            Text(
                text = strings.discoverStreamingNetworks.uppercase(),
                color = CouchColors.TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.9.sp,
                modifier = Modifier.padding(start = 10.dp, top = 6.dp, bottom = 2.dp),
            )
            ServiceOptions(networks, selectedProviderId, onSelect)
        }

        if (studios.isNotEmpty()) {
            HorizontalDivider(color = Color(0x18FFFFFF), modifier = Modifier.padding(vertical = 6.dp))
            Text(
                text = strings.discoverFilmStudios.uppercase(),
                color = CouchColors.TextMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.9.sp,
                modifier = Modifier.padding(start = 10.dp, bottom = 2.dp),
            )
            ServiceOptions(studios, selectedProviderId, onSelect)
        }
    }
}

@Composable
private fun ServiceOptions(
    brands: List<BrandEntity>,
    selectedProviderId: String?,
    onSelect: (String?) -> Unit,
) {
    val columns = 6
    brands.chunked(columns).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            row.forEach { brand ->
                val selected = selectedProviderId == brand.id
                FocusableSurface(
                    onClick = { onSelect(brand.id) },
                    modifier = Modifier.weight(1f).height(56.dp).semantics { this.selected = selected },
                    shape = RoundedCornerShape(9.dp),
                    containerColor = if (selected) Color(0xFF49454A) else Color(0xFF171619),
                    focusedContainerColor = Color(0xFF393639),
                    scaleOnFocus = 1f,
                ) {
                    val logo = imageResource(checkNotNull(BrandLogoAssets.drawableFor(brand.id)))
                    val density = LocalDensity.current
                    val scaled = remember(logo, density) {
                        with(density) { serviceLogoBitmap(logo, 80.dp.roundToPx(), 39.dp.roundToPx()) }
                    }
                    Image(
                        bitmap = scaled,
                        contentDescription = brand.name,
                        contentScale = ContentScale.Fit,
                        filterQuality = FilterQuality.Medium,
                        modifier = Modifier.size(80.dp, 39.dp),
                    )
                }
            }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun CountryDropdownContent(
    selectedCode: String?,
    onSelect: (String?) -> Unit,
) {
    val strings = LocalAppStrings.current
    val columns = 3
    val entries = buildList<Pair<String?, String>> {
        add(null to strings.discoverAnyCountry)
        TmdbCatalogProvider.DISCOVER_COUNTRIES.forEach { c ->
            add(c.code to (if (strings.isFrench) c.nameFr else c.nameEn))
        }
    }
    Column(
        modifier = Modifier
            .width(462.dp)
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        entries.chunked(columns).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { (code, lbl) ->
                    DropdownOptionCell(
                        label = lbl,
                        selected = selectedCode == code,
                        onClick = { onSelect(code) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun RatingDropdownContent(
    selectedMinRating: Double?,
    selectedMood: DiscoverMoodFilter?,
    showUnder95: Boolean,
    onSelectRating: (Double?) -> Unit,
    onSelectMood: (DiscoverMoodFilter?) -> Unit,
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier.width(196.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        DropdownOptionCell(
            label = strings.discoverAnyRating,
            selected = selectedMinRating == null && selectedMood == null,
            onClick = { onSelectRating(null) },
        )
        listOf(6.0 to "6+", 7.0 to "7+", 8.0 to "8+").forEach { (r, lbl) ->
            DropdownOptionCell(
                label = lbl,
                selected = selectedMood == null && selectedMinRating == r,
                onClick = { onSelectRating(r) },
            )
        }
        HorizontalDivider(color = Color(0x18FFFFFF), modifier = Modifier.padding(vertical = 4.dp))
        DropdownOptionCell(
            label = strings.discoverMoodHiddenGems,
            selected = selectedMood == DiscoverMoodFilter.HIDDEN_GEMS,
            onClick = { onSelectMood(DiscoverMoodFilter.HIDDEN_GEMS) },
        )
        if (showUnder95) {
            DropdownOptionCell(
                label = strings.discoverMoodUnder95,
                selected = selectedMood == DiscoverMoodFilter.UNDER_95_MINS,
                onClick = { onSelectMood(DiscoverMoodFilter.UNDER_95_MINS) },
            )
        }
    }
}

@Composable
fun BrandLogoCard(
    brand: BrandEntity,
    logoUrl: String?,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
) {
    FocusableSurface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(112.dp)
            .semantics { contentDescription = brand.name }
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
        shape = RoundedCornerShape(16.dp),
        containerColor = CouchColors.SurfaceDark,
        focusedContainerColor = CouchColors.SurfaceElevated,
        scaleOnFocus = 1.04f,
        recomposeContentOnFocus = false,
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            BrandLogoImage(
                brand = brand,
                remoteLogoUrl = logoUrl,
                maxWidth = 164.dp,
                maxHeight = 56.dp,
            )
        }
    }
}

@Composable
fun VerticalDiscoverPosterCard(
    item: MediaItem,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier,
    showRankBadge: Boolean = true,
    upcomingTheatricalInfo: dev.couchplay.shared.data.sources.TheatricalMovieHomeReleaseInfo? = null,
) {
    val isTv = LocalIsTvDevice.current
    val strings = LocalAppStrings.current
    val quickActions = LocalCardQuickActions.current
    val effectiveFocusRequester = focusRequester ?: if (isTv && quickActions != null) remember(item.id) { FocusRequester() } else null
    val watchStatus = dev.couchplay.shared.ui.components.LocalWatchStatus.current?.status(item)
    val isWatched = watchStatus == dev.couchplay.shared.model.WatchStatus.COMPLETED ||
        watchStatus == null && LocalWatchedIndex.current.isWatched(item)
    var posterFailed by remember(item.id, item.posterUrl) { mutableStateOf(false) }
    var backdropFailed by remember(item.id, item.backdropUrl) { mutableStateOf(false) }
    val art = when {
        !posterFailed && !item.posterUrl.isNullOrBlank() -> item.posterUrl
        !backdropFailed && !item.backdropUrl.isNullOrBlank() -> item.backdropUrl
        else -> null
    }
    val cardFocusedState = remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f),
        ) {
            FocusableSurface(
                onClick = onClick,
                onLongClick = if (isTv && quickActions != null) {
                    {
                        quickActions.open(
                            item = item,
                            returnFocusRequester = effectiveFocusRequester,
                            onRemoveFromCurrentlyWatching = null,
                        )
                    }
                } else {
                    null
                },
                onSecondaryClick = if (!isTv && quickActions != null && !item.isLiveEvent) {
                    { anchorPx ->
                        quickActions.open(
                            item = item,
                            returnFocusRequester = null,
                            onRemoveFromCurrentlyWatching = null,
                            anchorPositionPx = anchorPx,
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (effectiveFocusRequester != null) Modifier.focusRequester(effectiveFocusRequester) else Modifier),
                shape = RoundedCornerShape(12.dp),
                containerColor = CouchColors.SurfaceDark,
                focusedContainerColor = CouchColors.SurfaceElevated,
                scaleOnFocus = 1.045f,
                recomposeContentOnFocus = false,
                onFocusedChange = { cardFocusedState.value = it },
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (art != null) {
                        ResilientCardImage(
                            url = art,
                            contentDescription = item.title,
                            tvWidthPx = 340,
                            tvHeightPx = 510,
                            contentScale = ContentScale.Crop,
                            onFinalError = {
                                if (!posterFailed && art == item.posterUrl) {
                                    posterFailed = true
                                } else {
                                    backdropFailed = true
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(CouchColors.SurfaceElevated)
                                .padding(12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = CouchColors.TextPrimary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    // Top-left badge: #1..#N playlist rank for Favorites (hidden in Custom Lists), or deep matte NEW SEASON / UNRELEASED / IN THEATERS / CAM tag
                    val isUpcomingTheatrical = upcomingTheatricalInfo?.isTheatricalOnly == true
                    val isCamOnly = !isUpcomingTheatrical &&
                        dev.couchplay.shared.ui.components.LocalCamOnlyKeys.current.isCamOnlyItem(item)
                    when {
                        showRankBadge && item.playlistRank != null -> {
                            AndromedaTag(
                                text = "#${item.playlistRank}",
                                tone = AndromedaTagTone.MAGENTA,
                                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                                mark = AndromedaTagMark.CROWN,
                                compact = true,
                                tilted = true,
                            )
                            if (isCamOnly) {
                                AndromedaTag(
                                    text = "CAM",
                                    tone = AndromedaTagTone.TANGERINE,
                                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                                    mark = AndromedaTagMark.CLAPPER,
                                    compact = true,
                                    tilted = true,
                                )
                            }
                        }
                        isUpcomingTheatrical -> {
                            AndromedaTag(
                                text = if (strings.isFrench) "AU CINÉMA" else "IN THEATERS",
                                tone = AndromedaTagTone.COBALT,
                                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                                mark = AndromedaTagMark.CLAPPER,
                                compact = true,
                                tilted = false,
                            )
                        }
                        item.isNewSeason || item.isNewEpisode -> {
                            AndromedaTag(
                                text = if (item.isNewEpisode) strings.badgeNewEpisode else strings.badgeNewSeason,
                                tone = if (item.isNewEpisode) AndromedaTagTone.TEAL else AndromedaTagTone.AMBER,
                                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                                mark = AndromedaTagMark.CLAPPER,
                                compact = true,
                                tilted = true,
                            )
                        }
                        item.isUnreleased -> {
                            AndromedaTag(
                                text = strings.badgeUnreleased,
                                tone = AndromedaTagTone.INDIGO,
                                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                                mark = AndromedaTagMark.HOURGLASS,
                                compact = true,
                                tilted = true,
                            )
                        }
                        isCamOnly -> {
                            AndromedaTag(
                                text = "CAM",
                                tone = AndromedaTagTone.TANGERINE,
                                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                                mark = AndromedaTagMark.CLAPPER,
                                compact = true,
                                tilted = true,
                            )
                        }
                    }
                    if (isWatched && !item.isUnreleased) {
                        WatchedCheckBadge(Modifier.align(Alignment.TopEnd).padding(8.dp))
                    } else if (!item.isUnreleased && !item.isNewEpisode && !item.isNewSeason) {
                        dev.couchplay.shared.ui.components.DynamicWatchBadge(watchStatus, Modifier.align(Alignment.TopEnd).padding(8.dp))
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            DiscoverPosterTitleText(
                title = item.title,
                focusedState = cardFocusedState,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                val typeLabel = if (item.type == MediaType.SERIES) strings.mediaTypeTvShow else strings.mediaTypeMovie
                if (upcomingTheatricalInfo?.isTheatricalOnly == true) {
                    val homeDate = upcomingTheatricalInfo.nextHomeReleaseDate
                    val shortDt = remember(homeDate, strings.isFrench) {
                        homeDate?.let {
                            dev.couchplay.shared.data.sources.DiscoveryFeedProvider.formatShortDate(it, strings.isFrench)
                        }
                    }
                    val releaseLabel = when {
                        shortDt != null && upcomingTheatricalInfo.nextHomeReleaseKind == dev.couchplay.shared.data.sources.HomeReleaseKind.STREAMING ->
                            "Streaming · $shortDt"
                        shortDt != null && upcomingTheatricalInfo.nextHomeReleaseKind == dev.couchplay.shared.data.sources.HomeReleaseKind.DVD ->
                            "DVD · $shortDt"
                        else -> strings.comingSoonLabel
                    }
                    Text(
                        text = releaseLabel,
                        color = Color(0xFF93C5FD),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text("·", color = CouchColors.TextMuted, fontSize = 11.sp)
                    Text(
                        text = typeLabel,
                        color = CouchColors.TextMuted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (item.isUnreleased || item.isNewSeason || item.isNewEpisode) {
                    val shortDt = remember(item.releaseDate, strings.isFrench) {
                        item.releaseDate?.let {
                            dev.couchplay.shared.data.sources.DiscoveryFeedProvider.formatShortDate(it, strings.isFrench)
                        }
                    }
                    Text(
                        text = if (shortDt != null) "${strings.outOnPrefix} $shortDt" else strings.comingSoonLabel,
                        color = if (item.isNewEpisode) Color(0xFF67E8F9) else CouchColors.AccentStarlight.copy(alpha = 0.92f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                    Text("·", color = CouchColors.TextMuted, fontSize = 11.sp)
                    Text(
                        text = typeLabel,
                        color = CouchColors.TextMuted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    val resolvedRating = dev.couchplay.shared.ui.components.LocalResolvedRatings.current
                        .ratingsFor(item)?.let { it.imdbScore ?: it.tmdbScore } ?: item.rating
                    resolvedRating?.takeIf { it > 0.0 }?.let { r ->
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = CouchColors.AccentStarlight,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = formatOneDecimal(r),
                            color = CouchColors.TextPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text("/", color = CouchColors.TextMuted, fontSize = 11.sp)
                    }
                    item.year?.let { y ->
                        Text(y.toString(), color = CouchColors.TextMuted, fontSize = 11.5.sp)
                        Text("/", color = CouchColors.TextMuted, fontSize = 11.sp)
                    }
                    Text(
                        text = typeLabel,
                        color = CouchColors.TextMuted,
                        fontSize = 11.5.sp,
                    )
                }
            }
        }
    }
}

/**
 * Isolated 1-node title leaf so D-pad focus changes only recompose the card's title text
 * instead of recomposing [VerticalDiscoverPosterCard], its image painter, and badges.
 */
@Composable
private fun DiscoverPosterTitleText(
    title: String,
    focusedState: State<Boolean>,
) {
    val focused = focusedState.value
    Text(
        text = title,
        color = if (focused) CouchColors.FocusWhite else Color.White.copy(alpha = 0.90f),
        fontSize = 13.sp,
        fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun GenreChipButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FocusableSurface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        containerColor = if (selected) Color(0xFF393639) else Color(0xFF252325),
        focusedContainerColor = Color(0xFF3E3C3E),

        scaleOnFocus = 1f,
    ) { focused ->
        Text(
            text = label,
            color = if (selected || focused) Color.White else CouchColors.TextSecondary,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun GenreScrollArrow(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    FocusableSurface(
        onClick = onClick,
        modifier = Modifier.size(28.dp),
        shape = CircleShape,
        containerColor = CouchColors.SurfaceDark,
        focusedContainerColor = Color.White,
        contentAlignment = Alignment.Center,
    ) { focused ->
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (focused) CouchColors.BgVoid else Color.White,
            modifier = Modifier.size(16.dp),
        )
    }
}
