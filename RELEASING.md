# Releasing Andromeda (100% Free Signing Cheat Sheet)

Andromeda ships to **macOS**, **Android TV**, and the **PWA (Cloudflare Workers)** from one command (`/release-andromeda` or `./scripts/release.sh`) with **zero paid Apple Developer account or notarization required**.

---

## 1. One-Time Free Signing Key Setup (Local Terminal)

> **BACK UP BOTH PRIVATE KEYS SAFELY** (password manager + encrypted offline drive).
> Never commit `.pem` or `.jks` files to git (already blocked in `.gitignore`). Losing either private key breaks seamless in-place updates on existing Mac or Android TV installs.

### A. Free macOS Updater Keypair (Ed25519 — No Apple Developer Account)
Andromeda's Compose Desktop macOS app uses ad-hoc bundle signing (`codesign -s -`) and verifies in-app updater ZIPs with standard JDK 17 Ed25519 via `scripts/sign-update.mjs` (the Compose Multiplatform equivalent of `npx tauri signer generate`):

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
   *(Public key only — safe to commit so every Mac build verifies future updates automatically.)*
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
| `ANDROMEDA_UPDATE_PRIVATE_KEY` | **Yes** | Contents of `~/.andromeda-keys/andromeda-update-ed25519.pem` (raw PEM or base64) |
| `ANDROMEDA_UPDATE_PRIVATE_KEY_PASSWORD` | Optional | Passphrase if you encrypted the Ed25519 private key above |
| `ANDROMEDA_KEYSTORE_BASE64` | **Yes** | Single-line base64 output of your `.jks` keystore |
| `ANDROMEDA_STORE_PASS` | **Yes** | Android keystore store password |
| `ANDROMEDA_KEY_ALIAS` | **Yes** | Android keystore key alias (e.g. `andromeda` or `couchplay`) |
| `ANDROMEDA_KEY_PASS` | **Yes** | Android keystore key password |
| `CLOUDFLARE_API_TOKEN` | Optional | Free Cloudflare API token (Workers Edit) to auto-deploy the PWA on every release |
| `CLOUDFLARE_ACCOUNT_ID` | Optional | Cloudflare Account ID (if your token spans multiple accounts) |
| `ANDROMEDA_ADMIN_PASSWORD` | Optional | Andromeda Cloud Admin passcode to auto-push signed `latest.json` live to `/releases/latest.json` |
| `ANDROMEDA_CLOUD_URL` | Optional | Override cloud URL (defaults to `https://andromeda-cloud.andromeda-cinema.workers.dev`) |

**Zero paid Apple Developer secrets are needed** — never configure `APPLE_CERTIFICATE`, `APPLE_ID`, `APPLE_TEAM_ID`, or Apple notarization. The CI workflow explicitly fails if `Andromeda-macOS.zip.sig` or the release-signed Android TV APK is missing so an un-updatable release can never publish silently.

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

# Push tag & trigger cloud build for Mac + Android TV + PWA
./scripts/release.sh patch \
  --notes "[feature] Short plain-language change\n[fix] Another clear fix"

# Optional: build Mac + Android TV binaries + SHA-256 latest.json locally
./scripts/release.sh patch --local --notes "[fix] Local release build"
```

Supported What's New tags (rendered with color-coded badges in Andromeda's update modal):
`[feature]` · `[option]` · `[performance]` · `[ui]` · `[fix]`

---

## 4. First-Time macOS Install Note (Unsigned / Ad-Hoc App)

- On first launch after dragging `Andromeda.app` into `/Applications`, **Right-Click → Open** the app and confirm **Open**.
- Or clear macOS quarantine once in Terminal: `xattr -cr /Applications/Andromeda.app` *(future in-app updates handle quarantine removal automatically after Ed25519 + SHA-256 verification).*

---

## 5. Andromeda Download Portal (Share With Friends & Family)

- **Live Download URL:** `https://frvnch.github.io/andromeda/` *(short & easy to type on TV; `https://andromeda-cloud.andromeda-cinema.workers.dev/download` also redirects here)*
- **One-Time GitHub Toggle:** Go to **Settings → Pages → Build and deployment → Source: GitHub Actions**.
- **Zero Maintenance:** Auto-deploys via `.github/workflows/pages.yml` and `.github/workflows/release.yml` and pulls version numbers, download links, SHA-256 hashes, QR code, and categorized EN/FR release notes straight from `latest.json`. Andromeda Cloud (`GET /releases/latest.json`) also auto-syncs from `https://frvnch.github.io/andromeda/latest.json` so Mac & Android TV update popups work automatically with zero Cloudflare API tokens required on GitHub.
