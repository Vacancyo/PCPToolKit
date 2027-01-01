/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * @file SettingsPage.kt
 * @brief 设置页、关于页及其专用设置项、语言选择与 Debug 入口。
 */
package com.pcptoolkit.app.feature.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import com.pcptoolkit.app.BuildConfig
import com.pcptoolkit.app.LANGS
import com.pcptoolkit.app.platform.diagnostics.DebugLogExporter
import com.pcptoolkit.app.platform.overlay.FloatingWindowService
import com.pcptoolkit.app.t
import com.pcptoolkit.app.ui.PcpColors
import com.pcptoolkit.app.ui.PcpPageTopBar
import com.pcptoolkit.app.ui.PcpSwitch
import com.pcptoolkit.app.ui.PcpTextField
import kotlinx.coroutines.launch

private val SETTINGS_HEADING_COLOR = Color(0xFF187BDE)

/**
 * @brief 显示设置页面。
 * @param prefs 应用设置存储。
 * @param onBack 返回回调。
 */
@Composable
internal fun SettingsPage(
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
            PcpPageTopBar(t("settings.title"), onBack)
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
internal fun AboutPage(onBack: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(Modifier.fillMaxSize()) {
            PcpPageTopBar(t("nav.about"), onBack)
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
                color = SETTINGS_HEADING_COLOR,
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
            color = PcpColors.PRIMARY_1,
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
                            color = PcpColors.CORE_1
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
internal fun RestartRequiredDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(22.dp),
            color = PcpColors.PRIMARY_1,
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
                            color = PcpColors.CORE_1
                        )
                    }
                }
            }
        }
    }
}
