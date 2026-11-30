package com.pcptoolkit.app.platform.diagnostics

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.system.Os
import android.system.OsConstants
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object WebViewLogExporter {
    private val relevantLog = Regex(
        "Pvz2WebViewCompat|WebViewProxy|WebViewFactory|IWebViewUpdateService|" +
            "MiGameSDK|WebViewControl|chromium|ERR_CACHE_MISS|Pine|" +
            "ActivityManagerCommonProxy|ProxyActivity|AndroidRuntime|libc"
    )

    suspend fun export(context: Context): String = withContext(Dispatchers.IO) {
        val timestamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val fileName = "PCP-WebView-$timestamp.txt"
        val content = buildString {
            appendLine("PCP WebView diagnostic")
            appendLine("Time: ${Date()}")
            appendLine("Manufacturer: ${Build.MANUFACTURER}")
            appendLine("Model: ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Fingerprint: ${Build.FINGERPRINT}")
            appendLine("Page size: ${pageSize()}")
            appendLine("WebView: ${webViewPackage()}")
            appendLine()
            appendLine("--- filtered logcat ---")
            append(readRelevantLog())
        }
        save(context, fileName, content)
        fileName
    }

    private fun pageSize(): Long = runCatching {
        Os.sysconf(OsConstants._SC_PAGE_SIZE)
    }.getOrDefault(-1)

    private fun webViewPackage(): String = runCatching {
        val info = WebView.getCurrentWebViewPackage()
        if (info == null) {
            "unknown"
        } else {
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            "${info.packageName} ${info.versionName} ($versionCode)"
        }
    }.getOrDefault("unavailable")

    private fun readRelevantLog(): String {
        val process = ProcessBuilder("logcat", "-d", "-v", "threadtime").start()
        val lines = process.inputStream.bufferedReader().use { reader ->
            reader.lineSequence()
                .filter { relevantLog.containsMatchIn(it) }
                .take(50_000)
                .toList()
        }
        process.waitFor()
        return lines.joinToString("\n")
    }

    private fun save(context: Context, fileName: String, content: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(
                    MediaStore.Downloads.RELATIVE_PATH,
                    "${Environment.DIRECTORY_DOWNLOADS}/PCPDiagnostics"
                )
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Cannot create diagnostic file")
            resolver.openOutputStream(uri)?.use { output ->
                output.write(content.toByteArray(Charsets.UTF_8))
            } ?: error("Cannot open diagnostic file")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return
        }

        val directory = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
            "PCPDiagnostics"
        ).apply { mkdirs() }
        File(directory, fileName).writeText(content, Charsets.UTF_8)
    }
}
