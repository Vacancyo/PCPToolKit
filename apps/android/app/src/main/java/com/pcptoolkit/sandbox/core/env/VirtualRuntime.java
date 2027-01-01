package com.pcptoolkit.sandbox.core.env;

import android.content.pm.ApplicationInfo;

import com.pcptoolkit.sandbox.mirror.android.ddm.MirrorDdmHandleAppName;
import com.pcptoolkit.sandbox.mirror.android.os.MirrorProcess;

public class VirtualRuntime {

    private static String initialPackageName;
    private static String processName;

    public static String getProcessName() {
        return processName;
    }

    public static String getInitialPackageName() {
        return initialPackageName;
    }

    public static void setupRuntime(String processName, ApplicationInfo appInfo) {
        if (VirtualRuntime.processName != null) {
            return;
        }
        initialPackageName = appInfo.packageName;
        VirtualRuntime.processName = processName;
        MirrorProcess.get().setArgV0(processName);
        MirrorDdmHandleAppName.get().setAppName(processName, 0);
    }
}
