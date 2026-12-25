package dev.couchplay.shared.data.cloud

import dev.couchplay.shared.platform.createPlatformHttpClient
import dev.couchplay.shared.platform.currentTimeMillis
import dev.couchplay.shared.platform.urlEncode
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

class WatchPartyClient(
    private val http: HttpClient = createPlatformHttpClient(),
) {
    @kotlin.concurrent.Volatile
    private var wsHttpCreated = false
    private val wsHttp: HttpClient by lazy {
        wsHttpCreated = true
        http.config {
            install(WebSockets)
        }
    }

    fun close() {
        if (wsHttpCreated) {
            runCatching { wsHttp.close() }
        }
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private fun parseObj(raw: String): JsonObject = runCatching {
        json.parseToJsonElement(raw.ifBlank { "{}" }).jsonObject
    }.getOrDefault(buildJsonObject { })

    suspend fun createRoom(
        rawBaseUrl: String,
        sessionToken: String,
        mediaType: String,
        tmdbId: String,
        imdbId: String,
        season: Int,
        episode: Int,
        title: String,
        episodeTitle: String,
        posterUrl: String,
        backdropUrl: String,
        streamUrl: String,
        streamTitle: String,
        guestStreamUrls: List<String> = emptyList(),
        allowGuestControls: Boolean,
        allowAccountMembers: Boolean,
        positionSec: Double = 0.0,
        startInLobby: Boolean = true,
    ): WatchPartyCreateResult = withContext(Dispatchers.Default) {
        val base = CloudAccountClient.normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || sessionToken.isBlank()) {
            return@withContext WatchPartyCreateResult(false, error = "Sign-in required to host a Watch Party.")
        }
        try {
            val payload = buildJsonObject {
                put("mediaType", mediaType)
                put("tmdbId", tmdbId)
                put("imdbId", imdbId)
                put("season", season)
                put("episode", episode)
                put("title", title)
                put("episodeTitle", episodeTitle)
                put("posterUrl", posterUrl)
                put("backdropUrl", backdropUrl)
                put("streamUrl", streamUrl)
                put("streamTitle", streamTitle)
                if (guestStreamUrls.isNotEmpty()) {
                    put("guestStreamUrls", buildJsonArray { guestStreamUrls.forEach { add(JsonPrimitive(it)) } })
                }
                put("allowGuestControls", allowGuestControls)
                put("allowAccountMembers", allowAccountMembers)
                put("positionSec", positionSec)
                put("startInLobby", startInLobby)
            }
            val resp = http.post("$base/v1/watch-party/create") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $sessionToken")
                contentType(ContentType.Application.Json)
                setBody(payload.toString())
            }
            val obj = parseObj(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext WatchPartyCreateResult(
                    false,
                    error = obj["error"]?.jsonPrimitive?.contentOrNull
                        ?: "Could not start Watch Party (HTTP ${resp.status.value})",
                )
            }
            WatchPartyCreateResult(
                success = true,
                roomCode = obj["roomCode"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                wsToken = obj["wsToken"]?.jsonPrimitive?.contentOrNull ?: sessionToken,
                phase = obj["phase"]?.jsonPrimitive?.contentOrNull ?: if (startInLobby) "lobby" else "playing",
                expiresAt = obj["expiresAt"]?.jsonPrimitive?.longOrNull ?: 0L,
                allowGuestControls = obj["allowGuestControls"]?.jsonPrimitive?.booleanOrNull ?: allowGuestControls,
                allowAccountMembers = obj["allowAccountMembers"]?.jsonPrimitive?.booleanOrNull ?: allowAccountMembers,
            )
        } catch (t: Throwable) {
            WatchPartyCreateResult(false, error = "Network error: ${t.message ?: "connection failed"}")
        }
    }

    suspend fun joinRoom(
        rawBaseUrl: String,
        roomCode: String,
        guestName: String = "",
        memberSessionToken: String? = null,
    ): WatchPartyJoinResult = withContext(Dispatchers.Default) {
        val base = CloudAccountClient.normalizeBaseUrl(rawBaseUrl)
        val cleanCode = roomCode.trim().uppercase().replace(Regex("[^A-Z0-9]"), "")
        if (base.isBlank() || cleanCode.length != 6) {
            return@withContext WatchPartyJoinResult(false, error = "Please enter a valid 6-character room code.")
        }
        try {
            val payload = buildJsonObject {
                put("roomCode", cleanCode)
                if (guestName.isNotBlank()) put("guestName", guestName.trim())
            }
            val resp = http.post("$base/v1/watch-party/join") {
                header("Accept", "application/json")
                if (!memberSessionToken.isNullOrBlank()) {
                    header("Authorization", "Bearer $memberSessionToken")
                }
                contentType(ContentType.Application.Json)
                setBody(payload.toString())
            }
            val obj = parseObj(resp.bodyAsText())
            if (!resp.status.isSuccess() || obj["ok"]?.jsonPrimitive?.booleanOrNull != true) {
                return@withContext WatchPartyJoinResult(
                    false,
                    error = obj["error"]?.jsonPrimitive?.contentOrNull
                        ?: "Could not join Watch Party (HTTP ${resp.status.value})",
                )
            }
            val nowLocal = currentTimeMillis()
            val serverNowMs = obj["serverNowMs"]?.jsonPrimitive?.longOrNull ?: 0L
            val clockOffsetMs = if (serverNowMs > 0L) serverNowMs - nowLocal else 0L
            val posSec = obj["positionSeconds"]?.jsonPrimitive?.doubleOrNull
                ?: obj["positionSec"]?.jsonPrimitive?.doubleOrNull
                ?: 0.0
            val updatedAtMs = obj["updatedAtMs"]?.jsonPrimitive?.longOrNull
                ?: obj["updatedAt"]?.jsonPrimitive?.longOrNull
                ?: serverNowMs
            val phase = obj["phase"]?.jsonPrimitive?.contentOrNull ?: "playing"
            val initialChat = obj["chatMessages"]?.jsonArray?.mapNotNull { el ->
                runCatching { json.decodeFromJsonElement<WatchPartyChatMessage>(el) }.getOrNull()
            }.orEmpty()
            val session = WatchPartySession(
                roomCode = obj["roomCode"]?.jsonPrimitive?.contentOrNull ?: cleanCode,
                wsToken = obj["wsToken"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                isHost = obj["isHost"]?.jsonPrimitive?.booleanOrNull ?: false,
                isGuest = obj["isGuest"]?.jsonPrimitive?.booleanOrNull ?: true,
                displayName = obj["displayName"]?.jsonPrimitive?.contentOrNull ?: guestName.trim(),
                hostName = obj["hostName"]?.jsonPrimitive?.contentOrNull ?: "Host",
                title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                episodeTitle = obj["episodeTitle"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                mediaType = obj["mediaType"]?.jsonPrimitive?.contentOrNull ?: "MOVIE",
                tmdbId = obj["tmdbId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                imdbId = obj["imdbId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                season = obj["season"]?.jsonPrimitive?.intOrNull ?: 0,
                episode = obj["episode"]?.jsonPrimitive?.intOrNull ?: 0,
                posterUrl = obj["posterUrl"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                backdropUrl = obj["backdropUrl"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                streamUrl = obj["streamUrl"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                streamTitle = obj["streamTitle"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                allowGuestControls = obj["allowGuestControls"]?.jsonPrimitive?.booleanOrNull ?: false,
                allowAccountMembers = obj["allowAccountMembers"]?.jsonPrimitive?.booleanOrNull ?: false,
                expiresAt = obj["expiresAt"]?.jsonPrimitive?.longOrNull ?: 0L,
                phase = phase,
                chatMessages = initialChat,
                bufferingBy = obj["bufferingPauseBy"]?.jsonPrimitive?.contentOrNull,
                remoteIsPlaying = obj["isPlaying"]?.jsonPrimitive?.booleanOrNull ?: (phase != "lobby"),
                remotePositionSec = posSec.coerceAtLeast(0.0),
                lastRemoteSyncMs = nowLocal,
                playbackRate = obj["playbackRate"]?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 } ?: 1.0,
                revision = obj["revision"]?.jsonPrimitive?.longOrNull ?: 0L,
                updatedBy = obj["updatedBy"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                remoteUpdatedAtMs = updatedAtMs,
                serverClockOffsetMs = clockOffsetMs,
            )
            WatchPartyJoinResult(true, session = session)
        } catch (t: Throwable) {
            WatchPartyJoinResult(false, error = "Network error: ${t.message ?: "connection failed"}")
        }
    }

    suspend fun fetchActiveRooms(
        rawBaseUrl: String,
        sessionToken: String,
    ): List<WatchPartyActiveRoomDto> = withContext(Dispatchers.Default) {
        val base = CloudAccountClient.normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || sessionToken.isBlank()) return@withContext emptyList()
        try {
            val resp = http.get("$base/v1/watch-party/active") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $sessionToken")
            }
            if (!resp.status.isSuccess()) return@withContext emptyList()
            val obj = parseObj(resp.bodyAsText())
            if (obj["ok"]?.jsonPrimitive?.booleanOrNull != true) return@withContext emptyList()
            obj["rooms"]?.jsonArray?.mapNotNull { el ->
                runCatching { json.decodeFromJsonElement<WatchPartyActiveRoomDto>(el) }.getOrNull()
            }.orEmpty()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    suspend fun endRoom(
        rawBaseUrl: String,
        sessionToken: String,
        roomCode: String,
    ): Boolean = withContext(Dispatchers.Default) {
        val base = CloudAccountClient.normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || sessionToken.isBlank()) return@withContext false
        try {
            val resp = http.post("$base/v1/watch-party/${urlEncode(roomCode)}/end") {
                header("Accept", "application/json")
                header("Authorization", "Bearer $sessionToken")
            }
            resp.status.isSuccess()
        } catch (_: Throwable) {
            false
        }
    }

    data class WatchPartySocketMessage(
        val type: String,
        val phase: String? = null,
        val participants: List<WatchPartyParticipant>? = null,
        val chatMessages: List<WatchPartyChatMessage>? = null,
        val caption: String? = null,
        val chatMessage: WatchPartyChatMessage? = null,
        val bufferingBy: String? = null,
        val clearBuffering: Boolean = false,
        val allowGuestControls: Boolean? = null,
        val isPlaying: Boolean? = null,
        val positionSec: Double? = null,
        val forceSeek: Boolean = false,
        val actorName: String? = null,
        val updatedAtMs: Long? = null,
        val serverNowMs: Long? = null,
        val playbackRate: Double? = null,
        val revision: Long? = null,
        val updatedBy: String? = null,
    )

    inner class RoomSocketConnection(
        private val ws: DefaultClientWebSocketSession,
        private val listenerJob: Job,
    ) {
        suspend fun sendCaption(text: String) {
            sendJson(buildJsonObject {
                put("type", "caption")
                put("text", text.take(1200))
            }.toString())
        }

        suspend fun sendSync(isPlaying: Boolean, positionSec: Double, playbackRate: Double = 1.0) {
            val clamped = positionSec.coerceAtLeast(0.0)
            sendJson(
                buildJsonObject {
                    put("type", "sync")
                    put("isPlaying", isPlaying)
                    put("positionSec", clamped)
                    put("positionSeconds", clamped)
                    put("playbackRate", playbackRate.coerceAtLeast(0.25))
                }.toString(),
            )
        }

        suspend fun sendHeartbeat(isPlaying: Boolean, positionSec: Double, playbackRate: Double = 1.0) {
            val clamped = positionSec.coerceAtLeast(0.0)
            sendJson(
                buildJsonObject {
                    put("type", "heartbeat")
                    put("isPlaying", isPlaying)
                    put("positionSec", clamped)
                    put("positionSeconds", clamped)
                    put("playbackRate", playbackRate.coerceAtLeast(0.25))
                }.toString(),
            )
        }

        suspend fun sendPing(clientSentAtMs: Long = currentTimeMillis()) {
            sendJson(
                buildJsonObject {
                    put("type", "ping")
                    put("clientSentAtMs", clientSentAtMs)
                }.toString(),
            )
        }

        suspend fun requestState() {
            sendJson(
                buildJsonObject {
                    put("type", "request_state")
                }.toString(),
            )
        }

        suspend fun sendBuffering(isBuffering: Boolean) {
            sendJson(
                buildJsonObject {
                    put("type", if (isBuffering) "buffer_start" else "buffer_end")
                }.toString(),
            )
        }

        suspend fun sendGuestControlsToggle(allow: Boolean) {
            sendJson(
                buildJsonObject {
                    put("type", "set_guest_controls")
                    put("allowGuestControls", allow)
                }.toString(),
            )
        }

        suspend fun sendChat(text: String, clientMsgId: String) {
            sendJson(
                buildJsonObject {
                    put("type", "chat")
                    put("text", text)
                    put("clientMsgId", clientMsgId)
                }.toString(),
            )
        }

        suspend fun sendStartShow(positionSec: Double = 0.0) {
            val clamped = positionSec.coerceAtLeast(0.0)
            sendJson(
                buildJsonObject {
                    put("type", "start_show")
                    put("positionSec", clamped)
                    put("positionSeconds", clamped)
                }.toString(),
            )
        }

        private suspend fun sendJson(text: String) {
            runCatching { ws.send(Frame.Text(text)) }
        }

        suspend fun close() {
            listenerJob.cancel()
            runCatching { ws.close() }
        }

        fun closeNow() {
            listenerJob.cancel()
            runCatching { ws.cancel() }
        }
    }

    suspend fun connectRoomWebSocket(
        scope: CoroutineScope,
        rawBaseUrl: String,
        roomCode: String,
        wsToken: String,
        onStateMessage: (WatchPartySocketMessage) -> Unit,
        onClockSample: (serverNowMs: Long, clientSentAtMs: Long?) -> Unit = { _, _ -> },
        onSyncAck: (revision: Long, updatedAtMs: Long, serverNowMs: Long) -> Unit = { _, _, _ -> },
        onRoomEnded: (String) -> Unit,
        onDisconnected: () -> Unit,
    ): RoomSocketConnection? = withContext(Dispatchers.Default) {
        val base = CloudAccountClient.normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank() || wsToken.isBlank()) return@withContext null
        val wsBase = when {
            base.startsWith("https://", ignoreCase = true) -> "wss://${base.removePrefix("https://")}"
            base.startsWith("http://", ignoreCase = true) -> "ws://${base.removePrefix("http://")}"
            else -> "wss://$base"
        }
        val wsUrl = "$wsBase/v1/watch-party/${urlEncode(roomCode)}/ws?token=${urlEncode(wsToken)}"
        try {
            val ws = wsHttp.webSocketSession(wsUrl)
            val job = scope.launch(Dispatchers.Default) {
                try {
                    for (frame in ws.incoming) {
                        if (frame !is Frame.Text) continue
                        val obj = parseObj(frame.readText())
                        val type = obj["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val participants = obj["participants"]?.jsonArray?.mapNotNull { el ->
                            runCatching { json.decodeFromJsonElement<WatchPartyParticipant>(el) }.getOrNull()
                        }
                        val chatMessages = obj["chatMessages"]?.jsonArray?.mapNotNull { el ->
                            runCatching { json.decodeFromJsonElement<WatchPartyChatMessage>(el) }.getOrNull()
                        }
                        val chatMessage = obj["message"]?.let { el ->
                            runCatching { json.decodeFromJsonElement<WatchPartyChatMessage>(el) }.getOrNull()
                        }
                        val phase = obj["phase"]?.jsonPrimitive?.contentOrNull
                        val posSec = obj["positionSeconds"]?.jsonPrimitive?.doubleOrNull
                            ?: obj["positionSec"]?.jsonPrimitive?.doubleOrNull
                        val updatedAtMs = obj["updatedAtMs"]?.jsonPrimitive?.longOrNull
                            ?: obj["updatedAt"]?.jsonPrimitive?.longOrNull
                        val serverNowMs = obj["serverNowMs"]?.jsonPrimitive?.longOrNull
                            ?: obj["serverNow"]?.jsonPrimitive?.longOrNull
                        val playbackRate = obj["playbackRate"]?.jsonPrimitive?.doubleOrNull
                        val revision = obj["revision"]?.jsonPrimitive?.longOrNull
                        val updatedBy = obj["updatedBy"]?.jsonPrimitive?.contentOrNull
                        when (type) {
                            "caption" -> onStateMessage(WatchPartySocketMessage(
                                type = type,
                                caption = obj["caption"]?.jsonPrimitive?.contentOrNull,
                            ))
                            "pong" -> {
                                if (serverNowMs != null && serverNowMs > 0L) {
                                    onClockSample(serverNowMs, obj["clientSentAtMs"]?.jsonPrimitive?.longOrNull)
                                }
                            }
                            "sync_ack" -> {
                                if (serverNowMs != null && serverNowMs > 0L) {
                                    onClockSample(serverNowMs, null)
                                }
                                onSyncAck(
                                    revision ?: 0L,
                                    updatedAtMs ?: serverNowMs ?: 0L,
                                    serverNowMs ?: 0L,
                                )
                            }
                            "state" -> {
                                if (serverNowMs != null && serverNowMs > 0L) onClockSample(serverNowMs, null)
                                val bufBy = obj["bufferingPauseBy"]?.jsonPrimitive?.contentOrNull
                                onStateMessage(
                                    WatchPartySocketMessage(
                                        type = type,
                                        phase = phase,
                                        participants = participants,
                                        chatMessages = chatMessages,
                                        caption = obj["caption"]?.jsonPrimitive?.contentOrNull,
                                        bufferingBy = bufBy,
                                        clearBuffering = bufBy == null,
                                        allowGuestControls = obj["allowGuestControls"]?.jsonPrimitive?.booleanOrNull,
                                        isPlaying = obj["isPlaying"]?.jsonPrimitive?.booleanOrNull,
                                        positionSec = posSec,
                                        forceSeek = true,
                                        updatedAtMs = updatedAtMs,
                                        serverNowMs = serverNowMs,
                                        playbackRate = playbackRate,
                                        revision = revision,
                                        updatedBy = updatedBy,
                                    ),
                                )
                            }
                            "chat" -> {
                                if (chatMessage != null) {
                                    onStateMessage(
                                        WatchPartySocketMessage(
                                            type = type,
                                            chatMessage = chatMessage,
                                        ),
                                    )
                                }
                            }
                            "show_started" -> {
                                if (serverNowMs != null && serverNowMs > 0L) onClockSample(serverNowMs, null)
                                onStateMessage(
                                    WatchPartySocketMessage(
                                        type = type,
                                        phase = "playing",
                                        participants = participants,
                                        clearBuffering = true,
                                        isPlaying = obj["isPlaying"]?.jsonPrimitive?.booleanOrNull ?: true,
                                        positionSec = posSec ?: 0.0,
                                        forceSeek = true,
                                        actorName = obj["actorName"]?.jsonPrimitive?.contentOrNull,
                                        updatedAtMs = updatedAtMs,
                                        serverNowMs = serverNowMs,
                                        playbackRate = playbackRate,
                                        revision = revision,
                                        updatedBy = updatedBy,
                                    ),
                                )
                            }
                            "sync" -> {
                                if (serverNowMs != null && serverNowMs > 0L) onClockSample(serverNowMs, null)
                                val bufBy = obj["bufferingPauseBy"]?.jsonPrimitive?.contentOrNull
                                onStateMessage(
                                    WatchPartySocketMessage(
                                        type = type,
                                        bufferingBy = bufBy,
                                        clearBuffering = bufBy == null,
                                        isPlaying = obj["isPlaying"]?.jsonPrimitive?.booleanOrNull,
                                        positionSec = posSec,
                                        forceSeek = true,
                                        actorName = obj["actorName"]?.jsonPrimitive?.contentOrNull,
                                        updatedAtMs = updatedAtMs,
                                        serverNowMs = serverNowMs,
                                        playbackRate = playbackRate,
                                        revision = revision,
                                        updatedBy = updatedBy,
                                    ),
                                )
                            }
                            "heartbeat" -> {
                                if (serverNowMs != null && serverNowMs > 0L) onClockSample(serverNowMs, null)
                                val bufBy = obj["bufferingPauseBy"]?.jsonPrimitive?.contentOrNull
                                onStateMessage(
                                    WatchPartySocketMessage(
                                        type = type,
                                        bufferingBy = bufBy,
                                        clearBuffering = bufBy == null,
                                        isPlaying = obj["isPlaying"]?.jsonPrimitive?.booleanOrNull,
                                        positionSec = posSec,
                                        forceSeek = false,
                                        updatedAtMs = updatedAtMs,
                                        serverNowMs = serverNowMs,
                                        playbackRate = playbackRate,
                                        revision = revision,
                                        updatedBy = updatedBy,
                                    ),
                                )
                            }
                            "participants" -> {
                                onStateMessage(
                                    WatchPartySocketMessage(
                                        type = type,
                                        participants = participants,
                                    ),
                                )
                            }
                            "settings" -> {
                                onStateMessage(
                                    WatchPartySocketMessage(
                                        type = type,
                                        allowGuestControls = obj["allowGuestControls"]?.jsonPrimitive?.booleanOrNull,
                                    ),
                                )
                            }
                            "buffering" -> {
                                if (serverNowMs != null && serverNowMs > 0L) onClockSample(serverNowMs, null)
                                onStateMessage(
                                    WatchPartySocketMessage(
                                        type = type,
                                        participants = participants,
                                        bufferingBy = obj["bufferingBy"]?.jsonPrimitive?.contentOrNull,
                                        isPlaying = false,
                                        positionSec = posSec,
                                        forceSeek = false,
                                        updatedAtMs = updatedAtMs,
                                        serverNowMs = serverNowMs,
                                        playbackRate = playbackRate,
                                        revision = revision,
                                        updatedBy = updatedBy,
                                    ),
                                )
                            }
                            "buffering_resolved" -> {
                                if (serverNowMs != null && serverNowMs > 0L) onClockSample(serverNowMs, null)
                                onStateMessage(
                                    WatchPartySocketMessage(
                                        type = type,
                                        participants = participants,
                                        clearBuffering = true,
                                        isPlaying = obj["isPlaying"]?.jsonPrimitive?.booleanOrNull,
                                        positionSec = posSec,
                                        forceSeek = false,
                                        updatedAtMs = updatedAtMs,
                                        serverNowMs = serverNowMs,
                                        playbackRate = playbackRate,
                                        revision = revision,
                                        updatedBy = updatedBy,
                                    ),
                                )
                            }
                            "room_ended" -> {
                                onRoomEnded(obj["reason"]?.jsonPrimitive?.contentOrNull ?: "host_ended")
                                break
                            }
                        }
                    }
                } catch (_: CancellationException) {
                    // Normal disconnect
                } catch (_: Throwable) {
                    // Connection dropped
                } finally {
                    onDisconnected()
                }
            }
            RoomSocketConnection(ws, job)
        } catch (_: Throwable) {
            null
        }
    }
}
