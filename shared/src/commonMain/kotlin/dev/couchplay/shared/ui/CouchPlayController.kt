package dev.couchplay.shared.ui

import dev.couchplay.shared.data.cloud.AdminFeedbackToastState
import dev.couchplay.shared.data.cloud.AdminUiState
import dev.couchplay.shared.data.cloud.AiSearchBannerState
import dev.couchplay.shared.data.cloud.CloudAccountClient
import dev.couchplay.shared.data.cloud.CloudProfileSnapshot
import dev.couchplay.shared.data.cloud.CloudSimklSecrets
import dev.couchplay.shared.data.cloud.FeedbackReportDto
import dev.couchplay.shared.data.cloud.SeriesGraphShowRatings
import dev.couchplay.shared.data.cloud.SportsAddonDto
import dev.couchplay.shared.data.cloud.SubmitFeedbackResult
import dev.couchplay.shared.data.simkl.SimklAuthUiState
import dev.couchplay.shared.data.simkl.SimklCandidate
import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.data.simkl.SimklLibraryBundle
import dev.couchplay.shared.data.simkl.SimklManager
import dev.couchplay.shared.data.simkl.SimklMarkResult
import dev.couchplay.shared.data.simkl.SimklMarkStatus
import dev.couchplay.shared.data.simkl.SimklPlanToWatch
import dev.couchplay.shared.data.simkl.SimklRecommendations
import dev.couchplay.shared.data.simkl.SimklReleaseNotification
import dev.couchplay.shared.data.simkl.SimklSyncStatus
import dev.couchplay.shared.data.simkl.SimklUserStats
import dev.couchplay.shared.data.simkl.SimklWatchingShow
import dev.couchplay.shared.data.sources.AniListProvider
import dev.couchplay.shared.data.sources.AvailableLanguagesInfo
import dev.couchplay.shared.data.sources.BrandEntity
import dev.couchplay.shared.data.sources.BrandMediaFilter
import dev.couchplay.shared.data.sources.DiscoverMediaFilter
import dev.couchplay.shared.data.sources.DiscoverSortOption
import dev.couchplay.shared.data.sources.EspnSportsDirectory
import dev.couchplay.shared.data.sources.EspnTeam
import dev.couchplay.shared.data.sources.HybridSearchHeuristics
import dev.couchplay.shared.data.sources.JellyfinProvider
import dev.couchplay.shared.data.sources.LiveSportsProvider
import dev.couchplay.shared.data.sources.SourceManager
import dev.couchplay.shared.data.sources.StreamMetadataParser
import dev.couchplay.shared.data.sources.StremioAddonProvider
import dev.couchplay.shared.data.sources.TmdbCatalogProvider
import dev.couchplay.shared.data.sources.TorBoxProvider
import dev.couchplay.shared.data.storage.LocalProfileStore
import dev.couchplay.shared.data.storage.SyncRepository
import dev.couchplay.shared.data.update.AppUpdateClient
import dev.couchplay.shared.data.update.AppUpdateUiState
import dev.couchplay.shared.data.update.ManifestFetchResult
import dev.couchplay.shared.data.update.NoOpPlatformAppUpdater
import dev.couchplay.shared.data.update.PlatformAppUpdater
import dev.couchplay.shared.data.update.UpdateEvaluation
import dev.couchplay.shared.data.update.UpdateInstallOutcome
import dev.couchplay.shared.data.update.UpdateInstallPhase
import dev.couchplay.shared.model.CatalogRow
import dev.couchplay.shared.model.ContentCategory
import dev.couchplay.shared.model.Episode
import dev.couchplay.shared.model.EpisodeKey
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaSourceConfig
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.PlayerSettings
import dev.couchplay.shared.model.ProfileAvatarCatalog
import dev.couchplay.shared.model.ProfileDataState
import dev.couchplay.shared.model.ShowProgressResolver
import dev.couchplay.shared.model.ShowWatchedHistory
import dev.couchplay.shared.model.SourceType
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.SubtitleLanguageFilter
import dev.couchplay.shared.model.SubtitleTrackOption
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.model.UserProfile
import dev.couchplay.shared.model.WatchProgress
import dev.couchplay.shared.model.WatchedIndex
import dev.couchplay.shared.model.WatchedTitleRecord
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import dev.couchplay.shared.platform.InMemoryFileStore
import dev.couchplay.shared.platform.KeyValueSecretStore
import dev.couchplay.shared.platform.TextFileStore
import dev.couchplay.shared.platform.currentTimeMillis
import dev.couchplay.shared.platform.platformDeviceLabel
import dev.couchplay.shared.platform.platformFeedbackKey
import dev.couchplay.shared.platform.randomShortId
import dev.couchplay.shared.platform.showNativeDesktopNotification
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class NavTab {
    HOME,
    DISCOVER,
    MOVIES,
    SHOWS,
    ANIME,
    DOCUMENTARY,
    LIVE_SPORTS,
    SIMKL,
    SEARCH,
    SETTINGS,
}

enum class OnboardingMode {
    NEW_VIEWER,
    RETURNING_VIEWER,
    ADMIN_LOGIN,
}

data class OnboardingUiState(
    val active: Boolean = false,
    val mode: OnboardingMode = OnboardingMode.NEW_VIEWER,
    val step: Int = STEP_ACCESS,
    val isFirstLaunch: Boolean = false,
    val loggedOut: Boolean = false,
    val verifying: Boolean = false,
    val errorMessage: String = "",
    val requestSheetOpen: Boolean = false,
    val requestSubmitting: Boolean = false,
    val requestErrorMessage: String = "",
    val requestSuccessMessage: String = "",
    val activatedProfileName: String = "",
    val activatedAvatarId: String? = null,
    val needsAvatarSelection: Boolean = false,
    val isAdminSetup: Boolean = false,
    val adminRestoredProfile: Boolean = false,
    val streamingActivated: Boolean = false,
    val isReturningRestore: Boolean = false,
    val restoredSimklConnected: Boolean = false,
    val restoredSimklUsername: String = "",
    val restoredProgressCount: Int = 0,
) {
    companion object {
        const val STEP_ACCESS = 1
        const val STEP_AVATAR = 2
        const val STEP_PREFERENCES = 3
        const val STEP_SIMKL = 4
    }
}

enum class PlaybackLaunchStage {
    FINDING_STREAMS,
    SELECTING_QUALITY,
    BUFFERING_VIDEO,
    ERROR,
}

data class PlaybackLaunchState(
    val requestId: Long,
    val item: MediaItem,
    val title: String,
    val backdropUrl: String?,
    val season: Int = 0,
    val episode: Int = 0,
    val episodeTitle: String = "",
    val stage: PlaybackLaunchStage = PlaybackLaunchStage.FINDING_STREAMS,
    val qualityLabel: String? = null,
    val errorMessage: String? = null,
    val isErrorNoStreams: Boolean = false,
    val canRetry: Boolean = true,
) {
    val episodeSubtitle: String?
        get() = if (season > 0 && episode > 0) {
            buildString {
                append("S$season · E${episode.toString().padStart(2, '0')}")
                if (episodeTitle.isNotBlank()) append(" · $episodeTitle")
            }
        } else {
            null
        }
}

enum class LibraryStatusFilter {
    WATCHLIST,
    WATCHED,
    FAVORITES,
    UPCOMING,
}

enum class LibraryTypeFilter {
    MOVIES,
    TV_SHOWS,
    ANIME,
    DOCUMENTARIES,
}

enum class LibrarySortMode {
    DEFAULT,
    RATING,
    NEWEST,
    TITLE_AZ,
}

data class LibraryUiState(
    val statusFilter: LibraryStatusFilter = LibraryStatusFilter.WATCHLIST,
    val typeFilter: LibraryTypeFilter = LibraryTypeFilter.MOVIES,
    val searchText: String = "",
    val sortMode: LibrarySortMode = LibrarySortMode.DEFAULT,
    val userSelectedStatus: Boolean = false,
    val userSelectedType: Boolean = false,
)

data class DiscoverUiState(
    val mediaFilter: DiscoverMediaFilter = DiscoverMediaFilter.ALL,
    val sortOption: DiscoverSortOption = DiscoverSortOption.MOST_POPULAR,
    val selectedGenreId: Int? = null,
    val quebecOnly: Boolean = false,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = true,
)

enum class CategoryGridSource {
    TMDB_ROW,
    TMDB_DOCUMENTARY,
    ANILIST_ROW,
    HOME_CATALOG_ROW,
    FIXED_LIST,
}

data class CategoryGridSpec(
    val id: String,
    val title: String,
    val eyebrow: String = "",
    val subtitle: String? = null,
    val source: CategoryGridSource,
    val rowId: String,
    val mediaType: MediaType = MediaType.MOVIE,
    val sourceId: String = "",
    val supportsPagination: Boolean = true,
    val supportsSorting: Boolean = true,
    val defaultSort: DiscoverSortOption = DiscoverSortOption.MOST_POPULAR,
    val initialItems: List<MediaItem> = emptyList(),
)

data class CategoryGridUiState(
    val spec: CategoryGridSpec? = null,
    val sortOption: DiscoverSortOption = DiscoverSortOption.MOST_POPULAR,
    val userSelectedSort: Boolean = false,
    val items: List<MediaItem> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val currentPage: Int = 1,
)

data class BrandCatalogUiState(
    val brand: BrandEntity? = null,
    val mediaFilter: BrandMediaFilter = BrandMediaFilter.ALL,
    val sortOption: DiscoverSortOption = DiscoverSortOption.MOST_POPULAR,
    val items: List<MediaItem> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val currentPage: Int = 1,
)

sealed interface AppDestination {
    data object Browse : AppDestination
    data class CategoryGrid(val spec: CategoryGridSpec) : AppDestination
    data class BrandCatalog(val brand: BrandEntity) : AppDestination
    data class Detail(val item: MediaItem) : AppDestination
    data class EpisodeRatings(val detail: MediaDetail) : AppDestination
    data class Trailer(
        val item: MediaItem,
        val youtubeId: String,
        val title: String,
        val returnToDetail: Boolean,
    ) : AppDestination
    data class Player(
        val item: MediaItem,
        val detail: MediaDetail?,
        val stream: StreamSource,
        val allStreams: List<StreamSource>,
        val externalSubtitles: List<SubtitleTrackOption>,
        val season: Int,
        val episode: Int,
        val episodeTitle: String,
        val startPositionMs: Long,
    ) : AppDestination
}

