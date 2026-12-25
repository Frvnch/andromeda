import Cocoa
import Foundation
import WebKit

public typealias AndromedaEventCallback = @convention(c) (UnsafePointer<CChar>?) -> Void

// MARK: - Inline Same-Window Trailer Player View (WKWebView)

final class TrailerRootView: NSView, WKNavigationDelegate {
    private let webView: WKWebView
    private let cubeLoader = WiseBatCubeNSView()
    private let onClose: () -> Void

    init(youtubeId: String, title: String, onClose: @escaping () -> Void) {
        self.onClose = onClose
        let cfg = WKWebViewConfiguration()
        cfg.mediaTypesRequiringUserActionForPlayback = []
        cfg.allowsAirPlayForMediaPlayback = true
        self.webView = WKWebView(frame: .zero, configuration: cfg)
        super.init(frame: .zero)
        wantsLayer = true
        layer?.backgroundColor = NSColor.black.cgColor
        layer?.cornerRadius = 12
        layer?.cornerCurve = .continuous
        layer?.masksToBounds = true

        webView.navigationDelegate = self
        webView.setValue(false, forKey: "drawsBackground")
        webView.wantsLayer = true
        webView.layer?.cornerRadius = 12
        webView.layer?.cornerCurve = .continuous
        webView.layer?.masksToBounds = true
        webView.translatesAutoresizingMaskIntoConstraints = false
        addSubview(webView)
        NSLayoutConstraint.activate([
            webView.leadingAnchor.constraint(equalTo: leadingAnchor),
            webView.trailingAnchor.constraint(equalTo: trailingAnchor),
            webView.topAnchor.constraint(equalTo: topAnchor),
            webView.bottomAnchor.constraint(equalTo: bottomAnchor),
        ])

        cubeLoader.translatesAutoresizingMaskIntoConstraints = false
        addSubview(cubeLoader)
        NSLayoutConstraint.activate([
            cubeLoader.centerXAnchor.constraint(equalTo: centerXAnchor),
            cubeLoader.centerYAnchor.constraint(equalTo: centerYAnchor),
            cubeLoader.widthAnchor.constraint(equalToConstant: 52),
            cubeLoader.heightAnchor.constraint(equalToConstant: 52),
        ])
        cubeLoader.startAnimating()

        // Standard circular Back button matching CinemaRootView (no title pill)
        let backButtonPill = makeGlassPanel(cornerRadius: 17)
        backButtonPill.translatesAutoresizingMaskIntoConstraints = false
        let backBtn = HoverIconButton(frame: .zero)
        backBtn.isBordered = false
        backBtn.title = ""
        backBtn.target = self
        backBtn.action = #selector(onBack)
        backBtn.image = makeAndromedaBackArrowImage(pointSize: 17)
        backBtn.contentTintColor = .white.withAlphaComponent(0.92)
        backBtn.translatesAutoresizingMaskIntoConstraints = false
        backButtonPill.addSubview(backBtn)
        addSubview(backButtonPill)
        NSLayoutConstraint.activate([
            backButtonPill.leadingAnchor.constraint(equalTo: leadingAnchor, constant: 82),
            backButtonPill.topAnchor.constraint(equalTo: topAnchor, constant: 14),
            backButtonPill.widthAnchor.constraint(equalToConstant: 34),
            backButtonPill.heightAnchor.constraint(equalToConstant: 34),
            backBtn.centerXAnchor.constraint(equalTo: backButtonPill.centerXAnchor),
            backBtn.centerYAnchor.constraint(equalTo: backButtonPill.centerYAnchor),
        ])

        let safeYt = youtubeId.filter { $0.isLetter || $0.isNumber || $0 == "_" || $0 == "-" }
        let safeJsTitle = title
            .replacingOccurrences(of: "\\", with: "\\\\")
            .replacingOccurrences(of: "\"", with: "\\\"")
            .replacingOccurrences(of: "\n", with: " ")
        let html = """
        <!doctype html>
        <html>
        <head><meta name="viewport" content="width=device-width,initial-scale=1">
        <style>html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden}
        iframe{width:100%;height:100%;border:0}</style></head>
        <body>
        <iframe id="yt" src="https://www.youtube-nocookie.com/embed/\(safeYt)?autoplay=1&rel=0&modestbranding=1&playsinline=1&enablejsapi=1"
          allow="autoplay; encrypted-media; fullscreen; picture-in-picture" allowfullscreen></iframe>
        <script>
        (function(){
          if (!('mediaSession' in navigator)) return;
          try {
            navigator.mediaSession.metadata = new MediaMetadata({ title: "\(safeJsTitle)", artist: "Andromeda" });
            var send = function(fn){
              var f = document.getElementById('yt');
              if (f && f.contentWindow) f.contentWindow.postMessage(JSON.stringify({ event: 'command', func: fn, args: [] }), '*');
            };
            navigator.mediaSession.setActionHandler('play', function(){ send('playVideo'); });
            navigator.mediaSession.setActionHandler('pause', function(){ send('pauseVideo'); });
            navigator.mediaSession.setActionHandler('stop', function(){ send('stopVideo'); });
          } catch (e) {}
        })();
        </script>
        </body></html>
        """
        webView.loadHTMLString(html, baseURL: URL(string: "https://www.youtube-nocookie.com"))
    }

