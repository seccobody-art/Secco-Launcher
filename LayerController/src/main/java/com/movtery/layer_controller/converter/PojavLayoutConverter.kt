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

package com.movtery.layer_controller.converter

import androidx.compose.ui.graphics.Color
import com.movtery.layer_controller.EDITOR_VERSION
import com.movtery.layer_controller.data.ButtonPosition
import com.movtery.layer_controller.data.ButtonShape
import com.movtery.layer_controller.data.ButtonSize
import com.movtery.layer_controller.data.ButtonStyle
import com.movtery.layer_controller.data.ButtonStyle.StyleConfig
import com.movtery.layer_controller.data.JoystickData
import com.movtery.layer_controller.data.JoystickTriggerMode
import com.movtery.layer_controller.data.NormalData
import com.movtery.layer_controller.data.VisibilityType
import com.movtery.layer_controller.data.lang.LocalizedString
import com.movtery.layer_controller.data.lang.TranslatableString
import com.movtery.layer_controller.event.ClickEvent
import com.movtery.layer_controller.layout.ControlLayer
import com.movtery.layer_controller.layout.ControlLayout
import com.movtery.layer_controller.utils.getAButtonUUID
import com.movtery.layer_controller.utils.layoutJson
import com.movtery.layer_controller.utils.randomUUID
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.math.roundToInt

/**
 * Converts control layouts made for Zalith Launcher 1, Mojo Launcher or PojavLauncher
 * (the shared "mControlDataList" format) into a Zalith Launcher 2 control layout.
 *
 * Button names, key bindings, sizes, styles and relative positions are kept.
 * Positions in the old format are formulas based on dp values, so they are evaluated
 * on a reference landscape screen and stored as percentages.
 */

/** Reference screen in dp, used to evaluate the old position formulas */
private const val REF_SCREEN_WIDTH_DP = 851f
private const val REF_SCREEN_HEIGHT_DP = 393f

/** Old layouts (before the "version" key) stored x/y and sizes in pixels of the device */
private const val REF_LEGACY_WIDTH_PX = 1920f
private const val REF_LEGACY_HEIGHT_PX = 1080f
private const val REF_LEGACY_DENSITY = 2.75f

/** Pojav margin distance between buttons, in dp */
private const val LEGACY_MARGIN_DP = 12f

/** Pojav button scale preference, 100 = 100% */
private const val LEGACY_PREFERRED_SCALE = 100.0

private const val DEFAULT_BG_COLOR = 0x4D000000
private const val DEFAULT_STROKE_COLOR = -1

private const val EVENT_SWITCH_IME = "launcher.event.switch_ime"
private const val EVENT_SWITCH_MENU = "launcher.event.switch_menu"
private const val EVENT_SCROLL_UP = "launcher.event.scroll_up"
private const val EVENT_SCROLL_DOWN = "launcher.event.scroll_down"
private const val EVENT_MOUSE_LEFT = "GLFW_MOUSE_BUTTON_LEFT"
private const val EVENT_MOUSE_RIGHT = "GLFW_MOUSE_BUTTON_RIGHT"
private const val EVENT_MOUSE_MIDDLE = "GLFW_MOUSE_BUTTON_MIDDLE"

private const val MIN_BUTTON_SIZE_DP = 5f
private const val MIN_JOYSTICK_SIZE_DP = 20f
private const val MIN_JOYSTICK_PERCENTAGE = 2000
private const val MIN_PERCENTAGE = 100

/**
 * True if the JSON text is a Zalith Launcher 1 / Mojo Launcher / PojavLauncher control layout.
 */
fun isLegacyPojavLayout(jsonString: String): Boolean {
    val root = runCatching {
        layoutJson.parseToJsonElement(jsonString) as? JsonObject
    }.getOrNull() ?: return false
    if (root.containsKey("layers") || root.containsKey("editorVersion")) return false
    return root.containsKey("mControlDataList") ||
            root.containsKey("mJoystickDataList") ||
            root.containsKey("mDrawerDataList")
}

/**
 * Converts a Zalith Launcher 1 / Mojo Launcher / PojavLauncher control layout
 * into a Zalith Launcher 2 control layout.
 * @throws IllegalArgumentException if the file is not a legacy control layout
 */
