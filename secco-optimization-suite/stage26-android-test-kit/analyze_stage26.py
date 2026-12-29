#!/usr/bin/env python3
"""Stage 26 - automatic Suite OFF vs Chunk ON comparison and statistics.

Reads one raw CSV produced by export_stage26.py (both recording states allowed),
groups by scenario + recording and compares suite-off vs chunk-on.

For every metric it computes: n, mean, median, sample stdev, 95% CI of the mean,
difference of means, 95% CI of the difference (Welch), Cohen's d and a two-sided
exact permutation p-value (deterministic seeds for large groups).

Status rules (strict, no invented data):
- NOT TESTED: no rows for the scenario/recording group.
- INCONCLUSIVE: INVALID rows exist in the group, <3 VALID rows per condition,
  fingerprints differ, or the exact test cannot reach p<0.05 with the sample size,
  or p>=0.05 (no statistically significant difference at alpha=0.05).
- PASS: data valid and at least one directional metric has a significant change
  in the better direction, with no directional metric significantly worse.
- FAIL: at least one directional metric is significantly worse (p<0.05).

PASS is a statistical result for the collected runs, not an automatic claim about
other devices or sessions. Empty/missing data stays NOT TESTED. INVALID rows are
reported and make the affected group INCONCLUSIVE.
"""

from __future__ import annotations

import argparse
import csv
import itertools
import json
import math
import random
import statistics
import sys
import tempfile
from pathlib import Path

from export_stage26 import FIELDS  # reuse the exact raw schema

SCENARIOS = ("stationary", "fast_camera", "new_chunk_loading", "chunk_rebuild", "long_exploration")
RECORDINGS = ("off", "on")
CONDITIONS = ("suite-off", "chunk-on")
VALID_STATUS = ("VALID",)
ALPHA = 0.05
MIN_VALID_PER_CONDITION = 3
FINGERPRINT_FIELDS = (
    "device_id", "android_version", "sdk_version", "soc", "gpu", "ram_total_kb",
    "launcher", "launcher_version", "jre", "renderer", "world_seed",
    "world_backup_sha256", "settings_fingerprint",
)
METRICS = [
    ("avg_fps", "higher", "Ortalama FPS"),
    ("low_1pct_fps", "higher", "1% low FPS"),
    ("frame_avg_ms", "lower", "Ortalama frametime (ms)"),
    ("frame_p50_ms", "lower", "Frametime P50 (ms)"),
    ("p95_ms", "lower", "Frametime P95 (ms)"),
    ("p99_ms", "lower", "Frametime P99 (ms)"),
    ("max_ms", "lower", "Maks frametime (ms)"),
    ("hitch_gt50", "lower", ">50 ms takılma sayısı"),
    ("hitch_gt100", "lower", ">100 ms takılma sayısı"),
    ("chunk_rebuild_count", None, "Chunk rebuild sayısı (bilgi)"),
    ("chunk_rebuild_avg_ms", "lower", "Chunk rebuild ort. (ms)"),
    ("chunk_rebuild_p50_ms", "lower", "Chunk rebuild P50 (ms)"),
    ("chunk_rebuild_p95_ms", "lower", "Chunk rebuild P95 (ms)"),
    ("chunk_rebuild_p99_ms", "lower", "Chunk rebuild P99 (ms)"),
    ("chunk_rebuild_max_ms", "lower", "Chunk rebuild maks (ms)"),
    ("chunk_loads", None, "Chunk load sayısı (bilgi)"),
    ("gc_count_delta", "lower", "GC sayısı (oturum)"),
    ("gc_time_ms_delta", "lower", "GC toplam süresi (ms)"),
    ("gc_pause_avg_ms", "lower", "GC ortalama pause (ms)"),
    ("gc_per_min", "lower", "GC/dk"),
    ("art_gc_pause_avg_ms", "lower", "ART GC ort. pause (ms)"),
    ("art_gc_pause_max_ms", "lower", "ART GC maks pause (ms)"),
    ("heap_used_kb", "lower", "Heap kullanılan (KB)"),
    ("heap_max_kb", None, "Heap maks (KB)"),
    ("rss_kb", "lower", "RSS (KB)"),
    ("hwm_kb", "lower", "HWM (KB)"),
    ("battery_temp_c", "lower", "Pil sıcaklığı (°C)"),
]
COMPARISON_FIELDS = [
    "scenario", "recording", "metric", "direction",
    "n_suite_off", "n_chunk_on",
    "suite_off_mean", "suite_off_median", "suite_off_stdev", "suite_off_ci95_low", "suite_off_ci95_high",
    "chunk_on_mean", "chunk_on_median", "chunk_on_stdev", "chunk_on_ci95_low", "chunk_on_ci95_high",
    "diff_abs", "diff_pct", "diff_ci95_low", "diff_ci95_high", "permutation_p", "cohens_d",
    "status", "note",
]
# Two-sided 95% t critical values for df=1..30.
T_CRIT = [
    12.706, 4.303, 3.182, 2.776, 2.571, 2.447, 2.365, 2.306, 2.262, 2.228,
    2.201, 2.179, 2.160, 2.145, 2.131, 2.120, 2.110, 2.101, 2.093, 2.086,
    2.080, 2.074, 2.069, 2.064, 2.060, 2.056, 2.052, 2.048, 2.045, 2.042,
]


