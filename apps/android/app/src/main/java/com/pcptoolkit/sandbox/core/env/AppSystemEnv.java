package com.pcptoolkit.sandbox.core.env;

import android.content.ComponentName;

import java.util.ArrayList;
import java.util.List;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.compat.pvz2.Pvz2GameServiceCompat;


public class AppSystemEnv {
    private static final List<String> systemPackages = new ArrayList<>();
    private static final List<String> suPackages = new ArrayList<>();


    static {
        systemPackages.add("android");
        systemPackages.add("com.google.android.webview");
        systemPackages.add("com.google.android.webview.dev");
        systemPackages.add("com.google.android.webview.beta");
        systemPackages.add("com.google.android.webview.canary");
        systemPackages.add("com.android.webview");
        systemPackages.add("com.android.camera");
        systemPackages.add("com.android.talkback");
        systemPackages.add("com.miui.gallery");

        
        systemPackages.add("com.google.android.inputmethod.latin");

        // Browsers may handle game links and authorization.
        systemPackages.add("com.sec.android.app.sbrowser");
        systemPackages.add("com.android.chrome");
        

        
        systemPackages.add("com.huawei.webview");

        
        systemPackages.add("com.coloros.safecenter");

        
        suPackages.add("com.noshufou.android.su");
        suPackages.add("com.noshufou.android.su.elite");
        suPackages.add("eu.chainfire.supersu");
        suPackages.add("com.koushikdutta.superuser");
        suPackages.add("com.thirdparty.superuser");
        suPackages.add("com.yellowes.su");
    }

    public static boolean isOpenPackage(String packageName) {
        return systemPackages.contains(packageName) || Pvz2GameServiceCompat.isHostXiaomiGameService(packageName);
    }

    public static boolean isOpenPackage(ComponentName componentName) {
        return componentName != null && isOpenPackage(componentName.getPackageName());
    }

    public static boolean isBlackPackage(String packageName) {
        if (SandboxEngine.get().isHideRoot() && suPackages.contains(packageName)) {
            return true;
        }
        return false;
    }

}
