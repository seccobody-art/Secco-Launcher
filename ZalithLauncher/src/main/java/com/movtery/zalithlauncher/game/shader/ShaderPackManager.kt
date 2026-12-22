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

import android.content.Context
import android.net.Uri
import com.movtery.zalithlauncher.context.getFileName
import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionFolders
import com.movtery.zalithlauncher.path.PathManager
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Properties

/**
 * Real file operations for the Shader Manager. Shader pack files are kept in
 * the instance shaderpacks directory. Activation is written to Iris
 * config/iris.properties and per-pack option values are written to
 * shaderpacks/<pack>.txt, the format Iris itself reads and writes.
 */
object ShaderPackManager {
    private val SUPPORTED_LOADERS = setOf(ModLoader.FABRIC, ModLoader.QUILT, ModLoader.NEOFORGE)
    private val MAX_IMPORT_BYTES = 256L * 1024 * 1024

    fun gameDir(version: Version): File = version.getGameDir()

    fun shaderpacksDir(version: Version): File = VersionFolders.SHADERS.getDir(gameDir(version))

    fun irisPropertiesFile(version: Version): File = File(gameDir(version), "config/iris.properties")

    fun optionFile(version: Version, fileName: String): File =
        File(shaderpacksDir(version), "$fileName.txt")

    fun listSummaries(version: Version): List<ShaderPackSummary> {
        val dir = shaderpacksDir(version)
        val files = dir.listFiles()
            ?.filter { it.isFile && it.extension.equals("zip", true) }
            ?.sortedWith(compareBy({ it.name.lowercase() }, { it.name }))
            ?: return emptyList()
        return files.map { ShaderPackParser.parseSummary(it) }
    }

    fun loadDetails(version: Version, fileName: String): ShaderPackDetails {
        val file = requirePackFile(version, fileName)
        return ShaderPackParser.parseDetails(file)
    }

    fun findIrisMod(version: Version): IrisModInfo? =
        ShaderCompatibilityChecker.findIrisMod(gameDir(version))

    fun hasSupportedLoader(version: Version): Boolean =
        version.getVersionInfo()?.loaderInfos?.any { it.loader in SUPPORTED_LOADERS } == true

    fun readIrisConfig(version: Version): IrisConfigState {
        val file = irisPropertiesFile(version)
        if (!file.isFile) return IrisConfigState(null, false)
        return try {
            val props = Properties()
            FileInputStream(file).use { props.load(it) }
            val pack = props.getProperty("shaderPack")
                ?.takeIf { it.isNotBlank() && it != "(internal)" && it != "(off)" }
            IrisConfigState(
                shaderPack = pack,
                enableShaders = !"false".equals(props.getProperty("enableShaders"))
            )
        } catch (_: Exception) {
            IrisConfigState(null, false)
        }
    }

    fun enablePack(version: Version, fileName: String): Result<Unit> = runIO {
        val packFile = requirePackFile(version, fileName)
        val summary = ShaderPackParser.parseSummary(packFile)
        if (!summary.valid) throw ShaderManagerException(ShaderError.NO_SHADERS_DIR)
        if (findIrisMod(version) == null) throw ShaderManagerException(ShaderError.IRIS_NOT_INSTALLED)
        if (!hasSupportedLoader(version)) throw ShaderManagerException(ShaderError.UNSUPPORTED_LOADER)
        updateIrisProperties(version) { props ->
            props.setProperty("shaderPack", fileName)
            props.setProperty("enableShaders", "true")
        }
        Unit
    }

    fun disableShaders(version: Version): Result<Unit> = runIO {
        if (irisPropertiesFile(version).isFile) {
            updateIrisProperties(version) { props ->
                props.setProperty("enableShaders", "false")
            }
        }
        Unit
    }

    fun deletePack(version: Version, fileName: String): Result<Unit> = runIO {
        val packFile = requirePackFile(version, fileName)
        if (!packFile.delete() && packFile.exists()) throw ShaderManagerException(ShaderError.IO_FAILED)
        val txt = optionFile(version, fileName)
        if (txt.exists()) txt.delete()
        val config = readIrisConfig(version)
        if (config.shaderPack == fileName) {
            updateIrisProperties(version) { props ->
                props.setProperty("shaderPack", "")
                props.setProperty("enableShaders", "false")
            }
        }
        Unit
    }

