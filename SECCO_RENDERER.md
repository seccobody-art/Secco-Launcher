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

- `seccoOptMdi` forces the indirect multi-draw backend even when the user set a
  different `multidrawOrder`. On a driver that advertises
  `GL_EXT_multi_draw_indirect` but silently rejects the call, geometry could be
  missing; test it on the A23 before keeping it on.
- The ring uses 768 KiB of GPU memory when `seccoOptArena` or
  `seccoOptPersistent` is on. If persistent mapping fails on a device, it falls
  back and logs one warning.
- `seccoOptState` assumes internal direct-driver state writes restore their
  previous values. `gl/gl.cpp` depth-clear and `gl/texture.cpp` clear guards do;
  FSR1 clear color and viewport are excluded from the cache for that reason.

## Limitations

- Skips only apply when the same object/state is re-used. Internal paths that
  bind directly through `GLES.*` can desynchronise shadows; skips are
  conservative.
- No device benchmark has been run yet; numbers must be measured on hardware.
- The prebuilt `.so` and native source are not committed (size). Build locally
  or in CI.

## Deferred (not yet applied)

- Texture upload redundancy detection beyond empty-region guard.
- Render-thread batching of additional uniform writes.
- Chunk rendering algorithm changes (requires profiler data).
- Chunk upload optimizations after profiling (for example buffer orphaning or
  upload batching); each one must be flag-gated and measured.
- Frame pacing changes (launcher-side, not native).
