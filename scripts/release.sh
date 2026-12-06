#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MANIFEST_TOOL="$ROOT_DIR/scripts/release-manifest.mjs"
SIGN_TOOL="$ROOT_DIR/scripts/sign-update.mjs"

if [[ -z "${JAVA_HOME:-}" && -d "/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ]]; then
  export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
fi
if [[ -z "${ANDROID_HOME:-}" && -d "/opt/homebrew/share/android-commandlinetools" ]]; then
  export ANDROID_HOME="/opt/homebrew/share/android-commandlinetools"
fi

usage() {
  cat <<'EOF'
Andromeda Deterministic Release Script (Mac, Android TV & PWA)

Usage:
  ./scripts/release.sh <patch|minor|major|X.Y.Z> --notes "<categorized notes>" [options]

Required:
  <bump>                    patch | minor | major | explicit semver (e.g. 1.2.0)
  --notes "<text>"          Categorized lines using [feature], [option], [performance], [ui], or [fix]
  --notes-file <path|->     Read categorized release notes from a file (or "-" for stdin)
  --changes-json <path>     Read structured EN/FR changes array from a JSON file

Options:
  --version-code <int>      Explicit integer versionCode (default: current + 1)
  --dry-run                 Validate version, notes, and pre-flight checks without changing files or git
  --local                   Build macOS + Android TV locally, compute SHA-256 hashes, and generate dist/latest.json
  --deploy-pwa              Deploy cloud-worker PWA (wrangler deploy) and push latest.json if admin password is set
  --no-push                 Commit and tag locally without pushing to origin
  --base-download-url <url> Override download base URL for --local manifest generation
  --skip-checks             Skip pre-flight typecheck/compile sanity checks (not recommended)
  -h, --help                Show this help

Examples:
  ./scripts/release.sh patch --dry-run --notes "[fix] Faster Chromecast startup\n[ui] Cleaner subtitle picker"
  ./scripts/release.sh minor --notes-file /tmp/release-notes.txt
  ./scripts/release.sh 1.1.0 --local --notes "[feature] Added keyboard shortcuts"
EOF
}

BUMP=""
NOTES=""
NOTES_FILE=""
CHANGES_JSON=""
VERSION_CODE=""
DRY_RUN=false
LOCAL_BUILD=false
DEPLOY_PWA=false
NO_PUSH=false
SKIP_CHECKS=false
BASE_DOWNLOAD_URL=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help)
      usage
      exit 0
      ;;
    --notes)
      NOTES="${2:-}"
      shift 2
      ;;
    --notes-file)
      NOTES_FILE="${2:-}"
      shift 2
      ;;
    --changes-json)
      CHANGES_JSON="${2:-}"
      shift 2
      ;;
    --version-code)
      VERSION_CODE="${2:-}"
      shift 2
      ;;
    --dry-run)
      DRY_RUN=true
      shift
      ;;
    --local)
      LOCAL_BUILD=true
      shift
      ;;
    --deploy-pwa)
      DEPLOY_PWA=true
      shift
      ;;
    --no-push)
      NO_PUSH=true
      shift
      ;;
    --base-download-url)
      BASE_DOWNLOAD_URL="${2:-}"
      shift 2
      ;;
    --skip-checks)
      SKIP_CHECKS=true
      shift
      ;;
    -*)
      echo "ERROR: Unknown option: $1" >&2
      usage >&2
      exit 1
      ;;
    *)
      if [[ -z "$BUMP" ]]; then
        BUMP="$1"
        shift
      else
        echo "ERROR: Unexpected extra argument: $1" >&2
        exit 1
      fi
      ;;
  esac
done

if [[ -z "$BUMP" ]]; then
  echo "ERROR: Missing version bump argument (<patch|minor|major|X.Y.Z>)." >&2
  usage >&2
  exit 1
fi

if ! command -v node >/dev/null 2>&1; then
  echo "ERROR: Node.js is required to run Andromeda's release tooling." >&2
  exit 1
fi

TEMP_NOTES_FILE=""
cleanup() {
  if [[ -n "$TEMP_NOTES_FILE" && -f "$TEMP_NOTES_FILE" ]]; then
    rm -f "$TEMP_NOTES_FILE"
  fi
}
trap cleanup EXIT

NOTES_ARGS=()
if [[ -n "$CHANGES_JSON" ]]; then
  NOTES_ARGS=(--changes-json "$CHANGES_JSON")
