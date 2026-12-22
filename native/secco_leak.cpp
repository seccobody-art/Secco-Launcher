#include "secco_leak.h"

#include <atomic>
#include <cstdio>
#include <cstring>

namespace {
std::atomic<long long> g_tex_live{0};
std::atomic<long long> g_buf_live{0};
std::atomic<long long> g_tex_peak{0};
std::atomic<long long> g_buf_peak{0};
std::atomic<long long> g_reset_count{0};
char g_reset_reason[32] = "none";
}

extern "C" void secco_leak_init(void) {
    g_tex_live.store(0);
    g_buf_live.store(0);
    g_tex_peak.store(0);
    g_buf_peak.store(0);
    g_reset_count.store(0);
    std::strcpy(g_reset_reason, "init");
}

extern "C" void secco_leak_context_lost(void) {
    g_tex_live.store(0);
    g_buf_live.store(0);
    g_tex_peak.store(0);
    g_buf_peak.store(0);
    g_reset_count.fetch_add(1);
    std::strcpy(g_reset_reason, "context_lost");
}

extern "C" void secco_leak_bulk_cleanup(void) {
    g_tex_live.store(0);
    g_buf_live.store(0);
    g_tex_peak.store(0);
    g_buf_peak.store(0);
    g_reset_count.fetch_add(1);
    std::strcpy(g_reset_reason, "bulk_cleanup");
}

extern "C" void secco_leak_texture_created(void) {
    long long v = g_tex_live.fetch_add(1) + 1;
    long long p = g_tex_peak.load();
    if (v > p) g_tex_peak.store(v);
}

extern "C" void secco_leak_texture_deleted(void) {
    long long v = g_tex_live.load();
    if (v > 0) g_tex_live.fetch_sub(1);
}

extern "C" void secco_leak_buffer_created(void) {
    long long v = g_buf_live.fetch_add(1) + 1;
    long long p = g_buf_peak.load();
    if (v > p) g_buf_peak.store(v);
}

extern "C" void secco_leak_buffer_deleted(void) {
    long long v = g_buf_live.load();
    if (v > 0) g_buf_live.fetch_sub(1);
}

extern "C" __attribute__((visibility("default"))) const char* mg_secco_get_leaks(void) {
    static char out[512];
    snprintf(out, sizeof(out),
             "{\"textures_live\":%lld,\"textures_peak\":%lld,\"buffers_live\":%lld,\"buffers_peak\":%lld,"
             "\"framebuffers_live\":-1,\"programs_live\":-1,\"shaders_live\":-1,\"vaos_live\":-1,"
             "\"tracked\":\"textures,buffers\",\"untracked\":\"framebuffers,programs,shaders,vaos,renderbuffers\","
             "\"reset_count\":%lld,\"last_reset_reason\":\"%s\","
             "\"note\":\"high_live_count_alone_is_not_proof_of_leak\"}",
             (long long)g_tex_live.load(), (long long)g_tex_peak.load(),
             (long long)g_buf_live.load(), (long long)g_buf_peak.load(),
             (long long)g_reset_count.load(), g_reset_reason);
    return out;
}