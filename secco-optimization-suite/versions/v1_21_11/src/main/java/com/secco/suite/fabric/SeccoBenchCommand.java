package com.secco.suite.fabric;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.secco.suite.core.SuiteCore;
import com.secco.suite.profile.SubsystemProfiler;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;

/** 1.21.11 command adapter: /seccobench status, start, stop, report, modules, module, profile, safe-mode reset. */
public final class SeccoBenchCommand {
    private SeccoBenchCommand() {
    }

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher, final SuiteCore core) {
        dispatcher.register(CommandManager.literal("seccobench")
                .then(CommandManager.literal("status").executes(ctx -> {
                    reply(ctx, core.benchmarkStatus());
                    return 1;
                }))
                .then(CommandManager.literal("start").executes(ctx -> {
                    reply(ctx, core.startBenchmark());
                    return 1;
                }))
                .then(CommandManager.literal("stop").executes(ctx -> {
                    reply(ctx, core.stopBenchmark());
                    return 1;
                }))
                .then(CommandManager.literal("report").executes(ctx -> {
                    reply(ctx, core.reportBenchmark());
                    return 1;
                }))
                .then(CommandManager.literal("modules").executes(ctx -> {
                    reply(ctx, core.moduleStatesText());
                    return 1;
                }))
                .then(CommandManager.literal("module")
                        .then(CommandManager.argument("id", StringArgumentType.word())
                                .then(CommandManager.argument("enabled", BoolArgumentType.bool())
                                        .executes(ctx -> {
                                            String id = StringArgumentType.getString(ctx, "id");
                                            boolean enabled = BoolArgumentType.getBool(ctx, "enabled");
                                            reply(ctx, core.setModuleEnabled(id, enabled));
                                            return 1;
                                        }))))
                .then(CommandManager.literal("profile").executes(ctx -> {
                    StringBuilder out = new StringBuilder();
                    for (SubsystemProfiler.Subsystem subsystem : SubsystemProfiler.Subsystem.values()) {
                        if (out.length() > 0) {
                            out.append('\n');
                        }
                        out.append(SubsystemProfiler.get().snapshot(subsystem).toString());
                    }
                    reply(ctx, out.length() == 0 ? "no profiling data" : out.toString());
                    return 1;
                }))
                .then(CommandManager.literal("safe-mode")
                        .then(CommandManager.literal("reset").executes(ctx -> {
                            reply(ctx, core.resetSafeMode());
                            return 1;
                        })))
        );
    }

    private static void reply(CommandContext<ServerCommandSource> ctx, String message) {
        ctx.getSource().sendMessage(Text.literal(message));
    }
}
