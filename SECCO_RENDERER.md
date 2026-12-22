# Secco Renderer — native fork and optimization

Secco Renderer is a Secco Launcher renderer entry that wraps the MobileGlues
(LGPL-2.1) native GL implementation. The native core lives in a separate fork
(`seccoglues`) so Secco-specific optimizations do not depend on the MobileGlues
plugin APK being installed.

## Status

- Launcher side: `SeccoRenderer.kt` registers the renderer and points it at
  `libseccoglues.so`. `Renderers.kt` lists it; PerformanceTuner prefers it on
  high-end devices.
- Native side: the fork builds successfully with NDK 27.x + CMake for all four
  ABIs (arm64-v8a, armeabi-v7a, x86, x86_64). The validated build produced
  `libseccoglues.so` for each.
- Kotlin/Gradle: `:ZalithLauncher:compileDebugKotlin` builds successfully with
  JDK 21 + Android SDK.
- Verification: the fork logs `Initializing SeccoGlues ...` on load, so a
  `logcat` filter on `SeccoGlues` confirms Minecraft loaded Secco Renderer.
- Benchmark API: `mg_secco_get_stats()` returns a JSON string with all
  redundant-bind skip counters, for automated benchmark/verification tools.
  It is exported with default visibility.
- Shipping: build with `./build_seccoglues.sh` (now strips to ~6 MB per ABI)
  and commit the result under `ZalithLauncher/src/main/jniLibs/<abi>/`,
  or wire it into the Gradle build via `externalNativeBuild`.
  `mg_secco_get_stats()` is exported (visibility default) for benchmark tools.

## Diagnostic build (stability first)

The earlier fork applied 7 optimizations unconditionally and was built from an
older MobileGlues snapshot. On a Galaxy A23 (Android 14, arm64) the result was
3 FPS at world load, then the app closed, while MobileGlues stayed stable.
That build is replaced by a diagnostic build on top of upstream MobileGlues
`e341beb`.

Rules of this build:

- Every optimization has its own flag. **All flags default to OFF.** A build
  with no flag set is the unmodified upstream MobileGlues code path.
- Flags come from `config.json` keys `seccoOptVao`, `seccoOptFbo`,
  `seccoOptBuffer`, `seccoOptUniform`, `seccoOptTexSub`, `seccoOptClear`,
  `seccoOptDraw`, `seccoOptMemLog` (UI switches under Secco Renderer), or from
  the `SECCO_OPTS` env var as a bit mask that overrides config.json:
  `1` VAO, `2` FBO, `4` buffer, `8` uniform cache, `16` empty texture upload,
  `32` empty clear, `64` zero-count draw, `128` memory log.
- Startup logs `[secco] opts=0x...` with the active bits.
- `mg_secco_get_stats()` returns per-family total/skip counters and RSS / HWM /
  VM / thread counts: `opts`, `vao_*`, `fb_*`, `buf_*`, `buf_uniform_*`,
  `texsub_*`, `clear_*`, `draw_*`, `rss_kb`, `hwm_kb`, `vm_kb`, `threads`.
- `seccoOptMemLog` logs `[secco-mem]` every 600 draws: RSS, peak RSS, VM,
  threads and skip counters. It does not change rendering.

### Optimization flags and their invalidation rules

1. **VAO bind skip** (`gl/buffer.cpp`, `glBindVertexArray`). Shadow stores the
   application VAO name. Every direct `GLES.glBindVertexArray` in the tree
   (depth-clear triangle in `gl/gl.cpp`, FSR1 quad draws/guards in
   `gl/FSR1/FSR1.cpp`) invalidates the shadow through
   `SECCO_RAW_VAO_BIND`. Shadow resets on context switch.
2. **FBO bind skip** (`gl/framebuffer.cpp`, `glBindFramebuffer`). Shadow stores
   driver draw and read bindings separately. Skip is disabled while FSR1 is
   active (`g_renderFBO != 0`). Every direct `GLES.glBindFramebuffer` (FSR1,
   read scopes) goes through `SECCO_RAW_FBO_BIND` and invalidates the shadow.
3. **Buffer bind skip** (`gl/buffer.cpp`, `glBindBuffer`). Shadow is per target
   and stores both the application name and the mapped driver buffer.
   `GL_ELEMENT_ARRAY_BUFFER` (VAO state) and `GL_PARAMETER_BUFFER` are never
   skipped. All 56 direct `GLES.glBindBuffer` sites (multidraw scratch/indirect
   buffers, base-vertex emulation, PBO paths, FSR1) go through
   `SECCO_RAW_BUFFER_BIND` and clear the target shadow.
4. **Uniform cache** (`gl/drawing.cpp`, `setupBufferTextureUniforms`). Thread
   local entry keyed on program, buffer texture and width/height. Invalidated
   on `glLinkProgram` and on context switch.
5. **Empty texture upload skip** (`gl/texture.cpp`, `glTexSubImage2D`). Only
   `width == 0 || height == 0` (legal no-op). Negative sizes still reach the
   driver error path.
6. **Empty clear skip** (`gl/gl.cpp`, `glClear`). Only `mask == 0`. The angle
   depth workaround only runs for `GL_DEPTH_BUFFER_BIT`, so it is not affected.
7. **Zero-count draw skip** (`gl/drawing.cpp`, `glDrawElements` and
   `glDrawElementsInstanced`). Skips when `count <= 0` (or `primcount <= 0`).

### Why the old fork was unsafe (static evidence)

- The old VAO skip used one global `g_last_vao` that only reset on context
  switch. Direct driver binds in `gl/gl.cpp` (`DrawDepthClearTri` binds VAO 0)
  and in `gl/FSR1/FSR1.cpp` (FSR quad VAO) changed the driver VAO without
  updating that shadow. A later `glBindVertexArray(same)` was then skipped and
  the wrong VAO stayed bound. Sodium chunk draws bind VAOs repeatedly, so this
  hits the chunk rendering path.
- The old FBO skip did not exclude FSR1 read scopes, which bind the driver
  read target directly.
- The old buffer skip had no invalidation for the direct driver binds in
  `gl/drawing.cpp` (base-vertex IBO), `gl/multidraw.cpp` (indirect, scratch IBO,
  SSBO) and `gl/buffer.cpp` PBO paths.
- Building on upstream `e341beb` also brings the context/table fixes made
  upstream after the old fork snapshot (per-context framebuffer and buffer
  state, FSR1 read-binding handling).

### Device test protocol (Galaxy A23, same world/settings)

1. Install the diagnostic APK. Open Secco Renderer settings. Leave all `Diag:`
   switches off.
2. Launch the world. Confirm `[secco] opts=0x0` in `adb logcat -s SeccoGlues`.
   If it is stable, the old slowdown came from an optimization or the old base.
   If it still fails with all flags off, the cause is outside the optimizations.
3. Turn on one `Diag:` switch at a time (or set `SECCO_OPTS`). For each run
   record: startup to first frame, FPS after 30 s, 1% low, crash/no crash,
   `adb shell dumpsys meminfo <package>` (native PSS, graphics), and the
   `[secco-mem]` lines (RSS, HWM, skip counters).
4. Record the skip ratio `skipped / total` from `[secco-mem]` or
   `mg_secco_get_stats()`. An optimization with a very low skip ratio cannot
   explain a large FPS change.
5. Compare against MobileGlues on the same device. Keep an optimization on
   only when it is stable and measured better.

Real device verification is still required. No FPS number is claimed here.

## Chunk pipeline profiler (measurement phase)

Chunk loading and camera-turn hitches are measured first; nothing in this
phase changes the Sodium chunk renderer or the GL call sequence. Two more
flags, both **off by default**, add the profiler:

- `seccoOptProf` (`SECCO_OPTS` bit `256`) — frame, upload, sync and thread
  accounting.
- `seccoOptGpuTimer` (`SECCO_OPTS` bit `512`) — GL timer queries around buffer
  uploads. It only runs when `seccoOptProf` is also on. It needs
  `GL_EXT_disjoint_timer_query` and `enableExtTimerQuery` in the renderer
  settings (default on). If either is missing, GPU numbers stay at 0 and the
  rest keeps working. Timer queries add a small GPU cost, so compare against a
  run with only the profiler on.

Both are also `Diag:` switches in Secco Renderer settings
(`seccoOptProf`, `seccoOptGpuTimer`). Startup now logs them in
`[secco] opts=0x... prof=... gputimer=...`.

### What is measured and where

| Question | Measurement | Source |
| --- | --- | --- |
| Chunk upload cost on the render thread | CPU time inside `glBufferData`, `glBufferSubData`, `glMapBufferRange`, `glMapBuffer`, `glUnmapBuffer`, `glFlushMappedBufferRange`, `glBufferStorage`; call and byte counts | `gl/buffer.cpp` |
| GPU upload time vs CPU meshing time | GPU time of each upload from one `GL_TIME_ELAPSED_EXT` query per upload (pool of 32, never nested in an app query); builder thread CPU time from `/proc/self/task` | `config/secco_prof.cpp`, `gl/gl_native.cpp` query tracking |
| CPU chunk meshing time | Sum of CPU time of threads whose name contains `chunk`, `sodium` or `builder` (Sodium builder threads in the same Android process); busy % = CPU / (seen threads × time) | `config/secco_prof.cpp` thread sampler, every 250 ms |
| Build queue wait (proxy) | Builder threads busy near 100% during slow frames = CPU meshing saturated (jobs wait in the build queue); builders idle while frames stall = wait is in upload/sync on the render thread | builder busy % in `[secco-prof]` |
| Render thread sync waits | `glFinish`, `glClientWaitSync`, `glWaitSync` call count and wait time; only those three block the CPU | `gl/gl_native.cpp` |
| Frame time distribution | Frame interval between presented frames: p50/p90/p99 and 1% low (mean of slowest 1%), split into loading frames (`upload bytes >= threshold`, default 64 KiB) and idle frames | `egl/egl.cpp` swap paths |
| Allocation waste | `glBufferData` / `glBufferStorage` call and byte totals, `realloc` = `glBufferData` on a buffer that already had a size | `gl/buffer.cpp` |
| Draw cost context | Draw and multi-draw call count per frame | `gl/drawing.cpp`, `gl/multidraw.cpp`, `gl/gl_native.cpp` |

Environment overrides (optional, for long runs): `SECCO_PROF_FRAMES` (30–512,
default 300 frames per log window), `SECCO_PROF_UPLOAD_KB` (default 64).

### Log format

One line every window (default 300 frames, about 2 s at 150 FPS):

```
[secco-prof] win frames=300 fps=... p50_ms= p90_ms= p99_ms= low1_fps= |
loading(thresh_kb=64) frames= p50_ms= p99_ms= low1_fps= | idle frames= ... |
upload calls_f= kb_s= cpu_ms_f= gpu_ms_f= | alloc_kb_s= realloc= | map_f= |
sync calls= wait_ms= max_ms= | draws_f= swap_ms_f= | builders threads= busy_pct= cpu_ms_s= | render_cpu_ms_s=
```

(real output is one line; wrapped here for reading). `cpu_ms_f` is CPU time
spent inside upload calls per frame, `gpu_ms_f` is the GPU time of the same
uploads from timer queries. `sync wait_ms` is per frame, `max_ms` is the
slowest single wait in the window. `builders cpu_ms_s` and `render_cpu_ms_s`
are CPU milliseconds per second of wall time.

`mg_secco_get_prof()` returns the same data as JSON (cumulative counters plus
the last window summary) for benchmark tools.

### How to find the bottleneck (Galaxy A23, same world and settings)

1. Turn on `Diag: chunk pipeline profiler` only. Fly straight for 20 s while
   new chunks load, then stand still and turn the camera for 20 s. Capture
   `adb logcat -s SeccoGlues | grep secco-prof`.
2. During loading frames: if `loading p99_ms` is much higher than
   `loading p50_ms` and `upload cpu_ms_f` / `gpu_ms_f` are small while
   `builders busy_pct` is high, the stall is CPU meshing (build queue). If
   `upload cpu_ms_f` or `sync wait_ms` is high and builders are not busy, the
   stall is on the render thread (upload allocation or a driver sync).
