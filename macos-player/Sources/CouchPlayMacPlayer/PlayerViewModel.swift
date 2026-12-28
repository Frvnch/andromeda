import AVFoundation
import AVKit
import Cocoa
import Foundation
import MediaPlayer

struct TrackOption: Identifiable, Equatable {
    let id: Int
    let label: String
    var selected: Bool
    var subtitleClass: ClassifiedSubtitle?

    init(id: Int, label: String, selected: Bool, subtitleClass: ClassifiedSubtitle? = nil) {
        self.id = id
        self.label = label
        self.selected = selected
        self.subtitleClass = subtitleClass
    }
}

struct SessionSubOption: Codable, Identifiable, Equatable {
    let id: String
    let language: String
    let label: String
    let url: String

    init(id: String, language: String = "", label: String, url: String) {
        self.id = id
        self.language = language
        self.label = label
        self.url = url
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? ""
        language = try c.decodeIfPresent(String.self, forKey: .language) ?? ""
        label = try c.decodeIfPresent(String.self, forKey: .label) ?? ""
        url = try c.decodeIfPresent(String.self, forKey: .url) ?? ""
    }
}

enum SubtitleMenuSource: Equatable {
    case embedded(TrackOption)
    case external(SessionSubOption)
}

struct SubtitleMenuEntry: Equatable {
    let displayLabel: String
    let isSelected: Bool
    let source: SubtitleMenuSource
}

struct SessionStreamOption: Codable, Identifiable, Equatable {
    let id: String
    let title: String
    let providerName: String
    let description: String
    let qualityTag: String
    let codecTag: String
    let sizeTag: String
    let serverGroupKey: String
    let forcedSubtitlesLabel: String
    let isTorBox: Bool
    let url: String
    let headers: [String: String]

    init(
        id: String,
        title: String,
        providerName: String = "",
        description: String = "",
        qualityTag: String = "",
        codecTag: String = "",
        sizeTag: String = "",
        serverGroupKey: String = "",
        forcedSubtitlesLabel: String = "",
        isTorBox: Bool = false,
        url: String = "",
        headers: [String: String] = [:]
    ) {
        self.id = id
        self.title = title
        self.providerName = providerName
        self.description = description
        self.qualityTag = qualityTag
        self.codecTag = codecTag
        self.sizeTag = sizeTag
        self.serverGroupKey = serverGroupKey
        self.forcedSubtitlesLabel = forcedSubtitlesLabel
        self.isTorBox = isTorBox
        self.url = url
        self.headers = headers
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(String.self, forKey: .id) ?? ""
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        providerName = try c.decodeIfPresent(String.self, forKey: .providerName) ?? ""
        description = try c.decodeIfPresent(String.self, forKey: .description) ?? ""
        qualityTag = try c.decodeIfPresent(String.self, forKey: .qualityTag) ?? ""
        codecTag = try c.decodeIfPresent(String.self, forKey: .codecTag) ?? ""
        sizeTag = try c.decodeIfPresent(String.self, forKey: .sizeTag) ?? ""
        serverGroupKey = try c.decodeIfPresent(String.self, forKey: .serverGroupKey) ?? ""
        forcedSubtitlesLabel = try c.decodeIfPresent(String.self, forKey: .forcedSubtitlesLabel) ?? ""
        isTorBox = try c.decodeIfPresent(Bool.self, forKey: .isTorBox) ?? false
        url = try c.decodeIfPresent(String.self, forKey: .url) ?? ""
        headers = try c.decodeIfPresent([String: String].self, forKey: .headers) ?? [:]
    }
}

struct SessionEpisodeOption: Codable, Identifiable, Equatable {
    let id: String
    let season: Int
    let episode: Int
    let title: String
}

struct SessionCastEntry: Codable {
    var name: String = ""
    var role: String = ""
    var profileUrl: String = ""

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        name = try c.decodeIfPresent(String.self, forKey: .name) ?? ""
        role = try c.decodeIfPresent(String.self, forKey: .role) ?? ""
        profileUrl = try c.decodeIfPresent(String.self, forKey: .profileUrl) ?? ""
    }
}

struct EmbeddedPlayerConfig: Codable {
    var url: String = ""
    var title: String = "Andromeda"
    var subtitle: String = ""
    var startMs: Int64 = 0
    var speed: Float = 1.0
    var subUrl: String = ""
    var subSize: Float = 18.0
    var subColorHex: String = "#FFFFFF"
    var subBgOpacity: Float = 0.35
    var subOneLine: Bool = true
    var subDelayMs: Int = 0
    var subBottomMarginPct: Float = 0.08
    var headers: [String: String] = [:]
    var streamId: String = ""
    var streamDescription: String = ""
    var providerName: String = ""
    var currentSeason: Int = 0
    var currentEpisode: Int = 0
    var externalSubtitles: [SessionSubOption] = []
    var streams: [SessionStreamOption] = []
    var episodes: [SessionEpisodeOption] = []
    var forceRemux: Bool = false
    var isLive: Bool = false
    var isTorBox: Bool = false
    var expectedRuntimeSec: Int = 0
    var isFrench: Bool = false
    var accentColorHex: String = "#F59E0B"
    var preferredQuality: String = "1080p"
    var preferredAudioLang: String = "en"
    var preferredSubLang: String = "off"
    var suggestionsWhenPaused: Bool = true
    var castStrip: [SessionCastEntry] = []

    init() {}

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        url = try c.decodeIfPresent(String.self, forKey: .url) ?? ""
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? "Andromeda"
        subtitle = try c.decodeIfPresent(String.self, forKey: .subtitle) ?? ""
        startMs = try c.decodeIfPresent(Int64.self, forKey: .startMs) ?? 0
        speed = try c.decodeIfPresent(Float.self, forKey: .speed) ?? 1.0
        subUrl = try c.decodeIfPresent(String.self, forKey: .subUrl) ?? ""
        subSize = try c.decodeIfPresent(Float.self, forKey: .subSize) ?? 18.0
        subColorHex = try c.decodeIfPresent(String.self, forKey: .subColorHex) ?? "#FFFFFF"
        subBgOpacity = try c.decodeIfPresent(Float.self, forKey: .subBgOpacity) ?? 0.35
        subOneLine = try c.decodeIfPresent(Bool.self, forKey: .subOneLine) ?? true
        subDelayMs = try c.decodeIfPresent(Int.self, forKey: .subDelayMs) ?? 0
        subBottomMarginPct = try c.decodeIfPresent(Float.self, forKey: .subBottomMarginPct) ?? 0.08
        headers = try c.decodeIfPresent([String: String].self, forKey: .headers) ?? [:]
        streamId = try c.decodeIfPresent(String.self, forKey: .streamId) ?? ""
        streamDescription = try c.decodeIfPresent(String.self, forKey: .streamDescription) ?? ""
        providerName = try c.decodeIfPresent(String.self, forKey: .providerName) ?? ""
        currentSeason = try c.decodeIfPresent(Int.self, forKey: .currentSeason) ?? 0
        currentEpisode = try c.decodeIfPresent(Int.self, forKey: .currentEpisode) ?? 0
        externalSubtitles = try c.decodeIfPresent([SessionSubOption].self, forKey: .externalSubtitles) ?? []
        streams = try c.decodeIfPresent([SessionStreamOption].self, forKey: .streams) ?? []
        episodes = try c.decodeIfPresent([SessionEpisodeOption].self, forKey: .episodes) ?? []
        forceRemux = try c.decodeIfPresent(Bool.self, forKey: .forceRemux) ?? false
        isLive = try c.decodeIfPresent(Bool.self, forKey: .isLive) ?? false
        isTorBox = try c.decodeIfPresent(Bool.self, forKey: .isTorBox) ?? false
        expectedRuntimeSec = try c.decodeIfPresent(Int.self, forKey: .expectedRuntimeSec) ?? 0
        isFrench = try c.decodeIfPresent(Bool.self, forKey: .isFrench) ?? false
        accentColorHex = try c.decodeIfPresent(String.self, forKey: .accentColorHex) ?? "#F59E0B"
        preferredQuality = try c.decodeIfPresent(String.self, forKey: .preferredQuality) ?? "1080p"
        preferredAudioLang = try c.decodeIfPresent(String.self, forKey: .preferredAudioLang) ?? "en"
        preferredSubLang = try c.decodeIfPresent(String.self, forKey: .preferredSubLang) ?? "off"
        suggestionsWhenPaused = try c.decodeIfPresent(Bool.self, forKey: .suggestionsWhenPaused) ?? true
        castStrip = try c.decodeIfPresent([SessionCastEntry].self, forKey: .castStrip) ?? []
    }
}

enum PlayerPopover: Equatable {
    case subtitles
    case audio
    case quality
    case streams
    case episodes
    case watchParty
}

private struct ProbedAudioStream {
    let ordinal: Int
    let streamIndex: Int
    let codecName: String
    let channels: Int
    let label: String
    let classified: ClassifiedAudioTrack?
}

private struct ProbedSubStream {
    let ordinal: Int
    let streamIndex: Int
    let codecName: String
    let label: String
    let classified: ClassifiedSubtitle
}

private struct ProbedMediaInfo {
    let formatName: String
    let durationSec: Double
    let videoStreamIndex: Int?
    let videoCodec: String
    let videoTag: String
    let videoPixFmt: String
    let dvProfile: Int?
    let audioStreams: [ProbedAudioStream]
    let textSubStreams: [ProbedSubStream]
}

final class PlayerViewModel: NSObject, AVPictureInPictureControllerDelegate, AVPlayerItemLegibleOutputPushDelegate {
    let config: EmbeddedPlayerConfig
    let player = AVPlayer()

    var title: String
    var subtitle: String
    var isPlaying: Bool = true
    var isBuffering: Bool = true
    var errorMessage: String? = nil
    var statusNote: String? = nil
    var positionSec: Double = 0
    var durationSec: Double = 0
    var detectedLiveStream: Bool = false
    var liveEdgeSec: Double = 0
    var liveSeekable: Bool = false
    var behindLiveSec: Double = 0
    var volume: Float = 1.0
    var isMuted: Bool = false
    var speed: Float

    // Strictly explicit live flag from launch config — never promote VOD movies/episodes to live on transient duration
    var isLiveStream: Bool { config.isLive }
    var isBehindLive: Bool { isLiveStream && behindLiveSec > 18.0 }
    var safeLiveEdgeSec: Double { max(0.0, liveEdgeSec - 10.0) }
    var liveBadgeText: String { config.isFrench ? "DIRECT" : "LIVE" }
    var backToLiveText: String { config.isFrench ? "Retour au direct" : "Back to Live" }

    var hudVisible: Bool = true
    var activePopover: PlayerPopover? = nil
    var isFullscreen: Bool = false

    var audioTracks: [TrackOption] = []
    var embeddedSubTracks: [TrackOption] = []
    var externalSubtitles: [SessionSubOption] = []
    var streams: [SessionStreamOption] = []
    var episodes: [SessionEpisodeOption] = []
    var currentStreamId: String = ""
    var currentSeason: Int = 0
    var currentEpisode: Int = 0

    // Subtitles
    var selectedSubKey: String = "off"
    var subSize: Float
    var subColorHex: String
    var subBgOpacity: Float
    var subOneLine: Bool = true
    var subDelayMs: Int = 0
    var subBottomMarginPct: Float = 0.08
    var selectedQualityFilter: String = ""
    struct CastStripActor: Equatable {
        let name: String
        let role: String
        let profileUrl: String
    }

    var skipSegmentType: String = ""
    var skipSegmentEndMs: Int64 = 0
    var castStripActors: [CastStripActor] = []
    private var didAutoSelectExternalSub: Bool = false
    private var lastEnabledSubKey: String? = nil
    var currentSubtitleText: String = "" {
        didSet { if oldValue != currentSubtitleText { publishCaption() } }
    }
    var partyCaption = ""
    private var embeddedCaption = ""
    private var publishedCaption: String?

    private func publishCaption() {
        guard wpActive, wpIsHost, wpConnected else {
            publishedCaption = nil
            return
        }
        let text = selectedSubKey == "off" ? "" :
            (selectedSubKey.hasPrefix("emb:") && !isUsingRemux ? embeddedCaption : currentSubtitleText)
        guard publishedCaption != text else { return }
        publishedCaption = text
        emitJson(["type": "watchPartyCaption", "text": text])
    }

    func legibleOutput(_ output: AVPlayerItemLegibleOutput, didOutputAttributedStrings strings: [NSAttributedString],
                       nativeSampleBuffers: [Any], forItemTime itemTime: CMTime) {
        guard player.currentItem?.outputs.contains(output) == true else { return }
        embeddedCaption = strings.map { $0.string }.joined(separator: "\n")
        publishCaption()
    }

    // Watch Party (Authoritative Sync + HUD State)
    struct WatchPartyParticipantEntry: Equatable {
        let id: String
        let name: String
        let isHost: Bool
        let isGuest: Bool
        let isBuffering: Bool
    }
    var wpActive: Bool = false
    var wpRoomCode: String = ""
    var wpConnected: Bool = false
    var wpIsHost: Bool = false
    var wpCanControl: Bool = true
    var wpAllowGuestControls: Bool = false
    var wpBufferingBy: String = ""
    var wpParticipants: [WatchPartyParticipantEntry] = []
    private var isApplyingRemoteSync: Bool = false
    private var wpRemoteGuardWorkItem: DispatchWorkItem?
    private var lastReportedBuffering: Bool = false

    // macOS Display Sleep Assertion (ProcessInfo activity, zero extra IOKit link flags)
    private var displaySleepActivity: NSObjectProtocol?

    // In-window Overlays
    var simklVisible: Bool = false
    var simklTitle: String = ""
    var simklSubtitle: String = ""
    var simklConfirmed: Bool = false
    var simklConfirmedMsg: String = ""
    var simklCountdownFrac: Double = 1.0

    var autoPlayVisible: Bool = false
    var autoPlayEpLabel: String = ""
    var autoPlayEpTitle: String = ""
    var autoPlayThumbUrl: String = ""
    var autoPlaySecondsLeft: Int = 10
    var autoPlayTotalSeconds: Int = 10
    private var autoPlayEpId: String = ""
    private var autoPlaySeason: Int = 0
    private var autoPlayEpisode: Int = 0

    // Toast feedback
    var toastSymbol: String? = nil
    var toastLabel: String? = nil

    // PiP & Render Engine
    var isMpvActive: Bool = MpvEngine.isAvailable
    var videoWidth: Int = 0
    var videoHeight: Int = 0
    var failedStreamIds: Set<String> = []
    var failedStreamUrls: Set<String> = []
    var durationRejectedStreamIds: Set<String> = []
    var manualOverrideStreamIds: Set<String> = []
    private var currentStreamDurationRejected: Bool = false
    private var durationValidatedGen: Int = -1
    private var lastValidPositionSec: Double = 0
    var autoFailoverActive: Bool = true
    var pipSupported: Bool = false
    var pipActive: Bool = false
    private var pipController: AVPictureInPictureController?
    private var pipPossibleObserver: NSKeyValueObservation?
    private weak var playerLayerRef: AVPlayerLayer?
    private weak var mpvLayerRef: MpvOpenGLLayer?
    private var mpvEngine: MpvEngine?
    private var mpvLastTickSec: Int = -1
    private var serverWatchdogWorkItem: DispatchWorkItem?
    private var audioOnlyWatchdogWorkItem: DispatchWorkItem?
    private var serverAttemptGen: Int = 0
    private var currentServerVerified: Bool = false
    private var didFailoverFromInitial: Bool = false

    weak var window: NSWindow?
    var onStateChanged: (() -> Void)?
    var onPopoverChanged: (() -> Void)?
    var onHudVisibilityChanged: ((Bool) -> Void)?
    var onRequestClose: (() -> Void)?
    var onRequireAvPlayerFallback: (() -> Void)?
    var eventSink: ((String) -> Void)?

    private var cues: [SubtitleCue] = []
    private var timeObserver: Any?
    private var itemStatusObserver: NSKeyValueObservation?
    private var timeControlObserver: NSKeyValueObservation?
    private var hideHudWorkItem: DispatchWorkItem?
    private var toastWorkItem: DispatchWorkItem?
    private var seekDebounceWorkItem: DispatchWorkItem?

    // Remux / Probe / Subtitle Extraction State
    private var probedInfo: ProbedMediaInfo?
    private var isUsingRemux: Bool = false
    private var forceVideoTranscode: Bool = false
    private var remuxOffsetSec: Double = 0
    private var probedDurationSec: Double = 0
    private var selectedAudioOrdinal: Int = 0
    private var selectedEmbeddedSubOrdinal: Int? = nil
    private var remuxGeneration: Int = 0
    private var isCleanedUp: Bool = false
    private var videoConfirmedDisplaying: Bool = false
    private var blackVideoFallbackTriggered: Bool = false

