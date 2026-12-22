// Secco internal upload ring (single large arena + optional persistent map).
// SPDX-License-Identifier: LGPL-2.1-only
#include "secco_ring.h"

#include "../config/secco_opts.h"
#include "../egl/context.h"
#include "../gles/loader.h"
#include "log.h"
#include "mg.h"

#include <atomic>
#include <string.h>

#ifndef GL_MAP_PERSISTENT_BIT
#define GL_MAP_PERSISTENT_BIT 0x0040
#endif
#ifndef GL_MAP_COHERENT_BIT
#define GL_MAP_COHERENT_BIT 0x0080
#endif
#ifndef GL_SYNC_GPU_COMMANDS_COMPLETE
#define GL_SYNC_GPU_COMMANDS_COMPLETE 0x9117
#endif
#ifndef GL_ALREADY_SIGNALED
#define GL_ALREADY_SIGNALED 0x911A
#endif
#ifndef GL_CONDITION_SATISFIED
#define GL_CONDITION_SATISFIED 0x911C
#endif

namespace {

constexpr int kSlices = 3;
constexpr size_t kSliceBytes = 256 * 1024;
constexpr size_t kArenaBytes = kSlices * kSliceBytes;

struct slice_t {
    size_t used;
    GLsync fence;
};

struct ring_state_t {
    bool checked_ctx;
    unsigned long long owner_ctx;
    bool inited;
    bool failed;
    bool persistent;
    GLuint buffer;
    unsigned char* mapped;
    int current;
    slice_t slices[kSlices];
};

// Per-thread because a current EGL context is per-thread, matching the
// thread_local tables in gl/buffer.cpp and gl/multidraw.cpp.
thread_local ring_state_t t_ring{};

std::atomic<unsigned long long> g_uploads{0};
std::atomic<unsigned long long> g_bytes{0};
std::atomic<unsigned long long> g_wraps{0};
std::atomic<unsigned long long> g_fallbacks{0};

unsigned long long current_ctx_id() {
    return g_current_ctx ? g_current_ctx->id : 0;
}

void reset_state() {
    memset(&t_ring, 0, sizeof(t_ring));
    t_ring.owner_ctx = current_ctx_id();
    t_ring.checked_ctx = true;
}

bool driver_persistent_capable() {
    return g_gles_caps.GL_EXT_buffer_storage && GLES.glBufferStorageEXT != nullptr &&
           GLES.glMapBufferRange != nullptr;
}

// The ring may only reuse a slice after its fence has signalled. Without the
// fence entry points there is no way to prove the GPU is done with a slice, so
// the ring stays off and every upload uses the legacy path.
bool driver_sync_capable() {
    return GLES.glFenceSync != nullptr && GLES.glClientWaitSync != nullptr && GLES.glDeleteSync != nullptr;
}

int wanted_mode() {
    const bool persist = secco_opt_enabled(SECCO_OPT_PERSIST);
    const bool arena = secco_opt_enabled(SECCO_OPT_ARENA);
    if (!persist && !arena) return 0;
    if (!driver_sync_capable()) return 0;
    if (persist && driver_persistent_capable()) return 2;
    if (arena) return 1;
    // Persistent requested, driver cannot do it, arena not enabled: legacy.
    return 0;
}

// Create the arena buffer without touching the application's visible bindings
// or shadows. GL_COPY_WRITE_BUFFER is borrowed for the call and restored.
bool init_ring(int mode) {
    GLint prev = 0;
    GLES.glGetIntegerv(GL_COPY_WRITE_BUFFER_BINDING, &prev);

    GLuint buf = 0;
    GLES.glGenBuffers(1, &buf);
    if (!buf) return false;
    SECCO_RAW_BUFFER_BIND(GL_COPY_WRITE_BUFFER, buf);

    bool persistent = false;
    unsigned char* mapped = nullptr;
    if (mode == 2) {
        const GLbitfield map_flags = GL_MAP_WRITE_BIT | GL_MAP_PERSISTENT_BIT | GL_MAP_COHERENT_BIT;
        GLES.glBufferStorageEXT(GL_COPY_WRITE_BUFFER, static_cast<GLsizeiptr>(kArenaBytes), nullptr, map_flags);
        mapped = static_cast<unsigned char*>(
            GLES.glMapBufferRange(GL_COPY_WRITE_BUFFER, 0, static_cast<GLsizeiptr>(kArenaBytes), map_flags));
        if (mapped) {
            persistent = true;
        } else {
            // The buffer may already hold immutable storage from the call above.
            // glBufferData/glBufferSubData are not valid on that object, so drop
            // it and build a fresh mutable buffer for the arena fallback.
            LOG_W_FORCE("secco-ring: persistent map failed, using arena with sub-upload");
            GLES.glDeleteBuffers(1, &buf);
            buf = 0;
            if (!secco_opt_enabled(SECCO_OPT_ARENA)) {
                SECCO_RAW_BUFFER_BIND(GL_COPY_WRITE_BUFFER, static_cast<GLuint>(prev));
                return false;
            }
            GLES.glGenBuffers(1, &buf);
            if (!buf) {
                SECCO_RAW_BUFFER_BIND(GL_COPY_WRITE_BUFFER, static_cast<GLuint>(prev));
                return false;
            }
            SECCO_RAW_BUFFER_BIND(GL_COPY_WRITE_BUFFER, buf);
        }
    }
    if (!persistent) {
        GLES.glBufferData(GL_COPY_WRITE_BUFFER, static_cast<GLsizeiptr>(kArenaBytes), nullptr, GL_DYNAMIC_DRAW);
        GLint real_size = 0;
        GLES.glGetBufferParameteriv(GL_COPY_WRITE_BUFFER, GL_BUFFER_SIZE, &real_size);
        if (real_size < static_cast<GLint>(kArenaBytes)) {
            LOG_W_FORCE("secco-ring: arena allocation failed (wanted %zu bytes, got %d)", kArenaBytes, real_size);
            SECCO_RAW_BUFFER_BIND(GL_COPY_WRITE_BUFFER, static_cast<GLuint>(prev));
            GLES.glDeleteBuffers(1, &buf);
            return false;
        }
    }

    SECCO_RAW_BUFFER_BIND(GL_COPY_WRITE_BUFFER, static_cast<GLuint>(prev));

    t_ring.buffer = buf;
    t_ring.mapped = mapped;
    t_ring.persistent = persistent;
    t_ring.current = 0;
    for (int i = 0; i < kSlices; ++i) {
        t_ring.slices[i].used = 0;
        t_ring.slices[i].fence = nullptr;
    }
    t_ring.inited = true;
    LOG_V("secco-ring: arena ready mode=%s size=%zu", persistent ? "persistent" : "arena", kArenaBytes);
    return true;
}

bool fence_signalled(GLsync fence) {
    // A missing fence is never treated as signalled: reuse would be unsafe.
    if (!fence || !GLES.glClientWaitSync) return false;
    const GLenum r = GLES.glClientWaitSync(fence, 0, 0);
    return r == GL_ALREADY_SIGNALED || r == GL_CONDITION_SATISFIED;
}

} // namespace

