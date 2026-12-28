import Cocoa
import Foundation
import OpenGL.GL3
import QuartzCore

// MARK: - Dynamic libmpv C-ABI Loader (Zero Hard Link Dependency)

typealias MpvHandle = OpaquePointer
typealias MpvRenderContext = OpaquePointer

private let MPV_FORMAT_NONE: Int32 = 0
private let MPV_FORMAT_STRING: Int32 = 1
private let MPV_FORMAT_FLAG: Int32 = 3
private let MPV_FORMAT_INT64: Int32 = 4
private let MPV_FORMAT_DOUBLE: Int32 = 5

private let MPV_EVENT_NONE: Int32 = 0
private let MPV_EVENT_SHUTDOWN: Int32 = 1
private let MPV_EVENT_LOG_MESSAGE: Int32 = 2
private let MPV_EVENT_START_FILE: Int32 = 6
private let MPV_EVENT_END_FILE: Int32 = 7
private let MPV_EVENT_FILE_LOADED: Int32 = 8
private let MPV_EVENT_VIDEO_RECONFIG: Int32 = 17
private let MPV_EVENT_PLAYBACK_RESTART: Int32 = 21
private let MPV_EVENT_PROPERTY_CHANGE: Int32 = 22

private let MPV_END_FILE_REASON_EOF: Int32 = 0
private let MPV_END_FILE_REASON_ERROR: Int32 = 4

private let MPV_RENDER_PARAM_INVALID: Int32 = 0
private let MPV_RENDER_PARAM_API_TYPE: Int32 = 1
private let MPV_RENDER_PARAM_OPENGL_INIT_PARAMS: Int32 = 2
private let MPV_RENDER_PARAM_OPENGL_FBO: Int32 = 3
private let MPV_RENDER_PARAM_FLIP_Y: Int32 = 4

private let MPV_RENDER_UPDATE_FRAME: UInt64 = 1 << 0

struct MpvEventC {
    var event_id: Int32
    var error: Int32
    var reply_userdata: UInt64
    var data: UnsafeMutableRawPointer?
}

struct MpvEventPropertyC {
    var name: UnsafePointer<CChar>?
    var format: Int32
    var data: UnsafeMutableRawPointer?
}

struct MpvEventEndFileC {
    var reason: Int32
    var error: Int32
    var playlist_entry_id: Int64
    var playlist_insert_id: Int64
    var playlist_insert_num_entries: Int32
}

struct MpvEventLogMessageC {
    var prefix: UnsafePointer<CChar>?
    var level: UnsafePointer<CChar>?
    var text: UnsafePointer<CChar>?
    var log_level: Int32
}

struct MpvRenderParamC {
    var type: Int32
    var data: UnsafeMutableRawPointer?
}

typealias MpvGetProcAddressFn = @convention(c) (UnsafeMutableRawPointer?, UnsafePointer<CChar>?) -> UnsafeMutableRawPointer?

struct MpvOpenGLInitParamsC {
    var get_proc_address: MpvGetProcAddressFn?
    var get_proc_address_ctx: UnsafeMutableRawPointer?
}

struct MpvOpenGLFboC {
    var fbo: Int32
    var w: Int32
    var h: Int32
    var internal_format: Int32
}

typealias MpvWakeupCallbackC = @convention(c) (UnsafeMutableRawPointer?) -> Void
typealias MpvRenderUpdateCallbackC = @convention(c) (UnsafeMutableRawPointer?) -> Void

final class LibMpvAPI {
    static let shared: LibMpvAPI? = LibMpvAPI()

    private let handle: UnsafeMutableRawPointer

    let create: @convention(c) () -> MpvHandle?
    let initialize: @convention(c) (MpvHandle) -> Int32
    let terminateDestroy: @convention(c) (MpvHandle) -> Void
    let setOptionString: @convention(c) (MpvHandle, UnsafePointer<CChar>, UnsafePointer<CChar>) -> Int32
    let setProperty: @convention(c) (MpvHandle, UnsafePointer<CChar>, Int32, UnsafeMutableRawPointer) -> Int32
    let setPropertyString: @convention(c) (MpvHandle, UnsafePointer<CChar>, UnsafePointer<CChar>) -> Int32
    let getPropertyString: @convention(c) (MpvHandle, UnsafePointer<CChar>) -> UnsafeMutablePointer<CChar>?
    let observeProperty: @convention(c) (MpvHandle, UInt64, UnsafePointer<CChar>, Int32) -> Int32
    let command: @convention(c) (MpvHandle, UnsafePointer<UnsafePointer<CChar>?>) -> Int32
    let commandAsync: @convention(c) (MpvHandle, UInt64, UnsafePointer<UnsafePointer<CChar>?>) -> Int32
    let waitEvent: @convention(c) (MpvHandle, Double) -> UnsafeMutableRawPointer?
    let setWakeupCallback: @convention(c) (MpvHandle, MpvWakeupCallbackC?, UnsafeMutableRawPointer?) -> Void
    let free: @convention(c) (UnsafeMutableRawPointer?) -> Void
    let errorString: @convention(c) (Int32) -> UnsafePointer<CChar>?
    let requestLogMessages: @convention(c) (MpvHandle, UnsafePointer<CChar>) -> Int32

    let renderContextCreate: @convention(c) (UnsafeMutablePointer<MpvRenderContext?>, MpvHandle, UnsafeMutableRawPointer) -> Int32
    let renderContextSetUpdateCallback: @convention(c) (MpvRenderContext, MpvRenderUpdateCallbackC?, UnsafeMutableRawPointer?) -> Void
    let renderContextUpdate: @convention(c) (MpvRenderContext) -> UInt64
    let renderContextRender: @convention(c) (MpvRenderContext, UnsafeMutableRawPointer) -> Int32
    let renderContextReportSwap: @convention(c) (MpvRenderContext) -> Void
    let renderContextFree: @convention(c) (MpvRenderContext) -> Void

    private init?() {
        let bundleRes = Bundle.main.resourcePath
        let candidates: [String] = [
            bundleRes.map { "\($0)/libmpv.2.dylib" },
            bundleRes.map { "\($0)/libmpv.dylib" },
            "/opt/homebrew/lib/libmpv.2.dylib",
            "/opt/homebrew/lib/libmpv.dylib",
            "/usr/local/lib/libmpv.2.dylib",
            "/usr/local/lib/libmpv.dylib",
        ].compactMap { $0 }

        var opened: UnsafeMutableRawPointer?
        for path in candidates {
            if FileManager.default.fileExists(atPath: path),
               let h = dlopen(path, RTLD_NOW | RTLD_LOCAL) {
                opened = h
                break
            }
        }
        guard let h = opened else { return nil }
        self.handle = h

        func sym<T>(_ name: String) -> T? {
            guard let p = dlsym(h, name) else { return nil }
            return unsafeBitCast(p, to: T.self)
        }

        guard let c_create: @convention(c) () -> MpvHandle? = sym("mpv_create"),
              let c_init: @convention(c) (MpvHandle) -> Int32 = sym("mpv_initialize"),
              let c_term: @convention(c) (MpvHandle) -> Void = sym("mpv_terminate_destroy"),
              let c_opt: @convention(c) (MpvHandle, UnsafePointer<CChar>, UnsafePointer<CChar>) -> Int32 = sym("mpv_set_option_string"),
              let c_setProp: @convention(c) (MpvHandle, UnsafePointer<CChar>, Int32, UnsafeMutableRawPointer) -> Int32 = sym("mpv_set_property"),
              let c_setPropStr: @convention(c) (MpvHandle, UnsafePointer<CChar>, UnsafePointer<CChar>) -> Int32 = sym("mpv_set_property_string"),
              let c_getPropStr: @convention(c) (MpvHandle, UnsafePointer<CChar>) -> UnsafeMutablePointer<CChar>? = sym("mpv_get_property_string"),
              let c_obs: @convention(c) (MpvHandle, UInt64, UnsafePointer<CChar>, Int32) -> Int32 = sym("mpv_observe_property"),
              let c_cmd: @convention(c) (MpvHandle, UnsafePointer<UnsafePointer<CChar>?>) -> Int32 = sym("mpv_command"),
              let c_cmdAsync: @convention(c) (MpvHandle, UInt64, UnsafePointer<UnsafePointer<CChar>?>) -> Int32 = sym("mpv_command_async"),
              let c_wait: @convention(c) (MpvHandle, Double) -> UnsafeMutableRawPointer? = sym("mpv_wait_event"),
              let c_wake: @convention(c) (MpvHandle, MpvWakeupCallbackC?, UnsafeMutableRawPointer?) -> Void = sym("mpv_set_wakeup_callback"),
              let c_free: @convention(c) (UnsafeMutableRawPointer?) -> Void = sym("mpv_free"),
              let c_errStr: @convention(c) (Int32) -> UnsafePointer<CChar>? = sym("mpv_error_string"),
              let c_log: @convention(c) (MpvHandle, UnsafePointer<CChar>) -> Int32 = sym("mpv_request_log_messages"),
              let c_rcCreate: @convention(c) (UnsafeMutablePointer<MpvRenderContext?>, MpvHandle, UnsafeMutableRawPointer) -> Int32 = sym("mpv_render_context_create"),
              let c_rcSetCb: @convention(c) (MpvRenderContext, MpvRenderUpdateCallbackC?, UnsafeMutableRawPointer?) -> Void = sym("mpv_render_context_set_update_callback"),
              let c_rcUpdate: @convention(c) (MpvRenderContext) -> UInt64 = sym("mpv_render_context_update"),
              let c_rcRender: @convention(c) (MpvRenderContext, UnsafeMutableRawPointer) -> Int32 = sym("mpv_render_context_render"),
              let c_rcSwap: @convention(c) (MpvRenderContext) -> Void = sym("mpv_render_context_report_swap"),
              let c_rcFree: @convention(c) (MpvRenderContext) -> Void = sym("mpv_render_context_free")
        else {
            dlclose(h)
            return nil
        }

        self.create = c_create
        self.initialize = c_init
        self.terminateDestroy = c_term
        self.setOptionString = c_opt
        self.setProperty = c_setProp
        self.setPropertyString = c_setPropStr
        self.getPropertyString = c_getPropStr
        self.observeProperty = c_obs
        self.command = c_cmd
        self.commandAsync = c_cmdAsync
        self.waitEvent = c_wait
        self.setWakeupCallback = c_wake
        self.free = c_free
        self.errorString = c_errStr
        self.requestLogMessages = c_log
        self.renderContextCreate = c_rcCreate
        self.renderContextSetUpdateCallback = c_rcSetCb
        self.renderContextUpdate = c_rcUpdate
        self.renderContextRender = c_rcRender
        self.renderContextReportSwap = c_rcSwap
        self.renderContextFree = c_rcFree
    }
}

