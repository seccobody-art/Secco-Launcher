# Stage 20 - Android 1.21.11 Performance Report

Data completeness status: **NOT TESTED**

This is a data-completeness check. It is not proof of a performance change.
A comparison needs at least 3 runs per condition with the same device, world, settings and scenario.
A single run is never used for a performance claim.

Android device measurements: **NOT TESTED**

## Method required on the device

- Same world (Superflat, seed 12345), same position, same graphics/FPS/VSync/GUI settings.
- Conditions: vanilla (no Secco), Suite Particle OFF, Suite Particle ON.
- Scenario modes from the datapack: 1 = normal particles, 2 = emitter life, 3 = stress.
- 60 s warm-up, then `/seccobench start`, 120 s capture, `/seccobench stop`; repeat at least 3 times.
- Interleave the condition order and wait 2 minutes between runs. Keep power and thermal state recorded.
- Fill `results/results.csv` from the template. For OFF/ON use `report-*.json` numbers. For vanilla use the launcher FPS counter for FPS and `adb`/ART logs for GC and memory.
- Allocation rate has no Secco report field: use Android Studio Memory Profiler or Perfetto in a separate run. If it is not available, set `alloc_rate_mb_s` to `INCONCLUSIVE` and note it.

## Result

No device result rows are present. Performance comparison has not been run on Android.
- WARN: results CSV is empty
