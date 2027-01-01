package com.pcptoolkit.sandbox.app.dispatcher;

import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.IBinder;

import java.util.ArrayList;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.entity.ServiceRecord;
import com.pcptoolkit.sandbox.core.system.am.ServiceLifecyclePolicy;
import com.pcptoolkit.sandbox.entity.UnbindRecord;
import com.pcptoolkit.sandbox.proxy.record.ProxyServiceRecord;

import static android.app.Service.START_NOT_STICKY;



public class AppServiceDispatcher {
    public static final String TAG = "AppServiceDispatcher";

    private static final AppServiceDispatcher INSTANCE = new AppServiceDispatcher();

    private final Map<Intent.FilterComparison, ServiceRecord> service = new ConcurrentHashMap<>();

    public static AppServiceDispatcher get() {
        return INSTANCE;
    }

    private final Handler handler = SandboxEngine.get().getHandler();

    public IBinder onBind(Intent proxyIntent) {
        if (proxyIntent == null) return null;
        ProxyServiceRecord serviceRecord = ProxyServiceRecord.create(proxyIntent);
        Intent intent = serviceRecord.serviceIntent;
        ServiceInfo serviceInfo = serviceRecord.serviceInfo;

        if (intent == null || serviceInfo == null || serviceRecord.token == null)
            return null;



        // Validate the live server token before allocating a guest service.
        UnbindRecord state = SandboxEngine.getSandboxActivityManager().onServiceUnbind(proxyIntent, serviceRecord.userId);
        if (state == null) return null;
        Service service = getOrCreateService(serviceRecord);
        if (service == null)
            return null;
        intent.setExtrasClassLoader(service.getClassLoader());

        ServiceRecord record = findRecord(intent);
        record.setProxyIntent(proxyIntent);
        record.incrementAndGetBindCount(intent);
        if (record.hasBinder(intent)) {
            if (record.isRebind()) {
                service.onRebind(intent);
                record.setRebind(false);
            }
            return record.getBinder(intent);
        }

        try {
            IBinder iBinder = service.onBind(intent);
            record.addBinder(intent, iBinder);
            return iBinder;
        } catch (Throwable e) {
            e.printStackTrace();
        }
        return null;
    }

    public int onStartCommand(Intent proxyIntent, int flags, int startId) {
        if (proxyIntent == null) return START_NOT_STICKY;
        ProxyServiceRecord stubRecord = ProxyServiceRecord.create(proxyIntent);
        if (stubRecord.serviceIntent == null || stubRecord.serviceInfo == null) {
            return START_NOT_STICKY;
        }


        UnbindRecord state = SandboxEngine.getSandboxActivityManager().onServiceUnbind(proxyIntent, stubRecord.userId);
        if (state == null || !ServiceLifecyclePolicy.acceptsStart(state.getStartId(), stubRecord.startId)) return START_NOT_STICKY;
        Service service = getOrCreateService(stubRecord);
        if (service == null)
            return START_NOT_STICKY;
        stubRecord.serviceIntent.setExtrasClassLoader(service.getClassLoader());
        ServiceRecord record = findRecord(stubRecord.serviceIntent);
        record.setProxyIntent(proxyIntent);
        record.setStartId(Math.max(record.getStartId(), stubRecord.startId));
        try {
            int i = service.onStartCommand(stubRecord.serviceIntent, flags, stubRecord.startId);
            SandboxEngine.getSandboxActivityManager().onStartCommand(proxyIntent, stubRecord.userId);
            return i;
        } catch (Throwable e) {
            e.printStackTrace();
        }
        return START_NOT_STICKY;
    }

    public void onDestroy() {
        for (ServiceRecord record : new ArrayList<>(service.values())) {
            destroy(record, record.getProxyIntent());
        }
    }

    public void onConfigurationChanged(Configuration newConfig) {
        if (service.size() > 0) {
            for (ServiceRecord record : service.values()) {
                try {
                    record.getService().onConfigurationChanged(newConfig);
                } catch (Throwable e) {
                    e.printStackTrace();
                }
            }
        }

    }