// MARK: - OpenGL Symbol Resolver for macOS CGL

private final class OpenGLSymbolLoader {
    static let shared = OpenGLSymbolLoader()
    private let glHandle: UnsafeMutableRawPointer?

    private init() {
        glHandle = dlopen("/System/Library/Frameworks/OpenGL.framework/OpenGL", RTLD_LAZY | RTLD_LOCAL)
    }

    func lookup(_ name: UnsafePointer<CChar>) -> UnsafeMutableRawPointer? {
        if let h = glHandle, let p = dlsym(h, name) { return p }
        return dlsym(UnsafeMutableRawPointer(bitPattern: -2), name) // RTLD_DEFAULT
    }
}

private func mpvGetProcAddress(_ ctx: UnsafeMutableRawPointer?, _ name: UnsafePointer<CChar>?) -> UnsafeMutableRawPointer? {
    guard let name else { return nil }
    return OpenGLSymbolLoader.shared.lookup(name)
}

private func mpvRenderUpdateTrampoline(_ ctx: UnsafeMutableRawPointer?) {
    guard let ctx else { return }
    let layer = Unmanaged<MpvOpenGLLayer>.fromOpaque(ctx).takeUnretainedValue()
    layer.scheduleFrameDraw()
}

private func mpvEventWakeupTrampoline(_ ctx: UnsafeMutableRawPointer?) {
    guard let ctx else { return }
    let engine = Unmanaged<MpvEngine>.fromOpaque(ctx).takeUnretainedValue()
    engine.signalEventLoop()
}

func mpvDiagLog(_ msg: String) {
    let ts = String(format: "%.2f", Date().timeIntervalSince1970)
    let line = "[\(ts)] \(msg)\n"
    let path = "/tmp/andromeda_player.log"
    if let data = line.data(using: .utf8) {
        if FileManager.default.fileExists(atPath: path),
           let fh = FileHandle(forWritingAtPath: path) {
            fh.seekToEndOfFile()
            fh.write(data)
            try? fh.close()
        } else {
            try? data.write(to: URL(fileURLWithPath: path))
        }
    }
}

private func redactUrlForLog(_ raw: String) -> String {
    guard let u = URL(string: raw) else { return "<invalid-url>" }
    let scheme = u.scheme ?? "file"
    let host = u.host ?? "local"
    let ext = u.pathExtension
    return ext.isEmpty ? "\(scheme)://\(host)/..." : "\(scheme)://\(host)/.../\(ext)"
}

// MARK: - Core Animation OpenGL Layer (IINA Architecture — Composites Under Liquid Glass HUD!)

final class MpvOpenGLLayer: CAOpenGLLayer {
    private let lock = NSLock()
    private var api: LibMpvAPI?
    private var mpvHandle: MpvHandle?
    private var renderCtx: MpvRenderContext?
    private var ownedCglCtx: CGLContextObj?
    private var shuttingDown = false
    private var drawQueued = false
    private var pendingRenderInit = false
    private var loggedFirstFrame = false

    var onRenderContextReady: (() -> Void)?
    var onFrameRendered: (() -> Void)?

    override init() {
        super.init()
        isAsynchronous = false
        isOpaque = true
        needsDisplayOnBoundsChange = true
        backgroundColor = NSColor.black.cgColor
    }

    override init(layer: Any) {
        super.init(layer: layer)
    }

    required init?(coder: NSCoder) { fatalError() }

    deinit {
        teardownRenderContext()
    }

    override func releaseCGLContext(_ ctx: CGLContextObj) {
        lock.lock()
        let matchesOwned = (ownedCglCtx == ctx)
        let rc = matchesOwned ? renderCtx : nil
        let curApi = matchesOwned ? api : nil
        if matchesOwned {
            renderCtx = nil
            mpvHandle = nil
            ownedCglCtx = nil
            api = nil
        }
        lock.unlock()

        if let curApi, let rc {
            curApi.renderContextSetUpdateCallback(rc, nil, nil)
            CGLLockContext(ctx)
            CGLSetCurrentContext(ctx)
            curApi.renderContextFree(rc)
            CGLSetCurrentContext(nil)
            CGLUnlockContext(ctx)
        }
        super.releaseCGLContext(ctx)
    }

    func bind(api: LibMpvAPI, mpv: MpvHandle) {
        lock.lock()
        self.api = api
        self.mpvHandle = mpv
        self.shuttingDown = false
        self.loggedFirstFrame = false
        let existingCtx = self.ownedCglCtx
        if existingCtx == nil {
            self.pendingRenderInit = true
        }
        lock.unlock()

        if let ctx = existingCtx {
            initializeRenderContextIfNeeded(cglContext: ctx)
        } else {
            DispatchQueue.main.async { [weak self] in
                self?.setNeedsDisplay()
            }
        }
    }

    override func copyCGLPixelFormat(forDisplayMask mask: UInt32) -> CGLPixelFormatObj {
        let primaryAttrs: [CGLPixelFormatAttribute] = [
            kCGLPFAOpenGLProfile, CGLPixelFormatAttribute(kCGLOGLPVersion_3_2_Core.rawValue),
            kCGLPFAAccelerated,
            kCGLPFADoubleBuffer,
            kCGLPFAColorSize, CGLPixelFormatAttribute(24),
            kCGLPFAAlphaSize, CGLPixelFormatAttribute(8),
            kCGLPFAAllowOfflineRenderers,
            kCGLPFASupportsAutomaticGraphicsSwitching,
            CGLPixelFormatAttribute(0),
        ]
        var pix: CGLPixelFormatObj?
        var npix: GLint = 0
        let err = CGLChoosePixelFormat(primaryAttrs, &pix, &npix)
        if err == kCGLNoError, let p = pix {
            return p
        }
        let fallbackAttrs: [CGLPixelFormatAttribute] = [
            kCGLPFAOpenGLProfile, CGLPixelFormatAttribute(kCGLOGLPVersion_3_2_Core.rawValue),
            kCGLPFAAccelerated,
            kCGLPFADoubleBuffer,
            CGLPixelFormatAttribute(0),
        ]
        var fallbackPix: CGLPixelFormatObj?
        CGLChoosePixelFormat(fallbackAttrs, &fallbackPix, &npix)
        if let p = fallbackPix { return p }
        return super.copyCGLPixelFormat(forDisplayMask: mask)
    }

