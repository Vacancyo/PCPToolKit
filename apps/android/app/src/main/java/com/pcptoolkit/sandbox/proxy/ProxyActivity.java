package com.pcptoolkit.sandbox.proxy;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.util.Log;

import androidx.annotation.Nullable;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.framework.hook.HookManager;
import com.pcptoolkit.sandbox.framework.service.HCallbackProxy;
import com.pcptoolkit.sandbox.proxy.record.ExternalActivityResultRecord;
import com.pcptoolkit.sandbox.proxy.record.ProxyActivityRecord;
import com.pcptoolkit.sandbox.utils.IntentSanitizer;
import com.pcptoolkit.sandbox.proxy.record.ProxyPendingRecord;
import com.pcptoolkit.sandbox.utils.Slog;

import java.lang.reflect.Method;


public class ProxyActivity extends Activity {
    public static final String TAG = "ProxyActivity";
    private static final int EXTERNAL_RESULT_REQUEST_CODE = 0x504350;
    private ExternalActivityResultRecord mExternalResult;

    
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ExternalActivityResultRecord externalResult =
                ExternalActivityResultRecord.create(getIntent());
        if (externalResult != null) {
            mExternalResult = externalResult;
            startExternalActivity(externalResult);
            return;
        }
        Log.d(TAG, "onCreate");
        finish();

        HookManager.get().checkEnv(HCallbackProxy.class);


        ProxyActivityRecord record = ProxyActivityRecord.create(getIntent());
        if (record.mTarget != null) {
            Application application = SandboxEngine.getApplication();
            if (application == null && record.mActivityInfo != null) {
                try {
                    SandboxActivityThread.currentActivityThread().bindApplication(
                            record.mActivityInfo.packageName,
                            record.mActivityInfo.processName
                    );
                    application = SandboxEngine.getApplication();
                } catch (Throwable error) {
                    Slog.e(TAG, "Unable to bind guest application", error);
                }
            }
            ClassLoader classLoader = application != null
                    ? application.getClassLoader()
                    : getClassLoader();
            record.restoreTargetExtras(classLoader);
            record.mTarget.setExtrasClassLoader(classLoader);
            IntentSanitizer.restoreSanitizedClassExtras(record.mTarget, classLoader);
            startActivity(record.mTarget);
            return;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        ExternalActivityResultRecord externalResult = mExternalResult;
        if (requestCode == EXTERNAL_RESULT_REQUEST_CODE && externalResult != null) {
            deliverExternalResult(externalResult, resultCode, data);
            finish();
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    private void startExternalActivity(ExternalActivityResultRecord result) {
        Intent target = result.target;
        Application application = SandboxEngine.getApplication();
        ClassLoader classLoader = application != null
                ? application.getClassLoader()
                : getClassLoader();
        result.restoreTargetExtras(classLoader);
        target.setExtrasClassLoader(classLoader);
        IntentSanitizer.restoreSanitizedClassExtras(target, classLoader);
        Slog.d(TAG, "Starting external result target: " + target);
        try {
            ExternalActivityResultRecord.beginDirectLaunch();
            startActivityForResult(target, EXTERNAL_RESULT_REQUEST_CODE);
        } catch (Throwable error) {
            Slog.e(TAG, "Unable to launch external Activity result bridge", error);
            deliverExternalResult(result, RESULT_CANCELED, null);
            finish();
        } finally {
            ExternalActivityResultRecord.endDirectLaunch();
        }
    }

    private void deliverExternalResult(
            ExternalActivityResultRecord result,
            int resultCode,
            Intent data
    ) {
        Activity target = null;
        try {
            target = SandboxActivityThread.getActivityByToken(result.resultTo);
        } catch (Throwable error) {
            Slog.e(TAG, "Unable to find virtual Activity for external result", error);
        }
        if (target == null) {
            return;
        }
        Bundle resultExtras = null;
        if (data != null) {
            data.setExtrasClassLoader(target.getClassLoader());
            try {
                resultExtras = data.getExtras();
            } catch (Throwable error) {
                Slog.e(TAG, "Unable to read external result extras", error);
            }
        }
        Slog.d(TAG, "Delivering external result to "
                + target.getClass().getName()
                + " requestCode=" + result.requestCode
                + " resultCode=" + resultCode
                + " extras=" + (resultExtras == null
                ? "null"
                : resultExtras.keySet().toString()));
        Activity activity = target;
        Intent resultData = data;
        if (resultData != null) {
            resultData.setExtrasClassLoader(activity.getClassLoader());
        }
        activity.runOnUiThread(() -> dispatchActivityResult(
                activity,
                result.resultWho,
                result.requestCode,
                resultCode,
                resultData
        ));
    }

    private static void dispatchActivityResult(
            Activity activity,
            String resultWho,
            int requestCode,
            int resultCode,
            Intent data
    ) {
        try {
            Method dispatch = Activity.class.getDeclaredMethod(
                    "dispatchActivityResult",
                    String.class,
                    int.class,
                    int.class,
                    Intent.class
            );
            dispatch.setAccessible(true);
            dispatch.invoke(activity, resultWho, requestCode, resultCode, data);
            return;
        } catch (Throwable ignored) {
        }
        try {
            Method callback = Activity.class.getDeclaredMethod(
                    "onActivityResult",
                    int.class,
                    int.class,
                    Intent.class
            );
            callback.setAccessible(true);
            callback.invoke(activity, requestCode, resultCode, data);
        } catch (Throwable error) {
            Slog.e(TAG, "Unable to dispatch external Activity result", error);
        }
    }

    @Override
    protected void onDestroy() {
        mExternalResult = null;
        super.onDestroy();
    }

    public static class P0 extends ProxyActivity {

    }

    public static class P1 extends ProxyActivity {

    }

    public static class P2 extends ProxyActivity {

    }

    public static class P3 extends ProxyActivity {

    }

    public static class P4 extends ProxyActivity {

    }

    public static class P5 extends ProxyActivity {

    }

    public static class P6 extends ProxyActivity {

    }

    public static class P7 extends ProxyActivity {

    }

    public static class P8 extends ProxyActivity {

    }

    public static class P9 extends ProxyActivity {

    }

    public static class P10 extends ProxyActivity {

    }

    public static class P11 extends ProxyActivity {

    }

    public static class P12 extends ProxyActivity {

    }

    public static class P13 extends ProxyActivity {

    }

    public static class P14 extends ProxyActivity {

    }

    public static class P15 extends ProxyActivity {

    }





    @Override
    protected void onStop() {
        super.onStop();
        if (!isChangingConfigurations() && mExternalResult == null) {
            try {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            } catch (Throwable error) {
                Slog.w(TAG, "Unable to clear guest orientation", error);
            }
        }
    }
}
