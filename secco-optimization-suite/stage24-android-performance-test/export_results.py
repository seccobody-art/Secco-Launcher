#!/usr/bin/env python3
"""Export one Stage 24 Android run capture to a CSV row.

The capture directory is produced by collect_android_logs.sh and must contain:
    benchmark/report-*.json
    latest.log
    device-info.txt (optional when --device-id/--android-version are given)

A row is written with status VALID only when the report is from an Android client
(environment.android=true), the log has the client entrypoint and both client mixin
checks APPLIED, the expected chunk module state matches the profile, and the required
device/settings fingerprint fields are present. Otherwise status is INVALID and the
command exits 2. The CSV keeps suite-off and chunk-on rows together; the analysis
script needs at least 3 VALID runs for both conditions per scenario.
"""

from __future__ import annotations

import argparse
import csv
import json
import re
import shutil
import sys
import tempfile
from pathlib import Path

VERSION = "1.21.11"
EXPECTED_SEED = "24012026"
SCENARIOS = ("camera_rotation", "new_chunk_loading", "exploration")
CONDITIONS = ("suite-off", "chunk-on")
RECORDINGS = ("off", "on")
EXPECTED_MODULE = {"suite-off": "DISABLED_CONFIG", "chunk-on": "ENABLED"}

FIELDS = [
    "run_id", "condition", "scenario", "recording", "repeat", "duration_s",
    "device_id", "android_version", "launcher", "launcher_version", "jre", "renderer",
    "world_seed", "settings_fingerprint", "avg_fps", "low_1pct_fps", "frame_avg_ms",
    "p95_ms", "p99_ms", "max_ms", "hitch_gt50", "hitch_gt100",
    "chunk_rebuild_count", "chunk_rebuild_avg_ms", "chunk_rebuild_p50_ms",
    "chunk_rebuild_p95_ms", "chunk_rebuild_p99_ms", "chunk_rebuild_max_ms",
    "chunk_loads", "gc_count_delta", "gc_time_ms_delta", "gc_pause_avg_ms", "gc_per_min",
    "heap_used_kb", "heap_max_kb", "rss_kb", "hwm_kb", "module_chunk_state", "mods",
    "report_file", "log_file", "notes", "status",
]

UNSET_VALUES = ("", "UNSET", "NONE", "NA", "N/A")


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--capture", help="capture directory from collect_android_logs.sh")
    p.add_argument("--report", help="explicit report-*.json path (default: newest in capture/benchmark)")
    p.add_argument("--condition", choices=CONDITIONS)
    p.add_argument("--scenario", choices=SCENARIOS)
    p.add_argument("--recording", choices=RECORDINGS, required=False)
    p.add_argument("--repeat", type=int, default=0)
    p.add_argument("--run-id", default="")
    p.add_argument("--device-id", default="")
    p.add_argument("--android-version", default="")
    p.add_argument("--launcher", default="")
    p.add_argument("--launcher-version", default="")
    p.add_argument("--jre", default="")
    p.add_argument("--renderer", default="")
    p.add_argument("--world-seed", default=EXPECTED_SEED)
    p.add_argument("--settings-fingerprint", default="")
    p.add_argument("--notes", default="")
    p.add_argument("--csv", help="CSV file to append to")
    p.add_argument("--self-test", action="store_true")
    return p.parse_args(argv)


def find_report(capture: Path, explicit: str | None) -> Path | None:
    if explicit:
        p = Path(explicit)
        return p if p.is_file() else None
    candidates = sorted(capture.glob("benchmark/report-*.json"))
    if not candidates:
        candidates = sorted(capture.glob("report-*.json"))
    if not candidates:
        return None

    def report_ts(path: Path) -> str:
        try:
            data = json.loads(path.read_text(encoding="utf-8"))
            return str(data.get("timestamp", ""))
        except Exception:  # noqa: BLE001
            return ""

    return max(candidates, key=lambda p: (report_ts(p), p.name))


def parse_device_info(path: Path) -> dict[str, str]:
    result: dict[str, str] = {}
    if not path.is_file():
        return result
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        if "=" in line and not line.startswith("adb_devices"):
            key, value = line.split("=", 1)
            result[key.strip()] = value.strip()
    return result


