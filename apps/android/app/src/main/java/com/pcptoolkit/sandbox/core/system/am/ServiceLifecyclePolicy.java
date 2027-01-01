package com.pcptoolkit.sandbox.core.system.am;

/** Shared, pure lifecycle decisions for server records and guest callbacks. */
public final class ServiceLifecyclePolicy {
    private ServiceLifecyclePolicy() {}
    public static boolean acceptsStart(int currentStartId, int deliveredStartId) {
        return deliveredStartId > 0 && currentStartId >= deliveredStartId;
    }
    public static boolean shouldDestroy(int currentStartId, int connections) {
        return currentStartId == 0 && connections == 0;
    }
    public static boolean canRemoveAfterDestroy(boolean currentToken, boolean started,
                                                int currentStartId, int deliveredStartId, int connections) {
        return currentToken && connections == 0 && (!started || deliveredStartId >= currentStartId);
    }
}
