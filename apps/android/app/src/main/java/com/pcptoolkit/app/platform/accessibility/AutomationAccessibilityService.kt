/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without
 * even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along with this program. If
 * not, see <https://www.gnu.org/licenses/>.
 *
 * @file AutomationAccessibilityService.kt
 * @brief 自动化无障碍服务。
 *
 * 该代码文件提供结构化屏幕截图、单击、滑动和显示状态读取等自动化基础能力。
 */
package com.pcptoolkit.app.platform.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.SystemClock
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import java.util.Collections
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * @brief 为脚本提供截图、单击和滑动能力的无障碍服务。
 */
class AutomationAccessibilityService : AccessibilityService() {

    @Volatile
    private var destroyed = false

    private val pendingSlots =
        Collections.synchronizedSet(mutableSetOf<CaptureSlot>())

    /**
     * @brief 服务创建时重置生命周期标记。
     */
    override fun onCreate() {
        super.onCreate()
        destroyed = false
    }

    /**
     * @brief 记录无障碍服务连接状态。
     */
    override fun onServiceConnected() {
        destroyed = false
        instance = this
    }

    /**
     * @brief 忽略无障碍事件。
     */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    /**
     * @brief 处理服务中断回调。
     */
    override fun onInterrupt() = Unit

    /**
     * @brief 清理无障碍服务连接状态并取消在途截图槽。
     */
    override fun onDestroy() {
        destroyed = true
        if (instance === this) instance = null
        val snapshot = synchronized(pendingSlots) {
            pendingSlots.toList().also { pendingSlots.clear() }
        }
        for (slot in snapshot) slot.cancel()
        super.onDestroy()
    }

    /**
     * @brief 读取当前默认显示的尺寸与旋转方向。
     */
    private data class DisplayState(val width: Int, val height: Int, val rotation: Int)

