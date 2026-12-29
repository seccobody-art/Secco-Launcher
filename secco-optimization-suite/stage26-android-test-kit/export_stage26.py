#!/usr/bin/env python3
"""Stage 26 - export one Android capture directory to a CSV row.

Supported scenarios: stationary, fast_camera, new_chunk_loading, chunk_rebuild,
long_exploration. Conditions: suite-off, chunk-on. Recording: off, on.

Usage:
    python3 export_stage26.py --init-template results/STAGE26_RAW_RESULTS.csv
    python3 export_stage26.py --capture captures/run001 --csv results/STAGE26_RAW_RESULTS.csv
    python3 export_stage26.py --capture captures/run001 --csv results/STAGE26_RAW_RESULTS.csv \
        --condition chunk-on --scenario new_chunk_loading --recording off --repeat 1

Metadata comes from <capture>/run.json (created by prepare_capture.py) and can be
overridden with command line flags. A row is VALID only with real Android client
evidence, matching profile/module state, complete fingerprint, no crash/termination
evidence and scenario duration/rebuild rules. Otherwise the row is INVALID (exit 2).
This tool never invents measurements. Missing optional telemetry is recorded in
telemetry_complete and notes.
"""

from __future__ import annotations

import argparse
import contextlib
import csv
import io
import json
import re
import shutil
import sys
import tempfile
from pathlib import Path

VERSION = "1.21.11"
EXPECTED_SEED = "24012026"
EXPECTED_WORLD_SHA256 = "e2c0cee31d88fdc8d1cb279644f85d03bf342dada853af64e0c03ab48969f644"
KIT_ROOT = Path(__file__).resolve().parent
WORLD_ZIP = KIT_ROOT / "world" / "Stage26Base.zip"

SCENARIOS = ("stationary", "fast_camera", "new_chunk_loading", "chunk_rebuild", "long_exploration")
CONDITIONS = ("suite-off", "chunk-on")
RECORDINGS = ("off", "on")
EXPECTED_MODULE = {"suite-off": "DISABLED_CONFIG", "chunk-on": "ENABLED"}
MOVEMENT_SCENARIOS = ("new_chunk_loading", "chunk_rebuild", "long_exploration")
LONG_EXPLORATION_MIN_S = 180.0
LONG_EXPLORATION_TARGET_S = 300.0

FIELDS = [
    "run_id", "condition", "scenario", "recording", "repeat", "duration_s",
    "device_id", "android_version", "sdk_version", "soc", "gpu", "ram_total_kb",
    "launcher", "launcher_version", "jre", "renderer", "world_seed",
    "world_backup_sha256", "settings_fingerprint",
    "avg_fps", "low_1pct_fps", "frame_avg_ms", "frame_p50_ms", "p95_ms", "p99_ms", "max_ms",
    "hitch_gt50", "hitch_gt100",
    "chunk_rebuild_count", "chunk_rebuild_avg_ms", "chunk_rebuild_p50_ms",
    "chunk_rebuild_p95_ms", "chunk_rebuild_p99_ms", "chunk_rebuild_max_ms", "chunk_loads",
    "gc_count_delta", "gc_time_ms_delta", "gc_pause_avg_ms", "gc_per_min",
    "heap_used_kb", "heap_max_kb", "rss_kb", "hwm_kb",
    "battery_pct", "battery_temp_c", "thermal_status",
    "art_gc_pause_count", "art_gc_pause_avg_ms", "art_gc_pause_max_ms",
    "crash_or_termination", "crash_evidence", "telemetry_complete",
    "module_chunk_state", "mods", "report_file", "log_file", "notes", "status",
]

UNSET_VALUES = ("", "UNSET", "NONE", "NA", "N/A", "UNKNOWN")
CRASH_PATTERNS = [
    r"Minecraft has crashed",
    r"FATAL EXCEPTION",
    r"Fatal signal \d+",
    r"java\.lang\.OutOfMemoryError",
    r"EXCEPTION_ACCESS_VIOLATION",
    r"SIGSEGV",
    r"hs_err_pid",
    r"A fatal error has been detected",
    r"Crash report saved",
]
TERMINATION_PATTERNS = [
    r"\bANR in\b",
    r"am_anr",
    r"am_kill",
    r"lowmemorykiller",
    r"\blmkd\b",
    r"Process \S+ has died",
    r"has died",
]