    public void onLowMemory() {
        if (service.size() > 0) {
            for (ServiceRecord record : service.values()) {
                try {
                    record.getService().onLowMemory();
                } catch (Throwable e) {
                    e.printStackTrace();
                }
            }
        }

    }

    public void onTrimMemory(int level) {
        if (service.size() > 0) {
            for (ServiceRecord record : service.values()) {
                try {
                    record.getService().onTrimMemory(level);
                } catch (Throwable e) {
                    e.printStackTrace();
                }
            }
        }
        
    }

    public boolean onUnbind(Intent proxyIntent) {
        if (proxyIntent == null) return false;
        ProxyServiceRecord stubRecord = ProxyServiceRecord.create(proxyIntent);
        if (stubRecord.serviceIntent == null || stubRecord.serviceInfo == null) {
            return false;
        }
        Intent intent = stubRecord.serviceIntent;

        try {
            UnbindRecord unbindRecord = SandboxEngine.getSandboxActivityManager().onServiceUnbind(proxyIntent, SandboxEngine.getUserId());
            if (unbindRecord == null)
                return false;

            ServiceRecord record = findRecord(intent);
            if (record == null || !sameToken(record, stubRecord.token)) return false;
            Service service = record.getService();
            if (service == null) return false;
            intent.setExtrasClassLoader(service.getClassLoader());
            boolean destroy = ServiceLifecyclePolicy.shouldDestroy(unbindRecord.getStartId(), unbindRecord.getBindCount());
            if (destroy || record.decreaseConnectionCount(intent)) {
                boolean rebind = service.onUnbind(intent);
                record.setRebind(rebind);
                if (destroy) destroy(record, proxyIntent);
            }
        } catch (Throwable e) {
            e.printStackTrace();
        }
        return false;
    }

    public IBinder peekService(Intent intent) {
        ServiceRecord record = findRecord(intent);
        if (record == null) {
            return null;
        }
        return record.getBinder(intent);
    }

    public void stopService(Intent proxyIntent) {
        if (proxyIntent == null) return;
        ProxyServiceRecord proxy = ProxyServiceRecord.create(proxyIntent);
        if (proxy.serviceIntent == null || proxy.token == null) return;
        handler.post(() -> {
            ServiceRecord record = findRecord(proxy.serviceIntent);
            if (record != null && sameToken(record, proxy.token)
                    && record.getStartId() <= proxy.startId) {
                destroy(record, proxyIntent);
            } else if (record == null) {
                SandboxEngine.getSandboxActivityManager().onServiceDestroy(proxyIntent, SandboxEngine.getUserId());
            }
        });
    }

    private boolean sameToken(ServiceRecord record, IBinder token) {
        return token != null && token.equals(record.getToken());
    }

    private void destroy(ServiceRecord record, Intent proxyIntent) {
        // Remove before invoking user callbacks (callbacks may reenter).
        if (!service.values().remove(record)) return;
        try {
            if (record.getService() != null) record.getService().onDestroy();
        } catch (Throwable error) {
            error.printStackTrace();
        } finally {
            if (proxyIntent != null) {
                SandboxEngine.getSandboxActivityManager().onServiceDestroy(proxyIntent, SandboxEngine.getUserId());
            }
        }
    }

    private ServiceRecord findRecord(Intent intent) {
        return intent == null ? null : service.get(new Intent.FilterComparison(intent));
    }

    private Service getOrCreateService(ProxyServiceRecord proxyServiceRecord) {
        Intent intent = proxyServiceRecord.serviceIntent;
        ServiceInfo serviceInfo = proxyServiceRecord.serviceInfo;
        IBinder token = proxyServiceRecord.token;

        ServiceRecord record = findRecord(intent);
        if (record != null && sameToken(record, token) && record.getService() != null) {
            return record.getService();
        }
        if (token == null) return null;
        if (record != null) destroy(record, record.getProxyIntent());
        Service service = SandboxEngine.currentActivityThread().createService(serviceInfo, token);
        if (service == null)
            return null;
        record = new ServiceRecord();
        record.setService(service);
        record.setToken(token);
        this.service.put(new Intent.FilterComparison(intent), record);
        return service;
    }
}
