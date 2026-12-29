#!/usr/bin/env python3
"""Verify from a game log that Secco Suite loaded on the expected MC version.

Usage:
    python3 verify_suite_log.py <log> [--expected-version 1.20.1|1.21.1]
    python3 verify_suite_log.py --profile <profile_dir> <log>

Exit code 0 only when the log shows the expected Minecraft version, Fabric
Loader >= 0.15.0, the secco-suite 0.1.0 mod entry and the SeccoSuite init line.
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

SUPPORTED = {"1.20.1", "1.21.1"}
LOAD_RE = re.compile(r"Loading Minecraft (\S+) with Fabric Loader (\S+)")
MOD_RE = re.compile(r"^\s*-\s*secco-suite\s+(\S+)\s*$")
INIT_RE = re.compile(r"\[SeccoSuite\] Secco Suite core initialized: mc=(\S+) loader=(\S+)")


def parse_version(value: str) -> tuple[int, ...]:
    nums = []
    for part in re.split(r"[.\-+]", value):
        if part.isdigit():
            nums.append(int(part))
        else:
            break
    return tuple(nums)


def verify(log_path: Path, expected: str | None) -> tuple[bool, list[str], dict]:
    text = log_path.read_text(encoding="utf-8", errors="replace")
    lines = text.splitlines()
    mc_version = None
    loader_version = None
    for line in lines:
        m = LOAD_RE.search(line)
        if m:
            mc_version, loader_version = m.group(1), m.group(2)
            break
    suite_versions = []
    for line in lines:
        m = MOD_RE.match(line)
        if m:
            suite_versions.append(m.group(1))
    init = None
    for line in lines:
        m = INIT_RE.search(line)
        if m:
            init = {"mc": m.group(1), "loader": m.group(2)}
            break

    errors: list[str] = []
    if not mc_version:
        errors.append("no 'Loading Minecraft X with Fabric Loader Y' line")
    elif mc_version not in SUPPORTED:
        errors.append(f"Minecraft {mc_version} is not supported by Secco Suite (supported: 1.20.1, 1.21.1)")
    if expected and mc_version and mc_version != expected:
        errors.append(f"Minecraft version {mc_version} != expected {expected}")
    if loader_version and parse_version(loader_version) < (0, 15, 0):
        errors.append(f"Fabric Loader {loader_version} < 0.15.0")
    if "0.1.0" not in suite_versions:
        errors.append("secco-suite 0.1.0 not found in Fabric mod list")
    if not init:
        errors.append("no '[SeccoSuite] Secco Suite core initialized' line")
    elif mc_version and init["mc"] != mc_version:
        errors.append(f"SeccoSuite init mc={init['mc']} != log Minecraft {mc_version}")

    result = {
        "log": str(log_path),
        "minecraft_version": mc_version,
        "fabric_loader": loader_version,
        "secco_suite_mod_entries": suite_versions,
        "secco_suite_init": init,
        "expected_version": expected,
        "status": "PASS" if not errors else "FAIL",
        "errors": errors,
    }
    return not errors, errors, result


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("log", nargs="+")
    parser.add_argument("--expected-version", choices=sorted(SUPPORTED))
    parser.add_argument("--profile", help="Profile directory with profile.json")
    parser.add_argument("--json-out")
    args = parser.parse_args()

    expected = args.expected_version
    if args.profile:
        meta = json.loads((Path(args.profile) / "profile.json").read_text(encoding="utf-8"))
        profile_expected = meta["minecraft_version"]
        if expected and expected != profile_expected:
            print("expected-version conflicts with profile.json", file=sys.stderr)
            return 2
        expected = profile_expected

    all_results = []
    ok = True
    for raw in args.log:
        passed, errors, result = verify(Path(raw), expected)
        all_results.append(result)
        ok = ok and passed
        print(f"{raw}: {result['status']}")
        print(f"  Minecraft: {result['minecraft_version']}  Fabric Loader: {result['fabric_loader']}")
        print(f"  secco-suite entries: {result['secco_suite_mod_entries']}")
        print(f"  init: {result['secco_suite_init']}")
        for error in errors:
            print(f"  ERROR: {error}")
    if args.json_out:
        Path(args.json_out).write_text(json.dumps(all_results, indent=2) + "\n", encoding="utf-8")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
