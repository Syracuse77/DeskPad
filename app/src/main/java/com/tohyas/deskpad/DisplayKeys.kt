package com.tohyas.deskpad

import android.os.SystemClock
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent

/** Keyboard commands in the Shizuku process, scoped to the chosen DeX display. */
internal class DisplayKeys {
    private val managerClass = Class.forName("android.hardware.input.InputManagerGlobal")
    private val manager = managerClass.getMethod("getInstance").invoke(null)
    private val inject = managerClass.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
    private val setDisplay = InputEvent::class.java.getMethod("setDisplayId", Int::class.javaPrimitiveType)

    fun rightAt(displayId: Int, x: Float, y: Float): Boolean {
        val button = MotionEvent.BUTTON_SECONDARY
        val setButton = MotionEvent::class.java.getMethod("setActionButton", Int::class.javaPrimitiveType)
        val start = SystemClock.uptimeMillis()
        val pointer = MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_MOUSE
        }
        val coords = MotionEvent.PointerCoords().also { it.x = x; it.y = y }
        fun send(action: Int, state: Int): Boolean {
            coords.pressure = if (state == 0) 0f else 1f
            val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, 1,
                arrayOf(pointer), arrayOf(coords), 0, state, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0)
            try {
                setDisplay.invoke(event, displayId)
                if (action == MotionEvent.ACTION_BUTTON_PRESS || action == MotionEvent.ACTION_BUTTON_RELEASE) {
                    setButton.invoke(event, button)
                }
                return inject.invoke(manager, event, 1) == true
            } finally {
                event.recycle()
            }
        }
        if (!send(MotionEvent.ACTION_DOWN, button)) return false
        val pressed: Boolean
        val released: Boolean
        val up: Boolean
        try {
            pressed = send(MotionEvent.ACTION_BUTTON_PRESS, button)
        } finally {
            try {
                released = send(MotionEvent.ACTION_BUTTON_RELEASE, 0)
            } finally {
                up = send(MotionEvent.ACTION_UP, 0)
            }
        }
        return pressed && released && up
    }

    fun press(displayId: Int, vararg keys: Int): Boolean {
        val start = SystemClock.uptimeMillis()
        var meta = 0
        var attempted = 0
        var accepted = true
        try {
            for (key in keys) {
                meta = meta or modifier(key)
                attempted++
                if (!send(displayId, start, KeyEvent.ACTION_DOWN, key, meta)) {
                    accepted = false
                    break
                }
            }
        } finally {
            for (index in attempted - 1 downTo 0) {
                val key = keys[index]
                meta = meta and modifier(key).inv()
                val released = runCatching { send(displayId, start, KeyEvent.ACTION_UP, key, meta) }.getOrDefault(false)
                accepted = accepted && released
            }
        }
        return accepted
    }

    private fun send(displayId: Int, start: Long, action: Int, key: Int, meta: Int): Boolean {
        val event = KeyEvent(
            start, SystemClock.uptimeMillis(), action, key, 0, meta, KeyCharacterMap.VIRTUAL_KEYBOARD,
            0, 0, InputDevice.SOURCE_KEYBOARD
        )
        setDisplay.invoke(event, displayId)
        // WAIT_FOR_RESULT reports permission/routing failures without waiting for application handling.
        return inject.invoke(manager, event, 1) == true
    }

    private fun modifier(key: Int): Int = when (key) {
        KeyEvent.KEYCODE_CTRL_LEFT -> KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        KeyEvent.KEYCODE_ALT_LEFT -> KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON
        KeyEvent.KEYCODE_SHIFT_LEFT -> KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
        else -> 0
    }
}
