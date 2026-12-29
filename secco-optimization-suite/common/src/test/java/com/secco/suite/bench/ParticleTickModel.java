package com.secco.suite.bench;

import java.util.AbstractQueue;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Queue;

/**
 * Test/benchmark model of the vanilla 1.20.1 / 1.21.1 ParticleManager.tick() path.
 * It mirrors the bytecode-verified structure: capturing forEach lambda, new ArrayList
 * for dead emitters when emitters are active, Queue.removeAll, and computeIfAbsent with
 * an EvictingQueue of capacity 16384 per texture sheet.
 *
 * The only difference between baseline and proposed mode is the emitter scratch list.
 * This model is a harness, not a replacement for Minecraft runtime tests.
 */
public final class ParticleTickModel {
    public enum Sheet {
        TERRAIN_SHEET,
        PARTICLE_SHEET_OPAQUE,
        PARTICLE_SHEET_LIT,
        PARTICLE_SHEET_TRANSLUCENT,
        CUSTOM
    }

    public static final int MAX_PARTICLE_COUNT = 16384;

    public static final class FakeParticle {
        final int id;
        final Sheet type;
        final int maxAge;
        int age;
        boolean alive = true;

        FakeParticle(int id, Sheet type, int maxAge) {
            this.id = id;
            this.type = type;
            this.maxAge = maxAge;
        }

        Sheet getType() {
            return type;
        }

        boolean isAlive() {
            return alive;
        }

        void tick() {
            age++;
            if (age >= maxAge) {
                alive = false;
            }
        }
    }

    public static final class FakeEmitter {
        final int id;
        final ParticleTickModel owner;
        final int particlesPerTick;
        final Sheet spawnSheet;
        final int spawnMaxAge;
        final boolean addEmitterOnTick;
        boolean throwsOnTick;
        boolean throwsOnceOnTick;
        boolean reenterOnTick;
        boolean reenterCatchOnTick;
        int life;
        boolean alive = true;

        FakeEmitter(int id, int life, ParticleTickModel owner, int particlesPerTick,
                    Sheet spawnSheet, int spawnMaxAge, boolean addEmitterOnTick) {
            this.id = id;
            this.life = life;
            this.owner = owner;
            this.particlesPerTick = particlesPerTick;
            this.spawnSheet = spawnSheet;
            this.spawnMaxAge = spawnMaxAge;
            this.addEmitterOnTick = addEmitterOnTick;
        }

        boolean isAlive() {
            return alive;
        }

        public void setThrowsOnTick(boolean throwsOnTick) {
            this.throwsOnTick = throwsOnTick;
        }

        public void setReenterOnTick(boolean reenterOnTick) {
            this.reenterOnTick = reenterOnTick;
        }

        public void setReenterCatchOnTick(boolean reenterCatchOnTick) {
            this.reenterCatchOnTick = reenterCatchOnTick;
        }

        public void setThrowsOnceOnTick(boolean throwsOnceOnTick) {
            this.throwsOnceOnTick = throwsOnceOnTick;
        }

        void tick() {
            if (throwsOnTick) {
                throw new IllegalStateException("simulated emitter tick failure");
            }
            if (throwsOnceOnTick) {
                throwsOnceOnTick = false;
                throw new IllegalStateException("simulated one-shot emitter tick failure");
            }
            if (reenterOnTick) {
                reenterOnTick = false;
                owner.tick();
            }
            if (reenterCatchOnTick) {
                reenterCatchOnTick = false;
                try {
                    owner.tick();
                } catch (IllegalStateException expected) {
                    // The outer emitter continues after the nested tick failed.
                }
            }
            if (addEmitterOnTick) {
                owner.addEmitter(20, 0, Sheet.CUSTOM, 1, false);
            }
            for (int i = 0; i < particlesPerTick; i++) {
                owner.spawn(spawnSheet, spawnMaxAge);
            }
            life--;
            if (life <= 0) {
                alive = false;
            }
        }
    }

    /** Emulates Guava EvictingQueue.create(16384). */
    static final class BoundedQueue extends AbstractQueue<FakeParticle> {
        private final int maxSize;
        private final ArrayDeque<FakeParticle> delegate = new ArrayDeque<FakeParticle>();

        BoundedQueue(int maxSize) {
            this.maxSize = maxSize;
        }

        @Override
        public Iterator<FakeParticle> iterator() {
            return delegate.iterator();
        }

        @Override
        public int size() {
            return delegate.size();
        }

        @Override
        public boolean offer(FakeParticle particle) {
            if (maxSize == 0) {
                return false;
            }
            if (delegate.size() >= maxSize) {
                delegate.pollFirst();
            }
            delegate.addLast(particle);
            return true;
        }

        @Override
        public FakeParticle poll() {
            return delegate.pollFirst();
        }

        @Override
        public FakeParticle peek() {
            return delegate.peekFirst();
        }

        @Override
        public void clear() {
            delegate.clear();
        }
    }

    private final IdentityHashMap<Sheet, Queue<FakeParticle>> particles =
            new IdentityHashMap<Sheet, Queue<FakeParticle>>();
    private final Queue<FakeEmitter> newEmitterParticles = new ArrayDeque<FakeEmitter>();
    private final Queue<FakeParticle> newParticles = new ArrayDeque<FakeParticle>();

    private boolean reuseEmitterScratch;
    private ArrayList<FakeEmitter> emitterScratch;
    private boolean scratchInUse;
    private int scratchNested;
    private final StringBuilder trace = new StringBuilder();
    private boolean tracing;

    // Deterministic workload state.
    private int nextParticleId;
    private int nextEmitterId;

    // Prevent dead-code elimination in the benchmark and provide a checksum.
    long tickedParticleCount;
    long tickedEmitterCount;

