// Secco chunk pipeline profiler.
// SPDX-License-Identifier: LGPL-2.1-only
//
// See secco_prof.h. Everything in this file is measurement only; with
// SECCO_OPT_PROF off every entry point falls out on the first atomic load.
#include "secco_prof.h"
#include "secco_opts.h"
#include "../includes.h"
#include "../gl/log.h"
#include "../gles/loader.h"

#include <algorithm>
#include <atomic>
#include <ctype.h>
#include <dirent.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <unistd.h>

#ifndef GL_TIME_ELAPSED_EXT
#define GL_TIME_ELAPSED_EXT 0x88BF
#endif
#ifndef GL_QUERY_RESULT_EXT
#define GL_QUERY_RESULT_EXT 0x8866
#endif
#ifndef GL_QUERY_RESULT_AVAILABLE_EXT
#define GL_QUERY_RESULT_AVAILABLE_EXT 0x8867
#endif

namespace {

constexpr int kRingSize = 512; // power of two, one window is <= this
constexpr int kDefaultWindowFrames = 300;
constexpr unsigned long long kDefaultUploadThresholdBytes = 64ull * 1024ull;
constexpr uint64_t kSamplerPeriodNs = 250ull * 1000000ull;
constexpr int kGpuQueries = 32;
constexpr int kMaxSampledThreads = 512;

struct frame_sample_t {
    uint64_t frame_ns;
    uint64_t upload_cpu_ns;
    uint64_t sync_ns;
    uint64_t swap_ns;
    uint64_t bytes;
    uint32_t draws;
    uint32_t upload_calls;
    uint32_t map_calls;
    uint32_t reallocs;
};

struct accum_t {
    uint64_t upload_cpu_ns;
    uint64_t sync_ns;
    uint64_t swap_ns;
    uint64_t bytes;
    uint32_t draws;
    uint32_t upload_calls;
    uint32_t map_calls;
    uint32_t reallocs;
};

struct thread_entry_t {
    int tid;
    uint64_t last_ticks;
    int cat; // 0 other, 1 render, 2 builder
};

// Cumulative counters (read by mg_secco_get_prof, written on the render thread).
uint64_t g_alloc_calls, g_alloc_bytes, g_alloc_reallocs;
uint64_t g_sub_calls, g_sub_bytes;
uint64_t g_map_calls, g_unmap_calls, g_flush_calls;
uint64_t g_sync_calls, g_sync_ns_total, g_sync_ns_max;
uint64_t g_draw_calls;
uint64_t g_frames_total;
uint64_t g_gpu_queries_total, g_gpu_ns_total;

// Window configuration.
uint32_t g_window_frames = kDefaultWindowFrames;
unsigned long long g_upload_threshold = kDefaultUploadThresholdBytes;

// State for the current frame.
uint64_t g_last_frame_ns = 0;
accum_t g_acc{};
frame_sample_t g_ring[kRingSize];
int g_ring_count = 0;
int g_ring_head = 0;
uint64_t g_win_gpu_ns = 0;

// Last completed window, for JSON.
double g_last_fps, g_last_p50_ms, g_last_p90_ms, g_last_p99_ms, g_last_low1_fps;
uint64_t g_last_win_frames;
uint64_t g_last_load_frames, g_last_idle_frames;
double g_last_load_p50_ms, g_last_load_p99_ms, g_last_load_low1_fps;
double g_last_idle_p50_ms, g_last_idle_p99_ms, g_last_idle_low1_fps;
double g_last_upload_cpu_ms_f, g_last_gpu_ms_f, g_last_sync_wait_ms_f;
double g_last_builder_busy_pct, g_last_builder_cpu_ms_s, g_last_render_cpu_ms_s;
uint32_t g_last_builder_threads;

// Application query tracking.
int g_app_query_depth = 0;

// GPU timer query pool.
bool g_gpu_pool_state = false; // false = not tried, true = usable
bool g_gpu_pool_failed = false;
GLuint g_gpu_ids[kGpuQueries];
bool g_gpu_in_use[kGpuQueries];
int g_gpu_open = 0; // index + 1 of the open query, 0 if none
int g_gpu_pending[kGpuQueries];
int g_gpu_pending_count = 0;

// Thread sampler.
thread_entry_t g_threads[kMaxSampledThreads];
int g_thread_count = 0;
uint64_t g_sampler_last_ns = 0;
uint64_t g_win_sampled_ns = 0;
uint64_t g_win_builder_cpu_ns = 0;
uint64_t g_win_render_cpu_ns = 0;
uint64_t g_win_builder_capacity_ns = 0; // sum of builder_threads * sample interval
uint64_t g_win_render_capacity_ns = 0;
uint32_t g_win_builder_threads_max = 0;
long g_clk_tck = 100;

uint64_t ticks_to_ns(uint64_t ticks) {
    return ticks * 1000000000ull / (uint64_t)(g_clk_tck > 0 ? g_clk_tck : 100);
}

void poll_gpu_queries() {
    for (int i = 0; i < g_gpu_pending_count;) {
        const int slot = g_gpu_pending[i];
        GLint avail = 0;
        GLES.glGetQueryObjectivEXT(g_gpu_ids[slot], GL_QUERY_RESULT_AVAILABLE_EXT, &avail);
        if (!avail) {
            ++i;
            continue;
        }
        GLint64 ns = 0;
        GLES.glGetQueryObjecti64vEXT(g_gpu_ids[slot], GL_QUERY_RESULT_EXT, &ns);
        if (ns > 0) {
            g_win_gpu_ns += (uint64_t)ns;
            g_gpu_ns_total += (uint64_t)ns;
        }
        g_gpu_in_use[slot] = false;
        g_gpu_pending[i] = g_gpu_pending[--g_gpu_pending_count];
    }
}

bool gpu_pool_ready() {
    if (g_gpu_pool_state) return true;
    if (g_gpu_pool_failed) return false;
    if (!g_gles_caps.GL_EXT_disjoint_timer_query || !GLES.glGenQueries || !GLES.glBeginQuery || !GLES.glEndQuery ||
        !GLES.glGetQueryObjectivEXT || !GLES.glGetQueryObjecti64vEXT) {
        g_gpu_pool_failed = true;
        return false;
    }
    GLES.glGenQueries(kGpuQueries, g_gpu_ids);
    g_gpu_pool_state = true;
    return true;
}

int classify_thread(const char* comm) {
    char low[32];
    size_t n = strlen(comm);
    if (n >= sizeof(low)) n = sizeof(low) - 1;
    for (size_t i = 0; i < n; ++i) low[i] = (char)tolower((unsigned char)comm[i]);
    low[n] = '\0';
    if (strstr(low, "render thread")) return 1;
    if (strstr(low, "chunk") || strstr(low, "sodium") || strstr(low, "builder")) return 2;
    return 0;
}

thread_entry_t* thread_slot(int tid) {
    for (int i = 0; i < g_thread_count; ++i) {
        if (g_threads[i].tid == tid) return &g_threads[i];
    }
    if (g_thread_count >= kMaxSampledThreads) return nullptr;
    thread_entry_t& e = g_threads[g_thread_count++];
    e.tid = tid;
    e.last_ticks = 0;
    e.cat = 0;
    return &e;
}

// Read utime+stime and comm of one thread. Returns false when the thread is gone.
bool read_thread_stat(int tid, unsigned long long* ticks, char* comm, size_t comm_size) {
    char path[64];
    snprintf(path, sizeof(path), "/proc/self/task/%d/stat", tid);
    FILE* f = fopen(path, "r");
    if (!f) return false;
    char buf[512];
    size_t len = fread(buf, 1, sizeof(buf) - 1, f);
    fclose(f);
    if (len == 0) return false;
    buf[len] = '\0';
    char* lpar = strchr(buf, '(');
    char* rpar = strrchr(buf, ')');
    if (!lpar || !rpar || rpar <= lpar) return false;
    size_t clen = (size_t)(rpar - lpar - 1);
    if (clen >= comm_size) clen = comm_size - 1;
    memcpy(comm, lpar + 1, clen);
    comm[clen] = '\0';
    // After ") " field 3 (state) is token 0. utime is field 14, stime field 15.
    char* tok[16];
    int nt = 0;
    char* save = nullptr;
    char* p = strtok_r(rpar + 1, " \t\n", &save);
    while (p && nt < 16) {
        tok[nt++] = p;
        p = strtok_r(nullptr, " \t\n", &save);
    }
    if (nt < 13) return false;
    *ticks = strtoull(tok[11], nullptr, 10) + strtoull(tok[12], nullptr, 10);
    return true;
}

void sample_threads(uint64_t now) {
    if (g_sampler_last_ns == 0) {
        g_sampler_last_ns = now;
        return;
    }
    uint64_t interval = now - g_sampler_last_ns;
    if (interval < kSamplerPeriodNs) return;
    g_sampler_last_ns = now;

    DIR* dir = opendir("/proc/self/task");
    if (!dir) return;
    uint32_t render_threads = 0;
    uint32_t builder_threads = 0;
    int visited[kMaxSampledThreads];
    int visited_count = 0;
    struct dirent* de;
    while ((de = readdir(dir)) != nullptr) {
        if (de->d_name[0] < '0' || de->d_name[0] > '9') continue;
        const int tid = atoi(de->d_name);
        if (tid <= 0) continue;
        unsigned long long ticks = 0;
        char comm[32];
        if (!read_thread_stat(tid, &ticks, comm, sizeof(comm))) continue;
        const int cat = classify_thread(comm);
        thread_entry_t* e = thread_slot(tid);
        if (!e) continue;
        if (visited_count < kMaxSampledThreads) visited[visited_count++] = tid;
        else continue;
        if (e->last_ticks != 0 && ticks >= e->last_ticks) {
            const uint64_t delta = ticks_to_ns(ticks - e->last_ticks);
            if (cat == 1) g_win_render_cpu_ns += delta;
            else if (cat == 2) g_win_builder_cpu_ns += delta;
        }
        e->last_ticks = ticks;
        e->cat = cat;
        if (cat == 1) ++render_threads;
        else if (cat == 2) ++builder_threads;
    }
    closedir(dir);

    // Forget threads that exited so the table does not fill up.
    for (int i = 0; i < g_thread_count;) {
        bool seen = false;
        for (int j = 0; j < visited_count; ++j) {
            if (g_threads[i].tid == visited[j]) {
                seen = true;
                break;
            }
        }
        if (!seen) g_threads[i] = g_threads[--g_thread_count];
        else ++i;
    }

    g_win_sampled_ns += interval;
    g_win_builder_capacity_ns += interval * (uint64_t)builder_threads;
    g_win_render_capacity_ns += interval * (uint64_t)render_threads;
    if (builder_threads > g_win_builder_threads_max) g_win_builder_threads_max = builder_threads;
}

double pct_ms(const uint64_t* sorted_ns, int n, int pct) {
    if (n <= 0) return 0.0;
    int idx = (int)((long long)n * pct / 100);
    if (idx >= n) idx = n - 1;
    return (double)sorted_ns[idx] / 1e6;
}

// 1% low FPS: average the slowest 1% of frames (at least one) then invert.
double low1_fps(const uint64_t* sorted_ns, int n) {
    if (n <= 0) return 0.0;
    int worst = n / 100;
    if (worst < 1) worst = 1;
    uint64_t sum = 0;
    for (int i = n - worst; i < n; ++i) sum += sorted_ns[i];
    const double avg = (double)sum / (double)worst;
    return avg > 0.0 ? 1e9 / avg : 0.0;
}

void log_window() {
    if (g_ring_count == 0) return;
    uint64_t all_ns[kRingSize];
    uint64_t load_ns[kRingSize];
    uint64_t idle_ns[kRingSize];
    int n_all = 0, n_load = 0, n_idle = 0;
    uint64_t total_ns = 0;
    uint64_t upload_cpu = 0, upload_bytes = 0, sync_ns = 0, sync_max = 0, swap_ns = 0;
    uint64_t alloc_calls = 0, sub_calls = 0, map_calls = 0, draws = 0, upload_calls = 0;

    for (int i = 0; i < g_ring_count; ++i) {
        const frame_sample_t& s = g_ring[i];
        all_ns[n_all++] = s.frame_ns;
        total_ns += s.frame_ns;
        upload_cpu += s.upload_cpu_ns;
        upload_bytes += s.bytes;
        sync_ns += s.sync_ns;
        if (s.sync_ns > sync_max) sync_max = s.sync_ns;
        swap_ns += s.swap_ns;
        draws += s.draws;
        upload_calls += s.upload_calls;
        map_calls += s.map_calls;
        alloc_calls += s.reallocs;
        if (s.bytes >= g_upload_threshold) load_ns[n_load++] = s.frame_ns;
        else idle_ns[n_idle++] = s.frame_ns;
        // alloc and sub calls are folded into upload_calls.
        sub_calls += 0;
    }
    (void)alloc_calls;
    (void)sub_calls;
    std::sort(all_ns, all_ns + n_all);
    std::sort(load_ns, load_ns + n_load);
    std::sort(idle_ns, idle_ns + n_idle);

    const int frames = n_all;
    const double fps = total_ns > 0 ? (double)frames * 1e9 / (double)total_ns : 0.0;
    const double p50 = pct_ms(all_ns, n_all, 50);
    const double p90 = pct_ms(all_ns, n_all, 90);
    const double p99 = pct_ms(all_ns, n_all, 99);
    const double l1 = low1_fps(all_ns, n_all);
    const double lp50 = pct_ms(load_ns, n_load, 50);
    const double lp99 = pct_ms(load_ns, n_load, 99);
    const double ll1 = low1_fps(load_ns, n_load);
    const double ip50 = pct_ms(idle_ns, n_idle, 50);
    const double ip99 = pct_ms(idle_ns, n_idle, 99);
    const double il1 = low1_fps(idle_ns, n_idle);

    const uint64_t window_ns = g_last_frame_ns > 0 ? total_ns : 1;
    double busy_pct = 0.0;
    if (g_win_builder_capacity_ns > 0) {
        busy_pct = 100.0 * (double)g_win_builder_cpu_ns / (double)g_win_builder_capacity_ns;
    }
    const double sampled_s = (double)g_win_sampled_ns / 1e9;
    const double builder_ms_s = sampled_s > 0 ? (double)g_win_builder_cpu_ns / 1e6 / sampled_s : 0.0;
    const double render_ms_s = sampled_s > 0 ? (double)g_win_render_cpu_ns / 1e6 / sampled_s : 0.0;

    __android_log_print(
        ANDROID_LOG_INFO, RENDERERNAME,
        "[secco-prof] win frames=%d fps=%.1f p50_ms=%.2f p90_ms=%.2f p99_ms=%.2f low1_fps=%.1f | "
        "loading(thresh_kb=%llu) frames=%d p50_ms=%.2f p99_ms=%.2f low1_fps=%.1f | "
        "idle frames=%d p50_ms=%.2f p99_ms=%.2f low1_fps=%.1f | "
        "upload calls_f=%.1f kb_s=%.1f cpu_ms_f=%.2f gpu_ms_f=%.2f | alloc_kb_s=%.1f realloc=%llu | "
        "map_f=%.1f sync calls=%llu wait_ms=%.2f max_ms=%.2f | draws_f=%.1f swap_ms_f=%.2f | "
        "builders threads=%u busy_pct=%.0f cpu_ms_s=%.0f | render_cpu_ms_s=%.0f",
        frames, fps, p50, p90, p99, l1,
        g_upload_threshold / 1024ull, n_load, lp50, lp99, ll1,
        n_idle, ip50, ip99, il1,
        (double)upload_calls / frames, (double)upload_bytes * 1e9 / (double)window_ns / 1024.0,
        (double)upload_cpu / 1e6 / frames, (double)g_win_gpu_ns / 1e6 / frames,
        (double)g_alloc_bytes * 1e9 / (double)window_ns / 1024.0, g_alloc_reallocs,
        (double)map_calls / frames, (unsigned long long)g_sync_calls,
        (double)sync_ns / 1e6 / frames, (double)sync_max / 1e6,
        (double)draws / frames, (double)swap_ns / 1e6 / frames,
        g_win_builder_threads_max, busy_pct, builder_ms_s, render_ms_s);

    g_last_fps = fps;
    g_last_p50_ms = p50;
    g_last_p90_ms = p90;
    g_last_p99_ms = p99;
    g_last_low1_fps = l1;
    g_last_win_frames = frames;
    g_last_load_frames = n_load;
    g_last_idle_frames = n_idle;
    g_last_load_p50_ms = lp50;
    g_last_load_p99_ms = lp99;
    g_last_load_low1_fps = ll1;
    g_last_idle_p50_ms = ip50;
    g_last_idle_p99_ms = ip99;
    g_last_idle_low1_fps = il1;
    g_last_upload_cpu_ms_f = (double)upload_cpu / 1e6 / frames;
    g_last_gpu_ms_f = (double)g_win_gpu_ns / 1e6 / frames;
    g_last_sync_wait_ms_f = (double)sync_ns / 1e6 / frames;
    g_last_builder_busy_pct = busy_pct;
    g_last_builder_cpu_ms_s = builder_ms_s;
    g_last_render_cpu_ms_s = render_ms_s;
    g_last_builder_threads = g_win_builder_threads_max;
}

void reset_window() {
    g_ring_count = 0;
    g_ring_head = 0;
    g_win_gpu_ns = 0;
    g_win_sampled_ns = 0;
    g_win_builder_cpu_ns = 0;
    g_win_render_cpu_ns = 0;
    g_win_builder_capacity_ns = 0;
    g_win_render_capacity_ns = 0;
    g_win_builder_threads_max = 0;
}

} // namespace

