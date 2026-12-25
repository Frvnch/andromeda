/**
 * Built-in Andromeda Admin Mobile PWA (/admin/phone, /admin/manifest.json, /admin/sw.js).
 * Lets the Admin receive real native iOS / Android lock-screen push notifications directly
 * from Apple APNs & Google FCM — 100% free, unlimited, zero third-party apps required.
 */

export function renderAdminManifestJson(): string {
  return JSON.stringify(
    {
      name: "Andromeda Admin",
      short_name: "Andromeda",
      description: "Instant code request notifications and 1-tap approval for Andromeda.",
      start_url: "/admin/phone",
      scope: "/admin/",
      display: "standalone",
      orientation: "portrait",
      background_color: "#06070b",
      theme_color: "#06070b",
      icons: [
        {
          src: "/admin/icon-192.png",
          sizes: "192x192",
          type: "image/png",
          purpose: "any",
        },
        {
          src: "/icons/icon-512.png",
          sizes: "512x512",
          type: "image/png",
          purpose: "any maskable",
        },
      ],
    },
    null,
    2
  );
}

export function renderAdminServiceWorkerJs(): string {
  return `// Andromeda Admin Web Push Service Worker (v1.2.0)
self.addEventListener("install", (event) => {
  self.skipWaiting();
});

self.addEventListener("activate", (event) => {
  event.waitUntil(self.clients.claim());
});

self.addEventListener("push", (event) => {
  let payload = {
    title: "Andromeda Code Request",
    body: "Someone requested an access code. Tap to review.",
    url: "/admin/phone",
    tag: "andromeda-code-request",
  };
  try {
    if (event.data) {
      const parsed = event.data.json();
      payload = { ...payload, ...parsed };
    }
  } catch (e) {
    try {
      if (event.data) payload.body = event.data.text();
    } catch {}
  }

  event.waitUntil(
    self.registration.showNotification(payload.title, {
      body: payload.body,
      icon: "/admin/icon-192.png",
      badge: "/admin/icon-192.png",
      tag: payload.tag || "andromeda-code-request",
      renotify: true,
      requireInteraction: true,
      data: { url: payload.url || "/admin/phone" },
    })
  );
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const targetUrl = (event.notification.data && event.notification.data.url) || "/admin/phone";
  event.waitUntil(
    (async () => {
      const allClients = await self.clients.matchAll({ type: "window", includeUncontrolled: true });
      for (const client of allClients) {
        if ("navigate" in client && "focus" in client) {
          try {
            await client.navigate(targetUrl);
            return await client.focus();
          } catch {}
        }
      }
      if (self.clients.openWindow) {
        return await self.clients.openWindow(targetUrl);
      }
    })()
  );
});
`;
}

