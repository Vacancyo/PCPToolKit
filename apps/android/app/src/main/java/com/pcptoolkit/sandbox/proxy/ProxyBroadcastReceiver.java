package com.pcptoolkit.sandbox.proxy;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.RemoteException;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.entity.am.PendingResultData;
import com.pcptoolkit.sandbox.proxy.record.ProxyBroadcastRecord;


public class ProxyBroadcastReceiver extends BroadcastReceiver {
    public static final String TAG = "ProxyBroadcastReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        intent.setExtrasClassLoader(context.getClassLoader());
        ProxyBroadcastRecord record = ProxyBroadcastRecord.create(intent);
        if (record.intent == null) {
            return;
        }
        PendingResult pendingResult = goAsync();
        try {
            SandboxEngine.getSandboxActivityManager().scheduleBroadcastReceiver(record.intent, new PendingResultData(pendingResult), record.userId);
        } catch (RemoteException e) {
            pendingResult.finish();
        }
    }
}