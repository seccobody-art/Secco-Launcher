// Secco native memory manager (category 8).
// SPDX-License-Identifier: LGPL-2.1-only
#include "secco_mem.h"

#include "../config/secco_opts.h"
#include "../config/config.h"
#include "log.h"
#include "mg.h"

// GLES3 headers used here do not declare the desktop/extension 16-bit sized
// formats; use their GL enum values so the table is complete.
#ifndef GL_R16
#define GL_R16 0x822A
#endif
#ifndef GL_R16_SNORM
#define GL_R16_SNORM 0x8F98
#endif
#ifndef GL_RG16
#define GL_RG16 0x822C
#endif
#ifndef GL_RG16_SNORM
#define GL_RG16_SNORM 0x8F99
#endif
#ifndef GL_RGB16
#define GL_RGB16 0x8054
#endif
#ifndef GL_RGB16_SNORM
#define GL_RGB16_SNORM 0x8F9A
#endif
#ifndef GL_RGBA16
#define GL_RGBA16 0x805B
#endif
#ifndef GL_RGBA16_SNORM
#define GL_RGBA16_SNORM 0x8F9B
#endif

#include <atomic>
#include <cstdlib>
#include <cstring>
#include <cstdio>
#include <mutex>

namespace {

constexpr uint32_t kMagicSlab = 0x534C4142u;  // "SLAB"
constexpr uint32_t kMagicFree = 0x46524545u;  // "FREE"
constexpr uint32_t kMagicLarge = 0x4C415247u; // "LARG"

constexpr int kClassCount = 8;
constexpr size_t kBlockSizes[kClassCount] = {64, 128, 256, 512, 1024, 2048, 4096, 8192};
constexpr size_t kHeaderSize = 16;
constexpr size_t kLargeHeaderSize = 32;
constexpr size_t kSlabTargetBytes = 64 * 1024;

struct alignas(16) block_header_t {
    uint32_t magic;
    uint16_t class_idx;
    uint16_t flags;
    void* slab;
};
static_assert(sizeof(block_header_t) == kHeaderSize, "block header must be 16 bytes");

struct slab_t {
    slab_t* next;
    void* base;
    void* free_head;
    uint32_t block_size;
    uint32_t capacity;
    uint32_t used;
    uint16_t class_idx;
    uint16_t pad;
};

struct class_state_t {
    slab_t* slabs = nullptr;
};

std::mutex g_mutex;
class_state_t g_classes[kClassCount];

std::atomic<unsigned long long> g_slab_bytes{0};
std::atomic<unsigned long long> g_used_block_bytes{0};
std::atomic<unsigned long long> g_slabs{0};
std::atomic<unsigned long long> g_slabs_created{0};
std::atomic<unsigned long long> g_slabs_freed{0};
std::atomic<unsigned long long> g_hits{0};
std::atomic<unsigned long long> g_misses{0};
std::atomic<unsigned long long> g_large_allocs{0};
std::atomic<unsigned long long> g_large_bytes{0};
std::atomic<unsigned long long> g_frees{0};
std::atomic<unsigned long long> g_double_free{0};
std::atomic<unsigned long long> g_invalid_free{0};
std::atomic<unsigned long long> g_trims{0};
std::atomic<unsigned long long> g_trimmed_bytes{0};
std::atomic<unsigned long long> g_pressure_events{0};

std::atomic<long long> g_texture_bytes{0};
std::atomic<long long> g_buffer_bytes{0};
std::atomic<bool> g_over_budget{false};
std::atomic<size_t> g_budget_cache{0};

inline void* aligned_alloc16(size_t bytes) {
    void* p = nullptr;
    if (posix_memalign(&p, 16, bytes) != 0) return nullptr;
    return p;
}

bool mempool_on() {
    return secco_opt_enabled(SECCO_OPT_MEMPOOL) != 0;
}

slab_t* create_slab(int cls) {
    const size_t block_size = kBlockSizes[cls];
    const uint32_t capacity = static_cast<uint32_t>(kSlabTargetBytes / block_size);
    if (capacity == 0) return nullptr;
    const size_t bytes = static_cast<size_t>(capacity) * block_size;
    void* base = aligned_alloc16(bytes);
    if (!base) return nullptr;
    slab_t* slab = static_cast<slab_t*>(std::malloc(sizeof(slab_t)));
    if (!slab) {
        std::free(base);
        return nullptr;
    }
    slab->next = nullptr;
    slab->base = base;
    slab->block_size = static_cast<uint32_t>(block_size);
    slab->capacity = capacity;
    slab->used = 0;
    slab->class_idx = static_cast<uint16_t>(cls);
    slab->pad = 0;
    slab->free_head = nullptr;
    // Link every block into the slab free list. The next pointer lives in the
    // payload area of the free block (header is written on allocation).
    for (uint32_t i = capacity; i > 0; --i) {
        unsigned char* block = static_cast<unsigned char*>(base) + static_cast<size_t>(i - 1) * block_size;
        *reinterpret_cast<void**>(block + kHeaderSize) = slab->free_head;
        slab->free_head = block;
    }
    g_slab_bytes.fetch_add(bytes, std::memory_order_relaxed);
    g_slabs.fetch_add(1, std::memory_order_relaxed);
    g_slabs_created.fetch_add(1, std::memory_order_relaxed);
    return slab;
}

void trim_idle_locked() {
    unsigned long long freed_bytes = 0;
    unsigned long long freed_slabs = 0;
    for (int cls = 0; cls < kClassCount; ++cls) {
        slab_t* prev = nullptr;
        slab_t* cur = g_classes[cls].slabs;
        while (cur) {
            slab_t* next = cur->next;
            if (cur->used == 0) {
                if (prev) prev->next = next;
                else g_classes[cls].slabs = next;
                const unsigned long long bytes = static_cast<unsigned long long>(cur->capacity) * cur->block_size;
                freed_bytes += bytes;
                freed_slabs++;
                std::free(cur->base);
                std::free(cur);
            } else {
                prev = cur;
            }
            cur = next;
        }
    }
    if (freed_bytes > 0) {
        g_slab_bytes.fetch_sub(freed_bytes, std::memory_order_relaxed);
        g_slabs.fetch_sub(freed_slabs, std::memory_order_relaxed);
        g_slabs_freed.fetch_add(freed_slabs, std::memory_order_relaxed);
        g_trimmed_bytes.fetch_add(freed_bytes, std::memory_order_relaxed);
        g_trims.fetch_add(1, std::memory_order_relaxed);
    }
}

void* slab_alloc(size_t size) {
    if (size == 0) size = 1;
    // Find the smallest class that holds header + payload.
    int cls = -1;
    for (int i = 0; i < kClassCount; ++i) {
        if (kBlockSizes[i] >= sizeof(block_header_t) + size) {
            cls = i;
            break;
        }
    }
    if (cls < 0) {
        // Large block: tracked native allocation with its own header.
        const size_t total = kLargeHeaderSize + size;
        unsigned char* raw = static_cast<unsigned char*>(aligned_alloc16(total));
        if (!raw) return nullptr;
        block_header_t* hdr = reinterpret_cast<block_header_t*>(raw);
        hdr->magic = kMagicLarge;
        hdr->class_idx = 0xFFFF;
        hdr->flags = 0;
        hdr->slab = nullptr;
        *reinterpret_cast<size_t*>(raw + kHeaderSize) = size;
        g_large_allocs.fetch_add(1, std::memory_order_relaxed);
        g_large_bytes.fetch_add(size, std::memory_order_relaxed);
        g_misses.fetch_add(1, std::memory_order_relaxed);
        return raw + kLargeHeaderSize;
    }

    std::lock_guard<std::mutex> lock(g_mutex);
    slab_t* slab = g_classes[cls].slabs;
    slab_t* found = nullptr;
    bool reused_slab = false;
    while (slab) {
        if (slab->free_head) {
            found = slab;
            reused_slab = (slab->used != 0);
            break;
        }
        slab = slab->next;
    }
    if (!found) {
        found = create_slab(cls);
        if (!found) return nullptr;
        found->next = g_classes[cls].slabs;
        g_classes[cls].slabs = found;
        reused_slab = false;
    }
    unsigned char* block = static_cast<unsigned char*>(found->free_head);
    found->free_head = *reinterpret_cast<void**>(block + kHeaderSize);
    found->used++;
    block_header_t* hdr = reinterpret_cast<block_header_t*>(block);
    hdr->magic = kMagicSlab;
    hdr->class_idx = static_cast<uint16_t>(cls);
    hdr->flags = 0;
    hdr->slab = found;
    g_used_block_bytes.fetch_add(found->block_size, std::memory_order_relaxed);
    if (reused_slab) g_hits.fetch_add(1, std::memory_order_relaxed);
    else g_misses.fetch_add(1, std::memory_order_relaxed);
    return block + kHeaderSize;
}

void slab_free(void* ptr) {
    if (!ptr) return;
    unsigned char* payload = static_cast<unsigned char*>(ptr);

    // Probe the block header directly before the pointer. A pointer that did
    // not come from this allocator (or was already freed) fails the magic check
    // and is ignored instead of corrupting any list.
    block_header_t* hdr = reinterpret_cast<block_header_t*>(payload - kHeaderSize);
    if (hdr->magic == kMagicFree) {
        g_double_free.fetch_add(1, std::memory_order_relaxed);
        return;
    }
    if (hdr->magic == kMagicLarge) {
        const size_t size = *reinterpret_cast<size_t*>(payload - kLargeHeaderSize + kHeaderSize);
        hdr->magic = kMagicFree;
        g_large_bytes.fetch_sub(size, std::memory_order_relaxed);
        g_frees.fetch_add(1, std::memory_order_relaxed);
        std::free(payload - kLargeHeaderSize);
        return;
    }
    if (hdr->magic != kMagicSlab) {
        g_invalid_free.fetch_add(1, std::memory_order_relaxed);
        return;
    }
    slab_t* slab = static_cast<slab_t*>(hdr->slab);
    const int cls = hdr->class_idx;
    if (!slab || cls < 0 || cls >= kClassCount || slab->class_idx != cls) {
        g_invalid_free.fetch_add(1, std::memory_order_relaxed);
        return;
    }
    std::lock_guard<std::mutex> lock(g_mutex);
    // Re-check under the lock: two threads freeing the same block at once must
    // not both push it onto the free list.
    if (hdr->magic != kMagicSlab) {
        g_double_free.fetch_add(1, std::memory_order_relaxed);
        return;
    }
    unsigned char* block = payload - kHeaderSize;
    hdr->magic = kMagicFree;
    hdr->slab = nullptr;
    *reinterpret_cast<void**>(payload) = slab->free_head;
    slab->free_head = block;
    if (slab->used > 0) slab->used--;
    g_used_block_bytes.fetch_sub(slab->block_size, std::memory_order_relaxed);
    g_frees.fetch_add(1, std::memory_order_relaxed);
}

size_t read_budget_bytes() {
    size_t cached = g_budget_cache.load(std::memory_order_relaxed);
    if (cached != 0) return cached;
    long long mb = -1;
    const char* env = getenv("SECCO_MEM_BUDGET_MB");
    if (env && env[0]) {
        mb = strtoll(env, nullptr, 10);
    } else {
        int v = config_get_int(const_cast<char*>("seccoMemBudgetMb"));
        if (v > 0) mb = v;
    }
    if (mb <= 0) mb = 256;
    if (mb < 32) mb = 32;
    if (mb > 8192) mb = 8192;
    cached = static_cast<size_t>(mb) * 1024u * 1024u;
    g_budget_cache.store(cached, std::memory_order_relaxed);
    return cached;
}

} // namespace

