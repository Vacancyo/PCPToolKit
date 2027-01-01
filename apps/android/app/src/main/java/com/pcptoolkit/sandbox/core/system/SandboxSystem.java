package com.pcptoolkit.sandbox.core.system;


import java.util.ArrayList;
import java.util.List;


import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.core.system.accounts.SandboxAccountManagerService;
import com.pcptoolkit.sandbox.core.system.am.SandboxActivityManagerService;
import com.pcptoolkit.sandbox.core.system.am.SandboxJobManagerService;
import com.pcptoolkit.sandbox.core.system.notification.SandboxNotificationManagerService;
import com.pcptoolkit.sandbox.core.system.os.SandboxStorageManagerService;
import com.pcptoolkit.sandbox.core.system.pm.SandboxPackageManagerService;

import com.pcptoolkit.sandbox.core.system.user.SandboxUserManagerService;



public class SandboxSystem {
    private static volatile SandboxSystem sandboxSystem;
    private final List<ISystemService> services = new ArrayList<>();
    private enum State { NOT_STARTED, STARTING, READY, FAILED }
    private volatile State state = State.NOT_STARTED;

    public boolean isReady() { return state == State.READY; }

    public static SandboxSystem getSystem() {
        if (sandboxSystem == null) {
            synchronized (SandboxSystem.class) {
                if (sandboxSystem == null) {
                    sandboxSystem = new SandboxSystem();
                }
            }
        }
        return sandboxSystem;
    }

    public synchronized void startup() {
        if (state == State.READY) return;
        // Partial systemReady() calls may register listeners or modify persistent state.
        // Do not repeat those side effects in the same process after a failure.
        if (state != State.NOT_STARTED) {
            throw new IllegalStateException("Sandbox startup state: " + state);
        }
        state = State.STARTING;
        try {
            SandboxEnvironment.load();

            services.add(SandboxPackageManagerService.get());
            services.add(SandboxUserManagerService.get());
            services.add(SandboxActivityManagerService.get());
            services.add(SandboxJobManagerService.get());
            services.add(SandboxStorageManagerService.get());

            services.add(SandboxProcessManagerService.get());
            services.add(SandboxAccountManagerService.get());
            services.add(SandboxNotificationManagerService.get());

            for (ISystemService service : services) {
                service.systemReady();
            }

            JarManager.getInstance().initializeAsync();
            state = State.READY;
        } catch (RuntimeException | Error failure) {
            state = State.FAILED;
            throw failure;
        }

    }
}
