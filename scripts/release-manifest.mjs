#!/usr/bin/env node
/**
 * Deterministic version-sync, categorized changelog validator, and `latest.json` generator
 * for Andromeda (macOS Compose Desktop, Android TV Gradle, and Cloudflare Workers PWA).
 *
 * Zero external dependencies — runs identically on macOS and Linux CI runners.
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

  // 1. gradle.properties (single source of truth for macOS desktopApp & Android TV androidApp)
  const gradlePath = path.join(rootDir, "gradle.properties");
  const gradleOld = fs.readFileSync(gradlePath, "utf8");
  const gradleNew = gradleOld
    .replace(/^andromeda\.versionName\s*=\s*[^\r\n#]+/m, `andromeda.versionName=${version}`)
    .replace(/^andromeda\.versionCode\s*=\s*\d+/m, `andromeda.versionCode=${versionCode}`);
  if (!gradleNew.includes(`andromeda.versionName=${version}`) || !gradleNew.includes(`andromeda.versionCode=${versionCode}`)) {
    die("Failed to update version properties in gradle.properties");
  }

  // 2. cloud-worker/package.json (web/PWA Worker package)
  const pkgPath = path.join(rootDir, "cloud-worker", "package.json");
  const pkgObj = JSON.parse(fs.readFileSync(pkgPath, "utf8"));
  pkgObj.version = version;
  const pkgNew = `${JSON.stringify(pkgObj, null, 2)}\n`;

  // 3. cloud-worker/src/webAppHtml.ts (PWA Service Worker cache version)
  const pwaPath = path.join(rootDir, "cloud-worker", "src", "webAppHtml.ts");
  const pwaOld = fs.readFileSync(pwaPath, "utf8");
  const pwaPattern = /export const PWA_CACHE_VERSION = "andromeda-pwa-v[^"]+";/;
  if (!pwaPattern.test(pwaOld)) {
    die(`Could not locate PWA_CACHE_VERSION constant in ${pwaPath}`);
  }
  const pwaNew = pwaOld.replace(pwaPattern, `export const PWA_CACHE_VERSION = "andromeda-pwa-v${version}";`);

  // 4. releases/latest.json (repo-tracked manifest template)
  const manifestPath = path.join(rootDir, "releases", "latest.json");
  const existingManifest = fs.existsSync(manifestPath)
    ? JSON.parse(fs.readFileSync(manifestPath, "utf8"))
    : {};
  const existingPlatforms = existingManifest.platforms || {
    mac: { downloadUrl: "", dmgUrl: "", sha256: "", signature: "", sizeBytes: 0 },
    androidTv: { downloadUrl: "", sha256: "", sizeBytes: 0 },
  };
  const nextManifest = {
    version,
    versionCode,
    pub_date: pubDate,
    notes,
    changes,
    platforms: existingPlatforms,
  };
  const manifestNew = `${JSON.stringify(nextManifest, null, 2)}\n`;

  // 5. cloud-worker/src/releases.ts (DEFAULT_RELEASE_MANIFEST fallback in Worker)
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
    fs.writeFileSync(pwaPath, pwaNew, "utf8");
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
        "cloud-worker/src/webAppHtml.ts",
        "cloud-worker/src/releases.ts",
        "releases/latest.json",
      ],
    }, null, 2)}\n`
  );
}

function cmdBuildManifest(flags) {
  const templatePath = flags.template;
  const outPath = flags.out;
  const macZip = flags["mac-zip"];
  const macDmg = flags["mac-dmg"] || "";
  const macSig = flags["mac-sig"] || "";
  const androidApk = flags["android-apk"];
  const baseUrl = String(flags["base-url"] || "").replace(/\/+$/, "");
  const allowMissingSig = Boolean(flags["allow-missing-sig"]);
  const sumsOut = flags["sums-out"] || "";

  if (!templatePath || !fs.existsSync(templatePath)) die(`Missing --template manifest: ${templatePath}`);
  if (!outPath) die("Missing --out path");
  if (!macZip || !fs.existsSync(macZip) || fs.statSync(macZip).size === 0) {
    die(`Missing or empty macOS updater archive (--mac-zip): ${macZip}`);
  }
  if (!androidApk || !fs.existsSync(androidApk) || fs.statSync(androidApk).size === 0) {
    die(`Missing or empty signed Android TV APK (--android-apk): ${androidApk}`);
  }

  let signature = "";
  if (macSig && fs.existsSync(macSig)) {
    signature = fs.readFileSync(macSig, "utf8").trim();
  }
  if (!signature && !allowMissingSig) {
    die(`Missing or empty macOS updater signature file (--mac-sig): ${macSig}`);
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

  const macZipName = path.basename(macZip);
  const macZipSha = sha256File(macZip);
  const macZipSize = fs.statSync(macZip).size;

  const apkName = path.basename(androidApk);
  const apkSha = sha256File(androidApk);
  const apkSize = fs.statSync(androidApk).size;

  const sumsLines = [
    `${macZipSha}  ${macZipName}`,
    `${apkSha}  ${apkName}`,
  ];

  let dmgUrl = "";
  if (macDmg && fs.existsSync(macDmg) && fs.statSync(macDmg).size > 0) {
    const dmgName = path.basename(macDmg);
    const dmgSha = sha256File(macDmg);
    sumsLines.splice(1, 0, `${dmgSha}  ${dmgName}`);
    if (baseUrl) dmgUrl = `${baseUrl}/${dmgName}`;
  }

  const manifest = {
    version,
    versionCode,
    pub_date: new Date().toISOString().replace(/\.\d{3}Z$/, "Z"),
    notes: String(base.notes || "").trim(),
    changes: Array.isArray(base.changes) ? base.changes : [],
    platforms: {
      mac: {
        downloadUrl: baseUrl ? `${baseUrl}/${macZipName}` : "",
        ...(dmgUrl ? { dmgUrl } : {}),
        sha256: macZipSha,
        ...(signature ? { signature } : {}),
        sizeBytes: macZipSize,
      },
      androidTv: {
        downloadUrl: baseUrl ? `${baseUrl}/${apkName}` : "",
        sha256: apkSha,
        sizeBytes: apkSize,
      },
    },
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

  process.stdout.write(`${JSON.stringify({ ok: true, out: outPath, version, versionCode, macZipSha, apkSha, signed: Boolean(signature) }, null, 2)}\n`);
}

function cmdGithubBody(flags) {
  const manifestPath = flags.manifest;
  if (!manifestPath || !fs.existsSync(manifestPath)) die(`Missing --manifest: ${manifestPath}`);
  const m = JSON.parse(fs.readFileSync(manifestPath, "utf8"));
  const lines = [
    `## Andromeda v${m.version} (Build ${m.versionCode})`,
    "",
    "### What's New",
    ...(String(m.notes || "").split(/\r?\n/).filter(Boolean).map((l) => `- ${l}`)),
    "",
    "### Verification (SHA-256)",
  ];
  if (m.platforms?.mac?.sha256) {
    lines.push(`- **macOS Updater (\`Andromeda-macOS.zip\`):** \`${m.platforms.mac.sha256}\``);
  }
  if (m.platforms?.androidTv?.sha256) {
    lines.push(`- **Android TV (\`andromeda-tv-release.apk\`):** \`${m.platforms.androidTv.sha256}\``);
  }
  lines.push(
    "",
    "### First-Time macOS Install Note",
    "> Andromeda for macOS is ad-hoc signed (zero Apple Developer tax) and verifies updates cryptographically via Ed25519 + SHA-256.",
    "> On first launch, **Right-Click → Open** `Andromeda.app`, or run `xattr -cr /Applications/Andromeda.app` in Terminal."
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