fun convertPojavLayout(jsonString: String): ControlLayout {
    if (!isLegacyPojavLayout(jsonString)) {
        throw IllegalArgumentException("The file is not a legacy PojavLauncher control layout")
    }
    val root = layoutJson.parseToJsonElement(jsonString) as JsonObject

    val state = ConversionState()

    val joysticks = root.objects("mJoystickDataList").mapNotNull { state.convertJoystick(it) }
    val normalButtons = root.objects("mControlDataList").mapNotNull { state.convertButton(it) }.toMutableList()

    val drawerLayers = mutableListOf<ControlLayer>()
    root.objects("mDrawerDataList").forEach { item ->
        val result = state.convertDrawer(item) ?: return@forEach
        normalButtons += result.button
        result.layer?.let { drawerLayers += it }
    }

    val layers = buildList<ControlLayer> {
        add(
            ControlLayer(
                name = "Legacy",
                uuid = randomUUID(),
                hide = false,
                visibilityType = VisibilityType.ALWAYS,
                normalButtons = normalButtons,
                joystickButtons = joysticks
            )
        )
        addAll(drawerLayers)
    }

    val info = ControlLayout.Info(
        name = TranslatableString(
            default = "Legacy layout (Zalith 1 / Mojo)",
            matchQueue = listOf(LocalizedString("tr-TR", "Eski layout (Zalith 1 / Mojo)"))
        ),
        author = TranslatableString("", emptyList()),
        description = TranslatableString(
            default = "Converted from a Zalith Launcher 1 / Mojo Launcher (PojavLauncher) control layout. Button names, key bindings and sizes are kept.",
            matchQueue = listOf(
                LocalizedString(
                    "tr-TR",
                    "Zalith Launcher 1 / Mojo Launcher (PojavLauncher) kontrol layoutundan dönüştürüldü. Buton adları, tuş atamaları ve boyutlar korundu."
                )
            )
        ),
        versionCode = 1,
        versionName = "1.0"
    )

    return ControlLayout(
        info = info,
        layers = layers,
        styles = state.styles,
        joystickStyles = emptyList(),
        editorVersion = EDITOR_VERSION
    )
}

private data class DrawerResult(
    val button: NormalData,
    val layer: ControlLayer?
)

/**
 * Keeps the style list while converting buttons and gives every widget its new UUID.
 */
private class ConversionState {
    val styles = mutableListOf<ButtonStyle>()
    private val styleIds = mutableMapOf<StyleKey, String>()

    private data class StyleKey(
        val alpha: Float,
        val backgroundColor: Int,
        val borderColor: Int,
        val borderWidth: Int,
        val borderRadius: Float
    )

    fun styleIdFor(data: LegacyButtonData): String {
        val alpha = data.opacity.coerceIn(0f, 1f)
        val borderWidth = data.strokeWidth.roundToInt().coerceIn(0, 50)
        val borderRadius = data.cornerRadiusDp()
        val key = StyleKey(alpha, data.bgColor, data.strokeColor, borderWidth, borderRadius)
        return styleIds.getOrPut(key) {
            val id = randomUUID()
            val background = Color(data.bgColor)
            val border = Color(data.strokeColor)
            val config = StyleConfig(
                alpha = alpha,
                pressedAlpha = alpha,
                backgroundColor = background,
                pressedBackgroundColor = background,
                contentColor = Color.White,
                pressedContentColor = Color.White,
                fontSize = null,
                pressedFontSize = null,
                borderWidth = borderWidth,
                pressedBorderWidth = borderWidth,
                borderColor = border,
                pressedBorderColor = border,
                borderRadius = ButtonShape(borderRadius),
                pressedBorderRadius = ButtonShape(borderRadius)
            )
            styles += ButtonStyle(
                name = "Legacy ${styles.size + 1}",
                uuid = id,
                animateSwap = false,
                commonStyle = true,
                lightStyle = config,
                darkStyle = config
            )
            id
        }
    }

    fun convertButton(item: JsonObject): NormalData? {
        val data = parseButtonData(item) ?: return null
        return data.toNormalData(
            styleId = styleIdFor(data),
            extraEvents = emptyList()
        )
    }

    fun convertJoystick(item: JsonObject): JoystickData? {
        val data = parseButtonData(item) ?: return null
        val size = maxOf(data.widthDp, data.heightDp).coerceAtLeast(MIN_JOYSTICK_SIZE_DP)
        return JoystickData(
            uuid = getAButtonUUID(),
            position = data.position(),
            sizeType = ButtonSize.Type.Dp,
            sizeDp = size,
            sizePercentage = percentage(size, REF_SCREEN_HEIGHT_DP).coerceIn(MIN_JOYSTICK_PERCENTAGE, 10000),
            visibilityType = data.visibility(),
            joystickStyleId = null,
            canLock = item.boolOrNull("forwardLock") == true,
            triggerMode = if (item.boolOrNull("absolute") == true) JoystickTriggerMode.TOUCH else JoystickTriggerMode.DRAG
        )
    }

