package dev.couchplay.shared.model

import dev.couchplay.shared.data.cloud.CloudProfileSnapshot
import dev.couchplay.shared.data.storage.LocalProfileStore
import dev.couchplay.shared.platform.InMemoryFileStore
import dev.couchplay.shared.platform.InMemorySecretStore
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlin.test.*

class LiveLibrarySyncTest {
    @Test
    fun profileRoundTripAndStaleWrites() = runBlocking {
        val source = LocalProfileStore(InMemoryFileStore(), InMemorySecretStore())
        val profile = source.upsertCloudViewerProfile("viewer", "Test", "#123456", null, CloudProfileSnapshot(), false)
        val channel = LiveChannel("sample", "Channel", mapOf("kick" to LiveSource("kick", "sample")), "kick", false, false)
        val library = LiveLibrary(100, listOf(channel), listOf("https://kick.com/sample"), emptyList(),
            mapOf("sample" to LiveDefaults("kick", "")), emptyMap(), true, true, false)
        assertFalse(source.updateLiveLibrary("wrong-profile", null, library))
        assertFalse(source.updateLiveLibrary(profile.id, "wrong-cloud-user", library))
        assertTrue(source.updateLiveLibrary(profile.id, profile.cloudUserId, library))
        source.updateUserPreferences(UserPreferences(uiLanguage = "fr"))
        val saved = CloudProfileSnapshot(preferences = source.activeProfileState.value.preferences)
        val json = Json { encodeDefaults = true }
        val bytes = json.encodeToString(CloudProfileSnapshot.serializer(), saved)
        val restored = json.decodeFromString(CloudProfileSnapshot.serializer(), bytes)
        val disk = InMemoryFileStore()
        val target = LocalProfileStore(disk, InMemorySecretStore())
        val id = target.upsertCloudViewerProfile("viewer", "Test", "#123456", null, CloudProfileSnapshot(), false).id
        target.applyCloudStateToProfile(id, snapshot = restored, lastSyncedAtMs = 123L)
        assertEquals(library, target.activeProfileState.value.preferences.liveLibrary)
        assertFalse(target.updateLiveLibrary(id, "viewer", library.copy(updatedAtMs = 1)))
        target.applyCloudStateToProfile(id, snapshot = CloudProfileSnapshot(), lastSyncedAtMs = 124L, forceOverwrite = true)
        assertEquals(library, LocalProfileStore(disk, InMemorySecretStore()).activeProfileState.value.preferences.liveLibrary)
        val empty = library.copy(updatedAtMs = 101, creators = emptyList())
        target.applyCloudStateToProfile(id, snapshot = restored.copy(preferences = UserPreferences(liveLibrary = empty)), lastSyncedAtMs = 125L)
        assertEquals(empty, target.activeProfileState.value.preferences.liveLibrary)
    }
}
