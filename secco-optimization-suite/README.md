# Secco Optimization Suite - Stage 3

Stage 2 contains real working Core, Diagnostics and Benchmark code. It is a separate Fabric project and does not touch Secco Renderer.

## Build and test

```bash
./gradlew :common:test
./gradlew :versions:v1_20_1:build :versions:v1_21_1:build :versions:v1_21_11:build
./gradlew :versions:v1_21_11:test
```

The mod JARs are written to:

- `versions/v1_20_1/build/libs/secco-suite-mc1.20.1-0.1.0.jar`
- `versions/v1_21_1/build/libs/secco-suite-mc1.21.1-0.1.0.jar`
- `versions/v1_21_11/build/libs/secco-suite-mc1.21.11-0.1.0.jar` (Stage 19, Yarn 1.21.11+build.6, Fabric API 0.141.7+1.21.11, Java 21)

## Runtime files

- Config: `config/secco-suite/config.properties`
- Safe mode state: `config/secco-suite/safe-mode.properties`
- Diagnostics JSONL: `logs/secco-suite/secco-suite.log` (rotates to `.old`)
- Benchmark reports: `config/secco-suite/benchmark/report-*.json`

## Commands

- `/seccobench status`
- `/seccobench start`
- `/seccobench stop`
- `/seccobench report`
- `/seccobench modules`
- `/seccobench module <id> <true|false>`
- `/seccobench safe-mode reset`

## Stage 3 scope

- Implemented: Core registry, config, safe mode, conflict gate, diagnostics writer, memory sampler, frametime and tick recorder, benchmark reports, commands.
- Not implemented yet: optimization modules (World, Smooth, Memory, Entity, Logic, Redstone), Sedium, and version adapters beyond 1.20.1 / 1.21.1.
- Optimization modules must declare conflicts in their `ModuleDescriptor`; Core blocks them when a conflict is installed or safe mode is active.
- Redstone measurement hooks are planned for a later stage; Vanilla behavior must stay unchanged.
