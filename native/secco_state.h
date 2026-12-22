// Secco extra state-change filter.
// SPDX-License-Identifier: LGPL-2.1-only
//
// Frontend wrapper state that MobileGlues forwards on every call: depth, blend,
// cull, front face, scissor, polygon offset, line width, color mask, clear
// depth/stencil, stencil state. Only active with seccoOptState; when off every
// call reaches the driver as before.
//
// Values are compared byte-for-byte with the last value sent to the driver.
// The cache is dropped on context switch. Internal paths that write these
// values directly restore them before returning; FSR1 changes viewport and
// clear color, which are deliberately not cached here.
#ifndef SECCO_STATE_H
#define SECCO_STATE_H

#include <stddef.h>

enum secco_state_slot {
    SECCO_STATE_DEPTH_FUNC = 0,
    SECCO_STATE_DEPTH_MASK,
    SECCO_STATE_DEPTH_RANGE,
    SECCO_STATE_COLOR_MASK,
    SECCO_STATE_BLEND_FUNC,
    SECCO_STATE_BLEND_FUNC_SEPARATE,
    SECCO_STATE_BLEND_EQUATION,
    SECCO_STATE_BLEND_EQUATION_SEPARATE,
    SECCO_STATE_CULL_FACE,
    SECCO_STATE_FRONT_FACE,
    SECCO_STATE_POLYGON_OFFSET,
    SECCO_STATE_LINE_WIDTH,
    SECCO_STATE_SCISSOR,
    SECCO_STATE_CLEAR_DEPTH,
    SECCO_STATE_CLEAR_STENCIL,
    SECCO_STATE_STENCIL_FUNC,
    SECCO_STATE_STENCIL_FUNC_SEPARATE,
    SECCO_STATE_STENCIL_MASK,
    SECCO_STATE_STENCIL_MASK_SEPARATE,
    SECCO_STATE_STENCIL_OP,
    SECCO_STATE_STENCIL_OP_SEPARATE,
    SECCO_STATE_SLOT_COUNT
};

#ifdef __cplusplus
extern "C" {
#endif

// Returns nonzero when the new value equals the last value sent to the driver
// (the caller can skip the driver call). Updates the cache otherwise.
int secco_state_skip(int slot, const void* value, size_t size);

void secco_state_reset(void);

// Number of skipped calls, for diagnostics.
unsigned long long secco_state_skips(void);

#ifdef __cplusplus
}
#endif

#endif // SECCO_STATE_H
