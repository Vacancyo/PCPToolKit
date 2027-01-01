package com.pcptoolkit.sandbox.framework.service;

import com.pcptoolkit.sandbox.framework.hook.ProxyMethod;
import org.junit.Test;
import java.util.HashSet;
import java.util.Set;
import static org.junit.Assert.*;

public class ConnectivityHookRegressionTest {
    public static class Host {
        int calls;
        final Object result = new Object();
        public Object getNetworkInfo(int networkType) { calls++; return result; }
        public Object getNetworkInfo(String caller) { calls++; return result; }
        public Object getNetworkInfo(Object network, String caller) { calls++; return result; }
        public int registerNetworkCallback(Object callback) { calls++; return 17; }
    }

    @Test public void registeredMethodNamesAreUnique() {
        Set<String> names = new HashSet<>();
        for (Class<?> type : IConnectivityManagerProxy.class.getDeclaredClasses()) {
            ProxyMethod method = type.getAnnotation(ProxyMethod.class);
            if (method != null) assertTrue(method.value(), names.add(method.value()));
        }
        assertTrue(names.contains("getNetworkInfo"));
        assertTrue(names.contains("registerNetworkCallback"));
    }

    @Test public void networkInfoOverloadsReturnOriginalResult() throws Throwable {
        Host host = new Host();
        IConnectivityManagerProxy.GetNetworkInfo hook = new IConnectivityManagerProxy.GetNetworkInfo();
        assertSame(host.result, hook.hook(host, Host.class.getMethod("getNetworkInfo", int.class), new Object[]{1}));
        assertSame(host.result, hook.hook(host, Host.class.getMethod("getNetworkInfo", String.class), new Object[]{"pkg"}));
        assertSame(host.result, hook.hook(host, Host.class.getMethod("getNetworkInfo", Object.class, String.class), new Object[]{new Object(), "pkg"}));
        assertEquals(3, host.calls);
    }

    @Test public void callbackRegistrationForwardsOnce() throws Throwable {
        Host host = new Host();
        IConnectivityManagerProxy.RegisterNetworkCallback hook = new IConnectivityManagerProxy.RegisterNetworkCallback();
        assertEquals(17, hook.hook(host, Host.class.getMethod("registerNetworkCallback", Object.class), new Object[]{new Object()}));
        assertEquals(1, host.calls);
    }
}
