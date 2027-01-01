package com.pcptoolkit.sandbox.proxy.record;

import android.content.Intent;
import android.os.Bundle;

import com.pcptoolkit.sandbox.utils.IntentExtrasCodec;


public class ProxyPendingRecord {
    public int userId;
    public Intent target;
    public byte[] targetExtras;

    public ProxyPendingRecord(Intent target, int userId) {
        this.userId = userId;
        this.target = target;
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
        record.targetExtras = intent.getByteArrayExtra("_B_|_P_target_extras_");
        return record;
    }

    @Override
    public String toString() {
        return "ProxyPendingActivityRecord{" +
                "mUserId=" + userId +
                ", mTarget=" + target +
                '}';
    }
}
