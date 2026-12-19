// Secco diagnostic options and state shadows.
// SPDX-License-Identifier: LGPL-2.1-only
#include "secco_opts.h"

#include "config.h"
#include "secco_prof.h"
#include "../includes.h"
#include "../gl/log.h"
#include "../gl/secco_ring.h"
#include "../gl/secco_state.h"
#include "../gles/loader.h"

#include <atomic>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#ifndef GL_PARAMETER_BUFFER
#define GL_PARAMETER_BUFFER 0x80EE
#endif

namespace {
std::atomic<uint32_t> g_mask{0};
std::atomic<uint64_t> g_total[SECCO_STAT_COUNT];
std::atomic<uint64_t> g_skipped[SECCO_STAT_COUNT];
std::atomic<bool> g_inited{false};
std::atomic<uint32_t> g_memlog_draws{0};

// Driver-side shadows. They are valid only while all binds go through the
// tracked functions. Every raw bind invalidates the matching shadow.
struct buffer_shadow_t {
    unsigned int target;
    unsigned int app;
    unsigned int real;
};
constexpr int kMaxShadowBuffers = 16;
int g_vao_valid = 0;
unsigned int g_vao_app = 0;
int g_fbo_draw_valid = 0;
unsigned int g_fbo_draw = 0;
int g_fbo_read_valid = 0;
unsigned int g_fbo_read = 0;
buffer_shadow_t g_buf_shadow[kMaxShadowBuffers];
int g_buf_shadow_count = 0;

int env_flag(int bit)
{
    const char* env = getenv("SECCO_OPTS");
    if (env != nullptr && env[0] != '\0') {
        return (static_cast<uint32_t>(strtoul(env, nullptr, 0)) >> bit) & 1u;
    }
    static const char* const keys[] = {
        "seccoOptVao", "seccoOptFbo", "seccoOptBuffer", "seccoOptUniform",
        "seccoOptTexSub", "seccoOptClear", "seccoOptDraw", "seccoOptMemLog",
        "seccoOptProf", "seccoOptGpuTimer",
        "seccoOptMdi", "seccoOptState", "seccoOptPersistent", "seccoOptArena",
    };
    if (bit < 0 || bit >= 14) return 0;
    int v = secco_config_get_flag(keys[bit]);
    return v > 0 ? 1 : 0;
}

void read_mem(const char* key, unsigned long long* out)
{
    *out = 0;
    FILE* f = fopen("/proc/self/status", "r");
    if (!f) return;
    char line[256];
    const size_t klen = strlen(key);
    while (fgets(line, sizeof(line), f)) {
        if (strncmp(line, key, klen) == 0) {
            *out = strtoull(line + klen, nullptr, 10);
            break;
        }
    }
    fclose(f);
}

void log_mem_if_due()
{
    if (!secco_opt_enabled(SECCO_OPT_MEMLOG)) return;
    uint32_t n = g_memlog_draws.fetch_add(1, std::memory_order_relaxed) + 1;
    if (n % 600 != 0) return;
    unsigned long long rss = 0, hwm = 0, vm = 0, threads = 0;
    read_mem("VmRSS:", &rss);
    read_mem("VmHWM:", &hwm);
    read_mem("VmSize:", &vm);
    read_mem("Threads:", &threads);
    __android_log_print(ANDROID_LOG_INFO, RENDERERNAME,
                        "[secco-mem] draws=%u rss_kb=%llu hwm_kb=%llu vm_kb=%llu threads=%llu vao_skip=%llu/%llu "
                        "fbo_skip=%llu/%llu buf_skip=%llu/%llu",
                        n, rss, hwm, vm, threads,
                        (unsigned long long)g_skipped[SECCO_STAT_VAO].load(),
                        (unsigned long long)g_total[SECCO_STAT_VAO].load(),
                        (unsigned long long)g_skipped[SECCO_STAT_FBO].load(),
                        (unsigned long long)g_total[SECCO_STAT_FBO].load(),
                        (unsigned long long)g_skipped[SECCO_STAT_BUFFER].load(),
                        (unsigned long long)g_total[SECCO_STAT_BUFFER].load());
}
} // namespace

