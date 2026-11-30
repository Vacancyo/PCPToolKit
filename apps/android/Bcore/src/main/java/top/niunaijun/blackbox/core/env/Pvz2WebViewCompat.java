package top.niunaijun.blackbox.core.env;

import android.os.Build;
import android.content.pm.ApplicationInfo;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;

import top.canyie.pine.Pine;
import top.canyie.pine.PineConfig;
import top.canyie.pine.callback.MethodHook;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.utils.Slog;

public final class Pvz2WebViewCompat {
    private static final String TAG = "Pvz2WebViewCompat";
    private static final String PACKAGE_PREFIX = "com.popcap.pvz2";

    private static boolean installed;
    private static MethodHook.Unhook loadUrlHook;
    private static MethodHook.Unhook loadUrlWithHeadersHook;
    private static MethodHook.Unhook loadDataHook;
    private static MethodHook.Unhook setCacheModeHook;

    private Pvz2WebViewCompat() {
    }

    public static boolean isTargetProcess(String packageName, String processName) {
        if (packageName == null || !packageName.startsWith(PACKAGE_PREFIX)) {
            return false;
        }
        return processName == null
                || processName.equals(packageName)
                || processName.startsWith(packageName + ":");
    }

    public static synchronized void install(String packageName, String processName) {
        if (installed || !isTargetProcess(packageName, processName)) {
            return;
        }

        try {
            PineConfig.debug = false;
            PineConfig.debuggable = isDebuggable();
            PineConfig.antiChecks = false;
            PineConfig.disableHiddenApiPolicy = false;
            PineConfig.disableHiddenApiPolicyForPlatformDomain = false;
            PineConfig.libLoader = () -> {
                File library = new File(
                        BlackBoxCore.getContext().getApplicationInfo().nativeLibraryDir,
                        "libpine.so");
                if (!library.isFile()) {
                    throw new UnsatisfiedLinkError("Missing " + library.getAbsolutePath());
                }
                System.load(library.getAbsolutePath());
            };

            if (isDebuggable()) {
                WebView.setWebContentsDebuggingEnabled(true);
            }

            Method loadUrl = WebView.class.getDeclaredMethod("loadUrl", String.class);
            Method loadUrlWithHeaders = WebView.class.getDeclaredMethod(
                    "loadUrl", String.class, Map.class);
            Method loadData = WebView.class.getDeclaredMethod(
                    "loadDataWithBaseURL",
                    String.class,
                    String.class,
                    String.class,
                    String.class,
                    String.class);

            loadUrlHook = Pine.hook(loadUrl, new NavigationHook());
            loadUrlWithHeadersHook = Pine.hook(loadUrlWithHeaders, new NavigationHook());
            loadDataHook = Pine.hook(loadData, new DataNavigationHook());
            installed = true;
            Slog.i(TAG, "Installed PvZ2 WebView compatibility on API "
                    + Build.VERSION.SDK_INT);
        } catch (Throwable t) {
            Slog.e(TAG, "Failed to install PvZ2 WebView compatibility", t);
        }
    }

    private static void applyCompatibleSettings(WebView webView) {
        WebSettings settings = webView.getSettings();
        if (settings == null) {
            return;
        }

        hookConcreteCacheMode(settings);
        applySetting("cacheMode", () -> settings.setCacheMode(WebSettings.LOAD_DEFAULT));
        applySetting("networkLoads", () -> enableNetworkLoads(settings));
        applySetting("javaScriptEnabled", () -> settings.setJavaScriptEnabled(true));
        applySetting("domStorageEnabled", () -> settings.setDomStorageEnabled(true));
        applySetting("databaseEnabled", () -> settings.setDatabaseEnabled(true));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            applySetting("acceptCookie", () -> {
                CookieManager cookieManager = CookieManager.getInstance();
                cookieManager.setAcceptCookie(true);
                cookieManager.setAcceptThirdPartyCookies(webView, true);
            });
        }
    }

    private static void enableNetworkLoads(WebSettings settings) throws Exception {
        if (!settings.getBlockNetworkLoads()) {
            return;
        }

        // Chromium caches the INTERNET permission during WebView initialization. In a
        // virtualized process that result can be stale even though the UID is granted.
        Object awSettings = settings.getClass().getField("a").get(settings);
        Field permissionField = awSettings.getClass().getField("g");
        permissionField.setBoolean(awSettings, true);
        settings.setBlockNetworkLoads(false);
    }

    private static void applySetting(String name, SettingAction action) {
        try {
            action.run();
        } catch (Throwable t) {
            Slog.w(TAG, "Unable to apply WebView setting " + name, t);
        }
    }

    private interface SettingAction {
        void run() throws Throwable;
    }

    private static synchronized void hookConcreteCacheMode(WebSettings settings) {
        if (setCacheModeHook != null) {
            return;
        }

        Method method = findMethod(settings.getClass(), "setCacheMode", int.class);
        if (method == null) {
            return;
        }

        try {
            setCacheModeHook = Pine.hook(method, new MethodHook() {
                @Override
                public void beforeCall(Pine.CallFrame callFrame) {
                    if (callFrame.args.length > 0) {
                        callFrame.args[0] = WebSettings.LOAD_DEFAULT;
                    }
                }
            });
        } catch (Throwable t) {
            Slog.w(TAG, "Failed to hook concrete WebSettings.setCacheMode", t);
        }
    }

    private static Method findMethod(Class<?> type, String name, Class<?>... parameterTypes) {
        Class<?> current = type;
        while (current != null) {
            try {
                return current.getDeclaredMethod(name, parameterTypes);
            } catch (NoSuchMethodException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    private static boolean isDebuggable() {
        return (BlackBoxCore.getContext().getApplicationInfo().flags
                & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
    }

    private static final class NavigationHook extends MethodHook {
        @Override
        public void beforeCall(Pine.CallFrame callFrame) {
            if (callFrame.thisObject instanceof WebView) {
                applyCompatibleSettings((WebView) callFrame.thisObject);
            }
        }
    }

    private static final class DataNavigationHook extends MethodHook {
        @Override
        public void beforeCall(Pine.CallFrame callFrame) {
            if (!(callFrame.thisObject instanceof WebView)) {
                return;
            }

            applyCompatibleSettings((WebView) callFrame.thisObject);
            if (isXiaomiLoginRedirect(callFrame.args)) {
                Slog.d(TAG, "Skipping duplicate Xiaomi login redirect");
                callFrame.setResult(null);
            }
        }

        private boolean isXiaomiLoginRedirect(Object[] args) {
            if (args == null || args.length < 2) {
                return false;
            }
            Object baseUrl = args[0];
            Object data = args[1];
            return "www.mi.com".equals(baseUrl)
                    && data instanceof String
                    && ((String) data).contains("account.xiaomi.com/oauth2/authorize");
        }
    }
}
