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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.movtery.layer_controller.event.ClickEvent
import kotlin.math.sqrt

/**
 * In-game control overlay that uses the control mechanics of
 * Zalith Launcher 1, Mojo Launcher and PojavLauncher:
 * - formula based positions evaluated on the real screen
 * - drawers that open their sub buttons
 * - joystick with W/A/S/D keys and optional forward lock
 * - toggle, swipeable and pass-through buttons
 */

private class PojavControlState {
    val pressed = mutableStateMapOf<Int, Boolean>()
    val toggled = mutableStateMapOf<Int, Boolean>()
    val drawerOpen = mutableStateMapOf<Int, Boolean>()
    val joystickKnob = mutableStateMapOf<Int, Offset>()
    val joystickLocked = mutableStateMapOf<Int, Boolean>()
    var controlsVisible by mutableStateOf(true)

    /** Keycodes currently held down by buttons, used to release keys on exit */
    val pressedKeycodes = mutableMapOf<Int, List<Int>>()
    /** Movement keys currently held down by joysticks */
    val joystickKeys = mutableSetOf<String>()

    fun releaseAll(onKeyEvent: (ClickEvent, Boolean) -> Unit) {
        pressedKeycodes.values.forEach { codes ->
            codes.forEach { code ->
                pojavSendKeycode(code, false, this, onKeyEvent)
            }
        }
        pressedKeycodes.clear()
        pressed.clear()
        if (joystickKeys.isNotEmpty()) {
            joystickKeys.toList().forEach { key ->
                onKeyEvent(ClickEvent(ClickEvent.Type.Key, key), false)
            }
            joystickKeys.clear()
        }
    }
}

private class PojavResolvedButton(
    val id: Int,
    val data: PojavControlData,
    val rect: Rect,
    val isDrawer: Boolean = false,
    val hideable: Boolean = true,
    val subButtons: List<PojavResolvedButton> = emptyList()
)

private class PojavResolvedJoystick(
    val id: Int,
    val data: PojavJoystickData,
    val rect: Rect
)

private class PojavGeometry(
    val controls: List<PojavResolvedButton>,
    val drawers: List<PojavResolvedButton>,
    val joysticks: List<PojavResolvedJoystick>
)

private fun Rect.containsPoint(point: Offset): Boolean =
    point.x >= left && point.x <= right && point.y >= top && point.y <= bottom

