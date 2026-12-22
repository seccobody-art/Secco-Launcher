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

import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Reads shader pack metadata and Iris/OptiFine option definitions from a shader
 * pack ZIP. Nothing in the ZIP is modified. The parser understands the real
 * Iris/OptiFine format: #define options, value lists in // [...] comments,
 * sliders, screen order, profiles and .lang labels.
 */
object ShaderPackParser {
    private const val MAX_TEXT_ENTRY_BYTES = 4 * 1024 * 1024

    private val defineActive = Regex("^\\s*#define\\s+([A-Za-z_]\\w*)(?:\\s+(.*))?$")
    private val defineCommented = Regex("^\\s*//\\s*#define\\s+([A-Za-z_]\\w*)(?:\\s+(.*))?$")
    private val constOption = Regex(
        "^\\s*const\\s+(?:int|float)\\s+([A-Za-z_]\\w*)\\s*=\\s*([^;]+);\\s*//\\s*\\[([^\\]]*)]\\s*(.*)$"
    )
    private val referencedPattern = Regex("#(?:ifdef|ifndef)\\s+([A-Za-z_]\\w*)|defined\\s*\\(\\s*([A-Za-z_]\\w*)\\s*\\)")
    private val versionPattern = Regex("^\\s*#version\\s+(\\d+)(?:\\s+(\\w+))?")
    private val textureSamplePattern = Regex(
        "\\b(texture|texture2D|texture3D|textureLod|textureGrad|texelFetch|shadow2D|textureProj)\\s*\\("
    )
    private val loopPattern = Regex("\\b(for|while)\\s*\\(")
    private val branchPattern = Regex("\\b(if|discard)\\b")
    private val callPattern = Regex("\\b([A-Za-z_]\\w*)\\s*\\(([^()\\n]{1,80})\\)")
    private val expensiveTokens = listOf(
        "pow", "exp", "exp2", "log", "log2", "sqrt", "inversesqrt",
        "sin", "cos", "tan", "atan", "asin", "acos",
        "normalize", "inverse", "determinant"
    )
    private val callKeywords = setOf(
        "if", "for", "while", "switch", "return", "sizeof", "defined", "discard", "main"
    )

    private data class ShadersRoot(val zipPrefix: String)

    private data class SourceScan(
        val analysis: ShaderAnalysis,
        val options: List<ShaderOption>
    )

    private data class BooleanCandidate(
        val defaultValue: Boolean,
        val comment: String?
    )

    private data class NumericCandidate(
        val defaultValue: String,
        val values: List<String>,
        val comment: String?
    )

    fun parseSummary(file: File): ShaderPackSummary {
        val fallbackVersion = versionFromName(file.nameWithoutExtension)
        return try {
            ZipFile(file).use { zip ->
                val root = findShadersRoot(zip) ?: return ShaderPackSummary(
                    fileName = file.name,
                    fileSize = file.length(),
                    version = fallbackVersion,
                    description = readPackDescription(zip) ?: readShadersDescription(zip, null),
                    valid = false,
                    parseError = "shaders directory not found"
                )
                val props = readProperties(zip, root.zipPrefix + "shaders.properties")
                val description = readPackDescription(zip) ?: readShadersDescription(zip, root)
                ShaderPackSummary(
                    fileName = file.name,
                    fileSize = file.length(),
                    version = fallbackVersion,
                    description = description,
                    valid = true,
                    requiredFeatures = splitList(props?.getProperty("iris.features.required")),
                    optionalFeatures = splitList(props?.getProperty("iris.features.optional"))
                )
            }
        } catch (e: Exception) {
            ShaderPackSummary(
                fileName = file.name,
                fileSize = file.length(),
                version = fallbackVersion,
                description = null,
                valid = false,
                parseError = e.message ?: e.javaClass.simpleName
            )
        }
    }

