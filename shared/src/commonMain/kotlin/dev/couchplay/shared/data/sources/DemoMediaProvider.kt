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
import dev.couchplay.shared.model.SubtitleTrackOption

class DemoMediaProvider(
    override val id: String = "src_demo",
    override val name: String = "Demo Showcase (Playable)",
) : MediaSourceProvider {

    override val type: SourceType = SourceType.DEMO
    override val capabilities: Set<SourceCapability> = setOf(
        SourceCapability.CATALOG,
        SourceCapability.SEARCH,
        SourceCapability.META,
        SourceCapability.STREAMS,
        SourceCapability.SUBTITLES,
    )

    private val demoMovies = listOf(
        MediaItem(
            id = "demo_bbb",
            sourceId = id,
            type = MediaType.MOVIE,
            title = "Big Buck Bunny",
            year = 2008,
            rating = 8.2,
            posterUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/c/c5/Big_buck_bunny_poster_big.jpg/640px-Big_buck_bunny_poster_big.jpg",
            backdropUrl = "https://peach.blender.org/wp-content/uploads/title_anouncement.jpg?x11217",
            overview = "A gentle giant rabbit's peaceful morning is disrupted by three mischievous rodents—leading to a hilariously oversized payback.",
            genres = listOf("Animation", "Comedy", "Short"),
            imdbId = "tt1254207",
            runtimeMinutes = 10,
        ),
        MediaItem(
            id = "demo_tos",
            sourceId = id,
            type = MediaType.MOVIE,
            title = "Tears of Steel",
            year = 2012,
            rating = 7.9,
            posterUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/7/70/Tears_of_Steel_poster.jpg/640px-Tears_of_Steel_poster.jpg",
            backdropUrl = "https://mango.blender.org/wp-content/uploads/2013/05/01_thom_celia_bridge.jpg",
            overview = "In a dystopian future Amsterdam, a group of warriors and scientists gather at the Oude Kerk to stage a desperate stand against destructive robots.",
            genres = listOf("Sci-Fi", "Action", "Short"),
            imdbId = "tt2285752",
            runtimeMinutes = 12,
        ),
    )

    private val demoSeriesItem = MediaItem(
        id = "demo_blender_series",
        sourceId = id,
        type = MediaType.SERIES,
        title = "Blender Open Cinema",
        year = 2012,
        rating = 8.4,
        posterUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/c/c5/Big_buck_bunny_poster_big.jpg/640px-Big_buck_bunny_poster_big.jpg",
        backdropUrl = "https://mango.blender.org/wp-content/uploads/2013/05/01_thom_celia_bridge.jpg",
        overview = "Multi-episode HLS showcase to test Audio & Subtitle track switching, Resume Progress, AirPlay/PiP, and Auto-Play Next Episode countdowns.",
        genres = listOf("Showcase", "Animation", "Sci-Fi"),
        runtimeMinutes = 12,
    )

    private val demoEpisodes = listOf(
        Episode(
            id = "demo_ep_1",
            season = 1,
            episode = 1,
            title = "Big Buck Bunny (1080p HLS)",
            overview = "Episode 1 — Adaptive 1080p HLS stream via Mux to test playback speed, scrub preview, AirPlay, and PiP.",
            thumbnailUrl = "https://peach.blender.org/wp-content/uploads/title_anouncement.jpg?x11217",
            released = "2008-04-10",
            runtimeMinutes = 10,
        ),
        Episode(
            id = "demo_ep_2",
            season = 1,
            episode = 2,
            title = "Angel One (6 Audio + 4 Subtitle Tracks)",
            overview = "Episode 2 — Multi-language HLS reference stream with English/French/German/Spanish/Italian audio and WebVTT subtitles.",
            thumbnailUrl = "https://images.metahub.space/background/medium/tt1254207/img",
            released = "2010-09-27",
            runtimeMinutes = 1,
        ),
        Episode(
            id = "demo_ep_3",
            season = 1,
            episode = 3,
            title = "Tears of Steel (HD HLS)",
            overview = "Episode 3 — Adaptive HD HLS stream via Unified Streaming.",
            thumbnailUrl = "https://mango.blender.org/wp-content/uploads/2013/05/01_thom_celia_bridge.jpg",
            released = "2012-09-26",
            runtimeMinutes = 12,
        ),
    )

    override suspend fun getCatalogRows(): List<CatalogRow> = listOf(
        CatalogRow(
            id = "${id}_showcase",
            title = "Playable Demo Showcase",
            sourceId = id,
            items = demoMovies + demoSeriesItem,
        ),
    )

    override suspend fun getCatalogPage(
        catalogId: String,
        mediaType: MediaType,
        genre: String?,
        skip: Int,
    ): List<MediaItem> = if (skip > 0) emptyList() else when (mediaType) {
        MediaType.MOVIE -> demoMovies
        MediaType.SERIES -> listOf(demoSeriesItem)
    }

    override suspend fun search(query: String, mediaType: MediaType?): List<MediaItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return (demoMovies + demoSeriesItem).filter {
            (mediaType == null || it.type == mediaType) &&
                (it.title.lowercase().contains(q) || it.overview.lowercase().contains(q))
        }
    }

    override suspend fun getDetail(item: MediaItem): MediaDetail? {
        val isDemo = item.sourceId == id || item.id.startsWith("demo_") ||
            item.imdbId == "tt1254207" || item.imdbId == "tt2285752"
        if (!isDemo) return null
        return if (item.type == MediaType.SERIES) {
            MediaDetail(
                item = demoSeriesItem,
                seasons = listOf(Season(1, "Season 1", demoEpisodes)),
                cast = listOf("Blender Studio", "Open Movie Team"),
                director = "Ton Roosendaal",
            )
        } else {
            MediaDetail(
                item = demoMovies.firstOrNull { it.id == item.id || it.imdbId == item.imdbId } ?: item,
                cast = listOf("Blender Studio"),
            )
        }
    }

    override suspend fun getStreams(item: MediaItem, season: Int, episode: Int): List<StreamSource> {
        val target = when {
            item.id == "demo_bbb" || item.imdbId == "tt1254207" ||
                (item.id == "demo_blender_series" && episode <= 1) -> Triple(
                "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
                "1080p",
                "HLS · H.264",
            )
            item.id == "demo_blender_series" && episode == 2 -> Triple(
                "https://storage.googleapis.com/shaka-demo-assets/angel-one-hls/hls.m3u8",
                "1080p Multi-Track",
                "HLS · 6 Audio · 4 Subs",
            )
            item.id == "demo_tos" || item.imdbId == "tt2285752" ||
                (item.id == "demo_blender_series" && episode >= 3) -> Triple(
                "https://demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.m3u8",
                "HD",
                "HLS · H.264",
            )
            else -> return emptyList()
        }

        return listOf(
            StreamSource(
                id = "${id}_stream_${item.id}_${season}_$episode",
                providerId = id,
                providerName = "Demo Showcase",
                title = "Demo Stream · ${target.second}",
                description = "Live open-source HTTPS adaptive HLS stream (native AirPlay, PiP & track switching)",
                url = target.first,
                qualityTag = target.second,
                codecTag = target.third,
                isHls = true,
                isDirectPlayable = true,
            ),
        )
    }

    override suspend fun getSubtitles(
        item: MediaItem,
        season: Int,
        episode: Int,
    ): List<SubtitleTrackOption> = emptyList()
}
