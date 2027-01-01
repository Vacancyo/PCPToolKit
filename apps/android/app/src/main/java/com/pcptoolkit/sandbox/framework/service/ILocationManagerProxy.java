package com.pcptoolkit.sandbox.framework.service;

import android.content.Context;

import java.lang.reflect.Method;

import com.pcptoolkit.sandbox.framework.hook.BinderInvocationStub;
import com.pcptoolkit.sandbox.mirror.android.location.MirrorILocationManagerStub;
import com.pcptoolkit.sandbox.mirror.android.os.MirrorServiceManager;
import com.pcptoolkit.sandbox.utils.MethodParameterUtils;

/** Keep location unavailable to sandbox clients without simulating a location. */
public class ILocationManagerProxy extends BinderInvocationStub {
    public ILocationManagerProxy() {
        super(MirrorServiceManager.get().getService(Context.LOCATION_SERVICE));
    }

    @Override
    protected Object getWho() {
        return MirrorILocationManagerStub.get().asInterface(MirrorServiceManager.get().getService(Context.LOCATION_SERVICE));
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService(Context.LOCATION_SERVICE);
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        String name = method.getName();
        // Handle the disabled-location path before package rewriting or host IPC.
        if (isLocationDisabledQuery(name)) {
            return false;
        }
        if (isLocationOperation(name)) {
            return unavailableResult(method.getReturnType());
        }

        // Non-location metadata (e.g. provider names/properties) keeps normal compatibility.
        MethodParameterUtils.replaceFirstAppPkg(args);
        try {
            return super.invoke(proxy, method, args);
        } catch (SecurityException e) {
            if ("getProviderProperties".equals(name)) {
                return null;
            }
            throw e;
        }
    }

    static boolean isLocationDisabledQuery(String name) {
        switch (name) {
            case "isLocationEnabled":
            case "isLocationEnabledForUser":
            case "isProviderEnabled":
            case "isProviderEnabledForUser":
                return true;
            default:
                return false;
        }
    }

    static boolean isLocationOperation(String name) {
        switch (name) {
            case "getLastLocation":
            case "getLastKnownLocation":
            case "getCurrentLocation":
            case "requestLocationUpdates":
            case "registerLocationListener":
            case "registerLocationPendingIntent":
            case "removeUpdates":
            case "unregisterLocationListener":
            case "unregisterLocationPendingIntent":
            case "requestGeofence":
            case "removeGeofence":
            case "addProximityAlert":
            case "removeProximityAlert":
            case "registerGnssStatusCallback":
            case "unregisterGnssStatusCallback":
            case "addGpsStatusListener":
            case "removeGpsStatusListener":
            case "registerGnssNmeaCallback":
            case "unregisterGnssNmeaCallback":
            case "addGnssNmeaListener":
            case "removeGnssNmeaListener":
            case "registerGnssMeasurementsCallback":
            case "unregisterGnssMeasurementsCallback":
            case "addGnssMeasurementsListener":
            case "removeGnssMeasurementsListener":
            case "registerGnssNavigationMessageCallback":
            case "unregisterGnssNavigationMessageCallback":
            case "addGnssNavigationMessageListener":
            case "removeGnssNavigationMessageListener":
            case "addGnssAntennaInfoListener":
            case "removeGnssAntennaInfoListener":
            case "addGnssBatchingCallback":
            case "removeGnssBatchingCallback":
            case "startGnssBatch":
            case "flushGnssBatch":
            case "stopGnssBatch":
            case "setExtraLocationControllerPackageEnabled":
                return true;
            default:
                return false;
        }
    }

    static Object unavailableResult(Class<?> type) {
        // Preserve the previous disabled-registration behavior for legacy boolean
        // methods; no real location listener is installed and no fix is delivered.
        if (type == boolean.class) return true;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0f;
        if (type == double.class) return 0d;
        if (type == short.class) return (short) 0;
        if (type == byte.class) return (byte) 0;
        if (type == char.class) return (char) 0;
        return null;
    }
}
