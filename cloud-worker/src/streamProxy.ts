/**
 * Zero-buffer pass-through HTTP Range & HLS (.m3u8) stream proxy for Andromeda.
 *
 * Privacy & Security Guarantees:
 * - No Open Proxy: requires short-lived HMAC-SHA256 signed tokens issued only to
 *   authenticated sessions for validated TorBox or Admin-configured Stremio sports streams.
 * - Blocks SSRF against loopback, RFC1918 private networks, link-local & metadata hosts.
 * - Zero-buffer streaming: pipes upstream ReadableStream straight to the client Response
 *   with verbatim 206 Partial Content / Content-Range / Accept-Ranges / Content-Length headers.
 * - Strips all client-identifying headers (X-Forwarded-For, Forwarded, CF-Connecting-IP, etc.)
 *   so upstream CDNs see only the Worker edge IP, and forwards add-on proxyHeaders cleanly.
 * - Rewrites HLS (.m3u8) playlist segment & variant URLs so every segment stays proxied.
 */

const STREAM_TOKEN_TTL_MS = 4 * 60 * 60 * 1000; // 4 hours
const MAX_PLAYLIST_BYTES = 2 * 1024 * 1024; // 2 MB cap for .m3u8 rewriting

export type ProxyStreamKind = "torbox" | "sports";

export interface StreamTokenPayload {
  u: string; // upstream URL
  h?: Record<string, string>; // optional add-on behaviorHints.proxyHeaders.request
  e: number; // expiry epoch ms
  k: ProxyStreamKind;
}

const ALLOWED_FORWARDED_REQUEST_HEADERS = new Set([
  "referer",
  "user-agent",
  "origin",
  "accept",
  "accept-language",
]);

const TORBOX_ALLOWED_HOST_SUFFIXES = [
  "torbox.app",
  "torbox.cloud",
  "torbox.stream",
  "torbox.io",
  "torbox-cdn.com",
  // TorBox CDN list https://support.torbox.app/en/articles/12667085
  "tb-cdn.cx",
  "tb-cdn.io",
  "tb-cdn.pw",
  "tb-cdn.sh",
  "tb-cdn.st",
  "tb-cdn.to",
  "tb-cdn.earth",
  "tb-cdn.com",
  "tbcdn.io",
  "torrentio.strem.fun",
  "comet.elfhosted.com",
  "mediafusion.elfhosted.com",
  "stremthru.elfhosted.com",
  "r2.cloudflarestorage.com",
  "backblazeb2.com",
  "wasabisys.com",
  "bunnycdn.com",
  "b-cdn.net",
  "cdn77.org",
  "datapacket.com",
];

function bytesToBase64Url(bytes: Uint8Array): string {
  let binary = "";
  for (const b of bytes) binary += String.fromCharCode(b);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function base64UrlToBytes(b64url: string): Uint8Array {
  const padded = b64url.replace(/-/g, "+").replace(/_/g, "/") + "=".repeat((4 - (b64url.length % 4)) % 4);
  const binary = atob(padded);
  const out = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) out[i] = binary.charCodeAt(i);
  return out;
}

async function importHmacKey(secret: string): Promise<CryptoKey> {
  const raw = await crypto.subtle.digest(
    "SHA-256",
    new TextEncoder().encode(`andromeda-stream-proxy-v1:${secret}`)
  );
  return crypto.subtle.importKey(
    "raw",
    raw,
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign", "verify"]
  );
}

export function isSsrfSafeHttpUrl(rawUrl: string): { ok: true; parsed: URL } | { ok: false; reason: string } {
  let parsed: URL;
  try {
    parsed = new URL(rawUrl);
  } catch {
    return { ok: false, reason: "Invalid stream URL." };
  }
  if (parsed.protocol !== "https:" && parsed.protocol !== "http:") {
    return { ok: false, reason: "Only HTTP(S) stream URLs are permitted." };
  }
  const host = parsed.hostname.toLowerCase().replace(/^\[|\]$/g, "");
  if (!host || host === "localhost" || host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".internal")) {
    return { ok: false, reason: "Private or local hostnames are blocked." };
  }
  // Block IPv6 loopback / private / link-local
  if (host.includes(":")) {
    if (host === "::1" || host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80")) {
      return { ok: false, reason: "Private IPv6 addresses are blocked." };
    }
  }
  // Block IPv4 loopback, RFC1918, CGNAT, link-local, metadata
  const ipv4Match = /^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/.exec(host);
  if (ipv4Match) {
    const [a, b] = [Number(ipv4Match[1]), Number(ipv4Match[2])];
    if (
      a === 0 ||
      a === 10 ||
      a === 127 ||
      (a === 169 && b === 254) ||
      (a === 172 && b >= 16 && b <= 31) ||
      (a === 192 && b === 168) ||
      (a === 100 && b >= 64 && b <= 127)
    ) {
      return { ok: false, reason: "Private or reserved IPv4 addresses are blocked." };
    }
  }
  return { ok: true, parsed };
}

