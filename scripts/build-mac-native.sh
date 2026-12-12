#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MAC_PLAYER_DIR="$ROOT_DIR/macos-player"
SRC_DIR="$MAC_PLAYER_DIR/Sources/CouchPlayMacPlayer"
JNI_SRC="$MAC_PLAYER_DIR/jni/jawt_jni.m"
OUT_DIR="$MAC_PLAYER_DIR/.build/embed"
OUT_DYLIB="$OUT_DIR/libAndromedaMacPlayer.dylib"

export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"

mkdir -p "$OUT_DIR"

echo "Building embedded libAndromedaMacPlayer.dylib (In-Window libmpv HW / AVPlayer + Video.js HUD + WKWebView Trailer)..."
swiftc -O -whole-module-optimization -emit-object -parse-as-library \
  -target arm64-apple-macosx13.0 \
  -module-name AndromedaMacPlayer \
  "$SRC_DIR/Subtitles.swift" \
  "$SRC_DIR/LocalHlsServer.swift" \
  "$SRC_DIR/MpvEngine.swift" \
  "$SRC_DIR/PlayerViewModel.swift" \
  "$SRC_DIR/CinemaPlayerView.swift" \
  "$SRC_DIR/EmbeddedBridge.swift" \
  -o "$OUT_DIR/AndromedaSwift.o"

clang -O2 -fobjc-arc -c "$JNI_SRC" \
  -arch arm64 -mmacosx-version-min=13.0 \
  -I"$JAVA_HOME/include" \
  -I"$JAVA_HOME/include/darwin" \
  -o "$OUT_DIR/jawt_jni.o"

swiftc -emit-library \
  -target arm64-apple-macosx13.0 \
  "$OUT_DIR/AndromedaSwift.o" \
  "$OUT_DIR/jawt_jni.o" \
  -o "$OUT_DYLIB" \
  -Xlinker -install_name -Xlinker @rpath/libAndromedaMacPlayer.dylib \
  -Xlinker -rpath -Xlinker @loader_path \
  -framework Cocoa \
  -framework AVFoundation \
  -framework AVKit \
  -framework MediaPlayer \
  -framework WebKit \
  -framework QuartzCore \
  -framework OpenGL

codesign --force -s - "$OUT_DYLIB" >/dev/null 2>&1 || true
echo "Built: $OUT_DYLIB"
