package com.pcptoolkit.sandbox.utils;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;

import java.security.MessageDigest;

import com.pcptoolkit.sandbox.app.SandboxActivityThread;

/**
 * Supplies the guest caller identity to external SDKs that support cloud/sandbox callers.
 */
public final class ExternalCallerIdentityCompat {
    private static final String REQUEST_EXTRA = "com.taptap.sdk.request";
    private static final String REQUEST_FROM_CLOUD = "from_cloud_play";
    private static final String EXTRA_CALLER_PACKAGE =
            "com.taptap.game.cloud.EXTRA_CLOUD_GAME_PACKAGE_NAME";
    private static final String EXTRA_CALLER_SIGNATURE =
            "com.taptap.game.cloud.EXTRA_CLOUD_GAME_PACKAGE_SIGN";

    private ExternalCallerIdentityCompat() {
    }

    public static void apply(Intent target) {
        Bundle request = target.getBundleExtra(REQUEST_EXTRA);
        Context context = SandboxActivityThread.getApplication();
        String packageName = SandboxActivityThread.getAppPackageName();
        if (request == null || context == null || packageName == null) {
            return;
        }
        String signature = getSignatureMd5(context, packageName);
        if (signature == null) {
            return;
        }
        request.putBoolean(REQUEST_FROM_CLOUD, true);
        target.putExtra(EXTRA_CALLER_PACKAGE, packageName);
        target.putExtra(EXTRA_CALLER_SIGNATURE, signature);
        target.putExtra(REQUEST_EXTRA, request);
    }

    private static String getSignatureMd5(Context context, String packageName) {
        try {
            PackageInfo info = context.getPackageManager()
                    .getPackageInfo(packageName, PackageManager.GET_SIGNATURES);
            if (info.signatures == null || info.signatures.length == 0) {
                return null;
            }
            byte[] digest = MessageDigest.getInstance("MD5")
                    .digest(info.signatures[0].toByteArray());
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte item : digest) {
                result.append(String.format("%02x", item & 0xff));
            }
            return result.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }
}
