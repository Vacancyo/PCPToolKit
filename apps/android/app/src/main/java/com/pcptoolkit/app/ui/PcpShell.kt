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
 * @file PcpShell.kt
 * @brief 应用主界面框架。
 *
 * 该代码文件实现主界面导航、侧边菜单、设置页面、语言选择和通用图标。
 */
package com.pcptoolkit.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import com.pcptoolkit.app.BuildConfig
import com.pcptoolkit.app.LANGS
import com.pcptoolkit.app.R
import com.pcptoolkit.app.feature.editor.LoadedTextDocument
import com.pcptoolkit.app.feature.editor.TextEditorPage
import com.pcptoolkit.app.feature.editor.TextEditorTarget
import com.pcptoolkit.app.feature.sandbox.SandboxApp
import com.pcptoolkit.app.feature.sandbox.SandboxFilePage
import com.pcptoolkit.app.feature.sandbox.SandboxPage
import com.pcptoolkit.app.feature.script.ImageEncodePage
import com.pcptoolkit.app.feature.script.ScriptsPage
import com.pcptoolkit.app.platform.diagnostics.DebugLogExporter
import com.pcptoolkit.app.platform.overlay.FloatingWindowService
import com.pcptoolkit.app.t
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val MenuHeadingColor = Color(0xFF5E5E5E)
private val SettingsHeadingColor = Color(0xFF187BDE)

/**
 * @brief 应用主界面中的页面。
 */
private enum class PcpPage(val titleKey: String) {
    HOME("nav.home"),
    RTON("nav.rton"),
    HOT_UPDATE("nav.hotupdate"),
    SCRIPTS("nav.scripts"),
    ENCODE("nav.encode")
}

/**
 * @brief 组合应用主导航和页面内容。
 * @param vm RTON 转换状态管理对象。
 * @param prefs 应用设置存储。
 */
