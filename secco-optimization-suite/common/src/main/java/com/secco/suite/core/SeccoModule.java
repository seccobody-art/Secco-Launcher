package com.secco.suite.core;

/** Lifecycle and optional hooks for a Suite module. Default methods keep modules small. */
public interface SeccoModule extends AutoCloseable {
    ModuleDescriptor descriptor();

    void onEnable(SuiteContext context) throws Exception;

    void onDisable();

    default void onServerTickStart(long nanoTime) {
    }

    default void onServerTickEnd(long nanoTime) {
    }

    default void onClientTickStart(long nanoTime) {
    }

    default void onClientTickEnd(long nanoTime) {
    }

    default void onFrame(long nanoTime) {
    }

    default void onServerStarted() {
    }

    default void onServerStopping() {
    }

    default void onClientStarted() {
    }

    default void onClientStopping() {
    }

    default void onChunkLoad() {
    }

    /** Chunk-aware hook. The default delegates to the legacy no-argument hook. */
    default void onChunkLoad(long chunkKey) {
        onChunkLoad();
    }

    /** Dimension-aware chunk hook. The default delegates to the chunk-key hook. */
    default void onChunkLoad(long chunkKey, int dimensionId) {
        onChunkLoad(chunkKey);
    }

    @Override
    default void close() {
        onDisable();
    }
}