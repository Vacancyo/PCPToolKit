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
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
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
import kotlin.math.abs
import kotlin.math.roundToInt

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
    private var bubbleRestore: Runnable? = null
    private var logRestore: Runnable? = null
    private var panelPage = OverlayPage.HOME
    private var gameSpeed = DEFAULT_GAME_SPEED
    private var syncingSpeedInput = false
    private var panelInputFocused = false

    private var scripts: List<ScriptEntry> = emptyList()
    private var selectedScript: ScriptEntry? = null
    private var scriptThread: Thread? = null
    private val scaleCache = mutableMapOf<String, Double>()

    @Volatile
    private var lastContentRect: IntArray? = null
    private var screenPixelsCache: IntArray? = null
    private val logLines = mutableListOf<String>()

    @Volatile
    private var gameWidth = 0

    @Volatile
    private var gameHeight = 0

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
        bubbleRestore?.let { mainHandler.removeCallbacks(it) }
        logRestore?.let { mainHandler.removeCallbacks(it) }
        bubbleRestore = null
        logRestore = null
        bubble?.visibility = View.VISIBLE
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
        scriptThread?.interrupt()
        bubbleRestore?.let { mainHandler.removeCallbacks(it) }
        logRestore?.let { mainHandler.removeCallbacks(it) }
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
        gameWidth = 0
        gameHeight = 0
        running = true
        runButton?.isEnabled = false
        stopButton?.isEnabled = true
        val (width, height) = screenSize()
        postStatus("正在运行 ${script.name}（${width}x${height}）")
        removePanel()
        updateNotification(running = true)

        scriptThread = Thread({
            var finalMessage = "脚本运行完成"
            try {
                ScriptEngine.execute(source, AndroidScriptHost())
                if (cancelRequested) finalMessage = "脚本已停止"
            } catch (error: ScriptException) {
                finalMessage = if (cancelRequested) "脚本已停止" else (error.message ?: "脚本错误")
            } catch (error: Throwable) {
                finalMessage = "运行失败：${error.message ?: error.javaClass.simpleName}"
            } finally {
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
     * @brief 按当前屏幕方向截取游戏区域。
     * @param width 目标宽度。
     * @param height 目标高度。
     * @return 截图位图，失败时返回空。
     */
    private fun captureGameScreen(
        left: Int,
        top: Int,
        width: Int,
        height: Int
    ): Bitmap? {
        val service = AutomationAccessibilityService.instance ?: return null
        val hidden = CountDownLatch(1)
        val region = Rect(left, top, left + width, top + height)
        var hideBubble = false
        var hideLog = false
        mainHandler.post {
            val bubbleBounds = bubbleParams?.let {
                Rect(it.x, it.y, it.x + it.width, it.y + it.height)
            }
            hideBubble = bubble != null && bubbleBounds != null &&
                Rect.intersects(region, bubbleBounds)
            val logBounds = logParams?.let {
                Rect(it.x, it.y, it.x + it.width, it.y + it.height)
            }
            hideLog = logConsole != null && logBounds != null &&
                Rect.intersects(region, logBounds)
            if (hideBubble) {
                bubble?.visibility = View.INVISIBLE
                scheduleBubbleRestore()
            }
            if (hideLog) {
                logConsole?.visibility = View.INVISIBLE
                scheduleLogRestore()
            }
            hidden.countDown()
        }
        try {
            hidden.await(500, TimeUnit.MILLISECONDS)
            if (hideBubble || hideLog) {
                // 只在与识别区域重叠时隐藏一帧。
                Thread.sleep(16)
            }
            return service.screenshotBlocking()
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            return null
        }
    }

    /**
     * @brief 在配置变化后安排悬浮球位置恢复。
     */
    private fun scheduleBubbleRestore() {
        bubbleRestore?.let { mainHandler.removeCallbacks(it) }
        val restore = Runnable {
            bubble?.visibility = View.VISIBLE
            bubbleRestore = null
        }
        bubbleRestore = restore
        mainHandler.postDelayed(restore, 1_000L)
    }

    /**
     * @brief 在配置变化后安排日志窗口位置恢复。
     */
    private fun scheduleLogRestore() {
        logRestore?.let { mainHandler.removeCallbacks(it) }
        val restore = Runnable {
            logConsole?.visibility = View.VISIBLE
            logRestore = null
        }
        logRestore = restore
        mainHandler.postDelayed(restore, 1_000L)
    }

    private inner class AndroidScriptHost : ScriptHost {
        private var lastMatchLogAt = 0L
        private var lastScreenshotAttemptAt = 0L

        override val isCancelled: Boolean
            get() = cancelRequested

        /**
         * @brief 获取系统开机后的单调毫秒时间。
         * @return 单调毫秒时间。
         */
        override fun nowMillis(): Long = SystemClock.elapsedRealtime()

        /**
         * @brief 把脚本日志追加到悬浮窗日志窗口。
         * @param message 日志文本。
         */
        override fun log(message: String) {
            postStatus(message)
        }

        /**
         * @brief 让脚本线程休眠并响应停止请求。
         * @param milliseconds 休眠毫秒数。
         */
        override fun sleep(milliseconds: Long) {
            if (milliseconds <= 0) return
            try {
                Thread.sleep(milliseconds)
            } catch (_: InterruptedException) {
                cancelRequested = true
            }
        }

        /**
         * @brief 执行脚本请求的单击。
         * @param x 归一化横坐标。
         * @param y 归一化纵坐标。
         */
        override fun tap(x: Double, y: Double) {
            val service = AutomationAccessibilityService.instance
                ?: throw IllegalStateException("无障碍服务未连接")
            val (width, height) = gameSize()
            val content = lastContentRect
                ?.takeIf { it[2] <= width && it[3] <= height }
                ?: contentRectOf(width, height)
            val contentWidth = content[2] - content[0]
            val contentHeight = content[3] - content[1]
            if (!service.tapBlocking(
                    (content[0] + x * contentWidth).toFloat(),
                    (content[1] + y * contentHeight).toFloat()
                )
            ) {
                throw IllegalStateException("点击失败")
            }
        }

        /**
         * @brief 执行脚本请求的滑动。
         * @param x1 起点横坐标。
         * @param y1 起点纵坐标。
         * @param x2 终点横坐标。
         * @param y2 终点纵坐标。
         * @param durationMillis 滑动持续时间，单位为毫秒。
         */
        override fun swipe(
            x1: Double,
            y1: Double,
            x2: Double,
            y2: Double,
            durationMillis: Long
        ) {
            val service = AutomationAccessibilityService.instance
                ?: throw IllegalStateException("无障碍服务未连接")
            val (width, height) = gameSize()
            val content = lastContentRect
                ?.takeIf { it[2] <= width && it[3] <= height }
                ?: contentRectOf(width, height)
            val contentWidth = content[2] - content[0]
            val contentHeight = content[3] - content[1]
            if (!service.swipeBlocking(
                    (content[0] + x1 * contentWidth).toFloat(),
                    (content[1] + y1 * contentHeight).toFloat(),
                    (content[0] + x2 * contentWidth).toFloat(),
                    (content[1] + y2 * contentHeight).toFloat(),
                    durationMillis
                )
            ) {
                throw IllegalStateException("滑动失败")
            }
        }

        /**
         * @brief 截取画面并执行一次或多次模板匹配。
         * @return 每项按 left、top、width、height、score 排列的相对坐标。
         */
        private fun findMatches(
            templateText: String,
            color: Boolean,
            left: Double,
            top: Double,
            right: Double,
            bottom: Double,
            threshold: Double,
            findAll: Boolean
        ): DoubleArray {
            val templateSize = ScriptVision.templateSize(templateText)
                ?: throw IllegalStateException("模板文本无法解码")
            val templateWidth = templateSize[0]
            val templateHeight = templateSize[1]
            val (estimatedWidth, estimatedHeight) = gameSize()
            val estimatedLeft =
                (left * estimatedWidth).roundToInt().coerceIn(0, estimatedWidth)
            val estimatedTop =
                (top * estimatedHeight).roundToInt().coerceIn(0, estimatedHeight)
            val estimatedRight =
                (right * estimatedWidth).roundToInt().coerceIn(0, estimatedWidth)
            val estimatedBottom =
                (bottom * estimatedHeight).roundToInt().coerceIn(0, estimatedHeight)
            val now = SystemClock.elapsedRealtime()
            if (lastScreenshotAttemptAt > 0 &&
                now - lastScreenshotAttemptAt < SCREENSHOT_MIN_INTERVAL_MS
            ) {
                return DoubleArray(0)
            }
            lastScreenshotAttemptAt = now
            val screenshot = runCatching {
                captureGameScreen(
                    estimatedLeft,
                    estimatedTop,
                    (estimatedRight - estimatedLeft).coerceAtLeast(1),
                    (estimatedBottom - estimatedTop).coerceAtLeast(1)
                )
            }.getOrNull()
            if (screenshot == null) {
                if (now - lastMatchLogAt >= 500) {
                    postStatus(
                        "识别 ${templateLabel(templateText)}：截图暂不可用，继续等待"
                    )
                    lastMatchLogAt = now
                }
                return DoubleArray(0)
            }
            return try {
                val screenWidth = screenshot.width
                val screenHeight = screenshot.height
                gameWidth = screenWidth
                gameHeight = screenHeight
                val content = contentRectOf(screenWidth, screenHeight)
                lastContentRect = content
                val contentWidth = content[2] - content[0]
                val contentHeight = content[3] - content[1]
                val regionLeft = (content[0] + left * contentWidth)
                    .roundToInt().coerceIn(content[0], content[2])
                val regionTop = (content[1] + top * contentHeight)
                    .roundToInt().coerceIn(content[1], content[3])
                val regionRight = (content[0] + right * contentWidth)
                    .roundToInt().coerceIn(content[0], content[2])
                val regionBottom = (content[1] + bottom * contentHeight)
                    .roundToInt().coerceIn(content[1], content[3])
                val regionWidth = regionRight - regionLeft
                val regionHeight = regionBottom - regionTop
                if (regionWidth <= 0 || regionHeight <= 0) {
                    postStatus("识别 ${templateLabel(templateText)}：区域无效")
                    return DoubleArray(0)
                }
                val needed = regionWidth * regionHeight
                val screenPixels = screenPixelsCache
                    ?.takeIf { it.size >= needed }
                    ?: IntArray(needed).also { screenPixelsCache = it }
                screenshot.getPixels(
                    screenPixels,
                    0,
                    regionWidth,
                    regionLeft,
                    regionTop,
                    regionWidth,
                    regionHeight
                )

                // 引擎按 600 设计高统一缩放，UI 尺寸随内容区高度等比变化
                val scaleKey = templateText + "|" + contentWidth + "x" + contentHeight
                val referenceHeight = ScriptVision.templateReferenceHeight(templateText)
                val baseScale = if (referenceHeight > 0) {
                    contentHeight.toDouble() / referenceHeight
                } else {
                    1.0
                }
                val cachedScale = scaleCache[scaleKey]
                val candidates = if (cachedScale != null) {
                    listOf(cachedScale)
                } else if (referenceHeight > 0) {
                    // 基准比例附近 + 原生尺寸附近都试，旧模板记录的录制高可能不准
                    listOf(
                        baseScale * 0.88,
                        baseScale * 0.94,
                        baseScale,
                        baseScale * 1.06,
                        baseScale * 1.12,
                        0.94,
                        1.0,
                        1.06
                    ).filter { it > 0.05 && it < 8.0 }.distinct()
                } else {
                    listOf(1.0)
                }

                var found: DoubleArray? = null
                var bestScore = -2.0
                var runnerUp = -2.0
                var bestScale = baseScale
                for (scale in candidates) {
                    val scaledWidth = (templateWidth * scale).roundToInt().coerceAtLeast(1)
                    val scaledHeight = (templateHeight * scale).roundToInt().coerceAtLeast(1)
                    if (scaledWidth > regionWidth || scaledHeight > regionHeight) continue
                    val scaled = templateAt(templateText, scaledWidth, scaledHeight) ?: continue
                    val result = if (findAll) {
                        ScriptVision.findAll(
                            scaled.pixels,
                            scaled.width,
                            scaled.height,
                            screenPixels,
                            regionWidth,
                            regionHeight,
                            0,
                            0,
                            regionWidth,
                            regionHeight,
                            threshold,
                            color
                        )
                    } else {
                        ScriptVision.find(
                            scaled.pixels,
                            scaled.width,
                            scaled.height,
                            screenPixels,
                            regionWidth,
                            regionHeight,
                            0,
                            0,
                            regionWidth,
                            regionHeight,
                            threshold,
                            color
                        )
                    }
                    if (result == null || result.isEmpty()) continue
                    val score = result[4]
                    if (score > bestScore) {
                        runnerUp = maxOf(runnerUp, bestScore)
                        bestScore = score
                        found = result
                        bestScale = scale
                    } else if (score > runnerUp) {
                        runnerUp = score
                    }
                }
                if (found != null && cachedScale == null) {
                    // 只有分数明显胜出、或胜出的就是基准比例时才缓存，避免把误命中固化
                    val ambiguous = runnerUp > -2.0 && bestScore - runnerUp < 0.02
                    if (!ambiguous || kotlin.math.abs(bestScale - baseScale) < 1e-6) {
                        if (scaleCache.size > 64) scaleCache.clear()
                        scaleCache[scaleKey] = bestScale
                    }
                }

                if (found == null || found.isEmpty()) {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastMatchLogAt >= 500) {
                        postStatus("识别 ${templateLabel(templateText)}：未命中")
                        lastMatchLogAt = now
                    }
                    DoubleArray(0)
                } else {
                    val normalized = DoubleArray(found.size)
                    var offset = 0
                    while (offset < found.size) {
                        normalized[offset] = (regionLeft + found[offset]) / screenWidth
                        normalized[offset + 1] =
                            (regionTop + found[offset + 1]) / screenHeight
                        normalized[offset + 2] = found[offset + 2] / screenWidth
                        normalized[offset + 3] = found[offset + 3] / screenHeight
                        normalized[offset + 4] = found[offset + 4]
                        offset += 5
                    }
                    val count = found.size / 5
                    val bestScore = found[4]
                    postStatus(
                        String.format(
                            Locale.US,
                            "识别 %s：命中 %d 个，最高 score=%.3f",
                            templateLabel(templateText),
                            count,
                            bestScore
                        )
                    )
                    lastMatchLogAt = SystemClock.elapsedRealtime()
                    normalized
                }
            } finally {
                screenshot.recycle()
            }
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

        override fun match(
            templateText: String,
            color: Boolean,
            left: Double,
            top: Double,
            right: Double,
            bottom: Double,
            threshold: Double
        ): MatchResult {
            val values = findMatches(
                templateText,
                color,
                left,
                top,
                right,
                bottom,
                threshold,
                false
            )
            if (values.size < 5) {
                return MatchResult(false, 0.0, 0.0, 0.0, 0.0, 0.0)
            }
            return MatchResult(
                true,
                values[0],
                values[1],
                values[2],
                values[3],
                values[4]
            )
        }

        override fun matchAll(
            templateText: String,
            color: Boolean,
            left: Double,
            top: Double,
            right: Double,
            bottom: Double,
            threshold: Double
        ): DoubleArray = findMatches(
            templateText,
            color,
            left,
            top,
            right,
            bottom,
            threshold,
            true
        )
    }

    /**
     * @brief 缓存模板位图及其像素数组。
     */
    private data class CachedTemplate(val width: Int, val height: Int, val pixels: IntArray)

    /**
     * @brief 按 4:3 内容区规则算出内容矩形。
     * @param width 截图宽度。
     * @param height 截图高度。
     * @return [left, top, right, bottom]。
     */
    private fun contentRectOf(width: Int, height: Int): IntArray {
        val targetAspect = 4.0 / 3.0
        if (width.toDouble() / height >= targetAspect) {
            return intArrayOf(0, 0, width, height)
        }
        val contentHeight = (width / targetAspect).roundToInt().coerceIn(1, height)
        val top = (height - contentHeight) / 2
        return intArrayOf(0, top, width, top + contentHeight)
    }

    /**
     * @brief 按指定尺寸解码模板文本。
     * @param text 模板文本。
     * @param width 目标宽度。
     * @param height 目标高度。
     * @return 模板，失败时返回空。
     */
    private fun templateAt(text: String, width: Int, height: Int): CachedTemplate? {
        val decoded = runCatching {
            ScriptVision.decodeTemplateScaled(text, width, height)
        }.getOrNull() ?: return null
        if (decoded.size < 3) return null
        val decodedWidth = decoded[0]
        val decodedHeight = decoded[1]
        if (decodedWidth <= 0 || decodedHeight <= 0 ||
            decoded.size < 2 + decodedWidth * decodedHeight
        ) {
            return null
        }
        val pixels = decoded.copyOfRange(2, 2 + decodedWidth * decodedHeight)
        return CachedTemplate(decodedWidth, decodedHeight, pixels)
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
     * @brief 获取用于视觉匹配的游戏画面尺寸。
     * @return 游戏画面宽度和高度。
     */
    private fun gameSize(): Pair<Int, Int> {
        val current = screenSize()
        val cachedWidth = gameWidth
        val cachedHeight = gameHeight
        if (cachedWidth > 0 && cachedHeight > 0 &&
            (cachedWidth > cachedHeight) == (current.first > current.second)
        ) {
            return cachedWidth to cachedHeight
        }
        return current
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
        private const val DEFAULT_GAME_SPEED = 1.0f
        private const val MIN_INPUT_GAME_SPEED = 0.05f
        private const val MAX_INPUT_GAME_SPEED = 10.0f
        private const val GAME_SPEED_STEP = 0.05f
        private const val CHANNEL_ID = "pcp_floating"
        private const val NOTIFICATION_ID = 41
        // Android caps accessibility screenshots at one request per 333 ms.
        private const val SCREENSHOT_MIN_INTERVAL_MS = 350L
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
