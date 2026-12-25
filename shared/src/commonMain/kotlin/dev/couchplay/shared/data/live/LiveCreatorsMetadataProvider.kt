package dev.couchplay.shared.data.live

import dev.couchplay.shared.model.LiveChannel
import dev.couchplay.shared.model.LiveSource
import dev.couchplay.shared.platform.createPlatformHttpClient
import dev.couchplay.shared.platform.currentTimeMillis
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

data class LiveBroadcastStream(
    val videoId: String,
    val title: String,
    val thumbnail: String? = null,
    val viewers: Int? = null,
)

data class LiveSourceStatus(
    val platform: String,
    val source: LiveSource,
    val isLive: Boolean = false,
    val name: String? = null,
    val avatar: String? = null,
    val thumbnail: String? = null,
    val title: String? = null,
    val category: String? = null,
    val viewers: Int? = null,
    val startedAt: String? = null,
    val activeVideoId: String? = null,
    val streams: List<LiveBroadcastStream> = emptyList(),
    val linkedProfiles: List<String> = emptyList(),
)

data class LiveChannelStatus(
    val channel: LiveChannel,
    val platforms: Map<String, LiveSourceStatus>,
) {
    val livePlatforms: Set<String>
        get() = platforms.filterValues { it.isLive }.keys

    val isAnyLive: Boolean
        get() = platforms.values.any { it.isLive }

    val primaryLiveStatus: LiveSourceStatus?
        get() = platforms[channel.preferred]?.takeIf { it.isLive }
            ?: platforms.values.firstOrNull { it.isLive }

    val bestAvatar: String?
        get() = platforms[channel.preferred]?.avatar
            ?: platforms.values.firstNotNullOfOrNull { it.avatar }

    val bestThumbnail: String?
        get() = primaryLiveStatus?.thumbnail
            ?: platforms.values.firstNotNullOfOrNull { it.thumbnail }

    val bestDisplayName: String
        get() = if (channel.autoName) {
            platforms[channel.preferred]?.name?.takeIf { it.isNotBlank() }
                ?: platforms.values.firstNotNullOfOrNull { it.name?.takeIf(String::isNotBlank) }
                ?: channel.name
        } else {
            channel.name
        }

    val combinedViewers: Int?
        get() {
            val liveCounts = platforms.values.filter { it.isLive }.mapNotNull { it.viewers }
            if (liveCounts.isEmpty()) return null
            return liveCounts.sum()
        }
}

data class DiscoveredCreatorChannel(
    val platform: String,
    val source: LiveSource,
    val name: String,
)

/**
 * Pure HTTPS public metadata resolver for Twitch, Kick, and YouTube LIVE channels
 * (port of desktop `live-creators/metadata.mjs` for Android TV & shared Kotlin code).
 * Never sends credentials or cookies.
 */