3. Compare `low1_fps` for loading and idle frames. A large gap means the hitch
   is tied to chunk uploads so the GL path needs work. A small gap with low
   values in both means the camera/idle path needs work.
4. Check `alloc kb_s` and `realloc`: high `realloc` means meshes keep
   re-allocating existing buffers instead of reusing or orphaning them.
5. Then turn on `Diag: GPU upload timer` in the same route and compare
   `gpu_ms_f` with `cpu_ms_f`. Large `gpu_ms_f` with small `cpu_ms_f` means the
   GPU upload is the cost; large `cpu_ms_f` with small `gpu_ms_f` means the
   driver call / sync wait is the cost.
6. Every later optimization gets its own flag and is tested against this
   baseline one at a time.

Real device numbers are not available in the build environment; nothing here
is a measured result yet.

## Category 1: drawing engine (14 features)

All category 1 work is flag-gated and **off by default**. Sodium's chunk mesher
and its draw order are not changed. No device test was run in this phase; no
FPS number is claimed here.

New flags (config.json keys, `SECCO_OPTS` bits, `Draw:` switches in the
renderer settings):

- `seccoOptMdi` (bit 10, `1024`) — prefer batched multi-draw indirect.
- `seccoOptState` (bit 11, `2048`) — skip repeated state calls.
- `seccoOptPersistent` (bit 12, `4096`) — persistent-mapped internal upload
  ring. Needs `GL_EXT_buffer_storage`.
- `seccoOptArena` (bit 13, `8192`) — single large arena for internal uploads.

Startup now logs these in `[secco] opts=0x... mdi=... state=... persistent=... arena=...`.
`mg_secco_get_caps()` is exported and returns a JSON string with driver
capability detection and the new counters:
`opts`, `es_major`, `es_minor`, `mdi`, `mdi_arrays`, `compute`, `ssbo_blocks`,
`buffer_storage`, `basevertex`, `ring_mode`, `ring_uploads`, `ring_bytes`,
`ring_wraps`, `ring_fallbacks`, `state_skips`, `state_opt`, `mdi_opt`,
`persistent_opt`, `arena_opt`.

### Status of the 14 features

| # | Feature | Status | What was done / why not |
| --- | --- | --- | --- |
| 1 | Multi-Draw Indirect | Implemented (flag) | `seccoOptMdi` makes `glMultiDrawElements` and `glMultiDrawElementsBaseVertex` use the existing `GL_EXT_multi_draw_indirect` path when the extension string and entry point are present. Validation, the restart rewrite and the normal backend fallback chain stay active. |
| 2 | GPU visibility culling | Not applied (detection only) | `mg_secco_get_caps()` reports ES version, compute shader entry point and SSBO block count. A GL wrapper sees no per-draw bounds or world data, so a compute pass cannot test visibility here. CPU side stays with Sodium. |
| 3 | Hi-Z occlusion culling | Deferred | Needs a depth buffer readback or app-side geometry bounds; doing it in the wrapper would add GPU sync (the profiler is there to find those) and risk dropping visible chunks on camera turns. |
| 4 | Frustum culling | Kept in Sodium | Sodium already culls chunks by frustum before drawing. No second system was added. |
| 5 | Cave / BFS visibility culling | Deferred | The wrapper has no access to Minecraft world or block data. Forcing it would need Sodium/mods changes, which this phase must not make. |
| 6 | Persistent mapped buffer | Partly implemented (flag) | `seccoOptPersistent` + `seccoOptArena` drive a 3-slice, 256 KiB each internal ring created with `glBufferStorageEXT` and mapped once with persistent + coherent flags. Used for multi-draw command lists and rebased index streams. If mapping fails or the driver lacks `GL_EXT_buffer_storage`, it falls back to the arena or the legacy buffer. Application buffers are not changed. |
| 7 | Triple buffering | Deferred (swap chain) | Android's EGL swap chain depth is controlled by SurfaceFlinger, not by the GL client. The internal ring uses three slices with fences to avoid overwriting in-flight uploads, but the display swap chain is not changed. |
| 8 | Single large arena buffer | Partly implemented (flag) | `seccoOptArena` places internal command/index uploads in one 768 KiB GL buffer with 16-byte/4-byte alignment and a per-slice fence check, instead of reallocating a scratch buffer per call. If the next slice is still in use, that upload uses the old path (no blocking wait). Application geometry buffers are not sub-allocated. |
| 9 | Solid / cutout / translucent split | Deferred | The render layer is chosen by Sodium/Minecraft before GL calls arrive; the wrapper cannot tell block render types apart without guessing. Existing FBO/depth/blend behavior is unchanged. |
| 10 | Near translucent sorting | Deferred | Sorting is done by the game on the CPU. The wrapper sees only draw calls and indices, not chunk distance or layer type. |
| 11 | Depth pre-pass | Deferred | Would duplicate draws from the wrapper and add GPU fill cost. On Adreno 610 (low bandwidth) it is not obviously a win, and it needs the profiler data first. |
| 12 | Six-direction separate mesh | Deferred | Mesh layout belongs to the Sodium chunk mesher. Not changed, per the Sodium rule. |
| 13 | Region based drawing (8x4x8) | Deferred | Same reason as 12: regions are built by the mesher, and the wrapper has no chunk section data. |
| 14 | State change reduction | Partly implemented (flag) | `seccoOptState` caches depth func/mask/range, color mask, blend func/equation (single and separate), cull face, front face, polygon offset, line width, scissor, clear depth/stencil and stencil state. Cache drops on context switch and on the direct `glClearDepth` path. Viewport and clear color are deliberately not cached because the FSR1 path changes them directly. Existing VAO/FBO/buffer/uniform flags are unchanged and still separate. |

### Ring safety rules

- Only internal frontend buffers use the ring; application buffer objects keep
  their exact GL semantics.
- Three 256 KiB slices. A slice gets a `glFenceSync` when it is left. The next
  slice is reused only after a non-blocking `glClientWaitSync` says the fence
  signalled. Otherwise that upload falls back, so the CPU never stalls and
  never writes over data the GPU is reading.
- Ring names reset on context switch. The `GL_COPY_WRITE_BUFFER` binding used to
  create and fill the arena is restored and its shadow invalidated.
- When a backend falls back or the ring cannot serve a call, the result is the
  same draw as upstream. Ring counters are visible in `mg_secco_get_caps()`.

### Known compatibility risks

- `seccoOptMdi` prefers the indirect multi-draw backend over the configured
  `multidrawOrder` while it is on. The first call is probed for a GL error: if
  the driver rejects it, the backend is latched off for that context and the
  call falls back to the configured order. A driver that silently drops the
  call without an error cannot be detected; test it on the A23 before keeping
  it on.
- The ring uses 768 KiB of GPU memory when `seccoOptArena` or
  `seccoOptPersistent` is on. Without fence entry points the ring stays off.
  If persistent mapping fails, a fresh mutable arena is created when
  `seccoOptArena` is also on, otherwise the legacy path is used.
- `seccoOptState` assumes internal direct-driver state writes restore their
  previous values. `gl/gl.cpp` depth-clear and `gl/texture.cpp` clear guards do;
  FSR1 clear color and viewport are excluded from the cache for that reason.
- Switching between two live contexts drops the ring buffer name without
  deleting it, the same known limitation as the multi-draw scratch objects.

## Limitations

- Skips only apply when the same object/state is re-used. Internal paths that
  bind directly through `GLES.*` can desynchronise shadows; skips are
  conservative.
- No device benchmark has been run yet; numbers must be measured on hardware.
- The prebuilt `.so` and native source are not committed (size). Build locally
  or in CI.

## Category 2: upload and texture optimizations (2 features)

Two deferred items were implemented as flag-gated, default-off optimizations.
New flags: `seccoOptTexRedundant` (bit 14, `16384`) and `seccoOptBufOrphan`
(bit 15, `32768`). Both are `Draw:` switches in Secco Renderer settings.

- `seccoOptTexRedundant` — in `gl/texture.cpp`, `glTexSubImage2D` skips the
  driver upload when the same texture region is re-uploaded with byte-identical
  pixels (FNV-1a hash over the converted pixel data, keyed on texture name +
  level + region + format/type). Cache resets on context switch.
- `seccoOptBufOrphan` — in `gl/buffer.cpp`, `glBufferData` orphans the
  existing data store (allocate with null, then `glBufferSubData`) when the
  buffer already had data, to avoid GPU stalls on in-flight reads. Application
  buffer semantics (size, usage) are unchanged.

## Deferred (not yet applied)

- Render-thread batching of additional uniform writes.
- Chunk rendering algorithm changes (requires profiler data).
- Frame pacing changes (launcher-side, not native).
- GPU visibility culling, Hi-Z occlusion culling, cave/BFS visibility culling,
  solid/cutout/translucent split, near translucent sorting, six-direction mesh
  and region based drawing (8x4x8): these need world/block data or mesher
  changes that a GL wrapper cannot access without modifying Sodium, which the
  project rules forbid. They remain unimplemented and are not faked.
- Depth pre-pass and Hi-Z: require profiler data and are high risk on Adreno
  610; deferred until device measurements exist.
- Texture upload redundancy detection: done (seccoOptTexRedundant).
- Buffer orphaning: done (seccoOptBufOrphan).

## Category 3: upload optimizations (feature 27)

Only feature 27 is genuinely implementable in the GL wrapper. Features 26 and
28-36 need Minecraft/Sodium internals (chunk queues, world generation, I/O,
storage formats) that the wrapper cannot reach, and are not faked.

- `seccoOptUploadBudget` (bit 16, `65536`) — per-frame upload byte budget.
  Tracks bytes uploaded via `glBufferData` and `glTexSubImage2D`. When the
  budget (default 2048 KiB, override with `SECCO_UPLOAD_BUDGET_KB`) is
  exhausted, further `glBufferSubData` calls are deferred (data copied) and
  replayed at the next `eglSwapBuffers`, instead of stalling the driver.
  Budget resets per frame. Deferred queue and budget state reset on context
  switch.

### Not implementable in the wrapper (documented, not faked)
- 26 async mesh thread pool, 28 spiral loading, 29 view-direction priority,
  30 movement prefetch, 31 graded render distance, 32 placeholder/LOD,
  33 unload delay, 34 multithreaded world gen, 35 LZ4 chunk data,
  36 separate I/O thread: require access to Minecraft chunk queues, world
  generation, file I/O or storage formats. Not implemented.

## Category 4: LOD and distance optimizations (features 37-44)

Status: **frozen. No feature implemented. No new flags.**

All eight features need data that the GL wrapper does not receive: world
geometry, object bounds, camera distance, fog distance, or the identity (entity,
particle, block entity, animated texture) of a draw or upload. Minecraft's
Sodium mesher and renderer decide what to draw and with which vertices before
any GL call arrives. The wrapper sees only index/vertex counts, buffer names,
texture names and uniforms. Skipping a GL draw based on that is not real LOD
or culling, and would break visuals. Per the project rules, no feature is faked
and no draw call is skipped by guesswork.

| # | Feature | Status | Technical reason |
| --- | --- | --- | --- |
| 37 | Multi-level LOD (2x, 4x, 8x) | Not implementable in wrapper | LOD needs mesh geometry at lower detail and per-section distance. The mesher builds one index buffer per section; the wrapper has no block data, mesher access or camera position. It cannot decimate meshes. Changing Sodium is forbidden. |
| 38 | Heightmap impostor | Not implementable in wrapper | Needs terrain heightmap data from world generation and a separate render pass for distant regions. The wrapper has neither world data nor chunk range knowledge. |
| 39 | Fog-distance culling | Not implementable in wrapper | Fog is computed in Minecraft shaders; fog start/end are shader uniforms that vary with resource packs and shader mods. Per-draw object distance and bounds are not passed to GL. Skipping draws would drop visible objects (pop-in) or fail to match the shader fog. Existing fog behavior is untouched. |
| 40 | Entity distance and LOD | Not implementable in wrapper | Entity draws have no entity ID or position at GL level. Geometry and animation state live in Minecraft. The wrapper cannot tell entity draws from chunk or UI draws, so it cannot apply a distance rule without risking wrong removals. Game logic is untouched. |
| 41 | Particle distance limit | Not implementable in wrapper | Particle positions and simulation run in Minecraft. GL sees only vertex batches; particle simulation must stay separate from render visibility, but the wrapper cannot identify particle draws or their distance. |
| 42 | Block entity culling | Not implementable in wrapper | Block entity draws have no bounds or position in GL. Frustum checks are done by Minecraft; occlusion checks need depth data or object bounds, which the wrapper lacks. Guessing could hide chests, furnaces or modded block entities. |
| 43 | Animated texture update distance | Not implementable in wrapper | `glTexSubImage2D` shows a texture name and pixels, not the texture's world position or whether the region is animated. Minecraft animates atlas sprites in one atlas texture; throttling updates by texture name would freeze visible animations and break resource packs. |
| 44 | Half-resolution distant render | Not applicable in wrapper | Minecraft submits opaque and translucent world geometry in the same pass as near geometry; the wrapper cannot split near and far draws into two targets. A fullscreen depth-based downsample would need extra framebuffers and bandwidth, which is costly on Adreno 610, and must not touch UI resolution. No extra FBO memory was added. |

