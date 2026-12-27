package dev.couchplay.shared.data.simkl

import dev.couchplay.shared.data.cloud.CloudSimklSecrets
import dev.couchplay.shared.data.storage.LocalProfileStore
import dev.couchplay.shared.data.storage.SyncRepository
import dev.couchplay.shared.model.EpisodeKey
import dev.couchplay.shared.model.WatchStatus
import dev.couchplay.shared.model.withoutEpisode
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.ShowWatchedHistory
import dev.couchplay.shared.model.WatchProgress
import dev.couchplay.shared.model.WatchedIndex
import dev.couchplay.shared.model.WatchedTitleRecord
import dev.couchplay.shared.platform.KeyValueSecretStore
import dev.couchplay.shared.platform.TextFileStore
import dev.couchplay.shared.platform.currentTimeMillis
import dev.couchplay.shared.platform.isoUtcFromEpochMs
import dev.couchplay.shared.platform.localDateIsoToday
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@OptIn(kotlin.time.ExperimentalTime::class)
internal fun seriesRewatchIsTooSoon(requestedAtMs: Long, lastOriginalWatch: String?): Boolean {
    val originalMs = lastOriginalWatch?.let { value ->
        runCatching { kotlin.time.Instant.parse(value).toEpochMilliseconds() }.getOrNull()
    } ?: return false
    return requestedAtMs < originalMs + 48 * 60 * 60 * 1000L
}

@Serializable
private data class ProfileSimklCache(
    val profileId: String = "",
    val shows: List<SimklWatchingShow> = emptyList(),
    val upcomingCache: Map<String, SimklUpcomingCacheEntry> = emptyMap(),
    val watched: List<MediaItem> = emptyList(),
    val watchlist: List<MediaItem> = emptyList(),
    val watchingItems: List<MediaItem> = emptyList(),
    val dropped: List<MediaItem> = emptyList(),
    val upcoming: List<MediaItem> = emptyList(),
    val trackedUpcomingCandidates: List<SimklTrackedItem> = emptyList(),
    val lastWatchingCalendarCheckAtMs: Long = 0L,
    val favoriteMovies: List<MediaItem> = emptyList(),
    val favoriteShows: List<MediaItem> = emptyList(),
    val collection: List<MediaItem> = emptyList(),
    val customLists: List<SimklCustomList> = emptyList(),
    val episodesCount: Int = 0,
    val stats: SimklUserStats = SimklUserStats(),
    val recMovies: List<MediaItem> = emptyList(),
    val recShows: List<MediaItem> = emptyList(),
    val showHistories: List<ShowWatchedHistory> = emptyList(),
    val lastSyncedAtMs: Long = 0L,
    val lastListsSyncedAtMs: Long = 0L,
    val lastRecsSyncedAtMs: Long = 0L,
    val lastActivities: SimklActivitiesSnapshot = SimklActivitiesSnapshot(),
    val cachedUserId: Long = 0L,
    val movieRewatchesLoaded: Boolean = false,
    val seriesRewatches: List<SimklSeriesRewatch> = emptyList(),
    val seriesRewatchesLoaded: Boolean = false,
)

enum class SimklSyncStatus {
    IDLE,
    SYNCING,
    AUTH_EXPIRED,
    RATE_LIMITED,
    ERROR,
}

data class SimklAuthUiState(
    val polling: Boolean = false,
    val requesting: Boolean = false,
    val userCode: String = "",
    val verificationUri: String = SimklClient.DEFAULT_PIN_URL,
    val verificationUriComplete: String = "",
    val expiresAtMs: Long = 0L,
    val statusMessage: String = "",
    val isError: Boolean = false,
) {
    val qrTargetUrl: String
        get() = verificationUriComplete.ifBlank { verificationUri.ifBlank { SimklClient.DEFAULT_PIN_URL } }
}

