package com.pcptoolkit.app.feature.script

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VisionGeometryTest {

    @Test
    fun roiAndNormalizeMatchFollowTaskExample() {
        val content = IntRect(100, 50, 2100, 1050)
        assertEquals(IntRect(300, 150, 500, 250), roiOf(content, 0.1, 0.1, 0.2, 0.2))
        // ROI 原点 (300,150)，足够容纳局部匹配 (200,100,100,50)。
        val roi = IntRect(300, 150, 700, 400)

        val raw = doubleArrayOf(200.0, 100.0, 100.0, 50.0, 0.95)
        val normalized = normalizeMatch(raw, roi, content)
        assertArrayEquals(
            doubleArrayOf(0.2, 0.2, 0.05, 0.05, 0.95),
            normalized,
            1e-9
        )
        val centerX = normalized[0] + normalized[2] / 2.0
        val centerY = normalized[1] + normalized[3] / 2.0
        assertEquals(0.225, centerX, 1e-9)
        assertEquals(0.225, centerY, 1e-9)
        val geometry = FrameGeometry(
            screenshotWidth = 2200,
            screenshotHeight = 1100,
            displayWidth = 2200,
            displayHeight = 1100,
            content = content,
            rotation = 0,
            generation = 1L,
            contentSource = "test"
        )
        val (displayX, displayY) = geometry.contentToDisplay(centerX, centerY)
        assertEquals(550f, displayX, 1e-3f)
        assertEquals(275f, displayY, 1e-3f)
    }

    @Test
    fun displayMappingScalesAndClampsToValidPixels() {
        val geometry = FrameGeometry(
            screenshotWidth = 2000,
            screenshotHeight = 1000,
            displayWidth = 1000,
            displayHeight = 500,
            content = IntRect(0, 0, 2000, 1000),
            rotation = 0,
            generation = 1L,
            contentSource = "test"
        )
        val (x, y) = geometry.contentToDisplay(0.5, 0.5)
        assertEquals(500f, x, 1e-3f)
        assertEquals(250f, y, 1e-3f)
        val (edgeX, edgeY) = geometry.contentToDisplay(5.0, -2.0)
        assertEquals(999f, edgeX, 1e-3f)
        assertEquals(0f, edgeY, 1e-3f)
    }

    @Test
    fun defaultAndCalibratedContentRect() {
        assertEquals(IntRect(0, 0, 1920, 1080), defaultContentRectOf(1920, 1080))
        assertEquals(IntRect(0, 0, 1024, 768), defaultContentRectOf(1024, 768))
        // 窄屏按旧规则居中 4:3。
        val narrow = defaultContentRectOf(1000, 1000)
        assertEquals(IntRect(0, 125, 1000, 875), narrow)

        val calibration = doubleArrayOf(0.05, 0.1, 0.95, 0.9)
        val calibrated = calibratedContentRectOf(2400, 1080, calibration)
        assertEquals(IntRect(120, 108, 2280, 972), calibrated)
        // 左右非对称黑边也能表示。
        val symmetricX = calibratedContentRectOf(
            2400,
            1080,
            doubleArrayOf(0.1, 0.0, 0.8, 1.0)
        )
        assertEquals(IntRect(240, 0, 1920, 1080), symmetricX)
        // 非法校准回退默认。
        assertEquals(
            defaultContentRectOf(1920, 1080),
            calibratedContentRectOf(1920, 1080, doubleArrayOf(0.9, 0.0, 0.1, 1.0))
        )
    }

    @Test
    fun referenceHeightDoesNotInferFromDevice() {
        assertEquals(0, referenceHeight(null))
        assertEquals(0, referenceHeight(SourceGeometry(null, 1080)))
        assertEquals(0, referenceHeight(SourceGeometry(0, 1080)))
        assertEquals(1080, referenceHeight(SourceGeometry(1080, 1920)))
    }

    @Test
    fun candidateSizesPrioritizeCacheButKeepFallbacks() {
        val sizes = candidateSizes(100, 40, 2000, 2000, 1.0, 1.25)
        assertEquals(125 to 50, sizes.first())
        assertTrue(sizes.contains(100 to 40))
        assertTrue(sizes.contains(95 to 38))
        assertEquals(sizes.size, sizes.distinct().size)
        assertTrue(sizes.all { it.first in 1..2000 && it.second in 1..2000 })

        // 超出 ROI 的候选被过滤，且不因缓存失效而丢失其他候选。
        val cachedTooBig = candidateSizes(100, 100, 120, 120, 1.0, 1.5)
        assertFalse(cachedTooBig.contains(150 to 150))
        assertTrue(cachedTooBig.contains(100 to 100))
        assertTrue(cachedTooBig.contains(70 to 70))

        // base 无效或超出范围不会产生非法尺寸。
        val invalidBase = candidateSizes(100, 100, 1000, 1000, 0.0, null)
        assertTrue(invalidBase.contains(100 to 100))
        assertFalse(invalidBase.any { it.first <= 0 || it.second <= 0 })
    }

    @Test
    fun stagedCandidateOrderPrefersCachedOrBaseThenAnchorsAndFallbacks() {
        // 缓存命中优先短路。
        val cachedFirst = candidateSizes(32, 39, 1125, 48, 1.0, 0.95)
        assertEquals(30 to 37, cachedFirst.first())
        assertEquals(32 to 39, cachedFirst[1])

        // 无缓存时优先可信参考高度计算的 base，再回退到 1.0 原始尺寸。
        val baseFirst = candidateSizes(100, 40, 2000, 2000, 1.25, null)
        assertEquals(125 to 50, baseFirst[0])
        assertEquals(100 to 40, baseFirst[1])
        assertTrue(baseFirst.contains(119 to 48))  // base * 0.95
        assertTrue(baseFirst.contains(95 to 38))   // 1.0 * 0.95
        assertEquals(baseFirst.size, baseFirst.distinct().size)

        // 当前设备 base=1.0 时直接优先原始尺寸，备用偏移按实际像素去重。
        val originalFirst = candidateSizes(32, 39, 1125, 48, 1.0, null)
        assertEquals(32 to 39, originalFirst.first())
        assertTrue(originalFirst.contains(30 to 37))
        assertTrue(originalFirst.contains(34 to 41))
        assertEquals(originalFirst.size, originalFirst.distinct().size)
    }

    @Test
    fun mergeCrossScaleDeduplicatesSameTargetAndKeepsAdjacentTargets() {
        val roi = IntRect(0, 0, 200, 100)
        val content = IntRect(0, 0, 200, 100)
        val scaleA = ScaleSearchOutcome(
            width = 20,
            height = 20,
            bestScore = 0.90,
            complete = true,
            matches = doubleArrayOf(
                20.0, 20.0, 20.0, 20.0, 0.90
            )
        )
        val scaleB = ScaleSearchOutcome(
            width = 18,
            height = 18,
            bestScore = 0.95,
            complete = true,
            matches = doubleArrayOf(
                21.0, 20.0, 18.0, 18.0, 0.95,
                40.0, 20.0, 20.0, 20.0, 0.88,
                100.0, 10.0, 20.0, 20.0, 0.50
            )
        )
        val merged = mergeCrossScaleMatches(listOf(scaleA, scaleB), roi, content, 0.85, 64)
        assertEquals(2, merged.size / 5)
        assertEquals(0.95, merged[4], 1e-9)
        assertEquals(21.0 / 200.0, merged[0], 1e-9)
        assertEquals(20.0 / 100.0, merged[1], 1e-9)
        assertEquals(18.0 / 200.0, merged[2], 1e-9)
        assertEquals(18.0 / 100.0, merged[3], 1e-9)
        assertEquals(0.88, merged[9], 1e-9)
        // 相邻目标（40..60）不能被误合并。
        assertEquals(40.0 / 200.0, merged[5], 1e-9)

        val capped = mergeCrossScaleMatches(listOf(scaleA, scaleB), roi, content, 0.85, 1)
        assertEquals(5, capped.size)
        assertEquals(0.95, capped[4], 1e-9)

        val selected = pickBestScaleMatch(listOf(scaleA, scaleB), roi, content, 0.85)
        assertNotNull(selected)
        assertEquals(0.95, selected!![4], 1e-9)
        assertNull(pickBestScaleMatch(listOf(scaleA), roi, content, 0.99))
    }

    @Test
    fun parseMultiScaleResultValidatesLayout() {
        val raw = doubleArrayOf(
            0.0, 1.0,
            24.0, 24.0, 0.93, 1.0, 1.0,
            30.0, 40.0, 24.0, 24.0, 0.93
        )
        val parsed = parseMultiScaleResult(raw)
        assertNotNull(parsed)
        assertEquals(0, parsed!!.status)
        assertEquals(1, parsed.scales.size)
        assertEquals(24, parsed.scales[0].width)
        assertEquals(0.93, parsed.scales[0].bestScore, 1e-9)
        assertTrue(parsed.scales[0].complete)
        assertEquals(1, parsed.scales[0].matches.size / 5)

        assertNull(parseMultiScaleResult(null))
        assertNull(parseMultiScaleResult(doubleArrayOf(0.0)))
        assertNull(parseMultiScaleResult(doubleArrayOf(0.0, 1.0, 1.0)))
        assertNull(parseMultiScaleResult(doubleArrayOf(0.0, 1.0, 24.0, 24.0, 0.9, 1.0, 2.0)))
        assertNull(parseMultiScaleResult(doubleArrayOf(Double.NaN, 0.0)))
    }

    @Test
    fun diagnosticsJsonEscapesAndLimitsLineLength() {
        val diagnostic = VisionDiagnostic(
            requestId = 7,
            frameId = 3,
            timestampMillis = 1234,
            status = VisionStatusCode.FOUND,
            message = "line1\n\"quoted\"\\tail",
            fields = mapOf(
                "threshold" to 0.82,
                "candidates" to listOf("100x50", "95x48"),
                "ok" to true,
                "none" to null
            )
        )
        val line = VisionDiagnostics.formatLine(diagnostic)
        assertTrue(line.startsWith("{"))
        assertTrue(line.contains("\"requestId\":7"))
        assertTrue(line.contains("\"status\":\"FOUND\""))
        assertTrue(line.contains("line1\\n\\\"quoted\\\"\\\\tail"))
        assertTrue(line.contains("\"candidates\":[\"100x50\",\"95x48\"]"))
        assertTrue(line.contains("\"none\":null"))
        assertFalse(line.contains("\n"))

        val longMessage = "x".repeat(10_000)
        val clipped = VisionDiagnostics.formatLine(diagnostic.copy(message = longMessage))
        assertTrue(clipped.length <= VisionDiagnostics.MAX_LINE_CHARS)
    }

    @Test
    fun boundedLruCacheEvictsByBytesAndAccessOrder() {
        val cache = ByteLruCache<String, ByteArray>(maxBytes = 400) { it.size.toLong() }
        val key1 = "t1"
        val key2 = "t2"
        val key3 = "t3"
        cache.put(key1, ByteArray(150))
        cache.put(key2, ByteArray(150))
        assertNotNull(cache.get(key1))  // 访问 key1，使其成为最近使用
        cache.put(key3, ByteArray(150))
        assertTrue(cache.totalBytes <= 400)
        assertTrue(cache.size <= 2)
        // key2 是最久未使用的，应已被淘汰。
        assertNull(cache.get(key2))
        assertNotNull(cache.get(key1))
        assertNotNull(cache.get(key3))
    }

    @Test
    fun scalePreferenceCacheInvalidatesOnGenerationAndRepeatedFailures() {
        val cache = ScalePreferenceCache(2)
        val key = ScaleCacheKey("t", false, 2000, 1000, 1L, 1080)
        cache.store(key, 0.92)
        assertEquals(0.92, cache.get(key)!!, 1e-9)

        val newGenerationKey = key.copy(generation = 2L)
        assertNull(cache.get(newGenerationKey))

        cache.recordCompleteMiss(key, 0.92)
        assertNotNull(cache.get(key))
        cache.recordCompleteMiss(key, 0.92)
        assertNull(cache.get(key))

        // 有界条目数。
        cache.store(key.copy(generation = 1L), 1.0)
        cache.store(key.copy(generation = 2L), 1.0)
        cache.store(key.copy(generation = 3L), 1.0)
        assertTrue(cache.size() <= 2)
    }
}
