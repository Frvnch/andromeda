#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
KEYSTORE_DIR="$ROOT_DIR/androidApp/keystore"
KEYSTORE_PATH="${ANDROMEDA_KEYSTORE_PATH:-${COUCHPLAY_KEYSTORE:-$KEYSTORE_DIR/couchplay-release.jks}}"
DIST_DIR="$ROOT_DIR/dist"

if [[ -z "${JAVA_HOME:-}" && -d "/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ]]; then
  export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
fi
if [[ -z "${ANDROID_HOME:-}" && -d "/opt/homebrew/share/android-commandlinetools" ]]; then
  export ANDROID_HOME="/opt/homebrew/share/android-commandlinetools"
fi
export PATH="${JAVA_HOME:+$JAVA_HOME/bin:}${ANDROID_HOME:+$ANDROID_HOME/platform-tools:}/opt/homebrew/bin:$PATH"

RELEASE_ONLY=false
DEPLOY_TARGET=""
while [[ $# -gt 0 ]]; do
  case "$1" in
    --release-only)
      RELEASE_ONLY=true
      shift
      ;;
    --deploy)
      DEPLOY_TARGET="${2:-}"
      shift 2
      ;;
    *)
      echo "Unknown option: $1" >&2
      exit 1
      ;;
  esac
done

mkdir -p "$KEYSTORE_DIR" "$DIST_DIR"

REQUIRE_SIGNING="${ANDROMEDA_REQUIRE_RELEASE_SIGNING:-${CI:-false}}"
if [[ ! -f "$KEYSTORE_PATH" ]]; then
  if [[ "$REQUIRE_SIGNING" == "true" ]]; then
    echo "ERROR: Release signing keystore missing at '$KEYSTORE_PATH' (refusing to generate a throwaway keystore in CI/release mode)." >&2
    exit 1
  fi
  echo "Generating persistent release keystore at $KEYSTORE_PATH..."
  keytool -genkeypair -v \
    -keystore "$KEYSTORE_PATH" \
    -alias "${ANDROMEDA_KEY_ALIAS:-${COUCHPLAY_KEY_ALIAS:-couchplay}}" \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "${ANDROMEDA_STORE_PASS:-${COUCHPLAY_STORE_PASS:-couchplay123}}" \
    -keypass "${ANDROMEDA_KEY_PASS:-${COUCHPLAY_KEY_PASS:-couchplay123}}" \
    -dname "CN=Andromeda, OU=TV, O=Andromeda, L=Montreal, ST=QC, C=CA"
fi

cd "$ROOT_DIR"
GRADLE_ARGS=(--console=plain)
if [[ "$REQUIRE_SIGNING" == "true" ]]; then
  GRADLE_ARGS+=("-Pandromeda.requireReleaseSigning=true")
fi

if [[ "$RELEASE_ONLY" == "true" ]]; then
  ./gradlew :shared:desktopTest :androidApp:assembleRelease "${GRADLE_ARGS[@]}"
else
  ./gradlew :shared:desktopTest :androidApp:assembleDebug :androidApp:assembleRelease "${GRADLE_ARGS[@]}"
  cp "$ROOT_DIR/androidApp/build/outputs/apk/debug/androidApp-debug.apk" "$DIST_DIR/Andromeda-TV-debug.apk"
fi

RELEASE_APK_SRC="$ROOT_DIR/androidApp/build/outputs/apk/release/androidApp-release.apk"
if [[ ! -s "$RELEASE_APK_SRC" ]]; then
  echo "ERROR: Expected signed release APK not found at $RELEASE_APK_SRC" >&2
  exit 1
fi
# Permanent, non-versioned release filename so GitHub's /releases/latest/download/Andromeda-TV.apk
# works forever with a single reusable AFTVnews Downloader short code.
cp "$RELEASE_APK_SRC" "$DIST_DIR/Andromeda-TV.apk"

APK_SHA="$(node "$ROOT_DIR/scripts/sign-update.mjs" sha256 "$DIST_DIR/Andromeda-TV.apk")"
APK_SIZE="$(wc -c < "$DIST_DIR/Andromeda-TV.apk" | tr -d ' ')"

echo ""
echo "=== Andromeda Android TV Build Complete ==="
if [[ "$RELEASE_ONLY" != "true" ]]; then
  echo "Debug APK:   $DIST_DIR/Andromeda-TV-debug.apk"
fi
echo "Release APK: $DIST_DIR/Andromeda-TV.apk ($APK_SIZE bytes)"
echo "APK SHA256:  $APK_SHA"

if [[ -n "$DEPLOY_TARGET" ]]; then
  echo "Deploying to Chromecast at $DEPLOY_TARGET..."
  adb connect "$DEPLOY_TARGET"
  adb -s "$DEPLOY_TARGET" install -r "$DIST_DIR/Andromeda-TV.apk"
  adb -s "$DEPLOY_TARGET" shell am start -n dev.andromeda.tv/dev.couchplay.tv.MainActivity
fi
