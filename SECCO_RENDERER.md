# Secco Renderer — native fork and optimization

Secco Renderer is a Secco Launcher renderer entry that wraps the MobileGlues
(LGPL-2.1) native GL implementation. The native core lives in a separate fork
(`seccoglues`) so Secco-specific optimizations do not depend on the MobileGlues
plugin APK being installed.

## Status

- Launcher side: `SeccoRenderer.kt` registers the renderer and points it at
  `libseccoglues.so`. The Secco Performance Manager prefers it on high-end
  devices.
- Native side: the fork builds successfully with NDK 27.x + CMake for
  arm64-v8a, armeabi-v7a, x86 and x86_64. The validated build produced
  `libseccoglues.so` for all four ABIs.
- Shipping: the prebuilt `.so` is large (~50 MB per ABI) and is not committed
  to this repository. Build it with `./build_seccoglues.sh` and place the
  output under `ZalithLauncher/src/main/jniLibs/<abi>/`, or wire it into the
  Gradle build via `externalNativeBuild` (see below).

## Concrete native optimizations (Secco)

All three are redundant-driver-call skips that mirror the handling already
present in MobileGlues for `glBindTexture` and `glUseProgram`. Each one keeps
the tracked state in sync and only skips the driver call.

1. VAO bind skip (`gl/buffer.cpp`, `glBindVertexArray`): track `g_last_vao`;
   skip `GLES.glBindVertexArray` when the same VAO is re-bound. Counters:
   `g_vao_bind_total`, `g_vao_bind_skipped`.
2. Framebuffer bind skip (`gl/framebuffer.cpp`, `glBindFramebuffer`): skip when
   FSR1 is off and the same framebuffer is already bound to that target.
   Counters: `g_fb_bind_total`, `g_fb_bind_skipped`.
3. Buffer bind skip (`gl/buffer.cpp`, `glBindBuffer`): skip for non-EAB,
   non-parameter targets when the same buffer is already bound. Counters:
   `g_buf_bind_total`, `g_buf_bind_skipped`.

## How to measure

1. Build a debug (`GLOBAL_DEBUG`) build of `libseccoglues.so`:
   `CMAKE_BUILD_TYPE=Debug` (or set `GLOBAL_DEBUG`).
2. Run Minecraft through Secco Renderer. Each skip is logged via `LOG_D`, e.g.
   `glBindVertexArray: redundant, skipped driver call (skipped=N total=M)`.
3. Compute the skip ratio per family: `skipped / (skipped + total)`. A higher
   ratio means fewer redundant driver calls.
4. For frame-time measurement, compare average FPS / 1% low FPS / frame time
   between the unmodified MobileGlues (`libmobileglues.so`) and the Secco fork
   (`libseccoglues.so`) on the same device, world, render distance, graphics
   settings and resource packs. Record real numbers; do not estimate.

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
its `3rdparty` submodules) under `native/seccorenderer/`. The CI workflow
already checks out submodules recursively.

## Limitations

- The skips only apply when the same object is re-bound. Internal paths that
  bind directly through `GLES.*` can desynchronise the shadow; the skips are
  therefore conservative.
- No device benchmark has been run yet; numbers must be measured on hardware.
- The prebuilt `.so` and native source are not committed (size). Build locally
  or in CI.
