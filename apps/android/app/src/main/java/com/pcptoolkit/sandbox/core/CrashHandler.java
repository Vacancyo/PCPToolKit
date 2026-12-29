package com.pcptoolkit.sandbox.core;

import android.content.Context;
import android.os.Process;

import com.pcptoolkit.sandbox.SandboxEngine;
import com.pcptoolkit.sandbox.app.SandboxActivityThread;
import com.pcptoolkit.sandbox.utils.Slog;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.concurrent.atomic.AtomicBoolean;

public final class CrashHandler implements Thread.UncaughtExceptionHandler {
    private static final String TAG = "CrashHandler";
    private static boolean installed;
    private final Thread.UncaughtExceptionHandler previous;
    private final AtomicBoolean handling = new AtomicBoolean();

    private CrashHandler(Thread.UncaughtExceptionHandler previous) {
        this.previous = previous;
    }

    public static synchronized void create() {
        if (installed) return;
        Thread.setDefaultUncaughtExceptionHandler(
                new CrashHandler(Thread.getDefaultUncaughtExceptionHandler()));
        installed = true;
    }

    @Override
    public void uncaughtException(Thread thread, Throwable error) {
        // Only one fatal error can own crash reporting. A recursive previous
        // handler must not re-enter itself through this handler.
        if (!handling.compareAndSet(false, true)) {
            Process.killProcess(Process.myPid());
            return;
        }
        try {
            Slog.e(TAG, "Uncaught exception in " + thread.getName(), error);
        } catch (Throwable ignored) {
            // Continue even if logcat is unavailable.
        }
        try {
            writeCrashLog(thread, error);
        } catch (Throwable ignored) {
            // Diagnostics must never prevent termination.
        }
        try {
            Thread.UncaughtExceptionHandler callback = SandboxEngine.get().getExceptionHandler();
            if (callback != null && callback != this && callback != previous) {
                callback.uncaughtException(thread, error);
            }
        } catch (Throwable ignored) {
            // A callback failure must not suppress the original exception.
        }

        try {
            if (previous != null && previous != this) {
                previous.uncaughtException(thread, error);
            }
        } catch (Throwable ignored) {
            // Do not let a failing previous handler leave a broken process alive.
        } finally {
            // Android's default handler normally terminates the process itself.
            // This fallback also covers a missing or returning handler.
            Process.killProcess(Process.myPid());
        }
    }

    private static void writeCrashLog(Thread thread, Throwable error) {
        Context context = SandboxEngine.getContext();
        if (context == null) return;
        File directory = new File(context.getFilesDir(), "crash_logs");
        if (!directory.isDirectory() && !directory.mkdirs()) return;
        File file = new File(directory, "crash_" + System.currentTimeMillis()
                + "_" + Process.myPid() + "_" + thread.getId() + ".log");
        try (PrintWriter writer = new PrintWriter(new FileWriter(file))) {
            writer.println("=== CRASH LOG ===");
            writer.println("Timestamp: " + System.currentTimeMillis());
            writer.println("Thread: " + thread.getName());
            String packageName = context.getPackageName();
            try {
                if (SandboxEngine.get().isSandboxAppProcess()) {
                    String guest = SandboxActivityThread.getAppPackageName();
                    if (guest != null) packageName = guest;
                }
            } catch (Throwable ignored) {
                // Host package remains available for early startup crashes.
            }
            writer.println("Package: " + packageName);
            writer.println("=== STACK TRACE ===");
            error.printStackTrace(writer);
        } catch (Exception ignored) {
            // Logcat and the original Android handler provide fallback diagnostics.
        }
    }
}