class CouchPlayController(
    stateFileStore: TextFileStore,
    val secretStore: KeyValueSecretStore,
    simklCacheStore: TextFileStore,
    espnTeamsCacheStore: TextFileStore = InMemoryFileStore(),
    private val deviceMaxVideoQuality: String? = null,
    private val deviceSupportsDolbyVision: Boolean = true,
    private val platformUpdater: PlatformAppUpdater = NoOpPlatformAppUpdater,
    private val updateClient: AppUpdateClient = AppUpdateClient(),
    private val autoCheckUpdatesOnStartup: Boolean = true,
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store: SyncRepository = LocalProfileStore(stateFileStore, secretStore)
    private val sourceManager = SourceManager(secretStore)
    val cloudClient = CloudAccountClient()
    val tmdbCatalog = TmdbCatalogProvider(cloudClient = cloudClient)
    val aniListProvider = AniListProvider()
    val liveSportsProvider = LiveSportsProvider()
    val espnSportsDirectory = EspnSportsDirectory(espnTeamsCacheStore)
    val simklManager = SimklManager(store, secretStore, simklCacheStore)

    val activeProfileState: StateFlow<ProfileDataState> = store.activeProfileState
    val allProfiles: StateFlow<List<UserProfile>> = store.allProfiles
    val cloudBaseUrl: StateFlow<String> = store.cloudBaseUrl
    val simklAuthUi: StateFlow<SimklAuthUiState> = simklManager.authUi
    val simklWatchingShows: StateFlow<List<SimklWatchingShow>> = simklManager.watchingShows
    val simklPlanToWatch: StateFlow<SimklPlanToWatch> = simklManager.planToWatch
    val simklReleaseNotifications: StateFlow<List<SimklReleaseNotification>> = simklManager.releaseNotifications
    val readNotificationIds: StateFlow<Set<String>> = simklManager.readNotificationIds
    val simklCompletedIndex: StateFlow<WatchedIndex> = simklManager.completedWatchedIndex
    val simklUserStats: StateFlow<SimklUserStats> = simklManager.userStats
    val simklLibraryBundle: StateFlow<SimklLibraryBundle> = simklManager.libraryBundle
    val simklRecommendations: StateFlow<SimklRecommendations> = simklManager.recommendations
    val simklSyncStatus: StateFlow<SimklSyncStatus> = simklManager.syncStatus
    val simklSyncErrorMessage: StateFlow<String?> = simklManager.syncErrorMessage

    val browseViewState = BrowseViewStateStore()

    private val _heroSlides = MutableStateFlow<List<MediaItem>>(emptyList())
    val heroSlides: StateFlow<List<MediaItem>> = _heroSlides.asStateFlow()

    private val _categoryRows = MutableStateFlow<List<CatalogRow>>(emptyList())
    val categoryRows: StateFlow<List<CatalogRow>> = _categoryRows.asStateFlow()

    private val _categoryRowsByCategory = MutableStateFlow<Map<ContentCategory, List<CatalogRow>>>(emptyMap())
    val categoryRowsByCategory: StateFlow<Map<ContentCategory, List<CatalogRow>>> = _categoryRowsByCategory.asStateFlow()

    private val _categoryLoading = MutableStateFlow(false)
    val categoryLoading: StateFlow<Boolean> = _categoryLoading.asStateFlow()

    private val _discoverUiState = MutableStateFlow(DiscoverUiState())
    val discoverUiState: StateFlow<DiscoverUiState> = _discoverUiState.asStateFlow()

    private val _discoverItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val discoverItems: StateFlow<List<MediaItem>> = _discoverItems.asStateFlow()

    private val _discoverLoading = MutableStateFlow(false)
    val discoverLoading: StateFlow<Boolean> = _discoverLoading.asStateFlow()

    private val _brandLogos = MutableStateFlow<Map<String, String>>(emptyMap())
    val brandLogos: StateFlow<Map<String, String>> = _brandLogos.asStateFlow()

    private val _brandCatalogUi = MutableStateFlow(BrandCatalogUiState())
    val brandCatalogUi: StateFlow<BrandCatalogUiState> = _brandCatalogUi.asStateFlow()

    private val _categoryGridUi = MutableStateFlow(CategoryGridUiState())
    val categoryGridUi: StateFlow<CategoryGridUiState> = _categoryGridUi.asStateFlow()

    private val _libraryUiState = MutableStateFlow(LibraryUiState())
    val libraryUiState: StateFlow<LibraryUiState> = _libraryUiState.asStateFlow()

    private val _searchFilterType = MutableStateFlow<MediaType?>(null)
    val searchFilterType: StateFlow<MediaType?> = _searchFilterType.asStateFlow()

    private val _liveSportsSelectedSportId = MutableStateFlow<String?>(null)
    val liveSportsSelectedSportId: StateFlow<String?> = _liveSportsSelectedSportId.asStateFlow()

    private val _liveSportsSnapshot = MutableStateFlow(LiveSportsProvider.LiveSportsSnapshot())
    val liveSportsSnapshot: StateFlow<LiveSportsProvider.LiveSportsSnapshot> = _liveSportsSnapshot.asStateFlow()

    private val _liveSportsLoading = MutableStateFlow(false)
    val liveSportsLoading: StateFlow<Boolean> = _liveSportsLoading.asStateFlow()

    private val _espnTeams = MutableStateFlow<List<EspnTeam>>(espnSportsDirectory.readCachedSnapshotImmediate())
    val espnTeams: StateFlow<List<EspnTeam>> = _espnTeams.asStateFlow()

    private val _espnTeamsLoading = MutableStateFlow(false)
    val espnTeamsLoading: StateFlow<Boolean> = _espnTeamsLoading.asStateFlow()

    private val _preSearchItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val preSearchItems: StateFlow<List<MediaItem>> = _preSearchItems.asStateFlow()

    private val _preSearchRows = MutableStateFlow<List<CatalogRow>>(emptyList())
    val preSearchRows: StateFlow<List<CatalogRow>> = _preSearchRows.asStateFlow()

    private val _preSearchLoading = MutableStateFlow(false)
    val preSearchLoading: StateFlow<Boolean> = _preSearchLoading.asStateFlow()

    private val preSearchRowPages = HashMap<String, Int>()
    private val loadingMorePreSearchRows = HashSet<String>()
    private var preSearchJob: Job? = null

    private val _streamRoutingMode = MutableStateFlow("direct")
    val streamRoutingMode: StateFlow<String> = _streamRoutingMode.asStateFlow()

    private val _runtimeSportsAddons = MutableStateFlow<List<SportsAddonDto>>(emptyList())
    val runtimeSportsAddons: StateFlow<List<SportsAddonDto>> = _runtimeSportsAddons.asStateFlow()

    private val _detailTorBoxChecked = MutableStateFlow(false)
    val detailTorBoxChecked: StateFlow<Boolean> = _detailTorBoxChecked.asStateFlow()

    private val _playbackLaunch = MutableStateFlow<PlaybackLaunchState?>(null)
    val playbackLaunch: StateFlow<PlaybackLaunchState?> = _playbackLaunch.asStateFlow()
    private var playbackLaunchJob: Job? = null
    private var playbackLaunchSeq: Long = 0L
    private var preLaunchDestination: AppDestination? = null
    private var pendingPlaybackRetry: (() -> Unit)? = null

    private val _detailTorBoxUnavailable = MutableStateFlow(false)
    val detailTorBoxUnavailable: StateFlow<Boolean> = _detailTorBoxUnavailable.asStateFlow()

    private val _detailAvailableLanguages = MutableStateFlow(AvailableLanguagesInfo())
    val detailAvailableLanguages: StateFlow<AvailableLanguagesInfo> = _detailAvailableLanguages.asStateFlow()

    private var playbackSessionSeq: Long = 0L
    private val autoMarkedWatchedSessions = HashSet<String>()

    private val categoryPageCounters = HashMap<String, Int>()
    private var activeDiscoverPage = 1
    private val destinationBackStack = ArrayDeque<AppDestination>()

    private val _selectedTab = MutableStateFlow(NavTab.HOME)
    val selectedTab: StateFlow<NavTab> = _selectedTab.asStateFlow()

    private val _settingsInitialSection = MutableStateFlow<String?>(null)
    val settingsInitialSection: StateFlow<String?> = _settingsInitialSection.asStateFlow()

    private val _destination = MutableStateFlow<AppDestination>(AppDestination.Browse)
    val destination: StateFlow<AppDestination> = _destination.asStateFlow()

    private val _homeRows = MutableStateFlow<List<CatalogRow>>(emptyList())
    val homeRows: StateFlow<List<CatalogRow>> = _homeRows.asStateFlow()

    private val _homeLoading = MutableStateFlow(false)
    val homeLoading: StateFlow<Boolean> = _homeLoading.asStateFlow()

    private val _catalogItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val catalogItems: StateFlow<List<MediaItem>> = _catalogItems.asStateFlow()

    private val _catalogLoading = MutableStateFlow(false)
    val catalogLoading: StateFlow<Boolean> = _catalogLoading.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<MediaItem>>(emptyList())
    val searchResults: StateFlow<List<MediaItem>> = _searchResults.asStateFlow()

    private val _searchLoading = MutableStateFlow(false)
    val searchLoading: StateFlow<Boolean> = _searchLoading.asStateFlow()

    private val _aiSearchLoading = MutableStateFlow(false)
    val aiSearchLoading: StateFlow<Boolean> = _aiSearchLoading.asStateFlow()

    private val _aiSearchBanner = MutableStateFlow<AiSearchBannerState?>(null)
    val aiSearchBanner: StateFlow<AiSearchBannerState?> = _aiSearchBanner.asStateFlow()

    private val _detailState = MutableStateFlow<MediaDetail?>(null)
    val detailState: StateFlow<MediaDetail?> = _detailState.asStateFlow()

    private val _detailLoading = MutableStateFlow(false)
    val detailLoading: StateFlow<Boolean> = _detailLoading.asStateFlow()

    private val _detailReturnFocusTarget = MutableStateFlow<String?>(null)
    val detailReturnFocusTarget: StateFlow<String?> = _detailReturnFocusTarget.asStateFlow()

    private val _episodeRatingsState = MutableStateFlow<SeriesGraphShowRatings?>(null)
    val episodeRatingsState: StateFlow<SeriesGraphShowRatings?> = _episodeRatingsState.asStateFlow()

    private val _episodeRatingsLoading = MutableStateFlow(false)
    val episodeRatingsLoading: StateFlow<Boolean> = _episodeRatingsLoading.asStateFlow()

    private val episodeRatingsCache = LinkedHashMap<String, SeriesGraphShowRatings>()

    private val _streamsLoading = MutableStateFlow(false)
    val streamsLoading: StateFlow<Boolean> = _streamsLoading.asStateFlow()

    private val _loadedStreams = MutableStateFlow<List<StreamSource>>(emptyList())
    val loadedStreams: StateFlow<List<StreamSource>> = _loadedStreams.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _feedbackSubmitting = MutableStateFlow(false)
    val feedbackSubmitting: StateFlow<Boolean> = _feedbackSubmitting.asStateFlow()

    private val _adminFeedbackToast = MutableStateFlow<AdminFeedbackToastState?>(null)
    val adminFeedbackToast: StateFlow<AdminFeedbackToastState?> = _adminFeedbackToast.asStateFlow()

    private fun requiresAuthenticationGate(): Boolean {
        val profiles = store.allProfiles.value
        val activeId = store.activeProfileState.value.profile.id
        return !store.onboardingCompleted.value ||
            profiles.isEmpty() ||
            activeId == LocalProfileStore.SIGNED_OUT_GUEST_ID
    }

    private val _onboardingUi = MutableStateFlow(
        OnboardingUiState(
            active = requiresAuthenticationGate(),
            mode = OnboardingMode.NEW_VIEWER,
            step = 1,
            isFirstLaunch = requiresAuthenticationGate(),
        ),
    )
    val onboardingUi: StateFlow<OnboardingUiState> = _onboardingUi.asStateFlow()

    private val _adminUi = MutableStateFlow(
        AdminUiState(
            signedIn = secretStore.getSecret(KEY_ADMIN_TOKEN).isNotBlank() && store.cloudBaseUrl.value.isNotBlank(),
            cloudBaseUrl = store.cloudBaseUrl.value,
        ),
    )
    val adminUi: StateFlow<AdminUiState> = _adminUi.asStateFlow()

    private val _updateUi = MutableStateFlow(
        AppUpdateUiState(
            installedVersionName = platformUpdater.installedVersionName,
            installedVersionCode = platformUpdater.installedVersionCode,
            lastCheckedMs = store.getUpdateCheckPersistence().lastAutoCheckMs,
        ),
    )
    val updateUi: StateFlow<AppUpdateUiState> = _updateUi.asStateFlow()

    private data class TimedCacheEntry<T>(
        val value: T,
        val cachedAtMs: Long,
    )

    private var searchJob: Job? = null
    private var aiSearchJob: Job? = null
    private var inFlightAiKey: Pair<String, MediaType?>? = null
    private var searchSequence: Long = 0L
    private var aiDisplayedForSequence: Long = -1L
    private var lastTmdbSearchKey: Pair<String, MediaType?>? = null
    private var lastAiQuery: String = ""
    private var lastAiRawResults: List<MediaItem> = emptyList()
    private var cloudSyncJob: Job? = null
    private var homeRefreshJob: Job? = null
    private var deferredPreSearchJob: Job? = null
    private var categoryLoadJob: Job? = null
    private var discoverJob: Job? = null
    private var brandCatalogJob: Job? = null
    private var categoryGridJob: Job? = null
    private var detailLoadJob: Job? = null
    private var detailSeasonsJob: Job? = null
    private var detailStreamsJob: Job? = null
    private var liveSportsJob: Job? = null
    private var espnTeamsJob: Job? = null
    private var brandLogosJob: Job? = null
    private var episodeRatingsJob: Job? = null
    private var feedbackPollJob: Job? = null
    private var feedbackDestinationWatcherJob: Job? = null
    private var pendingFeedbackToastWhilePlaying: AdminFeedbackToastState? = null
    private var updateCheckJob: Job? = null
    private var updateInstallJob: Job? = null
    private var sessionDismissedUpdateCode: Int = 0
    private val loadingMoreCategoryRows = HashSet<String>()
    private val categoryCacheTimestamps = HashMap<ContentCategory, Long>()
    private var inFlightCategoryKey: Pair<ContentCategory, String>? = null
    private val discoverPage1Cache = LinkedHashMap<String, TimedCacheEntry<TmdbCatalogProvider.PagedMediaResult>>()
    private val detailCache = LinkedHashMap<String, TimedCacheEntry<MediaDetail>>()
    private var liveSportsLastFetchedMs: Long = 0L
    private var liveSportsLastAddonsKey: String = ""

    private fun clearDetachedDetailState() {
        detailLoadJob?.cancel()
        detailSeasonsJob?.cancel()
        detailStreamsJob?.cancel()
        episodeRatingsJob?.cancel()
        _detailState.value = null
        _detailLoading.value = false
        _loadedStreams.value = emptyList()
        _streamsLoading.value = false
        _detailTorBoxChecked.value = false
        _detailTorBoxUnavailable.value = false
        _detailAvailableLanguages.value = AvailableLanguagesInfo()
    }

    private fun clearTransientBrowseCaches() {
        categoryCacheKeys.clear()
        categoryCacheTimestamps.clear()
        inFlightCategoryKey = null
        discoverPage1Cache.clear()
        detailCache.clear()
        episodeRatingsCache.clear()
        liveSportsLastFetchedMs = 0L
        liveSportsLastAddonsKey = ""
    }

    init {
        simklManager.onStateChanged = { scheduleCloudBackup() }
        if (!requiresAuthenticationGate()) {
            refreshHome()
            if (isCurrentProfileAdminCapable() &&
                secretStore.getSecret(KEY_ADMIN_TOKEN).isNotBlank() &&
                store.cloudBaseUrl.value.isNotBlank()
            ) {
                refreshAdminOverview(silent = true)
                startAdminFeedbackPolling()
            }
        }
        if (autoCheckUpdatesOnStartup) {
            scope.launch {
                delay(2_500L)
                // Always run a fresh cache-busted startup check on macOS, Windows & Android TV
                checkForUpdates(manual = false, bypassThrottle = true)
            }
        }
    }

    fun pageKeyForDestination(dest: AppDestination = _destination.value): String = when (dest) {
        AppDestination.Browse -> "tab_${_selectedTab.value.name}"
        is AppDestination.CategoryGrid -> "cat_grid_${dest.spec.id}"
        is AppDestination.BrandCatalog -> "brand_${dest.brand.id}"
        is AppDestination.Detail -> "detail_${dest.item.canonicalKey()}"
        is AppDestination.EpisodeRatings -> "episode_ratings_${dest.detail.item.canonicalKey()}"
        is AppDestination.Trailer -> "trailer_${dest.youtubeId}"
        is AppDestination.Player -> "player_${dest.item.canonicalKey()}"
    }

    fun selectTab(tab: NavTab) {
        if (tab != NavTab.SETTINGS) _settingsInitialSection.value = null
        destinationBackStack.clear()
        // Cancel off-tab in-flight fetches and release detached Detail payloads so fast D-pad
        // tab switching on Chromecast never piles up stale coroutines or retains unused RAM.
        clearDetachedDetailState()
        brandCatalogJob?.cancel()
        categoryGridJob?.cancel()
        if (tab != NavTab.DISCOVER) {
            discoverJob?.cancel()
            _discoverLoading.value = false
            _discoverUiState.value = _discoverUiState.value.copy(loadingMore = false)
        }
        if (tab != NavTab.MOVIES && tab != NavTab.SHOWS && tab != NavTab.ANIME && tab != NavTab.DOCUMENTARY) {
            categoryLoadJob?.cancel()
            inFlightCategoryKey = null
            _categoryLoading.value = false
        }
        if (tab != NavTab.SEARCH) {
            searchJob?.cancel()
            aiSearchJob?.cancel()
            preSearchJob?.cancel()
            _searchLoading.value = false
            _preSearchLoading.value = false
        }
        if (tab != NavTab.LIVE_SPORTS) {
            liveSportsJob?.cancel()
            _liveSportsLoading.value = false
        }
        _selectedTab.value = tab
        _destination.value = AppDestination.Browse
        when (tab) {
            NavTab.HOME -> {
                if (_homeRows.value.isEmpty()) refreshHome()
                else if (activeProfileState.value.simkl.connected &&
                    simklPlanToWatch.value.isEmpty &&
                    simklWatchingShows.value.isEmpty()
                ) {
                    scope.launch { simklManager.syncWatchingNow() }
                }
            }
            NavTab.DISCOVER -> {
                val ui = _discoverUiState.value
                if (ui.mediaFilter == DiscoverMediaFilter.NETWORKS_STUDIOS) {
                    ensureBrandLogosLoaded()
                } else if (_discoverItems.value.isEmpty()) {
                    loadDiscover(
                        mediaFilter = ui.mediaFilter,
                        sortOption = ui.sortOption,
                        genreId = ui.selectedGenreId,
                        quebecOnly = ui.quebecOnly,
                        page = 1,
                        append = false,
                    )
                }
            }
            NavTab.MOVIES -> loadCategoryTab(ContentCategory.MOVIES)
            NavTab.SHOWS -> loadCategoryTab(ContentCategory.TV_SERIES)
            NavTab.ANIME -> loadCategoryTab(ContentCategory.ANIME)
            NavTab.DOCUMENTARY -> loadCategoryTab(ContentCategory.DOCUMENTARY)
            NavTab.LIVE_SPORTS -> {
                ensureEspnTeamsLoaded()
                refreshLiveSports(forceRefresh = false)
            }
            NavTab.SIMKL -> {
                // Re-allow smart default tab selection when entering Library so empty tabs are skipped automatically
                _libraryUiState.value = _libraryUiState.value.copy(
                    userSelectedStatus = false,
                    userSelectedType = false,
                )
                if (activeProfileState.value.simkl.connected &&
                    simklLibraryBundle.value.watchlist.isEmpty() &&
                    simklLibraryBundle.value.watched.isEmpty() &&
                    simklManager.syncStatus.value != SimklSyncStatus.SYNCING &&
                    simklManager.syncStatus.value != SimklSyncStatus.RATE_LIMITED &&
                    simklManager.syncStatus.value != SimklSyncStatus.AUTH_EXPIRED
                ) {
                    scope.launch { simklManager.syncWatchingNow() }
                }
            }
            NavTab.SEARCH -> {
                deferredPreSearchJob?.cancel()
                if (_preSearchRows.value.isEmpty() && !_preSearchLoading.value) refreshPreSearch()
            }
            NavTab.SETTINGS -> ensureEspnTeamsLoaded()
        }
    }

    fun updateLibraryUiState(transform: (LibraryUiState) -> LibraryUiState) {
        val prev = _libraryUiState.value
        val next = transform(prev)
        if (next != prev) {
            _libraryUiState.value = next
            if (next.statusFilter != prev.statusFilter ||
                next.typeFilter != prev.typeFilter ||
                next.sortMode != prev.sortMode ||
                next.searchText != prev.searchText
            ) {
                browseViewState.resetScrollPosition("tab_${NavTab.SIMKL.name}")
            }
        }
    }

    fun setLiveSportsSelectedSportId(sportId: String) {
        _liveSportsSelectedSportId.value = sportId
    }

    fun ensureEspnTeamsLoaded(forceRefresh: Boolean = false) {
        if (!forceRefresh && (espnTeamsJob?.isActive == true || _espnTeams.value.isNotEmpty())) return
        espnTeamsJob?.cancel()
        espnTeamsJob = scope.launch {
            _espnTeamsLoading.value = true
            try {
                val loaded = runCatching { espnSportsDirectory.loadTeams(forceRefresh = forceRefresh) }
                    .getOrDefault(_espnTeams.value)
                if (loaded.isNotEmpty()) {
                    _espnTeams.value = loaded
                }
            } finally {
                _espnTeamsLoading.value = false
            }
        }
    }

    fun ensureBrandLogosLoaded() {
        if (_brandLogos.value.size >= (TmdbCatalogProvider.STREAMING_NETWORKS.size + TmdbCatalogProvider.FILM_STUDIOS.size)) return
        if (brandLogosJob?.isActive == true) return
        val baseUrl = store.cloudBaseUrl.value
        if (baseUrl.isBlank()) return
        brandLogosJob = scope.launch {
            val loaded = runCatching { tmdbCatalog.loadBrandLogos(baseUrl) }.getOrDefault(emptyMap())
            if (loaded.isNotEmpty()) {
                _brandLogos.value = _brandLogos.value + loaded
            }
        }
    }

    fun openBrandCatalog(brand: BrandEntity) {
        ensureBrandLogosLoaded()
        val cur = _destination.value
        if (cur !is AppDestination.BrandCatalog || cur.brand.id != brand.id) {
            destinationBackStack.addLast(cur)
        }
        val initialFilter = brand.defaultMediaFilter
        val initialSort = DiscoverSortOption.MOST_POPULAR
        val pageKey = "brand_${brand.id}"
        browseViewState.clearPage(pageKey)
        _brandCatalogUi.value = BrandCatalogUiState(
            brand = brand,
            mediaFilter = initialFilter,
            sortOption = initialSort,
            items = emptyList(),
            loading = true,
            loadingMore = false,
            hasMore = true,
            currentPage = 1,
        )
        _destination.value = AppDestination.BrandCatalog(brand)
        fetchBrandCatalogPage(brand, initialFilter, initialSort, page = 1, append = false)
    }

    fun updateBrandCatalogFilter(
        mediaFilter: BrandMediaFilter = _brandCatalogUi.value.mediaFilter,
        sortOption: DiscoverSortOption = _brandCatalogUi.value.sortOption,
    ) {
        val brand = _brandCatalogUi.value.brand ?: return
        browseViewState.resetScrollPosition("brand_${brand.id}")
        _brandCatalogUi.value = _brandCatalogUi.value.copy(
            mediaFilter = mediaFilter,
            sortOption = sortOption,
            items = emptyList(),
            loading = true,
            loadingMore = false,
            hasMore = true,
            currentPage = 1,
        )
        fetchBrandCatalogPage(brand, mediaFilter, sortOption, page = 1, append = false)
    }

    fun loadNextBrandCatalogPage() {
        val cur = _brandCatalogUi.value
        val brand = cur.brand ?: return
        if (cur.loading || cur.loadingMore || !cur.hasMore) return
        fetchBrandCatalogPage(brand, cur.mediaFilter, cur.sortOption, page = cur.currentPage + 1, append = true)
    }

    private fun fetchBrandCatalogPage(
        brand: BrandEntity,
        mediaFilter: BrandMediaFilter,
        sortOption: DiscoverSortOption,
        page: Int,
        append: Boolean,
    ) {
        brandCatalogJob?.cancel()
        brandCatalogJob = scope.launch {
            _brandCatalogUi.value = _brandCatalogUi.value.copy(
                loading = !append,
                loadingMore = append,
            )
            val prefs = activeProfileState.value.preferences
            val baseUrl = store.cloudBaseUrl.value
            val paged = runCatching {
                tmdbCatalog.loadBrandCatalogPaged(
                    brand = brand,
                    mediaFilter = mediaFilter,
                    sortOption = sortOption,
                    page = page,
                    cloudBaseUrl = baseUrl,
                    prefs = prefs,
                )
            }.getOrDefault(TmdbCatalogProvider.PagedMediaResult(emptyList(), hasMore = false))
            val prev = if (append) _brandCatalogUi.value.items else emptyList()
            val merged = (prev + paged.items).distinctBy { "${it.type}:${it.canonicalKey()}" }
            val addedCount = merged.size - prev.size
            _brandCatalogUi.value = _brandCatalogUi.value.copy(
                items = merged,
                loading = false,
                loadingMore = false,
                currentPage = if (append && addedCount == 0) _brandCatalogUi.value.currentPage else page,
                hasMore = paged.hasMore && (!append || addedCount > 0),
            )
        }
    }

    fun openCategoryGrid(spec: CategoryGridSpec) {
        val cur = _destination.value
        if (cur !is AppDestination.CategoryGrid || cur.spec.id != spec.id) {
            destinationBackStack.addLast(cur)
        }
        val pageKey = "cat_grid_${spec.id}"
        browseViewState.clearPage(pageKey)
        val startPage = categoryPageCounters[spec.rowId] ?: 1
        _categoryGridUi.value = CategoryGridUiState(
            spec = spec,
            sortOption = spec.defaultSort,
            userSelectedSort = false,
            items = spec.initialItems.distinctBy { "${it.type}:${it.canonicalKey()}" },
            loading = spec.initialItems.isEmpty() && spec.supportsPagination,
            loadingMore = false,
            hasMore = spec.supportsPagination,
            currentPage = startPage,
        )
        _destination.value = AppDestination.CategoryGrid(spec)
        // Immediately top-up paginated rows so the full grid has plenty of items without losing initial order
        if (spec.supportsPagination && spec.initialItems.size < 36) {
            fetchCategoryGridPage(
                spec = spec,
                sortOption = spec.defaultSort,
                useSortOverride = false,
                page = if (spec.initialItems.isEmpty()) 1 else startPage + 1,
                append = spec.initialItems.isNotEmpty(),
            )
        }
    }

    fun updateCategoryGridSort(sortOption: DiscoverSortOption) {
        val cur = _categoryGridUi.value
        val spec = cur.spec ?: return
        browseViewState.resetScrollPosition("cat_grid_${spec.id}")
        if (spec.source == CategoryGridSource.FIXED_LIST) {
            val sorted = if (sortOption == spec.defaultSort) {
                spec.initialItems.distinctBy { "${it.type}:${it.canonicalKey()}" }
            } else {
                TmdbCatalogProvider.sortItemsLocally(spec.initialItems, sortOption)
            }
            _categoryGridUi.value = cur.copy(
                sortOption = sortOption,
                userSelectedSort = true,
                items = sorted,
                loading = false,
                loadingMore = false,
                hasMore = false,
            )
            return
        }
        _categoryGridUi.value = cur.copy(
            sortOption = sortOption,
            userSelectedSort = true,
            items = emptyList(),
            loading = true,
            loadingMore = false,
            hasMore = spec.supportsPagination,
            currentPage = 1,
        )
        fetchCategoryGridPage(
            spec = spec,
            sortOption = sortOption,
            useSortOverride = true,
            page = 1,
            append = false,
        )
    }

    fun loadNextCategoryGridPage() {
        val cur = _categoryGridUi.value
        val spec = cur.spec ?: return
        if (!spec.supportsPagination || cur.loading || cur.loadingMore || !cur.hasMore) return
        fetchCategoryGridPage(
            spec = spec,
            sortOption = cur.sortOption,
            useSortOverride = cur.userSelectedSort,
            page = cur.currentPage + 1,
            append = true,
        )
    }

    private fun fetchCategoryGridPage(
        spec: CategoryGridSpec,
        sortOption: DiscoverSortOption,
        useSortOverride: Boolean,
        page: Int,
        append: Boolean,
    ) {
        categoryGridJob?.cancel()
        categoryGridJob = scope.launch {
            _categoryGridUi.value = _categoryGridUi.value.copy(
                loading = !append,
                loadingMore = append,
            )
            val prefs = activeProfileState.value.preferences
            val baseUrl = store.cloudBaseUrl.value
            val effectiveSort = if (useSortOverride) sortOption else null
            val existingKeys = if (append) {
                _categoryGridUi.value.items.map { "${it.type}:${it.canonicalKey()}" }.toSet()
            } else {
                emptySet()
            }
            val fetched: List<MediaItem> = runCatching {
                when (spec.source) {
                    CategoryGridSource.ANILIST_ROW ->
                        aniListProvider.loadAnimeRowPage(
                            rowId = spec.rowId,
                            page = page,
                            perPage = 24,
                            sortOverride = effectiveSort,
                        )
                    CategoryGridSource.TMDB_DOCUMENTARY ->
                        tmdbCatalog.loadDocumentaryRowMorePage(
                            rowId = spec.rowId,
                            page = page,
                            cloudBaseUrl = baseUrl,
                            prefs = prefs,
                            existingKeys = existingKeys,
                            sortOverride = effectiveSort,
                        )
                    CategoryGridSource.TMDB_ROW -> {
                        val def = (tmdbCatalog.movieRowDefs + tmdbCatalog.tvRowDefs)
                            .firstOrNull { it.id == spec.rowId }
                        if (def != null) {
                            tmdbCatalog.loadCategoryRowPage(def, page, baseUrl, prefs, sortOverride = effectiveSort)
                        } else {
                            emptyList()
                        }
                    }
                    CategoryGridSource.HOME_CATALOG_ROW ->
                        tmdbCatalog.loadHomeCatalogRowPage(
                            rowId = spec.rowId,
                            mediaType = spec.mediaType,
                            page = page,
                            cloudBaseUrl = baseUrl,
                            prefs = prefs,
                            sortOverride = effectiveSort,
                        )
                    CategoryGridSource.FIXED_LIST -> emptyList()
                }
            }.getOrDefault(emptyList())

            val prev = if (append) _categoryGridUi.value.items else emptyList()
            val merged = (prev + fetched).distinctBy { "${it.type}:${it.canonicalKey()}" }
            val addedCount = merged.size - prev.size
            _categoryGridUi.value = _categoryGridUi.value.copy(
                items = merged,
                loading = false,
                loadingMore = false,
                currentPage = page,
                hasMore = spec.supportsPagination && fetched.isNotEmpty() && (!append || addedCount > 0),
            )
        }
    }

    fun openSettingsSection(sectionKey: String) {
        destinationBackStack.clear()
        _settingsInitialSection.value = sectionKey
        _selectedTab.value = NavTab.SETTINGS
        _destination.value = AppDestination.Browse
        if (sectionKey.equals("LIVE_SPORTS", ignoreCase = true) || sectionKey.equals("SPORTS", ignoreCase = true)) {
            ensureEspnTeamsLoaded()
        }
        if ((sectionKey.equals("ADMIN_FEEDBACK", ignoreCase = true) || sectionKey.equals("ADMIN", ignoreCase = true)) &&
            isCurrentProfileAdminCapable() &&
            secretStore.getSecret(KEY_ADMIN_TOKEN).isNotBlank()
        ) {
            loadAdminFeedback(silent = true)
        }
    }

    fun refreshHome() {
        homeRefreshJob?.cancel()
        deferredPreSearchJob?.cancel()
        homeRefreshJob = scope.launch {
            _homeLoading.value = true
            try {
                pullActiveCloudStateSilent()
                refreshRuntimeConfigSilent()

                val prefs = activeProfileState.value.preferences
                val baseUrl = store.cloudBaseUrl.value
                val isFrench = prefs.uiLanguage.equals("fr", ignoreCase = true)

                val simklJob = launch { simklManager.syncWatchingNow() }
                val heroJob = launch {
                    _heroSlides.value = runCatching {
                        tmdbCatalog.loadTrendingTodayHero(baseUrl, prefs)
                    }.getOrDefault(emptyList())
                }
                val sportsJob = launch {
                    if (prefs.isCategoryEnabled(ContentCategory.LIVE_SPORTS) && _runtimeSportsAddons.value.isNotEmpty()) {
                        val addonsKey = _runtimeSportsAddons.value.joinToString("|") { "${it.id}:${it.manifestUrl}:${it.enabled}" }
                        val snap = runCatching {
                            liveSportsProvider.loadSportsSnapshot(_runtimeSportsAddons.value)
                        }.getOrDefault(LiveSportsProvider.LiveSportsSnapshot(configured = true))
                        _liveSportsSnapshot.value = snap
                        liveSportsLastFetchedMs = currentTimeMillis()
                        liveSportsLastAddonsKey = addonsKey
                    } else {
                        _liveSportsSnapshot.value = LiveSportsProvider.LiveSportsSnapshot(
                            configured = _runtimeSportsAddons.value.isNotEmpty(),
                        )
                    }
                }

                val rawRows = sourceManager.loadHomeCatalogRows(activeProfileState.value.sources, baseUrl, prefs)
                val animeRow = if (prefs.isCategoryEnabled(ContentCategory.ANIME)) {
                    runCatching { aniListProvider.loadHomeAnimeRow(isFrench) }.getOrNull()
                } else {
                    null
                }
                val filteredRows = (rawRows + listOfNotNull(animeRow)).mapNotNull { row ->
                    val cleanItems = TmdbCatalogProvider.filterByPreferences(row.items, prefs)
                    if (cleanItems.isEmpty()) null else row.copy(items = cleanItems)
                }
                _homeRows.value = filteredRows

                simklJob.join()
                heroJob.join()
                sportsJob.join()
                // Defer off-screen Search shelf prefetching until after Home's initial frames settle
                // so cold launch on Chromecast never competes with off-screen TMDB requests.
                deferredPreSearchJob = scope.launch {
                    delay(2_000L)
                    if (_preSearchRows.value.isEmpty() && !_preSearchLoading.value) {
                        refreshPreSearch()
                    }
                }
            } finally {
                _homeLoading.value = false
            }
        }
    }

    private var categoryLoadSeq: Long = 0L
    private val categoryCacheKeys = HashMap<ContentCategory, String>()

    fun loadCategoryTab(category: ContentCategory, forceRefresh: Boolean = false) {
        val prefs = activeProfileState.value.preferences
        val cacheScopeKey = "${category.name}:${prefs.tmdbLanguageTag()}:${prefs.uiLanguage}:${prefs.isCategoryEnabled(ContentCategory.ANIMATION)}"
        val now = currentTimeMillis()
        val cached = _categoryRowsByCategory.value[category]
        val cachedAt = categoryCacheTimestamps[category] ?: 0L
        if (!forceRefresh &&
            !cached.isNullOrEmpty() &&
            categoryCacheKeys[category] == cacheScopeKey &&
            (now - cachedAt) < CATEGORY_TAB_CACHE_TTL_MS
        ) {
            _categoryRows.value = cached
            _categoryLoading.value = false
            return
        }
        // Deduplicate concurrent identical tab-load requests
        if (!forceRefresh && categoryLoadJob?.isActive == true && inFlightCategoryKey == (category to cacheScopeKey)) {
            return
        }
        val reqSeq = ++categoryLoadSeq
        categoryLoadJob?.cancel()
        inFlightCategoryKey = category to cacheScopeKey
        loadingMoreCategoryRows.clear()
        categoryLoadJob = scope.launch {
            _categoryLoading.value = true
            _categoryRows.value = emptyList()
            try {
                val baseUrl = store.cloudBaseUrl.value
                val isFrench = prefs.uiLanguage.equals("fr", ignoreCase = true)

                val rows = when (category) {
                    ContentCategory.ANIME -> aniListProvider.loadAnimeCategoryRows(isFrench = isFrench)
                    ContentCategory.TV_SERIES -> {
                        val tmdbRows = tmdbCatalog.loadCategoryRows(ContentCategory.TV_SERIES, baseUrl, prefs)
                        val airingItems = if (activeProfileState.value.simkl.connected) {
                            simklWatchingShows.value
                                .filter { it.hasUnwatchedEpisodes }
                                .map { it.toMediaItem() }
                                .let { TmdbCatalogProvider.filterByPreferences(it, prefs) }
                        } else {
                            emptyList()
                        }
                        val airingRow = airingItems.takeIf { it.isNotEmpty() }?.let {
                            CatalogRow(
                                id = "tv_airing_next",
                                title = if (isFrench) "Prochains épisodes" else "Airing Next",
                                sourceId = "simkl",
                                items = it,
                                mediaType = MediaType.SERIES,
                            )
                        }
                        listOfNotNull(airingRow) + tmdbRows
                    }
                    else -> tmdbCatalog.loadCategoryRows(category, baseUrl, prefs)
                }
                if (categoryLoadSeq != reqSeq) return@launch
                rows.forEach { row ->
                    val startPage = if (category == ContentCategory.ANIME) {
                        val maxP = aniListProvider.rowSpecs.firstOrNull { it.id == row.id }?.maxRotationPages ?: 5
                        aniListProvider.rotatedPageFor(row.id, maxP)
                    } else {
                        val maxP = (tmdbCatalog.movieRowDefs + tmdbCatalog.tvRowDefs + tmdbCatalog.documentaryRowDefs)
                            .firstOrNull { it.id == row.id }?.maxRotationPages ?: 5
                        tmdbCatalog.rotatedPageFor(row.id, maxP)
                    }
                    categoryPageCounters[row.id] = startPage
                }
                val nonEmpty = rows.filter { it.items.isNotEmpty() }
                categoryCacheKeys[category] = cacheScopeKey
                categoryCacheTimestamps[category] = currentTimeMillis()
                _categoryRows.value = nonEmpty
                _categoryRowsByCategory.value = _categoryRowsByCategory.value + (category to nonEmpty)
            } finally {
                if (categoryLoadSeq == reqSeq) {
                    inFlightCategoryKey = null
                    _categoryLoading.value = false
                }
            }
        }
    }

    fun loadMoreForCategoryRow(category: ContentCategory, rowId: String) {
        if (!loadingMoreCategoryRows.add(rowId)) return
        val nextPage = (categoryPageCounters[rowId] ?: 1) + 1
        categoryPageCounters[rowId] = nextPage
        val prefs = activeProfileState.value.preferences
        val baseUrl = store.cloudBaseUrl.value
        scope.launch {
            try {
                val extra: List<MediaItem> = when (category) {
                    ContentCategory.ANIME -> aniListProvider.loadAnimeRowPage(rowId, nextPage)
                    ContentCategory.DOCUMENTARY -> {
                        val existingKeys = (_categoryRowsByCategory.value[category] ?: _categoryRows.value)
                            .flatMap { it.items }
                            .map { "${it.type}:${it.canonicalKey()}" }
                            .toSet()
                        tmdbCatalog.loadDocumentaryRowMorePage(rowId, nextPage, baseUrl, prefs, existingKeys)
                    }
                    else -> {
                        val def = (tmdbCatalog.movieRowDefs + tmdbCatalog.tvRowDefs)
                            .firstOrNull { it.id == rowId } ?: return@launch
                        tmdbCatalog.loadCategoryRowPage(def, nextPage, baseUrl, prefs)
                    }
                }
                if (extra.isEmpty()) return@launch
                val baseList = _categoryRowsByCategory.value[category] ?: _categoryRows.value
                val updated = baseList.map { row ->
                    if (row.id != rowId) row
                    else row.copy(items = (row.items + extra).distinctBy { "${it.type}:${it.canonicalKey()}" })
                }
                _categoryRowsByCategory.value = _categoryRowsByCategory.value + (category to updated)
                if (_selectedTab.value == tabForCategory(category)) {
                    _categoryRows.value = updated
                }
            } finally {
                loadingMoreCategoryRows.remove(rowId)
            }
        }
    }

    private fun tabForCategory(category: ContentCategory): NavTab = when (category) {
        ContentCategory.MOVIES -> NavTab.MOVIES
        ContentCategory.TV_SERIES -> NavTab.SHOWS
        ContentCategory.ANIME -> NavTab.ANIME
        ContentCategory.DOCUMENTARY -> NavTab.DOCUMENTARY
        ContentCategory.LIVE_SPORTS -> NavTab.LIVE_SPORTS
        ContentCategory.ANIMATION -> NavTab.HOME
    }

    private var discoverRequestSeq: Long = 0L

    fun ensureDiscoverLoaded() {
        val ui = _discoverUiState.value
        if (ui.mediaFilter == DiscoverMediaFilter.NETWORKS_STUDIOS) {
            ensureBrandLogosLoaded()
        } else if (_discoverItems.value.isEmpty() && !_discoverLoading.value) {
            loadDiscover(
                mediaFilter = ui.mediaFilter,
                sortOption = ui.sortOption,
                genreId = ui.selectedGenreId,
                quebecOnly = ui.quebecOnly,
                page = 1,
                append = false,
            )
        }
    }

    fun loadDiscover(
        mediaFilter: DiscoverMediaFilter,
        sortOption: DiscoverSortOption,
        genreId: Int?,
        quebecOnly: Boolean = false,
        page: Int = 1,
        append: Boolean = false,
    ) {
        val showQuebecSetting = activeProfileState.value.preferences.showQuebecFilmsFilter
        val effectiveQuebec = quebecOnly && showQuebecSetting &&
            (mediaFilter == DiscoverMediaFilter.MOVIES || mediaFilter == DiscoverMediaFilter.TV_SHOWS)
        val effectiveGenreId = if (effectiveQuebec) {
            null
        } else {
            TmdbCatalogProvider.normalizeGenreIdForMediaFilter(genreId, mediaFilter)
        }
        val prevUi = _discoverUiState.value
        val filterChanged = prevUi.mediaFilter != mediaFilter ||
            prevUi.sortOption != sortOption ||
            prevUi.selectedGenreId != effectiveGenreId ||
            prevUi.quebecOnly != effectiveQuebec

        _discoverUiState.value = DiscoverUiState(
            mediaFilter = mediaFilter,
            sortOption = sortOption,
            selectedGenreId = effectiveGenreId,
            quebecOnly = effectiveQuebec,
            loadingMore = append,
            hasMore = if (append) prevUi.hasMore else true,
        )
        if (!append) {
            activeDiscoverPage = 1
            if (filterChanged) {
                browseViewState.resetScrollPosition("tab_${NavTab.DISCOVER.name}")
            }
        }

        if (mediaFilter == DiscoverMediaFilter.NETWORKS_STUDIOS) {
            discoverRequestSeq++
            discoverJob?.cancel()
            _discoverLoading.value = false
            _discoverUiState.value = _discoverUiState.value.copy(loadingMore = false, hasMore = false)
            ensureBrandLogosLoaded()
            return
        }

        val prefsSnapshot = activeProfileState.value.preferences
        val discoverCacheKey = "${prefsSnapshot.tmdbLanguageTag()}|${prefsSnapshot.uiLanguage}|${prefsSnapshot.isCategoryEnabled(ContentCategory.ANIMATION)}|${mediaFilter.name}|${sortOption.name}|${effectiveGenreId ?: "all"}|$effectiveQuebec"
        if (!append && page == 1) {
            val cached = discoverPage1Cache[discoverCacheKey]
            val now = currentTimeMillis()
            if (cached != null && cached.value.items.isNotEmpty() && (now - cached.cachedAtMs) < DISCOVER_CACHE_TTL_MS) {
                discoverRequestSeq++
                discoverJob?.cancel()
                _discoverItems.value = cached.value.items
                activeDiscoverPage = 1
                _discoverLoading.value = false
                _discoverUiState.value = _discoverUiState.value.copy(
                    loadingMore = false,
                    hasMore = cached.value.hasMore,
                )
                return
            }
        }

        val reqSeq = ++discoverRequestSeq
        discoverJob?.cancel()
        if (!append) {
            // Set synchronously before coroutine dispatch so Discover never flashes "No titles matched this filter."
            _discoverLoading.value = true
            if (filterChanged) _discoverItems.value = emptyList()
        }
        discoverJob = scope.launch {
            try {
                val prefs = activeProfileState.value.preferences
                val baseUrl = store.cloudBaseUrl.value
                val paged = runCatching {
                    tmdbCatalog.loadDiscoverCatalogPaged(
                        mediaFilter = mediaFilter,
                        sortOption = sortOption,
                        genreId = effectiveGenreId,
                        page = page,
                        cloudBaseUrl = baseUrl,
                        prefs = prefs,
                        quebecOnly = effectiveQuebec,
                    )
                }.getOrDefault(TmdbCatalogProvider.PagedMediaResult(emptyList(), hasMore = false))
                if (discoverRequestSeq == reqSeq) {
                    val prev = if (append) _discoverItems.value else emptyList()
                    val merged = (prev + paged.items).distinctBy { "${it.type}:${it.canonicalKey()}" }
                    val addedCount = merged.size - prev.size
                    _discoverItems.value = merged
                    if (!append) {
                        activeDiscoverPage = 1
                        if (page == 1 && merged.isNotEmpty()) {
                            if (discoverPage1Cache.size >= MAX_DISCOVER_CACHE_ENTRIES) {
                                discoverPage1Cache.keys.firstOrNull()?.let { discoverPage1Cache.remove(it) }
                            }
                            discoverPage1Cache[discoverCacheKey] = TimedCacheEntry(
                                value = TmdbCatalogProvider.PagedMediaResult(merged, hasMore = paged.hasMore),
                                cachedAtMs = currentTimeMillis(),
                            )
                        }
                    } else if (addedCount > 0) {
                        activeDiscoverPage = page
                    }
                    _discoverUiState.value = _discoverUiState.value.copy(
                        loadingMore = false,
                        hasMore = paged.hasMore && (!append || addedCount > 0),
                    )
                }
            } finally {
                if (discoverRequestSeq == reqSeq) {
                    _discoverLoading.value = false
                    _discoverUiState.value = _discoverUiState.value.copy(loadingMore = false)
                }
            }
        }
    }

    fun loadNextDiscoverPage() {
        val ui = _discoverUiState.value
        if (ui.mediaFilter == DiscoverMediaFilter.NETWORKS_STUDIOS ||
            _discoverLoading.value ||
            ui.loadingMore ||
            !ui.hasMore
        ) return
        loadDiscover(
            mediaFilter = ui.mediaFilter,
            sortOption = ui.sortOption,
            genreId = ui.selectedGenreId,
            quebecOnly = ui.quebecOnly,
            page = activeDiscoverPage + 1,
            append = true,
        )
    }

    fun refreshLiveSports(forceRefresh: Boolean = true) {
        val addonsKey = _runtimeSportsAddons.value.joinToString("|") { "${it.id}:${it.manifestUrl}:${it.enabled}" }
        val now = currentTimeMillis()
        if (!forceRefresh &&
            _liveSportsSnapshot.value.allEvents.isNotEmpty() &&
            liveSportsLastAddonsKey == addonsKey &&
            (now - liveSportsLastFetchedMs) < LIVE_SPORTS_CACHE_TTL_MS
        ) {
            return
        }
        if (!forceRefresh && liveSportsJob?.isActive == true) return
        liveSportsJob?.cancel()
        liveSportsJob = scope.launch {
            _liveSportsLoading.value = true
            try {
                refreshRuntimeConfigSilent()
                val updatedAddonsKey = _runtimeSportsAddons.value.joinToString("|") { "${it.id}:${it.manifestUrl}:${it.enabled}" }
                _liveSportsSnapshot.value = runCatching {
                    liveSportsProvider.loadSportsSnapshot(_runtimeSportsAddons.value)
                }.getOrDefault(LiveSportsProvider.LiveSportsSnapshot(configured = _runtimeSportsAddons.value.isNotEmpty()))
                liveSportsLastFetchedMs = currentTimeMillis()
                liveSportsLastAddonsKey = updatedAddonsKey
            } finally {
                _liveSportsLoading.value = false
            }
        }
    }

    suspend fun fetchLiveEventStreams(event: MediaItem): List<StreamSource> =
        runCatching { liveSportsProvider.loadStreamsForEvent(event) }.getOrDefault(emptyList())

    fun refreshPreSearch(filterTypeOverride: MediaType? = _searchFilterType.value) {
        preSearchJob?.cancel()
        preSearchJob = scope.launch {
            _preSearchLoading.value = true
            val prefs = activeProfileState.value.preferences
            val watched = simklCompletedIndex.value
            val recs = simklRecommendations.value
            val rows = runCatching {
                tmdbCatalog.loadSearchRecommendedRows(
                    cloudBaseUrl = store.cloudBaseUrl.value,
                    prefs = prefs,
                    simklConnected = activeProfileState.value.simkl.connected,
                    simklRecMovies = recs.movies,
                    simklRecShows = recs.shows,
                    watchedIndex = watched,
                    filterType = filterTypeOverride,
                    targetPerRow = 20,
                )
            }.getOrDefault(emptyList())
            preSearchRowPages.clear()
            rows.forEach { preSearchRowPages[it.id] = 3 }
            _preSearchRows.value = rows
            _preSearchItems.value = rows.flatMap { it.items }.distinctBy { "${it.type}:${it.canonicalKey()}" }
            _preSearchLoading.value = false
        }
    }

    fun loadMorePreSearchRow(rowId: String) {
        if (!loadingMorePreSearchRows.add(rowId)) return
        val nextPage = (preSearchRowPages[rowId] ?: 3) + 1
        if (nextPage > 10) {
            loadingMorePreSearchRows.remove(rowId)
            return
        }
        scope.launch {
            try {
                val prefs = activeProfileState.value.preferences
                val currentRows = _preSearchRows.value
                val existingKeys = currentRows.flatMap { it.items }.map { "${it.type}:${it.canonicalKey()}" }.toSet()
                val added = runCatching {
                    tmdbCatalog.loadMoreSearchRowPage(
                        rowId = rowId,
                        page = nextPage,
                        cloudBaseUrl = store.cloudBaseUrl.value,
                        prefs = prefs,
                        existingKeys = existingKeys,
                        filterType = _searchFilterType.value,
                    )
                }.getOrDefault(emptyList())
                if (added.isNotEmpty()) {
                    preSearchRowPages[rowId] = nextPage
                    val updatedRows = _preSearchRows.value.map { r ->
                        if (r.id == rowId) {
                            r.copy(items = (r.items + added).distinctBy { "${it.type}:${it.canonicalKey()}" })
                        } else {
                            r
                        }
                    }
                    _preSearchRows.value = updatedRows
                    _preSearchItems.value = updatedRows.flatMap { it.items }.distinctBy { "${it.type}:${it.canonicalKey()}" }
                }
            } finally {
                loadingMorePreSearchRows.remove(rowId)
            }
        }
    }

    fun reshuffleSimklRecommendations() {
        simklManager.reshuffleRecommendations()
    }

    fun updateUserPreferences(prefs: UserPreferences) {
        scope.launch {
            val prevPrefs = activeProfileState.value.preferences
            val prevLang = prevPrefs.contentLanguage
            val tmdbLangChanged = !prevPrefs.tmdbLanguageTag().equals(prefs.tmdbLanguageTag(), ignoreCase = true) ||
                !prevPrefs.uiLanguage.equals(prefs.uiLanguage, ignoreCase = true)
            store.updateUserPreferences(prefs)
            if (!prefs.contentLanguage.equals(prevLang, ignoreCase = true)) {
                val iso3 = if (prefs.contentLanguage.equals("fr", ignoreCase = true)) "fre" else "eng"
                val curPlayer = activeProfileState.value.playerSettings
                store.updatePlayerSettings(
                    curPlayer.copy(
                        preferredAudioLang = iso3,
                        preferredSubLang = iso3,
                    ),
                )
            }
            if (tmdbLangChanged) {
                sourceManager.clearLanguageCaches()
                tmdbCatalog.clearLanguageCaches()
                lastTmdbSearchKey = null
                lastAiQuery = ""
                lastAiRawResults = emptyList()
                _aiSearchBanner.value = null
            }
            val curTab = _selectedTab.value
            val hidden = (curTab == NavTab.MOVIES && !prefs.isCategoryEnabled(ContentCategory.MOVIES)) ||
                (curTab == NavTab.SHOWS && !prefs.isCategoryEnabled(ContentCategory.TV_SERIES)) ||
                (curTab == NavTab.ANIME && !prefs.isCategoryEnabled(ContentCategory.ANIME)) ||
                (curTab == NavTab.DOCUMENTARY && !prefs.isCategoryEnabled(ContentCategory.DOCUMENTARY)) ||
                (curTab == NavTab.LIVE_SPORTS && !prefs.isCategoryEnabled(ContentCategory.LIVE_SPORTS))
            if (hidden) _selectedTab.value = NavTab.HOME
            if (!prefs.showQuebecFilmsFilter && _discoverUiState.value.quebecOnly) {
                val curDisc = _discoverUiState.value
                _discoverUiState.value = curDisc.copy(quebecOnly = false)
                _discoverItems.value = emptyList()
            }
            clearTransientBrowseCaches()
            _categoryRowsByCategory.value = emptyMap()
            _discoverItems.value = emptyList()
            _preSearchRows.value = emptyList()
            _preSearchItems.value = emptyList()
            val lib = _libraryUiState.value
            if ((lib.typeFilter == LibraryTypeFilter.ANIME && !prefs.isCategoryEnabled(ContentCategory.ANIME)) ||
                (lib.typeFilter == LibraryTypeFilter.DOCUMENTARIES && !prefs.isCategoryEnabled(ContentCategory.DOCUMENTARY))
            ) {
                _libraryUiState.value = lib.copy(typeFilter = LibraryTypeFilter.MOVIES)
            }
            scheduleCloudBackup()
            refreshHome()
            if (_selectedTab.value == NavTab.DISCOVER) {
                ensureDiscoverLoaded()
            }
            val activeDetailDest = _destination.value as? AppDestination.Detail
            if (tmdbLangChanged && activeDetailDest != null) {
                openDetail(activeDetailDest.item)
            }
        }
    }

    private fun isUiFrench(): Boolean =
        activeProfileState.value.preferences.uiLanguage.equals("fr", ignoreCase = true)

    fun resetAllSettings() {
        scope.launch {
            val wasFrench = isUiFrench()
            store.resetAllSettings()
            _categoryRowsByCategory.value = emptyMap()
            _discoverItems.value = emptyList()
            _preSearchRows.value = emptyList()
            _preSearchItems.value = emptyList()
            scheduleCloudBackup()
            _statusBanner.value = if (wasFrench) {
                "Tous les paramètres ont été réinitialisés"
            } else {
                "All settings restored to defaults"
            }
            refreshHome()
            if (_selectedTab.value == NavTab.DISCOVER) {
                ensureDiscoverLoaded()
            }
        }
    }

    fun advanceOnboardingToSimklStep() {
        _onboardingUi.value = _onboardingUi.value.copy(step = OnboardingUiState.STEP_SIMKL)
    }

    fun completeOnboardingAvatarStep(avatarId: String) {
        val resolvedId = ProfileAvatarCatalog.resolveOrDefault(avatarId)
        val cur = _onboardingUi.value
        val activeProfile = activeProfileState.value.profile
        scope.launch {
            if (activeProfile.id != LocalProfileStore.SIGNED_OUT_GUEST_ID) {
                store.updateProfileAvatar(profileId = activeProfile.id, avatarId = resolvedId)
                scheduleCloudBackup()
            }
            if (cur.isAdminSetup) {
                store.markOnboardingCompleted()
                _onboardingUi.value = OnboardingUiState(active = false)
                if (cur.adminRestoredProfile) {
                    selectTab(NavTab.HOME)
                } else {
                    openSettingsSection("ADMIN")
                }
                refreshHome()
            } else {
                _onboardingUi.value = cur.copy(
                    step = OnboardingUiState.STEP_PREFERENCES,
                    activatedAvatarId = resolvedId,
                )
            }
        }
    }

    private suspend fun refreshRuntimeConfigSilent() {
        val baseUrl = store.cloudBaseUrl.value
        val token = activeCloudSessionToken()
        if (baseUrl.isBlank() || token.isBlank()) return
        val cfg = cloudClient.fetchRuntimeConfig(baseUrl, token)
        if (cfg.success) {
            _streamRoutingMode.value = cfg.streamRoutingMode
            _runtimeSportsAddons.value = cfg.sportsAddons
        }
    }

    private fun activeCloudSessionToken(): String {
        val pid = activeProfileState.value.profile.id
        return secretStore.getSecret(cloudSessionKey(pid)).ifBlank {
            secretStore.getSecret(KEY_ADMIN_TOKEN)
        }
    }

    private suspend fun maybeProxyStream(stream: StreamSource): StreamSource {
        if (_streamRoutingMode.value != "proxied") return stream
        val baseUrl = store.cloudBaseUrl.value
        val token = activeCloudSessionToken()
        if (baseUrl.isBlank() || token.isBlank()) return stream
        val kind = if (stream.isLive) "sports" else "torbox"
        val signed = cloudClient.signProxiedStreamUrl(
            rawBaseUrl = baseUrl,
            sessionToken = token,
            streamUrl = stream.url,
            kind = kind,
            headers = stream.headers,
        )
        return if (signed.success && signed.proxiedUrl.isNotBlank()) {
            stream.copy(url = signed.proxiedUrl, headers = emptyMap())
        } else {
            stream
        }
    }

    suspend fun enrichHeroItem(item: MediaItem): MediaItem =
        sourceManager.enrichItem(
            configs = activeProfileState.value.sources,
            item = item,
            langTag = activeProfileState.value.preferences.tmdbLanguageTag(),
        )

    fun loadCatalog(mediaType: MediaType, genre: String? = null) {
        scope.launch {
            _catalogLoading.value = true
            _catalogItems.value = sourceManager.loadCatalogItems(
                configs = activeProfileState.value.sources,
                mediaType = mediaType,
                genre = genre,
                langTag = activeProfileState.value.preferences.tmdbLanguageTag(),
            )
            _catalogLoading.value = false
        }
    }

    fun updateSearchQuery(query: String, mediaType: MediaType? = null) {
        val prevFilter = _searchFilterType.value
        val trimmed = query.trim()
        _searchQuery.value = query
        _searchFilterType.value = mediaType

        // If user only toggled All/Movies/Shows while viewing active AI results for this same query,
        // filter those AI results locally without re-calling Gemini.
        if (trimmed.isNotEmpty() && trimmed == lastAiQuery && _aiSearchBanner.value != null && lastAiRawResults.isNotEmpty()) {
            searchJob?.cancel()
            _searchLoading.value = false
            _searchResults.value = if (mediaType == null) {
                lastAiRawResults
            } else {
                lastAiRawResults.filter { it.type == mediaType }
            }
            return
        }

        // Live typing uses fast standard search first (ZERO per-keystroke AI calls).
        // Only if the user pauses typing and standard search returned 0/weak matches
        // (e.g., missing letters / typos) or a natural-language query do we auto-fallback to AI.
        searchJob?.cancel()
        aiSearchJob?.cancel()
        inFlightAiKey = null
        val seq = ++searchSequence
        _aiSearchLoading.value = false
        _aiSearchBanner.value = null
        lastAiQuery = ""
        lastAiRawResults = emptyList()

        if (trimmed.length < 2) {
            lastTmdbSearchKey = null
            _searchResults.value = emptyList()
            _searchLoading.value = false
            if (prevFilter != mediaType || _preSearchRows.value.isEmpty()) {
                refreshPreSearch(filterTypeOverride = mediaType)
            }
            return
        }
        val startedAtMs = currentTimeMillis()
        searchJob = scope.launch {
            _searchLoading.value = true
            val merged = fetchStandardSearchResults(trimmed, mediaType)
            if (seq != searchSequence) return@launch
            lastTmdbSearchKey = trimmed to mediaType

            val shouldAutoAi = HybridSearchHeuristics.shouldAutoTriggerAiAfterTyping(trimmed, merged)
            if (!shouldAutoAi) {
                if (aiDisplayedForSequence != seq) {
                    _searchResults.value = merged
                    _searchLoading.value = false
                }
                return@launch
            }

            // Standard search had empty or unrelated results (or natural-language query).
            // Wait only the remaining portion of the 750ms idle settle window so fast typing
            // cancels before Gemini is ever called, then seamlessly trigger AI search.
            val elapsedMs = (currentTimeMillis() - startedAtMs).coerceAtLeast(0L)
            val remainingIdleMs = (750L - elapsedMs).coerceAtLeast(0L)
            if (merged.isNotEmpty() && aiDisplayedForSequence != seq) {
                _searchResults.value = merged
                _searchLoading.value = false
            }
            if (remainingIdleMs > 0L) {
                delay(remainingIdleMs)
            }
            if (seq != searchSequence) return@launch

            if (merged.isEmpty() && aiDisplayedForSequence != seq) {
                // Set AI loading synchronously before clearing standard loading to avoid "No matches" flicker.
                _aiSearchLoading.value = true
                _searchResults.value = emptyList()
                _searchLoading.value = false
            }
            inFlightAiKey = trimmed to mediaType
            aiSearchJob = scope.launch {
                runAiSearch(trimmed, mediaType, seq)
            }
        }
    }

    /**
     * Explicit Search submit (Enter / Search / Done) or explicit AI Search pill click.
     * Triggers /search/ai immediately (no idle wait) when:
     *  - forceAi == true (user tapped the AI Search pill), OR
     *  - the submitted query is natural-language / similarity (4+ words or EN/FR discovery terms), OR
     *  - standard search returned 0 or weak/unrelated matches (typo / missing-letter recovery).
     */
    fun submitSearch(
        query: String,
        mediaType: MediaType? = _searchFilterType.value,
        forceAi: Boolean = false,
    ) {
        val trimmed = query.trim()
        _searchQuery.value = query
        _searchFilterType.value = mediaType

        if (trimmed.length < 2) {
            updateSearchQuery(query, mediaType)
            return
        }

        // If auto-AI is already running or already displayed for this exact query, don't cancel/re-call Gemini.
        if (!forceAi) {
            if (aiSearchJob?.isActive == true && inFlightAiKey == (trimmed to mediaType)) {
                return
            }
            if (trimmed == lastAiQuery && _aiSearchBanner.value != null && lastAiRawResults.isNotEmpty()) {
                _searchLoading.value = false
                _searchResults.value = if (mediaType == null) {
                    lastAiRawResults
                } else {
                    lastAiRawResults.filter { it.type == mediaType }
                }
                return
            }
        }

        aiSearchJob?.cancel()
        inFlightAiKey = null
        val seq = ++searchSequence

        if (forceAi) {
            searchJob?.cancel()
            _searchLoading.value = false
            _aiSearchBanner.value = null
            inFlightAiKey = trimmed to mediaType
            aiSearchJob = scope.launch {
                runAiSearch(trimmed, mediaType, seq)
            }
            return
        }

        val isNaturalLanguage = HybridSearchHeuristics.isNaturalLanguageOrDiscoveryQuery(trimmed)
        if (isNaturalLanguage) {
            // Keep fast standard search running as non-blocking fallback while AI search executes
            val alreadySettled = lastTmdbSearchKey == (trimmed to mediaType) && !_searchLoading.value
            if (!alreadySettled) {
                searchJob?.cancel()
                searchJob = scope.launch {
                    val merged = fetchStandardSearchResults(trimmed, mediaType)
                    if (seq == searchSequence && aiDisplayedForSequence != seq) {
                        lastTmdbSearchKey = trimmed to mediaType
                        _searchResults.value = merged
                        _searchLoading.value = false
                    }
                }
            }
            inFlightAiKey = trimmed to mediaType
            aiSearchJob = scope.launch {
                runAiSearch(trimmed, mediaType, seq)
            }
            return
        }

        // Standard title query on explicit submit: check standard results first and call AI immediately if empty/weak
        val alreadySettled = lastTmdbSearchKey == (trimmed to mediaType) && !_searchLoading.value
        if (alreadySettled) {
            searchJob?.cancel()
            val currentResults = _searchResults.value
            if (HybridSearchHeuristics.areTmdbResultsWeakForQuery(trimmed, currentResults)) {
                inFlightAiKey = trimmed to mediaType
                aiSearchJob = scope.launch {
                    runAiSearch(trimmed, mediaType, seq)
                }
            }
            return
        }

        searchJob?.cancel()
        searchJob = scope.launch {
            _searchLoading.value = true
            val merged = fetchStandardSearchResults(trimmed, mediaType)
            if (seq != searchSequence) return@launch
            lastTmdbSearchKey = trimmed to mediaType
            val weak = HybridSearchHeuristics.areTmdbResultsWeakForQuery(trimmed, merged)
            if (weak) {
                if (merged.isEmpty() && aiDisplayedForSequence != seq) {
                    _aiSearchLoading.value = true
                }
                if (aiDisplayedForSequence != seq) {
                    _searchResults.value = merged
                }
                _searchLoading.value = false
                inFlightAiKey = trimmed to mediaType
                aiSearchJob = scope.launch {
                    runAiSearch(trimmed, mediaType, seq)
                }
            } else {
                if (aiDisplayedForSequence != seq) {
                    _searchResults.value = merged
                }
                _searchLoading.value = false
            }
        }
    }

    private suspend fun fetchStandardSearchResults(
        q: String,
        mediaType: MediaType?,
    ): List<MediaItem> = coroutineScope {
        val prefs = activeProfileState.value.preferences
        val preferLocalizedTmdbFirst = prefs.tmdbLanguageTag().startsWith("fr", ignoreCase = true)
        val tmdbDef = async {
            runCatching {
                tmdbCatalog.searchLocalized(
                    cloudBaseUrl = cloudBaseUrl.value,
                    query = q,
                    mediaType = mediaType,
                    prefs = prefs,
                )
            }.getOrDefault(emptyList())
        }
        val coreDef = async {
            runCatching {
                sourceManager.searchAll(
                    configs = activeProfileState.value.sources,
                    query = q,
                    mediaType = mediaType,
                    langTag = prefs.tmdbLanguageTag(),
                )
            }.getOrDefault(emptyList())
        }
        val animeDef = async {
            runCatching { aniListProvider.searchAnime(q, limit = 14) }.getOrDefault(emptyList())
        }
        val tmdbHits = tmdbDef.await().filterNot { it.item.isLiveEvent }
        val core = coreDef.await().filterNot { it.isLiveEvent }
        val anime = animeDef.await().filter { !it.isLiveEvent && (mediaType == null || it.type == mediaType) }
        // Strict Live Sports isolation: Live Sports never appears in global Search
        mergeStandardSearchResults(
            tmdbHits = tmdbHits,
            core = core,
            anime = anime,
            preferLocalizedTmdbFirst = preferLocalizedTmdbFirst,
        )
    }

    private fun mergeStandardSearchResults(
        tmdbHits: List<TmdbCatalogProvider.LocalizedSearchHit>,
        core: List<MediaItem>,
        anime: List<MediaItem>,
        preferLocalizedTmdbFirst: Boolean,
    ): List<MediaItem> {
        fun normKey(title: String): String =
            HybridSearchHeuristics.foldAccentsLower(title).replace(Regex("[^a-z0-9]"), "")

        fun findMatchingIndex(
            list: List<MediaItem>,
            origTitles: Map<Int, String?>,
            candidate: MediaItem,
            candidateOrigTitle: String? = null,
        ): Int {
            val candImdb = candidate.imdbId?.takeIf { it.isNotBlank() }
            val candTmdb = candidate.tmdbId?.takeIf { it.isNotBlank() }
            val candTitles = buildSet {
                val n1 = normKey(candidate.title)
                if (n1.isNotEmpty()) add(n1)
                candidateOrigTitle?.let { ot ->
                    val n2 = normKey(ot)
                    if (n2.isNotEmpty()) add(n2)
                }
            }
            for (i in list.indices) {
                val existing = list[i]
                if (existing.type != candidate.type) continue
                if (candImdb != null && existing.imdbId == candImdb) return i
                if (candTmdb != null && existing.tmdbId == candTmdb) return i
                if (existing.canonicalKey() == candidate.canonicalKey()) return i
                val yearClose = existing.year == null || candidate.year == null ||
                    kotlin.math.abs(existing.year - candidate.year) <= 1
                if (yearClose && candTitles.isNotEmpty()) {
                    val existNorm = normKey(existing.title)
                    if (existNorm in candTitles) return i
                    val existOrigNorm = origTitles[i]?.let { normKey(it) }
                    if (!existOrigNorm.isNullOrEmpty() && existOrigNorm in candTitles) return i
                }
            }
            return -1
        }

        val merged = ArrayList<MediaItem>()
        val origTitlesByIndex = HashMap<Int, String?>()

        if (preferLocalizedTmdbFirst) {
            // French mode: put localized TMDB hits first so French title searches surface French cards at #1,
            // and merge IMDb/Stremio metadata (imdbId, rating, logo) onto matching cards without duplicating.
            for (hit in tmdbHits) {
                val idx = findMatchingIndex(merged, origTitlesByIndex, hit.item, hit.originalTitle)
                if (idx < 0) {
                    origTitlesByIndex[merged.size] = hit.originalTitle
                    merged.add(hit.item)
                }
            }
            for (item in core + anime) {
                val idx = findMatchingIndex(merged, origTitlesByIndex, item)
                if (idx >= 0) {
                    val existing = merged[idx]
                    merged[idx] = existing.copy(
                        imdbId = existing.imdbId ?: item.imdbId,
                        tmdbId = existing.tmdbId ?: item.tmdbId,
                        rating = existing.rating?.takeIf { it > 0.0 } ?: item.rating,
                        logoUrl = existing.logoUrl?.takeIf { it.isNotBlank() } ?: item.logoUrl,
                        posterUrl = existing.posterUrl?.takeIf { it.isNotBlank() } ?: item.posterUrl,
                        backdropUrl = existing.backdropUrl?.takeIf { it.isNotBlank() } ?: item.backdropUrl,
                        overview = existing.overview.ifBlank { item.overview },
                    )
                } else {
                    merged.add(item)
                }
            }
        } else {
            // English mode: preserve IMDb/Stremio popularity ranking first and blend unique TMDB/anime hits cleanly.
            for (item in core) {
                val idx = findMatchingIndex(merged, origTitlesByIndex, item)
                if (idx < 0) merged.add(item)
            }
            for (hit in tmdbHits) {
                val idx = findMatchingIndex(merged, origTitlesByIndex, hit.item, hit.originalTitle)
                if (idx >= 0) {
                    val existing = merged[idx]
                    merged[idx] = existing.copy(
                        tmdbId = existing.tmdbId ?: hit.item.tmdbId,
                        posterUrl = existing.posterUrl?.takeIf { it.isNotBlank() } ?: hit.item.posterUrl,
                        backdropUrl = existing.backdropUrl?.takeIf { it.isNotBlank() } ?: hit.item.backdropUrl,
                        overview = existing.overview.ifBlank { hit.item.overview },
                    )
                } else {
                    origTitlesByIndex[merged.size] = hit.originalTitle
                    merged.add(hit.item)
                }
            }
            for (item in anime) {
                val idx = findMatchingIndex(merged, origTitlesByIndex, item)
                if (idx < 0) merged.add(item)
            }
        }
        return merged.distinctBy { "${it.type}:${it.canonicalKey()}" }
    }

    private suspend fun runAiSearch(
        query: String,
        mediaType: MediaType?,
        seq: Long,
    ) {
        val cleanQuery = query.trim().take(160)
        if (cleanQuery.length < 2) return
        val prefs = activeProfileState.value.preferences
        val lang = if (prefs.tmdbLanguageTag().startsWith("fr", ignoreCase = true)) "fr" else "en"
        _aiSearchLoading.value = true
        try {
            val aiRes = cloudClient.searchAi(
                rawBaseUrl = cloudBaseUrl.value,
                query = cleanQuery,
                lang = lang,
            )
            if (seq != searchSequence) return
            // Strict Live Sports isolation: never inject Live Sports into AI Search results
            val cleanAll = aiRes.results
                .filterNot { it.isLiveEvent }
                .distinctBy { "${it.type}:${it.canonicalKey()}" }
            if (!aiRes.fallback && cleanAll.isNotEmpty()) {
                lastAiQuery = cleanQuery
                lastAiRawResults = cleanAll
                val filtered = if (mediaType == null) {
                    cleanAll
                } else {
                    cleanAll.filter { it.type == mediaType }
                }
                aiDisplayedForSequence = seq
                _searchLoading.value = false
                _searchResults.value = filtered
                _aiSearchBanner.value = AiSearchBannerState(
                    mode = aiRes.mode,
                    query = cleanQuery,
                    correctedQuery = aiRes.correctedQuery,
                )
            }
        } finally {
            if (seq == searchSequence) {
                _aiSearchLoading.value = false
                inFlightAiKey = null
            }
        }
    }

    fun openDetail(item: MediaItem) {
        if (item.isLiveEvent) {
            scope.launch {
                val streams = fetchLiveEventStreams(item)
                if (streams.isNotEmpty()) {
                    startPlaybackWithStream(item, null, streams.first(), streams, 0, 0, "")
                } else {
                    _statusBanner.value = if (isUiFrench()) {
                        "Aucun flux en direct disponible pour ${item.title}"
                    } else {
                        "No live streams returned for ${item.title}"
                    }
                }
            }
            return
        }
        val cur = _destination.value
        if (cur !is AppDestination.Detail) {
            destinationBackStack.addLast(cur)
        }
        detailLoadJob?.cancel()
        detailSeasonsJob?.cancel()
        detailStreamsJob?.cancel()
        val prefsSnapshot = activeProfileState.value.preferences
        val detailCacheKey = "${item.type}:${item.canonicalKey()}:${prefsSnapshot.tmdbLanguageTag()}"
        val cachedDetail = detailCache[detailCacheKey]?.takeIf {
            (currentTimeMillis() - it.cachedAtMs) < DETAIL_CACHE_TTL_MS
        }?.value
        _detailState.value = cachedDetail ?: MediaDetail(item = item)
        _detailReturnFocusTarget.value = null
        _loadedStreams.value = emptyList()
        _detailTorBoxChecked.value = false
        _detailTorBoxUnavailable.value = false
        _detailAvailableLanguages.value = AvailableLanguagesInfo()
        _destination.value = AppDestination.Detail(item)
        detailLoadJob = scope.launch {
            val prefs = activeProfileState.value.preferences
            val isFrenchMeta = prefs.tmdbLanguageTag().startsWith("fr", ignoreCase = true)
            val loaded: MediaDetail = if (cachedDetail != null) {
                _detailLoading.value = false
                cachedDetail
            } else {
                _detailLoading.value = true
                try {
                    val preFrOverlayDef = if (
                        isFrenchMeta &&
                        (!item.tmdbId.isNullOrBlank() || item.id.startsWith("tmdb:") || !item.imdbId.isNullOrBlank())
                    ) {
                        async {
                            runCatching {
                                tmdbCatalog.fetchLocalizedDetailOverlay(cloudBaseUrl.value, item, prefs)
                            }.getOrNull()
                        }
                    } else {
                        null
                    }
                    val rawLoaded = sourceManager.loadDetail(
                        configs = activeProfileState.value.sources,
                        item = item,
                        langTag = prefs.tmdbLanguageTag(),
                    )
                    val frOverlay = preFrOverlayDef?.await() ?: if (isFrenchMeta) {
                        runCatching {
                            tmdbCatalog.fetchLocalizedDetailOverlay(cloudBaseUrl.value, rawLoaded.item, prefs)
                        }.getOrNull()
                    } else {
                        null
                    }
                    val resolved = if (frOverlay != null) {
                        rawLoaded.copy(
                            item = rawLoaded.item.copy(
                                title = frOverlay.title ?: rawLoaded.item.title,
                                overview = frOverlay.overview ?: rawLoaded.item.overview,
                                tmdbId = rawLoaded.item.tmdbId ?: frOverlay.tmdbId,
                            ),
                        )
                    } else {
                        rawLoaded
                    }
                    if (detailCache.size >= MAX_DETAIL_CACHE_ENTRIES) {
                        detailCache.keys.firstOrNull()?.let { detailCache.remove(it) }
                    }
                    detailCache[detailCacheKey] = TimedCacheEntry(resolved, currentTimeMillis())
                    _detailState.value = resolved
                    resolved
                } finally {
                    _detailLoading.value = false
                }
            }

            // Background French localization for TV season names and episode titles/overviews
            val resolvedTmdbId = loaded.item.tmdbId
            if (isFrenchMeta && loaded.item.type == MediaType.SERIES && loaded.seasons.isNotEmpty() && !resolvedTmdbId.isNullOrBlank()) {
                val targetCanonicalKey = loaded.item.canonicalKey()
                val preferredSeason = ShowProgressResolver.resolve(
                    detail = loaded,
                    allProgress = activeProfileState.value.progress,
                    watchedIndex = combinedWatchedIndex(),
                ).activeSeasonNumber
                detailSeasonsJob?.cancel()
                detailSeasonsJob = scope.launch {
                    val localizedSeasons = runCatching {
                        tmdbCatalog.localizeSeasons(
                            cloudBaseUrl = cloudBaseUrl.value,
                            tmdbId = resolvedTmdbId,
                            seasons = loaded.seasons,
                            prefs = prefs,
                            preferredSeasonNumber = preferredSeason,
                        )
                    }.getOrNull()
                    if (localizedSeasons != null && _detailState.value?.item?.canonicalKey() == targetCanonicalKey) {
                        val updated = _detailState.value?.copy(seasons = localizedSeasons)
                        if (updated != null) {
                            _detailState.value = updated
                            detailCache[detailCacheKey] = TimedCacheEntry(updated, currentTimeMillis())
                        }
                    }
                }
            }

            val sources = activeProfileState.value.sources
            val hasStreamSources = hasActiveTorBox() || sources.any {
                it.enabled && (it.type == SourceType.JELLYFIN || (it.type == SourceType.STREMIO_ADDON && !LocalProfileStore.isBuiltInCatalogSource(it)))
            }
            if (hasStreamSources) {
                _streamsLoading.value = true
                try {
                    val resolvedProgress = ShowProgressResolver.resolve(
                        detail = loaded,
                        allProgress = activeProfileState.value.progress,
                        watchedIndex = combinedWatchedIndex(),
                    )
                    val firstEp = loaded.seasons.firstOrNull { it.number > 0 && it.episodes.isNotEmpty() }?.episodes?.firstOrNull()
                        ?: loaded.seasons.firstOrNull { it.episodes.isNotEmpty() }?.episodes?.firstOrNull()
                    val s = if (loaded.item.type == MediaType.SERIES) {
                        resolvedProgress.targetSeason.takeIf { it > 0 } ?: (firstEp?.season ?: 1)
                    } else {
                        0
                    }
                    val e = if (loaded.item.type == MediaType.SERIES) {
                        resolvedProgress.targetEpisode.takeIf { it > 0 } ?: (firstEp?.episode ?: 1)
                    } else {
                        0
                    }
                    val preferredLang = activeProfileState.value.preferences.contentLanguage
                    val rawStreams = runCatching {
                        sourceManager.loadStreams(sources, loaded.item, s, e)
                    }.getOrDefault(emptyList())
                    val rankedStreams = TorBoxProvider.rankStreams(rawStreams, preferredLanguage = preferredLang)
                    if (_detailState.value?.item?.canonicalKey() == loaded.item.canonicalKey()) {
                        _loadedStreams.value = rankedStreams
                        _detailAvailableLanguages.value = StreamMetadataParser.detectAvailableLanguages(rankedStreams, loaded.item)
                        if (hasActiveTorBox()) {
                            _detailTorBoxChecked.value = true
                            _detailTorBoxUnavailable.value = rankedStreams.none { it.isDirectPlayable }
                        }
                    }
                } finally {
                    _streamsLoading.value = false
                }
            }
        }
    }

    fun consumeDetailReturnFocusTarget() {
        _detailReturnFocusTarget.value = null
    }

    fun openExternalUrl(url: String): Boolean {
        val clean = url.trim()
        if (clean.isBlank()) return false
        return runCatching { platformUpdater.openExternalUrl(clean) }.getOrDefault(false)
    }

    fun openEpisodeRatings(detail: MediaDetail) {
        if (detail.item.type != MediaType.SERIES) return
        val item = detail.item
        val idParam = item.tmdbId?.takeIf { it.isNotBlank() }
            ?: item.id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")
            ?: item.imdbId?.takeIf { it.startsWith("tt") }
            ?: item.id.takeIf { it.startsWith("tt") }
            ?: ""
        val cacheKey = idParam.ifBlank { item.canonicalKey() }

        episodeRatingsJob?.cancel()
        _destination.value = AppDestination.EpisodeRatings(detail)

        val cached = episodeRatingsCache[cacheKey]
        if (cached != null) {
            _episodeRatingsState.value = cached
            _episodeRatingsLoading.value = false
            return
        }

        if (idParam.isBlank()) {
            val empty = SeriesGraphShowRatings(notFound = true)
            _episodeRatingsState.value = empty
            _episodeRatingsLoading.value = false
            return
        }

        _episodeRatingsState.value = null
        _episodeRatingsLoading.value = true
        episodeRatingsJob = scope.launch {
            val result = cloudClient.fetchSeriesGraphRatings(
                rawBaseUrl = cloudBaseUrl.value,
                idParam = idParam,
            )
            if (!result.notFound || result.episodes.isNotEmpty()) {
                episodeRatingsCache[cacheKey] = result
            } else {
                // Also cache clean notFound for this session so reopening is instant
                episodeRatingsCache[cacheKey] = result
            }
            if ((_destination.value as? AppDestination.EpisodeRatings)?.detail?.item?.canonicalKey() == item.canonicalKey()) {
                _episodeRatingsState.value = result
                _episodeRatingsLoading.value = false
            }
        }
    }

    private fun isPlaybackLaunchInFlight(): Boolean {
        val cur = _playbackLaunch.value
        return cur != null && cur.stage != PlaybackLaunchStage.ERROR
    }

    private fun isLaunchStillCurrent(reqId: Long): Boolean =
        playbackLaunchSeq == reqId && _playbackLaunch.value?.requestId == reqId

    private fun beginPlaybackLaunch(
        item: MediaItem,
        season: Int,
        episode: Int,
        episodeTitle: String,
        initialStage: PlaybackLaunchStage,
        qualityLabel: String? = null,
        onRetry: () -> Unit,
    ): Long {
        playbackLaunchJob?.cancel()
        playbackLaunchJob = null
        if (preLaunchDestination == null) {
            preLaunchDestination = _destination.value.takeUnless { it is AppDestination.Player }
                ?: AppDestination.Detail(item)
        }
        val reqId = ++playbackLaunchSeq
        pendingPlaybackRetry = onRetry
        _playbackLaunch.value = PlaybackLaunchState(
            requestId = reqId,
            item = item,
            title = item.title,
            backdropUrl = item.backdropUrl ?: item.posterUrl,
            season = season,
            episode = episode,
            episodeTitle = episodeTitle,
            stage = initialStage,
            qualityLabel = qualityLabel,
        )
        return reqId
    }

    private fun updatePlaybackLaunch(
        reqId: Long,
        transform: (PlaybackLaunchState) -> PlaybackLaunchState,
    ): Boolean {
        val cur = _playbackLaunch.value
        if (playbackLaunchSeq != reqId || cur == null || cur.requestId != reqId) return false
        _playbackLaunch.value = transform(cur)
        return true
    }

    fun cancelPlaybackLaunch() {
        playbackLaunchSeq++
        playbackLaunchJob?.cancel()
        playbackLaunchJob = null
        _streamsLoading.value = false
        pendingPlaybackRetry = null
        val prevDest = preLaunchDestination
        preLaunchDestination = null
        _playbackLaunch.value = null
        if (_destination.value is AppDestination.Player) {
            _destination.value = prevDest ?: AppDestination.Browse
        }
    }

    fun retryPlaybackLaunch() {
        val retry = pendingPlaybackRetry ?: return
        retry()
    }

    fun onPlaybackFirstFrameRendered() {
        val cur = _playbackLaunch.value ?: return
        if (cur.stage == PlaybackLaunchStage.BUFFERING_VIDEO) {
            _playbackLaunch.value = null
            preLaunchDestination = null
            pendingPlaybackRetry = null
        }
    }

    fun resumeFromProgress(wp: WatchProgress) {
        if (isPlaybackLaunchInFlight()) return
        val item = MediaItem(
            id = wp.canonicalId,
            sourceId = wp.sourceId.ifBlank { LocalProfileStore.BUILTIN_TMDB_SOURCE_ID },
            type = wp.mediaType,
            title = wp.title,
            posterUrl = wp.posterUrl,
            backdropUrl = wp.backdropUrl,
            imdbId = wp.canonicalId.takeIf { it.startsWith("tt") } ?: wp.imdbId,
            tmdbId = wp.tmdbId,
        )
        val reqId = beginPlaybackLaunch(
            item = item,
            season = wp.season,
            episode = wp.episode,
            episodeTitle = wp.episodeTitle,
            initialStage = PlaybackLaunchStage.FINDING_STREAMS,
            onRetry = { resumeFromProgress(wp) },
        )
        playbackLaunchJob = scope.launch {
            try {
                val detail = runCatching {
                    sourceManager.loadDetail(
                        configs = activeProfileState.value.sources,
                        item = item,
                        langTag = activeProfileState.value.preferences.tmdbLanguageTag(),
                    )
                }.getOrNull()
                if (!isLaunchStillCurrent(reqId)) return@launch
                if (detail != null) {
                    _detailState.value = detail
                    updatePlaybackLaunch(reqId) { st ->
                        st.copy(
                            item = detail.item,
                            title = detail.item.title.ifBlank { st.title },
                            backdropUrl = detail.item.backdropUrl ?: detail.item.posterUrl ?: st.backdropUrl,
                        )
                    }
                }
                resolveAndLaunchPlayback(
                    reqId = reqId,
                    item = detail?.item ?: item,
                    detail = detail,
                    season = wp.season,
                    episode = wp.episode,
                    episodeTitle = wp.episodeTitle,
                    startPositionMs = wp.positionMs,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _streamsLoading.value = false
                updatePlaybackLaunch(reqId) { st ->
                    st.copy(
                        stage = PlaybackLaunchStage.ERROR,
                        isErrorNoStreams = false,
                        errorMessage = t.message?.takeIf { it.isNotBlank() },
                        canRetry = true,
                    )
                }
            }
        }
    }

    fun fetchStreamsFor(item: MediaItem, season: Int, episode: Int) {
        detailStreamsJob?.cancel()
        detailStreamsJob = scope.launch {
            _streamsLoading.value = true
            try {
                val preferredLang = activeProfileState.value.preferences.contentLanguage
                val rawStreams = sourceManager.loadStreams(
                    configs = activeProfileState.value.sources,
                    item = item,
                    season = season,
                    episode = episode,
                )
                val ranked = TorBoxProvider.rankStreams(rawStreams, preferredLanguage = preferredLang)
                if (_detailState.value?.item?.canonicalKey() == item.canonicalKey()) {
                    _loadedStreams.value = ranked
                    if (ranked.isNotEmpty()) {
                        _detailAvailableLanguages.value = StreamMetadataParser.detectAvailableLanguages(ranked, item)
                    }
                }
            } finally {
                _streamsLoading.value = false
            }
        }
    }

    fun playItemWithBestOrPicker(
        item: MediaItem,
        detail: MediaDetail?,
        season: Int,
        episode: Int,
        episodeTitle: String,
        startPositionMs: Long = 0L,
    ) {
        if (isPlaybackLaunchInFlight()) return
        val reqId = beginPlaybackLaunch(
            item = item,
            season = season,
            episode = episode,
            episodeTitle = episodeTitle,
            initialStage = PlaybackLaunchStage.FINDING_STREAMS,
            onRetry = {
                playItemWithBestOrPicker(item, detail, season, episode, episodeTitle, startPositionMs)
            },
        )
        playbackLaunchJob = scope.launch {
            try {
                resolveAndLaunchPlayback(
                    reqId = reqId,
                    item = item,
                    detail = detail,
                    season = season,
                    episode = episode,
                    episodeTitle = episodeTitle,
                    startPositionMs = startPositionMs,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _streamsLoading.value = false
                updatePlaybackLaunch(reqId) { st ->
                    st.copy(
                        stage = PlaybackLaunchStage.ERROR,
                        isErrorNoStreams = false,
                        errorMessage = t.message?.takeIf { it.isNotBlank() },
                        canRetry = true,
                    )
                }
            }
        }
    }

    private suspend fun resolveAndLaunchPlayback(
        reqId: Long,
        item: MediaItem,
        detail: MediaDetail?,
        season: Int,
        episode: Int,
        episodeTitle: String,
        startPositionMs: Long,
    ) {
        _streamsLoading.value = true
        val sources = activeProfileState.value.sources

        // Always ensure TV series have full episode metadata loaded so the in-player Episodes menu works
        val resolvedDetail = if (item.type == MediaType.SERIES && (detail == null || detail.seasons.isEmpty())) {
            val cachedMatch = _detailState.value?.takeIf {
                it.item.canonicalKey() == item.canonicalKey() && it.seasons.isNotEmpty()
            }
            val loaded = cachedMatch ?: runCatching {
                sourceManager.loadDetail(sources, item, langTag = activeProfileState.value.preferences.tmdbLanguageTag())
            }.getOrNull()
            if (!isLaunchStillCurrent(reqId)) {
                _streamsLoading.value = false
                return
            }
            if (loaded != null) _detailState.value = loaded
            loaded ?: detail
        } else {
            detail
        }

        val resolvedItem = resolvedDetail?.item ?: item
        val firstEp = resolvedDetail?.seasons?.firstOrNull { it.episodes.isNotEmpty() }?.episodes?.firstOrNull()
        val resolvedSeason = when {
            resolvedItem.type != MediaType.SERIES -> 0
            season > 0 -> season
            firstEp != null -> firstEp.season
            else -> 1
        }
        val resolvedEpisode = when {
            resolvedItem.type != MediaType.SERIES -> 0
            episode > 0 -> episode
            firstEp != null -> firstEp.episode
            else -> 1
        }
        val resolvedEpTitle = episodeTitle.ifBlank {
            resolvedDetail?.seasons
                ?.firstOrNull { it.number == resolvedSeason }
                ?.episodes
                ?.firstOrNull { it.episode == resolvedEpisode }
                ?.title
                ?: ""
        }

        updatePlaybackLaunch(reqId) { st ->
            st.copy(
                item = resolvedItem,
                title = resolvedItem.title.ifBlank { st.title },
                backdropUrl = resolvedItem.backdropUrl ?: resolvedItem.posterUrl ?: st.backdropUrl,
                season = resolvedSeason,
                episode = resolvedEpisode,
                episodeTitle = resolvedEpTitle,
            )
        }

        val preferredLang = activeProfileState.value.preferences.contentLanguage
        val rawStreams = sourceManager.loadStreams(sources, resolvedItem, resolvedSeason, resolvedEpisode)
        val streams = TorBoxProvider.rankStreams(rawStreams, preferredLanguage = preferredLang)
        if (!isLaunchStillCurrent(reqId)) {
            _streamsLoading.value = false
            return
        }
        _loadedStreams.value = streams
        if (_detailState.value?.item?.canonicalKey() == resolvedItem.canonicalKey() && streams.isNotEmpty()) {
            _detailAvailableLanguages.value = StreamMetadataParser.detectAvailableLanguages(streams, resolvedItem)
        }
        _streamsLoading.value = false

        val playableStreams = streams.filter { it.isDirectPlayable }
        if (playableStreams.isEmpty()) {
            _detailTorBoxChecked.value = true
            _detailTorBoxUnavailable.value = true
            updatePlaybackLaunch(reqId) { st ->
                st.copy(
                    stage = PlaybackLaunchStage.ERROR,
                    isErrorNoStreams = true,
                    errorMessage = null,
                    canRetry = true,
                )
            }
            return
        }

        // Stage 2: Selecting best quality
        if (!updatePlaybackLaunch(reqId) { st ->
                st.copy(stage = PlaybackLaunchStage.SELECTING_QUALITY, qualityLabel = null)
            }
        ) return

        val preferredQ = activeProfileState.value.playerSettings.preferredQuality
        val effectivePreferredQ = if (deviceMaxVideoQuality == "1080p" && (
                preferredQ.isBlank() ||
                    preferredQ.equals("Auto", ignoreCase = true) ||
                    preferredQ.startsWith("Auto", ignoreCase = true) ||
                    StreamMetadataParser.normalizeQuality(preferredQ) == "4K"
                )
        ) {
            "1080p"
        } else {
            preferredQ
        }
        val candidateStreams = if (!deviceSupportsDolbyVision) {
            playableStreams.filterNot { s ->
                val hdr = s.hdrTag.uppercase()
                (hdr == "DV" || hdr == "DOLBY VISION") && !hdr.contains("HDR")
            }.ifEmpty { playableStreams }
        } else {
            playableStreams
        }
        val hwCandidateStreams = if (deviceMaxVideoQuality == "1080p") {
            candidateStreams.filterNot {
                StreamMetadataParser.normalizeQuality(it.qualityTag).equals("4K", ignoreCase = true)
            }.ifEmpty { candidateStreams }
        } else {
            candidateStreams
        }
        var rawBest = StreamMetadataParser.pickBestStreamForPreferredQuality(
            streams = hwCandidateStreams,
            preferredQuality = effectivePreferredQ,
            preferredLanguage = preferredLang,
        )
        // Optional TorBox 4K -> 1080p/720p transcode fallback ONLY when a title genuinely returns ONLY 4K streams
        // and the user or 1080p hardware device (e.g. Chromecast HD) requested 1080p or 720p.
        val normPrefQ = StreamMetadataParser.normalizeQuality(effectivePreferredQ)
        if (rawBest != null && (normPrefQ == "1080p" || normPrefQ == "720p")) {
            val hasNativeLower = candidateStreams.any {
                val q = StreamMetadataParser.normalizeQuality(it.qualityTag)
                q == normPrefQ || (normPrefQ == "1080p" && q == "720p")
            }
            if (!hasNativeLower && StreamMetadataParser.normalizeQuality(rawBest.qualityTag) == "4K") {
                val tbKey = getActiveTorBoxApiKey()
                val transcodeCand = candidateStreams.firstOrNull { it.torboxContainerId > 0L && it.torboxFileId > 0L }
                if (tbKey.isNotBlank() && transcodeCand != null) {
                    val tr = TorBoxProvider.requestTranscodedStream(
                        apiKey = tbKey,
                        cloudKind = transcodeCand.torboxCloudKind,
                        containerId = transcodeCand.torboxContainerId,
                        fileId = transcodeCand.torboxFileId,
                        targetQuality = normPrefQ,
                    )
                    if (!isLaunchStillCurrent(reqId)) return
                    if (!tr.url.isNullOrBlank()) {
                        rawBest = transcodeCand.copy(
                            id = "${transcodeCand.id}_transcode_$normPrefQ",
                            url = tr.url,
                            qualityTag = normPrefQ,
                            isHls = tr.url.contains(".m3u8", ignoreCase = true),
                            title = "TorBox · $normPrefQ",
                        )
                    } else {
                        // Graceful fallback to lowest-bitrate direct stream
                        rawBest = candidateStreams.minByOrNull {
                            TorBoxProvider.parseSizeGb(it.sizeTag) ?: Double.MAX_VALUE
                        } ?: rawBest
                    }
                }
            }
        }
        if (rawBest == null) {
            _detailTorBoxChecked.value = true
            _detailTorBoxUnavailable.value = true
            updatePlaybackLaunch(reqId) { st ->
                st.copy(
                    stage = PlaybackLaunchStage.ERROR,
                    isErrorNoStreams = true,
                    errorMessage = null,
                    canRetry = true,
                )
            }
            return
        }

        val chosenQuality = StreamMetadataParser.normalizeQuality(rawBest.qualityTag)
            .ifBlank { rawBest.qualityTag.ifBlank { null } }
        if (!updatePlaybackLaunch(reqId) { st ->
                st.copy(stage = PlaybackLaunchStage.SELECTING_QUALITY, qualityLabel = chosenQuality)
            }
        ) return

        val firstPlayable = maybeProxyStream(rawBest)

        val fetchedSubs = runCatching {
            sourceManager.loadExternalSubtitles(sources, resolvedItem, resolvedSeason, resolvedEpisode)
        }.getOrDefault(emptyList())
        if (!isLaunchStillCurrent(reqId)) return
        val subs = SubtitleLanguageFilter.filterAndSortExternalSubtitles(firstPlayable.externalSubtitles + fetchedSubs)

        val savedPos = if (startPositionMs > 0L) {
            startPositionMs
        } else {
            store.getProgressForItem(resolvedItem, resolvedSeason, resolvedEpisode)?.let {
                if (!it.completed && it.positionMs > 5_000L) it.positionMs else 0L
            } ?: 0L
        }

        // Stage 3: Buffering video (overlay remains visible until native player renders its first frame)
        if (!updatePlaybackLaunch(reqId) { st ->
                st.copy(stage = PlaybackLaunchStage.BUFFERING_VIDEO, qualityLabel = chosenQuality)
            }
        ) return

        playbackSessionSeq++
        _destination.value = AppDestination.Player(
            item = resolvedItem,
            detail = resolvedDetail,
            stream = firstPlayable,
            allStreams = streams,
            externalSubtitles = subs,
            season = resolvedSeason,
            episode = resolvedEpisode,
            episodeTitle = resolvedEpTitle,
            startPositionMs = savedPos,
        )
    }

    fun startPlaybackWithStream(
        item: MediaItem,
        detail: MediaDetail?,
        stream: StreamSource,
        allStreams: List<StreamSource>,
        season: Int,
        episode: Int,
        episodeTitle: String,
        startPositionMs: Long? = null,
    ) {
        if (!stream.isDirectPlayable) {
            _statusBanner.value = if (isUiFrench()) {
                "Les flux magnet/torrent nécessitent un module Debrid HTTP."
            } else {
                "Magnet/torrent streams require a Debrid HTTP addon."
            }
            return
        }
        val alreadyInPlayer = _destination.value is AppDestination.Player
        if (!alreadyInPlayer && isPlaybackLaunchInFlight()) return

        val chosenQuality = StreamMetadataParser.normalizeQuality(stream.qualityTag)
            .ifBlank { stream.qualityTag.ifBlank { null } }
        val reqId: Long? = if (!alreadyInPlayer) {
            beginPlaybackLaunch(
                item = item,
                season = season,
                episode = episode,
                episodeTitle = episodeTitle,
                initialStage = PlaybackLaunchStage.SELECTING_QUALITY,
                qualityLabel = chosenQuality,
                onRetry = {
                    startPlaybackWithStream(
                        item, detail, stream, allStreams, season, episode, episodeTitle, startPositionMs,
                    )
                },
            )
        } else {
            null
        }

        val job = scope.launch {
            try {
                val sources = activeProfileState.value.sources
                val resolvedDetail = if (item.type == MediaType.SERIES && (detail == null || detail.seasons.isEmpty())) {
                    _detailState.value?.takeIf {
                        it.item.canonicalKey() == item.canonicalKey() && it.seasons.isNotEmpty()
                    } ?: runCatching {
                        sourceManager.loadDetail(sources, item, langTag = activeProfileState.value.preferences.tmdbLanguageTag())
                    }.getOrNull() ?: detail
                } else {
                    detail
                }
                if (reqId != null && !isLaunchStillCurrent(reqId)) return@launch
                val subs = if (stream.isLive) {
                    SubtitleLanguageFilter.filterAndSortExternalSubtitles(stream.externalSubtitles)
                } else {
                    val external = runCatching {
                        sourceManager.loadExternalSubtitles(sources, item, season, episode)
                    }.getOrDefault(emptyList())
                    SubtitleLanguageFilter.filterAndSortExternalSubtitles(stream.externalSubtitles + external)
                }
                if (reqId != null && !isLaunchStillCurrent(reqId)) return@launch
                val effectiveStream = maybeProxyStream(stream)
                val pos = if (stream.isLive) 0L else {
                    startPositionMs ?: store.getProgressForItem(item, season, episode)?.let {
                        if (!it.completed && it.positionMs > 5_000L) it.positionMs else 0L
                    } ?: 0L
                }
                if (reqId != null) {
                    if (!updatePlaybackLaunch(reqId) { st ->
                            st.copy(stage = PlaybackLaunchStage.BUFFERING_VIDEO, qualityLabel = chosenQuality)
                        }
                    ) return@launch
                }
                if (!alreadyInPlayer) {
                    playbackSessionSeq++
                }
                _destination.value = AppDestination.Player(
                    item = item,
                    detail = resolvedDetail,
                    stream = effectiveStream,
                    allStreams = allStreams,
                    externalSubtitles = subs,
                    season = season,
                    episode = episode,
                    episodeTitle = episodeTitle,
                    startPositionMs = pos,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (reqId != null) {
                    updatePlaybackLaunch(reqId) { st ->
                        st.copy(
                            stage = PlaybackLaunchStage.ERROR,
                            isErrorNoStreams = false,
                            errorMessage = t.message?.takeIf { it.isNotBlank() },
                            canRetry = true,
                        )
                    }
                }
            }
        }
        if (reqId != null) {
            playbackLaunchJob = job
        }
    }

    fun playEpisode(detail: MediaDetail, ep: Episode) {
        playItemWithBestOrPicker(
            item = detail.item,
            detail = detail,
            season = ep.season,
            episode = ep.episode,
            episodeTitle = ep.title,
            startPositionMs = 0L,
        )
    }

    fun openTrailer(item: MediaItem, youtubeId: String, title: String = "${item.title} — Trailer") {
        val fromDetail = _destination.value is AppDestination.Detail
        _destination.value = AppDestination.Trailer(
            item = item,
            youtubeId = youtubeId,
            title = title,
            returnToDetail = fromDetail,
        )
    }

    fun navigateBack(): Boolean {
        if (_playbackLaunch.value != null) {
            cancelPlaybackLaunch()
            return true
        }
        if (_onboardingUi.value.active) {
            if (!_onboardingUi.value.isFirstLaunch && !_onboardingUi.value.loggedOut) {
                cancelOnboarding()
            }
            return true
        }
        return when (val cur = _destination.value) {
            is AppDestination.Player -> {
                _destination.value = AppDestination.Detail(cur.item)
                true
            }
            is AppDestination.Trailer -> {
                if (cur.returnToDetail) {
                    _destination.value = AppDestination.Detail(cur.item)
                } else {
                    val prev = destinationBackStack.removeLastOrNull() ?: AppDestination.Browse
                    _destination.value = prev
                    browseViewState.triggerFocusRestoreFor(pageKeyForDestination(prev))
                }
                true
            }
            is AppDestination.EpisodeRatings -> {
                episodeRatingsJob?.cancel()
                _detailReturnFocusTarget.value = "ratings"
                _destination.value = AppDestination.Detail(cur.detail.item)
                true
            }
            is AppDestination.Detail -> {
                clearDetachedDetailState()
                val prev = destinationBackStack.removeLastOrNull() ?: AppDestination.Browse
                _destination.value = prev
                browseViewState.triggerFocusRestoreFor(pageKeyForDestination(prev))
                true
            }
            is AppDestination.CategoryGrid -> {
                categoryGridJob?.cancel()
                val prev = destinationBackStack.removeLastOrNull() ?: AppDestination.Browse
                _destination.value = prev
                browseViewState.triggerFocusRestoreFor(pageKeyForDestination(prev))
                true
            }
            is AppDestination.BrandCatalog -> {
                brandCatalogJob?.cancel()
                val prev = destinationBackStack.removeLastOrNull() ?: AppDestination.Browse
                _destination.value = prev
                browseViewState.triggerFocusRestoreFor(pageKeyForDestination(prev))
                true
            }
            AppDestination.Browse -> {
                if (_selectedTab.value != NavTab.HOME) {
                    _selectedTab.value = NavTab.HOME
                    browseViewState.triggerFocusRestoreFor(pageKeyForDestination(AppDestination.Browse))
                    true
                } else {
                    false
                }
            }
        }
    }

    fun saveWatchProgress(
        item: MediaItem,
        season: Int,
        episode: Int,
        episodeTitle: String,
        positionMs: Long,
        durationMs: Long,
        streamUrl: String,
    ) {
        // Strict Live Sports isolation: never write progress, cloud backup, or Simkl history for Live Sports
        if (item.isLiveEvent || LocalProfileStore.isLiveSportsCanonicalId(item.canonicalKey())) return
        if (durationMs <= 0L) return
        val clampedPos = positionMs.coerceIn(0L, durationMs)
        val pct = clampedPos.toFloat() / durationMs.toFloat()
        val reachedThreshold = durationMs >= 30_000L && pct >= 0.90f
        val allItemProgress = store.getAllProgressForItem(item)
        val existing = store.getProgressForItem(item, season, episode)
        val activeRewatchRows = allItemProgress.filter { it.isRewatch && !it.completed }
        val activeRewatchStart = activeRewatchRows.maxOfOrNull { it.rewatchStartedAtMs } ?: 0L
        val inRewatchSession = (existing?.isRewatch == true && !existing.completed) || activeRewatchStart > 0L
        val effectiveRewatchStart = if (inRewatchSession) {
            existing?.rewatchStartedAtMs?.takeIf { it > 0L } ?: activeRewatchStart.takeIf { it > 0L } ?: currentTimeMillis()
        } else {
            0L
        }
        val completed = if (inRewatchSession) {
            reachedThreshold
        } else {
            reachedThreshold || (existing?.completed == true)
        }
        val previouslyWatched = (existing?.previouslyWatched == true) ||
            (existing?.completed == true) ||
            inRewatchSession
        val stillRewatchingThisRow = inRewatchSession && !reachedThreshold
        val canonicalKey = existing?.canonicalId ?: activeRewatchRows.firstOrNull()?.canonicalId ?: item.canonicalKey()
        scope.launch {
            // If rewatching a TV show and user started a different episode than the queued rewatch seed,
            // retire the stale uncompleted seed row so Continue Watching tracks only the active episode.
            if (inRewatchSession && item.type == MediaType.SERIES && season > 0 && episode > 0) {
                for (row in activeRewatchRows) {
                    if (row.season != season || row.episode != episode) {
                        if (row.previouslyWatched) {
                            store.upsertProgress(
                                row.copy(
                                    isRewatch = false,
                                    completed = true,
                                    positionMs = row.durationMs.coerceAtLeast(1_000L),
                                    durationMs = row.durationMs.coerceAtLeast(1_000L),
                                ),
                            )
                        } else {
                            store.removeProgress(row.canonicalId, row.season, row.episode)
                        }
                    }
                }
            }

            store.upsertProgress(
                WatchProgress(
                    canonicalId = canonicalKey,
                    mediaType = item.type,
                    title = item.title,
                    episodeTitle = episodeTitle,
                    season = season,
                    episode = episode,
                    posterUrl = item.posterUrl ?: existing?.posterUrl,
                    backdropUrl = item.backdropUrl ?: existing?.backdropUrl,
                    positionMs = clampedPos,
                    durationMs = durationMs,
                    completed = completed,
                    isRewatch = stillRewatchingThisRow,
                    rewatchStartedAtMs = effectiveRewatchStart,
                    previouslyWatched = previouslyWatched,
                    sourceId = item.sourceId,
                    streamUrlHint = streamUrl,
                    imdbId = item.imdbId ?: existing?.imdbId,
                    tmdbId = item.tmdbId ?: existing?.tmdbId,
                ),
            )

            // When an episode finishes (>= 90%) during an active TV show rewatch, advance the rewatch
            // session cleanly to the next aired regular episode (or complete the rewatch after the finale).
            if (inRewatchSession && reachedThreshold && item.type == MediaType.SERIES && season > 0 && episode > 0) {
                val activeDetail = _detailState.value?.takeIf {
                    it.item.canonicalKey() == item.canonicalKey() && it.seasons.isNotEmpty()
                }
                val nextEp = activeDetail?.let { findNextAiredRegularEpisode(it, season, episode) }
                if (nextEp != null) {
                    val existingNext = store.getProgressForItem(item, nextEp.season, nextEp.episode)
                    store.upsertProgress(
                        WatchProgress(
                            canonicalId = canonicalKey,
                            mediaType = MediaType.SERIES,
                            title = item.title,
                            episodeTitle = nextEp.title,
                            season = nextEp.season,
                            episode = nextEp.episode,
                            posterUrl = item.posterUrl ?: existingNext?.posterUrl,
                            backdropUrl = item.backdropUrl ?: existingNext?.backdropUrl,
                            positionMs = 0L,
                            durationMs = 0L,
                            completed = false,
                            isRewatch = true,
                            rewatchStartedAtMs = effectiveRewatchStart,
                            previouslyWatched = true,
                            sourceId = item.sourceId,
                            imdbId = item.imdbId ?: existingNext?.imdbId,
                            tmdbId = item.tmdbId ?: existingNext?.tmdbId,
                        ),
                    )
                }
            }
            scheduleCloudBackup()
        }
        if (reachedThreshold) {
            val sessionKey = "${playbackSessionSeq}:${item.canonicalKey()}:S${season}E${episode}"
            if (autoMarkedWatchedSessions.add(sessionKey)) {
                scope.launch {
                    autoMarkWatchedAtThreshold(item, season, episode, episodeTitle)
                }
            }
        }
    }

    private fun findNextAiredRegularEpisode(detail: MediaDetail, currentSeason: Int, currentEpisode: Int): Episode? {
        val ordered = detail.seasons
            .filter { it.number > 0 }
            .sortedBy { it.number }
            .flatMap { s -> s.episodes.sortedBy { it.episode } }
            .filter { !ShowProgressResolver.isEpisodeUnaired(it.released) }
        val curKey = EpisodeKey(currentSeason, currentEpisode)
        return ordered.firstOrNull { EpisodeKey(it.season, it.episode) > curKey }
    }

    /**
     * Starts a fresh Rewatch session for an already-watched movie or TV show without wiping out
     * prior Simkl or local watched history:
     * - Movies: resets active playback position to 0:00 and re-adds to Continue Watching with a Rewatch badge.
     * - TV Shows: targets Season 1 Episode 1 (Play S1 E1) and advances episode-by-episode through rewatch.
     */
    fun startRewatch(item: MediaItem, detail: MediaDetail? = null) {
        if (item.isLiveEvent || item.isUnreleased || LocalProfileStore.isLiveSportsCanonicalId(item.canonicalKey())) return
        val isFr = activeProfileState.value.preferences.uiLanguage.equals("fr", ignoreCase = true)
        val now = currentTimeMillis()
        scope.launch {
            val canonical = item.canonicalKey()
            store.clearRewatch(canonical)
            if (item.type == MediaType.MOVIE) {
                val existing = store.getProgressForItem(item, 0, 0)
                store.upsertProgress(
                    WatchProgress(
                        canonicalId = existing?.canonicalId ?: canonical,
                        mediaType = MediaType.MOVIE,
                        title = item.title,
                        posterUrl = item.posterUrl ?: existing?.posterUrl,
                        backdropUrl = item.backdropUrl ?: existing?.backdropUrl,
                        positionMs = 0L,
                        durationMs = existing?.durationMs ?: 0L,
                        completed = false,
                        isRewatch = true,
                        rewatchStartedAtMs = now,
                        previouslyWatched = true,
                        sourceId = item.sourceId.ifBlank { existing?.sourceId.orEmpty() },
                        imdbId = item.imdbId ?: existing?.imdbId,
                        tmdbId = item.tmdbId ?: existing?.tmdbId,
                        updatedAtMs = now,
                    ),
                )
            } else {
                val resolvedDetail = detail?.takeIf { it.seasons.isNotEmpty() }
                    ?: _detailState.value?.takeIf { it.item.canonicalKey() == canonical && it.seasons.isNotEmpty() }
                val firstEp = resolvedDetail?.seasons
                    ?.filter { it.number > 0 && it.episodes.isNotEmpty() }
                    ?.minByOrNull { it.number }
                    ?.episodes
                    ?.minByOrNull { it.episode }
                    ?: resolvedDetail?.seasons
                        ?.firstOrNull { it.episodes.isNotEmpty() }
                        ?.episodes
                        ?.minByOrNull { it.episode }
                val targetS = firstEp?.season ?: 1
                val targetE = firstEp?.episode ?: 1
                val targetTitle = firstEp?.title ?: ""
                val existingEp = store.getProgressForItem(item, targetS, targetE)
                store.upsertProgress(
                    WatchProgress(
                        canonicalId = existingEp?.canonicalId ?: canonical,
                        mediaType = MediaType.SERIES,
                        title = item.title,
                        episodeTitle = targetTitle,
                        season = targetS,
                        episode = targetE,
                        posterUrl = item.posterUrl ?: existingEp?.posterUrl,
                        backdropUrl = item.backdropUrl ?: existingEp?.backdropUrl,
                        positionMs = 0L,
                        durationMs = 0L,
                        completed = false,
                        isRewatch = true,
                        rewatchStartedAtMs = now,
                        previouslyWatched = true,
                        sourceId = item.sourceId.ifBlank { existingEp?.sourceId.orEmpty() },
                        imdbId = item.imdbId ?: existingEp?.imdbId,
                        tmdbId = item.tmdbId ?: existingEp?.tmdbId,
                        updatedAtMs = now,
                    ),
                )
            }
            scheduleCloudBackup()
            _statusBanner.value = if (isFr) {
                "« ${item.title} » ajouté à En cours de lecture (Revoir)"
            } else {
                "Added \"${item.title}\" to Continue Watching (Rewatch)"
            }
        }
    }

    private suspend fun autoMarkWatchedAtThreshold(
        item: MediaItem,
        season: Int,
        episode: Int,
        episodeTitle: String,
    ) {
        if (item.isLiveEvent || LocalProfileStore.isLiveSportsCanonicalId(item.canonicalKey())) return
        val simkl = activeProfileState.value.simkl
        if (!simkl.connected) return
        val candidate = simklManager.resolveForPrompt(item, season, episode, episodeTitle) ?: return
        simklManager.markWatched(candidate)
    }

    fun combinedWatchedIndex(): WatchedIndex {
        val progress = activeProfileState.value.progress.filterNot { LocalProfileStore.isLiveSportsProgress(it) }
        val localCompletedMovies = progress
            .filter { (it.completed || it.previouslyWatched) && it.mediaType == MediaType.MOVIE }
            .map { wp ->
                WatchedTitleRecord(
                    type = MediaType.MOVIE,
                    title = wp.title,
                    imdbId = wp.imdbId ?: wp.canonicalId.takeIf { it.startsWith("tt") },
                    tmdbId = wp.tmdbId,
                    canonicalId = wp.canonicalId,
                )
            }
        val localShowHistories = progress
            .filter { (it.completed || it.previouslyWatched) && it.mediaType == MediaType.SERIES && it.season > 0 && it.episode > 0 }
            .groupBy { it.canonicalId }
            .values
            .map { eps ->
                val rep = eps.first()
                val epSet = eps.map { EpisodeKey(it.season, it.episode) }.toSet()
                val maxEp = epSet.maxOrNull()
                ShowWatchedHistory(
                    imdbId = rep.imdbId ?: rep.canonicalId.takeIf { it.startsWith("tt") },
                    tmdbId = rep.tmdbId ?: rep.canonicalId.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:"),
                    canonicalId = rep.canonicalId,
                    title = rep.title,
                    watchedEpisodes = epSet,
                    lastSeason = maxEp?.season ?: 0,
                    lastEpisode = maxEp?.episode ?: 0,
                )
            }
        return simklCompletedIndex.value + WatchedIndex.fromRecords(localCompletedMovies, localShowHistories)
    }

    fun getContinueWatching(): List<WatchProgress> = store.getContinueWatching()
    fun getProgressFor(canonicalId: String, season: Int = 0, episode: Int = 0): WatchProgress? =
        store.getProgressFor(canonicalId, season, episode)
    fun getProgressForItem(item: MediaItem, season: Int = 0, episode: Int = 0): WatchProgress? =
        store.getProgressForItem(item, season, episode)

    fun removeLocalFromCurrentlyWatching(wp: WatchProgress) {
        scope.launch {
            if (wp.isRewatch) {
                store.clearRewatch(wp.canonicalId)
            } else {
                store.removeProgress(wp.canonicalId)
            }
            scheduleCloudBackup()
            _statusBanner.value = if (isUiFrench()) {
                "« ${wp.title} » retiré de En cours de lecture"
            } else {
                "Removed \"${wp.title}\" from Currently Watching"
            }
        }
    }

    fun removeSimklFromCurrentlyWatching(show: SimklWatchingShow) {
        scope.launch {
            val matchingLocal = store.getContinueWatching().filter { wp ->
                (!show.imdbId.isNullOrBlank() && (wp.imdbId == show.imdbId || wp.canonicalId == show.imdbId)) ||
                    wp.canonicalId == "simkl_${show.simklId}" ||
                    (!show.tmdbId.isNullOrBlank() && (wp.tmdbId == show.tmdbId || wp.canonicalId == "tmdb:${show.tmdbId}")) ||
                    SimklClient.normalizeTitle(wp.title) == show.normalizedTitle
            }
            matchingLocal.forEach { wp -> store.removeProgress(wp.canonicalId) }
            val synced = simklManager.removeFromCurrentlyWatching(show)
            val fr = isUiFrench()
            _statusBanner.value = if (synced) {
                if (fr) "« ${show.title} » retiré de En cours de lecture" else "Removed \"${show.title}\" from Currently Watching"
            } else {
                if (fr) "« ${show.title} » retiré localement (Simkl hors ligne)" else "Removed \"${show.title}\" locally (Simkl offline)"
            }
        }
    }

    fun switchProfile(profileId: String) {
        val target = allProfiles.value.firstOrNull { it.id == profileId } ?: return
        performProfileSwitch(target.id)
    }

    private fun performProfileSwitch(profileId: String) {
        scope.launch {
            store.switchProfile(profileId)
            browseViewState.clearAll()
            destinationBackStack.clear()
            clearDetachedDetailState()
            clearTransientBrowseCaches()
            _libraryUiState.value = LibraryUiState()
            _discoverUiState.value = DiscoverUiState()
            _categoryRowsByCategory.value = emptyMap()
            _discoverItems.value = emptyList()
            _preSearchRows.value = emptyList()
            _preSearchItems.value = emptyList()
            _destination.value = AppDestination.Browse
            if (!isCurrentProfileAdminCapable() &&
                (_settingsInitialSection.value.equals("ADMIN", ignoreCase = true) ||
                    _settingsInitialSection.value.equals("ADMIN_FEEDBACK", ignoreCase = true))
            ) {
                _settingsInitialSection.value = null
            }
            if (isCurrentProfileAdminCapable() &&
                secretStore.getSecret(KEY_ADMIN_TOKEN).isNotBlank() &&
                store.cloudBaseUrl.value.isNotBlank()
            ) {
                refreshAdminOverview(silent = true)
                startAdminFeedbackPolling()
            } else {
                stopAdminFeedbackPolling()
            }
            simklManager.onActiveProfileChanged()
            refreshHome()
        }
    }

    fun getSelectableSavedProfiles(): List<UserProfile> =
        allProfiles.value.filter { prof ->
            prof.id != LocalProfileStore.SIGNED_OUT_GUEST_ID &&
                if (prof.cloudUserId != null) {
                    secretStore.getSecret(cloudSessionKey(prof.id)).isNotBlank()
                } else {
                    prof.isAdmin && secretStore.getSecret(KEY_ADMIN_TOKEN).isNotBlank()
                }
        }

    fun selectSavedProfileFromOnboarding(profileId: String) {
        val target = allProfiles.value.firstOrNull { it.id == profileId } ?: return
        simklManager.cancelDeviceSignIn()
        scope.launch {
            store.switchProfile(target.id)
            store.markOnboardingCompleted()
            if (!isCurrentProfileAdminCapable() &&
                (_settingsInitialSection.value.equals("ADMIN", ignoreCase = true) ||
                    _settingsInitialSection.value.equals("ADMIN_FEEDBACK", ignoreCase = true))
            ) {
                _settingsInitialSection.value = null
            }
            _onboardingUi.value = OnboardingUiState(active = false)
            _selectedTab.value = NavTab.HOME
            _destination.value = AppDestination.Browse
            if (isCurrentProfileAdminCapable() &&
                secretStore.getSecret(KEY_ADMIN_TOKEN).isNotBlank() &&
                store.cloudBaseUrl.value.isNotBlank()
            ) {
                refreshAdminOverview(silent = true)
                startAdminFeedbackPolling()
            } else {
                stopAdminFeedbackPolling()
            }
            simklManager.onActiveProfileChanged()
            refreshHome()
        }
    }

    fun logOut() {
        stopAdminFeedbackPolling()
        cloudSyncJob?.cancel()
        searchJob?.cancel()
        aiSearchJob?.cancel()
        inFlightAiKey = null
        preSearchJob?.cancel()
        categoryLoadJob?.cancel()
        discoverJob?.cancel()
        brandCatalogJob?.cancel()
        categoryGridJob?.cancel()
        simklManager.cancelDeviceSignIn()

        // Snapshot active state & credentials BEFORE clearing local secrets so we can flush any pending
        // settings/Simkl edits to Andromeda Cloud right before signing out on this device.
        val activeState = activeProfileState.value
        val active = activeState.profile
        val baseUrl = store.cloudBaseUrl.value
        val sessionToken = resolveCloudTokenForProfile(active.id)
        val simklSecrets = simklManager.exportSecretsForProfile(active.id)

        // Clear ONLY this signed-out profile's session, cached library, and Simkl token on this device.
        // Never erase global server/Admin configs (TorBox API keys, Stremio add-ons, cloud URL) or backend accounts.
        if (active.isAdmin || active.isOwner) {
            secretStore.removeSecret(KEY_ADMIN_TOKEN)
            _adminUi.value = AdminUiState(
                signedIn = false,
                cloudBaseUrl = baseUrl,
            )
        }
        simklManager.clearCacheForProfile(active.id)

        browseViewState.clearAll()
        destinationBackStack.clear()
        _libraryUiState.value = LibraryUiState()
        _discoverUiState.value = DiscoverUiState()
        _brandCatalogUi.value = BrandCatalogUiState()
        _categoryGridUi.value = CategoryGridUiState()
        _searchFilterType.value = null
        _liveSportsSelectedSportId.value = null
        _settingsInitialSection.value = null
        _selectedTab.value = NavTab.HOME
        _destination.value = AppDestination.Browse
        clearDetachedDetailState()
        clearTransientBrowseCaches()
        _searchQuery.value = ""
        _searchResults.value = emptyList()
        _aiSearchLoading.value = false
        _aiSearchBanner.value = null
        lastTmdbSearchKey = null
        lastAiQuery = ""
        lastAiRawResults = emptyList()
        _preSearchItems.value = emptyList()
        _preSearchRows.value = emptyList()
        _homeRows.value = emptyList()
        _heroSlides.value = emptyList()
        _categoryRows.value = emptyList()
        _categoryRowsByCategory.value = emptyMap()
        _discoverItems.value = emptyList()

        scope.launch {
            if (active.id != "signed_out_guest" && baseUrl.isNotBlank() && sessionToken.isNotBlank()) {
                withTimeoutOrNull(2_500L) {
                    runCatching {
                        pushProfileStateSnapshot(
                            state = activeState,
                            baseUrl = baseUrl,
                            sessionToken = sessionToken,
                            simklSecrets = simklSecrets,
                            recordLastSyncLocally = false,
                        )
                    }
                }
            }
            val remaining = store.signOutAndRemoveProfile(active.id)
            simklManager.onActiveProfileChanged()
            _onboardingUi.value = OnboardingUiState(
                active = true,
                mode = OnboardingMode.NEW_VIEWER,
                step = 1,
                isFirstLaunch = remaining.isEmpty(),
                loggedOut = true,
            )
        }
    }

    fun createProfile(name: String, colorHex: String) {
        scope.launch {
            store.createProfile(name, colorHex)
            simklManager.onActiveProfileChanged()
            refreshHome()
        }
    }

    fun deleteProfile(profileId: String) {
        scope.launch {
            val wasActive = activeProfileState.value.profile.id == profileId
            store.deleteProfile(profileId)
            if (wasActive) {
                simklManager.onActiveProfileChanged()
                refreshHome()
            }
        }
    }

    fun openInviteOnboarding(initialMode: OnboardingMode = OnboardingMode.NEW_VIEWER) {
        simklManager.cancelDeviceSignIn()
        _onboardingUi.value = OnboardingUiState(
            active = true,
            mode = initialMode,
            step = 1,
            isFirstLaunch = false,
        )
    }

    fun setOnboardingMode(mode: OnboardingMode) {
        _onboardingUi.value = _onboardingUi.value.copy(
            mode = mode,
            errorMessage = "",
            requestSheetOpen = false,
            requestErrorMessage = "",
            requestSuccessMessage = "",
        )
    }

    fun setCodeRequestSheetOpen(open: Boolean) {
        _onboardingUi.value = _onboardingUi.value.copy(
            requestSheetOpen = open,
            requestErrorMessage = "",
            requestSuccessMessage = "",
        )
    }

    fun submitCodeRequest(
        realName: String,
        mode: OnboardingMode,
        note: String,
        serverUrlOverride: String = "",
    ) {
        val cleanName = realName.trim()
        if (cleanName.length < 2) {
            _onboardingUi.value = _onboardingUi.value.copy(
                requestErrorMessage = "Please enter your real name (at least 2 characters).",
            )
            return
        }
        val effectiveBaseUrl = CloudAccountClient.normalizeBaseUrl(
            serverUrlOverride.ifBlank { store.cloudBaseUrl.value },
        )
        if (effectiveBaseUrl.isBlank()) {
            _onboardingUi.value = _onboardingUi.value.copy(
                requestErrorMessage = "Andromeda Cloud Server URL is not configured.",
            )
            return
        }
        _onboardingUi.value = _onboardingUi.value.copy(
            requestSubmitting = true,
            requestErrorMessage = "",
            requestSuccessMessage = "",
        )
        scope.launch {
            if (effectiveBaseUrl != store.cloudBaseUrl.value) {
                store.setCloudBaseUrl(effectiveBaseUrl)
            }
            val typeStr = if (mode == OnboardingMode.RETURNING_VIEWER) "returning" else "new"
            val res = cloudClient.submitCodeRequest(
                rawBaseUrl = effectiveBaseUrl,
                realName = cleanName,
                requestType = typeStr,
                note = note,
                deviceName = platformDeviceLabel,
            )
            if (!res.success) {
                _onboardingUi.value = _onboardingUi.value.copy(
                    requestSubmitting = false,
                    requestErrorMessage = res.error.ifBlank { "Could not submit code request." },
                )
                return@launch
            }
            _onboardingUi.value = _onboardingUi.value.copy(
                requestSubmitting = false,
                requestErrorMessage = "",
                requestSuccessMessage = res.message,
            )
        }
    }

    fun cancelOnboarding() {
        if (requiresAuthenticationGate() ||
            ((_onboardingUi.value.isFirstLaunch || _onboardingUi.value.loggedOut) && !store.onboardingCompleted.value)
        ) {
            return
        }
        simklManager.cancelDeviceSignIn()
        _onboardingUi.value = OnboardingUiState(active = false)
    }

    fun finishOnboarding() {
        if (store.allProfiles.value.isEmpty() ||
            activeProfileState.value.profile.id == LocalProfileStore.SIGNED_OUT_GUEST_ID
        ) {
            return
        }
        simklManager.cancelDeviceSignIn()
        scope.launch {
            store.markOnboardingCompleted()
            _onboardingUi.value = OnboardingUiState(active = false)
            _selectedTab.value = NavTab.HOME
            _destination.value = AppDestination.Browse
            refreshHome()
        }
    }

    fun redeemOneTimeAccessCode(
        rawCode: String,
        mode: OnboardingMode,
        serverUrlOverride: String = "",
    ) {
        val cleanCode = rawCode.trim()
        if (cleanCode.isEmpty()) {
            _onboardingUi.value = _onboardingUi.value.copy(
                errorMessage = "Please enter your one-time access code from your Admin.",
            )
            return
        }
        val effectiveBaseUrl = CloudAccountClient.normalizeBaseUrl(
            serverUrlOverride.ifBlank { store.cloudBaseUrl.value },
        )
        if (effectiveBaseUrl.isBlank()) {
            _onboardingUi.value = _onboardingUi.value.copy(
                errorMessage = "Enter the Andromeda Cloud Server URL provided by your Admin.",
            )
            return
        }

        val isFirst = _onboardingUi.value.isFirstLaunch
        _onboardingUi.value = _onboardingUi.value.copy(verifying = true, errorMessage = "")
        scope.launch {
            if (effectiveBaseUrl != store.cloudBaseUrl.value) {
                store.setCloudBaseUrl(effectiveBaseUrl)
            }
            val modeParam = if (mode == OnboardingMode.RETURNING_VIEWER) "returning" else "new"
            val res = cloudClient.redeemOneTimeCode(
                rawBaseUrl = effectiveBaseUrl,
                code = cleanCode,
                mode = modeParam,
                deviceName = platformDeviceLabel,
            )
            if (!res.success || res.user == null) {
                _onboardingUi.value = _onboardingUi.value.copy(
                    verifying = false,
                    errorMessage = res.error.ifBlank { "Invalid or already-used access code." },
                )
                return@launch
            }

            val hydratedAvatarId = ProfileAvatarCatalog.sanitizeAvatarId(res.user.avatarId)
            val profile = store.upsertCloudViewerProfile(
                cloudUserId = res.user.id,
                username = res.user.username,
                avatarColorHex = res.user.avatarColorHex,
                avatarImageUrl = res.user.avatarImageUrl,
                snapshot = res.profileState,
                replaceInitialProfile = isFirst,
                avatarId = hydratedAvatarId,
            )
            if (res.sessionToken.isNotBlank()) {
                secretStore.putSecret(cloudSessionKey(profile.id), res.sessionToken)
            }

            // Silently provision TorBox streaming access from the encrypted Admin cloud vault
            var streamingReady = false
            if (res.torboxApiKey.isNotBlank()) {
                provisionSilentTorBoxForActiveProfile(res.torboxApiKey)
                streamingReady = true
            }

            // Reset & restore this viewer's personal Simkl credentials (for Returning Viewers!)
            simklManager.onActiveProfileChanged()
            if (res.simklSecrets.hasAny) {
                simklManager.importSecretsForProfile(profile.id, res.simklSecrets)
            }

            refreshHome()

            val isReturning = mode == OnboardingMode.RETURNING_VIEWER ||
                (res.isReturningUser && res.profileState.simkl.connected)
            val effectiveAvatarId = ProfileAvatarCatalog.sanitizeAvatarId(profile.avatarId)
            val needsAvatarStep = effectiveAvatarId == null

            _onboardingUi.value = OnboardingUiState(
                active = true,
                mode = if (isReturning) OnboardingMode.RETURNING_VIEWER else OnboardingMode.NEW_VIEWER,
                step = if (needsAvatarStep) OnboardingUiState.STEP_AVATAR else OnboardingUiState.STEP_PREFERENCES,
                isFirstLaunch = isFirst,
                verifying = false,
                activatedProfileName = profile.name,
                activatedAvatarId = effectiveAvatarId,
                needsAvatarSelection = needsAvatarStep,
                streamingActivated = streamingReady,
                isReturningRestore = isReturning,
                restoredSimklConnected = res.profileState.simkl.connected,
                restoredSimklUsername = res.profileState.simkl.username,
                restoredProgressCount = res.profileState.progress.size,
            )
        }
    }

    fun adminLogin(
        rawBaseUrl: String,
        passcode: String,
        fromOnboarding: Boolean = false,
    ) {
        val baseUrl = CloudAccountClient.normalizeBaseUrl(rawBaseUrl.ifBlank { store.cloudBaseUrl.value })
        if (baseUrl.isBlank()) {
            val msg = "Enter your Andromeda Cloud Worker URL (e.g. https://andromeda-cloud.yourname.workers.dev)."
            if (fromOnboarding) _onboardingUi.value = _onboardingUi.value.copy(errorMessage = msg)
            _adminUi.value = _adminUi.value.copy(errorMessage = msg)
            return
        }
        if (passcode.isBlank()) {
            val msg = "Enter your Admin passcode."
            if (fromOnboarding) _onboardingUi.value = _onboardingUi.value.copy(errorMessage = msg)
            _adminUi.value = _adminUi.value.copy(errorMessage = msg)
            return
        }

        if (fromOnboarding) {
            _onboardingUi.value = _onboardingUi.value.copy(verifying = true, errorMessage = "")
        }
        _adminUi.value = _adminUi.value.copy(loading = true, errorMessage = "", statusMessage = "")

        scope.launch {
            val res = cloudClient.adminLogin(baseUrl, passcode, platformDeviceLabel)
            if (!res.success || res.adminToken.isBlank()) {
                if (fromOnboarding) {
                    _onboardingUi.value = _onboardingUi.value.copy(verifying = false, errorMessage = res.error)
                }
                _adminUi.value = _adminUi.value.copy(loading = false, errorMessage = res.error)
                return@launch
            }

            store.setCloudBaseUrl(baseUrl)
            secretStore.putSecret(KEY_ADMIN_TOKEN, res.adminToken)
            val existingAdmin = allProfiles.value.firstOrNull { it.cloudUserId == null && (it.isAdmin || it.isOwner) }
            val createdNewAdmin: Boolean
            val isUntouchedSeed: Boolean
            if (existingAdmin != null) {
                store.switchProfile(existingAdmin.id)
                val preMarkState = activeProfileState.value
                isUntouchedSeed = existingAdmin.lastCloudSyncMs == 0L &&
                    !existingAdmin.isAdmin &&
                    !preMarkState.simkl.connected &&
                    preMarkState.progress.isEmpty()
                store.markActiveProfileAsAdmin(true)
                createdNewAdmin = false
            } else if (
                allProfiles.value.isEmpty() ||
                activeProfileState.value.profile.id == "signed_out_guest" ||
                activeProfileState.value.profile.cloudUserId != null
            ) {
                val created = store.createProfile("Admin", "#8AB4F8")
                store.switchProfile(created.id)
                store.markActiveProfileAsAdmin(true)
                createdNewAdmin = true
                isUntouchedSeed = false
            } else {
                store.markActiveProfileAsAdmin(true)
                createdNewAdmin = false
                isUntouchedSeed = false
            }

            // If Admin already connected TorBox locally and the cloud vault is empty, sync it automatically!
            var hasVaultKey = res.hasTorboxKey
            var vaultUpdatedAt = res.torboxUpdatedAt
            if (!hasVaultKey) {
                val localTbKey = getActiveTorBoxApiKey()
                if (localTbKey.isNotBlank()) {
                    val syncRes = cloudClient.saveVaultTorBoxKey(baseUrl, res.adminToken, localTbKey)
                    if (syncRes.success) {
                        hasVaultKey = true
                        vaultUpdatedAt = syncRes.timestampMs
                    }
                }
            }

            // Restore Admin's cloud profile (name, avatar, TorBox key, Simkl, settings, progress) if saved,
            // or immediately back up this device's Admin profile to the cloud if none exists yet!
            val forceCloudRestore = createdNewAdmin || fromOnboarding || isUntouchedSeed
            val restoredAdminProfile = pullActiveCloudStateSilent(forceOverwrite = forceCloudRestore)
            if (restoredAdminProfile) {
                simklManager.onActiveProfileChanged()
            } else {
                scheduleCloudBackup()
            }

            _adminUi.value = _adminUi.value.copy(
                signedIn = true,
                loading = false,
                cloudBaseUrl = baseUrl,
                hasTorboxKey = hasVaultKey,
                torboxUpdatedAt = vaultUpdatedAt,
                errorMessage = "",
                statusMessage = if (restoredAdminProfile) "Signed in & Admin profile restored" else "Signed in as Admin",
            )
            refreshAdminOverview(silent = true)
            startAdminFeedbackPolling()

            if (fromOnboarding) {
                val activeProf = activeProfileState.value.profile
                val syncedAdminAvatar = ProfileAvatarCatalog.sanitizeAvatarId(activeProf.avatarId)
                if (syncedAdminAvatar == null) {
                    _onboardingUi.value = OnboardingUiState(
                        active = true,
                        mode = OnboardingMode.ADMIN_LOGIN,
                        step = OnboardingUiState.STEP_AVATAR,
                        isFirstLaunch = _onboardingUi.value.isFirstLaunch,
                        verifying = false,
                        activatedProfileName = activeProf.name,
                        activatedAvatarId = null,
                        needsAvatarSelection = true,
                        isAdminSetup = true,
                        adminRestoredProfile = restoredAdminProfile,
                    )
                } else {
                    store.markOnboardingCompleted()
                    _onboardingUi.value = OnboardingUiState(active = false)
                    if (restoredAdminProfile) {
                        selectTab(NavTab.HOME)
                    } else {
                        openSettingsSection("ADMIN")
                    }
                    refreshHome()
                }
            } else {
                val fr = isUiFrench()
                _statusBanner.value = if (restoredAdminProfile) {
                    if (fr) "Profil Admin synchronisé depuis Andromeda Cloud" else "Admin profile synced from Andromeda Cloud"
                } else {
                    if (fr) "Compte Admin connecté et sauvegardé sur Andromeda Cloud" else "Admin account connected & backed up to Andromeda Cloud"
                }
            }
        }
    }

    fun adminSignOut() {
        stopAdminFeedbackPolling()
        secretStore.removeSecret(KEY_ADMIN_TOKEN)
        _adminUi.value = AdminUiState(
            signedIn = false,
            cloudBaseUrl = store.cloudBaseUrl.value,
        )
        _statusBanner.value = if (isUiFrench()) "Session Admin déconnectée" else "Signed out of Admin session"
    }

    fun refreshAdminOverview(silent: Boolean = false) {
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        if (baseUrl.isBlank() || adminToken.isBlank()) {
            _adminUi.value = _adminUi.value.copy(signedIn = false, loading = false, cloudBaseUrl = baseUrl)
            return
        }
        if (!silent) {
            _adminUi.value = _adminUi.value.copy(loading = true, errorMessage = "")
        }
        scope.launch {
            val res = cloudClient.fetchAdminOverview(baseUrl, adminToken)
            if (!res.success) {
                if (res.unauthorized) {
                    secretStore.removeSecret(KEY_ADMIN_TOKEN)
                    _adminUi.value = AdminUiState(
                        signedIn = false,
                        cloudBaseUrl = baseUrl,
                        errorMessage = if (silent) "" else res.error,
                    )
                } else {
                    _adminUi.value = _adminUi.value.copy(
                        loading = false,
                        errorMessage = if (silent) "" else res.error,
                    )
                }
                return@launch
            }
            _adminUi.value = _adminUi.value.copy(
                signedIn = true,
                loading = false,
                cloudBaseUrl = baseUrl,
                hasTorboxKey = res.hasTorboxKey,
                torboxUpdatedAt = res.torboxUpdatedAt,
                hasTmdbKey = res.hasTmdbKey,
                streamRoutingMode = res.streamRoutingMode,
                sportsAddons = res.sportsAddons,
                imdbRatingsLastSync = res.imdbRatingsLastSync,
                notifications = res.notifications,
                pendingRequests = res.pendingRequests,
                users = res.users,
                feedbackUnreadCount = res.feedbackUnreadCount,
                feedbackOpenCount = res.feedbackOpenCount,
                errorMessage = "",
            )
            _streamRoutingMode.value = res.streamRoutingMode
            _runtimeSportsAddons.value = res.sportsAddons.filter { it.enabled }
        }
    }

    fun adminVerifySportsAddon(manifestUrl: String) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        _adminUi.value = _adminUi.value.copy(sportsAddonVerifying = true, errorMessage = "", statusMessage = "")
        scope.launch {
            val res = cloudClient.verifySportsAddon(baseUrl, adminToken, manifestUrl)
            if (!res.success || res.manifest == null) {
                _adminUi.value = _adminUi.value.copy(
                    sportsAddonVerifying = false,
                    sportsAddonPreview = null,
                    errorMessage = res.error,
                )
                return@launch
            }
            _adminUi.value = _adminUi.value.copy(
                sportsAddonVerifying = false,
                sportsAddonPreview = res.manifest,
                statusMessage = "Verified ${res.manifest.name} v${res.manifest.version}",
            )
        }
    }

    fun adminAddSportsAddon(manifestUrl: String) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        _adminUi.value = _adminUi.value.copy(sportsAddonVerifying = true, errorMessage = "", statusMessage = "")
        scope.launch {
            val res = cloudClient.addSportsAddon(baseUrl, adminToken, manifestUrl)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(sportsAddonVerifying = false, errorMessage = res.error)
                return@launch
            }
            _adminUi.value = _adminUi.value.copy(
                sportsAddonVerifying = false,
                sportsAddonPreview = res.manifest,
                sportsAddons = res.sportsAddons,
                statusMessage = "Installed Live Sports add-on: ${res.manifest?.name ?: "OK"}",
            )
            _runtimeSportsAddons.value = res.sportsAddons.filter { it.enabled }
            _statusBanner.value = if (isUiFrench()) {
                "Module Sports en direct ajouté pour tous les utilisateurs"
            } else {
                "Live Sports add-on added for all users"
            }
            refreshLiveSports()
        }
    }

    fun adminToggleSportsAddon(addonId: String, enabled: Boolean) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        scope.launch {
            val res = cloudClient.updateSportsAddon(baseUrl, adminToken, addonId, enabled = enabled)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(errorMessage = res.error)
                return@launch
            }
            _adminUi.value = _adminUi.value.copy(sportsAddons = res.sportsAddons, errorMessage = "")
            _runtimeSportsAddons.value = res.sportsAddons.filter { it.enabled }
            refreshLiveSports()
        }
    }

    fun adminRefreshSportsAddon(addonId: String) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        scope.launch {
            val res = cloudClient.updateSportsAddon(baseUrl, adminToken, addonId, refresh = true)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(errorMessage = res.error)
                return@launch
            }
            _adminUi.value = _adminUi.value.copy(
                sportsAddons = res.sportsAddons,
                statusMessage = "Add-on refreshed.",
                errorMessage = "",
            )
            _runtimeSportsAddons.value = res.sportsAddons.filter { it.enabled }
            refreshLiveSports()
        }
    }

    fun adminDeleteSportsAddon(addonId: String) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        scope.launch {
            val res = cloudClient.deleteSportsAddon(baseUrl, adminToken, addonId)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(errorMessage = res.error)
                return@launch
            }
            _adminUi.value = _adminUi.value.copy(
                sportsAddons = res.sportsAddons,
                statusMessage = "Removed Live Sports add-on",
                errorMessage = "",
            )
            _runtimeSportsAddons.value = res.sportsAddons.filter { it.enabled }
            refreshLiveSports()
        }
    }

    fun adminSetStreamRoutingMode(mode: String) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        scope.launch {
            val res = cloudClient.setStreamRoutingMode(baseUrl, adminToken, mode)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(errorMessage = res.error)
                return@launch
            }
            _adminUi.value = _adminUi.value.copy(
                streamRoutingMode = mode,
                statusMessage = if (mode == "proxied") {
                    "Proxy stream routing enabled."
                } else {
                    "Direct stream routing enabled."
                },
                errorMessage = "",
            )
            _streamRoutingMode.value = mode
        }
    }

    fun adminSaveTmdbKey(apiKey: String) {
        if (!isCurrentProfileAdminCapable()) return
        val clean = apiKey.trim()
        if (clean.isBlank() || clean.all { it == '*' || it == '•' }) {
            _adminUi.value = _adminUi.value.copy(
                statusMessage = if (_adminUi.value.hasTmdbKey) "Existing TMDB key preserved." else "",
                errorMessage = if (_adminUi.value.hasTmdbKey) "" else "Paste a valid TMDB API v3 key.",
            )
            return
        }
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        scope.launch {
            val res = cloudClient.saveVaultTmdbKey(baseUrl, adminToken, clean)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(errorMessage = res.error)
                return@launch
            }
            _adminUi.value = _adminUi.value.copy(
                hasTmdbKey = true,
                statusMessage = "TMDB API key saved.",
                errorMessage = "",
            )
            refreshHome()
        }
    }

    fun adminSyncTorBoxKeyToCloud(explicitKey: String = "") {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        val sanitizedExplicit = explicitKey.trim().takeUnless { it.isNotEmpty() && it.all { ch -> ch == '*' || ch == '•' } }.orEmpty()
        val keyToSync = sanitizedExplicit.ifBlank { getActiveTorBoxApiKey() }
        if (keyToSync.isBlank()) {
            _adminUi.value = _adminUi.value.copy(
                errorMessage = "Connect TorBox in Media Sources first or paste your TorBox API key.",
            )
            return
        }
        _adminUi.value = _adminUi.value.copy(loading = true, errorMessage = "", statusMessage = "")
        scope.launch {
            val res = cloudClient.saveVaultTorBoxKey(baseUrl, adminToken, keyToSync)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(loading = false, errorMessage = res.error)
                return@launch
            }
            val savedMsg = if (isUiFrench()) "Clé API TorBox enregistrée." else "TorBox API key saved."
            _adminUi.value = _adminUi.value.copy(
                loading = false,
                hasTorboxKey = true,
                torboxUpdatedAt = res.timestampMs,
                statusMessage = savedMsg,
            )
            _statusBanner.value = savedMsg
        }
    }

    fun adminCreateManagedUser(username: String, avatarColorHex: String) {
        if (!isCurrentProfileAdminCapable()) return
        val clean = username.trim()
        if (clean.length < 2) {
            _adminUi.value = _adminUi.value.copy(errorMessage = "Username must be at least 2 characters.")
            return
        }
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        _adminUi.value = _adminUi.value.copy(loading = true, errorMessage = "", statusMessage = "")
        scope.launch {
            val res = cloudClient.createManagedUser(baseUrl, adminToken, clean, avatarColorHex)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(loading = false, errorMessage = res.error)
                return@launch
            }
            val updatedUsers = res.user?.let { listOf(it) + _adminUi.value.users.filterNot { u -> u.id == it.id } }
                ?: _adminUi.value.users
            val fr = isUiFrench()
            _adminUi.value = _adminUi.value.copy(
                loading = false,
                users = updatedUsers,
                latestGeneratedCode = res.code,
                latestGeneratedForUsername = clean,
                statusMessage = if (fr) "Compte créé pour $clean avec le code unique ${res.code}" else "Created account for $clean with one-time code ${res.code}",
            )
            _statusBanner.value = if (fr) "Code unique créé pour $clean" else "One-time code created for $clean"
        }
    }

    fun adminGenerateNewCodeForUser(userId: String, username: String) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        _adminUi.value = _adminUi.value.copy(loading = true, errorMessage = "", statusMessage = "")
        scope.launch {
            val res = cloudClient.generateNewUserCode(baseUrl, adminToken, userId)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(loading = false, errorMessage = res.error)
                return@launch
            }
            val updatedUsers = res.user?.let { u ->
                _adminUi.value.users.map { if (it.id == u.id) u else it }
            } ?: _adminUi.value.users
            val newCodeMsg = if (isUiFrench()) {
                "Nouveau code unique généré pour $username"
            } else {
                "New one-time code generated for $username"
            }
            _adminUi.value = _adminUi.value.copy(
                loading = false,
                users = updatedUsers,
                latestGeneratedCode = res.code,
                latestGeneratedForUsername = username,
                statusMessage = newCodeMsg,
            )
            _statusBanner.value = newCodeMsg
        }
    }

    fun adminSetUserRevoked(userId: String, revoked: Boolean) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        _adminUi.value = _adminUi.value.copy(loading = true, errorMessage = "")
        scope.launch {
            val res = cloudClient.setUserRevoked(baseUrl, adminToken, userId, revoked)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(loading = false, errorMessage = res.error)
                return@launch
            }
            refreshAdminOverview(silent = false)
            val fr = isUiFrench()
            _statusBanner.value = if (revoked) {
                if (fr) "Accès utilisateur révoqué" else "Viewer access revoked"
            } else {
                if (fr) "Accès utilisateur rétabli" else "Viewer access restored"
            }
        }
    }

    fun adminDeleteManagedUser(userId: String, username: String) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        _adminUi.value = _adminUi.value.copy(loading = true, errorMessage = "")
        scope.launch {
            val res = cloudClient.deleteManagedUser(baseUrl, adminToken, userId)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(loading = false, errorMessage = res.error)
                return@launch
            }
            val fr = isUiFrench()
            _adminUi.value = _adminUi.value.copy(
                loading = false,
                users = _adminUi.value.users.filterNot { it.id == userId },
                statusMessage = if (fr) "Compte « $username » supprimé" else "Deleted account \"$username\"",
            )
            _statusBanner.value = if (fr) "« $username » supprimé" else "Deleted \"$username\""
        }
    }

    fun adminApproveCodeRequest(requestId: String, requesterName: String) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        _adminUi.value = _adminUi.value.copy(loading = true, errorMessage = "", statusMessage = "")
        scope.launch {
            val res = cloudClient.approveCodeRequest(baseUrl, adminToken, requestId)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(loading = false, errorMessage = res.error)
                return@launch
            }
            val updatedUsers = res.user?.let { approvedUser ->
                listOf(approvedUser) + _adminUi.value.users.filterNot { it.id == approvedUser.id }
            } ?: _adminUi.value.users
            val fr = isUiFrench()
            _adminUi.value = _adminUi.value.copy(
                loading = false,
                pendingRequests = _adminUi.value.pendingRequests.filterNot { it.id == requestId },
                users = updatedUsers,
                latestGeneratedCode = res.code,
                latestGeneratedForUsername = res.user?.username ?: requesterName,
                statusMessage = if (fr) {
                    "$requesterName approuvé — code unique ${res.code} prêt à envoyer"
                } else {
                    "Approved $requesterName — one-time code ${res.code} ready to text"
                },
            )
            _statusBanner.value = if (fr) "$requesterName approuvé · code ${res.code}" else "Approved $requesterName · code ${res.code}"
        }
    }

    fun adminDeclineCodeRequest(requestId: String) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        _adminUi.value = _adminUi.value.copy(loading = true, errorMessage = "")
        scope.launch {
            val res = cloudClient.declineCodeRequest(baseUrl, adminToken, requestId)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(loading = false, errorMessage = res.error)
                return@launch
            }
            _adminUi.value = _adminUi.value.copy(
                loading = false,
                pendingRequests = _adminUi.value.pendingRequests.filterNot { it.id == requestId },
            )
            _statusBanner.value = if (isUiFrench()) "Demande refusée" else "Request declined"
        }
    }

    fun adminEnablePhoneNotifications(customTopic: String = "") {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        _adminUi.value = _adminUi.value.copy(loading = true, errorMessage = "")
        scope.launch {
            val res = cloudClient.setupPhoneNotifications(
                rawBaseUrl = baseUrl,
                adminToken = adminToken,
                enabled = true,
                ntfyTopic = customTopic,
            )
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(loading = false, errorMessage = res.error)
                return@launch
            }
            val fr = isUiFrench()
            _adminUi.value = _adminUi.value.copy(
                loading = false,
                notifications = res.notifications,
                statusMessage = if (fr) "Notifications téléphone activées" else "Free phone notifications enabled",
            )
            _statusBanner.value = if (fr) "Notifications téléphone activées" else "Phone notifications enabled"
        }
    }

    fun adminDisablePhoneNotifications() {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        _adminUi.value = _adminUi.value.copy(loading = true, errorMessage = "")
        scope.launch {
            val res = cloudClient.setupPhoneNotifications(
                rawBaseUrl = baseUrl,
                adminToken = adminToken,
                enabled = false,
            )
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(loading = false, errorMessage = res.error)
                return@launch
            }
            _adminUi.value = _adminUi.value.copy(
                loading = false,
                notifications = res.notifications,
            )
            _statusBanner.value = if (isUiFrench()) "Notifications téléphone désactivées" else "Phone notifications disabled"
        }
    }

    fun adminSendTestPhoneNotification() {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        _adminUi.value = _adminUi.value.copy(loading = true, errorMessage = "")
        scope.launch {
            val res = cloudClient.sendTestPhoneNotification(baseUrl, adminToken)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(loading = false, errorMessage = res.error)
                return@launch
            }
            val fr = isUiFrench()
            _adminUi.value = _adminUi.value.copy(
                loading = false,
                statusMessage = if (fr) "Alerte de test envoyée sur votre téléphone !" else "Test notification sent to your phone!",
            )
            _statusBanner.value = if (fr) "Alerte de test envoyée sur votre téléphone !" else "Test alert sent to your phone!"
        }
    }

    private suspend fun provisionSilentTorBoxForActiveProfile(apiKey: String) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) return
        val existingTb = activeProfileState.value.sources.firstOrNull { it.type == SourceType.TORBOX }
        val srcId = existingTb?.id ?: "src_tb_${randomShortId(6)}"
        val tokenKey = existingTb?.torboxTokenKey?.ifBlank { "tb_tok_$srcId" } ?: "tb_tok_$srcId"
        secretStore.putSecret(tokenKey, cleanKey)
        store.upsertSource(
            MediaSourceConfig(
                id = srcId,
                type = SourceType.TORBOX,
                name = existingTb?.name?.ifBlank { "TorBox Streaming" } ?: "TorBox Streaming",
                baseUrl = "https://api.torbox.app/v1/api",
                enabled = true,
                priority = 20,
                torboxTokenKey = tokenKey,
                torboxUserEmail = existingTb?.torboxUserEmail ?: "",
            ),
        )
    }

    private fun getActiveTorBoxApiKey(): String {
        val tb = activeProfileState.value.sources.firstOrNull {
            it.type == SourceType.TORBOX && it.enabled && it.torboxTokenKey.isNotBlank()
        } ?: return ""
        return secretStore.getSecret(tb.torboxTokenKey).trim()
    }

    fun hasActiveTorBox(): Boolean = getActiveTorBoxApiKey().isNotBlank()

    fun isCurrentProfileAdminCapable(): Boolean {
        val p = activeProfileState.value.profile
        return p.cloudUserId == null && (p.isAdmin || p.isOwner)
    }

    private fun resolveCloudTokenForProfile(profileId: String): String {
        val viewerToken = secretStore.getSecret(cloudSessionKey(profileId))
        if (viewerToken.isNotBlank()) return viewerToken
        if (isCurrentProfileAdminCapable()) {
            return secretStore.getSecret(KEY_ADMIN_TOKEN)
        }
        return ""
    }

    private suspend fun pushProfileStateSnapshot(
        state: ProfileDataState,
        baseUrl: String,
        sessionToken: String,
        simklSecrets: CloudSimklSecrets,
        recordLastSyncLocally: Boolean = true,
    ) {
        val customSources = state.sources.filterNot {
            LocalProfileStore.isBuiltInCatalogSource(it) ||
                it.type == SourceType.TORBOX ||
                it.type == SourceType.DEMO
        }
        val snapshot = CloudProfileSnapshot(
            playerSettings = state.playerSettings,
            preferences = state.preferences,
            progress = state.progress.take(100),
            simkl = state.simkl,
            customSources = customSources,
        )
        val res = cloudClient.pushProfileState(
            rawBaseUrl = baseUrl,
            sessionToken = sessionToken,
            avatarColorHex = state.profile.avatarColorHex,
            avatarImageUrl = state.profile.avatarImagePath,
            snapshot = snapshot,
            simklSecrets = simklSecrets,
            username = state.profile.name,
            avatarId = state.profile.avatarId,
        )
        if (recordLastSyncLocally && res.success && res.timestampMs != null) {
            store.updateProfileLastSync(state.profile.id, res.timestampMs)
        }
    }

    fun scheduleCloudBackup() {
        val state = activeProfileState.value
        val pid = state.profile.id
        val baseUrl = store.cloudBaseUrl.value
        val sessionToken = resolveCloudTokenForProfile(pid)
        if (baseUrl.isBlank() || sessionToken.isBlank()) return

        cloudSyncJob?.cancel()
        cloudSyncJob = scope.launch {
            delay(1200L)
            val latest = activeProfileState.value
            if (latest.profile.id != pid) return@launch
            val simklSecrets = simklManager.exportSecretsForProfile(pid)
            pushProfileStateSnapshot(
                state = latest,
                baseUrl = baseUrl,
                sessionToken = sessionToken,
                simklSecrets = simklSecrets,
                recordLastSyncLocally = true,
            )
        }
    }

    private suspend fun pullActiveCloudStateSilent(forceOverwrite: Boolean = false): Boolean {
        val state = activeProfileState.value
        val pid = state.profile.id
        val baseUrl = store.cloudBaseUrl.value
        val isAdminSync = secretStore.getSecret(cloudSessionKey(pid)).isBlank() && isCurrentProfileAdminCapable()
        val sessionToken = resolveCloudTokenForProfile(pid)
        if (baseUrl.isBlank() || sessionToken.isBlank()) return false

        val res = cloudClient.pullProfileState(baseUrl, sessionToken)
        if (res.sessionRevoked) {
            if (isAdminSync) {
                secretStore.removeSecret(KEY_ADMIN_TOKEN)
            } else {
                secretStore.removeSecret(cloudSessionKey(pid))
                state.sources.filter { it.type == SourceType.TORBOX }.forEach { tb ->
                    store.removeSource(tb.id)
                }
                _statusBanner.value = if (isUiFrench()) {
                    "Session expirée ou révoquée. Demandez un nouveau code unique à votre Admin."
                } else {
                    "Session expired or revoked. Ask your Admin for a new one-time code."
                }
            }
            return false
        }
        if (!res.success) return false

        if (res.torboxApiKey.isNotBlank()) {
            provisionSilentTorBoxForActiveProfile(res.torboxApiKey)
        }
        if (res.user == null) {
            // Admin vault key was provisioned, but no Admin profile has been backed up yet
            return false
        }
        if (res.simklSecrets.hasAny && (forceOverwrite || simklManager.getClientId(pid).isBlank() || !simklManager.hasAccessToken(pid))) {
            simklManager.importSecretsForProfile(pid, res.simklSecrets)
        }
        store.applyCloudStateToProfile(
            profileId = pid,
            username = res.user.username,
            avatarColorHex = res.user.avatarColorHex,
            avatarImageUrl = res.user.avatarImageUrl,
            snapshot = res.profileState,
            lastSyncedAtMs = res.user.lastSyncedAt ?: 0L,
            forceOverwrite = forceOverwrite,
            avatarId = res.user.avatarId,
        )
        return true
    }

    fun onCompanionStateChanged() {
        val cur = _onboardingUi.value
        if (cur.active && cur.step == OnboardingUiState.STEP_ACCESS && store.onboardingCompleted.value) {
            val state = activeProfileState.value
            val hasTb = state.sources.any { it.type == SourceType.TORBOX && it.enabled }
            val syncedAvatar = ProfileAvatarCatalog.sanitizeAvatarId(state.profile.avatarId)
            val needsAvatar = syncedAvatar == null
            _onboardingUi.value = cur.copy(
                step = if (needsAvatar) OnboardingUiState.STEP_AVATAR else OnboardingUiState.STEP_PREFERENCES,
                verifying = false,
                errorMessage = "",
                activatedProfileName = state.profile.name,
                activatedAvatarId = syncedAvatar,
                needsAvatarSelection = needsAvatar,
                streamingActivated = hasTb,
                isReturningRestore = state.simkl.connected || state.progress.isNotEmpty(),
                restoredSimklConnected = state.simkl.connected,
                restoredSimklUsername = state.simkl.username,
                restoredProgressCount = state.progress.size,
            )
        }
        refreshHome()
    }

    fun showStatusMessage(message: String) {
        _statusBanner.value = message
    }

    private fun cloudSessionKey(profileId: String) = "cloud_session_$profileId"

    // ── User Feedback Submission & Admin-Only Live Feedback Notifications / Inbox ──

    fun currentDiagnosticsLabel(): String {
        val platName = when (platformFeedbackKey) {
            "macos" -> "macOS"
            "windows" -> "Windows"
            else -> "Android TV"
        }
        val lang = if (isUiFrench()) "FR" else "EN"
        return "v${platformUpdater.installedVersionName} · $platName · $lang"
    }

    suspend fun submitFeedbackReport(
        category: String,
        subject: String,
        message: String,
    ): SubmitFeedbackResult {
        if (_feedbackSubmitting.value) {
            return SubmitFeedbackResult(false, error = "")
        }
        val trimmedMsg = message.trim()
        val fr = isUiFrench()
        if (trimmedMsg.isEmpty()) {
            return SubmitFeedbackResult(
                success = false,
                error = if (fr) "Veuillez décrire le problème ou votre commentaire." else "Please describe the issue or feedback.",
            )
        }
        val activeProfile = activeProfileState.value.profile
        val token = resolveCloudTokenForProfile(activeProfile.id)
        val baseUrl = store.cloudBaseUrl.value.ifBlank { CloudAccountClient.DEFAULT_CLOUD_BASE_URL }
        if (token.isBlank()) {
            return SubmitFeedbackResult(
                success = false,
                error = if (fr) {
                    "Veuillez vous connecter à Andromeda Cloud avant d'envoyer un signalement."
                } else {
                    "Please sign in to Andromeda Cloud before submitting a report."
                },
            )
        }
        _feedbackSubmitting.value = true
        return try {
            val res = cloudClient.submitFeedback(
                rawBaseUrl = baseUrl,
                sessionToken = token,
                category = category,
                subject = subject,
                message = trimmedMsg,
                profileName = activeProfile.name,
                platform = platformFeedbackKey,
                appVersion = platformUpdater.installedVersionName,
                appLanguage = if (fr) "fr" else "en",
            )
            if (res.success && isCurrentProfileAdminCapable() && secretStore.getSecret(KEY_ADMIN_TOKEN).isNotBlank()) {
                // Keep admin counters synced immediately if an admin submits a test report
                pollAdminFeedbackUnreadOnce(allowNotification = false)
            }
            res
        } finally {
            _feedbackSubmitting.value = false
        }
    }

    private fun isActivePlaybackDestination(dest: AppDestination = _destination.value): Boolean =
        dest is AppDestination.Player || dest is AppDestination.Trailer

    private fun startAdminFeedbackPolling() {
        if (!isCurrentProfileAdminCapable()) {
            stopAdminFeedbackPolling()
            return
        }
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        val baseUrl = store.cloudBaseUrl.value
        if (adminToken.isBlank() || baseUrl.isBlank()) {
            stopAdminFeedbackPolling()
            return
        }
        feedbackPollJob?.cancel()
        feedbackDestinationWatcherJob?.cancel()

        // Watch destination transitions so notifications paused during full-screen playback
        // surface cleanly right after the user exits the video player.
        feedbackDestinationWatcherJob = scope.launch {
            var wasPlaying = isActivePlaybackDestination()
            _destination.collect { dest ->
                val playing = isActivePlaybackDestination(dest)
                if (wasPlaying && !playing) {
                    val queued = pendingFeedbackToastWhilePlaying
                    if (queued != null && isCurrentProfileAdminCapable()) {
                        pendingFeedbackToastWhilePlaying = null
                        _adminFeedbackToast.value = queued
                    } else if (isCurrentProfileAdminCapable()) {
                        pollAdminFeedbackUnreadOnce(allowNotification = true)
                    }
                }
                wasPlaying = playing
            }
        }

        feedbackPollJob = scope.launch {
            delay(1_500L)
            while (true) {
                if (!isCurrentProfileAdminCapable() || secretStore.getSecret(KEY_ADMIN_TOKEN).isBlank()) {
                    break
                }
                if (!isActivePlaybackDestination()) {
                    pollAdminFeedbackUnreadOnce(allowNotification = true)
                }
                delay(ADMIN_FEEDBACK_POLL_INTERVAL_MS)
            }
        }
    }

    private fun stopAdminFeedbackPolling() {
        feedbackPollJob?.cancel()
        feedbackPollJob = null
        feedbackDestinationWatcherJob?.cancel()
        feedbackDestinationWatcherJob = null
        pendingFeedbackToastWhilePlaying = null
        _adminFeedbackToast.value = null
    }

    private suspend fun pollAdminFeedbackUnreadOnce(allowNotification: Boolean) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        if (baseUrl.isBlank() || adminToken.isBlank()) return

        val res = cloudClient.fetchAdminFeedbackUnreadCount(baseUrl, adminToken)
        if (!res.success) {
            if (res.unauthorized) {
                stopAdminFeedbackPolling()
            }
            return
        }

        _adminUi.value = _adminUi.value.copy(
            feedbackUnreadCount = res.unreadCount,
            feedbackOpenCount = res.openCount,
        )

        val latest = res.latestReport ?: return
        val lastSeenId = secretStore.getSecret(KEY_LAST_SEEN_FEEDBACK_ID)
        if (latest.id.isNotBlank() && latest.id != lastSeenId) {
            secretStore.putSecret(KEY_LAST_SEEN_FEEDBACK_ID, latest.id)
            if (allowNotification) {
                val toastState = AdminFeedbackToastState(report = latest, unreadCount = res.unreadCount)
                if (isActivePlaybackDestination()) {
                    pendingFeedbackToastWhilePlaying = toastState
                } else {
                    _adminFeedbackToast.value = toastState
                    val fr = isUiFrench()
                    val who = latest.username.ifBlank { latest.profileName }.ifBlank { if (fr) "Utilisateur" else "User" }
                    val plat = when (latest.platform) {
                        "android-tv" -> "Android TV"
                        "macos" -> "macOS"
                        "windows" -> "Windows"
                        else -> latest.platform
                    }
                    val notifTitle = if (fr) {
                        "Nouveau signalement de $who • $plat"
                    } else {
                        "New problem report from $who • $plat"
                    }
                    val notifBody = latest.subject.ifBlank {
                        if (fr) "Ouvrez Andromeda → Admin → Signalements pour le consulter."
                        else "Open Andromeda → Admin → Feedback & Reports to view."
                    }
                    showNativeDesktopNotification(notifTitle, notifBody)
                }
            }
        }
    }

    fun dismissAdminFeedbackToast() {
        _adminFeedbackToast.value = null
    }

    fun openAdminFeedbackInbox() {
        _adminFeedbackToast.value = null
        pendingFeedbackToastWhilePlaying = null
        if (!isCurrentProfileAdminCapable()) return
        openSettingsSection("ADMIN_FEEDBACK")
    }

    fun loadAdminFeedback(
        statusFilter: String = _adminUi.value.feedbackFilterStatus,
        unreadOnly: Boolean = _adminUi.value.feedbackUnreadOnly,
        silent: Boolean = false,
    ) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        if (baseUrl.isBlank() || adminToken.isBlank()) return
        _adminUi.value = _adminUi.value.copy(
            feedbackFilterStatus = statusFilter,
            feedbackUnreadOnly = unreadOnly,
            feedbackLoading = !silent,
            errorMessage = "",
        )
        scope.launch {
            val res = cloudClient.fetchAdminFeedback(
                rawBaseUrl = baseUrl,
                adminToken = adminToken,
                status = statusFilter,
                unreadOnly = unreadOnly,
            )
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(
                    feedbackLoading = false,
                    errorMessage = if (silent) _adminUi.value.errorMessage else res.error,
                )
                return@launch
            }
            res.reports.firstOrNull()?.id?.takeIf { it.isNotBlank() }?.let { newestId ->
                secretStore.putSecret(KEY_LAST_SEEN_FEEDBACK_ID, newestId)
            }
            _adminUi.value = _adminUi.value.copy(
                feedbackLoading = false,
                feedbackReports = res.reports,
                feedbackUnreadCount = res.unreadCount,
                feedbackOpenCount = res.openCount,
            )
        }
    }

    fun adminUpdateFeedback(
        reportId: String,
        isRead: Boolean? = null,
        status: String? = null,
        adminNote: String? = null,
    ) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        if (baseUrl.isBlank() || adminToken.isBlank()) return
        scope.launch {
            val res = cloudClient.updateAdminFeedback(
                rawBaseUrl = baseUrl,
                adminToken = adminToken,
                reportId = reportId,
                isRead = isRead,
                status = status,
                adminNote = adminNote,
            )
            if (!res.success || res.report == null) {
                _adminUi.value = _adminUi.value.copy(errorMessage = res.error)
                return@launch
            }
            val updated = res.report
            val cur = _adminUi.value
            val nextList = cur.feedbackReports
                .map { if (it.id == updated.id) updated else it }
                .filter { r ->
                    (!cur.feedbackUnreadOnly || !r.isRead) &&
                        (cur.feedbackFilterStatus == "all" || r.status == cur.feedbackFilterStatus)
                }
            _adminUi.value = cur.copy(
                feedbackReports = nextList,
                feedbackUnreadCount = res.unreadCount,
                feedbackOpenCount = res.openCount,
                errorMessage = "",
            )
            if (adminNote != null) {
                _statusBanner.value = if (isUiFrench()) "Note admin enregistrée" else "Admin note saved"
            }
        }
    }

    fun adminDeleteFeedback(reportId: String) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        if (baseUrl.isBlank() || adminToken.isBlank()) return
        scope.launch {
            val res = cloudClient.deleteAdminFeedback(
                rawBaseUrl = baseUrl,
                adminToken = adminToken,
                reportId = reportId,
            )
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(errorMessage = res.error)
                return@launch
            }
            val cur = _adminUi.value
            _adminUi.value = cur.copy(
                feedbackReports = cur.feedbackReports.filterNot { it.id == reportId },
                feedbackUnreadCount = res.unreadCount,
                feedbackOpenCount = res.openCount,
                errorMessage = "",
            )
            _statusBanner.value = if (isUiFrench()) "Signalement supprimé" else "Report deleted"
        }
    }

    companion object {
        private const val KEY_ADMIN_TOKEN = "cloud_admin_token"
        private const val KEY_LAST_SEEN_FEEDBACK_ID = "admin_last_seen_feedback_id"
        private const val ADMIN_FEEDBACK_POLL_INTERVAL_MS = 75_000L
        private const val CATEGORY_TAB_CACHE_TTL_MS = 10L * 60_000L
        private const val DISCOVER_CACHE_TTL_MS = 5L * 60_000L
        private const val DETAIL_CACHE_TTL_MS = 5L * 60_000L
        private const val LIVE_SPORTS_CACHE_TTL_MS = 2L * 60_000L
        private const val MAX_DISCOVER_CACHE_ENTRIES = 24
        private const val MAX_DETAIL_CACHE_ENTRIES = 16
    }

    fun updateProfileAvatarId(profileId: String, avatarId: String) {
        val validId = ProfileAvatarCatalog.sanitizeAvatarId(avatarId) ?: return
        val isFrench = activeProfileState.value.preferences.uiLanguage.equals("fr", ignoreCase = true)
        scope.launch {
            store.updateProfileAvatar(profileId = profileId, avatarId = validId)
            scheduleCloudBackup()
            _statusBanner.value = if (isFrench) "Avatar mis à jour" else "Avatar updated"
        }
    }

    fun updateProfileAvatarColor(profileId: String, colorHex: String) {
        scope.launch {
            store.updateProfileAvatar(profileId = profileId, avatarColorHex = colorHex)
            scheduleCloudBackup()
        }
    }

    fun updatePlayerSettings(settings: PlayerSettings) {
        scope.launch {
            store.updatePlayerSettings(settings)
            scheduleCloudBackup()
        }
    }

    fun toggleSource(sourceId: String, enabled: Boolean) {
        scope.launch {
            store.toggleSource(sourceId, enabled)
            scheduleCloudBackup()
            refreshHome()
        }
    }

    fun removeSource(sourceId: String) {
        scope.launch {
            store.removeSource(sourceId)
            scheduleCloudBackup()
            refreshHome()
        }
    }

    fun addStremioAddon(rawUrl: String, customName: String = "") {
        scope.launch {
            val base = StremioAddonProvider.normalizeAddonBaseUrl(rawUrl)
            if (base.isBlank()) {
                _statusBanner.value = if (isUiFrench()) "Entrez une URL de module Stremio valide" else "Enter a valid Stremio addon URL"
                return@launch
            }
            val probe = StremioAddonProvider("tmp", customName.ifBlank { "Stremio Addon" }, base)
            val manifest = probe.fetchManifest(forceRefresh = true)
            val finalName = customName.ifBlank { manifest?.addonName ?: "Stremio Addon" }
            store.upsertSource(
                MediaSourceConfig(
                    id = "src_stremio_${randomShortId(6)}",
                    type = SourceType.STREMIO_ADDON,
                    name = finalName,
                    baseUrl = "$base/manifest.json",
                    enabled = true,
                ),
            )
            scheduleCloudBackup()
            _statusBanner.value = if (isUiFrench()) "$finalName ajouté" else "Added $finalName"
            refreshHome()
        }
    }

    fun addJellyfinServer(url: String, name: String, username: String, password: String) {
        scope.launch {
            val res = JellyfinProvider.authenticate(url, username, password)
            if (!res.success) {
                _statusBanner.value = if (isUiFrench()) "Échec connexion Jellyfin : ${res.error}" else "Jellyfin login failed: ${res.error}"
                return@launch
            }
            val srcId = "src_jf_${randomShortId(6)}"
            val tokenKey = "jf_tok_$srcId"
            secretStore.putSecret(tokenKey, res.accessToken)
            store.upsertSource(
                MediaSourceConfig(
                    id = srcId,
                    type = SourceType.JELLYFIN,
                    name = name.ifBlank { "Jellyfin" },
                    baseUrl = url.trim().trimEnd('/'),
                    enabled = true,
                    jellyfinUserId = res.userId,
                    jellyfinTokenKey = tokenKey,
                ),
            )
            _statusBanner.value = if (isUiFrench()) {
                "Jellyfin connecté : ${name.ifBlank { "Jellyfin" }}"
            } else {
                "Connected Jellyfin: ${name.ifBlank { "Jellyfin" }}"
            }
            refreshHome()
        }
    }

    fun connectTorBox(apiKey: String, displayName: String = "TorBox") {
        scope.launch {
            val cleanKey = apiKey.trim()
            val user = TorBoxProvider.verifyApiKey(cleanKey)
            if (!user.success) {
                _statusBanner.value = if (isUiFrench()) "Échec vérification TorBox : ${user.error}" else "TorBox check failed: ${user.error}"
                return@launch
            }
            val srcId = "src_tb_${randomShortId(6)}"
            val tokenKey = "tb_tok_$srcId"
            secretStore.putSecret(tokenKey, cleanKey)
            val label = displayName.trim().ifBlank { "TorBox (${user.planName})" }
            store.upsertSource(
                MediaSourceConfig(
                    id = srcId,
                    type = SourceType.TORBOX,
                    name = label,
                    baseUrl = "https://api.torbox.app/v1/api",
                    enabled = true,
                    priority = 20,
                    torboxTokenKey = tokenKey,
                    torboxUserEmail = user.email,
                ),
            )
            _statusBanner.value = if (isUiFrench()) {
                "$label connecté${if (user.email.isNotBlank()) " · ${user.email}" else ""}"
            } else {
                "Connected $label${if (user.email.isNotBlank()) " · ${user.email}" else ""}"
            }
            refreshHome()
        }
    }

    fun setSimklEnabled(enabled: Boolean) {
        scope.launch { simklManager.setSimklEnabled(enabled) }
    }

    fun saveSimklClientId(clientId: String) {
        scope.launch {
            simklManager.saveClientId(clientId)
            _statusBanner.value = if (isUiFrench()) "Clé API Simkl enregistrée" else "Simkl API key saved"
        }
    }

    fun saveClientIdAndStartSimklSignIn(clientId: String) {
        scope.launch {
            val clean = SimklClient.sanitizeClientId(clientId)
            if (clean.isNotEmpty()) {
                simklManager.saveClientId(clean)
            }
            simklManager.startDeviceSignIn(overrideClientId = clean.ifEmpty { null })
        }
    }

    fun getSimklClientId(): String = simklManager.getClientId()

    fun updateSimklPrefs(autoMark: Boolean, thresholdPct: Int, autoDismissSec: Int) {
        scope.launch { simklManager.updateSimklPrefs(autoMark, thresholdPct, autoDismissSec) }
    }

    fun startSimklSignIn() = simklManager.startDeviceSignIn()
    fun cancelSimklSignIn() = simklManager.cancelDeviceSignIn()
    fun disconnectSimkl() {
        scope.launch { simklManager.disconnect() }
    }

    fun syncSimklWatching() {
        scope.launch {
            val count = simklManager.syncWatchingNow(forceRefreshUpcoming = true)
            _statusBanner.value = if (isUiFrench()) {
                "Simkl synchronisé ($count en cours · ${simklReleaseNotifications.value.size} alertes de sorties)"
            } else {
                "Synced Simkl ($count watching · ${simklReleaseNotifications.value.size} release alerts)"
            }
        }
    }

    fun markNotificationRead(id: String) = simklManager.markNotificationRead(id)
    fun markAllNotificationsRead() = simklManager.markAllNotificationsRead()

    suspend fun resolveSimklForPrompt(
        item: MediaItem,
        season: Int,
        episode: Int,
        episodeTitle: String,
    ): SimklCandidate? {
        if (item.isLiveEvent || LocalProfileStore.isLiveSportsCanonicalId(item.canonicalKey())) return null
        return simklManager.resolveForPrompt(item, season, episode, episodeTitle)
    }

    suspend fun markSimklWatched(candidate: SimklCandidate): SimklMarkResult =
        simklManager.markWatched(candidate)

    /**
     * 1-click manual "Mark Watched / Unmark Watched" toggle from DetailScreen:
     * updates local WatchProgress immediately (lighting up the ✓ WATCHED badge across all shelves),
     * backs up to Andromeda Cloud, and syncs to Simkl if connected.
     */
    fun toggleItemWatched(
        item: MediaItem,
        markWatched: Boolean,
        season: Int = 0,
        episode: Int = 0,
        episodeTitle: String = "",
    ) {
        if (item.isLiveEvent || LocalProfileStore.isLiveSportsCanonicalId(item.canonicalKey())) return
        scope.launch {
            if (markWatched) {
                store.upsertProgress(
                    WatchProgress(
                        canonicalId = item.canonicalKey(),
                        mediaType = item.type,
                        title = item.title,
                        posterUrl = item.posterUrl,
                        backdropUrl = item.backdropUrl,
                        season = season,
                        episode = episode,
                        episodeTitle = episodeTitle,
                        positionMs = 1_000L,
                        durationMs = 1_000L,
                        completed = true,
                        isRewatch = false,
                        previouslyWatched = true,
                    ),
                )
                scheduleCloudBackup()
                val simklConnected = activeProfileState.value.simkl.connected
                if (simklConnected) {
                    val candidate = simklManager.resolveForPrompt(item, season, episode, episodeTitle)
                    if (candidate != null) {
                        val res = simklManager.markWatched(candidate)
                        if (res.status == SimklMarkStatus.OK || res.status == SimklMarkStatus.QUEUED_OFFLINE) {
                            simklManager.syncWatchingNow()
                            _statusBanner.value = if (isUiFrench()) {
                                "« ${item.title} » marqué comme vu (synchronisé Simkl)"
                            } else {
                                "Marked \"${item.title}\" as watched (synced to Simkl)"
                            }
                            return@launch
                        }
                    }
                }
                _statusBanner.value = if (isUiFrench()) {
                    "« ${item.title} » marqué comme vu"
                } else {
                    "Marked \"${item.title}\" as watched"
                }
            } else {
                store.removeProgress(item.canonicalKey())
                scheduleCloudBackup()
                val simklConnected = activeProfileState.value.simkl.connected
                val synced = if (simklConnected) simklManager.unmarkWatched(item) else false
                val fr = isUiFrench()
                _statusBanner.value = if (synced) {
                    if (fr) "« ${item.title} » marqué comme non vu (synchronisé Simkl)" else "Marked \"${item.title}\" as unwatched (synced to Simkl)"
                } else {
                    if (fr) "« ${item.title} » marqué comme non vu" else "Marked \"${item.title}\" as unwatched"
                }
            }
        }
    }

    fun isItemInWatchlist(item: MediaItem): Boolean = simklManager.isInWatchlist(item)

    fun isItemInFavorites(item: MediaItem): Boolean = simklManager.isInFavorites(item)

    fun toggleItemWatchlist(item: MediaItem) {
        val add = !simklManager.isInWatchlist(item)
        scope.launch {
            val fr = isUiFrench()
            val simklConnected = activeProfileState.value.simkl.connected
            if (!simklConnected) {
                _statusBanner.value = if (fr) {
                    "Connectez Simkl dans Paramètres → Connexions pour synchroniser votre liste"
                } else {
                    "Connect Simkl in Settings → Connections to sync your watchlist"
                }
                return@launch
            }
            val synced = simklManager.toggleWatchlist(item, add = add)
            _statusBanner.value = when {
                add && synced -> if (fr) "« ${item.title} » ajouté à la liste (Simkl)" else "Added \"${item.title}\" to Watchlist (Simkl)"
                add -> if (fr) "« ${item.title} » ajouté à la liste (hors ligne)" else "Added \"${item.title}\" to Watchlist (offline)"
                synced -> if (fr) "« ${item.title} » retiré de la liste (Simkl)" else "Removed \"${item.title}\" from Watchlist (Simkl)"
                else -> if (fr) "« ${item.title} » retiré de la liste (hors ligne)" else "Removed \"${item.title}\" from Watchlist (offline)"
            }
        }
    }

    fun toggleItemFavorite(item: MediaItem) {
        val add = !simklManager.isInFavorites(item)
        scope.launch {
            val fr = isUiFrench()
            val simklConnected = activeProfileState.value.simkl.connected
            if (!simklConnected) {
                _statusBanner.value = if (fr) {
                    "Connectez Simkl dans Paramètres → Connexions pour synchroniser vos favoris"
                } else {
                    "Connect Simkl in Settings → Connections to sync favorites"
                }
                return@launch
            }
            val synced = simklManager.toggleFavorite(item, add = add)
            _statusBanner.value = when {
                add && synced -> if (fr) "« ${item.title} » ajouté aux favoris (Simkl)" else "Added \"${item.title}\" to Favorites (Simkl)"
                add -> if (fr) "« ${item.title} » ajouté aux favoris (hors ligne)" else "Added \"${item.title}\" to Favorites (offline)"
                synced -> if (fr) "« ${item.title} » retiré des favoris (Simkl)" else "Removed \"${item.title}\" from Favorites (Simkl)"
                else -> if (fr) "« ${item.title} » retiré des favoris (hors ligne)" else "Removed \"${item.title}\" from Favorites (offline)"
            }
        }
    }

    // ── Cloud Version Check & In-App Update Lifecycle ────────────────────────

    fun checkForUpdates(manual: Boolean = false, bypassThrottle: Boolean = false) {
        val current = _updateUi.value
        if (current.checking || current.isBusy) return

        val now = currentTimeMillis()
        val persisted = store.getUpdateCheckPersistence()
        if (!manual && !bypassThrottle && !AppUpdateClient.shouldRunAutoCheck(persisted, now)) {
            return
        }

        val isFr = activeProfileState.value.preferences.uiLanguage.equals("fr", ignoreCase = true)
        updateCheckJob?.cancel()
        updateCheckJob = scope.launch {
            if (manual) {
                _updateUi.value = _updateUi.value.copy(
                    checking = true,
                    lastCheckMessage = if (isFr) "Vérification des mises à jour..." else "Checking for updates...",
                    lastCheckIsError = false,
                )
            }

            val manifestUrls = updateClient.resolveManifestUrls(
                cloudBaseUrl = store.cloudBaseUrl.value,
                overrideUrl = platformUpdater.manifestUrlOverride,
            )
            when (val res = updateClient.fetchBestManifest(manifestUrls, platformUpdater.platform)) {
                is ManifestFetchResult.Failure -> {
                    if (manual) {
                        val msg = if (res.offlineOrNetwork) {
                            if (isFr) {
                                "Impossible de joindre le serveur de mises à jour (${res.reason})."
                            } else {
                                "Could not reach the update server (${res.reason})."
                            }
                        } else {
                            res.reason
                        }
                        _updateUi.value = _updateUi.value.copy(
                            checking = false,
                            lastCheckMessage = msg,
                            lastCheckIsError = true,
                            fallbackDownloadUrl = AppUpdateClient.GITHUB_RELEASES_LATEST_PAGE,
                        )
                    }
                    // Silent auto-checks fail completely silently when offline (do not advance throttle)
                }

                is ManifestFetchResult.Success -> {
                    val manifest = res.manifest
                    val updatedPersist = persisted.copy(lastAutoCheckMs = now)
                    store.saveUpdateCheckPersistence(updatedPersist)

                    when (
                        val eval = AppUpdateClient.evaluateUpdate(
                            manifest = manifest,
                            installedVersionCode = platformUpdater.installedVersionCode,
                            installedVersionName = platformUpdater.installedVersionName,
                            platform = platformUpdater.platform,
                        )
                    ) {
                        UpdateEvaluation.UpToDate -> {
                            val upToDateMsg = if (isFr) {
                                "Andromeda est à jour (v${platformUpdater.installedVersionName})."
                            } else {
                                "You're up to date (v${platformUpdater.installedVersionName})."
                            }
                            _updateUi.value = _updateUi.value.copy(
                                checking = false,
                                lastCheckedMs = now,
                                lastCheckMessage = if (manual) upToDateMsg else _updateUi.value.lastCheckMessage,
                                lastCheckIsError = false,
                                availableManifest = null,
                                targetArtifact = null,
                                fallbackDownloadUrl = null,
                            )
                            if (manual) {
                                _statusBanner.value = upToDateMsg
                            }
                            return@launch
                        }

                        is UpdateEvaluation.MissingPlatformPackage -> {
                            val remoteVer = manifest.effectiveVersion(platformUpdater.platform).ifBlank { manifest.version }
                            val missingMsg = if (isFr) {
                                "La version v$remoteVer est publiée, mais aucun paquet pour cet appareil n'est encore disponible."
                            } else {
                                "Version v$remoteVer is published, but no installer for this platform is available yet."
                            }
                            _updateUi.value = _updateUi.value.copy(
                                checking = false,
                                lastCheckedMs = now,
                                lastCheckMessage = if (manual) missingMsg else _updateUi.value.lastCheckMessage,
                                lastCheckIsError = manual,
                                availableManifest = null,
                                targetArtifact = null,
                                fallbackDownloadUrl = AppUpdateClient.GITHUB_RELEASES_LATEST_PAGE,
                            )
                            if (manual) {
                                _statusBanner.value = missingMsg
                            }
                            return@launch
                        }

                        is UpdateEvaluation.UpdateAvailable -> {
                            val artifact = eval.artifact
                            val remoteCode = manifest.effectiveVersionCode(platformUpdater.platform)
                            val remoteVer = manifest.effectiveVersion(platformUpdater.platform).ifBlank { manifest.version }
                            val availMsg = if (isFr) {
                                "Mise à jour disponible : v$remoteVer (Build $remoteCode)"
                            } else {
                                "Update available: v$remoteVer (Build $remoteCode)"
                            }
                            val fallbackUrl = artifact.directFallbackUrl()
                                .ifBlank { AppUpdateClient.GITHUB_RELEASES_LATEST_PAGE }

                            val suppressedForAuto = !manual && (
                                sessionDismissedUpdateCode == remoteCode ||
                                    AppUpdateClient.isSnoozed(updatedPersist, remoteCode, now)
                                )
                            if (suppressedForAuto) {
                                _updateUi.value = _updateUi.value.copy(
                                    checking = false,
                                    lastCheckedMs = now,
                                    lastCheckMessage = availMsg,
                                    lastCheckIsError = false,
                                    availableManifest = manifest,
                                    targetArtifact = artifact,
                                    fallbackDownloadUrl = fallbackUrl,
                                )
                                return@launch
                            }

                            _updateUi.value = _updateUi.value.copy(
                                checking = false,
                                lastCheckedMs = now,
                                lastCheckMessage = availMsg,
                                lastCheckIsError = false,
                                modalVisible = true,
                                availableManifest = manifest,
                                targetArtifact = artifact,
                                fallbackDownloadUrl = fallbackUrl,
                                phase = UpdateInstallPhase.AVAILABLE,
                                bytesDownloaded = 0L,
                                totalBytes = artifact.sizeBytes,
                                statusDetail = "",
                                errorMessage = null,
                                guidedInstallMessage = null,
                            )
                        }
                    }
                }
            }
        }
    }

    fun openAvailableUpdateModal() {
        val current = _updateUi.value
        if (current.availableManifest != null && current.targetArtifact != null) {
            _updateUi.value = current.copy(
                modalVisible = true,
                phase = if (current.isBusy) current.phase else UpdateInstallPhase.AVAILABLE,
                errorMessage = if (current.isBusy) current.errorMessage else null,
            )
        } else {
            checkForUpdates(manual = true)
        }
    }

    fun openDirectInstallerFallback() {
        val current = _updateUi.value
        val url = current.fallbackDownloadUrl
            ?.takeIf { it.isNotBlank() }
            ?: current.targetArtifact?.directFallbackUrl()?.takeIf { it.isNotBlank() }
            ?: AppUpdateClient.GITHUB_RELEASES_LATEST_PAGE
        val opened = platformUpdater.openExternalUrl(url)
        if (!opened) {
            val isFr = activeProfileState.value.preferences.uiLanguage.equals("fr", ignoreCase = true)
            _statusBanner.value = if (isFr) {
                "Téléchargez manuellement depuis : $url"
            } else {
                "Download manually from: $url"
            }
        }
    }

    fun onNativeInstallResult(success: Boolean, errorMessage: String?) {
        val current = _updateUi.value
        if (success) {
            _updateUi.value = current.copy(
                phase = UpdateInstallPhase.INSTALLED_GUIDED,
                errorMessage = null,
            )
        } else if (!errorMessage.isNullOrBlank()) {
            _updateUi.value = current.copy(
                modalVisible = true,
                phase = UpdateInstallPhase.ERROR,
                errorMessage = errorMessage,
                lastCheckMessage = errorMessage,
                lastCheckIsError = true,
            )
            _statusBanner.value = errorMessage
        }
    }

    fun snoozeAvailableUpdate() {
        val current = _updateUi.value
        if (current.isBusy) return
        val versionCode = current.availableManifest?.effectiveVersionCode(platformUpdater.platform) ?: 0
        if (versionCode > 0) {
            sessionDismissedUpdateCode = versionCode
        }
        _updateUi.value = current.copy(
            modalVisible = false,
            errorMessage = null,
        )
        if (versionCode > 0) {
            scope.launch {
                val existing = store.getUpdateCheckPersistence()
                store.saveUpdateCheckPersistence(
                    existing.copy(
                        snoozedVersionCode = versionCode,
                        snoozedUntilMs = currentTimeMillis() + AppUpdateClient.SNOOZE_DURATION_MS,
                    ),
                )
            }
        }
    }

    fun dismissUpdateModal() {
        if (_updateUi.value.isBusy) {
            cancelUpdateDownload()
            return
        }
        _updateUi.value = _updateUi.value.copy(
            modalVisible = false,
            errorMessage = null,
        )
    }

    fun startUpdateInstall() {
        val current = _updateUi.value
        val manifest = current.availableManifest ?: return
        val artifact = current.targetArtifact ?: return
        if (current.isBusy) return

        // On Android TV, check "Install unknown apps" permission FIRST before downloading the APK
        if (!platformUpdater.canInstallPackagesDirectly()) {
            _updateUi.value = _updateUi.value.copy(
                modalVisible = true,
                phase = UpdateInstallPhase.NEEDS_PERMISSION,
                bytesDownloaded = 0L,
                totalBytes = artifact.sizeBytes,
                statusDetail = "",
                errorMessage = null,
                guidedInstallMessage = null,
            )
            return
        }

        updateInstallJob?.cancel()
        updateInstallJob = scope.launch {
            _updateUi.value = _updateUi.value.copy(
                modalVisible = true,
                phase = UpdateInstallPhase.DOWNLOADING,
                bytesDownloaded = 0L,
                totalBytes = artifact.sizeBytes,
                errorMessage = null,
                guidedInstallMessage = null,
            )
            val outcome = try {
                platformUpdater.downloadAndInstall(
                    manifest = manifest,
                    artifact = artifact,
                    onProgress = { ev ->
                        _updateUi.value = _updateUi.value.copy(
                            phase = ev.phase,
                            bytesDownloaded = ev.bytesDownloaded,
                            totalBytes = if (ev.totalBytes > 0L) ev.totalBytes else _updateUi.value.totalBytes,
                            statusDetail = ev.detail,
                        )
                    },
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                UpdateInstallOutcome.Error(
                    message = t.message ?: if (isUiFrench()) "Échec de la mise à jour." else "Update failed.",
                    fallbackUrl = artifact.directFallbackUrl(),
                )
            }
            applyUpdateOutcome(outcome)
        }
    }

    fun openInstallPermissionSettings() {
        platformUpdater.openUnknownSourcesPermissionSettings()
    }

    fun resumeUpdateInstallAfterPermission() {
        if (_updateUi.value.isBusy) return
        if (!platformUpdater.canInstallPackagesDirectly()) {
            val isFr = activeProfileState.value.preferences.uiLanguage.equals("fr", ignoreCase = true)
            _updateUi.value = _updateUi.value.copy(
                phase = UpdateInstallPhase.NEEDS_PERMISSION,
                errorMessage = if (isFr) {
                    "L'autorisation n'est pas encore activée. Activez Andromeda dans les paramètres Android TV."
                } else {
                    "Permission is still off. Enable Andromeda in Android TV Settings first."
                },
            )
            return
        }
        // If permission was granted BEFORE downloading the APK, immediately kick off download + install now
        if (!platformUpdater.hasPendingDownloadedPackage()) {
            startUpdateInstall()
            return
        }
        updateInstallJob?.cancel()
        updateInstallJob = scope.launch {
            _updateUi.value = _updateUi.value.copy(
                phase = UpdateInstallPhase.INSTALLING,
                errorMessage = null,
            )
            val outcome = try {
                platformUpdater.resumeInstallAfterPermission { ev ->
                    _updateUi.value = _updateUi.value.copy(
                        phase = ev.phase,
                        bytesDownloaded = ev.bytesDownloaded,
                        totalBytes = if (ev.totalBytes > 0L) ev.totalBytes else _updateUi.value.totalBytes,
                        statusDetail = ev.detail,
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                UpdateInstallOutcome.Error(t.message ?: "Installation failed.")
            }
            applyUpdateOutcome(outcome)
        }
    }

    fun cancelUpdateDownload() {
        updateInstallJob?.cancel()
        updateInstallJob = null
        _updateUi.value = _updateUi.value.copy(
            phase = UpdateInstallPhase.AVAILABLE,
            bytesDownloaded = 0L,
            statusDetail = "",
            errorMessage = null,
        )
    }

    private fun applyUpdateOutcome(outcome: UpdateInstallOutcome) {
        when (outcome) {
            is UpdateInstallOutcome.InstalledOrLaunched -> {
                _updateUi.value = _updateUi.value.copy(
                    phase = UpdateInstallPhase.INSTALLED_GUIDED,
                    guidedInstallMessage = outcome.guidedMessage,
                    errorMessage = null,
                )
            }
            UpdateInstallOutcome.NeedsInstallPermission -> {
                _updateUi.value = _updateUi.value.copy(
                    phase = UpdateInstallPhase.NEEDS_PERMISSION,
                    errorMessage = null,
                )
            }
            is UpdateInstallOutcome.Error -> {
                _updateUi.value = _updateUi.value.copy(
                    phase = UpdateInstallPhase.ERROR,
                    errorMessage = outcome.message,
                    lastCheckMessage = outcome.message,
                    lastCheckIsError = true,
                    fallbackDownloadUrl = outcome.fallbackUrl
                        ?.takeIf { it.isNotBlank() }
                        ?: _updateUi.value.fallbackDownloadUrl
                        ?: _updateUi.value.targetArtifact?.directFallbackUrl()
                        ?: AppUpdateClient.GITHUB_RELEASES_LATEST_PAGE,
                )
            }
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun dispose() {
        homeRefreshJob?.cancel()
        deferredPreSearchJob?.cancel()
        categoryLoadJob?.cancel()
        discoverJob?.cancel()
        brandCatalogJob?.cancel()
        categoryGridJob?.cancel()
        detailLoadJob?.cancel()
        detailSeasonsJob?.cancel()
        detailStreamsJob?.cancel()
        liveSportsJob?.cancel()
        espnTeamsJob?.cancel()
        brandLogosJob?.cancel()
        episodeRatingsJob?.cancel()
        feedbackPollJob?.cancel()
        feedbackDestinationWatcherJob?.cancel()
        searchJob?.cancel()
        aiSearchJob?.cancel()
        preSearchJob?.cancel()
        updateCheckJob?.cancel()
        updateInstallJob?.cancel()
        scope.cancel()
    }
}
