package dev.couchplay.shared.data.simkl

import dev.couchplay.shared.data.cloud.CloudSimklSecrets
import dev.couchplay.shared.data.storage.SyncRepository
import dev.couchplay.shared.model.EpisodeKey
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.ShowWatchedHistory
import dev.couchplay.shared.model.WatchedIndex
import dev.couchplay.shared.model.WatchedTitleRecord
import dev.couchplay.shared.platform.KeyValueSecretStore
import dev.couchplay.shared.platform.TextFileStore
import dev.couchplay.shared.platform.currentTimeMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class ProfileSimklCache(
    val profileId: String = "",
    val shows: List<SimklWatchingShow> = emptyList(),
    val upcomingCache: Map<String, SimklUpcomingCacheEntry> = emptyMap(),
    val watched: List<MediaItem> = emptyList(),
    val watchlist: List<MediaItem> = emptyList(),
    val watchingItems: List<MediaItem> = emptyList(),
    val upcoming: List<MediaItem> = emptyList(),
    val favoriteMovies: List<MediaItem> = emptyList(),
    val favoriteShows: List<MediaItem> = emptyList(),
    val collection: List<MediaItem> = emptyList(),
    val episodesCount: Int = 0,
    val stats: SimklUserStats = SimklUserStats(),
    val recMovies: List<MediaItem> = emptyList(),
    val recShows: List<MediaItem> = emptyList(),
    val showHistories: List<ShowWatchedHistory> = emptyList(),
    val lastSyncedAtMs: Long = 0L,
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

    private var recommendationShuffleNonce = 0
    private var rateLimitUntilMs = 0L
    private var syncInFlight = false

    private var pollJob: Job? = null
    private var metaEnrichJob: Job? = null
    private var upcomingResolveJob: Job? = null
    private val dedupeMap = HashMap<String, Long>()
    private val retryQueue = ArrayList<String>()

    /** Optional hook invoked after Simkl config or tokens change so cloud backup stays current. */
    var onStateChanged: (() -> Unit)? = null

    init {
        hydrateFromCacheForActiveProfile()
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
            cached.shows.isNotEmpty()
        if (!hasAnyLibrary) return
        _watchingShows.value = cached.shows
        _userStats.value = cached.stats
        val bundle = SimklLibraryBundle(
            watched = cached.watched,
            watchlist = cached.watchlist,
            watching = cached.watchingItems,
            upcoming = cached.upcoming,
            favoriteMovies = cached.favoriteMovies,
            favoriteShows = cached.favoriteShows,
            collection = cached.collection,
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
        dedupeMap.clear()
        retryQueue.clear()
        rateLimitUntilMs = 0L
        syncInFlight = false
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
                        val uname = client.fetchUsername(cid, poll.accessToken)
                        val cur = syncRepository.activeProfileState.value.simkl
                        syncRepository.updateSimklConfig(
                            cur.copy(
                                enabled = true,
                                connected = true,
                                clientIdStored = true,
                                username = uname,
                            ),
                        )
                        syncWatchingNow()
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
        val pid = activeProfileId()
        val cid = getClientId(pid)
        val tok = secretStore.getSecret(keyRefreshToken(pid)).ifBlank {
            secretStore.getSecret(keyAccessToken(pid))
        }
        client.revokeToken(cid, tok)
        secretStore.removeSecret(keyAccessToken(pid))
        secretStore.removeSecret(keyRefreshToken(pid))
        secretStore.removeSecret(keyExpiresAt(pid))
        val cur = syncRepository.activeProfileState.value.simkl
        syncRepository.updateSimklConfig(cur.copy(connected = false, username = ""))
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

    fun reshuffleRecommendations() {
        val cfg = syncRepository.activeProfileState.value.simkl
        if (!cfg.connected) return
        recommendationShuffleNonce++
        scope.launch {
            val pid = activeProfileId()
            val cid = getClientId(pid)
            val at = ensureFreshToken(pid) ?: return@launch
            _recommendations.value = client.fetchPersonalizedRecommendations(
                clientId = cid,
                accessToken = at,
                watchingShows = _watchingShows.value,
                library = _libraryBundle.value,
                watchedIndex = _completedWatchedIndex.value,
                shuffleNonce = recommendationShuffleNonce,
            )
        }
    }

    suspend fun syncWatchingNow(forceRefreshUpcoming: Boolean = false): Int {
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
        val pid = activeProfileId()
        val cid = getClientId(pid)
        var at = ensureFreshToken(pid)
        if (cid.isBlank() || at.isNullOrBlank()) {
            _syncStatus.value = SimklSyncStatus.AUTH_EXPIRED
            _syncErrorMessage.value = "Simkl session expired — Reconnect"
            return _watchingShows.value.count { it.hasUnwatchedEpisodes }
        }

        // Respect rate-limit backoff unless user explicitly triggered manual Sync
        val nowMs = currentTimeMillis()
        if (!forceRefreshUpcoming && rateLimitUntilMs > nowMs) {
            _syncStatus.value = SimklSyncStatus.RATE_LIMITED
            return _watchingShows.value.count { it.hasUnwatchedEpisodes }
        }
        if (syncInFlight && !forceRefreshUpcoming) {
            return _watchingShows.value.count { it.hasUnwatchedEpisodes }
        }

        syncInFlight = true
        _syncStatus.value = SimklSyncStatus.SYNCING
        _syncErrorMessage.value = null
        try {
            // Whenever local library cache is empty (or on baseline sync), NEVER pass date_from — always fetch full library
            var unified = client.fetchUnifiedAllItems(cid, at, dateFromIso = null)
            if (unified.authExpired) {
                // Attempt one OAuth refresh before declaring the session expired
                val rt = secretStore.getSecret(keyRefreshToken(pid))
                if (rt.isNotBlank()) {
                    val refreshed = client.refreshAccessToken(cid, rt)
                    if (refreshed.status == SimklPollStatus.SUCCESS && refreshed.accessToken.isNotBlank()) {
                        saveTokens(pid, refreshed.accessToken, refreshed.refreshToken, refreshed.expiresInSec)
                        at = refreshed.accessToken
                        unified = client.fetchUnifiedAllItems(cid, at, dateFromIso = null)
                    }
                }
            }

            if (unified.authExpired) {
                _syncStatus.value = SimklSyncStatus.AUTH_EXPIRED
                _syncErrorMessage.value = "Simkl session expired — Reconnect"
                return _watchingShows.value.count { it.hasUnwatchedEpisodes }
            }
            if (unified.rateLimited) {
                val backoffMs = (unified.retryAfterSec.coerceIn(60L, 1800L)) * 1000L
                rateLimitUntilMs = currentTimeMillis() + backoffMs
                _syncStatus.value = SimklSyncStatus.RATE_LIMITED
                val mins = ((unified.retryAfterSec + 59L) / 60L).coerceAtLeast(1L)
                _syncErrorMessage.value = "Simkl API limit reached — retry in ~${mins}m"
                // Preserve any cached library data rather than wiping it!
                return _watchingShows.value.count { it.hasUnwatchedEpisodes }
            }
            if (!unified.success) {
                _syncStatus.value = SimklSyncStatus.ERROR
                _syncErrorMessage.value = unified.errorMessage.ifBlank { "Unable to reach Simkl" }
                return _watchingShows.value.count { it.hasUnwatchedEpisodes }
            }

            rateLimitUntilMs = 0L
            val effectiveToken = at!!
            val shows = unified.watchingShows
            val ptw = unified.planToWatch
            val completedIndex = unified.completedIndex
            val needsEpisodeFallback = shows.any { it.watchedEpisodesCount > 0 } &&
                unified.showWatchedHistories.all { it.watchedEpisodes.isEmpty() }
            val showHistories = if (needsEpisodeFallback) {
                val fetched = runCatching {
                    client.fetchShowsEpisodeHistory(cid, effectiveToken)
                }.getOrDefault(emptyList())
                WatchedIndex.mergeShowHistories(unified.showWatchedHistories, fetched)
            } else {
                unified.showWatchedHistories
            }

            // Fetch userId ONCE, then load stats + real Favorites playlists in parallel
            val knownUserId = runCatching { client.fetchUserId(cid, effectiveToken) }.getOrNull()
            val (stats, favPair) = coroutineScope {
                val statsDef = async {
                    runCatching { client.fetchUserStats(cid, effectiveToken, knownUserId) }.getOrDefault(SimklUserStats())
                }
                val favDef = async {
                    runCatching { client.fetchRealFavoritesLists(cid, effectiveToken, knownUserId) }
                        .getOrDefault(emptyList<MediaItem>() to emptyList())
                }
                statsDef.await() to favDef.await()
            }
            val prevLibrary = _libraryBundle.value
            val prevStats = _userStats.value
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
            val library = unified.library.copy(
                favoriteMovies = favMovies,
                favoriteShows = favShows,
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
            val cachedUpcoming = client.applyCachedUpcomingResolutions(mergedCandidates, savedCache.upcomingCache)
            val calendarLibrary = library.copy(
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
                val updatedLib = _libraryBundle.value.copy(upcoming = resolvedUpcoming)
                _libraryBundle.value = updatedLib
                saveProfileCache(_watchingShows.value, nextUpcomingCache, updatedLib, _userStats.value, _recommendations.value)
            }

            // Only re-fetch Simkl seed recommendations if cache is empty or stale (>6h) to avoid burning Simkl API quota
            val recsStale = _recommendations.value.isEmpty ||
                (currentTimeMillis() - savedCache.lastSyncedAtMs > 6L * 60L * 60L * 1000L) ||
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
                        )
                    }.getOrDefault(SimklRecommendations())
                    if (!fetchedRecs.isEmpty) {
                        _recommendations.value = fetchedRecs
                        saveProfileCache(_watchingShows.value, loadProfileCache().upcomingCache, _libraryBundle.value, _userStats.value, fetchedRecs)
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
            return shows.count { it.hasUnwatchedEpisodes }
        } finally {
            syncInFlight = false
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
    ): SimklCandidate? {
        val cfg = syncRepository.activeProfileState.value.simkl
        if (!cfg.enabled || !cfg.connected) return null
        val pid = activeProfileId()
        val cid = getClientId(pid)
        val at = ensureFreshToken(pid) ?: return null
        val cache = _watchingShows.value.ifEmpty { loadWatchingCache() }
        val cand = client.resolveCandidate(cid, at, item, season, episode, episodeTitle, cache) ?: return null
        if (isRecentlyMarked(cand.dedupeKey())) return null
        return cand
    }

    suspend fun markWatched(candidate: SimklCandidate): SimklMarkResult {
        val pid = activeProfileId()
        val cid = getClientId(pid)
        val at = ensureFreshToken(pid)
            ?: return SimklMarkResult(SimklMarkStatus.NOT_SIGNED_IN, message = "Connect Simkl in Settings")
        val (result, queuedPayload) = client.markWatched(cid, at, candidate)
        if (result.status == SimklMarkStatus.QUEUED_OFFLINE && queuedPayload != null) {
            markDedupe(candidate.dedupeKey())
            retryQueue.add(queuedPayload)
            if (!candidate.isShow) {
                _completedWatchedIndex.value = _completedWatchedIndex.value + WatchedIndex.fromRecords(
                    listOf(
                        WatchedTitleRecord(
                            type = MediaType.MOVIE,
                            title = candidate.title,
                            year = candidate.year.takeIf { it > 1900 },
                            canonicalId = if (candidate.simklId > 0L) "simkl_${candidate.simklId}" else null,
                        ),
                    ),
                )
            } else if (candidate.season > 0 && candidate.episode > 0) {
                _completedWatchedIndex.value = _completedWatchedIndex.value + WatchedIndex(
                    showHistories = listOf(
                        ShowWatchedHistory(
                            simklId = candidate.simklId.takeIf { it > 0L },
                            canonicalId = if (candidate.simklId > 0L) "simkl_${candidate.simklId}" else null,
                            title = candidate.title,
                            year = candidate.year.takeIf { it > 1900 },
                            watchedEpisodes = setOf(EpisodeKey(candidate.season, candidate.episode)),
                            lastSeason = candidate.season,
                            lastEpisode = candidate.episode,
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
                            canonicalId = if (candidate.simklId > 0L) "simkl_${candidate.simklId}" else null,
                        ),
                    ),
                )
            } else if (candidate.season > 0 && candidate.episode > 0) {
                _completedWatchedIndex.value = _completedWatchedIndex.value + WatchedIndex(
                    showHistories = listOf(
                        ShowWatchedHistory(
                            simklId = candidate.simklId.takeIf { it > 0L },
                            canonicalId = if (candidate.simklId > 0L) "simkl_${candidate.simklId}" else null,
                            title = candidate.title,
                            year = candidate.year.takeIf { it > 1900 },
                            watchedEpisodes = setOf(EpisodeKey(candidate.season, candidate.episode)),
                            lastSeason = candidate.season,
                            lastEpisode = candidate.episode,
                        ),
                    ),
                )
            }
            syncWatchingNow()
        }
        return result
    }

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

    suspend fun unmarkWatched(item: MediaItem): Boolean {
        _completedWatchedIndex.value = _completedWatchedIndex.value.without(item)
        val curLib = _libraryBundle.value
        val updatedLib = curLib.copy(
            watched = curLib.watched.filterNot { matchesMediaItem(it, item) },
        )
        _libraryBundle.value = updatedLib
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
        val ok = client.removeWatchedHistory(cid, at, item, resolvedSimklId)
        if (ok) {
            scope.launch { syncWatchingNow() }
        }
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
        if (ok) {
            scope.launch { syncWatchingNow() }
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
        if (ok) {
            scope.launch { syncWatchingNow() }
        }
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

    private suspend fun flushRetryQueue(cid: String, at: String) {
        if (retryQueue.isEmpty()) return
        val snapshot = retryQueue.toList()
        val remaining = ArrayList<String>()
        for (payload in snapshot) {
            if (!client.postQueuedPayload(cid, at, payload)) remaining.add(payload)
        }
        retryQueue.clear()
        retryQueue.addAll(remaining)
    }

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
    ) {
        val pid = activeProfileId()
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
                        upcoming = library.upcoming,
                        favoriteMovies = library.favoriteMovies,
                        favoriteShows = library.favoriteShows,
                        collection = library.collection,
                        episodesCount = library.episodesCount,
                        stats = stats,
                        recMovies = recs.movies,
                        recShows = recs.shows,
                        showHistories = showHistories,
                        lastSyncedAtMs = currentTimeMillis(),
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

    private fun loadWatchingCache(): List<SimklWatchingShow> = loadProfileCache().shows

    companion object {
        private const val DEDUPE_TTL_MS = 12L * 60L * 60L * 1000L
    }
}
