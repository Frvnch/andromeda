#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$root/live-creators"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
helper='Andromeda Live Creators'
platform=${1:-darwin}
node_path() {
  if command -v cygpath >/dev/null 2>&1; then
    cygpath -m "$1"
  else
    printf '%s\n' "$1"
  fi
}

case "$platform" in
  darwin) arch=$(node -p 'process.arch'); options=(--icon="$(node_path "$root/desktopApp/icons/Andromeda.icns")" --no-prune --app-bundle-id=dev.andromeda.live-creators) ;;
  win32) arch=x64; options=(--no-prune) ;;
  *) exit 2 ;;
esac
dest="$root/build/live-helper"
mkdir -p "$work/src" "$dest"
# Stage source and static assets only. Profiles live outside the repository.
cp ./*.mjs ./*.cjs ./*.html ./*.css kick-player.js "$work/src/"
cp -R assets "$work/src/"
node -p 'const {name,version,main}=require("./package.json"); JSON.stringify({name,version,main})' > "$work/src/package.json"
npm ci --ignore-scripts --no-audit --no-fund
node ./node_modules/@electron/packager/bin/electron-packager.mjs "$(node_path "$work/src")" "$helper" --platform="$platform" --arch="$arch" \
  --electron-version="$(node -p 'require("./package.json").dependencies.electron')" \
  --out="$(node_path "$work/out")" "${options[@]}"
if [[ "$platform" == win32 ]]; then
  bundle="$work/out/$helper-win32-$arch"
  test -s "$bundle/$helper.exe"
  if [[ -d "$bundle/locales" ]]; then
    find "$bundle/locales" -maxdepth 1 -type f -name '*.pak' \
      ! -name 'en-US.pak' ! -name 'en-GB.pak' ! -name 'fr.pak' -delete
  fi
  rm -rf "$dest/windows"
  mv "$bundle" "$dest/windows"
else
  bundle="$work/out/$helper-darwin-$arch/$helper.app"
  test -x "$bundle/Contents/MacOS/$helper"
  res_dir="$bundle/Contents/Frameworks/Electron Framework.framework/Versions/A/Resources"
  if [[ -d "$res_dir" ]]; then
    find "$res_dir" -maxdepth 1 -type d -name '*.lproj' \
      ! -name 'en.lproj' ! -name 'en_GB.lproj' ! -name 'fr.lproj' -exec rm -rf {} +
  fi
  rm -rf "$dest/$helper.app"
  mv "$bundle" "$dest/"
fi
