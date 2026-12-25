#!/usr/bin/env bash
set -euo pipefail

# Instant Mac -> Windows local test push for Andromeda (Compose Desktop / Gradle).
# Syncs only needed Kotlin/Gradle sources to C:\Andromeda-Test on `winpc` via SSH + tar
# and launches Andromeda visibly on the Windows monitor through Task Scheduler (`LaunchAndromeda`).
# Never touches GitHub Releases, tags, latest.json, or Cloudflare Worker.

PROJECT_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WIN_HOST="${ANDROMEDA_WIN_HOST:-winpc}"
WIN_DIR_POSIX="C:/Andromeda-Test"
WIN_DIR_WIN='C:\Andromeda-Test'
TASK_NAME="LaunchAndromeda"
RUN_BAT_SRC="$PROJECT_ROOT/scripts/windows/run-app.bat"

SSH_OPTS=(-o ConnectTimeout=5 -o BatchMode=yes)
SYNC_ONLY=0

usage() {
  cat <<EOF
Usage: ./push-windows.sh [--sync-only]

Options:
  --sync-only   Synchronize sources and run-app.bat to $WIN_HOST ($WIN_DIR_WIN) without launching Andromeda.
  -h, --help    Show this help message.

Environment overrides:
  ANDROMEDA_WIN_HOST   SSH host alias (default: winpc)
EOF
}

for arg in "$@"; do
  case "$arg" in
    --sync-only)
      SYNC_ONLY=1
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "ERROR: Unknown option: $arg" >&2
      usage >&2
      exit 2
      ;;
  esac
done

if [[ ! -f "$RUN_BAT_SRC" ]]; then
  echo "ERROR: Missing Windows launcher template: $RUN_BAT_SRC" >&2
  exit 1
fi

run_win_ps() {
  local ps_script="$1"
  local ps_b64
  ps_b64="$(printf '$ProgressPreference="SilentlyContinue"; %s' "$ps_script" | iconv -f UTF-8 -t UTF-16LE | base64 | tr -d '\r\n')"
  ssh "${SSH_OPTS[@]}" "$WIN_HOST" "powershell -NoProfile -NonInteractive -OutputFormat Text -EncodedCommand $ps_b64"
}

START_TS="$(date +%s)"

echo "==> [1/4] Checking SSH connectivity to '$WIN_HOST'..."
if ! ping_out="$(ssh "${SSH_OPTS[@]}" "$WIN_HOST" "echo ok" 2>/dev/null)" || [[ "$(printf '%s' "$ping_out" | tr -d '\r\n ')" != "ok" ]]; then
  echo "ERROR: Le PC Windows ('$WIN_HOST') est hors ligne ou injoignable via SSH." >&2
  echo "       Verifie que le PC est allume, connecte au reseau, et que 'ssh $WIN_HOST' fonctionne sans mot de passe." >&2
  exit 1
fi

echo "==> [2/4] Preparing $WIN_DIR_WIN on '$WIN_HOST'..."
run_win_ps '
$dir = "C:\Andromeda-Test"
New-Item -ItemType Directory -Force -Path $dir | Out-Null
# Clean stale Kotlin source trees so deleted/renamed files do not break incremental builds,
# while preserving Gradle build/, .gradle/, .deps-hash, libmpv-2.dll, and andromeda-dev.log.
foreach ($rel in @("desktopApp\src", "shared\src\commonMain", "shared\src\desktopMain")) {
  $target = Join-Path $dir $rel
  if (Test-Path $target) {
    Remove-Item -Recurse -Force -ErrorAction SilentlyContinue $target
  }
}
'

