package com.pcptoolkit.sandbox.framework.service;

import com.pcptoolkit.sandbox.framework.hook.MethodHook;
import com.pcptoolkit.sandbox.framework.hook.ProxyMethods;
import org.junit.Test;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import static org.junit.Assert.*;

public class MergedHookRegressionTest {
    private static void assertMethods(Class<? extends MethodHook> hook, String... expected) {
        ProxyMethods annotation = hook.getAnnotation(ProxyMethods.class);
        assertNotNull(hook.getName(), annotation);
        assertEquals(expected.length, annotation.value().length);
        assertEquals(new HashSet<>(Arrays.asList(expected)),
                new HashSet<>(Arrays.asList(annotation.value())));
    }

    @Test public void allMergedMethodsRemainRegistered() {
        assertMethods(IActivityManagerProxy.DirectForward.class, "unregisterReceiver", "finishReceiver", "publishService");
        assertMethods(IActivityManagerProxy.ZeroResult.class, "sendIntentSender", "registerUidObserver", "unregisterUidObserver", "updateConfiguration");
        assertMethods(IDeviceIdentifiersPolicyProxy.GetDeviceIdentifier.class, "getSerialForPackage", "getImeiForSlot", "getMeidForSlot");
        assertMethods(IDevicePolicyManagerProxy.GetOwnerName.class, "getDeviceOwnerName", "getProfileOwnerName");
        assertMethods(IGraphicsStatsProxy.RequestGraphicsBuffer.class, "requestBufferForProcess", "requestRenderEngineFor");
        assertMethods(IJobServiceProxy.ScheduleJob.class, "schedule", "enqueue");
        assertMethods(ILocaleManagerProxy.EmptyLocaleResult.class, "setApplicationLocales", "getOverrideLocaleConfig");
        assertMethods(IMediaRouterServiceProxy.RegisterMediaRouter.class, "registerClientAsUser", "registerRouter2");
        assertMethods(IPackageManagerProxy.RewrittenPackageCall.class, "getPackageUid", "canRequestPackageInstalls");
        assertMethods(IPackageManagerProxy.CheckPermission.class, "checkPermission", "checkSelfPermission");
        assertMethods(ISensorPrivacyManagerProxy.SensorPrivacyDisabled.class, "isSensorPrivacyEnabled", "isSensorPrivacyEnabledForUser", "isSensorPrivacyEnabledForProfile");
        assertMethods(ITelephonyManagerProxy.GetDeviceIdentifier.class, "getDeviceId", "getImeiForSlot", "getMeidForSlot", "getSubscriberId", "getDeviceIdWithFeature");
        assertMethods(ITelephonyManagerProxy.EmptyCellInfo.class, "getAllCellInfo", "getNeighboringCellInfo");
        assertMethods(ITelephonyRegistryProxy.ListenForTelephony.class, "listenForSubscriber", "listen");
        assertMethods(ITelephonyRegistryProxy.ListenWithEvents.class, "listenWithEventList", "listenWithEventListForSubscriber");
        assertMethods(IUserManagerProxy.GetApplicationRestrictions.class, "getApplicationRestrictions", "getApplicationRestrictionsForUser");
    }

    public static class Host {
        int calls;
        public String unregisterReceiver(String token) { calls++; return token; }
        public void finishReceiver() { calls++; throw new IllegalStateException("original"); }
        public void publishService() { calls++; }
    }

    @Test public void directForwardPreservesReturnAndReflectionException() throws Throwable {
        Host host = new Host();
        IActivityManagerProxy.DirectForward hook = new IActivityManagerProxy.DirectForward();
        Method unregister = Host.class.getMethod("unregisterReceiver", String.class);
        Method finish = Host.class.getMethod("finishReceiver");
        Method publish = Host.class.getMethod("publishService");
        assertEquals("receiver", hook.hook(host, unregister, new Object[]{"receiver"}));
        assertNull(hook.hook(host, publish, null));
        InvocationTargetException error = assertThrows(InvocationTargetException.class,
                () -> hook.hook(host, finish, null));
        assertEquals("original", error.getCause().getMessage());
        assertEquals(3, host.calls);
    }
}