    override func copyCGLContext(forPixelFormat pf: CGLPixelFormatObj) -> CGLContextObj {
        let ctx = super.copyCGLContext(forPixelFormat: pf)
        lock.lock()
        ownedCglCtx = ctx
        let shouldInit = (mpvHandle != nil && renderCtx == nil && !shuttingDown)
        lock.unlock()
        mpvDiagLog("copyCGLContext called (shouldInit=\(shouldInit))")
        if shouldInit {
            initializeRenderContextIfNeeded(cglContext: ctx)
        }
        return ctx
    }

    private func initializeRenderContextIfNeeded(cglContext: CGLContextObj) {
        lock.lock()
        guard !shuttingDown, renderCtx == nil, let api = self.api, let mpv = self.mpvHandle else {
            lock.unlock()
            return
        }

        CGLLockContext(cglContext)
        CGLSetCurrentContext(cglContext)

        var glInit = MpvOpenGLInitParamsC(
            get_proc_address: mpvGetProcAddress,
            get_proc_address_ctx: nil
        )
        var createdCtx: MpvRenderContext?
        let status: Int32 = "opengl".withCString { apiTypeCStr in
            withUnsafeMutablePointer(to: &glInit) { glInitPtr in
                var params: [MpvRenderParamC] = [
                    MpvRenderParamC(type: MPV_RENDER_PARAM_API_TYPE, data: UnsafeMutableRawPointer(mutating: apiTypeCStr)),
                    MpvRenderParamC(type: MPV_RENDER_PARAM_OPENGL_INIT_PARAMS, data: UnsafeMutableRawPointer(glInitPtr)),
                    MpvRenderParamC(type: MPV_RENDER_PARAM_INVALID, data: nil),
                ]
                return params.withUnsafeMutableBufferPointer { buf in
                    api.renderContextCreate(&createdCtx, mpv, buf.baseAddress!)
                }
            }
        }

        var newlyCreatedRc: MpvRenderContext?
        if status >= 0, let rc = createdCtx {
            self.renderCtx = rc
            self.pendingRenderInit = false
            newlyCreatedRc = rc
            mpvDiagLog("mpv_render_context_create OK")
        } else {
            mpvDiagLog("mpv_render_context_create FAILED status=\(status)")
            fputs("Andromeda mpv_render_context_create failed: \(status)\n", stderr)
        }

        CGLUnlockContext(cglContext)
        let readyCb = self.onRenderContextReady
        lock.unlock()

        // Register update callback OUTSIDE `lock` because libmpv may invoke it synchronously!
        if let rc = newlyCreatedRc {
            let selfPtr = Unmanaged.passUnretained(self).toOpaque()
            api.renderContextSetUpdateCallback(rc, mpvRenderUpdateTrampoline, selfPtr)
            DispatchQueue.main.async {
                readyCb?()
            }
        }
    }

    func scheduleFrameDraw() {
        lock.lock()
        if shuttingDown || drawQueued {
            lock.unlock()
            return
        }
        drawQueued = true
        lock.unlock()

        DispatchQueue.main.async { [weak self] in
            guard let self else { return }
            self.lock.lock()
            let dead = self.shuttingDown
            self.drawQueued = false
            self.lock.unlock()
            if !dead {
                self.setNeedsDisplay()
            }
        }
    }

    override func canDraw(
        inCGLContext ctx: CGLContextObj,
        pixelFormat pf: CGLPixelFormatObj,
        forLayerTime t: CFTimeInterval,
        displayTime ts: UnsafePointer<CVTimeStamp>?
    ) -> Bool {
        lock.lock()
        let ok = !shuttingDown && (renderCtx != nil || (mpvHandle != nil && pendingRenderInit))
        lock.unlock()
        return ok
    }

    override func draw(
        inCGLContext ctx: CGLContextObj,
        pixelFormat pf: CGLPixelFormatObj,
        forLayerTime t: CFTimeInterval,
        displayTime ts: UnsafePointer<CVTimeStamp>?
    ) {
        lock.lock()
        if shuttingDown {
            lock.unlock()
            super.draw(inCGLContext: ctx, pixelFormat: pf, forLayerTime: t, displayTime: ts)
            return
        }
        let needsInit = (renderCtx == nil && mpvHandle != nil)
        lock.unlock()

        if needsInit {
            initializeRenderContextIfNeeded(cglContext: ctx)
        }

        lock.lock()
        guard !shuttingDown, let api = self.api, let rc = self.renderCtx else {
            lock.unlock()
            glClearColor(0, 0, 0, 1)
            glClear(GLbitfield(GL_COLOR_BUFFER_BIT))
            super.draw(inCGLContext: ctx, pixelFormat: pf, forLayerTime: t, displayTime: ts)
            return
        }

        CGLSetCurrentContext(ctx)
        _ = api.renderContextUpdate(rc)

        // Query CAOpenGLLayer's active draw FBO and pass GL_RGBA8 so libmpv never hits INVALID_FRAMEBUFFER_OPERATION
        var fboId: GLint = 0
        glGetIntegerv(GLenum(GL_DRAW_FRAMEBUFFER_BINDING), &fboId)

        let scale = max(1.0, contentsScale)
        let w = max(1, Int32((bounds.width * scale).rounded()))
        let h = max(1, Int32((bounds.height * scale).rounded()))
        var fbo = MpvOpenGLFboC(fbo: fboId, w: w, h: h, internal_format: GL_RGBA8)
        var flipY: Int32 = 1

        let renderSt: Int32 = withUnsafeMutablePointer(to: &fbo) { fboPtr in
            withUnsafeMutablePointer(to: &flipY) { flipPtr in
                var params: [MpvRenderParamC] = [
                    MpvRenderParamC(type: MPV_RENDER_PARAM_OPENGL_FBO, data: UnsafeMutableRawPointer(fboPtr)),
                    MpvRenderParamC(type: MPV_RENDER_PARAM_FLIP_Y, data: UnsafeMutableRawPointer(flipPtr)),
                    MpvRenderParamC(type: MPV_RENDER_PARAM_INVALID, data: nil),
                ]
                return params.withUnsafeMutableBufferPointer { buf in
                    api.renderContextRender(rc, buf.baseAddress!)
                }
            }
        }

        // Re-bind CAOpenGLLayer's FBO and call super.draw() so Core Animation presents the double-buffered surface!
        glBindFramebuffer(GLenum(GL_DRAW_FRAMEBUFFER), GLuint(fboId))
        glBindFramebuffer(GLenum(GL_READ_FRAMEBUFFER), GLuint(fboId))
        super.draw(inCGLContext: ctx, pixelFormat: pf, forLayerTime: t, displayTime: ts)
        api.renderContextReportSwap(rc)

        if !loggedFirstFrame {
            loggedFirstFrame = true
            mpvDiagLog("first CAOpenGLLayer draw fbo=\(fboId) size=\(w)x\(h) status=\(renderSt)")
        }
        // Only dispatch the first-frame callback once rather than hopping to main on every video frame.
        let frameCb = onFrameRendered
        onFrameRendered = nil
        lock.unlock()

        if let cb = frameCb {
            DispatchQueue.main.async { cb() }
        }
    }

    func teardownRenderContext() {
        lock.lock()
        shuttingDown = true
        drawQueued = false
        pendingRenderInit = false
        let rc = renderCtx
        let ctx = ownedCglCtx
        let curApi = api
        renderCtx = nil
        mpvHandle = nil
        ownedCglCtx = nil
        api = nil
        onRenderContextReady = nil
        onFrameRendered = nil
        lock.unlock()

        if let curApi, let rc {
            curApi.renderContextSetUpdateCallback(rc, nil, nil)
            if let ctx {
                CGLLockContext(ctx)
                CGLSetCurrentContext(ctx)
                curApi.renderContextFree(rc)
                CGLSetCurrentContext(nil)
                CGLUnlockContext(ctx)
            } else {
                curApi.renderContextFree(rc)
            }
        }
    }
}

// MARK: - Redirect Resolver (Uses Native macOS URLSession / Apple TLS for Cloudflare/Torrentio/Comet!)

