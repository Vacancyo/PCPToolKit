package com.pcptoolkit.sandbox.framework.delegate;

import android.app.IServiceConnection;
import android.content.ComponentName;
import android.content.Intent;
import android.os.IBinder;
import android.os.RemoteException;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import com.pcptoolkit.sandbox.mirror.android.app.MirrorIServiceConnectionO;
import com.pcptoolkit.sandbox.compat.android.BuildCompat;


public class ServiceConnectionDelegate extends IServiceConnection.Stub {
    private static final Map<IBinder, ServiceConnectionDelegate> serviceConnectDelegate = new HashMap<>();
    private final IServiceConnection conn;
    private final ComponentName componentName;
    private IBinder.DeathRecipient deathRecipient;

    private ServiceConnectionDelegate(IServiceConnection mConn, ComponentName targetComponent) {
        this.conn = mConn;
        this.componentName = targetComponent;
    }

    public static synchronized ServiceConnectionDelegate getDelegate(IBinder iBinder) {
        return serviceConnectDelegate.get(iBinder);
    }

    public static synchronized IServiceConnection createProxy(IServiceConnection base, Intent intent) {
        final IBinder iBinder = base.asBinder();
        ServiceConnectionDelegate delegate = serviceConnectDelegate.get(iBinder);
        if (delegate == null) {
            delegate = new ServiceConnectionDelegate(base, intent.getComponent());
            final ServiceConnectionDelegate expected = delegate;
            delegate.deathRecipient = () -> {
                synchronized (ServiceConnectionDelegate.class) {
                    if (serviceConnectDelegate.get(iBinder) == expected) removeDelegate(iBinder);
                }
            };
            try {
                iBinder.linkToDeath(delegate.deathRecipient, 0);
            } catch (RemoteException error) {
                return base;
            }
            serviceConnectDelegate.put(iBinder, delegate);
        }
        return delegate;
    }

    public static IBinder originalBinder(IServiceConnection connection) {
        return connection instanceof ServiceConnectionDelegate
                ? ((ServiceConnectionDelegate) connection).conn.asBinder() : connection.asBinder();
    }

    public static synchronized void removeDelegate(IBinder original) {
        ServiceConnectionDelegate removed = serviceConnectDelegate.remove(original);
        if (removed != null && removed.deathRecipient != null) {
            try { original.unlinkToDeath(removed.deathRecipient, 0); }
            catch (RuntimeException ignored) {}
        }
    }

    @Override
    public void connected(ComponentName name, IBinder service) throws RemoteException {
        connected(name, service, false);
    }

    public void connected(ComponentName name, IBinder service, boolean dead) throws RemoteException {
        if (BuildCompat.isOreo()) {
            MirrorIServiceConnectionO.get(conn).connected(componentName, service, dead);
        } else {
            conn.connected(name, service);
        }
    }

    // Android 16+ signature (added to framework after this project was originally compiled).
    // Intentionally NOT annotated with @Override to keep compatibility with older compile SDKs.
    public void connected(ComponentName name, IBinder service, android.app.IBinderSession session, boolean dead)
            throws RemoteException {
        try {
            Method method = conn.getClass().getMethod(
                    "connected",
                    ComponentName.class,
                    IBinder.class,
                    android.app.IBinderSession.class,
                    boolean.class
            );
            method.invoke(conn, componentName != null ? componentName : name, service, session, dead);
            return;
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RemoteException) {
                throw (RemoteException) cause;
            }
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
        } catch (Throwable ignored) {
            // fall through
        }

        connected(name, service, dead);
    }
}
