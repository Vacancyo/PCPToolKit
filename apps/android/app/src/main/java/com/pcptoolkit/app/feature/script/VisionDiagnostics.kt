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
 * @file VisionDiagnostics.kt
 * @brief 视觉诊断 JSON 序列化与限额文件记录（默认关闭）。
 */
package com.pcptoolkit.app.feature.script

import java.io.File

/**
 * @brief 视觉诊断记录器；仅在调试模式开启时写文件。
 */
object VisionDiagnostics {
    const val MAX_FILE_BYTES = 512 * 1024
    const val MAX_LINE_CHARS = 4096
    const val FILE_NAME = "vision_diag.jsonl"

    @Volatile
    var enabled: Boolean = false

    /** 最近一次调用的模板原文；仅在调试开启时记录，并由用户主动导出诊断时带出。 */
    @Volatile
    var lastTemplateText: String = ""

    /**
     * @brief 把值序列化为 JSON 片段。
     */
    fun jsonValue(value: Any?): String = when (value) {
        null -> "null"
        is Boolean -> if (value) "true" else "false"
        is Number -> if (value is Double || value is Float) {
            if (!value.toDouble().isFinite()) "null" else value.toString()
        } else {
            value.toString()
        }
        is String -> "\"" + escape(value) + "\""
        is IntArray -> value.joinToString(",", "[", "]")
        is DoubleArray -> value.joinToString(",", "[", "]") {
            if (it.isFinite()) it.toString() else "null"
        }
        is Map<*, *> -> value.entries.joinToString(",", "{", "}") { (k, v) ->
            "\"" + escape(k.toString()) + "\":" + jsonValue(v)
        }
        is Iterable<*> -> value.joinToString(",", "[", "]") { jsonValue(it) }
        is Array<*> -> value.joinToString(",", "[", "]") { jsonValue(it) }
        else -> "\"" + escape(value.toString()) + "\""
    }

    /**
     * @brief 生成单行 JSON 诊断记录。
     */
    fun formatLine(diagnostic: VisionDiagnostic): String {
        var line = buildString {
            append("{\"requestId\":").append(diagnostic.requestId)
            append(",\"frameId\":").append(diagnostic.frameId)
            append(",\"ts\":").append(diagnostic.timestampMillis)
            append(",\"statusCode\":").append(diagnostic.status)
            append(",\"status\":\"").append(VisionStatusCode.name(diagnostic.status)).append('"')
            if (diagnostic.message.isNotEmpty()) {
                append(",\"message\":\"").append(escape(diagnostic.message)).append('"')
            }
            if (diagnostic.fields.isNotEmpty()) {
                append(",\"fields\":").append(jsonValue(diagnostic.fields))
            }
            append('}')
        }
        if (line.length > MAX_LINE_CHARS) line = line.substring(0, MAX_LINE_CHARS)
        return line
    }

    /**
     * @brief 追加一条诊断记录；超过文件上限时轮转为 .1 文件。
     */
    @Synchronized
    fun append(file: File, diagnostic: VisionDiagnostic) {
        if (!enabled) return
        runCatching {
            val line = formatLine(diagnostic) + "\n"
            val bytes = line.toByteArray(Charsets.UTF_8)
            file.parentFile?.mkdirs()
            if (file.length() + bytes.size > MAX_FILE_BYTES) {
                val backup = File(file.parentFile, file.name + ".1")
                if (backup.exists()) backup.delete()
                if (file.exists()) file.renameTo(backup)
            }
            file.appendBytes(bytes)
        }
    }

    /**
     * @brief 读取最近诊断文本（限制大小）供诊断导出使用。
     */
    fun readRecent(file: File, maxBytes: Int = MAX_FILE_BYTES): String {
        if (!file.isFile) return ""
        return runCatching {
            val length = file.length()
            val start = (length - maxBytes).coerceAtLeast(0L)
            java.io.RandomAccessFile(file, "r").use { raf ->
                raf.seek(start)
                val buffer = ByteArray((length - start).toInt())
                raf.readFully(buffer)
                String(buffer, Charsets.UTF_8)
            }
        }.getOrDefault("")
    }

    private fun escape(text: String): String {
        val out = StringBuilder(text.length + 16)
        for (ch in text) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch.code < 0x20) {
                    out.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    out.append(ch)
                }
            }
        }
        return out.toString()
    }
}