export function isAllowedTorBoxHost(hostname: string): boolean {
  const h = hostname.toLowerCase();
  return TORBOX_ALLOWED_HOST_SUFFIXES.some((suffix) => h === suffix || h.endsWith(`.${suffix}`));
}

export function sanitizeProxyHeaders(raw?: Record<string, string> | null): Record<string, string> | undefined {
  if (!raw || typeof raw !== "object") return undefined;
  const clean: Record<string, string> = {};
  for (const [k, v] of Object.entries(raw)) {
    const lk = k.trim().toLowerCase();
    if (!ALLOWED_FORWARDED_REQUEST_HEADERS.has(lk)) continue;
    if (typeof v !== "string") continue;
    const val = v.replace(/[\r\n]/g, "").trim().slice(0, 512);
    if (val) clean[k.trim()] = val;
  }
  return Object.keys(clean).length > 0 ? clean : undefined;
}

async function signStreamTokenWithKey(
  payload: Omit<StreamTokenPayload, "e"> & { ttlMs?: number },
  key: CryptoKey
): Promise<string> {
  const full: StreamTokenPayload = {
    u: payload.u,
    h: sanitizeProxyHeaders(payload.h),
    e: Date.now() + (payload.ttlMs ?? STREAM_TOKEN_TTL_MS),
    k: payload.k,
  };
  const payloadB64 = bytesToBase64Url(new TextEncoder().encode(JSON.stringify(full)));
  const sigBuf = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(payloadB64));
  const sigB64 = bytesToBase64Url(new Uint8Array(sigBuf));
  return `${payloadB64}.${sigB64}`;
}

export async function signStreamToken(
  payload: Omit<StreamTokenPayload, "e"> & { ttlMs?: number },
  secret: string
): Promise<string> {
  const key = await importHmacKey(secret);
  return signStreamTokenWithKey(payload, key);
}

export async function verifyStreamToken(token: string, secret: string): Promise<StreamTokenPayload | null> {
  if (!token || !token.includes(".")) return null;
  const parts = token.split(".");
  if (parts.length !== 2) return null;
  const [payloadB64, sigB64] = parts;
  if (!payloadB64 || !sigB64) return null;

  try {
    const key = await importHmacKey(secret);
    const sigBytes = base64UrlToBytes(sigB64);
    const valid = await crypto.subtle.verify(
      "HMAC",
      key,
      sigBytes as unknown as BufferSource,
      new TextEncoder().encode(payloadB64)
    );
    if (!valid) return null;

    const jsonStr = new TextDecoder().decode(base64UrlToBytes(payloadB64));
    const parsed = JSON.parse(jsonStr) as StreamTokenPayload;
    if (!parsed?.u || typeof parsed.e !== "number" || parsed.e < Date.now()) {
      return null;
    }
    if (parsed.k !== "torbox" && parsed.k !== "sports") {
      return null;
    }
    return parsed;
  } catch {
    return null;
  }
}

export function buildProxiedStreamUrl(origin: string, token: string): string {
  return `${origin}/v1/stream/proxy?token=${encodeURIComponent(token)}`;
}

export function buildTorBoxRelayStreamUrl(origin: string, rawUrl: string, token: string): string {
  return `${origin}/proxy/torbox/stream?url=${encodeURIComponent(rawUrl)}&token=${encodeURIComponent(token)}`;
}

function isHlsPlaylist(url: string, contentType: string): boolean {
  const ct = contentType.toLowerCase();
  if (ct.includes("mpegurl") || ct.includes("x-mpegurl") || ct.includes("vnd.apple.mpegurl")) {
    return true;
  }
  try {
    const pathname = new URL(url).pathname.toLowerCase();
    return pathname.endsWith(".m3u8") || pathname.endsWith(".m3u");
  } catch {
    return false;
  }
}

