/*
 * Copyright (C) 2026 VacancyoTP
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package com.pcptoolkit.app

import android.app.Application
import android.content.Context
import android.os.Build
import android.util.Log
import com.pcptoolkit.sandbox.PcpSandboxRuntime

/**
 * PCP 应用入口。所有宿主及虚拟进程均通过统一的沙箱运行时入口初始化。
 */
class PcpApplication : Application() {

    /**
     * 获取进程名。
     */
    private fun getProcessName(context: Context): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Application.getProcessName()
        } else {
            context.packageName
        }
    }

    // 为应用提供 Context，以及准备底层运行环境
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)  // 先执行安卓原本初始化逻辑

        // 进程名输出到日志
        val processName = getProcessName(base)
        Log.i(TAG, "attach process=$processName")

        runCatching {
            PcpSandboxRuntime.attach(this, base)
        }.onFailure { error ->
            Log.e(TAG, "Unable to attach sandbox runtime", error)
        }
    }

    // Application 初始化阶段，进一步初始化应用和服务
    override fun onCreate() {
        super.onCreate()

        runCatching {
            PcpSandboxRuntime.create()
            val processName = getProcessName(this)
            Log.i(TAG, "sandbox initialized process=$processName")
        }.onFailure { error ->
            Log.e(TAG, "Unable to initialize sandbox runtime", error)
        }
    }

    private companion object {
        const val TAG = "PcpApplication"
    }
}