def expected_world_sha() -> str:
    if WORLD_ZIP.is_file():
        import hashlib
        digest = hashlib.sha256(WORLD_ZIP.read_bytes()).hexdigest()
        if digest != EXPECTED_WORLD_SHA256:
            raise SystemExit(
                f"ERROR: world/Stage26Base.zip sha256 {digest} != expected {EXPECTED_WORLD_SHA256}"
            )
    return EXPECTED_WORLD_SHA256


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--capture", help="capture directory")
    p.add_argument("--csv", help="CSV file to append to")
    p.add_argument("--init-template", metavar="CSV", help="create a header-only CSV file")
    p.add_argument("--condition", choices=CONDITIONS)
    p.add_argument("--scenario", choices=SCENARIOS)
    p.add_argument("--recording", choices=RECORDINGS)
    p.add_argument("--repeat", type=int)
    p.add_argument("--run-id")
    p.add_argument("--launcher")
    p.add_argument("--launcher-version")
    p.add_argument("--jre")
    p.add_argument("--renderer")
    p.add_argument("--world-seed")
    p.add_argument("--world-backup-sha256")
    p.add_argument("--settings-fingerprint")
    p.add_argument("--notes")
    p.add_argument("--self-test", action="store_true")
    return p.parse_args(argv)


def numeric(value, default: float = 0.0) -> float:
    try:
        return float(value)
    except (TypeError, ValueError):
        return default


def find_report(capture: Path) -> Path | None:
    candidates = sorted(capture.glob("benchmark/report-*.json"))
    if not candidates:
        candidates = sorted(capture.glob("report-*.json"))
    if not candidates:
        return None

    def ts(path: Path) -> tuple[str, str]:
        try:
            return str(json.loads(path.read_text(encoding="utf-8")).get("timestamp", "")), path.name
        except Exception:  # noqa: BLE001
            return "", path.name

    return max(candidates, key=ts)


def parse_device_info(path: Path) -> dict[str, str]:
    result: dict[str, str] = {}
    if not path.is_file():
        return result
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        if "=" in line and not line.startswith("adb_devices"):
            key, value = line.split("=", 1)
            result[key.strip()] = value.strip()
    return result


def parse_battery(path: Path) -> tuple[int | None, float | None]:
    if not path.is_file():
        return None, None
    text = path.read_text(encoding="utf-8", errors="replace")
    level = None
    temp = None
    m = re.search(r"^\s*level:\s*(\d+)", text, re.MULTILINE)
    if m:
        level = int(m.group(1))
    m = re.search(r"^\s*temperature:\s*(-?\d+)", text, re.MULTILINE)
    if m:
        raw = int(m.group(1))
        temp = round(raw / 10.0, 1) if abs(raw) > 150 else float(raw)
    return level, temp


THERMAL_NAMES = {
    0: "NONE", 1: "LIGHT", 2: "MODERATE", 3: "SEVERE",
    4: "CRITICAL", 5: "EMERGENCY", 6: "SHUTDOWN",
}


def parse_thermal(path: Path) -> str | None:
    if not path.is_file():
        return None
    text = path.read_text(encoding="utf-8", errors="replace")
    for pattern in (r"Thermal Status:\s*(\d+)", r"mStatus=(\d+)", r"status=(\d+)"):
        m = re.search(pattern, text)
        if m:
            value = int(m.group(1))
            return f"{THERMAL_NAMES.get(value, 'UNKNOWN')}({value})"
    return None


