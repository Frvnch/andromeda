#!/usr/bin/env bash
set -euo pipefail

# Reusable ADB memory soak-test harness for Andromeda on Android TV / Chromecast.
# Measures Java Heap, Native Heap, Graphics, and Total PSS via `dumpsys meminfo`
# across repeated top-bar debounce, Details open/scroll/close, and background trim cycles.

DEVICE=""
PACKAGE="dev.andromeda.tv"
ACTIVITY="dev.couchplay.tv.MainActivity"
CYCLES=5
BUDGET_MB=200
OUT_CSV="/tmp/andromeda_tv_mem_soak.csv"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --device) DEVICE="$2"; shift 2 ;;
    --package) PACKAGE="$2"; shift 2 ;;
    --activity) ACTIVITY="$2"; shift 2 ;;
    --cycles) CYCLES="$2"; shift 2 ;;
    --budget-mb) BUDGET_MB="$2"; shift 2 ;;
    --out) OUT_CSV="$2"; shift 2 ;;
    -h|--help)
      cat <<EOF
Usage: $(basename "$0") [options]
  --device <serial>      ADB device serial (e.g. 192.168.4.40:5555)
  --package <pkg>        App package name (default: dev.andromeda.tv)
  --activity <name>      Launcher activity (default: dev.couchplay.tv.MainActivity)
  --cycles <n>           Number of browse/detail/trim soak cycles (default: 5)
  --budget-mb <mb>       Total PSS budget threshold in MB (default: 200)
  --out <csv>            Output CSV path (default: /tmp/andromeda_tv_mem_soak.csv)
EOF
      exit 0
      ;;
    *)
      echo "Unknown argument: $1" >&2
      exit 2
      ;;
  esac
done

if ! command -v adb >/dev/null 2>&1; then
  echo "Error: adb is not installed or not in PATH." >&2
  exit 1
fi

ADB=(adb)
if [[ -n "$DEVICE" ]]; then
  ADB+=(-s "$DEVICE")
fi

# Verify a connected device is ready.
STATE="$("${ADB[@]}" get-state 2>/dev/null || true)"
if [[ "$STATE" != "device" ]]; then
  echo "Error: ADB device is not ready (state='${STATE:-none}'). Connect a TV device or pass --device." >&2
  exit 1
fi

press_key() {
  "${ADB[@]}" shell input keyevent "$1"
}

capture_meminfo() {
  local label="$1"
  local raw
  raw="$("${ADB[@]}" shell dumpsys meminfo "$PACKAGE" | tr -d '\r')"
  local row
  row="$(printf '%s\n' "$raw" | awk '
    /Java Heap:/    { jh = $3 }
    /Native Heap:/  { nh = $3 }
    /Code:/         { cd = $2 }
    /Stack:/        { st = $2 }
    /Graphics:/     { gr = $2 }
    /Private Other:/{ po = $3 }
    /System:/       { sy = $2 }
    /TOTAL PSS:/    { tp = $3 }
    END {
      if (tp == "" || tp == 0) {
        print "ERR"
      } else {
        printf "%.1f,%.1f,%.1f,%.1f,%.1f,%.1f,%.1f,%.1f",
          jh/1024, nh/1024, gr/1024, cd/1024, st/1024, po/1024, sy/1024, tp/1024
      }
    }
  ')"
  if [[ "$row" == "ERR" ]]; then
    echo "Error: failed to parse dumpsys meminfo for $PACKAGE at stage '$label'." >&2
    exit 1
  fi
  local ts
  ts="$(date -u '+%Y-%m-%dT%H:%M:%SZ')"
  echo "${ts},${label},${row}" >> "$OUT_CSV"
  IFS=',' read -r jh nh gr cd st po sy tp <<< "$row"
  printf '%-18s %9.1f %11.1f %10.1f %10.1f\n' "$label" "$jh" "$nh" "$gr" "$tp"
}

echo "timestamp,stage,java_heap_mb,native_heap_mb,graphics_mb,code_mb,stack_mb,private_other_mb,system_mb,total_pss_mb" > "$OUT_CSV"

echo "Cold-starting $PACKAGE/$ACTIVITY on ${DEVICE:-default device}..."
"${ADB[@]}" shell am force-stop "$PACKAGE"
sleep 1
"${ADB[@]}" shell am start -W -n "${PACKAGE}/${ACTIVITY}" >/dev/null
sleep 5

printf '\n%-18s %9s %11s %10s %10s\n' "Stage" "Java(MB)" "Native(MB)" "Gfx(MB)" "PSS(MB)"
printf '%-18s %9s %11s %10s %10s\n' "------------------" "---------" "-----------" "----------" "----------"
capture_meminfo "baseline"

for ((i = 1; i <= CYCLES; i++)); do
  # 1) Rapid top-bar traversal (exercises 300ms debounce — zero intermediate mounts)
  press_key KEYCODE_DPAD_UP
  sleep 0.3
  for _ in 1 2 3 4; do
    press_key KEYCODE_DPAD_RIGHT
    sleep 0.06
  done
  sleep 0.6
  press_key KEYCODE_DPAD_DOWN
  sleep 1.2
  press_key KEYCODE_BACK
  sleep 0.4
  for _ in 1 2 3 4; do
    press_key KEYCODE_DPAD_LEFT
    sleep 0.06
  done
  sleep 0.8

  # 2) Open Details, scroll below fold, return Home
  press_key KEYCODE_DPAD_DOWN
  sleep 0.4
  press_key KEYCODE_DPAD_CENTER
  sleep 3.0
  press_key KEYCODE_DPAD_DOWN
  sleep 0.5
  press_key KEYCODE_BACK
  sleep 1.5
  capture_meminfo "cycle_${i}_home"

  # 3) Background/foreground trim cycle (verifies onTrimMemory reclaim without System.gc)
  press_key KEYCODE_HOME
  sleep 2.0
  "${ADB[@]}" shell am start -n "${PACKAGE}/${ACTIVITY}" >/dev/null
  sleep 2.5
  capture_meminfo "cycle_${i}_trim"
done

SUMMARY="$(awk -F',' '
  NR == 2 { base = $10; peak = $10; last = $10 }
  NR > 2 {
    if ($10 > peak) peak = $10
    last = $10
  }
  END {
    printf "%.1f %.1f %.1f %.1f", base, peak, last, (last - base)
  }
' "$OUT_CSV")"
read -r BASE_MB PEAK_MB FINAL_MB DELTA_MB <<< "$SUMMARY"

printf '\nSummary (CSV: %s)\n' "$OUT_CSV"
printf '  Baseline PSS : %s MB\n' "$BASE_MB"
printf '  Peak PSS     : %s MB\n' "$PEAK_MB"
printf '  Final PSS    : %s MB (delta: %s MB)\n' "$FINAL_MB" "$DELTA_MB"
printf '  Budget       : %s MB\n' "$BUDGET_MB"

OVER_BUDGET="$(awk -v peak="$PEAK_MB" -v final="$FINAL_MB" -v budget="$BUDGET_MB" '
  BEGIN { print ((peak > budget) || (final > budget)) ? 1 : 0 }
')"
if [[ "$OVER_BUDGET" -eq 1 ]]; then
  echo "FAIL: Total PSS exceeded ${BUDGET_MB} MB budget." >&2
  exit 1
fi
echo "PASS: Total PSS remained within ${BUDGET_MB} MB budget."