@Composable
fun PcpShell(
    lang: String,
    overlayEnabled: Boolean,
    rtonKey: String,
    onRtonKeyChange: (String) -> Unit,
    onOverlayPreferenceChange: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
    rtonContent: @Composable () -> Unit,
    hotUpdateContent: @Composable () -> Unit
) {
    var page by remember { mutableStateOf(PcpPage.HOME) }
    var menuOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var aboutOpen by remember { mutableStateOf(false) }
    var moreMenuOpen by remember { mutableStateOf(false) }
    var languageOpen by remember { mutableStateOf(false) }
    var restartNoticeOpen by remember { mutableStateOf(false) }
    var showTestDialog by remember { mutableStateOf(false) }
    var sandboxFileApp by remember { mutableStateOf<SandboxApp?>(null) }
    var fileManagerOpen by remember { mutableStateOf(false) }
    var editorDocument by remember { mutableStateOf<LoadedTextDocument?>(null) }
    var editorVisible by remember { mutableStateOf(false) }
    var editorLoading by remember { mutableStateOf(false) }
    val toastState = rememberPcpToastState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val editorProgress by animateFloatAsState(
        targetValue = if (editorVisible) 1f else 0f,
        animationSpec = tween(280, easing = FastOutSlowInEasing),
        label = "editor"
    )

    val menuProgress by animateFloatAsState(
        targetValue = if (menuOpen) 1f else 0f,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "menu"
    )

    fun openEditor(target: TextEditorTarget) {
        if (editorLoading || editorDocument != null) return
        editorLoading = true
        scope.launch {
            val result = runCatching {
                target.read(context)
            }
            editorLoading = false
            result.onSuccess { text ->
                menuOpen = false
                settingsOpen = false
                editorDocument = LoadedTextDocument(target, text)
                editorVisible = true
            }.onFailure {
                scope.launch {
                    toastState.show(
                        t("editor.read_failed") + ": " +
                            (it.message ?: it.javaClass.simpleName),
                        isError = true
                    )
                }
            }
        }
    }

    fun closeEditor() {
        editorVisible = false
        scope.launch {
            delay(280)
            editorDocument = null
        }
    }

    val showToast: (String, Boolean) -> Unit = { text, isError ->
        scope.launch { toastState.show(text, isError) }
    }

    fun openFileManager(target: SandboxApp) {
        sandboxFileApp = target
        fileManagerOpen = true
    }

    fun closeFileManager() {
        fileManagerOpen = false
        scope.launch {
            delay(280)
            if (!fileManagerOpen) sandboxFileApp = null
        }
    }

    fun navigateBack() {
        when {
            moreMenuOpen -> moreMenuOpen = false
            restartNoticeOpen -> restartNoticeOpen = false
            languageOpen -> languageOpen = false
            aboutOpen -> aboutOpen = false
            settingsOpen -> settingsOpen = false
            menuOpen -> menuOpen = false
            sandboxFileApp != null -> closeFileManager()
            page != PcpPage.HOME -> page = PcpPage.HOME
        }
    }
    val canNavigateBack =
        moreMenuOpen || restartNoticeOpen || settingsOpen || languageOpen ||
            aboutOpen || menuOpen || fileManagerOpen || sandboxFileApp != null ||
            page != PcpPage.HOME

    BackHandler(enabled = canNavigateBack, onBack = ::navigateBack)

    // NativeBridge 的语言不是 Compose 状态，用语言作为组合键重建所有 t（） 文本。
    key(lang) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            val menuWidth = maxWidth * 3f / 4f
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX =
                            menuWidth.toPx() * menuProgress - size.width * editorProgress
                    }
                    .zIndex(1f)
            ) {
                Column(Modifier.fillMaxSize()) {
                    PcpTopBar(
                        title = t(page.titleKey),
                        showBack = false,
                        showHomeActions = page == PcpPage.HOME,
                        onMenuClick = {
                            moreMenuOpen = false
                            menuOpen = !menuOpen
                        },
                        onMoreClick = { moreMenuOpen = !moreMenuOpen }
                    )
                    Box(Modifier.weight(1f)) {
                        when (page) {
                            PcpPage.HOME -> SandboxPage(
                                overlayEnabled = overlayEnabled,
                                onEditText = ::openEditor,
                                onToast = showToast,
                                onOpenScripts = {
                                    page = PcpPage.SCRIPTS
                                },
                                onOpenLevelEditor = {
                                    showToast(t("home.level_editor_todo"), false)
                                },
                                onOpenFileManager = ::openFileManager,
                                showTestDialog = showTestDialog,
                                onShowTestDialogChange = { showTestDialog = it }
                            )
                            PcpPage.RTON -> rtonContent()
                            PcpPage.HOT_UPDATE -> hotUpdateContent()
                            PcpPage.ENCODE -> ImageEncodePage()
                            PcpPage.SCRIPTS -> ScriptsPage(
                                onEditText = ::openEditor,
                                onToast = showToast
                            )
                        }
                    }
                }
                if (moreMenuOpen) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Transparent)
                            .clickable(
                                interactionSource = remember {
                                    androidx.compose.foundation.interaction.MutableInteractionSource()
                                },
                                indication = null
                            ) { moreMenuOpen = false }
                            .semantics { contentDescription = t("nav.close_menu") }
                    )
                }
                AnimatedVisibility(
                    visible = moreMenuOpen,
                    enter = fadeIn(tween(110)) + scaleIn(
                        initialScale = 0.86f,
                        transformOrigin = TransformOrigin(1f, 0f),
                        animationSpec = tween(170, easing = FastOutSlowInEasing)
                    ),
                    exit = fadeOut(tween(140)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 70.dp, end = 10.dp)
                ) {
                    TopBarMenu(
                        onSettings = {
                            moreMenuOpen = false
                            languageOpen = false
                            aboutOpen = false
                            settingsOpen = true
                        },
                        onAbout = {
                            moreMenuOpen = false
                            settingsOpen = false
                            aboutOpen = true
                        },
                        onQuit = {
                            moreMenuOpen = false
                            context.findActivity()?.finishAffinity()
                        }
                    )
                }
                if (menuProgress > 0.001f) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.36f * menuProgress))
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null
                            ) { menuOpen = false }
                            .semantics { contentDescription = t("nav.close_menu") }
                            .zIndex(1f)
                    )
                }
            }

            SideMenu(
                modifier = Modifier
                    .width(menuWidth)
                    .fillMaxHeight()
                    .graphicsLayer { translationX = menuWidth.toPx() * (menuProgress - 1f) }
                    .zIndex(0f),
                selected = page,
                onPageClick = {
                    page = it
                    if (fileManagerOpen || sandboxFileApp != null) closeFileManager()
                    menuOpen = false
                },
                onSettingsClick = {
                    settingsOpen = true
                    languageOpen = false
                },
                onBackClick = ::navigateBack
            )

            AnimatedVisibility(
                visible = fileManagerOpen,
                enter = slideInHorizontally(
                    animationSpec = tween(320, easing = FastOutSlowInEasing),
                    initialOffsetX = { it }
                ),
                exit = slideOutHorizontally(
                    animationSpec = tween(280, easing = FastOutSlowInEasing),
                    targetOffsetX = { it }
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(2f)
            ) {
                sandboxFileApp?.let { fileApp ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        Column(Modifier.fillMaxSize()) {
                            PageTopBar(
                                t("sandbox.file_manager"),
                                onBack = ::closeFileManager
                            )
                            Box(Modifier.weight(1f)) {
                                SandboxFilePage(
                                    app = fileApp,
                                    onBack = ::closeFileManager,
                                    onEditText = ::openEditor,
                                    onToast = showToast
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = settingsOpen,
                enter = slideInHorizontally(
                    animationSpec = tween(320, easing = FastOutSlowInEasing),
                    initialOffsetX = { it }
                ),
                exit = slideOutHorizontally(
                    animationSpec = tween(280, easing = FastOutSlowInEasing),
                    targetOffsetX = { it }
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(2f)
            ) {
                SettingsPage(
                    lang = lang,
                    overlayEnabled = overlayEnabled,
                    rtonKey = rtonKey,
                    onRtonKeyChange = onRtonKeyChange,
                    languageOpen = languageOpen,
                    onBack = { settingsOpen = false },
                    onOverlayEnabledChange = { enabled ->
                        if (!enabled) FloatingWindowService.stop(context)
                        onOverlayPreferenceChange(enabled)
                    },
                    onLanguageClick = { languageOpen = true },
                    onLanguageDismiss = { languageOpen = false },
                    onLanguageChange = { code ->
                        if (code != lang) {
                            onLanguageChange(code)
                            restartNoticeOpen = true
                        }
                    },
                    onTestClick = {
                        if (page != PcpPage.HOME) {
                            page = PcpPage.HOME
                        }
                        if (fileManagerOpen || sandboxFileApp != null) closeFileManager()
                        showTestDialog = true
                    },
                    onToast = showToast
                )
            }

            AnimatedVisibility(
                visible = aboutOpen,
                enter = slideInHorizontally(
                    animationSpec = tween(320, easing = FastOutSlowInEasing),
                    initialOffsetX = { it }
                ),
                exit = slideOutHorizontally(
                    animationSpec = tween(280, easing = FastOutSlowInEasing),
                    targetOffsetX = { it }
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(2f)
            ) {
                AboutPage(onBack = { aboutOpen = false })
            }

            if (restartNoticeOpen) {
                RestartRequiredDialog(
                    onDismiss = { restartNoticeOpen = false }
                )
            }

            AnimatedVisibility(
                visible = editorVisible,
                enter = slideInHorizontally(
                    animationSpec = tween(280, easing = FastOutSlowInEasing),
                    initialOffsetX = { it }
                ),
                exit = slideOutHorizontally(
                    animationSpec = tween(280, easing = FastOutSlowInEasing),
                    targetOffsetX = { it }
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(3f)
            ) {
                editorDocument?.let { document ->
                    TextEditorPage(
                        document = document,
                        toastState = toastState,
                        onClose = ::closeEditor
                    )
                }
            }

            if (editorLoading) {
                EditorLoadingDialog()
            }

            PcpToastHost(
                state = toastState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp, vertical = 24.dp)
                    .zIndex(4f)
            )
        }
    }
}

/**
 * @brief 显示带菜单按钮的顶部栏。
 * @param title 页面标题。
 * @param showHomeActions 是否显示主页右侧操作按钮。
 * @param onMenuClick 菜单按钮回调。
 */
@Composable
private fun PcpTopBar(
    title: String,
    showBack: Boolean,
    showHomeActions: Boolean,
    onMenuClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    Surface(color = PcpColors.Primary2) {
        Box(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(64.dp)
        ) {
            Text(
                text = title,
                modifier = Modifier.align(Alignment.Center),
                color = PcpColors.Core2,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            IconButton(
                onClick = onMenuClick,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 8.dp)
                    .semantics {
                        contentDescription = if (showBack) {
                            t("sandbox.files.back")
                        } else {
                            t("nav.menu")
                        }
                    }
            ) {
                if (showBack) {
                    BackIcon(PcpColors.Core2)
                } else {
                    HamburgerIcon(PcpColors.Core2)
                }
            }
            if (showHomeActions) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 4.dp)
                ) {
                    HomeActionButton(t("nav.announcement"), {}) {
                        AnnouncementIcon(PcpColors.Core2)
                    }
                    HomeActionButton(t("nav.more"), onMoreClick) {
                        MoreIcon(PcpColors.Core2)
                    }
                }
            }
        }
    }
}

/**
 * @brief 显示主页顶部的无操作图标按钮。
 * @param contentDescription 无障碍描述。
 * @param icon 图标内容。
 */
@Composable
private fun HomeActionButton(
    contentDescription: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.semantics {
            this.contentDescription = contentDescription
        }
    ) {
        icon()
    }
}