def numeric(value, default=0.0) -> float:
    try:
        return float(value)
    except (TypeError, ValueError):
        return default


def build_row(args: argparse.Namespace) -> tuple[dict[str, str], list[str]]:
    notes: list[str] = []
    errors: list[str] = []
    capture = Path(args.capture) if args.capture else None
    report_path = find_report(capture, args.report) if capture else (Path(args.report) if args.report else None)
    if report_path is None or not report_path.is_file():
        return {}, ["benchmark report-*.json not found"]
    try:
        report = json.loads(report_path.read_text(encoding="utf-8"))
    except Exception as exc:  # noqa: BLE001
        return {}, [f"cannot parse report json: {exc}"]

    log_path = (capture / "latest.log") if capture else None
    if log_path is None or not log_path.is_file():
        log_text = ""
        errors.append("latest.log missing from capture")
    else:
        log_text = log_path.read_text(encoding="utf-8", errors="replace")

    device_info = parse_device_info(capture / "device-info.txt") if capture else {}
    env = report.get("environment", {}) or {}
    session = report.get("session", {}) or {}
    modules = report.get("modules", {}) or {}
    chunk_state = str((modules.get("chunk") or {}).get("state", "MISSING"))
    chunk_block = session.get("chunk_rebuild")
    if not isinstance(chunk_block, dict):
        chunk_block = {}
        errors.append("report has no session.chunk_rebuild block (old JAR or no timing hook)")

    device_id = args.device_id or device_info.get("ro.product.model", "")
    android_version = args.android_version or device_info.get("ro.build.version.release", "")
    launcher = args.launcher
    launcher_version = args.launcher_version
    jre = args.jre or str(env.get("java", ""))
    renderer = args.renderer
    world_seed = str(args.world_seed or "")
    fingerprint = args.settings_fingerprint

    for field_name, value in (
        ("device_id", device_id), ("android_version", android_version),
        ("launcher", launcher), ("launcher_version", launcher_version),
        ("jre", jre), ("renderer", renderer), ("world_seed", world_seed),
        ("settings_fingerprint", fingerprint),
    ):
        if str(value).strip().upper() in UNSET_VALUES:
            errors.append(f"fingerprint field {field_name} is missing")

    if env.get("android") is not True:
        errors.append("environment.android is not true (this is not an Android client run)")
    if str(env.get("minecraft")) != VERSION:
        errors.append(f"environment.minecraft {env.get('minecraft')!r} != {VERSION}")
    mods = env.get("mods") or {}
    if "secco-suite" not in mods:
        errors.append("secco-suite mod not present in report environment.mods")

    if args.condition and args.condition in EXPECTED_MODULE:
        want_state = EXPECTED_MODULE[args.condition]
        if chunk_state != want_state:
            errors.append(f"chunk module state {chunk_state!r} != expected {want_state!r} for {args.condition}")

    required_log = (
        ("[Render thread/", "latest.log has no [Render thread/ client marker"),
        ("client entrypoint initialized: adapter=mc1.21.11", "latest.log has no client entrypoint line"),
        ("chunk mixin check: ChunkOcclusionDataBuilder=APPLIED", "latest.log has no chunk mixin APPLIED check"),
        ("chunk measurement mixin check: SectionBuilder=APPLIED",
         "latest.log has no chunk measurement mixin APPLIED check"),
    )
    if log_text:
        for needle, message in required_log:
            if needle not in log_text:
                errors.append(message)

    frames = int(numeric(session.get("frames"), 0))
    duration_s = numeric(session.get("duration_seconds"), 0.0)
    if frames <= 0:
        errors.append("session.frames is 0 (no rendered client frames captured)")
    if duration_s < 60.0:
        errors.append(f"session duration {duration_s:.1f}s < 60s protocol minimum")
    elif not (100.0 <= duration_s <= 180.0):
        notes.append(f"duration {duration_s:.1f}s outside 120s protocol target")

    rebuild_count = int(numeric(chunk_block.get("count"), 0))
    if args.scenario in ("new_chunk_loading", "exploration") and rebuild_count <= 0:
        errors.append("chunk_rebuild.count is 0 for a movement scenario (measurement hook not active?)")
    if args.scenario == "camera_rotation" and rebuild_count == 0:
        notes.append("no section rebuild observed during stationary camera rotation")
    if args.world_seed != EXPECTED_SEED:
        errors.append(f"world_seed {args.world_seed!r} != fixed Stage 24 seed {EXPECTED_SEED}")

    framing = session.get("frametime_ms", {}) or {}
    hitch = session.get("hitch", {}) or {}
    gc = session.get("gc", {}) or {}
    memory = session.get("memory", {}) or {}
    gc_count = int(numeric(gc.get("count_delta"), 0))
    gc_time_ms = numeric(gc.get("time_ms_delta"), 0.0)
    gc_avg = (gc_time_ms / gc_count) if gc_count > 0 else 0.0
    gc_per_min = (gc_count / duration_s * 60.0) if duration_s > 0 else 0.0

    condition = args.condition or "UNSET"
    scenario = args.scenario or "UNSET"
    recording = args.recording or "UNSET"
    repeat = args.repeat
    run_id = args.run_id or f"{condition}-{scenario}-rec-{recording}-r{repeat}"
    status = "VALID" if not errors else "INVALID"
    note_text = "; ".join(errors + notes + ([args.notes] if args.notes else []))

    row = {
        "run_id": run_id,
        "condition": condition,
        "scenario": scenario,
        "recording": recording,
        "repeat": str(repeat),
        "duration_s": f"{duration_s:.3f}",
        "device_id": device_id or "UNSET",
        "android_version": android_version or "UNSET",
        "launcher": launcher or "UNSET",
        "launcher_version": launcher_version or "UNSET",
        "jre": jre or "UNSET",
        "renderer": renderer or "UNSET",
        "world_seed": world_seed or "UNSET",
        "settings_fingerprint": fingerprint or "UNSET",
        "avg_fps": f"{numeric(session.get('avg_fps')):.3f}",
        "low_1pct_fps": f"{numeric(session.get('low_1_percent_fps')):.3f}",
        "frame_avg_ms": f"{numeric(framing.get('avg')):.3f}",
        "p95_ms": f"{numeric(framing.get('p95')):.3f}",
        "p99_ms": f"{numeric(framing.get('p99')):.3f}",
        "max_ms": f"{numeric(framing.get('max')):.3f}",
        "hitch_gt50": str(int(numeric(hitch.get("gt50ms"), 0))),
        "hitch_gt100": str(int(numeric(hitch.get("gt100ms"), 0))),
        "chunk_rebuild_count": str(rebuild_count),
        "chunk_rebuild_avg_ms": f"{numeric(chunk_block.get('avg_ms')):.3f}",
        "chunk_rebuild_p50_ms": f"{numeric(chunk_block.get('p50_ms')):.3f}",
        "chunk_rebuild_p95_ms": f"{numeric(chunk_block.get('p95_ms')):.3f}",
        "chunk_rebuild_p99_ms": f"{numeric(chunk_block.get('p99_ms')):.3f}",
        "chunk_rebuild_max_ms": f"{numeric(chunk_block.get('max_ms')):.3f}",
        "chunk_loads": str(int(numeric(session.get("chunk_loads"), 0))),
        "gc_count_delta": str(gc_count),
        "gc_time_ms_delta": f"{gc_time_ms:.3f}",
        "gc_pause_avg_ms": f"{gc_avg:.3f}",
        "gc_per_min": f"{gc_per_min:.3f}",
        "heap_used_kb": str(int(numeric(memory.get("heap_used_kb"), 0))),
        "heap_max_kb": str(int(numeric(memory.get("heap_max_kb"), 0))),
        "rss_kb": str(int(numeric(memory.get("rss_kb"), 0))),
        "hwm_kb": str(int(numeric(memory.get("hwm_kb"), 0))),
        "module_chunk_state": chunk_state,
        "mods": json.dumps(mods, sort_keys=True, separators=(",", ":")),
        "report_file": report_path.name,
        "log_file": "latest.log" if log_text else "missing",
        "notes": note_text,
        "status": status,
    }
    return row, errors


