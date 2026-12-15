package dev.couchplay.shared.data.cloud

import dev.couchplay.shared.platform.createPlatformHttpClient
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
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
    private val wsHttp: HttpClient by lazy {
        http.config {
            install(WebSockets)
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
        allowGuestControls: Boolean,
        allowAccountMembers: Boolean,
        positionSec: Double = 0.0,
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
                put("allowGuestControls", allowGuestControls)
                put("allowAccountMembers", allowAccountMembers)
                put("positionSec", positionSec)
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

    inner class RoomSocketConnection(
        private val ws: DefaultClientWebSocketSession,
        private val listenerJob: Job,
    ) {
        suspend fun sendSync(isPlaying: Boolean, positionSec: Double) {
            sendJson(
                buildJsonObject {
                    put("type", "sync")
                    put("isPlaying", isPlaying)
                    put("positionSec", positionSec.coerceAtLeast(0.0))
                }.toString(),
            )
        }

        suspend fun sendHeartbeat(isPlaying: Boolean, positionSec: Double) {
            sendJson(
                buildJsonObject {
                    put("type", "heartbeat")
                    put("isPlaying", isPlaying)
                    put("positionSec", positionSec.coerceAtLeast(0.0))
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

        private suspend fun sendJson(text: String) {
            runCatching { ws.send(Frame.Text(text)) }
        }

        suspend fun close() {
            listenerJob.cancel()
            runCatching { ws.close() }
        }
    }

    suspend fun connectRoomWebSocket(
        scope: CoroutineScope,
        rawBaseUrl: String,
        roomCode: String,
        wsToken: String,
        onStateMessage: (
            participants: List<WatchPartyParticipant>?,
            bufferingBy: String?,
            clearBuffering: Boolean,
            allowGuestControls: Boolean?,
            isPlaying: Boolean?,
            positionSec: Double?,
            forceSeek: Boolean,
            actorName: String?,
        ) -> Unit,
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
                        when (type) {
                            "state" -> {
                                onStateMessage(
                                    participants,
                                    obj["bufferingPauseBy"]?.jsonPrimitive?.contentOrNull,
                                    obj["bufferingPauseBy"]?.jsonPrimitive?.contentOrNull == null,
                                    obj["allowGuestControls"]?.jsonPrimitive?.booleanOrNull,
                                    obj["isPlaying"]?.jsonPrimitive?.booleanOrNull,
                                    obj["positionSec"]?.jsonPrimitive?.doubleOrNull,
                                    true,
                                    null,
                                )
                            }
                            "sync" -> {
                                onStateMessage(
                                    null,
                                    obj["bufferingPauseBy"]?.jsonPrimitive?.contentOrNull,
                                    obj["bufferingPauseBy"]?.jsonPrimitive?.contentOrNull == null,
                                    null,
                                    obj["isPlaying"]?.jsonPrimitive?.booleanOrNull,
                                    obj["positionSec"]?.jsonPrimitive?.doubleOrNull,
                                    true,
                                    obj["actorName"]?.jsonPrimitive?.contentOrNull,
                                )
                            }
                            "heartbeat" -> {
                                onStateMessage(
                                    null,
                                    obj["bufferingPauseBy"]?.jsonPrimitive?.contentOrNull,
                                    obj["bufferingPauseBy"]?.jsonPrimitive?.contentOrNull == null,
                                    null,
                                    obj["isPlaying"]?.jsonPrimitive?.booleanOrNull,
                                    obj["positionSec"]?.jsonPrimitive?.doubleOrNull,
                                    false,
                                    null,
                                )
                            }
                            "participants" -> {
                                onStateMessage(participants, null, false, null, null, null, false, null)
                            }
                            "settings" -> {
                                onStateMessage(
                                    null,
                                    null,
                                    false,
                                    obj["allowGuestControls"]?.jsonPrimitive?.booleanOrNull,
                                    null,
                                    null,
                                    false,
                                    null,
                                )
                            }
                            "buffering" -> {
                                onStateMessage(
                                    participants,
                                    obj["bufferingBy"]?.jsonPrimitive?.contentOrNull,
                                    false,
                                    null,
                                    false,
                                    obj["positionSec"]?.jsonPrimitive?.doubleOrNull,
                                    false,
                                    null,
                                )
                            }
                            "buffering_resolved" -> {
                                onStateMessage(
                                    participants,
                                    null,
                                    true,
                                    null,
                                    obj["isPlaying"]?.jsonPrimitive?.booleanOrNull,
                                    obj["positionSec"]?.jsonPrimitive?.doubleOrNull,
                                    false,
                                    null,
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
