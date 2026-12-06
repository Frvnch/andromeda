package dev.couchplay.shared.data.sources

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
import dev.couchplay.shared.platform.createPlatformHttpClient
import dev.couchplay.shared.platform.urlEncode
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

class JellyfinProvider(
    override val id: String,
    override val name: String,
    rawBaseUrl: String,
    private val userId: String,
    private val accessToken: String,
    private val deviceId: String = "couchplay-device",
    private val http: HttpClient = createPlatformHttpClient(),
) : MediaSourceProvider {

    override val type: SourceType = SourceType.JELLYFIN
    override val capabilities: Set<SourceCapability> = setOf(
        SourceCapability.CATALOG,
        SourceCapability.SEARCH,
        SourceCapability.META,
        SourceCapability.STREAMS,
        SourceCapability.SUBTITLES,
    )

    val baseUrl: String = rawBaseUrl.trim().trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true }

    data class AuthResult(
        val success: Boolean,
        val userId: String = "",
        val accessToken: String = "",
        val error: String = "",
    )

    override suspend fun getCatalogRows(): List<CatalogRow> = withContext(Dispatchers.Default) {
        if (accessToken.isBlank() || userId.isBlank()) return@withContext emptyList()
        val rows = ArrayList<CatalogRow>()
        val movies = fetchItems(MediaType.MOVIE, limit = 20)
        if (movies.isNotEmpty()) {
            rows.add(CatalogRow("${id}_movies", "$name · Movies", id, movies, MediaType.MOVIE))
        }
        val series = fetchItems(MediaType.SERIES, limit = 20)
        if (series.isNotEmpty()) {
            rows.add(CatalogRow("${id}_series", "$name · TV Shows", id, series, MediaType.SERIES))
        }
        rows
    }

    override suspend fun getCatalogPage(
        catalogId: String,
        mediaType: MediaType,
        genre: String?,
        skip: Int,
    ): List<MediaItem> = withContext(Dispatchers.Default) {
        if (accessToken.isBlank() || userId.isBlank()) return@withContext emptyList()
        fetchItems(mediaType, limit = 40, startIndex = skip, genre = genre)
    }

    override suspend fun search(query: String, mediaType: MediaType?): List<MediaItem> = withContext(Dispatchers.Default) {
        if (accessToken.isBlank() || userId.isBlank() || query.isBlank()) return@withContext emptyList()
        val includeTypes = when (mediaType) {
            MediaType.MOVIE -> "Movie"
            MediaType.SERIES -> "Series"
            null -> "Movie,Series"
        }
        val url = "$baseUrl/Users/$userId/Items?SearchTerm=${urlEncode(query.trim())}&IncludeItemTypes=$includeTypes&Recursive=true&Fields=Overview,Genres,ProviderIds,RunTimeTicks&Limit=30"
        val body = authedGet(url) ?: return@withContext emptyList()
        parseItemsResponse(body)
    }

    override suspend fun getDetail(item: MediaItem): MediaDetail? = withContext(Dispatchers.Default) {
        if (item.sourceId != id || accessToken.isBlank() || userId.isBlank()) return@withContext null
        val url = "$baseUrl/Users/$userId/Items/${item.id}?Fields=Overview,Genres,ProviderIds,RunTimeTicks,People"
        val body = authedGet(url) ?: return@withContext null
        val obj = try {
            json.parseToJsonElement(body).jsonObject
        } catch (_: Throwable) {
            return@withContext null
        }
        val detailedItem = parseJellyfinItem(obj) ?: item
        val seasons = if (detailedItem.type == MediaType.SERIES) {
            fetchSeasonsAndEpisodes(detailedItem.id)
        } else {
            emptyList()
        }
        val people = obj["People"]?.jsonArray
        val cast = people?.filter { it.jsonObject["Type"]?.jsonPrimitive?.contentOrNull == "Actor" }
            ?.mapNotNull { it.jsonObject["Name"]?.jsonPrimitive?.contentOrNull }
            ?.take(8) ?: emptyList()
        val director = people?.firstOrNull {
            it.jsonObject["Type"]?.jsonPrimitive?.contentOrNull == "Director"
        }?.jsonObject?.get("Name")?.jsonPrimitive?.contentOrNull

        MediaDetail(
            item = detailedItem,
            seasons = seasons,
            cast = cast,
            director = director,
            certification = obj["OfficialRating"]?.jsonPrimitive?.contentOrNull,
        )
    }

    override suspend fun getStreams(item: MediaItem, season: Int, episode: Int): List<StreamSource> =
        withContext(Dispatchers.Default) {
            if (item.sourceId != id || accessToken.isBlank() || userId.isBlank()) return@withContext emptyList()
            val targetItemId = if (item.type == MediaType.SERIES && season > 0 && episode > 0) {
                resolveEpisodeId(item.id, season, episode) ?: return@withContext emptyList()
            } else {
                item.id
            }
            val subs = getSubtitles(item.copy(id = targetItemId), 0, 0)
            val headers = mapOf("X-Emby-Token" to accessToken)

            listOf(
                StreamSource(
                    id = "${id}_direct_$targetItemId",
                    providerId = id,
                    providerName = name,
                    title = "$name · Direct Play",
                    description = "Original quality stream from Jellyfin server",
                    url = buildDirectPlayUrl(targetItemId),
                    headers = headers,
                    qualityTag = "Direct",
                    isHls = false,
                    isDirectPlayable = true,
                    externalSubtitles = subs,
                ),
                StreamSource(
                    id = "${id}_hls_$targetItemId",
                    providerId = id,
                    providerName = name,
                    title = "$name · HLS Adaptive",
                    description = "Adaptive HLS stream (compatible with AirPlay & PiP)",
                    url = buildHlsUrl(targetItemId),
                    headers = headers,
                    qualityTag = "HLS",
                    isHls = true,
                    isDirectPlayable = true,
                    externalSubtitles = subs,
                ),
            )
        }

    override suspend fun getSubtitles(
        item: MediaItem,
        season: Int,
        episode: Int,
    ): List<SubtitleTrackOption> = withContext(Dispatchers.Default) {
        if (item.sourceId != id || accessToken.isBlank() || userId.isBlank()) return@withContext emptyList()
        val targetId = if (item.type == MediaType.SERIES && season > 0 && episode > 0) {
            resolveEpisodeId(item.id, season, episode) ?: item.id
        } else {
            item.id
        }
        val body = authedGet("$baseUrl/Items/$targetId/PlaybackInfo?UserId=$userId") ?: return@withContext emptyList()
        parsePlaybackInfoSubtitles(body, targetId)
    }

    fun buildDirectPlayUrl(itemId: String): String =
        "$baseUrl/Videos/$itemId/stream?static=true&api_key=${urlEncode(accessToken)}"

    fun buildHlsUrl(itemId: String): String =
        "$baseUrl/Videos/$itemId/master.m3u8?MediaSourceId=$itemId&api_key=${urlEncode(accessToken)}&VideoCodec=h264,hevc&AudioCodec=aac,mp3,ac3,eac3"

    private suspend fun fetchItems(
        mediaType: MediaType,
        limit: Int,
        startIndex: Int = 0,
        genre: String? = null,
    ): List<MediaItem> {
        val typeStr = if (mediaType == MediaType.SERIES) "Series" else "Movie"
        val genreParam = if (!genre.isNullOrBlank()) "&Genres=${urlEncode(genre)}" else ""
        val url = "$baseUrl/Users/$userId/Items?IncludeItemTypes=$typeStr&Recursive=true" +
            "&SortBy=DateCreated,SortName&SortOrder=Descending" +
            "&Fields=Overview,Genres,ProviderIds,RunTimeTicks&StartIndex=$startIndex&Limit=$limit$genreParam"
        val body = authedGet(url) ?: return emptyList()
        return parseItemsResponse(body)
    }

    private suspend fun fetchSeasonsAndEpisodes(seriesId: String): List<Season> {
        val epBody = authedGet("$baseUrl/Shows/$seriesId/Episodes?UserId=$userId&Fields=Overview,RunTimeTicks")
            ?: return emptyList()
        val obj = try {
            json.parseToJsonElement(epBody).jsonObject
        } catch (_: Throwable) {
            return emptyList()
        }
        val arr = obj["Items"]?.jsonArray ?: return emptyList()
        val bySeason = LinkedHashMap<Int, MutableList<Episode>>()
        for (el in arr) {
            val e = el.jsonObject
            val epId = e["Id"]?.jsonPrimitive?.contentOrNull ?: continue
            val sNum = e["ParentIndexNumber"]?.jsonPrimitive?.intOrNull ?: 1
            val eNum = e["IndexNumber"]?.jsonPrimitive?.intOrNull ?: 1
            val epTitle = e["Name"]?.jsonPrimitive?.contentOrNull ?: "Episode $eNum"
            val ticks = e["RunTimeTicks"]?.jsonPrimitive?.longOrNull ?: 0L
            val runtimeMin = if (ticks > 0L) (ticks / 600_000_000L).toInt() else null
            val thumb = "$baseUrl/Items/$epId/Images/Primary?maxWidth=640&quality=85"
            bySeason.getOrPut(sNum) { ArrayList() }.add(
                Episode(
                    id = epId,
                    season = sNum,
                    episode = eNum,
                    title = epTitle,
                    overview = e["Overview"]?.jsonPrimitive?.contentOrNull ?: "",
                    thumbnailUrl = thumb,
                    released = e["PremiereDate"]?.jsonPrimitive?.contentOrNull?.take(10),
                    runtimeMinutes = runtimeMin,
                ),
            )
        }
        return bySeason.entries.sortedBy { it.key }.map { (sNum, eps) ->
            Season(number = sNum, name = "Season $sNum", episodes = eps.sortedBy { it.episode })
        }
    }

    private suspend fun resolveEpisodeId(seriesId: String, season: Int, episode: Int): String? {
        val seasons = fetchSeasonsAndEpisodes(seriesId)
        return seasons.firstOrNull { it.number == season }
            ?.episodes?.firstOrNull { it.episode == episode }?.id
    }

    internal fun parseItemsResponse(body: String): List<MediaItem> = try {
        val obj = json.parseToJsonElement(body).jsonObject
        val items = obj["Items"]?.jsonArray ?: return emptyList()
        items.mapNotNull { parseJellyfinItem(it.jsonObject) }
    } catch (_: Throwable) {
        emptyList()
    }

    private fun parseJellyfinItem(obj: JsonObject): MediaItem? {
        val itemId = obj["Id"]?.jsonPrimitive?.contentOrNull ?: return null
        val title = obj["Name"]?.jsonPrimitive?.contentOrNull ?: return null
        val rawType = obj["Type"]?.jsonPrimitive?.contentOrNull ?: "Movie"
        val mediaType = if (rawType.equals("Series", ignoreCase = true)) MediaType.SERIES else MediaType.MOVIE
        val providerIds = obj["ProviderIds"]?.jsonObject
        val imdbId = providerIds?.get("Imdb")?.jsonPrimitive?.contentOrNull
        val tmdbId = providerIds?.get("Tmdb")?.jsonPrimitive?.contentOrNull
        val ticks = obj["RunTimeTicks"]?.jsonPrimitive?.longOrNull ?: 0L
        val runtime = if (ticks > 0L) (ticks / 600_000_000L).toInt() else null
        val genres = obj["Genres"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()

        return MediaItem(
            id = itemId,
            sourceId = id,
            type = mediaType,
            title = title,
            year = obj["ProductionYear"]?.jsonPrimitive?.intOrNull,
            rating = obj["CommunityRating"]?.jsonPrimitive?.doubleOrNull,
            posterUrl = "$baseUrl/Items/$itemId/Images/Primary?maxWidth=480&quality=90",
            backdropUrl = "$baseUrl/Items/$itemId/Images/Backdrop/0?maxWidth=1920&quality=85",
            overview = obj["Overview"]?.jsonPrimitive?.contentOrNull ?: "",
            genres = genres,
            imdbId = imdbId,
            tmdbId = tmdbId,
            runtimeMinutes = runtime,
        )
    }

    internal fun parsePlaybackInfoSubtitles(body: String, itemId: String): List<SubtitleTrackOption> = try {
        val obj = json.parseToJsonElement(body).jsonObject
        val sources = obj["MediaSources"]?.jsonArray ?: return emptyList()
        val first = sources.firstOrNull()?.jsonObject ?: return emptyList()
        val mediaSourceId = first["Id"]?.jsonPrimitive?.contentOrNull ?: itemId
        val streams = first["MediaStreams"]?.jsonArray ?: return emptyList()
        streams.mapNotNull { el ->
            val st = el.jsonObject
            if (st["Type"]?.jsonPrimitive?.contentOrNull != "Subtitle") return@mapNotNull null
            val index = st["Index"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val lang = st["Language"]?.jsonPrimitive?.contentOrNull ?: "und"
            val rawTitle = st["DisplayTitle"]?.jsonPrimitive?.contentOrNull
                ?: st["Title"]?.jsonPrimitive?.contentOrNull
                ?: lang.uppercase()
            if (!SubtitleLanguageFilter.isAllowedSubtitleLanguage(language = lang, label = rawTitle)) {
                return@mapNotNull null
            }
            val isForced = st["IsForced"]?.jsonPrimitive?.booleanOrNull == true
            val isSdh = st["IsHearingImpaired"]?.jsonPrimitive?.booleanOrNull == true
            var title = rawTitle
            if (isForced && !title.contains("forced", ignoreCase = true)) title = "$title (Forced)"
            if (isSdh && !title.contains("sdh", ignoreCase = true) && !title.contains("cc", ignoreCase = true)) {
                title = "$title (SDH)"
            }
            val url = "$baseUrl/Videos/$itemId/$mediaSourceId/Subtitles/$index/Stream.vtt?api_key=${urlEncode(accessToken)}"
            SubtitleTrackOption(
                id = "${id}_jfsub_$index",
                language = lang,
                label = title,
                url = url,
                mimeType = "text/vtt",
            )
        }
    } catch (_: Throwable) {
        emptyList()
    }

    private suspend fun authedGet(url: String): String? = try {
        val resp = http.get(url) {
            header("Accept", "application/json")
            header("X-Emby-Token", accessToken)
            header("X-Emby-Authorization", authHeaderValue(deviceId, accessToken))
        }
        if (resp.status.isSuccess()) resp.bodyAsText() else null
    } catch (_: Throwable) {
        null
    }

    companion object {
        private val authJson = Json { ignoreUnknownKeys = true }

        fun authHeaderValue(deviceId: String, token: String? = null): String {
            val base = "MediaBrowser Client=\"CouchPlay\", Device=\"CouchPlay\", DeviceId=\"$deviceId\", Version=\"0.1.0\""
            return if (!token.isNullOrBlank()) "$base, Token=\"$token\"" else base
        }

        suspend fun authenticate(
            rawBaseUrl: String,
            username: String,
            password: String,
            deviceId: String = "couchplay-device",
            http: HttpClient = createPlatformHttpClient(),
        ): AuthResult = withContext(Dispatchers.Default) {
            val cleanUrl = rawBaseUrl.trim().trimEnd('/')
            if (cleanUrl.isEmpty() || username.isBlank()) {
                return@withContext AuthResult(false, error = "Server URL and username are required")
            }
            val payload = buildJsonObject {
                put("Username", username.trim())
                put("Pw", password)
            }.toString()
            return@withContext try {
                val resp = http.post("$cleanUrl/Users/AuthenticateByName") {
                    contentType(ContentType.Application.Json)
                    header("Accept", "application/json")
                    header("X-Emby-Authorization", authHeaderValue(deviceId))
                    setBody(payload)
                }
                val body = resp.bodyAsText()
                if (!resp.status.isSuccess()) {
                    return@withContext AuthResult(false, error = "HTTP ${resp.status.value} from Jellyfin")
                }
                val obj = authJson.parseToJsonElement(body).jsonObject
                val token = obj["AccessToken"]?.jsonPrimitive?.contentOrNull ?: ""
                val uid = obj["User"]?.jsonObject?.get("Id")?.jsonPrimitive?.contentOrNull ?: ""
                if (token.isNotEmpty() && uid.isNotEmpty()) {
                    AuthResult(true, userId = uid, accessToken = token)
                } else {
                    AuthResult(false, error = "Missing token or user ID in Jellyfin response")
                }
            } catch (t: Throwable) {
                AuthResult(false, error = t.message ?: "Connection failed")
            }
        }
    }
}
