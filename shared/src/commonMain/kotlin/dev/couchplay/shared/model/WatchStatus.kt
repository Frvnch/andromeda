package dev.couchplay.shared.model

enum class WatchStatus(val simklName: String) {
    WATCHING("watching"), WATCHLIST("plantowatch"), COMPLETED("completed"), DROPPED("dropped"),
    CAUGHT_UP("watching"), NEW_EPISODE("watching");

    val underlying get() = when (this) {
        CAUGHT_UP, NEW_EPISODE -> WATCHING
        else -> this
    }

    companion object {
        fun options(type: MediaType) = if (type == MediaType.SERIES)
            listOf(WATCHING, WATCHLIST, COMPLETED, DROPPED) else listOf(WATCHLIST, COMPLETED)
    }
}

internal val MediaItem.watchStatusKey get() = "${type.name}:${canonicalKey()}"

internal fun WatchedIndex.withoutEpisode(item: MediaItem, season: Int, episode: Int): WatchedIndex {
    val history = showHistoryFor(item) ?: return without(item)
    val remaining = history.watchedEpisodes - EpisodeKey(season, episode)
    val last = remaining.maxWithOrNull(compareBy<EpisodeKey> { it.season }.thenBy { it.episode })
    val cleared = without(item)
    return if (last == null) cleared else cleared.copy(showHistories = cleared.showHistories + history.copy(
        watchedEpisodes = remaining, allAiredCompleted = false, lastSeason = last.season, lastEpisode = last.episode,
    ))
}

internal fun resolveSeriesWatchStatus(
    base: WatchStatus?, detail: MediaDetail, watched: Set<EpisodeKey>, today: String, caughtUpOn: String?,
): WatchStatus? {
    if (base != null && base != WatchStatus.WATCHING) return base
    val episodes = detail.seasons.filter { it.number > 0 }.flatMap { it.episodes }
    val aired = episodes.filter {
        !ShowProgressResolver.isEpisodeUnreleased(it, detail, EpisodeKey(it.season, it.episode) in watched, today)
    }
    val missing = aired.filter { EpisodeKey(it.season, it.episode) !in watched }
    val ongoing = detail.showStatus?.lowercase() !in setOf("ended", "canceled", "cancelled", "finished") ||
        episodes.size > aired.size
    if (aired.isNotEmpty() && missing.isEmpty()) return if (ongoing) WatchStatus.CAUGHT_UP else WatchStatus.COMPLETED
    if (base == null && watched.isEmpty()) return null
    if (ongoing && caughtUpOn != null && missing.isNotEmpty() &&
        missing.all { !it.released.isNullOrBlank() && it.released.take(10) > caughtUpOn }) return WatchStatus.NEW_EPISODE
    return WatchStatus.WATCHING
}
