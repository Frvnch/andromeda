package dev.couchplay.shared.model

import dev.couchplay.shared.platform.localDateIsoToday

data class ShowProgressResolution(
    val targetSeason: Int = 0,
    val targetEpisode: Int = 0,
    val targetEpisodeTitle: String = "",
    val isResume: Boolean = false,
    val resumePositionMs: Long = 0L,
    val activeSeasonNumber: Int = 1,
    val isFullyWatched: Boolean = false,
    val isRewatching: Boolean = false,
    val watchedSeasonNumbers: Set<Int> = emptySet(),
    val watchedEpisodeKeys: Set<EpisodeKey> = emptySet(),
) {
    fun primaryButtonLabel(mediaType: MediaType, isFrench: Boolean): String = when (mediaType) {
        MediaType.MOVIE -> when {
            isResume && isFrench -> "Reprendre"
            isResume -> "Resume"
            isFrench -> "Lire"
            else -> "Play"
        }
        MediaType.SERIES -> {
            val s = targetSeason.coerceAtLeast(1)
            val e = targetEpisode.coerceAtLeast(1)
            when {
                isResume && isFrench -> "Reprendre S$s E$e"
                isResume -> "Resume S$s E$e"
                isFrench -> "Lire S$s E$e"
                else -> "Play S$s E$e"
            }
        }
    }
}

/**
 * Pure, deterministic progress & watched-state resolver for Movies and TV Shows:
 * - Combines local/cloud [WatchProgress] with Simkl per-episode [WatchedIndex] histories.
 * - Resolves the active resume/next-up target (`Resume S1 E3`, `Play S3 E4`, `Play S1 E1`),
 *   auto-selected active season, fully watched seasons (green checkmark pills), and strict
 *   100%-of-aired-regular-episodes show-level watched status (excluding Season 0 / unaired).
 */
object ShowProgressResolver {
    private val ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    fun isEpisodeUnaired(released: String?, todayIso: String = localDateIsoToday()): Boolean {
        val date = released?.trim()?.take(10) ?: return false
        if (date.length != 10 || !ISO_DATE_REGEX.matches(date)) return false
        return date > todayIso
    }

    fun nextAiredRegularEpisode(
        detail: MediaDetail,
        after: EpisodeKey,
        todayIso: String = localDateIsoToday(),
    ): Episode? = detail.seasons.asSequence()
        .filter { it.number > 0 }
        .flatMap { it.episodes.asSequence() }
        .filter { it.season > 0 && it.episode > 0 }
        .filter { EpisodeKey(it.season, it.episode) > after && !isEpisodeUnaired(it.released, todayIso) }
        .minByOrNull { EpisodeKey(it.season, it.episode) }

    fun matchesProgress(progress: WatchProgress, item: MediaItem): Boolean {
        if (progress.mediaType != item.type) return false
        val itemCanon = item.canonicalKey()
        if (progress.canonicalId == itemCanon || progress.canonicalId == item.id) return true

        val itemImdb = item.imdbId?.takeIf { it.startsWith("tt") } ?: item.id.takeIf { it.startsWith("tt") }
        val progImdb = progress.imdbId?.takeIf { it.startsWith("tt") } ?: progress.canonicalId.takeIf { it.startsWith("tt") }
        if (itemImdb != null && progImdb != null && itemImdb.equals(progImdb, ignoreCase = true)) return true

        val itemTmdb = item.tmdbId?.takeIf { it.isNotBlank() }
            ?: item.id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")
        val progTmdb = progress.tmdbId?.takeIf { it.isNotBlank() }
            ?: progress.canonicalId.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")
        if (itemTmdb != null && progTmdb != null && itemTmdb == progTmdb) return true

        val itemNorm = WatchedIndex.normalizeTitleKey(item.title)
        val progNorm = WatchedIndex.normalizeTitleKey(progress.title)
        return itemNorm.length >= 4 && itemNorm == progNorm
    }

