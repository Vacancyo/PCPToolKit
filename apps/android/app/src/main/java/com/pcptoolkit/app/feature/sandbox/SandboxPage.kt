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
 * @file SandboxPage.kt
 * @brief 主页中的单游戏沙箱仪表盘。
 */
package com.pcptoolkit.app.feature.sandbox

import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.pcptoolkit.app.BuildConfig
import com.pcptoolkit.app.R
import com.pcptoolkit.app.feature.editor.TextEditorTarget
import com.pcptoolkit.app.platform.overlay.FloatingWindowService
import com.pcptoolkit.app.t
import com.pcptoolkit.app.ui.PcpBatchDeleteDialog
import com.pcptoolkit.app.ui.PcpBackIcon
import com.pcptoolkit.app.ui.PcpColors
import com.pcptoolkit.app.ui.PcpSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

private val SANDBOX_APK_MIME_TYPES = arrayOf(
    "application/vnd.android.package-archive",
    "application/x-apk",
    "application/octet-stream"
)

private const val GAME_POLL_INTERVAL_MS = 1200L
private const val GAME_STATE_UNKNOWN_TIMEOUT_MS = 5000L
private const val GAME_LAUNCH_PENDING_TIMEOUT_MS = 20_000L

/**
 * @brief 显示唯一沙箱游戏的主页仪表盘。
 * @param overlayEnabled 启动游戏时是否自动显示悬浮窗。
 */
