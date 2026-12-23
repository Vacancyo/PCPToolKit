/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * @file AndroidScriptHost.kt
 * @brief 悬浮窗脚本宿主：系统操作、截图帧缓存、图像匹配编排与会话生命周期。
 */
package com.pcptoolkit.app.platform.overlay

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.Choreographer
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.pcptoolkit.app.BuildConfig
import com.pcptoolkit.app.MainActivity
import com.pcptoolkit.app.R
import com.pcptoolkit.app.feature.script.MatchResult
import com.pcptoolkit.app.feature.script.ScriptEngine
import com.pcptoolkit.app.feature.script.ScriptEntry
import com.pcptoolkit.app.feature.script.ScriptException
import com.pcptoolkit.app.feature.script.ScriptHost
import com.pcptoolkit.app.feature.script.ScaleCacheKey
import com.pcptoolkit.app.feature.script.ScalePreferenceCache
import com.pcptoolkit.app.feature.script.ScaleSearchOutcome
import com.pcptoolkit.app.feature.script.FrameGeometry
import com.pcptoolkit.app.feature.script.IntRect
import com.pcptoolkit.app.feature.script.MultiScaleOutcome
import com.pcptoolkit.app.feature.script.VisionStatusCode
import com.pcptoolkit.app.feature.script.baseScaleFor
import com.pcptoolkit.app.feature.script.calibratedContentRectOf
import com.pcptoolkit.app.feature.script.candidateSizes
import com.pcptoolkit.app.feature.script.defaultContentRectOf
import com.pcptoolkit.app.feature.script.mergeCrossScaleMatches
import com.pcptoolkit.app.feature.script.parseMultiScaleResult
import com.pcptoolkit.app.feature.script.pickBestScaleMatch
import com.pcptoolkit.app.feature.script.roiOf
import java.io.File
import top.niunaijun.blackbox.core.env.BEnvironment
import com.pcptoolkit.app.feature.sandbox.SandboxRepository
import com.pcptoolkit.app.feature.sandbox.SandboxFileArea
import com.pcptoolkit.app.feature.sandbox.SandboxFileRepository
import com.pcptoolkit.app.core.file.isContained
import com.pcptoolkit.app.feature.script.ScriptStore
import com.pcptoolkit.app.feature.script.ScriptVision
import com.pcptoolkit.app.platform.accessibility.AutomationAccessibilityService
import top.niunaijun.blackbox.BlackBoxCore
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import com.pcptoolkit.app.platform.accessibility.CaptureResult
import com.pcptoolkit.app.platform.accessibility.CaptureStatus

/**
 * @brief 一帧完整截图快照，可被同一几何下的不同模板请求共享。
 */
internal data class FrameSnapshot(
    val pixels: IntArray,
    val width: Int,
    val height: Int,
    val geometry: FrameGeometry,
    val capturedAtMillis: Long,
    val usedBy: MutableSet<Long>
)

/**
 * @brief 一次视觉 fetch 的内部结果。
 */
private data class FindOutcome(
    val status: Int,
    val normalized: DoubleArray,
    val message: String = ""
)

internal const val SCREENSHOT_MIN_INTERVAL_MS = 350L
internal const val FRAME_MAX_AGE_MS = 180L
internal const val MAX_MATCH_RESULTS = 64

internal class AndroidScriptHost(private val owner: FloatingWindowService) : ScriptHost {
        @Volatile
        private var session = ScriptVision.createSession()
        private var lastMatchLogAt = 0L

        fun cancelVision() {
            val current = session
            if (current > 0L) runCatching { ScriptVision.cancelSession(current) }
        }

        fun release() {
            val current = session
            session = 0L
            if (current > 0L) runCatching { ScriptVision.releaseSession(current) }
        }

        override val isCancelled: Boolean
            get() = owner.cancelRequested

        override fun nowMillis(): Long = SystemClock.elapsedRealtime()

        override fun log(message: String) {
            owner.postStatus(message)
        }