elif [[ -n "$NOTES_FILE" ]]; then
  if [[ "$NOTES_FILE" == "-" ]]; then
    TEMP_NOTES_FILE="$(mktemp)"
    cat > "$TEMP_NOTES_FILE"
    NOTES_ARGS=(--notes-file "$TEMP_NOTES_FILE")
  else
    NOTES_ARGS=(--notes-file "$NOTES_FILE")
  fi
elif [[ -n "$NOTES" ]]; then
  NOTES_ARGS=(--notes "$NOTES")
else
  echo "ERROR: Provide release notes via --notes, --notes-file, or --changes-json." >&2
  exit 1
fi

echo "==> 1/5 Resolving version bump & validating categorized release notes..."
COMPUTE_ARGS=(--root "$ROOT_DIR" --bump "$BUMP")
[[ -n "$VERSION_CODE" ]] && COMPUTE_ARGS+=(--version-code "$VERSION_CODE")
VER_JSON="$(node "$MANIFEST_TOOL" compute-version "${COMPUTE_ARGS[@]}")"

CURRENT_VERSION="$(node -e 'const d = JSON.parse(process.argv[1]); console.log(d.currentVersion);' "$VER_JSON")"
CURRENT_CODE="$(node -e 'const d = JSON.parse(process.argv[1]); console.log(d.currentVersionCode);' "$VER_JSON")"
NEXT_VERSION="$(node -e 'const d = JSON.parse(process.argv[1]); console.log(d.nextVersion);' "$VER_JSON")"
NEXT_CODE="$(node -e 'const d = JSON.parse(process.argv[1]); console.log(d.nextVersionCode);' "$VER_JSON")"
TAG_NAME="v$NEXT_VERSION"

NOTES_JSON="$(node "$MANIFEST_TOOL" validate-notes "${NOTES_ARGS[@]}")"
NORMALIZED_NOTES="$(node -e 'const d = JSON.parse(process.argv[1]); console.log(d.notes);' "$NOTES_JSON")"

echo "    Current: v${CURRENT_VERSION} (versionCode ${CURRENT_CODE})"
echo "    Target:  v${NEXT_VERSION} (versionCode ${NEXT_CODE})  [tag: ${TAG_NAME}]"
echo "    Normalized What's New:"
while IFS= read -r line; do
  echo "      $line"
done <<< "$NORMALIZED_NOTES"

# Inspect git state & protect against tag collisions (idempotent)
IN_GIT_REPO=false
GIT_REMOTE_URL=""
GITHUB_REPO_SLUG=""
if git -C "$ROOT_DIR" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  IN_GIT_REPO=true
  GIT_REMOTE_URL="$(git -C "$ROOT_DIR" remote get-url origin 2>/dev/null || true)"
  if [[ "$GIT_REMOTE_URL" =~ github\.com[:/]([^/]+/[^/.]+)(\.git)?$ ]]; then
    GITHUB_REPO_SLUG="${BASH_REMATCH[1]}"
  fi
  if git -C "$ROOT_DIR" rev-parse -q --verify "refs/tags/$TAG_NAME" >/dev/null 2>&1; then
    TAG_COMMIT="$(git -C "$ROOT_DIR" rev-list -n 1 "$TAG_NAME")"
    HEAD_COMMIT="$(git -C "$ROOT_DIR" rev-parse HEAD)"
    if [[ "$TAG_COMMIT" != "$HEAD_COMMIT" ]]; then
      echo "ERROR: Git tag '$TAG_NAME' already exists on a different commit ($TAG_COMMIT != $HEAD_COMMIT)." >&2
      echo "       Choose a newer version bump instead of rewriting an existing release tag." >&2
      exit 1
    fi
    echo "    Note: Tag '$TAG_NAME' already points to HEAD (idempotent re-run)."
  fi
fi

echo ""
echo "==> 2/5 Running pre-flight build & typecheck sanity checks..."
if [[ "$SKIP_CHECKS" == "true" ]]; then
  echo "    Skipped (--skip-checks)."
else
  echo "    [PWA / Cloud Worker] Running TypeScript typecheck & Vitest suite..."
  (
    cd "$ROOT_DIR/cloud-worker"
    if [[ ! -d node_modules ]]; then
      npm ci --no-audit --no-fund
    fi
    npm run typecheck
    npm test
  )

  echo "    [Kotlin / Mac / Android TV] Running compile & updater verification..."
  (
    cd "$ROOT_DIR"
    ./gradlew :shared:compileKotlinDesktop :desktopApp:compileKotlin :androidApp:compileDebugKotlin :desktopApp:test --console=plain
  )