extern "C" void* secco_mem_alloc(size_t size) {
    if (!mempool_on()) return std::malloc(size == 0 ? 1 : size);
    return slab_alloc(size);
}

extern "C" void secco_mem_free(void* ptr) {
    if (!ptr) return;
    if (!mempool_on()) {
        std::free(ptr);
        return;
    }
    slab_free(ptr);
}

extern "C" size_t secco_mem_format_bytes(GLenum internal_format) {
    switch (internal_format) {
    // 1 byte per texel
    case GL_R8:
    case GL_R8I:
    case GL_R8UI:
    case GL_R8_SNORM:
    case GL_ALPHA:
    case GL_LUMINANCE:
        return 1;
    // 2 bytes per texel
    case GL_R16:
    case GL_R16I:
    case GL_R16UI:
    case GL_R16F:
    case GL_R16_SNORM:
    case GL_RG8:
    case GL_RG8I:
    case GL_RG8UI:
    case GL_RG8_SNORM:
    case GL_LUMINANCE_ALPHA:
    case GL_RGB565:
    case GL_RGBA4:
    case GL_RGB5_A1:
    case GL_DEPTH_COMPONENT16:
        return 2;
    // 3 bytes per texel estimate
    case GL_RGB8:
    case GL_RGB8I:
    case GL_RGB8UI:
    case GL_RGB8_SNORM:
    case GL_SRGB8:
    case GL_RGB:
        return 3;
    // 4 bytes per texel estimate
    case GL_RGBA8:
    case GL_RGBA8I:
    case GL_RGBA8UI:
    case GL_RGBA8_SNORM:
    case GL_SRGB8_ALPHA8:
    case GL_RGBA:
    case GL_RG16:
    case GL_RG16I:
    case GL_RG16UI:
    case GL_RG16F:
    case GL_RG16_SNORM:
    case GL_R32F:
    case GL_R32I:
    case GL_R32UI:
    case GL_RGB10_A2:
    case GL_RGB10_A2UI:
    case GL_R11F_G11F_B10F:
    case GL_RGB9_E5:
    case GL_DEPTH_COMPONENT24:
    case GL_DEPTH_COMPONENT32F:
    case GL_DEPTH24_STENCIL8:
        return 4;
    // 6 bytes per texel estimate
    case GL_RGB16:
    case GL_RGB16I:
    case GL_RGB16UI:
    case GL_RGB16F:
    case GL_RGB16_SNORM:
        return 6;
    // 8 bytes per texel estimate
    case GL_RGBA16:
    case GL_RGBA16I:
    case GL_RGBA16UI:
    case GL_RGBA16F:
    case GL_RGBA16_SNORM:
    case GL_RG32F:
    case GL_RG32I:
    case GL_RG32UI:
    case GL_DEPTH32F_STENCIL8:
        return 8;
    // 12 bytes per texel estimate
    case GL_RGB32F:
    case GL_RGB32I:
    case GL_RGB32UI:
        return 12;
    // 16 bytes per texel estimate
    case GL_RGBA32F:
    case GL_RGBA32I:
    case GL_RGBA32UI:
        return 16;
    default:
        return 0;
    }
}