        override fun sleep(milliseconds: Long) {
            if (milliseconds <= 0L) return
            try {
                Thread.sleep(milliseconds)
            } catch (_: InterruptedException) {
                owner.cancelRequested = true
                Thread.currentThread().interrupt()
            }
        }

        override fun tap(x: Double, y: Double) {
            val service = AutomationAccessibilityService.instance
                ?: throw IllegalStateException("无障碍服务未连接")
            owner.invalidateFrame()
            val geometry = owner.currentGeometry()
            val (displayX, displayY) = geometry.contentToDisplay(x, y)
            val ok = service.tapBlocking(displayX, displayY)
            owner.invalidateFrame()
            if (!ok) throw IllegalStateException("点击失败")
        }

        override fun swipe(
            x1: Double,
            y1: Double,
            x2: Double,
            y2: Double,
            durationMillis: Long
        ) {
            val service = AutomationAccessibilityService.instance
                ?: throw IllegalStateException("无障碍服务未连接")
            owner.invalidateFrame()
            val geometry = owner.currentGeometry()
            val (displayX1, displayY1) = geometry.contentToDisplay(x1, y1)
            val (displayX2, displayY2) = geometry.contentToDisplay(x2, y2)
            val ok = service.swipeBlocking(
                displayX1,
                displayY1,
                displayX2,
                displayY2,
                durationMillis
            )
            owner.invalidateFrame()
            if (!ok) throw IllegalStateException("滑动失败")
        }

        /**
         * @brief 把脚本路径映射到沙箱目录中的文件。
         * @param path 以斜杠开头的沙箱路径。
         * @return 目标文件，路径非法时返回空。
         */
        private fun sandboxFile(path: String): File? {
            val packageName = runCatching {
                SandboxRepository.getInstalledApp()?.packageName
            }.getOrNull() ?: return null
            val roots = listOf(
                "/data/app" to SandboxFileArea.APK,
                "/data/user/0" to SandboxFileArea.DATA,
                "/storage/emulated/0" to SandboxFileArea.EXTERNAL
            )
            for ((prefix, area) in roots) {
                if (path != prefix && !path.startsWith("$prefix/")) continue
                val relative = path.removePrefix(prefix).trimStart('/')
                val directory = runCatching {
                    SandboxFileRepository.rootDirectory(packageName, area).canonicalFile
                }.getOrNull() ?: return null
                val target = runCatching { File(directory, relative).canonicalFile }
                    .getOrNull() ?: return null
                return if (isContained(directory, target, allowRoot = true)) target else null
            }
            return null
        }

        override fun setSpeed(speed: Double) {
            owner.setGameSpeed(speed.toFloat())
        }

        override fun writeTextFile(path: String, text: String) {
            val target = sandboxFile(path) ?: return
            runCatching {
                target.parentFile?.mkdirs()
                target.writeText(text, Charsets.UTF_8)
            }
        }

        override fun makeFolder(path: String) {
            val target = sandboxFile(path) ?: return
            runCatching { target.mkdirs() }
        }

        override fun removePath(path: String, folder: Boolean) {
            val target = sandboxFile(path) ?: return
            runCatching {
                if (folder) target.deleteRecursively() else if (target.isFile) target.delete()
            }
        }

