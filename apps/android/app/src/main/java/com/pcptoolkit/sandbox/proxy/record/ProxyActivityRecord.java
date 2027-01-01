package com.pcptoolkit.sandbox.proxy.record;

import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.os.IBinder;

import com.pcptoolkit.sandbox.utils.IntentExtrasCodec;
import com.pcptoolkit.sandbox.compat.android.BundleCompat;


public class ProxyActivityRecord {
    private static final String EXTRA_TARGET_EXTRAS = "_B_|_target_extras_";
    public int userId;
    public ActivityInfo activityInfo;
    public Intent target;
    public IBinder activityRecord;
    public byte[] targetExtras;

    public ProxyActivityRecord(int userId, ActivityInfo activityInfo, Intent target, IBinder activityRecord) {
        this.userId = userId;
        this.activityInfo = activityInfo;
        this.target = target;
        this.activityRecord = activityRecord;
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

    public static Intent prepareTargetForIpc(Intent target) {
        if (target == null) {
            return null;
        }
        Intent prepared = new Intent(target);
        byte[] extras = IntentExtrasCodec.encode(prepared.getExtras());
        prepared.replaceExtras((Bundle) null);
        prepared.putExtra(EXTRA_TARGET_EXTRAS, extras);
        return prepared;
    }

    public static void saveStub(Intent shadow, Intent target, ActivityInfo activityInfo, IBinder activityRecord, int userId) {
        Intent targetForStub = new Intent(target);
        byte[] extras = targetForStub.getByteArrayExtra(EXTRA_TARGET_EXTRAS);
        if (extras == null) {
            extras = IntentExtrasCodec.encode(targetForStub.getExtras());
        }
        targetForStub.removeExtra(EXTRA_TARGET_EXTRAS);
        targetForStub.replaceExtras((Bundle) null);
        shadow.putExtra("_B_|_user_id_", userId);
        shadow.putExtra("_B_|_activity_info_", activityInfo);
        shadow.putExtra("_B_|_target_", targetForStub);
        shadow.putExtra(EXTRA_TARGET_EXTRAS, extras);
        BundleCompat.putBinder(shadow, "_B_|_activity_record_v_", activityRecord);
    }

    public static ProxyActivityRecord create(Intent intent) {
        int userId = intent.getIntExtra("_B_|_user_id_", 0);
        ActivityInfo activityInfo = intent.getParcelableExtra("_B_|_activity_info_");
        Intent target = intent.getParcelableExtra("_B_|_target_");
        IBinder activityRecord = BundleCompat.getBinder(intent, "_B_|_activity_record_v_");
        ProxyActivityRecord record =
                new ProxyActivityRecord(userId, activityInfo, target, activityRecord);
        record.targetExtras = intent.getByteArrayExtra(EXTRA_TARGET_EXTRAS);
        return record;
    }
}
