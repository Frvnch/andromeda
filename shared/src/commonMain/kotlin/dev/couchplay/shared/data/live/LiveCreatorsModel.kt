package dev.couchplay.shared.data.live

import dev.couchplay.shared.model.LiveChannel
import dev.couchplay.shared.model.LiveDefaults
import dev.couchplay.shared.model.LiveLibrary
import dev.couchplay.shared.model.LiveSource
import kotlin.random.Random

/**
 * Shared LIVE channel model, URL/handle parser, cross-platform grouping, and
 * immutable [LiveLibrary] update helpers (matching desktop `live-creators/model.mjs`
 * and `library-sync.mjs` so Android TV and Desktop stay 100% cloud-compatible).
 */
object LiveCreatorsModel {
    val PLATFORMS: List<String> = listOf("twitch", "kick", "youtube")

    private val RESERVED_HANDLES = setOf(
        "directory", "downloads", "login", "p", "settings", "subscriptions", "turbo", "videos",
    )
    private val HANDLE_REGEX = Regex("^[a-z0-9_][a-z0-9_-]{0,49}$")
    private val YT_VIDEO_REGEX = Regex("^[\\w-]{11}$")
    private val YT_HANDLE_REGEX = Regex("^@[\\p{L}\\p{N}_.-]{1,100}$")
    private val YT_CHANNEL_ID_REGEX = Regex("^UC[\\w-]{22}$")
    private val YT_NAMED_REGEX = Regex("^[\\w.-]{1,100}$")

    fun platformDisplayName(platform: String): String = when (platform.lowercase()) {
        "twitch" -> "Twitch"
        "kick" -> "Kick"
        "youtube" -> "YouTube"
        else -> platform.replaceFirstChar { it.uppercase() }
    }

    fun emptyLibrary(updatedAtMs: Long = 0L): LiveLibrary = LiveLibrary(
        updatedAtMs = updatedAtMs,
        creators = emptyList(),
        hiddenChannels = emptyList(),
        hiddenFollows = emptyList(),
        sourceDefaults = emptyMap(),
        groupVideo = emptyMap(),
        autoGroup = true,
        sidebarVisible = false,
        blockMouse = true,
    )

    fun parseSource(input: String, expectedPlatform: String? = null): LiveSource? {
        val entered = input.trim()
        if (entered.isEmpty()) return null

        val expected = expectedPlatform?.lowercase()?.takeIf { it in PLATFORMS }
        if ((expected == "twitch" || expected == "kick") && !entered.contains('/') && !entered.contains('.')) {
            val handle = entered.removePrefix("@").lowercase()
            if (HANDLE_REGEX.matches(handle) && handle !in RESERVED_HANDLES) {
                return LiveSource(platform = expected, channel = handle)
            }
        }
        if (expected == "youtube" && YT_HANDLE_REGEX.matches(entered)) {
            return LiveSource(platform = "youtube", channel = entered)
        }
        if (expected == "youtube" && YT_VIDEO_REGEX.matches(entered) && !entered.contains('.')) {
            return LiveSource(platform = "youtube", video = entered)
        }

        val normalized = if (entered.contains("://")) entered else "https://$entered"
        val parsed = parseHttpUrl(normalized) ?: return null
        val host = parsed.host.removePrefix("www.").removePrefix("m.")
        val segments = parsed.pathSegments
        val first = segments.getOrNull(0).orEmpty()
        val second = segments.getOrNull(1).orEmpty()
        val third = segments.getOrNull(2).orEmpty()

        if (host == "twitch.tv" || host == "kick.com") {
            val handle = first.lowercase()
            if (!HANDLE_REGEX.matches(handle) || handle in RESERVED_HANDLES) return null
            val platform = if (host == "twitch.tv") "twitch" else "kick"
            if (expected != null && expected != platform) return null
            return LiveSource(platform = platform, channel = handle)
        }

        if (host != "youtube.com" && host != "youtu.be") return null
        if (expected != null && expected != "youtube") return null

        val videoId = when {
            host == "youtu.be" -> first
            first == "watch" -> parsed.queryParams["v"].orEmpty()
            first in listOf("live", "embed", "shorts") -> second
            else -> ""
        }
        if (YT_VIDEO_REGEX.matches(videoId)) {
            return LiveSource(platform = "youtube", video = videoId)
        }
        if (host != "youtube.com") return null
        if (first == "channel" && YT_CHANNEL_ID_REGEX.matches(second)) {
            return LiveSource(platform = "youtube", channel = "channel/$second", channelId = second)
        }
        if (YT_HANDLE_REGEX.matches(first)) {
            return LiveSource(platform = "youtube", channel = first)
        }
        if ((first == "c" || first == "user") && YT_NAMED_REGEX.matches(second) && (third.isEmpty() || third == "live")) {
            return LiveSource(platform = "youtube", channel = "$first/$second")
        }
        return null
    }

