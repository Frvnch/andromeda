import Foundation

final class LocalHlsServer {
    private var listenSocket: Int32 = -1
    private var running = false
    private let rootDir: URL
    private let queue = DispatchQueue(label: "dev.andromeda.hls.server", attributes: .concurrent)
    private(set) var port: UInt16 = 0

    init(rootDir: URL) {
        self.rootDir = rootDir
    }

    func start() -> UInt16? {
        listenSocket = socket(AF_INET, SOCK_STREAM, 0)
        guard listenSocket >= 0 else { return nil }
        var yes: Int32 = 1
        setsockopt(listenSocket, SOL_SOCKET, SO_REUSEADDR, &yes, socklen_t(MemoryLayout<Int32>.size))
        setsockopt(listenSocket, SOL_SOCKET, SO_NOSIGPIPE, &yes, socklen_t(MemoryLayout<Int32>.size))

        var addr = sockaddr_in()
        addr.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
        addr.sin_family = sa_family_t(AF_INET)
        addr.sin_port = 0
        addr.sin_addr = in_addr(s_addr: inet_addr("127.0.0.1"))

        let bindRes = withUnsafePointer(to: &addr) {
            $0.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                bind(listenSocket, $0, socklen_t(MemoryLayout<sockaddr_in>.size))
            }
        }
        guard bindRes == 0, listen(listenSocket, 32) == 0 else {
            close(listenSocket)
            listenSocket = -1
            return nil
        }

        var boundAddr = sockaddr_in()
        var len = socklen_t(MemoryLayout<sockaddr_in>.size)
        withUnsafeMutablePointer(to: &boundAddr) {
            $0.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                getsockname(listenSocket, $0, &len)
            }
        }
        self.port = UInt16(bigEndian: boundAddr.sin_port)
        self.running = true

        queue.async { [weak self] in
            guard let self else { return }
            while self.running {
                let client = accept(self.listenSocket, nil, nil)
                if client < 0 { break }
                var noSigPipe: Int32 = 1
                setsockopt(client, SOL_SOCKET, SO_NOSIGPIPE, &noSigPipe, socklen_t(MemoryLayout<Int32>.size))
                self.queue.async {
                    self.handleClient(fd: client)
                }
            }
        }
        return self.port
    }

    private func handleClient(fd: Int32) {
        defer { close(fd) }
        var buf = [UInt8](repeating: 0, count: 8192)
        let n = recv(fd, &buf, buf.count, 0)
        guard n > 0 else { return }
        let reqStr = String(bytes: buf[0..<n], encoding: .utf8) ?? ""
        let lines = reqStr.components(separatedBy: "\r\n")
        let firstLine = lines.first ?? ""
        let parts = firstLine.components(separatedBy: " ")
        let method = parts.first?.uppercased() ?? "GET"
        let rawPath = parts.count >= 2 ? parts[1] : "/index.m3u8"
        let cleanName = rawPath.components(separatedBy: "?").first?
            .trimmingCharacters(in: CharacterSet(charactersIn: "/")) ?? "index.m3u8"
        let safeName = URL(fileURLWithPath: cleanName).lastPathComponent
        let fileUrl = rootDir.appendingPathComponent(safeName)

        var data: Data? = try? Data(contentsOf: fileUrl)
        if data == nil {
            // Brief retry in case ffmpeg is atomically finalizing a freshly requested segment
            for _ in 0..<8 {
                if !running { return }
                Thread.sleep(forTimeInterval: 0.12)
                if let loaded = try? Data(contentsOf: fileUrl), !loaded.isEmpty {
                    data = loaded
                    break
                }
            }
        }

        guard let fullData = data else {
            let notFound = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            sendString(fd: fd, text: notFound)
            return
        }

        let mime = mimeType(for: safeName)
        let total = fullData.count

        // Parse optional HTTP Range header (AVPlayer uses byte-range requests on fMP4 init.mp4/.m4s)
        var rangeStart = 0
        var rangeEnd = max(0, total - 1)
        var isPartial = false
        if let rangeLine = lines.first(where: { $0.lowercased().hasPrefix("range:") }),
           let bytesPart = rangeLine.components(separatedBy: "bytes=").last?.trimmingCharacters(in: .whitespaces),
           total > 0 {
            let bounds = bytesPart.components(separatedBy: "-")
            if bounds.count == 2 {
                let s = Int(bounds[0].trimmingCharacters(in: .whitespaces))
                let e = Int(bounds[1].trimmingCharacters(in: .whitespaces))
                if let sVal = s {
                    rangeStart = max(0, min(total - 1, sVal))
                    rangeEnd = e != nil ? max(rangeStart, min(total - 1, e!)) : (total - 1)
                    isPartial = true
                } else if let suffixLen = e, suffixLen > 0 {
                    rangeStart = max(0, total - suffixLen)
                    rangeEnd = total - 1
                    isPartial = true
                }
            }
        }

        let sliceData = (isPartial && total > 0) ? fullData.subdata(in: rangeStart..<(rangeEnd + 1)) : fullData
        let isPlaylist = safeName.lowercased().hasSuffix(".m3u8")
        let cacheHeader = isPlaylist
            ? "Cache-Control: no-store, no-cache, must-revalidate\r\nPragma: no-cache\r\n"
            : "Cache-Control: no-store\r\n"
        var header: String
        if isPartial && total > 0 {
            header = "HTTP/1.1 206 Partial Content\r\n" +
                "Content-Type: \(mime)\r\n" +
                "Accept-Ranges: bytes\r\n" +
                "Content-Range: bytes \(rangeStart)-\(rangeEnd)/\(total)\r\n" +
                "Content-Length: \(sliceData.count)\r\n" +
                cacheHeader +
                "Connection: close\r\n\r\n"
        } else {
            header = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: \(mime)\r\n" +
                "Accept-Ranges: bytes\r\n" +
                "Content-Length: \(sliceData.count)\r\n" +
                cacheHeader +
                "Connection: close\r\n\r\n"
        }

        sendString(fd: fd, text: header)
        if method != "HEAD" {
            sendData(fd: fd, data: sliceData)
        }
    }

    private func mimeType(for filename: String) -> String {
        let lower = filename.lowercased()
        if lower.hasSuffix(".m3u8") { return "application/vnd.apple.mpegurl" }
        if lower.hasSuffix(".m4s") || lower.hasSuffix(".mp4") { return "video/mp4" }
        if lower.hasSuffix(".vtt") { return "text/vtt; charset=utf-8" }
        return "video/mp2t"
    }

    private func sendString(fd: Int32, text: String) {
        text.withCString { ptr in
            var sent = 0
            let len = strlen(ptr)
            while sent < len {
                let w = send(fd, ptr.advanced(by: sent), len - sent, 0)
                if w <= 0 { break }
                sent += w
            }
        }
    }

    private func sendData(fd: Int32, data: Data) {
        data.withUnsafeBytes { rawBuf in
            guard let ptr = rawBuf.baseAddress else { return }
            var sent = 0
            while sent < data.count {
                let w = send(fd, ptr.advanced(by: sent), data.count - sent, 0)
                if w <= 0 { break }
                sent += w
            }
        }
    }

    func stop() {
        running = false
        if listenSocket >= 0 {
            shutdown(listenSocket, SHUT_RDWR)
            close(listenSocket)
            listenSocket = -1
        }
    }
}