    private fun readDisplayState(): DisplayState {
        val manager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val width: Int
        val height: Int
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = manager.currentWindowMetrics.bounds
            width = bounds.width()
            height = bounds.height()
        } else {
            val metrics = resources.displayMetrics
            width = metrics.widthPixels
            height = metrics.heightPixels
        }
        val displays =
            getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val rotation = displays.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: 0
        return DisplayState(width, height, rotation)
    }

    /**
     * @brief 结构化同步等待一次屏幕截图。
     * @param timeoutMillis 最长等待毫秒数。
     * @return 截图结果；成功时 bitmap 所有权交给调用者。
     */
    fun screenshotBlocking(timeoutMillis: Long = 2_000L): CaptureResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return CaptureResult(
                status = CaptureStatus.FAILED,
                message = "screenshot requires Android 11+"
            )
        }
        if (destroyed) {
            return CaptureResult(
                status = CaptureStatus.SERVICE_UNAVAILABLE,
                message = "accessibility service destroyed"
            )
        }
        val start = SystemClock.elapsedRealtime()
        val maxTime = Long.MAX_VALUE
        val positiveTimeout = timeoutMillis.coerceAtLeast(0L)
        val deadline =
            if (positiveTimeout > maxTime - start) maxTime else start + positiveTimeout
        var attempts = 0
        while (true) {
            val remaining = deadline - SystemClock.elapsedRealtime()
            if (remaining <= 0) {
                return CaptureResult(
                    status = CaptureStatus.TIMEOUT,
                    requestTimeMillis = start,
                    completeTimeMillis = SystemClock.elapsedRealtime()
                )
            }
            val before = runCatching { readDisplayState() }.getOrElse {
                return CaptureResult(
                    status = CaptureStatus.FAILED,
                    requestTimeMillis = start,
                    completeTimeMillis = SystemClock.elapsedRealtime(),
                    message = "read display state failed: ${it.message ?: it.javaClass.simpleName}"
                )
            }
            val slot = CaptureSlot()
            pendingSlots.add(slot)
            val requestStart = SystemClock.elapsedRealtime()
            val requested = runCatching {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    captureExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            var bitmap: Bitmap? = null
                            var failureMessage: String? = null
                            val buffer = screenshot.hardwareBuffer
                            try {
                                val wrapped =
                                    Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                                if (wrapped == null) {
                                    failureMessage = "wrapHardwareBuffer returned null"
                                } else {
                                    val copy = wrapped.copy(Bitmap.Config.ARGB_8888, false)
                                    if (copy == null) {
                                        failureMessage = "bitmap copy returned null"
                                    } else {
                                        bitmap = copy
                                    }
                                }
                            } catch (error: Throwable) {
                                failureMessage =
                                    "${error.javaClass.simpleName}: ${error.message ?: ""}"
                            } finally {
                                runCatching { buffer.close() }
                            }
                            val completeTime = SystemClock.elapsedRealtime()
                            val value = if (bitmap != null) {
                                CaptureResult(
                                    status = CaptureStatus.SUCCESS,
                                    bitmap = bitmap,
                                    frameTimestamp = screenshot.timestamp,
                                    requestTimeMillis = requestStart,
                                    completeTimeMillis = completeTime,
                                    rotation = before.rotation,
                                    displayWidth = before.width,
                                    displayHeight = before.height,
                                    bitmapWidth = bitmap!!.width,
                                    bitmapHeight = bitmap!!.height
                                )
                            } else {
                                CaptureResult(
                                    status = CaptureStatus.FAILED,
                                    frameTimestamp = screenshot.timestamp,
                                    requestTimeMillis = requestStart,
                                    completeTimeMillis = completeTime,
                                    rotation = before.rotation,
                                    displayWidth = before.width,
                                    displayHeight = before.height,
                                    message = failureMessage ?: "screenshot copy failed"
                                )
                            }
                            slot.complete(value)
                            pendingSlots.remove(slot)
                        }

                        override fun onFailure(errorCode: Int) {
                            val completeTime = SystemClock.elapsedRealtime()
                            slot.complete(
                                CaptureResult(
                                    status = mapErrorCode(errorCode),
                                    errorCode = errorCode,
                                    requestTimeMillis = requestStart,
                                    completeTimeMillis = completeTime,
                                    rotation = before.rotation,
                                    displayWidth = before.width,
                                    displayHeight = before.height,
                                    message = "takeScreenshot failed: ${errorName(errorCode)}"
                                )
                            )
                            pendingSlots.remove(slot)
                        }
                    }
                )
            }
            if (requested.isFailure) {
                pendingSlots.remove(slot)
                val failure = requested.exceptionOrNull()
                slot.complete(
                    CaptureResult(
                        status = CaptureStatus.FAILED,
                        requestTimeMillis = requestStart,
                        completeTimeMillis = SystemClock.elapsedRealtime(),
                        rotation = before.rotation,
                        displayWidth = before.width,
                        displayHeight = before.height,
                        message = "takeScreenshot threw: ${failure?.message ?: failure?.javaClass?.simpleName}"
                    )
                )
            }
            var value = try {
                slot.await(remaining)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return CaptureResult(
                    status = CaptureStatus.CANCELLED,
                    requestTimeMillis = requestStart,
                    completeTimeMillis = SystemClock.elapsedRealtime(),
                    message = "interrupted while waiting for screenshot"
                )
            }
            if (value.status == CaptureStatus.SUCCESS && value.bitmap != null) {
                val after = runCatching { readDisplayState() }.getOrNull()
                if (after == null || after.rotation != value.rotation ||
                    after.width != value.displayWidth || after.height != value.displayHeight
                ) {
                    runCatching { value.bitmap.recycle() }
                    value = value.copy(
                        status = CaptureStatus.INVALID_FRAME,
                        bitmap = null,
                        message = "display geometry changed during capture"
                    )
                }
            }
            if (value.status == CaptureStatus.INVALID_FRAME && attempts < 2 &&
                deadline - SystemClock.elapsedRealtime() > 0
            ) {
                attempts++
                continue
            }
            return value
        }
    }

    /**
     * @brief 映射系统截图错误码；未知码原样保存在 errorCode 中。
     */
    private fun mapErrorCode(errorCode: Int): CaptureStatus = when (errorCode) {
        AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT ->
            CaptureStatus.RATE_LIMITED
        AccessibilityService.ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS ->
            CaptureStatus.SERVICE_UNAVAILABLE
        AccessibilityService.ERROR_TAKE_SCREENSHOT_INVALID_DISPLAY ->
            CaptureStatus.INVALID_FRAME
        AccessibilityService.ERROR_TAKE_SCREENSHOT_SECURE_WINDOW ->
            CaptureStatus.SECURE_WINDOW
        else -> CaptureStatus.FAILED
    }

    private fun errorName(errorCode: Int): String = when (errorCode) {
        AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR -> "INTERNAL_ERROR"
        AccessibilityService.ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS ->
            "NO_ACCESSIBILITY_ACCESS"
        AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT ->
            "INTERVAL_TIME_SHORT"
        AccessibilityService.ERROR_TAKE_SCREENSHOT_INVALID_DISPLAY -> "INVALID_DISPLAY"
        AccessibilityService.ERROR_TAKE_SCREENSHOT_INVALID_WINDOW -> "INVALID_WINDOW"
        AccessibilityService.ERROR_TAKE_SCREENSHOT_SECURE_WINDOW -> "SECURE_WINDOW"
        else -> "UNKNOWN($errorCode)"
    }

    /**
     * @brief 同步执行一次单击手势。
     * @param x 显示触控像素横坐标。
     * @param y 显示触控像素纵坐标。
     * @param timeoutMillis 最长等待毫秒数。
     */
    fun tapBlocking(
        x: Float,
        y: Float,
        durationMillis: Long = 50L,
        timeoutMillis: Long = 2_000L
    ): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(
            path,
            0L,
            durationMillis.coerceAtLeast(1L)
        )
        return dispatchBlocking(
            GestureDescription.Builder().addStroke(stroke).build(),
            timeoutMillis
        )
    }

    /**
     * @brief 同步执行一次滑动手势。
     * @param x1 起点显示触控像素横坐标。
     * @param y1 起点显示触控像素纵坐标。
     * @param x2 终点显示触控像素横坐标。
     * @param y2 终点显示触控像素纵坐标。
     * @param durationMillis 滑动持续时间，单位为毫秒。
     * @param timeoutMillis 最长等待毫秒数。
     */
    fun swipeBlocking(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMillis: Long,
        timeoutMillis: Long = 3_000L
    ): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(
            path,
            0L,
            durationMillis.coerceAtLeast(1L)
        )
        return dispatchBlocking(
            GestureDescription.Builder().addStroke(stroke).build(),
            timeoutMillis.coerceAtLeast(durationMillis + 1_000L)
        )
    }

    /**
     * @brief 同步等待手势分发完成；超时不重试（手势可能已经发生）。
     */
    private fun dispatchBlocking(
        gesture: GestureDescription,
        timeoutMillis: Long
    ): Boolean {
        val latch = CountDownLatch(1)
        val completed = AtomicBoolean(false)
        val dispatched = runCatching {
            dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        completed.set(true)
                        latch.countDown()
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        latch.countDown()
                    }
                },
                null
            )
        }.getOrDefault(false)
        if (!dispatched) return false
        return try {
            val finished = latch.await(
                timeoutMillis.coerceAtLeast(0L),
                TimeUnit.MILLISECONDS
            )
            finished && completed.get()
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
    }

    companion object {
        @Volatile
        var instance: AutomationAccessibilityService? = null
            private set

        /**
         * @brief 专用截图回调/复制线程，避免主线程阻塞时回调等待自身。
         */
        private val captureExecutor: ExecutorService =
            Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "pcp-capture").apply { isDaemon = true }
            }

        /**
         * @brief 判断无障碍服务是否已经连接。
         */
        fun isConnected(): Boolean = instance != null
    }
}