CPU/GPU cost: none added, because no code path was added. Snapdragon 680 /
Adreno 610 compatibility: unchanged, no extra GPU memory or framebuffers.

New flags: none. Bits 0-16 stay as defined in `secco_opts.h`; there are no bit
conflicts and no Kotlin/string changes.

Dört ABI ve APK notu: no native or Kotlin source changed in Category 4, so the
Category 3 builds and the arm64 debug APK are still current.

## Category 5: settings menu (features 45-54)

Status: **frozen.** Implemented for real: presets (45), target FPS frame limiter
(48), VSync switch wired to the existing launcher/Android swap-interval path
(part of 50) and a low-power profile (Potato preset, part of 50). All new
settings default to OFF and persist in the launcher renderer config store; the
native side reads them from `config.json` at the next game launch. No device
measurement was run in this phase, so no FPS number is claimed here.

### Implemented settings

- `seccoPreset` (choice, default `0` Custom) - applies a group of existing Secco
  renderer settings. Selecting a preset overwrites its listed settings. A later
  manual change keeps the user's value and sets the preset back to Custom.
  - **Potato (low power profile)**: all Secco optimization flags off, FSR1 off,
    GLSL cache 8 MB, frame limiter on at 30 FPS. This only changes renderer
    settings. It does not change Android power management.
  - **Low**: `Vao`, `Fbo`, `Buffer`, `TexSub`, `Clear`, `Draw` on; the rest off;
    FSR1 off; cache 16 MB; frame limiter off.
  - **Balanced**: the six safe skips plus `Uniform`, `State`, `TexRedundant`,
    `BufOrphan`, `UploadBudget`; `Mdi`, `Persistent`, `Arena` off; FSR1 Quality
    (2); cache 32 MB; frame limiter off.
  - **High**: all 14 Secco optimization flags on; FSR1 Balanced (3); cache 48 MB;
    frame limiter off.
  - **Ultra**: all 14 Secco optimization flags on; FSR1 Ultra Quality (1);
    cache 64 MB; frame limiter off.
- `seccoOptFpsLimit` (switch, default off; native bit 17, `131072`) and
  `seccoFpsTarget` (choice 30/45/60, default 60) - real frame limiter in the
  `eglSwapBuffers` / damage-swap present path. It sleeps on `CLOCK_MONOTONIC`
  until the target frame interval, never builds sleep debt after a stall, and
  clears its clock when the limiter is off. Startup logs
  `[secco] opts=0x... fpslimit=... fps_target=...`.
- `seccoVsync` (switch, default off) - writes `POJAV_VSYNC_IN_ZINK=1` for the
  game process through the renderer env. The launcher native bridge already
  uses this env to let Minecraft's `eglSwapInterval` request reach the Android
  window instead of forcing interval 0. Off keeps the existing default (VSync
  forced off). Requires a game restart; it does not change VSync in the
  `libseccoglues.so` EGL wrapper itself.

### Not implemented and why

- **46 Dynamic resolution**: the launcher only sets a fixed resolution before
  launch. Changing EGL surface size while the game runs would resize the UI too
  (UI shares the surface), needs an extra fullscreen framebuffer plus resolve
  cost, and risks artifacts on Adreno 610. Only changing the viewport would
  stretch the image, not render at lower resolution, so it was not done.
- **47 Dynamic render distance**: Minecraft reads render distance from its own
  options; the GL wrapper has no chunk distance control. Editing `options.txt`
  while the game runs conflicts with Minecraft's own writes and chunk reload.
- **49 Separate render and simulation distance**: Minecraft already provides
  both separately (`renderDistance` and `simulationDistance` in `options.txt`).
  The renderer does not touch either key. No mixed or duplicate renderer control
  was added.
- **51 Fast leaves and water**: Minecraft controls this with its graphics
  settings (`fancyGraphics` / graphics mode). The GL wrapper cannot tell leaf or
  water draws from other draws. No GL guessing was added.
- **52 Sky, cloud and star switches**: these are Minecraft graphics/resource
  pack features. The wrapper cannot identify sky or cloud draws, and there is
  no independent vanilla star switch. No draw skipping was added.
- **53 Mipmap, anisotropic, MSAA, FXAA**: mipmap and anisotropic values are sent
  by Minecraft (`options.txt` has `mipmapLevels` and `anisotropicFiltering`); the
  wrapper only passes texture calls through. MSAA is decided at EGL surface/
  config creation by the host, not by a renderer runtime toggle. FXAA has no
  shader or pass infrastructure in this wrapper (FSR1 is a separate upscaler);
  no fake toggle was added.
- **54 Shadow resolution and distance**: shadows are owned by shader packs
  (Iris/OptiFine), not by this renderer. The wrapper has no shadow framebuffer
  or resolution control.

### Changed files (category 5)

- `scratchpad/mg/MobileGlues-cpp/config/secco_opts.h/.cpp` (bit 17, target
  parsing, startup log), `egl/egl.cpp` (swap-path frame limiter).
- `repo/native/secco_opts.h/.cpp` (mirror of the native files).
- `repo/ZalithLauncher/.../game/renderer/config/RendererConfigSession.kt`,
  `ConfigurableRenderer.kt`, `ui/.../RendererConfigDialog.kt` (small save hook so
  a renderer can apply a preset), `renderers/SeccoRenderer.kt` (new settings and
  preset definitions), `res/values/strings.xml`, `res/values-tr/strings.xml`.
- `repo/SECCO_RENDERER.md` (this section).

## Category 6: tools and system (features 55-60)

Status: **frozen. No new feature or flag was added.**

The existing measurement layer (`seccoOptProf`, `seccoOptGpuTimer`, `mg_secco_get_prof()`)
is preserved unchanged. It stays the only source of performance data. No new
estimates, counters or UI toggles were added. Previous categories were not
changed.

| # | Feature | Status | Technical reason |
| --- | --- | --- | --- |
| 55 | GPU timer | Existing upload timer only; no scheduling change | GPU work scheduling belongs to Minecraft/Sodium and the driver; the wrapper cannot reorder app draws safely. The existing optional timer uses `GL_EXT_disjoint_timer_query` with non-blocking `GL_QUERY_RESULT_AVAILABLE_EXT` polling (no `glFinish`, no blocking wait) and times only buffer upload calls, not the whole frame. A frame-long `GL_TIME_ELAPSED_EXT` query was not added: it can nest with application timer queries and the existing upload timer, and would risk GL errors or change sync behavior. When the extension or entry points are missing (possible on Adreno 610), the existing timer reports no GPU time instead of estimating it. |
| 56 | CPU affinity | Not implemented | Android app processes run in a cgroup cpuset; `sched_setaffinity` can fail outside the allowed mask and SELinux policy restricts thread placement. The wrapper does not create the Minecraft render thread or builder threads, cannot identify them reliably for a safe rule, and must not pin the main game thread. No benefit can be shown without device measurement. |
| 57 | GPU frequency tracking | Not implemented | Adreno frequency nodes under `/sys/class/kgsl` are normally restricted by SELinux/permissions on modern Android and need root or a privileged helper. Reading inaccessible nodes is not allowed. No estimate or derived frequency is produced. |
| 58 | GPU load tracking | Not implemented | OpenGL ES exposes GPU elapsed time for tracked commands through timer queries, not a hardware utilization percentage. Android has no public API for Adreno GPU load. CPU frame time and the existing upload GPU time are kept as separate values and are never presented as GPU load. Unknown stays unknown. |
| 59 | CPU and GPU bottleneck analysis | Not implemented (raw profiler data only) | CPU frame interval, upload CPU time, sync wait and render/builder CPU time exist. Whole-frame GPU time is not available because the frame timer was not added for the safety reasons in 55. Without it, a GPU bottleneck cannot be separated from an unknown state, so no automatic classification is logged. The existing `[secco-prof]` fields remain for manual analysis. |
| 60 | Automatic performance optimization | Not implemented | Reliable bottleneck data (especially whole-frame GPU time) is not available on all target devices. Automatically changing renderer settings, resolution or frame limits without a measured reliable gain could add stutter and would risk overriding user choices. No auto-tuner, no hidden setting writes and no rollback system were added. |

Cost: none added. No extra GL queries, threads, sysfs reads or log lines were
added. The measurement system remains off by default through the existing
`seccoOptProf` / `seccoOptGpuTimer` switches.

New flags: none. Bits 0-17 stay as defined in `secco_opts.h`. No Kotlin or
string changes were needed.

## Category 7: Shader Manager and GPU (features 61-69)

Status: **frozen.** The existing upstream shader pack screen is replaced by a real
Shader Manager inside the version settings. No native code, no category 1-6 code
and no Sodium code was changed. No device test was run, so no compatibility or
performance result from hardware is claimed here.

### What is implemented (real)

- **Shader library**: lists ZIP shader packs in the instance `shaderpacks`
  directory. Shows file name, version parsed from the file name, file size,
  `pack.mcmeta` description, active/selected state and a static compatibility
  badge. Search, refresh, open to download and open detail are available.
  Previews are not shown: the launcher cannot render an Iris shader preview
  without starting the game, so no fake preview image is generated.
- **Import**: reads the selected URI, checks the ZIP (entry count, compressed and
  uncompressed size limits, unsafe paths, CRC of every entry, presence of a
  `shaders` directory), rejects duplicate file names and duplicate SHA-256
  content, then moves the original ZIP bytes unchanged into the instance
  `shaderpacks` directory. The source ZIP is never modified. The import result
  is reported for each file.
- **Enable / disable**: writes `config/iris.properties` of the instance
  (`shaderPack=<file name>`, `enableShaders=true/false`) and keeps all other
  Iris properties. Enabling requires a valid pack, an installed Iris mod (found
  by scanning enabled jars in `mods`) and a Fabric, Quilt or NeoForge loader.
  Disable sets `enableShaders=false` and keeps the selected pack.
- **Rename / delete**: rename validates the name, rejects an existing name,
  renames the pack ZIP, its Iris option file and updates `iris.properties` when
  that pack was selected. Delete asks for confirmation, deletes the pack and its
  option file, and clears the Iris selection when the deleted pack was active.
- **Shader settings**: parses the real Iris/OptiFine format from the ZIP:
  `#define` boolean and numeric options, `// [values]` value lists, `const int`
  options with value lists, the `sliders` list, `screen` order and `.lang`
  labels, value labels, prefixes, suffixes and comments. Booleans are shown as
  checkboxes, slider-listed options as sliders and remaining value-list options
  as choice lists. Values are saved to `shaderpacks/<pack>.txt` in the same Java
  Properties format Iris reads and writes. Reset removes the option file.
- **Profiles**: Performance, Balanced and Quality are mapped only from profiles
  that the pack itself defines (`profile.NAME = ...`), by profile name. Profiles
  that contain `!program.*` toggles or unknown options are not applied, to avoid
  partial or invented settings. Custom is the current option file and persists
  in the Iris option file. If the pack has no matching profile, that launcher
  profile stays disabled and a note is shown.
