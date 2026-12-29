package com.pcptoolkit.sandbox.compat.pvz2;

import android.app.Application;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.util.Log;

import java.lang.reflect.Method;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import top.canyie.pine.Pine;
import top.canyie.pine.callback.MethodHook;
import com.pcptoolkit.sandbox.SandboxEngine;

/**
 * 小米渠道服 PvZ2 的登录链路诊断。
 *
 * 只在可调试构建、且运行于游戏主进程时挂载。挂了 SDK 侧的几个关键调用并打印包名、
 * 签名、AppId 与返回码，用来判断 1546（应用包名/AppId 与开发者站配置不一致）究竟
 * 是本地参数问题，还是沙箱把调用方身份换成了宿主包。
 */
public final class Pvz2GameServiceDiagnostics {
    private static final String TAG = "PcpGameService";
    private static final String SDK = "com.xiaomi.gamecenter.sdk.";
    private static final String GAME_PACKAGE = "com.popcap.pvz2cthdxm";

    private Pvz2GameServiceDiagnostics() {
    }

    public static void install(String packageName, String processName, Application application) {
        if (!GAME_PACKAGE.equals(packageName) || !packageName.equals(processName)
                || (SandboxEngine.getContext().getApplicationInfo().flags
                & ApplicationInfo.FLAG_DEBUGGABLE) == 0) {
            return;
        }
        try {
            logIdentity(application, packageName);
            ClassLoader loader = application.getClassLoader();
            Set<String> hooked = new LinkedHashSet<>();

            hooked.addAll(hookMethods(loader, SDK + "IGameCenterSDK$Stub$Proxy", PROXY_HOOKS));
            hooked.addAll(hookMethods(loader, SDK + "MiCommplatform", PLATFORM_HOOKS));
            hooked.addAll(hookMethods(loader, SDK + "MiGameSDK", PLATFORM_HOOKS));

            Log.i(TAG, "SDK 诊断挂载完成: " + hooked);
            if (hooked.isEmpty()) {
                Log.w(TAG, "SDK 诊断未挂上任何方法，类名可能随 SDK 版本变化");
            }
            hookLoginResult(loader);
        } catch (Throwable e) {
            Log.w(TAG, "SDK 初始化诊断不可用", e);
        }
    }

    /** 代理对象上要观察的调用：连接与登录。 */
    private static final String[] PROXY_HOOKS = {"ConnServiceNew", "miLogin", "init"};
    /** 平台入口上要观察的调用：初始化。 */
    private static final String[] PLATFORM_HOOKS = {"init", "Init", "isSupportMiGameSDK"};

    /**
     * 逐个方法名尝试挂载，单个失败不影响其他方法。
     *
     * @return 实际挂上的方法名。
     */
    private static List<String> hookMethods(ClassLoader loader, String className, String[] names)
            throws ClassNotFoundException {
        List<String> hooked = new ArrayList<>();
        Class<?> clazz;
        try {
            clazz = Class.forName(className, false, loader);
        } catch (ClassNotFoundException e) {
            Log.i(TAG, "类不存在: " + className);
            return hooked;
        }
        for (String name : names) {
            for (Method method : clazz.getDeclaredMethods()) {
                if (!method.getName().equals(name)) {
                    continue;
                }
                try {
                    Pine.hook(method, new LoggingHook(className + "#" + name));
                    hooked.add(clazz.getSimpleName() + "#" + name);
                } catch (Throwable e) {
                    Log.w(TAG, "挂载失败 " + className + "#" + name, e);
                }
            }
        }
        return hooked;
    }

    /** 打印调用参数与结果（裁剪长度，避免刷屏）。 */
    private static final class LoggingHook extends MethodHook {
        private final String label;

        LoggingHook(String label) {
            this.label = label;
        }

        @Override
        public void beforeCall(Pine.CallFrame callFrame) {
            Log.i(TAG, label + " 调用, args=" + describe(callFrame.args));
        }

        @Override
        public void afterCall(Pine.CallFrame callFrame) {
            Log.i(TAG, label + " 返回 " + describe(new Object[]{callFrame.getResult()}));
        }
    }

    /**
     * 观察登录结果里的错误码，命中 1546 时补一次身份快照。
     */
    private static void hookLoginResult(ClassLoader loader) {
        try {
            Class<?> loginResult = Class.forName(SDK + "entry.LoginResult", false, loader);
            Method getErrcode = loginResult.getMethod("getErrcode");
            Class<?> proxy = Class.forName(SDK + "IGameCenterSDK$Stub$Proxy", false, loader);
            for (Method method : proxy.getDeclaredMethods()) {
                if (!method.getName().equals("miLogin")) {
                    continue;
                }
                Pine.hook(method, new MethodHook() {
                    @Override
                    public void afterCall(Pine.CallFrame frame) throws Throwable {
                        Object result = frame.getResult();
                        if (result == null) {
                            return;
                        }
                        Object code = getErrcode.invoke(result);
                        Log.i(TAG, "miLogin 错误码: " + code);
                        if (Integer.valueOf(1546).equals(code)
                                || Integer.valueOf(-1546).equals(code)) {
                            Log.w(TAG, "命中 1546：应用包名/AppId 与开发者站不一致，"
                                    + "检查上一行的包名与签名是否仍为游戏自身");
                            logIdentity(SandboxEngine.getContext(), GAME_PACKAGE);
                        }
                    }
                });
                return;
            }
        } catch (Throwable e) {
            Log.i(TAG, "登录结果诊断不可用: " + e.getClass().getSimpleName());
        }
    }

    /**
     * 打印游戏自身的身份信息：包名、版本、签名、以及 manifest 里的小米参数。
     * 这三项正是 1546 的校验对象。
     */
    private static void logIdentity(Context context, String packageName) {
        try {
            PackageManager manager = context.getPackageManager();
            PackageInfo info = manager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES);
            String signature = "无";
            if (info.signatures != null && info.signatures.length > 0) {
                byte[] digest = MessageDigest.getInstance("MD5").digest(info.signatures[0].toByteArray());
                StringBuilder builder = new StringBuilder();
                for (byte b : digest) {
                    builder.append(String.format("%02x", b));
                }
                signature = builder.toString();
            }
            ApplicationInfo appInfo = info.applicationInfo;
            Bundle metaData = appInfo == null ? null : appInfo.metaData;
            Log.i(TAG, "身份快照: package=" + context.getPackageName()
                    + ", applicationInfo.packageName=" + (appInfo == null ? "null" : appInfo.packageName)
                    + ", version=" + info.versionName
                    + ", signatureMD5=" + signature
                    + ", miGameAppId=" + (metaData == null ? "null" : metaData.getString("miGameAppId")));
        } catch (Throwable e) {
            Log.w(TAG, "身份快照失败", e);
        }
    }

    /** 把参数列表压成一行短字符串。 */
    private static String describe(Object[] args) {
        if (args == null || args.length == 0) {
            return "[]";
        }
        StringBuilder builder = new StringBuilder("[");
        for (int i = 0; i < args.length; i++) {
            if (i > 0) {
                builder.append(", ");
            }
            Object arg = args[i];
            if (arg == null) {
                builder.append("null");
                continue;
            }
            String text = String.valueOf(arg);
            builder.append(text.length() > 80 ? text.substring(0, 80) + "…" : text);
        }
        return builder.append(']').toString();
    }
}