function extractFilenameFromContentDisposition(header: string | null | undefined): string {
  if (!header) return "";
  const extMatch = /filename\*\s*=\s*(?:UTF-8''|utf-8'')?([^;\r\n]+)/i.exec(header);
  if (extMatch?.[1]) {
    const raw = extMatch[1].trim().replace(/^["']|["']$/g, "");
    try {
      return decodeURIComponent(raw).toLowerCase();
    } catch {
      return raw.toLowerCase();
    }
  }
  const plainMatch = /filename\s*=\s*"([^"]+)"|filename\s*=\s*([^;\r\n]+)/i.exec(header);
  return (plainMatch?.[1] || plainMatch?.[2] || "").trim().replace(/^["']|["']$/g, "").toLowerCase();
}

function inferContentTypeFromPathLike(pathLike: string): string | null {
  const lower = pathLike.toLowerCase();
  if (lower.endsWith(".mp4") || lower.endsWith(".m4v")) return "video/mp4";
  if (lower.endsWith(".mkv")) return "video/x-matroska";
  if (lower.endsWith(".webm")) return "video/webm";
  if (lower.endsWith(".mov")) return "video/quicktime";
  if (lower.endsWith(".ts") || lower.endsWith(".m2ts")) return "video/mp2t";
  if (lower.endsWith(".avi")) return "video/x-msvideo";
  if (lower.endsWith(".m3u8") || lower.endsWith(".m3u")) return "application/vnd.apple.mpegurl; charset=utf-8";
  if (lower.endsWith(".mpd")) return "application/dash+xml";
  if (lower.endsWith(".vtt")) return "text/vtt; charset=utf-8";
  if (lower.endsWith(".srt")) return "application/x-subrip; charset=utf-8";
  return null;
}

export function inferMediaContentType(
  upstreamUrl: string,
  rawContentType: string | null,
  contentDisposition?: string | null
): string {
  const normalized = (rawContentType ?? "").trim();
  const lower = normalized.toLowerCase();
  const isGenericBinary =
    !normalized ||
    lower === "application/octet-stream" ||
    lower === "binary/octet-stream" ||
    lower.startsWith("application/octet-stream;");

  if (!isGenericBinary) {
    return normalized;
  }

  const dispositionFile = extractFilenameFromContentDisposition(contentDisposition);
  if (dispositionFile) {
    const fromDisposition = inferContentTypeFromPathLike(dispositionFile);
    if (fromDisposition) return fromDisposition;
  }

  try {
    const pathname = new URL(upstreamUrl).pathname.toLowerCase();
    const fromPath = inferContentTypeFromPathLike(pathname);
    if (fromPath) return fromPath;
  } catch {
    // Fall back to video/mp4 if URL cannot be parsed
  }

  return "video/mp4";
}

function isLiveHlsManifestText(playlistText: string): boolean {
  if (!playlistText.includes("#EXTM3U")) return false;
  // Master variant playlists don't carry #EXT-X-ENDLIST; only media playlists with segments count as live
  const hasSegments = playlistText.includes("#EXTINF:");
  if (!hasSegments) return false;
  const upper = playlistText.toUpperCase();
  if (upper.includes("#EXT-X-ENDLIST")) return false;
  if (upper.includes("#EXT-X-PLAYLIST-TYPE:VOD")) return false;
  return true;
}

export async function rewriteHlsPlaylist(
  playlistText: string,
  baseUpstreamUrl: string,
  origin: string,
  headers: Record<string, string> | undefined,
  kind: ProxyStreamKind,
  secret: string
): Promise<string> {
  const lines = playlistText.split(/\r?\n/);
  // Import the HMAC key ONCE per playlist rewrite and sanitize headers once so
  // live 60-segment manifests sign in parallel without per-line crypto overhead.
  const hmacKey = await importHmacKey(secret);
  const cleanHeaders = sanitizeProxyHeaders(headers);

  const signResolved = async (ref: string): Promise<string> => {
    const abs = new URL(ref, baseUpstreamUrl).toString();
    const check = isSsrfSafeHttpUrl(abs);
    if (!check.ok) return ref;
    const tok = await signStreamTokenWithKey({ u: abs, h: cleanHeaders, k: kind }, hmacKey);
    return buildProxiedStreamUrl(origin, tok);
  };

  const out = await Promise.all(
    lines.map(async (line) => {
      const trimmed = line.trim();
      if (!trimmed) return line;
      if (trimmed.startsWith("#")) {
        // Rewrite URI="..." attributes inside #EXT-X-KEY, #EXT-X-MAP, #EXT-X-MEDIA, #EXT-X-I-FRAME-STREAM-INF, etc.
        const uriRegex = /URI="([^"]+)"/g;
        const matches: string[] = [];
        let match: RegExpExecArray | null;
        while ((match = uriRegex.exec(line)) !== null) {
          const rawUri = match[1];
          if (rawUri && !rawUri.startsWith("data:")) {
            matches.push(rawUri);
          }
        }
        if (matches.length === 0) return line;
        const proxiedList = await Promise.all(matches.map((raw) => signResolved(raw)));
        let rebuilt = line;
        for (let i = 0; i < matches.length; i++) {
          rebuilt = rebuilt.replace(`URI="${matches[i]}"`, `URI="${proxiedList[i]}"`);
        }
        return rebuilt;
      }
      return signResolved(trimmed);
    })
  );
  return out.join("\n");
}

