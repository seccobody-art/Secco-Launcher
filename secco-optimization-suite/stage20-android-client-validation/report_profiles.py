#!/usr/bin/env python3
"""Validate and report the Stage 20 Android 1.21.11 client test profiles.

Only reads/writes inside stage20-android-client-validation. It never touches the
launcher profile, renderer config, Sedium or Sodium files.
"""

from __future__ import annotations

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
KINDS = ("vanilla", "particle-off", "particle-on")
FABRIC_API_FILE = "fabric-api-0.141.7+1.21.11.jar"
SUITE_FILE = "secco-suite-mc1.21.11-0.1.0.jar"
DATAPACK_FILE = "secco_test-mc1.21.11.zip"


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


def expected_hashes() -> dict[str, str]:
    sums: dict[str, str] = {}
    for line in (ROOT / "SHA256SUMS.txt").read_text(encoding="utf-8").splitlines():
        if not line.strip():
            continue
        digest, rel = line.split(None, 1)
        sums[rel.strip().lstrip("*")] = digest
    return sums


def validate_profile(kind: str, sums: dict[str, str]) -> tuple[dict, list[str]]:
    profile_dir = ROOT / "profiles" / f"mc{MC}" / kind
    errors: list[str] = []
    suite_expected = kind != "vanilla"
    expected_jars = {}
    if suite_expected:
        expected_jars[FABRIC_API_FILE] = ("fabric-api", "0.141.7+1.21.11", sums.get(f"jars/{FABRIC_API_FILE}"))
        expected_jars[SUITE_FILE] = ("secco-suite", "0.1.0", sums.get(f"jars/{SUITE_FILE}"))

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
                errors.append(f"{name}: sha256 mismatch against SHA256SUMS.txt")
            depends = meta.get("depends", {})
            if exp_id == "secco-suite":
                if depends.get("minecraft") != MC:
                    errors.append(f"{name}: minecraft dependency {depends.get('minecraft')!r} != {MC!r}")
                if depends.get("fabricloader") != ">=0.15.0":
                    errors.append(f"{name}: unexpected fabricloader dependency {depends.get('fabricloader')!r}")
                if depends.get("java") != ">=21":
                    errors.append(f"{name}: java dependency {depends.get('java')!r} != '>=21'")
                if not depends.get("fabric-api"):
                    errors.append(f"{name}: missing fabric-api dependency")
        actual_mods.append(entry)

    cfg = profile_dir / "config" / "secco-suite" / "config.properties"
    particle_state = None
    config_sha = None
    if kind == "vanilla":
        if (profile_dir / "config").exists():
            errors.append("vanilla profile must not contain Secco Suite config")
    else:
        if not cfg.is_file():
            errors.append("missing config/secco-suite/config.properties")
        else:
            props = parse_properties(cfg)
            config_sha = sha256_file(cfg)
            particle_state = props.get("module.particle.enabled")
            want = "true" if kind == "particle-on" else "false"
            if particle_state != want:
                errors.append(f"module.particle.enabled={particle_state!r}, expected {want!r}")
            for key, value in props.items():
                if not key.startswith("module.") or not key.endswith(".enabled"):
                    continue
                if key in ("module.diagnostics.enabled", "module.benchmark.enabled"):
                    if value != "true":
                        errors.append(f"{key}={value!r}, expected 'true'")
                elif key != "module.particle.enabled" and value != "false":
                    errors.append(f"{key}={value!r}, expected 'false'")
            if "safe-mode.properties" in {p.name for p in cfg.parent.iterdir()}:
                errors.append("safe-mode.properties must not exist in a clean profile")

    datapack = profile_dir / "datapacks" / DATAPACK_FILE
    if not datapack.is_file():
        errors.append(f"missing datapack: datapacks/{DATAPACK_FILE}")
    elif sha256_file(datapack) != sums.get(f"datapacks/{DATAPACK_FILE}"):
        errors.append("datapack sha256 mismatch against SHA256SUMS.txt")

    report = {
        "minecraft_version": MC,
        "fabric_loader": FABRIC_LOADER,
        "fabric_loader_min": FABRIC_LOADER_MIN,
        "kind": kind,
        "suite_expected": suite_expected,
        "particle_enabled": False if kind == "particle-off" else (True if kind == "particle-on" else None),
        "profile_dir": str(profile_dir.relative_to(ROOT)),
        "expected_mods": sorted(expected_jars),
        "actual_mods": actual_mods,
        "config_sha256": config_sha,
        "particle_enabled_file_value": particle_state,
        "datapack_file": DATAPACK_FILE,
        "datapack_sha256": sums.get(f"datapacks/{DATAPACK_FILE}"),
        "status": "PASS" if not errors else "FAIL",
        "errors": errors,
    }
    return report, errors