    fun sourceUrl(source: LiveSource): String = when (source.platform) {
        "twitch" -> "https://www.twitch.tv/${source.channel.orEmpty()}"
        "kick" -> "https://kick.com/${source.channel.orEmpty()}"
        "youtube" -> {
            val vid = source.video?.takeIf { YT_VIDEO_REGEX.matches(it) }
            if (vid != null) {
                "https://www.youtube.com/watch?v=$vid"
            } else {
                val ch = source.channel.orEmpty().trimStart('/')
                "https://www.youtube.com/$ch/live"
            }
        }
        else -> ""
    }

    fun sourceStreamsPageUrl(source: LiveSource): String? {
        if (source.platform != "youtube") return null
        val ch = source.channel?.takeIf { it.isNotBlank() } ?: return null
        return "https://www.youtube.com/${ch.trimStart('/')}/streams"
    }

    fun availablePlatforms(channel: LiveChannel): List<String> =
        PLATFORMS.filter { channel.sources.containsKey(it) }

    fun normalizedHandle(source: LiveSource): String? {
        val raw = source.channel?.trim()?.lowercase()?.removePrefix("@") ?: return null
        val cleaned = raw.removePrefix("c/").removePrefix("user/")
        if (cleaned.startsWith("channel/")) return null
        return cleaned.takeIf { it.isNotBlank() }
    }

    /**
     * Canonical URL key used for `hiddenChannels` (matches desktop `visibilityKey` in `app.mjs`
     * by stripping volatile YouTube video IDs whenever a stable channel identifier is known).
     */
    fun visibilityKey(source: LiveSource): String =
        sourceUrl(if (!source.channel.isNullOrBlank()) source.copy(video = null) else source)

    fun isChannelHidden(channel: LiveChannel, hiddenUrls: Set<String>): Boolean {
        if (hiddenUrls.isEmpty()) return false
        val normalizedHidden = hiddenUrls.mapTo(HashSet(hiddenUrls.size)) { it.trim().lowercase() }
        return channel.sources.values.any { src ->
            val keyUrl = visibilityKey(src).trim().lowercase()
            val rawUrl = sourceUrl(src).trim().lowercase()
            (keyUrl.isNotEmpty() && keyUrl in normalizedHidden) ||
                (rawUrl.isNotEmpty() && rawUrl in normalizedHidden)
        }
    }

