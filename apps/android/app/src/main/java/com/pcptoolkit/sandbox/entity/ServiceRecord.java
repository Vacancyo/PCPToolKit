package com.pcptoolkit.sandbox.entity;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;


public class ServiceRecord {
    private Service service;
    private final Map<Intent.FilterComparison, BoundInfo> bounds = new ConcurrentHashMap<>();
    private boolean rebind;
    private int startId;
    private IBinder token;
    private Intent proxyIntent;

    public IBinder getToken() { return token; }
    public void setToken(IBinder token) { this.token = token; }
    public Intent getProxyIntent() { return proxyIntent; }
    public void setProxyIntent(Intent intent) { proxyIntent = intent; }

    public class BoundInfo {
        private volatile IBinder iBinder;
        private AtomicInteger bindCount = new AtomicInteger(0);

        public int incrementAndGetBindCount() {
            return bindCount.incrementAndGet();
        }

        public int decrementAndGetBindCount() {
            return bindCount.updateAndGet(value -> Math.max(0, value - 1));
        }

        public IBinder getIBinder() {
            return iBinder;
        }

        public void setIBinder(IBinder IBinder) {
            iBinder = IBinder;
        }
    }

    public int getStartId() {
        return startId;
    }

    public void setStartId(int startId) {
        this.startId = startId;
    }

    public Service getService() {
        return service;
    }

    public void setService(Service service) {
        this.service = service;
    }

    public IBinder getBinder(Intent intent) {
        BoundInfo boundInfo = bounds.get(new Intent.FilterComparison(intent));
        return boundInfo == null ? null : boundInfo.getIBinder();
    }

    public boolean hasBinder(Intent intent) {
        IBinder binder = getBinder(intent);
        return binder != null && binder.isBinderAlive();
    }

    public void addBinder(Intent intent, final IBinder iBinder) {
        getOrCreateBoundInfo(intent).setIBinder(iBinder);
    }

    public int incrementAndGetBindCount(Intent intent) {
        BoundInfo boundInfo = getOrCreateBoundInfo(intent);
        return boundInfo.incrementAndGetBindCount();
    }

    public boolean decreaseConnectionCount(Intent intent) {
        Intent.FilterComparison filterComparison = new Intent.FilterComparison(intent);
        BoundInfo boundInfo = bounds.get(filterComparison);
        if (boundInfo == null)
            return true;
        int i = boundInfo.decrementAndGetBindCount();
        if (i <= 0) {

            return true;
        }
        return false;
    }

    public BoundInfo getOrCreateBoundInfo(Intent intent) {
        return bounds.computeIfAbsent(new Intent.FilterComparison(intent), key -> new BoundInfo());
    }

    public boolean isRebind() {
        return rebind;
    }

    public void setRebind(boolean rebind) {
        this.rebind = rebind;
    }
}
