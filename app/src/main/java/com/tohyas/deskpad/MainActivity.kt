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

// Modified for DeX Touch Pro mouse validation and 0.4.2 UI redesign.

package com.tohyas.deskpad

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.system.Os
import android.util.Log
import android.view.Display
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class MainActivity : Activity(), DisplayManager.DisplayListener, InputManager.InputDeviceListener {
    private val handler = Handler(Looper.getMainLooper())
    private val commands = Executors.newSingleThreadExecutor()
    private val movement = MouseMotionQueue(commands)
    private lateinit var controller: ShizukuMouseController
    private lateinit var displayManager: DisplayManager
    private lateinit var inputManager: InputManager
    private lateinit var ui: DeskPadUi
    private lateinit var diagnosis: TextView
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
    private var visible = false
    private val pollStartingStatus = object : Runnable {
        override fun run() {
            if (!visible) return
            if (!PadService.running || PadService.status != renderedPadStatus) refresh()
            else handler.postDelayed(this, 500)
        }
    }
    private var renderedPadStatus = ""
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

        ui = DeskPadUi(
            activity = this,
            onConnectShizuku = { controller.connect() },
            onEnableDirect = { enablePad(true) },
            onEnableTouchpad = { enablePad(false) },
            onRestoreTouch = {
                stopService(Intent(this, PadService::class.java))
                handler.postDelayed(::refresh, 300)
            },
            onStartUinput = { selectDisplay(false) },
            onStartUhid = { selectDisplay(true) },
            onStopVirtualMouse = { stop() },
            onLeftClick = { click(false) },
            onRightClick = { click(true) },
            onToggleDrag = { toggleLeftHold() },
            onRefresh = { refresh() },
            onCopyDiagnosis = { copyDiagnosis() },
            onPadTouch = { view, event -> trackFinger(view, event) }
        )

        diagnosis = ui.diagnosisView

        if (savedInstanceState != null) {
            ui.restoreState(
                expanded = savedInstanceState.getBoolean(KEY_ADV_EXPANDED, false),
                tabDirect = savedInstanceState.getBoolean(KEY_GESTURE_DIRECT, true)
            )
        }

        setContentView(ui.rootScroll)
        controller.register()
        displayManager.registerDisplayListener(this, handler)
        inputManager.registerInputDeviceListener(this, handler)
        refresh()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_ADV_EXPANDED, ui.advancedExpanded)
        outState.putBoolean(KEY_GESTURE_DIRECT, ui.gestureTabDirect)
    }

    override fun onResume() {
        super.onResume()
        visible = true
        refresh()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private fun externalDisplays() = displayManager.displays.filter { it.displayId != Display.DEFAULT_DISPLAY }

    private fun displayLabel(display: Display) =
        "ID ${display.displayId} · ${display.name} · ${display.mode.physicalWidth}×${display.mode.physicalHeight}"

    private fun copyDiagnosis() {
        val clipboard = getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("DeX Touch Pro 诊断", diagnosis.text))
        Toast.makeText(this, getString(R.string.diagnosis_copied), Toast.LENGTH_SHORT).show()
    }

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
        ui.showEnableConfirmDialog(direct) {
            stop()
            startForegroundService(
                Intent(this, PadService::class.java)
                    .putExtra("display", target!!.displayId)
                    .putExtra("direct", direct)
            )
            handler.postDelayed(::refresh, 200)
            moveTaskToBack(true)
        }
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

    private fun resolveControlState(
        shizukuStatus: String,
        external: List<Display>,
        padRunning: Boolean,
        padStatus: String
    ): AppControlState {
        if (padRunning) {
            return when {
                padStatus.startsWith("原生直触增强") -> AppControlState.DIRECT_ACTIVE
                padStatus.startsWith("外屏手势已开启") -> AppControlState.TOUCHPAD_ACTIVE
                else -> AppControlState.SERVICE_STARTING
            }
        }
        if (controller.service == null) {
            return when {
                shizukuStatus.contains("正在连接") -> AppControlState.SHIZUKU_CONNECTING
                shizukuStatus.contains("未运行") || shizukuStatus.contains("请先启动") -> AppControlState.SHIZUKU_NOT_RUNNING
                else -> AppControlState.SHIZUKU_NEED_AUTH
            }
        }
        return when (external.size) {
            0 -> AppControlState.NO_EXTERNAL_DISPLAY
            1 -> AppControlState.READY
            else -> AppControlState.MULTI_EXTERNAL_DISPLAY
        }
    }

    private fun refresh() {
        if (isDestroyed) return
        handler.removeCallbacks(pollStartingStatus)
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
        val leftEnabled = enabled && !leftButtonHeld && !changingLeftButton && !gestureLeftHeld
        val rightEnabled = enabled
        val dragEnabled = enabled && !changingLeftButton && !gestureLeftHeld
        val dragText = when {
            changingLeftButton -> "正在切换左键"
            leftButtonHeld -> "释放左键"
            else -> "按住左键拖动"
        }

        // As in DeskPad, keep the phone controller from taking focus away from DeX.
        if (enabled && display?.displayId == Display.DEFAULT_DISPLAY) window.addFlags(FLAG_NOT_FOCUSABLE)
        else window.clearFlags(FLAG_NOT_FOCUSABLE)

        val external = externalDisplays()
        val shizukuStatus = controller.status()
        val padRunning = PadService.running
        val padStatus = PadService.status
        val controlState = resolveControlState(shizukuStatus, external, padRunning, padStatus)

        renderedPadStatus = padStatus
        if (visible && padRunning) {
            handler.postDelayed(pollStartingStatus, 350)
        }

        val padAlert = if (!padRunning && !padStatus.startsWith("原生直触增强") &&
            !padStatus.startsWith("外屏手势已开启") && padStatus.isNotBlank() &&
            padStatus != "外屏原生触摸" && padStatus != "已停止外屏手势"
        ) {
            padStatus
        } else {
            null
        }

        val displays = displayManager.displays.joinToString("\n", transform = ::displayLabel)
        val pointingDevices = inputManager.inputDeviceIds.asSequence().mapNotNull { inputManager.getInputDevice(it) }
            .filter { it.supportsSource(InputDevice.SOURCE_MOUSE) || it.supportsSource(InputDevice.SOURCE_TOUCHSCREEN) }
            .joinToString("\n") { "${it.id} · ${it.name} · sources=0x${it.sources.toString(16)} · ${it.descriptor}" }
        val registration = when {
            currentMouse != null -> "Android 已识别 SOURCE_MOUSE · ID ${currentMouse.id}"
            deviceName != null -> "等待 Android 枚举虚拟鼠标"
            else -> ""
        }
        val manualStatus = when {
            currentMouse != null -> "已识别 · ID ${currentMouse.id}"
            changing -> "正在创建…"
            deviceName != null -> "等待系统枚举…"
            else -> "未启动"
        }
        val diagnosisText = listOf(
            "后台外屏服务 · ${if (padRunning) "运行中" else "未运行"} · $padStatus",
            shizukuStatus,
            backendMessage,
            registration,
            targetDisplay?.let { "测试目标 · 外屏 ID $it" }.orEmpty(),
            routeMessage,
            eventMessage,
            "显示器\n$displays",
            "鼠标和触摸设备\n${pointingDevices.ifEmpty { "未枚举" }}"
        ).filter { it.isNotBlank() }.joinToString("\n\n")

        ui.render(
            UiSnapshot(
                controlState = controlState,
                shizukuConnected = controller.service != null,
                shizukuStatusText = shizukuStatus,
                shizukuError = controller.error,
                externalDisplays = external,
                primaryDisplayLabel = external.singleOrNull()?.let(::displayLabel),
                padRunning = padRunning,
                padStatusText = padStatus,
                padAlertMessage = padAlert,
                manualMouseEnabled = enabled,
                manualMouseStatus = manualStatus,
                manualMouseDeviceName = deviceName,
                leftEnabled = leftEnabled,
                rightEnabled = rightEnabled,
                dragEnabled = dragEnabled,
                dragLabel = dragText,
                dragHeld = leftButtonHeld,
                diagnosisText = diagnosisText
            )
        )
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
            TouchAction.CLOSE_WINDOW, TouchAction.MINIMIZE_WINDOW, TouchAction.CLOSE_ALL, TouchAction.SLEEP -> Unit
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
        visible = false
        super.onStop()
        handler.removeCallbacks(pollStartingStatus)
        if (deviceName != null || changing) stop()
    }

    override fun onDestroy() {
        handler.removeCallbacks(pollStartingStatus)
        nextGeneration()
        inputManager.unregisterInputDeviceListener(this)
        displayManager.unregisterDisplayListener(this)
        commands.shutdownNow()
        controller.close()
        super.onDestroy()
    }

    companion object {
        private const val KEY_ADV_EXPANDED = "adv_expanded"
        private const val KEY_GESTURE_DIRECT = "gesture_direct"
    }
}
