package dev.couchplay.shared.data.sources

import dev.couchplay.shared.data.cloud.IpRelayClient
import dev.couchplay.shared.data.cloud.IpRelayConfig
import dev.couchplay.shared.data.storage.LocalProfileStore
import dev.couchplay.shared.model.CatalogRow
import dev.couchplay.shared.model.Episode
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.Season
import dev.couchplay.shared.model.SourceCapability
import dev.couchplay.shared.model.SourceType
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.SubtitleTrackOption
import dev.couchplay.shared.platform.createPlatformHttpClient
import dev.couchplay.shared.platform.formatOneDecimal
import dev.couchplay.shared.platform.urlEncode
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * First-class TorBox Cloud Library & Debrid Streaming provider.
 * Uses TorBox REST API v1 (`https://api.torbox.app/v1/api`):
 * - Auth check: `GET /user/me` (Bearer token)
 * - Cloud library: `GET /torrents/mylist`, `/usenet/mylist`, `/webdl/mylist` (Bearer token)
 * - CDN stream links: `GET /{kind}/requestdl?token=<apiKey>&...` (query parameter `token=`)
 */
class TorBoxProvider(
    override val id: String,
    override val name: String,
    private val apiKey: String,
    private val http: HttpClient = createPlatformHttpClient(),
    private val relayConfig: IpRelayConfig? = null,
) : MediaSourceProvider {

    override val type: SourceType = SourceType.TORBOX
    override val capabilities: Set<SourceCapability> = setOf(
        SourceCapability.STREAMS,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val tmdb = StremioAddonProvider(
        id = "${id}_tmdb_enrich",
        name = "TMDB",
        rawBaseUrl = LocalProfileStore.BUILTIN_TMDB_URL,
        http = http,
    )

    enum class CloudKind(val apiSegment: String, val idParam: String, val label: String) {
        TORRENT("torrents", "torrent_id", "Torrent"),
        USENET("usenet", "usenet_id", "Usenet"),
        WEBDL("webdl", "web_id", "WebDL"),
    }

    data class UserInfo(
        val success: Boolean,
        val email: String = "",
        val planName: String = "",
        val isSubscribed: Boolean = false,
        val error: String = "",
        val rejectedByServer: Boolean = false,
    )

    data class ParsedFilename(
        val cleanTitle: String,
        val year: Int? = null,
        val season: Int = 0,
        val episode: Int = 0,
        val qualityTag: String = "",
        val codecTag: String = "",
    )

    data class CloudFileEntry(
        val kind: CloudKind,
        val containerId: Long,
        val containerName: String,
        val fileId: Long,
        val shortName: String,
        val sizeBytes: Long,
        val parsed: ParsedFilename,
    )

    private var cachedEntries: List<CloudFileEntry>? = null

    // Home & catalog carousels come from TMDB/Discovery; TorBox provides instant streaming via getStreams().
    override suspend fun getCatalogRows(): List<CatalogRow> = emptyList()

    override suspend fun getCatalogPage(
        catalogId: String,
        mediaType: MediaType,
        genre: String?,
        skip: Int,
    ): List<MediaItem> = emptyList()

    override suspend fun search(query: String, mediaType: MediaType?): List<MediaItem> = emptyList()

    override suspend fun getDetail(item: MediaItem): MediaDetail? = withContext(Dispatchers.Default) {
        if (item.sourceId != id || apiKey.isBlank()) return@withContext null
        val entries = fetchCloudEntries()
        val normTarget = normalizeTitle(item.title)
        val matching = entries.filter { normalizeTitle(it.parsed.cleanTitle) == normTarget }
        val enrichedItem = enrichItemViaCinemeta(item)

        if (enrichedItem.type == MediaType.SERIES) {
            val seasonsMap = LinkedHashMap<Int, MutableList<Episode>>()
            for (e in matching) {
                val sNum = if (e.parsed.season > 0) e.parsed.season else 1
                val epNum = if (e.parsed.episode > 0) e.parsed.episode else 1
                val list = seasonsMap.getOrPut(sNum) { ArrayList() }
                if (list.none { it.episode == epNum }) {
                    list.add(
                        Episode(
                            id = "${item.id}:$sNum:$epNum",
                            season = sNum,
                            episode = epNum,
                            title = e.shortName.substringBeforeLast('.'),
                            overview = "${e.parsed.qualityTag} ${e.parsed.codecTag} · ${formatSizeBytes(e.sizeBytes)}".trim(),
                            thumbnailUrl = enrichedItem.backdropUrl ?: enrichedItem.posterUrl,
                        ),
                    )
                }
            }
            val seasons = seasonsMap.entries.sortedBy { it.key }.map { (sNum, eps) ->
                Season(sNum, "Season $sNum", eps.sortedBy { it.episode })
            }
            MediaDetail(item = enrichedItem, seasons = seasons)
        } else {
            MediaDetail(item = enrichedItem)
        }
    }

    override suspend fun getStreams(item: MediaItem, season: Int, episode: Int): List<StreamSource> =
        withContext(Dispatchers.Default) {
            val cleanKey = apiKey.trim()
            if (cleanKey.isBlank()) return@withContext emptyList()
            val hasImdb = !item.imdbId.isNullOrBlank() || item.id.startsWith("tt")

            val (cloudStreams, torrentioStreams, cometStreams) = coroutineScope {
                val cloudDef = async { runCatching { fetchPersonalCloudStreams(item, season, episode) }.getOrDefault(emptyList()) }
                val torrentioDef = async {
                    if (!hasImdb) {
                        emptyList()
                    } else {
                        runCatching {
                            StremioAddonProvider(
                                id = "${id}_torrentio",
                                name = "$name · Torrentio",
                                rawBaseUrl = buildTorrentioTorBoxUrl(cleanKey, cachedOnly = true),
                                http = http,
                                skipManifestCheck = true,
                                relayConfig = relayConfig,
                            ).getStreams(item, season, episode)
                                .map { it.copy(isTorBox = true) }
                                .filterNot { isErrorPlaceholderStream(it) || isUncachedOrDownloadingTorBoxStream(it) }
                        }.getOrDefault(emptyList())
                    }
                }
                val cometDef = async {
                    if (!hasImdb) {
                        emptyList()
                    } else {
                        runCatching {
                            StremioAddonProvider(
                                id = "${id}_comet",
                                name = "$name · Comet",
                                rawBaseUrl = buildCometTorBoxUrl(cleanKey, cachedOnly = true),
                                http = http,
                                skipManifestCheck = true,
                                relayConfig = relayConfig,
                            ).getStreams(item, season, episode)
                                .map { it.copy(isTorBox = true) }
                                .filterNot { isErrorPlaceholderStream(it) || isUncachedOrDownloadingTorBoxStream(it) }
                        }.getOrDefault(emptyList())
                    }
                }
                Triple(cloudDef.await(), torrentioDef.await(), cometDef.await())
            }

            val addonStreams = (cometStreams + torrentioStreams).distinctBy { it.url }
            val addonHashes = addonStreams.mapNotNull { extractTorrentHash(it) }
            val cachedHashes = if (addonHashes.isNotEmpty()) {
                checkHashesCached(cleanKey, addonHashes, http, relayConfig = relayConfig)
            } else {
                null
            }
            val verifiedAddonStreams = if (cachedHashes != null) {
                addonStreams.filter { s ->
                    val h = extractTorrentHash(s)
                    h == null || h in cachedHashes
                }
            } else {
                addonStreams
            }

            var combined = (cloudStreams + verifiedAddonStreams).distinctBy { it.url }

            // Rare niche title fallback: if cached-only endpoints returned nothing plausible, query broader TorBox list
            // ONLY keeping non-error, non-downloading entries (and confirmed cached when hash check succeeds).
            val plausibleInitial = StreamMetadataParser.filterPlausibleStreams(combined, item)
            if (plausibleInitial.none { it.isDirectPlayable } && hasImdb) {
                val rawFallback = runCatching {
                    StremioAddonProvider(
                        id = "${id}_torrentio_all",
                        name = "$name · Torrentio",
                        rawBaseUrl = buildTorrentioTorBoxUrl(cleanKey, cachedOnly = false),
                        http = http,
                        skipManifestCheck = true,
                        relayConfig = relayConfig,
                    ).getStreams(item, season, episode)
                        .map { it.copy(isTorBox = true) }
                        .filterNot { isErrorPlaceholderStream(it) || isUncachedOrDownloadingTorBoxStream(it) }
                }.getOrDefault(emptyList())
                val fallbackHashes = rawFallback.mapNotNull { extractTorrentHash(it) }
                val fallbackCached = if (fallbackHashes.isNotEmpty()) {
                    checkHashesCached(cleanKey, fallbackHashes, http, relayConfig = relayConfig)
                } else {
                    null
                }
                val verifiedFallback = if (fallbackCached != null) {
                    rawFallback.filter { s ->
                        val h = extractTorrentHash(s)
                        h != null && h in fallbackCached
                    }
                } else {
                    rawFallback
                }
                combined = (combined + verifiedFallback).distinctBy { it.url }
            }

            val enriched = rankStreams(combined).mapIndexed { idx, s ->
                StreamMetadataParser.enrichStream(s, idx, mediaTitle = item.title).copy(isTorBox = true)
            }
            val plausible = StreamMetadataParser.filterPlausibleStreams(enriched, item)
            val reconciled = StreamMetadataParser.reconcileStealthCamStreams(plausible, item)
            StreamMetadataParser.assignSpaceServerNames(StreamMetadataParser.filterCamRipStreams(reconciled))
        }

    private suspend fun fetchPersonalCloudStreams(
        item: MediaItem,
        season: Int,
        episode: Int,
    ): List<StreamSource> {
        val entries = fetchCloudEntries()
        val candidates = entries.filter { entry ->
            matchesPersonalCloudEntry(
                targetTitle = item.title,
                targetYear = item.year,
                mediaType = item.type,
                entryCleanTitle = entry.parsed.cleanTitle,
                entryYear = entry.parsed.year,
                entrySeason = entry.parsed.season,
                entryEpisode = entry.parsed.episode,
                season = season,
                episode = episode,
            )
        }

        val out = ArrayList<StreamSource>()
        for (entry in candidates.take(6)) {
            val dlUrl = requestDownloadUrl(entry.kind, entry.containerId, entry.fileId) ?: continue
            val sizeStr = formatSizeBytes(entry.sizeBytes)
            val descParts = listOfNotNull(
                "Cloud Cached",
                entry.kind.label,
                entry.parsed.qualityTag.takeIf { it.isNotBlank() },
                entry.parsed.codecTag.takeIf { it.isNotBlank() },
                sizeStr.takeIf { it.isNotBlank() },
            )
            out.add(
                StreamSource(
                    id = "${id}_${entry.kind.apiSegment}_${entry.containerId}_${entry.fileId}",
                    providerId = id,
                    providerName = "$name · Cloud",
                    title = "⚡ Cloud · ${entry.shortName}",
                    description = descParts.joinToString(" · "),
                    url = dlUrl,
                    qualityTag = entry.parsed.qualityTag,
                    sizeTag = sizeStr,
                    codecTag = entry.parsed.codecTag,
                    isHls = false,
                    isDirectPlayable = true,
                    isCached = true,
                    isTorBox = true,
                    isCamRip = StreamMetadataParser.isCamRipText("${entry.containerName}\n${entry.shortName}"),
                    isTrailerOrClip = StreamMetadataParser.isTrailerOrClipText("${entry.containerName}\n${entry.shortName}", item.title),
                    hasExplicitCleanSource = StreamMetadataParser.hasExplicitCleanReleaseSource("${entry.containerName}\n${entry.shortName}"),
                    hasTrustedDigitalSource = StreamMetadataParser.hasTrustedDigitalReleaseSource("${entry.containerName}\n${entry.shortName}"),
                    torboxCloudKind = entry.kind.apiSegment,
                    torboxContainerId = entry.containerId,
                    torboxFileId = entry.fileId,
                ),
            )
        }
        return out
    }

    override suspend fun getSubtitles(
        item: MediaItem,
        season: Int,
        episode: Int,
    ): List<SubtitleTrackOption> = emptyList()

    private suspend fun fetchCloudEntries(forceRefresh: Boolean = false): List<CloudFileEntry> {
        if (!forceRefresh) cachedEntries?.let { return it }
        val all = ArrayList<CloudFileEntry>()
        for (kind in CloudKind.entries) {
            val body = authedGet("$API_BASE/${kind.apiSegment}/mylist?bypass_cache=true") ?: continue
            all.addAll(parseMyListJson(body, kind))
        }
        cachedEntries = all
        return all
    }

    internal fun parseMyListJson(body: String, kind: CloudKind): List<CloudFileEntry> {
        return try {
            val root = json.parseToJsonElement(body).jsonObject
            if (root["success"]?.jsonPrimitive?.booleanOrNull == false) return emptyList()
            val dataArr = root["data"]?.jsonArray ?: return emptyList()
            val out = ArrayList<CloudFileEntry>()
            for (el in dataArr) {
                val obj = el.jsonObject
                val containerId = obj["id"]?.jsonPrimitive?.longOrNull ?: continue
                val finished = obj["download_finished"]?.jsonPrimitive?.booleanOrNull
                val cached = obj["cached"]?.jsonPrimitive?.booleanOrNull
                val state = obj["download_state"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                val isBadState = state.contains("download") ||
                    state.contains("queued") ||
                    state.contains("meta") ||
                    state.contains("stalled") ||
                    state.contains("checking") ||
                    state.contains("allocat") ||
                    state.contains("error")
                if (isBadState || (finished == false && cached != true && state != "cached" && state != "completed")) {
                    continue
                }
                val containerName = obj["name"]?.jsonPrimitive?.contentOrNull ?: ""
                val files = obj["files"]?.jsonArray ?: continue
                for (fEl in files) {
                    val f = fEl.jsonObject
                    val fileId = f["id"]?.jsonPrimitive?.longOrNull ?: continue
                    val shortName = (f["short_name"]?.jsonPrimitive?.contentOrNull
                        ?: f["name"]?.jsonPrimitive?.contentOrNull
                        ?: "").trim()
                    if (!isPlayableVideoFilename(shortName)) continue
                    val sizeBytes = f["size"]?.jsonPrimitive?.longOrNull ?: 0L
                    if (sizeBytes in 1L until MIN_VIDEO_BYTES) continue
                    val parsed = parseMediaFilename(shortName.ifBlank { containerName })
                    if (parsed.cleanTitle.isBlank()) continue
                    out.add(
                        CloudFileEntry(
                            kind = kind,
                            containerId = containerId,
                            containerName = containerName,
                            fileId = fileId,
                            shortName = shortName,
                            sizeBytes = sizeBytes,
                            parsed = parsed,
                        ),
                    )
                }
            }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private suspend fun buildLibraryItems(
        entries: List<CloudFileEntry>,
        enrichWithCinemeta: Boolean,
    ): List<MediaItem> {
        val grouped = LinkedHashMap<String, MutableList<CloudFileEntry>>()
        for (e in entries) {
            val key = normalizeTitle(e.parsed.cleanTitle)
            if (key.isNotBlank()) grouped.getOrPut(key) { ArrayList() }.add(e)
        }
        val items = ArrayList<MediaItem>()
        for ((key, group) in grouped) {
            val rep = group.first()
            val isSeries = group.any { it.parsed.season > 0 && it.parsed.episode > 0 }
            val baseItem = MediaItem(
                id = "tb_$key",
                sourceId = id,
                type = if (isSeries) MediaType.SERIES else MediaType.MOVIE,
                title = rep.parsed.cleanTitle,
                year = rep.parsed.year,
                overview = "Stored in $name cloud (${group.size} file${if (group.size > 1) "s" else ""}).",
            )
            items.add(if (enrichWithCinemeta && items.size < 16) enrichItemViaCinemeta(baseItem) else baseItem)
        }
        return items
    }

    private suspend fun enrichItemViaCinemeta(item: MediaItem): MediaItem {
        val cacheKey = "${item.type}:${normalizeTitle(item.title)}"
        enrichmentCache[cacheKey]?.let { cached ->
            return item.copy(
                rating = cached.rating ?: item.rating,
                posterUrl = cached.posterUrl ?: item.posterUrl,
                backdropUrl = cached.backdropUrl ?: item.backdropUrl,
                logoUrl = cached.logoUrl ?: item.logoUrl,
                overview = cached.overview.ifBlank { item.overview },
                genres = cached.genres.ifEmpty { item.genres },
                imdbId = cached.imdbId ?: item.imdbId,
                tmdbId = cached.tmdbId ?: item.tmdbId,
                runtimeMinutes = cached.runtimeMinutes ?: item.runtimeMinutes,
                year = item.year ?: cached.year,
            )
        }
        val hits = runCatching { tmdb.search(item.title, item.type) }.getOrDefault(emptyList())
        val match = hits.firstOrNull { normalizeTitle(it.title) == normalizeTitle(item.title) } ?: hits.firstOrNull()
        if (match != null) {
            val detailed = runCatching { tmdb.getDetail(match)?.item }.getOrNull() ?: match
            enrichmentCache[cacheKey] = detailed
            return item.copy(
                rating = detailed.rating ?: item.rating,
                posterUrl = detailed.posterUrl ?: item.posterUrl,
                backdropUrl = detailed.backdropUrl ?: item.backdropUrl,
                logoUrl = detailed.logoUrl ?: item.logoUrl,
                overview = detailed.overview.ifBlank { item.overview },
                genres = detailed.genres.ifEmpty { item.genres },
                imdbId = detailed.imdbId ?: item.imdbId,
                tmdbId = detailed.tmdbId ?: item.tmdbId,
                runtimeMinutes = detailed.runtimeMinutes ?: item.runtimeMinutes,
                year = item.year ?: detailed.year,
            )
        }
        return item
    }

    private suspend fun requestDownloadUrl(kind: CloudKind, containerId: Long, fileId: Long): String? {
        val url = "$API_BASE/${kind.apiSegment}/requestdl?token=${urlEncode(apiKey)}" +
            "&${kind.idParam}=$containerId&file_id=$fileId&zip_link=false"
        val res = IpRelayClient.request(
            http = http,
            directUrl = url,
            relayConfig = relayConfig,
        )
        return if (res != null && res.statusCode in 200..299) parseRequestDlJson(res.body) else null
    }

    internal fun parseRequestDlJson(body: String): String? {
        return try {
            val obj = json.parseToJsonElement(body).jsonObject
            if (obj["success"]?.jsonPrimitive?.booleanOrNull == false) return null
            obj["data"]?.jsonPrimitive?.contentOrNull?.takeIf {
                it.startsWith("http://", true) || it.startsWith("https://", true)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun authedGet(url: String): String? {
        val res = IpRelayClient.request(
            http = http,
            directUrl = url,
            relayConfig = relayConfig,
            upstreamBearerToken = apiKey,
        )
        return if (res != null && res.statusCode in 200..299) res.body else null
    }

    companion object {
        private const val API_BASE = "https://api.torbox.app/v1/api"
        private const val TORRENTIO_HOST = "https://torrentio.strem.fun"
        private const val COMET_HOST = "https://comet.elfhosted.com"
        private const val MIN_VIDEO_BYTES = 15L * 1024L * 1024L // skip tiny sample clips
        private val VIDEO_EXTENSIONS = setOf("mkv", "mp4", "mov", "m4v", "avi", "webm", "ts")
        private val PAT_SE = Regex("(?i)[.\\s_\\-]S(\\d{1,2})E(\\d{1,3})")
        private val PAT_YEAR = Regex("(19\\d{2}|20\\d{2})")
        private val PAT_NOISE = Regex(
            "(?i)\\b(2160p|1080p|720p|480p|4k|uhd|bluray|bdrip|web[-.]?dl|webrip|hdtv|remux|x264|x265|h264|h265|hevc|av1|hdr10?|dv|dolby|atmos|dts|aac|ac3|eac3|truehd|proper|repack)\\b",
        )
        private val sharedJson = Json { ignoreUnknownKeys = true }
        private val enrichmentCache = HashMap<String, MediaItem>()

        /**
         * Auto-wires the user's TorBox API key into Torrentio (kept strictly in memory, never written to disk).
         */
        fun buildTorrentioTorBoxUrl(apiKey: String, cachedOnly: Boolean = true): String {
            val clean = urlEncode(apiKey.trim())
            val opts = if (cachedOnly) {
                "sort=qualitysize|debridoptions=nodownloadlinks|torbox=$clean"
            } else {
                "sort=qualitysize|torbox=$clean"
            }
            return "$TORRENTIO_HOST/$opts"
        }

        /**
         * Auto-wires the user's TorBox API key into Comet v2 using Comet's exact base64 JSON config format
         * (kept strictly in memory, never persisted in plaintext).
         */
        @OptIn(ExperimentalEncodingApi::class)
        fun buildCometTorBoxUrl(apiKey: String, cachedOnly: Boolean = true): String {
            val cfgObj = buildJsonObject {
                put("maxResultsPerResolution", 5)
                put("maxSize", 0)
                put("cachedOnly", cachedOnly)
                put("removeTrash", false)
                put("resultFormat", buildJsonArray { add(kotlinx.serialization.json.JsonPrimitive("all")) })
                put(
                    "debridServices",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("service", "torbox")
                                put("apiKey", apiKey.trim())
                            },
                        )
                    },
                )
                put("enableTorrent", false)
                put("deduplicateStreams", true)
            }
            val rawJson = sharedJson.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), cfgObj)
            val b64 = Base64.encode(rawJson.encodeToByteArray())
            return "$COMET_HOST/$b64"
        }

        private val PAT_TORBOX_TAG = Regex("(?i)\\[TB(?:\\+|\\s|]|⏳|⬇|❌)|\\bTB\\+|\\bTB\\s+download\\b|\\bTorBox\\b")
        private val PAT_HASH_PRIMARY = Regex("(?i)(?:resolve/torbox/[^/]+/|btih:)([0-9a-f]{40})")
        private val PAT_HASH_SEGMENT = Regex("(?i)/([0-9a-f]{40})(?:/|\\?|$)")

        fun isTorBoxStream(stream: StreamSource): Boolean {
            if (stream.isLive) return false
            if (stream.isTorBox || stream.torboxContainerId > 0L || IpRelayClient.isProtectedHost(stream.url)) return true
            if (stream.providerId.contains("torbox", ignoreCase = true) ||
                stream.providerName.contains("torbox", ignoreCase = true) ||
                stream.displayServerName.contains("torbox", ignoreCase = true)
            ) {
                return true
            }
            val urlLow = stream.url.lowercase()
            if (urlLow.contains("torbox.app") ||
                urlLow.contains("torbox.cloud") ||
                urlLow.contains("/torbox/") ||
                urlLow.contains("torbox=") ||
                urlLow.contains("tb-cdn")
            ) {
                return true
            }
            val meta = "${stream.title} ${stream.description}"
            return PAT_TORBOX_TAG.containsMatchIn(meta)
        }

        fun isUncachedOrDownloadingTorBoxStream(stream: StreamSource): Boolean {
            if (stream.isLive || !isTorBoxStream(stream)) return false
            val combined = "${stream.providerName} ${stream.title} ${stream.description} ${stream.url}"
            val lower = combined.lowercase()
            if (lower.contains("[tb download") ||
                lower.contains("tb download") ||
                lower.contains("downloading torrent") ||
                lower.contains("download to cloud") ||
                lower.contains("uncached") ||
                lower.contains("not cached") ||
                lower.contains("still downloading") ||
                lower.contains("cached: false")
            ) {
                return true
            }
            if (lower.contains("downloading") && !lower.contains("cloud cached")) {
                return true
            }
            val hasPendingBadge = combined.contains("⏳") || combined.contains("⬇")
            val hasCachedBadge = combined.contains("⚡") ||
                combined.contains("TB+", ignoreCase = true) ||
                lower.contains("cloud cached")
            return hasPendingBadge && !hasCachedBadge
        }

        fun extractTorrentHash(stream: StreamSource): String? {
            val primary = PAT_HASH_PRIMARY.find(stream.url)?.groupValues?.get(1)
            if (!primary.isNullOrBlank()) return primary.lowercase()
            return PAT_HASH_SEGMENT.find(stream.url)?.groupValues?.get(1)?.lowercase()
        }

        internal fun parseCheckCachedJson(body: String): Set<String>? {
            return try {
                val root = sharedJson.parseToJsonElement(body).jsonObject
                if (root["success"]?.jsonPrimitive?.booleanOrNull == false) return null
                val data = root["data"] ?: return null
                when (data) {
                    is JsonNull -> emptySet()
                    is JsonObject -> {
                        val cached = HashSet<String>()
                        for ((hash, value) in data) {
                            if (value is JsonNull) continue
                            val boolVal = (value as? kotlinx.serialization.json.JsonPrimitive)?.booleanOrNull
                            if (boolVal == false) continue
                            cached.add(hash.trim().lowercase())
                        }
                        cached
                    }
                    is JsonArray -> {
                        val cached = HashSet<String>()
                        for (el in data) {
                            val obj = el as? JsonObject ?: continue
                            val h = obj["hash"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase()
                            if (!h.isNullOrBlank()) cached.add(h)
                        }
                        cached
                    }
                    else -> null
                }
            } catch (_: Throwable) {
                null
            }
        }

        suspend fun checkHashesCached(
            apiKey: String,
            hashes: Collection<String>,
            http: HttpClient = createPlatformHttpClient(),
            relayConfig: IpRelayConfig? = null,
        ): Set<String>? = withContext(Dispatchers.Default) {
            val cleanKey = apiKey.trim()
            if (cleanKey.isBlank()) return@withContext null
            val normalized = hashes
                .map { it.trim().lowercase() }
                .filter { it.length == 40 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
                .distinct()
            if (normalized.isEmpty()) return@withContext null
            withTimeoutOrNull(3_000L) {
                val cached = mutableSetOf<String>()
                for (batch in normalized.chunked(40)) {
                    val url = "$API_BASE/torrents/checkcached?hash=${urlEncode(batch.joinToString(","))}&format=object&list_files=false"
                    val res = IpRelayClient.request(
                        http = http,
                        directUrl = url,
                        relayConfig = relayConfig,
                        upstreamBearerToken = cleanKey,
                    )
                    if (res == null || res.statusCode !in 200..299) return@withTimeoutOrNull null
                    cached.addAll(parseCheckCachedJson(res.body) ?: return@withTimeoutOrNull null)
                }
                cached
            }
        }

        fun isErrorPlaceholderStream(stream: StreamSource): Boolean {
            val combined = "${stream.title} ${stream.description} ${stream.url}"
            return combined.contains("failed_access", ignoreCase = true) ||
                combined.contains("TB error", ignoreCase = true) ||
                combined.contains("[❌]") ||
                combined.contains("Invalid API key", ignoreCase = true) ||
                combined.contains("Expired/invalid TorBox", ignoreCase = true)
        }

        fun isInstantCachedStream(stream: StreamSource): Boolean {
            if (!stream.isDirectPlayable) return false
            if (isUncachedOrDownloadingTorBoxStream(stream)) return false
            val combined = "${stream.providerName} ${stream.title} ${stream.description}"
            return combined.contains("Cloud", ignoreCase = true) ||
                combined.contains("TB+", ignoreCase = true) ||
                combined.contains("⚡") ||
                combined.contains("Cached", ignoreCase = true) ||
                combined.contains("Instant", ignoreCase = true) ||
                combined.contains("Comet", ignoreCase = true)
        }

        data class TranscodeStreamResult(
            val url: String? = null,
            val error: String = "",
            val isPlanOrLimitError: Boolean = false,
        )

        /**
         * Optional fallback ONLY when a title genuinely returns only 4K streams and the user
         * requests 1080p or 720p: calls TorBox `GET /v1/api/stream/createstream`
         * (`chosen_resolution_index`: 5 = 1080p, 4 = 720p) and handles Pro-plan / concurrent-transcode
         * errors gracefully so callers can fall back to the lowest-bitrate direct stream.
         */
        suspend fun requestTranscodedStream(
            apiKey: String,
            cloudKind: String,
            containerId: Long,
            fileId: Long,
            targetQuality: String,
            http: HttpClient = createPlatformHttpClient(),
            relayConfig: IpRelayConfig? = null,
        ): TranscodeStreamResult = withContext(Dispatchers.Default) {
            val cleanKey = apiKey.trim()
            if (cleanKey.isBlank() || containerId <= 0L || fileId <= 0L) {
                return@withContext TranscodeStreamResult(error = "Missing TorBox stream identifiers")
            }
            val resolutionIndex = when (StreamMetadataParser.normalizeQuality(targetQuality)) {
                "1080p" -> 5
                "720p" -> 4
                else -> return@withContext TranscodeStreamResult(error = "Unsupported transcode resolution")
            }
            val typeParam = when (cloudKind.lowercase()) {
                "usenet" -> "usenet"
                "webdl", "web" -> "webdl"
                else -> "torrent"
            }
            val url = "$API_BASE/stream/createstream" +
                "?token=${urlEncode(cleanKey)}" +
                "&id=$containerId&file_id=$fileId&type=$typeParam&chosen_resolution_index=$resolutionIndex"
            try {
                val res = IpRelayClient.request(
                    http = http,
                    directUrl = url,
                    relayConfig = relayConfig,
                    upstreamBearerToken = cleanKey,
                ) ?: return@withContext TranscodeStreamResult(error = "TorBox transcode request failed")
                val body = res.body
                val obj = sharedJson.parseToJsonElement(body).jsonObject
                val ok = (res.statusCode in 200..299) && (obj["success"]?.jsonPrimitive?.booleanOrNull == true)
                if (!ok) {
                    val detail = obj["detail"]?.jsonPrimitive?.contentOrNull
                        ?: obj["error"]?.jsonPrimitive?.contentOrNull
                        ?: "HTTP ${res.statusCode}"
                    val low = detail.lowercase()
                    val planOrLimit = res.statusCode in setOf(402, 403, 429) ||
                        low.contains("pro") || low.contains("plan") || low.contains("concurrent") || low.contains("limit")
                    return@withContext TranscodeStreamResult(error = detail, isPlanOrLimitError = planOrLimit)
                }
                val data = obj["data"]
                val hlsUrl = (data as? kotlinx.serialization.json.JsonObject)?.let { d ->
                    d["hls_url"]?.jsonPrimitive?.contentOrNull
                        ?: d["url"]?.jsonPrimitive?.contentOrNull
                        ?: d["stream_url"]?.jsonPrimitive?.contentOrNull
                } ?: data?.jsonPrimitive?.contentOrNull
                if (hlsUrl != null && (hlsUrl.startsWith("http://", true) || hlsUrl.startsWith("https://", true))) {
                    TranscodeStreamResult(url = hlsUrl)
                } else {
                    TranscodeStreamResult(error = "No stream URL returned by TorBox transcode API")
                }
            } catch (t: Throwable) {
                TranscodeStreamResult(error = t.message ?: "TorBox transcode request failed")
            }
        }

        fun parseSizeGb(sizeTag: String): Double? {
            val m = Regex("(\\d+(?:\\.\\d+)?)\\s*(GB|MB|GiB|MiB)", RegexOption.IGNORE_CASE).find(sizeTag) ?: return null
            val num = m.groupValues[1].toDoubleOrNull() ?: return null
            return if (m.groupValues[2].startsWith("M", ignoreCase = true)) num / 1024.0 else num
        }

        /**
         * Scores file size for a given resolution tier so 1080p and 720p prefer smooth,
         * reasonable-bitrate streams for slower internet connections instead of 25 GB remuxes.
         */
        private fun tierBitrateFitPenalty(qualityTag: String, sizeTag: String): Int {
            val gb = parseSizeGb(sizeTag) ?: return 50
            return when (StreamMetadataParser.normalizeQuality(qualityTag)) {
                "1080p" -> when {
                    gb in 1.2..8.5 -> 0
                    gb in 0.7..12.0 -> 15
                    gb > 18.0 -> 60
                    else -> 30
                }
                "720p" -> when {
                    gb in 0.4..3.5 -> 0
                    gb in 0.25..5.0 -> 15
                    gb > 6.0 -> 50
                    else -> 25
                }
                "4K" -> when {
                    gb in 6.0..35.0 -> 0
                    gb in 3.0..60.0 -> 10
                    else -> 25
                }
                else -> 10
            }
        }

        fun rankStreams(
            streams: List<StreamSource>,
            preferredLanguage: String = "en",
        ): List<StreamSource> {
            fun qualityRank(tag: String): Int = when (StreamMetadataParser.normalizeQuality(tag)) {
                "4K" -> 4
                "1080p" -> 3
                "720p" -> 2
                "480p" -> 1
                else -> 0
            }
            fun providerRank(s: StreamSource): Int = when {
                s.providerName.contains("Cloud", ignoreCase = true) || s.description.contains("Cloud Cached", ignoreCase = true) -> 0
                s.providerName.contains("Torrentio", ignoreCase = true) -> 1
                s.providerName.contains("Comet", ignoreCase = true) -> 2
                else -> 3
            }
            return streams
                .distinctBy { it.url }
                .sortedWith(
                    compareByDescending<StreamSource> { it.isDirectPlayable }
                        .thenBy { it.isCamRip }
                        .thenBy { isUncachedOrDownloadingTorBoxStream(it) }
                        .thenByDescending { isInstantCachedStream(it) }
                        .thenBy { StreamMetadataParser.languagePreferenceRank(it, preferredLanguage) }
                        .thenByDescending { qualityRank(it.qualityTag) }
                        .thenBy { tierBitrateFitPenalty(it.qualityTag, it.sizeTag) }
                        .thenBy { providerRank(it) }
                        .thenBy { it.providerName },
                )
        }

        /**
         * Preserves balanced native streams across 4K, 1080p, 720p (and 480p) so downstream
         * player lists never drop 1080p/720p behind a wall of 20+ 4K streams.
         */
        fun selectBalancedStreams(
            streams: List<StreamSource>,
            perTierLimit: Int = 6,
            maxTotal: Int = 24,
            pinnedStreamId: String? = null,
            preferredLanguage: String = "en",
        ): List<StreamSource> {
            val direct = rankStreams(streams.filter { it.isDirectPlayable }, preferredLanguage = preferredLanguage)
            if (direct.isEmpty()) return emptyList()

            val byTier = LinkedHashMap<String, MutableList<StreamSource>>()
            val tierOrder = listOf("4K", "1080p", "720p", "480p", "Other")
            tierOrder.forEach { byTier[it] = ArrayList() }

            for (s in direct) {
                val norm = StreamMetadataParser.normalizeQuality(s.qualityTag).ifBlank { "Other" }
                val bucket = byTier[norm] ?: byTier["Other"]!!
                bucket.add(s)
            }

            val selected = ArrayList<StreamSource>(maxTotal)
            val seenIds = HashSet<String>()

            if (!pinnedStreamId.isNullOrBlank()) {
                direct.firstOrNull { it.id == pinnedStreamId }?.let { pinned ->
                    if (seenIds.add(pinned.id)) selected.add(pinned)
                }
            }

            // Round 1: reserve top cached slots for each resolution tier (4K, 1080p, 720p, 480p)
            for (tier in listOf("4K", "1080p", "720p", "480p")) {
                var addedForTier = 0
                for (s in byTier[tier].orEmpty()) {
                    if (selected.size >= maxTotal || addedForTier >= perTierLimit) break
                    if (seenIds.add(s.id)) {
                        selected.add(s)
                        addedForTier++
                    }
                }
            }
            // Round 2: include any untagged/other playable streams
            for (s in byTier["Other"].orEmpty()) {
                if (selected.size >= maxTotal) break
                if (seenIds.add(s.id)) selected.add(s)
            }
            // Round 3: fill any remaining budget with next-best streams across tiers
            for (s in direct) {
                if (selected.size >= maxTotal) break
                if (seenIds.add(s.id)) selected.add(s)
            }

            return selected
        }

        suspend fun verifyApiKey(
            apiKey: String,
            http: HttpClient = createPlatformHttpClient(),
            relayConfig: IpRelayConfig? = null,
        ): UserInfo = withContext(Dispatchers.Default) {
            val clean = apiKey.trim()
            if (clean.isEmpty()) return@withContext UserInfo(false, error = "Enter your TorBox API key")
            try {
                val res = IpRelayClient.request(
                    http = http,
                    directUrl = "$API_BASE/user/me?settings=false",
                    relayConfig = relayConfig,
                    upstreamBearerToken = clean,
                ) ?: return@withContext UserInfo(false, error = "Connection failed")
                val body = res.body
                val obj = sharedJson.parseToJsonElement(body).jsonObject
                val ok = (res.statusCode in 200..299) && (obj["success"]?.jsonPrimitive?.booleanOrNull == true)
                if (!ok) {
                    val err = obj["detail"]?.jsonPrimitive?.contentOrNull
                        ?: obj["error"]?.jsonPrimitive?.contentOrNull
                        ?: "HTTP ${res.statusCode}"
                    return@withContext UserInfo(false, error = err, rejectedByServer = true)
                }
                val data = obj["data"]?.jsonObject
                val email = data?.get("email")?.jsonPrimitive?.contentOrNull ?: ""
                val subscribed = data?.get("is_subscribed")?.jsonPrimitive?.booleanOrNull ?: false
                val planId = data?.get("plan")?.jsonPrimitive?.intOrNull ?: 0
                val planLabel = when (planId) {
                    1 -> "Essential"
                    2 -> "Pro"
                    3 -> "Standard"
                    else -> if (subscribed) "Active" else "Free"
                }
                UserInfo(success = true, email = email, planName = planLabel, isSubscribed = subscribed)
            } catch (t: Throwable) {
                UserInfo(false, error = t.message ?: "Connection failed")
            }
        }

        fun isPlayableVideoFilename(name: String): Boolean {
            val low = name.lowercase()
            if (low.contains("sample")) return false
            val ext = low.substringAfterLast('.', "")
            return ext in VIDEO_EXTENSIONS
        }

        fun parseMediaFilename(rawName: String): ParsedFilename {
            val noExt = rawName.substringBeforeLast('.')
            val quality = StremioAddonProvider.extractQualityTag(noExt)
            val codec = StremioAddonProvider.extractCodecTag(noExt)

            val seMatch = PAT_SE.find(noExt)
            val season = seMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val episode = seMatch?.groupValues?.get(2)?.toIntOrNull() ?: 0

            val cutAtSe = if (seMatch != null) noExt.substring(0, seMatch.range.first) else noExt
            val yearMatch = PAT_YEAR.find(cutAtSe)
            val year = yearMatch?.groupValues?.get(1)?.toIntOrNull()
            val cutAtYear = if (yearMatch != null && yearMatch.range.first > 2) {
                cutAtSe.substring(0, yearMatch.range.first)
            } else {
                cutAtSe
            }

            val noiseMatch = PAT_NOISE.find(cutAtYear)
            val cutAtNoise = if (noiseMatch != null && noiseMatch.range.first > 1) {
                cutAtYear.substring(0, noiseMatch.range.first)
            } else {
                cutAtYear
            }

            val clean = cutAtNoise
                .replace('.', ' ')
                .replace('_', ' ')
                .replace(Regex("\\[.*?]|\\(.*?\\)"), " ")
                .replace(Regex("\\s+"), " ")
                .trim(' ', '-', '.', '_')

            return ParsedFilename(
                cleanTitle = clean.ifBlank { noExt },
                year = year,
                season = season,
                episode = episode,
                qualityTag = quality,
                codecTag = codec,
            )
        }

        fun formatSizeBytes(bytes: Long): String {
            if (bytes <= 0L) return ""
            val gb = bytes / (1024.0 * 1024.0 * 1024.0)
            if (gb >= 1.0) return "${formatOneDecimal(gb)} GB"
            val mb = bytes / (1024.0 * 1024.0)
            return "${mb.toInt()} MB"
        }

        fun normalizeTitle(s: String): String =
            s.lowercase().replace(Regex("[^a-z0-9]"), "")

        internal fun matchesPersonalCloudEntry(
            targetTitle: String,
            targetYear: Int?,
            mediaType: MediaType,
            entryCleanTitle: String,
            entryYear: Int?,
            entrySeason: Int,
            entryEpisode: Int,
            season: Int,
            episode: Int,
        ): Boolean {
            val normTarget = normalizeTitle(targetTitle)
            val normEntry = normalizeTitle(entryCleanTitle)
            if (normTarget.isBlank() || normEntry.isBlank()) return false

            if (mediaType == MediaType.SERIES) {
                if (season > 0 && episode > 0) {
                    if (entrySeason != season || entryEpisode != episode) return false
                } else if (entrySeason <= 0 && entryEpisode <= 0) {
                    return false
                }
            } else {
                // Never match a TV episode cloud file to a Movie
                if (entrySeason > 0 && entryEpisode > 0) return false
                if (targetYear != null && entryYear != null && kotlin.math.abs(targetYear - entryYear) > 1) {
                    return false
                }
            }

            if (normEntry == normTarget) return true
            if (normTarget.length < 6 || normEntry.length < 6) return false
            val shorter = minOf(normEntry.length, normTarget.length)
            val longer = maxOf(normEntry.length, normTarget.length)
            if (shorter * 4 < longer * 3) return false
            return normEntry.contains(normTarget) || normTarget.contains(normEntry)
        }
    }
}
