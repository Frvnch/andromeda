package dev.couchplay.desktop.player

import dev.couchplay.shared.model.Episode
import dev.couchplay.shared.model.StreamSource
import dev.couchplay.shared.model.SubtitleLanguageFilter
import dev.couchplay.shared.model.SubtitleStyleConfig
import dev.couchplay.shared.model.SubtitleTrackOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.BufferedWriter
import java.io.File
import java.io.OutputStreamWriter

data class NativeTrackInfo(
    val index: Int,
    val label: String,
    val selected: Boolean,
)

interface NativePlayerListener {
    fun onReady(audioTracks: List<NativeTrackInfo>, subTracks: List<NativeTrackInfo>)
    fun onTick(posMs: Long, durMs: Long, playing: Boolean)
    fun onEnded()
    fun onClosed()
    fun onInfoOrError(message: String, isError: Boolean)
    fun onSubStyleChanged(fontSizeSp: Float, colorArgb: Long, bgOpacity: Float) {}
    fun onSubExtrasChanged(oneLineSubtitles: Boolean, syncOffsetMs: Long) {}
    fun onAudioTrackRemembered(lang: String?, label: String?) {}
    fun onSubtitleTrackRemembered(lang: String?, subtitlesOff: Boolean) {}
    fun onSearchExternalSubtitles() {}
    fun onRequestStreamSwitch(streamId: String, posMs: Long) {}
    fun onActiveStreamChanged(streamId: String) {}
    fun onRequestEpisodePlay(season: Int, episode: Int) {}
    fun onSimklConfirm() {}
    fun onAutoPlayCancel() {}
    fun onWatchPartyUserAction(isPlaying: Boolean, posMs: Long, isSeek: Boolean) {}
    fun onWatchPartyCaption(text: String) {}
    fun onWatchPartyBuffering(isBuffering: Boolean) {}
    fun onWatchPartyEndOrLeave() {}
    fun onWatchPartyToggleGuestControls(allow: Boolean) {}
}

