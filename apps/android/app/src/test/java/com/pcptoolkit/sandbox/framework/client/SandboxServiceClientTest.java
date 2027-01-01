package com.pcptoolkit.sandbox.framework.client;

import android.os.IBinder;
import android.os.IInterface;
import org.junit.Test;
import java.lang.reflect.Proxy;
import java.util.concurrent.*;
import static org.junit.Assert.*;

public class SandboxServiceClientTest {
    public interface TestService extends IInterface {
        class Stub {
            public static TestService asInterface(IBinder binder) { return () -> binder; }
        }
    }
    static final class FakeBinder {
        boolean alive = true;
        int pings;
        IBinder.DeathRecipient callback;
        final IBinder binder = (IBinder) Proxy.newProxyInstance(IBinder.class.getClassLoader(),
                new Class<?>[]{IBinder.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "isBinderAlive": return alive;
                        case "pingBinder": pings++; return alive;
                        case "linkToDeath": callback = (IBinder.DeathRecipient) args[0]; return null;
                        case "unlinkToDeath": return true;
                        default: throw new AssertionError(method.getName());
                    }
                });
    }
    static final class Client extends SandboxServiceClient<TestService> {
        FakeBinder next;
        int queries;
        @Override protected String getServiceName() { return "test"; }
        @Override protected IBinder resolveBinder() { queries++; return next.binder; }
    }

    @Test public void lateDeathCannotDiscardReplacementAndFastPathDoesNotPing() {
        Client client = new Client();
        FakeBinder first = new FakeBinder();
        client.next = first;
        TestService a = client.getService();
        assertNotNull(a);
        assertSame(a, client.getService());
        assertEquals(0, first.pings);
        first.alive = false;
        FakeBinder second = new FakeBinder();
        client.next = second;
        TestService b = client.getService();
        assertNotNull(b);
        assertNotSame(a, b);
        first.callback.binderDied();
        assertSame(b, client.getService());
        assertEquals(2, client.queries);
    }

    @Test public void concurrentLookupsShareConnection() throws Exception {
        Client client = new Client();
        client.next = new FakeBinder();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            java.util.List<Future<TestService>> jobs = new java.util.ArrayList<>();
            for (int i = 0; i < 30; i++) jobs.add(pool.submit(client::getService));
            TestService first = jobs.get(0).get(5, TimeUnit.SECONDS);
            assertNotNull(first);
            for (Future<TestService> job : jobs) assertSame(first, job.get(5, TimeUnit.SECONDS));
            assertEquals(1, client.queries);
        } finally {
            pool.shutdownNow();
        }
    }
}
