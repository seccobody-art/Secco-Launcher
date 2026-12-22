// Secco extra state-change filter.
// SPDX-License-Identifier: LGPL-2.1-only
#include "secco_state.h"

#include <atomic>
#include <string.h>

namespace {

constexpr size_t kMaxBytes = 16;

struct state_cache_t {
    unsigned char valid[SECCO_STATE_SLOT_COUNT];
    unsigned char sizes[SECCO_STATE_SLOT_COUNT];
    unsigned char data[SECCO_STATE_SLOT_COUNT][kMaxBytes];
};

// Per-thread: GL states belong to the current context of the calling thread.
thread_local state_cache_t t_cache{};
std::atomic<unsigned long long> g_skips{0};

} // namespace

extern "C" int secco_state_skip(int slot, const void* value, size_t size)
{
    if (slot < 0 || slot >= SECCO_STATE_SLOT_COUNT || size == 0 || size > kMaxBytes) return 0;
    if (t_cache.valid[slot] && t_cache.sizes[slot] == size && memcmp(t_cache.data[slot], value, size) == 0) {
        g_skips.fetch_add(1, std::memory_order_relaxed);
        return 1;
    }
    memcpy(t_cache.data[slot], value, size);
    t_cache.sizes[slot] = static_cast<unsigned char>(size);
    t_cache.valid[slot] = 1;
    return 0;
}

extern "C" void secco_state_reset(void)
{
    memset(&t_cache, 0, sizeof(t_cache));
}

extern "C" unsigned long long secco_state_skips(void)
{
    return g_skips.load(std::memory_order_relaxed);
}
