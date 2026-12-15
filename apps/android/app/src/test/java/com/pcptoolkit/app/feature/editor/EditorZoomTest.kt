package com.pcptoolkit.app.feature.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class EditorZoomTest {
    @Test
    fun centerAnchorKeepsContentUnderCenter() {
        val offset = 500f
        val center = 600f
        val applied = 1.2f
        val next = zoomedOffset(offset, center, applied, 1400f, 1800f)
        // 内容坐标按照 applied 缩放，锚点下的内容必须保持不动。
        assertEquals((offset + center) * applied, next + center, 0.001f)
    }

    @Test
    fun touchingEdgesStayPinned() {
        assertEquals(0f, zoomedOffset(0f, 600f, 2f, 1400f, 3000f), 0f)
        assertEquals(0f, zoomedOffset(0.4f, 600f, 2f, 1400f, 3000f), 0f)
        assertEquals(3000f, zoomedOffset(1400f, 600f, 2f, 1400f, 3000f), 0f)
        assertEquals(3000f, zoomedOffset(1399.6f, 600f, 2f, 1400f, 3000f), 0f)
    }

    @Test
    fun resultNeverEscapesBounds() {
        val next = zoomedOffset(300f, 600f, 0.5f, 1400f, 700f)
        assertEquals(true, next in 0f..700f)
    }
}
