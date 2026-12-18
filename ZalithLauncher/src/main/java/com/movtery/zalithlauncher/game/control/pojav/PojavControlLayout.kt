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

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.math.pow

/**
 * Control layout of Zalith Launcher 1, Mojo Launcher and PojavLauncher.
 *
 * These launchers share the same layout format:
 * "mControlDataList" (normal buttons), "mDrawerDataList" (drawer buttons)
 * and "mJoystickDataList" (joysticks).
 * Positions are formulas ("dynamicX", "dynamicY") evaluated on the real screen.
 */

class PojavLayoutException(message: String) : Exception(message)

data class PojavControlData(
    val name: String,
    val keycodes: List<Int>,
    val dynamicX: String,
    val dynamicY: String,
    /** Button width in dp before the layout scale is applied */
    val widthDp: Float,
    /** Button height in dp before the layout scale is applied */
    val heightDp: Float,
    val isToggle: Boolean,
    val passThruEnabled: Boolean,
    val isSwipeable: Boolean,
    val displayInGame: Boolean,
    val displayInMenu: Boolean,
    val opacity: Float,
    val bgColor: Int,
    val strokeColor: Int,
    /** Border width in dp */
    val strokeWidth: Float,
    /** Corner radius in percent (0..100) */
    val cornerRadius: Float
)

enum class PojavDrawerOrientation {
    DOWN, LEFT, UP, RIGHT, FREE
}

data class PojavDrawerData(
    val properties: PojavControlData,
    val buttonProperties: List<PojavControlData>,
    val orientation: PojavDrawerOrientation
)

data class PojavJoystickData(
    val control: PojavControlData,
    /** Joystick can stay forward and sends the sneak key */
    val forwardLock: Boolean,
    /** Joystick center stays fixed instead of moving to the touch point */
    val absolute: Boolean
)

data class PojavControlLayout(
    val version: Int,
    /** Layout scale the sizes were made for; 100 means 100% */
    val scaledAt: Float,
    val controls: List<PojavControlData>,
    val drawers: List<PojavDrawerData>,
    val joysticks: List<PojavJoystickData>
)

val EmptyPojavControlLayout = PojavControlLayout(
    version = 8,
    scaledAt = 100f,
    controls = emptyList(),
    drawers = emptyList(),
    joysticks = emptyList()
)

private val pojavJson = Json {
    ignoreUnknownKeys = true
}

/** Reference screen sizes of the old (v1) layout format */
private const val LEGACY_WIDTH_PX = 1920f
private const val LEGACY_HEIGHT_PX = 1080f
private const val LEGACY_DENSITY = 2.75f

private const val DEFAULT_BG_COLOR = 0x4D000000
private const val DEFAULT_STROKE_COLOR = -1

/** PojavLauncher keycodes and special buttons */
const val POJAV_SPECIAL_KEYBOARD = -1
const val POJAV_SPECIAL_TOGGLE_CONTROLS = -2
const val POJAV_SPECIAL_MOUSE_PRI = -3
const val POJAV_SPECIAL_MOUSE_SEC = -4
const val POJAV_SPECIAL_VIRTUAL_MOUSE = -5
const val POJAV_SPECIAL_MOUSE_MID = -6
const val POJAV_SPECIAL_SCROLL_UP = -7
const val POJAV_SPECIAL_SCROLL_DOWN = -8
const val POJAV_SPECIAL_MENU = -9

/** Button scale preference, 100 = 100% */
const val POJAV_PREFERRED_SCALE = 100f

/** Pojav margin distance between buttons, in dp */
const val POJAV_MARGIN_DP = 2f

/**
 * Parses a Zalith Launcher 1 / Mojo Launcher / PojavLauncher control layout.
 * @throws PojavLayoutException if the text is not a legacy control layout
 */
fun parsePojavControlLayout(jsonString: String): PojavControlLayout {
    val root = try {
        pojavJson.parseToJsonElement(jsonString) as? JsonObject
    } catch (e: Exception) {
        throw PojavLayoutException("Not a valid JSON file: ${e.message}")
    } ?: throw PojavLayoutException("Not a JSON object")

    if (root.containsKey("editorVersion") || root.containsKey("layers")) {
        throw PojavLayoutException("This is a Zalith Launcher 2 layout")
    }
    if (!root.containsKey("mControlDataList") &&
        !root.containsKey("mJoystickDataList") &&
        !root.containsKey("mDrawerDataList")
    ) {
        throw PojavLayoutException("This is not a Zalith Launcher 1 / Mojo / Pojav layout")
    }

    val version = root.intOrNull("version") ?: 1
    val scaledAt = root.doubleOrNull("scaledAt")?.toFloat()?.takeIf { it > 0f } ?: 100f

    val controls = root.objects("mControlDataList").mapNotNull { parseControlData(it) }
    val drawers = root.objects("mDrawerDataList").mapNotNull { parseDrawerData(it) }
    val joysticks = root.objects("mJoystickDataList").mapNotNull { parseJoystickData(it) }

    return PojavControlLayout(
        version = version,
        scaledAt = scaledAt,
        controls = controls,
        drawers = drawers,
        joysticks = joysticks
    )
}