    private var ffmpegProc: Process?
    private var hlsServer: LocalHlsServer?
    private var tempHlsDir: URL?
    private var subExtractProc: Process?
    private var subExtractTimer: Timer?
    private var tempSubFile: URL?
    private var externalSubTask: URLSessionDataTask?

    private var didSeekInitial = false
    private var readyEmitted = false
    private var endedEmitted = false
    private var remoteCommandTokens: [(MPRemoteCommand, Any)] = []

    init(config: EmbeddedPlayerConfig) {
        self.config = config
        self.title = config.title
        self.subtitle = config.subtitle
        self.speed = config.speed
        self.subSize = config.subSize
        self.subColorHex = config.subColorHex
        self.subBgOpacity = config.subBgOpacity
        self.subOneLine = config.subOneLine
        self.subDelayMs = config.subDelayMs
        self.subBottomMarginPct = config.subBottomMarginPct
        self.castStripActors = config.castStrip.compactMap { entry in
            let n = entry.name.trimmingCharacters(in: .whitespacesAndNewlines)
            let r = entry.role.trimmingCharacters(in: .whitespacesAndNewlines)
            let p = entry.profileUrl.trimmingCharacters(in: .whitespacesAndNewlines)
            guard !n.isEmpty else { return nil }
            return CastStripActor(name: n, role: r, profileUrl: p)
        }
        self.externalSubtitles = filterAndSortExternalSubtitles(config.externalSubtitles)
        self.streams = config.streams
        self.episodes = config.episodes
        self.currentStreamId = config.streamId
        self.currentSeason = config.currentSeason
        self.currentEpisode = config.currentEpisode
        if let activeSt = config.streams.first(where: { $0.id == config.streamId }),
           !activeSt.qualityTag.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            self.selectedQualityFilter = activeSt.qualityTag.trimmingCharacters(in: .whitespacesAndNewlines)
        } else {
            self.selectedQualityFilter = config.preferredQuality
        }
        super.init()

