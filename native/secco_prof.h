// Secco chunk pipeline profiler.
// SPDX-License-Identifier: LGPL-2.1-only
//
// Measurement layer only. It never changes GL behavior. Every hook returns at
// once unless the SECCO_OPT_PROF bit is set, so a build without the flag runs
// the same driver calls as upstream MobileGlues.
//
// What it measures:
//   - frame time distribution from presented frames (p50/p90/p99, 1% low),
//     split into frames with chunk-like buffer uploads and frames without;
//   - CPU time spent inside the driver for buffer allocation, sub-upload, map,
//     unmap and sync waits (glFinish, glClientWaitSync, glWaitSync);
//   - optional GPU time of buffer uploads through EXT_disjoint_timer_query;
//   - CPU time of JVM chunk builder threads and the render thread, read from
//     /proc/self/task (this process hosts both the launcher and the game JVM).
#ifndef SECCO_PROF_H
#define SECCO_PROF_H

#include <stddef.h>
#include <stdint.h>

enum {
    SECCO_PROF_BUF_ALLOC = 0,
    SECCO_PROF_BUF_SUB,
    SECCO_PROF_BUF_MAP,
    SECCO_PROF_BUF_UNMAP,
    SECCO_PROF_SYNC,
    SECCO_PROF_SWAP,
    SECCO_PROF_KIND_COUNT
};

#ifdef __cplusplus
extern "C" {
#endif

// PROF bit is on.
int secco_prof_enabled(void);
// PROF and GPUTIMER bits are both on and the driver can time uploads.
int secco_prof_gputimer_enabled(void);

void secco_prof_init(void);

// Monotonic clock in nanoseconds (same clock as the profiler).
uint64_t secco_prof_begin(void);
// Record one timed call. Call only when secco_prof_enabled() is true.
void secco_prof_end(int kind, uint64_t start_ns, size_t bytes);
void secco_prof_note_realloc(void);
void secco_prof_draw(int count);

// GPU timer query around one upload. Returns nonzero when a query started.
int secco_prof_gpu_begin(void);
void secco_prof_gpu_end(int started);

// Track application query state so the profiler never nests its own query
// inside an application's timer query.
void secco_prof_app_query_begin(void);
void secco_prof_app_query_end(void);

// Frame boundary, called after eglSwapBuffers* presents a frame.
void secco_prof_frame_end(void);

void secco_prof_reset(void);

// Cumulative counters and the last window summary as JSON. Exported.
const char* mg_secco_get_prof(void);

#ifdef __cplusplus
}

// Drop query state after a context change.
void secco_prof_context_reset(void);
#endif

#endif // SECCO_PROF_H
