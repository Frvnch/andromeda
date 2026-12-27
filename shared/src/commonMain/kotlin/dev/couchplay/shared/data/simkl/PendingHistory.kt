package dev.couchplay.shared.data.simkl

import dev.couchplay.shared.model.*
import dev.couchplay.shared.platform.TextFileStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Device-only outbox. Keep the original watched_at and never persist tokens or playback URLs. */
@Serializable
internal data class PendingHistory(
    val profileId: String,
    val username: String,
    val candidate: SimklCandidate,
    val payload: String,
    val watchedAt: Long,
    val retryAt: Long,
    val remove: Boolean = false,
) {
    fun item(): MediaItem = MediaItem(
        id = progress().canonicalId, type = progress().mediaType, sourceId = "builtin_tmdb",
        title = candidate.title, simklId = candidate.simklId.takeIf { it > 0 },
        imdbId = candidate.imdbId, tmdbId = candidate.tmdbId,
    )

    fun progress(): WatchProgress = WatchProgress(
        canonicalId = candidate.imdbId?.takeIf { it.isNotBlank() }
            ?: candidate.tmdbId?.takeIf { it.isNotBlank() }?.let { "tmdb:$it" }
            ?: if (candidate.simklId > 0) "simkl_${candidate.simklId}" else candidate.dedupeKey(),
        mediaType = if (candidate.isShow) MediaType.SERIES else MediaType.MOVIE,
        title = candidate.title, episodeTitle = candidate.episodeTitle,
        season = candidate.season, episode = candidate.episode, completed = true,
        imdbId = candidate.imdbId, tmdbId = candidate.tmdbId, updatedAtMs = watchedAt,
    )
}

internal class PendingHistoryStore(private val file: TextFileStore) {
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val rows = MutableStateFlow(runCatching {
        file.readText()?.let { json.decodeFromString<List<PendingHistory>>(it) }
    }.getOrNull().orEmpty())
    val entries = rows.asStateFlow()

    fun forProfile(profileId: String, username: String) =
        rows.value.filter { it.profileId == profileId && it.username == username }

    private fun save(next: List<PendingHistory>) {
        file.writeText(json.encodeToString(next))
        rows.value = next
    }

    suspend fun enqueue(row: PendingHistory) = mutex.withLock {
        val previous = forProfile(row.profileId, row.username).firstOrNull {
            it.candidate.dedupeKey() == row.candidate.dedupeKey()
        }
        if (previous == null || previous.remove != row.remove) save(rows.value - listOfNotNull(previous).toSet() + row)
    }

    suspend fun acknowledge(row: PendingHistory) = mutex.withLock {
        save(rows.value - row)
    }

    suspend fun defer(row: PendingHistory, retryAt: Long) = mutex.withLock {
        save(rows.value.map { if (it == row) row.copy(retryAt = retryAt) else it })
    }
}
