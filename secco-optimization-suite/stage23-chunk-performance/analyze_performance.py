#!/usr/bin/env python3
"""Check Stage 23 results CSV for one recording condition.

Usage:
    python3 analyze_performance.py --csv results_client_rec_off.csv

Empty CSV -> NOT TESTED. A comparison needs at least 3 PASS/OK/DONE runs for every
condition (vanilla, suite-off, suite-on) per scenario and one identical device/settings
fingerprint per scenario. Otherwise the scenario is INCONCLUSIVE. The script only
computes medians and percent differences; it never turns one run into a claim.
"""

from __future__ import annotations

import argparse
import csv
import json
import statistics
import sys
from pathlib import Path

CONDITIONS = ("vanilla", "suite-off", "suite-on")
METRICS = [
    ("chunk_rebuild_ms", "lower"),
    ("chunk_upload_ms", "lower"),
    ("avg_fps", "higher"),
    ("low_1pct_fps", "higher"),
    ("p95_ms", "lower"),
    ("p99_ms", "lower"),
    ("server_tick_avg_ms", "lower"),
    ("server_tick_p95_ms", "lower"),
    ("server_tick_p99_ms", "lower"),
    ("gc_per_min", "lower"),
    ("alloc_rate_mb_s", "lower"),
    ("heap_used_kb", "lower"),
    ("rss_kb", "lower"),
]
FINGERPRINT_FIELDS = [
    "device_id", "android_version", "launcher", "launcher_version", "jre",
    "renderer", "world_seed", "settings_fingerprint",
]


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
        status = (row.get("status") or "NOT TESTED").strip().upper()
        if status not in ("PASS", "OK", "DONE"):
            warnings.append(f"run {row.get('run_id')!r} has status {row.get('status')!r} and is ignored")
            continue
        groups.setdefault(scenario, {}).setdefault(condition, []).append(row)

    if not rows:
        return {"status": "NOT TESTED", "rows": 0, "scenarios": {}, "warnings": ["results CSV is empty"]}

    scenarios_out: dict[str, dict] = {}
    overall_pass = True
    for scenario, by_condition in groups.items():
        missing = [c for c in CONDITIONS if len(by_condition.get(c, [])) < 3]
        fingerprints: dict[str, set[tuple]] = {}
        for condition in CONDITIONS:
            prints = set()
            for row in by_condition.get(condition, []):
                prints.add(tuple((row.get(field) or "").strip() for field in FINGERPRINT_FIELDS))
            fingerprints[condition] = prints
        all_prints = set()
        for prints in fingerprints.values():
            all_prints |= prints
        if missing or len(all_prints) != 1:
            overall_pass = False
            reason = []
            if missing:
                reason.append("fewer than 3 runs for: " + ", ".join(missing))
            if len(all_prints) != 1:
                reason.append("device/settings fingerprints differ between runs")
            scenarios_out[scenario] = {"status": "INCONCLUSIVE", "reason": reason,
                                       "runs_per_condition": {c: len(by_condition.get(c, [])) for c in CONDITIONS}}
            continue
        medians: dict[str, dict[str, float | None]] = {}
        for condition in CONDITIONS:
            values: dict[str, float | None] = {}
            for metric, _ in METRICS:
                nums = [to_float(r.get(metric)) for r in by_condition[condition]]
                nums = [n for n in nums if n is not None]
                values[metric] = statistics.median(nums) if nums else None
            medians[condition] = values
        comparisons: dict[str, dict] = {}
        for condition in ("suite-off", "suite-on"):
            comparisons[f"vanilla_vs_{condition}"] = {}
            for metric, direction in METRICS:
                base = medians["vanilla"].get(metric)
                other = medians[condition].get(metric)
                if base is None or other is None or base == 0:
                    continue
                pct = (other - base) / base * 100.0
                better = pct > 0 if direction == "higher" else pct < 0
                comparisons[f"vanilla_vs_{condition}"][metric] = {
                    "vanilla_median": base, "median": other,
                    "percent_change": round(pct, 2), "better": better,
                }
        scenarios_out[scenario] = {
            "status": "PASS",
            "runs_per_condition": {c: len(by_condition.get(c, [])) for c in CONDITIONS},
            "medians": medians,
            "comparisons": comparisons,
        }
    return {
        "status": "PASS" if overall_pass and groups else "INCONCLUSIVE",
        "rows": len(rows),
        "scenarios": scenarios_out,
        "warnings": warnings,
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--csv", required=True)
    args = parser.parse_args()
    path = Path(args.csv)
    if not path.is_file():
        print(json.dumps({"status": "NOT TESTED", "error": f"file not found: {path}"}, indent=2))
        return 1
    with path.open(newline="", encoding="utf-8") as handle:
        rows = [row for row in csv.DictReader(handle) if any((v or "").strip() for v in row.values())]
    result = analyze(rows)
    result["file"] = str(path)
    print(json.dumps(result, indent=2, ensure_ascii=False))
    return 0 if result["status"] in ("PASS", "NOT TESTED") else 2


if __name__ == "__main__":
    sys.exit(main())
