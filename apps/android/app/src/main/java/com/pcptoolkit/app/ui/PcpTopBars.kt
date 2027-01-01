/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * @file PcpTopBars.kt
 * @brief 共享蓝色顶栏基座与二级页面返回顶栏。
 */
package com.pcptoolkit.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pcptoolkit.app.t

/**
 * 顶栏基座：左侧导航按钮由调用方提供，中间标题，右侧 actions slot。
 */
@Composable
internal fun PcpTopBar(
    title: String,
    navigation: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Surface(color = PcpColors.CORE_2) {
        Box(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(64.dp)
        ) {
            Text(
                text = title,
                modifier = Modifier.align(Alignment.Center),
                color = PcpColors.PRIMARY_2,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 8.dp)
            ) {
                navigation()
            }
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions
            )
        }
    }
}

/** 二级页面/文件管理返回顶栏。 */
@Composable
internal fun PcpPageTopBar(title: String, onBack: () -> Unit) {
    PcpTopBar(
        title = title,
        navigation = {
            IconButton(
                onClick = onBack,
                modifier = Modifier.semantics { contentDescription = t("settings.back") }
            ) {
                PcpBackIcon(PcpColors.PRIMARY_2)
            }
        }
    )
}