def to_float(value) -> float | None:
    if value is None:
        return None
    text = str(value).strip().replace(",", ".")
    if text == "" or text.upper() in ("NA", "N/A", "NONE", "UNSET", "UNKNOWN"):
        return None
    try:
        return float(text)
    except ValueError:
        return None


def fmt(value: float | None, digits: int = 4) -> str:
    if value is None or math.isnan(value) or math.isinf(value):
        return ""
    return f"{value:.{digits}f}"


def t_critical(df: float) -> float:
    d = max(1, int(math.floor(df)))
    if d <= len(T_CRIT):
        return T_CRIT[d - 1]
    return 1.96


def compute_stats(values: list[float]) -> dict:
    n = len(values)
    mean = statistics.fmean(values)
    median = statistics.median(values)
    stdev = statistics.stdev(values) if n >= 2 else 0.0
    if n >= 2:
        half = t_critical(n - 1) * stdev / math.sqrt(n)
    else:
        half = 0.0
    return {
        "n": n, "mean": mean, "median": median, "stdev": stdev,
        "ci95_low": mean - half, "ci95_high": mean + half,
    }


def welch_ci(a: list[float], b: list[float]) -> tuple[float | None, float | None]:
    n1, n2 = len(a), len(b)
    if n1 < 2 or n2 < 2:
        return None, None
    m1, m2 = statistics.fmean(a), statistics.fmean(b)
    v1, v2 = statistics.variance(a), statistics.variance(b)
    se = math.sqrt(v1 / n1 + v2 / n2)
    if se == 0.0:
        return m1 - m2, m1 - m2
    df = (v1 / n1 + v2 / n2) ** 2 / (
        (v1 / n1) ** 2 / (n1 - 1) + (v2 / n2) ** 2 / (n2 - 1)
    )
    half = t_critical(df) * se
    return (m2 - m1) - half, (m2 - m1) + half


def pooled_cohens_d(a: list[float], b: list[float]) -> float | None:
    n1, n2 = len(a), len(b)
    if n1 < 2 or n2 < 2:
        return None
    v1, v2 = statistics.variance(a), statistics.variance(b)
    pooled_var = ((n1 - 1) * v1 + (n2 - 1) * v2) / (n1 + n2 - 2)
    if pooled_var <= 0.0:
        return None
    return (statistics.fmean(b) - statistics.fmean(a)) / math.sqrt(pooled_var)


def permutation_p(a: list[float], b: list[float]) -> tuple[float, float]:
    """Two-sided exact permutation test on difference of means (b - a).

    Returns (p_value, minimum_achievable_two_sided_p). If the total number of
    combinations is above 50000, uses 20000 deterministic Monte Carlo shuffles.
    """
    n1, n2 = len(a), len(b)
    if n1 == 0 or n2 == 0:
        return 1.0, 1.0
    observed = abs(statistics.fmean(b) - statistics.fmean(a))
    combined = a + b
    total = math.comb(n1 + n2, n1)
    min_p = min(1.0, 2.0 / total)
    tolerance = 1e-12
    hits = 0
    if total <= 50000:
        rest_sum = sum(combined)
        for idx in itertools.combinations(range(n1 + n2), n1):
            s1 = sum(combined[i] for i in idx)
            s2 = rest_sum - s1
            diff = abs(s2 / n2 - s1 / n1)
            if diff >= observed - tolerance:
                hits += 1
        return hits / total, min_p
    rng = random.Random(2600)
    indices = list(range(n1 + n2))
    for _ in range(20000):
        rng.shuffle(indices)
        s1 = sum(combined[i] for i in indices[:n1])
        s2 = sum(combined[i] for i in indices[n1:])
        if abs(s2 / n2 - s1 / n1) >= observed - tolerance:
            hits += 1
    return hits / 20000, min_p