private final class RedirectResolverDelegate: NSObject, URLSessionTaskDelegate, URLSessionDataDelegate {
    var finalUrl: URL?
    var httpStatus: Int = 0
    var contentType: String = ""
    private var resolved = false
    private let onDone: (URL?, Int, String) -> Void

    init(onDone: @escaping (URL?, Int, String) -> Void) {
        self.onDone = onDone
    }

    func urlSession(
        _ session: URLSession,
        task: URLSessionTask,
        willPerformHTTPRedirection response: HTTPURLResponse,
        newRequest request: URLRequest,
        completionHandler: @escaping (URLRequest?) -> Void
    ) {
        if let loc = request.url {
            finalUrl = loc
        }
        var nextReq = request
        nextReq.setValue("bytes=0-0", forHTTPHeaderField: "Range")
        completionHandler(nextReq)
    }

    func urlSession(
        _ session: URLSession,
        dataTask: URLSessionDataTask,
        didReceive response: URLResponse,
        completionHandler: @escaping (URLSession.ResponseDisposition) -> Void
    ) {
        if let http = response as? HTTPURLResponse {
            httpStatus = http.statusCode
            contentType = http.value(forHTTPHeaderField: "Content-Type") ?? ""
            if let u = http.url { finalUrl = u }
        }
        finish()
        completionHandler(.cancel)
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
        finish()
    }

    private func finish() {
        guard !resolved else { return }
        resolved = true
        onDone(finalUrl, httpStatus, contentType)
    }
}

func resolveDirectStreamUrl(
    rawUrl: String,
    headers: [String: String],
    completion: @escaping (_ resolvedUrl: String, _ httpStatus: Int, _ contentType: String) -> Void
) {
    let low = rawUrl.lowercased()
    guard (low.hasPrefix("http://") || low.hasPrefix("https://")), let url = URL(string: rawUrl) else {
        completion(rawUrl, 200, "")
        return
    }
    var req = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 8.0)
    req.httpMethod = "GET"
    req.setValue("bytes=0-0", forHTTPHeaderField: "Range")
    req.setValue(
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15",
        forHTTPHeaderField: "User-Agent"
    )
    for (k, v) in headers {
        req.setValue(v, forHTTPHeaderField: k)
    }

    var sessionRef: URLSession?
    let delegate = RedirectResolverDelegate { finalU, status, ctype in
        let chosen = finalU?.absoluteString ?? rawUrl
        sessionRef?.invalidateAndCancel()
        sessionRef = nil
        completion(chosen, status, ctype)
    }
    let cfg = URLSessionConfiguration.ephemeral
    cfg.timeoutIntervalForRequest = 8.0
    cfg.timeoutIntervalForResource = 10.0
    let session = URLSession(configuration: cfg, delegate: delegate, delegateQueue: nil)
    sessionRef = session
    session.dataTask(with: req).resume()
}

// MARK: - High-Level Native libmpv Playback Engine

final class MpvEngine {
    static var isAvailable: Bool { LibMpvAPI.shared != nil }

    private let api: LibMpvAPI
    private var mpv: MpvHandle?
    private weak var glLayer: MpvOpenGLLayer?
    private let eventQueue = DispatchQueue(label: "dev.andromeda.mpv.events", qos: .userInitiated)
    private let stateLock = NSLock()
    private var destroyed = false
    private var pendingUrlToLoad: String?
    private var loadedUrl: String = ""
    private var renderReady = false
    private var hasFileLoaded = false
    private var lastObservedPos: Double = 0
    private var lastObservedDur: Double = 0
    private var lastObservedCacheTime: Double = 0
    private var lastObservedSeekable: Bool = false
    private var lastDispatchedPos: Double = -1
    private var isLiveProfile: Bool = false
    private var liveRecoveryTimestamps: [TimeInterval] = []
    private var lastWarnLog: String = ""
    private var preferredAudioLang: String = "en"
    private var preferredSubLang: String = "off"
    private var didAutoSelectAudioForCurrentFile: Bool = false
    private var didAutoSelectSubForCurrentFile: Bool = false
    private var dvRejectedForCurrentFile: Bool = false

    // Callbacks (always delivered on main queue)
    var onFileLoaded: (() -> Void)?
    var onUnsupportedDolbyVision: (() -> Void)?
    var onTimePosChanged: ((Double) -> Void)?
    var onDurationChanged: ((Double) -> Void)?
    var onLiveMetricsChanged: ((_ cacheEndSec: Double, _ seekable: Bool, _ detectedLive: Bool) -> Void)?
    var onPauseChanged: ((Bool) -> Void)?
    var onCaptionChanged: ((String) -> Void)?
    var onBufferingChanged: ((Bool) -> Void)?
    var onTracksUpdated: ((_ audio: [TrackOption], _ subs: [TrackOption]) -> Void)?
    var onVideoDimensions: ((Int, Int) -> Void)?
    var onPlaybackEnded: (() -> Void)?
    var onPlaybackError: ((String) -> Void)?

    init?() {
        guard let api = LibMpvAPI.shared else { return nil }
        self.api = api
    }

    deinit {
        destroy()
    }

