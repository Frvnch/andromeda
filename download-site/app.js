/**
 * Andromeda Download Portal — Dynamic `latest.json` loader, smart device detector,
 * EN/FR localization, categorized changelog badges, clipboard helpers, and offline fallback.
 */
(function () {
  "use strict";

  const CONFIG = {
    githubRepo: "Frvnch/andromeda",
    releasesLatestPage: "https://github.com/Frvnch/andromeda/releases/latest",
    cloudManifestUrl: "https://andromeda-cloud.andromeda-cinema.workers.dev/releases/latest.json",
    pwaAppUrl: "https://andromeda-cloud.andromeda-cinema.workers.dev/",
    shortPortalDisplay: "frvnch.github.io/andromeda",
  };

  const I18N = {
    en: {
      pageTitle: "Andromeda — Download",
      navWhatsNew: "What's New",
      heroTagline: "Your personal cinema across Mac, Chromecast, and iPhone.",
      loadingVersion: "Checking latest release…",
      latestReleaseFallback: "Latest Release on GitHub",
      smartCtaDefault: "Choose Your Device",
      smartCtaMac: "Download for Mac",
      smartCtaAndroid: "Download for Android TV",
      smartCtaIos: "Open Web App",
      smartCtaWeb: "Open Web App",
      allPlatformsBtn: "All Platforms",
      detectedMac: "Detected macOS — ready to download the native Apple Silicon app.",
      detectedIos: "Detected iPhone / iPad — launch the full-screen Safari Web App.",
      detectedAndroid: "Detected Android / TV — ready to download the signed APK.",
      detectedWeb: "Choose your preferred platform below or launch the Web App instantly.",
      fallbackNotice: "Live release details are temporarily unreachable. Direct links below open our GitHub Releases page.",
      openReleasesPage: "Open GitHub Releases →",
      platformsTitle: "Install Andromeda",
      platformsSubtitle: "Pick your device below. Everything stays automatically synced with your Andromeda account.",
      recommendedBadge: "Recommended",
      macKicker: "Apple Silicon · macOS 13+",
      macTitle: "macOS Desktop App",
      macDesc: "Native hardware-accelerated cinema player with AirPlay, Picture-in-Picture, and built-in auto-updates.",
      macDownloadBtn: "Download for Mac (.dmg)",
      macDownloadZipBtn: "Download for Mac (.zip)",
      macDownloadFallback: "Get Mac App on GitHub",
      macZipAlt: "Updater .zip",
      copySha: "Copy SHA-256",
      copied: "Copied!",
      copyBtn: "Copy",
      macGuideTitle: "First-time open on Mac (2 quick steps)",
      macStep1: "Open the downloaded <code>.dmg</code> and drag <strong>Andromeda</strong> into <strong>Applications</strong>.",
      macStep2: "The first time only, <strong>Right-Click</strong> Andromeda in Applications → click <strong>Open</strong> → confirm <strong>Open</strong>.",
      macTerminalHint: "Or clear macOS quarantine once in Terminal:",
      macUpdateNote: "Future updates verify automatically via Ed25519 + SHA-256 and install inside the app.",
      tvKicker: "Google TV · Chromecast · Android 8+",
      tvTitle: "Chromecast / Android TV",
      tvDesc: "Smooth 60 FPS remote-first TV experience with surround audio decoding and automatic in-app upgrades.",
      tvDownloadBtn: "Download APK",
      tvDownloadFallback: "Get TV APK on GitHub",
      tvBoxTitle: "Easy TV Install",
      tvDirectLinkLabel: "Direct APK link for Downloader app:",
      tvQrCaption: "Scan with phone or type the link in Downloader on your TV.",
      tvStep1: "Install the free <strong>Downloader</strong> app from Google Play on your TV (or use a file manager) and open the link above.",
      tvStep2: "When prompted once, enable <strong>\"Install unknown apps\"</strong> for Downloader, then tap <strong>Install</strong>.",
      tvStep3: "All future updates download and install automatically inside Andromeda—no sideloading needed again.",
      pwaKicker: "iPhone · iPad · Mac Safari",
      pwaTitle: "iPhone, iPad & Mac Web App",
      pwaDesc: "Instant full-screen cinema app with zero App Store required. Always runs the latest version automatically.",
      pwaLaunchBtn: "Open Web App",
      pwaAutoBadge: "Auto-updated · Instant launch",
      pwaIosTitle: "iPhone & iPad (Safari)",
      pwaIosStep1: "Open Andromeda in <strong>Safari</strong> and tap the <strong>Share</strong> button.",
      pwaIosStep2: "Scroll down and tap <strong>Add to Home Screen</strong> → <strong>Add</strong>.",
      pwaMacTitle: "Mac (Safari)",
      pwaMacStep1: "Open Andromeda in <strong>Safari</strong>.",
      pwaMacStep2: "Click <strong>File → Add to Dock…</strong> in the top menu bar.",
      windowsTitle: "Windows Desktop",
      windowsSub: "Native installer planned for a future release",
      comingSoonBadge: "Coming Soon",
      changelogTitle: "What's New",
      loadingNotes: "Loading release notes…",
      noNotesFallback: "See the latest release notes and binaries directly on GitHub Releases.",
      viewAllReleases: "View full release history on GitHub →",
      footerNote: "Verified SHA-256 & Ed25519 releases · Private personal cinema",
      buildPrefix: "Build",
      releasedPrefix: "Released",
      categories: {
        feature: "New Feature",
        option: "New Option",
        performance: "Performance",
        ui: "UI & Design",
        fix: "Bug Fix",
      },
      summaryTags: {
        default: "Latest Release",
        featurePerf: "New Features & Performance",
        featureUi: "New Features & Design",
        featureOption: "New Features & Options",
        featureFix: "New Features & Fixes",
        feature: "New Features",
        perfUi: "Performance & Design",
        perfFix: "Performance & Stability",
        perf: "Performance Boost",
        optionUi: "New Options & Design",
        optionFix: "New Options & Fixes",
        option: "New Options",
        uiFix: "Design & Stability",
        ui: "UI & Design Refresh",
        fix: "Bug Fixes & Stability",
      },
    },
    fr: {
      pageTitle: "Andromeda — Téléchargement",
      navWhatsNew: "Nouveautés",
      heroTagline: "Votre cinéma personnel sur Mac, Chromecast et iPhone.",
      loadingVersion: "Vérification de la dernière version…",
      latestReleaseFallback: "Dernière version sur GitHub",
      smartCtaDefault: "Choisir votre appareil",
      smartCtaMac: "Télécharger pour Mac",
      smartCtaAndroid: "Télécharger pour Android TV",
      smartCtaIos: "Ouvrir l'app Web",
      smartCtaWeb: "Ouvrir l'app Web",
      allPlatformsBtn: "Toutes les plateformes",
      detectedMac: "macOS détecté — prêt à télécharger l'application native Apple Silicon.",
      detectedIos: "iPhone / iPad détecté — ouvrez l'application Web plein écran dans Safari.",
      detectedAndroid: "Android / TV détecté — prêt à télécharger l'APK signé.",
      detectedWeb: "Choisissez votre appareil ci-dessous ou ouvrez l'application Web instantanément.",
      fallbackNotice: "Les détails de version en direct sont temporairement inaccessibles. Les boutons ci-dessous ouvrent notre page GitHub Releases.",
      openReleasesPage: "Ouvrir GitHub Releases →",
      platformsTitle: "Installer Andromeda",
      platformsSubtitle: "Choisissez votre appareil ci-dessous. Tout reste synchronisé automatiquement avec votre compte Andromeda.",
      recommendedBadge: "Recommandé",
      macKicker: "Apple Silicon · macOS 13+",
      macTitle: "Application macOS",
      macDesc: "Lecteur cinéma natif accéléré matériellement avec AirPlay, Picture-in-Picture et mises à jour intégrées.",
      macDownloadBtn: "Télécharger pour Mac (.dmg)",
      macDownloadZipBtn: "Télécharger pour Mac (.zip)",
      macDownloadFallback: "Télécharger pour Mac sur GitHub",
      macZipAlt: "Archive .zip",
      copySha: "Copier SHA-256",
      copied: "Copié !",
      copyBtn: "Copier",
      macGuideTitle: "Première ouverture sur Mac (2 étapes simples)",
      macStep1: "Ouvrez le fichier <code>.dmg</code> téléchargé et glissez <strong>Andromeda</strong> dans <strong>Applications</strong>.",
      macStep2: "La première fois seulement, faites <strong>Clic droit</strong> sur Andromeda dans Applications → <strong>Ouvrir</strong> → confirmez <strong>Ouvrir</strong>.",
      macTerminalHint: "Ou retirez la quarantaine macOS une seule fois dans le Terminal :",
      macUpdateNote: "Les prochaines mises à jour sont vérifiées automatiquement (Ed25519 + SHA-256) et s'installent depuis l'application.",
      tvKicker: "Google TV · Chromecast · Android 8+",
      tvTitle: "Chromecast / Android TV",
      tvDesc: "Interface télécommande fluide à 60 FPS avec décodage audio surround et mises à jour automatiques intégrées.",
      tvDownloadBtn: "Télécharger l'APK",
      tvDownloadFallback: "Télécharger l'APK sur GitHub",
      tvBoxTitle: "Installation facile sur TV",
      tvDirectLinkLabel: "Lien direct APK pour l'app Downloader :",
      tvQrCaption: "Scannez avec votre téléphone ou saisissez le lien dans Downloader sur votre TV.",
      tvStep1: "Installez l'app gratuite <strong>Downloader</strong> depuis Google Play sur votre TV (ou un gestionnaire de fichiers) et ouvrez le lien ci-dessus.",
      tvStep2: "Lors de la première demande, autorisez <strong>« Installer des applications inconnues »</strong> pour Downloader, puis cliquez sur <strong>Installer</strong>.",
      tvStep3: "Toutes les mises à jour suivantes se téléchargent et s'installent automatiquement dans Andromeda.",
      pwaKicker: "iPhone · iPad · Mac Safari",
      pwaTitle: "App Web iPhone, iPad & Mac",
      pwaDesc: "Application plein écran instantanée sans App Store. Toujours à jour automatiquement.",
      pwaLaunchBtn: "Ouvrir l'app Web",
      pwaAutoBadge: "Toujours à jour · Lancement instantané",
      pwaIosTitle: "iPhone & iPad (Safari)",
      pwaIosStep1: "Ouvrez Andromeda dans <strong>Safari</strong> puis touchez le bouton <strong>Partager</strong>.",
      pwaIosStep2: "Faites défiler et touchez <strong>Sur l'écran d'accueil</strong> → <strong>Ajouter</strong>.",
      pwaMacTitle: "Mac (Safari)",
      pwaMacStep1: "Ouvrez Andromeda dans <strong>Safari</strong>.",
      pwaMacStep2: "Cliquez sur <strong>Fichier → Ajouter au Dock…</strong> dans la barre de menus.",
      windowsTitle: "Windows (PC)",
      windowsSub: "Installateur natif prévu dans une prochaine version",
      comingSoonBadge: "Bientôt disponible",
      changelogTitle: "Nouveautés",
      loadingNotes: "Chargement des notes de version…",
      noNotesFallback: "Consultez les notes de version et téléchargements directement sur GitHub Releases.",
      viewAllReleases: "Voir tout l'historique sur GitHub →",
      footerNote: "Versions vérifiées SHA-256 & Ed25519 · Cinéma personnel privé",
      buildPrefix: "Build",
      releasedPrefix: "Publié le",
      categories: {
        feature: "Nouveauté",
        option: "Nouvelle option",
        performance: "Performance",
        ui: "Interface",
        fix: "Correctif",
      },
      summaryTags: {
        default: "Dernière version",
        featurePerf: "Nouveautés & Performance",
        featureUi: "Nouveautés & Interface",
        featureOption: "Nouveautés & Options",
        featureFix: "Nouveautés & Correctifs",
        feature: "Nouvelles fonctionnalités",
        perfUi: "Performance & Interface",
        perfFix: "Performance & Stabilité",
        perf: "Améliorations de performance",
        optionUi: "Options & Interface",
        optionFix: "Options & Correctifs",
        option: "Nouvelles options",
        uiFix: "Interface & Stabilité",
        ui: "Interface & Design",
        fix: "Correctifs & Stabilité",
      },
    },
  };

  const ICON_DOWNLOAD =
    '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><polyline points="7 10 12 15 17 10"/><line x1="12" y1="15" x2="12" y2="3"/></svg>';
  const ICON_EXTERNAL =
    '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"/><polyline points="15 3 21 3 21 9"/><line x1="10" y1="14" x2="21" y2="3"/></svg>';

  const state = {
    lang: detectInitialLanguage(),
    os: detectDeviceOs(),
    manifest: null,
    isFallback: false,
  };

  function getQueryParam(key) {
    try {
      return new URLSearchParams(window.location.search).get(key);
    } catch {
      return null;
    }
  }

  function detectInitialLanguage() {
    const param = (getQueryParam("lang") || "").toLowerCase();
    if (param === "fr" || param === "en") return param;
    try {
      const saved = localStorage.getItem("andromeda_dl_lang");
      if (saved === "fr" || saved === "en") return saved;
    } catch {
      // Ignore storage failures
    }
    const langs = Array.isArray(navigator.languages) && navigator.languages.length
      ? navigator.languages
      : [navigator.language || "en"];
    return langs.some((l) => String(l).toLowerCase().startsWith("fr")) ? "fr" : "en";
  }

  function detectDeviceOs() {
    const override = (getQueryParam("os") || "").toLowerCase();
    if (["mac", "ios", "android", "web"].includes(override)) return override;
    const ua = navigator.userAgent || "";
    const platform = navigator.platform || "";
    const maxTouch = navigator.maxTouchPoints || 0;
    if (/iPhone|iPad|iPod/i.test(ua) || (/Mac/i.test(platform) && maxTouch > 1)) {
      return "ios";
    }
    if (/Android|GoogleTV|AFT|BRAVIA|SmartTV/i.test(ua)) {
      return "android";
    }
    if (/Mac/i.test(platform) || /Macintosh/i.test(ua)) {
      return "mac";
    }
    return "web";
  }

  function normalizeCategory(raw) {
    const s = String(raw || "").trim().toLowerCase();
    if (["feature", "feat", "new", "new_feature"].includes(s)) return "feature";
    if (["option", "opt", "setting", "new_option"].includes(s)) return "option";
    if (["performance", "perf", "speed"].includes(s)) return "performance";
    if (["ui", "design", "interface", "ux"].includes(s)) return "ui";
    if (["fix", "bug", "bugfix", "bug_fix", "hotfix"].includes(s)) return "fix";
    return null;
  }

  function parseTaggedNotes(notesText) {
    const out = [];
    for (const rawLine of String(notesText || "").split(/\r?\n/)) {
      const cleaned = rawLine.trim().replace(/^[-*•]\s*/, "");
      if (!cleaned) continue;
      const m = cleaned.match(/^\[([a-zA-Z_-]+)\]\s*(.+)$/);
      if (!m) continue;
      const cat = normalizeCategory(m[1]);
      const text = m[2].trim();
      if (cat && text) out.push({ category: cat, en: text, fr: "" });
    }
    return out;
  }

  function resolveChanges(manifest) {
    if (!manifest) return [];
    if (Array.isArray(manifest.changes) && manifest.changes.length > 0) {
      return manifest.changes
        .map((c) => ({
          category: normalizeCategory(c.category) || "fix",
          en: String(c.en || c.text || "").trim(),
          fr: String(c.fr || "").trim(),
        }))
        .filter((c) => c.en || c.fr);
    }
    return parseTaggedNotes(manifest.notes);
  }

  function computeSummaryTag(changes, dict) {
    const cats = new Set(changes.map((c) => c.category));
    if (cats.size === 0) return dict.summaryTags.default;
    const f = cats.has("feature"), o = cats.has("option"), p = cats.has("performance"), u = cats.has("ui"), x = cats.has("fix");
    if (f && p) return dict.summaryTags.featurePerf;
    if (f && u) return dict.summaryTags.featureUi;
    if (f && o) return dict.summaryTags.featureOption;
    if (f && x) return dict.summaryTags.featureFix;
    if (f) return dict.summaryTags.feature;
    if (p && u) return dict.summaryTags.perfUi;
    if (p && x) return dict.summaryTags.perfFix;
    if (p) return dict.summaryTags.perf;
    if (o && u) return dict.summaryTags.optionUi;
    if (o && x) return dict.summaryTags.optionFix;
    if (o) return dict.summaryTags.option;
    if (u && x) return dict.summaryTags.uiFix;
    if (u) return dict.summaryTags.ui;
    return dict.summaryTags.fix;
  }

  function formatBytes(bytes) {
    const n = Number(bytes);
    if (!Number.isFinite(n) || n <= 0) return "";
    const mb = n / (1024 * 1024);
    return mb >= 1 ? `${mb.toFixed(1)} MB` : `${Math.max(1, Math.round(n / 1024))} KB`;
  }

  function formatDate(isoString, lang) {
    if (!isoString) return "";
    const d = new Date(isoString);
    if (Number.isNaN(d.getTime())) return "";
    try {
      return new Intl.DateTimeFormat(lang === "fr" ? "fr-CA" : "en-US", {
        year: "numeric",
        month: "short",
        day: "numeric",
      }).format(d);
    } catch {
      return isoString.slice(0, 10);
    }
  }

  function isSafeUrl(u) {
    const s = String(u || "").trim();
    return s.startsWith("https://") || s.startsWith("http://127.0.0.1") || s.startsWith("http://localhost");
  }

  function hasAnyDownloadUrl(m) {
    if (!m || !m.platforms) return false;
    return isSafeUrl(m.platforms.mac?.dmgUrl) ||
      isSafeUrl(m.platforms.mac?.downloadUrl) ||
      isSafeUrl(m.platforms.androidTv?.downloadUrl);
  }

  async function fetchJsonWithTimeout(url, timeoutMs = 6000) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    try {
      const resp = await fetch(url, { cache: "no-store", signal: controller.signal });
      if (!resp.ok) throw new Error(`HTTP ${resp.status}`);
      return await resp.json();
    } finally {
      clearTimeout(timer);
    }
  }

  function manifestFromGithubApi(release) {
    if (!release || typeof release !== "object" || !release.tag_name) return null;
    const assets = Array.isArray(release.assets) ? release.assets : [];
    const findAsset = (suffix) => assets.find((a) => String(a.name || "").toLowerCase().endsWith(suffix));
    const macDmg = findAsset(".dmg");
    const macZip = findAsset("macos.zip") || findAsset(".zip");
    const apk = findAsset(".apk");
    const version = String(release.tag_name).replace(/^v/, "").trim();
    const buildMatch = String(release.body || "").match(/Build\s+(\d+)/i);
    const changes = parseTaggedNotes(release.body || "");
    return {
      version,
      versionCode: buildMatch ? Number.parseInt(buildMatch[1], 10) : 0,
      pub_date: release.published_at || "",
      notes: changes.map((c) => `[${c.category}] ${c.en}`).join("\n"),
      changes,
      platforms: {
        mac: {
          downloadUrl: macZip?.browser_download_url || "",
          dmgUrl: macDmg?.browser_download_url || "",
          sha256: "",
          sizeBytes: macDmg?.size || macZip?.size || 0,
        },
        androidTv: {
          downloadUrl: apk?.browser_download_url || "",
          sha256: "",
          sizeBytes: apk?.size || 0,
        },
      },
    };
  }

  async function loadManifest() {
    const explicitManifest = getQueryParam("manifest");
    if (explicitManifest) {
      if (explicitManifest === "offline") {
        throw new Error("Simulated offline mode");
      }
      const data = await fetchJsonWithTimeout(explicitManifest, 5000);
      if (!data || !data.version) throw new Error("Invalid manifest");
      return data;
    }

    const isLocalHost = ["localhost", "127.0.0.1"].includes(window.location.hostname);
    const candidates = isLocalHost
      ? ["./latest.json", CONFIG.cloudManifestUrl]
      : [CONFIG.cloudManifestUrl, "./latest.json"];

    let bestPartial = null;
    for (const url of candidates) {
      try {
        const data = await fetchJsonWithTimeout(url, 5500);
        if (data && data.version) {
          if (hasAnyDownloadUrl(data)) return data;
          if (!bestPartial) bestPartial = data;
        }
      } catch {
        // Try next candidate
      }
    }

    // Fallback to CORS-enabled official GitHub Releases API
    try {
      const ghRelease = await fetchJsonWithTimeout(
        `https://api.github.com/repos/${CONFIG.githubRepo}/releases/latest`,
        5500
      );
      const ghManifest = manifestFromGithubApi(ghRelease);
      if (ghManifest && ghManifest.version) {
        // Merge localized changes from cloud/local manifest if version matches
        if (bestPartial && bestPartial.version === ghManifest.version && Array.isArray(bestPartial.changes) && bestPartial.changes.length) {
          ghManifest.changes = bestPartial.changes;
          ghManifest.notes = bestPartial.notes || ghManifest.notes;
        }
        return ghManifest;
      }
    } catch {
      // Ignore if no GitHub Release exists yet or offline
    }

    if (bestPartial) return bestPartial;
    throw new Error("Unable to load release manifest");
  }

  async function copyText(text, triggerBtn) {
    if (!text) return;
    try {
      if (navigator.clipboard && navigator.clipboard.writeText) {
        await navigator.clipboard.writeText(text);
      } else {
        const ta = document.createElement("textarea");
        ta.value = text;
        ta.style.position = "fixed";
        ta.style.opacity = "0";
        document.body.appendChild(ta);
        ta.select();
        document.execCommand("copy");
        document.body.removeChild(ta);
      }
      if (triggerBtn) {
        const prev = triggerBtn.dataset.prevLabel || triggerBtn.textContent;
        triggerBtn.dataset.prevLabel = prev;
        triggerBtn.textContent = I18N[state.lang].copied;
        triggerBtn.classList.add("is-copied");
        clearTimeout(triggerBtn._copyTimer);
        triggerBtn._copyTimer = setTimeout(() => {
          triggerBtn.textContent = triggerBtn.dataset.prevLabel || I18N[state.lang].copyBtn;
          triggerBtn.classList.remove("is-copied");
        }, 1800);
      }
    } catch {
      // Ignore clipboard permission errors
    }
  }

  function applyStaticTranslations() {
    const dict = I18N[state.lang];
    document.documentElement.lang = state.lang;
    document.title = dict.pageTitle;

    document.querySelectorAll(".lang-btn").forEach((btn) => {
      btn.setAttribute("aria-pressed", btn.dataset.lang === state.lang ? "true" : "false");
    });

    document.querySelectorAll("[data-i18n]").forEach((el) => {
      const key = el.getAttribute("data-i18n");
      if (!key || !(key in dict)) return;
      const val = dict[key];
      if (typeof val !== "string") return;
      if (val.includes("<")) {
        el.innerHTML = val;
      } else {
        el.textContent = val;
      }
    });
  }

  function renderSmartHeroAndCards() {
    const dict = I18N[state.lang];
    const m = state.manifest;
    const mac = m?.platforms?.mac || {};
    const tv = m?.platforms?.androidTv || {};

    const macDmgUrl = isSafeUrl(mac.dmgUrl) ? mac.dmgUrl : "";
    const macZipUrl = isSafeUrl(mac.downloadUrl) ? mac.downloadUrl : "";
    const macPrimaryUrl = macDmgUrl || macZipUrl || CONFIG.releasesLatestPage;
    const tvApkUrl = isSafeUrl(tv.downloadUrl) ? tv.downloadUrl : CONFIG.releasesLatestPage;

    // 1. Version Pill
    const versionPill = document.getElementById("versionPill");
    const versionText = document.getElementById("versionText");
    if (m && m.version) {
      versionPill.classList.remove("is-fallback");
      const parts = [`v${m.version}`];
      if (m.versionCode > 0) parts.push(`${dict.buildPrefix} ${m.versionCode}`);
      const prettyDate = formatDate(m.pub_date, state.lang);
      if (prettyDate) parts.push(prettyDate);
      versionText.textContent = parts.join(" · ");
    } else {
      versionPill.classList.add("is-fallback");
      versionText.textContent = dict.latestReleaseFallback;
    }

    // Fallback banner visibility
    const fallbackBanner = document.getElementById("fallbackBanner");
    fallbackBanner.hidden = !state.isFallback;

    // 2. Smart OS-Detecting CTA & Recommended Card Highlight
    const smartBtn = document.getElementById("smartCtaBtn");
    const smartIcon = document.getElementById("smartCtaIcon");
    const smartLabel = document.getElementById("smartCtaLabel");
    const detectedNote = document.getElementById("detectedNote");

    document.querySelectorAll(".platform-card").forEach((c) => c.classList.remove("is-recommended"));
    document.querySelectorAll("[data-recommended-for]").forEach((p) => { p.hidden = true; });

    const highlightPlatform = (plat) => {
      const card = document.querySelector(`.platform-card[data-platform="${plat}"]`);
      const pill = document.querySelector(`[data-recommended-for="${plat}"]`);
      if (card) card.classList.add("is-recommended");
      if (pill) pill.hidden = false;
    };

    if (state.os === "mac") {
      highlightPlatform("mac");
      smartIcon.innerHTML = ICON_DOWNLOAD;
      smartLabel.textContent = m?.version ? `${dict.smartCtaMac} (v${m.version})` : dict.smartCtaMac;
      smartBtn.href = macPrimaryUrl;
      smartBtn.removeAttribute("target");
      detectedNote.textContent = dict.detectedMac;
    } else if (state.os === "android") {
      highlightPlatform("android");
      smartIcon.innerHTML = ICON_DOWNLOAD;
      smartLabel.textContent = m?.version ? `${dict.smartCtaAndroid} (v${m.version})` : dict.smartCtaAndroid;
      smartBtn.href = tvApkUrl;
      smartBtn.removeAttribute("target");
      detectedNote.textContent = dict.detectedAndroid;
    } else if (state.os === "ios") {
      highlightPlatform("pwa");
      smartIcon.innerHTML = ICON_EXTERNAL;
      smartLabel.textContent = dict.smartCtaIos;
      smartBtn.href = CONFIG.pwaAppUrl;
      smartBtn.target = "_blank";
      smartBtn.rel = "noopener noreferrer";
      detectedNote.textContent = dict.detectedIos;
    } else {
      highlightPlatform("pwa");
      smartIcon.innerHTML = ICON_EXTERNAL;
      smartLabel.textContent = dict.smartCtaWeb;
      smartBtn.href = CONFIG.pwaAppUrl;
      smartBtn.target = "_blank";
      smartBtn.rel = "noopener noreferrer";
      detectedNote.textContent = dict.detectedWeb;
    }

    // 3. macOS Card
    const macBtn = document.getElementById("macDownloadBtn");
    const macLabel = document.getElementById("macDownloadLabel");
    const macSizeChip = document.getElementById("macSizeChip");
    const macZipLink = document.getElementById("macZipLink");
    const macShaBtn = document.getElementById("macShaBtn");

    macBtn.href = macPrimaryUrl;
    if (macDmgUrl) {
      macLabel.textContent = dict.macDownloadBtn;
      macBtn.removeAttribute("target");
    } else if (macZipUrl) {
      macLabel.textContent = dict.macDownloadZipBtn;
      macBtn.removeAttribute("target");
    } else {
      macLabel.textContent = dict.macDownloadFallback;
      macBtn.target = "_blank";
      macBtn.rel = "noopener noreferrer";
    }

    const macSize = formatBytes(mac.sizeBytes);
    macSizeChip.textContent = macSize;
    macSizeChip.hidden = !macSize;

    if (macDmgUrl && macZipUrl && macZipUrl !== macDmgUrl) {
      macZipLink.href = macZipUrl;
      macZipLink.hidden = false;
    } else {
      macZipLink.hidden = true;
    }

    if (mac.sha256) {
      macShaBtn.hidden = false;
      macShaBtn.dataset.sha = mac.sha256;
      macShaBtn.title = mac.sha256;
      macShaBtn.textContent = `${dict.copySha} (${mac.sha256.slice(0, 8)}…)`;
      macShaBtn.dataset.prevLabel = macShaBtn.textContent;
    } else {
      macShaBtn.hidden = true;
    }

    // 4. Android TV Card + QR Code
    const tvBtn = document.getElementById("tvDownloadBtn");
    const tvLabel = document.getElementById("tvDownloadLabel");
    const tvSizeChip = document.getElementById("tvSizeChip");
    const tvShaBtn = document.getElementById("tvShaBtn");
    const tvUrlInput = document.getElementById("tvDirectUrlInput");
    const tvQrContainer = document.getElementById("tvQrContainer");

    tvBtn.href = tvApkUrl;
    if (isSafeUrl(tv.downloadUrl)) {
      tvLabel.textContent = dict.tvDownloadBtn;
      tvBtn.removeAttribute("target");
    } else {
      tvLabel.textContent = dict.tvDownloadFallback;
      tvBtn.target = "_blank";
      tvBtn.rel = "noopener noreferrer";
    }

    const tvSize = formatBytes(tv.sizeBytes);
    tvSizeChip.textContent = tvSize;
    tvSizeChip.hidden = !tvSize;

    if (tv.sha256) {
      tvShaBtn.hidden = false;
      tvShaBtn.dataset.sha = tv.sha256;
      tvShaBtn.title = tv.sha256;
      tvShaBtn.textContent = `${dict.copySha} (${tv.sha256.slice(0, 8)}…)`;
      tvShaBtn.dataset.prevLabel = tvShaBtn.textContent;
    } else {
      tvShaBtn.hidden = true;
    }

    tvUrlInput.value = tvApkUrl;
    document.getElementById("shortPortalUrl").textContent = CONFIG.shortPortalDisplay;
    if (window.AndromedaQr && typeof window.AndromedaQr.renderQrSvg === "function") {
      tvQrContainer.innerHTML = window.AndromedaQr.renderQrSvg(tvApkUrl);
    }

    // 5. PWA Card URL
    document.getElementById("pwaLaunchBtn").href = CONFIG.pwaAppUrl;

    // 6. Live Categorized What's New Changelog
    renderChangelog();
  }

  function renderChangelog() {
    const dict = I18N[state.lang];
    const m = state.manifest;
    const versionBadge = document.getElementById("changelogVersionBadge");
    const dateLine = document.getElementById("changelogDateLine");
    const summaryPill = document.getElementById("highlightSummaryPill");
    const listEl = document.getElementById("changesList");

    const changes = resolveChanges(m);

    if (m && m.version) {
      versionBadge.textContent = m.versionCode > 0 ? `v${m.version} · ${dict.buildPrefix} ${m.versionCode}` : `v${m.version}`;
      versionBadge.hidden = false;
      const dStr = formatDate(m.pub_date, state.lang);
      dateLine.textContent = dStr ? `${dict.releasedPrefix} ${dStr}` : "";
    } else {
      versionBadge.hidden = true;
      dateLine.textContent = "";
    }

    listEl.innerHTML = "";
    if (changes.length === 0) {
      summaryPill.hidden = true;
      const li = document.createElement("li");
      li.className = "change-skeleton";
      li.textContent = dict.noNotesFallback;
      listEl.appendChild(li);
      return;
    }

    summaryPill.textContent = computeSummaryTag(changes, dict);
    summaryPill.hidden = false;

    for (const item of changes) {
      const li = document.createElement("li");
      li.className = "change-row";

      const badge = document.createElement("span");
      badge.className = `cat-badge cat-${item.category}`;
      badge.textContent = dict.categories[item.category] || dict.categories.fix;

      const desc = document.createElement("span");
      desc.className = "change-text";
      desc.textContent = state.lang === "fr"
        ? (item.fr || item.en)
        : (item.en || item.fr);

      li.appendChild(badge);
      li.appendChild(desc);
      listEl.appendChild(li);
    }
  }

  function bindEvents() {
    document.querySelectorAll(".lang-btn").forEach((btn) => {
      btn.addEventListener("click", () => {
        const nextLang = btn.dataset.lang;
        if (nextLang !== "en" && nextLang !== "fr") return;
        state.lang = nextLang;
        try {
          localStorage.setItem("andromeda_dl_lang", nextLang);
        } catch {
          // Ignore
        }
        applyStaticTranslations();
        renderSmartHeroAndCards();
      });
    });

    document.getElementById("macShaBtn").addEventListener("click", (e) => {
      const btn = e.currentTarget;
      copyText(btn.dataset.sha || "", btn);
    });

    document.getElementById("tvShaBtn").addEventListener("click", (e) => {
      const btn = e.currentTarget;
      copyText(btn.dataset.sha || "", btn);
    });

    document.getElementById("copyTvUrlBtn").addEventListener("click", (e) => {
      const val = document.getElementById("tvDirectUrlInput").value;
      copyText(val, e.currentTarget);
    });

    document.querySelectorAll("[data-copy-target]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const target = document.getElementById(btn.getAttribute("data-copy-target"));
        if (target) copyText(target.textContent.trim(), btn);
      });
    });
  }

  async function init() {
    bindEvents();
    applyStaticTranslations();
    try {
      state.manifest = await loadManifest();
      state.isFallback = false;
    } catch {
      state.manifest = null;
      state.isFallback = true;
    }
    renderSmartHeroAndCards();
  }

  init();
})();