        /**
         * @brief 合并多个尺度的命中并更新尺度偏好缓存。
         */
        private fun updateScalePreference(
            scaleKey: ScaleCacheKey,
            parsed: MultiScaleOutcome,
            templateWidth: Int,
            base: Double,
            threshold: Double,
            triedCached: Double?
        ) {
            var winner: ScaleSearchOutcome? = null
            var winnerScore = -2.0
            for (scale in parsed.scales) {
                var bestInScale = -2.0
                var offset = 0
                while (offset + 5 <= scale.matches.size) {
                    bestInScale = max(bestInScale, scale.matches[offset + 4])
                    offset += 5
                }
                if (bestInScale > winnerScore) {
                    winnerScore = bestInScale
                    winner = scale
                }
            }
            if (winner == null || winnerScore < threshold || templateWidth <= 0) {
                owner.scaleCache.recordCompleteMiss(scaleKey, triedCached)
                return
            }
            val winnerScale = winner.width.toDouble() / templateWidth.toDouble()
            val tolerance = 0.5 / templateWidth.toDouble() + 1e-6
            val runnerUp = parsed.scales
                .filter { it !== winner }
                .maxOfOrNull { owner.scaleActualBest(it) } ?: -2.0
            val ambiguous = runnerUp > -2.0 && winnerScore - runnerUp < 0.02
            val isBase = abs(winnerScale - base) <= tolerance
            val cachedMismatch = triedCached != null && abs(winnerScale - triedCached) > tolerance
            when {
                cachedMismatch && !ambiguous -> owner.scaleCache.store(scaleKey, winnerScale)
                cachedMismatch && ambiguous -> {
                    owner.scaleCache.recordCompleteMiss(scaleKey, triedCached)
                    if (isBase) owner.scaleCache.store(scaleKey, winnerScale)
                }
                !ambiguous || isBase -> owner.scaleCache.store(scaleKey, winnerScale)
            }
        }

