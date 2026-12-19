// Secco internal upload ring (single large arena + optional persistent map).
// SPDX-License-Identifier: LGPL-2.1-only
//
// Only driver-internal transient buffers use this ring: multi-draw indirect
// command lists and rebased index streams produced by the frontend. Application
// buffer objects are never sub-allocated here, so their GL semantics (size,
// mapping, readback, deletion) stay untouched.
//
// The ring is a single GL buffer split into three slices. A slice is never
// reused until the fence recorded when it was left has signalled, so the CPU
// cannot write over data the GPU is still reading. If the next slice is still
// in use, the upload returns 0 and the caller uses the unmodified legacy path.
//
// Modes:
//   seccoOptArena only     -> single arena buffer, uploads with glBufferSubData.
//   seccoOptPersistent     -> single arena buffer with EXT_buffer_storage,
//                             mapped once and written directly (coherent).
// If persistent mapping is requested but unsupported by the driver, the upload
// falls back to the arena when seccoOptArena is also on, otherwise to legacy.
#ifndef SECCO_RING_H
#define SECCO_RING_H

#include <stddef.h>
#include <stdint.h>
#include <GLES3/gl32.h>

#ifdef __cplusplus
extern "C" {
#endif

// Nonzero when at least one ring flag is on.
int secco_ring_enabled(void);
// Nonzero when the ring will map the arena persistently (flag on and driver
// supports EXT_buffer_storage).
int secco_ring_persistent_active(void);

// Reserve `bytes` (aligned up to `alignment`, must be a power of two) in the
// ring and copy `data` into it. On success writes the ring buffer name and the
// byte offset of the upload and returns 1. On failure returns 0 and the caller
// must use the legacy path. Never blocks: an in-flight slice means fallback.
int secco_ring_upload(size_t bytes, size_t alignment, const void* data, GLuint* out_buffer, GLintptr* out_offset);

void secco_ring_context_reset(void);

// Counters for diagnostics: mode 0 = disabled, 1 = arena, 2 = persistent.
void secco_ring_get_stats(unsigned long long* uploads, unsigned long long* bytes, unsigned long long* wraps,
                          unsigned long long* fallbacks, int* mode);

#ifdef __cplusplus
}
#endif

#endif // SECCO_RING_H