def parse_rows(rows: list[dict]) -> list[dict]:
    return [row for row in rows if any(str(v or "").strip() for v in row.values())]


def analyze_group(all_rows: list[dict], scenario: str, recording: str) -> dict:
    rows = [
        r for r in all_rows
        if (r.get("scenario") or "").strip() == scenario
        and (r.get("recording") or "").strip().lower() == recording
    ]
    warnings: list[str] = []
    if not rows:
        metrics_out = []
        for metric, direction, label in METRICS:
            metrics_out.append({
                "metric": metric, "label": label, "direction": direction,
                "status": "NOT TESTED", "note": "veri yok", "stats": {},
            })
        return {
            "scenario": scenario, "recording": recording, "status": "NOT TESTED",
            "reasons": ["veri yok"], "valid_rows": 0, "invalid_rows": 0,
            "runs_per_condition": {c: 0 for c in CONDITIONS},
            "metrics": metrics_out, "warnings": warnings,
        }

    invalid_rows = [r for r in rows if (r.get("status") or "").strip().upper() != "VALID"]
    valid_rows = [r for r in rows if (r.get("status") or "").strip().upper() in VALID_STATUS]
    if invalid_rows:
        ids = ", ".join(str(r.get("run_id") or "?") for r in invalid_rows[:5])
        warnings.append(f"{len(invalid_rows)} INVALID satır dışlandı: {ids}")

    by_condition = {c: [r for r in valid_rows if (r.get("condition") or "").strip().lower() == c]
                    for c in CONDITIONS}
    group_reasons: list[str] = []
    if invalid_rows:
        group_reasons.append(f"{len(invalid_rows)} INVALID satır var")
    for c in CONDITIONS:
        if len(by_condition[c]) < MIN_VALID_PER_CONDITION:
            group_reasons.append(f"{c}: {len(by_condition[c])} geçerli koşu (<{MIN_VALID_PER_CONDITION})")

    fingerprints = {
        tuple(str(r.get(f) or "").strip() for f in FINGERPRINT_FIELDS)
        for r in valid_rows
    }
    if len(fingerprints) > 1:
        group_reasons.append("geçerli koşularda cihaz/ayar/dünya fingerprint farklı")
    if any((r.get("telemetry_complete") or "").strip().upper() == "NO" for r in valid_rows):
        warnings.append("bazı koşullarda telemetri eksik (telemetry_complete=NO)")

    metrics_out = []
    directional_statuses: list[str] = []

    for metric, direction, label in METRICS:
        off_vals: list[float] = []
        on_vals: list[float] = []
        for r in by_condition["suite-off"]:
            v = to_float(r.get(metric))
            if v is not None:
                off_vals.append(v)
        for r in by_condition["chunk-on"]:
            v = to_float(r.get(metric))
            if v is not None:
                on_vals.append(v)

        entry = {
            "metric": metric, "label": label, "direction": direction,
            "stats": {}, "status": "INCONCLUSIVE", "note": "",
        }
        if not off_vals and not on_vals:
            entry["status"] = "INCONCLUSIVE" if rows else "NOT TESTED"
            entry["note"] = "metrik değeri yok"
            metrics_out.append(entry)
            if direction is not None:
                directional_statuses.append(entry["status"])
            continue

        stats_off = compute_stats(off_vals) if off_vals else None
        stats_on = compute_stats(on_vals) if on_vals else None
        entry["stats"] = {"suite-off": stats_off, "chunk-on": stats_on}
        if stats_off is None or stats_on is None:
            entry["status"] = "INCONCLUSIVE"
            entry["note"] = "bir koşulda geçerli metrik değeri yok"
            metrics_out.append(entry)
            if direction is not None:
                directional_statuses.append(entry["status"])
            continue

        diff = stats_on["mean"] - stats_off["mean"]
        base = stats_off["mean"]
        diff_pct = (diff / base * 100.0) if base != 0.0 else None
        ci_low, ci_high = welch_ci(off_vals, on_vals)
        p_value, min_p = permutation_p(off_vals, on_vals)
        d = pooled_cohens_d(off_vals, on_vals)
        entry.update({
            "diff_abs": diff, "diff_pct": diff_pct,
            "diff_ci95_low": ci_low, "diff_ci95_high": ci_high,
            "permutation_p": p_value, "min_achievable_p": min_p,
            "cohens_d": d,
        })

        if group_reasons:
            entry["status"] = "INCONCLUSIVE"
            entry["note"] = "; ".join(group_reasons)
        elif len(off_vals) < MIN_VALID_PER_CONDITION or len(on_vals) < MIN_VALID_PER_CONDITION:
            entry["status"] = "INCONCLUSIVE"
            entry["note"] = "örneklem yetersiz"
        elif min_p >= ALPHA:
            entry["status"] = "INCONCLUSIVE"
            entry["note"] = (
                f"örneklem yetersiz: n={len(off_vals)}/{len(on_vals)}, "
                f"bu boyutla en küçük iki yönlü p={min_p:.4f} >= {ALPHA} (p<{ALPHA} mümkün değil)"
            )
        elif p_value >= ALPHA:
            entry["status"] = "INCONCLUSIVE"
            entry["note"] = f"istatistiksel olarak anlamlı fark yok (p={p_value:.4f} >= {ALPHA})"
        else:
            if direction is None:
                entry["status"] = "PASS"
                entry["note"] = f"anlamlı değişim (p={p_value:.4f}); yön tanımsız, bilgi metriği"
            else:
                better = diff > 0 if direction == "higher" else diff < 0
                entry["status"] = "PASS" if better else "FAIL"
                entry["note"] = (
                    f"istatistiksel olarak anlamlı {'iyileşme' if better else 'kötüleşme'} "
                    f"(p={p_value:.4f}, alpha={ALPHA})"
                )
        metrics_out.append(entry)
        if direction is not None:
            directional_statuses.append(entry["status"])

    if group_reasons:
        status = "INCONCLUSIVE"
    elif "FAIL" in directional_statuses:
        status = "FAIL"
    elif "PASS" in directional_statuses:
        status = "PASS"
    else:
        status = "INCONCLUSIVE"

    reasons = group_reasons[:]
    if status == "INCONCLUSIVE" and not reasons:
        reasons.append(f"yönlü metriklerde p<{ALPHA} düzeyinde anlamlı iyileşme yok")
    return {
        "scenario": scenario, "recording": recording, "status": status,
        "reasons": reasons, "valid_rows": len(valid_rows), "invalid_rows": len(invalid_rows),
        "runs_per_condition": {c: len(by_condition[c]) for c in CONDITIONS},
        "metrics": metrics_out, "warnings": warnings,
    }


