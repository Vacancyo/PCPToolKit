package com.pcptoolkit.app.ui

import androidx.compose.ui.graphics.Color

/**
 * @brief PCP 全局调色板，主页与全局主题共用。
 */
internal object PcpColors {
    val Core1 = Color(0xFF3E77D7)
    val Core2 = Color(0xFFF7F7F7)
    val Primary1 = Color(0xFFF3F5F9)
    val Primary2 = Color(0xFF6AAFF8)
    val Primary3 = Color(0xFF3D3D3D)
    val Primary4 = Color(0xFFFFFFFF)
    val Secondary1 = Color(0xFFABD1FA)
    val Secondary2 = Color(0xFF8A8A8A)
    val Secondary3 = Color(0xFFEE4545)

    /** 多选/左滑删除等选中语义色，保留独立于主操作的色相。 */
    val Selection = Color(0xFF2563EB)
    val Bookmark = Color(0xFFFFD54F)
    val BookmarkInk = Color(0xFF7A5600)
}
