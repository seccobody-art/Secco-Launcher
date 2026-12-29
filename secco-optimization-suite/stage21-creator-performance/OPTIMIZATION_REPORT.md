# Stage 21 - Creator Performance Optimization Report

Scope: Minecraft 1.21.11 Fabric client (Samsung Galaxy A23 4G target), screen-recording + YouTube/Shorts use case.

Result summary:

| Item | Status | Evidence |
|---|---|---|
| Real optimization added (source code) | **PASS** | `common/src/main/java/com/secco/suite/core/SuiteCore.java` |
| Unit tests (JVM) | **PASS** | `:common:test` (see `validation_report.json`) |
| Per-version JAR builds | **PASS** | `jars/` (see `SHA256SUMS.txt`) |
| Before/after JVM harness measurement | **PASS (JVM only)** | `results/dispatch_baseline.txt`, `results/dispatch_after.txt` |
| Minecraft frame-rate change on Android | **NOT TESTED** | No Android device, `adb`, emulator or `/dev/kvm` in this environment |
| Screen recording ON vs OFF measurement on Android | **NOT TESTED** | No device; recording detection not available (see below) |
| Mixin runtime verification (client) | **NOT TESTED** | No device; no new Mixin was added in Stage 21 |

The JVM harness proves that the changed code removes measurable CPU work from the Suite's own
hot path. It does **not** prove a Minecraft FPS or frametime change on the Galaxy A23. That
requires the device protocol in `PERFORMANCE_REPORT.md`.

## 1. Bottleneck investigation

The Suite architecture was checked: Core dispatch, Diagnostics/Benchmark infrastructure,
the six optimization modules, the SubsystemProfiler, and the Mixin hooks.

- Vanilla client render / chunk upload / entity AI / redstone paths are protected by project
  limits (Secco Renderer, Sedium, Sodium and the existing Particle Optimization algorithm
  must not be touched; entity AI, movement, collision, redstone and world data must not
  change).
- Existing client Mixin hooks (`MixinParticleManager`, `MixinSoundManager`, `MixinWorld`,
  `MixinServerWorld`, `MixinPathNodeNavigator`) only record profiler timings when profiling
  is enabled. They allocate nothing per tick.
- The existing Particle Optimization (emitter scratch-list reuse) was not changed.
- **Measured bottleneck in Suite's own hot path:** `SuiteCore` dispatched every frame hook,
  client tick hook, server tick hook and chunk-load hook to **all** enabled modules (8 in
  the default configuration, also used by the Stage 20 Particle ON profile). Most of those
  modules use the empty `SeccoModule` default methods, so every frame/tick paid for 6–8
  useless interface calls, state checks and try/catch entries. On a Snapdragon 680 every
  per-frame cost counts while screen recording.

Measured with the JVM harness on the real `SuiteCore` and default 8-module set
(see `results/dispatch_baseline.txt`): about 76–101 ns per client frame/tick hook call in
the Suite alone. This is a repeated-work cost, not a one-time diagnostic.

### Screen recording detection

There is no reliable way for a normal Android app or a Minecraft mod to detect whether
another app is recording the screen (MediaProjection is private to the recording app).
A heuristic (e.g. process names, SurfaceFlinger logs) is not reliable and can change game
behavior. Therefore Stage 21 adds **no** recording detection and assumes **no** access to
the recording process. Recording ON/OFF must be controlled by the tester and reported as
two separate conditions in the device protocol.

## 2. Optimization implemented

**Name:** Per-hook dispatch cache in `SuiteCore` (no-op hook skipping).

At module registration, `SuiteCore` checks once with reflection whether each module
overrides each hot hook. Modules that use the `SeccoModule` default no-op are excluded from
that hook's snapshot. `rebuildEnabledSnapshot()` now builds six enabled-only snapshots:

- `frameSnapshot` -> `onFrame(long)`
- `clientTickStartSnapshot` -> `onClientTickStart(long)`
- `clientTickEndSnapshot` -> `onClientTickEnd(long)`
- `serverTickStartSnapshot` -> `onServerTickStart(long)`
- `serverTickEndSnapshot` -> `onServerTickEnd(long)`
- `chunkLoadSnapshot` -> `onChunkLoad()` / `onChunkLoad(long)` / `onChunkLoad(long, int)`

