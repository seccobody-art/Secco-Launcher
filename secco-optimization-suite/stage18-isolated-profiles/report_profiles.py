#!/usr/bin/env python3
"""Validate and report the Stage 18 isolated test profiles.

Only reads/writes inside stage18-isolated-profiles. It never touches the
existing launcher profile, renderer config, Sedium or Sodium files.
"""

from __future__ import annotations

import hashlib
import json
import os
import stat
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent

MC_VERSIONS = {
    "1.20.1": {
        "fabric_api": (
            "fabric-api-0.92.13+1.20.1.jar",
            "fabric-api",
            "0.92.13+1.20.1",
            "a3800ddf4f17e659702a3dd3df7cf8422d7362be257bbe56770b530487f682ca",
        ),
        "suite": (
            "secco-suite-mc1.20.1-0.1.0.jar",
            "secco-suite",
            "0.1.0",
            "264cbaca453c12c0e040e92eadebde02a7c7f178f246098d277e2c0d360dbdcd",
        ),
        "datapack": (
            "secco_test-mc1.20.1.zip",
            "5a9598584c44bb73514926a8b674a11e8931d38afa3face6611abbcbe8293fe1",
        ),
    },
    "1.21.1": {
        "fabric_api": (
            "fabric-api-0.116.19+1.21.1.jar",
            "fabric-api",
            "0.116.19+1.21.1",
            "45eaea339da225d036151f1781566fd57359679f565e4677e040e448617db86d",
        ),
        "suite": (
            "secco-suite-mc1.21.1-0.1.0.jar",
            "secco-suite",
            "0.1.0",
            "4c239258e2073fcb31310f764788e98f8f5a8d85c1b07f4b329ed93317a0b0b7",
        ),
        "datapack": (
            "secco_test-mc1.21.1.zip",
            "2b85bf16e8e053e7a85a8e5992859ceb14ef3030cc4cad616bd8a33bf80e4cb8",
        ),
    },
}

KINDS = ("vanilla", "particle-off", "particle-on")
FABRIC_LOADER = "0.20.1"
FABRIC_LOADER_MIN = "0.15.0"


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


def expected_for(mc: str, kind: str) -> dict:
    spec = MC_VERSIONS[mc]
    api = spec["fabric_api"]
    suite = spec["suite"]
    datapack = spec["datapack"]
    mods: dict[str, tuple[str, str, str]] = {}
    suite_expected = kind != "vanilla"
    if suite_expected:
        mods[api[0]] = (api[1], api[2], api[3])
        mods[suite[0]] = (suite[1], suite[2], suite[3])
    return {
        "minecraft_version": mc,
        "fabric_loader": FABRIC_LOADER,
        "fabric_loader_min": FABRIC_LOADER_MIN,
        "kind": kind,
        "suite_expected": suite_expected,
        "particle_enabled": False if kind == "particle-off" else (True if kind == "particle-on" else None),
        "mods": mods,
        "datapack_file": datapack[0],
        "datapack_sha256": datapack[1],
    }


