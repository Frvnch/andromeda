import AVFoundation
import AVKit
import Cocoa

// MARK: - 3D Wireframe Cube Loader (Uiverse bociKond/wise-bat-13 — Video Viewers Only)

final class WiseBatCubeNSView: NSView {
    private var timer: Timer?
    private var startTime: CFTimeInterval = CACurrentMediaTime()
    private var animating = false

    override init(frame frameRect: NSRect) {
        super.init(frame: frameRect)
        wantsLayer = true
        layer?.backgroundColor = NSColor.clear.cgColor
    }

    required init?(coder: NSCoder) { fatalError() }

    deinit {
        stopAnimating()
    }

    override func viewWillMove(toSuperview newSuperview: NSView?) {
        super.viewWillMove(toSuperview: newSuperview)
        if newSuperview == nil { stopAnimating() }
    }

    func startAnimating() {
        guard !animating else { return }
        animating = true
        startTime = CACurrentMediaTime()
        timer = Timer.scheduledTimer(withTimeInterval: 1.0 / 60.0, repeats: true) { [weak self] _ in
            self?.needsDisplay = true
        }
        if let t = timer {
            RunLoop.main.add(t, forMode: .common)
        }
    }

    func stopAnimating() {
        animating = false
        timer?.invalidate()
        timer = nil
    }

    override func draw(_ dirtyRect: NSRect) {
        guard let ctx = NSGraphicsContext.current?.cgContext else { return }
        ctx.clear(bounds)
        ctx.setShouldAntialias(true)

        let side = min(bounds.width, bounds.height)
        let half = Double(side) * 0.27
        let cx = Double(bounds.midX)
        let cy = Double(bounds.midY)
        let cameraDist = half * 5.2

        let elapsed = CACurrentMediaTime() - startTime
        let phase = (elapsed.truncatingRemainder(dividingBy: 1.6)) / 1.6

        let rotZ = 45.0 * Double.pi / 180.0
        let rotXDeg: Double
        let rotYDeg: Double
        if phase < 0.5 {
            let t = phase * 2.0
            let ease = t * t * (3.0 - 2.0 * t)
            rotXDeg = -25.0 - 360.0 * ease
            rotYDeg = 25.0
        } else {
            let t = (phase - 0.5) * 2.0
            let ease = t * t * (3.0 - 2.0 * t)
            rotXDeg = -385.0
            rotYDeg = 25.0 + 360.0 * ease
        }
        let rotX = rotXDeg * Double.pi / 180.0
        let rotY = rotYDeg * Double.pi / 180.0

        let rawVerts: [(Double, Double, Double)] = [
            (-half, -half, -half),
            (half, -half, -half),
            (half, half, -half),
            (-half, half, -half),
            (-half, -half, half),
            (half, -half, half),
            (half, half, half),
            (-half, half, half),
        ]

        let sinX = sin(rotX), cosX = cos(rotX)
        let sinY = sin(rotY), cosY = cos(rotY)
        let sinZ = sin(rotZ), cosZ = cos(rotZ)

        let transformed: [(Double, Double, Double)] = rawVerts.map { (vx, vy, vz) in
            let x1 = vx * cosY + vz * sinY
            let z1 = -vx * sinY + vz * cosY
            let y2 = vy * cosX - z1 * sinX
            let z2 = vy * sinX + z1 * cosX
            let x3 = x1 * cosZ - y2 * sinZ
            let y3 = x1 * sinZ + y2 * cosZ
            return (x3, y3, z2)
        }

        let faces: [[Int]] = [
            [0, 1, 2, 3],
            [4, 5, 6, 7],
            [0, 1, 5, 4],
            [2, 3, 7, 6],
            [1, 2, 6, 5],
            [0, 3, 7, 4],
        ]

        let sortedFaces = faces.sorted { a, b in
            let za = (transformed[a[0]].2 + transformed[a[1]].2 + transformed[a[2]].2 + transformed[a[3]].2) * 0.25
            let zb = (transformed[b[0]].2 + transformed[b[1]].2 + transformed[b[2]].2 + transformed[b[3]].2) * 0.25
            return za < zb
        }

        let strokeWidth = max(1.6, min(3.0, side * 0.052))
        ctx.setLineWidth(strokeWidth)
        ctx.setLineJoin(.round)

        for face in sortedFaces {
            let avgZ = (transformed[face[0]].2 + transformed[face[1]].2 + transformed[face[2]].2 + transformed[face[3]].2) * 0.25
            let depthAlpha = max(0.32, min(1.0, (avgZ + half) / (2.0 * half)))
            let path = CGMutablePath()
            for (idx, vi) in face.enumerated() {
                let p = transformed[vi]
                let scale = cameraDist / (cameraDist - p.2)
                let sx = cx + p.0 * scale
                let sy = cy - p.1 * scale
                if idx == 0 {
                    path.move(to: CGPoint(x: sx, y: sy))
                } else {
                    path.addLine(to: CGPoint(x: sx, y: sy))
                }
            }
            path.closeSubpath()

            ctx.addPath(path)
            ctx.setFillColor(NSColor(calibratedRed: 0.96, green: 0.96, blue: 0.97, alpha: 0.11).cgColor)
            ctx.fillPath()

            ctx.addPath(path)
            ctx.setStrokeColor(NSColor(calibratedRed: 0.96, green: 0.96, blue: 0.97, alpha: CGFloat(0.45 + 0.55 * depthAlpha)).cgColor)
            ctx.strokePath()
        }
    }
}

// MARK: - Video.js Style Interactive Precision Scrub Rail with Hover Time Tooltip

final class ScrubTrackView: NSView {
    var progress: Double = 0 { didSet { needsDisplay = true } }
    var durationSec: Double = 0
    var onSeekFraction: ((Double) -> Void)?
    var onDragStateChanged: ((Bool) -> Void)?
    var onHoverFractionChanged: ((Double?, CGFloat) -> Void)?

    private var hovered = false
    private var dragging = false
    private var hoverFraction: Double? = nil
    private var trackingAreaRef: NSTrackingArea?

    override init(frame frameRect: NSRect) {
        super.init(frame: frameRect)
        wantsLayer = true
    }

    required init?(coder: NSCoder) { fatalError() }

    override func updateTrackingAreas() {
        super.updateTrackingAreas()
        if let old = trackingAreaRef { removeTrackingArea(old) }
        let area = NSTrackingArea(
            rect: bounds,
            options: [.mouseEnteredAndExited, .mouseMoved, .activeInKeyWindow, .inVisibleRect],
            owner: self,
            userInfo: nil
        )
        addTrackingArea(area)
        trackingAreaRef = area
    }

    override func mouseEntered(with event: NSEvent) {
        hovered = true
        updateHover(with: event)
        needsDisplay = true
    }

    override func mouseMoved(with event: NSEvent) {
        updateHover(with: event)
        needsDisplay = true
    }

    override func mouseExited(with event: NSEvent) {
        hovered = false
        hoverFraction = nil
        onHoverFractionChanged?(nil, 0)
        needsDisplay = true
    }

    override func mouseDown(with event: NSEvent) {
        dragging = true
        onDragStateChanged?(true)
        let frac = fraction(for: event)
        progress = frac
        updateHover(with: event)
        needsDisplay = true
    }

    override func mouseDragged(with event: NSEvent) {
        let frac = fraction(for: event)
        progress = frac
        updateHover(with: event)
        needsDisplay = true
    }

    override func mouseUp(with event: NSEvent) {
        let frac = fraction(for: event)
        progress = frac
        dragging = false
        onDragStateChanged?(false)
        onSeekFraction?(frac)
        if !hovered {
            hoverFraction = nil
            onHoverFractionChanged?(nil, 0)
        }
        needsDisplay = true
    }

    private func updateHover(with event: NSEvent) {
        let pt = convert(event.locationInWindow, from: nil)
        let frac = max(0, min(1, Double(pt.x / max(1, bounds.width))))
        hoverFraction = frac
        onHoverFractionChanged?(frac, pt.x)
    }

    private func fraction(for event: NSEvent) -> Double {
        let pt = convert(event.locationInWindow, from: nil)
        return max(0, min(1, Double(pt.x / max(1, bounds.width))))
    }

    override func draw(_ dirtyRect: NSRect) {
        let h: CGFloat = (hovered || dragging) ? 6.5 : 4.0
        let y = (bounds.height - h) * 0.5
        let trackRect = NSRect(x: 0, y: y, width: bounds.width, height: h)
        let trackPath = NSBezierPath(roundedRect: trackRect, xRadius: h * 0.5, yRadius: h * 0.5)
        NSColor.white.withAlphaComponent(0.22).setFill()
        trackPath.fill()

        // Hover preview ghost fill (Video.js style)
        if let hf = hoverFraction {
            let hw = max(0, bounds.width * CGFloat(hf))
            let hoverRect = NSRect(x: 0, y: y, width: hw, height: h)
            NSColor.white.withAlphaComponent(0.32).setFill()
            NSBezierPath(roundedRect: hoverRect, xRadius: h * 0.5, yRadius: h * 0.5).fill()
        }

        let fillW = max(0, bounds.width * CGFloat(max(0, min(1, progress))))
        if fillW > 0 {
            let fillRect = NSRect(x: 0, y: y, width: fillW, height: h)
            NSColor.white.setFill()
            NSBezierPath(roundedRect: fillRect, xRadius: h * 0.5, yRadius: h * 0.5).fill()
        }

        if hovered || dragging {
            let knobSize: CGFloat = 13.0
            let knobX = max(0, min(bounds.width - knobSize, fillW - knobSize * 0.5))
            let knobY = (bounds.height - knobSize) * 0.5
            NSColor.white.setFill()
            NSBezierPath(ovalIn: NSRect(x: knobX, y: knobY, width: knobSize, height: knobSize)).fill()
        }
    }
}

// MARK: - Helper Factory Views

final class FlippedView: NSView {
    override var isFlipped: Bool { true }
}

final class PlayerVideoHostView: NSView {
    private(set) var mpvLayer: MpvOpenGLLayer?
    private(set) var playerLayer: AVPlayerLayer?

    init(useMpv: Bool) {
        if useMpv {
            let gl = MpvOpenGLLayer()
            self.mpvLayer = gl
            self.playerLayer = nil
            super.init(frame: .zero)
            // Layer-hosting NSView is required so AppKit invokes CAOpenGLLayer's CGL lifecycle
            self.layer = gl
            self.wantsLayer = true
            self.layerContentsRedrawPolicy = .duringViewResize
        } else {
            let av = AVPlayerLayer()
            av.videoGravity = .resizeAspect
            av.backgroundColor = NSColor.black.cgColor
            av.autoresizingMask = [.layerWidthSizable, .layerHeightSizable]
            self.mpvLayer = nil
            self.playerLayer = av
            super.init(frame: .zero)
            self.wantsLayer = true
            self.layer?.backgroundColor = NSColor.black.cgColor
            self.layer?.addSublayer(av)
        }
    }

    required init?(coder: NSCoder) { fatalError() }

    /// Belt-and-suspenders: if libmpv ever fails to initialize at runtime, swap cleanly to AVPlayerLayer
    func activateAvPlayerFallback() -> AVPlayerLayer {
        if let existing = playerLayer { return existing }
        mpvLayer?.teardownRenderContext()
        mpvLayer = nil
        let av = AVPlayerLayer()
        av.videoGravity = .resizeAspect
        av.backgroundColor = NSColor.black.cgColor
        av.autoresizingMask = [.layerWidthSizable, .layerHeightSizable]
        let hostLayer = CALayer()
        hostLayer.backgroundColor = NSColor.black.cgColor
        hostLayer.addSublayer(av)
        self.layer = hostLayer
        self.wantsLayer = true
        self.playerLayer = av
        syncLayer()
        return av
    }

    override func layout() {
        super.layout()
        syncLayer()
    }

    override func viewDidMoveToWindow() {
        super.viewDidMoveToWindow()
        syncLayer()
    }

    override func viewDidChangeBackingProperties() {
        super.viewDidChangeBackingProperties()
        syncLayer()
    }

    private func syncLayer() {
        let scale = window?.backingScaleFactor ?? NSScreen.main?.backingScaleFactor ?? 2.0
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        if let gl = mpvLayer {
            gl.contentsScale = scale
            gl.frame = bounds
            gl.setNeedsDisplay()
        }
        if let av = playerLayer {
            av.frame = bounds
            av.contentsScale = scale
        }
        CATransaction.commit()
    }
}

final class HoverIconButton: NSButton {
    private var trackingRef: NSTrackingArea?
    private var isHovered = false
    var hoverCornerRadius: CGFloat = 13

    override init(frame frameRect: NSRect) {
        super.init(frame: frameRect)
        wantsLayer = true
        layer?.cornerRadius = hoverCornerRadius
    }

    required init?(coder: NSCoder) { fatalError() }

    override func acceptsFirstMouse(for event: NSEvent?) -> Bool { true }

    override func updateTrackingAreas() {
        super.updateTrackingAreas()
        if let old = trackingRef { removeTrackingArea(old) }
        let area = NSTrackingArea(
            rect: bounds,
            options: [.mouseEnteredAndExited, .activeAlways, .inVisibleRect],
            owner: self,
            userInfo: nil
        )
        addTrackingArea(area)
        trackingRef = area
    }

    override func mouseEntered(with event: NSEvent) {
        isHovered = true
        layer?.cornerRadius = hoverCornerRadius
        layer?.backgroundColor = NSColor.white.withAlphaComponent(0.15).cgColor
    }

    override func mouseExited(with event: NSEvent) {
        isHovered = false
        layer?.backgroundColor = NSColor.clear.cgColor
    }
}

final class PopoverOptionButton: NSButton {
    private var trackingRef: NSTrackingArea?
    var isOptionSelected: Bool = false {
        didSet { updateBackground(hovered: false) }
    }

    override init(frame frameRect: NSRect) {
        super.init(frame: frameRect)
        isBordered = false
        wantsLayer = true
        layer?.cornerRadius = 10
        alignment = .left
        lineBreakMode = .byTruncatingTail
    }

    required init?(coder: NSCoder) { fatalError() }

    override func acceptsFirstMouse(for event: NSEvent?) -> Bool { true }

    override func updateTrackingAreas() {
        super.updateTrackingAreas()
        if let old = trackingRef { removeTrackingArea(old) }
        let area = NSTrackingArea(
            rect: bounds,
            options: [.mouseEnteredAndExited, .activeAlways, .inVisibleRect],
            owner: self,
            userInfo: nil
        )
        addTrackingArea(area)
        trackingRef = area
    }

