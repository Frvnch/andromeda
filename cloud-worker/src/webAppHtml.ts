/**
 * Andromeda Hosted Web App & Full PWA (iOS "Add to Home Screen", iPadOS, Mac Safari "Add to Dock", and Desktop Browsers).
 * 1:1 feature & visual parity with Andromeda macOS & Android TV / Chromecast:
 * - Concept 1 Obsidian Cinema UI (#090A0E), Vector Emblem & Wide-Tracked Wordmark, Full-Width Inline Top Gradient Nav Bar
 * - Invite-Only Onboarding Gate (New Viewer | Returning Viewer | Admin + Request Code from Admin + Category Preferences)
 * - Full-Bleed Trending Today Hero Carousel (Clearlogos, IMDb Gold Star, Play, YouTube Trailer, More Info, Liquid Glass Controls)
 * - 16:9 Widescreen Cinema Shelves in user-configured Home Row Order + "More" Paginated Category Grids
 * - Live TMDB Discover (All | Movies | TV Shows | Networks & Studios, 24 Genres, 5 Sorts, 21 Brand Catalogs)
 * - Dedicated Movies (8 rows), TV Shows (6 rows), Anime (7 AniList rows), Documentary (6 rows), Live Sports, Library & Search
 * - Full-Screen Cinematic Detail View (Clearlogo, IMDb Rating, Trailer Modal, Season/Episode Stills, TorBox/Sports Stream Player)
 * - 5-Tab Settings (General, Home page, Connections, Player with 8 Accent Swatches, and Admin Console with Live Sports Add-ons)
 */

export const PWA_CACHE_VERSION = "andromeda-pwa-v1.0.2";

export function renderWebManifestJson(): string {
  return JSON.stringify(
    {
      id: "/",
      name: "Andromeda",
      short_name: "Andromeda",
      description: "Andromeda Personal Cinema — Movies, TV Shows, Anime, Documentaries, Live Sports & Library.",
      start_url: "/",
      scope: "/",
      display: "standalone",
      display_override: ["standalone", "minimal-ui"],
      background_color: "#06070b",
      theme_color: "#06070b",
      orientation: "any",
      categories: ["entertainment", "video"],
      icons: [
        { src: "/icons/icon-192.png", sizes: "192x192", type: "image/png", purpose: "any" },
        { src: "/icons/icon-192.png", sizes: "192x192", type: "image/png", purpose: "maskable" },
        { src: "/icons/icon-512.png", sizes: "512x512", type: "image/png", purpose: "any" },
        { src: "/icons/icon-512.png", sizes: "512x512", type: "image/png", purpose: "maskable" },
      ],
    },
    null,
    2
  );
}

export function renderWebServiceWorkerJs(): string {
  return `// Andromeda PWA Service Worker (${PWA_CACHE_VERSION})
const CACHE_NAME = "${PWA_CACHE_VERSION}";
const PRECACHE_URLS = [
  "/manifest.webmanifest",
  "/icons/apple-touch-icon-180.png",
  "/icons/icon-192.png",
  "/icons/icon-512.png"
];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME)
      .then((cache) => cache.addAll(PRECACHE_URLS).catch(() => {}))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (event) => {
  const req = event.request;
  if (req.method !== "GET") return;
  const url = new URL(req.url);
  if (url.origin !== self.location.origin) return;

  if (url.pathname.startsWith("/v1/") || url.pathname.startsWith("/releases/") || url.pathname.startsWith("/admin/")) {
    return;
  }

  if (req.mode === "navigate" || url.pathname === "/" || url.pathname === "/index.html") {
    event.respondWith(
      fetch(req, { cache: "no-store" })
        .then((resp) => {
          if (resp && resp.ok) {
            const copy = resp.clone();
            caches.open(CACHE_NAME).then((c) => c.put("/", copy)).catch(() => {});
          }
          return resp;
        })
        .catch(() => caches.match("/") || caches.match(req))
    );
    return;
  }

  if (url.pathname.startsWith("/icons/") || url.pathname === "/manifest.webmanifest") {
    event.respondWith(
      caches.match(req).then((cached) => {
        const net = fetch(req).then((resp) => {
          if (resp && resp.ok) {
            caches.open(CACHE_NAME).then((c) => c.put(req, resp.clone())).catch(() => {});
          }
          return resp;
        }).catch(() => cached);
        return cached || net;
      })
    );
  }
});
`;
}

const CONCEPT1_WORDMARK_SVG = `<svg class="brand-wordmark" xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1136 116" aria-label="ANDROMEDA" role="img"><g transform="translate(6,8)"><g transform="translate(0,0)"><path d="M 0 100 L 41.4 0 L 48.6 0 L 90 100 L 80.7 100 L 45 12.8 L 9.3 100 Z" fill="currentColor"/></g><g transform="translate(130,0)"><path d="M 0 100 L 0 0 L 8.2 0 L 71.5 85.2 L 71.5 0 L 80 0 L 80 100 L 71.8 100 L 8.5 14.8 L 8.5 100 Z" fill="currentColor"/></g><g transform="translate(256,0)"><path d="M 0 0 L 36 0 A 50 50 0 0 1 36 100 L 0 100 Z M 8.5 8.5 L 8.5 91.5 L 36 91.5 A 41.5 41.5 0 0 0 36 8.5 Z" fill="currentColor" fill-rule="evenodd"/></g><g transform="translate(388,0)"><path d="M 0 0 L 44 0 A 28 28 0 0 1 44 56 L 8.5 56 L 8.5 100 L 0 100 Z M 8.5 8.5 L 8.5 47.5 L 44 47.5 A 19.5 19.5 0 0 0 44 8.5 Z" fill="currentColor" fill-rule="evenodd"/><path d="M 41 53.5 L 51.2 53.5 L 78 100 L 68 100 Z" fill="currentColor"/></g><g transform="translate(506,0)"><path d="M 51.0 -1.5 A 51.5 51.5 0 1 1 51.0 101.5 A 51.5 51.5 0 1 1 51.0 -1.5 Z M 51.0 7.0 A 43.0 43.0 0 1 0 51.0 93.0 A 43.0 43.0 0 1 0 51.0 7.0 Z" fill="currentColor" fill-rule="evenodd"/></g><g transform="translate(650,0)"><path d="M 0 100 L 0 0 L 8.8 0 L 50 82.5 L 91.2 0 L 100 0 L 100 100 L 91.5 100 L 91.5 18.5 L 53.6 94 L 46.4 94 L 8.5 18.5 L 8.5 100 Z" fill="currentColor"/></g><g transform="translate(796,0)"><path d="M 0 0 L 68 0 L 68 8.3 L 8.5 8.3 L 8.5 45.2 L 58 45.2 L 58 53.5 L 8.5 53.5 L 8.5 91.7 L 68 91.7 L 68 100 L 0 100 Z" fill="currentColor"/></g><g transform="translate(910,0)"><path d="M 0 0 L 36 0 A 50 50 0 0 1 36 100 L 0 100 Z M 8.5 8.5 L 8.5 91.5 L 36 91.5 A 41.5 41.5 0 0 0 36 8.5 Z" fill="currentColor" fill-rule="evenodd"/></g><g transform="translate(1034,0)"><path d="M 0 100 L 41.4 0 L 48.6 0 L 90 100 L 80.7 100 L 45 12.8 L 9.3 100 Z" fill="currentColor"/></g></g></svg>`;

const CONCEPT1_EMBLEM_SVG = `<svg class="emblem-svg" xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1024 1024" aria-hidden="true"><defs><linearGradient id="a1-arc" x1="15%" y1="10%" x2="88%" y2="88%"><stop offset="0%" stop-color="#FFFFFF"/><stop offset="52%" stop-color="#B5BCC9"/><stop offset="100%" stop-color="#6B7280"/></linearGradient></defs><path d="M 797.67 408.03 A 304 304 0 1 1 369.28 243.58" fill="none" stroke="url(#a1-arc)" stroke-width="26" stroke-linecap="butt"/><circle cx="711.44" cy="282.57" r="24" fill="#F0F2F6"/><path d="M 342 678 L 486 306 L 538 306 L 682 678 L 622 678 L 512 384 L 402 678 Z" fill="#FFFFFF"/></svg>`;

