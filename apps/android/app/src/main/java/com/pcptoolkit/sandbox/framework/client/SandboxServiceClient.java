package com.pcptoolkit.sandbox.framework.client;

import android.os.IBinder;
import android.os.IInterface;
import android.os.SystemClock;
import android.util.Log;

import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;

import com.pcptoolkit.sandbox.SandboxEngine;

public abstract class SandboxServiceClient<Service extends IInterface> {
    public static final String TAG = "SandboxServiceClient";
    private static final long RETRY_TIMEOUT_MS = 2000;
    private volatile Connection<Service> connection;
    private long retryAfter;
    private Method asInterface;

    private static final class Connection<T extends IInterface> {
        final T service;
        final IBinder binder;
        final IBinder.DeathRecipient recipient;
        Connection(T service, IBinder binder, IBinder.DeathRecipient recipient) {
            this.service = service;
            this.binder = binder;
            this.recipient = recipient;
        }
    }

    protected abstract String getServiceName();

    // Small acquisition seam for deterministic JVM regression tests.
    protected IBinder resolveBinder() {
        return SandboxEngine.get().getService(getServiceName());
    }

    public Service getService() {
        Connection<Service> current = connection;
        if (current != null && current.binder.isBinderAlive()) return current.service;
        return connect();
    }

    @SuppressWarnings("unchecked")
    private synchronized Service connect() {
        Connection<Service> current = connection;
        if (current != null && current.binder.isBinderAlive()) return current.service;
        if (current != null) discard(current);
        if (SystemClock.elapsedRealtime() < retryAfter) return null;
        try {
            IBinder binder = resolveBinder();
            if (binder == null || !binder.isBinderAlive()) {
                return failed();
            }
            if (asInterface == null) {
                Class<?> type = (Class<?>) ((ParameterizedType) getClass()
                        .getGenericSuperclass()).getActualTypeArguments()[0];
                asInterface = Class.forName(type.getName() + "$Stub", true, type.getClassLoader())
                        .getMethod("asInterface", IBinder.class);
            }
            Service service = (Service) asInterface.invoke(null, binder);
            if (service == null || !binder.isBinderAlive()) return failed();
            // Use a distinct callback per connection, even if the Binder object is reused.
            IBinder.DeathRecipient recipient = new IBinder.DeathRecipient() {
                @Override public void binderDied() { invalidate(this); }
            };
            Connection<Service> next = new Connection<>(service, binder, recipient);
            binder.linkToDeath(recipient, 0);
            connection = next;
            if (!binder.isBinderAlive()) {
                discard(next);
                return failed();
            }
            retryAfter = 0;
            return service;
        } catch (Exception | LinkageError e) {
            Log.e(TAG, "Unable to connect to " + getServiceName(), e);
            return failed();
        }
    }

    private Service failed() {
        retryAfter = SystemClock.elapsedRealtime() + RETRY_TIMEOUT_MS;
        return null;
    }

    private synchronized void invalidate(IBinder.DeathRecipient recipient) {
        Connection<Service> current = connection;
        if (current != null && current.recipient == recipient) {
            discard(current);
            retryAfter = 0;
        }
    }

    private void discard(Connection<Service> current) {
        connection = null;
        try {
            current.binder.unlinkToDeath(current.recipient, 0);
        } catch (RuntimeException ignored) {
        }
    }

    public synchronized void clearServiceCache() {
        Connection<Service> current = connection;
        if (current != null) discard(current);
        retryAfter = 0;
    }

    /** DeadObjectException can arrive after another thread has already reconnected. */
    protected synchronized void clearDeadServiceCache() {
        Connection<Service> current = connection;
        if (current == null || !current.binder.isBinderAlive()) {
            if (current != null) discard(current);
            retryAfter = 0;
        }
    }

    public boolean isServiceHealthy() {
        Connection<Service> current = connection;
        return current != null && current.binder.isBinderAlive();
    }
}
