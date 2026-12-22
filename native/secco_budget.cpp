// Secco per-frame upload budget (category 3).
// SPDX-License-Identifier: LGPL-2.1-only
#include "secco_budget.h"

#include "../config/secco_opts.h"
#include "../config/settings.h"
#include "../gles/gles.h"
#include "../gles/loader.h"
#include "secco_ring.h"
#include "log.h"

#include <atomic>
#include <cstdlib>
#include <cstring>
#include <mutex>
#include <vector>

namespace {

struct DeferredBuf {
    GLenum target;
    GLuint buffer;
    GLintptr offset;
    GLsizeiptr size;
    void* data;
};

std::mutex g_mutex;
std::vector<DeferredBuf> g_queue;
std::atomic<size_t> g_frame_bytes{0};
size_t g_limit = 0;

size_t read_limit(void)
{
    const char* env = getenv("SECCO_UPLOAD_BUDGET_KB");
    size_t kb = 2048;
    if (env && env[0]) kb = (size_t)strtoull(env, nullptr, 10);
    if (kb < 64) kb = 64;
    if (kb > 65536) kb = 65536;
    return kb * 1024;
}

} // namespace

extern "C" int secco_budget_enabled(void)
{
    return secco_opt_enabled(SECCO_OPT_UPLOADBUDGET);
}

extern "C" size_t secco_budget_limit(void)
{
    if (g_limit == 0) g_limit = read_limit();
    return g_limit;
}

extern "C" int secco_budget_try(size_t bytes)
{
    if (!secco_budget_enabled()) return 1;
    if (g_limit == 0) g_limit = read_limit();
    size_t cur = g_frame_bytes.load(std::memory_order_relaxed);
    if (cur + bytes > g_limit) return 0;
    g_frame_bytes.fetch_add(bytes, std::memory_order_relaxed);
    return 1;
}

extern "C" void secco_budget_frame_reset(void)
{
    g_frame_bytes.store(0, std::memory_order_relaxed);
    if (g_limit == 0) g_limit = read_limit();
}

extern "C" void secco_budget_defer_buf(GLenum target, GLintptr offset, GLsizeiptr size, const void* data)
{
    if (size <= 0 || data == nullptr) return;
    GLuint buf = 0;
    if (target == GL_ARRAY_BUFFER) { GLint v = 0; glGetIntegerv(GL_ARRAY_BUFFER_BINDING, &v); buf = (GLuint)v; }
    else if (target == GL_ELEMENT_ARRAY_BUFFER) { GLint v = 0; glGetIntegerv(GL_ELEMENT_ARRAY_BUFFER_BINDING, &v); buf = (GLuint)v; }
    else { GLint v = 0; glGetIntegerv(GL_COPY_WRITE_BUFFER_BINDING, &v); buf = (GLuint)v; }
    if (buf == 0) return;
    void* copy = malloc((size_t)size);
    if (!copy) return;
    memcpy(copy, data, (size_t)size);
    std::lock_guard<std::mutex> lk(g_mutex);
    DeferredBuf d{target, buf, offset, size, copy};
    g_queue.push_back(d);
}

extern "C" int secco_budget_flush(void)
{
    std::vector<DeferredBuf> q;
    {
        std::lock_guard<std::mutex> lk(g_mutex);
        q.swap(g_queue);
    }
    int n = 0;
    for (auto& d : q) {
        // bind buffer
        secco_raw_buffer_bind(d.target);
        GLES.glBindBuffer(d.target, d.buffer);
        GLES.glBufferSubData(d.target, d.offset, d.size, d.data);
        free(d.data);
        d.data = nullptr;
        ++n;
    }
    return n;
}

extern "C" void secco_budget_context_reset(void)
{
    std::lock_guard<std::mutex> lk(g_mutex);
    for (auto& d : g_queue) free(d.data);
    g_queue.clear();
    g_frame_bytes.store(0);
    g_limit = 0;
}