- **Static shader analysis**: counts source files/lines, texture samples, loops,
  branches and discard, expensive math calls and repeated call expressions
  (three or more times), and lists GLSL `#version` declarations from the pack
  source. It is read-only; shader source files are never rewritten.
- **Compatibility check**: checks ZIP integrity, `shaders` directory, Minecraft
  version, mod loader, Iris mod presence, required Iris features, GLSL version
  found in source, OpenGL requirement and runtime test. A pack with a clear
  failure is Incompatible. A valid pack with Iris and a supported loader is
  Unknown, or Partially Compatible when it requires GPU features that may not
  exist on GLES3 devices (compute shaders, SSBO, custom images, reversed
  culling). **Compatible is never returned**, because no real in-game test runs
  in this check.
- **Instance isolation**: each version uses its own game directory from
  `Version.getGameDir()`, so its `shaderpacks` directory and
  `config/iris.properties` do not mix with other versions.
- **Adreno 610**: no extra framebuffer, texture, GL context, extension request or
  GPU memory allocation is added. No Vulkan support is claimed or used. The
  compatibility check warns on compute/SSBO/custom image requirements instead of
  forcing them.

### Not implemented and why

- **Iris pipeline integration**: Iris is a Fabric/Quilt/NeoForge mod that runs
  inside Minecraft. This launcher cannot load JSON/GLSL shader packs into the
  renderer by itself. The real integration is the existing Iris mod in the
  instance; the Shader Manager writes the same files Iris reads. There is no
  fake compatibility layer and no fake pipeline.
- **Adaptive Quality**: the launcher process cannot observe the Minecraft FPS
  while the game runs in its separate Java process. Changing Iris shader
  options while the game runs would require an in-game mod/control channel and
  a real shader reload. No background FPS guess, no fake toggle and no automatic
  option change were added.
- **Shader cache (new cache layer)**: shader compilation happens in Minecraft,
  Iris and the renderer. Secco Renderer already has the renderer GLSL cache
  setting `maxGlslCacheSize`; the Shader Manager shows this read-only and does
  not add a second compiled program cache. Cache invalidation on pack changes is
  handled by Iris/renderer when the pack is reloaded.
- **Shader source auto-optimization**: only static analysis is done. Source
  files are not changed.

### Supported environment

- Minecraft versions: whatever the installed Iris build supports. The launcher
  reads and displays the instance version, but does not hardcode an Iris version
  list; the runtime test item stays Unknown.
- Loaders: Fabric, Quilt, NeoForge. Iris mod is required for enable/disable.
- OpenGL ES: no new requirement is added by the launcher. Shader packs still run
  through MobileGlues/Secco Renderer; packs requiring compute shaders, SSBO or
  custom images are marked as risky for GLES3/Adreno 610.

### Changed files (category 7)

- `repo/ZalithLauncher/.../game/shader/ShaderPackModels.kt` (new)
- `repo/ZalithLauncher/.../game/shader/ShaderPackParser.kt` (new)
- `repo/ZalithLauncher/.../game/shader/ShaderCompatibility.kt` (new)
- `repo/ZalithLauncher/.../game/shader/ShaderPackManager.kt` (new)
- `repo/ZalithLauncher/.../ui/screens/content/versions/ShadersManagerScreen.kt`
  (replaced with the Shader Manager screen)
- `repo/ZalithLauncher/.../ui/screens/NormalNavKey.kt`,
  `ui/screens/content/VersionSettingsScreen.kt` (menu title uses Shader Manager)
- `repo/ZalithLauncher/src/main/res/values/strings.xml` and
  `values-tr/strings.xml` (EN/TR Shader Manager strings)
- `repo/SECCO_RENDERER.md` (this section)

## Category 8: memory management (features 70-75)

Status: **frozen.** All new flags default to OFF. Category 1-7 behavior and
Sodium are not changed. No device test or benchmark was run in this phase, so no
FPS or memory saving is claimed here. The renderer core is native C++: the
render path does not hold transient render data on the JVM heap.

### Existing memory architecture (reviewed before changes)

- Native renderer: all GL state and resource bookkeeping is native C++. Buffer,
texture and framebuffer tables are per-share-group/per-context C++ tables in
`gl/buffer.cpp`, `gl/texture.cpp`, `gl/framebuffer.cpp`.
- Transient CPU data: upload/readback conversion uses a per-thread
`std::vector<uint8_t>` scratch in `gl/transfer.cpp`; index rebasing uses
per-thread `std::vector` buffers in `gl/drawing.cpp`, `gl/multidraw.cpp` and
`gl/restart.cpp`; framebuffer draw-buffer lists and the transfer readback row
buffer were allocated per call.
- GPU buffers/textures: application objects are created/deleted only by the
application through GL calls. The renderer also owns a few internal scratch GL
buffers (multi-draw ring, restart/base-vertex scratch, etc.). The category 1
ring is a 3-slice, 3 x 256 KiB GL buffer with non-blocking fence checks.
- GLSL cache: `gl/glsl/cache.cpp` keeps a size-bounded cache controlled by
`maxGlslCacheSize`.
- No public Android or OpenGL ES query returns total GPU VRAM. Available real
information is GL limits such as `GL_MAX_TEXTURE_SIZE`; system RAM readings in
the launcher are RAM, not VRAM. No VRAM number is fabricated.

### New flags (config.json keys, `SECCO_OPTS` bits, defaults OFF)

- `seccoOptMemPool` (bit 18, `262144`) — native size-class slab allocator for
  fixed-size renderer records. Applied to `TextureObject` allocation/free.
- `seccoOptZeroAlloc` (bit 19, `524288`) — reuse per-thread buffers in three
  render-path call sites instead of allocating a local vector per call.
- `seccoOptMemClean` (bit 20, `1048576`) — safe idle trim of empty native slabs
  at the frame boundary.
- `seccoOptMemBudget` (bit 21, `2097152`) — track a GPU allocation estimate and
  apply a soft budget.
- `seccoMemBudgetMb` — soft budget in MB for the budget flag (default 256,
  clamped 32-8192 in native). Env override: `SECCO_MEM_BUDGET_MB`.

New export `mg_secco_get_memory()` returns a JSON with slab stats, trim stats,
tracked allocation estimates, budget and pressure counters.

### Per-feature status

| # | Feature | Status | What was done / why not |
| --- | --- | --- | --- |
| 70 | Off-heap / native memory | Partly implemented | Native memory is managed through `gl/secco_mem.cpp`: a native slab/large-block allocator with explicit ownership, header magic, double-free and invalid-free checks, and a tracked native path. Transient upload/readback scratch is already native. The render path never used JVM heap for render data, so there was no JVM heap allocation to move; the launcher only passes settings. |
| 71 | Slab allocator | Implemented (flag) | Real size-class slab allocator (64 B to 8 KiB classes, 64 KiB slabs, per-slab free lists, mutex-protected, 16-byte alignment, 16-byte header, large blocks fall back to a tracked native allocation). Applied to `TextureObject` records. Counters expose slab bytes, used bytes, fragmentation (slab - used block bytes), hits/misses, large allocations and frees. No existing allocator is replaced: when the flag is off, `secco_mem_alloc/free` use malloc/free. |
| 72 | Arena defrag | Not implemented | Defragmenting live GPU buffers is unsafe in a GL wrapper: GL commands are asynchronous, the renderer does not know which buffers are referenced by in-flight draws or later application draws, and moving contents would invalidate GPU objects/app semantics. A defrag pass would need blocking sync (`glFinish` or readback) and could stall frames on Adreno 610. The frozen category 1 ring already uses non-blocking fences and falls back instead of overwriting in-flight slices. No sync or compaction was added. |
| 73 | Zero-allocation render loop | Partly implemented (flag) | When `seccoOptZeroAlloc` is on, three per-call allocations are replaced by reusable per-thread buffers: `gl/framebuffer.cpp` draw-buffer lists, `gl/transfer.cpp` readback row buffer and `gl/multidraw.cpp` compute-path work arrays. Capacity is kept per thread. Remaining allocations still exist (shader/program setup, GLSL cache strings, scratch growth on a larger upload, GL name table growth), so this is reported as partial, not as a fully allocation-free render loop. Allocation sites were found by static review; no device profiler run was made. |
| 74 | Release unused texture / mesh | Partly implemented (flag) | Only renderer-owned native memory is released: at the frame boundary, `seccoOptMemClean` frees empty slab memory with no live blocks. Application texture and buffer objects are never deleted or LRU-evicted, because GL names are owned by the application and the wrapper cannot prove an object is unused; the driver frees them on `glDelete*`. Context reset still drops context-owned state as before. No fake LRU was added. |
| 75 | VRAM-based memory budget | Partly implemented (flag) | Real tracked allocation estimate: buffer bytes are exact from `glBufferData`/`glBufferStorage` sizes (minus deletes); texture bytes are format-based estimates from `glTexImage2D/3D` and `glTexStorage2D/3D` (unknown formats are not counted, mipmap/copy paths are not fully counted). `seccoOptMemBudget` compares the tracked total with `seccoMemBudgetMb` at the frame boundary, logs a warning on crossing and trims safe native slabs. It does not claim real VRAM and never deletes application GPU resources. Renderbuffer allocations are not tracked. |

### Memory, thread and lifecycle audit

- Ownership: `secco_mem_alloc` returns blocks that are only handed back with
  `secco_mem_free`; `TextureObject` uses placement new and an explicit destructor
  call before free. Slab headers store the slab pointer and class index.
  Double-free is detected by header magic; invalid pointers are ignored and
  counted, not freed.
- Thread safety: slab structures and free lists are protected by one mutex;
  counters and tracked byte totals are atomics. Per-thread reusable vectors are
  `thread_local` (same model as the existing state tables). No lock is held while
  calling GL; `secco_mem_frame_end` only touches native slab metadata.
- Lifecycle: `secco_mem_frame_end` runs after a presented frame and only frees
  slabs whose live block count is zero; live blocks keep their slab. On context
  reset the existing context tables are dropped as before; no new GL object is
  created by category 8. No application GL object is ever deleted by these paths.
- Residual risks: double-free detection works while the slab is still allocated;
  after an explicit idle trim, freeing an already-freed pointer is the same
  undefined use as with malloc/free, so call sites must free exactly once. The
  tracked texture size is an estimate, not exact driver memory. Tracked buffer and
  texture totals are global across contexts and rely on matching delete calls.

### Changed files (category 8)

- `scratchpad/mg/MobileGlues-cpp/gl/secco_mem.h`, `gl/secco_mem.cpp` (new)
- `scratchpad/mg/MobileGlues-cpp/config/secco_opts.h/.cpp` (bits 18-21, key
  parsing, startup log)
- `scratchpad/mg/MobileGlues-cpp/gl/texture.h/.cpp` (slab-backed TextureObject
  lifecycle, tracked texture allocation estimate)
- `scratchpad/mg/MobileGlues-cpp/gl/buffer.cpp` (tracked buffer size deltas)
- `scratchpad/mg/MobileGlues-cpp/gl/framebuffer.cpp`, `gl/transfer.cpp`,
  `gl/multidraw.cpp` (flag-gated reusable per-thread buffers)
- `scratchpad/mg/MobileGlues-cpp/egl/egl.cpp` (frame-boundary memory hook)
- `scratchpad/mg/MobileGlues-cpp/CMakeLists.txt` (add `gl/secco_mem.cpp`)
- `repo/native/secco_mem.h/.cpp`, `repo/native/secco_opts.h/.cpp` (mirror)
- `repo/ZalithLauncher/.../game/renderer/renderers/SeccoRenderer.kt` (new
  settings switch/entries; presets unchanged)
- `repo/ZalithLauncher/src/main/res/values/strings.xml`, `values-tr/strings.xml`
  (EN/TR strings)
- `repo/SECCO_RENDERER.md` (this section)

## Category 9: light system (features 76-80)

Status: **frozen. No feature implemented. No new flag, setting or string.**

### Findings before any change

- The renderer is a GL wrapper. It receives only generic GL calls: buffer
  uploads, texture uploads (`glTexImage*`/`glTexSubImage2D`), shader/program
  setup and draw calls. There is no lightmap, sky-light, block-light or smooth
  lighting identifier in the native source (`gl/`, `egl/`, `config/`).
