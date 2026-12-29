package com.pcptoolkit.sandbox.proxy.record;

import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.os.IBinder;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.proxy.ProxyManifest;
import com.pcptoolkit.sandbox.utils.ExternalCallerIdentityCompat;
import com.pcptoolkit.sandbox.utils.IntentExtrasCodec;
import com.pcptoolkit.sandbox.compat.android.BundleCompat;

/**
 * Carries an external Activity result back to a virtual Activity.
 */
public final class ExternalActivityResultRecord {
    private static final String EXTRA_TARGET = "_B_|_external_target_";
    private static final String EXTRA_TARGET_EXTRAS = "_B_|_external_target_extras_";
    private static final String EXTRA_RESULT_TO = "_B_|_external_result_to_";
    private static final String EXTRA_RESULT_WHO = "_B_|_external_result_who_";
    private static final String EXTRA_REQUEST_CODE = "_B_|_external_request_code_";
    private static final ThreadLocal<Boolean> sDirectLaunch = new ThreadLocal<>();

    public final Intent target;
    public final IBinder resultTo;
    public final String resultWho;
    public final int requestCode;
    private byte[] targetExtras;

    private ExternalActivityResultRecord(
            Intent target,
            IBinder resultTo,
            String resultWho,
            int requestCode
    ) {
        this.target = target;
        this.resultTo = resultTo;
        this.resultWho = resultWho;
        this.requestCode = requestCode;
    }

    public void restoreTargetExtras(ClassLoader classLoader) {
        if (target == null || targetExtras == null) {
            return;
        }
        Bundle extras = IntentExtrasCodec.decode(targetExtras, classLoader);
        if (extras != null) {
            target.replaceExtras(extras);
            target.setExtrasClassLoader(classLoader);
        }
        targetExtras = null;
    }

    public static Intent createBridgeIntent(
            Intent target,
            IBinder resultTo,
            String resultWho,
            int requestCode
    ) {
        int appPid = SandboxEngine.getAppPid();
        if (target == null || resultTo == null || appPid < 0) {
            return null;
        }
        Intent targetForBridge = new Intent(target);
        ExternalCallerIdentityCompat.apply(targetForBridge);
        Bundle targetBundle = targetForBridge.getExtras();
        byte[] extras = IntentExtrasCodec.encode(targetBundle);
        targetForBridge.replaceExtras((Bundle) null);
        Intent bridge = new Intent();
        bridge.setComponent(new ComponentName(
                SandboxEngine.getHostPkg(),
                ProxyManifest.TransparentProxyActivity(appPid)
        ));
        bridge.putExtra(EXTRA_TARGET, targetForBridge);
        bridge.putExtra(EXTRA_TARGET_EXTRAS, extras);
        BundleCompat.putBinder(bridge, EXTRA_RESULT_TO, resultTo);
        bridge.putExtra(EXTRA_RESULT_WHO, resultWho);
        bridge.putExtra(EXTRA_REQUEST_CODE, requestCode);
        return bridge;
    }

    public static ExternalActivityResultRecord create(Intent bridge) {
        if (bridge == null) {
            return null;
        }
        Intent target = bridge.getParcelableExtra(EXTRA_TARGET);
        IBinder resultTo = BundleCompat.getBinder(bridge, EXTRA_RESULT_TO);
        if (target == null || resultTo == null) {
            return null;
        }
        ExternalActivityResultRecord record = new ExternalActivityResultRecord(
                target,
                resultTo,
                bridge.getStringExtra(EXTRA_RESULT_WHO),
                bridge.getIntExtra(EXTRA_REQUEST_CODE, -1)
        );
        record.targetExtras = bridge.getByteArrayExtra(EXTRA_TARGET_EXTRAS);
        return record;
    }

    public static void beginDirectLaunch() {
        sDirectLaunch.set(Boolean.TRUE);
    }

    public static boolean isDirectLaunch() {
        return Boolean.TRUE.equals(sDirectLaunch.get());
    }

    public static boolean consumeDirectLaunch() {
        boolean direct = isDirectLaunch();
        if (direct) {
            sDirectLaunch.remove();
        }
        return direct;
    }

    public static void endDirectLaunch() {
        sDirectLaunch.remove();
    }
}
