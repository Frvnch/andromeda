package dev.couchplay.tv.live

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private val liveClient = OkHttpClient.Builder()
    .callTimeout(5, TimeUnit.SECONDS)
    .build()

// Resolve at playback time. Signed HLS URLs expire and must not enter the library.
internal suspend fun kickMediaItem(channel: String): MediaItem? = withContext(Dispatchers.IO) {
    val endpoint = "https://kick.com/api/v2/channels/".toHttpUrlOrNull()!!
        .newBuilder().addPathSegment(channel).build()
    val request = Request.Builder().url(endpoint).header("Accept", "application/json").build()
    val url = try {
        liveClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext null
            val data = JSONObject(response.body?.string() ?: return@withContext null)
            if (data.isNull("livestream")) return@withContext null
            data.optString("playback_url").toHttpUrlOrNull()
        }
    } catch (_: java.io.IOException) {
        null
    } catch (_: org.json.JSONException) {
        null
    }
    if (url == null || !url.isHttps || !url.host.endsWith(".live-video.net")) return@withContext null
    liveHlsItem(url.toString())
}

internal fun liveHlsItem(url: String): MediaItem =
    MediaItem.Builder().setUri(url).setMimeType(MimeTypes.APPLICATION_M3U8)
        .setLiveConfiguration(MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(8000).build())
        .build()

internal fun ExoPlayer.liveQualities(choice: String?, autoLabel: String): List<LiveQualityOption> {
    val groups = currentTracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
    val params = trackSelectionParameters
    val options = buildList {
        groups.forEachIndexed { index, group ->
            for (track in 0 until group.length) {
                val format = group.getTrackFormat(track)
                if (!group.isTrackSupported(track) || format.height <= 0) continue
                val id = "$index/$track"
                val label = "${format.height}p" + if (format.frameRate >= 59) "60" else ""
                val override = TrackSelectionOverride(group.mediaTrackGroup, track)
                add(LiveQualityOption(id, label, params.overrides[group.mediaTrackGroup] == override))
                if (choice == id) {
                    trackSelectionParameters = params.buildUpon().setOverrideForType(override).build()
                }
            }
        }
    }.sortedByDescending { it.label.substringBefore('p').toInt() }
    if (choice == "auto") {
        trackSelectionParameters = params.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO).build()
    }
    return listOf(LiveQualityOption("auto", autoLabel, options.none { it.selected })) + options
}
