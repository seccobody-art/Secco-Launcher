package com.secco.suite.core;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Shared, lock-free throttle flags. Optimization modules set these when the game is under
 * heavy load; diagnostics and other low-priority work can consult them to back off.
 * No queues, caches or threads are created here.
 *
 * Internally stored as a single atomic bitmask so a throttled-state read costs one atomic
 * load instead of five.
 */
public final class ThrottleFlags {
    private static final int BIT_WORLD_BURST = 1;
    private static final int BIT_SMOOTH_HITCH = 2;
    private static final int BIT_MEMORY_PRESSURE = 4;
    private static final int BIT_ENTITY_HEAVY = 8;
    private static final int BIT_LOGIC_HEAVY = 16;

    private static final AtomicInteger MASK = new AtomicInteger(0);

    private ThrottleFlags() {
    }

    public static void setWorldBurst(boolean value) {
        setBit(BIT_WORLD_BURST, value);
    }

    public static void setSmoothHitch(boolean value) {
        setBit(BIT_SMOOTH_HITCH, value);
    }

    public static void setMemoryPressure(boolean value) {
        setBit(BIT_MEMORY_PRESSURE, value);
    }

    public static void setEntityHeavy(boolean value) {
        setBit(BIT_ENTITY_HEAVY, value);
    }

    public static void setLogicHeavy(boolean value) {
        setBit(BIT_LOGIC_HEAVY, value);
    }

    private static void setBit(int bit, boolean value) {
        while (true) {
            int current = MASK.get();
            int next = value ? (current | bit) : (current & ~bit);
            if (current == next || MASK.compareAndSet(current, next)) {
                return;
            }
        }
    }

    public static boolean isThrottled() {
        return MASK.get() != 0;
    }

    public static void reset() {
        MASK.set(0);
    }
}