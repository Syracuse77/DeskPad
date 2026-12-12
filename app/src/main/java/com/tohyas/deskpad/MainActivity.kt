// Modified by Syracuse77 for DeX Touch Pro.
// Copyright 2026 Paul Gratz
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.
//
// Modifications Copyright 2026 Tohya Sugano.

// Modified for DeX Touch Pro mouse validation.

package com.tohyas.deskpad

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import android.app.AlertDialog
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.system.Os
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class MainActivity : Activity(), DisplayManager.DisplayListener, InputManager.InputDeviceListener {
    private val handler = Handler(Looper.getMainLooper())
    private val commands = Executors.newSingleThreadExecutor()
    private val movement = MouseMotionQueue(commands)
    private lateinit var controller: ShizukuMouseController
    private lateinit var displayManager: DisplayManager
    private lateinit var inputManager: InputManager
    private lateinit var diagnosis: TextView
    private lateinit var pad: TextView
    private lateinit var left: Button
    private lateinit var right: Button
    private lateinit var drag: Button
    private lateinit var gestures: TouchpadGestures
    private var deviceName: String? = null
    private var mouseDeviceId: Int? = null
    private var targetDisplay: Int? = null
    private var backendMessage = "请选择一种虚拟鼠标"
    private var routeMessage = ""
    private var eventMessage = ""
    private var changing = false
    private var leftButtonHeld = false
    private var changingLeftButton = false
    private var gestureLeftHeld = false
    private var gestureButtonDownAt = 0L
    private var finishSelection = false
    private var motionType: TouchMotion? = null
    private var remainderX = 0f
    private var remainderY = 0f
    private val holdTimeout = ViewConfiguration.getLongPressTimeout().toLong()
    private val recognizeHold = Runnable { gestures.longPress() }
    private val releaseSelection = Runnable { releaseGestureHold() }
    @Volatile private var generation = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        displayManager = requireNotNull(getSystemService(DisplayManager::class.java))
        inputManager = requireNotNull(getSystemService(InputManager::class.java))
        controller = ShizukuMouseController(this, ::refresh)
        gestures = TouchpadGestures(
            ViewConfiguration.get(this).scaledTouchSlop / 2f, dp(48).toFloat(), holdTimeout,
            ::move, ::performGesture
        )

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(16))
        }
        val page = ScrollView(this).apply {
            isFillViewport = true
            addView(content)
        }
        content.addView(TextView(this).apply {
            text = "DeX Touch Pro · 右键验证"
            textSize = 23f
        })
        content.addView(button("连接 Shizuku") { controller.connect() })
        content.addView(button("开启原生直触增强（实验）") { enablePad(true) })
        content.addView(button("查看手势说明") {
            AlertDialog.Builder(this).setTitle("外屏和触控区手势")
                .setMessage("""
                    原生直触增强：单指长按图标显示系统菜单，拖动可移动图标。双指静止按住约 0.8 秒，全部松开后在两指中点发送右键。双指缩放由系统处理。三指和四指手势见下方。

                    触控板模式：单指滑动移动光标，轻点左键，长按后移动拖动。

                    双指轻点右键，同向滑动滚动，张开放大，捏合缩小。双指静止按住约 0.8 秒再松开，恢复默认缩放。

                    三指轻点返回，上滑最近应用，下滑主屏，左右滑切换应用。

                    四指轻点应用列表，右滑返回，左滑前进，上滑放大一级，下滑缩小一级。

                    缩放和前进需要当前应用支持相应快捷键。
                """.trimIndent()).setPositiveButton("知道了", null).show()
        })
        content.addView(row(
            button("开启外屏触控板") { enablePad(false) },
            button("恢复原生触摸") {
                stopService(Intent(this, PadService::class.java))
                handler.postDelayed(::refresh, 300)
            }
        ))
        content.addView(row(
            button("启动 uinput") { selectDisplay(false) },
            button("启动 UHID") { selectDisplay(true) }
        ))
        pad = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 18f
            text = "触控区\n单指移动 · 双指滚动"
            setBackgroundColor(0xff243748.toInt())
            setOnTouchListener { view, event -> trackFinger(view, event) }
        }
        content.addView(pad, LinearLayout.LayoutParams(-1, dp(148)))
        left = button("左键") { click(false) }
        right = button("右键") { click(true) }
        content.addView(row(left, right))
        drag = button("按住左键拖动") { toggleLeftHold() }
        content.addView(drag, LinearLayout.LayoutParams(-1, -2))
        content.addView(row(button("停止虚拟鼠标") { stop() }, button("刷新诊断") { refresh() }))
        diagnosis = TextView(this).apply {
            setTextIsSelectable(true)
            textSize = 14f
        }
        content.addView(diagnosis)
        window.setDecorFitsSystemWindows(false)
        page.setOnApplyWindowInsetsListener { _, insets ->
            val edges = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            page.setPadding(edges.left, edges.top, edges.right, edges.bottom)
            insets
        }
        setContentView(page)
        controller.register()
        displayManager.registerDisplayListener(this, handler)
        inputManager.registerInputDeviceListener(this, handler)
        refresh()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private fun button(label: String, action: () -> Unit): Button = Button(this).apply {
        text = label
        setOnClickListener { action() }
    }

    private fun row(vararg buttons: Button) = LinearLayout(this).apply {
        buttons.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
    }

    private fun externalDisplays() = displayManager.displays.filter { it.displayId != Display.DEFAULT_DISPLAY }

    private fun displayLabel(display: Display) =
        "ID ${display.displayId} · ${display.name} · ${display.mode.physicalWidth}×${display.mode.physicalHeight}"

    private fun enablePad(direct: Boolean) {
        val target = externalDisplays().singleOrNull()
        val reason = when {
            PadService.running -> PadService.status
            target == null -> "请只连接一块 DeX 外屏"
            controller.service == null -> "请先点连接 Shizuku"
            else -> null
        }
        if (reason != null) {
            Toast.makeText(this, reason, Toast.LENGTH_LONG).show()
            return
        }
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != 0) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), if (direct) 43 else 42)
            return
        }
        AlertDialog.Builder(this).setTitle(if (direct) "开启原生直触增强？" else "将 Wacom 外屏切为触控板？")
            .setMessage(if (direct) "适配 Wacom 横屏 1920×1200。单指长按和拖动由系统处理。桌面空白处双指按住约 0.8 秒再松开，在两指中点触发右键。"
                else "手指滑动控制光标，双指轻点右键。切换后外屏手指直触暂停，从通知栏或本页恢复。请先将手指移开外屏。")
            .setNegativeButton("取消", null)
            .setPositiveButton("开启") { _, _ ->
                stop()
                startForegroundService(Intent(this, PadService::class.java)
                    .putExtra("display", target!!.displayId).putExtra("direct", direct))
                moveTaskToBack(true)
            }.show()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, grants: IntArray) {
        super.onRequestPermissionsResult(code, permissions, grants)
        if (code in 42..43 && grants.firstOrNull() == 0) enablePad(code == 43)
    }

    private fun selectDisplay(uhid: Boolean) {
        if (PadService.running) {
            Toast.makeText(this, "请先恢复原生触摸", Toast.LENGTH_SHORT).show()
            return
        }
        if (controller.service == null) {
            controller.connect()
            return
        }
        if (changing) return
        val external = externalDisplays()
        when (external.size) {
            0 -> {
                backendMessage = "未检测到外屏，请先连接显示器并启动 DeX"
                refresh()
            }
            1 -> start(uhid, external.single().displayId)
            else -> AlertDialog.Builder(this).setTitle("选择 DeX 外屏")
                .setItems(external.map(::displayLabel).toTypedArray()) { _, index ->
                    start(uhid, external[index].displayId)
                }.show()
        }
    }

    private fun start(uhid: Boolean, displayId: Int) {
        val service = controller.service ?: return
        val request = nextGeneration()
        changing = true
        deviceName = null
        targetDisplay = displayId
        backendMessage = "正在创建设备"
        routeMessage = ""
        eventMessage = ""
        refresh()
        commands.execute {
            val failure = runCatching { service.startMouse(uhid) }.getOrElse { it.toString() }
            val route = if (failure == null) runCatching {
                service.associateDisplay(displayId)
            }.getOrElse { "外屏关联失败 · $it" } else ""
            handler.post {
                if (request != generation) return@post
                changing = false
                if (failure == null) {
                    deviceName = if (uhid) "DeX Touch Pro UHID" else "DeX Touch Pro uinput"
                    backendMessage = "内核已创建 · $deviceName"
                } else {
                    targetDisplay = null
                    backendMessage = failure
                }
                routeMessage = route
                refresh()
            }
        }
    }

    private fun stop() {
        nextGeneration()
        changing = false
        deviceName = null
        targetDisplay = null
        backendMessage = "虚拟鼠标已停止"
        routeMessage = ""
        eventMessage = ""
        val service = controller.service
        commands.execute { runCatching { service?.stopMouse() } }
        refresh()
    }

    private fun registeredMouse(): InputDevice? {
        val name = deviceName ?: return null
        return inputManager.inputDeviceIds.asSequence().mapNotNull { inputManager.getInputDevice(it) }
            .firstOrNull { it.name == name && it.supportsSource(InputDevice.SOURCE_MOUSE) }
    }

    private fun refresh() {
        if (isDestroyed) return
        if (controller.service == null && (deviceName != null || changing)) {
            nextGeneration()
            deviceName = null
            changing = false
            targetDisplay = null
            backendMessage = "Shizuku 用户服务已断开"
            routeMessage = ""
        }
        val currentMouse = registeredMouse()
        mouseDeviceId = currentMouse?.id
        val enabled = currentMouse != null && targetDisplay != null && !changing
        left.isEnabled = enabled && !leftButtonHeld && !changingLeftButton && !gestureLeftHeld
        right.isEnabled = enabled
        drag.isEnabled = enabled && !changingLeftButton && !gestureLeftHeld
        drag.text = when {
            changingLeftButton -> "正在切换左键"
            leftButtonHeld -> "释放左键"
            else -> "按住左键拖动"
        }
        pad.isEnabled = enabled
        // As in DeskPad, keep the phone controller from taking focus away from DeX.
        if (enabled && display?.displayId == Display.DEFAULT_DISPLAY) window.addFlags(FLAG_NOT_FOCUSABLE)
        else window.clearFlags(FLAG_NOT_FOCUSABLE)

        val displays = displayManager.displays.joinToString("\n", transform = ::displayLabel)
        val pointingDevices = inputManager.inputDeviceIds.asSequence().mapNotNull { inputManager.getInputDevice(it) }
            .filter { it.supportsSource(InputDevice.SOURCE_MOUSE) || it.supportsSource(InputDevice.SOURCE_TOUCHSCREEN) }
            .joinToString("\n") { "${it.id} · ${it.name} · sources=0x${it.sources.toString(16)} · ${it.descriptor}" }
        val registration = when {
            currentMouse != null -> "Android 已识别 SOURCE_MOUSE · ID ${currentMouse.id}"
            deviceName != null -> "等待 Android 枚举虚拟鼠标"
            else -> ""
        }
        diagnosis.text = listOf(
            controller.status(), backendMessage, registration,
            targetDisplay?.let { "测试目标 · 外屏 ID $it" }.orEmpty(),
            routeMessage, eventMessage, "显示器\n$displays",
            "鼠标和触摸设备\n${pointingDevices.ifEmpty { "未枚举" }}"
        ).filter { it.isNotBlank() }.joinToString("\n\n")
    }

    private fun click(rightButton: Boolean) {
        val label = if (rightButton) "右键 BTN_RIGHT" else "左键 BTN_LEFT"
        sendButton(label) { it.click(rightButton) }
    }

    private fun toggleLeftHold() {
        if (controller.service == null || changingLeftButton || gestureLeftHeld) return
        val down = !leftButtonHeld
        changingLeftButton = true
        refresh()
        val label = if (down) "按住左键 BTN_LEFT" else "释放左键 BTN_LEFT"
        sendButton(label, onSuccess = {
            leftButtonHeld = down
            changingLeftButton = false
        }) { it.setLeftButtonDown(down) }
    }

    private fun sendButton(
        label: String,
        onSuccess: (() -> Unit)? = null,
        stopOnError: Boolean = true,
        command: (IMouseService) -> Int
    ) {
        val service = controller.service ?: return
        val request = generation
        movement.sealBatch()
        commands.execute { writeInput(request, label, onSuccess, stopOnError) { command(service) } }
    }

    private fun move(type: TouchMotion, dx: Float, dy: Float) {
        val service = controller.service ?: return
        if (motionType != type) {
            movement.sealBatch()
            motionType = type
            remainderX = 0f
            remainderY = 0f
        }
        val unit = when (type) {
            TouchMotion.POINTER -> 1f
            TouchMotion.SCROLL -> dp(16).toFloat()
            TouchMotion.ZOOM -> dp(48).toFloat()
        }
        remainderX += dx / unit
        remainderY += dy / unit
        val horizontal = if (type == TouchMotion.POINTER) remainderX.roundToInt() else remainderX.toInt()
        val vertical = if (type == TouchMotion.POINTER) remainderY.roundToInt() else remainderY.toInt()
        if (horizontal == 0 && vertical == 0) return
        remainderX -= horizontal
        remainderY -= vertical
        val request = generation
        movement.move(horizontal, vertical) { x, y ->
            when (type) {
                TouchMotion.POINTER -> writeInput(request, null) { service.moveMouse(x, y) }
                TouchMotion.SCROLL -> writeInput(request, null) { service.scrollMouse(-x, y) }
                TouchMotion.ZOOM -> writeInput(request, "捏合缩放", stopOnError = false, reportSuccess = false) {
                    service.zoom(x)
                }
            }
        }
    }

    private fun writeInput(
        request: Int,
        label: String?,
        onSuccess: (() -> Unit)? = null,
        stopOnError: Boolean = true,
        reportSuccess: Boolean = label != null,
        command: () -> Int
    ) {
        if (request != generation) return
        val result = runCatching(command)
        if (result.getOrNull() == 0 && !reportSuccess) return
        handler.post {
            if (request != generation) return@post
            val error = result.exceptionOrNull()?.toString()
                ?: result.getOrNull()?.takeIf { it != 0 }?.let { "errno=${-it} (${Os.strerror(-it)})" }
            val accepted = if (stopOnError) "已写入内核" else "系统已接收"
            eventMessage = if (error == null) "$label · $accepted"
            else "${label ?: "鼠标移动或滚动"} · 发送失败 · $error"
            Log.i("DeXTouchPro", "display=$targetDisplay backend=$deviceName $eventMessage")
            if (error == null) {
                onSuccess?.invoke()
            } else if (stopOnError) {
                nextGeneration()
                deviceName = null
                targetDisplay = null
                backendMessage = "虚拟鼠标已停用，请重新启动"
                val service = controller.service
                commands.execute { runCatching { service?.stopMouse() } }
            }
            refresh()
        }
    }

    private fun nextGeneration(): Int {
        movement.sealBatch()
        handler.removeCallbacks(recognizeHold)
        handler.removeCallbacks(releaseSelection)
        gestures.reset()
        motionType = null
        leftButtonHeld = false
        changingLeftButton = false
        gestureLeftHeld = false
        gestureButtonDownAt = 0L
        finishSelection = false
        return ++generation
    }

    private fun performGesture(action: TouchAction) {
        when (action) {
            TouchAction.LEFT_CLICK -> click(false)
            TouchAction.RIGHT_CLICK -> click(true)
            TouchAction.LEFT_DOWN -> {
                if (leftButtonHeld || changingLeftButton) return
                gestureLeftHeld = true
                sendButton("长按左键", onSuccess = {
                    if (gestureLeftHeld) {
                        gestureButtonDownAt = SystemClock.uptimeMillis()
                        scheduleSelectionRelease()
                    }
                }) { it.setLeftButtonDown(true) }
            }
            TouchAction.LEFT_UP -> releaseGestureHold()
            TouchAction.FINISH_HOLD -> {
                finishSelection = true
                scheduleSelectionRelease()
            }
            TouchAction.BACK -> navigate("返回", IMouseService.BACK)
            TouchAction.FORWARD -> navigate("前进", IMouseService.FORWARD)
            TouchAction.RESET_ZOOM -> navigate("恢复默认缩放", IMouseService.RESET_ZOOM)
            TouchAction.ZOOM_IN -> sendButton("放大", stopOnError = false) { it.zoom(1) }
            TouchAction.ZOOM_OUT -> sendButton("缩小", stopOnError = false) { it.zoom(-1) }
            TouchAction.ALL_APPS -> navigate("显示应用程序", IMouseService.ALL_APPS)
            TouchAction.HOME -> navigate("主屏幕", IMouseService.HOME)
            TouchAction.RECENTS -> navigate("最近应用", IMouseService.RECENTS)
            TouchAction.PREVIOUS_APP -> navigate("切换至上一个应用", IMouseService.PREVIOUS_APP)
            TouchAction.NEXT_APP -> navigate("切换至下一个应用", IMouseService.NEXT_APP)
        }
    }

    private fun navigate(label: String, action: Int) {
        sendButton(label, stopOnError = false) { it.navigate(action) }
    }

    private fun scheduleSelectionRelease() {
        if (finishSelection && gestureButtonDownAt != 0L) {
            handler.postAtTime(releaseSelection, gestureButtonDownAt + holdTimeout + 20)
        }
    }

    private fun releaseGestureHold() {
        handler.removeCallbacks(releaseSelection)
        if (!gestureLeftHeld) return
        gestureLeftHeld = false
        gestureButtonDownAt = 0L
        finishSelection = false
        sendButton("释放手势左键") { it.setLeftButtonDown(false) }
    }

    private fun trackFinger(view: View, event: MotionEvent): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                view.parent.requestDisallowInterceptTouchEvent(true)
                releaseGestureHold()
                movement.sealBatch()
                motionType = null
                gestures.begin(touchPoints(event), event.eventTime, leftButtonHeld || changingLeftButton)
                handler.postAtTime(recognizeHold, event.eventTime + holdTimeout)
            }
            MotionEvent.ACTION_MOVE -> {
                for (history in 0 until event.historySize) {
                    gestures.moved(touchPoints(event, history = history))
                }
                gestures.moved(touchPoints(event))
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                handler.removeCallbacks(recognizeHold)
                gestures.fingersChanged(touchPoints(event), event.eventTime)
            }
            MotionEvent.ACTION_POINTER_UP -> {
                gestures.moved(touchPoints(event))
                gestures.fingersChanged(touchPoints(event, skip = event.actionIndex), event.eventTime)
            }
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(recognizeHold)
                val points = touchPoints(event)
                gestures.moved(points)
                gestures.finish(points, event.eventTime)
                view.parent.requestDisallowInterceptTouchEvent(false)
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(recognizeHold)
                gestures.cancel()
                releaseGestureHold()
                view.parent.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }

    private fun touchPoints(event: MotionEvent, skip: Int = -1, history: Int = -1): List<TouchPoint> = buildList {
        for (index in 0 until event.pointerCount) {
            if (index == skip) continue
            val x = if (history < 0) event.getX(index) else event.getHistoricalX(index, history)
            val y = if (history < 0) event.getY(index) else event.getHistoricalY(index, history)
            add(TouchPoint(event.getPointerId(index), x, y))
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        // A primary button can also arrive as ACTION_DOWN/UP.
        if (event.isFromSource(InputDevice.SOURCE_MOUSE) && event.deviceId == mouseDeviceId) return true
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        // Keep normal hover and cursor handling. Consume only our own button events.
        when (event.actionMasked) {
            MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.ACTION_BUTTON_RELEASE -> {
                if (event.isFromSource(InputDevice.SOURCE_MOUSE) && event.deviceId == mouseDeviceId) {
                    Log.i("DeXTouchPro", "probe received ${MotionEvent.actionToString(event.action)} button=${event.actionButton} windowDisplay=${display?.displayId}")
                    return true
                }
            }
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun onDisplayAdded(displayId: Int) = refresh()
    override fun onDisplayChanged(displayId: Int) = refresh()
    override fun onDisplayRemoved(displayId: Int) {
        if (displayId == targetDisplay) stop() else refresh()
    }
    override fun onInputDeviceAdded(deviceId: Int) = refresh()
    override fun onInputDeviceChanged(deviceId: Int) = refresh()
    override fun onInputDeviceRemoved(deviceId: Int) = refresh()

    override fun onStop() {
        super.onStop()
        if (deviceName != null || changing) stop()
    }

    override fun onDestroy() {
        nextGeneration()
        inputManager.unregisterInputDeviceListener(this)
        displayManager.unregisterDisplayListener(this)
        commands.shutdownNow()
        controller.close()
        super.onDestroy()
    }
}
