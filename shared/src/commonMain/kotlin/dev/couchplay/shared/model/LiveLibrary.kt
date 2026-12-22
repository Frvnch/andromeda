package dev.couchplay.shared.model

import kotlinx.serialization.Serializable

// This is the entire LIVE cloud contract. Browser state, provider responses,
// sessions, chat messages and the device's following feed have no fields here.
@Serializable
data class LiveLibrary(
    val updatedAtMs: Long,
    val creators: List<LiveChannel>,
    val hiddenChannels: List<String>,
    val hiddenFollows: List<LiveChannel>,
    val sourceDefaults: Map<String, LiveDefaults>,
    val groupVideo: Map<String, String>,
    val autoGroup: Boolean,
    val sidebarVisible: Boolean,
    val blockMouse: Boolean,
)

@Serializable
data class LiveChannel(
    val id: String,
    val name: String,
    val sources: Map<String, LiveSource>,
    val preferred: String,
    val autoName: Boolean,
    val separate: Boolean,
    val videoChoice: String? = null,
    val kickWatchPage: Boolean? = null,
    val originals: List<LiveChannel> = emptyList(),
)

@Serializable
data class LiveSource(
    val platform: String,
    val channel: String? = null,
    val video: String? = null,
    val channelId: String? = null,
)

@Serializable
data class LiveDefaults(val video: String, val chat: String)

internal fun LiveLibrary?.newest(other: LiveLibrary?): LiveLibrary? =
    if (other != null && (this == null || other.updatedAtMs > updatedAtMs)) other else this
