package top.niunaijun.blackbox.proxy;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.util.Log;

import androidx.annotation.Nullable;

import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.app.BActivityThread;
import top.niunaijun.blackbox.fake.hook.HookManager;
import top.niunaijun.blackbox.fake.service.HCallbackProxy;
import top.niunaijun.blackbox.proxy.record.ExternalActivityResultRecord;
import top.niunaijun.blackbox.proxy.record.ProxyActivityRecord;
import top.niunaijun.blackbox.utils.IntentSanitizer;
import top.niunaijun.blackbox.proxy.record.ProxyPendingRecord;
import top.niunaijun.blackbox.utils.Slog;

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
            Application application = BlackBoxCore.getApplication();
            if (application == null && record.mActivityInfo != null) {
                try {
                    BActivityThread.currentActivityThread().bindApplication(
                            record.mActivityInfo.packageName,
                            record.mActivityInfo.processName
                    );
                    application = BlackBoxCore.getApplication();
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
        Application application = BlackBoxCore.getApplication();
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
            target = BActivityThread.getActivityByToken(result.resultTo);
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

    public static class P16 extends ProxyActivity {

    }

    public static class P17 extends ProxyActivity {

    }

    public static class P18 extends ProxyActivity {

    }

    public static class P19 extends ProxyActivity {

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

    public static class P20 extends ProxyActivity {

    }

    public static class P21 extends ProxyActivity {

    }

    public static class P22 extends ProxyActivity {

    }

    public static class P23 extends ProxyActivity {

    }

    public static class P24 extends ProxyActivity {

    }

    public static class P25 extends ProxyActivity {

    }

    public static class P26 extends ProxyActivity {

    }

    public static class P27 extends ProxyActivity {

    }

    public static class P28 extends ProxyActivity {

    }

    public static class P29 extends ProxyActivity {

    }

    public static class P30 extends ProxyActivity {

    }

    public static class P31 extends ProxyActivity {

    }

    public static class P32 extends ProxyActivity {

    }

    public static class P33 extends ProxyActivity {

    }

    public static class P34 extends ProxyActivity {

    }

    public static class P35 extends ProxyActivity {

    }

    public static class P36 extends ProxyActivity {

    }

    public static class P37 extends ProxyActivity {

    }

    public static class P38 extends ProxyActivity {

    }

    public static class P39 extends ProxyActivity {

    }

    public static class P40 extends ProxyActivity {

    }

    public static class P41 extends ProxyActivity {

    }

    public static class P42 extends ProxyActivity {

    }

    public static class P43 extends ProxyActivity {

    }

    public static class P44 extends ProxyActivity {

    }

    public static class P45 extends ProxyActivity {

    }

    public static class P46 extends ProxyActivity {

    }

    public static class P47 extends ProxyActivity {

    }

    public static class P48 extends ProxyActivity {

    }

    public static class P49 extends ProxyActivity {

    }
}
