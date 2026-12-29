#!/usr/bin/env bash
# Stage 24 - collect Secco Suite benchmark reports and device data from an Android device.
# Usage:
#   ./collect_android_logs.sh <instance_dir_on_device> [output_dir] [package_name]
# Example:
#   ./collect_android_logs.sh /storage/emulated/0/Android/data/<launcher>/files/games/<instance> captures/run01
# This script only reads from the device. It does not change the game or renderer settings.
set -u

ADB="${ADB:-adb}"
INSTANCE="${1:-}"
OUT="${2:-captures/device_capture}"
PACKAGE="${3:-}"

if ! command -v "$ADB" >/dev/null 2>&1; then
  echo "NOT TESTED: adb not found (set ADB=/path/to/adb or install platform-tools)."
  exit 1
fi
if [ -z "$INSTANCE" ]; then
  echo "Usage: $0 <instance_dir_on_device> [output_dir] [package_name]"
  exit 1
fi
if ! "$ADB" get-state 2>/dev/null | grep -q device; then
  echo "NOT TESTED: no Android device connected (adb devices is empty)."
  exit 1
fi

mkdir -p "$OUT/benchmark" "$OUT/secco-logs" "$OUT/crash-reports"
{
  echo "captured_at=$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  for prop in ro.product.model ro.product.manufacturer ro.build.version.release ro.build.version.sdk \
              ro.product.cpu.abi ro.hardware ro.soc.model; do
    echo "$prop=$("$ADB" shell getprop "$prop" 2>/dev/null | tr -d '\r')"
  done
  echo "adb_devices:"
  "$ADB" devices
} > "$OUT/device-info.txt"

"$ADB" shell dumpsys battery > "$OUT/battery.txt" 2>&1 || true
"$ADB" shell dumpsys thermalservice > "$OUT/thermal.txt" 2>&1 || true
"$ADB" logcat -d -s art > "$OUT/art-gc.log" 2>&1 || true
"$ADB" logcat -d -b crash > "$OUT/crash-logcat.txt" 2>&1 || true
if [ -n "$PACKAGE" ]; then
  PID="$("$ADB" shell pidof "$PACKAGE" 2>/dev/null | tr -d '\r' | awk '{print $1}')"
  if [ -n "$PID" ]; then
    echo "pid=$PID" >> "$OUT/device-info.txt"
    "$ADB" shell dumpsys meminfo "$PID" > "$OUT/meminfo.txt" 2>&1 || true
  fi
fi

"$ADB" pull "$INSTANCE/config/secco-suite/benchmark/." "$OUT/benchmark/" 2>&1 || true
"$ADB" pull "$INSTANCE/config/secco-suite/config.properties" "$OUT/config.properties" 2>&1 || true
"$ADB" pull "$INSTANCE/logs/secco-suite/." "$OUT/secco-logs/" 2>&1 || true
"$ADB" pull "$INSTANCE/logs/latest.log" "$OUT/latest.log" 2>&1 || true
"$ADB" pull "$INSTANCE/crash-reports/." "$OUT/crash-reports/" 2>&1 || true

echo "Captured device data into $OUT"
echo "Next:"
echo "  python3 export_results.py --capture $OUT --condition chunk-on --scenario new_chunk_loading --recording off --repeat 1 \\"
echo "    --launcher <launcher> --launcher-version <ver> --renderer <renderer> --world-seed 24012026 \\"
echo "    --settings-fingerprint <same fingerprint as every other run> --csv results_client_rec_off.csv"