        if !config.subUrl.isEmpty,
           self.externalSubtitles.contains(where: { $0.url == config.subUrl }) {
            self.selectedSubKey = "ext:\(config.subUrl)"
        }
    }

    deinit {
        if !isCleanedUp {
            isCleanedUp = true
            externalSubTask?.cancel()
            externalSubTask = nil
            subExtractTimer?.invalidate()
            subExtractTimer = nil
            mpvEngine?.destroy()
            mpvEngine = nil
            stopSubtitleExtraction()
            stopActiveRemux()
            teardownRemoteMediaCommands()
            NotificationCenter.default.removeObserver(self)
        }
        if let token = displaySleepActivity {
            ProcessInfo.processInfo.endActivity(token)
            displaySleepActivity = nil
        }
    }

    private func updateDisplaySleepAssertion() {
        let shouldHold = !isCleanedUp && isPlaying && errorMessage == nil
        if shouldHold {
            if displaySleepActivity == nil {
                displaySleepActivity = ProcessInfo.processInfo.beginActivity(
                    options: [.idleDisplaySleepDisabled, .idleSystemSleepDisabled, .userInitiated],
                    reason: "Andromeda active video playback"
                )
            }
        } else if let token = displaySleepActivity {
            ProcessInfo.processInfo.endActivity(token)
            displaySleepActivity = nil
        }
    }

    func start() {
        setupRemoteMediaCommands()
        updateDisplaySleepAssertion()
        if !config.subUrl.isEmpty,
           externalSubtitles.contains(where: { $0.url == config.subUrl }) {
            loadExternalSubtitles(urlStr: config.subUrl)
        }
        if isMpvActive, let glLayer = mpvLayerRef, startMpvPlayback(layer: glLayer) {
            scheduleHudHide()
            updateNowPlayingInfo()
            notifyState()
            return
        }
        // Belt-and-suspenders: if libmpv ever couldn't start, guarantee an AVPlayerLayer is mounted!
        isMpvActive = false
        onRequireAvPlayerFallback?()
        prepareAndPlay()
        scheduleHudHide()
        updateNowPlayingInfo()
        notifyState()
    }

    func attachMpvLayer(_ layer: MpvOpenGLLayer) {
        mpvLayerRef = layer
    }

    private func cleanServerShortName(_ st: SessionStreamOption, index: Int) -> String {
        let raw = st.title.isEmpty ? st.providerName : st.title
        let single = raw
            .replacingOccurrences(of: "\r\n", with: " · ")
            .replacingOccurrences(of: "\n", with: " · ")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        let serverWord = config.isFrench ? "Serveur" : "Server"
        let prefix = single.isEmpty ? "\(serverWord) \(index + 1)" : String(single.prefix(28))
        return st.qualityTag.isEmpty || prefix.lowercased().contains(st.qualityTag.lowercased())
            ? prefix
            : "\(prefix) \(st.qualityTag)"
    }

    private func cancelServerWatchdogs() {
        serverWatchdogWorkItem?.cancel()
        serverWatchdogWorkItem = nil
        audioOnlyWatchdogWorkItem?.cancel()
        audioOnlyWatchdogWorkItem = nil
    }

    private func armServerWatchdog(forStreamId streamId: String) {
        cancelServerWatchdogs()
        serverAttemptGen += 1
        let gen = serverAttemptGen
        currentServerVerified = false
        videoWidth = 0
        videoHeight = 0

        let idx = streams.firstIndex(where: { $0.id == streamId }) ?? 0
        let total = max(1, streams.count)
        let serverWord = config.isFrench ? "Serveur" : "Server"
        let label = streams.indices.contains(idx) ? cleanServerShortName(streams[idx], index: idx) : "\(serverWord) 1"
        statusNote = total > 1
            ? (config.isFrench ? "Test du serveur \(idx + 1)/\(total) · \(label)..." : "Testing Server \(idx + 1)/\(total) · \(label)...")
            : (config.isFrench ? "Connexion au serveur..." : "Connecting to server...")
        notifyState()

        // 10s connection watchdog: if this server doesn't open playable video within 10s, auto-advance!
        let timeoutWork = DispatchWorkItem { [weak self] in
            guard let self, !self.isCleanedUp, self.serverAttemptGen == gen, !self.currentServerVerified else { return }
            mpvDiagLog("Server watchdog timeout (10s) on streamId=\(streamId) — trying next server")
            self.handleServerAttemptFailure(reason: "Server timed out after 10s")
        }
        serverWatchdogWorkItem = timeoutWork
        DispatchQueue.main.asyncAfter(deadline: .now() + 10.0, execute: timeoutWork)
    }

    private func currentStreamUrl() -> String {
        if let st = streams.first(where: { $0.id == currentStreamId }), !st.url.isEmpty {
            return st.url
        }
        return config.url
    }

    private func isCurrentStreamTorBox() -> Bool {
        if isLiveStream { return false }
        if let st = streams.first(where: { $0.id == currentStreamId }) {
            return st.isTorBox
        }
        return config.isTorBox
    }

    private func isTorBoxDurationValid(_ actualDurationSec: Double) -> Bool {
        guard isCurrentStreamTorBox(), !isLiveStream else { return true }
        guard actualDurationSec.isFinite, actualDurationSec > 0 else { return true }
        let expected = config.expectedRuntimeSec
        if expected > 0 {
            if expected >= 600 && actualDurationSec < 120.0 { return false }
            if actualDurationSec < Double(expected) * 0.55 { return false }
            if actualDurationSec > Double(expected) * 2.2 { return false }
            return true
        }
        return actualDurationSec >= 180.0
    }

    @discardableResult
    private func validateTorBoxDurationIfNeeded(_ actualDurationSec: Double) -> Bool {
        guard !isLiveStream, actualDurationSec.isFinite, actualDurationSec > 0 else { return false }
        guard durationValidatedGen != serverAttemptGen else {
            return currentStreamDurationRejected
        }
        durationValidatedGen = serverAttemptGen
        if isTorBoxDurationValid(actualDurationSec) {
            return false
        }
        currentStreamDurationRejected = true
        if !currentStreamId.isEmpty {
            durationRejectedStreamIds.insert(currentStreamId)
        }
        if activePopover == .streams { onPopoverChanged?() }

        if manualOverrideStreamIds.contains(currentStreamId) {
            // Respect explicit manual user choice, keeping watched/progress writes suppressed.
            let total = max(0, Int(actualDurationSec))
            let mins = total / 60
            let secs = total % 60
            showToast(
                symbol: "exclamationmark.triangle.fill",
                text: config.isFrench
                    ? "Clip TorBox court (\(mins)m \(secs)s) — peut-être encore en téléchargement"
                    : "Short TorBox clip (\(mins)m \(secs)s) — may still be downloading",
                durationSec: 3.2
            )
            return false
        }

        cancelServerWatchdogs()
        mpvEngine?.stopPlayback()
        if mpvEngine == nil {
            player.pause()
            player.replaceCurrentItem(with: nil)
        }
        if !currentStreamId.isEmpty {
            failedStreamIds.insert(currentStreamId)
        }
        let badUrl = currentStreamUrl()
        if !badUrl.isEmpty {
            failedStreamUrls.insert(badUrl)
        }
        mpvDiagLog("Rejecting TorBox streamId=\(currentStreamId) dur=\(Int(actualDurationSec))s expected=\(config.expectedRuntimeSec)s")

        if autoFailoverActive, let next = findNextUntriedServer() {
            didFailoverFromInitial = true
            showToast(
                symbol: "arrow.triangle.2.circlepath",
                text: config.isFrench
                    ? "Serveur TorBox en téléchargement — essai du suivant..."
                    : "TorBox stream still downloading — trying next server...",
                durationSec: 3.2
            )
            switchToServerInPlace(next, autoTesting: true)
        } else {
            handleServerAttemptFailure(
                reason: config.isFrench
                    ? "Tous les serveurs TorBox sont encore en téléchargement ou invalides."
                    : "All TorBox servers are still downloading or returned invalid clips."
            )
        }
        return true
    }

    private func markCurrentServerVerifiedIfReady() {
        guard !currentServerVerified, !currentStreamDurationRejected else { return }
        guard videoWidth > 16 && videoHeight > 16 else { return }
        currentServerVerified = true
        cancelServerWatchdogs()
        isBuffering = false
        statusNote = nil
        errorMessage = nil
        if didFailoverFromInitial {
            let idx = streams.firstIndex(where: { $0.id == currentStreamId }) ?? 0
            let total = max(1, streams.count)
            showToast(
                symbol: "checkmark.circle.fill",
                text: config.isFrench ? "Connecté · Serveur \(idx + 1)/\(total)" : "Connected · Server \(idx + 1)/\(total)"
            )
            didFailoverFromInitial = false
        }
        emitJson(["type": "activeStreamChanged", "streamId": currentStreamId])
        if activePopover == .streams { onPopoverChanged?() }
        notifyState()
    }

    private func handleServerAttemptFailure(reason: String) {
        cancelServerWatchdogs()
        if !currentStreamId.isEmpty {
            failedStreamIds.insert(currentStreamId)
        }
        let failedUrl = currentStreamUrl()
        if !failedUrl.isEmpty {
            failedStreamUrls.insert(failedUrl)
        }
        if activePopover == .streams { onPopoverChanged?() }

        if autoFailoverActive, let next = findNextUntriedServer() {
            didFailoverFromInitial = true
            switchToServerInPlace(next, autoTesting: true)
            return
        }

        // All candidate servers exhausted -> surface clear error card with Auto-Test & Switch Server buttons
        isBuffering = false
        isPlaying = false
        statusNote = nil
        updateDisplaySleepAssertion()
        let total = max(1, streams.count)
        errorMessage = total > 1
            ? "Tested \(failedStreamIds.count)/\(total) servers — \(reason)"
            : reason
        emitJson(["type": "error", "message": errorMessage ?? reason])
        notifyState()
    }

    private func isLikelyDolbyVisionOnly(_ stream: SessionStreamOption) -> Bool {
        let combined = "\(stream.title) \(stream.description) \(stream.codecTag)".uppercased()
        let hasDv = combined.range(of: #"\b(DV|DOLBY[ ._-]?VISION|DOVI)\b"#, options: .regularExpression) != nil
        let hasHdrFallback = combined.contains("HDR10") || combined.range(of: #"\bHDR\b"#, options: .regularExpression) != nil
        return hasDv && !hasHdrFallback
    }

    private func findNextUntriedServer() -> SessionStreamOption? {
        guard !streams.isEmpty else { return nil }
        let startIdx = (streams.firstIndex(where: { $0.id == currentStreamId }) ?? -1) + 1
        // Pass 1: Prefer untried servers that are NOT Dolby Vision-only (avoids green/purple Profile 5 in vo=libmpv)
        for offset in 0..<streams.count {
            let candidate = streams[(startIdx + offset) % streams.count]
            if !failedStreamIds.contains(candidate.id) &&
                !failedStreamUrls.contains(candidate.url) &&
                !candidate.url.isEmpty &&
                !isLikelyDolbyVisionOnly(candidate) {
                return candidate
            }
        }
        // Pass 2: Fall back to any remaining untried server
        for offset in 0..<streams.count {
            let candidate = streams[(startIdx + offset) % streams.count]
            if !failedStreamIds.contains(candidate.id) && !failedStreamUrls.contains(candidate.url) && !candidate.url.isEmpty {
                return candidate
            }
        }
        return nil
    }

    private func switchToServerInPlace(_ stream: SessionStreamOption, autoTesting: Bool) {
        guard let mpv = mpvEngine, !stream.url.isEmpty else {
            // Fallback to Kotlin-side switch if URL isn't embedded or AVPlayer mode
            emitJson([
                "type": "switchStream",
                "streamId": stream.id,
                "posMs": Int64(positionSec * 1000.0),
            ])
            return
        }

        currentStreamId = stream.id
        currentStreamDurationRejected = false
        durationValidatedGen = -1
        durationSec = 0
        isBuffering = true
        isPlaying = true
        errorMessage = nil
        endedEmitted = false
        readyEmitted = false
        if currentSeason <= 0 {
            let parts = [stream.providerName, stream.qualityTag].filter { !$0.isEmpty }
            if !parts.isEmpty { subtitle = parts.joined(separator: " · ") }
        }

        let resumeSec = isLiveStream
            ? 0.0
            : (lastValidPositionSec > 0.5 ? lastValidPositionSec : (config.startMs > 500 ? Double(config.startMs) / 1000.0 : 0.0))
        armServerWatchdog(forStreamId: stream.id)
        if !autoTesting {
            didFailoverFromInitial = false
        }
        mpv.loadNewServer(url: stream.url, headers: stream.headers, startSec: resumeSec, isLive: isLiveStream)
        if activePopover == .streams { onPopoverChanged?() }
        notifyState()
    }

    func startAutoServerTest() {
        closePopover()
        autoFailoverActive = true
        manualOverrideStreamIds.removeAll()
        durationRejectedStreamIds.removeAll()
        currentStreamDurationRejected = false
        // If every server was already tried, reset so the user can re-test from Server 1
        if findNextUntriedServer() == nil {
            failedStreamIds.removeAll()
            failedStreamUrls.removeAll()
        }
        if let next = findNextUntriedServer() {
            didFailoverFromInitial = true
            switchToServerInPlace(next, autoTesting: true)
        } else if let first = streams.first {
            failedStreamIds.removeAll()
            failedStreamUrls.removeAll()
            didFailoverFromInitial = true
            switchToServerInPlace(first, autoTesting: true)
        }
    }

    private func startMpvPlayback(layer: MpvOpenGLLayer) -> Bool {
        guard let engine = MpvEngine() else { return false }
        mpvEngine = engine
        isBuffering = true
        errorMessage = nil
        mpvLastTickSec = -1
        readyEmitted = false
        endedEmitted = false
        failedStreamIds.removeAll()
        failedStreamUrls.removeAll()
        durationRejectedStreamIds.removeAll()
        manualOverrideStreamIds.removeAll()
        currentStreamDurationRejected = false
        autoFailoverActive = true
        didFailoverFromInitial = false

        engine.onUnsupportedDolbyVision = { [weak self] in
            guard let self, !self.isCleanedUp else { return }
            self.currentServerVerified = false
            self.autoFailoverActive = true
            self.statusNote = "Skipping Dolby Vision stream — switching server..."
            self.notifyState()
            self.handleServerAttemptFailure(reason: "Dolby Vision Profile 5 is not supported on macOS")
        }

        engine.onFileLoaded = { [weak self] in
            guard let self, !self.isCleanedUp else { return }
            if self.durationSec > 0 && self.validateTorBoxDurationIfNeeded(self.durationSec) {
                return
            }
            self.isBuffering = false
            self.errorMessage = nil
            self.isPlaying = true
            self.updateDisplaySleepAssertion()
            self.scheduleHudHide()
            if !self.readyEmitted {
                self.readyEmitted = true
                let audioPayload: [[String: Any]] = self.audioTracks.map {
                    ["index": $0.id, "label": $0.label, "selected": $0.selected]
                }
                let subPayload: [[String: Any]] = self.embeddedSubTracks.map {
                    ["index": $0.id, "label": $0.label, "selected": $0.selected]
                }
                self.emitJson(["type": "ready", "audioTracks": audioPayload, "subTracks": subPayload])
            }
            if self.videoWidth > 16 && self.videoHeight > 16 {
                self.markCurrentServerVerifiedIfReady()
            } else {
                // File loaded, give video decoder up to 4s to produce dimensions — if audio-only, auto-failover!
                let gen = self.serverAttemptGen
                self.audioOnlyWatchdogWorkItem?.cancel()
                let check = DispatchWorkItem { [weak self] in
                    guard let self, !self.isCleanedUp, self.serverAttemptGen == gen, !self.currentServerVerified else { return }
                    if self.videoWidth <= 16 || self.videoHeight <= 16 {
                        mpvDiagLog("Audio-only / zero video dimensions after 4s — advancing to next server")
                        self.handleServerAttemptFailure(reason: "Server had no playable video track")
                    } else {
                        self.markCurrentServerVerifiedIfReady()
                    }
                }
                self.audioOnlyWatchdogWorkItem = check
                DispatchQueue.main.asyncAfter(deadline: .now() + 4.0, execute: check)
            }
            self.notifyState()
        }

        engine.onTimePosChanged = { [weak self] pos in
            guard let self, !self.isCleanedUp else { return }
            self.positionSec = pos
            if pos > 0.1 && self.videoWidth > 16 && self.videoHeight > 16 {
                self.markCurrentServerVerifiedIfReady()
            } else if pos > 0.05 && self.currentServerVerified && self.statusNote != nil {
                self.statusNote = nil
                self.isBuffering = false
            }
            if self.isLiveStream {
                self.liveEdgeSec = max(self.liveEdgeSec, pos)
                self.behindLiveSec = max(0.0, self.liveEdgeSec - pos)
                self.notifyState()
                return
            }
            self.updateSubtitleText(posMs: Int64(pos * 1000.0))
            self.notifyState()

            let secBucket = Int(pos)
            if secBucket != self.mpvLastTickSec && !self.currentStreamDurationRejected {
                self.mpvLastTickSec = secBucket
                if pos > 0.5 { self.lastValidPositionSec = pos }
                self.emitJson([
                    "type": "tick",
                    "posMs": Int64(pos * 1000.0),
                    "durMs": Int64(self.durationSec * 1000.0),
                    "playing": self.isPlaying,
                ])
            }
        }

        engine.onDurationChanged = { [weak self] dur in
            guard let self, !self.isCleanedUp else { return }
            self.durationSec = dur
            if self.isLiveStream {
                self.liveEdgeSec = max(self.liveEdgeSec, dur)
                self.behindLiveSec = max(0.0, self.liveEdgeSec - self.positionSec)
            } else if dur > 0 {
                if self.validateTorBoxDurationIfNeeded(dur) {
                    return
                }
            }
            self.updateNowPlayingInfo()
            self.notifyState()
        }

        engine.onLiveMetricsChanged = { [weak self] cacheEnd, seekable, _ in
            guard let self, !self.isCleanedUp, self.isLiveStream else { return }
            self.liveSeekable = seekable
            let head = max(cacheEnd, self.durationSec, self.positionSec)
            if head > 0 {
                self.liveEdgeSec = max(self.liveEdgeSec, head)
                self.behindLiveSec = max(0.0, self.liveEdgeSec - self.positionSec)
            }
            self.notifyState()
        }

        engine.onCaptionChanged = { [weak self] text in
            guard let self, !self.isCleanedUp else { return }
            self.embeddedCaption = text
            self.publishCaption()
        }
        engine.onPauseChanged = { [weak self] paused in
            guard let self, !self.isCleanedUp else { return }
            self.isPlaying = !paused
            self.updateDisplaySleepAssertion()
            if self.isPlaying {
                self.scheduleHudHide()
            } else {
                self.revealHud(autoHide: false)
                if !self.isLiveStream && !self.currentStreamDurationRejected && self.durationSec > 0 {
                    self.emitJson([
                        "type": "tick",
                        "posMs": Int64(self.positionSec * 1000.0),
                        "durMs": Int64(self.durationSec * 1000.0),
                        "playing": false,
                    ])
                }
            }
            self.updateNowPlayingInfo()
            self.notifyState()
        }

        engine.onBufferingChanged = { [weak self] buffering in
            guard let self, !self.isCleanedUp else { return }
            let effective = buffering && self.errorMessage == nil
            self.isBuffering = effective
            if self.readyEmitted && self.wpActive && !self.isApplyingRemoteSync && effective != self.lastReportedBuffering {
                self.lastReportedBuffering = effective
                self.emitJson(["type": "watchPartyBuffering", "buffering": effective])
            }
            self.notifyState()
        }

        engine.onTracksUpdated = { [weak self] audio, subs in
            guard let self, !self.isCleanedUp else { return }
            self.audioTracks = audio.isEmpty
                ? [TrackOption(id: 1, label: self.config.isFrench ? "Audio par défaut" : "Default Audio", selected: true)]
                : audio
            self.embeddedSubTracks = subs
            if let activeEmb = subs.first(where: { $0.selected }) {
                self.selectedSubKey = "emb:\(activeEmb.id)"
            } else if self.selectedSubKey.hasPrefix("emb:") {
                self.selectedSubKey = "off"
            }
            // If no embedded subtitle matched (or auto-forced found none embedded), try external subtitles once
            // without overwriting the user's full-subtitle preference.
            if !self.didAutoSelectExternalSub && self.selectedSubKey == "off" && !self.config.isLive && !self.externalSubtitles.isEmpty {
                self.didAutoSelectExternalSub = true
                if let match = pickStartupSubtitleTrack(
                    tracks: self.externalSubtitles,
                    preferredSubLang: self.config.preferredSubLang,
                    preferredAudioOrAppLang: self.config.preferredAudioLang,
                    languageOf: { $0.language },
                    labelOf: { $0.label },
                    isExternalOf: { _ in true }
                ) {
                    self.selectExternalSubtitle(match, remember: false)
                }
            }
            if self.activePopover == .audio || self.activePopover == .subtitles {
                self.onPopoverChanged?()
            }
            self.notifyState()
        }

        engine.onVideoDimensions = { [weak self] w, h in
            guard let self, !self.isCleanedUp else { return }
            self.videoWidth = w
            self.videoHeight = h
            if w > 16 && h > 16 {
                self.markCurrentServerVerifiedIfReady()
            }
        }

        engine.onPlaybackEnded = { [weak self] in
            self?.onPlaybackEnded()
        }

        engine.onPlaybackError = { [weak self] errMsg in
            guard let self, !self.isCleanedUp else { return }
            self.handleServerAttemptFailure(reason: errMsg)
        }

        let startSec = config.isLive ? 0.0 : (config.startMs > 5000 ? Double(config.startMs) / 1000.0 : 0.0)
        armServerWatchdog(forStreamId: currentStreamId)
        let started = engine.attachAndStart(
            layer: layer,
            url: config.url,
            headers: config.headers,
            startSec: startSec,
            speed: config.isLive ? 1.0 : speed,
            subSize: subSize,
            subColorHex: subColorHex,
            subBgOpacity: subBgOpacity,
            subOneLine: subOneLine,
            subDelayMs: subDelayMs,
            subBottomMarginPct: subBottomMarginPct,
            preferredAudioLang: config.preferredAudioLang,
            preferredSubLang: config.preferredSubLang,
            isLive: config.isLive
        )
        if !started {
            cancelServerWatchdogs()
            mpvEngine = nil
        }
        return started
    }

    func attachPlayerLayer(_ layer: AVPlayerLayer) {
        playerLayerRef = layer
        layer.player = player
        player.allowsExternalPlayback = true
        if pipController == nil && AVPictureInPictureController.isPictureInPictureSupported() {
            if let pip = AVPictureInPictureController(playerLayer: layer) {
                pip.delegate = self
                pipController = pip
                pipSupported = pip.isPictureInPicturePossible
                pipPossibleObserver = pip.observe(\.isPictureInPicturePossible, options: [.new]) { [weak self] ctrl, _ in
                    DispatchQueue.main.async {
                        self?.pipSupported = ctrl.isPictureInPicturePossible
                        self?.notifyState()
                    }
                }
            }
        }
    }

    func selectQualityTier(_ tier: String) {
        let clean = tier.trimmingCharacters(in: .whitespacesAndNewlines)
        selectedQualityFilter = clean
        if !clean.isEmpty {
            let curStream = streams.first(where: { $0.id == currentStreamId })
            let curMatches = curStream?.qualityTag.caseInsensitiveCompare(clean) == .orderedSame
            if !curMatches,
               let best = streams.first(where: { $0.qualityTag.caseInsensitiveCompare(clean) == .orderedSame && !failedStreamIds.contains($0.id) })
                ?? streams.first(where: { $0.qualityTag.caseInsensitiveCompare(clean) == .orderedSame }) {
                requestStreamSwitch(best)
                return
            }
        }
        closePopover()
        notifyState()
    }

    func requestBackClose() {
        onRequestClose?()
    }

    func setPopover(_ next: PlayerPopover?) {
        if next == .subtitles, wpActive && !wpIsHost {
            showToast(symbol: "captions.bubble", text: config.isFrench
                ? "L’hôte choisit les sous-titres pour tout le monde."
                : "The host chooses subtitles for everyone.")
            return
        }
        activePopover = (activePopover == next) ? nil : next
        if activePopover != nil {
            revealHud(autoHide: false)
        } else {
            scheduleHudHide()
        }
        onPopoverChanged?()
        notifyState()
    }

    func closePopover() {
        guard activePopover != nil else { return }
        activePopover = nil
        scheduleHudHide()
        onPopoverChanged?()
        notifyState()
    }

    func revealHud(autoHide: Bool = true) {
        if !hudVisible {
            hudVisible = true
            onHudVisibilityChanged?(true)
            notifyState()
        }
        if autoHide { scheduleHudHide() }
    }

    func scheduleHudHide() {
        hideHudWorkItem?.cancel()
        guard isPlaying, activePopover == nil, !autoPlayVisible else { return }
        let work = DispatchWorkItem { [weak self] in
            guard let self, self.isPlaying, self.activePopover == nil, !self.autoPlayVisible else { return }
            self.hudVisible = false
            self.onHudVisibilityChanged?(false)
            self.notifyState()
        }
        hideHudWorkItem = work
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.8, execute: work)
    }

    private func guardWatchPartyControlAllowed() -> Bool {
        if !wpActive || wpCanControl { return true }
        showToast(
            symbol: "person.2.fill",
            text: config.isFrench ? "Lecture synchronisée avec l'hôte" : "Playback synced to host"
        )
        revealHud(autoHide: true)
        return false
    }

    private func emitWatchPartyUserAction(isPlaying: Bool, isSeek: Bool) {
        guard wpActive && !isApplyingRemoteSync else { return }
        emitJson([
            "type": "watchPartyUserAction",
            "isPlaying": isPlaying,
            "posMs": Int64(max(0.0, positionSec) * 1000.0),
            "isSeek": isSeek,
        ])
    }

    func requestWatchPartyEndOrLeave() {
        closePopover()
        emitJson(["type": "watchPartyEndOrLeave"])
    }

    func requestWatchPartyToggleGuestControls(_ allow: Bool) {
        wpAllowGuestControls = allow
        emitJson(["type": "watchPartyToggleGuestControls", "allow": allow])
        onPopoverChanged?()
        notifyState()
    }

    func pausePlayback() {
        if !guardWatchPartyControlAllowed() { return }
        if let mpv = mpvEngine {
            if isPlaying {
                isPlaying = false
                mpv.setPaused(true)
            }
            emitWatchPartyUserAction(isPlaying: false, isSeek: false)
            updateDisplaySleepAssertion()
            showToast(symbol: "pause.fill", text: config.isFrench ? "En pause" : "Paused")
            revealHud(autoHide: false)
            updateNowPlayingInfo()
            notifyState()
            return
        }
        if player.rate > 0.01 || isPlaying {
            player.pause()
            isPlaying = false
        }
        emitWatchPartyUserAction(isPlaying: false, isSeek: false)
        updateDisplaySleepAssertion()
        showToast(symbol: "pause.fill", text: config.isFrench ? "En pause" : "Paused")
        revealHud(autoHide: false)
        updateNowPlayingInfo()
        notifyState()
    }

    func playPlayback() {
        if !guardWatchPartyControlAllowed() { return }
        if let mpv = mpvEngine {
            if endedEmitted {
                endedEmitted = false
                isPlaying = true
                isBuffering = true
                mpv.replayFromStart()
                emitWatchPartyUserAction(isPlaying: true, isSeek: false)
                updateDisplaySleepAssertion()
                showToast(symbol: "play.fill", text: config.isFrench ? "Relecture" : "Replaying")
                revealHud(autoHide: true)
                updateNowPlayingInfo()
                notifyState()
                return
            }
            if !isPlaying {
                isPlaying = true
                mpv.setPaused(false)
            }
            emitWatchPartyUserAction(isPlaying: true, isSeek: false)
            updateDisplaySleepAssertion()
            showToast(symbol: "play.fill", text: config.isFrench ? "Lecture" : "Playing")
            revealHud(autoHide: true)
            updateNowPlayingInfo()
            notifyState()
            return
        }
        player.play()
        if abs(speed - 1.0) > 0.01 { player.rate = speed }
        isPlaying = true
        emitWatchPartyUserAction(isPlaying: true, isSeek: false)
        updateDisplaySleepAssertion()
        showToast(symbol: "play.fill", text: config.isFrench ? "Lecture" : "Playing")
        revealHud(autoHide: true)
        updateNowPlayingInfo()
        notifyState()
    }

    func stopPlayback() {
        pausePlayback()
        if !isLiveStream {
            emitJson([
                "type": "tick",
                "posMs": Int64(max(0, positionSec) * 1000.0),
                "durMs": Int64(max(0, durationSec) * 1000.0),
                "playing": false,
            ])
        }
    }

    private func setupRemoteMediaCommands() {
        teardownRemoteMediaCommands()
        let center = MPRemoteCommandCenter.shared()

        center.togglePlayPauseCommand.isEnabled = true
        let toggleTok = center.togglePlayPauseCommand.addTarget { [weak self] _ in
            DispatchQueue.main.async { self?.togglePlayPause() }
            return .success
        }
        remoteCommandTokens.append((center.togglePlayPauseCommand, toggleTok))

        center.pauseCommand.isEnabled = true
        let pauseTok = center.pauseCommand.addTarget { [weak self] _ in
            DispatchQueue.main.async { self?.pausePlayback() }
            return .success
        }
        remoteCommandTokens.append((center.pauseCommand, pauseTok))

        center.playCommand.isEnabled = true
        let playTok = center.playCommand.addTarget { [weak self] _ in
            DispatchQueue.main.async { self?.playPlayback() }
            return .success
        }
        remoteCommandTokens.append((center.playCommand, playTok))

        center.stopCommand.isEnabled = true
        let stopTok = center.stopCommand.addTarget { [weak self] _ in
            DispatchQueue.main.async { self?.stopPlayback() }
            return .success
        }
        remoteCommandTokens.append((center.stopCommand, stopTok))

        center.skipForwardCommand.isEnabled = !config.isLive
        center.skipForwardCommand.preferredIntervals = [10]
        let fwdTok = center.skipForwardCommand.addTarget { [weak self] _ in
            DispatchQueue.main.async { self?.seekRelative(seconds: 10) }
            return .success
        }
        remoteCommandTokens.append((center.skipForwardCommand, fwdTok))

        center.skipBackwardCommand.isEnabled = !config.isLive
        center.skipBackwardCommand.preferredIntervals = [10]
        let backTok = center.skipBackwardCommand.addTarget { [weak self] _ in
            DispatchQueue.main.async { self?.seekRelative(seconds: -10) }
            return .success
        }
        remoteCommandTokens.append((center.skipBackwardCommand, backTok))

        updateNowPlayingInfo()
    }

    private func updateNowPlayingInfo() {
        let infoCenter = MPNowPlayingInfoCenter.default()
        var info: [String: Any] = [
            MPMediaItemPropertyTitle: title.isEmpty ? "Andromeda" : title,
            MPMediaItemPropertyArtist: subtitle.isEmpty ? "Andromeda" : subtitle,
            MPNowPlayingInfoPropertyElapsedPlaybackTime: max(0.0, positionSec),
            MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? Double(speed) : 0.0,
            MPNowPlayingInfoPropertyDefaultPlaybackRate: Double(speed),
            MPNowPlayingInfoPropertyIsLiveStream: isLiveStream,
        ]
        if durationSec > 0 && !isLiveStream {
            info[MPMediaItemPropertyPlaybackDuration] = durationSec
        }
        infoCenter.nowPlayingInfo = info
        infoCenter.playbackState = isPlaying ? .playing : .paused
    }

    private func teardownRemoteMediaCommands() {
        for (cmd, token) in remoteCommandTokens {
            cmd.removeTarget(token)
            cmd.isEnabled = false
        }
        remoteCommandTokens.removeAll()
        let infoCenter = MPNowPlayingInfoCenter.default()
        infoCenter.playbackState = .stopped
        infoCenter.nowPlayingInfo = nil
    }

    func togglePlayPause() {
        if !guardWatchPartyControlAllowed() { return }
        if let mpv = mpvEngine {
            if endedEmitted {
                endedEmitted = false
                isPlaying = true
                isBuffering = true
                mpv.replayFromStart()
                emitWatchPartyUserAction(isPlaying: true, isSeek: false)
                updateDisplaySleepAssertion()
                showToast(symbol: "play.fill", text: config.isFrench ? "Relecture" : "Replaying")
                revealHud(autoHide: true)
                updateNowPlayingInfo()
                notifyState()
                return
            }
            let nextPlaying = !isPlaying
            isPlaying = nextPlaying
            mpv.setPaused(!nextPlaying)
            emitWatchPartyUserAction(isPlaying: nextPlaying, isSeek: false)
            updateDisplaySleepAssertion()
            showToast(
                symbol: nextPlaying ? "play.fill" : "pause.fill",
                text: nextPlaying ? (config.isFrench ? "Lecture" : "Playing") : (config.isFrench ? "En pause" : "Paused")
            )
            revealHud(autoHide: nextPlaying)
            updateNowPlayingInfo()
            notifyState()
            return
        }
        if player.rate > 0.01 {
            player.pause()
            isPlaying = false
            emitWatchPartyUserAction(isPlaying: false, isSeek: false)
            updateDisplaySleepAssertion()
            showToast(symbol: "pause.fill", text: config.isFrench ? "En pause" : "Paused")
            revealHud(autoHide: false)
        } else {
            player.play()
            if abs(speed - 1.0) > 0.01 { player.rate = speed }
            isPlaying = true
            emitWatchPartyUserAction(isPlaying: true, isSeek: false)
            updateDisplaySleepAssertion()
            showToast(symbol: "play.fill", text: config.isFrench ? "Lecture" : "Playing")
            revealHud(autoHide: true)
        }
        updateNowPlayingInfo()
        notifyState()
    }

    func jumpToLive() {
        revealHud(autoHide: true)
        if let mpv = mpvEngine {
            mpv.jumpToSafeLiveEdge()
            behindLiveSec = 0
            isPlaying = true
            showToast(symbol: "dot.radiowaves.left.and.right", text: liveBadgeText)
            updateNowPlayingInfo()
            notifyState()
            return
        }
        if let curItem = player.currentItem,
           let lastRange = curItem.seekableTimeRanges.last?.timeRangeValue {
            let start = CMTimeGetSeconds(lastRange.start)
            let end = CMTimeGetSeconds(CMTimeRangeGetEnd(lastRange))
            if end.isFinite && end > 0 {
                let safeTarget = max(start.isFinite ? start : 0.0, end - 10.0)
                player.seek(
                    to: CMTime(seconds: safeTarget, preferredTimescale: 600),
                    toleranceBefore: .positiveInfinity,
                    toleranceAfter: .positiveInfinity
                )
                positionSec = safeTarget
                liveEdgeSec = max(liveEdgeSec, end)
            }
        }
        behindLiveSec = 0
        player.rate = 1.0
        player.play()
        isPlaying = true
        showToast(symbol: "dot.radiowaves.left.and.right", text: liveBadgeText)
        updateNowPlayingInfo()
        notifyState()
    }

    func seekRelative(seconds delta: Double) {
        if isLiveStream {
            let safeEdge = safeLiveEdgeSec
            if delta > 0 && (!liveSeekable || liveEdgeSec <= 15.0 || positionSec + delta >= safeEdge - 3.0) {
                jumpToLive()
                return
            }
            guard liveSeekable && safeEdge > 5.0 else { return }
            let target = max(0, min(safeEdge, positionSec + delta))
            seekTo(seconds: target)
            showToast(
                symbol: delta < 0 ? "gobackward.10" : "goforward.10",
                text: delta < 0 ? "-10s" : "+10s"
            )
            return
        }
        let target = max(0, min(durationSec > 0 ? durationSec : Double.greatestFiniteMagnitude, positionSec + delta))
        seekTo(seconds: target)
        showToast(
            symbol: delta < 0 ? "gobackward.10" : "goforward.10",
            text: delta < 0 ? "-10s" : "+10s"
        )
    }

    func seekTo(seconds: Double, isUserInitiated: Bool = true) {
        if isUserInitiated && !guardWatchPartyControlAllowed() { return }
        if isLiveStream {
            let safeEdge = safeLiveEdgeSec
            if safeEdge > 5.0 && seconds >= safeEdge - 3.0 {
                jumpToLive()
                return
            }
            let clamped = max(0, safeEdge > 0 ? min(safeEdge, seconds) : seconds)
            positionSec = clamped
            behindLiveSec = max(0.0, liveEdgeSec - clamped)
            revealHud()
            if let mpv = mpvEngine {
                mpv.seekKeyframe(seconds: clamped)
                notifyState()
                return
            }
            player.seek(
                to: CMTime(seconds: clamped, preferredTimescale: 600),
                toleranceBefore: .positiveInfinity,
                toleranceAfter: .positiveInfinity
            )
            notifyState()
            return
        }
        let clamped = max(0, durationSec > 0 ? min(durationSec, seconds) : seconds)
        positionSec = clamped
        if isUserInitiated {
            emitWatchPartyUserAction(isPlaying: isPlaying, isSeek: true)
        }
        revealHud()

        if let mpv = mpvEngine {
            mpv.seekAbsolute(seconds: clamped)
            updateSubtitleText(posMs: Int64(clamped * 1000.0))
            notifyState()
            return
        }

        if isUsingRemux, let ffmpegBin = locateBinary("ffmpeg") {
            let seekableEnd = currentSeekableEndSec()
            let bufferedEndAbs = remuxOffsetSec + seekableEnd
            if clamped >= remuxOffsetSec && clamped <= bufferedEndAbs - 0.75 && seekableEnd > 1.0 {
                let localTarget = max(0, clamped - remuxOffsetSec)
                player.seek(
                    to: CMTime(seconds: localTarget, preferredTimescale: 600),
                    toleranceBefore: .zero,
                    toleranceAfter: .zero
                )
            } else {
                // Seek outside current HLS window -> debounce and restart ffmpeg cleanly at target timestamp
                isBuffering = true
                statusNote = "Seeking to \(formatTimecode(clamped))..."
                notifyState()
                seekDebounceWorkItem?.cancel()
                let work = DispatchWorkItem { [weak self] in
                    guard let self, !self.isCleanedUp else { return }
                    self.startFfmpegRemuxAndPlay(ffmpegPath: ffmpegBin, startSec: clamped)
                    if let subOrd = self.selectedEmbeddedSubOrdinal,
                       let subInfo = self.probedInfo?.textSubStreams.first(where: { $0.ordinal == subOrd }) {
                        self.startEmbeddedSubtitleExtraction(
                            ffmpegPath: ffmpegBin,
                            streamIndex: subInfo.streamIndex,
                            fromSec: max(0, clamped - 2.0)
                        )
                    }
                }
                seekDebounceWorkItem = work
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.22, execute: work)
            }
            notifyState()
            return
        }

        player.seek(to: CMTime(seconds: clamped, preferredTimescale: 600), toleranceBefore: .zero, toleranceAfter: .zero)
        notifyState()
    }

    func setSpeed(_ spd: Float) {
        speed = spd
        if let mpv = mpvEngine {
            mpv.setSpeed(spd)
        } else if player.rate > 0.01 {
            player.rate = spd
        }
        showToast(symbol: "gauge.with.needle", text: "\(spd == floor(spd) ? String(Int(spd)) : String(spd))×")
        notifyState()
    }

    func setVolume(_ val: Float, showFeedback: Bool = false) {
        volume = max(0, min(1, val))
        isMuted = volume <= 0.01
        if let mpv = mpvEngine {
            mpv.setVolume(volume)
            mpv.setMuted(isMuted)
        } else {
            player.volume = volume
            player.isMuted = isMuted
        }
        if showFeedback {
            let pct = Int((volume * 100.0).rounded())
            let sym: String = isMuted
                ? "speaker.slash.fill"
                : (pct < 50 ? "speaker.wave.1.fill" : "speaker.wave.2.fill")
            showToast(symbol: sym, text: "\(pct)%")
        }
        notifyState()
    }

    func toggleSubtitles() {
        if wpActive && !wpIsHost {
            showToast(symbol: "captions.bubble", text: config.isFrench
                ? "L’hôte choisit les sous-titres pour tout le monde."
                : "The host chooses subtitles for everyone.")
            return
        }
        if selectedSubKey != "off" {
            lastEnabledSubKey = selectedSubKey
            disableSubtitles()
            return
        }
        let entries = sortedSubtitleMenuEntries()
        guard !entries.isEmpty else {
            showToast(
                symbol: "captions.bubble",
                text: config.isFrench ? "Aucun sous-titre disponible" : "No subtitles available"
            )
            return
        }
        if let last = lastEnabledSubKey {
            if last.hasPrefix("emb:"), let id = Int(last.dropFirst(4)),
               embeddedSubTracks.contains(where: { $0.id == id }) {
                selectEmbeddedSubtitle(index: id)
                return
            }
            if last.hasPrefix("ext:") {
                let url = String(last.dropFirst(4))
                if let sub = externalSubtitles.first(where: { $0.url == url }) {
                    selectExternalSubtitle(sub)
                    return
                }
            }
        }
        let pref = config.preferredSubLang.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        let langHint = (!pref.isEmpty && pref != "off" && pref != "none") ? pref : config.preferredAudioLang.lowercased()
        let wantFr = langHint.hasPrefix("fr") || langHint.contains("french") || langHint.contains("français")
        let desired: AllowedSubtitleLanguage = wantFr ? .french : .english
        let picked = entries.first(where: { entry in
            switch entry.source {
            case .embedded(let tr):
                return (tr.subtitleClass ?? classifySubtitleTrack(language: nil, label: tr.label))?.language == desired
            case .external(let sub):
                return classifySubtitleTrack(language: sub.language, label: sub.label)?.language == desired
            }
        }) ?? entries.first
        if let picked {
            switch picked.source {
            case .embedded(let tr): selectEmbeddedSubtitle(index: tr.id)
            case .external(let sub): selectExternalSubtitle(sub)
            }
        }
    }

    func toggleMute() {
        isMuted.toggle()
        if let mpv = mpvEngine {
            mpv.setMuted(isMuted)
        } else {
            player.isMuted = isMuted
        }
        showToast(
            symbol: isMuted ? "speaker.slash.fill" : "speaker.wave.2.fill",
            text: isMuted ? (config.isFrench ? "Muet" : "Muted") : (config.isFrench ? "Son activé" : "Audio On")
        )
        notifyState()
    }

    func toggleFullscreen() {
        window?.toggleFullScreen(nil)
    }

    func togglePiP() {
        // Native macOS AVPictureInPictureController only (AVKit); never use a fake floating window.
        guard !isMpvActive, let pip = pipController else { return }
        if pip.isPictureInPictureActive {
            pip.stopPictureInPicture()
        } else if pip.isPictureInPicturePossible {
            pip.startPictureInPicture()
        }
    }

    private func inferLangCode(from text: String) -> String {
        let lower = text.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if lower.hasPrefix("fr") || lower.contains("french") || lower.contains("français") ||
            lower.contains("francais") || lower.contains("vf") || lower.contains("vff") || lower.contains("vfq") {
            return "fr"
        }
        if lower.hasPrefix("en") || lower.contains("english") || lower.contains("anglais") || lower.contains("vo") {
            return "en"
        }
        return lower
    }

    @discardableResult
    func skipActiveSegmentIfAvailable() -> Bool {
        guard !isLiveStream, isPlaying, skipSegmentEndMs > 0 else { return false }
        let targetSec = Double(skipSegmentEndMs) / 1000.0
        let label = (skipSegmentType == "recap")
            ? (config.isFrench ? "Passer le résumé" : "Skip Recap")
            : (config.isFrench ? "Passer l'intro" : "Skip Intro")
        skipSegmentType = ""
        skipSegmentEndMs = 0
        seekTo(seconds: targetSec)
        showToast(symbol: "forward.end.fill", text: label)
        notifyState()
        return true
    }

    func requestSearchExternalSubtitles() {
        emitJson(["type": "searchExternalSubs"])
        showToast(symbol: "magnifyingglass", text: config.isFrench ? "Recherche de sous-titres…" : "Searching subtitles…")
    }

    func selectAudioTrack(index: Int) {
        if let mpv = mpvEngine {
            mpv.selectAudioTrack(id: index)
            for i in audioTracks.indices {
                audioTracks[i].selected = (audioTracks[i].id == index)
            }
            let pickedLabel = audioTracks.first(where: { $0.id == index })?.label ?? "Audio Track \(index)"
            emitJson(["type": "audioTrackChanged", "lang": inferLangCode(from: pickedLabel), "label": pickedLabel])
            showToast(symbol: "waveform", text: pickedLabel)
            closePopover()
            return
        }
        if isUsingRemux, let ffmpegBin = locateBinary("ffmpeg"),
           let info = probedInfo, info.audioStreams.contains(where: { $0.ordinal == index }) {
            let changed = (selectedAudioOrdinal != index)
            selectedAudioOrdinal = index
            for i in audioTracks.indices {
                audioTracks[i].selected = (audioTracks[i].id == index)
            }
            let pickedLabel = audioTracks.first(where: { $0.id == index })?.label ?? "Track \(index + 1)"
            emitJson(["type": "audioTrackChanged", "lang": inferLangCode(from: pickedLabel), "label": pickedLabel])
            closePopover()
            if changed {
                showToast(symbol: "waveform", text: pickedLabel)
                isBuffering = true
                statusNote = "Switching audio to \(pickedLabel)..."
                notifyState()
                startFfmpegRemuxAndPlay(ffmpegPath: ffmpegBin, startSec: positionSec)
            }
            return
        }

        guard let item = player.currentItem else {
            closePopover()
            return
        }
        if let group = item.asset.mediaSelectionGroup(forMediaCharacteristic: .audible),
           index >= 0 && index < group.options.count {
            item.select(group.options[index], in: group)
        } else {
            let avAudioTracks = item.tracks.filter { $0.assetTrack?.mediaType == .audio }
            if index >= 0 && index < avAudioTracks.count {
                for (i, tr) in avAudioTracks.enumerated() {
                    tr.isEnabled = (i == index)
                }
            }
        }
        for i in audioTracks.indices {
            audioTracks[i].selected = (audioTracks[i].id == index)
        }
        let pickedLabel = audioTracks.first(where: { $0.id == index })?.label ?? "Audio"
        emitJson(["type": "audioTrackChanged", "lang": inferLangCode(from: pickedLabel), "label": pickedLabel])
        showToast(symbol: "waveform", text: pickedLabel)
        closePopover()
    }

    /// Unified, strictly filtered English & French subtitle menu list sorted as:
    /// English (standard -> forced -> SDH) -> French (standard -> Canadian -> forced -> SDH).
    func sortedSubtitleMenuEntries() -> [SubtitleMenuEntry] {
        struct MenuCandidate {
            let classified: ClassifiedSubtitle
            let isExternal: Bool
            let isSelected: Bool
            let order: Int
            let source: SubtitleMenuSource
        }

        var candidates: [MenuCandidate] = []
        var order = 0

        for tr in embeddedSubTracks {
            guard let classified = tr.subtitleClass
                ?? classifySubtitleTrack(language: nil, label: tr.label) else {
                continue
            }
            let selected = (selectedSubKey == "emb:\(tr.id)" || tr.selected) && selectedSubKey != "off"
            candidates.append(
                MenuCandidate(
                    classified: classified,
                    isExternal: false,
                    isSelected: selected,
                    order: order,
                    source: .embedded(tr)
                )
            )
            order += 1
        }

        for sub in externalSubtitles {
            guard let classified = classifySubtitleTrack(language: sub.language, label: sub.label) else {
                continue
            }
            let selected = selectedSubKey == "ext:\(sub.url)"
            candidates.append(
                MenuCandidate(
                    classified: classified,
                    isExternal: true,
                    isSelected: selected,
                    order: order,
                    source: .external(sub)
                )
            )
            order += 1
        }

        let sorted = candidates.sorted { a, b in
            if a.classified.language.sortRank != b.classified.language.sortRank {
                return a.classified.language.sortRank < b.classified.language.sortRank
            }
            if a.classified.variantSortRank != b.classified.variantSortRank {
                return a.classified.variantSortRank < b.classified.variantSortRank
            }
            if a.classified.subSortRank != b.classified.subSortRank {
                return a.classified.subSortRank < b.classified.subSortRank
            }
            if a.isExternal != b.isExternal {
                return !a.isExternal
            }
            return a.order < b.order
        }

        let labels = formatDisambiguatedSubtitleLabels(sorted.map { ($0.classified, $0.isExternal) })
        return sorted.enumerated().map { idx, cand in
            SubtitleMenuEntry(
                displayLabel: labels[idx],
                isSelected: cand.isSelected,
                source: cand.source
            )
        }
    }

    func disableSubtitles() {
        guard !wpActive || wpIsHost else { return }
        embeddedCaption = ""
        defer { publishCaption() }
        selectedSubKey = "off"
        selectedEmbeddedSubOrdinal = nil
        stopSubtitleExtraction()
        cues = []
        currentSubtitleText = ""
        if let mpv = mpvEngine {
            mpv.disableSubtitles()
        } else if let item = player.currentItem,
           let group = item.asset.mediaSelectionGroup(forMediaCharacteristic: .legible) {
            item.select(nil, in: group)
        }
        for i in embeddedSubTracks.indices { embeddedSubTracks[i].selected = false }
        emitJson(["type": "subtitleTrackChanged", "off": true])
        showToast(symbol: "captions.bubble", text: config.isFrench ? "Sous-titres désactivés" : "Subtitles Off")
        onPopoverChanged?()
        notifyState()
    }

    func selectExternalSubtitle(_ sub: SessionSubOption, remember: Bool = true) {
        guard !wpActive || wpIsHost else { return }
        embeddedCaption = ""
        defer { publishCaption() }
        selectedSubKey = "ext:\(sub.url)"
        lastEnabledSubKey = selectedSubKey
        selectedEmbeddedSubOrdinal = nil
        stopSubtitleExtraction()
        cues = []
        currentSubtitleText = ""
        if let mpv = mpvEngine {
            mpv.disableSubtitles()
        } else if let item = player.currentItem,
           let group = item.asset.mediaSelectionGroup(forMediaCharacteristic: .legible) {
            item.select(nil, in: group)
        }
        for i in embeddedSubTracks.indices { embeddedSubTracks[i].selected = false }
        loadExternalSubtitles(urlStr: sub.url)
        if remember {
            let langCode = inferLangCode(from: sub.language.isEmpty ? sub.label : sub.language)
            emitJson(["type": "subtitleTrackChanged", "lang": langCode, "label": sub.label, "off": false])
        }
        showToast(symbol: "captions.bubble.fill", text: sub.label)
        onPopoverChanged?()
        notifyState()
    }

    func selectEmbeddedSubtitle(index: Int) {
        guard !wpActive || wpIsHost else { return }
        embeddedCaption = ""
        defer { publishCaption() }
        selectedSubKey = "emb:\(index)"
        lastEnabledSubKey = selectedSubKey
        stopSubtitleExtraction()
        cues = []
        currentSubtitleText = ""

        if let mpv = mpvEngine {
            mpv.selectEmbeddedSubtitle(id: index)
            for i in embeddedSubTracks.indices {
                embeddedSubTracks[i].selected = (embeddedSubTracks[i].id == index)
            }
            let pickedLabel = embeddedSubTracks.first(where: { $0.id == index })?.label ?? "Subtitles"
            emitJson(["type": "subtitleTrackChanged", "lang": inferLangCode(from: pickedLabel), "label": pickedLabel, "off": false])
            showToast(symbol: "captions.bubble.fill", text: pickedLabel)
            onPopoverChanged?()
            notifyState()
            return
        }

        if isUsingRemux, let ffmpegBin = locateBinary("ffmpeg"),
           let subInfo = probedInfo?.textSubStreams.first(where: { $0.ordinal == index }) {
            selectedEmbeddedSubOrdinal = index
            for i in embeddedSubTracks.indices {
                embeddedSubTracks[i].selected = (embeddedSubTracks[i].id == index)
            }
            startEmbeddedSubtitleExtraction(
                ffmpegPath: ffmpegBin,
                streamIndex: subInfo.streamIndex,
                fromSec: max(0, positionSec - 2.0)
            )
            emitJson(["type": "subtitleTrackChanged", "lang": inferLangCode(from: subInfo.label), "label": subInfo.label, "off": false])
            showToast(symbol: "captions.bubble.fill", text: subInfo.label)
            onPopoverChanged?()
            notifyState()
            return
        }

        selectedEmbeddedSubOrdinal = nil
        guard let item = player.currentItem,
              let group = item.asset.mediaSelectionGroup(forMediaCharacteristic: .legible),
              index >= 0 && index < group.options.count else {
            onPopoverChanged?()
            notifyState()
            return
        }
        item.select(group.options[index], in: group)
        for i in embeddedSubTracks.indices {
            embeddedSubTracks[i].selected = (embeddedSubTracks[i].id == index)
        }
        let pickedLabel = embeddedSubTracks.first(where: { $0.id == index })?.label ?? "Subtitles"
        showToast(symbol: "captions.bubble.fill", text: pickedLabel)
        emitJson(["type": "subtitleTrackChanged", "lang": inferLangCode(from: pickedLabel), "label": pickedLabel, "off": false])
        onPopoverChanged?()
        notifyState()
    }

    func updateSubtitleStyle(
        size: Float? = nil,
        colorHex: String? = nil,
        bgOpacity: Float? = nil,
        oneLine: Bool? = nil,
        delayMs: Int? = nil,
        bottomMarginPct: Float? = nil
    ) {
        if let size { subSize = size }
        if let colorHex { subColorHex = colorHex }
        if let bgOpacity { subBgOpacity = bgOpacity }
        if let oneLine { subOneLine = oneLine }
        if let delayMs { subDelayMs = max(-30000, min(30000, delayMs)) }
        if let bottomMarginPct { subBottomMarginPct = bottomMarginPct }
        mpvEngine?.applySubtitleStyle(
            size: subSize,
            colorHex: subColorHex,
            bgOpacity: subBgOpacity,
            oneLine: subOneLine,
            delayMs: subDelayMs,
            bottomMarginPct: subBottomMarginPct
        )
        emitJson([
            "type": "subStyleChanged",
            "fontSizeSp": subSize,
            "colorHex": subColorHex,
            "bgOpacity": subBgOpacity,
            "oneLineSubtitles": subOneLine,
            "syncOffsetMs": subDelayMs,
        ])
        onPopoverChanged?()
        notifyState()
    }

    func requestStreamSwitch(_ stream: SessionStreamOption) {
        closePopover()
        manualOverrideStreamIds.insert(stream.id)
        failedStreamIds.remove(stream.id)
        failedStreamUrls.remove(stream.url)
        currentStreamDurationRejected = false
        durationValidatedGen = -1
        autoFailoverActive = true
        switchToServerInPlace(stream, autoTesting: false)
    }

    func requestEpisodePlay(episode: SessionEpisodeOption) {
        closePopover()
        emitJson([
            "type": "playEpisode",
            "episodeId": episode.id,
            "season": episode.season,
            "episode": episode.episode,
        ])
    }

    func confirmSimkl() {
        emitJson(["type": "simklConfirm"])
    }

    func playNextAutoPlay() {
        autoPlayVisible = false
        notifyState()
        emitJson([
            "type": "playEpisode",
            "episodeId": autoPlayEpId,
            "season": autoPlaySeason,
            "episode": autoPlayEpisode,
        ])
    }

    func cancelAutoPlay() {
        autoPlayVisible = false
        notifyState()
        emitJson(["type": "autoPlayCancel"])
    }

    func handleJsonCommand(_ rawJson: String) {
        guard let data = rawJson.data(using: .utf8),
              let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let cmd = obj["cmd"] as? String else { return }
        DispatchQueue.main.async { [weak self] in
            self?.handleCommand(cmd: cmd, obj: obj)
        }
    }

    private func handleCommand(cmd: String, obj: [String: Any]) {
        switch cmd {
        case "pause":
            if let mpv = mpvEngine {
                mpv.setPaused(true)
            } else {
                player.pause()
            }
            isPlaying = false
            updateDisplaySleepAssertion()
        case "play":
            if let mpv = mpvEngine {
                mpv.setPaused(false)
            } else {
                player.play()
                if abs(speed - 1.0) > 0.01 { player.rate = speed }
            }
            isPlaying = true
            updateDisplaySleepAssertion()
        case "seek":
            if let posMs = (obj["posMs"] as? NSNumber)?.int64Value {
                seekTo(seconds: Double(posMs) / 1000.0, isUserInitiated: false)
            }
        case "watchPartyState":
            let active = (obj["active"] as? Bool) ?? false
            wpActive = active
            if active {
                wpRoomCode = obj["roomCode"] as? String ?? ""
                wpConnected = (obj["connected"] as? Bool) ?? false
                wpIsHost = (obj["isHost"] as? Bool) ?? false
                wpCanControl = (obj["canControl"] as? Bool) ?? true
                wpAllowGuestControls = (obj["allowGuestControls"] as? Bool) ?? false
                wpBufferingBy = obj["bufferingBy"] as? String ?? ""
                if let arr = obj["participants"] as? [[String: Any]] {
                    wpParticipants = arr.map { p in
                        WatchPartyParticipantEntry(
                            id: p["id"] as? String ?? "",
                            name: p["name"] as? String ?? "Guest",
                            isHost: (p["isHost"] as? Bool) ?? false,
                            isGuest: (p["isGuest"] as? Bool) ?? false,
                            isBuffering: (p["isBuffering"] as? Bool) ?? false
                        )
                    }
                }
            } else {
                wpRoomCode = ""
                wpConnected = false
                wpBufferingBy = ""
                wpParticipants = []
                if activePopover == .watchParty { closePopover() }
            }
            partyCaption = obj["caption"] as? String ?? ""
            publishCaption()
            if activePopover == .watchParty { onPopoverChanged?() }
        case "watchPartyApplySync":
            let targetPlaying = (obj["isPlaying"] as? Bool) ?? isPlaying
            let targetSec = (obj["positionSec"] as? NSNumber)?.doubleValue ?? positionSec
            let forceSeek = (obj["forceSeek"] as? Bool) ?? false
            let actor = (obj["actorName"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)

            isApplyingRemoteSync = true
            wpRemoteGuardWorkItem?.cancel()
            let guardWork = DispatchWorkItem { [weak self] in
                self?.isApplyingRemoteSync = false
            }
            wpRemoteGuardWorkItem = guardWork
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.55, execute: guardWork)

            if forceSeek {
                seekTo(seconds: targetSec, isUserInitiated: false)
            }
            isPlaying = targetPlaying
            if let mpv = mpvEngine {
                mpv.setPaused(!targetPlaying)
            } else if targetPlaying {
                player.play()
                if abs(speed - 1.0) > 0.01 { player.rate = speed }
            } else {
                player.pause()
            }
            updateDisplaySleepAssertion()
            updateNowPlayingInfo()
            if !actor.isEmpty {
                let stateLbl = targetPlaying ? (config.isFrench ? "Lecture" : "Playing") : (config.isFrench ? "En pause" : "Paused")
                showToast(symbol: "person.2.fill", text: "\(actor) · \(stateLbl)")
            }
        case "speed":
            if let spd = (obj["value"] as? NSNumber)?.floatValue { setSpeed(spd) }
        case "audio":
            if let idx = (obj["index"] as? NSNumber)?.intValue { selectAudioTrack(index: idx) }
        case "subOff":
            disableSubtitles()
        case "subUrl":
            if let urlStr = obj["url"] as? String {
                selectExternalSubtitle(SessionSubOption(id: urlStr, label: "External", url: urlStr))
            }
        case "subEmbedded":
            if let idx = (obj["index"] as? NSNumber)?.intValue { selectEmbeddedSubtitle(index: idx) }
        case "subStyle":
            if let sz = (obj["fontSizeSp"] as? NSNumber)?.floatValue { subSize = sz }
            if let col = obj["colorHex"] as? String { subColorHex = col }
            if let bg = (obj["bgOpacity"] as? NSNumber)?.floatValue { subBgOpacity = bg }
            if let oneLine = obj["oneLineSubtitles"] as? Bool { subOneLine = oneLine }
            if let delayMs = (obj["syncOffsetMs"] as? NSNumber)?.intValue { subDelayMs = delayMs }
            if let margin = (obj["bottomMarginPct"] as? NSNumber)?.floatValue { subBottomMarginPct = margin }
            mpvEngine?.applySubtitleStyle(
                size: subSize,
                colorHex: subColorHex,
                bgOpacity: subBgOpacity,
                oneLine: subOneLine,
                delayMs: subDelayMs,
                bottomMarginPct: subBottomMarginPct
            )
            notifyState()
        case "skipSegment":
            skipSegmentType = obj["type"] as? String ?? ""
            skipSegmentEndMs = (obj["endMs"] as? NSNumber)?.int64Value ?? 0
            notifyState()
        case "castStrip":
            if let arr = obj["cast"] as? [[String: Any]] {
                castStripActors = arr.compactMap { entry in
                    let n = (entry["name"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                    let r = (entry["role"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                    let p = (entry["profileUrl"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                    guard !n.isEmpty else { return nil }
                    return CastStripActor(name: n, role: r, profileUrl: p)
                }
                notifyState()
            }
        case "showSimklPill":
            simklTitle = obj["title"] as? String ?? title
            simklSubtitle = obj["subtitle"] as? String ?? ""
            simklConfirmed = (obj["confirmed"] as? Bool) ?? false
            simklConfirmedMsg = obj["confirmedMsg"] as? String ?? ""
            simklCountdownFrac = (obj["fraction"] as? NSNumber)?.doubleValue ?? 1.0
            simklVisible = true
        case "hideSimklPill":
            simklVisible = false
        case "showAutoPlayNext":
            autoPlayEpId = obj["episodeId"] as? String ?? ""
            autoPlaySeason = (obj["season"] as? NSNumber)?.intValue ?? 0
            autoPlayEpisode = (obj["episode"] as? NSNumber)?.intValue ?? 0
            autoPlayEpLabel = obj["label"] as? String ?? ""
            autoPlayEpTitle = obj["title"] as? String ?? ""
            autoPlayThumbUrl = obj["thumbnailUrl"] as? String ?? ""
            autoPlaySecondsLeft = (obj["secondsLeft"] as? NSNumber)?.intValue ?? 10
            autoPlayTotalSeconds = (obj["totalSeconds"] as? NSNumber)?.intValue ?? 10
            autoPlayVisible = true
        case "hideAutoPlayNext":
            autoPlayVisible = false
        default:
            break
        }
        notifyState()
    }

    private func notifyState() {
        if Thread.isMainThread {
            onStateChanged?()
        } else {
            DispatchQueue.main.async { [weak self] in self?.onStateChanged?() }
        }
    }

    private func showToast(symbol: String, text: String, durationSec: Double = 1.1) {
        toastWorkItem?.cancel()
        toastSymbol = symbol
        toastLabel = text
        notifyState()
        let work = DispatchWorkItem { [weak self] in
            self?.toastSymbol = nil
            self?.toastLabel = nil
            self?.notifyState()
        }
        toastWorkItem = work
        DispatchQueue.main.asyncAfter(deadline: .now() + durationSec, execute: work)
    }

    // MARK: - Smart Playback Pipeline (Probe -> Native AVPlayer or fMP4 HLS Remux / VideoToolbox)

    private func prepareAndPlay() {
        let lowerUrl = config.url.lowercased()
        let lowerDesc = "\(config.streamDescription) \(config.providerName) \(config.subtitle)".lowercased()
        let isHlsNative = lowerUrl.contains(".m3u8")
        let startSec = config.startMs > 5000 ? Double(config.startMs) / 1000.0 : 0.0

        // Live streams and native HLS playlists play directly in AVPlayer with zero ffprobe/remux overhead
        if config.isLive || (isHlsNative && !config.forceRemux) {
            attachAvPlayer(urlString: config.url, usingRemux: false)
            return
        }

        guard let ffmpegBin = locateBinary("ffmpeg") else {
            // No ffmpeg available: play directly (black-video watchdog will alert user if codec unsupported)
            let looksMkv = lowerUrl.contains(".mkv") || lowerDesc.contains(".mkv")
            if looksMkv {
                statusNote = "Direct MKV playback (install ffmpeg for full HEVC/MKV video support)"
            }
            attachAvPlayer(urlString: config.url, usingRemux: false)
            return
        }

        // Probe stream with ffprobe so MKV, Comet opaque URLs, HEVC hev1, DV, DTS/TrueHD,
        // and multi-track audio/subtitles are detected accurately BEFORE starting AVPlayer!
        if let ffprobeBin = locateBinary("ffprobe") {
            remuxGeneration += 1
            let gen = remuxGeneration
            isBuffering = true
            statusNote = "Preparing stream..."
            notifyState()

            DispatchQueue.global(qos: .userInitiated).async { [weak self] in
                guard let self else { return }
                let info = self.probeStreamWithFfprobe(ffprobePath: ffprobeBin)
                DispatchQueue.main.async {
                    guard !self.isCleanedUp, self.remuxGeneration == gen else { return }
                    self.probedInfo = info
                    if let info {
                        if info.durationSec > 0 {
                            self.probedDurationSec = info.durationSec
                            self.durationSec = info.durationSec
                            if self.validateTorBoxDurationIfNeeded(info.durationSec) {
                                return
                            }
                        }
                        if !info.audioStreams.isEmpty {
                            let preferFrench = isFrenchAudioPreference(self.config.preferredAudioLang)
                            let desiredLang: AllowedAudioLanguage = preferFrench ? .french : .english
                            let allowed = info.audioStreams
                                .filter { $0.classified != nil }
                                .sorted { a, b in
                                    let ra = audioTrackSortRank(a.classified!, preferFrench: preferFrench)
                                    let rb = audioTrackSortRank(b.classified!, preferFrench: preferFrench)
                                    if ra != rb { return ra < rb }
                                    return a.ordinal < b.ordinal
                                }
                            if let preferred = allowed.first(where: { $0.classified?.language == desiredLang }) {
                                self.selectedAudioOrdinal = preferred.ordinal
                            }
                            let displayList = allowed.isEmpty ? [info.audioStreams[0]] : allowed
                            self.audioTracks = displayList.map {
                                TrackOption(id: $0.ordinal, label: $0.label, selected: $0.ordinal == self.selectedAudioOrdinal)
                            }
                        }
                        if !info.textSubStreams.isEmpty {
                            self.embeddedSubTracks = info.textSubStreams.map {
                                TrackOption(
                                    id: $0.ordinal,
                                    label: $0.label,
                                    selected: false,
                                    subtitleClass: $0.classified
                                )
                            }
                        } else {
                            self.embeddedSubTracks = []
                        }
                        if self.activePopover == .audio || self.activePopover == .subtitles {
                            self.onPopoverChanged?()
                        }

                        if self.canDirectPlayInAvPlayer(info) && !self.config.forceRemux {
                            self.statusNote = nil
                            self.attachAvPlayer(urlString: self.config.url, usingRemux: false)
                        } else {
                            self.forceVideoTranscode = self.needsHardwareVideoTranscode(info)
                            self.startFfmpegRemuxAndPlay(ffmpegPath: ffmpegBin, startSec: startSec)
                        }
                    } else {
                        // Probe timed out or failed -> inspect URL/metadata heuristics
                        let likelyNeedsRemux = self.config.forceRemux ||
                            lowerUrl.contains(".mkv") || lowerUrl.contains(".avi") || lowerUrl.contains(".webm") ||
                            lowerDesc.contains(".mkv") || lowerDesc.contains("hevc") || lowerDesc.contains("x265") ||
                            lowerDesc.contains("h265") || lowerDesc.contains("dv") || lowerDesc.contains("dolby") ||
                            lowerUrl.contains("comet.elfhosted.com") || lowerUrl.contains("torbox") || lowerUrl.contains("torrentio")
                        if likelyNeedsRemux {
                            self.startFfmpegRemuxAndPlay(ffmpegPath: ffmpegBin, startSec: startSec)
                        } else {
                            self.statusNote = nil
                            self.attachAvPlayer(urlString: self.config.url, usingRemux: false)
                        }
                    }
                }
            }
        } else {
            let likelyNeedsRemux = config.forceRemux || lowerUrl.contains(".mkv") || lowerDesc.contains(".mkv") ||
                lowerUrl.contains("comet.elfhosted.com") || lowerUrl.contains("torbox")
            if likelyNeedsRemux {
                startFfmpegRemuxAndPlay(ffmpegPath: ffmpegBin, startSec: startSec)
            } else {
                attachAvPlayer(urlString: config.url, usingRemux: false)
            }
        }
    }

    private func canDirectPlayInAvPlayer(_ info: ProbedMediaInfo) -> Bool {
        let fmt = info.formatName.lowercased()
        let isAppleContainer = (fmt.contains("mp4") || fmt.contains("mov") || fmt.contains("m4v") || fmt.contains("hls")) &&
            !fmt.contains("matroska") && !fmt.contains("webm") && !fmt.contains("avi")
        guard isAppleContainer else { return false }

        // Require AVPlayer-native video codec & pixel format
        let vCodec = info.videoCodec.lowercased()
        let vTag = info.videoTag.lowercased()
        let pix = info.videoPixFmt.lowercased()
        let videoOk: Bool
        if vCodec == "h264" {
            videoOk = !pix.contains("10") && !pix.contains("12")
        } else if vCodec == "hevc" || vCodec == "h265" {
            let isBadDv = (info.dvProfile == 5 || info.dvProfile == 7)
            videoOk = (vTag == "hvc1") && !isBadDv
        } else {
            videoOk = false
        }
        guard videoOk else { return false }

        // Require AVPlayer-native primary audio codec
        if let firstAudio = info.audioStreams.first {
            let aCodec = firstAudio.codecName.lowercased()
            let nativeAudio = ["aac", "ac3", "eac3", "alac", "mp3", "flac"].contains(aCodec)
            if !nativeAudio { return false }
        }
        return true
    }

    private func needsHardwareVideoTranscode(_ info: ProbedMediaInfo) -> Bool {
        let vCodec = info.videoCodec.lowercased()
        let pix = info.videoPixFmt.lowercased()
        if vCodec == "h264" {
            // 10-bit H.264 (common in anime) cannot be hardware-decoded by AVPlayer
            return pix.contains("10") || pix.contains("12")
        }
        if vCodec == "hevc" || vCodec == "h265" {
            // Dolby Vision Profile 5 (IPTPQc2 -> green/purple) & Profile 7 (dual-layer Blu-ray -> black) need transcode
            return info.dvProfile == 5 || info.dvProfile == 7
        }
        // AV1, VP9, VP8, MPEG4, VC1, MPEG2, etc. -> transcode cleanly with Apple Silicon VideoToolbox
        return true
    }

    private func locateBinary(_ name: String) -> String? {
        let bundleRes = Bundle.main.resourcePath.map { "\($0)/\(name)" }
        let candidates = [
            bundleRes,
            "/opt/homebrew/bin/\(name)",
            "/usr/local/bin/\(name)",
            "/usr/bin/\(name)",
        ].compactMap { $0 }
        return candidates.first { FileManager.default.isExecutableFile(atPath: $0) }
    }

    private var isHttpInput: Bool {
        let low = config.url.lowercased()
        return low.hasPrefix("http://") || low.hasPrefix("https://")
    }

    private func buildHttpInputArgs(rwTimeoutUs: String? = nil) -> [String] {
        guard isHttpInput else { return [] }
        var args: [String] = []
        if let t = rwTimeoutUs {
            args.append(contentsOf: ["-rw_timeout", t])
        }
        var hdrLines: [String] = []
        var hasUserAgent = false
        for (k, v) in config.headers {
            if k.lowercased() == "user-agent" { hasUserAgent = true }
            hdrLines.append("\(k): \(v)")
        }
        if !hasUserAgent {
            args.append(contentsOf: ["-user_agent", "Andromeda/1.0.0"])
        }
        if !hdrLines.isEmpty {
            args.append(contentsOf: ["-headers", hdrLines.joined(separator: "\r\n") + "\r\n"])
        }
        return args
    }

    private func probeStreamWithFfprobe(ffprobePath: String) -> ProbedMediaInfo? {
        let proc = Process()
        proc.executableURL = URL(fileURLWithPath: ffprobePath)
        var args: [String] = [
            "-v", "quiet",
            "-print_format", "json",
            "-show_format",
            "-show_streams",
            "-analyzeduration", "2500000",
            "-probesize", "3000000",
        ]
        args.append(contentsOf: buildHttpInputArgs(rwTimeoutUs: "10000000"))
        args.append(config.url)
        proc.arguments = args

        let outPipe = Pipe()
        proc.standardInput = FileHandle.nullDevice
        proc.standardOutput = outPipe
        proc.standardError = FileHandle.nullDevice

        do {
            try proc.run()
        } catch {
            return nil
        }

        // Enforce 10s probe timeout so unreachable URLs never hang
        let doneSem = DispatchSemaphore(value: 0)
        var outputData = Data()
        DispatchQueue.global(qos: .utility).async {
            outputData = outPipe.fileHandleForReading.readDataToEndOfFile()
            proc.waitUntilExit()
            doneSem.signal()
        }

        if doneSem.wait(timeout: .now() + 10.0) == .timedOut {
            proc.terminate()
            return nil
        }

        guard !outputData.isEmpty,
              let root = try? JSONSerialization.jsonObject(with: outputData) as? [String: Any] else {
            return nil
        }

        let fmtDict = root["format"] as? [String: Any]
        let formatName = (fmtDict?["format_name"] as? String) ?? ""
        let durationSec: Double = {
            if let s = fmtDict?["duration"] as? String, let d = Double(s), d.isFinite && d > 0 { return d }
            if let n = fmtDict?["duration"] as? NSNumber { return n.doubleValue }
            return 0
        }()

        let streamsArr = (root["streams"] as? [[String: Any]]) ?? []
        var videoStreamIndex: Int?
        var videoCodec = ""
        var videoTag = ""
        var videoPixFmt = ""
        var dvProfile: Int?

        var audioList: [ProbedAudioStream] = []
        var subList: [ProbedSubStream] = []
        let textSubCodecs: Set<String> = ["subrip", "srt", "ass", "ssa", "webvtt", "mov_text", "text", "ttml"]

        for st in streamsArr {
            let sIdx = (st["index"] as? NSNumber)?.intValue ?? -1
            guard sIdx >= 0 else { continue }
            let cType = (st["codec_type"] as? String) ?? ""
            let cName = (st["codec_name"] as? String) ?? ""
            let tags = (st["tags"] as? [String: Any]) ?? [:]
            let disp = (st["disposition"] as? [String: Any]) ?? [:]
            let attachedPic = ((disp["attached_pic"] as? NSNumber)?.intValue ?? 0) == 1

            if cType == "video" && !attachedPic && videoStreamIndex == nil {
                videoStreamIndex = sIdx
                videoCodec = cName
                videoTag = (st["codec_tag_string"] as? String) ?? ""
                videoPixFmt = (st["pix_fmt"] as? String) ?? ""
                if let sideList = st["side_data_list"] as? [[String: Any]] {
                    for sd in sideList {
                        if let prof = (sd["dv_profile"] as? NSNumber)?.intValue {
                            dvProfile = prof
                        }
                    }
                }
            } else if cType == "audio" {
                let channels = (st["channels"] as? NSNumber)?.intValue ?? 2
                let langRaw = (tags["language"] as? String) ?? (tags["LANGUAGE"] as? String) ?? ""
                let titleRaw = (tags["title"] as? String) ?? (tags["TITLE"] as? String) ?? ""
                let langLabel = friendlyLanguageName(langRaw)
                let chLabel: String = {
                    switch channels {
                    case 1: return "Mono"
                    case 2: return "2.0"
                    case 6: return "5.1"
                    case 8: return "7.1"
                    default: return "\(channels)ch"
                    }
                }()
                let codecPretty = cName.uppercased()
                let classifiedAudio = classifyAudioTrack(language: langRaw, label: nil, title: titleRaw)
                let trackWord = config.isFrench ? "Piste" : "Track"
                let baseName = !titleRaw.isEmpty
                    ? (langLabel.isEmpty || titleRaw.lowercased().contains(langLabel.lowercased()) ? titleRaw : "\(langLabel) · \(titleRaw)")
                    : (classifiedAudio?.cleanLanguageLabel ?? (!langLabel.isEmpty ? langLabel : "\(trackWord) \(audioList.count + 1)"))
                let fullLabel = "\(baseName) (\(codecPretty) \(chLabel))"
                audioList.append(ProbedAudioStream(
                    ordinal: audioList.count,
                    streamIndex: sIdx,
                    codecName: cName,
                    channels: channels,
                    label: fullLabel,
                    classified: classifiedAudio
                ))
            } else if cType == "subtitle" && textSubCodecs.contains(cName.lowercased()) {
                let langRaw = (tags["language"] as? String) ?? (tags["LANGUAGE"] as? String) ?? ""
                let titleRaw = (tags["title"] as? String) ?? (tags["TITLE"] as? String) ?? ""
                let forced = ((disp["forced"] as? NSNumber)?.intValue ?? 0) == 1
                let hearingImpaired = ((disp["hearing_impaired"] as? NSNumber)?.intValue ?? 0) == 1
                guard let classified = classifySubtitleTrack(
                    language: langRaw,
                    label: nil,
                    title: titleRaw,
                    isForcedFlag: forced,
                    isSdhFlag: hearingImpaired
                ) else {
                    continue
                }
                subList.append(ProbedSubStream(
                    ordinal: subList.count,
                    streamIndex: sIdx,
                    codecName: cName,
                    label: classified.cleanLabel,
                    classified: classified
                ))
            }
        }

        let sortedProbedSubs = subList.sorted { a, b in
            if a.classified.language.sortRank != b.classified.language.sortRank {
                return a.classified.language.sortRank < b.classified.language.sortRank
            }
            if a.classified.variantSortRank != b.classified.variantSortRank {
                return a.classified.variantSortRank < b.classified.variantSortRank
            }
            if a.classified.subSortRank != b.classified.subSortRank {
                return a.classified.subSortRank < b.classified.subSortRank
            }
            return a.streamIndex < b.streamIndex
        }
        let probedSubLabels = formatDisambiguatedSubtitleLabels(sortedProbedSubs.map { ($0.classified, false) })
        let finalProbedSubs: [ProbedSubStream] = sortedProbedSubs.enumerated().map { idx, st in
            ProbedSubStream(
                ordinal: idx,
                streamIndex: st.streamIndex,
                codecName: st.codecName,
                label: probedSubLabels[idx],
                classified: st.classified
            )
        }

        return ProbedMediaInfo(
            formatName: formatName,
            durationSec: durationSec,
            videoStreamIndex: videoStreamIndex,
            videoCodec: videoCodec,
            videoTag: videoTag,
            videoPixFmt: videoPixFmt,
            dvProfile: dvProfile,
            audioStreams: audioList,
            textSubStreams: finalProbedSubs
        )
    }

    private func stopActiveRemux() {
        ffmpegProc?.terminate()
        ffmpegProc = nil
        hlsServer?.stop()
        hlsServer = nil
        if let dir = tempHlsDir {
            try? FileManager.default.removeItem(at: dir)
            tempHlsDir = nil
        }
    }

    private func startFfmpegRemuxAndPlay(ffmpegPath: String, startSec: Double) {
        remuxGeneration += 1
        let gen = remuxGeneration
        stopActiveRemux()
        teardownAvPlayerObservers()
        player.pause()
        player.replaceCurrentItem(with: nil)

        let tmp = URL(fileURLWithPath: NSTemporaryDirectory())
            .appendingPathComponent("andromeda_hls_\(UUID().uuidString.prefix(8))")
        try? FileManager.default.createDirectory(at: tmp, withIntermediateDirectories: true)
        tempHlsDir = tmp

        let server = LocalHlsServer(rootDir: tmp)
        guard let port = server.start() else {
            isUsingRemux = false
            attachAvPlayer(urlString: config.url, usingRemux: false)
            return
        }
        hlsServer = server
        isUsingRemux = true
        remuxOffsetSec = max(0, startSec)
        videoConfirmedDisplaying = false

        let playlistPath = tmp.appendingPathComponent("index.m3u8").path
        let segPattern = tmp.appendingPathComponent("seg_%05d.m4s").path

        var args: [String] = [
            "-nostdin",
            "-y",
            "-loglevel", "warning",
        ]
        if isHttpInput {
            args.append(contentsOf: [
                "-reconnect", "1",
                "-reconnect_streamed", "1",
                "-reconnect_delay_max", "4",
            ])
        }
        args.append(contentsOf: buildHttpInputArgs(rwTimeoutUs: "15000000"))
        if startSec > 1.0 {
            args.append(contentsOf: ["-ss", String(format: "%.3f", startSec)])
        }
        args.append(contentsOf: ["-i", config.url])

        // Map exact primary video stream (avoiding attached cover art!) + selected audio stream
        if let vIdx = probedInfo?.videoStreamIndex {
            args.append(contentsOf: ["-map", "0:\(vIdx)"])
        } else {
            args.append(contentsOf: ["-map", "0:v:0"])
        }

        if let info = probedInfo, !info.audioStreams.isEmpty {
            let safeOrd = max(0, min(info.audioStreams.count - 1, selectedAudioOrdinal))
            let aIdx = info.audioStreams[safeOrd].streamIndex
            args.append(contentsOf: ["-map", "0:\(aIdx)?"])
        } else {
            args.append(contentsOf: ["-map", "0:a:0?"])
        }

        // Video codec selection: lossless fMP4 remux (with hvc1 tag for HEVC!) or Apple Silicon VideoToolbox
        let vCodec = probedInfo?.videoCodec.lowercased() ?? ""
        if forceVideoTranscode {
            args.append(contentsOf: [
                "-c:v", "h264_videotoolbox",
                "-b:v", "10M",
                "-maxrate", "14M",
                "-bufsize", "20M",
                "-pix_fmt", "yuv420p",
                "-g", "96",
            ])
        } else if vCodec == "hevc" || vCodec == "h265" {
            args.append(contentsOf: ["-c:v", "copy", "-tag:v", "hvc1"])
        } else if vCodec == "h264" {
            args.append(contentsOf: ["-c:v", "copy"])
        } else if probedInfo == nil {
            // Unknown codec (probe skipped) -> hardware VideoToolbox guarantees 100% playable video
            args.append(contentsOf: [
                "-c:v", "h264_videotoolbox",
                "-b:v", "10M",
                "-pix_fmt", "yuv420p",
                "-g", "96",
            ])
        } else {
            args.append(contentsOf: [
                "-c:v", "h264_videotoolbox",
                "-b:v", "10M",
                "-pix_fmt", "yuv420p",
                "-g", "96",
            ])
        }

        // Audio: clean AAC 256k stereo guarantees flawless output on Mac speakers, AirPods, and AirPlay
        args.append(contentsOf: ["-c:a", "aac", "-ac", "2", "-b:a", "256k"])

        // fMP4 HLS segments (event playlist prevents Apple AVPlayer from treating it as a live-edge broadcast)
        args.append(contentsOf: [
            "-f", "hls",
            "-hls_playlist_type", "event",
            "-hls_time", "4",
            "-hls_list_size", "0",
            "-hls_segment_type", "fmp4",
            "-hls_fmp4_init_filename", "init.mp4",
            "-hls_segment_filename", segPattern,
            "-hls_flags", "independent_segments+temp_file",
            playlistPath,
        ])

        let proc = Process()
        proc.executableURL = URL(fileURLWithPath: ffmpegPath)
        proc.arguments = args
        proc.standardInput = FileHandle.nullDevice
        proc.standardOutput = FileHandle.nullDevice
        proc.standardError = FileHandle.nullDevice
        do {
            try proc.run()
            ffmpegProc = proc
        } catch {
            isUsingRemux = false
            attachAvPlayer(urlString: config.url, usingRemux: false)
            return
        }

        statusNote = forceVideoTranscode
            ? "Hardware-decoding video stream..."
            : (startSec > 1.0 ? "Seeking to \(formatTimecode(startSec))..." : "Preparing HD video stream...")
        isBuffering = true
        notifyState()

        DispatchQueue.global(qos: .userInitiated).async { [weak self] in
            guard let self else { return }
            let initFile = tmp.appendingPathComponent("init.mp4").path
            for _ in 0..<100 {
                if self.isCleanedUp || self.remuxGeneration != gen { return }
                if !proc.isRunning && !FileManager.default.fileExists(atPath: playlistPath) {
                    // ffmpeg exited before writing playlist -> if we tried -c:v copy, retry once with VideoToolbox!
                    DispatchQueue.main.async {
                        guard !self.isCleanedUp, self.remuxGeneration == gen else { return }
                        if !self.forceVideoTranscode {
                            self.forceVideoTranscode = true
                            self.startFfmpegRemuxAndPlay(ffmpegPath: ffmpegPath, startSec: startSec)
                        } else {
                            self.statusNote = nil
                            self.isUsingRemux = false
                            self.attachAvPlayer(urlString: self.config.url, usingRemux: false)
                        }
                    }
                    return
                }
                if FileManager.default.fileExists(atPath: playlistPath),
                   FileManager.default.fileExists(atPath: initFile),
                   let m3u8 = try? String(contentsOfFile: playlistPath, encoding: .utf8),
                   m3u8.contains(".m4s") {
                    DispatchQueue.main.async {
                        guard !self.isCleanedUp, self.remuxGeneration == gen else { return }
                        self.statusNote = nil
                        self.attachAvPlayer(urlString: "http://127.0.0.1:\(port)/index.m3u8", usingRemux: true)
                    }
                    return
                }
                Thread.sleep(forTimeInterval: 0.2)
            }
            DispatchQueue.main.async {
                guard !self.isCleanedUp, self.remuxGeneration == gen else { return }
                self.statusNote = nil
                self.isUsingRemux = false
                self.attachAvPlayer(urlString: self.config.url, usingRemux: false)
            }
        }
    }

    // MARK: - Embedded MKV Subtitle Live Extraction

    private func stopSubtitleExtraction() {
        subExtractTimer?.invalidate()
        subExtractTimer = nil
        subExtractProc?.terminate()
        subExtractProc = nil
        if let f = tempSubFile {
            try? FileManager.default.removeItem(at: f)
            tempSubFile = nil
        }
    }

    private func startEmbeddedSubtitleExtraction(ffmpegPath: String, streamIndex: Int, fromSec: Double) {
        stopSubtitleExtraction()
        let subUrl = URL(fileURLWithPath: NSTemporaryDirectory())
            .appendingPathComponent("andromeda_sub_\(UUID().uuidString.prefix(8)).vtt")
        tempSubFile = subUrl

        var args: [String] = [
            "-nostdin",
            "-y",
            "-loglevel", "error",
        ]
        if isHttpInput {
            args.append(contentsOf: [
                "-reconnect", "1",
                "-reconnect_streamed", "1",
            ])
        }
        args.append(contentsOf: buildHttpInputArgs(rwTimeoutUs: "15000000"))
        if fromSec > 1.0 {
            args.append(contentsOf: ["-ss", String(format: "%.2f", fromSec)])
        }
        args.append(contentsOf: [
            "-copyts",
            "-i", config.url,
            "-map", "0:\(streamIndex)",
            "-f", "webvtt",
            subUrl.path,
        ])

        let proc = Process()
        proc.executableURL = URL(fileURLWithPath: ffmpegPath)
        proc.arguments = args
        proc.standardInput = FileHandle.nullDevice
        proc.standardOutput = FileHandle.nullDevice
        proc.standardError = FileHandle.nullDevice
        do {
            try proc.run()
            subExtractProc = proc
        } catch {
            return
        }

        var lastFileSize: UInt64 = 0
        let timer = Timer.scheduledTimer(withTimeInterval: 1.0, repeats: true) { [weak self] t in
            guard let self, !self.isCleanedUp, let file = self.tempSubFile else {
                t.invalidate()
                return
            }
            let attrs = try? FileManager.default.attributesOfItem(atPath: file.path)
            let sz = (attrs?[.size] as? NSNumber)?.uint64Value ?? 0
            if sz > 0 && sz != lastFileSize {
                lastFileSize = sz
                if let data = try? Data(contentsOf: file),
                   let raw = self.decodeSubtitleData(data) {
                    let parsed = parseSubtitles(raw: raw)
                    if !parsed.isEmpty {
                        self.cues = parsed
                        self.updateSubtitleText(posMs: Int64(self.positionSec * 1000.0))
                        self.notifyState()
                    }
                }
            }
            if let p = self.subExtractProc, !p.isRunning {
                t.invalidate()
            }
        }
        RunLoop.main.add(timer, forMode: .common)
        subExtractTimer = timer
    }

    // MARK: - AVPlayer Attachment & Watchdog

    private func teardownAvPlayerObservers() {
        itemStatusObserver?.invalidate()
        itemStatusObserver = nil
        timeControlObserver?.invalidate()
        timeControlObserver = nil
        NotificationCenter.default.removeObserver(self, name: .AVPlayerItemDidPlayToEndTime, object: nil)
        if let obs = timeObserver {
            player.removeTimeObserver(obs)
            timeObserver = nil
        }
    }

    private func currentSeekableEndSec() -> Double {
        guard let item = player.currentItem else { return 0 }
        if let lastRange = item.seekableTimeRanges.last?.timeRangeValue {
            let end = CMTimeGetSeconds(CMTimeRangeGetEnd(lastRange))
            if end.isFinite && end > 0 { return end }
        }
        let d = CMTimeGetSeconds(item.duration)
        return (d.isFinite && d > 0) ? d : 0
    }

    private func isVideoDisplaying(item: AVPlayerItem) -> Bool {
        if playerLayerRef?.isReadyForDisplay == true { return true }
        let ps = item.presentationSize
        return ps.width > 16 && ps.height > 16
    }

    private func attachAvPlayer(urlString: String, usingRemux: Bool) {
        teardownAvPlayerObservers()
        isUsingRemux = usingRemux
        readyEmitted = false
        endedEmitted = false
        videoConfirmedDisplaying = false

        guard let mediaUrl = URL(string: urlString) else {
            errorMessage = "Invalid stream URL"
            emitJson(["type": "error", "message": "Invalid media URL"])
            notifyState()
            return
        }
        let useHeaders = !usingRemux && !config.headers.isEmpty
        let asset = useHeaders
            ? AVURLAsset(url: mediaUrl, options: ["AVURLAssetHTTPHeaderFieldsKey": config.headers])
            : AVURLAsset(url: mediaUrl)
        let item = AVPlayerItem(asset: asset)
        let captions = AVPlayerItemLegibleOutput()
        captions.setDelegate(self, queue: .main)
        item.add(captions)
        item.audioTimePitchAlgorithm = .spectral
        if isLiveStream {
            item.preferredForwardBufferDuration = 10.0
            if #available(macOS 10.15, *) {
                item.automaticallyPreservesTimeOffsetFromLive = true
            }
            player.automaticallyWaitsToMinimizeStalling = true
        }

        player.replaceCurrentItem(with: item)
        player.isMuted = isMuted
        player.volume = volume
        player.audioOutputDeviceUniqueID = nil

        itemStatusObserver = item.observe(\.status, options: [.initial, .new]) { [weak self] curItem, _ in
            DispatchQueue.main.async {
                guard let self, !self.isCleanedUp else { return }
                switch curItem.status {
                case .readyToPlay:
                    if !self.readyEmitted {
                        self.readyEmitted = true
                        self.isBuffering = false
                        self.errorMessage = nil
                        self.player.isMuted = self.isMuted
                        self.player.volume = self.volume
                        for track in curItem.tracks where track.assetTrack?.mediaType == .audio {
                            track.isEnabled = true
                        }
                        if !self.isUsingRemux,
                           let audGroup = curItem.asset.mediaSelectionGroup(forMediaCharacteristic: .audible),
                           !audGroup.options.isEmpty,
                           curItem.currentMediaSelection.selectedMediaOption(in: audGroup) == nil {
                            curItem.select(audGroup.options[0], in: audGroup)
                        }
                        if self.isUsingRemux {
                            let seekEnd = self.currentSeekableEndSec()
                            self.durationSec = max(self.probedDurationSec, self.remuxOffsetSec + seekEnd)
                        } else {
                            let rawDur = CMTimeGetSeconds(curItem.duration)
                            if rawDur.isFinite && rawDur > 0 {
                                self.durationSec = rawDur
                            }
                            if !self.isLiveStream && self.config.startMs > 5000 && !self.didSeekInitial {
                                self.didSeekInitial = true
                                self.player.seek(to: CMTime(value: self.config.startMs, timescale: 1000))
                            }
                        }
                        if !self.isLiveStream && abs(self.speed - 1.0) > 0.01 {
                            self.player.rate = self.speed
                        }
                        self.emitReadyTracks(item: curItem)
                        self.notifyState()
                    }
                case .failed:
                    // If direct play failed (e.g. MKV/HEVC) and ffmpeg is installed, auto-fallback to VideoToolbox HLS!
                    if !self.isUsingRemux, !self.blackVideoFallbackTriggered, let ffmpegBin = self.locateBinary("ffmpeg") {
                        self.blackVideoFallbackTriggered = true
                        self.forceVideoTranscode = true
                        self.startFfmpegRemuxAndPlay(ffmpegPath: ffmpegBin, startSec: self.positionSec)
                        return
                    }
                    let err = curItem.error?.localizedDescription ?? "Stream failed to load"
                    self.isBuffering = false
                    self.isPlaying = false
                    self.errorMessage = err
                    self.emitJson(["type": "error", "message": err])
                    self.notifyState()
                case .unknown:
                    break
                @unknown default:
                    break
                }
            }
        }

        timeControlObserver = player.observe(\.timeControlStatus, options: [.initial, .new]) { [weak self] pl, _ in
            DispatchQueue.main.async {
                guard let self, !self.isCleanedUp else { return }
                switch pl.timeControlStatus {
                case .playing:
                    self.isPlaying = true
                    self.isBuffering = false
                    self.updateDisplaySleepAssertion()
                    self.scheduleHudHide()
                case .waitingToPlayAtSpecifiedRate:
                    self.isBuffering = (self.errorMessage == nil)
                case .paused:
                    self.isPlaying = false
                    self.updateDisplaySleepAssertion()
                    if self.player.currentItem?.status == .readyToPlay || self.errorMessage != nil {
                        self.isBuffering = false
                    }
                @unknown default:
                    break
                }
                self.notifyState()
            }
        }

        NotificationCenter.default.addObserver(
            self,
            selector: #selector(onPlaybackEnded),
            name: .AVPlayerItemDidPlayToEndTime,
            object: item
        )

        let interval = CMTime(seconds: 0.25, preferredTimescale: 600)
        var lastTickSec = -1
        timeObserver = player.addPeriodicTimeObserver(forInterval: interval, queue: .main) { [weak self] time in
            guard let self, !self.isCleanedUp, let curItem = self.player.currentItem else { return }
            if !self.readyEmitted && curItem.status == .readyToPlay {
                self.readyEmitted = true
                self.isBuffering = false
                if !self.isUsingRemux && !self.isLiveStream && self.config.startMs > 5000 && !self.didSeekInitial {
                    self.didSeekInitial = true
                    self.player.seek(to: CMTime(value: self.config.startMs, timescale: 1000))
                }
                if !self.isLiveStream && abs(self.speed - 1.0) > 0.01 {
                    self.player.rate = self.speed
                }
                self.emitReadyTracks(item: curItem)
            } else if curItem.status == .failed {
                let err = curItem.error?.localizedDescription ?? (self.config.isFrench ? "Échec de la lecture" : "Playback failed")
                self.isBuffering = false
                self.errorMessage = err
                self.emitJson(["type": "error", "message": err])
            }

            let rawAvSec = max(0.0, CMTimeGetSeconds(time))
            let absSec = self.isUsingRemux ? (self.remuxOffsetSec + rawAvSec) : rawAvSec
            self.positionSec = absSec

            if self.isUsingRemux {
                let seekEnd = self.currentSeekableEndSec()
                let total = max(self.probedDurationSec, self.remuxOffsetSec + seekEnd)
                if total > 0 { self.durationSec = total }
            } else if self.isLiveStream {
                if let lastRange = curItem.seekableTimeRanges.last?.timeRangeValue {
                    let end = CMTimeGetSeconds(CMTimeRangeGetEnd(lastRange))
                    let span = CMTimeGetSeconds(lastRange.duration)
                    if end.isFinite && end > 0 {
                        self.liveEdgeSec = max(self.liveEdgeSec, end)
                        self.liveSeekable = span.isFinite && span > 15.0
                        self.behindLiveSec = max(0.0, self.liveEdgeSec - absSec)
                    }
                }
            } else {
                let rawDur = CMTimeGetSeconds(curItem.duration)
                if rawDur.isFinite && rawDur > 0 {
                    self.durationSec = rawDur
                    if self.validateTorBoxDurationIfNeeded(rawDur) {
                        return
                    }
                }
            }

            self.isPlaying = self.player.rate > 0.01
            self.isBuffering = (curItem.status == .unknown) || (self.isPlaying && !curItem.isPlaybackLikelyToKeepUp && curItem.isPlaybackBufferEmpty)

            // Black-video safety watchdog: if audio plays >2.5s with zero rendered video frames,
            // auto-upgrade to Apple Silicon VideoToolbox hardware transcode! (Never remux live streams.)
            if self.isVideoDisplaying(item: curItem) {
                self.videoConfirmedDisplaying = true
            } else if !self.isLiveStream && !self.videoConfirmedDisplaying && self.isPlaying && rawAvSec >= 2.5 && !self.blackVideoFallbackTriggered {
                self.blackVideoFallbackTriggered = true
                if let ffmpegBin = self.locateBinary("ffmpeg"), !self.forceVideoTranscode {
                    self.forceVideoTranscode = true
                    self.startFfmpegRemuxAndPlay(ffmpegPath: ffmpegBin, startSec: absSec)
                    return
                } else if self.locateBinary("ffmpeg") == nil {
                    self.statusNote = "Video codec unsupported natively — switch Server or install ffmpeg"
                }
            }

            if self.isLiveStream {
                self.notifyState()
                return
            }

            self.updateSubtitleText(posMs: Int64(absSec * 1000.0))
            self.notifyState()

            let secBucket = Int(absSec)
            if secBucket != lastTickSec && !self.currentStreamDurationRejected {
                lastTickSec = secBucket
                if absSec > 0.5 { self.lastValidPositionSec = absSec }
                self.emitJson([
                    "type": "tick",
                    "posMs": Int64(absSec * 1000.0),
                    "durMs": Int64(self.durationSec * 1000.0),
                    "playing": self.isPlaying,
                ])
            }
        }

        player.play()
        if abs(speed - 1.0) > 0.01 {
            player.rate = speed
        }
        notifyState()
    }

    private func emitReadyTracks(item: AVPlayerItem) {
        if isUsingRemux, let info = probedInfo {
            // Preserve the rich multi-track audio & embedded subtitle metadata discovered by ffprobe
            if info.audioStreams.isEmpty && audioTracks.isEmpty {
                audioTracks = [TrackOption(id: 0, label: config.isFrench ? "Audio par défaut (AAC 2.0)" : "Default Audio (AAC 2.0)", selected: true)]
            }
            let audioPayload: [[String: Any]] = audioTracks.map {
                ["index": $0.id, "label": $0.label, "selected": $0.selected]
            }
            let subPayload: [[String: Any]] = embeddedSubTracks.map {
                ["index": $0.id, "label": $0.label, "selected": $0.selected]
            }
            emitJson(["type": "ready", "audioTracks": audioPayload, "subTracks": subPayload])
            if activePopover == .audio || activePopover == .subtitles {
                onPopoverChanged?()
            }
            notifyState()
            return
        }

        // Direct AVPlayer stream: load media selection groups asynchronously (safe for progressive HTTP MP4/HLS)
        Task { [weak self] in
            guard let self else { return }
            let audGroup = try? await item.asset.loadMediaSelectionGroup(for: .audible)
            let legGroup = try? await item.asset.loadMediaSelectionGroup(for: .legible)
            await MainActor.run {
                guard !self.isCleanedUp else { return }
                struct AvAudioCandidate {
                    let index: Int
                    let label: String
                    let selected: Bool
                    let classified: ClassifiedAudioTrack?
                    let option: AVMediaSelectionOption?
                }
                var rawAvAudio: [AvAudioCandidate] = []
                let audioTrackWord = self.config.isFrench ? "Piste audio" : "Audio Track"
                if let group = audGroup, !group.options.isEmpty {
                    let currentSelectedOpt = item.currentMediaSelection.selectedMediaOption(in: group)
                    for (idx, opt) in group.options.enumerated() {
                        let lang = opt.extendedLanguageTag ?? opt.locale?.identifier ?? ""
                        let sel = (currentSelectedOpt == opt) || (idx == 0 && currentSelectedOpt == nil)
                        let cls = classifyAudioTrack(language: lang, label: opt.displayName)
                        let lbl = opt.displayName.isEmpty ? (cls?.cleanLanguageLabel ?? "\(audioTrackWord) \(idx + 1)") : opt.displayName
                        rawAvAudio.append(AvAudioCandidate(index: idx, label: lbl, selected: sel, classified: cls, option: opt))
                    }
                } else {
                    let avAudio = item.tracks.filter { $0.assetTrack?.mediaType == .audio }
                    for (idx, tr) in avAudio.enumerated() {
                        let lang = tr.assetTrack?.languageCode ?? ""
                        let cls = classifyAudioTrack(language: lang, label: nil)
                        let nice = cls?.cleanLanguageLabel ?? self.friendlyLanguageName(lang)
                        let lbl = nice.isEmpty ? "\(audioTrackWord) \(idx + 1)" : nice
                        rawAvAudio.append(AvAudioCandidate(index: idx, label: lbl, selected: tr.isEnabled || idx == 0, classified: cls, option: nil))
                    }
                }
                let preferFrench = isFrenchAudioPreference(self.config.preferredAudioLang)
                let desiredLang: AllowedAudioLanguage = preferFrench ? .french : .english
                let allowedAvAudio = rawAvAudio
                    .filter { $0.classified != nil }
                    .sorted { a, b in
                        let ra = audioTrackSortRank(a.classified!, preferFrench: preferFrench)
                        let rb = audioTrackSortRank(b.classified!, preferFrench: preferFrench)
                        if ra != rb { return ra < rb }
                        return a.index < b.index
                    }
                var autoSelectedIdx: Int? = nil
                if let group = audGroup, let best = allowedAvAudio.first(where: { $0.classified?.language == desiredLang }), let opt = best.option {
                    if !best.selected {
                        item.select(opt, in: group)
                    }
                    autoSelectedIdx = best.index
                }
                let filteredAvAudio: [AvAudioCandidate]
                if !allowedAvAudio.isEmpty {
                    filteredAvAudio = allowedAvAudio
                } else if let fallback = rawAvAudio.first(where: { $0.selected }) ?? rawAvAudio.first {
                    filteredAvAudio = [fallback]
                } else {
                    filteredAvAudio = []
                }
                var audioOut: [TrackOption] = filteredAvAudio.map { cand in
                    let isSel = autoSelectedIdx != nil ? (cand.index == autoSelectedIdx) : cand.selected
                    return TrackOption(id: cand.index, label: cand.label, selected: isSel)
                }
                var audioPayload: [[String: Any]] = audioOut.map {
                    ["index": $0.id, "label": $0.label, "selected": $0.selected]
                }
                if audioOut.isEmpty {
                    let defLbl = self.config.isFrench ? "Audio par défaut" : "Default Audio"
                    audioOut = [TrackOption(id: 0, label: defLbl, selected: true)]
                    audioPayload = [["index": 0, "label": defLbl, "selected": true]]
                }
                self.audioTracks = audioOut

                struct AvSubCandidate {
                    let optionIndex: Int
                    let selected: Bool
                    let classified: ClassifiedSubtitle
                }
                var avSubCandidates: [AvSubCandidate] = []
                if let group = legGroup, !group.options.isEmpty {
                    let currentSelectedOpt = item.currentMediaSelection.selectedMediaOption(in: group)
                    for (idx, opt) in group.options.enumerated() {
                        let lang = opt.extendedLanguageTag ?? opt.locale?.identifier ?? ""
                        let isForced = opt.hasMediaCharacteristic(.containsOnlyForcedSubtitles)
                        let isSdh = opt.hasMediaCharacteristic(.describesMusicAndSoundForAccessibility)
                            || opt.hasMediaCharacteristic(.transcribesSpokenDialogForAccessibility)
                        let sel = (currentSelectedOpt == opt)
                        guard let classified = classifySubtitleTrack(
                            language: lang,
                            label: opt.displayName,
                            isForcedFlag: isForced,
                            isSdhFlag: isSdh
                        ) else {
                            // Never allow AVPlayer auto-selection to keep a non-EN/FR subtitle enabled.
                            if sel {
                                item.select(nil, in: group)
                            }
                            continue
                        }
                        avSubCandidates.append(
                            AvSubCandidate(optionIndex: idx, selected: sel, classified: classified)
                        )
                    }
                }
                let sortedAvSubs = avSubCandidates.sorted { a, b in
                    if a.classified.language.sortRank != b.classified.language.sortRank {
                        return a.classified.language.sortRank < b.classified.language.sortRank
                    }
                    if a.classified.variantSortRank != b.classified.variantSortRank {
                        return a.classified.variantSortRank < b.classified.variantSortRank
                    }
                    if a.classified.subSortRank != b.classified.subSortRank {
                        return a.classified.subSortRank < b.classified.subSortRank
                    }
                    return a.optionIndex < b.optionIndex
                }
                let avSubLabels = formatDisambiguatedSubtitleLabels(sortedAvSubs.map { ($0.classified, false) })
                var autoAvSubIdx: Int? = nil
                if !self.config.isLive, let group = legGroup, !group.options.isEmpty {
                    if let picked = pickStartupSubtitleTrack(
                        tracks: sortedAvSubs,
                        preferredSubLang: self.config.preferredSubLang,
                        preferredAudioOrAppLang: self.config.preferredAudioLang,
                        languageOf: { $0.classified.language.canonicalCode },
                        labelOf: { $0.classified.cleanLabel },
                        isForcedFlagOf: { $0.classified.isForced },
                        isSdhFlagOf: { $0.classified.isSdh },
                        isExternalOf: { _ in false }
                    ), picked.optionIndex >= 0 && picked.optionIndex < group.options.count {
                        let opt = group.options[picked.optionIndex]
                        if !picked.selected {
                            item.select(opt, in: group)
                        }
                        autoAvSubIdx = picked.optionIndex
                    } else {
                        item.select(nil, in: group)
                    }
                }
                let subOut: [TrackOption] = sortedAvSubs.enumerated().map { idx, cand in
                    let isSel = autoAvSubIdx != nil ? (cand.optionIndex == autoAvSubIdx) : false
                    return TrackOption(
                        id: cand.optionIndex,
                        label: avSubLabels[idx],
                        selected: isSel,
                        subtitleClass: cand.classified
                    )
                }
                let subPayload: [[String: Any]] = subOut.map {
                    ["index": $0.id, "label": $0.label, "selected": $0.selected]
                }
                self.embeddedSubTracks = subOut
                if let activeEmb = subOut.first(where: { $0.selected }) {
                    self.selectedSubKey = "emb:\(activeEmb.id)"
                } else if self.selectedSubKey.hasPrefix("emb:") {
                    self.selectedSubKey = "off"
                }
                self.emitJson(["type": "ready", "audioTracks": audioPayload, "subTracks": subPayload])
                if self.activePopover == .audio || self.activePopover == .subtitles {
                    self.onPopoverChanged?()
                }
                self.notifyState()
            }
        }
    }

    private func decodeSubtitleData(_ data: Data) -> String? {
        if let s = String(data: data, encoding: .utf8) { return s }
        if let s = String(data: data, encoding: .windowsCP1252) { return s }
        if let s = String(data: data, encoding: .isoLatin1) { return s }
        return nil
    }

    private func loadExternalSubtitles(urlStr: String) {
        externalSubTask?.cancel()
        externalSubTask = nil
        guard let url = URL(string: urlStr) else { return }
        var req = URLRequest(url: url)
        req.setValue("Andromeda/1.0.0", forHTTPHeaderField: "User-Agent")
        let task = URLSession.shared.dataTask(with: req) { [weak self] data, _, _ in
            guard let self, let data, let text = self.decodeSubtitleData(data) else { return }
            let parsed = parseSubtitles(raw: text)
            DispatchQueue.main.async {
                guard !self.isCleanedUp, self.selectedSubKey == "ext:\(urlStr)" else { return }
                self.cues = parsed
                self.updateSubtitleText(posMs: Int64(self.positionSec * 1000.0))
                self.notifyState()
            }
        }
        externalSubTask = task
        task.resume()
    }

    private func updateSubtitleText(posMs: Int64) {
        let shouldRenderCues = selectedSubKey.hasPrefix("ext:") || (isUsingRemux && selectedSubKey.hasPrefix("emb:"))
        guard shouldRenderCues, !cues.isEmpty else {
            if !currentSubtitleText.isEmpty { currentSubtitleText = "" }
            return
        }
        let next = cues.first(where: { posMs >= $0.startMs && posMs <= $0.endMs })?.text ?? ""
        if next != currentSubtitleText { currentSubtitleText = next }
    }

    private func friendlyLanguageName(_ raw: String) -> String {
        let clean = raw.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        if clean.isEmpty || clean == "und" || clean == "unk" { return "" }
        let map: [String: String] = [
            "en": "English", "eng": "English",
            "fr": "French", "fre": "French", "fra": "French",
            "es": "Spanish", "spa": "Spanish",
            "de": "German", "ger": "German", "deu": "German",
            "it": "Italian", "ita": "Italian",
            "pt": "Portuguese", "por": "Portuguese",
            "ja": "Japanese", "jpn": "Japanese",
            "ko": "Korean", "kor": "Korean",
            "zh": "Chinese", "chi": "Chinese", "zho": "Chinese",
            "ru": "Russian", "rus": "Russian",
            "ar": "Arabic", "ara": "Arabic",
            "hi": "Hindi", "hin": "Hindi",
            "nl": "Dutch", "dut": "Dutch", "nld": "Dutch",
            "pl": "Polish", "pol": "Polish",
            "tr": "Turkish", "tur": "Turkish",
            "sv": "Swedish", "swe": "Swedish",
            "no": "Norwegian", "nor": "Norwegian",
            "da": "Danish", "dan": "Danish",
            "fi": "Finnish", "fin": "Finnish",
        ]
        if let hit = map[clean] { return hit }
        if let localized = Locale(identifier: config.isFrench ? "fr_CA" : "en_US").localizedString(forLanguageCode: clean), !localized.isEmpty {
            return localized.capitalized
        }
        return clean.uppercased()
    }

    @objc private func onPlaybackEnded() {
        // Ignore premature end during a remux seek restart or rejected short TorBox placeholder
        if isUsingRemux && probedDurationSec > 0 && positionSec < probedDurationSec - 15.0 {
            return
        }
        if currentStreamDurationRejected {
            return
        }
        if !endedEmitted {
            endedEmitted = true
            isPlaying = false
            isBuffering = false
            statusNote = nil
            updateDisplaySleepAssertion()
            emitJson(["type": "ended"])
            notifyState()
        }
    }

    func pictureInPictureControllerWillStartPictureInPicture(_ pictureInPictureController: AVPictureInPictureController) {
        DispatchQueue.main.async { [weak self] in
            self?.pipActive = true
            self?.notifyState()
        }
    }

    func pictureInPictureControllerDidStopPictureInPicture(_ pictureInPictureController: AVPictureInPictureController) {
        DispatchQueue.main.async { [weak self] in
            self?.pipActive = false
            self?.notifyState()
        }
    }

    func cleanup() {
        isCleanedUp = true
        detectedLiveStream = false
        liveEdgeSec = 0
        liveSeekable = false
        behindLiveSec = 0
        teardownRemoteMediaCommands()
        remuxGeneration += 1
        serverAttemptGen += 1
        cancelServerWatchdogs()
        serverWatchdogWorkItem = nil
        audioOnlyWatchdogWorkItem = nil
        externalSubTask?.cancel()
        externalSubTask = nil
        hideHudWorkItem?.cancel()
        hideHudWorkItem = nil
        toastWorkItem?.cancel()
        toastWorkItem = nil
        seekDebounceWorkItem?.cancel()
        seekDebounceWorkItem = nil
        wpRemoteGuardWorkItem?.cancel()
        wpRemoteGuardWorkItem = nil
        updateDisplaySleepAssertion()
        mpvEngine?.destroy()
        mpvEngine = nil
        mpvLayerRef = nil
        teardownAvPlayerObservers()
        playerLayerRef?.player = nil
        playerLayerRef = nil
        pipPossibleObserver?.invalidate()
        pipPossibleObserver = nil
        pipController?.delegate = nil
        pipController = nil
        NotificationCenter.default.removeObserver(self)
        player.pause()
        player.replaceCurrentItem(with: nil)
        stopSubtitleExtraction()
        stopActiveRemux()
        cues.removeAll()
        audioTracks.removeAll()
        embeddedSubTracks.removeAll()
        externalSubtitles.removeAll()
        streams.removeAll()
        episodes.removeAll()
        castStripActors.removeAll()
        probedInfo = nil
        onStateChanged = nil
        onPopoverChanged = nil
        onHudVisibilityChanged = nil
        onRequestClose = nil
        onRequireAvPlayerFallback = nil
        eventSink = nil
    }

    func emitClosed() {
        emitJson(["type": "closed"])
    }

    private func emitJson(_ dict: [String: Any]) {
        guard let data = try? JSONSerialization.data(withJSONObject: dict),
              let line = String(data: data, encoding: .utf8) else { return }
        if let sink = eventSink {
            sink(line)
        }
    }
}
