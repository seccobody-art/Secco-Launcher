package com.secco.suite.bench;

import org.junit.Test;

import java.util.ConcurrentModificationException;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Behaviour equivalence and capacity tests for the Stage 12 emitter scratch-list change (JVM model). */
public class ParticleTickEquivalenceTest {
    private static final ParticleTickModel.Sheet[] SHEETS = ParticleTickModel.Sheet.values();

    @Test
    public void randomWorkloadProducesIdenticalTraceAndState() {
        String vanilla = runWorkload(false);
        String proposed = runWorkload(true);
        assertEquals(vanilla, proposed);
    }

    private static String runWorkload(boolean reuse) {
        ParticleTickModel model = new ParticleTickModel(reuse, true);
        Random random = new Random(123456789L);
        StringBuilder trace = new StringBuilder();
        for (int tick = 0; tick < 400; tick++) {
            int spawns = random.nextInt(4);
            for (int i = 0; i < spawns; i++) {
                model.spawn(SHEETS[random.nextInt(SHEETS.length)], 1 + random.nextInt(5));
            }
            if (random.nextInt(5) == 0) {
                model.addEmitter(1 + random.nextInt(4), random.nextInt(3),
                        SHEETS[random.nextInt(SHEETS.length)], 1 + random.nextInt(3), false);
            }
            model.tick();
            model.appendSnapshot(trace);
        }
        trace.append(model.trace());
        return trace.toString();
    }

    @Test
    public void spawnAndUpdateOrderArePreserved() {
        ParticleTickModel vanilla = new ParticleTickModel(false, true);
        ParticleTickModel proposed = new ParticleTickModel(true, true);
        for (ParticleTickModel model : new ParticleTickModel[]{vanilla, proposed}) {
            model.spawn(ParticleTickModel.Sheet.CUSTOM, 10);
            model.spawn(ParticleTickModel.Sheet.TERRAIN_SHEET, 10);
            model.spawn(ParticleTickModel.Sheet.CUSTOM, 10);
            model.spawn(ParticleTickModel.Sheet.TERRAIN_SHEET, 10);
            model.tick();
            model.tick();
        }
        assertEquals(vanilla.trace(), proposed.trace());
        assertTrue(proposed.trace().contains("tickP:0;tickP:2;"));
        assertTrue(proposed.trace().contains("tickP:1;tickP:3;"));
    }

    @Test
    public void particleAndEmitterLifecycleArePreserved() {
        ParticleTickModel vanilla = new ParticleTickModel(false, true);
        ParticleTickModel proposed = new ParticleTickModel(true, true);
        for (ParticleTickModel model : new ParticleTickModel[]{vanilla, proposed}) {
            model.spawn(ParticleTickModel.Sheet.CUSTOM, 2);
            model.addEmitter(2, 1, ParticleTickModel.Sheet.CUSTOM, 1, false);
            model.tick();
            assertEquals(1, model.emitterCount());
            model.tick();
            assertEquals(0, model.emitterCount());
            model.tick();
            assertEquals(0, model.liveParticleCount());
        }
        assertEquals(vanilla.trace(), proposed.trace());
        assertEquals(0, proposed.scratchSize());
    }

    @Test
    public void queueCapacityAndEvictionOrderAreUnchanged() {
        ParticleTickModel vanilla = new ParticleTickModel(false, false);
        ParticleTickModel proposed = new ParticleTickModel(true, false);
        for (ParticleTickModel model : new ParticleTickModel[]{vanilla, proposed}) {
            for (int i = 0; i < ParticleTickModel.MAX_PARTICLE_COUNT + 1; i++) {
                model.spawn(ParticleTickModel.Sheet.CUSTOM, 1000);
            }
            model.tick();
            assertEquals(ParticleTickModel.MAX_PARTICLE_COUNT, model.liveParticleCount());
            model.tick();
            assertEquals(ParticleTickModel.MAX_PARTICLE_COUNT, model.liveParticleCount());
        }
        assertEquals(vanilla.tickedParticleCount, proposed.tickedParticleCount);
        assertEquals(ParticleTickModel.MAX_PARTICLE_COUNT, proposed.tickedParticleCount);
    }

    @Test
    public void concurrentModificationBehaviorIsUnchanged() {
        String vanilla = runEmitterAppendDuringTick(false);
        String proposed = runEmitterAppendDuringTick(true);
        assertEquals(vanilla, proposed);
    }

    private static String runEmitterAppendDuringTick(boolean reuse) {
        ParticleTickModel model = new ParticleTickModel(reuse, true);
        StringBuilder out = new StringBuilder();
        model.addEmitter(5, 0, ParticleTickModel.Sheet.CUSTOM, 1, true);
        model.addEmitter(5, 0, ParticleTickModel.Sheet.CUSTOM, 1, false);
        boolean threw = false;
        try {
            model.tick();
        } catch (ConcurrentModificationException expected) {
            threw = true;
        }
        out.append("threw=").append(threw).append(";emitters=").append(model.emitterCount())
                .append(";trace=").append(model.trace());
        model.appendSnapshot(out);
        return out.toString();
    }

    @Test
    public void scratchListKeepsNoReferencesAfterRemoveAll() {
        ParticleTickModel model = new ParticleTickModel(true, false);
        model.addEmitter(1, 0, ParticleTickModel.Sheet.CUSTOM, 1, false);
        model.tick();
        assertEquals(0, model.emitterCount());
        assertEquals(0, model.scratchSize());
    }
}
