// Secco native memory manager (category 8).
// SPDX-License-Identifier: LGPL-2.1-only
//
// Owns the category 8 native memory path:
//   - a size-class slab allocator for frequent, similar-sized native blocks
//     (TextureObject records are the main call site); larger blocks fall back
//     to a tracked native allocation;
//   - tracked GPU allocation estimates for buffers (exact sizes) and textures
//     (format-based estimates) used by the optional soft memory budget;
//   - safe idle trimming of slab memory at frame boundaries.
//
// Every feature is flag-gated in config/secco_opts.h and defaults to OFF. When
// the mempool flag is OFF, secco_mem_alloc/free are plain malloc/free and the
// slab stats stay zero. No application-owned GL texture or buffer is ever
// deleted here.
#ifndef SECCO_MEM_H
#define SECCO_MEM_H

#include <stddef.h>
#include <stdint.h>
#include <GLES3/gl32.h>

#ifdef __cplusplus
extern "C" {
#endif

// Allocate/free native memory. When SECCO_OPT_MEMPOOL is on, blocks up to the
// largest slab class come from the slab allocator, larger requests get a
// tracked native block. Both accept nullptr on free.
void* secco_mem_alloc(size_t size);
void secco_mem_free(void* ptr);

// Remaining bytes per texel for a GL internal format, or 0 when this layer does
// not know the format (unknown formats are never guessed).
size_t secco_mem_format_bytes(GLenum internal_format);

// Tracked GPU allocation estimate updates. No-op unless SECCO_OPT_MEMBUDGET is
// on. Deltas may be negative (reallocation or deletion).
void secco_mem_note_texture_bytes(long long delta);
void secco_mem_note_buffer_bytes(long long delta);

// Frame boundary (called after a presented frame). Trims empty slabs when the
// clean flag is on and checks the soft budget when the budget flag is on.
void secco_mem_frame_end(void);

// JSON with slab and tracking counters. Exported for benchmark tools.
const char* mg_secco_get_memory(void);

#ifdef __cplusplus
}
#endif

#endif // SECCO_MEM_H
