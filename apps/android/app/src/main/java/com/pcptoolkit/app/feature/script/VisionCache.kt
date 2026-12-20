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
 * @file VisionCache.kt
 * @brief 视觉模板元信息缓存与尺度偏好缓存。
 */
package com.pcptoolkit.app.feature.script

/**
 * @brief 按字节计费的简单 LRU 缓存，纯 Kotlin 实现便于单元测试。
 */
class ByteLruCache<K : Any, V : Any>(
    private val maxBytes: Long,
    private val maxEntries: Int,
    private val sizeOf: (V) -> Long
) {
    constructor(maxBytes: Long, sizeOf: (V) -> Long) : this(maxBytes, Int.MAX_VALUE, sizeOf)

    private val map = object : LinkedHashMap<K, V>(16, 0.75f, true) {}

    var totalBytes: Long = 0L
        private set

    val size: Int get() = map.size

    @Synchronized
    fun get(key: K): V? = map[key]

    @Synchronized
    fun put(key: K, value: V): V? {
        require(maxBytes > 0) { "maxBytes must be positive" }
        require(maxEntries > 0) { "maxEntries must be positive" }
        val newSize = sizeOf(value).coerceAtLeast(0L)
        val previous = map.remove(key)
        if (previous != null) totalBytes -= sizeOf(previous).coerceAtLeast(0L)
        if (newSize > maxBytes) {
            evictToFit(0L, 0)
            return null
        }
        evictToFit(newSize, 1)
        map[key] = value
        totalBytes += newSize
        return value
    }

    @Synchronized
    fun remove(key: K): V? {
        val removed = map.remove(key)
        if (removed != null) totalBytes -= sizeOf(removed).coerceAtLeast(0L)
        return removed
    }

    @Synchronized
    fun clear() {
        map.clear()
        totalBytes = 0L
    }

    private fun evictToFit(incomingBytes: Long, incomingEntries: Int) {
        val iterator = map.entries.iterator()
        while (map.isNotEmpty() && iterator.hasNext() &&
            (totalBytes + incomingBytes > maxBytes || map.size + incomingEntries > maxEntries)
        ) {
            val entry = iterator.next()
            totalBytes -= sizeOf(entry.value).coerceAtLeast(0L)
            iterator.remove()
        }
    }
}

/**
 * @brief 模板元信息（原始宽高与录制内容区高度）。
 */
data class TemplateInfo(
    val width: Int,
    val height: Int,
    val referenceHeight: Int
)

/**
 * @brief 校验 JNI wire 数组 [宽, 高, 参考高度]；非法返回 null，不把未知 reference 当作 0 有效。
 */
fun parseTemplateInfo(raw: IntArray?): TemplateInfo? {
    if (raw == null || raw.size < 3) return null
    val width = raw[0]
    val height = raw[1]
    val referenceHeight = raw[2]
    if (width <= 0 || height <= 0 || referenceHeight < 0) return null
    return TemplateInfo(width, height, referenceHeight)
}

/**
 * @brief 以完整模板文本为 key 的有界模板元信息 LRU 缓存。
 */
class TemplateInfoCache(
    maxEntries: Int = 64,
    maxBytes: Long = 256L * 1024L
) {
    private data class Entry(val info: TemplateInfo, val bytes: Int)

    private val lru = ByteLruCache<String, Entry>(maxBytes, maxEntries) { it.bytes.toLong() }

    fun get(text: String): TemplateInfo? = lru.get(text)?.info

    fun put(text: String, info: TemplateInfo) {
        if (text.isEmpty()) return
        val bytes = 24 + text.length * 2
        lru.put(text, Entry(info, bytes))
    }

    fun clear() = lru.clear()
    val size: Int get() = lru.size
}

/**
 * @brief 尺度缓存键：模板身份、颜色模式、内容区尺寸、配置代号与参考高度。
 */
data class ScaleCacheKey(
    val templateText: String,
    val color: Boolean,
    val contentWidth: Int,
    val contentHeight: Int,
    val generation: Long,
    val referenceHeight: Int
)

/**
 * @brief 尺度偏好及其连续失败次数。
 */
data class ScalePreference(val scale: Double, val failures: Int = 0)

/**
 * @brief 有界尺度偏好缓存；只在完整有效搜索后更新，连续失败达到阈值即淘汰。
 */
class ScalePreferenceCache(private val maxEntries: Int = 128) {
    private val map = object : LinkedHashMap<ScaleCacheKey, ScalePreference>(16, 0.75f, true) {}

    @Synchronized
    fun get(key: ScaleCacheKey): Double? = map[key]?.scale

    @Synchronized
    fun preference(key: ScaleCacheKey): ScalePreference? = map[key]

    @Synchronized
    fun store(key: ScaleCacheKey, scale: Double) {
        if (!scale.isFinite() || scale <= 0.0) return
        map.remove(key)
        map[key] = ScalePreference(scale, 0)
        trim()
    }

    /**
     * @brief 完整有效搜索未命中或未命中缓存尺度时累计失败，达到 2 次移除。
     */
    @Synchronized
    fun recordCompleteMiss(key: ScaleCacheKey, triedScale: Double?) {
        val current = map[key] ?: return
        if (triedScale == null || kotlin.math.abs(current.scale - triedScale) > 1e-9) return
        val failures = current.failures + 1
        if (failures >= 2) {
            map.remove(key)
        } else {
            map[key] = current.copy(failures = failures)
        }
    }

    @Synchronized
    fun clear() {
        map.clear()
    }

    @Synchronized
    fun size(): Int = map.size

    private fun trim() {
        while (map.size > maxEntries) {
            val iterator = map.entries.iterator()
            if (!iterator.hasNext()) break
            iterator.next()
            iterator.remove()
        }
    }
}
