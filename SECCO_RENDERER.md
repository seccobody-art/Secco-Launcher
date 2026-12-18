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
- Shipping: the prebuilt `.so` is large (~50 MB per ABI) and is not committed.
  Build it with `./build_seccoglues.sh` and place the output under
  `ZalithLauncher/src/main/jniLibs/<abi>/`, or wire it into the Gradle build
  via `externalNativeBuild`.

## Concrete native optimizations (Secco, group 1)

All are redundant-driver-call skips that mirror the handling already present in
MobileGlues for `glBindTexture` and `glUseProgram`. Each keeps tracked state in
sync and only skips the driver call.

1. VAO bind skip (`gl/buffer.cpp`, `glBindVertexArray`): track `g_last_vao`;
   skip `GLES.glBindVertexArray` when the same VAO is re-bound. Counters:
   `g_vao_bind_total`, `g_vao_bind_skipped`. Reset on context switch.
2. Framebuffer bind skip (`gl/framebuffer.cpp`, `glBindFramebuffer`): skip when
   FSR1 is off and the same framebuffer is already bound to that target.
   Counters: `g_fb_bind_total`, `g_fb_bind_skipped`.
3. Buffer bind skip (`gl/buffer.cpp`, `glBindBuffer`): skip for non-EAB,
   non-parameter targets when the same buffer is already bound. Counters:
   `g_buf_bind_total`, `g_buf_bind_skipped`.

Context safety: VAO shadow resets on `mg_buffer_bind_context`. Framebuffer and
buffer skips use per-context tracked state. FSR1 redirect disables the
framebuffer skip entirely.

Debug logs: `LOG_D` compiles to nothing in release (`GLOBAL_DEBUG=0`), so the
counters and logs do not affect release performance.

## How to measure

1. Debug build (`GLOBAL_DEBUG=1`) of `libseccoglues.so`: each skip logs via
   `LOG_D`, e.g. `glBindVertexArray: redundant, skipped driver call
   (skipped=N total=M)`.
2. Compute skip ratio per family: `skipped / (skipped + total)`.
3. Frame time: compare average FPS / 1% low FPS / frame time between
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

- Skips only apply when the same object is re-bound. Internal paths that bind
  directly through `GLES.*` can desynchronise the shadow; skips are
  conservative.
- No device benchmark has been run yet; numbers must be measured on hardware.
- The prebuilt `.so` and native source are not committed (size). Build locally
  or in CI.

## Second optimization group (candidates, not yet applied)

- Texture upload redundancy detection (`glTexImage2D`/`glTexSubImage2D`).
- Render-thread batching of uniform writes.
- Further draw-call reduction in `gl.cpp` depth-clear path.
These require deeper changes and are deferred to avoid breaking the working
group 1 optimizations.