def append_row(csv_path: Path, row: dict[str, str]) -> None:
    csv_path.parent.mkdir(parents=True, exist_ok=True)
    exists = csv_path.is_file() and csv_path.stat().st_size > 0
    with csv_path.open("a", newline="", encoding="utf-8") as fh:
        writer = csv.DictWriter(fh, fieldnames=FIELDS)
        if not exists:
            writer.writeheader()
        writer.writerow(row)


def run_export(args: argparse.Namespace) -> int:
    for name in ("capture", "condition", "scenario", "csv"):
        if not getattr(args, name):
            print(f"ERROR: --{name} is required", file=sys.stderr)
            return 1
    if not args.recording:
        print("ERROR: --recording off|on is required (recording off and on are kept separate)", file=sys.stderr)
        return 1
    row, errors = build_row(args)
    if not row:
        print(json.dumps({"status": "INVALID", "errors": errors}, indent=2))
        return 2
    append_row(Path(args.csv), row)
    summary = {
        "status": row["status"],
        "run_id": row["run_id"],
        "csv": str(args.csv),
        "command": row["condition"],
        "scenario": row["scenario"],
        "recording": row["recording"],
        "chunk_rebuild_count": int(row["chunk_rebuild_count"]),
        "errors": errors,
        "notes": row["notes"],
    }
    print(json.dumps(summary, indent=2))
    return 0 if row["status"] == "VALID" else 2


