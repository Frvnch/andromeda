---
name: test-release-windows-andromeda
description: >-
  Push current local Andromeda changes from this Mac to the Windows PC (`winpc`)
  via `./push-windows.sh` and launch the app live on the Windows monitor for fast
  local testing without GitHub Releases, tags, or `latest.json` updates. Trigger
  when the user runs `/test-release-windows-andromeda` or asks to test/push
  Andromeda directly on Windows.
---

# Test Andromeda on Windows (`/test-release-windows-andromeda`)

Follow this checklist whenever the user invokes `/test-release-windows-andromeda` or asks to push/test Andromeda live on their Windows PC (`winpc`).

Locate the Andromeda project root (`CouchPlay/` if invoked from the parent workspace, or `.` if already inside `CouchPlay/`).

## Hard Guardrails

- **Never** run `scripts/release.sh`, bump versions, create git tags, push to GitHub, update `releases/latest.json`, build macOS/Android binaries, or deploy `cloud-worker`.
- **Never** block on uncommitted local edits — testing uncommitted Mac edits immediately on Windows is the whole purpose of this workflow.
- **Never** improvise manual `scp`/`rsync`/`tar` sync steps — always execute `./push-windows.sh`.

## Checklist

1. **Check Mode (`--sync-only` vs Full Launch)**
   - If the user explicitly asked to sync files without relaunching Andromeda, run `./push-windows.sh --sync-only`.
   - Otherwise, run `./push-windows.sh` (full sync + interactive relaunch via Task Scheduler `LaunchAndromeda`).

2. **Execute `./push-windows.sh`**
   - Run `./push-windows.sh` (from workspace root or `CouchPlay/push-windows.sh`).
   - If `winpc` is offline or unreachable over SSH, report the exact error clearly and stop.

3. **Verify Launch Status & Inspect Logs (Full Launch Only)**
   - After `./push-windows.sh` triggers `LaunchAndromeda`, wait briefly (about 10–15 seconds for an incremental Gradle compile) and run a read-only SSH check on `winpc` to inspect:
     - Whether `dev.couchplay.desktop.MainKt` is running (`Get-CimInstance Win32_Process | Where-Object { $_.CommandLine -like '*dev.couchplay.desktop.MainKt*' }`)
     - The tail of `C:\Andromeda-Test\andromeda-dev.log` (`Get-Content C:\Andromeda-Test\andromeda-dev.log -Tail 40`)
   - Remember `winpc` uses Windows PowerShell 5.1 over OpenSSH — pass multi-line PowerShell checks with `-NoProfile -NonInteractive -OutputFormat Text -EncodedCommand` (UTF-16LE Base64) to avoid shell escaping issues.
   - If compilation or startup failed, surface the exact error lines from `C:\Andromeda-Test\andromeda-dev.log` immediately so they can be fixed right away.

4. **Report Concise Result**
   - Confirm whether Andromeda synced and launched cleanly on `winpc` (or summarize the exact build/runtime error from `andromeda-dev.log`).
   - Mention the live log command if the user wants to watch Windows output in real time:
     ```bash
     ssh winpc "Get-Content C:\Andromeda-Test\andromeda-dev.log -Tail 60 -Wait"
     ```
