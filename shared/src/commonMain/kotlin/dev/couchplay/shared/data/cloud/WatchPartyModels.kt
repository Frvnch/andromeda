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
data class WatchPartyChatMessage(
    val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val isHost: Boolean = false,
    val isSystem: Boolean = false,
    val text: String = "",
    val sentAt: Long = 0L,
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
    val phase: String = "playing", // "lobby" | "playing"
    val participants: List<WatchPartyParticipant> = emptyList(),
    val chatMessages: List<WatchPartyChatMessage> = emptyList(),
    val caption: String = "",
    val bufferingBy: String? = null,
    val connected: Boolean = false,
    val remoteIsPlaying: Boolean = true,
    val remotePositionSec: Double = 0.0,
    val lastRemoteSyncMs: Long = 0L,
    val playbackRate: Double = 1.0,
    val revision: Long = 0L,
    val updatedBy: String = "",
    val remoteUpdatedAtMs: Long = 0L,
    val serverClockOffsetMs: Long = 0L,
) {
    val isLobby: Boolean
        get() = phase.equals("lobby", ignoreCase = true)

    val canControlPlayback: Boolean
        get() = isHost || allowGuestControls

    fun projectedPositionSec(localNowMs: Long): Double {
        val base = remotePositionSec.coerceAtLeast(0.0)
        if (isLobby || !remoteIsPlaying || !bufferingBy.isNullOrBlank() || remoteUpdatedAtMs <= 0L) {
            return base
        }
        val serverNowMs = localNowMs + serverClockOffsetMs
        val elapsedSec = ((serverNowMs - remoteUpdatedAtMs) / 1000.0).coerceAtLeast(0.0)
        val rate = if (playbackRate > 0.0) playbackRate else 1.0
        return (base + elapsedSec * rate).coerceAtLeast(0.0)
    }
}

data class WatchPartyCreateResult(
    val success: Boolean,
    val roomCode: String = "",
    val wsToken: String = "",
    val phase: String = "playing",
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
        val revision: Long = 0L,
        val updatedAtMs: Long = 0L,
        val playbackRate: Double = 1.0,
    ) : WatchPartyRemoteCommand

    data class RoomEnded(val reason: String) : WatchPartyRemoteCommand
}