@Composable
fun PojavControlsOverlay(
    modifier: Modifier = Modifier,
    layout: PojavControlLayout?,
    isCursorGrabbing: Boolean,
    opacity: () -> Float = { 1f },
    onKeyEvent: (ClickEvent, Boolean) -> Unit,
    markPointerAsMoveOnly: (PointerId) -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current.density
        val screenWidth = constraints.maxWidth.toFloat()
        val screenHeight = constraints.maxHeight.toFloat()

        val state = remember(layout) { PojavControlState() }
        val geometry = remember(layout, screenWidth, screenHeight, density) {
            layout?.let { resolvePojavGeometry(it, screenWidth, screenHeight, density) }
        }

        val currentOnKeyEvent by rememberUpdatedState(onKeyEvent)
        val currentMarkMoveOnly by rememberUpdatedState(markPointerAsMoveOnly)
        val currentGeometry by rememberUpdatedState(geometry)
        val currentIsGrabbing by rememberUpdatedState(isCursorGrabbing)

        DisposableEffect(layout) {
            onDispose {
                state.releaseAll { event, pressed -> currentOnKeyEvent(event, pressed) }
            }
        }

        if (layout == null || geometry == null) {
            Box(modifier = Modifier.fillMaxSize()) {
                content()
            }
            return@BoxWithConstraints
        }

        val currentLayout = layout
        val scaledAt = currentLayout.scaledAt
        val textMeasurer = rememberTextMeasurer()
        val textStyle = remember { TextStyle(color = Color.White, fontSize = 14.sp) }
        val textLayouts: Map<String, TextLayoutResult> = remember(currentLayout, textMeasurer) {
            val names = linkedSetOf<String>()
            currentLayout.controls.forEach { names += it.name }
            currentLayout.drawers.forEach { drawer ->
                names += drawer.properties.name
                drawer.buttonProperties.forEach { names += it.name }
            }
            names.associateWith { name ->
                textMeasurer.measure(AnnotatedString(name), textStyle)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(currentLayout) {
                    class ButtonTouch(var consumed: Boolean) {
                        val held = mutableListOf<PojavResolvedButton>()
                        var roaming = false
                    }

                    val buttonTouches = mutableMapOf<PointerId, ButtonTouch>()
                    val joystickTouches = mutableMapOf<PointerId, PojavResolvedJoystick>()
                    val joystickCenters = mutableMapOf<PointerId, Offset>()
                    val joystickDirections = mutableMapOf<PointerId, Int>()
                    val joystickLocks = mutableMapOf<PointerId, Boolean>()

                    fun releaseJoystick(pointerId: PointerId) {
                        joystickDirections.remove(pointerId)?.let { direction ->
                            if (direction >= 0) {
                                pojavReleaseDirectionKeys(direction, state, currentOnKeyEvent)
                            }
                        }
                        if (joystickLocks.remove(pointerId) == true) {
                            if (state.joystickKeys.remove("GLFW_KEY_LEFT_CONTROL")) {
                                currentOnKeyEvent(ClickEvent(ClickEvent.Type.Key, "GLFW_KEY_LEFT_CONTROL"), false)
                            }
                        }
                        joystickTouches.remove(pointerId)?.let { joystick ->
                            state.joystickKnob[joystick.id] = Offset.Zero
                            state.joystickLocked[joystick.id] = false
                        }
                        joystickCenters.remove(pointerId)
                    }

                    fun updateJoystick(joystick: PojavResolvedJoystick, pointerId: PointerId, position: Offset) {
                        val rect = joystick.rect
                        val diameter = minOf(rect.width, rect.height)
                        if (diameter <= 0f) return
                        val center = joystickCenters[pointerId] ?: rect.center
                        val radius = diameter / 2f * 0.75f
                        var dx = position.x - center.x
                        var dy = position.y - center.y
                        var distance = sqrt((dx * dx + dy * dy).toDouble()).toFloat()
                        if (distance > radius && distance > 0f) {
                            dx = dx / distance * radius
                            dy = dy / distance * radius
                            distance = radius
                        }
                        val strength = if (radius > 0f) (distance / radius * 100f).toInt() else 0
                        var direction = -1
                        val locked = joystickLocks[pointerId] == true
                        if (locked) {
                            direction = 2 //North
                            state.joystickKnob[joystick.id] = Offset(0f, -radius)
                            state.joystickLocked[joystick.id] = true
                        } else {
                            if (strength >= 35) {
                                var angle = Math.toDegrees(
                                    kotlin.math.atan2(-dy.toDouble(), dx.toDouble())
                                )
                                if (angle < 0) angle += 360.0
                                direction = (((angle + 22.5) / 45.0).toInt()) % 8
                            }
                            state.joystickKnob[joystick.id] = Offset(dx, dy)
                            if (joystick.data.forwardLock && direction == 2 && distance >= radius * 0.9f) {
                                joystickLocks[pointerId] = true
                                state.joystickKnob[joystick.id] = Offset(0f, -radius)
                                state.joystickLocked[joystick.id] = true
                                if (state.joystickKeys.add("GLFW_KEY_LEFT_CONTROL")) {
                                    currentOnKeyEvent(ClickEvent(ClickEvent.Type.Key, "GLFW_KEY_LEFT_CONTROL"), true)
                                }
                            }
                        }
                        val lastDirection = joystickDirections[pointerId] ?: -1
                        if (lastDirection != direction) {
                            if (lastDirection >= 0) {
                                pojavReleaseDirectionKeys(lastDirection, state, currentOnKeyEvent)
                            }
                            if (direction >= 0) {
                                pojavPressDirectionKeys(direction, state, currentOnKeyEvent)
                            }
                            joystickDirections[pointerId] = direction
                        }
                    }

                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { change ->
                                val pointerId = change.id

                                //Finger lifted
                                if (!change.pressed) {
                                    if (!change.previousPressed) return@forEach
                                    val joystick = joystickTouches[pointerId]
                                    if (joystick != null) {
                                        releaseJoystick(pointerId)
                                        change.consume()
                                        return@forEach
                                    }
                                    val touch = buttonTouches.remove(pointerId)
                                    if (touch != null) {
                                        touch.held.forEach { button ->
                                            pojavFinishButton(button, state, currentOnKeyEvent)
                                        }
                                        if (touch.consumed) change.consume()
                                    }
                                    return@forEach
                                }

                                val geometryNow = currentGeometry ?: return@forEach
                                val isGrabbing = currentIsGrabbing

                                //New finger
                                if (!change.previousPressed) {
                                    val buttonHit = findPojavButtonHit(
                                        change.position, geometryNow, state, isGrabbing
                                    )
                                    if (buttonHit != null) {
                                        val touch = ButtonTouch(consumed = !buttonHit.data.passThruEnabled)
                                        touch.held += buttonHit
                                        buttonTouches[pointerId] = touch
                                        pojavStartButton(buttonHit, state, currentOnKeyEvent)
                                        if (touch.consumed) {
                                            change.consume()
                                        } else {
                                            currentMarkMoveOnly(pointerId)
                                        }
                                        return@forEach
                                    }
                                    val joystickHit = findPojavJoystickHit(
                                        change.position, geometryNow, state, isGrabbing
                                    )
                                    if (joystickHit != null) {
                                        joystickTouches[pointerId] = joystickHit
                                        joystickCenters[pointerId] =
                                            if (joystickHit.data.absolute) joystickHit.rect.center else change.position
                                        joystickDirections[pointerId] = -1
                                        joystickLocks[pointerId] = false
                                        state.joystickKnob[joystickHit.id] = Offset.Zero
                                        state.joystickLocked[joystickHit.id] = false
                                        updateJoystick(joystickHit, pointerId, change.position)
                                        change.consume()
                                    }
                                    return@forEach
                                }

                                //Finger moved
                                val joystick = joystickTouches[pointerId]
                                if (joystick != null) {
                                    updateJoystick(joystick, pointerId, change.position)
                                    change.consume()
                                    return@forEach
                                }

                                val touch = buttonTouches[pointerId]
                                if (touch != null) {
                                    val position = change.position
                                    val current = touch.held.lastOrNull()
                                    if (!touch.roaming && current != null && current.rect.containsPoint(position)) {
                                        if (touch.consumed) change.consume()
                                        return@forEach
                                    }
                                    if (!touch.roaming) {
                                        touch.roaming = true
                                        if (current != null &&
                                            !current.isDrawer &&
                                            current.data.isSwipeable &&
                                            !current.data.isToggle
                                        ) {
                                            pojavReleaseHeldButton(current, state, currentOnKeyEvent)
                                            touch.held.remove(current)
                                        }
                                    }
                                    if (touch.roaming) {
                                        val next = findPojavSwipeable(
                                            position, geometryNow, state, isGrabbing
                                        )
                                        if (next != null && next !in touch.held) {
                                            touch.held += next
                                            pojavStartButton(next, state, currentOnKeyEvent)
                                            touch.roaming = false
                                        }
                                    }
                                    if (touch.consumed) change.consume()
                                }
                            }
                        }
                    }
                }
        ) {
            content()

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(alpha = opacity())
            ) {
                val resolved = geometry ?: return@Canvas

                //Joysticks are below the buttons
                resolved.joysticks.forEach { joystick ->
                    if (pojavVisible(joystick.data.control, true, currentIsGrabbing, state)) {
                        drawPojavJoystick(joystick, state, density, scaledAt)
                    }
                }

                resolved.controls.forEach { button ->
                    if (pojavVisible(button.data, button.hideable, currentIsGrabbing, state)) {
                        drawPojavButton(button, state, textLayouts, density, scaledAt)
                    }
                }

                resolved.drawers.forEach { drawer ->
                    val drawerVisible = pojavVisible(drawer.data, drawer.hideable, currentIsGrabbing, state)
                    if (!drawerVisible) return@forEach
                    if (state.drawerOpen[drawer.id] == true) {
                        drawer.subButtons.forEach { sub ->
                            val visible = if (!drawerVisible) !sub.hideable else {
                                pojavVisible(sub.data, sub.hideable, currentIsGrabbing, state)
                            }
                            if (visible) {
                                drawPojavButton(sub, state, textLayouts, density, scaledAt)
                            }
                        }
                    }
                    drawPojavButton(drawer, state, textLayouts, density, scaledAt)
                }
            }
        }
    }
}

