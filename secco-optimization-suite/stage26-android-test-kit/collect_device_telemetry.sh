#!/usr/bin/env bash
# Stage 26 - collect device telemetry and game files from an Android device.
# Only reads from the device. Does not change game, renderer or system settings.
#
# Usage:
#   ./collect_device_telemetry.sh <capture_dir> <instance_dir_on_device> [package_name]
# Example:
#   ./collect_device_telemetry.sh captures/run001 \
#     /storage/emulated/0/Android/data/<launcher>/files/games/<instance> <package_name>
set -u

ADB="${ADB:-adb}"
CAP="${1:-}"
INSTANCE="${2:-}"
PACKAGE="${3:-}"

if [ -z "$CAP" ] || [ -z "$INSTANCE" ]; then
  echo "Usage: $0 <capture_dir> <instance_dir_on_device> [package_name]"
  exit 1
fi
if ! command -v "$ADB" >/dev/null 2>&1; then
  echo "NOT TESTED: adb not found (set ADB=/path/to/adb or install platform-tools)."
  exit 1
fi
if ! "$ADB" get-state 2>/dev/null | grep -q device; then
  echo "NOT TESTED: no Android device connected (adb devices is empty)."
  exit 1
fi

mkdir -p "$CAP/benchmark" "$CAP/secco-logs" "$CAP/crash-reports"

prop() {
  "$ADB" shell getprop "$1" 2>/dev/null | tr -d '\r'
}

MODEL="$(prop ro.product.model)"
RELEASE="$(prop ro.build.version.release)"
SDK="$(prop ro.build.version.sdk)"
ABI="$(prop ro.product.cpu.abi)"
HARDWARE="$(prop ro.hardware)"
SOC="$(prop ro.soc.model)"
if [ -z "$SOC" ]; then SOC="$HARDWARE"; fi
GPU="$("$ADB" shell dumpsys SurfaceFlinger 2>/dev/null | tr -d '\r' | grep -m1 -E 'GLES:' | sed 's/^[[:space:]]*//' || true)"
RAM_KB="$("$ADB" shell "awk '/MemTotal/ {print \$2}' /proc/meminfo" 2>/dev/null | tr -d '\r')"
{
  echo "captured_at=$(date -u +%Y-%m-%dT%H:%M:%SZ)"
  echo "ro.product.model=$MODEL"
  echo "ro.build.version.release=$RELEASE"
  echo "ro.build.version.sdk=$SDK"
  echo "ro.product.cpu.abi=$ABI"
  echo "ro.hardware=$HARDWARE"
  echo "soc=$SOC"
  echo "gpu=$GPU"
  echo "ram_total_kb=$RAM_KB"
  echo "adb_devices:"
  "$ADB" devices
} > "$CAP/device-info.txt"

"$ADB" shell dumpsys battery > "$CAP/battery.txt" 2>&1 || true
"$ADB" shell dumpsys thermalservice > "$CAP/thermal.txt" 2>&1 || true
"$ADB" logcat -d -s art > "$CAP/art-gc.log" 2>&1 || true
"$ADB" logcat -d -b crash > "$CAP/logcat-crash.txt" 2>&1 || true
"$ADB" logcat -d -v time 2>/dev/null | grep -E 'FATAL EXCEPTION|ANR in|am_anr|am_kill|lowmemorykiller|lmkd|has died|OutOfMemory|SIGSEGV|Fatal signal' > "$CAP/logcat-telemetry.txt" 2>&1 || true

if [ -n "$PACKAGE" ]; then
  PID="$("$ADB" shell pidof "$PACKAGE" 2>/dev/null | tr -d '\r' | awk '{print $1}')"
  if [ -n "$PID" ]; then
    echo "package=$PACKAGE" >> "$CAP/device-info.txt"
    echo "pid=$PID" >> "$CAP/device-info.txt"
    "$ADB" shell dumpsys meminfo "$PID" > "$CAP/meminfo.txt" 2>&1 || true
  else
    echo "package=$PACKAGE" >> "$CAP/device-info.txt"
    echo "pid=NOT_RUNNING" >> "$CAP/device-info.txt"
    "$ADB" shell cat /proc/meminfo > "$CAP/meminfo.txt" 2>&1 || true
  fi
else
  "$ADB" shell cat /proc/meminfo > "$CAP/meminfo.txt" 2>&1 || true
fi

"$ADB" pull "$INSTANCE/config/secco-suite/benchmark/." "$CAP/benchmark/" 2>&1 || true
"$ADB" pull "$INSTANCE/config/secco-suite/config.properties" "$CAP/config.properties" 2>&1 || true
"$ADB" pull "$INSTANCE/logs/secco-suite/." "$CAP/secco-logs/" 2>&1 || true
"$ADB" pull "$INSTANCE/logs/latest.log" "$CAP/latest.log" 2>&1 || true
"$ADB" pull "$INSTANCE/crash-reports/." "$CAP/crash-reports/" 2>&1 || true

echo "Captured device data into $CAP"
echo "Next:"
echo "  python3 export_stage26.py --capture \"$CAP\" --csv results/STAGE26_RAW_RESULTS.csv"
