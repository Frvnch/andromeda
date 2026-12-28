package dev.couchplay.shared.data.update

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PostUpdateCarouselTest {
    @Test
    fun bundledPanelsAreScopedToTheInstalledBuildAndTheBuildsSkipped() = runTest {
        val bundled = assertNotNull(readBundledReleaseManifest())
        val latest = bundled.versionCode
        val normal = assertNotNull(installedReleaseCarousel(bundled, bundled.version, latest, latest - 1, false))
        val authored = bundled.slides.filter { it.introducedVersionCode == latest }
        assertTrue(normal.slides.isNotEmpty())
        assertTrue(normal.slides.all { it.introducedVersionCode == latest })
        if (authored.isNotEmpty()) assertEquals(authored.map { it.id }, normal.slides.map { it.id })
        val skipped = assertNotNull(installedReleaseCarousel(bundled, bundled.version, latest, 22, false))
        assertTrue(skipped.slides.size > normal.slides.size)
        assertTrue(skipped.slides.any { it.optInFeatureKey == "hide_ip" })
        assertTrue(skipped.slides.any { it.optInFeatureKey == "show_live_tab" })
        assertEquals(skipped.slides.map { it.introducedVersionCode }.sorted(), skipped.slides.map { it.introducedVersionCode })
        val afterLive = assertNotNull(installedReleaseCarousel(bundled, bundled.version, latest, 24, false))
        assertFalse(afterLive.slides.any { it.optInFeatureKey == "show_live_tab" })
        assertNull(installedReleaseCarousel(bundled, bundled.version, latest, latest, false))
        assertNull(installedReleaseCarousel(bundled, bundled.version, latest - 1, 22, false))
    }

    @Test
    fun previewAndUnknownBaselineShowCurrentNotesWhenThisBuildHasNoNewCustomPanels() {
        val release = ReleaseManifest(
            version = "2.0.0",
            versionCode = 30,
            slides = listOf(ReleaseFeatureSlide(id = "older", titleEn = "Old feature", introducedVersionCode = 28)),
            changes = listOf(ReleaseChangeItem(category = "ui", en = "Sharper calendar text")),
        )
        for (preview in listOf(false, true)) {
            val previous = if (preview) 28 else 0
            val resolved = assertNotNull(installedReleaseCarousel(release, "2.0.0", 30, previous, false, preview))
            assertTrue(resolved.slides.isNotEmpty())
            assertTrue(resolved.slides.all { it.introducedVersionCode == 30 })
        }
    }
    @Test
    fun skippedNotesOnlyReleasesStillHaveTheirOwnPanels() {
        val change = ReleaseChangeItem(category = "ui", en = "Layout improvements")
        val release = ReleaseManifest(version = "2.0.0", versionCode = 30, changes = listOf(change),
            carouselHistory = listOf(
                ReleaseCarouselSummary(version = "1.9.0", versionCode = 29, changes = listOf(change)),
            ))
        val carousel = assertNotNull(installedReleaseCarousel(release, "2.0.0", 30, 28, false))
        assertEquals(listOf(29, 30), carousel.slides.map { it.introducedVersionCode })
        assertEquals(2, carousel.slides.map { it.id }.distinct().size)
    }

    @Test
    fun aReplacementAppearsOnceWhenSkippingReleasesAndKeepsItsOptIn() = runTest {
        val bundled = assertNotNull(readBundledReleaseManifest()).copy(version = "1.6.0", versionCode = 28)
        val updated = assertNotNull(installedReleaseCarousel(bundled, bundled.version, 28, 25, false))
        assertEquals(4, updated.slides.count { it.introducedVersionCode == 28 })
        val skippedPrivacy = assertNotNull(installedReleaseCarousel(bundled, bundled.version, 28, 24, false))
        assertEquals(listOf("relay_privacy"), skippedPrivacy.slides.filter { it.optInFeatureKey == "hide_ip" }.map { it.id })
        assertTrue(skippedPrivacy.slides.any { it.id == "simkl_lists" })
        assertTrue(skippedPrivacy.slides.any { it.id == "new_avatars" })
    }
    @Test
    fun aPatchKeepsAllFourCardsForSomeoneWhoSkippedTheFeatureRelease() = runTest {
        val patch = assertNotNull(readBundledReleaseManifest()).copy(
            version = "1.6.1",
            versionCode = 29,
            notes = "",
            changes = listOf(ReleaseChangeItem(category = "fix", en = "Restore upcoming episodes at launch")),
            carouselHistory = emptyList(),
        )
        val fromPreviousVersion = assertNotNull(installedReleaseCarousel(patch, patch.version, 29, 28, false))
        assertEquals(listOf(29), fromPreviousVersion.slides.map { it.introducedVersionCode })
        val skipped = assertNotNull(installedReleaseCarousel(patch, patch.version, 29, 27, false))
        assertEquals(listOf("watch_tracking", "rewatch_history", "simkl_sync_reliable", "relay_privacy"),
            skipped.slides.filter { it.introducedVersionCode == 28 }.map { it.id })
        assertEquals(29, skipped.slides.last().introducedVersionCode)
    }


}