def analyze(rows: list[dict]) -> dict:
    parsed = parse_rows(rows)
    groups: dict[str, dict[str, dict]] = {}
    all_warnings: list[str] = []
    statuses: list[str] = []
    for scenario in SCENARIOS:
        groups[scenario] = {}
        for recording in RECORDINGS:
            result = analyze_group(parsed, scenario, recording)
            groups[scenario][recording] = result
            statuses.append(result["status"])
            all_warnings.extend(result["warnings"])

    if not parsed:
        overall = "NOT TESTED"
    elif "FAIL" in statuses:
        overall = "FAIL"
    elif all(s == "PASS" for s in statuses):
        overall = "PASS"
    else:
        overall = "INCONCLUSIVE"
    return {
        "overall_status": overall, "rows": len(parsed),
        "alpha": ALPHA, "min_valid_per_condition": MIN_VALID_PER_CONDITION,
        "scenarios": groups, "warnings": all_warnings,
    }


def comparison_rows(result: dict) -> list[dict]:
    out: list[dict] = []
    for scenario in SCENARIOS:
        for recording in RECORDINGS:
            group = result["scenarios"][scenario][recording]
            for m in group["metrics"]:
                st = m.get("stats") or {}
                off = st.get("suite-off") or {}
                on = st.get("chunk-on") or {}
                out.append({
                    "scenario": scenario, "recording": recording,
                    "metric": m["metric"], "direction": m["direction"] or "info",
                    "n_suite_off": off.get("n", ""), "n_chunk_on": on.get("n", ""),
                    "suite_off_mean": fmt(off.get("mean")),
                    "suite_off_median": fmt(off.get("median")),
                    "suite_off_stdev": fmt(off.get("stdev")),
                    "suite_off_ci95_low": fmt(off.get("ci95_low")),
                    "suite_off_ci95_high": fmt(off.get("ci95_high")),
                    "chunk_on_mean": fmt(on.get("mean")),
                    "chunk_on_median": fmt(on.get("median")),
                    "chunk_on_stdev": fmt(on.get("stdev")),
                    "chunk_on_ci95_low": fmt(on.get("ci95_low")),
                    "chunk_on_ci95_high": fmt(on.get("ci95_high")),
                    "diff_abs": fmt(m.get("diff_abs")),
                    "diff_pct": fmt(m.get("diff_pct"), 2),
                    "diff_ci95_low": fmt(m.get("diff_ci95_low")),
                    "diff_ci95_high": fmt(m.get("diff_ci95_high")),
                    "permutation_p": fmt(m.get("permutation_p"), 6),
                    "cohens_d": fmt(m.get("cohens_d"), 3),
                    "status": m["status"], "note": m.get("note", ""),
                })
    return out