export function parseTotalMediaBytes(
  status: number,
  contentRange: string | null,
  contentLength: string | null
): number | null {
  if (contentRange) {
    const m = /\/(\d+)\s*$/.exec(contentRange);
    if (m?.[1]) {
      const n = Number(m[1]);
      if (Number.isFinite(n) && n > 0) return n;
    }
  }
  if (status === 200 && contentLength) {
    const n = Number(contentLength);
    if (Number.isFinite(n) && n > 0) return n;
  }
  return null;
}

export function isTorBoxPlaceholderStream(
  finalUrl: string,
  contentType: string,
  contentDisposition: string | null,
  totalBytes: number | null
): boolean {
  const ct = contentType.toLowerCase();
  if (ct.includes("mpegurl") || ct.includes("vtt") || ct.includes("subrip")) return false;
  const combined = `${finalUrl} ${contentDisposition ?? ""}`.toLowerCase();
  if (
    combined.includes("downloading") ||
    combined.includes("uncached") ||
    combined.includes("failed_access") ||
    combined.includes("not_cached") ||
    combined.includes("/static/video") ||
    combined.includes("/videos/download") ||
    combined.includes("torrent_download")
  ) {
    return true;
  }
  // Torrentio/TorBox green-screen "downloading to debrid" videos are tiny MP4s (~150 KB – 8 MB),
  // whereas real movies & TV episodes are well over 15 MB.
  if (totalBytes !== null && totalBytes >= 50_000 && totalBytes < 15_000_000 && ct.startsWith("video/")) {
    return true;
  }
  return false;
}

export async function handleTorBoxDirectStreamProxy(
  request: Request,
  origin: string,
  secret: string,
  targetUrl: string,
  customHeaders?: Record<string, string>,
  forwardUpstreamAuth = false
): Promise<Response> {
  const ssrf = isSsrfSafeHttpUrl(targetUrl);
  if (!ssrf.ok) {
    return new Response(JSON.stringify({ ok: false, error: ssrf.reason }), {
      status: 403,
      headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store" },
    });
  }
  if (!isAllowedTorBoxHost(ssrf.parsed.hostname)) {
    return new Response(
      JSON.stringify({ ok: false, error: "host_not_allowed", message: "Stream host is not on the validated TorBox allowlist." }),
      {
        status: 403,
        headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store" },
      }
    );
  }
  return proxyValidatedStreamRequest(request, origin, secret, {
    targetUrl,
    headers: customHeaders,
    kind: "torbox",
    forwardUpstreamAuth,
  });
}

export async function handleProxiedStreamRequest(
  request: Request,
  origin: string,
  secret: string
): Promise<Response> {
  const reqUrl = new URL(request.url);
  const token = reqUrl.searchParams.get("token") ?? "";
  const verified = await verifyStreamToken(token, secret);
  if (!verified) {
    return new Response(JSON.stringify({ ok: false, error: "Invalid or expired stream token." }), {
      status: 403,
      headers: {
        "Content-Type": "application/json; charset=utf-8",
        "Cache-Control": "no-store",
      },
    });
  }

  return proxyValidatedStreamRequest(request, origin, secret, {
    targetUrl: verified.u,
    headers: verified.h,
    kind: verified.k,
    forwardUpstreamAuth: false,
  });
}