extern "C" void secco_mem_note_texture_bytes(long long delta) {
    if (!secco_opt_enabled(SECCO_OPT_MEMBUDGET)) return;
    const long long now = g_texture_bytes.fetch_add(delta, std::memory_order_relaxed) + delta;
    if (now < 0) g_texture_bytes.store(0, std::memory_order_relaxed);
}

extern "C" void secco_mem_note_buffer_bytes(long long delta) {
    if (!secco_opt_enabled(SECCO_OPT_MEMBUDGET)) return;
    const long long now = g_buffer_bytes.fetch_add(delta, std::memory_order_relaxed) + delta;
    if (now < 0) g_buffer_bytes.store(0, std::memory_order_relaxed);
}

extern "C" void secco_mem_frame_end(void) {
    const bool clean = secco_opt_enabled(SECCO_OPT_MEMCLEAN) != 0;
    const bool budget = secco_opt_enabled(SECCO_OPT_MEMBUDGET) != 0;
    if (!clean && !budget) return;

    if (clean) {
        std::lock_guard<std::mutex> lock(g_mutex);
        trim_idle_locked();
    }
    if (!budget) return;

    long long total = g_texture_bytes.load(std::memory_order_relaxed) +
                      g_buffer_bytes.load(std::memory_order_relaxed);
    if (total < 0) total = 0;
    const size_t budget_bytes = read_budget_bytes();
    if (total > static_cast<long long>(budget_bytes)) {
        if (!g_over_budget.exchange(true, std::memory_order_relaxed)) {
            g_pressure_events.fetch_add(1, std::memory_order_relaxed);
            LOG_W_FORCE("[secco-mem] tracked GPU allocation estimate %lld bytes over soft budget %zu bytes "
                        "(estimate, not VRAM); only safe renderer caches are trimmed",
                        total, budget_bytes);
        }
        // Safe pressure relief: release empty native slabs only. Application
        // GL textures and buffers are never deleted here.
        if (mempool_on()) {
            std::lock_guard<std::mutex> lock(g_mutex);
            trim_idle_locked();
        }
    } else if (total < static_cast<long long>(budget_bytes - budget_bytes / 10)) {
        g_over_budget.store(false, std::memory_order_relaxed);
    }
}