    func attachAndStart(
        layer: MpvOpenGLLayer,
        url: String,
        headers: [String: String],
        startSec: Double,
        speed: Float,
        subSize: Float,
        subColorHex: String,
        subBgOpacity: Float,
        subOneLine: Bool = false,
        subDelayMs: Int = 0,
        subBottomMarginPct: Float = 0.08,
        preferredAudioLang: String = "en",
        preferredSubLang: String = "off",
        isLive: Bool = false
    ) -> Bool {
        self.preferredAudioLang = preferredAudioLang
        self.preferredSubLang = preferredSubLang
        self.didAutoSelectAudioForCurrentFile = false
        self.didAutoSelectSubForCurrentFile = false
        self.isLiveProfile = isLive
        self.lastObservedCacheTime = 0
        self.lastObservedSeekable = false
        self.lastDispatchedPos = -1
        self.liveRecoveryTimestamps.removeAll()
        // CRITICAL: Compose Desktop / Skiko / AWT sets macOS process locale (e.g. en_CA / fr_CA).
        // libmpv's mpv_create() returns NULL unless LC_NUMERIC is explicitly reset to "C"!
        setlocale(LC_NUMERIC, "C")
        guard let handle = api.create() else {
            let locStr = setlocale(LC_NUMERIC, nil).map { String(cString: $0) } ?? "nil"
            mpvDiagLog("FATAL: mpv_create() returned NULL (LC_NUMERIC=\(locStr))")
            return false
        }
        self.mpv = handle
        self.glLayer = layer

        // Core video/audio/network configuration (Apple Silicon hardware VideoToolbox + CoreAudio + HDR/DV tone mapping)
        setOpt("vo", "libmpv")
        setOpt("ytdl", "no")
        setOpt("hwdec-codecs", "all")
        setOpt("ao", "coreaudio")
        setOpt("audio-channels", "auto-safe")
        setOpt("keep-open", "no")
        setOpt("idle", "yes")
        setOpt("osd-level", "0")
        setOpt("input-default-bindings", "no")
        setOpt("input-vo-keyboard", "no")
        setOpt("cache", "yes")
        setOpt("network-timeout", "18")
        setOpt("tone-mapping", "auto")
        setOpt("sub-auto", "no")
        setOpt("sid", "no")
        setOpt("alang", mpvAlangOption(for: preferredAudioLang))
        setOpt("slang", "en,eng,fr,fre,fra")
        setOpt("sub-font", "Helvetica Neue")
        setOpt("sub-border-size", "2.2")
        setOpt("volume", "100")

        if isLive {
            // Dedicated Live Playback Profile (10s buffered live cushion):
            // - Joins ~3 segments behind live edge (live_start_index=-3) with a 10s readahead cushion.
            // - Uses cache-secs=20, demuxer-max-bytes=64MiB, cache-pause-wait=4 so LIVE jumps fill cleanly
            //   before resuming instead of starving ~15s later. Keeps speed locked at 1.00.
            setOpt("hwdec", "auto-safe")
            setOpt("video-sync", "audio")
            setOpt("cache-secs", "20")
            setOpt("demuxer-max-bytes", "64MiB")
            setOpt("demuxer-max-back-bytes", "64MiB")
            setOpt("demuxer-readahead-secs", "10")
            setOpt("cache-pause", "yes")
            setOpt("cache-pause-initial", "yes")
            setOpt("cache-pause-wait", "4")
            setOpt("stream-lavf-o", "reconnect=1,reconnect_streamed=1,reconnect_delay_max=3")
            setOpt("demuxer-lavf-o", "live_start_index=-3,http_persistent=1,http_multiple=1,fflags=+discardcorrupt+genpts")
            setOpt("hr-seek", "no")
            setOpt("hls-bitrate", "max")
            setOpt("initial-audio-sync", "yes")
            setOpt("speed", "1.00")
        } else {
            // VOD Movies & TV Shows Profile (intact)
            setOpt("hwdec", "videotoolbox")
            setOpt("demuxer-max-bytes", "150MiB")
            setOpt("demuxer-max-back-bytes", "50MiB")
            setOpt("demuxer-readahead-secs", "20")
            setOpt("stream-lavf-o", "reconnect=1,reconnect_streamed=1,reconnect_delay_max=4")
            setOpt("speed", String(format: "%.2f", speed))
            if startSec > 5.0 {
                setOpt("start", String(format: "+%.2f", startSec))
            }
        }

        applyNetworkHeaders(headers, useOption: true)

        let initRes = api.initialize(handle)
        guard initRes >= 0 else {
            mpvDiagLog("FATAL: mpv_initialize() failed code=\(initRes)")
            api.terminateDestroy(handle)
            self.mpv = nil
            return false
        }

        applySubtitleStyle(
            size: subSize,
            colorHex: subColorHex,
            bgOpacity: subBgOpacity,
            oneLine: subOneLine,
            delayMs: subDelayMs,
            bottomMarginPct: subBottomMarginPct
        )

        _ = api.requestLogMessages(handle, "warn")
        _ = api.observeProperty(handle, 1, "time-pos", MPV_FORMAT_DOUBLE)
        _ = api.observeProperty(handle, 2, "duration", MPV_FORMAT_DOUBLE)
        _ = api.observeProperty(handle, 3, "pause", MPV_FORMAT_FLAG)
        _ = api.observeProperty(handle, 4, "paused-for-cache", MPV_FORMAT_FLAG)
        _ = api.observeProperty(handle, 5, "core-idle", MPV_FORMAT_FLAG)
        _ = api.observeProperty(handle, 6, "track-list/count", MPV_FORMAT_INT64)
        _ = api.observeProperty(handle, 7, "dwidth", MPV_FORMAT_INT64)
        _ = api.observeProperty(handle, 8, "dheight", MPV_FORMAT_INT64)
        _ = api.observeProperty(handle, 9, "demuxer-cache-time", MPV_FORMAT_DOUBLE)
        _ = api.observeProperty(handle, 10, "seekable", MPV_FORMAT_FLAG)
        _ = api.observeProperty(handle, 11, "sub-text", MPV_FORMAT_STRING)

        let selfPtr = Unmanaged.passUnretained(self).toOpaque()
        api.setWakeupCallback(handle, mpvEventWakeupTrampoline, selfPtr)

        layer.onRenderContextReady = { [weak self] in
            self?.onLayerRenderReady()
        }
        layer.bind(api: api, mpv: handle)

        // Pass URL directly to libmpv (FFmpeg 9.1 handles HTTP 302 redirects cleanly in 1 single connection
        // without double-hitting Torrentio/Comet/TorBox rate limits or cancelling CDN slots!)
        self.loadedUrl = url
        mpvDiagLog("attachAndStart OK url=\(redactUrlForLog(url))")
        self.enqueueLoadFile(url)

        // Kick off immediate event pump
        signalEventLoop()
        return true
    }

    private func applyNetworkHeaders(_ headers: [String: String], useOption: Bool = false) {
        let defaultUA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15"
        var customUA: String?
        var headerPairs: [String] = []
        for (k, v) in headers {
            if k.lowercased() == "user-agent" {
                customUA = v
            } else {
                headerPairs.append("\(k): \(v)")
            }
        }
        let ua = customUA ?? defaultUA
        let hdrStr = headerPairs.joined(separator: ",")
        if useOption {
            setOpt("user-agent", ua)
            if !hdrStr.isEmpty { setOpt("http-header-fields", hdrStr) }
        } else {
            setPropString("user-agent", ua)
            setPropString("http-header-fields", hdrStr)
        }
    }

    /// Seamlessly loads a new server URL inside the SAME live libmpv + OpenGL layer (zero flicker!)
    func loadNewServer(url: String, headers: [String: String], startSec: Double, isLive: Bool = false) {
        stateLock.lock()
        guard !destroyed, mpv != nil else {
            stateLock.unlock()
            return
        }
        hasFileLoaded = false
        didAutoSelectAudioForCurrentFile = false
        didAutoSelectSubForCurrentFile = false
        dvRejectedForCurrentFile = false
        isLiveProfile = isLive
        lastObservedPos = 0
        lastObservedDur = 0
        lastObservedCacheTime = 0
        lastObservedSeekable = false
        lastDispatchedPos = -1
        liveRecoveryTimestamps.removeAll()
        lastWarnLog = ""
        loadedUrl = url
        stateLock.unlock()

        applyNetworkHeaders(headers)
        setPropString("start", (!isLive && startSec > 5.0) ? String(format: "+%.2f", startSec) : "none")
        setPropString("sid", "no")
        mpvDiagLog("loadNewServer url=\(redactUrlForLog(url)) startSec=\(isLive ? 0 : Int(startSec)) isLive=\(isLive)")
        sendLoadFile(url)
        setPaused(false)
    }

    func stopPlayback() {
        stateLock.lock()
        guard !destroyed, mpv != nil else {
            stateLock.unlock()
            return
        }
        hasFileLoaded = false
        lastObservedPos = 0
        lastObservedDur = 0
        lastDispatchedPos = -1
        stateLock.unlock()
        sendCommandAsync(["stop"])
    }

    func replayFromStart() {
        stateLock.lock()
        let u = loadedUrl
        let dead = destroyed
        stateLock.unlock()
        guard !dead, !u.isEmpty else { return }
        setPropString("start", "+0")
        sendLoadFile(u)
        setPaused(false)
    }

    private func onLayerRenderReady() {
        stateLock.lock()
        renderReady = true
        let pending = pendingUrlToLoad
        pendingUrlToLoad = nil
        let dead = destroyed
        stateLock.unlock()

        if !dead, let u = pending {
            sendLoadFile(u)
        }
    }

