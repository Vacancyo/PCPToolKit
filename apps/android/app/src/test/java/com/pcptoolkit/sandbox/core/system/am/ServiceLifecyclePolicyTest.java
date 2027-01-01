package com.pcptoolkit.sandbox.core.system.am;

import org.junit.Test;
import static org.junit.Assert.*;

public class ServiceLifecyclePolicyTest {
    @Test public void onlyValidStartsCanReachGuest() {
        assertFalse(ServiceLifecyclePolicy.acceptsStart(0, 1));
        assertFalse(ServiceLifecyclePolicy.acceptsStart(2, 3));
        assertFalse(ServiceLifecyclePolicy.acceptsStart(2, 0));
        assertTrue(ServiceLifecyclePolicy.acceptsStart(2, 1));
        assertTrue(ServiceLifecyclePolicy.acceptsStart(2, 2));
    }

    @Test public void boundOrStartedServiceSurvivesUnbind() {
        assertFalse(ServiceLifecyclePolicy.shouldDestroy(1, 0));
        assertFalse(ServiceLifecyclePolicy.shouldDestroy(0, 1));
        assertTrue(ServiceLifecyclePolicy.shouldDestroy(0, 0));
    }

    @Test public void staleDestroyCannotRemoveReplacement() {
        assertFalse(ServiceLifecyclePolicy.canRemoveAfterDestroy(false, false, 1, 1, 0));
        assertFalse(ServiceLifecyclePolicy.canRemoveAfterDestroy(true, true, 2, 1, 0));
        assertFalse(ServiceLifecyclePolicy.canRemoveAfterDestroy(true, false, 1, 1, 1));
        assertTrue(ServiceLifecyclePolicy.canRemoveAfterDestroy(true, false, 2, 1, 0));
        assertTrue(ServiceLifecyclePolicy.canRemoveAfterDestroy(true, true, 2, 2, 0));
    }
}
