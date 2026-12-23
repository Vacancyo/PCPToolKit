/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * @file SandboxRepository.kt
 * @brief 沙箱应用导入、列表与启动操作。
 */
package com.pcptoolkit.app.feature.sandbox

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import androidx.core.graphics.drawable.toBitmap
import top.niunaijun.blackbox.BlackBoxCore
import java.io.File
import java.util.Locale

/**
 * @brief 沙箱中已安装应用的展示信息。
 */
data class SandboxApp(
    val packageName: String,
    val label: String,
    val versionName: String?,
    val icon: Bitmap?
)

/**
 * @brief 沙箱 APK 导入结果。
 */
data class SandboxInstallResult(
    val success: Boolean,
    val packageName: String?,
    val message: String?
)

/**
 * @brief 沙箱应用启动结果。
 */
sealed interface SandboxLaunchResult {
    data object Launched : SandboxLaunchResult
    data object NoLaunchActivity : SandboxLaunchResult
    data object NotInstalled : SandboxLaunchResult
    data class Failed(val message: String?) : SandboxLaunchResult
}

/**
 * @brief 对 BlackBox 容器能力的轻量封装。
 */
object SandboxRepository {
    private const val SANDBOX_USER_ID = 0
    private const val PREFS_NAME = "sandbox_app_selection"
    private const val KEY_PRIMARY_PACKAGE = "primary_package"
    private const val PVZ2_PACKAGE_PREFIX = "com.popcap.pvz2"

    /**
     * @brief 当前设备是否有容器内核支持的 CPU 架构。
     */
    fun isSupported(): Boolean = Build.SUPPORTED_ABIS.any {
        it == "arm64-v8a" || it == "armeabi-v7a"
    }

    /**
     * @brief 获取沙箱中的主应用。
     */
    fun getInstalledApp(): SandboxApp? = selectInstalledApp(getInstalledApps())

    /**
     * @brief 从一次已扫描的应用列表快照中选择主应用，避免重复扫描。
     */
    fun selectInstalledApp(apps: List<SandboxApp>): SandboxApp? {
        if (apps.isEmpty()) return null
        val primaryPackage = preferences().getString(KEY_PRIMARY_PACKAGE, null)
        return selectPrimaryApp(apps, primaryPackage, ::canLaunch)
    }

    /**
     * @brief 列出沙箱中的用户应用。
     */
    fun getInstalledApps(): List<SandboxApp> {
        if (!isSupported()) return emptyList()
        return runCatching {
            val hostPackage = BlackBoxCore.getHostPkg()
            BlackBoxCore.get()
                .getInstalledApplications(0, SANDBOX_USER_ID)
                .asSequence()
                .filter { info ->
                    info.packageName != hostPackage &&
                        (info.flags and ApplicationInfo.FLAG_SYSTEM) == 0 &&
                        isPvz2Package(info.packageName)
                }
                .map { info -> info.toSandboxApp() }
                .sortedBy { it.label.lowercase(Locale.getDefault()) }
                .toList()
        }.getOrDefault(emptyList())
    }

    /**
     * @brief 将 SAF 中的 APK 安装到沙箱。
     */
    fun install(
        context: Context,
        uri: Uri,
        allowAdditional: Boolean = false
    ): SandboxInstallResult {
        if (!isSupported()) {
            return SandboxInstallResult(false, null, "unsupported_abi")
        }
        if (!allowAdditional && getInstalledApp() != null) {
            return SandboxInstallResult(false, null, "already_installed")
        }
        return runCatching {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val staged = stageApk(context, "pcp_install")
            try {
                val source = context.contentResolver.openInputStream(uri)
                    ?: return@runCatching SandboxInstallResult(
                        false,
                        null,
                        "openInputStream returned null"
                    )
                source.use { input ->
                    staged.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                val archivePackage = BlackBoxCore.getPackageManager()
                    .getPackageArchiveInfo(staged.absolutePath, 0)
                    ?.packageName
                    ?: return@runCatching SandboxInstallResult(
                        false,
                        null,
                        "getPackageArchiveInfo error"
                    )
                if (!isPvz2Package(archivePackage)) {
                    return@runCatching SandboxInstallResult(
                        false,
                        archivePackage,
                        "unsupported_package"
                    )
                }
                val result = BlackBoxCore.get().installPackageAsUser(
                    staged,
                    SANDBOX_USER_ID
                )
                if (result.success && !allowAdditional && result.packageName != null) {
                    preferences()
                        .edit()
                        .putString(KEY_PRIMARY_PACKAGE, result.packageName)
                        .apply()
                }
                SandboxInstallResult(
                    success = result.success,
                    packageName = result.packageName,
                    message = result.msg
                )
            } finally {
                staged.delete()
            }
        }.getOrElse { error ->
            SandboxInstallResult(
                success = false,
                packageName = null,
                message = error.message ?: error.javaClass.simpleName
            )
        }
    }

    /**
     * @brief 用新的 APK 覆盖当前沙箱应用的包体，同时保留用户数据。
     */
    fun update(
        context: Context,
        uri: Uri,
        expectedPackageName: String
    ): SandboxInstallResult {
        if (!isSupported()) {
            return SandboxInstallResult(false, null, "unsupported_abi")
        }
        if (!BlackBoxCore.get().isInstalled(expectedPackageName, SANDBOX_USER_ID)) {
            return SandboxInstallResult(false, null, "not_installed")
        }
        return runCatching {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val staged = stageApk(context, "pcp_update")
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: return@runCatching SandboxInstallResult(
                        false,
                        null,
                        "openInputStream returned null"
                    )
                input.use { source ->
                    staged.outputStream().use { target ->
                        source.copyTo(target)
                    }
                }
                val archivePackage = BlackBoxCore.getPackageManager()
                    .getPackageArchiveInfo(staged.absolutePath, 0)
                    ?.packageName
                    ?: return@runCatching SandboxInstallResult(
                        false,
                        null,
                        "getPackageArchiveInfo error"
                    )
                if (archivePackage != expectedPackageName) {
                    return@runCatching SandboxInstallResult(
                        false,
                        archivePackage,
                        "package_mismatch"
                    )
                }
                if (!isPvz2Package(archivePackage)) {
                    return@runCatching SandboxInstallResult(
                        false,
                        archivePackage,
                        "unsupported_package"
                    )
                }
                val result = BlackBoxCore.get().installPackageAsUser(
                    staged,
                    SANDBOX_USER_ID
                )
                SandboxInstallResult(
                    success = result.success,
                    packageName = result.packageName,
                    message = result.msg
                )
            } finally {
                staged.delete()
            }
        }.getOrElse { error ->
            SandboxInstallResult(
                success = false,
                packageName = null,
                message = error.message ?: error.javaClass.simpleName
            )
        }
    }

