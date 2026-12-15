/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * @file DebugLogExporter.kt
 * @brief 诊断信息收集与导出。
 *
 * 该代码文件汇总设备、沙箱状态、小米相关系统包的可达情况以及最近的 logcat，
 * 写入私有诊断文件并交给系统分享。所有采集步骤都单独兜底，任一步失败不影响其余部分。
 */
package com.pcptoolkit.app.platform.diagnostics

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.pcptoolkit.app.feature.script.VisionDebugArtifacts
import com.pcptoolkit.app.feature.script.VisionDiagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.fake.provider.FileProvider as BlackBoxFileProvider
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * @brief 一次导出产生的结果。
 * @param file 已写出的诊断文件。
 * @param truncated 日志是否因超过上限被截断。
 */
data class DebugLogResult(
    val file: File,
    val truncated: Boolean
)

/**
 * @brief 收集并导出 PCP 诊断信息。
 */
object DebugLogExporter {
    private const val TAG = "PcpDiag"
    private const val FOLDER = "PCPDiagnostics"
    private const val LOGCAT_LINES = 8000
    private const val REPORT_LIMIT_BYTES = 2 * 1024 * 1024

    /** 与沙箱路由直接相关的小米包，逐个探测是否存在。 */
    private val XIAOMI_PACKAGES = listOf(
        "com.xiaomi.gamecenter.sdk.service",
        "com.xiaomi.gamecenter",
        "com.xiaomi.market",
        "com.xiaomi.mircs",
        "com.miui.msa.global"
    )

    /** 值得优先出现在日志里的 tag。 */
    private val LOG_HINTS = listOf(
        "PcpGameService", "PcpDiag", "MiGameSDK", "MiCommplatform", "GameCenterSDK",
        "Pine", "BlackBox", "Pvz2WebViewCompat", "AndroidRuntime", "libc", "ActivityManager"
    )

