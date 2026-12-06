/**
 * Andromeda Native Download Website — Dynamic cache-busted `latest.json` loader,
 * smart OS detection (macOS, Windows, Android / TV), EN/FR localization,
 * Downloader code support, and live categorized What's New changelog.
 */
(function () {
  "use strict";

  // Permanent AFTVnews Downloader short code for https://github.com/Frvnch/andromeda/releases/latest/download/Andromeda-TV.apk
  const DOWNLOADER_CODE = "6930254";

  const CONFIG = {
    githubRepo: "Frvnch/andromeda",
    releasesLatestPage: "https://github.com/Frvnch/andromeda/releases/latest",
    permanentApkUrl: "https://github.com/Frvnch/andromeda/releases/latest/download/Andromeda-TV.apk",
    githubLatestManifestUrl: "https://github.com/Frvnch/andromeda/releases/latest/download/latest.json",
    cloudManifestUrl: "https://andromeda-cloud.andromeda-cinema.workers.dev/releases/latest.json",
  };

  const I18N = {
    en: {
      pageTitle: "Andromeda — Download",
      navWhatsNew: "What's New",
      heroTagline: "Your personal cinema across Mac, Windows, and Chromecast / Android TV.",
      loadingVersion: "Checking latest release…",
      latestReleaseFallback: "Latest Release on GitHub",
      smartCtaDefault: "Choose Your Platform",
      smartCtaMac: "Download for Mac",
      smartCtaWindows: "Download for Windows",
      smartCtaAndroid: "Download APK",
      allPlatformsBtn: "All Platforms",
      detectedMac: "Detected macOS — ready to download the native Apple Silicon app.",
      detectedWindows: "Detected Windows — ready to download the native Windows installer.",
      detectedAndroid: "Detected Android / TV — ready to download the signed TV APK.",
      detectedOther: "Andromeda runs natively on Mac, Windows, and Chromecast / Android TV.",
      fallbackNotice: "Live release details are temporarily unreachable. Direct links below open our GitHub Releases page.",
      openReleasesPage: "Open GitHub Releases →",
      platformsTitle: "Download Andromeda",
      platformsSubtitle: "Native apps for Mac, Windows, and TV — all automatically synced with your Andromeda account.",
      recommendedBadge: "Recommended",
      macKicker: "Apple Silicon · macOS 13+",
      macTitle: "macOS Desktop App",
      macDesc: "Native hardware-accelerated cinema player with AirPlay, Picture-in-Picture, and built-in auto-updates.",
      macDownloadBtn: "Download for Mac",
      macDownloadFallback: "Get Mac App on GitHub",
      macInstallerChip: "macOS Installer (.dmg)",
      macGuideTitle: "First-time open on Mac",
      macStep1: "Open the downloaded <code>.dmg</code> and drag <strong>Andromeda</strong> into <strong>Applications</strong>.",
      macStep2: "First time only: <strong>Right-Click</strong> Andromeda in Applications → click <strong>Open</strong> (or run <code>xattr -cr /Applications/Andromeda.app</code>).",
      macUpdateNote: "Future updates download and install automatically inside Andromeda.",
      winKicker: "Windows 10 / 11 · 64-bit",
      winTitle: "Windows Desktop App",
      winDesc: "Native desktop cinema app with dark obsidian UI, cloud profile sync, and automatic in-app updates.",
      winDownloadBtn: "Download for Windows",
      winDownloadFallback: "Get Windows App on GitHub",
      winInstallerChip: "Windows Installer (.exe)",
      winGuideTitle: "First-time open on Windows",
      winStep1: "Run the downloaded <code>.exe</code> installer to add <strong>Andromeda</strong> to your PC.",
      winStep2: "If <strong>Windows SmartScreen</strong> appears, click <strong>More info</strong> → <strong>Run anyway</strong>.",
      winUpdateNote: "Future updates download and install automatically inside Andromeda.",
      tvKicker: "Google TV · Chromecast · Android 8+",
      tvTitle: "Chromecast / Android TV",
      tvDesc: "Smooth 60 FPS remote-first TV experience with surround audio decoding and automatic in-app upgrades.",
      tvDownloadBtn: "Download APK",
      tvDownloadFallback: "Get TV APK on GitHub",
      tvInstallerChip: "Android TV Package (.apk)",
      tvBoxTitle: "Easy TV Install",
      tvDownloaderCodeLabel: "Downloader Code",
      tvDownloaderCodeStep: "Open Downloader on Chromecast → enter code <code>{CODE}</code> → Install",
      tvDirectLinkLabel: "Permanent direct APK link:",
      tvStep1: "Install the free <strong>Downloader</strong> app from Google Play on your Chromecast / Android TV and enter the link above.",
      tvStep2: "When prompted once, enable <strong>\"Install unknown apps\"</strong> for Downloader, then select <strong>Install</strong>.",
      tvStep3: "All future updates download and install automatically inside Andromeda.",
      copied: "Copied!",
      copyBtn: "Copy",
      changelogTitle: "What's New",
      loadingNotes: "Loading release notes…",
      noNotesFallback: "See the latest release notes and binaries directly on GitHub Releases.",
      viewAllReleases: "View full release history on GitHub →",
      footerNote: "Andromeda · Private personal cinema",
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
      heroTagline: "Votre cinéma personnel sur Mac, Windows et Chromecast / Android TV.",
      loadingVersion: "Vérification de la dernière version…",
      latestReleaseFallback: "Dernière version sur GitHub",
      smartCtaDefault: "Choisir votre plateforme",
      smartCtaMac: "Télécharger pour Mac",
      smartCtaWindows: "Télécharger pour Windows",
      smartCtaAndroid: "Télécharger l'APK",
      allPlatformsBtn: "Toutes les plateformes",
      detectedMac: "macOS détecté — prêt à télécharger l'application native Apple Silicon.",
      detectedWindows: "Windows détecté — prêt à télécharger l'installateur natif Windows.",
      detectedAndroid: "Android / TV détecté — prêt à télécharger l'APK signé.",
      detectedOther: "Andromeda fonctionne nativement sur Mac, Windows et Chromecast / Android TV.",
      fallbackNotice: "Les détails de version en direct sont temporairement inaccessibles. Les boutons ci-dessous ouvrent notre page GitHub Releases.",
      openReleasesPage: "Ouvrir GitHub Releases →",
      platformsTitle: "Télécharger Andromeda",
      platformsSubtitle: "Applications natives pour Mac, Windows et TV — synchronisées automatiquement avec votre compte Andromeda.",
      recommendedBadge: "Recommandé",
      macKicker: "Apple Silicon · macOS 13+",
      macTitle: "Application macOS",
      macDesc: "Lecteur cinéma natif accéléré matériellement avec AirPlay, Picture-in-Picture et mises à jour intégrées.",
      macDownloadBtn: "Télécharger pour Mac",
      macDownloadFallback: "Mac sur GitHub",
      macInstallerChip: "Installateur macOS (.dmg)",
      macGuideTitle: "Première ouverture sur Mac",
      macStep1: "Ouvrez le fichier <code>.dmg</code> téléchargé et glissez <strong>Andromeda</strong> dans <strong>Applications</strong>.",
      macStep2: "La première fois seulement : <strong>Clic droit</strong> sur Andromeda dans Applications → <strong>Ouvrir</strong> (ou exécutez <code>xattr -cr /Applications/Andromeda.app</code>).",
      macUpdateNote: "Les prochaines mises à jour se téléchargent et s'installent automatiquement dans Andromeda.",
      winKicker: "Windows 10 / 11 · 64 bits",
      winTitle: "Application Windows",
      winDesc: "Application cinéma native pour PC avec thème sombre obsidienne, synchronisation cloud et mises à jour intégrées.",
      winDownloadBtn: "Télécharger pour Windows",
      winDownloadFallback: "Windows sur GitHub",
      winInstallerChip: "Installateur Windows (.exe)",
      winGuideTitle: "Première ouverture sur Windows",
      winStep1: "Exécutez le fichier <code>.exe</code> téléchargé pour installer <strong>Andromeda</strong> sur votre PC.",
      winStep2: "Si <strong>Windows SmartScreen</strong> s'affiche, cliquez sur <strong>Informations complémentaires</strong> → <strong>Exécuter quand même</strong>.",
      winUpdateNote: "Les prochaines mises à jour se téléchargent et s'installent automatiquement dans Andromeda.",
      tvKicker: "Google TV · Chromecast · Android 8+",
      tvTitle: "Chromecast / Android TV",
      tvDesc: "Interface télécommande fluide à 60 FPS avec décodage audio surround et mises à jour automatiques intégrées.",
      tvDownloadBtn: "Télécharger l'APK",
      tvDownloadFallback: "Télécharger l'APK sur GitHub",
      tvInstallerChip: "Paquet Android TV (.apk)",
      tvBoxTitle: "Installation facile sur TV",
      tvDownloaderCodeLabel: "Code Downloader",
      tvDownloaderCodeStep: "Ouvrez Downloader sur Chromecast → entrez le code <code>{CODE}</code> → Installer",
      tvDirectLinkLabel: "Lien direct permanent de l'APK :",
      tvStep1: "Installez l'app gratuite <strong>Downloader</strong> depuis Google Play sur votre Chromecast / Android TV et entrez le lien ci-dessus.",
      tvStep2: "Lors de la première demande, autorisez <strong>« Installer des applications inconnues »</strong> pour Downloader, puis sélectionnez <strong>Installer</strong>.",
      tvStep3: "Toutes les mises à jour suivantes se téléchargent et s'installent automatiquement dans Andromeda.",
      copied: "Copié !",
      copyBtn: "Copier",
      changelogTitle: "Nouveautés",
      loadingNotes: "Chargement des notes de version…",
      noNotesFallback: "Consultez les notes de version et téléchargements directement sur GitHub Releases.",
      viewAllReleases: "Voir tout l'historique sur GitHub →",
      footerNote: "Andromeda · Cinéma personnel privé",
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
  const ICON_PLATFORMS =
    '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="6 9 12 15 18 9"/></svg>';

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
      // Ignore storage errors
    }
    const langs = Array.isArray(navigator.languages) && navigator.languages.length
      ? navigator.languages
      : [navigator.language || "en"];
    return langs.some((l) => String(l).toLowerCase().startsWith("fr")) ? "fr" : "en";
  }

  function detectDeviceOs() {
    const override = (getQueryParam("os") || "").toLowerCase();
    if (["mac", "windows", "android", "other", "ios"].includes(override)) {
      return override === "ios" ? "other" : override;
    }
    const ua = navigator.userAgent || "";
    const platform = navigator.platform || "";
    const maxTouch = navigator.maxTouchPoints || 0;
    // iPhone / iPad -> neutral native platforms view
    if (/iPhone|iPad|iPod/i.test(ua) || (/Mac/i.test(platform) && maxTouch > 1)) {
      return "other";
    }
    if (/Android|GoogleTV|AFT|BRAVIA|SmartTV/i.test(ua)) {
      return "android";
    }
    if (/Win/i.test(platform) || /Windows/i.test(ua)) {
      return "windows";
    }
    if (/Mac/i.test(platform) || /Macintosh/i.test(ua)) {
      return "mac";
    }
    return "other";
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

  function withCacheBuster(url) {
    const sep = url.includes("?") ? "&" : "?";
    return `${url}${sep}t=${Date.now()}`;
  }

  function hasAnyDownloadUrl(m) {
    if (!m || !m.platforms) return false;
    const p = m.platforms;
    return isSafeUrl(p.mac?.dmgUrl) ||
      isSafeUrl(p.windows?.downloadUrl) ||
      isSafeUrl(p.windows?.url) ||
      isSafeUrl(p["windows-x86_64"]?.url) ||
      isSafeUrl(p.androidTv?.downloadUrl);
  }

  async function fetchJsonWithTimeout(url, timeoutMs = 6000) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    try {
      const resp = await fetch(withCacheBuster(url), { cache: "no-store", signal: controller.signal });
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
    const winExe = findAsset(".exe");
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
          dmgUrl: macDmg?.browser_download_url || "",
          dmgSizeBytes: macDmg?.size || 0,
        },
        windows: {
          downloadUrl: winExe?.browser_download_url || "",
          sizeBytes: winExe?.size || 0,
        },
        androidTv: {
          downloadUrl: apk?.browser_download_url || "",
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
        if (bestPartial && bestPartial.version === ghManifest.version && Array.isArray(bestPartial.changes) && bestPartial.changes.length) {
          ghManifest.changes = bestPartial.changes;
          ghManifest.notes = bestPartial.notes || ghManifest.notes;
        }
        return ghManifest;
      }
    } catch {
      // Ignore if offline or rate-limited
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
          triggerBtn.textContent = I18N[state.lang].copyBtn;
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
    const win = m?.platforms?.windows || {};
    const winArch = m?.platforms?.["windows-x86_64"] || {};
    const tv = m?.platforms?.androidTv || {};

    const macDmgUrl = isSafeUrl(mac.dmgUrl) ? mac.dmgUrl : "";
    const macPrimaryUrl = macDmgUrl || CONFIG.releasesLatestPage;

    const winExeUrl = [win.installerUrl, win.downloadUrl, win.url, winArch.url].find(isSafeUrl) || "";
    const winPrimaryUrl = winExeUrl || CONFIG.releasesLatestPage;

    const tvManifestApkUrl = [tv.downloadUrl, tv.url].find(isSafeUrl) || "";
    const tvPrimaryUrl = tvManifestApkUrl || CONFIG.permanentApkUrl;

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
    const allPlatformsBtn = document.getElementById("allPlatformsBtn");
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
      if (macDmgUrl) smartBtn.removeAttribute("target");
      else {
        smartBtn.target = "_blank";
        smartBtn.rel = "noopener noreferrer";
      }
      if (allPlatformsBtn) allPlatformsBtn.hidden = false;
      detectedNote.textContent = dict.detectedMac;
    } else if (state.os === "windows") {
      highlightPlatform("windows");
      smartIcon.innerHTML = ICON_DOWNLOAD;
      smartLabel.textContent = m?.version ? `${dict.smartCtaWindows} (v${m.version})` : dict.smartCtaWindows;
      smartBtn.href = winPrimaryUrl;
      if (winExeUrl) smartBtn.removeAttribute("target");
      else {
        smartBtn.target = "_blank";
        smartBtn.rel = "noopener noreferrer";
      }
      if (allPlatformsBtn) allPlatformsBtn.hidden = false;
      detectedNote.textContent = dict.detectedWindows;
    } else if (state.os === "android") {
      highlightPlatform("android");
      smartIcon.innerHTML = ICON_DOWNLOAD;
      smartLabel.textContent = m?.version ? `${dict.smartCtaAndroid} (v${m.version})` : dict.smartCtaAndroid;
      smartBtn.href = tvPrimaryUrl;
      smartBtn.removeAttribute("target");
      if (allPlatformsBtn) allPlatformsBtn.hidden = false;
      detectedNote.textContent = dict.detectedAndroid;
    } else {
      // Neutral CTA for iOS / mobile / Linux browsers scrolling cleanly to the 3 native platforms
      smartIcon.innerHTML = ICON_PLATFORMS;
      smartLabel.textContent = dict.smartCtaDefault;
      smartBtn.href = "#platforms";
      smartBtn.removeAttribute("target");
      if (allPlatformsBtn) allPlatformsBtn.hidden = true;
      detectedNote.textContent = dict.detectedOther;
    }

    // 3. Card 1 — macOS Desktop App (.dmg only — zero updater .zip/.sig or hashes)
    const macBtn = document.getElementById("macDownloadBtn");
    const macLabel = document.getElementById("macDownloadLabel");
    const macSizeChip = document.getElementById("macSizeChip");

    macBtn.href = macPrimaryUrl;
    if (macDmgUrl) {
      macLabel.textContent = dict.macDownloadBtn;
      macBtn.removeAttribute("target");
    } else {
      macLabel.textContent = dict.macDownloadFallback;
      macBtn.target = "_blank";
      macBtn.rel = "noopener noreferrer";
    }
    const macSize = formatBytes(mac.dmgSizeBytes || mac.sizeBytes);
    macSizeChip.textContent = macSize;
    macSizeChip.hidden = !macSize;

    // 4. Card 2 — Windows Desktop App (.exe installer wired to latest.json)
    const winBtn = document.getElementById("winDownloadBtn");
    const winLabel = document.getElementById("winDownloadLabel");
    const winSizeChip = document.getElementById("winSizeChip");

    winBtn.href = winPrimaryUrl;
    if (winExeUrl) {
      winLabel.textContent = dict.winDownloadBtn;
      winBtn.removeAttribute("target");
    } else {
      winLabel.textContent = dict.winDownloadFallback;
      winBtn.target = "_blank";
      winBtn.rel = "noopener noreferrer";
    }
    const winSize = formatBytes(win.sizeBytes);
    winSizeChip.textContent = winSize;
    winSizeChip.hidden = !winSize;

    // 5. Card 3 — Chromecast / Android TV (APK + optional Downloader Code + permanent direct URL)
    const tvBtn = document.getElementById("tvDownloadBtn");
    const tvLabel = document.getElementById("tvDownloadLabel");
    const tvSizeChip = document.getElementById("tvSizeChip");
    const tvUrlInput = document.getElementById("tvDirectUrlInput");
    const codeBox = document.getElementById("downloaderCodeBox");
    const codeValue = document.getElementById("downloaderCodeValue");
    const codeHint = document.getElementById("downloaderCodeHint");

    tvBtn.href = tvPrimaryUrl;
    tvLabel.textContent = dict.tvDownloadBtn;
    tvBtn.removeAttribute("target");

    const tvSize = formatBytes(tv.sizeBytes);
    tvSizeChip.textContent = tvSize;
    tvSizeChip.hidden = !tvSize;

    // Always display the permanent latest APK URL in the copyable input for Downloader
    tvUrlInput.value = isSafeUrl(tv.latestUrl) ? tv.latestUrl : CONFIG.permanentApkUrl;

    const cleanCode = String(getQueryParam("code") || DOWNLOADER_CODE || "").trim();
    if (cleanCode) {
      codeBox.hidden = false;
      codeValue.textContent = cleanCode;
      codeHint.innerHTML = dict.tvDownloaderCodeStep.replace("{CODE}", cleanCode.replace(/[<>&"]/g, ""));
    } else {
      codeBox.hidden = true;
    }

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

    document.getElementById("copyTvUrlBtn").addEventListener("click", (e) => {
      const val = document.getElementById("tvDirectUrlInput").value;
      copyText(val, e.currentTarget);
    });

    const copyCodeBtn = document.getElementById("copyCodeBtn");
    if (copyCodeBtn) {
      copyCodeBtn.addEventListener("click", (e) => {
        const val = document.getElementById("downloaderCodeValue").textContent.trim();
        copyText(val, e.currentTarget);
      });
    }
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
