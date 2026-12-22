package dev.couchplay.shared.data.storage

import dev.couchplay.shared.data.cloud.CloudProfileSnapshot
import dev.couchplay.shared.data.update.UpdateCheckPersistence
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaSourceConfig
import dev.couchplay.shared.model.PlayerSettings
import dev.couchplay.shared.model.ProfileDataState
import dev.couchplay.shared.model.SimklProfileConfig
import dev.couchplay.shared.model.UserPreferences
import dev.couchplay.shared.model.LiveLibrary
import dev.couchplay.shared.model.UserProfile
import dev.couchplay.shared.model.WatchProgress
import kotlinx.coroutines.flow.StateFlow

interface SyncRepository {
    val activeProfileState: StateFlow<ProfileDataState>
    val allProfiles: StateFlow<List<UserProfile>>
    val onboardingCompleted: StateFlow<Boolean>
    val cloudBaseUrl: StateFlow<String>

    suspend fun switchProfile(profileId: String)
    suspend fun createProfile(
        name: String,
        avatarColorHex: String = "#FFAC30",
        avatarId: String? = null,
    ): UserProfile
    suspend fun completeOnboardingProfile(
        name: String,
        avatarColorHex: String = "#8AB4F8",
        replaceInitialProfile: Boolean = false,
        avatarId: String? = null,
    ): UserProfile
    suspend fun upsertCloudViewerProfile(
        cloudUserId: String,
        username: String,
        avatarColorHex: String,
        avatarImageUrl: String?,
        snapshot: CloudProfileSnapshot,
        replaceInitialProfile: Boolean = false,
        avatarId: String? = null,
    ): UserProfile
    suspend fun applyCloudStateToProfile(
        profileId: String,
        username: String? = null,
        avatarColorHex: String? = null,
        avatarImageUrl: String? = null,
        snapshot: CloudProfileSnapshot,
        lastSyncedAtMs: Long,
        forceOverwrite: Boolean = false,
        avatarId: String? = null,
    )
    suspend fun markActiveProfileAsAdmin(isAdmin: Boolean)
    suspend fun setCloudBaseUrl(url: String)
    suspend fun updateProfileLastSync(profileId: String, syncedAtMs: Long)
    suspend fun markOnboardingCompleted()
    suspend fun resetOnboardingCompleted()
    suspend fun updateProfileAvatar(
        profileId: String,
        avatarColorHex: String? = null,
        avatarImagePath: String? = null,
        clearImage: Boolean = false,
        avatarId: String? = null,
    )
    suspend fun updateProfileIdentity(
        profileId: String,
        name: String? = null,
        usernameChangedAt: Long? = null,
        canHostWatchParty: Boolean? = null,
    ) {}
    suspend fun deleteProfile(profileId: String)
    suspend fun signOutAndRemoveProfile(profileId: String): List<UserProfile>

    suspend fun upsertProgress(progress: WatchProgress)
    suspend fun removeProgress(canonicalId: String, season: Int = 0, episode: Int = 0)
    suspend fun clearRewatch(canonicalId: String) {}
    fun getContinueWatching(includeCompletedSeries: Boolean = false): List<WatchProgress>
    fun getProgressFor(canonicalId: String, season: Int = 0, episode: Int = 0): WatchProgress?
    fun getProgressForItem(item: MediaItem, season: Int = 0, episode: Int = 0): WatchProgress? =
        getProgressFor(item.canonicalKey(), season, episode)
    fun getAllProgressForItem(item: MediaItem): List<WatchProgress> = emptyList()

    suspend fun updatePlayerSettings(settings: PlayerSettings)
    suspend fun updateLiveLibrary(profileId: String, cloudUserId: String?, library: LiveLibrary): Boolean
    suspend fun updateUserPreferences(preferences: UserPreferences)
    suspend fun resetAllSettings()

    suspend fun upsertSource(source: MediaSourceConfig)
    suspend fun removeSource(sourceId: String)
    suspend fun toggleSource(sourceId: String, enabled: Boolean)

    suspend fun updateSimklConfig(simkl: SimklProfileConfig)

    fun getUpdateCheckPersistence(): UpdateCheckPersistence = UpdateCheckPersistence()
    suspend fun saveUpdateCheckPersistence(persistence: UpdateCheckPersistence) {}
}
