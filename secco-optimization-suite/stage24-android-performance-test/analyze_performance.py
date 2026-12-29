#!/usr/bin/env python3
"""Analyze one Stage 24 results CSV (one recording state: off or on).

Usage:
    python3 analyze_performance.py --csv results_client_rec_off.csv
    python3 analyze_performance.py --csv results_client_rec_off.csv --md-out results/REPORT_rec_off.md

Rules:
- Empty/header-only CSV -> NOT TESTED.
- Every scenario (camera_rotation, new_chunk_loading, exploration) needs at least
  3 VALID runs for both suite-off and chunk-on in the same CSV.
- All runs of one scenario need one identical device/settings fingerprint and one
  recording state. Mixed recording or fingerprint -> INCONCLUSIVE.
- Fewer than 3 runs -> INCONCLUSIVE.
- PASS means the comparison data is complete and valid. It is not a claim that the
  optimization is faster; percent changes are simple median differences.

The script never invents a run and never turns an INVALID row into a result.
"""

from __future__ import annotations

import argparse
import csv
import json
import statistics
import sys
import tempfile
from pathlib import Path

CONDITIONS = ("suite-off", "chunk-on")
SCENARIOS = ("camera_rotation", "new_chunk_loading", "exploration")
VALID_STATUSES = ("VALID",)
METRICS = [
    ("avg_fps", "higher", "Ortalama FPS"),
    ("low_1pct_fps", "higher", "1% low FPS"),
    ("frame_avg_ms", "lower", "Ortalama frametime ms"),
    ("p95_ms", "lower", "P95 frametime ms"),
    ("p99_ms", "lower", "P99 frametime ms"),
    ("max_ms", "lower", "Maks frametime ms"),
    ("hitch_gt50", "lower", ">50 ms takılma sayısı"),
    ("chunk_rebuild_count", None, "Chunk rebuild sayısı"),
    ("chunk_rebuild_avg_ms", "lower", "Chunk rebuild ort. ms"),
    ("chunk_rebuild_p95_ms", "lower", "Chunk rebuild P95 ms"),
    ("chunk_rebuild_p99_ms", "lower", "Chunk rebuild P99 ms"),
    ("chunk_rebuild_max_ms", "lower", "Chunk rebuild maks ms"),
    ("chunk_loads", None, "Chunk load sayısı"),
    ("gc_per_min", "lower", "GC/dk"),
    ("gc_time_ms_delta", "lower", "GC toplam ms"),
    ("gc_pause_avg_ms", "lower", "GC ort. pause ms"),
    ("heap_used_kb", "lower", "Heap kullanılan KB"),
    ("rss_kb", "lower", "RSS KB"),
]
FINGERPRINT_FIELDS = [
    "device_id", "android_version", "launcher", "launcher_version", "jre",
    "renderer", "world_seed", "settings_fingerprint",
]


def to_float(value: str | None) -> float | None:
    if value is None:
        return None
    value = value.strip().replace(",", ".")
    if value == "" or value.upper() in ("NA", "N/A", "NONE", "UNSET"):
        return None
    try:
        return float(value)
    except ValueError:
        return None


