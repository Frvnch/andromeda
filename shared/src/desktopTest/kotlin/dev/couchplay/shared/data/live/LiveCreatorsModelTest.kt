package dev.couchplay.shared.data.live

import dev.couchplay.shared.model.LiveChannel
import dev.couchplay.shared.model.LiveSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LiveCreatorsModelTest {

    @Test
    fun newLibraryAndFinalRemovalStayEmpty() {
        val empty = LiveCreatorsModel.emptyLibrary()
        assertTrue(LiveCreatorsModel.effectiveChannels(empty).isEmpty())
        val saved = LiveCreatorsModel.addOrMergeChannel(empty, "NASASpaceflight",
            mapOf("youtube" to LiveSource("youtube", channel = "@NASASpaceflight")), 10)
        val row = saved.creators.single()
        val hidden = LiveCreatorsModel.setChannelHidden(saved, row, true, 11)
        val configured = LiveCreatorsModel.setSourceDefaults(hidden, row.id, "youtube", "youtube", 12)
        val removed = LiveCreatorsModel.removeChannel(configured, row, 10)
        assertEquals(empty.copy(updatedAtMs = 13), removed)
        assertEquals(removed, LiveCreatorsModel.removeChannel(removed, row, 20))
        val duplicate = row.copy(id = "another")
        assertEquals(listOf(duplicate), LiveCreatorsModel.removeChannel(
            saved.copy(creators = listOf(row, duplicate)), row, 13).creators)
    }


    @Test
    fun parsesTwitchKickAndYouTubeUrlsAndHandles() {
        assertEquals(
            LiveSource("twitch", channel = "xqc"),
            LiveCreatorsModel.parseSource("https://www.twitch.tv/xQc"),
        )
        assertEquals(
            LiveSource("kick", channel = "xqc"),
            LiveCreatorsModel.parseSource("kick.com/xQc"),
        )
        assertEquals(
            LiveSource("twitch", channel = "shroud"),
            LiveCreatorsModel.parseSource("@shroud", expectedPlatform = "twitch"),
        )
        assertEquals(
            LiveSource("youtube", channel = "@NASASpaceflight"),
            LiveCreatorsModel.parseSource("https://www.youtube.com/@NASASpaceflight/live"),
        )
        assertEquals(
            LiveSource("youtube", video = "dQw4w9WgXcQ"),
            LiveCreatorsModel.parseSource("https://youtu.be/dQw4w9WgXcQ"),
        )
        assertNull(LiveCreatorsModel.parseSource("https://www.twitch.tv/settings"))
        assertNull(LiveCreatorsModel.parseSource("https://evil.example/xqc"))
    }

    @Test
    fun autoGroupsMatchingHandlesAndRespectsHiddenAndDefaults() {
        var lib = LiveCreatorsModel.emptyLibrary(100L)
        lib = LiveCreatorsModel.addOrMergeChannel(
            library = lib,
            name = "xQc",
            sources = mapOf("twitch" to LiveSource("twitch", channel = "xqc")),
            nowMs = 200L,
        )
        lib = LiveCreatorsModel.addOrMergeChannel(
            library = lib,
            name = "xQc",
            sources = mapOf("kick" to LiveSource("kick", channel = "xqc")),
            nowMs = 300L,
        )

        val grouped = LiveCreatorsModel.effectiveChannels(lib)
        assertEquals(1, grouped.size)
        assertEquals(setOf("twitch", "kick"), grouped.first().sources.keys)
        // Twitch is default chat when linked, even when watching Kick
        assertEquals(
            "twitch",
            LiveCreatorsModel.resolveDefaultChatPlatform(grouped.first(), lib, watchingPlatform = "kick"),
        )

        val removedGroup = LiveCreatorsModel.removeChannel(lib, grouped.single(), 350L)
        assertTrue(removedGroup.creators.isEmpty())

        val separated = LiveCreatorsModel.separateGroup(lib, grouped.first(), nowMs = 400L)
        assertEquals(2, LiveCreatorsModel.effectiveChannels(separated).size)

        val hidden = LiveCreatorsModel.setChannelHidden(lib, grouped.first(), hidden = true, nowMs = 500L)
        assertTrue(LiveCreatorsModel.effectiveChannels(hidden).isEmpty())
        assertEquals(1, LiveCreatorsModel.effectiveChannels(hidden, includeHidden = true).size)
    }

    @Test
    fun parsesTwitchAndYouTubeStreamsMetadataHtml() {
        val provider = LiveCreatorsMetadataProvider()
        val twitchHtml = """
            <html><head>
            <meta property="og:title" content="xQc - Twitch" />
            <meta property="og:description" content="BIG STREAMS TODAY | Streaming Just Chatting." />
            <meta property="og:image" content="https://static-cdn.jtvnw.net/jtv_user_pictures/xqc.png" />
            <script type="application/ld+json">
            {"@type":"BroadcastEvent","isLiveBroadcast":true,"startDate":"2026-12-22T01:00:00Z"}
            </script>
            </head></html>
        """.trimIndent()
        val parsed = provider.parseHtmlMetadata(twitchHtml, "twitch")
        assertTrue(parsed.isLive)
        assertEquals("xQc", parsed.name)
        assertEquals("BIG STREAMS TODAY", parsed.title)
        assertEquals("Just Chatting", parsed.category)
        assertEquals("https://static-cdn.jtvnw.net/jtv_user_pictures/xqc.png", parsed.avatar)

        val ytGridHtml = """
            <script>var ytInitialData = {
              "contents":{"twoColumnBrowseResultsRenderer":{"tabs":[
                {"tabRenderer":{"selected":true,"content":{"richGridRenderer":{"contents":[
                  {"richItemRenderer":{"content":{"lockupViewModel":{
                    "contentId":"abc12345678",
                    "contentImage":{"thumbnailViewModel":{
                      "image":{"sources":[{"url":"https://i9.ytimg.com/vi/abc12345678/hqdefault_live.jpg"}]},
                      "overlays":[{"thumbnailBottomOverlayViewModel":{"badges":[{"thumbnailBadgeViewModel":{"badgeStyle":"THUMBNAIL_OVERLAY_BADGE_STYLE_LIVE"}}]}}]
                    }},
                    "metadata":{"lockupMetadataViewModel":{"title":{"content":"Starbase Live"},"metadata":{"contentMetadataViewModel":{"metadataRows":[{"metadataParts":[{"text":{"content":"18K watching"}}]}]}}}}
                  }}}},
                  {"richItemRenderer":{"content":{"lockupViewModel":{
                    "contentId":"xyz98765432",
                    "contentImage":{"thumbnailViewModel":{
                      "image":{"sources":[{"url":"https://i.ytimg.com/vi/xyz98765432/hqdefault.jpg"}]},
                      "overlays":[{"thumbnailBottomOverlayViewModel":{"badges":[{"thumbnailBadgeViewModel":{"badgeStyle":"THUMBNAIL_OVERLAY_BADGE_STYLE_LIVE"}}]}}]
                    }},
                    "metadata":{"lockupMetadataViewModel":{"title":{"content":"Space Coast Live"}}}
                  }}}}
                ]}}}}
              ]}}};</script>
        """.trimIndent()
        val streams = provider.parseYouTubeStreamsGrid(ytGridHtml)
        assertEquals(2, streams.size)
        assertEquals("abc12345678", streams[0].videoId)
        assertEquals("Starbase Live", streams[0].title)
        assertEquals("https://i9.ytimg.com/vi/abc12345678/hqdefault_live.jpg", streams[0].thumbnail)
        assertEquals(18_000, streams[0].viewers)
        assertEquals("xyz98765432", streams[1].videoId)
        assertEquals("Space Coast Live", streams[1].title)

        val ytOfflineHtml = """
            <html><head>
            <meta property="og:title" content="MrBeast" />
            <meta property="og:image" content="https://yt3.googleusercontent.com/avatar123=s900" />
            </head></html>
        """.trimIndent()
        val ytOffline = provider.parseHtmlMetadata(ytOfflineHtml, "youtube")
        assertFalse(ytOffline.isLive)
        assertEquals("MrBeast", ytOffline.name)
        assertEquals("https://yt3.googleusercontent.com/avatar123=s900", ytOffline.avatar)
        assertNull(ytOffline.thumbnail)

        val kickJson = """
            {"slug":"xqc","user":{"username":"xQc","profile_pic":"https://files.kick.com/images/user/xqc.webp"},
            "livestream":{"is_live":true,"session_title":"KICK LIVE","viewer_count":42100,
            "thumbnail":{"url":"https://images.kick.com/video_thumbnails/live.webp"},
            "categories":[{"name":"Just Chatting"}]}}
        """.trimIndent()
        val kick = provider.parseKickApiJson(kickJson, LiveSource("kick", channel = "xqc"))
        assertNotNull(kick)
        assertTrue(kick.isLive)
        assertEquals(42100, kick.viewers)
        assertEquals("KICK LIVE", kick.title)
        assertFalse(LiveCreatorsModel.formatViewerCount(kick.viewers).isEmpty())

        val kickNoThumbJson = """
            {"id":668,"slug":"xqc","user":{"username":"xQc","profile_pic":null},
            "livestream":{"is_live":true,"session_title":"KICK LIVE","viewer_count":15000,"thumbnail":null}}
        """.trimIndent()
        val kickNoThumb = provider.parseKickApiJson(kickNoThumbJson, LiveSource("kick", channel = "xqc"))
        assertNotNull(kickNoThumb)
        assertEquals("https://web.kick.com/api/v1/channels/668/thumbnail.jpeg?height=360", kickNoThumb.thumbnail)
        assertNull(kickNoThumb.avatar)
    }
}
