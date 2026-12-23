/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * @file PcpSwitch.kt
 * @brief 设置页与主页共用的 PCP 开关模板（Material 3 Switch + 统一配色）。
 */
package com.pcptoolkit.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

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