    override func mouseEntered(with event: NSEvent) {
        updateBackground(hovered: true)
    }

    override func mouseExited(with event: NSEvent) {
        updateBackground(hovered: false)
    }

    private func updateBackground(hovered: Bool) {
        if hovered {
            layer?.backgroundColor = NSColor.white.withAlphaComponent(isOptionSelected ? 0.28 : 0.14).cgColor
        } else {
            layer?.backgroundColor = (isOptionSelected ? NSColor.white.withAlphaComponent(0.20) : NSColor.clear).cgColor
        }
    }
}

func makeGlassPanel(cornerRadius: CGFloat) -> NSVisualEffectView {
    let v = NSVisualEffectView()
    v.material = .hudWindow
    v.blendingMode = .withinWindow
    v.state = .active
    v.appearance = NSAppearance(named: .darkAqua)
    v.wantsLayer = true
    v.layer?.cornerRadius = cornerRadius
    v.layer?.cornerCurve = .continuous
    v.layer?.masksToBounds = true
    v.layer?.borderWidth = 0.75
    v.layer?.borderColor = NSColor.white.withAlphaComponent(0.20).cgColor
    return v
}

final class ScrubTooltipBubbleView: NSView {
    let label = NSTextField(labelWithString: "0:00")

    override init(frame frameRect: NSRect) {
        super.init(frame: frameRect)
        wantsLayer = true
        layer?.backgroundColor = NSColor.clear.cgColor
        label.font = NSFont.monospacedDigitSystemFont(ofSize: 12.0, weight: .bold)
        label.textColor = .white
        label.alignment = .center
        label.translatesAutoresizingMaskIntoConstraints = false
        addSubview(label)
        NSLayoutConstraint.activate([
            label.leadingAnchor.constraint(equalTo: leadingAnchor, constant: 10),
            label.trailingAnchor.constraint(equalTo: trailingAnchor, constant: -10),
            label.topAnchor.constraint(equalTo: topAnchor, constant: 4),
            label.bottomAnchor.constraint(equalTo: bottomAnchor, constant: -10),
        ])
    }

    required init?(coder: NSCoder) { fatalError() }

    override func draw(_ dirtyRect: NSRect) {
        let caretH: CGFloat = 6.0
        let caretHalfW: CGFloat = 5.5
        let bubbleRect = NSRect(x: 0.75, y: caretH + 0.75, width: max(1, bounds.width - 1.5), height: max(1, bounds.height - caretH - 1.5))
        let bubblePath = NSBezierPath(roundedRect: bubbleRect, xRadius: 10, yRadius: 10)
        NSColor(calibratedRed: 0.043, green: 0.051, blue: 0.078, alpha: 0.96).setFill()
        bubblePath.fill()
        NSColor.white.setStroke()
        bubblePath.lineWidth = 1.5
        bubblePath.stroke()

        // Downward pointer caret matching Chromecast scrub preview bubble
        let cx = bounds.midX
        let caretPath = NSBezierPath()
        caretPath.move(to: NSPoint(x: cx - caretHalfW, y: caretH + 1.0))
        caretPath.line(to: NSPoint(x: cx + caretHalfW, y: caretH + 1.0))
        caretPath.line(to: NSPoint(x: cx, y: 0.5))
        caretPath.close()
        NSColor.white.setFill()
        caretPath.fill()
    }
}

internal func makeAndromedaBackArrowImage(pointSize: CGFloat = 17) -> NSImage {
    let img = NSImage(size: NSSize(width: pointSize, height: pointSize), flipped: false) { rect in
        let sx = rect.width / 24.0
        let sy = rect.height / 24.0
        let scale = min(sx, sy)

        let shaft = NSBezierPath()
        shaft.move(to: NSPoint(x: 20.0 * sx, y: 12.0 * sy))
        shaft.line(to: NSPoint(x: 4.0 * sx, y: 12.0 * sy))
        shaft.lineWidth = 2.5 * scale
        shaft.lineCapStyle = .round
        shaft.lineJoinStyle = .round

        let head = NSBezierPath()
        head.move(to: NSPoint(x: 11.0 * sx, y: (24.0 - 5.0) * sy))
        head.line(to: NSPoint(x: 4.0 * sx, y: 12.0 * sy))
        head.line(to: NSPoint(x: 11.0 * sx, y: (24.0 - 19.0) * sy))
        head.lineWidth = 2.5 * scale
        head.lineCapStyle = .round
        head.lineJoinStyle = .round

        NSColor.black.setStroke()
        shaft.stroke()
        head.stroke()
        return true
    }
    img.isTemplate = true
    img.accessibilityDescription = "Back"
    return img
}

private func makeCenteredButtonTitle(
    _ text: String,
    color: NSColor,
    font: NSFont
) -> NSAttributedString {
    let para = NSMutableParagraphStyle()
    para.alignment = .center
    para.lineBreakMode = .byClipping
    return NSAttributedString(
        string: text,
        attributes: [
            .foregroundColor: color,
            .font: font,
            .paragraphStyle: para,
        ]
    )
}

private func makeSymbolButton(
    symbol: String,
    pointSize: CGFloat = 14,
    weight: NSFont.Weight = .semibold,
    target: AnyObject?,
    action: Selector,
    toolTip: String? = nil
) -> HoverIconButton {
    let btn = HoverIconButton(frame: .zero)
    btn.isBordered = false
    btn.title = ""
    btn.target = target
    btn.action = action
    btn.toolTip = toolTip
    if let img = NSImage(systemSymbolName: symbol, accessibilityDescription: toolTip ?? symbol)?
        .withSymbolConfiguration(NSImage.SymbolConfiguration(pointSize: pointSize, weight: weight)) {
        btn.image = img
    }
    btn.contentTintColor = .white.withAlphaComponent(0.90)
    btn.translatesAutoresizingMaskIntoConstraints = false
    return btn
}

// MARK: - In-Window Video.js Inspired Liquid Glass Cinema Player View

final class CinemaRootView: NSView {
    private let vm: PlayerViewModel

    private let videoHost: PlayerVideoHostView

    // Top Header Gradient + Back Button + Title
    private let topGradientView = NSView()
    private let topGradLayer = CAGradientLayer()
    private let backButtonPill = makeGlassPanel(cornerRadius: 17)
    private let titleLabel = NSTextField(labelWithString: "")
    private let subtitleLabel = NSTextField(labelWithString: "")

    // Video.js Centered Big Play Button (shown when paused)
    private let bigPlayPill = makeGlassPanel(cornerRadius: 36)
    private let bigPlayBtn = NSButton()

    // Styled Subtitle Overlay
    private let subContainer = NSView()
    private let subTextLabel = NSTextField(wrappingLabelWithString: "")
    private var subBottomConstraint: NSLayoutConstraint!

    // Video.js Style Full-Width Bottom Liquid Glass Control Bar
    private let oscContainer = makeGlassPanel(cornerRadius: 18)
    private let scrubTrack = ScrubTrackView()
    private let timeTooltip = ScrubTooltipBubbleView()
    private var timeTooltipCenterX: NSLayoutConstraint!
    private var isDraggingScrub = false

    private let playPauseBtn = NSButton()
    private var back10Btn: HoverIconButton?
    private var fwd10Btn: HoverIconButton?
    private let muteBtn = HoverIconButton()
    private let volumeSlider = NSSlider(value: 1.0, minValue: 0.0, maxValue: 1.0, target: nil, action: nil)
    private let timeDisplayLabel = NSTextField(labelWithString: "0:00 / 0:00")
    private let livePillBtn = NSButton()
    private let ccBtn = HoverIconButton()
    private let audioBtn = HoverIconButton()
    private let qualityBtn = HoverIconButton()
    private let streamsBtn = HoverIconButton()
    private let episodesBtn = HoverIconButton()
    private let watchPartyBtn = HoverIconButton()
    private let routePicker = AVRoutePickerView()
    private let pipBtn = HoverIconButton()
    private let fsBtn = HoverIconButton()

    // Watch Party Top-Right Pill & Standalone Buffering Notice
    private let wpHudPill = makeGlassPanel(cornerRadius: 17)
    private let wpStatusDot = NSView()
    private let wpRoomBtn = NSButton()
    private let wpCopyBtn = NSButton()
    private let wpLeaveBtn = NSButton()
    private let wpBufferPill = makeGlassPanel(cornerRadius: 14)
    private let wpBufferLabel = NSTextField(labelWithString: "")
    private var wpCopyResetWork: DispatchWorkItem?

    // In-window Popover
    private let popoverCard = makeGlassPanel(cornerRadius: 18)
    private let popoverTitleLabel = NSTextField(labelWithString: "")
    private var subSizeHeaderLabel: NSTextField?
    private let popoverScroll = NSScrollView()
    private let popoverDocView = FlippedView()
    private let popoverStack = NSStackView()
    private var popoverScrollHeightConstraint: NSLayoutConstraint!

    // Status Note, 3D Cube Buffering Loader, Error, Toast
    private let statusPill = makeGlassPanel(cornerRadius: 14)
    private let statusPillLabel = NSTextField(labelWithString: "")
    private let cubeLoader = WiseBatCubeNSView()
    private let toastPill = makeGlassPanel(cornerRadius: 16)
    private let toastIcon = NSImageView()
    private let toastText = NSTextField(labelWithString: "")
    private let errorCard = makeGlassPanel(cornerRadius: 20)
    private let errorText = NSTextField(wrappingLabelWithString: "")
    private let errorAutoTestBtn = NSButton()
    private let errorSwitchServerBtn = NSButton()

    // In-Window Simkl & Auto-Play Glass Overlays
    private let simklCard = makeGlassPanel(cornerRadius: 24)
    private let simklTitleLabel = NSTextField(labelWithString: "")
    private let simklSubLabel = NSTextField(labelWithString: "")
    private let simklActionBadge = NSTextField(labelWithString: "Mark Watched")

    private var amberAccent: NSColor {
        let hex = vm.config.accentColorHex.trimmingCharacters(in: CharacterSet(charactersIn: "# "))
        if hex.count == 6, let rgb = UInt64(hex, radix: 16) {
            let r = CGFloat((rgb >> 16) & 0xFF) / 255.0
            let g = CGFloat((rgb >> 8) & 0xFF) / 255.0
            let b = CGFloat(rgb & 0xFF) / 255.0
            return NSColor(calibratedRed: r, green: g, blue: b, alpha: 1.0)
        }
        return NSColor(calibratedRed: 0.96, green: 0.62, blue: 0.04, alpha: 1.0)
    }
    private let autoPlayCard = makeGlassPanel(cornerRadius: 18)
    private let autoPlayHeader = NSTextField(labelWithString: "")
    private let autoPlayThumbView = NSImageView()
    private let autoPlayEpLabel = NSTextField(labelWithString: "")
    private let autoPlayEpTitle = NSTextField(wrappingLabelWithString: "")
    private var loadedAutoPlayThumbUrl: String = ""
    private let autoPlayProgressBg = NSView()
    private let autoPlayProgressFill = NSView()
    private var autoPlayProgressWidth: NSLayoutConstraint!
    private var autoPlayBottomConstraint: NSLayoutConstraint!

    private let skipSegmentPanel = makeGlassPanel(cornerRadius: 20)
    private let skipSegmentIcon = NSImageView()
    private let skipSegmentLabel = NSTextField(labelWithString: "")

    private let castStripBanner = makeGlassPanel(cornerRadius: 16)
    private let castStripHeader = NSTextField(labelWithString: "")
    private let castStripRow = NSStackView()
    private var renderedCastSignature: String = ""
    private var imageTasks: [URLSessionDataTask] = []
    private static let castPortraitCache: NSCache<NSString, NSImage> = {
        let cache = NSCache<NSString, NSImage>()
        cache.countLimit = 48
        cache.totalCostLimit = 12 * 1024 * 1024
        return cache
    }()

    static func clearPortraitCache() {
        castPortraitCache.removeAllObjects()
    }

    private var popoverClickHandlers: [() -> Void] = []

    init(vm: PlayerViewModel) {
        self.vm = vm
        self.videoHost = PlayerVideoHostView(useMpv: vm.isMpvActive)
        super.init(frame: .zero)
        wantsLayer = true
        layer?.backgroundColor = NSColor.black.cgColor
        setupViews()
        bindViewModel()
    }

    required init?(coder: NSCoder) { fatalError() }

    deinit {
        cleanup()
    }

    func cleanup() {
        cubeLoader.stopAnimating()
        for task in imageTasks {
            task.cancel()
        }
        imageTasks.removeAll()
        popoverClickHandlers.removeAll()
        videoHost.mpvLayer?.teardownRenderContext()
        videoHost.playerLayer?.player = nil
        autoPlayThumbView.image = nil
        loadedAutoPlayThumbUrl = ""
        CinemaRootView.castPortraitCache.removeAllObjects()
    }

    private func applyFrameCornerMask() {
        let radius: CGFloat = vm.isFullscreen ? 0 : 12
        layer?.cornerRadius = radius
        layer?.cornerCurve = .continuous
        layer?.masksToBounds = true
        videoHost.layer?.cornerRadius = radius
        videoHost.layer?.cornerCurve = .continuous
        videoHost.layer?.masksToBounds = true
        videoHost.mpvLayer?.cornerRadius = radius
        videoHost.mpvLayer?.cornerCurve = .continuous
        videoHost.mpvLayer?.masksToBounds = true
        videoHost.playerLayer?.cornerRadius = radius
        videoHost.playerLayer?.cornerCurve = .continuous
        videoHost.playerLayer?.masksToBounds = true
        topGradientView.layer?.cornerRadius = radius
        topGradientView.layer?.cornerCurve = .continuous
        topGradientView.layer?.masksToBounds = true
        topGradientView.layer?.maskedCorners = [.layerMinXMaxYCorner, .layerMaxXMaxYCorner]
        oscContainer.layer?.cornerRadius = 18
        oscContainer.layer?.cornerCurve = .continuous
        oscContainer.layer?.masksToBounds = true
    }

