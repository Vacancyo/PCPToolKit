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
 * @file FloatingWindowService.kt
 * @brief 悬浮窗控制服务。
 *
 * 该代码文件实现悬浮球、控制面板、日志窗口、脚本运行、屏幕捕获和通知管理等交互。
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
import com.pcptoolkit.app.feature.script.VisionDiagnostic
import com.pcptoolkit.app.feature.script.VisionDebugArtifacts
import com.pcptoolkit.app.feature.script.VisionDiagnostics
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

private enum class OverlayPage(val label: String) {
    HOME("主页"),
    SCRIPTS("脚本"),
    SPEED("变速")
}

/**
 * @brief 承载悬浮球、控制面板、日志窗口和脚本运行的悬浮窗服务。
 */
class FloatingWindowService : Service() {
    private lateinit var windowManager: WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var bubble: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panel: View? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var statusView: TextView? = null
    private var scriptGroup: RadioGroup? = null
    private var runButton: Button? = null
    private var stopButton: Button? = null
    private var logButton: TextView? = null
    private var logConsole: View? = null
    private var logText: TextView? = null
    private var logParams: WindowManager.LayoutParams? = null
    private var panelPage = OverlayPage.HOME
    private var gameSpeed = DEFAULT_GAME_SPEED
    private var syncingSpeedInput = false
    private var panelInputFocused = false

    private var scripts: List<ScriptEntry> = emptyList()
    private var selectedScript: ScriptEntry? = null
    private var scriptThread: Thread? = null
    @Volatile
    private var activeHost: AndroidScriptHost? = null
    private val scaleCache = ScalePreferenceCache(128)
    private val geometryGeneration = AtomicLong(0L)
    private val captureRequestGeneration = AtomicLong(0L)
    private val captureMutex = Any()

    @Volatile
    private var lastGeometry: FrameGeometry? = null
    @Volatile
    private var contentCalibration: DoubleArray? = null
    @Volatile
    private var frameSnapshot: FrameSnapshot? = null

    private var framePixelsCache: IntArray? = null
    private var roiPixelsCache: IntArray? = null
    private var lastCaptureAttemptAt = 0L
    private var nextCaptureEligibleAt = 0L
    private var captureBackoffMillis = 0L
    private var lastDiagAppendAt = 0L
    private var nextFrameId = 0L
    private val logLines = mutableListOf<String>()

    @Volatile
    private var cancelRequested = false

    @Volatile
    private var running = false