def main() -> int:
    sums = expected_hashes()
    reports = []
    all_errors: list[str] = []
    for kind in KINDS:
        report, errors = validate_profile(kind, sums)
        reports.append(report)
        all_errors.extend(f"{MC}/{kind}: {e}" for e in errors)

    seen_inodes: dict[tuple[int, int], str] = {}
    for report in reports:
        profile_dir = ROOT / report["profile_dir"]
        if not profile_dir.is_dir():
            continue
        for p in sorted(profile_dir.rglob("*")):
            if not p.is_file():
                continue
            st = p.stat()
            key = (st.st_dev, st.st_ino)
            label = str(p.relative_to(ROOT))
            if key in seen_inodes and seen_inodes[key] != label:
                all_errors.append(f"shared inode between {seen_inodes[key]} and {label}")
            seen_inodes[key] = label
            if st.st_nlink > 1:
                all_errors.append(f"hard link not allowed: {label}")

    # ON and OFF must differ only in the particle setting (and comment).
    on_dir = ROOT / "profiles" / f"mc{MC}" / "particle-on"
    off_dir = ROOT / "profiles" / f"mc{MC}" / "particle-off"
    on_props = parse_properties(on_dir / "config" / "secco-suite" / "config.properties")
    off_props = parse_properties(off_dir / "config" / "secco-suite" / "config.properties")
    diffs = {k: (off_props.get(k), on_props.get(k)) for k in sorted(set(on_props) | set(off_props))
             if on_props.get(k) != off_props.get(k)}
    if diffs != {"module.particle.enabled": ("false", "true")}:
        all_errors.append(f"ON/OFF effective config diff is not only particle: {diffs}")

    overall = "PASS" if not all_errors else "FAIL"
    result = {
        "stage": 20,
        "scope": "on-disk Android 1.21.11 client test profiles only",
        "overall_status": overall,
        "errors": all_errors,
        "profiles": reports,
        "on_off_effective_diffs": diffs,
        "device_runtime_status": "NOT TESTED",
        "notes": [
            "Fabric Loader is provided by the launcher version profile; it is not a JAR in mods/.",
            "vanilla profile has no mods and no Secco config; particle-off/on have only Fabric API and Secco Suite 1.21.11.",
            "Secco Renderer, Sedium and Sodium files and configs were not read, changed or copied.",
            "Disk profile checks do not prove device launch. Device-side tests stay NOT TESTED until run on Android.",
        ],
    }
    (ROOT / "profile_report.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")

    for report in reports:
        meta = {
            "stage": 20,
            "profile_id": f"mc{MC}-{report['kind']}",
            "minecraft_version": MC,
            "fabric_loader": FABRIC_LOADER,
            "fabric_loader_min": FABRIC_LOADER_MIN,
            "kind": report["kind"],
            "suite_expected": report["suite_expected"],
            "particle_enabled": report["particle_enabled"],
            "mods": [
                {"id": m.get("id"), "version": m.get("version"), "file": m["file"], "sha256": m["sha256"]}
                for m in report["actual_mods"]
            ],
            "datapack": {"file": report["datapack_file"], "sha256": report["datapack_sha256"]},
            "renderer_config_changed": False,
            "vanilla_control": report["kind"] == "vanilla",
        }
        (ROOT / report["profile_dir"] / "profile.json").write_text(
            json.dumps(meta, indent=2) + "\n", encoding="utf-8")

    generated = {
        "profile_report.json", "PROFILE_REPORT.md", "profile_manifest.sha256",
        "performance_summary.json", "PERFORMANCE_REPORT.md", "validation_report.json",
        "CLIENT_MIXIN_REPORT.md",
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
        "# Stage 20 - Android 1.21.11 Client Test Profiles Report",
        "",
        f"Overall status (on-disk profiles only): **{overall}**",
        "",
        "Android device runtime: **NOT TESTED**",
        "Performance comparison: **NOT TESTED**",
        "",
        "## Profiles",
        "",
        "| Profile | Minecraft | Fabric Loader | Suite | Particle | Mods | Status |",
        "|---|---|---|---|---|---|---|",
    ]
    for report in reports:
        mods_text = ", ".join(f"{m.get('id')} {m.get('version')}" for m in report["actual_mods"]) or "(none)"
        md.append(
            f"| mc{MC}-{report['kind']} | {MC} | {FABRIC_LOADER} (>= {FABRIC_LOADER_MIN}) | "
            f"{'yes' if report['suite_expected'] else 'no'} | {report['particle_enabled']} | "
            f"{mods_text} | {report['status']} |"
        )
    md.extend(["", "## Notes", ""])
    for note in result["notes"]:
        md.append(f"- {note}")
    md.extend(["", "## Errors", ""])
    if all_errors:
        md.extend(f"- {e}" for e in all_errors)
    else:
        md.append("- None")
    (ROOT / "PROFILE_REPORT.md").write_text("\n".join(md) + "\n", encoding="utf-8")
    print(f"Stage 20 profile check: {overall}")
    for error in all_errors:
        print(f"ERROR: {error}")
    return 0 if not all_errors else 1


if __name__ == "__main__":
    raise SystemExit(main())