extern "C" void secco_opts_init(void)
{
    if (g_inited.exchange(true)) return;
    uint32_t mask = 0;
    for (int bit = 0; bit < 14; ++bit) {
        if (env_flag(bit)) mask |= (1u << bit);
    }
    g_mask.store(mask);
    for (int i = 0; i < SECCO_STAT_COUNT; ++i) {
        g_total[i].store(0);
        g_skipped[i].store(0);
    }
    secco_prof_init();
}

extern "C" uint32_t secco_opts_mask(void)
{
    if (!g_inited.load()) secco_opts_init();
    return g_mask.load(std::memory_order_relaxed);
}

extern "C" int secco_opt_enabled(int bit)
{
    if (bit < 0 || bit > 31) return 0;
    return (secco_opts_mask() >> bit) & 1u;
}

extern "C" void secco_opts_log(void)
{
    uint32_t m = secco_opts_mask();
    __android_log_print(ANDROID_LOG_INFO, RENDERERNAME,
                        "[secco] opts=0x%x vao=%u fbo=%u buffer=%u uniform=%u texsub=%u clear=%u draw=%u memlog=%u "
                        "prof=%u gputimer=%u mdi=%u state=%u persistent=%u arena=%u",
                        m, (m >> SECCO_OPT_VAO) & 1u, (m >> SECCO_OPT_FBO) & 1u,
                        (m >> SECCO_OPT_BUFFER) & 1u, (m >> SECCO_OPT_UNIFORM) & 1u,
                        (m >> SECCO_OPT_TEXSUB) & 1u, (m >> SECCO_OPT_CLEAR) & 1u,
                        (m >> SECCO_OPT_DRAW) & 1u, (m >> SECCO_OPT_MEMLOG) & 1u,
                        (m >> SECCO_OPT_PROF) & 1u, (m >> SECCO_OPT_GPUTIMER) & 1u,
                        (m >> SECCO_OPT_MDI) & 1u, (m >> SECCO_OPT_STATE) & 1u,
                        (m >> SECCO_OPT_PERSIST) & 1u, (m >> SECCO_OPT_ARENA) & 1u);
}

extern "C" void secco_stat_total(int kind)
{
    if (kind < 0 || kind >= SECCO_STAT_COUNT) return;
    g_total[kind].fetch_add(1, std::memory_order_relaxed);
    if (kind == SECCO_STAT_DRAW) log_mem_if_due();
}

extern "C" void secco_stat_skip(int kind)
{
    if (kind < 0 || kind >= SECCO_STAT_COUNT) return;
    g_skipped[kind].fetch_add(1, std::memory_order_relaxed);
}

extern "C" void secco_stats_reset(void)
{
    for (int i = 0; i < SECCO_STAT_COUNT; ++i) {
        g_total[i].store(0);
        g_skipped[i].store(0);
    }
    g_memlog_draws.store(0);
    secco_prof_reset();
}

