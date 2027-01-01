/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * @file PcpFileUtils.kt
 * @brief 跨脚本与沙箱共用的纯文件工具：命名、元数据、权限、路径边界、流拷贝、ZIP 与任务目录。
 */
package com.pcptoolkit.app.core.file

import android.system.Os
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal const val FILE_COPY_BUFFER_SIZE = 1024 * 1024

data class FileProperties(
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
    val permissions: String,
    val owner: String,
    val group: String
)

internal fun readFileProperties(file: File, zeroDirectorySize: Boolean = false): FileProperties {
    val stat = runCatching { Os.stat(file.absolutePath) }.getOrNull()
    val isDirectory = file.isDirectory
    return FileProperties(
        name = file.name,
        isDirectory = isDirectory,
        size = if (zeroDirectorySize && isDirectory) 0L else stat?.st_size ?: file.length(),
        lastModified = stat?.st_mtime?.times(1000L) ?: file.lastModified(),
        permissions = stat?.st_mode?.let(::formatUnixPermissions) ?: "---------",
        owner = stat?.st_uid?.toString() ?: "?",
        group = stat?.st_gid?.toString() ?: "?"
    )
}

/** 拆分主文件名与扩展名，前导点文件整体视为主名。 */
internal fun splitFileName(name: String): Pair<String, String> {
    val dot = name.lastIndexOf('.')
    return if (dot > 0) name.substring(0, dot) to name.substring(dot) else name to ""
}

/** 生成可用名称；命名格式显式传入，三处调用方保留原有查重策略。 */
internal fun availableName(
    name: String,
    tryOriginal: Boolean,
    format: (base: String, index: Int, extension: String) -> String = { base, index, extension ->
        "$base ($index)$extension"
    },
    exists: (String) -> Boolean
): String {
    if (tryOriginal && !exists(name)) return name
    val (base, extension) = splitFileName(name)
    var index = 1
    while (true) {
        val candidate = format(base, index, extension)
        if (!exists(candidate)) return candidate
        index++
    }
}

/** 与既有脚本/沙箱界面一致的 1024 进制大小文本。 */
internal fun formatFileSize(size: Long): String {
    if (size < 1024) return "$size B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = size.toDouble()
    var unit = -1
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024.0
        unit++
    }
    return "%.1f %s".format(value, units[unit])
}

/** 与既有界面一致的本地时间格式；未知时间显示破折号。 */
internal fun formatModifiedTime(timestamp: Long): String {
    if (timestamp <= 0L) return "—"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        .format(Date(timestamp))
}

/** 把 POSIX 权限位格式化为九位 rwx 文本。 */
internal fun formatUnixPermissions(mode: Int): String = buildString(9) {
    append(if (mode and 0x100 != 0) 'r' else '-')
    append(if (mode and 0x80 != 0) 'w' else '-')
    append(if (mode and 0x40 != 0) 'x' else '-')
    append(if (mode and 0x20 != 0) 'r' else '-')
    append(if (mode and 0x10 != 0) 'w' else '-')
    append(if (mode and 0x08 != 0) 'x' else '-')
    append(if (mode and 0x04 != 0) 'r' else '-')
    append(if (mode and 0x02 != 0) 'w' else '-')
    append(if (mode and 0x01 != 0) 'x' else '-')
}

/**
 * canonical containment 检查。allowRoot=false 时目标必须位于 root 的子项中；
 * 仅用于已经验证过的可信根目录。
 */
internal fun isContained(root: File, target: File, allowRoot: Boolean): Boolean {
    val rootPath = root.canonicalPath
    val targetPath = target.canonicalPath
    if (targetPath == rootPath) return allowRoot
    return targetPath.startsWith(rootPath.trimEnd(File.separatorChar) + File.separator)
}

/** 在应用私有缓存下原子创建独立的任务工作目录。 */
internal fun createJobDirectory(base: File, prefix: String): File {
    if (!base.isDirectory && !base.mkdirs() && !base.isDirectory) {
        throw IOException("Unable to create job base ${base.absolutePath}")
    }
    repeat(16) {
        val directory = File(base, prefix + UUID.randomUUID())
        if (directory.mkdirs()) return directory
        if (!directory.exists()) throw IOException("Unable to create job directory")
    }
    throw IOException("Unable to allocate job directory")
}

/** 使用固定缓冲区拷贝流；关闭由调用方的 use 负责，异常原样传播。 */
internal fun copyStream(input: java.io.InputStream, output: OutputStream, bufferSize: Int = FILE_COPY_BUFFER_SIZE) {
    input.copyTo(output, bufferSize)
}

/** 拷贝普通文件，保留既有 1 MiB 缓冲区策略。 */
internal fun copyFile(source: File, target: File, bufferSize: Int = FILE_COPY_BUFFER_SIZE) {
    source.inputStream().use { input ->
        target.outputStream().use { output ->
            copyStream(input, output, bufferSize)
        }
    }
}

/** 向 ZIP 写入一个文件条目。 */
internal fun ZipOutputStream.addZipFile(entryName: String, source: File, bufferSize: Int = FILE_COPY_BUFFER_SIZE) {
    putNextEntry(ZipEntry(entryName))
    try {
        if (source.isFile) {
            source.inputStream().use { input -> copyStream(input, this, bufferSize) }
        }
    } finally {
        closeEntry()
    }
}

/** 向 ZIP 写入一个目录条目（名称需自带结尾斜杠）。 */
internal fun ZipOutputStream.addZipDirectory(entryName: String) {
    putNextEntry(ZipEntry(entryName))
    closeEntry()
}

/**
 * 按 walkTopDown 原顺序写入目录树。entryNameFor 返回 null 表示跳过该项。
 * 目录自动补结尾斜杠，与既有导出规则一致。
 */
internal fun ZipOutputStream.addZipTree(
    root: File,
    bufferSize: Int = FILE_COPY_BUFFER_SIZE,
    entryNameFor: (File) -> String?
) {
    root.walkTopDown().forEach { child ->
        val name = entryNameFor(child) ?: return@forEach
        if (child.isDirectory) addZipDirectory("$name/") else addZipFile(name, child, bufferSize)
    }
}