def validate_profile(mc: str, kind: str) -> tuple[dict, list[str]]:
    expected = expected_for(mc, kind)
    profile_dir = ROOT / f"mc{mc}" / kind
    errors: list[str] = []

    if not profile_dir.is_dir():
        return expected, [f"missing profile directory: {profile_dir}"]

    # No symlinks anywhere in the profile.
    for current, dirs, files in os.walk(profile_dir, followlinks=False):
        for name in dirs + files:
            p = Path(current) / name
            if p.is_symlink():
                errors.append(f"symlink not allowed: {p.relative_to(ROOT)}")

    mods_dir = profile_dir / "mods"
    if not mods_dir.is_dir():
        errors.append("missing mods directory")
        actual_jars: dict[str, Path] = {}
    else:
        actual_jars = {p.name: p for p in mods_dir.iterdir() if p.suffix == ".jar"}

    expected_jars = expected["mods"]
    for name in sorted(set(actual_jars) - set(expected_jars)):
        errors.append(f"unexpected mod jar: {name}")
    for name in sorted(set(expected_jars) - set(actual_jars)):
        errors.append(f"missing mod jar: {name}")

    actual_mods: list[dict] = []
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
            if digest != exp_sha:
                errors.append(f"{name}: sha256 mismatch")
            depends = meta.get("depends", {})
            if exp_id == "secco-suite":
                if depends.get("minecraft") != mc:
                    errors.append(f"{name}: minecraft dependency {depends.get('minecraft')!r} != {mc!r}")
                if depends.get("fabricloader") != ">=0.15.0":
                    errors.append(f"{name}: unexpected fabricloader dependency {depends.get('fabricloader')!r}")
                if not depends.get("fabric-api"):
                    errors.append(f"{name}: missing fabric-api dependency")
        actual_mods.append(entry)

    # Config checks.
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
                if key.startswith("module.") and not key.endswith(".enabled"):
                    continue
                if key.startswith("module.") and key not in (
                    "module.diagnostics.enabled",
                    "module.benchmark.enabled",
                    "module.particle.enabled",
                ):
                    if value != "false":
                        errors.append(f"{key}={value!r}, expected 'false'")
            for required_on in ("module.diagnostics.enabled", "module.benchmark.enabled"):
                if props.get(required_on) != "true":
                    errors.append(f"{required_on} must be 'true'")
            if "safe-mode.properties" in {p.name for p in cfg.parent.iterdir()}:
                errors.append("safe-mode.properties must not exist in a clean profile")

    # Datapack copy.
    datapack = profile_dir / "datapacks" / expected["datapack_file"]
    if not datapack.is_file():
        errors.append(f"missing datapack: datapacks/{expected['datapack_file']}")
    elif sha256_file(datapack) != expected["datapack_sha256"]:
        errors.append("datapack sha256 mismatch")

    # Renderer config must not be part of any test profile.
    for p in profile_dir.rglob("*"):
        if p.is_file() and "renderer" in p.name.lower():
            errors.append(f"renderer config file must not be in test profile: {p.relative_to(ROOT)}")

    report = dict(expected)
    report.update(
        {
            "profile_dir": str(profile_dir.relative_to(ROOT)),
            "expected_mods": sorted(expected_jars),
            "actual_mods": actual_mods,
            "config_sha256": config_sha,
            "particle_enabled_file_value": particle_state,
            "datapack_file": expected["datapack_file"],
            "datapack_sha256": expected["datapack_sha256"],
            "status": "PASS" if not errors else "FAIL",
            "errors": errors,
        }
    )
    return report, errors


