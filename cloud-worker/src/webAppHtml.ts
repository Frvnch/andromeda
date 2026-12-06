/**
 * Andromeda Hosted Web App & Full PWA (iOS "Add to Home Screen", iPadOS, and Mac Safari "Add to Dock").
 *
 * Serves:
 * - GET /                     -> Andromeda responsive dark cinema PWA with Apple standalone meta tags & safe-area insets
 * - GET /manifest.webmanifest -> Standard Web App Manifest with non-transparent Concept 1 192x192 & 512x512 icons
 * - GET /sw.js                -> Lightweight network-first Service Worker picking up fresh deployments automatically
 * - GET /icons/apple-touch-icon-180.png, /icons/icon-192.png, /icons/icon-512.png
 */

export const PWA_CACHE_VERSION = "andromeda-pwa-v1.0.0";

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
        {
          src: "/icons/icon-192.png",
          sizes: "192x192",
          type: "image/png",
          purpose: "any",
        },
        {
          src: "/icons/icon-192.png",
          sizes: "192x192",
          type: "image/png",
          purpose: "maskable",
        },
        {
          src: "/icons/icon-512.png",
          sizes: "512x512",
          type: "image/png",
          purpose: "any",
        },
        {
          src: "/icons/icon-512.png",
          sizes: "512x512",
          type: "image/png",
          purpose: "maskable",
        },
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

  // Always bypass cache for live APIs and release manifests
  if (url.pathname.startsWith("/v1/") || url.pathname.startsWith("/releases/") || url.pathname.startsWith("/admin/")) {
    return;
  }

  // Network-first for HTML navigations so fresh web deployments appear immediately on refresh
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

  // Cache-first with background refresh for static PWA icons & manifest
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
    --surface: #11131c;
    --surface-2: #171a26;
    --border: rgba(255, 255, 255, 0.11);
    --text: #f5f7fc;
    --muted: #9aa4ba;
    --accent: #8ab4f8;
    --safe-top: env(safe-area-inset-top, 0px);
    --safe-bottom: env(safe-area-inset-bottom, 0px);
    --safe-left: env(safe-area-inset-left, 0px);
    --safe-right: env(safe-area-inset-right, 0px);
  }
  * {
    box-sizing: border-box;
    -webkit-tap-highlight-color: transparent;
  }
  html, body {
    margin: 0;
    padding: 0;
    min-height: 100%;
    background: var(--bg);
    color: var(--text);
    font-family: -apple-system, BlinkMacSystemFont, "SF Pro Display", "Segoe UI", Roboto, sans-serif;
    -webkit-font-smoothing: antialiased;
    overscroll-behavior-y: none;
    touch-action: manipulation;
  }
  /* Never show TV-style focus rings on touch interaction; keep clean keyboard focus-visible only */
  button:focus, a:focus, input:focus, [tabindex]:focus { outline: none; }
  button:focus-visible, a:focus-visible, input:focus-visible {
    outline: 2px solid var(--accent);
    outline-offset: 2px;
  }

  /* Top Navigation Bar respecting iPhone Notch / Dynamic Island safe-area-inset-top */
  .topbar {
    position: sticky;
    top: 0;
    z-index: 40;
    background: rgba(6, 7, 11, 0.86);
    backdrop-filter: blur(20px);
    -webkit-backdrop-filter: blur(20px);
    border-bottom: 1px solid var(--border);
    padding: calc(var(--safe-top) + 10px) calc(var(--safe-right) + 16px) 10px calc(var(--safe-left) + 16px);
  }
  .topbar-inner {
    max-width: 1180px;
    margin: 0 auto;
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
  }
  .brand {
    display: flex;
    align-items: center;
    gap: 10px;
    text-decoration: none;
    color: var(--text);
  }
  .brand img {
    width: 32px;
    height: 32px;
    border-radius: 8px;
    display: block;
  }
  .brand-name {
    font-size: 18px;
    font-weight: 800;
    letter-spacing: -0.3px;
  }
  .nav-pills {
    display: flex;
    align-items: center;
    gap: 6px;
    background: rgba(255, 255, 255, 0.05);
    border: 1px solid rgba(255, 255, 255, 0.08);
    border-radius: 999px;
    padding: 4px;
  }
  .nav-pill {
    border: 0;
    background: transparent;
    color: var(--muted);
    font-size: 13.5px;
    font-weight: 600;
    padding: 8px 14px;
    min-height: 36px;
    border-radius: 999px;
    cursor: pointer;
    transition: background 150ms ease, color 150ms ease;
  }
  .nav-pill.active {
    background: #f5f7fc;
    color: #06070b;
  }
  .top-actions {
    display: flex;
    align-items: center;
    gap: 8px;
  }
  .icon-btn {
    border: 1px solid var(--border);
    background: rgba(255, 255, 255, 0.06);
    color: var(--text);
    border-radius: 999px;
    min-height: 36px;
    padding: 0 12px;
    font-size: 12.5px;
    font-weight: 700;
    cursor: pointer;
  }

  /* Main content respecting all safe-area insets + bottom tab clearance on touch devices */
  main {
    max-width: 1180px;
    margin: 0 auto;
    padding: 20px calc(var(--safe-right) + 16px) calc(var(--safe-bottom) + 92px) calc(var(--safe-left) + 16px);
    display: flex;
    flex-direction: column;
    gap: 24px;
  }

  /* Hero Showcase */
  .hero {
    position: relative;
    border-radius: 22px;
    overflow: hidden;
    border: 1px solid var(--border);
    background: radial-gradient(circle at 20% 0%, #1b2240 0%, #0b0d15 62%);
    min-height: 280px;
    display: flex;
    align-items: flex-end;
    padding: 26px;
  }
  .hero-backdrop {
    position: absolute;
    inset: 0;
    background-size: cover;
    background-position: center 22%;
    opacity: 0.42;
    pointer-events: none;
  }
  .hero-scrim {
    position: absolute;
    inset: 0;
    background: linear-gradient(180deg, rgba(6,7,11,0.18) 0%, rgba(6,7,11,0.92) 86%);
    pointer-events: none;
  }
  .hero-content {
    position: relative;
    z-index: 2;
    max-width: 660px;
    display: flex;
    flex-direction: column;
    gap: 10px;
  }
  .eyebrow {
    font-size: 11px;
    font-weight: 800;
    letter-spacing: 1.2px;
    text-transform: uppercase;
    color: var(--accent);
  }
  .hero h1 {
    margin: 0;
    font-size: clamp(24px, 4vw, 38px);
    line-height: 1.1;
    letter-spacing: -0.5px;
  }
  .hero p {
    margin: 0;
    font-size: 14.5px;
    line-height: 1.5;
    color: #cfd6e6;
  }
  .btn-row {
    display: flex;
    flex-wrap: wrap;
    gap: 10px;
    margin-top: 6px;
  }
  .btn {
    border: 0;
    border-radius: 13px;
    min-height: 44px;
    padding: 0 18px;
    font-size: 14px;
    font-weight: 700;
    cursor: pointer;
    text-decoration: none;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    gap: 8px;
  }
  .btn-primary { background: #f5f7fc; color: #06070b; }
  .btn-secondary { background: rgba(255,255,255,0.10); color: #fff; border: 1px solid rgba(255,255,255,0.14); }
  .btn-accent { background: rgba(138,180,248,0.18); color: #bfdbfe; border: 1px solid rgba(138,180,248,0.38); }

  /* Horizontal Touch Shelves */
  .section-head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    margin-bottom: 12px;
  }
  .section-head h2 {
    margin: 0;
    font-size: 18px;
    font-weight: 700;
    letter-spacing: -0.2px;
  }
  .shelf {
    display: flex;
    gap: 12px;
    overflow-x: auto;
    padding-bottom: 8px;
    -webkit-overflow-scrolling: touch;
    scroll-snap-type: x proximity;
    scrollbar-width: none;
  }
  .shelf::-webkit-scrollbar { display: none; }
  .poster-card {
    flex: 0 0 138px;
    scroll-snap-align: start;
    background: var(--surface);
    border: 1px solid var(--border);
    border-radius: 14px;
    overflow: hidden;
    cursor: pointer;
    text-align: left;
    padding: 0;
    color: var(--text);
  }
  .poster-card img {
    width: 100%;
    aspect-ratio: 2 / 3;
    object-fit: cover;
    display: block;
    background: #141824;
  }
  .poster-meta {
    padding: 9px 10px 10px;
  }
  .poster-title {
    font-size: 13px;
    font-weight: 700;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  .poster-sub {
    font-size: 11.5px;
    color: var(--muted);
    margin-top: 2px;
  }

  /* Cards & Release Panel */
  .card {
    background: var(--surface);
    border: 1px solid var(--border);
    border-radius: 20px;
    padding: 20px;
  }
  .card h3 { margin: 0 0 6px; font-size: 17px; }
  .card p { margin: 0 0 12px; font-size: 13.5px; color: var(--muted); line-height: 1.5; }
  .search-bar {
    display: flex;
    gap: 10px;
  }
  .input {
    width: 100%;
    min-height: 44px;
    border-radius: 13px;
    border: 1px solid rgba(255,255,255,0.16);
    background: #0a0c12;
    color: #fff;
    padding: 0 14px;
    font-size: 15px;
  }
  .changelog-list {
    display: flex;
    flex-direction: column;
    gap: 8px;
    margin: 12px 0 16px;
  }
  .change-row {
    display: flex;
    align-items: flex-start;
    gap: 10px;
    padding: 10px 12px;
    border-radius: 12px;
    background: rgba(255,255,255,0.04);
    border: 1px solid rgba(255,255,255,0.06);
    font-size: 13.5px;
    line-height: 1.45;
  }
  .badge {
    flex: 0 0 auto;
    min-width: 98px;
    text-align: center;
    border-radius: 999px;
    padding: 3px 9px;
    font-size: 11px;
    font-weight: 800;
  }
  .b-feature { background: rgba(139,92,246,0.18); border: 1px solid rgba(167,139,250,0.45); color: #d8b4fe; }
  .b-option { background: rgba(14,165,233,0.18); border: 1px solid rgba(56,189,248,0.45); color: #7dd3fc; }
  .b-performance { background: rgba(16,185,129,0.18); border: 1px solid rgba(52,211,153,0.45); color: #6ee7b7; }
  .b-ui { background: rgba(245,158,11,0.18); border: 1px solid rgba(251,191,36,0.45); color: #fde68a; }
  .b-fix { background: rgba(244,63,94,0.18); border: 1px solid rgba(251,113,133,0.45); color: #fda4af; }

  .install-steps {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
    gap: 10px;
    margin-top: 10px;
  }
  .step-box {
    background: rgba(255,255,255,0.04);
    border: 1px solid rgba(255,255,255,0.08);
    border-radius: 14px;
    padding: 13px;
    font-size: 13px;
    line-height: 1.45;
    color: #d6dceb;
  }
  .step-box b { color: #fff; }

  /* Full-screen touch Details & Player Modal respecting safe areas */
  .modal-overlay {
    position: fixed;
    inset: 0;
    z-index: 80;
    background: rgba(4, 5, 9, 0.88);
    display: flex;
    align-items: center;
    justify-content: center;
    padding: calc(var(--safe-top) + 14px) calc(var(--safe-right) + 14px) calc(var(--safe-bottom) + 14px) calc(var(--safe-left) + 14px);
  }
  .modal-card {
    width: 100%;
    max-width: 680px;
    max-height: 100%;
    overflow-y: auto;
    -webkit-overflow-scrolling: touch;
    background: #0e1018;
    border: 1px solid rgba(255,255,255,0.14);
    border-radius: 22px;
  }
  .modal-hero {
    position: relative;
    height: 220px;
    background: #141824 center/cover no-repeat;
  }
  .modal-hero::after {
    content: "";
    position: absolute;
    inset: 0;
    background: linear-gradient(180deg, rgba(14,16,24,0.15) 0%, #0e1018 100%);
  }
  .modal-close {
    position: absolute;
    top: 12px;
    right: 12px;
    z-index: 4;
    width: 38px;
    height: 38px;
    border-radius: 999px;
    border: 1px solid rgba(255,255,255,0.2);
    background: rgba(6,7,11,0.72);
    color: #fff;
    font-size: 18px;
    cursor: pointer;
  }
  .modal-body {
    padding: 16px 20px calc(var(--safe-bottom) + 20px);
    display: flex;
    flex-direction: column;
    gap: 12px;
  }
  .player-wrap {
    border-radius: 14px;
    overflow: hidden;
    background: #000;
    padding-bottom: max(0px, var(--safe-bottom));
  }
  .player-wrap video {
    width: 100%;
    max-height: 56vh;
    display: block;
    background: #000;
  }

  /* Touch-first Bottom Tab Bar for iPhone / iPad */
  .bottom-nav {
    display: none;
    position: fixed;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 50;
    background: rgba(9, 10, 16, 0.92);
    backdrop-filter: blur(20px);
    -webkit-backdrop-filter: blur(20px);
    border-top: 1px solid var(--border);
    padding: 8px calc(var(--safe-right) + 12px) calc(var(--safe-bottom) + 8px) calc(var(--safe-left) + 12px);
    justify-content: space-around;
    gap: 6px;
  }
  .bottom-tab {
    flex: 1;
    border: 0;
    background: transparent;
    color: var(--muted);
    min-height: 44px;
    border-radius: 12px;
    font-size: 12px;
    font-weight: 700;
    cursor: pointer;
  }
  .bottom-tab.active {
    background: rgba(255,255,255,0.1);
    color: #fff;
  }

  .hidden { display: none !important; }
  .msg-ok { color: #6ee7b7; font-size: 13px; margin-top: 8px; }
  .msg-err { color: #fda4af; font-size: 13px; margin-top: 8px; }

  /* Hover transitions ONLY on true pointer devices (never stuck hover states on iOS touch) */
  @media (hover: hover) and (pointer: fine) {
    .poster-card { transition: transform 160ms ease, border-color 160ms ease; }
    .poster-card:hover { transform: translateY(-3px); border-color: rgba(255,255,255,0.28); }
    .btn:hover { filter: brightness(1.06); }
  }

  @media (max-width: 740px) {
    .nav-pills { display: none; }
    .bottom-nav { display: flex; }
    .hero { min-height: 240px; padding: 20px; }
    .poster-card { flex-basis: 126px; }
  }
</style>
</head>
<body>
<header class="topbar">
  <div class="topbar-inner">
    <a class="brand" href="#home" data-tab="home">
      <img src="/icons/icon-192.png" alt="Andromeda">
      <span class="brand-name">Andromeda</span>
    </a>
    <nav class="nav-pills" aria-label="Main navigation">
      <button class="nav-pill active" type="button" data-tab="home" data-i18n="navHome">Home</button>
      <button class="nav-pill" type="button" data-tab="search" data-i18n="navSearch">Search</button>
      <button class="nav-pill" type="button" data-tab="releases" data-i18n="navReleases">Downloads</button>
      <button class="nav-pill" type="button" data-tab="account" data-i18n="navAccount">Account</button>
    </nav>
    <div class="top-actions">
      <button id="langToggleBtn" class="icon-btn" type="button">EN / FR</button>
    </div>
  </div>
</header>

<main>
  <!-- HOME VIEW -->
  <section id="view-home">
    <div class="hero" id="heroBanner">
      <div class="hero-backdrop" id="heroBackdrop"></div>
      <div class="hero-scrim"></div>
      <div class="hero-content">
        <div class="eyebrow" id="heroEyebrow">ANDROMEDA PERSONAL CINEMA</div>
        <h1 id="heroTitle">Your Cinema, Everywhere</h1>
        <p id="heroOverview">Stream across Mac, Android TV, iPhone, and iPad with synced progress, Simkl tracking, and instant cloud updates.</p>
        <div class="btn-row">
          <button id="heroPrimaryBtn" class="btn btn-primary" type="button" data-tab="releases">Apps &amp; What's New</button>
          <button id="heroAccountBtn" class="btn btn-secondary" type="button" data-tab="account">Sign In with Code</button>
        </div>
      </div>
    </div>

    <div id="cwSection" class="hidden" style="margin-top:22px;">
      <div class="section-head"><h2 data-i18n="cwHeading">Currently Watching</h2></div>
      <div id="cwShelf" class="shelf"></div>
    </div>

    <div style="margin-top:22px;">
      <div class="section-head"><h2 data-i18n="trendingMovies">Trending Movies</h2></div>
      <div id="moviesShelf" class="shelf"></div>
    </div>

    <div style="margin-top:22px;">
      <div class="section-head"><h2 data-i18n="trendingShows">Trending TV Shows</h2></div>
      <div id="showsShelf" class="shelf"></div>
    </div>
  </section>

  <!-- SEARCH VIEW -->
  <section id="view-search" class="hidden">
    <div class="card">
      <h3 data-i18n="searchTitle">Search Andromeda</h3>
      <form id="searchForm" class="search-bar">
        <input id="searchInput" class="input" type="search" placeholder="Movies, TV shows..." autocomplete="off">
        <button class="btn btn-primary" type="submit" data-i18n="searchBtn">Search</button>
      </form>
      <div id="searchStatus" class="msg-ok hidden"></div>
      <div id="searchResults" class="shelf" style="margin-top:16px;flex-wrap:wrap;overflow:visible;"></div>
    </div>
  </section>

  <!-- RELEASES & PWA INSTALL VIEW -->
  <section id="view-releases" class="hidden">
    <div class="card">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:12px;flex-wrap:wrap;">
        <div>
          <div class="eyebrow" data-i18n="latestReleaseEyebrow">LATEST RELEASE</div>
          <h3 id="relVersionTitle">Andromeda</h3>
        </div>
        <span id="relSummaryPill" class="badge b-feature" style="padding:5px 12px;">Latest</span>
      </div>
      <div id="relChanges" class="changelog-list"></div>
      <div id="relDownloadBtns" class="btn-row"></div>
    </div>

    <div class="card" id="installGuideCard" style="margin-top:16px;">
      <div class="eyebrow" data-i18n="pwaGuideEyebrow">INSTALL AS APP</div>
      <h3 data-i18n="pwaGuideTitle">Add Andromeda to Home Screen or Dock</h3>
      <p data-i18n="pwaGuideDesc">Enjoy full-screen standalone mode on iPhone, iPad, and Mac Safari with zero App Store account needed.</p>
      <div class="install-steps">
        <div class="step-box"><b>iPhone &amp; iPad (Safari):</b> Tap the <b>Share</b> button, choose <b>Add to Home Screen</b>, then tap <b>Add</b>.</div>
        <div class="step-box"><b>Mac (Safari):</b> Click <b>File → Add to Dock…</b> in the menu bar to launch Andromeda as a standalone Mac web app.</div>
      </div>
    </div>
  </section>

  <!-- ACCOUNT VIEW -->
  <section id="view-account" class="hidden">
    <div class="card" id="signedOutCard">
      <div class="eyebrow">ANDROMEDA CLOUD</div>
      <h3 data-i18n="signInTitle">Sign In with One-Time Invite Code</h3>
      <p data-i18n="signInDesc">Enter the one-time access code from your Admin to sync your Continue Watching list and settings across devices.</p>
      <form id="redeemForm" style="display:flex;flex-direction:column;gap:10px;max-width:420px;">
        <input id="codeInput" class="input" type="text" placeholder="ANDR-XXXX-XXXX" autocomplete="off" autocapitalize="characters">
        <button class="btn btn-primary" type="submit" data-i18n="redeemBtn">Sign In</button>
      </form>
      <div id="redeemMsg" class="hidden"></div>
      <div style="margin-top:16px;">
        <a class="btn btn-secondary" href="/admin/phone">Admin Phone Push App →</a>
      </div>
    </div>

    <div class="card hidden" id="signedInCard">
      <div class="eyebrow">CONNECTED</div>
      <h3 id="accountUsername">Viewer</h3>
      <p id="accountMeta">Synced with Andromeda Cloud.</p>
      <div class="btn-row">
        <button id="syncNowBtn" class="btn btn-accent" type="button">Sync Cloud State</button>
        <button id="signOutBtn" class="btn btn-secondary" type="button">Sign Out</button>
      </div>
    </div>
  </section>
</main>

<!-- Bottom Touch Navigation for iPhone / iPad -->
<nav class="bottom-nav" aria-label="Mobile navigation">
  <button class="bottom-tab active" type="button" data-tab="home" data-i18n="navHome">Home</button>
  <button class="bottom-tab" type="button" data-tab="search" data-i18n="navSearch">Search</button>
  <button class="bottom-tab" type="button" data-tab="releases" data-i18n="navReleases">Downloads</button>
  <button class="bottom-tab" type="button" data-tab="account" data-i18n="navAccount">Account</button>
</nav>

<!-- Details & Safe-Area Video Modal -->
<div id="detailModal" class="modal-overlay hidden" role="dialog" aria-modal="true">
  <div class="modal-card">
    <div id="modalHero" class="modal-hero">
      <button id="modalCloseBtn" class="modal-close" type="button" aria-label="Close">✕</button>
    </div>
    <div class="modal-body">
      <h2 id="modalTitle" style="margin:0;font-size:22px;"></h2>
      <div id="modalMeta" style="font-size:13px;color:var(--muted);"></div>
      <p id="modalOverview" style="margin:0;font-size:14px;line-height:1.55;color:#dbe1f0;"></p>
      <div id="modalPlayerWrap" class="player-wrap hidden">
        <video id="modalVideo" controls playsinline webkit-playsinline></video>
      </div>
    </div>
  </div>
</div>

<script>
const SESSION_KEY = "andromeda_pwa_session_v1";
const LANG_KEY = "andromeda_pwa_lang_v1";
const $ = (id) => document.getElementById(id);

let lang = localStorage.getItem(LANG_KEY) || (navigator.language && navigator.language.toLowerCase().startsWith("fr") ? "fr" : "en");
let sessionToken = localStorage.getItem(SESSION_KEY) || "";
let activeHeroItem = null;

const I18N = {
  en: {
    navHome: "Home", navSearch: "Search", navReleases: "Downloads", navAccount: "Account",
    cwHeading: "Currently Watching", trendingMovies: "Trending Movies", trendingShows: "Trending TV Shows",
    searchTitle: "Search Andromeda", searchBtn: "Search",
    latestReleaseEyebrow: "LATEST RELEASE", pwaGuideEyebrow: "INSTALL AS APP",
    pwaGuideTitle: "Add Andromeda to Home Screen or Dock",
    pwaGuideDesc: "Enjoy full-screen standalone mode on iPhone, iPad, and Mac Safari with zero App Store account needed.",
    signInTitle: "Sign In with One-Time Invite Code",
    signInDesc: "Enter the one-time access code from your Admin to sync your Continue Watching list and settings across devices.",
    redeemBtn: "Sign In",
    cat: { feature: "New Feature", option: "New Option", performance: "Performance", ui: "UI & Design", fix: "Bug Fix" }
  },
  fr: {
    navHome: "Accueil", navSearch: "Recherche", navReleases: "Téléchargements", navAccount: "Compte",
    cwHeading: "En cours de lecture", trendingMovies: "Films tendances", trendingShows: "Séries TV tendances",
    searchTitle: "Rechercher sur Andromeda", searchBtn: "Rechercher",
    latestReleaseEyebrow: "DERNIÈRE VERSION", pwaGuideEyebrow: "INSTALLER L'APPLI",
    pwaGuideTitle: "Ajouter Andromeda à l'écran d'accueil ou au Dock",
    pwaGuideDesc: "Profitez du mode plein écran autonome sur iPhone, iPad et Safari Mac sans compte Apple Developer.",
    signInTitle: "Connexion par code d'accès unique",
    signInDesc: "Entrez le code unique fourni par votre Admin pour synchroniser votre historique et vos réglages.",
    redeemBtn: "Se connecter",
    cat: { feature: "Nouveauté", option: "Nouvelle option", performance: "Performance", ui: "Interface", fix: "Correctif" }
  }
};

function applyLang() {
  const dict = I18N[lang] || I18N.en;
  document.documentElement.lang = lang;
  document.querySelectorAll("[data-i18n]").forEach((el) => {
    const k = el.getAttribute("data-i18n");
    if (dict[k]) el.textContent = dict[k];
  });
  $("langToggleBtn").textContent = lang === "fr" ? "FR · EN" : "EN · FR";
  loadLatestRelease();
}

function switchTab(tab) {
  ["home", "search", "releases", "account"].forEach((t) => {
    $("view-" + t).classList.toggle("hidden", t !== tab);
  });
  document.querySelectorAll("[data-tab]").forEach((el) => {
    el.classList.toggle("active", el.getAttribute("data-tab") === tab);
  });
}

document.querySelectorAll("[data-tab]").forEach((el) => {
  el.addEventListener("click", (e) => {
    e.preventDefault();
    switchTab(el.getAttribute("data-tab"));
  });
});

$("langToggleBtn").addEventListener("click", () => {
  lang = lang === "fr" ? "en" : "fr";
  localStorage.setItem(LANG_KEY, lang);
  applyLang();
});

function escapeHtml(s) {
  return String(s || "").replace(/[&<>"']/g, (c) => ({ "&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;" }[c]));
}

function renderShelf(containerId, items) {
  const host = $(containerId);
  host.innerHTML = "";
  if (!items || !items.length) {
    host.innerHTML = '<div style="color:var(--muted);font-size:13px;">Sign in or configure TMDB key in Admin to browse live shelves.</div>';
    return;
  }
  for (const it of items) {
    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = "poster-card";
    const poster = it.poster_path ? "https://image.tmdb.org/t/p/w342" + it.poster_path : (it.posterUrl || "/icons/icon-192.png");
    const title = it.title || it.name || "Untitled";
    const year = (it.release_date || it.first_air_date || "").slice(0, 4);
    const rating = it.vote_average ? "★ " + Number(it.vote_average).toFixed(1) : "";
    btn.innerHTML = '<img loading="lazy" src="' + escapeHtml(poster) + '" alt="' + escapeHtml(title) + '">' +
      '<div class="poster-meta"><div class="poster-title">' + escapeHtml(title) + '</div>' +
      '<div class="poster-sub">' + escapeHtml([year, rating].filter(Boolean).join(" · ")) + '</div></div>';
    btn.addEventListener("click", () => openDetailModal(it));
    host.appendChild(btn);
  }
}

function openDetailModal(it) {
  const title = it.title || it.name || "Andromeda";
  const backdrop = it.backdrop_path ? "https://image.tmdb.org/t/p/w780" + it.backdrop_path : (it.backdropUrl || "");
  $("modalHero").style.backgroundImage = backdrop ? "url(" + backdrop + ")" : "none";
  $("modalTitle").textContent = title;
  const year = (it.release_date || it.first_air_date || "").slice(0, 4);
  const rating = it.vote_average ? "★ " + Number(it.vote_average).toFixed(1) : "";
  $("modalMeta").textContent = [year, rating].filter(Boolean).join(" · ");
  $("modalOverview").textContent = it.overview || "";
  const video = $("modalVideo");
  if (it.streamUrlHint && /^https?:\\/\\//.test(it.streamUrlHint)) {
    $("modalPlayerWrap").classList.remove("hidden");
    video.src = it.streamUrlHint;
  } else {
    $("modalPlayerWrap").classList.add("hidden");
    video.removeAttribute("src");
  }
  $("detailModal").classList.remove("hidden");
}

function closeDetailModal() {
  const video = $("modalVideo");
  video.pause();
  video.removeAttribute("src");
  $("detailModal").classList.add("hidden");
}
$("modalCloseBtn").addEventListener("click", closeDetailModal);
$("detailModal").addEventListener("click", (e) => { if (e.target === $("detailModal")) closeDetailModal(); });

async function loadCatalog() {
  const tmdbLang = lang === "fr" ? "fr-CA" : "en-US";
  try {
    const [mResp, sResp] = await Promise.all([
      fetch("/v1/tmdb/trending/movie/week?language=" + tmdbLang),
      fetch("/v1/tmdb/trending/tv/week?language=" + tmdbLang),
    ]);
    if (mResp.ok) {
      const mData = await mResp.json();
      const movies = mData.results || [];
      renderShelf("moviesShelf", movies.slice(0, 14));
      if (movies[0] && !activeHeroItem) {
        activeHeroItem = movies[0];
        $("heroTitle").textContent = movies[0].title || "Andromeda";
        $("heroOverview").textContent = movies[0].overview || "";
        if (movies[0].backdrop_path) {
          $("heroBackdrop").style.backgroundImage = "url(https://image.tmdb.org/t/p/w1280" + movies[0].backdrop_path + ")";
        }
      }
    }
    if (sResp.ok) {
      const sData = await sResp.json();
      renderShelf("showsShelf", (sData.results || []).slice(0, 14));
    }
  } catch {}
}

async function loadLatestRelease() {
  const dict = I18N[lang] || I18N.en;
  try {
    const resp = await fetch("/releases/latest.json", { cache: "no-store" });
    if (!resp.ok) return;
    const rel = await resp.json();
    $("relVersionTitle").textContent = "Andromeda v" + rel.version + " (Build " + rel.versionCode + ")";
    const changes = Array.isArray(rel.changes) ? rel.changes : [];
    const list = $("relChanges");
    list.innerHTML = "";
    const cats = new Set();
    for (const c of changes) {
      const cat = c.category || "fix";
      cats.add(cat);
      const row = document.createElement("div");
      row.className = "change-row";
      const label = (dict.cat && dict.cat[cat]) || cat;
      const desc = (lang === "fr" && c.fr) ? c.fr : (c.en || "");
      row.innerHTML = '<span class="badge b-' + escapeHtml(cat) + '">' + escapeHtml(label) + '</span><span>' + escapeHtml(desc) + '</span>';
      list.appendChild(row);
    }
    $("relSummaryPill").textContent = cats.has("feature") && cats.has("performance")
      ? (lang === "fr" ? "Nouveautés & Performance" : "New Features & Performance")
      : (cats.has("feature") ? (lang === "fr" ? "Nouveautés" : "New Features") : (lang === "fr" ? "Correctifs & Stabilité" : "Bug Fixes & Stability"));

    const btns = $("relDownloadBtns");
    btns.innerHTML = "";
    const macUrl = rel.platforms && rel.platforms.mac && (rel.platforms.mac.dmgUrl || rel.platforms.mac.downloadUrl);
    const tvUrl = rel.platforms && rel.platforms.androidTv && rel.platforms.androidTv.downloadUrl;
    if (macUrl) {
      btns.innerHTML += '<a class="btn btn-primary" href="' + escapeHtml(macUrl) + '">Download for macOS</a>';
    }
    if (tvUrl) {
      btns.innerHTML += '<a class="btn btn-accent" href="' + escapeHtml(tvUrl) + '">Download Android TV APK</a>';
    }
  } catch {}
}

async function syncAccountState() {
  if (!sessionToken) {
    $("signedOutCard").classList.remove("hidden");
    $("signedInCard").classList.add("hidden");
    $("cwSection").classList.add("hidden");
    return;
  }
  try {
    const resp = await fetch("/v1/me/state", { headers: { Authorization: "Bearer " + sessionToken } });
    if (!resp.ok) {
      if (resp.status === 401 || resp.status === 403) {
        sessionToken = "";
        localStorage.removeItem(SESSION_KEY);
        syncAccountState();
      }
      return;
    }
    const data = await resp.json();
    $("signedOutCard").classList.add("hidden");
    $("signedInCard").classList.remove("hidden");
    $("accountUsername").textContent = (data.user && data.user.username) || "Andromeda Viewer";
    const progress = (data.profileState && Array.isArray(data.profileState.progress)) ? data.profileState.progress : [];
    if (progress.length > 0) {
      $("cwSection").classList.remove("hidden");
      renderShelf("cwShelf", progress.slice(0, 12));
    }
  } catch {}
}

$("redeemForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const code = $("codeInput").value.trim();
  const msg = $("redeemMsg");
  msg.classList.remove("hidden");
  msg.className = "msg-ok";
  msg.textContent = "Verifying...";
  try {
    const resp = await fetch("/v1/auth/redeem", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ code, mode: "returning", deviceName: "Andromeda Web PWA" }),
    });
    const data = await resp.json();
    if (!resp.ok || !data.ok) throw new Error(data.error || "Invalid code");
    sessionToken = data.sessionToken;
    localStorage.setItem(SESSION_KEY, sessionToken);
    msg.textContent = "Signed in!";
    await syncAccountState();
  } catch (err) {
    msg.className = "msg-err";
    msg.textContent = err.message || "Could not sign in.";
  }
});

$("syncNowBtn").addEventListener("click", syncAccountState);
$("signOutBtn").addEventListener("click", () => {
  sessionToken = "";
  localStorage.removeItem(SESSION_KEY);
  syncAccountState();
});

$("searchForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const q = $("searchInput").value.trim();
  if (!q) return;
  try {
    const tmdbLang = lang === "fr" ? "fr-CA" : "en-US";
    const resp = await fetch("/v1/tmdb/search/multi?query=" + encodeURIComponent(q) + "&language=" + tmdbLang);
    if (!resp.ok) throw new Error("Search unavailable");
    const data = await resp.json();
    const items = (data.results || []).filter((x) => x.media_type === "movie" || x.media_type === "tv");
    renderShelf("searchResults", items.slice(0, 20));
  } catch {
    $("searchResults").innerHTML = '<div style="color:var(--muted);font-size:13px;">TMDB search requires a TMDB API key in Admin Settings.</div>';
  }
});

// Hide install guide once running as installed standalone PWA on iOS/iPadOS/Mac Safari
const isStandalone = window.matchMedia("(display-mode: standalone)").matches || window.navigator.standalone === true;
if (isStandalone) {
  $("installGuideCard").classList.add("hidden");
}

// Register lightweight Service Worker & automatically pick up fresh deployments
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

applyLang();
loadCatalog();
syncAccountState();
</script>
</body>
</html>`;
}