    required init?(coder: NSCoder) { fatalError() }

    deinit {
        cleanup()
    }

    @objc private func onBack() { onClose() }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        cubeLoader.stopAnimating()
        cubeLoader.isHidden = true
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        cubeLoader.stopAnimating()
        cubeLoader.isHidden = true
    }

    func cleanup() {
        cubeLoader.stopAnimating()
        webView.navigationDelegate = nil
        webView.stopLoading()
        webView.loadHTMLString("", baseURL: nil)
    }
}

// MARK: - Singleton In-Window Host Controller (Zero Separate Windows!)

final class EmbeddedHostController {
    static let shared = EmbeddedHostController()

    private weak var hostWindow: NSWindow?
    private var activeCinemaView: CinemaRootView?
    private var activeTrailerView: TrailerRootView?
    private var activeVm: PlayerViewModel?
    private var eventMonitor: Any?
    private var windowResizeObservers: [NSObjectProtocol] = []
    private var eventCallback: AndromedaEventCallback?

    private func resolveWindow(windowLayerPtr: UnsafeMutableRawPointer?) -> NSWindow? {
        if let raw = windowLayerPtr {
            let layer = Unmanaged<CALayer>.fromOpaque(raw).takeRetainedValue()
            for w in NSApp.windows {
                if let cv = w.contentView {
                    if cv.layer === layer || cv.layer?.sublayers?.contains(where: { $0 === layer }) == true {
                        return w
                    }
                }
            }
        }
        return NSApp.keyWindow ?? NSApp.mainWindow ?? NSApp.windows.first(where: { $0.isVisible })
    }

    func attachPlayer(windowLayerPtr: UnsafeMutableRawPointer?, configJson: String, callback: AndromedaEventCallback?) {
        DispatchQueue.main.async {
            self.detachInternal(emitClosed: false)
            guard let win = self.resolveWindow(windowLayerPtr: windowLayerPtr),
                  let contentView = win.contentView else {
                self.fire(callback, json: "{\"type\":\"error\",\"message\":\"Unable to locate Andromeda host window\"}")
                return
            }
            guard let data = configJson.data(using: .utf8),
                  let cfg = try? JSONDecoder().decode(EmbeddedPlayerConfig.self, from: data) else {
                self.fire(callback, json: "{\"type\":\"error\",\"message\":\"Invalid player configuration\"}")
                return
            }

            self.hostWindow = win
            self.eventCallback = callback

            let vm = PlayerViewModel(config: cfg)
            vm.window = win
            vm.isFullscreen = win.styleMask.contains(.fullScreen)
            vm.eventSink = { [weak self] jsonStr in
                self?.fire(self?.eventCallback, json: jsonStr)
            }
            vm.onHudVisibilityChanged = { [weak self] visible in
                self?.setTrafficLights(visible: visible)
                self?.setCursorHidden(!visible)
            }
            vm.onRequestClose = { [weak self] in
                self?.detachInternal(emitClosed: true)
            }

            let cinema = CinemaRootView(vm: vm)
            cinema.translatesAutoresizingMaskIntoConstraints = false
            cinema.layer?.zPosition = 1000
            contentView.addSubview(cinema, positioned: .above, relativeTo: nil)
            NSLayoutConstraint.activate([
                cinema.leadingAnchor.constraint(equalTo: contentView.leadingAnchor),
                cinema.trailingAnchor.constraint(equalTo: contentView.trailingAnchor),
                cinema.topAnchor.constraint(equalTo: contentView.topAnchor),
                cinema.bottomAnchor.constraint(equalTo: contentView.bottomAnchor),
            ])
            cinema.needsLayout = true
            cinema.layoutSubtreeIfNeeded()
            win.makeFirstResponder(cinema)

            self.activeVm = vm
            self.activeCinemaView = cinema

            // Force-sync player geometry on live resize and macOS native fullscreen enter/exit
            // (Compose/AWT contentView does not always propagate autoresizingMask across fullscreen transitions).
            let syncCinemaBounds: () -> Void = { [weak self] in
                guard let self, let cv = self.hostWindow?.contentView, let view = self.activeCinemaView else { return }
                view.frame = cv.bounds
                view.needsLayout = true
                view.layoutSubtreeIfNeeded()
            }
            let nc = NotificationCenter.default
            self.windowResizeObservers = [
                nc.addObserver(forName: NSWindow.didResizeNotification, object: win, queue: .main) { _ in syncCinemaBounds() },
                nc.addObserver(forName: NSWindow.didEnterFullScreenNotification, object: win, queue: .main) { [weak self] _ in
                    self?.activeVm?.isFullscreen = true
                    self?.activeCinemaView?.needsLayout = true
                    syncCinemaBounds()
                    self?.activeVm?.onStateChanged?()
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) { syncCinemaBounds() }
                },
                nc.addObserver(forName: NSWindow.didExitFullScreenNotification, object: win, queue: .main) { [weak self] _ in
                    self?.activeVm?.isFullscreen = false
                    self?.activeCinemaView?.needsLayout = true
                    syncCinemaBounds()
                    self?.activeVm?.onStateChanged?()
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.15) { syncCinemaBounds() }
                },
            ]