    fun convertDrawer(item: JsonObject): DrawerResult? {
        val properties = item["properties"] as? JsonObject ?: return null
        val drawer = parseButtonData(properties) ?: return null

        val subButtonsRaw = item.objects("buttonProperties")
        val subLayerUuid = randomUUID()

        //The drawer button toggles its own layer, like the drawer in the old launcher
        val switchEvents = if (subButtonsRaw.isNotEmpty()) {
            listOf(ClickEvent(ClickEvent.Type.SwitchLayer, subLayerUuid))
        } else emptyList()

        val drawerButton = drawer.toNormalData(
            styleId = styleIdFor(drawer),
            extraEvents = switchEvents
        )

        if (subButtonsRaw.isEmpty()) return DrawerResult(drawerButton, null)

        val drawerPosition = drawer.position()
        val subButtons = subButtonsRaw.mapNotNull { subItem ->
            val sub = parseButtonData(subItem) ?: return@mapNotNull null
            val exprX = subItem.str("dynamicX")
            val exprY = subItem.str("dynamicY")
            //Old sub buttons mostly use positions relative to the drawer button.
            //Formulas with screen anchors are treated as absolute positions.
            val absolute = listOf(exprX, exprY).any { expr ->
                expr != null && SCREEN_ANCHORS.any { anchor -> expr.contains("${'$'}{${'$'}anchor}") }
            }
            if (absolute || (exprX == null && exprY == null)) {
                sub.toNormalData(styleId = styleIdFor(sub), extraEvents = emptyList())
            } else {
                val offsetX = exprX?.let { evaluateLength(it, sub.widthDp, sub.heightDp) }?.takeIf { !it.isNaN() } ?: 0.0
                val offsetY = exprY?.let { evaluateLength(it, sub.widthDp, sub.heightDp) }?.takeIf { !it.isNaN() } ?: 0.0
                val baseX = drawerPosition.x / 10000.0 * REF_SCREEN_WIDTH_DP
                val baseY = drawerPosition.y / 10000.0 * REF_SCREEN_HEIGHT_DP
                val x = ((baseX + offsetX) / REF_SCREEN_WIDTH_DP * 10000.0).roundToInt().coerceIn(0, 10000)
                val y = ((baseY + offsetY) / REF_SCREEN_HEIGHT_DP * 10000.0).roundToInt().coerceIn(0, 10000)
                sub.toNormalData(
                    styleId = styleIdFor(sub),
                    extraEvents = emptyList(),
                    overridePosition = ButtonPosition(x, y)
                )
            }
        }

        val layer = ControlLayer(
            name = drawer.name,
            uuid = subLayerUuid,
            hide = true,
            visibilityType = drawer.visibility(),
            normalButtons = subButtons
        )
        return DrawerResult(drawerButton, layer)
    }
}

private val SCREEN_ANCHORS = listOf("screen_width", "screen_height", "right", "bottom")