def parse_art_gc(path: Path) -> tuple[int, float | None, float | None]:
    if not path.is_file():
        return 0, None, None
    text = path.read_text(encoding="utf-8", errors="replace")
    pauses: list[float] = []
    for line in text.splitlines():
        if "paused" not in line.lower():
            continue
        matches = re.findall(r"paused\s+([\d.]+)\s*ms", line, re.IGNORECASE)
        for value in matches:
            try:
                pauses.append(float(value))
            except ValueError:
                pass
    if not pauses:
        return 0, None, None
    return len(pauses), round(sum(pauses) / len(pauses), 3), round(max(pauses), 3)


def detect_crash(capture: Path, latest_log: str) -> tuple[str, str, bool]:
    """Return (kind, evidence, telemetry_log_present)."""
    evidence = ""
    log_present = False
    crash_dir = capture / "crash-reports"
    if crash_dir.is_dir():
        for p in sorted(crash_dir.rglob("*")):
            if p.is_file() and p.stat().st_size > 0:
                return "CRASH", f"crash report: {p.name}", True
    for name in ("logcat-crash.txt", "logcat-telemetry.txt", "logcat.txt"):
        p = capture / name
        if not p.is_file():
            continue
        log_present = True
        text = p.read_text(encoding="utf-8", errors="replace")
        for pattern in CRASH_PATTERNS:
            m = re.search(pattern, text, re.IGNORECASE)
            if m:
                return "CRASH", f"{name}: {m.group(0)[:100]}", True
        for pattern in TERMINATION_PATTERNS:
            m = re.search(pattern, text, re.IGNORECASE)
            if m:
                return "TERMINATION", f"{name}: {m.group(0)[:100]}", True
    for pattern in CRASH_PATTERNS:
        m = re.search(pattern, latest_log, re.IGNORECASE)
        if m:
            return "CRASH", f"latest.log: {m.group(0)[:100]}", log_present
    return ("NONE" if log_present else "NONE_BY_LATEST_LOG"), "none", log_present


def load_run_metadata(capture: Path, args: argparse.Namespace) -> tuple[dict, list[str]]:
    errors: list[str] = []
    meta: dict = {}
    run_json = capture / "run.json"
    if run_json.is_file():
        try:
            loaded = json.loads(run_json.read_text(encoding="utf-8"))
            if isinstance(loaded, dict):
                meta.update(loaded)
            else:
                errors.append("run.json is not a JSON object")
        except Exception as exc:  # noqa: BLE001
            errors.append(f"cannot parse run.json: {exc}")
    for key, value in (
        ("condition", args.condition), ("scenario", args.scenario), ("recording", args.recording),
        ("repeat", args.repeat), ("run_id", args.run_id), ("launcher", args.launcher),
        ("launcher_version", args.launcher_version), ("jre", args.jre), ("renderer", args.renderer),
        ("world_seed", args.world_seed), ("world_backup_sha256", args.world_backup_sha256),
        ("settings_fingerprint", args.settings_fingerprint),
    ):
        if value is not None and str(value).strip() != "":
            meta[key] = value
    notes = str(meta.get("notes", "") or "").strip()
    if args.notes:
        notes = (notes + "; " if notes else "") + args.notes.strip()
    meta["notes"] = notes
    return meta, errors


