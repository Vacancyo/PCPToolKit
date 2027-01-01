package com.pcptoolkit.sandbox.core.system.notification;

import android.app.NotificationChannel;
import android.app.NotificationChannelGroup;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;


public class NotificationRecord {
    public final Map<String, NotificationChannel> notificationChannels = new HashMap<>();
    public final Map<String, NotificationChannelGroup> notificationChannelGroups = new HashMap<>();
    public final Set<Integer> ids = new HashSet<>();
}
