package dev.couchplay.shared.ui.components

import androidx.compose.runtime.compositionLocalOf
import dev.couchplay.shared.data.simkl.SimklLibraryBundle
import dev.couchplay.shared.data.simkl.SimklWatchingShow
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.ShowProgressResolver
import dev.couchplay.shared.model.resolveSeriesWatchStatus
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.WatchStatus
import dev.couchplay.shared.model.WatchedIndex
import dev.couchplay.shared.model.watchStatusKey

internal class WatchStatusView(
    private val library: SimklLibraryBundle,
    private val shows: List<SimklWatchingShow>,
    private val watched: WatchedIndex,
    private val local: Map<String, WatchStatus>,
    private val caughtUp: Map<String, String>,
    private val today: String,
    private val knownDetails: List<MediaDetail> = emptyList(),
) {
    private fun MediaItem.matches(other: MediaItem) = type == other.type &&
        (sameSeries(other) || canonicalKey() == other.canonicalKey() ||
            !tmdbId.isNullOrBlank() && tmdbId == other.tmdbId ||
            simklId != null && simklId > 0 && simklId == other.simklId)

    fun base(item: MediaItem): WatchStatus? {
        local[item.watchStatusKey]?.let { return it }
        if (library.dropped.any { it.matches(item) }) return WatchStatus.DROPPED
        if (library.watchlist.any { it.matches(item) }) return WatchStatus.WATCHLIST
        if (library.watched.any { it.matches(item) }) return WatchStatus.COMPLETED
        if (item.type == MediaType.MOVIE) return WatchStatus.COMPLETED.takeIf { watched.isWatched(item) }
        if (library.watching.any { it.matches(item) } || shows.any { it.toMediaItem().matches(item) } ||
            watched.showHistoryFor(item)?.watchedEpisodes?.isNotEmpty() == true) return WatchStatus.WATCHING
        return WatchStatus.COMPLETED.takeIf { watched.isWatched(item) }
    }

    fun trackedDetails(): List<MediaDetail> = knownDetails.filter {
        status(it.item)?.underlying == WatchStatus.WATCHING
    }

    fun status(item: MediaItem): WatchStatus? {
        val base = base(item)
        if (base != WatchStatus.WATCHING || item.type != MediaType.SERIES) return base
        val detail = knownDetails.firstOrNull { it.item.matches(item) }
        if (detail != null) {
            val progress = ShowProgressResolver.resolve(detail, emptyList(), watched, todayIso = today)
            return resolveSeriesWatchStatus(base, detail, progress.watchedEpisodeKeys, today,
                caughtUp[detail.item.watchStatusKey] ?: caughtUp[item.watchStatusKey])
        }
        val show = shows.firstOrNull { it.toMediaItem().matches(item) } ?: return base
        val next = library.upcoming.firstOrNull { it.matches(item) }
        val released = next != null && next.releaseDate.orEmpty().let { it.isNotBlank() && it <= today } &&
            (next.upcomingSeason > show.lastSeason || next.upcomingSeason == show.lastSeason && next.upcomingEpisode > show.lastEpisode)
        val marker = caughtUp[item.watchStatusKey] ?: caughtUp[show.toMediaItem().watchStatusKey]
        if (released && (marker != null && next!!.releaseDate.orEmpty() > marker || !show.hasUnwatchedEpisodes)) {
            return WatchStatus.NEW_EPISODE
        }
        return if (!show.hasUnwatchedEpisodes && show.watchedEpisodesCount > 0) WatchStatus.CAUGHT_UP else base
    }
}

internal val LocalWatchStatus = compositionLocalOf<WatchStatusView?> { null }

internal fun WatchStatus.label(french: Boolean): String = when (this) {
    WatchStatus.WATCHING -> if (french) "En cours" else "Watching"
    WatchStatus.WATCHLIST -> if (french) "À regarder" else "Watchlist"
    WatchStatus.COMPLETED -> if (french) "Terminé" else "Completed"
    WatchStatus.DROPPED -> if (french) "Abandonné" else "Dropped"
    WatchStatus.CAUGHT_UP -> if (french) "À jour" else "Caught Up"
    WatchStatus.NEW_EPISODE -> if (french) "Nouvel épisode disponible" else "New Episode Available"
}

@androidx.compose.runtime.Composable
internal fun DynamicWatchBadge(status: WatchStatus?, modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) {
    if (status != WatchStatus.CAUGHT_UP && status != WatchStatus.NEW_EPISODE) return
    AndromedaTag(
        text = status.label(dev.couchplay.shared.ui.i18n.LocalAppStrings.current.isFrench),
        tone = AndromedaTagTone.TEAL,
        modifier = modifier,
        mark = if (status == WatchStatus.CAUGHT_UP) AndromedaTagMark.DOUBLE_CHECK else AndromedaTagMark.CLAPPER,
        compact = true,
        tilted = false,
    )
}