private fun resolvePojavGeometry(
    layout: PojavControlLayout,
    screenWidth: Float,
    screenHeight: Float,
    density: Float
): PojavGeometry {
    val context = PojavFormulaContext(screenWidth, screenHeight, density)
    val scale = if (layout.scaledAt > 0f) POJAV_PREFERRED_SCALE / layout.scaledAt else 1f

    fun widthPx(data: PojavControlData): Float = data.widthDp * density * scale
    fun heightPx(data: PojavControlData): Float = data.heightDp * density * scale

    fun rectOf(data: PojavControlData): Rect {
        val width = widthPx(data)
        val height = heightPx(data)
        val x = evaluatePojavFormula(data.dynamicX, width, height, context).toFloat()
        val y = evaluatePojavFormula(data.dynamicY, width, height, context).toFloat()
        val left = if (x.isFinite()) x else (screenWidth - width) / 2f
        val top = if (y.isFinite()) y else (screenHeight - height) / 2f
        return Rect(left, top, left + width, top + height)
    }

    fun hideable(data: PojavControlData): Boolean =
        POJAV_SPECIAL_TOGGLE_CONTROLS !in data.keycodes &&
                POJAV_SPECIAL_VIRTUAL_MOUSE !in data.keycodes

    val controls = layout.controls.mapIndexed { index, data ->
        PojavResolvedButton(
            id = index,
            data = data,
            rect = rectOf(data),
            hideable = hideable(data)
        )
    }

    val drawers = layout.drawers.mapIndexed { index, drawer ->
        val rect = rectOf(drawer.properties)
        val marginPx = (POJAV_MARGIN_DP * density).toInt().toFloat()
        val subButtons = drawer.buttonProperties.mapIndexed { subIndex, sub ->
            val subRect = if (drawer.orientation == PojavDrawerOrientation.FREE) {
                rectOf(sub)
            } else {
                val width = rect.width
                val height = rect.height
                val step = (subIndex + 1).toFloat()
                val x = when (drawer.orientation) {
                    PojavDrawerOrientation.RIGHT -> rect.left + (width + marginPx) * step
                    PojavDrawerOrientation.LEFT -> rect.left - (width + marginPx) * step
                    else -> rect.left
                }
                val y = when (drawer.orientation) {
                    PojavDrawerOrientation.DOWN -> rect.top + (height + marginPx) * step
                    PojavDrawerOrientation.UP -> rect.top - (height + marginPx) * step
                    else -> rect.top
                }
                Rect(x, y, x + width, y + height)
            }
            PojavResolvedButton(
                id = 20000 + index * 100 + subIndex,
                data = sub,
                rect = subRect,
                hideable = hideable(sub)
            )
        }
        PojavResolvedButton(
            id = 10000 + index,
            data = drawer.properties,
            rect = rect,
            isDrawer = true,
            hideable = hideable(drawer.properties),
            subButtons = subButtons
        )
    }

    val joysticks = layout.joysticks.mapIndexed { index, joystick ->
        PojavResolvedJoystick(
            id = 30000 + index,
            data = joystick,
            rect = rectOf(joystick.control)
        )
    }

    return PojavGeometry(
        controls = controls,
        drawers = drawers,
        joysticks = joysticks
    )
}

