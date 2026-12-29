#!/usr/bin/env python3
"""Verify a Minecraft 1.21.11 client latest.log for Secco Suite.

Usage:
    python3 verify_client_log.py --mode on|off|conflict|vanilla [--conflict-mod lithium] <log>
    python3 verify_client_log.py --mode on --json-out logs/verify_on.json <log>
    python3 verify_client_log.py --self-test

The check is evidence based. It only passes when the log shows the client
entrypoint, the runtime mixin check and the expected module state. A log from a
dedicated server does not pass --mode on/off/conflict because it has no client
entrypoint or client mixin check line.
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

VERSION = "1.21.11"
SUPPORTED_MODES = ("on", "off", "conflict", "vanilla")

LOAD_RE = re.compile(r"Loading Minecraft (\S+) with Fabric Loader (\S+)")
MOD_RE = re.compile(r"^\s*-\s*secco-suite\s+(\S+)\s*$")
INIT_RE = re.compile(
    r"\[SeccoSuite\] Secco Suite core initialized: mc=(\S+) loader=(\S+) api=(\S+) "
    r"java=(\S+) os=(\S+) arch=(\S+) android=(\S+) cpus=(\S+) maxHeapMb=(\S+) mods=(\S+)"
)
ADAPTER_RE = re.compile(r"\[SeccoSuite\] adapter=mc1\.21\.11 core initialized")
CLIENT_INIT_RE = re.compile(r"\[SeccoSuite\] client entrypoint initialized: adapter=mc1\.21\.11")
MIXIN_RE = re.compile(
    r"\[SeccoSuite\] client mixin check: ParticleManager=(\S+) SoundManager=(\S+)"
)
PARTICLE_ON_RE = re.compile(r"Particle optimization module enabled: emitter scratch-list reuse\.")
MODULE_STATE_RE = re.compile(r"particle \| (\S+) \|")
CLIENT_THREAD_RE = re.compile(r"\[Render thread/")


def parse_version(value: str) -> tuple[int, ...]:
    nums: list[int] = []
    for part in re.split(r"[.\-+]", value):
        if part.isdigit():
            nums.append(int(part))
        else:
            break
    return tuple(nums)


def verify_text(text: str, mode: str, conflict_mod: str = "lithium") -> tuple[bool, list[str], dict]:
    lines = text.splitlines()
    errors: list[str] = []
    warnings: list[str] = []

    mc_version = None
    loader_version = None
    for line in lines:
        match = LOAD_RE.search(line)
        if match:
            mc_version = match.group(1)
            loader_version = match.group(2)
            break

    suite_versions = []
    for line in lines:
        match = MOD_RE.match(line)
        if match:
            suite_versions.append(match.group(1))

    init = None
    for line in lines:
        match = INIT_RE.search(line)
        if match:
            init = {
                "mc": match.group(1),
                "loader": match.group(2),
                "fabric_api": match.group(3),
                "java": match.group(4),
                "os": match.group(5),
                "arch": match.group(6),
                "android": match.group(7) == "true",
                "mods": match.group(10),
            }
            break

    adapter = bool(ADAPTER_RE.search(text))
    client_entry = bool(CLIENT_INIT_RE.search(text))
    mixin_match = MIXIN_RE.search(text)
    particle_mixin = mixin_match.group(1) if mixin_match else None
    sound_mixin = mixin_match.group(2) if mixin_match else None
    state_match = MODULE_STATE_RE.search(text)
    particle_state = state_match.group(1) if state_match else None
    particle_enabled_line = bool(PARTICLE_ON_RE.search(text))
    client_marker = bool(CLIENT_THREAD_RE.search(text))

    if not mc_version:
        errors.append("no 'Loading Minecraft X with Fabric Loader Y' line")
    elif mc_version != VERSION:
        errors.append(f"Minecraft {mc_version} != {VERSION}")
    if loader_version and parse_version(loader_version) < (0, 15, 0):
        errors.append(f"Fabric Loader {loader_version} < 0.15.0")
    if not client_marker:
        errors.append("no '[Render thread/' client log marker (server log is not a client log)")

    if mode == "vanilla":
        if suite_versions:
            errors.append(f"vanilla log must not load secco-suite: {suite_versions}")
        if "secco-suite" in text:
            errors.append("vanilla log contains Secco Suite output")
        status = "PASS" if not errors else "FAIL"
        result = {
            "mode": mode,
            "status": status,
            "minecraft_version": mc_version,
            "fabric_loader": loader_version,
            "client_marker": client_marker,
            "suite_mod_entries": suite_versions,
            "errors": errors,
            "warnings": warnings,
        }
        return status == "PASS", errors, result

    if "0.1.0" not in suite_versions:
        errors.append("secco-suite 0.1.0 not found in Fabric mod list")
    if not init:
        errors.append("no '[SeccoSuite] Secco Suite core initialized' line")
    else:
        if init["mc"] != VERSION:
            errors.append(f"core init mc={init['mc']} != {VERSION}")
        if not init["fabric_api"].startswith("0.141.7+1.21.11"):
            errors.append(f"unexpected Fabric API version {init['fabric_api']}")
        if init["java"] and parse_version(init["java"]) < (21,):
            errors.append(f"Java {init['java']} < 21")
        if not init["android"]:
            warnings.append("android=false: /system/build.prop not readable or not an Android runtime")
    if not adapter:
        errors.append("no 'adapter=mc1.21.11 core initialized' line")
    if not client_entry:
        errors.append("no 'client entrypoint initialized' line (not a client run)")
    if not mixin_match:
        errors.append("no 'client mixin check' line")
    else:
        if particle_mixin != "APPLIED":
            errors.append(f"ParticleManager mixin not applied: {particle_mixin}")
        if sound_mixin != "APPLIED":
            errors.append(f"SoundManager mixin not applied: {sound_mixin}")

    if mode == "on":
        if particle_state != "ENABLED":
            errors.append(f"particle module state {particle_state!r} != 'ENABLED'")
        if not particle_enabled_line:
            errors.append("missing 'Particle optimization module enabled' line")
    elif mode == "off":
        if particle_state != "DISABLED_CONFIG":
            errors.append(f"particle module state {particle_state!r} != 'DISABLED_CONFIG'")
        if particle_enabled_line:
            errors.append("particle enabled line present in OFF log")
    elif mode == "conflict":
        if particle_state != "DISABLED_CONFLICT":
            errors.append(f"particle module state {particle_state!r} != 'DISABLED_CONFLICT'")
        if particle_enabled_line:
            errors.append("particle enabled line present in conflict log")
        if not re.search(r"particle \| DISABLED_CONFLICT \|.*conflicts=\[[^\]]*" + re.escape(conflict_mod), text):
            errors.append(f"conflict list does not contain {conflict_mod}")

    status = "PASS" if not errors else "FAIL"
    result = {
        "mode": mode,
        "conflict_mod": conflict_mod if mode == "conflict" else None,
        "status": status,
        "minecraft_version": mc_version,
        "fabric_loader": loader_version,
        "client_marker": client_marker,
        "suite_mod_entries": suite_versions,
        "secco_suite_init": init,
        "adapter_line": adapter,
        "client_entrypoint_line": client_entry,
        "particle_manager_mixin": particle_mixin,
        "sound_manager_mixin": sound_mixin,
        "particle_module_state": particle_state,
        "particle_enabled_line": particle_enabled_line,
        "errors": errors,
        "warnings": warnings,
    }
    return status == "PASS", errors, result


def fixture(mode: str) -> str:
    common = [
        "[12:00:00] [main/INFO]: Loading Minecraft 1.21.11 with Fabric Loader 0.20.1",
        "[12:00:00] [main/INFO]: Loading 43 mods:",
        "\t- fabric-api 0.141.7+1.21.11",
        "\t- minecraft 1.21.11",
    ]
    suite = [
        "\t- secco-suite 0.1.0",
        "[12:00:05] [main/INFO]: [SeccoSuite] Secco Suite core initialized: mc=1.21.11 loader=0.20.1 "
        "api=0.141.7+1.21.11 java=21.0.0 os=Linux arch=aarch64 android=true cpus=8 maxHeapMb=2048 mods=43",
        "[12:00:05] [main/INFO]: [SeccoSuite] adapter=mc1.21.11 core initialized (mc=1.21.11, loader=0.20.1, fabric-api=0.141.7+1.21.11)",
        "[12:00:05] [Render thread/INFO]: [SeccoSuite] client entrypoint initialized: adapter=mc1.21.11",
    ]
    state = {
        "on": [
            "[12:00:05] [main/INFO]: [SeccoSuite] Particle optimization module enabled: emitter scratch-list reuse.",
            "[12:00:05] [main/INFO]: [SeccoSuite] Secco Suite core started. Modules: particle | ENABLED | OPTIMIZATION | conflicts=[] | reason=no conflict",
            "[12:00:10] [Render thread/INFO]: [SeccoSuite] client mixin check: ParticleManager=APPLIED SoundManager=APPLIED",
        ],
        "off": [
            "[12:00:05] [main/INFO]: [SeccoSuite] Secco Suite core started. Modules: particle | DISABLED_CONFIG | OPTIMIZATION | conflicts=[] | reason=disabled in config",
            "[12:00:10] [Render thread/INFO]: [SeccoSuite] client mixin check: ParticleManager=APPLIED SoundManager=APPLIED",
        ],
        "conflict": [
            "[12:00:05] [main/INFO]: [SeccoSuite] Secco Suite core started. Modules: particle | DISABLED_CONFLICT | OPTIMIZATION | conflicts=[lithium] | reason=conflict with installed mods",
            "[12:00:10] [Render thread/INFO]: [SeccoSuite] client mixin check: ParticleManager=APPLIED SoundManager=APPLIED",
        ],
    }
    if mode == "vanilla":
        return "\n".join(common + ["[12:00:05] [Render thread/INFO]: Setting user: Test"]) + "\n"
    return "\n".join(common + suite + state[mode] + ["[12:00:11] [Render thread/INFO]: Sound engine started"]) + "\n"


def self_test() -> int:
    ok = True
    for mode in SUPPORTED_MODES:
        passed, errors, result = verify_text(fixture(mode), mode)
        print(f"self-test {mode}: {result['status']}")
        if not passed:
            print("  errors:", errors)
            ok = False
    # A server log must not pass as a client log.
    server_like = fixture("on")
    server_like = "\n".join(line for line in server_like.splitlines()
                            if "client entrypoint" not in line and "client mixin check" not in line
                            and "Render thread" not in line)
    passed, _, _ = verify_text(server_like, "on")
    print(f"self-test server-as-client rejected: {'PASS' if not passed else 'FAIL'}")
    ok = ok and not passed
    # OFF must reject the ON fixture.
    passed, _, _ = verify_text(fixture("on"), "off")
    print(f"self-test on-as-off rejected: {'PASS' if not passed else 'FAIL'}")
    ok = ok and not passed
    return 0 if ok else 1


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("log", nargs="?")
    parser.add_argument("--mode", choices=SUPPORTED_MODES)
    parser.add_argument("--conflict-mod", default="lithium")
    parser.add_argument("--json-out")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()

    if args.self_test:
        return self_test()
    if not args.log or not args.mode:
        parser.error("log and --mode are required unless --self-test is used")
    path = Path(args.log)
    if not path.is_file():
        print(f"{path}: NOT TESTED (log file not found)")
        return 1
    text = path.read_text(encoding="utf-8", errors="replace")
    passed, errors, result = verify_text(text, args.mode, args.conflict_mod)
    result["log"] = str(path)
    print(f"{path}: {result['status']} (mode={args.mode})")
    print(f"  Minecraft: {result.get('minecraft_version')}  Fabric Loader: {result.get('fabric_loader')}")
    print(f"  secco-suite entries: {result.get('suite_mod_entries')}")
    if args.mode != "vanilla":
        print(f"  mixins: ParticleManager={result.get('particle_manager_mixin')} SoundManager={result.get('sound_manager_mixin')}")
        print(f"  particle state: {result.get('particle_module_state')}")
        print(f"  android flag: {result.get('secco_suite_init', {}).get('android') if result.get('secco_suite_init') else None}")
    for warning in result.get("warnings", []):
        print(f"  WARN: {warning}")
    for error in errors:
        print(f"  ERROR: {error}")
    if args.json_out:
        out = Path(args.json_out)
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    return 0 if passed else 1


if __name__ == "__main__":
    sys.exit(main())
