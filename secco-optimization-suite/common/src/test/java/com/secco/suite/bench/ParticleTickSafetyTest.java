package com.secco.suite.bench;

import com.secco.suite.core.ParticleTickOptimization;
import org.junit.After;
import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Stage 13/14 safety checks on the JVM model: exception cleanup, multiple managers,
 * module toggle, lifecycle clear, reentrancy and concurrent independent managers.
 * These tests model ParticleManager.tick(); they are not a Minecraft runtime test.
 */
public class ParticleTickSafetyTest {
    private static final ParticleTickModel.Sheet[] SHEETS = ParticleTickModel.Sheet.values();

    @After
    public void resetFlag() {
        ParticleTickOptimization.setEnabled(false);
    }

    @Test
    public void separateManagersKeepSeparateScratchLists() {
        ParticleTickModel vanilla = new ParticleTickModel(false, true);
        ParticleTickModel first = new ParticleTickModel(true, true);
        ParticleTickModel second = new ParticleTickModel(true, true);
        for (ParticleTickModel model : new ParticleTickModel[]{vanilla, first, second}) {
            model.addEmitter(2, 0, ParticleTickModel.Sheet.CUSTOM, 1, false);
            model.addEmitter(3, 0, ParticleTickModel.Sheet.TERRAIN_SHEET, 1, false);
        }
        first.tick();
        second.tick();
        first.tick();
        second.tick();
        vanilla.tick();
        vanilla.tick();

        assertNotNull(first.scratchIdentity());
        assertNotNull(second.scratchIdentity());
        assertFalse(first.scratchIdentity().equals(second.scratchIdentity()));
        assertEquals(0, first.scratchSize());
        assertEquals(0, second.scratchSize());
        assertEquals(vanilla.trace(), first.trace());
        assertEquals(vanilla.trace(), second.trace());
    }

    @Test
    public void moduleToggleFallsBackToVanillaAndClearsScratch() {
        ParticleTickModel vanilla = new ParticleTickModel(false, true);
        ParticleTickModel toggled = new ParticleTickModel(true, true);
        for (ParticleTickModel model : new ParticleTickModel[]{vanilla, toggled}) {
            model.addEmitter(1, 0, ParticleTickModel.Sheet.CUSTOM, 1, false);
        }
        vanilla.tick();
        toggled.tick();
        assertEquals(0, toggled.scratchSize());
        assertNotNull(toggled.scratchIdentity());

        // Disable the module between ticks: the redirect must use a fresh list.
        toggled.setReuseEmitterScratch(false);
        for (ParticleTickModel model : new ParticleTickModel[]{vanilla, toggled}) {
            model.addEmitter(1, 0, ParticleTickModel.Sheet.CUSTOM, 1, false);
        }
        vanilla.tick();
        toggled.tick();
        assertEquals(0, toggled.emitterCount());
        assertEquals(0, toggled.scratchSize());

        // Re-enable: the existing scratch list is reused again.
        Object identity = toggled.scratchIdentity();
        toggled.setReuseEmitterScratch(true);
        for (ParticleTickModel model : new ParticleTickModel[]{vanilla, toggled}) {
            model.addEmitter(1, 0, ParticleTickModel.Sheet.CUSTOM, 1, false);
        }
        vanilla.tick();
        toggled.tick();
        assertEquals(identity, toggled.scratchIdentity());
        assertEquals(0, toggled.scratchSize());
        assertEquals(vanilla.trace(), toggled.trace());
    }

    @Test
    public void enabledFlagToggleDoesNotRetainExitedEmitterAfterNormalTick() {
        ParticleTickModel model = new ParticleTickModel(true, false);
        ParticleTickOptimization.setEnabled(true);
        model.addEmitter(1, 0, ParticleTickModel.Sheet.CUSTOM, 1, false);
        model.tick();
        assertEquals(0, model.emitterCount());
        assertEquals(0, model.scratchSize());
        ParticleTickOptimization.setEnabled(false);
        assertFalse(ParticleTickOptimization.isEnabled());
        assertEquals(0, model.scratchSize());
    }

    @Test
    public void exceptionClearsDeadEmitterReferenceAndPropagates() {
        ParticleTickModel vanilla = new ParticleTickModel(false, false);
        ParticleTickModel model = new ParticleTickModel(true, false);
        for (ParticleTickModel candidate : new ParticleTickModel[]{vanilla, model}) {
            candidate.addEmitter(1, 0, ParticleTickModel.Sheet.CUSTOM, 1, false);
            ParticleTickModel.FakeEmitter failing =
                    candidate.addEmitter(5, 0, ParticleTickModel.Sheet.CUSTOM, 1, false);
            failing.setThrowsOnTick(true);
        }
        String vanillaError = tickExpectingError(vanilla);
        String proposedError = tickExpectingError(model);
        assertEquals(vanillaError, proposedError);
        // Wrapper finally clears the scratch list immediately on exception.
        assertEquals(0, model.scratchSize());
        assertNotNull(model.scratchIdentity());

        // Module disable after the exception still leaves no retained reference.
        model.setReuseEmitterScratch(false);
        tickExpectingError(model);
        assertEquals(0, model.scratchSize());
    }

    private static String tickExpectingError(ParticleTickModel model) {
        try {
            model.tick();
            throw new AssertionError("expected IllegalStateException");
        } catch (IllegalStateException expected) {
            return expected.getClass().getName() + ":" + expected.getMessage();
        }
    }