fi

if [[ "$DRY_RUN" == "true" ]]; then
  echo ""
  echo "==> 3/5 [DRY-RUN] Verifying file sync patterns (no files modified)..."
  node "$MANIFEST_TOOL" sync-files \
    --root "$ROOT_DIR" \
    --version "$NEXT_VERSION" \
    --version-code "$NEXT_CODE" \
    "${NOTES_ARGS[@]}" \
    --dry-run

  echo ""
  echo "=== DRY-RUN PASSED (zero files modified, nothing committed or published) ==="
  echo "Files that would be synced in lockstep:"
  echo "  - gradle.properties             (andromeda.versionName=${NEXT_VERSION}, andromeda.versionCode=${NEXT_CODE} -> Mac + Android TV)"
  echo "  - cloud-worker/package.json     (\"version\": \"${NEXT_VERSION}\")"
  echo "  - cloud-worker/src/webAppHtml.ts (PWA_CACHE_VERSION = \"andromeda-pwa-v${NEXT_VERSION}\")"
  echo "  - cloud-worker/src/releases.ts  (DEFAULT_RELEASE_MANIFEST)"
  echo "  - releases/latest.json          (categorized notes & version metadata)"
  if [[ "$IN_GIT_REPO" == "true" ]]; then
    echo "Git actions that would run:"
    echo "  - Commit version bump & release notes"
    echo "  - Create annotated tag: ${TAG_NAME}"
    if [[ "$NO_PUSH" == "false" && -n "$GIT_REMOTE_URL" ]]; then
      echo "  - Push HEAD & ${TAG_NAME} to origin (${GIT_REMOTE_URL})"
    elif [[ "$NO_PUSH" == "true" ]]; then
      echo "  - Push skipped (--no-push)"
    else
      echo "  - No 'origin' remote configured yet (would commit & tag locally)"
    fi
  else
    echo "Git status: CouchPlay is not a git repository yet (initialize git or run with --local)."
  fi
  exit 0
fi

echo ""
echo "==> 3/5 Syncing version v${NEXT_VERSION} (build ${NEXT_CODE}) across Mac, Android TV, and PWA..."
node "$MANIFEST_TOOL" sync-files \
  --root "$ROOT_DIR" \
  --version "$NEXT_VERSION" \
  --version-code "$NEXT_CODE" \
  "${NOTES_ARGS[@]}"

if [[ "$LOCAL_BUILD" == "true" ]]; then
  echo ""
  echo "==> 4/5 Building macOS & Android TV release packages locally..."
  "$ROOT_DIR/scripts/build-macos-app.sh"
  "$ROOT_DIR/scripts/build-android-tv.sh" --release-only

  if [[ -z "$BASE_DOWNLOAD_URL" && -n "$GITHUB_REPO_SLUG" ]]; then
    BASE_DOWNLOAD_URL="https://github.com/${GITHUB_REPO_SLUG}/releases/download/${TAG_NAME}"
  fi

  MANIFEST_BUILD_ARGS=(
    --template "$ROOT_DIR/releases/latest.json"
    --out "$ROOT_DIR/dist/latest.json"
    --sums-out "$ROOT_DIR/dist/SHA256SUMS.txt"
    --version "$NEXT_VERSION"
    --version-code "$NEXT_CODE"
    --mac-zip "$ROOT_DIR/dist/Andromeda-macOS.zip"
    --mac-dmg "$ROOT_DIR/dist/Andromeda-macOS.dmg"
    --android-apk "$ROOT_DIR/dist/andromeda-tv-release.apk"
  )
  if [[ -n "$BASE_DOWNLOAD_URL" ]]; then
    MANIFEST_BUILD_ARGS+=(--base-url "$BASE_DOWNLOAD_URL")
  fi
  if [[ -s "$ROOT_DIR/dist/Andromeda-macOS.zip.sig" ]]; then
    MANIFEST_BUILD_ARGS+=(--mac-sig "$ROOT_DIR/dist/Andromeda-macOS.zip.sig")
  else
    echo "    WARN: No local Ed25519 key configured; dist/latest.json will include SHA-256 hashes without an Ed25519 signature."
    MANIFEST_BUILD_ARGS+=(--allow-missing-sig)
  fi

  node "$MANIFEST_TOOL" build-manifest "${MANIFEST_BUILD_ARGS[@]}"
  cp "$ROOT_DIR/dist/latest.json" "$ROOT_DIR/releases/latest.json"
  echo "    Generated $ROOT_DIR/dist/latest.json & $ROOT_DIR/dist/SHA256SUMS.txt"