        /**
         * @brief 截取画面并执行一次或多次模板匹配。
         */
        private fun findMatches(
            templateText: String,
            color: Boolean,
            left: Double,
            top: Double,
            right: Double,
            bottom: Double,
            threshold: Double,
            findAll: Boolean,
            budgetMillis: Long,
            requestId: Long
        ): FindOutcome {
            val requestStart = nowMillis()
            val deadline = owner.deadlineFor(requestStart, max(0L, budgetMillis))
            var templateWidth = 0
            var templateHeight = 0
            var referenceHeight = 0
            var frame: FrameSnapshot? = null
            var candidates: List<Pair<Int, Int>> = emptyList()
            var cachedScale: Double? = null
            var triedCachedScale: Double? = null

            fun finish(
                status: Int,
                normalized: DoubleArray = DoubleArray(0),
                message: String = ""
            ): FindOutcome {
                val end = nowMillis()
                val label = owner.templateLabel(templateText)
                if (status == VisionStatusCode.FOUND) {
                    val count = max(1, normalized.size / 5)
                    val score = if (normalized.size >= 5) normalized[4] else 0.0
                    owner.postStatus(
                        String.format(
                            Locale.US,
                            "识别 %s：命中 %d 个，最高 score=%.3f",
                            label,
                            count,
                            score
                        )
                    )
                    lastMatchLogAt = end
                } else if (end - lastMatchLogAt >= 500L) {
                    val suffix = if (message.isNotEmpty()) "（$message）" else ""
                    owner.postStatus("识别 $label：${VisionStatusCode.name(status)}$suffix")
                    lastMatchLogAt = end
                }
                return FindOutcome(status, normalized, message)
            }

            val templateInfo = ScriptVision.templateInfo(templateText)
            if (templateInfo == null) {
                return finish(VisionStatusCode.INVALID_TEMPLATE, message = "模板文本无法解码")
            }
            templateWidth = templateInfo.width
            templateHeight = templateInfo.height
            referenceHeight = templateInfo.referenceHeight

            // 1. 获取足够新、几何一致的画面帧（可跨模板共享，但同一视觉请求不复用旧帧）。
            while (frame == null) {
                if (owner.cancelRequested) {
                    return finish(VisionStatusCode.CANCELLED, message = "脚本已取消")
                }
                val leftBudget = owner.remainingUntil(deadline)
                if (leftBudget <= 0L) {
                    return finish(VisionStatusCode.TIMEOUT, message = "时间预算耗尽")
                }
                val now = nowMillis()
                val generation = owner.geometryGeneration.get()
                val cachedFrame = owner.frameSnapshot
                if (cachedFrame != null &&
                    cachedFrame.geometry.generation == generation &&
                    now - cachedFrame.capturedAtMillis in 0L..FRAME_MAX_AGE_MS &&
                    !cachedFrame.usedBy.contains(requestId)
                ) {
                    cachedFrame.usedBy.add(requestId)
                    frame = cachedFrame
                    break
                }
                val waitMillis = synchronized(owner.captureMutex) {
                    (owner.nextCaptureEligibleAt - now).coerceAtLeast(0L)
                }
                if (waitMillis > 0L) {
                    if (!owner.sleepCancellable(min(waitMillis, leftBudget))) {
                        return finish(
                            if (owner.cancelRequested) {
                                VisionStatusCode.CANCELLED
                            } else {
                                VisionStatusCode.TIMEOUT
                            },
                            message = if (owner.cancelRequested) "脚本已取消" else "等待截图时机超时"
                        )
                    }
                    continue
                }
                val captureBudget = owner.remainingUntil(deadline)
                if (captureBudget <= 0L) {
                    return finish(VisionStatusCode.TIMEOUT, message = "截图前时间预算耗尽")
                }
                val (displayWidth, displayHeight) = owner.screenSize()
                val estimateContent = owner.contentRectFor(displayWidth, displayHeight)
                val displayRoi = runCatching {
                    roiOf(estimateContent, left, top, right, bottom)
                }.getOrNull()
                val capture = synchronized(owner.captureMutex) {
                    val attemptAt = nowMillis()
                    val value = owner.captureGameScreen(displayRoi, captureBudget)
                    owner.nextCaptureEligibleAt = max(
                        owner.nextCaptureEligibleAt,
                        attemptAt + SCREENSHOT_MIN_INTERVAL_MS
                    )
                    value
                }
                when (capture.status) {
                    CaptureStatus.SUCCESS -> {
                        val bitmap = capture.bitmap
                        if (bitmap == null) {
                            return finish(VisionStatusCode.INVALID_FRAME, message = "截图为空")
                        }
                        try {
                            val width = bitmap.width
                            val height = bitmap.height
                            if (width <= 0 || height <= 0) {
                                return finish(
                                    VisionStatusCode.INVALID_FRAME,
                                    message = "截图尺寸无效"
                                )
                            }
                            val count = width.toLong() * height.toLong()
                            if (count <= 0L || count > Int.MAX_VALUE) {
                                return finish(
                                    VisionStatusCode.INVALID_FRAME,
                                    message = "截图尺寸超出范围"
                                )
                            }
                            val pixels = owner.framePixelsCache
                                ?.takeIf { it.size >= count.toInt() }
                                ?: IntArray(count.toInt()).also { owner.framePixelsCache = it }
                            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
                            val content = owner.contentRectFor(width, height)
                            val frameGeometry = FrameGeometry(
                                screenshotWidth = width,
                                screenshotHeight = height,
                                displayWidth = capture.displayWidth.takeIf { it > 0 } ?: width,
                                displayHeight = capture.displayHeight.takeIf { it > 0 } ?: height,
                                content = content,
                                rotation = capture.rotation,
                                generation = owner.geometryGeneration.get(),
                                contentSource = if (owner.contentCalibration != null) {
                                    "calibrated"
                                } else {
                                    "default-4:3-rule"
                                }
                            )
                            val snapshot = FrameSnapshot(
                                pixels = pixels,
                                width = width,
                                height = height,
                                geometry = frameGeometry,
                                capturedAtMillis = nowMillis(),
                                usedBy = mutableSetOf(requestId)
                            )
                            owner.frameSnapshot = snapshot
                            owner.lastGeometry = frameGeometry
                            synchronized(owner.captureMutex) { owner.captureBackoffMillis = 0L }
                            frame = snapshot
                        } finally {
                            runCatching { bitmap.recycle() }
                        }
                    }
                    CaptureStatus.RATE_LIMITED -> {
                        synchronized(owner.captureMutex) {
                            owner.captureBackoffMillis = if (owner.captureBackoffMillis <= 0L) {
                                SCREENSHOT_MIN_INTERVAL_MS
                            } else {
                                min(owner.captureBackoffMillis * 2L, 2_000L)
                            }
                            owner.nextCaptureEligibleAt = nowMillis() + owner.captureBackoffMillis
                        }
                        if (owner.remainingUntil(deadline) <= 0L) {
                            return finish(
                                VisionStatusCode.RATE_LIMITED,
                                message = "截图限流，预算耗尽"
                            )
                        }
                    }
                    CaptureStatus.TIMEOUT -> return finish(
                        VisionStatusCode.TIMEOUT,
                        message = capture.message.ifEmpty { "截图超时" }
                    )
                    CaptureStatus.CANCELLED -> return finish(
                        VisionStatusCode.CANCELLED,
                        message = capture.message.ifEmpty { "截图已取消" }
                    )
                    CaptureStatus.SERVICE_UNAVAILABLE -> return finish(
                        VisionStatusCode.SERVICE_UNAVAILABLE,
                        message = capture.message.ifEmpty { "无障碍服务不可用" }
                    )
                    CaptureStatus.SECURE_WINDOW -> return finish(
                        VisionStatusCode.SECURE_WINDOW,
                        message = capture.message.ifEmpty { "安全窗口无法截图" }
                    )
                    CaptureStatus.INVALID_FRAME, CaptureStatus.FAILED -> {
                        synchronized(owner.captureMutex) {
                            owner.captureBackoffMillis = if (capture.status == CaptureStatus.FAILED) {
                                if (owner.captureBackoffMillis <= 0L) {
                                    SCREENSHOT_MIN_INTERVAL_MS
                                } else {
                                    min(owner.captureBackoffMillis * 2L, 2_000L)
                                }
                            } else {
                                SCREENSHOT_MIN_INTERVAL_MS
                            }
                            owner.nextCaptureEligibleAt = max(
                                owner.nextCaptureEligibleAt,
                                nowMillis() + owner.captureBackoffMillis
                            )
                        }
                        if (owner.remainingUntil(deadline) <= 0L) {
                            return finish(
                                if (capture.status == CaptureStatus.INVALID_FRAME) {
                                    VisionStatusCode.INVALID_FRAME
                                } else {
                                    VisionStatusCode.CAPTURE_FAILED
                                },
                                message = capture.message.ifEmpty { "截图失败" }
                            )
                        }
                    }
                }
            }
            if (frame == null) {
                return finish(VisionStatusCode.INVALID_FRAME, message = "没有可用帧")
            }
            if (frame.geometry.generation != owner.geometryGeneration.get()) {
                owner.frameSnapshot = null
                return finish(VisionStatusCode.INVALID_FRAME, message = "帧几何已失效")
            }
            val currentFrame = frame
            val frameGeometry = currentFrame.geometry
            val content = frameGeometry.content
            if (currentFrame.pixels.size < currentFrame.width.toLong() * currentFrame.height) {
                return finish(VisionStatusCode.INVALID_FRAME, message = "帧像素缓冲区无效")
            }
            val roiRect = runCatching {
                roiOf(content, left, top, right, bottom)
            }.getOrElse {
                return finish(VisionStatusCode.INVALID_ROI, message = "ROI 非法")
            }
            if (!roiRect.isValid) {
                return finish(VisionStatusCode.INVALID_ROI, message = "ROI 为空")
            }

            // 2. 裁剪 ROI 像素，保留同一帧内的共享转换结果。
            val roiNeeded = roiRect.width.toLong() * roiRect.height.toLong()
            if (roiNeeded <= 0L || roiNeeded > Int.MAX_VALUE) {
                return finish(VisionStatusCode.INVALID_ROI, message = "ROI 尺寸超出范围")
            }
            val roiPixels = owner.roiPixelsCache
                ?.takeIf { it.size >= roiNeeded.toInt() }
                ?: IntArray(roiNeeded.toInt()).also { owner.roiPixelsCache = it }
            for (row in 0 until roiRect.height) {
                System.arraycopy(
                    currentFrame.pixels,
                    (roiRect.top + row) * currentFrame.width + roiRect.left,
                    roiPixels,
                    row * roiRect.width,
                    roiRect.width
                )
            }

            // 3. 候选尺度：缓存优先但始终包含基准、1.0 与偏移候选。
            val base = baseScaleFor(content.height, referenceHeight)
            val scaleKey = ScaleCacheKey(
                templateText = templateText,
                color = color,
                contentWidth = content.width,
                contentHeight = content.height,
                generation = frameGeometry.generation,
                referenceHeight = referenceHeight
            )
            cachedScale = owner.scaleCache.get(scaleKey)
            triedCachedScale = cachedScale
            candidates = candidateSizes(
                templateWidth,
                templateHeight,
                roiRect.width,
                roiRect.height,
                base,
                cachedScale
            )
            if (candidates.isEmpty()) {
                return finish(VisionStatusCode.TEMPLATE_TOO_LARGE, message = "模板尺寸大于搜索区域")
            }
            val flatSizes = IntArray(candidates.size * 2)
            for (index in candidates.indices) {
                flatSizes[index * 2] = candidates[index].first
                flatSizes[index * 2 + 1] = candidates[index].second
            }
            val searchBudget = owner.remainingUntil(deadline)
            if (searchBudget <= 0L) {
                return finish(VisionStatusCode.TIMEOUT, message = "搜索前时间预算耗尽")
            }
            val rawResult = runCatching {
                ScriptVision.searchMulti(
                    templateText,
                    color,
                    roiPixels,
                    roiRect.width,
                    roiRect.height,
                    flatSizes,
                    threshold,
                    findAll,
                    MAX_MATCH_RESULTS,
                    searchBudget,
                    session
                )
            }.getOrNull()
            if (rawResult == null) {
                return finish(VisionStatusCode.NATIVE_ERROR, message = "原生搜索返回空")
            }
            val parsed = parseMultiScaleResult(rawResult)
            if (parsed == null) {
                return finish(VisionStatusCode.NATIVE_ERROR, message = "原生搜索结果格式非法")
            }
            val completedScales = parsed.scales.filter { it.complete }
            val allScalesComplete =
                parsed.scales.isNotEmpty() && parsed.scales.all { it.complete }
            when (parsed.status) {
                VisionStatusCode.FOUND,
                VisionStatusCode.TIMEOUT,
                VisionStatusCode.SEARCH_INCOMPLETE -> {
                    // 仅接受已完成尺度中的有效命中；未完成的单尺度、取消与过期帧不触发点击。
                    if (completedScales.isNotEmpty()) {
                        if (owner.geometryGeneration.get() != frameGeometry.generation) {
                            owner.frameSnapshot = null
                            return finish(
                                VisionStatusCode.INVALID_FRAME,
                                message = "搜索期间帧几何失效"
                            )
                        }
                    if (findAll) {
                            val completedWithMatches =
                                completedScales.filter { owner.scaleHasMatch(it, threshold) }
                            if (completedWithMatches.isNotEmpty()) {
                                val merged = runCatching {
                                    mergeCrossScaleMatches(
                                        completedWithMatches,
                                        roiRect,
                                        content,
                                        threshold,
                                        MAX_MATCH_RESULTS
                                    )
                                }.getOrElse {
                                    return finish(
                                        VisionStatusCode.NATIVE_ERROR,
                                        message = "结果合并失败"
                                    )
                                }
                                if (merged.isNotEmpty()) {
                                    updateScalePreference(
                                        scaleKey,
                                        parsed,
                                        templateWidth,
                                        base,
                                        threshold,
                                        triedCachedScale
                                    )
                                    return finish(VisionStatusCode.FOUND, merged)
                                }
                            }
                        } else {
                            val selected = runCatching {
                                pickBestScaleMatch(
                                    completedScales,
                                    roiRect,
                                    content,
                                    threshold
                                )
                            }.getOrElse {
                                return finish(
                                    VisionStatusCode.NATIVE_ERROR,
                                    message = "结果归一化失败"
                                )
                            }
                            if (selected != null) {
                                updateScalePreference(
                                    scaleKey,
                                    parsed,
                                    templateWidth,
                                    base,
                                    threshold,
                                    triedCachedScale
                                )
                                return finish(VisionStatusCode.FOUND, selected)
                            }
                        }
                    }
                    when (parsed.status) {
                        VisionStatusCode.FOUND -> {
                            if (allScalesComplete) {
                                owner.scaleCache.recordCompleteMiss(scaleKey, triedCachedScale)
                                return finish(
                                    VisionStatusCode.BELOW_THRESHOLD,
                                    message = "未命中（已完成全部候选尺度）"
                                )
                            }
                            return finish(
                                VisionStatusCode.SEARCH_INCOMPLETE,
                                message = "搜索未包含完整命中"
                            )
                        }
                        VisionStatusCode.TIMEOUT -> {
                            return finish(
                                VisionStatusCode.TIMEOUT,
                                message = "搜索超时（未完成尺度不作命中）"
                            )
                        }
                        else -> {
                            return finish(
                                VisionStatusCode.SEARCH_INCOMPLETE,
                                message = "搜索未完成（未完成尺度不作命中）"
                            )
                        }
                    }
                }
                VisionStatusCode.CANCELLED -> return finish(
                    VisionStatusCode.CANCELLED,
                    message = "搜索已取消"
                )
                VisionStatusCode.INVALID_TEMPLATE -> return finish(
                    VisionStatusCode.INVALID_TEMPLATE,
                    message = "原生模板校验失败"
                )
                VisionStatusCode.DECODE_FAILED -> return finish(
                    VisionStatusCode.DECODE_FAILED,
                    message = "模板解码失败"
                )
                VisionStatusCode.INVALID_ROI -> return finish(
                    VisionStatusCode.INVALID_ROI,
                    message = "ROI 或参数非法"
                )
                VisionStatusCode.NATIVE_ERROR -> return finish(
                    VisionStatusCode.NATIVE_ERROR,
                    message = "原生匹配异常"
                )
                else -> return finish(
                    VisionStatusCode.NATIVE_ERROR,
                    message = "未知原生状态 ${parsed.status}"
                )
            }
        }