export function renderWebAppHtml(): string {
  return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#06070b">
<meta name="color-scheme" content="dark">
<meta name="apple-mobile-web-app-capable" content="yes">
<meta name="mobile-web-app-capable" content="yes">
<meta name="apple-mobile-web-app-title" content="Andromeda">
<meta name="apple-mobile-web-app-status-bar-style" content="black-translucent">
<link rel="manifest" href="/manifest.webmanifest">
<link rel="apple-touch-icon" sizes="180x180" href="/icons/apple-touch-icon-180.png">
<link rel="icon" type="image/png" sizes="192x192" href="/icons/icon-192.png">
<link rel="icon" type="image/png" sizes="512x512" href="/icons/icon-512.png">
<title>Andromeda</title>
<style>
  :root {
    --bg: #090a0e;
    --surface: #13151c;
    --surface-2: #1b1e28;
    --glass: rgba(18, 20, 28, 0.78);
    --glass-elevated: rgba(25, 28, 38, 0.88);
    --border: rgba(255, 255, 255, 0.09);
    --border-strong: rgba(255, 255, 255, 0.18);
    --text: #f5f5f7;
    --muted: rgba(245, 245, 247, 0.66);
    --dim: rgba(245, 245, 247, 0.42);
    --starlight: #f5c518;
    --nebula: #8ab4f8;
    --emerald: #30d158;
    --danger: #ff453a;
    --violet: #d8b4fe;
    --sky: #7dd3fc;
    --amber: #fde68a;
    --rose: #fda4af;
    --player-accent: #e50914;
    --safe-top: env(safe-area-inset-top, 0px);
    --safe-bottom: env(safe-area-inset-bottom, 0px);
    --safe-left: env(safe-area-inset-left, 0px);
    --safe-right: env(safe-area-inset-right, 0px);
  }
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  html, body {
    margin: 0; padding: 0; min-height: 100%;
    background: var(--bg); color: var(--text);
    font-family: "Inter", -apple-system, BlinkMacSystemFont, "SF Pro Display", "Segoe UI", Roboto, sans-serif;
    -webkit-font-smoothing: antialiased;
    overscroll-behavior-y: none; touch-action: manipulation;
    overflow-x: hidden;
  }
  button, input, select, textarea { font-family: inherit; }
  button:focus, a:focus, input:focus, select:focus, textarea:focus, [tabindex]:focus { outline: none; }
  button:focus-visible, a:focus-visible, input:focus-visible, select:focus-visible, textarea:focus-visible {
    outline: 2px solid #ffffff; outline-offset: 2px;
  }
  .hidden { display: none !important; }

  .ambient {
    position: fixed; inset: 0; z-index: -1; pointer-events: none;
    background:
      radial-gradient(ellipse 80% 45% at 50% -14%, rgba(210, 218, 232, 0.08), transparent 66%),
      radial-gradient(ellipse 65% 40% at 50% 110%, rgba(138, 180, 248, 0.04), transparent 70%),
      var(--bg);
  }

  /* ── Shared Buttons, Inputs, Badges ── */
  .btn {
    border: 1px solid transparent; border-radius: 999px; min-height: 42px; padding: 0 20px;
    font-size: 13.5px; font-weight: 650; cursor: pointer; text-decoration: none;
    display: inline-flex; align-items: center; justify-content: center; gap: 8px;
    transition: opacity 140ms ease, background 140ms ease, transform 120ms ease, border-color 140ms ease;
    white-space: nowrap;
  }
  .btn:active { transform: scale(0.98); }
  .btn:disabled { opacity: 0.5; cursor: not-allowed; }
  .btn-rect { border-radius: 13px; }
  .btn-full { width: 100%; }
  .btn-sm { min-height: 34px; padding: 0 14px; font-size: 12.5px; }
  .btn-primary { background: #ffffff; color: #090a0e; }
  .btn-secondary { background: rgba(255, 255, 255, 0.10); color: #ffffff; border-color: rgba(255, 255, 255, 0.14); backdrop-filter: blur(12px); -webkit-backdrop-filter: blur(12px); }
  .btn-ghost { background: transparent; color: var(--muted); border-color: var(--border); }
  .btn-emerald { background: rgba(48, 209, 88, 0.16); color: #6ee7b7; border-color: rgba(48, 209, 88, 0.38); }
  .btn-danger { background: rgba(255, 69, 58, 0.15); color: #ff8a80; border-color: rgba(255, 69, 58, 0.36); }
  .btn-row { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; }

  .input, .select {
    width: 100%; min-height: 44px; border-radius: 12px;
    border: 1px solid rgba(255,255,255,0.14); background: #0c0e14;
    color: #fff; padding: 0 14px; font-size: 14.5px;
  }
  .input:focus, .select:focus { border-color: rgba(255,255,255,0.42); }
  .input-code {
    text-align: center; font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
    font-size: 18px; font-weight: 700; letter-spacing: 0.14em; text-transform: uppercase;
  }
  .field-group { display: flex; flex-direction: column; gap: 6px; }
  .field-label { font-size: 11px; font-weight: 700; letter-spacing: 0.08em; text-transform: uppercase; color: var(--dim); }
  .pw-wrap { position: relative; display: flex; align-items: center; }
  .pw-wrap .input { padding-right: 76px; }
  .pw-toggle {
    position: absolute; right: 7px; border: 0; background: rgba(255,255,255,0.08);
    color: #dbe1f0; border-radius: 8px; padding: 6px 10px; font-size: 12px; font-weight: 600; cursor: pointer;
  }

  .lang-pill {
    display: inline-flex; padding: 3px; border-radius: 999px;
    background: rgba(19, 21, 28, 0.9); border: 1px solid var(--border);
  }
  .lang-pill button {
    border: 0; background: transparent; color: var(--muted);
    font-size: 11.5px; font-weight: 700; letter-spacing: 0.05em;
    padding: 5px 10px; border-radius: 999px; cursor: pointer;
  }
  .lang-pill button.active { background: #fff; color: #090a0e; }

  .status-banner { border-radius: 12px; padding: 11px 14px; font-size: 13px; line-height: 1.45; }
  .status-ok { background: rgba(48, 209, 88, 0.14); border: 1px solid rgba(48, 209, 88, 0.36); color: #86efac; }
  .status-err { background: rgba(255, 69, 58, 0.14); border: 1px solid rgba(255, 69, 58, 0.38); color: #fca5a5; }
  .status-info { background: rgba(138, 180, 248, 0.14); border: 1px solid rgba(138, 180, 248, 0.36); color: #bfdbfe; }

  .toast {
    position: fixed; left: 50%; bottom: calc(var(--safe-bottom) + 28px); transform: translateX(-50%);
    z-index: 140; background: rgba(18, 20, 28, 0.94); border: 1px solid rgba(255,255,255,0.18);
    backdrop-filter: blur(18px); -webkit-backdrop-filter: blur(18px);
    color: #fff; padding: 10px 20px; border-radius: 999px; font-size: 13.5px; font-weight: 600;
    box-shadow: 0 14px 40px rgba(0,0,0,0.65); pointer-events: none;
  }

  /* ════════════════════════════════════════════════════════════════════════
     SCREEN 1: EXCLUSIVE ONBOARDING / SIGN-IN GATE (1:1 OnboardingScreen.kt)
     ════════════════════════════════════════════════════════════════════════ */
  .auth-shell {
    min-height: 100vh; display: flex; flex-direction: column; align-items: center; justify-content: center;
    padding: calc(var(--safe-top) + 22px) calc(var(--safe-right) + 16px) calc(var(--safe-bottom) + 28px) calc(var(--safe-left) + 16px);
  }
  .auth-top-lang {
    width: 100%; max-width: 620px; display: flex; justify-content: flex-end; margin-bottom: 12px;
  }
  .auth-card {
    width: 100%; max-width: 620px;
    background: rgba(16, 19, 28, 0.93);
    backdrop-filter: blur(26px); -webkit-backdrop-filter: blur(26px);
    border: 1px solid rgba(255, 255, 255, 0.13);
    border-radius: 26px; padding: 28px;
    box-shadow: 0 28px 80px rgba(0, 0, 0, 0.72);
    display: flex; flex-direction: column; gap: 18px;
  }
  .auth-header { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
  .auth-brand-row { display: flex; align-items: center; gap: 12px; }
  .auth-brand-row .emblem-svg { width: 42px; height: 42px; flex-shrink: 0; }
  .auth-brand-row h1 { margin: 0; font-size: 21px; font-weight: 700; letter-spacing: -0.02em; }
  .auth-brand-row p { margin: 2px 0 0; font-size: 12.5px; color: var(--muted); }
  .step-pills { display: flex; gap: 6px; }
  .step-pill {
    font-size: 11px; font-weight: 700; padding: 4px 10px; border-radius: 999px;
    background: rgba(255,255,255,0.06); color: var(--dim); border: 1px solid var(--border);
  }
  .step-pill.active { background: #fff; color: #090a0e; border-color: #fff; }
  .step-pill.done { background: rgba(48, 209, 88, 0.16); color: #86efac; border-color: rgba(48, 209, 88, 0.35); }
  .auth-divider { height: 1px; background: rgba(255,255,255,0.08); }

  .info-callout {
    display: flex; align-items: flex-start; gap: 10px;
    background: rgba(138, 180, 248, 0.11); border: 1px solid rgba(138, 180, 248, 0.22);
    border-radius: 14px; padding: 12px 14px; font-size: 13px; color: #e4ecff; line-height: 1.45;
  }
  .info-callout .dot-i {
    width: 18px; height: 18px; border-radius: 999px; background: rgba(245, 197, 24, 0.2);
    color: var(--starlight); font-size: 11px; font-weight: 800; display: grid; place-items: center; flex-shrink: 0; margin-top: 1px;
  }
  .seg-tabs {
    display: grid; grid-template-columns: repeat(3, 1fr); gap: 5px;
    background: #090a0e; border: 1px solid var(--border); border-radius: 999px; padding: 4px;
  }
  .seg-tab {
    border: 0; background: transparent; color: var(--muted);
    min-height: 38px; border-radius: 999px; padding: 6px 10px;
    font-size: 13px; font-weight: 650; cursor: pointer; transition: background 140ms ease, color 140ms ease;
  }
  .seg-tab.active { background: #ffffff; color: #090a0e; }
  .notice-text { margin: 0; font-size: 13.5px; color: var(--muted); line-height: 1.5; }

  .request-card {
    background: rgba(10, 13, 20, 0.86); border: 1px solid rgba(255,255,255,0.1);
    border-radius: 16px; padding: 16px; display: flex; flex-direction: column; gap: 12px;
  }
  .request-card h3 { margin: 0; font-size: 14.5px; }
  .request-card p { margin: 0; font-size: 12.5px; color: var(--muted); line-height: 1.45; }
  .hp-field { position: absolute; left: -9999px; width: 1px; height: 1px; opacity: 0; pointer-events: none; }

  .cat-picker-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
  .cat-pick-tile {
    border: 1px solid var(--border); background: var(--surface); color: var(--text);
    border-radius: 14px; padding: 13px 14px; cursor: pointer; text-align: left;
    display: flex; align-items: center; justify-content: space-between; gap: 8px;
    font-size: 13.5px; font-weight: 650; transition: border-color 140ms ease, background 140ms ease;
  }
  .cat-pick-tile.selected { background: rgba(255,255,255,0.12); border-color: #ffffff; }
  .cat-pick-check {
    width: 20px; height: 20px; border-radius: 999px; border: 1.5px solid var(--dim);
    display: grid; place-items: center; font-size: 11px; flex-shrink: 0;
  }
  .cat-pick-tile.selected .cat-pick-check { background: #fff; color: #090a0e; border-color: #fff; font-weight: 800; }

  .auth-footer-links {
    display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 10px;
    padding-top: 10px; border-top: 1px solid rgba(255,255,255,0.07); font-size: 12.5px; color: var(--muted);
  }
  .auth-footer-links a { color: #e2e8f0; text-decoration: none; font-weight: 600; }
  .auth-footer-links a:hover { color: #fff; text-decoration: underline; }

  /* ════════════════════════════════════════════════════════════════════════
     SCREEN 2: FULL-WIDTH INLINE CINEMA HEADER (1:1 TopNavBar.kt)
     ════════════════════════════════════════════════════════════════════════ */
  .topbar {
    position: fixed; top: 0; left: 0; right: 0; z-index: 50;
    padding: calc(var(--safe-top) + 8px) calc(var(--safe-right) + 32px) 22px calc(var(--safe-left) + 32px);
    background: linear-gradient(180deg, rgba(9,10,14,0.92) 0%, rgba(9,10,14,0.72) 48%, rgba(9,10,14,0.28) 78%, transparent 100%);
    pointer-events: none; transition: background 220ms ease;
  }
  .topbar.scrolled {
    background: linear-gradient(180deg, rgba(9,10,14,0.96) 0%, rgba(9,10,14,0.88) 70%, transparent 100%);
  }
  .topbar-inner {
    max-width: 1480px; margin: 0 auto; min-height: 46px;
    display: flex; align-items: center; justify-content: space-between; gap: 16px;
    pointer-events: auto;
  }
  .brand-static {
    display: inline-flex; align-items: center; color: #ffffff; text-decoration: none;
    flex-shrink: 0; padding: 4px 0;
  }
  .brand-wordmark { height: 17px; width: auto; display: block; }

  .nav-pills {
    display: flex; align-items: center; justify-content: center; gap: 2px;
    overflow-x: auto; scrollbar-width: none; padding: 2px;
  }
  .nav-pills::-webkit-scrollbar { display: none; }
  .nav-pill {
    border: 0; background: transparent; color: rgba(238, 241, 248, 0.8);
    font-size: 13.5px; font-weight: 600; padding: 8px 14px; min-height: 36px;
    border-radius: 999px; cursor: pointer; white-space: nowrap;
    transition: background 150ms ease, color 150ms ease;
  }
  .nav-pill:hover { color: #ffffff; background: rgba(255,255,255,0.08); }
  .nav-pill.active { background: #ffffff; color: #090a0e; font-weight: 700; }

  .top-right { display: flex; align-items: center; gap: 6px; flex-shrink: 0; }
  .icon-btn {
    width: 38px; height: 38px; border-radius: 999px; border: 0;
    background: transparent; color: rgba(238, 241, 248, 0.9);
    display: grid; place-items: center; cursor: pointer;
    transition: background 140ms ease, color 140ms ease, transform 120ms ease;
  }
  .icon-btn:hover { background: rgba(255,255,255,0.12); color: #fff; }
  .icon-btn.active { background: #ffffff; color: #090a0e; }
  .icon-btn svg { width: 20px; height: 20px; }

  .avatar-btn {
    width: 36px; height: 36px; border-radius: 999px; border: 1.5px solid rgba(255,255,255,0.22);
    background: #8ab4f8; color: #090a0e; font-size: 13px; font-weight: 800;
    display: grid; place-items: center; cursor: pointer; position: relative;
    transition: transform 140ms ease, border-color 140ms ease;
  }
  .avatar-btn:hover { transform: scale(1.06); border-color: #ffffff; }
  .admin-dot {
    position: absolute; right: -2px; bottom: -2px; width: 11px; height: 11px; border-radius: 999px;
    background: var(--starlight); border: 2px solid #090a0e;
  }

  /* Mobile Category Strip (shows enabled tabs cleanly on phones) */
  .mobile-cat-strip {
    display: none; gap: 6px; overflow-x: auto; scrollbar-width: none;
    padding: 0 16px 12px; -webkit-overflow-scrolling: touch;
  }
  .mobile-cat-strip::-webkit-scrollbar { display: none; }
  .mobile-cat-pill {
    border: 1px solid var(--border); background: var(--surface); color: var(--muted);
    border-radius: 999px; padding: 7px 13px; font-size: 12.5px; font-weight: 650;
    cursor: pointer; white-space: nowrap; flex-shrink: 0;
  }
  .mobile-cat-pill.active { background: #fff; color: #090a0e; border-color: #fff; }

  /* ════════════════════════════════════════════════════════════════════════
     HOME FULL-BLEED HERO CAROUSEL (1:1 HomeScreen.kt)
     ════════════════════════════════════════════════════════════════════════ */
  .hero-showcase {
    position: relative; width: 100%; height: clamp(430px, 64vh, 590px);
    background: #090a0e; overflow: hidden; display: flex; align-items: flex-end;
  }
  .hero-backdrop {
    position: absolute; inset: 0; background-size: cover; background-position: center 20%;
    transition: opacity 320ms ease; pointer-events: none;
  }
  .hero-scrim-h {
    position: absolute; inset: 0; pointer-events: none;
    background: linear-gradient(90deg, #090a0e 0%, rgba(9,10,14,0.86) 28%, rgba(9,10,14,0.42) 54%, transparent 80%);
  }
  .hero-scrim-v {
    position: absolute; inset: 0; pointer-events: none;
    background: linear-gradient(180deg, transparent 0%, transparent 52%, rgba(9,10,14,0.74) 80%, #090a0e 100%);
  }
  .hero-inner {
    position: relative; z-index: 2; width: 100%; max-width: 1480px; margin: 0 auto;
    padding: 0 40px 36px; display: flex; align-items: flex-end; justify-content: space-between; gap: 24px;
  }
  .hero-meta-col { max-width: 580px; display: flex; flex-direction: column; gap: 12px; }
  .hero-clearlogo { max-width: 310px; max-height: 86px; width: auto; height: auto; object-fit: contain; object-position: left bottom; }
  .hero-title { margin: 0; font-size: clamp(28px, 4vw, 44px); font-weight: 800; line-height: 1.06; letter-spacing: -0.025em; }
  .hero-inline-meta {
    display: flex; align-items: center; gap: 10px; flex-wrap: wrap;
    font-size: 13.5px; font-weight: 600; color: rgba(245,245,247,0.86);
  }
  .imdb-star { color: var(--starlight); font-weight: 800; display: inline-flex; align-items: center; gap: 3px; }
  .hero-overview {
    margin: 0; font-size: 14px; line-height: 1.55; color: rgba(245,245,247,0.76);
    display: -webkit-box; -webkit-line-clamp: 3; -webkit-box-orient: vertical; overflow: hidden;
  }
  .hero-controls {
    display: inline-flex; align-items: center; gap: 8px; flex-shrink: 0;
    background: rgba(13, 15, 22, 0.72); backdrop-filter: blur(18px); -webkit-backdrop-filter: blur(18px);
    border: 1px solid rgba(255,255,255,0.12); border-radius: 999px; padding: 6px 8px;
  }
  .hero-arrow {
    width: 30px; height: 30px; border-radius: 999px; border: 0;
    background: rgba(255,255,255,0.08); color: #fff; font-size: 16px; cursor: pointer; display: grid; place-items: center;
  }
  .hero-arrow:hover { background: #fff; color: #090a0e; }
  .hero-dots { display: flex; align-items: center; gap: 6px; padding: 0 4px; }
  .hero-dot {
    width: 7px; height: 7px; border-radius: 999px; border: 0; padding: 0; cursor: pointer;
    background: rgba(255,255,255,0.34); transition: width 240ms ease, background 200ms ease;
  }
  .hero-dot.active { width: 22px; background: #ffffff; }

  /* ════════════════════════════════════════════════════════════════════════
     16:9 WIDESCREEN CINEMA SHELVES & GRIDS (1:1 TvCards.kt / CatalogScreen.kt)
     ════════════════════════════════════════════════════════════════════════ */
  .page-wrap {
    max-width: 1480px; margin: 0 auto;
    padding: calc(var(--safe-top) + 78px) 40px calc(var(--safe-bottom) + 72px);
    display: flex; flex-direction: column; gap: 26px;
  }
  .home-shelves-wrap {
    max-width: 1480px; margin: 0 auto;
    padding: 4px 40px calc(var(--safe-bottom) + 76px);
    display: flex; flex-direction: column; gap: 28px;
  }
  .shelf-section { display: flex; flex-direction: column; gap: 12px; }
  .shelf-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
  .shelf-head h2 { margin: 0; font-size: 19px; font-weight: 700; letter-spacing: -0.015em; }
  .shelf-row {
    display: flex; gap: 16px; overflow-x: auto; padding: 4px 2px 10px;
    -webkit-overflow-scrolling: touch; scroll-snap-type: x proximity; scrollbar-width: none;
  }
  .shelf-row::-webkit-scrollbar { display: none; }

  .card-169 {
    flex: 0 0 276px; scroll-snap-align: start;
    background: transparent; border: 0; padding: 0; color: var(--text);
    text-align: left; cursor: pointer; display: flex; flex-direction: column; gap: 8px;
  }
  .grid-169 {
    display: grid; grid-template-columns: repeat(auto-fill, minmax(256px, 1fr)); gap: 18px;
  }
  .grid-169 .card-169 { flex: none; width: 100%; }

  .thumb-169 {
    position: relative; width: 100%; aspect-ratio: 16 / 9; border-radius: 12px;
    overflow: hidden; background: linear-gradient(135deg, #1a1e2b, #0e1017);
    border: 1px solid rgba(255,255,255,0.08);
    transition: transform 180ms ease, border-color 180ms ease, box-shadow 180ms ease;
  }
  .thumb-169 img { width: 100%; height: 100%; object-fit: cover; object-position: center 20%; display: block; }
  .thumb-169::after {
    content: ""; position: absolute; inset: 0; pointer-events: none;
    background: linear-gradient(180deg, transparent 58%, rgba(9,10,14,0.45) 100%);
  }
  .card-169:hover .thumb-169 {
    transform: scale(1.035); border-color: rgba(255,255,255,0.75);
    box-shadow: 0 14px 32px rgba(0,0,0,0.65);
  }

  .card-fallback-title {
    position: absolute; inset: 0; display: grid; place-items: center; padding: 14px; text-align: center;
    font-size: 14px; font-weight: 700; color: var(--text);
  }
  .pill-tl {
    position: absolute; top: 8px; left: 8px; z-index: 2;
    font-size: 10px; font-weight: 800; letter-spacing: 0.04em; text-transform: uppercase;
    padding: 3px 7px; border-radius: 6px;
    background: rgba(10, 11, 15, 0.86); border: 1px solid rgba(245, 197, 24, 0.6); color: var(--starlight);
  }
  .pill-live {
    position: absolute; top: 8px; left: 8px; z-index: 2;
    font-size: 10px; font-weight: 800; letter-spacing: 0.06em; text-transform: uppercase;
    padding: 3px 8px; border-radius: 6px;
    background: rgba(229, 9, 20, 0.92); color: #ffffff;
    display: inline-flex; align-items: center; gap: 5px;
  }
  .pill-live::before { content: ""; width: 6px; height: 6px; border-radius: 999px; background: #fff; }
  .pill-watched {
    position: absolute; top: 8px; right: 8px; z-index: 2;
    font-size: 10px; font-weight: 800; letter-spacing: 0.04em;
    padding: 3px 7px; border-radius: 999px;
    background: rgba(6, 78, 59, 0.9); border: 1px solid rgba(48, 209, 88, 0.6); color: #86efac;
  }
  .cw-remove {
    position: absolute; top: 8px; right: 8px; z-index: 4;
    width: 26px; height: 26px; border-radius: 999px; border: 1px solid rgba(255,255,255,0.22);
    background: rgba(9, 10, 14, 0.8); color: #fff; font-size: 12px; cursor: pointer; display: grid; place-items: center;
  }
  .cw-remove:hover { background: var(--danger); border-color: var(--danger); }
  .progress-track { position: absolute; left: 0; right: 0; bottom: 0; height: 4px; background: rgba(255,255,255,0.2); z-index: 3; }
  .progress-fill { height: 100%; background: var(--player-accent); }

  .card-info { display: flex; flex-direction: column; gap: 2px; padding: 0 2px; }
  .card-title { font-size: 14px; font-weight: 600; color: var(--text); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  .card-sub { font-size: 12px; color: var(--muted); display: flex; align-items: center; gap: 6px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }

  /* Portrait Grid for Discover & Search (CineLite / DiscoverScreen.kt) */
  .poster-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(168px, 1fr)); gap: 18px; }
  .poster-card {
    background: transparent; border: 0; padding: 0; color: var(--text); text-align: left; cursor: pointer;
    display: flex; flex-direction: column; gap: 8px;
  }
  .poster-thumb {
    position: relative; width: 100%; aspect-ratio: 2 / 3; border-radius: 12px; overflow: hidden;
    background: linear-gradient(135deg, #1a1e2b, #0e1017); border: 1px solid rgba(255,255,255,0.08);
    transition: transform 180ms ease, border-color 180ms ease;
  }
  .poster-thumb img { width: 100%; height: 100%; object-fit: cover; display: block; }
  .poster-card:hover .poster-thumb { transform: scale(1.03); border-color: rgba(255,255,255,0.75); }

  /* ════════════════════════════════════════════════════════════════════════
     DISCOVER, NETWORKS & STUDIOS, LIVE SPORTS, LIBRARY
     ════════════════════════════════════════════════════════════════════════ */
  .page-header-row {
    display: flex; align-items: flex-end; justify-content: space-between; gap: 16px; flex-wrap: wrap;
    padding-bottom: 16px; border-bottom: 1px solid rgba(255,255,255,0.08);
  }
  .discover-eyebrow {
    font-size: 11px; font-weight: 800; letter-spacing: 0.12em; text-transform: uppercase;
    color: #e50914; display: inline-flex; align-items: center; gap: 6px; margin-bottom: 4px;
  }
  .page-h1 { margin: 0; font-size: clamp(24px, 3vw, 32px); font-weight: 800; letter-spacing: -0.02em; }
  .page-sub { margin: 4px 0 0; font-size: 13.5px; color: var(--muted); }

  .pill-group {
    display: inline-flex; gap: 4px; padding: 4px; border-radius: 999px;
    background: var(--surface); border: 1px solid var(--border); flex-wrap: wrap;
  }
  .pill-btn {
    border: 0; background: transparent; color: var(--muted);
    padding: 7px 14px; border-radius: 999px; font-size: 12.5px; font-weight: 650; cursor: pointer;
    transition: background 140ms ease, color 140ms ease; white-space: nowrap;
  }
  .pill-btn.active { background: #fff; color: #090a0e; }

  .genre-strip {
    display: flex; gap: 8px; overflow-x: auto; padding-bottom: 6px; scrollbar-width: none;
    -webkit-overflow-scrolling: touch;
  }
  .genre-strip::-webkit-scrollbar { display: none; }
  .genre-chip {
    border: 1px solid var(--border); background: var(--surface); color: var(--muted);
    border-radius: 999px; padding: 7px 14px; font-size: 12.5px; font-weight: 600;
    cursor: pointer; white-space: nowrap; flex-shrink: 0;
  }
  .genre-chip:hover { color: #fff; border-color: var(--border-strong); }
  .genre-chip.active { background: #fff; color: #090a0e; border-color: #fff; font-weight: 700; }

  .brands-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(195px, 1fr)); gap: 14px; }
  .brand-tile {
    position: relative; height: 108px; border-radius: 16px; border: 1px solid var(--border);
    background: var(--surface); color: #fff; cursor: pointer; overflow: hidden;
    display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 6px;
    transition: transform 160ms ease, border-color 160ms ease, background 160ms ease;
  }
  .brand-tile::before {
    content: ""; position: absolute; inset: 0; opacity: 0.14; pointer-events: none;
    background: radial-gradient(circle at 50% 0%, var(--brand-color, #ffffff), transparent 72%);
  }
  .brand-tile:hover { transform: translateY(-2px); border-color: rgba(255,255,255,0.55); background: var(--surface-2); }
  .brand-mono { font-size: 26px; font-weight: 900; letter-spacing: -0.03em; color: #ffffff; position: relative; z-index: 1; }
  .brand-label { font-size: 12px; font-weight: 600; color: var(--muted); position: relative; z-index: 1; }

  .stats-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 14px; }
  .stat-card {
    background: var(--surface); border: 1px solid var(--border); border-radius: 16px; padding: 18px 20px;
    display: flex; flex-direction: column; gap: 4px;
  }
  .stat-val { font-size: 28px; font-weight: 800; letter-spacing: -0.02em; }
  .stat-lbl { font-size: 12.5px; color: var(--muted); font-weight: 600; }

  .sport-pill {
    display: inline-flex; align-items: center; gap: 8px;
    border: 1px solid var(--border); background: var(--surface); color: #fff;
    border-radius: 999px; padding: 8px 15px; font-size: 13px; font-weight: 650;
    cursor: pointer; white-space: nowrap; flex-shrink: 0;
  }
  .sport-pill.active { background: #fff; color: #090a0e; border-color: #fff; }
  .live-count-badge {
    font-size: 10.5px; font-weight: 800; padding: 2px 7px; border-radius: 999px;
    background: rgba(255, 69, 58, 0.22); color: #ff6b6b;
  }
  .sport-pill.active .live-count-badge { background: #e50914; color: #fff; }

  /* ════════════════════════════════════════════════════════════════════════
     SETTINGS (Exact 5-Tab CineLite Two-Column Layout — SettingsScreen.kt)
     ════════════════════════════════════════════════════════════════════════ */
  .settings-layout { display: grid; grid-template-columns: 230px minmax(0, 1fr); gap: 22px; align-items: start; }
  .settings-nav {
    background: var(--surface); border: 1px solid var(--border); border-radius: 18px; padding: 8px;
    display: flex; flex-direction: column; gap: 4px; position: sticky; top: 84px;
  }
  .settings-nav-btn {
    border: 0; background: transparent; color: var(--muted); text-align: left;
    padding: 11px 14px; border-radius: 12px; font-size: 13.5px; font-weight: 650; cursor: pointer;
    display: flex; align-items: center; justify-content: space-between; gap: 8px;
  }
  .settings-nav-btn:hover { color: #fff; background: rgba(255,255,255,0.05); }
  .settings-nav-btn.active { background: #ffffff; color: #090a0e; }
  .count-pill {
    font-size: 11px; font-weight: 800; padding: 2px 7px; border-radius: 999px;
    background: rgba(255, 69, 58, 0.24); color: #ff8a80;
  }
  .settings-panel { display: flex; flex-direction: column; gap: 16px; }
  .card {
    background: var(--surface); border: 1px solid var(--border); border-radius: 18px; padding: 22px;
    display: flex; flex-direction: column; gap: 15px;
  }
  .card h3 { margin: 0; font-size: 17px; font-weight: 700; }
  .card p.muted { margin: 0; font-size: 13.5px; color: var(--muted); line-height: 1.5; }
  .eyebrow { font-size: 11px; font-weight: 800; letter-spacing: 0.1em; text-transform: uppercase; color: var(--dim); }
  .toggle-row {
    display: flex; align-items: center; justify-content: space-between; gap: 14px;
    padding: 13px 15px; border-radius: 14px; background: var(--surface-2); border: 1px solid rgba(255,255,255,0.06);
  }
  .toggle-row strong { display: block; font-size: 14px; }
  .toggle-row span { font-size: 12.5px; color: var(--muted); }
  .switch { width: 20px; height: 20px; accent-color: var(--player-accent); cursor: pointer; flex-shrink: 0; }

  .swatch-row { display: flex; gap: 10px; flex-wrap: wrap; align-items: center; }
  .swatch {
    width: 34px; height: 34px; border-radius: 999px; border: 2px solid rgba(255,255,255,0.2); cursor: pointer;
    display: grid; place-items: center; font-size: 13px; font-weight: 800; color: #fff;
  }
  .swatch.active { border-color: #ffffff; transform: scale(1.1); box-shadow: 0 0 0 2px rgba(255,255,255,0.28); }

  .order-row {
    display: flex; align-items: center; justify-content: space-between; gap: 10px;
    padding: 11px 14px; border-radius: 13px; background: var(--surface-2); border: 1px solid rgba(255,255,255,0.06);
  }
  .admin-item {
    background: var(--surface-2); border: 1px solid rgba(255,255,255,0.08);
    border-radius: 14px; padding: 14px; display: flex; flex-direction: column; gap: 10px;
  }
  .admin-item-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
  .code-pill {
    display: inline-flex; align-items: center; gap: 8px;
    font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 14px; font-weight: 800;
    padding: 6px 11px; border-radius: 10px; background: #090a0e; border: 1px solid rgba(255,255,255,0.16); color: #86efac;
  }
  .badge {
    display: inline-flex; align-items: center; justify-content: center;
    border-radius: 999px; padding: 3px 9px; font-size: 11px; font-weight: 800;
  }
  .b-feature { background: rgba(139,92,246,0.18); border: 1px solid rgba(167,139,250,0.45); color: var(--violet); }
  .b-option { background: rgba(14,165,233,0.18); border: 1px solid rgba(56,189,248,0.45); color: var(--sky); }
  .b-performance { background: rgba(16,185,129,0.18); border: 1px solid rgba(52,211,153,0.45); color: #6ee7b7; }
  .b-ui { background: rgba(245,158,11,0.18); border: 1px solid rgba(251,191,36,0.45); color: var(--amber); }
  .b-fix { background: rgba(244,63,94,0.18); border: 1px solid rgba(251,113,133,0.45); color: var(--rose); }
  .changelog-list { display: flex; flex-direction: column; gap: 8px; }
  .change-row {
    display: flex; align-items: flex-start; gap: 10px; padding: 10px 12px;
    border-radius: 12px; background: rgba(255,255,255,0.03); border: 1px solid rgba(255,255,255,0.06); font-size: 13px;
  }
  .change-row .badge { min-width: 98px; flex-shrink: 0; }

  /* ════════════════════════════════════════════════════════════════════════
     FULL-SCREEN CINEMATIC DETAIL VIEW & OVERLAYS (1:1 DetailScreen.kt)
     ════════════════════════════════════════════════════════════════════════ */
  .detail-overlay {
    position: fixed; inset: 0; z-index: 90; background: var(--bg);
    overflow-y: auto; -webkit-overflow-scrolling: touch;
  }
  .detail-bg-fixed {
    position: fixed; inset: 0; background-size: cover; background-position: center 20%;
    pointer-events: none; z-index: 0;
  }
  .detail-bg-scrim {
    position: fixed; inset: 0; pointer-events: none; z-index: 1;
    background:
      linear-gradient(90deg, rgba(9,10,14,0.92) 0%, rgba(9,10,14,0.68) 38%, rgba(9,10,14,0.22) 72%, rgba(9,10,14,0.12) 100%),
      linear-gradient(180deg, rgba(9,10,14,0.42) 0%, transparent 20%, rgba(9,10,14,0.72) 74%, #090a0e 100%);
  }
  .detail-topbar {
    position: sticky; top: 0; z-index: 10;
    padding: calc(var(--safe-top) + 14px) 32px 10px;
    display: flex; align-items: center; justify-content: space-between;
  }
  .detail-content {
    position: relative; z-index: 2; max-width: 1360px; margin: 0 auto;
    padding: 40px 44px calc(var(--safe-bottom) + 64px);
    display: flex; flex-direction: column; gap: 28px;
  }
  .detail-hero-box { max-width: 680px; display: flex; flex-direction: column; gap: 14px; padding-top: clamp(20px, 12vh, 140px); }
  .detail-logo { max-width: 340px; max-height: 92px; width: auto; object-fit: contain; object-position: left bottom; }
  .detail-title { margin: 0; font-size: clamp(28px, 4.2vw, 44px); font-weight: 800; line-height: 1.08; letter-spacing: -0.025em; }
  .detail-overview { margin: 0; font-size: 14.5px; line-height: 1.6; color: rgba(245,245,247,0.82); }
  .detail-cast { font-size: 12.5px; color: var(--muted); }

  .episodes-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(290px, 1fr)); gap: 16px; }
  .ep-card {
    background: rgba(19, 21, 28, 0.88); border: 1px solid rgba(255,255,255,0.1);
    border-radius: 14px; overflow: hidden; cursor: pointer; text-align: left; color: var(--text); padding: 0;
    display: flex; flex-direction: column; transition: transform 150ms ease, border-color 150ms ease;
  }
  .ep-card:hover { transform: translateY(-2px); border-color: rgba(255,255,255,0.55); }
  .ep-still { position: relative; width: 100%; aspect-ratio: 16/9; background: #141824; overflow: hidden; }
  .ep-still img { width: 100%; height: 100%; object-fit: cover; display: block; }
  .ep-num-badge {
    position: absolute; bottom: 8px; left: 8px; background: rgba(9,10,14,0.84);
    border: 1px solid rgba(255,255,255,0.18); border-radius: 6px; padding: 2px 7px; font-size: 11px; font-weight: 700;
  }
  .ep-body { padding: 12px 14px; display: flex; flex-direction: column; gap: 5px; }
  .ep-title { font-size: 14px; font-weight: 700; }
  .ep-desc { font-size: 12px; color: var(--muted); line-height: 1.45; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }

  .player-panel {
    background: rgba(12, 14, 20, 0.94); border: 1px solid rgba(255,255,255,0.14);
    border-radius: 18px; padding: 18px; display: flex; flex-direction: column; gap: 14px;
  }
  .player-wrap { border-radius: 14px; overflow: hidden; background: #000; position: relative; }
  .player-wrap video { width: 100%; max-height: 66vh; display: block; background: #000; }
  .stream-list { display: flex; flex-direction: column; gap: 8px; }
  .stream-btn {
    border: 1px solid var(--border); background: var(--surface-2); color: #fff;
    border-radius: 12px; padding: 11px 14px; text-align: left; cursor: pointer;
    display: flex; align-items: center; justify-content: space-between; gap: 10px; font-size: 13px; font-weight: 600;
  }
  .stream-btn.active { border-color: #fff; background: rgba(255,255,255,0.14); }

  /* Trailer / Category Grid / Stream Picker Lightbox */
  .modal-overlay {
    position: fixed; inset: 0; z-index: 120; background: rgba(4,5,9,0.88);
    backdrop-filter: blur(10px); -webkit-backdrop-filter: blur(10px);
    display: flex; align-items: center; justify-content: center;
    padding: calc(var(--safe-top) + 16px) 16px calc(var(--safe-bottom) + 16px);
  }
  .trailer-box {
    width: 100%; max-width: 920px; background: #0d1018; border: 1px solid rgba(255,255,255,0.16);
    border-radius: 20px; overflow: hidden;
  }
  .trailer-head {
    display: flex; align-items: center; justify-content: space-between; padding: 12px 18px;
    border-bottom: 1px solid var(--border);
  }
  .trailer-frame { width: 100%; aspect-ratio: 16 / 9; border: 0; display: block; background: #000; }

  /* Bottom Touch Bar (Phones / Small Tablets) */
  .bottom-nav {
    display: none; position: fixed; left: 0; right: 0; bottom: 0; z-index: 60;
    background: rgba(9, 10, 14, 0.94); backdrop-filter: blur(20px); -webkit-backdrop-filter: blur(20px);
    border-top: 1px solid var(--border);
    padding: 6px calc(var(--safe-right) + 6px) calc(var(--safe-bottom) + 6px) calc(var(--safe-left) + 6px);
    justify-content: space-around; gap: 4px;
  }
  .bottom-tab {
    flex: 1; border: 0; background: transparent; color: var(--muted);
    min-height: 44px; border-radius: 12px; font-size: 11px; font-weight: 700; cursor: pointer;
    display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 3px;
  }
  .bottom-tab.active { background: rgba(255,255,255,0.12); color: #ffffff; }

  .spinner {
    width: 26px; height: 26px; border-radius: 999px;
    border: 2.5px solid rgba(255,255,255,0.18); border-top-color: #ffffff;
    animation: spin 750ms linear infinite; margin: 28px auto;
  }
  @keyframes spin { to { transform: rotate(360deg); } }

  @media (max-width: 960px) {
    .topbar { padding: calc(var(--safe-top) + 8px) 16px 14px; }
    .nav-pills { display: none; }
    .mobile-cat-strip { display: flex; }
    .bottom-nav { display: flex; }
    .brand-wordmark { height: 14px; }
    .hero-showcase { height: clamp(390px, 56vh, 490px); }
    .hero-inner { padding: 0 18px 24px; flex-direction: column; align-items: flex-start; gap: 14px; }
    .home-shelves-wrap { padding: 4px 16px calc(var(--safe-bottom) + 84px); }
    .page-wrap { padding: calc(var(--safe-top) + 68px) 16px calc(var(--safe-bottom) + 84px); }
    .card-169 { flex-basis: 218px; }
    .grid-169 { grid-template-columns: repeat(auto-fill, minmax(175px, 1fr)); gap: 12px; }
    .poster-grid { grid-template-columns: repeat(auto-fill, minmax(136px, 1fr)); gap: 12px; }
    .settings-layout { grid-template-columns: 1fr; }
    .settings-nav { position: static; flex-direction: row; overflow-x: auto; }
    .settings-nav-btn { white-space: nowrap; }
    .stats-grid { grid-template-columns: 1fr; }
    .detail-content { padding: 20px 18px calc(var(--safe-bottom) + 64px); }
    .detail-topbar { padding: calc(var(--safe-top) + 12px) 16px 8px; }
    .auth-card { padding: 22px 18px; }
    .cat-picker-grid { grid-template-columns: 1fr; }
  }
</style>
</head>
<body>
<div class="ambient" aria-hidden="true"></div>
<div id="toast" class="toast hidden" role="status" aria-live="polite"></div>

<!-- ═══════════════════════════════════════════════════════════════════════════
     SCREEN 1: EXCLUSIVE ONBOARDING & SIGN-IN GATE (1:1 Mac & Chromecast)
     ═══════════════════════════════════════════════════════════════════════════ -->
<div id="authView" class="auth-shell">
  <div class="auth-top-lang">
    <div class="lang-pill" role="group" aria-label="Language">
      <button type="button" data-set-lang="en" class="active">EN</button>
      <button type="button" data-set-lang="fr">FR</button>
    </div>
  </div>

  <div class="auth-card">
    <div class="auth-header">
      <div class="auth-brand-row">
        ${CONCEPT1_EMBLEM_SVG}
        <div>
          <h1 data-i18n="welcomeTitle">Welcome to Andromeda</h1>
          <p id="authModeSubtitle" data-i18n="subNew">Private Access Activation</p>
        </div>
      </div>
      <div class="step-pills">
        <span id="stepBadge1" class="step-pill active" data-i18n="step1">1. Access</span>
        <span id="stepBadge2" class="step-pill" data-i18n="step2">2. Preferences</span>
      </div>
    </div>
    <div class="auth-divider"></div>

    <!-- Step 1: Access -->
    <div id="authStep1" style="display:flex;flex-direction:column;gap:16px;">
      <div class="info-callout">
        <span class="dot-i">i</span>
        <span data-i18n="inviteCallout">Andromeda is invite-only. Please contact your Admin to request your account and a one-time access code.</span>
      </div>

      <div class="seg-tabs" role="tablist" aria-label="Sign-in mode">
        <button type="button" class="seg-tab active" role="tab" data-auth-mode="new" data-i18n="modeNew">New Viewer</button>
        <button type="button" class="seg-tab" role="tab" data-auth-mode="returning" data-i18n="modeReturning">Returning Viewer</button>
        <button type="button" class="seg-tab" role="tab" data-auth-mode="admin" data-i18n="modeAdmin">Admin</button>
      </div>

      <!-- Viewer Pane (New & Returning) -->
      <div id="viewerAuthPane" style="display:flex;flex-direction:column;gap:14px;">
        <p id="viewerModeNotice" class="notice-text"></p>
        <form id="redeemForm" style="display:flex;flex-direction:column;gap:12px;">
          <div class="field-group">
            <label class="field-label" for="inviteCodeInput" data-i18n="inviteCodeLabel">One-Time Access Code</label>
            <input id="inviteCodeInput" class="input input-code" type="text" placeholder="ANDR-XXXX-XXXX" maxlength="14" autocomplete="off" autocapitalize="characters" spellcheck="false" required>
          </div>
          <div class="btn-row">
            <button id="redeemSubmitBtn" class="btn btn-primary" type="submit" data-i18n="redeemNewBtn">Activate Account</button>
            <button id="toggleRequestCardBtn" class="btn btn-secondary" type="button" data-i18n="requestCodeToggle">Request Code</button>
          </div>
        </form>
        <div id="redeemFeedback" class="status-banner hidden"></div>

        <form id="requestCodeForm" class="request-card hidden">
          <h3 id="requestCardTitle" data-i18n="requestCardTitleNew">Request an Account &amp; Access Code</h3>
          <p data-i18n="requestCardDesc">Enter your real name so your Admin knows it's you. Once approved, your Admin will text you your one-time access code.</p>
          <input class="hp-field" id="reqHoneypot" name="website" tabindex="-1" autocomplete="off">
          <div class="field-group">
            <label class="field-label" for="reqNameInput" data-i18n="reqNameLabel">Your Real Name</label>
            <input id="reqNameInput" class="input" type="text" maxlength="32" placeholder="e.g. Alex" required>
          </div>
          <div class="field-group">
            <label class="field-label" for="reqNoteInput" data-i18n="reqNoteLabel">Short Note (optional)</label>
            <input id="reqNoteInput" class="input" type="text" maxlength="120" placeholder="e.g. iPhone Safari">
          </div>
          <button id="reqSubmitBtn" class="btn btn-emerald btn-rect btn-full" type="submit" data-i18n="reqSendBtn">Send Request to Admin</button>
          <div id="reqFeedback" class="status-banner hidden"></div>
        </form>
      </div>

      <!-- Admin Pane -->
      <div id="adminAuthPane" class="hidden" style="display:flex;flex-direction:column;gap:14px;">
        <p class="notice-text" data-i18n="adminNotice">Sign in with your Andromeda Admin passcode to access your synced profile, Streaming Vault, Live Sports add-ons, Pending Code Requests, and Managed Accounts.</p>
        <form id="adminLoginForm" style="display:flex;flex-direction:column;gap:12px;">
          <div class="field-group">
            <label class="field-label" for="adminPassInput" data-i18n="adminPassLabel">Admin Passcode</label>
            <div class="pw-wrap">
              <input id="adminPassInput" class="input" type="password" placeholder="••••••••" autocomplete="current-password" required>
              <button id="toggleAdminPassBtn" class="pw-toggle" type="button">Show</button>
            </div>
          </div>
          <button id="adminLoginSubmitBtn" class="btn btn-primary btn-full" type="submit" data-i18n="adminSignInBtn">Sign In as Admin</button>
        </form>
        <div id="adminLoginFeedback" class="status-banner hidden"></div>
      </div>
    </div>

    <!-- Step 2: Preferences / Account Restored -->
    <div id="welcomeStepPane" class="hidden" style="display:flex;flex-direction:column;gap:14px;">
      <div id="welcomeBanner" class="status-banner status-ok"></div>
      <div>
        <div class="field-label" style="margin-bottom:8px;" data-i18n="whatSeeTitle">What do you want to see?</div>
        <div id="welcomeCatGrid" class="cat-picker-grid"></div>
      </div>
      <button id="finishWelcomeBtn" class="btn btn-primary btn-full" type="button" data-i18n="startWatchingBtn">Start Watching</button>
    </div>

    <div class="auth-footer-links">
      <a href="/download" data-i18n="getAppsLink">Get Mac &amp; Chromecast Apps →</a>
      <span id="authPwaTip" data-i18n="authPwaTip">Safari: Share → Add to Home Screen</span>
    </div>
  </div>
</div>

<!-- ═══════════════════════════════════════════════════════════════════════════
     SCREEN 2: FULL AUTHENTICATED ANDROMEDA CINEMA SHELL (1:1 Mac & Chromecast)
     ═══════════════════════════════════════════════════════════════════════════ -->
<div id="appShell" class="hidden">
  <header id="topbar" class="topbar">
    <div class="topbar-inner">
      <a class="brand-static" href="#home" data-tab="home" aria-label="Andromeda">
        ${CONCEPT1_WORDMARK_SVG}
      </a>

      <nav id="desktopNavPills" class="nav-pills" aria-label="Main navigation"></nav>

      <div class="top-right">
        <button id="navSearchBtn" class="icon-btn" type="button" data-tab="search" aria-label="Search">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round"><circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/></svg>
        </button>
        <button id="navSettingsBtn" class="icon-btn" type="button" data-tab="settings" aria-label="Settings">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 0 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 0 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 0 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 0 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9c.26.6.85 1 1.51 1H21a2 2 0 0 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1Z"/></svg>
        </button>
        <button id="headerProfileBtn" class="avatar-btn" type="button" data-tab="settings" title="Profile & Settings">
          <span id="headerAvatarLetter">A</span>
          <span id="headerAdminDot" class="admin-dot hidden" title="Admin"></span>
        </button>
      </div>
    </div>
  </header>

  <!-- HOME VIEW (Full-Bleed Hero + Ordered 16:9 Shelves) -->
  <section id="view-home">
    <div id="heroShowcase" class="hero-showcase">
      <div id="heroBackdrop" class="hero-backdrop"></div>
      <div class="hero-scrim-h"></div>
      <div class="hero-scrim-v"></div>
      <div class="hero-inner">
        <div class="hero-meta-col">
          <img id="heroClearlogo" class="hero-clearlogo hidden" alt="">
          <h1 id="heroTitle" class="hero-title">Andromeda</h1>
          <div id="heroInlineMeta" class="hero-inline-meta"></div>
          <p id="heroOverview" class="hero-overview"></p>
          <div class="btn-row">
            <button id="heroPlayBtn" class="btn btn-primary" type="button">▶ Play</button>
            <button id="heroTrailerBtn" class="btn btn-secondary hidden" type="button">▶ Trailer</button>
            <button id="heroMoreInfoBtn" class="btn btn-secondary" type="button">More Info</button>
          </div>
        </div>
        <div id="heroControls" class="hero-controls hidden">
          <button id="heroPrevBtn" class="hero-arrow" type="button" aria-label="Previous">‹</button>
          <div id="heroDots" class="hero-dots"></div>
          <button id="heroNextBtn" class="hero-arrow" type="button" aria-label="Next">›</button>
        </div>
      </div>
    </div>
    <div id="mobileHomeCats" class="mobile-cat-strip" style="margin-top:8px;"></div>
    <div id="homeShelvesContainer" class="home-shelves-wrap">
      <div class="spinner"></div>
    </div>
  </section>

  <!-- DISCOVER VIEW (Live TMDB Catalog + 24 Genres + Networks & Studios) -->
  <section id="view-discover" class="hidden">
    <div class="page-wrap">
      <div id="discoverBrandHeader" class="hidden" style="display:flex;align-items:center;gap:12px;flex-wrap:wrap;">
        <button id="discoverBrandBackBtn" class="btn btn-secondary btn-sm" type="button">← Back</button>
        <div>
          <div id="discoverBrandEyebrow" class="discover-eyebrow">NETWORK</div>
          <h1 id="discoverBrandName" class="page-h1"></h1>
        </div>
      </div>

      <div id="discoverMainHeader" class="page-header-row">
        <div>
          <div class="discover-eyebrow" data-i18n="discoverEyebrow">✦ LIVE TMDB CATALOG</div>
          <h1 class="page-h1" data-i18n="discoverHeading">All Movies &amp; TV Shows</h1>
          <p class="page-sub" data-i18n="discoverSubtitle">Browse trending, top-rated, and curated titles across every genre, network, and studio.</p>
        </div>
        <div style="display:flex;align-items:center;gap:10px;flex-wrap:wrap;">
          <div id="discoverFilterPills" class="pill-group">
            <button class="pill-btn active" type="button" data-disc-filter="all" data-i18n="discAll">All</button>
            <button class="pill-btn" type="button" data-disc-filter="movies" data-i18n="navMovies">Movies</button>
            <button class="pill-btn" type="button" data-disc-filter="tv" data-i18n="navShows">TV Shows</button>
            <button class="pill-btn" type="button" data-disc-filter="brands" data-i18n="discBrands">Networks &amp; Studios</button>
          </div>
          <button id="discoverSortBtn" class="btn btn-secondary btn-sm" type="button">Most Popular</button>
        </div>
      </div>

      <div id="discoverBrandMediaRow" class="hidden" style="display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap;">
        <div id="discoverBrandMediaPills" class="pill-group"></div>
        <button id="discoverBrandSortBtn" class="btn btn-secondary btn-sm" type="button">Most Popular</button>
      </div>

      <div id="discoverGenreStrip" class="genre-strip"></div>

      <!-- Networks & Studios Hub -->
      <div id="discoverBrandsHub" class="hidden" style="display:flex;flex-direction:column;gap:28px;">
        <div>
          <div class="shelf-head" style="margin-bottom:12px;"><h2 data-i18n="streamingNetworks">Streaming Networks</h2></div>
          <div id="networksGrid" class="brands-grid"></div>
        </div>
        <div>
          <div class="shelf-head" style="margin-bottom:12px;"><h2 data-i18n="filmStudios">Film Studios</h2></div>
          <div id="studiosGrid" class="brands-grid"></div>
        </div>
      </div>

      <div id="discoverResultsGrid" class="poster-grid"></div>
      <div id="discoverLoadMoreWrap" class="hidden" style="display:flex;justify-content:center;">
        <button id="discoverLoadMoreBtn" class="btn btn-secondary" type="button" data-i18n="loadMoreBtn">Load More</button>
      </div>
    </div>
  </section>

  <!-- CATEGORY SHELVES VIEW (Movies, TV Shows, Anime, Documentary) -->
  <section id="view-category" class="hidden">
    <div class="page-wrap">
      <div id="mobileCatStripAlt" class="mobile-cat-strip" style="padding:0;"></div>
      <div class="page-header-row">
        <div>
          <h1 id="categoryViewTitle" class="page-h1">Movies</h1>
        </div>
      </div>
      <div id="categoryShelvesContainer" style="display:flex;flex-direction:column;gap:28px;"></div>
    </div>
  </section>

  <!-- CATEGORY "MORE" PAGINATED GRID VIEW -->
  <section id="view-more-grid" class="hidden">
    <div class="page-wrap">
      <div class="page-header-row">
        <div style="display:flex;align-items:center;gap:14px;flex-wrap:wrap;">
          <button id="moreGridBackBtn" class="btn btn-secondary btn-sm" type="button">← Back</button>
          <div>
            <div id="moreGridEyebrow" class="eyebrow">MOVIES</div>
            <h1 id="moreGridTitle" class="page-h1">Trending Now</h1>
          </div>
        </div>
        <button id="moreGridSortBtn" class="btn btn-secondary btn-sm" type="button">Most Popular</button>
      </div>
      <div id="moreGridItems" class="grid-169"></div>
      <div id="moreGridLoadWrap" style="display:flex;justify-content:center;">
        <button id="moreGridLoadMoreBtn" class="btn btn-secondary" type="button" data-i18n="loadMoreBtn">Load More</button>
      </div>
    </div>
  </section>

  <!-- LIVE SPORTS VIEW (1:1 LiveSportsScreen.kt) -->
  <section id="view-sports" class="hidden">
    <div class="page-wrap">
      <div class="page-header-row">
        <div>
          <h1 class="page-h1" data-i18n="navSports">Live Sports</h1>
          <p id="sportsSummarySub" class="page-sub"></p>
        </div>
        <button id="sportsRefreshBtn" class="btn btn-secondary btn-sm" type="button" data-i18n="refreshBtn">Refresh</button>
      </div>
      <div id="sportsPillsRow" class="genre-strip"></div>
      <div id="sportsUnconfiguredCard" class="card hidden" style="max-width:520px;margin:20px auto;text-align:center;align-items:center;">
        <h3 data-i18n="sportsUnconfTitle">Live Sports Not Configured Yet</h3>
        <p class="muted" data-i18n="sportsUnconfBody">Connect a Stremio Live Sports add-on in Settings → Admin to unlock live matches and streams across all devices.</p>
        <button id="sportsGoAdminBtn" class="btn btn-primary hidden" type="button">Configure in Settings → Admin</button>
      </div>
      <div id="sportsLiveSection" class="shelf-section hidden">
        <div class="shelf-head"><h2 data-i18n="sportsLiveNow">Live Now</h2></div>
        <div id="sportsLiveGrid" class="grid-169"></div>
      </div>
      <div id="sportsUpcomingSection" class="shelf-section hidden">
        <div class="shelf-head"><h2 data-i18n="sportsUpcoming">Upcoming Today</h2></div>
        <div id="sportsUpcomingGrid" class="grid-169"></div>
      </div>
      <p id="sportsEmptyMsg" class="muted hidden" style="color:var(--muted);"></p>
    </div>
  </section>

  <!-- LIBRARY VIEW (1:1 SimklScreen.kt stats + filters + search + sort) -->
  <section id="view-library" class="hidden">
    <div class="page-wrap">
      <div class="page-header-row">
        <div>
          <div style="display:flex;align-items:center;gap:10px;flex-wrap:wrap;">
            <h1 class="page-h1" data-i18n="navLibrary">Library</h1>
            <span id="librarySimklBadge" class="badge b-performance hidden"></span>
          </div>
          <p id="librarySyncSub" class="page-sub" data-i18n="librarySub">Synced across your Mac, Chromecast, and Web devices.</p>
        </div>
        <button id="librarySyncBtn" class="btn btn-secondary btn-sm" type="button" data-i18n="syncNowBtn">Sync Cloud</button>
      </div>

      <div id="librarySyncAlert" class="status-banner hidden"></div>

      <div class="stats-grid">
        <div class="stat-card"><span id="statMoviesVal" class="stat-val">0</span><span class="stat-lbl" data-i18n="statMovies">Movies Watched</span></div>
        <div class="stat-card"><span id="statEpsVal" class="stat-val">0</span><span class="stat-lbl" data-i18n="statEpisodes">Episodes Watched</span></div>
        <div class="stat-card"><span id="statHoursVal" class="stat-val">0h</span><span class="stat-lbl" data-i18n="statHours">Hours Watched</span></div>
      </div>

      <div style="display:flex;align-items:center;justify-content:space-between;gap:12px;flex-wrap:wrap;">
        <div style="display:flex;gap:10px;flex-wrap:wrap;">
          <div class="pill-group" id="libStatusPills">
            <button class="pill-btn active" type="button" data-lib-status="all" data-i18n="discAll">All</button>
            <button class="pill-btn" type="button" data-lib-status="watching" data-i18n="cwHeading">Currently Watching</button>
            <button class="pill-btn" type="button" data-lib-status="watchlist" data-i18n="libWatchlist">Watchlist</button>
            <button class="pill-btn" type="button" data-lib-status="watched" data-i18n="libWatched">Watched</button>
            <button class="pill-btn" type="button" data-lib-status="favorites" data-i18n="libFavorites">Favorites</button>
          </div>
          <div class="pill-group" id="libTypePills">
            <button class="pill-btn active" type="button" data-lib-type="all" data-i18n="discAll">All</button>
            <button class="pill-btn" type="button" data-lib-type="movie" data-i18n="navMovies">Movies</button>
            <button class="pill-btn" type="button" data-lib-type="series" data-i18n="navShows">TV Shows</button>
            <button class="pill-btn" type="button" data-lib-type="anime" data-i18n="navAnime">Anime</button>
          </div>
        </div>
        <div style="display:flex;gap:8px;align-items:center;flex:1;max-width:360px;">
          <input id="libSearchInput" class="input" style="min-height:36px;font-size:13px;" type="search" placeholder="Filter library…">
          <button id="libSortBtn" class="btn btn-secondary btn-sm" type="button">Recent</button>
        </div>
      </div>

      <div id="libraryGrid" class="grid-169"></div>
      <p id="libraryEmpty" class="muted hidden" style="color:var(--muted);font-size:14px;" data-i18n="libEmpty">Your watched titles and progress synced from Mac, Chromecast, and Web will appear here.</p>
    </div>
  </section>

  <!-- SEARCH VIEW (1:1 SearchScreen.kt) -->
  <section id="view-search" class="hidden">
    <div class="page-wrap">
      <div class="page-header-row">
        <div>
          <h1 class="page-h1" data-i18n="navSearch">Search</h1>
          <p class="page-sub" data-i18n="searchSub">Movies, TV Shows, Anime &amp; Documentaries</p>
        </div>
        <div class="pill-group" id="searchTypePills">
          <button class="pill-btn active" type="button" data-search-type="all" data-i18n="discAll">All</button>
          <button class="pill-btn" type="button" data-search-type="movie" data-i18n="navMovies">Movies</button>
          <button class="pill-btn" type="button" data-search-type="series" data-i18n="navShows">TV Shows</button>
        </div>
      </div>
      <form id="searchForm" style="display:flex;gap:10px;">
        <input id="searchInput" class="input" type="search" placeholder="Search movies, series, anime…" autocomplete="off">
        <button class="btn btn-primary btn-rect" type="submit" data-i18n="navSearch">Search</button>
      </form>
      <div id="searchStatus" style="font-size:13px;color:var(--muted);"></div>
      <div id="searchGrid" class="poster-grid"></div>
    </div>
  </section>

  <!-- SETTINGS VIEW (Exact 5 Tabs: General | Home page | Connections | Player | Admin) -->
  <section id="view-settings" class="hidden">
    <div class="page-wrap">
      <div class="settings-layout">
        <div class="settings-nav" role="tablist">
          <button class="settings-nav-btn active" type="button" data-settings-tab="general" data-i18n="setGeneral">General</button>
          <button class="settings-nav-btn" type="button" data-settings-tab="homepage" data-i18n="setHomePage">Home page</button>
          <button class="settings-nav-btn" type="button" data-settings-tab="connections" data-i18n="setConnections">Connections</button>
          <button class="settings-nav-btn" type="button" data-settings-tab="player" data-i18n="setPlayer">Player</button>
          <button id="adminSettingsTabBtn" class="settings-nav-btn hidden" type="button" data-settings-tab="admin">
            <span data-i18n="setAdmin">Admin</span>
            <span id="adminPendingCountPill" class="count-pill hidden">0</span>
          </button>
        </div>

        <div class="settings-panel">
          <!-- 1. GENERAL -->
          <div id="settings-general" style="display:flex;flex-direction:column;gap:16px;">
            <div class="card">
              <div class="eyebrow" data-i18n="setGeneral">General</div>
              <h3 data-i18n="setGeneralTitle">Language, Categories &amp; Profile</h3>
              <div class="toggle-row">
                <div><strong data-i18n="prefLang">Language</strong><span data-i18n="prefLangDesc">Switch Andromeda between English and French</span></div>
                <div class="lang-pill">
                  <button type="button" data-set-lang="en" class="active">EN</button>
                  <button type="button" data-set-lang="fr">FR</button>
                </div>
              </div>
              <div>
                <div class="field-label" style="margin-bottom:8px;" data-i18n="enabledCatsLabel">Enabled Content Categories (Synced across Mac, TV &amp; Web)</div>
                <div id="settingsCatGrid" class="cat-picker-grid"></div>
              </div>
              <div style="border-top:1px solid var(--border);padding-top:14px;display:flex;flex-direction:column;gap:12px;">
                <div class="field-group">
                  <label class="field-label" for="profileNameInput" data-i18n="usernameLabel">Profile Name</label>
                  <input id="profileNameInput" class="input" type="text" maxlength="32">
                </div>
                <div class="field-group">
                  <span class="field-label" data-i18n="avatarColorLabel">Avatar Color</span>
                  <div id="avatarSwatchRow" class="swatch-row"></div>
                </div>
                <div class="btn-row">
                  <button id="saveProfileBtn" class="btn btn-primary btn-sm" type="button" data-i18n="saveProfileBtn">Save &amp; Sync</button>
                  <button id="pullCloudBtn" class="btn btn-secondary btn-sm" type="button" data-i18n="syncNowBtn">Sync Cloud</button>
                  <button id="signOutBtn" class="btn btn-danger btn-sm" type="button" data-i18n="signOutBtn">Log Out</button>
                </div>
                <div id="profileSaveMsg" class="status-banner hidden"></div>
              </div>
            </div>

            <div class="card">
              <div style="display:flex;justify-content:space-between;align-items:center;gap:10px;flex-wrap:wrap;">
                <div>
                  <div class="eyebrow" data-i18n="appUpdatesEyebrow">APP UPDATES &amp; INSTALL</div>
                  <h3 id="relVersionTitle">Andromeda</h3>
                  <div style="font-size:12.5px;color:var(--muted);margin-top:2px;" id="relDateSub">Checking latest release…</div>
                </div>
                <div class="btn-row">
                  <button id="checkUpdatesBtn" class="btn btn-secondary btn-sm" type="button" data-i18n="checkUpdatesBtn">Check for Updates</button>
                  <a class="btn btn-primary btn-sm" href="/download" data-i18n="downloadPortalBtn">Download Portal →</a>
                </div>
              </div>
              <div id="relChanges" class="changelog-list"></div>
              <div class="admin-item" style="font-size:12.5px;color:var(--muted);">
                <strong style="color:#fff;">Install as App (iPhone, iPad &amp; Mac Safari)</strong>
                <span>iPhone / iPad: Tap <b>Share → Add to Home Screen</b>. Mac Safari: <b>File → Add to Dock…</b></span>
              </div>
            </div>
          </div>

          <!-- 2. HOME PAGE ORDER -->
          <div id="settings-homepage" class="card hidden">
            <div style="display:flex;justify-content:space-between;align-items:center;gap:10px;flex-wrap:wrap;">
              <div>
                <div class="eyebrow" data-i18n="setHomePage">Home page</div>
                <h3 data-i18n="homeOrderTitle">Home Row Order</h3>
              </div>
              <button id="resetHomeOrderBtn" class="btn btn-secondary btn-sm" type="button" data-i18n="resetOrderBtn">Reset Order</button>
            </div>
            <p class="muted" data-i18n="homeOrderDesc">Arrange your Home shelves in your preferred order. Changes sync to your Mac and Chromecast automatically.</p>
            <div id="homeOrderList" style="display:flex;flex-direction:column;gap:8px;"></div>
          </div>

          <!-- 3. CONNECTIONS -->
          <div id="settings-connections" class="card hidden">
            <div class="eyebrow" data-i18n="setConnections">Connections</div>
            <h3>Andromeda Cloud &amp; Simkl Sync</h3>
            <p class="muted">Your watch progress, preferences, home layout, and player settings sync automatically across macOS, Android TV, and the Web App.</p>
            <div class="toggle-row">
              <div><strong>Andromeda Cloud Account</strong><span id="connCloudSub">Connected</span></div>
              <span class="badge b-performance">Connected</span>
            </div>
            <div class="toggle-row">
              <div><strong>Simkl Watch Tracking</strong><span id="connSimklSub">Connect Simkl on Mac or Chromecast to sync your Simkl profile automatically.</span></div>
              <span id="connSimklBadge" class="badge b-option">Synced</span>
            </div>
            <div class="btn-row">
              <button id="connSyncNowBtn" class="btn btn-primary btn-sm" type="button" data-i18n="syncNowBtn">Sync Cloud</button>
            </div>
          </div>

          <!-- 4. PLAYER -->
          <div id="settings-player" class="card hidden">
            <div class="eyebrow" data-i18n="setPlayer">Player</div>
            <h3 data-i18n="playbackTitle">Playback, Quality &amp; Accent Colour</h3>
            <div class="toggle-row" style="flex-wrap:wrap;">
              <div><strong data-i18n="prefQuality">Preferred Quality</strong><span data-i18n="prefQualityDesc">Automatically prioritize streams matching this resolution</span></div>
              <div id="qualityPills" class="pill-group">
                <button class="pill-btn" type="button" data-qual="Auto">Auto</button>
                <button class="pill-btn" type="button" data-qual="4K">4K</button>
                <button class="pill-btn active" type="button" data-qual="1080p">1080p</button>
                <button class="pill-btn" type="button" data-qual="720p">720p</button>
                <button class="pill-btn" type="button" data-qual="480p">480p</button>
              </div>
            </div>
            <div class="field-group">
              <span class="field-label" data-i18n="accentLabel">Accent Colour</span>
              <div id="accentSwatchRow" class="swatch-row"></div>
            </div>
            <div class="field-group">
              <label class="field-label" for="prefSubLangSelect" data-i18n="subLangLabel">Preferred Subtitle Language</label>
              <select id="prefSubLangSelect" class="select">
                <option value="eng">English</option>
                <option value="fre">Français</option>
                <option value="off">Off</option>
              </select>
            </div>
            <div class="toggle-row">
              <div><strong data-i18n="prefAutoNext">Auto-Play Next Episode</strong><span data-i18n="prefAutoNextDesc">Automatically queue the next episode near credits</span></div>
              <input id="prefAutoNextToggle" class="switch" type="checkbox">
            </div>
            <div class="btn-row">
              <button id="savePlaybackBtn" class="btn btn-primary btn-sm" type="button" data-i18n="saveBtn">Save Preferences</button>
            </div>
            <div id="playbackSaveMsg" class="status-banner hidden"></div>
          </div>

          <!-- 5. ADMIN CONSOLE (STRICTLY Admin Session Only) -->
          <div id="settings-admin" class="hidden" style="display:flex;flex-direction:column;gap:16px;">
            <div class="card">
              <div style="display:flex;justify-content:space-between;align-items:center;gap:10px;flex-wrap:wrap;">
                <div>
                  <div class="eyebrow">ADMIN CONSOLE</div>
                  <h3 data-i18n="adminPendingTitle">Pending Code Requests</h3>
                </div>
                <div class="btn-row">
                  <button id="adminRefreshBtn" class="btn btn-secondary btn-sm" type="button">Refresh</button>
                  <a class="btn btn-secondary btn-sm" href="/admin/phone">Phone Push Alerts →</a>
                  <button id="adminTestPushBtn" class="btn btn-secondary btn-sm" type="button">Test Push</button>
                </div>
              </div>
              <div id="adminBannerMsg" class="status-banner hidden"></div>
              <div id="adminPendingList" style="display:flex;flex-direction:column;gap:10px;"></div>
            </div>

            <div class="card">
              <div class="eyebrow">MANAGED ACCOUNTS</div>
              <h3 data-i18n="adminCreateViewerTitle">Create Viewer &amp; One-Time Code</h3>
              <form id="adminCreateUserForm" style="display:flex;gap:10px;flex-wrap:wrap;">
                <input id="adminNewUserInput" class="input" style="flex:1;min-width:180px;" type="text" maxlength="32" placeholder="Viewer name (e.g. Sarah)" required>
                <button class="btn btn-primary btn-rect" type="submit">Create &amp; Generate Code</button>
              </form>
              <div id="adminUsersList" style="display:flex;flex-direction:column;gap:10px;margin-top:4px;"></div>
            </div>

            <div class="card">
              <div class="eyebrow">LIVE SPORTS ADD-ONS</div>
              <h3>Stremio Sports Add-on Connector</h3>
              <p class="muted">Paste any Stremio Live Sports add-on <code>manifest.json</code> URL to enable Live Sports across Mac, Chromecast, and Web.</p>
              <form id="adminSportsAddonForm" style="display:flex;gap:10px;flex-wrap:wrap;">
                <input id="adminSportsUrlInput" class="input" style="flex:1;min-width:220px;" type="url" placeholder="https://.../manifest.json" required>
                <button id="adminSportsAddBtn" class="btn btn-primary btn-rect" type="submit">Add Add-on</button>
              </form>
              <div id="adminSportsAddonsList" style="display:flex;flex-direction:column;gap:10px;"></div>
            </div>

            <div class="card">
              <div class="eyebrow">STREAMING VAULT &amp; SERVER</div>
              <h3>TorBox Vault, TMDB &amp; Stream Routing</h3>
              <form id="adminTorboxForm" style="display:flex;gap:10px;flex-wrap:wrap;">
                <input id="adminTorboxInput" class="input" style="flex:1;min-width:200px;" type="password" placeholder="Paste TorBox API key">
                <button class="btn btn-secondary btn-rect" type="submit">Save TorBox Key</button>
              </form>
              <form id="adminTmdbForm" style="display:flex;gap:10px;flex-wrap:wrap;">
                <input id="adminTmdbInput" class="input" style="flex:1;min-width:200px;" type="password" placeholder="Paste TMDB v3 API key / Read Token">
                <button class="btn btn-secondary btn-rect" type="submit">Save TMDB Key</button>
              </form>
              <div class="toggle-row" style="flex-wrap:wrap;">
                <div>
                  <strong>Stream Routing Mode</strong>
                  <span id="adminRoutingDesc">Choose Direct TorBox or Proxied through Andromeda Cloud</span>
                </div>
                <div class="btn-row">
                  <button id="routeDirectBtn" class="btn btn-secondary btn-sm" type="button">Direct</button>
                  <button id="routeProxiedBtn" class="btn btn-secondary btn-sm" type="button">Proxied</button>
                </div>
              </div>
              <div class="btn-row">
                <button id="adminSyncImdbBtn" class="btn btn-secondary btn-sm" type="button">Sync IMDb Ratings Now</button>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  </section>

  <!-- Mobile Bottom Navigation -->
  <nav class="bottom-nav" aria-label="Mobile navigation">
    <button class="bottom-tab active" type="button" data-tab="home" data-i18n="navHome">Home</button>
    <button class="bottom-tab" type="button" data-tab="discover" data-i18n="navDiscover">Discover</button>
    <button class="bottom-tab" type="button" data-tab="movies" data-i18n="navMovies">Movies</button>
    <button class="bottom-tab" type="button" data-tab="library" data-i18n="navLibrary">Library</button>
    <button class="bottom-tab" type="button" data-tab="search" data-i18n="navSearch">Search</button>
    <button class="bottom-tab" type="button" data-tab="settings" data-i18n="navSettings">Settings</button>
  </nav>
</div>

<!-- FULL-SCREEN CINEMATIC DETAIL & PLAYER OVERLAY (1:1 DetailScreen.kt) -->
<div id="detailOverlay" class="detail-overlay hidden" role="dialog" aria-modal="true">
  <div id="detailBgFixed" class="detail-bg-fixed"></div>
  <div class="detail-bg-scrim"></div>
  <div class="detail-topbar">
    <button id="detailBackBtn" class="btn btn-secondary btn-sm" type="button">← Back</button>
    <button id="detailWatchedBtn" class="btn btn-secondary btn-sm" type="button">✓ Mark Watched</button>
  </div>
  <div class="detail-content">
    <div class="detail-hero-box">
      <img id="detailLogo" class="detail-logo hidden" alt="">
      <h1 id="detailTitle" class="detail-title"></h1>
      <div id="detailMetaLine" class="hero-inline-meta"></div>
      <p id="detailOverview" class="detail-overview"></p>
      <div id="detailCast" class="detail-cast hidden"></div>
      <div class="btn-row" style="margin-top:4px;">
        <button id="detailPlayPrimaryBtn" class="btn btn-primary" type="button">▶ Play</button>
        <button id="detailServersBtn" class="btn btn-secondary" type="button">Servers</button>
        <button id="detailTrailerBtn" class="btn btn-secondary hidden" type="button">▶ Trailer</button>
      </div>
    </div>

    <!-- Stream Player & Sources Panel -->
    <div id="detailPlayerPanel" class="player-panel hidden">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:10px;flex-wrap:wrap;">
        <strong id="detailNowPlayingLabel" style="font-size:14px;">Streams</strong>
        <button id="detailClosePlayerBtn" class="btn btn-ghost btn-sm" type="button">Close Player</button>
      </div>
      <div id="detailStreamStatus" class="status-banner hidden"></div>
      <div id="detailVideoWrap" class="player-wrap hidden">
        <video id="detailVideo" controls playsinline webkit-playsinline></video>
      </div>
      <div id="detailStreamsList" class="stream-list"></div>
    </div>

    <!-- Series Seasons & Episodes -->
    <div id="detailSeasonsSection" class="hidden" style="display:flex;flex-direction:column;gap:16px;">
      <div id="detailSeasonTabs" class="genre-strip"></div>
      <div id="detailEpisodesGrid" class="episodes-grid"></div>
    </div>
  </div>
</div>

<!-- YouTube Trailer Lightbox -->
<div id="trailerModal" class="modal-overlay hidden" role="dialog" aria-modal="true">
  <div class="trailer-box">
    <div class="trailer-head">
      <strong id="trailerModalTitle">Official Trailer</strong>
      <button id="trailerCloseBtn" class="btn btn-secondary btn-sm" type="button">✕ Close</button>
    </div>
    <iframe id="trailerIframe" class="trailer-frame" allow="autoplay; encrypted-media; fullscreen" allowfullscreen></iframe>
  </div>
</div>

<script>
const SESSION_KEY = "andromeda_pwa_session_v2";
const ROLE_KEY = "andromeda_pwa_role_v2";
const LANG_KEY = "andromeda_pwa_lang_v2";
const ALL_CATEGORIES = ["MOVIES", "TV_SERIES", "ANIME", "DOCUMENTARY", "LIVE_SPORTS", "ANIMATION"];
const DEFAULT_HOME_ROW_ORDER = [
  "home_continue_watching",
  "home_live_sports_now",
  "home_upcoming_airing",
  "home_trending_movies",
  "home_trending_series",
  "home_top_rated",
  "home_scifi_fantasy",
  "home_action_thriller",
  "home_animation",
  "home_anime",
  "home_documentary"
];
const HOME_ROW_LABELS = {
  home_continue_watching: { en: "Currently Watching", fr: "En cours de lecture" },
  home_live_sports_now: { en: "Live Sports Now", fr: "Sports en direct maintenant" },
  home_upcoming_airing: { en: "Upcoming & Airing Next", fr: "À venir & Prochains épisodes" },
  home_trending_movies: { en: "Trending Movies", fr: "Films tendances" },
  home_trending_series: { en: "Trending TV Shows", fr: "Séries TV tendances" },
  home_top_rated: { en: "Top Rated Masterpieces", fr: "Chefs-d'œuvre les mieux notés" },
  home_scifi_fantasy: { en: "Sci-Fi & Future Universes", fr: "Sci-Fi & Univers futurs" },
  home_action_thriller: { en: "High-Octane Action", fr: "Action intense" },
  home_animation: { en: "Animated Worlds", fr: "Mondes animés" },
  home_anime: { en: "Popular Anime", fr: "Anime populaires" },
  home_documentary: { en: "Documentaries", fr: "Documentaires" }
};
const AVATAR_COLORS = ["#8AB4F8", "#30D158", "#F5C518", "#FF6B6B", "#BF5AF2"];
const ACCENT_SWATCHES = ["#E50914", "#2563EB", "#9333EA", "#10B981", "#F59E0B", "#EC4899", "#06B6D4", "#FFFFFF"];
const SORT_OPTIONS = [
  { id: "popular", en: "Most Popular", fr: "Les plus populaires" },
  { id: "top_rated", en: "Top Rated", fr: "Les mieux notés" },
  { id: "trending", en: "Trending", fr: "Tendances" },
  { id: "newest", en: "Newest", fr: "Nouveautés" },
  { id: "az", en: "Title A–Z", fr: "Titre A–Z" }
];
const $ = (id) => document.getElementById(id);

const I18N = {
  en: {
    welcomeTitle: "Welcome to Andromeda",
    subNew: "Private Access Activation",
    subReturning: "Returning Viewer Sign-In",
    subAdmin: "Administrator Sign-In",
    step1: "1. Access", step2: "2. Preferences",
    inviteCallout: "Andromeda is invite-only. Please contact your Admin to request your account and a one-time access code.",
    modeNew: "New Viewer", modeReturning: "Returning Viewer", modeAdmin: "Admin",
    newNotice: "Enter the single-use access code created for you by your Admin. Your username and streaming access will be configured automatically.",
    returningNotice: "Returning after an update, reset, or setting up a new device? Enter a fresh one-time code from your Admin to automatically restore your profile, watch history, preferences, and Simkl.",
    adminNotice: "Sign in with your Andromeda Admin passcode to access your synced profile, Streaming Vault, Live Sports add-ons, Pending Code Requests, and Managed Accounts.",
    inviteCodeLabel: "One-Time Access Code",
    redeemNewBtn: "Activate Account",
    redeemReturningBtn: "Restore My Account",
    requestCodeToggle: "Request Code",
    requestCodeHide: "Hide Request",
    requestCardTitleNew: "Request an Account & Access Code",
    requestCardTitleReturning: "Request a New Code from Admin",
    requestCardDesc: "Enter your real name so your Admin knows it's you. Once approved, your Admin will text you your one-time access code.",
    reqNameLabel: "Your Real Name", reqNoteLabel: "Short Note (optional)", reqSendBtn: "Send Request to Admin",
    adminPassLabel: "Admin Passcode", adminSignInBtn: "Sign In as Admin",
    whatSeeTitle: "What do you want to see?", startWatchingBtn: "Start Watching",
    getAppsLink: "Get Mac & Chromecast Apps →", authPwaTip: "Safari: Share → Add to Home Screen",
    navHome: "Home", navDiscover: "Discover", navMovies: "Movies", navShows: "TV Shows",
    navAnime: "Anime", navDoc: "Documentary", navSports: "Live Sports", navLibrary: "Library",
    navSearch: "Search", navSettings: "Settings",
    catMOVIES: "Movies", catTV_SERIES: "TV Series", catANIME: "Anime",
    catDOCUMENTARY: "Documentary", catLIVE_SPORTS: "Live Sports", catANIMATION: "Animation",
    playBtn: "▶ Play", trailerBtn: "▶ Trailer", moreInfoBtn: "More Info", moreBtn: "More", backBtn: "← Back",
    serversBtn: "Servers", markWatched: "✓ Mark Watched", watchedDone: "✓ Watched",
    cwHeading: "Currently Watching",
    discoverEyebrow: "✦ LIVE TMDB CATALOG", discoverHeading: "All Movies & TV Shows",
    discoverSubtitle: "Browse trending, top-rated, and curated titles across every genre, network, and studio.",
    discAll: "All", discBrands: "Networks & Studios", allGenres: "All Genres",
    streamingNetworks: "Streaming Networks", filmStudios: "Film Studios", loadMoreBtn: "Load More",
    refreshBtn: "Refresh", sportsUnconfTitle: "Live Sports Not Configured Yet",
    sportsUnconfBody: "Connect a Stremio Live Sports add-on in Settings → Admin to unlock live matches and streams across all devices.",
    sportsLiveNow: "Live Now", sportsUpcoming: "Upcoming Today",
    librarySub: "Synced across your Mac, Chromecast, and Web devices.", syncNowBtn: "Sync Library",
    statMovies: "Movies Watched", statEpisodes: "Episodes Watched", statHours: "Hours Watched",
    libWatchlist: "Watchlist", libWatched: "Watched", libFavorites: "Favorites",
    libSyncing: "Syncing your Simkl library…",
    libEmpty: "Your watched titles and progress synced from Mac, Chromecast, and Web will appear here.",
    searchSub: "Movies, TV Shows, Anime & Documentaries",
    setGeneral: "General", setHomePage: "Home page", setConnections: "Connections", setPlayer: "Player", setAdmin: "Admin",
    setGeneralTitle: "Language, Categories & Profile", prefLang: "Language",
    prefLangDesc: "Switch Andromeda between English and French",
    enabledCatsLabel: "Enabled Content Categories (Synced across Mac, TV & Web)",
    usernameLabel: "Profile Name", avatarColorLabel: "Avatar Color", saveProfileBtn: "Save & Sync", signOutBtn: "Log Out",
    appUpdatesEyebrow: "APP UPDATES & INSTALL", checkUpdatesBtn: "Check for Updates", downloadPortalBtn: "Download Portal →",
    homeOrderTitle: "Home Row Order", resetOrderBtn: "Reset Order",
    homeOrderDesc: "Arrange your Home shelves in your preferred order. Changes sync to your Mac and Chromecast automatically.",
    playbackTitle: "Playback, Quality & Accent Colour", prefQuality: "Preferred Quality",
    prefQualityDesc: "Automatically prioritize streams matching this resolution", accentLabel: "Accent Colour",
    subLangLabel: "Preferred Subtitle Language", prefAutoNext: "Auto-Play Next Episode",
    prefAutoNextDesc: "Automatically queue the next episode near credits", saveBtn: "Save Preferences",
    adminPendingTitle: "Pending Code Requests", adminCreateViewerTitle: "Create Viewer & One-Time Code",
    showPw: "Show", hidePw: "Hide",
    catBadges: { feature: "New Feature", option: "New Option", performance: "Performance", ui: "UI & Design", fix: "Bug Fix" }
  },
  fr: {
    welcomeTitle: "Bienvenue sur Andromeda",
    subNew: "Activation d'accès privé",
    subReturning: "Connexion membre existant",
    subAdmin: "Connexion Administrateur",
    step1: "1. Accès", step2: "2. Préférences",
    inviteCallout: "Andromeda fonctionne sur invitation uniquement. Contactez votre Admin pour demander un compte et un code à usage unique.",
    modeNew: "Nouveau", modeReturning: "Déjà membre", modeAdmin: "Admin",
    newNotice: "Entrez le code à usage unique créé par votre Admin. Votre profil et votre accès au streaming seront configurés automatiquement.",
    returningNotice: "De retour après une mise à jour ou sur un nouvel appareil ? Entrez un nouveau code de votre Admin pour restaurer automatiquement votre profil, votre historique et Simkl.",
    adminNotice: "Connectez-vous avec votre mot de passe Admin pour gérer votre profil, TorBox, Sports en direct, demandes de code et comptes.",
    inviteCodeLabel: "Code d'accès unique",
    redeemNewBtn: "Activer mon compte",
    redeemReturningBtn: "Restaurer mon compte",
    requestCodeToggle: "Demander un code",
    requestCodeHide: "Masquer la demande",
    requestCardTitleNew: "Demander un compte et un code",
    requestCardTitleReturning: "Demander un nouveau code à l'Admin",
    requestCardDesc: "Indiquez votre vrai prénom afin que l'Admin vous reconnaisse. Une fois approuvé, il vous enverra votre code par message.",
    reqNameLabel: "Votre vrai prénom", reqNoteLabel: "Note courte (optionnel)", reqSendBtn: "Envoyer la demande à l'Admin",
    adminPassLabel: "Mot de passe Admin", adminSignInBtn: "Connexion Admin",
    whatSeeTitle: "Que souhaitez-vous voir ?", startWatchingBtn: "Commencer à regarder",
    getAppsLink: "Apps Mac & Chromecast →", authPwaTip: "Safari : Partager → Sur l'écran d'accueil",
    navHome: "Accueil", navDiscover: "Découvrir", navMovies: "Films", navShows: "Séries TV",
    navAnime: "Anime", navDoc: "Documentaires", navSports: "Sports en direct", navLibrary: "Bibliothèque",
    navSearch: "Rechercher", navSettings: "Paramètres",
    catMOVIES: "Films", catTV_SERIES: "Séries TV", catANIME: "Anime",
    catDOCUMENTARY: "Documentaires", catLIVE_SPORTS: "Sports en direct", catANIMATION: "Animation",
    playBtn: "▶ Lire", trailerBtn: "▶ Bande-annonce", moreInfoBtn: "Plus d'infos", moreBtn: "Plus", backBtn: "← Retour",
    serversBtn: "Serveurs", markWatched: "✓ Marquer vu", watchedDone: "✓ Vu",
    cwHeading: "En cours de lecture",
    discoverEyebrow: "✦ CATALOGUE TMDB EN DIRECT", discoverHeading: "Tous les films et séries",
    discoverSubtitle: "Explorez les tendances, les mieux notés et les catalogues par genre, plateforme et studio.",
    discAll: "Tout", discBrands: "Plateformes & Studios", allGenres: "Tous les genres",
    streamingNetworks: "Plateformes de streaming", filmStudios: "Studios de cinéma", loadMoreBtn: "Charger plus",
    refreshBtn: "Actualiser", sportsUnconfTitle: "Sports en direct non configurés",
    sportsUnconfBody: "Connectez un module Stremio Sports en direct dans Paramètres → Admin pour débloquer les matchs en direct.",
    sportsLiveNow: "En direct maintenant", sportsUpcoming: "À venir aujourd'hui",
    librarySub: "Synchronisé entre votre Mac, Chromecast et Web.", syncNowBtn: "Synchroniser",
    statMovies: "Films vus", statEpisodes: "Épisodes vus", statHours: "Heures visionnées",
    libWatchlist: "À voir", libWatched: "Vus", libFavorites: "Favoris",
    libSyncing: "Synchronisation de votre bibliothèque Simkl…",
    libEmpty: "Vos titres vus et votre progression synchronisés depuis Mac, Chromecast et Web apparaîtront ici.",
    searchSub: "Films, Séries TV, Anime & Documentaires",
    setGeneral: "Général", setHomePage: "Accueil", setConnections: "Connexions", setPlayer: "Lecteur", setAdmin: "Admin",
    setGeneralTitle: "Langue, Catégories & Profil", prefLang: "Langue",
    prefLangDesc: "Basculer Andromeda entre l'anglais et le français",
    enabledCatsLabel: "Catégories activées (Synchronisées Mac, TV & Web)",
    usernameLabel: "Nom du profil", avatarColorLabel: "Couleur d'avatar", saveProfileBtn: "Enregistrer & Sync", signOutBtn: "Déconnexion",
    appUpdatesEyebrow: "MISES À JOUR & INSTALLATION", checkUpdatesBtn: "Vérifier les mises à jour", downloadPortalBtn: "Portail de téléchargement →",
    homeOrderTitle: "Ordre de la page d'accueil", resetOrderBtn: "Réinitialiser",
    homeOrderDesc: "Organisez vos rangées d'accueil. Synchronisé automatiquement sur Mac et Chromecast.",
    playbackTitle: "Lecture, Qualité & Couleur d'accent", prefQuality: "Qualité préférée",
    prefQualityDesc: "Privilégie automatiquement les flux de cette résolution", accentLabel: "Couleur d'accent",
    subLangLabel: "Langue de sous-titres", prefAutoNext: "Épisode suivant automatique",
    prefAutoNextDesc: "Lance automatiquement l'épisode suivant à la fin", saveBtn: "Enregistrer",
    adminPendingTitle: "Demandes de code en attente", adminCreateViewerTitle: "Créer un membre & code unique",
    showPw: "Afficher", hidePw: "Masquer",
    catBadges: { feature: "Nouveauté", option: "Option", performance: "Performance", ui: "Interface", fix: "Correctif" }
  }
};

const state = {
  lang: (localStorage.getItem(LANG_KEY) || ((navigator.language || "en").toLowerCase().startsWith("fr") ? "fr" : "en")),
  authMode: "new",
  sessionToken: localStorage.getItem(SESSION_KEY) || "",
  role: localStorage.getItem(ROLE_KEY) || "viewer",
  user: null,
  profileState: {},
  hasSimklCredentials: false,
  simklLibrary: {
    loaded: false,
    loading: false,
    connected: false,
    authExpired: false,
    username: "",
    error: "",
    syncedAt: 0,
    stats: null,
    watching: [],
    watchlist: [],
    watched: [],
    favorites: [],
    watchedKeySet: new Set()
  },
  activeTab: "home",
  prevTab: "home",
  activeSettingsTab: "general",
  heroItems: [],
  heroIndex: 0,
  heroTimer: null,
  heroHovered: false,
  homeRows: [],
  categoryCache: {},
  discover: { filter: "all", sortIdx: 0, genreId: null, brand: null, brandMedia: "all", page: 1, genres: [], networks: [], studios: [], items: [] },
  moreGrid: { rowId: "", title: "", eyebrow: "", sortIdx: 0, page: 1, items: [] },
  sports: { configured: false, pills: [], events: [], selectedSport: "ALL", loaded: false },
  library: { status: "all", type: "all", search: "", sortIdx: 0 },
  search: { type: "all", preItems: [] },
  detail: { item: null, meta: null, season: 1, episode: 1, episodeTitle: "", streams: [], hls: null, progressTimer: null },
  adminOverview: null
};

const esc = (s) => String(s ?? "").replace(/&/g,"&amp;").replace(/</g,"&lt;").replace(/>/g,"&gt;").replace(/"/g,"&quot;").replace(/'/g,"&#39;");
const dict = () => I18N[state.lang] || I18N.en;
const t = (key) => dict()[key] || I18N.en[key] || key;

function showToast(msg) {
  const el = $("toast");
  el.textContent = msg;
  el.classList.remove("hidden");
  clearTimeout(el._t);
  el._t = setTimeout(() => el.classList.add("hidden"), 3200);
}

function setBanner(el, msg, kind = "info") {
  if (!el) return;
  if (!msg) { el.classList.add("hidden"); return; }
  el.className = "status-banner status-" + kind;
  el.textContent = msg;
  el.classList.remove("hidden");
}

async function api(path, opts = {}) {
  const headers = { ...(opts.headers || {}) };
  if (state.sessionToken && !opts.noAuth) headers["Authorization"] = "Bearer " + state.sessionToken;
  if (opts.body && !headers["Content-Type"]) headers["Content-Type"] = "application/json";
  const r = await fetch(path, {
    method: opts.method || "GET",
    headers,
    body: opts.body ? JSON.stringify(opts.body) : undefined,
    cache: "no-store"
  });
  const data = await r.json().catch(() => ({ ok: false, error: "Server error (" + r.status + ")" }));
  if (r.status === 401 && !opts.noAuth) {
    clearSession();
    throw new Error(data.error || "Session expired. Please sign in again.");
  }
  return { status: r.status, ok: r.ok && data.ok !== false, data };
}

function ensureProfileShape() {
  if (!state.profileState || typeof state.profileState !== "object") state.profileState = {};
  const ps = state.profileState;
  if (!ps.preferences || typeof ps.preferences !== "object") ps.preferences = {};
  if (!Array.isArray(ps.preferences.enabledCategories) || !ps.preferences.enabledCategories.length) {
    ps.preferences.enabledCategories = [...ALL_CATEGORIES];
  }
  if (!Array.isArray(ps.preferences.homeRowOrder) || !ps.preferences.homeRowOrder.length) {
    ps.preferences.homeRowOrder = [...DEFAULT_HOME_ROW_ORDER];
  }
  if (!ps.playerSettings || typeof ps.playerSettings !== "object") {
    ps.playerSettings = { preferredQuality: "1080p", accentColorHex: "#E50914", preferredSubLang: "eng", autoPlayNext: true };
  }
  if (!Array.isArray(ps.progress)) ps.progress = [];
  if (!ps.simkl || typeof ps.simkl !== "object") ps.simkl = { connected: false, username: "" };
  document.documentElement.style.setProperty("--player-accent", ps.playerSettings.accentColorHex || "#E50914");
  return ps;
}

function enabledCategorySet() {
  const ps = ensureProfileShape();
  return new Set(ps.preferences.enabledCategories);
}

function getProgressEntry(item, season = 0, episode = 0) {
  const ps = ensureProfileShape();
  const keys = new Set([item.id, item.imdbId, item.tmdbId ? "tmdb:" + item.tmdbId : ""].filter(Boolean));
  return ps.progress.find((p) => {
    const matchId = keys.has(p.canonicalId) || (p.imdbId && keys.has(p.imdbId)) || (p.tmdbId && keys.has("tmdb:" + p.tmdbId));
    if (!matchId) return false;
    if (season > 0 && episode > 0) return Number(p.season) === Number(season) && Number(p.episode) === Number(episode);
    return true;
  });
}

function isItemWatched(item, season = 0, episode = 0) {
  if (season === 0 && episode === 0 && state.simklLibrary.connected && state.simklLibrary.watchedKeySet.size > 0) {
    const keys = [
      item.id,
      item.imdbId,
      item.tmdbId ? "tmdb:" + item.tmdbId : "",
      item.tmdbId ? "tmdb:" + (item.type === "series" ? "series" : "movie") + ":" + item.tmdbId : "",
      item.simklId ? "simkl_" + item.simklId : ""
    ].filter(Boolean);
    if (keys.some((k) => state.simklLibrary.watchedKeySet.has(k))) return true;
  }
  const entry = getProgressEntry(item, season, episode);
  return Boolean(entry && entry.completed);
}

function applyLang(lang) {
  state.lang = lang === "fr" ? "fr" : "en";
  localStorage.setItem(LANG_KEY, state.lang);
  document.documentElement.lang = state.lang;
  document.querySelectorAll("[data-set-lang]").forEach((btn) => {
    btn.classList.toggle("active", btn.getAttribute("data-set-lang") === state.lang);
  });
  document.querySelectorAll("[data-i18n]").forEach((el) => {
    const k = el.getAttribute("data-i18n");
    if (k && t(k)) el.textContent = t(k);
  });
  const pwBtn = $("toggleAdminPassBtn");
  if (pwBtn) pwBtn.textContent = $("adminPassInput").type === "password" ? t("showPw") : t("hidePw");
  updateAuthModeUi();
  if (state.sessionToken) {
    renderNavTabs();
    renderHomeOrderEditor();
    renderSettingsCategories();
    if (state.activeTab === "home") loadHome();
  }
}

function updateAuthModeUi() {
  document.querySelectorAll("[data-auth-mode]").forEach((btn) => {
    btn.classList.toggle("active", btn.getAttribute("data-auth-mode") === state.authMode);
  });
  const isAdmin = state.authMode === "admin";
  $("viewerAuthPane").classList.toggle("hidden", isAdmin);
  $("adminAuthPane").classList.toggle("hidden", !isAdmin);
  $("authModeSubtitle").textContent = isAdmin ? t("subAdmin") : (state.authMode === "returning" ? t("subReturning") : t("subNew"));
  $("viewerModeNotice").textContent = state.authMode === "returning" ? t("returningNotice") : t("newNotice");
  $("redeemSubmitBtn").textContent = state.authMode === "returning" ? t("redeemReturningBtn") : t("redeemNewBtn");
  $("requestCardTitle").textContent = state.authMode === "returning" ? t("requestCardTitleReturning") : t("requestCardTitleNew");
  const reqOpen = !$("requestCodeForm").classList.contains("hidden");
  $("toggleRequestCardBtn").textContent = reqOpen ? t("requestCodeHide") : t("requestCodeToggle");
}

function formatCodeInput(raw) {
  const clean = raw.toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 12);
  if (clean.length <= 4) return clean;
  if (clean.length <= 8) return clean.slice(0, 4) + "-" + clean.slice(4);
  return clean.slice(0, 4) + "-" + clean.slice(4, 8) + "-" + clean.slice(8);
}

function resetSimklLibraryState() {
  state.hasSimklCredentials = false;
  state.simklLibrary = {
    loaded: false,
    loading: false,
    connected: false,
    authExpired: false,
    username: "",
    error: "",
    syncedAt: 0,
    stats: null,
    watching: [],
    watchlist: [],
    watched: [],
    favorites: [],
    watchedKeySet: new Set()
  };
}

function clearSession() {
  state.sessionToken = "";
  state.user = null;
  state.profileState = {};
  resetSimklLibraryState();
  state.adminOverview = null;
  state.categoryCache = {};
  localStorage.removeItem(SESSION_KEY);
  localStorage.removeItem(ROLE_KEY);
  $("detailOverlay").classList.add("hidden");
  $("appShell").classList.add("hidden");
  $("authView").classList.remove("hidden");
  $("authStep1").classList.remove("hidden");
  $("welcomeStepPane").classList.add("hidden");
  $("stepBadge1").className = "step-pill active";
  $("stepBadge2").className = "step-pill";
}

function renderNavTabs() {
  const cats = enabledCategorySet();
  const tabs = [
    { id: "home", label: t("navHome") },
    { id: "discover", label: t("navDiscover") },
  ];
  if (cats.has("MOVIES")) tabs.push({ id: "movies", label: t("navMovies") });
  if (cats.has("TV_SERIES")) tabs.push({ id: "shows", label: t("navShows") });
  if (cats.has("ANIME")) tabs.push({ id: "anime", label: t("navAnime") });
  if (cats.has("DOCUMENTARY")) tabs.push({ id: "documentary", label: t("navDoc") });
  if (cats.has("LIVE_SPORTS")) tabs.push({ id: "sports", label: t("navSports") });
  tabs.push({ id: "library", label: t("navLibrary") });

  const renderInto = (container, cls) => {
    if (!container) return;
    container.innerHTML = tabs.map((tb) =>
      '<button type="button" class="' + cls + (state.activeTab === tb.id ? ' active' : '') + '" data-tab="' + tb.id + '">' + esc(tb.label) + '</button>'
    ).join("");
    container.querySelectorAll("[data-tab]").forEach((b) => {
      b.addEventListener("click", () => switchTab(b.getAttribute("data-tab")));
    });
  };

  renderInto($("desktopNavPills"), "nav-pill");
  renderInto($("mobileHomeCats"), "mobile-cat-pill");
  renderInto($("mobileCatStripAlt"), "mobile-cat-pill");

  $("navSearchBtn").classList.toggle("active", state.activeTab === "search");
  $("navSettingsBtn").classList.toggle("active", state.activeTab === "settings");
  document.querySelectorAll(".bottom-tab").forEach((b) => {
    const bt = b.getAttribute("data-tab");
    const isCatActive = bt === "movies" && ["movies","shows","anime","documentary","sports"].includes(state.activeTab);
    b.classList.toggle("active", bt === state.activeTab || isCatActive);
  });
}

function switchTab(tab) {
  if (!tab) return;
  if (state.activeTab !== tab && state.activeTab !== "more-grid") state.prevTab = state.activeTab;
  state.activeTab = tab;
  ["home", "discover", "category", "more-grid", "sports", "library", "search", "settings"].forEach((id) => {
    $("view-" + id).classList.add("hidden");
  });

  if (["movies", "shows", "anime", "documentary"].includes(tab)) {
    $("view-category").classList.remove("hidden");
    loadCategoryTab(tab);
  } else {
    const target = $("view-" + tab);
    if (target) target.classList.remove("hidden");
  }
  renderNavTabs();
  window.scrollTo({ top: 0, behavior: "instant" });

  if (tab === "discover" && !state.discover.items.length && state.discover.filter !== "brands") loadDiscover(true);
  if (tab === "sports") loadSports();
  if (tab === "library") {
    if (!state.simklLibrary.loaded && !state.simklLibrary.loading && (state.profileState?.simkl?.connected || state.hasSimklCredentials)) {
      syncSimklLibrary(false).catch(() => {});
    }
    renderLibrary();
  }
  if (tab === "search") {
    loadPreSearch();
    setTimeout(() => $("searchInput").focus(), 60);
  }
  if (tab === "settings") {
    loadLatestRelease();
    if (state.role === "admin") loadAdminOverview();
  }
}

function updateProfileUi() {
  const ps = ensureProfileShape();
  const u = state.user || { username: state.role === "admin" ? "Admin" : "Viewer", avatarColorHex: "#8AB4F8" };
  const name = u.username || (state.role === "admin" ? "Admin" : "Viewer");
  const color = u.avatarColorHex || "#8AB4F8";
  const btn = $("headerProfileBtn");
  btn.style.background = color;
  $("headerAvatarLetter").textContent = name.charAt(0).toUpperCase();
  $("headerAdminDot").classList.toggle("hidden", state.role !== "admin");
  $("adminSettingsTabBtn").classList.toggle("hidden", state.role !== "admin");
  $("sportsGoAdminBtn").classList.toggle("hidden", state.role !== "admin");
  $("profileNameInput").value = name;
  $("profileNameInput").disabled = state.role !== "admin";
  $("connCloudSub").textContent = name + " · " + (state.role === "admin" ? "Administrator" : "Viewer");
  const simklConnected = Boolean(state.simklLibrary.connected || ps.simkl.connected || state.hasSimklCredentials);
  const simklName = state.simklLibrary.username || ps.simkl.username || "Simkl User";
  $("connSimklSub").textContent = simklConnected
    ? ("Connected as " + simklName)
    : "Connect Simkl inside Andromeda Mac or Chromecast to sync automatically.";
  $("connSimklBadge").textContent = simklConnected ? "Connected" : "Optional";
  $("connSimklBadge").className = "badge " + (simklConnected ? "b-performance" : "b-option");

  // Swatches
  $("avatarSwatchRow").innerHTML = AVATAR_COLORS.map((hex) =>
    '<button type="button" class="swatch' + (hex.toLowerCase() === color.toLowerCase() ? ' active' : '') + '" style="background:' + hex + '" data-av-color="' + hex + '">' + (hex.toLowerCase() === color.toLowerCase() ? '✓' : '') + '</button>'
  ).join("");
  $("avatarSwatchRow").querySelectorAll("[data-av-color]").forEach((b) => {
    b.addEventListener("click", () => {
      if (!state.user) state.user = { username: name, avatarColorHex: color };
      state.user.avatarColorHex = b.getAttribute("data-av-color");
      updateProfileUi();
    });
  });

  // Player accent swatches
  const accent = ps.playerSettings.accentColorHex || "#E50914";
  $("accentSwatchRow").innerHTML = ACCENT_SWATCHES.map((hex) => {
    const sel = hex.toLowerCase() === accent.toLowerCase();
    const tickColor = hex === "#FFFFFF" ? "#090a0e" : "#ffffff";
    return '<button type="button" class="swatch' + (sel ? ' active' : '') + '" style="background:' + hex + ';color:' + tickColor + '" data-acc-color="' + hex + '">' + (sel ? '✓' : '') + '</button>';
  }).join("");
  $("accentSwatchRow").querySelectorAll("[data-acc-color]").forEach((b) => {
    b.addEventListener("click", () => {
      ps.playerSettings.accentColorHex = b.getAttribute("data-acc-color");
      document.documentElement.style.setProperty("--player-accent", ps.playerSettings.accentColorHex);
      updateProfileUi();
      pushCloudState(true);
    });
  });

  // Player quality pills
  const q = ps.playerSettings.preferredQuality || "1080p";
  $("qualityPills").querySelectorAll("[data-qual]").forEach((b) => {
    b.classList.toggle("active", b.getAttribute("data-qual") === q);
  });
  $("prefSubLangSelect").value = ps.playerSettings.preferredSubLang || "eng";
  $("prefAutoNextToggle").checked = ps.playerSettings.autoPlayNext !== false;

  renderSettingsCategories();
  renderHomeOrderEditor();
}

function renderCategoryTiles(container, onChange) {
  const cats = enabledCategorySet();
  container.innerHTML = ALL_CATEGORIES.map((cat) => {
    const sel = cats.has(cat);
    return '<button type="button" class="cat-pick-tile' + (sel ? ' selected' : '') + '" data-cat-toggle="' + cat + '">' +
      '<span>' + esc(t("cat" + cat)) + '</span><span class="cat-pick-check">' + (sel ? '✓' : '') + '</span></button>';
  }).join("");
  container.querySelectorAll("[data-cat-toggle]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const cat = btn.getAttribute("data-cat-toggle");
      const ps = ensureProfileShape();
      const set = new Set(ps.preferences.enabledCategories);
      if (set.has(cat) && set.size > 1) set.delete(cat);
      else set.add(cat);
      ps.preferences.enabledCategories = [...set];
      ps.preferences.updatedAtMs = Date.now();
      renderCategoryTiles(container, onChange);
      if (onChange) onChange();
    });
  });
}

function renderSettingsCategories() {
  renderCategoryTiles($("settingsCatGrid"), () => {
    renderNavTabs();
    state.categoryCache = {};
    pushCloudState(true);
    loadHome();
  });
}

function renderHomeOrderEditor() {
  const ps = ensureProfileShape();
  const order = [...new Set([...ps.preferences.homeRowOrder, ...DEFAULT_HOME_ROW_ORDER])].filter((id) => HOME_ROW_LABELS[id]);
  ps.preferences.homeRowOrder = order;
  $("homeOrderList").innerHTML = order.map((id, idx) => {
    const lbl = HOME_ROW_LABELS[id]?.[state.lang] || HOME_ROW_LABELS[id]?.en || id;
    return '<div class="order-row">' +
      '<span style="font-size:13.5px;font-weight:600;">' + (idx + 1) + '. ' + esc(lbl) + '</span>' +
      '<div class="btn-row" style="gap:6px;">' +
        '<button type="button" class="btn btn-secondary btn-sm" data-move-row="' + id + '" data-dir="-1"' + (idx === 0 ? ' disabled' : '') + '>↑</button>' +
        '<button type="button" class="btn btn-secondary btn-sm" data-move-row="' + id + '" data-dir="1"' + (idx === order.length - 1 ? ' disabled' : '') + '>↓</button>' +
      '</div></div>';
  }).join("");
  $("homeOrderList").querySelectorAll("[data-move-row]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const id = btn.getAttribute("data-move-row");
      const dir = Number(btn.getAttribute("data-dir"));
      const i = order.indexOf(id);
      const j = i + dir;
      if (i < 0 || j < 0 || j >= order.length) return;
      [order[i], order[j]] = [order[j], order[i]];
      ps.preferences.homeRowOrder = [...order];
      renderHomeOrderEditor();
      renderHomeShelves();
      pushCloudState(true);
    });
  });
}

async function pullCloudState() {
  const res = await api("/v1/me/state");
  if (!res.ok) throw new Error(res.data.error || "Could not load account.");
  state.user = res.data.user || { username: state.role === "admin" ? "Admin" : "Viewer", avatarColorHex: "#8AB4F8" };
  state.profileState = res.data.profileState || {};
  const sec = res.data.simklSecrets || {};
  state.hasSimklCredentials = Boolean(
    res.data.hasSimklCredentials || (sec.clientId && (sec.accessToken || sec.refreshToken))
  );
  const ps = ensureProfileShape();
  if (ps.preferences.uiLanguage === "fr" || ps.preferences.uiLanguage === "en") {
    state.lang = ps.preferences.uiLanguage;
    localStorage.setItem(LANG_KEY, state.lang);
  }
  updateProfileUi();
  return res.data;
}

async function syncSimklLibrary(force = false) {
  if (!state.sessionToken) return null;
  const ps = ensureProfileShape();
  if (!force && !ps.simkl.connected && !state.hasSimklCredentials) {
    state.simklLibrary.loaded = true;
    state.simklLibrary.connected = false;
    return null;
  }
  if (state.simklLibrary.loading) return null;
  state.simklLibrary.loading = true;
  state.simklLibrary.error = "";
  if (state.activeTab === "library") renderLibrary();
  try {
    const res = await api("/v1/me/simkl/library" + (force ? "?refresh=1" : ""));
    if (!res.ok) {
      state.simklLibrary.error = res.data?.error || "Could not sync Simkl library.";
      return res.data;
    }
    const d = res.data;
    state.simklLibrary.loaded = true;
    state.simklLibrary.connected = Boolean(d.connected);
    state.simklLibrary.authExpired = Boolean(d.authExpired);
    state.simklLibrary.username = d.username || ps.simkl.username || "";
    state.simklLibrary.error = d.error || "";
    state.simklLibrary.syncedAt = d.syncedAt || Date.now();
    state.simklLibrary.stats = d.stats || null;
    state.simklLibrary.watching = Array.isArray(d.watching) ? d.watching : [];
    state.simklLibrary.watchlist = Array.isArray(d.watchlist) ? d.watchlist : [];
    state.simklLibrary.watched = Array.isArray(d.watched) ? d.watched : [];
    state.simklLibrary.favorites = Array.isArray(d.favorites) ? d.favorites : [];
    state.simklLibrary.watchedKeySet = new Set(Array.isArray(d.watchedKeys) ? d.watchedKeys : []);
    if (state.simklLibrary.connected) {
      ps.simkl.connected = true;
      if (state.simklLibrary.username) ps.simkl.username = state.simklLibrary.username;
    }
    updateProfileUi();
    if (state.activeTab === "library") renderLibrary();
    if (state.activeTab === "home" && state.homeRows.length) renderHomeShelves();
    return d;
  } catch (err) {
    state.simklLibrary.error = err?.message || "Could not reach Simkl sync.";
    return null;
  } finally {
    state.simklLibrary.loading = false;
    if (state.activeTab === "library") renderLibrary();
  }
}

async function pushCloudState(silent = false) {
  const ps = ensureProfileShape();
  ps.preferences.uiLanguage = state.lang;
  ps.preferences.contentLanguage = state.lang;
  ps.preferences.updatedAtMs = Date.now();
  const res = await api("/v1/me/state", {
    method: "PUT",
    body: {
      username: state.user?.username,
      avatarColorHex: state.user?.avatarColorHex,
      profileState: ps
    }
  });
  if (!silent && res.ok) showToast(state.lang === "fr" ? "Synchronisé sur le cloud" : "Synced to Andromeda Cloud");
  return res;
}

/* ════════════════════════════════════════════════════════════════════════
   CARD RENDERERS (16:9 Widescreen Cinema Cards + Portrait Discover Cards)
   ════════════════════════════════════════════════════════════════════════ */
function buildCard169(item, opts = {}) {
  const watched = !opts.hideWatched && isItemWatched(item);
  const art = item.backdropUrl || item.posterUrl || "";
  const typeLbl = item.isLiveEvent ? (item.sportCategory || "Sports") : (item.type === "series" ? (state.lang === "fr" ? "Série" : "Series") : (state.lang === "fr" ? "Film" : "Movie"));
  const subParts = [];
  if (item.rating) subParts.push('<span class="imdb-star">★ ' + esc(item.rating) + '</span>');
  if (item.isLiveEvent && item.startLabel) subParts.push(esc(item.startLabel));
  else {
    subParts.push(esc(typeLbl));
    if (item.year) subParts.push(esc(item.year));
  }
  const el = document.createElement("button");
  el.type = "button";
  el.className = "card-169";
  let badgeHtml = "";
  if (item.isLiveNow) badgeHtml = '<span class="pill-live">LIVE</span>';
  else if (item.isNewSeason) badgeHtml = '<span class="pill-tl">NEW SEASON</span>';
  else if (item.isUnreleased) badgeHtml = '<span class="pill-tl">UNRELEASED</span>';
  else if (item.badgeLabel) badgeHtml = '<span class="pill-tl">' + esc(item.badgeLabel) + '</span>';

  const progressBar = opts.progressPct > 0
    ? '<div class="progress-track"><div class="progress-fill" style="width:' + Math.min(100, Math.round(opts.progressPct)) + '%"></div></div>'
    : "";
  const removeBtn = opts.onRemove ? '<span class="cw-remove" title="Remove">✕</span>' : "";
  const watchedBadge = watched && !opts.onRemove ? '<span class="pill-watched">✓</span>' : "";

  el.innerHTML =
    '<div class="thumb-169">' +
      (art ? '<img src="' + esc(art) + '" alt="' + esc(item.title) + '" loading="lazy">' : '<div class="card-fallback-title">' + esc(item.title) + '</div>') +
      badgeHtml + watchedBadge + removeBtn + progressBar +
    '</div>' +
    '<div class="card-info">' +
      '<div class="card-title">' + esc(item.title) + '</div>' +
      '<div class="card-sub">' + (opts.subOverride ? esc(opts.subOverride) : subParts.join(" · ")) + '</div>' +
    '</div>';

  if (opts.onRemove) {
    el.querySelector(".cw-remove").addEventListener("click", (ev) => { ev.stopPropagation(); opts.onRemove(); });
  }
  el.addEventListener("click", () => {
    if (item.isLiveEvent) openLiveEventDetail(item);
    else openDetail(item);
  });
  return el;
}

function buildPosterCard(item) {
  const watched = isItemWatched(item);
  const art = item.posterUrl || item.backdropUrl || "";
  const typeLbl = item.type === "series" ? (state.lang === "fr" ? "Série" : "Series") : (state.lang === "fr" ? "Film" : "Movie");
  const subParts = [];
  if (item.rating) subParts.push('<span class="imdb-star">★ ' + esc(item.rating) + '</span>');
  subParts.push(esc(typeLbl));
  if (item.year) subParts.push(esc(item.year));

  const el = document.createElement("button");
  el.type = "button";
  el.className = "poster-card";
  el.innerHTML =
    '<div class="poster-thumb">' +
      (art ? '<img src="' + esc(art) + '" alt="' + esc(item.title) + '" loading="lazy">' : '<div class="card-fallback-title">' + esc(item.title) + '</div>') +
      (item.isUnreleased ? '<span class="pill-tl">UNRELEASED</span>' : '') +
      (watched ? '<span class="pill-watched">✓</span>' : '') +
    '</div>' +
    '<div class="card-info">' +
      '<div class="card-title">' + esc(item.title) + '</div>' +
      '<div class="card-sub">' + subParts.join(" · ") + '</div>' +
    '</div>';
  el.addEventListener("click", () => openDetail(item));
  return el;
}

/* ════════════════════════════════════════════════════════════════════════
   HOME HERO CAROUSEL & SHELVES
   ════════════════════════════════════════════════════════════════════════ */
function renderHeroSlide(idx) {
  if (!state.heroItems.length) return;
  state.heroIndex = ((idx % state.heroItems.length) + state.heroItems.length) % state.heroItems.length;
  const item = state.heroItems[state.heroIndex];
  const bg = item.backdropUrl || item.posterUrl || "";
  $("heroBackdrop").style.backgroundImage = bg ? ('url("' + bg + '")') : "none";

  const logoEl = $("heroClearlogo");
  if (item.logoUrl) {
    logoEl.src = item.logoUrl;
    logoEl.alt = item.title;
    logoEl.classList.remove("hidden");
    $("heroTitle").classList.add("hidden");
    logoEl.onerror = () => { logoEl.classList.add("hidden"); $("heroTitle").classList.remove("hidden"); };
  } else {
    logoEl.classList.add("hidden");
    $("heroTitle").classList.remove("hidden");
    $("heroTitle").textContent = item.title;
  }

  const metaParts = [];
  if (item.rating) metaParts.push('<span class="imdb-star">★ ' + esc(item.rating) + (item.ratingSource === "imdb" ? " IMDb" : "") + '</span>');
  if (item.year) metaParts.push('<span>' + esc(item.year) + '</span>');
  metaParts.push('<span>' + (item.type === "series" ? t("navShows") : t("navMovies")) + '</span>');
  if (item.genres && item.genres.length) metaParts.push('<span>' + esc(item.genres.slice(0, 2).join(" · ")) + '</span>');
  $("heroInlineMeta").innerHTML = metaParts.join(" · ");
  $("heroOverview").textContent = item.overview || "";
  $("heroPlayBtn").textContent = t("playBtn");
  $("heroTrailerBtn").textContent = t("trailerBtn");
  $("heroMoreInfoBtn").textContent = t("moreInfoBtn");
  $("heroTrailerBtn").classList.toggle("hidden", !item.trailerYoutubeId);

  $("heroControls").classList.toggle("hidden", state.heroItems.length <= 1);
  $("heroDots").innerHTML = state.heroItems.map((_, i) =>
    '<button type="button" class="hero-dot' + (i === state.heroIndex ? ' active' : '') + '" data-hdot="' + i + '" aria-label="Slide ' + (i + 1) + '"></button>'
  ).join("");
  $("heroDots").querySelectorAll("[data-hdot]").forEach((b) => {
    b.addEventListener("click", () => { renderHeroSlide(Number(b.getAttribute("data-hdot"))); resetHeroAutoAdvance(); });
  });
}

function resetHeroAutoAdvance() {
  clearInterval(state.heroTimer);
  if (state.heroItems.length <= 1) return;
  state.heroTimer = setInterval(() => {
    if (!state.heroHovered && state.activeTab === "home" && $("detailOverlay").classList.contains("hidden")) {
      renderHeroSlide(state.heroIndex + 1);
    }
  }, 7500);
}

function renderHomeShelves() {
  const container = $("homeShelvesContainer");
  const ps = ensureProfileShape();
  const order = [...new Set([...ps.preferences.homeRowOrder, ...DEFAULT_HOME_ROW_ORDER])];
  const rowById = Object.fromEntries(state.homeRows.map((r) => [r.id, r]));
  const localCw = ps.progress.filter((p) => !p.completed && (p.positionMs > 0 || p.durationMs > 0)).slice(0, 14);
  const simklCw = state.simklLibrary.connected ? (state.simklLibrary.watching || []).slice(0, 14) : [];
  const liveNowSports = state.sports.events.filter((e) => e.isLiveNow);

  container.innerHTML = "";
  for (const slotId of order) {
    if (slotId === "home_continue_watching" && (localCw.length || simklCw.length)) {
      const sec = document.createElement("div");
      sec.className = "shelf-section";
      sec.innerHTML = '<div class="shelf-head"><h2>' + esc(t("cwHeading")) + '</h2></div><div class="shelf-row"></div>';
      const rowEl = sec.querySelector(".shelf-row");
      const seenCw = new Set();
      localCw.forEach((p) => {
        const key = (p.imdbId || p.canonicalId || "").toLowerCase();
        if (key) seenCw.add(key);
        const pct = p.durationMs > 0 ? Math.round((p.positionMs / p.durationMs) * 100) : 12;
        const sub = p.mediaType === "SERIES" && p.season ? ("S" + p.season + "E" + p.episode + (p.episodeTitle ? " · " + p.episodeTitle : "")) : (pct + "%");
        rowEl.appendChild(buildCard169({
          id: p.canonicalId, imdbId: p.imdbId || "", tmdbId: p.tmdbId ? Number(p.tmdbId) : undefined,
          type: p.mediaType === "SERIES" ? "series" : "movie",
          title: p.title, posterUrl: p.posterUrl || "", backdropUrl: p.backdropUrl || p.posterUrl || "", year: "", genres: []
        }, {
          progressPct: pct,
          subOverride: sub,
          hideWatched: true,
          onRemove: async () => {
            ps.progress = ps.progress.filter((x) => x !== p);
            renderHomeShelves();
            await pushCloudState(true);
          }
        }));
      });
      simklCw.forEach((it) => {
        const key = (it.imdbId || it.id || "").toLowerCase();
        if (key && seenCw.has(key)) return;
        if (key) seenCw.add(key);
        const epSub = it.nextToWatch
          ? ("Next " + it.nextToWatch + (it.watchedEpisodes && it.totalEpisodes ? " · " + it.watchedEpisodes + "/" + it.totalEpisodes : ""))
          : (it.watchedEpisodes && it.totalEpisodes ? (it.watchedEpisodes + "/" + it.totalEpisodes + " eps") : "");
        const pct = it.totalEpisodes > 0 ? Math.round(((it.watchedEpisodes || 0) / it.totalEpisodes) * 100) : 0;
        rowEl.appendChild(buildCard169(it, {
          progressPct: pct,
          subOverride: epSub || undefined,
          hideWatched: true
        }));
      });
      container.appendChild(sec);
      continue;
    }

    if (slotId === "home_live_sports_now" && enabledCategorySet().has("LIVE_SPORTS") && liveNowSports.length) {
      const sec = document.createElement("div");
      sec.className = "shelf-section";
      sec.innerHTML = '<div class="shelf-head"><h2>' + esc(HOME_ROW_LABELS.home_live_sports_now[state.lang]) + '</h2><button type="button" class="btn btn-secondary btn-sm">' + esc(t("moreBtn")) + '</button></div><div class="shelf-row"></div>';
      sec.querySelector("button").addEventListener("click", () => switchTab("sports"));
      const rowEl = sec.querySelector(".shelf-row");
      liveNowSports.slice(0, 12).forEach((ev) => rowEl.appendChild(buildCard169(ev)));
      container.appendChild(sec);
      continue;
    }

    const row = rowById[slotId];
    if (!row || !row.items || !row.items.length) continue;
    const title = state.lang === "fr" ? (row.titleFr || row.titleEn) : row.titleEn;
    const sec = document.createElement("div");
    sec.className = "shelf-section";
    sec.innerHTML = '<div class="shelf-head"><h2>' + esc(title) + '</h2><button type="button" class="btn btn-secondary btn-sm">' + esc(t("moreBtn")) + '</button></div><div class="shelf-row"></div>';
    sec.querySelector("button").addEventListener("click", () => openMoreGrid(row.id, title, t("navHome"), row.items));
    const rowEl = sec.querySelector(".shelf-row");
    row.items.forEach((it) => rowEl.appendChild(buildCard169(it)));
    container.appendChild(sec);
  }

  if (!container.children.length) {
    container.innerHTML = '<p class="muted" style="color:var(--muted);">No titles available right now.</p>';
  }
}

async function loadHome() {
  const cats = [...enabledCategorySet()].join(",");
  $("homeShelvesContainer").innerHTML = '<div class="spinner"></div>';
  try {
    const [homeRes, sportsRes] = await Promise.all([
      api("/v1/catalog/home?lang=" + state.lang + "&categories=" + encodeURIComponent(cats)),
      enabledCategorySet().has("LIVE_SPORTS") ? api("/v1/catalog/sports").catch(() => ({ ok: false })) : Promise.resolve({ ok: false })
    ]);
    if (sportsRes.ok && sportsRes.data) {
      state.sports = { configured: Boolean(sportsRes.data.configured), pills: sportsRes.data.pills || [], events: sportsRes.data.events || [], selectedSport: "ALL", loaded: true };
    }
    if (homeRes.ok) {
      state.heroItems = homeRes.data.hero || [];
      state.homeRows = homeRes.data.rows || [];
      if (state.heroItems.length) {
        renderHeroSlide(0);
        resetHeroAutoAdvance();
      }
      renderHomeShelves();
    }
  } catch (e) {
    $("homeShelvesContainer").innerHTML = '<div class="status-banner status-err">' + esc(e.message) + '</div>';
  }
}

/* ════════════════════════════════════════════════════════════════════════
   CATEGORY TABS (Movies 8 rows | TV 6 rows | Anime 7 rows | Docs 6 rows)
   ════════════════════════════════════════════════════════════════════════ */
async function loadCategoryTab(category) {
  const titleMap = { movies: t("navMovies"), shows: t("navShows"), anime: t("navAnime"), documentary: t("navDoc") };
  $("categoryViewTitle").textContent = titleMap[category] || category;
  const container = $("categoryShelvesContainer");
  const cacheKey = category + ":" + state.lang + ":" + (enabledCategorySet().has("ANIMATION") ? "1" : "0");
  if (state.categoryCache[cacheKey]) {
    renderCategoryShelves(state.categoryCache[cacheKey], titleMap[category]);
    return;
  }
  container.innerHTML = '<div class="spinner"></div>';
  try {
    const anim = enabledCategorySet().has("ANIMATION") ? "1" : "0";
    const res = await api("/v1/catalog/category?category=" + encodeURIComponent(category) + "&lang=" + state.lang + "&animation=" + anim);
    const rows = res.ok ? (res.data.rows || []) : [];
    state.categoryCache[cacheKey] = rows;
    renderCategoryShelves(rows, titleMap[category]);
  } catch (e) {
    container.innerHTML = '<div class="status-banner status-err">' + esc(e.message) + '</div>';
  }
}

function renderCategoryShelves(rows, eyebrow) {
  const container = $("categoryShelvesContainer");
  container.innerHTML = "";
  if (!rows.length) {
    container.innerHTML = '<p style="color:var(--muted);">No titles available right now.</p>';
    return;
  }
  rows.forEach((row) => {
    const title = state.lang === "fr" ? (row.titleFr || row.titleEn) : row.titleEn;
    const sec = document.createElement("div");
    sec.className = "shelf-section";
    sec.innerHTML = '<div class="shelf-head"><h2>' + esc(title) + '</h2><button type="button" class="btn btn-secondary btn-sm">' + esc(t("moreBtn")) + '</button></div><div class="shelf-row"></div>';
    sec.querySelector("button").addEventListener("click", () => openMoreGrid(row.id, title, eyebrow, row.items));
    const rowEl = sec.querySelector(".shelf-row");
    row.items.forEach((it) => rowEl.appendChild(buildCard169(it)));
    container.appendChild(sec);
  });
}

async function openMoreGrid(rowId, title, eyebrow, initialItems = []) {
  state.moreGrid = { rowId, title, eyebrow, sortIdx: 0, page: 1, items: [...initialItems] };
  $("moreGridEyebrow").textContent = eyebrow.toUpperCase();
  $("moreGridTitle").textContent = title;
  $("moreGridBackBtn").textContent = t("backBtn");
  $("moreGridSortBtn").textContent = SORT_OPTIONS[0][state.lang];
  switchTab("more-grid");
  renderMoreGridItems();
}

function renderMoreGridItems() {
  const grid = $("moreGridItems");
  grid.innerHTML = "";
  state.moreGrid.items.forEach((it) => grid.appendChild(buildCard169(it)));
}

async function fetchMoreGridPage(reset = false) {
  if (reset) { state.moreGrid.page = 1; state.moreGrid.items = []; $("moreGridItems").innerHTML = '<div class="spinner"></div>'; }
  else state.moreGrid.page++;
  const sort = SORT_OPTIONS[state.moreGrid.sortIdx].id;
  const anim = enabledCategorySet().has("ANIMATION") ? "1" : "0";
  const res = await api("/v1/catalog/discover?rowId=" + encodeURIComponent(state.moreGrid.rowId) + "&sort=" + sort + "&page=" + state.moreGrid.page + "&lang=" + state.lang + "&animation=" + anim);
  if (res.ok && res.data.items) {
    state.moreGrid.items = reset ? res.data.items : [...state.moreGrid.items, ...res.data.items];
    renderMoreGridItems();
  }
}

/* ════════════════════════════════════════════════════════════════════════
   DISCOVER & NETWORKS / STUDIOS BRAND CATALOGS (1:1 DiscoverScreen.kt)
   ════════════════════════════════════════════════════════════════════════ */
function renderDiscoverGenres() {
  const strip = $("discoverGenreStrip");
  if (!state.discover.genres.length || state.discover.filter === "brands" || state.discover.brand) {
    strip.classList.add("hidden");
    return;
  }
  strip.classList.remove("hidden");
  const pills = [{ id: null, label: t("allGenres") }, ...state.discover.genres.map((g) => ({ id: g.id, label: state.lang === "fr" ? g.nameFr : g.nameEn }))];
  strip.innerHTML = pills.map((p) =>
    '<button type="button" class="genre-chip' + (state.discover.genreId === p.id ? ' active' : '') + '" data-genre-id="' + (p.id === null ? '' : p.id) + '">' + esc(p.label) + '</button>'
  ).join("");
  strip.querySelectorAll("[data-genre-id]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const raw = btn.getAttribute("data-genre-id");
      state.discover.genreId = raw ? Number(raw) : null;
      renderDiscoverGenres();
      loadDiscover(true);
    });
  });
}

function renderBrandsHub() {
  const makeTile = (b) => {
    const el = document.createElement("button");
    el.type = "button";
    el.className = "brand-tile";
    el.style.setProperty("--brand-color", b.accentHex);
    el.innerHTML = '<div class="brand-mono">' + esc(b.monogram) + '</div><div class="brand-label">' + esc(b.name) + '</div>';
    el.addEventListener("click", () => openBrandCatalog(b));
    return el;
  };
  $("networksGrid").innerHTML = "";
  state.discover.networks.forEach((b) => $("networksGrid").appendChild(makeTile(b)));
  $("studiosGrid").innerHTML = "";
  state.discover.studios.forEach((b) => $("studiosGrid").appendChild(makeTile(b)));
}

function openBrandCatalog(brand) {
  state.discover.brand = brand;
  state.discover.brandMedia = brand.defaultMediaFilter || "all";
  state.discover.sortIdx = 0;
  $("discoverMainHeader").classList.add("hidden");
  $("discoverBrandsHub").classList.add("hidden");
  $("discoverGenreStrip").classList.add("hidden");
  $("discoverBrandHeader").classList.remove("hidden");
  $("discoverBrandMediaRow").classList.remove("hidden");
  $("discoverBrandEyebrow").textContent = brand.kind === "studio" ? "FILM STUDIO" : "STREAMING NETWORK";
  $("discoverBrandName").textContent = brand.name;
  $("discoverBrandBackBtn").textContent = t("backBtn");
  $("discoverBrandSortBtn").textContent = SORT_OPTIONS[0][state.lang];

  const opts = [];
  if (brand.supportsMovies && brand.supportsTv) opts.push({ id: "all", label: t("discAll") });
  if (brand.supportsMovies) opts.push({ id: "movies", label: t("navMovies") });
  if (brand.supportsTv) opts.push({ id: "tv", label: t("navShows") });
  $("discoverBrandMediaPills").innerHTML = opts.map((o) =>
    '<button type="button" class="pill-btn' + (state.discover.brandMedia === o.id ? ' active' : '') + '" data-bm="' + o.id + '">' + esc(o.label) + '</button>'
  ).join("");
  $("discoverBrandMediaPills").querySelectorAll("[data-bm]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.discover.brandMedia = btn.getAttribute("data-bm");
      $("discoverBrandMediaPills").querySelectorAll("[data-bm]").forEach((x) => x.classList.toggle("active", x === btn));
      loadDiscover(true);
    });
  });
  loadDiscover(true);
}

async function loadDiscover(reset = true) {
  const d = state.discover;
  if (reset) { d.page = 1; d.items = []; }
  else d.page++;

  const isBrandsHub = d.filter === "brands" && !d.brand;
  $("discoverBrandsHub").classList.toggle("hidden", !isBrandsHub);
  $("discoverResultsGrid").classList.toggle("hidden", isBrandsHub);
  $("discoverLoadMoreWrap").classList.toggle("hidden", isBrandsHub);
  $("discoverSortBtn").classList.toggle("hidden", isBrandsHub);
  $("discoverSortBtn").textContent = SORT_OPTIONS[d.sortIdx][state.lang];
  $("discoverBrandSortBtn").textContent = SORT_OPTIONS[d.sortIdx][state.lang];

  const qs = new URLSearchParams({
    filter: d.filter,
    sort: SORT_OPTIONS[d.sortIdx].id,
    page: String(d.page),
    lang: state.lang,
    animation: enabledCategorySet().has("ANIMATION") ? "1" : "0"
  });
  if (d.genreId && !d.brand) qs.set("genre", String(d.genreId));
  if (d.brand) { qs.set("brand", d.brand.id); qs.set("brandMedia", d.brandMedia); }

  if (reset && !isBrandsHub) $("discoverResultsGrid").innerHTML = '<div class="spinner" style="grid-column:1/-1;"></div>';
  const res = await api("/v1/catalog/discover?" + qs.toString());
  if (!res.ok) return;
  if (res.data.genres && !d.genres.length) d.genres = res.data.genres;
  if (isBrandsHub) {
    d.networks = res.data.networks || [];
    d.studios = res.data.studios || [];
    renderDiscoverGenres();
    renderBrandsHub();
    return;
  }
  renderDiscoverGenres();
  const next = res.data.items || [];
  d.items = reset ? next : [...d.items, ...next];
  const grid = $("discoverResultsGrid");
  grid.innerHTML = "";
  d.items.forEach((it) => grid.appendChild(buildPosterCard(it)));
  $("discoverLoadMoreWrap").classList.toggle("hidden", next.length === 0);
}

/* ════════════════════════════════════════════════════════════════════════
   LIVE SPORTS TAB (1:1 LiveSportsScreen.kt)
   ════════════════════════════════════════════════════════════════════════ */
async function loadSports(force = false) {
  if (state.sports.loaded && !force) { renderSports(); return; }
  $("sportsRefreshBtn").textContent = "…";
  try {
    const res = await api("/v1/catalog/sports");
    if (res.ok) {
      state.sports = { configured: Boolean(res.data.configured), pills: res.data.pills || [], events: res.data.events || [], selectedSport: "ALL", loaded: true };
    }
  } finally {
    $("sportsRefreshBtn").textContent = t("refreshBtn");
    renderSports();
  }
}

function renderSports() {
  const sp = state.sports;
  $("sportsUnconfiguredCard").classList.toggle("hidden", sp.configured);
  if (!sp.configured) {
    $("sportsPillsRow").innerHTML = "";
    $("sportsLiveSection").classList.add("hidden");
    $("sportsUpcomingSection").classList.add("hidden");
    $("sportsSummarySub").textContent = "";
    return;
  }
  const liveTotal = sp.events.filter((e) => e.isLiveNow).length;
  const upTotal = sp.events.length - liveTotal;
  $("sportsSummarySub").textContent = liveTotal + " " + t("sportsLiveNow") + " · " + upTotal + " " + t("sportsUpcoming");

  $("sportsPillsRow").innerHTML = sp.pills.map((p) =>
    '<button type="button" class="sport-pill' + (sp.selectedSport === p.id ? ' active' : '') + '" data-sp-id="' + esc(p.id) + '">' +
      '<span>' + esc(p.label) + '</span>' +
      (p.liveCount > 0 ? '<span class="live-count-badge">' + p.liveCount + ' LIVE</span>' : '') +
    '</button>'
  ).join("");
  $("sportsPillsRow").querySelectorAll("[data-sp-id]").forEach((b) => {
    b.addEventListener("click", () => { sp.selectedSport = b.getAttribute("data-sp-id"); renderSports(); });
  });

  const filtered = sp.selectedSport === "ALL" ? sp.events : sp.events.filter((e) => e.sportCategory === sp.selectedSport);
  const live = filtered.filter((e) => e.isLiveNow);
  const upcoming = filtered.filter((e) => !e.isLiveNow);

  $("sportsLiveSection").classList.toggle("hidden", !live.length);
  $("sportsLiveGrid").innerHTML = "";
  live.forEach((ev) => $("sportsLiveGrid").appendChild(buildCard169(ev, { hideWatched: true })));

  $("sportsUpcomingSection").classList.toggle("hidden", !upcoming.length);
  $("sportsUpcomingGrid").innerHTML = "";
  upcoming.forEach((ev) => $("sportsUpcomingGrid").appendChild(buildCard169(ev, { hideWatched: true })));

  const empty = !live.length && !upcoming.length;
  $("sportsEmptyMsg").classList.toggle("hidden", !empty);
  $("sportsEmptyMsg").textContent = empty ? "No events scheduled right now." : "";
}

/* ════════════════════════════════════════════════════════════════════════
   LIBRARY & SEARCH
   ════════════════════════════════════════════════════════════════════════ */
function renderLibrary() {
  const ps = ensureProfileShape();
  const sl = state.simklLibrary;
  const lib = state.library;
  const grid = $("libraryGrid");
  const syncSub = $("librarySyncSub");
  const simklBadge = $("librarySimklBadge");
  const alertEl = $("librarySyncAlert");

  if (sl.loading && !sl.connected) {
    syncSub.classList.add("hidden");
    simklBadge.classList.add("hidden");
    setBanner(alertEl, t("libSyncing"), "info");
    grid.innerHTML = '<div class="spinner" style="grid-column:1/-1;"></div>';
    $("libraryEmpty").classList.add("hidden");
    return;
  }

  if (sl.error) {
    setBanner(alertEl, sl.error, sl.authExpired ? "err" : "info");
  } else {
    setBanner(alertEl, "");
  }

  if (sl.connected && sl.loaded) {
    // Hide the generic fallback subtitle once live Simkl library is synced
    syncSub.classList.add("hidden");

    const uniqueAllMap = new Map();
    const addUnique = (arr) => {
      (arr || []).forEach((it) => {
        const key = it.type + ":" + (it.imdbId || it.tmdbId || it.simklId || it.id);
        if (!uniqueAllMap.has(key)) uniqueAllMap.set(key, it);
      });
    };
    addUnique(sl.watching);
    addUnique(sl.watchlist);
    addUnique(sl.watched);
    addUnique(sl.favorites);
    const allSimklItems = [...uniqueAllMap.values()];

    const totalCount = allSimklItems.length;
    const uname = sl.username || ps.simkl.username || "Simkl";
    simklBadge.textContent = "Simkl · " + uname + " · " + totalCount + (state.lang === "fr" ? " titres" : " titles");
    simklBadge.classList.remove("hidden");

    const stats = sl.stats || {
      moviesWatched: sl.watched.filter((i) => i.type === "movie").length,
      episodesWatched: 0,
      totalHoursWatched: 0
    };
    $("statMoviesVal").textContent = String(stats.moviesWatched || 0);
    $("statEpsVal").textContent = String(stats.episodesWatched || 0);
    $("statHoursVal").textContent = String(stats.totalHoursWatched || 0) + "h";

    let sourceItems = allSimklItems;
    if (lib.status === "watching") sourceItems = sl.watching || [];
    else if (lib.status === "watchlist") sourceItems = sl.watchlist || [];
    else if (lib.status === "watched") sourceItems = sl.watched || [];
    else if (lib.status === "favorites") sourceItems = sl.favorites || [];

    let items = sourceItems.filter((it) => {
      if (lib.type === "movie" && it.type !== "movie") return false;
      if (lib.type === "series" && (it.type !== "series" || it.isAnime)) return false;
      if (lib.type === "anime" && !it.isAnime) return false;
      if (lib.search && !String(it.title || "").toLowerCase().includes(lib.search.toLowerCase())) return false;
      return true;
    });

    if (lib.status === "favorites" && lib.sortIdx === 0) {
      items = [...items].sort((a, b) => Number(a.playlistRank || 9999) - Number(b.playlistRank || 9999));
    } else if (lib.sortIdx === 1) {
      items = [...items].sort((a, b) => String(a.title || "").localeCompare(String(b.title || "")));
    } else {
      items = [...items].sort((a, b) => Number(b.lastWatchedAtMs || 0) - Number(a.lastWatchedAtMs || 0));
    }

    grid.innerHTML = "";
    $("libraryEmpty").classList.toggle("hidden", items.length > 0);
    items.forEach((it) => {
      const pct = it.listStatus === "watching" && it.totalEpisodes > 0
        ? Math.round(((it.watchedEpisodes || 0) / it.totalEpisodes) * 100)
        : 0;
      const subOverride = it.listStatus === "watching" && it.nextToWatch
        ? ("Next " + it.nextToWatch + (it.watchedEpisodes && it.totalEpisodes ? " · " + it.watchedEpisodes + "/" + it.totalEpisodes : ""))
        : undefined;
      grid.appendChild(buildCard169(it, {
        progressPct: pct,
        subOverride,
        hideWatched: it.listStatus === "watching" || it.listStatus === "watchlist"
      }));
    });
    return;
  }

  // Fallback for accounts without Simkl linked yet: render local cloud progress
  syncSub.classList.remove("hidden");
  simklBadge.classList.add("hidden");
  const all = ps.progress || [];
  const moviesWatched = all.filter((p) => p.completed && p.mediaType !== "SERIES").length;
  const epsWatched = all.filter((p) => p.completed && p.mediaType === "SERIES").length;
  const totalMs = all.reduce((acc, p) => acc + (p.completed ? (p.durationMs || (p.mediaType === "SERIES" ? 45*60*1000 : 110*60*1000)) : (p.positionMs || 0)), 0);
  $("statMoviesVal").textContent = String(moviesWatched);
  $("statEpsVal").textContent = String(epsWatched);
  $("statHoursVal").textContent = Math.round(totalMs / 3600000) + "h";

  let items = all.filter((p) => {
    if (lib.status === "watched" && !p.completed) return false;
    if (lib.status === "watching" && p.completed) return false;
    if (lib.status === "watchlist" || lib.status === "favorites") return false;
    if (lib.type === "movie" && p.mediaType === "SERIES") return false;
    if (lib.type === "series" && p.mediaType !== "SERIES") return false;
    if (lib.type === "anime") return false;
    if (lib.search && !String(p.title || "").toLowerCase().includes(lib.search.toLowerCase())) return false;
    return true;
  });
  if (lib.sortIdx === 1) items = [...items].sort((a, b) => String(a.title || "").localeCompare(String(b.title || "")));
  else items = [...items].sort((a, b) => Number(b.updatedAtMs || 0) - Number(a.updatedAtMs || 0));

  grid.innerHTML = "";
  $("libraryEmpty").classList.toggle("hidden", items.length > 0);
  items.forEach((p) => {
    const pct = p.completed ? 100 : (p.durationMs > 0 ? Math.round((p.positionMs / p.durationMs) * 100) : 0);
    grid.appendChild(buildCard169({
      id: p.canonicalId, imdbId: p.imdbId || "", tmdbId: p.tmdbId ? Number(p.tmdbId) : undefined,
      type: p.mediaType === "SERIES" ? "series" : "movie",
      title: p.title, posterUrl: p.posterUrl || "", backdropUrl: p.backdropUrl || p.posterUrl || "", year: "", genres: []
    }, { progressPct: p.completed ? 0 : pct }));
  });
}

async function loadPreSearch() {
  if ($("searchInput").value.trim()) return;
  if (state.search.preItems.length) {
    renderSearchResults(state.search.preItems, state.lang === "fr" ? "Tendances du moment" : "Trending Now");
    return;
  }
  const res = await api("/v1/catalog/discover?filter=all&sort=trending&page=1&lang=" + state.lang);
  if (res.ok && res.data.items) {
    state.search.preItems = res.data.items;
    renderSearchResults(state.search.preItems, state.lang === "fr" ? "Tendances du moment" : "Trending Now");
  }
}

function renderSearchResults(items, statusText) {
  const f = state.search.type;
  const filtered = f === "all" ? items : items.filter((i) => i.type === f);
  $("searchStatus").textContent = statusText || "";
  const grid = $("searchGrid");
  grid.innerHTML = "";
  filtered.forEach((it) => grid.appendChild(buildPosterCard(it)));
}

/* ════════════════════════════════════════════════════════════════════════
   FULL-SCREEN CINEMATIC DETAIL VIEW & STREAM PLAYER (1:1 DetailScreen.kt)
   ════════════════════════════════════════════════════════════════════════ */
function stopActivePlayer() {
  const v = $("detailVideo");
  clearInterval(state.detail.progressTimer);
  if (state.detail.hls) { try { state.detail.hls.destroy(); } catch {} state.detail.hls = null; }
  v.pause();
  v.removeAttribute("src");
  v.load();
}

function closeDetailOverlay() {
  stopActivePlayer();
  $("detailOverlay").classList.add("hidden");
  document.body.style.overflow = "";
}

function updateDetailWatchedBtn() {
  const item = state.detail.item;
  if (!item) return;
  const watched = isItemWatched(item);
  $("detailWatchedBtn").textContent = watched ? t("watchedDone") : t("markWatched");
  $("detailWatchedBtn").className = "btn btn-sm " + (watched ? "btn-emerald" : "btn-secondary");
}

async function openDetail(item, autoPlay = false) {
  stopActivePlayer();
  state.detail = { item, meta: null, season: 1, episode: 1, episodeTitle: "", streams: [], hls: null, progressTimer: null };
  $("detailOverlay").classList.remove("hidden");
  $("detailOverlay").scrollTop = 0;
  document.body.style.overflow = "hidden";
  $("detailBackBtn").textContent = t("backBtn");
  $("detailPlayPrimaryBtn").textContent = t("playBtn");
  $("detailServersBtn").textContent = t("serversBtn");
  $("detailTrailerBtn").textContent = t("trailerBtn");
  $("detailPlayerPanel").classList.add("hidden");
  $("detailVideoWrap").classList.add("hidden");
  $("detailStreamsList").innerHTML = "";
  $("detailSeasonsSection").classList.add("hidden");
  $("detailTrailerBtn").classList.toggle("hidden", !item.trailerYoutubeId);
  setBanner($("detailStreamStatus"), "");

  const art = item.backdropUrl || item.posterUrl || "";
  $("detailBgFixed").style.backgroundImage = art ? ('url("' + art + '")') : "none";
  $("detailLogo").classList.add("hidden");
  $("detailTitle").classList.remove("hidden");
  $("detailTitle").textContent = item.title;
  $("detailOverview").textContent = item.overview || "";
  $("detailCast").classList.add("hidden");
  renderDetailMetaLine(item);
  updateDetailWatchedBtn();

  try {
    const qs = new URLSearchParams({ type: item.type, id: item.id, lang: state.lang, title: item.title });
    const res = await api("/v1/catalog/meta?" + qs.toString());
    if (res.ok && res.data.meta) {
      const m = res.data.meta;
      state.detail.meta = m;
      if (m.backdropUrl) $("detailBgFixed").style.backgroundImage = 'url("' + m.backdropUrl + '")';
      if (m.logoUrl) {
        $("detailLogo").src = m.logoUrl;
        $("detailLogo").alt = m.title || item.title;
        $("detailLogo").classList.remove("hidden");
        $("detailTitle").classList.add("hidden");
        $("detailLogo").onerror = () => { $("detailLogo").classList.add("hidden"); $("detailTitle").classList.remove("hidden"); };
      }
      if (m.overview) $("detailOverview").textContent = m.overview;
      if (m.trailerYoutubeId) $("detailTrailerBtn").classList.remove("hidden");
      if (Array.isArray(m.cast) && m.cast.length) {
        $("detailCast").textContent = (state.lang === "fr" ? "Avec : " : "Starring: ") + m.cast.join(", ");
        $("detailCast").classList.remove("hidden");
      }
      renderDetailMetaLine({ ...item, ...m });
      if (item.type === "series" && Array.isArray(m.seasons) && m.seasons.length) {
        renderSeasonTabs(m.seasons, m.activeSeason || m.seasons[0].season);
        renderEpisodes(m.episodes || []);
      }
    }
  } catch {}

  if (autoPlay) findAndShowStreams(true);
}

function renderDetailMetaLine(m) {
  const parts = [];
  if (m.rating) parts.push('<span class="imdb-star">★ ' + esc(m.rating) + (m.ratingSource === "imdb" ? " IMDb" : "") + '</span>');
  if (m.year) parts.push('<span>' + esc(m.year) + '</span>');
  if (m.runtime) parts.push('<span>' + esc(m.runtime) + '</span>');
  if (Array.isArray(m.genres) && m.genres.length) parts.push('<span>' + esc(m.genres.slice(0, 3).join(" · ")) + '</span>');
  $("detailMetaLine").innerHTML = parts.join(" · ");
}

function renderSeasonTabs(seasons, activeSeason) {
  state.detail.season = activeSeason;
  $("detailSeasonsSection").classList.remove("hidden");
  $("detailSeasonTabs").innerHTML = seasons.map((s) =>
    '<button type="button" class="genre-chip' + (Number(s.season) === Number(activeSeason) ? ' active' : '') + '" data-season="' + s.season + '">' + esc(s.name || ("Season " + s.season)) + '</button>'
  ).join("");
  $("detailSeasonTabs").querySelectorAll("[data-season]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const sn = Number(btn.getAttribute("data-season"));
      renderSeasonTabs(seasons, sn);
      $("detailEpisodesGrid").innerHTML = '<div class="spinner" style="grid-column:1/-1;"></div>';
      const qs = new URLSearchParams({ type: "series", id: state.detail.item.id, lang: state.lang, season: String(sn), title: state.detail.item.title });
      const res = await api("/v1/catalog/meta?" + qs.toString());
      if (res.ok && res.data.meta) renderEpisodes(res.data.meta.episodes || []);
    });
  });
}

function renderEpisodes(episodes) {
  const grid = $("detailEpisodesGrid");
  grid.innerHTML = "";
  const fallbackImg = state.detail.meta?.backdropUrl || state.detail.item?.backdropUrl || "";
  episodes.forEach((ep) => {
    const watched = isItemWatched(state.detail.item, ep.season, ep.episode);
    const card = document.createElement("button");
    card.type = "button";
    card.className = "ep-card";
    const still = ep.stillUrl || fallbackImg;
    card.innerHTML =
      '<div class="ep-still">' +
        (still ? '<img src="' + esc(still) + '" alt="' + esc(ep.name) + '" loading="lazy">' : '') +
        '<span class="ep-num-badge">S' + ep.season + ' · E' + ep.episode + (ep.runtime ? ' · ' + esc(ep.runtime) : '') + '</span>' +
        (watched ? '<span class="pill-watched">✓</span>' : '') +
      '</div>' +
      '<div class="ep-body">' +
        '<div class="ep-title">' + esc(ep.name) + '</div>' +
        (ep.overview ? '<div class="ep-desc">' + esc(ep.overview) + '</div>' : '') +
      '</div>';
    card.addEventListener("click", () => {
      state.detail.season = ep.season;
      state.detail.episode = ep.episode;
      state.detail.episodeTitle = ep.name;
      findAndShowStreams(true);
    });
    grid.appendChild(card);
  });
}

async function openLiveEventDetail(ev) {
  stopActivePlayer();
  state.detail = { item: ev, meta: null, season: 0, episode: 0, episodeTitle: "", streams: [], hls: null, progressTimer: null };
  $("detailOverlay").classList.remove("hidden");
  $("detailOverlay").scrollTop = 0;
  document.body.style.overflow = "hidden";
  $("detailBgFixed").style.backgroundImage = ev.backdropUrl ? ('url("' + ev.backdropUrl + '")') : "none";
  $("detailLogo").classList.add("hidden");
  $("detailTitle").classList.remove("hidden");
  $("detailTitle").textContent = ev.title;
  $("detailMetaLine").innerHTML = (ev.isLiveNow ? '<span class="badge b-fix">LIVE NOW</span> ' : '') + '<span>' + esc(ev.sportCategory || "Sports") + '</span> · <span>' + esc(ev.startLabel || "") + '</span>';
  $("detailOverview").textContent = ev.overview || "";
  $("detailCast").classList.add("hidden");
  $("detailTrailerBtn").classList.add("hidden");
  $("detailSeasonsSection").classList.add("hidden");
  $("detailPlayerPanel").classList.remove("hidden");
  $("detailVideoWrap").classList.add("hidden");
  $("detailNowPlayingLabel").textContent = ev.title;
  $("detailStreamsList").innerHTML = "";
  setBanner($("detailStreamStatus"), "Resolving live sports streams…", "info");

  try {
    const qs = new URLSearchParams({ addonId: ev.addonId || "", type: ev.stremioType || "", id: ev.stremioId || "" });
    const res = await api("/v1/catalog/sports/streams?" + qs.toString());
    const streams = res.ok ? (res.data.streams || []) : [];
    if (!streams.length) {
      setBanner($("detailStreamStatus"), "No active live streams returned for this event right now.", "err");
      return;
    }
    setBanner($("detailStreamStatus"), "");
    renderStreamList(streams, true);
  } catch (e) {
    setBanner($("detailStreamStatus"), e.message, "err");
  }
}

async function findAndShowStreams(autoStartFirst = false) {
  const item = state.detail.item;
  if (!item) return;
  if (item.isLiveEvent) { openLiveEventDetail(item); return; }
  $("detailPlayerPanel").classList.remove("hidden");
  $("detailPlayerPanel").scrollIntoView({ behavior: "smooth", block: "nearest" });
  const label = item.type === "series"
    ? (item.title + " · S" + state.detail.season + "E" + state.detail.episode + (state.detail.episodeTitle ? " — " + state.detail.episodeTitle : ""))
    : item.title;
  $("detailNowPlayingLabel").textContent = label;
  $("detailStreamsList").innerHTML = "";
  setBanner($("detailStreamStatus"), state.lang === "fr" ? "Recherche des flux TorBox…" : "Resolving TorBox streams…", "info");

  const imdbId = state.detail.meta?.imdbId || item.imdbId || (String(item.id).startsWith("tt") ? item.id : "");
  if (!imdbId) {
    setBanner($("detailStreamStatus"), "Could not resolve IMDb ID for this title yet. Configure a TMDB key in Settings → Admin for instant resolution.", "err");
    return;
  }

  try {
    const qs = new URLSearchParams({
      type: item.type, imdbId,
      season: String(state.detail.season || 1),
      episode: String(state.detail.episode || 1)
    });
    const res = await api("/v1/catalog/streams?" + qs.toString());
    if (!res.ok) {
      setBanner($("detailStreamStatus"), res.data.error || "Could not fetch streams.", "err");
      return;
    }
    const streams = res.data.streams || [];
    if (!streams.length) {
      setBanner($("detailStreamStatus"), "No cached TorBox streams found for this title right now.", "err");
      return;
    }
    setBanner($("detailStreamStatus"), "");
    renderStreamList(streams, autoStartFirst);
  } catch (e) {
    setBanner($("detailStreamStatus"), e.message, "err");
  }
}

function loadHlsJsOnce() {
  if (window.Hls) return Promise.resolve(window.Hls);
  return new Promise((resolve) => {
    const s = document.createElement("script");
    s.src = "https://cdn.jsdelivr.net/npm/hls.js@1.5.17/dist/hls.min.js";
    s.onload = () => resolve(window.Hls || null);
    s.onerror = () => resolve(null);
    document.head.appendChild(s);
  });
}

async function playStreamUrl(streamUrl, label) {
  stopActivePlayer();
  const video = $("detailVideo");
  $("detailVideoWrap").classList.remove("hidden");
  $("detailNowPlayingLabel").textContent = label || state.detail.item?.title || "Playing";

  const isHls = /\\.m3u8(\\?|$)/i.test(streamUrl) || streamUrl.includes("/v1/stream/proxy");
  if (isHls && !video.canPlayType("application/vnd.apple.mpegurl")) {
    const HlsLib = await loadHlsJsOnce();
    if (HlsLib && HlsLib.isSupported()) {
      const hls = new HlsLib();
      state.detail.hls = hls;
      hls.loadSource(streamUrl);
      hls.attachMedia(video);
      hls.on(HlsLib.Events.MANIFEST_PARSED, () => video.play().catch(() => {}));
    } else {
      video.src = streamUrl;
      video.play().catch(() => {});
    }
  } else {
    video.src = streamUrl;
    video.play().catch(() => {});
  }

  // Sync watch progress every 15s during playback (non-live)
  if (state.detail.item && !state.detail.item.isLiveEvent) {
    state.detail.progressTimer = setInterval(() => {
      if (!video.paused && video.duration > 30) {
        saveProgressSnapshot(video.currentTime * 1000, video.duration * 1000);
      }
    }, 15000);
  }
}

function saveProgressSnapshot(positionMs, durationMs, forceCompleted) {
  const item = state.detail.item;
  if (!item || item.isLiveEvent) return;
  const ps = ensureProfileShape();
  const completed = forceCompleted !== undefined ? forceCompleted : (durationMs > 0 && positionMs / durationMs >= 0.85);
  const s = item.type === "series" ? (state.detail.season || 1) : 0;
  const e = item.type === "series" ? (state.detail.episode || 1) : 0;
  const canonicalId = state.detail.meta?.imdbId || item.imdbId || item.id;
  const idx = ps.progress.findIndex((p) => p.canonicalId === canonicalId && Number(p.season || 0) === s && Number(p.episode || 0) === e);
  const rec = {
    canonicalId,
    mediaType: item.type === "series" ? "SERIES" : "MOVIE",
    title: item.title,
    episodeTitle: state.detail.episodeTitle || "",
    season: s, episode: e,
    posterUrl: item.posterUrl || state.detail.meta?.posterUrl || null,
    backdropUrl: item.backdropUrl || state.detail.meta?.backdropUrl || null,
    positionMs: Math.round(positionMs),
    durationMs: Math.round(durationMs),
    completed,
    imdbId: state.detail.meta?.imdbId || item.imdbId || null,
    tmdbId: item.tmdbId ? String(item.tmdbId) : null,
    updatedAtMs: Date.now()
  };
  if (idx >= 0) ps.progress[idx] = rec;
  else ps.progress.unshift(rec);
  updateDetailWatchedBtn();
  pushCloudState(true);
}

function renderStreamList(streams, autoStartFirst) {
  const ps = ensureProfileShape();
  const prefQ = String(ps.playerSettings.preferredQuality || "1080p").toUpperCase();
  const sorted = [...streams].sort((a, b) => {
    const am = prefQ !== "AUTO" && String(a.quality || "").toUpperCase().includes(prefQ) ? 1 : 0;
    const bm = prefQ !== "AUTO" && String(b.quality || "").toUpperCase().includes(prefQ) ? 1 : 0;
    return bm - am;
  });

  const list = $("detailStreamsList");
  list.innerHTML = "";
  sorted.forEach((s, idx) => {
    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = "stream-btn";
    btn.innerHTML = '<span>' + esc(s.label || (s.source + " · " + s.quality)) + '</span><span class="badge b-option">' + esc(s.quality || "PLAY") + '</span>';
    btn.addEventListener("click", () => {
      list.querySelectorAll(".stream-btn").forEach((x) => x.classList.remove("active"));
      btn.classList.add("active");
      playStreamUrl(s.url, s.label);
    });
    list.appendChild(btn);
    if (autoStartFirst && idx === 0) btn.click();
  });
}

function openTrailerModal(ytId, title) {
  if (!ytId) return;
  $("trailerModalTitle").textContent = (title || "Trailer") + " — Official Trailer";
  $("trailerIframe").src = "https://www.youtube-nocookie.com/embed/" + encodeURIComponent(ytId) + "?autoplay=1&rel=0";
  $("trailerModal").classList.remove("hidden");
}

function closeTrailerModal() {
  $("trailerIframe").src = "";
  $("trailerModal").classList.add("hidden");
}

/* ════════════════════════════════════════════════════════════════════════
   RELEASES & ADMIN CONSOLE
   ════════════════════════════════════════════════════════════════════════ */
async function loadLatestRelease() {
  try {
    const r = await fetch("/releases/latest.json", { cache: "no-store" });
    if (!r.ok) return;
    const m = await r.json();
    $("relVersionTitle").textContent = "Andromeda v" + (m.version || "1.0.0") + " (Build " + (m.versionCode || 3) + ")";
    $("relDateSub").textContent = m.pub_date ? ("Released " + String(m.pub_date).slice(0, 10)) : "Up to date";
    const changes = Array.isArray(m.changes) ? m.changes : [];
    const badges = dict().catBadges;
    $("relChanges").innerHTML = changes.map((c) => {
      const cat = c.category || "feature";
      const txt = state.lang === "fr" ? (c.fr || c.en || "") : (c.en || "");
      return '<div class="change-row"><span class="badge b-' + esc(cat) + '">' + esc(badges[cat] || cat) + '</span><span>' + esc(txt) + '</span></div>';
    }).join("");
  } catch {}
}

async function loadAdminOverview() {
  if (state.role !== "admin") return;
  const res = await api("/v1/admin/overview");
  if (!res.ok) { setBanner($("adminBannerMsg"), res.data.error || "Could not load Admin console.", "err"); return; }
  state.adminOverview = res.data;
  const pending = res.data.pendingRequests || [];
  const users = res.data.users || [];
  const addons = res.data.sportsAddons || [];

  $("adminPendingCountPill").textContent = String(pending.length);
  $("adminPendingCountPill").classList.toggle("hidden", pending.length === 0);

  const pList = $("adminPendingList");
  if (!pending.length) {
    pList.innerHTML = '<div class="admin-item"><span style="font-size:13px;color:var(--muted);">No pending code requests right now.</span></div>';
  } else {
    pList.innerHTML = pending.map((req) =>
      '<div class="admin-item">' +
        '<div class="admin-item-head"><strong>' + esc(req.requesterName) + '</strong><span class="badge b-option">' + esc(req.requestType === "returning" ? "Returning" : "New Viewer") + '</span></div>' +
        '<div style="font-size:12.5px;color:var(--muted);">' + esc(req.deviceName || "Andromeda") + (req.note ? " · " + esc(req.note) : "") + '</div>' +
        '<div class="btn-row">' +
          '<button type="button" class="btn btn-emerald btn-sm" data-approve-req="' + esc(req.id) + '" data-req-name="' + esc(req.requesterName) + '">Approve &amp; Generate Code</button>' +
          '<button type="button" class="btn btn-danger btn-sm" data-decline-req="' + esc(req.id) + '">Decline</button>' +
        '</div>' +
      '</div>'
    ).join("");
    pList.querySelectorAll("[data-approve-req]").forEach((b) => {
      b.addEventListener("click", async () => {
        const id = b.getAttribute("data-approve-req");
        const r = await api("/v1/admin/requests/" + encodeURIComponent(id) + "/approve", { method: "POST", body: { username: b.getAttribute("data-req-name") } });
        if (r.ok) {
          setBanner($("adminBannerMsg"), "Approved! One-time code for " + r.data.user.username + ": " + r.data.code, "ok");
          navigator.clipboard?.writeText(r.data.code).catch(() => {});
          showToast("Code copied: " + r.data.code);
          loadAdminOverview();
        } else setBanner($("adminBannerMsg"), r.data.error || "Approval failed.", "err");
      });
    });
    pList.querySelectorAll("[data-decline-req]").forEach((b) => {
      b.addEventListener("click", async () => {
        const id = b.getAttribute("data-decline-req");
        const r = await api("/v1/admin/requests/" + encodeURIComponent(id) + "/decline", { method: "POST" });
        if (r.ok) loadAdminOverview();
      });
    });
  }

  const uList = $("adminUsersList");
  if (!users.length) {
    uList.innerHTML = '<div class="admin-item"><span style="font-size:13px;color:var(--muted);">No managed viewer accounts yet.</span></div>';
  } else {
    uList.innerHTML = users.map((u) => {
      const revoked = u.status !== "active";
      return '<div class="admin-item">' +
        '<div class="admin-item-head"><strong>' + esc(u.username) + '</strong><span class="badge ' + (revoked ? "b-fix" : "b-performance") + '">' + (revoked ? "Revoked" : "Active") + '</span></div>' +
        (u.activeCode ? '<div class="btn-row"><span class="code-pill">' + esc(u.activeCode) + '</span><button type="button" class="btn btn-secondary btn-sm" data-copy-code="' + esc(u.activeCode) + '">Copy</button></div>' : '') +
        '<div class="btn-row">' +
          '<button type="button" class="btn btn-secondary btn-sm" data-gen-code="' + esc(u.id) + '">New Code</button>' +
          '<button type="button" class="btn btn-secondary btn-sm" data-toggle-rev="' + esc(u.id) + '" data-rev="' + (revoked ? "0" : "1") + '">' + (revoked ? "Restore" : "Revoke") + '</button>' +
          '<button type="button" class="btn btn-danger btn-sm" data-del-user="' + esc(u.id) + '" data-uname="' + esc(u.username) + '">Delete</button>' +
        '</div></div>';
    }).join("");
    uList.querySelectorAll("[data-copy-code]").forEach((b) => b.addEventListener("click", () => {
      navigator.clipboard?.writeText(b.getAttribute("data-copy-code")).catch(() => {});
      showToast("Code copied!");
    }));
    uList.querySelectorAll("[data-gen-code]").forEach((b) => b.addEventListener("click", async () => {
      const r = await api("/v1/admin/users/" + encodeURIComponent(b.getAttribute("data-gen-code")) + "/generate-code", { method: "POST" });
      if (r.ok) {
        setBanner($("adminBannerMsg"), "Generated one-time code: " + r.data.code, "ok");
        navigator.clipboard?.writeText(r.data.code).catch(() => {});
        loadAdminOverview();
      }
    }));
    uList.querySelectorAll("[data-toggle-rev]").forEach((b) => b.addEventListener("click", async () => {
      const act = b.getAttribute("data-rev") === "1" ? "revoke" : "restore";
      await api("/v1/admin/users/" + encodeURIComponent(b.getAttribute("data-toggle-rev")) + "/" + act, { method: "POST" });
      loadAdminOverview();
    }));
    uList.querySelectorAll("[data-del-user]").forEach((b) => b.addEventListener("click", async () => {
      if (!confirm("Delete viewer " + b.getAttribute("data-uname") + "?")) return;
      await api("/v1/admin/users/" + encodeURIComponent(b.getAttribute("data-del-user")), { method: "DELETE" });
      loadAdminOverview();
    }));
  }

  // Live Sports Add-ons List
  const sList = $("adminSportsAddonsList");
  if (!addons.length) {
    sList.innerHTML = '<div class="admin-item"><span style="font-size:13px;color:var(--muted);">No Live Sports add-ons connected yet.</span></div>';
  } else {
    sList.innerHTML = addons.map((a) =>
      '<div class="admin-item">' +
        '<div class="admin-item-head"><strong>' + esc(a.name) + ' <span style="font-weight:400;color:var(--muted);">v' + esc(a.version || "1.0") + '</span></strong><span class="badge ' + (a.enabled ? "b-performance" : "b-fix") + '">' + (a.enabled ? "Active" : "Disabled") + '</span></div>' +
        '<div style="font-size:12px;color:var(--muted);word-break:break-all;">' + esc(a.manifestUrl) + '</div>' +
        '<div class="btn-row">' +
          '<button type="button" class="btn btn-secondary btn-sm" data-sp-toggle="' + esc(a.id) + '" data-sp-en="' + (a.enabled ? "0" : "1") + '">' + (a.enabled ? "Disable" : "Enable") + '</button>' +
          '<button type="button" class="btn btn-secondary btn-sm" data-sp-ref="' + esc(a.id) + '">Refresh</button>' +
          '<button type="button" class="btn btn-danger btn-sm" data-sp-del="' + esc(a.id) + '">Remove</button>' +
        '</div></div>'
    ).join("");
    sList.querySelectorAll("[data-sp-toggle]").forEach((b) => b.addEventListener("click", async () => {
      await api("/v1/admin/sports-addons/" + encodeURIComponent(b.getAttribute("data-sp-toggle")), { method: "PATCH", body: { enabled: b.getAttribute("data-sp-en") === "1" } });
      state.sports.loaded = false;
      loadAdminOverview();
    }));
    sList.querySelectorAll("[data-sp-ref]").forEach((b) => b.addEventListener("click", async () => {
      await api("/v1/admin/sports-addons/" + encodeURIComponent(b.getAttribute("data-sp-ref")), { method: "PATCH", body: { refresh: true } });
      state.sports.loaded = false;
      showToast("Sports add-on refreshed");
      loadAdminOverview();
    }));
    sList.querySelectorAll("[data-sp-del]").forEach((b) => b.addEventListener("click", async () => {
      await api("/v1/admin/sports-addons/" + encodeURIComponent(b.getAttribute("data-sp-del")), { method: "DELETE" });
      state.sports.loaded = false;
      loadAdminOverview();
    }));
  }

  const mode = res.data.streamRoutingMode || "direct";
  $("routeDirectBtn").className = "btn btn-sm " + (mode === "direct" ? "btn-primary" : "btn-secondary");
  $("routeProxiedBtn").className = "btn btn-sm " + (mode === "proxied" ? "btn-primary" : "btn-secondary");
  $("adminTorboxInput").placeholder = res.data.hasTorboxKey ? "TorBox key saved (paste to replace)" : "Paste TorBox API key";
  $("adminTmdbInput").placeholder = res.data.hasTmdbKey ? "TMDB key saved (paste to replace)" : "Paste TMDB v3 API key / Read Token";
}

async function enterAppShell() {
  $("authView").classList.add("hidden");
  $("appShell").classList.remove("hidden");
  renderNavTabs();
  updateProfileUi();
  switchTab("home");
  await Promise.all([
    loadHome(),
    syncSimklLibrary(false).catch(() => {})
  ]);
}

/* ════════════════════════════════════════════════════════════════════════
   EVENT WIRING
   ════════════════════════════════════════════════════════════════════════ */
document.querySelectorAll("[data-set-lang]").forEach((b) => b.addEventListener("click", () => {
  applyLang(b.getAttribute("data-set-lang"));
  if (state.sessionToken) pushCloudState(true);
}));

document.querySelectorAll("[data-auth-mode]").forEach((b) => b.addEventListener("click", () => {
  state.authMode = b.getAttribute("data-auth-mode");
  updateAuthModeUi();
}));

$("inviteCodeInput").addEventListener("input", (e) => { e.target.value = formatCodeInput(e.target.value); });

$("toggleRequestCardBtn").addEventListener("click", () => {
  $("requestCodeForm").classList.toggle("hidden");
  updateAuthModeUi();
});

$("toggleAdminPassBtn").addEventListener("click", () => {
  const inp = $("adminPassInput");
  inp.type = inp.type === "password" ? "text" : "password";
  $("toggleAdminPassBtn").textContent = inp.type === "password" ? t("showPw") : t("hidePw");
});

$("redeemForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  setBanner($("redeemFeedback"), "");
  const code = $("inviteCodeInput").value.trim();
  if (!code) return;
  $("redeemSubmitBtn").disabled = true;
  try {
    const res = await api("/v1/auth/redeem", {
      method: "POST", noAuth: true,
      body: { code, mode: state.authMode === "returning" ? "returning" : "new", deviceName: "Andromeda Web App" }
    });
    if (!res.ok) { setBanner($("redeemFeedback"), res.data.error || "Invalid code.", "err"); return; }
    state.sessionToken = res.data.sessionToken;
    state.role = "viewer";
    state.user = res.data.user;
    state.profileState = res.data.profileState || {};
    const sec = res.data.simklSecrets || {};
    state.hasSimklCredentials = Boolean(sec.clientId && (sec.accessToken || sec.refreshToken));
    localStorage.setItem(SESSION_KEY, state.sessionToken);
    localStorage.setItem(ROLE_KEY, "viewer");
    ensureProfileShape();

    // Step 2 welcome & category picker (1:1 OnboardingScreen)
    $("authStep1").classList.add("hidden");
    $("welcomeStepPane").classList.remove("hidden");
    $("stepBadge1").className = "step-pill done";
    $("stepBadge2").className = "step-pill active";
    setBanner(
      $("welcomeBanner"),
      res.data.isReturningUser
        ? ("Welcome back, " + state.user.username + "! Your profile, preferences, and watch history have been restored.")
        : ("Welcome, " + state.user.username + "! Pick your favorite categories below to finish setup."),
      "ok"
    );
    renderCategoryTiles($("welcomeCatGrid"));
  } catch (err) {
    setBanner($("redeemFeedback"), err.message, "err");
  } finally {
    $("redeemSubmitBtn").disabled = false;
  }
});

$("finishWelcomeBtn").addEventListener("click", async () => {
  const ps = ensureProfileShape();
  ps.preferences.preferencesCompleted = true;
  await pushCloudState(true).catch(() => {});
  await enterAppShell();
});

$("requestCodeForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  setBanner($("reqFeedback"), "");
  $("reqSubmitBtn").disabled = true;
  try {
    const res = await api("/v1/requests/code", {
      method: "POST", noAuth: true,
      body: {
        realName: $("reqNameInput").value.trim(),
        requestType: state.authMode === "returning" ? "returning" : "new",
        note: $("reqNoteInput").value.trim(),
        deviceName: "Andromeda Web App",
        website: $("reqHoneypot").value
      }
    });
    if (!res.ok) { setBanner($("reqFeedback"), res.data.error || "Could not send request.", "err"); return; }
    setBanner($("reqFeedback"), res.data.message || "Request sent! Your Admin has been notified.", "ok");
    $("reqNameInput").value = "";
    $("reqNoteInput").value = "";
  } catch (err) {
    setBanner($("reqFeedback"), err.message, "err");
  } finally {
    $("reqSubmitBtn").disabled = false;
  }
});

$("adminLoginForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  setBanner($("adminLoginFeedback"), "");
  $("adminLoginSubmitBtn").disabled = true;
  try {
    const res = await api("/v1/admin/login", {
      method: "POST", noAuth: true,
      body: { passcode: $("adminPassInput").value.trim(), deviceName: "Andromeda Web App" }
    });
    if (!res.ok) { setBanner($("adminLoginFeedback"), res.data.error || "Invalid passcode.", "err"); return; }
    state.sessionToken = res.data.adminToken;
    state.role = "admin";
    localStorage.setItem(SESSION_KEY, state.sessionToken);
    localStorage.setItem(ROLE_KEY, "admin");
    $("adminPassInput").value = "";
    await pullCloudState();
    await enterAppShell();
  } catch (err) {
    setBanner($("adminLoginFeedback"), err.message, "err");
  } finally {
    $("adminLoginSubmitBtn").disabled = false;
  }
});

// Topbar scroll polish & static navigation
window.addEventListener("scroll", () => {
  $("topbar").classList.toggle("scrolled", window.scrollY > 36);
}, { passive: true });

document.querySelectorAll("[data-tab]").forEach((el) => {
  el.addEventListener("click", (e) => { e.preventDefault(); switchTab(el.getAttribute("data-tab")); });
});

// Hero controls
$("heroShowcase").addEventListener("mouseenter", () => { state.heroHovered = true; });
$("heroShowcase").addEventListener("mouseleave", () => { state.heroHovered = false; });
$("heroPrevBtn").addEventListener("click", () => { renderHeroSlide(state.heroIndex - 1); resetHeroAutoAdvance(); });
$("heroNextBtn").addEventListener("click", () => { renderHeroSlide(state.heroIndex + 1); resetHeroAutoAdvance(); });
$("heroPlayBtn").addEventListener("click", () => { const it = state.heroItems[state.heroIndex]; if (it) openDetail(it, true); });
$("heroMoreInfoBtn").addEventListener("click", () => { const it = state.heroItems[state.heroIndex]; if (it) openDetail(it, false); });
$("heroTrailerBtn").addEventListener("click", () => { const it = state.heroItems[state.heroIndex]; if (it?.trailerYoutubeId) openTrailerModal(it.trailerYoutubeId, it.title); });

// Discover controls
$("discoverFilterPills").querySelectorAll("[data-disc-filter]").forEach((btn) => {
  btn.addEventListener("click", () => {
    state.discover.filter = btn.getAttribute("data-disc-filter");
    state.discover.brand = null;
    $("discoverFilterPills").querySelectorAll("[data-disc-filter]").forEach((b) => b.classList.toggle("active", b === btn));
    loadDiscover(true);
  });
});
const cycleDiscoverSort = () => {
  state.discover.sortIdx = (state.discover.sortIdx + 1) % SORT_OPTIONS.length;
  loadDiscover(true);
};
$("discoverSortBtn").addEventListener("click", cycleDiscoverSort);
$("discoverBrandSortBtn").addEventListener("click", cycleDiscoverSort);
$("discoverLoadMoreBtn").addEventListener("click", () => loadDiscover(false));
$("discoverBrandBackBtn").addEventListener("click", () => {
  state.discover.brand = null;
  $("discoverBrandHeader").classList.add("hidden");
  $("discoverBrandMediaRow").classList.add("hidden");
  $("discoverMainHeader").classList.remove("hidden");
  loadDiscover(true);
});

// Category "More" Grid controls
$("moreGridBackBtn").addEventListener("click", () => switchTab(state.prevTab || "home"));
$("moreGridSortBtn").addEventListener("click", () => {
  state.moreGrid.sortIdx = (state.moreGrid.sortIdx + 1) % SORT_OPTIONS.length;
  $("moreGridSortBtn").textContent = SORT_OPTIONS[state.moreGrid.sortIdx][state.lang];
  fetchMoreGridPage(true);
});
$("moreGridLoadMoreBtn").addEventListener("click", () => fetchMoreGridPage(false));

// Sports controls
$("sportsRefreshBtn").addEventListener("click", () => loadSports(true));
$("sportsGoAdminBtn").addEventListener("click", () => {
  switchTab("settings");
  switchSettingsTab("admin");
});

// Library controls
$("librarySyncBtn").addEventListener("click", async () => {
  $("librarySyncBtn").disabled = true;
  try {
    await pullCloudState();
    const res = await syncSimklLibrary(true);
    renderLibrary();
    if (res && res.connected) {
      const count = new Set([
        ...(res.watching || []),
        ...(res.watchlist || []),
        ...(res.watched || []),
        ...(res.favorites || [])
      ].map((x) => x.type + ":" + (x.imdbId || x.id))).size;
      showToast(state.lang === "fr" ? ("Bibliothèque Simkl synchronisée (" + count + " titres)") : ("Simkl library synced (" + count + " titles)"));
    } else if (res && res.error) {
      showToast(res.error);
    } else {
      showToast(state.lang === "fr" ? "Bibliothèque cloud synchronisée" : "Cloud library synced");
    }
  } finally {
    $("librarySyncBtn").disabled = false;
  }
});
$("libStatusPills").querySelectorAll("[data-lib-status]").forEach((b) => b.addEventListener("click", () => {
  state.library.status = b.getAttribute("data-lib-status");
  $("libStatusPills").querySelectorAll("[data-lib-status]").forEach((x) => x.classList.toggle("active", x === b));
  renderLibrary();
}));
$("libTypePills").querySelectorAll("[data-lib-type]").forEach((b) => b.addEventListener("click", () => {
  state.library.type = b.getAttribute("data-lib-type");
  $("libTypePills").querySelectorAll("[data-lib-type]").forEach((x) => x.classList.toggle("active", x === b));
  renderLibrary();
}));
$("libSearchInput").addEventListener("input", (e) => { state.library.search = e.target.value; renderLibrary(); });
$("libSortBtn").addEventListener("click", () => {
  state.library.sortIdx = (state.library.sortIdx + 1) % 2;
  $("libSortBtn").textContent = state.library.sortIdx === 0 ? "Recent" : "Title A–Z";
  renderLibrary();
});

// Search controls
$("searchTypePills").querySelectorAll("[data-search-type]").forEach((b) => b.addEventListener("click", () => {
  state.search.type = b.getAttribute("data-search-type");
  $("searchTypePills").querySelectorAll("[data-search-type]").forEach((x) => x.classList.toggle("active", x === b));
  if ($("searchInput").value.trim()) $("searchForm").dispatchEvent(new Event("submit"));
  else loadPreSearch();
}));
$("searchForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const q = $("searchInput").value.trim();
  if (!q) { loadPreSearch(); return; }
  $("searchStatus").textContent = state.lang === "fr" ? "Recherche…" : "Searching…";
  const res = await api("/v1/catalog/browse?catalog=search&q=" + encodeURIComponent(q) + "&lang=" + state.lang);
  const items = res.ok ? (res.data.items || []) : [];
  renderSearchResults(items, items.length ? (items.length + ' results for "' + q + '"') : ('No results for "' + q + '"'));
});

// Detail & Trailer controls
$("detailBackBtn").addEventListener("click", closeDetailOverlay);
$("detailPlayPrimaryBtn").addEventListener("click", () => findAndShowStreams(true));
$("detailServersBtn").addEventListener("click", () => findAndShowStreams(false));
$("detailClosePlayerBtn").addEventListener("click", () => { stopActivePlayer(); $("detailPlayerPanel").classList.add("hidden"); });
$("detailTrailerBtn").addEventListener("click", () => {
  const yt = state.detail.meta?.trailerYoutubeId || state.detail.item?.trailerYoutubeId;
  if (yt) openTrailerModal(yt, state.detail.item?.title);
});
$("detailWatchedBtn").addEventListener("click", () => {
  const item = state.detail.item;
  if (!item) return;
  const nowWatched = !isItemWatched(item);
  saveProgressSnapshot(nowWatched ? 100 : 0, 100, nowWatched);
  showToast(nowWatched ? "Marked as watched" : "Marked as unwatched");
  if (state.activeTab === "home") renderHomeShelves();
});
$("trailerCloseBtn").addEventListener("click", closeTrailerModal);
$("trailerModal").addEventListener("click", (e) => { if (e.target === $("trailerModal")) closeTrailerModal(); });
document.addEventListener("keydown", (e) => {
  if (e.key === "Escape") {
    if (!$("trailerModal").classList.contains("hidden")) closeTrailerModal();
    else if (!$("detailOverlay").classList.contains("hidden")) closeDetailOverlay();
  }
});

// Settings tabs & actions
function switchSettingsTab(tab) {
  state.activeSettingsTab = tab;
  document.querySelectorAll("[data-settings-tab]").forEach((b) => b.classList.toggle("active", b.getAttribute("data-settings-tab") === tab));
  ["general", "homepage", "connections", "player", "admin"].forEach((id) => {
    $("settings-" + id).classList.toggle("hidden", id !== tab);
  });
  if (tab === "admin" && state.role === "admin") loadAdminOverview();
}
document.querySelectorAll("[data-settings-tab]").forEach((b) => b.addEventListener("click", () => switchSettingsTab(b.getAttribute("data-settings-tab"))));

$("saveProfileBtn").addEventListener("click", async () => {
  if (state.role === "admin" && $("profileNameInput").value.trim()) {
    state.user.username = $("profileNameInput").value.trim();
  }
  const r = await pushCloudState(false);
  updateProfileUi();
  setBanner($("profileSaveMsg"), r.ok ? "Profile synced to Andromeda Cloud." : (r.data.error || "Sync failed."), r.ok ? "ok" : "err");
});
$("pullCloudBtn").addEventListener("click", async () => { await pullCloudState(); await syncSimklLibrary(true); showToast("Synced from cloud"); });
$("connSyncNowBtn").addEventListener("click", async () => { await pullCloudState(); await syncSimklLibrary(true); showToast("Synced from cloud"); });
$("signOutBtn").addEventListener("click", () => clearSession());
$("checkUpdatesBtn").addEventListener("click", async () => { await loadLatestRelease(); showToast("Checked for updates"); });
$("resetHomeOrderBtn").addEventListener("click", async () => {
  const ps = ensureProfileShape();
  ps.preferences.homeRowOrder = [...DEFAULT_HOME_ROW_ORDER];
  renderHomeOrderEditor();
  renderHomeShelves();
  await pushCloudState(false);
});
$("qualityPills").querySelectorAll("[data-qual]").forEach((b) => b.addEventListener("click", () => {
  const ps = ensureProfileShape();
  ps.playerSettings.preferredQuality = b.getAttribute("data-qual");
  updateProfileUi();
}));
$("savePlaybackBtn").addEventListener("click", async () => {
  const ps = ensureProfileShape();
  ps.playerSettings.preferredSubLang = $("prefSubLangSelect").value;
  ps.playerSettings.autoPlayNext = $("prefAutoNextToggle").checked;
  const r = await pushCloudState(false);
  setBanner($("playbackSaveMsg"), r.ok ? "Playback preferences saved & synced." : (r.data.error || "Save failed."), r.ok ? "ok" : "err");
});

// Admin console forms
$("adminRefreshBtn").addEventListener("click", () => loadAdminOverview());
$("adminTestPushBtn").addEventListener("click", async () => {
  const r = await api("/v1/admin/notifications/test", { method: "POST" });
  setBanner($("adminBannerMsg"), r.ok ? "Test alert sent to your phone!" : (r.data.error || "Could not send push."), r.ok ? "ok" : "err");
});
$("adminCreateUserForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const username = $("adminNewUserInput").value.trim();
  if (!username) return;
  const r = await api("/v1/admin/users", { method: "POST", body: { username } });
  if (r.ok) {
    $("adminNewUserInput").value = "";
    setBanner($("adminBannerMsg"), "Created " + username + " · Code: " + r.data.code, "ok");
    navigator.clipboard?.writeText(r.data.code).catch(() => {});
    loadAdminOverview();
  } else setBanner($("adminBannerMsg"), r.data.error || "Could not create viewer.", "err");
});
$("adminSportsAddonForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const manifestUrl = $("adminSportsUrlInput").value.trim();
  if (!manifestUrl) return;
  $("adminSportsAddBtn").disabled = true;
  try {
    const r = await api("/v1/admin/sports-addons", { method: "POST", body: { manifestUrl } });
    if (r.ok) {
      $("adminSportsUrlInput").value = "";
      state.sports.loaded = false;
      setBanner($("adminBannerMsg"), "Added Live Sports add-on: " + (r.data.manifest?.name || "Connected"), "ok");
      loadAdminOverview();
    } else setBanner($("adminBannerMsg"), r.data.error || "Invalid Stremio add-on manifest.", "err");
  } finally { $("adminSportsAddBtn").disabled = false; }
});
$("adminTorboxForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const apiKey = $("adminTorboxInput").value.trim();
  if (!apiKey) return;
  const r = await api("/v1/admin/torbox-key", { method: "POST", body: { apiKey } });
  if (r.ok) { $("adminTorboxInput").value = ""; setBanner($("adminBannerMsg"), "TorBox key saved to Cloud Vault.", "ok"); loadAdminOverview(); }
  else setBanner($("adminBannerMsg"), r.data.error || "Failed.", "err");
});
$("adminTmdbForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const apiKey = $("adminTmdbInput").value.trim();
  if (!apiKey) return;
  const r = await api("/v1/admin/tmdb-key", { method: "POST", body: { apiKey } });
  if (r.ok) { $("adminTmdbInput").value = ""; setBanner($("adminBannerMsg"), "TMDB key saved to Cloud Vault.", "ok"); loadAdminOverview(); }
  else setBanner($("adminBannerMsg"), r.data.error || "Failed.", "err");
});
$("routeDirectBtn").addEventListener("click", async () => {
  await api("/v1/admin/stream-routing", { method: "PUT", body: { mode: "direct" } });
  loadAdminOverview();
});
$("routeProxiedBtn").addEventListener("click", async () => {
  await api("/v1/admin/stream-routing", { method: "PUT", body: { mode: "proxied" } });
  loadAdminOverview();
});
$("adminSyncImdbBtn").addEventListener("click", async () => {
  setBanner($("adminBannerMsg"), "Running incremental IMDb ratings sync…", "info");
  const r = await api("/v1/admin/imdb-ratings/sync", { method: "POST" });
  setBanner($("adminBannerMsg"), r.ok ? ("Synced " + (r.data.written ?? 0) + " updated IMDb ratings.") : (r.data.error || "Sync failed."), r.ok ? "ok" : "err");
});

// Boot & Service Worker registration
if ("serviceWorker" in navigator) {
  window.addEventListener("load", () => {
    navigator.serviceWorker.register("/sw.js", { scope: "/" }).then((reg) => {
      reg.update().catch(() => {});
    }).catch(() => {});
  });
}

(async function boot() {
  applyLang(state.lang);
  if (state.sessionToken) {
    try {
      await pullCloudState();
      await enterAppShell();
      return;
    } catch {
      clearSession();
    }
  }
  $("authView").classList.remove("hidden");
})();
</script>
</body>
</html>`;
}
