package com.secco.suite.profile;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ProfilerHooksTest {
    private static final SubsystemProfiler.Subsystem ENTITY = SubsystemProfiler.Subsystem.ENTITY;
    private static final SubsystemProfiler.Subsystem BLOCK_ENTITY = SubsystemProfiler.Subsystem.BLOCK_ENTITY;
    private static final SubsystemProfiler.Subsystem CHUNK = SubsystemProfiler.Subsystem.CHUNK;

    @Before
    public void resetBefore() {
        SubsystemProfiler.get().setEnabled(false);
        SubsystemProfiler.get().reset();
    }

    @After
    public void resetAfter() {
        SubsystemProfiler.get().setEnabled(false);
        SubsystemProfiler.get().reset();
    }

    @Test
    public void disabledHooksRecordNothing() {
        ProfilerHooks.begin(ENTITY);
        ProfilerHooks.end(ENTITY);
        assertEquals(0L, SubsystemProfiler.get().snapshot(ENTITY).getCount());
    }

    @Test
    public void enabledHooksRecordEachSubsystemSeparately() {
        SubsystemProfiler.get().setEnabled(true);
        ProfilerHooks.begin(ENTITY);
        ProfilerHooks.begin(BLOCK_ENTITY);
        ProfilerHooks.end(ENTITY);
        ProfilerHooks.end(BLOCK_ENTITY);

        SubsystemProfiler.Snapshot entity = SubsystemProfiler.get().snapshot(ENTITY);
        SubsystemProfiler.Snapshot blockEntity = SubsystemProfiler.get().snapshot(BLOCK_ENTITY);
        assertEquals(1L, entity.getCount());
        assertEquals(1L, blockEntity.getCount());
        assertTrue(entity.getTotalNs() >= 0L);
        assertTrue(blockEntity.getTotalNs() >= 0L);
        assertEquals(0L, SubsystemProfiler.get().snapshot(CHUNK).getCount());
    }

    @Test
    public void endWithoutBeginRecordsNothing() {
        SubsystemProfiler.get().setEnabled(true);
        ProfilerHooks.end(ENTITY);
        assertEquals(0L, SubsystemProfiler.get().snapshot(ENTITY).getCount());
    }

    @Test
    public void nestedBeginKeepsSingleSlotSemantics() {
        SubsystemProfiler.get().setEnabled(true);
        ProfilerHooks.begin(ENTITY);
        ProfilerHooks.begin(ENTITY);
        ProfilerHooks.end(ENTITY);
        ProfilerHooks.end(ENTITY);
        assertEquals(1L, SubsystemProfiler.get().snapshot(ENTITY).getCount());
    }

    @Test
    public void disableBetweenBeginAndEndRecordsNothingAndReenableRecovers() {
        SubsystemProfiler.get().setEnabled(true);
        ProfilerHooks.begin(ENTITY);
        SubsystemProfiler.get().setEnabled(false);
        ProfilerHooks.end(ENTITY);
        assertEquals(0L, SubsystemProfiler.get().snapshot(ENTITY).getCount());

        SubsystemProfiler.get().setEnabled(true);
        ProfilerHooks.begin(ENTITY);
        ProfilerHooks.end(ENTITY);
        assertEquals(1L, SubsystemProfiler.get().snapshot(ENTITY).getCount());
    }

    @Test
    public void threadIsolationKeepsStartsSeparate() throws Exception {
        SubsystemProfiler.get().setEnabled(true);
        final CountDownLatch workerBegun = new CountDownLatch(1);
        final CountDownLatch mainEnded = new CountDownLatch(1);
        final AtomicReference<Throwable> error = new AtomicReference<Throwable>();

        ProfilerHooks.begin(ENTITY);
        Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    ProfilerHooks.begin(ENTITY);
                    workerBegun.countDown();
                    if (!mainEnded.await(5L, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("timed out waiting for main end");
                    }
                    ProfilerHooks.end(ENTITY);
                } catch (Throwable t) {
                    error.set(t);
                }
            }
        }, "secco-profiler-hooks-test");
        worker.start();
        assertTrue(workerBegun.await(5L, TimeUnit.SECONDS));
        ProfilerHooks.end(ENTITY);
        mainEnded.countDown();
        worker.join(5000L);
        assertNull(error.get());
        assertEquals(2L, SubsystemProfiler.get().snapshot(ENTITY).getCount());
    }
}
