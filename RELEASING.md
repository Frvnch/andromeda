# Releasing Andromeda (100% Free Signing Cheat Sheet)

Andromeda ships native apps for **macOS**, **Windows**, and **Chromecast / Android TV** from one command (`/release-andromeda` or `./scripts/release.sh`) with **zero paid Apple Developer account, Apple notarization, or paid Windows code-signing certificate required**.

---

## 1. One-Time Free Signing Key Setup (Local Terminal)

> **BACK UP BOTH PRIVATE KEYS SAFELY** (password manager + encrypted offline drive).
> Never commit `.pem` or `.jks` files to git (already blocked in `.gitignore`). Losing either private key breaks seamless in-place updates on existing Mac, Windows, or Android TV installs.

### A. Free Desktop Updater Keypair (Ed25519 — Shared by macOS & Windows)
Andromeda's native Compose Desktop builds for **macOS** and **Windows** verify every in-app update cryptographically using the exact same free local Ed25519 keypair via `scripts/sign-update.mjs` (zero paid Apple or Windows certificates required):

```bash
# Unencrypted key (simplest for GitHub Secrets)
node scripts/sign-update.mjs keygen ~/.andromeda-keys

# Optional: passphrase-protected key
ANDROMEDA_UPDATE_PRIVATE_KEY_PASSWORD="your-strong-passphrase" \
  node scripts/sign-update.mjs keygen ~/.andromeda-keys
```

1. Copy the printed **Public key (SPKI base64)** into `gradle.properties`:
   ```properties
   andromeda.updatePublicKey=<paste-public-key-here>
   ```
   *(Public key only — safe to commit so every Mac and Windows build verifies future updates automatically.)*
2. Keep `~/.andromeda-keys/andromeda-update-ed25519.pem` strictly private and paste it into GitHub Secrets below.

### B. Free Self-Signed Android TV Keystore (`keytool`)
> **Existing Chromecast installs:** If your TV already runs Andromeda signed with `androidApp/keystore/couchplay-release.jks`, **reuse and back up that exact `.jks`** instead of generating a new one so existing installs upgrade in-place without losing profiles or settings.

To generate a brand-new free self-signed keystore:

```bash
mkdir -p ~/.andromeda-keys
keytool -genkeypair -v \
  -keystore ~/.andromeda-keys/andromeda-release.jks \
  -alias andromeda \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Andromeda, OU=TV, O=Andromeda, L=Montreal, ST=QC, C=CA"
```

Encode your keystore to a single-line base64 string for GitHub Secrets:

```bash
base64 -i ~/.andromeda-keys/andromeda-release.jks | tr -d '\n' | pbcopy
# (or for the existing local keystore:)
# base64 -i androidApp/keystore/couchplay-release.jks | tr -d '\n' | pbcopy
```

---

## 2. GitHub Secrets to Configure

In your GitHub repository go to **Settings → Secrets and variables → Actions → New repository secret**:

| Secret Name | Required | Value |
| --- | --- | --- |
| `ANDROMEDA_UPDATE_PRIVATE_KEY` | **Yes** | Contents of `~/.andromeda-keys/andromeda-update-ed25519.pem` (raw PEM or base64) — signs BOTH macOS & Windows updates |
| `ANDROMEDA_UPDATE_PRIVATE_KEY_PASSWORD` | Optional | Passphrase if you encrypted the Ed25519 private key above |
| `ANDROMEDA_KEYSTORE_BASE64` | **Yes** | Single-line base64 output of your `.jks` keystore |
| `ANDROMEDA_STORE_PASS` | **Yes** | Android keystore store password |
| `ANDROMEDA_KEY_ALIAS` | **Yes** | Android keystore key alias (e.g. `andromeda` or `couchplay`) |
| `ANDROMEDA_KEY_PASS` | **Yes** | Android keystore key password |
| `ANDROMEDA_ADMIN_PASSWORD` | Optional | Andromeda Cloud Admin passcode to immediately push signed `latest.json` live to `/releases/latest.json` |
| `ANDROMEDA_CLOUD_URL` | Optional | Override cloud URL (defaults to `https://andromeda-cloud.andromeda-cinema.workers.dev`) |

**Zero paid Apple or Windows certificates are required** — never configure `APPLE_CERTIFICATE`, `APPLE_ID`, `APPLE_TEAM_ID`, Apple notarization, or a paid Windows EV/Authenticode signing certificate. The CI workflow explicitly fails if `Andromeda-macOS.zip.sig`, `Andromeda-Windows-Setup.exe.sig`, or the release-signed `Andromeda-TV.apk` is missing so an un-updatable release can never publish silently.

---

## 3. Shipping Future Updates (One Command)

In Antigravity chat, run:

```text
/release-andromeda
```

Or run the deterministic release script directly from `CouchPlay/`:

```bash
# Safe dry-run check first (changes nothing)
./scripts/release.sh patch --dry-run \
  --notes "[feature] Short plain-language change\n[fix] Another clear fix"

# Push tag & trigger cloud CI builds for macOS + Windows + Android TV + Download Website
./scripts/release.sh patch \
  --notes "[feature] Short plain-language change\n[fix] Another clear fix"

# Optional: build macOS + Android TV binaries + SHA-256 latest.json locally
./scripts/release.sh patch --local --notes "[fix] Local release build"
```

Supported What's New tags (rendered with color-coded badges in Andromeda's update modal and Download Website):
`[feature]` · `[option]` · `[performance]` · `[ui]` · `[fix]`

---

## 4. First-Time Desktop Install Notes (Unsigned / Free Ed25519-Verified Apps)

- **macOS:** After dragging `Andromeda.app` into `/Applications`, **Right-Click → Open** once and confirm **Open** (or run `xattr -cr /Applications/Andromeda.app` in Terminal). Future in-app updates clear quarantine automatically after Ed25519 + SHA-256 verification.
- **Windows:** Run `Andromeda-Windows-Setup.exe`. If Windows SmartScreen appears on first launch, click **More info → Run anyway**. Future in-app updates verify Ed25519 + SHA-256 and apply cleanly in-place.

---

## 5. Chromecast Downloader Code (One-Time Setup)

Andromeda always publishes the release-signed Android TV APK under the permanent, non-versioned asset filename `Andromeda-TV.apk`, so this link **never changes** across future updates:

```text
https://github.com/Frvnch/andromeda/releases/latest/download/Andromeda-TV.apk
```

To create or update the reusable numeric code for the **Downloader** app on Chromecast / Google TV (currently configured as **`6930254`**):

1. Open `https://go.aftvnews.com/` in your browser.
2. Paste `https://github.com/Frvnch/andromeda/releases/latest/download/Andromeda-TV.apk` into the URL box.
3. Click **Shorten URL** and copy the short numeric code it generates.
4. Set `const DOWNLOADER_CODE = "6930254";` at the top of `download-site/app.js` and push to `main` so the Download Website automatically displays the bold code box and copy button.

---

## 6. Andromeda Download Website (Share With Friends & Family)

- **Live Download URL:** `https://frvnch.github.io/andromeda/` *(GitHub Pages serves ONLY the 3-card native Download Website for macOS, Windows, and Chromecast / Android TV; `https://andromeda-cloud.andromeda-cinema.workers.dev/` and `/download` redirect here)*
- **One-Time GitHub Toggle:** Go to **Settings → Pages → Build and deployment → Source: GitHub Actions**.
- **Zero Maintenance:** Auto-deploys via `.github/workflows/pages.yml` and `.github/workflows/release.yml`, reading live version numbers, `.dmg`/`.exe`/`.apk` links, and categorized EN/FR release notes straight from `latest.json` with cache-busting.
