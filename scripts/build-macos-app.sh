#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MAC_EMBED_DYLIB="$ROOT_DIR/macos-player/.build/embed/libAndromedaMacPlayer.dylib"
DIST_DIR="$ROOT_DIR/dist"

if [[ -z "${JAVA_HOME:-}" && -d "/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ]]; then
  export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
fi
if [[ -z "${ANDROID_HOME:-}" && -d "/opt/homebrew/share/android-commandlinetools" ]]; then
  export ANDROID_HOME="/opt/homebrew/share/android-commandlinetools"
fi

mkdir -p "$DIST_DIR"

# Optional: resolve free Ed25519 updater key (no paid Apple Developer certificate required)
TEMP_KEY_FILE=""
cleanup() {
  if [[ -n "${DMG_STAGE:-}" && -d "${DMG_STAGE:-}" ]]; then
    rm -rf "$DMG_STAGE"
  fi
  if [[ -n "$TEMP_KEY_FILE" && -f "$TEMP_KEY_FILE" ]]; then
    rm -f "$TEMP_KEY_FILE"
  fi
}
trap cleanup EXIT

PRIV_KEY_PATH="${ANDROMEDA_UPDATE_PRIVATE_KEY_PATH:-}"
if [[ -z "$PRIV_KEY_PATH" && -n "${ANDROMEDA_UPDATE_PRIVATE_KEY:-}" ]]; then
  TEMP_KEY_FILE="$(mktemp)"
  chmod 600 "$TEMP_KEY_FILE"
  printf '%s\n' "$ANDROMEDA_UPDATE_PRIVATE_KEY" > "$TEMP_KEY_FILE"
  PRIV_KEY_PATH="$TEMP_KEY_FILE"
fi

GRADLE_EXTRA_ARGS=()
EXPECTED_PUB_KEY=""
if [[ -n "$PRIV_KEY_PATH" && -f "$PRIV_KEY_PATH" ]]; then
  EXPECTED_PUB_KEY="$(node "$ROOT_DIR/scripts/sign-update.mjs" pubkey "$PRIV_KEY_PATH")"
  CONFIGURED_PUB_KEY="$(grep -E '^andromeda\.updatePublicKey=' "$ROOT_DIR/gradle.properties" | head -n1 | cut -d= -f2- | tr -d '[:space:]' || true)"
  if [[ -n "$CONFIGURED_PUB_KEY" && "$CONFIGURED_PUB_KEY" != "$EXPECTED_PUB_KEY" ]]; then
    echo "ERROR: andromeda.updatePublicKey in gradle.properties does not match the signing private key!" >&2
    exit 1
  fi
  GRADLE_EXTRA_ARGS+=("-Pandromeda.updatePublicKey=$EXPECTED_PUB_KEY")
elif [[ "${ANDROMEDA_REQUIRE_UPDATER_SIG:-false}" == "true" ]]; then
  echo "ERROR: ANDROMEDA_REQUIRE_UPDATER_SIG=true, but no free Ed25519 private key was provided (set ANDROMEDA_UPDATE_PRIVATE_KEY or ANDROMEDA_UPDATE_PRIVATE_KEY_PATH)." >&2
  exit 1
fi

echo "1/5 Building embedded libAndromedaMacPlayer.dylib (AirPlay / PiP / libmpv / AVKit)..."
"$ROOT_DIR/scripts/build-mac-native.sh"

echo "2/5 Building Andromeda Desktop macOS .app bundle..."
cd "$ROOT_DIR"
./gradlew :desktopApp:createDistributable --console=plain ${GRADLE_EXTRA_ARGS[@]+"${GRADLE_EXTRA_ARGS[@]}"}

APP_PATH="$ROOT_DIR/desktopApp/build/compose/binaries/main/app/Andromeda.app"
RES_DIR="$APP_PATH/Contents/Resources"
mkdir -p "$RES_DIR"
cp "$MAC_EMBED_DYLIB" "$RES_DIR/libAndromedaMacPlayer.dylib"

LIVE_HELPER="${ANDROMEDA_LIVE_HELPER:-$ROOT_DIR/build/live-helper/Andromeda Live Creators.app}"
if [[ -z "${ANDROMEDA_LIVE_HELPER:-}" ]]; then
  (unset ANDROMEDA_UPDATE_PRIVATE_KEY ANDROMEDA_UPDATE_PRIVATE_KEY_PASSWORD ANDROMEDA_UPDATE_PRIVATE_KEY_PATH
   bash "$ROOT_DIR/scripts/build-live-helper.sh")
fi
test -x "$LIVE_HELPER/Contents/MacOS/Andromeda Live Creators"
ditto "$LIVE_HELPER" "$APP_PATH/Contents/Helpers/Andromeda Live Creators.app"

echo "3/5 Ad-hoc signing Andromeda.app (zero Apple Developer account required)..."
codesign --force --deep -s - "$APP_PATH"

echo "4/5 Packaging macOS update archive (Andromeda-macOS.zip)..."
ZIP_PATH="$DIST_DIR/Andromeda-macOS.zip"
SIG_PATH="$DIST_DIR/Andromeda-macOS.zip.sig"
SHA256_SIG_PATH="$DIST_DIR/Andromeda-macOS.zip.sha256.sig"
rm -f "$ZIP_PATH" "$SIG_PATH" "$SHA256_SIG_PATH"
ditto -c -k --sequesterRsrc --keepParent "$APP_PATH" "$ZIP_PATH"

echo "5/5 Packaging drag-to-Applications DMG (Andromeda-macOS.dmg)..."
DMG_PATH="$DIST_DIR/Andromeda-macOS.dmg"
DMG_STAGE="$(mktemp -d)"
cp -R "$APP_PATH" "$DMG_STAGE/Andromeda.app"
ln -s /Applications "$DMG_STAGE/Applications"
rm -f "$DMG_PATH"
hdiutil create -volname "Andromeda" -srcfolder "$DMG_STAGE" -ov -format UDZO "$DMG_PATH"

ZIP_SHA="$(node "$ROOT_DIR/scripts/sign-update.mjs" sha256 "$ZIP_PATH")"
ZIP_SIZE="$(wc -c < "$ZIP_PATH" | tr -d ' ')"
DMG_SHA="$(node "$ROOT_DIR/scripts/sign-update.mjs" sha256 "$DMG_PATH")"
DMG_SIZE="$(wc -c < "$DMG_PATH" | tr -d ' ')"

echo ""
echo "=== Andromeda macOS Build Complete ==="
echo "App:        $APP_PATH"
echo "ZIP:        $ZIP_PATH ($ZIP_SIZE bytes)"
echo "ZIP SHA256: $ZIP_SHA"
echo "DMG:        $DMG_PATH ($DMG_SIZE bytes)"
echo "DMG SHA256: $DMG_SHA"

if [[ -n "$PRIV_KEY_PATH" && -f "$PRIV_KEY_PATH" ]]; then
  ZIP_SIG="$(node "$ROOT_DIR/scripts/sign-update.mjs" sign "$ZIP_PATH" "$PRIV_KEY_PATH" --out "$SIG_PATH")"
  VERIFY_OUT="$(node "$ROOT_DIR/scripts/sign-update.mjs" verify "$ZIP_PATH" "$SIG_PATH" "$EXPECTED_PUB_KEY")"
  if [[ "$VERIFY_OUT" != "VALID" || ! -s "$SIG_PATH" ]]; then
    echo "ERROR: macOS updater Ed25519 signature verification failed!" >&2
    exit 1
  fi
  ZIP_SHA_SIG="$(node "$ROOT_DIR/scripts/sign-update.mjs" sign-sha256 "$ZIP_PATH" "$PRIV_KEY_PATH" --out "$SHA256_SIG_PATH")"
  VERIFY_SHA_OUT="$(node "$ROOT_DIR/scripts/sign-update.mjs" verify-sha256 "$ZIP_PATH" "$SHA256_SIG_PATH" "$EXPECTED_PUB_KEY")"
  if [[ "$VERIFY_SHA_OUT" != "VALID" || ! -s "$SHA256_SIG_PATH" ]]; then
    echo "ERROR: macOS updater Ed25519 SHA-256 signature verification failed!" >&2
    exit 1
  fi
  echo "ZIP Sig:    $SIG_PATH (Ed25519 verified VALID)"
  echo "Signature:  $ZIP_SIG"
  echo "SHA256 Sig: $ZIP_SHA_SIG"
fi
