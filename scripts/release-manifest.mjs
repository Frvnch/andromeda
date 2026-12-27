#!/usr/bin/env node
/**
 * Deterministic version-sync, categorized changelog validator, and `latest.json` generator
 * for Andromeda (macOS, Windows, and Android TV / Chromecast).
 *
 * Emits BOTH custom categorized EN/FR metadata AND native desktop updater schema keys
 * (`version`, `notes`, `pub_date`, `platforms.darwin-aarch64`, `platforms.windows-x86_64`,
 * plus `platforms.mac`, `platforms.windows`, and `platforms.androidTv`).
 *
 * Zero external dependencies — runs identically on macOS, Windows, and Linux CI runners.
 */
import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";

const VALID_CATEGORIES = ["feature", "option", "performance", "ui", "fix"];
const VALID_SET = new Set(VALID_CATEGORIES);

function die(msg) {
  console.error(`ERROR: ${msg}`);
  process.exit(1);
}

function versionedFeatureSlides(slides, versionCode) {
  return (Array.isArray(slides) ? slides : []).map((slide) => ({
    ...slide,
    introducedVersionCode: Number.isInteger(slide.introducedVersionCode) && slide.introducedVersionCode > 0
      ? slide.introducedVersionCode : versionCode,
  }));
}

function parseFlags(argv) {
  const flags = {};
  const positionals = [];
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg.startsWith("--")) {
      const key = arg.slice(2);
      const next = argv[i + 1];
      if (next === undefined || next.startsWith("--")) {
        flags[key] = true;
      } else {
        flags[key] = next;
        i++;
      }
    } else {
      positionals.push(arg);
    }
  }
  return { flags, positionals };
}

function sha256File(filePath) {
  return crypto.createHash("sha256").update(fs.readFileSync(filePath)).digest("hex");
}