    private func setupViews() {
        // 1. Video Layer Host (native libmpv CAOpenGLLayer with VideoToolbox HW decode, or AVPlayerLayer fallback)
        videoHost.translatesAutoresizingMaskIntoConstraints = false
        videoHost.layer?.zPosition = 0
        addSubview(videoHost)
        applyFrameCornerMask()
        NSLayoutConstraint.activate([
            videoHost.leadingAnchor.constraint(equalTo: leadingAnchor),
            videoHost.trailingAnchor.constraint(equalTo: trailingAnchor),
            videoHost.topAnchor.constraint(equalTo: topAnchor),
            videoHost.bottomAnchor.constraint(equalTo: bottomAnchor),
        ])
        if let glLayer = videoHost.mpvLayer {
            vm.attachMpvLayer(glLayer)
        } else if let avLayer = videoHost.playerLayer {
            vm.attachPlayerLayer(avLayer)
        }

        // 2. Top Gradient Title Overlay + In-Window Back Button (clears macOS traffic lights)
        topGradientView.wantsLayer = true
        topGradLayer.colors = [
            NSColor.black.withAlphaComponent(0.68).cgColor,
            NSColor.clear.cgColor,
        ]
        topGradLayer.startPoint = CGPoint(x: 0.5, y: 1.0)
        topGradLayer.endPoint = CGPoint(x: 0.5, y: 0.0)
        topGradientView.layer?.addSublayer(topGradLayer)
        topGradientView.translatesAutoresizingMaskIntoConstraints = false
        addSubview(topGradientView)

        backButtonPill.translatesAutoresizingMaskIntoConstraints = false
        let backBtn = HoverIconButton(frame: .zero)
        backBtn.isBordered = false
        backBtn.title = ""
        backBtn.target = self
        backBtn.action = #selector(onBackClicked)
        backBtn.image = makeAndromedaBackArrowImage(pointSize: 17)
        backBtn.contentTintColor = .white.withAlphaComponent(0.92)
        backBtn.translatesAutoresizingMaskIntoConstraints = false
        backButtonPill.addSubview(backBtn)
        NSLayoutConstraint.activate([
            backButtonPill.widthAnchor.constraint(equalToConstant: 34),
            backButtonPill.heightAnchor.constraint(equalToConstant: 34),
            backBtn.centerXAnchor.constraint(equalTo: backButtonPill.centerXAnchor),
            backBtn.centerYAnchor.constraint(equalTo: backButtonPill.centerYAnchor),
        ])
        topGradientView.addSubview(backButtonPill)

        titleLabel.font = NSFont.systemFont(ofSize: 16.5, weight: .semibold)
        titleLabel.textColor = .white
        titleLabel.lineBreakMode = .byTruncatingTail
        titleLabel.translatesAutoresizingMaskIntoConstraints = false

        subtitleLabel.font = NSFont.systemFont(ofSize: 12, weight: .medium)
        subtitleLabel.textColor = NSColor.white.withAlphaComponent(0.68)
        subtitleLabel.lineBreakMode = .byTruncatingTail
        subtitleLabel.translatesAutoresizingMaskIntoConstraints = false

        topGradientView.addSubview(titleLabel)
        topGradientView.addSubview(subtitleLabel)
        NSLayoutConstraint.activate([
            topGradientView.leadingAnchor.constraint(equalTo: leadingAnchor),
            topGradientView.trailingAnchor.constraint(equalTo: trailingAnchor),
            topGradientView.topAnchor.constraint(equalTo: topAnchor),
            topGradientView.heightAnchor.constraint(equalToConstant: 88),

            backButtonPill.leadingAnchor.constraint(equalTo: topGradientView.leadingAnchor, constant: 82),
            backButtonPill.topAnchor.constraint(equalTo: topGradientView.topAnchor, constant: 14),

            titleLabel.leadingAnchor.constraint(equalTo: backButtonPill.trailingAnchor, constant: 12),
            titleLabel.topAnchor.constraint(equalTo: topGradientView.topAnchor, constant: 13),
            titleLabel.trailingAnchor.constraint(lessThanOrEqualTo: topGradientView.trailingAnchor, constant: -360),

            subtitleLabel.leadingAnchor.constraint(equalTo: titleLabel.leadingAnchor),
            subtitleLabel.topAnchor.constraint(equalTo: titleLabel.bottomAnchor, constant: 1),
            subtitleLabel.trailingAnchor.constraint(lessThanOrEqualTo: topGradientView.trailingAnchor, constant: -360),
        ])

        // Watch Party Room Code Pill inside topGradientView (top-right)
        let isFrWp = vm.config.isFrench
        wpHudPill.isHidden = true
        wpHudPill.translatesAutoresizingMaskIntoConstraints = false
        wpHudPill.layer?.zPosition = 1700
        wpStatusDot.wantsLayer = true
        wpStatusDot.layer?.cornerRadius = 4
        wpStatusDot.layer?.backgroundColor = NSColor.systemGreen.cgColor
        wpStatusDot.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            wpStatusDot.widthAnchor.constraint(equalToConstant: 8),
            wpStatusDot.heightAnchor.constraint(equalToConstant: 8),
        ])
        wpRoomBtn.isBordered = false
        wpRoomBtn.target = self
        wpRoomBtn.action = #selector(onToggleWatchParty)
        wpRoomBtn.toolTip = isFrWp ? "Soirée cinéma" : "Watch Party"

        wpCopyBtn.isBordered = false
        wpCopyBtn.alignment = .center
        wpCopyBtn.wantsLayer = true
        wpCopyBtn.layer?.cornerRadius = 11
        wpCopyBtn.layer?.backgroundColor = NSColor.white.withAlphaComponent(0.14).cgColor
        wpCopyBtn.target = self
        wpCopyBtn.action = #selector(onCopyWatchPartyCode)
        wpCopyBtn.heightAnchor.constraint(equalToConstant: 22).isActive = true

        wpLeaveBtn.isBordered = false
        wpLeaveBtn.alignment = .center
        wpLeaveBtn.wantsLayer = true
        wpLeaveBtn.layer?.cornerRadius = 11
        wpLeaveBtn.layer?.backgroundColor = NSColor.systemRed.withAlphaComponent(0.24).cgColor
        wpLeaveBtn.target = self
        wpLeaveBtn.action = #selector(onWatchPartyEndOrLeave)
        wpLeaveBtn.heightAnchor.constraint(equalToConstant: 22).isActive = true

        let wpRow = NSStackView(views: [wpStatusDot, wpRoomBtn, wpCopyBtn, wpLeaveBtn])
        wpRow.orientation = .horizontal
        wpRow.alignment = .centerY
        wpRow.spacing = 8
        wpRow.translatesAutoresizingMaskIntoConstraints = false
        wpHudPill.addSubview(wpRow)
        topGradientView.addSubview(wpHudPill)
        NSLayoutConstraint.activate([
            wpHudPill.trailingAnchor.constraint(equalTo: topGradientView.trailingAnchor, constant: -22),
            wpHudPill.topAnchor.constraint(equalTo: topGradientView.topAnchor, constant: 14),
            wpHudPill.heightAnchor.constraint(equalToConstant: 34),
            wpRow.leadingAnchor.constraint(equalTo: wpHudPill.leadingAnchor, constant: 12),
            wpRow.trailingAnchor.constraint(equalTo: wpHudPill.trailingAnchor, constant: -10),
            wpRow.centerYAnchor.constraint(equalTo: wpHudPill.centerYAnchor),
        ])

        // Standalone buffering pill (shown even when HUD is auto-hidden)
        wpBufferPill.isHidden = true
        wpBufferPill.translatesAutoresizingMaskIntoConstraints = false
        wpBufferPill.layer?.zPosition = 1750
        wpBufferLabel.font = NSFont.systemFont(ofSize: 12, weight: .medium)
        wpBufferLabel.textColor = .white
        wpBufferLabel.translatesAutoresizingMaskIntoConstraints = false
        wpBufferPill.addSubview(wpBufferLabel)
        addSubview(wpBufferPill)
        NSLayoutConstraint.activate([
            wpBufferPill.trailingAnchor.constraint(equalTo: trailingAnchor, constant: -22),
            wpBufferPill.topAnchor.constraint(equalTo: topAnchor, constant: 56),
            wpBufferLabel.leadingAnchor.constraint(equalTo: wpBufferPill.leadingAnchor, constant: 12),
            wpBufferLabel.trailingAnchor.constraint(equalTo: wpBufferPill.trailingAnchor, constant: -12),
            wpBufferLabel.topAnchor.constraint(equalTo: wpBufferPill.topAnchor, constant: 5),
            wpBufferLabel.bottomAnchor.constraint(equalTo: wpBufferPill.bottomAnchor, constant: -5),
        ])

        // 3. Video.js Iconic Centered Big Play Button (visible when paused)
        bigPlayPill.isHidden = true
        bigPlayPill.translatesAutoresizingMaskIntoConstraints = false
        bigPlayBtn.isBordered = false
        bigPlayBtn.title = ""
        bigPlayBtn.target = self
        bigPlayBtn.action = #selector(onPlayPause)
        if let img = NSImage(systemSymbolName: "play.fill", accessibilityDescription: "Play")?
            .withSymbolConfiguration(NSImage.SymbolConfiguration(pointSize: 28, weight: .bold)) {
            bigPlayBtn.image = img
        }
        bigPlayBtn.contentTintColor = .white
        bigPlayBtn.translatesAutoresizingMaskIntoConstraints = false
        bigPlayPill.addSubview(bigPlayBtn)
        addSubview(bigPlayPill)
        NSLayoutConstraint.activate([
            bigPlayPill.centerXAnchor.constraint(equalTo: centerXAnchor),
            bigPlayPill.centerYAnchor.constraint(equalTo: centerYAnchor),
            bigPlayPill.widthAnchor.constraint(equalToConstant: 72),
            bigPlayPill.heightAnchor.constraint(equalToConstant: 72),
            bigPlayBtn.centerXAnchor.constraint(equalTo: bigPlayPill.centerXAnchor, constant: 2),
            bigPlayBtn.centerYAnchor.constraint(equalTo: bigPlayPill.centerYAnchor),
        ])

        // 4. Styled External Subtitle Overlay
        subContainer.wantsLayer = true
        subContainer.layer?.cornerRadius = 8
        subContainer.isHidden = true
        subContainer.translatesAutoresizingMaskIntoConstraints = false
        subTextLabel.alignment = .center
        subTextLabel.textColor = .white
        subTextLabel.shadow = {
            let s = NSShadow()
            s.shadowColor = NSColor.black.withAlphaComponent(0.9)
            s.shadowBlurRadius = 4
            s.shadowOffset = NSSize(width: 0, height: -1)
            return s
        }()
        subTextLabel.translatesAutoresizingMaskIntoConstraints = false
        subContainer.addSubview(subTextLabel)
        addSubview(subContainer)
        subBottomConstraint = subContainer.bottomAnchor.constraint(equalTo: bottomAnchor, constant: -116)
        NSLayoutConstraint.activate([
            subContainer.centerXAnchor.constraint(equalTo: centerXAnchor),
            subBottomConstraint,
            subContainer.widthAnchor.constraint(lessThanOrEqualTo: widthAnchor, multiplier: 0.8),
            subTextLabel.leadingAnchor.constraint(equalTo: subContainer.leadingAnchor, constant: 14),
            subTextLabel.trailingAnchor.constraint(equalTo: subContainer.trailingAnchor, constant: -14),
            subTextLabel.topAnchor.constraint(equalTo: subContainer.topAnchor, constant: 5),
            subTextLabel.bottomAnchor.constraint(equalTo: subContainer.bottomAnchor, constant: -5),
        ])

        // 5. Video.js Full-Width Bottom Control Bar + Floating Scrub Hover Time Tooltip
        setupVideoJsControlBar()

        // 6. Popover Panel (anchored cleanly above bottom bar)
        setupPopoverCard()

        // 7. Spinner, Toast, Status Pill, Error Card
        setupFeedbackOverlays()

        // 8. In-Window Simkl Pill & Auto-Play Next Card
        setupCompanionOverlays()

        // Ensure scrub timestamp preview bubble stays cleanly above oscContainer and companion overlays
        addSubview(timeTooltip, positioned: .above, relativeTo: nil)
        timeTooltip.layer?.zPosition = 2100
    }

    private func setupVideoJsControlBar() {
        oscContainer.translatesAutoresizingMaskIntoConstraints = false
        oscContainer.layer?.cornerRadius = 18
        oscContainer.layer?.cornerCurve = .continuous
        oscContainer.layer?.masksToBounds = true
        addSubview(oscContainer)

        NSLayoutConstraint.activate([
            oscContainer.leadingAnchor.constraint(equalTo: leadingAnchor, constant: 20),
            oscContainer.trailingAnchor.constraint(equalTo: trailingAnchor, constant: -20),
            oscContainer.bottomAnchor.constraint(equalTo: bottomAnchor, constant: -18),
        ])

        // Floating Chromecast-parity Scrub Timestamp Preview Bubble (constraints activated after scrubTrack is mounted below)
        timeTooltip.isHidden = true
        timeTooltip.translatesAutoresizingMaskIntoConstraints = false
        addSubview(timeTooltip)

        // Row 1: Full-width precision scrub rail
        scrubTrack.translatesAutoresizingMaskIntoConstraints = false
        scrubTrack.onDragStateChanged = { [weak self] dragging in
            self?.isDraggingScrub = dragging
            if dragging { self?.vm.revealHud(autoHide: false) }
        }
        scrubTrack.onSeekFraction = { [weak self] frac in
            guard let self else { return }
            guard !self.vm.isLiveStream, self.vm.durationSec > 0 else { return }
            self.vm.seekTo(seconds: frac * self.vm.durationSec)
        }
        scrubTrack.onHoverFractionChanged = { [weak self] fracOpt, localX in
            guard let self else { return }
            if let f = fracOpt, !self.vm.isLiveStream, self.vm.durationSec > 0 {
                self.timeTooltip.label.stringValue = formatTimecode(f * self.vm.durationSec)
                self.timeTooltip.needsDisplay = true
                let halfW = max(24, self.timeTooltip.fittingSize.width * 0.5)
                let maxW = max(halfW, self.scrubTrack.bounds.width - halfW)
                self.timeTooltipCenterX.constant = max(halfW, min(maxW, localX))
                self.timeTooltip.isHidden = false
            } else {
                self.timeTooltip.isHidden = true
            }
        }
        scrubTrack.heightAnchor.constraint(equalToConstant: 16).isActive = true

        // Row 2: Classic Video.js Left & Right Control Clusters
        playPauseBtn.isBordered = false
        playPauseBtn.title = ""
        playPauseBtn.wantsLayer = true
        playPauseBtn.layer?.backgroundColor = NSColor.white.cgColor
        playPauseBtn.layer?.cornerRadius = 17
        playPauseBtn.contentTintColor = .black
        playPauseBtn.target = self
        playPauseBtn.action = #selector(onPlayPause)
        playPauseBtn.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            playPauseBtn.widthAnchor.constraint(equalToConstant: 34),
            playPauseBtn.heightAnchor.constraint(equalToConstant: 34),
        ])

        let isFr = vm.config.isFrench
        let backBtn = makeSymbolButton(symbol: "gobackward.10", pointSize: 15, target: self, action: #selector(onBack10), toolTip: isFr ? "Reculer de 10 s" : "Back 10s")
        let fwdBtn = makeSymbolButton(symbol: "goforward.10", pointSize: 15, target: self, action: #selector(onFwd10), toolTip: isFr ? "Avancer de 10 s" : "Forward 10s")
        self.back10Btn = backBtn
        self.fwd10Btn = fwdBtn
        configureSymbolButton(muteBtn, symbol: "speaker.wave.2.fill", size: 14, action: #selector(onMuteClick), toolTip: isFr ? "Couper / rétablir le son" : "Mute / Unmute")

        volumeSlider.controlSize = .mini
        volumeSlider.target = self
        volumeSlider.action = #selector(onVolumeChanged)
        volumeSlider.translatesAutoresizingMaskIntoConstraints = false
        volumeSlider.widthAnchor.constraint(equalToConstant: 72).isActive = true

        timeDisplayLabel.font = NSFont.monospacedDigitSystemFont(ofSize: 12, weight: .medium)
        timeDisplayLabel.textColor = NSColor.white.withAlphaComponent(0.86)

        livePillBtn.isBordered = false
        livePillBtn.alignment = .center
        livePillBtn.wantsLayer = true
        livePillBtn.layer?.cornerRadius = 12
        livePillBtn.target = self
        livePillBtn.action = #selector(onJumpToLive)
        livePillBtn.translatesAutoresizingMaskIntoConstraints = false
        livePillBtn.heightAnchor.constraint(equalToConstant: 25).isActive = true
        livePillBtn.isHidden = true

        let leftGroup = NSStackView(views: [playPauseBtn, backBtn, fwdBtn, livePillBtn, muteBtn, volumeSlider, timeDisplayLabel])
        leftGroup.orientation = .horizontal
        leftGroup.alignment = .centerY
        leftGroup.spacing = 11

        configureSymbolButton(ccBtn, symbol: "captions.bubble", size: 15, action: #selector(onToggleSubs), toolTip: isFr ? "Sous-titres" : "Subtitles")
        configureSymbolButton(audioBtn, symbol: "waveform", size: 15, action: #selector(onToggleAudio), toolTip: isFr ? "Pistes audio" : "Audio Tracks")
        configureSymbolButton(qualityBtn, symbol: "4k.tv", size: 15, action: #selector(onToggleQuality), toolTip: isFr ? "Qualité" : "Quality")
        configureSymbolButton(streamsBtn, symbol: "server.rack", size: 14.5, action: #selector(onToggleStreams), toolTip: isFr ? "Serveurs" : "Servers")
        configureSymbolButton(episodesBtn, symbol: "list.bullet.below.rectangle", size: 15, action: #selector(onToggleEpisodes), toolTip: isFr ? "Épisodes" : "Episodes")
        configureSymbolButton(watchPartyBtn, symbol: "person.2.fill", size: 14.5, action: #selector(onToggleWatchParty), toolTip: isFr ? "Soirée cinéma" : "Watch Party")
        watchPartyBtn.isHidden = true

        routePicker.player = vm.player
        routePicker.isRoutePickerButtonBordered = false
        routePicker.setRoutePickerButtonColor(.white.withAlphaComponent(0.90), for: .normal)
        routePicker.setRoutePickerButtonColor(NSColor(calibratedRed: 0.96, green: 0.77, blue: 0.09, alpha: 1.0), for: .active)
        routePicker.toolTip = "AirPlay"
        routePicker.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            routePicker.widthAnchor.constraint(equalToConstant: 26),
            routePicker.heightAnchor.constraint(equalToConstant: 26),
        ])

        configureSymbolButton(pipBtn, symbol: "pip.enter", size: 15, action: #selector(onTogglePiP), toolTip: isFr ? "Image dans l'image" : "Picture in Picture")
        configureSymbolButton(fsBtn, symbol: "arrow.up.left.and.arrow.down.right", size: 14, action: #selector(onToggleFs), toolTip: isFr ? "Plein écran" : "Fullscreen")

        oscContainer.layer?.zPosition = 1500
        timeTooltip.layer?.zPosition = 2100

        let rightGroup = NSStackView(views: [
            ccBtn, audioBtn, qualityBtn, streamsBtn, episodesBtn, watchPartyBtn, routePicker, pipBtn, fsBtn
        ])
        rightGroup.orientation = .horizontal
        rightGroup.alignment = .centerY
        rightGroup.spacing = 10

        let controlsRow = NSView()
        controlsRow.translatesAutoresizingMaskIntoConstraints = false
        leftGroup.translatesAutoresizingMaskIntoConstraints = false
        rightGroup.translatesAutoresizingMaskIntoConstraints = false
        controlsRow.addSubview(leftGroup)
        controlsRow.addSubview(rightGroup)
        NSLayoutConstraint.activate([
            controlsRow.heightAnchor.constraint(equalToConstant: 36),
            leftGroup.leadingAnchor.constraint(equalTo: controlsRow.leadingAnchor),
            leftGroup.centerYAnchor.constraint(equalTo: controlsRow.centerYAnchor),
            rightGroup.trailingAnchor.constraint(equalTo: controlsRow.trailingAnchor),
            rightGroup.centerYAnchor.constraint(equalTo: controlsRow.centerYAnchor),
            leftGroup.trailingAnchor.constraint(lessThanOrEqualTo: rightGroup.leadingAnchor, constant: -14),
        ])

        let mainStack = NSStackView(views: [scrubTrack, controlsRow])
        mainStack.orientation = .vertical
        mainStack.alignment = .width
        mainStack.spacing = 8
        mainStack.translatesAutoresizingMaskIntoConstraints = false
        oscContainer.addSubview(mainStack)
        NSLayoutConstraint.activate([
            mainStack.leadingAnchor.constraint(equalTo: oscContainer.leadingAnchor, constant: 18),
            mainStack.trailingAnchor.constraint(equalTo: oscContainer.trailingAnchor, constant: -18),
            mainStack.topAnchor.constraint(equalTo: oscContainer.topAnchor, constant: 10),
            mainStack.bottomAnchor.constraint(equalTo: oscContainer.bottomAnchor, constant: -11),
        ])

        // Activate scrub preview bubble constraints now that both timeTooltip and scrubTrack share self as ancestor
        timeTooltipCenterX = timeTooltip.centerXAnchor.constraint(equalTo: scrubTrack.leadingAnchor, constant: 24)
        NSLayoutConstraint.activate([
            timeTooltipCenterX,
            timeTooltip.leadingAnchor.constraint(greaterThanOrEqualTo: oscContainer.leadingAnchor, constant: 12),
            timeTooltip.trailingAnchor.constraint(lessThanOrEqualTo: oscContainer.trailingAnchor, constant: -12),
            timeTooltip.bottomAnchor.constraint(equalTo: oscContainer.topAnchor, constant: -8),
        ])
    }

    private func configureSymbolButton(_ btn: NSButton, symbol: String, size: CGFloat, action: Selector, toolTip: String? = nil) {
        btn.isBordered = false
        btn.title = ""
        btn.target = self
        btn.action = action
        btn.toolTip = toolTip
        btn.translatesAutoresizingMaskIntoConstraints = false
        updateButtonSymbol(btn, symbol: symbol, size: size, tint: .white.withAlphaComponent(0.90))
        NSLayoutConstraint.activate([
            btn.widthAnchor.constraint(equalToConstant: 28),
            btn.heightAnchor.constraint(equalToConstant: 28),
        ])
    }

    private func updateButtonSymbol(_ btn: NSButton, symbol: String, size: CGFloat, tint: NSColor) {
        if let img = NSImage(systemSymbolName: symbol, accessibilityDescription: btn.toolTip ?? symbol)?
            .withSymbolConfiguration(NSImage.SymbolConfiguration(pointSize: size, weight: .semibold)) {
            btn.image = img
        }
        btn.contentTintColor = tint
    }

    private func setupPopoverCard() {
        popoverCard.isHidden = true
        popoverCard.translatesAutoresizingMaskIntoConstraints = false
        popoverCard.layer?.zPosition = 2200
        addSubview(popoverCard)

        popoverTitleLabel.font = NSFont.systemFont(ofSize: 13.5, weight: .semibold)
        popoverTitleLabel.textColor = .white
        popoverTitleLabel.translatesAutoresizingMaskIntoConstraints = false

        let closeBtn = makeSymbolButton(symbol: "xmark", pointSize: 11, weight: .bold, target: self, action: #selector(onClosePopover), toolTip: vm.config.isFrench ? "Fermer" : "Close")
        closeBtn.widthAnchor.constraint(equalToConstant: 24).isActive = true
        closeBtn.heightAnchor.constraint(equalToConstant: 24).isActive = true

        let headerRow = NSStackView(views: [popoverTitleLabel, closeBtn])
        headerRow.orientation = .horizontal
        headerRow.alignment = .centerY
        headerRow.distribution = .equalSpacing
        headerRow.translatesAutoresizingMaskIntoConstraints = false

        let divider = NSView()
        divider.wantsLayer = true
        divider.layer?.backgroundColor = NSColor.white.withAlphaComponent(0.12).cgColor
        divider.translatesAutoresizingMaskIntoConstraints = false
        divider.heightAnchor.constraint(equalToConstant: 1).isActive = true

        popoverStack.orientation = .vertical
        popoverStack.alignment = .leading
        popoverStack.spacing = 6
        popoverStack.translatesAutoresizingMaskIntoConstraints = false

        popoverScroll.drawsBackground = false
        popoverScroll.hasVerticalScroller = true
        popoverScroll.autohidesScrollers = true
        popoverScroll.borderType = .noBorder
        popoverScroll.translatesAutoresizingMaskIntoConstraints = false

        popoverDocView.translatesAutoresizingMaskIntoConstraints = false
        popoverDocView.addSubview(popoverStack)
        popoverScroll.documentView = popoverDocView

        popoverCard.addSubview(headerRow)
        popoverCard.addSubview(divider)
        popoverCard.addSubview(popoverScroll)

        popoverScrollHeightConstraint = popoverScroll.heightAnchor.constraint(equalToConstant: 180)
        NSLayoutConstraint.activate([
            popoverCard.widthAnchor.constraint(equalToConstant: 410),
            popoverCard.trailingAnchor.constraint(equalTo: oscContainer.trailingAnchor),
            popoverCard.bottomAnchor.constraint(equalTo: oscContainer.topAnchor, constant: -10),

            headerRow.leadingAnchor.constraint(equalTo: popoverCard.leadingAnchor, constant: 16),
            headerRow.trailingAnchor.constraint(equalTo: popoverCard.trailingAnchor, constant: -16),
            headerRow.topAnchor.constraint(equalTo: popoverCard.topAnchor, constant: 14),

            divider.leadingAnchor.constraint(equalTo: popoverCard.leadingAnchor, constant: 16),
            divider.trailingAnchor.constraint(equalTo: popoverCard.trailingAnchor, constant: -16),
            divider.topAnchor.constraint(equalTo: headerRow.bottomAnchor, constant: 10),

            popoverScroll.leadingAnchor.constraint(equalTo: popoverCard.leadingAnchor, constant: 12),
            popoverScroll.trailingAnchor.constraint(equalTo: popoverCard.trailingAnchor, constant: -12),
            popoverScroll.topAnchor.constraint(equalTo: divider.bottomAnchor, constant: 10),
            popoverScroll.bottomAnchor.constraint(equalTo: popoverCard.bottomAnchor, constant: -14),
            popoverScrollHeightConstraint,

            popoverDocView.widthAnchor.constraint(equalTo: popoverScroll.contentView.widthAnchor),
            popoverStack.leadingAnchor.constraint(equalTo: popoverDocView.leadingAnchor),
            popoverStack.trailingAnchor.constraint(equalTo: popoverDocView.trailingAnchor),
            popoverStack.topAnchor.constraint(equalTo: popoverDocView.topAnchor),
            popoverStack.bottomAnchor.constraint(equalTo: popoverDocView.bottomAnchor),
        ])
    }

    private func setupFeedbackOverlays() {
        cubeLoader.translatesAutoresizingMaskIntoConstraints = false
        addSubview(cubeLoader)
        NSLayoutConstraint.activate([
            cubeLoader.centerXAnchor.constraint(equalTo: centerXAnchor),
            cubeLoader.centerYAnchor.constraint(equalTo: centerYAnchor),
            cubeLoader.widthAnchor.constraint(equalToConstant: 52),
            cubeLoader.heightAnchor.constraint(equalToConstant: 52),
        ])
        cubeLoader.startAnimating()

        statusPill.isHidden = true
        statusPill.translatesAutoresizingMaskIntoConstraints = false
        statusPillLabel.font = NSFont.systemFont(ofSize: 11.5, weight: .medium)
        statusPillLabel.textColor = NSColor.white.withAlphaComponent(0.86)
        statusPillLabel.translatesAutoresizingMaskIntoConstraints = false
        statusPill.addSubview(statusPillLabel)
        addSubview(statusPill)
        NSLayoutConstraint.activate([
            statusPill.centerXAnchor.constraint(equalTo: centerXAnchor),
            statusPill.topAnchor.constraint(equalTo: topAnchor, constant: 54),
            statusPillLabel.leadingAnchor.constraint(equalTo: statusPill.leadingAnchor, constant: 14),
            statusPillLabel.trailingAnchor.constraint(equalTo: statusPill.trailingAnchor, constant: -14),
            statusPillLabel.topAnchor.constraint(equalTo: statusPill.topAnchor, constant: 6),
            statusPillLabel.bottomAnchor.constraint(equalTo: statusPill.bottomAnchor, constant: -6),
        ])

        toastPill.isHidden = true
        toastPill.translatesAutoresizingMaskIntoConstraints = false
        toastIcon.contentTintColor = .white
        toastIcon.translatesAutoresizingMaskIntoConstraints = false
        toastText.font = NSFont.systemFont(ofSize: 13.5, weight: .semibold)
        toastText.textColor = .white
        let toastStack = NSStackView(views: [toastIcon, toastText])
        toastStack.orientation = .horizontal
        toastStack.alignment = .centerY
        toastStack.spacing = 8
        toastStack.translatesAutoresizingMaskIntoConstraints = false
        toastPill.addSubview(toastStack)
        addSubview(toastPill)
        NSLayoutConstraint.activate([
            toastPill.centerXAnchor.constraint(equalTo: centerXAnchor),
            toastPill.centerYAnchor.constraint(equalTo: centerYAnchor, constant: -64),
            toastIcon.widthAnchor.constraint(equalToConstant: 16),
            toastIcon.heightAnchor.constraint(equalToConstant: 16),
            toastStack.leadingAnchor.constraint(equalTo: toastPill.leadingAnchor, constant: 16),
            toastStack.trailingAnchor.constraint(equalTo: toastPill.trailingAnchor, constant: -16),
            toastStack.topAnchor.constraint(equalTo: toastPill.topAnchor, constant: 9),
            toastStack.bottomAnchor.constraint(equalTo: toastPill.bottomAnchor, constant: -9),
        ])

        let isFr = vm.config.isFrench
        errorCard.isHidden = true
        errorCard.translatesAutoresizingMaskIntoConstraints = false
        errorCard.layer?.zPosition = 1900
        let errHead = NSTextField(labelWithString: isFr ? "Impossible de lire ce serveur" : "Unable to Play Server")
        errHead.font = NSFont.systemFont(ofSize: 16, weight: .semibold)
        errHead.textColor = .white
        errorText.font = NSFont.systemFont(ofSize: 13)
        errorText.textColor = NSColor.white.withAlphaComponent(0.75)
        errorText.alignment = .center

        errorAutoTestBtn.isBordered = false

        // Native macOS frosted glass Skip Intro / Skip Recap pill
        skipSegmentIcon.contentTintColor = amberAccent
        skipSegmentIcon.translatesAutoresizingMaskIntoConstraints = false
        if let sym = NSImage(systemSymbolName: "forward.end.fill", accessibilityDescription: nil)?
            .withSymbolConfiguration(NSImage.SymbolConfiguration(pointSize: 13, weight: .bold)) {
            skipSegmentIcon.image = sym
        }
        skipSegmentLabel.font = NSFont.systemFont(ofSize: 13, weight: .semibold)
        skipSegmentLabel.textColor = .white

        let skipStack = NSStackView(views: [skipSegmentIcon, skipSegmentLabel])
        skipStack.orientation = .horizontal
        skipStack.alignment = .centerY
        skipStack.spacing = 8
        skipStack.translatesAutoresizingMaskIntoConstraints = false
        skipSegmentPanel.addSubview(skipStack)
        skipSegmentPanel.isHidden = true
        skipSegmentPanel.translatesAutoresizingMaskIntoConstraints = false
        skipSegmentPanel.addGestureRecognizer(NSClickGestureRecognizer(target: self, action: #selector(onSkipSegmentClicked)))
        addSubview(skipSegmentPanel)
        NSLayoutConstraint.activate([
            skipSegmentPanel.trailingAnchor.constraint(equalTo: trailingAnchor, constant: -28),
            skipSegmentPanel.bottomAnchor.constraint(equalTo: bottomAnchor, constant: -118),
            skipSegmentPanel.heightAnchor.constraint(equalToConstant: 40),
            skipSegmentIcon.widthAnchor.constraint(equalToConstant: 15),
            skipSegmentIcon.heightAnchor.constraint(equalToConstant: 15),
            skipStack.leadingAnchor.constraint(equalTo: skipSegmentPanel.leadingAnchor, constant: 16),
            skipStack.trailingAnchor.constraint(equalTo: skipSegmentPanel.trailingAnchor, constant: -16),
            skipStack.centerYAnchor.constraint(equalTo: skipSegmentPanel.centerYAnchor),
        ])

        // Native macOS frosted glass Pause X-Ray Cast Strip with circular actor portraits
        castStripHeader.font = NSFont.systemFont(ofSize: 10, weight: .bold)
        castStripHeader.textColor = NSColor.white.withAlphaComponent(0.55)
        castStripHeader.stringValue = isFr ? "DISTRIBUTION" : "CAST"
        castStripRow.orientation = .horizontal
        castStripRow.alignment = .centerY
        castStripRow.spacing = 14
        let castOuter = NSStackView(views: [castStripHeader, castStripRow])
        castOuter.orientation = .vertical
        castOuter.alignment = .leading
        castOuter.spacing = 8
        castOuter.translatesAutoresizingMaskIntoConstraints = false
        castStripBanner.addSubview(castOuter)
        castStripBanner.isHidden = true
        castStripBanner.translatesAutoresizingMaskIntoConstraints = false
        addSubview(castStripBanner)
        NSLayoutConstraint.activate([
            castOuter.leadingAnchor.constraint(equalTo: castStripBanner.leadingAnchor, constant: 16),
            castOuter.trailingAnchor.constraint(equalTo: castStripBanner.trailingAnchor, constant: -16),
            castOuter.topAnchor.constraint(equalTo: castStripBanner.topAnchor, constant: 10),
            castOuter.bottomAnchor.constraint(equalTo: castStripBanner.bottomAnchor, constant: -10),
            castStripBanner.leadingAnchor.constraint(equalTo: leadingAnchor, constant: 28),
            castStripBanner.bottomAnchor.constraint(equalTo: bottomAnchor, constant: -118),
            castStripBanner.widthAnchor.constraint(lessThanOrEqualToConstant: 820),
        ])

        errorAutoTestBtn.wantsLayer = true
        errorAutoTestBtn.alignment = .center
        errorAutoTestBtn.layer?.backgroundColor = NSColor(calibratedRed: 0.96, green: 0.77, blue: 0.09, alpha: 1.0).cgColor
        errorAutoTestBtn.layer?.cornerRadius = 14
        errorAutoTestBtn.target = self
        errorAutoTestBtn.action = #selector(onAutoTestServers)
        errorAutoTestBtn.attributedTitle = makeCenteredButtonTitle(
            isFr ? "   Tester les serveurs   " : "   Auto-Test Servers   ",
            color: .black,
            font: NSFont.systemFont(ofSize: 12.5, weight: .semibold)
        )
        errorAutoTestBtn.heightAnchor.constraint(equalToConstant: 30).isActive = true

        errorSwitchServerBtn.isBordered = false
        errorSwitchServerBtn.alignment = .center
        errorSwitchServerBtn.wantsLayer = true
        errorSwitchServerBtn.layer?.backgroundColor = NSColor.white.cgColor
        errorSwitchServerBtn.layer?.cornerRadius = 14
        errorSwitchServerBtn.target = self
        errorSwitchServerBtn.action = #selector(onToggleStreams)
        errorSwitchServerBtn.attributedTitle = makeCenteredButtonTitle(
            isFr ? "   Choisir un serveur   " : "   Choose Server   ",
            color: .black,
            font: NSFont.systemFont(ofSize: 12.5, weight: .semibold)
        )
        errorSwitchServerBtn.heightAnchor.constraint(equalToConstant: 30).isActive = true

        let errBackBtn = NSButton(title: isFr ? "Retour" : "Back", target: self, action: #selector(onBackClicked))
        errBackBtn.isBordered = false
        errBackBtn.alignment = .center
        errBackBtn.wantsLayer = true
        errBackBtn.layer?.backgroundColor = NSColor.white.withAlphaComponent(0.18).cgColor
        errBackBtn.layer?.cornerRadius = 14
        errBackBtn.attributedTitle = makeCenteredButtonTitle(
            isFr ? "   Retour   " : "   Back   ",
            color: .white,
            font: NSFont.systemFont(ofSize: 12.5, weight: .semibold)
        )
        errBackBtn.heightAnchor.constraint(equalToConstant: 30).isActive = true

        let errButtons = NSStackView(views: [errorAutoTestBtn, errorSwitchServerBtn, errBackBtn])
        errButtons.orientation = .horizontal
        errButtons.spacing = 10

        let errStack = NSStackView(views: [errHead, errorText, errButtons])
        errStack.orientation = .vertical
        errStack.alignment = .centerX
        errStack.spacing = 10
        errStack.translatesAutoresizingMaskIntoConstraints = false
        errorCard.addSubview(errStack)
        addSubview(errorCard)
        NSLayoutConstraint.activate([
            errorCard.centerXAnchor.constraint(equalTo: centerXAnchor),
            errorCard.centerYAnchor.constraint(equalTo: centerYAnchor),
            errorCard.widthAnchor.constraint(lessThanOrEqualToConstant: 440),
            errStack.leadingAnchor.constraint(equalTo: errorCard.leadingAnchor, constant: 24),
            errStack.trailingAnchor.constraint(equalTo: errorCard.trailingAnchor, constant: -24),
            errStack.topAnchor.constraint(equalTo: errorCard.topAnchor, constant: 20),
            errStack.bottomAnchor.constraint(equalTo: errorCard.bottomAnchor, constant: -20),
        ])
    }

    private func setupCompanionOverlays() {
        simklCard.isHidden = true
        simklCard.translatesAutoresizingMaskIntoConstraints = false
        simklTitleLabel.font = NSFont.systemFont(ofSize: 12, weight: .semibold)
        simklTitleLabel.textColor = .white
        simklSubLabel.font = NSFont.systemFont(ofSize: 10.5)
        simklSubLabel.textColor = NSColor.white.withAlphaComponent(0.68)
        let sCol = NSStackView(views: [simklTitleLabel, simklSubLabel])
        sCol.orientation = .vertical
        sCol.alignment = .leading
        sCol.spacing = 1

        simklActionBadge.font = NSFont.systemFont(ofSize: 10.5, weight: .semibold)
        simklActionBadge.textColor = NSColor(calibratedRed: 0.96, green: 0.77, blue: 0.09, alpha: 1.0)
        let sRow = NSStackView(views: [sCol, simklActionBadge])
        sRow.orientation = .horizontal
        sRow.alignment = .centerY
        sRow.spacing = 12
        sRow.translatesAutoresizingMaskIntoConstraints = false
        simklCard.addSubview(sRow)
        simklCard.addGestureRecognizer(NSClickGestureRecognizer(target: self, action: #selector(onSimklClicked)))
        addSubview(simklCard)
        NSLayoutConstraint.activate([
            simklCard.topAnchor.constraint(equalTo: topAnchor, constant: 18),
            simklCard.trailingAnchor.constraint(equalTo: trailingAnchor, constant: -22),
            sRow.leadingAnchor.constraint(equalTo: simklCard.leadingAnchor, constant: 16),
            sRow.trailingAnchor.constraint(equalTo: simklCard.trailingAnchor, constant: -16),
            sRow.topAnchor.constraint(equalTo: simklCard.topAnchor, constant: 9),
            sRow.bottomAnchor.constraint(equalTo: simklCard.bottomAnchor, constant: -9),
        ])

        autoPlayCard.isHidden = true
        autoPlayCard.translatesAutoresizingMaskIntoConstraints = false
        autoPlayHeader.font = NSFont.systemFont(ofSize: 10.5, weight: .bold)
        autoPlayHeader.textColor = amberAccent

        autoPlayThumbView.wantsLayer = true
        autoPlayThumbView.layer?.cornerRadius = 9
        autoPlayThumbView.layer?.masksToBounds = true
        autoPlayThumbView.layer?.backgroundColor = NSColor.white.withAlphaComponent(0.08).cgColor
        autoPlayThumbView.layer?.borderColor = NSColor.white.withAlphaComponent(0.18).cgColor
        autoPlayThumbView.layer?.borderWidth = 0.75
        autoPlayThumbView.imageScaling = .scaleProportionallyUpOrDown
        autoPlayThumbView.translatesAutoresizingMaskIntoConstraints = false
        autoPlayThumbView.isHidden = true
        NSLayoutConstraint.activate([
            autoPlayThumbView.widthAnchor.constraint(equalToConstant: 96),
            autoPlayThumbView.heightAnchor.constraint(equalToConstant: 54),
        ])

        autoPlayEpLabel.font = NSFont.systemFont(ofSize: 11, weight: .medium)
        autoPlayEpLabel.textColor = NSColor.white.withAlphaComponent(0.6)
        autoPlayEpTitle.font = NSFont.systemFont(ofSize: 13.5, weight: .semibold)
        autoPlayEpTitle.textColor = .white
        autoPlayEpTitle.maximumNumberOfLines = 2
        let apTextCol = NSStackView(views: [autoPlayEpLabel, autoPlayEpTitle])
        apTextCol.orientation = .vertical
        apTextCol.alignment = .leading
        apTextCol.spacing = 2
        let apMediaRow = NSStackView(views: [autoPlayThumbView, apTextCol])
        apMediaRow.orientation = .horizontal
        apMediaRow.alignment = .centerY
        apMediaRow.spacing = 10

        autoPlayProgressBg.wantsLayer = true
        autoPlayProgressBg.layer?.backgroundColor = NSColor.white.withAlphaComponent(0.16).cgColor
        autoPlayProgressBg.layer?.cornerRadius = 1.5
        autoPlayProgressBg.translatesAutoresizingMaskIntoConstraints = false
        autoPlayProgressFill.wantsLayer = true
        autoPlayProgressFill.layer?.backgroundColor = amberAccent.cgColor
        autoPlayProgressFill.layer?.cornerRadius = 1.5
        autoPlayProgressFill.translatesAutoresizingMaskIntoConstraints = false
        autoPlayProgressBg.addSubview(autoPlayProgressFill)
        autoPlayProgressWidth = autoPlayProgressFill.widthAnchor.constraint(equalToConstant: 0)
        NSLayoutConstraint.activate([
            autoPlayProgressBg.heightAnchor.constraint(equalToConstant: 3),
            autoPlayProgressBg.widthAnchor.constraint(equalToConstant: 296),
            autoPlayProgressFill.leadingAnchor.constraint(equalTo: autoPlayProgressBg.leadingAnchor),
            autoPlayProgressFill.topAnchor.constraint(equalTo: autoPlayProgressBg.topAnchor),
            autoPlayProgressFill.bottomAnchor.constraint(equalTo: autoPlayProgressBg.bottomAnchor),
            autoPlayProgressWidth,
        ])

        let isFr = vm.config.isFrench
        let playNextBtn = NSButton(title: isFr ? "Épisode suivant" : "Play Next", target: self, action: #selector(onAutoPlayNext))
        playNextBtn.isBordered = false
        playNextBtn.alignment = .center
        playNextBtn.wantsLayer = true
        playNextBtn.layer?.backgroundColor = amberAccent.cgColor
        playNextBtn.layer?.cornerRadius = 15
        playNextBtn.attributedTitle = makeCenteredButtonTitle(
            isFr ? "   ▶  Épisode suivant   " : "   ▶  Play Next   ",
            color: .black,
            font: NSFont.systemFont(ofSize: 12.5, weight: .bold)
        )
        playNextBtn.heightAnchor.constraint(equalToConstant: 30).isActive = true

        let cancelNextBtn = NSButton(title: isFr ? "Annuler" : "Cancel", target: self, action: #selector(onAutoPlayCancel))
        cancelNextBtn.isBordered = false
        cancelNextBtn.alignment = .center
        cancelNextBtn.wantsLayer = true
        cancelNextBtn.layer?.backgroundColor = NSColor.white.withAlphaComponent(0.12).cgColor
        cancelNextBtn.layer?.cornerRadius = 15
        cancelNextBtn.layer?.borderColor = NSColor.white.withAlphaComponent(0.18).cgColor
        cancelNextBtn.layer?.borderWidth = 0.75
        cancelNextBtn.attributedTitle = makeCenteredButtonTitle(
            isFr ? "   Annuler   " : "   Cancel   ",
            color: .white,
            font: NSFont.systemFont(ofSize: 12, weight: .semibold)
        )
        cancelNextBtn.heightAnchor.constraint(equalToConstant: 30).isActive = true

        let btnRow = NSStackView(views: [playNextBtn, cancelNextBtn])
        btnRow.orientation = .horizontal
        btnRow.spacing = 8

        let apStack = NSStackView(views: [autoPlayHeader, apMediaRow, autoPlayProgressBg, btnRow])
        apStack.orientation = .vertical
        apStack.alignment = .leading
        apStack.spacing = 9
        apStack.translatesAutoresizingMaskIntoConstraints = false
        autoPlayCard.addSubview(apStack)
        addSubview(autoPlayCard)
        autoPlayBottomConstraint = autoPlayCard.bottomAnchor.constraint(equalTo: bottomAnchor, constant: -118)
        NSLayoutConstraint.activate([
            autoPlayCard.trailingAnchor.constraint(equalTo: trailingAnchor, constant: -28),
            autoPlayBottomConstraint,
            autoPlayCard.widthAnchor.constraint(equalToConstant: 328),
            apStack.leadingAnchor.constraint(equalTo: autoPlayCard.leadingAnchor, constant: 16),
            apStack.trailingAnchor.constraint(equalTo: autoPlayCard.trailingAnchor, constant: -16),
            apStack.topAnchor.constraint(equalTo: autoPlayCard.topAnchor, constant: 14),
            apStack.bottomAnchor.constraint(equalTo: autoPlayCard.bottomAnchor, constant: -14),
        ])
    }

    private func bindViewModel() {
        vm.onStateChanged = { [weak self] in self?.refreshUI() }
        vm.onPopoverChanged = { [weak self] in self?.rebuildPopoverContent() }
        vm.onRequireAvPlayerFallback = { [weak self] in
            guard let self else { return }
            let avLayer = self.videoHost.activateAvPlayerFallback()
            self.vm.attachPlayerLayer(avLayer)
        }
    }

    override func layout() {
        super.layout()
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        topGradLayer.frame = topGradientView.bounds
        applyFrameCornerMask()
        CATransaction.commit()
    }

    override func mouseDown(with event: NSEvent) {
        let pt = convert(event.locationInWindow, from: nil)
        if !popoverCard.isHidden && popoverCard.frame.contains(pt) { return }
        if !oscContainer.isHidden && oscContainer.frame.contains(pt) { return }
        if !simklCard.isHidden && simklCard.frame.contains(pt) { return }
        if !autoPlayCard.isHidden && autoPlayCard.frame.contains(pt) { return }
        if !topGradientView.isHidden && backButtonPill.frame.contains(convert(pt, to: topGradientView)) { return }
        if !topGradientView.isHidden && !wpHudPill.isHidden && wpHudPill.frame.contains(convert(pt, to: topGradientView)) { return }
        if !bigPlayPill.isHidden && bigPlayPill.frame.contains(pt) { return }
        if !errorCard.isHidden && errorCard.frame.contains(pt) { return }

        if event.clickCount == 2 {
            vm.toggleFullscreen()
        } else if vm.activePopover != nil {
            vm.closePopover()
        } else {
            vm.togglePlayPause()
        }
    }

    private func refreshUI() {
        applyFrameCornerMask()
        titleLabel.stringValue = vm.title
        subtitleLabel.stringValue = vm.subtitle
        subtitleLabel.isHidden = vm.subtitle.isEmpty

        let showHud = vm.hudVisible || vm.activePopover != nil || !vm.isPlaying
        oscContainer.isHidden = !showHud
        topGradientView.isHidden = !showHud
        if !showHud { timeTooltip.isHidden = true }
        subBottomConstraint.constant = showHud ? -116 : -34
        autoPlayBottomConstraint.constant = showHud ? -116 : -28

        // Video.js Big Play button when paused (and no error/buffering/popover)
        bigPlayPill.isHidden = vm.isPlaying || vm.isBuffering || vm.errorMessage != nil || vm.activePopover != nil

        // Hide time/seek bar completely on LIVE & Live Sports
        scrubTrack.isHidden = vm.isLiveStream
        back10Btn?.isHidden = vm.isLiveStream
        fwd10Btn?.isHidden = vm.isLiveStream
        timeDisplayLabel.isHidden = vm.isLiveStream
        livePillBtn.isHidden = !vm.isLiveStream
        if vm.isLiveStream { timeTooltip.isHidden = true }

        if vm.isLiveStream {
            if vm.isBehindLive {
                let lagStr = formatTimecode(vm.behindLiveSec)
                livePillBtn.layer?.backgroundColor = NSColor.white.withAlphaComponent(0.14).cgColor
                livePillBtn.layer?.borderWidth = 1.0
                livePillBtn.layer?.borderColor = NSColor.white.withAlphaComponent(0.38).cgColor
                livePillBtn.toolTip = vm.backToLiveText
                livePillBtn.attributedTitle = makeCenteredButtonTitle(
                    "   ● \(vm.liveBadgeText) • -\(lagStr)   ",
                    color: NSColor.white.withAlphaComponent(0.86),
                    font: NSFont.monospacedDigitSystemFont(ofSize: 11.5, weight: .bold)
                )
            } else {
                livePillBtn.layer?.backgroundColor = NSColor(calibratedRed: 0.90, green: 0.04, blue: 0.08, alpha: 1.0).cgColor
                livePillBtn.layer?.borderWidth = 0.0
                livePillBtn.layer?.borderColor = nil
                livePillBtn.toolTip = vm.liveBadgeText
                livePillBtn.attributedTitle = makeCenteredButtonTitle(
                    "   ● \(vm.liveBadgeText)   ",
                    color: .white,
                    font: NSFont.systemFont(ofSize: 11.5, weight: .heavy)
                )
            }
            scrubTrack.durationSec = vm.safeLiveEdgeSec
            if !isDraggingScrub {
                scrubTrack.progress = !vm.isBehindLive
                    ? 1.0
                    : (vm.safeLiveEdgeSec > 0 ? max(0.0, min(1.0, vm.positionSec / vm.safeLiveEdgeSec)) : 1.0)
            }
        } else {
            scrubTrack.durationSec = vm.durationSec
            if !isDraggingScrub {
                scrubTrack.progress = vm.durationSec > 0 ? (vm.positionSec / vm.durationSec) : 0
                let elapsedStr = formatTimecode(vm.positionSec)
                let totalStr = vm.durationSec > 0 ? formatTimecode(vm.durationSec) : "0:00"
                timeDisplayLabel.stringValue = "\(elapsedStr) / \(totalStr)"
            }
        }

        let activeYellow = NSColor(calibratedRed: 0.96, green: 0.77, blue: 0.09, alpha: 1.0)
        let normalTint = NSColor.white.withAlphaComponent(0.90)

        if let ppImg = NSImage(
            systemSymbolName: vm.isPlaying ? "pause.fill" : "play.fill",
            accessibilityDescription: nil
        )?.withSymbolConfiguration(NSImage.SymbolConfiguration(pointSize: 14, weight: .bold)) {
            playPauseBtn.image = ppImg
        }

        updateButtonSymbol(
            muteBtn,
            symbol: (vm.isMuted || vm.volume <= 0.01) ? "speaker.slash.fill" : "speaker.wave.2.fill",
            size: 14,
            tint: normalTint
        )
        volumeSlider.doubleValue = Double(vm.isMuted ? 0 : vm.volume)

        ccBtn.contentTintColor = (vm.activePopover == .subtitles || vm.selectedSubKey != "off") ? activeYellow : normalTint
        audioBtn.isHidden = false
        audioBtn.contentTintColor = (vm.activePopover == .audio) ? activeYellow : normalTint
        qualityBtn.isHidden = vm.streams.isEmpty || vm.isLiveStream
        qualityBtn.contentTintColor = (vm.activePopover == .quality) ? activeYellow : normalTint
        streamsBtn.isHidden = vm.streams.isEmpty
        streamsBtn.toolTip = vm.isLiveStream ? "Sources" : (vm.config.isFrench ? "Serveurs" : "Servers")
        streamsBtn.contentTintColor = (vm.activePopover == .streams) ? activeYellow : normalTint
        episodesBtn.isHidden = vm.episodes.isEmpty || vm.isLiveStream
        episodesBtn.contentTintColor = (vm.activePopover == .episodes) ? activeYellow : normalTint
        watchPartyBtn.isHidden = !vm.wpActive
        watchPartyBtn.contentTintColor = (vm.activePopover == .watchParty) ? activeYellow : normalTint

        let isFrWp = vm.config.isFrench
        wpHudPill.isHidden = !vm.wpActive
        if vm.wpActive {
            wpStatusDot.layer?.backgroundColor = (vm.wpConnected ? NSColor.systemGreen : amberAccent).cgColor
            let roomPrefix = isFrWp ? "Salle :" : "Room:"
            let count = max(1, vm.wpParticipants.count)
            wpRoomBtn.attributedTitle = NSAttributedString(
                string: "\(roomPrefix) \(vm.wpRoomCode)  (\(count))",
                attributes: [
                    .foregroundColor: NSColor.white,
                    .font: NSFont.monospacedSystemFont(ofSize: 12, weight: .bold),
                ]
            )
            if wpCopyResetWork == nil {
                wpCopyBtn.attributedTitle = makeCenteredButtonTitle(
                    isFrWp ? "  Copier le code  " : "  Copy Code  ",
                    color: .white,
                    font: NSFont.systemFont(ofSize: 11, weight: .semibold)
                )
            }
            let endLabel = vm.wpIsHost
                ? (isFrWp ? "  Terminer  " : "  End  ")
                : (isFrWp ? "  Quitter  " : "  Leave  ")
            wpLeaveBtn.attributedTitle = makeCenteredButtonTitle(
                endLabel,
                color: NSColor(calibratedRed: 1.0, green: 0.36, blue: 0.34, alpha: 1.0),
                font: NSFont.systemFont(ofSize: 11, weight: .semibold)
            )
        }
        if vm.wpActive && !vm.wpBufferingBy.isEmpty {
            wpBufferLabel.stringValue = isFrWp
                ? "En attente de \(vm.wpBufferingBy)..."
                : "Waiting for \(vm.wpBufferingBy) to buffer..."
            wpBufferPill.isHidden = false
        } else {
            wpBufferPill.isHidden = true
        }
        routePicker.isHidden = vm.isMpvActive
        pipBtn.isHidden = vm.isMpvActive || !vm.pipSupported
        pipBtn.contentTintColor = vm.pipActive ? activeYellow : normalTint
        errorAutoTestBtn.isHidden = vm.streams.count <= 1
        errorSwitchServerBtn.isHidden = vm.streams.isEmpty

        updateButtonSymbol(
            fsBtn,
            symbol: vm.isFullscreen ? "arrow.down.right.and.arrow.up.left" : "arrow.up.left.and.arrow.down.right",
            size: 14,
            tint: normalTint
        )

        let visibleCaption = vm.wpActive && !vm.wpIsHost ? vm.partyCaption : vm.currentSubtitleText
        if visibleCaption.isEmpty {
            subContainer.isHidden = true
        } else {
            let displaySub = vm.subOneLine
                ? visibleCaption
                    .replacingOccurrences(of: "\r\n", with: "\n")
                    .components(separatedBy: .newlines)
                    .map { $0.trimmingCharacters(in: .whitespaces) }
                    .filter { !$0.isEmpty }
                    .joined(separator: "  ·  ")
                : visibleCaption
            subTextLabel.stringValue = displaySub
            subTextLabel.maximumNumberOfLines = vm.subOneLine ? 1 : 0
            subTextLabel.font = NSFont.systemFont(ofSize: CGFloat(vm.subSize), weight: .semibold)
            subTextLabel.textColor = nsColorFromHex(vm.subColorHex)
            subContainer.layer?.backgroundColor = NSColor.black.withAlphaComponent(CGFloat(max(0, min(1, vm.subBgOpacity)))).cgColor
            subContainer.isHidden = false
        }

        errorCard.isHidden = (vm.errorMessage == nil)
        errorText.stringValue = vm.errorMessage ?? ""
        let showCube = vm.isBuffering && vm.errorMessage == nil
        cubeLoader.isHidden = !showCube
        if showCube {
            cubeLoader.startAnimating()
        } else {
            cubeLoader.stopAnimating()
        }

        if let note = vm.statusNote {
            statusPillLabel.stringValue = note
            statusPill.isHidden = false
        } else {
            statusPill.isHidden = true
        }

        if let sym = vm.toastSymbol, let lbl = vm.toastLabel {
            if let img = NSImage(systemSymbolName: sym, accessibilityDescription: nil)?
                .withSymbolConfiguration(NSImage.SymbolConfiguration(pointSize: 14, weight: .semibold)) {
                toastIcon.image = img
            }
            toastText.stringValue = lbl
            toastPill.isHidden = false
        } else {
            toastPill.isHidden = true
        }

        let isFr = vm.config.isFrench

        // Native macOS frosted glass Skip Intro / Skip Recap button (Spacebar or click)
        let showSkip = !vm.isLiveStream && vm.skipSegmentEndMs > 0 && vm.errorMessage == nil && !vm.autoPlayVisible
        skipSegmentPanel.isHidden = !showSkip
        if showSkip {
            skipSegmentLabel.stringValue = (vm.skipSegmentType == "recap")
                ? (isFr ? "Passer le résumé" : "Skip Recap")
                : (isFr ? "Passer l'intro" : "Skip Intro")
        }

        // Pause "X-Ray" Cast Strip with circular actor portraits (Desktop default ON, never on Live Sports or PiP)
        let showCastStrip = !vm.isPlaying && !vm.isBuffering && !vm.isLiveStream && !vm.pipActive &&
            vm.errorMessage == nil && !vm.autoPlayVisible && !vm.castStripActors.isEmpty
        castStripBanner.isHidden = !showCastStrip
        if showCastStrip {
            let sig = vm.castStripActors.prefix(5).map { "\($0.name)|\($0.profileUrl)" }.joined(separator: ";")
            if sig != renderedCastSignature {
                renderedCastSignature = sig
                rebuildCastStripViews(actors: Array(vm.castStripActors.prefix(5)))
            }
        }

        simklCard.isHidden = !vm.simklVisible
        if vm.simklVisible {
            simklTitleLabel.stringValue = vm.simklConfirmed ? vm.simklConfirmedMsg : vm.simklTitle
            simklSubLabel.stringValue = vm.simklConfirmed ? (isFr ? "Synchronisé Simkl" : "Simkl Synced") : vm.simklSubtitle
            simklActionBadge.stringValue = vm.simklConfirmed ? (isFr ? "Vu" : "Watched") : (isFr ? "Marquer" : "Mark")
            simklActionBadge.textColor = vm.simklConfirmed
                ? NSColor(calibratedRed: 0.19, green: 0.82, blue: 0.35, alpha: 1.0)
                : activeYellow
        }

        autoPlayCard.isHidden = !vm.autoPlayVisible
        if vm.autoPlayVisible {
            autoPlayHeader.stringValue = isFr
                ? "SUIVANT DANS \(vm.autoPlaySecondsLeft) S"
                : "UP NEXT IN \(vm.autoPlaySecondsLeft)S"
            autoPlayEpLabel.stringValue = vm.autoPlayEpLabel
            autoPlayEpTitle.stringValue = vm.autoPlayEpTitle
            let thumbStr = vm.autoPlayThumbUrl
            if !thumbStr.isEmpty, let url = URL(string: thumbStr) {
                autoPlayThumbView.isHidden = false
                if loadedAutoPlayThumbUrl != thumbStr {
                    loadedAutoPlayThumbUrl = thumbStr
                    let key = thumbStr as NSString
                    if let cached = CinemaRootView.castPortraitCache.object(forKey: key) {
                        autoPlayThumbView.image = cached
                    } else {
                        let task = URLSession.shared.dataTask(with: url) { [weak self] data, _, _ in
                            guard let data, let img = NSImage(data: data) else { return }
                            CinemaRootView.castPortraitCache.setObject(img, forKey: key, cost: data.count)
                            DispatchQueue.main.async {
                                if self?.loadedAutoPlayThumbUrl == thumbStr {
                                    self?.autoPlayThumbView.image = img
                                }
                            }
                        }
                        imageTasks.append(task)
                        task.resume()
                    }
                }
            } else {
                autoPlayThumbView.isHidden = true
            }
            let total = max(1, vm.autoPlayTotalSeconds)
            let frac = max(0.0, min(1.0, 1.0 - (Double(vm.autoPlaySecondsLeft) / Double(total))))
            autoPlayProgressWidth.constant = CGFloat(frac) * 296.0
        }
    }

    private func rebuildCastStripViews(actors: [PlayerViewModel.CastStripActor]) {
        castStripRow.arrangedSubviews.forEach { view in
            castStripRow.removeArrangedSubview(view)
            view.removeFromSuperview()
        }
        for actor in actors {
            let avatarContainer = NSView()
            avatarContainer.wantsLayer = true
            avatarContainer.layer?.cornerRadius = 17
            avatarContainer.layer?.masksToBounds = true
            avatarContainer.layer?.backgroundColor = NSColor.white.withAlphaComponent(0.12).cgColor
            avatarContainer.layer?.borderColor = NSColor.white.withAlphaComponent(0.22).cgColor
            avatarContainer.layer?.borderWidth = 0.75
            avatarContainer.translatesAutoresizingMaskIntoConstraints = false
            NSLayoutConstraint.activate([
                avatarContainer.widthAnchor.constraint(equalToConstant: 34),
                avatarContainer.heightAnchor.constraint(equalToConstant: 34),
            ])

            let initial = NSTextField(labelWithString: String(actor.name.prefix(1)).uppercased())
            initial.font = NSFont.systemFont(ofSize: 13, weight: .bold)
            initial.textColor = NSColor.white.withAlphaComponent(0.75)
            initial.alignment = .center
            initial.translatesAutoresizingMaskIntoConstraints = false
            avatarContainer.addSubview(initial)
            NSLayoutConstraint.activate([
                initial.centerXAnchor.constraint(equalTo: avatarContainer.centerXAnchor),
                initial.centerYAnchor.constraint(equalTo: avatarContainer.centerYAnchor),
            ])

            let imgView = NSImageView()
            imgView.imageScaling = .scaleProportionallyUpOrDown
            imgView.translatesAutoresizingMaskIntoConstraints = false
            avatarContainer.addSubview(imgView)
            NSLayoutConstraint.activate([
                imgView.leadingAnchor.constraint(equalTo: avatarContainer.leadingAnchor),
                imgView.trailingAnchor.constraint(equalTo: avatarContainer.trailingAnchor),
                imgView.topAnchor.constraint(equalTo: avatarContainer.topAnchor),
                imgView.bottomAnchor.constraint(equalTo: avatarContainer.bottomAnchor),
            ])

            if !actor.profileUrl.isEmpty, let url = URL(string: actor.profileUrl) {
                let cacheKey = actor.profileUrl as NSString
                if let cached = CinemaRootView.castPortraitCache.object(forKey: cacheKey) {
                    imgView.image = cached
                    initial.isHidden = true
                } else {
                    let task = URLSession.shared.dataTask(with: url) { [weak imgView, weak initial] data, _, _ in
                        guard let data, let image = NSImage(data: data) else { return }
                        CinemaRootView.castPortraitCache.setObject(image, forKey: cacheKey, cost: data.count)
                        DispatchQueue.main.async {
                            imgView?.image = image
                            initial?.isHidden = true
                        }
                    }
                    imageTasks.append(task)
                    task.resume()
                }
            }

            let nameLbl = NSTextField(labelWithString: actor.name)
            nameLbl.font = NSFont.systemFont(ofSize: 12, weight: .semibold)
            nameLbl.textColor = .white
            nameLbl.lineBreakMode = .byTruncatingTail

            let roleLbl = NSTextField(labelWithString: actor.role)
            roleLbl.font = NSFont.systemFont(ofSize: 10.5, weight: .regular)
            roleLbl.textColor = NSColor.white.withAlphaComponent(0.62)
            roleLbl.lineBreakMode = .byTruncatingTail
            roleLbl.isHidden = actor.role.isEmpty

            let textCol = NSStackView(views: [nameLbl, roleLbl])
            textCol.orientation = .vertical
            textCol.alignment = .leading
            textCol.spacing = 1
            textCol.widthAnchor.constraint(lessThanOrEqualToConstant: 112).isActive = true

            let itemStack = NSStackView(views: [avatarContainer, textCol])
            itemStack.orientation = .horizontal
            itemStack.alignment = .centerY
            itemStack.spacing = 8
            castStripRow.addArrangedSubview(itemStack)
        }
    }

    private func rebuildPopoverContent() {
        guard let pop = vm.activePopover else {
            popoverCard.isHidden = true
            return
        }
        let isFr = vm.config.isFrench
        popoverCard.isHidden = false
        popoverStack.arrangedSubviews.forEach { $0.removeFromSuperview() }
        popoverClickHandlers.removeAll()
        var estimatedH: CGFloat = 0

        func bump(_ h: CGFloat) {
            estimatedH += (estimatedH > 0 ? popoverStack.spacing : 0) + h
        }

        switch pop {
        case .subtitles:
            popoverTitleLabel.stringValue = isFr ? "Sous-titres" : "Subtitles"
            let subEntries = vm.sortedSubtitleMenuEntries()
            let hasActiveSub = subEntries.contains { $0.isSelected }
            addPopoverChoice(title: isFr ? "Désactivés" : "Off", selected: vm.selectedSubKey == "off" || !hasActiveSub) { [weak self] in
                self?.vm.disableSubtitles()
            }
            bump(32)
            for entry in subEntries {
                let cleanLbl = sanitizeRowLabel(entry.displayLabel)
                addPopoverChoice(title: cleanLbl, selected: entry.isSelected) { [weak self] in
                    switch entry.source {
                    case .embedded(let tr):
                        self?.vm.selectEmbeddedSubtitle(index: tr.id)
                    case .external(let sub):
                        self?.vm.selectExternalSubtitle(sub)
                    }
                }
                bump(32)
            }
            if subEntries.isEmpty {
                addPopoverInfoNote(isFr ? "Aucun sous-titre français ou anglais disponible" : "No English or French subtitles available")
                bump(24)
            }

            addPopoverChoice(
                title: isFr ? "🔍 Rechercher sous-titres externes" : "🔍 Search External Subtitles",
                selected: false
            ) { [weak self] in
                self?.vm.requestSearchExternalSubtitles()
            }
            bump(32)

            let delaySecText = String(format: "%+.1fs", Double(vm.subDelayMs) / 1000.0)
            addPopoverSectionLabel((isFr ? "DÉCALAGE SOUS-TITRES" : "SUBTITLE DELAY") + " (\(delaySecText))")
            bump(18)
            addSegmentedRow(
                items: [
                    ("-0.5s", Int(-500)),
                    ("-0.1s", Int(-100)),
                    ("0.0s", Int(0)),
                    ("+0.1s", Int(100)),
                    ("+0.5s", Int(500)),
                ],
                isSelected: { delta in delta == 0 && self.vm.subDelayMs == 0 }
            ) { delta in
                let nextMs = (delta == 0) ? 0 : (self.vm.subDelayMs + delta)
                self.vm.updateSubtitleStyle(delayMs: nextMs)
            }
            bump(30)

            let curSp = max(12.0, min(36.0, Double(vm.subSize)))
            let sizePct = Int(((curSp / 18.0) * 100.0).rounded())
            addPopoverSectionLabel(isFr ? "TAILLE SOUS-TITRES" : "SUBTITLE SIZE")
            bump(18)
            addSegmentedRow(
                items: [
                    ("A−", Int(-2)),
                    ("\(sizePct)%", Int(0)),
                    ("A+", Int(2)),
                ],
                isSelected: { delta in delta == 0 }
            ) { delta in
                let nextSize: Float = (delta == 0)
                    ? 18.0
                    : max(12.0, min(36.0, self.vm.subSize + Float(delta)))
                self.vm.updateSubtitleStyle(size: nextSize)
            }
            bump(30)

        case .audio:
            popoverTitleLabel.stringValue = isFr ? "Pistes audio" : "Audio Tracks"
            if vm.audioTracks.isEmpty {
                addPopoverChoice(title: isFr ? "Audio par défaut" : "Default Audio", selected: true) { [weak self] in
                    self?.vm.closePopover()
                }
                bump(32)
            } else {
                for tr in vm.audioTracks {
                    addPopoverChoice(title: sanitizeRowLabel(tr.label), selected: tr.selected) { [weak self] in
                        self?.vm.selectAudioTrack(index: tr.id)
                    }
                    bump(32)
                }
            }

        case .quality:
            popoverTitleLabel.stringValue = isFr ? "Qualité" : "Quality"
            let tierOrder = ["4K", "1080p", "720p", "480p"]
            let activeFilter = vm.selectedQualityFilter.trimmingCharacters(in: .whitespacesAndNewlines)
            var foundAnyTier = false
            for tier in tierOrder {
                let matching = vm.streams.filter { $0.qualityTag.caseInsensitiveCompare(tier) == .orderedSame }
                guard !matching.isEmpty else { continue }
                foundAnyTier = true
                let countTxt = isFr
                    ? "\(matching.count) serveur\(matching.count > 1 ? "s" : "")"
                    : "\(matching.count) server\(matching.count > 1 ? "s" : "")"
                let isSel = activeFilter.caseInsensitiveCompare(tier) == .orderedSame
                addPopoverChoice(title: "\(tier)  ·  \(countTxt)", selected: isSel) { [weak self] in
                    self?.vm.selectQualityTier(tier)
                }
                bump(32)
            }
            let allTxt = isFr ? "Toutes les qualités (\(vm.streams.count))" : "All Qualities (\(vm.streams.count))"
            addPopoverChoice(title: allTxt, selected: activeFilter.isEmpty || !foundAnyTier) { [weak self] in
                self?.vm.selectQualityTier("")
            }
            bump(32)

        case .streams:
            let activeFilter = vm.selectedQualityFilter.trimmingCharacters(in: .whitespacesAndNewlines)
            let filteredStreams: [SessionStreamOption]
            if !activeFilter.isEmpty {
                let matched = vm.streams.filter { $0.qualityTag.caseInsensitiveCompare(activeFilter) == .orderedSame }
                filteredStreams = matched.isEmpty ? vm.streams : matched
            } else {
                filteredStreams = vm.streams
            }
            popoverTitleLabel.stringValue = vm.isLiveStream
                ? "Sources"
                : ((!activeFilter.isEmpty && filteredStreams.count != vm.streams.count)
                    ? (isFr ? "Serveurs · \(activeFilter)" : "Servers · \(activeFilter)")
                    : (isFr ? "Serveurs" : "Servers"))
            if filteredStreams.isEmpty {
                addPopoverInfoNote(isFr ? "Aucun autre serveur disponible." : "No alternate servers available.")
                bump(24)
            } else {
                if filteredStreams.count > 1 {
                    addPopoverChoice(title: isFr ? "⚡ Tester les serveurs automatiquement" : "⚡ Auto-Test Servers (Find Working)", selected: false) { [weak self] in
                        self?.vm.startAutoServerTest()
                    }
                    bump(32)
                }
                for (idx, st) in filteredStreams.enumerated() {
                    let cleanTitle = sanitizeRowLabel(st.title.isEmpty ? st.providerName : st.title)
                    let descHint = extractServerDetailHint(from: st)
                    var parts: [String] = []
                    if !cleanTitle.isEmpty { parts.append(cleanTitle) }
                    if !descHint.isEmpty { parts.append(descHint) }
                    var label = parts.isEmpty
                        ? (isFr ? "Serveur \(idx + 1)" : "Server \(idx + 1)")
                        : parts.joined(separator: " · ")
                    if vm.durationRejectedStreamIds.contains(st.id) && st.id != vm.currentStreamId {
                        label = "⏳ \(label) · \(isFr ? "Trop court / Cache cloud" : "Too short / Cloud caching")"
                    } else if vm.failedStreamIds.contains(st.id) && st.id != vm.currentStreamId {
                        label = "✗ \(label)"
                    }
                    addPopoverChoice(title: label, selected: st.id == vm.currentStreamId) { [weak self] in
                        self?.vm.requestStreamSwitch(st)
                    }
                    bump(32)
                }
            }

        case .episodes:
            let multiSeason = Set(vm.episodes.map(\.season)).count > 1
            popoverTitleLabel.stringValue = (!multiSeason && vm.currentSeason > 0)
                ? (isFr ? "Épisodes · Saison \(vm.currentSeason)" : "Episodes · Season \(vm.currentSeason)")
                : (isFr ? "Épisodes" : "Episodes")
            for ep in vm.episodes {
                let epCode = multiSeason
                    ? "S\(ep.season) E\(String(format: "%02d", ep.episode))"
                    : "E\(String(format: "%02d", ep.episode))"
                let epTitle = sanitizeRowLabel(ep.title)
                let isCurrent = (ep.season == vm.currentSeason && ep.episode == vm.currentEpisode)
                addPopoverChoice(title: "\(epCode) · \(epTitle)", selected: isCurrent) { [weak self] in
                    self?.vm.requestEpisodePlay(episode: ep)
                }
                bump(32)
            }

        case .watchParty:
            popoverTitleLabel.stringValue = isFr ? "Soirée cinéma" : "Watch Party"
            let roomPrefix = isFr ? "Salle :" : "Room:"
            addPopoverSectionLabel("\(roomPrefix) \(vm.wpRoomCode)")
            bump(18)
            addPopoverChoice(
                title: isFr ? "Copier le code (\(vm.wpRoomCode))" : "Copy Code (\(vm.wpRoomCode))",
                selected: false
            ) { [weak self] in
                self?.onCopyWatchPartyCode()
            }
            bump(32)
            if vm.wpIsHost {
                addPopoverChoice(
                    title: isFr ? "Autoriser les invités à mettre en pause / avancer" : "Allow guests to pause / seek",
                    selected: vm.wpAllowGuestControls
                ) { [weak self] in
                    guard let self else { return }
                    self.vm.requestWatchPartyToggleGuestControls(!self.vm.wpAllowGuestControls)
                }
                bump(32)
            }
            addPopoverChoice(
                title: vm.wpIsHost
                    ? (isFr ? "Terminer la soirée" : "End Watch Party")
                    : (isFr ? "Quitter la soirée" : "Leave Party"),
                selected: false
            ) { [weak self] in
                self?.vm.requestWatchPartyEndOrLeave()
            }
            bump(32)
            addPopoverSectionLabel(isFr ? "PARTICIPANTS (\(max(1, vm.wpParticipants.count)))" : "PARTICIPANTS (\(max(1, vm.wpParticipants.count)))")
            bump(18)
            for p in vm.wpParticipants {
                var tags: [String] = []
                if p.isHost { tags.append(isFr ? "Hôte" : "Host") }
                else if p.isGuest { tags.append(isFr ? "Invité" : "Guest") }
                if p.isBuffering { tags.append(isFr ? "Chargement…" : "Buffering…") }
                let rowTitle = tags.isEmpty ? p.name : "\(p.name) · \(tags.joined(separator: " · "))"
                addPopoverInfoNote(rowTitle)
                bump(22)
            }
        }

        popoverStack.layoutSubtreeIfNeeded()
        let fittingH = popoverStack.fittingSize.height
        let availableH = max(360, bounds.height - 175)
        let capH: CGFloat = (pop == .streams || pop == .episodes) ? min(availableH, 460) : availableH
        let finalH = min(capH, max(44, max(estimatedH, fittingH) + 12))
        popoverScrollHeightConstraint.constant = finalH
        popoverCard.needsLayout = true
        popoverCard.layoutSubtreeIfNeeded()
        popoverDocView.scroll(NSPoint(x: 0, y: 0))
        popoverScroll.reflectScrolledClipView(popoverScroll.contentView)
    }

    private func extractServerDetailHint(from st: SessionStreamOption) -> String {
        var tokens: [String] = []
        let baseLower = (st.title + " " + st.providerName).lowercased()
        let q = sanitizeRowLabel(st.qualityTag)
        if !q.isEmpty && !baseLower.contains(q.lowercased()) {
            tokens.append(q)
        }
        let specs = sanitizeRowLabel(st.codecTag)
        if !specs.isEmpty {
            for part in specs.components(separatedBy: "·").map({ $0.trimmingCharacters(in: .whitespaces) }) where !part.isEmpty {
                if !baseLower.contains(part.lowercased()) && !tokens.contains(where: { $0.caseInsensitiveCompare(part) == .orderedSame }) {
                    tokens.append(part)
                }
            }
        }
        // Extract extra release details (REMUX / BluRay / WEB-DL / Atmos / MULTI / VFF / VFQ) from description if missing
        let desc = st.description
        if !desc.isEmpty {
            let descUpper = desc.uppercased()
            let knownBadges: [(String, String)] = [
                ("REMUX", "REMUX"),
                ("BLURAY", "BluRay"),
                ("BLU-RAY", "BluRay"),
                ("WEB-DL", "WEB-DL"),
                ("WEBRIP", "WEBRip"),
                ("DOLBY VISION", "DV"),
                ("HDR10+", "HDR10+"),
                ("HDR10", "HDR10"),
                ("ATMOS", "Atmos"),
                ("TRUEHD", "TrueHD"),
                ("DTS-HD", "DTS-HD"),
                ("MULTI", "MULTI"),
                ("VFQ", "VFQ"),
                ("VFF", "VFF"),
            ]
            for (needle, badge) in knownBadges {
                if descUpper.contains(needle) &&
                    !baseLower.contains(badge.lowercased()) &&
                    !tokens.contains(where: { $0.caseInsensitiveCompare(badge) == .orderedSame }) {
                    tokens.append(badge)
                }
            }
        }
        let sz = sanitizeRowLabel(st.sizeTag)
        if !sz.isEmpty && !baseLower.contains(sz.lowercased()) {
            tokens.append(sz)
        }
        return tokens.prefix(5).joined(separator: " · ")
    }

    private func sanitizeRowLabel(_ raw: String) -> String {
        let singleLine = raw
            .replacingOccurrences(of: "\r\n", with: " · ")
            .replacingOccurrences(of: "\n", with: " · ")
            .replacingOccurrences(of: "\r", with: " · ")
            .replacingOccurrences(of: "  ", with: " ")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        return singleLine
    }

    private func addPopoverSectionLabel(_ text: String) {
        let lbl = NSTextField(labelWithString: text)
        lbl.font = NSFont.systemFont(ofSize: 10.5, weight: .semibold)
        lbl.textColor = NSColor.white.withAlphaComponent(0.55)
        popoverStack.addArrangedSubview(lbl)
    }

    private func addPopoverInfoNote(_ text: String) {
        let lbl = NSTextField(wrappingLabelWithString: text)
        lbl.font = NSFont.systemFont(ofSize: 12, weight: .regular)
        lbl.textColor = NSColor.white.withAlphaComponent(0.62)
        lbl.translatesAutoresizingMaskIntoConstraints = false
        popoverStack.addArrangedSubview(lbl)
        lbl.widthAnchor.constraint(equalTo: popoverStack.widthAnchor).isActive = true
    }

    private func addPopoverChoice(title: String, selected: Bool, onClick: @escaping () -> Void) {
        let idx = popoverClickHandlers.count
        popoverClickHandlers.append(onClick)

        let row = PopoverOptionButton(frame: .zero)
        row.isOptionSelected = selected
        let prefix = selected ? "✓  " : ""
        let para = NSMutableParagraphStyle()
        para.lineBreakMode = .byTruncatingTail
        row.attributedTitle = NSAttributedString(
            string: "  \(prefix)\(title)",
            attributes: [
                .foregroundColor: NSColor.white,
                .font: NSFont.systemFont(ofSize: 13, weight: selected ? .semibold : .regular),
                .paragraphStyle: para,
            ]
        )
        row.toolTip = title
        row.tag = idx
        row.target = self
        row.action = #selector(onPopoverItemClicked(_:))
        row.translatesAutoresizingMaskIntoConstraints = false
        row.heightAnchor.constraint(equalToConstant: 32).isActive = true
        popoverStack.addArrangedSubview(row)
        row.widthAnchor.constraint(equalTo: popoverStack.widthAnchor).isActive = true
    }

    private func addSegmentedRow<T>(items: [(String, T)], isSelected: @escaping (T) -> Bool, onSelect: @escaping (T) -> Void) {
        let row = NSStackView()
        row.orientation = .horizontal
        row.spacing = 6
        for (title, val) in items {
            let sel = isSelected(val)
            let idx = popoverClickHandlers.count
            popoverClickHandlers.append { onSelect(val) }
            let btn = NSButton(frame: .zero)
            btn.isBordered = false
            btn.alignment = .center
            btn.wantsLayer = true
            btn.layer?.cornerRadius = 11
            btn.layer?.backgroundColor = (sel ? NSColor.white : NSColor.white.withAlphaComponent(0.14)).cgColor
            btn.attributedTitle = makeCenteredButtonTitle(
                "  \(title)  ",
                color: sel ? NSColor.black : NSColor.white.withAlphaComponent(0.88),
                font: NSFont.systemFont(ofSize: 11.5, weight: .semibold)
            )
            btn.tag = idx
            btn.target = self
            btn.action = #selector(onPopoverItemClicked(_:))
            btn.heightAnchor.constraint(equalToConstant: 26).isActive = true
            row.addArrangedSubview(btn)
        }
        popoverStack.addArrangedSubview(row)
    }

    private func addColorSwatchRow(hexes: [String]) {
        let row = NSStackView()
        row.orientation = .horizontal
        row.spacing = 10
        for hex in hexes {
            let sel = vm.subColorHex.uppercased() == hex
            let idx = popoverClickHandlers.count
            popoverClickHandlers.append { [weak self] in self?.vm.updateSubtitleStyle(colorHex: hex) }
            let btn = NSButton(frame: .zero)
            btn.isBordered = false
            btn.title = ""
            btn.wantsLayer = true
            btn.layer?.cornerRadius = 11
            btn.layer?.backgroundColor = nsColorFromHex(hex).cgColor
            btn.layer?.borderWidth = sel ? 2.2 : 0.75
            btn.layer?.borderColor = (sel ? NSColor.white : NSColor.white.withAlphaComponent(0.35)).cgColor
            btn.tag = idx
            btn.target = self
            btn.action = #selector(onPopoverItemClicked(_:))
            btn.translatesAutoresizingMaskIntoConstraints = false
            btn.widthAnchor.constraint(equalToConstant: 22).isActive = true
            btn.heightAnchor.constraint(equalToConstant: 22).isActive = true
            row.addArrangedSubview(btn)
        }
        popoverStack.addArrangedSubview(row)
    }

    // MARK: - Actions

    @objc private func onBackClicked() { vm.requestBackClose() }
    @objc private func onSkipSegmentClicked() { _ = vm.skipActiveSegmentIfAvailable() }
    @objc private func onPopoverItemClicked(_ sender: NSButton) {
        let idx = sender.tag
        if idx >= 0 && idx < popoverClickHandlers.count { popoverClickHandlers[idx]() }
    }
    @objc private func onPlayPause() { vm.togglePlayPause() }
    @objc private func onBack10() { vm.seekRelative(seconds: -10) }
    @objc private func onFwd10() { vm.seekRelative(seconds: 10) }
    @objc private func onJumpToLive() { vm.jumpToLive() }
    @objc private func onMuteClick() { vm.toggleMute() }
    @objc private func onVolumeChanged() { vm.setVolume(volumeSlider.floatValue) }
    @objc private func onToggleSubs() { vm.setPopover(.subtitles) }
    @objc private func onToggleAudio() { vm.setPopover(.audio) }
    @objc private func onToggleQuality() { vm.setPopover(.quality) }
    @objc private func onToggleStreams() { vm.setPopover(.streams) }
    @objc private func onAutoTestServers() { vm.startAutoServerTest() }
    @objc private func onToggleEpisodes() { vm.setPopover(.episodes) }
    @objc private func onToggleWatchParty() { vm.setPopover(.watchParty) }
    @objc private func onWatchPartyEndOrLeave() { vm.requestWatchPartyEndOrLeave() }
    @objc private func onCopyWatchPartyCode() {
        guard !vm.wpRoomCode.isEmpty else { return }
        NSPasteboard.general.clearContents()
        NSPasteboard.general.setString(vm.wpRoomCode, forType: .string)
        let isFr = vm.config.isFrench
        wpCopyResetWork?.cancel()
        wpCopyBtn.attributedTitle = makeCenteredButtonTitle(
            isFr ? "  Copié !  " : "  Copied!  ",
            color: NSColor.systemGreen,
            font: NSFont.systemFont(ofSize: 11, weight: .bold)
        )
        let work = DispatchWorkItem { [weak self] in
            guard let self else { return }
            self.wpCopyResetWork = nil
            self.wpCopyBtn.attributedTitle = makeCenteredButtonTitle(
                isFr ? "  Copier le code  " : "  Copy Code  ",
                color: .white,
                font: NSFont.systemFont(ofSize: 11, weight: .semibold)
            )
        }
        wpCopyResetWork = work
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.0, execute: work)
    }
    @objc private func onClosePopover() { vm.closePopover() }
    @objc private func onTogglePiP() { vm.togglePiP() }
    @objc private func onToggleFs() { vm.toggleFullscreen() }
    @objc private func onSimklClicked() { if !vm.simklConfirmed { vm.confirmSimkl() } }
    @objc private func onAutoPlayNext() { vm.playNextAutoPlay() }
    @objc private func onAutoPlayCancel() { vm.cancelAutoPlay() }

    private func nsColorFromHex(_ hex: String) -> NSColor {
        let clean = hex.trimmingCharacters(in: CharacterSet(charactersIn: "#"))
        guard clean.count >= 6, let val = UInt64(clean.suffix(6), radix: 16) else { return .white }
        let r = CGFloat((val >> 16) & 0xFF) / 255.0
        let g = CGFloat((val >> 8) & 0xFF) / 255.0
        let b = CGFloat(val & 0xFF) / 255.0
        return NSColor(calibratedRed: r, green: g, blue: b, alpha: 1.0)
    }
}
