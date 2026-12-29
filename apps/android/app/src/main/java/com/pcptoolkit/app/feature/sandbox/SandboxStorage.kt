package com.pcptoolkit.app.feature.sandbox

import com.pcptoolkit.sandbox.PcpSandboxRuntime
import java.io.File

/** 文件管理与脚本共享用户编号和原有目录映射。查询不创建或搬迁文件。 */
internal object SandboxStorage {
    const val USER = 0

    fun directory(pkg: String, area: SandboxFileArea): File {
        require(pkg.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+")))
        return when (area) {
            SandboxFileArea.APK -> PcpSandboxRuntime.getAppDirectory(pkg)
            SandboxFileArea.DATA -> PcpSandboxRuntime.getDataDirectory(pkg, USER)
            SandboxFileArea.EXTERNAL -> {
                checkNotNull(PcpSandboxRuntime.getExternalRoot()) { "外部存储不可用" }
                PcpSandboxRuntime.getExternalDataDirectory(pkg, USER)
            }
        }
    }

}