extern "C" int secco_prof_enabled(void) {
    return secco_opt_enabled(SECCO_OPT_PROF);
}

extern "C" int secco_prof_gputimer_enabled(void) {
    return secco_opt_enabled(SECCO_OPT_PROF) && secco_opt_enabled(SECCO_OPT_GPUTIMER);
}

extern "C" void secco_prof_init(void) {
    g_clk_tck = sysconf(_SC_CLK_TCK);
    if (g_clk_tck <= 0) g_clk_tck = 100;
    const char* wf = getenv("SECCO_PROF_FRAMES");
    if (wf && wf[0]) {
        long v = strtol(wf, nullptr, 10);
        if (v >= 30 && v <= kRingSize) g_window_frames = (uint32_t)v;
    }
    const char* kb = getenv("SECCO_PROF_UPLOAD_KB");
    if (kb && kb[0]) {
        long v = strtol(kb, nullptr, 10);
        if (v >= 1) g_upload_threshold = (unsigned long long)v * 1024ull;
    }
}

extern "C" uint64_t secco_prof_begin(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (uint64_t)ts.tv_sec * 1000000000ull + (uint64_t)ts.tv_nsec;
}

extern "C" void secco_prof_end(int kind, uint64_t start_ns, size_t bytes) {
    if (!secco_prof_enabled()) return;
    const uint64_t now = secco_prof_begin();
    const uint64_t dt = now >= start_ns ? now - start_ns : 0;
    switch (kind) {
    case SECCO_PROF_BUF_ALLOC:
        ++g_alloc_calls;
        g_alloc_bytes += bytes;
        g_acc.upload_cpu_ns += dt;
        g_acc.bytes += bytes;
        ++g_acc.upload_calls;
        break;
    case SECCO_PROF_BUF_SUB:
        ++g_sub_calls;
        g_sub_bytes += bytes;
        g_acc.upload_cpu_ns += dt;
        g_acc.bytes += bytes;
        ++g_acc.upload_calls;
        break;
    case SECCO_PROF_BUF_MAP:
        ++g_map_calls;
        ++g_acc.map_calls;
        g_acc.upload_cpu_ns += dt;
        break;
    case SECCO_PROF_BUF_UNMAP:
        ++g_unmap_calls;
        g_acc.upload_cpu_ns += dt;
        break;
    case SECCO_PROF_SYNC:
        ++g_sync_calls;
        g_sync_ns_total += dt;
        if (dt > g_sync_ns_max) g_sync_ns_max = dt;
        g_acc.sync_ns += dt;
        break;
    case SECCO_PROF_SWAP:
        g_acc.swap_ns += dt;
        break;
    default:
        break;
    }
}