def make_fixture(root: Path, *, android: bool = True, chunk_state: str = "ENABLED",
                 rebuild_count: int = 120, scenario_ok: bool = True) -> tuple[Path, Path]:
    capture = root / "capture"
    (capture / "benchmark").mkdir(parents=True, exist_ok=True)
    report = {
        "schema": "secco-benchmark-v1",
        "suite_version": "0.1.0",
        "timestamp": "2026-12-28T17:00:00.000Z",
        "reason": "command",
        "environment": {
            "minecraft": "1.21.11", "fabric_loader": "0.20.1",
            "fabric_api": "0.141.7+1.21.11", "java": "21.0.13.1", "os": "Linux",
            "arch": "aarch64", "android": android, "mods": {"fabric-api": "0.141.7+1.21.11", "secco-suite": "0.1.0"},
        },
        "session": {
            "duration_seconds": 120.0, "frames": 7200, "avg_fps": 60.0, "low_1_percent_fps": 45.0,
            "frametime_ms": {"avg": 16.667, "p50": 16.667, "p95": 24.5, "p99": 45.2, "max": 71.0},
            "hitch": {"gt50ms": 2, "gt100ms": 0}, "chunk_loads": 44,
            "chunk_rebuild": {"count": rebuild_count, "avg_ms": 1.5, "p50_ms": 1.1,
                              "p95_ms": 3.2, "p99_ms": 6.4, "max_ms": 9.8},
            "gc": {"count_delta": 6, "time_ms_delta": 21.0},
            "memory": {"heap_used_kb": 512000, "heap_max_kb": 1572864, "rss_kb": 1800000, "hwm_kb": 1900000},
        },
        "modules": {"chunk": {"state": chunk_state, "kind": "OPTIMIZATION", "version": "0.1.0", "conflicts": []}},
    }
    (capture / "benchmark" / "report-20261228-170000-000.json").write_text(json.dumps(report), encoding="utf-8")
    (capture / "latest.log").write_text("\n".join([
        "[17:00:00] [Render thread/INFO]: [SeccoSuite] client entrypoint initialized: adapter=mc1.21.11",
        "[17:00:01] [Render thread/INFO]: [SeccoSuite] chunk mixin check: ChunkOcclusionDataBuilder=APPLIED",
        "[17:00:01] [Render thread/INFO]: [SeccoSuite] chunk measurement mixin check: SectionBuilder=APPLIED",
    ]) + "\n", encoding="utf-8")
    (capture / "device-info.txt").write_text("ro.product.model=SM-A235F\nro.build.version.release=14\n", encoding="utf-8")
    csv_path = root / "results.csv"
    return capture, csv_path


