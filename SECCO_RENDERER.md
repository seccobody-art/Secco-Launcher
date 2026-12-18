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

## Concrete native optimizations (group 1)

1. VAO bind skip (`gl/buffer.cpp`, `glBindVertexArray`): `g_last_vao`;
   counters `g_vao_bind_total/skipped`. Reset on context switch.
2. Framebuffer bind skip (`gl/framebuffer.cpp`, `glBindFramebuffer`): skip when
   FSR1 off and same FBO bound. Counters `g_fb_bind_total/skipped`.
3. Buffer bind skip (`gl/buffer.cpp`, `glBindBuffer`): skip for non-EAB,
   non-parameter targets. Counters `g_buf_bind_total/skipped`.

## Concrete native optimizations (group 2)

4. Uniform write cache (`gl/drawing.cpp`, `setupBufferTextureUniforms`): skip
   all `glUniform1i` calls when program and buffer-texture are unchanged.
   Thread-local caches; counters `g_buf_uniform_total/skipped`.
5. Empty sub-upload skip (`gl/texture.cpp`, `glTexSubImage2D`): skip driver
   call when width<=0 or height<=0.
6. Empty clear skip (`gl/gl.cpp`, `glClear`): skip driver call when mask==0.

## Concrete native optimizations (group 3)

7. Zero-count draw skip (`gl/drawing.cpp`, `glDrawElements`/
   `glDrawElementsInstanced`): skip driver call when count<=0 (or primcount<=0).

All changes are conservative (no state desync, mod/shader compatible) and
verified to build on all four ABIs.

## Context safety

VAO shadow resets on `mg_buffer_bind_context`. Framebuffer and buffer skips use
per-context tracked state. FSR1 redirect disables the framebuffer skip entirely.
Uniform cache is thread-local.

## Debug logs

`LOG_D` compiles to nothing in release (`GLOBAL_DEBUG=0`), so counters and logs
do not affect release performance.

## How to measure

1. Debug build (`GLOBAL_DEBUG=1`): each skip logs via `LOG_D` with
   skipped/total.
2. Compute skip ratio per family: `skipped / (skipped + total)`.
3. Query `mg_secco_get_stats()` for automated benchmark collection.
4. Frame time: compare average FPS / 1% low FPS / frame time between
   unmodified MobileGlues (`libmobileglues.so`) and the Secco fork
   (`libseccoglues.so`) on the same device, world, render distance, graphics
   settings and resource packs. Record real numbers; do not estimate.

Real FPS numbers require device hardware; none are claimed here.

## Gradle integration (ship into the build)

Add to `ZalithLauncher/build.gradle.kts` inside `android {}`:

```kotlin
externalNativeBuild {
    cmake {
        path = file("../native/seccorenderer/CMakeLists.txt")
        version = "3.22.1"
    }
}
```

and point `ndkVersion` at an NDK 27.x install. Place the forked source (with
its `3rdparty` submodules) under `native/seccorenderer/`.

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