    fun parseDetails(file: File): ShaderPackDetails {
        val summary = parseSummary(file)
        if (!summary.valid) {
            return ShaderPackDetails(summary, emptyList(), emptyMap(), ShaderAnalysis())
        }
        return try {
            ZipFile(file).use { zip ->
                val root = findShadersRoot(zip) ?: return ShaderPackDetails(summary, emptyList(), emptyMap(), ShaderAnalysis())
                val props = readProperties(zip, root.zipPrefix + "shaders.properties")
                val sliders = splitList(props?.getProperty("sliders")).toSet()
                val lang = readLanguageMap(zip, root.zipPrefix)
                val screenOrder = readScreenOrder(props)
                val profiles = readProfiles(props)
                val scan = scanSources(zip, root, sliders, lang, screenOrder)
                ShaderPackDetails(
                    summary = summary,
                    options = scan.options,
                    profiles = profiles,
                    analysis = scan.analysis
                )
            }
        } catch (e: Exception) {
            ShaderPackDetails(summary.copy(valid = false, parseError = e.message), emptyList(), emptyMap(), ShaderAnalysis())
        }
    }

    /**
     * Validates the ZIP before it is imported. Reads every entry to verify the
     * CRC and checks size limits and unsafe paths. Returns the found shaders path
     * prefix, or throws ShaderManagerException with a specific reason.
     */
    fun validateForImport(file: File) {
        val maxCompressed = 256L * 1024 * 1024
        val maxUncompressed = 512L * 1024 * 1024
        val maxEntries = 20000
        if (file.length() > maxCompressed) {
            throw ShaderManagerException(ShaderError.TOO_LARGE)
        }
        val zip = try {
            ZipFile(file)
        } catch (e: Exception) {
            throw ShaderManagerException(ShaderError.INVALID_ZIP)
        }
        zip.use { z ->
            val entries = z.entries()
            var count = 0
            var total = 0L
            var hasShaders = false
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                count++
                if (count > maxEntries) throw ShaderManagerException(ShaderError.TOO_LARGE)
                val name = entry.name
                if (isUnsafeEntry(name)) {
                    throw ShaderManagerException(ShaderError.UNSAFE_ENTRY, name)
                }
                val normalized = name.replace('\\', '/')
                if (normalized == "shaders/" || normalized.endsWith("/shaders/") ||
                    normalized == "shaders" || normalized.endsWith("/shaders") ||
                    normalized.startsWith("shaders/") || normalized.contains("/shaders/")
                ) {
                    hasShaders = true
                }
                if (!entry.isDirectory) {
                    val crc = entry.crc
                    var entryBytes = 0L
                    var crc32 = java.util.zip.CRC32()
                    z.getInputStream(entry).use { input ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            entryBytes += read
                            total += read
                            if (total > maxUncompressed) {
                                throw ShaderManagerException(ShaderError.TOO_LARGE)
                            }
                            crc32.update(buffer, 0, read)
                        }
                    }
                    if (crc >= 0 && crc32.value != crc) {
                        throw ShaderManagerException(ShaderError.INVALID_ZIP, "CRC mismatch: $name")
                    }
                }
            }
            if (!hasShaders) throw ShaderManagerException(ShaderError.NO_SHADERS_DIR)
        }
    }

    private fun isUnsafeEntry(name: String): Boolean {
        val n = name.replace('\\', '/')
        if (n.startsWith("/") || n.contains(":")) return true
        return n.split('/').any { it == ".." }
    }

    private fun findShadersRoot(zip: ZipFile): ShadersRoot? {
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            val name = entry.name.replace('\\', '/')
            if (entry.isDirectory && (name.trimEnd('/') == "shaders" || name.trimEnd('/').endsWith("/shaders"))) {
                return ShadersRoot(name.removeSuffix("shaders").removeSuffix("/") + "/")
            }
            val marker = "shaders/"
            var index = name.indexOf(marker)
            while (index >= 0) {
                if (index == 0 || name[index - 1] == '/') {
                    return ShadersRoot(name.substring(0, index + marker.length))
                }
                index = name.indexOf(marker, index + 1)
            }
        }
        return null
    }

    private fun readPackDescription(zip: ZipFile): String? {
        val entry = zip.getEntry("pack.mcmeta") ?: return null
        val text = readText(zip, entry) ?: return null
        return try {
            val json = JSONObject(text)
            val pack = json.optJSONObject("pack")
            cleanDescription(pack?.optString("description"))
        } catch (_: Exception) {
            null
        }
    }

    private fun readShadersDescription(zip: ZipFile, root: ShadersRoot?): String? {
        if (root == null) return null
        val props = readProperties(zip, root.zipPrefix + "shaders.properties") ?: return null
        return cleanDescription(props.getProperty("description"))
    }

    private fun cleanDescription(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.replace(Regex("(?i)§[0-9a-fk-or]"), "").trim()
        return cleaned.takeIf { it.isNotBlank() }
    }

    private fun readProperties(zip: ZipFile, path: String): Properties? {
        val entry = zip.getEntry(path) ?: return null
        if (entry.size > MAX_TEXT_ENTRY_BYTES) return null
        return try {
            zip.getInputStream(entry).use { input ->
                val props = Properties()
                props.load(input)
                props
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readLanguageMap(zip: ZipFile, prefix: String): Map<String, String> {
        val langEntries = zip.entries().asSequence()
            .filter { !it.isDirectory }
            .map { it.name.replace('\\', '/') }
            .filter { it.startsWith(prefix + "lang/") && it.endsWith(".lang", true) }
            .toList()
        if (langEntries.isEmpty()) return emptyMap()
        val preferred = langEntries.firstOrNull {
            it.substringAfterLast('/').equals("en_us.lang", true)
        } ?: langEntries.first()
        val entry = zip.getEntry(preferred) ?: return emptyMap()
        val text = readText(zip, entry) ?: return emptyMap()
        val result = LinkedHashMap<String, String>()
        text.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("#") || trimmed.startsWith("!") || trimmed.isEmpty()) return@forEach
            val index = trimmed.indexOf('=')
            if (index <= 0) return@forEach
            val key = trimmed.substring(0, index).trim()
            val value = trimmed.substring(index + 1).trim()
            if (key.isNotEmpty()) result[key] = value
        }
        return result
    }

    private fun readScreenOrder(props: Properties?): List<String> {
        if (props == null) return emptyList()
        val order = ArrayList<String>()
        props.stringPropertyNames()
            .filter { it == "screen" || it.startsWith("screen.") }
            .sortedWith(compareBy({ if (it == "screen") 0 else 1 }, { it }))
            .forEach { key ->
                splitList(props.getProperty(key)).forEach { token ->
                    if (token.startsWith("[") || token.startsWith("<") || token == "*") return@forEach
                    val name = token.removePrefix("!").substringBefore(':').substringBefore('=')
                    if (name.isNotEmpty() && name !in order) order.add(name)
                }
            }
        return order
    }

    private fun readProfiles(props: Properties?): Map<String, ShaderProfile> {
        if (props == null) return emptyMap()
        val raw = LinkedHashMap<String, String>()
        props.stringPropertyNames()
            .filter { it.startsWith("profile.") && it != "profile.comment" && !it.endsWith(".comment") }
            .forEach { key ->
                raw[key.removePrefix("profile.")] = props.getProperty(key) ?: ""
            }
        val result = LinkedHashMap<String, ShaderProfile>()
        raw.keys.forEach { name ->
            val resolved = LinkedHashMap<String, String>()
            val state = HashSet<String>()
            var programs = false
            fun apply(profileName: String, stack: Set<String>) {
                if (profileName in stack) return
                val body = raw[profileName] ?: return
                // OptiFine profiles allow spaces around '=' (example: ShadowType =1).
                val normalizedBody = body.replace(Regex("\\s*=\\s*"), "=")
                splitList(normalizedBody).forEach { token ->
                    when {
                        token.startsWith("!program.") || token == "program.*" -> programs = true
                        token.startsWith("profile.") -> {
                            apply(token.removePrefix("profile."), stack + profileName)
                        }
                        token.startsWith("!") -> {
                            val option = token.removePrefix("!")
                            if (option.isNotEmpty() && !option.contains('.') && !option.contains(':')) {
                                resolved[option] = "false"
                            }
                        }
                        token.contains('=') || token.contains(':') -> {
                            val split = token.indexOf('=').takeIf { it > 0 }?.let { it to token.substring(0, it) }
                                ?: run {
                                    val c = token.indexOf(':')
                                    if (c > 0) c to token.substring(0, c) else null
                                }
                            if (split != null) {
                                val value = token.substring(split.first + 1)
                                if (split.second.isNotEmpty() && value.isNotEmpty()) {
                                    resolved[split.second] = value
                                }
                            }
                        }
                        else -> resolved[token] = "true"
                    }
                }
            }
            apply(name, state)
            result[name] = ShaderProfile(name = name, optionValues = resolved, usesProgramToggles = programs)
        }
        return result
    }

    private fun scanSources(
        zip: ZipFile,
        root: ShadersRoot,
        sliders: Set<String>,
        lang: Map<String, String>,
        screenOrder: List<String>
    ): SourceScan {
        val extensions = setOf("fsh", "vsh", "gsh", "glsl", "csh", "inc", "h")
        val referenced = HashSet<String>()
        val booleans = LinkedHashMap<String, BooleanCandidate>()
        val numerics = LinkedHashMap<String, NumericCandidate>()
        val versions = LinkedHashSet<String>()
        var files = 0
        var lines = 0
        var textureSamples = 0
        var loops = 0
        var branches = 0
        val mathCounts = LinkedHashMap<String, Int>()
        val callCounts = LinkedHashMap<String, Int>()

        val sourceEntries = zip.entries().asSequence()
            .filter { !it.isDirectory }
            .filter {
                val normalized = it.name.replace('\\', '/')
                val rel = normalized.removePrefix(root.zipPrefix)
                normalized.startsWith(root.zipPrefix) && normalized != root.zipPrefix &&
                    rel.substringAfterLast('.', "").lowercase() in extensions
            }
            .toList()

        sourceEntries.forEach { entry ->
            val text = readText(zip, entry) ?: return@forEach
            files++
            text.lineSequence().forEach { rawLine ->
                lines++
                val line = rawLine.trim()
                if (line.isEmpty()) return@forEach

                // Referenced booleans (#ifdef / #ifndef / defined()).
                referencedPattern.findAll(rawLine).forEach { match ->
                    (match.groupValues[1].ifEmpty { match.groupValues[2] }).takeIf { it.isNotEmpty() }?.let {
                        referenced.add(it)
                    }
                }

                // GLSL version declarations.
                versionPattern.find(line)?.let { match ->
                    val profile = match.groupValues[2]
                    versions.add(match.groupValues[1] + if (profile.isNotEmpty()) " $profile" else "")
                }

                // Static analysis counts.
                textureSamples += textureSamplePattern.findAll(line).count()
                loops += loopPattern.findAll(line).count()
                branches += branchPattern.findAll(line).count()
                expensiveTokens.forEach { token ->
                    val regex = Regex("\\b${Regex.escape(token)}\\s*\\(")
                    val count = regex.findAll(line).count()
                    if (count > 0) mathCounts[token] = (mathCounts[token] ?: 0) + count
                }
                callPattern.findAll(line).forEach { match ->
                    val fn = match.groupValues[1]
                    if (fn in callKeywords) return@forEach
                    val normalized = fn + "(" + match.groupValues[2].trim().replace(Regex("\\s+"), " ") + ")"
                    callCounts[normalized] = (callCounts[normalized] ?: 0) + 1
                }

                // Option definitions.
                val constMatch = constOption.find(rawLine)
                if (constMatch != null) {
                    val name = constMatch.groupValues[1]
                    val values = splitList(constMatch.groupValues[3])
                    if (values.isNotEmpty() && name !in numerics && name !in booleans) {
                        numerics[name] = NumericCandidate(
                            defaultValue = constMatch.groupValues[2].trim(),
                            values = values,
                            comment = constMatch.groupValues[4].trim().takeIf { it.isNotEmpty() }
                        )
                    }
                    return@forEach
                }

                val active = defineActive.find(rawLine)
                if (active != null) {
                    val name = active.groupValues[1]
                    val rest = active.groupValues[2] ?: ""
                    val commentIndex = rest.indexOf("//")
                    val codePart = (if (commentIndex >= 0) rest.substring(0, commentIndex) else rest).trim()
                    val commentPart = if (commentIndex >= 0) rest.substring(commentIndex + 2).trim() else ""
                    val values = parseValueList(commentPart)
                    if (values.isNotEmpty()) {
                        if (name !in numerics && name !in booleans) {
                            numerics[name] = NumericCandidate(
                                defaultValue = codePart.ifEmpty { values.first() },
                                values = values,
                                comment = descriptionFromComment(commentPart)
                            )
                        }
                    } else if (codePart.isEmpty()) {
                        if (name !in booleans && name !in numerics) {
                            booleans[name] = BooleanCandidate(true, commentPart.takeIf { it.isNotEmpty() })
                        }
                    }
                    return@forEach
                }

                val commented = defineCommented.find(rawLine)
                if (commented != null) {
                    val name = commented.groupValues[1]
                    val rest = commented.groupValues[2] ?: ""
                    val commentIndex = rest.indexOf("//")
                    val codePart = (if (commentIndex >= 0) rest.substring(0, commentIndex) else rest).trim()
                    val commentPart = if (commentIndex >= 0) rest.substring(commentIndex + 2).trim() else ""
                    if (codePart.isEmpty() && name !in booleans && name !in numerics) {
                        booleans[name] = BooleanCandidate(false, commentPart.takeIf { it.isNotEmpty() })
                    }
                }
            }
        }

        val options = ArrayList<ShaderOption>()
        booleans.forEach { (name, candidate) ->
            if (name !in referenced) return@forEach
            val label = lang["option.$name"] ?: name
            val comment = lang["option.$name.comment"] ?: candidate.comment
            options.add(
                ShaderOption(
                    name = name,
                    kind = ShaderOptionKind.BOOLEAN,
                    defaultValue = candidate.defaultValue.toString(),
                    values = listOf("false", "true"),
                    label = label,
                    comment = comment,
                    valueLabels = emptyMap()
                )
            )
        }
        numerics.forEach { (name, candidate) ->
            val label = lang["option.$name"] ?: name
            val comment = lang["option.$name.comment"] ?: candidate.comment
            val valueLabels = LinkedHashMap<String, String>()
            candidate.values.forEach { value ->
                lang["value.$name.$value"]?.let { valueLabels[value] = it }
            }
            options.add(
                ShaderOption(
                    name = name,
                    kind = if (name in sliders) ShaderOptionKind.SLIDER else ShaderOptionKind.CHOICE,
                    defaultValue = candidate.defaultValue,
                    values = candidate.values,
                    label = label,
                    comment = comment,
                    valueLabels = valueLabels,
                    prefix = lang["prefix.$name"] ?: "",
                    suffix = lang["suffix.$name"] ?: ""
                )
            )
        }

        val orderIndex = screenOrder.withIndex().associate { (i, n) -> n to i }
        options.sortWith(
            compareBy<ShaderOption>(
                { orderIndex[it.name] ?: Int.MAX_VALUE },
                { it.name.lowercase() }
            )
        )

        val repeated = callCounts.entries
            .filter { it.value >= 3 }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(6)
            .map { it.key to it.value }

        val analysis = ShaderAnalysis(
            sourceFiles = files,
            sourceLines = lines,
            textureSamples = textureSamples,
            loops = loops,
            branches = branches,
            expensiveMath = mathCounts.entries.sortedByDescending { it.value }
                .associateTo(LinkedHashMap()) { it.key to it.value },
            repeatedExpressions = repeated,
            glslVersions = versions.toList()
        )
        return SourceScan(analysis, options)
    }

    private fun parseValueList(comment: String): List<String> {
        val open = comment.indexOf('[')
        if (open < 0) return emptyList()
        val close = comment.indexOf(']', open + 1)
        if (close < 0) return emptyList()
        return splitList(comment.substring(open + 1, close))
    }

    private fun descriptionFromComment(comment: String): String? {
        val open = comment.indexOf('[')
        if (open < 0) return comment.trim().takeIf { it.isNotEmpty() }
        val close = comment.indexOf(']', open + 1)
        if (close < 0) return comment.trim().takeIf { it.isNotEmpty() }
        return comment.substring(close + 1).trim().takeIf { it.isNotEmpty() }
    }

    private fun splitList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    }

    private fun versionFromName(name: String): String? {
        val match = Regex("(?i)(?:^|[._\\-])v?(\\d+\\.\\d+(?:\\.\\d+)?)").find(name) ?: return null
        return match.groupValues[1]
    }

    private fun readText(zip: ZipFile, entry: ZipEntry): String? {
        if (entry.size > MAX_TEXT_ENTRY_BYTES) return null
        return try {
            zip.getInputStream(entry).use { input: InputStream ->
                input.readBytes().toString(Charsets.UTF_8)
            }
        } catch (_: Exception) {
            null
        }
    }
}