/** True if the text is a Zalith Launcher 1 / Mojo Launcher / PojavLauncher control layout */
fun isPojavControlLayout(jsonString: String): Boolean =
    runCatching { parsePojavControlLayout(jsonString) }.isSuccess

private fun parseControlData(item: JsonObject): PojavControlData? {
    val name = item.str("name") ?: "button"

    // Very old layouts (v1) use keycode, transparency, isRound, pixel sizes and fixed x/y positions
    val isOldFile = item.containsKey("keycode") ||
            item.containsKey("transparency") ||
            item.containsKey("isRound")

    val keycodes: List<Int> = item.ints("keycodes")?.filter { it != 0 }?.takeIf { it.isNotEmpty() } ?: run {
        val list = mutableListOf<Int>()
        if (item.boolOrNull("holdShift") == true) list += 340 //GLFW_KEY_LEFT_SHIFT
        if (item.boolOrNull("holdCtrl") == true) list += 341 //GLFW_KEY_LEFT_CONTROL
        if (item.boolOrNull("holdAlt") == true) list += 342 //GLFW_KEY_LEFT_ALT
        item.intOrNull("keycode")?.takeIf { it != 0 }?.let { list += it }
        list
    }

    val rawWidth = item.doubleOrNull("width") ?: 50.0
    val rawHeight = item.doubleOrNull("height") ?: 50.0
    val widthDp = if (isOldFile) {
        (rawWidth / LEGACY_DENSITY).toFloat()
    } else {
        rawWidth.toFloat()
    }
    val heightDp = if (isOldFile) {
        (rawHeight / LEGACY_DENSITY).toFloat()
    } else {
        rawHeight.toFloat()
    }

    val x = item.doubleOrNull("x")
    val y = item.doubleOrNull("y")
    val dynamicX = item.str("dynamicX") ?: if (x != null) {
        "($x / ${LEGACY_WIDTH_PX.toDouble()}) * \${screen_width}"
    } else {
        "0.5 * \${screen_width}"
    }
    val dynamicY = item.str("dynamicY") ?: if (y != null) {
        "($y / ${LEGACY_HEIGHT_PX.toDouble()}) * \${screen_height}"
    } else {
        "0.5 * \${screen_height}"
    }

    val opacity = item.doubleOrNull("opacity")?.toFloat()
        ?: item.doubleOrNull("transparency")?.let { ((100.0 - it) / 100.0).toFloat() }
        ?: 1f

    return PojavControlData(
        name = name,
        keycodes = keycodes,
        dynamicX = dynamicX,
        dynamicY = dynamicY,
        widthDp = widthDp.coerceAtLeast(1f),
        heightDp = heightDp.coerceAtLeast(1f),
        isToggle = item.boolOrNull("isToggle") ?: false,
        passThruEnabled = item.boolOrNull("passThruEnabled") ?: false,
        isSwipeable = item.boolOrNull("isSwipeable") ?: false,
        displayInGame = item.boolOrNull("displayInGame") ?: true,
        displayInMenu = item.boolOrNull("displayInMenu") ?: true,
        opacity = opacity.coerceIn(0f, 1f),
        bgColor = item.intOrNull("bgColor") ?: DEFAULT_BG_COLOR,
        strokeColor = item.intOrNull("strokeColor") ?: DEFAULT_STROKE_COLOR,
        strokeWidth = item.doubleOrNull("strokeWidth")?.toFloat() ?: 0f,
        cornerRadius = item.doubleOrNull("cornerRadius")?.toFloat()
            ?: if (item.boolOrNull("isRound") == true) 35f else 0f
    )
}

private fun parseDrawerData(item: JsonObject): PojavDrawerData? {
    val properties = (item["properties"] as? JsonObject) ?: return null
    val drawerData = parseControlData(properties) ?: return null
    val subButtons = item.objects("buttonProperties").mapNotNull { parseControlData(it) }
    val orientation = when (item.str("orientation")?.uppercase()) {
        "LEFT" -> PojavDrawerOrientation.LEFT
        "UP" -> PojavDrawerOrientation.UP
        "RIGHT" -> PojavDrawerOrientation.RIGHT
        "FREE" -> PojavDrawerOrientation.FREE
        else -> PojavDrawerOrientation.DOWN
    }
    return PojavDrawerData(
        properties = drawerData,
        buttonProperties = subButtons,
        orientation = orientation
    )
}

private fun parseJoystickData(item: JsonObject): PojavJoystickData? {
    val control = parseControlData(item) ?: return null
    return PojavJoystickData(
        control = control,
        forwardLock = item.boolOrNull("forwardLock") ?: false,
        absolute = item.boolOrNull("absolute") ?: false
    )
}

//JSON helpers