fi

if [[ "$DEPLOY_PWA" == "true" ]]; then
  echo ""
  echo "==> Deploying Andromeda PWA / Cloud Worker via Wrangler..."
  (
    cd "$ROOT_DIR/cloud-worker"
    npx wrangler deploy
  )
  if [[ -n "${ANDROMEDA_ADMIN_PASSWORD:-}" && -f "$ROOT_DIR/dist/latest.json" ]]; then
    CLOUD_URL="${ANDROMEDA_CLOUD_URL:-https://andromeda-cloud.andromeda-cinema.workers.dev}"
    echo "    Publishing dist/latest.json to ${CLOUD_URL}/v1/admin/releases/latest..."
    ADMIN_TOKEN="$(
      curl -fsSL -X POST "${CLOUD_URL%/}/v1/admin/login" \
        -H "Content-Type: application/json" \
        -d "{\"passcode\":$(node -e 'console.log(JSON.stringify(process.env.ANDROMEDA_ADMIN_PASSWORD))'),\"deviceName\":\"release.sh\"}" \
        | node -e 'const d = JSON.parse(require("fs").readFileSync(0,"utf8")); if(!d.adminToken) process.exit(1); console.log(d.adminToken);'
    )"
    curl -fsSL -X PUT "${CLOUD_URL%/}/v1/admin/releases/latest" \
      -H "Authorization: Bearer ${ADMIN_TOKEN}" \
      -H "Content-Type: application/json" \
      --data-binary "@$ROOT_DIR/dist/latest.json" >/dev/null
    echo "    Live latest.json updated on Andromeda Cloud!"
  fi
fi

echo ""
echo "==> 5/5 Finalizing Git commit, tag, and cloud release trigger..."
if [[ "$IN_GIT_REPO" == "true" ]]; then
  SYNCED_FILES=(
    gradle.properties
    cloud-worker/package.json
    cloud-worker/src/webAppHtml.ts
    cloud-worker/src/releases.ts
    releases/latest.json
  )
  git -C "$ROOT_DIR" add "${SYNCED_FILES[@]}"

  if ! git -C "$ROOT_DIR" diff --cached --quiet; then
    COMMIT_MSG="$(printf 'release: %s (build %s)\n\n%s\n' "$TAG_NAME" "$NEXT_CODE" "$NORMALIZED_NOTES")"
    git -C "$ROOT_DIR" commit -m "$COMMIT_MSG"
  else
    echo "    Version files already committed at ${TAG_NAME} (idempotent)."
  fi

  if ! git -C "$ROOT_DIR" rev-parse -q --verify "refs/tags/$TAG_NAME" >/dev/null 2>&1; then
    TAG_MSG="$(printf 'Andromeda %s (Build %s)\n\n%s\n' "$TAG_NAME" "$NEXT_CODE" "$NORMALIZED_NOTES")"
    git -C "$ROOT_DIR" tag -a "$TAG_NAME" -m "$TAG_MSG"
    echo "    Created annotated tag: $TAG_NAME"
  fi

  if [[ "$NO_PUSH" == "true" ]]; then
    echo "    Skipped push (--no-push). Push manually when ready:"
    echo "      git -C \"$ROOT_DIR\" push origin HEAD \"$TAG_NAME\""
  elif [[ -n "$GIT_REMOTE_URL" ]]; then
    echo "    Pushing commit & tag ${TAG_NAME} to origin..."
    git -C "$ROOT_DIR" push origin HEAD "$TAG_NAME"
    echo ""
    echo "=== Andromeda ${TAG_NAME} Release Triggered! ==="
    if [[ -n "$GITHUB_REPO_SLUG" ]]; then
      echo "Actions run:  https://github.com/${GITHUB_REPO_SLUG}/actions/workflows/release.yml"
      echo "Release page: https://github.com/${GITHUB_REPO_SLUG}/releases/tag/${TAG_NAME}"
    fi
  else
    echo "    Committed & tagged ${TAG_NAME} locally (no 'origin' remote configured yet)."
    echo "    Add your GitHub remote and push to trigger CI:"
    echo "      git remote add origin https://github.com/<user>/<repo>.git"
    echo "      git push -u origin main && git push origin ${TAG_NAME}"
  fi
else
  echo "    Synced all version files locally (not a git repo yet)."
  echo "    See RELEASING.md for one-time GitHub setup, or re-run with --local to build binaries locally."
fi
