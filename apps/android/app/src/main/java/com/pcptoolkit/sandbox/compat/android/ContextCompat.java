package com.pcptoolkit.sandbox.compat.android;

import android.content.Context;
import android.content.ContextWrapper;
import android.os.Process;
import android.text.TextUtils;
import android.util.*;

import com.pcptoolkit.sandbox.mirror.android.app.MirrorContextImpl;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorContextImplKitkat;
import com.pcptoolkit.sandbox.mirror.android.content.AttributionSourceStateContext;
import com.pcptoolkit.sandbox.mirror.android.content.MirrorAttributionSource;
import com.pcptoolkit.sandbox.mirror.android.content.MirrorAttributionSourceState;
import com.pcptoolkit.sandbox.mirror.android.content.MirrorContentResolver;
import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.utils.Slog;


public class ContextCompat {
    public static final String TAG = "ContextCompat";

    public static void fixAttributionSourceState(Object obj, String packageName, int uid) {
        Object mAttributionSourceState;
        if (obj != null && MirrorAttributionSource.get(obj)._check_mAttributionSourceState() != null) {
            mAttributionSourceState = MirrorAttributionSource.get(obj).mAttributionSourceState();

            AttributionSourceStateContext attributionSourceStateContext = MirrorAttributionSourceState.get(mAttributionSourceState);
            attributionSourceStateContext._set_packageName(packageName);
            attributionSourceStateContext._set_uid(uid);
            fixAttributionSourceState(MirrorAttributionSource.get(obj).getNext(), packageName, uid);
        }
    }

    public static void fix(Context context) {
        try {
            
            if (context == null) {
                Slog.w(TAG, "Context is null, skipping ContextCompat.fix");
                return;
            }
            
            int deep = 0;
            while (context instanceof ContextWrapper) {
                context = ((ContextWrapper) context).getBaseContext();
                deep++;
                if (deep >= 10) {
                    return;
                }
            }
            
            
            if (context == null) {
                Slog.w(TAG, "Base context is null after unwrapping, skipping ContextCompat.fix");
                return;
            }
            
            MirrorContextImpl.get(context)._set_mPackageManager(null);
            try {
                context.getPackageManager();
            } catch (Throwable e) {
                e.printStackTrace();
            }

            String contextPkg = null;
            try {
                contextPkg = context.getPackageName();
            } catch (Throwable ignored) {
            }

            String threadPkg = null;
            try {
                threadPkg = SandboxActivityThread.getAppPackageName();
            } catch (Throwable ignored) {
            }

            String hostPkg = SandboxEngine.getHostPkg();
            String pkg;
            if (!TextUtils.isEmpty(contextPkg) && !TextUtils.equals(contextPkg, hostPkg)) {
                pkg = contextPkg;
            } else if (!TextUtils.isEmpty(threadPkg)) {
                pkg = threadPkg;
            } else if (!TextUtils.isEmpty(contextPkg)) {
                pkg = contextPkg;
            } else {
                pkg = hostPkg;
            }

            MirrorContextImpl.get(context)._set_mBasePackageName(pkg);
            MirrorContextImplKitkat.get(context)._set_mOpPackageName(pkg);

            // Android 14+/16 work profiles are sensitive to userId mismatches.
            // Ensure ContextImpl user fields reflect the real Android host user.
            //
            // IMPORTANT: do not derive the "host user" from Process.myUid() here, because in guest
            // processes Process/Os hooks may already virtualize it to the sandbox user (e.g. 2),
            // which then crashes modern WindowManager with "requested userId is not valid".
            int hostUserId = 0;
            try {
                Context hostContext = SandboxEngine.getContext();
                if (hostContext != null && hostContext.getApplicationInfo() != null && hostContext.getApplicationInfo().uid > 0) {
                    hostUserId = hostContext.getApplicationInfo().uid / 100000;
                }
            } catch (Throwable ignored) {
            }
            if (hostUserId <= 0) {
                hostUserId = SandboxEngine.getHostUserId();
            }
            if (hostUserId <= 0) {
                int hostUid = SandboxEngine.getHostUid();
                if (hostUid > 0) {
                    hostUserId = hostUid / 100000;
                }
            }
            if (hostUserId > 0) {
                forceContextUser(context, hostUserId);
            }
            
            try {
                MirrorContentResolver.get(context.getContentResolver())._set_mPackageName(pkg);
            } catch (Exception e) {
                Slog.w(TAG, "Failed to fix content resolver: " + e.getMessage());
            }

            if (BuildCompat.isS()) {
                try {
                    int uid = -1;
                    try {
                        uid = SandboxActivityThread.getUid();
                    } catch (Throwable ignored) {
                    }
                    if (uid <= 0) {
                        uid = SandboxEngine.getHostUid();
                    }

                    fixAttributionSourceState(MirrorContextImpl.get(context).getAttributionSource(), pkg, uid);
                } catch (Exception e) {
                    Slog.w(TAG, "Failed to fix attribution source state: " + e.getMessage());
                }
            }
        } catch (Exception e) {
            Slog.e(TAG, "Error in ContextCompat.fix: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void forceContextUser(Context context, int userId) {
        try {
            Class<?> c = context.getClass();
            while (c != null) {
                try {
                    java.lang.reflect.Field f = c.getDeclaredField("mUser");
                    f.setAccessible(true);
                    Object userHandle = buildUserHandle(userId);
                    if (userHandle != null) {
                        f.set(context, userHandle);
                    }
                    break;
                } catch (NoSuchFieldException ignored) {
                    c = c.getSuperclass();
                }
            }
        } catch (Throwable ignored) {
        }

        try {
            Class<?> c = context.getClass();
            while (c != null) {
                try {
                    java.lang.reflect.Field f = c.getDeclaredField("mUserId");
                    f.setAccessible(true);
                    f.setInt(context, userId);
                    break;
                } catch (NoSuchFieldException ignored) {
                    c = c.getSuperclass();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static Object buildUserHandle(int userId) {
        try {
            Class<?> clazz = Class.forName("android.os.UserHandle");
            java.lang.reflect.Constructor<?> ctor = clazz.getDeclaredConstructor(int.class);
            ctor.setAccessible(true);
            return ctor.newInstance(userId);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