/**
 * @brief 显示顶栏三个点按钮展开的弹出菜单。
 * @param onSettings 设置回调。
 * @param onAbout 关于回调。
 * @param onQuit 退出回调。
 */
@Composable
private fun TopBarMenu(
    onSettings: () -> Unit,
    onAbout: () -> Unit,
    onQuit: () -> Unit
) {
    Surface(
        modifier = Modifier.width(172.dp),
        shape = RoundedCornerShape(percent = 5),
        color = PcpColors.Primary1,
        tonalElevation = 0.dp,
        shadowElevation = 10.dp
    ) {
        Column(
            Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            MenuActionRow(t("settings.title"), onSettings) {
                GearIcon(MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MenuActionRow(t("nav.about"), onAbout) { AboutIcon() }
            MenuActionRow(t("nav.quit"), onQuit) { QuitIcon() }
        }
    }
}

/**
 * @brief 显示弹出菜单中的一个带图标的条目。
 * @param label 条目文本。
 * @param onClick 点击回调。
 * @param icon 左侧图标。
 */
@Composable
private fun MenuActionRow(
    label: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

/**
 * @brief 显示应用侧边菜单。
 * @param current 当前页面。
 * @param onSelect 页面切换回调。
 * @param onSettings 设置入口回调。
 * @param onClose 关闭菜单回调。
 */
@Composable
private fun SideMenu(
    modifier: Modifier,
    selected: PcpPage,
    onPageClick: (PcpPage) -> Unit,
    onSettingsClick: () -> Unit,
    onBackClick: () -> Unit
) {
    Surface(
        modifier = modifier,
        color = PcpColors.Primary1,
        tonalElevation = 0.dp
    ) {
        Column(
            Modifier.fillMaxSize()
        ) {
            Surface(color = PcpColors.Primary2) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(64.dp)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(R.drawable.pcp_logo_dark),
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            colorFilter = ColorFilter.tint(PcpColors.Core2)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "PCPToolKit",
                            color = PcpColors.Core2,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            color = PcpColors.Core2,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1
                        )
                    }
                }
            }

            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MenuSection(
                    pages = listOf(PcpPage.HOME),
                    selected = selected,
                    onPageClick = onPageClick
                )
                HorizontalDivider()
                MenuSection(
                    title = t("menu.script_tasks"),
                    pages = listOf(PcpPage.SCRIPTS, PcpPage.ENCODE),
                    selected = selected,
                    onPageClick = onPageClick
                )
                HorizontalDivider()
                MenuSection(title = t("menu.level_editor"))
                HorizontalDivider()
                MenuSection(
                    title = t("menu.dev_tools"),
                    pages = listOf(PcpPage.RTON, PcpPage.HOT_UPDATE),
                    selected = selected,
                    onPageClick = onPageClick
                )
                Spacer(Modifier.height(6.dp))
            }

            HorizontalDivider(Modifier.padding(horizontal = 12.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.semantics {
                        contentDescription = t("settings.back")
                    }
                ) {
                    BackIcon(MaterialTheme.colorScheme.onSurface)
                }
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier.semantics { contentDescription = t("settings.open") }
                ) {
                    GearIcon(MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

/**
 * @brief 显示一组菜单项。
 * @param title 分组标题。
 * @param content 菜单内容。
 */
@Composable
private fun MenuSection(
    title: String? = null,
    pages: List<PcpPage> = emptyList(),
    selected: PcpPage? = null,
    onPageClick: (PcpPage) -> Unit = {}
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent
    ) {
        Column(
            Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (title != null) {
                Text(
                    text = title,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    color = MenuHeadingColor,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            pages.forEach { item ->
                val active = item == selected
                Text(
                    text = t(item.titleKey),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color.Transparent)
                        .clickable { onPageClick(item) }
                        .padding(horizontal = 9.dp, vertical = 11.dp),
                    color = if (active) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * @brief 显示设置页面。
 * @param prefs 应用设置存储。
 * @param onBack 返回回调。
 */
@Composable
private fun SettingsPage(
    lang: String,
    overlayEnabled: Boolean,
    rtonKey: String,
    onRtonKeyChange: (String) -> Unit,
    languageOpen: Boolean,
    onBack: () -> Unit,
    onOverlayEnabledChange: (Boolean) -> Unit,
    onLanguageClick: () -> Unit,
    onLanguageDismiss: () -> Unit,
    onLanguageChange: (String) -> Unit,
    onTestClick: () -> Unit,
    onToast: (String, Boolean) -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(Modifier.fillMaxSize()) {
            PageTopBar(t("settings.title"), onBack)
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
            ) {
                Spacer(Modifier.height(14.dp))
                SettingsSection(t("settings.sandbox")) {
                    OverlaySettingRow(
                        overlayEnabled = overlayEnabled,
                        onEnabledChange = onOverlayEnabledChange
                    )
                }
                HorizontalDivider()
                SettingsSection(t("settings.dev_tools")) {
                    RtonKeyRow(value = rtonKey, onChange = onRtonKeyChange)
                }
                HorizontalDivider()
                SettingsSection(t("settings.other")) {
                    LanguageRow(
                        lang = lang,
                        onClick = onLanguageClick
                    )
                    DebugLogRow(onToast = onToast)
                    OpenSourceRow()
                    if (BuildConfig.DEBUG) {
                        DebugTestRow(onClick = onTestClick)
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }

        AnimatedVisibility(
            visible = languageOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1f)
        ) {
            LanguagePicker(
                lang = lang,
                onDismiss = onLanguageDismiss,
                onLanguageChange = onLanguageChange
            )
        }
    }
}

/**
 * @brief 显示关于页面，内容暂留空。
 * @param onBack 返回回调。
 */
@Composable
private fun AboutPage(onBack: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(Modifier.fillMaxSize()) {
            PageTopBar(t("nav.about"), onBack)
        }
    }
}

/**
 * @brief 显示启动游戏时自动打开悬浮窗的设置项。
 */
@Composable
private fun OverlaySettingRow(
    overlayEnabled: Boolean,
    onEnabledChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var permissionDenied by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val granted = Settings.canDrawOverlays(context)
        permissionDenied = !granted
        if (granted) onEnabledChange(true)
    }
    val hasPermission = Settings.canDrawOverlays(context)
    val checked = overlayEnabled && hasPermission

    fun changeEnabled(enabled: Boolean) {
        permissionDenied = false
        if (!enabled) {
            onEnabledChange(false)
            return
        }
        if (Settings.canDrawOverlays(context)) {
            onEnabledChange(true)
        } else {
            runCatching {
                permissionLauncher.launch(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }.onFailure {
                permissionDenied = true
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { changeEnabled(!checked) }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = t("settings.floating_window"),
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp)
                )
                Text(
                    text = t("settings.floating_window_desc"),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
                )
            }
            Spacer(Modifier.width(12.dp))
            PcpSwitch(
                checked = checked,
                onCheckedChange = ::changeEnabled
            )
        }
        if (permissionDenied) {
            Text(
                text = t("settings.floating_window_permission_denied"),
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
            )
        }
    }
}

/**
 * @brief PCP 统一开关模板，设置页使用标准尺寸，主页卡片可传入 compact 缩小。
 */
@Composable
internal fun PcpSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    contentDescription: String? = null
) {
    val colors = SwitchDefaults.colors(
        checkedThumbColor = PcpColors.Core2,
        checkedTrackColor = PcpColors.Core1,
        checkedBorderColor = PcpColors.Core1,
        checkedIconColor = PcpColors.Core1,
        uncheckedThumbColor = PcpColors.Core2,
        uncheckedTrackColor = PcpColors.Secondary2.copy(alpha = 0.32f),
        uncheckedBorderColor = Color.Transparent,
        uncheckedIconColor = PcpColors.Secondary2
    )
    val descriptionModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }
    if (compact) {
        Box(
            modifier = modifier.size(width = 40.dp, height = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier
                    .wrapContentSize(unbounded = true, align = Alignment.Center)
                    .scale(0.72f)
                    .then(descriptionModifier),
                colors = colors
            )
        }
    } else {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier.then(descriptionModifier),
            colors = colors
        )
    }
}

/**
 * @brief 显示二级页面顶部栏。
 * @param title 页面标题。
 * @param onBack 返回回调。
 */
@Composable
private fun PageTopBar(title: String, onBack: () -> Unit) {
    Surface(color = PcpColors.Primary2) {
        Box(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(64.dp)
        ) {
            Text(
                text = title,
                modifier = Modifier.align(Alignment.Center),
                color = PcpColors.Core2,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 8.dp)
                    .semantics { contentDescription = t("settings.back") }
            ) {
                BackIcon(PcpColors.Core2)
            }
        }
    }
}

/**
 * @brief 显示一组设置项。
 * @param title 分组标题。
 * @param content 设置内容。
 */
@Composable
private fun SettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit = {}
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp),
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent
    ) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                color = SettingsHeadingColor,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium
            )
            content()
        }
    }
}