    fun resolve(
        detail: MediaDetail,
        allProgress: List<WatchProgress>,
        watchedIndex: WatchedIndex,
        todayIso: String = localDateIsoToday(),
        simklConnected: Boolean = false,
    ): ShowProgressResolution {
        val item = detail.item
        val matchingProgress = allProgress
            .filter { matchesProgress(it, item) }
            .sortedByDescending { it.updatedAtMs }

        if (item.type == MediaType.MOVIE) {
            // When Simkl is connected, Simkl (watchedIndex) is the sole source of truth for watched status.
            val completedLocal = if (simklConnected) false else matchingProgress.any { it.completed || it.previouslyWatched }
            val activeRewatch = matchingProgress.firstOrNull { it.isRewatch && !it.completed }
            val isFullyWatched = !item.isUnreleased && (watchedIndex.isWatched(item) || completedLocal)
            if (activeRewatch != null) {
                return ShowProgressResolution(
                    targetSeason = 0,
                    targetEpisode = 0,
                    targetEpisodeTitle = "",
                    isResume = activeRewatch.positionMs > 5_000L,
                    resumePositionMs = activeRewatch.positionMs,
                    activeSeasonNumber = 0,
                    isFullyWatched = isFullyWatched,
                    isRewatching = true,
                )
            }
            val activeInProgress = matchingProgress.firstOrNull { !it.completed && it.positionMs > 5_000L }
                ?.takeIf { !isFullyWatched }
            return ShowProgressResolution(
                targetSeason = 0,
                targetEpisode = 0,
                targetEpisodeTitle = "",
                isResume = activeInProgress != null,
                resumePositionMs = activeInProgress?.positionMs ?: 0L,
                activeSeasonNumber = 0,
                isFullyWatched = isFullyWatched,
                isRewatching = false,
            )
        }

        // TV Show (SERIES)
        val simklHistory = watchedIndex.showHistoryFor(item)
        val rawWatched = LinkedHashSet<EpisodeKey>()
        rawWatched.addAll(watchedIndex.watchedEpisodesFor(item))
        if (!simklConnected) {
            for (wp in matchingProgress) {
                if ((wp.completed || wp.previouslyWatched) && wp.season > 0 && wp.episode > 0) {
                    rawWatched.add(EpisodeKey(wp.season, wp.episode))
                }
            }
        }

        val regularSeasons = detail.seasons
            .filter { it.number > 0 }
            .sortedBy { it.number }
        val effectiveSeasons = regularSeasons.ifEmpty { detail.seasons.sortedBy { it.number } }

        // Expand allAiredCompleted onto loaded regular aired episodes
        val watchedKeys = LinkedHashSet<EpisodeKey>(rawWatched)
        if (simklHistory?.allAiredCompleted == true) {
            for (season in regularSeasons) {
                for (ep in season.episodes) {
                    if (!isEpisodeUnaired(ep.released, todayIso)) {
                        watchedKeys.add(EpisodeKey(ep.season, ep.episode))
                    }
                }
            }
        }

        // Fully watched seasons (100% of aired episodes in that season are watched)
        val watchedSeasonNumbers = LinkedHashSet<Int>()
        for (season in detail.seasons) {
            val airedEps = season.episodes.filter { !isEpisodeUnaired(it.released, todayIso) }
            if (airedEps.isNotEmpty() && airedEps.all { EpisodeKey(it.season, it.episode) in watchedKeys }) {
                watchedSeasonNumbers.add(season.number)
            }
        }

        // Strict show-level Watched rule: 100% of aired episodes across ALL regular seasons (excluding Season 0 & unaired)
        val allRegularEps = effectiveSeasons.flatMap { s -> s.episodes.sortedBy { it.episode } }
        val airedRegularEps = regularSeasons
            .flatMap { s -> s.episodes.sortedBy { it.episode } }
            .filter { !isEpisodeUnaired(it.released, todayIso) }

        val activeInProgress = matchingProgress
            .filter { wp ->
                wp.season > 0 &&
                    wp.episode > 0 &&
                    !wp.completed &&
                    wp.positionMs > 5_000L &&
                    EpisodeKey(wp.season, wp.episode) !in watchedKeys
            }
            .maxByOrNull { it.updatedAtMs }

        val isFullyWatched = when {
            item.isUnreleased -> false
            regularSeasons.isNotEmpty() -> {
                airedRegularEps.isNotEmpty() && airedRegularEps.all { EpisodeKey(it.season, it.episode) in watchedKeys }
            }
            else -> {
                // Seasons still loading: only report fully watched if Simkl explicitly marked all aired completed
                // and there is no in-progress or next-to-watch episode.
                activeInProgress == null &&
                    (simklHistory?.allAiredCompleted == true ||
                        (watchedIndex.isWatched(item) && (simklHistory == null || simklHistory.nextSeason <= 0)))
            }
        }

        val defaultSeasonNum = regularSeasons.firstOrNull()?.number
            ?: detail.seasons.firstOrNull()?.number
            ?: 1

        fun clampSeasonNumber(preferred: Int): Int {
            if (detail.seasons.isEmpty()) return preferred.coerceAtLeast(1)
            return if (detail.seasons.any { it.number == preferred }) preferred else defaultSeasonNum
        }

        // Priority 0: Active Rewatch session takes precedence over Simkl/local watched completion
        // so Simkl sync never overwrites an active rewatch back to "finished".
        val activeRewatchRow = matchingProgress
            .filter { it.isRewatch && !it.completed && it.season > 0 && it.episode > 0 }
            .maxByOrNull { it.updatedAtMs }
        if (activeRewatchRow != null) {
            val matchedEp = allRegularEps.firstOrNull {
                it.season == activeRewatchRow.season && it.episode == activeRewatchRow.episode
            }
            return ShowProgressResolution(
                targetSeason = activeRewatchRow.season,
                targetEpisode = activeRewatchRow.episode,
                targetEpisodeTitle = matchedEp?.title?.takeIf { it.isNotBlank() } ?: activeRewatchRow.episodeTitle,
                isResume = activeRewatchRow.positionMs > 5_000L,
                resumePositionMs = activeRewatchRow.positionMs,
                activeSeasonNumber = clampSeasonNumber(activeRewatchRow.season),
                isFullyWatched = isFullyWatched,
                isRewatching = true,
                watchedSeasonNumbers = watchedSeasonNumbers,
                watchedEpisodeKeys = watchedKeys,
            )
        }

        // Priority 1: Mid-episode in progress (< 90%) -> Resume Sx Ex & auto-select that season
        if (activeInProgress != null) {
            val matchedEp = allRegularEps.firstOrNull {
                it.season == activeInProgress.season && it.episode == activeInProgress.episode
            }
            return ShowProgressResolution(
                targetSeason = activeInProgress.season,
                targetEpisode = activeInProgress.episode,
                targetEpisodeTitle = matchedEp?.title?.takeIf { it.isNotBlank() } ?: activeInProgress.episodeTitle,
                isResume = true,
                resumePositionMs = activeInProgress.positionMs,
                activeSeasonNumber = clampSeasonNumber(activeInProgress.season),
                isFullyWatched = isFullyWatched,
                watchedSeasonNumbers = watchedSeasonNumbers,
                watchedEpisodeKeys = watchedKeys,
            )
        }

        // Priority 2: Next unwatched aired episode after highest watched episode (from Simkl or local 90%+)
        val maxFromWatchedSet = watchedKeys.filter { it.season > 0 }.maxOrNull()
        val maxFromSimklLast = simklHistory?.takeIf { it.lastSeason > 0 && it.lastEpisode > 0 }
            ?.let { EpisodeKey(it.lastSeason, it.lastEpisode) }
        val maxWatchedKey = listOfNotNull(maxFromWatchedSet, maxFromSimklLast).maxOrNull()

        val candidatePool = airedRegularEps.ifEmpty { allRegularEps }
        if (candidatePool.isNotEmpty()) {
            if (maxWatchedKey != null || (simklHistory != null && simklHistory.nextSeason > 0 && simklHistory.nextEpisode > 0)) {
                val afterMax = if (maxWatchedKey != null) {
                    candidatePool.firstOrNull { ep ->
                        val k = EpisodeKey(ep.season, ep.episode)
                        k > maxWatchedKey && k !in watchedKeys
                    }
                } else {
                    null
                }
                val fromSimklNext = simklHistory?.takeIf { it.nextSeason > 0 && it.nextEpisode > 0 }?.let { h ->
                    candidatePool.firstOrNull { ep ->
                        ep.season == h.nextSeason &&
                            ep.episode == h.nextEpisode &&
                            EpisodeKey(ep.season, ep.episode) !in watchedKeys
                    }
                }
                val anyUnwatched = candidatePool.firstOrNull { ep ->
                    EpisodeKey(ep.season, ep.episode) !in watchedKeys
                }
                val chosen = afterMax ?: fromSimklNext ?: anyUnwatched ?: candidatePool.first()
                return ShowProgressResolution(
                    targetSeason = chosen.season,
                    targetEpisode = chosen.episode,
                    targetEpisodeTitle = chosen.title,
                    isResume = false,
                    resumePositionMs = 0L,
                    activeSeasonNumber = clampSeasonNumber(chosen.season),
                    isFullyWatched = isFullyWatched,
                    watchedSeasonNumbers = watchedSeasonNumbers,
                    watchedEpisodeKeys = watchedKeys,
                )
            }

            // Priority 3: Never started -> Play S1 E1 (first episode of first regular season)
            val firstEp = candidatePool.first()
            return ShowProgressResolution(
                targetSeason = firstEp.season,
                targetEpisode = firstEp.episode,
                targetEpisodeTitle = firstEp.title,
                isResume = false,
                resumePositionMs = 0L,
                activeSeasonNumber = clampSeasonNumber(firstEp.season),
                isFullyWatched = isFullyWatched,
                watchedSeasonNumbers = watchedSeasonNumbers,
                watchedEpisodeKeys = watchedKeys,
            )
        }

        // Seasons not loaded yet: use Simkl next_to_watch or last+1 if available
        if (simklHistory != null && simklHistory.nextSeason > 0 && simklHistory.nextEpisode > 0) {
            return ShowProgressResolution(
                targetSeason = simklHistory.nextSeason,
                targetEpisode = simklHistory.nextEpisode,
                targetEpisodeTitle = "",
                isResume = false,
                resumePositionMs = 0L,
                activeSeasonNumber = simklHistory.nextSeason,
                isFullyWatched = isFullyWatched,
                watchedSeasonNumbers = watchedSeasonNumbers,
                watchedEpisodeKeys = watchedKeys,
            )
        }
        if (maxWatchedKey != null) {
            return ShowProgressResolution(
                targetSeason = maxWatchedKey.season,
                targetEpisode = maxWatchedKey.episode + 1,
                targetEpisodeTitle = "",
                isResume = false,
                resumePositionMs = 0L,
                activeSeasonNumber = maxWatchedKey.season,
                isFullyWatched = isFullyWatched,
                watchedSeasonNumbers = watchedSeasonNumbers,
                watchedEpisodeKeys = watchedKeys,
            )
        }

        return ShowProgressResolution(
            targetSeason = 1,
            targetEpisode = 1,
            targetEpisodeTitle = "",
            isResume = false,
            resumePositionMs = 0L,
            activeSeasonNumber = defaultSeasonNum,
            isFullyWatched = isFullyWatched,
            watchedSeasonNumbers = watchedSeasonNumbers,
            watchedEpisodeKeys = watchedKeys,
        )
    }
}