/** Data read from one legacy control entry */
private class LegacyButtonData(
    val name: String,
    val keycodes: List<Int>,
    val exprX: String?,
    val exprY: String?,
    val legacyX: Double?,
    val legacyY: Double?,
    val widthDp: Float,
    val heightDp: Float,
    val isToggle: Boolean,
    val passThruEnabled: Boolean,
    val isSwipeable: Boolean,
    val displayInGame: Boolean,
    val displayInMenu: Boolean,
    val opacity: Float,
    val bgColor: Int,
    val strokeColor: Int,
    val strokeWidth: Float,
    val cornerRadius: Float
) {
    fun position(): ButtonPosition {
        val ratioX = ratio(exprX, legacyX, REF_SCREEN_WIDTH_DP, REF_LEGACY_WIDTH_PX)
        val ratioY = ratio(exprY, legacyY, REF_SCREEN_HEIGHT_DP, REF_LEGACY_HEIGHT_PX)
        return ButtonPosition(
            (ratioX * 10000.0).roundToInt().coerceIn(0, 10000),
            (ratioY * 10000.0).roundToInt().coerceIn(0, 10000)
        )
    }

    private fun ratio(expr: String?, legacy: Double?, referenceDp: Float, legacyPx: Float): Double {
        if (!expr.isNullOrBlank()) {
            val value = evaluateLength(expr, widthDp, heightDp)
            if (!value.isNaN()) return value / referenceDp
        }
        if (legacy != null) {
            return legacy / legacyPx
        }
        return 0.5
    }

    fun visibility(): VisibilityType = when {
        displayInGame && displayInMenu -> VisibilityType.ALWAYS
        displayInGame -> VisibilityType.IN_GAME
        displayInMenu -> VisibilityType.IN_MENU
        else -> VisibilityType.ALWAYS
    }

    fun cornerRadiusDp(): Float {
        val value = (cornerRadius.coerceIn(0f, 100f) / 100f) * minOf(widthDp, heightDp)
        return value.coerceIn(0f, 100f)
    }

    fun toNormalData(
        styleId: String,
        extraEvents: List<ClickEvent>,
        overridePosition: ButtonPosition? = null
    ): NormalData {
        val width = widthDp.coerceAtLeast(MIN_BUTTON_SIZE_DP)
        val height = heightDp.coerceAtLeast(MIN_BUTTON_SIZE_DP)
        return NormalData(
            text = TranslatableString(default = name, matchQueue = emptyList()),
            uuid = getAButtonUUID(),
            position = overridePosition ?: position(),
            buttonSize = ButtonSize(
                type = ButtonSize.Type.Dp,
                widthDp = width,
                heightDp = height,
                widthPercentage = percentage(width, REF_SCREEN_HEIGHT_DP).coerceIn(MIN_PERCENTAGE, 10000),
                heightPercentage = percentage(height, REF_SCREEN_HEIGHT_DP).coerceIn(MIN_PERCENTAGE, 10000),
                widthReference = ButtonSize.Reference.ScreenHeight,
                heightReference = ButtonSize.Reference.ScreenHeight
            ),
            buttonStyle = styleId,
            visibilityType = visibility(),
            _clickEvents = keycodes.flatMap { keyEventsOf(it) } + extraEvents,
            isSwipple = isSwipeable,
            isPenetrable = passThruEnabled,
            isToggleable = isToggle
        )
    }
}

/** Reads one entry of the old layout */
private fun parseButtonData(item: JsonObject): LegacyButtonData? {
    val name = item.str("name") ?: "button"

    //Old (v1) files use keycode, transparency, isRound and pixel sizes
    val isOldFile = item.containsKey("keycode") || item.containsKey("transparency") || item.containsKey("isRound")

    val keycodes: List<Int> = item.ints("keycodes")?.takeIf { it.isNotEmpty() } ?: run {
        val list = mutableListOf<Int>()
        if (item.boolOrNull("holdShift") == true) list += 340 //GLFW_KEY_LEFT_SHIFT
        if (item.boolOrNull("holdCtrl") == true) list += 341 //GLFW_KEY_LEFT_CONTROL
        if (item.boolOrNull("holdAlt") == true) list += 342 //GLFW_KEY_LEFT_ALT
        item.intOrNull("keycode")?.let { list += it }
        list
    }

    val rawWidth = item.doubleOrNull("width") ?: 50.0
    val rawHeight = item.doubleOrNull("height") ?: 50.0
    val widthDp = (if (isOldFile) rawWidth / REF_LEGACY_DENSITY else rawWidth).toFloat()
    val heightDp = (if (isOldFile) rawHeight / REF_LEGACY_DENSITY else rawHeight).toFloat()

    val opacity = item.doubleOrNull("opacity")?.toFloat()
        ?: item.doubleOrNull("transparency")?.let { ((100.0 - it) / 100.0).toFloat() }
        ?: 1f

    return LegacyButtonData(
        name = name,
        keycodes = keycodes,
        exprX = item.str("dynamicX"),
        exprY = item.str("dynamicY"),
        legacyX = item.doubleOrNull("x"),
        legacyY = item.doubleOrNull("y"),
        widthDp = widthDp,
        heightDp = heightDp,
        isToggle = item.boolOrNull("isToggle") ?: false,
        passThruEnabled = item.boolOrNull("passThruEnabled") ?: false,
        isSwipeable = item.boolOrNull("isSwipeable") ?: false,
        displayInGame = item.boolOrNull("displayInGame") ?: true,
        displayInMenu = item.boolOrNull("displayInMenu") ?: true,
        opacity = opacity,
        bgColor = item.intOrNull("bgColor") ?: DEFAULT_BG_COLOR,
        strokeColor = item.intOrNull("strokeColor") ?: DEFAULT_STROKE_COLOR,
        strokeWidth = item.doubleOrNull("strokeWidth")?.toFloat() ?: 0f,
        cornerRadius = item.doubleOrNull("cornerRadius")?.toFloat()
            ?: if (item.boolOrNull("isRound") == true) 35f else 0f
    )
}

