package com.pcptoolkit.sandbox.core.system.am;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackage;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageManagerService;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageSettings;
import com.pcptoolkit.sandbox.core.system.pm.PackageMonitor;
import com.pcptoolkit.sandbox.entity.am.PendingResultData;
import com.pcptoolkit.sandbox.proxy.ProxyBroadcastReceiver;
import com.pcptoolkit.sandbox.utils.Slog;


public class BroadcastManager implements PackageMonitor {
    public static final String TAG = "BroadcastManager";

    public static final int TIMEOUT = 9000;

    public static final int MSG_TIME_OUT = 1;

    private static BroadcastManager broadcastManager;

    private final SandboxActivityManagerService ams;
    private final SandboxPackageManagerService pms;
    private final Map<String, List<BroadcastReceiver>> receivers = new HashMap<>();
    private final Map<String, PendingResultData> receiversData = new HashMap<>();

    private final Handler handler = new Handler(Looper.getMainLooper()) {
        @Override
        public void handleMessage(Message msg) {
            super.handleMessage(msg);
            switch (msg.what) {
                case MSG_TIME_OUT:
                    try {
                        PendingResultData data = (PendingResultData) msg.obj;
                        synchronized (receiversData) {
                            if (!receiversData.remove(data.broadcastToken, data)) break;
                        }
                        data.build().finish();
                        Slog.d(TAG, "Timeout Receiver: " + data);
                    } catch (Throwable ignore) {
                    }
                    break;
            }
        }
    };

    public static BroadcastManager startSystem(SandboxActivityManagerService ams, SandboxPackageManagerService pms) {
        if (broadcastManager == null) {
            synchronized (BroadcastManager.class) {
                if (broadcastManager == null) {
                    broadcastManager = new BroadcastManager(ams, pms);
                }
            }
        }
        return broadcastManager;
    }

    public BroadcastManager(SandboxActivityManagerService ams, SandboxPackageManagerService pms) {
        this.ams = ams;
        this.pms = pms;
    }

    public void startup() {
        pms.addPackageMonitor(this);
        List<SandboxPackageSettings> bPackageSettings = pms.getSandboxPackageSettings();
        for (SandboxPackageSettings bPackageSetting : bPackageSettings) {
            SandboxPackage bPackage = bPackageSetting.pkg;
            registerPackage(bPackage);
        }
    }

    private void registerPackage(SandboxPackage bPackage) {
        synchronized (receivers) {
            unregisterPackage(bPackage.packageName);
            Slog.d(TAG, "register: " + bPackage.packageName + ", size: " + bPackage.receivers.size());
            for (SandboxPackage.Activity receiver : bPackage.receivers) {
                List<SandboxPackage.ActivityIntentInfo> intents = receiver.intents;
                for (SandboxPackage.ActivityIntentInfo intent : intents) {
                    ProxyBroadcastReceiver proxyBroadcastReceiver = new ProxyBroadcastReceiver();
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            SandboxEngine.getContext().registerReceiver(proxyBroadcastReceiver, intent.intentFilter, Context.RECEIVER_EXPORTED);
                        } else {
                            SandboxEngine.getContext().registerReceiver(proxyBroadcastReceiver, intent.intentFilter);
                        }
                        addReceiver(bPackage.packageName, proxyBroadcastReceiver);
                    } catch (RuntimeException error) {
                        Slog.w(TAG, "Receiver registration failed for " + bPackage.packageName, error);
                    }
                }
            }
        }
    }

    private void addReceiver(String packageName, BroadcastReceiver receiver) {
        List<BroadcastReceiver> broadcastReceivers = receivers.get(packageName);
        if (broadcastReceivers == null) {
            broadcastReceivers = new ArrayList<>();
            receivers.put(packageName, broadcastReceivers);
        }
        broadcastReceivers.add(receiver);
    }

    public void sendBroadcast(PendingResultData pendingResultData) {
        synchronized (receiversData) {
            
            PendingResultData previous = receiversData.put(pendingResultData.broadcastToken, pendingResultData);
            if (previous != null) handler.removeMessages(MSG_TIME_OUT, previous);
            Message obtain = Message.obtain(handler, MSG_TIME_OUT, pendingResultData);
            handler.sendMessageDelayed(obtain, TIMEOUT);
        }
    }

    private PendingResultData takeBroadcast(String token) {
        synchronized (receiversData) {
            PendingResultData removed = receiversData.remove(token);
            if (removed != null) handler.removeMessages(MSG_TIME_OUT, removed);
            return removed;
        }
    }

    public void finishBroadcast(PendingResultData data) {
        if (data != null) takeBroadcast(data.broadcastToken);
    }

    public void finishUndelivered(PendingResultData data) {
        PendingResultData removed = takeBroadcast(data.broadcastToken);
        if (removed != null) {
            try { removed.build().finish(); }
            catch (RuntimeException error) { Slog.w(TAG, "Unable to finish broadcast", error); }
        }
    }

    private void unregisterPackage(String packageName) {
        List<BroadcastReceiver> receivers = this.receivers.remove(packageName);
        if (receivers == null) return;
        for (BroadcastReceiver receiver : receivers) {
            try {
                SandboxEngine.getContext().unregisterReceiver(receiver);
            } catch (RuntimeException error) {
                Slog.w(TAG, "Receiver unregister failed for " + packageName, error);
            }
        }
    }

    @Override
    public void onPackageUninstalled(String packageName, boolean removeApp, int userId) {
        if (removeApp) {
            synchronized (receivers) { unregisterPackage(packageName); }
        }
    }

    @Override
    public void onPackageInstalled(String packageName, int userId) {
        synchronized (receivers) {
            SandboxPackageSettings bPackageSetting = pms.getSandboxPackageSetting(packageName);
            if (bPackageSetting != null) {
                registerPackage(bPackageSetting.pkg);
            } else {
                unregisterPackage(packageName);
            }
        }
    }
}