    public ParticleTickModel(boolean reuseEmitterScratch, boolean tracing) {
        this.reuseEmitterScratch = reuseEmitterScratch;
        this.tracing = tracing;
    }

    public void setTracing(boolean tracing) {
        this.tracing = tracing;
    }

    public void setReuseEmitterScratch(boolean reuseEmitterScratch) {
        this.reuseEmitterScratch = reuseEmitterScratch;
    }

    public Object scratchIdentity() {
        return emitterScratch == null ? null : Integer.valueOf(System.identityHashCode(emitterScratch));
    }

    public FakeParticle spawn(Sheet sheet, int maxAge) {
        FakeParticle particle = new FakeParticle(nextParticleId++, sheet, maxAge);
        newParticles.add(particle);
        if (tracing) {
            trace.append("enqueueP:").append(particle.id).append(';');
        }
        return particle;
    }

    public FakeEmitter createEmitter(int life, int particlesPerTick, Sheet spawnSheet,
                                     int spawnMaxAge, boolean addEmitterOnTick) {
        return new FakeEmitter(nextEmitterId++, life, this, particlesPerTick,
                spawnSheet, spawnMaxAge, addEmitterOnTick);
    }

    public FakeEmitter addEmitter(int life, int particlesPerTick, Sheet spawnSheet,
                                  int spawnMaxAge, boolean addEmitterOnTick) {
        FakeEmitter emitter = createEmitter(life, particlesPerTick, spawnSheet, spawnMaxAge, addEmitterOnTick);
        requeueEmitter(emitter, life);
        return emitter;
    }

    /** Re-adds an existing emitter without allocating a new emitter object (benchmark helper). */
    public void requeueEmitter(FakeEmitter emitter, int life) {
        emitter.life = life;
        emitter.alive = true;
        newEmitterParticles.add(emitter);
        if (tracing) {
            trace.append("enqueueE:").append(emitter.id).append(';');
        }
    }

    public void tick() {
        this.particles.forEach((sheet, queue) -> {
            this.tickParticles(queue);
        });
        if (!this.newEmitterParticles.isEmpty()) {
            List<FakeEmitter> list;
            boolean usingScratch = false;
            if (scratchInUse) {
                list = new ArrayList<FakeEmitter>();
                scratchNested++;
            } else if (reuseEmitterScratch) {
                if (emitterScratch == null) {
                    emitterScratch = new ArrayList<FakeEmitter>();
                }
                emitterScratch.clear();
                scratchInUse = true;
                usingScratch = true;
                list = emitterScratch;
            } else {
                list = new ArrayList<FakeEmitter>();
            }

            try {
                for (FakeEmitter emitterParticle : this.newEmitterParticles) {
                    if (tracing) {
                        trace.append("tickE:").append(emitterParticle.id).append(';');
                    }
                    emitterParticle.tick();
                    tickedEmitterCount++;
                    if (!emitterParticle.isAlive()) {
                        list.add(emitterParticle);
                    }
                }
            } catch (RuntimeException | Error throwable) {
                clearScratchOnFailure();
                throw throwable;
            }

            try {
                this.newEmitterParticles.removeAll(list);
            } finally {
                if (usingScratch && list == emitterScratch) {
                    emitterScratch.clear();
                    scratchInUse = false;
                } else if (scratchInUse && scratchNested > 0) {
                    scratchNested--;
                }
            }
        }

        FakeParticle particle;
        if (!this.newParticles.isEmpty()) {
            while ((particle = this.newParticles.poll()) != null) {
                this.particles.computeIfAbsent(particle.getType(),
                        sheet -> new BoundedQueue(MAX_PARTICLE_COUNT)).add(particle);
            }
        }
    }

    private void clearScratchOnFailure() {
        if (scratchNested > 0) {
            scratchNested--;
            return;
        }
        if (emitterScratch != null) {
            emitterScratch.clear();
        }
        scratchInUse = false;
    }

    /** Mirrors ParticleManager.clearParticles(): clears particle/emitter queues, not the scratch list. */
    public void clearParticles() {
        this.particles.clear();
        this.newParticles.clear();
        this.newEmitterParticles.clear();
    }

    private void tickParticles(Collection<FakeParticle> queue) {
        if (!queue.isEmpty()) {
            Iterator<FakeParticle> iterator = queue.iterator();
            while (iterator.hasNext()) {
                FakeParticle particle = iterator.next();
                particle.tick();
                tickedParticleCount++;
                if (tracing) {
                    trace.append("tickP:").append(particle.id).append(';');
                }
                if (!particle.isAlive()) {
                    if (tracing) {
                        trace.append("removeP:").append(particle.id).append(';');
                    }
                    iterator.remove();
                }
            }
        }
    }

    public int liveParticleCount() {
        int total = 0;
        for (Queue<FakeParticle> queue : particles.values()) {
            total += queue.size();
        }
        return total;
    }

    public int emitterCount() {
        return newEmitterParticles.size();
    }

    public int scratchSize() {
        return emitterScratch == null ? -1 : emitterScratch.size();
    }

    public String trace() {
        return trace.toString();
    }

    public void appendSnapshot(StringBuilder out) {
        out.append("state{");
        for (Sheet sheet : Sheet.values()) {
            out.append(sheet).append(":[");
            Queue<FakeParticle> queue = particles.get(sheet);
            if (queue != null) {
                for (FakeParticle particle : queue) {
                    out.append(particle.id).append(',');
                }
            }
            out.append("];");
        }
        out.append("new:[");
        for (FakeParticle particle : newParticles) {
            out.append(particle.id).append(',');
        }
        out.append("];emit:[");
        for (FakeEmitter emitter : newEmitterParticles) {
            out.append(emitter.id).append(',');
        }
        out.append("]}");
    }
}