extern "C" void secco_prof_note_realloc(void) {
    if (!secco_prof_enabled()) return;
    ++g_alloc_reallocs;
    ++g_acc.reallocs;
}

extern "C" void secco_prof_draw(int count) {
    if (!secco_prof_enabled()) return;
    if (count <= 0) count = 1;
    g_draw_calls += (uint64_t)count;
    g_acc.draws += (uint32_t)count;
}

extern "C" int secco_prof_gpu_begin(void) {
    if (!secco_prof_gputimer_enabled()) return 0;
    if (g_app_query_depth > 0 || g_gpu_open != 0) return 0;
    if (!gpu_pool_ready()) return 0;
    poll_gpu_queries();
    for (int i = 0; i < kGpuQueries; ++i) {
        if (g_gpu_in_use[i]) continue;
        g_gpu_in_use[i] = true;
        g_gpu_open = i + 1;
        GLES.glBeginQuery(GL_TIME_ELAPSED_EXT, g_gpu_ids[i]);
        return 1;
    }
    return 0;
}

extern "C" void secco_prof_gpu_end(int started) {
    if (!started || g_gpu_open == 0) return;
    const int idx = g_gpu_open - 1;
    g_gpu_open = 0;
    GLES.glEndQuery(GL_TIME_ELAPSED_EXT);
    ++g_gpu_queries_total;
    if (g_gpu_pending_count < kGpuQueries) {
        g_gpu_pending[g_gpu_pending_count++] = idx;
    } else {
        // Pool is saturated; release the slot without reading the result.
        g_gpu_in_use[idx] = false;
    }
}