/**
 * @brief 显示一个语言选项。
 * @param lang 语言代码。
 * @param onClick 点击回调。
 */
@Composable
private fun LanguageRow(lang: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = t("settings.language"),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp)
            )
            Text(
                text = LANGS.firstOrNull { it.first == lang }?.second ?: lang,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
            )
        }
    }
}

/**
 * @brief 收集并分享诊断日志。
 * @param onToast 操作反馈。
 */
@Composable
private fun DebugLogRow(onToast: (String, Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = !busy) {
                busy = true
                scope.launch {
                    val result = runCatching { DebugLogExporter.export(context) }
                    busy = false
                    result.onSuccess { exported ->
                        onToast(
                            t("settings.debug_log_saved") + ": " + exported.file.name,
                            false
                        )
                        runCatching { DebugLogExporter.share(context, exported.file) }
                            .onFailure { onToast(t("settings.debug_log_share_failed"), true) }
                    }.onFailure { error ->
                        onToast(
                            t("settings.debug_log_failed") + ": " +
                                (error.message ?: error.javaClass.simpleName),
                            true
                        )
                    }
                }
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = if (busy) t("settings.debug_log_working") else t("settings.debug_log"),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp)
            )
            Text(
                text = t("settings.debug_log_hint"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
            )
        }
    }
}