private fun JsonObject.objects(name: String): List<JsonObject> =
    (this[name] as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()

private fun JsonObject.str(name: String): String? {
    val value = (this[name] as? JsonPrimitive)?.contentOrNull
    return value?.takeIf { it.isNotBlank() }
}

private fun JsonObject.doubleOrNull(name: String): Double? =
    (this[name] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()

private fun JsonObject.intOrNull(name: String): Int? {
    val content = (this[name] as? JsonPrimitive)?.contentOrNull ?: return null
    return content.toIntOrNull() ?: content.toDoubleOrNull()?.toInt()
}

private fun JsonObject.boolOrNull(name: String): Boolean? =
    (this[name] as? JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull()

private fun JsonObject.ints(name: String): List<Int>? =
    (this[name] as? JsonArray)?.mapNotNull {
        (it as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toInt()
    }

//Dynamic position formulas (same rules as PojavLauncher)

/** Values used by the position formulas. All lengths are in pixels */
class PojavFormulaContext(
    val screenWidthPx: Float,
    val screenHeightPx: Float,
    val density: Float,
    val preferredScale: Float = POJAV_PREFERRED_SCALE
)

private val POJAV_VARIABLE_PATTERN = Regex("\\$\\{([A-Za-z_][A-Za-z0-9_]*)\\}")

/**
 * Evaluates a PojavLauncher position formula (dynamicX / dynamicY).
 * Returns NaN when the formula cannot be evaluated.
 */
fun evaluatePojavFormula(
    formula: String,
    buttonWidthPx: Float,
    buttonHeightPx: Float,
    context: PojavFormulaContext
): Double {
    if (formula.isBlank()) return Double.NaN
    val variables = mapOf(
        "top" to 0.0,
        "left" to 0.0,
        "right" to (context.screenWidthPx - buttonWidthPx).toDouble(),
        "bottom" to (context.screenHeightPx - buttonHeightPx).toDouble(),
        "width" to buttonWidthPx.toDouble(),
        "height" to buttonHeightPx.toDouble(),
        "screen_width" to context.screenWidthPx.toDouble(),
        "screen_height" to context.screenHeightPx.toDouble(),
        "margin" to (POJAV_MARGIN_DP * context.density).toInt().toDouble(),
        "preferred_scale" to context.preferredScale.toDouble()
    )
    val replaced = POJAV_VARIABLE_PATTERN.replace(formula) { match ->
        val value = variables[match.groupValues[1]]
        if (value == null) "NaN" else formatPojavNumber(value)
    }
    return runCatching { PojavFormulaParser(replaced, context.density).parse() }.getOrDefault(Double.NaN)
}

private fun formatPojavNumber(value: Double): String {
    if (value.isNaN() || value.isInfinite()) return "NaN"
    return if (value == value.toLong().toDouble()) {
        value.toLong().toString()
    } else {
        value.toString()
    }
}

/**
 * Small arithmetic parser for PojavLauncher formulas.
 * Supports + - * / ^, parentheses, unary minus and the px() / dp() functions.
 */
private class PojavFormulaParser(
    private val source: String,
    private val density: Float
) {
    private var index = 0

    fun parse(): Double {
        val result = expression()
        skipSpaces()
        if (index != source.length || result.isNaN()) error("Unexpected character")
        return result
    }

    private fun expression(): Double {
        var value = term()
        while (true) {
            skipSpaces()
            val op = peek()
            if (op != '+' && op != '-') break
            index++
            val right = term()
            value = if (op == '+') value + right else value - right
        }
        return value
    }

    private fun term(): Double {
        var value = power()
        while (true) {
            skipSpaces()
            val op = peek()
            if (op != '*' && op != '/') break
            index++
            val right = power()
            if (op == '/' && right == 0.0) return Double.NaN
            value = if (op == '*') value * right else value / right
        }
        return value
    }

    private fun power(): Double {
        val base = factor()
        skipSpaces()
        if (peek() == '^') {
            index++
            return base.pow(power())
        }
        return base
    }

    private fun factor(): Double {
        skipSpaces()
        if (peek() == '+') {
            index++
            return factor()
        }
        if (peek() == '-') {
            index++
            return -factor()
        }
        if (peek() == '(') {
            index++
            val value = expression()
            skipSpaces()
            if (peek() != ')') return Double.NaN
            index++
            return value
        }
        if (peek()?.isDigit() == true || peek() == '.') {
            return number()
        }
        if (peek()?.isLetter() == true) {
            val name = identifier()
            skipSpaces()
            if (peek() == '(') {
                index++
                val argument = expression()
                skipSpaces()
                if (peek() != ')') return Double.NaN
                index++
                //px() converts dp to px and dp() converts px to dp
                return when (name) {
                    "px" -> argument * density
                    "dp" -> argument / density
                    else -> Double.NaN
                }
            }
            return Double.NaN
        }
        return Double.NaN
    }

    private fun number(): Double {
        val start = index
        while (index < source.length && (source[index].isDigit() || source[index] == '.')) index++
        return source.substring(start, index).toDoubleOrNull() ?: Double.NaN
    }

    private fun identifier(): String {
        val start = index
        while (index < source.length && (source[index].isLetterOrDigit() || source[index] == '_')) index++
        return source.substring(start, index)
    }

    private fun skipSpaces() {
        while (index < source.length && source[index].isWhitespace()) index++
    }

    private fun peek(): Char? = source.getOrNull(index)
}