private fun pojavVisible(
    data: PojavControlData,
    hideable: Boolean,
    isGrabbing: Boolean,
    state: PojavControlState
): Boolean {
    //The GUI toggle and virtual mouse buttons are always visible
    if (!hideable) return true
    if (!state.controlsVisible) return false
    return if (isGrabbing) data.displayInGame else data.displayInMenu
}

private fun pojavSubVisible(
    drawerVisible: Boolean,
    sub: PojavResolvedButton,
    isGrabbing: Boolean,
    state: PojavControlState
): Boolean {
    if (!drawerVisible) return !sub.hideable
    return pojavVisible(sub.data, sub.hideable, isGrabbing, state)
}

private fun findPojavButtonHit(
    point: Offset,
    geometry: PojavGeometry,
    state: PojavControlState,
    isGrabbing: Boolean
): PojavResolvedButton? {
    //Sub buttons of open drawers are on top
    for (drawer in geometry.drawers.asReversed()) {
        val drawerVisible = pojavVisible(drawer.data, drawer.hideable, isGrabbing, state)
        if (!drawerVisible || state.drawerOpen[drawer.id] != true) continue
        for (sub in drawer.subButtons.asReversed()) {
            if (pojavSubVisible(drawerVisible, sub, isGrabbing, state) && sub.rect.containsPoint(point)) {
                return sub
            }
        }
    }
    for (drawer in geometry.drawers.asReversed()) {
        if (pojavVisible(drawer.data, drawer.hideable, isGrabbing, state) &&
            drawer.rect.containsPoint(point)
        ) {
            return drawer
        }
    }
    for (button in geometry.controls.asReversed()) {
        if (pojavVisible(button.data, button.hideable, isGrabbing, state) &&
            button.rect.containsPoint(point)
        ) {
            return button
        }
    }
    return null
}