/**
 * @brief 显示 RTONKey 全局配置输入框。
 */
@Composable
private fun RtonKeyRow(value: String, onChange: (String) -> Unit) {
    Column(
        Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = t("settings.rton_key"),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp)
            )
            Text(
                text = t("settings.rton_key_hint"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            PcpTextField(
                value = value,
                onValueChange = onChange,
                underline = true,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = { onChange("") },
                enabled = value.isNotEmpty(),
                modifier = Modifier.semantics {
                    contentDescription = t("app.clear")
                }
            ) {
                Text("×", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

/**
 * @brief 显示项目开源地址并提供浏览器跳转。
 */
@Composable
private fun OpenSourceRow() {
    val context = LocalContext.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable {
                runCatching {
                    context.startActivity(
                        Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://github.com/Vacancyo/PCPToolKit")
                        )
                    )
                }
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = t("settings.open_source"),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp)
            )
            Text(
                text = t("settings.open_source_value"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
            )
        }
    }
}

/**
 * @brief 显示 Debug 版专用的界面测试入口。
 */
@Composable
private fun DebugTestRow(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = t("sandbox.test_entry"),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp)
            )
            Text(
                text = t("sandbox.test_entry_hint"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
            )
        }
    }
}

/**
 * @brief 显示语言选择对话框。
 * @param current 当前语言代码。
 * @param onSelect 语言选择回调。
 * @param onDismiss 关闭回调。
 */
