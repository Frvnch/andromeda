package dev.couchplay.shared.data.update

import dev.couchplay.shared.resources.Res
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.ExperimentalResourceApi

@OptIn(ExperimentalResourceApi::class)
internal suspend fun readBundledReleaseManifest(): ReleaseManifest? = try {
    Json { ignoreUnknownKeys = true }.decodeFromString<ReleaseManifest>(
        Res.readBytes("files/installed-release.json").decodeToString(),
    )
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

internal fun installedReleaseCarousel(
    bundled: ReleaseManifest,
    installedName: String,
    installedCode: Int,
    lastSeenCode: Int,
    isFrench: Boolean,
    preview: Boolean = false,
): ReleaseManifest? {
    if (installedCode <= 0 || bundled.versionCode != installedCode) return null
    if (!preview && lastSeenCode >= installedCode) return null

    // When older installations have no baseline, show only the installed release.
    val since = if (preview || lastSeenCode <= 0) installedCode - 1 else lastSeenCode
    val installedSlides = bundled.slides.map { slide ->
        if (slide.introducedVersionCode > 0) slide else slide.copy(introducedVersionCode = bundled.versionCode)
    }.filter {
        it.introducedVersionCode in (since + 1)..installedCode &&
            (it.localizedTitle(isFrench).isNotBlank() || it.localizedCaption(isFrench).isNotBlank())
    }

    val releases = bundled.carouselHistory + ReleaseCarouselSummary(
        version = bundled.version, versionCode = installedCode, notes = bundled.notes, changes = bundled.changes,
    )
    val generatedSlides = releases.filter { release ->
        release.versionCode in (since + 1)..installedCode &&
            installedSlides.none { it.introducedVersionCode == release.versionCode }
    }.distinctBy { it.versionCode }.flatMap { release ->
        ReleaseManifest(version = release.version, notes = release.notes, changes = release.changes)
            .resolvedFeatureSlides(isFrench)
            .map { it.copy(id = "${release.versionCode}:${it.id}", introducedVersionCode = release.versionCode) }
    }
    val supersedingVersions = installedSlides.flatMap { slide ->
        slide.supersedesSlideIds.map { it to slide.introducedVersionCode }
    }.groupingBy { it.first }.fold(0) { latest, (_, version) -> maxOf(latest, version) }
    val slides = (installedSlides + generatedSlides)
        .filter { (supersedingVersions[it.id] ?: 0) <= it.introducedVersionCode }
        .sortedBy { it.introducedVersionCode }
        .distinctBy { it.id.ifBlank { it.localizedTitle(isFrench) } }
    return bundled.copy(version = installedName.ifBlank { bundled.version }, slides = slides)
}