    fun isChannelHidden(
        channel: LiveChannel,
        library: LiveLibrary,
        resolvedName: String? = null,
    ): Boolean {
        if (isChannelHidden(channel, library.hiddenChannels.toSet())) return true
        val hiddenIds = HashSet<String>()
        val hiddenPlatformNames = HashSet<Pair<String, String>>()

        fun addHiddenSource(plat: String, src: LiveSource, extraName: String? = null) {
            val cid = src.channelId?.takeIf { it.isNotBlank() }
                ?: src.channel?.removePrefix("channel/")?.takeIf { it.startsWith("UC") && it.length >= 20 }
            if (cid != null) hiddenIds += "$plat:${cid.lowercase()}"
            val handle = src.channel?.takeUnless { it.startsWith("channel/") }
                ?.lowercase()?.removePrefix("@")?.filter { it.isLetterOrDigit() }.orEmpty()
            if (handle.isNotEmpty()) hiddenPlatformNames += (plat to handle)
            val nm = extraName.orEmpty().lowercase().removePrefix("@").filter { it.isLetterOrDigit() }
            if (nm.isNotEmpty()) hiddenPlatformNames += (plat to nm)
        }

        // Parse handles/channelIds directly from hiddenChannels URLs (e.g. https://www.youtube.com/@IGN/live)
        for (rawUrl in library.hiddenChannels) {
            val parsed = parseSource(rawUrl) ?: continue
            addHiddenSource(parsed.platform, parsed)
        }
        for (hf in library.hiddenFollows) {
            for ((plat, src) in hf.sources) {
                addHiddenSource(plat, src, extraName = hf.name)
            }
        }
        if (hiddenIds.isEmpty() && hiddenPlatformNames.isEmpty()) return false

        val chNameKey = channel.name.lowercase().removePrefix("@").filter { it.isLetterOrDigit() }
        val resolvedKey = resolvedName.orEmpty().lowercase().removePrefix("@").filter { it.isLetterOrDigit() }

        return channel.sources.any { (plat, src) ->
            val cid = src.channelId?.takeIf { it.isNotBlank() }
                ?: src.channel?.removePrefix("channel/")?.takeIf { it.startsWith("UC") && it.length >= 20 }
            val handle = src.channel?.takeUnless { it.startsWith("channel/") }
                ?.lowercase()?.removePrefix("@")?.filter { it.isLetterOrDigit() }.orEmpty()
            (cid != null && "$plat:${cid.lowercase()}" in hiddenIds) ||
                (chNameKey.isNotEmpty() && (plat to chNameKey) in hiddenPlatformNames) ||
                (resolvedKey.isNotEmpty() && (plat to resolvedKey) in hiddenPlatformNames) ||
                (handle.isNotEmpty() && (plat to handle) in hiddenPlatformNames)
        }
    }

    /**
     * Returns visible channels after filtering hidden channels and applying auto-grouping
     * for single-source channels that share an identical handle across platforms.
     */
    fun effectiveChannels(
        library: LiveLibrary,
        includeHidden: Boolean = false,
        resolvedNames: Map<String, String> = emptyMap(),
    ): List<LiveChannel> {
        val base = if (includeHidden) {
            library.creators
        } else {
            library.creators.filterNot { isChannelHidden(it, library, resolvedNames[it.id]) }
        }
        if (!library.autoGroup) return base

        val grouped = mutableListOf<LiveChannel>()
        val byHandle = linkedMapOf<String, Int>()
        for (item in base) {
            if (item.separate || item.sources.size > 1) {
                grouped.add(item)
                continue
            }
            val single = item.sources.values.firstOrNull()
            val handle = single?.let(::normalizedHandle)
            val existingIdx = if (handle != null) byHandle[handle] else null
            if (existingIdx != null && single != null) {
                val existing = grouped[existingIdx]
                if (!existing.sources.containsKey(single.platform)) {
                    val mergedSources = LinkedHashMap(existing.sources).apply {
                        put(single.platform, single)
                    }
                    val originals = buildList {
                        if (existing.originals.isNotEmpty()) addAll(existing.originals) else add(existing)
                        add(item)
                    }
                    val syntheticId = mergedSources.entries
                        .sortedBy { it.key }
                        .joinToString("|") { (p, s) -> "$p:${s.channel ?: s.video.orEmpty()}" }
                    grouped[existingIdx] = existing.copy(
                        id = syntheticId,
                        sources = mergedSources,
                        originals = originals,
                    )
                    continue
                }
            }
            val idx = grouped.size
            grouped.add(item)
            if (handle != null && handle !in byHandle) {
                byHandle[handle] = idx
            }
        }
        return grouped
    }