/** Maps PojavLauncher keycodes and special buttons to Zalith Launcher 2 click events */
private fun keyEventsOf(keycode: Int): List<ClickEvent> {
    if (keycode == 0) return emptyList()
    val launcherEvent = when (keycode) {
        -1 -> EVENT_SWITCH_IME
        -2 -> EVENT_SWITCH_MENU
        -3 -> EVENT_MOUSE_LEFT
        -4 -> EVENT_MOUSE_RIGHT
        -5 -> null //virtual mouse toggle has no Zalith Launcher 2 event
        -6 -> EVENT_MOUSE_MIDDLE
        -7 -> EVENT_SCROLL_UP
        -8 -> EVENT_SCROLL_DOWN
        -9 -> null //app menu has no Zalith Launcher 2 event
        else -> null
    }
    if (launcherEvent != null) {
        return listOf(ClickEvent(ClickEvent.Type.LauncherEvent, launcherEvent))
    }
    if (keycode < 0) return emptyList()
    val eventName = KEYCODE_TO_EVENT[keycode] ?: return emptyList()
    return listOf(ClickEvent(ClickEvent.Type.Key, eventName))
}

private fun percentage(sizeDp: Float, referenceDp: Float): Int =
    (sizeDp * 10000f / referenceDp).roundToInt()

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

//Old position formula evaluation

private val VARIABLE_PATTERN = Regex("\\$\\{([A-Za-z_][A-Za-z0-9_]*)\}")

/**
 * Evaluates an old position formula in dp on the reference screen.
 * Returns NaN when the formula cannot be evaluated.
 */
private fun evaluateLength(expression: String, buttonWidthDp: Float, buttonHeightDp: Float): Double {
    val variables = mapOf(
        "screen_width" to REF_SCREEN_WIDTH_DP.toDouble(),
        "screen_height" to REF_SCREEN_HEIGHT_DP.toDouble(),
        "width" to buttonWidthDp.toDouble(),
        "height" to buttonHeightDp.toDouble(),
        "margin" to LEGACY_MARGIN_DP.toDouble(),
        "top" to 0.0,
        "left" to 0.0,
        "right" to (REF_SCREEN_WIDTH_DP - buttonWidthDp).toDouble(),
        "bottom" to (REF_SCREEN_HEIGHT_DP - buttonHeightDp).toDouble(),
        "preferred_scale" to LEGACY_PREFERRED_SCALE
    )
    val replaced = VARIABLE_PATTERN.replace(expression) { match ->
        val value = variables[match.groupValues[1]] ?: return Double.NaN
        value.toString()
    }
    return runCatching { FormulaParser(replaced).parse() }.getOrDefault(Double.NaN)
}

/**
 * Small arithmetic parser for the old position formulas.
 * Supports + - * /, parentheses, unary minus and the px() / dp() helper functions.
 */
private class FormulaParser(private val source: String) {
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
        var value = factor()
        while (true) {
            skipSpaces()
            val op = peek()
            if (op != '*' && op != '/') break
            index++
            val right = factor()
            if (op == '/' && right == 0.0) return Double.NaN
            value = if (op == '*') value * right else value / right
        }
        return value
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
                //px() and dp() only convert between pixels and dp. The formula is evaluated
                //entirely in dp, so with density 1 they are the same value
                return if (name == "px" || name == "dp") argument else Double.NaN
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

/** GLFW keycode to Zalith Launcher 2 key event name, same names as ControlEventKeycode */
private val KEYCODE_TO_EVENT: Map<Int, String> = buildMap {
    put(32, "GLFW_KEY_SPACE")
    put(39, "GLFW_KEY_APOSTROPHE")
    put(44, "GLFW_KEY_COMMA")
    put(45, "GLFW_KEY_MINUS")
    put(46, "GLFW_KEY_PERIOD")
    put(47, "GLFW_KEY_SLASH")
    for (i in 0..9) put(48 + i, "GLFW_KEY_${'$'}i")
    put(59, "GLFW_KEY_SEMICOLON")
    put(61, "GLFW_KEY_EQUAL")
    for (i in 0..25) put(65 + i, "GLFW_KEY_${'$'}{'A' + i}")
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
    for (i in 1..25) put(289 + i, "GLFW_KEY_F${'$'}i")
    for (i in 0..9) put(320 + i, "GLFW_KEY_KP_${'$'}i")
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
