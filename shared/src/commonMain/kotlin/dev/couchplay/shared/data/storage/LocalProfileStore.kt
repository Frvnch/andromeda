package dev.couchplay.shared.data.storage

import dev.couchplay.shared.data.cloud.CloudAccountClient
import dev.couchplay.shared.data.cloud.CloudProfileSnapshot
import dev.couchplay.shared.data.update.UpdateCheckPersistence
import dev.couchplay.shared.model.AppStoreRoot
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaSourceConfig
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.PlayerSettings
import dev.couchplay.shared.model.ProfileAvatarCatalog
import dev.couchplay.shared.model.ProfileDataState
import dev.couchplay.shared.model.ShowProgressResolver
import dev.couchplay.shared.model.SimklProfileConfig
import dev.couchplay.shared.model.SourceType
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.model.LiveLibrary
import dev.couchplay.shared.model.newest
import dev.couchplay.shared.model.UserProfile
import dev.couchplay.shared.model.WatchProgress
import dev.couchplay.shared.platform.KeyValueSecretStore
import dev.couchplay.shared.platform.TextFileStore
import dev.couchplay.shared.platform.currentTimeMillis
import dev.couchplay.shared.platform.randomShortId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class LocalProfileStore(
    private val fileStore: TextFileStore,
    private val secretStore: KeyValueSecretStore,
) : SyncRepository {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val mutex = Mutex()
    private var root: AppStoreRoot = loadOrSeed()

    private val _activeProfileState = MutableStateFlow(resolveActiveProfileState(root))
    override val activeProfileState: StateFlow<ProfileDataState> = _activeProfileState.asStateFlow()

    private val _allProfiles = MutableStateFlow(root.profiles.map { it.profile })
    override val allProfiles: StateFlow<List<UserProfile>> = _allProfiles.asStateFlow()

    private val _onboardingCompleted = MutableStateFlow(root.onboardingCompleted)
    override val onboardingCompleted: StateFlow<Boolean> = _onboardingCompleted.asStateFlow()

    private val _cloudBaseUrl = MutableStateFlow(
        CloudAccountClient.normalizeBaseUrl(root.cloudBaseUrl).ifBlank { CloudAccountClient.DEFAULT_CLOUD_BASE_URL },
    )
    override val cloudBaseUrl: StateFlow<String> = _cloudBaseUrl.asStateFlow()

    override suspend fun switchProfile(profileId: String) {
        mutex.withLock {
            if (root.profiles.none { it.profile.id == profileId }) return
            root = root.copy(activeProfileId = profileId)
            persistAndEmitLocked()
        }
    }

    override suspend fun createProfile(
        name: String,
        avatarColorHex: String,
        avatarId: String?,
    ): UserProfile {
        val cleanName = name.trim().ifEmpty { "Friend" }
        val cleanAvatarId = ProfileAvatarCatalog.sanitizeAvatarId(avatarId)
        val now = currentTimeMillis()
        val profile = UserProfile(
            id = "prof_${randomShortId(8)}",
            name = cleanName,
            avatarId = cleanAvatarId,
            avatarColorHex = avatarColorHex,
            isOwner = false,
            createdAtMs = now,
            updatedAtMs = now,
        )
        val inheritedGlobal = root.preservedGlobalSources
        val initialState = ProfileDataState(
            profile = profile,
            sources = (defaultSources(now) + inheritedGlobal).distinctBy { it.id }.mapIndexed { i, s -> s.copy(sortOrder = i) },
            simkl = SimklProfileConfig(enabled = false),
        )
        mutex.withLock {
            root = root.copy(
                activeProfileId = profile.id,
                profiles = root.profiles + initialState,
            )
            persistAndEmitLocked()
        }
        return profile
    }

    override suspend fun completeOnboardingProfile(
        name: String,
        avatarColorHex: String,
        replaceInitialProfile: Boolean,
        avatarId: String?,
    ): UserProfile {
        val cleanName = name.trim().ifEmpty { "Member" }
        val cleanAvatarId = ProfileAvatarCatalog.sanitizeAvatarId(avatarId)
        val now = currentTimeMillis()
        mutex.withLock {
            if (replaceInitialProfile && root.profiles.size == 1) {
                val existing = root.profiles.first()
                val updatedProfile = existing.profile.copy(
                    name = cleanName,
                    avatarId = cleanAvatarId ?: existing.profile.avatarId,
                    avatarColorHex = avatarColorHex,
                    updatedAtMs = now,
                )
                val updatedState = existing.copy(profile = updatedProfile)
                root = root.copy(
                    activeProfileId = updatedProfile.id,
                    profiles = listOf(updatedState),
                    onboardingCompleted = true,
                )
                persistAndEmitLocked()
                return updatedProfile
            }
            val profile = UserProfile(
                id = "prof_${randomShortId(8)}",
                name = cleanName,
                avatarId = cleanAvatarId,
                avatarColorHex = avatarColorHex,
                isOwner = root.profiles.isEmpty(),
                createdAtMs = now,
                updatedAtMs = now,
            )
            val initialState = ProfileDataState(
                profile = profile,
                sources = defaultSources(now),
                simkl = SimklProfileConfig(enabled = false),
            )
            root = root.copy(
                activeProfileId = profile.id,
                profiles = root.profiles + initialState,
                onboardingCompleted = true,
            )
            persistAndEmitLocked()
            return profile
        }
    }

    override suspend fun markOnboardingCompleted() {
        mutex.withLock {
            if (!root.onboardingCompleted) {
                root = root.copy(onboardingCompleted = true)
                persistAndEmitLocked()
            }
        }
    }

    override suspend fun resetOnboardingCompleted() {
        mutex.withLock {
            if (root.onboardingCompleted) {
                root = root.copy(onboardingCompleted = false)
                persistAndEmitLocked()
            }
        }
    }

    override suspend fun upsertCloudViewerProfile(
        cloudUserId: String,
        username: String,
        avatarColorHex: String,
        avatarImageUrl: String?,
        snapshot: CloudProfileSnapshot,
        replaceInitialProfile: Boolean,
        avatarId: String?,
    ): UserProfile {
        val cleanName = username.trim().ifEmpty { "Viewer" }
        val cleanAvatarId = ProfileAvatarCatalog.sanitizeAvatarId(avatarId)
        val now = currentTimeMillis()
        mutex.withLock {
            val existingByCloud = root.profiles.firstOrNull { it.profile.cloudUserId == cloudUserId }
            val safeCustomSources = snapshot.customSources.filterNot {
                isBuiltInCatalogSource(it) || it.type == SourceType.TORBOX || it.type == SourceType.DEMO
            }

            if (existingByCloud != null) {
                val keptTorbox = existingByCloud.sources.filter { it.type == SourceType.TORBOX }
                val mergedSources = (listOf(builtInTmdbSource(now)) + keptTorbox + safeCustomSources)
                    .distinctBy { it.id }
                    .mapIndexed { idx, s -> s.copy(sortOrder = idx) }
                val updatedProfile = existingByCloud.profile.copy(
                    name = cleanName,
                    avatarId = cleanAvatarId ?: existingByCloud.profile.avatarId,
                    avatarColorHex = avatarColorHex.ifBlank { existingByCloud.profile.avatarColorHex },
                    avatarImagePath = avatarImageUrl ?: existingByCloud.profile.avatarImagePath,
                    lastCloudSyncMs = now,
                    updatedAtMs = now,
                )
                val updatedState = existingByCloud.copy(
                    profile = updatedProfile,
                    playerSettings = snapshot.playerSettings,
                    preferences = snapshot.preferences.copy(
                        liveLibrary = existingByCloud.preferences.liveLibrary.newest(snapshot.preferences.liveLibrary),
                    ),
                    progress = snapshot.progress.filterNot { isLiveSportsProgress(it) },
                    simkl = snapshot.simkl,
                    sources = mergedSources,
                )
                root = root.copy(
                    activeProfileId = updatedProfile.id,
                    profiles = root.profiles.map { if (it.profile.id == updatedProfile.id) updatedState else it },
                    onboardingCompleted = true,
                )
                persistAndEmitLocked()
                return updatedProfile
            }

            val inheritedGlobal = root.preservedGlobalSources.filter {
                it.type == SourceType.TORBOX || (it.type == SourceType.STREMIO_ADDON && !isBuiltInCatalogSource(it))
            }
            val mergedSources = (listOf(builtInTmdbSource(now)) + inheritedGlobal + safeCustomSources)
                .distinctBy { it.id }
                .mapIndexed { idx, s -> s.copy(sortOrder = idx) }

            if (replaceInitialProfile && root.profiles.size == 1 && root.profiles.first().profile.cloudUserId == null && !root.profiles.first().profile.isAdmin) {
                val initial = root.profiles.first()
                val updatedProfile = initial.profile.copy(
                    name = cleanName,
                    avatarId = cleanAvatarId,
                    avatarColorHex = avatarColorHex.ifBlank { "#8AB4F8" },
                    avatarImagePath = avatarImageUrl,
                    isOwner = false,
                    isAdmin = false,
                    cloudUserId = cloudUserId,
                    lastCloudSyncMs = now,
                    updatedAtMs = now,
                )
                val updatedState = initial.copy(
                    profile = updatedProfile,
                    playerSettings = snapshot.playerSettings,
                    preferences = snapshot.preferences,
                    progress = snapshot.progress.filterNot { isLiveSportsProgress(it) },
                    simkl = snapshot.simkl,
                    sources = mergedSources,
                )
                root = root.copy(
                    activeProfileId = updatedProfile.id,
                    profiles = listOf(updatedState),
                    onboardingCompleted = true,
                )
                persistAndEmitLocked()
                return updatedProfile
            }

            val profile = UserProfile(
                id = "prof_${randomShortId(8)}",
                name = cleanName,
                avatarId = cleanAvatarId,
                avatarColorHex = avatarColorHex.ifBlank { "#8AB4F8" },
                avatarImagePath = avatarImageUrl,
                isOwner = false,
                isAdmin = false,
                cloudUserId = cloudUserId,
                lastCloudSyncMs = now,
                createdAtMs = now,
                updatedAtMs = now,
            )
            val newState = ProfileDataState(
                profile = profile,
                playerSettings = snapshot.playerSettings,
                preferences = snapshot.preferences,
                progress = snapshot.progress.filterNot { isLiveSportsProgress(it) },
                simkl = snapshot.simkl,
                sources = mergedSources,
            )
            root = root.copy(
                activeProfileId = profile.id,
                profiles = root.profiles + newState,
                onboardingCompleted = true,
            )
            persistAndEmitLocked()
            return profile
        }
    }

    override suspend fun applyCloudStateToProfile(
        profileId: String,
        username: String?,
        avatarColorHex: String?,
        avatarImageUrl: String?,
        snapshot: CloudProfileSnapshot,
        lastSyncedAtMs: Long,
        forceOverwrite: Boolean,
        avatarId: String?,
    ) {
        val now = currentTimeMillis()
        val cleanAvatarId = ProfileAvatarCatalog.sanitizeAvatarId(avatarId)
        mutex.withLock {
            val safeCustom = snapshot.customSources.filterNot {
                isBuiltInCatalogSource(it) || it.type == SourceType.TORBOX || it.type == SourceType.DEMO
            }
            val updatedProfiles = root.profiles.map { state ->
                if (state.profile.id != profileId) {
                    state
                } else {
                    val keptTorbox = state.sources.filter { it.type == SourceType.TORBOX }
                    val mergedSources = if (safeCustom.isNotEmpty()) {
                        (listOf(builtInTmdbSource(now)) + keptTorbox + safeCustom)
                            .distinctBy { it.id }
                            .mapIndexed { idx, s -> s.copy(sortOrder = idx) }
                    } else {
                        state.sources
                    }
                    state.copy(
                        profile = state.profile.copy(
                            name = username?.trim()?.takeIf { it.isNotEmpty() } ?: state.profile.name,
                            avatarId = cleanAvatarId ?: state.profile.avatarId,
                            avatarColorHex = avatarColorHex?.takeIf { it.isNotBlank() } ?: state.profile.avatarColorHex,
                            avatarImagePath = avatarImageUrl ?: state.profile.avatarImagePath,
                            lastCloudSyncMs = maxOf(lastSyncedAtMs, state.profile.lastCloudSyncMs),
                            updatedAtMs = now,
                        ),
                        playerSettings = if (forceOverwrite || snapshot.playerSettings.updatedAtMs > state.playerSettings.updatedAtMs) {
                            snapshot.playerSettings
                        } else {
                            state.playerSettings
                        },
                        preferences = run {
                            val basePrefs = if (forceOverwrite || snapshot.preferences.updatedAtMs > state.preferences.updatedAtMs) {
                                snapshot.preferences
                            } else {
                                state.preferences
                            }
                            // Always merge Continue Watching dismissal tombstones by latest timestamp so a removed
                            // title never resurrects from stale cloud/local snapshots.
                            val mergedDismissed = LinkedHashMap(state.preferences.dismissedContinueWatching)
                            snapshot.preferences.dismissedContinueWatching.forEach { (k, ts) ->
                                val prev = mergedDismissed[k] ?: 0L
                                if (ts > prev) mergedDismissed[k] = ts
                            }
                            basePrefs.copy(
                                dismissedContinueWatching = mergedDismissed,
                                liveLibrary = state.preferences.liveLibrary.newest(snapshot.preferences.liveLibrary),
                            )
                        },
                        progress = run {
                            val mergedDismissed = LinkedHashMap(state.preferences.dismissedContinueWatching)
                            snapshot.preferences.dismissedContinueWatching.forEach { (k, ts) ->
                                val prev = mergedDismissed[k] ?: 0L
                                if (ts > prev) mergedDismissed[k] = ts
                            }
                            if (forceOverwrite) {
                                snapshot.progress.filterNot { isLiveSportsProgress(it) || isProgressDismissed(it, mergedDismissed) }
                            } else if (snapshot.progress.isNotEmpty()) {
                                mergeWatchProgressLists(state.progress, snapshot.progress, mergedDismissed)
                            } else {
                                state.progress.filterNot { isLiveSportsProgress(it) || isProgressDismissed(it, mergedDismissed) }
                            }
                        },
                        simkl = if (forceOverwrite || snapshot.simkl.updatedAtMs > state.simkl.updatedAtMs) {
                            snapshot.simkl
                        } else {
                            state.simkl
                        },
                        sources = mergedSources,
                    )
                }
            }
            root = root.copy(profiles = updatedProfiles)
            persistAndEmitLocked()
        }
    }

    override suspend fun markActiveProfileAsAdmin(isAdmin: Boolean) {
        val now = currentTimeMillis()
        mutex.withLock {
            updateActiveProfileLocked { state ->
                state.copy(
                    profile = state.profile.copy(
                        isAdmin = isAdmin,
                        isOwner = if (isAdmin) true else state.profile.isOwner,
                        updatedAtMs = now,
                    ),
                )
            }
        }
    }

    override suspend fun setCloudBaseUrl(url: String) {
        val normalized = CloudAccountClient.normalizeBaseUrl(url)
        mutex.withLock {
            root = root.copy(cloudBaseUrl = normalized)
            persistAndEmitLocked()
        }
    }

    override suspend fun updateProfileLastSync(profileId: String, syncedAtMs: Long) {
        mutex.withLock {
            root = root.copy(
                profiles = root.profiles.map { state ->
                    if (state.profile.id == profileId) {
                        state.copy(profile = state.profile.copy(lastCloudSyncMs = syncedAtMs))
                    } else {
                        state
                    }
                },
            )
            persistAndEmitLocked()
        }
    }

    override suspend fun updateProfileAvatar(
        profileId: String,
        avatarColorHex: String?,
        avatarImagePath: String?,
        clearImage: Boolean,
        avatarId: String?,
    ) {
        val now = currentTimeMillis()
        val sanitizedAvatarId = if (avatarId != null) ProfileAvatarCatalog.sanitizeAvatarId(avatarId) else null
        mutex.withLock {
            val updatedProfiles = root.profiles.map { state ->
                if (state.profile.id != profileId) {
                    state
                } else {
                    val nextImage = when {
                        clearImage -> null
                        avatarImagePath != null -> avatarImagePath.trim().ifEmpty { null }
                        else -> state.profile.avatarImagePath
                    }
                    val nextAvatarId = when {
                        sanitizedAvatarId != null -> sanitizedAvatarId
                        else -> state.profile.avatarId
                    }
                    state.copy(
                        profile = state.profile.copy(
                            avatarId = nextAvatarId,
                            avatarColorHex = avatarColorHex ?: state.profile.avatarColorHex,
                            avatarImagePath = nextImage,
                            updatedAtMs = now,
                        ),
                    )
                }
            }
            root = root.copy(profiles = updatedProfiles)
            persistAndEmitLocked()
        }
    }

    override suspend fun updateProfileIdentity(
        profileId: String,
        name: String?,
        usernameChangedAt: Long?,
        canHostWatchParty: Boolean?,
    ) {
        val now = currentTimeMillis()
        mutex.withLock {
            val updatedProfiles = root.profiles.map { state ->
                if (state.profile.id != profileId) {
                    state
                } else {
                    state.copy(
                        profile = state.profile.copy(
                            name = name?.trim()?.takeIf { it.isNotBlank() } ?: state.profile.name,
                            usernameChangedAt = usernameChangedAt ?: state.profile.usernameChangedAt,
                            canHostWatchParty = canHostWatchParty ?: state.profile.canHostWatchParty,
                            updatedAtMs = now,
                        ),
                    )
                }
            }
            root = root.copy(profiles = updatedProfiles)
            persistAndEmitLocked()
        }
    }

    override suspend fun signOutAndRemoveProfile(profileId: String): List<UserProfile> {
        return mutex.withLock {
            val target = root.profiles.firstOrNull { it.profile.id == profileId }
            // Preserve global server/Admin configs (TorBox sources + custom Stremio add-ons) without deleting TorBox keys
            val nextPreserved = if (target != null) {
                val carry = target.sources.filter { src ->
                    src.type == SourceType.TORBOX || (src.type == SourceType.STREMIO_ADDON && !isBuiltInCatalogSource(src))
                }
                (root.preservedGlobalSources + carry).distinctBy { it.id }
            } else {
                root.preservedGlobalSources
            }

            // Clear ONLY this signed-out profile's device session & Simkl tokens (never global TorBox keys or cloud URL)
            secretStore.removeSecret("cloud_session_$profileId")
            secretStore.removeSecret("simkl_${profileId}_client_id")
            secretStore.removeSecret("simkl_${profileId}_access")
            secretStore.removeSecret("simkl_${profileId}_refresh")
            secretStore.removeSecret("simkl_${profileId}_expires_at")

            val remaining = root.profiles.filterNot { it.profile.id == profileId }
            val nextActive = when {
                remaining.isEmpty() -> ""
                root.activeProfileId == profileId -> remaining.first().profile.id
                else -> root.activeProfileId
            }
            root = root.copy(
                activeProfileId = nextActive,
                profiles = remaining,
                onboardingCompleted = false,
                preservedGlobalSources = nextPreserved,
            )
            persistAndEmitLocked()
            remaining.map { it.profile }
        }
    }

    override suspend fun deleteProfile(profileId: String) {
        mutex.withLock {
            if (root.profiles.size <= 1) return
            val target = root.profiles.firstOrNull { it.profile.id == profileId } ?: return
            if (target.profile.isOwner) return
            // Clean up any secrets associated with the deleted profile
            secretStore.removeSecret("simkl_${profileId}_client_id")
            secretStore.removeSecret("simkl_${profileId}_access")
            secretStore.removeSecret("simkl_${profileId}_refresh")
            secretStore.removeSecret("simkl_${profileId}_expires_at")
            secretStore.removeSecret("cloud_session_$profileId")
            target.sources.forEach { src ->
                if (src.jellyfinTokenKey.isNotBlank()) secretStore.removeSecret(src.jellyfinTokenKey)
                if (src.torboxTokenKey.isNotBlank()) secretStore.removeSecret(src.torboxTokenKey)
            }
            val remaining = root.profiles.filterNot { it.profile.id == profileId }
            val nextActive = if (root.activeProfileId == profileId) {
                remaining.first().profile.id
            } else {
                root.activeProfileId
            }
            root = root.copy(activeProfileId = nextActive, profiles = remaining)
            persistAndEmitLocked()
        }
    }

    override suspend fun upsertProgress(progress: WatchProgress) {
        if (isLiveSportsProgress(progress)) return
        val now = currentTimeMillis()
        val stamped = progress.copy(updatedAtMs = maxOf(progress.updatedAtMs, now))
        mutex.withLock {
            updateActiveProfileLocked { state ->
                val key = stamped.itemProgressKey()
                val filtered = state.progress.filterNot {
                    it.itemProgressKey() == key || isLiveSportsProgress(it)
                }
                val updatedList = (listOf(stamped) + filtered)
                    .sortedByDescending { it.updatedAtMs }
                    .take(1000)
                state.copy(progress = updatedList)
            }
        }
    }

    override suspend fun removeProgress(canonicalId: String, season: Int, episode: Int) {
        mutex.withLock {
            updateActiveProfileLocked { state ->
                val filtered = state.progress.filterNot {
                    it.canonicalId == canonicalId &&
                        (season <= 0 || (it.season == season && it.episode == episode))
                }
                state.copy(progress = filtered)
            }
        }
    }

    override suspend fun clearRewatch(canonicalId: String) {
        val now = currentTimeMillis()
        mutex.withLock {
            updateActiveProfileLocked { state ->
                val updated = state.progress.mapNotNull { wp ->
                    if (wp.canonicalId == canonicalId && wp.isRewatch && !wp.completed) {
                        if (wp.previouslyWatched) {
                            wp.copy(
                                isRewatch = false,
                                completed = true,
                                positionMs = wp.durationMs.coerceAtLeast(1_000L),
                                durationMs = wp.durationMs.coerceAtLeast(1_000L),
                                updatedAtMs = now,
                            )
                        } else {
                            null
                        }
                    } else {
                        wp
                    }
                }
                state.copy(progress = updated)
            }
        }
    }

    override fun getContinueWatching(includeCompletedSeries: Boolean): List<WatchProgress> {
        val state = _activeProfileState.value
        val all = state.progress
        val dismissed = state.preferences.dismissedContinueWatching
        val seenSeries = HashSet<String>()
        val result = ArrayList<WatchProgress>()
        for (p in all.sortedByDescending { it.updatedAtMs }) {
            if (isLiveSportsProgress(p)) continue
            if (p.completed) {
                if (!includeCompletedSeries || state.simkl.connected || p.mediaType != MediaType.SERIES ||
                    p.season <= 0 || p.episode <= 0
                ) continue
            } else if (!p.isRewatch && p.positionMs < MIN_CONTINUE_WATCHING_MS) {
                continue
            }
            if (isProgressDismissed(p, dismissed, includeCompletedSeries)) continue
            if (p.mediaType == MediaType.SERIES) {
                if (!seenSeries.add(p.canonicalId)) continue
            }
            result.add(p)
            if (result.size >= 25) break
        }
        return result
    }

    override fun getProgressFor(canonicalId: String, season: Int, episode: Int): WatchProgress? {
        val list = _activeProfileState.value.progress
        return if (season > 0 && episode > 0) {
            list.firstOrNull { it.canonicalId == canonicalId && it.season == season && it.episode == episode }
        } else {
            list.firstOrNull { it.canonicalId == canonicalId }
        }
    }

    override fun getProgressForItem(item: MediaItem, season: Int, episode: Int): WatchProgress? {
        val list = _activeProfileState.value.progress
        val matches = list.filter { ShowProgressResolver.matchesProgress(it, item) }
        return if (item.type == MediaType.SERIES && season > 0 && episode > 0) {
            matches.firstOrNull { it.season == season && it.episode == episode }
        } else {
            matches.firstOrNull()
        }
    }

    override fun getAllProgressForItem(item: MediaItem): List<WatchProgress> =
        _activeProfileState.value.progress.filter { ShowProgressResolver.matchesProgress(it, item) }

    private fun isProgressDismissed(
        wp: WatchProgress,
        dismissed: Map<String, Long>,
        includeCompleted: Boolean = false,
    ): Boolean {
        if (dismissed.isEmpty() || (wp.completed && !includeCompleted)) return false
        val keys = buildList {
            if (wp.canonicalId.isNotBlank()) add(wp.canonicalId)
            wp.imdbId?.takeIf { it.isNotBlank() }?.let { add(it) }
            wp.tmdbId?.takeIf { it.isNotBlank() }?.let { add("tmdb:$it") }
            val normTitle = wp.title.lowercase().replace(Regex("[^a-z0-9]"), "")
            if (normTitle.length >= 3) add("title:$normTitle")
        }
        val maxDismissedAt = keys.mapNotNull { dismissed[it] }.maxOrNull() ?: return false
        return maxDismissedAt >= wp.updatedAtMs
    }

    private fun mergeWatchProgressLists(
        local: List<WatchProgress>,
        remote: List<WatchProgress>,
        dismissed: Map<String, Long> = emptyMap(),
    ): List<WatchProgress> {
        val merged = LinkedHashMap<String, WatchProgress>()
        for (wp in (local + remote)) {
            if (isLiveSportsProgress(wp)) continue
            if (isProgressDismissed(wp, dismissed)) continue
            val key = wp.itemProgressKey()
            val prev = merged[key]
            if (prev == null) {
                merged[key] = wp
            } else {
                val (newer, older) = if (wp.updatedAtMs >= prev.updatedAtMs) wp to prev else prev to wp
                val keepActiveRewatch = newer.isRewatch &&
                    !newer.completed &&
                    newer.rewatchStartedAtMs > 0L &&
                    newer.rewatchStartedAtMs >= older.updatedAtMs
                val mergedCompleted = if (keepActiveRewatch) false else (prev.completed || wp.completed)
                val mergedPreviouslyWatched = prev.previouslyWatched ||
                    wp.previouslyWatched ||
                    prev.completed ||
                    wp.completed
                merged[key] = newer.copy(
                    completed = mergedCompleted,
                    isRewatch = if (mergedCompleted) false else newer.isRewatch,
                    rewatchStartedAtMs = maxOf(prev.rewatchStartedAtMs, wp.rewatchStartedAtMs),
                    previouslyWatched = mergedPreviouslyWatched,
                    imdbId = newer.imdbId ?: prev.imdbId ?: wp.imdbId,
                    tmdbId = newer.tmdbId ?: prev.tmdbId ?: wp.tmdbId,
                )
            }
        }
        return merged.values
            .sortedByDescending { it.updatedAtMs }
            .take(1000)
    }

    override suspend fun updatePlayerSettings(settings: PlayerSettings) {
        val stamped = settings.copy(updatedAtMs = currentTimeMillis())
        mutex.withLock {
            updateActiveProfileLocked { it.copy(playerSettings = stamped) }
        }
    }

    override suspend fun updateUserPreferences(preferences: UserPreferences) {
        val stamped = preferences.copy(updatedAtMs = currentTimeMillis())
        mutex.withLock {
            updateActiveProfileLocked { state ->
                state.copy(preferences = stamped.copy(liveLibrary = state.preferences.liveLibrary))
            }
        }
    }

    override suspend fun updateLiveLibrary(profileId: String, cloudUserId: String?, library: LiveLibrary): Boolean =
        mutex.withLock {
            val state = root.profiles.firstOrNull { it.profile.id == root.activeProfileId } ?: return@withLock false
            if (state.profile.id != profileId || state.profile.cloudUserId != cloudUserId ||
                (state.preferences.liveLibrary?.updatedAtMs ?: 0L) >= library.updatedAtMs) return@withLock false
            // Independent timestamp so editing LIVE does not overwrite newer General settings.
            updateActiveProfileLocked { it.copy(preferences = it.preferences.copy(liveLibrary = library)) }
            true
        }

    override suspend fun resetAllSettings() {
        val now = currentTimeMillis()
        mutex.withLock {
            updateActiveProfileLocked { state ->
                state.copy(
                    playerSettings = PlayerSettings(updatedAtMs = now),
                    preferences = UserPreferences(
                        preferencesCompleted = state.preferences.preferencesCompleted,
                        updatedAtMs = now,
                    ),
                )
            }
        }
    }

    override suspend fun upsertSource(source: MediaSourceConfig) {
        val stamped = source.copy(updatedAtMs = currentTimeMillis())
        mutex.withLock {
            updateActiveProfileLocked { state ->
                val exists = state.sources.any { it.id == stamped.id }
                val updated = if (exists) {
                    state.sources.map { if (it.id == stamped.id) stamped else it }
                } else {
                    state.sources + stamped.copy(sortOrder = state.sources.size)
                }
                state.copy(sources = updated.sortedBy { it.sortOrder })
            }
        }
    }

    override suspend fun removeSource(sourceId: String) {
        if (sourceId == BUILTIN_TMDB_SOURCE_ID) return
        mutex.withLock {
            updateActiveProfileLocked { state ->
                val target = state.sources.firstOrNull { it.id == sourceId }
                if (target != null && target.jellyfinTokenKey.isNotBlank()) {
                    secretStore.removeSecret(target.jellyfinTokenKey)
                }
                if (target != null && target.torboxTokenKey.isNotBlank()) {
                    secretStore.removeSecret(target.torboxTokenKey)
                }
                state.copy(sources = state.sources.filterNot { it.id == sourceId })
            }
        }
    }

    override suspend fun toggleSource(sourceId: String, enabled: Boolean) {
        if (sourceId == BUILTIN_TMDB_SOURCE_ID) return
        val now = currentTimeMillis()
        mutex.withLock {
            updateActiveProfileLocked { state ->
                state.copy(
                    sources = state.sources.map {
                        if (it.id == sourceId) it.copy(enabled = enabled, updatedAtMs = now) else it
                    },
                )
            }
        }
    }

    override suspend fun updateSimklConfig(simkl: SimklProfileConfig) {
        val stamped = simkl.copy(updatedAtMs = currentTimeMillis())
        mutex.withLock {
            updateActiveProfileLocked { it.copy(simkl = stamped) }
        }
    }

    private fun updateActiveProfileLocked(transform: (ProfileDataState) -> ProfileDataState) {
        val activeId = root.activeProfileId
        val updatedProfiles = root.profiles.map {
            if (it.profile.id == activeId) transform(it) else it
        }
        root = root.copy(profiles = updatedProfiles)
        persistAndEmitLocked()
    }

    private fun persistAndEmitLocked() {
        fileStore.writeText(json.encodeToString(root))
        _activeProfileState.value = resolveActiveProfileState(root)
        _allProfiles.value = root.profiles.map { it.profile }
        _onboardingCompleted.value = root.onboardingCompleted
        _cloudBaseUrl.value = CloudAccountClient.normalizeBaseUrl(root.cloudBaseUrl)
            .ifBlank { CloudAccountClient.DEFAULT_CLOUD_BASE_URL }
    }

    private fun loadOrSeed(): AppStoreRoot {
        val raw = fileStore.readText()
        if (!raw.isNullOrBlank()) {
            try {
                val parsed = json.decodeFromString<AppStoreRoot>(raw)
                val migrated = migrateBuiltInCatalogSources(parsed)
                val sanitized = stripUnauthenticatedPlaceholderProfile(migrated)
                if (sanitized != parsed) {
                    fileStore.writeText(json.encodeToString(sanitized))
                }
                return sanitized
            } catch (_: Throwable) {
            }
        }
        return AppStoreRoot(
            version = 2,
            activeProfileId = "",
            profiles = emptyList(),
            onboardingCompleted = false,
        )
    }

    private fun stripUnauthenticatedPlaceholderProfile(store: AppStoreRoot): AppStoreRoot {
        val filteredProfiles = store.profiles.filterNot { pState ->
            val p = pState.profile
            p.id == LEGACY_DEFAULT_OWNER_ID &&
                p.name == "Profile 1" &&
                !p.isAdmin &&
                p.cloudUserId == null &&
                p.lastCloudSyncMs == 0L &&
                !pState.simkl.connected &&
                pState.progress.isEmpty()
        }
        if (filteredProfiles.isEmpty()) {
            return store.copy(
                activeProfileId = "",
                profiles = emptyList(),
                onboardingCompleted = false,
            )
        }
        val nextActive = if (filteredProfiles.any { it.profile.id == store.activeProfileId }) {
            store.activeProfileId
        } else {
            filteredProfiles.first().profile.id
        }
        return store.copy(
            activeProfileId = nextActive,
            profiles = filteredProfiles,
        )
    }

    private fun migrateBuiltInCatalogSources(store: AppStoreRoot): AppStoreRoot {
        val now = currentTimeMillis()
        var changed = false
        val updatedProfiles = store.profiles.map { pState ->
            val withoutLegacy = pState.sources.filterNot {
                it.id == LEGACY_CINEMETA_SOURCE_ID ||
                    it.id == LEGACY_DEMO_SOURCE_ID ||
                    it.type == SourceType.DEMO ||
                    it.baseUrl.contains("v3-cinemeta.strem.io", ignoreCase = true)
            }
            val existingTmdb = withoutLegacy.firstOrNull { it.id == BUILTIN_TMDB_SOURCE_ID }
            val rebuiltSources = if (existingTmdb != null && existingTmdb.enabled && existingTmdb.baseUrl == BUILTIN_TMDB_URL) {
                withoutLegacy
            } else {
                changed = true
                val others = withoutLegacy.filterNot { it.id == BUILTIN_TMDB_SOURCE_ID }
                listOf(builtInTmdbSource(now)) + others.mapIndexed { idx, s -> s.copy(sortOrder = idx + 1) }
            }
            val cleanedProgress = pState.progress.filterNot { isLiveSportsProgress(it) }
            val cleanedHomeRows = pState.preferences.homeRowOrder.filterNot { it == UserPreferences.ROW_LIVE_SPORTS_NOW }
            val cleanedPrefs = if (cleanedHomeRows != pState.preferences.homeRowOrder) {
                changed = true
                pState.preferences.copy(homeRowOrder = cleanedHomeRows)
            } else {
                pState.preferences
            }
            val sanitizedAvatarId = ProfileAvatarCatalog.sanitizeAvatarId(pState.profile.avatarId)
            val cleanedProfile = if (sanitizedAvatarId != pState.profile.avatarId) {
                changed = true
                pState.profile.copy(avatarId = sanitizedAvatarId)
            } else {
                pState.profile
            }
            if (cleanedProgress.size != pState.progress.size) changed = true
            if (withoutLegacy.size != pState.sources.size) changed = true
            if (rebuiltSources != pState.sources || cleanedProgress.size != pState.progress.size || cleanedPrefs != pState.preferences || cleanedProfile != pState.profile) {
                pState.copy(profile = cleanedProfile, sources = rebuiltSources, progress = cleanedProgress, preferences = cleanedPrefs)
            } else {
                pState
            }
        }
        return if (changed) store.copy(profiles = updatedProfiles) else store
    }

    override fun getUpdateCheckPersistence(): UpdateCheckPersistence = root.updateCheck

    override suspend fun saveUpdateCheckPersistence(persistence: UpdateCheckPersistence) {
        mutex.withLock {
            val previous = root.updateCheck
            root = root.copy(updateCheck = persistence.copy(
                lastSeenVersionCode = maxOf(previous.lastSeenVersionCode, persistence.lastSeenVersionCode),
                promptedOptInKeys = previous.promptedOptInKeys + persistence.promptedOptInKeys,
            ))
            persistAndEmitLocked()
        }
    }

    private fun resolveActiveProfileState(store: AppStoreRoot): ProfileDataState {
        return store.profiles.firstOrNull { it.profile.id == store.activeProfileId }
            ?: store.profiles.firstOrNull()
            ?: ProfileDataState(
                profile = UserProfile(
                    id = SIGNED_OUT_GUEST_ID,
                    name = "Sign In",
                    avatarColorHex = "#8AB4F8",
                    isOwner = false,
                    isAdmin = false,
                ),
                sources = (defaultSources() + store.preservedGlobalSources).distinctBy { it.id },
                simkl = SimklProfileConfig(enabled = false),
            )
    }

    companion object {
        const val SIGNED_OUT_GUEST_ID = "signed_out_guest"
        private const val LEGACY_DEFAULT_OWNER_ID = "prof_owner"
        const val BUILTIN_TMDB_SOURCE_ID = "src_tmdb"
        const val LEGACY_CINEMETA_SOURCE_ID = "src_cinemeta"
        const val LEGACY_DEMO_SOURCE_ID = "src_demo"
        const val BUILTIN_TMDB_BASE_URL = "https://tmdb.elfhosted.com"
        const val BUILTIN_TMDB_URL = "$BUILTIN_TMDB_BASE_URL/manifest.json"
        private const val BUILTIN_TMDB_FR_CONFIG_SEGMENT = "%7B%22language%22%3A%22fr-FR%22%7D"

        /**
         * Returns the French-configured `tmdb.elfhosted.com` URL when `langTag` is French (`fr-FR`),
         * ensuring localized titles, synopses, genres, and episode descriptions even without a
         * server-side TMDB v3 API key.
         */
        fun localizedTmdbAddonUrl(rawUrl: String, langTag: String): String {
            if (!langTag.startsWith("fr", ignoreCase = true)) return rawUrl
            val trimmed = rawUrl.trim()
            if (!trimmed.contains("tmdb.elfhosted.com", ignoreCase = true)) return rawUrl
            if (trimmed.contains(BUILTIN_TMDB_FR_CONFIG_SEGMENT, ignoreCase = true) || trimmed.contains("language", ignoreCase = true)) {
                return rawUrl
            }
            val cleanBase = trimmed.removeSuffix("/manifest.json").trimEnd('/')
            return if (trimmed.endsWith("/manifest.json", ignoreCase = true)) {
                "$cleanBase/$BUILTIN_TMDB_FR_CONFIG_SEGMENT/manifest.json"
            } else {
                "$cleanBase/$BUILTIN_TMDB_FR_CONFIG_SEGMENT"
            }
        }

        const val MIN_CONTINUE_WATCHING_MS = 180_000L

        fun isLiveSportsCanonicalId(canonicalId: String): Boolean =
            canonicalId.startsWith("sports::", ignoreCase = true) ||
                canonicalId.startsWith("live_sport", ignoreCase = true)

        fun isLiveSportsProgress(progress: WatchProgress): Boolean =
            isLiveSportsCanonicalId(progress.canonicalId) ||
                progress.streamUrlHint.contains("k=sports", ignoreCase = true) ||
                progress.streamUrlHint.contains("sports::", ignoreCase = true)

        fun isBuiltInCatalogSource(source: MediaSourceConfig): Boolean =
            source.id == BUILTIN_TMDB_SOURCE_ID ||
                source.id == LEGACY_CINEMETA_SOURCE_ID ||
                source.id == LEGACY_DEMO_SOURCE_ID ||
                source.type == SourceType.DEMO ||
                source.baseUrl.contains("v3-cinemeta.strem.io", ignoreCase = true)

        fun builtInTmdbSource(now: Long = currentTimeMillis()): MediaSourceConfig = MediaSourceConfig(
            id = BUILTIN_TMDB_SOURCE_ID,
            type = SourceType.STREMIO_ADDON,
            name = "TMDB (Movies & Series)",
            baseUrl = BUILTIN_TMDB_URL,
            enabled = true,
            priority = 10,
            sortOrder = 0,
            updatedAtMs = now,
        )

        fun defaultSources(now: Long = currentTimeMillis()): List<MediaSourceConfig> = listOf(
            builtInTmdbSource(now),
        )
    }
}
