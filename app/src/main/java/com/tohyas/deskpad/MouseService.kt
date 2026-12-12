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

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.input.InputManager
import android.os.Process
import android.os.SystemClock
import android.system.Os
import android.util.Log
import android.view.KeyEvent
import java.io.File
import java.lang.reflect.InvocationTargetException
import kotlin.math.abs
import kotlin.system.exitProcess

class MouseService(private val context: Context) : IMouseService.Stub() {
    private var ready = false
    @Volatile private var pad: ExternalPad? = null

    override fun padReady() = pad?.active == true

    override fun runPad(target: Int, owner: android.os.IBinder, direct: Boolean): String? {
        if (target <= 0) return "缺少外屏"
        val session = ExternalPad(this, direct)
        val death = android.os.IBinder.DeathRecipient { session.stopped = true }
        owner.linkToDeath(death, 0)
        try {
            if (direct) {
                nativeLoad.getOrThrow()
                displayKeys.getOrThrow()
                displayId = target
            } else {
                val failure = startMouse(false)?.let { startMouse(true) }
                if (failure != null) return failure
                Log.i("DeXTouchPro", associateDisplay(target))
            }
            pad = session
            session.run()
            return null
        } catch (error: Exception) {
            return error.message ?: error.toString()
        } finally {
            stopMouse()
            runCatching { owner.unlinkToDeath(death, 0) }
        }
    }
    private var associated = false
    private var leftButtonDown = false
    private var displayId = -1
    private val displayKeys by lazy { runCatching { DisplayKeys() } }
    private val nativeLoad = runCatching {
        try {
            System.loadLibrary("deskpad")
        } catch (_: UnsatisfiedLinkError) {
            System.load(File(context.applicationInfo.nativeLibraryDir, "libdeskpad.so").path)
        }
    }

    @Synchronized
    override fun startMouse(uhid: Boolean): String? {
        stopMouse()
        val path = if (uhid) "/dev/uhid" else "/dev/uinput"
        val uid = Process.myUid()
        nativeLoad.exceptionOrNull()?.let { return "JNI: ${it.message} (UID $uid)" }
        val result = UinputNative.openMouse(uhid)
        ready = result == 0
        return if (ready) null
        else "$path 创建失败 (UID $uid, errno=${-result}: ${Os.strerror(-result)})"
    }

    @Synchronized
    override fun moveMouse(dx: Int, dy: Int): Int =
        if (ready) finishWrite(UinputNative.moveMouse(dx.coerceIn(-4096, 4096), dy.coerceIn(-4096, 4096))) else -19

    @Synchronized
    override fun scrollMouse(horizontal: Int, vertical: Int): Int {
        if (!ready) return -19
        return finishWrite(UinputNative.scrollMouse(horizontal.coerceIn(-127, 127), vertical.coerceIn(-127, 127)))
    }

    @Synchronized
    override fun zoom(steps: Int): Int {
        val key = if (steps > 0) KeyEvent.KEYCODE_EQUALS else KeyEvent.KEYCODE_MINUS
        repeat(abs(steps.coerceIn(-8, 8))) {
            val result = pressKeys(KeyEvent.KEYCODE_CTRL_LEFT, key)
            if (result != 0) return result
        }
        return 0
    }

    @Synchronized
    override fun navigate(action: Int): Int = when (action) {
        IMouseService.BACK -> pressKeys(KeyEvent.KEYCODE_BACK)
        IMouseService.FORWARD -> pressKeys(KeyEvent.KEYCODE_FORWARD)
        IMouseService.RESET_ZOOM -> pressKeys(KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_0)
        IMouseService.ALL_APPS -> pressKeys(KeyEvent.KEYCODE_ALL_APPS)
        IMouseService.HOME -> pressKeys(KeyEvent.KEYCODE_HOME)
        IMouseService.RECENTS -> pressKeys(KeyEvent.KEYCODE_APP_SWITCH)
        IMouseService.PREVIOUS_APP -> pressKeys(KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_TAB)
        IMouseService.NEXT_APP -> pressKeys(KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_TAB)
        else -> -22
    }

    @Synchronized
    fun windowAction(close: Boolean): Int {
        if (displayId <= 0 || pad?.stopped != false) return -19
        return runCatching {
            val atm = Class.forName("android.app.ActivityTaskManager")
            val manager = atm.getMethod("getInstance").invoke(null)
            val tasks = atm.getMethod("getTasks", Integer.TYPE, java.lang.Boolean.TYPE,
                java.lang.Boolean.TYPE, Integer.TYPE).invoke(manager, 1, false, true, displayId) as List<*>
            val task = tasks.firstOrNull() as? android.app.ActivityManager.RunningTaskInfo ?: return -19
            if (!task.javaClass.getField("isFocused").getBoolean(task) ||
                task.javaClass.getField("displayId").getInt(task) != displayId ||
                task.topActivity?.packageName in listOf(null, "com.sec.android.app.launcher", "com.android.systemui")) return -19
            if (close) return pressKeys(KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_F4)
            val am = android.app.ActivityManager::class.java.getMethod("getService").invoke(null)
            val moved = Class.forName("android.app.IActivityManager")
                .getMethod("moveTaskToBack", Integer.TYPE, java.lang.Boolean.TYPE)
                .invoke(am, task.taskId, true)
            if (moved == true) 0 else -13
        }.getOrElse {
            Log.w("DeXTouchPro", "DeX window command failed", it)
            -95
        }
    }

    @Synchronized
    fun sleepDevice(): Int {
        if (displayId <= 0 || pad?.stopped != false) return -19
        return pressKeys(KeyEvent.KEYCODE_SLEEP)
    }