    fun resolveDefaultVideoPlatform(
        channel: LiveChannel,
        library: LiveLibrary,
        livePlatforms: Set<String> = emptySet(),
    ): String {
        val available = availablePlatforms(channel)
        if (available.isEmpty()) return channel.preferred.ifBlank { "twitch" }

        val explicit = library.sourceDefaults[channel.id]?.video?.takeIf { it in available }
            ?: library.groupVideo[channel.id]?.takeIf { it in available }
            ?: channel.videoChoice?.takeIf { it in available }
            ?: channel.preferred.takeIf { it in available }

        if (explicit != null && (livePlatforms.isEmpty() || explicit in livePlatforms)) {
            return explicit
        }
        val firstLive = available.firstOrNull { it in livePlatforms }
        return firstLive ?: explicit ?: available.first()
    }

    fun resolveDefaultChatPlatform(
        channel: LiveChannel,
        library: LiveLibrary,
        watchingPlatform: String,
    ): String {
        val available = availablePlatforms(channel)
        val savedChat = library.sourceDefaults[channel.id]?.chat?.takeIf { it in available }
        if (savedChat != null) return savedChat
        return if (channel.sources.containsKey("twitch")) "twitch" else watchingPlatform
    }

    fun addOrMergeChannel(
        library: LiveLibrary,
        name: String,
        sources: Map<String, LiveSource>,
        nowMs: Long,
    ): LiveLibrary {
        val cleanSources = LinkedHashMap<String, LiveSource>()
        for (p in PLATFORMS) {
            sources[p]?.let { cleanSources[p] = it }
        }
        if (cleanSources.isEmpty()) return library

        val preferred = cleanSources.keys.first()
        val displayName = name.trim().ifBlank {
            val first = cleanSources.values.first()
            first.channel?.removePrefix("@") ?: first.video ?: platformDisplayName(preferred)
        }.take(160)

        val newUrls = cleanSources.values.map(::sourceUrl).toSet()
        val updatedCreators = library.creators.toMutableList()
        val existingIdx = updatedCreators.indexOfFirst { existing ->
            existing.sources.values.any { sourceUrl(it) in newUrls }
        }
        if (existingIdx >= 0) {
            val existing = updatedCreators[existingIdx]
            val merged = LinkedHashMap(existing.sources).apply { putAll(cleanSources) }
            updatedCreators[existingIdx] = existing.copy(
                name = if (name.isNotBlank()) displayName else existing.name,
                sources = merged,
            )
        } else {
            updatedCreators.add(
                LiveChannel(
                    id = randomUuid(),
                    name = displayName,
                    sources = cleanSources,
                    preferred = preferred,
                    autoName = name.isBlank(),
                    separate = false,
                ),
            )
        }
        val nextHidden = library.hiddenChannels.filterNot { it in newUrls }
        return library.copy(
            updatedAtMs = maxOf(nowMs, library.updatedAtMs + 1L),
            creators = updatedCreators,
            hiddenChannels = nextHidden,
        )
    }

    fun removeChannel(library: LiveLibrary, channel: LiveChannel, nowMs: Long): LiveLibrary {
        val removeIds = buildSet {
            add(channel.id)
            channel.originals.forEach { add(it.id) }
        }
        // Synthetic groups refer to their saved members by id. A matching
        // URL alone must never delete another saved row or a provider follow.
        val removed = library.creators.filter { it.id in removeIds }
        if (removed.isEmpty()) return library
        val remaining = library.creators.filterNot { it.id in removeIds }
        val cleared = removed.flatMap { it.sources.values }.map(::visibilityKey).toMutableSet()
        (remaining + library.hiddenFollows).forEach { row ->
            row.sources.values.forEach { cleared.remove(visibilityKey(it)) }
        }
        return library.copy(
            updatedAtMs = maxOf(nowMs, library.updatedAtMs + 1L),
            creators = remaining,
            hiddenChannels = library.hiddenChannels.filterNot { it in cleared },
            sourceDefaults = library.sourceDefaults - removeIds,
            groupVideo = library.groupVideo - removeIds,
        )
    }

