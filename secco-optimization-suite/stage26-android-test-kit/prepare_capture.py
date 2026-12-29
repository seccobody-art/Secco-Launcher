#!/usr/bin/env python3
"""Stage 26 - create one capture folder with run.json and subfolders.

Example:
    python3 prepare_capture.py --condition suite-off --scenario stationary --recording off --repeat 1 \
        --launcher "PojavLauncher" --launcher-version "v3" --renderer "HolyGL4ES" \
        --settings-fingerprint "RD6-SD6-Fancy-CloudsOff-ParticlesAll-VSyncOn-720p30"
"""

from __future__ import annotations

import argparse
import json
import re
import sys
import tempfile
from pathlib import Path

from export_stage26 import (
    CONDITIONS, SCENARIOS, RECORDINGS, EXPECTED_SEED, expected_world_sha,
)

KIT_ROOT = Path(__file__).resolve().parent
SAFE_RUN_ID = re.compile(r"^[A-Za-z0-9._-]+$")


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--condition", choices=CONDITIONS)
    p.add_argument("--scenario", choices=SCENARIOS)
    p.add_argument("--recording", choices=RECORDINGS)
    p.add_argument("--repeat", type=int)
    p.add_argument("--run-id")
    p.add_argument("--launcher", default="")
    p.add_argument("--launcher-version", default="")
    p.add_argument("--renderer", default="")
    p.add_argument("--jre", default="")
    p.add_argument("--settings-fingerprint", default="")
    p.add_argument("--world-seed", default=EXPECTED_SEED)
    p.add_argument("--world-backup-sha256", default="")
    p.add_argument("--notes", default="")
    p.add_argument("--captures-root", default=str(KIT_ROOT / "captures"))
    p.add_argument("--force", action="store_true")
    p.add_argument("--self-test", action="store_true")
    return p.parse_args(argv)


def create_capture(args: argparse.Namespace) -> tuple[Path | None, str | None]:
    if not all((args.condition, args.scenario, args.recording, args.repeat)):
        return None, "--condition, --scenario, --recording and --repeat are required"
    if args.repeat < 1:
        return None, "--repeat must be >= 1"
    run_id = args.run_id or f"{args.condition}_{args.scenario}_rec-{args.recording}_r{args.repeat}"
    if not SAFE_RUN_ID.match(run_id):
        return None, "run_id may contain only letters, digits, dot, underscore and hyphen"
    root = Path(args.captures_root)
    capture = root / run_id
    if capture.exists() and not args.force:
        return None, f"capture already exists: {capture} (use --force to overwrite run.json only)"
    (capture / "benchmark").mkdir(parents=True, exist_ok=True)
    (capture / "crash-reports").mkdir(parents=True, exist_ok=True)
    run = {
        "run_id": run_id,
        "condition": args.condition,
        "scenario": args.scenario,
        "recording": args.recording,
        "repeat": args.repeat,
        "launcher": args.launcher,
        "launcher_version": args.launcher_version,
        "jre": args.jre,
        "renderer": args.renderer,
        "world_seed": str(args.world_seed),
        "world_backup_sha256": (args.world_backup_sha256 or expected_world_sha()).lower(),
        "settings_fingerprint": args.settings_fingerprint,
        "notes": args.notes,
    }
    (capture / "run.json").write_text(json.dumps(run, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    (capture / "capture_notes.txt").write_text(
        "Bu klasöre oyun dosyalarını koy:\n"
        "- benchmark/report-*.json\n- latest.log\n- config.properties\n"
        "- device-info.txt (collect_device_telemetry.sh oluşturur veya elle doldur)\n"
        "- battery.txt, thermal.txt, art-gc.log, meminfo.txt, logcat-crash.txt, logcat-telemetry.txt\n"
        "- crash-reports/ (varsa)\n"
        "Sonra: python3 export_stage26.py --capture <bu_klasor> --csv results/STAGE26_RAW_RESULTS.csv\n",
        encoding="utf-8")
    return capture, None


def self_test() -> int:
    failures: list[str] = []
    with tempfile.TemporaryDirectory(prefix="stage26-prepare-selftest-") as tmp:
        args = parse_args([
            "--condition", "suite-off", "--scenario", "stationary", "--recording", "off",
            "--repeat", "1", "--launcher", "L", "--launcher-version", "1", "--renderer", "R",
            "--settings-fingerprint", "fp", "--captures-root", tmp,
        ])
        cap, err = create_capture(args)
        if err or cap is None:
            failures.append(f"valid capture not created: {err}")
        else:
            run = json.loads((cap / "run.json").read_text(encoding="utf-8"))
            if run["run_id"] != "suite-off_stationary_rec-off_r1" or run["world_seed"] != EXPECTED_SEED:
                failures.append("run.json content wrong")
            if not (cap / "benchmark").is_dir() or not (cap / "crash-reports").is_dir():
                failures.append("capture subfolders missing")
            cap2, err2 = create_capture(args)
            if err2 is None or cap2 is not None:
                failures.append("existing capture was overwritten without --force")
        bad = parse_args([
            "--condition", "suite-off", "--scenario", "stationary", "--recording", "off",
            "--repeat", "1", "--run-id", "../bad", "--captures-root", tmp,
        ])
        _, err3 = create_capture(bad)
        if err3 is None:
            failures.append("unsafe run_id was not rejected")
    if failures:
        print("prepare_capture self-test: FAIL")
        for failure in failures:
            print(" - " + failure)
        return 1
    print("prepare_capture self-test: PASS (3 cases)")
    return 0


def main() -> int:
    args = parse_args()
    if args.self_test:
        return self_test()
    cap, err = create_capture(args)
    if err:
        print("ERROR: " + err, file=sys.stderr)
        return 1
    print(f"Capture folder ready: {cap}")
    print("Next: copy game files into it, run collect_device_telemetry.sh if adb is available,")
    print(f"then: python3 export_stage26.py --capture {cap} --csv results/STAGE26_RAW_RESULTS.csv")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
