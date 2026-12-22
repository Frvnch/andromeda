package dev.couchplay.shared.data.sources

import dev.couchplay.shared.ui.screens.selectHeroBackdrop
import dev.couchplay.shared.ui.screens.visibleLogoBounds
import androidx.compose.ui.unit.IntRect
import kotlin.test.Test
import kotlin.test.assertEquals

class HeroGalleryTest {
    @Test fun visibleBoundsIgnoreTransparentMarginsAndRetainEdgePixels() {
        val pixels = IntArray(24)
        assertEquals(null, visibleLogoBounds(pixels, 6, 4))
        pixels[8] = -1
        pixels[23] = -1
        pixels[0] = 0x02000000
        assertEquals(IntRect(2, 1, 6, 4), visibleLogoBounds(pixels, 6, 4))
    }

    @Test fun filtersAndCapsRankedArtwork() {
        fun art(id: Int, width: Int = 1920, height: Int = 1080, language: String = "null") =
            """{"file_path":"/$id.jpg","width":$width,"height":$height,"iso_639_1":$language}"""
        val images = listOf(art(0, 1280, 720), art(0, 1920, 1920), art(0, language = "\"en\""),
            art(1, 3840, 2160)) + (1..8).map { art(it) }
        val urls = parseHeroBackdrops("""{"backdrops":[${images.joinToString()}]}""")
        assertEquals((1..6).map { "https://image.tmdb.org/t/p/original/$it.jpg" }, urls)
    }

    @Test fun rotatesBeforeRepeatingAndHandlesMissingArt() {
        val gallery = listOf("b", "a", "c")
        assertEquals(gallery + gallery, (0..5).map { selectHeroBackdrop(gallery, it, "default") })
        assertEquals("default", selectHeroBackdrop(parseHeroBackdrops("{}"), 1, "default"))
        assertEquals("default", selectHeroBackdrop(null, 2, "default"))
    }
}
