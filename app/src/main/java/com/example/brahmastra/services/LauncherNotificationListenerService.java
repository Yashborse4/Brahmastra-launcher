package com.example.brahmastra.services;

import android.content.Intent;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import androidx.annotation.NonNull;

import com.example.brahmastra.AppConfig;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight NotificationListenerService that tracks active notification counts
 * per package so app icons can display clean Material You dot badges.
 */
public class LauncherNotificationListenerService extends NotificationListenerService {

    private static final ConcurrentHashMap<String, Integer> ACTIVE_COUNTS = new ConcurrentHashMap<>();

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        rebuildCounts();
        broadcastChanged();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || sbn.isOngoing()) {
            return;
        }
        rebuildCounts();
        broadcastChanged();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        rebuildCounts();
        broadcastChanged();
    }

    @Override
    public void onListenerDisconnected() {
        ACTIVE_COUNTS.clear();
        broadcastChanged();
        super.onListenerDisconnected();
    }

    private void rebuildCounts() {
        try {
            StatusBarNotification[] active = getActiveNotifications();
            Map<String, Integer> next = new HashMap<>();
            if (active != null) {
                for (StatusBarNotification sbn : active) {
                    if (sbn == null || sbn.isOngoing()) {
                        continue;
                    }
                    String pkg = sbn.getPackageName();
                    if (pkg != null) {
                        Integer count = next.get(pkg);
                        next.put(pkg, count == null ? 1 : count + 1);
                    }
                }
            }
            ACTIVE_COUNTS.clear();
            ACTIVE_COUNTS.putAll(next);
        } catch (Exception ignored) {
        }
    }

    private void broadcastChanged() {
        Intent intent = new Intent(AppConfig.ACTION_NOTIFICATION_BADGES_CHANGED);
        intent.setPackage(getPackageName());
        sendBroadcast(intent);
    }

    public static int getBadgeCount(@NonNull String packageName) {
        Integer count = ACTIVE_COUNTS.get(packageName);
        return count != null ? count : 0;
    }

    public static boolean hasBadge(@NonNull String packageName) {
        return getBadgeCount(packageName) > 0;
    }

    @NonNull
    public static Map<String, Integer> getSnapshot() {
        return Collections.unmodifiableMap(new HashMap<>(ACTIVE_COUNTS));
    }
}