private fun findPojavJoystickHit(
    point: Offset,
    geometry: PojavGeometry,
    state: PojavControlState,
    isGrabbing: Boolean
): PojavResolvedJoystick? {
    for (joystick in geometry.joysticks.asReversed()) {
        if (pojavVisible(joystick.data.control, true, isGrabbing, state) &&
            joystick.rect.containsPoint(point)
        ) {
            return joystick
        }
    }
    return null
}

private fun findPojavSwipeable(
    point: Offset,
    geometry: PojavGeometry,
    state: PojavControlState,
    isGrabbing: Boolean
): PojavResolvedButton? {
    for (drawer in geometry.drawers.asReversed()) {
        val drawerVisible = pojavVisible(drawer.data, drawer.hideable, isGrabbing, state)
        if (!drawerVisible || state.drawerOpen[drawer.id] != true) continue
        for (sub in drawer.subButtons.asReversed()) {
            if (sub.data.isSwipeable && !sub.data.isToggle &&
                pojavSubVisible(drawerVisible, sub, isGrabbing, state) &&
                sub.rect.containsPoint(point)
            ) {
                return sub
            }
        }
    }
    for (button in geometry.controls.asReversed()) {
        if (button.data.isSwipeable && !button.data.isToggle &&
            pojavVisible(button.data, button.hideable, isGrabbing, state) &&
            button.rect.containsPoint(point)
        ) {
            return button
        }
    }
    return null
}