@Composable
fun SandboxPage(
    overlayEnabled: Boolean,
    onEditText: (TextEditorTarget) -> Unit,
    onToast: (String, Boolean) -> Unit,
    onOpenScripts: () -> Unit,
    onOpenLevelEditor: () -> Unit,
    onOpenFileManager: (SandboxApp) -> Unit,
    showTestDialog: Boolean,
    onShowTestDialogChange: (Boolean) -> Unit,
    screenActive: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val supported = remember { SandboxRepository.isSupported() }
    var app by remember { mutableStateOf<SandboxApp?>(null) }
    var secondApp by remember { mutableStateOf<SandboxApp?>(null) }
    var loading by remember { mutableStateOf(true) }
    var importing by remember { mutableStateOf(false) }
    var importingSecond by remember { mutableStateOf(false) }
    var updating by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var pendingUninstall by remember { mutableStateOf<SandboxApp?>(null) }
    var previewEmpty by remember { mutableStateOf(false) }
    var overlayRunning by remember { mutableStateOf(FloatingWindowService.isRunning()) }
    val activePackage = rememberUpdatedState(app?.packageName?.takeIf { !previewEmpty })
    val targetPackage = activePackage.value
    val lifecycleOwner = LocalLifecycleOwner.current
    var gameState by remember(targetPackage) { mutableStateOf(GameTaskState.UNKNOWN) }
    var stateTimedOut by remember(targetPackage) { mutableStateOf(false) }
    var unknownSince by remember(targetPackage) { mutableLongStateOf(0L) }
    var launchPending by remember(targetPackage) { mutableStateOf(false) }
    var pendingPackage by remember(targetPackage) { mutableStateOf<String?>(null) }
    var pendingDeadline by remember(targetPackage) { mutableLongStateOf(0L) }
    var actionInFlight by remember { mutableStateOf(false) }
    var stateRefreshTick by remember { mutableIntStateOf(0) }

    fun loadInstalledApp() {
        if (!supported) {
            loading = false
            return
        }
        loading = true
        scope.launch {
            val (installed, primary) = withContext(Dispatchers.IO) {
                val apps = SandboxRepository.getInstalledApps()
                apps to SandboxRepository.selectInstalledApp(apps)
            }
            app = primary
            secondApp = installed.firstOrNull {
                it.packageName != primary?.packageName
            }
            loading = false
            stateRefreshTick++
        }
    }

    fun importApk(uri: Uri) {
        if (!supported || importing || app != null) return
        importing = true
        statusMessage = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                SandboxRepository.install(context, uri)
            }
            val launchable = result.packageName
                ?.takeIf { result.success }
                ?.let { packageName ->
                    withContext(Dispatchers.IO) {
                        SandboxRepository.canLaunch(packageName)
                    }
                }
                ?: false
            importing = false
            if (!result.success || !launchable) {
                statusIsError = false
                statusMessage = null
                onToast(t("sandbox.install_failed"), true)
            } else {
                statusIsError = false
                statusMessage =
                    t("sandbox.install_success") + " " + result.packageName.orEmpty()
            }
            if (result.success) loadInstalledApp()
        }
    }

    fun importSecondApk(uri: Uri) {
        if (!supported || app == null || importingSecond) return
        importingSecond = true
        statusMessage = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                SandboxRepository.install(context, uri, allowAdditional = true)
            }
            importingSecond = false
            if (result.success) {
                statusIsError = false
                statusMessage =
                    t("sandbox.test_second_imported") + " " + result.packageName.orEmpty()
            } else {
                statusIsError = false
                statusMessage = null
                onToast(t("sandbox.install_failed"), true)
            }
            if (result.success) loadInstalledApp()
        }
    }

    fun updateApk(uri: Uri) {
        val target = app ?: return
        if (!supported || importing || updating) return
        updating = true
        statusMessage = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                SandboxRepository.update(context, uri, target.packageName)
            }
            updating = false
            statusIsError = false
            statusMessage = null
            if (result.success) {
                onToast(t("sandbox.update_success"), false)
            } else {
                onToast(
                    t("sandbox.update_failed") + ": " + describeInstallError(result),
                    true
                )
            }
            if (result.success) loadInstalledApp()
        }
    }

    fun openGame(target: SandboxApp) {
        if (actionInFlight || updating || importing) return
        actionInFlight = true
        statusMessage = null
        statusIsError = false
        scope.launch {
            try {
                if (overlayEnabled && !FloatingWindowService.isRunning()) {
                    if (!Settings.canDrawOverlays(context)) {
                        onToast(t("sandbox.overlay_permission_missing"), true)
                    } else {
                        runCatching { FloatingWindowService.start(context) }
                            .onSuccess { overlayRunning = true }
                            .onFailure { error ->
                                onToast(
                                    t("sandbox.overlay_start_failed") + ": " +
                                        (error.message ?: error.javaClass.simpleName),
                                    true
                                )
                            }
                    }
                } else if (FloatingWindowService.isRunning()) {
                    overlayRunning = true
                }

                val result = withContext(Dispatchers.IO) {
                    SandboxRepository.openOrResume(target.packageName)
                }
                val isShownTarget = activePackage.value == target.packageName
                if (!isShownTarget) {
                    if (result is OpenGameResult.NotInstalled) {
                        loadInstalledApp()
                        onToast(t("sandbox.app_not_installed"), true)
                    } else if (result is OpenGameResult.NoLaunchActivity) {
                        onToast(t("sandbox.no_launch_activity") + " " + target.packageName, true)
                    } else if (result is OpenGameResult.Failed) {
                        onToast(t("sandbox.launch_failed") + ": " + (result.message ?: ""), true)
                    }
                    return@launch
                }
                when (result) {
                    OpenGameResult.Returned -> {
                        gameState = GameTaskState.RETURNABLE
                        launchPending = false
                        pendingPackage = null
                        pendingDeadline = 0L
                    }
                    OpenGameResult.LaunchAccepted, OpenGameResult.AlreadyStarting -> {
                        // 请求送达只进入有界 pending，等待真实 RETURNABLE 确认。
                        launchPending = true
                        pendingPackage = target.packageName
                        pendingDeadline = SystemClock.elapsedRealtime() + GAME_LAUNCH_PENDING_TIMEOUT_MS
                        gameState = GameTaskState.STARTING
                        stateRefreshTick++
                    }
                    OpenGameResult.NotInstalled -> {
                        statusIsError = true
                        statusMessage = t("sandbox.app_not_installed")
                        loadInstalledApp()
                    }
                    OpenGameResult.NoLaunchActivity -> {
                        statusIsError = true
                        statusMessage = t("sandbox.no_launch_activity") + " " + target.packageName
                    }
                    is OpenGameResult.Failed -> {
                        statusIsError = true
                        statusMessage = if (result.message == "sandbox_game_state_unavailable") {
                            t("sandbox.game_state_unavailable")
                        } else {
                            t("sandbox.launch_failed") +
                                result.message.orEmpty().let { message ->
                                    if (message.isBlank()) "" else ": $message"
                                }
                        }
                    }
                }
            } finally {
                actionInFlight = false
            }
        }
    }

    LaunchedEffect(targetPackage, screenActive, stateRefreshTick, lifecycleOwner) {
        val target = targetPackage ?: return@LaunchedEffect
        if (!screenActive) return@LaunchedEffect
        unknownSince = 0L
        stateTimedOut = false
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                val state = withContext(Dispatchers.IO) {
                    SandboxRepository.gameTaskState(target)
                }
                if (activePackage.value != target) return@repeatOnLifecycle
                val now = SystemClock.elapsedRealtime()
                if (state == GameTaskState.UNKNOWN) {
                    if (unknownSince == 0L) unknownSince = now
                    if (now - unknownSince >= GAME_STATE_UNKNOWN_TIMEOUT_MS) stateTimedOut = true
                } else {
                    unknownSince = 0L
                    stateTimedOut = false
                }
                var displayState = state
                if (launchPending && pendingPackage == target) {
                    when {
                        state == GameTaskState.RETURNABLE -> {
                            launchPending = false
                            pendingPackage = null
                            pendingDeadline = 0L
                        }
                        now >= pendingDeadline -> {
                            launchPending = false
                            pendingPackage = null
                            pendingDeadline = 0L
                            onToast(t("sandbox.launch_timeout"), true)
                        }
                        state != GameTaskState.STARTING -> {
                            // 已接受但尚未看到 Activity：保持启动中直到确认或超时。
                            displayState = GameTaskState.STARTING
                        }
                    }
                }
                gameState = displayState
                delay(GAME_POLL_INTERVAL_MS)
            }
        }
    }

    fun retryGameState() {
        stateTimedOut = false
        unknownSince = 0L
        stateRefreshTick++
    }

    val startOverlay: () -> Unit = {
        runCatching { FloatingWindowService.start(context) }
            .onSuccess { overlayRunning = true }
            .onFailure { error ->
                overlayRunning = false
                onToast(
                    t("sandbox.overlay_start_failed") + ": " +
                        (error.message ?: error.javaClass.simpleName),
                    true
                )
            }
    }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        if (Settings.canDrawOverlays(context)) {
            startOverlay()
        } else {
            onToast(t("sandbox.overlay_permission_missing"), true)
        }
    }

    fun toggleOverlay() {
        if (FloatingWindowService.isRunning()) {
            FloatingWindowService.stop(context)
            overlayRunning = false
            return
        }
        if (!Settings.canDrawOverlays(context)) {
            runCatching {
                overlayPermissionLauncher.launch(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }.onFailure {
                onToast(t("sandbox.overlay_permission_missing"), true)
            }
            return
        }
        startOverlay()
    }

    val apkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri -> uri?.let(::importApk) }
    )
    val updatePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri -> uri?.let(::updateApk) }
    )
    val secondApkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri -> uri?.let(::importSecondApk) }
    )

    LaunchedEffect(supported) {
        loadInstalledApp()
    }

    // 同步悬浮窗服务的真实状态，避免用户从系统或浮球关闭后按键状态滞留。
    LaunchedEffect(Unit) {
        while (true) {
            delay(1200)
            overlayRunning = FloatingWindowService.isRunning()
        }
    }

    pendingUninstall?.let { selected ->
        PcpBatchDeleteDialog(
            title = t("sandbox.uninstall_title"),
            displayName = selected.label,
            remainingLabel = null,
            warning = t("sandbox.uninstall_message"),
            confirmLabel = t("sandbox.uninstall"),
            onConfirm = {
                pendingUninstall = null
                scope.launch {
                    val uninstalled = withContext(Dispatchers.IO) {
                        SandboxRepository.uninstall(selected.packageName)
                    }
                    if (!uninstalled) onToast(t("sandbox.uninstall_failed"), true)
                    statusMessage = null
                    loadInstalledApp()
                }
            },
            onDismiss = { pendingUninstall = null }
        )
    }

    if (BuildConfig.DEBUG && showTestDialog) {
        AlertDialog(
            onDismissRequest = { onShowTestDialogChange(false) },
            title = { Text(t("sandbox.test_title")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            previewEmpty = true
                            statusMessage = null
                            onShowTestDialogChange(false)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(t("sandbox.test_empty"))
                    }
                    OutlinedButton(
                        onClick = {
                            secondApkPicker.launch(SANDBOX_APK_MIME_TYPES)
                        },
                        enabled = app != null && !importingSecond,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(t("sandbox.test_import_second"))
                    }
                    secondApp?.let { second ->
                        Text(
                            text = second.label + "\n" + second.packageName,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedButton(
                            onClick = {
                                onShowTestDialogChange(false)
                                openGame(second)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(t("sandbox.test_launch_second"))
                        }
                        TextButton(
                            onClick = {
                                onShowTestDialogChange(false)
                                pendingUninstall = second
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(t("sandbox.uninstall"))
                        }
                    } ?: Text(
                        text = t("sandbox.test_second_missing"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (previewEmpty) {
                        TextButton(
                            onClick = {
                                previewEmpty = false
                                onShowTestDialogChange(false)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(t("sandbox.test_exit_empty"))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onShowTestDialogChange(false) }) {
                    Text(t("sandbox.test_close"))
                }
            }
        )
    }

    val shownApp = app.takeUnless { previewEmpty }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        when {
            !supported -> UnsupportedState(Modifier.weight(1f))
            loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = PcpColors.CORE_1)
            }
            else -> GameDashboard(
                app = shownApp,
                importing = importing,
                onImport = {
                    if (app != null) {
                        onToast(t("sandbox.already_installed"), false)
                    } else {
                        apkPicker.launch(SANDBOX_APK_MIME_TYPES)
                    }
                },
                onLaunch = {
                    if (shownApp != null && gameState == GameTaskState.UNKNOWN && stateTimedOut) {
                        retryGameState()
                    } else {
                        shownApp?.let(::openGame)
                    }
                },
                onUpdate = {
                    if (shownApp != null) {
                        updatePicker.launch(SANDBOX_APK_MIME_TYPES)
                    }
                },
                onUninstall = {
                    shownApp?.let { pendingUninstall = it }
                },
                onFiles = {
                    shownApp?.let(onOpenFileManager)
                },
                updating = updating,
                gameState = gameState,
                actionInFlight = actionInFlight,
                launchPending = launchPending,
                stateTimedOut = stateTimedOut,
                overlayRunning = overlayRunning,
                onToggleOverlay = ::toggleOverlay,
                onOpenScripts = onOpenScripts,
                onOpenLevelEditor = onOpenLevelEditor,
                modifier = Modifier.weight(1f)
            )
        }

        statusMessage?.let { message ->
            Text(
                text = message,
                modifier = Modifier.padding(vertical = 10.dp),
                color = if (statusIsError) PcpColors.SECONDARY_3 else PcpColors.CORE_1,
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun UnsupportedState(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = t("sandbox.unsupported_abi"),
            color = PcpColors.SECONDARY_3,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun GameDashboard(
    app: SandboxApp?,
    importing: Boolean,
    onImport: () -> Unit,
    onLaunch: () -> Unit,
    onUpdate: () -> Unit,
    onUninstall: () -> Unit,
    onFiles: () -> Unit,
    updating: Boolean,
    gameState: GameTaskState,
    actionInFlight: Boolean,
    launchPending: Boolean,
    stateTimedOut: Boolean,
    overlayRunning: Boolean,
    onToggleOverlay: () -> Unit,
    onOpenScripts: () -> Unit,
    onOpenLevelEditor: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(Modifier.height(22.dp))
            GameCard(
                app = app,
                importing = importing,
                updating = updating,
                gameState = gameState,
                actionInFlight = actionInFlight,
                launchPending = launchPending,
                stateTimedOut = stateTimedOut,
                onImport = onImport,
                onLaunch = onLaunch,
                onUpdate = onUpdate,
                onUninstall = onUninstall,
                onFiles = onFiles
            )
            Spacer(Modifier.height(14.dp))
            OverlayCard(
                hasGame = app != null,
                running = overlayRunning,
                onToggle = onToggleOverlay
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = t("home.common_tools"),
                color = PcpColors.PRIMARY_3,
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ToolCard(
                    title = t("home.scripts"),
                    subtitle = t("home.scripts_desc"),
                    onClick = onOpenScripts,
                    modifier = Modifier.weight(1f)
                ) {
                    TerminalIcon(
                        color = PcpColors.CORE_2,
                        glyphColor = PcpColors.PRIMARY_2,
                        modifier = Modifier.size(22.dp)
                    )
                }
                ToolCard(
                    title = t("home.level_editor"),
                    subtitle = t("home.level_editor_desc"),
                    onClick = onOpenLevelEditor,
                    modifier = Modifier.weight(1f)
                ) {
                    LevelDocIcon(
                        color = PcpColors.CORE_2,
                        glyphColor = PcpColors.PRIMARY_2,
                        cutout = PcpColors.PRIMARY_1,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
        }
        BrandFooter(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 18.dp)
        )
    }
}

/**
 * @brief 显示主页底部的 PCP 品牌标志与版本号。
 */
@Composable
private fun BrandFooter(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.pcp_logo_dark),
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            colorFilter = ColorFilter.tint(PcpColors.SECONDARY_2)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = "v${BuildConfig.VERSION_NAME}",
            color = PcpColors.SECONDARY_2,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1
        )
    }
}

@Composable
private fun GameCard(
    app: SandboxApp?,
    importing: Boolean,
    updating: Boolean,
    gameState: GameTaskState,
    actionInFlight: Boolean,
    launchPending: Boolean,
    stateTimedOut: Boolean,
    onImport: () -> Unit,
    onLaunch: () -> Unit,
    onUpdate: () -> Unit,
    onUninstall: () -> Unit,
    onFiles: () -> Unit
) {
    val isApp = app != null
    val returnable = isApp && gameState == GameTaskState.RETURNABLE
    val starting = isApp && (actionInFlight || launchPending || gameState == GameTaskState.STARTING)
    val checking = isApp && gameState == GameTaskState.UNKNOWN && !stateTimedOut
    val stateError = isApp && gameState == GameTaskState.UNKNOWN && stateTimedOut
    val gameBusy = actionInFlight || launchPending || gameState == GameTaskState.STARTING
    val launchEnabled = isApp && !updating && !importing && !starting && !checking
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = PcpColors.PRIMARY_4
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (app == null) {
                    EmptyGameIcon(onClick = onImport)
                } else {
                    GameIcon(app)
                }
                Spacer(Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = t(
                            if (app == null) "sandbox.pending_import"
                            else "sandbox.imported_game"
                        ),
                        color = PcpColors.PRIMARY_3,
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "v." + (app?.versionName?.takeIf { it.isNotBlank() } ?: "???"),
                        color = PcpColors.SECONDARY_2,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onUninstall,
                    enabled = app != null && !updating && !gameBusy,
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = t("sandbox.uninstall") }
                ) {
                    TrashIcon(
                        color = if (app != null) PcpColors.SECONDARY_3 else PcpColors.SECONDARY_2
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                Button(
                    onClick = onLaunch,
                    enabled = launchEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PcpColors.CORE_1,
                        contentColor = PcpColors.PRIMARY_2,
                        disabledContainerColor = PcpColors.SECONDARY_1,
                        disabledContentColor = PcpColors.PRIMARY_2
                    )
                ) {
                    if (app == null && importing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = PcpColors.PRIMARY_2,
                            strokeWidth = 2.dp
                        )
                    } else if (starting || checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = PcpColors.PRIMARY_2,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = t(if (starting) "sandbox.launching" else "sandbox.checking_game"),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    } else {
                        when {
                            returnable -> PcpBackIcon(PcpColors.PRIMARY_2, iconSize = 20.dp)
                            stateError -> RefreshIcon(
                                color = PcpColors.PRIMARY_2,
                                modifier = Modifier.size(20.dp)
                            )
                            else -> PlayCircleIcon(
                                circleColor = PcpColors.PRIMARY_2,
                                triangleColor = if (app == null) PcpColors.SECONDARY_1 else PcpColors.CORE_1,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = t(
                                when {
                                    returnable -> "sandbox.return_to_game"
                                    stateError -> "sandbox.game_state_unavailable"
                                    else -> "sandbox.launch"
                                }
                            ),
                            fontSize = if (stateError) 15.sp else 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(11.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SecondaryActionButton(
                        label = t("sandbox.file_manager"),
                        enabled = app != null,
                        onClick = onFiles,
                        modifier = Modifier.weight(1f)
                    ) { color ->
                        FolderFillIcon(
                            color = color,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    SecondaryActionButton(
                        label = t("sandbox.update"),
                        enabled = app != null && !updating && !gameBusy,
                        onClick = onUpdate,
                        modifier = Modifier.weight(1f)
                    ) { color ->
                        if (updating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = color,
                                strokeWidth = 2.dp
                            )
                        } else {
                            RefreshIcon(
                                color = color,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameIcon(app: SandboxApp) {
    val icon = app.icon
    if (icon != null) {
        Image(
            bitmap = icon.asImageBitmap(),
            contentDescription = app.label,
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(16.dp)),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(
            modifier = Modifier
                .size(64.dp)
                .background(PcpColors.PRIMARY_1, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "APK",
                color = PcpColors.SECONDARY_2,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun SecondaryActionButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable (Color) -> Unit
) {
    val contentColor = if (enabled) PcpColors.PRIMARY_3 else PcpColors.SECONDARY_2
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(45.dp),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = PcpColors.PRIMARY_1,
            contentColor = contentColor,
            disabledContainerColor = PcpColors.PRIMARY_1,
            disabledContentColor = PcpColors.SECONDARY_2
        )
    ) {
        icon(contentColor)
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun OverlayCard(
    hasGame: Boolean,
    running: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = PcpColors.PRIMARY_4
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(PcpColors.PRIMARY_1),
                contentAlignment = Alignment.Center
            ) {
                OverlayWindowIcon(
                    color = PcpColors.CORE_2,
                    cutout = PcpColors.PRIMARY_1,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = t("sandbox.overlay"),
                    color = PcpColors.PRIMARY_3,
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (hasGame) t("sandbox.overlay_hint")
                    else t("sandbox.overlay_hint_pending"),
                    color = PcpColors.SECONDARY_2,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            PcpSwitch(
                checked = running,
                onCheckedChange = { onToggle() },
                compact = true,
                contentDescription = if (running) t("sandbox.overlay_close")
                else t("sandbox.overlay_open")
            )
        }
    }
}

@Composable
private fun ToolCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = PcpColors.PRIMARY_4
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(PcpColors.PRIMARY_1),
                    contentAlignment = Alignment.Center
                ) {
                    icon()
                }
                ArrowUpRightIcon(
                    color = PcpColors.SECONDARY_2,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, end = 2.dp)
                        .size(16.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = title,
                color = PcpColors.PRIMARY_3,
                fontSize = 18.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = PcpColors.SECONDARY_2,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptyGameIcon(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = t("sandbox.import_apk")
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val color = PcpColors.SECONDARY_2
            val stroke = 1.4.dp.toPx()
            val inset = stroke / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(inset, inset),
                size = Size(size.width - inset * 2f, size.height - inset * 2f),
                cornerRadius = CornerRadius(14.dp.toPx()),
                style = Stroke(
                    width = stroke,
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(7.dp.toPx(), 5.dp.toPx())
                    )
                )
            )
            val plusStroke = 1.8.dp.toPx()
            drawLine(
                color = color,
                start = Offset(size.width * 0.5f, size.height * 0.34f),
                end = Offset(size.width * 0.5f, size.height * 0.66f),
                strokeWidth = plusStroke,
                cap = StrokeCap.Round
            )
            drawLine(
                color = color,
                start = Offset(size.width * 0.34f, size.height * 0.5f),
                end = Offset(size.width * 0.66f, size.height * 0.5f),
                strokeWidth = plusStroke,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun PlayCircleIcon(
    circleColor: Color,
    triangleColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier) {
        drawCircle(color = circleColor)
        val triangle = Path().apply {
            moveTo(size.width * 0.41f, size.height * 0.30f)
            lineTo(size.width * 0.41f, size.height * 0.70f)
            lineTo(size.width * 0.71f, size.height * 0.50f)
            close()
        }
        drawPath(triangle, triangleColor)
    }
}

@Composable
private fun FolderFillIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val folder = Path().apply {
            moveTo(w * 0.06f, h * 0.22f)
            lineTo(w * 0.36f, h * 0.22f)
            lineTo(w * 0.48f, h * 0.35f)
            lineTo(w * 0.94f, h * 0.35f)
            lineTo(w * 0.94f, h * 0.80f)
            lineTo(w * 0.06f, h * 0.80f)
            close()
        }
        drawPath(folder, color)
    }
}

@Composable
private fun RefreshIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = 1.8.dp.toPx()
        val inset = stroke * 0.9f
        val topLeft = Offset(inset, inset)
        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
        val arrow = 3.6.dp.toPx()

        fun arrowHead(startAngle: Float, sweepAngle: Float) {
            val end = Math.toRadians((startAngle + sweepAngle).toDouble())
            val rx = arcSize.width / 2f
            val ry = arcSize.height / 2f
            val cx = topLeft.x + rx
            val cy = topLeft.y + ry
            val tip = Offset(cx + rx * cos(end).toFloat(), cy + ry * sin(end).toFloat())
            val tangentX = -sin(end).toFloat()
            val tangentY = cos(end).toFloat()
            listOf(-0.6f, 0.6f).forEach { turn ->
                val cosTurn = cos(turn.toDouble()).toFloat()
                val sinTurn = sin(turn.toDouble()).toFloat()
                val bx = -(tangentX * cosTurn - tangentY * sinTurn)
                val by = -(tangentX * sinTurn + tangentY * cosTurn)
                drawLine(
                    color = color,
                    start = tip,
                    end = Offset(tip.x + bx * arrow, tip.y + by * arrow),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
        }

        drawArc(
            color = color,
            startAngle = 205f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(stroke, cap = StrokeCap.Round)
        )
        arrowHead(205f, 130f)
        drawArc(
            color = color,
            startAngle = 25f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(stroke, cap = StrokeCap.Round)
        )
        arrowHead(25f, 130f)
    }
}

@Composable
private fun TrashIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.37f, h * 0.09f),
            size = Size(w * 0.26f, h * 0.20f),
            cornerRadius = CornerRadius(2.dp.toPx()),
            style = Stroke(1.6.dp.toPx())
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.09f, h * 0.23f),
            size = Size(w * 0.82f, h * 0.10f),
            cornerRadius = CornerRadius(1.5.dp.toPx())
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.18f, h * 0.36f),
            size = Size(w * 0.64f, h * 0.54f),
            cornerRadius = CornerRadius(2.5.dp.toPx())
        )
        val slot = 2.dp.toPx()
        drawLine(
            color = PcpColors.PRIMARY_4,
            start = Offset(w * 0.39f, h * 0.46f),
            end = Offset(w * 0.39f, h * 0.79f),
            strokeWidth = slot,
            cap = StrokeCap.Round
        )
        drawLine(
            color = PcpColors.PRIMARY_4,
            start = Offset(w * 0.61f, h * 0.46f),
            end = Offset(w * 0.61f, h * 0.79f),
            strokeWidth = slot,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun OverlayWindowIcon(
    color: Color,
    cutout: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.08f, h * 0.14f),
            size = Size(w * 0.72f, h * 0.70f),
            cornerRadius = CornerRadius(3.dp.toPx()),
            style = Stroke(2.2.dp.toPx())
        )
        drawRoundRect(
            color = cutout,
            topLeft = Offset(w * 0.54f, h * 0.47f),
            size = Size(w * 0.42f, h * 0.42f),
            cornerRadius = CornerRadius(3.dp.toPx())
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.61f, h * 0.54f),
            size = Size(w * 0.30f, h * 0.30f),
            cornerRadius = CornerRadius(2.5.dp.toPx())
        )
    }
}

@Composable
private fun TerminalIcon(
    color: Color,
    glyphColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.04f, h * 0.04f),
            size = Size(w * 0.92f, h * 0.92f),
            cornerRadius = CornerRadius(4.dp.toPx())
        )
        val stroke = 1.9.dp.toPx()
        drawLine(
            color = glyphColor,
            start = Offset(w * 0.27f, h * 0.33f),
            end = Offset(w * 0.43f, h * 0.50f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = glyphColor,
            start = Offset(w * 0.43f, h * 0.50f),
            end = Offset(w * 0.27f, h * 0.67f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = glyphColor,
            start = Offset(w * 0.52f, h * 0.67f),
            end = Offset(w * 0.73f, h * 0.67f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun LevelDocIcon(
    color: Color,
    glyphColor: Color,
    cutout: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val page = Path().apply {
            moveTo(w * 0.16f, h * 0.08f)
            lineTo(w * 0.60f, h * 0.08f)
            lineTo(w * 0.86f, h * 0.34f)
            lineTo(w * 0.86f, h * 0.92f)
            lineTo(w * 0.16f, h * 0.92f)
            close()
        }
        drawPath(page, color)
        val fold = Path().apply {
            moveTo(w * 0.60f, h * 0.08f)
            lineTo(w * 0.60f, h * 0.34f)
            lineTo(w * 0.86f, h * 0.34f)
            close()
        }
        drawPath(fold, cutout)
        val stroke = 1.9.dp.toPx()
        drawLine(
            color = glyphColor,
            start = Offset(w * 0.32f, h * 0.46f),
            end = Offset(w * 0.62f, h * 0.46f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = glyphColor,
            start = Offset(w * 0.32f, h * 0.62f),
            end = Offset(w * 0.70f, h * 0.62f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = glyphColor,
            start = Offset(w * 0.32f, h * 0.78f),
            end = Offset(w * 0.52f, h * 0.78f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun ArrowUpRightIcon(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.8.dp.toPx()
        drawLine(
            color = color,
            start = Offset(w * 0.24f, h * 0.76f),
            end = Offset(w * 0.74f, h * 0.26f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(w * 0.36f, h * 0.26f),
            end = Offset(w * 0.74f, h * 0.26f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(w * 0.74f, h * 0.26f),
            end = Offset(w * 0.74f, h * 0.64f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

private fun describeInstallError(result: SandboxInstallResult): String {
    if (result.message == "unsupported_abi") {
        return t("sandbox.unsupported_abi")
    }
    if (result.message == "already_installed") {
        return t("sandbox.already_installed")
    }
    if (result.message == "not_installed") {
        return t("sandbox.app_not_installed")
    }
    if (result.message == "package_mismatch") {
        return t("sandbox.package_mismatch")
    }
    if (result.message == "unsupported_package") {
        return t("sandbox.unsupported_package")
    }
    return result.message?.takeIf { it.isNotBlank() } ?: t("sandbox.unknown_error")
}
