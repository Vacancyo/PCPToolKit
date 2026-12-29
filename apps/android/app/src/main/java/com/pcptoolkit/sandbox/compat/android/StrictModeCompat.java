package com.pcptoolkit.sandbox.compat.android;

import com.pcptoolkit.sandbox.mirror.android.os.MirrorStrictMode;

public class StrictModeCompat {
    public static int DETECT_VM_FILE_URI_EXPOSURE = MirrorStrictMode.get().DETECT_VM_FILE_URI_EXPOSURE() == null ?
            (0x20 << 8) : MirrorStrictMode.get().DETECT_VM_FILE_URI_EXPOSURE();

    public static int PENALTY_DEATH_ON_FILE_URI_EXPOSURE = MirrorStrictMode.get().PENALTY_DEATH_ON_FILE_URI_EXPOSURE() == null ?
            (0x04 << 24) : MirrorStrictMode.get().PENALTY_DEATH_ON_FILE_URI_EXPOSURE();

    public static boolean disableDeathOnFileUriExposure(){
        try {
            MirrorStrictMode.get().disableDeathOnFileUriExposure();
            return true;
        } catch (Throwable e) {
            try {
                int sVmPolicyMask = MirrorStrictMode.get().sVmPolicyMask();
                sVmPolicyMask &= ~(DETECT_VM_FILE_URI_EXPOSURE | PENALTY_DEATH_ON_FILE_URI_EXPOSURE);
                MirrorStrictMode.get()._set_sVmPolicyMask(sVmPolicyMask);
                return true;
            } catch (Throwable e2) {
                e2.printStackTrace();
            }
        }
        return false;
    }
}
