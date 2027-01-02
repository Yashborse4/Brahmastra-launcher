package com.example.brahmastra.services;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.brahmastra.AppConfig;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight NotificationListenerService that tracks active notification counts
 * and the latest preview snippet per package for Material You badges and context cards.
 */
public class LauncherNotificationListenerService extends NotificationListenerService {

    public static final class NotificationPreview {
        @NonNull public final String title;
        @NonNull public final String text;
        public final long postTimeMs;
        public final int count;
        @Nullable public final PendingIntent contentIntent;

        public NotificationPreview(
                @NonNull String title,
                @NonNull String text,
                long postTimeMs,
                int count,
                @Nullable PendingIntent contentIntent) {
            this.title = title;
            this.text = text;
            this.postTimeMs = postTimeMs;
            this.count = count;
            this.contentIntent = contentIntent;
        }
    }

    public static final String ACTION_INCOMING_NOTIFICATION = "com.example.brahmastra.INCOMING_NOTIFICATION";
    public static final String EXTRA_NOTIF_PACKAGE = "extra_notif_package";
    public static final String EXTRA_NOTIF_TITLE = "extra_notif_title";
    public static final String EXTRA_NOTIF_TEXT = "extra_notif_text";

    private static final ConcurrentHashMap<String, Integer> ACTIVE_COUNTS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, NotificationPreview> LATEST_PREVIEWS = new ConcurrentHashMap<>();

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
        broadcastIncomingBanner(sbn);
    }

    private void broadcastIncomingBanner(@NonNull StatusBarNotification sbn) {
        try {
            String pkg = sbn.getPackageName();
            if (pkg == null || pkg.isEmpty() || pkg.equals(getPackageName())) {
                return;
            }
            Notification notification = sbn.getNotification();
            if (notification == null || (notification.flags & Notification.FLAG_GROUP_SUMMARY) != 0) {
                return;
            }
            String title = "";
            String text = "";
            Bundle extras = notification.extras;
            if (extras != null) {
                CharSequence convTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE);
                CharSequence rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE);
                CharSequence rawBigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
                CharSequence rawText = extras.getCharSequence(Notification.EXTRA_TEXT);
                CharSequence subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT);
                if (!TextUtils.isEmpty(convTitle)) {
                    title = convTitle.toString().trim();
                } else if (!TextUtils.isEmpty(rawTitle)) {
                    title = rawTitle.toString().trim();
                }
                if (!TextUtils.isEmpty(rawBigText)) {
                    text = rawBigText.toString().trim();
                } else if (!TextUtils.isEmpty(rawText)) {
                    text = rawText.toString().trim();
                } else if (!TextUtils.isEmpty(subText)) {
                    text = subText.toString().trim();
                }
                // WhatsApp / MessagingStyle fallback: extract the latest message text & sender if extras.text is empty
                if (text.isEmpty() || title.isEmpty()) {
                    android.os.Parcelable[] messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES);
                    if (messages != null && messages.length > 0) {
                        Object last = messages[messages.length - 1];
                        if (last instanceof Bundle) {
                            Bundle msgBundle = (Bundle) last;
                            CharSequence msgText = msgBundle.getCharSequence("text");
                            CharSequence sender = msgBundle.getCharSequence("sender");
                            if (text.isEmpty() && !TextUtils.isEmpty(msgText)) {
                                text = msgText.toString().trim();
                            }
                            if (title.isEmpty() && !TextUtils.isEmpty(sender)) {
                                title = sender.toString().trim();
                            }
                        }
                    }
                }
                // If group conversation has a separate sender, prefix the message clearly
                if (!TextUtils.isEmpty(convTitle) && !TextUtils.isEmpty(rawTitle)
                        && !convTitle.toString().trim().equalsIgnoreCase(rawTitle.toString().trim())
                        && !text.isEmpty()) {
                    text = rawTitle.toString().trim() + ": " + text;
                }
            }
            if (title.isEmpty() && text.isEmpty()) {
                return;
            }
            Intent bannerIntent = new Intent(ACTION_INCOMING_NOTIFICATION);
            bannerIntent.setPackage(getPackageName());
            bannerIntent.putExtra(EXTRA_NOTIF_PACKAGE, pkg);
            bannerIntent.putExtra(EXTRA_NOTIF_TITLE, title);
            bannerIntent.putExtra(EXTRA_NOTIF_TEXT, text);
            sendBroadcast(bannerIntent);
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        rebuildCounts();
        broadcastChanged();
    }

    @Override
    public void onListenerDisconnected() {
        ACTIVE_COUNTS.clear();
        LATEST_PREVIEWS.clear();
        broadcastChanged();
        super.onListenerDisconnected();
    }

    private void rebuildCounts() {
        try {
            StatusBarNotification[] active = getActiveNotifications();
            Map<String, Integer> childCounts = new HashMap<>();
            Map<String, Integer> summaryNumbers = new HashMap<>();
            Map<String, NotificationPreview> nextPreviews = new HashMap<>();
            if (active != null) {
                for (StatusBarNotification sbn : active) {
                    if (sbn == null || sbn.isOngoing()) {
                        continue;
                    }
                    String pkg = sbn.getPackageName();
                    if (pkg == null || pkg.isEmpty()) {
                        continue;
                    }
                    Notification notification = sbn.getNotification();
                    if (notification == null) {
                        continue;
                    }
                    Bundle extras = notification.extras;
                    boolean isSummary = (notification.flags & Notification.FLAG_GROUP_SUMMARY) != 0;
                    int itemCount = resolveNotificationMessageCount(notification, extras);

                    if (isSummary) {
                        if (itemCount > 0) {
                            Integer prevSummary = summaryNumbers.get(pkg);
                            summaryNumbers.put(pkg, prevSummary == null ? itemCount : Math.max(prevSummary, itemCount));
                        }
                    } else {
                        Integer existingChildCount = childCounts.get(pkg);
                        childCounts.put(pkg, existingChildCount == null ? itemCount : existingChildCount + itemCount);
                    }

                    String title = "";
                    String text = "";
                    if (extras != null) {
                        CharSequence rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE);
                        CharSequence rawBigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
                        CharSequence rawText = extras.getCharSequence(Notification.EXTRA_TEXT);
                        if (rawTitle != null) {
                            title = rawTitle.toString().trim();
                        }
                        if (!TextUtils.isEmpty(rawBigText)) {
                            text = rawBigText.toString().trim();
                        } else if (rawText != null) {
                            text = rawText.toString().trim();
                        }
                    }
                    if (title.isEmpty() && text.isEmpty()) {
                        continue;
                    }
                    long postTime = sbn.getPostTime();
                    NotificationPreview existing = nextPreviews.get(pkg);
                    if (existing == null || postTime >= existing.postTimeMs) {
                        nextPreviews.put(pkg, new NotificationPreview(
                                title, text, postTime, 1, notification.contentIntent));
                    }
                }
            }

            // Prefer actual child message sum (avoids double-counting WhatsApp group summaries);
            // fall back to summary notification.number only when no child notifications are present.
            Map<String, Integer> nextCounts = new HashMap<>(childCounts);
            for (Map.Entry<String, Integer> entry : summaryNumbers.entrySet()) {
                String pkg = entry.getKey();
                Integer childSum = nextCounts.get(pkg);
                if (childSum == null || childSum == 0) {
                    nextCounts.put(pkg, entry.getValue());
                }
            }

            // Stamp final active count onto each package's latest preview
            for (Map.Entry<String, NotificationPreview> entry : new HashMap<>(nextPreviews).entrySet()) {
                String pkg = entry.getKey();
                NotificationPreview p = entry.getValue();
                Integer c = nextCounts.get(pkg);
                nextPreviews.put(pkg, new NotificationPreview(
                        p.title, p.text, p.postTimeMs, c != null ? c : 1, p.contentIntent));
            }

            ACTIVE_COUNTS.putAll(nextCounts);
            ACTIVE_COUNTS.keySet().retainAll(nextCounts.keySet());
            LATEST_PREVIEWS.putAll(nextPreviews);
            LATEST_PREVIEWS.keySet().retainAll(nextPreviews.keySet());
        } catch (Exception ignored) {
        }
    }

    private static int resolveNotificationMessageCount(@NonNull Notification notification, @Nullable Bundle extras) {
        if (notification.number > 0) {
            return notification.number;
        }
        if (extras != null) {
            android.os.Parcelable[] messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES);
            if (messages != null && messages.length > 0) {
                return messages.length;
            }
            CharSequence[] textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            if (textLines != null && textLines.length > 0) {
                return textLines.length;
            }
        }
        return 1;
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

    @Nullable
    public static NotificationPreview getLatestNotificationPreview(@Nullable String packageName) {
        if (packageName == null || packageName.trim().isEmpty()) {
            return null;
        }
        return LATEST_PREVIEWS.get(packageName.trim());
    }

    @NonNull
    public static Map<String, Integer> getSnapshot() {
        return Collections.unmodifiableMap(new HashMap<>(ACTIVE_COUNTS));
    }
}
