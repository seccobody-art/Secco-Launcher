#!/usr/bin/env python3
"""Check and summarize Stage 20 Android performance results.

Reads results/results.csv (same columns as results-template.csv). A comparison
needs at least 3 runs per condition and identical device/settings fingerprints.
With no rows the status is NOT TESTED. With too few rows or mismatched
conditions the status is INCONCLUSIVE. This script never claims a speedup from
one run.
"""

from __future__ import annotations

import argparse
import csv
import json
import statistics
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent
CONDITIONS = ("vanilla", "particle-off", "particle-on")
METRICS = [
    ("avg_fps", "higher"),
    ("low_1pct_fps", "higher"),
    ("p95_ms", "lower"),
    ("p99_ms", "lower"),
    ("gc_per_min", "lower"),
    ("alloc_rate_mb_s", "lower"),
    ("rss_kb", "lower"),
    ("heap_used_kb", "lower"),
    ("hitch_gt50", "lower"),
    ("hitch_gt100", "lower"),
]
REQUIRED = ["run_id", "condition", "scenario", "repeat", "duration_s", "device_id", "renderer",
            "world_seed", "settings_fingerprint", "avg_fps", "low_1pct_fps", "p95_ms", "p99_ms",
            "gc_per_min", "gc_source", "alloc_rate_mb_s", "alloc_source", "rss_kb",
            "hitch_gt50", "hitch_gt100", "report_file", "status"]
FINGERPRINT_FIELDS = ["device_id", "android_version", "launcher", "launcher_version", "jre",
                      "renderer", "world_seed", "settings_fingerprint"]


def to_float(value: str | None) -> float | None:
    if value is None:
        return None
    value = value.strip().replace(",", ".")
    if value == "" or value.upper() in ("NA", "N/A", "NONE"):
        return None
    try:
        return float(value)
    except ValueError:
        return None


def number(value: float) -> str:
    if abs(value - round(value)) < 1e-9:
        return str(int(round(value)))
    return f"{value:.2f}"


def analyze(rows: list[dict]) -> dict:
    warnings: list[str] = []
    groups: dict[str, dict[str, list[dict]]] = {}
    for row in rows:
        condition = (row.get("condition") or "").strip().lower()
        scenario = (row.get("scenario") or "").strip()
        if condition not in CONDITIONS:
            warnings.append(f"unknown condition in run {row.get('run_id')!r}: {condition!r}")
            continue
        if not scenario:
            warnings.append(f"missing scenario in run {row.get('run_id')!r}")
            continue
        if (row.get("status") or "NOT TESTED").strip().upper() not in ("PASS", "OK", "DONE"):
            warnings.append(f"run {row.get('run_id')!r} has status {row.get('status')!r} and is ignored")
            continue
        groups.setdefault(scenario, {}).setdefault(condition, []).append(row)

    if not rows:
        return {"status": "NOT TESTED", "rows": 0, "scenarios": {}, "warnings": ["results CSV is empty"]}

    scenarios_out = {}
    overall = "PASS"
    for scenario, conditions in sorted(groups.items()):
        scenario_errors: list[str] = []
        fingerprints = {}
        for condition, runs in conditions.items():
            for field in FINGERPRINT_FIELDS:
                values = sorted({(r.get(field) or "").strip() for r in runs})
                if len(values) > 1 or (values and values[0] == ""):
                    scenario_errors.append(f"{condition}: {field} missing or not constant: {values}")
            for r in runs:
                fingerprints[r.get("run_id", "?")] = tuple((r.get(f) or "").strip() for f in FINGERPRINT_FIELDS)
            if len(runs) < 3:
                scenario_errors.append(f"{condition}: {len(runs)} run(s), at least 3 needed")
        present = [c for c in CONDITIONS if c in conditions]
        if len(present) < 2:
            scenario_errors.append(f"less than two conditions present: {present}")
        if len(set(fingerprints.values())) > 1:
            scenario_errors.append("device/settings fingerprint differs between conditions")
        if any(r.get("condition") == "vanilla" for r in rows) and "vanilla" not in conditions:
            scenario_errors.append("vanilla runs exist but not in this scenario")

        stats: dict[str, dict[str, dict]] = {}
        for condition in present:
            runs = conditions[condition]
            stats[condition] = {}
            for metric, _direction in METRICS:
                values = [to_float(r.get(metric)) for r in runs]
                valid = [v for v in values if v is not None]
                if not valid:
                    stats[condition][metric] = {"status": "NOT MEASURED", "n": 0}
                else:
                    stats[condition][metric] = {
                        "status": "OK" if len(valid) >= 3 else "INCONCLUSIVE",
                        "n": len(valid),
                        "median": round(statistics.median(valid), 3),
                        "min": round(min(valid), 3),
                        "max": round(max(valid), 3),
                    }

        scenario_status = "PASS" if not scenario_errors else "INCONCLUSIVE"
        if scenario_status != "PASS":
            overall = "INCONCLUSIVE"
        scenarios_out[scenario] = {
            "status": scenario_status,
            "conditions": present,
            "runs_per_condition": {c: len(conditions[c]) for c in present},
            "errors": scenario_errors,
            "metrics": stats,
        }

    if not groups:
        overall = "INCONCLUSIVE"
    return {"status": overall, "rows": len(rows), "scenarios": scenarios_out, "warnings": warnings}


