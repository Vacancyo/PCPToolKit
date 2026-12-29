package com.pcptoolkit.sandbox.framework.delegate;

import android.net.Uri;
import android.os.Build;
import android.os.IInterface;
import android.text.TextUtils;
import android.util.ArrayMap;

import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;

import com.pcptoolkit.sandbox.mirror.android.app.MirrorActivityThread;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorActivityThreadProviderClientRecordP;
import com.pcptoolkit.sandbox.mirror.android.app.MirrorIActivityManagerContentProviderHolder;
import com.pcptoolkit.sandbox.mirror.android.content.MirrorContentProviderHolderOreo;
import com.pcptoolkit.sandbox.mirror.android.providers.MirrorSettingsContentProviderHolder;
import com.pcptoolkit.sandbox.mirror.android.providers.MirrorSettingsGlobal;
import com.pcptoolkit.sandbox.mirror.android.providers.MirrorSettingsNameValueCache;
import com.pcptoolkit.sandbox.mirror.android.providers.MirrorSettingsNameValueCacheOreo;
import com.pcptoolkit.sandbox.mirror.android.providers.MirrorSettingsSecure;
import com.pcptoolkit.sandbox.mirror.android.providers.MirrorSettingsSystem;
import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.framework.service.context.ContentProviderStub;
import com.pcptoolkit.sandbox.framework.service.context.SystemProviderStub;
import com.pcptoolkit.sandbox.framework.service.context.VirtualMediaProviderStub;
import com.pcptoolkit.sandbox.compat.android.BuildCompat;


public class ContentProviderDelegate {
    public static final String TAG = "ContentProviderDelegate";
    private static Set<String> sInjected = new HashSet<>();

    private static String resolveCallerPackage() {
        try {
            String appPackageName = SandboxActivityThread.getAppPackageName();
            if (!TextUtils.isEmpty(appPackageName)) {
                return appPackageName;
            }
        } catch (Throwable ignored) {
        }
        return SandboxEngine.getHostPkg();
    }

    private static String resolveProviderCallerPackage(String auth) {
        if ("settings".equals(auth)) {
            return SandboxEngine.getHostPkg();
        }
        return resolveCallerPackage();
    }

    private static IInterface wrapProvider(IInterface provider, String auth) {
        String callerPackage = resolveProviderCallerPackage(auth);
        switch (auth) {
            case "media":
                return new VirtualMediaProviderStub().wrapper(provider, callerPackage);
            case "telephony":
            case "settings":
                return new SystemProviderStub().wrapper(provider, callerPackage);
            default:
                return new ContentProviderStub().wrapper(provider, callerPackage);
        }
    }

    public static void update(Object holder, String auth) {
        IInterface iInterface;
        if (BuildCompat.isOreo()) {
            iInterface = MirrorContentProviderHolderOreo.get(holder).provider();
        } else {
            iInterface = MirrorIActivityManagerContentProviderHolder.get(holder).provider();
        }

        if (iInterface instanceof Proxy)
            return;
        IInterface bContentProvider = wrapProvider(iInterface, auth);
        if (BuildCompat.isOreo()) {
            MirrorContentProviderHolderOreo.get(holder)._set_provider(bContentProvider);
        } else {
            MirrorIActivityManagerContentProviderHolder.get(holder)._set_provider(bContentProvider);
        }
    }

    public static void init() {
        clearSettingProvider();

        SandboxEngine.getContext().getContentResolver().call(Uri.parse("content://settings"), "", null, null);
        Object activityThread = SandboxEngine.mainThread();
        ArrayMap<Object, Object> map = (ArrayMap<Object, Object>) MirrorActivityThread.get(activityThread).mProviderMap();

        for (Object value : map.values()) {
            String[] mNames = MirrorActivityThreadProviderClientRecordP.get(value).mNames();
            if (mNames == null || mNames.length <= 0) {
                continue;
            }
            String providerName = mNames[0];
            if (!sInjected.contains(providerName)) {
                sInjected.add(providerName);
                final IInterface iInterface = MirrorActivityThreadProviderClientRecordP.get(value).mProvider();
                MirrorActivityThreadProviderClientRecordP.get(value)._set_mProvider(
                        wrapProvider(iInterface, providerName));
                MirrorActivityThreadProviderClientRecordP.get(value)._set_mNames(new String[]{providerName});
            }
        }
    }

    public static void clearSettingProvider() {
        Object cache;
        cache = MirrorSettingsSystem.get().sNameValueCache();
        if (cache != null) {
            clearContentProvider(cache);
        }
        cache = MirrorSettingsSecure.get().sNameValueCache();
        if (cache != null) {
            clearContentProvider(cache);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && MirrorSettingsGlobal.getRealClass() != null) {
            cache = MirrorSettingsGlobal.get().sNameValueCache();
            if (cache != null) {
                clearContentProvider(cache);
            }
        }
    }

    private static void clearContentProvider(Object cache) {
        if (BuildCompat.isOreo()) {
            Object holder = MirrorSettingsNameValueCacheOreo.get(cache).mProviderHolder();
            if (holder != null) {
                MirrorSettingsContentProviderHolder.get(holder)._set_mContentProvider(null);
            }
        } else {
            MirrorSettingsNameValueCache.get(cache)._set_mContentProvider(null);
        }
    }
}
