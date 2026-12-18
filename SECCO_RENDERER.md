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

## Concrete native optimization (Secco #1): redundant VAO bind skip

In `gl/buffer.cpp`, `glBindVertexArray` previously always forwarded to the
  driver, even when the same vertex array object was already bound. Minecraft
  re-binds the same VAO many times per frame, so this was a redundant driver
  call.

Change: track the last bound VAO in `g_last_vao`. When `glBindVertexArray` is
  called with the same VAO, skip the `GLES.glBindVertexArray` driver call. The
  bookkeeping (`bound_array`, IBO binding) still runs, so tracked state stays
  correct. Two counters (`g_vao_bind_total`, `g_vao_bind_skipped`) record how
  many binds were performed vs. skipped.

This mirrors the redundant-bind handling already present in MobileGlues for
  `glBindTexture` and `glUseProgram`.

## How to measure

1. Build a debug (GLOBAL_DEBUG) build of `libseccoglues.so`:
   `CMAKE_BUILD_TYPE=Debug` (or set `GLOBAL_DEBUG`).
2. Run Minecraft through Secco Renderer. The skip is logged via `LOG_D`:
   `glBindVertexArray: redundant, skipped driver call (skipped=N total=M)`.
3. Compute the skip ratio: `skipped / (skipped + total)`. A higher ratio means
   fewer redundant driver calls.
4. For a frame-time measurement, compare average FPS / 1% low FPS / frame time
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

- The optimization only skips the VAO bind when the same app-level VAO is
  re-bound. Internal paths that bind a VAO directly through `GLES.*` (for
  example the depth-clear triangle) can desynchronise the shadow; the skip is
  therefore conservative and only applies to repeated identical binds.
- No device benchmark has been run yet; numbers must be measured on hardware.
