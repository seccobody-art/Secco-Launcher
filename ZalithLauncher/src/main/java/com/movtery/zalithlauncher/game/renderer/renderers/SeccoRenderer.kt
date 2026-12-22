/*
 * Secco Launcher
 * Derived from Zalith Launcher 2 (Copyright (C) 2025-2026 MovTery and contributors)
 *
 * Secco Renderer wraps the MobileGlues (LGPL-2.1) native GL implementation as its base.
 * The native core and its license remain MobileGlues; Secco-specific native optimizations
 * are developed in a separate fork and tracked as a follow-up task.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.game.renderer.renderers

import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.renderer.ConfigurableRenderer
import com.movtery.zalithlauncher.game.renderer.config.ConfigEntryState
import com.movtery.zalithlauncher.game.renderer.config.ConfigScalar
import com.movtery.zalithlauncher.game.renderer.config.ConfigTarget
import com.movtery.zalithlauncher.game.renderer.config.ResolvedRendererConfig
import com.movtery.zalithlauncher.game.renderer.config.rendererConfigSpec
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.logging.Logger
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private const val TAG = "SeccoRenderer"

private const val SECCO_PRESET_ID = "seccoPreset"
private const val SECCO_PRESET_CUSTOM = 0

object SeccoRenderer : ConfigurableRenderer {
    private val seccoOptIds = listOf(
        "seccoOptVao", "seccoOptFbo", "seccoOptBuffer", "seccoOptUniform",
        "seccoOptTexSub", "seccoOptClear", "seccoOptDraw", "seccoOptMdi",
        "seccoOptState", "seccoOptPersistent", "seccoOptArena",
        "seccoOptTexRedundant", "seccoOptBufOrphan", "seccoOptUploadBudget"
    )

    private fun enabledOpts(vararg enabled: String): Map<String, ConfigScalar> {
        val on = enabled.toSet()
        return seccoOptIds.associateWith { ConfigScalar.BooleanValue(it in on) }
    }

    private fun preset(
        enabled: Array<out String>,
        fsr1: Int,
        glslCacheMb: Int,
        fpsLimit: Boolean = false,
        fpsTarget: Int = 60
    ): Map<String, ConfigScalar> = enabledOpts(*enabled) + mapOf(
        "seccoOptFpsLimit" to ConfigScalar.BooleanValue(fpsLimit),
        "seccoFpsTarget" to ConfigScalar.IntValue(fpsTarget),
        "fsr1Setting" to ConfigScalar.IntValue(fsr1),
        "maxGlslCacheSize" to ConfigScalar.IntValue(glslCacheMb)
    )

    /** Preset -> values for existing, supported Secco renderer settings only. */
    private val presets: Map<String, Map<String, ConfigScalar>> = mapOf(
        // Low power profile: 30 FPS cap, FSR1 off, all Secco optimizations off.
        "1" to preset(emptyArray<String>(), fsr1 = 0, glslCacheMb = 8, fpsLimit = true, fpsTarget = 30),
        "2" to preset(
            arrayOf("seccoOptVao", "seccoOptFbo", "seccoOptBuffer", "seccoOptTexSub", "seccoOptClear", "seccoOptDraw"),
            fsr1 = 0, glslCacheMb = 16
        ),
        "3" to preset(
            arrayOf(
                "seccoOptVao", "seccoOptFbo", "seccoOptBuffer", "seccoOptUniform", "seccoOptTexSub",
                "seccoOptClear", "seccoOptDraw", "seccoOptState", "seccoOptTexRedundant",
                "seccoOptBufOrphan", "seccoOptUploadBudget"
            ),
            fsr1 = 2, glslCacheMb = 32
        ),
        "4" to preset(
            seccoOptIds.toTypedArray(), fsr1 = 3, glslCacheMb = 48
        ),
        "5" to preset(
            seccoOptIds.toTypedArray(), fsr1 = 1, glslCacheMb = 64
        )
    )

    private var applyingPreset = false

    override val configSpec = rendererConfigSpec {
        fixedEnv(
            "LIBGL_ES" to "3",
            "LIBGL_EGL" to "libseccoglues.so"
        )
        choice(
            id = SECCO_PRESET_ID,
            title = R.string.renderer_config_secco_preset_title,
            description = R.string.renderer_config_secco_preset_desc,
            default = SECCO_PRESET_CUSTOM,
            target = ConfigTarget.JsonField(SECCO_PRESET_ID),
            options = {
                option(SECCO_PRESET_CUSTOM, R.string.renderer_config_secco_preset_custom)
                option(1, R.string.renderer_config_secco_preset_potato)
                option(2, R.string.renderer_config_secco_preset_low)
                option(3, R.string.renderer_config_secco_preset_balanced)
                option(4, R.string.renderer_config_secco_preset_high)
                option(5, R.string.renderer_config_secco_preset_ultra)
            }
        )
        switch(
            id = "seccoOptFpsLimit",
            title = R.string.renderer_config_secco_opt_fpslimit_title,
            description = R.string.renderer_config_secco_opt_fpslimit_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptFpsLimit")
        )
        choice(
            id = "seccoFpsTarget",
            title = R.string.renderer_config_secco_fps_target_title,
            description = R.string.renderer_config_secco_fps_target_desc,
            default = 60,
            target = ConfigTarget.JsonField("seccoFpsTarget")
        ) {
            option(30, "30 FPS")
            option(45, "45 FPS")
            option(60, "60 FPS")
        }
        switch(
            id = "seccoVsync",
            title = R.string.renderer_config_secco_vsync_title,
            description = R.string.renderer_config_secco_vsync_desc,
            default = false,
            target = ConfigTarget.Environment("POJAV_VSYNC_IN_ZINK")
        )
        switch(
            id = "sfpewLayer",
            title = R.string.renderer_config_mg_sfpew_title,
            description = R.string.renderer_config_mg_sfpew_desc,
            default = true,
            target = ConfigTarget.SfpewLayer
        )
        switch(
            id = "MG_COUNT_LAUNCH",
            title = R.string.renderer_config_mg_count_launch_title,
            description = R.string.renderer_config_mg_count_launch_desc,
            default = true,
            target = ConfigTarget.Environment("MG_COUNT_LAUNCH")
        )
        choice(
            id = "enableANGLE",
            title = R.string.renderer_config_mg_angle_title,
            description = R.string.renderer_config_mg_angle_desc,
            default = 0
        ) {
            option(0, R.string.renderer_config_mg_angle_disable_when_possible)
            option(1, R.string.renderer_config_mg_angle_enable_when_possible)
            option(2, R.string.renderer_config_mg_angle_force_disable)
            option(3, R.string.renderer_config_mg_angle_force_enable)
        }
        choice(
            id = "enableNoError",
            title = R.string.renderer_config_mg_noerror_title,
            description = R.string.renderer_config_mg_noerror_desc,
            default = 0
        ) {
            option(0, R.string.renderer_config_mg_noerror_auto)
            option(1, R.string.renderer_config_mg_noerror_off)
            option(2, R.string.renderer_config_mg_noerror_shader)
            option(3, R.string.renderer_config_mg_noerror_framebuffer)
        }
        orderedChoice(
            id = "multidrawOrder",
            title = R.string.renderer_config_mg_multidraw_order_title,
            description = R.string.renderer_config_mg_multidraw_order_desc,
            default = listOf(
                "native", "multiindirect", "multibasevertex", "multiarrays",
                "indirect", "basevertex", "unroll", "compute"
            )
        ) {
            option(
                "native",
                R.string.renderer_config_mg_multidraw_native,
                R.string.renderer_config_mg_multidraw_native_desc
            )
            option("multiindirect", "MultiIndirect")
            option("multibasevertex", "MultiBaseVertex")
            option("multiarrays", "MultiArrays")
            option("indirect", "Indirect")
            option("basevertex", "BaseVertex")
            option("unroll", R.string.renderer_config_mg_multidraw_unroll)
            option("compute", R.string.renderer_config_mg_multidraw_compute)
        }
        orderedChoice(
            id = "multidrawOrderArrays",
            title = "glMultiDrawArrays",
            description = R.string.renderer_config_mg_multidraw_exception_desc,
            default = listOf("multiarrays", "multiindirect", "unroll"),
            defaultEnabled = false,
            inheritFrom = "multidrawOrder",
            nativeValue = "multiarrays"
        ) {
            option("multiarrays", "MultiArrays")
            option("multiindirect", "MultiIndirect")
            option("unroll", R.string.renderer_config_mg_multidraw_unroll)
        }
        orderedChoice(
            id = "multidrawOrderElements",
            title = "glMultiDrawElements",
            description = R.string.renderer_config_mg_multidraw_exception_desc,
            default = listOf("multiarrays", "multiindirect", "multibasevertex", "indirect", "unroll"),
            defaultEnabled = false,
            inheritFrom = "multidrawOrder",
            nativeValue = "multiarrays"
        ) {
            option("multiarrays", "MultiArrays")
            option("multiindirect", "MultiIndirect")
            option("multibasevertex", "MultiBaseVertex")
            option("indirect", "Indirect")
            option("unroll", R.string.renderer_config_mg_multidraw_unroll)
        }
        orderedChoice(
            id = "multidrawOrderElementsBaseVertex",
            title = "glMultiDrawElementsBaseVertex",
            description = R.string.renderer_config_mg_multidraw_exception_desc,
            default = listOf(
                "multibasevertex", "multiindirect", "indirect", "basevertex", "unroll", "compute"
            ),
            defaultEnabled = false,
            inheritFrom = "multidrawOrder",
            nativeValue = "multibasevertex"
        ) {
            option("multibasevertex", "MultiBaseVertex")
            option("multiindirect", "MultiIndirect")
            option("indirect", "Indirect")
            option("basevertex", "BaseVertex")
            option("unroll", R.string.renderer_config_mg_multidraw_unroll)
            option("compute", R.string.renderer_config_mg_multidraw_compute)
        }
        orderedChoice(
            id = "multidrawOrderArraysIndirect",
            title = "glMultiDrawArraysIndirect",
            description = R.string.renderer_config_mg_multidraw_exception_desc,
            default = listOf("multiindirect", "indirect"),
            defaultEnabled = false,
            inheritFrom = "multidrawOrder",
            nativeValue = "multiindirect"
        ) {
            option("multiindirect", "MultiIndirect")
            option("indirect", "Indirect")
        }
        orderedChoice(
            id = "multidrawOrderElementsIndirect",
            title = "glMultiDrawElementsIndirect",
            description = R.string.renderer_config_mg_multidraw_exception_desc,
            default = listOf("multiindirect", "indirect"),
            defaultEnabled = false,
            inheritFrom = "multidrawOrder",
            nativeValue = "multiindirect"
        ) {
            option("multiindirect", "MultiIndirect")
            option("indirect", "Indirect")
        }
        switch(
            id = "angleDepthClearFixMode",
            title = R.string.renderer_config_mg_depthfix_title,
            description = R.string.renderer_config_mg_depthfix_desc,
            default = false,
            target = ConfigTarget.JsonField("angleDepthClearFixMode")
        )
        choice(
            id = "customGLVersion",
            title = R.string.renderer_config_mg_glversion_title,
            description = R.string.renderer_config_mg_glversion_desc,
            default = 0
        ) {
            option(0, R.string.renderer_config_mg_glversion_automatic)
            option(46, "OpenGL 4.6")
            option(45, "OpenGL 4.5")
            option(44, "OpenGL 4.4")
            option(43, "OpenGL 4.3")
            option(42, "OpenGL 4.2")
            option(41, "OpenGL 4.1")
            option(40, "OpenGL 4.0")
            option(33, "OpenGL 3.3")
            option(32, "OpenGL 3.2")
        }
        number(
            id = "maxGlslCacheSize",
            title = R.string.renderer_config_mg_glslcache_title,
            description = R.string.renderer_config_mg_glslcache_desc,
            defaultValue = ConfigScalar.IntValue(32),
            emptyValue = ConfigScalar.IntValue(-1),
            target = ConfigTarget.JsonField("maxGlslCacheSize")
        )
        switch(
            id = "enableExtTimerQuery",
            title = R.string.renderer_config_mg_ext_timer_title,
            description = R.string.renderer_config_mg_ext_timer_desc,
            default = true,
            target = ConfigTarget.JsonField("enableExtTimerQuery")
        )
        switch(
            id = "enableExtComputeShader",
            title = R.string.renderer_config_mg_ext_compute_title,
            description = R.string.renderer_config_mg_ext_compute_desc,
            default = false,
            target = ConfigTarget.JsonField("enableExtComputeShader")
        )
        switch(
            id = "enableExtDirectStateAccess",
            title = R.string.renderer_config_mg_ext_dsa_title,
            description = R.string.renderer_config_mg_ext_dsa_desc,
            default = false,
            target = ConfigTarget.JsonField("enableExtDirectStateAccess")
        )
        choice(
            id = "fsr1Setting",
            title = R.string.renderer_config_mg_fsr1_title,
            description = R.string.renderer_config_mg_fsr1_desc,
            default = 0
        ) {
            option(0, R.string.generic_disable)
            option(1, R.string.renderer_config_mg_fsr1_ultra_quality)
            option(2, R.string.renderer_config_mg_fsr1_quality)
            option(3, R.string.renderer_config_mg_fsr1_balanced)
            option(4, R.string.renderer_config_mg_fsr1_performance)
        }
        switch(
            id = "seccoOptVao",
            title = R.string.renderer_config_secco_opt_vao_title,
            description = R.string.renderer_config_secco_opt_vao_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptVao")
        )
        switch(
            id = "seccoOptFbo",
            title = R.string.renderer_config_secco_opt_fbo_title,
            description = R.string.renderer_config_secco_opt_fbo_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptFbo")
        )
        switch(
            id = "seccoOptBuffer",
            title = R.string.renderer_config_secco_opt_buffer_title,
            description = R.string.renderer_config_secco_opt_buffer_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptBuffer")
        )
        switch(
            id = "seccoOptUniform",
            title = R.string.renderer_config_secco_opt_uniform_title,
            description = R.string.renderer_config_secco_opt_uniform_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptUniform")
        )
        switch(
            id = "seccoOptTexSub",
            title = R.string.renderer_config_secco_opt_texsub_title,
            description = R.string.renderer_config_secco_opt_texsub_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptTexSub")
        )
        switch(
            id = "seccoOptClear",
            title = R.string.renderer_config_secco_opt_clear_title,
            description = R.string.renderer_config_secco_opt_clear_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptClear")
        )
        switch(
            id = "seccoOptDraw",
            title = R.string.renderer_config_secco_opt_draw_title,
            description = R.string.renderer_config_secco_opt_draw_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptDraw")
        )
        switch(
            id = "seccoOptMemLog",
            title = R.string.renderer_config_secco_opt_memlog_title,
            description = R.string.renderer_config_secco_opt_memlog_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptMemLog")
        )
        switch(
            id = "seccoOptProf",
            title = R.string.renderer_config_secco_opt_prof_title,
            description = R.string.renderer_config_secco_opt_prof_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptProf")
        )
        switch(
            id = "seccoOptGpuTimer",
            title = R.string.renderer_config_secco_opt_gputimer_title,
            description = R.string.renderer_config_secco_opt_gputimer_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptGpuTimer")
        )
        switch(
            id = "seccoOptMdi",
            title = R.string.renderer_config_secco_opt_mdi_title,
            description = R.string.renderer_config_secco_opt_mdi_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptMdi")
        )
        switch(
            id = "seccoOptState",
            title = R.string.renderer_config_secco_opt_state_title,
            description = R.string.renderer_config_secco_opt_state_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptState")
        )
        switch(
            id = "seccoOptPersistent",
            title = R.string.renderer_config_secco_opt_persistent_title,
            description = R.string.renderer_config_secco_opt_persistent_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptPersistent")
        )
        switch(
            id = "seccoOptArena",
            title = R.string.renderer_config_secco_opt_arena_title,
            description = R.string.renderer_config_secco_opt_arena_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptArena")
        )
        switch(
            id = "seccoOptTexRedundant",
            title = R.string.renderer_config_secco_opt_texredundant_title,
            description = R.string.renderer_config_secco_opt_texredundant_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptTexRedundant")
        )
        switch(
            id = "seccoOptBufOrphan",
            title = R.string.renderer_config_secco_opt_buforphan_title,
            description = R.string.renderer_config_secco_opt_buforphan_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptBufOrphan")
        )
        switch(
            id = "seccoOptUploadBudget",
            title = R.string.renderer_config_secco_opt_uploadbudget_title,
            description = R.string.renderer_config_secco_opt_uploadbudget_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptUploadBudget")
        )
        switch(
            id = "seccoOptMemPool",
            title = R.string.renderer_config_secco_opt_mempool_title,
            description = R.string.renderer_config_secco_opt_mempool_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptMemPool")
        )
        switch(
            id = "seccoOptZeroAlloc",
            title = R.string.renderer_config_secco_opt_zeroalloc_title,
            description = R.string.renderer_config_secco_opt_zeroalloc_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptZeroAlloc")
        )
        switch(
            id = "seccoOptMemClean",
            title = R.string.renderer_config_secco_opt_memclean_title,
            description = R.string.renderer_config_secco_opt_memclean_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptMemClean")
        )
        switch(
            id = "seccoOptMemBudget",
            title = R.string.renderer_config_secco_opt_membudget_title,
            description = R.string.renderer_config_secco_opt_membudget_desc,
            default = false,
            target = ConfigTarget.JsonField("seccoOptMemBudget")
        )
        number(
            id = "seccoMemBudgetMb",
            title = R.string.renderer_config_secco_mem_budget_mb_title,
            description = R.string.renderer_config_secco_mem_budget_mb_desc,
            defaultValue = ConfigScalar.IntValue(256),
            emptyValue = ConfigScalar.IntValue(-1),
            min = 32.0,
            max = 8192.0,
            target = ConfigTarget.JsonField("seccoMemBudgetMb")
        )
    }

    override fun onConfigValueChanged(state: ConfigEntryState, value: ConfigScalar, states: List<ConfigEntryState>) {
        if (state.entry.id == SECCO_PRESET_ID) {
            if (applyingPreset) return
            val preset = presets[value.asString()] ?: return
            val byId = states.associateBy { it.entry.id }
            applyingPreset = true
            try {
                preset.forEach { (id, scalar) -> byId[id]?.saveValue(scalar) }
            } finally {
                applyingPreset = false
            }
            return
        }
        if (applyingPreset) return
        // A manual change after a preset keeps the manual value and marks the
        // preset as Custom, so the dialog shows the real state.
        val presetState = states.firstOrNull { it.entry.id == SECCO_PRESET_ID } ?: return
        if (presetState.value.asString() != SECCO_PRESET_CUSTOM.toString()) {
            applyingPreset = true
            try {
                presetState.saveValue(ConfigScalar.IntValue(SECCO_PRESET_CUSTOM))
            } finally {
                applyingPreset = false
            }
        }
    }

    override val legacyConfigKeys: List<String> = listOf("builtin:seccorenderer")

    override fun getRendererId(): String = "opengles3_mobileglues"

    override fun getUniqueIdentifier(): String = "b7e2c4a1-9f3d-4a2b-8c6e-1d5f7a9b3c0e"

    override fun supportsSfpewByDefault(): Boolean = true

    override fun getRendererName(): String = "Secco Renderer"

    override fun getRendererSummary(): String = "OpenGL 4.0 (Secco)"

    override fun getConfiguredEnv(config: ResolvedRendererConfig): Map<String, String> {
        val seccoDir = File(PathManager.DIR_FILES_PRIVATE, "seccorenderer")
        writeSeccoConfig(seccoDir, config.jsonFields)
        return config.environment + ("MG_DIR_PATH" to seccoDir.absolutePath)
    }

    override fun getDlopenLibrary(): Lazy<List<String>> = lazy { emptyList() }

    override fun getRendererLibrary(): String = "libseccoglues.so"

    override fun getRendererEGL(): String = "libseccoglues.so"

    private fun writeSeccoConfig(seccoDir: File, fields: Map<String, ConfigScalar>) {
        val managedKeysFile = File(seccoDir, "launcher-keys")
        val previousKeys = if (managedKeysFile.isFile) {
            runCatching { managedKeysFile.readLines().filterTo(mutableSetOf()) { it.isNotBlank() } }
                .getOrElse {
                    Logger.warning(TAG, "Failed to read the launcher-managed Secco Renderer keys.", it)
                    emptySet()
                }
        } else emptySet()
        val currentKeys = fields.keys
        if (currentKeys.isEmpty() && previousKeys.isEmpty()) return

        val configFile = File(seccoDir, "config.json")
        val oldConfig = if (configFile.isFile) {
            runCatching { configFile.readText() }.getOrNull()
        } else null
        val json = runCatching { oldConfig?.let(::JSONObject) ?: JSONObject() }.getOrElse { JSONObject() }

        runCatching {
            previousKeys.filter { it !in currentKeys }.forEach(json::remove)
            fields.forEach { (key, value) ->
                when (value) {
                    is ConfigScalar.StringValue -> json.put(key, value.value)
                    is ConfigScalar.BooleanValue -> json.put(key, value.value)
                    is ConfigScalar.IntValue -> json.put(key, value.value)
                    is ConfigScalar.DoubleValue -> json.put(key, value.value)
                }
            }
        }.onFailure {
            Logger.warning(TAG, "Failed to merge the Secco Renderer configuration.", it)
            return
        }

        val newConfig = json.toString()
        if (newConfig != oldConfig && !writeFileAtomically(configFile, newConfig)) return
        if (currentKeys != previousKeys) {
            if (currentKeys.isEmpty()) {
                if (managedKeysFile.exists() && !managedKeysFile.delete()) {
                    Logger.warning(TAG, "Failed to clear the launcher-managed Secco Renderer keys.")
                }
            } else {
                writeFileAtomically(managedKeysFile, currentKeys.sorted().joinToString("\n"))
            }
        }
    }

    private fun writeFileAtomically(file: File, content: String): Boolean {
        val tmpFile = File(file.absoluteFile.parentFile, "${file.name}.tmp")
        return runCatching {
            val parent = requireNotNull(file.absoluteFile.parentFile)
            if (!parent.isDirectory) parent.mkdirs()
            FileOutputStream(tmpFile).use { stream ->
                stream.write(content.toByteArray())
                stream.fd.sync()
            }
            runCatching {
                Files.move(
                    tmpFile.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            }.getOrElse {
                Files.move(tmpFile.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            true
        }.onFailure {
            tmpFile.delete()
            Logger.warning(TAG, "Failed to write ${file.name}.", it)
        }.getOrDefault(false)
    }
}
