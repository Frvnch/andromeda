package dev.couchplay.tv.live

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

private val LIVE_CHAT_HTTP = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(12, TimeUnit.SECONDS)
    .pingInterval(25, TimeUnit.SECONDS)
    .build()

private const val CHAT_DESKTOP_UA =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/145.0.0.0 Safari/537.36"

private val CHAT_AUTHOR_PALETTE = listOf(
    Color(0xFFF3B1BF),
    Color(0xFF93C5FD),
    Color(0xFF86EFAC),
    Color(0xFFFDE047),
    Color(0xFFC4B5FD),
    Color(0xFFFDBA74),
    Color(0xFF67E8F9),
    Color(0xFFF9A8D4),
)

private fun authorColorFor(name: String): Color {
    var hash = 0
    for (ch in name) hash = (hash * 31) + ch.code
    return CHAT_AUTHOR_PALETTE[kotlin.math.abs(hash) % CHAT_AUTHOR_PALETTE.size]
}

/**
 * Adaptive smooth drip queue shared by YouTube, Twitch, and Kick native chat clients.
 * Prevents polled batches (like YouTube's 2-4s polls) or IRC bursts from jumping in large chunks
 * by releasing one message at a time at a steady Twitch-like cadence.
 */
internal class SmoothChatDripBuffer(
    private val scope: CoroutineScope,
    private val target: MutableStateFlow<List<TwitchChatMessage>>,
    private val maxHistory: Int = 140,
    private val maxQueue: Int = 42,
    private val minIntervalMs: Long = 100L,
    private val maxIntervalMs: Long = 380L,
) {
    private val lock = Any()
    private val queue = ArrayDeque<TwitchChatMessage>()
    private var windowMs: Long = 2400L
    private var dripJob: Job? = null

    fun seedInitial(items: List<TwitchChatMessage>) {
        if (items.isEmpty()) return
        val recent = items.takeLast(14)
        target.value = (target.value + recent).takeLast(maxHistory)
    }

    fun enqueue(items: List<TwitchChatMessage>, pollWindowMs: Long = 2400L) {
        if (items.isEmpty()) return
        synchronized(lock) {
            if (pollWindowMs >= 400L) {
                windowMs = pollWindowMs.coerceAtMost(6000L)
            }
            for (msg in items) queue.addLast(msg)
            while (queue.size > maxQueue) {
                queue.removeFirst()
            }
            if (dripJob?.isActive != true) {
                dripJob = scope.launch(Dispatchers.Default) { drainLoop() }
            }
        }
    }

    fun enqueueSingle(item: TwitchChatMessage, pollWindowMs: Long = 1500L) {
        enqueue(listOf(item), pollWindowMs)
    }

    fun clear() {
        synchronized(lock) {
            queue.clear()
            dripJob?.cancel()
            dripJob = null
        }
    }

    private suspend fun drainLoop() {
        while (true) {
            val nextPair: Pair<TwitchChatMessage, Long>? = synchronized(lock) {
                if (queue.isEmpty()) {
                    null
                } else {
                    val count = queue.size
                    val msg = queue.removeFirst()
                    val step = (windowMs / count.coerceAtLeast(1)).coerceIn(minIntervalMs, maxIntervalMs)
                    msg to step
                }
            }
            if (nextPair == null) break
            val (msg, delayMs) = nextPair
            val current = target.value
            target.value = if (current.size >= maxHistory) {
                current.drop(current.size - maxHistory + 1) + msg
            } else {
                current + msg
            }
            delay(delayMs)
        }
    }
}

/**
 * Pure HTTPS native YouTube Live Chat client for Android TV.
 * Avoids mounting a second Chromium WebView (which causes grey-screen/GPU contention on 1.5 GB Chromecast HD)
 * by fetching `live_chat?is_popout=1` for initial messages + `youtubei/v1/live_chat/get_live_chat` polling.
 */