    /**
     * @brief 启动沙箱应用。
     */
    fun canLaunch(packageName: String): Boolean = runCatching {
        BlackBoxCore.get().let { core ->
            core.isInstalled(packageName, SANDBOX_USER_ID) &&
                BlackBoxCore.getBPackageManager()
                    .getLaunchIntentForPackage(packageName, SANDBOX_USER_ID) != null
        }
    }.getOrDefault(false)

    /**
     * @brief 启动沙箱应用并区分失败原因。
     */
    fun launch(packageName: String): SandboxLaunchResult = runCatching {
        val core = BlackBoxCore.get()
        when {
            !core.isInstalled(packageName, SANDBOX_USER_ID) ->
                SandboxLaunchResult.NotInstalled
            BlackBoxCore.getBPackageManager()
                .getLaunchIntentForPackage(packageName, SANDBOX_USER_ID) == null ->
                SandboxLaunchResult.NoLaunchActivity
            core.launchApk(packageName, SANDBOX_USER_ID) ->
                SandboxLaunchResult.Launched
            else ->
                SandboxLaunchResult.Failed(null)
        }
    }.getOrElse { error ->
        SandboxLaunchResult.Failed(error.message ?: error.javaClass.simpleName)
    }

    /**
     * @brief 从沙箱当前用户中卸载应用。
     */
    fun uninstall(packageName: String) {
        runCatching {
            BlackBoxCore.get().uninstallPackageAsUser(packageName, SANDBOX_USER_ID)
            if (preferences().getString(KEY_PRIMARY_PACKAGE, null) == packageName) {
                preferences().edit().remove(KEY_PRIMARY_PACKAGE).apply()
            }
        }
    }

    private fun preferences() =
        BlackBoxCore.getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun stageApk(context: Context, prefix: String): File =
        File(context.cacheDir, "${prefix}_${System.currentTimeMillis()}.apk")

    private fun isPvz2Package(packageName: String): Boolean =
        packageName.startsWith(PVZ2_PACKAGE_PREFIX)

    private fun ApplicationInfo.toSandboxApp(): SandboxApp {
        val packageManager = BlackBoxCore.getPackageManager()
        val manifestLabel = runCatching {
            packageManager.getApplicationLabel(this).toString()
        }.getOrNull()
        val appLabel = manifestLabel
            ?.takeIf { it.isNotBlank() && it != name && it != packageName }
            ?: packageName
        val icon = runCatching {
            packageManager.getApplicationIcon(this).toBitmap(
                width = ICON_SIZE,
                height = ICON_SIZE,
                config = Bitmap.Config.ARGB_8888
            )
        }.getOrNull()
        val versionName = runCatching {
            BlackBoxCore.getBPackageManager()
                .getPackageInfo(packageName, 0, SANDBOX_USER_ID)
                .versionName
        }.getOrNull()
        return SandboxApp(
            packageName = packageName,
            label = appLabel,
            versionName = versionName,
            icon = icon
        )
    }

    private const val ICON_SIZE = 128
}

/**
 * @brief 主应用选择规则：已记住的主应用优先，其次首个可启动应用，最后回退列表首项。
 */
internal fun selectPrimaryApp(
    apps: List<SandboxApp>,
    primaryPackage: String?,
    canLaunch: (String) -> Boolean
): SandboxApp? {
    if (apps.isEmpty()) return null
    return apps.firstOrNull { it.packageName == primaryPackage }
        ?: apps.firstOrNull { canLaunch(it.packageName) }
        ?: apps.first()
}
