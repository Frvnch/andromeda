package dev.couchplay.desktop.player

import dev.couchplay.shared.data.cloud.WatchPartySession
import dev.couchplay.shared.model.CastMember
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
import kotlinx.serialization.json.putJsonObject
import java.awt.Window
import java.io.File

interface NativeEventCallback {
    fun onEvent(json: String)
}

/**
 * JNI + JAWT native bridge attaching Andromeda's pure AppKit Video.js-style AVPlayerLayer
 * and WKWebView trailer player DIRECTLY inside the existing macOS ComposeWindow (zero new windows!).
 */
object MacEmbeddedNativeBridge {
    private var loaded = false
    private var loadAttempted = false

    @JvmStatic
    external fun nativeAttachPlayer(
        awtWindow: Window,
        configJson: String,
        callback: NativeEventCallback,
    ): Boolean

    @JvmStatic
    external fun nativeAttachTrailer(
        awtWindow: Window,
        youtubeId: String,
        title: String,
        callback: NativeEventCallback,
    ): Boolean

    @JvmStatic
    external fun nativeSendCommand(commandJson: String)

    @JvmStatic
    external fun nativeDetach()

    @JvmStatic
    external fun nativeRegisterLifecycleObserver(
        awtWindow: Window,
        callback: NativeEventCallback,
    )

    @JvmStatic
    external fun nativeUnregisterLifecycleObserver()

