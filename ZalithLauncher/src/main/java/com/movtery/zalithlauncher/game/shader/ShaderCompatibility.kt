/*
 * Secco Launcher
 * Derived from Zalith Launcher 2 (Copyright (C) 2025-2026 MovTery and contributors)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.movtery.zalithlauncher.game.shader

import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.game.version.installed.Version
import java.io.File
import java.util.zip.ZipFile

/**
 * Static compatibility check for Iris shader packs. The launcher does not run
 * Minecraft or compile shaders, so this check never returns COMPATIBLE without
 * a real in-game test. It reports clear failures (missing Iris, missing loader,
 * invalid pack) and marks runtime-only items as UNKNOWN or PARTIALLY_COMPATIBLE.
 */
object ShaderCompatibilityChecker {
    private val SUPPORTED_LOADERS = setOf(ModLoader.FABRIC, ModLoader.QUILT, ModLoader.NEOFORGE)
    private val RISKY_FEATURES = setOf(
        "COMPUTE_SHADERS", "SSBO", "CUSTOM_IMAGES", "REVERSED_CULLING",
        "PER_PIXEL_LIGHTING", "SEPARATE_HARDWARE_SAMPLERS"
    )

    fun evaluate(
        version: Version,
        gameDir: File,
        summary: ShaderPackSummary,
        details: ShaderPackDetails?,
        irisMod: IrisModInfo?
    ): ShaderCompatibilityResult {
        val checks = ArrayList<ShaderCheckItem>()
        val packValid = summary.valid
        checks.add(
            ShaderCheckItem(
                ShaderCheckType.PACK_ZIP,
                if (packValid) ShaderCheckStatus.PASS else ShaderCheckStatus.FAIL,
                summary.parseError ?: summary.fileName
            )
        )
        checks.add(
            ShaderCheckItem(
                ShaderCheckType.SHADERS_DIR,
                if (packValid) ShaderCheckStatus.PASS else ShaderCheckStatus.FAIL
            )
        )

        val mcVersion = version.getVersionInfo()?.minecraftVersion
            ?: version.getVersionName()
        checks.add(
            ShaderCheckItem(
                ShaderCheckType.MINECRAFT_VERSION,
                ShaderCheckStatus.UNKNOWN,
                mcVersion
            )
        )

        val loaderInfo = version.getVersionInfo()?.loaderInfos
            ?.firstOrNull { it.loader in SUPPORTED_LOADERS }
        if (loaderInfo != null) {
            checks.add(
                ShaderCheckItem(
                    ShaderCheckType.MOD_LOADER,
                    ShaderCheckStatus.PASS,
                    "${loaderInfo.loader.displayName} ${loaderInfo.version}".trim()
                )
            )
        } else {
            val primary = version.getVersionInfo()?.primaryLoader
            checks.add(
                ShaderCheckItem(
                    ShaderCheckType.MOD_LOADER,
                    ShaderCheckStatus.FAIL,
                    primary?.let { "${it.loader.displayName} ${it.version}".trim() } ?: ""
                )
            )
        }

        if (irisMod != null) {
            checks.add(
                ShaderCheckItem(
                    ShaderCheckType.IRIS_MOD,
                    ShaderCheckStatus.PASS,
                    irisMod.version
                )
            )
        } else {
            checks.add(
                ShaderCheckItem(
                    ShaderCheckType.IRIS_MOD,
                    ShaderCheckStatus.FAIL
                )
            )
        }

        val required = summary.requiredFeatures
        if (required.isEmpty()) {
            checks.add(
                ShaderCheckItem(
                    ShaderCheckType.REQUIRED_FEATURES,
                    ShaderCheckStatus.PASS
                )
            )
        } else {
            checks.add(
                ShaderCheckItem(
                    ShaderCheckType.REQUIRED_FEATURES,
                    ShaderCheckStatus.WARN,
                    required.joinToString(", ")
                )
            )
        }

        val versions = details?.analysis?.glslVersions.orEmpty()
        checks.add(
            ShaderCheckItem(
                ShaderCheckType.GLSL_VERSION,
                ShaderCheckStatus.UNKNOWN,
                versions.joinToString(", ")
            )
        )

        checks.add(
            ShaderCheckItem(
                ShaderCheckType.OPENGL_REQUIREMENT,
                ShaderCheckStatus.UNKNOWN,
                "OpenGL 3.2+ / GLES 3"
            )
        )
        checks.add(
            ShaderCheckItem(
                ShaderCheckType.RUNTIME_TEST,
                ShaderCheckStatus.UNKNOWN
            )
        )

        val hasFailure = checks.any { it.status == ShaderCheckStatus.FAIL }
        val riskyFeature = required.any { it.uppercase() in RISKY_FEATURES }
        val level = when {
            hasFailure -> ShaderCompatibilityLevel.INCOMPATIBLE
            riskyFeature -> ShaderCompatibilityLevel.PARTIALLY_COMPATIBLE
            else -> ShaderCompatibilityLevel.UNKNOWN
        }
        return ShaderCompatibilityResult(level, checks)
    }

    /**
     * Finds the Iris mod in the instance mods folder. Only enabled jars are
     * scanned. Supports Fabric/Quilt (fabric.mod.json) and NeoForge/Forge TOML.
     */
    fun findIrisMod(gameDir: File): IrisModInfo? {
        val modsDir = File(gameDir, "mods")
        val files = modsDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("jar", true) }
            ?.sortedBy { it.name }
            ?: return null
        for (file in files) {
            val found = readIrisFromJar(file)
            if (found != null) return found
        }
        return null
    }

    private fun readIrisFromJar(file: File): IrisModInfo? {
        return try {
            ZipFile(file).use { zip ->
                val fabric = zip.getEntry("fabric.mod.json")
                if (fabric != null) {
                    val text = zip.getInputStream(fabric).use { it.readBytes().toString(Charsets.UTF_8) }
                    val json = runCatching { org.json.JSONObject(text) }.getOrNull()
                    if (json != null && json.optString("id").equals("iris", true)) {
                        val version = json.optString("version", "?").ifBlank { "?" }
                        return IrisModInfo(version, file.name)
                    }
                }
                for (tomlName in listOf("META-INF/neoforge.mods.toml", "META-INF/mods.toml")) {
                    val entry = zip.getEntry(tomlName) ?: continue
                    val text = zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }
                    if (Regex("modId\\s*=\\s*\"iris\"", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
                        val version = Regex("version\\s*=\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1) ?: "?"
                        return IrisModInfo(version, file.name)
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }
}