private fun pojavSendKeycode(
    keycode: Int,
    isDown: Boolean,
    state: PojavControlState,
    onKeyEvent: (ClickEvent, Boolean) -> Unit
) {
    when (keycode) {
        POJAV_SPECIAL_KEYBOARD -> {
            if (isDown) onKeyEvent(ClickEvent(ClickEvent.Type.LauncherEvent, "launcher.event.switch_ime"), true)
        }
        POJAV_SPECIAL_TOGGLE_CONTROLS -> {
            if (isDown) state.controlsVisible = !state.controlsVisible
        }
        POJAV_SPECIAL_MOUSE_PRI -> onKeyEvent(
            ClickEvent(ClickEvent.Type.LauncherEvent, "GLFW_MOUSE_BUTTON_LEFT"), isDown
        )
        POJAV_SPECIAL_MOUSE_SEC -> onKeyEvent(
            ClickEvent(ClickEvent.Type.LauncherEvent, "GLFW_MOUSE_BUTTON_RIGHT"), isDown
        )
        POJAV_SPECIAL_VIRTUAL_MOUSE -> {}
        POJAV_SPECIAL_MOUSE_MID -> onKeyEvent(
            ClickEvent(ClickEvent.Type.LauncherEvent, "GLFW_MOUSE_BUTTON_MIDDLE"), isDown
        )
        POJAV_SPECIAL_SCROLL_UP -> {
            if (!isDown) onKeyEvent(
                ClickEvent(ClickEvent.Type.LauncherEvent, "launcher.event.scroll_up.single"), true
            )
        }
        POJAV_SPECIAL_SCROLL_DOWN -> {
            if (!isDown) onKeyEvent(
                ClickEvent(ClickEvent.Type.LauncherEvent, "launcher.event.scroll_down.single"), true
            )
        }
        POJAV_SPECIAL_MENU -> {
            if (isDown) onKeyEvent(ClickEvent(ClickEvent.Type.LauncherEvent, "launcher.event.switch_menu"), true)
        }
        else -> {
            if (keycode > 0) {
                pojavEventNameForKeycode(keycode)?.let { eventName ->
                    onKeyEvent(ClickEvent(ClickEvent.Type.Key, eventName), isDown)
                }
            }
        }
    }
}

private fun pojavStartButton(
    button: PojavResolvedButton,
    state: PojavControlState,
    onKeyEvent: (ClickEvent, Boolean) -> Unit
) {
    //Drawers open their sub buttons on release and send no keys
    if (button.isDrawer || button.data.isToggle) return
    if (state.pressed[button.id] == true) return
    state.pressed[button.id] = true
    state.pressedKeycodes[button.id] = button.data.keycodes
    button.data.keycodes.forEach { pojavSendKeycode(it, true, state, onKeyEvent) }
}

private fun pojavFinishButton(
    button: PojavResolvedButton,
    state: PojavControlState,
    onKeyEvent: (ClickEvent, Boolean) -> Unit
) {
    if (button.isDrawer) {
        state.drawerOpen[button.id] = !(state.drawerOpen[button.id] ?: false)
        return
    }
    if (button.data.isToggle) {
        val newState = !(state.toggled[button.id] ?: false)
        state.toggled[button.id] = newState
        button.data.keycodes.forEach { pojavSendKeycode(it, newState, state, onKeyEvent) }
        return
    }
    pojavReleaseHeldButton(button, state, onKeyEvent)
}

private fun pojavReleaseHeldButton(
    button: PojavResolvedButton,
    state: PojavControlState,
    onKeyEvent: (ClickEvent, Boolean) -> Unit
) {
    if (button.isDrawer || button.data.isToggle) return
    if (state.pressed[button.id] != true) return
    state.pressed[button.id] = false
    state.pressedKeycodes.remove(button.id)
    button.data.keycodes.forEach { pojavSendKeycode(it, false, state, onKeyEvent) }
}

private fun pojavDirectionKeys(direction: Int): List<String> = when (direction) {
    0 -> listOf("GLFW_KEY_D")
    1 -> listOf("GLFW_KEY_W", "GLFW_KEY_D")
    2 -> listOf("GLFW_KEY_W")
    3 -> listOf("GLFW_KEY_W", "GLFW_KEY_A")
    4 -> listOf("GLFW_KEY_A")
    5 -> listOf("GLFW_KEY_S", "GLFW_KEY_A")
    6 -> listOf("GLFW_KEY_S")
    7 -> listOf("GLFW_KEY_S", "GLFW_KEY_D")
    else -> emptyList()
}

private fun pojavPressDirectionKeys(
    direction: Int,
    state: PojavControlState,
    onKeyEvent: (ClickEvent, Boolean) -> Unit
) {
    pojavDirectionKeys(direction).forEach { key ->
        if (state.joystickKeys.add(key)) {
            onKeyEvent(ClickEvent(ClickEvent.Type.Key, key), true)
        }
    }
}

