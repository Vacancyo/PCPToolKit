/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * @file PcpFileState.kt
 * @brief 文件列表共用的多选状态、收藏持久化与异步请求代次守卫。
 */
package com.pcptoolkit.app.core.file

import android.content.SharedPreferences

/** 脚本与沙箱文件列表共用的纯多选状态。 */
internal data class FileSelection(
    val selected: Set<String> = emptySet(),
    val anchor: String? = null
) {
    val active: Boolean get() = selected.isNotEmpty()

    fun swipe(key: String, orderedKeys: List<String>): FileSelection {
        if (key in selected || key !in orderedKeys) return this
        val a = orderedKeys.indexOf(anchor)
        val b = orderedKeys.indexOf(key)
        if (a >= 0 && b >= 0) {
            val range = orderedKeys.subList(minOf(a, b), maxOf(a, b) + 1)
            return FileSelection(selected + range, null)
        }
        return FileSelection(selected + key, key)
    }

    fun toggle(key: String): FileSelection {
        val next = if (key in selected) selected - key else selected + key
        return FileSelection(next, key.takeIf { it in next })
    }

    fun selectAll(keys: Collection<String>) = FileSelection(keys.toSet())

    fun invert(keys: Collection<String>) = FileSelection(keys.toSet() - selected)

    fun clear() = FileSelection()

    fun reconcile(valid: Set<String>): FileSelection {
        val next = selected.intersect(valid)
        return FileSelection(next, anchor.takeUnless { next.isEmpty() })
    }
}

/** 共享 SharedPreferences 读写规则；prefs 名称和 key 由调用方逐字保留。 */
internal class BookmarkStore(private val prefs: SharedPreferences) {
    fun read(key: String): Set<String> =
        prefs.getStringSet(key, emptySet()).orEmpty().toSet()

    fun write(key: String, values: Set<String>) {
        prefs.edit().putStringSet(key, values).apply()
    }

    fun toggle(key: String, item: String): Set<String> {
        val current = read(key)
        val next = if (item in current) current - item else current + item
        write(key, next)
        return next
    }

    /** 仅当条目存在时写入并返回更新后的集合；否则返回 null。 */
    fun remove(key: String, item: String): Set<String>? {
        val current = read(key)
        if (item !in current) return null
        val next = current - item
        write(key, next)
        return next
    }
}

/**
 * 列表异步加载的门卫：begin 立即推进代次并记录完整请求身份，只有最新且身份一致的
 * 结果才允许写回 UI。同步方法均在 UI 线程调用。
 */
internal class LatestRequestGate<T : Any> {
    private var generation = 0L
    private var identity: T? = null

    fun begin(key: T): Long {
        generation++
        identity = key
        return generation
    }

    fun isCurrent(token: Long, key: T): Boolean =
        token == generation && identity == key

    fun invalidate() {
        generation++
        identity = null
    }
}