- Minecraft lighting runs inside Minecraft/Sodium in the game JVM. The light
  engine updates block and sky light arrays, the chunk mesher bakes light and
  smooth lighting into vertex data, and Minecraft uploads a lightmap texture
  through normal GL texture calls. The wrapper sees none of the world data,
  light arrays, camera position, chunk distance or mesh-layer identity.
- The Sodium source is not part of this project and must not be changed. There
  is no Minecraft mod/control channel in the launcher.
- Existing generic optimizations already cover some upload cost without knowing
  what the data is: category 2 `seccoOptTexRedundant` skips a repeated identical
  `glTexSubImage2D`, category 3 `seccoOptUploadBudget` defers excess buffer
  uploads, and category 1 state/FBO/buffer skips reduce repeated GL state calls.
  These stay unchanged and frozen.

### Per-feature status

| # | Feature | Status | Technical reason |
| --- | --- | --- | --- |
| 76 | Async light calculation | Not implementable in wrapper | The light work is Minecraft/Sodium CPU work on world/chunk data. The wrapper has no light job, no world data and no chunk lifecycle. Moving GL calls to another thread is invalid because an EGL context is current on one thread at a time. No thread or async path was added. |
| 77 | Batch light update | Not implementable in wrapper | Light updates are world/light-engine arrays; the wrapper only sees generic buffer and texture uploads with no way to tell a light update from other uploads. Batching by size or call pattern would be a guess and could reorder or delay visible data. Sequence and visuals are kept unchanged. |
| 78 | Simple sky light propagation | Not implementable in wrapper | Sky light propagation needs block/world data and the Minecraft light engine. Re-implementing it at GL level is impossible without changing Minecraft/Sodium. Guessing would cause wrong light or dark chunks. Not done. |
| 79 | Smooth lighting near only | Not implementable in wrapper | Smooth lighting is a Minecraft/Sodium mesher setting applied while building chunk meshes, not a GL state. The wrapper has no camera/chunk distance. A distance rule needs an in-game mod/control channel. No fake setting was added. |
| 80 | Small lightmap texture | Not safe / not implementable in wrapper | The lightmap texture is created and sized by Minecraft; shader UVs and filtering assume its layout. Shrinking an intercepted texture would change texel positions and filtering and can break light lookups. The wrapper cannot safely identify or resize it, and the memory saving is negligible. Not done. |

### Cost and safety

No code path was added. No extra thread, GL call, texture allocation, shader
change or frame sync exists. Visual behavior, category 1-8 code and Sodium are
unchanged. No device measurement was run; no FPS change is claimed.

### Changed files (category 9)

- `repo/SECCO_RENDERER.md` (this section only)

## Category 10: physics and simulation (features 81-86)

Status: **frozen. No feature implemented. No new flag, setting or string.**

### Findings before any change

- Secco Renderer is a native GL/EGL wrapper (`libseccoglues.so`). It receives
  only generic GL/EGL calls: buffer/texture uploads, state changes, shader
  setup and draw calls. It has no access to the Minecraft world, entities,
  blocks, chunk sections, tick scheduler or item entities.
- Minecraft physics, entity ticks, collision checks, block/redstone updates,
  fluid ticks, world time and item merging run in Minecraft's Java code on the
  game JVM. The launcher starts that JVM with `mio.Wrapper` and the Minecraft
  main class and passes JVM arguments. It does not inject a gameplay mod and
  has no control channel into Minecraft classes. The only `-javaagent` entries
  are for account authentication, Cacio and MioLib patching; none exposes
  simulation hooks.
- Sodium is not part of this repository and is not changed. No Minecraft,
  Fabric or mod source exists in the project.
- The native source has no entity, collision, redstone, fluid, tick or physics
  code path. A GL-level "simulation" would be a guess, and per the project
  rules it is not faked.
- A real implementation needs a separate Minecraft Fabric mod that runs inside
  the game JVM with access to the game's own classes and lifecycle. It is
  proposed below as architecture only. No mod project was created and the
  launcher architecture was not changed.

### Per-feature status

| # | Feature | Status | Technical reason |
| --- | --- | --- | --- |
| 81 | Distance-based entity tick reduction | Not implementable in wrapper | Entity ticks are scheduled and run by Minecraft's level/entity tick code (`Entity.tick`, level entity iteration) in the game JVM. A GL wrapper cannot see entities or their distance, and must not emulate game logic. Skipping any tick would also change mob AI, movement, attacks, animation and interaction, and would desync with multiplayer server authority. No hook exists in the launcher to do this safely. |
| 82 | Sleep far entities | Not implementable in wrapper | Entity simulation and entity rendering are separate: rendering can skip a draw, but simulation still runs in Minecraft. The wrapper cannot identify entity draws or positions, so it cannot safely separate them, and it must not stop simulation through GL calls. Freezing entity state would break behavior, physics and server sync. |
| 83 | Spatial hash for collision | Not implementable in wrapper | Collision is tested inside Minecraft using its own block and entity storage (`Level.getBlockState`, box/entity queries). A spatial hash needs ownership of that world data and its update lifecycle. The wrapper has no world data and no lifecycle access. Adding a second structure from GL calls is impossible; changing Minecraft's collision code needs an in-game mod. |
| 84 | Limit redstone / block updates | Not implementable in wrapper | Block ticks and redstone updates are scheduled and ordered by Minecraft's tick system. Order, timing and count are game rules; delaying, merging or dropping updates changes mechanics, automatic farms and multiplayer consistency. The wrapper sees no block updates and has no safe optimization point. Not implemented. |
| 85 | Batch water and lava flow | Not implementable in wrapper | Fluid ticks and flow order are simulated by Minecraft for each fluid block and depend on neighbors and scheduled ticks. GL texture/buffer uploads are not fluid simulation; batching them does not change fluid logic. The wrapper cannot identify fluid updates or safely group them, so no fake batch system was added. |
| 86 | Item stack merge | Not implementable in wrapper | Item merging is Minecraft's entity merge logic with its own distance and item-type rules and server authority. Doing it in the wrapper is impossible (no item entities are visible), and any extra merge code could cause item loss, wrong counts, mixed types or multiplayer mismatch. Needs in-game mod integration. |

### Proposed architecture for a future category (not started)

A real implementation would be a separate Fabric mod project (a new project,
not started here) that:

1. Runs inside Minecraft on the game JVM and uses Mixins or Fabric API hooks at
   well-defined points: level entity tick, block/fluid tick scheduling,
   collision queries and item entity tick/merge.
2. Exposes its own config (file and/or screen). The launcher would only pass
   configuration, not simulate behavior.
3. Keeps every optimization default off, independent and validated. It must
   preserve tick order, server authority and multiplayer behavior. Rules that
   change simulation results (81, 82, 84, 85, 86) would remain risky and need
   explicit limits; collision spatial hashing (83) is the most realistic
   candidate because it can be a read-only acceleration with the same results.
4. Is distributed as a normal user-installed mod. The launcher must not inject
   it silently, and the existing launcher architecture stays unchanged.

### Cost and safety

No code path was added. No extra thread, GL call, mixin, agent or game rule
change exists. Game mechanics, multiplayer behavior and visuals are untouched.
Category 1-9 code and Sodium are unchanged. No device benchmark was run; no FPS
change is claimed.

### Changed files (category 10)

- `repo/SECCO_RENDERER.md` (this section only)

## Category 11: network and I/O (features 87-91)

Status: **frozen. No feature implemented. No new flag, setting or string.**

### Findings before any change

- Secco Renderer is a native GL/EGL wrapper (`libseccoglues.so`). It receives
  only GL/EGL calls. It has no socket, Netty pipeline, packet parser, chunk
  decode queue, resource reload manager, world save executor or region file
  access. No such code path exists in `gl/`, `egl/` or `config/`.
- Minecraft's network protocol, packet compression, chunk packet decoding,
  resource reload, world saving and region file I/O run in Minecraft's Java code
  on the game JVM. The launcher starts that JVM and manages files on disk before
  launch (mods, resource packs, saves, backups, downloads). That is launcher
  file management, not control of the game's runtime network or file system.
- The launcher has no control channel into Minecraft classes and does not inject
  a gameplay mod. The only `-javaagent` entries are for account authentication,
  Cacio and MioLib patching. None exposes network, resource reload, save or
  region I/O hooks.
- Sodium is not part of this repository and is not changed. No Minecraft or mod
  source exists in the project.
- The launcher's `ResourcePackUtils`, `SaveUtils` and `WorldBackup` operate on
  files outside the running game. Changing them cannot make Minecraft load
  resource packs or save worlds asynchronously, and moving them to another
  thread would not change in-game behavior.
- A real implementation needs a separate Minecraft Fabric mod that runs inside
  the game JVM and hooks the game's own classes. No mod project was created and
  the launcher architecture was not changed.

### Per-feature status

| # | Feature | Status | Technical reason |
| --- | --- | --- | --- |
| 87 | Packet compression and batching | Architecturally not implementable | Packet encode/decode, compression and Netty flushing run inside Minecraft's network layer. The GL wrapper sees no packets and no socket. Changing compression or batching outside the protocol would break server compatibility. No hook exists in the launcher. |
| 88 | Decode chunk packets on a separate thread | Architecturally not implementable | Chunk packet decode, Netty event loops, the network thread and the game thread have their own ordering and thread ownership. Moving decode to another thread needs control of Minecraft/Netty classes and must preserve packet order and game-thread handoff. The wrapper and launcher have no access to that pipeline; moving work without proof of thread safety would risk corruption and desync. |
| 89 | Async resource pack loading | Architecturally not implementable | Resource reload, pack parsing and texture preparation run in Minecraft's reload system with a strict phase order (load, prepare, apply on the render thread). The launcher only manages pack files before launch. It cannot change in-game reload order; doing so would need in-game hooks and could break atlas/stitch state. |
| 90 | Background world saving | Architecturally not implementable | World saving reads chunk and level data under Minecraft's own threading and writes region files. The launcher does not own the running save executor and has no access to live chunk data. Changing save timing or moving writes outside the game risks data loss, partial writes or corrupt worlds. Existing Minecraft saving is not modified. |
| 91 | Memory-map region files | Architecturally not implementable | Region file read/write and locking belong to Minecraft (and its region file implementation). The native GL layer has no access to region files, world paths or file locks. Mapping files from outside the game would conflict with the game's own writes and cache, with corruption risk, and cannot speed up the game's I/O path. |

### Cost and safety

No code path was added. No extra thread, GL call, mixin, agent, socket, file
mapping or game rule change exists. Network protocol, multiplayer
compatibility, world data integrity, resource reload order and visuals are
untouched. Category 1-10 code and Sodium are unchanged. No device benchmark was
run; no FPS change is claimed.

### Changed files (category 11)

- `repo/SECCO_RENDERER.md` (this section only)

## Category 12: launcher integration (features 92-98)

Status: **frozen.** Category 1-11 and Sodium are unchanged. No native code,
flag, thread or benchmark was added. Only one small, safe launcher diagnostic
warning (98) was added. No FPS or RAM gain is claimed.

### Findings before any change

- Secco Launcher already has real device detection and a rule based performance
  plan: `SeccoHardware` reads GPU/GL/EGL/RAM data from the device, and
  `PerformanceTuner` maps it to renderer, Minecraft Java heap, resolution
  scale, sustained performance and refresh rate. `PerformanceModeDialog` and
  `SeccoPerformanceScreen` show the plan and apply it after user confirmation.
- Category 5 already provides Secco Renderer presets (Potato, Low, Balanced,
  High, Ultra) in the renderer config dialog. The dialog is reachable from the
  version config and renderer settings.
- `CrashAnalyzer` and `CrashAnalyzerDialog` already read the instance
  `latest.log` and the newest crash report on the device and show findings
  inside the launcher. Nothing is uploaded.
- The native profiler (`seccoOptProf`) writes `[secco-prof]` frames to Android
  logcat only. An Android app cannot read logcat without a privileged
  permission, and the profiler is in frozen category 1-6 code. The launcher
  cannot receive stutter profiler lines safely.
