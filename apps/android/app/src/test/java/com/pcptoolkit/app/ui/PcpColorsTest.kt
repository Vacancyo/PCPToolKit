package com.pcptoolkit.app.ui

import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Test

class PcpColorsTest {
    @Test
    fun correctedNamesRetainPaletteValues() {
        assertEquals(0xFF3E77D7.toInt(), PcpColors.CORE_1.toArgb())
        assertEquals(0xFF6AAFF8.toInt(), PcpColors.CORE_2.toArgb())
        assertEquals(0xFFF3F5F9.toInt(), PcpColors.PRIMARY_1.toArgb())
        assertEquals(0xFFF7F7F7.toInt(), PcpColors.PRIMARY_2.toArgb())
        assertEquals(0xFF3D3D3D.toInt(), PcpColors.PRIMARY_3.toArgb())
        assertEquals(0xFFFFFFFF.toInt(), PcpColors.PRIMARY_4.toArgb())
        assertEquals(0xFFABD1FA.toInt(), PcpColors.SECONDARY_1.toArgb())
        assertEquals(0xFF8A8A8A.toInt(), PcpColors.SECONDARY_2.toArgb())
        assertEquals(0xFFEE4545.toInt(), PcpColors.SECONDARY_3.toArgb())
        assertEquals(0xFF2563EB.toInt(), PcpColors.SELECTION.toArgb())
        assertEquals(0xFFFFD54F.toInt(), PcpColors.BOOKMARK.toArgb())
        assertEquals(0xFF7A5600.toInt(), PcpColors.BOOKMARK_INK.toArgb())
    }
}
