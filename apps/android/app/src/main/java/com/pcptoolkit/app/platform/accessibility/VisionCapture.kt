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
 * @file VisionCapture.kt
 * @brief 截图结构化结果与并发交接槽。
 */
package com.pcptoolkit.app.platform.accessibility

import android.graphics.Bitmap
import com.pcptoolkit.app.feature.script.VisionStatusCode
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * @brief 截图状态。
 */
enum class CaptureStatus {
    SUCCESS,
    TIMEOUT,
    CANCELLED,
    FAILED,
    RATE_LIMITED,
    SERVICE_UNAVAILABLE,
    SECURE_WINDOW,
    INVALID_FRAME
}

/**
 * @brief 一次截图请求的结构化结果。
 */
data class CaptureResult(
    val status: CaptureStatus,
    val bitmap: Bitmap? = null,
    val errorCode: Int? = null,
    val frameTimestamp: Long = 0L,
    val requestTimeMillis: Long = 0L,
    val completeTimeMillis: Long = 0L,
    val rotation: Int = 0,
    val displayWidth: Int = 0,
    val displayHeight: Int = 0,
    val bitmapWidth: Int = 0,
    val bitmapHeight: Int = 0,
    val message: String = ""
) {
    /**
     * @brief 映射到统一视觉状态码。
     */
    fun visionCode(): Int = when (status) {
        CaptureStatus.SUCCESS -> VisionStatusCode.FOUND
        CaptureStatus.TIMEOUT -> VisionStatusCode.TIMEOUT
        CaptureStatus.CANCELLED -> VisionStatusCode.CANCELLED
        CaptureStatus.RATE_LIMITED -> VisionStatusCode.RATE_LIMITED
        CaptureStatus.SERVICE_UNAVAILABLE -> VisionStatusCode.SERVICE_UNAVAILABLE
        CaptureStatus.SECURE_WINDOW -> VisionStatusCode.SECURE_WINDOW
        CaptureStatus.INVALID_FRAME -> VisionStatusCode.INVALID_FRAME
        CaptureStatus.FAILED -> VisionStatusCode.CAPTURE_FAILED
    }
}

/**
 * @brief 单消费者截图回调交接槽：成功位图交给调用者，失败/迟到位图由生产者回收。
 */
class CaptureSlot {
    private val lock = Any()
    private val done = CountDownLatch(1)
    private var closed = false
    private var result: CaptureResult? = null

    /**
     * @brief 生产者提交结果；关闭或重复提交时立即回收位图。
     */
    fun complete(value: CaptureResult) {
        synchronized(lock) {
            if (closed || result != null) {
                value.bitmap?.recycle()
                return
            }
            result = value
            done.countDown()
        }
    }

    /**
     * @brief 主动取消在途请求。
     */
    fun cancel(status: CaptureStatus = CaptureStatus.CANCELLED) {
        synchronized(lock) {
            if (result != null) return
            result = CaptureResult(status = status)
            done.countDown()
        }
    }

    /**
     * @brief 等待结果，超时/中断时由本槽回收已到达的位图。
     */
    @Throws(InterruptedException::class)
    fun await(timeoutMillis: Long): CaptureResult {
        try {
            val signalled = done.await(
                timeoutMillis.coerceAtLeast(0L),
                TimeUnit.MILLISECONDS
            )
            synchronized(lock) {
                closed = true
                val value = result.also { result = null }
                if (signalled && value != null) return value
                value?.bitmap?.recycle()
                return CaptureResult(status = CaptureStatus.TIMEOUT)
            }
        } catch (error: InterruptedException) {
            synchronized(lock) {
                closed = true
                result?.bitmap?.recycle()
                result = null
            }
            Thread.currentThread().interrupt()
            throw error
        }
    }
}
