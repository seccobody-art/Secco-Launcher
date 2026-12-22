#!/usr/bin/env bash
# Build libseccoglues.so (Secco Renderer native core) for all Android ABIs.
#
# Prerequisites:
#   - Android NDK 27.x (r27c recommended), exported as ANDROID_NDK_HOME
#   - CMake 3.22+
#
# Usage:
#   ./build_seccoglues.sh [arm64-v8a|armeabi-v7a|x86|x86_64|all] [Release|Debug]
#
# Output: libseccoglues.so for each ABI, copied into
#   ZalithLauncher/src/main/jniLibs/<abi>/
# Release debug symbols are kept in build/native-debug-symbols/<abi>/.
#
# The source tree is a fork of MobileGlues (https://github.com/MobileGL-Dev/MobileGlues),
# LGPL-2.1. The fork applies the Secco optimization patch (see SECCO_RENDERER.md).

set -euo pipefail

ABI="${1:-all}"
BUILD_TYPE="${2:-Release}"
NDK="${ANDROID_NDK_HOME:-}"
if [ -z "$NDK" ] || [ ! -f "$NDK/source.properties" ]; then
    echo "ANDROID_NDK_HOME must point to an Android NDK 27.x install" >&2
    exit 1
fi
CMAKE="${CMAKE:-cmake}"
SRC_DIR="$(cd "$(dirname "$0")" && pwd)/native/seccorenderer"
if [ ! -f "$SRC_DIR/CMakeLists.txt" ]; then
    echo "native/seccorenderer source not found. Clone MobileGlues into native/seccorenderer first." >&2
    exit 1
fi

build_one() {
    local abi="$1"
    local out="build_${abi}"
    rm -rf "$SRC_DIR/$out"
    mkdir -p "$SRC_DIR/$out"
    "$CMAKE" -S "$SRC_DIR" -B "$SRC_DIR/$out" \
        -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
        -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-21 \
        -DANDROID_STL=c++_static -DCMAKE_BUILD_TYPE="$BUILD_TYPE"
    "$CMAKE" --build "$SRC_DIR/$out" --target seccoglues -j2
    # Release builds are stripped by CMake. The debug file stays outside
    # jniLibs so it is never packaged into the APK.
    cp "$SRC_DIR/$out/libseccoglues.so" \
       "ZalithLauncher/src/main/jniLibs/$abi/libseccoglues.so"
    if [ "$BUILD_TYPE" != "Debug" ]; then
        local symbol_dir="$SRC_DIR/build/native-debug-symbols/$abi"
        mkdir -p "$symbol_dir"
        cp "$SRC_DIR/$out/libseccoglues.so.debug" \
           "$symbol_dir/libseccoglues.so.debug"
    fi
    echo "built $abi ($BUILD_TYPE) -> ZalithLauncher/src/main/jniLibs/$abi/libseccoglues.so"
}

case "$ABI" in
    all)
        for a in arm64-v8a armeabi-v7a x86 x86_64; do build_one "$a"; done
        ;;
    *)
        build_one "$ABI"
        ;;
esac
echo "done"
