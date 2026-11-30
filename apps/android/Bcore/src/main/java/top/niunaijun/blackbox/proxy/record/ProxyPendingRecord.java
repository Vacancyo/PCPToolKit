package top.niunaijun.blackbox.proxy.record;

import android.content.Intent;
import android.os.Bundle;

import top.niunaijun.blackbox.utils.IntentExtrasCodec;


public class ProxyPendingRecord {
    public int mUserId;
    public Intent mTarget;
    public byte[] mTargetExtras;

    public ProxyPendingRecord(Intent target, int userId) {
        mUserId = userId;
        mTarget = target;
    }

    public void restoreTargetExtras(ClassLoader classLoader) {
        if (mTarget == null || mTargetExtras == null) {
            return;
        }
        Bundle extras = IntentExtrasCodec.decode(mTargetExtras, classLoader);
        if (extras != null) {
            mTarget.replaceExtras(extras);
            mTarget.setExtrasClassLoader(classLoader);
        }
        mTargetExtras = null;
    }

    public static void saveStub(Intent shadow, Intent target, int userId) {
        Intent targetForStub = new Intent(target);
        byte[] extras = IntentExtrasCodec.encode(targetForStub.getExtras());
        targetForStub.replaceExtras((Bundle) null);
        shadow.putExtra("_B_|_P_user_id_", userId);
        shadow.putExtra("_B_|_P_target_", targetForStub);
        shadow.putExtra("_B_|_P_target_extras_", extras);
    }

    public static ProxyPendingRecord create(Intent intent) {
        int userId = intent.getIntExtra("_B_|_P_user_id_", 0);
        Intent target = intent.getParcelableExtra("_B_|_P_target_");
        ProxyPendingRecord record = new ProxyPendingRecord(target, userId);
        record.mTargetExtras = intent.getByteArrayExtra("_B_|_P_target_extras_");
        return record;
    }

    @Override
    public String toString() {
        return "ProxyPendingActivityRecord{" +
                "mUserId=" + mUserId +
                ", mTarget=" + mTarget +
                '}';
    }
}
