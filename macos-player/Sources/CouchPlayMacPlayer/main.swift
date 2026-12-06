import Cocoa

final class PlayerDelegate: NSObject, NSApplicationDelegate, NSWindowDelegate {
    private let vm: PlayerViewModel
    private var window: NSWindow!
    private var eventMonitor: Any?

    init(vm: PlayerViewModel) {
        self.vm = vm
        super.init()
    }

    func applicationDidFinishLaunching(_ notification: Notification) {
        NSApp.setActivationPolicy(.regular)

        let screenRect = NSScreen.main?.visibleFrame ?? NSRect(x: 0, y: 0, width: 1440, height: 900)
        let w: CGFloat = min(1240, screenRect.width * 0.86)
        let h: CGFloat = min(720, screenRect.height * 0.86)
        let rect = NSRect(
            x: screenRect.origin.x + (screenRect.width - w) / 2,
            y: screenRect.origin.y + (screenRect.height - h) / 2,
            width: w,
            height: h
        )

        window = NSWindow(
            contentRect: rect,
            styleMask: [.titled, .closable, .miniaturizable, .resizable, .fullSizeContentView],
            backing: .buffered,
            defer: false
        )
        window.title = vm.subtitle.isEmpty ? vm.title : "\(vm.title) — \(vm.subtitle)"
        window.titlebarAppearsTransparent = true
        window.titleVisibility = .hidden
        window.isMovableByWindowBackground = true
        window.appearance = NSAppearance(named: .darkAqua)
        window.backgroundColor = .black
        window.collectionBehavior = [.fullScreenPrimary]
        window.delegate = self

        vm.window = window
        vm.onHudVisibilityChanged = { [weak self] visible in
            self?.setTrafficLightsVisible(visible)
        }

        let rootView = CinemaRootView(vm: vm)
        rootView.autoresizingMask = [.width, .height]
        rootView.frame = window.contentView?.bounds ?? rect
        window.contentView = rootView

        eventMonitor = NSEvent.addLocalMonitorForEvents(matching: [.mouseMoved, .keyDown]) { [weak self] ev in
            guard let self else { return ev }
            if ev.type == .mouseMoved {
                self.vm.revealHud()
                return ev
            }
            if ev.type == .keyDown {
                return self.handleKeyDown(ev) ? nil : ev
            }
            return ev
        }

        window.makeKeyAndOrderFront(nil)
        NSApp.activate(ignoringOtherApps: true)
        vm.start()
    }

    private func handleKeyDown(_ ev: NSEvent) -> Bool {
        switch ev.keyCode {
        case 49: // Space
            vm.togglePlayPause()
            return true
        case 123: // Left arrow
            vm.seekRelative(seconds: -10)
            return true
        case 124: // Right arrow
            vm.seekRelative(seconds: 10)
            return true
        case 126: // Up arrow
            vm.setVolume(vm.volume + 0.1)
            return true
        case 125: // Down arrow
            vm.setVolume(vm.volume - 0.1)
            return true
        case 3: // 'f'
            vm.toggleFullscreen()
            return true
        case 46: // 'm'
            vm.toggleMute()
            return true
        case 53: // Esc
            if vm.activePopover != nil {
                vm.closePopover()
                return true
            }
            if vm.isFullscreen {
                vm.toggleFullscreen()
                return true
            }
            window.close()
            return true
        default:
            return false
        }
    }

    private func setTrafficLightsVisible(_ visible: Bool) {
        let target: CGFloat = visible ? 1.0 : 0.0
        for btnType: NSWindow.ButtonType in [.closeButton, .miniaturizeButton, .zoomButton] {
            if let btn = window.standardWindowButton(btnType) {
                NSAnimationContext.runAnimationGroup { ctx in
                    ctx.duration = 0.2
                    btn.animator().alphaValue = target
                }
            }
        }
    }

    func windowWillEnterFullScreen(_ notification: Notification) {
        vm.isFullscreen = true
    }

    func windowDidExitFullScreen(_ notification: Notification) {
        vm.isFullscreen = false
    }

    func windowWillClose(_ notification: Notification) {
        if let monitor = eventMonitor {
            NSEvent.removeMonitor(monitor)
            eventMonitor = nil
        }
        vm.emitClosed()
        vm.cleanup()
        NSApp.terminate(nil)
    }
}

let parsedArgs = PlayerArgs.parse()
let vm = PlayerViewModel(args: parsedArgs)
let app = NSApplication.shared
let delegate = PlayerDelegate(vm: vm)
app.delegate = delegate
app.run()