class LiveCreatorsMetadataProvider(
    private val http: HttpClient = createPlatformHttpClient(),
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val cacheMutex = Mutex()
    private val cache = LinkedHashMap<String, CachedEntry>()
    // Persists latest resolved status per source URL so returning to the LIVE tab is instant.
    private val snapshotCache = MutableStateFlow<Map<String, LiveSourceStatus>>(emptyMap())
    // Fast endpoints (Twitch head / Kick API) run 8-wide while multi-MB YouTube pages stay capped at 3.
    private val fetchSemaphore = Semaphore(8)
    private val youtubeSemaphore = Semaphore(3)

    private data class CachedEntry(
        val expiresAtMs: Long,
        val status: LiveSourceStatus,
    )

    /**
     * Returns immediately available cached statuses for instant UI rendering before network refresh completes.
     */
    fun snapshotFor(channels: List<LiveChannel>): Map<String, LiveChannelStatus> {
        if (channels.isEmpty()) return emptyMap()
        val snap = snapshotCache.value
        if (snap.isEmpty()) return emptyMap()
        val out = linkedMapOf<String, LiveChannelStatus>()
        for (ch in channels) {
            val platforms = linkedMapOf<String, LiveSourceStatus>()
            for ((platform, src) in ch.sources) {
                val url = LiveCreatorsModel.sourceUrl(src)
                val hit = snap[url]
                if (hit != null) {
                    platforms[platform] = hit.copy(source = src)
                }
            }
            if (platforms.isNotEmpty()) {
                out[ch.id] = LiveChannelStatus(channel = ch, platforms = platforms)
            }
        }
        return out
    }

    suspend fun clearCache() {
        cacheMutex.withLock { cache.clear() }
        snapshotCache.value = emptyMap()
    }

    fun close() {
        runCatching { http.close() }
    }

    suspend fun refreshChannels(
        channels: List<LiveChannel>,
        force: Boolean = false,
    ): Map<String, LiveChannelStatus> = refreshChannelsProgressive(
        channels = channels,
        force = force,
        onChannelUpdated = null,
    )

    /**
     * Refreshes all channels concurrently and invokes [onChannelUpdated] for each channel
     * as soon as its sources finish (so fast Kick/Twitch channels appear in <1s without waiting for YouTube).
     */
    suspend fun refreshChannelsProgressive(
        channels: List<LiveChannel>,
        force: Boolean = false,
        onChannelUpdated: (suspend (channelId: String, status: LiveChannelStatus) -> Unit)? = null,
    ): Map<String, LiveChannelStatus> = withContext(Dispatchers.Default) {
        if (channels.isEmpty()) return@withContext emptyMap()
        // Pre-fetch ALL Twitch sources in a single ~50ms batch GQL request so Twitch cards appear immediately.
        val twitchSources = channels.mapNotNull { it.sources["twitch"] }
        if (twitchSources.isNotEmpty()) {
            prefetchTwitchBatchGql(twitchSources, force = force)
        }
        coroutineScope {
            channels.map { ch ->
                async {
                    val platformStatuses = ch.sources.entries.map { (platform, src) ->
                        async {
                            platform to fetchSourceStatus(src, force = force)
                        }
                    }.awaitAll().toMap()
                    val status = LiveChannelStatus(channel = ch, platforms = platformStatuses)
                    onChannelUpdated?.invoke(ch.id, status)
                    ch.id to status
                }
            }.awaitAll().toMap()
        }
    }

    private suspend fun prefetchTwitchBatchGql(sources: List<LiveSource>, force: Boolean) {
        val now = currentTimeMillis()
        val pending = linkedMapOf<String, Pair<LiveSource, String>>()
        for (src in sources) {
            val login = src.channel?.trim()?.lowercase().orEmpty()
            if (!login.matches(Regex("^[a-z0-9_]{1,40}$"))) continue
            val url = LiveCreatorsModel.sourceUrl(src)
            if (url.isBlank() || pending.containsKey(login)) continue
            if (!force) {
                val hit = cacheMutex.withLock { cache[url]?.takeIf { it.expiresAtMs > now } }
                if (hit != null) continue
            }
            pending[login] = src to url
        }
        if (pending.isEmpty()) return
        val entries = pending.entries.toList()
        for (chunk in entries.chunked(35)) {
            val fields = chunk.mapIndexed { idx, (login, _) ->
                """u$idx:user(login:"$login"){id login displayName profileImageURL(width:150) stream{id title viewersCount createdAt previewImageURL(width:640,height:360) game{displayName}}}"""
            }.joinToString(" ")
            val bodyJson = """{"query":${Json.encodeToString(kotlinx.serialization.serializer<String>(), "query{$fields}")}}"""
            val raw = withTimeoutOrNull(5000L) {
                runCatching {
                    val resp = http.post("https://gql.twitch.tv/gql") {
                        header("Client-Id", TWITCH_GQL_CLIENT_ID)
                        contentType(ContentType.Application.Json)
                        setBody(bodyJson)
                    }
                    if (resp.status.isSuccess()) resp.bodyAsText() else null
                }.getOrNull()
            } ?: continue
            val dataObj = runCatching { json.parseToJsonElement(raw).jsonObject["data"] as? JsonObject }.getOrNull()
                ?: continue
            val expires = currentTimeMillis() + CACHE_TTL_MS
            val resolvedMap = linkedMapOf<String, LiveSourceStatus>()
            chunk.forEachIndexed { idx, (_, pair) ->
                val (src, url) = pair
                val userObj = dataObj["u$idx"] as? JsonObject ?: return@forEachIndexed
                val status = parseTwitchGqlUser(userObj, src) ?: return@forEachIndexed
                resolvedMap[url] = status
            }
            if (resolvedMap.isNotEmpty()) {
                cacheMutex.withLock {
                    for ((url, st) in resolvedMap) {
                        cache[url] = CachedEntry(expiresAtMs = expires, status = st)
                    }
                }
                snapshotCache.update { prev ->
                    val next = LinkedHashMap(prev)
                    next.putAll(resolvedMap)
                    next
                }
            }
        }
    }

    private fun parseTwitchGqlUser(userObj: JsonObject, source: LiveSource): LiveSourceStatus? {
        val login = userObj["login"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: source.channel
        val name = userObj["displayName"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: login
        val avatar = trustedImage(userObj["profileImageURL"]?.jsonPrimitive?.contentOrNull, "twitch")
        val stream = userObj["stream"] as? JsonObject
        val isLive = stream != null
        val title = stream?.get("title")?.jsonPrimitive?.contentOrNull
        val viewers = stream?.get("viewersCount")?.jsonPrimitive?.intOrNull
        val startedAt = stream?.get("createdAt")?.jsonPrimitive?.contentOrNull
        val thumbnail = if (isLive) {
            trustedImage(stream?.get("previewImageURL")?.jsonPrimitive?.contentOrNull, "twitch")
                ?: login?.takeIf { it.isNotBlank() }?.let {
                    "https://static-cdn.jtvnw.net/previews-ttv/live_user_${it.lowercase()}-640x360.jpg"
                }
        } else {
            null
        }
        val category = (stream?.get("game") as? JsonObject)?.get("displayName")?.jsonPrimitive?.contentOrNull
        return LiveSourceStatus(
            platform = "twitch",
            source = source,
            isLive = isLive,
            name = name,
            avatar = avatar,
            thumbnail = thumbnail,
            title = title,
            category = category,
            viewers = viewers,
            startedAt = startedAt,
        )
    }

    private fun isEmptyFetchFailure(status: LiveSourceStatus): Boolean {
        return !status.isLive &&
            status.name.isNullOrBlank() &&
            status.avatar.isNullOrBlank() &&
            status.title.isNullOrBlank() &&
            status.streams.isEmpty()
    }

    suspend fun fetchSourceStatus(source: LiveSource, force: Boolean = false): LiveSourceStatus {
        val url = LiveCreatorsModel.sourceUrl(source)
        if (url.isBlank()) return LiveSourceStatus(platform = source.platform, source = source)

        val now = currentTimeMillis()
        if (!force) {
            cacheMutex.withLock {
                cache[url]?.takeIf { it.expiresAtMs > now }?.let { return it.status }
            }
        }

        var resolved = fetchSemaphore.withPermit {
            when (source.platform) {
                "twitch" -> fetchTwitch(source, url)
                "kick" -> fetchKick(source, url)
                "youtube" -> youtubeSemaphore.withPermit { fetchYouTube(source, url) }
                else -> LiveSourceStatus(platform = source.platform, source = source)
            }
        }

        // One lightweight retry on transient network/timeout failure so live streams don't sporadically vanish.
        if (isEmptyFetchFailure(resolved)) {
            kotlinx.coroutines.delay(250L)
            resolved = fetchSemaphore.withPermit {
                when (source.platform) {
                    "twitch" -> fetchTwitch(source, url)
                    "kick" -> fetchKick(source, url)
                    "youtube" -> youtubeSemaphore.withPermit { fetchYouTube(source, url) }
                    else -> LiveSourceStatus(platform = source.platform, source = source)
                }
            }
        }

        if (isEmptyFetchFailure(resolved)) {
            // Do not poison the 90s cache or wipe a previously-valid snapshot on transient failure.
            return snapshotCache.value[url]?.copy(source = source) ?: resolved
        }

        val existingSnap = snapshotCache.value[url]
        if (resolved.avatar == null && existingSnap?.avatar != null) {
            resolved = resolved.copy(avatar = existingSnap.avatar)
        }
        if (resolved.isLive && resolved.thumbnail == null && existingSnap?.thumbnail != null) {
            resolved = resolved.copy(thumbnail = existingSnap.thumbnail)
        }

        cacheMutex.withLock {
            cache[url] = CachedEntry(expiresAtMs = currentTimeMillis() + CACHE_TTL_MS, status = resolved)
            if (cache.size > 400) {
                val firstKey = cache.keys.firstOrNull()
                if (firstKey != null) cache.remove(firstKey)
            }
        }
        snapshotCache.update { prev ->
            val next = LinkedHashMap(prev)
            next[url] = resolved
            if (next.size > 400) {
                next.keys.firstOrNull()?.let { next.remove(it) }
            }
            next
        }
        return resolved
    }

    suspend fun findCreatorChannels(query: String): List<DiscoveredCreatorChannel> = withContext(Dispatchers.Default) {
        val clean = query.trim().removePrefix("@").lowercase()
        if (clean.length !in 1..60) return@withContext emptyList()
        val handles = listOf(
            clean.replace(Regex("[\\s.]+"), ""),
            clean.replace(Regex("[\\s.]+"), "_"),
        ).distinct().filter { it.matches(Regex("^[a-z0-9_][a-z0-9_-]{0,39}$")) }
        if (handles.isEmpty()) return@withContext emptyList()

        val found = linkedMapOf<String, DiscoveredCreatorChannel>()
        coroutineScope {
            listOf("twitch", "kick").map { platform ->
                async {
                    for (handle in handles) {
                        val src = LiveCreatorsModel.parseSource(handle, platform) ?: continue
                        val status = fetchSourceStatus(src)
                        if (!status.name.isNullOrBlank()) {
                            return@async platform to Pair(
                                DiscoveredCreatorChannel(platform, src, status.name),
                                status.linkedProfiles,
                            )
                        }
                    }
                    null
                }
            }.awaitAll().filterNotNull().forEach { (platform, pair) ->
                found[platform] = pair.first
                for (link in pair.second.take(12)) {
                    val linkedSrc = LiveCreatorsModel.parseSource(link) ?: continue
                    if (linkedSrc.platform !in found) {
                        val linkedStatus = fetchSourceStatus(linkedSrc)
                        if (!linkedStatus.name.isNullOrBlank()) {
                            found[linkedSrc.platform] = DiscoveredCreatorChannel(
                                platform = linkedSrc.platform,
                                source = linkedSrc,
                                name = linkedStatus.name,
                            )
                        }
                    }
                }
            }
        }
        LiveCreatorsModel.PLATFORMS.mapNotNull { found[it] }
    }

    private suspend fun fetchTwitch(source: LiveSource, url: String): LiveSourceStatus {
        val login = source.channel?.trim()?.lowercase().orEmpty()
        if (login.matches(Regex("^[a-z0-9_]{1,40}$"))) {
            val bodyJson = """{"query":"query{user(login:\"$login\"){id login displayName profileImageURL(width:150) stream{id title viewersCount createdAt previewImageURL(width:640,height:360) game{displayName}}}}"}"""
            val raw = withTimeoutOrNull(4500L) {
                runCatching {
                    val resp = http.post("https://gql.twitch.tv/gql") {
                        header("Client-Id", TWITCH_GQL_CLIENT_ID)
                        contentType(ContentType.Application.Json)
                        setBody(bodyJson)
                    }
                    if (resp.status.isSuccess()) resp.bodyAsText() else null
                }.getOrNull()
            }
            if (raw != null) {
                val userObj = runCatching {
                    (json.parseToJsonElement(raw).jsonObject["data"] as? JsonObject)?.get("user") as? JsonObject
                }.getOrNull()
                if (userObj != null) {
                    parseTwitchGqlUser(userObj, source)?.let { return it }
                }
            }
        }
        val html = fetchTextStreaming(url, timeoutMs = 6500L, maxBytes = 256_000, stopMarker = "</head>")
            ?: return LiveSourceStatus(platform = "twitch", source = source)
        val parsed = parseHtmlMetadata(html, "twitch")
        var viewers = parsed.viewers
        if (parsed.isLive && !source.channel.isNullOrBlank()) {
            val countText = fetchTextStreaming(
                url = "https://decapi.me/twitch/viewercount/${source.channel}",
                timeoutMs = 2800L,
                maxBytes = 4_096,
            )?.trim()
            if (countText != null && countText.matches(Regex("^\\d{1,9}$"))) {
                viewers = countText.toIntOrNull()
            }
        }
        return parsed.copy(source = source, viewers = viewers)
    }

    private suspend fun fetchKick(source: LiveSource, url: String): LiveSourceStatus {
        val channel = source.channel.orEmpty()
        // Public Kick JSON API v2 is ~15 KB and resolves in ~200ms
        if (channel.isNotBlank()) {
            val apiBody = fetchTextStreaming(
                url = "https://kick.com/api/v2/channels/$channel",
                timeoutMs = 4500L,
                maxBytes = 128_000,
            )
            if (!apiBody.isNullOrBlank() && apiBody.trimStart().startsWith("{")) {
                parseKickApiJson(apiBody, source)?.let { return it }
            }
        }
        val html = fetchTextStreaming(url, timeoutMs = 6500L, maxBytes = 384_000, stopMarker = "#profile\",\"url\"")
            ?: return LiveSourceStatus(platform = "kick", source = source)
        return parseHtmlMetadata(html, "kick").copy(source = source)
    }

    private fun hasCompleteYtInitialData(html: String): Boolean {
        val start = html.indexOf("var ytInitialData")
        return start >= 0 && html.indexOf("</script>", start) > start
    }

    private suspend fun fetchYouTube(source: LiveSource, url: String): LiveSourceStatus {
        val streamsPageUrl = LiveCreatorsModel.sourceStreamsPageUrl(source)

        // Single-request fast path for channel sources: `/streams` already holds name, avatar,
        // live badges, all simultaneous broadcasts, thumbnails, and viewer counts!
        // Offline channels finish in ONE request instead of downloading `/live` + `/streams`.
        if (streamsPageUrl != null && source.video.isNullOrBlank()) {
            val streamsHtml = fetchTextStreaming(
                url = streamsPageUrl,
                timeoutMs = 9000L,
                maxBytes = 3_500_000,
                stopAfterYtInitialData = true,
            )
            if (streamsHtml != null && hasCompleteYtInitialData(streamsHtml)) {
                val channelMeta = parseHtmlMetadata(streamsHtml, "youtube")
                val gridStreams = parseYouTubeStreamsGrid(streamsHtml)
                if (gridStreams.isEmpty()) {
                    return channelMeta.copy(
                        source = source,
                        isLive = false,
                        streams = emptyList(),
                    )
                }
                val primary = gridStreams.first()
                val fallbackThumb = primary.thumbnail
                    ?: "https://i.ytimg.com/vi/${primary.videoId}/hqdefault_live.jpg"
                // Enrich startedAt + exact viewers from `/live` only when actually LIVE
                val liveMeta = fetchTextStreaming(
                    url = url,
                    timeoutMs = 5500L,
                    maxBytes = 1_300_000,
                )?.let { parseHtmlMetadata(it, "youtube") }

                return LiveSourceStatus(
                    platform = "youtube",
                    source = source,
                    isLive = true,
                    name = channelMeta.name?.takeIf { it.isNotBlank() } ?: liveMeta?.name,
                    avatar = channelMeta.avatar ?: liveMeta?.avatar,
                    thumbnail = liveMeta?.thumbnail ?: fallbackThumb,
                    title = primary.title.takeIf { it.isNotBlank() } ?: liveMeta?.title,
                    viewers = liveMeta?.viewers ?: primary.viewers,
                    startedAt = liveMeta?.startedAt,
                    activeVideoId = primary.videoId,
                    streams = gridStreams.map { st ->
                        if (st.thumbnail != null) st
                        else st.copy(thumbnail = "https://i.ytimg.com/vi/${st.videoId}/hqdefault_live.jpg")
                    },
                )
            }
        }

        // Fallback for direct YouTube video URLs or if `/streams` was truncated/failed
        val liveHtml = fetchTextStreaming(url, timeoutMs = 8000L, maxBytes = 1_600_000)
            ?: return LiveSourceStatus(platform = "youtube", source = source)
        val base = parseHtmlMetadata(liveHtml, "youtube").copy(source = source)
        val liveVideoFromHtml = if (base.isLive) {
            Regex("""href="https://www\.youtube\.com/watch\?v=([\w-]{11})"""").find(liveHtml)?.groupValues?.getOrNull(1)
                ?: Regex("""canonical"[^>]+watch\?v=([\w-]{11})""").find(liveHtml)?.groupValues?.getOrNull(1)
        } else {
            null
        }
        val effectiveVideoId = liveVideoFromHtml ?: source.video
        val effectiveThumb = base.thumbnail
            ?: effectiveVideoId?.takeIf { base.isLive }?.let { "https://i.ytimg.com/vi/$it/hqdefault_live.jpg" }
        return base.copy(
            thumbnail = effectiveThumb,
            activeVideoId = effectiveVideoId,
        )
    }

    /**
     * Streams the HTTP response in 32 KB chunks and aborts the connection immediately once
     * [stopMarker], `var ytInitialData ... </script>`, or [maxBytes] is reached.
     * Avoids downloading full multi-MB HTML payloads before truncation.
     */
    private suspend fun fetchTextStreaming(
        url: String,
        timeoutMs: Long = 6000L,
        maxBytes: Int = 512_000,
        stopMarker: String? = null,
        stopAfterYtInitialData: Boolean = false,
    ): String? {
        return withTimeoutOrNull(timeoutMs) {
            runCatching {
                http.prepareGet(url) {
                    header("Accept-Language", "en-US,en;q=0.9")
                    header("User-Agent", DESKTOP_UA)
                }.execute { response ->
                    if (!response.status.isSuccess()) return@execute null
                    val channel = response.bodyAsChannel()
                    val buf = ByteArray(32_768)
                    val out = StringBuilder(minOf(maxBytes, 65_536))
                    var totalBytes = 0
                    var ytDataStart = -1
                    var nextCheckAt = 0

                    while (totalBytes < maxBytes) {
                        val toRead = minOf(buf.size, maxBytes - totalBytes)
                        val read = channel.readAvailable(buf, 0, toRead)
                        if (read <= 0) break
                        out.append(buf.decodeToString(0, read))
                        totalBytes += read

                        if (stopMarker != null && totalBytes >= nextCheckAt) {
                            val idx = out.indexOf(stopMarker)
                            if (idx >= 0) {
                                // Read at most one tiny trailing window (16 KB) so JSON-LD closing tags finish
                                val targetEnd = idx + stopMarker.length + 16_384
                                if (out.length >= targetEnd || stopMarker == "</head>") {
                                    break
                                }
                            }
                            nextCheckAt = totalBytes + 32_768
                        }
                        if (stopAfterYtInitialData && totalBytes >= nextCheckAt) {
                            if (ytDataStart < 0) {
                                ytDataStart = out.indexOf("var ytInitialData")
                            }
                            if (ytDataStart >= 0 && out.indexOf("</script>", ytDataStart) > ytDataStart) {
                                break
                            }
                            nextCheckAt = totalBytes + 65_536
                        }
                    }
                    out.toString()
                }
            }.getOrNull()
        }
    }

    internal fun parseKickApiJson(raw: String, source: LiveSource): LiveSourceStatus? {
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        val userObj = root["user"] as? JsonObject
        val name = userObj?.get("username")?.jsonPrimitive?.contentOrNull
            ?: root["slug"]?.jsonPrimitive?.contentOrNull
        val avatar = trustedImage(userObj?.get("profile_pic")?.jsonPrimitive?.contentOrNull, "kick")
        val livestream = root["livestream"] as? JsonObject
        val isLive = livestream != null && livestream["is_live"]?.jsonPrimitive?.booleanOrNull != false
        val title = livestream?.get("session_title")?.jsonPrimitive?.contentOrNull
        val viewers = livestream?.get("viewer_count")?.jsonPrimitive?.intOrNull
        val thumbObj = livestream?.get("thumbnail") as? JsonObject
        val channelId = root["id"]?.jsonPrimitive?.longOrNull
            ?: livestream?.get("channel_id")?.jsonPrimitive?.longOrNull
        val srcsetUrl = thumbObj?.get("srcset")?.jsonPrimitive?.contentOrNull?.let { srcset ->
            Regex("""(https://\S+?)\s+\d+w""").find(srcset)?.groupValues?.getOrNull(1)
        }
        val thumbnail = trustedImage(
            thumbObj?.get("url")?.jsonPrimitive?.contentOrNull
                ?: thumbObj?.get("src")?.jsonPrimitive?.contentOrNull
                ?: srcsetUrl
                ?: (livestream?.get("thumbnail") as? JsonPrimitive)?.contentOrNull,
            "kick",
        ) ?: if (isLive && channelId != null) {
            // Kick's channel API often omits the thumbnail; its public endpoint is keyed by channel id.
            "https://web.kick.com/api/v1/channels/$channelId/thumbnail.jpeg?height=360"
        } else {
            null
        }
        val categories = livestream?.get("categories") as? JsonArray
        val category = (categories?.firstOrNull() as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
        return LiveSourceStatus(
            platform = "kick",
            source = source,
            isLive = isLive,
            name = name,
            avatar = avatar,
            thumbnail = thumbnail,
            title = title,
            category = category,
            viewers = viewers,
        )
    }

    internal fun parseHtmlMetadata(html: String, platform: String): LiveSourceStatus {
        val ldObjects = mutableListOf<JsonObject>()
        extractLdJsonBlocks(html).forEach { block ->
            runCatching {
                collectJsonObjects(json.parseToJsonElement(block), ldObjects)
            }
        }
        val profile = ldObjects.firstOrNull { it["@type"]?.jsonPrimitive?.contentOrNull == "ProfilePage" }
        val person = profile?.get("mainEntity") as? JsonObject
        val broadcast = ldObjects.firstOrNull { it["@type"]?.jsonPrimitive?.contentOrNull == "BroadcastEvent" }
        val videoObj = ldObjects.firstOrNull { obj ->
            obj["@type"]?.jsonPrimitive?.contentOrNull == "VideoObject" &&
                hasLivePublication(obj["publication"])
        }

        // Parse <meta> tags once from <head> (or first 128 KB) with zero ICU backtracking regexes.
        val metaMap = extractMetaTags(html)
        val liveMeta = metaMap["isLiveBroadcast"]
        val liveEnded = platform == "youtube" && metaMap.containsKey("endDate")
        val liveNowMatch = if (platform == "youtube") {
            findYouTubeIsLiveNow(html)
        } else {
            null
        }
        val isLive = when {
            liveNowMatch != null -> liveNowMatch
            liveEnded -> false
            broadcast?.get("isLiveBroadcast")?.jsonPrimitive?.booleanOrNull == true -> true
            liveMeta.equals("true", ignoreCase = true) -> true
            else -> false
        }

        val ogTitle = metaMap["og:title"]
        val rawName = person?.get("name")?.jsonPrimitive?.contentOrNull
            ?: ogTitle?.replace(TITLE_SUFFIX_REGEX, "")?.trim()

        val personImageEl = person?.get("image")
        val personImageUrl = when (personImageEl) {
            is JsonPrimitive -> personImageEl.contentOrNull
            is JsonObject -> personImageEl["url"]?.jsonPrimitive?.contentOrNull
            else -> null
        }
        val ogImage = metaMap["og:image"]
        val avatar = trustedImage(personImageUrl, platform)
            ?: when {
                platform != "youtube" -> trustedImage(ogImage, platform)
                isYouTubeAvatarHost(ogImage) || profile != null -> trustedImage(ogImage, platform)
                else -> null
            }

        val videoThumbUrl = extractLastString(videoObj?.get("thumbnailUrl"))
            ?: if (platform == "youtube" && isLive && !isYouTubeAvatarHost(ogImage)) ogImage else null
        val thumbnail = trustedImage(videoThumbUrl, platform)

        val ogDesc = metaMap["og:description"]
        val streamTitle = when {
            isLive && platform == "twitch" -> ogDesc?.substringBefore(" | Streaming ")?.trim()
            platform == "youtube" -> ogTitle?.replace(Regex("""\s*-\s*YouTube$""", RegexOption.IGNORE_CASE), "")?.trim()
            isLive && platform == "kick" -> videoObj?.get("name")?.jsonPrimitive?.contentOrNull
                ?.takeUnless { it.contains("Live Stream - Watch", ignoreCase = true) }
            else -> null
        }
        val category = if (isLive && platform == "twitch" && ogDesc?.contains(" | Streaming ") == true) {
            ogDesc.substringAfter(" | Streaming ").trim().removeSuffix(".")
        } else {
            null
        }
        val startedAt = if (isLive) {
            broadcast?.get("startDate")?.jsonPrimitive?.contentOrNull ?: metaMap["startDate"]
        } else {
            null
        }

        var viewers: Int? = null
        if (isLive && platform == "kick") {
            val stats = videoObj?.get("interactionStatistic")
            val statList = when (stats) {
                is JsonArray -> stats.mapNotNull { it as? JsonObject }
                is JsonObject -> listOf(stats)
                else -> emptyList()
            }
            val watchStat = statList.firstOrNull {
                (it["interactionType"] as? JsonObject)?.get("@type")?.jsonPrimitive?.contentOrNull == "WatchAction"
            }
            viewers = watchStat?.get("userInteractionCount")?.jsonPrimitive?.intOrNull
        }
        if (isLive && platform == "youtube") {
            viewers = parseYouTubeLiveViewers(html)
        }

        val linkedProfiles = (person?.get("sameAs") as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            .orEmpty()

        return LiveSourceStatus(
            platform = platform,
            source = LiveSource(platform = platform),
            isLive = isLive,
            name = rawName?.takeIf { it.isNotBlank() },
            avatar = avatar,
            thumbnail = thumbnail,
            title = streamTitle?.takeIf { it.isNotBlank() },
            category = category?.takeIf { it.isNotBlank() },
            viewers = viewers,
            startedAt = startedAt,
            linkedProfiles = linkedProfiles,
        )
    }

    internal fun parseYouTubeStreamsGrid(html: String): List<LiveBroadcastStream> {
        val rawJson = extractYouTubeInitialDataJson(html) ?: return emptyList()
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return emptyList()
        val tabs = root["contents"]?.jsonObject
            ?.get("twoColumnBrowseResultsRenderer")?.jsonObject
            ?.get("tabs")?.jsonArray ?: return emptyList()
        val selectedTab = tabs.firstOrNull {
            it.jsonObject["tabRenderer"]?.jsonObject?.get("selected")?.jsonPrimitive?.booleanOrNull == true
        }?.jsonObject?.get("tabRenderer")?.jsonObject ?: return emptyList()
        val contents = selectedTab["content"]?.jsonObject
            ?.get("richGridRenderer")?.jsonObject
            ?.get("contents")?.jsonArray ?: return emptyList()

        val result = linkedMapOf<String, LiveBroadcastStream>()
        for (item in contents) {
            val content = item.jsonObject["richItemRenderer"]?.jsonObject?.get("content")?.jsonObject ?: continue
            val lockup = content["lockupViewModel"] as? JsonObject
            val legacy = content["videoRenderer"] as? JsonObject

            val lockupImage = lockup?.get("contentImage")?.jsonObject?.get("thumbnailViewModel") as? JsonObject
            val lockupLive = lockupImage?.get("overlays")?.let { it as? JsonArray }?.any { overlay ->
                overlay.jsonObject["thumbnailBottomOverlayViewModel"]?.jsonObject
                    ?.get("badges")?.let { it as? JsonArray }?.any { badge ->
                        badge.jsonObject["thumbnailBadgeViewModel"]?.jsonObject
                            ?.get("badgeStyle")?.jsonPrimitive?.contentOrNull == "THUMBNAIL_OVERLAY_BADGE_STYLE_LIVE"
                    } == true
            } == true
            val legacyLive = legacy?.get("thumbnailOverlays")?.let { it as? JsonArray }?.any { overlay ->
                overlay.jsonObject["thumbnailOverlayTimeStatusRenderer"]?.jsonObject
                    ?.get("style")?.jsonPrimitive?.contentOrNull == "LIVE"
            } == true
            if (!lockupLive && !legacyLive) continue

            val videoId = lockup?.get("contentId")?.jsonPrimitive?.contentOrNull
                ?: legacy?.get("videoId")?.jsonPrimitive?.contentOrNull
                ?: continue
            if (!Regex("^[\\w-]{11}$").matches(videoId)) continue

            val title = lockup?.get("metadata")?.jsonObject
                ?.get("lockupMetadataViewModel")?.jsonObject
                ?.get("title")?.jsonObject
                ?.get("content")?.jsonPrimitive?.contentOrNull
                ?: legacy?.get("title")?.jsonObject?.get("runs")?.let { it as? JsonArray }
                    ?.joinToString("") { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty() }
                ?: continue
            if (title.isBlank()) continue

            val thumbSources = lockupImage?.get("image")?.jsonObject?.get("sources") as? JsonArray
                ?: legacy?.get("thumbnail")?.jsonObject?.get("thumbnails") as? JsonArray
            val thumbUrl = trustedImage(
                (thumbSources?.lastOrNull() as? JsonObject)?.get("url")?.jsonPrimitive?.contentOrNull,
                "youtube",
            ) ?: "https://i.ytimg.com/vi/$videoId/hqdefault_live.jpg"

            val viewers = extractWatchingCountFromJson(lockup ?: legacy)

            result[videoId] = LiveBroadcastStream(
                videoId = videoId,
                title = title,
                thumbnail = thumbUrl,
                viewers = viewers,
            )
        }
        return result.values.toList()
    }

    private fun extractWatchingCountFromJson(node: JsonObject?): Int? {
        if (node == null) return null
        val text = node.toString()
        val match = WATCHING_COUNT_REGEX.find(text) ?: return null
        val numPart = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        return when (match.groupValues[2].uppercase()) {
            "K" -> (numPart * 1_000).toInt()
            "M" -> (numPart * 1_000_000).toInt()
            else -> numPart.toInt()
        }
    }

    private fun extractYouTubeInitialDataJson(html: String): String? {
        val markerIdx = html.indexOf("var ytInitialData")
        if (markerIdx < 0) return null
        val braceStart = html.indexOf('{', markerIdx)
        if (braceStart < 0) return null
        val scriptEnd = html.indexOf("</script>", braceStart)
        if (scriptEnd < 0) return null
        var end = scriptEnd
        while (end > braceStart && html[end - 1].isWhitespace()) end--
        if (end > braceStart && html[end - 1] == ';') end--
        while (end > braceStart && html[end - 1].isWhitespace()) end--
        return if (end > braceStart && html[end - 1] == '}') html.substring(braceStart, end) else null
    }

    private fun extractLdJsonBlocks(html: String): List<String> {
        val out = mutableListOf<String>()
        var cursor = 0
        while (cursor < html.length) {
            val idx = html.indexOf("application/ld+json", cursor, ignoreCase = true)
            if (idx < 0) break
            val openEnd = html.indexOf('>', idx)
            if (openEnd < 0) break
            val closeStart = html.indexOf("</script>", openEnd + 1, ignoreCase = true)
            if (closeStart < 0) break
            if (closeStart - openEnd < 512_000) {
                out.add(html.substring(openEnd + 1, closeStart))
            }
            cursor = closeStart + 9
        }
        return out
    }

    private fun findYouTubeIsLiveNow(html: String): Boolean? {
        val idx = html.indexOf("\"liveBroadcastDetails\"")
        if (idx < 0) return null
        val window = html.substring(idx, (idx + 200).coerceAtMost(html.length))
        return when {
            window.contains("\"isLiveNow\":true") -> true
            window.contains("\"isLiveNow\":false") -> false
            else -> null
        }
    }

    private fun parseYouTubeLiveViewers(html: String): Int? {
        var cursor = 0
        while (cursor < html.length) {
            val idx = html.indexOf("\"videoViewCountRenderer\"", cursor)
            if (idx < 0) return null
            val slice = html.substring(idx, (idx + 6000).coerceAtMost(html.length))
            val isLiveIdx = slice.indexOf("\"isLive\":true")
            if (isLiveIdx > 0) {
                val runsStart = slice.indexOf("\"runs\":[")
                if (runsStart in 0 until isLiveIdx) {
                    val arrayStart = slice.indexOf('[', runsStart)
                    val arrayEnd = slice.indexOf(']', arrayStart)
                    if (arrayStart >= 0 && arrayEnd > arrayStart) {
                        val runs = runCatching {
                            json.parseToJsonElement(slice.substring(arrayStart, arrayEnd + 1)).jsonArray
                        }.getOrNull()
                        if (runs != null) {
                            val label = runs.joinToString("") {
                                it.jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            }.trim()
                            val countStr = Regex("""^([\d,]+)\s+watching now$""", RegexOption.IGNORE_CASE)
                                .find(label)?.groupValues?.getOrNull(1)
                            if (countStr != null) return countStr.replace(",", "").toIntOrNull()
                        }
                    }
                }
            }
            cursor = idx + 24
        }
        return null
    }

    private fun extractMetaTags(html: String): Map<String, String> {
        val headEnd = html.indexOf("</head>", ignoreCase = true)
        val scanLimit = if (headEnd > 0) headEnd else html.length.coerceAtMost(131_072)
        val result = linkedMapOf<String, String>()
        var pos = 0
        while (pos < scanLimit) {
            val tagStart = html.indexOf("<meta", pos, ignoreCase = true)
            if (tagStart < 0 || tagStart >= scanLimit) break
            val nextChar = html.getOrNull(tagStart + 5)
            if (nextChar != null && !nextChar.isWhitespace()) {
                pos = tagStart + 5
                continue
            }
            val tagEnd = html.indexOf('>', tagStart + 5)
            if (tagEnd < 0 || tagEnd > scanLimit + 2048) break
            val tag = html.substring(tagStart, tagEnd + 1)
            val attrs = parseTagAttributes(tag)
            val key = attrs["property"] ?: attrs["name"] ?: attrs["itemprop"]
            val content = attrs["content"]
            if (!key.isNullOrBlank() && content != null && key !in result) {
                result[key] = content
            }
            pos = tagEnd + 1
        }
        return result
    }

    private fun parseTagAttributes(tag: String): Map<String, String> {
        val attrs = linkedMapOf<String, String>()
        var i = 5
        val n = tag.length
        while (i < n) {
            while (i < n && (tag[i].isWhitespace() || tag[i] == '/' || tag[i] == '>')) i++
            if (i >= n) break
            val nameStart = i
            while (i < n && !tag[i].isWhitespace() && tag[i] != '=' && tag[i] != '>') i++
            val name = tag.substring(nameStart, i).lowercase()
            while (i < n && tag[i].isWhitespace()) i++
            if (i >= n || tag[i] != '=') continue
            i++
            while (i < n && tag[i].isWhitespace()) i++
            if (i >= n) break
            val quote = tag[i]
            val value = if (quote == '"' || quote == '\'') {
                i++
                val vStart = i
                val vEnd = tag.indexOf(quote, vStart)
                if (vEnd < 0) break
                i = vEnd + 1
                decodeEntities(tag.substring(vStart, vEnd))
            } else {
                val vStart = i
                while (i < n && !tag[i].isWhitespace() && tag[i] != '>') i++
                decodeEntities(tag.substring(vStart, i))
            }
            if (name.isNotEmpty()) attrs[name] = value
        }
        return attrs
    }

    private fun decodeEntities(raw: String): String =
        raw.replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")

    private fun collectJsonObjects(element: JsonElement, out: MutableList<JsonObject>) {
        when (element) {
            is JsonObject -> {
                out.add(element)
                element.values.forEach { collectJsonObjects(it, out) }
            }
            is JsonArray -> element.forEach { collectJsonObjects(it, out) }
            else -> Unit
        }
    }

    private fun hasLivePublication(pub: JsonElement?): Boolean = when (pub) {
        is JsonObject -> pub["isLiveBroadcast"]?.jsonPrimitive?.booleanOrNull == true
        is JsonArray -> pub.any { (it as? JsonObject)?.get("isLiveBroadcast")?.jsonPrimitive?.booleanOrNull == true }
        else -> false
    }

    private fun extractLastString(el: JsonElement?): String? = when (el) {
        is JsonPrimitive -> el.contentOrNull
        is JsonArray -> (el.lastOrNull() as? JsonPrimitive)?.contentOrNull
        else -> null
    }

    private fun isYouTubeAvatarHost(url: String?): Boolean {
        val raw = url?.trim()?.takeIf { it.startsWith("https://") } ?: return false
        val host = raw.removePrefix("https://").substringBefore('/').substringBefore('?').lowercase()
        return host in YOUTUBE_AVATAR_HOSTS
    }

    private fun trustedImage(value: String?, platform: String): String? {
        val raw = value?.trim()?.takeIf { it.startsWith("https://") } ?: return null
        val host = raw.removePrefix("https://").substringBefore('/').substringBefore('?').lowercase()
        val allowed = TRUSTED_IMAGE_HOSTS[platform] ?: return null
        return if (host in allowed) raw else null
    }

    companion object {
        private const val CACHE_TTL_MS = 90_000L
        private const val TWITCH_GQL_CLIENT_ID = "kimne78kx3ncx6brgo4mv6wki5h1ko"
        private const val DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"

        private val YOUTUBE_AVATAR_HOSTS = setOf(
            "yt3.googleusercontent.com",
            "yt3.ggpht.com",
            "lh3.googleusercontent.com",
        )
        private val TRUSTED_IMAGE_HOSTS = mapOf(
            "twitch" to setOf("static-cdn.jtvnw.net"),
            "kick" to setOf("files.kick.com", "static.kick.com", "images.kick.com", "web.kick.com", "kick.com"),
            "youtube" to setOf(
                "yt3.googleusercontent.com",
                "yt3.ggpht.com",
                "lh3.googleusercontent.com",
                "i.ytimg.com",
                "i1.ytimg.com",
                "i2.ytimg.com",
                "i3.ytimg.com",
                "i4.ytimg.com",
                "i9.ytimg.com",
            ),
        )
        private val WATCHING_COUNT_REGEX = Regex("""(\d+(?:[.,]\d+)?)\s*([KkMm])?\s+watching""")
        private val TITLE_SUFFIX_REGEX = Regex(
            """\s+(?:- (?:Live on )?Twitch|Live Stream - Watch Live on KICK|- YouTube)$""",
            RegexOption.IGNORE_CASE,
        )
    }
}