def render_markdown(result: dict) -> str:
    md = [
        "# Stage 20 - Android 1.21.11 Performance Report",
        "",
        f"Data completeness status: **{result['status']}**",
        "",
        "This is a data-completeness check. It is not proof of a performance change.",
        "A comparison needs at least 3 runs per condition with the same device, world, settings and scenario.",
        "A single run is never used for a performance claim.",
        "",
        "Android device measurements: **NOT TESTED**" if result["status"] == "NOT TESTED" else "",
        "",
        "## Method required on the device",
        "",
        "- Same world (Superflat, seed 12345), same position, same graphics/FPS/VSync/GUI settings.",
        "- Conditions: vanilla (no Secco), Suite Particle OFF, Suite Particle ON.",
        "- Scenario modes from the datapack: 1 = normal particles, 2 = emitter life, 3 = stress.",
        "- 60 s warm-up, then `/seccobench start`, 120 s capture, `/seccobench stop`; repeat at least 3 times.",
        "- Interleave the condition order and wait 2 minutes between runs. Keep power and thermal state recorded.",
        "- Fill `results/results.csv` from the template. For OFF/ON use `report-*.json` numbers. For vanilla use the launcher FPS counter for FPS and `adb`/ART logs for GC and memory.",
        "- Allocation rate has no Secco report field: use Android Studio Memory Profiler or Perfetto in a separate run. If it is not available, set `alloc_rate_mb_s` to `INCONCLUSIVE` and note it.",
        "",
        "## Result",
        "",
    ]
    if result["status"] == "NOT TESTED":
        md.append("No device result rows are present. Performance comparison has not been run on Android.")
    for warning in result.get("warnings", []):
        md.append(f"- WARN: {warning}")
    for scenario, data in result.get("scenarios", {}).items():
        md.extend(["", f"### Scenario {scenario} - {data['status']}", ""])
        md.append("Runs per condition: " + ", ".join(f"{c}={n}" for c, n in data["runs_per_condition"].items()))
        for error in data["errors"]:
            md.append(f"- ERROR: {error}")
        md.extend(["", "| Metric | " + " | ".join(data["conditions"]) + " |",
                   "|---|" + "|".join(["---"] * len(data["conditions"])) + "|"])
        for metric, _direction in METRICS:
            cells = []
            for condition in data["conditions"]:
                stat = data["metrics"][condition][metric]
                if stat["status"] == "NOT MEASURED":
                    cells.append("not measured")
                else:
                    cells.append(f"{number(stat['median'])} [{number(stat['min'])}-{number(stat['max'])}] (n={stat['n']}, {stat['status']})")
            md.append(f"| {metric} | " + " | ".join(cells) + " |")
        md.extend(["", "Values are median [min-max] across runs. No statistical significance test was done."])
    md.append("")
    return "\n".join(md)


def load_rows(csv_path: Path) -> list[dict]:
    with csv_path.open(encoding="utf-8", newline="") as fh:
        reader = csv.DictReader(fh)
        if reader.fieldnames is None:
            return []
        missing = [c for c in REQUIRED if c not in reader.fieldnames]
        if missing:
            raise SystemExit(f"CSV missing columns: {missing}")
        return [row for row in reader if any((v or "").strip() for v in row.values())]


def self_test() -> int:
    base = {
        "duration_s": "120", "device_id": "dev1", "android_version": "14", "launcher": "L",
        "launcher_version": "1", "jre": "21", "renderer": "Zink", "world_seed": "12345",
        "settings_fingerprint": "fps60-rd6", "gc_source": "logcat", "alloc_source": "profiler",
        "report_file": "r.json", "status": "PASS", "scenario": "mode2",
    }
    def row(cond, i):
        r = dict(base)
        r.update({"run_id": f"{cond}-{i}", "condition": cond, "repeat": str(i),
                  "avg_fps": "30", "low_1pct_fps": "20", "p95_ms": "40", "p99_ms": "50",
                  "gc_per_min": "2", "alloc_rate_mb_s": "5", "rss_kb": "1000",
                  "hitch_gt50": "1", "hitch_gt100": "0"})
        return r
    ok = True
    if analyze([])["status"] != "NOT TESTED":
        print("self-test empty: FAIL"); ok = False
    else:
        print("self-test empty: PASS")
    one = analyze([row("particle-on", 1), row("particle-off", 1)])
    if one["status"] != "INCONCLUSIVE":
        print("self-test single run: FAIL"); ok = False
    else:
        print("self-test single run: PASS")
    full_rows = [row(c, i) for c in ("particle-on", "particle-off") for i in (1, 2, 3)]
    full = analyze(full_rows)
    if full["status"] != "PASS":
        print("self-test 3 runs: FAIL", full); ok = False
    else:
        print("self-test 3 runs: PASS")
    mixed = full_rows + [dict(row("particle-on", 4), renderer="GL4ES")]
    if analyze(mixed)["status"] != "INCONCLUSIVE":
        print("self-test mixed settings: FAIL"); ok = False
    else:
        print("self-test mixed settings: PASS")
    return 0 if ok else 1


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--csv", default=str(ROOT / "results" / "results.csv"))
    parser.add_argument("--json-out", default=str(ROOT / "performance_summary.json"))
    parser.add_argument("--md-out", default=str(ROOT / "PERFORMANCE_REPORT.md"))
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        return self_test()
    csv_path = Path(args.csv)
    if not csv_path.is_file():
        template = ROOT / "results-template.csv"
        if not template.is_file():
            raise SystemExit(f"missing CSV: {csv_path}")
        rows = []
    else:
        rows = load_rows(csv_path)
    result = analyze(rows)
    Path(args.json_out).write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    Path(args.md_out).write_text(render_markdown(result), encoding="utf-8")
    print(f"Performance data status: {result['status']} ({result['rows']} rows)")
    for warning in result["warnings"]:
        print(f"WARN: {warning}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