- The launcher and game run in the app process. Android controls process
  priority and oom adjustment; an app cannot raise its own process priority
  without root or a privileged system API. A foreground service already exists
  for the running game.
- Shader programs and Sodium chunk meshes are compiled/built inside Minecraft
  with the real GPU context and cache keys. The launcher cannot pre-create valid
  cache entries.

### Per-feature status

| # | Feature | Status | What was done / why not |
| --- | --- | --- | --- |
| 92 | GPU-based automatic JVM/game arguments | Partly implemented (existing code) | Existing `SeccoHardware` + `PerformanceTuner` + `PerformanceModeDialog`/`SeccoPerformanceScreen` detect the GPU and derive renderer, Minecraft heap (`-Xmx`), resolution scale, sustained performance and refresh rate, which become launch/JVM arguments. The user must confirm the plan. No arbitrary JVM flags (GC, JIT) are written automatically, because Category 6 has no reliable whole-frame GPU data and silent changes could add stutter. No new code in this category. |
| 93 | Preset selection from launcher | Implemented (existing code) | Category 5 presets (Potato -> Ultra) are already selectable in the Secco Renderer config dialog, reachable from the version config and renderer settings. A preset applies only existing Secco settings; a later manual change marks it Custom. No duplicate selector was added. |
| 94 | Shader/mesh cache prewarm | Architecturally not implementable | Compiled GLSL programs belong to the renderer/game and depend on the real GPU context and driver; Sodium mesh cache format belongs to Sodium (must not be changed). The launcher cannot compile or generate valid cache entries without the running game. Creating empty folders or fake cache files was not done. |
| 95 | Startup benchmark automatic tuning | Architecturally not implementable | A startup benchmark needs the running game's real frame times and a safe way to change and roll back settings without overriding the user. The launcher has no control channel into the running game, and Category 6 found no reliable whole-frame GPU metric. No benchmark or auto-tuner was added. |
| 96 | Crash/stutter report to launcher | Partly implemented (existing code) | Crash logs and crash reports are already read and explained inside the launcher by `CrashAnalyzer`/`CrashAnalyzerDialog`. Stutter report is not available: the native profiler logs to logcat only, apps cannot read logcat, and the profiler code is frozen. No upload or telemetry was added. |
| 97 | Process priority raise | Architecturally not implementable | Android assigns process priority and oom adjustment from app state and cgroups. An app cannot raise its own process priority without root or a privileged API, and the game runs in the app process. A foreground service for the game already exists. No native `setpriority`/`oom_adj` write was added. |
| 98 | Background app warning | Partly implemented (new) | `SeccoHardware` now reads `PowerManager.isPowerSaveMode` and, on Android 9+, `ActivityManager.isBackgroundRestricted`. `SeccoPerformanceScreen` and `PerformanceModeDialog` show a warning when battery saver is on or background activity is restricted. The existing RAM pressure warning still tells the user to close background apps. Android does not allow listing other apps' processes, so no fake background app list was added. |

### Thread, privacy and data safety

- The new warning fields are read during the existing hardware scan on
  `Dispatchers.Default`; no new thread is created.
- Android system getters are read-only and return a boolean. No setting is
  changed, no background app is killed, no file is written and nothing is sent
  off the device.
- UI warnings are plain Compose text driven by report fields; no game process,
  renderer state or category 1-11 path is touched.

### Changed files (category 12)

- `repo/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/game/secco/SeccoHardware.kt`
  (power saver and background restriction fields, read-only system checks)
- `repo/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/ui/screens/content/settings/SeccoPerformanceScreen.kt`
  (show the two warnings)
- `repo/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/ui/components/PerformanceModeDialog.kt`
  (show the two warnings)
- `repo/ZalithLauncher/src/main/res/values/secco_engine.xml`,
  `values-tr/secco_engine.xml` (EN/TR warning strings)
- `repo/SECCO_RENDERER.md` (this section)

## Category 13: user experience (features 99-104)

Status: **frozen.** Category 1-12 behavior and Sodium are unchanged. No native
code, flag or thread was added. One small launcher shortcut (103) was added.
No device test or benchmark was run; no FPS or RAM gain is claimed.

### Findings before any change

- Renderer settings are stored per renderer in the global store, with optional
  per-version overrides, and are written into the renderer config at game
  launch. They do not change a running game.
- Category 5 already provides real Secco Renderer presets (Potato, Low,
  Balanced, High, Ultra) in the renderer config dialog. Category 12 and earlier
  launcher work already show real performance warnings: RAM pressure, battery
  saver, background restriction and unsupported renderer warnings.
- The launcher has no control channel into the running game: it cannot watch
  in-game FPS, switch settings live, know which world/server the player joins
  after startup, or run an in-game benchmark. The native profiler writes to
  logcat only and is in frozen code.

### Per-feature status

| # | Feature | Status | What was done / why not |
| --- | --- | --- | --- |
| 99 | Live settings preview | Architecturally not implementable | The launcher cannot render the Minecraft scene or apply renderer settings to a running game. Renderer settings are read at launch; a live preview needs an in-game control channel or mod. Showing a fake preview was not done. |
| 100 | Estimated FPS gain per setting | Architecturally not implementable | A per-setting FPS estimate needs real device measurements for each setting and game scene. No benchmark was run and Category 6 found no reliable whole-frame GPU metric. Showing invented numbers was not done. |
| 101 | Per-world/server profile | Architecturally not implementable | The launcher only knows the version and optional quick-play target before launch. The world/server is chosen or joined inside Minecraft, and switching renderer config per world/server at runtime needs game hooks. Global and per-version renderer settings already exist and stay unchanged. No fake per-world profiles were added. |
| 102 | Performance warnings | Implemented (existing code) | Existing warnings already cover RAM pressure, battery saver, background activity restriction and unsupported renderer cases. No duplicate warning was added. |
| 103 | Preset change shortcut | Partly implemented (new) | `SeccoPerformanceScreen` now has a "Secco preset shortcut" card with chips for the existing Category 5 presets. Each chip uses the existing `RendererConfigSession` + `SeccoRenderer.onConfigValueChanged` path and writes to the global renderer store, so preset definitions and behavior are not duplicated. Version-specific overrides still win and the change takes effect at the next game launch; full per-version editing stays in the renderer dialog. |
| 104 | Benchmark mode | Architecturally not implementable | An in-game benchmark needs real frame times, repeatable scenes and a safe way to start/stop inside Minecraft. The launcher has no game hook and the profiler is logcat only and frozen. No fake benchmark counter was added. |

### Thread, data and Android 14 safety

- The preset shortcut runs its store read/write on `Dispatchers.IO`; the UI
  updates on the main thread after the call returns. No new thread is created.
- It uses the same MMKV store and `RendererConfigSession` path as the renderer
  config dialog. Invalid values fall back to Custom/0; failures show a toast.
- No running game process, renderer state, native path or category 1-12 setting
  is changed. No file, permission or Android 14 foreground/background rule is
  touched. No device benchmark was run.

### Changed files (category 13)

- `repo/ZalithLauncher/src/main/java/com/movtery/zalithlauncher/ui/screens/content/settings/SeccoPerformanceScreen.kt`
  (preset shortcut card and global preset helper)
- `repo/ZalithLauncher/src/main/res/values/secco_engine.xml`,
  `values-tr/secco_engine.xml` (EN/TR shortcut strings)
- `repo/SECCO_RENDERER.md` (this section)

## Categories 14-35: remaining features (105-290)

Status: **frozen. No new code, flag, setting, thread or native function was
added.** Categories 1-13 and Sodium are unchanged. Every item was reviewed
against the current seam: a native GL/EGL wrapper and an Android launcher with
no control channel into the Minecraft JVM or Sodium. Items that need world
data, game classes, a different graphics API or desktop/GPU hardware are not
faked. No device test or benchmark was run and no FPS or RAM gain is claimed.

Status key: **Existing** = already in the current code; **Partial** = only an
existing smaller part is present; **Not implementable** = needs game/Sodium,
Vulkan/desktop or hardware/API that GLES/Adreno 610 does not provide.

### Category 14: advanced techniques (105-110)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 105 | Temporal upscaling | Partial | Spatial FSR1 is an existing renderer option. Temporal upscaling needs motion vectors and history in the game/shader pipeline; the wrapper has neither. |
| 106 | Foveated rendering | Not implementable | Needs eye tracking and a Vulkan/XR pipeline. Not available on Android GLES. |
| 107 | Async compute | Not implementable | Needs compute queues and Vulkan; GLES/Adreno 610 has no safe async compute path in this wrapper. |
| 108 | GPU chunk meshing | Not implementable | Mesh generation belongs to Sodium/Minecraft. Sodium must not be changed. |
| 109 | One-frame-late occlusion query | Not implementable | The wrapper has no object bounds, camera or chunk identity to test. GL occlusion queries could be issued per draw, but without stable object ids and bounds the result cannot be reused safely and risks dropping visible geometry. |
| 110 | Frame prediction pacing | Not implementable | Needs game frame timing and a safe swap schedule; Category 5 limiter is frozen and no new pacing data exists. |

### Category 15: advanced culling (111-120)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 111 | Portal visibility | Not implementable | Needs world/portal geometry and camera data owned by Minecraft. |
| 112 | Software occlusion rasterizer | Not implementable | Needs scene geometry and bounds not passed to GL. |
| 113 | Hot/cold chunk split | Not implementable | Needs chunk identity and camera distance from Sodium. |
| 114 | Keep back chunks, skip drawing | Not implementable | The wrapper cannot identify which draw is a chunk or its world position. |
| 115 | Reuse visibility when camera is still | Not implementable | Needs camera state and object bounds; GL calls carry neither. The wrapper can track view/projection matrix changes, but without a draw-skip system and bounds this cannot become real culling. |
| 116 | 8x8x8 sub-chunk frustum culling | Not implementable | Sub-chunk bounds belong to the chunk mesher/renderer. |
| 117 | Skip sky pass in closed sections | Not implementable | Needs section sky/heightmap data from the world. |
| 118 | Shorter distance in water/lava | Not implementable | Needs camera fluid state and per-draw distance. |
| 119 | Tight AABB test | Not implementable | Per-object bounds are not available at GL level. |
| 120 | Index buffer only for visible faces | Not implementable | Face visibility is decided by the Sodium mesher. |

### Category 16: advanced mesh optimization (121-130)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 121 | Index-buffer quads | Existing | Sodium already submits indexed quads; wrapper does not change mesh layout. |
| 122 | Triangle strip / primitive restart | Not implementable | Index format belongs to Sodium; changing it breaks chunk meshes. |
| 123 | Vertex cache optimization (meshopt) | Not implementable | Requires rebuilding index order in the mesher; Sodium must not change. |
| 124 | Mesh quantization | Not implementable | Vertex format belongs to Sodium and shader inputs. |
| 125 | UV from atlas ID in shader | Not implementable | Mesher and shader contract belong to Sodium/Iris. |
| 126 | Plant/flower instancing | Not implementable | Needs block identity and instance data from the mesher. |
| 127 | Mesh sharing for repeated sections | Not implementable | Needs chunk data and a mesh equality system in Sodium. |
| 128 | Ultra-simple mesh for flat areas | Not implementable | Needs block/world data. |
| 129 | Two-stage mesh (coarse then fine) | Not implementable | Needs mesher job control and extra geometry. |
| 130 | Mesh dedup | Not implementable | Needs chunk mesh data and ownership; not visible in GL calls. |

### Category 17: world generation (131-138)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 131 | SIMD noise | Not implementable | World generation runs in Minecraft; no access and no mod. |
| 132 | Low-res noise + interpolation | Not implementable | Changes world generation results; forbidden and not visible to wrapper. |
| 133 | Biome map cache | Not implementable | Biome data belongs to the game. |
| 134 | Delay structures/caves | Not implementable | Changes world generation and game mechanics. |
| 135 | Lower generation thread priority | Not implementable | The wrapper/launcher does not own Minecraft worker threads. |
| 136 | Precomputed noise tables | Not implementable | World generation code is not in this project. |
| 137 | Heightmap first, detail later | Not implementable | Needs world generation pipeline control. |
| 138 | GPU world generation | Not implementable | Needs world generation hooks and compute; not available in wrapper. |

