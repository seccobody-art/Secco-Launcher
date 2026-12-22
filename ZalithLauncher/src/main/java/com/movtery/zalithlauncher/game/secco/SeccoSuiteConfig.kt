/*
 * Secco Launcher
 * Derived from Zalith Launcher 2 (Copyright (C) 2025-2026 MovTery and contributors)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.game.secco

import java.io.File

/**
 * Reads and writes the Secco Optimization Suite mod config in the game directory.
 * Only the particle module switch is changed; all other lines and comments stay as they are.
 */
object SeccoSuiteConfig {
    private const val PARTICLE_KEY = "module.particle.enabled"

    fun configFile(gameDir: File): File =
        File(File(File(gameDir, "config"), "secco-suite"), "config.properties")

    /**
     * The mod enables the particle module by default, so a missing file or key means enabled.
     */
    fun isParticleEnabled(gameDir: File): Boolean {
        val file = configFile(gameDir)
        if (!file.isFile) return true
        return runCatching {
            var value = true
            file.readLines().forEach { line ->
                val trimmed = line.trim()
                if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                    val key = trimmed.substringBefore('=', "").trim()
                    if (key == PARTICLE_KEY) {
                        val raw = trimmed.substringAfter('=', "").trim()
                        value = raw.equals("true", ignoreCase = true) || raw == "1"
                    }
                }
            }
            value
        }.getOrDefault(true)
    }

    fun setParticleEnabled(gameDir: File, enabled: Boolean): Boolean = runCatching {
        val file = configFile(gameDir)
        file.parentFile?.mkdirs()
        val lines = if (file.isFile) {
            file.readLines().toMutableList()
        } else {
            mutableListOf("# Secco Optimization Suite configuration")
        }
        val newLine = "$PARTICLE_KEY=$enabled"
        var replaced = false
        for (i in lines.indices) {
            val trimmed = lines[i].trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith("#") &&
                trimmed.substringBefore('=', "").trim() == PARTICLE_KEY
            ) {
                lines[i] = newLine
                replaced = true
            }
        }
        if (!replaced) lines.add(newLine)
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(lines.joinToString("\n", postfix = "\n"))
        if (!temp.renameTo(file)) {
            temp.delete()
            return@runCatching false
        }
        true
    }.getOrDefault(false)
}