extern "C" __attribute__((visibility("default"))) const char* mg_secco_get_stats(void)
{
    static char out[1400];
    unsigned long long rss = 0, hwm = 0, vm = 0, threads = 0;
    read_mem("VmRSS:", &rss);
    read_mem("VmHWM:", &hwm);
    read_mem("VmSize:", &vm);
    read_mem("Threads:", &threads);
    snprintf(out, sizeof(out),
             "{\"opts\":%u,"
             "\"vao_total\":%llu,\"vao_skipped\":%llu,"
             "\"fb_total\":%llu,\"fb_skipped\":%llu,"
             "\"buf_total\":%llu,\"buf_skipped\":%llu,"
             "\"buf_uniform_total\":%llu,\"buf_uniform_skipped\":%llu,"
             "\"texsub_total\":%llu,\"texsub_skipped\":%llu,"
             "\"clear_total\":%llu,\"clear_skipped\":%llu,"
             "\"draw_total\":%llu,\"draw_skipped\":%llu,"
             "\"rss_kb\":%llu,\"hwm_kb\":%llu,\"vm_kb\":%llu,\"threads\":%llu}",
             secco_opts_mask(),
             (unsigned long long)g_total[SECCO_STAT_VAO].load(),
             (unsigned long long)g_skipped[SECCO_STAT_VAO].load(),
             (unsigned long long)g_total[SECCO_STAT_FBO].load(),
             (unsigned long long)g_skipped[SECCO_STAT_FBO].load(),
             (unsigned long long)g_total[SECCO_STAT_BUFFER].load(),
             (unsigned long long)g_skipped[SECCO_STAT_BUFFER].load(),
             (unsigned long long)g_total[SECCO_STAT_UNIFORM].load(),
             (unsigned long long)g_skipped[SECCO_STAT_UNIFORM].load(),
             (unsigned long long)g_total[SECCO_STAT_TEXSUB].load(),
             (unsigned long long)g_skipped[SECCO_STAT_TEXSUB].load(),
             (unsigned long long)g_total[SECCO_STAT_CLEAR].load(),
             (unsigned long long)g_skipped[SECCO_STAT_CLEAR].load(),
             (unsigned long long)g_total[SECCO_STAT_DRAW].load(),
             (unsigned long long)g_skipped[SECCO_STAT_DRAW].load(),
             rss, hwm, vm, threads);
    return out;
}

void secco_context_reset(void)
{
    g_vao_valid = 0;
    g_fbo_draw_valid = 0;
    g_fbo_read_valid = 0;
    g_buf_shadow_count = 0;
    extern void mg_secco_uniform_cache_reset(void);
    mg_secco_uniform_cache_reset();
    secco_prof_context_reset();
    secco_ring_context_reset();
    secco_state_reset();
}

extern "C" __attribute__((visibility("default"))) const char* mg_secco_get_caps(void)
{
    static char out[1400];
    const int major = g_gles_caps.major;
    const int minor = g_gles_caps.minor;
    const int has_es31 = (major > 3) || (major == 3 && minor >= 1);
    const int has_es32 = (major > 3) || (major == 3 && minor >= 2);
    const int mdi = (g_gles_caps.GL_EXT_multi_draw_indirect != 0 && GLES.glMultiDrawElementsIndirectEXT != nullptr) ? 1 : 0;
    const int mdi_arrays = (g_gles_caps.GL_EXT_multi_draw_indirect != 0 && GLES.glMultiDrawArraysIndirectEXT != nullptr) ? 1 : 0;
    const int buffer_storage = (g_gles_caps.GL_EXT_buffer_storage != 0 && GLES.glBufferStorageEXT != nullptr) ? 1 : 0;
    const int basevertex = ((g_gles_caps.GL_EXT_draw_elements_base_vertex || g_gles_caps.GL_OES_draw_elements_base_vertex || has_es32) &&
                            GLES.glDrawElementsBaseVertex != nullptr) ? 1 : 0;
    int ssbo_blocks = 0;
    if (has_es31 && GLES.glDispatchCompute && GLES.glGetIntegerv) {
        GLES.glGetIntegerv(GL_MAX_COMPUTE_SHADER_STORAGE_BLOCKS, &ssbo_blocks);
    }
    const int compute = (has_es31 && GLES.glDispatchCompute && ssbo_blocks >= 4) ? 1 : 0;
    unsigned long long ru = 0, rb = 0, rw = 0, rf = 0;
    int rmode = 0;
    secco_ring_get_stats(&ru, &rb, &rw, &rf, &rmode);
    snprintf(out, sizeof(out),
             "{\"opts\":%u,\"es_major\":%d,\"es_minor\":%d,\"mdi\":%d,\"mdi_arrays\":%d,"
             "\"compute\":%d,\"ssbo_blocks\":%d,\"buffer_storage\":%d,\"basevertex\":%d,"
             "\"ring_mode\":%d,\"ring_uploads\":%llu,\"ring_bytes\":%llu,\"ring_wraps\":%llu,\"ring_fallbacks\":%llu,"
             "\"state_skips\":%llu,\"state_opt\":%u,\"mdi_opt\":%u,\"persistent_opt\":%u,\"arena_opt\":%u}",
             secco_opts_mask(), major, minor, mdi, mdi_arrays, compute, ssbo_blocks, buffer_storage, basevertex,
             rmode, ru, rb, rw, rf, secco_state_skips(),
             (secco_opts_mask() >> SECCO_OPT_STATE) & 1u, (secco_opts_mask() >> SECCO_OPT_MDI) & 1u,
             (secco_opts_mask() >> SECCO_OPT_PERSIST) & 1u, (secco_opts_mask() >> SECCO_OPT_ARENA) & 1u);
    return out;
}