@Composable
private fun LanguagePicker(
    lang: String,
    onDismiss: () -> Unit,
    onLanguageChange: (String) -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.32f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 24.dp)
                .pointerInput(Unit) { detectTapGestures(onTap = {}) },
            shape = RoundedCornerShape(22.dp),
            color = PcpColors.Primary1,
            tonalElevation = 0.dp
        ) {
            Column {
                Text(
                    text = t("settings.language"),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                HorizontalDivider()

                LANGS.forEach { (code, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                onLanguageChange(code)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = code == lang,
                            onClick = {
                                onLanguageChange(code)
                                onDismiss()
                            }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }

                HorizontalDivider()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = t("common.cancel"),
                            color = Color(0xFF2563EB)
                        )
                    }
                }
            }
        }
    }
}

/**
 * @brief 提示语言修改需要重启应用后生效。
 * @param onDismiss 关闭回调。
 */
@Composable
private fun RestartRequiredDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(22.dp),
            color = PcpColors.Primary1,
            tonalElevation = 0.dp
        ) {
            Column {
                Text(
                    text = t("settings.restart_required_title"),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                HorizontalDivider()
                Text(
                    text = t("settings.restart_required_message"),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = t("settings.restart_required_close"),
                            color = Color(0xFF2563EB)
                        )
                    }
                }
            }
        }
    }
}

