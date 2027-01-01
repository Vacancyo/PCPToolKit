/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * @file PcpFileShare.kt
 * @brief 通过内置沙箱 FileProvider 调起系统分享。
 */
package com.pcptoolkit.app.core.file

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException
import java.io.OutputStream
import com.pcptoolkit.sandbox.PcpSandboxRuntime

/** 查询 SAF/content URI 的 DISPLAY_NAME；查询失败或无该列时返回 null。 */
internal fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
    val cursor = resolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null
    ) ?: return null
    return cursor.use {
        if (!it.moveToFirst()) return@use null
        val index = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index < 0) null else it.getString(index)
    }
}

/** 与既有脚本/沙箱分享保持一致的 chooser、grant、单/多文件 Intent 构建。 */
internal fun shareFiles(context: Context, files: List<File>, chooserTitle: String, mimeType: String = "*/*") {
    val uris = files.mapTo(ArrayList()) { file ->
        PcpSandboxRuntime.getShareUri(context, file)
    }
    val sendIntent = Intent(
        if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE
    ).apply {
        type = mimeType
        if (uris.size == 1) {
            putExtra(Intent.EXTRA_STREAM, uris.first())
        } else {
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(sendIntent, chooserTitle))
}

internal inline fun withExportOutput(context: Context, target: Uri, write: (OutputStream) -> Unit) {
    val output = context.contentResolver.openOutputStream(target, "w")
        ?: throw IOException("Cannot open export target")
    output.use(write)
}

internal fun prepareShareDirectory(context: Context, name: String): File =
    File(context.cacheDir, name).apply {
        mkdirs()
        listFiles()?.forEach { it.delete() }
    }

internal fun copyShareFile(source: File, directory: File, name: String): File {
    require(source.isFile) { "not_a_file" }
    return File(directory, name).also { copyFile(source, it) }
}