class MacAvKitBridge(
    private val scope: CoroutineScope,
    private val listener: NativePlayerListener,
) {
    private var process: Process? = null
    private var writer: BufferedWriter? = null
    private var sessionJsonFile: File? = null
    private val json = Json { ignoreUnknownKeys = true }

    fun launch(
        url: String,
        title: String,
        subtitle: String,
        startMs: Long,
        speed: Float,
        streamId: String,
        allStreams: List<StreamSource>,
        externalSubtitles: List<SubtitleTrackOption>,
        seasonEpisodes: List<Episode>,
        subStyle: SubtitleStyleConfig,
        headers: Map<String, String>,
    ): Boolean {
        stop()
        val bin = locateMacPlayerBinary() ?: return false
        val headersJson = buildJsonObject {
            headers.forEach { (k, v) -> put(k, v) }
        }.toString()
        val colorHex = String.format("#%06X", (subStyle.textColorArgb and 0xFFFFFFL))

        val payloadFile = runCatching {
            val f = File.createTempFile("andromeda_session_", ".json")
            val payload = buildJsonObject {
                put("streamId", streamId)
                putJsonArray("externalSubtitles") {
                    SubtitleLanguageFilter.filterAndSortExternalSubtitles(externalSubtitles).forEach { sub ->
                        addJsonObject {
                            put("id", sub.id)
                            put("language", sub.language)
                            put("label", sub.label)
                            put("url", sub.url)
                        }
                    }
                }
                putJsonArray("streams") {
                    val balancedStreams = dev.couchplay.shared.data.sources.TorBoxProvider.selectBalancedStreams(
                        streams = allStreams,
                        perTierLimit = 5,
                        maxTotal = if (allStreams.any { it.isTorBox }) allStreams.size else 18,
                        pinnedStreamId = streamId,
                    )
                    balancedStreams.forEach { st ->
                        addJsonObject {
                            put("id", st.id)
                            put("title", st.title)
                            put("qualityTag", st.qualityTag)
                            put("codecTag", st.codecTag)
                            put("sizeTag", st.sizeTag)
                        }
                    }
                }
                putJsonArray("episodes") {
                    seasonEpisodes.forEach { ep ->
                        addJsonObject {
                            put("id", ep.id)
                            put("season", ep.season)
                            put("episode", ep.episode)
                            put("title", ep.title)
                        }
                    }
                }
            }.toString()
            f.writeText(payload)
            f
        }.getOrNull()
        sessionJsonFile = payloadFile

        val cmd = mutableListOf(
            bin.absolutePath,
            "--url", url,
            "--title", title,
            "--subtitle", subtitle,
            "--start-ms", startMs.toString(),
            "--speed", speed.toString(),
            "--sub-size", subStyle.fontSizeSp.toString(),
            "--sub-color", colorHex,
            "--sub-bg-opacity", subStyle.bgOpacity.toString(),
            "--headers-json", headersJson,
        )
        val firstSub = externalSubtitles.firstOrNull()?.url
        if (!firstSub.isNullOrBlank()) {
            cmd.add("--sub-url")
            cmd.add(firstSub)
        }
        if (payloadFile != null) {
            cmd.add("--session-json")
            cmd.add(payloadFile.absolutePath)
        }

        return try {
            val proc = ProcessBuilder(cmd).redirectErrorStream(false).start()
            process = proc
            writer = BufferedWriter(OutputStreamWriter(proc.outputStream, Charsets.UTF_8))
            scope.launch(Dispatchers.IO) {
                proc.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { parseLine(it) }
                }
            }
            true
        } catch (t: Throwable) {
            listener.onInfoOrError(t.message ?: "Failed to start native Cinema Player", true)
            false
        }
    }

    private fun parseLine(line: String) {
        if (line.isBlank()) return
        val obj = runCatching { json.parseToJsonElement(line).jsonObject }.getOrNull() ?: return
        when (obj["type"]?.jsonPrimitive?.contentOrNull) {
            "ready" -> {
                val audio = obj["audioTracks"]?.jsonArray?.mapNotNull { el ->
                    val o = el.jsonObject
                    NativeTrackInfo(
                        index = o["index"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null,
                        label = o["label"]?.jsonPrimitive?.contentOrNull ?: "Audio",
                        selected = o["selected"]?.jsonPrimitive?.booleanOrNull ?: false,
                    )
                } ?: emptyList()
                val subs = obj["subTracks"]?.jsonArray?.mapNotNull { el ->
                    val o = el.jsonObject
                    NativeTrackInfo(
                        index = o["index"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null,
                        label = o["label"]?.jsonPrimitive?.contentOrNull ?: "Subtitle",
                        selected = o["selected"]?.jsonPrimitive?.booleanOrNull ?: false,
                    )
                } ?: emptyList()
                scope.launch(Dispatchers.Main) { listener.onReady(audio, subs) }
            }
            "tick" -> {
                val pos = obj["posMs"]?.jsonPrimitive?.longOrNull ?: 0L
                val dur = obj["durMs"]?.jsonPrimitive?.longOrNull ?: 0L
                val playing = obj["playing"]?.jsonPrimitive?.booleanOrNull ?: false
                scope.launch(Dispatchers.Main) { listener.onTick(pos, dur, playing) }
            }
            "ended" -> scope.launch(Dispatchers.Main) { listener.onEnded() }
            "closed" -> scope.launch(Dispatchers.Main) { listener.onClosed() }
            "subStyleChanged" -> {
                val sz = obj["fontSizeSp"]?.jsonPrimitive?.floatOrNull ?: 24f
                val hex = (obj["colorHex"]?.jsonPrimitive?.contentOrNull ?: "#FFFFFF").removePrefix("#")
                val argb = runCatching { ("FF$hex").toLong(16) }.getOrDefault(0xFFFFFFFFL)
                val bg = obj["bgOpacity"]?.jsonPrimitive?.floatOrNull ?: 0.35f
                scope.launch(Dispatchers.Main) { listener.onSubStyleChanged(sz, argb, bg) }
            }
            "switchStream" -> {
                val streamId = obj["streamId"]?.jsonPrimitive?.contentOrNull ?: return
                val posMs = obj["posMs"]?.jsonPrimitive?.longOrNull ?: 0L
                scope.launch(Dispatchers.Main) { listener.onRequestStreamSwitch(streamId, posMs) }
            }
            "playEpisode" -> {
                val s = obj["season"]?.jsonPrimitive?.intOrNull ?: return
                val e = obj["episode"]?.jsonPrimitive?.intOrNull ?: return
                scope.launch(Dispatchers.Main) { listener.onRequestEpisodePlay(s, e) }
            }
            "simklConfirm" -> scope.launch(Dispatchers.Main) { listener.onSimklConfirm() }
            "autoPlayCancel" -> scope.launch(Dispatchers.Main) { listener.onAutoPlayCancel() }
            "info" -> {
                val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: ""
                if (msg.isNotBlank()) scope.launch(Dispatchers.Main) { listener.onInfoOrError(msg, false) }
            }
            "error" -> {
                val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: "Playback error"
                scope.launch(Dispatchers.Main) { listener.onInfoOrError(msg, true) }
            }
        }
    }

    fun sendFocus() = sendJson(buildJsonObject { put("cmd", "focus") }.toString())

    fun sendSubtitleStyle(style: SubtitleStyleConfig) {
        val colorHex = String.format("#%06X", (style.textColorArgb and 0xFFFFFFL))
        sendJson(
            buildJsonObject {
                put("cmd", "subStyle")
                put("fontSizeSp", style.fontSizeSp)
                put("colorHex", colorHex)
                put("bgOpacity", style.bgOpacity)
            }.toString(),
        )
    }

    fun sendShowSimklPill(
        title: String,
        subtitle: String,
        confirmed: Boolean,
        confirmedMsg: String,
        fraction: Float,
    ) {
        sendJson(
            buildJsonObject {
                put("cmd", "showSimklPill")
                put("title", title)
                put("subtitle", subtitle)
                put("confirmed", confirmed)
                put("confirmedMsg", confirmedMsg)
                put("fraction", fraction)
            }.toString(),
        )
    }

    fun sendHideSimklPill() = sendJson(buildJsonObject { put("cmd", "hideSimklPill") }.toString())

    fun sendShowAutoPlayNext(
        episodeId: String,
        season: Int,
        episode: Int,
        label: String,
        title: String,
        secondsLeft: Int,
        totalSeconds: Int,
    ) {
        sendJson(
            buildJsonObject {
                put("cmd", "showAutoPlayNext")
                put("episodeId", episodeId)
                put("season", season)
                put("episode", episode)
                put("label", label)
                put("title", title)
                put("secondsLeft", secondsLeft)
                put("totalSeconds", totalSeconds)
            }.toString(),
        )
    }

    fun sendHideAutoPlayNext() = sendJson(buildJsonObject { put("cmd", "hideAutoPlayNext") }.toString())

    private fun sendJson(payload: String) {
        runCatching {
            writer?.apply {
                write(payload)
                newLine()
                flush()
            }
        }
    }

    fun stop() {
        sendJson(buildJsonObject { put("cmd", "quit") }.toString())
        runCatching { writer?.close() }
        writer = null
        runCatching { process?.destroy() }
        process = null
        runCatching { sessionJsonFile?.delete() }
        sessionJsonFile = null
    }

    companion object {
        fun isMacOs(): Boolean = System.getProperty("os.name").lowercase().contains("mac")

        fun locateMacPlayerBinary(): File? {
            if (!isMacOs()) return null
            val prop = System.getProperty("couchplay.mac.player.bin")?.takeIf { it.isNotBlank() }?.let { File(it) }
            if (prop != null && prop.canExecute()) return prop

            val appRes = System.getProperty("compose.application.resources.dir")?.let { File(it, "CouchPlayMacPlayer") }
            if (appRes != null && appRes.canExecute()) return appRes

            val cwd = File(System.getProperty("user.dir"))
            val candidates = listOf(
                File(cwd, "macos-player/.build/release/CouchPlayMacPlayer"),
                File(cwd, "../macos-player/.build/release/CouchPlayMacPlayer"),
                File(cwd, "macos-player/.build/debug/CouchPlayMacPlayer"),
                File(cwd, "../macos-player/.build/debug/CouchPlayMacPlayer"),
            )
            return candidates.firstOrNull { it.canExecute() }
        }
    }
}
