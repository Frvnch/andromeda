package dev.couchplay.shared.data.sources

import dev.couchplay.shared.model.MediaType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JellyfinProviderTest {
    private val provider = JellyfinProvider(
        id = "src_jf",
        name = "Home Jellyfin",
        rawBaseUrl = "http://192.168.0.50:8096/",
        userId = "user123",
        accessToken = "tok_secret",
    )

    @Test
    fun buildsProperAuthHeaderAndUrls() {
        val header = JellyfinProvider.authHeaderValue("dev1", "tok123")
        assertTrue(header.contains("Client=\"CouchPlay\""))
        assertTrue(header.contains("Token=\"tok123\""))

        assertEquals(
            "http://192.168.0.50:8096/Videos/item99/stream?static=true&api_key=tok_secret",
            provider.buildDirectPlayUrl("item99"),
        )
        assertTrue(provider.buildHlsUrl("item99").contains("/Videos/item99/master.m3u8?"))
    }

    @Test
    fun parsesItemsAndPlaybackInfoSubtitles() {
        val itemsJson = """
            {
              "Items": [
                {
                  "Id": "jf_m1",
                  "Name": "Blade Runner 2049",
                  "Type": "Movie",
                  "ProductionYear": 2017,
                  "CommunityRating": 8.0,
                  "RunTimeTicks": 98400000000,
                  "ProviderIds": {"Imdb": "tt1856101", "Tmdb": "335984"},
                  "Genres": ["Sci-Fi", "Drama"]
                }
              ]
            }
        """.trimIndent()
        val items = provider.parseItemsResponse(itemsJson)
        assertEquals(1, items.size)
        assertEquals(MediaType.MOVIE, items[0].type)
        assertEquals("tt1856101", items[0].imdbId)
        assertEquals(164, items[0].runtimeMinutes)

        val playbackJson = """
            {
              "MediaSources": [
                {
                  "Id": "ms_1",
                  "MediaStreams": [
                    {"Type": "Audio", "Index": 1, "Language": "eng"},
                    {"Type": "Subtitle", "Index": 2, "Language": "eng", "DisplayTitle": "English (SRT)"}
                  ]
                }
              ]
            }
        """.trimIndent()
        val subs = provider.parsePlaybackInfoSubtitles(playbackJson, "jf_m1")
        assertEquals(1, subs.size)
        assertEquals("English (SRT)", subs[0].label)
        assertTrue(subs[0].url.contains("/Videos/jf_m1/ms_1/Subtitles/2/Stream.vtt"))
    }
}