def analyze(rows: list[dict]) -> dict:
    warnings: list[str] = []
    if not rows:
        return {"status": "NOT TESTED", "rows": 0, "scenarios": {}, "warnings": ["results CSV has no data rows"]}

    valid_rows: list[dict] = []
    for row in rows:
        status = (row.get("status") or "").strip().upper()
        if status not in VALID_STATUSES:
            warnings.append(f"run {row.get('run_id')!r} has status {row.get('status')!r} and is ignored")
            continue
        condition = (row.get("condition") or "").strip().lower()
        scenario = (row.get("scenario") or "").strip()
        if condition not in CONDITIONS:
            warnings.append(f"unknown condition in run {row.get('run_id')!r}: {condition!r}")
            continue
        if scenario not in SCENARIOS:
            warnings.append(f"unknown scenario in run {row.get('run_id')!r}: {scenario!r}")
            continue
        valid_rows.append(row)

    if not valid_rows:
        return {"status": "INCONCLUSIVE", "rows": len(rows), "scenarios": {},
                "warnings": warnings or ["no VALID rows"]}

    grouped: dict[str, dict[str, list[dict]]] = {}
    for row in valid_rows:
        grouped.setdefault(row["scenario"].strip(), {}).setdefault((row.get("condition") or "").strip().lower(), []).append(row)

    scenarios_out: dict[str, dict] = {}
    all_scenarios_pass = True
    for scenario in SCENARIOS:
        by_condition = grouped.get(scenario, {})
        missing = [c for c in CONDITIONS if len(by_condition.get(c, [])) < 3]
        reasons: list[str] = []
        if missing:
            reasons.append("fewer than 3 VALID runs for: " + ", ".join(missing))
        recording_values = {(r.get("recording") or "").strip().lower() for c in CONDITIONS for r in by_condition.get(c, [])}
        if len(recording_values) > 1:
            reasons.append("mixed recording states in one CSV: " + ", ".join(sorted(recording_values)))
        fingerprints: set[tuple] = set()
        for condition in CONDITIONS:
            for row in by_condition.get(condition, []):
                fingerprints.add(tuple((row.get(field) or "").strip() for field in FINGERPRINT_FIELDS))
        if len(fingerprints) > 1:
            reasons.append("device/settings/world fingerprints differ between runs")

        if not by_condition:
            all_scenarios_pass = False
            scenarios_out[scenario] = {"status": "NOT TESTED", "reason": ["no VALID runs for this scenario"],
                                       "runs_per_condition": {c: 0 for c in CONDITIONS}}
            continue
        if reasons:
            all_scenarios_pass = False
            scenarios_out[scenario] = {
                "status": "INCONCLUSIVE", "reason": reasons,
                "runs_per_condition": {c: len(by_condition.get(c, [])) for c in CONDITIONS},
            }
            continue

        medians: dict[str, dict[str, float | None]] = {}
        for condition in CONDITIONS:
            values: dict[str, float | None] = {}
            for metric, _direction, _label in METRICS:
                nums = [to_float(r.get(metric)) for r in by_condition[condition]]
                nums = [n for n in nums if n is not None]
                values[metric] = statistics.median(nums) if nums else None
            medians[condition] = values

        comparisons: dict[str, dict] = {}
        for metric, direction, _label in METRICS:
            base = medians["suite-off"].get(metric)
            other = medians["chunk-on"].get(metric)
            if base is None or other is None or base == 0:
                continue
            pct = (other - base) / base * 100.0
            better = None
            if direction is not None:
                better = pct > 0 if direction == "higher" else pct < 0
            comparisons[metric] = {
                "suite_off_median": base,
                "chunk_on_median": other,
                "percent_change": round(pct, 2),
                "direction": direction,
                "better": better,
            }
        scenarios_out[scenario] = {
            "status": "PASS",
            "runs_per_condition": {c: len(by_condition.get(c, [])) for c in CONDITIONS},
            "recording": sorted(recording_values)[0] if recording_values else "",
            "medians": medians,
            "comparisons": comparisons,
        }

    if all_scenarios_pass:
        status = "PASS"
    elif any(v["status"] == "PASS" for v in scenarios_out.values()):
        status = "INCONCLUSIVE"
    elif all(v["status"] == "NOT TESTED" for v in scenarios_out.values()):
        status = "NOT TESTED"
    else:
        status = "INCONCLUSIVE"
    return {"status": status, "rows": len(valid_rows), "scenarios": scenarios_out, "warnings": warnings}


def render_markdown(result: dict, csv_file: str) -> str:
    lines = [
        "# Stage 24 - Android Performance Results",
        "",
        f"- CSV: `{csv_file}`",
        f"- Veri durumu: **{result['status']}**",
        f"- Geçerli satır sayısı: {result.get('rows', 0)}",
        "",
        "Not: PASS yalnız veri tamlığı ve fingerprint uyumudur. Performans kazancı iddiası",
        "değildir. Yüzde farkları chunk-on medyanının suite-off medyanına göre farkıdır.",
        "",
    ]
    for scenario in SCENARIOS:
        data = result.get("scenarios", {}).get(scenario)
        lines.extend([f"## {scenario}", ""])
        if not data:
            lines.extend(["**NOT TESTED** - bu senaryo için geçerli koşu yok.", ""])
            continue
        if data["status"] != "PASS":
            lines.append(f"**{data['status']}** - " + "; ".join(data.get("reason", [])))
            lines.append("")
            continue
        lines.append(f"Durum: **PASS** (veri tamlığı). Kayıt: **{data.get('recording', '')}**. "
                     f"Koşu sayısı: suite-off={data['runs_per_condition']['suite-off']}, "
                     f"chunk-on={data['runs_per_condition']['chunk-on']}.")
        lines.extend([
            "",
            "| Metrik | suite-off medyan | chunk-on medyan | Değişim | Yön |",
            "|---|---:|---:|---:|---|",
        ])
        for metric, direction, label in METRICS:
            comp = data["comparisons"].get(metric)
            if not comp:
                continue
            if comp["better"] is None:
                arrow = "-"
            elif comp["better"]:
                arrow = "daha iyi (" + direction + ")"
            else:
                arrow = "daha kötü (" + direction + ")"
            lines.append(
                f"| {label} | {comp['suite_off_median']:.3f} | {comp['chunk_on_median']:.3f} | "
                f"{comp['percent_change']:+.2f}% | {arrow} |"
            )
        lines.append("")
    if result.get("warnings"):
        lines.extend(["## Uyarılar", ""])
        lines.extend(f"- {w}" for w in result["warnings"])
        lines.append("")
    return "\n".join(lines)