def write_comparison_csv(path: Path, result: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", newline="", encoding="utf-8") as fh:
        writer = csv.DictWriter(fh, fieldnames=COMPARISON_FIELDS)
        writer.writeheader()
        writer.writerows(comparison_rows(result))


KEY_METRICS = [
    "avg_fps", "low_1pct_fps", "p95_ms", "p99_ms", "max_ms", "hitch_gt50",
    "chunk_rebuild_avg_ms", "chunk_rebuild_p95_ms", "gc_per_min", "heap_used_kb",
]


def render_markdown(result: dict, csv_file: str) -> str:
    lines = [
        "# AŞAMA 26 — Otomatik OFF/ON Karşılaştırma Raporu",
        "",
        f"- Ham CSV: `{csv_file}`",
        f"- Genel durum: **{result['overall_status']}**",
        f"- Veri satırı: {result['rows']}",
        f"- Anlamlılık eşiği: alpha = {ALPHA}; her koşulda en az {MIN_VALID_PER_CONDITION} geçerli koşu.",
        "",
        "Not: **PASS** yalnız bu koşullarda en az bir yönlü metrikte istatistiksel olarak anlamlı",
        "iyileşme ve anlamlı kötüleşme olmamasıdır. **FAIL** anlamlı kötüleşme vardır.",
        "**INCONCLUSIVE** örneklem yetersiz, fark anlamsız veya veride geçersiz satır vardır.",
        "**NOT TESTED** hiç veri yoktur. Bu rapor cihazda test yapıldığını göstermez.",
        "",
        "Önemli: 3'e 3 koşuda iki yönlü exact permütasyon testinde en küçük p = 0.10'dur;",
        "p < 0.05 için her koşulda en az 4 geçerli koşu gerekir (öneri: 5+).",
        "",
        "## Senaryo özeti",
        "",
        "| Senaryo | Kayıt | suite-off | chunk-on | Durum | Gerekçe / not |",
        "|---|---|---:|---:|---|---|",
    ]
    for scenario in SCENARIOS:
        for recording in RECORDINGS:
            g = result["scenarios"][scenario][recording]
            reason = "; ".join(g["reasons"]) if g["reasons"] else "-"
            lines.append(
                f"| {scenario} | {recording} | {g['runs_per_condition']['suite-off']} | "
                f"{g['runs_per_condition']['chunk-on']} | **{g['status']}** | {reason} |"
            )
    lines.extend(["", "## Ana metrikler", ""])
    for scenario in SCENARIOS:
        for recording in RECORDINGS:
            g = result["scenarios"][scenario][recording]
            lines.append(f"### {scenario} — kayıt {recording} — **{g['status']}**")
            if g["status"] == "NOT TESTED":
                lines.extend(["", "**NOT TESTED** — bu senaryo/kayıt için veri yok.", ""])
                continue
            if g["runs_per_condition"]["suite-off"] == 0 and g["runs_per_condition"]["chunk-on"] == 0:
                lines.extend(["", "**INCONCLUSIVE** — geçerli koşu yok: " + "; ".join(g["reasons"]), ""])
                continue
            by_metric = {m["metric"]: m for m in g["metrics"]}
            lines.extend([
                "",
                "| Metrik | suite-off ort. ±95% CI (medyan, ss) | chunk-on ort. ±95% CI (medyan, ss) | Fark | p | Durum |",
                "|---|---|---|---:|---:|---|",
            ])
            for metric in KEY_METRICS:
                m = by_metric.get(metric)
                if not m:
                    continue
                st = m.get("stats") or {}
                off = st.get("suite-off")
                on = st.get("chunk-on")
                if off and on:
                    off_txt = (f"{off['mean']:.2f} [{off['ci95_low']:.2f}, {off['ci95_high']:.2f}] "
                               f"({off['median']:.2f}, {off['stdev']:.2f})")
                    on_txt = (f"{on['mean']:.2f} [{on['ci95_low']:.2f}, {on['ci95_high']:.2f}] "
                              f"({on['median']:.2f}, {on['stdev']:.2f})")
                    diff_txt = f"{m.get('diff_pct', 0):+.2f}%" if m.get("diff_pct") is not None else "-"
                    p_txt = f"{m['permutation_p']:.4f}" if m.get("permutation_p") is not None else "-"
                else:
                    off_txt = on_txt = diff_txt = p_txt = "-"
                lines.append(
                    f"| {m['label']} | {off_txt} | {on_txt} | {diff_txt} | {p_txt} | **{m['status']}** |"
                )
            if g["warnings"]:
                lines.extend(["", "Uyarılar:"])
                lines.extend(f"- {w}" for w in g["warnings"])
            lines.append("")
    if result["warnings"]:
        lines.extend(["## Tüm uyarılar", ""])
        lines.extend(f"- {w}" for w in result["warnings"])
        lines.append("")
    return "\n".join(lines) + "\n"


def make_row(scenario: str, recording: str, condition: str, repeat: int, *, fps: float,
             p95: float, p99: float = 45.0, max_ms: float = 70.0, status: str = "VALID",
             renderer: str = "R", telemetry: str = "YES") -> dict:
    frame_ms = (1000.0 / fps) if fps > 0 else 0.0
    row = {f: "" for f in FIELDS}
    row.update({
        "run_id": f"{condition}-{scenario}-rec-{recording}-r{repeat}",
        "condition": condition, "scenario": scenario, "recording": recording,
        "repeat": str(repeat), "duration_s": "120.000",
        "device_id": "SM-A235F", "android_version": "14", "sdk_version": "34",
        "soc": "Snapdragon 680", "gpu": "Adreno (TM) 610", "ram_total_kb": "3721000",
        "launcher": "L", "launcher_version": "1", "jre": "21", "renderer": renderer,
        "world_seed": "24012026",
        "world_backup_sha256": "e2c0cee31d88fdc8d1cb279644f85d03bf342dada853af64e0c03ab48969f644",
        "settings_fingerprint": "fp1",
        "avg_fps": f"{fps:.3f}", "low_1pct_fps": f"{fps * 0.75:.3f}",
        "frame_avg_ms": f"{frame_ms:.3f}", "frame_p50_ms": f"{frame_ms:.3f}",
        "p95_ms": f"{p95:.3f}", "p99_ms": f"{p99:.3f}", "max_ms": f"{max_ms:.3f}",
        "hitch_gt50": "2", "hitch_gt100": "0",
        "chunk_rebuild_count": "120", "chunk_rebuild_avg_ms": "1.500",
        "chunk_rebuild_p50_ms": "1.100", "chunk_rebuild_p95_ms": "3.200",
        "chunk_rebuild_p99_ms": "6.400", "chunk_rebuild_max_ms": "9.800",
        "chunk_loads": "40", "gc_count_delta": "6", "gc_time_ms_delta": "21.000",
        "gc_pause_avg_ms": "3.500", "gc_per_min": "3.000",
        "heap_used_kb": "512000", "heap_max_kb": "1572864", "rss_kb": "1800000", "hwm_kb": "1900000",
        "battery_pct": "85", "battery_temp_c": "38.0", "thermal_status": "MODERATE(2)",
        "art_gc_pause_count": "2", "art_gc_pause_avg_ms": "2.000", "art_gc_pause_max_ms": "2.750",
        "crash_or_termination": "NONE", "crash_evidence": "none",
        "telemetry_complete": telemetry, "module_chunk_state": "ENABLED" if condition == "chunk-on" else "DISABLED_CONFIG",
        "mods": "{}", "report_file": "report.json", "log_file": "latest.log",
        "notes": "", "status": status,
    })
    return row


def add_improved_group(rows: list[dict], scenario: str, recording: str) -> None:
    for condition in CONDITIONS:
        for i in range(4):
            if condition == "suite-off":
                fps = [50, 51, 49, 50][i]
                p95 = [30, 31, 29, 30][i]
            else:
                fps = [60, 61, 59, 60][i]
                p95 = [20, 21, 19, 20][i]
            rows.append(make_row(scenario, recording, condition, i + 1, fps=fps, p95=p95))


def self_test() -> int:
    failures: list[str] = []

    def run(rows: list[dict]) -> dict:
        return analyze(rows)

    # 1) Empty data -> NOT TESTED.
    empty = run([])
    if empty["overall_status"] != "NOT TESTED":
        failures.append("empty rows != NOT TESTED")
    if any(empty["scenarios"][s][r]["status"] != "NOT TESTED"
           for s in SCENARIOS for r in RECORDINGS):
        failures.append("empty scenario/recording group != NOT TESTED")

    # 2) 3 vs 3 strong separation -> INCONCLUSIVE because p cannot be <0.05.
    rows3: list[dict] = []
    for condition in CONDITIONS:
        for i in range(3):
            fps = (50 + i) if condition == "suite-off" else (60 + i)
            p95 = (30 + i) if condition == "suite-off" else (20 + i)
            rows3.append(make_row("stationary", "off", condition, i + 1, fps=fps, p95=p95))
    r3 = analyze(rows3)
    if r3["scenarios"]["stationary"]["off"]["status"] != "INCONCLUSIVE":
        failures.append("3 vs 3 strong separation was not INCONCLUSIVE")
    if not any("p<0.05" in m["note"] or "p=0.1000" in m["note"]
               for m in r3["scenarios"]["stationary"]["off"]["metrics"]):
        failures.append("3 vs 3 insufficient sample reason missing")

    # 3) 4 vs 4 significant improvement -> PASS with stats.
    good: list[dict] = []
    add_improved_group(good, "stationary", "off")
    r = analyze(good)
    g = r["scenarios"]["stationary"]["off"]
    if g["status"] != "PASS" or r["overall_status"] != "INCONCLUSIVE":
        failures.append(f"4 vs 4 improvement did not PASS group (group={g['status']}, overall={r['overall_status']})")
    comp = {row["metric"]: row for row in comparison_rows(r) if row["scenario"] == "stationary" and row["recording"] == "off"}
    fps_row = comp["avg_fps"]
    if fps_row["status"] != "PASS" or float(fps_row["permutation_p"]) >= 0.05:
        failures.append("avg_fps comparison not significant PASS")
    if not (float(fps_row["suite_off_mean"]) == 50.0 and float(fps_row["suite_off_stdev"]) > 0
            and float(fps_row["diff_pct"]) == 20.0):
        failures.append("avg_fps mean/stdev/diff_pct wrong")

    # 4) 4 vs 4 significant regression -> FAIL.
    bad: list[dict] = []
    for condition in CONDITIONS:
        for i in range(4):
            fps = [50, 51, 49, 50][i] if condition == "suite-off" else [40, 41, 39, 40][i]
            p95 = [30, 31, 29, 30][i] if condition == "suite-off" else [40, 41, 39, 40][i]
            bad.append(make_row("new_chunk_loading", "off", condition, i + 1, fps=fps, p95=p95))
    rbad = analyze(bad)
    if rbad["scenarios"]["new_chunk_loading"]["off"]["status"] != "FAIL":
        failures.append("significant regression was not FAIL")

    # 5) Mixed fingerprint -> INCONCLUSIVE.
    mixedfp = []
    add_improved_group(mixedfp, "fast_camera", "off")
    mixedfp[-1]["renderer"] = "OTHER"
    rmix = analyze(mixedfp)
    if rmix["scenarios"]["fast_camera"]["off"]["status"] != "INCONCLUSIVE":
        failures.append("mixed fingerprint was not INCONCLUSIVE")

    # 6) INVALID row in group -> INCONCLUSIVE and warning.
    mixedinv = []
    add_improved_group(mixedinv, "chunk_rebuild", "off")
    mixedinv.append(make_row("chunk_rebuild", "off", "suite-off", 99, fps=0, p95=0,
                             status="INVALID", telemetry="NO"))
    rinv = analyze(mixedinv)
    if rinv["scenarios"]["chunk_rebuild"]["off"]["status"] != "INCONCLUSIVE" or not rinv["warnings"]:
        failures.append("INVALID row was not flagged INCONCLUSIVE")

    # 7) Recording states are separated: off PASS, on NOT TESTED.
    roff = analyze(good)
    if roff["scenarios"]["stationary"]["on"]["status"] != "NOT TESTED":
        failures.append("recording on without rows was not NOT TESTED")

    # 8) Missing telemetry warning but valid statistics still computed.
    notel = []
    add_improved_group(notel, "long_exploration", "off")
    notel[0]["telemetry_complete"] = "NO"
    rnt = analyze(notel)
    gnt = rnt["scenarios"]["long_exploration"]["off"]
    if gnt["status"] != "PASS" or not gnt["warnings"]:
        failures.append("telemetry warning did not preserve PASS / report warning")

    # 9) Stats sanity: mean, median, sample stdev, 95% CI.
    st = compute_stats([1.0, 2.0, 3.0, 4.0])
    if not (abs(st["mean"] - 2.5) < 1e-9 and abs(st["median"] - 2.5) < 1e-9
            and abs(st["stdev"] - statistics.stdev([1.0, 2.0, 3.0, 4.0])) < 1e-9
            and st["ci95_low"] < st["mean"] < st["ci95_high"]):
        failures.append("compute_stats mean/median/stdev/CI wrong")

    # 10) Comparison CSV header/rows and Markdown render.
    with tempfile.TemporaryDirectory(prefix="stage26-analyze-selftest-") as tmp:
        root = Path(tmp)
        csv_path = root / "comp.csv"
        write_comparison_csv(csv_path, roff)
        with csv_path.open(newline="", encoding="utf-8") as fh:
            comp_rows = list(csv.DictReader(fh))
        if len(comp_rows) != len(SCENARIOS) * len(RECORDINGS) * len(METRICS):
            failures.append("comparison CSV row count mismatch")
        md = render_markdown(roff, "raw.csv")
        if "Otomatik OFF/ON" not in md or "NOT TESTED" not in md:
            failures.append("Markdown render missing content")

    if failures:
        print("analyze_stage26 self-test: FAIL")
        for failure in failures:
            print(" - " + failure)
        return 1
    print("analyze_stage26 self-test: PASS (10 cases)")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--csv", help="raw results CSV from export_stage26.py")
    parser.add_argument("--comparison-csv", help="write OFF/ON comparison CSV")
    parser.add_argument("--report", help="write Turkish Markdown analysis report")
    parser.add_argument("--json-out", help="write JSON analysis result")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        return self_test()
    if not args.csv:
        parser.error("--csv is required")
    path = Path(args.csv)
    if path.is_file():
        with path.open(newline="", encoding="utf-8") as fh:
            raw_rows = list(csv.DictReader(fh))
    else:
        raw_rows = []
        print(f"WARNING: raw CSV not found: {path}", file=sys.stderr)
    result = analyze(raw_rows)
    result["file"] = str(path)
    if args.json_out:
        Path(args.json_out).parent.mkdir(parents=True, exist_ok=True)
        Path(args.json_out).write_text(json.dumps(result, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    if args.comparison_csv:
        write_comparison_csv(Path(args.comparison_csv), result)
    md = render_markdown(result, str(path))
    if args.report:
        Path(args.report).parent.mkdir(parents=True, exist_ok=True)
        Path(args.report).write_text(md, encoding="utf-8")
    else:
        print(md)
    print(json.dumps({
        "overall_status": result["overall_status"],
        "rows": result["rows"],
        "scenario_statuses": {
            s: {r: result["scenarios"][s][r]["status"] for r in RECORDINGS}
            for s in SCENARIOS
        },
        "warnings": result["warnings"],
    }, indent=2, ensure_ascii=False))
    return 0 if result["overall_status"] in ("PASS", "NOT TESTED") else 2


if __name__ == "__main__":
    raise SystemExit(main())
