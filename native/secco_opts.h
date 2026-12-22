// Secco diagnostic options and state shadows.
// SPDX-License-Identifier: LGPL-2.1-only
//
// Each Secco optimization can be switched on and off independently so that a
// slowdown can be attributed to one optimization on a real device.
// Bit values match config.json keys (seccoOptVao, ...) and the SECCO_OPTS env
// var. Default is OFF for every optimization: a build with no flags is the
// unmodified MobileGlues behavior.
#ifndef SECCO_OPTS_H
#define SECCO_OPTS_H

#include <stdint.h>

enum {
    SECCO_OPT_VAO = 0,
    SECCO_OPT_FBO = 1,
    SECCO_OPT_BUFFER = 2,
    SECCO_OPT_UNIFORM = 3,
    SECCO_OPT_TEXSUB = 4,
    SECCO_OPT_CLEAR = 5,
    SECCO_OPT_DRAW = 6,
    SECCO_OPT_MEMLOG = 7,
    SECCO_OPT_PROF = 8,
    SECCO_OPT_GPUTIMER = 9,
    // Drawing engine (category 1) flags. All default to OFF.
    SECCO_OPT_MDI = 10,      // prefer glMultiDrawElementsIndirectEXT when available
    SECCO_OPT_STATE = 11,    // skip repeated depth/blend/cull/scissor/clear state calls
    SECCO_OPT_PERSIST = 12,  // persistent-mapped internal upload ring (needs EXT_buffer_storage)
    SECCO_OPT_ARENA = 13,    // single large arena for internal command/index uploads
    // Upload and texture optimizations (category 2). All default to OFF.
    SECCO_OPT_TEXREDUNDANT = 14,  // skip glTexSubImage2D when identical pixels are re-uploaded
    SECCO_OPT_BUFORPHAN = 15,     // orphan existing buffers on glBufferData to avoid GPU stalls
    // Upload budget (category 3). Default OFF.
    SECCO_OPT_UPLOADBUDGET = 16,  // per-frame upload byte budget with deferred replay
    // Frame limiter (category 5). Default OFF.
    SECCO_OPT_FPSLIMIT = 17,      // sleep in the swap path to hold the target FPS
    // Memory management (category 8). All default to OFF.
    SECCO_OPT_MEMPOOL = 18,       // native slab allocator for fixed-size renderer records
    SECCO_OPT_ZERODRAW = 19,      // reuse render-path scratch buffers instead of per-call vectors
    SECCO_OPT_MEMCLEAN = 20,      // safe idle trim of empty native slabs at frame boundary
    SECCO_OPT_MEMBUDGET = 21,     // track GPU allocation estimate and apply a soft budget
};

enum {
    SECCO_STAT_VAO = 0,
    SECCO_STAT_FBO,
    SECCO_STAT_BUFFER,
    SECCO_STAT_UNIFORM,
    SECCO_STAT_TEXSUB,
    SECCO_STAT_CLEAR,
    SECCO_STAT_DRAW,
    SECCO_STAT_COUNT
};

#ifdef __cplusplus
extern "C" {
#endif

void secco_opts_init(void);
uint32_t secco_opts_mask(void);
int secco_opt_enabled(int bit);
// Target FPS from config.json (30, 45 or 60). Returns 0 when the limiter is off.
int secco_fps_limit_target(void);
void secco_opts_log(void);
void secco_stat_total(int kind);
void secco_stat_skip(int kind);
void secco_stats_reset(void);

// Telemetry counters for renderer call usage. These are measurement only:
// they do not change GL behavior. All are thread-safe atomics.
void secco_tel_mdi_call(void);
void secco_tel_mdi_served(void);
void secco_tel_mdi_fallback_total(void);
void secco_tel_mdi_fallback_no_ibo(void);
void secco_tel_mdi_fallback_probe(void);
void secco_tel_mdi_fallback_alloc(void);
void secco_tel_mdi_backend(int backend);
void secco_tel_buf_orphan(void);
void secco_tel_buf_reuse(void);
void secco_tel_tex_bind_total(void);
void secco_tel_tex_bind_skipped(void);
void secco_tel_tex_upload_total(void);
void secco_tel_tex_upload_skipped_redundant(void);
void secco_tel_tex_upload_skipped_zero(void);
void secco_tel_state_total(void);
void secco_tel_context_reset(void);
void secco_telemetry_reset(void);

// Returns a JSON string with counters and memory readings. Exported.
const char* mg_secco_get_stats(void);

// Returns a JSON string with driver capability detection (multi-draw indirect,
// compute/SSBO, buffer storage) and ring/state cache counters. Exported.
const char* mg_secco_get_caps(void);

#ifdef __cplusplus
}

// Reset all driver-side shadows (context switch).
void secco_context_reset(void);

// Shadow helpers for the skipped binds. A shadow is only valid while no code
// path binds directly through GLES. The raw wrappers below invalidate it.
int secco_shadow_vao_try_skip(unsigned int app_vao);
void secco_shadow_vao_set(unsigned int app_vao);
void secco_raw_vao_bind(void);

int secco_shadow_fbo_try_skip(unsigned int target, unsigned int draw_fb);
void secco_shadow_fbo_set(unsigned int target, unsigned int draw_fb);
void secco_shadow_fbo_invalidate(void);
void secco_raw_fbo_bind(unsigned int target);

int secco_shadow_buffer_try_skip(unsigned int target, unsigned int app_buf, unsigned int real_buf);
void secco_shadow_buffer_set(unsigned int target, unsigned int app_buf, unsigned int real_buf);
void secco_raw_buffer_bind(unsigned int target);

// Every direct driver bind goes through these macros so the matching shadow is
// invalidated before the driver binding changes out of the tracked path.
#define SECCO_RAW_VAO_BIND(v)                                                                                          \
    do {                                                                                                               \
        secco_raw_vao_bind();                                                                                          \
        GLES.glBindVertexArray(v);                                                                                     \
    } while (0)
#define SECCO_RAW_FBO_BIND(t, v)                                                                                       \
    do {                                                                                                               \
        secco_raw_fbo_bind(t);                                                                                         \
        GLES.glBindFramebuffer((t), (v));                                                                              \
    } while (0)
#define SECCO_RAW_BUFFER_BIND(t, v)                                                                                    \
    do {                                                                                                               \
        secco_raw_buffer_bind(t);                                                                                      \
        GLES.glBindBuffer((t), (v));                                                                                   \
    } while (0)
#endif

#endif // SECCO_OPTS_H
