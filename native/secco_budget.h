// Secco per-frame upload budget (category 3).
// SPDX-License-Identifier: LGPL-2.1-only
//
// Tracks bytes uploaded to the GPU per frame (buffer subdata and texture
// subimage). When the budget is exceeded, further buffer subdata uploads are
// deferred to the next frame instead of stalling the driver. Deferred uploads
// are replayed at the frame boundary (eglSwapBuffers). Default off.
#ifndef SECCO_BUDGET_H
#define SECCO_BUDGET_H

#include <stddef.h>
#include <stdint.h>
#include <GLES3/gl32.h>

#ifdef __cplusplus
extern "C" {
#endif

int secco_budget_enabled(void);
size_t secco_budget_limit(void);

// Returns 1 if the upload fits in the remaining budget (and accounts for it),
// 0 if it should be deferred. Always 1 when the feature is off.
int secco_budget_try(size_t bytes);

void secco_budget_frame_reset(void);

// Defer a buffer subdata upload. data is copied internally.
void secco_budget_defer_buf(GLenum target, GLintptr offset, GLsizeiptr size, const void* data);

// Replay all deferred uploads. Called at frame boundary. Returns count.
int secco_budget_flush(void);

void secco_budget_context_reset(void);

#ifdef __cplusplus
}
#endif

#endif // SECCO_BUDGET_H