            self.eventMonitor = NSEvent.addLocalMonitorForEvents(matching: [.mouseMoved, .keyDown]) { [weak self] ev in
                guard let self, let curVm = self.activeVm else { return ev }
                if ev.type == .mouseMoved {
                    NSCursor.setHiddenUntilMouseMoves(false)
                    curVm.revealHud()
                    return ev
                }
                if ev.type == .keyDown {
                    return self.handlePlayerKey(ev, vm: curVm) ? nil : ev
                }
                return ev
            }

            vm.start()
        }
    }

    func attachTrailer(windowLayerPtr: UnsafeMutableRawPointer?, youtubeId: String, title: String, callback: AndromedaEventCallback?) {
        DispatchQueue.main.async {
            self.detachInternal(emitClosed: false)
            guard let win = self.resolveWindow(windowLayerPtr: windowLayerPtr),
                  let contentView = win.contentView else {
                self.fire(callback, json: "{\"type\":\"closed\"}")
                return
            }

            self.hostWindow = win
            self.eventCallback = callback

            let trailer = TrailerRootView(youtubeId: youtubeId, title: title) { [weak self] in
                self?.detachInternal(emitClosed: true)
            }
            trailer.frame = contentView.bounds
            trailer.autoresizingMask = [.width, .height]
            trailer.layer?.zPosition = 1000
            let isFs = win.styleMask.contains(.fullScreen)
            trailer.layer?.cornerRadius = isFs ? 0 : 12
            contentView.addSubview(trailer, positioned: .above, relativeTo: nil)
            win.makeFirstResponder(trailer)
            self.activeTrailerView = trailer

            let nc = NotificationCenter.default
            self.windowResizeObservers = [
                nc.addObserver(forName: NSWindow.didEnterFullScreenNotification, object: win, queue: .main) { [weak self] _ in
                    self?.activeTrailerView?.layer?.cornerRadius = 0
                },
                nc.addObserver(forName: NSWindow.didExitFullScreenNotification, object: win, queue: .main) { [weak self] _ in
                    self?.activeTrailerView?.layer?.cornerRadius = 12
                },
            ]

            self.eventMonitor = NSEvent.addLocalMonitorForEvents(matching: [.keyDown]) { [weak self] ev in
                guard let self, self.activeTrailerView != nil else { return ev }
                if ev.keyCode == 53 { // Esc
                    self.detachInternal(emitClosed: true)
                    return nil
                }
                return ev
            }
        }
    }

    func sendCommand(_ json: String) {
        activeVm?.handleJsonCommand(json)
    }

    func detach() {
        DispatchQueue.main.async {
            self.detachInternal(emitClosed: false)
        }
    }

    private func detachInternal(emitClosed: Bool) {
        if let mon = eventMonitor {
            NSEvent.removeMonitor(mon)
            eventMonitor = nil
        }
        for obs in windowResizeObservers {
            NotificationCenter.default.removeObserver(obs)
        }
        windowResizeObservers.removeAll()
        setTrafficLights(visible: true)
        NSCursor.setHiddenUntilMouseMoves(false)

        let cb = eventCallback
        if let vm = activeVm {
            vm.cleanup()
            activeVm = nil
        }
        if let cv = activeCinemaView {
            cv.cleanup()
            cv.removeFromSuperview()
            activeCinemaView = nil
        }
        if let tv = activeTrailerView {
            tv.cleanup()
            tv.removeFromSuperview()
            activeTrailerView = nil
        }
        if let cv = hostWindow?.contentView {
            hostWindow?.makeFirstResponder(cv)
        }
        if emitClosed {
            fire(cb, json: "{\"type\":\"closed\"}")
        }
        eventCallback = nil
    }

    private func setCursorHidden(_ hidden: Bool) {
        if !hidden {
            NSCursor.setHiddenUntilMouseMoves(false)
            return
        }
        guard NSApp.isActive,
              let win = hostWindow,
              win.isKeyWindow,
              let vm = activeVm,
              vm.isPlaying,
              vm.activePopover == nil,
              !vm.autoPlayVisible,
              win.frame.contains(NSEvent.mouseLocation) else {
            return
        }
        NSCursor.setHiddenUntilMouseMoves(true)
    }

    private func handlePlayerKey(_ ev: NSEvent, vm: PlayerViewModel) -> Bool {
        if let fr = hostWindow?.firstResponder, (fr is NSTextView || fr is NSTextField) {
            return false
        }
        let mods = ev.modifierFlags.intersection([.command, .control, .option])
        if !mods.isEmpty && ev.keyCode != 103 {
            return false
        }
        switch ev.keyCode {
        case 49: // Space (Skip Intro/Recap when active, otherwise Play/Pause)
            if vm.skipActiveSegmentIfAvailable() { return true }
            vm.togglePlayPause()
            return true
        case 40: vm.togglePlayPause(); return true // k
        case 123, 38: vm.seekRelative(seconds: -10); return true // Left / j
        case 124, 37: vm.seekRelative(seconds: 10); return true // Right / l
        case 126: vm.setVolume(vm.volume + 0.05, showFeedback: true); return true // Up
        case 125: vm.setVolume(vm.volume - 0.05, showFeedback: true); return true // Down
        case 3, 103: vm.toggleFullscreen(); return true // f / F11
        case 46: vm.toggleMute(); return true // m
        case 8: vm.toggleSubtitles(); return true // c
        case 53: // Esc
            if vm.activePopover != nil {
                vm.closePopover()
                return true
            }
            if vm.isFullscreen || (hostWindow?.styleMask.contains(.fullScreen) == true) {
                vm.toggleFullscreen()
                return true
            }
            detachInternal(emitClosed: true)
            return true
        default:
            return false
        }
    }

    private func setTrafficLights(visible: Bool) {
        guard let win = hostWindow else { return }
        let target: CGFloat = visible ? 1.0 : 0.0
        for btnType: NSWindow.ButtonType in [.closeButton, .miniaturizeButton, .zoomButton] {
            if let btn = win.standardWindowButton(btnType) {
                NSAnimationContext.runAnimationGroup { ctx in
                    ctx.duration = 0.2
                    btn.animator().alphaValue = target
                }
            }
        }
    }

    private func fire(_ cb: AndromedaEventCallback?, json: String) {
        guard let cb else { return }
        json.withCString { ptr in cb(ptr) }
    }
}

