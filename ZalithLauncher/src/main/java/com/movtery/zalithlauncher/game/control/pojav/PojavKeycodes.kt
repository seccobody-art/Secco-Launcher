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

package com.movtery.zalithlauncher.game.control.pojav

/**
 * GLFW keycode (PojavLauncher keycodes) to Zalith Launcher 2 key event name.
 * Same names as ControlEventKeycode.
 */
private val POJAV_KEYCODE_TO_EVENT: Map<Int, String> = buildMap {
    put(32, "GLFW_KEY_SPACE")
    put(39, "GLFW_KEY_APOSTROPHE")
    put(44, "GLFW_KEY_COMMA")
    put(45, "GLFW_KEY_MINUS")
    put(46, "GLFW_KEY_PERIOD")
    put(47, "GLFW_KEY_SLASH")
    for (i in 0..9) put(48 + i, "GLFW_KEY_$i")
    put(59, "GLFW_KEY_SEMICOLON")
    put(61, "GLFW_KEY_EQUAL")
    for (i in 0..25) put(65 + i, "GLFW_KEY_${'A' + i}")
    put(91, "GLFW_KEY_LEFT_BRACKET")
    put(92, "GLFW_KEY_BACKSLASH")
    put(93, "GLFW_KEY_RIGHT_BRACKET")
    put(96, "GLFW_KEY_GRAVE_ACCENT")
    put(256, "GLFW_KEY_ESCAPE")
    put(257, "GLFW_KEY_ENTER")
    put(258, "GLFW_KEY_TAB")
    put(259, "GLFW_KEY_BACKSPACE")
    put(260, "GLFW_KEY_INSERT")
    put(261, "GLFW_KEY_DELETE")
    put(262, "GLFW_KEY_RIGHT")
    put(263, "GLFW_KEY_LEFT")
    put(264, "GLFW_KEY_DOWN")
    put(265, "GLFW_KEY_UP")
    put(266, "GLFW_KEY_PAGE_UP")
    put(267, "GLFW_KEY_PAGE_DOWN")
    put(268, "GLFW_KEY_HOME")
    put(269, "GLFW_KEY_END")
    put(280, "GLFW_KEY_CAPS_LOCK")
    put(281, "GLFW_KEY_SCROLL_LOCK")
    put(282, "GLFW_KEY_NUM_LOCK")
    put(283, "GLFW_KEY_PRINT_SCREEN")
    put(284, "GLFW_KEY_PAUSE")
    for (i in 1..25) put(289 + i, "GLFW_KEY_F$i")
    for (i in 0..9) put(320 + i, "GLFW_KEY_KP_$i")
    put(330, "GLFW_KEY_KP_DECIMAL")
    put(331, "GLFW_KEY_KP_DIVIDE")
    put(332, "GLFW_KEY_KP_MULTIPLY")
    put(333, "GLFW_KEY_KP_SUBTRACT")
    put(334, "GLFW_KEY_KP_ADD")
    put(335, "GLFW_KEY_KP_ENTER")
    put(336, "GLFW_KEY_KP_EQUAL")
    put(340, "GLFW_KEY_LEFT_SHIFT")
    put(341, "GLFW_KEY_LEFT_CONTROL")
    put(342, "GLFW_KEY_LEFT_ALT")
    put(343, "GLFW_KEY_LEFT_SUPER")
    put(344, "GLFW_KEY_RIGHT_SHIFT")
    put(345, "GLFW_KEY_RIGHT_CONTROL")
    put(346, "GLFW_KEY_RIGHT_ALT")
    put(347, "GLFW_KEY_RIGHT_SUPER")
    put(348, "GLFW_KEY_MENU")
}

/** Returns the Zalith Launcher 2 key event name for a GLFW keycode, or null if unknown */
fun pojavEventNameForKeycode(keycode: Int): String? = POJAV_KEYCODE_TO_EVENT[keycode]
