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
import com.pcptoolkit.app.feature.settings.AboutPage
import com.pcptoolkit.app.feature.settings.RestartRequiredDialog
import com.pcptoolkit.app.feature.settings.SettingsPage
import com.pcptoolkit.app.feature.script.ImageEncodePage
import com.pcptoolkit.app.feature.script.ScriptsPage
import com.pcptoolkit.app.platform.diagnostics.DebugLogExporter
import com.pcptoolkit.app.platform.overlay.FloatingWindowService
import com.pcptoolkit.app.t
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val MENU_HEADING_COLOR = Color(0xFF5E5E5E)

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
                        navigation = {
                            IconButton(
                                onClick = {
                                    moreMenuOpen = false
                                    menuOpen = !menuOpen
                                },
                                modifier = Modifier.semantics {
                                    contentDescription = t("nav.menu")
                                }
                            ) {
                                PcpHamburgerIcon(PcpColors.PRIMARY_2)
                            }
                        },
                        actions = {
                            if (page == PcpPage.HOME) {
                                HomeActionButton(t("nav.announcement"), {}) {
                                    PcpAnnouncementIcon(PcpColors.PRIMARY_2)
                                }
                                HomeActionButton(t("nav.more"), { moreMenuOpen = !moreMenuOpen }) {
                                    PcpMoreIcon(PcpColors.PRIMARY_2)
                                }
                            }
                        }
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
                                onShowTestDialogChange = { showTestDialog = it },
                                screenActive = page == PcpPage.HOME && !fileManagerOpen &&
                                    !settingsOpen && !aboutOpen && !editorVisible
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
                            PcpPageTopBar(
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
                PcpProgressDialog(t("editor.loading"))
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
        color = PcpColors.PRIMARY_1,
        tonalElevation = 0.dp,
        shadowElevation = 10.dp
    ) {
        Column(
            Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            MenuActionRow(t("settings.title"), onSettings) {
                PcpGearIcon(MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MenuActionRow(t("nav.about"), onAbout) { PcpAboutIcon() }
            MenuActionRow(t("nav.quit"), onQuit) { PcpQuitIcon() }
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
        color = PcpColors.PRIMARY_1,
        tonalElevation = 0.dp
    ) {
        Column(
            Modifier.fillMaxSize()
        ) {
            Surface(color = PcpColors.CORE_2) {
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
                            colorFilter = ColorFilter.tint(PcpColors.PRIMARY_2)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "PCPToolKit",
                            color = PcpColors.PRIMARY_2,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            color = PcpColors.PRIMARY_2,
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
                    PcpBackIcon(MaterialTheme.colorScheme.onSurface)
                }
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier.semantics { contentDescription = t("settings.open") }
                ) {
                    PcpGearIcon(MaterialTheme.colorScheme.onSurface)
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
                    color = MENU_HEADING_COLOR,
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
