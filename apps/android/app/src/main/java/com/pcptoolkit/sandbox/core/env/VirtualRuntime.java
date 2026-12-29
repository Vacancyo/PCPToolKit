package com.pcptoolkit.sandbox.core.env;

import android.content.pm.ApplicationInfo;

import com.pcptoolkit.sandbox.mirror.android.ddm.MirrorDdmHandleAppName;
import com.pcptoolkit.sandbox.mirror.android.os.MirrorProcess;

public class VirtualRuntime {

    private static String sInitialPackageName;
    private static String sProcessName;

    public static String getProcessName() {
        return sProcessName;
    }

    public static String getInitialPackageName() {
        return sInitialPackageName;
    }

    public static void setupRuntime(String processName, ApplicationInfo appInfo) {
        if (sProcessName != null) {
            return;
        }
        sInitialPackageName = appInfo.packageName;
        sProcessName = processName;
        MirrorProcess.get().setArgV0(processName);
        MirrorDdmHandleAppName.get().setAppName(processName, 0);
    }
}
