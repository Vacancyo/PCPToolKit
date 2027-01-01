package com.pcptoolkit.sandbox.utils;

import java.util.HashSet;

import com.pcptoolkit.sandbox.SandboxEngine;

public class MethodParameterUtils {

    public static <T> T getFirstParam(Object[] args, Class<T> tClass) {
        int index = ArrayUtils.indexOfFirst(args, tClass);
        return index >= 0 ? tClass.cast(args[index]) : null;
    }

    public static String replaceFirstAppPkg(Object[] args) {
        int index = ArrayUtils.indexOfFirst(args, String.class);
        if (index == -1) return null;
        int userId = SandboxEngine.getUserId();
        for (int i = index; i < args.length; i++) {
            if (args[i] instanceof String) {
                String value = (String) args[i];
                if (SandboxEngine.get().isInstalled(value, userId)) {
                    args[i] = SandboxEngine.getHostPkg();
                    return value;
                }
            }
        }
        return null;
    }

    public static void replaceAllAppPkg(Object[] args) {
        int index = ArrayUtils.indexOfFirst(args, String.class);
        if (index == -1) return;
        int userId = SandboxEngine.getUserId();
        String hostPkg = null;
        for (int i = index; i < args.length; i++) {
            if (args[i] instanceof String) {
                String value = (String) args[i];
                if (SandboxEngine.get().isInstalled(value, userId)) {
                    if (hostPkg == null) hostPkg = SandboxEngine.getHostPkg();
                    args[i] = hostPkg;
                }
            }
        }
    }

    public static void replaceFirstUid(Object[] args) {
        int index = ArrayUtils.indexOfFirst(args, Integer.class);
        if (index == -1) return;
        int sandboxUid = SandboxEngine.getSandboxUid();
        int hostUid = SandboxEngine.getHostUid();
        // Historical API name notwithstanding, all matching UIDs are replaced.
        for (int i = index; i < args.length; i++) {
            if (args[i] instanceof Integer && (int) args[i] == sandboxUid) {
                args[i] = hostUid;
            }
        }
    }

    public static void replaceLastUid(Object[] args) {
        int index = ArrayUtils.indexOfLast(args, Integer.class);
        if (index != -1) {
            int uid = (int) args[index];
            if (uid == SandboxEngine.getSandboxUid()) {
                args[index] = SandboxEngine.getHostUid();
            }
        }
    }

    public static String replaceLastAppPkg(Object[] args) {
        int index = ArrayUtils.indexOfLast(args, String.class);
        if (index != -1) {
            String pkg = (String) args[index];
            if (SandboxEngine.get().isInstalled(pkg, SandboxEngine.getUserId())) {
                args[index] = SandboxEngine.getHostPkg();
            }
            return pkg;
        }
        return null;
    }

    public static Class<?>[] getAllInterface(Class<?> clazz) {
        HashSet<Class<?>> classes = new HashSet<>();
        for (Class<?> current = clazz; current != null && current != Object.class;
             current = current.getSuperclass()) {
            for (Class<?> type : current.getInterfaces()) {
                classes.add(type);
            }
        }
        return classes.toArray(new Class<?>[classes.size()]);
    }

    public static int toInt(Object obj){
        if(obj instanceof Long){
            return ((Long) obj).intValue();
        }
        return (int)obj;
    }

    public static void replaceUserIdIfNeeded(Object[] args, int index) {
        if (args == null || index < 0 || index >= args.length) {
            return;
        }
        if (args[index] instanceof Integer) {
            int userId = (Integer) args[index];
            int hostUserId = SandboxEngine.getHostUserId();
            if (userId == 0 && hostUserId != 0) {
                args[index] = hostUserId;
            }
        }
    }
}
