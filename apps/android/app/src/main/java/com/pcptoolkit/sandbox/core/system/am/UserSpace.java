package com.pcptoolkit.sandbox.core.system.am;

import android.os.IBinder;

import java.util.HashMap;
import java.util.Map;


public class UserSpace {
    public final ActiveServices activeServices = new ActiveServices();
    public final ActivityStack stack = new ActivityStack();
    public final Map<IBinder, PendingIntentRecord> intentSenderRecords = new HashMap<>();
}