/**
 * @brief 显示文本文件加载提示。
 */
@Composable
private fun EditorLoadingDialog() {
    Dialog(onDismissRequest = {}) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = PcpColors.Primary1,
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                Text(
                    text = t("editor.loading"),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }
}

/**
 * @brief 绘制公告扩音器图标。
 */
@Composable
private fun AnnouncementIcon(color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val glyphSize = size.minDimension * (22f / 24f)
        val unit = glyphSize / 21f
        val originX = (size.width - glyphSize) / 2f
        val originY = (size.height - glyphSize) / 2f

        fun point(x: Float, y: Float) = Offset(originX + x * unit, originY + y * unit)
        fun sizeOf(width: Float, height: Float) = Size(width * unit, height * unit)

        // 左侧后盖与握柄。
        drawRoundRect(
            color = color,
            topLeft = point(0f, 5f),
            size = sizeOf(7f, 10f),
            cornerRadius = CornerRadius(2f * unit)
        )
        drawRoundRect(
            color = color,
            topLeft = point(4f, 14f),
            size = sizeOf(3f, 7f),
            cornerRadius = CornerRadius(1.5f * unit)
        )

        // 右侧扩音锥体。
        val horn = Path().apply {
            moveTo(point(9f, 4.4f).x, point(9f, 4.4f).y)
            val topLeft = point(11.2f, 2.15f)
            cubicTo(
                point(9f, 3.4f).x, point(9f, 3.4f).y,
                point(9.8f, 2.7f).x, point(9.8f, 2.7f).y,
                topLeft.x, topLeft.y
            )
            val topRight = point(16.6f, 0.8f)
            lineTo(topRight.x, topRight.y)
            val rightTop = point(20f, 1.8f)
            cubicTo(
                point(18f, 0.4f).x, point(18f, 0.4f).y,
                point(20f, 0.8f).x, point(20f, 0.8f).y,
                rightTop.x, rightTop.y
            )
            val rightBottom = point(20f, 18.4f)
            lineTo(rightBottom.x, rightBottom.y)
            val bottomRight = point(17.5f, 19.5f)
            cubicTo(
                point(20f, 19.3f).x, point(20f, 19.3f).y,
                point(18.8f, 19.75f).x, point(18.8f, 19.75f).y,
                bottomRight.x, bottomRight.y
            )
            val bottomLeft = point(9f, 15.5f)
            cubicTo(
                point(14.2f, 18.7f).x, point(14.2f, 18.7f).y,
                point(11.5f, 17.1f).x, point(11.5f, 17.1f).y,
                bottomLeft.x, bottomLeft.y
            )
            close()
        }
        drawPath(horn, color)
        drawCircle(
            color = color,
            radius = 1.2f * unit,
            center = point(20f, 10f)
        )
    }
}

