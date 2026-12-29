#!/usr/bin/env python3
"""Validate and report the Stage 24 Android 1.21.11 test profiles and test kit.

Only reads/writes inside stage24-android-performance-test. It never touches Secco
Renderer, Sedium, Sodium or the launcher files.

Usage:
    python3 report_profiles.py
"""

from __future__ import annotations

import gzip
import hashlib
import json
import os
import stat
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent
MC = "1.21.11"
FABRIC_LOADER = "0.20.1"
FABRIC_LOADER_MIN = "0.15.0"
KINDS = ("suite-off", "chunk-on")
FABRIC_API_FILE = "fabric-api-0.141.7+1.21.11.jar"
SUITE_FILE = "secco-suite-mc1.21.11-0.1.0.jar"
DATAPACK_FILE = "secco_stage24-mc1.21.11.zip"
WORLD_FILE = "Stage24Base.zip"
WORLD_SEED = 24012026


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as fh:
        for chunk in iter(lambda: fh.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def read_jar_metadata(path: Path) -> dict:
    with zipfile.ZipFile(path) as zf:
        return json.loads(zf.read("fabric.mod.json").decode("utf-8"))


def parse_properties(path: Path) -> dict[str, str]:
    result: dict[str, str] = {}
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        result[key.strip()] = value.strip()
    return result


def check_world_zip() -> tuple[dict, list[str]]:
    errors: list[str] = []
    world_zip = ROOT / "world" / WORLD_FILE
    info = {"file": f"world/{WORLD_FILE}", "sha256": None, "seed": None,
            "allow_commands": None, "datapack_inside": None, "status": "FAIL"}
    if not world_zip.is_file():
        errors.append(f"missing world/{WORLD_FILE}")
        return info, errors
    info["sha256"] = sha256_file(world_zip)
    try:
        with zipfile.ZipFile(world_zip) as zf:
            names = zf.namelist()
            if "Stage24Base/level.dat" not in names:
                errors.append("world zip has no Stage24Base/level.dat")
                return info, errors
            level = gzip.decompress(zf.read("Stage24Base/level.dat"))
            idx = level.find(b"allowCommands")
            if idx < 0 or idx + 14 > len(level):
                errors.append("level.dat has no allowCommands tag")
            else:
                info["allow_commands"] = level[idx + 13] == 1
                if not info["allow_commands"]:
                    errors.append("level.dat allowCommands is false")
            seed_idx = level.find(b"seed")
            if seed_idx >= 0 and seed_idx + 12 <= len(level):
                # Seed is the TAG_Long value right after the tag name.
                # Locate the value by walking the small header: name length + 4 bytes.
                info["seed"] = int.from_bytes(level[seed_idx + 4:seed_idx + 12], "big", signed=True)
            if info["seed"] != WORLD_SEED:
                errors.append(f"world seed {info['seed']!r} != {WORLD_SEED}")
            inner = "Stage24Base/datapacks/" + DATAPACK_FILE
            if inner not in names:
                errors.append("base world does not contain the Stage 24 datapack")
            else:
                digest = hashlib.sha256(zf.read(inner)).hexdigest()
                info["datapack_inside"] = digest
                expected = sha256_file(ROOT / DATAPACK_FILE) if (ROOT / DATAPACK_FILE).is_file() else None
                if digest != expected:
                    errors.append("datapack inside base world differs from datapacks/" + DATAPACK_FILE)
    except Exception as exc:  # noqa: BLE001
        errors.append(f"cannot inspect world zip: {exc}")
    info["status"] = "PASS" if not errors else "FAIL"
    return info, errors


def validate_profile(kind: str, jar_hashes: dict[str, str], datapack_hash: str) -> tuple[dict, list[str]]:
    profile_dir = ROOT / "profiles" / f"mc{MC}" / kind
    errors: list[str] = []
    chunk_expected = kind == "chunk-on"
    expected_jars = {
        FABRIC_API_FILE: ("fabric-api", "0.141.7+1.21.11", jar_hashes.get(FABRIC_API_FILE)),
        SUITE_FILE: ("secco-suite", "0.1.0", jar_hashes.get(SUITE_FILE)),
    }
    if not profile_dir.is_dir():
        return {"kind": kind, "profile_dir": str(profile_dir.relative_to(ROOT))}, ["missing profile directory"]

    for current, dirs, files in os.walk(profile_dir, followlinks=False):
        for name in dirs + files:
            p = Path(current) / name
            if p.is_symlink():
                errors.append(f"symlink not allowed: {p.relative_to(ROOT)}")
            if p.is_file() and any(word in p.name.lower() for word in ("renderer", "sedium", "sodium")):
                errors.append(f"forbidden renderer/Sedium/Sodium file in profile: {p.relative_to(ROOT)}")

    mods_dir = profile_dir / "mods"
    if not mods_dir.is_dir():
        errors.append("missing mods directory")
        actual_jars = {}
    else:
        actual_jars = {p.name: p for p in mods_dir.iterdir() if p.suffix == ".jar"}
    for name in sorted(set(actual_jars) - set(expected_jars)):
        errors.append(f"unexpected mod jar: {name}")
    for name in sorted(set(expected_jars) - set(actual_jars)):
        errors.append(f"missing mod jar: {name}")

    actual_mods = []
    for name, path in sorted(actual_jars.items()):
        digest = sha256_file(path)
        entry = {"file": name, "sha256": digest}
        try:
            meta = read_jar_metadata(path)
            entry["id"] = meta.get("id")
            entry["version"] = meta.get("version")
            entry["depends"] = meta.get("depends", {})
        except Exception as exc:  # noqa: BLE001
            errors.append(f"cannot read fabric.mod.json from {name}: {exc}")
            actual_mods.append(entry)
            continue
        if name in expected_jars:
            exp_id, exp_ver, exp_sha = expected_jars[name]
            if entry.get("id") != exp_id:
                errors.append(f"{name}: mod id {entry.get('id')!r} != {exp_id!r}")
            if entry.get("version") != exp_ver:
                errors.append(f"{name}: mod version {entry.get('version')!r} != {exp_ver!r}")
            if exp_sha is None or digest != exp_sha:
                errors.append(f"{name}: sha256 mismatch against jars/{name}")
        actual_mods.append(entry)

    cfg = profile_dir / "config" / "secco-suite" / "config.properties"
    config_sha = None
    chunk_value = None
    props: dict[str, str] = {}
    if not cfg.is_file():
        errors.append("missing config/secco-suite/config.properties")
    else:
        props = parse_properties(cfg)
        config_sha = sha256_file(cfg)
        chunk_value = props.get("module.chunk.enabled")
        want = "true" if chunk_expected else "false"
        if chunk_value != want:
            errors.append(f"module.chunk.enabled={chunk_value!r}, expected {want!r}")
        for key, value in props.items():
            if not key.startswith("module.") or not key.endswith(".enabled"):
                continue
            if key in ("module.diagnostics.enabled", "module.benchmark.enabled", "module.chunk.enabled"):
                expected_value = "true" if key != "module.chunk.enabled" else want
                if value != expected_value:
                    errors.append(f"{key}={value!r}, expected {expected_value!r}")
            elif value != "false":
                errors.append(f"{key}={value!r}, expected 'false'")
        if "safe-mode.properties" in {p.name for p in cfg.parent.iterdir()}:
            errors.append("safe-mode.properties must not exist in a clean profile")

    datapack = profile_dir / "datapacks" / DATAPACK_FILE
    if not datapack.is_file():
        errors.append(f"missing datapack: datapacks/{DATAPACK_FILE}")
    elif sha256_file(datapack) != datapack_hash:
        errors.append("datapack sha256 mismatch against datapacks/" + DATAPACK_FILE)

    report = {
        "minecraft_version": MC,
        "fabric_loader": FABRIC_LOADER,
        "fabric_loader_min": FABRIC_LOADER_MIN,
        "kind": kind,
        "suite_expected": True,
        "chunk_enabled": chunk_expected if cfg.is_file() else None,
        "chunk_enabled_file_value": chunk_value,
        "profile_dir": str(profile_dir.relative_to(ROOT)),
        "expected_mods": sorted(expected_jars),
        "actual_mods": actual_mods,
        "config_sha256": config_sha,
        "datapack_sha256": datapack_hash,
        "status": "PASS" if not errors else "FAIL",
        "errors": errors,
    }
    return report, errors


def main() -> int:
    errors: list[str] = []
    jar_hashes: dict[str, str] = {}
    for name in (FABRIC_API_FILE, SUITE_FILE):
        p = ROOT / "jars" / name
        if not p.is_file():
            errors.append(f"missing jars/{name}")
        else:
            jar_hashes[name] = sha256_file(p)
    datapack_path = ROOT / DATAPACK_FILE
    if not datapack_path.is_file():
        errors.append(f"missing {DATAPACK_FILE}")
        datapack_hash = ""
    else:
        datapack_hash = sha256_file(datapack_path)

    world_info, world_errors = check_world_zip()
    errors.extend(world_errors)

    reports = []
    for kind in KINDS:
        report, profile_errors = validate_profile(kind, jar_hashes, datapack_hash)
        reports.append(report)
        errors.extend(f"{MC}/{kind}: {e}" for e in profile_errors)

    # Distinct files (no symlink/hardlink sharing) between the two profiles.
    seen: dict[tuple[int, int], str] = {}
    for report in reports:
        pdir = ROOT / report["profile_dir"]
        if not pdir.is_dir():
            continue
        for p in sorted(pdir.rglob("*")):
            if not p.is_file():
                continue
            st = p.stat()
            key = (st.st_dev, st.st_ino)
            label = str(p.relative_to(ROOT))
            if key in seen and seen[key] != label:
                errors.append(f"shared inode between {seen[key]} and {label}")
            seen[key] = label
            if st.st_nlink > 1:
                errors.append(f"hard link not allowed: {label}")

    on_dir = ROOT / "profiles" / f"mc{MC}" / "chunk-on"
    off_dir = ROOT / "profiles" / f"mc{MC}" / "suite-off"
    on_props = parse_properties(on_dir / "config" / "secco-suite" / "config.properties")
    off_props = parse_properties(off_dir / "config" / "secco-suite" / "config.properties")
    diffs = {k: (off_props.get(k), on_props.get(k)) for k in sorted(set(on_props) | set(off_props))
             if on_props.get(k) != off_props.get(k)}
    if diffs != {"module.chunk.enabled": ("false", "true")}:
        errors.append(f"ON/OFF effective config diff is not only module.chunk.enabled: {diffs}")

    overall = "PASS" if not errors else "FAIL"
    result = {
        "stage": 24,
        "scope": "on-disk Android 1.21.11 test profiles and Stage 24 test kit only",
        "overall_status": overall,
        "errors": errors,
        "profiles": reports,
        "world": world_info,
        "on_off_effective_diffs": diffs,
        "device_runtime_status": "NOT TESTED",
        "performance_comparison_status": "NOT TESTED",
        "notes": [
            "Fabric Loader is provided by the launcher version profile; it is not a JAR in mods/.",
            "Both profiles install only Fabric API and Secco Suite 1.21.11; all optimization modules except chunk are disabled in both.",
            "The only effective config difference is module.chunk.enabled: false (suite-off) vs true (chunk-on).",
            "Secco Renderer, Sedium and Sodium files and configs were not read, changed or copied.",
            "Disk profile checks do not prove device launch or performance. Device results stay NOT TESTED until run on Android.",
        ],
    }
    (ROOT / "profile_report.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")

    for report in reports:
        meta = {
            "stage": 24,
            "profile_id": f"mc{MC}-{report['kind']}",
            "minecraft_version": MC,
            "fabric_loader": FABRIC_LOADER,
            "fabric_loader_min": FABRIC_LOADER_MIN,
            "kind": report["kind"],
            "suite_expected": report["suite_expected"],
            "chunk_enabled": report["chunk_enabled"],
            "mods": [
                {"id": m.get("id"), "version": m.get("version"), "file": m["file"], "sha256": m["sha256"]}
                for m in report["actual_mods"]
            ],
            "datapack": {"file": DATAPACK_FILE, "sha256": report["datapack_sha256"]},
            "world": {"file": f"world/{WORLD_FILE}", "sha256": world_info.get("sha256")},
            "renderer_config_changed": False,
        }
        pdir = ROOT / report["profile_dir"]
        if pdir.is_dir():
            (pdir / "profile.json").write_text(json.dumps(meta, indent=2) + "\n", encoding="utf-8")

    generated = {
        "profile_report.json", "PROFILE_REPORT.md", "profile_manifest.sha256",
        "SHA256SUMS.txt", "validation_report.json",
    }
    manifest_lines = []
    for p in sorted(ROOT.rglob("*")):
        if not p.is_file():
            continue
        rel = p.relative_to(ROOT).as_posix()
        if rel in generated or "__pycache__" in rel or rel.endswith(".pyc"):
            continue
        manifest_lines.append(f"{sha256_file(p)}  {rel}")
    (ROOT / "profile_manifest.sha256").write_text("\n".join(manifest_lines) + "\n", encoding="utf-8")

    md = [
        "# Stage 24 - Android 1.21.11 Test Profiles Report",
        "",
        f"On-disk profile and test-kit check: **{overall}**",
        "",
        "Android device runtime: **NOT TESTED**",
        "Performance comparison: **NOT TESTED**",
        "",
        "## Profiles",
        "",
        "| Profile | Minecraft | Suite | Chunk | Other optimizations | Mods | Status |",
        "|---|---|---|---|---|---|---|",
    ]
    for report in reports:
        mods_text = ", ".join(f"{m.get('id')} {m.get('version')}" for m in report["actual_mods"]) or "(none)"
        md.append(f"| mc{MC}-{report['kind']} | {MC} | yes | {report['chunk_enabled']} | all false | {mods_text} | {report['status']} |")
    md.extend([
        "",
        "## Base world",
        "",
        f"- File: `world/{WORLD_FILE}`",
        f"- SHA256: `{world_info.get('sha256')}`",
        f"- Seed: `{world_info.get('seed')}` (expected {WORLD_SEED})",
        f"- Cheats (`allowCommands`): `{world_info.get('allow_commands')}`",
        f"- Datapack inside world: `{world_info.get('datapack_inside')}`",
        f"- Status: **{world_info.get('status')}**",
        "",
        "## Notes",
        "",
    ])
    for note in result["notes"]:
        md.append(f"- {note}")
    md.extend(["", "## Errors", ""])
    md.extend(f"- {e}" for e in errors) if errors else md.append("- None")
    (ROOT / "PROFILE_REPORT.md").write_text("\n".join(md) + "\n", encoding="utf-8")
    print(f"Stage 24 profile check: {overall}")
    for error in errors:
        print(f"ERROR: {error}")
    return 0 if not errors else 1


if __name__ == "__main__":
    raise SystemExit(main())