        override fun match(
            templateText: String,
            color: Boolean,
            left: Double,
            top: Double,
            right: Double,
            bottom: Double,
            threshold: Double,
            budgetMillis: Long,
            requestId: Long
        ): MatchResult {
            val outcome = findMatches(
                templateText,
                color,
                left,
                top,
                right,
                bottom,
                threshold,
                false,
                budgetMillis,
                requestId
            )
            if (outcome.status == VisionStatusCode.FOUND && outcome.normalized.size >= 5) {
                val values = outcome.normalized
                return MatchResult(
                    true,
                    values[0],
                    values[1],
                    values[2],
                    values[3],
                    values[4],
                    VisionStatusCode.FOUND
                )
            }
            return MatchResult(
                false,
                0.0,
                0.0,
                0.0,
                0.0,
                0.0,
                outcome.status
            )
        }

        override fun matchAll(
            templateText: String,
            color: Boolean,
            left: Double,
            top: Double,
            right: Double,
            bottom: Double,
            threshold: Double,
            budgetMillis: Long,
            requestId: Long
        ): DoubleArray {
            val outcome = findMatches(
                templateText,
                color,
                left,
                top,
                right,
                bottom,
                threshold,
                true,
                budgetMillis,
                requestId
            )
            if (outcome.status == VisionStatusCode.FOUND) return outcome.normalized
            if (VisionStatusCode.isPermanentFailure(outcome.status)) {
                throw ScriptException(
                    "识别失败 ${VisionStatusCode.name(outcome.status)}" +
                        if (outcome.message.isNotEmpty()) "：${outcome.message}" else ""
                )
            }
            return DoubleArray(0)
        }
    }
