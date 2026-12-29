package com.secco.suite.fabric;

import com.secco.suite.SuiteEnvironment;
import com.secco.suite.core.SuiteCore;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.server.world.ServerWorld;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.TreeMap;

/**
 * Independent Fabric entrypoint for Minecraft 1.21.11.
 *
 * <p>Stage 19 adapter. It is built only with the 1.21.11 Yarn mappings
 * (1.21.11+build.6) and Fabric API 0.141.7+1.21.11. It does not share compiled classes
 * with the 1.20.1 or 1.21.1 adapters. The Core, Diagnostics and Benchmark code comes
 * from the common module, which is recompiled for Java 21 in this module.</p>
 */
public final class SeccoSuiteFabricMod implements ModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("SeccoSuite");
    private static volatile SuiteCore core;

    public static SuiteCore getCore() {
        return core;
    }

    private static int dimensionId(ServerWorld world) {
        try {
            String id = world.getRegistryKey().getValue().toString();
            if (id.contains("nether")) {
                return 1;
            }
            if (id.contains("end")) {
                return 2;
            }
            return 0;
        } catch (Throwable t) {
            return 0;
        }
    }

    @Override
    public void onInitialize() {
        Path gameDir = FabricLoader.getInstance().getGameDir();
        Path configDir = FabricLoader.getInstance().getConfigDir().resolve("secco-suite");
        Map<String, String> mods = new TreeMap<String, String>();
        for (ModContainer container : FabricLoader.getInstance().getAllMods()) {
            mods.put(container.getMetadata().getId(), container.getMetadata().getVersion().getFriendlyString());
        }
        String mcVersion = mods.containsKey("minecraft") ? mods.get("minecraft") : "unknown";
        String loaderVersion = mods.containsKey("fabricloader") ? mods.get("fabricloader") : "unknown";
        String apiVersion = mods.containsKey("fabric-api") ? mods.get("fabric-api") : "unknown";
        boolean android = Files.isRegularFile(Paths.get("/system/build.prop"));
        SuiteEnvironment environment = new SuiteEnvironment.Builder(gameDir, configDir)
                .minecraftVersion(mcVersion)
                .loaderVersion(loaderVersion)
                .fabricApiVersion(apiVersion)
                .android(android)
                .detectedMods(mods)
                .build();

        final SuiteCore suiteCore = new SuiteCore();
        suiteCore.initialize(environment, new Slf4jSuiteLog(LOGGER));
        suiteCore.start();
        com.secco.suite.profile.SubsystemProfiler.get().setEnabled(suiteCore.isProfilingEnabled());
        core = suiteCore;

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, env) ->
                SeccoBenchCommand.register(dispatcher, suiteCore));
        ServerTickEvents.START_SERVER_TICK.register(server -> suiteCore.onServerTickStart(System.nanoTime()));
        ServerTickEvents.END_SERVER_TICK.register(server -> suiteCore.onServerTickEnd(System.nanoTime()));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> suiteCore.onServerStarted());
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> suiteCore.onServerStopping());
        ServerChunkEvents.CHUNK_LOAD.register((world, chunk) ->
                suiteCore.onChunkLoad(chunk.getPos().toLong(), dimensionId(world)));

        LOGGER.info("[SeccoSuite] adapter=mc1.21.11 core initialized (mc={}, loader={}, fabric-api={})",
                mcVersion, loaderVersion, apiVersion);
    }
}