// MARK: - macOS Occlusion, Minimize, Active & Memory Pressure Monitor

final class MacLifecycleMonitor {
    static let shared = MacLifecycleMonitor()

    private weak var observedWindow: NSWindow?
    private var observers: [NSObjectProtocol] = []
    private var memoryPressureSource: DispatchSourceMemoryPressure?
    private var callback: AndromedaEventCallback?

    func register(windowLayerPtr: UnsafeMutableRawPointer?, callback: AndromedaEventCallback?) {
        DispatchQueue.main.async {
            self.unregisterInternal()
            self.callback = callback
            var win: NSWindow?
            if let raw = windowLayerPtr {
                let layer = Unmanaged<CALayer>.fromOpaque(raw).takeRetainedValue()
                win = NSApp.windows.first { w in
                    guard let cv = w.contentView else { return false }
                    return cv.layer === layer || cv.layer?.sublayers?.contains(where: { $0 === layer }) == true
                }
            }
            if win == nil {
                win = NSApp.keyWindow ?? NSApp.mainWindow ?? NSApp.windows.first(where: { $0.isVisible })
            }
            self.observedWindow = win

            let nc = NotificationCenter.default
            var lastActive = true
            let emitActive: () -> Void = { [weak self] in
                guard let self else { return }
                let visible = self.observedWindow.map {
                    $0.occlusionState.contains(.visible) && !$0.isMiniaturized
                } ?? true
                let active = NSApp.isActive && visible
                if active != lastActive {
                    lastActive = active
                    self.fire("{\"type\":\"windowActive\",\"active\":\(active ? "true" : "false")}")
                }
            }

            if let win {
                self.observers.append(
                    nc.addObserver(forName: NSWindow.didChangeOcclusionStateNotification, object: win, queue: .main) { _ in
                        emitActive()
                    }
                )
                self.observers.append(
                    nc.addObserver(forName: NSWindow.didMiniaturizeNotification, object: win, queue: .main) { _ in
                        emitActive()
                    }
                )
                self.observers.append(
                    nc.addObserver(forName: NSWindow.didDeminiaturizeNotification, object: win, queue: .main) { _ in
                        emitActive()
                    }
                )
            }
            self.observers.append(
                nc.addObserver(forName: NSApplication.didResignActiveNotification, object: nil, queue: .main) { _ in
                    emitActive()
                }
            )
            self.observers.append(
                nc.addObserver(forName: NSApplication.didBecomeActiveNotification, object: nil, queue: .main) { _ in
                    emitActive()
                }
            )

            let pressure = DispatchSource.makeMemoryPressureSource(eventMask: [.warning, .critical], queue: .main)
            pressure.setEventHandler { [weak self] in
                CinemaRootView.clearPortraitCache()
                self?.fire("{\"type\":\"memoryPressure\"}")
            }
            pressure.resume()
            self.memoryPressureSource = pressure
        }
    }

