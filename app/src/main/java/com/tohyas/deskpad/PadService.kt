package com.tohyas.deskpad

import android.app.*
import android.content.Intent
import android.hardware.display.DisplayManager
import android.os.*
import android.util.Log
import android.view.Display
import android.widget.Toast

class PadService : Service(), DisplayManager.DisplayListener {
    companion object {
        var running = false
            private set
        var status = "外屏原生触摸"
            private set
    }

    private val handler = Handler(Looper.getMainLooper())
    private val owner = Binder()
    private val displays by lazy { getSystemService(DisplayManager::class.java)!! }
    private lateinit var controller: ShizukuMouseController
    private var target = -1
    private var direct = false
    private var started = false
    private var closed = false
    private var active = false
    private val timer = Runnable { if (!active) end("外屏启动超时") }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        controller = ShizukuMouseController(this, ::connected, "externalpad")
        getSystemService(NotificationManager::class.java)!!.createNotificationChannel(
            NotificationChannel("pad", "外屏手势", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun show(message: String) {
        status = message
        val stop = Intent(this, PadService::class.java).setAction("stop")
        val action = PendingIntent.getService(this, 0, stop, PendingIntent.FLAG_IMMUTABLE)
        startForeground(35, Notification.Builder(this, "pad")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("DeX Touch Pro")
            .setContentText(message)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "恢复原生触摸", action).build())
            .build())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop") {
            end("已停止外屏手势")
        } else if (!running && !closed) {
            running = true
            show("正在识别外屏")
            target = intent?.getIntExtra("display", -1) ?: -1
            direct = intent?.getBooleanExtra("direct", false) == true
            displays.registerDisplayListener(this, handler)
            if (validDisplay()) {
                handler.postDelayed(timer, 10000)
                controller.register()
                controller.connect()
            } else end("请只连接一块 DeX 外屏")
        }
        return START_NOT_STICKY
    }

    private fun validDisplay() = target > 0 && displays.displays
        .filter { it.displayId != Display.DEFAULT_DISPLAY }.singleOrNull()?.displayId == target

    private fun connected() {
        if (closed) return
        controller.error?.let { end(it); return }
        val mouse = controller.service
        if (mouse == null) {
            if (started) end("Shizuku 连接中断")
            return
        }
        if (started) return
        started = true
        Thread {
            val result = runCatching { mouse.runPad(target, owner, direct) }.getOrElse { it.toString() }
            handler.post { end(result ?: "已停止外屏手势") }
        }.start()
        handler.postDelayed(::checkReady, 250)
    }

    private fun checkReady() {
        if (closed) return
        if (runCatching { controller.service?.padReady() }.getOrNull() == true) {
            active = true
            show(if (direct) "原生直触增强 · 双指按住 0.8 秒松开右键" else "外屏手势已开启 · 双指轻点右键")
            Toast.makeText(this, status, Toast.LENGTH_SHORT).show()
            Log.i("DeXTouchPro", "External pad ready display=$target")
        } else handler.postDelayed(::checkReady, 250)
    }

    private fun end(message: String) {
        if (closed) return
        closed = true
        status = message
        Log.i("DeXTouchPro", message)
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        stopSelf()
    }

    override fun onDisplayRemoved(id: Int) { if (id == target) end("外屏已断开") }
    override fun onDisplayAdded(id: Int) { if (!validDisplay()) end("显示器配置已变化") }
    override fun onDisplayChanged(id: Int) { if (!validDisplay()) end("外屏已断开") }

    override fun onDestroy() {
        closed = true
        running = false
        handler.removeCallbacksAndMessages(null)
        displays.unregisterDisplayListener(this)
        runCatching { controller.service?.stopMouse() }
        controller.close()
        super.onDestroy()
    }
}
