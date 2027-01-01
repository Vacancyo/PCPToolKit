package com.pcptoolkit.sandbox.framework.service;

import org.junit.Test;
import static org.junit.Assert.*;

public class LocationPrivacyTest {
    @Test public void blocksLegacyAndModernLocationRequests() {
        for (String name : new String[]{
                "getLastLocation", "getLastKnownLocation", "getCurrentLocation",
                "requestLocationUpdates", "registerLocationListener",
                "registerLocationPendingIntent", "removeUpdates",
                "unregisterLocationListener", "unregisterLocationPendingIntent",
                "requestGeofence", "removeGeofence", "registerGnssStatusCallback",
                "registerGnssNmeaCallback", "addGnssMeasurementsListener"
        }) {
            assertTrue(name, ILocationManagerProxy.isLocationOperation(name));
        }
    }

    @Test public void providerStatusIsDisabledButMetadataIsNotBlocked() {
        for (String name : new String[]{
                "isLocationEnabled", "isLocationEnabledForUser",
                "isProviderEnabled", "isProviderEnabledForUser"
        }) {
            assertTrue(name, ILocationManagerProxy.isLocationDisabledQuery(name));
        }
        for (String name : new String[]{"getAllProviders", "getProviders", "getBestProvider", "getProviderProperties"}) {
            assertFalse(name, ILocationManagerProxy.isLocationOperation(name));
            assertFalse(name, ILocationManagerProxy.isLocationDisabledQuery(name));
        }
    }

    @Test public void disabledOperationsReturnTypeCompatibleValues() {
        assertNull(ILocationManagerProxy.unavailableResult(void.class));
        assertNull(ILocationManagerProxy.unavailableResult(Object.class));
        assertEquals(Boolean.TRUE, ILocationManagerProxy.unavailableResult(boolean.class));
        assertEquals(Integer.valueOf(0), ILocationManagerProxy.unavailableResult(int.class));
        assertEquals(Long.valueOf(0), ILocationManagerProxy.unavailableResult(long.class));
        assertEquals(Float.valueOf(0), ILocationManagerProxy.unavailableResult(float.class));
        assertEquals(Double.valueOf(0), ILocationManagerProxy.unavailableResult(double.class));
        assertEquals(Short.valueOf((short) 0), ILocationManagerProxy.unavailableResult(short.class));
        assertEquals(Byte.valueOf((byte) 0), ILocationManagerProxy.unavailableResult(byte.class));
        assertEquals(Character.valueOf((char) 0), ILocationManagerProxy.unavailableResult(char.class));
    }
}