### Category 18: timing and threads (139-147)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 139 | Work-stealing job system | Not implementable | The game/Sodium owns its job system; wrapper sees only GL calls. |
| 140 | Thread affinity P/E cores | Not implementable | Category 6 found Android cpuset/SELinux limits and no safe thread ownership. |
| 141 | Separate priority queues | Not implementable | Needs control of mesh/light/I/O jobs in Minecraft/Sodium. |
| 142 | Frame budget scheduler | Not implementable | Needs game frame work; wrapper only sees already-issued GL calls. |
| 143 | Main thread block watchdog | Not implementable | Launcher cannot inspect the game's main thread safely. |
| 144 | Lock-free queues | Not implementable | No game job queue exists in the wrapper. |
| 145 | Double-buffered game state | Not implementable | Game state belongs to Minecraft; wrapper has no access. |
| 146 | Low-tick interpolation | Not implementable | Changes simulation/rendering sync in the game; forbidden. |
| 147 | Render independent of simulation | Not implementable | Owned by Minecraft/Sodium frame loop. |

### Category 19: textures and materials (148-155)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 148 | Precompute and cache mipmaps | Not implementable | Minecraft/pre-existing GL calls create mipmaps per texture; wrapper cannot safely cache app textures across changes. |
| 149 | Texture streaming | Not implementable | Needs world/resource manager and texture priority data owned by Minecraft. A GL-level alternative (defer large texture uploads under the existing upload budget) is possible but is upload pacing, not true streaming. |
| 150 | Sparse/virtual texture | Not implementable | Requires sparse texture API absent on GLES/Adreno 610. |
| 151 | Compute-pass texture animation | Not implementable | Texture animation is owned by Minecraft/resource packs and GLES compute is not guaranteed. |
| 152 | Shrink large resource textures | Not implementable | Changes resource-pack visuals and violates visual accuracy. |
| 153 | Normal/specular only on high quality | Not implementable | Resource loading is inside Minecraft/resource packs. |
| 154 | Bake block models at startup | Not implementable | Model baking is Minecraft's job. |
| 155 | Atlas size by quality | Not implementable | Atlas creation belongs to Minecraft's texture stitch. |

### Category 20: sky, weather, effects (156-165)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 156 | Bake sky to texture | Not implementable | Sky rendering and shaders belong to Minecraft/Iris. |
| 157 | Low-vertex clouds | Not implementable | Cloud geometry is generated by Minecraft. |
| 158 | Instanced rain/snow | Not implementable | Weather rendering belongs to the game and shaders. |
| 159 | GPU particle simulation | Not implementable | Particle state belongs to Minecraft and compute is not a safe GLES path here. |
| 160 | Billboard batch single draw | Not implementable | Wrapper cannot identify billboard/particle draws or their transforms safely. |
| 161 | Half-res bloom/post | Not implementable | Post-processing belongs to the shader pack/Iris. |
| 162 | Merge post-process passes | Not implementable | Wrapper does not own shader pack passes. |
| 163 | Shadow cascade count by distance | Not implementable | Shadows are owned by shader packs. |
| 164 | Alternate shadow map update | Not implementable | Needs shadow pipeline ownership in Iris/shader pack. |
| 165 | Cache static geometry shadows | Not implementable | Needs shadow pass and world geometry identity. |

### Category 21: entities and models (166-173)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 166 | Instanced entity drawing | Not implementable | Entity draws and transforms are in Minecraft; wrapper cannot identify them. |
| 167 | GPU skinning | Not implementable | Model/vertex pipeline belongs to Minecraft/entity renderer. |
| 168 | Low-detail distant entity model | Not implementable | Needs entity identity and distance; wrapper sees generic draws. |
| 169 | Entity occlusion culling | Not implementable | Needs entity bounds and world/camera data. |
| 170 | Cache static entities | Not implementable | Entity render state is owned by Minecraft. |
| 171 | Batch block entities | Not implementable | Block entity draws are not identifiable at GL level. |
| 172 | Text render cache | Not implementable | Font/text pipeline belongs to Minecraft UI renderer. |
| 173 | Configurable entity limit | Not implementable | Changes game rendering/gameplay behavior; needs in-game hooks. |

### Category 22: UI and text (174-179)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 174 | Single UI batch | Not implementable | UI draw submission belongs to Minecraft's GuiRenderer. |
| 175 | Font atlas and glyph cache | Not implementable | Font rendering is in Minecraft; wrapper sees only texture/draw calls. |
| 176 | Cache unchanged UI to texture | Not implementable | Needs UI identity and redraw invalidation from the game. |
| 177 | Draw chat/F3 only when changed | Not implementable | Wrapper cannot identify chat/F3 or text changes. |
| 178 | Cache inventory icons | Not implementable | Item/icon rendering belongs to Minecraft and mods. |
| 179 | Pause world render when menu open | Not implementable | Menu state is inside Minecraft; wrapper cannot detect pause/menu reliably. Heuristic detection from draw patterns is possible but unsafe and not implemented. |

### Category 23: profiling and diagnosis (180-187)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 180 | Frame graph visualization | Not implementable | Wrapper has no pass graph; only GL calls and existing profiler counters. |
| 181 | Chunk heat map | Not implementable | Needs chunk identity and world positions. |
| 182 | Draw call and vertex counter | Partial | Existing profiler counts draws per frame (`draws_f`); vertex count is not tracked as a separate metric. No new counter added. |
| 183 | VRAM indicator | Partial | Category 8 tracks an allocation estimate (`mg_secco_get_memory`); Android exposes no real total VRAM figure. Existing estimate is not claimed as VRAM. |
| 184 | CPU/GPU bound detection | Not implementable | Category 6 found no reliable whole-frame GPU time; partial data stays raw. |
| 185 | Mod/shader conflict warning | Partial | Shader Manager compatibility check (Category 7) and FPE mod detection exist. Automatic conflict diagnosis of all mods is not available. |
| 186 | Replay benchmark | Not implementable | Needs deterministic game input/replay control inside Minecraft. |
| 187 | Opt-in anonymous telemetry | Not implementable | No endpoint, backend, consent flow or data pipeline exists; no telemetry was added. |

### Category 24: launcher side (188-195)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 188 | GPU hardware database | Existing | `DeviceProfiler` and the rule table in `PerformanceTuner` classify GPU/RAM/CPU on device. |
| 189 | Auto Java version and GC | Partial | Launcher manages installed Java runtimes; automatic GC flags are not added because support/benefit varies and no benchmark exists. |
| 190 | Heap from RAM | Existing | `PerformanceTuner.safeRamMb` and launcher RAM settings derive safe `-Xmx` from device memory. |
| 191 | JIT warmup / CDS | Not implementable | CDS archives depend on runtime/classpath and warmup needs game control; no safe launcher path. |
| 192 | Native library pre-extraction/verify | Partial | Launcher already extracts/loads runtime and renderer libraries; no new verification system was added. |
| 193 | Windows high-performance power plan | Not implementable | Windows-only; Android has no equivalent launcher API. |
| 194 | Force dedicated GPU | Not implementable | Mobile devices use integrated/UMA GPUs; no desktop GPU selection API. |
| 195 | Unnecessary process suggestion | Partial | Existing RAM warning asks user to close background apps. Android does not expose other apps' processes, so no list was added. |

### Category 25: adaptive quality (196-200)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 196 | Adaptive quality | Not implementable | Needs live in-game frame telemetry and setting control; launcher has no game channel. |
| 197 | Lower quality while moving | Not implementable | Needs camera/movement and live setting changes inside the game. |
| 198 | Distance-based AO/shadow off | Not implementable | Owned by shaders/Iris and world distance data. |
| 199 | Emergency low-FPS mode | Not implementable | Needs live FPS and safe rollback inside the game. |
| 200 | Learn from previous session | Not implementable | Would need reliable in-game benchmark data; none exists, and fake learning was not added. |

### Category 26: modern API, Vulkan / GL 4.6 (201-214)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 201 | Pipeline cache to disk | Partial | Renderer has the existing `maxGlslCacheSize` GLSL cache; no new pipeline cache layer was added. |
| 202 | Render graph barriers | Not implementable | Vulkan/desktop feature; GLES wrapper does not own a render graph. |
| 203 | Multi-thread secondary command buffers | Not implementable | Vulkan feature; no GLES equivalent. |
| 204 | Dynamic rendering | Not implementable | Vulkan feature; not available as such on GLES. |
| 205 | Push constants | Not implementable | Vulkan feature; GLES uses uniforms. |
| 206 | Descriptor indexing | Not implementable | Vulkan feature; not available on GLES. |
| 207 | VMA-style GPU sub-allocator | Not implementable | Category 8 has a CPU slab allocator only; GPU object ownership stays with the driver/app. |
| 208 | Timeline semaphore | Not implementable | Vulkan feature; GLES uses fences/EGL sync, existing ring uses non-blocking fences. |
| 209 | Transfer queue upload | Not implementable | Vulkan feature; GLES has no separate transfer queue. |
| 210 | Parallel pipeline compilation | Not implementable | Shader compilation is in Minecraft/driver; wrapper cannot safely parallelize it. |
| 211 | Direct State Access in GL | Existing | Existing renderer setting `enableExtDirectStateAccess` (upstream wrapper support) is present; not changed. |
| 212 | glBufferStorage + fence | Existing | Category 1 internal persistent ring already uses `glBufferStorageEXT` and non-blocking fences behind a flag. |
| 213 | Vendor-specific paths | Not implementable | No safe generic GLES path; vendor tuning would be risky and unmeasured on Adreno 610. |
| 214 | Driver error workarounds | Partial | Existing upstream compatibility paths remain; no new workaround was invented without device evidence. |

### Category 27: clusters and meshlets (215-220)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 215 | Split chunks into 64-vertex meshlets | Not implementable | Requires mesher and shader pipeline changes (Vulkan mesh shading/desktop); Sodium must not change. |
| 216 | Meshlet frustum/cone culling | Not implementable | Needs meshlet bounds and GPU culling pipeline. |
| 217 | Two-pass occlusion culling | Not implementable | Requires GPU-driven visibility data not present in GLES wrapper. |
| 218 | Cluster hierarchy LOD | Not implementable | Needs mesh generation and world data. |
| 219 | Keep cull results on GPU | Not implementable | Requires compute/indirect pipeline with bounds; wrapper lacks scene data. |
| 220 | Indirect count | Partial | Category 1 multi-draw indirect is available behind a flag, but indirect count culling needs bounds data not available here. |

### Category 28: upscaling and image (221-229)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 221 | FSR 1/2 | Partial | Spatial FSR1 is an existing renderer option (`fsr1Setting`). FSR2 needs temporal motion vectors and history inside the game. |
| 222 | DLSS/XeSS | Not implementable | Requires NVIDIA/Intel hardware and APIs not present on Android/Adreno 610. |
| 223 | TAA | Not implementable | Needs temporal history and motion vectors in the game/shader pipeline. |
| 224 | Sharpen pass | Partial | FSR1 path exists; a separate new sharpen pass was not added outside it. |
| 225 | Variable rate shading | Not implementable | GLES/Adreno 610 path has no VRS support in this wrapper. |
| 226 | Checkerboard rendering | Not implementable | Needs two-pass resolve and game/shader ownership; shared Android surface/UI would be affected. |
| 227 | Frame generation | Not implementable | Needs GPU/API support and motion vectors absent on this platform. |
| 228 | Resolution scale 50-100% | Existing | Launcher resolution rule and ratio settings already provide percentage resolution scaling. |
| 229 | Native UI, lower-res world | Not implementable | Minecraft UI and world share one surface/FBO in this wrapper; splitting them needs game renderer changes. |