    fun setChannelHidden(library: LiveLibrary, channel: LiveChannel, hidden: Boolean, nowMs: Long): LiveLibrary {
        val urls = channel.sources.values.map(::visibilityKey).filter { it.isNotBlank() }
        if (urls.isEmpty()) return library
        val lowerUrls = urls.mapTo(HashSet()) { it.lowercase() }
        val nextHidden = if (hidden) {
            (library.hiddenChannels.filterNot { it.lowercase() in lowerUrls } + urls).distinct()
        } else {
            library.hiddenChannels.filterNot { it.lowercase() in lowerUrls }
        }
        // Keep hidden auto-detected feed channels restorable across devices (matches desktop app.mjs)
        val isFeed = channel.id.startsWith("feed-")
        val nextHiddenFollows = when {
            hidden && isFeed -> {
                val cleanFeed = channel.copy(
                    sources = channel.sources.mapValues { (_, s) ->
                        if (!s.channel.isNullOrBlank()) s.copy(video = null) else s
                    },
                )
                (library.hiddenFollows.filterNot { it.id == cleanFeed.id } + cleanFeed)
            }
            !hidden -> library.hiddenFollows.filterNot { hf ->
                hf.id == channel.id || hf.sources.values.any { visibilityKey(it).lowercase() in lowerUrls }
            }
            else -> library.hiddenFollows
        }
        return library.copy(
            updatedAtMs = maxOf(nowMs, library.updatedAtMs + 1L),
            hiddenChannels = nextHidden,
            hiddenFollows = nextHiddenFollows,
        )
    }

    fun unhideUrl(library: LiveLibrary, url: String, nowMs: Long): LiveLibrary {
        if (url !in library.hiddenChannels) return library
        return library.copy(
            updatedAtMs = maxOf(nowMs, library.updatedAtMs + 1L),
            hiddenChannels = library.hiddenChannels.filterNot { it == url },
        )
    }

    fun setSourceDefaults(
        library: LiveLibrary,
        channelId: String,
        videoPlatform: String,
        chatPlatform: String,
        nowMs: Long,
    ): LiveLibrary {
        val nextDefaults = LinkedHashMap(library.sourceDefaults).apply {
            put(channelId, LiveDefaults(video = videoPlatform, chat = chatPlatform))
        }
        val nextGroupVideo = LinkedHashMap(library.groupVideo).apply {
            if (videoPlatform in PLATFORMS) put(channelId, videoPlatform) else remove(channelId)
        }
        return library.copy(
            updatedAtMs = maxOf(nowMs, library.updatedAtMs + 1L),
            sourceDefaults = nextDefaults,
            groupVideo = nextGroupVideo,
        )
    }

    fun separateGroup(library: LiveLibrary, channel: LiveChannel, nowMs: Long): LiveLibrary {
        if (channel.sources.size <= 1) return library
        val nextCreators = library.creators.toMutableList()
        if (channel.originals.isNotEmpty()) {
            val origIds = channel.originals.map { it.id }.toSet()
            var replaced = false
            for (i in nextCreators.indices) {
                if (nextCreators[i].id in origIds) {
                    nextCreators[i] = nextCreators[i].copy(separate = true)
                    replaced = true
                }
            }
            if (!replaced) {
                nextCreators.removeAll { it.id == channel.id }
                nextCreators.addAll(channel.originals.map { it.copy(separate = true) })
            }
        } else {
            val idx = nextCreators.indexOfFirst { it.id == channel.id }
            if (idx >= 0) {
                nextCreators.removeAt(idx)
                channel.sources.forEach { (platform, src) ->
                    nextCreators.add(
                        LiveChannel(
                            id = randomUuid(),
                            name = channel.name,
                            sources = mapOf(platform to src),
                            preferred = platform,
                            autoName = channel.autoName,
                            separate = true,
                        ),
                    )
                }
            }
        }
        return library.copy(
            updatedAtMs = maxOf(nowMs, library.updatedAtMs + 1L),
            creators = nextCreators,
        )
    }

