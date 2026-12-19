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
- Chunk rendering algorithm changes (requires benchmark data).
- Frame pacing changes (launcher-side, not native).
