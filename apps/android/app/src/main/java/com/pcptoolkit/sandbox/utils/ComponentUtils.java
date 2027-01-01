package com.pcptoolkit.sandbox.utils;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ComponentInfo;

import java.util.Objects;

import com.pcptoolkit.sandbox.SandboxEngine;

import static android.content.pm.ActivityInfo.LAUNCH_SINGLE_INSTANCE;

public class ComponentUtils {

    public static boolean isRequestInstall(Intent intent) {
        return "application/vnd.android.package-archive".equals(intent.getType());
    }

    public static boolean isSelf(Intent intent) {
        ComponentName component = intent.getComponent();
        if (component == null || SandboxEngine.getAppPackageName() == null) return false;
        return component.getPackageName().equals(SandboxEngine.getAppPackageName());
    }

    public static boolean isSelf(Intent[] intent) {
        for (Intent intent1 : intent) {
            if (!isSelf(intent1)) return false;
        }
        return true;
    }

    public static String getTaskAffinity(ActivityInfo info) {
        if (info.launchMode == LAUNCH_SINGLE_INSTANCE) {
            return "-SingleInstance-" + info.packageName + "/" + info.name;
        } else if (info.taskAffinity == null && info.applicationInfo.taskAffinity == null) {
            return info.packageName;
        } else if (info.taskAffinity != null) {
            return info.taskAffinity;
        }
        return info.applicationInfo.taskAffinity;
    }

    public static boolean intentFilterEquals(Intent a, Intent b) {
        if (a == null || b == null) return true;
        if (!Objects.equals(a.getAction(), b.getAction())) return false;
        if (!Objects.equals(a.getData(), b.getData())) return false;
        if (!Objects.equals(a.getType(), b.getType())) return false;
        Object pkgA = a.getPackage();
        ComponentName compA = a.getComponent();
        if (pkgA == null && compA != null) pkgA = compA.getPackageName();
        String pkgB = b.getPackage();
        ComponentName compB = b.getComponent();
        if (pkgB == null && compB != null) pkgB = compB.getPackageName();
        if (!Objects.equals(pkgA, pkgB)) return false;
        if (!Objects.equals(compA, compB)) return false;
        return Objects.equals(a.getCategories(), b.getCategories());
    }

    public static String getProcessName(ComponentInfo componentInfo) {
        String processName = componentInfo.processName;
        if (processName == null) {
            processName = componentInfo.packageName;
            componentInfo.processName = processName;
        }
        return processName;
    }


    public static ComponentName toComponentName(ComponentInfo componentInfo) {
        return new ComponentName(componentInfo.packageName, componentInfo.name);
    }
}
