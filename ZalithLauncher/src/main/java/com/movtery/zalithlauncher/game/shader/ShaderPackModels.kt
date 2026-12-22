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

enum class ShaderCompatibilityLevel {
    COMPATIBLE,
    PARTIALLY_COMPATIBLE,
    INCOMPATIBLE,
    UNKNOWN
}

enum class ShaderCheckStatus {
    PASS,
    WARN,
    FAIL,
    UNKNOWN
}

enum class ShaderCheckType {
    PACK_ZIP,
    SHADERS_DIR,
    MINECRAFT_VERSION,
    MOD_LOADER,
    IRIS_MOD,
    REQUIRED_FEATURES,
    GLSL_VERSION,
    OPENGL_REQUIREMENT,
    RUNTIME_TEST
}

data class ShaderCheckItem(
    val type: ShaderCheckType,
    val status: ShaderCheckStatus,
    val arg: String = ""
)

data class ShaderCompatibilityResult(
    val level: ShaderCompatibilityLevel,
    val checks: List<ShaderCheckItem>
)

enum class ShaderOptionKind {
    BOOLEAN,
    SLIDER,
    CHOICE
}

/**
 * One option that the shader pack itself defines in its GLSL sources.
 * Values are the exact strings the pack declares after #define / const.
 */
data class ShaderOption(
    val name: String,
    val kind: ShaderOptionKind,
    val defaultValue: String,
    val values: List<String>,
    val label: String,
    val comment: String?,
    val valueLabels: Map<String, String>,
    val prefix: String = "",
    val suffix: String = ""
) {
    fun valueLabel(value: String): String = valueLabels[value] ?: value
}

/**
 * A profile defined by the shader pack in shaders.properties (profile.NAME = ...).
 * Option values are stored as strings, matching Iris option changed-config format.
 * Program toggles (!program.*) are kept separate so a profile that uses them is not
 * applied partially.
 */
data class ShaderProfile(
    val name: String,
    val optionValues: Map<String, String>,
    val usesProgramToggles: Boolean
)

enum class ShaderBuiltinProfile(val key: String) {
    PERFORMANCE("performance"),
    BALANCED("balanced"),
    QUALITY("quality")
}

data class ShaderAnalysis(
    val sourceFiles: Int = 0,
    val sourceLines: Int = 0,
    val textureSamples: Int = 0,
    val loops: Int = 0,
    val branches: Int = 0,
    val expensiveMath: Map<String, Int> = emptyMap(),
    val repeatedExpressions: List<Pair<String, Int>> = emptyList(),
    val glslVersions: List<String> = emptyList()
)

data class ShaderPackSummary(
    val fileName: String,
    val fileSize: Long,
    val version: String?,
    val description: String?,
    val valid: Boolean,
    val requiredFeatures: List<String> = emptyList(),
    val optionalFeatures: List<String> = emptyList(),
    val parseError: String? = null
)

data class ShaderPackDetails(
    val summary: ShaderPackSummary,
    val options: List<ShaderOption>,
    val profiles: Map<String, ShaderProfile>,
    val analysis: ShaderAnalysis
)

data class IrisModInfo(
    val version: String,
    val fileName: String
)

data class IrisConfigState(
    val shaderPack: String?,
    val enableShaders: Boolean
)

enum class ShaderError {
    INVALID_ZIP,
    NO_SHADERS_DIR,
    UNSAFE_ENTRY,
    TOO_LARGE,
    DUPLICATE_NAME,
    DUPLICATE_CONTENT,
    IO_FAILED,
    IRIS_NOT_INSTALLED,
    UNSUPPORTED_LOADER,
    PACK_NOT_FOUND,
    INVALID_NAME,
    NAME_EXISTS
}

class ShaderManagerException(
    val error: ShaderError,
    val detail: String? = null
) : Exception("${error.name}${detail?.let { ": $it" } ?: ""}")
