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

package com.movtery.zalithlauncher.game.control

import com.movtery.layer_controller.converter.convertPojavLayout
import com.movtery.layer_controller.converter.isLegacyPojavLayout
import com.movtery.layer_controller.data.JoystickTriggerMode
import com.movtery.layer_controller.data.VisibilityType
import com.movtery.layer_controller.event.ClickEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PojavLayoutConverterTest {

    private val modernLayout = """
        {
          "version": 8,
          "mControlDataList": [
            {
              "name": "Jump",
              "keycodes": [32, 0, 0, 0],
              "dynamicX": "0.9 * ${'$'}{screen_width} - ${'$'}{width}",
              "dynamicY": "0.85 * ${'$'}{screen_height}",
              "width": 50,
              "height": 50,
              "isToggle": false,
              "passThruEnabled": false,
              "isSwipeable": true,
              "displayInGame": true,
              "displayInMenu": false,
              "opacity": 0.8,
              "bgColor": 1291845632,
              "strokeColor": -1,
              "strokeWidth": 2,
              "cornerRadius": 50
            },
            {
              "name": "Keyboard",
              "keycodes": [-1, 0, 0, 0],
              "dynamicX": "${'$'}{margin} * 3 + ${'$'}{width} * 2",
              "dynamicY": "${'$'}{margin}",
              "width": 80,
              "height": 30,
              "displayInGame": true,
              "displayInMenu": true,
              "opacity": 1
            }
          ],
          "mJoystickDataList": [
            {
              "name": "Joystick",
              "keycodes": [],
              "dynamicX": "0.05 * ${'$'}{screen_width}",
              "dynamicY": "0.6 * ${'$'}{screen_height}",
              "width": 120,
              "height": 120,
              "forwardLock": true,
              "absolute": true,
              "displayInGame": true,
              "displayInMenu": false,
              "opacity": 1
            }
          ],
          "mDrawerDataList": [
            {
              "properties": {
                "name": "Actions",
                "keycodes": [82, 0, 0, 0],
                "dynamicX": "0.5 * ${'$'}{screen_width}",
                "dynamicY": "0.5 * ${'$'}{screen_height}",
                "width": 50,
                "height": 50,
                "displayInGame": true,
                "displayInMenu": true,
                "opacity": 1
              },
              "buttonProperties": [
                {
                  "name": "F5",
                  "keycodes": [294, 0, 0, 0],
                  "dynamicX": "0",
                  "dynamicY": "60",
                  "width": 50,
                  "height": 50,
                  "displayInGame": true,
                  "displayInMenu": true,
                  "opacity": 1
                }
              ],
              "orientation": "DOWN"
            }
          ]
        }
    """.trimIndent()

    private val oldLayout = """
        {
          "scaledAt": 100,
          "mControlDataList": [
            {
              "name": "Chat",
              "keycode": 84,
              "holdShift": false,
              "holdCtrl": false,
              "holdAlt": true,
              "x": 960,
              "y": 540,
              "width": 110,
              "height": 110,
              "transparency": 50,
              "isRound": true,
              "passThruEnabled": false,
              "isToggle": true
            }
          ]
        }
    """.trimIndent()

    @Test
    fun `detects legacy and current layouts`() {
        assertTrue(isLegacyPojavLayout(modernLayout))
        assertTrue(isLegacyPojavLayout(oldLayout))
        assertFalse(isLegacyPojavLayout("""{"editorVersion": 12, "info": {}, "layers": []}"""))
        assertFalse(isLegacyPojavLayout("not json"))
    }

    @Test
    fun `keeps name, keys, size, style and flags of a normal button`() {
        val layout = convertPojavLayout(modernLayout)
        assertEquals(12, layout.editorVersion)
        val main = layout.layers.first()
        val jump = main.normalButtons.first { it.text.default == "Jump" }

        assertEquals(
            listOf(ClickEvent(ClickEvent.Type.Key, "GLFW_KEY_SPACE")),
            jump.clickEvents
        )
        assertEquals(VisibilityType.IN_MENU, jump.visibilityType)
        assertTrue(jump.isSwipple)
        assertFalse(jump.isPenetrable)
        assertFalse(jump.isToggleable)
        assertEquals(50f, jump.buttonSize.widthDp)
        assertEquals(50f, jump.buttonSize.heightDp)

        //0.9 * 851 - 50 = 715.9 -> about 8412, 0.85 * 393 = 334.05 -> 8500
        assertTrue(abs(jump.position.x - 8412) <= 3)
        assertTrue(abs(jump.position.y - 8500) <= 3)

        val style = layout.styles.firstOrNull { it.uuid == jump.buttonStyle }
        assertNotNull(style)
        style!!
        assertEquals(0.8f, style.lightStyle.alpha)
        assertEquals(2, style.lightStyle.borderWidth)
        assertEquals(25f, style.lightStyle.borderRadius.topStart)
    }

    @Test
    fun `maps special keys to launcher events`() {
        val layout = convertPojavLayout(modernLayout)
        val keyboard = layout.layers.first().normalButtons.first { it.text.default == "Keyboard" }
        assertEquals(
            listOf(ClickEvent(ClickEvent.Type.LauncherEvent, "launcher.event.switch_ime")),
            keyboard.clickEvents
        )
        assertEquals(VisibilityType.ALWAYS, keyboard.visibilityType)
        assertEquals(80f, keyboard.buttonSize.widthDp)
        assertEquals(30f, keyboard.buttonSize.heightDp)
    }

    @Test
    fun `converts the joystick`() {
        val layout = convertPojavLayout(modernLayout)
        val joystick = layout.layers.first().joystickButtons.single()
        assertEquals(120f, joystick.sizeDp)
        assertTrue(joystick.canLock)
        assertEquals(JoystickTriggerMode.TOUCH, joystick.triggerMode)
        assertEquals(VisibilityType.IN_GAME, joystick.visibilityType)
        //0.05 * 851 = 42.55 -> about 500, 0.6 * 393 = 235.8 -> 6000
        assertTrue(abs(joystick.position.x - 500) <= 3)
        assertTrue(abs(joystick.position.y - 6000) <= 3)
    }

    @Test
    fun `turns a drawer into a button and a hidden layer`() {
        val layout = convertPojavLayout(modernLayout)
        val main = layout.layers.first()
        val actions = main.normalButtons.first { it.text.default == "Actions" }
        val subLayer = layout.layers.first { it.name == "Actions" }

        assertTrue(subLayer.hide)
        assertEquals(VisibilityType.ALWAYS, subLayer.visibilityType)

        val switchEvent = actions.clickEvents.first { it.type == ClickEvent.Type.SwitchLayer }
        assertEquals(subLayer.uuid, switchEvent.key)
        assertTrue(actions.clickEvents.any { it.type == ClickEvent.Type.Key && it.key == "GLFW_KEY_R" })

        val sub = subLayer.normalButtons.single()
        assertEquals("F5", sub.text.default)
        assertEquals(
            listOf(ClickEvent(ClickEvent.Type.Key, "GLFW_KEY_F5")),
            sub.clickEvents
        )
        //Sub button is 60 dp below the drawer at the screen center
        assertTrue(abs(sub.position.x - 5000) <= 3)
        assertTrue(abs(sub.position.y - 6527) <= 3)
    }

    @Test
    fun `converts the old pixel based format`() {
        val layout = convertPojavLayout(oldLayout)
        val chat = layout.layers.first().normalButtons.single()

        assertEquals(
            listOf(
                ClickEvent(ClickEvent.Type.Key, "GLFW_KEY_LEFT_ALT"),
                ClickEvent(ClickEvent.Type.Key, "GLFW_KEY_T")
            ),
            chat.clickEvents
        )
        assertTrue(abs(chat.position.x - 5000) <= 3)
        assertTrue(abs(chat.position.y - 5000) <= 3)
        //110 px at density 2.75
        assertEquals(40f, chat.buttonSize.widthDp)
        assertTrue(chat.isToggleable)

        val style = layout.styles.single()
        assertEquals(0.5f, style.lightStyle.alpha)
        //35% of a 40 dp button
        assertEquals(14f, style.lightStyle.borderRadius.topStart)
    }
}
