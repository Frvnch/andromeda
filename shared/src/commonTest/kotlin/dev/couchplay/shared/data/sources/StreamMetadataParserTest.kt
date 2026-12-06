package dev.couchplay.shared.data.sources

import dev.couchplay.shared.model.ContentCategory
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.UserPreferences
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StreamMetadataParserTest {

    @Test
    fun parsesTorBoxMetadataStripsNoiseAndDetectsForcedSubtitles() {
        val raw = StreamSource(
            id = "s1",
            providerId = "tb",
            providerName = "TorBox · Torrentio",
            title = "[TB+] Torrentio 4K",
            description = "Dune.Part.Two.2024.2160p.WEB-DL.x265.HEVC.REMUX.DV.HDR10+.Atmos.7.1.MULTI.EN.FR.Forced.Subtitles-SPARKS.mkv\n👤 142 💾 18.4 GB",
            url = "https://store-01.torbox.app/dl/1",
        )
        val parsed = StreamMetadataParser.enrichStream(raw, 0)
        assertTrue(parsed.isCached)
        assertEquals("4K", parsed.qualityTag)
        assertEquals("18.4 GB", parsed.sizeTag)
        assertEquals("Multi", parsed.audioLanguage)
        assertEquals("Atmos", parsed.audioChannels)
        assertEquals("DV · HDR10+", parsed.hdrTag)
        assertEquals("Forced EN/FR", parsed.forcedSubtitlesLabel)
        assertTrue(parsed.hasSubtitles)
        // Seeders hidden for cached streams
        assertNull(parsed.seeders)
        // Raw torrent filename, release group & noisy codec stripped
        assertEquals("", parsed.codecTag)
        assertFalse(parsed.description.contains("SPARKS"))
        assertFalse(parsed.description.contains("x265"))
        assertFalse(parsed.description.contains("REMUX"))
    }

    @Test
    fun showsSeedersOnlyForUncachedStreamsAndDeduplicatesQualityVariants() {
        val cached4k = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "c4k",
                providerId = "tb",
                providerName = "TorBox · Torrentio",
                title = "⚡ TB+ 4K",
                description = "Movie.2024.2160p.EN.5.1.12.0 GB",
                url = "https://cdn.torbox.app/4k",
            ),
            0,
        )
        val cached1080 = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "c1080",
                providerId = "tb",
                providerName = "TorBox · Torrentio",
                title = "⚡ TB+ 1080p",
                description = "Movie.2024.1080p.EN.5.1.4.2 GB",
                url = "https://cdn.torbox.app/1080",
            ),
            1,
        )
        val uncached720 = StreamMetadataParser.enrichStream(
            StreamSource(
                id = "u720",
                providerId = "tb",
                providerName = "Torrentio",
                title = "720p",
                description = "Movie.2024.720p.YTS 👤 88 💾 1.4 GB",
                url = "https://cdn.torbox.app/720",
            ),
            2,
        )

        assertEquals(88, uncached720.seeders)

        val groups = StreamMetadataParser.groupStreamsByServer(listOf(cached4k, cached1080, uncached720))
        // 4K and 1080p cached variants collapse into 1 server group; uncached stays separate
        assertEquals(2, groups.size)
        assertEquals(listOf("4K", "1080p"), groups[0].availableQualities)
        assertEquals("c1080", groups[0].bestVariantFor("1080p").id)
        assertEquals("c4k", groups[0].bestVariantFor("4K").id)
        assertEquals("c1080", groups[0].bestVariantFor("720p").id) // falls back cleanly
    }

    @Test
    fun enforcesStrictAnimationAndCategoryFiltering() {
        val pixarMovie = MediaItem(
            id = "m1",
            sourceId = "tmdb",
            type = MediaType.MOVIE,
            title = "Inside Out 2",
            genres = listOf("Animation", "Family"),
        )
        val liveActionMovie = MediaItem(
            id = "m2",
            sourceId = "tmdb",
            type = MediaType.MOVIE,
            title = "Dune: Part Two",
            genres = listOf("Science Fiction", "Adventure"),
        )
        val docItem = MediaItem(
            id = "d1",
            sourceId = "tmdb",
            type = MediaType.MOVIE,
            title = "Planet Earth",
            genres = listOf("Documentary"),
            isDocumentary = true,
        )
        val prefsNoAnimNoDoc = UserPreferences(
            enabledCategories = setOf(ContentCategory.MOVIES, ContentCategory.TV_SERIES),
        )
        val filtered = TmdbCatalogProvider.filterByPreferences(
            listOf(pixarMovie, liveActionMovie, docItem),
            prefsNoAnimNoDoc,
        )
        assertEquals(listOf("m2"), filtered.map { it.id })
    }
}