def build_row(args: argparse.Namespace) -> tuple[dict[str, str], list[str]]:
    notes: list[str] = []
    errors: list[str] = []
    capture = Path(args.capture) if args.capture else None
    if capture is None or not capture.is_dir():
        return {}, [f"capture directory not found: {args.capture!r}"]
    meta, meta_errors = load_run_metadata(capture, args)
    errors.extend(meta_errors)

    report_path = find_report(capture)
    if report_path is None:
        return {}, errors + ["benchmark report-*.json not found"]
    try:
        report = json.loads(report_path.read_text(encoding="utf-8"))
    except Exception as exc:  # noqa: BLE001
        return {}, errors + [f"cannot parse report json: {exc}"]

    log_path = capture / "latest.log"
    if not log_path.is_file():
        log_text = ""
        errors.append("latest.log missing from capture")
    else:
        log_text = log_path.read_text(encoding="utf-8", errors="replace")

    device_info = parse_device_info(capture / "device-info.txt")
    env = report.get("environment", {}) or {}
    session = report.get("session", {}) or {}
    modules = report.get("modules", {}) or {}
    chunk_state = str((modules.get("chunk") or {}).get("state", "MISSING"))
    chunk_block = session.get("chunk_rebuild")
    if not isinstance(chunk_block, dict):
        chunk_block = {}
        errors.append("report has no session.chunk_rebuild block (old JAR or no timing hook)")

    condition = str(meta.get("condition", "") or "").strip()
    scenario = str(meta.get("scenario", "") or "").strip()
    recording = str(meta.get("recording", "") or "").strip().lower()
    if condition not in CONDITIONS:
        errors.append(f"condition missing or invalid: {condition!r}")
    if scenario not in SCENARIOS:
        errors.append(f"scenario missing or invalid: {scenario!r}")
    if recording not in RECORDINGS:
        errors.append(f"recording missing or invalid: {recording!r}")
    try:
        repeat = int(meta.get("repeat"))
        if repeat < 1:
            raise ValueError
    except (TypeError, ValueError):
        repeat = 0
        errors.append("repeat must be an integer >= 1")
    run_id = str(meta.get("run_id", "") or "").strip()
    if not run_id:
        if condition and scenario and recording and repeat > 0:
            run_id = f"{condition}-{scenario}-rec-{recording}-r{repeat}"
        else:
            errors.append("run_id missing")

    device_id = device_info.get("ro.product.model") or device_info.get("model") or ""
    android_version = device_info.get("ro.build.version.release") or ""
    sdk_version = device_info.get("ro.build.version.sdk") or ""
    soc = device_info.get("soc") or device_info.get("ro.soc.model") or ""
    gpu = device_info.get("gpu") or ""
    ram_total_kb = device_info.get("ram_total_kb") or ""
    launcher = str(meta.get("launcher", "") or "")
    launcher_version = str(meta.get("launcher_version", "") or "")
    jre = str(meta.get("jre", "") or env.get("java", "") or "")
    renderer = str(meta.get("renderer", "") or "")
    world_seed = str(meta.get("world_seed", "") or "")
    world_backup_sha256 = str(meta.get("world_backup_sha256", "") or "").lower()
    fingerprint = str(meta.get("settings_fingerprint", "") or "")

    fingerprint_fields = {
        "device_id": device_id, "android_version": android_version, "sdk_version": sdk_version,
        "soc": soc, "gpu": gpu, "ram_total_kb": ram_total_kb,
        "launcher": launcher, "launcher_version": launcher_version, "jre": jre,
        "renderer": renderer, "world_seed": world_seed,
        "world_backup_sha256": world_backup_sha256, "settings_fingerprint": fingerprint,
    }
    for field_name, value in fingerprint_fields.items():
        if str(value).strip().upper() in UNSET_VALUES:
            errors.append(f"fingerprint field {field_name} is missing")
    if world_seed and world_seed != EXPECTED_SEED:
        errors.append(f"world_seed {world_seed!r} != fixed Stage 26 seed {EXPECTED_SEED}")
    expected_sha = expected_world_sha()
    if world_backup_sha256 and world_backup_sha256 != expected_sha:
        errors.append("world_backup_sha256 does not match world/Stage26Base.zip")

    if env.get("android") is not True:
        errors.append("environment.android is not true (not an Android client run)")
    if str(env.get("minecraft")) != VERSION:
        errors.append(f"environment.minecraft {env.get('minecraft')!r} != {VERSION}")
    mods = env.get("mods") or {}
    if "secco-suite" not in mods:
        errors.append("secco-suite mod is not present in report environment.mods")
    if condition in EXPECTED_MODULE and chunk_state != EXPECTED_MODULE[condition]:
        errors.append(f"chunk module state {chunk_state!r} != expected {EXPECTED_MODULE[condition]!r} for {condition}")

    required_log = (
        ("[Render thread/", "latest.log has no [Render thread/ client marker"),
        ("client entrypoint initialized: adapter=mc1.21.11", "latest.log has no client entrypoint line"),
        ("chunk mixin check: ChunkOcclusionDataBuilder=APPLIED", "latest.log has no Stage 23 chunk mixin APPLIED check"),
        ("chunk measurement mixin check: SectionBuilder=APPLIED", "latest.log has no Stage 24 measurement mixin APPLIED check"),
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
    elif scenario == "long_exploration":
        if duration_s < LONG_EXPLORATION_MIN_S:
            errors.append(f"long_exploration duration {duration_s:.1f}s < {LONG_EXPLORATION_MIN_S:.0f}s minimum")
        elif duration_s < LONG_EXPLORATION_TARGET_S:
            notes.append(f"long_exploration duration {duration_s:.1f}s < {LONG_EXPLORATION_TARGET_S:.0f}s target")
    elif not (100.0 <= duration_s <= 180.0):
        notes.append(f"duration {duration_s:.1f}s outside 120s protocol target")

    rebuild_count = int(numeric(chunk_block.get("count"), 0))
    if scenario in MOVEMENT_SCENARIOS and rebuild_count <= 0:
        errors.append("chunk_rebuild.count is 0 for a movement/rebuild scenario (measurement hook not active?)")
    if scenario in ("stationary", "fast_camera") and rebuild_count == 0:
        notes.append("no section rebuild observed (expected for stationary camera scenarios)")

    crash_kind, crash_evidence, logcat_present = detect_crash(capture, log_text)
    if crash_kind in ("CRASH", "TERMINATION"):
        errors.append(f"crash_or_termination={crash_kind} ({crash_evidence})")

    # Telemetry files are optional for VALID but missing data is flagged in every row.
    telemetry_missing: list[str] = []
    battery_level, battery_temp = parse_battery(capture / "battery.txt")
    if battery_level is None:
        telemetry_missing.append("battery.txt")
    thermal_status = parse_thermal(capture / "thermal.txt")
    if thermal_status is None:
        telemetry_missing.append("thermal.txt")
    art_count, art_avg, art_max = parse_art_gc(capture / "art-gc.log")
    if art_count == 0:
        telemetry_missing.append("art-gc.log")
    if not (capture / "meminfo.txt").is_file():
        telemetry_missing.append("meminfo.txt")
    if not (capture / "config.properties").is_file():
        telemetry_missing.append("config.properties")
    if not logcat_present:
        telemetry_missing.append("logcat telemetry")
    telemetry_complete = "YES" if not telemetry_missing else "NO"
    if telemetry_missing:
        notes.append("eksik telemetri: " + ", ".join(telemetry_missing))

    framing = session.get("frametime_ms", {}) or {}
    hitch = session.get("hitch", {}) or {}
    gc = session.get("gc", {}) or {}
    memory = session.get("memory", {}) or {}
    gc_count = int(numeric(gc.get("count_delta"), 0))
    gc_time_ms = numeric(gc.get("time_ms_delta"), 0.0)
    gc_avg = (gc_time_ms / gc_count) if gc_count > 0 else 0.0
    gc_per_min = (gc_count / duration_s * 60.0) if duration_s > 0 else 0.0

    status = "VALID" if not errors else "INVALID"
    note_text = "; ".join(errors + notes + ([meta.get("notes")] if meta.get("notes") else []))

    row = {
        "run_id": run_id or "UNSET",
        "condition": condition or "UNSET",
        "scenario": scenario or "UNSET",
        "recording": recording or "UNSET",
        "repeat": str(repeat),
        "duration_s": f"{duration_s:.3f}",
        "device_id": device_id or "UNSET",
        "android_version": android_version or "UNSET",
        "sdk_version": sdk_version or "UNSET",
        "soc": soc or "UNSET",
        "gpu": gpu or "UNSET",
        "ram_total_kb": ram_total_kb or "UNSET",
        "launcher": launcher or "UNSET",
        "launcher_version": launcher_version or "UNSET",
        "jre": jre or "UNSET",
        "renderer": renderer or "UNSET",
        "world_seed": world_seed or "UNSET",
        "world_backup_sha256": world_backup_sha256 or "UNSET",
        "settings_fingerprint": fingerprint or "UNSET",
        "avg_fps": f"{numeric(session.get('avg_fps')):.3f}",
        "low_1pct_fps": f"{numeric(session.get('low_1_percent_fps')):.3f}",
        "frame_avg_ms": f"{numeric(framing.get('avg')):.3f}",
        "frame_p50_ms": f"{numeric(framing.get('p50')):.3f}",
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
        "battery_pct": "" if battery_level is None else str(battery_level),
        "battery_temp_c": "" if battery_temp is None else f"{battery_temp:.1f}",
        "thermal_status": thermal_status or "",
        "art_gc_pause_count": str(art_count),
        "art_gc_pause_avg_ms": "" if art_avg is None else f"{art_avg:.3f}",
        "art_gc_pause_max_ms": "" if art_max is None else f"{art_max:.3f}",
        "crash_or_termination": crash_kind,
        "crash_evidence": crash_evidence,
        "telemetry_complete": telemetry_complete,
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


def init_template(path: Path) -> int:
    path.parent.mkdir(parents=True, exist_ok=True)
    if path.is_file() and path.stat().st_size > 0:
        print(f"CSV template already exists and is not empty: {path}")
        return 0
    path.write_text(",".join(FIELDS) + "\n", encoding="utf-8")
    print(f"CSV template created: {path}")
    return 0


def run_export(args: argparse.Namespace) -> int:
    for name in ("capture", "csv"):
        if not getattr(args, name):
            print(f"ERROR: --{name} is required", file=sys.stderr)
            return 1
    row, errors = build_row(args)
    if not row:
        print(json.dumps({"status": "INVALID", "errors": errors}, indent=2, ensure_ascii=False))
        return 2
    append_row(Path(args.csv), row)
    summary = {
        "status": row["status"],
        "run_id": row["run_id"],
        "condition": row["condition"],
        "scenario": row["scenario"],
        "recording": row["recording"],
        "csv": str(args.csv),
        "chunk_rebuild_count": int(row["chunk_rebuild_count"]),
        "crash_or_termination": row["crash_or_termination"],
        "telemetry_complete": row["telemetry_complete"],
        "errors": errors,
        "notes": row["notes"],
    }
    print(json.dumps(summary, indent=2, ensure_ascii=False))
    return 0 if row["status"] == "VALID" else 2


def make_fixture(root: Path, *, scenario: str = "stationary", condition: str = "suite-off",
                 recording: str = "off", rebuild_count: int = 0, duration: float = 120.0,
                 android: bool = True, chunk_state: str | None = None) -> tuple[Path, Path]:
    capture = root / "capture"
    (capture / "benchmark").mkdir(parents=True, exist_ok=True)
    (capture / "crash-reports").mkdir(parents=True, exist_ok=True)
    if chunk_state is None:
        chunk_state = EXPECTED_MODULE[condition]
    run = {
        "run_id": f"test-{condition}-{scenario}-rec-{recording}-r1",
        "condition": condition, "scenario": scenario, "recording": recording, "repeat": 1,
        "launcher": "PojavLauncher", "launcher_version": "v3.0-test", "jre": "21.0-test",
        "renderer": "HolyGL4ES-test", "world_seed": EXPECTED_SEED,
        "world_backup_sha256": expected_world_sha(),
        "settings_fingerprint": "RD6-SD6-Fancy-CloudsOff-ParticlesAll-VSyncOn-720p30",
        "notes": "",
    }
    (capture / "run.json").write_text(json.dumps(run, indent=2), encoding="utf-8")
    report = {
        "schema": "secco-benchmark-v1", "suite_version": "0.1.0",
        "timestamp": "2026-12-29T10:00:00.000Z", "reason": "command",
        "environment": {
            "minecraft": VERSION, "fabric_loader": "0.20.1",
            "fabric_api": "0.141.7+1.21.11", "java": "21.0-test", "os": "Linux",
            "arch": "aarch64", "android": android,
            "mods": {"fabric-api": "0.141.7+1.21.11", "secco-suite": "0.1.0"},
        },
        "session": {
            "duration_seconds": duration, "frames": int(duration * 30), "avg_fps": 30.0,
            "low_1_percent_fps": 20.0,
            "frametime_ms": {"avg": 33.3, "p50": 33.0, "p95": 50.0, "p99": 85.0, "max": 120.0},
            "hitch": {"gt50ms": 4, "gt100ms": 1}, "chunk_loads": 44,
            "chunk_rebuild": {"count": rebuild_count, "avg_ms": 1.5, "p50_ms": 1.1,
                              "p95_ms": 3.2, "p99_ms": 6.4, "max_ms": 9.8},
            "gc": {"count_delta": 6, "time_ms_delta": 21.0},
            "memory": {"heap_used_kb": 512000, "heap_max_kb": 1572864,
                       "rss_kb": 1800000, "hwm_kb": 1900000},
        },
        "modules": {"chunk": {"state": chunk_state, "kind": "OPTIMIZATION", "version": "0.1.0", "conflicts": []}},
    }
    (capture / "benchmark" / "report-20261229-100000-000.json").write_text(json.dumps(report), encoding="utf-8")
    (capture / "latest.log").write_text("\n".join([
        "[10:00:00] [Render thread/INFO]: [SeccoSuite] client entrypoint initialized: adapter=mc1.21.11",
        "[10:00:01] [Render thread/INFO]: [SeccoSuite] chunk mixin check: ChunkOcclusionDataBuilder=APPLIED",
        "[10:00:01] [Render thread/INFO]: [SeccoSuite] chunk measurement mixin check: SectionBuilder=APPLIED",
        "[10:02:00] [Render thread/INFO]: benchmark stopped",
    ]) + "\n", encoding="utf-8")
    (capture / "device-info.txt").write_text("\n".join([
        "captured_at=2026-12-29T10:00:00Z",
        "ro.product.model=SM-A235F", "ro.build.version.release=14",
        "ro.build.version.sdk=34", "soc=Snapdragon 680", "gpu=Adreno (TM) 610",
        "ram_total_kb=3721000", "ro.product.cpu.abi=arm64-v8a", "ro.hardware=qcom",
    ]) + "\n", encoding="utf-8")
    (capture / "battery.txt").write_text("Current Battery Service state:\n  level: 85\n  temperature: 310\n", encoding="utf-8")
    (capture / "thermal.txt").write_text("Thermal Status: 2\n", encoding="utf-8")
    (capture / "art-gc.log").write_text(
        "12-29 10:00:10.000  1234  1234 I art     : Background concurrent GC freed 10 objects, paused 1.250ms total 12.500ms\n"
        "12-29 10:00:20.000  1234  1234 I art     : Background concurrent GC freed 12 objects, paused 2.750ms total 15.000ms\n",
        encoding="utf-8")
    (capture / "meminfo.txt").write_text("Total RAM: 3,721,000K\n", encoding="utf-8")
    (capture / "config.properties").write_text("module.chunk.enabled=" + ("true" if condition == "chunk-on" else "false") + "\n", encoding="utf-8")
    (capture / "logcat-telemetry.txt").write_text("12-29 10:00:00.000  1234  1234 I ActivityManager: start\n", encoding="utf-8")
    csv_path = root / "raw.csv"
    return capture, csv_path


def self_test() -> int:
    failures: list[str] = []

    def export(capture: Path, csv_path: Path) -> tuple[int, dict | None]:
        args = parse_args(["--capture", str(capture), "--csv", str(csv_path)])
        with contextlib.redirect_stdout(io.StringIO()):
            rc = run_export(args)
        rows = list(csv.DictReader(csv_path.open(encoding="utf-8"))) if csv_path.is_file() else []
        return rc, (rows[-1] if rows else None)

    with tempfile.TemporaryDirectory(prefix="stage26-export-selftest-") as tmp:
        root = Path(tmp)
        c, csvp = make_fixture(root / "stationary", scenario="stationary", condition="suite-off", rebuild_count=0)
        rc, row = export(c, csvp)
        if rc != 0 or not row or row["status"] != "VALID":
            failures.append("valid stationary suite-off fixture did not export VALID")

        c, csvp = make_fixture(root / "chunkload", scenario="new_chunk_loading", condition="chunk-on", rebuild_count=120)
        rc, row = export(c, csvp)
        if rc != 0 or not row or row["status"] != "VALID" or row["chunk_rebuild_count"] != "120":
            failures.append("valid new_chunk_loading chunk-on fixture did not export VALID")

        c, csvp = make_fixture(root / "desktop", scenario="stationary", android=False)
        rc, row = export(c, csvp)
        if rc != 2 or not row or row["status"] != "INVALID":
            failures.append("desktop fixture was not rejected")

        c, csvp = make_fixture(root / "zero", scenario="new_chunk_loading", condition="chunk-on", rebuild_count=0)
        rc, row = export(c, csvp)
        if rc != 2 or not row or row["status"] != "INVALID":
            failures.append("movement fixture with zero rebuilds was not rejected")

        c, csvp = make_fixture(root / "state", scenario="stationary", condition="suite-off", chunk_state="ENABLED")
        rc, row = export(c, csvp)
        if rc != 2 or not row or row["status"] != "INVALID":
            failures.append("module state mismatch was not rejected")

        c, csvp = make_fixture(root / "fingerprint", scenario="stationary")
        run = json.loads((c / "run.json").read_text(encoding="utf-8"))
        run["renderer"] = ""
        (c / "run.json").write_text(json.dumps(run), encoding="utf-8")
        rc, row = export(c, csvp)
        if rc != 2 or not row or row["status"] != "INVALID":
            failures.append("missing renderer fingerprint was not rejected")

        c, csvp = make_fixture(root / "crash", scenario="stationary")
        with (c / "latest.log").open("a", encoding="utf-8") as fh:
            fh.write("[10:02:01] [Render thread/FATAL]: Minecraft has crashed!\n")
        rc, row = export(c, csvp)
        if rc != 2 or not row or row["status"] != "INVALID" or row["crash_or_termination"] != "CRASH":
            failures.append("crash marker was not detected/flagged INVALID")

        c, csvp = make_fixture(root / "fast", scenario="fast_camera", condition="chunk-on", rebuild_count=0)
        rc, row = export(c, csvp)
        if rc != 0 or not row or row["status"] != "VALID":
            failures.append("fast_camera fixture with zero rebuilds was not accepted with note")

        c, csvp = make_fixture(root / "longshort", scenario="long_exploration", condition="chunk-on",
                               rebuild_count=200, duration=120.0)
        rc, row = export(c, csvp)
        if rc != 2 or not row or row["status"] != "INVALID":
            failures.append("short long_exploration was not rejected")

        c, csvp = make_fixture(root / "notel", scenario="stationary")
        (c / "battery.txt").unlink()
        (c / "art-gc.log").unlink()
        rc, row = export(c, csvp)
        if rc != 0 or not row or row["status"] != "VALID" or row["telemetry_complete"] != "NO":
            failures.append("missing optional telemetry was not flagged as telemetry_complete=NO")

        tpl = root / "template.csv"
        with contextlib.redirect_stdout(io.StringIO()):
            init_template(tpl)
        rows = list(csv.reader(tpl.open(encoding="utf-8")))
        if len(rows) != 1 or rows[0] != FIELDS:
            failures.append("CSV template header mismatch")

    if failures:
        print("export_stage26 self-test: FAIL")
        for failure in failures:
            print(" - " + failure)
        return 1
    print("export_stage26 self-test: PASS (11 cases)")
    return 0


def main() -> int:
    args = parse_args()
    if args.self_test:
        return self_test()
    if args.init_template:
        return init_template(Path(args.init_template))
    return run_export(args)


if __name__ == "__main__":
    raise SystemExit(main())