extern "C" void secco_prof_app_query_begin(void) {
    ++g_app_query_depth;
}

extern "C" void secco_prof_app_query_end(void) {
    if (g_app_query_depth > 0) --g_app_query_depth;
}

extern "C" void secco_prof_frame_end(void) {
    if (!secco_prof_enabled()) return;
    const uint64_t now = secco_prof_begin();
    if (g_gpu_open != 0 || g_gpu_pending_count > 0) poll_gpu_queries();
    sample_threads(now);

    if (g_last_frame_ns != 0) {
        const uint64_t frame_ns = now - g_last_frame_ns;
        frame_sample_t s;
        s.frame_ns = frame_ns;
        s.upload_cpu_ns = g_acc.upload_cpu_ns;
        s.sync_ns = g_acc.sync_ns;
        s.swap_ns = g_acc.swap_ns;
        s.bytes = g_acc.bytes;
        s.draws = g_acc.draws;
        s.upload_calls = g_acc.upload_calls;
        s.map_calls = g_acc.map_calls;
        s.reallocs = g_acc.reallocs;
        g_ring[g_ring_head] = s;
        g_ring_head = (g_ring_head + 1) % kRingSize;
        if (g_ring_count < kRingSize) ++g_ring_count;
        ++g_frames_total;

        if (g_ring_count >= (int)g_window_frames) {
            log_window();
            reset_window();
        }
    }
    g_last_frame_ns = now;
    g_acc = accum_t{};
}