def self_test() -> int:
    failures: list[str] = []
    with tempfile.TemporaryDirectory(prefix="stage24-analyze-selftest-") as tmp:
        root = Path(tmp)

        if analyze([])["status"] != "NOT TESTED":
            failures.append("empty rows != NOT TESTED")
        empty_csv = root / "empty.csv"
        empty_csv.write_text(",".join(["run_id", "condition"]) + "\n", encoding="utf-8")
        if analyze(list(csv.DictReader(empty_csv.open(encoding="utf-8"))))["status"] != "NOT TESTED":
            failures.append("header-only CSV != NOT TESTED")

        def rows_for(scenario: str, repeats: int, recording: str = "off",
                     fingerprint: str = "fp1") -> list[dict]:
            out = []
            for condition in CONDITIONS:
                for i in range(1, repeats + 1):
                    row = {
                        "run_id": f"{condition}-{scenario}-{i}", "condition": condition,
                        "scenario": scenario, "recording": recording, "repeat": str(i),
                        "device_id": "SM-A235F", "android_version": "14", "launcher": "L",
                        "launcher_version": "1", "jre": "21", "renderer": "R",
                        "world_seed": "24012026", "settings_fingerprint": fingerprint,
                        "avg_fps": "60" if condition == "suite-off" else "61",
                        "low_1pct_fps": "45" if condition == "suite-off" else "46",
                        "frame_avg_ms": "16.6", "p95_ms": "24", "p99_ms": "45", "max_ms": "70",
                        "hitch_gt50": "2", "chunk_rebuild_count": "120",
                        "chunk_rebuild_avg_ms": "1.5", "chunk_rebuild_p95_ms": "3.2",
                        "chunk_rebuild_p99_ms": "6.4", "chunk_rebuild_max_ms": "9.8",
                        "chunk_loads": "40", "gc_per_min": "3", "gc_time_ms_delta": "21",
                        "gc_pause_avg_ms": "3.5", "heap_used_kb": "512000", "rss_kb": "1800000",
                        "status": "VALID",
                    }
                    out.append(row)
            return out

        complete = []
        for scenario in SCENARIOS:
            complete.extend(rows_for(scenario, 3))
        res = analyze(complete)
        if res["status"] != "PASS" or any(res["scenarios"][s]["status"] != "PASS" for s in SCENARIOS):
            failures.append(f"3x all scenarios did not PASS: {res['status']}")

        too_few = []
        for scenario in SCENARIOS:
            too_few.extend(rows_for(scenario, 2))
        res = analyze(too_few)
        if res["status"] != "INCONCLUSIVE" or res["scenarios"]["camera_rotation"]["status"] != "INCONCLUSIVE":
            failures.append("2 runs per condition was not INCONCLUSIVE")

        mixed_fp = complete[:-1] + [dict(complete[-1], settings_fingerprint="fp2")]
        res = analyze(mixed_fp)
        if res["scenarios"]["exploration"]["status"] != "INCONCLUSIVE":
            failures.append("fingerprint mismatch was not INCONCLUSIVE")

        mixed_rec = complete[:-1] + [dict(complete[-1], recording="on")]
        res = analyze(mixed_rec)
        if res["scenarios"]["exploration"]["status"] != "INCONCLUSIVE":
            failures.append("mixed recording was not INCONCLUSIVE")

        invalid_only = [dict(r, status="INVALID") for r in complete]
        res = analyze(invalid_only)
        if res["status"] != "INCONCLUSIVE" or not res["warnings"]:
            failures.append("INVALID rows were not ignored")

        md = render_markdown(analyze(complete), "synthetic.csv")
        if "camera_rotation" not in md or "suite-off medyan" not in md:
            failures.append("Markdown render missing content")

    if failures:
        print("analyze_performance self-test: FAIL")
        for failure in failures:
            print(" - " + failure)
        return 1
    print("analyze_performance self-test: PASS (7 cases)")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--csv", help="results CSV to analyze")
    parser.add_argument("--md-out", help="write readable Markdown report to this path")
    parser.add_argument("--json-out", help="write JSON result to this path")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        return self_test()
    if not args.csv:
        parser.error("--csv is required")
    path = Path(args.csv)
    if not path.is_file():
        result = {"status": "NOT TESTED", "error": f"file not found: {path}", "rows": 0, "scenarios": {}, "warnings": []}
    else:
        with path.open(newline="", encoding="utf-8") as fh:
            rows = [row for row in csv.DictReader(fh) if any((v or "").strip() for v in row.values())]
        result = analyze(rows)
        result["file"] = str(path)
    if args.json_out:
        Path(args.json_out).parent.mkdir(parents=True, exist_ok=True)
        Path(args.json_out).write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    if args.md_out:
        Path(args.md_out).parent.mkdir(parents=True, exist_ok=True)
        Path(args.md_out).write_text(render_markdown(result, str(path)) + "\n", encoding="utf-8")
    print(json.dumps(result, indent=2, ensure_ascii=False))
    return 0 if result["status"] in ("PASS", "NOT TESTED") else 2


if __name__ == "__main__":
    sys.exit(main())