echo "==> [3/4] Streaming Andromeda sources to $WIN_HOST:$WIN_DIR_POSIX..."
TAR_EXCLUDES=(
  --exclude='node_modules'
  --exclude='.git'
  --exclude='android'
  --exclude='androidApp'
  --exclude='ios'
  --exclude='dist'
  --exclude='build'
  --exclude='release'
  --exclude='releases'
  --exclude='out'
  --exclude='target'
  --exclude='.DS_Store'
  --exclude='._*'
  --exclude='*.apk'
  --exclude='*.dmg'
  --exclude='*.exe'
  --exclude='*.zip'
  --exclude='*.sig'
  --exclude='.gradle'
  --exclude='.kotlin'
  --exclude='.idea'
  --exclude='.vscode'
  --exclude='.github'
  --exclude='.agents'
  --exclude='local.properties'
  --exclude='macos-player'
  --exclude='cloud-worker'
  --exclude='download-site'
  --exclude='./assets'
  --exclude='scripts'
  --exclude='push-windows.sh'
  --exclude='RELEASING.md'
  --exclude='status.md'
  --exclude='*.jks'
  --exclude='*.keystore'
  --exclude='*.p12'
  --exclude='*.pem'
  --exclude='*.key'
  --exclude='signing.env'
  --exclude='.env'
  --exclude='.env.*'
  --exclude='*.hprof'
  --exclude='shared/src/androidMain'
  --exclude='shared/src/commonTest'
  --exclude='shared/src/desktopTest'
)
if [[ "${ANDROMEDA_INCLUDE_DESKTOP_TESTS:-0}" != 1 ]]; then
  TAR_EXCLUDES+=(--exclude='desktopApp/src/test')
fi

COPYFILE_DISABLE=1 tar --no-xattrs \
  "${TAR_EXCLUDES[@]}" \
  -czf - -C "$PROJECT_ROOT" . \
  | ssh "${SSH_OPTS[@]}" "$WIN_HOST" "tar.exe -xzf - -C \"$WIN_DIR_POSIX\""

# Deploy run-app.bat with guaranteed CRLF line endings (staged outside the repo and cleaned on EXIT).
STAGE_DIR="$(mktemp -d "${TMPDIR:-/tmp}/andromeda-win-bat.XXXXXX")"
trap 'rm -rf "$STAGE_DIR"' EXIT
awk '{ sub(/\r$/, ""); printf "%s\r\n", $0 }' "$RUN_BAT_SRC" > "$STAGE_DIR/run-app.bat"

# Keep the Windows helper beside the launcher, outside Gradle's build tree.
if [[ "$SYNC_ONLY" -eq 0 ]]; then
  bash "$PROJECT_ROOT/scripts/build-live-helper.sh" win32
  cp -R "$PROJECT_ROOT/build/live-helper/windows" "$STAGE_DIR/LiveNext"
fi

COPYFILE_DISABLE=1 tar --no-xattrs \
  -czf - -C "$STAGE_DIR" . \
  | ssh "${SSH_OPTS[@]}" "$WIN_HOST" "tar.exe -xzf - -C \"$WIN_DIR_POSIX\""

if [[ "$SYNC_ONLY" -eq 1 ]]; then
  ELAPSED="$(( $(date +%s) - START_TS ))"
  echo "==> Sync complete in ${ELAPSED}s (--sync-only: Andromeda was not relaunched)."
  exit 0
fi

echo "==> [4/4] Verifying scheduled task '$TASK_NAME' and launching Andromeda on Windows..."
task_status="$(run_win_ps '
$taskName = "LaunchAndromeda"
$expected = "C:\Andromeda-Test\run-app.bat"
$t = Get-ScheduledTask -TaskName $taskName -ErrorAction SilentlyContinue
$act = if ($t) { @($t.Actions) | Select-Object -First 1 } else { $null }
$isInteractive = ($t -and $t.Principal.LogonType -eq "Interactive")
if ($t -and $act -and ($act.Execute -ieq $expected) -and $isInteractive) {
  Write-Output "OK"
} else {
  schtasks /create /tn $taskName /tr $expected /sc ONCE /st 00:00 /f | Out-Null
  if ($LASTEXITCODE -ne 0) {
    Write-Error "Failed to create/update scheduled task $taskName"
    exit 1
  }
  Write-Output "UPDATED"
}
' | tr -d '\r\n ')"

if [[ "$task_status" == "UPDATED" ]]; then
  echo "    Created/updated interactive scheduled task '$TASK_NAME' -> $WIN_DIR_WIN\\run-app.bat"
fi

ssh "${SSH_OPTS[@]}" "$WIN_HOST" "schtasks /run /tn $TASK_NAME"

ELAPSED="$(( $(date +%s) - START_TS ))"
echo "==> Done in ${ELAPSED}s! Andromeda is launching on '$WIN_HOST'."
echo "    Live log from Mac: ssh $WIN_HOST \"Get-Content C:\\Andromeda-Test\\andromeda-dev.log -Tail 60 -Wait\""