    /**
     * @brief 初始化悬浮窗服务、通知和界面资源。
     */
    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        gameSpeed = getSharedPreferences(SETTINGS_PREFS, MODE_PRIVATE)
            .getFloat(SPEED_PREF_KEY, DEFAULT_GAME_SPEED)
            .coerceIn(MIN_INPUT_GAME_SPEED, MAX_INPUT_GAME_SPEED)
        loadContentCalibration()
        VisionDiagnostics.enabled = getSharedPreferences(SETTINGS_PREFS, MODE_PRIVATE)
            .getBoolean(VISION_DEBUG_KEY, false)
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, notification(running = false))
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        addBubble()
        active = bubble != null
    }

    /**
     * @brief 处理悬浮窗服务启动命令。
     * @param intent 启动参数。
     * @param flags 启动标志。
     * @param startId 启动标识。
     * @return 服务粘性模式。
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_SCRIPT -> requestStop()
            ACTION_CLOSE -> stopSelf()
            else -> if (Settings.canDrawOverlays(this)) {
                if (bubble == null) addBubble()
            }
        }
        return START_NOT_STICKY
    }

    /**
     * @brief 处理屏幕方向或配置变化。
     * @param newConfig 新的设备配置。
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        invalidateGeometry()
        val (width, height) = screenSize()
        bubble?.let { view ->
            bubbleParams?.let { params ->
                params.x = params.x.coerceIn(0, (width - dp(56)).coerceAtLeast(0))
                params.y = params.y.coerceIn(0, (height - dp(56)).coerceAtLeast(0))
                runCatching { windowManager.updateViewLayout(view, params) }
            }
        }
        if (logConsole != null) {
            removeLogConsole()
            showLogConsole()
        }
        if (panel != null) {
            removePanel()
            showPanel()
        }
    }

    /**
     * @brief 声明悬浮窗服务不支持绑定。
     * @param intent 绑定请求。
     * @return 始终返回空。
     */
    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * @brief 释放悬浮窗、日志窗口和脚本运行资源。
     */
    override fun onDestroy() {
        active = false
        cancelRequested = true
        activeHost?.cancelVision()
        scriptThread?.interrupt()
        invalidateGeometry()
        activeHost?.release()
        activeHost = null
        removePanel()
        removeLogConsole()
        bubble?.let { runCatching { windowManager.removeView(it) } }
        bubble = null
        super.onDestroy()
    }

    /**
     * @brief 创建并显示可拖动悬浮球。
     */
    private fun addBubble() {
        if (bubble != null) return
        val size = dp(56)
        val ball = ImageView(this).apply {
            setImageResource(R.drawable.pcp_logo_dark)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(11), dp(11), dp(11), dp(11))
            imageTintList = ColorStateList.valueOf(BUBBLE_GLYPH_COLOR)
            elevation = dp(8).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(BUBBLE_COLOR)
                setStroke(dp(1), 0x66FFFFFF)
            }
        }
        val metrics = resources.displayMetrics
        val params = WindowManager.LayoutParams(
            size,
            size,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = metrics.widthPixels - dp(76)
            y = dp(150)
        }
        attachDrag(ball, params)
        runCatching {
            windowManager.addView(ball, params)
            bubble = ball
            bubbleParams = params
        }.onFailure { stopSelf() }
    }

    /**
     * @brief 为悬浮球添加拖动和点击行为。
     * @param view 悬浮球视图。
     * @param params 窗口布局参数。
     */
    private fun attachDrag(view: View, params: WindowManager.LayoutParams) {
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                    params.x = startX + dx.toInt()
                    params.y = startY + dy.toInt()
                    runCatching { windowManager.updateViewLayout(view, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) togglePanel()
                    true
                }
                else -> false
            }
        }
    }

    /**
     * @brief 为日志窗口添加拖动行为。
     * @param view 日志窗口视图。
     * @param params 窗口布局参数。
     */
    private fun attachLogDrag(
        handle: View,
        root: View,
        params: WindowManager.LayoutParams
    ) {
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        handle.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val (width, height) = screenSize()
                    params.x = (startX + (event.rawX - downRawX).toInt())
                        .coerceIn(0, (width - params.width).coerceAtLeast(0))
                    params.y = (startY + (event.rawY - downRawY).toInt())
                        .coerceIn(0, (height - params.height).coerceAtLeast(0))
                    runCatching { windowManager.updateViewLayout(root, params) }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
    }

    /**
     * @brief 切换控制面板显示状态。
     */
    private fun togglePanel() {
        if (panel != null) {
            removePanel()
        } else {
            showPanel()
        }
    }

    /**
     * @brief 创建并显示悬浮窗主页及其二级页面。
     */
    private fun showPanel(existingRoot: LinearLayout? = null) {
        val (screenWidth, screenHeight) = screenSize()
        val width = minOf(screenWidth - dp(32), dp(420)).coerceAtLeast(dp(280))
        val panelHeight = minOf(screenHeight - dp(24), dp(420))
            .coerceAtLeast(dp(260))
        val root = existingRoot ?: LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            elevation = dp(12).toFloat()
            background = rounded(0xF7FFFFFF.toInt(), 20)
        }
        root.removeAllViews()
        statusView = null
        scriptGroup = null
        runButton = null
        stopButton = null
        logButton = null

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(
            ImageView(this).apply {
                setImageResource(R.drawable.pcp_logo_dark)
                scaleType = ImageView.ScaleType.FIT_CENTER
            },
            LinearLayout.LayoutParams(dp(30), dp(30))
        )
        header.addView(
            TextView(this).apply {
                text = "PCPToolKit"
                setTextColor(0xFF152338.toInt())
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(8), 0, 0, 0)
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        header.addView(
            TextView(this).apply {
                text = "v${BuildConfig.VERSION_NAME}"
                setTextColor(0xFF748297.toInt())
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding(dp(6), 0, 0, 0)
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        header.addView(
            View(this),
            LinearLayout.LayoutParams(0, 1, 1f)
        )
        header.addView(
            TextView(this).apply {
                text = "×"
                setTextColor(0xFF536174.toInt())
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 22f)
                gravity = Gravity.CENTER
                setPadding(dp(8), 0, 0, dp(6))
                setOnClickListener { removePanel() }
            }
        )
        root.addView(header)
        root.addView(
            View(this).apply { setBackgroundColor(0xFFE5E7EB.toInt()) },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(1)
            ).apply { topMargin = dp(10) }
        )

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        val navigation = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        OverlayPage.entries.forEach { page ->
            val selected = page == panelPage
            navigation.addView(
                TextView(this).apply {
                    text = page.label
                    gravity = Gravity.CENTER
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(if (selected) Color.WHITE else 0xFF536174.toInt())
                    background = rounded(
                        if (selected) 0xFF2563EB.toInt() else 0xFFEFF3F8.toInt(),
                        12
                    )
                    setOnClickListener {
                        if (panelPage != page) {
                            panelPage = page
                            releasePanelInputFocus()
                            mainHandler.post {
                                showPanel(panel as? LinearLayout)
                            }
                        }
                    }
                },
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(44)
                ).apply { bottomMargin = dp(7) }
            )
        }
        body.addView(
            navigation,
            LinearLayout.LayoutParams(dp(82), LinearLayout.LayoutParams.WRAP_CONTENT)
        )

        val pageContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
        }
        when (panelPage) {
            OverlayPage.HOME -> buildHomePage(pageContent)
            OverlayPage.SCRIPTS -> buildScriptsPage(pageContent)
            OverlayPage.SPEED -> buildSpeedPage(pageContent)
        }
        if (panelPage == OverlayPage.SCRIPTS) {
            body.addView(
                pageContent,
                LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    1f
                )
            )
        } else {
            val pageScroll = ScrollView(this).apply {
                addView(pageContent)
                isFillViewport = true
                overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
                isVerticalScrollBarEnabled = true
            }
            body.addView(
                pageScroll,
                LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    1f
                )
            )
        }
        root.addView(
            body,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        val reusePanel = existingRoot != null && panel === existingRoot
        val params = if (reusePanel && panelParams != null) {
            panelParams!!
        } else {
            WindowManager.LayoutParams(
                width,
                panelHeight,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
                screenOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                softInputMode =
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                        WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
            }
        }
        params.width = width
        params.height = panelHeight
        runCatching {
            if (reusePanel) {
                windowManager.updateViewLayout(root, params)
            } else {
                windowManager.addView(root, params)
            }
            panel = root
            panelParams = params
            if (panelPage == OverlayPage.SCRIPTS) {
                refreshScripts()
            }
        }.onFailure {
            statusView?.text = "无法显示悬浮窗"
        }
    }

    /**
     * @brief 构建悬浮窗主页内容。
     */
    private fun buildHomePage(content: LinearLayout) {
        content.addView(
            TextView(this).apply {
                text = "PCPToolKit"
                setTextColor(0xFF152338.toInt())
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 22f)
                typeface = Typeface.DEFAULT_BOLD
            }
        )
        content.addView(
            TextView(this).apply {
                text = "从左侧选择脚本或变速功能。"
                setTextColor(0xFF536174.toInt())
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(0, dp(8), 0, dp(14))
            }
        )
        content.addView(summaryRow("当前脚本", if (running) "运行中" else "未运行"))
        content.addView(summaryRow("当前速度", formatSpeed(gameSpeed) + "x"))
        content.addView(
            Button(this).apply {
                text = "关闭悬浮窗"
                setTextColor(Color.WHITE)
                background = rounded(0xFFB42318.toInt(), 12)
                setOnClickListener { stopSelf() }
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(46)
            ).apply { topMargin = dp(16) }
        )
    }

    /**
     * @brief 构建脚本二级页面。
     */
    private fun buildScriptsPage(content: LinearLayout) {
        statusView = null
        content.addView(
            TextView(this).apply {
                text = "我的脚本"
                setTextColor(0xFF2563EB.toInt())
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, 0, dp(6))
            }
        )

        scriptGroup = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
        }
        val scriptList = ScrollView(this).apply {
            background = rounded(0xFFF5F5F5.toInt(), 16)
            setPadding(dp(6), dp(4), dp(6), dp(4))
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isVerticalScrollBarEnabled = true
            addView(
                scriptGroup,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
        content.addView(
            scriptList,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(120)
            ).apply { bottomMargin = dp(4) }
        )

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, 0)
        }
        val run = Button(this).apply {
            text = "运行脚本"
            setTextColor(Color.WHITE)
            background = rounded(0xFF2563EB.toInt(), 12)
            setOnClickListener { startScript() }
        }
        val stop = Button(this).apply {
            text = "停止"
            setTextColor(0xFF334155.toInt())
            background = rounded(0xFFE7EBF1.toInt(), 12)
            isEnabled = false
            setOnClickListener { requestStop() }
        }
        runButton = run
        stopButton = stop
        run.isEnabled = !running
        stop.isEnabled = running
        actions.addView(run, LinearLayout.LayoutParams(0, dp(46), 1f))
        actions.addView(
            stop,
            LinearLayout.LayoutParams(0, dp(46), 0.65f).apply { marginStart = dp(8) }
        )
        content.addView(actions)

        logButton = TextView(this).apply {
            text = if (logConsole == null) "打开日志" else "关闭日志"
            setTextColor(0xFF2563EB.toInt())
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(6), 0, 0)
            setOnClickListener { toggleLogConsole() }
        }
        content.addView(logButton)
    }

    /**
     * @brief 构建变速二级页面。
     */
    private fun buildSpeedPage(content: LinearLayout) {
        content.addView(
            TextView(this).apply {
                text = "游戏速度"
                setTextColor(0xFF152338.toInt())
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = Typeface.DEFAULT_BOLD
            }
        )
        content.addView(
            TextView(this).apply {
                text = "拖动滑条，或点按倍率输入" +
                    "（${formatSpeed(MIN_INPUT_GAME_SPEED)}x–${formatSpeed(MAX_INPUT_GAME_SPEED)}x）。"
                setTextColor(0xFF536174.toInt())
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(0, dp(6), 0, dp(12))
            }
        )

        val steps = ((MAX_INPUT_GAME_SPEED - MIN_INPUT_GAME_SPEED) /
            GAME_SPEED_STEP).roundToInt()
        val slider = SeekBar(this).apply {
            max = steps
            progress = speedToProgress(gameSpeed, steps)
            setPadding(0, dp(8), 0, 0)
        }

        val range = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        range.addView(
            TextView(this).apply {
                text = formatSpeed(MIN_INPUT_GAME_SPEED) + "x"
                setTextColor(0xFF748297.toInt())
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11f)
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f
                )
            }
        )
        range.addView(
            TextView(this).apply {
                text = formatSpeed(MAX_INPUT_GAME_SPEED) + "x"
                setTextColor(0xFF748297.toInt())
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11f)
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f
                )
            }
        )
        val sliderControls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(slider)
            addView(range)
        }
        content.addView(sliderControls)

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        val speedInput = EditText(this).apply {
            inputType =
                android.text.InputType.TYPE_CLASS_NUMBER or
                    android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            imeOptions = EditorInfo.IME_ACTION_DONE
            setSingleLine(true)
            setSelectAllOnFocus(true)
            setText(formatSpeed(gameSpeed))
            setSelection(text.length)
            setTextColor(0xFF152338.toInt())
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 18f)
            background = rounded(0xFFF1F4F8.toInt(), 12)
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        inputRow.addView(speedInput, LinearLayout.LayoutParams(0, dp(44), 1f))
        inputRow.addView(
            TextView(this).apply {
                text = "x"
                setTextColor(0xFF536174.toInt())
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 18f)
                gravity = Gravity.CENTER
            },
            LinearLayout.LayoutParams(dp(32), dp(44))
        )
        content.addView(inputRow)

        val current = TextView(this).apply {
            text = "当前设置：${formatSpeed(gameSpeed)}x"
            setTextColor(0xFF2563EB.toInt())
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(14), 0, 0)
        }
        content.addView(current)

        fun updateSpeed(value: Float, updateSlider: Boolean) {
            val normalized = value.coerceIn(MIN_INPUT_GAME_SPEED, MAX_INPUT_GAME_SPEED)
            setGameSpeed(normalized)
            current.text = "当前设置：${formatSpeed(normalized)}x"
            syncingSpeedInput = true
            if (updateSlider) {
                slider.progress = speedToProgress(normalized, steps)
            }
            syncingSpeedInput = false
        }

        fun refreshSpeedInput() {
            syncingSpeedInput = true
            speedInput.setText(formatSpeed(gameSpeed))
            speedInput.setSelection(speedInput.text.length)
            syncingSpeedInput = false
        }

        speedInput.setOnClickListener {
            requestPanelInputFocus(speedInput)
        }
        speedInput.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                applyInputText(speedInput, ::updateSpeed)
                releasePanelInputFocus(speedInput)
            }
        }
        speedInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                applyInputText(speedInput, ::updateSpeed)
                speedInput.clearFocus()
                releasePanelInputFocus(speedInput)
                true
            } else {
                false
            }
        }
        speedInput.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                applyInputText(speedInput, ::updateSpeed)
                speedInput.clearFocus()
                releasePanelInputFocus(speedInput)
                true
            } else {
                false
            }
        }
        speedInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(
                s: CharSequence?,
                start: Int,
                count: Int,
                after: Int
            ) = Unit

            override fun onTextChanged(
                s: CharSequence?,
                start: Int,
                before: Int,
                count: Int
            ) = Unit

            override fun afterTextChanged(s: Editable?) {
                if (syncingSpeedInput) return
                val value = s?.toString()?.toFloatOrNull() ?: return
                updateSpeed(value, updateSlider = true)
            }
        })

        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(
                seekBar: SeekBar?,
                progress: Int,
                fromUser: Boolean
            ) {
                if (!fromUser || syncingSpeedInput) return
                updateSpeed(
                    progressToSpeed(progress),
                    updateSlider = false
                )
                refreshSpeedInput()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                if (gameSpeed < MIN_INPUT_GAME_SPEED ||
                    gameSpeed > MAX_INPUT_GAME_SPEED
                ) {
                    seekBar?.let {
                        updateSpeed(
                            progressToSpeed(it.progress),
                            updateSlider = false
                        )
                        refreshSpeedInput()
                    }
                }
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
    }

    /**
     * @brief 创建主页摘要行。
     */
    private fun summaryRow(label: String, value: String): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(7), 0, dp(7))
            addView(
                TextView(this@FloatingWindowService).apply {
                    text = label
                    setTextColor(0xFF536174.toInt())
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            addView(
                TextView(this@FloatingWindowService).apply {
                    text = value
                    setTextColor(0xFF152338.toInt())
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = Typeface.DEFAULT_BOLD
                }
            )
        }
    }

    private fun setGameSpeed(value: Float) {
        gameSpeed = value.coerceIn(MIN_INPUT_GAME_SPEED, MAX_INPUT_GAME_SPEED)
        getSharedPreferences(SETTINGS_PREFS, MODE_PRIVATE)
            .edit()
            .putFloat(SPEED_PREF_KEY, gameSpeed)
            .apply()
        runCatching {
            BlackBoxCore.getBActivityManager().setGameSpeed(gameSpeed)
        }.onFailure { error ->
            android.util.Log.e("FloatingWindowService", "apply game speed failed", error)
        }
    }

    /**
     * @brief 临时允许控制面板获取焦点并显示输入法。
     */
    private fun requestPanelInputFocus(input: EditText) {
        val currentPanel = panel ?: return
        val params = panelParams ?: return
        panelInputFocused = true
        params.flags = params.flags and
            (WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM).inv()
        params.softInputMode =
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
        runCatching { windowManager.updateViewLayout(currentPanel, params) }
        currentPanel.postDelayed({
            input.requestFocus()
            input.postDelayed({
                getSystemService(InputMethodManager::class.java)
                    .showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
            }, 80)
        }, 80)
    }

    /**
     * @brief 结束输入后恢复不抢游戏焦点的悬浮窗状态。
     */
    private fun releasePanelInputFocus(input: EditText? = null) {
        val currentPanel = panel ?: return
        val params = panelParams ?: return
        panelInputFocused = false
        getSystemService(InputMethodManager::class.java)
            .hideSoftInputFromWindow(input?.windowToken ?: currentPanel.windowToken, 0)
        params.flags = (params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) and
            WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM.inv()
        params.softInputMode =
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED
        runCatching { windowManager.updateViewLayout(currentPanel, params) }
    }

    /**
     * @brief 把输入框文本应用到当前速度。
     */
    private fun applyInputText(
        input: EditText,
        updateSpeed: (Float, Boolean) -> Unit
    ) {
        val value = input.text?.toString()?.toFloatOrNull() ?: return
        updateSpeed(value, true)
        syncingSpeedInput = true
        input.setText(formatSpeed(gameSpeed))
        input.setSelection(input.text.length)
        syncingSpeedInput = false
    }

    private fun speedToProgress(speed: Float, steps: Int): Int {
        return ((speed - MIN_INPUT_GAME_SPEED) / GAME_SPEED_STEP)
            .roundToInt()
            .coerceIn(0, steps)
    }

    private fun progressToSpeed(progress: Int): Float {
        return (MIN_INPUT_GAME_SPEED + progress * GAME_SPEED_STEP)
            .coerceIn(MIN_INPUT_GAME_SPEED, MAX_INPUT_GAME_SPEED)
    }

    private fun formatSpeed(speed: Float): String =
        String.format(Locale.ROOT, "%.2f", speed)

    /**
     * @brief 移除脚本控制面板。
     */
    private fun removePanel() {
        releasePanelInputFocus()
        panel?.let { runCatching { windowManager.removeView(it) } }
        panel = null
        panelParams = null
        statusView = null
        scriptGroup = null
        runButton = null
        stopButton = null
        logButton = null
    }

    /**
     * @brief 切换日志窗口显示状态。
     */
    private fun toggleLogConsole() {
        if (logConsole == null) showLogConsole() else removeLogConsole()
    }

    /**
     * @brief 创建并显示日志窗口。
     */
    private fun showLogConsole() {
        if (logConsole != null) {
            updateLogButton()
            return
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(12))
            elevation = dp(10).toFloat()
            background = rounded(0xCC111827.toInt(), 16)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "日志"
            setTextColor(Color.WHITE)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            )
        }
        header.addView(title)
        header.addView(
            TextView(this).apply {
                text = "×"
                setTextColor(0xFFD1D5DB.toInt())
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 20f)
                setPadding(dp(8), 0, 0, dp(4))
                setOnClickListener { removeLogConsole() }
            }
        )
        root.addView(header)

        val text = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            setTextColor(0xFFD1FAE5.toInt())
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, dp(8), 0, 0)
            text = logLines.joinToString("\n")
        }
        val scroll = ScrollView(this).apply {
            addView(text)
        }
        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        val (width, height) = screenSize()
        val landscape = width > height
        val panelWidth = if (landscape) {
            minOf((width * 0.50f).toInt(), dp(560))
        } else {
            (width - dp(24)).coerceAtLeast(dp(200))
        }
        val panelHeight = if (landscape) {
            minOf((height * 0.40f).toInt(), dp(280))
        } else {
            minOf((height * 0.35f).toInt(), dp(280))
        }
        val params = WindowManager.LayoutParams(
            panelWidth,
            panelHeight,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (landscape) {
                (width - panelWidth - dp(12)).coerceAtLeast(0)
            } else {
                dp(12)
            }
            y = (height - panelHeight - dp(12)).coerceAtLeast(0)
        }
        attachLogDrag(title, root, params)
        runCatching {
            windowManager.addView(root, params)
            logConsole = root
            logText = text
            logParams = params
            updateLogButton()
            scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        }
    }

    /**
     * @brief 移除日志窗口。
     */
    private fun removeLogConsole() {
        logConsole?.let { runCatching { windowManager.removeView(it) } }
        logConsole = null
        logText = null
        logParams = null
        updateLogButton()
    }

    /**
     * @brief 更新控制面板中的日志按钮状态。
     */
    private fun updateLogButton() {
        logButton?.text = if (logConsole == null) "打开日志" else "关闭日志"
    }

    /**
     * @brief 向日志窗口追加一行文本。
     * @param message 日志文本。
     */
    private fun appendLog(message: String) {
        val line = message.take(500)
        mainHandler.post {
            logLines += line
            while (logLines.size > 400) logLines.removeAt(0)
            logText?.let { view ->
                view.text = logLines.joinToString("\n")
                val scroll = view.parent as? ScrollView
                scroll?.post { scroll.fullScroll(View.FOCUS_DOWN) }
            }
        }
    }

    /**
     * @brief 重新扫描脚本目录并刷新脚本列表。
     */
    private fun refreshScripts() {
        val group = scriptGroup ?: return
        val previous = selectedScript?.name
        selectedScript = null
        group.removeAllViews()
        val loaded = ScriptStore.list(this)
        if (loaded == null) {
            appendLog("无法读取脚本文件夹")
            return
        }
        scripts = loaded
        if (loaded.isEmpty()) {
            appendLog("文件夹中没有 .pcs 脚本")
            return
        }
        for (script in loaded) {
            val button = RadioButton(this).apply {
                id = View.generateViewId()
                text = script.name
                setTextColor(0xFF1F2937.toInt())
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
                tag = script
            }
            group.addView(
                button,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(36)
                )
            )
            button.setOnCheckedChangeListener { _, checked ->
                if (checked) selectedScript = script
            }
            if (script.name == previous) button.isChecked = true
        }
        if (group.checkedRadioButtonId == -1) {
            val first = group.getChildAt(0) as? RadioButton
            first?.isChecked = true
            selectedScript = loaded.firstOrNull()
        } else {
            val checked = (0 until group.childCount)
                .map { group.getChildAt(it) }
                .filterIsInstance<RadioButton>()
                .firstOrNull { it.id == group.checkedRadioButtonId }
            selectedScript = checked?.tag as? ScriptEntry ?: loaded.firstOrNull()
        }
    }

    /**
     * @brief 在后台线程启动当前选中的脚本。
     */
    private fun startScript() {
        if (running) return
        val script = selectedScript
        if (script == null) {
            postStatus("请选择脚本")
            return
        }
        if (!AutomationAccessibilityService.isConnected()) {
            postStatus("请先开启 PCP 脚本自动化无障碍服务")
            openAccessibilitySettings()
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            postStatus("脚本运行需要 Android 11 或更高版本")
            return
        }
        if (!isLandscape()) {
            postStatus("请先切换到横屏游戏，再运行脚本")
            return
        }
        val source = ScriptStore.read(this, script)
        if (source.isNullOrBlank()) {
            postStatus("脚本内容为空或读取失败")
            return
        }

        cancelRequested = false
        loadContentCalibration()
        VisionDiagnostics.enabled = getSharedPreferences(SETTINGS_PREFS, MODE_PRIVATE)
            .getBoolean(VISION_DEBUG_KEY, false)
        geometryGeneration.incrementAndGet()
        lastGeometry = null
        frameSnapshot = null
        scaleCache.clear()
        framePixelsCache = null
        roiPixelsCache = null
        synchronized(captureMutex) {
            lastCaptureAttemptAt = 0L
            nextCaptureEligibleAt = 0L
            captureBackoffMillis = 0L
        }
        running = true
        runButton?.isEnabled = false
        stopButton?.isEnabled = true
        val (width, height) = screenSize()
        postStatus("正在运行 ${script.name}（${width}x${height}）")
        removePanel()
        updateNotification(running = true)

        scriptThread = Thread({
            var finalMessage = "脚本运行完成"
            val host = AndroidScriptHost()
            activeHost = host
            try {
                ScriptEngine.execute(source, host)
                if (cancelRequested) finalMessage = "脚本已停止"
            } catch (error: ScriptException) {
                finalMessage = if (cancelRequested) "脚本已停止" else (error.message ?: "脚本错误")
            } catch (error: Throwable) {
                finalMessage = "运行失败：${error.message ?: error.javaClass.simpleName}"
            } finally {
                host.release()
                if (activeHost === host) activeHost = null
                running = false
                mainHandler.post {
                    updateNotification(running = false)
                    runButton?.isEnabled = true
                    stopButton?.isEnabled = false
                    statusView?.text = finalMessage
                    appendLog(finalMessage)
                }
            }
        }, "pcp-script").also { it.start() }
    }

    /**
     * @brief 请求停止正在运行的脚本。
     */
    private fun requestStop() {
        if (!running) return
        cancelRequested = true
        activeHost?.cancelVision()
        postStatus("正在停止脚本…")
        scriptThread?.interrupt()
    }

    /**
     * @brief 把脚本状态更新投递到主线程。
     * @param message 状态文本。
     */
    private fun postStatus(message: String) {
        appendLog(message)
        mainHandler.post {
            statusView?.text = message
        }
    }

    /**
     * @brief 打开系统无障碍服务设置页面。
     */
    private fun openAccessibilitySettings() {
        runCatching {
            startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }

    /**
     * @brief 一帧完整截图快照，可被同一几何下的不同模板请求共享。
     */
    private data class FrameSnapshot(
        val frameId: Long,
        val pixels: IntArray,
        val width: Int,
        val height: Int,
        val geometry: FrameGeometry,
        val capturedAtMillis: Long,
        val frameTimestamp: Long,
        val errorCode: Int?,
        val usedBy: MutableSet<Long>
    )

    /**
     * @brief 一次视觉 fetch 的内部结果。
     */
    private data class FindOutcome(
        val status: Int,
        val normalized: DoubleArray,
        val bestScore: Double = 0.0,
        val message: String = ""
    )

    /**
     * @brief 判断两个像素矩形是否相交。
     */
    private fun intersects(a: IntRect, b: IntRect): Boolean =
        a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    /**
     * @brief 按当前屏幕方向截取游戏画面；隐藏与恢复悬浮窗使用请求代号和有界帧同步。
     */
    private fun captureGameScreen(roiDisplay: IntRect?, timeoutMillis: Long): CaptureResult {
        val service = AutomationAccessibilityService.instance ?: return CaptureResult(
            status = CaptureStatus.SERVICE_UNAVAILABLE,
            message = "无障碍服务未连接"
        )
        val start = SystemClock.elapsedRealtime()
        val deadline = if (timeoutMillis > Long.MAX_VALUE - start) {
            Long.MAX_VALUE
        } else {
            start + timeoutMillis.coerceAtLeast(0L)
        }
        fun remaining(): Long {
            val now = SystemClock.elapsedRealtime()
            return if (now >= deadline) 0L else deadline - now
        }
        if (remaining() <= 0L) return CaptureResult(status = CaptureStatus.TIMEOUT)

        val requestGen = captureRequestGeneration.incrementAndGet()
        val ready = CountDownLatch(1)
        val frameReady = CountDownLatch(1)
        val hiddenViews = ArrayList<View>()
        val savedVisibility = ArrayList<Int>()
        var overlayReady = false
        var hideAny = false
        val posted = mainHandler.post {
            try {
                if (captureRequestGeneration.get() != requestGen) return@post
                val views = listOfNotNull(bubble, logConsole)
                for (view in views) {
                    if (!view.isAttachedToWindow || view.visibility != View.VISIBLE) continue
                    val location = IntArray(2)
                    runCatching { view.getLocationOnScreen(location) }
                    val bounds = IntRect(
                        location[0],
                        location[1],
                        location[0] + view.width,
                        location[1] + view.height
                    )
                    if (roiDisplay == null || intersects(bounds, roiDisplay)) {
                        hiddenViews.add(view)
                        savedVisibility.add(view.visibility)
                        view.visibility = View.INVISIBLE
                        hideAny = true
                    }
                }
                if (hideAny && captureRequestGeneration.get() != requestGen) {
                    // 超时/中断后到达的隐藏任务立即恢复，避免窗口保持不可见。
                    for (index in hiddenViews.indices) {
                        hiddenViews[index].visibility = savedVisibility[index]
                    }
                    hiddenViews.clear()
                    savedVisibility.clear()
                    hideAny = false
                }
                if (hideAny) {
                    Choreographer.getInstance().postFrameCallback { frameReady.countDown() }
                } else {
                    frameReady.countDown()
                }
            } catch (_: Throwable) {
                frameReady.countDown()
            } finally {
                ready.countDown()
            }
        }
        if (!posted) {
            return CaptureResult(
                status = CaptureStatus.FAILED,
                message = "无法投递悬浮窗隐藏任务"
            )
        }
        try {
            val readyWait = min(remaining(), 500L)
            if (readyWait <= 0L) return CaptureResult(status = CaptureStatus.TIMEOUT)
            val readyOk = try {
                ready.await(readyWait, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                // 让尚未执行的隐藏任务失效，避免窗口停在不可见状态。
                captureRequestGeneration.incrementAndGet()
                Thread.currentThread().interrupt()
                return CaptureResult(
                    status = CaptureStatus.CANCELLED,
                    message = "等待悬浮窗隐藏时被中断"
                )
            }
            if (!readyOk) {
                // 让迟到的隐藏任务失效，避免窗口停留在不可见状态。
                captureRequestGeneration.incrementAndGet()
                return CaptureResult(
                    status = CaptureStatus.FAILED,
                    message = "悬浮窗隐藏等待超时"
                )
            }
            overlayReady = true
            if (hideAny) {
                val frameWait = min(remaining(), 250L)
                if (frameWait <= 0L) return CaptureResult(status = CaptureStatus.TIMEOUT)
                val frameOk = try {
                    frameReady.await(frameWait, TimeUnit.MILLISECONDS)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return CaptureResult(
                        status = CaptureStatus.CANCELLED,
                        message = "等待隐藏帧同步时被中断"
                    )
                }
                if (!frameOk) {
                    return CaptureResult(
                        status = CaptureStatus.FAILED,
                        message = "悬浮窗隐藏帧同步超时"
                    )
                }
            }
            val left = remaining()
            if (left <= 0L) return CaptureResult(status = CaptureStatus.TIMEOUT)
            return service.screenshotBlocking(left)
        } finally {
            if (overlayReady && hiddenViews.isNotEmpty()) {
                val restore = CountDownLatch(1)
                val ok = mainHandler.post {
                    try {
                        for (index in hiddenViews.indices) {
                            val view = hiddenViews[index]
                            if (view.visibility == View.INVISIBLE) {
                                view.visibility = savedVisibility[index]
                            }
                        }
                    } finally {
                        restore.countDown()
                    }
                }
                if (ok) {
                    try {
                        restore.await(250L, TimeUnit.MILLISECONDS)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                    }
                }
            }
        }
    }

    /**
     * @brief 配置或会话变化后失效所有几何和尺度缓存。
     */
    private fun invalidateGeometry() {
        geometryGeneration.incrementAndGet()
        lastGeometry = null
        frameSnapshot = null
        scaleCache.clear()
    }

    /**
     * @brief 读取可选的手动内容区校准值（settings 中 vision_content_rect="l,t,r,b"）。
     */
    private fun loadContentCalibration() {
        val raw = getSharedPreferences(SETTINGS_PREFS, MODE_PRIVATE)
            .getString(CONTENT_RECT_PREF_KEY, null)
        contentCalibration = raw
            ?.split(',')
            ?.mapNotNull { it.trim().toDoubleOrNull() }
            ?.toDoubleArray()
            ?.takeIf { it.size == 4 }
    }

    /**
     * @brief 计算指定截图尺寸下的内容区：默认沿用旧 4:3 规则，校准存在时优先使用校准。
     */
    private fun contentRectFor(width: Int, height: Int): IntRect =
        calibratedContentRectOf(width, height, contentCalibration)

    /**
     * @brief 获取当前几何；没有有效帧时按显示尺寸构造仅用于触控/估算的几何。
     */
    private fun currentGeometry(): FrameGeometry {
        val generation = geometryGeneration.get()
        val existing = lastGeometry
        if (existing != null && existing.generation == generation) return existing
        val (width, height) = screenSize()
        val content = contentRectFor(width, height)
        return FrameGeometry(
            screenshotWidth = width,
            screenshotHeight = height,
            displayWidth = width,
            displayHeight = height,
            content = content,
            rotation = 0,
            generation = generation,
            contentSource = if (contentCalibration != null) "calibrated-display" else "default-display"
        )
    }

    /**
     * @brief 手势可能改变 UI 后丢弃旧帧。
     */
    private fun invalidateFrame() {
        frameSnapshot = null
    }

    /**
     * @brief 可被停止请求唤醒的休眠。
     */
    private fun sleepCancellable(milliseconds: Long): Boolean {
        if (milliseconds <= 0L) return !cancelRequested
        return try {
            Thread.sleep(milliseconds)
            !cancelRequested
        } catch (_: InterruptedException) {
            cancelRequested = true
            Thread.currentThread().interrupt()
            false
        }
    }

    /**
     * @brief 计算饱和截止时间。
     */
    private fun deadlineFor(start: Long, budgetMillis: Long): Long =
        if (budgetMillis > Long.MAX_VALUE - start) Long.MAX_VALUE else start + budgetMillis

    /**
     * @brief 截止时间剩余毫秒数。
     */
    private fun remainingUntil(deadline: Long): Long {
        val now = SystemClock.elapsedRealtime()
        return if (now >= deadline) 0L else deadline - now
    }

    /**
     * @brief 一次尺度搜索的实际最高分（包含低于阈值的最佳分）。
     */
    private fun scaleActualBest(scale: ScaleSearchOutcome): Double {
        var best = scale.bestScore
        var offset = 0
        while (offset + 5 <= scale.matches.size) {
            best = max(best, scale.matches[offset + 4])
            offset += 5
        }
        return best
    }

    /**
     * @brief 判断一个已完成尺度的结果中是否存在达到阈值的命中。
     */
    private fun scaleHasMatch(scale: ScaleSearchOutcome, threshold: Double): Boolean {
        var offset = 0
        while (offset + 5 <= scale.matches.size) {
            val score = scale.matches[offset + 4]
            if (score.isFinite() && score >= threshold) return true
            offset += 5
        }
        return false
    }

    private inner class AndroidScriptHost : ScriptHost {
        @Volatile
        private var session = ScriptVision.createSession()
        private var lastMatchLogAt = 0L
        private var lastArtifactAt = 0L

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
            get() = cancelRequested

        override fun nowMillis(): Long = SystemClock.elapsedRealtime()

        override fun log(message: String) {
            postStatus(message)
        }

        override fun sleep(milliseconds: Long) {
            if (milliseconds <= 0L) return
            try {
                Thread.sleep(milliseconds)
            } catch (_: InterruptedException) {
                cancelRequested = true
                Thread.currentThread().interrupt()
            }
        }

        override fun tap(x: Double, y: Double) {
            val service = AutomationAccessibilityService.instance
                ?: throw IllegalStateException("无障碍服务未连接")
            invalidateFrame()
            val geometry = currentGeometry()
            val (displayX, displayY) = geometry.contentToDisplay(x, y)
            val ok = service.tapBlocking(displayX, displayY)
            invalidateFrame()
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
            invalidateFrame()
            val geometry = currentGeometry()
            val (displayX1, displayY1) = geometry.contentToDisplay(x1, y1)
            val (displayX2, displayY2) = geometry.contentToDisplay(x2, y2)
            val ok = service.swipeBlocking(
                displayX1,
                displayY1,
                displayX2,
                displayY2,
                durationMillis
            )
            invalidateFrame()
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
                "/data/app" to BEnvironment.getAppDir(packageName),
                "/data/user/0" to BEnvironment.getDataDir(packageName, 0),
                "/storage/emulated/0" to BEnvironment.getExternalDataDir(packageName, 0)
            )
            for ((prefix, root) in roots) {
                if (path != prefix && !path.startsWith("$prefix/")) continue
                val relative = path.removePrefix(prefix).trimStart('/')
                val directory = runCatching { root.canonicalFile }.getOrNull() ?: return null
                val target = runCatching { File(directory, relative).canonicalFile }
                    .getOrNull() ?: return null
                val inside = target.path == directory.path ||
                    target.path.startsWith(directory.path + File.separator)
                return if (inside) target else null
            }
            return null
        }

        override fun setSpeed(speed: Double) {
            setGameSpeed(speed.toFloat())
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
                scaleCache.recordCompleteMiss(scaleKey, triedCached)
                return
            }
            val winnerScale = winner.width.toDouble() / templateWidth.toDouble()
            val tolerance = 0.5 / templateWidth.toDouble() + 1e-6
            val runnerUp = parsed.scales
                .filter { it !== winner }
                .maxOfOrNull { scaleActualBest(it) } ?: -2.0
            val ambiguous = runnerUp > -2.0 && winnerScore - runnerUp < 0.02
            val isBase = abs(winnerScale - base) <= tolerance
            val cachedMismatch = triedCached != null && abs(winnerScale - triedCached) > tolerance
            when {
                cachedMismatch && !ambiguous -> scaleCache.store(scaleKey, winnerScale)
                cachedMismatch && ambiguous -> {
                    scaleCache.recordCompleteMiss(scaleKey, triedCached)
                    if (isBase) scaleCache.store(scaleKey, winnerScale)
                }
                !ambiguous || isBase -> scaleCache.store(scaleKey, winnerScale)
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
            val deadline = deadlineFor(requestStart, max(0L, budgetMillis))
            var templateWidth = 0
            var templateHeight = 0
            var referenceHeight = 0
            var frame: FrameSnapshot? = null
            var frameId = 0L
            var geometry: FrameGeometry? = null
            var roi: IntRect? = null
            var roiPixelsRef: IntArray? = null
            var candidates: List<Pair<Int, Int>> = emptyList()
            var cachedScale: Double? = null
            var triedCachedScale: Double? = null
            var nativeOutcome: MultiScaleOutcome? = null
            var nativeStatus: Int? = null
            var searchScope = "none"
            var allScalesComplete = false
            var strategyComplete = false
            var captureStatusName: String? = null
            var captureErrorCode: Int? = null
            var bestScore = -2.0
            var templateInfoMs = 0L
            var captureMs = 0L
            var captureWaitMs = 0L
            var searchMs = 0L

            fun finish(
                status: Int,
                normalized: DoubleArray = DoubleArray(0),
                message: String = ""
            ): FindOutcome {
                val end = nowMillis()
                val label = templateLabel(templateText)
                val now = end
                if (status == VisionStatusCode.FOUND) {
                    val count = max(1, normalized.size / 5)
                    val score = if (normalized.size >= 5) normalized[4] else bestScore
                    postStatus(
                        String.format(
                            Locale.US,
                            "识别 %s：命中 %d 个，最高 score=%.3f",
                            label,
                            count,
                            score
                        )
                    )
                    lastMatchLogAt = now
                } else if (now - lastMatchLogAt >= 500L) {
                    val suffix = if (message.isNotEmpty()) "（$message）" else ""
                    postStatus("识别 $label：${VisionStatusCode.name(status)}$suffix")
                    lastMatchLogAt = now
                }
                val geo = geometry
                val fields = LinkedHashMap<String, Any?>()
                fields["endTime"] = end
                fields["totalMs"] = end - requestStart
                fields["templateInfoMs"] = templateInfoMs
                fields["captureMs"] = captureMs
                fields["captureWaitMs"] = captureWaitMs
                fields["searchMs"] = searchMs
                fields["nativeStatus"] = nativeStatus?.let { VisionStatusCode.name(it) }
                fields["searchScope"] = searchScope
                fields["allScalesComplete"] = allScalesComplete
                fields["strategyComplete"] = strategyComplete
                fields["frameId"] = frameId
                fields["displaySize"] = geo?.let { listOf(it.displayWidth, it.displayHeight) }
                fields["screenshotSize"] = geo?.let { listOf(it.screenshotWidth, it.screenshotHeight) }
                fields["rotation"] = geo?.rotation
                fields["geometryGeneration"] = geo?.generation ?: geometryGeneration.get()
                fields["content"] = geo?.let {
                    listOf(it.content.left, it.content.top, it.content.width, it.content.height)
                }
                fields["contentSource"] = geo?.contentSource
                fields["roiNormalized"] = listOf(left, top, right, bottom)
                fields["roiPixels"] = roi?.let {
                    listOf(it.left, it.top, it.width, it.height)
                }
                fields["templateSummary"] = templateText.take(8)
                fields["templateFormat"] = templateText.firstOrNull()?.toString() ?: ""
                fields["templateSize"] = listOf(templateWidth, templateHeight)
                fields["referenceHeight"] = referenceHeight
                fields["referenceTrust"] = if (referenceHeight > 0) "provided" else "unknown"
                fields["encodingQuality"] = "unknown"
                fields["color"] = color
                fields["threshold"] = threshold
                fields["cacheHit"] = cachedScale != null
                fields["bestScore"] = if (bestScore <= -1.5) null else bestScore
                fields["candidates"] = candidates.map { "${it.first}x${it.second}" }
                fields["searchComplete"] = strategyComplete
                fields["scales"] = nativeOutcome?.scales?.map { scale ->
                    mapOf(
                        "w" to scale.width,
                        "h" to scale.height,
                        "bestScore" to if (scale.bestScore <= -1.5) null else scale.bestScore,
                        "complete" to scale.complete,
                        "matchCount" to scale.matches.size / 5
                    )
                }
                fields["captureStatus"] = captureStatusName
                fields["captureErrorCode"] = captureErrorCode
                fields["cancelRequested"] = cancelRequested
                fields["timedOut"] = remainingUntil(deadline) <= 0L
                fields["device"] = "${Build.MANUFACTURER} ${Build.MODEL}"
                fields["sdk"] = Build.VERSION.SDK_INT
                val diagnostic = VisionDiagnostic(
                    requestId = requestId,
                    frameId = frameId,
                    timestampMillis = end,
                    status = status,
                    message = message,
                    fields = fields
                )
                if (VisionDiagnostics.enabled && end - lastDiagAppendAt >= 20L) {
                    VisionDiagnostics.append(
                        File(filesDir, VisionDiagnostics.FILE_NAME),
                        diagnostic
                    )
                    lastDiagAppendAt = end
                }
                if (VisionDiagnostics.enabled) {
                    VisionDiagnostics.lastTemplateText = templateText
                    val currentFrame = frame
                    if (currentFrame != null && end - lastArtifactAt >= 500L) {
                        lastArtifactAt = end
                        val contentRect = geo?.content
                        val candidate = if (contentRect != null &&
                            contentRect.isValid && normalized.size >= 5
                        ) {
                            val left = (contentRect.left + normalized[0] * contentRect.width)
                                .roundToInt()
                            val top = (contentRect.top + normalized[1] * contentRect.height)
                                .roundToInt()
                            val width = (normalized[2] * contentRect.width).roundToInt()
                                .coerceAtLeast(1)
                            val height = (normalized[3] * contentRect.height).roundToInt()
                                .coerceAtLeast(1)
                            IntRect(left, top, left + width, top + height)
                        } else {
                            null
                        }
                        VisionDebugArtifacts.save(
                            filesDir,
                            currentFrame.pixels,
                            currentFrame.width,
                            currentFrame.height,
                            roi,
                            roiPixelsRef,
                            templateText,
                            candidate
                        )
                    }
                }
                return FindOutcome(status, normalized, bestScore, message)
            }

            val templateStart = nowMillis()
            val templateSize = runCatching { ScriptVision.templateSize(templateText) }.getOrNull()
            if (templateSize == null || templateSize.size < 2 ||
                templateSize[0] <= 0 || templateSize[1] <= 0
            ) {
                return finish(VisionStatusCode.INVALID_TEMPLATE, message = "模板文本无法解码")
            }
            templateWidth = templateSize[0]
            templateHeight = templateSize[1]
            referenceHeight = runCatching {
                ScriptVision.templateReferenceHeight(templateText)
            }.getOrDefault(0)
            templateInfoMs = nowMillis() - templateStart

            // 1. 获取足够新、几何一致的画面帧（可跨模板共享，但同一视觉请求不复用旧帧）。
            while (frame == null) {
                if (cancelRequested) {
                    return finish(VisionStatusCode.CANCELLED, message = "脚本已取消")
                }
                val leftBudget = remainingUntil(deadline)
                if (leftBudget <= 0L) {
                    return finish(VisionStatusCode.TIMEOUT, message = "时间预算耗尽")
                }
                val now = nowMillis()
                val generation = geometryGeneration.get()
                val cachedFrame = frameSnapshot
                if (cachedFrame != null &&
                    cachedFrame.geometry.generation == generation &&
                    now - cachedFrame.capturedAtMillis in 0L..FRAME_MAX_AGE_MS &&
                    !cachedFrame.usedBy.contains(requestId)
                ) {
                    cachedFrame.usedBy.add(requestId)
                    frame = cachedFrame
                    break
                }
                val waitMillis = synchronized(captureMutex) {
                    (nextCaptureEligibleAt - now).coerceAtLeast(0L)
                }
                if (waitMillis > 0L) {
                    val waitStart = nowMillis()
                    val sleepOk = sleepCancellable(min(waitMillis, leftBudget))
                    captureWaitMs += max(0L, nowMillis() - waitStart)
                    if (!sleepOk) {
                        return finish(
                            if (cancelRequested) {
                                VisionStatusCode.CANCELLED
                            } else {
                                VisionStatusCode.TIMEOUT
                            },
                            message = if (cancelRequested) "脚本已取消" else "等待截图时机超时"
                        )
                    }
                    continue
                }
                val captureBudget = remainingUntil(deadline)
                if (captureBudget <= 0L) {
                    return finish(VisionStatusCode.TIMEOUT, message = "截图前时间预算耗尽")
                }
                val (displayWidth, displayHeight) = screenSize()
                val estimateContent = contentRectFor(displayWidth, displayHeight)
                val displayRoi = runCatching {
                    roiOf(estimateContent, left, top, right, bottom)
                }.getOrNull()
                val captureStart = nowMillis()
                val capture = synchronized(captureMutex) {
                    lastCaptureAttemptAt = nowMillis()
                    val value = captureGameScreen(displayRoi, captureBudget)
                    nextCaptureEligibleAt = max(
                        nextCaptureEligibleAt,
                        lastCaptureAttemptAt + SCREENSHOT_MIN_INTERVAL_MS
                    )
                    value
                }
                captureMs += max(0L, nowMillis() - captureStart)
                captureStatusName = capture.status.name
                captureErrorCode = capture.errorCode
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
                            val pixels = framePixelsCache
                                ?.takeIf { it.size >= count.toInt() }
                                ?: IntArray(count.toInt()).also { framePixelsCache = it }
                            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
                            val content = contentRectFor(width, height)
                            val frameGeometry = FrameGeometry(
                                screenshotWidth = width,
                                screenshotHeight = height,
                                displayWidth = capture.displayWidth.takeIf { it > 0 } ?: width,
                                displayHeight = capture.displayHeight.takeIf { it > 0 } ?: height,
                                content = content,
                                rotation = capture.rotation,
                                generation = geometryGeneration.get(),
                                contentSource = if (contentCalibration != null) {
                                    "calibrated"
                                } else {
                                    "default-4:3-rule"
                                }
                            )
                            val snapshot = FrameSnapshot(
                                frameId = ++nextFrameId,
                                pixels = pixels,
                                width = width,
                                height = height,
                                geometry = frameGeometry,
                                capturedAtMillis = nowMillis(),
                                frameTimestamp = capture.frameTimestamp,
                                errorCode = capture.errorCode,
                                usedBy = mutableSetOf(requestId)
                            )
                            frameSnapshot = snapshot
                            lastGeometry = frameGeometry
                            frameId = snapshot.frameId
                            synchronized(captureMutex) { captureBackoffMillis = 0L }
                            frame = snapshot
                        } finally {
                            runCatching { bitmap.recycle() }
                        }
                    }
                    CaptureStatus.RATE_LIMITED -> {
                        synchronized(captureMutex) {
                            captureBackoffMillis = if (captureBackoffMillis <= 0L) {
                                SCREENSHOT_MIN_INTERVAL_MS
                            } else {
                                min(captureBackoffMillis * 2L, 2_000L)
                            }
                            nextCaptureEligibleAt = nowMillis() + captureBackoffMillis
                        }
                        if (remainingUntil(deadline) <= 0L) {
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
                        synchronized(captureMutex) {
                            captureBackoffMillis = if (capture.status == CaptureStatus.FAILED) {
                                if (captureBackoffMillis <= 0L) {
                                    SCREENSHOT_MIN_INTERVAL_MS
                                } else {
                                    min(captureBackoffMillis * 2L, 2_000L)
                                }
                            } else {
                                SCREENSHOT_MIN_INTERVAL_MS
                            }
                            nextCaptureEligibleAt = max(
                                nextCaptureEligibleAt,
                                nowMillis() + captureBackoffMillis
                            )
                        }
                        if (remainingUntil(deadline) <= 0L) {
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
            if (frame.geometry.generation != geometryGeneration.get()) {
                frameSnapshot = null
                return finish(VisionStatusCode.INVALID_FRAME, message = "帧几何已失效")
            }
            val currentFrame = frame
            val frameGeometry = currentFrame.geometry
            geometry = frameGeometry
            frameId = currentFrame.frameId
            val content = frameGeometry.content
            if (currentFrame.pixels.size < currentFrame.width.toLong() * currentFrame.height) {
                return finish(VisionStatusCode.INVALID_FRAME, message = "帧像素缓冲区无效")
            }
            val roiRect = runCatching {
                roiOf(content, left, top, right, bottom)
            }.getOrElse {
                return finish(VisionStatusCode.INVALID_ROI, message = "ROI 非法")
            }
            roi = roiRect
            if (!roiRect.isValid) {
                return finish(VisionStatusCode.INVALID_ROI, message = "ROI 为空")
            }

            // 2. 裁剪 ROI 像素，保留同一帧内的共享转换结果。
            val roiNeeded = roiRect.width.toLong() * roiRect.height.toLong()
            if (roiNeeded <= 0L || roiNeeded > Int.MAX_VALUE) {
                return finish(VisionStatusCode.INVALID_ROI, message = "ROI 尺寸超出范围")
            }
            val roiPixels = roiPixelsCache
                ?.takeIf { it.size >= roiNeeded.toInt() }
                ?: IntArray(roiNeeded.toInt()).also { roiPixelsCache = it }
            roiPixelsRef = roiPixels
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
            cachedScale = scaleCache.get(scaleKey)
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
            val searchBudget = remainingUntil(deadline)
            if (searchBudget <= 0L) {
                return finish(VisionStatusCode.TIMEOUT, message = "搜索前时间预算耗尽")
            }
            val searchStart = nowMillis()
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
            searchMs += max(0L, nowMillis() - searchStart)
            if (rawResult == null) {
                return finish(VisionStatusCode.NATIVE_ERROR, message = "原生搜索返回空")
            }
            val parsed = parseMultiScaleResult(rawResult)
            if (parsed == null) {
                return finish(VisionStatusCode.NATIVE_ERROR, message = "原生搜索结果格式非法")
            }
            nativeOutcome = parsed
            nativeStatus = parsed.status
            bestScore = parsed.scales.maxOfOrNull { scaleActualBest(it) } ?: -2.0
            val completedScales = parsed.scales.filter { it.complete }
            allScalesComplete = parsed.scales.isNotEmpty() && parsed.scales.all { it.complete }
            searchScope = when {
                allScalesComplete -> "all-scales(${parsed.scales.size}/${parsed.scales.size})"
                completedScales.isNotEmpty() ->
                    "staged(${completedScales.size}/${parsed.scales.size})"
                else -> "none(${parsed.scales.size})"
            }
            when (parsed.status) {
                VisionStatusCode.FOUND,
                VisionStatusCode.TIMEOUT,
                VisionStatusCode.SEARCH_INCOMPLETE -> {
                    // 仅接受已完成尺度中的有效命中；未完成的单尺度、取消与过期帧不触发点击。
                    if (completedScales.isNotEmpty()) {
                        if (geometryGeneration.get() != frameGeometry.generation) {
                            frameSnapshot = null
                            strategyComplete = false
                            searchScope = "stale-frame"
                            return finish(
                                VisionStatusCode.INVALID_FRAME,
                                message = "搜索期间帧几何失效"
                            )
                        }
                    if (findAll) {
                            val completedWithMatches =
                                completedScales.filter { scaleHasMatch(it, threshold) }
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
                                    bestScore = merged[4]
                                    strategyComplete = true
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
                                bestScore = selected[4]
                                strategyComplete = true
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
                                strategyComplete = true
                                scaleCache.recordCompleteMiss(scaleKey, triedCachedScale)
                                return finish(
                                    VisionStatusCode.BELOW_THRESHOLD,
                                    message = "未命中（已完成全部候选尺度）"
                                )
                            }
                            strategyComplete = false
                            return finish(
                                VisionStatusCode.SEARCH_INCOMPLETE,
                                message = "搜索未包含完整命中"
                            )
                        }
                        VisionStatusCode.TIMEOUT -> {
                            strategyComplete = false
                            return finish(
                                VisionStatusCode.TIMEOUT,
                                message = "搜索超时（未完成尺度不作命中）"
                            )
                        }
                        else -> {
                            strategyComplete = false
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
    /**
     * @brief 给状态栏用的模板名。
     * @param text 模板文本。
     * @return 截断后的文本。
     */
    private fun templateLabel(text: String): String =
        if (text.isEmpty()) "模板" else text.take(8) + "…"

    /**
     * @brief 获取当前显示尺寸。
     * @return 显示宽度和高度。
     */
    private fun screenSize(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            return bounds.width() to bounds.height()
        }
        val metrics = resources.displayMetrics
        return metrics.widthPixels to metrics.heightPixels
    }

    /**
     * @brief 判断当前是否为横屏。
     * @return 横屏返回 true。
     */
    private fun isLandscape(): Boolean {
        val (width, height) = screenSize()
        return width > height ||
            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    }

    /**
     * @brief 获取当前系统版本对应的悬浮窗类型。
     * @return 窗口类型。
     */
    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    /**
     * @brief 创建悬浮窗前台服务通知频道。
     */
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.floating_channel),
                NotificationManager.IMPORTANCE_LOW
            )
        )
    }

    /**
     * @brief 创建悬浮窗前台服务通知。
     * @param running 脚本是否正在运行。
     * @return 通知构建器。
     */
    private fun notification(running: Boolean) = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_pcp_launcher_monochrome)
        .setContentTitle(getString(R.string.floating_notification_title))
        .setContentText(
            if (running) "脚本运行中" else getString(R.string.floating_notification_text)
        )
        .setOngoing(true)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                1,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .addAction(
            0,
            "停止脚本",
            PendingIntent.getService(
                this,
                2,
                Intent(this, FloatingWindowService::class.java).setAction(ACTION_STOP_SCRIPT),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .addAction(
            0,
            "关闭悬浮窗",
            PendingIntent.getService(
                this,
                3,
                Intent(this, FloatingWindowService::class.java).setAction(ACTION_CLOSE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .build()

    /**
     * @brief 更新前台服务通知状态。
     * @param running 脚本是否正在运行。
     */
    private fun updateNotification(running: Boolean) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, notification(running))
    }

    /**
     * @brief 把 dp 数值转换为像素。
     * @param value dp 数值。
     * @return 像素数值。
     */
    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).roundToInt()

    /**
     * @brief 创建圆角纯色背景。
     * @param color 背景颜色。
     * @param radiusDp 圆角半径，单位为 dp。
     * @return 圆角背景绘制对象。
     */
    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    companion object {
        private const val SETTINGS_PREFS = "settings"
        private const val SPEED_PREF_KEY = "overlay_game_speed"
        private const val CONTENT_RECT_PREF_KEY = "vision_content_rect"
        private const val VISION_DEBUG_KEY = "vision_debug"
        private const val DEFAULT_GAME_SPEED = 1.0f
        private const val MIN_INPUT_GAME_SPEED = 0.05f
        private const val MAX_INPUT_GAME_SPEED = 10.0f
        private const val GAME_SPEED_STEP = 0.05f
        private const val CHANNEL_ID = "pcp_floating"
        private const val NOTIFICATION_ID = 41
        // Android caps accessibility screenshots at one request per 333 ms.
        private const val SCREENSHOT_MIN_INTERVAL_MS = 350L
        /** 可被不同模板请求共享的新鲜帧最大年龄。 */
        private const val FRAME_MAX_AGE_MS = 180L
        /** match_all 跨尺度合并后的最大结果数。 */
        private const val MAX_MATCH_RESULTS = 64
        private const val ACTION_STOP_SCRIPT = "com.pcptoolkit.app.STOP_SCRIPT"
        private const val ACTION_CLOSE = "com.pcptoolkit.app.CLOSE_FLOATING"

        /** 悬浮球背景色，取自应用图标底色（ic_pcp_launcher_background）。 */
        private val BUBBLE_COLOR = 0xFF4F86C6.toInt()

        /** 悬浮球内的品牌图标色，与应用图标前景的白色一致。 */
        private val BUBBLE_GLYPH_COLOR = 0xFFFFFFFF.toInt()

        @Volatile
        private var active = false

        /**
         * @brief 查询悬浮窗服务当前是否在运行。
         * @return 服务已启动且悬浮球存在时为 true。
         */
        fun isRunning(): Boolean = active

        /**
         * @brief 启动悬浮窗前台服务。
         * @param context 用于启动服务的上下文。
         */
        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, FloatingWindowService::class.java)
            )
        }

        /**
         * @brief 停止悬浮窗服务。
         * @param context 用于停止服务的上下文。
         */
        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingWindowService::class.java))
        }
    }
}