extern "C" void secco_prof_reset(void) {
    g_alloc_calls = g_alloc_bytes = g_alloc_reallocs = 0;
    g_sub_calls = g_sub_bytes = 0;
    g_map_calls = g_unmap_calls = g_flush_calls = 0;
    g_sync_calls = g_sync_ns_total = g_sync_ns_max = 0;
    g_draw_calls = 0;
    g_frames_total = 0;
    g_gpu_queries_total = g_gpu_ns_total = 0;
    g_last_frame_ns = 0;
    g_acc = accum_t{};
    reset_window();
    g_win_builder_cpu_ns = g_win_render_cpu_ns = 0;
    g_thread_count = 0;
    g_sampler_last_ns = 0;
}

void secco_prof_context_reset(void) {
    g_gpu_open = 0;
    g_gpu_pending_count = 0;
    for (int i = 0; i < kGpuQueries; ++i) g_gpu_in_use[i] = false;
    g_app_query_depth = 0;
}

extern "C" __attribute__((visibility("default"))) const char* mg_secco_get_prof(void) {
    static char out[2048];
    snprintf(out, sizeof(out),
             "{\"prof\":%d,\"gpu_timer\":%d,\"frames\":%llu,"
             "\"alloc_calls\":%llu,\"alloc_bytes\":%llu,\"alloc_reallocs\":%llu,"
             "\"sub_calls\":%llu,\"sub_bytes\":%llu,"
             "\"map_calls\":%llu,\"unmap_calls\":%llu,\"flush_calls\":%llu,"
             "\"sync_calls\":%llu,\"sync_ns\":%llu,\"sync_max_ns\":%llu,"
             "\"draw_calls\":%llu,\"gpu_queries\":%llu,\"gpu_ns\":%llu,"
             "\"window_frames\":%llu,\"fps\":%.2f,\"p50_ms\":%.2f,\"p90_ms\":%.2f,\"p99_ms\":%.2f,"
             "\"low1_fps\":%.2f,\"loading_frames\":%llu,\"loading_p50_ms\":%.2f,"
             "\"loading_p99_ms\":%.2f,\"loading_low1_fps\":%.2f,\"idle_frames\":%llu,"
             "\"idle_p50_ms\":%.2f,\"idle_p99_ms\":%.2f,\"idle_low1_fps\":%.2f,"
             "\"upload_cpu_ms_f\":%.2f,\"gpu_upload_ms_f\":%.2f,\"sync_wait_ms_f\":%.2f,"
             "\"builder_threads\":%u,\"builder_busy_pct\":%.1f,\"builder_cpu_ms_s\":%.1f,"
             "\"render_cpu_ms_s\":%.1f,\"upload_threshold_bytes\":%llu}",
             secco_prof_enabled(), secco_prof_gputimer_enabled(),
             (unsigned long long)g_frames_total,
             (unsigned long long)g_alloc_calls, (unsigned long long)g_alloc_bytes,
             (unsigned long long)g_alloc_reallocs,
             (unsigned long long)g_sub_calls, (unsigned long long)g_sub_bytes,
             (unsigned long long)g_map_calls, (unsigned long long)g_unmap_calls,
             (unsigned long long)g_flush_calls,
             (unsigned long long)g_sync_calls, (unsigned long long)g_sync_ns_total,
             (unsigned long long)g_sync_ns_max,
             (unsigned long long)g_draw_calls, (unsigned long long)g_gpu_queries_total,
             (unsigned long long)g_gpu_ns_total,
             (unsigned long long)g_last_win_frames, g_last_fps, g_last_p50_ms, g_last_p90_ms, g_last_p99_ms,
             g_last_low1_fps, (unsigned long long)g_last_load_frames, g_last_load_p50_ms, g_last_load_p99_ms,
             g_last_load_low1_fps, (unsigned long long)g_last_idle_frames, g_last_idle_p50_ms,
             g_last_idle_p99_ms, g_last_idle_low1_fps,
             g_last_upload_cpu_ms_f, g_last_gpu_ms_f, g_last_sync_wait_ms_f,
             g_last_builder_threads, g_last_builder_busy_pct, g_last_builder_cpu_ms_s,
             g_last_render_cpu_ms_s, g_upload_threshold);
    return out;
}