int secco_shadow_vao_try_skip(unsigned int app_vao)
{
    return g_vao_valid && g_vao_app == app_vao;
}

void secco_shadow_vao_set(unsigned int app_vao)
{
    g_vao_valid = 1;
    g_vao_app = app_vao;
}

void secco_raw_vao_bind(void)
{
    g_vao_valid = 0;
}

int secco_shadow_fbo_try_skip(unsigned int target, unsigned int draw_fb)
{
    if (target == GL_READ_FRAMEBUFFER) {
        return g_fbo_read_valid && g_fbo_read == draw_fb;
    }
    if (target == GL_DRAW_FRAMEBUFFER) {
        return g_fbo_draw_valid && g_fbo_draw == draw_fb;
    }
    // GL_FRAMEBUFFER sets both bindings.
    return g_fbo_draw_valid && g_fbo_read_valid && g_fbo_draw == draw_fb && g_fbo_read == draw_fb;
}

void secco_shadow_fbo_set(unsigned int target, unsigned int draw_fb)
{
    if (target == GL_READ_FRAMEBUFFER) {
        g_fbo_read_valid = 1;
        g_fbo_read = draw_fb;
    } else if (target == GL_DRAW_FRAMEBUFFER) {
        g_fbo_draw_valid = 1;
        g_fbo_draw = draw_fb;
    } else {
        g_fbo_draw_valid = g_fbo_read_valid = 1;
        g_fbo_draw = g_fbo_read = draw_fb;
    }
}

void secco_shadow_fbo_invalidate(void)
{
    g_fbo_draw_valid = 0;
    g_fbo_read_valid = 0;
}

void secco_raw_fbo_bind(unsigned int target)
{
    if (target == GL_READ_FRAMEBUFFER) g_fbo_read_valid = 0;
    else if (target == GL_DRAW_FRAMEBUFFER) g_fbo_draw_valid = 0;
    else secco_shadow_fbo_invalidate();
}

int secco_shadow_buffer_try_skip(unsigned int target, unsigned int app_buf, unsigned int real_buf)
{
    // The element array binding belongs to the VAO, and the parameter buffer is
    // tracked only by the frontend. Neither is skipped.
    if (target == GL_ELEMENT_ARRAY_BUFFER || target == GL_PARAMETER_BUFFER) return 0;
    for (int i = 0; i < g_buf_shadow_count; ++i) {
        if (g_buf_shadow[i].target == target) {
            return g_buf_shadow[i].app == app_buf && g_buf_shadow[i].real == real_buf;
        }
    }
    return 0;
}

void secco_shadow_buffer_set(unsigned int target, unsigned int app_buf, unsigned int real_buf)
{
    if (target == GL_ELEMENT_ARRAY_BUFFER || target == GL_PARAMETER_BUFFER) return;
    for (int i = 0; i < g_buf_shadow_count; ++i) {
        if (g_buf_shadow[i].target == target) {
            g_buf_shadow[i].app = app_buf;
            g_buf_shadow[i].real = real_buf;
            return;
        }
    }
    if (g_buf_shadow_count < kMaxShadowBuffers) {
        buffer_shadow_t& s = g_buf_shadow[g_buf_shadow_count++];
        s.target = target;
        s.app = app_buf;
        s.real = real_buf;
    }
}

void secco_raw_buffer_bind(unsigned int target)
{
    for (int i = 0; i < g_buf_shadow_count; ++i) {
        if (g_buf_shadow[i].target == target) {
            g_buf_shadow[i].target = 0;
            g_buf_shadow[i].app = 0;
            g_buf_shadow[i].real = 0;
        }
    }
}