/**
 * @brief 绘制竖直三点图标。
 */
@Composable
private fun MoreIcon(color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val radius = 2.2.dp.toPx()
        val x = size.width / 2f
        listOf(0.14f, 0.5f, 0.86f).forEach { y ->
            drawCircle(
                color = color,
                radius = radius,
                center = androidx.compose.ui.geometry.Offset(x, size.height * y)
            )
        }
    }
}

/**
 * @brief 绘制菜单图标。
 */
@Composable
private fun HamburgerIcon(color: Color) {
    Column(
        Modifier
            .width(22.dp)
            .drawBehind {
                val stroke = 2.dp.toPx()
                listOf(0.16f, 0.5f, 0.84f).forEach { y ->
                    drawLine(
                        color = color,
                        start = androidx.compose.ui.geometry.Offset(0f, size.height * y),
                        end = androidx.compose.ui.geometry.Offset(size.width, size.height * y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
            }
            .height(22.dp)
    ) {}
}

/**
 * @brief 绘制返回图标。
 */
@Composable
private fun BackIcon(color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val stroke = 2.dp.toPx()
        drawLine(
            color,
            androidx.compose.ui.geometry.Offset(size.width * 0.72f, size.height * 0.5f),
            androidx.compose.ui.geometry.Offset(size.width * 0.28f, size.height * 0.5f),
            stroke,
            StrokeCap.Round
        )
        drawLine(
            color,
            androidx.compose.ui.geometry.Offset(size.width * 0.28f, size.height * 0.5f),
            androidx.compose.ui.geometry.Offset(size.width * 0.48f, size.height * 0.3f),
            stroke,
            StrokeCap.Round
        )
        drawLine(
            color,
            androidx.compose.ui.geometry.Offset(size.width * 0.28f, size.height * 0.5f),
            androidx.compose.ui.geometry.Offset(size.width * 0.48f, size.height * 0.7f),
            stroke,
            StrokeCap.Round
        )
    }
}

/**
 * @brief 绘制关于图标。
 */
@Composable
private fun AboutIcon() {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(24.dp)) {
        val stroke = 1.8.dp.toPx()
        val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
        drawCircle(color, radius = 9.dp.toPx(), center = center, style = Stroke(stroke))
        drawCircle(color, radius = 1.3.dp.toPx(), center = androidx.compose.ui.geometry.Offset(center.x, center.y - 4.2.dp.toPx()))
        drawLine(
            color = color,
            start = androidx.compose.ui.geometry.Offset(center.x, center.y - 1.2.dp.toPx()),
            end = androidx.compose.ui.geometry.Offset(center.x, center.y + 4.4.dp.toPx()),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

/**
 * @brief 绘制退出图标。
 */
@Composable
private fun QuitIcon() {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(24.dp)) {
        val stroke = 1.8.dp.toPx()
        drawArc(
            color = color,
            startAngle = -55f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(
                size.width * 0.18f,
                size.height * 0.22f
            ),
            size = androidx.compose.ui.geometry.Size(
                size.width * 0.64f,
                size.height * 0.64f
            ),
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        drawLine(
            color = color,
            start = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.16f),
            end = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height * 0.48f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

/**
 * @brief 从上下文链中取出宿主 Activity。
 * @return 找到的 Activity，不存在时为 null。
 */
private fun Context.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/**
 * @brief 绘制六瓣圆角齿轮设置图标。
 */
@Composable
private fun GearIcon(color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val length = size.minDimension * 0.80f
        val thickness = size.minDimension * 0.40f
        listOf(30f, 90f, 150f).forEach { degrees ->
            rotate(degrees = degrees, pivot = center) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(center.x - length / 2f, center.y - thickness / 2f),
                    size = Size(length, thickness),
                    cornerRadius = CornerRadius(thickness / 2f)
                )
            }
        }
        drawCircle(
            color = PcpColors.Primary1,
            radius = size.minDimension * 0.13f,
            center = center
        )
    }
}