function readGradleVersions(rootDir) {
  const gradlePath = path.join(rootDir, "gradle.properties");
  if (!fs.existsSync(gradlePath)) {
    die(`Missing ${gradlePath}`);
  }
  const content = fs.readFileSync(gradlePath, "utf8");
  const verMatch = content.match(/^andromeda\.versionName\s*=\s*([^\r\n#]+)/m);
  const codeMatch = content.match(/^andromeda\.versionCode\s*=\s*(\d+)/m);
  if (!verMatch || !codeMatch) {
    die("Could not parse andromeda.versionName / andromeda.versionCode from gradle.properties");
  }
  return {
    version: verMatch[1].trim(),
    versionCode: Number.parseInt(codeMatch[1].trim(), 10),
  };
}

function parseSemver(ver) {
  const clean = String(ver || "").trim().replace(/^v/, "");
  const m = clean.match(/^(\d+)\.(\d+)\.(\d+)$/);
  if (!m) return null;
  return {
    raw: clean,
    major: Number.parseInt(m[1], 10),
    minor: Number.parseInt(m[2], 10),
    patch: Number.parseInt(m[3], 10),
  };
}

function compareSemver(a, b) {
  if (a.major !== b.major) return a.major - b.major;
  if (a.minor !== b.minor) return a.minor - b.minor;
  return a.patch - b.patch;
}

function computeNextVersion(currentVersion, bumpArg) {
  const cur = parseSemver(currentVersion);
  if (!cur) die(`Current version '${currentVersion}' is not valid X.Y.Z semver.`);

  const bump = String(bumpArg || "").trim();
  if (bump === "patch") return `${cur.major}.${cur.minor}.${cur.patch + 1}`;
  if (bump === "minor") return `${cur.major}.${cur.minor + 1}.0`;
  if (bump === "major") return `${cur.major + 1}.0.0`;

  const explicit = parseSemver(bump);
  if (!explicit) {
    die(`Invalid version bump '${bump}'. Use patch, minor, major, or explicit X.Y.Z semver (e.g. 1.2.0).`);
  }
  if (compareSemver(explicit, cur) < 0) {
    die(`Target version ${explicit.raw} is lower than current version ${cur.raw}.`);
  }
  return explicit.raw;
}

function parseAndValidateNotes({ notesText, notesFile, changesJsonFile }) {
  let changes = [];

  if (changesJsonFile) {
    if (!fs.existsSync(changesJsonFile)) die(`changes-json file not found: ${changesJsonFile}`);
    const parsed = JSON.parse(fs.readFileSync(changesJsonFile, "utf8"));
    if (!Array.isArray(parsed) || parsed.length === 0) {
      die("changes-json must contain a non-empty JSON array.");
    }
    for (let idx = 0; idx < parsed.length; idx++) {
      const item = parsed[idx];
      const cat = String(item?.category || "").trim().toLowerCase();
      const en = String(item?.en || item?.text || "").trim();
      const fr = String(item?.fr || "").trim();
      if (!VALID_SET.has(cat)) {
        die(`Invalid category '${cat}' at changes[${idx}]. Allowed: ${VALID_CATEGORIES.join(", ")}`);
      }
      if (!en) die(`Missing 'en' description at changes[${idx}].`);
      changes.push({ category: cat, en, ...(fr ? { fr } : {}) });
    }
  } else {
    let raw = "";
    if (notesFile) {
      raw = notesFile === "-"
        ? fs.readFileSync(0, "utf8")
        : fs.existsSync(notesFile)
          ? fs.readFileSync(notesFile, "utf8")
          : die(`Notes file not found: ${notesFile}`);
    } else if (typeof notesText === "string") {
      // Allow single-line CLI callers to pass literal "\n" escapes
      raw = notesText.includes("\n") ? notesText : notesText.replace(/\\n/g, "\n");
    } else {
      die("Categorized release notes are required (use --notes, --notes-file, or --changes-json).");
    }

    const lines = raw.split(/\r?\n/);
    for (let i = 0; i < lines.length; i++) {
      const cleaned = lines[i].trim().replace(/^[-*•]\s*/, "");
      if (!cleaned) continue;
      const m = cleaned.match(/^\[([a-zA-Z_-]+)\]\s*(.+)$/);
      if (!m) {
        die(
          `Release note line ${i + 1} is missing a valid category prefix: "${cleaned}"\n` +
          `Every line must start with one of: [feature], [option], [performance], [ui], or [fix].`
        );
      }
      const cat = m[1].toLowerCase();
      if (!VALID_SET.has(cat)) {
        die(
          `Unknown category '[${m[1]}]' on line ${i + 1}: "${cleaned}"\n` +
          `Allowed tags: [feature], [option], [performance], [ui], [fix].`
        );
      }
      const body = m[2].trim();
      if (!body) die(`Empty description after '[${cat}]' on line ${i + 1}.`);

      // Optional bilingual syntax: "[feature] English text | fr: Texte français"
      const frSplit = body.match(/^(.+?)\s*\|\s*fr:\s*(.+)$/i);
      if (frSplit) {
        changes.push({ category: cat, en: frSplit[1].trim(), fr: frSplit[2].trim() });
      } else {
        changes.push({ category: cat, en: body });
      }
    }
  }

  if (changes.length === 0) {
    die("At least one categorized release note is required ([feature], [option], [performance], [ui], [fix]).");
  }

  const notes = changes.map((c) => `[${c.category}] ${c.en}`).join("\n");
  const categoryCounts = Object.fromEntries(VALID_CATEGORIES.map((c) => [c, 0]));
  for (const c of changes) categoryCounts[c.category]++;

  return { notes, changes, categoryCounts };
}

function cmdComputeVersion(flags) {
  const rootDir = path.resolve(flags.root || ".");
  const current = readGradleVersions(rootDir);
  const pkgPath = path.join(rootDir, "cloud-worker", "package.json");
  const pkgVersion = fs.existsSync(pkgPath)
    ? JSON.parse(fs.readFileSync(pkgPath, "utf8")).version
    : null;

  const nextVersion = computeNextVersion(current.version, flags.bump);
  const isSameVersion = nextVersion === current.version;

  let nextVersionCode;
  if (flags["version-code"] !== undefined) {
    nextVersionCode = Number.parseInt(String(flags["version-code"]), 10);
    if (!Number.isInteger(nextVersionCode) || nextVersionCode < 1) {
      die(`--version-code must be a positive integer (got '${flags["version-code"]}').`);
    }
    if (!isSameVersion && nextVersionCode <= current.versionCode) {
      die(`--version-code (${nextVersionCode}) must be greater than current versionCode (${current.versionCode}).`);
    }
  } else {
    nextVersionCode = isSameVersion ? current.versionCode : current.versionCode + 1;
  }

  process.stdout.write(
    `${JSON.stringify({
      currentVersion: current.version,
      currentVersionCode: current.versionCode,
      packageJsonVersion: pkgVersion,
      nextVersion,
      nextVersionCode,
      isSameVersion,
    })}\n`
  );
}

function cmdValidateNotes(flags) {
  const result = parseAndValidateNotes({
    notesText: flags.notes,
    notesFile: flags["notes-file"],
    changesJsonFile: flags["changes-json"],
  });
  process.stdout.write(`${JSON.stringify(result, null, 2)}\n`);
}

function cmdSyncFiles(flags) {
  const rootDir = path.resolve(flags.root || ".");
  const version = String(flags.version || "").trim();
  const versionCode = Number.parseInt(String(flags["version-code"] || ""), 10);
  const dryRun = Boolean(flags["dry-run"]);
  const pubDate = (typeof flags["pub-date"] === "string" && flags["pub-date"].trim())
    ? flags["pub-date"].trim()
    : new Date().toISOString().replace(/\.\d{3}Z$/, "Z");

  if (!parseSemver(version)) die(`Invalid --version '${version}'`);
  if (!Number.isInteger(versionCode) || versionCode < 1) die(`Invalid --version-code '${flags["version-code"]}'`);

  const { notes, changes } = parseAndValidateNotes({
    notesText: flags.notes,
    notesFile: flags["notes-file"],
    changesJsonFile: flags["changes-json"],
  });

  // 1. gradle.properties (single source of truth for macOS, Windows & Android TV)
  const gradlePath = path.join(rootDir, "gradle.properties");
  const gradleOld = fs.readFileSync(gradlePath, "utf8");
  const gradleNew = gradleOld
    .replace(/^andromeda\.versionName\s*=\s*[^\r\n#]+/m, `andromeda.versionName=${version}`)
    .replace(/^andromeda\.versionCode\s*=\s*\d+/m, `andromeda.versionCode=${versionCode}`);
  if (!gradleNew.includes(`andromeda.versionName=${version}`) || !gradleNew.includes(`andromeda.versionCode=${versionCode}`)) {
    die("Failed to update version properties in gradle.properties");
  }

  // 2. cloud-worker/package.json (Andromeda Cloud Sync API version)
  const pkgPath = path.join(rootDir, "cloud-worker", "package.json");
  const pkgObj = JSON.parse(fs.readFileSync(pkgPath, "utf8"));
  pkgObj.version = version;
  const pkgNew = `${JSON.stringify(pkgObj, null, 2)}\n`;

  // 3. releases/latest.json (repo-tracked manifest template)
  const manifestPath = path.join(rootDir, "releases", "latest.json");
  const existingManifest = fs.existsSync(manifestPath)
    ? JSON.parse(fs.readFileSync(manifestPath, "utf8"))
    : {};
  const existingPlatforms = existingManifest.platforms || {
    mac: { url: "", downloadUrl: "", dmgUrl: "", sha256: "", signature: "", sizeBytes: 0, dmgSizeBytes: 0 },
    windows: { url: "", downloadUrl: "", installerUrl: "", sha256: "", signature: "", sizeBytes: 0 },
    androidTv: { version, versionCode, url: "", downloadUrl: "", latestUrl: "", sha256: "", sizeBytes: 0 },
  };
  const carouselHistory = Array.isArray(existingManifest.carouselHistory)
    ? [...existingManifest.carouselHistory] : [];
  const existingVersionCode = Number(existingManifest.versionCode);
  const nextSlides = versionedFeatureSlides(existingManifest.slides, versionCode);
  if (existingVersionCode > 0 && existingVersionCode < versionCode &&
      !nextSlides.some((slide) => slide.introducedVersionCode === existingVersionCode) &&
      !carouselHistory.some((release) => release.versionCode === existingVersionCode) &&
      (existingManifest.notes || existingManifest.changes?.length)) {
    carouselHistory.push({
      version: existingManifest.version,
      versionCode: existingVersionCode,
      notes: existingManifest.notes || "",
      changes: existingManifest.changes || [],
    });
  }
  const nextManifest = {
    version,
    versionCode,
    pub_date: pubDate,
    ...(flags.silent ? { silent: true } : {}),
    notes,
    changes,
    ...(nextSlides.length > 0 ? { slides: nextSlides } : {}),
    ...(carouselHistory.length > 0 ? { carouselHistory } : {}),
    platforms: existingPlatforms,
  };
  const manifestNew = `${JSON.stringify(nextManifest, null, 2)}\n`;

  // 4. cloud-worker/src/releases.ts (DEFAULT_RELEASE_MANIFEST fallback in Cloud API)
  const releasesTsPath = path.join(rootDir, "cloud-worker", "src", "releases.ts");
  const releasesTsOld = fs.readFileSync(releasesTsPath, "utf8");
  const blockPattern = /\/\/ <RELEASE_MANIFEST_START>[\s\S]*?\/\/ <RELEASE_MANIFEST_END>/;
  if (!blockPattern.test(releasesTsOld)) {
    die(`Could not locate // <RELEASE_MANIFEST_START> ... // <RELEASE_MANIFEST_END> markers in ${releasesTsPath}`);
  }
  const tsBlock = [
    "// <RELEASE_MANIFEST_START>",
    `export const DEFAULT_RELEASE_MANIFEST: ReleaseManifest = ${JSON.stringify(nextManifest, null, 2)};`,
    "// <RELEASE_MANIFEST_END>",
  ].join("\n");
  const releasesTsNew = releasesTsOld.replace(blockPattern, tsBlock);

  if (!dryRun) {
    fs.writeFileSync(gradlePath, gradleNew, "utf8");
    fs.writeFileSync(pkgPath, pkgNew, "utf8");
    fs.mkdirSync(path.dirname(manifestPath), { recursive: true });
    fs.writeFileSync(manifestPath, manifestNew, "utf8");
    fs.writeFileSync(releasesTsPath, releasesTsNew, "utf8");
  }

  process.stdout.write(
    `${JSON.stringify({
      ok: true,
      dryRun,
      version,
      versionCode,
      pub_date: pubDate,
      files: [
        "gradle.properties",
        "cloud-worker/package.json",
        "cloud-worker/src/releases.ts",
        "releases/latest.json",
      ],
    }, null, 2)}\n`
  );
}

function cmdBuildManifest(flags) {
  const templatePath = flags.template;
  const outPath = flags.out;
  const previous = flags["keep-mac-from"]
    ? JSON.parse(fs.readFileSync(flags["keep-mac-from"], "utf8")) : null;
  const macZip = flags["mac-zip"];
  if (previous && (macZip || flags["mac-dmg"] || flags["mac-sig"])) {
    die("Choose either new Mac assets or --keep-mac-from.");
  }
  const macDmg = flags["mac-dmg"] || "";
  const macSig = flags["mac-sig"] || "";
  const macSha256Sig = flags["mac-sha256-sig"] || "";
  const winExe = flags["win-exe"] || "";
  const winSig = flags["win-sig"] || "";
  const winSha256Sig = flags["win-sha256-sig"] || "";
  const androidApk = flags["android-apk"];
  const baseUrl = String(flags["base-url"] || "").replace(/\/+$/, "");
  const latestBaseUrl = String(flags["latest-base-url"] || "").replace(/\/+$/, "")
    || (baseUrl.includes("/releases/download/")
      ? `${baseUrl.split("/releases/download/")[0]}/releases/latest/download`
      : "");
  const allowMissingSig = Boolean(flags["allow-missing-sig"]);
  const allowMissingWindows = Boolean(flags["allow-missing-windows"]);
  const sumsOut = flags["sums-out"] || "";

  if (!templatePath || !fs.existsSync(templatePath)) die(`Missing --template manifest: ${templatePath}`);
  if (!outPath) die("Missing --out path");
  if (!previous && (!macZip || !fs.existsSync(macZip) || fs.statSync(macZip).size === 0)) {
    die(`Missing or empty macOS updater archive (--mac-zip): ${macZip}`);
  }
  if (!androidApk || !fs.existsSync(androidApk) || fs.statSync(androidApk).size === 0) {
    die(`Missing or empty signed Android TV APK (--android-apk): ${androidApk}`);
  }

  let macSignature = "";
  if (macSig && fs.existsSync(macSig)) {
    macSignature = fs.readFileSync(macSig, "utf8").trim();
  }
  let macSha256Signature = "";
  if (macSha256Sig && fs.existsSync(macSha256Sig)) {
    macSha256Signature = fs.readFileSync(macSha256Sig, "utf8").trim();
  }
  if (!previous && !macSignature && !allowMissingSig) {
    die(`Missing or empty macOS updater signature file (--mac-sig): ${macSig}`);
  }

  const hasWinExe = Boolean(winExe && fs.existsSync(winExe) && fs.statSync(winExe).size > 0);
  if (!hasWinExe && !allowMissingWindows) {
    die(`Missing or empty Windows installer (--win-exe): ${winExe}`);
  }
  let winSignature = "";
  if (winSig && fs.existsSync(winSig)) {
    winSignature = fs.readFileSync(winSig, "utf8").trim();
  }
  let winSha256Signature = "";
  if (winSha256Sig && fs.existsSync(winSha256Sig)) {
    winSha256Signature = fs.readFileSync(winSha256Sig, "utf8").trim();
  }
  if (hasWinExe && !winSignature && !allowMissingSig) {
    die(`Missing or empty Windows updater signature file (--win-sig): ${winSig}`);
  }

  const base = JSON.parse(fs.readFileSync(templatePath, "utf8"));
  const version = (typeof flags.version === "string" && flags.version.trim())
    ? flags.version.trim().replace(/^v/, "")
    : String(base.version || "").trim();
  const versionCode = flags["version-code"] !== undefined
    ? Number.parseInt(String(flags["version-code"]), 10)
    : Number(base.versionCode);

  if (!parseSemver(version)) die(`Invalid manifest version '${version}'`);
  if (!Number.isInteger(versionCode) || versionCode < 1) die(`Invalid manifest versionCode '${versionCode}'`);
  if (baseUrl && !baseUrl.startsWith("https://")) die(`--base-url must start with https:// (got '${baseUrl}')`);

  const oldMac = previous?.platforms?.mac;
  const macVersion = oldMac?.version || previous?.version;
  const macCode = oldMac?.versionCode || previous?.versionCode;
  if (previous) {
    if (!parseSemver(macVersion) || !Number.isInteger(macCode) || macCode < 1 || macCode > versionCode ||
        Math.max(previous.versionCode, previous.platforms?.androidTv?.versionCode || 0,
          previous.platforms?.windows?.versionCode || 0) > versionCode ||
        !oldMac?.signature || !/^[a-f0-9]{64}$/i.test(oldMac.sha256 || "") ||
        !oldMac.url?.startsWith("https://") || !oldMac.dmgUrl?.startsWith("https://") ||
        !oldMac.url.includes("/download/v" + macVersion + "/")) {
      die("Cannot retain macOS without a previous signed, versioned release.");
    }
  }
  const macZipName = previous ? "" : path.basename(macZip);
  const macZipSha = previous ? oldMac.sha256 : sha256File(macZip);
  const macZipSize = previous ? oldMac.sizeBytes : fs.statSync(macZip).size;
  const macZipUrl = baseUrl ? `${baseUrl}/${macZipName}` : "";

  const apkName = path.basename(androidApk);
  const apkSha = sha256File(androidApk);
  const apkSize = fs.statSync(androidApk).size;
  const apkUrl = baseUrl ? `${baseUrl}/${apkName}` : "";
  const apkLatestUrl = latestBaseUrl ? `${latestBaseUrl}/${apkName}` : apkUrl;

  const sumsLines = previous ? [] : [
    `${macZipSha}  ${macZipName}`,
  ];

  let dmgUrl = "";
  let dmgSizeBytes = 0;
  if (macDmg && fs.existsSync(macDmg) && fs.statSync(macDmg).size > 0) {
    const dmgName = path.basename(macDmg);
    const dmgSha = sha256File(macDmg);
    dmgSizeBytes = fs.statSync(macDmg).size;
    sumsLines.push(`${dmgSha}  ${dmgName}`);
    if (baseUrl) dmgUrl = `${baseUrl}/${dmgName}`;
  }

  let winEntry = null;
  let winArchEntry = null;
  let winSha = "";
  if (hasWinExe) {
    const winName = path.basename(winExe);
    winSha = sha256File(winExe);
    const winSize = fs.statSync(winExe).size;
    const winUrl = baseUrl ? `${baseUrl}/${winName}` : "";
    sumsLines.push(`${winSha}  ${winName}`);
    winEntry = {
      version, versionCode,
      url: winUrl,
      downloadUrl: winUrl,
      installerUrl: winUrl,
      sha256: winSha,
      ...(winSignature ? { signature: winSignature } : {}),
      ...(winSha256Signature ? { sha256Signature: winSha256Signature } : {}),
      sizeBytes: winSize,
    };
    winArchEntry = {
      version, versionCode,
      url: winUrl,
      ...(winSignature ? { signature: winSignature } : {}),
      ...(winSha256Signature ? { sha256Signature: winSha256Signature } : {}),
    };
  }

  sumsLines.push(`${apkSha}  ${apkName}`);

  const platforms = {
    mac: previous ? { ...oldMac, version: macVersion, versionCode: macCode } : {
      url: macZipUrl,
      downloadUrl: macZipUrl,
      ...(dmgUrl ? { dmgUrl } : {}),
      sha256: macZipSha,
      ...(macSignature ? { signature: macSignature } : {}),
      ...(macSha256Signature ? { sha256Signature: macSha256Signature } : {}),
      sizeBytes: macZipSize,
      ...(dmgSizeBytes > 0 ? { dmgSizeBytes } : {}),
    },
    "darwin-aarch64": previous ? {
      url: oldMac.url,
      signature: oldMac.signature,
      ...(oldMac.sha256Signature ? { sha256Signature: oldMac.sha256Signature } : {}),
      version: macVersion,
      versionCode: macCode,
    } : {
      url: macZipUrl,
      ...(macSignature ? { signature: macSignature } : {}),
      ...(macSha256Signature ? { sha256Signature: macSha256Signature } : {}),
    },
    ...(winEntry ? { windows: winEntry } : {}),
    ...(winArchEntry ? { "windows-x86_64": winArchEntry } : {}),
    androidTv: {
      version,
      versionCode,
      url: apkUrl,
      downloadUrl: apkUrl,
      ...(apkLatestUrl ? { latestUrl: apkLatestUrl } : {}),
      sha256: apkSha,
      sizeBytes: apkSize,
    },
  };

  const manifest = {
    version,
    // Installed clients take max(global, platform). Keep the floor at the
    // Mac build until it ships, and publish newer codes on TV and Windows.
    versionCode: previous ? macCode : versionCode,
    pub_date: new Date().toISOString().replace(/\.\d{3}Z$/, "Z"),
    ...(Boolean(flags.silent) || base.silent === true ? { silent: true } : {}),
    notes: String(base.notes || "").trim(),
    changes: Array.isArray(base.changes) ? base.changes : [],
    ...(Array.isArray(base.slides) && base.slides.length > 0
      ? { slides: versionedFeatureSlides(base.slides, versionCode) }
      : {}),
    ...(Array.isArray(base.carouselHistory) && base.carouselHistory.length > 0
      ? { carouselHistory: base.carouselHistory } : {}),
    platforms,
  };

  if (!manifest.notes && manifest.changes.length > 0) {
    manifest.notes = manifest.changes.map((c) => `[${c.category}] ${c.en}`).join("\n");
  }

  fs.mkdirSync(path.dirname(path.resolve(outPath)), { recursive: true });
  fs.writeFileSync(outPath, `${JSON.stringify(manifest, null, 2)}\n`, "utf8");

  if (sumsOut) {
    fs.mkdirSync(path.dirname(path.resolve(sumsOut)), { recursive: true });
    fs.writeFileSync(sumsOut, `${sumsLines.join("\n")}\n`, "utf8");
  }

  process.stdout.write(
    `${JSON.stringify({
      ok: true,
      out: outPath,
      version,
      versionCode,
      macZipSha,
      ...(winSha ? { winSha } : {}),
      apkSha,
      macSigned: Boolean(platforms.mac.signature),
      winSigned: Boolean(winSignature),
    }, null, 2)}\n`
  );
}

function cmdGithubBody(flags) {
  const manifestPath = flags.manifest;
  if (!manifestPath || !fs.existsSync(manifestPath)) die(`Missing --manifest: ${manifestPath}`);
  const m = JSON.parse(fs.readFileSync(manifestPath, "utf8"));
  const lines = [
    `## Andromeda v${m.version} (Build ${m.platforms?.androidTv?.versionCode || m.versionCode})`,
    "",
    "### What's New",
    ...(String(m.notes || "").split(/\r?\n/).filter(Boolean).map((l) => `- ${l}`)),
    "",
    "### Downloads & Verification (SHA-256)",
  ];
  if (m.platforms?.mac?.version && m.platforms.mac.version !== m.version) {
    lines.push(`- **macOS** remains on [v${m.platforms.mac.version}](${m.platforms.mac.dmgUrl}) until its build is ready.`);
  } else if (m.platforms?.mac?.sha256) {
    lines.push(`- **macOS Updater (\`Andromeda-macOS.zip\`):** \`${m.platforms.mac.sha256}\``);
  }
  if (m.platforms?.windows?.sha256) {
    lines.push(`- **Windows Installer (\`Andromeda-Windows-Setup.exe\`):** \`${m.platforms.windows.sha256}\``);
  }
  if (m.platforms?.androidTv?.sha256) {
    lines.push(`- **Chromecast / Android TV (\`Andromeda-TV.apk\`):** \`${m.platforms.androidTv.sha256}\``);
  }
  lines.push(
    "",
    "### First-Time Desktop Install Notes (Free Local Ed25519 Signing)",
    "- **macOS:** Drag `Andromeda.app` into **Applications**, then **Right-Click → Open** once (or run `xattr -cr /Applications/Andromeda.app`).",
    "- **Windows:** Run `Andromeda-Windows-Setup.exe`. If Windows SmartScreen appears on first launch, click **More info → Run anyway**.",
    "- All future desktop and Android TV updates verify cryptographically and install automatically inside Andromeda."
  );
  process.stdout.write(`${lines.join("\n")}\n`);
}

const [, , command, ...rest] = process.argv;
const { flags } = parseFlags(rest);

switch (command) {
  case "compute-version":
    cmdComputeVersion(flags);
    break;
  case "validate-notes":
    cmdValidateNotes(flags);
    break;
  case "sync-files":
    cmdSyncFiles(flags);
    break;
  case "build-manifest":
    cmdBuildManifest(flags);
    break;
  case "github-body":
    cmdGithubBody(flags);
    break;
  default:
    die("Unknown command. Use: compute-version | validate-notes | sync-files | build-manifest | github-body");
}