extern "C" __attribute__((visibility("default"))) const char* mg_secco_get_memory(void) {
    static char out[1600];
    const unsigned long long slab_bytes = g_slab_bytes.load(std::memory_order_relaxed);
    const unsigned long long used_blocks = g_used_block_bytes.load(std::memory_order_relaxed);
    const long long tex = g_texture_bytes.load(std::memory_order_relaxed);
    const long long buf = g_buffer_bytes.load(std::memory_order_relaxed);
    const long long total = tex + buf;
    const size_t budget = read_budget_bytes();
    snprintf(out, sizeof(out),
             "{\"opts\":%u,\"mempool\":%u,\"zeroalloc\":%u,\"memclean\":%u,\"membudget\":%u,"
             "\"slab_bytes\":%llu,\"slab_used_bytes\":%llu,\"slab_fragmentation_bytes\":%llu,"
             "\"slab_slabs\":%llu,\"slab_slabs_created\":%llu,\"slab_slabs_freed\":%llu,"
             "\"slab_hits\":%llu,\"slab_misses\":%llu,\"large_allocs\":%llu,\"large_bytes\":%llu,"
             "\"frees\":%llu,\"double_free\":%llu,\"invalid_free\":%llu,"
             "\"trims\":%llu,\"trimmed_bytes\":%llu,"
             "\"tracked_texture_bytes\":%lld,\"tracked_buffer_bytes\":%lld,\"tracked_total_bytes\":%lld,"
             "\"budget_bytes\":%zu,\"pressure_events\":%llu}",
             secco_opts_mask(),
             (secco_opts_mask() >> SECCO_OPT_MEMPOOL) & 1u,
             (secco_opts_mask() >> SECCO_OPT_ZERODRAW) & 1u,
             (secco_opts_mask() >> SECCO_OPT_MEMCLEAN) & 1u,
             (secco_opts_mask() >> SECCO_OPT_MEMBUDGET) & 1u,
             slab_bytes, used_blocks, slab_bytes > used_blocks ? slab_bytes - used_blocks : 0ull,
             g_slabs.load(std::memory_order_relaxed),
             g_slabs_created.load(std::memory_order_relaxed),
             g_slabs_freed.load(std::memory_order_relaxed),
             g_hits.load(std::memory_order_relaxed),
             g_misses.load(std::memory_order_relaxed),
             g_large_allocs.load(std::memory_order_relaxed),
             g_large_bytes.load(std::memory_order_relaxed),
             g_frees.load(std::memory_order_relaxed),
             g_double_free.load(std::memory_order_relaxed),
             g_invalid_free.load(std::memory_order_relaxed),
             g_trims.load(std::memory_order_relaxed),
             g_trimmed_bytes.load(std::memory_order_relaxed),
             tex, buf, total, budget,
             g_pressure_events.load(std::memory_order_relaxed));
    return out;
}