    fun renamePack(version: Version, fileName: String, newBaseName: String): Result<String> = runIO {
        val trimmed = newBaseName.trim()
        if (trimmed.isEmpty() || trimmed == "." || trimmed == ".." ||
            trimmed.any { it in "/\\:*?\"<>|\u0000" }
        ) {
            throw ShaderManagerException(ShaderError.INVALID_NAME)
        }
        val oldFile = requirePackFile(version, fileName)
        val newName = if (trimmed.endsWith(".zip", true)) trimmed else "$trimmed.zip"
        if (newName.equals(fileName, true) && newName != fileName) {
            // Only extension letter case differs; allow the rename.
        }
        val dir = shaderpacksDir(version)
        val newFile = File(dir, newName)
        if (newFile.exists() && newFile.canonicalPath != oldFile.canonicalPath) {
            throw ShaderManagerException(ShaderError.NAME_EXISTS)
        }
        try {
            Files.move(oldFile.toPath(), newFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } catch (e: Exception) {
            throw ShaderManagerException(ShaderError.IO_FAILED, e.message)
        }
        val oldTxt = optionFile(version, fileName)
        if (oldTxt.exists()) {
            val newTxt = optionFile(version, newName)
            try {
                Files.move(oldTxt.toPath(), newTxt.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } catch (_: Exception) {
                // Settings file rename failure does not break the pack file.
            }
        }
        val config = readIrisConfig(version)
        if (config.shaderPack == fileName) {
            updateIrisProperties(version) { props ->
                props.setProperty("shaderPack", newName)
            }
        }
        newName
    }

    fun importFromUri(context: Context, version: Version, uri: Uri): Result<String> = runIO {
        val displayName = context.getFileName(uri)?.let { sanitizeDisplayName(it) }
            ?: throw ShaderManagerException(ShaderError.INVALID_ZIP)
        if (!displayName.endsWith(".zip", true)) {
            throw ShaderManagerException(ShaderError.INVALID_ZIP)
        }
        val dir = shaderpacksDir(version)
        if (!dir.exists() && !dir.mkdirs()) throw ShaderManagerException(ShaderError.IO_FAILED)

        val cacheDir = File(context.cacheDir, "shader_manager")
        if (!cacheDir.exists() && !cacheDir.mkdirs()) throw ShaderManagerException(ShaderError.IO_FAILED)
        val temp = File(cacheDir, "import_${System.nanoTime()}.tmp")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(temp).use { out ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_IMPORT_BYTES) throw ShaderManagerException(ShaderError.TOO_LARGE)
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                    out.fd.sync()
                }
            } ?: throw ShaderManagerException(ShaderError.INVALID_ZIP)

            ShaderPackParser.validateForImport(temp)

            // Duplicate checks: same name and same content hash against existing ZIPs.
            val target = File(dir, displayName)
            if (target.exists()) throw ShaderManagerException(ShaderError.DUPLICATE_NAME)
            val newHash = sha256(temp)
            dir.listFiles()
                ?.filter { it.isFile && it.extension.equals("zip", true) }
                ?.forEach { existing ->
                    if (existing.name.equals(displayName, true)) {
                        throw ShaderManagerException(ShaderError.DUPLICATE_NAME, existing.name)
                    }
                    val existingHash = runCatching { sha256(existing) }.getOrNull()
                    if (existingHash != null && existingHash == newHash) {
                        throw ShaderManagerException(ShaderError.DUPLICATE_CONTENT, existing.name)
                    }
                }

            try {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Exception) {
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            target.name
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    fun loadOptionValues(version: Version, fileName: String): Map<String, String> {
        val file = optionFile(version, fileName)
        if (!file.isFile) return emptyMap()
        return try {
            val props = Properties()
            FileInputStream(file).use { props.load(it) }
            props.stringPropertyNames().associateWith { props.getProperty(it) }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun effectiveValues(details: ShaderPackDetails, stored: Map<String, String>): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        details.options.forEach { option ->
            val storedValue = stored[option.name]
            result[option.name] = if (storedValue != null && isValidValue(option, storedValue)) {
                storedValue
            } else {
                option.defaultValue
            }
        }
        return result
    }

    fun setOptionValue(
        version: Version,
        fileName: String,
        details: ShaderPackDetails,
        optionName: String,
        value: String
    ): Result<Map<String, String>> = runIO {
        val option = details.options.firstOrNull { it.name == optionName }
            ?: throw ShaderManagerException(ShaderError.PACK_NOT_FOUND, optionName)
        if (!isValidValue(option, value)) throw ShaderManagerException(ShaderError.IO_FAILED, "invalid option value")
        val stored = loadOptionValues(version, fileName).toMutableMap()
        if (value == option.defaultValue) stored.remove(optionName) else stored[optionName] = value
        writeOptionValues(version, fileName, details, stored)
        effectiveValues(details, loadOptionValues(version, fileName))
    }

    fun resetOptionValues(version: Version, fileName: String): Result<Map<String, String>> = runIO {
        val file = optionFile(version, fileName)
        if (file.exists() && !file.delete()) throw ShaderManagerException(ShaderError.IO_FAILED)
        emptyMap()
    }

    fun applyProfile(
        version: Version,
        fileName: String,
        details: ShaderPackDetails,
        profile: ShaderProfile
    ): Result<Map<String, String>> = runIO {
        val stored = LinkedHashMap<String, String>()
        profile.optionValues.forEach { (name, value) ->
            val option = details.options.firstOrNull { it.name == name }
                ?: throw ShaderManagerException(ShaderError.PACK_NOT_FOUND, name)
            if (!isValidValue(option, value)) {
                throw ShaderManagerException(ShaderError.IO_FAILED, "invalid profile value")
            }
            if (value != option.defaultValue) stored[name] = value
        }
        writeOptionValues(version, fileName, details, stored)
        effectiveValues(details, loadOptionValues(version, fileName))
    }

    /**
     * Maps the pack's own profile definitions to launcher profile names. Only
     * profiles that refer exclusively to options we parsed and that do not use
     * program toggles are accepted, so no partial or invented profile is applied.
     */
    fun mapBuiltinProfiles(details: ShaderPackDetails): Map<ShaderBuiltinProfile, ShaderProfile> {
        val result = LinkedHashMap<ShaderBuiltinProfile, ShaderProfile>()
        val optionByName = details.options.associateBy { it.name }
        details.profiles.values.sortedBy { it.name }.forEach { profile ->
            val builtin = classifyProfile(profile.name) ?: return@forEach
            if (builtin in result) return@forEach
            if (profile.usesProgramToggles) return@forEach
            if (profile.optionValues.isEmpty()) return@forEach
            val allKnown = profile.optionValues.all { (name, value) ->
                val option = optionByName[name]
                option != null && isValidValue(option, value)
            }
            if (!allKnown) return@forEach
            result[builtin] = profile
        }
        return result
    }

    fun detectActiveProfile(
        details: ShaderPackDetails,
        mappedProfiles: Map<ShaderBuiltinProfile, ShaderProfile>,
        values: Map<String, String>
    ): ShaderBuiltinProfile? {
        return mappedProfiles.entries.firstOrNull { (_, profile) ->
            profile.optionValues.all { (name, value) -> values[name] == value }
        }?.key
    }

    fun readRendererGlslCacheMb(): Int? {
        return try {
            val file = File(File(PathManager.DIR_FILES_PRIVATE, "seccorenderer"), "config.json")
            if (!file.isFile) return null
            val json = JSONObject(file.readText())
            if (json.has("maxGlslCacheSize")) json.optInt("maxGlslCacheSize") else null
        } catch (_: Exception) {
            null
        }
    }

    fun validatePackNameOnly(newBaseName: String): ShaderError? {
        val trimmed = newBaseName.trim()
        return if (trimmed.isEmpty() || trimmed == "." || trimmed == ".." ||
            trimmed.any { it in "/\\:*?\"<>|\u0000" }
        ) ShaderError.INVALID_NAME else null
    }

    private fun writeOptionValues(
        version: Version,
        fileName: String,
        details: ShaderPackDetails,
        stored: Map<String, String>
    ) {
        val valid = LinkedHashMap<String, String>()
        val optionByName = details.options.associateBy { it.name }
        stored.forEach { (name, value) ->
            val option = optionByName[name] ?: return@forEach
            if (value != option.defaultValue && isValidValue(option, value)) valid[name] = value
        }
        val file = optionFile(version, fileName)
        if (valid.isEmpty()) {
            if (file.exists() && !file.delete()) throw ShaderManagerException(ShaderError.IO_FAILED)
            return
        }
        val parent = file.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw ShaderManagerException(ShaderError.IO_FAILED)
        }
        val temp = File(parent, "${file.name}.tmp")
        // Iris reads and writes this file as ISO-8859-1 Java Properties.
        val props = Properties()
        valid.forEach { (k, v) -> props.setProperty(k, v) }
        try {
            FileOutputStream(temp).use { out ->
                props.store(out, null)
                out.flush()
                out.fd.sync()
            }
            try {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Exception) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (e: Exception) {
            temp.delete()
            throw ShaderManagerException(ShaderError.IO_FAILED, e.message)
        }
    }

    private fun updateIrisProperties(version: Version, mutate: (Properties) -> Unit) {
        val file = irisPropertiesFile(version)
        val props = Properties()
        if (file.isFile) {
            try {
                FileInputStream(file).use { props.load(it) }
            } catch (_: Exception) {
                // Fall back to defaults below; keep the existing file backed up by the write path.
            }
        }
        if (!props.containsKey("allowUnknownShaders")) props.setProperty("allowUnknownShaders", "false")
        if (!props.containsKey("enableDebugOptions")) props.setProperty("enableDebugOptions", "false")
        if (!props.containsKey("disableUpdateMessage")) props.setProperty("disableUpdateMessage", "false")
        if (!props.containsKey("maxShadowRenderDistance")) props.setProperty("maxShadowRenderDistance", "32")
        if (!props.containsKey("colorSpace")) props.setProperty("colorSpace", "SRGB")
        if (!props.containsKey("shaderPack")) props.setProperty("shaderPack", "")
        if (!props.containsKey("enableShaders")) props.setProperty("enableShaders", "false")
        mutate(props)
        val parent = file.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw ShaderManagerException(ShaderError.IO_FAILED)
        }
        val temp = File(parent, "${file.name}.tmp")
        try {
            FileOutputStream(temp).use { out ->
                props.store(out, "Iris config")
                out.flush()
                out.fd.sync()
            }
            try {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: Exception) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (e: Exception) {
            temp.delete()
            throw ShaderManagerException(ShaderError.IO_FAILED, e.message)
        }
    }

    private fun requirePackFile(version: Version, fileName: String): File {
        if (fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) {
            throw ShaderManagerException(ShaderError.PACK_NOT_FOUND, fileName)
        }
        val file = File(shaderpacksDir(version), fileName)
        if (!file.isFile) throw ShaderManagerException(ShaderError.PACK_NOT_FOUND, fileName)
        return file
    }

    private fun sanitizeDisplayName(raw: String): String? {
        val base = raw.substringAfterLast('/').substringAfterLast('\\').trim()
        if (base.isEmpty() || base.contains("..")) return null
        if (base.any { it in "*?\"<>|\u0000" }) return null
        return base
    }

    private fun isValidValue(option: ShaderOption, value: String): Boolean {
        return when (option.kind) {
            ShaderOptionKind.BOOLEAN -> value.equals("true", true) || value.equals("false", true)
            ShaderOptionKind.SLIDER, ShaderOptionKind.CHOICE -> {
                if (option.values.isEmpty()) true else value in option.values
            }
        }
    }

    private fun classifyProfile(name: String): ShaderBuiltinProfile? {
        val n = name.uppercase()
        val tokens = n.split(Regex("[^A-Z0-9]+")).filter { it.isNotEmpty() }
        fun has(vararg words: String) = words.any { w -> tokens.any { it == w || it.startsWith(w) } }
        return when {
            has("POTATO", "LOW", "PERFORMANCE", "FAST", "MIN", "LOWEST") -> ShaderBuiltinProfile.PERFORMANCE
            has("BALANCED", "MEDIUM", "BALANCE", "NORMAL", "DEFAULT") -> ShaderBuiltinProfile.BALANCED
            has("HIGH", "ULTRA", "QUALITY", "MAX", "BEST", "EXTREME") -> ShaderBuiltinProfile.QUALITY
            else -> null
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private inline fun <T> runIO(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: ShaderManagerException) {
        Result.failure(e)
    } catch (e: Exception) {
        Result.failure(ShaderManagerException(ShaderError.IO_FAILED, e.message))
    }
}