    @Synchronized
    fun closeAllWindows(): Int {
        val target = displayId
        if (target <= 0 || pad?.stopped != false) return -19
        return runCatching {
            val atm = Class.forName("android.app.ActivityTaskManager")
            val manager = atm.getMethod("getInstance").invoke(null)
            val query = atm.getMethod("getTasks", Integer.TYPE, java.lang.Boolean.TYPE,
                java.lang.Boolean.TYPE, Integer.TYPE)
            val user = android.app.ActivityManager::class.java.getMethod("getCurrentUser").invoke(null) as Int
            val service = atm.getMethod("getService").invoke(null)
            val remove = Class.forName("android.app.IActivityTaskManager").getMethod("removeTask", Integer.TYPE)
            // Only standard tasks on this display. Never clear global recents or force-stop packages.
            fun targets() = (query.invoke(manager, 256, false, true, target) as List<*>)
                .filterIsInstance<android.app.ActivityManager.RunningTaskInfo>()
                .filter { t ->
                    t.taskId > 0 && t.javaClass.getField("displayId").getInt(t) == target &&
                        t.javaClass.getField("userId").getInt(t) == user &&
                        t.javaClass.getMethod("getActivityType").invoke(t) == 1 &&
                        t.topActivity?.packageName !in listOf(null, "com.sec.android.app.launcher",
                            "com.android.systemui", "com.sec.android.app.desktoplauncher")
                }.map { it.taskId }.distinct()
            val ids = targets()
            var failures = 0
            for (id in ids) {
                if (pad?.stopped != false || displayId != target) return -19
                if (id in targets() && remove.invoke(service, id) != true) failures++
            }
            Log.i("DeXTouchPro", "Close all display=$target candidates=${ids.size} failed=$failures")
            if (failures == 0) 0 else -13
        }.getOrElse {
            Log.w("DeXTouchPro", "Close all DeX windows failed", it)
            -95
        }
    }

    private fun pressKeys(vararg keys: Int): Int {
        if (displayId <= 0) return -19
        return runCatching {
            if (displayKeys.getOrThrow().press(displayId, *keys)) 0 else -13
        }.getOrElse {
            Log.w("DeXTouchPro", "Display keyboard input failed for display $displayId", it)
            val cause = (it as? InvocationTargetException)?.targetException ?: it
            if (cause is SecurityException) -13 else -95
        }
    }

    @Synchronized
    fun rightAt(x: Float, y: Float) {
        if (displayId <= 0 || pad?.stopped != false) return
        val accepted = displayKeys.getOrThrow().rightAt(displayId, x, y)
        Log.i("DeXTouchPro", "Direct secondary display=$displayId accepted=$accepted")
    }

    @Synchronized
    override fun click(right: Boolean): Int {
        if (!ready) return -19
        if (!right && leftButtonDown) return 0
        val down = UinputNative.button(right, true)
        if (down == 0) SystemClock.sleep(40)
        val up = UinputNative.button(right, false)
        return finishWrite(if (down != 0) down else up)
    }

    @Synchronized
    override fun setLeftButtonDown(down: Boolean): Int {
        if (!ready) return -19
        if (leftButtonDown == down) return 0
        val result = UinputNative.button(false, down)
        if (result == 0) leftButtonDown = down
        return finishWrite(result)
    }

    private fun finishWrite(result: Int): Int {
        if (result != 0) stopMouse()
        return result
    }

    @Synchronized
    override fun associateDisplay(displayId: Int): String {
        if (!ready || displayId <= 0) return "缺少虚拟鼠标或外屏 ID"
        this.displayId = displayId
        val permission = "android.permission.ASSOCIATE_INPUT_DEVICE_TO_DISPLAY"
        if (context.checkPermission(permission, Process.myPid(), Process.myUid()) != PackageManager.PERMISSION_GRANTED) {
            return "当前 Shizuku UID 没有输入设备关联权限，沿用 DeX 路由"
        }
        return runCatching {
            clearAssociation()
            val displayManager = Class.forName("android.hardware.display.DisplayManagerGlobal")
            val displayInfo = displayManager.getMethod("getDisplayInfo", Int::class.javaPrimitiveType)
                .invoke(displayManager.getMethod("getInstance").invoke(null), displayId)
                ?: error("显示器已断开")
            val uniqueId = displayInfo.javaClass.getField("uniqueId").get(displayInfo) as String
            check(uniqueId.isNotBlank())
            val inputManager = context.getSystemService(InputManager::class.java)
            InputManager::class.java.getMethod("addUniqueIdAssociationByPort", String::class.java, String::class.java)
                .invoke(inputManager, inputPort, uniqueId)
            associated = true
            "系统已接受虚拟鼠标端口与外屏的关联请求"
        }.getOrElse { "外屏关联失败 · ${(it as? InvocationTargetException)?.targetException ?: it}" }
    }

    private val inputPort: String get() = "dextouchpro:${Process.myPid()}"

    private fun clearAssociation() {
        if (!associated) return
        val inputManager = context.getSystemService(InputManager::class.java)
        InputManager::class.java.getMethod("removeUniqueIdAssociationByPort", String::class.java)
            .invoke(inputManager, inputPort)
        associated = false
    }

    @Synchronized
    override fun stopMouse() {
        pad?.stopped = true
        pad = null
        if (ready) {
            if (leftButtonDown) UinputNative.button(false, false)
            UinputNative.closeMouse()
        }
        leftButtonDown = false
        ready = false
        displayId = -1
        runCatching { clearAssociation() }.onFailure { Log.w("DeXTouchPro", "Failed to remove display association", it) }
    }

    override fun destroy() {
        stopMouse()
        exitProcess(0)
    }
}
