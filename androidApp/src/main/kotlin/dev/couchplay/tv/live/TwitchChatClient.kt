package dev.couchplay.tv.live

import androidx.compose.ui.graphics.Color
import dev.couchplay.shared.model.LiveSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.random.Random

sealed interface ChatSegment {
    data class Text(val value: String) : ChatSegment
    data class Emote(val name: String, val url: String) : ChatSegment
}

data class TwitchChatMessage(
    val id: Long,
    val author: String,
    val authorColor: Color,
    val segments: List<ChatSegment>,
)

/**
 * Lightweight, read-only Twitch IRC WebSocket client with native Twitch,
 * BetterTTV, and 7TV emote resolution — runs natively in Compose with minimal RAM
 * on Chromecast / Android TV.
 */
class TwitchChatClient(
    private val scope: CoroutineScope,
) {
    private val client: OkHttpClient
        get() = SHARED_CLIENT

    private val _messages = MutableStateFlow<List<TwitchChatMessage>>(emptyList())
    val messages: StateFlow<List<TwitchChatMessage>> = _messages.asStateFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val dripBuffer = SmoothChatDripBuffer(
        scope = scope,
        target = _messages,
        maxHistory = MAX_MESSAGES,
        maxQueue = 42,
        minIntervalMs = 90L,
        maxIntervalMs = 300L,
    )

    private var socket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var emoteJob: Job? = null
    private var activeChannel: String? = null
    private var authLogin: String? = null
    private var authToken: String? = null
    private var msgSeq: Long = 0L

    @Volatile
    private var thirdPartyEmotes: Map<String, String> = emptyMap()

    fun connect(
        channel: String,
        allSources: Map<String, LiveSource>,
        oauthLogin: String? = null,
        oauthToken: String? = null,
    ) {
        val clean = channel.trim().lowercase().removePrefix("#")
        if (clean.isEmpty()) return
        if (activeChannel == clean && socket != null && authLogin == oauthLogin) return
        disconnect()
        activeChannel = clean
        authLogin = oauthLogin?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        authToken = oauthToken?.trim()?.removePrefix("oauth:")?.takeIf { it.isNotEmpty() }
        _messages.value = emptyList()
        loadThirdPartyEmotes(allSources)
        openSocket(clean)
    }

    fun disconnect() {
        activeChannel = null
        reconnectJob?.cancel()
        reconnectJob = null
        emoteJob?.cancel()
        emoteJob = null
        dripBuffer.clear()
        socket?.close(1000, "closed")
        socket = null
        _connected.value = false
        _messages.value = emptyList()
        thirdPartyEmotes = emptyMap()
    }

    private fun openSocket(channel: String) {
        val req = Request.Builder().url("wss://irc-ws.chat.twitch.tv").build()
        socket = client.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    webSocket.send("CAP REQ :twitch.tv/tags twitch.tv/commands")
                    val login = authLogin
                    val token = authToken
                    if (!login.isNullOrBlank() && !token.isNullOrBlank()) {
                        webSocket.send("PASS oauth:$token")
                        webSocket.send("NICK $login")
                    } else {
                        webSocket.send("NICK justinfan${Random.nextInt(1_000_000, 9_999_999)}")
                    }
                    webSocket.send("JOIN #$channel")
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    for (rawLine in text.split("\r\n")) {
                        if (rawLine.isBlank()) continue
                        handleIrcLine(webSocket, rawLine)
                    }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (socket === webSocket) {
                        _connected.value = false
                        scheduleReconnect(channel)
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (socket === webSocket) {
                        _connected.value = false
                        scheduleReconnect(channel)
                    }
                }
            },
        )
    }

    private fun scheduleReconnect(channel: String) {
        if (activeChannel != channel) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch(Dispatchers.IO) {
            delay(3500L)
            if (isActive && activeChannel == channel) {
                openSocket(channel)
            }
        }
    }

    private fun handleIrcLine(ws: WebSocket, line: String) {
        val match = IRC_REGEX.matchEntire(line) ?: return
        val rawTags = match.groupValues[1]
        val sender = match.groupValues[2]
        val command = match.groupValues[3]
        val message = match.groupValues[5]

        when (command) {
            "PING" -> ws.send("PONG :${message.ifEmpty { "tmi.twitch.tv" }}")
            "RECONNECT" -> ws.close(1000, "reconnect")
            "ROOMSTATE", "JOIN", "353" -> _connected.value = true
            "PRIVMSG" -> {
                _connected.value = true
                val tags = parseTags(rawTags)
                val displayName = tags["display-name"]?.takeIf { it.isNotBlank() }
                    ?: sender.substringBefore('!').ifBlank { "viewer" }
                val color = parseAuthorColor(tags["color"], displayName)
                val cleanText = message.removePrefix("\u0001ACTION ").removeSuffix("\u0001")
                val segments = buildSegments(cleanText, tags["emotes"].orEmpty(), thirdPartyEmotes)
                val next = TwitchChatMessage(
                    id = ++msgSeq,
                    author = displayName,
                    authorColor = color,
                    segments = segments,
                )
                dripBuffer.enqueueSingle(next, 1400L)
            }
        }
    }

    private fun loadThirdPartyEmotes(sources: Map<String, LiveSource>) {
        emoteJob?.cancel()
        emoteJob = scope.launch(Dispatchers.IO) {
            val map = LinkedHashMap<String, String>()
            fun fetchJson(url: String): String? = runCatching {
                val req = Request.Builder().url(url).build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) null else resp.body?.string()
                }
            }.getOrNull()

            // Global BetterTTV
            fetchJson("https://api.betterttv.net/3/cached/emotes/global")?.let { raw ->
                parseBetterTtvArray(raw, map)
            }
            // Global 7TV
            fetchJson("https://api.7tv.app/v3/emote-sets/global")?.let { raw ->
                runCatching { JSONObject(raw).optJSONArray("emotes") }.getOrNull()?.let { parseSevenTvArray(it, map) }
            }
            // Channel BetterTTV & 7TV when channel IDs are available
            sources["twitch"]?.channelId?.takeIf { it.isNotBlank() }?.let { id ->
                fetchJson("https://api.betterttv.net/3/cached/users/twitch/$id")?.let { raw ->
                    runCatching {
                        val obj = JSONObject(raw)
                        obj.optJSONArray("channelEmotes")?.let { parseBetterTtvJsonArray(it, map) }
                        obj.optJSONArray("sharedEmotes")?.let { parseBetterTtvJsonArray(it, map) }
                    }
                }
                fetchJson("https://api.7tv.app/v3/users/twitch/$id")?.let { raw ->
                    runCatching {
                        JSONObject(raw).optJSONObject("emote_set")?.optJSONArray("emotes")
                            ?.let { parseSevenTvArray(it, map) }
                    }
                }
            }
            sources["kick"]?.channelId?.takeIf { it.isNotBlank() }?.let { id ->
                fetchJson("https://api.7tv.app/v3/users/kick/$id")?.let { raw ->
                    runCatching {
                        JSONObject(raw).optJSONObject("emote_set")?.optJSONArray("emotes")
                            ?.let { parseSevenTvArray(it, map) }
                    }
                }
            }
            thirdPartyEmotes = map
        }
    }

    private fun parseBetterTtvArray(raw: String, out: MutableMap<String, String>) {
        runCatching { parseBetterTtvJsonArray(JSONArray(raw), out) }
    }

    private fun parseBetterTtvJsonArray(arr: JSONArray, out: MutableMap<String, String>) {
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val code = item.optString("code")
            val id = item.optString("id")
            if (code.isNotBlank() && id.isNotBlank()) {
                out[code] = "https://cdn.betterttv.net/emote/$id/2x.webp"
            }
        }
    }

    private fun parseSevenTvArray(arr: JSONArray, out: MutableMap<String, String>) {
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val name = item.optString("name")
            val host = item.optJSONObject("data")?.optJSONObject("host") ?: continue
            val baseUrl = host.optString("url")
            val files = host.optJSONArray("files") ?: continue
            var picked: String? = null
            for (j in 0 until files.length()) {
                val f = files.optJSONObject(j)?.optString("name").orEmpty()
                if (f == "2x.webp") {
                    picked = f
                    break
                } else if (f == "1x.webp" && picked == null) {
                    picked = f
                }
            }
            if (name.isNotBlank() && baseUrl.isNotBlank() && picked != null) {
                val full = baseUrl.replace(Regex("^//"), "https://") + "/" + picked
                if (full.startsWith("https://cdn.7tv.app/") || full.startsWith("https://cdn.7tv.io/")) {
                    out[name] = full
                }
            }
        }
    }

    private fun parseTags(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        raw.split(';').forEach { part ->
            val eq = part.indexOf('=')
            if (eq > 0) {
                val k = part.substring(0, eq)
                val v = part.substring(eq + 1)
                    .replace("\\s", " ")
                    .replace("\\:", ";")
                    .replace("\\\\", "\\")
                result[k] = v
            }
        }
        return result
    }

    private fun parseAuthorColor(hex: String?, name: String): Color {
        if (!hex.isNullOrBlank() && hex.startsWith("#") && hex.length == 7) {
            val parsed = hex.substring(1).toLongOrNull(16)
            if (parsed != null) return Color(0xFF000000L or parsed)
        }
        val palette = listOf(
            Color(0xFF60A5FA), Color(0xFFF472B6), Color(0xFF34D399),
            Color(0xFFFBBF24), Color(0xFFA78BFA), Color(0xFFFB7185),
            Color(0xFF2DD4BF), Color(0xFFFB923C),
        )
        val idx = (name.hashCode() and 0x7fffffff) % palette.size
        return palette[idx]
    }

    private fun buildSegments(
        message: String,
        twitchEmoteTag: String,
        thirdParty: Map<String, String>,
    ): List<ChatSegment> {
        val codePoints = message.codePoints().toArray()
        data class RangeMatch(val id: String, val start: Int, val end: Int)
        val matches = mutableListOf<RangeMatch>()
        if (twitchEmoteTag.isNotBlank()) {
            twitchEmoteTag.split('/').forEach { entry ->
                val colon = entry.indexOf(':')
                if (colon <= 0) return@forEach
                val id = entry.substring(0, colon)
                if (!id.matches(Regex("^[a-zA-Z0-9_]+$"))) return@forEach
                entry.substring(colon + 1).split(',').forEach { range ->
                    val dash = range.indexOf('-')
                    if (dash <= 0) return@forEach
                    val s = range.substring(0, dash).toIntOrNull() ?: return@forEach
                    val e = range.substring(dash + 1).toIntOrNull() ?: return@forEach
                    if (s >= 0 && e >= s && e < codePoints.size) {
                        matches.add(RangeMatch(id, s, e))
                    }
                }
            }
        }
        matches.sortBy { it.start }

        val out = mutableListOf<ChatSegment>()
        fun appendPlain(slice: String) {
            if (slice.isEmpty()) return
            if (thirdParty.isEmpty()) {
                out.add(ChatSegment.Text(slice))
                return
            }
            val buf = StringBuilder()
            val tokens = slice.split(Regex("(?<=\\s)|(?=\\s)"))
            for (tok in tokens) {
                val emoteUrl = thirdParty[tok]
                if (emoteUrl != null) {
                    if (buf.isNotEmpty()) {
                        out.add(ChatSegment.Text(buf.toString()))
                        buf.setLength(0)
                    }
                    out.add(ChatSegment.Emote(tok, emoteUrl))
                } else {
                    buf.append(tok)
                }
            }
            if (buf.isNotEmpty()) out.add(ChatSegment.Text(buf.toString()))
        }

        fun slicePoints(from: Int, toExclusive: Int): String {
            if (from >= toExclusive) return ""
            return String(codePoints, from, toExclusive - from)
        }

        var cursor = 0
        for (m in matches) {
            if (m.start < cursor) continue
            appendPlain(slicePoints(cursor, m.start))
            val emoteName = slicePoints(m.start, m.end + 1)
            out.add(
                ChatSegment.Emote(
                    name = emoteName,
                    url = "https://static-cdn.jtvnw.net/emoticons/v2/${m.id}/default/dark/2.0",
                ),
            )
            cursor = m.end + 1
        }
        appendPlain(slicePoints(cursor, codePoints.size))
        return out
    }

    companion object {
        private const val MAX_MESSAGES = 120
        private val IRC_REGEX = Regex("""^(?:@([^ ]+) )?(?::([^ ]+) )?([A-Z0-9]+)(?: ([^:]*?))?(?: :(.*))?$""")
        private val SHARED_CLIENT: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .connectTimeout(8, TimeUnit.SECONDS)
                .pingInterval(30, TimeUnit.SECONDS)
                .build()
        }
    }
}