class SimklManager(
    private val syncRepository: SyncRepository,
    private val secretStore: KeyValueSecretStore,
    private val watchingCacheStore: TextFileStore,
    private val client: SimklClient = SimklClient(),
    pendingFile: TextFileStore = dev.couchplay.shared.platform.InMemoryFileStore(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _authUi = MutableStateFlow(SimklAuthUiState())
    val authUi: StateFlow<SimklAuthUiState> = _authUi.asStateFlow()

    private val _watchingShows = MutableStateFlow<List<SimklWatchingShow>>(emptyList())
    val watchingShows: StateFlow<List<SimklWatchingShow>> = _watchingShows.asStateFlow()

    private val _planToWatch = MutableStateFlow(SimklPlanToWatch())
    val planToWatch: StateFlow<SimklPlanToWatch> = _planToWatch.asStateFlow()

    private val _releaseNotifications = MutableStateFlow<List<SimklReleaseNotification>>(emptyList())
    val releaseNotifications: StateFlow<List<SimklReleaseNotification>> = _releaseNotifications.asStateFlow()

    private val _readNotificationIds = MutableStateFlow<Set<String>>(emptySet())
    val readNotificationIds: StateFlow<Set<String>> = _readNotificationIds.asStateFlow()

    private val _completedWatchedIndex = MutableStateFlow(WatchedIndex.EMPTY)
    val completedWatchedIndex: StateFlow<WatchedIndex> = _completedWatchedIndex.asStateFlow()

    private val _userStats = MutableStateFlow(SimklUserStats())
    val userStats: StateFlow<SimklUserStats> = _userStats.asStateFlow()

    private val _libraryBundle = MutableStateFlow(SimklLibraryBundle())
    val libraryBundle: StateFlow<SimklLibraryBundle> = _libraryBundle.asStateFlow()

    private val _recommendations = MutableStateFlow(SimklRecommendations())
    val recommendations: StateFlow<SimklRecommendations> = _recommendations.asStateFlow()

    private val _syncStatus = MutableStateFlow(SimklSyncStatus.IDLE)
    val syncStatus: StateFlow<SimklSyncStatus> = _syncStatus.asStateFlow()

    private val _syncErrorMessage = MutableStateFlow<String?>(null)
    val syncErrorMessage: StateFlow<String?> = _syncErrorMessage.asStateFlow()

    private var recommendationShuffleNonce = ((currentTimeMillis() / 1000L).toInt() and 0x7FFF)
    private val recentlyShownRecommendationKeys = LinkedHashSet<String>()
    private var rateLimitUntilMs = 0L
    private val syncLock = kotlinx.coroutines.sync.Mutex()
    private val openingChecks = mutableSetOf<Pair<String, String>>()

    private var pollJob: Job? = null
    private var metaEnrichJob: Job? = null
    private var upcomingResolveJob: Job? = null
    private var retryFlushJob: Job? = null
    private val dedupeMap = HashMap<String, Long>()
    internal val pendingHistory = PendingHistoryStore(pendingFile)
    private val historyLock = kotlinx.coroutines.sync.Mutex()
    private val attemptedMovieHistoryBootstrap = mutableSetOf<String>()
    private fun pendingRows() = pendingHistory.forProfile(activeProfileId(), syncRepository.activeProfileState.value.simkl.username)
    private fun resumePendingWrites() {
        val rows = pendingRows()
        if (rows.isEmpty()) return
        rateLimitUntilMs = maxOf(rateLimitUntilMs, rows.maxOf { it.retryAt })
        scheduleRetryQueueFlush()
    }

    /** Optional hook invoked after Simkl config or tokens change so cloud backup stays current. */
    var onStateChanged: (() -> Unit)? = null

    init {
        hydrateFromCacheForActiveProfile()
        resumePendingWrites()
    }

    private fun keyClientId(profileId: String) = "simkl_${profileId}_client_id"
    private fun keyAccessToken(profileId: String) = "simkl_${profileId}_access"
    private fun keyRefreshToken(profileId: String) = "simkl_${profileId}_refresh"
    private fun keyExpiresAt(profileId: String) = "simkl_${profileId}_expires_at"

    private fun activeProfileId(): String = syncRepository.activeProfileState.value.profile.id

    fun getClientId(profileId: String = activeProfileId()): String =
        secretStore.getSecret(keyClientId(profileId))

    fun hasAccessToken(profileId: String = activeProfileId()): Boolean =
        secretStore.getSecret(keyAccessToken(profileId)).isNotBlank()

    fun clearCacheForProfile(profileId: String) {
        val current = runCatching {
            watchingCacheStore.readText()?.let { json.decodeFromString<ProfileSimklCache>(it) }
        }.getOrNull()
        if (current != null && current.profileId == profileId) {
            runCatching { watchingCacheStore.writeText("") }
        }
    }

    private fun hydrateFromCacheForActiveProfile() {
        val cfg = syncRepository.activeProfileState.value.simkl
        if (!cfg.connected) return
        val cached = loadProfileCache()
        if (cached.profileId != activeProfileId()) return
        val hasAnyLibrary = cached.watched.isNotEmpty() ||
            cached.watchlist.isNotEmpty() ||
            cached.watchingItems.isNotEmpty() ||
            cached.favoriteMovies.isNotEmpty() ||
            cached.favoriteShows.isNotEmpty() ||
            cached.customLists.isNotEmpty() ||
            cached.shows.isNotEmpty()
        if (!hasAnyLibrary) return
        _watchingShows.value = cached.shows
        _userStats.value = cached.stats
        val bundle = SimklLibraryBundle(
            watched = cached.watched,
            movieRewatchesLoaded = cached.movieRewatchesLoaded,
            seriesRewatches = cached.seriesRewatches,
            watchlist = cached.watchlist,
            watching = cached.watchingItems,
            dropped = cached.dropped,
            upcoming = client.restoreWatchingSchedule(cached.shows, cached.watchingItems, cached.upcoming, cached.upcomingCache),
            trackedUpcomingCandidates = cached.trackedUpcomingCandidates.ifEmpty {
                cached.shows.map { show ->
                    val item = cached.watchingItems.firstOrNull { it.sameSeries(show.toMediaItem()) } ?: show.toMediaItem()
                    SimklTrackedItem("watching", watchedEpisodes = show.watchedEpisodesCount, item = item)
                }
            },
            favoriteMovies = cached.favoriteMovies,
            favoriteShows = cached.favoriteShows,
            collection = cached.collection,
            customLists = cached.customLists,
            episodesCount = cached.episodesCount,
        )
        _libraryBundle.value = bundle
        _planToWatch.value = SimklPlanToWatch(
            movies = cached.watchlist.filter { it.type == MediaType.MOVIE },
            shows = cached.watchlist.filter { it.type == MediaType.SERIES },
        )
        _completedWatchedIndex.value = client.buildDefensiveWatchedIndex(
            base = WatchedIndex.EMPTY,
            library = bundle,
            watchingShows = cached.shows,
            showHistories = cached.showHistories,
        )
        if (cached.recMovies.isNotEmpty() || cached.recShows.isNotEmpty()) {
            _recommendations.value = SimklRecommendations(
                movies = cached.recMovies,
                shows = cached.recShows,
            )
        }
    }

    fun exportSecretsForProfile(profileId: String = activeProfileId()): CloudSimklSecrets =
        CloudSimklSecrets(
            clientId = secretStore.getSecret(keyClientId(profileId)),
            accessToken = secretStore.getSecret(keyAccessToken(profileId)),
            refreshToken = secretStore.getSecret(keyRefreshToken(profileId)),
            expiresAt = secretStore.getSecret(keyExpiresAt(profileId)),
        )

    fun importSecretsForProfile(profileId: String, secrets: CloudSimklSecrets) {
        if (secrets.clientId.isNotBlank()) secretStore.putSecret(keyClientId(profileId), secrets.clientId)
        if (secrets.accessToken.isNotBlank()) secretStore.putSecret(keyAccessToken(profileId), secrets.accessToken)
        if (secrets.refreshToken.isNotBlank()) secretStore.putSecret(keyRefreshToken(profileId), secrets.refreshToken)
        if (secrets.expiresAt.isNotBlank()) secretStore.putSecret(keyExpiresAt(profileId), secrets.expiresAt)
    }

    suspend fun saveClientId(clientId: String) {
        val pid = activeProfileId()
        val clean = SimklClient.sanitizeClientId(clientId)
        secretStore.putSecret(keyClientId(pid), clean)
        val cur = syncRepository.activeProfileState.value.simkl
        syncRepository.updateSimklConfig(
            cur.copy(
                clientIdStored = clean.isNotEmpty(),
                enabled = if (clean.isNotEmpty()) true else cur.enabled,
            ),
        )
        onStateChanged?.invoke()
    }

    /**
     * Immediately resets in-memory Simkl auth & shelf state whenever the user switches
     * or creates a profile so data from one profile never bleeds into another.
     */
    fun onActiveProfileChanged() {
        cancelDeviceSignIn()
        metaEnrichJob?.cancel()
        metaEnrichJob = null
        upcomingResolveJob?.cancel()
        upcomingResolveJob = null
        retryFlushJob?.cancel()
        retryFlushJob = null
        dedupeMap.clear()
        rateLimitUntilMs = 0L
        openingChecks.clear()
        _syncStatus.value = SimklSyncStatus.IDLE
        _syncErrorMessage.value = null
        _watchingShows.value = emptyList()
        _planToWatch.value = SimklPlanToWatch()
        _releaseNotifications.value = emptyList()
        _readNotificationIds.value = emptySet()
        _completedWatchedIndex.value = WatchedIndex.EMPTY
        _userStats.value = SimklUserStats()
        _libraryBundle.value = SimklLibraryBundle()
        _recommendations.value = SimklRecommendations()
        hydrateFromCacheForActiveProfile()
        resumePendingWrites()
    }

    suspend fun setSimklEnabled(enabled: Boolean) {
        val cur = syncRepository.activeProfileState.value.simkl
        syncRepository.updateSimklConfig(cur.copy(enabled = enabled))
        onStateChanged?.invoke()
    }

    suspend fun updateSimklPrefs(autoMark: Boolean, thresholdPct: Int, autoDismissSec: Int) {
        val cur = syncRepository.activeProfileState.value.simkl
        syncRepository.updateSimklConfig(
            cur.copy(
                autoMark = autoMark,
                thresholdPct = thresholdPct.coerceIn(50, 98),
                autoDismissSec = autoDismissSec.coerceIn(8, 60),
            ),
        )
        onStateChanged?.invoke()
    }

    fun startDeviceSignIn(overrideClientId: String? = null) {
        pollJob?.cancel()
        val pid = activeProfileId()
        val cid = overrideClientId
            ?.let(SimklClient::sanitizeClientId)
            ?.takeIf { it.isNotEmpty() }
            ?: SimklClient.sanitizeClientId(getClientId(pid))
        pollJob = scope.launch {
            _authUi.value = SimklAuthUiState(
                polling = true,
                requesting = true,
                statusMessage = "Requesting Simkl PIN...",
            )
            val session = client.startDeviceAuth(cid)
            if (session.error.isNotEmpty()) {
                _authUi.value = SimklAuthUiState(
                    polling = false,
                    requesting = false,
                    statusMessage = session.error,
                    isError = true,
                )
                return@launch
            }
            _authUi.value = SimklAuthUiState(
                polling = true,
                requesting = false,
                userCode = session.userCode,
                verificationUri = session.verificationUri,
                verificationUriComplete = session.verificationUriComplete,
                expiresAtMs = session.expiresAtMs,
                statusMessage = "Scan the QR code or enter code at ${session.verificationUri}",
            )
            var intervalMs = session.intervalSec * 1000L
            while (isActive && currentTimeMillis() < session.expiresAtMs) {
                delay(intervalMs)
                val poll = client.pollDeviceToken(
                    clientId = cid,
                    deviceCode = session.deviceCode,
                    isLegacyV1 = session.isLegacyV1,
                )
                when (poll.status) {
                    SimklPollStatus.SUCCESS -> {
                        saveTokens(pid, poll.accessToken, poll.refreshToken, poll.expiresInSec)
                        val account = client.fetchAccountSettings(cid, poll.accessToken)
                        val uname = account?.username.orEmpty()
                        val cur = syncRepository.activeProfileState.value.simkl
                        syncRepository.updateSimklConfig(
                            cur.copy(
                                enabled = true,
                                connected = true,
                                clientIdStored = true,
                                username = uname,
                                accountPlan = account?.plan,
                            ),
                        )
                        syncWatchingNow(forceRefreshUpcoming = true)
                        onStateChanged?.invoke()
                        _authUi.value = SimklAuthUiState(
                            polling = false,
                            requesting = false,
                            statusMessage = if (uname.isNotEmpty()) "Connected as $uname" else "Connected to Simkl!",
                            isError = false,
                        )
                        return@launch
                    }
                    SimklPollStatus.PENDING -> _authUi.value = _authUi.value.copy(
                        requesting = false,
                        statusMessage = poll.message,
                        isError = false,
                    )
                    SimklPollStatus.SLOW_DOWN -> {
                        intervalMs += 5000L
                        _authUi.value = _authUi.value.copy(
                            requesting = false,
                            statusMessage = poll.message,
                            isError = false,
                        )
                    }
                    SimklPollStatus.DENIED, SimklPollStatus.EXPIRED, SimklPollStatus.ERROR -> {
                        _authUi.value = SimklAuthUiState(
                            polling = false,
                            requesting = false,
                            statusMessage = poll.message,
                            isError = true,
                        )
                        return@launch
                    }
                }
            }
            _authUi.value = SimklAuthUiState(
                polling = false,
                requesting = false,
                statusMessage = "PIN expired. Generate a new code.",
                isError = true,
            )
        }
    }

    fun cancelDeviceSignIn() {
        pollJob?.cancel()
        pollJob = null
        _authUi.value = SimklAuthUiState()
    }

    suspend fun disconnect() {
        cancelDeviceSignIn()
        metaEnrichJob?.cancel()
        metaEnrichJob = null
        upcomingResolveJob?.cancel()
        upcomingResolveJob = null
        retryFlushJob?.cancel()
        retryFlushJob = null
        val pid = activeProfileId()
        val cid = getClientId(pid)
        val tok = secretStore.getSecret(keyRefreshToken(pid)).ifBlank {
            secretStore.getSecret(keyAccessToken(pid))
        }
        client.revokeToken(cid, tok)
        secretStore.removeSecret(keyAccessToken(pid))
        secretStore.removeSecret(keyRefreshToken(pid))
        secretStore.removeSecret(keyExpiresAt(pid))
        clearCacheForProfile(pid)
        val cur = syncRepository.activeProfileState.value.simkl
        syncRepository.updateSimklConfig(
            cur.copy(connected = false, username = "", localWatchedBackfilledAtMs = 0L),
        )
        _watchingShows.value = emptyList()
        _planToWatch.value = SimklPlanToWatch()
        _releaseNotifications.value = emptyList()
        _readNotificationIds.value = emptySet()
        _completedWatchedIndex.value = WatchedIndex.EMPTY
        _userStats.value = SimklUserStats()
        _libraryBundle.value = SimklLibraryBundle()
        _recommendations.value = SimklRecommendations()
        onStateChanged?.invoke()
    }

    private fun recordShownRecommendations(recs: SimklRecommendations) {
        for (item in recs.combined) {
            val key = "${item.type}:${item.canonicalKey()}"
            recentlyShownRecommendationKeys.remove(key)
            recentlyShownRecommendationKeys.add(key)
        }
        while (recentlyShownRecommendationKeys.size > 120) {
            val first = recentlyShownRecommendationKeys.firstOrNull() ?: break
            recentlyShownRecommendationKeys.remove(first)
        }
    }

    fun reshuffleRecommendations() {
        val cfg = syncRepository.activeProfileState.value.simkl
        if (!cfg.connected) return
        recommendationShuffleNonce++
        scope.launch {
            val pid = activeProfileId()
            val cid = getClientId(pid)
            val at = ensureFreshToken(pid) ?: return@launch
            val freshRecs = client.fetchPersonalizedRecommendations(
                clientId = cid,
                accessToken = at,
                watchingShows = _watchingShows.value,
                library = _libraryBundle.value,
                watchedIndex = _completedWatchedIndex.value,
                shuffleNonce = recommendationShuffleNonce,
                recentlyShownKeys = recentlyShownRecommendationKeys.toSet(),
            )
            recordShownRecommendations(freshRecs)
            _recommendations.value = freshRecs
        }
    }

    suspend fun syncWatchingNow(forceRefreshUpcoming: Boolean = false, checkOnOpen: Boolean = false): Int {
        val pid = activeProfileId()
        return syncLock.withLock {
            if (pid != activeProfileId()) return@withLock 0
            val count = syncWatching(pid, forceRefreshUpcoming, checkOnOpen)
            if (checkOnOpen && pid == activeProfileId() && syncRepository.activeProfileState.value.simkl.connected) {
                refreshMissingWatchingSchedule(pid, currentTimeMillis())
            }
            count
        }
    }

    private suspend fun syncWatching(pid: String, forceRefreshUpcoming: Boolean, checkOnOpen: Boolean): Int {
        val cfg = syncRepository.activeProfileState.value.simkl
        if (!cfg.connected) {
            _syncStatus.value = SimklSyncStatus.IDLE
            _syncErrorMessage.value = null
            _watchingShows.value = emptyList()
            _planToWatch.value = SimklPlanToWatch()
            _releaseNotifications.value = emptyList()
            _completedWatchedIndex.value = WatchedIndex.EMPTY
            _userStats.value = SimklUserStats()
            _libraryBundle.value = SimklLibraryBundle()
            _recommendations.value = SimklRecommendations()
            return 0
        }
        // Honor backoff before refreshing credentials or querying activity.
        val nowMs = currentTimeMillis()
        if (rateLimitUntilMs > nowMs) {
            _syncStatus.value = SimklSyncStatus.RATE_LIMITED
            return _watchingShows.value.count { it.hasUnwatchedEpisodes }
        }
        val preCache = loadProfileCache()
        val hasHydratedData = _watchingShows.value.isNotEmpty() ||
            _libraryBundle.value.watched.isNotEmpty() ||
            _libraryBundle.value.watchlist.isNotEmpty()
        val rewatchHistoryLoaded = preCache.movieRewatchesLoaded && preCache.seriesRewatchesLoaded
        val firstMovieHistorySync = !rewatchHistoryLoaded &&
            "$pid:${cfg.username}" !in attemptedMovieHistoryBootstrap
        val account = pid to cfg.username
        val openingCheck = checkOnOpen && account !in openingChecks
        val cooldown = if (openingCheck) OPENING_SYNC_COOLDOWN_MS else AUTO_SYNC_COOLDOWN_MS
        val reuseCache = !forceRefreshUpcoming && hasHydratedData && !firstMovieHistorySync &&
            preCache.lastSyncedAtMs > 0L && (nowMs - preCache.lastSyncedAtMs) in 0 until cooldown
        val hasPendingWrites = pendingRows().isNotEmpty()
        if (reuseCache && !hasPendingWrites) {
            if (openingCheck) openingChecks.add(account)
            return _watchingShows.value.count { it.hasUnwatchedEpisodes }
        }

        val cid = getClientId(pid)
        var at = ensureFreshToken(pid)
        if (pid != activeProfileId()) return 0
        if (cid.isBlank() || at.isNullOrBlank()) {
            _syncStatus.value = SimklSyncStatus.AUTH_EXPIRED
            _syncErrorMessage.value = "Simkl session expired — Reconnect"
            return _watchingShows.value.count { it.hasUnwatchedEpisodes }
        }
        if (reuseCache) {
            if (openingCheck) openingChecks.add(account)
            flushRetryQueue(cid, at)
            return _watchingShows.value.count { it.hasUnwatchedEpisodes }
        }

        if (firstMovieHistorySync) attemptedMovieHistoryBootstrap.add("$pid:${cfg.username}")
        _syncStatus.value = SimklSyncStatus.SYNCING
        _syncErrorMessage.value = null
        try {
            val prevActivities = preCache.lastActivities
            val prevLibrary = _libraryBundle.value
            val prevStats = _userStats.value
            val prevWatchingShows = _watchingShows.value
            val prevPlanToWatch = _planToWatch.value
            val prevShowHistories = _completedWatchedIndex.value.showHistories.ifEmpty { preCache.showHistories }

            // Phase 1 / Phase 2 Gate: Always check lightweight /sync/activities before /sync/all-items
            var actRes = client.fetchActivities(cid, at)
            if (actRes.authExpired) {
                val rt = secretStore.getSecret(keyRefreshToken(pid))
                if (rt.isNotBlank()) {
                    val refreshed = client.refreshAccessToken(cid, rt)
                    if (refreshed.status == SimklPollStatus.SUCCESS && refreshed.accessToken.isNotBlank()) {
                        saveTokens(pid, refreshed.accessToken, refreshed.refreshToken, refreshed.expiresInSec)
                        at = refreshed.accessToken
                        actRes = client.fetchActivities(cid, at)
                    }
                }
            }
            if (actRes.authExpired) {
                _syncStatus.value = SimklSyncStatus.AUTH_EXPIRED
                _syncErrorMessage.value = "Simkl session expired — Reconnect"
                return _watchingShows.value.count { it.hasUnwatchedEpisodes }
            }
            if (actRes.rateLimited) {
                val minBackoff = if (actRes.isDailyQuotaExceeded) 900L else 60L
                val backoffMs = actRes.retryAfterSec.coerceAtLeast(minBackoff) * 1000L
                rateLimitUntilMs = currentTimeMillis() + backoffMs
                _syncStatus.value = SimklSyncStatus.RATE_LIMITED
                val mins = ((actRes.retryAfterSec + 59L) / 60L).coerceAtLeast(1L)
                _syncErrorMessage.value = if (actRes.isDailyQuotaExceeded) {
                    "Simkl daily API limit reached — retry later"
                } else {
                    "Simkl API limit reached — retry in ~${mins}m"
                }
                return _watchingShows.value.count { it.hasUnwatchedEpisodes }
            }
            if (!actRes.success) {
                _syncStatus.value = SimklSyncStatus.ERROR
                _syncErrorMessage.value = actRes.errorMessage.ifBlank { "Unable to reach Simkl" }
                return _watchingShows.value.count { it.hasUnwatchedEpisodes }
            }

            if (pid != activeProfileId()) return 0
            val nowActivities = actRes.snapshot
            val effectiveToken = at!!

            // Zero-change short-circuit: nothing moved since last snapshot
            if (!forceRefreshUpcoming && hasHydratedData && rewatchHistoryLoaded &&
                !prevActivities.isEmpty &&
                nowActivities.all == prevActivities.all
            ) {
                rateLimitUntilMs = 0L
                _syncStatus.value = SimklSyncStatus.IDLE
                _syncErrorMessage.value = null
                saveProfileCache(
                    shows = prevWatchingShows,
                    upcomingCache = preCache.upcomingCache,
                    library = prevLibrary,
                    stats = prevStats,
                    recs = _recommendations.value,
                    showHistories = prevShowHistories,
                    lastSyncedAtMs = currentTimeMillis(),
                    lastActivities = prevActivities,
                )
                if (pendingRows().isNotEmpty()) {
                    flushRetryQueue(cid, effectiveToken)
                }
                openingChecks.add(account)
                return prevWatchingShows.count { it.hasUnwatchedEpisodes }
            }

            val needWatchlistSync = !hasHydratedData || !rewatchHistoryLoaded ||
                forceRefreshUpcoming ||
                prevActivities.isEmpty ||
                nowActivities.hasWatchlistChangesSince(prevActivities)

            var unified = if (needWatchlistSync) {
                val useDelta = hasHydratedData && rewatchHistoryLoaded && !forceRefreshUpcoming && !prevActivities.isEmpty &&
                    prevActivities.all.isNotBlank() && !nowActivities.hasRemovedItemsSince(prevActivities)
                var rawUnified = client.fetchUnifiedAllItems(
                    cid,
                    effectiveToken,
                    dateFromIso = if (useDelta) prevActivities.all else null,
                )
                if (rawUnified.authExpired) {
                    val rt = secretStore.getSecret(keyRefreshToken(pid))
                    if (rt.isNotBlank()) {
                        val refreshed = client.refreshAccessToken(cid, rt)
                        if (refreshed.status == SimklPollStatus.SUCCESS && refreshed.accessToken.isNotBlank()) {
                            saveTokens(pid, refreshed.accessToken, refreshed.refreshToken, refreshed.expiresInSec)
                            at = refreshed.accessToken
                            rawUnified = client.fetchUnifiedAllItems(
                                cid,
                                at!!,
                                dateFromIso = if (useDelta) prevActivities.all else null,
                            )
                        }
                    }
                }
                if (rawUnified.authExpired) {
                    _syncStatus.value = SimklSyncStatus.AUTH_EXPIRED
                    _syncErrorMessage.value = "Simkl session expired — Reconnect"
                    return _watchingShows.value.count { it.hasUnwatchedEpisodes }
                }
                if (rawUnified.rateLimited) {
                    val minBackoff = if (rawUnified.isDailyQuotaExceeded) 900L else 60L
                    val backoffMs = rawUnified.retryAfterSec.coerceAtLeast(minBackoff) * 1000L
                    rateLimitUntilMs = currentTimeMillis() + backoffMs
                    _syncStatus.value = SimklSyncStatus.RATE_LIMITED
                    val mins = ((rawUnified.retryAfterSec + 59L) / 60L).coerceAtLeast(1L)
                    _syncErrorMessage.value = if (rawUnified.isDailyQuotaExceeded) {
                        "Simkl daily API limit reached — retry later"
                    } else {
                        "Simkl API limit reached — retry in ~${mins}m"
                    }
                    // Preserve cached library data rather than wiping it!
                    return _watchingShows.value.count { it.hasUnwatchedEpisodes }
                }
                if (!rawUnified.success) {
                    _syncStatus.value = SimklSyncStatus.ERROR
                    _syncErrorMessage.value = rawUnified.errorMessage.ifBlank { "Unable to reach Simkl" }
                    return _watchingShows.value.count { it.hasUnwatchedEpisodes }
                }
                if (useDelta) {
                    client.mergeUnifiedDelta(
                        prevWatchingShows = prevWatchingShows,
                        prevPlanToWatch = prevPlanToWatch,
                        prevLibrary = prevLibrary,
                        prevShowHistories = prevShowHistories,
                        delta = rawUnified,
                    )
                } else {
                    rawUnified
                }
            } else {
                // Only custom lists / favorites / settings changed — zero /sync/all-items calls!
                SimklUnifiedSyncResult(
                    success = true,
                    httpStatus = 200,
                    watchingShows = prevWatchingShows,
                    planToWatch = prevPlanToWatch,
                    completedIndex = _completedWatchedIndex.value,
                    library = prevLibrary,
                    showWatchedHistories = prevShowHistories,
                )
            }

            rateLimitUntilMs = 0L
            val activeToken = at!!
            var shows = unified.watchingShows
            var ptw = unified.planToWatch
            var completedIndex = unified.completedIndex
            val needsEpisodeFallback = needWatchlistSync &&
                shows.any { it.watchedEpisodesCount > 0 } &&
                unified.showWatchedHistories.all { it.watchedEpisodes.isEmpty() }
            var showHistories = if (needsEpisodeFallback) {
                val fetched = runCatching {
                    client.fetchShowsEpisodeHistory(cid, activeToken)
                }.getOrDefault(emptyList())
                WatchedIndex.mergeShowHistories(unified.showWatchedHistories, fetched)
            } else {
                unified.showWatchedHistories
            }

            // One-time backfill of any movies, whole TV shows, or episodes marked watched locally before connecting Simkl.
            if (syncRepository.activeProfileState.value.simkl.localWatchedBackfilledAtMs <= 0L) {
                val initialCaughtUpRecords = shows
                    .filter { !it.hasUnwatchedEpisodes && it.watchedEpisodesCount > 0 }
                    .map { s ->
                        WatchedTitleRecord(
                            type = MediaType.SERIES,
                            title = s.title,
                            year = s.year.takeIf { it > 1900 },
                            imdbId = s.imdbId,
                            tmdbId = s.tmdbId,
                            simklId = s.simklId.takeIf { it > 0L },
                            canonicalId = s.imdbId ?: "simkl_${s.simklId}",
                        )
                    }
                val initialWatchedIndex = client.buildDefensiveWatchedIndex(
                    base = completedIndex + WatchedIndex.fromRecords(initialCaughtUpRecords),
                    library = unified.library,
                    watchingShows = shows,
                    showHistories = showHistories,
                )
                val pushedCount = backfillLocalWatchedToSimkl(cid, activeToken, initialWatchedIndex, shows)
                if (pushedCount > 0) {
                    val refreshed = client.fetchUnifiedAllItems(cid, activeToken, dateFromIso = null)
                    if (refreshed.success) {
                        unified = refreshed
                        shows = unified.watchingShows
                        ptw = unified.planToWatch
                        completedIndex = unified.completedIndex
                        val refreshedNeedsEpFallback = shows.any { it.watchedEpisodesCount > 0 } &&
                            unified.showWatchedHistories.all { it.watchedEpisodes.isEmpty() }
                        showHistories = if (refreshedNeedsEpFallback) {
                            val fetched = runCatching {
                                client.fetchShowsEpisodeHistory(cid, activeToken)
                            }.getOrDefault(emptyList())
                            WatchedIndex.mergeShowHistories(unified.showWatchedHistories, fetched)
                        } else {
                            unified.showWatchedHistories
                        }
                    }
                }
            }

            // Stats are manual-only per Simkl API guidelines; Favorites & Custom Lists gate on activities timestamps & run sequentially.
            val needStats = forceRefreshUpcoming
            val needFavorites = forceRefreshUpcoming ||
                (prevLibrary.favoriteMovies.isEmpty() && prevLibrary.favoriteShows.isEmpty() && preCache.lastListsSyncedAtMs <= 0L) ||
                nowActivities.hasFavoritesChangedSince(prevActivities)
            val needOwnedLists = forceRefreshUpcoming ||
                (prevLibrary.customLists.none { it.isOwnedByUser } && preCache.lastListsSyncedAtMs <= 0L) ||
                nowActivities.hasCustomListsChangedSince(prevActivities)
            val manualRefs = syncRepository.activeProfileState.value.preferences.addedSimklLists
            val needManualLists = manualRefs.isNotEmpty() && (
                forceRefreshUpcoming ||
                    preCache.lastListsSyncedAtMs <= 0L ||
                    (nowMs - preCache.lastListsSyncedAtMs) >= LISTS_SYNC_COOLDOWN_MS
                )

            val shouldResolveUserId = nowActivities.hasSettingsChangedSince(prevActivities) ||
                (needStats || needFavorites || needOwnedLists) && preCache.cachedUserId <= 0L
            val effectiveUserId = if (shouldResolveUserId) {
                val account = client.fetchAccountSettings(cid, activeToken)
                if (activeProfileId() == pid && account?.plan != null) {
                    val current = syncRepository.activeProfileState.value.simkl
                    if (current.accountPlan != account.plan) syncRepository.updateSimklConfig(current.copy(accountPlan = account.plan))
                }
                account?.userId ?: preCache.cachedUserId.takeIf { it > 0L }
            } else {
                preCache.cachedUserId.takeIf { it > 0L }
            }

            val stats = if (needStats) {
                runCatching { client.fetchUserStats(cid, activeToken, effectiveUserId) }.getOrDefault(SimklUserStats())
            } else {
                prevStats
            }
            val favPair = if (needFavorites) {
                runCatching { client.fetchRealFavoritesLists(cid, activeToken, effectiveUserId) }
                    .getOrDefault(emptyList<MediaItem>() to emptyList())
            } else {
                prevLibrary.favoriteMovies to prevLibrary.favoriteShows
            }
            val fetchedOwnedLists = if (needOwnedLists) {
                runCatching {
                    client.fetchUserCustomLists(
                        cid,
                        activeToken,
                        knownUserId = effectiveUserId,
                        existingLists = prevLibrary.customLists,
                    )
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val fetchedManualLists = if (needManualLists) {
                manualRefs.mapNotNull { ref ->
                    runCatching {
                        client.fetchCustomListById(
                            listId = ref.listId,
                            sourceUrl = ref.sourceUrl,
                            clientId = cid,
                            accessToken = activeToken,
                            fallbackName = ref.title,
                            isOwnedByUser = false,
                            isManuallyAdded = true,
                        ).list
                    }.getOrNull()
                }
            } else {
                emptyList()
            }
            val nextListsSyncedAtMs = if (needFavorites || needOwnedLists || needManualLists) {
                currentTimeMillis()
            } else {
                preCache.lastListsSyncedAtMs
            }
            val effectiveStats = if (stats.moviesWatched > 0 || stats.episodesWatched > 0 || stats.totalHoursWatched > 0) {
                stats
            } else if (prevStats.moviesWatched > 0 || prevStats.episodesWatched > 0) {
                prevStats
            } else {
                SimklUserStats(
                    moviesWatched = unified.library.watched.count { it.type == MediaType.MOVIE },
                    episodesWatched = unified.library.episodesCount,
                    totalHoursWatched = 0,
                )
            }
            val favMovies = favPair.first.ifEmpty { prevLibrary.favoriteMovies }
            val favShows = favPair.second.ifEmpty { prevLibrary.favoriteShows }
            val mergedCustomLists = if (needOwnedLists || needManualLists) {
                mergeCustomLists(
                    owned = if (needOwnedLists) fetchedOwnedLists else prevLibrary.customLists.filter { it.isOwnedByUser },
                    manual = if (needManualLists) fetchedManualLists else prevLibrary.customLists.filter { !it.isOwnedByUser },
                    previous = prevLibrary.customLists,
                    manualRefIds = manualRefs.map { it.listId }.toSet(),
                )
            } else {
                prevLibrary.customLists
            }
            val library = unified.library.copy(
                favoriteMovies = favMovies,
                favoriteShows = favShows,
                customLists = mergedCustomLists,
            )
            _userStats.value = effectiveStats

            val caughtUpRecords = shows
                .filter { !it.hasUnwatchedEpisodes && it.watchedEpisodesCount > 0 }
                .map { s ->
                    WatchedTitleRecord(
                        type = MediaType.SERIES,
                        title = s.title,
                        year = s.year.takeIf { it > 1900 },
                        imdbId = s.imdbId,
                        tmdbId = s.tmdbId,
                        simklId = s.simklId.takeIf { it > 0L },
                        canonicalId = s.imdbId ?: "simkl_${s.simklId}",
                    )
                }
            val fullWatchedIndex = client.buildDefensiveWatchedIndex(
                base = completedIndex + WatchedIndex.fromRecords(caughtUpRecords),
                library = library,
                watchingShows = shows,
                showHistories = showHistories,
            )
            _completedWatchedIndex.value = fullWatchedIndex
            _watchingShows.value = shows

            val savedCache = loadProfileCache()

            val calBundle = client.syncCalendarsForUserLists(shows, ptw, library.watchlist)
            val enrichedWatchlist = calBundle.enrichedWatchlist.ifEmpty { library.watchlist }
            val calWatchlistByKey = enrichedWatchlist.associateBy { "${it.type}:${it.canonicalKey()}" }
            val mergedCandidates = library.trackedUpcomingCandidates.map { cand ->
                val calMatch = calWatchlistByKey["${cand.item.type}:${cand.item.canonicalKey()}"]
                if (calMatch != null && cand.item.type == MediaType.MOVIE && cand.item.releaseDate == null && calMatch.releaseDate != null) {
                    cand.copy(
                        item = cand.item.copy(
                            releaseDate = calMatch.releaseDate,
                            isUnreleased = calMatch.isUnreleased || cand.item.isUnreleased,
                            imdbId = cand.item.imdbId ?: calMatch.imdbId,
                            tmdbId = cand.item.tmdbId ?: calMatch.tmdbId,
                        ),
                    )
                } else {
                    cand
                }
            }
            val today = localDateIsoToday()
            val retainedWatchingSchedule = prevLibrary.upcoming.filter { item ->
                item.releaseDate.orEmpty() >= today && shows.any { it.toMediaItem().sameSeries(item) }
            }
            val cachedUpcoming = client.mergeWatchingSchedule(
                retainedWatchingSchedule,
                client.applyCachedUpcomingResolutions(mergedCandidates, savedCache.upcomingCache, today),
            )
            // A write can finish while the normal sync is reading data. Preserve only
            // IDs confirmed after that sync started, so a full sync can still remove old IDs.
            val confirmedDuringSync = _libraryBundle.value.watched.filter { it.type == MediaType.MOVIE }
            val calendarLibrary = library.copy(
                watched = library.watched.map { item ->
                    val recent = confirmedDuringSync.firstOrNull { it.sameMovie(item) }
                    val previous = prevLibrary.watched.firstOrNull { it.sameMovie(item) }
                    val newIds = recent?.movieRewatchIds.orEmpty() - previous?.movieRewatchIds.orEmpty()
                    if (newIds.isEmpty()) item else item.copy(movieRewatchIds = item.movieRewatchIds + newIds)
                },
                movieRewatchesLoaded = preCache.movieRewatchesLoaded || needWatchlistSync,
                seriesRewatches = mergeSeriesRewatches(library.seriesRewatches,
                    _libraryBundle.value.seriesRewatches.filter { it !in prevLibrary.seriesRewatches }),
                watchlist = enrichedWatchlist,
                upcoming = cachedUpcoming.ifEmpty { prevLibrary.upcoming },
                trackedUpcomingCandidates = mergedCandidates,
            )
            _libraryBundle.value = calendarLibrary
            _planToWatch.value = calBundle.enrichedPlanToWatch
            _releaseNotifications.value = calBundle.releaseNotifications
            _syncStatus.value = SimklSyncStatus.IDLE
            _syncErrorMessage.value = null

            saveProfileCache(
                shows = shows,
                upcomingCache = savedCache.upcomingCache,
                library = calendarLibrary,
                stats = effectiveStats,
                recs = _recommendations.value,
                showHistories = fullWatchedIndex.showHistories,
                lastSyncedAtMs = currentTimeMillis(),
                lastListsSyncedAtMs = nextListsSyncedAtMs,
                lastActivities = nowActivities,
                cachedUserId = effectiveUserId ?: preCache.cachedUserId,
                seriesRewatchesLoaded = needWatchlistSync || preCache.seriesRewatchesLoaded,
            )

            // Dynamic upcoming resolution across plantowatch, watching, and completed (bounded & cached to protect quota)
            val cloudBase = syncRepository.cloudBaseUrl.value
            upcomingResolveJob?.cancel()
            upcomingResolveJob = scope.launch {
                val (resolvedUpcoming, nextUpcomingCache) = runCatching {
                    client.resolveUpcomingLibraryItems(
                        candidates = mergedCandidates,
                        clientId = cid,
                        cloudBaseUrl = cloudBase,
                        existingCache = savedCache.upcomingCache,
                        forceRefresh = forceRefreshUpcoming,
                    )
                }.getOrDefault(cachedUpcoming to savedCache.upcomingCache)
                val current = _libraryBundle.value
                val retained = current.upcoming.filter { upcoming ->
                    upcoming.releaseDate.orEmpty() >= localDateIsoToday() &&
                        shows.any { it.toMediaItem().sameSeries(upcoming) } &&
                        nextUpcomingCache[client.upcomingCacheKey(upcoming)]?.isEnded != true
                }
                val updatedLib = current.copy(upcoming = client.mergeWatchingSchedule(retained, resolvedUpcoming))
                _libraryBundle.value = updatedLib
                saveProfileCache(_watchingShows.value, nextUpcomingCache + loadProfileCache().upcomingCache.filterValues {
                    it.checkedAtMs > (nextUpcomingCache[it.key]?.checkedAtMs ?: -1)
                }, updatedLib, _userStats.value, _recommendations.value)
            }

            // Re-fetch Simkl seed recommendations every 12h (Home rotates locally with TMDB between refreshes)
            val recsStale = _recommendations.value.isEmpty ||
                preCache.lastRecsSyncedAtMs <= 0L ||
                (currentTimeMillis() - preCache.lastRecsSyncedAtMs > RECS_REFRESH_TTL_MS) ||
                forceRefreshUpcoming
            if (recsStale) {
                scope.launch {
                    val fetchedRecs = runCatching {
                        client.fetchPersonalizedRecommendations(
                            clientId = cid,
                            accessToken = effectiveToken,
                            watchingShows = shows,
                            library = calendarLibrary,
                            watchedIndex = fullWatchedIndex,
                            shuffleNonce = recommendationShuffleNonce,
                            recentlyShownKeys = recentlyShownRecommendationKeys.toSet(),
                        )
                    }.getOrDefault(SimklRecommendations())
                    if (!fetchedRecs.isEmpty) {
                        recordShownRecommendations(fetchedRecs)
                        _recommendations.value = fetchedRecs
                        saveProfileCache(
                            shows = _watchingShows.value,
                            upcomingCache = loadProfileCache().upcomingCache,
                            library = _libraryBundle.value,
                            stats = _userStats.value,
                            recs = fetchedRecs,
                            lastRecsSyncedAtMs = currentTimeMillis(),
                        )
                    }
                }
            }

            // Background metadata enrichment: populates Documentary genre tags + exact release dates for Watchlist & Watched
            metaEnrichJob?.cancel()
            metaEnrichJob = scope.launch {
                val metaWatchlist = runCatching {
                    client.enrichItemsMetadata(calendarLibrary.watchlist)
                }.getOrDefault(calendarLibrary.watchlist)
                val metaByKey = metaWatchlist.associateBy { "${it.type}:${it.canonicalKey()}" }
                val currentBundle = _libraryBundle.value
                val docTaggedUpcoming = currentBundle.upcoming.map { up ->
                    val meta = metaByKey["${up.type}:${up.canonicalKey()}"]
                    if (meta != null && up.genres.isEmpty() && meta.genres.isNotEmpty()) {
                        up.copy(genres = meta.genres, isDocumentary = up.isDocumentary || meta.isDocumentary)
                    } else {
                        up
                    }
                }
                val afterWatchlist = currentBundle.copy(watchlist = metaWatchlist, upcoming = docTaggedUpcoming)
                _libraryBundle.value = afterWatchlist

                val enrichedWatched = runCatching {
                    client.enrichItemsMetadata(afterWatchlist.watched)
                }.getOrDefault(afterWatchlist.watched)
                val finalLib = _libraryBundle.value.copy(watched = enrichedWatched)
                _libraryBundle.value = finalLib
                saveProfileCache(_watchingShows.value, loadProfileCache().upcomingCache, finalLib, _userStats.value, _recommendations.value)
            }

            flushRetryQueue(cid, effectiveToken)
            openingChecks.add(account)
            return shows.count { it.hasUnwatchedEpisodes }
        } finally {
            if (pid == activeProfileId() && _syncStatus.value == SimklSyncStatus.SYNCING) {
                _syncStatus.value = SimklSyncStatus.IDLE
            }
        }
    }

    private fun refreshMissingWatchingSchedule(profileId: String, nowMs: Long) {
        if (upcomingResolveJob?.isActive == true) return
        val cached = loadProfileCache()
        if (nowMs - cached.lastWatchingCalendarCheckAtMs in 0 until WATCHING_CALENDAR_COOLDOWN_MS) return
        val today = localDateIsoToday()
        val library = _libraryBundle.value
        val missing = _watchingShows.value
            .filter { !it.hasUnwatchedEpisodes && !it.isActiveRewatch && it.watchedEpisodesCount > 0 }
            .map { it.toMediaItem() }
            .filter { show -> library.upcoming.none { it.sameSeries(show) && it.releaseDate.orEmpty() >= today } }
            .map { show -> library.watching.firstOrNull { it.sameSeries(show) } ?: show }
        if (missing.isEmpty()) return
        saveProfileCache(_watchingShows.value, cached.upcomingCache, lastWatchingCalendarCheckAtMs = nowMs)
        upcomingResolveJob = scope.launch {
            val upcoming = client.fetchWatchingCalendar(missing, today)
            if (profileId != activeProfileId() || upcoming.isEmpty()) return@launch
            val currentShows = _watchingShows.value
            val trackedUpcoming = upcoming.filter { item -> currentShows.any { it.toMediaItem().sameSeries(item) } }
            val updated = _libraryBundle.value.let { current ->
                current.copy(upcoming = client.mergeWatchingSchedule(current.upcoming, trackedUpcoming))
            }
            val entries = trackedUpcoming.associate { item ->
                val key = client.upcomingCacheKey(item)
                key to SimklUpcomingCacheEntry(
                    key = key, checkedAtMs = nowMs, releaseDate = item.releaseDate,
                    season = item.upcomingSeason, episode = item.upcomingEpisode, isNewSeason = item.isNewSeason,
                )
            }
            _libraryBundle.value = updated
            saveProfileCache(currentShows, loadProfileCache().upcomingCache + entries, updated)
        }
    }

    suspend fun removeFromCurrentlyWatching(show: SimklWatchingShow): Boolean {
        val updated = _watchingShows.value.filterNot { it.simklId == show.simklId }
        _watchingShows.value = updated
        saveWatchingCache(updated)

        val cfg = syncRepository.activeProfileState.value.simkl
        if (!cfg.connected) return true
        val pid = activeProfileId()
        val cid = getClientId(pid)
        val at = ensureFreshToken(pid) ?: return false
        return client.removeFromWatching(
            clientId = cid,
            accessToken = at,
            simklId = show.simklId,
            imdbId = show.imdbId,
        )
    }

    suspend fun syncPlanToWatch(): SimklPlanToWatch {
        syncWatchingNow()
        return _planToWatch.value
    }

    fun markNotificationRead(id: String) {
        _readNotificationIds.value = _readNotificationIds.value + id
    }

    fun markAllNotificationsRead() {
        _readNotificationIds.value = _readNotificationIds.value + _releaseNotifications.value.map { it.id }
    }

    suspend fun resolveForPrompt(
        item: MediaItem,
        season: Int,
        episode: Int,
        episodeTitle: String,
        isRewatch: Boolean = false,
        ignoreDedupe: Boolean = false,
    ): SimklCandidate? {
        val cfg = syncRepository.activeProfileState.value.simkl
        if (!cfg.enabled || !cfg.connected) return null
        val pid = activeProfileId()
        val limited = rateLimitUntilMs > currentTimeMillis()
        val cid = if (limited) "" else getClientId(pid)
        val at = if (limited) "" else ensureFreshToken(pid) ?: return null
        val cache = _watchingShows.value.ifEmpty { loadWatchingCache() }
        val cand = client.resolveCandidate(cid, at, item, season, episode, episodeTitle, cache, isRewatch = isRewatch) ?: return null
        if (!ignoreDedupe && isRecentlyMarked(cand.dedupeKey())) return null
        return cand
    }

    suspend fun markWatched(candidate: SimklCandidate): SimklMarkResult {
        val pid = activeProfileId()
        val username = syncRepository.activeProfileState.value.simkl.username
        return historyLock.withLock {
            if (pid != activeProfileId() || username != syncRepository.activeProfileState.value.simkl.username)
                return@withLock SimklMarkResult(SimklMarkStatus.NOT_SIGNED_IN)
            if (pendingRows().any { !it.remove && it.candidate.dedupeKey() == candidate.dedupeKey() })
                return@withLock SimklMarkResult(SimklMarkStatus.QUEUED_OFFLINE)
            val removal = pendingRows().firstOrNull { it.remove && it.candidate.dedupeKey() == candidate.dedupeKey() }
            val result = recordHistory(pid, username, candidate)
            if (removal != null && result.status == SimklMarkStatus.OK) pendingHistory.acknowledge(removal)
            result
        }
    }

    suspend fun logRewatch(
        item: MediaItem,
        watchedAtMs: Long,
        episode: EpisodeKey? = null,
        seriesEpisodes: Set<EpisodeKey> = emptySet(),
    ): SimklMarkResult {
        require(
            item.type == MediaType.MOVIE && episode == null && seriesEpisodes.isEmpty() ||
                item.type == MediaType.SERIES &&
                (episode != null && episode.season > 0 && episode.episode > 0 && seriesEpisodes.isEmpty() ||
                    episode == null && seriesEpisodes.isNotEmpty() && seriesEpisodes.all { it.season > 0 && it.episode > 0 }),
        )
        val pid = activeProfileId()
        val config = syncRepository.activeProfileState.value.simkl
        return historyLock.withLock {
            if (pid != activeProfileId() || !config.connected) return@withLock SimklMarkResult(SimklMarkStatus.NOT_SIGNED_IN)
            val candidate = SimklCandidate(
                isShow = item.type == MediaType.SERIES, title = item.title, year = item.year ?: 0, isAnime = item.isAnime,
                season = episode?.season ?: 0, episode = episode?.episode ?: 0,
                movieRewatchAtMs = watchedAtMs.takeIf { item.type == MediaType.MOVIE },
                episodeRewatchAtMs = watchedAtMs.takeIf { item.type == MediaType.SERIES },
                seriesRewatchEpisodes = seriesEpisodes,
                simklId = item.simklId ?: 0, imdbId = item.imdbId ?: item.id.takeIf { it.startsWith("tt") },
                tmdbId = item.tmdbId ?: item.id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:"),
            )
            if (candidate.simklId <= 0 && candidate.imdbId == null && candidate.tmdbId == null)
                return@withLock SimklMarkResult(SimklMarkStatus.ERROR, message = "This title has no SIMKL-compatible ID.")
            if (pendingRows().any { it.candidate.dedupeKey() == candidate.dedupeKey() })
                return@withLock SimklMarkResult(SimklMarkStatus.QUEUED_OFFLINE)
            val lastWatch = latestOriginalWatchForBatch(item, seriesEpisodes)
            if (seriesRewatchIsTooSoon(watchedAtMs, lastWatch)) {
                return@withLock SimklMarkResult(SimklMarkStatus.ERROR, rewatchTooSoon = true)
            }
            val now = currentTimeMillis()
            val result = if (rateLimitUntilMs > now) SimklMarkResult(SimklMarkStatus.QUEUED_OFFLINE) else {
                val token = ensureFreshToken(pid) ?: return@withLock SimklMarkResult(SimklMarkStatus.NOT_SIGNED_IN)
                sendRewatch(pid, getClientId(pid), token, candidate)
            }
            if (result.status == SimklMarkStatus.QUEUED_OFFLINE) {
                val retryAt = maxOf(rateLimitUntilMs, currentTimeMillis() + result.retryAfterMs)
                val payload = client.buildHistoryPayloadJson(candidate, isoUtcFromEpochMs(watchedAtMs))
                pendingHistory.enqueue(PendingHistory(pid, config.username, candidate, payload, watchedAtMs, retryAt))
                if (pid == activeProfileId()) {
                    rateLimitUntilMs = retryAt
                    scheduleRetryQueueFlush()
                }
            }
            result
        }
    }

    private fun latestOriginalWatchForBatch(item: MediaItem, episodes: Set<EpisodeKey>): String? {
        if (episodes.isEmpty()) return null
        val history = _completedWatchedIndex.value.showHistoryFor(item)
        // A full-show write includes the most recently watched episode. Use canonical
        // history only, since a rewatch row may carry a different viewing date.
        if (history == null || EpisodeKey(history.lastSeason, history.lastEpisode) !in episodes) return null
        val library = _libraryBundle.value
        return (library.watching + library.watched).firstOrNull { it.sameSeries(item) }?.lastWatchedAt
    }

    private suspend fun sendRewatch(pid: String, cid: String, token: String, candidate: SimklCandidate): SimklMarkResult {
        val current = syncRepository.activeProfileState.value.simkl
        val plan = current.accountPlan ?: client.fetchAccountSettings(cid, token)?.plan?.also { plan ->
            if (pid == activeProfileId()) {
                val latest = syncRepository.activeProfileState.value.simkl
                syncRepository.updateSimklConfig(latest.copy(accountPlan = plan))
            }
        } ?: return SimklMarkResult(SimklMarkStatus.ERROR, message = "Could not confirm your SIMKL plan.")
        if (pid != activeProfileId()) return SimklMarkResult(SimklMarkStatus.NOT_SIGNED_IN)
        if (plan !in setOf("pro", "vip"))
            return SimklMarkResult(SimklMarkStatus.ERROR, message = "SIMKL rewatches require PRO or VIP.")
        val result = client.markWatched(cid, token, candidate).first
        if (pid == activeProfileId() && result.confirmedRewatchId != null) {
            val library = _libraryBundle.value
            val item = MediaItem(
                id = candidate.imdbId ?: candidate.tmdbId?.let { "tmdb:$it" } ?: "simkl_${candidate.simklId}",
                title = candidate.title, sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID, type = if (candidate.isShow) MediaType.SERIES else MediaType.MOVIE,
                imdbId = candidate.imdbId, tmdbId = candidate.tmdbId, simklId = candidate.simklId.takeIf { it > 0 },
            )
            if (candidate.isShow) {
                // For a partial batch response SIMKL does not identify which episodes were accepted.
                // Cache the confirmed session and let the normal library sync fill in that coverage.
                val accepted = when {
                    candidate.seriesRewatchEpisodes.isEmpty() -> setOf(EpisodeKey(candidate.season, candidate.episode))
                    result.rewatchComplete -> candidate.seriesRewatchEpisodes
                    else -> emptySet()
                }
                val session = SimklSeriesRewatch(item, result.confirmedRewatchId, accepted, result.rewatchComplete)
                _libraryBundle.value = library.copy(seriesRewatches =
                    mergeSeriesRewatches(library.seriesRewatches, listOf(session)))
            } else {
                val existing = library.watched.firstOrNull { it.type == MediaType.MOVIE && matchesMediaItem(it, item) }
                val recorded = (existing ?: item).let { it.copy(movieRewatchIds = it.movieRewatchIds + result.confirmedRewatchId) }
                _libraryBundle.value = library.copy(watched = listOf(recorded) + library.watched.filterNot { it == existing })
            }
            saveWatchingCache(_watchingShows.value)
        }
        return result
    }

    private suspend fun recordHistory(pid: String, username: String, candidate: SimklCandidate): SimklMarkResult {
        val now = currentTimeMillis()
        val (result, queuedPayload) = if (rateLimitUntilMs > now) {
            SimklMarkResult(SimklMarkStatus.QUEUED_OFFLINE, message = "Saved locally for Simkl") to
                client.buildHistoryPayloadJson(candidate, isoUtcFromEpochMs(now))
        } else {
            val cid = getClientId(pid)
            val at = ensureFreshToken(pid)
                ?: return SimklMarkResult(SimklMarkStatus.NOT_SIGNED_IN, message = "Connect Simkl in Settings")
            client.markWatched(cid, at, candidate)
        }
        if (result.status == SimklMarkStatus.QUEUED_OFFLINE && queuedPayload != null) {
            val until = maxOf(rateLimitUntilMs, currentTimeMillis() + result.retryAfterMs)
            pendingHistory.enqueue(PendingHistory(pid, username, candidate, queuedPayload, now, until))
        }
        if (pid != activeProfileId() || username != syncRepository.activeProfileState.value.simkl.username) return result
        if (result.status == SimklMarkStatus.QUEUED_OFFLINE && queuedPayload != null) {
            markDedupe(candidate.dedupeKey())
            if (result.retryAfterMs > 0) {
                rateLimitUntilMs = currentTimeMillis() + result.retryAfterMs
                _syncStatus.value = SimklSyncStatus.RATE_LIMITED
            }
            scheduleRetryQueueFlush()
            if (!candidate.isShow) {
                _completedWatchedIndex.value = _completedWatchedIndex.value + WatchedIndex.fromRecords(
                    listOf(
                        WatchedTitleRecord(
                            type = MediaType.MOVIE,
                            title = candidate.title,
                            year = candidate.year.takeIf { it > 1900 },
                            imdbId = candidate.imdbId,
                            tmdbId = candidate.tmdbId,
                            simklId = candidate.simklId.takeIf { it > 0L },
                            canonicalId = if (candidate.simklId > 0L) "simkl_${candidate.simklId}" else null,
                        ),
                    ),
                )
            } else if (candidate.season > 0 && candidate.episode > 0) {
                _completedWatchedIndex.value = _completedWatchedIndex.value + WatchedIndex(
                    showHistories = listOf(
                        ShowWatchedHistory(
                            simklId = candidate.simklId.takeIf { it > 0L },
                            imdbId = candidate.imdbId,
                            tmdbId = candidate.tmdbId,
                            canonicalId = if (candidate.simklId > 0L) "simkl_${candidate.simklId}" else null,
                            title = candidate.title,
                            year = candidate.year.takeIf { it > 1900 },
                            watchedEpisodes = setOf(EpisodeKey(candidate.season, candidate.episode)),
                            lastSeason = candidate.season,
                            lastEpisode = candidate.episode,
                        ),
                    ),
                )
            } else {
                _completedWatchedIndex.value = _completedWatchedIndex.value + WatchedIndex.fromRecords(
                    listOf(
                        WatchedTitleRecord(
                            type = MediaType.SERIES,
                            title = candidate.title,
                            year = candidate.year.takeIf { it > 1900 },
                            imdbId = candidate.imdbId,
                            tmdbId = candidate.tmdbId,
                            simklId = candidate.simklId.takeIf { it > 0L },
                            canonicalId = if (candidate.simklId > 0L) "simkl_${candidate.simklId}" else null,
                        ),
                    ),
                )
            }
        } else if (result.status == SimklMarkStatus.OK) {
            markDedupe(candidate.dedupeKey())
            if (!candidate.isShow) {
                _completedWatchedIndex.value = _completedWatchedIndex.value + WatchedIndex.fromRecords(
                    listOf(
                        WatchedTitleRecord(
                            type = MediaType.MOVIE,
                            title = candidate.title,
                            year = candidate.year.takeIf { it > 1900 },
                            imdbId = candidate.imdbId,
                            tmdbId = candidate.tmdbId,
                            simklId = candidate.simklId.takeIf { it > 0L },
                            canonicalId = if (candidate.simklId > 0L) "simkl_${candidate.simklId}" else null,
                        ),
                    ),
                )
            } else if (candidate.season > 0 && candidate.episode > 0) {
                _completedWatchedIndex.value = _completedWatchedIndex.value + WatchedIndex(
                    showHistories = listOf(
                        ShowWatchedHistory(
                            simklId = candidate.simklId.takeIf { it > 0L },
                            imdbId = candidate.imdbId,
                            tmdbId = candidate.tmdbId,
                            canonicalId = if (candidate.simklId > 0L) "simkl_${candidate.simklId}" else null,
                            title = candidate.title,
                            year = candidate.year.takeIf { it > 1900 },
                            watchedEpisodes = setOf(EpisodeKey(candidate.season, candidate.episode)),
                            lastSeason = candidate.season,
                            lastEpisode = candidate.episode,
                        ),
                    ),
                )
            } else {
                _completedWatchedIndex.value = _completedWatchedIndex.value + WatchedIndex.fromRecords(
                    listOf(
                        WatchedTitleRecord(
                            type = MediaType.SERIES,
                            title = candidate.title,
                            year = candidate.year.takeIf { it > 1900 },
                            imdbId = candidate.imdbId,
                            tmdbId = candidate.tmdbId,
                            simklId = candidate.simklId.takeIf { it > 0L },
                            canonicalId = if (candidate.simklId > 0L) "simkl_${candidate.simklId}" else null,
                        ),
                    ),
                )
            }
            saveProfileCache(
                shows = _watchingShows.value,
                upcomingCache = loadProfileCache().upcomingCache,
                library = _libraryBundle.value,
                stats = _userStats.value,
                recs = _recommendations.value,
                showHistories = _completedWatchedIndex.value.showHistories,
            )
        }
        if (candidate.isShow && candidate.season > 0 && candidate.episode > 0 &&
            result.status in setOf(SimklMarkStatus.OK, SimklMarkStatus.QUEUED_OFFLINE)) {
            val item = MediaItem(
                id = candidate.imdbId ?: candidate.tmdbId?.let { "tmdb:$it" } ?: "simkl_${candidate.simklId}",
                title = candidate.title, sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID, type = MediaType.SERIES,
                simklId = candidate.simklId.takeIf { it > 0 }, imdbId = candidate.imdbId, tmdbId = candidate.tmdbId,
            )
            val lib = _libraryBundle.value
            if (lib.watched.none { matchesMediaItem(it, item) }) {
                val prior = _watchingShows.value.firstOrNull { matchesMediaItem(it.toMediaItem(), item) }
                val history = _completedWatchedIndex.value.showHistoryFor(item)
                val air = lib.upcoming.firstOrNull { it.sameSeries(item) }
                val justWatchedScheduled = air?.upcomingSeason == candidate.season && air.upcomingEpisode == candidate.episode
                val wasCaughtUp = prior?.hasUnwatchedEpisodes == false
                val nextShow = (prior ?: SimklWatchingShow(
                    candidate.simklId, candidate.title, SimklClient.normalizeTitle(candidate.title),
                    imdbId = candidate.imdbId, tmdbId = candidate.tmdbId,
                )).copy(
                    lastSeason = history?.lastSeason ?: candidate.season,
                    lastEpisode = history?.lastEpisode ?: candidate.episode,
                    watchedEpisodesCount = maxOf(prior?.watchedEpisodesCount ?: 0, history?.watchedEpisodes?.size ?: 1),
                    hasUnwatchedEpisodes = !(wasCaughtUp && justWatchedScheduled),
                )
                _watchingShows.value = listOf(nextShow) + _watchingShows.value.filterNot { matchesMediaItem(it.toMediaItem(), item) }
                _libraryBundle.value = lib.copy(
                    watchlist = lib.watchlist.filterNot { matchesMediaItem(it, item) },
                    dropped = lib.dropped.filterNot { matchesMediaItem(it, item) },
                    watching = listOf(item) + lib.watching.filterNot { matchesMediaItem(it, item) },
                )
                _planToWatch.value = _planToWatch.value.copy(shows = _planToWatch.value.shows.filterNot { matchesMediaItem(it, item) })
                saveWatchingCache(_watchingShows.value)
            }
        }
        return result
    }

    suspend fun addAndFetchCustomList(rawInput: String): SimklListFetchResult {
        val parsed = SimklClient.parseSimklListInput(rawInput)
            ?: return SimklListFetchResult(
                errorMessage = "Enter a valid Simkl list URL or numeric list ID.",
            )
        val (listId, normalizedUrl) = parsed
        val pid = activeProfileId()
        val cid = getClientId(pid)
        val at = if (syncRepository.activeProfileState.value.simkl.connected) {
            ensureFreshToken(pid).orEmpty()
        } else {
            ""
        }
        val res = client.fetchCustomListById(
            listId = listId,
            sourceUrl = normalizedUrl,
            clientId = cid,
            accessToken = at,
            isOwnedByUser = _libraryBundle.value.customLists.any { it.id == listId && it.isOwnedByUser },
            isManuallyAdded = true,
        )
        val loaded = res.list ?: return res
        val cur = _libraryBundle.value
        val nextLists = (cur.customLists.filterNot { it.id == loaded.id } + loaded)
            .sortedBy { it.name.lowercase() }
        val nextLib = cur.copy(customLists = nextLists)
        _libraryBundle.value = nextLib
        saveProfileCache(_watchingShows.value, loadProfileCache().upcomingCache, nextLib, _userStats.value, _recommendations.value)
        return res
    }

    suspend fun refreshCustomLists() {
        val pid = activeProfileId()
        val cfg = syncRepository.activeProfileState.value.simkl
        val cid = getClientId(pid)
        val at = if (cfg.connected) ensureFreshToken(pid).orEmpty() else ""
        val manualRefs = syncRepository.activeProfileState.value.preferences.addedSimklLists
        val cachedUserId = loadProfileCache().cachedUserId.takeIf { it > 0L }
        val owned = if (cfg.connected && cid.isNotBlank() && at.isNotBlank()) {
            runCatching { client.fetchUserCustomLists(cid, at, knownUserId = cachedUserId) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val manual = if (manualRefs.isEmpty()) {
            emptyList()
        } else {
            manualRefs.mapNotNull { ref ->
                runCatching {
                    client.fetchCustomListById(
                        listId = ref.listId,
                        sourceUrl = ref.sourceUrl,
                        clientId = cid,
                        accessToken = at,
                        fallbackName = ref.title,
                        isOwnedByUser = false,
                        isManuallyAdded = true,
                    ).list
                }.getOrNull()
            }
        }
        val cur = _libraryBundle.value
        val merged = mergeCustomLists(
            owned = owned,
            manual = manual,
            previous = cur.customLists,
            manualRefIds = manualRefs.map { it.listId }.toSet(),
        )
        val nextLib = cur.copy(customLists = merged)
        _libraryBundle.value = nextLib
        saveProfileCache(
            shows = _watchingShows.value,
            upcomingCache = loadProfileCache().upcomingCache,
            library = nextLib,
            stats = _userStats.value,
            recs = _recommendations.value,
            lastListsSyncedAtMs = currentTimeMillis(),
        )
    }

    fun removeCustomListFromCache(listId: Long) {
        val cur = _libraryBundle.value
        val nextLists = cur.customLists.mapNotNull { list ->
            when {
                list.id != listId -> list
                list.isOwnedByUser -> list.copy(isManuallyAdded = false)
                else -> null
            }
        }
        val nextLib = cur.copy(customLists = nextLists)
        _libraryBundle.value = nextLib
        saveProfileCache(_watchingShows.value, loadProfileCache().upcomingCache, nextLib, _userStats.value, _recommendations.value)
    }

    fun customListIdsContaining(item: MediaItem): Set<Long> =
        _libraryBundle.value.customLists
            .filter { list -> list.items.any { matchesMediaItem(it, item) } }
            .mapTo(LinkedHashSet()) { it.id }

    suspend fun createCustomList(
        name: String,
        description: String = "",
        privacy: String = "public",
    ): SimklListMutationResult {
        val cfg = syncRepository.activeProfileState.value.simkl
        if (!cfg.connected) {
            return SimklListMutationResult(ok = false, errorMessage = "Connect Simkl first.")
        }
        val pid = activeProfileId()
        val cid = getClientId(pid)
        val at = ensureFreshToken(pid)
            ?: return SimklListMutationResult(ok = false, errorMessage = "Simkl session expired. Please reconnect.")
        val res = client.createCustomList(
            clientId = cid,
            accessToken = at,
            name = name,
            description = description,
            privacy = privacy,
        )
        val created = res.list
        if (res.ok && created != null) {
            val cur = _libraryBundle.value
            val nextLists = (cur.customLists.filterNot { it.id == created.id } + created)
                .sortedBy { it.name.lowercase() }
            val nextLib = cur.copy(customLists = nextLists)
            _libraryBundle.value = nextLib
            saveProfileCache(_watchingShows.value, loadProfileCache().upcomingCache, nextLib, _userStats.value, _recommendations.value)
        }
        return res
    }

    suspend fun toggleItemInCustomList(
        listId: Long,
        item: MediaItem,
        add: Boolean,
    ): SimklListMutationResult {
        val cfg = syncRepository.activeProfileState.value.simkl
        if (!cfg.connected) {
            return SimklListMutationResult(ok = false, errorMessage = "Connect Simkl first.")
        }
        val prevLib = _libraryBundle.value
        val nextLists = prevLib.customLists.map { list ->
            if (list.id != listId) {
                list
            } else {
                val updatedItems = if (add) {
                    if (list.items.any { matchesMediaItem(it, item) }) list.items
                    else listOf(item.copy(playlistRank = 1)) + list.items.mapIndexed { idx, existing ->
                        existing.copy(playlistRank = idx + 2)
                    }
                } else {
                    list.items.filterNot { matchesMediaItem(it, item) }
                        .mapIndexed { idx, existing -> existing.copy(playlistRank = idx + 1) }
                }
                val updatedCount = when {
                    add && updatedItems.size > list.items.size -> maxOf(list.itemsCount + 1, updatedItems.size)
                    !add && updatedItems.size < list.items.size -> maxOf(0, minOf(list.itemsCount - 1, updatedItems.size))
                    else -> maxOf(list.itemsCount, updatedItems.size)
                }
                list.copy(
                    items = updatedItems,
                    itemsCount = updatedCount,
                    previewPosters = updatedItems.mapNotNull { it.posterUrl?.takeIf { u -> u.isNotBlank() } }.distinct().take(4),
                )
            }
        }
        val optimisticLib = prevLib.copy(customLists = nextLists)
        _libraryBundle.value = optimisticLib
        saveProfileCache(_watchingShows.value, loadProfileCache().upcomingCache, optimisticLib, _userStats.value, _recommendations.value)

        val pid = activeProfileId()
        val cid = getClientId(pid)
        val at = ensureFreshToken(pid)
        if (at == null) {
            _libraryBundle.value = prevLib
            saveProfileCache(_watchingShows.value, loadProfileCache().upcomingCache, prevLib, _userStats.value, _recommendations.value)
            return SimklListMutationResult(ok = false, errorMessage = "Simkl session expired. Please reconnect.")
        }
        val resolvedSimklId = item.simklId?.takeIf { it > 0L }
            ?: runCatching {
                client.resolveCandidate(cid, at, item, 0, 0, "", _watchingShows.value)?.simklId
            }.getOrNull()
        val res = client.setCustomListItem(
            clientId = cid,
            accessToken = at,
            listId = listId,
            item = item,
            add = add,
            resolvedSimklId = resolvedSimklId,
        )
        if (!res.ok) {
            _libraryBundle.value = prevLib
            saveProfileCache(_watchingShows.value, loadProfileCache().upcomingCache, prevLib, _userStats.value, _recommendations.value)
        }
        return res
    }

    private fun mergeCustomLists(
        owned: List<SimklCustomList>,
        manual: List<SimklCustomList>,
        previous: List<SimklCustomList>,
        manualRefIds: Set<Long>,
    ): List<SimklCustomList> {
        val byId = LinkedHashMap<Long, SimklCustomList>()
        for (prev in previous) {
            if (prev.isOwnedByUser || prev.id in manualRefIds) {
                byId[prev.id] = prev.copy(isManuallyAdded = prev.isManuallyAdded || prev.id in manualRefIds)
            }
        }
        for (m in manual) {
            val existing = byId[m.id]
            byId[m.id] = m.copy(
                isOwnedByUser = existing?.isOwnedByUser == true || m.isOwnedByUser,
                isManuallyAdded = true,
                items = m.items.ifEmpty { existing?.items.orEmpty() },
                previewPosters = m.previewPosters.ifEmpty { existing?.previewPosters.orEmpty() },
            )
        }
        for (o in owned) {
            val existing = byId[o.id]
            byId[o.id] = o.copy(
                isOwnedByUser = true,
                isManuallyAdded = o.id in manualRefIds || existing?.isManuallyAdded == true,
                items = o.items.ifEmpty { existing?.items.orEmpty() },
                previewPosters = o.previewPosters.ifEmpty { existing?.previewPosters.orEmpty() },
            )
        }
        return byId.values.sortedBy { it.name.lowercase() }
    }

    private data class CustomSyncQuad(
        val stats: SimklUserStats,
        val favorites: Pair<List<MediaItem>, List<MediaItem>>,
        val ownedLists: List<SimklCustomList>,
        val manualLists: List<SimklCustomList>,
    )

    fun isInWatchlist(item: MediaItem): Boolean {
        val lib = _libraryBundle.value
        val ptw = _planToWatch.value
        return lib.watchlist.any { matchesMediaItem(it, item) } ||
            ptw.movies.any { matchesMediaItem(it, item) } ||
            ptw.shows.any { matchesMediaItem(it, item) }
    }

    fun isInFavorites(item: MediaItem): Boolean {
        val lib = _libraryBundle.value
        val list = if (item.type == MediaType.MOVIE) lib.favoriteMovies else lib.favoriteShows
        return list.any { matchesMediaItem(it, item) }
    }

    suspend fun unmarkEpisode(item: MediaItem, season: Int, episode: Int, watchedKeys: Set<EpisodeKey> = emptySet()): Boolean {
        require(item.type == MediaType.SERIES && season > 0 && episode > 0)
        val pid = activeProfileId()
        val cfg = syncRepository.activeProfileState.value.simkl
        return historyLock.withLock {
            if (activeProfileId() != pid || !cfg.connected) return@withLock false
            val candidate = resolveForPrompt(item, season, episode, "", ignoreDedupe = true)
                ?: return@withLock false
            val payload = client.buildHistoryPayloadJson(candidate.copy(rewatchId = 0), null)
            val now = currentTimeMillis()
            val wait = if (rateLimitUntilMs > now) rateLimitUntilMs - now else {
                val token = ensureFreshToken(pid) ?: return@withLock false
                client.postQueuedPayload(getClientId(pid), token, payload, remove = true)
            }
            if (wait < 0) return@withLock false
            if (wait > 0) {
                val retryAt = now + wait
                rateLimitUntilMs = maxOf(rateLimitUntilMs, retryAt)
                pendingHistory.enqueue(PendingHistory(pid, cfg.username, candidate, payload, now, retryAt, remove = true))
                scheduleRetryQueueFlush()
            } else {
                pendingRows().firstOrNull { it.candidate.dedupeKey() == candidate.dedupeKey() }
                    ?.let { pendingHistory.acknowledge(it) }
            }
            if (activeProfileId() != pid) return@withLock true
            dedupeMap.remove(candidate.dedupeKey())
            val index = watchedKeys.fold(_completedWatchedIndex.value) { index, key ->
                index.withWatchedEpisode(item, key.season, key.episode)
            }
            _completedWatchedIndex.value = index.withoutEpisode(item, season, episode)
            val lib = _libraryBundle.value
            val history = _completedWatchedIndex.value.showHistoryFor(item)
            _watchingShows.value = _watchingShows.value.mapNotNull { show ->
                if (!matchesMediaItem(show.toMediaItem(), item)) show
                else history?.let { show.copy(
                    hasUnwatchedEpisodes = true, watchedEpisodesCount = it.watchedEpisodes.size,
                    lastSeason = it.lastSeason, lastEpisode = it.lastEpisode,
                ) }
            }
            _libraryBundle.value = lib.copy(
                watched = lib.watched.filterNot { matchesMediaItem(it, item) },
                watching = if (history == null) lib.watching.filterNot { matchesMediaItem(it, item) } else lib.watching,
            )
            saveWatchingCache(_watchingShows.value)
            true
        }
    }

    suspend fun setStatus(item: MediaItem, status: WatchStatus?): Boolean {
        val pid = activeProfileId()
        if (rateLimitUntilMs > currentTimeMillis()) return false
        val token = ensureFreshToken(pid) ?: return false
        val cid = getClientId(pid)
        val ok = if (status == null) client.removeWatchedHistory(cid, token, item)
            else client.setListStatus(cid, token, item, status)
        if (!ok || activeProfileId() != pid) return ok
        fun update(items: List<MediaItem>, expected: WatchStatus): List<MediaItem> =
            items.filterNot { matchesMediaItem(it, item) } + listOfNotNull(item.takeIf { status == expected })
        val lib = _libraryBundle.value
        _libraryBundle.value = lib.copy(
            watched = update(lib.watched, WatchStatus.COMPLETED),
            watchlist = update(lib.watchlist, WatchStatus.WATCHLIST),
            watching = update(lib.watching, WatchStatus.WATCHING),
            dropped = update(lib.dropped, WatchStatus.DROPPED),
        )
        val plan = _planToWatch.value
        _planToWatch.value = if (item.type == MediaType.SERIES) plan.copy(shows = update(plan.shows, WatchStatus.WATCHLIST))
            else plan.copy(movies = update(plan.movies, WatchStatus.WATCHLIST))
        if (status == null) _completedWatchedIndex.value = _completedWatchedIndex.value.without(item)
        val shows = _watchingShows.value
        if (status != WatchStatus.WATCHING) {
            _watchingShows.value = shows.filterNot { matchesMediaItem(it.toMediaItem(), item) }
        } else if (shows.none { matchesMediaItem(it.toMediaItem(), item) }) {
            _watchingShows.value = listOf(SimklWatchingShow(item.simklId ?: 0, item.title, SimklClient.normalizeTitle(item.title),
                imdbId = item.imdbId, tmdbId = item.tmdbId, backdropUrl = item.backdropUrl, posterUrl = item.posterUrl)) + shows
        }
        saveWatchingCache(_watchingShows.value)
        return true
    }

    suspend fun unmarkWatched(item: MediaItem): Boolean {
        _completedWatchedIndex.value = _completedWatchedIndex.value.without(item)
        val curLib = _libraryBundle.value
        val updatedLib = curLib.copy(
            watched = curLib.watched.filterNot { matchesMediaItem(it, item) },
        )
        _libraryBundle.value = updatedLib
        saveProfileCache(_watchingShows.value, loadProfileCache().upcomingCache, updatedLib, _userStats.value, _recommendations.value)

        val sidToken = item.simklId?.takeIf { it > 0L }?.let { "id:$it" }
        val imdbToken = item.imdbId?.trim()?.lowercase()?.takeIf { it.startsWith("tt") }?.let { "imdb:$it" }
        val tmdbToken = (item.tmdbId?.trim()?.takeIf { it.all(Char::isDigit) && it.isNotBlank() }
            ?: item.id.trim().takeIf { it.startsWith("tmdb:", ignoreCase = true) }
                ?.removePrefix("tmdb:")?.trim()?.takeIf { it.all(Char::isDigit) && it.isNotBlank() })
            ?.let { "tmdb:$it" }
        val titleToken = "t:${SimklClient.normalizeTitle(item.title)}"
        dedupeMap.keys.removeAll { key ->
            (sidToken != null && key.contains(sidToken)) ||
                (imdbToken != null && key.contains(imdbToken)) ||
                (tmdbToken != null && key.contains(tmdbToken)) ||
                (titleToken != "t:" && key.contains(titleToken))
        }

        val cfg = syncRepository.activeProfileState.value.simkl
        if (!cfg.connected) return false
        val pid = activeProfileId()
        val cid = getClientId(pid)
        val at = ensureFreshToken(pid) ?: return false
        val resolvedSimklId = item.simklId?.takeIf { it > 0L }
            ?: runCatching {
                client.resolveCandidate(cid, at, item, 0, 0, "", _watchingShows.value)?.simklId
            }.getOrNull()
        val ok = client.removeWatchedHistory(cid, at, item, resolvedSimklId)
        return ok
    }

    suspend fun toggleWatchlist(item: MediaItem, add: Boolean): Boolean {
        val curLib = _libraryBundle.value
        val curPtw = _planToWatch.value
        val updatedWatchlist = if (add) {
            if (curLib.watchlist.any { matchesMediaItem(it, item) }) curLib.watchlist
            else listOf(item) + curLib.watchlist
        } else {
            curLib.watchlist.filterNot { matchesMediaItem(it, item) }
        }
        val updatedLib = curLib.copy(watchlist = updatedWatchlist)
        val updatedPtw = if (item.type == MediaType.MOVIE) {
            val nextMovies = if (add) {
                if (curPtw.movies.any { matchesMediaItem(it, item) }) curPtw.movies else listOf(item) + curPtw.movies
            } else {
                curPtw.movies.filterNot { matchesMediaItem(it, item) }
            }
            curPtw.copy(movies = nextMovies)
        } else {
            val nextShows = if (add) {
                if (curPtw.shows.any { matchesMediaItem(it, item) }) curPtw.shows else listOf(item) + curPtw.shows
            } else {
                curPtw.shows.filterNot { matchesMediaItem(it, item) }
            }
            curPtw.copy(shows = nextShows)
        }
        _libraryBundle.value = updatedLib
        _planToWatch.value = updatedPtw
        saveProfileCache(_watchingShows.value, loadProfileCache().upcomingCache, updatedLib, _userStats.value, _recommendations.value)

        val cfg = syncRepository.activeProfileState.value.simkl
        if (!cfg.connected) return false
        val pid = activeProfileId()
        val cid = getClientId(pid)
        val at = ensureFreshToken(pid) ?: return false
        val resolvedSimklId = item.simklId?.takeIf { it > 0L }
            ?: runCatching {
                client.resolveCandidate(cid, at, item, 0, 0, "", _watchingShows.value)?.simklId
            }.getOrNull()
        val ok = if (add) {
            client.addToWatchlist(cid, at, item, resolvedSimklId)
        } else {
            client.removeFromWatchlist(cid, at, item, resolvedSimklId)
        }
        return ok
    }

    suspend fun toggleFavorite(item: MediaItem, add: Boolean): Boolean {
        val curLib = _libraryBundle.value
        val updatedLib = if (item.type == MediaType.MOVIE) {
            val next = if (add) {
                if (curLib.favoriteMovies.any { matchesMediaItem(it, item) }) curLib.favoriteMovies
                else curLib.favoriteMovies + item
            } else {
                curLib.favoriteMovies.filterNot { matchesMediaItem(it, item) }
            }.mapIndexed { idx, m -> m.copy(playlistRank = idx + 1, badgeLabel = "#${idx + 1}") }
            curLib.copy(favoriteMovies = next)
        } else {
            val next = if (add) {
                if (curLib.favoriteShows.any { matchesMediaItem(it, item) }) curLib.favoriteShows
                else curLib.favoriteShows + item
            } else {
                curLib.favoriteShows.filterNot { matchesMediaItem(it, item) }
            }.mapIndexed { idx, s -> s.copy(playlistRank = idx + 1, badgeLabel = "#${idx + 1}") }
            curLib.copy(favoriteShows = next)
        }
        _libraryBundle.value = updatedLib
        saveProfileCache(_watchingShows.value, loadProfileCache().upcomingCache, updatedLib, _userStats.value, _recommendations.value)

        val sidToken = item.simklId?.takeIf { it > 0L }?.let { "id:$it" }
        val imdbToken = item.imdbId?.trim()?.lowercase()?.takeIf { it.startsWith("tt") }?.let { "imdb:$it" }
        val tmdbToken = (item.tmdbId?.trim()?.takeIf { it.all(Char::isDigit) && it.isNotBlank() }
            ?: item.id.trim().takeIf { it.startsWith("tmdb:", ignoreCase = true) }
                ?.removePrefix("tmdb:")?.trim()?.takeIf { it.all(Char::isDigit) && it.isNotBlank() })
            ?.let { "tmdb:$it" }
        val titleToken = "t:${SimklClient.normalizeTitle(item.title)}"
        dedupeMap.keys.removeAll { key ->
            (sidToken != null && key.contains(sidToken)) ||
                (imdbToken != null && key.contains(imdbToken)) ||
                (tmdbToken != null && key.contains(tmdbToken)) ||
                (titleToken != "t:" && key.contains(titleToken))
        }

        val cfg = syncRepository.activeProfileState.value.simkl
        if (!cfg.connected) return false
        val pid = activeProfileId()
        val cid = getClientId(pid)
        val at = ensureFreshToken(pid) ?: return false
        val resolvedSimklId = item.simklId?.takeIf { it > 0L }
            ?: runCatching {
                client.resolveCandidate(cid, at, item, 0, 0, "", _watchingShows.value)?.simklId
            }.getOrNull()
        val ok = client.setFavorite(cid, at, item, add = add, resolvedSimklId = resolvedSimklId)
        return ok
    }

    private fun matchesMediaItem(a: MediaItem, b: MediaItem): Boolean {
        if (a.type != b.type) return false
        if (a.canonicalKey() == b.canonicalKey()) return true
        val aImdb = a.imdbId?.takeIf { it.startsWith("tt") } ?: a.id.takeIf { it.startsWith("tt") }
        val bImdb = b.imdbId?.takeIf { it.startsWith("tt") } ?: b.id.takeIf { it.startsWith("tt") }
        if (aImdb != null && bImdb != null && aImdb.equals(bImdb, ignoreCase = true)) return true
        val aTmdb = a.tmdbId?.takeIf { it.isNotBlank() } ?: a.id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")
        val bTmdb = b.tmdbId?.takeIf { it.isNotBlank() } ?: b.id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")
        if (aTmdb != null && bTmdb != null && aTmdb == bTmdb) return true
        if (a.simklId != null && b.simklId != null && a.simklId > 0L && a.simklId == b.simklId) return true
        val na = WatchedIndex.normalizeTitleKey(a.title)
        val nb = WatchedIndex.normalizeTitleKey(b.title)
        if (na.isNotBlank() && na == nb) {
            val ya = a.year
            val yb = b.year
            if (ya == null || yb == null || kotlin.math.abs(ya - yb) <= 1) return true
        }
        return false
    }

    fun isRecentlyMarked(dedupeKey: String): Boolean {
        val ts = dedupeMap[dedupeKey] ?: return false
        return (currentTimeMillis() - ts) < DEDUPE_TTL_MS
    }

    fun markDedupe(dedupeKey: String) {
        dedupeMap[dedupeKey] = currentTimeMillis()
    }

    private suspend fun ensureFreshToken(profileId: String): String? {
        val cid = getClientId(profileId)
        val at = secretStore.getSecret(keyAccessToken(profileId))
        val rt = secretStore.getSecret(keyRefreshToken(profileId))
        val expAt = secretStore.getSecret(keyExpiresAt(profileId)).toLongOrNull() ?: 0L
        if (cid.isBlank()) return null
        val needsRefresh = at.isBlank() || (expAt > 0L && currentTimeMillis() > expAt - 300_000L)
        if (!needsRefresh) return at
        if (rt.isBlank()) return at.ifBlank { null }
        val refreshed = client.refreshAccessToken(cid, rt)
        if (refreshed.status == SimklPollStatus.SUCCESS) {
            saveTokens(profileId, refreshed.accessToken, refreshed.refreshToken, refreshed.expiresInSec)
            return refreshed.accessToken
        }
        return at.ifBlank { null }
    }

    private fun saveTokens(profileId: String, at: String, rt: String, expInSec: Long) {
        if (at.isNotBlank()) secretStore.putSecret(keyAccessToken(profileId), at)
        if (rt.isNotBlank()) {
            secretStore.putSecret(keyRefreshToken(profileId), rt)
        } else {
            secretStore.removeSecret(keyRefreshToken(profileId))
        }
        if (expInSec > 0L) {
            val expAt = currentTimeMillis() + expInSec * 1000L
            secretStore.putSecret(keyExpiresAt(profileId), expAt.toString())
        } else {
            // Legacy Simkl V1 tokens do not expire and have no refresh token.
            secretStore.removeSecret(keyExpiresAt(profileId))
        }
    }

    private fun scheduleRetryQueueFlush() {
        if (retryFlushJob?.isActive == true) return
        val pid = activeProfileId()
        retryFlushJob = scope.launch {
            while (isActive && pid == activeProfileId() && pendingRows().isNotEmpty()) {
                delay((rateLimitUntilMs - currentTimeMillis()).coerceAtLeast(15_000L))
                val cfg = syncRepository.activeProfileState.value.simkl
                if (!cfg.enabled || !cfg.connected || pid != activeProfileId()) return@launch
                val at = ensureFreshToken(pid) ?: return@launch
                flushRetryQueue(getClientId(pid), at)
                if (pendingRows().isEmpty() && activeProfileId() == pid) syncWatchingNow()
            }
        }
    }

    private suspend fun flushRetryQueue(cid: String, at: String) {
        val pid = activeProfileId()
        if (pendingRows().isEmpty() || secretStore.getSecret(keyAccessToken(pid)) != at) return
        historyLock.withLock {
            if (pid != activeProfileId() || rateLimitUntilMs > currentTimeMillis()) return
            for (row in pendingRows()) {
                if (row.profileId != pid || pid != activeProfileId() ||
                    row.username != syncRepository.activeProfileState.value.simkl.username) break
                val backoff = if (row.candidate.explicitRewatchAtMs != null) {
                    val result = sendRewatch(pid, cid, at, row.candidate)
                    if (result.status == SimklMarkStatus.QUEUED_OFFLINE) result.retryAfterMs.coerceAtLeast(60_000L) else 0L
                } else client.postQueuedPayload(cid, at, row.payload, remove = row.remove, allowRewatch = row.candidate.isShow)
                if (backoff <= 0L) {
                    pendingHistory.acknowledge(row)
                } else {
                    val until = currentTimeMillis() + backoff
                    pendingHistory.defer(row, until)
                    if (pid == activeProfileId()) rateLimitUntilMs = until
                    break
                }
            }
        }
    }

    suspend fun resolveMissingCastPortraits(
        item: MediaItem,
        missingMembers: List<dev.couchplay.shared.model.CastMember>,
    ): Map<Int, String> = emptyMap()

    private fun saveWatchingCache(shows: List<SimklWatchingShow>) {
        val prev = loadProfileCache()
        saveProfileCache(shows, prev.upcomingCache, _libraryBundle.value, _userStats.value, _recommendations.value)
    }

    private fun saveProfileCache(
        shows: List<SimklWatchingShow>,
        upcomingCache: Map<String, SimklUpcomingCacheEntry>,
        library: SimklLibraryBundle = _libraryBundle.value,
        stats: SimklUserStats = _userStats.value,
        recs: SimklRecommendations = _recommendations.value,
        showHistories: List<ShowWatchedHistory> = _completedWatchedIndex.value.showHistories,
        lastSyncedAtMs: Long? = null,
        lastListsSyncedAtMs: Long? = null,
        lastRecsSyncedAtMs: Long? = null,
        lastActivities: SimklActivitiesSnapshot? = null,
        cachedUserId: Long? = null,
        seriesRewatchesLoaded: Boolean? = null,
        lastWatchingCalendarCheckAtMs: Long? = null,
    ) {
        val pid = activeProfileId()
        val existing = loadProfileCache()
        runCatching {
            watchingCacheStore.writeText(
                json.encodeToString(
                    ProfileSimklCache(
                        profileId = pid,
                        shows = shows,
                        upcomingCache = upcomingCache,
                        watched = library.watched,
                        watchlist = library.watchlist,
                        watchingItems = library.watching,
                        dropped = library.dropped,
                        upcoming = library.upcoming,
                        trackedUpcomingCandidates = library.trackedUpcomingCandidates,
                        lastWatchingCalendarCheckAtMs = maxOf(lastWatchingCalendarCheckAtMs ?: 0L, existing.lastWatchingCalendarCheckAtMs),
                        favoriteMovies = library.favoriteMovies,
                        favoriteShows = library.favoriteShows,
                        collection = library.collection,
                        customLists = library.customLists,
                        episodesCount = library.episodesCount,
                        stats = stats,
                        recMovies = recs.movies,
                        recShows = recs.shows,
                        showHistories = showHistories,
                        lastSyncedAtMs = lastSyncedAtMs ?: existing.lastSyncedAtMs,
                        lastListsSyncedAtMs = lastListsSyncedAtMs ?: existing.lastListsSyncedAtMs,
                        lastRecsSyncedAtMs = lastRecsSyncedAtMs ?: existing.lastRecsSyncedAtMs,
                        lastActivities = lastActivities ?: existing.lastActivities,
                        cachedUserId = cachedUserId ?: existing.cachedUserId,
                        movieRewatchesLoaded = library.movieRewatchesLoaded,
                        seriesRewatches = library.seriesRewatches,
                        seriesRewatchesLoaded = library.movieRewatchesLoaded && (seriesRewatchesLoaded ?: existing.seriesRewatchesLoaded),
                    ),
                ),
            )
        }
    }

    private fun loadProfileCache(): ProfileSimklCache = runCatching {
        val raw = watchingCacheStore.readText() ?: return ProfileSimklCache()
        val parsed = json.decodeFromString<ProfileSimklCache>(raw)
        if (parsed.profileId == activeProfileId()) parsed else ProfileSimklCache()
    }.getOrDefault(ProfileSimklCache())

    private suspend fun backfillLocalWatchedToSimkl(
        cid: String,
        accessToken: String,
        simklWatchedIndex: WatchedIndex,
        watchingCache: List<SimklWatchingShow>,
    ): Int {
        val progress = syncRepository.activeProfileState.value.progress
        val (rawMovies, rawShows) = collectUnpushedLocalWatched(progress, simklWatchedIndex)
        if (rawMovies.isEmpty() && rawShows.isEmpty()) {
            val cur = syncRepository.activeProfileState.value.simkl
            val now = currentTimeMillis()
            syncRepository.updateSimklConfig(
                cur.copy(localWatchedBackfilledAtMs = now, updatedAtMs = now),
            )
            onStateChanged?.invoke()
            return 0
        }

        val sem = Semaphore(3)
        val (resolvedMovies, resolvedShows) = coroutineScope {
            val mDefs = rawMovies.map { mv ->
                async {
                    if (mv.simklId != null || !mv.imdbId.isNullOrBlank() || mv.tmdbId != null) {
                        mv
                    } else {
                        sem.withPermit {
                            val probe = MediaItem(
                                id = mv.title,
                                sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                                type = MediaType.MOVIE,
                                title = mv.title,
                            )
                            val sid = runCatching {
                                client.resolveCandidate(cid, accessToken, probe, 0, 0, "", watchingCache)?.simklId
                            }.getOrNull()?.takeIf { it > 0L }
                            if (sid != null) mv.copy(simklId = sid) else null
                        }
                    }
                }
            }
            val sDefs = rawShows.map { sh ->
                async {
                    if (sh.simklId != null || !sh.imdbId.isNullOrBlank() || sh.tmdbId != null) {
                        sh
                    } else {
                        sem.withPermit {
                            val probe = MediaItem(
                                id = sh.title,
                                sourceId = LocalProfileStore.BUILTIN_TMDB_SOURCE_ID,
                                type = MediaType.SERIES,
                                title = sh.title,
                            )
                            val sid = runCatching {
                                client.resolveCandidate(cid, accessToken, probe, 0, 0, "", watchingCache)?.simklId
                            }.getOrNull()?.takeIf { it > 0L }
                            if (sid != null) sh.copy(simklId = sid) else null
                        }
                    }
                }
            }
            mDefs.awaitAll().filterNotNull() to sDefs.awaitAll().filterNotNull()
        }

        val ok = client.pushBatchWatchedHistory(cid, accessToken, resolvedMovies, resolvedShows)
        if (!ok) return 0

        val cur = syncRepository.activeProfileState.value.simkl
        val now = currentTimeMillis()
        syncRepository.updateSimklConfig(
            cur.copy(localWatchedBackfilledAtMs = now, updatedAtMs = now),
        )
        onStateChanged?.invoke()
        return resolvedMovies.size + resolvedShows.size
    }

    private fun loadWatchingCache(): List<SimklWatchingShow> = loadProfileCache().shows

    companion object {
        private const val DEDUPE_TTL_MS = 12L * 60L * 60L * 1000L
        private const val WATCHING_CALENDAR_COOLDOWN_MS = 6L * 60L * 60L * 1000L
        private const val OPENING_SYNC_COOLDOWN_MS = 60_000L
        internal const val AUTO_SYNC_COOLDOWN_MS = 15L * 60L * 1000L
        internal const val LISTS_SYNC_COOLDOWN_MS = 60L * 60L * 1000L
        internal const val RECS_REFRESH_TTL_MS = 12L * 60L * 60L * 1000L

        internal fun collectUnpushedLocalWatched(
            progress: List<WatchProgress>,
            simklWatchedIndex: WatchedIndex,
        ): Pair<List<LocalWatchedMovieSync>, List<LocalWatchedShowSync>> {
            fun extractImdb(wp: WatchProgress): String? =
                wp.imdbId?.takeIf { it.startsWith("tt", ignoreCase = true) }
                    ?: wp.canonicalId.takeIf { it.startsWith("tt", ignoreCase = true) }

            fun extractTmdb(wp: WatchProgress): Long? =
                wp.tmdbId?.toLongOrNull()?.takeIf { it > 0L }
                    ?: wp.canonicalId.takeIf { it.startsWith("tmdb:", ignoreCase = true) }
                        ?.removePrefix("tmdb:")?.toLongOrNull()?.takeIf { it > 0L }

            fun extractSimkl(wp: WatchProgress): Long? =
                wp.canonicalId.takeIf { it.startsWith("simkl_", ignoreCase = true) }
                    ?.removePrefix("simkl_")?.toLongOrNull()?.takeIf { it > 0L }

            fun groupKey(wp: WatchProgress): String {
                extractImdb(wp)?.let { return "imdb:${it.lowercase()}" }
                extractTmdb(wp)?.let { return "tmdb:$it" }
                extractSimkl(wp)?.let { return "simkl:$it" }
                return wp.canonicalId
            }

            fun probeItem(wp: WatchProgress, imdb: String?, tmdb: Long?, simkl: Long?): MediaItem = MediaItem(
                id = wp.canonicalId,
                sourceId = wp.sourceId.ifBlank { LocalProfileStore.BUILTIN_TMDB_SOURCE_ID },
                type = wp.mediaType,
                title = wp.title,
                imdbId = imdb,
                tmdbId = tmdb?.toString(),
                simklId = simkl,
            )

            val watchedRows = progress.filter { wp ->
                !LocalProfileStore.isLiveSportsProgress(wp) &&
                    (wp.completed || (wp.previouslyWatched && !wp.isRewatch))
            }

            val movies = watchedRows
                .filter { it.mediaType == MediaType.MOVIE }
                .groupBy(::groupKey)
                .values
                .mapNotNull { rows ->
                    val rep = rows.maxByOrNull { it.updatedAtMs } ?: return@mapNotNull null
                    val imdb = rows.firstNotNullOfOrNull(::extractImdb)
                    val tmdb = rows.firstNotNullOfOrNull(::extractTmdb)
                    val simkl = rows.firstNotNullOfOrNull(::extractSimkl)
                    if (simklWatchedIndex.isWatched(probeItem(rep, imdb, tmdb, simkl))) return@mapNotNull null
                    LocalWatchedMovieSync(
                        title = rep.title,
                        simklId = simkl,
                        imdbId = imdb,
                        tmdbId = tmdb,
                        watchedAtIso = isoUtcFromEpochMs(rep.updatedAtMs),
                    )
                }

            val shows = watchedRows
                .filter { it.mediaType == MediaType.SERIES }
                .groupBy(::groupKey)
                .values
                .mapNotNull { rows ->
                    val rep = rows.maxByOrNull { it.updatedAtMs } ?: return@mapNotNull null
                    val imdb = rows.firstNotNullOfOrNull(::extractImdb)
                    val tmdb = rows.firstNotNullOfOrNull(::extractTmdb)
                    val simkl = rows.firstNotNullOfOrNull(::extractSimkl)
                    val probe = probeItem(rep, imdb, tmdb, simkl)
                    if (simklWatchedIndex.isWatched(probe)) return@mapNotNull null

                    val maxUpdatedAt = rows.maxOfOrNull { it.updatedAtMs } ?: 0L
                    val hasWholeShowMark = rows.any { it.season <= 0 || it.episode <= 0 }
                    if (hasWholeShowMark) {
                        LocalWatchedShowSync(
                            title = rep.title,
                            simklId = simkl,
                            imdbId = imdb,
                            tmdbId = tmdb,
                            markWholeShow = true,
                            watchedAtIso = isoUtcFromEpochMs(maxUpdatedAt),
                        )
                    } else {
                        val episodes = rows
                            .filter { it.season > 0 && it.episode > 0 }
                            .filterNot { simklWatchedIndex.isEpisodeWatched(probe, it.season, it.episode) }
                            .groupBy { EpisodeKey(it.season, it.episode) }
                            .values
                            .mapNotNull { epRows ->
                                val epRep = epRows.maxByOrNull { it.updatedAtMs } ?: return@mapNotNull null
                                LocalWatchedEpisodeSync(
                                    season = epRep.season,
                                    episode = epRep.episode,
                                    watchedAtIso = isoUtcFromEpochMs(epRep.updatedAtMs),
                                )
                            }
                            .sortedWith(compareBy({ it.season }, { it.episode }))
                        if (episodes.isEmpty()) return@mapNotNull null
                        LocalWatchedShowSync(
                            title = rep.title,
                            simklId = simkl,
                            imdbId = imdb,
                            tmdbId = tmdb,
                            markWholeShow = false,
                            watchedAtIso = isoUtcFromEpochMs(maxUpdatedAt),
                            episodes = episodes,
                        )
                    }
                }

            return movies to shows
        }
    }
}
