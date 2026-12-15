package dev.couchplay.shared.data.cloud

import kotlinx.serialization.Serializable

@Serializable
data class WatchPartyParticipant(
    val id: String = "",
    val name: String = "",
    val isHost: Boolean = false,
    val isGuest: Boolean = false,
    val isBuffering: Boolean = false,
)

@Serializable
data class WatchPartyActiveRoomDto(
    val roomCode: String,
    val hostName: String = "Host",
    val mediaType: String = "MOVIE",
    val tmdbId: String = "",
    val imdbId: String = "",
    val season: Int = 0,
    val episode: Int = 0,
    val title: String = "",
    val episodeTitle: String = "",
    val posterUrl: String = "",
    val allowGuestControls: Boolean = false,
    val createdAt: Long = 0L,
    val expiresAt: Long = 0L,
)

data class WatchPartySession(
    val roomCode: String,
    val wsToken: String,
    val isHost: Boolean,
    val isGuest: Boolean,
    val displayName: String,
    val hostName: String,
    val title: String,
    val episodeTitle: String = "",
    val mediaType: String = "MOVIE",
    val tmdbId: String = "",
    val imdbId: String = "",
    val season: Int = 0,
    val episode: Int = 0,
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val streamUrl: String = "",
    val streamTitle: String = "",
    val allowGuestControls: Boolean = false,
    val allowAccountMembers: Boolean = false,
    val expiresAt: Long = 0L,
    val participants: List<WatchPartyParticipant> = emptyList(),
    val bufferingBy: String? = null,
    val connected: Boolean = false,
    val remoteIsPlaying: Boolean = true,
    val remotePositionSec: Double = 0.0,
    val lastRemoteSyncMs: Long = 0L,
) {
    val canControlPlayback: Boolean
        get() = isHost || allowGuestControls
}

data class WatchPartyCreateResult(
    val success: Boolean,
    val roomCode: String = "",
    val wsToken: String = "",
    val expiresAt: Long = 0L,
    val allowGuestControls: Boolean = false,
    val allowAccountMembers: Boolean = false,
    val error: String = "",
)

data class WatchPartyJoinResult(
    val success: Boolean,
    val session: WatchPartySession? = null,
    val error: String = "",
)

sealed interface WatchPartyRemoteCommand {
    data class ApplySync(
        val isPlaying: Boolean,
        val positionSec: Double,
        val forceSeek: Boolean,
        val actorName: String? = null,
    ) : WatchPartyRemoteCommand

    data class RoomEnded(val reason: String) : WatchPartyRemoteCommand
}
