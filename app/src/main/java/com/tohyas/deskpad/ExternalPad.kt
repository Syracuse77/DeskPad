package com.tohyas.deskpad

import android.os.SystemClock
import android.system.Os
import java.io.File
import kotlin.math.roundToInt

internal class ExternalPad(private val mouse: MouseService, private val direct: Boolean) {
    @Volatile var stopped = false
    @Volatile var active = false
    private var holdAt = Long.MAX_VALUE
    private var remainderX = 0f
    private var remainderY = 0f
    private val gestures = TouchpadGestures(5f, 48f, 450, ::move, ::action,
        directRightAt = if (direct) mouse::rightAt else null)

    fun run() {
        val nodes = File("/sys/class/input").listFiles().orEmpty().filter {
            it.name.matches(Regex("event[0-9]+")) &&
                runCatching { File(it, "device/name").readText().trim() }.getOrNull() == "Wacom TouchScreen Finger"
        }
        val node = nodes.singleOrNull() ?: error("未识别到唯一的 Wacom 外屏手指设备")
        val axes = IntArray(5)
        if (stopped) return
        val fd = UinputNative.openTouch("/dev/input/" + node.name, "Wacom TouchScreen Finger", 0x056a, 0x0529, axes, !direct)
        check(fd >= 0) { "外屏启动失败 errno=${-fd} ${Os.strerror(-fd)}" }
        try {
            active = true
            val frames = TouchFrames(axes, gestures)
            val data = IntArray(96)
            while (!stopped) {
                val count = UinputNative.readTouch(fd, data)
                check(count >= 0) { "外屏读取中断 errno=${-count}" }
                val now = SystemClock.uptimeMillis()
                if (!direct && now >= holdAt) {
                    gestures.longPress()
                    holdAt = Long.MAX_VALUE
                }
                for (i in 0 until count) {
                    if (stopped) return
                    val index = i * 3
                    val wasEmpty = frames.empty
                    frames.event(data[index], data[index+1], data[index+2], now)
                    if (wasEmpty && !frames.empty) {
                        remainderX = 0f
                        remainderY = 0f
                        holdAt = now + 450
                    }
                    if (frames.empty) holdAt = Long.MAX_VALUE
                }
            }
        } finally {
            UinputNative.closeTouch(fd)
            gestures.cancel()
        }
    }

    private fun move(type: TouchMotion, dx: Float, dy: Float) {
        if (direct) return
        val unit = when (type) {
            TouchMotion.POINTER -> 1f
            TouchMotion.SCROLL -> 22f
            TouchMotion.ZOOM -> 48f
        }
        remainderX += dx / unit
        remainderY += dy / unit
        val x = if (type == TouchMotion.POINTER) remainderX.roundToInt() else remainderX.toInt()
        val y = if (type == TouchMotion.POINTER) remainderY.roundToInt() else remainderY.toInt()
        if (x == 0 && y == 0) return
        remainderX -= x
        remainderY -= y
        val result = when (type) {
            TouchMotion.POINTER -> mouse.moveMouse(x, y)
            TouchMotion.SCROLL -> mouse.scrollMouse(-x, y)
            TouchMotion.ZOOM -> mouse.zoom(x)
        }
        if (type == TouchMotion.ZOOM && result != 0) {
            android.util.Log.w("DeXTouchPro", "Zoom rejected ($result)")
            return
        }
        check(result == 0) { "外屏操作失败 $type ($result)" }
    }

    private fun action(action: TouchAction) {
        if (direct && action != TouchAction.BACK && action != TouchAction.FORWARD &&
            action != TouchAction.HOME && action != TouchAction.RECENTS &&
            action != TouchAction.PREVIOUS_APP && action != TouchAction.NEXT_APP &&
            action != TouchAction.ALL_APPS && action != TouchAction.ZOOM_IN && action != TouchAction.ZOOM_OUT &&
            action != TouchAction.CLOSE_ALL && action != TouchAction.SLEEP && action != TouchAction.CLOSE_WINDOW && action != TouchAction.MINIMIZE_WINDOW) return
        val result = when (action) {
            TouchAction.LEFT_CLICK -> mouse.click(false)
            TouchAction.RIGHT_CLICK -> mouse.click(true)
            TouchAction.LEFT_DOWN -> mouse.setLeftButtonDown(true)
            TouchAction.FINISH_HOLD, TouchAction.LEFT_UP -> mouse.setLeftButtonDown(false)
            TouchAction.BACK -> mouse.navigate(IMouseService.BACK)
            TouchAction.CLOSE_ALL -> if (direct) mouse.closeAllWindows() else return
            TouchAction.SLEEP -> if (direct) mouse.sleepDevice() else return
            TouchAction.CLOSE_WINDOW -> mouse.windowAction(close = true)
            TouchAction.MINIMIZE_WINDOW -> mouse.windowAction(close = false)
            TouchAction.FORWARD -> mouse.navigate(IMouseService.FORWARD)
            TouchAction.ZOOM_IN -> mouse.zoom(1)
            TouchAction.ZOOM_OUT -> mouse.zoom(-1)
            TouchAction.RESET_ZOOM -> mouse.navigate(IMouseService.RESET_ZOOM)
            TouchAction.ALL_APPS -> mouse.navigate(IMouseService.ALL_APPS)
            TouchAction.HOME -> mouse.navigate(IMouseService.HOME)
            TouchAction.RECENTS -> mouse.navigate(IMouseService.RECENTS)
            TouchAction.PREVIOUS_APP -> mouse.navigate(IMouseService.PREVIOUS_APP)
            TouchAction.NEXT_APP -> mouse.navigate(IMouseService.NEXT_APP)
        }
        // Mouse write failures stop the session in MouseService. Unsupported keys are optional.
        if (result != 0) android.util.Log.w("DeXTouchPro", "手势发送失败 $action ($result)")
    }
}
