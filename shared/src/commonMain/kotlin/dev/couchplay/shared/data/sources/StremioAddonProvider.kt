package dev.couchplay.shared.data.sources

import dev.couchplay.shared.data.cloud.IpRelayClient
import dev.couchplay.shared.data.cloud.IpRelayConfig
import dev.couchplay.shared.model.CatalogRow
import dev.couchplay.shared.model.Episode
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.Season
import dev.couchplay.shared.model.SourceCapability
import dev.couchplay.shared.model.SourceType
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.SubtitleLanguageFilter
import dev.couchplay.shared.model.SubtitleTrackOption
import dev.couchplay.shared.model.TrailerInfo
import dev.couchplay.shared.platform.createPlatformHttpClient
import dev.couchplay.shared.platform.localDateIsoToday
import dev.couchplay.shared.platform.urlEncode
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class StremioAddonProvider(
    override val id: String,
    override val name: String,
    rawBaseUrl: String,
    private val http: HttpClient = createPlatformHttpClient(),
    private val skipManifestCheck: Boolean = false,
    private val relayConfig: IpRelayConfig? = null,
) : MediaSourceProvider {

    override val type: SourceType = SourceType.STREMIO_ADDON
    override val capabilities: Set<SourceCapability> = setOf(
        SourceCapability.CATALOG,
        SourceCapability.SEARCH,
        SourceCapability.META,
        SourceCapability.STREAMS,
        SourceCapability.SUBTITLES,
    )

    val baseUrl: String = normalizeAddonBaseUrl(rawBaseUrl)
    private val json = Json { ignoreUnknownKeys = true }

    private var cachedManifest: ManifestInfo? = null

    data class ManifestCatalog(
        val type: String,
        val id: String,
        val name: String,
        val supportsSearch: Boolean,
        val genres: List<String>,
    )

    data class ManifestInfo(
        val addonName: String,
        val resources: Set<String>,
        val types: Set<String>,
        val catalogs: List<ManifestCatalog>,
    )

    suspend fun fetchManifest(forceRefresh: Boolean = false): ManifestInfo? = withContext(Dispatchers.Default) {
        if (!forceRefresh) {
            cachedManifest?.let { return@withContext it }
        }
        val body = getText("$baseUrl/manifest.json") ?: return@withContext null
        val parsed = parseManifestJson(body)
        cachedManifest = parsed
        parsed
    }

    internal fun parseManifestJson(body: String): ManifestInfo? = try {
        val obj = json.parseToJsonElement(body).jsonObject
        val addonName = obj["name"]?.jsonPrimitive?.contentOrNull ?: name
        val resources = HashSet<String>()
        obj["resources"]?.jsonArray?.forEach { el ->
            when (el) {
                is JsonObject -> el["name"]?.jsonPrimitive?.contentOrNull?.let { resources.add(it) }
                else -> el.jsonPrimitive.contentOrNull?.let { resources.add(it) }
            }
        }
        val types = obj["types"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }?.toSet() ?: emptySet()
        val catalogs = obj["catalogs"]?.jsonArray?.mapNotNull { el ->
            val c = el.jsonObject
            val cType = c["type"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val cId = c["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val cName = c["name"]?.jsonPrimitive?.contentOrNull ?: cId
            val extraArr = c["extra"]?.jsonArray
            var supportsSearch = false
            val genres = ArrayList<String>()
            extraArr?.forEach { ex ->
                val exObj = ex.jsonObject
                val exName = exObj["name"]?.jsonPrimitive?.contentOrNull
                if (exName == "search") supportsSearch = true
                if (exName == "genre") {
                    exObj["options"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }?.let {
                        genres.addAll(it)
                    }
                }
            }
            ManifestCatalog(cType, cId, cName, supportsSearch, genres)
        } ?: emptyList()

        ManifestInfo(addonName, resources, types, catalogs)
    } catch (_: Throwable) {
        null
    }

    override suspend fun getCatalogRows(): List<CatalogRow> = withContext(Dispatchers.Default) {
        val manifest = fetchManifest() ?: return@withContext emptyList()
        val rows = ArrayList<CatalogRow>()
        val isTmdbAddon = baseUrl.contains("tmdb", ignoreCase = true) ||
            manifest.catalogs.any { it.id.startsWith("tmdb.") }
        val preferred = if (isTmdbAddon) {
            manifest.catalogs.filter {
                (it.type == "movie" || it.type == "series") && it.id == "tmdb.top"
            }
        } else {
            manifest.catalogs.filter {
                (it.type == "movie" || it.type == "series") &&
                    (it.id == "top" || it.id == "imdbRating" ||
                        it.id.contains("popular", ignoreCase = true) ||
                        it.id.contains("featured", ignoreCase = true))
            }.ifEmpty { manifest.catalogs.filter { it.type == "movie" || it.type == "series" }.take(4) }
        }

        for (cat in preferred.take(4)) {
            val mType = if (cat.type == "series") MediaType.SERIES else MediaType.MOVIE
            val items = getCatalogPage(cat.id, mType)
            if (items.isNotEmpty()) {
                val typeSuffix = if (mType == MediaType.SERIES) "TV Shows" else "Movies"
                val title = when {
                    cat.id == "top" || cat.id == "tmdb.top" -> "Popular $typeSuffix"
                    cat.id == "imdbRating" -> "Top Rated $typeSuffix"
                    cat.name.equals("Popular", ignoreCase = true) || cat.name.equals("Top", ignoreCase = true) ->
                        "Popular $typeSuffix"
                    else -> cat.name
                }
                rows.add(
                    CatalogRow(
                        id = "${id}_${cat.type}_${cat.id}",
                        title = title,
                        sourceId = id,
                        items = items.take(24),
                        mediaType = mType,
                    ),
                )
            }
        }
        rows
    }

    override suspend fun getCatalogPage(
        catalogId: String,
        mediaType: MediaType,
        genre: String?,
        skip: Int,
    ): List<MediaItem> = withContext(Dispatchers.Default) {
        val typeStr = if (mediaType == MediaType.SERIES) "series" else "movie"
        val resolvedGenre = resolveGenreForCatalog(catalogId, mediaType, genre)
        val extras = ArrayList<String>()
        if (!resolvedGenre.isNullOrBlank()) extras.add("genre=${enc(resolvedGenre)}")
        if (skip > 0) extras.add("skip=$skip")
        val url = if (extras.isEmpty()) {
            "$baseUrl/catalog/$typeStr/${enc(catalogId)}.json"
        } else {
            "$baseUrl/catalog/$typeStr/${enc(catalogId)}/${extras.joinToString("&")}.json"
        }
        val body = getText(url) ?: return@withContext emptyList()
        parseMetasArray(body, mediaType)
    }

    override suspend fun search(query: String, mediaType: MediaType?): List<MediaItem> = withContext(Dispatchers.Default) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext emptyList()
        val manifest = fetchManifest() ?: return@withContext emptyList()
        val targetTypes = when (mediaType) {
            MediaType.MOVIE -> setOf("movie")
            MediaType.SERIES -> setOf("series")
            null -> setOf("movie", "series")
        }
        val searchCatalogs = manifest.catalogs.filter {
            it.type in targetTypes && (it.supportsSearch || it.id == "top" || it.id == "tmdb.top")
        }.distinctBy { it.type }

        val perCatalog = coroutineScope {
            searchCatalogs.map { cat ->
                async {
                    val mType = if (cat.type == "series") MediaType.SERIES else MediaType.MOVIE
                    val url = "$baseUrl/catalog/${cat.type}/${enc(cat.id)}/search=${enc(q)}.json"
                    val body = getText(url) ?: return@async emptyList()
                    parseMetasArray(body, mType)
                }
            }.awaitAll()
        }

        // Interleave movie & series catalogs so neither type buries the other
        val interleaved = ArrayList<MediaItem>()
        val maxLen = perCatalog.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (list in perCatalog) {
                if (i < list.size) interleaved.add(list[i])
            }
        }
        interleaved.distinctBy { "${it.type}:${it.id}" }
    }

    override suspend fun getDetail(item: MediaItem): MediaDetail? = withContext(Dispatchers.Default) {
        val manifest = fetchManifest()
        if (manifest != null && manifest.resources.isNotEmpty() && "meta" !in manifest.resources) {
            return@withContext null
        }
        val typeStr = if (item.type == MediaType.SERIES) "series" else "movie"
        val isTmdbAddon = baseUrl.contains("tmdb", ignoreCase = true)
        val lookupId = if (isTmdbAddon) {
            when {
                item.id.startsWith("tmdb:") -> item.id
                !item.tmdbId.isNullOrBlank() -> "tmdb:${item.tmdbId}"
                !item.imdbId.isNullOrBlank() -> item.imdbId
                else -> item.id
            }
        } else {
            item.imdbId?.takeIf { it.isNotBlank() } ?: item.id
        }
        val body = getText("$baseUrl/meta/$typeStr/${enc(lookupId)}.json") ?: return@withContext null
        parseMetaDetail(body, item)
    }

    override suspend fun getStreams(item: MediaItem, season: Int, episode: Int): List<StreamSource> =
        withContext(Dispatchers.Default) {
            if (!skipManifestCheck) {
                val manifest = fetchManifest()
                if (manifest != null && manifest.resources.isNotEmpty() && "stream" !in manifest.resources) {
                    return@withContext emptyList()
                }
            }
            val typeStr = if (item.type == MediaType.SERIES) "series" else "movie"
            val baseId = item.imdbId?.takeIf { it.isNotBlank() } ?: item.id
            val streamId = if (item.type == MediaType.SERIES && season > 0 && episode > 0) {
                "$baseId:$season:$episode"
            } else {
                baseId
            }
            val body = getText("$baseUrl/stream/$typeStr/${enc(streamId)}.json") ?: return@withContext emptyList()
            parseStreamsJson(body, mediaTitle = item.title)
        }

    override suspend fun getSubtitles(
        item: MediaItem,
        season: Int,
        episode: Int,
    ): List<SubtitleTrackOption> = withContext(Dispatchers.Default) {
        if (!skipManifestCheck) {
            val manifest = fetchManifest()
            if (manifest != null && "subtitles" !in manifest.resources) {
                return@withContext emptyList()
            }
        }
        val typeStr = if (item.type == MediaType.SERIES) "series" else "movie"
        val baseId = item.imdbId?.takeIf { it.isNotBlank() } ?: item.id
        val subId = if (item.type == MediaType.SERIES && season > 0 && episode > 0) {
            "$baseId:$season:$episode"
        } else {
            baseId
        }
        val body = getText("$baseUrl/subtitles/$typeStr/${enc(subId)}.json") ?: return@withContext emptyList()
        parseSubtitlesJson(body)
    }

    internal fun parseMetasArray(body: String, fallbackType: MediaType): List<MediaItem> = try {
        val obj = json.parseToJsonElement(body).jsonObject
        val metas = obj["metas"]?.jsonArray ?: return emptyList()
        metas.mapNotNull { el -> parseMetaObject(el.jsonObject, fallbackType) }
    } catch (_: Throwable) {
        emptyList()
    }

    internal fun parseMetaDetail(body: String, fallback: MediaItem): MediaDetail? = try {
        val obj = json.parseToJsonElement(body).jsonObject
        val metaObj = obj["meta"]?.jsonObject ?: return null
        val parsedItem = parseMetaObject(metaObj, fallback.type) ?: fallback
        val videos = metaObj["videos"]?.jsonArray
        val seasonsMap = LinkedHashMap<Int, MutableList<Episode>>()
        videos?.forEach { vEl ->
            val v = vEl.jsonObject
            val sNum = v["season"]?.jsonPrimitive?.intOrNull ?: 0
            val eNum = v["episode"]?.jsonPrimitive?.intOrNull ?: v["number"]?.jsonPrimitive?.intOrNull ?: 0
            if (sNum > 0 && eNum > 0) {
                val epId = v["id"]?.jsonPrimitive?.contentOrNull ?: "${parsedItem.id}:$sNum:$eNum"
                val epTitle = v["title"]?.jsonPrimitive?.contentOrNull
                    ?: v["name"]?.jsonPrimitive?.contentOrNull
                    ?: "Episode $eNum"
                val epRuntimeMinutes = parseRuntimeMinutes(v["runtime"]?.jsonPrimitive?.contentOrNull)
                val ep = Episode(
                    id = epId,
                    season = sNum,
                    episode = eNum,
                    title = epTitle,
                    overview = v["overview"]?.jsonPrimitive?.contentOrNull ?: "",
                    thumbnailUrl = dev.couchplay.shared.model.TmdbImageUrls.capStillUrl(v["thumbnail"]?.jsonPrimitive?.contentOrNull),
                    released = v["released"]?.jsonPrimitive?.contentOrNull,
                    runtimeMinutes = epRuntimeMinutes,
                )
                seasonsMap.getOrPut(sNum) { ArrayList() }.add(ep)
            }
        }
        val seasons = seasonsMap.entries.sortedBy { it.key }.map { (sNum, eps) ->
            Season(
                number = sNum,
                name = "Season $sNum",
                episodes = eps.sortedBy { it.episode },
            )
        }
        val cast = metaObj["cast"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
        val director = metaObj["director"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.contentOrNull
            ?: metaObj["director"]?.jsonPrimitive?.contentOrNull
        val trailers = extractTrailers(metaObj)
        val mergedItem = if (parsedItem.trailerYoutubeId.isNullOrBlank() && trailers.isNotEmpty()) {
            parsedItem.copy(trailerYoutubeId = trailers.first().youtubeId)
        } else {
            parsedItem
        }
        val showStatus = metaObj["status"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        MediaDetail(
            item = mergedItem,
            seasons = seasons,
            cast = cast,
            director = director,
            trailers = trailers,
            showStatus = showStatus,
        )
    } catch (_: Throwable) {
        null
    }

    internal fun parseStreamsJson(body: String, mediaTitle: String = ""): List<StreamSource> = try {
        val obj = json.parseToJsonElement(body).jsonObject
        val arr = obj["streams"]?.jsonArray ?: return emptyList()
        arr.mapIndexedNotNull { idx, el ->
            val s = el.jsonObject
            val url = s["url"]?.jsonPrimitive?.contentOrNull?.trim() ?: ""
            val infoHash = s["infoHash"]?.jsonPrimitive?.contentOrNull?.trim() ?: ""
            if (url.isEmpty() && infoHash.isEmpty()) return@mapIndexedNotNull null

            val rawName = s["name"]?.jsonPrimitive?.contentOrNull?.trim() ?: ""
            val rawTitle = s["title"]?.jsonPrimitive?.contentOrNull?.trim()
                ?: s["description"]?.jsonPrimitive?.contentOrNull?.trim()
                ?: ""
            val combined = "$rawName $rawTitle"
            val quality = extractQualityTag(combined)
            val codec = extractCodecTag(combined)
            val size = extractSizeTag(combined)

            val behaviorHints = s["behaviorHints"]?.jsonObject
            val behaviorFilename = behaviorHints?.get("filename")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val headers = HashMap<String, String>()
            behaviorHints?.get("proxyHeaders")?.jsonObject
                ?.get("request")?.jsonObject?.forEach { (k, v) ->
                    v.jsonPrimitive.contentOrNull?.let { headers[k] = it }
                }
            val rawMetaForFlags = listOf(rawName, rawTitle, behaviorFilename).filter { it.isNotBlank() }.joinToString("\n")
            val isCamRip = StreamMetadataParser.isCamRipText(rawMetaForFlags)
            val isTrailerOrClip = StreamMetadataParser.isTrailerOrClipText(rawMetaForFlags, mediaTitle)
            val hasExplicitCleanSource = StreamMetadataParser.hasExplicitCleanReleaseSource(rawMetaForFlags)
            val hasTrustedDigitalSource = StreamMetadataParser.hasTrustedDigitalReleaseSource(rawMetaForFlags)

            val rawSubs = s["subtitles"]?.jsonArray?.mapIndexedNotNull { sIdx, subEl ->
                val subObj = subEl.jsonObject
                val subUrl = subObj["url"]?.jsonPrimitive?.contentOrNull ?: return@mapIndexedNotNull null
                val lang = subObj["lang"]?.jsonPrimitive?.contentOrNull
                    ?: subObj["language"]?.jsonPrimitive?.contentOrNull
                    ?: subObj["langCode"]?.jsonPrimitive?.contentOrNull
                    ?: "und"
                val rawLabel = subObj["label"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: subObj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: subObj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: ""
                SubtitleTrackOption(
                    id = "strem_sub_${idx}_$sIdx",
                    language = lang,
                    label = rawLabel,
                    url = subUrl,
                    mimeType = if (subUrl.contains(".srt", true)) "application/x-subrip" else "text/vtt",
                )
            } ?: emptyList()
            val subs = SubtitleLanguageFilter.filterAndSortExternalSubtitles(rawSubs)

            val playable = url.startsWith("http://", ignoreCase = true) ||
                url.startsWith("https://", ignoreCase = true)
            val cleanTitle = rawName
                .replace("\r\n", " · ")
                .replace("\n", " · ")
                .replace(Regex("\\s+"), " ")
                .trim()

            val candidate = StreamSource(
                id = "${id}_stream_$idx",
                providerId = id,
                providerName = name,
                title = cleanTitle.ifEmpty { rawTitle.lineSequence().firstOrNull()?.trim() ?: "Server ${idx + 1}" },
                description = if (playable) rawTitle else "[Torrent/Magnet — requires Debrid HTTP addon] $rawTitle",
                url = url.ifEmpty { "magnet:?xt=urn:btih:$infoHash" },
                headers = headers,
                qualityTag = quality,
                sizeTag = size,
                codecTag = codec,
                isHls = url.contains(".m3u8", ignoreCase = true),
                isDirectPlayable = playable,
                externalSubtitles = subs,
                isCamRip = isCamRip,
                isTrailerOrClip = isTrailerOrClip,
                hasExplicitCleanSource = hasExplicitCleanSource,
                hasTrustedDigitalSource = hasTrustedDigitalSource,
            )
            candidate.copy(isTorBox = TorBoxProvider.isTorBoxStream(candidate))
        }
    } catch (_: Throwable) {
        emptyList()
    }

    internal fun parseSubtitlesJson(body: String): List<SubtitleTrackOption> = try {
        val obj = json.parseToJsonElement(body).jsonObject
        val arr = obj["subtitles"]?.jsonArray ?: return emptyList()
        val parsed = arr.mapIndexedNotNull { idx, el ->
            val subObj = el.jsonObject
            val subUrl = subObj["url"]?.jsonPrimitive?.contentOrNull ?: return@mapIndexedNotNull null
            val lang = subObj["lang"]?.jsonPrimitive?.contentOrNull
                ?: subObj["language"]?.jsonPrimitive?.contentOrNull
                ?: subObj["langCode"]?.jsonPrimitive?.contentOrNull
                ?: "und"
            val rawLabel = subObj["label"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: subObj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: subObj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: ""
            SubtitleTrackOption(
                id = "${id}_sub_$idx",
                language = lang,
                label = rawLabel,
                url = subUrl,
                mimeType = if (subUrl.contains(".srt", true)) "application/x-subrip" else "text/vtt",
            )
        }
        SubtitleLanguageFilter.filterAndSortExternalSubtitles(parsed)
    } catch (_: Throwable) {
        emptyList()
    }

    private fun parseMetaObject(m: JsonObject, fallbackType: MediaType): MediaItem? {
        val itemId = m["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && it != "tmdb:no-content" }
            ?: return null
        val title = m["name"]?.jsonPrimitive?.contentOrNull ?: return null
        val typeStr = m["type"]?.jsonPrimitive?.contentOrNull
        val mediaType = when (typeStr) {
            "series" -> MediaType.SERIES
            "movie" -> MediaType.MOVIE
            else -> fallbackType
        }
        val yearStr = m["releaseInfo"]?.jsonPrimitive?.contentOrNull
            ?: m["year"]?.jsonPrimitive?.contentOrNull
        val year = yearStr?.take(4)?.toIntOrNull()
        val rating = m["imdbRating"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.takeIf { it > 0.0 }
        val genres = (m["genres"] ?: m["genre"])?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
        val imdbId = m["imdb_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
            ?: itemId.takeIf { it.startsWith("tt") }
        val tmdbId = m["moviedb_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: itemId.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")
        val runtime = parseRuntimeMinutes(m["runtime"]?.jsonPrimitive?.contentOrNull)
        val rawPoster = cleanImageUrl(m["poster"]?.jsonPrimitive?.contentOrNull)
        val posterUrl = upgradePosterUrl(rawPoster)
        val backdropUrl = dev.couchplay.shared.model.TmdbImageUrls.capBackdropUrl(
            cleanImageUrl(m["background"]?.jsonPrimitive?.contentOrNull),
        )
            ?: imdbId?.let { "https://images.metahub.space/background/medium/$it/img" }
            ?: posterUrl
        val logoUrl = cleanImageUrl(m["logo"]?.jsonPrimitive?.contentOrNull)
        val trailerYtId = extractTrailers(m).firstOrNull()?.youtubeId
        val releasedIso = m["released"]?.jsonPrimitive?.contentOrNull?.take(10)?.takeIf { it.length == 10 }
        val todayIso = localDateIsoToday()
        val todayYear = todayIso.take(4).toIntOrNull() ?: 2026
        val isUnreleased = when {
            releasedIso != null -> releasedIso > todayIso
            year != null && year > todayYear -> true
            else -> false
        }

        return MediaItem(
            id = itemId,
            sourceId = id,
            type = mediaType,
            title = title,
            year = year,
            rating = rating,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            logoUrl = logoUrl,
            overview = m["description"]?.jsonPrimitive?.contentOrNull ?: "",
            genres = genres,
            imdbId = imdbId,
            tmdbId = tmdbId,
            runtimeMinutes = runtime,
            trailerYoutubeId = trailerYtId,
            releaseDate = releasedIso,
            isUnreleased = isUnreleased,
        )
    }

    private fun resolveGenreForCatalog(catalogId: String, mediaType: MediaType, genre: String?): String? {
        val raw = genre?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (!catalogId.startsWith("tmdb.") && !baseUrl.contains("tmdb", ignoreCase = true)) return raw
        return when (mediaType) {
            MediaType.MOVIE -> when (raw.lowercase()) {
                "sci-fi" -> "Science Fiction"
                else -> raw
            }
            MediaType.SERIES -> when (raw.lowercase()) {
                "action" -> "Action & Adventure"
                "sci-fi" -> "Sci-Fi & Fantasy"
                "thriller", "horror" -> "Mystery"
                else -> raw
            }
        }
    }

    private fun extractTrailers(m: JsonObject): List<TrailerInfo> {
        val out = ArrayList<TrailerInfo>()
        m["trailerStreams"]?.jsonArray?.forEach { el ->
            val o = el.jsonObject
            val yt = o["ytId"]?.jsonPrimitive?.contentOrNull?.trim()
            if (!yt.isNullOrBlank()) {
                val t = o["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "Official Trailer" }
                out.add(TrailerInfo(youtubeId = yt, title = t))
            }
        }
        m["trailers"]?.jsonArray?.forEach { el ->
            val o = el.jsonObject
            val yt = o["source"]?.jsonPrimitive?.contentOrNull?.trim()
            if (!yt.isNullOrBlank() && out.none { it.youtubeId == yt }) {
                val t = o["type"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "Official Trailer" }
                out.add(TrailerInfo(youtubeId = yt, title = t))
            }
        }
        return out
    }

    private suspend fun getText(url: String): String? {
        if (relayConfig?.enabled == true && IpRelayClient.isProtectedHost(url)) {
            val res = IpRelayClient.request(
                http = http,
                directUrl = url,
                relayConfig = relayConfig,
            )
            return if (res != null && res.statusCode in 200..299) res.body else null
        }
        return try {
            val resp = http.get(url) {
                header("Accept", "application/json")
                header("User-Agent", "Andromeda/1.0.0")
            }
            if (resp.status.isSuccess()) resp.bodyAsText() else null
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        fun cleanImageUrl(url: String?): String? {
            val trimmed = url?.trim() ?: return null
            if (trimmed.isEmpty()) return null
            if (trimmed.endsWith("null", ignoreCase = true) || trimmed.contains("/null", ignoreCase = true)) {
                return null
            }
            return trimmed
        }

        fun upgradePosterUrl(url: String?): String? {
            val clean = cleanImageUrl(url) ?: return null
            return dev.couchplay.shared.model.TmdbImageUrls.capPosterUrl(
                clean.replace("/poster/small/", "/poster/medium/"),
            )
        }

        fun upgradeMetahubPoster(url: String?): String? = upgradePosterUrl(url)

        fun normalizeAddonBaseUrl(raw: String): String {
            var clean = raw.trim().trimEnd('/')
            if (clean.startsWith("stremio://")) {
                clean = "https://" + clean.removePrefix("stremio://")
            }
            if (clean.endsWith("/manifest.json", ignoreCase = true)) {
                clean = clean.dropLast("/manifest.json".length)
            }
            return clean
        }

        fun extractQualityTag(text: String): String = when {
            text.contains("2160p", true) || text.contains("4K", true) -> "4K"
            text.contains("1080p", true) -> "1080p"
            text.contains("720p", true) -> "720p"
            text.contains("480p", true) -> "480p"
            else -> ""
        }

        fun extractCodecTag(text: String): String {
            val tags = ArrayList<String>()
            if (text.contains("HDR", true) || text.contains("DV", true) || text.contains("Dolby Vision", true)) {
                tags.add(if (text.contains("Dolby Vision", true) || text.contains("DV", true)) "DV/HDR" else "HDR")
            }
            if (text.contains("HEVC", true) || text.contains("x265", true) || text.contains("h265", true)) {
                tags.add("HEVC")
            } else if (text.contains("x264", true) || text.contains("h264", true)) {
                tags.add("H.264")
            }
            return tags.joinToString(" · ")
        }

        fun extractSizeTag(text: String): String {
            val match = Regex("(\\d+(?:\\.\\d+)?)\\s*(GB|MB)", RegexOption.IGNORE_CASE).find(text)
            return match?.let { "${it.groupValues[1]} ${it.groupValues[2].uppercase()}" } ?: ""
        }

        fun parseRuntimeMinutes(raw: String?): Int? {
            val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null

            // ISO-8601 duration: e.g. "PT2H31M", "PT2H", "PT45M"
            val isoMatch = Regex("^PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?$", RegexOption.IGNORE_CASE)
                .matchEntire(text)
            if (isoMatch != null) {
                val h = isoMatch.groupValues[1].toIntOrNull() ?: 0
                val m = isoMatch.groupValues[2].toIntOrNull() ?: 0
                val s = isoMatch.groupValues[3].toIntOrNull() ?: 0
                val total = h * 60 + m + if (s >= 30) 1 else 0
                return total.takeIf { it > 0 }
            }

            // Colon format: "2:31" (H:MM) or "2:31:15" (H:MM:SS)
            val colonMatch = Regex("^(\\d{1,2}):(\\d{2})(?::(\\d{2}))?$").matchEntire(text)
            if (colonMatch != null) {
                val h = colonMatch.groupValues[1].toIntOrNull() ?: 0
                val m = colonMatch.groupValues[2].toIntOrNull() ?: 0
                val s = colonMatch.groupValues[3].toIntOrNull() ?: 0
                val total = h * 60 + m + if (s >= 30) 1 else 0
                return total.takeIf { it > 0 }
            }

            // Hours + optional minutes: "2h31min", "2h 31m", "2 hr 5 mins", "2h"
            val hmMatch = Regex(
                "(\\d+)\\s*(?:h|hr|hrs|hour|hours)(?:\\s*(\\d+)\\s*(?:m|min|mins|minute|minutes)?)?",
                RegexOption.IGNORE_CASE,
            ).find(text)
            if (hmMatch != null) {
                val h = hmMatch.groupValues[1].toIntOrNull() ?: 0
                val m = hmMatch.groupValues[2].toIntOrNull() ?: 0
                val total = h * 60 + m
                return total.takeIf { it > 0 }
            }

            // Minutes only: "151 min", "151m", "151"
            val minMatch = Regex("(\\d+)\\s*(?:m|min|mins|minute|minutes)?\\b", RegexOption.IGNORE_CASE)
                .find(text)
            val mins = minMatch?.groupValues?.get(1)?.toIntOrNull()
            return mins?.takeIf { it > 0 }
        }

        private fun enc(v: String): String = urlEncode(v).replace("+", "%20")
    }
}