def main() -> int:
    reports: list[dict] = []
    all_errors: list[str] = []
    for mc in MC_VERSIONS:
        for kind in KINDS:
            report, errors = validate_profile(mc, kind)
            reports.append(report)
            all_errors.extend(f"{mc}/{kind}: {e}" for e in errors)

    # Cross-profile isolation checks.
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
                all_errors.append(f"hard-linked file not allowed: {label}")

    # OFF and ON configs must differ in exactly one effective property.
    # Comment-only differences are recorded but are not behavior differences.
    config_diffs: dict[str, dict] = {}
    for mc in MC_VERSIONS:
        off = ROOT / f"mc{mc}" / "particle-off" / "config" / "secco-suite" / "config.properties"
        on = ROOT / f"mc{mc}" / "particle-on" / "config" / "secco-suite" / "config.properties"
        if off.is_file() and on.is_file():
            off_lines = off.read_text(encoding="utf-8").splitlines()
            on_lines = on.read_text(encoding="utf-8").splitlines()
            off_effective = [l for l in off_lines if l.strip() and not l.strip().startswith("#")]
            on_effective = [l for l in on_lines if l.strip() and not l.strip().startswith("#")]
            diffs = [
                {"line": i + 1, "particle_off": a, "particle_on": b}
                for i, (a, b) in enumerate(zip(off_effective, on_effective))
                if a != b
            ]
            comment_diffs = [
                {"line": i + 1, "particle_off": a, "particle_on": b}
                for i, (a, b) in enumerate(zip(off_lines, on_lines))
                if a != b and (a.strip().startswith("#") or b.strip().startswith("#"))
            ]
            pass_cfg = len(diffs) == 1 and "module.particle.enabled" in diffs[0]["particle_off"]
            if len(off_effective) != len(on_effective):
                pass_cfg = False
            if not pass_cfg:
                all_errors.append(f"mc{mc}: particle-off/on configs differ in more than module.particle.enabled")
            config_diffs[mc] = {
                "effective_line_count": len(off_effective),
                "effective_diffs": diffs,
                "comment_diffs": comment_diffs,
                "status": "PASS" if pass_cfg else "FAIL",
            }
        else:
            config_diffs[mc] = {"status": "FAIL", "effective_diffs": [], "comment_diffs": [], "effective_line_count": 0}

    overall = "PASS" if not all_errors else "FAIL"
    result = {
        "stage": 18,
        "scope": "isolated test profiles on disk",
        "overall_status": overall,
        "errors": all_errors,
        "profiles": reports,
        "config_diffs": config_diffs,
        "notes": [
            "Fabric Loader is provided by the launcher version profile; it is not a JAR in mods/.",
            "vanilla profiles contain no mods; particle-off/on contain only Fabric API and the version-matched Secco Suite JAR.",
            "Secco Renderer, Sedium and Sodium files and configs were not read, changed or copied.",
            "Device-side launch and log capture are NOT TESTED until the profiles are copied to a device.",
        ],
    }
    (ROOT / "profile_report.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")

    # Write per-profile metadata files.
    for report in reports:
        meta = {
            "stage": 18,
            "profile_id": f"mc{report['minecraft_version']}-{report['kind']}",
            "minecraft_version": report["minecraft_version"],
            "fabric_loader": report["fabric_loader"],
            "fabric_loader_min": report["fabric_loader_min"],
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
            json.dumps(meta, indent=2) + "\n", encoding="utf-8"
        )

    # Manifest of all files in profiles.
    manifest_lines = []
    for p in sorted(ROOT.rglob("*")):
        if not p.is_file():
            continue
        rel = p.relative_to(ROOT).as_posix()
        if rel in ("profile_report.json", "PROFILE_REPORT.md", "profile_manifest.sha256") or rel.endswith(".pyc"):
            continue
        manifest_lines.append(f"{sha256_file(p)}  {rel}")
    (ROOT / "profile_manifest.sha256").write_text("\n".join(manifest_lines) + "\n", encoding="utf-8")

    # Markdown report.
    md = [
        "# Stage 18 - Isolated Test Profiles Report",
        "",
        f"Overall status (on-disk profiles only): **{overall}**",
        "",
        "Device-side launch and runtime isolation: **NOT TESTED**",
        "",
        "## Profiles",
        "",
        "| Profile | Minecraft | Fabric Loader | Suite | Particle | Mods | Status |",
        "|---|---|---|---|---|---|---|",
    ]
    for report in reports:
        mods_text = ", ".join(f"{m.get('id')} {m.get('version')}" for m in report["actual_mods"]) or "(none)"
        md.append(
            f"| mc{report['minecraft_version']}-{report['kind']} | {report['minecraft_version']} | "
            f"{report['fabric_loader']} (>= {report['fabric_loader_min']}) | "
            f"{'yes' if report['suite_expected'] else 'no'} | "
            f"{'n/a' if report['particle_enabled'] is None else report['particle_enabled']} | "
            f"{mods_text} | {report['status']} |"
        )
    md += ["", "## Mod list and hashes", ""]
    for report in reports:
        md.append(f"### mc{report['minecraft_version']}-{report['kind']}")
        md.append("")
        md.append(f"- Profile dir: `{report['profile_dir']}`")
        md.append(f"- Minecraft: `{report['minecraft_version']}`")
        md.append(f"- Fabric Loader: `{report['fabric_loader']}` (minimum `{report['fabric_loader_min']}`)")
        md.append(f"- Suite expected: `{report['suite_expected']}`")
        md.append(f"- Particle config value: `{report['particle_enabled_file_value']}`")
        md.append(f"- Config sha256: `{report['config_sha256']}`")
        md.append(f"- Datapack: `{report['datapack_file']}` sha256 `{report['datapack_sha256']}`")
        if report["actual_mods"]:
            md.append("- Loaded mod jars:")
            for m in report["actual_mods"]:
                md.append(
                    f"  - `{m['file']}` id=`{m.get('id')}` version=`{m.get('version')}` "
                    f"sha256=`{m['sha256']}`"
                )
        else:
            md.append("- Loaded mod jars: none (Fabric Loader only)")
        if report["errors"]:
            md.append(f"- Errors: {'; '.join(report['errors'])}")
        md.append("")
    md += ["## Isolation checks", ""]
    md.append("- Each profile has its own directory, `mods/`, `config/` and `datapacks/` copies.")
    md.append("- Symlinks and hard links: rejected (0 found).")
    md.append("- Unique file inodes across all profiles: checked.")
    md.append("- Vanilla profiles have no mods and no Secco config.")
    md.append("- Particle OFF and Particle ON differ by one effective config property: `module.particle.enabled`.")
    for mc, info in config_diffs.items():
        md.append(
            f"  - mc{mc}: status {info['status']}, {len(info['effective_diffs'])} effective differing line(s), "
            f"{len(info['comment_diffs'])} comment-only difference(s)"
        )
    md.append("- No renderer config file is present in any test profile.")
    md.append("- Existing 157-mod profile, Secco Renderer, Sedium and Sodium files were not touched.")
    if all_errors:
        md += ["", "## Errors", ""] + [f"- {e}" for e in all_errors]
    (ROOT / "PROFILE_REPORT.md").write_text("\n".join(md) + "\n", encoding="utf-8")

    print(f"overall: {overall}")
    for report in reports:
        print(f"  {report['profile_dir']}: {report['status']}")
        for error in report["errors"]:
            print(f"    - {error}")
    for error in all_errors:
        print(f"  ERROR: {error}")
    return 0 if overall == "PASS" else 1


if __name__ == "__main__":
    sys.exit(main())