async function proxyValidatedStreamRequest(
  request: Request,
  origin: string,
  secret: string,
  opts: {
    targetUrl: string;
    headers?: Record<string, string>;
    kind: ProxyStreamKind;
    forwardUpstreamAuth: boolean;
  }
): Promise<Response> {
  const ssrf = isSsrfSafeHttpUrl(opts.targetUrl);
  if (!ssrf.ok) {
    return new Response(JSON.stringify({ ok: false, error: ssrf.reason }), {
      status: 403,
      headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store" },
    });
  }

  // Privacy-stripped outbound headers: brand new Headers() ensures zero client IP headers
  // (CF-Connecting-IP, X-Forwarded-For, True-Client-IP, X-Real-IP, Forwarded, Via, X-Client-IP)
  const outboundHeaders = new Headers();
  const range = request.headers.get("Range");
  if (range) {
    outboundHeaders.set("Range", range);
  }
  const ifRange = request.headers.get("If-Range");
  if (ifRange) {
    outboundHeaders.set("If-Range", ifRange);
  }
  if (opts.headers) {
    for (const [k, v] of Object.entries(opts.headers)) {
      outboundHeaders.set(k, v);
    }
  }
  if (!outboundHeaders.has("User-Agent")) {
    const clientUa = (request.headers.get("User-Agent") ?? "").replace(/[\r\n]/g, "").trim().slice(0, 256);
    outboundHeaders.set("User-Agent", clientUa || "Andromeda/2.0");
  }
  if (opts.forwardUpstreamAuth) {
    const explicitUpstreamAuth = (request.headers.get("X-Upstream-Authorization") ?? "").replace(/[\r\n]/g, "").trim();
    const fallbackAuth = (request.headers.get("Authorization") ?? "").replace(/[\r\n]/g, "").trim();
    const hasSeparateSession = Boolean((request.headers.get("X-Andromeda-Session") ?? "").trim());
    if (explicitUpstreamAuth) {
      outboundHeaders.set("Authorization", explicitUpstreamAuth);
    } else if (hasSeparateSession && fallbackAuth) {
      outboundHeaders.set("Authorization", fallbackAuth);
    }
  } else {
    const explicitUpstreamAuth = (request.headers.get("X-Upstream-Authorization") ?? "").replace(/[\r\n]/g, "").trim();
    if (explicitUpstreamAuth) {
      outboundHeaders.set("Authorization", explicitUpstreamAuth);
    }
  }

  const looksLikePlaylistRequest = isHlsPlaylist(opts.targetUrl, "");
  if (looksLikePlaylistRequest || opts.kind === "sports") {
    // Prevent upstream CDNs & Cloudflare edge cache from serving stale live manifests
    outboundHeaders.set("Cache-Control", "no-cache, no-store");
    outboundHeaders.set("Pragma", "no-cache");
  }

  const fetchInit: RequestInit & { cf?: Record<string, unknown> } = {
    method: request.method === "HEAD" ? "HEAD" : "GET",
    headers: outboundHeaders,
    redirect: "follow",
  };
  if (looksLikePlaylistRequest || opts.kind === "sports") {
    fetchInit.cf = { cacheTtl: 0, cacheEverything: false };
  }

  let upstream: Response | null = null;
  let lastFetchErr: unknown = null;
  for (let attempt = 0; attempt < 2; attempt++) {
    try {
      const resp = await fetch(opts.targetUrl, fetchInit);
      if (attempt === 0 && (resp.status === 502 || resp.status === 503 || resp.status === 504)) {
        try {
          await resp.body?.cancel();
        } catch {
          // ignore body cancel error
        }
        await new Promise((r) => setTimeout(r, 250));
        continue;
      }
      upstream = resp;
      break;
    } catch (err) {
      lastFetchErr = err;
      if (attempt === 0) {
        await new Promise((r) => setTimeout(r, 250));
      }
    }
  }
  if (!upstream) {
    return new Response(
      JSON.stringify({
        ok: false,
        error: lastFetchErr instanceof Error ? lastFetchErr.message : "Upstream stream fetch failed.",
      }),
      {
        status: 502,
        headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store" },
      }
    );
  }

  const finalUpstreamUrl = upstream.url || opts.targetUrl;
  const upstreamDisposition = upstream.headers.get("Content-Disposition");
  const contentType = inferMediaContentType(
    finalUpstreamUrl,
    upstream.headers.get("Content-Type"),
    upstreamDisposition
  );

  // Never stream Torrentio/TorBox "downloading to debrid" green-screen placeholder clips
  if (opts.kind === "torbox" && upstream.ok) {
    const totalBytes = parseTotalMediaBytes(
      upstream.status,
      upstream.headers.get("Content-Range"),
      upstream.headers.get("Content-Length")
    );
    if (isTorBoxPlaceholderStream(finalUpstreamUrl, contentType, upstreamDisposition, totalBytes)) {
      try {
        await upstream.body?.cancel();
      } catch {
        // ignore cancel errors
      }
      return new Response(
        JSON.stringify({ ok: false, error: "Stream is uncached or downloading to debrid.", code: "placeholder_stream" }),
        {
          status: 422,
          headers: {
            "Content-Type": "application/json; charset=utf-8",
            "Cache-Control": "no-store",
            "Access-Control-Allow-Origin": "*",
          },
        }
      );
    }
  }

  // Rewrite HLS .m3u8 playlists so segments & sub-manifests route through the proxy too
  if (request.method === "GET" && upstream.ok && isHlsPlaylist(finalUpstreamUrl, contentType)) {
    const contentLen = Number(upstream.headers.get("Content-Length") ?? "0");
    if (contentLen <= MAX_PLAYLIST_BYTES) {
      const playlistText = await upstream.text();
      if (playlistText.length <= MAX_PLAYLIST_BYTES && playlistText.includes("#EXTM3U")) {
        const rewritten = await rewriteHlsPlaylist(
          playlistText,
          finalUpstreamUrl,
          origin,
          opts.headers,
          opts.kind,
          secret
        );
        const livePlaylist = isLiveHlsManifestText(playlistText);
        const playlistHeaders: Record<string, string> = {
          "Content-Type": "application/vnd.apple.mpegurl; charset=utf-8",
          "Content-Disposition": "inline",
          "Cache-Control": "no-store, no-cache, must-revalidate, max-age=0",
          "Pragma": "no-cache",
          "Expires": "0",
          "Vary": "Origin",
          "Access-Control-Allow-Origin": "*",
          "Access-Control-Allow-Methods": "GET, HEAD, OPTIONS",
          "Access-Control-Allow-Headers": "Range, If-Range, Origin, Accept, Content-Type, X-Andromeda-Session, X-Upstream-Authorization",
          "Access-Control-Expose-Headers":
            "Content-Length,Content-Range,Accept-Ranges,Content-Type,Content-Disposition,X-Andromeda-Live-Playlist",
        };
        if (livePlaylist) {
          playlistHeaders["X-Andromeda-Live-Playlist"] = "1";
        }
        return new Response(rewritten, {
          status: 200,
          headers: playlistHeaders,
        });
      }
      return new Response(playlistText, {
        status: upstream.status,
        headers: {
          "Content-Type": contentType,
          "Content-Disposition": "inline",
          "Cache-Control": "no-store, no-cache, must-revalidate, max-age=0",
          "Pragma": "no-cache",
          "Expires": "0",
          "Access-Control-Allow-Origin": "*",
          "Access-Control-Allow-Methods": "GET, HEAD, OPTIONS",
          "Access-Control-Allow-Headers": "Range, If-Range, Origin, Accept, Content-Type, X-Andromeda-Session, X-Upstream-Authorization",
        },
      });
    }
  }

  // Zero-buffer direct ReadableStream pass-through preserving HTTP Range / 206 Partial Content verbatim
  const responseHeaders = new Headers();
  const passthroughKeys = [
    "Content-Length",
    "Content-Range",
    "Accept-Ranges",
    "ETag",
    "Last-Modified",
  ];
  for (const key of passthroughKeys) {
    const val = upstream.headers.get(key);
    if (val !== null) responseHeaders.set(key, val);
  }
  const reqUa = request.headers.get("User-Agent") ?? "";
  const isChromiumBrowser = /\b(?:Chrome|Chromium|Edg)\//i.test(reqUa);
  const effectiveContentType =
    contentType === "video/x-matroska" && isChromiumBrowser ? "video/webm" : contentType;
  responseHeaders.set("Content-Type", effectiveContentType);
  responseHeaders.set("Content-Disposition", "inline");
  if (!responseHeaders.has("Accept-Ranges")) {
    responseHeaders.set("Accept-Ranges", "bytes");
  }
  responseHeaders.set("Cache-Control", "no-store");
  responseHeaders.set("Access-Control-Allow-Origin", "*");
  responseHeaders.set("Access-Control-Allow-Methods", "GET, HEAD, OPTIONS");
  responseHeaders.set("Access-Control-Allow-Headers", "Range, If-Range, Origin, Accept, Content-Type, X-Andromeda-Session, X-Upstream-Authorization");
  responseHeaders.set(
    "Access-Control-Expose-Headers",
    "Content-Length,Content-Range,Accept-Ranges,Content-Type,Content-Disposition"
  );

  return new Response(request.method === "HEAD" ? null : upstream.body, {
    status: upstream.status,
    statusText: upstream.statusText,
    headers: responseHeaders,
  });
}