### Category 29: latency and frame time (230-237)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 230 | Low latency mode | Not implementable | Needs game/Android surface scheduling control; no safe GLES wrapper hook. |
| 231 | Late latching | Not implementable | VR/Vulkan/desktop feature not available here. |
| 232 | Precise frame limiter (spin + sleep) | Partial | Category 5 swap-path sleep limiter exists. Spin-wait would burn CPU/battery and the Category 5 code is frozen; not changed. |
| 233 | VRR-compatible pacing | Not implementable | Android display/VRR control belongs to the system and game swap; no API in wrapper. |
| 234 | Raw input | Partial | Launcher input/control layer exists (existing project code); game-level raw input is not changed by this renderer. |
| 235 | Borderless/exclusive fullscreen | Partial | Launcher has fullscreen settings; Android has no desktop exclusive-fullscreen mode. |
| 236 | Mailbox / immediate swapchain | Partial | Existing VSync/EGL swap-interval path is controlled by launcher setting; swapchain depth is system-owned. |
| 237 | Reduce frame time variance | Partial | Existing frame limiter/profiler remain; no new pacing system without device measurements. |

### Category 30: data structures (238-247)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 238 | Bit-packed palette | Not implementable | Chunk/world data belongs to Minecraft/Sodium. |
| 239 | Sparse octree | Not implementable | World storage belongs to Minecraft/Sodium. |
| 240 | Neighbor chunk reference cache | Not implementable | Chunk management belongs to Minecraft/Sodium. |
| 241 | Block state lookup array | Not implementable | Block state storage belongs to Minecraft/Sodium. |
| 242 | Precomputed biome tint | Not implementable | Biome/color data belongs to Minecraft. |
| 243 | Bitmask face visibility | Not implementable | Mesher data belongs to Sodium. |
| 244 | Lock-free neighbor data copy | Not implementable | Chunk data and synchronization belong to Minecraft/Sodium. |
| 245 | Separate opacity bitset | Not implementable | World/mesher data belongs to Minecraft/Sodium. |
| 246 | 4-bit packed light | Not implementable | Light data belongs to Minecraft/Sodium. |
| 247 | Separate heightmap cache | Not implementable | World heightmap belongs to Minecraft. |

### Category 31: advanced memory (248-255)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 248 | Ring buffer | Existing | Category 1 internal upload ring exists behind a flag with non-blocking fence checks. |
| 249 | Mesh LRU cache | Not implementable | Mesh objects are owned by Sodium/app; wrapper cannot evict app GL objects safely. |
| 250 | Texture residency management | Not implementable | Application textures are owned by Minecraft; wrapper cannot delete or evict them (Category 8). |
| 251 | Huge pages | Not implementable | Requires Linux/Android memory policy control not available to normal apps. |
| 252 | NUMA awareness | Not implementable | Mobile SoCs are UMA; no NUMA control. |
| 253 | Idle arena compaction | Not implementable | Category 8 rejected live GPU arena defrag as unsafe; no blocking sync added. |
| 254 | Compress far chunk CPU data | Not implementable | Chunk CPU data belongs to Minecraft/Sodium. |
| 255 | Memory leak detector | Implemented (partial) | Atomic live/peak counters added in `gl/secco_leak.cpp` (feature 255): `secco_leak_texture_created/deleted` hooked in `gl/texture.cpp` (GetOrCreateTextureObject and MarkTextureObjectForDeletion), `secco_leak_buffer_created/deleted` hooked in `gl/buffer.cpp` (gen_buffer and remove_buffer). Exported as `mg_secco_get_leaks()` returning JSON `{textures_live, textures_peak, buffers_live, buffers_peak}`. Initialized in `secco_opts_init`. Tracked families: textures and buffers (framebuffers/programs/shaders not yet tracked). No false positives: counters only change on real create/delete paths. Release cost: two atomic ops per create/delete only. |

### Category 32: effects and transparency (256-265)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 256 | Weighted blended OIT | Not implementable | Needs shader/framebuffer pipeline in the game/shader pack. |
| 257 | Water reflections high quality only | Not implementable | Owned by shader packs. |
| 258 | Vertex-shader water waves | Not implementable | Vertex geometry/shader belongs to Minecraft/shader packs. |
| 259 | Alpha-to-coverage leaves | Not implementable | Needs MSAA and game material changes. |
| 260 | Far leaves opaque mode | Not implementable | Mesher/material decision in Sodium/Minecraft. |
| 261 | Low-res volumetric fog | Not implementable | Owned by shader packs. |
| 262 | Dynamic light limit | Not implementable | Light data/game rendering belongs to Minecraft. |
| 263 | Tile/cluster dynamic lights | Not implementable | Needs light data and shader pipeline. |
| 264 | Vertex AO instead of SSAO | Not implementable | AO is baked/chosen in the Sodium mesher/shader pack. |
| 265 | Disable motion blur/DoF at low | Not implementable | Owned by shader packs. |

### Category 33: resilience (266-271)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 266 | Device-lost recovery | Not implementable | EGL context/surface belongs to the host/game; wrapper cannot recreate the app context safely. |
| 267 | Vulkan to OpenGL fallback | Partly implemented (device compatibility unverified) | `RendererRecovery.kt` + `GameLauncher.kt`: records launch/failure, persists failed renderer id, crash count with 24h window, fallback selection by real availability + GLES version (Freedreno/GL4ES/NGGL4ES/MobileGlues), applies fallback to version config + global setting on crash loop (>=3), max 6 attempts, requests safe mode, shows Toast on failure. Device-specific compatibility not verified (classified KISMEN TAMAM until device test). |
| 268 | Simple shader on shader error | Not implementable | Shader compilation is in Minecraft/Iris; wrapper cannot replace app shaders. |
| 269 | Auto-disable unsupported feature | Implemented (capability gating) | `secco_opt_enabled()` in `config/secco_opts.cpp` now gates features on real driver capability: `SECCO_OPT_MDI` requires `GL_EXT_multi_draw_indirect` + entry point; `SECCO_OPT_PERSIST`/`SECCO_OPT_ARENA` require `GL_EXT_buffer_storage` + entry point; `SECCO_OPT_GPUTIMER` requires `GL_EXT_disjoint_timer_query` + query entry points. Unsupported features return 0 even if config/env requested them, so they fall back to safe defaults. Gating only applies after caps are loaded (major != 0), avoiding false negatives during early init. |
| 270 | Safe mode after crash | Implemented (device test pending) | `RendererRecovery.kt` + `SeccoPerformanceScreen.kt`: crash loop detection with timestamped 24h window, consecutive failure count, user-consented apply (Potato preset), restore previous preset on normal mode, clear on success, independent state from fallback. Safe mode not auto-applied. |
| 271 | Corrupt settings fallback to defaults | Existing | Renderer config resolver/coercion and MMKV store fall back to spec defaults for invalid values. |

### Category 34: mod and API support (272-276)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 272 | Mod render API | Not implementable | Requires an in-game API/mod layer; launcher cannot provide it from a GL wrapper. |
| 273 | Optimize modded block models | Not implementable | Mod model/mesher work belongs to Minecraft/mods/Sodium. |
| 274 | Renderer conflict detection | Partial | Existing renderer validation and FPE emulator mod detection; full mod conflict scan is not available. |
| 275 | Shader pack compatibility layer | Existing | Shader Manager (Category 7) provides static compatibility checks for packs. |
| 276 | Merge mod draw calls | Not implementable | Wrapper cannot identify mod draws or safely merge their GL state/geometry. |

### Category 35: test and quality (277-280)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 277 | Automated benchmark in CI | Not implementable | No device/emulator benchmark environment in this build setup; no fake CI result added. |
| 278 | Deterministic test world | Not implementable | Needs Minecraft world/game input control. |
| 279 | Frame time budget test | Not implementable | Needs in-game frame timing on hardware. |
| 280 | Hardware test matrix | Not implementable | Requires physical devices; not available in the build environment. |

### Bonus category 36: bonus features (281-290)

| # | Feature | Status | Reason |
| --- | --- | --- | --- |
| 281 | 30 FPS in menu/pause | Not implementable | Menu/pause state is inside Minecraft; wrapper cannot detect it reliably. |
| 282 | Stop render in background | Not implementable | Android lifecycle/game loop controls this; wrapper does not own the game loop. |
| 283 | Draw loading screen on separate thread | Not implementable | GL context is owned by the game/render thread; drawing UI on another thread is unsafe. |
| 284 | Load all textures at once at startup | Not implementable | Resource reload/texture loading belongs to Minecraft. |
| 285 | Remove unnecessary glGet queries | Partial | Existing state/extension caches and DSA setting reduce redundant work; generic removal would break GL correctness. |
| 286 | State cache | Existing | Category 1 `seccoOptState` state cache exists behind a flag. |
| 287 | Disable glGetError in release | Not implementable | Native validation/probe paths depend on glGetError to keep correctness; hiding errors is unsafe and the frozen code is not changed. |
| 288 | Compute matrices once on CPU | Not implementable | Matrix math belongs to Minecraft/game renderer. |
| 289 | Use half precision where suitable | Not implementable | Shader precision belongs to Minecraft/Iris shader translation; not a safe wrapper-wide change. |
| 290 | Hot zone near camera | Not implementable | Needs camera position and chunk/mesh priority owned by the game/Sodium. |

### Changed files (categories 14-35)

- `repo/SECCO_RENDERER.md` (this section only)

Four native ABI builds and the Kotlin/APK builds were re-run with no source
changes; artifacts are unchanged and no device benchmark was run.

## Second technical review (Categories 14-35)

Status: **audit only. No new code, flag, setting, thread or native function was
added.** Categories 1-13 and Sodium are unchanged. No benchmark or device test
was run. This section records the second review of items 105-290 and the
reclassifications applied above.

### Scope and method

1. Real source code was inspected: `scratchpad/mg/MobileGlues-cpp/gl/*`,
   `config/secco_opts.*`, `egl/egl.cpp`; launcher `SeccoHardware.kt`,
   `SeccoRenderer.kt`, `PerformanceTuner.kt`, `DeviceProfile.kt`,
   `CrashAnalyzer*`, `SeccoPerformanceScreen.kt`.
2. Existing functions and integration points were identified (GL state shadows,
   per-context GL name tables, launcher renderer config store, crash analyzer,
   performance tuner, hardware scan).
3. GL-wrapper-side possibilities were evaluated separately from launcher-side
   possibilities and from Minecraft JVM requirements.
4. GLES version and Adreno 610 compatibility were checked against existing
   capability detection (`mg_secco_get_caps`, `enableExt*` settings).
5. Alternatives matching the current architecture were recorded.

### Reclassifications vs. the first report

| # | First report | Second review | Reason |
| --- | --- | --- | --- |
| 109 | Not implementable | Not implementable (refined) | GL occlusion queries are possible per draw, but no stable object ids/bounds exist to reuse results safely. |
| 115 | Not implementable | Not implementable (refined) | View/projection matrix tracking is possible, but no draw-skip system or bounds exist. |
| 149 | Not implementable | Not implementable (refined) | Deferred texture upload under the existing budget is possible, but that is pacing, not streaming. |
| 179 | Not implementable | Not implementable (refined) | Heuristic menu detection is possible but unsafe. |
| 255 | Partial | Implementable with existing code | Per-context GL name tables already exist; leak counts/deltas can be reported without new ownership. |
| 267 | Partial | Partly implemented (device compatibility unverified) | Wired into GameLauncher; compatibility not device-verified. |
| 269 | Partial | Implementable with existing code | The MDI first-call probe pattern can be extended to other optional paths. |
| 270 | Partial | Implemented (device test pending) | Wired into GameLauncher + UI; user-consented apply. |

All other items in Categories 14-35 keep their previous classification. Items
that need Minecraft/Sodium world data, game classes, Vulkan/desktop APIs or
hardware features remain not implementable in this GL wrapper/launcher and are
not faked.

### Items confirmed as not implementable in this review

99, 101, 104, 105, 111-120, 172-178: require Minecraft scene rendering,
in-game control channel, world/portal/camera data, or game-owned UI/font
pipelines that a GL wrapper cannot reach. GL-level alternatives were checked
and found unsafe or not equivalent.

### Boundary notes

- A feature living in Minecraft/Sodium does not make every related GL
  optimization impossible; GL-level alternatives were checked for each focused
  item and recorded above.
- "Implementable with existing code" and "Implementable via launcher" items are
  audit findings only. They are not implemented in this phase. No code was
  changed beyond this documentation.
- No device benchmark or UI runtime test was run.