private fun pojavReleaseDirectionKeys(
    direction: Int,
    state: PojavControlState,
    onKeyEvent: (ClickEvent, Boolean) -> Unit
) {
    pojavDirectionKeys(direction).forEach { key ->
        if (state.joystickKeys.remove(key)) {
            onKeyEvent(ClickEvent(ClickEvent.Type.Key, key), false)
        }
    }
}

private fun DrawScope.drawPojavButton(
    button: PojavResolvedButton,
    state: PojavControlState,
    textLayouts: Map<String, TextLayoutResult>,
    density: Float,
    scaledAt: Float
) {
    val data = button.data
    val opacity = data.opacity.coerceIn(0f, 1f)
    val rect = button.rect
    val width = rect.width
    val height = rect.height
    if (width <= 0f || height <= 0f) return

    val cornerRadius = minOf(width, height) / 2f * (data.cornerRadius.coerceIn(0f, 100f) / 100f)
    val topLeft = Offset(rect.left, rect.top)
    val size = Size(width, height)
    val corner = CornerRadius(cornerRadius, cornerRadius)

    val background = Color(data.bgColor)
    drawRoundRect(
        color = background.copy(alpha = background.alpha * opacity),
        topLeft = topLeft,
        size = size,
        cornerRadius = corner
    )

    val strokeWidthPx = data.strokeWidth * density * (scaledAt / 100f)
    if (strokeWidthPx > 0f) {
        val border = Color(data.strokeColor)
        drawRoundRect(
            color = border.copy(alpha = border.alpha * opacity),
            topLeft = topLeft,
            size = size,
            cornerRadius = corner,
            style = Stroke(width = strokeWidthPx)
        )
    }

    val isPressed = state.pressed[button.id] == true
    val isToggled = state.toggled[button.id] == true
    if (isToggled || (!data.isToggle && isPressed)) {
        val overlayAlpha = if (data.isToggle) 0.5f else 60f / 255f
        drawRoundRect(
            color = Color.White.copy(alpha = overlayAlpha * opacity),
            topLeft = topLeft,
            size = size,
            cornerRadius = corner
        )
    }

    val textLayout = textLayouts[data.name]
    if (textLayout != null) {
        val textX = rect.left + (width - textLayout.size.width) / 2f
        val textY = rect.top + (height - textLayout.size.height) / 2f
        drawText(
            textLayoutResult = textLayout,
            color = Color.White.copy(alpha = opacity),
            topLeft = Offset(textX, textY)
        )
    }
}

private fun DrawScope.drawPojavJoystick(
    joystick: PojavResolvedJoystick,
    state: PojavControlState,
    density: Float,
    scaledAt: Float
) {
    val data = joystick.data.control
    val opacity = data.opacity.coerceIn(0f, 1f)
    val rect = joystick.rect
    val diameter = minOf(rect.width, rect.height)
    if (diameter <= 0f) return

    val center = rect.center
    val borderRadius = diameter / 2f * 0.75f
    val knobRadius = diameter / 2f * 0.25f

    val background = Color(data.bgColor)
    drawCircle(
        color = background.copy(alpha = background.alpha * opacity),
        radius = borderRadius,
        center = center
    )

    val strokeWidthPx = data.strokeWidth * density * (scaledAt / 100f)
    if (strokeWidthPx > 0f) {
        val border = Color(data.strokeColor)
        drawCircle(
            color = border.copy(alpha = border.alpha * opacity),
            radius = borderRadius,
            center = center,
            style = Stroke(width = strokeWidthPx)
        )
    }

    val knobOffset = state.joystickKnob[joystick.id] ?: Offset.Zero
    val knobColor = if (state.joystickLocked[joystick.id] == true) {
        Color(1f, 0.78f, 0.1f)
    } else {
        Color.White
    }
    drawCircle(
        color = knobColor.copy(alpha = 0.6f * opacity),
        radius = knobRadius,
        center = Offset(center.x + knobOffset.x, center.y + knobOffset.y)
    )
}
