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

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import rikka.shizuku.Shizuku

class ShizukuMouseController(context: Context, private val onChange: () -> Unit, channel: String = "mouse") {
    var service: IMouseService? = null
        private set
    var error: String? = null
        private set
    private var bindRequested = false

    private val args = Shizuku.UserServiceArgs(ComponentName(context, MouseService::class.java))
        .processNameSuffix(channel)
        .tag(channel)
        .daemon(false)
        .version(7)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = IMouseService.Stub.asInterface(binder)
            if (service == null) bindRequested = false
            onChange()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            bindRequested = false
            onChange()
        }
    }

    private val binderReceived = Shizuku.OnBinderReceivedListener { onChange() }
    private val binderDead = Shizuku.OnBinderDeadListener {
        unbind()
        onChange()
    }
    private val permissionChanged = Shizuku.OnRequestPermissionResultListener { code, grant ->
        if (code == 1001) {
            if (grant == PackageManager.PERMISSION_GRANTED) connect()
            else {
                error = "Shizuku 授权被拒绝"
                onChange()
            }
        }
    }

    fun register() {
        Shizuku.addRequestPermissionResultListener(permissionChanged)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addBinderReceivedListenerSticky(binderReceived)
    }

    fun connect() {
        error = null
        runCatching {
            when {
                !Shizuku.pingBinder() -> error = "请先启动 Shizuku"
                Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> Shizuku.requestPermission(1001)
                !bindRequested -> {
                    Shizuku.bindUserService(args, connection)
                    bindRequested = true
                }
            }
        }.onFailure { error = it.toString() }
        onChange()
    }

    fun status(): String = error ?: runCatching {
        when {
            service != null -> "Shizuku 已连接 · UID ${Shizuku.getUid()}"
            !Shizuku.pingBinder() -> "Shizuku 未运行"
            bindRequested -> "正在连接 Shizuku 用户服务"
            else -> "Shizuku 已运行 · 点「连接 Shizuku」"
        }
    }.getOrDefault("Shizuku 连接已断开")

    private fun unbind() {
        if (bindRequested) runCatching { Shizuku.unbindUserService(args, connection, true) }
        service = null
        bindRequested = false
    }

    fun close() {
        Shizuku.removeBinderReceivedListener(binderReceived)
        Shizuku.removeBinderDeadListener(binderDead)
        Shizuku.removeRequestPermissionResultListener(permissionChanged)
        unbind()
    }
}