    private func enqueueLoadFile(_ url: String) {
        stateLock.lock()
        if destroyed {
            stateLock.unlock()
            return
        }
        let isReady = renderReady
        if !isReady {
            pendingUrlToLoad = url
            stateLock.unlock()
            // Safety fallback: if offscreen/headless window never triggers CAOpenGLLayer draw within 0.6s,
            // load file anyway so audio/events still initialize cleanly (and draw starts once visible).
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) { [weak self] in
                guard let self else { return }
                self.stateLock.lock()
                let stillPending = self.pendingUrlToLoad
                self.pendingUrlToLoad = nil
                let dead = self.destroyed
                self.stateLock.unlock()
                if !dead, let u = stillPending {
                    self.sendLoadFile(u)
                }
            }
            return
        }
        stateLock.unlock()
        sendLoadFile(url)
    }

    private func sendLoadFile(_ url: String) {
        sendCommandAsync(["loadfile", url, "replace"])
    }

    // MARK: - Playback Controls

    func setPaused(_ paused: Bool) {
        var flag: Int32 = paused ? 1 : 0
        setProp("pause", format: MPV_FORMAT_FLAG, ptr: &flag)
    }

    func seekAbsolute(seconds: Double) {
        sendCommandAsync(["seek", String(format: "%.3f", max(0, seconds)), "absolute"])
    }

    func seekKeyframe(seconds: Double) {
        sendCommandAsync(["seek", String(format: "%.3f", max(0, seconds)), "absolute+keyframes"])
    }

    /// Smoothly jumps back to the locked 10s buffered live target (liveEdge - 10s, NEVER raw tail).
    /// Reloads cleanly if non-seekable and locks speed to 1.00 so catch-up never starves the cushion.
    func jumpToSafeLiveEdge() {
        stateLock.lock()
        let dead = destroyed
        let h = mpv
        let u = loadedUrl
        let seekable = lastObservedSeekable
        let cachedEnd = lastObservedCacheTime
        let dur = lastObservedDur
        let pos = lastObservedPos
        stateLock.unlock()
        guard !dead else { return }

        var liveHead = max(cachedEnd, dur, pos)
        if let h, let rawCache = getPropString(handle: h, "demuxer-cache-time"), let d = Double(rawCache), d.isFinite {
            liveHead = max(liveHead, d)
        }
        setSpeed(1.0)
        if seekable && liveHead > 13.0 {
            let safeTarget = max(0.0, liveHead - 10.0)
            seekKeyframe(seconds: safeTarget)
            setPaused(false)
        } else if !u.isEmpty {
            // Re-open stream so FFmpeg HLS demuxer joins cleanly at live_start_index=-3
            setPropString("start", "none")
            sendLoadFile(u)
            setPaused(false)
        }
    }

    func setSpeed(_ speed: Float) {
        var val = Double(speed)
        setProp("speed", format: MPV_FORMAT_DOUBLE, ptr: &val)
    }

    func setVolume(_ volume01: Float) {
        var val = Double(max(0, min(1, volume01)) * 100.0)
        setProp("volume", format: MPV_FORMAT_DOUBLE, ptr: &val)
    }

    func setMuted(_ muted: Bool) {
        var flag: Int32 = muted ? 1 : 0
        setProp("mute", format: MPV_FORMAT_FLAG, ptr: &flag)
    }

    func selectAudioTrack(id: Int) {
        setPropString("aid", "\(id)")
    }

    func disableSubtitles() {
        setPropString("sid", "no")
    }

    func selectEmbeddedSubtitle(id: Int) {
        setPropString("sid", "\(id)")
    }

    func applySubtitleStyle(
        size: Float,
        colorHex: String,
        bgOpacity: Float,
        oneLine: Bool = false,
        delayMs: Int = 0,
        bottomMarginPct: Float = 0.08
    ) {
        // Map Andromeda's 12..36sp stepped slider cleanly to BOTH sub-font-size (SRT/VTT)
        // and sub-scale (ASS/PGS/VobSub) so every server scales consistently and can go truly small.
        let clampedSize = max(12.0, min(36.0, Double(size)))
        let mpvSize = max(18, min(68, Int((clampedSize * 1.75).rounded())))
        setPropString("sub-font-size", "\(mpvSize)")
        let cleanHex = colorHex.trimmingCharacters(in: CharacterSet(charactersIn: "#"))
        if cleanHex.count == 6 {
            setPropString("sub-color", "#FF\(cleanHex)")
        }
        let alphaByte = Int((max(0, min(1, bgOpacity)) * 255.0).rounded())
        setPropString("sub-back-color", String(format: "#%02X000000", alphaByte))
        setPropString("sub-delay", String(format: "%.2f", Double(delayMs) / 1000.0))
        // Always anchor subtitles at the bottom of the screen and strip embedded {\an8}/{\pos(...)}
        // tags so captions never jump to the top of the frame.
        let subPos = max(76, min(98, 100 - Int((bottomMarginPct * 100.0).rounded())))
        setPropString("sub-align-y", "bottom")
        setPropString("sub-pos", "\(subPos)")
        setPropString("sub-ass-override", "strip")
        let baseScale = clampedSize / 24.0
        let finalScale = max(0.48, min(1.50, oneLine ? baseScale * 0.90 : baseScale))
        setPropString("sub-scale", String(format: "%.2f", finalScale))
        setPropString("sub-margin-x", oneLine ? "14" : "40")
    }

    // MARK: - Event Loop

    func signalEventLoop() {
        eventQueue.async { [weak self] in
            self?.drainEvents()
        }
    }

    private func drainEvents() {
        while true {
            stateLock.lock()
            let dead = destroyed
            let handle = mpv
            stateLock.unlock()
            if dead || handle == nil { return }

            guard let rawEvPtr = api.waitEvent(handle!, 0) else { return }
            let ev = rawEvPtr.assumingMemoryBound(to: MpvEventC.self).pointee
            if ev.event_id == MPV_EVENT_NONE { return }
            if ev.event_id == MPV_EVENT_SHUTDOWN { return }

            switch ev.event_id {
            case MPV_EVENT_LOG_MESSAGE:
                if let ptr = ev.data?.assumingMemoryBound(to: MpvEventLogMessageC.self) {
                    let lvl = ptr.pointee.level.map { String(cString: $0) } ?? ""
                    let txt = ptr.pointee.text.map { String(cString: $0) }.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) } ?? ""
                    if !txt.isEmpty && (lvl == "error" || lvl == "fatal") {
                        stateLock.lock()
                        // FFmpeg can include the entire signed URL and request headers in errors.
                        let code = txt.range(of: #"\b[45][0-9]{2}\b"#, options: .regularExpression)
                            .map { String(txt[$0]) }
                        lastWarnLog = code.map { "HTTP " + $0 } ?? "Media request failed"
                        stateLock.unlock()
                        mpvDiagLog("[IP] native=error status=" + (code ?? "unknown"))
                    }
                }

            case MPV_EVENT_FILE_LOADED:
                stateLock.lock()
                hasFileLoaded = true
                stateLock.unlock()
                let opened = getPropString(handle: handle!, "stream-open-filename") ?? ""
                let route = URL(string: opened)
                let isWorker = route?.scheme == "https" &&
                    route?.host == "andromeda-cloud.andromeda-cinema.workers.dev" &&
                    route?.path == "/proxy/torbox/stream"
                let label = isWorker ? "worker" : (opened.isEmpty ? "unknown" : "other")
                mpvDiagLog("[IP] native=loaded route=" + label)
                fputs("[IP] native=loaded route=" + label + "\n", stderr)
                refreshTracks(handle: handle!)
                refreshVideoSize(handle: handle!)
                checkDolbyVisionProfile5(handle: handle!)
                DispatchQueue.main.async { [weak self] in
                    self?.onFileLoaded?()
                }

            case MPV_EVENT_PLAYBACK_RESTART:
                DispatchQueue.main.async { [weak self] in
                    self?.onBufferingChanged?(false)
                }

            case MPV_EVENT_VIDEO_RECONFIG:
                refreshVideoSize(handle: handle!)
                checkDolbyVisionProfile5(handle: handle!)

            case MPV_EVENT_END_FILE:
                if let ptr = ev.data?.assumingMemoryBound(to: MpvEventEndFileC.self) {
                    let reason = ptr.pointee.reason
                    let errCode = ptr.pointee.error
                    stateLock.lock()
                    let loaded = hasFileLoaded
                    let pos = lastObservedPos
                    let dur = lastObservedDur
                    let detail = lastWarnLog
                    let live = isLiveProfile
                    let urlNow = loadedUrl
                    var shouldAutoRecoverLive = false
                    if live && loaded && !urlNow.isEmpty && (reason == MPV_END_FILE_REASON_EOF || reason == MPV_END_FILE_REASON_ERROR) {
                        let now = Date().timeIntervalSince1970
                        liveRecoveryTimestamps = liveRecoveryTimestamps.filter { now - $0 <= 20.0 }
                        if liveRecoveryTimestamps.count < 3 {
                            liveRecoveryTimestamps.append(now)
                            shouldAutoRecoverLive = true
                        }
                    }
                    stateLock.unlock()
                    mpvDiagLog("MPV_EVENT_END_FILE reason=\(reason) err=\(errCode) loaded=\(loaded) pos=\(pos) dur=\(dur) live=\(live)")
                    if shouldAutoRecoverLive {
                        mpvDiagLog("Live stream discontinuity/EOF — auto-rejoining safe live edge")
                        DispatchQueue.main.async { [weak self] in
                            self?.onBufferingChanged?(true)
                        }
                        DispatchQueue.main.asyncAfter(deadline: .now() + 0.9) { [weak self] in
                            guard let self else { return }
                            self.stateLock.lock()
                            let stillAlive = !self.destroyed && self.loadedUrl == urlNow
                            self.stateLock.unlock()
                            if stillAlive {
                                self.setPropString("start", "none")
                                self.sendLoadFile(urlNow)
                                self.setPaused(false)
                            }
                        }
                        break
                    }
                    // Ignore MPV_END_FILE_REASON_STOP (2) & QUIT (3) fired when loadNewServer replaces the active file!
                    if reason == MPV_END_FILE_REASON_EOF {
                        if !loaded || (dur <= 0 && pos < 2.0) {
                            let msg = "Server closed or returned an empty stream."
                            DispatchQueue.main.async { [weak self] in self?.onPlaybackError?(msg) }
                        } else {
                            DispatchQueue.main.async { [weak self] in self?.onPlaybackEnded?() }
                        }
                    } else if reason == MPV_END_FILE_REASON_ERROR {
                        let baseErr = api.errorString(errCode).map { String(cString: $0) } ?? "Failed to open stream"
                        let msg = detail.isEmpty
                            ? "Server could not be opened (\(baseErr))."
                            : "\(baseErr): \(detail)"
                        DispatchQueue.main.async { [weak self] in
                            self?.onPlaybackError?(msg)
                        }
                    }
                }

            case MPV_EVENT_PROPERTY_CHANGE:
                guard let propPtr = ev.data?.assumingMemoryBound(to: MpvEventPropertyC.self) else { break }
                let prop = propPtr.pointee
                let propName = prop.name.map { String(cString: $0) } ?? ""

                switch propName {
                case "time-pos":
                    if prop.format == MPV_FORMAT_DOUBLE, let d = prop.data?.assumingMemoryBound(to: Double.self).pointee, d.isFinite {
                        let pos = max(0, d)
                        stateLock.lock()
                        lastObservedPos = pos
                        // Throttle UI dispatches to ~4Hz (every 0.25s) instead of 60Hz to avoid main-thread jank
                        let shouldDispatch = (lastDispatchedPos < 0) || (abs(pos - lastDispatchedPos) >= 0.25)
                        if shouldDispatch { lastDispatchedPos = pos }
                        let cacheEnd = max(lastObservedCacheTime, lastObservedDur)
                        let seekable = lastObservedSeekable
                        // Strictly explicit live profile only — never treat VOD with transient duration == 0 as live
                        let detectedLive = isLiveProfile
                        stateLock.unlock()
                        if shouldDispatch {
                            DispatchQueue.main.async { [weak self] in
                                self?.onTimePosChanged?(pos)
                                if detectedLive {
                                    self?.onLiveMetricsChanged?(cacheEnd, seekable, detectedLive)
                                }
                            }
                        }
                    }
                case "duration":
                    if prop.format == MPV_FORMAT_DOUBLE, let d = prop.data?.assumingMemoryBound(to: Double.self).pointee, d.isFinite && d > 0 {
                        stateLock.lock()
                        lastObservedDur = d
                        let cacheEnd = max(lastObservedCacheTime, d)
                        let seekable = lastObservedSeekable
                        let live = isLiveProfile
                        stateLock.unlock()
                        DispatchQueue.main.async { [weak self] in
                            self?.onDurationChanged?(d)
                            if live {
                                self?.onLiveMetricsChanged?(cacheEnd, seekable, true)
                            }
                        }
                    }
                case "demuxer-cache-time":
                    if prop.format == MPV_FORMAT_DOUBLE, let d = prop.data?.assumingMemoryBound(to: Double.self).pointee, d.isFinite && d > 0 {
                        stateLock.lock()
                        lastObservedCacheTime = d
                        let cacheEnd = max(d, lastObservedDur)
                        let seekable = lastObservedSeekable
                        // Strictly explicit live profile only — never treat VOD with transient duration == 0 as live
                        let detectedLive = isLiveProfile
                        stateLock.unlock()
                        if detectedLive {
                            DispatchQueue.main.async { [weak self] in
                                self?.onLiveMetricsChanged?(cacheEnd, seekable, detectedLive)
                            }
                        }
                    }
                case "seekable":
                    if prop.format == MPV_FORMAT_FLAG, let f = prop.data?.assumingMemoryBound(to: Int32.self).pointee {
                        let seekable = (f != 0)
                        stateLock.lock()
                        lastObservedSeekable = seekable
                        let cacheEnd = max(lastObservedCacheTime, lastObservedDur)
                        let live = isLiveProfile
                        stateLock.unlock()
                        if live {
                            DispatchQueue.main.async { [weak self] in
                                self?.onLiveMetricsChanged?(cacheEnd, seekable, true)
                            }
                        }
                    }
                case "sub-text":
                    let text = prop.format == MPV_FORMAT_STRING
                        ? prop.data?.assumingMemoryBound(to: UnsafePointer<CChar>?.self).pointee.map { String(cString: $0) } ?? ""
                        : ""
                    DispatchQueue.main.async { [weak self] in self?.onCaptionChanged?(text) }
                case "pause":
                    if prop.format == MPV_FORMAT_FLAG, let f = prop.data?.assumingMemoryBound(to: Int32.self).pointee {
                        DispatchQueue.main.async { [weak self] in self?.onPauseChanged?(f != 0) }
                    }
                case "paused-for-cache":
                    if prop.format == MPV_FORMAT_FLAG, let f = prop.data?.assumingMemoryBound(to: Int32.self).pointee {
                        DispatchQueue.main.async { [weak self] in self?.onBufferingChanged?(f != 0) }
                    }
                case "track-list/count":
                    refreshTracks(handle: handle!)
                case "dwidth", "dheight":
                    refreshVideoSize(handle: handle!)
                default:
                    break
                }

            default:
                break
            }
        }
    }

    private func checkDolbyVisionProfile5(handle: MpvHandle) {
        let matrix = (getPropString(handle: handle, "video-params/colormatrix") ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased()
        guard matrix == "dolbyvision" else { return }
        stateLock.lock()
        let alreadyRejected = dvRejectedForCurrentFile
        dvRejectedForCurrentFile = true
        stateLock.unlock()
        guard !alreadyRejected else { return }
        mpvDiagLog("Detected Dolby Vision Profile 5 (colormatrix=dolbyvision) in vo=libmpv — triggering failover")
        DispatchQueue.main.async { [weak self] in
            self?.onUnsupportedDolbyVision?()
        }
    }

    private func refreshVideoSize(handle: MpvHandle) {
        let wStr = getPropString(handle: handle, "dwidth")
        let hStr = getPropString(handle: handle, "dheight")
        if let w = Int(wStr ?? ""), let h = Int(hStr ?? ""), w > 0 && h > 0 {
            DispatchQueue.main.async { [weak self] in
                self?.onVideoDimensions?(w, h)
            }
        }
    }

    private func refreshTracks(handle: MpvHandle) {
        guard let rawJson = getPropString(handle: handle, "track-list"),
              let data = rawJson.data(using: .utf8),
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else {
            return
        }

        struct MpvAudioCandidate {
            let id: Int
            let selected: Bool
            let label: String
            let classified: ClassifiedAudioTrack?
            let order: Int
        }

        struct MpvSubCandidate {
            let id: Int
            let selected: Bool
            let classified: ClassifiedSubtitle
            let order: Int
        }

        var rawAudioCandidates: [MpvAudioCandidate] = []
        var audioOrder = 0
        var subCandidates: [MpvSubCandidate] = []
        var subOrder = 0
        var hasDisallowedSelectedSub = false

        for tr in arr {
            guard let tType = tr["type"] as? String,
                  let tId = (tr["id"] as? NSNumber)?.intValue else { continue }
            let selected = (tr["selected"] as? Bool) ?? false
            let lang = (tr["lang"] as? String) ?? ""
            let title = (tr["title"] as? String) ?? ""
            let codec = (tr["codec"] as? String) ?? ""
            let forced = (tr["forced"] as? Bool) ?? false
            let hearingImpaired = (tr["hearing-impaired"] as? Bool) ?? false
            let channels = (tr["demux-channel-count"] as? NSNumber)?.intValue ?? 0

            let niceLang = mpvFriendlyLanguage(lang)
            if tType == "audio" {
                let classified = classifyAudioTrack(language: lang, label: nil, title: title)
                let chLabel: String = {
                    switch channels {
                    case 1: return "Mono"
                    case 2: return "2.0"
                    case 6: return "5.1"
                    case 8: return "7.1"
                    default: return channels > 0 ? "\(channels)ch" : ""
                    }
                }()
                let baseName: String
                if !title.isEmpty {
                    let clsPrefix = classified?.cleanLanguageLabel ?? niceLang
                    baseName = (clsPrefix.isEmpty || title.lowercased().contains(clsPrefix.lowercased()) ||
                        title.lowercased().contains("french") || title.lowercased().contains("français") ||
                        title.lowercased().contains("english"))
                        ? title
                        : "\(clsPrefix) · \(title)"
                } else if let cls = classified {
                    baseName = cls.cleanLanguageLabel
                } else {
                    baseName = !niceLang.isEmpty ? niceLang : "Audio Track \(tId)"
                }
                let meta = [codec.uppercased(), chLabel].filter { !$0.isEmpty }.joined(separator: " ")
                let full = meta.isEmpty ? baseName : "\(baseName) (\(meta))"
                rawAudioCandidates.append(
                    MpvAudioCandidate(
                        id: tId,
                        selected: selected,
                        label: full,
                        classified: classified,
                        order: audioOrder
                    )
                )
                audioOrder += 1
            } else if tType == "sub" {
                let external = (tr["external"] as? Bool) ?? false
                if external { continue }
                guard let classified = classifySubtitleTrack(
                    language: lang,
                    label: nil,
                    title: title,
                    isForcedFlag: forced,
                    isSdhFlag: hearingImpaired
                ) else {
                    if selected { hasDisallowedSelectedSub = true }
                    continue
                }
                subCandidates.append(
                    MpvSubCandidate(
                        id: tId,
                        selected: selected,
                        classified: classified,
                        order: subOrder
                    )
                )
                subOrder += 1
            }
        }

        if hasDisallowedSelectedSub {
            // Never allow mpv to keep a non-English / non-French subtitle track enabled.
            setPropString("sid", "no")
        }

        // Strict EN / FR audio track filter (graceful fallback to default/selected track if zero EN/FR tracks exist)
        let preferFrench = isFrenchAudioPreference(preferredAudioLang)
        let allowedAudio = rawAudioCandidates
            .filter { $0.classified != nil }
            .sorted { a, b in
                let ra = audioTrackSortRank(a.classified!, preferFrench: preferFrench)
                let rb = audioTrackSortRank(b.classified!, preferFrench: preferFrench)
                if ra != rb { return ra < rb }
                return a.order < b.order
            }

        var autoPickedId: Int? = nil
        stateLock.lock()
        let shouldAutoPick = !didAutoSelectAudioForCurrentFile && !allowedAudio.isEmpty
        if shouldAutoPick {
            didAutoSelectAudioForCurrentFile = true
        }
        stateLock.unlock()

        if shouldAutoPick {
            let desiredLang: AllowedAudioLanguage = preferFrench ? .french : .english
            if let best = allowedAudio.first(where: { $0.classified?.language == desiredLang }) {
                if !best.selected {
                    setPropString("aid", "\(best.id)")
                }
                autoPickedId = best.id
            }
        }

        let audioOut: [TrackOption]
        if !allowedAudio.isEmpty {
            audioOut = allowedAudio.map { cand in
                let isSel = autoPickedId != nil ? (cand.id == autoPickedId) : cand.selected
                return TrackOption(id: cand.id, label: cand.label, selected: isSel)
            }
        } else if let fallback = rawAudioCandidates.first(where: { $0.selected }) ?? rawAudioCandidates.first {
            audioOut = [TrackOption(id: fallback.id, label: fallback.label, selected: true)]
        } else {
            audioOut = []
        }

        let sortedSubs = subCandidates.sorted { a, b in
            if a.classified.language.sortRank != b.classified.language.sortRank {
                return a.classified.language.sortRank < b.classified.language.sortRank
            }
            if a.classified.variantSortRank != b.classified.variantSortRank {
                return a.classified.variantSortRank < b.classified.variantSortRank
            }
            if a.classified.subSortRank != b.classified.subSortRank {
                return a.classified.subSortRank < b.classified.subSortRank
            }
            return a.order < b.order
        }
        let subLabels = formatDisambiguatedSubtitleLabels(sortedSubs.map { ($0.classified, false) })

        var autoPickedSubId: Int? = nil
        stateLock.lock()
        let shouldAutoPickSub = !didAutoSelectSubForCurrentFile && !sortedSubs.isEmpty
        if shouldAutoPickSub {
            didAutoSelectSubForCurrentFile = true
        }
        stateLock.unlock()

        var forceSubOff = false
        if shouldAutoPickSub {
            if isLiveProfile {
                setPropString("sid", "no")
                forceSubOff = true
            } else if let bestSub = pickStartupSubtitleTrack(
                tracks: sortedSubs,
                preferredSubLang: preferredSubLang,
                preferredAudioOrAppLang: preferredAudioLang,
                languageOf: { $0.classified.language.canonicalCode },
                labelOf: { $0.classified.cleanLabel },
                isForcedFlagOf: { $0.classified.isForced },
                isSdhFlagOf: { $0.classified.isSdh },
                isExternalOf: { _ in false }
            ) {
                if !bestSub.selected {
                    setPropString("sid", "\(bestSub.id)")
                }
                autoPickedSubId = bestSub.id
            } else {
                // No forced track or explicit off -> disable any MKV default track auto-enabled by mpv
                setPropString("sid", "no")
                forceSubOff = true
            }
        }

        let subOut: [TrackOption] = sortedSubs.enumerated().map { idx, cand in
            let isSel = forceSubOff ? false : (autoPickedSubId != nil ? (cand.id == autoPickedSubId) : cand.selected)
            return TrackOption(
                id: cand.id,
                label: subLabels[idx],
                selected: isSel,
                subtitleClass: cand.classified
            )
        }

        DispatchQueue.main.async { [weak self] in
            self?.onTracksUpdated?(audioOut, subOut)
        }
    }

    // MARK: - Low-Level Property / Command Wrappers

    private func setOpt(_ name: String, _ value: String) {
        guard let h = mpv else { return }
        _ = api.setOptionString(h, name, value)
    }

    private func setProp(_ name: String, format: Int32, ptr: UnsafeMutableRawPointer) {
        stateLock.lock()
        let dead = destroyed
        let h = mpv
        stateLock.unlock()
        guard !dead, let h else { return }
        _ = api.setProperty(h, name, format, ptr)
    }

    private func setPropString(_ name: String, _ value: String) {
        stateLock.lock()
        let dead = destroyed
        let h = mpv
        stateLock.unlock()
        guard !dead, let h else { return }
        _ = api.setPropertyString(h, name, value)
    }

    private func getPropString(handle: MpvHandle, _ name: String) -> String? {
        guard let ptr = api.getPropertyString(handle, name) else { return nil }
        let str = String(cString: ptr)
        api.free(ptr)
        return str
    }

    private func sendCommandAsync(_ args: [String]) {
        stateLock.lock()
        let dead = destroyed
        let h = mpv
        stateLock.unlock()
        guard !dead, let h else { return }
        let cStrings = args.map { strdup($0) }
        var ptrs: [UnsafePointer<CChar>?] = cStrings.map { $0.map { UnsafePointer($0) } }
        ptrs.append(nil)
        ptrs.withUnsafeBufferPointer { buf in
            _ = api.commandAsync(h, 0, buf.baseAddress!)
        }
        cStrings.forEach { if let p = $0 { Darwin.free(p) } }
    }

    func destroy() {
        stateLock.lock()
        if destroyed {
            stateLock.unlock()
            return
        }
        destroyed = true
        let handle = mpv
        mpv = nil
        let layer = glLayer
        glLayer = nil
        pendingUrlToLoad = nil
        loadedUrl = ""
        liveRecoveryTimestamps.removeAll()
        onFileLoaded = nil
        onTimePosChanged = nil
        onDurationChanged = nil
        onLiveMetricsChanged = nil
        onPauseChanged = nil
        onCaptionChanged = nil
        onBufferingChanged = nil
        onTracksUpdated = nil
        onVideoDimensions = nil
        onPlaybackEnded = nil
        onPlaybackError = nil
        stateLock.unlock()

        // 1. Always free mpv_render_context BEFORE mpv_terminate_destroy (libmpv lifecycle requirement!)
        layer?.teardownRenderContext()

        // 2. Detach wakeup callback and serialize mpv_terminate_destroy onto eventQueue so drainEvents()
        //    is guaranteed completely finished before libmpv tears down its handle.
        if let handle {
            api.setWakeupCallback(handle, nil, nil)
            let apiRef = self.api
            let keepAlive = self
            eventQueue.async {
                apiRef.terminateDestroy(handle)
                _ = keepAlive
            }
        }
    }
}

private func mpvFriendlyLanguage(_ raw: String) -> String {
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
    if let localized = Locale(identifier: "en_US").localizedString(forLanguageCode: clean), !localized.isEmpty {
        return localized.capitalized
    }
    return clean.uppercased()
}