class YouTubeChatClient(
    private val scope: CoroutineScope,
) {
    private val _messages = MutableStateFlow<List<TwitchChatMessage>>(emptyList())
    val messages: StateFlow<List<TwitchChatMessage>> = _messages.asStateFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _unavailable = MutableStateFlow(false)
    val unavailable: StateFlow<Boolean> = _unavailable.asStateFlow()

    private val idGen = AtomicLong(1L)
    private val seenIds = LinkedHashSet<String>()
    private val dripBuffer = SmoothChatDripBuffer(scope = scope, target = _messages)
    private var pollJob: Job? = null

    fun connect(videoId: String) {
        disconnect()
        val safeId = videoId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
        if (safeId.length != 11) {
            _unavailable.value = true
            return
        }
        _unavailable.value = false
        _connected.value = false
        _messages.value = emptyList()
        seenIds.clear()

        pollJob = scope.launch(Dispatchers.IO) {
            try {
                val initHtml = fetchString("https://www.youtube.com/live_chat?is_popout=1&v=$safeId")
                if (initHtml.isNullOrBlank()) {
                    _unavailable.value = true
                    return@launch
                }
                val apiKey = Regex(""""INNERTUBE_API_KEY":"([^"]+)"""").find(initHtml)?.groupValues?.getOrNull(1)
                val clientVer = Regex(""""INNERTUBE_CLIENT_VERSION":"([^"]+)"""").find(initHtml)?.groupValues?.getOrNull(1)
                    ?: "2.20261201.00.00"
                val initJsonStr = extractYtInitialData(initHtml)

                var continuation: String? = null
                if (initJsonStr != null) {
                    val root = runCatching { JSONObject(initJsonStr) }.getOrNull()
                    val contObj = root?.optJSONObject("continuationContents")?.optJSONObject("liveChatContinuation")
                    if (contObj != null) {
                        dripBuffer.seedInitial(parseActions(contObj.optJSONArray("actions")))
                        continuation = extractLiveContinuation(contObj.optJSONArray("continuations"))?.first
                    }
                }
                if (continuation == null) {
                    continuation = Regex(""""(?:invalidationContinuationData|timedContinuationData)":\{[^}]*"continuation":"([^"]+)"""")
                        .find(initHtml)?.groupValues?.getOrNull(1)
                        ?: Regex(""""continuation":"([^"]{20,})"""").find(initHtml)?.groupValues?.getOrNull(1)
                }

                if (apiKey.isNullOrBlank() || continuation.isNullOrBlank()) {
                    _unavailable.value = true
                    return@launch
                }
                _connected.value = true

                var failures = 0
                while (isActive && !continuation.isNullOrBlank()) {
                    val payload = JSONObject().apply {
                        put(
                            "context",
                            JSONObject().put(
                                "client",
                                JSONObject()
                                    .put("clientName", "WEB")
                                    .put("clientVersion", clientVer),
                            ),
                        )
                        put("continuation", continuation)
                    }.toString()

                    val respText = postJson(
                        url = "https://www.youtube.com/youtubei/v1/live_chat/get_live_chat?key=$apiKey",
                        body = payload,
                    )
                    if (respText.isNullOrBlank()) {
                        failures++
                        if (failures >= 6) break
                        delay(3000L)
                        continue
                    }
                    failures = 0
                    val root = runCatching { JSONObject(respText) }.getOrNull()
                    val contObj = root?.optJSONObject("continuationContents")?.optJSONObject("liveChatContinuation")
                    if (contObj == null) {
                        delay(4000L)
                        continue
                    }
                    val next = extractLiveContinuation(contObj.optJSONArray("continuations"))
                    val waitMs = next?.second?.coerceIn(1500L, 6000L) ?: 3000L
                    dripBuffer.enqueue(parseActions(contObj.optJSONArray("actions")), waitMs)
                    if (next == null) {
                        delay(4000L)
                        continue
                    }
                    continuation = next.first
                    delay(waitMs)
                }
            } catch (_: Throwable) {
                if (_messages.value.isEmpty()) _unavailable.value = true
            }
        }
    }

    fun disconnect() {
        pollJob?.cancel()
        pollJob = null
        dripBuffer.clear()
        _connected.value = false
        _unavailable.value = false
        _messages.value = emptyList()
        seenIds.clear()
    }

    private fun extractYtInitialData(html: String): String? {
        val marker = html.indexOf("window[\"ytInitialData\"]")
            .takeIf { it >= 0 }
            ?: html.indexOf("var ytInitialData")
        if (marker < 0) return null
        val start = html.indexOf('{', marker)
        if (start < 0) return null
        val scriptEnd = html.indexOf("</script>", start)
        if (scriptEnd < 0) return null
        var end = scriptEnd
        while (end > start && html[end - 1].isWhitespace()) end--
        if (end > start && html[end - 1] == ';') end--
        while (end > start && html[end - 1].isWhitespace()) end--
        return if (end > start && html[end - 1] == '}') html.substring(start, end) else null
    }

    private fun extractLiveContinuation(arr: JSONArray?): Pair<String, Long>? {
        if (arr == null || arr.length() == 0) return null
        var fallback: Pair<String, Long>? = null
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val inv = item.optJSONObject("invalidationContinuationData")
            if (inv != null) {
                val token = inv.optString("continuation")
                if (token.isNotBlank()) return token to inv.optLong("timeoutMs", 2500L)
            }
            val timed = item.optJSONObject("timedContinuationData")
            if (timed != null) {
                val token = timed.optString("continuation")
                if (token.isNotBlank()) return token to timed.optLong("timeoutMs", 2500L)
            }
            val reload = item.optJSONObject("reloadContinuationData")
            if (reload != null && fallback == null) {
                val token = reload.optString("continuation")
                if (token.isNotBlank()) fallback = token to 2500L
            }
        }
        return fallback
    }

    private fun parseActions(actions: JSONArray?): List<TwitchChatMessage> {
        if (actions == null || actions.length() == 0) return emptyList()
        val added = mutableListOf<TwitchChatMessage>()
        for (i in 0 until actions.length()) {
            val item = actions.optJSONObject(i)
                ?.optJSONObject("addChatItemAction")
                ?.optJSONObject("item") ?: continue
            val renderer = item.optJSONObject("liveChatTextMessageRenderer")
                ?: item.optJSONObject("liveChatPaidMessageRenderer")
                ?: continue
            val ytMsgId = renderer.optString("id")
            if (ytMsgId.isNotBlank() && !seenIds.add(ytMsgId)) continue
            if (seenIds.size > 400) {
                seenIds.iterator().let { it.next(); it.remove() }
            }

            val rawAuthor = renderer.optJSONObject("authorName")?.optString("simpleText").orEmpty().trim()
            if (rawAuthor.isEmpty()) continue
            val author = rawAuthor.removePrefix("@")

            val badges = renderer.optJSONArray("authorBadges")
            val authorColor = resolveYouTubeAuthorColor(author, badges)

            val runs = renderer.optJSONObject("message")?.optJSONArray("runs") ?: continue
            val segments = mutableListOf<ChatSegment>()
            for (rIdx in 0 until runs.length()) {
                val run = runs.optJSONObject(rIdx) ?: continue
                val text = run.optString("text", "")
                if (text.isNotEmpty()) {
                    segments.add(ChatSegment.Text(text))
                    continue
                }
                val emoji = run.optJSONObject("emoji") ?: continue
                val thumbs = emoji.optJSONObject("image")?.optJSONArray("thumbnails")
                val imgUrl = thumbs?.optJSONObject(thumbs.length() - 1)?.optString("url")
                val shortcut = emoji.optJSONArray("shortcuts")?.optString(0)
                    ?: emoji.optString("emojiId", "")
                if (!imgUrl.isNullOrBlank() && imgUrl.startsWith("https://")) {
                    segments.add(ChatSegment.Emote(name = shortcut.ifBlank { "emoji" }, url = imgUrl))
                } else if (shortcut.isNotBlank()) {
                    segments.add(ChatSegment.Text(shortcut))
                }
            }
            if (segments.isEmpty()) continue
            added.add(
                TwitchChatMessage(
                    id = idGen.getAndIncrement(),
                    author = author,
                    authorColor = authorColor,
                    segments = segments,
                ),
            )
        }
        return added
    }

    private fun resolveYouTubeAuthorColor(author: String, badges: JSONArray?): Color {
        if (badges != null) {
            for (i in 0 until badges.length()) {
                val iconType = badges.optJSONObject(i)
                    ?.optJSONObject("liveChatAuthorBadgeRenderer")
                    ?.optJSONObject("icon")
                    ?.optString("iconType")
                    .orEmpty()
                when (iconType) {
                    "OWNER" -> return Color(0xFFFACC15)
                    "MODERATOR" -> return Color(0xFF60A5FA)
                }
                val tooltip = badges.optJSONObject(i)
                    ?.optJSONObject("liveChatAuthorBadgeRenderer")
                    ?.optString("tooltip")
                    .orEmpty()
                if (tooltip.contains("Member", ignoreCase = true)) {
                    return Color(0xFF4ADE80)
                }
            }
        }
        return authorColorFor(author)
    }

    private fun fetchString(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", CHAT_DESKTOP_UA)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        LIVE_CHAT_HTTP.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }.getOrNull()

    private fun postJson(url: String, body: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", CHAT_DESKTOP_UA)
            .header("Accept-Language", "en-US,en;q=0.9")
            .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        LIVE_CHAT_HTTP.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }.getOrNull()
}

/**
 * Pure WebSocket native Kick Live Chat client for Android TV (zero extra WebView).
 * Resolves `chatroom.id` via Kick's public API v2 and streams live messages + Kick emotes via Pusher WebSocket.
 */
class KickChatClient(
    private val scope: CoroutineScope,
) {
    private val _messages = MutableStateFlow<List<TwitchChatMessage>>(emptyList())
    val messages: StateFlow<List<TwitchChatMessage>> = _messages.asStateFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _unavailable = MutableStateFlow(false)
    val unavailable: StateFlow<Boolean> = _unavailable.asStateFlow()

    private val idGen = AtomicLong(1L)
    private val dripBuffer = SmoothChatDripBuffer(scope = scope, target = _messages, minIntervalMs = 95L, maxIntervalMs = 320L)
    private var connectJob: Job? = null
    private var emoteJob: Job? = null
    private var webSocket: WebSocket? = null

    @Volatile
    private var thirdPartyEmotes: Map<String, String> = emptyMap()

    fun connect(channel: String) {
        disconnect()
        val clean = channel.trim().lowercase()
        if (clean.isBlank()) {
            _unavailable.value = true
            return
        }
        _unavailable.value = false
        _connected.value = false
        _messages.value = emptyList()

        connectJob = scope.launch(Dispatchers.IO) {
            val channelInfo = runCatching {
                val req = Request.Builder()
                    .url("https://kick.com/api/v2/channels/$clean")
                    .header("User-Agent", CHAT_DESKTOP_UA)
                    .build()
                LIVE_CHAT_HTTP.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching null
                    val raw = resp.body?.string() ?: return@runCatching null
                    val obj = JSONObject(raw)
                    val chatroomId = obj.optJSONObject("chatroom")?.optLong("id")?.takeIf { it > 0L }
                    val userId = obj.optLong("user_id").takeIf { it > 0L }?.toString()
                    chatroomId?.let { it to userId }
                }
            }.getOrNull()

            if (channelInfo == null) {
                _unavailable.value = true
                return@launch
            }
            val (chatroomId, kickUserId) = channelInfo

            emoteJob?.cancel()
            emoteJob = scope.launch(Dispatchers.IO) {
                val merged = LinkedHashMap<String, String>()
                merged.putAll(TwitchChatClient.fetchGlobalThirdPartyEmotes())
                if (!kickUserId.isNullOrBlank()) {
                    merged.putAll(TwitchChatClient.fetchKickSevenTvEmotes(kickUserId))
                }
                if (isActive) {
                    thirdPartyEmotes = merged
                }
            }

            val wsReq = Request.Builder()
                .url("wss://ws-us2.pusher.com/app/32cbd69e4b950bf97679?protocol=7&client=js&version=8.4.0-rc2&flash=false")
                .build()
            webSocket = LIVE_CHAT_HTTP.newWebSocket(
                wsReq,
                object : WebSocketListener() {
                    override fun onOpen(ws: WebSocket, response: Response) {
                        val sub = JSONObject()
                            .put("event", "pusher:subscribe")
                            .put(
                                "data",
                                JSONObject()
                                    .put("auth", "")
                                    .put("channel", "chatrooms.$chatroomId.v2"),
                            )
                            .toString()
                        ws.send(sub)
                        _connected.value = true
                    }

                    override fun onMessage(ws: WebSocket, text: String) {
                        val envelope = runCatching { JSONObject(text) }.getOrNull() ?: return
                        val event = envelope.optString("event")
                        if (!event.endsWith("ChatMessageEvent")) return
                        val dataStr = envelope.optString("data")
                        val data = runCatching { JSONObject(dataStr) }.getOrNull() ?: return
                        val sender = data.optJSONObject("sender")
                        val author = sender?.optString("username").orEmpty().trim()
                        val content = data.optString("content").trim()
                        if (author.isEmpty() || content.isEmpty()) return

                        val hexColor = sender?.optJSONObject("identity")?.optString("color").orEmpty()
                        val authorColor = parseHexColorOrNull(hexColor) ?: authorColorFor(author)
                        val segments = parseKickEmotes(content, thirdPartyEmotes)
                        if (segments.isEmpty()) return

                        val msg = TwitchChatMessage(
                            id = idGen.getAndIncrement(),
                            author = author,
                            authorColor = authorColor,
                            segments = segments,
                        )
                        dripBuffer.enqueueSingle(msg, 1500L)
                    }

                    override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                        _connected.value = false
                    }

                    override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                        _connected.value = false
                    }
                },
            )
        }
    }

    fun disconnect() {
        connectJob?.cancel()
        connectJob = null
        emoteJob?.cancel()
        emoteJob = null
        dripBuffer.clear()
        webSocket?.close(1000, "closed")
        webSocket = null
        _connected.value = false
        _unavailable.value = false
        _messages.value = emptyList()
        thirdPartyEmotes = emptyMap()
    }

    private fun parseKickEmotes(
        text: String,
        thirdParty: Map<String, String>,
    ): List<ChatSegment> {
        val regex = Regex("""\[emote:(\d+):([^\]]+)]""")
        val out = mutableListOf<ChatSegment>()
        var cursor = 0
        for (m in regex.findAll(text)) {
            if (m.range.first > cursor) {
                TwitchChatClient.appendThirdPartyEmoteTokens(
                    text.substring(cursor, m.range.first),
                    thirdParty,
                    out,
                )
            }
            val emoteId = m.groupValues[1]
            val emoteName = m.groupValues[2]
            out.add(
                ChatSegment.Emote(
                    name = emoteName,
                    url = "https://files.kick.com/emotes/$emoteId/fullsize",
                ),
            )
            cursor = m.range.last + 1
        }
        if (cursor < text.length) {
            TwitchChatClient.appendThirdPartyEmoteTokens(
                text.substring(cursor),
                thirdParty,
                out,
            )
        }
        return out
    }

    private fun parseHexColorOrNull(hex: String): Color? {
        val clean = hex.trim().removePrefix("#")
        if (clean.length != 6) return null
        val rgb = clean.toLongOrNull(16) ?: return null
        return Color(0xFF000000L or rgb)
    }
}