    fun registerLifecycleObserver(window: Window, onEvent: (String) -> Unit): Boolean {
        if (!ensureLoaded()) return false
        return try {
            nativeRegisterLifecycleObserver(
                window,
                object : NativeEventCallback {
                    override fun onEvent(json: String) {
                        onEvent(json)
                    }
                },
            )
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    fun unregisterLifecycleObserver() {
        if (!loaded) return
        try {
            nativeUnregisterLifecycleObserver()
        } catch (_: UnsatisfiedLinkError) {
            // Older bundled dylib without lifecycle export
        }
    }

    fun isMacOs(): Boolean = System.getProperty("os.name").lowercase().contains("mac")

    @Synchronized
    fun ensureLoaded(): Boolean {
        if (loaded) return true
        if (loadAttempted) return false
        loadAttempted = true
        if (!isMacOs()) return false

        val dylib = locateDylib() ?: return false
        return try {
            // Ensure JAWT is loaded into the JVM process prior to loading our dylib
            runCatching { System.loadLibrary("jawt") }
            System.load(dylib.absolutePath)
            loaded = true
            true
        } catch (t: Throwable) {
            System.err.println("Andromeda: Failed to load ${dylib.absolutePath}: ${t.message}")
            false
        }
    }

    fun locateDylib(): File? {
        val prop = System.getProperty("andromeda.mac.player.dylib")?.takeIf { it.isNotBlank() }?.let { File(it) }
        if (prop != null && prop.isFile) return prop

        val appRes = System.getProperty("compose.application.resources.dir")?.let { File(it, "libAndromedaMacPlayer.dylib") }
        if (appRes != null && appRes.isFile) return appRes

        // Packaged macOS .app bundle: Andromeda.app/Contents/Resources/libAndromedaMacPlayer.dylib
        val javaHome = System.getProperty("java.home")?.let { File(it) }
        if (javaHome != null) {
            var cursor: File? = javaHome
            repeat(6) {
                val c = cursor ?: return@repeat
                if (c.name == "Contents") {
                    val bundled = File(c, "Resources/libAndromedaMacPlayer.dylib")
                    if (bundled.isFile) return bundled
                }
                cursor = c.parentFile
            }
        }
        val codeDir = runCatching {
            File(MacEmbeddedNativeBridge::class.java.protectionDomain.codeSource.location.toURI()).parentFile
        }.getOrNull()
        if (codeDir != null) {
            var cursor: File? = codeDir
            repeat(5) {
                val c = cursor ?: return@repeat
                if (c.name == "Contents") {
                    val bundled = File(c, "Resources/libAndromedaMacPlayer.dylib")
                    if (bundled.isFile) return bundled
                }
                cursor = c.parentFile
            }
        }

        val cwd = File(System.getProperty("user.dir"))
        val candidates = listOf(
            File(cwd, "macos-player/.build/embed/libAndromedaMacPlayer.dylib"),
            File(cwd, "../macos-player/.build/embed/libAndromedaMacPlayer.dylib"),
        )
        return candidates.firstOrNull { it.isFile }
    }
}

class EmbeddedMacPlayerSession(
    private val scope: CoroutineScope,
    private val listener: NativePlayerListener,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun attach(
        window: Window,
        url: String,
        title: String,
        subtitle: String,
        startMs: Long,
        speed: Float,
        streamId: String,
        streamDescription: String,
        providerName: String,
        currentSeason: Int,
        currentEpisode: Int,
        allStreams: List<StreamSource>,
        externalSubtitles: List<SubtitleTrackOption>,
        seasonEpisodes: List<Episode>,
        subStyle: SubtitleStyleConfig,
        headers: Map<String, String>,
        isLive: Boolean = false,
        isTorBox: Boolean = false,
        expectedRuntimeSec: Int? = null,
        isFrench: Boolean = false,
        accentColorHex: String = "#E50914",
        preferredQuality: String = "1080p",
        preferredAudioLang: String = "en",
        preferredSubLang: String = "off",
        suggestionsWhenPaused: Boolean = true,
        castMembers: List<CastMember> = emptyList(),
    ): Boolean {
        if (!MacEmbeddedNativeBridge.ensureLoaded()) return false

        val colorHex = String.format("#%06X", (subStyle.textColorArgb and 0xFFFFFFL))
        val cfg = buildJsonObject {
            put("url", url)
            put("title", title)
            put("subtitle", subtitle)
            put("startMs", startMs)
            put("speed", speed)
            put("subUrl", "")
            put("subSize", subStyle.fontSizeSp)
            put("subColorHex", colorHex)
            put("subBgOpacity", subStyle.bgOpacity)
            put("subOneLine", subStyle.oneLineSubtitles)
            put("subDelayMs", subStyle.syncOffsetMs)
            put("subBottomMarginPct", subStyle.bottomMarginPct)
            put("streamId", streamId)
            put("streamDescription", streamDescription)
            put("providerName", providerName)
            put("currentSeason", currentSeason)
            put("currentEpisode", currentEpisode)
            put("forceRemux", false)
            put("isLive", isLive)
            put("isTorBox", isTorBox)
            put("expectedRuntimeSec", expectedRuntimeSec ?: 0)
            put("isFrench", isFrench)
            put("accentColorHex", accentColorHex)
            put("preferredQuality", preferredQuality)
            put("preferredAudioLang", preferredAudioLang)
            put("preferredSubLang", preferredSubLang)
            put("suggestionsWhenPaused", suggestionsWhenPaused)
            putJsonArray("castStrip") {
                castMembers.filterNot { it.isDirectorOrCreator }.take(6).forEach { a ->
                    addJsonObject {
                        put("name", a.name)
                        put("role", a.role)
                        put("profileUrl", a.profileUrl ?: "")
                    }
                }
            }
            putJsonObject("headers") {
                headers.forEach { (k, v) -> put(k, v) }
            }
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
                    perTierLimit = 6,
                    maxTotal = if (allStreams.any { it.isTorBox }) allStreams.size else 24,
                    pinnedStreamId = streamId,
                    preferredLanguage = preferredAudioLang,
                )
                balancedStreams.forEach { st ->
                    val richSpecs = listOf(
                        if (st.isCamRip) "CAM" else "",
                        st.hdrTag,
                        st.codecTag,
                        st.audioChannels,
                        st.audioLanguage,
                    ).map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(" · ")
                    addJsonObject {
                        put("id", st.id)
                        put("title", st.displayServerName.ifBlank { st.title })
                        put("providerName", st.providerName)
                        put("description", st.description)
                        put("qualityTag", st.qualityTag)
                        put("codecTag", richSpecs)
                        put("sizeTag", st.sizeTag)
                        put("serverGroupKey", st.serverGroupKey)
                        put("forcedSubtitlesLabel", st.forcedSubtitlesLabel)
                        put("isTorBox", !isLive && dev.couchplay.shared.data.sources.TorBoxProvider.isTorBoxStream(st))
                        put("url", st.url)
                        putJsonObject("headers") {
                            st.headers.forEach { (k, v) -> put(k, v) }
                        }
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

        return MacEmbeddedNativeBridge.nativeAttachPlayer(
            awtWindow = window,
            configJson = cfg,
            callback = object : NativeEventCallback {
                override fun onEvent(json: String) {
                    parseEvent(json)
                }
            },
        )
    }

    private fun parseEvent(line: String) {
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
                val oneLine = obj["oneLineSubtitles"]?.jsonPrimitive?.booleanOrNull
                val delayMs = obj["syncOffsetMs"]?.jsonPrimitive?.longOrNull
                if (oneLine != null || delayMs != null) {
                    scope.launch(Dispatchers.Main) {
                        listener.onSubExtrasChanged(oneLine ?: false, delayMs ?: 0L)
                    }
                }
            }
            "audioTrackChanged" -> {
                val lang = obj["lang"]?.jsonPrimitive?.contentOrNull
                val label = obj["label"]?.jsonPrimitive?.contentOrNull
                scope.launch(Dispatchers.Main) { listener.onAudioTrackRemembered(lang, label) }
            }
            "subtitleTrackChanged" -> {
                val lang = obj["lang"]?.jsonPrimitive?.contentOrNull
                val off = obj["off"]?.jsonPrimitive?.booleanOrNull ?: false
                scope.launch(Dispatchers.Main) { listener.onSubtitleTrackRemembered(lang, off) }
            }
            "searchExternalSubs" -> {
                scope.launch(Dispatchers.Main) { listener.onSearchExternalSubtitles() }
            }
            "switchStream" -> {
                val streamId = obj["streamId"]?.jsonPrimitive?.contentOrNull ?: return
                val posMs = obj["posMs"]?.jsonPrimitive?.longOrNull ?: 0L
                scope.launch(Dispatchers.Main) { listener.onRequestStreamSwitch(streamId, posMs) }
            }
            "activeStreamChanged" -> {
                val streamId = obj["streamId"]?.jsonPrimitive?.contentOrNull ?: return
                scope.launch(Dispatchers.Main) { listener.onActiveStreamChanged(streamId) }
            }
            "playEpisode" -> {
                val s = obj["season"]?.jsonPrimitive?.intOrNull ?: return
                val e = obj["episode"]?.jsonPrimitive?.intOrNull ?: return
                scope.launch(Dispatchers.Main) { listener.onRequestEpisodePlay(s, e) }
            }
            "simklConfirm" -> scope.launch(Dispatchers.Main) { listener.onSimklConfirm() }
            "autoPlayCancel" -> scope.launch(Dispatchers.Main) { listener.onAutoPlayCancel() }
            "watchPartyUserAction" -> {
                val playing = obj["isPlaying"]?.jsonPrimitive?.booleanOrNull ?: true
                val posMs = obj["posMs"]?.jsonPrimitive?.longOrNull ?: 0L
                val isSeek = obj["isSeek"]?.jsonPrimitive?.booleanOrNull ?: false
                scope.launch(Dispatchers.Main) { listener.onWatchPartyUserAction(playing, posMs, isSeek) }
            }
            "watchPartyCaption" -> {
                val text = obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                scope.launch(Dispatchers.Main) { listener.onWatchPartyCaption(text) }
            }
            "watchPartyBuffering" -> {
                val buf = obj["buffering"]?.jsonPrimitive?.booleanOrNull ?: false
                scope.launch(Dispatchers.Main) { listener.onWatchPartyBuffering(buf) }
            }
            "watchPartyEndOrLeave" -> scope.launch(Dispatchers.Main) { listener.onWatchPartyEndOrLeave() }
            "watchPartyToggleGuestControls" -> {
                val allow = obj["allow"]?.jsonPrimitive?.booleanOrNull ?: false
                scope.launch(Dispatchers.Main) { listener.onWatchPartyToggleGuestControls(allow) }
            }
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

    fun sendSubtitleStyle(style: SubtitleStyleConfig) {
        if (!MacEmbeddedNativeBridge.ensureLoaded()) return
        val colorHex = String.format("#%06X", (style.textColorArgb and 0xFFFFFFL))
        MacEmbeddedNativeBridge.nativeSendCommand(
            buildJsonObject {
                put("cmd", "subStyle")
                put("fontSizeSp", style.fontSizeSp)
                put("colorHex", colorHex)
                put("bgOpacity", style.bgOpacity)
                put("oneLineSubtitles", style.oneLineSubtitles)
                put("syncOffsetMs", style.syncOffsetMs)
                put("bottomMarginPct", style.bottomMarginPct)
            }.toString(),
        )
    }

    fun sendSkipSegment(type: String?, endMs: Long) {
        if (!MacEmbeddedNativeBridge.ensureLoaded()) return
        MacEmbeddedNativeBridge.nativeSendCommand(
            buildJsonObject {
                put("cmd", "skipSegment")
                put("type", type ?: "")
                put("endMs", endMs)
            }.toString(),
        )
    }

    fun sendCastStrip(cast: List<CastMember>) {
        if (!MacEmbeddedNativeBridge.ensureLoaded()) return
        val actors = cast.filterNot { it.isDirectorOrCreator }.take(6)
        MacEmbeddedNativeBridge.nativeSendCommand(
            buildJsonObject {
                put("cmd", "castStrip")
                put(
                    "cast",
                    kotlinx.serialization.json.buildJsonArray {
                        actors.forEach { a ->
                            add(
                                buildJsonObject {
                                    put("name", a.name)
                                    put("role", a.role)
                                    put("profileUrl", a.profileUrl ?: "")
                                },
                            )
                        }
                    },
                )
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
        if (!MacEmbeddedNativeBridge.ensureLoaded()) return
        MacEmbeddedNativeBridge.nativeSendCommand(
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

    fun sendHideSimklPill() {
        if (!MacEmbeddedNativeBridge.ensureLoaded()) return
        MacEmbeddedNativeBridge.nativeSendCommand(buildJsonObject { put("cmd", "hideSimklPill") }.toString())
    }

    fun sendShowAutoPlayNext(
        episodeId: String,
        season: Int,
        episode: Int,
        label: String,
        title: String,
        thumbnailUrl: String = "",
        secondsLeft: Int,
        totalSeconds: Int,
    ) {
        if (!MacEmbeddedNativeBridge.ensureLoaded()) return
        MacEmbeddedNativeBridge.nativeSendCommand(
            buildJsonObject {
                put("cmd", "showAutoPlayNext")
                put("episodeId", episodeId)
                put("season", season)
                put("episode", episode)
                put("label", label)
                put("title", title)
                put("thumbnailUrl", thumbnailUrl)
                put("secondsLeft", secondsLeft)
                put("totalSeconds", totalSeconds)
            }.toString(),
        )
    }

    fun sendHideAutoPlayNext() {
        if (!MacEmbeddedNativeBridge.ensureLoaded()) return
        MacEmbeddedNativeBridge.nativeSendCommand(buildJsonObject { put("cmd", "hideAutoPlayNext") }.toString())
    }

    fun sendWatchPartyState(session: WatchPartySession?) {
        if (!MacEmbeddedNativeBridge.ensureLoaded()) return
        val payload = if (session == null) {
            buildJsonObject {
                put("cmd", "watchPartyState")
                put("active", false)
            }
        } else {
            buildJsonObject {
                put("cmd", "watchPartyState")
                put("active", true)
                put("roomCode", session.roomCode)
                put("connected", session.connected)
                put("isHost", session.isHost)
                put("caption", session.caption)
                put("canControl", session.canControlPlayback)
                put("allowGuestControls", session.allowGuestControls)
                put("bufferingBy", session.bufferingBy.orEmpty())
                putJsonArray("participants") {
                    session.participants.forEach { p ->
                        addJsonObject {
                            put("id", p.id)
                            put("name", p.name)
                            put("isHost", p.isHost)
                            put("isGuest", p.isGuest)
                            put("isBuffering", p.isBuffering)
                        }
                    }
                }
            }
        }
        MacEmbeddedNativeBridge.nativeSendCommand(payload.toString())
    }

    fun sendWatchPartyApplySync(
        isPlaying: Boolean,
        positionSec: Double,
        forceSeek: Boolean,
        actorName: String? = null,
    ) {
        if (!MacEmbeddedNativeBridge.ensureLoaded()) return
        MacEmbeddedNativeBridge.nativeSendCommand(
            buildJsonObject {
                put("cmd", "watchPartyApplySync")
                put("isPlaying", isPlaying)
                put("positionSec", positionSec.coerceAtLeast(0.0))
                put("forceSeek", forceSeek)
                put("actorName", actorName.orEmpty())
            }.toString(),
        )
    }

    fun detach() {
        if (MacEmbeddedNativeBridge.ensureLoaded()) {
            MacEmbeddedNativeBridge.nativeDetach()
        }
    }
}