export function renderAdminPhoneAppHtml(): string {
  return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#06070b">
<meta name="apple-mobile-web-app-capable" content="yes">
<meta name="mobile-web-app-capable" content="yes">
<meta name="apple-mobile-web-app-status-bar-style" content="black-translucent">
<meta name="apple-mobile-web-app-title" content="Andromeda">
<link rel="manifest" href="/admin/manifest.json">
<link rel="apple-touch-icon" sizes="180x180" href="/icons/apple-touch-icon-180.png">
<link rel="icon" type="image/png" sizes="192x192" href="/admin/icon-192.png">
<link rel="icon" type="image/png" sizes="512x512" href="/icons/icon-512.png">
<title>Andromeda Admin</title>
<style>
  * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
  html, body {
    margin: 0; padding: 0; min-height: 100%;
    background: #06070b;
    color: #f5f6fa;
    font-family: -apple-system, BlinkMacSystemFont, "SF Pro Display", "Segoe UI", sans-serif;
  }
  body {
    background: radial-gradient(circle at top, #141a30 0%, #06070b 58%);
    padding: calc(env(safe-area-inset-top, 16px) + 18px) calc(env(safe-area-inset-right, 0px) + 18px) calc(env(safe-area-inset-bottom, 18px) + 24px) calc(env(safe-area-inset-left, 0px) + 18px);
    display: flex; justify-content: center;
    touch-action: manipulation;
  }
  .wrap { width: 100%; max-width: 460px; display: flex; flex-direction: column; gap: 16px; }
  .header { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 4px 2px; }
  .brand { display: flex; align-items: center; gap: 11px; }
  .brand img { width: 38px; height: 38px; border-radius: 10px; border: 1px solid rgba(255,255,255,0.14); }
  .brand-title { font-size: 19px; font-weight: 700; letter-spacing: -0.2px; }
  .brand-sub { font-size: 12px; color: #8c95aa; }
  .card {
    background: rgba(18, 21, 33, 0.86);
    backdrop-filter: blur(20px); -webkit-backdrop-filter: blur(20px);
    border: 1px solid rgba(255,255,255,0.12);
    border-radius: 22px; padding: 20px;
    box-shadow: 0 18px 48px rgba(0,0,0,0.48);
  }
  .card h2 { margin: 0 0 6px; font-size: 17px; font-weight: 700; }
  .card p { margin: 0 0 14px; font-size: 13.5px; color: #a7b0c4; line-height: 1.48; }
  .eyebrow { font-size: 11px; text-transform: uppercase; letter-spacing: 1.3px; color: #f59e0b; font-weight: 700; margin-bottom: 6px; }
  .pill {
    display: inline-flex; align-items: center; gap: 6px;
    padding: 5px 11px; border-radius: 999px; font-size: 12px; font-weight: 700;
  }
  .pill-ok { background: rgba(48,209,88,0.16); color: #30d158; border: 1px solid rgba(48,209,88,0.32); }
  .pill-warn { background: rgba(245,197,24,0.14); color: #f5c518; border: 1px solid rgba(245,197,24,0.3); }
  .pill-crit { background: rgba(255,91,110,0.16); color: #ff7b8a; border: 1px solid rgba(255,91,110,0.35); }
  .usage-bar-track {
    width: 100%; height: 10px; border-radius: 999px;
    background: rgba(255,255,255,0.08); overflow: hidden; margin: 10px 0 8px;
    border: 1px solid rgba(255,255,255,0.08);
  }
  .usage-bar-fill {
    height: 100%; width: 0%; border-radius: 999px;
    transition: width 260ms ease, background-color 260ms ease;
  }
  .usage-ok { background: #30d158; }
  .usage-warn { background: #f59e0b; }
  .usage-crit { background: #ff5b6e; }
  .usage-metrics {
    display: flex; justify-content: space-between; align-items: baseline; gap: 8px;
    font-size: 13px; color: #dbe1f0; font-variant-numeric: tabular-nums;
  }
  .usage-sub { font-size: 11.5px; color: #8c95aa; margin-top: 5px; }
  .usage-alert {
    border-radius: 12px; padding: 10px 12px; font-size: 12.5px; line-height: 1.42; margin-top: 10px;
  }
  .usage-alert-warn {
    background: rgba(245,158,11,0.14); border: 1px solid rgba(245,158,11,0.38); color: #fcd34d;
  }
  .usage-alert-crit {
    background: rgba(255,91,110,0.15); border: 1px solid rgba(255,91,110,0.42); color: #fda4af;
  }
  .steps { display: flex; flex-direction: column; gap: 10px; margin: 14px 0 6px; }
  .step {
    display: flex; gap: 11px; align-items: flex-start;
    background: rgba(255,255,255,0.04); border: 1px solid rgba(255,255,255,0.08);
    border-radius: 14px; padding: 12px 13px; font-size: 13.5px; line-height: 1.42; color: #dbe1f0;
  }
  .step-num {
    flex: 0 0 24px; height: 24px; border-radius: 999px;
    background: rgba(245,158,11,0.2); color: #f59e0b;
    display: flex; align-items: center; justify-content: center; font-weight: 800; font-size: 12px;
  }
  input {
    width: 100%; border-radius: 14px; border: 1px solid rgba(255,255,255,0.16);
    background: rgba(8,10,16,0.9); color: #fff; font-size: 15px;
    padding: 13px 14px; outline: none; margin-bottom: 12px;
  }
  input:focus { border-color: #f59e0b; }
  .btn-row { display: flex; flex-direction: column; gap: 9px; margin-top: 8px; }
  .btn-pair { display: flex; gap: 8px; }
  button, a.btn {
    width: 100%; border: 0; border-radius: 14px; padding: 13px 16px;
    font-size: 14.5px; font-weight: 700; cursor: pointer; text-align: center;
    text-decoration: none; display: inline-flex; align-items: center; justify-content: center; gap: 6px;
  }
  button:disabled { opacity: 0.55; cursor: not-allowed; }
  .btn-green { background: #30d158; color: #051309; }
  .btn-white { background: #f5f7fc; color: #06070b; }
  .btn-blue { background: #f59e0b; color: #1a1000; }
  .btn-ghost { background: rgba(255,255,255,0.08); color: #e8ecf5; border: 1px solid rgba(255,255,255,0.12); }
  .btn-danger { background: rgba(255,107,107,0.16); color: #ff7b7b; border: 1px solid rgba(255,107,107,0.3); }
  .btn-sm { padding: 9px 13px; font-size: 13px; border-radius: 11px; width: auto; }
  .msg-ok { background: rgba(48,209,88,0.14); border: 1px solid rgba(48,209,88,0.3); color: #7ef09b; border-radius: 12px; padding: 11px 13px; font-size: 13px; margin-top: 10px; }
  .msg-err { background: rgba(255,107,107,0.14); border: 1px solid rgba(255,107,107,0.32); color: #ff9494; border-radius: 12px; padding: 11px 13px; font-size: 13px; margin-top: 10px; }
  .req-item {
    background: rgba(255,255,255,0.04); border: 1px solid rgba(255,255,255,0.09);
    border-radius: 16px; padding: 14px; margin-top: 10px;
  }
  .req-top { display: flex; justify-content: space-between; align-items: center; gap: 8px; margin-bottom: 6px; }
  .req-name { font-size: 16px; font-weight: 700; color: #fff; }
  .req-meta { font-size: 12.5px; color: #95a0b8; margin-bottom: 10px; }
  .fb-chips { display: flex; flex-wrap: wrap; gap: 6px; margin: 10px 0 12px; }
  .fb-chip {
    width: auto; padding: 6px 11px; border-radius: 999px; font-size: 12px; font-weight: 700;
    background: rgba(255,255,255,0.06); color: #c7d0e2; border: 1px solid rgba(255,255,255,0.12);
  }
  .fb-chip.active { background: #f5f7fc; color: #06070b; border-color: #f5f7fc; }
  .fb-dot { width: 8px; height: 8px; border-radius: 999px; background: #ff5b6e; display: inline-block; flex: 0 0 8px; }
  .fb-badges { display: flex; flex-wrap: wrap; gap: 6px; margin: 6px 0 8px; }
  .fb-badge { font-size: 11px; font-weight: 700; padding: 3px 8px; border-radius: 999px; background: rgba(245,158,11,0.15); color: #fbbf24; border: 1px solid rgba(245,158,11,0.28); }
  .fb-msg { font-size: 13.5px; color: #eceff8; line-height: 1.45; white-space: pre-wrap; margin: 8px 0 10px; }
  .fb-note-input { margin-bottom: 8px; padding: 9px 11px; font-size: 13px; border-radius: 10px; }
  .code-box {
    background: #080a10; border: 1px solid rgba(48,209,88,0.45);
    border-radius: 16px; padding: 16px; text-align: center; margin: 12px 0;
  }
  .code-val { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 23px; font-weight: 800; letter-spacing: 2px; color: #fff; }
  .hidden { display: none !important; }
  .muted { font-size: 12px; color: #7f889e; text-align: center; }
</style>
</head>
<body>
<div class="wrap">
  <div class="header">
    <div class="brand">
      <img src="/admin/icon-192.png" alt="Andromeda">
      <div>
        <div class="brand-title">Andromeda Admin</div>
        <div class="brand-sub">Direct Phone Push Alerts</div>
      </div>
    </div>
    <button id="logoutBtn" class="btn-ghost btn-sm hidden" type="button">Sign Out</button>
  </div>

  <!-- iOS Safari Install Guide (shown ONLY on iPhone/iPad when opened in browser tab instead of Home Screen) -->
  <div id="iosInstallCard" class="card hidden">
    <div class="eyebrow">iPhone Setup (Required by Apple)</div>
    <h2>Add to Home Screen First</h2>
    <p>Apple requires web apps to be on your Home Screen to deliver real lock-screen push notifications — takes 5 seconds and needs zero extra apps.</p>
    <div class="steps">
      <div class="step"><span class="step-num">1</span><span>Tap Safari's <b>Share</b> button (square with an up arrow) at the bottom of your screen.</span></div>
      <div class="step"><span class="step-num">2</span><span>Scroll down and tap <b>Add to Home Screen</b>, then tap <b>Add</b>.</span></div>
      <div class="step"><span class="step-num">3</span><span>Open the new <b>Andromeda</b> icon from your Home Screen and tap <b>Enable Push Notifications</b>.</span></div>
    </div>
    <p class="muted" style="margin-top:12px;">Using Chrome on iPhone? Open this same link in <b>Safari</b> first.</p>
  </div>

  <!-- Admin Passcode Sign In -->
  <div id="loginCard" class="card hidden">
    <div class="eyebrow">Admin Verification</div>
    <h2>Sign In to Andromeda Admin</h2>
    <p>Enter your Admin Passcode once to pair this phone for instant code request alerts.</p>
    <form id="loginForm">
      <input id="passcodeInput" type="password" placeholder="Admin Passcode (e.g. ANDR-...)" autocomplete="current-password" required>
      <button id="loginBtn" type="submit" class="btn-white">Sign In</button>
    </form>
    <div id="loginErr" class="msg-err hidden"></div>
  </div>

  <!-- Connected Dashboard -->
  <div id="dashWrap" class="hidden" style="display:flex;flex-direction:column;gap:16px;">
    <div class="card">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:10px;margin-bottom:8px;">
        <h2 style="margin:0;">Phone Push Alerts</h2>
        <span id="pushStatusPill" class="pill pill-warn">Not Enabled</span>
      </div>
      <p id="pushStatusDesc">Enable native push notifications on this phone to get alerted instantly whenever a friend requests an access code.</p>
      <div class="btn-row">
        <button id="enablePushBtn" type="button" class="btn-green">Enable Push Notifications on This Phone</button>
        <div id="activePushBtns" class="btn-pair hidden">
          <button id="testPushBtn" type="button" class="btn-blue">Send Test Alert</button>
          <button id="disablePushBtn" type="button" class="btn-danger">Disable</button>
        </div>
      </div>
      <div id="pushFeedback" class="hidden"></div>
    </div>

    <!-- Daily Cloudflare Worker Usage Monitor (Free Plan: 100,000 req/day) -->
    <div id="workerUsageCard" class="card">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:10px;margin-bottom:6px;">
        <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
          <h2 id="usageTitle" style="margin:0;">Cloudflare Worker Usage</h2>
          <span id="usageStatusPill" class="pill pill-ok">OK</span>
        </div>
        <button id="usageRefreshBtn" type="button" class="btn-ghost btn-sm">Refresh</button>
      </div>
      <div class="usage-metrics">
        <span id="usageCountText" style="font-weight:700;">0 / 100,000</span>
        <span id="usagePctText" style="font-weight:700;color:#fff;">0.0%</span>
      </div>
      <div class="usage-bar-track">
        <div id="usageBarFill" class="usage-bar-fill usage-ok"></div>
      </div>
      <div id="usageDateText" class="usage-sub">UTC daily quota (free plan: 100,000/day)</div>
      <div id="usageAlertBanner" class="usage-alert hidden"></div>
    </div>

    <!-- Quick-Copy Admin Passcode Card (populated strictly from authenticated /v1/admin/overview) -->
    <div id="adminPasscodeCard" class="card hidden">
      <div class="eyebrow">Quick Access</div>
      <h2>Admin Passcode</h2>
      <p>Use this passcode to sign into Settings → Admin on Mac, TV, or another device.</p>
      <div class="code-box" style="border-color:rgba(245,158,11,0.4);">
        <div id="adminPasscodeVal" class="code-val" style="font-size:20px;letter-spacing:1.8px;">••••••••••••••••</div>
      </div>
      <div class="btn-pair">
        <button id="copyAdminPassBtn" type="button" class="btn-white" style="flex:1;">Copy Passcode</button>
        <button id="toggleAdminPassBtn" type="button" class="btn-ghost" style="width:auto;min-width:92px;">Show</button>
      </div>
    </div>

    <!-- Approved Code Banner -->
    <div id="generatedCodeCard" class="card hidden">
      <div class="eyebrow">One-Time Code Ready</div>
      <h2 id="genCodeTitle">Code Generated</h2>
      <p>This viewer and code are already saved in your Andromeda Admin panel.</p>
      <div class="code-box"><div id="genCodeVal" class="code-val"></div></div>
      <div class="btn-row">
        <button id="copyGenCodeBtn" type="button" class="btn-white">Copy Code</button>
        <a id="smsGenCodeBtn" class="btn btn-blue" href="#">Send by Text Message</a>
      </div>
    </div>

    <!-- Pending Code Requests Inbox -->
    <div class="card">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:10px;margin-bottom:6px;">
        <h2 style="margin:0;">Pending Code Requests</h2>
        <button id="refreshBtn" type="button" class="btn-ghost btn-sm">Refresh</button>
      </div>
      <p id="reqEmptyText" style="margin-bottom:4px;">No pending requests right now.</p>
      <div id="reqList"></div>
    </div>

    <!-- Synced Feedback & Problem Reports Inbox -->
    <div class="card">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:10px;margin-bottom:4px;">
        <div style="display:flex;align-items:center;gap:8px;">
          <h2 id="fbTitle" style="margin:0;">Feedback &amp; Reports</h2>
          <span id="fbUnreadPill" class="pill pill-warn hidden">0</span>
        </div>
        <button id="fbRefreshBtn" type="button" class="btn-ghost btn-sm">Refresh</button>
      </div>
      <div id="fbFilterBar" class="fb-chips">
        <button type="button" class="fb-chip active" data-fb-filter="all">All</button>
        <button type="button" class="fb-chip" data-fb-filter="unread">Unread</button>
        <button type="button" class="fb-chip" data-fb-filter="open">Open</button>
        <button type="button" class="fb-chip" data-fb-filter="in_progress">In Progress</button>
        <button type="button" class="fb-chip" data-fb-filter="resolved">Resolved</button>
      </div>
      <p id="fbEmptyText" style="margin-bottom:4px;">No feedback reports yet.</p>
      <div id="fbList"></div>
    </div>
  </div>

  <div class="muted">Andromeda Cloud · Direct Apple/Google Push · 100% Free</div>
</div>

<script>
const TOKEN_KEY = "andromeda_admin_phone_token";
const $ = (id) => document.getElementById(id);

const isIOS = /iPad|iPhone|iPod/.test(navigator.userAgent) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
const isStandalone = window.matchMedia("(display-mode: standalone)").matches || window.navigator.standalone === true;

let adminToken = localStorage.getItem(TOKEN_KEY) || "";
let swReg = null;
let cachedAdminPasscode = "";
let adminPassVisible = false;
let activeFbFilter = "all";
let usagePollTimer = null;
const isFr = (navigator.language || "").toLowerCase().startsWith("fr");

function copyTextFast(text) {
  if (navigator.clipboard && navigator.clipboard.writeText) {
    return navigator.clipboard.writeText(text).catch(() => fallbackCopyText(text));
  }
  return fallbackCopyText(text);
}

function fallbackCopyText(text) {
  return new Promise((resolve) => {
    try {
      const ta = document.createElement("textarea");
      ta.value = text;
      ta.setAttribute("readonly", "");
      ta.style.position = "fixed";
      ta.style.opacity = "0";
      document.body.appendChild(ta);
      ta.focus();
      ta.select();
      document.execCommand("copy");
      document.body.removeChild(ta);
    } catch {}
    resolve();
  });
}

function renderAdminPasscodeCard() {
  const card = $("adminPasscodeCard");
  const valEl = $("adminPasscodeVal");
  const toggleBtn = $("toggleAdminPassBtn");
  if (!cachedAdminPasscode) {
    card.classList.add("hidden");
    return;
  }
  card.classList.remove("hidden");
  valEl.textContent = adminPassVisible ? cachedAdminPasscode : "•".repeat(Math.max(12, cachedAdminPasscode.length));
  toggleBtn.textContent = adminPassVisible ? "Hide" : "Show";
}

function detectDeviceLabel() {
  const ua = navigator.userAgent || "";
  if (/iPhone/i.test(ua)) return "iPhone";
  if (/iPad/i.test(ua)) return "iPad";
  if (/Android/i.test(ua)) return "Android Phone";
  if (/Mac/i.test(ua)) return "Mac Browser";
  return "Admin Phone";
}

function b64UrlToUint8Array(base64Url) {
  const padding = "=".repeat((4 - (base64Url.length % 4)) % 4);
  const base64 = (base64Url + padding).replace(/-/g, "+").replace(/_/g, "/");
  const raw = atob(base64);
  const out = new Uint8Array(raw.length);
  for (let i = 0; i < raw.length; i++) out[i] = raw.charCodeAt(i);
  return out;
}

function showFeedback(text, isError) {
  const el = $("pushFeedback");
  el.textContent = text;
  el.className = isError ? "msg-err" : "msg-ok";
}

function clearFeedback() {
  $("pushFeedback").className = "hidden";
}

async function apiFetch(path, opts = {}) {
  const headers = { Accept: "application/json", ...(opts.headers || {}) };
  if (opts.body !== undefined) headers["Content-Type"] = "application/json";
  if (adminToken) headers["Authorization"] = "Bearer " + adminToken;
  const resp = await fetch(path, {
    method: opts.method || "GET",
    headers,
    body: opts.body !== undefined ? JSON.stringify(opts.body) : undefined,
  });
  const data = await resp.json().catch(() => ({}));
  if (resp.status === 401 || resp.status === 403) {
    adminToken = "";
    localStorage.removeItem(TOKEN_KEY);
    renderAuthState();
    throw new Error(data.error || "Session expired. Please sign in again.");
  }
  if (!resp.ok || data.ok === false) {
    throw new Error(data.error || ("Request failed (HTTP " + resp.status + ")"));
  }
  return data;
}

async function ensureServiceWorker() {
  if (!("serviceWorker" in navigator)) return null;
  if (swReg) return swReg;
  swReg = await navigator.serviceWorker.register("/admin/sw.js", { scope: "/admin/" });
  await navigator.serviceWorker.ready;
  return swReg;
}

async function refreshPushStatus() {
  const pill = $("pushStatusPill");
  const desc = $("pushStatusDesc");
  const enableBtn = $("enablePushBtn");
  const activeBtns = $("activePushBtns");

  if (!("serviceWorker" in navigator) || !("PushManager" in window) || !("Notification" in window)) {
    pill.textContent = isIOS ? "Install First" : "Unsupported";
    pill.className = "pill pill-warn";
    desc.textContent = isIOS
      ? "Open this page from your Home Screen icon (Safari Share → Add to Home Screen) to unlock iPhone push notifications."
      : "This browser does not support Web Push notifications. Try Chrome, Safari, or Edge.";
    enableBtn.classList.add("hidden");
    activeBtns.classList.add("hidden");
    return;
  }

  try {
    const reg = await ensureServiceWorker();
    const sub = reg ? await reg.pushManager.getSubscription() : null;
    if (sub && Notification.permission === "granted") {
      // Ensure server has our latest subscription too
      const subJson = sub.toJSON();
      if (subJson && subJson.endpoint && subJson.keys) {
        await apiFetch("/v1/admin/push/subscribe", {
          method: "POST",
          body: {
            endpoint: subJson.endpoint,
            p256dh: subJson.keys.p256dh,
            auth: subJson.keys.auth,
            deviceLabel: detectDeviceLabel(),
          },
        }).catch(() => {});
      }
      pill.textContent = "Connected ✓";
      pill.className = "pill pill-ok";
      desc.textContent = "This " + detectDeviceLabel() + " will buzz instantly whenever someone requests an access code.";
      enableBtn.classList.add("hidden");
      activeBtns.classList.remove("hidden");
    } else {
      pill.textContent = Notification.permission === "denied" ? "Blocked in Settings" : "Not Enabled";
      pill.className = "pill pill-warn";
      desc.textContent = Notification.permission === "denied"
        ? "Notifications are blocked in your phone settings for Andromeda. Enable them in Settings → Notifications, then tap below."
        : "Tap below to connect this phone directly to Apple/Google Push — 100% free and unlimited.";
      enableBtn.classList.remove("hidden");
      activeBtns.classList.add("hidden");
    }
  } catch (e) {
    showFeedback(e.message || "Could not check push status.", true);
  }
}

async function refreshRequests() {
  const listEl = $("reqList");
  const emptyEl = $("reqEmptyText");
  try {
    const overview = await apiFetch("/v1/admin/overview");
    if (typeof overview.adminPasscode === "string" && overview.adminPasscode.trim()) {
      cachedAdminPasscode = overview.adminPasscode.trim();
      renderAdminPasscodeCard();
    }
    const reqs = overview.pendingRequests || [];
    listEl.innerHTML = "";
    if (!reqs.length) {
      emptyEl.classList.remove("hidden");
      return;
    }
    emptyEl.classList.add("hidden");
    for (const r of reqs) {
      const div = document.createElement("div");
      div.className = "req-item";
      const typeLabel = r.requestType === "returning" ? "Returning Viewer" : "New Viewer";
      const noteHtml = r.note ? (" · Note: &ldquo;" + escapeHtml(r.note) + "&rdquo;") : "";
      div.innerHTML =
        '<div class="req-top"><span class="req-name">' + escapeHtml(r.requesterName) + '</span><span class="pill pill-warn">' + typeLabel + '</span></div>' +
        '<div class="req-meta">' + escapeHtml(r.deviceName || "Andromeda") + noteHtml + '</div>' +
        '<div class="btn-pair">' +
          '<button type="button" class="btn-green btn-sm" style="flex:1;" data-approve="' + escapeHtml(r.id) + '">Accept &amp; Generate Code</button>' +
          '<button type="button" class="btn-danger btn-sm" data-decline="' + escapeHtml(r.id) + '">Decline</button>' +
        '</div>';
      listEl.appendChild(div);
    }
    listEl.querySelectorAll("[data-approve]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const id = btn.getAttribute("data-approve");
        btn.disabled = true;
        btn.textContent = "Generating...";
        try {
          const res = await apiFetch("/v1/admin/requests/" + encodeURIComponent(id) + "/approve", { method: "POST", body: {} });
          showGeneratedCode(res.user.username, res.code);
          await refreshRequests();
        } catch (e) {
          showFeedback(e.message, true);
          btn.disabled = false;
          btn.textContent = "Accept & Generate Code";
        }
      });
    });
    listEl.querySelectorAll("[data-decline]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const id = btn.getAttribute("data-decline");
        btn.disabled = true;
        try {
          await apiFetch("/v1/admin/requests/" + encodeURIComponent(id) + "/decline", { method: "POST", body: {} });
          await refreshRequests();
        } catch (e) {
          showFeedback(e.message, true);
          btn.disabled = false;
        }
      });
    });
  } catch (e) {
    showFeedback(e.message, true);
  }
}

function showGeneratedCode(username, code) {
  $("genCodeTitle").textContent = "Code Ready for " + username;
  $("genCodeVal").textContent = code;
  const smsBody = encodeURIComponent("Hi " + username + "! Here is your one-time Andromeda access code: " + code);
  $("smsGenCodeBtn").href = "sms:?&body=" + smsBody;
  $("copyGenCodeBtn").textContent = "Copy Code";
  $("copyGenCodeBtn").onclick = () => {
    navigator.clipboard.writeText(code).then(() => { $("copyGenCodeBtn").textContent = "Copied!"; });
  };
  $("generatedCodeCard").classList.remove("hidden");
}

function escapeHtml(s) {
  return String(s || "").replace(/&/g,"&amp;").replace(/</g,"&lt;").replace(/>/g,"&gt;").replace(/"/g,"&quot;");
}

function fbCategoryLabel(cat) {
  const mapEn = { bug: "Bug / Crash", playback: "Playback / Stream", live_sports: "Live Sports", feature: "Feature Idea", other: "Other" };
  const mapFr = { bug: "Bug / Plantage", playback: "Lecture / Flux", live_sports: "Sports en direct", feature: "Suggestion", other: "Autre" };
  return (isFr ? mapFr : mapEn)[cat] || cat || "Other";
}

function fbPlatformLabel(p) {
  if (p === "android-tv") return "Android TV";
  if (p === "macos") return "macOS";
  if (p === "windows") return "Windows";
  return p || "Andromeda";
}

function fbStatusLabel(st) {
  const mapEn = { open: "Open", in_progress: "In Progress", resolved: "Resolved" };
  const mapFr = { open: "Ouvert", in_progress: "En cours", resolved: "Résolu" };
  return (isFr ? mapFr : mapEn)[st] || st;
}

async function refreshFeedbackReports() {
  const listEl = $("fbList");
  const emptyEl = $("fbEmptyText");
  const pillEl = $("fbUnreadPill");
  try {
    let qs = "";
    if (activeFbFilter === "unread") qs = "?unreadOnly=1";
    else if (activeFbFilter !== "all") qs = "?status=" + encodeURIComponent(activeFbFilter);
    const data = await apiFetch("/admin/feedback" + qs);
    const unreadCount = Number(data.unreadCount || 0);
    const openCount = Number(data.openCount || 0);
    const activeCount = Number(data.activeCount ?? 0);
    const resolvedCount = Number(data.resolvedCount ?? 0);
    if (unreadCount > 0) {
      pillEl.textContent = unreadCount + (isFr ? " non lu(s)" : " unread");
      pillEl.classList.remove("hidden");
    } else {
      pillEl.classList.add("hidden");
    }
    const rawReports = data.reports || [];
    const reports = activeFbFilter === "all"
      ? rawReports.filter((r) => r.status !== "resolved" && r.status !== "solved")
      : rawReports;
    const allCount = activeCount > 0 ? activeCount : (activeFbFilter === "all" ? reports.length : 0);
    const filterButtons = $("fbFilterBar").querySelectorAll("[data-fb-filter]");
    filterButtons.forEach((b) => {
      const f = b.getAttribute("data-fb-filter");
      b.classList.toggle("active", f === activeFbFilter);
      if (f === "unread") b.textContent = (isFr ? "Non lus" : "Unread") + (unreadCount > 0 ? " (" + unreadCount + ")" : "");
      if (f === "open") b.textContent = (isFr ? "Ouverts" : "Open") + (openCount > 0 ? " (" + openCount + ")" : "");
      if (f === "all") b.textContent = (isFr ? "Tous" : "All") + (allCount > 0 ? " (" + allCount + ")" : "");
      if (f === "in_progress") b.textContent = isFr ? "En cours" : "In Progress";
      if (f === "resolved") b.textContent = (isFr ? "Résolus" : "Resolved") + (resolvedCount > 0 ? " (" + resolvedCount + ")" : "");
    });
    listEl.innerHTML = "";
    if (!reports.length) {
      emptyEl.textContent = isFr ? "Aucun signalement dans cette vue." : "No reports match this filter.";
      emptyEl.classList.remove("hidden");
      return;
    }
    emptyEl.classList.add("hidden");
    for (const r of reports) {
      const div = document.createElement("div");
      div.className = "req-item";
      const dt = r.createdAt ? new Date(r.createdAt).toLocaleString() : "";
      const subj = r.subject ? '<div style="font-weight:700;color:#fff;margin-top:4px;">' + escapeHtml(r.subject) + "</div>" : "";
      const dot = r.isRead ? "" : '<span class="fb-dot" title="Unread"></span>';
      div.innerHTML =
        '<div class="req-top">' +
          '<div style="display:flex;align-items:center;gap:7px;">' + dot + '<span class="req-name">' + escapeHtml(r.username || r.profileName || "User") + "</span></div>" +
          '<span class="pill ' + (r.status === "resolved" ? "pill-ok" : "pill-warn") + '">' + escapeHtml(fbStatusLabel(r.status)) + "</span>" +
        "</div>" +
        '<div class="fb-badges">' +
          '<span class="fb-badge">' + escapeHtml(fbCategoryLabel(r.category)) + "</span>" +
          '<span class="fb-badge">' + escapeHtml(fbPlatformLabel(r.platform)) + (r.appVersion ? " · v" + escapeHtml(r.appVersion) : "") + "</span>" +
          (dt ? '<span class="fb-badge">' + escapeHtml(dt) + "</span>" : "") +
        "</div>" +
        subj +
        '<div class="fb-msg">' + escapeHtml(r.message) + "</div>" +
        '<input type="text" class="fb-note-input" data-note-input="' + escapeHtml(r.id) + '" value="' + escapeHtml(r.adminNote || "") + '" placeholder="' + (isFr ? "Note interne admin..." : "Internal admin note...") + '">' +
        '<div class="fb-chips" style="margin:6px 0 0;">' +
          '<button type="button" class="btn-ghost btn-sm" data-fb-read="' + escapeHtml(r.id) + '" data-next-read="' + (r.isRead ? "0" : "1") + '">' + (r.isRead ? (isFr ? "Marquer non lu" : "Mark Unread") : (isFr ? "Marquer lu" : "Mark Read")) + "</button>" +
          '<button type="button" class="btn-ghost btn-sm" data-fb-status="' + escapeHtml(r.id) + '" data-next-status="open">' + (isFr ? "Ouvert" : "Open") + "</button>" +
          '<button type="button" class="btn-ghost btn-sm" data-fb-status="' + escapeHtml(r.id) + '" data-next-status="in_progress">' + (isFr ? "En cours" : "In Progress") + "</button>" +
          '<button type="button" class="btn-green btn-sm" data-fb-status="' + escapeHtml(r.id) + '" data-next-status="resolved">' + (isFr ? "Résolu" : "Resolved") + "</button>" +
          '<button type="button" class="btn-blue btn-sm" data-fb-savenote="' + escapeHtml(r.id) + '">' + (isFr ? "Enregistrer note" : "Save Note") + "</button>" +
          '<button type="button" class="btn-danger btn-sm" data-fb-del="' + escapeHtml(r.id) + '">' + (isFr ? "Supprimer" : "Delete") + "</button>" +
        "</div>";
      listEl.appendChild(div);
    }
    listEl.querySelectorAll("[data-fb-read]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const id = btn.getAttribute("data-fb-read");
        const nextRead = btn.getAttribute("data-next-read") === "1";
        btn.disabled = true;
        try {
          await apiFetch("/admin/feedback/" + encodeURIComponent(id), { method: "PATCH", body: { isRead: nextRead } });
          await refreshFeedbackReports();
        } catch (e) { showFeedback(e.message, true); btn.disabled = false; }
      });
    });
    listEl.querySelectorAll("[data-fb-status]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const id = btn.getAttribute("data-fb-status");
        const nextStatus = btn.getAttribute("data-next-status");
        btn.disabled = true;
        try {
          await apiFetch("/admin/feedback/" + encodeURIComponent(id), { method: "PATCH", body: { status: nextStatus, isRead: true } });
          await refreshFeedbackReports();
        } catch (e) { showFeedback(e.message, true); btn.disabled = false; }
      });
    });
    listEl.querySelectorAll("[data-fb-savenote]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const id = btn.getAttribute("data-fb-savenote");
        const inp = listEl.querySelector('[data-note-input="' + CSS.escape(id) + '"]');
        btn.disabled = true;
        try {
          await apiFetch("/admin/feedback/" + encodeURIComponent(id), { method: "PATCH", body: { adminNote: inp ? inp.value.trim() : "", isRead: true } });
          await refreshFeedbackReports();
        } catch (e) { showFeedback(e.message, true); btn.disabled = false; }
      });
    });
    listEl.querySelectorAll("[data-fb-del]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        const id = btn.getAttribute("data-fb-del");
        if (!confirm(isFr ? "Supprimer ce signalement ?" : "Delete this report?")) return;
        btn.disabled = true;
        try {
          await apiFetch("/admin/feedback/" + encodeURIComponent(id), { method: "DELETE" });
          await refreshFeedbackReports();
        } catch (e) { showFeedback(e.message, true); btn.disabled = false; }
      });
    });
  } catch (e) {
    showFeedback(e.message, true);
  }
}

async function maybeTriggerUsageLocalNotification(dayUtc, threshold, title, body) {
  const key = "andromeda_usage_alert_" + dayUtc + "_" + threshold;
  try {
    if (localStorage.getItem(key)) return;
    localStorage.setItem(key, "1");
  } catch {}
  try {
    if (!("Notification" in window) || Notification.permission !== "granted") return;
    const reg = await ensureServiceWorker().catch(() => null);
    if (reg && reg.showNotification) {
      await reg.showNotification(title, {
        body,
        icon: "/admin/icon-192.png",
        badge: "/admin/icon-192.png",
        tag: "andromeda-worker-usage-" + dayUtc + "-" + threshold,
      });
    } else {
      new Notification(title, { body, icon: "/admin/icon-192.png" });
    }
  } catch {}
}

async function refreshWorkerUsage() {
  const countEl = $("usageCountText");
  const pctEl = $("usagePctText");
  const barEl = $("usageBarFill");
  const pillEl = $("usageStatusPill");
  const dateEl = $("usageDateText");
  const alertEl = $("usageAlertBanner");
  try {
    const data = await apiFetch("/admin/worker-usage");
    const reqs = Math.max(0, Number(data.requestsToday || 0));
    const limit = Math.max(1, Number(data.dailyLimit || 100000));
    const pct = Number.isFinite(Number(data.percentUsed))
      ? Number(data.percentUsed)
      : Math.round((reqs / limit) * 1000) / 10;
    const dayUtc = String(data.date || new Date().toISOString().slice(0, 10));
    const status = String(data.status || "ok");

    countEl.textContent = reqs.toLocaleString() + " / " + limit.toLocaleString();
    pctEl.textContent = pct.toFixed(1) + "%";
    barEl.style.width = Math.min(100, Math.max(0, pct)) + "%";
    dateEl.textContent = isFr
      ? "Quota quotidien UTC (" + dayUtc + ") · Plan gratuit : 100 000/jour"
      : "UTC daily quota (" + dayUtc + ") · Free plan: 100,000/day";

    if (pct >= 90 || status === "critical_90" || status === "limit_reached") {
      barEl.className = "usage-bar-fill usage-crit";
      pillEl.className = "pill pill-crit";
      const isLimit = reqs >= limit || status === "limit_reached";
      pillEl.textContent = isLimit
        ? (isFr ? "Limite atteinte" : "Limit Reached")
        : (isFr ? "Critique (90%+)" : "Critical (90%+)");
      const msg = isFr
        ? (isLimit
            ? "Limite gratuite de 100 000 requêtes/jour atteinte — connexion directe automatique activée jusqu'à minuit UTC, sauf passage au forfait Workers Paid (5 $/mois)."
            : "90 % de la limite gratuite quotidienne atteinte (" + reqs.toLocaleString() + " / 100 000). Au-delà de 100 000/jour, Andromeda passera en connexion directe sauf passage au forfait Workers Paid (5 $/mois).")
        : (isLimit
            ? "100,000/day free limit reached — direct fallback is active until midnight UTC unless upgraded to the $5/month Workers Paid plan."
            : "90% of today's 100,000 free requests used (" + reqs.toLocaleString() + " / 100,000). Exceeding 100,000/day triggers direct fallback unless upgraded to the $5/month Workers Paid plan.");
      alertEl.textContent = msg;
      alertEl.className = "usage-alert usage-alert-crit";
      maybeTriggerUsageLocalNotification(
        dayUtc,
        "90",
        isFr ? "Andromeda : Utilisation Worker à 90%+" : "Andromeda: Worker Usage at 90%+",
        msg
      );
    } else if (pct >= 70 || status === "warning_70") {
      barEl.className = "usage-bar-fill usage-warn";
      pillEl.className = "pill pill-warn";
      pillEl.textContent = isFr ? "Alerte (70%+)" : "Warning (70%+)";
      const msg = isFr
        ? "70 % de la limite gratuite quotidienne atteinte (" + reqs.toLocaleString() + " / 100 000). Au-delà de 100 000/jour, Andromeda passera en connexion directe sauf passage au forfait Workers Paid (5 $/mois)."
        : "70% of today's 100,000 free requests used (" + reqs.toLocaleString() + " / 100,000). Exceeding 100,000/day triggers direct fallback unless upgraded to the $5/month Workers Paid plan.";
      alertEl.textContent = msg;
      alertEl.className = "usage-alert usage-alert-warn";
      maybeTriggerUsageLocalNotification(
        dayUtc,
        "70",
        isFr ? "Andromeda : Utilisation Worker à 70%+" : "Andromeda: Worker Usage at 70%+",
        msg
      );
    } else {
      barEl.className = "usage-bar-fill usage-ok";
      pillEl.className = "pill pill-ok";
      pillEl.textContent = isFr ? "Normal" : "OK";
      alertEl.className = "usage-alert hidden";
    }
  } catch (e) {
    dateEl.textContent = e.message || (isFr ? "Impossible de charger l'utilisation." : "Could not load usage.");
  }
}

function startUsagePolling() {
  if (usagePollTimer) clearInterval(usagePollTimer);
  usagePollTimer = setInterval(() => {
    if (adminToken && !document.hidden) {
      refreshWorkerUsage();
    }
  }, 60000);
}

function stopUsagePolling() {
  if (usagePollTimer) {
    clearInterval(usagePollTimer);
    usagePollTimer = null;
  }
}

function renderAuthState() {
  if (isIOS && !isStandalone) {
    stopUsagePolling();
    $("iosInstallCard").classList.remove("hidden");
    $("loginCard").classList.add("hidden");
    $("dashWrap").classList.add("hidden");
    $("logoutBtn").classList.add("hidden");
    return;
  }
  $("iosInstallCard").classList.add("hidden");

  if (!adminToken) {
    stopUsagePolling();
    $("loginCard").classList.remove("hidden");
    $("dashWrap").classList.add("hidden");
    $("logoutBtn").classList.add("hidden");
  } else {
    $("loginCard").classList.add("hidden");
    $("dashWrap").classList.remove("hidden");
    $("logoutBtn").classList.remove("hidden");
    refreshPushStatus();
    refreshWorkerUsage();
    refreshRequests();
    refreshFeedbackReports();
    startUsagePolling();
  }
}

$("loginForm").addEventListener("submit", async (e) => {
  e.preventDefault();
  const btn = $("loginBtn");
  const errEl = $("loginErr");
  errEl.classList.add("hidden");
  btn.disabled = true;
  btn.textContent = "Signing in...";
  try {
    const resp = await fetch("/v1/admin/login", {
      method: "POST",
      headers: { "Content-Type": "application/json", Accept: "application/json" },
      body: JSON.stringify({ passcode: $("passcodeInput").value.trim(), deviceName: detectDeviceLabel() + " PWA" }),
    });
    const data = await resp.json().catch(() => ({}));
    if (!resp.ok || !data.ok) throw new Error(data.error || "Invalid passcode.");
    adminToken = data.adminToken;
    localStorage.setItem(TOKEN_KEY, adminToken);
    $("passcodeInput").value = "";
    renderAuthState();
  } catch (err) {
    errEl.textContent = err.message || "Sign-in failed.";
    errEl.classList.remove("hidden");
  } finally {
    btn.disabled = false;
    btn.textContent = "Sign In";
  }
});

$("enablePushBtn").addEventListener("click", async () => {
  clearFeedback();
  const btn = $("enablePushBtn");
  btn.disabled = true;
  btn.textContent = "Connecting...";
  try {
    const perm = await Notification.requestPermission();
    if (perm !== "granted") {
      throw new Error("Permission was not granted. Please tap Allow when prompted.");
    }
    const cfg = await apiFetch("/v1/admin/push/config");
    const reg = await ensureServiceWorker();
    let sub = await reg.pushManager.getSubscription();
    if (!sub) {
      sub = await reg.pushManager.subscribe({
        userVisibleOnly: true,
        applicationServerKey: b64UrlToUint8Array(cfg.vapidPublicKey),
      });
    }
    const subJson = sub.toJSON();
    await apiFetch("/v1/admin/push/subscribe", {
      method: "POST",
      body: {
        endpoint: subJson.endpoint,
        p256dh: subJson.keys.p256dh,
        auth: subJson.keys.auth,
        deviceLabel: detectDeviceLabel(),
      },
    });
    showFeedback("Connected! Tap 'Send Test Alert' to try it out.", false);
    await refreshPushStatus();
  } catch (e) {
    showFeedback(e.message || "Could not enable push notifications.", true);
  } finally {
    btn.disabled = false;
    btn.textContent = "Enable Push Notifications on This Phone";
  }
});

$("testPushBtn").addEventListener("click", async () => {
  clearFeedback();
  const btn = $("testPushBtn");
  btn.disabled = true;
  btn.textContent = "Sending...";
  try {
    await apiFetch("/v1/admin/notifications/test", { method: "POST", body: {} });
    showFeedback("Test push sent! You should see a notification in a second.", false);
  } catch (e) {
    showFeedback(e.message || "Failed to send test alert.", true);
  } finally {
    btn.disabled = false;
    btn.textContent = "Send Test Alert";
  }
});

$("disablePushBtn").addEventListener("click", async () => {
  clearFeedback();
  try {
    const reg = await ensureServiceWorker();
    const sub = reg ? await reg.pushManager.getSubscription() : null;
    if (sub) {
      const endpoint = sub.endpoint;
      await sub.unsubscribe().catch(() => {});
      await apiFetch("/v1/admin/push/unsubscribe", { method: "POST", body: { endpoint } }).catch(() => {});
    }
    showFeedback("Push alerts disabled on this phone.", false);
    await refreshPushStatus();
  } catch (e) {
    showFeedback(e.message || "Could not disable notifications.", true);
  }
});

$("copyAdminPassBtn").addEventListener("click", () => {
  if (!cachedAdminPasscode) return;
  const btn = $("copyAdminPassBtn");
  copyTextFast(cachedAdminPasscode).then(() => {
    btn.textContent = "Copied ✓";
    setTimeout(() => { btn.textContent = "Copy Passcode"; }, 1800);
  });
});
$("toggleAdminPassBtn").addEventListener("click", () => {
  adminPassVisible = !adminPassVisible;
  renderAdminPasscodeCard();
});
$("refreshBtn").addEventListener("click", () => refreshRequests());
$("usageRefreshBtn").addEventListener("click", () => refreshWorkerUsage());
$("fbRefreshBtn").addEventListener("click", () => refreshFeedbackReports());
$("fbFilterBar").querySelectorAll("[data-fb-filter]").forEach((btn) => {
  btn.addEventListener("click", () => {
    activeFbFilter = btn.getAttribute("data-fb-filter") || "all";
    refreshFeedbackReports();
  });
});
if (isFr) {
  $("usageTitle").textContent = "Utilisation Cloudflare Worker";
  $("usageRefreshBtn").textContent = "Actualiser";
  $("fbTitle").textContent = "Signalements et avis";
  $("fbRefreshBtn").textContent = "Actualiser";
}
$("logoutBtn").addEventListener("click", () => {
  adminToken = "";
  cachedAdminPasscode = "";
  adminPassVisible = false;
  renderAdminPasscodeCard();
  localStorage.removeItem(TOKEN_KEY);
  renderAuthState();
});

renderAuthState();
</script>
</body>
</html>`;
}