    @Test
    public void rethrowUncheckedKeepsSameThrowable() {
        Throwable original = new IllegalStateException("same-instance");
        try {
            ParticleTickOptimization.rethrowUnchecked(original);
            throw new AssertionError("expected throwable");
        } catch (Throwable caught) {
            assertEquals(original, caught);
            assertEquals(original.getStackTrace().length, caught.getStackTrace().length);
        }
    }

    @Test
    public void clearParticlesAndNormalTickLeaveScratchEmpty() {
        ParticleTickModel model = new ParticleTickModel(true, false);
        model.addEmitter(1, 0, ParticleTickModel.Sheet.CUSTOM, 1, false);
        model.addEmitter(1, 0, ParticleTickModel.Sheet.CUSTOM, 1, false);
        model.tick();
        assertEquals(0, model.scratchSize());
        assertEquals(0, model.emitterCount());
        model.clearParticles();
        assertEquals(0, model.scratchSize());
        assertEquals(0, model.liveParticleCount());
        assertEquals(0, model.emitterCount());
    }

    @Test
    public void reentrantTickMatchesVanillaAndClearsOuterScratch() {
        ParticleTickModel vanilla = new ParticleTickModel(false, true);
        ParticleTickModel model = new ParticleTickModel(true, true);
        for (ParticleTickModel candidate : new ParticleTickModel[]{vanilla, model}) {
            candidate.addEmitter(1, 0, ParticleTickModel.Sheet.CUSTOM, 1, false);
            ParticleTickModel.FakeEmitter reentrant =
                    candidate.addEmitter(2, 0, ParticleTickModel.Sheet.CUSTOM, 1, false);
            reentrant.setReenterOnTick(true);
            candidate.spawn(ParticleTickModel.Sheet.CUSTOM, 2);
        }
        vanilla.tick();
        model.tick();
        assertEquals(vanilla.trace(), model.trace());
        assertEquals(vanilla.emitterCount(), model.emitterCount());
        assertEquals(vanilla.liveParticleCount(), model.liveParticleCount());
        StringBuilder vanillaState = new StringBuilder();
        StringBuilder proposedState = new StringBuilder();
        vanilla.appendSnapshot(vanillaState);
        model.appendSnapshot(proposedState);
        assertEquals(vanillaState.toString(), proposedState.toString());
        assertEquals(0, model.scratchSize());
    }

    @Test
    public void reentrantFailureCaughtByOuterEmitterKeepsOuterScratch() {
        ParticleTickModel vanilla = new ParticleTickModel(false, true);
        ParticleTickModel model = new ParticleTickModel(true, true);
        for (ParticleTickModel candidate : new ParticleTickModel[]{vanilla, model}) {
            candidate.addEmitter(1, 0, ParticleTickModel.Sheet.CUSTOM, 1, false);
            ParticleTickModel.FakeEmitter reentrant =
                    candidate.addEmitter(5, 0, ParticleTickModel.Sheet.CUSTOM, 1, false);
            reentrant.setReenterCatchOnTick(true);
            ParticleTickModel.FakeEmitter failing =
                    candidate.addEmitter(5, 0, ParticleTickModel.Sheet.CUSTOM, 1, false);
            failing.setThrowsOnceOnTick(true);
        }
        vanilla.tick();
        model.tick();
        assertEquals(vanilla.trace(), model.trace());
        assertEquals(vanilla.emitterCount(), model.emitterCount());
        assertEquals(2, model.emitterCount());
        assertEquals(0, model.scratchSize());

        // The scratch must still be reusable and empty after the nested failure.
        for (ParticleTickModel candidate : new ParticleTickModel[]{vanilla, model}) {
            candidate.addEmitter(1, 0, ParticleTickModel.Sheet.CUSTOM, 1, false);
        }
        vanilla.tick();
        model.tick();
        assertEquals(vanilla.emitterCount(), model.emitterCount());
        assertEquals(0, model.scratchSize());
    }

    @Test
    public void independentManagersCanTickOnSeparateThreads() throws Exception {
        final Throwable[] failure = new Throwable[2];
        final String[] results = new String[2];
        Runnable task = new Runnable() {
            @Override
            public void run() {
                int index = Thread.currentThread().getName().endsWith("b") ? 1 : 0;
                try {
                    results[index] = runWorkload(new ParticleTickModel(true, true), index);
                } catch (Throwable error) {
                    failure[index] = error;
                }
            }
        };
        Thread first = new Thread(task, "particle-manager-a");
        Thread second = new Thread(task, "particle-manager-b");
        first.start();
        second.start();
        first.join();
        second.join();
        assertNull(failure[0]);
        assertNull(failure[1]);
        assertEquals(runWorkload(new ParticleTickModel(false, true), 0), results[0]);
        assertEquals(runWorkload(new ParticleTickModel(false, true), 1), results[1]);
    }

    private static String runWorkload(ParticleTickModel model, long seed) {
        Random random = new Random(seed);
        StringBuilder trace = new StringBuilder();
        for (int tick = 0; tick < 100; tick++) {
            int spawns = random.nextInt(3);
            for (int i = 0; i < spawns; i++) {
                model.spawn(SHEETS[random.nextInt(SHEETS.length)], 1 + random.nextInt(4));
            }
            if (random.nextInt(4) == 0) {
                model.addEmitter(1 + random.nextInt(3), random.nextInt(2),
                        SHEETS[random.nextInt(SHEETS.length)], 1 + random.nextInt(2), false);
            }
            model.tick();
            model.appendSnapshot(trace);
            assertTrue("scratchSize=" + model.scratchSize(), model.scratchSize() <= 0);
        }
        trace.append(model.trace());
        return trace.toString();
    }
}