    fun formatViewerCount(viewers: Int?): String {
        if (viewers == null || viewers < 0) return ""
        return when {
            viewers >= 1_000_000 -> "${(viewers / 100_000) / 10.0}M"
            viewers >= 10_000 -> "${viewers / 1000}K"
            viewers >= 1_000 -> "${(viewers / 100) / 10.0}K"
            else -> viewers.toString()
        }
    }

    private fun randomUuid(): String {
        val bytes = Random.nextBytes(16)
        bytes[6] = ((bytes[6].toInt() and 0x0f) or 0x40).toByte()
        bytes[8] = ((bytes[8].toInt() and 0x3f) or 0x80).toByte()
        val hex = bytes.joinToString("") { b ->
            val v = b.toInt() and 0xff
            v.toString(16).padStart(2, '0')
        }
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20, 32)}"
    }

    private data class SimpleHttpUrl(
        val host: String,
        val pathSegments: List<String>,
        val queryParams: Map<String, String>,
    )

    private fun parseHttpUrl(raw: String): SimpleHttpUrl? {
        val schemeIdx = raw.indexOf("://")
        if (schemeIdx <= 0) return null
        val scheme = raw.substring(0, schemeIdx).lowercase()
        if (scheme != "https" && scheme != "http") return null
        val afterScheme = raw.substring(schemeIdx + 3)
        val authorityEnd = afterScheme.indexOfAny(charArrayOf('/', '?', '#')).let { if (it < 0) afterScheme.length else it }
        val authority = afterScheme.substring(0, authorityEnd)
        if (authority.isEmpty() || '@' in authority || ':' in authority) return null

        val rest = afterScheme.substring(authorityEnd)
        val hashIdx = rest.indexOf('#')
        val withoutHash = if (hashIdx >= 0) rest.substring(0, hashIdx) else rest
        val qIdx = withoutHash.indexOf('?')
        val pathPart = if (qIdx >= 0) withoutHash.substring(0, qIdx) else withoutHash
        val queryPart = if (qIdx >= 0) withoutHash.substring(qIdx + 1) else ""

        val segments = pathPart.split('/').filter { it.isNotEmpty() }.map(::percentDecode)
        val params = linkedMapOf<String, String>()
        if (queryPart.isNotEmpty()) {
            queryPart.split('&').forEach { pair ->
                val eq = pair.indexOf('=')
                if (eq > 0) {
                    val k = percentDecode(pair.substring(0, eq))
                    val v = percentDecode(pair.substring(eq + 1))
                    params[k] = v
                }
            }
        }
        return SimpleHttpUrl(host = authority.lowercase(), pathSegments = segments, queryParams = params)
    }

    private fun percentDecode(input: String): String {
        if ('%' !in input && '+' !in input) return input
        val bytes = ArrayList<Byte>(input.length)
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (c == '%' && i + 2 < input.length) {
                val hex = input.substring(i + 1, i + 3).toIntOrNull(16)
                if (hex != null) {
                    bytes.add(hex.toByte())
                    i += 3
                    continue
                }
            }
            if (c == '+') {
                bytes.add(' '.code.toByte())
            } else {
                for (b in c.toString().encodeToByteArray()) bytes.add(b)
            }
            i++
        }
        return bytes.toByteArray().decodeToString()
    }
}