With the default 8 modules this reduces per-call dispatches to: frame 2 (was 8),
client tick 2 (was 8), server tick start 4 (was 8), server tick end 4 (was 8),
chunk load 2 (was 8).

### Affected methods

| File | Method |
|---|---|
| `common/src/main/java/com/secco/suite/core/SuiteCore.java` | `onFrame`, `onClientTickStart`, `onClientTickEnd`, `onServerTickStart`, `onServerTickEnd`, `onChunkLoad(long,int)`, `rebuildEnabledSnapshot`, `ModuleEntry` constructor, new private helper `overrides(...)` |

No other production source file changed. No Mixin changed. No new allocation on the hot
path (the snapshots are rebuilt only at register/start/toggle time).

### Safety properties

- Vanilla game behavior, tick order, tick values, entity AI, movement, collision, redstone,
  world data and saving are untouched: the change only decides which Suite modules are called.
- Called modules are called in the same order with the same arguments.
- Exception isolation is preserved: each call still has its own `try/catch` and failing
  module handling (`failEntryLocked`).
- Module toggle (`/seccobench module <id> <bool>`) rebuilds all snapshots immediately, so
  disabling a module stops its hooks and re-enabling restores them.
- Conflict gate and safe mode are unchanged (they decide `State.ENABLED` before snapshots
  are built).
- Thread safety: snapshots are `volatile` immutable arrays published under the existing
  `entries` lock; the per-entry `State` check is kept.
- Reflection failure (for example a non-public module class) is treated as "overrides",
  so a module is never skipped by mistake.
- No dependency on any version adapter: the change is in `common`, compiled into all three
  version JARs.

## 3. Before / after measurements (JVM harness)

Harness: `bench/DispatchBenchmark.java`, run with real `SuiteCore` and the default module
set (diagnostics, benchmark, world, smooth, memory, entity, logic, particle all enabled),
`diagnostics.enabled=false` to keep log I/O out of the loop. JDK 21.0.13.1, Linux amd64.
Parameters: warmup 300,000, measured 1,500,000 per round, 5 rounds, median reported.
Baseline classes were compiled from the source before the change; after classes from the
source after the change.

| Hook | Before ns/op | After ns/op | Change |
|---|---:|---:|---:|
| `onFrame` | 101.3 | 47.2 | -53.4% |
| `onClientTickStart` | 76.2 | 25.7 | -66.3% |
| `onClientTickEnd` | 76.3 | 24.9 | -67.4% |
| `onServerTickStart` | 98.0 | 67.2 | -31.4% |
| `onServerTickEnd` | 81.0 | 45.0 | -44.4% |
| `onChunkLoad` | 487.6 | 402.6 | -17.4% |

Allocation per op: 0.00 bytes before and after for all hooks.

These are JVM desktop numbers for the Suite's own hook work only. They must not be read as
an FPS gain. The remaining `onChunkLoad` cost is the `WorldOptimizationModule` duplicate
scan; it was left unchanged.

## 4. Known risks

- The JVM harness is not Minecraft and not Android. On-device FPS/frametime benefit is
  **unproven (NOT TESTED)** until the protocol in `PERFORMANCE_REPORT.md` is run.
- The reflection override check runs once per module at registration. A module that is
  generated or wrapped dynamically could be misdetected; any reflection error falls back to
  calling the module, which is safe but loses the speedup for that module.
- Modules that add a hook override at runtime (not possible with the current classes) would
  not be added to existing snapshots; a module toggle or restart rebuilds them.
- A module failure still rebuilds snapshots inside the dispatch loop; this was already the
  behavior and only happens on failure.
- No change was made to Minecraft render, chunk upload, entity, redstone or particle
  algorithm, so no new game-behavior regression is expected from this optimization.
- Screen recording state is not detected; testers must label runs manually.

## 5. Files delivered

- Source: `common/src/main/java/com/secco/suite/core/SuiteCore.java`
- Tests: `common/src/test/java/com/secco/suite/core/SuiteCoreDispatchTest.java`
- JARs: `jars/secco-suite-mc1.20.1-0.1.0.jar`, `jars/secco-suite-mc1.21.1-0.1.0.jar`,
  `jars/secco-suite-mc1.21.11-0.1.0.jar`
- Harness: `bench/DispatchBenchmark.java`, results in `results/`
- Reports: `README_TR.md`, `PERFORMANCE_REPORT.md`, `MIXIN_REPORT.md`, `validation_report.json`
