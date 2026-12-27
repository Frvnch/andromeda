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
    val isTargetUnreleased: Boolean = false,
    val targetAirDateIso: String? = null,
) {
    fun showWatchingBadge(inWatchingList: Boolean, hasUpcoming: Boolean): Boolean =
        !isRewatching && (inWatchingList || (watchedEpisodeKeys.isNotEmpty() &&
            (isTargetUnreleased || hasUpcoming || !isFullyWatched)))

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
    private val UPCOMING_OR_AIRING_STATUSES = setOf(
        "planned",
        "in production",
        "pilot",
        "returning series",
        "continuing",
        "upcoming",
    )
    private val ENDED_STATUSES = setOf("ended", "canceled", "cancelled")
    private val EMPTY_SEASONS_UPCOMING_STATUSES = setOf("planned", "in production", "pilot", "upcoming")
    private val SHORT_MONTHS_EN = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
    )
    private val SHORT_MONTHS_FR = arrayOf(
        "janv.", "févr.", "mars", "avr.", "mai", "juin",
        "juil.", "août", "sept.", "oct.", "nov.", "déc.",
    )

    fun parseIsoDate(raw: String?): String? {
        val date = raw?.trim()?.take(10) ?: return null
        if (date.length != 10 || !ISO_DATE_REGEX.matches(date)) return null
        return date
    }

    fun isShowUpcomingOrAiring(
        item: MediaItem,
        showStatus: String? = null,
        todayIso: String = localDateIsoToday(),
    ): Boolean {
        if (item.isUnreleased) return true
        val status = showStatus?.trim()?.lowercase()
        if (!status.isNullOrEmpty()) {
            if (status in UPCOMING_OR_AIRING_STATUSES) return true
            if (status in ENDED_STATUSES) return false
        }
        val firstAir = parseIsoDate(item.releaseDate)
        if (firstAir != null) return firstAir > todayIso
        val todayYear = todayIso.take(4).toIntOrNull()
        if (item.year != null && todayYear != null && item.year < todayYear) return false
        return true
    }

    fun isEpisodeUnreleased(
        episode: Episode,
        detail: MediaDetail,
        isWatched: Boolean = false,
        todayIso: String = localDateIsoToday(),
    ): Boolean {
        val airDate = parseIsoDate(episode.released)
        if (airDate != null) return airDate > todayIso
        if (isWatched) return false
        val seasonHasFuture = detail.seasons
            .firstOrNull { it.number == episode.season }
            ?.episodes
            ?.any { parseIsoDate(it.released)?.let { d -> d > todayIso } == true } == true
        return seasonHasFuture || isShowUpcomingOrAiring(detail.item, detail.showStatus, todayIso)
    }

    fun isEpisodeUnaired(released: String?, todayIso: String = localDateIsoToday()): Boolean {
        val date = parseIsoDate(released) ?: return false
        return date > todayIso
    }

    fun daysBetweenIsoDates(fromIso: String, toIso: String): Int? {
        val from = parseIsoDate(fromIso) ?: return null
        val to = parseIsoDate(toIso) ?: return null
        val fromDays = civilToEpochDay(from) ?: return null
        val toDays = civilToEpochDay(to) ?: return null
        return (toDays - fromDays).toInt()
    }

    private fun civilToEpochDay(isoDate: String): Long? {
        val year = isoDate.substring(0, 4).toIntOrNull() ?: return null
        val month = isoDate.substring(5, 7).toIntOrNull() ?: return null
        val day = isoDate.substring(8, 10).toIntOrNull() ?: return null
        if (month !in 1..12 || day !in 1..31) return null
        val y = if (month <= 2) year - 1L else year.toLong()
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val mp = month + if (month > 2) -3 else 9
        val doy = (153 * mp + 2) / 5 + day - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    fun formatUnreleasedEpisodeBadge(
        airDateIso: String?,
        isFrench: Boolean,
        todayIso: String = localDateIsoToday(),
    ): String {
        val date = parseIsoDate(airDateIso)
        if (date != null) {
            val days = daysBetweenIsoDates(todayIso, date)
            if (days != null && days in 1..7) {
                return if (isFrench) {
                    if (days == 1) "Dans 1 jour" else "Dans $days jours"
                } else {
                    if (days == 1) "In 1 day" else "In $days days"
                }
            }
            val year = date.substring(0, 4)
            val monthIdx = (date.substring(5, 7).toIntOrNull() ?: 1) - 1
            val day = date.substring(8, 10).toIntOrNull() ?: 1
            return if (isFrench) {
                val mon = SHORT_MONTHS_FR.getOrNull(monthIdx) ?: return "Sort le $date"
                "Sort le $day $mon $year"
            } else {
                val mon = SHORT_MONTHS_EN.getOrNull(monthIdx) ?: return "Releases $date"
                "Releases $mon $day, $year"
            }
        }
        return if (isFrench) "Pas encore sorti • À venir" else "Not Released • TBA"
    }

    fun formatUpcomingHeroButtonLabel(
        season: Int,
        episode: Int,
        airDateIso: String?,
        isFrench: Boolean,
    ): String {
        val date = parseIsoDate(airDateIso)
        if (date != null) {
            val monthIdx = (date.substring(5, 7).toIntOrNull() ?: 1) - 1
            val day = date.substring(8, 10).toIntOrNull() ?: 1
            val prefix = if (season > 0 && episode > 0) "S$season E$episode • " else ""
            return if (isFrench) {
                val mon = SHORT_MONTHS_FR.getOrNull(monthIdx) ?: return "${prefix}Sort le $date"
                "${prefix}Sort le $day $mon"
            } else {
                val mon = SHORT_MONTHS_EN.getOrNull(monthIdx) ?: return "${prefix}Releases $date"
                "${prefix}Releases $mon $day"
            }
        }
        return if (isFrench) "Bientôt • À venir" else "Coming Soon • TBA"
    }

    fun nextAiredRegularEpisode(
        detail: MediaDetail,
        after: EpisodeKey,
        todayIso: String = localDateIsoToday(),
    ): Episode? = detail.seasons.asSequence()
        .filter { it.number > 0 }
        .flatMap { it.episodes.asSequence() }
        .filter { it.season > 0 && it.episode > 0 }
        .filter {
            EpisodeKey(it.season, it.episode) > after &&
                !isEpisodeUnreleased(it, detail, isWatched = false, todayIso = todayIso)
        }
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
            // Completion describes the last sync, not episodes that have since premiered.
            val lastSeen = EpisodeKey(simklHistory.lastSeason, simklHistory.lastEpisode)
            for (season in regularSeasons) {
                for (ep in season.episodes) {
                    val key = EpisodeKey(ep.season, ep.episode)
                    if (lastSeen.season > 0 && lastSeen.episode > 0 && key > lastSeen) continue
                    if (!isEpisodeUnreleased(ep, detail, isWatched = key in watchedKeys, todayIso = todayIso)) {
                        watchedKeys.add(key)
                    }
                }
            }
        }

        // Fully watched seasons (100% of aired episodes in that season are watched)
        val watchedSeasonNumbers = LinkedHashSet<Int>()
        for (season in detail.seasons) {
            val airedEps = season.episodes.filter { ep ->
                val isEpWatched = EpisodeKey(ep.season, ep.episode) in watchedKeys
                !isEpisodeUnreleased(ep, detail, isWatched = isEpWatched, todayIso = todayIso)
            }
            if (airedEps.isNotEmpty() && airedEps.all { EpisodeKey(it.season, it.episode) in watchedKeys }) {
                watchedSeasonNumbers.add(season.number)
            }
        }

        // Strict show-level Watched rule: 100% of aired episodes across ALL regular seasons (excluding Season 0 & unaired)
        val allRegularEps = effectiveSeasons.flatMap { s -> s.episodes.sortedBy { it.episode } }
        val airedRegularEps = regularSeasons
            .flatMap { s -> s.episodes.sortedBy { it.episode } }
            .filter { ep ->
                val isEpWatched = EpisodeKey(ep.season, ep.episode) in watchedKeys
                !isEpisodeUnreleased(ep, detail, isWatched = isEpWatched, todayIso = todayIso)
            }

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
                val chosenAired = afterMax ?: fromSimklNext ?: anyUnwatched
                if (chosenAired != null) {
                    val chosenUnreleased = isEpisodeUnreleased(
                        chosenAired,
                        detail,
                        isWatched = EpisodeKey(chosenAired.season, chosenAired.episode) in watchedKeys,
                        todayIso = todayIso,
                    )
                    return ShowProgressResolution(
                        targetSeason = chosenAired.season,
                        targetEpisode = chosenAired.episode,
                        targetEpisodeTitle = chosenAired.title,
                        isResume = false,
                        resumePositionMs = 0L,
                        activeSeasonNumber = clampSeasonNumber(chosenAired.season),
                        isFullyWatched = isFullyWatched,
                        watchedSeasonNumbers = watchedSeasonNumbers,
                        watchedEpisodeKeys = watchedKeys,
                        isTargetUnreleased = chosenUnreleased,
                        targetAirDateIso = if (chosenUnreleased) parseIsoDate(chosenAired.released) else null,
                    )
                }

                val afterMaxUnreleased = if (maxWatchedKey != null) {
                    allRegularEps.firstOrNull { ep ->
                        val k = EpisodeKey(ep.season, ep.episode)
                        k > maxWatchedKey &&
                            k !in watchedKeys &&
                            isEpisodeUnreleased(ep, detail, isWatched = false, todayIso = todayIso)
                    }
                } else {
                    null
                }
                val anyUnreleased = allRegularEps.firstOrNull { ep ->
                    val k = EpisodeKey(ep.season, ep.episode)
                    k !in watchedKeys &&
                        isEpisodeUnreleased(ep, detail, isWatched = false, todayIso = todayIso)
                }
                val nextUnreleased = afterMaxUnreleased ?: anyUnreleased
                if (nextUnreleased != null) {
                    return ShowProgressResolution(
                        targetSeason = nextUnreleased.season,
                        targetEpisode = nextUnreleased.episode,
                        targetEpisodeTitle = nextUnreleased.title,
                        isResume = false,
                        resumePositionMs = 0L,
                        activeSeasonNumber = clampSeasonNumber(nextUnreleased.season),
                        isFullyWatched = isFullyWatched,
                        watchedSeasonNumbers = watchedSeasonNumbers,
                        watchedEpisodeKeys = watchedKeys,
                        isTargetUnreleased = true,
                        targetAirDateIso = parseIsoDate(nextUnreleased.released),
                    )
                }

                val fallbackEp = candidatePool.first()
                val fallbackUnreleased = isEpisodeUnreleased(
                    fallbackEp,
                    detail,
                    isWatched = EpisodeKey(fallbackEp.season, fallbackEp.episode) in watchedKeys,
                    todayIso = todayIso,
                )
                return ShowProgressResolution(
                    targetSeason = fallbackEp.season,
                    targetEpisode = fallbackEp.episode,
                    targetEpisodeTitle = fallbackEp.title,
                    isResume = false,
                    resumePositionMs = 0L,
                    activeSeasonNumber = clampSeasonNumber(fallbackEp.season),
                    isFullyWatched = isFullyWatched,
                    watchedSeasonNumbers = watchedSeasonNumbers,
                    watchedEpisodeKeys = watchedKeys,
                    isTargetUnreleased = fallbackUnreleased,
                    targetAirDateIso = if (fallbackUnreleased) parseIsoDate(fallbackEp.released) else null,
                )
            }

            // Priority 3: Never started -> Play S1 E1 (first episode of first regular season)
            val firstEp = candidatePool.first()
            val firstUnreleased = isEpisodeUnreleased(firstEp, detail, isWatched = false, todayIso = todayIso)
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
                isTargetUnreleased = firstUnreleased,
                targetAirDateIso = if (firstUnreleased) parseIsoDate(firstEp.released) else null,
            )
        }

        val emptySeasonsUpcoming = item.isUnreleased ||
            parseIsoDate(item.releaseDate)?.let { it > todayIso } == true ||
            detail.showStatus?.trim()?.lowercase() in EMPTY_SEASONS_UPCOMING_STATUSES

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
                isTargetUnreleased = emptySeasonsUpcoming,
                targetAirDateIso = if (emptySeasonsUpcoming) parseIsoDate(item.releaseDate) else null,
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
                isTargetUnreleased = emptySeasonsUpcoming,
                targetAirDateIso = if (emptySeasonsUpcoming) parseIsoDate(item.releaseDate) else null,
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
            isTargetUnreleased = emptySeasonsUpcoming,
            targetAirDateIso = if (emptySeasonsUpcoming) parseIsoDate(item.releaseDate) else null,
        )
    }
}
