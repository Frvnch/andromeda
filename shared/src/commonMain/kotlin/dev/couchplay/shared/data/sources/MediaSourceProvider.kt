package dev.couchplay.shared.data.sources

import dev.couchplay.shared.model.CatalogRow
import dev.couchplay.shared.model.MediaDetail
import dev.couchplay.shared.model.MediaItem
import dev.couchplay.shared.model.MediaType
import dev.couchplay.shared.model.SourceCapability
import dev.couchplay.shared.model.SourceType
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.SubtitleTrackOption

interface MediaSourceProvider {
    val id: String
    val name: String
    val type: SourceType
    val capabilities: Set<SourceCapability>

    suspend fun getCatalogRows(): List<CatalogRow>
    suspend fun getCatalogPage(
        catalogId: String,
        mediaType: MediaType,
        genre: String? = null,
        skip: Int = 0,
    ): List<MediaItem>

    suspend fun search(query: String, mediaType: MediaType? = null): List<MediaItem>
    suspend fun getDetail(item: MediaItem): MediaDetail?
    suspend fun getStreams(item: MediaItem, season: Int = 0, episode: Int = 0): List<StreamSource>
    suspend fun getSubtitles(item: MediaItem, season: Int = 0, episode: Int = 0): List<SubtitleTrackOption>
}
