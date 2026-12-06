/**
 * Andromeda Hosted Web App & Full PWA (iOS "Add to Home Screen", iPadOS, and Mac Safari "Add to Dock").
 * Full feature parity with Andromeda Mac & Android TV:
 * - Invite-only Onboarding & Sign-In Gate (New Viewer | Returning Viewer | Admin + Request Code from Admin)
 * - Home Hero Carousel, Currently Watching, Movies, TV Shows, Library, Search, Detail Modal & Stream Player
 * - Settings (General, Profile, Playback, Install App, and Admin-only Management Console)
 * - Live `/releases/latest.json` categorized EN/FR updates & network-first Service Worker
 */

export const PWA_CACHE_VERSION = "andromeda-pwa-v1.0.0-r2";

export function renderWebManifestJson(): string {
  return JSON.stringify(
    {
      id: "/",
      name: "Andromeda",
      short_name: "Andromeda",
      description: "Andromeda Personal Cinema — Movies, TV Shows, Library & Releases.",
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
    --bg: #06070b;
    --surface: #0e1017;
    --surface-2: #141824;
    --surface-3: #1b2030;
    --border: rgba(255, 255, 255, 0.10);
    --border-strong: rgba(255, 255, 255, 0.20);
    --text: #f5f7fc;
    --muted: #98a2b8;
    --accent: #ffffff;
    --emerald: #6ee7b7;
    --amber: #fde68a;
    --rose: #fda4af;
    --sky: #7dd3fc;
    --violet: #d8b4fe;
    --safe-top: env(safe-area-inset-top, 0px);
    --safe-bottom: env(safe-area-inset-bottom, 0px);
    --safe-left: env(safe-area-inset-left, 0px);
    --safe-right: env(safe-area-inset-right, 0px);
  }
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  html, body {
    margin: 0; padding: 0; min-height: 100%;
    background: var(--bg); color: var(--text);
    font-family: -apple-system, BlinkMacSystemFont, "SF Pro Display", "Inter", "Segoe UI", Roboto, sans-serif;
    -webkit-font-smoothing: antialiased;
    overscroll-behavior-y: none; touch-action: manipulation;
  }
  button:focus, a:focus, input:focus, select:focus, textarea:focus, [tabindex]:focus { outline: none; }
  button:focus-visible, a:focus-visible, input:focus-visible, select:focus-visible, textarea:focus-visible {
    outline: 2px solid #ffffff; outline-offset: 2px;
  }
  .hidden { display: none !important; }
  .ambient {
    position: fixed; inset: 0; z-index: -1; pointer-events: none;
    background:
      radial-gradient(ellipse 80% 45% at 50% -12%, rgba(210, 218, 232, 0.09), transparent 68%),
      radial-gradient(ellipse 65% 40% at 50% 108%, rgba(160, 174, 198, 0.05), transparent 70%),
      var(--bg);
  }

  /* ── Exclusive Onboarding / Sign-In Gate (1:1 parity with Mac & Android TV) ── */
  .auth-shell {
    min-height: 100vh;
    display: flex; flex-direction: column; align-items: center; justify-content: center;
    padding: calc(var(--safe-top) + 24px) calc(var(--safe-right) + 16px) calc(var(--safe-bottom) + 28px) calc(var(--safe-left) + 16px);
  }
  .auth-top-lang {
    width: 100%; max-width: 520px;
    display: flex; justify-content: flex-end; margin-bottom: 12px;
  }
  .lang-pill {
    display: inline-flex; padding: 3px; border-radius: 999px;
    background: var(--surface); border: 1px solid var(--border);
  }
  .lang-pill button {
    border: 0; background: transparent; color: var(--muted);
    font-size: 12px; font-weight: 700; letter-spacing: 0.05em;
    padding: 6px 11px; border-radius: 999px; cursor: pointer;
  }
  .lang-pill button.active { background: #fff; color: #06070b; }

  .auth-card {
    width: 100%; max-width: 520px;
    background: rgba(14, 16, 23, 0.92);
    border: 1px solid rgba(255, 255, 255, 0.12);
    border-radius: 26px;
    padding: 28px 24px 24px;
    box-shadow: 0 28px 80px rgba(0, 0, 0, 0.65);
    display: flex; flex-direction: column; gap: 18px;
  }
  .auth-brand {
    display: flex; flex-direction: column; align-items: center; text-align: center; gap: 10px;
  }
  .auth-brand img {
    width: 60px; height: 60px; border-radius: 16px;
    border: 1px solid rgba(255,255,255,0.16);
  }
  .auth-brand h1 {
    margin: 0; font-size: 24px; font-weight: 800; letter-spacing: 0.16em; text-transform: uppercase;
  }
  .auth-brand p { margin: 0; font-size: 13.5px; color: var(--muted); max-width: 390px; line-height: 1.5; }

  .seg-tabs {
    display: grid; grid-template-columns: repeat(3, 1fr); gap: 5px;
    background: #090b10; border: 1px solid var(--border); border-radius: 14px; padding: 4px;
  }
  .seg-tab {
    border: 0; background: transparent; color: var(--muted);
    min-height: 40px; border-radius: 10px; padding: 6px 8px;
    font-size: 13px; font-weight: 700; cursor: pointer;
    transition: background 140ms ease, color 140ms ease;
  }
  .seg-tab.active { background: #f5f7fc; color: #06070b; }

  .notice-box {
    background: rgba(255,255,255,0.035); border: 1px solid rgba(255,255,255,0.08);
    border-radius: 14px; padding: 12px 14px; font-size: 13px; color: #cfd6e6; line-height: 1.45;
  }
  .field-group { display: flex; flex-direction: column; gap: 6px; }
  .field-label { font-size: 12.5px; font-weight: 600; color: #cfd6e6; }
  .input, .select {
    width: 100%; min-height: 46px; border-radius: 13px;
    border: 1px solid rgba(255,255,255,0.15); background: #080a0f;
    color: #fff; padding: 0 14px; font-size: 15px;
  }
  .input-code {
    text-align: center; font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
    font-size: 18px; font-weight: 700; letter-spacing: 0.14em; text-transform: uppercase;
  }
  .pw-wrap { position: relative; display: flex; align-items: center; }
  .pw-wrap .input { padding-right: 68px; }
  .pw-toggle {
    position: absolute; right: 8px; border: 0; background: rgba(255,255,255,0.08);
    color: #dbe1f0; border-radius: 8px; padding: 6px 10px; font-size: 12px; font-weight: 600; cursor: pointer;
  }

  .btn {
    border: 1px solid transparent; border-radius: 13px; min-height: 46px; padding: 0 18px;
    font-size: 14px; font-weight: 700; cursor: pointer; text-decoration: none;
    display: inline-flex; align-items: center; justify-content: center; gap: 8px;
    transition: opacity 140ms ease, background 140ms ease, transform 120ms ease;
  }
  .btn:active { transform: translateY(1px); }
  .btn:disabled { opacity: 0.55; cursor: not-allowed; }
  .btn-full { width: 100%; }
  .btn-sm { min-height: 36px; padding: 0 12px; font-size: 12.5px; border-radius: 10px; }
  .btn-primary { background: #ffffff; color: #06070b; }
  .btn-secondary { background: rgba(255,255,255,0.08); color: #fff; border-color: rgba(255,255,255,0.13); }
  .btn-emerald { background: rgba(16,185,129,0.18); color: var(--emerald); border-color: rgba(52,211,153,0.4); }
  .btn-danger { background: rgba(244,63,94,0.16); color: var(--rose); border-color: rgba(251,113,133,0.38); }

  .divider-row {
    display: flex; align-items: center; gap: 10px; color: var(--muted); font-size: 12px;
  }
  .divider-row::before, .divider-row::after {
    content: ""; flex: 1; height: 1px; background: rgba(255,255,255,0.08);
  }
  .request-card {
    background: var(--surface-2); border: 1px solid rgba(255,255,255,0.1);
    border-radius: 16px; padding: 15px; display: flex; flex-direction: column; gap: 11px;
  }
  .request-card h3 { margin: 0; font-size: 14.5px; }
  .request-card p { margin: 0; font-size: 12.5px; color: var(--muted); line-height: 1.45; }
  .hp-field { position: absolute; left: -9999px; width: 1px; height: 1px; opacity: 0; pointer-events: none; }

  .status-banner {
    border-radius: 12px; padding: 11px 13px; font-size: 13px; line-height: 1.45;
  }
  .status-ok { background: rgba(16,185,129,0.14); border: 1px solid rgba(52,211,153,0.36); color: var(--emerald); }
  .status-err { background: rgba(244,63,94,0.14); border: 1px solid rgba(251,113,133,0.36); color: var(--rose); }
  .status-info { background: rgba(14,165,233,0.14); border: 1px solid rgba(56,189,248,0.36); color: var(--sky); }

  .auth-footer-links {
    display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 10px;
    padding-top: 8px; border-top: 1px solid rgba(255,255,255,0.07); font-size: 12.5px; color: var(--muted);
  }
  .auth-footer-links a { color: #dbe1f0; text-decoration: none; font-weight: 600; }
  .auth-footer-links a:hover { color: #fff; text-decoration: underline; }

  /* ── Authenticated Main App Shell ── */
  .topbar {
    position: sticky; top: 0; z-index: 40;
    background: rgba(6, 7, 11, 0.86);
    backdrop-filter: blur(20px); -webkit-backdrop-filter: blur(20px);
    border-bottom: 1px solid var(--border);
    padding: calc(var(--safe-top) + 10px) calc(var(--safe-right) + 16px) 10px calc(var(--safe-left) + 16px);
  }
  .topbar-inner {
    max-width: 1240px; margin: 0 auto;
    display: flex; align-items: center; justify-content: space-between; gap: 12px;
  }
  .brand {
    display: inline-flex; align-items: center; gap: 10px; text-decoration: none; color: var(--text); cursor: pointer;
  }
  .brand img { width: 32px; height: 32px; border-radius: 8px; border: 1px solid rgba(255,255,255,0.14); }
  .brand-name { font-size: 16px; font-weight: 800; letter-spacing: 0.1em; text-transform: uppercase; }

  .nav-pills {
    display: flex; align-items: center; gap: 4px;
    background: rgba(255, 255, 255, 0.045); border: 1px solid rgba(255, 255, 255, 0.09);
    border-radius: 999px; padding: 4px;
  }
  .nav-pill {
    border: 0; background: transparent; color: var(--muted);
    font-size: 13px; font-weight: 650; padding: 8px 13px; min-height: 36px;
    border-radius: 999px; cursor: pointer; transition: background 140ms ease, color 140ms ease;
  }
  .nav-pill.active { background: #fff; color: #06070b; }

  .top-right { display: flex; align-items: center; gap: 8px; }
  .profile-chip {
    display: inline-flex; align-items: center; gap: 8px;
    border: 1px solid var(--border); background: var(--surface);
    color: var(--text); border-radius: 999px; padding: 4px 12px 4px 5px;
    min-height: 36px; cursor: pointer; font-size: 13px; font-weight: 650;
  }
  .avatar-dot {
    width: 26px; height: 26px; border-radius: 999px;
    display: grid; place-items: center; font-size: 12px; font-weight: 800; color: #06070b;
    background: #8ab4f8; flex-shrink: 0;
  }
  .role-tag {
    font-size: 10px; font-weight: 800; text-transform: uppercase; letter-spacing: 0.05em;
    padding: 2px 6px; border-radius: 999px;
    background: rgba(139,92,246,0.22); color: var(--violet); border: 1px solid rgba(167,139,250,0.4);
  }

  main.app-main {
    max-width: 1240px; margin: 0 auto;
    padding: 20px calc(var(--safe-right) + 16px) calc(var(--safe-bottom) + 92px) calc(var(--safe-left) + 16px);
    display: flex; flex-direction: column; gap: 26px;
  }

  /* Hero Carousel */
  .hero {
    position: relative; border-radius: 24px; overflow: hidden;
    border: 1px solid var(--border); background: #0d1018;
    min-height: 320px; display: flex; align-items: flex-end; padding: 28px;
  }
  .hero-backdrop {
    position: absolute; inset: 0; background-size: cover; background-position: center 22%;
    opacity: 0.48; transition: opacity 260ms ease; pointer-events: none;
  }
  .hero-scrim {
    position: absolute; inset: 0; pointer-events: none;
    background: linear-gradient(90deg, rgba(6,7,11,0.92) 0%, rgba(6,7,11,0.55) 56%, rgba(6,7,11,0.2) 100%),
                linear-gradient(180deg, rgba(6,7,11,0.12) 0%, rgba(6,7,11,0.94) 90%);
  }
  .hero-content { position: relative; z-index: 2; max-width: 620px; display: flex; flex-direction: column; gap: 10px; }
  .hero-meta-row { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; font-size: 12.5px; color: #cfd6e6; font-weight: 600; }
  .hero h1 { margin: 0; font-size: clamp(24px, 3.8vw, 38px); line-height: 1.08; letter-spacing: -0.02em; }
  .hero p {
    margin: 0; font-size: 14px; line-height: 1.5; color: #cfd6e6;
    display: -webkit-box; -webkit-line-clamp: 3; -webkit-box-orient: vertical; overflow: hidden;
  }
  .hero-nav {
    position: absolute; right: 20px; bottom: 20px; z-index: 3; display: flex; align-items: center; gap: 8px;
  }
  .circle-btn {
    width: 36px; height: 36px; border-radius: 999px; border: 1px solid rgba(255,255,255,0.18);
    background: rgba(6,7,11,0.68); color: #fff; font-size: 16px; cursor: pointer; display: grid; place-items: center;
  }
  .hero-dots { display: flex; gap: 5px; }
  .hero-dot { width: 7px; height: 7px; border-radius: 999px; background: rgba(255,255,255,0.28); border: 0; padding: 0; cursor: pointer; }
  .hero-dot.active { width: 20px; background: #fff; }

  .btn-row { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; }

  /* Shelves & Poster Grids */
  .section-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 12px; flex-wrap: wrap; }
  .section-head h2 { margin: 0; font-size: 18px; font-weight: 700; letter-spacing: -0.015em; }
  .shelf {
    display: flex; gap: 13px; overflow-x: auto; padding-bottom: 8px;
    -webkit-overflow-scrolling: touch; scroll-snap-type: x proximity; scrollbar-width: none;
  }
  .shelf::-webkit-scrollbar { display: none; }
  .poster-grid {
    display: grid; grid-template-columns: repeat(auto-fill, minmax(146px, 1fr)); gap: 14px;
  }
  .poster-card {
    position: relative; flex: 0 0 144px; scroll-snap-align: start;
    background: var(--surface); border: 1px solid var(--border); border-radius: 14px;
    overflow: hidden; cursor: pointer; text-align: left; padding: 0; color: var(--text);
    display: flex; flex-direction: column;
  }
  .poster-grid .poster-card { flex: none; width: 100%; }
  .poster-img-wrap { position: relative; width: 100%; aspect-ratio: 2 / 3; background: #141824; overflow: hidden; }
  .poster-img-wrap img { width: 100%; height: 100%; object-fit: cover; display: block; }
  .watched-pill {
    position: absolute; top: 8px; right: 8px; z-index: 2;
    font-size: 10px; font-weight: 800; letter-spacing: 0.04em;
    padding: 3px 7px; border-radius: 999px;
    background: rgba(6, 78, 59, 0.88); border: 1px solid rgba(110, 231, 183, 0.55); color: var(--emerald);
  }
  .cw-remove {
    position: absolute; top: 7px; left: 7px; z-index: 3;
    width: 26px; height: 26px; border-radius: 999px; border: 1px solid rgba(255,255,255,0.22);
    background: rgba(6,7,11,0.78); color: #fff; font-size: 12px; cursor: pointer; display: grid; place-items: center;
  }
  .progress-track { position: absolute; left: 0; right: 0; bottom: 0; height: 4px; background: rgba(255,255,255,0.18); }
  .progress-fill { height: 100%; background: #ffffff; }
  .poster-meta { padding: 9px 10px 10px; }
  .poster-title { font-size: 13px; font-weight: 700; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  .poster-sub { font-size: 11.5px; color: var(--muted); margin-top: 2px; }

  .filter-pills { display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 16px; }
  .filter-pill {
    border: 1px solid var(--border); background: var(--surface); color: var(--muted);
    border-radius: 999px; padding: 7px 14px; font-size: 12.5px; font-weight: 650; cursor: pointer;
  }
  .filter-pill.active { background: #fff; color: #06070b; border-color: #fff; }

  /* Cards & Settings Layout */
  .card {
    background: var(--surface); border: 1px solid var(--border); border-radius: 20px; padding: 20px;
    display: flex; flex-direction: column; gap: 14px;
  }
  .card h3 { margin: 0; font-size: 17px; font-weight: 700; }
  .card p.muted { margin: 0; font-size: 13.5px; color: var(--muted); line-height: 1.5; }
  .eyebrow { font-size: 11px; font-weight: 800; letter-spacing: 0.1em; text-transform: uppercase; color: var(--muted); }

  .settings-layout { display: grid; grid-template-columns: 220px minmax(0, 1fr); gap: 18px; align-items: start; }
  .settings-nav {
    background: var(--surface); border: 1px solid var(--border); border-radius: 18px; padding: 8px;
    display: flex; flex-direction: column; gap: 4px;
  }
  .settings-nav-btn {
    border: 0; background: transparent; color: var(--muted); text-align: left;
    padding: 11px 14px; border-radius: 12px; font-size: 13.5px; font-weight: 650; cursor: pointer;
    display: flex; align-items: center; justify-content: space-between;
  }
  .settings-nav-btn.active { background: #fff; color: #06070b; }
  .count-pill {
    font-size: 11px; font-weight: 800; padding: 2px 7px; border-radius: 999px;
    background: rgba(244,63,94,0.22); color: var(--rose);
  }
  .settings-panel { display: flex; flex-direction: column; gap: 16px; }

  .swatch-row { display: flex; gap: 10px; flex-wrap: wrap; }
  .swatch {
    width: 34px; height: 34px; border-radius: 999px; border: 2px solid transparent; cursor: pointer;
  }
  .swatch.active { border-color: #fff; transform: scale(1.08); }

  .toggle-row {
    display: flex; align-items: center; justify-content: space-between; gap: 14px;
    padding: 12px 14px; border-radius: 14px; background: var(--surface-2); border: 1px solid rgba(255,255,255,0.06);
  }
  .toggle-row strong { display: block; font-size: 14px; }
  .toggle-row span { font-size: 12.5px; color: var(--muted); }

  /* Admin Lists */
  .admin-item {
    background: var(--surface-2); border: 1px solid rgba(255,255,255,0.08);
    border-radius: 16px; padding: 14px; display: flex; flex-direction: column; gap: 10px;
  }
  .admin-item-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
  .code-pill {
    display: inline-flex; align-items: center; gap: 8px;
    font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 14px; font-weight: 800;
    padding: 6px 11px; border-radius: 10px; background: #080a0f; border: 1px solid rgba(255,255,255,0.16); color: var(--emerald);
  }
  .badge {
    display: inline-flex; align-items: center; justify-content: center;
    border-radius: 999px; padding: 3px 9px; font-size: 11px; font-weight: 800;
  }
  .b-feature { background: rgba(139,92,246,0.18); border: 1px solid rgba(167,139,250,0.45); color: var(--violet); }
  .b-option { background: rgba(14,165,233,0.18); border: 1px solid rgba(56,189,248,0.45); color: var(--sky); }
  .b-performance { background: rgba(16,185,129,0.18); border: 1px solid rgba(52,211,153,0.45); color: var(--emerald); }
  .b-ui { background: rgba(245,158,11,0.18); border: 1px solid rgba(251,191,36,0.45); color: var(--amber); }
  .b-fix { background: rgba(244,63,94,0.18); border: 1px solid rgba(251,113,133,0.45); color: var(--rose); }
  .changelog-list { display: flex; flex-direction: column; gap: 8px; }
  .change-row {
    display: flex; align-items: flex-start; gap: 10px; padding: 10px 12px;
    border-radius: 12px; background: rgba(255,255,255,0.03); border: 1px solid rgba(255,255,255,0.06); font-size: 13px;
  }
  .change-row .badge { min-width: 98px; flex-shrink: 0; }

  /* Detail & Player Modal */
  .modal-overlay {
    position: fixed; inset: 0; z-index: 80; background: rgba(4,5,9,0.88);
    display: flex; align-items: center; justify-content: center;
    padding: calc(var(--safe-top) + 12px) calc(var(--safe-right) + 12px) calc(var(--safe-bottom) + 12px) calc(var(--safe-left) + 12px);
  }
  .modal-card {
    width: 100%; max-width: 760px; max-height: 100%; overflow-y: auto; -webkit-overflow-scrolling: touch;
    background: #0d1018; border: 1px solid rgba(255,255,255,0.14); border-radius: 22px;
  }
  .modal-hero { position: relative; height: 230px; background: #141824 center/cover no-repeat; }
  .modal-hero::after { content: ""; position: absolute; inset: 0; background: linear-gradient(180deg, rgba(13,16,24,0.12) 0%, #0d1018 100%); }
  .modal-close {
    position: absolute; top: 12px; right: 12px; z-index: 4; width: 38px; height: 38px;
    border-radius: 999px; border: 1px solid rgba(255,255,255,0.2); background: rgba(6,7,11,0.78);
    color: #fff; font-size: 18px; cursor: pointer;
  }
  .modal-body { padding: 16px 20px calc(var(--safe-bottom) + 22px); display: flex; flex-direction: column; gap: 14px; }
  .stream-list { display: flex; flex-direction: column; gap: 8px; }
  .stream-btn {
    border: 1px solid var(--border); background: var(--surface-2); color: #fff;
    border-radius: 12px; padding: 11px 14px; text-align: left; cursor: pointer;
    display: flex; align-items: center; justify-content: space-between; gap: 10px; font-size: 13px; font-weight: 600;
  }
  .stream-btn.active { border-color: #fff; background: rgba(255,255,255,0.12); }
  .player-wrap { border-radius: 14px; overflow: hidden; background: #000; }
  .player-wrap video { width: 100%; max-height: 54vh; display: block; background: #000; }

  /* Bottom Touch Bar (iPhone / iPad) */
  .bottom-nav {
    display: none; position: fixed; left: 0; right: 0; bottom: 0; z-index: 50;
    background: rgba(9, 10, 16, 0.94); backdrop-filter: blur(20px); -webkit-backdrop-filter: blur(20px);
    border-top: 1px solid var(--border);
    padding: 8px calc(var(--safe-right) + 8px) calc(var(--safe-bottom) + 8px) calc(var(--safe-left) + 8px);
    justify-content: space-around; gap: 4px;
  }
  .bottom-tab {
    flex: 1; border: 0; background: transparent; color: var(--muted);
    min-height: 44px; border-radius: 12px; font-size: 11.5px; font-weight: 700; cursor: pointer;
  }
  .bottom-tab.active { background: rgba(255,255,255,0.12); color: #fff; }

  @media (hover: hover) and (pointer: fine) {
    .poster-card { transition: transform 150ms ease, border-color 150ms ease; }
    .poster-card:hover { transform: translateY(-3px); border-color: rgba(255,255,255,0.28); }
    .btn:hover:not(:disabled) { opacity: 0.92; }
  }
  @media (max-width: 820px) {
    .nav-pills { display: none; }
    .bottom-nav { display: flex; }
    .settings-layout { grid-template-columns: 1fr; }
    .settings-nav { flex-direction: row; overflow-x: auto; }
    .settings-nav-btn { white-space: nowrap; }
    .hero { min-height: 250px; padding: 20px; }
    .poster-card { flex-basis: 128px; }
  }
</style>
</head>
<body>
<div class="ambient" aria-hidden="true"></div>

<!-- ═══════════════════════════════════════════════════════════════════════════
     SCREEN 1: EXCLUSIVE ONBOARDING & SIGN-IN GATE (New Viewer | Returning | Admin)
     ═══════════════════════════════════════════════════════════════════════════ -->
<div id="authView" class="auth-shell">
  <div class="auth-top-lang">
    <div class="lang-pill" role="group" aria-label="Language">
      <button type="button" data-set-lang="en" class="active">EN</button>
      <button type="button" data-set-lang="fr">FR</button>
    </div>
  </div>

  <div class="auth-card">
    <div class="auth-brand">
      <img src="/icons/icon-192.png" alt="Andromeda">
      <h1>Andromeda</h1>
      <p id="authSubtitle" data-i18n="authSubtitle">Private personal cinema. Sign in with your one-time invite code, request access from your Admin, or sign in as Admin.</p>
    </div>

    <!-- 3 Mode Selector: New Viewer | Returning Viewer | Admin -->
    <div class="seg-tabs" role="tablist" aria-label="Sign-in mode">
      <button type="button" class="seg-tab active" role="tab" data-auth-mode="new" data-i18n="modeNew">New Viewer</button>
      <button type="button" class="seg-tab" role="tab" data-auth-mode="returning" data-i18n="modeReturning">Returning Viewer</button>
      <button type="button" class="seg-tab" role="tab" data-auth-mode="admin" data-i18n="modeAdmin">Admin</button>
    </div>

    <!-- Viewer Pane (New Viewer & Returning Viewer) -->
    <div id="viewerAuthPane" style="display:flex;flex-direction:column;gap:14px;">
      <div id="viewerModeNotice" class="notice-box"></div>

      <form id="redeemForm" style="display:flex;flex-direction:column;gap:12px;">
        <div class="field-group">
          <label class="field-label" for="inviteCodeInput" data-i18n="inviteCodeLabel">One-Time Access Code</label>
          <input id="inviteCodeInput" class="input input-code" type="text" placeholder="ANDR-XXXX-XXXX" maxlength="14" autocomplete="off" autocapitalize="characters" spellcheck="false" required>
        </div>
        <button id="redeemSubmitBtn" class="btn btn-primary btn-full" type="submit" data-i18n="redeemNewBtn">Sign In with Invite Code</button>
      </form>
      <div id="redeemFeedback" class="status-banner hidden"></div>

      <div class="divider-row"><span data-i18n="needCodeDivider">Need a code?</span></div>

      <button id="toggleRequestCardBtn" class="btn btn-secondary btn-full" type="button" data-i18n="requestCodeToggle">Request Code from Admin</button>

      <!-- Inline Request Code from Admin Form (triggers Admin phone push notification!) -->
      <form id="requestCodeForm" class="request-card hidden">
        <h3 id="requestCardTitle" data-i18n="requestCardTitleNew">Request an Invite Code</h3>
        <p data-i18n="requestCardDesc">Your Admin will receive an instant notification and send you a one-time access code.</p>
        <input class="hp-field" id="reqHoneypot" name="website" tabindex="-1" autocomplete="off">
        <div class="field-group">
          <label class="field-label" for="reqNameInput" data-i18n="reqNameLabel">Your Real Name</label>
          <input id="reqNameInput" class="input" type="text" maxlength="32" placeholder="e.g. Alex" required>
        </div>
        <div class="field-group">
          <label class="field-label" for="reqNoteInput" data-i18n="reqNoteLabel">Short Note (optional)</label>
          <input id="reqNoteInput" class="input" type="text" maxlength="120" placeholder="e.g. iPhone Safari">
        </div>
        <button id="reqSubmitBtn" class="btn btn-emerald btn-full" type="submit" data-i18n="reqSendBtn">Send Request to Admin</button>
        <div id="reqFeedback" class="status-banner hidden"></div>
      </form>
    </div>

    <!-- Admin Pane -->
    <div id="adminAuthPane" class="hidden" style="display:flex;flex-direction:column;gap:14px;">
      <div class="notice-box" data-i18n="adminNotice">
        Sign in with your Andromeda Admin passcode to access your synced profile, Streaming Vault, Pending Code Requests, and Managed Accounts.
      </div>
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

    <!-- Welcome / Returning Restore Confirmation Step -->
    <div id="welcomeStepPane" class="hidden" style="display:flex;flex-direction:column;gap:14px;">
      <div id="welcomeBanner" class="status-banner status-ok"></div>
      <div class="toggle-row">
        <div><strong data-i18n="catAnime">Include Anime</strong><span data-i18n="catAnimeDesc">Show Anime titles in browse &amp; filters</span></div>
        <input id="welcomeAnimeCheck" type="checkbox" style="width:20px;height:20px;">
      </div>
      <div class="toggle-row">
        <div><strong data-i18n="catDocs">Include Documentaries</strong><span data-i18n="catDocsDesc">Show Documentaries in browse &amp; filters</span></div>
        <input id="welcomeDocsCheck" type="checkbox" style="width:20px;height:20px;">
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
     SCREEN 2: FULL AUTHENTICATED ANDROMEDA APP SHELL
     ═══════════════════════════════════════════════════════════════════════════ -->
<div id="appShell" class="hidden">
  <header class="topbar">
    <div class="topbar-inner">
      <a class="brand" href="#home" data-tab="home">
        <img src="/icons/icon-192.png" alt="Andromeda">
        <span class="brand-name">Andromeda</span>
      </a>
      <nav class="nav-pills" aria-label="Main navigation">
        <button class="nav-pill active" type="button" data-tab="home" data-i18n="navHome">Home</button>
        <button class="nav-pill" type="button" data-tab="movies" data-i18n="navMovies">Movies</button>
        <button class="nav-pill" type="button" data-tab="shows" data-i18n="navShows">TV Shows</button>
        <button class="nav-pill" type="button" data-tab="library" data-i18n="navLibrary">Library</button>
        <button class="nav-pill" type="button" data-tab="search" data-i18n="navSearch">Search</button>
        <button class="nav-pill" type="button" data-tab="settings" data-i18n="navSettings">Settings</button>
      </nav>
      <div class="top-right">
        <div class="lang-pill" role="group" aria-label="Language">
          <button type="button" data-set-lang="en" class="active">EN</button>
          <button type="button" data-set-lang="fr">FR</button>
        </div>
        <button id="headerProfileBtn" class="profile-chip" type="button" data-tab="settings">
          <span id="headerAvatarDot" class="avatar-dot">A</span>
          <span id="headerUsername">Viewer</span>
          <span id="headerAdminBadge" class="role-tag hidden">Admin</span>
        </button>
      </div>
    </div>
  </header>

  <main class="app-main">
    <!-- HOME VIEW -->
    <section id="view-home">
      <div class="hero" id="heroBanner">
        <div class="hero-backdrop" id="heroBackdrop"></div>
        <div class="hero-scrim"></div>
        <div class="hero-content">
          <div class="hero-meta-row" id="heroMeta">ANDROMEDA PERSONAL CINEMA</div>
          <h1 id="heroTitle">Loading your cinema…</h1>
          <p id="heroOverview"></p>
          <div class="btn-row">
            <button id="heroPlayBtn" class="btn btn-primary" type="button" data-i18n="playNowBtn">▶ Play / Details</button>
            <button id="heroWatchBtn" class="btn btn-secondary" type="button" data-i18n="markWatchedBtn">✓ Mark Watched</button>
          </div>
        </div>
        <div class="hero-nav">
          <button id="heroPrevBtn" class="circle-btn" type="button" aria-label="Previous">‹</button>
          <div id="heroDots" class="hero-dots"></div>
          <button id="heroNextBtn" class="circle-btn" type="button" aria-label="Next">›</button>
        </div>
      </div>

      <div id="cwSection" class="hidden" style="margin-top:24px;">
        <div class="section-head"><h2 data-i18n="cwHeading">Currently Watching</h2></div>
        <div id="cwShelf" class="shelf"></div>
      </div>

      <div style="margin-top:24px;">
        <div class="section-head"><h2 data-i18n="trendingMovies">Trending Movies</h2></div>
        <div id="trendingMoviesShelf" class="shelf"></div>
      </div>

      <div style="margin-top:24px;">
        <div class="section-head"><h2 data-i18n="trendingShows">Trending TV Shows</h2></div>
        <div id="trendingShowsShelf" class="shelf"></div>
      </div>

      <div style="margin-top:24px;">
        <div class="section-head"><h2 data-i18n="popularMovies">Popular Movies</h2></div>
        <div id="popularMoviesShelf" class="shelf"></div>
      </div>
    </section>

    <!-- MOVIES VIEW -->
    <section id="view-movies" class="hidden">
      <div class="section-head"><h2 data-i18n="navMovies">Movies</h2></div>
      <div id="movieFilterPills" class="filter-pills"></div>
      <div id="moviesGrid" class="poster-grid"></div>
    </section>

    <!-- TV SHOWS VIEW -->
    <section id="view-shows" class="hidden">
      <div class="section-head"><h2 data-i18n="navShows">TV Shows</h2></div>
      <div id="showFilterPills" class="filter-pills"></div>
      <div id="showsGrid" class="poster-grid"></div>
    </section>

    <!-- LIBRARY VIEW -->
    <section id="view-library" class="hidden">
      <div class="section-head">
        <h2 data-i18n="navLibrary">Library</h2>
        <button id="librarySyncBtn" class="btn btn-secondary btn-sm" type="button" data-i18n="syncNowBtn">Sync Cloud</button>
      </div>
      <div class="filter-pills" id="libraryFilterPills">
        <button class="filter-pill active" type="button" data-lib-filter="all" data-i18n="libAll">All</button>
        <button class="filter-pill" type="button" data-lib-filter="watching" data-i18n="cwHeading">Currently Watching</button>
        <button class="filter-pill" type="button" data-lib-filter="watched" data-i18n="libWatched">Watched</button>
      </div>
      <div id="libraryGrid" class="poster-grid"></div>
      <p id="libraryEmpty" class="muted hidden" style="color:var(--muted);font-size:14px;" data-i18n="libEmpty">Your watched titles and progress synced from Mac, Chromecast, and Web will appear here.</p>
    </section>

    <!-- SEARCH VIEW -->
    <section id="view-search" class="hidden">
      <div class="card">
        <h3 data-i18n="searchTitle">Search Andromeda</h3>
        <form id="searchForm" style="display:flex;gap:10px;">
          <input id="searchInput" class="input" type="search" placeholder="Search movies & TV shows…" autocomplete="off">
          <button class="btn btn-primary" type="submit" data-i18n="searchBtn">Search</button>
        </form>
        <div id="searchStatus" style="font-size:13px;color:var(--muted);"></div>
        <div id="searchGrid" class="poster-grid"></div>
      </div>
    </section>

    <!-- SETTINGS VIEW (General | Profile | Playback | Install App | Admin [Admin-only]) -->
    <section id="view-settings" class="hidden">
      <div class="settings-layout">
        <div class="settings-nav" role="tablist">
          <button class="settings-nav-btn active" type="button" data-settings-tab="general" data-i18n="setGeneral">General</button>
          <button class="settings-nav-btn" type="button" data-settings-tab="profile" data-i18n="setProfile">Profile</button>
          <button class="settings-nav-btn" type="button" data-settings-tab="playback" data-i18n="setPlayback">Playback</button>
          <button class="settings-nav-btn" type="button" data-settings-tab="install" data-i18n="setInstall">Install &amp; Apps</button>
          <button id="adminSettingsTabBtn" class="settings-nav-btn hidden" type="button" data-settings-tab="admin">
            <span data-i18n="setAdmin">Admin</span>
            <span id="adminPendingCountPill" class="count-pill hidden">0</span>
          </button>
        </div>

        <div class="settings-panel">
          <!-- General Settings -->
          <div id="settings-general" class="card">
            <div class="eyebrow" data-i18n="setGeneral">General</div>
            <h3 data-i18n="setGeneralTitle">Language, Categories &amp; Updates</h3>
            <div class="toggle-row">
              <div><strong data-i18n="prefLang">Language</strong><span data-i18n="prefLangDesc">Switch Andromeda between English and French</span></div>
              <div class="lang-pill">
                <button type="button" data-set-lang="en" class="active">EN</button>
                <button type="button" data-set-lang="fr">FR</button>
              </div>
            </div>
            <div class="toggle-row">
              <div><strong data-i18n="catAnime">Include Anime</strong><span data-i18n="catAnimeDesc">Show Anime titles in browse &amp; filters</span></div>
              <input id="prefAnimeToggle" type="checkbox" style="width:20px;height:20px;">
            </div>
            <div class="toggle-row">
              <div><strong data-i18n="catDocs">Include Documentaries</strong><span data-i18n="catDocsDesc">Show Documentaries in browse &amp; filters</span></div>
              <input id="prefDocsToggle" type="checkbox" style="width:20px;height:20px;">
            </div>

            <div style="border-top:1px solid var(--border);padding-top:14px;display:flex;flex-direction:column;gap:10px;">
              <div style="display:flex;justify-content:space-between;align-items:center;gap:10px;flex-wrap:wrap;">
                <div>
                  <strong id="relVersionTitle">Andromeda Web App</strong>
                  <div style="font-size:12.5px;color:var(--muted);" id="relDateSub">Checking latest release…</div>
                </div>
                <div class="btn-row">
                  <button id="checkUpdatesBtn" class="btn btn-secondary btn-sm" type="button" data-i18n="checkUpdatesBtn">Check for Updates</button>
                  <a class="btn btn-secondary btn-sm" href="/download" data-i18n="downloadPortalBtn">Download Portal →</a>
                </div>
              </div>
              <div id="relChanges" class="changelog-list"></div>
            </div>

            <div style="border-top:1px solid var(--border);padding-top:14px;display:flex;justify-content:space-between;align-items:center;gap:10px;flex-wrap:wrap;">
              <span style="font-size:13px;color:var(--muted);" id="signedInAsLine"></span>
              <button id="signOutBtn" class="btn btn-danger btn-sm" type="button" data-i18n="signOutBtn">Sign Out / Switch Account</button>
            </div>
          </div>

          <!-- Profile Settings -->
          <div id="settings-profile" class="card hidden">
            <div class="eyebrow" data-i18n="setProfile">Profile</div>
            <h3 data-i18n="profileTitle">Cloud Profile &amp; Sync</h3>
            <div class="field-group">
              <label class="field-label" for="profileNameInput" data-i18n="usernameLabel">Username</label>
              <input id="profileNameInput" class="input" type="text" maxlength="32">
            </div>
            <div class="field-group">
              <span class="field-label" data-i18n="avatarColorLabel">Avatar Color</span>
              <div id="avatarSwatchRow" class="swatch-row"></div>
            </div>
            <div class="btn-row">
              <button id="saveProfileBtn" class="btn btn-primary btn-sm" type="button" data-i18n="saveProfileBtn">Save &amp; Sync</button>
              <button id="pullCloudBtn" class="btn btn-secondary btn-sm" type="button" data-i18n="syncNowBtn">Sync Cloud</button>
            </div>
            <div id="profileSaveMsg" class="status-banner hidden"></div>
          </div>

          <!-- Playback Settings -->
          <div id="settings-playback" class="card hidden">
            <div class="eyebrow" data-i18n="setPlayback">Playback</div>
            <h3 data-i18n="playbackTitle">Playback &amp; Subtitles</h3>
            <div class="field-group">
              <label class="field-label" for="prefSubLangSelect" data-i18n="subLangLabel">Preferred Subtitle Language</label>
              <select id="prefSubLangSelect" class="select">
                <option value="en">English</option>
                <option value="fr">Français</option>
                <option value="off">Off</option>
              </select>
            </div>
            <div class="toggle-row">
              <div><strong data-i18n="prefAutoNext">Auto-play next episode</strong><span data-i18n="prefAutoNextDesc">Queue the next episode automatically</span></div>
              <input id="prefAutoNextToggle" type="checkbox" style="width:20px;height:20px;">
            </div>
            <div class="btn-row">
              <button id="savePlaybackBtn" class="btn btn-primary btn-sm" type="button" data-i18n="saveBtn">Save Preferences</button>
            </div>
            <div id="playbackSaveMsg" class="status-banner hidden"></div>
          </div>

          <!-- Install App Settings -->
          <div id="settings-install" class="card hidden">
            <div class="eyebrow" data-i18n="setInstall">Install &amp; Apps</div>
            <h3 data-i18n="installGuideTitle">Add Andromeda to Home Screen or Dock</h3>
            <p class="muted" data-i18n="installGuideDesc">Install Andromeda on iPhone, iPad, Mac Safari, or grab the native Mac &amp; Chromecast apps from your Download Portal.</p>
            <div class="admin-item">
              <strong>iPhone &amp; iPad (Safari)</strong>
              <span style="font-size:13px;color:var(--muted);">1. Tap the <b>Share</b> button in Safari. 2. Tap <b>Add to Home Screen</b> → <b>Add</b>.</span>
            </div>
            <div class="admin-item">
              <strong>Mac (Safari)</strong>
              <span style="font-size:13px;color:var(--muted);">Click <b>File → Add to Dock…</b> in the top menu bar.</span>
            </div>
            <div class="btn-row">
              <a class="btn btn-primary btn-sm" href="/download">Open Andromeda Download Portal →</a>
            </div>
          </div>

          <!-- Admin Panel (STRICTLY Admin Session Only!) -->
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
                <button class="btn btn-primary" type="submit">Create &amp; Generate Code</button>
              </form>
              <div id="adminUsersList" style="display:flex;flex-direction:column;gap:10px;margin-top:6px;"></div>
            </div>

            <div class="card">
              <div class="eyebrow">STREAMING VAULT &amp; SERVER</div>
              <h3>TorBox Vault, TMDB &amp; Stream Routing</h3>
              <form id="adminTorboxForm" style="display:flex;gap:10px;flex-wrap:wrap;">
                <input id="adminTorboxInput" class="input" style="flex:1;min-width:200px;" type="password" placeholder="Paste TorBox API key">
                <button class="btn btn-secondary" type="submit">Save TorBox Key</button>
              </form>
              <form id="adminTmdbForm" style="display:flex;gap:10px;flex-wrap:wrap;">
                <input id="adminTmdbInput" class="input" style="flex:1;min-width:200px;" type="password" placeholder="Optional TMDB v3 API key / Read Token">
                <button class="btn btn-secondary" type="submit">Save TMDB Key</button>
              </form>
              <div class="toggle-row">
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
    </section>
  </main>

  <!-- Touch Bottom Bar (Mobile / iPhone) -->
  <nav class="bottom-nav" aria-label="Mobile navigation">
    <button class="bottom-tab active" type="button" data-tab="home" data-i18n="navHome">Home</button>
    <button class="bottom-tab" type="button" data-tab="movies" data-i18n="navMovies">Movies</button>
    <button class="bottom-tab" type="button" data-tab="shows" data-i18n="navShows">TV Shows</button>
    <button class="bottom-tab" type="button" data-tab="library" data-i18n="navLibrary">Library</button>
    <button class="bottom-tab" type="button" data-tab="search" data-i18n="navSearch">Search</button>
    <button class="bottom-tab" type="button" data-tab="settings" data-i18n="navSettings">Settings</button>
  </nav>
</div>

<!-- Detail & Stream Player Modal -->
<div id="detailModal" class="modal-overlay hidden" role="dialog" aria-modal="true">
  <div class="modal-card">
    <div id="modalHero" class="modal-hero">
      <button id="modalCloseBtn" class="modal-close" type="button" aria-label="Close">✕</button>
    </div>
    <div class="modal-body">
      <div style="display:flex;justify-content:space-between;align-items:flex-start;gap:12px;flex-wrap:wrap;">
        <div>
          <h2 id="modalTitle" style="margin:0;font-size:22px;"></h2>
          <div id="modalMeta" style="font-size:13px;color:var(--muted);margin-top:4px;"></div>
        </div>
        <button id="modalWatchedBtn" class="btn btn-secondary btn-sm" type="button">✓ Mark Watched</button>
      </div>
      <p id="modalOverview" style="margin:0;font-size:14px;line-height:1.55;color:#dbe1f0;"></p>

      <div id="modalEpisodeBar" class="hidden" style="display:flex;gap:10px;flex-wrap:wrap;align-items:center;">
        <select id="modalSeasonSelect" class="select" style="width:auto;min-width:130px;"></select>
        <select id="modalEpisodeSelect" class="select" style="width:auto;min-width:130px;"></select>
      </div>

      <div class="btn-row">
        <button id="modalFindStreamsBtn" class="btn btn-primary" type="button">▶ Play / Find Streams</button>
      </div>

      <div id="modalStreamStatus" class="status-banner hidden"></div>

      <div id="modalPlayerWrap" class="player-wrap hidden">
        <video id="modalVideo" controls playsinline webkit-playsinline></video>
      </div>

      <div id="modalStreamsList" class="stream-list"></div>
    </div>
  </div>
</div>

<script>
const SESSION_KEY = "andromeda_pwa_session_v2";
const ROLE_KEY = "andromeda_pwa_role_v2";
const LANG_KEY = "andromeda_pwa_lang_v2";
const AVATAR_COLORS = ["#8AB4F8", "#30D158", "#BF5AF2", "#FF9F0A", "#FF453A", "#64D2FF", "#FFD60A", "#AC8E68"];
const $ = (id) => document.getElementById(id);

const I18N = {
  en: {
    authSubtitle: "Private personal cinema. Sign in with your one-time invite code, request access from your Admin, or sign in as Admin.",
    modeNew: "New Viewer", modeReturning: "Returning Viewer", modeAdmin: "Admin",
    newNotice: "Andromeda is invite-only. Enter the one-time code from your Admin, or tap below to request one—your Admin gets an instant alert.",
    returningNotice: "Welcome back! Enter a fresh one-time code from your Admin to automatically restore your profile, watch history, preferences, and Simkl.",
    adminNotice: "Sign in with your Andromeda Admin passcode to access your synced profile, Streaming Vault, Pending Code Requests, and Managed Accounts.",
    inviteCodeLabel: "One-Time Access Code",
    redeemNewBtn: "Sign In with Invite Code",
    redeemReturningBtn: "Restore My Account",
    needCodeDivider: "Need a code?",
    requestCodeToggle: "Request Code from Admin",
    requestCodeReturningToggle: "Request New Code from Admin",
    requestCardTitleNew: "Request an Invite Code",
    requestCardTitleReturning: "Request a Returning Viewer Code",
    requestCardDesc: "Your Admin will receive an instant notification and send you a one-time access code.",
    reqNameLabel: "Your Real Name", reqNoteLabel: "Short Note (optional)", reqSendBtn: "Send Request to Admin",
    adminPassLabel: "Admin Passcode", adminSignInBtn: "Sign In as Admin",
    showPw: "Show", hidePw: "Hide",
    getAppsLink: "Get Mac & Chromecast Apps →", authPwaTip: "Safari: Share → Add to Home Screen",
    startWatchingBtn: "Start Watching",
    navHome: "Home", navMovies: "Movies", navShows: "TV Shows", navLibrary: "Library", navSearch: "Search", navSettings: "Settings",
    playNowBtn: "▶ Play / Details", markWatchedBtn: "✓ Mark Watched", watchedDoneBtn: "✓ Watched",
    cwHeading: "Currently Watching", trendingMovies: "Trending Movies", trendingShows: "Trending TV Shows", popularMovies: "Popular Movies",
    libAll: "All", libWatched: "Watched", libEmpty: "Your watched titles and progress synced from Mac, Chromecast, and Web will appear here.",
    searchTitle: "Search Andromeda", searchBtn: "Search", syncNowBtn: "Sync Cloud",
    setGeneral: "General", setProfile: "Profile", setPlayback: "Playback", setInstall: "Install & Apps", setAdmin: "Admin",
    setGeneralTitle: "Language, Categories & Updates", prefLang: "Language", prefLangDesc: "Switch Andromeda between English and French",
    catAnime: "Include Anime", catAnimeDesc: "Show Anime titles in browse & filters",
    catDocs: "Include Documentaries", catDocsDesc: "Show Documentaries in browse & filters",
    checkUpdatesBtn: "Check for Updates", downloadPortalBtn: "Download Portal →", signOutBtn: "Sign Out / Switch Account",
    profileTitle: "Cloud Profile & Sync", usernameLabel: "Username", avatarColorLabel: "Avatar Color", saveProfileBtn: "Save & Sync",
    playbackTitle: "Playback & Subtitles", subLangLabel: "Preferred Subtitle Language", prefAutoNext: "Auto-play next episode", prefAutoNextDesc: "Queue the next episode automatically", saveBtn: "Save Preferences",
    installGuideTitle: "Add Andromeda to Home Screen or Dock", installGuideDesc: "Install Andromeda on iPhone, iPad, Mac Safari, or grab the native Mac & Chromecast apps from your Download Portal.",
    adminPendingTitle: "Pending Code Requests", adminCreateViewerTitle: "Create Viewer & One-Time Code",
    cat: { feature: "New Feature", option: "New Option", performance: "Performance", ui: "UI & Design", fix: "Bug Fix" }
  },
  fr: {
    authSubtitle: "Cinéma personnel privé. Connectez-vous avec votre code unique, demandez un code à votre Admin, ou connectez-vous en Admin.",
    modeNew: "Nouveau", modeReturning: "Déjà inscrit", modeAdmin: "Admin",
    newNotice: "Andromeda est sur invitation uniquement. Entrez votre code unique, ou demandez-en un ci-dessous—votre Admin reçoit une alerte instantanée.",
    returningNotice: "Bon retour ! Entrez un nouveau code unique de votre Admin pour restaurer automatiquement votre profil, historique, préférences et Simkl.",
    adminNotice: "Connectez-vous avec votre mot de passe Admin pour accéder à votre profil synchronisé, au coffre TorBox, aux demandes de codes et aux comptes.",
    inviteCodeLabel: "Code d'accès unique",
    redeemNewBtn: "Se connecter avec le code",
    redeemReturningBtn: "Restaurer mon compte",
    needCodeDivider: "Besoin d'un code ?",
    requestCodeToggle: "Demander un code à l'Admin",
    requestCodeReturningToggle: "Demander un nouveau code à l'Admin",
    requestCardTitleNew: "Demander un code d'invitation",
    requestCardTitleReturning: "Demander un code de reconnexion",
    requestCardDesc: "Votre Admin recevra une notification instantanée et vous enverra un code d'accès unique.",
    reqNameLabel: "Votre vrai nom", reqNoteLabel: "Courte note (optionnel)", reqSendBtn: "Envoyer la demande à l'Admin",
    adminPassLabel: "Mot de passe Admin", adminSignInBtn: "Connexion Admin",
    showPw: "Afficher", hidePw: "Masquer",
    getAppsLink: "Télécharger les apps Mac & TV →", authPwaTip: "Safari : Partager → Sur l'écran d'accueil",
    startWatchingBtn: "Commencer à regarder",
    navHome: "Accueil", navMovies: "Films", navShows: "Séries TV", navLibrary: "Bibliothèque", navSearch: "Recherche", navSettings: "Paramètres",
    playNowBtn: "▶ Lire / Détails", markWatchedBtn: "✓ Marquer vu", watchedDoneBtn: "✓ Vu",
    cwHeading: "En cours de lecture", trendingMovies: "Films tendances", trendingShows: "Séries TV tendances", popularMovies: "Films populaires",
    libAll: "Tout", libWatched: "Vus", libEmpty: "Vos films vus et votre progression synchronisés depuis Mac, Chromecast et Web apparaîtront ici.",
    searchTitle: "Rechercher sur Andromeda", searchBtn: "Rechercher", syncNowBtn: "Synchroniser",
    setGeneral: "Général", setProfile: "Profil", setPlayback: "Lecture", setInstall: "Installer", setAdmin: "Admin",
    setGeneralTitle: "Langue, Catégories & Mises à jour", prefLang: "Langue", prefLangDesc: "Basculer Andromeda entre français et anglais",
    catAnime: "Inclure les Animes", catAnimeDesc: "Afficher les Animes dans le catalogue et les filtres",
    catDocs: "Inclure les Documentaires", catDocsDesc: "Afficher les Documentaires dans le catalogue",
    checkUpdatesBtn: "Vérifier les mises à jour", downloadPortalBtn: "Portail de téléchargement →", signOutBtn: "Déconnexion / Changer de compte",
    profileTitle: "Profil Cloud & Synchronisation", usernameLabel: "Nom d'utilisateur", avatarColorLabel: "Couleur d'avatar", saveProfileBtn: "Enregistrer & Sync",
    playbackTitle: "Lecture & Sous-titres", subLangLabel: "Langue des sous-titres", prefAutoNext: "Épisode suivant automatique", prefAutoNextDesc: "Enchaîner automatiquement l'épisode suivant", saveBtn: "Enregistrer",
    installGuideTitle: "Ajouter Andromeda à l'écran d'accueil ou au Dock", installGuideDesc: "Installez Andromeda sur iPhone, iPad, Mac Safari, ou téléchargez les apps Mac & Chromecast.",
    adminPendingTitle: "Demandes de codes en attente", adminCreateViewerTitle: "Créer un profil & Code unique",
    cat: { feature: "Nouveauté", option: "Nouvelle option", performance: "Performance", ui: "Interface", fix: "Correctif" }
  }
};

const MOVIE_FILTERS = [
  { id: "trending", en: "Trending", fr: "Tendances" },
  { id: "popular", en: "Popular", fr: "Populaires" },
  { id: "top", en: "Top Rated", fr: "Mieux notés" },
  { id: "genre:28", en: "Action", fr: "Action" },
  { id: "genre:878", en: "Sci-Fi", fr: "Sci-Fi" },
  { id: "genre:35", en: "Comedy", fr: "Comédie" },
  { id: "genre:18", en: "Drama", fr: "Drame" },
  { id: "genre:53", en: "Thriller", fr: "Thriller" },
  { id: "genre:16", en: "Animation", fr: "Animation" },
  { id: "genre:99", en: "Documentary", fr: "Documentaire" },
];
const SHOW_FILTERS = [
  { id: "trending", en: "Trending", fr: "Tendances" },
  { id: "popular", en: "Popular", fr: "Populaires" },
  { id: "top", en: "Top Rated", fr: "Mieux notés" },
  { id: "genre:10759", en: "Action & Adv.", fr: "Action" },
  { id: "genre:10765", en: "Sci-Fi & Fantasy", fr: "Sci-Fi" },
  { id: "genre:35", en: "Comedy", fr: "Comédie" },
  { id: "genre:18", en: "Drama", fr: "Drame" },
  { id: "genre:16", en: "Animation", fr: "Animation" },
  { id: "genre:99", en: "Documentary", fr: "Documentaire" },
];

const app = {
  lang: localStorage.getItem(LANG_KEY) || (navigator.language && navigator.language.toLowerCase().startsWith("fr") ? "fr" : "en"),
  authMode: "new",
  token: localStorage.getItem(SESSION_KEY) || "",
  role: localStorage.getItem(ROLE_KEY) || "",
  user: null,
  profileState: {},
  activeTab: "home",
  activeSettingsTab: "general",
  movieFilter: "trending",
  showFilter: "trending",
  libraryFilter: "all",
  heroItems: [],
  heroIndex: 0,
  heroTimer: null,
  activeModalItem: null,
  activeModalMeta: null,
  adminOverview: null,
};

function t(k) { return (I18N[app.lang] && I18N[app.lang][k]) || I18N.en[k] || k; }
function esc(s) { return String(s || "").replace(/[&<>"']/g, (c) => ({ "&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;" }[c])); }
function deviceLabel() {
  const ua = navigator.userAgent || "";
  if (/iPhone/i.test(ua)) return "iPhone Web App";
  if (/iPad/i.test(ua)) return "iPad Web App";
  if (/Android/i.test(ua)) return "Android Web App";
  if (/Macintosh/i.test(ua)) return "Mac Web App";
  return "Andromeda Web App";
}

function showMsg(el, text, kind) {
  el.textContent = text;
  el.className = "status-banner status-" + (kind || "info");
  el.classList.remove("hidden");
}
function hideMsg(el) { el.classList.add("hidden"); }

async function apiFetch(path, opts) {
  const headers = Object.assign({ "Content-Type": "application/json" }, (opts && opts.headers) || {});
  if (app.token) headers["Authorization"] = "Bearer " + app.token;
  const resp = await fetch(path, Object.assign({}, opts || {}, { headers }));
  const data = await resp.json().catch(() => ({}));
  return { ok: resp.ok, status: resp.status, data };
}

function getWatchedSet() {
  const s = new Set();
  const list = Array.isArray(app.profileState.watched) ? app.profileState.watched : [];
  for (const x of list) {
    if (typeof x === "string") s.add(x);
    else if (x && x.id) s.add(String(x.id));
    if (x && x.imdbId) s.add(String(x.imdbId));
  }
  const ids = Array.isArray(app.profileState.watchedIds) ? app.profileState.watchedIds : [];
  for (const id of ids) s.add(String(id));
  return s;
}

function isItemWatched(item) {
  if (!item) return false;
  const set = getWatchedSet();
  return set.has(String(item.id || "")) || (item.imdbId && set.has(String(item.imdbId)));
}

async function saveCloudProfileState(extraUserFields) {
  if (!app.token) return false;
  const payload = Object.assign({
    avatarColorHex: (app.user && app.user.avatarColorHex) || "#8AB4F8",
    profileState: app.profileState,
  }, extraUserFields || {});
  const res = await apiFetch("/v1/me/state", { method: "PUT", body: JSON.stringify(payload) });
  return res.ok;
}

// ── Language & Auth Mode Switching ──────────────────────────────────────────
function applyLanguage() {
  document.documentElement.lang = app.lang;
  document.querySelectorAll("[data-set-lang]").forEach((b) => {
    b.classList.toggle("active", b.getAttribute("data-set-lang") === app.lang);
  });
  document.querySelectorAll("[data-i18n]").forEach((el) => {
    const key = el.getAttribute("data-i18n");
    const val = t(key);
    if (typeof val === "string") el.textContent = val;
  });
  $("toggleAdminPassBtn").textContent = $("adminPassInput").type === "password" ? t("showPw") : t("hidePw");
  updateAuthModeUi();
  renderFilterPills();
  renderLatestReleaseInfo();
}

function updateAuthModeUi() {
  document.querySelectorAll("[data-auth-mode]").forEach((b) => {
    b.classList.toggle("active", b.getAttribute("data-auth-mode") === app.authMode);
  });
  const isAdmin = app.authMode === "admin";
  $("viewerAuthPane").classList.toggle("hidden", isAdmin);
  $("adminAuthPane").classList.toggle("hidden", !isAdmin);
  $("welcomeStepPane").classList.add("hidden");
  hideMsg($("redeemFeedback"));
  hideMsg($("adminLoginFeedback"));

  if (!isAdmin) {
    const isRet = app.authMode === "returning";
    $("viewerModeNotice").textContent = isRet ? t("returningNotice") : t("newNotice");
    $("redeemSubmitBtn").textContent = isRet ? t("redeemReturningBtn") : t("redeemNewBtn");
    $("toggleRequestCardBtn").textContent = isRet ? t("requestCodeReturningToggle") : t("requestCodeToggle");
    $("requestCardTitle").textContent = isRet ? t("requestCardTitleReturning") : t("requestCardTitleNew");
  }
}

document.querySelectorAll("[data-set-lang]").forEach((btn) => {
  btn.addEventListener("click", () => {
    app.lang = btn.getAttribute("data-set-lang") || "en";
    localStorage.setItem(LANG_KEY, app.lang);
    applyLanguage();
    if (app.token) {
      loadHomeCatalog();
      if (app.activeTab === "movies") loadBrowseGrid("movie");
      if (app.activeTab === "shows") loadBrowseGrid("series");
    }
  });
});

document.querySelectorAll("[data-auth-mode]").forEach((btn) => {
  btn.addEventListener("click", () => {
    app.authMode = btn.getAttribute("data-auth-mode") || "new";
    $("toggleAdminPassBtn").textContent = $("adminPassInput").type === "password" ? t("showPw") : t("hidePw");
  updateAuthModeUi();
  });
});

// Auto-format invite code as ANDR-XXXX-XXXX
$("inviteCodeInput").addEventListener("input", (e) => {
  const clean = e.target.value.toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 12);
  let out = clean;
  if (clean.length > 4) out = clean.slice(0, 4) + "-" + clean.slice(4);
  if (clean.length > 8) out = clean.slice(0, 4) + "-" + clean.slice(4, 8) + "-" + clean.slice(8);
  e.target.value = out;
});

$("toggleRequestCardBtn").addEventListener("click", () => {
  $("requestCodeForm").classList.toggle("hidden");
  hideMsg($("reqFeedback"));
  if (!$("requestCodeForm").classList.contains("hidden")) $("reqNameInput").focus();
});

$("toggleAdminPassBtn").addEventListener("click", () => {
  const inp = $("adminPassInput");
  const next = inp.type === "password" ? "text" : "password";
  inp.type = next;
  $("toggleAdminPassBtn").textContent = next === "password" ? t("showPw") : t("hidePw");
});

// ── Auth Action 1: Request Code from Admin (New OR Returning Viewer) ────────
$("requestCodeForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const name = $("reqNameInput").value.trim();
  const note = $("reqNoteInput").value.trim();
  const website = $("reqHoneypot").value.trim();
  const btn = $("reqSubmitBtn");
  btn.disabled = true;
  hideMsg($("reqFeedback"));
  try {
    const res = await apiFetch("/v1/requests/code", {
      method: "POST",
      body: JSON.stringify({
        name,
        requestType: app.authMode === "returning" ? "returning" : "new",
        note,
        deviceName: deviceLabel(),
        website,
      }),
    });
    if (!res.ok) throw new Error(res.data.error || "Could not send request.");
    showMsg($("reqFeedback"), res.data.message || "Request sent to your Admin!", "ok");
    $("reqNameInput").value = "";
    $("reqNoteInput").value = "";
  } catch (err) {
    showMsg($("reqFeedback"), err.message || "Unable to send request.", "err");
  } finally {
    btn.disabled = false;
  }
});

// ── Auth Action 2: Redeem One-Time Invite Code (New OR Returning Viewer) ────
$("redeemForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const code = $("inviteCodeInput").value.trim();
  const btn = $("redeemSubmitBtn");
  btn.disabled = true;
  hideMsg($("redeemFeedback"));
  try {
    const res = await apiFetch("/v1/auth/redeem", {
      method: "POST",
      body: JSON.stringify({ code, mode: app.authMode, deviceName: deviceLabel() }),
    });
    if (!res.ok || !res.data.ok) throw new Error(res.data.error || "Invalid invite code.");
    app.token = res.data.sessionToken;
    app.role = "viewer";
    app.user = res.data.user || { username: "Viewer", avatarColorHex: "#8AB4F8" };
    app.profileState = res.data.profileState || {};
    localStorage.setItem(SESSION_KEY, app.token);
    localStorage.setItem(ROLE_KEY, "viewer");
    $("inviteCodeInput").value = "";

    const progCount = Array.isArray(app.profileState.progress) ? app.profileState.progress.length : 0;
    const isRet = Boolean(res.data.isReturningUser || app.authMode === "returning");
    const prefs = app.profileState.preferences || {};
    $("welcomeAnimeCheck").checked = prefs.includeAnime !== false;
    $("welcomeDocsCheck").checked = prefs.includeDocumentaries !== false;
    $("welcomeBanner").textContent = isRet
      ? ("Welcome back, " + app.user.username + "! Restored your profile" + (progCount ? " (" + progCount + " items in progress)" : "") + " and streaming access.")
      : ("Welcome, " + app.user.username + "! Your profile and streaming access are ready.");

    $("viewerAuthPane").classList.add("hidden");
    $("adminAuthPane").classList.add("hidden");
    $("welcomeStepPane").classList.remove("hidden");
  } catch (err) {
    showMsg($("redeemFeedback"), err.message || "Could not sign in.", "err");
  } finally {
    btn.disabled = false;
  }
});

$("finishWelcomeBtn").addEventListener("click", async () => {
  app.profileState.preferences = Object.assign({}, app.profileState.preferences || {}, {
    includeAnime: $("welcomeAnimeCheck").checked,
    includeDocumentaries: $("welcomeDocsCheck").checked,
    uiLanguage: app.lang,
  });
  await saveCloudProfileState();
  enterAuthenticatedApp();
});

// ── Auth Action 3: Admin Sign-In ────────────────────────────────────────────
$("adminLoginForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const passcode = $("adminPassInput").value.trim();
  const btn = $("adminLoginSubmitBtn");
  btn.disabled = true;
  hideMsg($("adminLoginFeedback"));
  try {
    const res = await apiFetch("/v1/admin/login", {
      method: "POST",
      body: JSON.stringify({ passcode, deviceName: deviceLabel() }),
    });
    if (!res.ok || !res.data.ok) throw new Error(res.data.error || "Invalid admin passcode.");
    app.token = res.data.adminToken;
    app.role = "admin";
    localStorage.setItem(SESSION_KEY, app.token);
    localStorage.setItem(ROLE_KEY, "admin");
    $("adminPassInput").value = "";
    await hydrateSessionAndEnter();
  } catch (err) {
    showMsg($("adminLoginFeedback"), err.message || "Admin sign-in failed.", "err");
  } finally {
    btn.disabled = false;
  }
});

function signOutToGate() {
  app.token = "";
  app.role = "";
  app.user = null;
  app.profileState = {};
  app.adminOverview = null;
  localStorage.removeItem(SESSION_KEY);
  localStorage.removeItem(ROLE_KEY);
  clearInterval(app.heroTimer);
  $("appShell").classList.add("hidden");
  $("authView").classList.remove("hidden");
  $("toggleAdminPassBtn").textContent = $("adminPassInput").type === "password" ? t("showPw") : t("hidePw");
  updateAuthModeUi();
}

$("signOutBtn").addEventListener("click", signOutToGate);

// ── Session Hydration & Authenticated Shell Entry ───────────────────────────
async function hydrateSessionAndEnter() {
  if (!app.token) {
    $("authView").classList.remove("hidden");
    $("appShell").classList.add("hidden");
    return;
  }
  const res = await apiFetch("/v1/me/state");
  if (!res.ok) {
    if (res.status === 401 || res.status === 403) {
      signOutToGate();
      return;
    }
  } else {
    app.user = res.data.user || { username: app.role === "admin" ? "Admin" : "Viewer", avatarColorHex: "#8AB4F8" };
    app.profileState = res.data.profileState || {};
  }
  enterAuthenticatedApp();
}

function syncProfileChrome() {
  const name = (app.user && app.user.username) || (app.role === "admin" ? "Admin" : "Viewer");
  const color = (app.user && app.user.avatarColorHex) || "#8AB4F8";
  $("headerUsername").textContent = name;
  $("headerAvatarDot").textContent = name.slice(0, 1).toUpperCase();
  $("headerAvatarDot").style.background = color;
  $("headerAdminBadge").classList.toggle("hidden", app.role !== "admin");
  $("adminSettingsTabBtn").classList.toggle("hidden", app.role !== "admin");
  $("signedInAsLine").textContent = name + " · " + (app.role === "admin" ? "Admin" : "Viewer");
  $("profileNameInput").value = name;
  $("profileNameInput").readOnly = app.role !== "admin";

  const prefs = app.profileState.preferences || {};
  $("prefAnimeToggle").checked = prefs.includeAnime !== false;
  $("prefDocsToggle").checked = prefs.includeDocumentaries !== false;
  $("prefSubLangSelect").value = prefs.subtitleLanguage || app.lang || "en";
  $("prefAutoNextToggle").checked = prefs.autoPlayNext !== false;

  const swRow = $("avatarSwatchRow");
  swRow.innerHTML = "";
  for (const hex of AVATAR_COLORS) {
    const b = document.createElement("button");
    b.type = "button";
    b.className = "swatch" + (hex.toLowerCase() === color.toLowerCase() ? " active" : "");
    b.style.background = hex;
    b.setAttribute("aria-label", hex);
    b.addEventListener("click", () => {
      if (!app.user) app.user = { username: name };
      app.user.avatarColorHex = hex;
      syncProfileChrome();
    });
    swRow.appendChild(b);
  }
}

function enterAuthenticatedApp() {
  $("authView").classList.add("hidden");
  $("appShell").classList.remove("hidden");
  syncProfileChrome();
  switchTab("home");
  renderCurrentlyWatching();
  loadHomeCatalog();
  renderLatestReleaseInfo();
  if (app.role === "admin") loadAdminOverview();
}

// ── Main Navigation & Settings Tabs ─────────────────────────────────────────
function switchTab(tab) {
  app.activeTab = tab;
  ["home", "movies", "shows", "library", "search", "settings"].forEach((tName) => {
    $("view-" + tName).classList.toggle("hidden", tName !== tab);
  });
  document.querySelectorAll("[data-tab]").forEach((el) => {
    el.classList.toggle("active", el.getAttribute("data-tab") === tab);
  });
  if (tab === "movies") loadBrowseGrid("movie");
  if (tab === "shows") loadBrowseGrid("series");
  if (tab === "library") renderLibraryGrid();
  if (tab === "settings" && app.role === "admin" && app.activeSettingsTab === "admin") loadAdminOverview();
}

document.querySelectorAll("[data-tab]").forEach((el) => {
  el.addEventListener("click", (e) => {
    e.preventDefault();
    switchTab(el.getAttribute("data-tab"));
  });
});

function switchSettingsTab(tab) {
  if (tab === "admin" && app.role !== "admin") tab = "general";
  app.activeSettingsTab = tab;
  ["general", "profile", "playback", "install", "admin"].forEach((k) => {
    $("settings-" + k).classList.toggle("hidden", k !== tab);
  });
  document.querySelectorAll("[data-settings-tab]").forEach((b) => {
    b.classList.toggle("active", b.getAttribute("data-settings-tab") === tab);
  });
  if (tab === "admin") loadAdminOverview();
}

document.querySelectorAll("[data-settings-tab]").forEach((btn) => {
  btn.addEventListener("click", () => switchSettingsTab(btn.getAttribute("data-settings-tab")));
});

// ── Hero Carousel, Shelves & Grids ──────────────────────────────────────────
function buildPosterCard(item, opts) {
  const btn = document.createElement("div");
  btn.className = "poster-card";
  btn.setAttribute("role", "button");
  btn.setAttribute("tabindex", "0");
  const watched = isItemWatched(item);
  const poster = item.posterUrl || "/icons/icon-192.png";
  const subParts = [item.year, item.rating ? "★ " + item.rating : ""].filter(Boolean);
  let progHtml = "";
  if (opts && opts.progressPct > 0) {
    progHtml = '<div class="progress-track"><div class="progress-fill" style="width:' + Math.min(100, Math.round(opts.progressPct)) + '%"></div></div>';
  }
  btn.innerHTML =
    '<div class="poster-img-wrap">' +
      '<img loading="lazy" src="' + esc(poster) + '" alt="' + esc(item.title) + '">' +
      (watched ? '<span class="watched-pill">✓ WATCHED</span>' : "") +
      progHtml +
    '</div>' +
    '<div class="poster-meta">' +
      '<div class="poster-title">' + esc(item.title || "Untitled") + '</div>' +
      '<div class="poster-sub">' + esc(subParts.join(" · ")) + '</div>' +
    '</div>';

  if (opts && opts.removable) {
    const rm = document.createElement("button");
    rm.type = "button";
    rm.className = "cw-remove";
    rm.textContent = "✕";
    rm.title = "Remove";
    rm.addEventListener("click", async (ev) => {
      ev.stopPropagation();
      app.profileState.progress = (app.profileState.progress || []).filter((p) => (p.canonicalId || p.id) !== (item.canonicalId || item.id));
      renderCurrentlyWatching();
      await saveCloudProfileState();
    });
    btn.querySelector(".poster-img-wrap").appendChild(rm);
  }

  const open = () => openDetailModal(item);
  btn.addEventListener("click", open);
  btn.addEventListener("keydown", (e) => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); open(); } });
  return btn;
}

function renderShelf(containerId, items, opts) {
  const host = $(containerId);
  host.innerHTML = "";
  if (!items || !items.length) {
    host.innerHTML = '<div style="color:var(--muted);font-size:13px;">No titles available right now.</div>';
    return;
  }
  for (const it of items) {
    const pct = (it.positionMs && it.durationMs) ? (it.positionMs / it.durationMs) * 100 : 0;
    host.appendChild(buildPosterCard(it, Object.assign({}, opts || {}, { progressPct: pct })));
  }
}

function renderCurrentlyWatching() {
  const progress = Array.isArray(app.profileState.progress) ? app.profileState.progress : [];
  if (!progress.length) {
    $("cwSection").classList.add("hidden");
    return;
  }
  $("cwSection").classList.remove("hidden");
  const mapped = progress.slice(0, 14).map((p) => ({
    id: p.canonicalId || p.id || "",
    canonicalId: p.canonicalId || p.id || "",
    imdbId: (p.canonicalId || "").startsWith("tt") ? p.canonicalId : (p.imdbId || ""),
    type: p.type === "series" ? "series" : "movie",
    title: p.title || "Untitled",
    posterUrl: p.posterUrl || "",
    backdropUrl: p.backdropUrl || "",
    year: p.year || "",
    positionMs: p.positionMs || 0,
    durationMs: p.durationMs || 0,
  }));
  renderShelf("cwShelf", mapped, { removable: true });
}

function renderHeroSlide() {
  const it = app.heroItems[app.heroIndex];
  if (!it) return;
  $("heroBackdrop").style.backgroundImage = it.backdropUrl ? "url(" + it.backdropUrl + ")" : "none";
  $("heroTitle").textContent = it.title || "Andromeda";
  $("heroOverview").textContent = it.overview || "";
  const typeLbl = it.type === "series" ? (app.lang === "fr" ? "Série TV" : "TV Show") : (app.lang === "fr" ? "Film" : "Movie");
  const metaParts = [typeLbl, it.year, it.rating ? "★ " + it.rating : ""].filter(Boolean);
  $("heroMeta").innerHTML = esc(metaParts.join(" · ")) + (isItemWatched(it) ? ' <span class="badge b-performance">✓ WATCHED</span>' : "");
  $("heroWatchBtn").textContent = isItemWatched(it) ? t("watchedDoneBtn") : t("markWatchedBtn");

  const dots = $("heroDots");
  dots.innerHTML = "";
  app.heroItems.forEach((_, idx) => {
    const d = document.createElement("button");
    d.type = "button";
    d.className = "hero-dot" + (idx === app.heroIndex ? " active" : "");
    d.addEventListener("click", () => { app.heroIndex = idx; renderHeroSlide(); });
    dots.appendChild(d);
  });
}

$("heroPrevBtn").addEventListener("click", () => {
  if (!app.heroItems.length) return;
  app.heroIndex = (app.heroIndex - 1 + app.heroItems.length) % app.heroItems.length;
  renderHeroSlide();
});
$("heroNextBtn").addEventListener("click", () => {
  if (!app.heroItems.length) return;
  app.heroIndex = (app.heroIndex + 1) % app.heroItems.length;
  renderHeroSlide();
});
$("heroPlayBtn").addEventListener("click", () => {
  if (app.heroItems[app.heroIndex]) openDetailModal(app.heroItems[app.heroIndex]);
});
$("heroWatchBtn").addEventListener("click", async () => {
  const it = app.heroItems[app.heroIndex];
  if (!it) return;
  await toggleWatchedItem(it);
  renderHeroSlide();
});

async function loadHomeCatalog() {
  const [tm, ts, pm] = await Promise.all([
    apiFetch("/v1/catalog/browse?type=movie&catalog=trending&lang=" + app.lang),
    apiFetch("/v1/catalog/browse?type=series&catalog=trending&lang=" + app.lang),
    apiFetch("/v1/catalog/browse?type=movie&catalog=popular&lang=" + app.lang),
  ]);
  const movies = (tm.ok && tm.data.items) || [];
  const shows = (ts.ok && ts.data.items) || [];
  const pop = (pm.ok && pm.data.items) || [];

  renderShelf("trendingMoviesShelf", movies.slice(0, 16));
  renderShelf("trendingShowsShelf", shows.slice(0, 16));
  renderShelf("popularMoviesShelf", pop.slice(0, 16));

  const heroMix = [];
  for (let i = 0; i < 4; i++) {
    if (movies[i]) heroMix.push(movies[i]);
    if (shows[i]) heroMix.push(shows[i]);
  }
  app.heroItems = heroMix.slice(0, 7);
  app.heroIndex = 0;
  renderHeroSlide();
  clearInterval(app.heroTimer);
  if (app.heroItems.length > 1) {
    app.heroTimer = setInterval(() => {
      if (app.activeTab === "home" && $("detailModal").classList.contains("hidden")) {
        app.heroIndex = (app.heroIndex + 1) % app.heroItems.length;
        renderHeroSlide();
      }
    }, 7500);
  }
}

function renderFilterPills() {
  const draw = (hostId, list, activeId, onPick) => {
    const host = $(hostId);
    if (!host) return;
    host.innerHTML = "";
    for (const f of list) {
      const b = document.createElement("button");
      b.type = "button";
      b.className = "filter-pill" + (f.id === activeId ? " active" : "");
      b.textContent = app.lang === "fr" ? f.fr : f.en;
      b.addEventListener("click", () => onPick(f.id));
      host.appendChild(b);
    }
  };
  draw("movieFilterPills", MOVIE_FILTERS, app.movieFilter, (id) => { app.movieFilter = id; renderFilterPills(); loadBrowseGrid("movie"); });
  draw("showFilterPills", SHOW_FILTERS, app.showFilter, (id) => { app.showFilter = id; renderFilterPills(); loadBrowseGrid("series"); });
}

async function loadBrowseGrid(type) {
  const filter = type === "series" ? app.showFilter : app.movieFilter;
  const host = $(type === "series" ? "showsGrid" : "moviesGrid");
  host.innerHTML = '<div style="color:var(--muted);font-size:13px;">Loading…</div>';
  let url = "/v1/catalog/browse?type=" + type + "&lang=" + app.lang;
  if (filter.startsWith("genre:")) url += "&catalog=popular&genre=" + filter.slice(6);
  else url += "&catalog=" + filter;
  const res = await apiFetch(url);
  renderShelf(type === "series" ? "showsGrid" : "moviesGrid", (res.ok && res.data.items) || []);
}

// ── Library & Watched Sync ──────────────────────────────────────────────────
async function toggleWatchedItem(item) {
  const id = String(item.id || item.imdbId || "");
  if (!id) return;
  const watched = Array.isArray(app.profileState.watched) ? app.profileState.watched.slice() : [];
  const watchedIds = new Set(Array.isArray(app.profileState.watchedIds) ? app.profileState.watchedIds.map(String) : []);
  if (isItemWatched(item)) {
    app.profileState.watched = watched.filter((x) => String(x.id || x) !== id && (!item.imdbId || String(x.imdbId || x) !== item.imdbId));
    watchedIds.delete(id);
    if (item.imdbId) watchedIds.delete(String(item.imdbId));
  } else {
    watched.unshift({ id, imdbId: item.imdbId || "", type: item.type || "movie", title: item.title || "Untitled", posterUrl: item.posterUrl || "", backdropUrl: item.backdropUrl || "", year: item.year || "" });
    watchedIds.add(id);
    if (item.imdbId) watchedIds.add(String(item.imdbId));
    app.profileState.watched = watched.slice(0, 200);
  }
  app.profileState.watchedIds = Array.from(watchedIds);
  await saveCloudProfileState();
  if (app.activeTab === "library") renderLibraryGrid();
}

function renderLibraryGrid() {
  const prog = Array.isArray(app.profileState.progress) ? app.profileState.progress : [];
  const watched = Array.isArray(app.profileState.watched) ? app.profileState.watched : [];
  let items = [];
  if (app.libraryFilter === "watching" || app.libraryFilter === "all") {
    items = items.concat(prog.map((p) => ({
      id: p.canonicalId || p.id || "", title: p.title || "Untitled", type: p.type || "movie",
      posterUrl: p.posterUrl || "", backdropUrl: p.backdropUrl || "", year: p.year || "",
      positionMs: p.positionMs || 0, durationMs: p.durationMs || 0,
    })));
  }
  if (app.libraryFilter === "watched" || app.libraryFilter === "all") {
    for (const w of watched) {
      if (w && typeof w === "object" && !items.some((x) => x.id === w.id)) items.push(w);
    }
  }
  $("libraryEmpty").classList.toggle("hidden", items.length > 0);
  renderShelf("libraryGrid", items);
}

document.querySelectorAll("[data-lib-filter]").forEach((b) => {
  b.addEventListener("click", () => {
    app.libraryFilter = b.getAttribute("data-lib-filter") || "all";
    document.querySelectorAll("[data-lib-filter]").forEach((x) => x.classList.toggle("active", x === b));
    renderLibraryGrid();
  });
});

$("librarySyncBtn").addEventListener("click", async () => {
  await hydrateSessionAndEnter();
  switchTab("library");
});

// ── Search ──────────────────────────────────────────────────────────────────
$("searchForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const q = $("searchInput").value.trim();
  if (!q) return;
  $("searchStatus").textContent = app.lang === "fr" ? "Recherche…" : "Searching…";
  const res = await apiFetch("/v1/catalog/browse?catalog=search&q=" + encodeURIComponent(q) + "&lang=" + app.lang);
  const items = (res.ok && res.data.items) || [];
  $("searchStatus").textContent = items.length + (app.lang === "fr" ? " résultats" : " results");
  renderShelf("searchGrid", items);
});

// ── Detail Modal & Stream Player ────────────────────────────────────────────
async function openDetailModal(item) {
  app.activeModalItem = Object.assign({}, item);
  app.activeModalMeta = null;
  $("modalHero").style.backgroundImage = item.backdropUrl ? "url(" + item.backdropUrl + ")" : (item.posterUrl ? "url(" + item.posterUrl + ")" : "none");
  $("modalTitle").textContent = item.title || "Andromeda";
  $("modalMeta").textContent = [item.year, item.rating ? "★ " + item.rating : ""].filter(Boolean).join(" · ");
  $("modalOverview").textContent = item.overview || "";
  $("modalWatchedBtn").textContent = isItemWatched(item) ? t("watchedDoneBtn") : t("markWatchedBtn");
  $("modalStreamsList").innerHTML = "";
  $("modalPlayerWrap").classList.add("hidden");
  $("modalVideo").pause();
  $("modalVideo").removeAttribute("src");
  hideMsg($("modalStreamStatus"));
  $("modalEpisodeBar").classList.add("hidden");
  $("detailModal").classList.remove("hidden");

  if (item.id) {
    const res = await apiFetch("/v1/catalog/meta?type=" + (item.type === "series" ? "series" : "movie") + "&id=" + encodeURIComponent(item.id) + "&lang=" + app.lang);
    if (res.ok && res.data.meta) {
      const m = res.data.meta;
      app.activeModalMeta = m;
      if (m.imdbId) app.activeModalItem.imdbId = m.imdbId;
      if (m.backdropUrl) $("modalHero").style.backgroundImage = "url(" + m.backdropUrl + ")";
      if (m.overview) $("modalOverview").textContent = m.overview;
      const metaBits = [item.year, m.runtime, m.rating ? "★ " + m.rating : "", (m.genres || []).slice(0, 3).join(", ")].filter(Boolean);
      $("modalMeta").textContent = metaBits.join(" · ");
      if (item.type === "series" && Array.isArray(m.seasons) && m.seasons.length > 0) {
        const sSel = $("modalSeasonSelect");
        sSel.innerHTML = "";
        for (const s of m.seasons) {
          const opt = document.createElement("option");
          opt.value = String(s.season);
          opt.textContent = s.name || ("Season " + s.season);
          opt.dataset.count = String(s.episodeCount || 12);
          sSel.appendChild(opt);
        }
        populateEpisodes();
        $("modalEpisodeBar").classList.remove("hidden");
      }
    }
  }
}

function populateEpisodes() {
  const sSel = $("modalSeasonSelect");
  const eSel = $("modalEpisodeSelect");
  const opt = sSel.options[sSel.selectedIndex];
  const cnt = Math.max(1, Math.min(40, Number(opt && opt.dataset.count) || 12));
  eSel.innerHTML = "";
  for (let i = 1; i <= cnt; i++) {
    const o = document.createElement("option");
    o.value = String(i);
    o.textContent = "Episode " + i;
    eSel.appendChild(o);
  }
}
$("modalSeasonSelect").addEventListener("change", populateEpisodes);

$("modalWatchedBtn").addEventListener("click", async () => {
  if (!app.activeModalItem) return;
  await toggleWatchedItem(app.activeModalItem);
  $("modalWatchedBtn").textContent = isItemWatched(app.activeModalItem) ? t("watchedDoneBtn") : t("markWatchedBtn");
});

$("modalFindStreamsBtn").addEventListener("click", async () => {
  const it = app.activeModalItem;
  if (!it) return;
  const imdbId = it.imdbId || (app.activeModalMeta && app.activeModalMeta.imdbId) || (String(it.id || "").startsWith("tt") ? it.id : "");
  if (!imdbId) {
    showMsg($("modalStreamStatus"), "IMDb ID could not be resolved for this title yet.", "err");
    return;
  }
  showMsg($("modalStreamStatus"), app.lang === "fr" ? "Recherche des serveurs TorBox…" : "Finding cached TorBox servers…", "info");
  const isSeries = it.type === "series";
  const s = isSeries ? ($("modalSeasonSelect").value || "1") : "1";
  const ep = isSeries ? ($("modalEpisodeSelect").value || "1") : "1";
  const res = await apiFetch("/v1/catalog/streams?type=" + (isSeries ? "series" : "movie") + "&imdbId=" + encodeURIComponent(imdbId) + "&season=" + s + "&episode=" + ep);
  if (!res.ok) {
    showMsg($("modalStreamStatus"), res.data.error || "Unable to fetch streams.", "err");
    return;
  }
  const streams = res.data.streams || [];
  if (!streams.length) {
    showMsg($("modalStreamStatus"), app.lang === "fr" ? "Aucun flux trouvé sur TorBox pour ce titre." : "No cached TorBox streams found for this title.", "err");
    return;
  }
  hideMsg($("modalStreamStatus"));
  const list = $("modalStreamsList");
  list.innerHTML = "";
  streams.forEach((st, idx) => {
    const b = document.createElement("button");
    b.type = "button";
    b.className = "stream-btn" + (idx === 0 ? " active" : "");
    b.innerHTML = '<span>' + esc(st.label) + '</span><span class="badge b-option">' + esc(st.quality) + '</span>';
    b.addEventListener("click", () => {
      list.querySelectorAll(".stream-btn").forEach((x) => x.classList.remove("active"));
      b.classList.add("active");
      startWebPlayback(st.url, it);
    });
    list.appendChild(b);
  });
  startWebPlayback(streams[0].url, it);
});

function startWebPlayback(streamUrl, item) {
  const wrap = $("modalPlayerWrap");
  const video = $("modalVideo");
  wrap.classList.remove("hidden");
  video.src = streamUrl;
  video.play().catch(() => {});
  // Save to Currently Watching in Andromeda Cloud
  const prog = Array.isArray(app.profileState.progress) ? app.profileState.progress.slice() : [];
  const key = item.imdbId || item.id || item.title;
  const filtered = prog.filter((p) => (p.canonicalId || p.id) !== key);
  filtered.unshift({
    canonicalId: key, id: item.id || key, imdbId: item.imdbId || "", type: item.type || "movie",
    title: item.title || "Untitled", posterUrl: item.posterUrl || "", backdropUrl: item.backdropUrl || "",
    year: item.year || "", positionMs: 15000, durationMs: 3600000,
  });
  app.profileState.progress = filtered.slice(0, 30);
  renderCurrentlyWatching();
  saveCloudProfileState();
}

function closeDetailModal() {
  $("modalVideo").pause();
  $("modalVideo").removeAttribute("src");
  $("detailModal").classList.add("hidden");
}
$("modalCloseBtn").addEventListener("click", closeDetailModal);
$("detailModal").addEventListener("click", (e) => { if (e.target === $("detailModal")) closeDetailModal(); });

// ── Settings Actions (Profile, Preferences, Updates) ────────────────────────
$("saveProfileBtn").addEventListener("click", async () => {
  const nextName = $("profileNameInput").value.trim();
  if (app.role === "admin" && nextName) {
    if (!app.user) app.user = {};
    app.user.username = nextName;
  }
  const ok = await saveCloudProfileState(app.role === "admin" && nextName ? { username: nextName } : {});
  syncProfileChrome();
  showMsg($("profileSaveMsg"), ok ? "Profile synced to Andromeda Cloud." : "Could not sync profile.", ok ? "ok" : "err");
});
$("pullCloudBtn").addEventListener("click", async () => {
  await hydrateSessionAndEnter();
  switchTab("settings");
  switchSettingsTab("profile");
  showMsg($("profileSaveMsg"), "Pulled latest state from Andromeda Cloud.", "ok");
});

async function persistQuickPrefs() {
  app.profileState.preferences = Object.assign({}, app.profileState.preferences || {}, {
    includeAnime: $("prefAnimeToggle").checked,
    includeDocumentaries: $("prefDocsToggle").checked,
    subtitleLanguage: $("prefSubLangSelect").value,
    autoPlayNext: $("prefAutoNextToggle").checked,
    uiLanguage: app.lang,
  });
  return saveCloudProfileState();
}
$("prefAnimeToggle").addEventListener("change", persistQuickPrefs);
$("prefDocsToggle").addEventListener("change", persistQuickPrefs);
$("savePlaybackBtn").addEventListener("click", async () => {
  const ok = await persistQuickPrefs();
  showMsg($("playbackSaveMsg"), ok ? "Playback preferences saved to cloud." : "Failed to save preferences.", ok ? "ok" : "err");
});

async function renderLatestReleaseInfo() {
  try {
    const resp = await fetch("/releases/latest.json", { cache: "no-store" });
    if (!resp.ok) return;
    const rel = await resp.json();
    $("relVersionTitle").textContent = "Andromeda v" + rel.version + " (Build " + rel.versionCode + ")";
    $("relDateSub").textContent = (rel.pub_date || "").slice(0, 10);
    const list = $("relChanges");
    list.innerHTML = "";
    const dictCat = (I18N[app.lang] && I18N[app.lang].cat) || I18N.en.cat;
    for (const c of (rel.changes || [])) {
      const cat = c.category || "fix";
      const row = document.createElement("div");
      row.className = "change-row";
      row.innerHTML = '<span class="badge b-' + esc(cat) + '">' + esc(dictCat[cat] || cat) + '</span><span>' + esc((app.lang === "fr" && c.fr) ? c.fr : (c.en || "")) + '</span>';
      list.appendChild(row);
    }
  } catch {}
}
$("checkUpdatesBtn").addEventListener("click", renderLatestReleaseInfo);

// ── Admin Console (Full Parity with Mac & TV Settings > Admin) ──────────────
async function copyTextSafe(txt) {
  try { await navigator.clipboard.writeText(txt); } catch {}
}

async function loadAdminOverview() {
  if (app.role !== "admin") return;
  const res = await apiFetch("/v1/admin/overview");
  if (!res.ok) return;
  app.adminOverview = res.data;
  const d = res.data;

  // Pending count badge
  const pending = d.pendingRequests || [];
  $("adminPendingCountPill").textContent = String(pending.length);
  $("adminPendingCountPill").classList.toggle("hidden", pending.length === 0);

  // Vault status indicators
  $("adminTorboxInput").placeholder = d.hasTorboxKey ? "**************** (Saved — enter new to replace)" : "Paste TorBox API key";
  $("adminTmdbInput").placeholder = d.hasTmdbKey ? "**************** (Saved — enter new to replace)" : "Optional TMDB v3 API key / Read Token";
  $("routeDirectBtn").className = "btn btn-sm " + (d.streamRoutingMode === "direct" ? "btn-primary" : "btn-secondary");
  $("routeProxiedBtn").className = "btn btn-sm " + (d.streamRoutingMode === "proxied" ? "btn-primary" : "btn-secondary");

  // Pending Requests
  const pHost = $("adminPendingList");
  pHost.innerHTML = "";
  if (!pending.length) {
    pHost.innerHTML = '<div style="font-size:13px;color:var(--muted);">No pending code requests right now.</div>';
  } else {
    for (const r of pending) {
      const box = document.createElement("div");
      box.className = "admin-item";
      box.innerHTML =
        '<div class="admin-item-head">' +
          '<strong>' + esc(r.requesterName) + '</strong>' +
          '<span class="badge ' + (r.requestType === "returning" ? "b-option" : "b-feature") + '">' + (r.requestType === "returning" ? "Returning" : "New Viewer") + '</span>' +
        '</div>' +
        '<div style="font-size:12.5px;color:var(--muted);">' + esc([r.deviceName, r.note].filter(Boolean).join(" · ")) + '</div>';
      const actions = document.createElement("div");
      actions.className = "btn-row";
      const okBtn = document.createElement("button");
      okBtn.type = "button";
      okBtn.className = "btn btn-emerald btn-sm";
      okBtn.textContent = "Accept & Generate Code";
      okBtn.addEventListener("click", async () => {
        const aRes = await apiFetch("/v1/admin/requests/" + encodeURIComponent(r.id) + "/approve", { method: "POST", body: "{}" });
        if (aRes.ok) {
          showMsg($("adminBannerMsg"), "Approved " + r.requesterName + "! One-time code: " + aRes.data.code, "ok");
          await copyTextSafe(aRes.data.code);
          loadAdminOverview();
        }
      });
      const noBtn = document.createElement("button");
      noBtn.type = "button";
      noBtn.className = "btn btn-danger btn-sm";
      noBtn.textContent = "Decline";
      noBtn.addEventListener("click", async () => {
        await apiFetch("/v1/admin/requests/" + encodeURIComponent(r.id) + "/decline", { method: "POST", body: "{}" });
        loadAdminOverview();
      });
      actions.appendChild(okBtn);
      actions.appendChild(noBtn);
      box.appendChild(actions);
      pHost.appendChild(box);
    }
  }

  // Managed Accounts
  const uHost = $("adminUsersList");
  uHost.innerHTML = "";
  const users = d.users || [];
  if (!users.length) {
    uHost.innerHTML = '<div style="font-size:13px;color:var(--muted);">No managed viewers yet. Create one above!</div>';
  } else {
    for (const u of users) {
      const box = document.createElement("div");
      box.className = "admin-item";
      const statusCls = u.status === "revoked" ? "b-fix" : (u.lastRedeemedAt ? "b-performance" : "b-ui");
      const statusLbl = u.status === "revoked" ? "Revoked" : (u.lastRedeemedAt ? "Active" : "Pending Sign-In");
      box.innerHTML =
        '<div class="admin-item-head">' +
          '<div style="display:flex;align-items:center;gap:8px;"><span class="avatar-dot" style="background:' + esc(u.avatarColorHex || "#8AB4F8") + '">' + esc((u.username || "?").slice(0, 1).toUpperCase()) + '</span><strong>' + esc(u.username) + '</strong></div>' +
          '<span class="badge ' + statusCls + '">' + statusLbl + '</span>' +
        '</div>' +
        (u.activeCode ? '<div><span class="code-pill">' + esc(u.activeCode) + '</span></div>' : '');

      const actions = document.createElement("div");
      actions.className = "btn-row";
      if (u.activeCode) {
        const cp = document.createElement("button");
        cp.type = "button"; cp.className = "btn btn-secondary btn-sm"; cp.textContent = "Copy Code";
        cp.addEventListener("click", async () => { await copyTextSafe(u.activeCode); cp.textContent = "Copied!"; setTimeout(() => cp.textContent = "Copy Code", 1400); });
        actions.appendChild(cp);

        const sms = document.createElement("a");
        sms.className = "btn btn-secondary btn-sm";
        sms.textContent = "Text Code";
        sms.href = "sms:?&body=" + encodeURIComponent("Your Andromeda one-time code: " + u.activeCode + " — Open https://andromeda-cloud.andromeda-cinema.workers.dev");
        actions.appendChild(sms);
      }
      const gen = document.createElement("button");
      gen.type = "button"; gen.className = "btn btn-secondary btn-sm"; gen.textContent = "New Code";
      gen.addEventListener("click", async () => {
        const gRes = await apiFetch("/v1/admin/users/" + encodeURIComponent(u.id) + "/generate-code", { method: "POST", body: "{}" });
        if (gRes.ok) { showMsg($("adminBannerMsg"), "New code for " + u.username + ": " + gRes.data.code, "ok"); loadAdminOverview(); }
      });
      actions.appendChild(gen);

      const rev = document.createElement("button");
      rev.type = "button"; rev.className = "btn btn-secondary btn-sm";
      rev.textContent = u.status === "revoked" ? "Restore" : "Revoke";
      rev.addEventListener("click", async () => {
        await apiFetch("/v1/admin/users/" + encodeURIComponent(u.id) + "/" + (u.status === "revoked" ? "restore" : "revoke"), { method: "POST", body: "{}" });
        loadAdminOverview();
      });
      actions.appendChild(rev);

      const del = document.createElement("button");
      del.type = "button"; del.className = "btn btn-danger btn-sm"; del.textContent = "Delete";
      del.addEventListener("click", async () => {
        if (!confirm("Delete viewer " + u.username + "?")) return;
        await apiFetch("/v1/admin/users/" + encodeURIComponent(u.id), { method: "DELETE" });
        loadAdminOverview();
      });
      actions.appendChild(del);

      box.appendChild(actions);
      uHost.appendChild(box);
    }
  }
}

$("adminRefreshBtn").addEventListener("click", loadAdminOverview);
$("adminTestPushBtn").addEventListener("click", async () => {
  const res = await apiFetch("/v1/admin/notifications/test", { method: "POST", body: "{}" });
  showMsg($("adminBannerMsg"), res.ok ? "Test alert dispatched to paired phone(s)!" : (res.data.error || "Could not send test push."), res.ok ? "ok" : "err");
});
$("adminCreateUserForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const username = $("adminNewUserInput").value.trim();
  if (!username) return;
  const res = await apiFetch("/v1/admin/users", { method: "POST", body: JSON.stringify({ username }) });
  if (res.ok) {
    $("adminNewUserInput").value = "";
    showMsg($("adminBannerMsg"), "Created " + username + "! One-time code: " + res.data.code, "ok");
    await copyTextSafe(res.data.code);
    loadAdminOverview();
  } else {
    showMsg($("adminBannerMsg"), res.data.error || "Could not create user.", "err");
  }
});
$("adminTorboxForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const apiKey = $("adminTorboxInput").value.trim();
  if (!apiKey) return;
  const res = await apiFetch("/v1/admin/torbox-key", { method: "POST", body: JSON.stringify({ apiKey }) });
  $("adminTorboxInput").value = "";
  showMsg($("adminBannerMsg"), res.ok ? "TorBox API key encrypted and saved in vault." : (res.data.error || "Save failed."), res.ok ? "ok" : "err");
  loadAdminOverview();
});
$("adminTmdbForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const apiKey = $("adminTmdbInput").value.trim();
  const res = await apiFetch("/v1/admin/tmdb-key", { method: "POST", body: JSON.stringify({ apiKey }) });
  $("adminTmdbInput").value = "";
  showMsg($("adminBannerMsg"), res.ok ? "TMDB key updated." : (res.data.error || "Save failed."), res.ok ? "ok" : "err");
  loadAdminOverview();
});
$("routeDirectBtn").addEventListener("click", async () => {
  await apiFetch("/v1/admin/stream-routing", { method: "PUT", body: JSON.stringify({ mode: "direct" }) });
  loadAdminOverview();
});
$("routeProxiedBtn").addEventListener("click", async () => {
  await apiFetch("/v1/admin/stream-routing", { method: "PUT", body: JSON.stringify({ mode: "proxied" }) });
  loadAdminOverview();
});
$("adminSyncImdbBtn").addEventListener("click", async () => {
  showMsg($("adminBannerMsg"), "Syncing IMDb ratings…", "info");
  const res = await apiFetch("/v1/admin/imdb-ratings/sync", { method: "POST", body: "{}" });
  showMsg($("adminBannerMsg"), res.ok ? "IMDb ratings sync complete." : (res.data.error || "Sync failed."), res.ok ? "ok" : "err");
});

// Hide install tip when running standalone
if (window.matchMedia("(display-mode: standalone)").matches || window.navigator.standalone === true) {
  $("authPwaTip").classList.add("hidden");
}

// Register network-first Service Worker
if ("serviceWorker" in navigator) {
  window.addEventListener("load", () => {
    navigator.serviceWorker.register("/sw.js", { scope: "/" }).then((reg) => {
      document.addEventListener("visibilitychange", () => {
        if (document.visibilityState === "visible") reg.update().catch(() => {});
      });
    }).catch(() => {});
  });
  let refreshing = false;
  navigator.serviceWorker.addEventListener("controllerchange", () => {
    if (refreshing) return;
    refreshing = true;
    window.location.reload();
  });
}

applyLanguage();
hydrateSessionAndEnter();
</script>
</body>
</html>`;
}
