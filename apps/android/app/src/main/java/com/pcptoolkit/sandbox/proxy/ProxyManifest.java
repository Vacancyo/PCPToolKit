package com.pcptoolkit.sandbox.proxy;

import java.util.Locale;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.media.SandboxMediaContract;


public class ProxyManifest {
    public static final int FREE_COUNT = 16;

    private static String proxyName(Class<?> proxyClass, int index) {
        return proxyClass.getName() + "$P" + index;
    }

    public static boolean isProxy(String msg) {
        return getBindProvider().equals(msg) || msg.contains("proxy_content_provider_");
    }

    public static String getBindProvider() {
        return SandboxEngine.getHostPkg() + ".sandbox.SystemCallProvider";
    }

    public static String getProxyAuthorities(int index) {
        return String.format(Locale.CHINA, "%s.proxy_content_provider_%d", SandboxEngine.getHostPkg(), index);
    }

    public static String getProxyPendingActivity(int index) {
        return proxyName(ProxyPendingActivity.class, index);
    }

    public static String getProxyActivity(int index) {
        return proxyName(ProxyActivity.class, index);
    }

    public static String getLandscapeProxyActivity(int index) {
        return proxyName(LandscapeProxyActivity.class, index);
    }

    public static String TransparentProxyActivity(int index) {
        return proxyName(TransparentProxyActivity.class, index);
    }

    public static String getProxyService(int index) {
        return proxyName(ProxyService.class, index);
    }

    public static String getProxyJobService(int index) {
        return proxyName(ProxyJobService.class, index);
    }

    public static String getProxyFileProvider() {
        return SandboxEngine.getHostPkg() + ".sandbox.FileProvider";
    }

    public static String getMediaProviderAuthority() {
        return SandboxMediaContract.getPrivateAuthority();
    }

    public static String getProxyReceiver() {
        return SandboxEngine.getHostPkg() + ".stub_receiver";
    }

    public static String getProcessName(int bPid) {
        return SandboxEngine.getHostPkg() + ":p" + bPid;
    }
}
