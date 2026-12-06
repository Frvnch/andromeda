#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MAC_PLAYER_DIR="$ROOT_DIR/macos-player"
MAC_EMBED_DYLIB="$MAC_PLAYER_DIR/.build/embed/libAndromedaMacPlayer.dylib"

export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
export ANDROID_HOME="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"

if [[ ! -f "$MAC_EMBED_DYLIB" || -n "$(find "$MAC_PLAYER_DIR/Sources" "$MAC_PLAYER_DIR/jni" \( -name '*.swift' -o -name '*.m' \) -newer "$MAC_EMBED_DYLIB" -print -quit 2>/dev/null)" ]]; then
  "$ROOT_DIR/scripts/build-mac-native.sh"
fi

EXTRA_JVM_ARGS=()
for arg in "$@"; do
  case "$arg" in
    --mode=tv|\?mode=tv|mode=tv|--tv)
      EXTRA_JVM_ARGS+=("-Dandromeda.mode=tv")
      ;;
  esac
done

cd "$ROOT_DIR"
exec ./gradlew :desktopApp:run "-Dandromeda.mac.player.dylib=$MAC_EMBED_DYLIB" "${EXTRA_JVM_ARGS[@]}"
