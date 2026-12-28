package dev.couchplay.shared.ui

import dev.couchplay.shared.ui.components.AlertToastVariant
import dev.couchplay.shared.ui.i18n.stringsForLanguage
import dev.couchplay.shared.data.cloud.AdminFeedbackToastState
import dev.couchplay.shared.data.cloud.AdminUiState
import dev.couchplay.shared.data.cloud.AiSearchBannerState
import dev.couchplay.shared.data.cloud.CloudAccountClient
import dev.couchplay.shared.data.cloud.CloudProfileSnapshot
import dev.couchplay.shared.data.cloud.CloudSimklSecrets
import dev.couchplay.shared.data.cloud.FeedbackReportDto
import dev.couchplay.shared.data.cloud.IpRelayClient
import dev.couchplay.shared.data.cloud.IpRelayConfig
import dev.couchplay.shared.data.cloud.protectedPlayback
import dev.couchplay.shared.data.cloud.PlaybackRoutes
import dev.couchplay.shared.data.cloud.RelayPrefetch
import dev.couchplay.shared.data.cloud.SeriesGraphShowRatings
import dev.couchplay.shared.data.cloud.SportsAddonDto
import dev.couchplay.shared.data.cloud.SubmitFeedbackResult
import dev.couchplay.shared.data.simkl.SimklAuthUiState
import dev.couchplay.shared.data.simkl.SimklCandidate
import dev.couchplay.shared.data.simkl.SimklClient
import dev.couchplay.shared.data.simkl.SimklCustomList
import dev.couchplay.shared.data.simkl.SimklLibraryBundle
import dev.couchplay.shared.data.simkl.SimklListFetchResult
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
import dev.couchplay.shared.data.sources.DiscoverDecadeFilter
import dev.couchplay.shared.data.sources.DiscoverMediaFilter
import dev.couchplay.shared.data.sources.DiscoverMoodFilter
import dev.couchplay.shared.data.sources.DiscoverSortOption
import dev.couchplay.shared.data.sources.DiscoverYearFilter
import dev.couchplay.shared.data.sources.EspnSportsDirectory
import dev.couchplay.shared.data.sources.EspnTeam
import dev.couchplay.shared.data.sources.HybridSearchHeuristics
import dev.couchplay.shared.data.sources.JellyfinProvider
import dev.couchplay.shared.data.sources.LiveSportsProvider
import dev.couchplay.shared.data.sources.SourceManager
import dev.couchplay.shared.data.sources.StreamMetadataParser
import dev.couchplay.shared.data.sources.StremioAddonProvider
import dev.couchplay.shared.data.sources.TmdbCatalogProvider
import dev.couchplay.shared.data.sources.TorBoxDurationValidator
import dev.couchplay.shared.data.sources.TorBoxProvider
import dev.couchplay.shared.data.storage.LocalProfileStore
import dev.couchplay.shared.data.storage.SyncRepository
import dev.couchplay.shared.data.update.installedReleaseCarousel
import dev.couchplay.shared.data.update.readBundledReleaseManifest
import dev.couchplay.shared.data.update.AppUpdateClient
import dev.couchplay.shared.data.update.AppUpdateUiState
import dev.couchplay.shared.data.update.ManifestFetchResult
import dev.couchplay.shared.data.update.NoOpPlatformAppUpdater
import dev.couchplay.shared.data.update.PlatformAppUpdater
import dev.couchplay.shared.data.update.UpdateEvaluation
import dev.couchplay.shared.data.update.UpdateInstallOutcome
import dev.couchplay.shared.data.update.UpdateInstallPhase
import dev.couchplay.shared.data.update.UpdatePlatform
import dev.couchplay.shared.model.AppNotificationCategory
import dev.couchplay.shared.model.AppNotificationItem
import dev.couchplay.shared.model.CastMember
import dev.couchplay.shared.model.CatalogRow
import dev.couchplay.shared.model.ContentCategory
import dev.couchplay.shared.model.Episode
import dev.couchplay.shared.model.EpisodeKey
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.WatchStatus
import dev.couchplay.shared.model.watchStatusKey
import dev.couchplay.shared.model.withoutEpisode
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.HiddenCatalogRegistry
import dev.couchplay.shared.model.isHiddenCatalogPlaceholder
import dev.couchplay.shared.model.MediaSegment
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.MediaSourceConfig
import dev.couchplay.shared.model.MultiSourceRatings
import dev.couchplay.shared.model.NotificationFrequency
import dev.couchplay.shared.model.NotificationPreferences
import dev.couchplay.shared.model.PersonFilmography
import dev.couchplay.shared.model.PlayerSettings
import dev.couchplay.shared.model.SavedSimklListRef
import dev.couchplay.shared.model.ShowTrackPreference
import dev.couchplay.shared.model.ProfileAvatarCatalog
import dev.couchplay.shared.model.ProfileDataState
import dev.couchplay.shared.model.ShowProgressResolver
import dev.couchplay.shared.model.ShowWatchedHistory
import dev.couchplay.shared.model.SourceType
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.SubtitleLanguageFilter
import dev.couchplay.shared.model.SubtitleTrackOption
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.model.LiveLibrary
import dev.couchplay.shared.model.UserProfile
import dev.couchplay.shared.model.WatchProgress
import dev.couchplay.shared.model.WatchedIndex
import dev.couchplay.shared.model.WatchedTitleRecord
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import dev.couchplay.shared.platform.isoUtcFromEpochMs
import dev.couchplay.shared.platform.localDateIsoToday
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
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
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
    LIVE_CREATORS,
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
    val requestSubmitting: Boolean = false,
    val requestErrorMessage: String = "",
    val codeRequestCompleted: Boolean = false,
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
    val statusTextOverride: String? = null,
    val badgeSubtitle: String? = null,
    val errorMessage: String? = null,
    val isErrorNoStreams: Boolean = false,
    val canRetry: Boolean = true,
) {
    val episodeSubtitle: String?
        get() = badgeSubtitle?.takeIf { it.isNotBlank() } ?: if (season > 0 && episode > 0) {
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
    LISTS,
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
    val openedListId: Long? = null,
)

data class UiToastNotice(
    val message: String,
    val category: String? = null,
    val durationMs: Long = 2_800L,
    val variant: AlertToastVariant? = null,
    val description: String? = null,
)

data class DiscoverUiState(
    val mediaFilter: DiscoverMediaFilter = DiscoverMediaFilter.ALL,
    val sortOption: DiscoverSortOption = DiscoverSortOption.MOST_POPULAR,
    val selectedGenreId: Int? = null,
    val quebecOnly: Boolean = false,
    val selectedProviderId: String? = null,
    val selectedMood: DiscoverMoodFilter? = null,
    val selectedDecade: DiscoverDecadeFilter? = null,
    val selectedYearFilter: DiscoverYearFilter? = null,
    val selectedCountryCode: String? = null,
    val selectedLanguageCode: String? = null,
    val selectedMinRating: Double? = null,
    val unwatchedOnly: Boolean = false,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = true,
)

enum class CategoryGridSource {
    TMDB_ROW,
    TMDB_DOCUMENTARY,
    ANILIST_ROW,
    HOME_CATALOG_ROW,
    CUSTOM_HOME_ROW,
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
    data class Person(
        val personId: Int,
        val name: String,
        val profileUrl: String? = null,
    ) : AppDestination
    data class EpisodeRatings(val detail: MediaDetail) : AppDestination
    data class Trailer(
        val item: MediaItem,
        val youtubeId: String,
        val title: String,
        val returnToDetail: Boolean,
    ) : AppDestination
    data class WatchPartyLobby(
        val item: MediaItem,
        val detail: MediaDetail?,
        val stream: StreamSource,
        val allStreams: List<StreamSource>,
        val season: Int,
        val episode: Int,
        val episodeTitle: String,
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
        val expectedRuntimeSec: Int? = null,
    ) : AppDestination
}

internal fun shouldShowPostUpdateWhatsNew(
    installedVersionCode: Int,
    lastSeenVersionCode: Int,
    preferencesCompleted: Boolean,
): Boolean {
    if (installedVersionCode <= 0) return false
    if (lastSeenVersionCode > 0) return installedVersionCode > lastSeenVersionCode
    return preferencesCompleted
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
    private val extraLocalSportsAddons: List<SportsAddonDto> = emptyList(),
    simklPendingStore: TextFileStore = InMemoryFileStore(),
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store: SyncRepository = LocalProfileStore(stateFileStore, secretStore)
    private val sourceManager = SourceManager(secretStore, defaultRelay = { currentIpRelayConfig() })
    val cloudClient = CloudAccountClient()
    val watchPartyClient = dev.couchplay.shared.data.cloud.WatchPartyClient()
    private val _watchPartySession = MutableStateFlow<dev.couchplay.shared.data.cloud.WatchPartySession?>(null)
    val watchPartySession: StateFlow<dev.couchplay.shared.data.cloud.WatchPartySession?> = _watchPartySession.asStateFlow()
    private val _watchPartyRemoteCommands = kotlinx.coroutines.flow.MutableSharedFlow<dev.couchplay.shared.data.cloud.WatchPartyRemoteCommand>(
        extraBufferCapacity = 16,
    )
    val watchPartyRemoteCommands: kotlinx.coroutines.flow.SharedFlow<dev.couchplay.shared.data.cloud.WatchPartyRemoteCommand> =
        _watchPartyRemoteCommands
    private var watchPartySocket: dev.couchplay.shared.data.cloud.WatchPartyClient.RoomSocketConnection? = null
    private var watchPartyHeartbeatJob: Job? = null
    private var watchPartyPingJob: Job? = null
    private var watchPartyDriftJob: Job? = null
    private var watchPartyReconnectJob: Job? = null
    private var watchPartyActiveBaseUrl: String = ""
    private var watchPartyLastPosMs: Long = 0L
    private var watchPartyLastPlaying: Boolean = true
    private var watchPartyLastEmitMs: Long = 0L
    private var watchPartyClockOffsetMs: Long = 0L
    private var watchPartyHasRttClockSample: Boolean = false
    private var watchPartyLastRevision: Long = 0L
    private var watchPartyApplyingRemoteUntilMs: Long = 0L
    private var watchPartyMediaReady: Boolean = false
    private var watchPartyClosing: Boolean = false
    val tmdbCatalog = TmdbCatalogProvider(cloudClient = cloudClient)
    val aniListProvider = AniListProvider()
    val liveSportsProvider = LiveSportsProvider()
    val espnSportsDirectory = EspnSportsDirectory(espnTeamsCacheStore)
    val simklManager = SimklManager(store, secretStore, simklCacheStore, pendingFile = simklPendingStore)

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

    private val _runtimeSportsAddons = MutableStateFlow<List<SportsAddonDto>>(extraLocalSportsAddons)
    val runtimeSportsAddons: StateFlow<List<SportsAddonDto>> = _runtimeSportsAddons.asStateFlow()

    private fun mergeRuntimeSportsAddons(remote: List<SportsAddonDto>): List<SportsAddonDto> {
        if (extraLocalSportsAddons.isEmpty()) return remote
        val seen = HashSet<String>()
        return buildList {
            for (a in remote) {
                val key = a.manifestUrl.trim().lowercase()
                if (seen.add(key)) add(a)
            }
            for (local in extraLocalSportsAddons) {
                val key = local.manifestUrl.trim().lowercase()
                if (seen.add(key)) add(local)
            }
        }
    }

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

    private val _camOnlyKeys = MutableStateFlow<Set<String>>(emptySet())
    val camOnlyKeys: StateFlow<Set<String>> = _camOnlyKeys.asStateFlow()
    private val camProbedKeys = HashSet<String>()
    private val theatricalOnlyKeys = HashSet<String>()
    private val _upcomingTheatricalMovies = MutableStateFlow<Map<String, dev.couchplay.shared.data.sources.TheatricalMovieHomeReleaseInfo>>(emptyMap())
    val upcomingTheatricalMovies: StateFlow<Map<String, dev.couchplay.shared.data.sources.TheatricalMovieHomeReleaseInfo>> =
        _upcomingTheatricalMovies.asStateFlow()
    private val upcomingTheatricalCheckedKeys = HashSet<String>()
    private var upcomingTheatricalJob: Job? = null
    private var camProbeJob: Job? = null
    private var camBackgroundProbeCount: Int = 0

    private val _detailMultiRatings = MutableStateFlow<MultiSourceRatings?>(null)
    val detailMultiRatings: StateFlow<MultiSourceRatings?> = _detailMultiRatings.asStateFlow()

    private val _resolvedRatings = MutableStateFlow<Map<String, MultiSourceRatings>>(emptyMap())
    val resolvedRatings: StateFlow<Map<String, MultiSourceRatings>> = _resolvedRatings.asStateFlow()
    private var heroRatingsJob: Job? = null

    private val _personFilmography = MutableStateFlow<PersonFilmography?>(null)
    val personFilmography: StateFlow<PersonFilmography?> = _personFilmography.asStateFlow()

    private val _personLoading = MutableStateFlow(false)
    val personLoading: StateFlow<Boolean> = _personLoading.asStateFlow()

    private var detailExtrasJob: Job? = null
    private var detailRatingsJob: Job? = null
    private var personLoadJob: Job? = null

    private val _watchPartyNotifications = MutableStateFlow<List<AppNotificationItem>>(emptyList())
    private val _appNotifications = MutableStateFlow<List<AppNotificationItem>>(emptyList())
    val appNotifications: StateFlow<List<AppNotificationItem>> = _appNotifications.asStateFlow()
    private var appNotificationsJob: Job? = null
    private var appNotificationProfileId: String? = null
    private var lastAppNotifRefreshMs: Long = 0L

    private val _playerSegments = MutableStateFlow<List<MediaSegment>>(emptyList())
    val playerSegments: StateFlow<List<MediaSegment>> = _playerSegments.asStateFlow()
    private var playerSegmentsJob: Job? = null

    private val _searchingExternalSubs = MutableStateFlow(false)
    val searchingExternalSubs: StateFlow<Boolean> = _searchingExternalSubs.asStateFlow()

    private var playbackSessionSeq: Long = 0L
    private var rewatchMovieSession: Long? = null
    private val movieHistoryLock = kotlinx.coroutines.sync.Mutex()

    private fun beginMovieWatchSession(item: MediaItem) {
        playbackSessionSeq++
        rewatchMovieSession = playbackSessionSeq.takeIf {
            item.type == MediaType.MOVIE && (combinedWatchedIndex().isWatched(item) ||
                activeProfileState.value.preferences.localWatchStatuses[item.watchStatusKey] == WatchStatus.COMPLETED)
        }
    }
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

    private val _becauseYouWatchedRows = MutableStateFlow<List<CatalogRow>>(emptyList())
    val becauseYouWatchedRows: StateFlow<List<CatalogRow>> = _becauseYouWatchedRows.asStateFlow()

    private val _customHomeRowData = MutableStateFlow<Map<String, CatalogRow>>(emptyMap())
    val customHomeRowData: StateFlow<Map<String, CatalogRow>> = _customHomeRowData.asStateFlow()

    private val _catalogProviderFilter = MutableStateFlow<String?>(null)
    val catalogProviderFilter: StateFlow<String?> = _catalogProviderFilter.asStateFlow()

    private val _catalogUnwatchedOnly = MutableStateFlow(false)
    val catalogUnwatchedOnly: StateFlow<Boolean> = _catalogUnwatchedOnly.asStateFlow()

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

    private val _ipFallbackNotice = MutableStateFlow<String?>(null)
    val ipFallbackNotice: StateFlow<String?> = _ipFallbackNotice.asStateFlow()
    private var lastIpFallbackNoticeMs: Long = 0L
    private var ipFallbackNoticeJob: Job? = null

    private fun notifyIpRelayBlocked() {
        val now = currentTimeMillis()
        if (now - lastIpFallbackNoticeMs < 60_000L && _ipFallbackNotice.value != null) return
        if (now - lastIpFallbackNoticeMs < 60_000L) return
        lastIpFallbackNoticeMs = now
        val msg = stringsForLanguage(activeProfileState.value.preferences.uiLanguage).ipProtectionFallbackNotice
        _ipFallbackNotice.value = msg
        ipFallbackNoticeJob?.cancel()
        ipFallbackNoticeJob = scope.launch {
            delay(5_500L)
            if (_ipFallbackNotice.value == msg) {
                _ipFallbackNotice.value = null
            }
        }
    }

    fun dismissIpFallbackNotice() {
        ipFallbackNoticeJob?.cancel()
        ipFallbackNoticeJob = null
        _ipFallbackNotice.value = null
    }

    private val _directAddonNoticeVisible = MutableStateFlow(false)
    val directAddonNoticeVisible: StateFlow<Boolean> = _directAddonNoticeVisible.asStateFlow()
    private var directAddonNoticeShown = false

    private fun notifyDirectAddon() {
        scope.launch {
            if (directAddonNoticeShown) return@launch
            directAddonNoticeShown = true
            _directAddonNoticeVisible.value = true
            delay(3_500L)
            _directAddonNoticeVisible.value = false
        }
    }

    private fun currentIpRelayConfig(): IpRelayConfig = IpRelayConfig(
        enabled = activeProfileState.value.preferences.hideIpEnabled,
        workerBaseUrl = store.cloudBaseUrl.value,
        sessionToken = activeCloudSessionToken(),
        allowDirectAddonLookup = true,
        onDirectAddonLookup = { notifyDirectAddon() },
        onBlocked = { notifyIpRelayBlocked() },
    )

    private val _feedbackSubmitting = MutableStateFlow(false)
    val feedbackSubmitting: StateFlow<Boolean> = _feedbackSubmitting.asStateFlow()

    private val _adminFeedbackToast = MutableStateFlow<AdminFeedbackToastState?>(null)
    val adminFeedbackToast: StateFlow<AdminFeedbackToastState?> = _adminFeedbackToast.asStateFlow()

    private val _uiToastEvents = kotlinx.coroutines.flow.MutableSharedFlow<UiToastNotice>(extraBufferCapacity = 16)
    val uiToastEvents: kotlinx.coroutines.flow.SharedFlow<UiToastNotice> = _uiToastEvents.asSharedFlow()

    private fun emitToast(
        message: String,
        category: String? = null,
        durationMs: Long = 2_800L,
        variant: AlertToastVariant? = null,
        description: String? = null,
    ) {
        if (!_uiToastEvents.tryEmit(
                UiToastNotice(
                    message = message,
                    category = category,
                    durationMs = durationMs,
                    variant = variant,
                    description = description,
                ),
            )
        ) {
            _statusBanner.value = message
        }
    }

    fun showToast(
        message: String,
        category: String? = null,
        durationMs: Long = 2_400L,
        variant: AlertToastVariant? = null,
        description: String? = null,
    ) {
        emitToast(
            message = message,
            category = category,
            durationMs = durationMs,
            variant = variant,
            description = description,
        )
    }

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
    private var homeProfileId: String? = null
    private var homeProfilePullJob: Job? = null
    private var homeSimklSyncJob: Job? = null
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
    private val tabRouteJobs = HashMap<NavTab, MutableList<Job>>()
    @kotlin.concurrent.Volatile private var appWindowActive: Boolean = true
    private val loadingMoreCategoryRows = HashSet<String>()
    private val categoryCacheTimestamps = HashMap<ContentCategory, Long>()
    private var inFlightCategoryKey: Pair<ContentCategory, String>? = null
    private val discoverPage1Cache = LinkedHashMap<String, TimedCacheEntry<TmdbCatalogProvider.PagedMediaResult>>()
    private val detailCache = LinkedHashMap<String, TimedCacheEntry<MediaDetail>>()
    private var liveSportsLastFetchedMs: Long = 0L
    private var liveSportsLastAddonsKey: String = ""

    fun setAppWindowActive(active: Boolean) {
        appWindowActive = active
    }

    private fun trackTabJob(tab: NavTab, job: Job): Job {
        val list = tabRouteJobs.getOrPut(tab) { mutableListOf() }
        list.removeAll { !it.isActive }
        list.add(job)
        return job
    }

    private fun cancelTabRouteJobs(tab: NavTab) {
        tabRouteJobs.remove(tab)?.forEach { it.cancel() }
    }

    private fun <K, V> putBounded(map: LinkedHashMap<K, V>, key: K, value: V, maxSize: Int) {
        if (map.containsKey(key)) {
            map.remove(key)
        } else {
            while (map.size >= maxSize) {
                val oldest = map.keys.firstOrNull() ?: break
                map.remove(oldest)
            }
        }
        map[key] = value
    }

    private fun pushBackStack(dest: AppDestination) {
        while (destinationBackStack.size >= 12) {
            destinationBackStack.removeFirst()
        }
        destinationBackStack.addLast(dest)
    }

    /**
     * Drops reloadable in-memory browse caches when the OS reports memory pressure.
     */
    fun trimReloadableCachesOnMemoryPressure() {
        discoverPage1Cache.clear()
        detailCache.clear()
        episodeRatingsCache.clear()
        dev.couchplay.shared.ui.screens.clearPreparedHeroTitles()
        if (_selectedTab.value != NavTab.DISCOVER && _discoverItems.value.size > 40) {
            _discoverItems.value = _discoverItems.value.take(40)
            activeDiscoverPage = 1
        }
        if (_destination.value !is AppDestination.CategoryGrid && _categoryGridUi.value.items.isNotEmpty()) {
            _categoryGridUi.value = _categoryGridUi.value.copy(items = emptyList())
        }
        if (_destination.value !is AppDestination.BrandCatalog && _brandCatalogUi.value.items.isNotEmpty()) {
            _brandCatalogUi.value = _brandCatalogUi.value.copy(items = emptyList())
        }
        scope.launch {
            tmdbCatalog.trimReloadableCaches()
            aniListProvider.clearCaches()
        }
        val activeCategory = when (_selectedTab.value) {
            NavTab.MOVIES -> ContentCategory.MOVIES
            NavTab.SHOWS -> ContentCategory.TV_SERIES
            NavTab.ANIME -> ContentCategory.ANIME
            NavTab.DOCUMENTARY -> ContentCategory.DOCUMENTARY
            else -> null
        }
        categoryCacheKeys.keys.filter { it != activeCategory }.forEach { categoryCacheKeys.remove(it) }
        categoryCacheTimestamps.keys.filter { it != activeCategory }.forEach { categoryCacheTimestamps.remove(it) }
        if (activeCategory == null) {
            _categoryRowsByCategory.value = emptyMap()
        } else {
            _categoryRowsByCategory.value = _categoryRowsByCategory.value.filterKeys { it == activeCategory }
        }
        if (_selectedTab.value != NavTab.SEARCH) {
            _preSearchRows.value = emptyList()
            _preSearchItems.value = emptyList()
            preSearchRowPages.clear()
        }
        if (_selectedTab.value != NavTab.LIVE_SPORTS) {
            _liveSportsSnapshot.value = LiveSportsProvider.LiveSportsSnapshot(
                configured = _runtimeSportsAddons.value.isNotEmpty(),
            )
            liveSportsLastFetchedMs = 0L
        }
    }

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
        refreshHiddenCatalogTitles()
        if (!requiresAuthenticationGate()) {
            refreshHome()
            // Show What's New carousel automatically on first bootup after updating to a new version
            scope.launch {
                delay(1_400L)
                val persisted = store.getUpdateCheckPersistence()
                val installedCode = platformUpdater.installedVersionCode
                val prefsDone = activeProfileState.value.preferences.preferencesCompleted
                if (shouldShowPostUpdateWhatsNew(installedCode, persisted.lastSeenVersionCode, prefsDone) &&
                    _destination.value is AppDestination.Browse &&
                    !_updateUi.value.modalVisible
                ) {
                    showInstalledWhatsNew(persisted.lastSeenVersionCode, preview = false)
                } else if (persisted.lastSeenVersionCode == 0 && installedCode > 0 && !prefsDone) {
                    store.saveUpdateCheckPersistence(persisted.copy(lastSeenVersionCode = installedCode))
                }
            }
            if (isCurrentProfileAdminCapable() &&
                secretStore.getSecret(KEY_ADMIN_TOKEN).isNotBlank() &&
                store.cloudBaseUrl.value.isNotBlank()
            ) {
                // Defer non-critical admin/polling startup work so Android TV renders Home smoothly first
                scope.launch {
                    delay(4_000L)
                    refreshAdminOverview(silent = true)
                    startAdminFeedbackPolling()
                }
            }
        }
        if (autoCheckUpdatesOnStartup) {
            scope.launch {
                delay(5_000L)
                // Always run a fresh cache-busted startup check on macOS, Windows & Android TV
                checkForUpdates(manual = false, bypassThrottle = true)
                // Keep checking periodically while idle on browse screens so long-running TV sessions
                // still surface new releases without needing a fresh app restart.
                while (true) {
                    delay(30 * 60_000L)
                    val dest = _destination.value
                    if (appWindowActive && dest !is AppDestination.Player && dest !is AppDestination.Trailer) {
                        checkForUpdates(manual = false, bypassThrottle = true)
                    }
                }
            }
        }
    }

    fun pageKeyForDestination(dest: AppDestination = _destination.value): String = when (dest) {
        AppDestination.Browse -> "tab_${_selectedTab.value.name}"
        is AppDestination.CategoryGrid -> "cat_grid_${dest.spec.id}"
        is AppDestination.BrandCatalog -> "brand_${dest.brand.id}"
        is AppDestination.Detail -> "detail_${dest.item.canonicalKey()}"
        is AppDestination.Person -> "person_${dest.personId}"
        is AppDestination.EpisodeRatings -> "episode_ratings_${dest.detail.item.canonicalKey()}"
        is AppDestination.Trailer -> "trailer_${dest.youtubeId}"
        is AppDestination.WatchPartyLobby -> "wp_lobby_${dest.item.canonicalKey()}"
        is AppDestination.Player -> "player_${dest.item.canonicalKey()}"
    }

    private var discoverLeftAtMs: Long = 0L
    private var lastNonSettingsTab: NavTab = NavTab.HOME

    fun selectTab(tab: NavTab) {
        val prevTab = _selectedTab.value
        if (prevTab != NavTab.SETTINGS && tab == NavTab.SETTINGS) {
            lastNonSettingsTab = prevTab
        }
        if (prevTab == NavTab.DISCOVER && tab != NavTab.DISCOVER) {
            discoverLeftAtMs = currentTimeMillis()
        }
        if (tab != NavTab.SETTINGS) _settingsInitialSection.value = null
        destinationBackStack.clear()
        // Cancel ALL off-tab in-flight fetches immediately and release detached Detail payloads
        // so switching tabs never piles up stale coroutines or retains unused RAM.
        clearDetachedDetailState()
        brandCatalogJob?.cancel()
        categoryGridJob?.cancel()
        if (prevTab != tab) {
            cancelTabRouteJobs(prevTab)
        }
        if (tab != NavTab.HOME) {
            homeRefreshJob?.cancel()
            deferredPreSearchJob?.cancel()
            _homeLoading.value = false
        }
        if (tab != NavTab.DISCOVER) {
            discoverJob?.cancel()
            brandLogosJob?.cancel()
            _discoverLoading.value = false
            _discoverUiState.value = _discoverUiState.value.copy(loadingMore = false)
            if (_discoverItems.value.size > 60) {
                _discoverItems.value = _discoverItems.value.take(40)
                activeDiscoverPage = 1
            }
        }
        if (tab != NavTab.MOVIES && tab != NavTab.SHOWS && tab != NavTab.ANIME && tab != NavTab.DOCUMENTARY) {
            categoryLoadJob?.cancel()
            inFlightCategoryKey = null
            loadingMoreCategoryRows.clear()
            _categoryLoading.value = false
        }
        if (tab != NavTab.SEARCH) {
            searchJob?.cancel()
            aiSearchJob?.cancel()
            preSearchJob?.cancel()
            loadingMorePreSearchRows.clear()
            _searchLoading.value = false
            _aiSearchLoading.value = false
            _preSearchLoading.value = false
        }
        if (tab != NavTab.LIVE_SPORTS) {
            liveSportsJob?.cancel()
            _liveSportsLoading.value = false
        }
        if (tab != NavTab.LIVE_SPORTS && tab != NavTab.SETTINGS) {
            espnTeamsJob?.cancel()
            _espnTeamsLoading.value = false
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
                val now = currentTimeMillis()
                val awayTooLong = prevTab != NavTab.DISCOVER &&
                    discoverLeftAtMs > 0L &&
                    (now - discoverLeftAtMs) > 60_000L
                if (prevTab != NavTab.DISCOVER) {
                    discoverLeftAtMs = 0L
                }
                val ui = _discoverUiState.value
                val hasAnyNonDefaultFilter = ui.mediaFilter != DiscoverMediaFilter.ALL ||
                    ui.sortOption != DiscoverSortOption.MOST_POPULAR ||
                    ui.selectedGenreId != null ||
                    ui.quebecOnly ||
                    ui.selectedProviderId != null ||
                    ui.selectedMood != null ||
                    ui.selectedDecade != null ||
                    ui.selectedYearFilter != null ||
                    !ui.selectedCountryCode.isNullOrBlank() ||
                    !ui.selectedLanguageCode.isNullOrBlank() ||
                    ui.selectedMinRating != null ||
                    ui.unwatchedOnly
                if (awayTooLong && hasAnyNonDefaultFilter) {
                    loadDiscover(
                        mediaFilter = DiscoverMediaFilter.ALL,
                        sortOption = DiscoverSortOption.MOST_POPULAR,
                        genreId = null,
                        quebecOnly = false,
                        providerId = null,
                        moodFilter = null,
                        decadeFilter = null,
                        yearFilter = null,
                        countryCode = null,
                        languageCode = null,
                        minRating = null,
                        unwatchedOnly = false,
                        page = 1,
                        append = false,
                    )
                } else if (_discoverItems.value.isEmpty()) {
                    ensureDiscoverLoaded()
                }
            }
            NavTab.MOVIES -> loadCategoryTab(ContentCategory.MOVIES)
            NavTab.SHOWS -> loadCategoryTab(ContentCategory.TV_SERIES)
            NavTab.ANIME -> loadCategoryTab(ContentCategory.ANIME)
            NavTab.DOCUMENTARY -> loadCategoryTab(ContentCategory.DOCUMENTARY)
            NavTab.LIVE_CREATORS -> syncLiveLibraryFromCloud(force = false)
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
        espnTeamsJob = trackTabJob(_selectedTab.value, scope.launch {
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
        })
    }

    fun ensureBrandLogosLoaded() {
        if (_brandLogos.value.size >= (TmdbCatalogProvider.STREAMING_NETWORKS.size + TmdbCatalogProvider.FILM_STUDIOS.size)) return
        if (brandLogosJob?.isActive == true) return
        val baseUrl = store.cloudBaseUrl.value
        if (baseUrl.isBlank()) return
        brandLogosJob = trackTabJob(NavTab.DISCOVER, scope.launch {
            val loaded = runCatching { tmdbCatalog.loadBrandLogos(baseUrl) }.getOrDefault(emptyMap())
            if (loaded.isNotEmpty()) {
                _brandLogos.value = _brandLogos.value + loaded
            }
        })
    }

    fun openBrandCatalog(brand: BrandEntity) {
        ensureBrandLogosLoaded()
        val cur = _destination.value
        if (cur !is AppDestination.BrandCatalog || cur.brand.id != brand.id) {
            pushBackStack(cur)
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
            pushBackStack(cur)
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
                        } else if (spec.rowId.startsWith("streaming_chart_") || spec.rowId.startsWith("provider_")) {
                            val providerId = parseStreamingRowProviderId(spec.rowId)
                            val mf = if (spec.mediaType == MediaType.SERIES) DiscoverMediaFilter.TV_SHOWS else DiscoverMediaFilter.MOVIES
                            tmdbCatalog.loadDiscoverCatalogPaged(
                                mediaFilter = mf,
                                sortOption = effectiveSort ?: spec.defaultSort,
                                genreId = null,
                                page = page,
                                cloudBaseUrl = baseUrl,
                                prefs = prefs,
                                providerId = providerId,
                            ).items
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
                    CategoryGridSource.CUSTOM_HOME_ROW -> {
                        val customDef = prefs.customHomeRows.firstOrNull { it.id == spec.rowId }
                        if (customDef != null) {
                            val overridden = if (effectiveSort != null) customDef.copy(sortOption = effectiveSort.name) else customDef
                            tmdbCatalog.loadCustomHomeRow(overridden, baseUrl, prefs, page).items
                        } else {
                            emptyList()
                        }
                    }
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
        val prevTab = _selectedTab.value
        destinationBackStack.clear()
        clearDetachedDetailState()
        if (prevTab != NavTab.SETTINGS) {
            cancelTabRouteJobs(prevTab)
            lastNonSettingsTab = prevTab
        }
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

    private fun resetProfileSync() {
        homeProfilePullJob?.cancel()
        homeSimklSyncJob?.cancel()
        homeProfileId = null
        simklManager.onActiveProfileChanged()
    }

    fun refreshHome() {
        homeRefreshJob?.cancel()
        deferredPreSearchJob?.cancel()
        val profileId = activeProfileState.value.profile.id
        // Account refresh belongs to the profile lifetime, including when Home is left mid-load.
        if (homeProfileId != profileId || homeSimklSyncJob?.isActive != true) {
            homeProfilePullJob?.cancel()
            homeSimklSyncJob?.cancel()
            homeProfileId = profileId
            val pullJob = scope.launch { pullActiveCloudStateSilent() }
            homeProfilePullJob = pullJob
            homeSimklSyncJob = scope.launch {
                pullJob.join()
                if (activeProfileState.value.profile.id == profileId) {
                    simklManager.syncWatchingNow(checkOnOpen = true)
                }
            }
        }
        val pullJob = homeProfilePullJob
        val simklJob = homeSimklSyncJob
        homeRefreshJob = trackTabJob(NavTab.HOME, scope.launch {
            _homeLoading.value = true
            try {
                pullJob?.join()
                refreshRuntimeConfigSilent()

                val prefs = activeProfileState.value.preferences
                val baseUrl = store.cloudBaseUrl.value
                val isFrench = prefs.uiLanguage.equals("fr", ignoreCase = true)

                val heroJob = launch {
                    val slides = runCatching {
                        tmdbCatalog.loadTrendingTodayHero(baseUrl, prefs)
                    }.getOrDefault(emptyList())
                    _heroSlides.value = slides
                    prefetchHeroRatings(slides)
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
                probeRecentMoviesForCamOnly(filteredRows.flatMap { it.items })

                val customRowsJob = launch { refreshCustomHomeRows(prefs, baseUrl) }
                simklJob?.join()
                val bywJob = launch { refreshBecauseYouWatched(prefs, baseUrl) }
                heroJob.join()
                customRowsJob.join()
                bywJob.join()
            } finally {
                _homeLoading.value = false
            }
        })
    }

    private fun recordResolvedRatings(item: MediaItem, ratings: MultiSourceRatings) {
        if (item.isLiveEvent) return
        val keys = camKeysFor(item)
        if (keys.isEmpty()) return
        val updated = LinkedHashMap(_resolvedRatings.value)
        for (k in keys) {
            updated[k] = ratings
        }
        _resolvedRatings.value = updated
    }

    private fun prefetchHeroRatings(slides: List<MediaItem>) {
        if (slides.isEmpty()) return
        val candidates = slides
            .filter { !it.isLiveEvent }
            .distinctBy { it.canonicalKey() }
            .filter { item -> camKeysFor(item).none { it in _resolvedRatings.value } }
            .take(6)
        if (candidates.isEmpty()) return
        heroRatingsJob?.cancel()
        heroRatingsJob = scope.launch {
            val base = cloudBaseUrl.value
            for (slide in candidates) {
                ensureActive()
                val tmdbId = slide.tmdbId
                    ?: slide.id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")
                    ?: continue
                val ratings = runCatching {
                    cloudClient.fetchMultiSourceRatings(
                        rawBaseUrl = base,
                        mediaType = slide.type,
                        tmdbId = tmdbId,
                        imdbIdHint = slide.imdbId,
                    )
                }.getOrNull()
                if (ratings != null) {
                    recordResolvedRatings(slide, ratings)
                }
            }
        }
    }

    private val standardSearchCache = LinkedHashMap<String, TimedCacheEntry<List<MediaItem>>>()

    private fun standardSearchCacheKey(query: String, mediaType: MediaType?, langTag: String): String =
        "${langTag.lowercase()}|${mediaType?.name ?: "ALL"}|${query.trim().lowercase()}"

    private fun lookupStandardSearchCache(query: String, mediaType: MediaType?, langTag: String): List<MediaItem>? {
        val now = currentTimeMillis()
        val ttlMs = 5L * 60_000L
        val exactKey = standardSearchCacheKey(query, mediaType, langTag)
        standardSearchCache[exactKey]?.takeIf { now - it.cachedAtMs <= ttlMs }?.let { return it.value }
        if (mediaType != null) {
            val allKey = standardSearchCacheKey(query, null, langTag)
            standardSearchCache[allKey]?.takeIf { now - it.cachedAtMs <= ttlMs }?.let { entry ->
                val filtered = entry.value.filter { it.type == mediaType }
                if (filtered.isNotEmpty()) return filtered
            }
        }
        return null
    }

    private fun storeStandardSearchCache(query: String, mediaType: MediaType?, langTag: String, items: List<MediaItem>) {
        if (items.isEmpty()) return
        val key = standardSearchCacheKey(query, mediaType, langTag)
        standardSearchCache.remove(key)
        standardSearchCache[key] = TimedCacheEntry(items, currentTimeMillis())
        while (standardSearchCache.size > 48) {
            val oldest = standardSearchCache.keys.firstOrNull() ?: break
            standardSearchCache.remove(oldest)
        }
    }

    private fun camKeysFor(item: MediaItem): Set<String> = buildSet {
        add(item.canonicalKey())
        item.imdbId?.takeIf { it.isNotBlank() }?.let { add(it) }
        item.tmdbId?.takeIf { it.isNotBlank() }?.let { add("tmdb:$it") }
    }

    private fun recordTheatricalHomeRelease(
        item: MediaItem,
        info: dev.couchplay.shared.data.sources.TheatricalMovieHomeReleaseInfo,
    ) {
        if (item.type != MediaType.MOVIE || item.isLiveEvent) return
        val keys = camKeysFor(item)
        if (info.isTheatricalOnly) {
            theatricalOnlyKeys.addAll(keys)
            val updated = LinkedHashMap(_upcomingTheatricalMovies.value)
            for (k in keys) updated[k] = info
            _upcomingTheatricalMovies.value = updated
        } else {
            val cur = _upcomingTheatricalMovies.value
            if (keys.any { it in cur }) {
                val updated = LinkedHashMap(cur)
                for (k in keys) updated.remove(k)
                _upcomingTheatricalMovies.value = updated
            }
        }
    }

    /**
     * Checks recently-released theatrical movies on the user's Watchlist (within 150 days) against
     * TMDB `release_dates` so movies in theaters (without Digital/Streaming or DVD release yet)
     * remain visible inside Library → Upcoming Movies with their Streaming/DVD date or Coming Soon.
     */
    fun refreshUpcomingTheatricalMovies(watchlistItems: List<MediaItem>) {
        val todayIso = localDateIsoToday()
        val todayDays = isoDateToApproxDayNumber(todayIso) ?: return
        val todayYear = todayIso.take(4).toIntOrNull() ?: return
        val candidates = watchlistItems
            .asSequence()
            .filter { item ->
                if (item.type != MediaType.MOVIE || item.isUnreleased || item.isLiveEvent) return@filter false
                val rd = item.releaseDate?.take(10)?.takeIf { it.length == 10 }
                if (rd != null) {
                    if (rd > todayIso) return@filter false
                    val relDays = isoDateToApproxDayNumber(rd) ?: return@filter false
                    (todayDays - relDays) in 0..150
                } else {
                    item.year != null && item.year in (todayYear - 1)..todayYear
                }
            }
            .distinctBy { it.canonicalKey() }
            .filter { item -> camKeysFor(item).none { it in upcomingTheatricalCheckedKeys } }
            .take(12)
            .toList()
        if (candidates.isEmpty()) return
        candidates.forEach { upcomingTheatricalCheckedKeys.addAll(camKeysFor(it)) }

        val prev = upcomingTheatricalJob
        upcomingTheatricalJob = scope.launch {
            prev?.join()
            val langTag = activeProfileState.value.preferences.tmdbLanguageTag()
            val baseUrl = cloudBaseUrl.value
            for (movie in candidates) {
                ensureActive()
                val info = runCatching {
                    tmdbCatalog.resolveTheatricalHomeReleaseInfo(movie, baseUrl, langTag)
                }.getOrDefault(dev.couchplay.shared.data.sources.TheatricalMovieHomeReleaseInfo())
                recordTheatricalHomeRelease(movie, info)
            }
        }
    }

    private fun isKnownTheatricalOnly(item: MediaItem): Boolean =
        item.type == MediaType.MOVIE && camKeysFor(item).any { it in theatricalOnlyKeys }

    private fun recordCamOnlyStatus(item: MediaItem, streams: List<StreamSource>) {
        if (item.type != MediaType.MOVIE || item.isLiveEvent) return
        val keys = camKeysFor(item)
        camProbedKeys.addAll(keys)
        val isCamOnly = StreamMetadataParser.isCamOnlyStreamList(streams)
        val hasClean = streams.any { !it.isLive && it.isDirectPlayable && !it.isCamRip }
        if (isCamOnly) {
            val cur = _camOnlyKeys.value
            if (!cur.containsAll(keys)) {
                _camOnlyKeys.value = cur + keys
            }
        } else if (hasClean) {
            val cur = _camOnlyKeys.value
            if (keys.any { it in cur }) {
                _camOnlyKeys.value = cur - keys
            }
        }
    }

    private fun isoDateToApproxDayNumber(iso: String): Int? {
        if (iso.length < 10) return null
        val y = iso.substring(0, 4).toIntOrNull() ?: return null
        val m = iso.substring(5, 7).toIntOrNull() ?: return null
        val d = iso.substring(8, 10).toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return y * 365 + (m - 1) * 30 + d
    }

    private fun isWithinRecentTheatricalWindow(item: MediaItem, todayIso: String): Boolean {
        if (item.type != MediaType.MOVIE || item.isUnreleased || item.isLiveEvent) return false
        val rd = item.releaseDate?.take(10)
        if (rd != null && rd.length == 10) {
            if (rd > todayIso) return false
            val todayDays = isoDateToApproxDayNumber(todayIso) ?: return false
            val relDays = isoDateToApproxDayNumber(rd) ?: return false
            return (todayDays - relDays) in 0..75
        }
        val todayYear = todayIso.take(4).toIntOrNull() ?: return false
        return item.year != null && item.year == todayYear
    }

    private fun probeRecentMoviesForCamOnly(items: List<MediaItem>) {
        if (!hasActiveTorBox() || camBackgroundProbeCount >= 24) return
        val todayIso = localDateIsoToday()
        val candidates = items
            .asSequence()
            .filter { isWithinRecentTheatricalWindow(it, todayIso) }
            .distinctBy { it.canonicalKey() }
            .filter { item -> camKeysFor(item).none { it in camProbedKeys } }
            .take((24 - camBackgroundProbeCount).coerceIn(0, 8))
            .toList()
        if (candidates.isEmpty()) return
        candidates.forEach { camProbedKeys.addAll(camKeysFor(it)) }
        camBackgroundProbeCount += candidates.size

        val prevJob = camProbeJob
        camProbeJob = scope.launch {
            prevJob?.join()
            val sources = activeProfileState.value.sources
            val langTag = activeProfileState.value.preferences.tmdbLanguageTag()
            val baseUrl = cloudBaseUrl.value
            for (movie in candidates) {
                ensureActive()
                val theatricalOnly = runCatching {
                    tmdbCatalog.checkMovieTheatricalOnly(movie, baseUrl, langTag)
                }.getOrDefault(false)
                if (theatricalOnly) {
                    theatricalOnlyKeys.addAll(camKeysFor(movie))
                }
                val probe = RelayPrefetch()
                val rawStreams = runCatching {
                    sourceManager.loadStreams(
                        configs = sources,
                        item = movie,
                        season = 0,
                        episode = 0,
                        relayConfig = currentIpRelayConfig().copy(prefetch = probe),
                    )
                }.getOrDefault(emptyList())
                val streams = StreamMetadataParser.applyTheatricalOnlyCamFallback(rawStreams, theatricalOnly)
                if (streams.isNotEmpty()) {
                    recordCamOnlyStatus(movie, streams)
                }
                delay(250L)
            }
        }
    }

    private val recentlyUsedBywSeedKeys = LinkedHashSet<String>()
    private val recentlyShownHomeRecKeys = LinkedHashSet<String>()
    private var homeRotationNonce: Int = ((currentTimeMillis() / 1000L).toInt() and 0x7FFF)

    private fun recordBywSeedsAndItems(rows: List<CatalogRow>) {
        rows.forEach { row ->
            val seedKey = row.id.removePrefix("byw_movie_").removePrefix("byw_series_")
            if (seedKey.isNotBlank() && seedKey != row.id) {
                recentlyUsedBywSeedKeys.remove(seedKey)
                recentlyUsedBywSeedKeys.add(seedKey)
            }
            row.items.forEach { item ->
                val ik = "${item.type}:${item.canonicalKey()}"
                recentlyShownHomeRecKeys.remove(ik)
                recentlyShownHomeRecKeys.add(ik)
            }
        }
        while (recentlyUsedBywSeedKeys.size > 12) {
            val first = recentlyUsedBywSeedKeys.firstOrNull() ?: break
            recentlyUsedBywSeedKeys.remove(first)
        }
        while (recentlyShownHomeRecKeys.size > 120) {
            val first = recentlyShownHomeRecKeys.firstOrNull() ?: break
            recentlyShownHomeRecKeys.remove(first)
        }
    }

    private fun collectRecentWatchedSeeds(filterType: MediaType? = null): List<MediaItem> {
        val localCompleted = activeProfileState.value.progress
            .filter { it.completed || it.previouslyWatched }
            .sortedByDescending { it.updatedAtMs }
            .map { wp ->
                MediaItem(
                    id = wp.canonicalId,
                    sourceId = wp.sourceId.ifBlank { LocalProfileStore.BUILTIN_TMDB_SOURCE_ID },
                    type = wp.mediaType,
                    title = wp.title,
                    posterUrl = wp.posterUrl,
                    backdropUrl = wp.backdropUrl,
                    imdbId = wp.imdbId ?: wp.canonicalId.takeIf { it.startsWith("tt") },
                    tmdbId = wp.tmdbId ?: wp.canonicalId.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:"),
                )
            }
        val lib = simklLibraryBundle.value
        val activeWatching = simklWatchingShows.value.map { it.toMediaItem() }
        return (localCompleted + lib.favoriteMovies + lib.favoriteShows + activeWatching + lib.watched)
            .filter { filterType == null || it.type == filterType }
            .distinctBy { "${it.type}:${it.canonicalKey()}" }
            .take(30)
    }

    private suspend fun refreshBecauseYouWatched(prefs: UserPreferences, baseUrl: String) {
        val seeds = collectRecentWatchedSeeds()
        if (seeds.isEmpty()) {
            _becauseYouWatchedRows.value = emptyList()
            return
        }
        val rows = runCatching {
            tmdbCatalog.loadBecauseYouWatchedRows(
                seeds = seeds,
                cloudBaseUrl = baseUrl,
                prefs = prefs,
                watchedIndex = combinedWatchedIndex(),
                maxRows = 2,
                shuffleNonce = homeRotationNonce,
                recentlyUsedSeedKeys = recentlyUsedBywSeedKeys.toSet(),
                recentlyShownItemKeys = recentlyShownHomeRecKeys.toSet(),
                forceShow = false,
            )
        }.getOrDefault(emptyList())
        recordBywSeedsAndItems(rows)
        _becauseYouWatchedRows.value = rows
    }

    private suspend fun refreshCustomHomeRows(prefs: UserPreferences, baseUrl: String) {
        if (prefs.customHomeRows.isEmpty()) {
            _customHomeRowData.value = emptyMap()
            return
        }
        val built = coroutineScope {
            prefs.customHomeRows.map { rowDef ->
                async {
                    val items = runCatching {
                        tmdbCatalog.loadCustomHomeRow(rowDef, baseUrl, prefs, page = 1).items
                    }.getOrDefault(emptyList())
                    val mediaType = when (rowDef.mediaType) {
                        dev.couchplay.shared.model.CustomRowMediaType.TV_SHOWS -> MediaType.SERIES
                        else -> MediaType.MOVIE
                    }
                    if (items.isEmpty()) {
                        null
                    } else {
                        rowDef.id to CatalogRow(
                            id = rowDef.id,
                            title = rowDef.title,
                            sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                            items = items,
                            mediaType = mediaType,
                        )
                    }
                }
            }.awaitAll().filterNotNull().toMap()
        }
        _customHomeRowData.value = built
    }

    private fun parseStreamingRowProviderId(rowId: String): String? {
        return TmdbCatalogProvider.STREAMING_SERVICES.firstOrNull { svc ->
            rowId.endsWith("_${svc.id}") || rowId.startsWith("provider_${svc.id}_")
        }?.id
    }

    fun setCatalogProviderFilter(providerId: String?, activeCategory: ContentCategory) {
        if (_catalogProviderFilter.value == providerId) return
        _catalogProviderFilter.value = providerId
        // Invalidate cached Movies/TV rows so both tabs immediately reflect the preserved streaming service
        categoryCacheKeys.remove(ContentCategory.MOVIES)
        categoryCacheKeys.remove(ContentCategory.TV_SERIES)
        categoryCacheTimestamps.remove(ContentCategory.MOVIES)
        categoryCacheTimestamps.remove(ContentCategory.TV_SERIES)
        if (activeCategory == ContentCategory.MOVIES || activeCategory == ContentCategory.TV_SERIES) {
            browseViewState.resetScrollPosition("tab_${tabForCategory(activeCategory).name}")
            loadCategoryTab(activeCategory, forceRefresh = true)
        }
    }

    fun setCatalogUnwatchedOnly(enabled: Boolean) {
        _catalogUnwatchedOnly.value = enabled
    }

    private var categoryLoadSeq: Long = 0L
    private val categoryCacheKeys = HashMap<ContentCategory, String>()

    fun loadCategoryTab(category: ContentCategory, forceRefresh: Boolean = false) {
        val prefs = activeProfileState.value.preferences
        val activeProvider = if (category == ContentCategory.MOVIES || category == ContentCategory.TV_SERIES) {
            _catalogProviderFilter.value
        } else {
            null
        }
        val cacheScopeKey = "${category.name}:${prefs.tmdbLanguageTag()}:${prefs.uiLanguage}:${prefs.isCategoryEnabled(ContentCategory.ANIMATION)}:${activeProvider ?: "all"}"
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
        categoryLoadJob = trackTabJob(tabForCategory(category), scope.launch {
            _categoryLoading.value = true
            _categoryRows.value = emptyList()
            try {
                val baseUrl = store.cloudBaseUrl.value
                val isFrench = prefs.uiLanguage.equals("fr", ignoreCase = true)

                val rows = when (category) {
                    ContentCategory.ANIME -> aniListProvider.loadAnimeCategoryRows(isFrench = isFrench)
                    ContentCategory.TV_SERIES -> {
                        val tmdbRows = tmdbCatalog.loadCategoryRows(ContentCategory.TV_SERIES, baseUrl, prefs, providerId = activeProvider)
                        val bywTv = if (activeProvider == null) {
                            val existing = _becauseYouWatchedRows.value.filter { it.mediaType == MediaType.SERIES }
                            if (existing.isNotEmpty()) existing else {
                                val seeds = collectRecentWatchedSeeds(MediaType.SERIES)
                                runCatching {
                                    tmdbCatalog.loadBecauseYouWatchedRows(seeds, baseUrl, prefs, combinedWatchedIndex(), maxRows = 1)
                                }.getOrDefault(emptyList())
                            }
                        } else {
                            emptyList()
                        }
                        bywTv + tmdbRows
                    }
                    ContentCategory.MOVIES -> {
                        val tmdbRows = tmdbCatalog.loadCategoryRows(ContentCategory.MOVIES, baseUrl, prefs, providerId = activeProvider)
                        val bywMovies = if (activeProvider == null) {
                            val existing = _becauseYouWatchedRows.value.filter { it.mediaType == MediaType.MOVIE }
                            if (existing.isNotEmpty()) existing else {
                                val seeds = collectRecentWatchedSeeds(MediaType.MOVIE)
                                runCatching {
                                    tmdbCatalog.loadBecauseYouWatchedRows(seeds, baseUrl, prefs, combinedWatchedIndex(), maxRows = 1)
                                }.getOrDefault(emptyList())
                            }
                        } else {
                            emptyList()
                        }
                        if (bywMovies.isEmpty()) tmdbRows else {
                            val insertAt = minOf(2, tmdbRows.size)
                            tmdbRows.take(insertAt) + bywMovies + tmdbRows.drop(insertAt)
                        }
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
        })
    }

    fun loadMoreForCategoryRow(category: ContentCategory, rowId: String) {
        if (!loadingMoreCategoryRows.add(rowId)) return
        val nextPage = (categoryPageCounters[rowId] ?: 1) + 1
        categoryPageCounters[rowId] = nextPage
        val prefs = activeProfileState.value.preferences
        val baseUrl = store.cloudBaseUrl.value
        trackTabJob(tabForCategory(category), scope.launch {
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
                            .firstOrNull { it.id == rowId }
                        if (def != null) {
                            tmdbCatalog.loadCategoryRowPage(def, nextPage, baseUrl, prefs)
                        } else if (rowId.startsWith("streaming_chart_") || rowId.startsWith("provider_")) {
                            val provId = parseStreamingRowProviderId(rowId) ?: return@launch
                            val mf = if (category == ContentCategory.TV_SERIES) DiscoverMediaFilter.TV_SHOWS else DiscoverMediaFilter.MOVIES
                            val sort = when {
                                rowId.endsWith("_top_rated") -> DiscoverSortOption.TOP_RATED
                                rowId.endsWith("_newest") -> DiscoverSortOption.NEWEST
                                else -> DiscoverSortOption.MOST_POPULAR
                            }
                            tmdbCatalog.loadDiscoverCatalogPaged(
                                mediaFilter = mf,
                                sortOption = sort,
                                genreId = null,
                                page = nextPage,
                                cloudBaseUrl = baseUrl,
                                prefs = prefs,
                                providerId = provId,
                            ).items
                        } else {
                            return@launch
                        }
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
        })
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
        val normalizedMedia = if (ui.mediaFilter == DiscoverMediaFilter.NETWORKS_STUDIOS) {
            DiscoverMediaFilter.ALL
        } else {
            ui.mediaFilter
        }
        if (_discoverItems.value.isEmpty() && !_discoverLoading.value) {
            loadDiscover(
                mediaFilter = normalizedMedia,
                sortOption = ui.sortOption,
                genreId = ui.selectedGenreId,
                quebecOnly = ui.quebecOnly,
                providerId = ui.selectedProviderId,
                moodFilter = ui.selectedMood,
                decadeFilter = ui.selectedDecade,
                yearFilter = ui.selectedYearFilter,
                countryCode = ui.selectedCountryCode,
                languageCode = ui.selectedLanguageCode,
                minRating = ui.selectedMinRating,
                unwatchedOnly = ui.unwatchedOnly,
                page = 1,
                append = false,
            )
        }
    }

    fun setDiscoverUnwatchedOnly(enabled: Boolean) {
        _discoverUiState.value = _discoverUiState.value.copy(unwatchedOnly = enabled)
    }

    fun loadDiscover(
        mediaFilter: DiscoverMediaFilter,
        sortOption: DiscoverSortOption,
        genreId: Int?,
        quebecOnly: Boolean = false,
        providerId: String? = _discoverUiState.value.selectedProviderId,
        moodFilter: DiscoverMoodFilter? = _discoverUiState.value.selectedMood,
        decadeFilter: DiscoverDecadeFilter? = _discoverUiState.value.selectedDecade,
        yearFilter: DiscoverYearFilter? = _discoverUiState.value.selectedYearFilter,
        countryCode: String? = _discoverUiState.value.selectedCountryCode,
        languageCode: String? = _discoverUiState.value.selectedLanguageCode,
        minRating: Double? = _discoverUiState.value.selectedMinRating,
        unwatchedOnly: Boolean = _discoverUiState.value.unwatchedOnly,
        page: Int = 1,
        append: Boolean = false,
    ) {
        val effectiveMediaFilter = if (mediaFilter == DiscoverMediaFilter.NETWORKS_STUDIOS) {
            DiscoverMediaFilter.ALL
        } else {
            mediaFilter
        }
        val showQuebecSetting = activeProfileState.value.preferences.showQuebecFilmsFilter
        val effectiveQuebec = quebecOnly && showQuebecSetting &&
            (effectiveMediaFilter == DiscoverMediaFilter.MOVIES || effectiveMediaFilter == DiscoverMediaFilter.TV_SHOWS)
        val effectiveGenreId = if (effectiveQuebec) {
            null
        } else {
            TmdbCatalogProvider.normalizeGenreIdForMediaFilter(genreId, effectiveMediaFilter)
        }
        val effectiveMood = if (moodFilter == DiscoverMoodFilter.UNDER_95_MINS && effectiveMediaFilter == DiscoverMediaFilter.TV_SHOWS) {
            null
        } else {
            moodFilter
        }
        val effectiveSort = if (sortOption == DiscoverSortOption.SHORTEST_RUNTIME && effectiveMediaFilter == DiscoverMediaFilter.TV_SHOWS) {
            DiscoverSortOption.MOST_POPULAR
        } else {
            sortOption
        }
        val prevUi = _discoverUiState.value
        val filterChanged = prevUi.mediaFilter != effectiveMediaFilter ||
            prevUi.sortOption != effectiveSort ||
            prevUi.selectedGenreId != effectiveGenreId ||
            prevUi.quebecOnly != effectiveQuebec ||
            prevUi.selectedProviderId != providerId ||
            prevUi.selectedMood != effectiveMood ||
            prevUi.selectedDecade != decadeFilter ||
            prevUi.selectedYearFilter != yearFilter ||
            prevUi.selectedCountryCode != countryCode ||
            prevUi.selectedLanguageCode != languageCode ||
            prevUi.selectedMinRating != minRating

        _discoverUiState.value = DiscoverUiState(
            mediaFilter = effectiveMediaFilter,
            sortOption = effectiveSort,
            selectedGenreId = effectiveGenreId,
            quebecOnly = effectiveQuebec,
            selectedProviderId = providerId,
            selectedMood = effectiveMood,
            selectedDecade = decadeFilter,
            selectedYearFilter = yearFilter,
            selectedCountryCode = countryCode,
            selectedLanguageCode = languageCode,
            selectedMinRating = minRating,
            unwatchedOnly = unwatchedOnly,
            loadingMore = append,
            hasMore = if (append) prevUi.hasMore else true,
        )
        if (!append) {
            activeDiscoverPage = 1
            if (filterChanged) {
                browseViewState.resetScrollPosition("tab_${NavTab.DISCOVER.name}")
            }
        }

        val prefsSnapshot = activeProfileState.value.preferences
        val discoverCacheKey = "${prefsSnapshot.tmdbLanguageTag()}|${prefsSnapshot.uiLanguage}|${prefsSnapshot.isCategoryEnabled(ContentCategory.ANIMATION)}|${prefsSnapshot.hideMoviesBefore1995}|${effectiveMediaFilter.name}|${effectiveSort.name}|${effectiveGenreId ?: "all"}|$effectiveQuebec|${providerId ?: "all"}|${effectiveMood?.id ?: "none"}|${yearFilter?.cacheKey ?: decadeFilter?.id ?: "any"}|${countryCode ?: "any"}|${languageCode ?: "any"}|${minRating ?: "any"}"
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
        discoverJob = trackTabJob(NavTab.DISCOVER, scope.launch {
            try {
                val prefs = activeProfileState.value.preferences
                val baseUrl = store.cloudBaseUrl.value
                val paged = runCatching {
                    tmdbCatalog.loadDiscoverCatalogPaged(
                        mediaFilter = effectiveMediaFilter,
                        sortOption = effectiveSort,
                        genreId = effectiveGenreId,
                        page = page,
                        cloudBaseUrl = baseUrl,
                        prefs = prefs,
                        quebecOnly = effectiveQuebec,
                        providerId = providerId,
                        moodFilter = effectiveMood,
                        decadeFilter = decadeFilter,
                        yearFilter = yearFilter,
                        countryCode = countryCode,
                        languageCode = languageCode,
                        minRating = minRating,
                    )
                }.getOrDefault(TmdbCatalogProvider.PagedMediaResult(emptyList(), hasMore = false))
                if (discoverRequestSeq == reqSeq) {
                    val prev = if (append) _discoverItems.value else emptyList()
                    val merged = (prev + paged.items).distinctBy { "${it.type}:${it.canonicalKey()}" }
                    val addedCount = merged.size - prev.size
                    _discoverItems.value = merged
                    probeRecentMoviesForCamOnly(paged.items)
                    if (!append) {
                        activeDiscoverPage = 1
                        if (page == 1 && merged.isNotEmpty()) {
                            putBounded(
                                discoverPage1Cache,
                                discoverCacheKey,
                                TimedCacheEntry(
                                    value = TmdbCatalogProvider.PagedMediaResult(merged, hasMore = paged.hasMore),
                                    cachedAtMs = currentTimeMillis(),
                                ),
                                MAX_DISCOVER_CACHE_ENTRIES,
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
        })
    }

    fun loadNextDiscoverPage() {
        val ui = _discoverUiState.value
        if (_discoverLoading.value ||
            ui.loadingMore ||
            !ui.hasMore
        ) return
        loadDiscover(
            mediaFilter = ui.mediaFilter,
            sortOption = ui.sortOption,
            genreId = ui.selectedGenreId,
            quebecOnly = ui.quebecOnly,
            providerId = ui.selectedProviderId,
            moodFilter = ui.selectedMood,
            decadeFilter = ui.selectedDecade,
            yearFilter = ui.selectedYearFilter,
            countryCode = ui.selectedCountryCode,
            languageCode = ui.selectedLanguageCode,
            minRating = ui.selectedMinRating,
            unwatchedOnly = ui.unwatchedOnly,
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
        liveSportsJob = trackTabJob(NavTab.LIVE_SPORTS, scope.launch {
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
        })
    }

    fun getLiveEventProviders(event: MediaItem): List<LiveSportsProvider.LiveEventProviderOption> =
        liveSportsProvider.getProvidersForEvent(event)

    suspend fun fetchLiveEventStreams(event: MediaItem): List<StreamSource> =
        runCatching {
            liveSportsProvider.loadStreamsForEvent(
                event = event,
                preferredLanguage = activeProfileState.value.preferences.contentLanguage,
                probeHealth = true,
            )
        }.getOrDefault(emptyList())

    /**
     * Launches a live sports event using the exact same full-screen Movie/Series Server Picker overlay:
     * 1. Scans the chosen provider's English & French streams with live HLS/segment health checks.
     * 2. If the chosen provider returns no working streams, automatically fails over to the backup provider(s).
     * 3. Verifies proxy reachability when Proxied mode is enabled (auto-falling back to direct on 403).
     * 4. Appends backup provider working streams to the active player's server switcher in the background.
     */
    fun playLiveEventFromProvider(
        event: MediaItem,
        preferredAddonId: String? = null,
    ) {
        if (isPlaybackLaunchInFlight()) return
        val allProviders = liveSportsProvider.getProvidersForEvent(event)
        val orderedProviders = if (!preferredAddonId.isNullOrBlank()) {
            val chosen = allProviders.filter { it.addonId == preferredAddonId }
            val backups = allProviders.filter { it.addonId != preferredAddonId }
            chosen + backups
        } else {
            allProviders
        }
        val firstProviderName = orderedProviders.firstOrNull()?.displayName ?: "Live Sports"
        val isFr = isUiFrench()
        val reqId = beginPlaybackLaunch(
            item = event,
            season = 0,
            episode = 0,
            episodeTitle = "",
            initialStage = PlaybackLaunchStage.FINDING_STREAMS,
            onRetry = { playLiveEventFromProvider(event, preferredAddonId) },
        )
        updatePlaybackLaunch(reqId) { st ->
            st.copy(
                badgeSubtitle = "LIVE · ${firstProviderName.uppercase()}",
                statusTextOverride = if (isFr) {
                    "Recherche des serveurs $firstProviderName..."
                } else {
                    "Scanning $firstProviderName servers..."
                },
            )
        }

        playbackLaunchJob = scope.launch {
            try {
                val preferredLang = activeProfileState.value.preferences.contentLanguage
                var winningStreams: List<StreamSource> = emptyList()
                var winningProvider: LiveSportsProvider.LiveEventProviderOption? = null
                var previousFailedName: String? = null

                for (prov in orderedProviders) {
                    if (!isLaunchStillCurrent(reqId)) return@launch
                    val statusMsg = when {
                        previousFailedName != null -> if (isFr) {
                            "$previousFailedName indisponible — recherche sur ${prov.displayName}..."
                        } else {
                            "$previousFailedName unavailable — scanning ${prov.displayName}..."
                        }
                        else -> if (isFr) {
                            "Recherche des serveurs ${prov.displayName}..."
                        } else {
                            "Scanning ${prov.displayName} servers..."
                        }
                    }
                    updatePlaybackLaunch(reqId) { st ->
                        st.copy(
                            stage = PlaybackLaunchStage.FINDING_STREAMS,
                            badgeSubtitle = "LIVE · ${prov.displayName.uppercase()}",
                            statusTextOverride = statusMsg,
                        )
                    }
                    val streams = runCatching {
                        liveSportsProvider.loadStreamsForEventProvider(
                            event = event,
                            addonId = prov.addonId,
                            preferredLanguage = preferredLang,
                            probeHealth = true,
                        )
                    }.getOrDefault(emptyList())
                    if (!isLaunchStillCurrent(reqId)) return@launch

                    if (streams.isNotEmpty()) {
                        winningStreams = streams
                        winningProvider = prov
                        break
                    }
                    previousFailedName = prov.displayName
                }

                if (winningStreams.isEmpty() || winningProvider == null) {
                    updatePlaybackLaunch(reqId) { st ->
                        st.copy(
                            stage = PlaybackLaunchStage.ERROR,
                            isErrorNoStreams = false,
                            errorMessage = if (isFr) {
                                "Aucun flux anglais ou français fonctionnel pour ${event.title}."
                            } else {
                                "No working English or French streams found for ${event.title}."
                            },
                            canRetry = true,
                        )
                    }
                    return@launch
                }

                val bestRaw = winningStreams.first()
                val chosenQuality = StreamMetadataParser.normalizeQuality(bestRaw.qualityTag)
                    .ifBlank { bestRaw.qualityTag.ifBlank { "HD" } }
                if (!updatePlaybackLaunch(reqId) { st ->
                        st.copy(
                            stage = PlaybackLaunchStage.SELECTING_QUALITY,
                            qualityLabel = chosenQuality,
                            badgeSubtitle = "LIVE · ${winningProvider.displayName.uppercase()}",
                            statusTextOverride = if (isFr) {
                                "Connexion à ${winningProvider.displayName} · $chosenQuality..."
                            } else {
                                "Connecting to ${winningProvider.displayName} · $chosenQuality..."
                            },
                        )
                    }
                ) return@launch

                // If Proxied mode is enabled, verify the proxied stream actually works; if upstream
                // blocks the Worker IP (HTTP 403), seamlessly fall back to the verified direct URL.
                val finalPlayable = resolveWorkingLivePlayableStream(bestRaw)
                if (!isLaunchStillCurrent(reqId)) return@launch

                if (!updatePlaybackLaunch(reqId) { st ->
                        st.copy(
                            stage = PlaybackLaunchStage.BUFFERING_VIDEO,
                            qualityLabel = chosenQuality,
                            statusTextOverride = null,
                        )
                    }
                ) return@launch

                val sessionAtLaunch = ++playbackSessionSeq
                _destination.value = AppDestination.Player(
                    item = event,
                    detail = null,
                    stream = finalPlayable,
                    allStreams = winningStreams,
                    externalSubtitles = emptyList(),
                    season = 0,
                    episode = 0,
                    episodeTitle = "",
                    startPositionMs = 0L,
                )

                // Populate backup provider's working streams into the in-player Server Switcher in the background
                val remainingProviders = orderedProviders.filter { it.addonId != winningProvider.addonId }
                if (remainingProviders.isNotEmpty()) {
                    scope.launch {
                        val backupStreams = remainingProviders.flatMap { backup ->
                            runCatching {
                                liveSportsProvider.loadStreamsForEventProvider(
                                    event = event,
                                    addonId = backup.addonId,
                                    preferredLanguage = preferredLang,
                                    probeHealth = true,
                                )
                            }.getOrDefault(emptyList())
                        }
                        if (backupStreams.isEmpty()) return@launch
                        val curDest = _destination.value as? AppDestination.Player ?: return@launch
                        if (playbackSessionSeq != sessionAtLaunch || curDest.item.id != event.id) return@launch
                        val seen = curDest.allStreams.map { it.url }.toHashSet()
                        val merged = curDest.allStreams + backupStreams.filter { seen.add(it.url) }
                        _destination.value = curDest.copy(allStreams = merged)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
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

    private suspend fun resolveWorkingLivePlayableStream(directStream: StreamSource): StreamSource {
        if (_streamRoutingMode.value != "proxied") return directStream
        val proxied = maybeProxyStream(directStream)
        if (proxied.url == directStream.url) return directStream
        val probe = liveSportsProvider.probeLiveStream(proxied)
        return if (probe.working) proxied else directStream
    }

    fun refreshPreSearch(filterTypeOverride: MediaType? = _searchFilterType.value) {
        preSearchJob?.cancel()
        preSearchJob = trackTabJob(NavTab.SEARCH, scope.launch {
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
        })
    }

    fun loadMorePreSearchRow(rowId: String) {
        if (!loadingMorePreSearchRows.add(rowId)) return
        val nextPage = (preSearchRowPages[rowId] ?: 3) + 1
        if (nextPage > 10) {
            loadingMorePreSearchRows.remove(rowId)
            return
        }
        trackTabJob(NavTab.SEARCH, scope.launch {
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
        })
    }

    fun reshuffleSimklRecommendations() {
        homeRotationNonce++
        simklManager.reshuffleRecommendations()
        val prefs = activeProfileState.value.preferences
        val baseUrl = store.cloudBaseUrl.value
        scope.launch {
            refreshBecauseYouWatched(prefs, baseUrl)
        }
    }

    private var lastLiveCloudPullMs: Long = 0L

    fun updateLiveLibrary(profileId: String, cloudUserId: String?, library: LiveLibrary) {
        scope.launch {
            if (store.updateLiveLibrary(profileId, cloudUserId, library)) scheduleCloudBackup()
        }
    }

    /**
     * Pulls the latest cloud profile snapshot (including synced LIVE `hiddenChannels`,
     * groups, and preferences edited on another device such as macOS or Windows).
     */
    fun syncLiveLibraryFromCloud(force: Boolean = false) {
        val now = currentTimeMillis()
        if (!force && now - lastLiveCloudPullMs < 4_000L) return
        lastLiveCloudPullMs = now
        scope.launch {
            runCatching { pullActiveCloudStateSilent() }
        }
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
                (curTab == NavTab.LIVE_SPORTS && !prefs.isCategoryEnabled(ContentCategory.LIVE_SPORTS)) ||
                (curTab == NavTab.LIVE_CREATORS && !prefs.showLiveTab)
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

    fun returnToOnboardingPreferences() {
        if (_onboardingUi.value.step == OnboardingUiState.STEP_SIMKL) {
            simklManager.cancelDeviceSignIn()
            _onboardingUi.value = _onboardingUi.value.copy(step = OnboardingUiState.STEP_PREFERENCES)
        }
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
            _runtimeSportsAddons.value = mergeRuntimeSportsAddons(cfg.sportsAddons)
        }
    }

    private fun activeCloudSessionToken(): String {
        val pid = activeProfileState.value.profile.id
        return secretStore.getSecret(cloudSessionKey(pid)).ifBlank {
            secretStore.getSecret(KEY_ADMIN_TOKEN)
        }
    }

    private suspend fun maybeProxyStream(stream: StreamSource): StreamSource {
        if (IpRelayClient.isProxiedStreamUrl(stream.url)) return stream
        val baseUrl = store.cloudBaseUrl.value
        val token = activeCloudSessionToken()
        if (stream.isLive) {
            if (_streamRoutingMode.value != "proxied") return stream
            if (baseUrl.isBlank() || token.isBlank()) return stream
            val signed = cloudClient.signProxiedStreamUrl(
                rawBaseUrl = baseUrl,
                sessionToken = token,
                streamUrl = stream.url,
                kind = "sports",
                headers = stream.headers,
            )
            return if (signed.success && signed.proxiedUrl.isNotBlank()) {
                stream.copy(url = signed.proxiedUrl, headers = emptyMap())
            } else {
                stream
            }
        }

        return stream
    }

    private fun addonLimitMessage() = if (isUiFrench()) {
        "Les fournisseurs limitent les requêtes. Réessayez dans une minute. TorBox reste protégé."
    } else {
        "Providers are limiting requests. Try again in a minute. TorBox stays protected."
    }

    private fun protectionError() =
        stringsForLanguage(activeProfileState.value.preferences.uiLanguage).ipProtectionFallbackNotice

    private suspend fun playbackRoutes(stream: StreamSource, alternatives: List<StreamSource>): PlaybackRoutes? {
        if (stream.isLive) return PlaybackRoutes(maybeProxyStream(stream), alternatives)
        val config = currentIpRelayConfig()
        return protectedPlayback(stream, alternatives, config, signBatch = { urls ->
            val result = cloudClient.signProxiedStreamUrlsBatch(config.workerBaseUrl, config.sessionToken, urls)
            println("[IP] sign=batch status=${result.statusCode} requested=${urls.size}")
            if (result.success) result.proxiedUrls else emptyList()
        }, signOne = { source ->
            val result = cloudClient.signProxiedStreamUrl(
                config.workerBaseUrl, config.sessionToken, source.url, "torbox", source.headers,
            )
            println("[IP] sign=single status=${result.statusCode}")
            result.proxiedUrl.takeIf { result.success }
        })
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
        val langTag = activeProfileState.value.preferences.tmdbLanguageTag()
        lookupStandardSearchCache(trimmed, mediaType, langTag)?.let { cached ->
            lastTmdbSearchKey = trimmed to mediaType
            _searchResults.value = cached
            _searchLoading.value = false
            return
        }

        val startedAtMs = currentTimeMillis()
        searchJob = trackTabJob(NavTab.SEARCH, scope.launch {
            _searchLoading.value = true
            // Short typing debounce prevents firing overlapping network bursts on every keystroke
            delay(160L)
            if (seq != searchSequence) return@launch

            val merged = fetchStandardSearchResults(trimmed, mediaType) { fastPartial ->
                if (seq == searchSequence && aiDisplayedForSequence != seq && fastPartial.isNotEmpty()) {
                    _searchResults.value = fastPartial
                    _searchLoading.value = false
                }
            }
            if (seq != searchSequence) return@launch
            lastTmdbSearchKey = trimmed to mediaType
            storeStandardSearchCache(trimmed, mediaType, langTag, merged)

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
            aiSearchJob = trackTabJob(NavTab.SEARCH, scope.launch {
                runAiSearch(trimmed, mediaType, seq)
            })
        })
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
            aiSearchJob = trackTabJob(NavTab.SEARCH, scope.launch {
                runAiSearch(trimmed, mediaType, seq)
            })
            return
        }

        val isNaturalLanguage = HybridSearchHeuristics.isNaturalLanguageOrDiscoveryQuery(trimmed)
        if (isNaturalLanguage) {
            // Keep fast standard search running as non-blocking fallback while AI search executes
            val alreadySettled = lastTmdbSearchKey == (trimmed to mediaType) && !_searchLoading.value
            if (!alreadySettled) {
                searchJob?.cancel()
                searchJob = trackTabJob(NavTab.SEARCH, scope.launch {
                    val merged = fetchStandardSearchResults(trimmed, mediaType)
                    if (seq == searchSequence && aiDisplayedForSequence != seq) {
                        lastTmdbSearchKey = trimmed to mediaType
                        _searchResults.value = merged
                        _searchLoading.value = false
                    }
                })
            }
            inFlightAiKey = trimmed to mediaType
            aiSearchJob = trackTabJob(NavTab.SEARCH, scope.launch {
                runAiSearch(trimmed, mediaType, seq)
            })
            return
        }

        // Standard title query on explicit submit: check standard results first and call AI immediately if empty/weak
        val alreadySettled = lastTmdbSearchKey == (trimmed to mediaType) && !_searchLoading.value
        if (alreadySettled) {
            searchJob?.cancel()
            val currentResults = _searchResults.value
            if (HybridSearchHeuristics.areTmdbResultsWeakForQuery(trimmed, currentResults)) {
                inFlightAiKey = trimmed to mediaType
                aiSearchJob = trackTabJob(NavTab.SEARCH, scope.launch {
                    runAiSearch(trimmed, mediaType, seq)
                })
            }
            return
        }

        searchJob?.cancel()
        searchJob = trackTabJob(NavTab.SEARCH, scope.launch {
            val langTag = activeProfileState.value.preferences.tmdbLanguageTag()
            val cached = lookupStandardSearchCache(trimmed, mediaType, langTag)
            if (cached != null) {
                if (seq != searchSequence) return@launch
                lastTmdbSearchKey = trimmed to mediaType
                _searchResults.value = cached
                _searchLoading.value = false
                if (HybridSearchHeuristics.areTmdbResultsWeakForQuery(trimmed, cached)) {
                    inFlightAiKey = trimmed to mediaType
                    aiSearchJob = trackTabJob(NavTab.SEARCH, scope.launch {
                        runAiSearch(trimmed, mediaType, seq)
                    })
                }
                return@launch
            }
            _searchLoading.value = true
            val merged = fetchStandardSearchResults(trimmed, mediaType) { fastPartial ->
                if (seq == searchSequence && aiDisplayedForSequence != seq && fastPartial.isNotEmpty()) {
                    _searchResults.value = fastPartial
                    _searchLoading.value = false
                }
            }
            if (seq != searchSequence) return@launch
            lastTmdbSearchKey = trimmed to mediaType
            storeStandardSearchCache(trimmed, mediaType, langTag, merged)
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
                aiSearchJob = trackTabJob(NavTab.SEARCH, scope.launch {
                    runAiSearch(trimmed, mediaType, seq)
                })
            } else {
                if (aiDisplayedForSequence != seq) {
                    _searchResults.value = merged
                }
                _searchLoading.value = false
            }
        })
    }

    private suspend fun fetchStandardSearchResults(
        q: String,
        mediaType: MediaType?,
        onFastPartialResults: ((List<MediaItem>) -> Unit)? = null,
    ): List<MediaItem> = coroutineScope {
        val prefs = activeProfileState.value.preferences
        val preferLocalizedTmdbFirst = prefs.tmdbLanguageTag().startsWith("fr", ignoreCase = true)
        val includeAnime = prefs.isCategoryEnabled(ContentCategory.ANIME)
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
            withTimeoutOrNull(2_000L) {
                runCatching {
                    sourceManager.searchAll(
                        configs = activeProfileState.value.sources,
                        query = q,
                        mediaType = mediaType,
                        langTag = prefs.tmdbLanguageTag(),
                        skipBuiltInTmdb = true,
                    )
                }.getOrDefault(emptyList())
            }.orEmpty()
        }
        val animeDef = if (includeAnime) {
            async {
                withTimeoutOrNull(1_500L) {
                    runCatching { aniListProvider.searchAnime(q, limit = 14) }.getOrDefault(emptyList())
                }.orEmpty()
            }
        } else {
            null
        }
        val tmdbHits = tmdbDef.await().filterNot { it.item.isLiveEvent }
        if (tmdbHits.isNotEmpty() && onFastPartialResults != null) {
            val fastOnly = mergeStandardSearchResults(
                tmdbHits = tmdbHits,
                core = emptyList(),
                anime = emptyList(),
                preferLocalizedTmdbFirst = preferLocalizedTmdbFirst,
            )
            if (fastOnly.isNotEmpty()) {
                onFastPartialResults(fastOnly)
            }
        }
        val core = coreDef.await().filterNot { it.isLiveEvent }
        val anime = animeDef?.await().orEmpty().filter { !it.isLiveEvent && (mediaType == null || it.type == mediaType) }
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

    fun closeSettingsToPreviousTab() {
        val target = if (lastNonSettingsTab == NavTab.SETTINGS) NavTab.HOME else lastNonSettingsTab
        selectTab(target)
    }

    // The initial stream lookup, cast and ratings run independently. Give them
    // a short shared window to settle without cancelling any slower lookups.
    internal suspend fun awaitDetailExtras() {
        withTimeoutOrNull(1800L) {
            detailExtrasJob?.join()
            detailRatingsJob?.join()
            detailSeasonsJob?.join()
            detailLoadJob?.join()
        }
    }

    fun openDetail(item: MediaItem, pushToBackStack: Boolean = true) {
        if (item.isHiddenCatalogPlaceholder()) return
        if (item.isLiveEvent) {
            playLiveEventFromProvider(item, preferredAddonId = null)
            return
        }
        val cur = _destination.value
        if (pushToBackStack) {
            val isSameDetail = cur is AppDestination.Detail && cur.item.canonicalKey() == item.canonicalKey()
            if (!isSameDetail) {
                pushBackStack(cur)
            }
        }
        detailLoadJob?.cancel()
        detailExtrasJob?.cancel()
        detailRatingsJob?.cancel()
        detailSeasonsJob?.cancel()
        detailStreamsJob?.cancel()
        val prefsSnapshot = activeProfileState.value.preferences
        val detailCacheKey = "${item.type}:${item.canonicalKey()}:${prefsSnapshot.tmdbLanguageTag()}"
        val cachedDetail = detailCache[detailCacheKey]?.takeIf {
            (currentTimeMillis() - it.cachedAtMs) < DETAIL_CACHE_TTL_MS
        }?.value
        _detailLoading.value = cachedDetail == null
        _detailState.value = cachedDetail ?: MediaDetail(item = item)
        _detailMultiRatings.value = null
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
                    ensureActive()
                    putBounded(detailCache, detailCacheKey, TimedCacheEntry(resolved, currentTimeMillis()), MAX_DETAIL_CACHE_ENTRIES)
                    _detailState.value = resolved
                    resolved
                } finally {
                    if (kotlinx.coroutines.currentCoroutineContext()[Job]?.isActive == true) {
                        _detailLoading.value = false
                    }
                }
            }

            // Non-blocking background load for TMDB Cast/Directors, Movie Franchise Collection,
            // "More like this", and Multi-Source Ratings (IMDb, RT, Metacritic, TMDB).
            val targetKey = loaded.item.canonicalKey()
            detailExtrasJob?.cancel()
            detailExtrasJob = scope.launch {
                val extras = runCatching {
                    tmdbCatalog.loadDetailExtras(loaded.item, cloudBaseUrl.value, prefs)
                }.getOrNull()
                if (extras != null && _detailState.value?.item?.canonicalKey() == targetKey) {
                    val curDetail = _detailState.value ?: loaded
                    val todayIso = dev.couchplay.shared.platform.localDateIsoToday()
                    val updated = curDetail.copy(
                        item = curDetail.item.copy(
                            tmdbId = curDetail.item.tmdbId ?: extras.tmdbId,
                            runtimeMinutes = extras.runtimeMinutes ?: curDetail.item.runtimeMinutes,
                            releaseDate = curDetail.item.releaseDate ?: extras.firstAirDate,
                            isUnreleased = curDetail.item.isUnreleased ||
                                (extras.firstAirDate != null && extras.firstAirDate > todayIso),
                        ),
                        castMembers = extras.castMembers.ifEmpty { curDetail.castMembers },
                        collection = extras.collection ?: curDetail.collection,
                        similarItems = extras.similarItems.ifEmpty { curDetail.similarItems },
                        showStatus = extras.showStatus ?: curDetail.showStatus,
                    )
                    _detailState.value = updated
                    detailCache[detailCacheKey] = TimedCacheEntry(updated, currentTimeMillis())
                    recordTheatricalHomeRelease(updated.item, extras.theatricalHomeRelease)
                    if (extras.isTheatricalOnly) {
                        val curStreams = _loadedStreams.value
                        if (curStreams.isNotEmpty()) {
                            val patched = StreamMetadataParser.applyTheatricalOnlyCamFallback(curStreams, isTheatricalOnly = true)
                            _loadedStreams.value = patched
                            recordCamOnlyStatus(updated.item, patched)
                        }
                    }

                    // Non-blocking TMDB fallback for directors/cast missing profile photos (zero Simkl API calls)
                    val missingPortraits = updated.castMembers.filter { it.profileUrl.isNullOrBlank() }
                    if (missingPortraits.isNotEmpty()) {
                        launch {
                            val fallbackMap = runCatching {
                                tmdbCatalog.resolveMissingCastPortraits(missingPortraits, store.cloudBaseUrl.value)
                            }.getOrDefault(emptyMap())
                            if (fallbackMap.isNotEmpty() && _detailState.value?.item?.canonicalKey() == targetKey) {
                                val latest = _detailState.value ?: return@launch
                                val patchedCast = latest.castMembers.map { m ->
                                    if (m.profileUrl.isNullOrBlank()) {
                                        val fb = fallbackMap[m.id]
                                        if (!fb.isNullOrBlank()) m.copy(profileUrl = fb) else m
                                    } else m
                                }
                                val patchedDetail = latest.copy(castMembers = patchedCast)
                                _detailState.value = patchedDetail
                                detailCache[detailCacheKey] = TimedCacheEntry(patchedDetail, currentTimeMillis())
                            }
                        }
                    }
                }
                val tmdbForRatings = extras?.tmdbId
                    ?: loaded.item.tmdbId
                    ?: loaded.item.id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")
                if (!tmdbForRatings.isNullOrBlank()) {
                    detailRatingsJob?.cancel()
                    detailRatingsJob = scope.launch {
                        val ratings = runCatching {
                            cloudClient.fetchMultiSourceRatings(
                                rawBaseUrl = cloudBaseUrl.value,
                                mediaType = loaded.item.type,
                                tmdbId = tmdbForRatings,
                                imdbIdHint = loaded.item.imdbId,
                            )
                        }.getOrNull()
                        if (ratings != null) {
                            recordResolvedRatings(loaded.item, ratings)
                            if (_detailState.value?.item?.canonicalKey() == targetKey) {
                                _detailMultiRatings.value = ratings
                            }
                        }
                    }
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
                    if (loaded.item.type == MediaType.SERIES && resolvedProgress.isTargetUnreleased) {
                        if (_detailState.value?.item?.canonicalKey() == loaded.item.canonicalKey()) {
                            _loadedStreams.value = emptyList()
                            _detailTorBoxUnavailable.value = false
                        }
                    } else {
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
                        val probe = RelayPrefetch()
                        val rawStreams = runCatching {
                            sourceManager.loadStreams(sources, loaded.item, s, e, relayConfig = currentIpRelayConfig().copy(prefetch = probe))
                        }.getOrElse {
                            ensureActive()
                            probe.markIncomplete()
                            emptyList()
                        }
                        ensureActive()
                        val rankedStreams = StreamMetadataParser.assignSpaceServerNames(
                            StreamMetadataParser.applyTheatricalOnlyCamFallback(
                                TorBoxProvider.rankStreams(rawStreams, preferredLanguage = preferredLang),
                                isTheatricalOnly = isKnownTheatricalOnly(loaded.item),
                            ),
                        )
                        recordCamOnlyStatus(loaded.item, rankedStreams)
                        if (_detailState.value?.item?.canonicalKey() == loaded.item.canonicalKey()) {
                            _loadedStreams.value = rankedStreams
                            _detailAvailableLanguages.value = StreamMetadataParser.detectAvailableLanguages(rankedStreams, loaded.item)
                            if (hasActiveTorBox() && !probe.isIncomplete) {
                                _detailTorBoxChecked.value = true
                                _detailTorBoxUnavailable.value = rankedStreams.none { it.isDirectPlayable }
                            }
                        }
                    }
                } finally {
                    _streamsLoading.value = false
                }
            }
        }
    }

    fun openPerson(member: CastMember) {
        openPersonById(member.id, member.name, member.profileUrl, pushToBackStack = true)
    }

    fun openPersonById(
        personId: Int,
        name: String,
        profileUrl: String? = null,
        pushToBackStack: Boolean = true,
    ) {
        if (personId <= 0) return
        val cur = _destination.value
        if (pushToBackStack) {
            val isSame = cur is AppDestination.Person && cur.personId == personId
            if (!isSame) {
                pushBackStack(cur)
            }
        }
        personLoadJob?.cancel()
        _personFilmography.value = null
        _personLoading.value = true
        _destination.value = AppDestination.Person(personId, name, profileUrl)
        personLoadJob = scope.launch {
            try {
                val prefs = activeProfileState.value.preferences
                val loaded = runCatching {
                    tmdbCatalog.loadPersonFilmography(personId, cloudBaseUrl.value, prefs)
                }.getOrNull()
                if ((_destination.value as? AppDestination.Person)?.personId == personId) {
                    _personFilmography.value = loaded
                }
            } finally {
                if ((_destination.value as? AppDestination.Person)?.personId == personId) {
                    _personLoading.value = false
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
                putBounded(episodeRatingsCache, cacheKey, result, MAX_EPISODE_RATINGS_CACHE_ENTRIES)
            } else {
                // Also cache clean notFound for this session so reopening is instant
                putBounded(episodeRatingsCache, cacheKey, result, MAX_EPISODE_RATINGS_CACHE_ENTRIES)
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

    private fun isRequestedEpisodeUnreleased(
        item: MediaItem,
        detail: MediaDetail?,
        season: Int,
        episode: Int,
    ): Boolean {
        if (item.type != MediaType.SERIES || season <= 0 || episode <= 0) return false
        val currentDetail = detail?.takeIf { it.item.canonicalKey() == item.canonicalKey() }
            ?: _detailState.value?.takeIf { it.item.canonicalKey() == item.canonicalKey() }
            ?: return false
        val ep = currentDetail.seasons
            .firstOrNull { it.number == season }
            ?.episodes
            ?.firstOrNull { it.episode == episode }
            ?: return false
        val watchedIndex = combinedWatchedIndex()
        val epKey = EpisodeKey(season, episode)
        val simklConnected = activeProfileState.value.simkl.connected
        val isWatched = epKey in watchedIndex.watchedEpisodesFor(currentDetail.item) ||
            (!simklConnected && activeProfileState.value.progress.any { wp ->
                ShowProgressResolver.matchesProgress(wp, currentDetail.item) &&
                    wp.season == season &&
                    wp.episode == episode &&
                    (wp.completed || wp.previouslyWatched)
            })
        return ShowProgressResolver.isEpisodeUnreleased(
            episode = ep,
            detail = currentDetail,
            isWatched = isWatched,
        )
    }

    fun fetchStreamsFor(item: MediaItem, season: Int, episode: Int) {
        if (isRequestedEpisodeUnreleased(item, detail = null, season = season, episode = episode)) {
            emitToast(
                dev.couchplay.shared.ui.i18n
                    .stringsForLanguage(activeProfileState.value.preferences.uiLanguage)
                    .episodeNotReleasedToast,
                variant = AlertToastVariant.WARNING,
            )
            return
        }
        detailStreamsJob?.cancel()
        detailStreamsJob = scope.launch {
            _streamsLoading.value = true
            try {
                val preferredLang = activeProfileState.value.preferences.contentLanguage
                val probe = RelayPrefetch()
                val rawStreams = sourceManager.loadStreams(
                    configs = activeProfileState.value.sources,
                    item = item,
                    season = season,
                    episode = episode,
                    relayConfig = currentIpRelayConfig().copy(prefetch = probe),
                )
                val ranked = StreamMetadataParser.assignSpaceServerNames(
                    StreamMetadataParser.applyTheatricalOnlyCamFallback(
                        TorBoxProvider.rankStreams(rawStreams, preferredLanguage = preferredLang),
                        isTheatricalOnly = isKnownTheatricalOnly(item),
                    ),
                )
                recordCamOnlyStatus(item, ranked)
                if (_detailState.value?.item?.canonicalKey() == item.canonicalKey()) {
                    if (probe.isRateLimited && ranked.none { it.isDirectPlayable }) {
                        emitToast(addonLimitMessage(), variant = AlertToastVariant.WARNING)
                    }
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
        allowReplaceInFlight: Boolean = false,
    ) {
        if (isRequestedEpisodeUnreleased(item, detail = detail, season = season, episode = episode)) {
            emitToast(
                dev.couchplay.shared.ui.i18n
                    .stringsForLanguage(activeProfileState.value.preferences.uiLanguage)
                    .episodeNotReleasedToast,
                variant = AlertToastVariant.WARNING,
            )
            return
        }
        if (!allowReplaceInFlight && isPlaybackLaunchInFlight()) return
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
        val probe = RelayPrefetch()
        val rawStreams = sourceManager.loadStreams(sources, resolvedItem, resolvedSeason, resolvedEpisode,
            relayConfig = currentIpRelayConfig().copy(prefetch = probe))
        val streams = StreamMetadataParser.assignSpaceServerNames(
            StreamMetadataParser.applyTheatricalOnlyCamFallback(
                TorBoxProvider.rankStreams(rawStreams, preferredLanguage = preferredLang),
                isTheatricalOnly = isKnownTheatricalOnly(resolvedItem),
            ),
        )
        if (!isLaunchStillCurrent(reqId)) {
            _streamsLoading.value = false
            return
        }
        _loadedStreams.value = streams
        recordCamOnlyStatus(resolvedItem, streams)
        if (_detailState.value?.item?.canonicalKey() == resolvedItem.canonicalKey() && streams.isNotEmpty()) {
            _detailAvailableLanguages.value = StreamMetadataParser.detectAvailableLanguages(streams, resolvedItem)
        }
        _streamsLoading.value = false

        val playableStreams = streams.filter { it.isDirectPlayable }
        if (playableStreams.isEmpty()) {
            if (probe.isRateLimited) error(addonLimitMessage())
            if (probe.isIncomplete) error(protectionError())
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
        val titleMemKey = resolvedItem.tmdbId?.takeIf { it.isNotBlank() }?.let { "tmdb:$it" } ?: resolvedItem.canonicalKey()
        val rememberedTrack = if (!resolvedItem.isLiveEvent) {
            activeProfileState.value.playerSettings.showTrackMemory[titleMemKey]
        } else null
        val rememberedMatch = rememberedTrack?.let { mem ->
            val byId = mem.preferredStreamId?.takeIf { it.isNotBlank() }?.let { sid ->
                hwCandidateStreams.firstOrNull { it.id == sid }
            }
            byId ?: mem.preferredServerGroupKey?.takeIf { it.isNotBlank() }?.let { grp ->
                hwCandidateStreams.firstOrNull { it.serverGroupKey.equals(grp, ignoreCase = true) }
            }
        }
        val effectiveLangForPick = rememberedTrack?.audioLang?.takeIf { it.isNotBlank() } ?: preferredLang
        val effectiveQualityForPick = rememberedTrack?.preferredQuality?.takeIf { it.isNotBlank() } ?: effectivePreferredQ
        var rawBest = rememberedMatch ?: StreamMetadataParser.pickBestStreamForPreferredQuality(
            streams = hwCandidateStreams,
            preferredQuality = effectiveQualityForPick,
            preferredLanguage = effectiveLangForPick,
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
                        relayConfig = currentIpRelayConfig(),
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

        val routes = playbackRoutes(rawBest, streams) ?: error(protectionError())
        val proxiedStreams = routes.servers
        val firstPlayable = routes.selected
        rememberShowStreamPreference(resolvedItem, firstPlayable)

        val (fetchedSubs, expectedRuntimeSec) = kotlinx.coroutines.coroutineScope {
            val subsDef = async {
                runCatching {
                    sourceManager.loadExternalSubtitles(sources, resolvedItem, resolvedSeason, resolvedEpisode)
                }.getOrDefault(emptyList())
            }
            val runtimeDef = async {
                kotlinx.coroutines.withTimeoutOrNull(2_500L) {
                    runCatching {
                        tmdbCatalog.resolveExpectedRuntimeSec(
                            item = resolvedItem,
                            detail = resolvedDetail,
                            season = resolvedSeason,
                            episode = resolvedEpisode,
                            cloudBaseUrl = cloudBaseUrl.value,
                            prefs = activeProfileState.value.preferences,
                        )
                    }.getOrNull()
                }
            }
            subsDef.await() to runtimeDef.await()
        }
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

        beginMovieWatchSession(resolvedItem)
        _destination.value = AppDestination.Player(
            item = resolvedItem,
            detail = resolvedDetail,
            stream = firstPlayable,
            allStreams = proxiedStreams,
            externalSubtitles = subs,
            season = resolvedSeason,
            episode = resolvedEpisode,
            episodeTitle = resolvedEpTitle,
            startPositionMs = savedPos,
            expectedRuntimeSec = expectedRuntimeSec,
        )
        ensureCastMembersForActivePlayer(resolvedItem, resolvedDetail)
        fetchSegmentsForActivePlayer(resolvedItem, resolvedDetail, firstPlayable, resolvedSeason, resolvedEpisode)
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
        rememberStream: Boolean = true,
    ) {
        if (rememberStream && !item.isLiveEvent && !stream.isLive) {
            rememberShowStreamPreference(item, stream)
        }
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

                val routes = playbackRoutes(stream, allStreams) ?: run {
                    if (reqId == null) notifyIpRelayBlocked()
                    error(protectionError())
                }
                val effectiveStream = routes.selected
                val pos = if (stream.isLive) 0L else {
                    startPositionMs ?: store.getProgressForItem(item, season, episode)?.let {
                        if (!it.completed && it.positionMs > 5_000L) it.positionMs else 0L
                    } ?: 0L
                }
                val existingRuntimeSec = (_destination.value as? AppDestination.Player)
                    ?.takeIf {
                        it.item.canonicalKey() == item.canonicalKey() &&
                            it.season == season &&
                            it.episode == episode
                    }?.expectedRuntimeSec
                val expectedRuntimeSec = if (stream.isLive || item.isLiveEvent) {
                    null
                } else {
                    existingRuntimeSec ?: kotlinx.coroutines.withTimeoutOrNull(2_500L) {
                        runCatching {
                            tmdbCatalog.resolveExpectedRuntimeSec(
                                item = item,
                                detail = resolvedDetail,
                                season = season,
                                episode = episode,
                                cloudBaseUrl = cloudBaseUrl.value,
                                prefs = activeProfileState.value.preferences,
                            )
                        }.getOrNull()
                    }
                }
                if (reqId != null && !isLaunchStillCurrent(reqId)) return@launch
                if (reqId != null) {
                    if (!updatePlaybackLaunch(reqId) { st ->
                            st.copy(stage = PlaybackLaunchStage.BUFFERING_VIDEO, qualityLabel = chosenQuality)
                        }
                    ) return@launch
                }
                if (!alreadyInPlayer) {
                    beginMovieWatchSession(item)
                }
                _destination.value = AppDestination.Player(
                    item = item,
                    detail = resolvedDetail,
                    stream = effectiveStream,
                    allStreams = routes.servers,
                    externalSubtitles = subs,
                    season = season,
                    episode = episode,
                    episodeTitle = episodeTitle,
                    startPositionMs = pos,
                    expectedRuntimeSec = expectedRuntimeSec,
                )
                ensureCastMembersForActivePlayer(item, resolvedDetail)
                fetchSegmentsForActivePlayer(item, resolvedDetail, effectiveStream, season, episode)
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
            allowReplaceInFlight = true,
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

    private fun fetchSegmentsForActivePlayer(
        item: MediaItem,
        detail: MediaDetail?,
        stream: StreamSource,
        season: Int,
        episode: Int,
    ) {
        playerSegmentsJob?.cancel()
        _playerSegments.value = emptyList()
        if (stream.isLive || item.isLiveEvent) return
        val segTmdbId = item.tmdbId
            ?: detail?.item?.tmdbId
            ?: item.id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")
        if (segTmdbId.isNullOrBlank()) return
        playerSegmentsJob = scope.launch {
            val fetched = runCatching {
                cloudClient.fetchMediaSegments(
                    rawBaseUrl = cloudBaseUrl.value,
                    mediaType = item.type,
                    tmdbId = segTmdbId,
                    season = season,
                    episode = episode,
                )
            }.getOrDefault(emptyList())
            val activePlayer = _destination.value as? AppDestination.Player
            if (activePlayer != null &&
                activePlayer.item.canonicalKey() == item.canonicalKey() &&
                activePlayer.season == season &&
                activePlayer.episode == episode
            ) {
                _playerSegments.value = fetched
            }
        }
    }

    fun navigateBack(): Boolean {
        if (_playbackLaunch.value != null) {
            cancelPlaybackLaunch()
            return true
        }
        if (_destination.value is AppDestination.WatchPartyLobby) {
            endOrLeaveWatchParty()
            return true
        }
        if (_onboardingUi.value.active) {
            if (!_onboardingUi.value.isFirstLaunch && !_onboardingUi.value.loggedOut) {
                cancelOnboarding()
            }
            return true
        }
        return when (val cur = _destination.value) {
            is AppDestination.WatchPartyLobby -> {
                endOrLeaveWatchParty()
                true
            }
            is AppDestination.Player -> {
                if (_watchPartySession.value != null) {
                    endOrLeaveWatchParty()
                } else {
                    _destination.value = AppDestination.Detail(cur.item)
                }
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
            is AppDestination.Person -> {
                personLoadJob?.cancel()
                val prev = destinationBackStack.removeLastOrNull() ?: AppDestination.Browse
                when (prev) {
                    is AppDestination.Detail -> openDetail(prev.item, pushToBackStack = false)
                    is AppDestination.Person -> openPersonById(prev.personId, prev.name, prev.profileUrl, pushToBackStack = false)
                    else -> {
                        _destination.value = prev
                        browseViewState.triggerFocusRestoreFor(pageKeyForDestination(prev))
                    }
                }
                true
            }
            is AppDestination.Detail -> {
                clearDetachedDetailState()
                val prev = destinationBackStack.removeLastOrNull() ?: AppDestination.Browse
                when (prev) {
                    is AppDestination.Detail -> openDetail(prev.item, pushToBackStack = false)
                    is AppDestination.Person -> openPersonById(prev.personId, prev.name, prev.profileUrl, pushToBackStack = false)
                    else -> {
                        _destination.value = prev
                        browseViewState.triggerFocusRestoreFor(pageKeyForDestination(prev))
                    }
                }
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
                if (_selectedTab.value == NavTab.SETTINGS) {
                    closeSettingsToPreviousTab()
                    true
                } else if (_selectedTab.value != NavTab.HOME) {
                    selectTab(NavTab.HOME)
                    browseViewState.triggerFocusRestoreFor(pageKeyForDestination(AppDestination.Browse))
                    true
                } else {
                    false
                }
            }
        }
    }

    private fun continueWatchingTombstoneKeys(
        canonicalId: String,
        imdbId: String?,
        tmdbId: String?,
        title: String,
    ): List<String> = buildList {
        if (canonicalId.isNotBlank()) add(canonicalId)
        imdbId?.takeIf { it.isNotBlank() }?.let { add(it) }
        tmdbId?.takeIf { it.isNotBlank() }?.let { add("tmdb:$it") }
        val normTitle = title.lowercase().replace(Regex("[^a-z0-9]"), "")
        if (normTitle.length >= 3) add("title:$normTitle")
    }

    private suspend fun recordContinueWatchingDismissal(keys: List<String>) {
        if (keys.isEmpty()) return
        val now = currentTimeMillis()
        val curPrefs = activeProfileState.value.preferences
        val updated = LinkedHashMap(curPrefs.dismissedContinueWatching)
        keys.forEach { updated[it] = now }
        // Keep map bounded to the 200 most recent dismissals
        val trimmed = if (updated.size > 200) {
            updated.entries.sortedByDescending { it.value }.take(200).associate { it.key to it.value }
        } else {
            updated
        }
        store.updateUserPreferences(curPrefs.copy(dismissedContinueWatching = trimmed))
    }

    private suspend fun clearContinueWatchingDismissal(keys: List<String>) {
        if (keys.isEmpty()) return
        val curPrefs = activeProfileState.value.preferences
        if (keys.none { it in curPrefs.dismissedContinueWatching }) return
        val updated = LinkedHashMap(curPrefs.dismissedContinueWatching)
        keys.forEach { updated.remove(it) }
        store.updateUserPreferences(curPrefs.copy(dismissedContinueWatching = updated))
    }

    fun saveWatchProgress(
        item: MediaItem,
        season: Int,
        episode: Int,
        episodeTitle: String,
        positionMs: Long,
        durationMs: Long,
        streamUrl: String,
        isTorBoxStream: Boolean = false,
        expectedRuntimeSec: Int? = null,
    ) {
        // Strict Live Sports isolation: never write progress, cloud backup, or Simkl history for Live Sports
        if (item.isLiveEvent || LocalProfileStore.isLiveSportsCanonicalId(item.canonicalKey())) return
        if (durationMs <= 0L) return

        // Strict TorBox placeholder protection: a rejected short/downloading TorBox clip must NEVER
        // write Continue Watching, trigger 90%-watched completion, or push watched status to Simkl/cloud.
        val activePlayer = _destination.value as? AppDestination.Player
        val effectiveIsTorBox = isTorBoxStream || (
            activePlayer != null && !activePlayer.stream.isLive &&
                (activePlayer.allStreams.firstOrNull { it.url == streamUrl } ?: activePlayer.stream)
                    .let { TorBoxProvider.isTorBoxStream(it) }
            )
        val effectiveExpectedSec = expectedRuntimeSec
            ?: activePlayer?.expectedRuntimeSec
            ?: item.runtimeMinutes?.takeIf { it > 0 }?.times(60)
        if (effectiveIsTorBox && !TorBoxDurationValidator.validate(
                isTorBox = true,
                isLive = false,
                actualDurationSec = durationMs / 1000.0,
                expectedRuntimeSec = effectiveExpectedSec,
            ).valid
        ) {
            return
        }
        val clampedPos = positionMs.coerceIn(0L, durationMs)
        val pct = clampedPos.toFloat() / durationMs.toFloat()
        val reachedThreshold = durationMs >= 30_000L && pct >= 0.90f
        val simklConnected = activeProfileState.value.simkl.connected
        val allItemProgress = store.getAllProgressForItem(item)
        val existing = store.getProgressForItem(item, season, episode)
        val activeRewatchRows = allItemProgress.filter { it.isRewatch && !it.completed }
        val activeRewatchStart = activeRewatchRows.maxOfOrNull { it.rewatchStartedAtMs } ?: 0L
        val activelyRewatchingCompleted = !simklConnected &&
            existing?.completed == true &&
            !reachedThreshold &&
            clampedPos >= LocalProfileStore.MIN_CONTINUE_WATCHING_MS
        val hasSavedRewatch = (existing?.isRewatch == true && !existing.completed) || activeRewatchStart > 0L

        // A repeat movie is a rewatch, with the same minimum resume threshold as a first viewing.
        if (!reachedThreshold && !hasSavedRewatch && clampedPos < LocalProfileStore.MIN_CONTINUE_WATCHING_MS) return

        val repeatMoviePlayback = item.type == MediaType.MOVIE && rewatchMovieSession == playbackSessionSeq
        val inRewatchSession = hasSavedRewatch || activelyRewatchingCompleted || repeatMoviePlayback

        val effectiveRewatchStart = if (inRewatchSession) {
            existing?.rewatchStartedAtMs?.takeIf { it > 0L } ?: activeRewatchStart.takeIf { it > 0L } ?: currentTimeMillis()
        } else {
            0L
        }
        val completed = if (inRewatchSession) {
            reachedThreshold
        } else {
            reachedThreshold || (!simklConnected && existing?.completed == true)
        }
        val previouslyWatched = if (simklConnected) {
            inRewatchSession
        } else {
            (existing?.previouslyWatched == true) || (existing?.completed == true) || inRewatchSession
        }
        val stillRewatchingThisRow = inRewatchSession && !reachedThreshold
        val canonicalKey = existing?.canonicalId ?: activeRewatchRows.firstOrNull()?.canonicalId ?: item.canonicalKey()
        val tombstoneKeys = continueWatchingTombstoneKeys(
            canonicalId = canonicalKey,
            imdbId = item.imdbId ?: existing?.imdbId,
            tmdbId = item.tmdbId ?: existing?.tmdbId,
            title = item.title,
        )
        scope.launch {
            // Resuming meaningful playback clears a prior shelf dismissal.
            if (reachedThreshold || clampedPos >= LocalProfileStore.MIN_CONTINUE_WATCHING_MS) {
                clearContinueWatchingDismissal(tombstoneKeys)
            }

            // If rewatching a TV show and user started a different episode than the queued rewatch seed,
            // retire the stale uncompleted seed row so Continue Watching tracks only the active episode.
            if (inRewatchSession && item.type == MediaType.SERIES && season > 0 && episode > 0) {
                for (row in activeRewatchRows) {
                    if (row.season != season || row.episode != episode) {
                        if (!simklConnected && row.previouslyWatched) {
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

            // Keep the resume row until SIMKL accepts the completion or it is durably queued.
            if (!(simklConnected && reachedThreshold)) {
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
            }

            // When an episode finishes (>= 90%) during an active TV show rewatch, advance the rewatch
            // session cleanly to the next aired regular episode (or complete the rewatch after the finale).
            if (inRewatchSession && reachedThreshold && item.type == MediaType.SERIES && season > 0 && episode > 0) {
                val activeDetail = _detailState.value?.takeIf {
                    it.item.canonicalKey() == item.canonicalKey() && it.seasons.isNotEmpty()
                }
                val nextEp = activeDetail?.let { ShowProgressResolver.nextAiredRegularEpisode(it, EpisodeKey(season, episode)) }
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
            if (!(simklConnected && reachedThreshold && !inRewatchSession)) {
                scheduleCloudBackup()
            }
        }
        if (reachedThreshold) {
            val sessionKey = "${playbackSessionSeq}:${item.canonicalKey()}:S${season}E${episode}"
            val movieRewatch = item.type == MediaType.MOVIE && inRewatchSession
            val watchedAt = currentTimeMillis()
            val profileId = activeProfileState.value.profile.id
            if (autoMarkedWatchedSessions.add(sessionKey)) {
                scope.launch {
                    if (activeProfileState.value.profile.id != profileId) return@launch
                    if (!simklConnected && item.type == MediaType.MOVIE) {
                        recordLocalMovieWatch(item, watchedAt, movieRewatch, profileId)
                    } else if (!simklConnected && item.type == MediaType.SERIES && inRewatchSession && season > 0 && episode > 0) {
                        recordLocalEpisodeRewatch(item, EpisodeKey(season, episode), watchedAt, profileId)
                    } else {
                        autoMarkWatchedAtThreshold(item, season, episode, episodeTitle, isRewatch = inRewatchSession,
                            movieRewatchAt = watchedAt.takeIf { movieRewatch })
                    }
                }
            }
        }
    }

    private suspend fun recordLocalMovieWatch(item: MediaItem, at: Long, rewatch: Boolean, profileId: String) =
        movieHistoryLock.withLock {
            val profile = activeProfileState.value
            if (profile.profile.id != profileId || profile.simkl.connected) return@withLock
            val key = item.watchStatusKey
            val history = profile.preferences.localMovieWatchDates
            val previous = history[key].orEmpty().ifEmpty { if (rewatch) setOf(0L) else emptySet() }
            store.updateUserPreferences(profile.preferences.copy(localMovieWatchDates = history + (key to (previous + at))))
            scheduleCloudBackup()
        }

    fun addMovieRewatch(item: MediaItem, at: Long) {
        if (item.type != MediaType.MOVIE || item.isUnreleased || item.isLiveEvent || at <= 0L || at > currentTimeMillis()) return
        val profile = activeProfileState.value
        scope.launch {
            if (activeProfileState.value.profile.id != profile.profile.id) return@launch
            if (profile.simkl.connected) {
                val result = simklManager.logRewatch(item, at)
                if (activeProfileState.value.profile.id == profile.profile.id) showRewatchResult(result)
            } else {
                recordLocalMovieWatch(item, at, rewatch = true, profileId = profile.profile.id)
                emitToast(if (isUiFrench()) "Revisionnage enregistré" else "Rewatch saved on this device")
            }
        }
    }

    fun addEpisodeRewatch(item: MediaItem, episode: EpisodeKey, at: Long) {
        if (item.type != MediaType.SERIES || episode.season <= 0 || episode.episode <= 0 || at <= 0 || at > currentTimeMillis()) return
        val profile = activeProfileState.value
        scope.launch {
            if (activeProfileState.value.profile.id != profile.profile.id) return@launch
            if (profile.simkl.connected) {
                val result = simklManager.logRewatch(item, at, episode)
                if (activeProfileState.value.profile.id == profile.profile.id) showRewatchResult(result)
            } else {
                recordLocalEpisodeRewatch(item, episode, at, profile.profile.id)
            }
        }
    }

    fun addSeriesRewatch(detail: MediaDetail, at: Long) {
        val item = detail.item
        if (item.type != MediaType.SERIES || item.isUnreleased || at <= 0 || at > currentTimeMillis()) return
        val profile = activeProfileState.value
        val known = combinedWatchedIndex()
        val progress = ShowProgressResolver.resolve(detail, store.getAllProgressForItem(item), known,
            simklConnected = profile.simkl.connected)
        val watched = progress.watchedEpisodeKeys
        val aired = detail.seasons.flatMap { it.episodes }.filter { episode ->
            episode.season > 0 && episode.episode > 0 &&
                !ShowProgressResolver.isEpisodeUnreleased(episode, detail, EpisodeKey(episode.season, episode.episode) in watched)
        }
        val keys = aired.map { EpisodeKey(it.season, it.episode) }.toSet()
        if (keys.isEmpty() || !watched.containsAll(keys)) return
        val now = currentTimeMillis()
        val date = if (now - at < 60_000L) localDateIsoToday() else isoUtcFromEpochMs(at).take(10)
        if (aired.any { ShowProgressResolver.parseIsoDate(it.released).orEmpty() > date }) {
            emitToast(if (isUiFrench()) "Choisissez une date après la sortie de tous les épisodes."
                else "Choose a date when all the episodes had already aired.")
            return
        }
        scope.launch {
            if (activeProfileState.value.profile.id != profile.profile.id) return@launch
            if (profile.simkl.connected) {
                val result = simklManager.logRewatch(item, at, seriesEpisodes = keys)
                if (activeProfileState.value.profile.id != profile.profile.id) return@launch
                if (result.confirmedRewatchId != null && !result.rewatchComplete) {
                    emitToast(if (isUiFrench()) "SIMKL a enregistré un revisionnage partiel."
                        else "SIMKL saved a partial rewatch. The full-series count is unchanged.")
                } else showRewatchResult(result)
            } else {
                movieHistoryLock.withLock {
                    val state = activeProfileState.value
                    if (state.profile.id != profile.profile.id || state.simkl.connected) return@withLock
                    val all = state.preferences.localEpisodeRewatchDates
                    val updated = keys.associate { episode ->
                        val key = item.watchStatusKey + ":S${episode.season}E${episode.episode}"
                        key to (all[key].orEmpty() + at)
                    }
                    store.updateUserPreferences(state.preferences.copy(localEpisodeRewatchDates = all + updated))
                    scheduleCloudBackup()
                }
            }
        }
    }

    private suspend fun recordLocalEpisodeRewatch(item: MediaItem, episode: EpisodeKey, at: Long, profileId: String) =
        movieHistoryLock.withLock {
            val state = activeProfileState.value
            if (state.profile.id != profileId || state.simkl.connected) return@withLock
            val all = state.preferences.localEpisodeRewatchDates
            val key = item.watchStatusKey + ":S${episode.season}E${episode.episode}"
            store.updateUserPreferences(state.preferences.copy(localEpisodeRewatchDates = all + (key to (all[key].orEmpty() + at))))
            scheduleCloudBackup()
        }

    private fun showRewatchResult(result: SimklMarkResult) {
        val fr = isUiFrench()
        val message = when {
            result.confirmedRewatchId != null -> if (fr) "Revisionnage synchronisé" else "Rewatch synced to SIMKL"
            result.status == SimklMarkStatus.QUEUED_OFFLINE -> if (fr) "Revisionnage en attente de synchronisation" else "Rewatch queued for SIMKL"
            result.rewatchTooSoon -> if (fr) "SIMKL exige 48 h entre deux visionnages du même épisode ou film."
                else "SIMKL requires 48 hours between watches of the same episode or movie."
            else -> if (fr) "SIMKL n’a pas confirmé le revisionnage" else result.message.ifBlank { "SIMKL did not confirm the rewatch" }
        }
        emitToast(message)
    }

    fun isItemInActiveRewatch(item: MediaItem, season: Int = 0, episode: Int = 0): Boolean =
        store.getAllProgressForItem(item).any { wp ->
            wp.isRewatch &&
                !wp.completed &&
                (item.type == MediaType.MOVIE || season <= 0 || (wp.season == season && wp.episode == episode))
        }

    /**
     * Starts a fresh Rewatch session for an already-watched movie or TV show without wiping out
     * prior Simkl or local watched history and WITHOUT sending any rewatch/watched call to Simkl.
     * - Movies: resets active playback position to 0:00 and re-adds to Continue Watching with a Rewatch badge.
     * - TV Shows: targets Season 1 Episode 1 (Play S1 E1) and advances episode-by-episode through rewatch.
     * Simkl is notified ONLY when the user actually finishes the movie or each rewatched episode (>= 90%).
     */
    fun startRewatch(item: MediaItem, detail: MediaDetail? = null) {
        if (item.isLiveEvent || item.isUnreleased || LocalProfileStore.isLiveSportsCanonicalId(item.canonicalKey())) return
        val isFr = activeProfileState.value.preferences.uiLanguage.equals("fr", ignoreCase = true)
        val now = currentTimeMillis()
        scope.launch {
            val canonical = item.canonicalKey()
            val allMatching = store.getAllProgressForItem(item)
            val keysToClear = (allMatching.map { it.canonicalId } + canonical).distinct()
            keysToClear.forEach { store.clearRewatch(it) }
            clearContinueWatchingDismissal(
                continueWatchingTombstoneKeys(
                    canonicalId = canonical,
                    imdbId = item.imdbId,
                    tmdbId = item.tmdbId,
                    title = item.title,
                ),
            )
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
            emitToast(
                if (isFr) {
                    "« ${item.title} » ajouté à En cours de lecture (Revoir)"
                } else {
                    "Added \"${item.title}\" to Continue Watching (Rewatch)"
                },
                variant = AlertToastVariant.SUCCESS,
            )
        }
    }

    private suspend fun autoMarkWatchedAtThreshold(
        item: MediaItem,
        season: Int,
        episode: Int,
        episodeTitle: String,
        isRewatch: Boolean = false,
        movieRewatchAt: Long? = null,
    ) {
        if (item.isLiveEvent || LocalProfileStore.isLiveSportsCanonicalId(item.canonicalKey())) return
        val simkl = activeProfileState.value.simkl
        if (!simkl.connected) return
        val pid = activeProfileState.value.profile.id
        if (movieRewatchAt != null) {
            val result = simklManager.logRewatch(item, movieRewatchAt)
            if (pid == activeProfileState.value.profile.id) {
                store.getProgressForItem(item, season, episode)?.let { store.removeProgress(it.canonicalId, season, episode) }
                showRewatchResult(result)
            }
            return
        }
        if (isRewatch && item.type == MediaType.SERIES && season > 0 && episode > 0) {
            val result = simklManager.logRewatch(item, currentTimeMillis(), EpisodeKey(season, episode))
            if (pid == activeProfileState.value.profile.id) {
                if (result.status in setOf(SimklMarkStatus.OK, SimklMarkStatus.QUEUED_OFFLINE)) {
                    val previous = store.getProgressForItem(item, season, episode)
                    if (previous != null) store.removeProgress(previous.canonicalId, season, episode)
                }
                showRewatchResult(result)
            }
            return
        }
        val candidate = simklManager.resolveForPrompt(item, season, episode, episodeTitle, isRewatch = isRewatch)
        if (pid != activeProfileState.value.profile.id) return
        val recorded = if (candidate != null) {
            simklManager.markWatched(candidate).status in setOf(SimklMarkStatus.OK, SimklMarkStatus.QUEUED_OFFLINE)
        } else {
            val index = combinedWatchedIndex()
            if (item.type == MediaType.SERIES) index.isEpisodeWatched(item, season, episode) else index.isWatched(item)
        }
        if (recorded && pid == activeProfileState.value.profile.id) {
            val previous = store.getProgressForItem(item, season, episode)
            if (previous != null) store.removeProgress(previous.canonicalId, season, episode)
        }
    }

    fun combinedWatchedIndex(): WatchedIndex {
        // When Simkl is connected, Simkl is the single source of truth for watched status.
        // Never union-merge stale local/Andromeda watched flags so manual unchecks in Simkl are honored.
        val state = activeProfileState.value
        val progress = if (state.simkl.connected) {
            simklManager.pendingHistory.forProfile(state.profile.id, state.simkl.username).filter { !it.remove && it.candidate.explicitRewatchAtMs == null }.map { it.progress() }
        } else state.progress.filterNot { LocalProfileStore.isLiveSportsProgress(it) }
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
        val localCompletedWholeShows = progress
            .filter { (it.completed || it.previouslyWatched) && it.mediaType == MediaType.SERIES && (it.season <= 0 || it.episode <= 0) }
            .map { wp ->
                WatchedTitleRecord(
                    type = MediaType.SERIES,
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
        val local = WatchedIndex.fromRecords(localCompletedMovies + localCompletedWholeShows, localShowHistories)
        return if (state.simkl.connected) {
            simklManager.pendingHistory.forProfile(state.profile.id, state.simkl.username)
                .filter { it.remove }.fold(simklCompletedIndex.value + local) { index, row ->
                    index.withoutEpisode(row.item(), row.candidate.season, row.candidate.episode)
                }
        } else local
    }

    fun getContinueWatching(): List<WatchProgress> = store.getContinueWatching()
    fun getLocalNextEpisodeSeeds(): List<WatchProgress> =
        store.getContinueWatching(includeCompletedSeries = true).filter { it.completed }

    suspend fun resolveLocalNextEpisodes(
        seeds: List<WatchProgress>,
        resumeRows: List<WatchProgress>,
        profile: ProfileDataState,
        cacheOnly: Boolean = false,
    ): List<WatchProgress> = coroutineScope {
        val metadataRequests = Semaphore(3)
        seeds.map { seed ->
            async {
                val show = MediaItem(
                    id = seed.canonicalId,
                    sourceId = seed.sourceId.ifBlank { LocalProfileStore.BUILTIN_TMDB_SOURCE_ID },
                    type = MediaType.SERIES,
                    title = seed.title,
                    posterUrl = seed.posterUrl,
                    backdropUrl = seed.backdropUrl,
                    imdbId = seed.imdbId ?: seed.canonicalId.takeIf { it.startsWith("tt") },
                    tmdbId = seed.tmdbId ?: seed.canonicalId.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:"),
                )
                if (resumeRows.any { ShowProgressResolver.matchesProgress(it, show) }) return@async null
                val language = profile.preferences.tmdbLanguageTag()
                val key = "${show.type}:${show.canonicalKey()}:$language"
                val detail = metadataRequests.withPermit {
                    detailCache[key]?.takeIf {
                        it.value.seasons.isNotEmpty() && currentTimeMillis() - it.cachedAtMs < DETAIL_CACHE_TTL_MS
                    }?.value ?: if (cacheOnly) return@withPermit null else try {
                        sourceManager.loadDetail(profile.sources, show, language).also { loaded ->
                            ensureActive()
                            if (loaded.seasons.isNotEmpty()) {
                                putBounded(detailCache, key, TimedCacheEntry(loaded, currentTimeMillis()), MAX_DETAIL_CACHE_ENTRIES)
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        return@async null
                    }
                } ?: return@async null
                val lastWatched = profile.progress.asSequence()
                    .filter { (it.completed || it.previouslyWatched) && it.season > 0 && it.episode > 0 }
                    .filter { ShowProgressResolver.matchesProgress(it, show) }
                    .map { EpisodeKey(it.season, it.episode) }
                    .maxOrNull() ?: EpisodeKey(seed.season, seed.episode)
                val next = ShowProgressResolver.nextAiredRegularEpisode(detail, lastWatched) ?: return@async null
                // This is a Home card, not a progress record. Playback will save real progress.
                seed.copy(
                    season = next.season,
                    episode = next.episode,
                    episodeTitle = next.title,
                    positionMs = 0L,
                    durationMs = 0L,
                    completed = false,
                    isRewatch = false,
                    rewatchStartedAtMs = 0L,
                    previouslyWatched = false,
                    streamUrlHint = "",
                )
            }
        }.awaitAll().filterNotNull().distinctBy { it.imdbId ?: it.tmdbId?.let { id -> "tmdb:$id" } ?: it.canonicalId }
    }

    fun getProgressFor(canonicalId: String, season: Int = 0, episode: Int = 0): WatchProgress? =
        store.getProgressFor(canonicalId, season, episode)
    fun getProgressForItem(item: MediaItem, season: Int = 0, episode: Int = 0): WatchProgress? =
        store.getProgressForItem(item, season, episode)

    fun removeLocalFromCurrentlyWatching(wp: WatchProgress) {
        scope.launch {
            val normTitle = SimklClient.normalizeTitle(wp.title)
            val allMatching = activeProfileState.value.progress.filter { p ->
                p.canonicalId == wp.canonicalId ||
                    (!wp.imdbId.isNullOrBlank() && (p.imdbId == wp.imdbId || p.canonicalId == wp.imdbId)) ||
                    (!wp.tmdbId.isNullOrBlank() && (p.tmdbId == wp.tmdbId || p.canonicalId == "tmdb:${wp.tmdbId}")) ||
                    (normTitle.length >= 3 && SimklClient.normalizeTitle(p.title) == normTitle)
            }
            if (wp.isRewatch) {
                store.clearRewatch(wp.canonicalId)
            } else if (wp.mediaType == MediaType.SERIES && !activeProfileState.value.simkl.connected) {
                allMatching.filterNot { it.completed }.forEach { row ->
                    store.removeProgress(row.canonicalId, row.season, row.episode)
                }
            } else {
                allMatching.map { it.canonicalId }.distinct().forEach { cid ->
                    store.removeProgress(cid)
                }
                store.removeProgress(wp.canonicalId)
            }
            recordContinueWatchingDismissal(
                continueWatchingTombstoneKeys(wp.canonicalId, wp.imdbId, wp.tmdbId, wp.title),
            )
            // If Simkl is connected and also lists this show in Currently Watching, dismiss it there too
            // so it cannot immediately reappear from Simkl re-hydration.
            if (activeProfileState.value.simkl.connected) {
                val matchingSimkl = simklWatchingShows.value.firstOrNull { show ->
                    (!show.imdbId.isNullOrBlank() && (show.imdbId == wp.imdbId || show.imdbId == wp.canonicalId)) ||
                        (!show.tmdbId.isNullOrBlank() && (show.tmdbId == wp.tmdbId || "tmdb:${show.tmdbId}" == wp.canonicalId)) ||
                        (normTitle.length >= 3 && show.normalizedTitle == normTitle)
                }
                if (matchingSimkl != null) {
                    simklManager.removeFromCurrentlyWatching(matchingSimkl)
                }
            }
            scheduleCloudBackup()
            _statusBanner.value = if (isUiFrench()) {
                "« ${wp.title} » retiré de Reprendre la lecture"
            } else {
                "Removed \"${wp.title}\" from Continue Watching"
            }
        }
    }

    fun removeSimklFromCurrentlyWatching(show: SimklWatchingShow) {
        scope.launch {
            val matchingLocal = activeProfileState.value.progress.filter { wp ->
                (!show.imdbId.isNullOrBlank() && (wp.imdbId == show.imdbId || wp.canonicalId == show.imdbId)) ||
                    wp.canonicalId == "simkl_${show.simklId}" ||
                    (!show.tmdbId.isNullOrBlank() && (wp.tmdbId == show.tmdbId || wp.canonicalId == "tmdb:${show.tmdbId}")) ||
                    (show.normalizedTitle.length >= 3 && SimklClient.normalizeTitle(wp.title) == show.normalizedTitle)
            }
            matchingLocal.map { it.canonicalId }.distinct().forEach { cid -> store.removeProgress(cid) }
            recordContinueWatchingDismissal(
                continueWatchingTombstoneKeys(
                    canonicalId = show.toMediaItem().canonicalKey(),
                    imdbId = show.imdbId,
                    tmdbId = show.tmdbId,
                    title = show.title,
                ) + listOf("simkl_${show.simklId}"),
            )
            val synced = simklManager.removeFromCurrentlyWatching(show)
            scheduleCloudBackup()
            val fr = isUiFrench()
            _statusBanner.value = if (synced) {
                if (fr) "« ${show.title} » retiré de Reprendre la lecture" else "Removed \"${show.title}\" from Continue Watching"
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
            resetProfileSync()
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
            resetProfileSync()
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
            resetProfileSync()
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
            resetProfileSync()
            refreshHome()
        }
    }

    fun deleteProfile(profileId: String) {
        scope.launch {
            val wasActive = activeProfileState.value.profile.id == profileId
            store.deleteProfile(profileId)
            if (wasActive) {
                resetProfileSync()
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
            requestErrorMessage = "",
            codeRequestCompleted = false,
        )
    }

    fun submitCodeRequest(
        realName: String,
        mode: OnboardingMode,
        note: String,
        serverUrlOverride: String = "",
    ) {
        if (_onboardingUi.value.requestSubmitting) return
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
            codeRequestCompleted = false,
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
                codeRequestCompleted = true,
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
        serverUrlOverride: String = "",
    ) {
        if (_onboardingUi.value.verifying) return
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
            val res = cloudClient.redeemOneTimeCode(
                rawBaseUrl = effectiveBaseUrl,
                code = cleanCode,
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
            resetProfileSync()
            if (res.simklSecrets.hasAny) {
                simklManager.importSecretsForProfile(profile.id, res.simklSecrets)
            }

            refreshHome()

            val isReturning = res.isReturningUser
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
                resetProfileSync()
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
                announcements = res.announcements,
                hiddenTitles = res.hiddenTitles,
                feedbackUnreadCount = res.feedbackUnreadCount,
                feedbackOpenCount = res.feedbackOpenCount,
                errorMessage = "",
            )
            HiddenCatalogRegistry.updateDynamicRules(res.hiddenTitles)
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
        if (activeProfileState.value.profile.id != pid) return false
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
                if (appWindowActive && !isActivePlaybackDestination()) {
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

    private fun isSolvedFeedbackStatus(status: String): Boolean =
        status.trim().lowercase().let { it == "resolved" || it == "solved" || it == "résolu" || it == "resolu" }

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
            val normalizedFilter = statusFilter.trim().lowercase()
            val filteredReports = when (normalizedFilter) {
                "all", "" -> res.reports.filterNot { isSolvedFeedbackStatus(it.status) }
                "resolved", "solved" -> res.reports.filter { isSolvedFeedbackStatus(it.status) }
                else -> res.reports.filter { it.status.trim().lowercase() == normalizedFilter }
            }
            val cur = _adminUi.value
            val nextActiveCount = when {
                res.activeCount >= 0 -> res.activeCount
                (normalizedFilter == "all" || normalizedFilter.isEmpty()) && !unreadOnly -> filteredReports.size
                else -> cur.feedbackActiveCount
            }
            val nextResolvedCount = when {
                res.resolvedCount >= 0 -> res.resolvedCount
                normalizedFilter == "resolved" || normalizedFilter == "solved" -> filteredReports.size
                (normalizedFilter == "all" || normalizedFilter.isEmpty()) && !unreadOnly -> res.reports.count { isSolvedFeedbackStatus(it.status) }
                else -> cur.feedbackResolvedCount
            }
            _adminUi.value = cur.copy(
                feedbackLoading = false,
                feedbackReports = filteredReports,
                feedbackUnreadCount = res.unreadCount,
                feedbackOpenCount = res.openCount,
                feedbackActiveCount = nextActiveCount,
                feedbackResolvedCount = nextResolvedCount,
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
            val previous = cur.feedbackReports.firstOrNull { it.id == updated.id }
            val normalizedFilter = cur.feedbackFilterStatus.trim().lowercase()
            val nextList = cur.feedbackReports
                .map { if (it.id == updated.id) updated else it }
                .filter { r ->
                    val unreadOk = !cur.feedbackUnreadOnly || !r.isRead
                    val statusOk = when (normalizedFilter) {
                        "all", "" -> !isSolvedFeedbackStatus(r.status)
                        "resolved", "solved" -> isSolvedFeedbackStatus(r.status)
                        else -> r.status.trim().lowercase() == normalizedFilter
                    }
                    unreadOk && statusOk
                }
            val wasSolved = previous != null && isSolvedFeedbackStatus(previous.status)
            val nowSolved = isSolvedFeedbackStatus(updated.status)
            val nextActiveCount = when {
                res.activeCount >= 0 -> res.activeCount
                previous != null && !wasSolved && nowSolved -> (cur.feedbackActiveCount - 1).coerceAtLeast(0)
                previous != null && wasSolved && !nowSolved -> cur.feedbackActiveCount + 1
                else -> cur.feedbackActiveCount
            }
            val nextResolvedCount = when {
                res.resolvedCount >= 0 -> res.resolvedCount
                previous != null && !wasSolved && nowSolved -> cur.feedbackResolvedCount + 1
                previous != null && wasSolved && !nowSolved -> (cur.feedbackResolvedCount - 1).coerceAtLeast(0)
                else -> cur.feedbackResolvedCount
            }
            _adminUi.value = cur.copy(
                feedbackReports = nextList,
                feedbackUnreadCount = res.unreadCount,
                feedbackOpenCount = res.openCount,
                feedbackActiveCount = nextActiveCount,
                feedbackResolvedCount = nextResolvedCount,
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
            val deletedReport = cur.feedbackReports.firstOrNull { it.id == reportId }
            val deletedSolved = deletedReport != null && isSolvedFeedbackStatus(deletedReport.status)
            val nextActiveCount = when {
                res.activeCount >= 0 -> res.activeCount
                deletedReport != null && !deletedSolved -> (cur.feedbackActiveCount - 1).coerceAtLeast(0)
                else -> cur.feedbackActiveCount
            }
            val nextResolvedCount = when {
                res.resolvedCount >= 0 -> res.resolvedCount
                deletedReport != null && deletedSolved -> (cur.feedbackResolvedCount - 1).coerceAtLeast(0)
                else -> cur.feedbackResolvedCount
            }
            _adminUi.value = cur.copy(
                feedbackReports = cur.feedbackReports.filterNot { it.id == reportId },
                feedbackUnreadCount = res.unreadCount,
                feedbackOpenCount = res.openCount,
                feedbackActiveCount = nextActiveCount,
                feedbackResolvedCount = nextResolvedCount,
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
        private const val MAX_DISCOVER_CACHE_ENTRIES = 12
        private const val MAX_DETAIL_CACHE_ENTRIES = 12
        private const val MAX_EPISODE_RATINGS_CACHE_ENTRIES = 8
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

    fun setAccentColorHex(hex: String) {
        val normalized = dev.couchplay.shared.ui.theme.normalizeAccentHex(hex) ?: return
        val cur = activeProfileState.value.preferences
        if (cur.accentColorHex.equals(normalized, ignoreCase = true)) return
        scope.launch {
            store.updateUserPreferences(
                cur.copy(
                    accentColorHex = normalized,
                    updatedAtMs = currentTimeMillis(),
                ),
            )
            scheduleCloudBackup()
        }
    }

    fun saveCustomAccentSwatch(slotIndex: Int, name: String, hex: String) {
        if (slotIndex !in 0..11) return
        val normalized = dev.couchplay.shared.ui.theme.normalizeAccentHex(hex) ?: return
        val cleanName = name.trim().take(22).ifBlank { normalized }
        val cur = activeProfileState.value.preferences
        val nextOverrides = (cur.customAccentSwatches.filterNot { it.slotIndex == slotIndex } +
            dev.couchplay.shared.model.SavedAccentSwatchOverride(
                slotIndex = slotIndex,
                name = cleanName,
                hex = normalized,
            )).sortedBy { it.slotIndex }
        scope.launch {
            store.updateUserPreferences(
                cur.copy(
                    accentColorHex = normalized,
                    customAccentSwatches = nextOverrides,
                    updatedAtMs = currentTimeMillis(),
                ),
            )
            scheduleCloudBackup()
        }
    }

    fun revertCustomAccentSwatch(slotIndex: Int) {
        val cur = activeProfileState.value.preferences
        val nextOverrides = cur.customAccentSwatches.filterNot { it.slotIndex == slotIndex }
        if (nextOverrides.size == cur.customAccentSwatches.size) return
        scope.launch {
            store.updateUserPreferences(
                cur.copy(
                    customAccentSwatches = nextOverrides,
                    updatedAtMs = currentTimeMillis(),
                ),
            )
            scheduleCloudBackup()
        }
    }

    fun revertAllCustomAccentSwatches() {
        val cur = activeProfileState.value.preferences
        if (cur.customAccentSwatches.isEmpty()) return
        scope.launch {
            store.updateUserPreferences(
                cur.copy(
                    customAccentSwatches = emptyList(),
                    updatedAtMs = currentTimeMillis(),
                ),
            )
            scheduleCloudBackup()
        }
    }

    fun changeMyUsername(
        newUsername: String,
        onResult: (dev.couchplay.shared.data.cloud.UpdateUsernameResult) -> Unit,
    ) {
        val trimmed = newUsername.trim()
        val isFr = activeProfileState.value.preferences.uiLanguage.equals("fr", ignoreCase = true)
        val regex = Regex("^[A-Za-z0-9_.]{3,24}$")
        if (!regex.matches(trimmed)) {
            onResult(
                dev.couchplay.shared.data.cloud.UpdateUsernameResult(
                    success = false,
                    error = if (isFr) {
                        "3 à 24 caractères (lettres, chiffres, _ ou . uniquement)."
                    } else {
                        "3–24 characters (letters, numbers, underscore, or dot only)."
                    },
                ),
            )
            return
        }
        val profile = activeProfileState.value.profile
        val base = cloudBaseUrl.value
        val token = resolveCloudTokenForProfile(profile.id)
        scope.launch {
            if (base.isNotBlank() && token.isNotBlank()) {
                val res = cloudClient.updateMyUsername(base, token, trimmed)
                if (res.success) {
                    store.updateProfileIdentity(
                        profileId = profile.id,
                        name = res.username.ifBlank { trimmed },
                        usernameChangedAt = res.usernameChangedAt ?: currentTimeMillis(),
                    )
                    _statusBanner.value = if (isFr) "Nom d'utilisateur mis à jour" else "Username updated"
                }
                onResult(res)
            } else {
                // Local/offline profile fallback with local 14-day cooldown check for non-admin
                val now = currentTimeMillis()
                val cooldownMs = 14L * 24L * 60L * 60L * 1000L
                val lastChanged = profile.usernameChangedAt
                if (!profile.isAdmin && !profile.isOwner && lastChanged != null && now - lastChanged < cooldownMs) {
                    val nextAt = lastChanged + cooldownMs
                    val days = (((nextAt - now) + 86_399_999L) / 86_400_000L).toInt().coerceAtLeast(1)
                    onResult(
                        dev.couchplay.shared.data.cloud.UpdateUsernameResult(
                            success = false,
                            nextAllowedAt = nextAt,
                            remainingDays = days,
                            cooldownActive = true,
                            error = if (isFr) {
                                "Vous pourrez changer votre nom dans $days jour(s)."
                            } else {
                                "You can change your username again in $days day(s)."
                            },
                        ),
                    )
                    return@launch
                }
                store.updateProfileIdentity(
                    profileId = profile.id,
                    name = trimmed,
                    usernameChangedAt = now,
                )
                _statusBanner.value = if (isFr) "Nom d'utilisateur mis à jour" else "Username updated"
                onResult(
                    dev.couchplay.shared.data.cloud.UpdateUsernameResult(
                        success = true,
                        username = trimmed,
                        usernameChangedAt = now,
                        nextAllowedAt = if (profile.isAdmin || profile.isOwner) null else now + cooldownMs,
                    ),
                )
            }
        }
    }

    fun adminRenameUser(userId: String, newUsername: String) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        _adminUi.value = _adminUi.value.copy(loading = true, errorMessage = "", statusMessage = "")
        scope.launch {
            val res = cloudClient.adminRenameUser(baseUrl, adminToken, userId, newUsername)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(loading = false, errorMessage = res.error)
                return@launch
            }
            val updated = res.user
            _adminUi.value = _adminUi.value.copy(
                loading = false,
                users = if (updated != null) {
                    _adminUi.value.users.map { if (it.id == updated.id) updated else it }
                } else {
                    _adminUi.value.users
                },
                statusMessage = "Renamed user to ${updated?.username ?: newUsername.trim()}",
                errorMessage = "",
            )
        }
    }

    fun adminSetUserCanHostWatchParty(userId: String, canHost: Boolean) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        // Optimistic UI update so the switch feels instant
        _adminUi.value = _adminUi.value.copy(
            users = _adminUi.value.users.map { u ->
                if (u.id == userId) u.copy(canHostWatchParty = canHost) else u
            },
            errorMessage = "",
        )
        scope.launch {
            val res = cloudClient.adminUpdateUserPermissions(baseUrl, adminToken, userId, canHost)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(
                    users = _adminUi.value.users.map { u ->
                        if (u.id == userId) u.copy(canHostWatchParty = !canHost) else u
                    },
                    errorMessage = res.error,
                )
                return@launch
            }
            val updated = res.user
            if (updated != null) {
                _adminUi.value = _adminUi.value.copy(
                    users = _adminUi.value.users.map { if (it.id == updated.id) updated else it },
                )
            }
        }
    }

    fun adminSendAnnouncement(title: String, message: String) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        _adminUi.value = _adminUi.value.copy(announcementsLoading = true, errorMessage = "", statusMessage = "")
        scope.launch {
            val res = cloudClient.adminCreateAnnouncement(baseUrl, adminToken, title, message)
            if (!res.success || res.announcement == null) {
                _adminUi.value = _adminUi.value.copy(
                    announcementsLoading = false,
                    errorMessage = res.error.ifBlank { "Failed to send announcement." },
                )
                return@launch
            }
            _adminUi.value = _adminUi.value.copy(
                announcementsLoading = false,
                announcements = listOf(res.announcement) + _adminUi.value.announcements,
                statusMessage = "Announcement sent to all users.",
                errorMessage = "",
            )
            refreshAppNotifications()
        }
    }

    fun adminDeleteAnnouncement(announcementId: String) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        scope.launch {
            val res = cloudClient.adminDeleteAnnouncement(baseUrl, adminToken, announcementId)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(errorMessage = res.error)
                return@launch
            }
            _adminUi.value = _adminUi.value.copy(
                announcements = _adminUi.value.announcements.filterNot { it.id == announcementId },
            )
            refreshAppNotifications()
        }
    }

    fun refreshHiddenCatalogTitles() {
        val baseUrl = store.cloudBaseUrl.value
        if (baseUrl.isBlank()) return
        scope.launch {
            val rules = runCatching { cloudClient.fetchHiddenCatalogTitles(baseUrl) }.getOrDefault(emptyList())
            if (rules.isNotEmpty()) {
                HiddenCatalogRegistry.updateDynamicRules(rules)
            }
        }
    }

    fun adminAddHiddenTitle(titleInput: String, idInput: String) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        val cleanTitle = titleInput.trim()
        val cleanId = idInput.trim()
        val imdbId = if (cleanId.startsWith("tt", ignoreCase = true)) cleanId.lowercase() else ""
        val tmdbId = if (imdbId.isEmpty()) cleanId.removePrefix("tmdb:").filter { it.isDigit() } else ""
        if (cleanTitle.isEmpty() && tmdbId.isEmpty() && imdbId.isEmpty()) return

        _adminUi.value = _adminUi.value.copy(hiddenTitlesLoading = true, errorMessage = "", statusMessage = "")
        scope.launch {
            val (ok, payload) = cloudClient.adminCreateHiddenCatalogTitle(
                rawBaseUrl = baseUrl,
                adminToken = adminToken,
                title = cleanTitle,
                tmdbId = tmdbId,
                imdbId = imdbId,
            )
            val (rule, err) = payload
            if (!ok || rule == null) {
                _adminUi.value = _adminUi.value.copy(
                    hiddenTitlesLoading = false,
                    errorMessage = err.ifBlank { "Failed to hide title." },
                )
                return@launch
            }
            val updated = listOf(rule) + _adminUi.value.hiddenTitles.filterNot { it.id == rule.id }
            HiddenCatalogRegistry.updateDynamicRules(updated)
            _adminUi.value = _adminUi.value.copy(
                hiddenTitlesLoading = false,
                hiddenTitles = updated,
                statusMessage = if (isUiFrench()) "Titre masqué pour tous les utilisateurs." else "Title hidden across all users.",
                errorMessage = "",
            )
        }
    }

    fun adminDeleteHiddenTitle(ruleId: String) {
        if (!isCurrentProfileAdminCapable()) return
        val baseUrl = store.cloudBaseUrl.value
        val adminToken = secretStore.getSecret(KEY_ADMIN_TOKEN)
        scope.launch {
            val res = cloudClient.adminDeleteHiddenCatalogTitle(baseUrl, adminToken, ruleId)
            if (!res.success) {
                _adminUi.value = _adminUi.value.copy(errorMessage = res.error)
                return@launch
            }
            val updated = _adminUi.value.hiddenTitles.filterNot { it.id == ruleId }
            HiddenCatalogRegistry.updateDynamicRules(updated)
            _adminUi.value = _adminUi.value.copy(hiddenTitles = updated)
        }
    }

    fun updatePlayerSettings(settings: PlayerSettings) {
        scope.launch {
            store.updatePlayerSettings(settings)
            scheduleCloudBackup()
        }
    }

    /**
     * Ensures Pause X-Ray cast members are populated on the active Player destination
     * even when playback started directly from Home / Continue Watching without visiting DetailScreen.
     */
    private fun ensureCastMembersForActivePlayer(item: MediaItem, detail: MediaDetail?) {
        if (item.isLiveEvent) return
        if (!detail?.castMembers.isNullOrEmpty()) return
        val targetKey = item.canonicalKey()
        val prefs = activeProfileState.value.preferences
        scope.launch {
            val extras = runCatching {
                tmdbCatalog.loadDetailExtras(item, cloudBaseUrl.value, prefs)
            }.getOrNull() ?: return@launch
            if (extras.castMembers.isEmpty()) return@launch
            val cur = _destination.value as? AppDestination.Player ?: return@launch
            if (cur.item.canonicalKey() != targetKey) return@launch
            val baseDetail = cur.detail ?: MediaDetail(item = cur.item)
            _destination.value = cur.copy(
                detail = baseDetail.copy(
                    castMembers = extras.castMembers,
                    collection = extras.collection ?: baseDetail.collection,
                    similarItems = extras.similarItems.ifEmpty { baseDetail.similarItems },
                ),
            )
        }
    }

    private fun normalizeRememberedLang(raw: String?, fallbackLabel: String? = null): String? {
        val candidate = listOfNotNull(raw, fallbackLabel)
            .map { it.trim().lowercase() }
            .firstOrNull { it.isNotBlank() }
            ?: return null
        return when {
            candidate == "fr" || candidate.startsWith("fr-") || candidate.startsWith("fr_") ||
                candidate == "fre" || candidate == "fra" ||
                candidate.contains("french") || candidate.contains("français") || candidate.contains("francais") ||
                candidate.contains("vf") || candidate.contains("vff") || candidate.contains("vfq") -> "fr"
            candidate == "en" || candidate.startsWith("en-") || candidate.startsWith("en_") ||
                candidate == "eng" || candidate.contains("english") || candidate.contains("anglais") ||
                candidate.contains("vo") -> "en"
            else -> raw?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        }
    }

    /**
     * Returns effective PlayerSettings for a title: starts from global default audio & subtitle
     * language, then applies any saved per-title Audio/Subtitle override (shared across all episodes of a show).
     */
    fun effectivePlayerSettingsFor(item: MediaItem): PlayerSettings {
        val base = activeProfileState.value.playerSettings
        if (item.isLiveEvent) return base.copy(preferredSubLang = "explicit_off")
        val key = item.tmdbId?.takeIf { it.isNotBlank() }?.let { "tmdb:$it" } ?: item.canonicalKey()
        val mem = base.showTrackMemory[key]
        return base.copy(
            preferredAudioLang = mem?.audioLang?.takeIf { it.isNotBlank() } ?: base.preferredAudioLang,
            // Auto-select Forced subtitles by default when no per-show preference exists.
            // Respect explicit manual Off ("explicit_off") and carry over explicit language choices.
            preferredSubLang = when {
                mem == null -> "off"
                mem.subtitlesOff -> "explicit_off"
                !mem.subtitleLang.isNullOrBlank() -> mem.subtitleLang
                else -> "off"
            },
        )
    }

    fun rememberShowAudioPreference(item: MediaItem, audioLang: String?, labelHint: String? = null) {
        if (item.isLiveEvent) return
        val cleanLang = normalizeRememberedLang(audioLang, labelHint) ?: return
        val key = item.tmdbId?.takeIf { it.isNotBlank() }?.let { "tmdb:$it" } ?: item.canonicalKey()
        val cur = activeProfileState.value.playerSettings
        val existing = cur.showTrackMemory[key] ?: ShowTrackPreference()
        val updated = existing.copy(audioLang = cleanLang, audioLabelHint = labelHint?.trim())
        if (updated == existing) return
        val nextMap = LinkedHashMap(cur.showTrackMemory).apply {
            put(key, updated)
            while (size > 80) {
                keys.firstOrNull()?.let { remove(it) }
            }
        }
        updatePlayerSettings(cur.copy(showTrackMemory = nextMap))
    }

    fun rememberShowSubtitlePreference(item: MediaItem, subtitleLang: String?, subtitlesOff: Boolean) {
        if (item.isLiveEvent) return
        val key = item.tmdbId?.takeIf { it.isNotBlank() }?.let { "tmdb:$it" } ?: item.canonicalKey()
        val cur = activeProfileState.value.playerSettings
        val existing = cur.showTrackMemory[key] ?: ShowTrackPreference()
        val cleanLang = if (subtitlesOff) null else normalizeRememberedLang(subtitleLang)
        val updated = existing.copy(
            subtitleLang = cleanLang,
            subtitlesOff = subtitlesOff,
        )
        if (updated == existing) return
        val nextMap = LinkedHashMap(cur.showTrackMemory).apply {
            put(key, updated)
            while (size > 80) {
                keys.firstOrNull()?.let { remove(it) }
            }
        }
        updatePlayerSettings(cur.copy(showTrackMemory = nextMap))
    }

    fun rememberShowStreamPreference(item: MediaItem, stream: StreamSource) {
        if (item.isLiveEvent || stream.isLive) return
        val key = item.tmdbId?.takeIf { it.isNotBlank() }?.let { "tmdb:$it" } ?: item.canonicalKey()
        val cur = activeProfileState.value.playerSettings
        val existing = cur.showTrackMemory[key] ?: ShowTrackPreference()
        val normQ = StreamMetadataParser.normalizeQuality(stream.qualityTag).ifBlank { null }
        val updated = existing.copy(
            preferredStreamId = stream.id.takeIf { it.isNotBlank() } ?: existing.preferredStreamId,
            preferredServerGroupKey = stream.serverGroupKey.takeIf { it.isNotBlank() } ?: existing.preferredServerGroupKey,
            preferredQuality = normQ ?: existing.preferredQuality,
        )
        if (updated == existing) return
        val nextMap = LinkedHashMap(cur.showTrackMemory).apply {
            put(key, updated)
            while (size > 80) {
                keys.firstOrNull()?.let { remove(it) }
            }
        }
        updatePlayerSettings(cur.copy(showTrackMemory = nextMap))
    }

    /**
     * Re-queries external subtitle addons for the currently playing movie/episode and merges any
     * newly discovered EN/FR subtitle tracks live into the active Player destination.
     */
    fun searchExternalSubtitlesForActivePlayer() {
        val playerDest = _destination.value as? AppDestination.Player ?: return
        if (playerDest.stream.isLive || playerDest.item.isLiveEvent || _searchingExternalSubs.value) return
        scope.launch {
            _searchingExternalSubs.value = true
            try {
                val sources = activeProfileState.value.sources
                val fetched = runCatching {
                    sourceManager.loadExternalSubtitles(sources, playerDest.item, playerDest.season, playerDest.episode)
                }.getOrDefault(emptyList())
                val merged = SubtitleLanguageFilter.filterAndSortExternalSubtitles(
                    playerDest.externalSubtitles + fetched,
                )
                val currentDest = _destination.value as? AppDestination.Player
                if (currentDest != null && currentDest.item.canonicalKey() == playerDest.item.canonicalKey()) {
                    _destination.value = currentDest.copy(externalSubtitles = merged)
                }
                val addedCount = (merged.size - playerDest.externalSubtitles.size).coerceAtLeast(0)
                _statusBanner.value = if (addedCount > 0) {
                    if (isUiFrench()) "$addedCount sous-titre(s) externe(s) trouvé(s)" else "Found $addedCount external subtitle(s)"
                } else if (merged.isEmpty()) {
                    if (isUiFrench()) "Aucun sous-titre externe trouvé" else "No external subtitles found"
                } else {
                    if (isUiFrench()) "${merged.size} sous-titre(s) externe(s) disponible(s)" else "${merged.size} external subtitle(s) available"
                }
            } finally {
                _searchingExternalSubs.value = false
            }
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
            val user = TorBoxProvider.verifyApiKey(cleanKey, relayConfig = currentIpRelayConfig())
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
            val todayIso = dev.couchplay.shared.platform.localDateIsoToday()
            val releasedAlertCount = filterReleasedSimklAlerts(simklReleaseNotifications.value, todayIso).size
            _statusBanner.value = if (isUiFrench()) {
                "Simkl synchronisé ($count en cours · $releasedAlertCount alertes de sorties)"
            } else {
                "Synced Simkl ($count watching · $releasedAlertCount release alerts)"
            }
        }
    }

    fun updateNotificationPreferences(newPrefs: NotificationPreferences) {
        val cur = activeProfileState.value.preferences
        updateUserPreferences(
            cur.copy(
                notificationPreferences = newPrefs,
                updatedAtMs = currentTimeMillis(),
            ),
        )
        refreshAppNotifications(force = true)
    }

    fun canCurrentProfileHostWatchParty(): Boolean {
        val p = activeProfileState.value.profile
        return p.isAdmin || p.isOwner || p.canHostWatchParty
    }

    fun startWatchParty(
        item: MediaItem,
        detail: MediaDetail? = null,
        season: Int = 0,
        episode: Int = 0,
        episodeTitle: String = "",
        allowGuestControls: Boolean = false,
        allowAccountMembers: Boolean = false,
        onResult: (dev.couchplay.shared.data.cloud.WatchPartyCreateResult) -> Unit,
    ) {
        if (!canCurrentProfileHostWatchParty()) {
            onResult(
                dev.couchplay.shared.data.cloud.WatchPartyCreateResult(
                    success = false,
                    error = if (isUiFrench()) {
                        "Vous n'avez pas la permission d'héberger une soirée cinéma."
                    } else {
                        "You do not have permission to host Watch Parties."
                    },
                ),
            )
            return
        }
        val profile = activeProfileState.value.profile
        val base = cloudBaseUrl.value.ifBlank { CloudAccountClient.DEFAULT_CLOUD_BASE_URL }
        val token = resolveCloudTokenForProfile(profile.id)
        if (token.isBlank()) {
            onResult(
                dev.couchplay.shared.data.cloud.WatchPartyCreateResult(
                    success = false,
                    error = if (isUiFrench()) "Connexion cloud requise." else "Cloud sign-in required.",
                ),
            )
            return
        }

        scope.launch {
            val resolvedItem = detail?.item ?: item
            val activePlayer = _destination.value as? AppDestination.Player
            val alreadyInPlayer = activePlayer != null && activePlayer.item.canonicalKey() == resolvedItem.canonicalKey()
            val candidateStreams: List<StreamSource>
            val resolvedStream: StreamSource? = if (alreadyInPlayer) {
                candidateStreams = activePlayer!!.allStreams.ifEmpty { listOf(activePlayer.stream) }
                activePlayer.stream
            } else {
                val preferredLang = activeProfileState.value.preferences.contentLanguage
                val preferredQ = activeProfileState.value.playerSettings.preferredQuality
                val streams = runCatching {
                    val raw = sourceManager.loadStreams(
                        configs = activeProfileState.value.sources,
                        item = resolvedItem,
                        season = season,
                        episode = episode,
                        relayConfig = currentIpRelayConfig(),
                    )
                    TorBoxProvider.rankStreams(raw, preferredLanguage = preferredLang)
                }.getOrDefault(emptyList())
                val directPlayable = streams.filter { it.isDirectPlayable && !it.url.isNullOrBlank() }
                candidateStreams = directPlayable.ifEmpty { streams }
                StreamMetadataParser.pickBestStreamForPreferredQuality(
                    streams = directPlayable,
                    preferredQuality = preferredQ,
                    preferredLanguage = preferredLang,
                ) ?: directPlayable.firstOrNull()
            }

            val streamUrl = resolvedStream?.url?.trim().orEmpty()
            if (streamUrl.isBlank()) {
                onResult(
                    dev.couchplay.shared.data.cloud.WatchPartyCreateResult(
                        success = false,
                        error = if (isUiFrench()) {
                            "Aucun flux disponible pour démarrer la soirée cinéma."
                        } else {
                            "No playable stream found to start Watch Party."
                        },
                    ),
                )
                return@launch
            }

            val routes = playbackRoutes(requireNotNull(resolvedStream), candidateStreams)
            if (routes == null) {
                onResult(dev.couchplay.shared.data.cloud.WatchPartyCreateResult(success = false, error = protectionError()))
                return@launch
            }
            val startInLobby = !alreadyInPlayer
            val guestStreamUrls = pickBrowserFriendlyGuestStreams(
                streams = candidateStreams,
                hostStreamUrl = streamUrl,
            )
            val res = watchPartyClient.createRoom(
                rawBaseUrl = base,
                sessionToken = token,
                mediaType = if (item.type == MediaType.SERIES) "SERIES" else "MOVIE",
                tmdbId = item.tmdbId.orEmpty(),
                imdbId = item.imdbId.orEmpty(),
                season = season,
                episode = episode,
                title = item.title,
                episodeTitle = episodeTitle,
                posterUrl = item.posterUrl.orEmpty(),
                backdropUrl = item.backdropUrl.orEmpty(),
                streamUrl = streamUrl,
                streamTitle = resolvedStream?.title.orEmpty(),
                guestStreamUrls = guestStreamUrls,
                allowGuestControls = allowGuestControls,
                allowAccountMembers = allowAccountMembers,
                positionSec = if (alreadyInPlayer) (watchPartyLastPosMs / 1000.0).coerceAtLeast(0.0) else 0.0,
                startInLobby = startInLobby,
            )
            if (!res.success || res.roomCode.isBlank()) {
                onResult(res)
                return@launch
            }

            val nowLocal = currentTimeMillis()
            val startPosMs = if (alreadyInPlayer) {
                watchPartyLastPosMs.coerceAtLeast(0L)
            } else {
                0L
            }
            val effectivePhase = if (startInLobby) "lobby" else "playing"
            val session = dev.couchplay.shared.data.cloud.WatchPartySession(
                roomCode = res.roomCode,
                wsToken = res.wsToken,
                isHost = true,
                isGuest = false,
                displayName = profile.name,
                hostName = profile.name,
                title = item.title,
                episodeTitle = episodeTitle,
                mediaType = if (item.type == MediaType.SERIES) "SERIES" else "MOVIE",
                tmdbId = item.tmdbId.orEmpty(),
                imdbId = item.imdbId.orEmpty(),
                season = season,
                episode = episode,
                posterUrl = item.posterUrl.orEmpty(),
                backdropUrl = item.backdropUrl.orEmpty(),
                streamUrl = streamUrl,
                streamTitle = resolvedStream?.title.orEmpty(),
                allowGuestControls = res.allowGuestControls,
                allowAccountMembers = res.allowAccountMembers,
                expiresAt = res.expiresAt,
                phase = effectivePhase,
                participants = listOf(
                    dev.couchplay.shared.data.cloud.WatchPartyParticipant(
                        id = profile.id,
                        name = profile.name,
                        isHost = true,
                        isGuest = false,
                    ),
                ),
                remoteIsPlaying = !startInLobby,
                remotePositionSec = (startPosMs / 1000.0).coerceAtLeast(0.0),
                lastRemoteSyncMs = nowLocal,
                playbackRate = 1.0,
                revision = 1L,
                updatedBy = profile.id,
                remoteUpdatedAtMs = nowLocal,
                serverClockOffsetMs = 0L,
            )
            watchPartyClosing = false
            watchPartyLastRevision = 1L
            watchPartyHasRttClockSample = false
            watchPartyClockOffsetMs = 0L
            watchPartyActiveBaseUrl = base
            watchPartyMediaReady = alreadyInPlayer
            _watchPartySession.value = session
            connectWatchPartySocket(base, session)

            if (startInLobby) {
                _destination.value = AppDestination.WatchPartyLobby(
                    item = item,
                    detail = detail,
                    stream = routes.selected,
                    allStreams = routes.servers,
                    season = season,
                    episode = episode,
                    episodeTitle = episodeTitle,
                )
            }
            onResult(res)
        }
    }

    private fun pickBrowserFriendlyGuestStreams(
        streams: List<StreamSource>,
        hostStreamUrl: String,
    ): List<String> {
        val camRx = Regex("""(?i)\b(cam|hdcam|ts|telesync|tc|telecine|screener|scr|r5|workprint)\b""")
        val mp4Rx = Regex("""(?i)(\.mp4(\?|$)|\bmp4\b)""")
        val mkvRx = Regex("""(?i)(\.mkv(\?|$)|\bmkv\b)""")
        val h264Rx = Regex("""(?i)\b(x264|h\.?264|avc)\b""")
        val hevcRx = Regex("""(?i)\b(x265|h\.?265|hevc)\b""")
        val dvRx = Regex("""(?i)\b(dv|dovi|dolby[\s.]?vision)\b""")
        val hdrRx = Regex("""(?i)\bhdr(?:10\+?)?\b""")
        val remuxRx = Regex("""(?i)\bremux\b""")
        val aacRx = Regex("""(?i)\baac\b""")
        val badAudioRx = Regex("""(?i)\b(dts(?:-hd)?|truehd|atmos)\b""")
        val ac3Rx = Regex("""(?i)\b(e?ac3|ddp\d|dd5\.?1|dd\+)\b""")
        val q1080Rx = Regex("""(?i)\b1080p\b""")
        val q720Rx = Regex("""(?i)\b720p\b""")

        return streams
            .asSequence()
            .filter { it.isDirectPlayable && !it.url.isNullOrBlank() && !TorBoxProvider.isUncachedOrDownloadingTorBoxStream(it) }
            .mapNotNull { st ->
                val url = st.url.trim()
                if (url.isBlank() || url == hostStreamUrl) return@mapNotNull null
                val meta = "${st.title} ${st.description} ${st.qualityTag} $url"
                if (camRx.containsMatchIn(meta) || remuxRx.containsMatchIn(meta)) return@mapNotNull null
                val isMp4 = mp4Rx.containsMatchIn(meta)
                val isMkv = mkvRx.containsMatchIn(meta)
                val isDv = dvRx.containsMatchIn(meta)
                if (isDv && !isMp4) return@mapNotNull null
                var score = 0
                if (isMp4) score += 110 else if (isMkv) score -= 10
                if (h264Rx.containsMatchIn(meta)) score += 70 else if (hevcRx.containsMatchIn(meta)) score -= 35
                if (aacRx.containsMatchIn(meta)) score += 30
                if (badAudioRx.containsMatchIn(meta)) score -= 45
                if (ac3Rx.containsMatchIn(meta)) score -= 18
                if (isDv) score -= 65
                if (hdrRx.containsMatchIn(meta)) score -= 25
                if (q1080Rx.containsMatchIn(meta)) score += 22 else if (q720Rx.containsMatchIn(meta)) score += 14
                if (score <= 0) null else url to score
            }
            .sortedByDescending { it.second }
            .map { it.first }
            .distinct()
            .take(5)
            .toList()
    }

    fun startWatchPartyShowFromLobby() {
        val cur = _watchPartySession.value ?: return
        if (!cur.isHost) return
        val lobby = _destination.value as? AppDestination.WatchPartyLobby ?: return
        val nowLocal = currentTimeMillis()
        _watchPartySession.value = cur.copy(
            phase = "playing",
            remoteIsPlaying = true,
            remotePositionSec = 0.0,
            lastRemoteSyncMs = nowLocal,
            remoteUpdatedAtMs = nowLocal + watchPartyClockOffsetMs,
        )
        scope.launch {
            watchPartySocket?.sendStartShow(0.0)
        }
        transitionWatchPartyLobbyToPlayer(lobby, startPositionMs = 0L)
    }

    fun onWatchPartyCaption(text: String) {
        if (_watchPartySession.value?.isHost != true) return
        val socket = watchPartySocket ?: return
        scope.launch { socket.sendCaption(text) }
    }

    fun sendWatchPartyChatMessage(rawText: String) {
        val cur = _watchPartySession.value ?: return
        val clean = rawText.replace(Regex("\\s+"), " ").trim().take(300)
        if (clean.isBlank()) return
        val msgId = "msg_${currentTimeMillis()}_${randomShortId()}"
        val nowLocal = currentTimeMillis()
        val optimistic = dev.couchplay.shared.data.cloud.WatchPartyChatMessage(
            id = msgId,
            senderId = activeProfileState.value.profile.id,
            senderName = cur.displayName.ifBlank { activeProfileState.value.profile.name },
            isHost = cur.isHost,
            isSystem = false,
            text = clean,
            sentAt = nowLocal,
        )
        val merged = (cur.chatMessages + optimistic).distinctBy { it.id }.takeLast(100)
        _watchPartySession.value = cur.copy(chatMessages = merged)
        scope.launch {
            watchPartySocket?.sendChat(clean, msgId)
        }
    }

    private fun transitionWatchPartyLobbyToPlayer(
        lobby: AppDestination.WatchPartyLobby,
        startPositionMs: Long,
    ) {
        if (_destination.value !is AppDestination.WatchPartyLobby) return
        watchPartyMediaReady = false
        watchPartyLastPosMs = startPositionMs.coerceAtLeast(0L)
        watchPartyLastPlaying = true
        val expectedRuntimeMin = if (lobby.season > 0 && lobby.episode > 0) {
            lobby.detail?.seasons
                ?.firstOrNull { it.number == lobby.season }
                ?.episodes
                ?.firstOrNull { it.episode == lobby.episode }
                ?.runtimeMinutes
                ?: lobby.detail?.item?.runtimeMinutes
                ?: lobby.item.runtimeMinutes
        } else {
            lobby.detail?.item?.runtimeMinutes ?: lobby.item.runtimeMinutes
        }
        val expectedRuntimeSec = expectedRuntimeMin?.takeIf { it > 0 }?.times(60)
        _destination.value = AppDestination.Player(
            item = lobby.item,
            detail = lobby.detail,
            stream = lobby.stream,
            allStreams = lobby.allStreams.ifEmpty { listOf(lobby.stream) },
            externalSubtitles = emptyList(),
            season = lobby.season,
            episode = lobby.episode,
            episodeTitle = lobby.episodeTitle,
            startPositionMs = startPositionMs.coerceAtLeast(0L),
            expectedRuntimeSec = expectedRuntimeSec,
        )
        ensureCastMembersForActivePlayer(lobby.item, lobby.detail)
    }

    fun joinWatchPartyAsGuest(
        roomCode: String,
        guestName: String,
        onResult: (dev.couchplay.shared.data.cloud.WatchPartyJoinResult) -> Unit,
    ) {
        val base = cloudBaseUrl.value.ifBlank { CloudAccountClient.DEFAULT_CLOUD_BASE_URL }
        scope.launch {
            val res = watchPartyClient.joinRoom(
                rawBaseUrl = base,
                roomCode = roomCode,
                guestName = guestName,
                memberSessionToken = null,
            )
            if (!res.success || res.session == null) {
                onResult(res)
                return@launch
            }
            finishWatchPartyJoin(base, res, onResult)
        }
    }

    fun joinWatchPartyAsMember(
        roomCode: String,
        onResult: (dev.couchplay.shared.data.cloud.WatchPartyJoinResult) -> Unit = {},
    ) {
        val profile = activeProfileState.value.profile
        val base = cloudBaseUrl.value.ifBlank { CloudAccountClient.DEFAULT_CLOUD_BASE_URL }
        val token = resolveCloudTokenForProfile(profile.id)
        scope.launch {
            val res = watchPartyClient.joinRoom(
                rawBaseUrl = base,
                roomCode = roomCode,
                guestName = profile.name,
                memberSessionToken = token.takeIf { it.isNotBlank() },
            )
            if (!res.success || res.session == null) {
                _statusBanner.value = res.error.ifBlank { "Could not join Watch Party." }
                onResult(res)
                return@launch
            }
            finishWatchPartyJoin(base, res, onResult)
        }
    }

    private suspend fun finishWatchPartyJoin(
        base: String,
        result: dev.couchplay.shared.data.cloud.WatchPartyJoinResult,
        onResult: (dev.couchplay.shared.data.cloud.WatchPartyJoinResult) -> Unit,
    ) {
        val joined = requireNotNull(result.session)
        val guestProxy = "${base.trimEnd('/')}/v1/watch-party/${joined.roomCode}/stream?token="
        val session = if (joined.isGuest && joined.streamUrl.startsWith(guestProxy)) joined else {
            val source = StreamSource("party", "watch_party", "Watch Party", joined.streamTitle, url = joined.streamUrl)
            val routes = playbackRoutes(source, emptyList())
            if (routes == null) {
                onResult(result.copy(success = false, session = null, error = protectionError()))
                return
            }
            joined.copy(streamUrl = routes.selected.url)
        }
        activateJoinedWatchParty(base, session)
        onResult(result.copy(session = session))
    }

    private fun activateJoinedWatchParty(
        base: String,
        session: dev.couchplay.shared.data.cloud.WatchPartySession,
    ) {
        val nowLocal = currentTimeMillis()
        watchPartyClosing = false
        watchPartyActiveBaseUrl = base
        watchPartyClockOffsetMs = session.serverClockOffsetMs
        watchPartyHasRttClockSample = false
        watchPartyLastRevision = session.revision
        watchPartyMediaReady = false
        val projectedStartMs = (session.projectedPositionSec(nowLocal) * 1000.0).toLong().coerceAtLeast(0L)
        watchPartyLastPosMs = projectedStartMs
        watchPartyLastPlaying = session.remoteIsPlaying && session.bufferingBy.isNullOrBlank()
        _watchPartySession.value = session
        connectWatchPartySocket(base, session)

        val mediaType = if (session.mediaType.equals("SERIES", ignoreCase = true)) MediaType.SERIES else MediaType.MOVIE
        val item = MediaItem(
            id = session.imdbId.ifBlank { session.tmdbId.ifBlank { "wp_${session.roomCode}" } },
            type = mediaType,
            title = session.title.ifBlank { "Watch Party" },
            posterUrl = session.posterUrl.takeIf { it.isNotBlank() },
            backdropUrl = session.backdropUrl.takeIf { it.isNotBlank() },
            imdbId = session.imdbId.takeIf { it.isNotBlank() },
            tmdbId = session.tmdbId.takeIf { it.isNotBlank() },
            sourceId = "watch_party",
        )
        val stream = StreamSource(
            id = "wp_stream_${session.roomCode}",
            title = session.streamTitle.ifBlank { "Watch Party Stream" },
            url = session.streamUrl,
            providerId = "watch_party",
            providerName = "Watch Party",
        )
        if (session.isLobby) {
            _destination.value = AppDestination.WatchPartyLobby(
                item = item,
                detail = null,
                stream = stream,
                allStreams = listOf(stream),
                season = session.season,
                episode = session.episode,
                episodeTitle = session.episodeTitle,
            )
        } else {
            _destination.value = AppDestination.Player(
                item = item,
                detail = null,
                stream = stream,
                allStreams = listOf(stream),
                externalSubtitles = emptyList(),
                season = session.season,
                episode = session.episode,
                episodeTitle = session.episodeTitle,
                startPositionMs = projectedStartMs,
            )
        }
    }

    private fun recordWatchPartyClockSample(serverNowMs: Long, clientSentAtMs: Long?) {
        if (serverNowMs <= 0L) return
        val localNow = currentTimeMillis()
        if (clientSentAtMs != null && clientSentAtMs > 0L && localNow >= clientSentAtMs) {
            val midpoint = (clientSentAtMs + localNow) / 2L
            val sampleOffset = serverNowMs - midpoint
            watchPartyClockOffsetMs = if (!watchPartyHasRttClockSample) {
                sampleOffset
            } else {
                (watchPartyClockOffsetMs * 3L + sampleOffset) / 4L
            }
            watchPartyHasRttClockSample = true
        } else if (!watchPartyHasRttClockSample) {
            watchPartyClockOffsetMs = serverNowMs - localNow
        }
        val cur = _watchPartySession.value ?: return
        if (cur.serverClockOffsetMs != watchPartyClockOffsetMs) {
            _watchPartySession.value = cur.copy(serverClockOffsetMs = watchPartyClockOffsetMs)
        }
    }

    private fun connectWatchPartySocket(
        base: String,
        session: dev.couchplay.shared.data.cloud.WatchPartySession,
    ) {
        watchPartyHeartbeatJob?.cancel()
        watchPartyPingJob?.cancel()
        watchPartyDriftJob?.cancel()
        watchPartyReconnectJob?.cancel()
        scope.launch {
            watchPartySocket?.close()
            watchPartySocket = null
            if (watchPartyClosing || _watchPartySession.value?.roomCode != session.roomCode) return@launch
            val conn = watchPartyClient.connectRoomWebSocket(
                scope = scope,
                rawBaseUrl = base,
                roomCode = session.roomCode,
                wsToken = session.wsToken,
                onClockSample = { serverNowMs, clientSentAtMs ->
                    recordWatchPartyClockSample(serverNowMs, clientSentAtMs)
                },
                onSyncAck = { rev, updatedAtMs, serverNowMs ->
                    if (rev > watchPartyLastRevision) {
                        watchPartyLastRevision = rev
                    }
                    val cur = _watchPartySession.value ?: return@connectRoomWebSocket
                    _watchPartySession.value = cur.copy(
                        revision = if (rev > cur.revision) rev else cur.revision,
                        remoteUpdatedAtMs = if (updatedAtMs > 0L) updatedAtMs else cur.remoteUpdatedAtMs,
                        serverClockOffsetMs = if (serverNowMs > 0L) watchPartyClockOffsetMs else cur.serverClockOffsetMs,
                    )
                },
                onStateMessage = { msg ->
                    val cur = _watchPartySession.value ?: return@connectRoomWebSocket
                    if (msg.type == "caption") {
                        if (!cur.isHost) _watchPartySession.value = cur.copy(caption = msg.caption.orEmpty())
                        return@connectRoomWebSocket
                    }
                    if (msg.type == "chat") {
                        val incoming = msg.chatMessage ?: return@connectRoomWebSocket
                        val merged = (cur.chatMessages + incoming).distinctBy { it.id }.takeLast(100)
                        _watchPartySession.value = cur.copy(
                            connected = true,
                            chatMessages = merged,
                        )
                        return@connectRoomWebSocket
                    }

                    val localNow = currentTimeMillis()
                    val msgRev = msg.revision ?: 0L
                    if (msg.type == "sync" && msgRev > 0L && msgRev < watchPartyLastRevision) {
                        return@connectRoomWebSocket
                    }
                    if (msgRev > watchPartyLastRevision || msg.type == "state" || msg.type == "show_started") {
                        if (msgRev > 0L) watchPartyLastRevision = msgRev
                    }

                    val mergedChat = if (msg.chatMessages != null) {
                        val byId = LinkedHashMap<String, dev.couchplay.shared.data.cloud.WatchPartyChatMessage>()
                        msg.chatMessages.forEach { byId[it.id] = it }
                        cur.chatMessages.forEach { if (!byId.containsKey(it.id)) byId[it.id] = it }
                        byId.values.sortedBy { it.sentAt }.takeLast(100)
                    } else {
                        cur.chatMessages
                    }
                    val nextPhase = when {
                        msg.type == "show_started" -> "playing"
                        !msg.phase.isNullOrBlank() -> msg.phase
                        else -> cur.phase
                    }
                    val nextBuf = if (msg.clearBuffering) null else (msg.bufferingBy ?: cur.bufferingBy)
                    val nextRate = msg.playbackRate?.takeIf { it > 0.0 } ?: cur.playbackRate
                    val nextPlaying = nextPhase != "lobby" && (msg.isPlaying ?: cur.remoteIsPlaying) && nextBuf.isNullOrBlank()
                    val nextUpdatedAtMs = msg.updatedAtMs?.takeIf { it > 0L }
                        ?: msg.serverNowMs?.takeIf { it > 0L }
                        ?: (localNow + watchPartyClockOffsetMs)
                    val rawPosSec = msg.positionSec ?: cur.remotePositionSec
                    val projectedSec = if (nextPlaying && nextUpdatedAtMs > 0L && msg.type != "buffering") {
                        val elapsed = ((localNow + watchPartyClockOffsetMs - nextUpdatedAtMs) / 1000.0).coerceAtLeast(0.0)
                        (rawPosSec + elapsed * nextRate).coerceAtLeast(0.0)
                    } else {
                        rawPosSec.coerceAtLeast(0.0)
                    }

                    _watchPartySession.value = cur.copy(
                        connected = true,
                        phase = nextPhase,
                        participants = msg.participants ?: cur.participants,
                        chatMessages = mergedChat,
                        caption = msg.caption ?: cur.caption,
                        bufferingBy = nextBuf,
                        allowGuestControls = msg.allowGuestControls ?: cur.allowGuestControls,
                        remoteIsPlaying = if (nextPhase == "lobby") false else (msg.isPlaying ?: cur.remoteIsPlaying),
                        remotePositionSec = rawPosSec.coerceAtLeast(0.0),
                        lastRemoteSyncMs = localNow,
                        playbackRate = nextRate,
                        revision = if (msgRev > 0L) msgRev else cur.revision,
                        updatedBy = msg.updatedBy ?: cur.updatedBy,
                        remoteUpdatedAtMs = nextUpdatedAtMs,
                        serverClockOffsetMs = watchPartyClockOffsetMs,
                    )

                    val activeLobby = _destination.value as? AppDestination.WatchPartyLobby
                    if (activeLobby != null && (msg.type == "show_started" || nextPhase == "playing")) {
                        val startMs = (projectedSec * 1000.0).toLong().coerceAtLeast(0L)
                        transitionWatchPartyLobbyToPlayer(activeLobby, startPositionMs = startMs)
                        return@connectRoomWebSocket
                    }

                    if (nextPhase != "lobby" && (msg.isPlaying != null || msg.positionSec != null)) {
                        val localPosSec = watchPartyLastPosMs / 1000.0
                        val driftSec = kotlin.math.abs(projectedSec - localPosSec)
                        val shouldSeek = msg.forceSeek || driftSec > 1.75
                        val playStateDiffers = msg.isPlaying != null && nextPlaying != watchPartyLastPlaying
                        if (shouldSeek || playStateDiffers) {
                            watchPartyApplyingRemoteUntilMs = localNow + 1_200L
                            watchPartyLastPosMs = (projectedSec * 1000.0).toLong().coerceAtLeast(0L)
                            watchPartyLastPlaying = nextPlaying
                            _watchPartyRemoteCommands.tryEmit(
                                dev.couchplay.shared.data.cloud.WatchPartyRemoteCommand.ApplySync(
                                    isPlaying = nextPlaying,
                                    positionSec = projectedSec,
                                    forceSeek = shouldSeek,
                                    actorName = msg.actorName,
                                    revision = if (msgRev > 0L) msgRev else cur.revision,
                                    updatedAtMs = nextUpdatedAtMs,
                                    playbackRate = nextRate,
                                ),
                            )
                        }
                    }
                },
                onRoomEnded = { reason ->
                    _watchPartyRemoteCommands.tryEmit(
                        dev.couchplay.shared.data.cloud.WatchPartyRemoteCommand.RoomEnded(reason),
                    )
                    scope.launch {
                        cleanupWatchPartyLocal(showEndedMessage = true)
                    }
                },
                onDisconnected = {
                    val cur = _watchPartySession.value
                    if (cur != null && !watchPartyClosing) {
                        _watchPartySession.value = cur.copy(connected = false)
                        watchPartyReconnectJob?.cancel()
                        watchPartyReconnectJob = scope.launch {
                            kotlinx.coroutines.delay(2_500L)
                            val active = _watchPartySession.value
                            if (active != null && !watchPartyClosing && active.roomCode == cur.roomCode) {
                                connectWatchPartySocket(watchPartyActiveBaseUrl.ifBlank { base }, active)
                            }
                        }
                    }
                },
            )
            watchPartySocket = conn
            if (conn != null && !watchPartyClosing && _watchPartySession.value?.roomCode == session.roomCode) {
                _watchPartySession.value = _watchPartySession.value?.copy(connected = true)
                // Initial RTT clock offset calibration
                conn.sendPing(currentTimeMillis())

                watchPartyPingJob = scope.launch {
                    while (!watchPartyClosing && _watchPartySession.value?.roomCode == session.roomCode) {
                        kotlinx.coroutines.delay(20_000L)
                        val activeSock = watchPartySocket ?: break
                        activeSock.sendPing(currentTimeMillis())
                    }
                }

                // ~5s periodic heartbeat (for host) & drift correction check (for non-host participants)
                watchPartyDriftJob = scope.launch {
                    while (!watchPartyClosing && _watchPartySession.value?.roomCode == session.roomCode) {
                        kotlinx.coroutines.delay(5_000L)
                        val active = _watchPartySession.value ?: break
                        val activeSock = watchPartySocket ?: break
                        if (!watchPartyMediaReady) continue
                        val localNow = currentTimeMillis()
                        if (active.isHost) {
                            val posSec = (watchPartyLastPosMs / 1000.0).coerceAtLeast(0.0)
                            val effectivePlaying = watchPartyLastPlaying && active.bufferingBy.isNullOrBlank()
                            _watchPartySession.value = active.copy(
                                remoteIsPlaying = watchPartyLastPlaying,
                                remotePositionSec = posSec,
                                remoteUpdatedAtMs = localNow + watchPartyClockOffsetMs,
                            )
                            activeSock.sendHeartbeat(
                                isPlaying = effectivePlaying,
                                positionSec = posSec,
                                playbackRate = active.playbackRate,
                            )
                        } else if (localNow >= watchPartyApplyingRemoteUntilMs && active.remoteUpdatedAtMs > 0L) {
                            val expectedPlaying = active.remoteIsPlaying && active.bufferingBy.isNullOrBlank()
                            val expectedSec = active.projectedPositionSec(localNow)
                            val localSec = watchPartyLastPosMs / 1000.0
                            val driftSec = kotlin.math.abs(expectedSec - localSec)
                            val needsSeek = driftSec > 1.75
                            val needsPlayToggle = expectedPlaying != watchPartyLastPlaying
                            if (needsSeek || needsPlayToggle) {
                                watchPartyApplyingRemoteUntilMs = localNow + 1_200L
                                watchPartyLastPosMs = (expectedSec * 1000.0).toLong().coerceAtLeast(0L)
                                watchPartyLastPlaying = expectedPlaying
                                _watchPartyRemoteCommands.tryEmit(
                                    dev.couchplay.shared.data.cloud.WatchPartyRemoteCommand.ApplySync(
                                        isPlaying = expectedPlaying,
                                        positionSec = expectedSec,
                                        forceSeek = needsSeek,
                                        revision = active.revision,
                                        updatedAtMs = active.remoteUpdatedAtMs,
                                        playbackRate = active.playbackRate,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun onWatchPartyMediaReady() {
        val session = _watchPartySession.value ?: return
        watchPartyMediaReady = true
        scope.launch {
            watchPartySocket?.requestState()
        }
        if (!session.isHost || session.remoteUpdatedAtMs > 0L) {
            val nowLocal = currentTimeMillis()
            val targetSec = session.projectedPositionSec(nowLocal)
            val targetPlaying = session.remoteIsPlaying && session.bufferingBy.isNullOrBlank()
            watchPartyApplyingRemoteUntilMs = nowLocal + 1_200L
            watchPartyLastPosMs = (targetSec * 1000.0).toLong().coerceAtLeast(0L)
            watchPartyLastPlaying = targetPlaying
            _watchPartyRemoteCommands.tryEmit(
                dev.couchplay.shared.data.cloud.WatchPartyRemoteCommand.ApplySync(
                    isPlaying = targetPlaying,
                    positionSec = targetSec,
                    forceSeek = true,
                    revision = session.revision,
                    updatedAtMs = session.remoteUpdatedAtMs,
                    playbackRate = session.playbackRate,
                ),
            )
        }
    }

    fun onWatchPartyUserAction(isPlaying: Boolean, positionMs: Long, isSeek: Boolean) {
        val session = _watchPartySession.value ?: return
        val now = currentTimeMillis()
        if (now < watchPartyApplyingRemoteUntilMs) return
        val clampedPosMs = positionMs.coerceAtLeast(0L)
        watchPartyLastPosMs = clampedPosMs
        watchPartyLastPlaying = isPlaying
        if (!session.canControlPlayback) return
        val posSec = clampedPosMs / 1000.0
        watchPartyLastEmitMs = now
        _watchPartySession.value = session.copy(
            remoteIsPlaying = isPlaying,
            remotePositionSec = posSec,
            remoteUpdatedAtMs = now + watchPartyClockOffsetMs,
            bufferingBy = if (isPlaying) null else session.bufferingBy,
        )
        scope.launch {
            watchPartySocket?.sendSync(
                isPlaying = isPlaying,
                positionSec = posSec,
                playbackRate = session.playbackRate,
            )
        }
    }

    fun onWatchPartyLocalPlaybackState(isPlaying: Boolean, positionMs: Long) {
        val session = _watchPartySession.value ?: return
        val now = currentTimeMillis()
        val prevPos = watchPartyLastPosMs
        val prevPlaying = watchPartyLastPlaying
        watchPartyLastPosMs = positionMs.coerceAtLeast(0L)
        watchPartyLastPlaying = isPlaying

        // Suppress duplicate re-broadcasts while applying a remote sync command
        if (now < watchPartyApplyingRemoteUntilMs) return
        if (!session.canControlPlayback) return
        val seeked = kotlin.math.abs(positionMs - prevPos) > 2_000L
        val playStateChanged = isPlaying != prevPlaying
        if ((playStateChanged || seeked) && (now - watchPartyLastEmitMs) >= 300L) {
            watchPartyLastEmitMs = now
            val posSec = (positionMs / 1000.0).coerceAtLeast(0.0)
            _watchPartySession.value = session.copy(
                remoteIsPlaying = isPlaying,
                remotePositionSec = posSec,
                remoteUpdatedAtMs = now + watchPartyClockOffsetMs,
            )
            scope.launch {
                watchPartySocket?.sendSync(isPlaying, posSec, session.playbackRate)
            }
        }
    }

    fun onWatchPartyLocalBuffering(isBuffering: Boolean) {
        if (_watchPartySession.value == null) return
        if (currentTimeMillis() < watchPartyApplyingRemoteUntilMs) return
        scope.launch {
            watchPartySocket?.sendBuffering(isBuffering)
        }
    }

    fun toggleWatchPartyGuestControls(allow: Boolean) {
        val cur = _watchPartySession.value ?: return
        if (!cur.isHost) return
        _watchPartySession.value = cur.copy(allowGuestControls = allow)
        scope.launch {
            watchPartySocket?.sendGuestControlsToggle(allow)
        }
    }

    fun endOrLeaveWatchParty() {
        val cur = _watchPartySession.value ?: return
        val base = cloudBaseUrl.value.ifBlank { CloudAccountClient.DEFAULT_CLOUD_BASE_URL }
        scope.launch {
            if (cur.isHost) {
                val token = resolveCloudTokenForProfile(activeProfileState.value.profile.id)
                if (token.isNotBlank()) {
                    watchPartyClient.endRoom(base, token, cur.roomCode)
                }
            }
            cleanupWatchPartyLocal(showEndedMessage = false)
        }
    }

    private suspend fun cleanupWatchPartyLocal(showEndedMessage: Boolean) {
        val wasGuest = _watchPartySession.value?.isGuest == true
        watchPartyClosing = true
        watchPartyHeartbeatJob?.cancel()
        watchPartyHeartbeatJob = null
        watchPartyPingJob?.cancel()
        watchPartyPingJob = null
        watchPartyDriftJob?.cancel()
        watchPartyDriftJob = null
        watchPartyReconnectJob?.cancel()
        watchPartyReconnectJob = null
        watchPartyMediaReady = false
        watchPartyLastRevision = 0L
        watchPartyApplyingRemoteUntilMs = 0L
        watchPartySocket?.close()
        watchPartySocket = null
        val prevDest = _destination.value
        _watchPartySession.value = null
        when (prevDest) {
            is AppDestination.WatchPartyLobby -> {
                _destination.value = if (wasGuest) AppDestination.Browse else AppDestination.Detail(prevDest.item)
            }
            is AppDestination.Player -> {
                _destination.value = AppDestination.Browse
            }
            else -> Unit
        }
        if (showEndedMessage) {
            _statusBanner.value = if (isUiFrench()) {
                "La soirée cinéma est terminée."
            } else {
                "Watch Party ended."
            }
        }
        if (wasGuest) {
            // Ensure guest returns strictly to Login/Onboarding with zero retained tokens
            _onboardingUi.value = _onboardingUi.value.copy(active = true, step = OnboardingUiState.STEP_ACCESS)
        }
    }

    /**
     * Hook for Watch Together invites/status updates (fully wired in Prompt 5).
     * Silent dot-only notification (no sound, no pop-ups), deduplicated by ID.
     */
    fun enqueueWatchPartyNotification(
        id: String,
        title: String,
        subtitle: String,
        body: String = "",
        mediaItem: MediaItem? = null,
    ) {
        val item = AppNotificationItem(
            id = id,
            category = AppNotificationCategory.WATCH_PARTY,
            title = title,
            subtitle = subtitle,
            body = body,
            badgeLabel = "Watch Party",
            posterUrl = mediaItem?.posterUrl,
            mediaItem = mediaItem,
            createdAtMs = currentTimeMillis(),
            isReleased = true,
        )
        val existing = _watchPartyNotifications.value.filterNot { it.id == id }
        _watchPartyNotifications.value = listOf(item) + existing.take(19)
        if (_destination.value !is AppDestination.Player) {
            refreshAppNotifications(force = true)
        }
    }

    /** Refreshes the signed-in profile's notification feed without interrupting playback. */
    fun refreshAppNotifications(force: Boolean = false) {
        if (_destination.value is AppDestination.Player || _destination.value is AppDestination.Trailer) return
        val profileId = activeProfileState.value.profile.id
        if (appNotificationProfileId == profileId && appNotificationsJob?.isActive == true) return
        if (appNotificationProfileId != profileId) {
            appNotificationProfileId = profileId
            _appNotifications.value = emptyList()
            lastAppNotifRefreshMs = 0L
        }
        val now = currentTimeMillis()
        if (!force && (now - lastAppNotifRefreshMs) < 30_000L) return
        lastAppNotifRefreshMs = now

        appNotificationsJob?.cancel()
        appNotificationsJob = scope.launch {
            val isFr = isUiFrench()
            val combined = LinkedHashMap<String, AppNotificationItem>()

            val todayIso = dev.couchplay.shared.platform.localDateIsoToday()

            // 1. New Episodes (TV) & New Film Releases (Movies) — strictly already-released items (never future dates)
            filterReleasedSimklAlerts(simklReleaseNotifications.value, todayIso).forEach { rel ->
                val isMovie = rel.mediaItem.type == MediaType.MOVIE
                combined[rel.id] = AppNotificationItem(
                    id = rel.id,
                    category = if (isMovie) {
                        AppNotificationCategory.NEW_FILM_RELEASE
                    } else {
                        AppNotificationCategory.NEW_EPISODE
                    },
                    title = rel.title,
                    subtitle = rel.subtitle,
                    body = rel.airDateLabel,
                    badgeLabel = if (isFr) "DISPO" else "OUT",
                    posterUrl = rel.mediaItem.backdropUrl ?: rel.mediaItem.posterUrl,
                    mediaItem = rel.mediaItem,
                    createdAtMs = now,
                    isReleased = true,
                )
            }

            // 2. Watch Party Invites / Activity
            _watchPartyNotifications.value.forEach { wp ->
                combined[wp.id] = wp
            }

            // 3. New Film Releases — strictly from Simkl Plan-to-Watch / currently watching movies
            val simklMovies = simklPlanToWatch.value.movies
                .filter { it.type == MediaType.MOVIE && !it.isUnreleased }
                .distinctBy { it.canonicalKey() }
                .take(8)
            simklMovies.forEach { movie ->
                val releaseIso = movie.releaseDate?.take(10)
                val isRecent = releaseIso != null &&
                    releaseIso <= todayIso &&
                    releaseIso.take(4).toIntOrNull() == todayIso.take(4).toIntOrNull()
                if (isRecent) {
                    val notifId = "film_release:${movie.canonicalKey()}:$releaseIso"
                    combined[notifId] = AppNotificationItem(
                        id = notifId,
                        category = AppNotificationCategory.NEW_FILM_RELEASE,
                        title = movie.title,
                        subtitle = if (isFr) "Disponible en streaming" else "Now available to stream",
                        body = releaseIso,
                        badgeLabel = if (isFr) "Nouvelle sortie" else "Now Available",
                        posterUrl = movie.posterUrl,
                        mediaItem = movie,
                        createdAtMs = now - 1_000L,
                        isReleased = true,
                    )
                }
            }

            // 4. Notifications from Admin (Admin Broadcast Announcements + Feedback Replies) & Active Watch Parties
            val base = cloudBaseUrl.value
            val token = resolveCloudTokenForProfile(activeProfileState.value.profile.id)
            if (base.isNotBlank() && token.isNotBlank()) {
                val announcements = runCatching {
                    cloudClient.fetchAnnouncements(base, token)
                }.getOrDefault(emptyList())
                announcements.forEach { ann ->
                    val annId = "admin_announcement:${ann.id}"
                    combined[annId] = AppNotificationItem(
                        id = annId,
                        category = AppNotificationCategory.ADMIN_UPDATE,
                        title = ann.title,
                        subtitle = if (isFr) "Annonce de l'Admin" else "From Admin",
                        body = ann.message,
                        badgeLabel = "Admin",
                        createdAtMs = ann.createdAt.takeIf { it > 0L } ?: now,
                        isReleased = true,
                    )
                }

                // 3b. Active friend-open Watch Parties (creator toggled "Allow Andromeda friends to join")
                val activeParties = runCatching {
                    watchPartyClient.fetchActiveRooms(base, token)
                }.getOrDefault(emptyList())
                activeParties.forEach { room ->
                    val wpId = "wp_active:${room.roomCode}"
                    val epSuffix = if (room.mediaType.equals("SERIES", ignoreCase = true) && room.season > 0 && room.episode > 0) {
                        " · S${room.season}E${room.episode}"
                    } else {
                        ""
                    }
                    combined[wpId] = AppNotificationItem(
                        id = wpId,
                        category = AppNotificationCategory.WATCH_PARTY,
                        title = if (isFr) {
                            "${room.hostName} a lancé une soirée cinéma"
                        } else {
                            "${room.hostName} started a Watch Party"
                        },
                        subtitle = "${room.title}$epSuffix",
                        body = if (isFr) {
                            "Code : ${room.roomCode} · Cliquez pour rejoindre"
                        } else {
                            "Room ${room.roomCode} · Click to join"
                        },
                        badgeLabel = room.roomCode,
                        posterUrl = room.posterUrl.takeIf { it.isNotBlank() },
                        createdAtMs = room.createdAt.takeIf { it > 0L } ?: now,
                        isReleased = true,
                    )
                }

                val reports = runCatching {
                    cloudClient.fetchMyFeedbackUpdates(base, token)
                }.getOrDefault(emptyList())
                reports
                    .filter { it.status == "resolved" || it.status == "in_progress" || it.adminNote.isNotBlank() }
                    .forEach { rep ->
                        val adminId = "admin_feedback:${rep.id}:${rep.status}:${rep.updatedAt}"
                        val statusLabel = when (rep.status) {
                            "resolved" -> if (isFr) "Résolu par l'Admin" else "Resolved by Admin"
                            "in_progress" -> if (isFr) "En cours par l'Admin" else "In Progress"
                            else -> if (isFr) "Message de l'Admin" else "Admin Update"
                        }
                        combined[adminId] = AppNotificationItem(
                            id = adminId,
                            category = AppNotificationCategory.ADMIN_UPDATE,
                            title = rep.subject.ifBlank {
                                if (isFr) "Mise à jour de votre signalement" else "Update on your report"
                            },
                            subtitle = statusLabel,
                            body = rep.adminNote,
                            badgeLabel = "Admin",
                            createdAtMs = rep.updatedAt.takeIf { it > 0L } ?: now,
                            isReleased = true,
                        )
                    }
            }

            if (profileId == activeProfileState.value.profile.id &&
                _destination.value !is AppDestination.Player && _destination.value !is AppDestination.Trailer
            ) {
                _appNotifications.value = combined.values.sortedByDescending { it.createdAtMs }
            }
        }
    }

    fun markNotificationRead(id: String) {
        simklManager.markNotificationRead(id)
        val cur = activeProfileState.value.preferences
        if (id !in cur.readAppNotificationIds) {
            val nextSet = (cur.readAppNotificationIds + id).toList().takeLast(300).toSet()
            scope.launch {
                store.updateUserPreferences(
                    cur.copy(
                        readAppNotificationIds = nextSet,
                        updatedAtMs = currentTimeMillis(),
                    ),
                )
            }
        }
    }

    fun markAllNotificationsRead() {
        simklManager.markAllNotificationsRead()
        val cur = activeProfileState.value.preferences
        val allIds = _appNotifications.value.map { it.id }.toSet()
        if (allIds.any { it !in cur.readAppNotificationIds }) {
            val nextSet = (cur.readAppNotificationIds + allIds).toList().takeLast(300).toSet()
            scope.launch {
                store.updateUserPreferences(
                    cur.copy(
                        readAppNotificationIds = nextSet,
                        updatedAtMs = currentTimeMillis(),
                    ),
                )
            }
        }
    }

    fun clearNotifications(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val idSet = ids.toSet()
        idSet.forEach { simklManager.markNotificationRead(it) }
        _appNotifications.value = _appNotifications.value.filterNot { it.id in idSet }
        val cur = activeProfileState.value.preferences
        val nextRead = (cur.readAppNotificationIds + idSet).toList().takeLast(300).toSet()
        val nextCleared = (cur.clearedAppNotificationIds + idSet).toList().takeLast(400).toSet()
        scope.launch {
            store.updateUserPreferences(
                cur.copy(
                    readAppNotificationIds = nextRead,
                    clearedAppNotificationIds = nextCleared,
                    updatedAtMs = currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun resolveSimklForPrompt(
        item: MediaItem,
        season: Int,
        episode: Int,
        episodeTitle: String,
    ): SimklCandidate? {
        if (item.isLiveEvent || LocalProfileStore.isLiveSportsCanonicalId(item.canonicalKey())) return null
        // Never fire secondary <90% Simkl prompts during an active rewatch;
        // rewatches are logged to Simkl strictly at >= 90% completion in saveWatchProgress.
        if (isItemInActiveRewatch(item, season, episode) ||
            (item.type == MediaType.MOVIE && rewatchMovieSession == playbackSessionSeq)) return null
        return simklManager.resolveForPrompt(item, season, episode, episodeTitle)
    }

    suspend fun markSimklWatched(candidate: SimklCandidate): SimklMarkResult =
        simklManager.markWatched(candidate)

    /**
     * 1-click manual "Mark Watched / Unmark Watched" toggle from DetailScreen:
     * updates local WatchProgress immediately (lighting up the ✓ WATCHED badge across all shelves),
     * backs up to Andromeda Cloud, and syncs to Simkl if connected.
     */
    internal val watchStatusDetails = MutableStateFlow<List<MediaDetail>>(emptyList())

    internal fun rememberWatchStatusDetail(detail: MediaDetail) {
        if (detail.item.type != MediaType.SERIES || detail.seasons.isEmpty()) return
        watchStatusDetails.value = (listOf(detail) +
            watchStatusDetails.value.filterNot { it.item.sameSeries(detail.item) }).take(32)
    }

    fun rememberCaughtUp(profileId: String, items: List<MediaItem>, today: String) {
        scope.launch {
            val state = activeProfileState.value
            if (state.profile.id != profileId) return@launch
            val updated = state.preferences.caughtUpDates + items.associate { it.watchStatusKey to today }
            if (updated != state.preferences.caughtUpDates) {
                store.updateUserPreferences(state.preferences.copy(caughtUpDates = updated))
            }
        }
    }

    fun setItemWatchStatus(item: MediaItem, status: WatchStatus?) {
        if (item.isLiveEvent || status != null && status !in WatchStatus.options(item.type)) return
        scope.launch {
            val state = activeProfileState.value
            if (state.simkl.connected) {
                if (!simklManager.setStatus(item, status)) {
                    _statusBanner.value = if (isUiFrench()) "Synchronisation Simkl indisponible" else "SIMKL sync unavailable"
                }
            } else {
                val key = item.watchStatusKey
                val statuses = state.preferences.localWatchStatuses - key + listOfNotNull(status?.let { key to it }).toMap()
                store.updateUserPreferences(state.preferences.copy(localWatchStatuses = statuses))
                if (status == null) store.getAllProgressForItem(item).forEach {
                    if (it.completed) store.removeProgress(it.canonicalId, it.season, it.episode)
                    else if (it.previouslyWatched) store.upsertProgress(it.copy(previouslyWatched = false))
                }
                scheduleCloudBackup()
            }
        }
    }

    fun toggleItemWatched(
        item: MediaItem,
        markWatched: Boolean,
        season: Int = 0,
        episode: Int = 0,
        episodeTitle: String = "",
    ) {
        if (item.isLiveEvent || LocalProfileStore.isLiveSportsCanonicalId(item.canonicalKey())) return
        scope.launch {
            val simklConnected = activeProfileState.value.simkl.connected
            val fr = isUiFrench()
            if (simklConnected) {
                // Simkl-only watched writes when connected: never write watched flags to Andromeda's backend
                // so Simkl remains the sole source of truth and manual unchecks in Simkl are always honored.
                if (markWatched) {
                    val candidate = simklManager.resolveForPrompt(
                        item = item,
                        season = season,
                        episode = episode,
                        episodeTitle = episodeTitle,
                        ignoreDedupe = true,
                    )
                    var failureDetail = ""
                    if (candidate != null) {
                        val res = simklManager.markWatched(if (season > 0 && episode > 0) candidate.copy(rewatchId = 0, isLikelyRewatch = false)
                            else candidate)
                        if (res.status == SimklMarkStatus.OK) {
                            _statusBanner.value = if (fr) {
                                "« ${item.title} » marqué comme vu (synchronisé Simkl)"
                            } else {
                                "Marked \"${item.title}\" as watched (synced to Simkl)"
                            }
                            return@launch
                        }
                        if (res.status == SimklMarkStatus.QUEUED_OFFLINE) {
                            _statusBanner.value = if (fr) {
                                "« ${item.title} » marqué comme vu · En attente de sync Simkl"
                            } else {
                                "Marked \"${item.title}\" as watched · Queued for Simkl sync"
                            }
                            return@launch
                        }
                        failureDetail = res.message.trim()
                    }
                    _statusBanner.value = if (failureDetail.isNotBlank()) {
                        if (fr) {
                            "Impossible de synchroniser « ${item.title} » sur Simkl · $failureDetail"
                        } else {
                            "Could not sync \"${item.title}\" to Simkl · $failureDetail"
                        }
                    } else {
                        if (fr) {
                            "Impossible de synchroniser « ${item.title} » sur Simkl"
                        } else {
                            "Could not sync \"${item.title}\" to Simkl"
                        }
                    }
                } else {
                    val synced = if (item.type == MediaType.SERIES && season > 0 && episode > 0)
                        simklManager.unmarkEpisode(item, season, episode, watchStatusDetails.value
                            .firstOrNull { it.item.sameSeries(item) }
                            ?.let { ShowProgressResolver.resolve(it, emptyList(), combinedWatchedIndex(), simklConnected = true).watchedEpisodeKeys }
                            .orEmpty()) else simklManager.unmarkWatched(item)
                    _statusBanner.value = if (synced) {
                        if (fr) "« ${item.title} » marqué comme non vu (synchronisé Simkl)" else "Marked \"${item.title}\" as unwatched (synced to Simkl)"
                    } else {
                        if (fr) "Synchronisation Simkl indisponible" else "SIMKL sync unavailable"
                    }
                }
                return@launch
            }

            if (season > 0 && episode > 0) {
                val prefs = activeProfileState.value.preferences
                val status = prefs.localWatchStatuses[item.watchStatusKey]
                if (markWatched && status in setOf(WatchStatus.WATCHLIST, WatchStatus.DROPPED) ||
                    !markWatched && status in setOf(WatchStatus.WATCHING, WatchStatus.COMPLETED)) {
                    store.updateUserPreferences(prefs.copy(localWatchStatuses = prefs.localWatchStatuses - item.watchStatusKey))
                }
            }
            // Disconnected fallback: persist watched/unwatched status directly in Andromeda local + cloud storage.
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
                        imdbId = item.imdbId,
                        tmdbId = item.tmdbId,
                    ),
                )
                scheduleCloudBackup()
                _statusBanner.value = if (fr) {
                    "« ${item.title} » marqué comme vu"
                } else {
                    "Marked \"${item.title}\" as watched"
                }
            } else {
                if (item.type == MediaType.SERIES && season > 0 && episode > 0) {
                    store.getProgressForItem(item, season, episode)?.let {
                        if (it.completed) store.removeProgress(it.canonicalId, season, episode)
                        else if (it.previouslyWatched) store.upsertProgress(it.copy(previouslyWatched = false))
                    }
                } else store.removeProgress(item.canonicalKey())
                scheduleCloudBackup()
                _statusBanner.value = if (fr) {
                    "« ${item.title} » marqué comme non vu"
                } else {
                    "Marked \"${item.title}\" as unwatched"
                }
            }
        }
    }

    fun isItemInWatchlist(item: MediaItem): Boolean = simklManager.isInWatchlist(item)

    fun isItemInFavorites(item: MediaItem): Boolean = simklManager.isInFavorites(item)

    suspend fun addSimklList(rawInput: String): SimklListFetchResult {
        val fr = isUiFrench()
        val res = simklManager.addAndFetchCustomList(rawInput)
        val loaded = res.list
        if (loaded != null) {
            val curPrefs = activeProfileState.value.preferences
            val nextRefs = (curPrefs.addedSimklLists.filterNot { it.listId == loaded.id } +
                SavedSimklListRef(
                    listId = loaded.id,
                    sourceUrl = loaded.sourceUrl,
                    title = loaded.name,
                ))
            store.updateUserPreferences(
                curPrefs.copy(
                    addedSimklLists = nextRefs,
                    hiddenSimklListIds = curPrefs.hiddenSimklListIds - loaded.id,
                    updatedAtMs = currentTimeMillis(),
                ),
            )
            scheduleCloudBackup()
            emitToast(
                if (fr) "Liste ajoutée : « ${loaded.name} »" else "Added list: \"${loaded.name}\"",
                variant = AlertToastVariant.SUCCESS,
            )
        }
        return res
    }

    fun setSimklListHidden(listId: Long, hidden: Boolean) {
        scope.launch {
            val fr = isUiFrench()
            val curPrefs = activeProfileState.value.preferences
            val nextHidden = if (hidden) curPrefs.hiddenSimklListIds + listId else curPrefs.hiddenSimklListIds - listId
            store.updateUserPreferences(
                curPrefs.copy(
                    hiddenSimklListIds = nextHidden,
                    updatedAtMs = currentTimeMillis(),
                ),
            )
            if (hidden && _libraryUiState.value.openedListId == listId) {
                _libraryUiState.value = _libraryUiState.value.copy(openedListId = null)
            }
            scheduleCloudBackup()
            emitToast(
                when {
                    hidden && fr -> "Liste masquée"
                    hidden -> "List hidden"
                    fr -> "Liste affichée"
                    else -> "List restored"
                },
                variant = AlertToastVariant.INFO,
            )
        }
    }

    fun removeAddedSimklList(listId: Long) {
        scope.launch {
            val fr = isUiFrench()
            val curPrefs = activeProfileState.value.preferences
            store.updateUserPreferences(
                curPrefs.copy(
                    addedSimklLists = curPrefs.addedSimklLists.filterNot { it.listId == listId },
                    hiddenSimklListIds = curPrefs.hiddenSimklListIds - listId,
                    updatedAtMs = currentTimeMillis(),
                ),
            )
            simklManager.removeCustomListFromCache(listId)
            if (_libraryUiState.value.openedListId == listId) {
                _libraryUiState.value = _libraryUiState.value.copy(openedListId = null)
            }
            scheduleCloudBackup()
            emitToast(
                if (fr) "Liste supprimée" else "List removed",
                variant = AlertToastVariant.INFO,
            )
        }
    }

    fun refreshSimklCustomLists() {
        scope.launch {
            simklManager.refreshCustomLists()
        }
    }

    fun customListIdsContaining(item: MediaItem, includeHidden: Boolean = false): Set<Long> {
        val all = simklManager.customListIdsContaining(item)
        if (includeHidden) return all
        val hidden = activeProfileState.value.preferences.hiddenSimklListIds
        return if (hidden.isEmpty()) all else all - hidden
    }

    fun createSimklCustomList(
        name: String,
        description: String = "",
        privacy: String = "public",
        initialItem: MediaItem? = null,
        onResult: ((dev.couchplay.shared.data.simkl.SimklCustomList?) -> Unit)? = null,
    ) {
        scope.launch {
            val s = stringsForLanguage(activeProfileState.value.preferences.uiLanguage)
            if (!activeProfileState.value.simkl.connected) {
                emitToast(
                    s.listConnectSimklHint,
                    durationMs = 3_200L,
                    variant = AlertToastVariant.WARNING,
                )
                onResult?.invoke(null)
                return@launch
            }
            val res = simklManager.createCustomList(name = name, description = description, privacy = privacy)
            val created = res.list
            if (!res.ok || created == null) {
                emitToast(
                    res.errorMessage.ifBlank { "Could not create Simkl list." },
                    durationMs = 3_600L,
                    variant = AlertToastVariant.ERROR,
                )
                onResult?.invoke(null)
                return@launch
            }
            if (initialItem != null) {
                val addRes = simklManager.toggleItemInCustomList(created.id, initialItem, add = true)
                if (addRes.ok) {
                    emitToast(
                        s.listToastAddedFmt.replace("%s", created.name),
                        durationMs = 2_800L,
                        variant = AlertToastVariant.SUCCESS,
                    )
                } else {
                    emitToast(
                        addRes.errorMessage.ifBlank { s.listToastCreated },
                        durationMs = 3_400L,
                        variant = if (addRes.errorMessage.isNotBlank()) AlertToastVariant.ERROR else AlertToastVariant.SUCCESS,
                    )
                }
            } else {
                emitToast(
                    "${s.listToastCreated} · ${created.name}",
                    durationMs = 2_800L,
                    variant = AlertToastVariant.SUCCESS,
                )
            }
            onResult?.invoke(created)
        }
    }

    fun toggleItemInCustomList(listId: Long, listName: String, item: MediaItem) {
        val add = listId !in simklManager.customListIdsContaining(item)
        scope.launch {
            val s = stringsForLanguage(activeProfileState.value.preferences.uiLanguage)
            if (!activeProfileState.value.simkl.connected) {
                emitToast(
                    s.listConnectSimklHint,
                    durationMs = 3_200L,
                    variant = AlertToastVariant.WARNING,
                )
                return@launch
            }
            val res = simklManager.toggleItemInCustomList(listId = listId, item = item, add = add)
            if (res.ok) {
                val msg = if (add) s.listToastAddedFmt else s.listToastRemovedFmt
                emitToast(
                    msg.replace("%s", listName),
                    durationMs = 2_800L,
                    variant = if (add) AlertToastVariant.SUCCESS else AlertToastVariant.INFO,
                )
            } else {
                emitToast(
                    res.errorMessage.ifBlank { "Could not update Simkl list." },
                    durationMs = 3_600L,
                    variant = AlertToastVariant.ERROR,
                )
            }
        }
    }

    fun toggleItemWatchlist(item: MediaItem) {
        val add = !simklManager.isInWatchlist(item)
        scope.launch {
            val fr = isUiFrench()
            val simklConnected = activeProfileState.value.simkl.connected
            if (!simklConnected) {
                emitToast(
                    if (fr) {
                        "Connectez Simkl dans Paramètres → Bibliothèque pour synchroniser votre liste"
                    } else {
                        "Connect Simkl in Settings → Library to sync your watchlist"
                    },
                    durationMs = 3_000L,
                    variant = AlertToastVariant.WARNING,
                )
                return@launch
            }
            val label = stringsForLanguage(activeProfileState.value.preferences.uiLanguage).let { s ->
                if (add) "${s.watchlistToastAdded} · ${item.title}" else "${s.watchlistToastRemoved} · ${item.title}"
            }
            emitToast(
                label,
                durationMs = 2_800L,
                variant = if (add) AlertToastVariant.SUCCESS else AlertToastVariant.INFO,
            )
            simklManager.toggleWatchlist(item, add = add)
        }
    }

    fun toggleItemFavorite(item: MediaItem) {
        val add = !simklManager.isInFavorites(item)
        scope.launch {
            val fr = isUiFrench()
            val simklConnected = activeProfileState.value.simkl.connected
            if (!simklConnected) {
                emitToast(
                    if (fr) {
                        "Connectez Simkl dans Paramètres → Bibliothèque pour synchroniser vos favoris"
                    } else {
                        "Connect Simkl in Settings → Library to sync favorites"
                    },
                    variant = AlertToastVariant.WARNING,
                )
                return@launch
            }
            val synced = simklManager.toggleFavorite(item, add = add)
            emitToast(
                when {
                    add && synced -> if (fr) "« ${item.title} » ajouté aux favoris" else "Added \"${item.title}\" to Favorites"
                    add -> if (fr) "« ${item.title} » ajouté aux favoris (hors ligne)" else "Added \"${item.title}\" to Favorites (offline)"
                    synced -> if (fr) "« ${item.title} » retiré des favoris" else "Removed \"${item.title}\" from Favorites"
                    else -> if (fr) "« ${item.title} » retiré des favoris (hors ligne)" else "Removed \"${item.title}\" from Favorites (offline)"
                },
                variant = when {
                    add && synced -> AlertToastVariant.SUCCESS
                    add -> AlertToastVariant.WARNING
                    else -> AlertToastVariant.INFO
                },
            )
        }
    }

    // ── Cloud Version Check & In-App Update Lifecycle ────────────────────────

    private var silentUpdateStageJob: Job? = null
    private var silentStagedVersionCode: Int = 0
    private var lastForegroundUpdateCheckMs: Long = 0L

    /**
     * Triggered when Android TV (or Desktop) returns to the foreground after being backgrounded
     * (e.g., pressing Home on the Android TV remote and reopening Andromeda). Immediately checks
     * for app updates without requiring a cold restart, while never interrupting active playback
     * or an in-progress install/permission round-trip.
     */
    fun onAppReturnedToForeground() {
        syncLiveLibraryFromCloud(force = false)
        if (platformUpdater === NoOpPlatformAppUpdater) return
        val dest = _destination.value
        if (dest is AppDestination.Player || dest is AppDestination.Trailer) return
        val ui = _updateUi.value
        if (ui.modalVisible || ui.checking || ui.isBusy) return
        val now = currentTimeMillis()
        if (now - lastForegroundUpdateCheckMs < 30_000L) return
        lastForegroundUpdateCheckMs = now
        checkForUpdates(manual = false, bypassThrottle = true)
    }

    fun checkForUpdates(manual: Boolean = false, bypassThrottle: Boolean = false) {
        if (platformUpdater === NoOpPlatformAppUpdater) return
        val current = _updateUi.value
        if (current.checking || current.isBusy) return
        if (previewUpdateActive) return
        if (!manual && current.modalVisible && current.isPreviewOnly) return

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
                    isPreviewOnly = false,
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
                    val updatedPersist = store.getUpdateCheckPersistence().copy(lastAutoCheckMs = now)
                    store.saveUpdateCheckPersistence(updatedPersist)
                    if (previewUpdateActive) return@launch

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
                                availableManifest = if (_updateUi.value.isPreviewOnly) _updateUi.value.availableManifest else null,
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

                            // Silent minor desktop patches download & verify in the background and install on exit
                            // with zero update modal prompt (manual Settings checks still open the modal normally).
                            if (!manual && manifest.silent && platformUpdater.platform != UpdatePlatform.ANDROID_TV) {
                                _updateUi.value = _updateUi.value.copy(
                                    checking = false,
                                    lastCheckedMs = now,
                                    lastCheckMessage = availMsg,
                                    lastCheckIsError = false,
                                    availableManifest = manifest,
                                    targetArtifact = artifact,
                                    fallbackDownloadUrl = fallbackUrl,
                                )
                                if (silentStagedVersionCode != remoteCode && silentUpdateStageJob?.isActive != true) {
                                    silentUpdateStageJob = scope.launch {
                                        val staged = runCatching {
                                            platformUpdater.stageSilentUpdate(manifest, artifact)
                                        }.getOrDefault(false)
                                        if (staged) {
                                            silentStagedVersionCode = remoteCode
                                        }
                                    }
                                }
                                return@launch
                            }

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

    /** Dev-only: shows the compact "New Update Available" dialog with a fake manifest (nothing is downloaded). */
    private var previewUpdateActive = false

    fun previewUpdateAvailableModal() {
        previewUpdateActive = true
        updateCheckJob?.cancel()
        val current = _updateUi.value
        _updateUi.value = current.copy(
            modalVisible = true,
            isPreviewOnly = false,
            availableManifest = dev.couchplay.shared.data.update.ReleaseManifest(
                version = "99.0.0",
                versionCode = platformUpdater.installedVersionCode + 1,
            ),
            phase = UpdateInstallPhase.AVAILABLE,
            errorMessage = null,
        )
    }

    fun openAvailableUpdateModal() {
        val current = _updateUi.value
        if (current.availableManifest != null && current.targetArtifact != null) {
            _updateUi.value = current.copy(
                modalVisible = true,
                isPreviewOnly = false,
                phase = if (current.isBusy) current.phase else UpdateInstallPhase.AVAILABLE,
                errorMessage = if (current.isBusy) current.errorMessage else null,
            )
        } else {
            checkForUpdates(manual = true)
        }
    }

    private var automaticWhatsNewCode: Int? = null
    private var updateBeforeWhatsNew: AppUpdateUiState? = null

    fun openWhatsNewCarousel() {
        scope.launch { showInstalledWhatsNew(store.getUpdateCheckPersistence().lastSeenVersionCode, preview = true) }
    }

    private suspend fun showInstalledWhatsNew(lastSeenCode: Int, preview: Boolean) {
        if (platformUpdater === NoOpPlatformAppUpdater || previewUpdateActive || _updateUi.value.isBusy) return
        val installedCode = platformUpdater.installedVersionCode
        val bundled = readBundledReleaseManifest() ?: return
        val manifest = installedReleaseCarousel(
            bundled = bundled,
            installedName = platformUpdater.installedVersionName,
            installedCode = installedCode,
            lastSeenCode = lastSeenCode,
            isFrench = isUiFrench(),
            preview = preview,
        ) ?: return
        val current = _updateUi.value
        if (previewUpdateActive || current.isBusy || (!preview &&
                (current.modalVisible || _destination.value !is AppDestination.Browse))) return
        updateBeforeWhatsNew = current
        automaticWhatsNewCode = installedCode.takeUnless { preview }
        previewUpdateActive = true
        _updateUi.value = current.copy(
            modalVisible = true,
            isPreviewOnly = true,
            availableManifest = manifest,
            targetArtifact = null,
            phase = UpdateInstallPhase.AVAILABLE,
            errorMessage = null,
        )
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
        previewUpdateActive = false
        val current = _updateUi.value
        if (current.isBusy) return
        val versionCode = current.availableManifest?.effectiveVersionCode(platformUpdater.platform) ?: 0
        if (versionCode > 0) {
            sessionDismissedUpdateCode = versionCode
        }
        _updateUi.value = current.copy(
            modalVisible = false,
            isPreviewOnly = false,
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
        previewUpdateActive = false
        if (_updateUi.value.isBusy) {
            cancelUpdateDownload()
            return
        }
        val seenCode = automaticWhatsNewCode
        val previousUi = updateBeforeWhatsNew
        automaticWhatsNewCode = null
        updateBeforeWhatsNew = null
        _updateUi.value = (previousUi ?: _updateUi.value).copy(
            modalVisible = false,
            isPreviewOnly = false,
            checking = false,
            errorMessage = null,
        )
        if (seenCode != null) {
            scope.launch {
                val existing = store.getUpdateCheckPersistence()
                if (existing.lastSeenVersionCode < seenCode) {
                    store.saveUpdateCheckPersistence(existing.copy(lastSeenVersionCode = seenCode))
                }
            }
        }
    }

    /**
     * Applies an interactive opt-in choice from the redesigned Update Available carousel
     * (e.g., showing/hiding the LIVE tab or enabling/disabling Hide my IP) and records
     * the feature key so it isn't prompted redundantly after updates.
     */
    fun applyUpdateFeatureOptIn(featureKey: String, enabled: Boolean) {
        val key = featureKey.trim().lowercase()
        val cur = activeProfileState.value.preferences
        val updatedPrefs = when (key) {
            "show_live_tab" -> cur.copy(showLiveTab = enabled, updatedAtMs = currentTimeMillis())
            "hide_ip" -> cur.copy(hideIpEnabled = enabled, updatedAtMs = currentTimeMillis())
            "show_quebec_filter" -> cur.copy(showQuebecFilmsFilter = enabled, updatedAtMs = currentTimeMillis())
            "reduce_animations" -> cur.copy(reduceAnimations = enabled, updatedAtMs = currentTimeMillis())
            else -> return
        }
        scope.launch {
            store.updateUserPreferences(updatedPrefs)
            val existing = store.getUpdateCheckPersistence()
            store.saveUpdateCheckPersistence(
                existing.copy(
                    promptedOptInKeys = existing.promptedOptInKeys + key,
                ),
            )
            scheduleCloudBackup()
        }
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
        tabRouteJobs.values.flatten().forEach { it.cancel() }
        tabRouteJobs.clear()
        watchPartyClosing = true
        watchPartyHeartbeatJob?.cancel()
        watchPartyHeartbeatJob = null
        watchPartyPingJob?.cancel()
        watchPartyPingJob = null
        watchPartyDriftJob?.cancel()
        watchPartyDriftJob = null
        watchPartyReconnectJob?.cancel()
        watchPartyReconnectJob = null
        watchPartySocket?.closeNow()
        watchPartySocket = null
        watchPartyClient.close()
        updateCheckJob?.cancel()
        updateInstallJob?.cancel()
        scope.cancel()
    }
}

/**
 * Keeps only already-aired / released-today Simkl alerts for the Notification Center inbox.
 * Upcoming future episodes (e.g. airing next month) remain available in the Library's Upcoming view
 * without firing premature "New episode" notifications.
 */
internal fun filterReleasedSimklAlerts(
    notifications: List<SimklReleaseNotification>,
    todayIso: String,
): List<SimklReleaseNotification> = notifications.filter { rel ->
    rel.isReleased && (rel.airDateIso.length != 10 || rel.airDateIso <= todayIso)
}
