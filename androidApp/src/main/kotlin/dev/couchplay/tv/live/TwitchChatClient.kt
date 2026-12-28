package dev.couchplay.tv.live

import androidx.compose.ui.graphics.Color
import dev.couchplay.shared.model.LiveSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    @Volatile
    private var lastSources: Map<String, LiveSource> = emptyMap()
    @Volatile
    private var resolvedTwitchRoomId: String? = null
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
        lastSources = allSources
        resolvedTwitchRoomId = allSources["twitch"]?.channelId?.takeIf { it.isNotBlank() }
        authLogin = oauthLogin?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        authToken = oauthToken?.trim()?.removePrefix("oauth:")?.takeIf { it.isNotEmpty() }
        _messages.value = emptyList()
        loadThirdPartyEmotes(allSources, resolvedTwitchRoomId)
        openSocket(clean)
    }

    fun disconnect() {
        activeChannel = null
        lastSources = emptyMap()
        resolvedTwitchRoomId = null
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
            "ROOMSTATE" -> {
                _connected.value = true
                val roomId = parseTags(rawTags)["room-id"]?.takeIf { it.isNotBlank() }
                if (roomId != null && roomId != resolvedTwitchRoomId) {
                    resolvedTwitchRoomId = roomId
                    loadThirdPartyEmotes(lastSources, twitchRoomId = roomId)
                }
            }
            "JOIN", "353" -> _connected.value = true
            "PRIVMSG" -> {
                _connected.value = true
                val tags = parseTags(rawTags)
                val roomId = tags["room-id"]?.takeIf { it.isNotBlank() }
                if (roomId != null && roomId != resolvedTwitchRoomId) {
                    resolvedTwitchRoomId = roomId
                    loadThirdPartyEmotes(lastSources, twitchRoomId = roomId)
                }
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

    private fun loadThirdPartyEmotes(
        sources: Map<String, LiveSource>,
        twitchRoomId: String? = null,
    ) {
        emoteJob?.cancel()
        emoteJob = scope.launch(Dispatchers.IO) {
            fun fetchJson(url: String): String? = runCatching {
                val req = Request.Builder().url(url).build()
                HTTP_CLIENT.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) null else resp.body?.string()
                }
            }.getOrNull()

            val twitchId = twitchRoomId?.takeIf { it.isNotBlank() }
                ?: sources["twitch"]?.channelId?.takeIf { it.isNotBlank() }
            val kickId = sources["kick"]?.channelId?.takeIf { it.isNotBlank() }

            val merged = coroutineScope {
                val globalsDeferred = async { fetchGlobalThirdPartyEmotes() }

                val ffzChannelJob = twitchId?.let { id ->
                    async { fetchJson("https://api.frankerfacez.com/v1/room/id/$id") }
                }
                val bttvChannelJob = twitchId?.let { id ->
                    async { fetchJson("https://api.betterttv.net/3/cached/users/twitch/$id") }
                }
                val sevenTvChannelJob = twitchId?.let { id ->
                    async { fetchJson("https://api.7tv.app/v3/users/twitch/$id") }
                }
                val sevenTvKickJob = kickId?.let { id ->
                    async { fetchKickSevenTvEmotes(id) }
                }

                val out = LinkedHashMap<String, String>()
                out.putAll(globalsDeferred.await())
                ffzChannelJob?.await()?.let { parseFfzRoom(it, out) }
                bttvChannelJob?.await()?.let { raw ->
                    runCatching {
                        val obj = JSONObject(raw)
                        obj.optJSONArray("channelEmotes")?.let { parseBetterTtvJsonArray(it, out) }
                        obj.optJSONArray("sharedEmotes")?.let { parseBetterTtvJsonArray(it, out) }
                    }
                }
                sevenTvChannelJob?.await()?.let { raw ->
                    runCatching {
                        JSONObject(raw).optJSONObject("emote_set")?.optJSONArray("emotes")
                            ?.let { parseSevenTvArray(it, out) }
                    }
                }
                sevenTvKickJob?.await()?.let { out.putAll(it) }
                out
            }

            if (isActive) {
                thirdPartyEmotes = merged
            }
        }
    }

    private fun parseFfzGlobal(raw: String, out: MutableMap<String, String>) {
        runCatching {
            val obj = JSONObject(raw)
            val sets = obj.optJSONObject("sets") ?: return
            val defaultSets = obj.optJSONArray("default_sets") ?: return
            for (i in 0 until defaultSets.length()) {
                val setId = defaultSets.opt(i)?.toString() ?: continue
                sets.optJSONObject(setId)?.optJSONArray("emoticons")?.let { parseFfzEmoticons(it, out) }
            }
        }
    }

    private fun parseFfzRoom(raw: String, out: MutableMap<String, String>) {
        runCatching {
            val sets = JSONObject(raw).optJSONObject("sets") ?: return
            val keys = sets.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                sets.optJSONObject(key)?.optJSONArray("emoticons")?.let { parseFfzEmoticons(it, out) }
            }
        }
    }

    private fun parseFfzEmoticons(arr: JSONArray, out: MutableMap<String, String>) {
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val name = item.optString("name")
            val urls = item.optJSONObject("urls") ?: continue
            val picked = urls.optString("2").ifBlank { urls.optString("1") }
            if (name.isNotBlank() && picked.isNotBlank()) {
                val full = picked.replace(Regex("^//"), "https://")
                if (full.startsWith("https://cdn.frankerfacez.com/")) {
                    out[name] = full
                }
            }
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
            appendThirdPartyEmoteTokens(slice, thirdParty, out)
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
        private val HTTP_CLIENT: OkHttpClient by lazy {
            SHARED_CLIENT.newBuilder()
                .readTimeout(8, TimeUnit.SECONDS)
                .callTimeout(10, TimeUnit.SECONDS)
                .pingInterval(0, TimeUnit.MILLISECONDS)
                .build()
        }

        @Volatile
        private var cachedGlobalEmotes: Map<String, String>? = null

        private fun fetchEmoteJson(url: String): String? = runCatching {
            val req = Request.Builder().url(url).build()
            HTTP_CLIENT.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull()

        internal suspend fun fetchGlobalThirdPartyEmotes(): Map<String, String> {
            cachedGlobalEmotes?.takeIf { it.isNotEmpty() }?.let { return it }
            return coroutineScope {
                val ffzGlobalJob = async { fetchEmoteJson("https://api.frankerfacez.com/v1/set/global") }
                val bttvGlobalJob = async { fetchEmoteJson("https://api.betterttv.net/3/cached/emotes/global") }
                val sevenTvGlobalJob = async { fetchEmoteJson("https://api.7tv.app/v3/emote-sets/global") }

                val globals = LinkedHashMap<String, String>()
                ffzGlobalJob.await()?.let { parseFfzGlobalStatic(it, globals) }
                bttvGlobalJob.await()?.let { parseBetterTtvArrayStatic(it, globals) }
                sevenTvGlobalJob.await()?.let { raw ->
                    runCatching { JSONObject(raw).optJSONArray("emotes") }
                        .getOrNull()
                        ?.let { parseSevenTvArrayStatic(it, globals) }
                }
                if (globals.isNotEmpty()) cachedGlobalEmotes = globals
                globals
            }
        }

        internal fun fetchKickSevenTvEmotes(kickUserId: String): Map<String, String> {
            val out = LinkedHashMap<String, String>()
            fetchEmoteJson("https://api.7tv.app/v3/users/kick/$kickUserId")?.let { raw ->
                runCatching {
                    JSONObject(raw).optJSONObject("emote_set")?.optJSONArray("emotes")
                        ?.let { parseSevenTvArrayStatic(it, out) }
                }
            }
            return out
        }

        internal fun appendThirdPartyEmoteTokens(
            slice: String,
            thirdParty: Map<String, String>,
            out: MutableList<ChatSegment>,
        ) {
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

        private fun parseFfzGlobalStatic(raw: String, out: MutableMap<String, String>) {
            runCatching {
                val obj = JSONObject(raw)
                val sets = obj.optJSONObject("sets") ?: return
                val defaultSets = obj.optJSONArray("default_sets") ?: return
                for (i in 0 until defaultSets.length()) {
                    val setId = defaultSets.opt(i)?.toString() ?: continue
                    sets.optJSONObject(setId)?.optJSONArray("emoticons")?.let { arr ->
                        for (j in 0 until arr.length()) {
                            val item = arr.optJSONObject(j) ?: continue
                            val name = item.optString("name")
                            val urls = item.optJSONObject("urls") ?: continue
                            val picked = urls.optString("2").ifBlank { urls.optString("1") }
                            if (name.isNotBlank() && picked.isNotBlank()) {
                                val full = picked.replace(Regex("^//"), "https://")
                                if (full.startsWith("https://cdn.frankerfacez.com/")) {
                                    out[name] = full
                                }
                            }
                        }
                    }
                }
            }
        }

        private fun parseBetterTtvArrayStatic(raw: String, out: MutableMap<String, String>) {
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val code = item.optString("code")
                    val id = item.optString("id")
                    if (code.isNotBlank() && id.isNotBlank()) {
                        out[code] = "https://cdn.betterttv.net/emote/$id/2x.webp"
                    }
                }
            }
        }

        private fun parseSevenTvArrayStatic(arr: JSONArray, out: MutableMap<String, String>) {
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
    }
}