    func unregister() {
        DispatchQueue.main.async {
            self.unregisterInternal()
        }
    }

    private func unregisterInternal() {
        for obs in observers {
            NotificationCenter.default.removeObserver(obs)
        }
        observers.removeAll()
        memoryPressureSource?.cancel()
        memoryPressureSource = nil
        observedWindow = nil
        callback = nil
    }

    private func fire(_ json: String) {
        guard let cb = callback else { return }
        json.withCString { ptr in cb(ptr) }
    }
}

// MARK: - C ABI Exports for JNI / JAWT Shim

@_cdecl("andromeda_register_lifecycle_observer")
public func andromeda_register_lifecycle_observer(
    _ windowLayerPtr: UnsafeMutableRawPointer?,
    _ callback: AndromedaEventCallback?
) {
    MacLifecycleMonitor.shared.register(windowLayerPtr: windowLayerPtr, callback: callback)
}

@_cdecl("andromeda_unregister_lifecycle_observer")
public func andromeda_unregister_lifecycle_observer() {
    MacLifecycleMonitor.shared.unregister()
}

@_cdecl("andromeda_attach_player")
public func andromeda_attach_player(
    _ windowLayerPtr: UnsafeMutableRawPointer?,
    _ configJsonPtr: UnsafePointer<CChar>?,
    _ callback: AndromedaEventCallback?
) {
    let json = configJsonPtr.map { String(cString: $0) } ?? "{}"
    EmbeddedHostController.shared.attachPlayer(windowLayerPtr: windowLayerPtr, configJson: json, callback: callback)
}

@_cdecl("andromeda_attach_trailer")
public func andromeda_attach_trailer(
    _ windowLayerPtr: UnsafeMutableRawPointer?,
    _ youtubeIdPtr: UnsafePointer<CChar>?,
    _ titlePtr: UnsafePointer<CChar>?,
    _ callback: AndromedaEventCallback?
) {
    let yt = youtubeIdPtr.map { String(cString: $0) } ?? ""
    let title = titlePtr.map { String(cString: $0) } ?? "Official Trailer"
    EmbeddedHostController.shared.attachTrailer(windowLayerPtr: windowLayerPtr, youtubeId: yt, title: title, callback: callback)
}

@_cdecl("andromeda_send_command")
public func andromeda_send_command(_ commandJsonPtr: UnsafePointer<CChar>?) {
    guard let ptr = commandJsonPtr else { return }
    EmbeddedHostController.shared.sendCommand(String(cString: ptr))
}

@_cdecl("andromeda_detach")
public func andromeda_detach() {
    EmbeddedHostController.shared.detach()
}
