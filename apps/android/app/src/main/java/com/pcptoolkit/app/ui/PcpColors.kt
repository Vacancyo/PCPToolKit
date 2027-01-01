package com.pcptoolkit.app.ui

import androidx.compose.ui.graphics.Color

/**
 * @brief PCP 全局调色板，主页与全局主题共用。
 */
internal object PcpColors {
    val CORE_1 = Color(0xFF3E77D7)
    val CORE_2 = Color(0xFF6AAFF8)
    val PRIMARY_1 = Color(0xFFF3F5F9)
    val PRIMARY_2 = Color(0xFFF7F7F7)
    val PRIMARY_3 = Color(0xFF3D3D3D)
    val PRIMARY_4 = Color(0xFFFFFFFF)
    val SECONDARY_1 = Color(0xFFABD1FA)
    val SECONDARY_2 = Color(0xFF8A8A8A)
    val SECONDARY_3 = Color(0xFFEE4545)

    /** 多选/左滑删除等选中语义色，保留独立于主操作的色相。 */
    val SELECTION = Color(0xFF2563EB)
    val BOOKMARK = Color(0xFFFFD54F)
    val BOOKMARK_INK = Color(0xFF7A5600)
}