    /**
     * @brief 导出诊断文件。
     * @param context 应用上下文。
     * @return 已写出的文件与截断标记。
     */
    suspend fun export(context: Context): DebugLogResult = withContext(Dispatchers.IO) {
        val report = StringBuilder(64 * 1024)
        report.appendLine("PCP 诊断报告")
        report.appendLine("生成时间: ${stamp(System.currentTimeMillis())} (UTC${timeZoneOffset()})")
        report.appendLine()

        appendSection(report, "应用", ::describeApp, context)
        appendSection(report, "设备", ::describeDevice, context)
        appendSection(report, "小米相关包（宿主视角）", ::describeXiaomiHostPackages, context)
        appendSection(report, "小米相关包（沙箱视角）", ::describeXiaomiSandboxPackages, context)
        appendSection(report, "沙箱状态", ::describeSandbox, context)
        appendSection(report, "PCP 设置", ::describeSettings, context)
        appendSection(report, "视觉诊断（最近记录，调试模式开启时生成）", ::describeVisionDiagnostics, context)

        val (logText, truncated) = captureLogcat()
        report.appendLine("=".repeat(60))
        report.appendLine("LOGCAT（最近 $LOGCAT_LINES 行，仅本 UID）")
        report.appendLine("=".repeat(60))
        report.appendLine(logText)

        val folder = context.getExternalFilesDir(FOLDER) ?: File(context.filesDir, FOLDER)
        val baseName =
            "PCP-diag-${stamp(System.currentTimeMillis()).replace(':', '-').replace(' ', '_')}"
        val target = File(folder, "$baseName.zip")
        folder.mkdirs()
        val bytes = report.toString().toByteArray(Charsets.UTF_8)
        val clipped = bytes.size > REPORT_LIMIT_BYTES
        val reportBytes = if (clipped) bytes.copyOf(REPORT_LIMIT_BYTES) else bytes
        ZipOutputStream(FileOutputStream(target)).use { zip ->
            zip.putNextEntry(ZipEntry("report.txt"))
            zip.write(reportBytes)
            zip.closeEntry()
            val visionDir = File(context.filesDir, VisionDebugArtifacts.DIR_NAME)
            val files = visionDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name }.orEmpty()
            for (file in files.take(8)) {
                if (file.length() > 8L * 1024L * 1024L) continue
                zip.putNextEntry(ZipEntry("vision/${file.name}"))
                zip.write(file.readBytes())
                zip.closeEntry()
            }
            val templateText = VisionDiagnostics.lastTemplateText
            if (templateText.isNotEmpty()) {
                val templateBytes = templateText.toByteArray(Charsets.UTF_8)
                zip.putNextEntry(ZipEntry("vision/template.txt"))
                zip.write(
                    if (templateBytes.size > REPORT_LIMIT_BYTES) {
                        templateBytes.copyOf(REPORT_LIMIT_BYTES)
                    } else {
                        templateBytes
                    }
                )
                zip.closeEntry()
            }
        }
        Log.i(TAG, "debug report written: ${target.absolutePath} (${target.length()} bytes)")
        DebugLogResult(target, truncated || clipped)
    }

    /**
     * @brief 打开系统分享面板发送诊断文件。
     * @param context 应用上下文。
     * @param file 诊断文件。
     */
    fun share(context: Context, file: File) {
        val authority = context.packageName + ".blackbox.FileProvider"
        val uri = BlackBoxFileProvider.getUriForFile(context, authority, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "PCP 诊断日志")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(intent, "PCP 诊断日志").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        )
    }

    /** 采集失败不应打断整份报告。 */
    private inline fun appendSection(
        report: StringBuilder,
        title: String,
        block: (Context) -> List<String>,
        context: Context
    ) {
        report.appendLine("=".repeat(60))
        report.appendLine(title)
        report.appendLine("=".repeat(60))
        val lines = runCatching { block(context) }.getOrElse {
            listOf("采集失败: ${it.javaClass.simpleName}: ${it.message}")
        }
        lines.forEach { report.appendLine(it) }
        report.appendLine()
    }

    private fun describeApp(context: Context): List<String> {
        val out = mutableListOf<String>()
        val info = context.applicationInfo
        out += "包名: ${context.packageName}"
        val pkg = packageInfo(context, context.packageName)
        out += "版本: ${pkg?.versionName ?: "?"} (code=${pkg?.let(::versionCode) ?: "?"})"
        out += "可调试: ${(info.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0}"
        out += "进程: ${currentProcessName()}"
        out += "语言: ${Locale.getDefault().toLanguageTag()}"
        out += "沙箱内路由开关 hide_xiaomi_service=${readPref(context)}"
        return out
    }

    private fun describeDevice(context: Context): List<String> {
        val out = mutableListOf<String>()
        out += "厂商/品牌: ${Build.MANUFACTURER} / ${Build.BRAND}"
        out += "型号: ${Build.MODEL} (device=${Build.DEVICE}, product=${Build.PRODUCT})"
        out += "Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}, ${Build.VERSION.CODENAME})"
        out += "版本增量: ${Build.VERSION.INCREMENTAL}"
        out += "MIUI/HyperOS: ${prop("ro.miui.ui.version.name")} / ${prop("ro.mi.os.version.name")} / ${prop("ro.miui.ui.version.code")}"
        out += "系统 SDK 标识: ${prop("ro.product.mod_device")} ${prop("ro.miui.region")}"
        out += "ABI: ${Build.SUPPORTED_ABIS.joinToString()}"
        out += "屏幕: ${context.resources.displayMetrics.widthPixels}x${context.resources.displayMetrics.heightPixels} @${context.resources.displayMetrics.density}"
        return out
    }

    private fun describeXiaomiHostPackages(context: Context): List<String> =
        XIAOMI_PACKAGES.flatMap { name ->
            val info = packageInfo(context, name)
            if (info == null) {
                listOf("$name: 不存在")
            } else {
                listOf(
                    "$name: 存在, 版本 ${info.versionName} (code=${versionCode(info)}), " +
                        "系统应用=${(info.applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_SYSTEM != 0}, " +
                        "签名MD5=${signatureDigest(info)}"
                )
            }
        }

    private fun describeXiaomiSandboxPackages(context: Context): List<String> =
        XIAOMI_PACKAGES.map { name ->
            runCatching {
                val info = BlackBoxCore.getBPackageManager().getPackageInfo(name, 0, 0)
                if (info == null) "$name: 沙箱可见=false" else "$name: 沙箱可见=true, 版本 ${info.versionName}"
            }.getOrElse { "$name: 查询异常 ${it.javaClass.simpleName}: ${it.message}" }
        }

    private fun describeSandbox(context: Context): List<String> {
        val out = mutableListOf<String>()
        out += "宿主包: ${runCatching { BlackBoxCore.getHostPkg() }.getOrElse { "?" }}"
        out += "ABI 支持沙箱: ${Build.SUPPORTED_ABIS.any { it == "arm64-v8a" || it == "armeabi-v7a" }}"
        val apps = runCatching {
            BlackBoxCore.get().getInstalledApplications(0, 0)
                .filter { it.packageName != context.packageName }
        }.getOrElse { emptyList() }
        out += "沙箱内应用数: ${apps.size}"
        apps.take(12).forEach { app ->
            val info = runCatching { BlackBoxCore.getBPackageManager().getPackageInfo(app.packageName, 0, 0) }
                .getOrNull()
            out += "  - ${app.packageName} 版本=${info?.versionName ?: "?"} 源目录=${app.sourceDir}"
        }
        return out
    }

    private fun describeSettings(context: Context): List<String> {
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        return prefs.all.map { (key, value) -> "$key = $value" }.sorted()
    }

    /**
     * @brief 读取限额保存的视觉诊断 JSONL 记录。
     */
    private fun describeVisionDiagnostics(context: Context): List<String> {
        val out = mutableListOf<String>()
        out += "调试开关 vision_debug=${VisionDiagnostics.enabled}"
        val base = File(context.filesDir, VisionDiagnostics.FILE_NAME)
        val backup = File(context.filesDir, VisionDiagnostics.FILE_NAME + ".1")
        for (file in listOf(backup, base)) {
            if (!file.isFile) continue
            out += "--- ${file.name} (${file.length()} bytes) ---"
            val text = VisionDiagnostics.readRecent(file, 128 * 1024)
            val lines = text.lineSequence().filter { it.isNotBlank() }.toList()
            out += if (lines.size > 300) lines.takeLast(300) else lines
        }
        return out
    }

    /**
     * @brief 抓取一次 logcat 快照。未持有 READ_LOGS 时只能看到本 UID，这里正好覆盖 PCP 与 guest 进程。
     */
    private fun captureLogcat(): Pair<String, Boolean> {
        val process = runCatching {
            ProcessBuilder("logcat", "-d", "-v", "threadtime", "-t", LOGCAT_LINES.toString())
                .redirectErrorStream(true)
                .start()
        }.getOrNull() ?: return "无法启动 logcat" to false

        val text = runCatching {
            process.inputStream.bufferedReader().use { it.readText() }
        }.getOrElse { "读取 logcat 失败: ${it.javaClass.simpleName}" }
        runCatching { process.waitFor() }
        runCatching { process.destroy() }

        val lines = text.lineSequence().toList()
        val truncated = lines.size >= LOGCAT_LINES - 1
        val ordered = lines.sortedByDescending { line -> LOG_HINTS.count { line.contains(it) } }
        val tail = if (truncated) ordered.take(LOGCAT_LINES) else ordered
        return tail.joinToString("\n") to truncated
    }

    private fun packageInfo(context: Context, name: String): PackageInfo? = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(name, PackageManager.GET_SIGNATURES)
    }.getOrNull()

    private fun versionCode(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }

    private fun signatureDigest(info: PackageInfo): String = runCatching {
        @Suppress("DEPRECATION")
        val signature = info.signatures?.firstOrNull() ?: return "无"
        MessageDigest.getInstance("MD5").digest(signature.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }.getOrElse { "读取失败" }

    private fun currentProcessName(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { Application.getProcessName() }.getOrElse { "?" }
        } else "?"

    private fun readPref(context: Context): Boolean =
        runCatching {
            context.getSharedPreferences("settings", Context.MODE_PRIVATE)
                .getBoolean("hide_xiaomi_service", false)
        }.getOrDefault(false)

    private fun prop(key: String): String = runCatching {
        val clazz = Class.forName("android.os.SystemProperties")
        clazz.getMethod("get", String::class.java).invoke(null, key) as? String
    }.getOrNull()?.takeIf { it.isNotEmpty() } ?: "-"

    private fun stamp(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(millis))

    private fun timeZoneOffset(): String =
        SimpleDateFormat("Z", Locale.US).format(Date())
}
