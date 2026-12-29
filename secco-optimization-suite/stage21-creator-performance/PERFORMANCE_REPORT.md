# Stage 21 - Creator Performance Report (Screen Recording ON / OFF)

Target device: Samsung Galaxy A23 4G, Snapdragon 680, Adreno 610, 4 GB RAM, Android 14,
Minecraft 1.21.11 Fabric.

**Device status: NOT TESTED.** This environment has no Android device, no `adb`, no
Android emulator/system image and no `/dev/kvm`. No device FPS, frametime, GC, RAM or hitch
number exists. The JVM harness numbers in `OPTIMIZATION_REPORT.md` are Suite-internal hook
costs only and are not device performance results.

## Screen recording detection

Screen recording (YouTube/Shorts capture) is done by another Android app. A mod inside
Minecraft cannot reliably see whether that app is recording: MediaProjection state is
private to the recording app. Stage 21 does **not** detect recording and does not assume
access to it. Runs are split manually by the tester into **REC OFF** and **REC ON**.

## Conditions to compare

Three suite conditions x two recording states:

1. Vanilla (no Secco Suite)
2. Suite (Stage 21) with all optimization modules OFF
3. Suite (Stage 21) with the default module set ON (Particle included)

Each with the screen recorder stopped (**REC OFF**) and recording (**REC ON**, same
recorder app, same resolution, bitrate and frame rate; e.g. 720p30).

## Required method on the device

- Same world (Superflat, seed 12345), same position `/tp @s 0 -60 0 0 20`, `/time set 6000`,
  clear weather, peaceful, no movement during capture.
- Same graphics settings: Fancy, Render Distance 6, Simulation Distance 6, Clouds off,
  Particles All, same GUI scale and launcher renderer. Record the values.
- Stage 20 datapack scenes (`secco_test`): mode 1 normal particles, mode 2 emitter life,
  mode 3 stress.
- Per run: 60 s warm-up, `/seccobench start`, 120 s capture, `/seccobench stop`.
- At least **3 runs per condition and scene**, alternating condition order, 2 minutes
  between runs. Log battery level, temperature and background apps.
- Fill `results.csv` (same columns as Stage 20 `results-template.csv`) and run
  `stage20-android-client-validation/analyze_performance.py --csv results.csv`.
  The script returns `INCONCLUSIVE` for fewer than 3 runs or mismatched device/settings
  fingerprints, and `NOT TESTED` for empty data.

## Metrics to record (REC OFF and REC ON separately)

- Average FPS (`session.avg_fps`)
- 1% low FPS (`session.low_1_percent_fps`)
- P95 / P99 frametime (`session.frametime_ms.p95/p99`)
- GC count and time (`session.gc.count_delta`, `time_ms_delta`; `adb logcat -s art`)
- Allocation rate (Android Studio Memory Profiler or Perfetto in a separate run,
  not mixed with FPS runs)
- RAM (`session.memory.rss_kb`, `heap_used_kb`; `dumpsys meminfo`)
- Hitch count (`session.hitch.gt50ms`, `gt100ms`)

## Result

- REC OFF, Android device: **NOT TESTED**
- REC ON, Android device: **NOT TESTED**
- Claim about creator FPS/recording improvement: **INCONCLUSIVE / NOT TESTED**

A single run or a JVM harness result must not be presented as a device performance claim.