def self_test() -> int:
    failures: list[str] = []
    with tempfile.TemporaryDirectory(prefix="stage24-export-selftest-") as tmp:
        root = Path(tmp)
        # 1) Valid Android chunk-on capture.
        capture, csv_path = make_fixture(root / "valid", chunk_state="ENABLED", rebuild_count=120)
        args = parse_args([
            "--capture", str(capture), "--condition", "chunk-on", "--scenario", "new_chunk_loading",
            "--recording", "off", "--repeat", "1", "--launcher", "PojavLauncher", "--launcher-version", "v3",
            "--renderer", "HolyGL4ES", "--settings-fingerprint", "RD6-SD6-Fancy", "--csv", str(csv_path),
        ])
        if run_export(args) != 0:
            failures.append("valid fixture did not export")
        rows = list(csv.DictReader(csv_path.open(encoding="utf-8")))
        if len(rows) != 1 or rows[0]["status"] != "VALID":
            failures.append("valid fixture row is not VALID")
        if not rows or rows[0]["chunk_rebuild_p95_ms"] != "3.200" or rows[0]["avg_fps"] != "60.000":
            failures.append("valid fixture metrics not parsed")
        # 2) Non-Android report must be INVALID.
        capture2, csv2 = make_fixture(root / "desktop", android=False, chunk_state="ENABLED")
        rc2 = run_export(parse_args([
            "--capture", str(capture2), "--condition", "chunk-on", "--scenario", "camera_rotation",
            "--recording", "off", "--repeat", "1", "--launcher", "X", "--launcher-version", "1",
            "--renderer", "Y", "--settings-fingerprint", "Z", "--csv", str(csv2),
        ]))
        row2 = list(csv.DictReader(csv2.open(encoding="utf-8")))[0]
        if rc2 != 2 or row2["status"] != "INVALID":
            failures.append("desktop fixture was not rejected")
        # 3) Movement scenario with zero rebuilds must be INVALID.
        capture3, csv3 = make_fixture(root / "zero", chunk_state="ENABLED", rebuild_count=0)
        rc3 = run_export(parse_args([
            "--capture", str(capture3), "--condition", "chunk-on", "--scenario", "exploration",
            "--recording", "off", "--repeat", "1", "--launcher", "X", "--launcher-version", "1",
            "--renderer", "Y", "--settings-fingerprint", "Z", "--csv", str(csv3),
        ]))
        if rc3 != 2:
            failures.append("zero rebuild movement fixture was not rejected")
        # 4) Module state mismatch must be INVALID.
        capture4, csv4 = make_fixture(root / "mismatch", chunk_state="ENABLED")
        rc4 = run_export(parse_args([
            "--capture", str(capture4), "--condition", "suite-off", "--scenario", "camera_rotation",
            "--recording", "on", "--repeat", "1", "--launcher", "X", "--launcher-version", "1",
            "--renderer", "Y", "--settings-fingerprint", "Z", "--csv", str(csv4),
        ]))
        if rc4 != 2:
            failures.append("module state mismatch fixture was not rejected")
        # 5) Missing fingerprint field must be INVALID.
        capture5, csv5 = make_fixture(root / "nofp", chunk_state="ENABLED")
        rc5 = run_export(parse_args([
            "--capture", str(capture5), "--condition", "chunk-on", "--scenario", "camera_rotation",
            "--recording", "off", "--repeat", "1", "--launcher", "X", "--launcher-version", "1",
            "--settings-fingerprint", "Z", "--csv", str(csv5),
        ]))
        if rc5 != 2:
            failures.append("missing renderer fingerprint was not rejected")
    if failures:
        print("export_results self-test: FAIL")
        for failure in failures:
            print(" - " + failure)
        return 1
    print("export_results self-test: PASS (5 cases)")
    return 0


def main() -> int:
    args = parse_args()
    if args.self_test:
        return self_test()
    return run_export(args)


if __name__ == "__main__":
    raise SystemExit(main())