extern "C" int secco_ring_enabled(void)
{
    return wanted_mode() != 0;
}

extern "C" int secco_ring_persistent_active(void)
{
    return wanted_mode() == 2;
}

extern "C" void secco_ring_context_reset(void)
{
    // Names belong to the context that is no longer current. Forgetting them is
    // enough: deleting through the wrong context would touch someone else's
    // object, and a destroyed context already freed its own.
    memset(&t_ring, 0, sizeof(t_ring));
    t_ring.owner_ctx = current_ctx_id();
    t_ring.checked_ctx = true;
}

extern "C" int secco_ring_upload(size_t bytes, size_t alignment, const void* data, GLuint* out_buffer,
                                 GLintptr* out_offset)
{
    const int mode = wanted_mode();
    if (mode == 0 || !data || bytes == 0 || bytes > kSliceBytes || !out_buffer || !out_offset) return 0;

    if (!t_ring.checked_ctx) {
        t_ring.owner_ctx = current_ctx_id();
        t_ring.checked_ctx = true;
    } else if (t_ring.owner_ctx != current_ctx_id()) {
        reset_state();
    }
    if (!t_ring.inited) {
        if (t_ring.failed) {
            g_fallbacks.fetch_add(1, std::memory_order_relaxed);
            return 0;
        }
        if (!init_ring(mode)) {
            t_ring.failed = true;
            g_fallbacks.fetch_add(1, std::memory_order_relaxed);
            return 0;
        }
    }

    if (alignment == 0) alignment = 1;
    // The mask below needs a power of two and no larger than the slice.
    if ((alignment & (alignment - 1)) != 0 || alignment > kSliceBytes) return 0;
    const size_t align = alignment;
    slice_t& cur = t_ring.slices[t_ring.current];
    size_t start = (cur.used + align - 1) & ~(align - 1);
    if (start > kSliceBytes || bytes > kSliceBytes - start) {
        // Leave this slice: record a fence so the GPU's use of it can be tracked,
        // then advance to the next slice. Never wait: if the next slice is still
        // in flight, the caller uses the legacy path for this upload.
        //
        // Keep an already recorded fence: every command that reads this slice was
        // submitted before that fence, so it still covers them. A failed fence
        // creation keeps the slice from being left, so it can never be reused
        // without a fence.
        if (cur.used > 0 && cur.fence == nullptr) {
            cur.fence = GLES.glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
            if (cur.fence == nullptr) {
                g_fallbacks.fetch_add(1, std::memory_order_relaxed);
                return 0;
            }
        }
        const int next = (t_ring.current + 1) % kSlices;
        slice_t& ns = t_ring.slices[next];
        if (ns.used > 0 && !fence_signalled(ns.fence)) {
            g_fallbacks.fetch_add(1, std::memory_order_relaxed);
            return 0;
        }
        if (ns.fence) {
            GLES.glDeleteSync(ns.fence);
            ns.fence = nullptr;
        }
        ns.used = 0;
        t_ring.current = next;
        g_wraps.fetch_add(1, std::memory_order_relaxed);
        start = 0;
    }

    const size_t offset = static_cast<size_t>(t_ring.current) * kSliceBytes + start;
    if (t_ring.persistent) {
        memcpy(t_ring.mapped + offset, data, bytes);
    } else {
        GLint prev = 0;
        GLES.glGetIntegerv(GL_COPY_WRITE_BUFFER_BINDING, &prev);
        SECCO_RAW_BUFFER_BIND(GL_COPY_WRITE_BUFFER, t_ring.buffer);
        GLES.glBufferSubData(GL_COPY_WRITE_BUFFER, static_cast<GLintptr>(offset), static_cast<GLsizeiptr>(bytes), data);
        SECCO_RAW_BUFFER_BIND(GL_COPY_WRITE_BUFFER, static_cast<GLuint>(prev));
    }

    t_ring.slices[t_ring.current].used = start + bytes;
    *out_buffer = t_ring.buffer;
    *out_offset = static_cast<GLintptr>(offset);
    g_uploads.fetch_add(1, std::memory_order_relaxed);
    g_bytes.fetch_add(bytes, std::memory_order_relaxed);
    return 1;
}

extern "C" void secco_ring_get_stats(unsigned long long* uploads, unsigned long long* bytes,
                                     unsigned long long* wraps, unsigned long long* fallbacks, int* mode)
{
    if (uploads) *uploads = g_uploads.load(std::memory_order_relaxed);
    if (bytes) *bytes = g_bytes.load(std::memory_order_relaxed);
    if (wraps) *wraps = g_wraps.load(std::memory_order_relaxed);
    if (fallbacks) *fallbacks = g_fallbacks.load(std::memory_order_relaxed);
    if (mode) {
        int m = wanted_mode();
        if (m == 2 && !driver_persistent_capable()) m = 0;
        *mode = m;
    }
}
