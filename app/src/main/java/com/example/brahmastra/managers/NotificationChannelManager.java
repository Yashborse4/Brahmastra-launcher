package com.example.brahmastra.managers;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import com.example.brahmastra.LoginActivity;
import com.example.brahmastra.ModernLauncherActivity;
import com.example.brahmastra.R;
import com.example.brahmastra.utils.SessionManager;

/**
 * Manages notification channels for foreground service persistence
 * Implements "notification channel squatting" to prevent OEM power managers from killing services
 */
public class NotificationChannelManager {
    
    private static final String TAG = "NotificationChannelManager";
    
    // Channel IDs - use IMPORTANCE_MIN to avoid user annoyance
    public static final String KIOSK_CHANNEL_ID = "kiosk_system";
    public static final String PERSISTENCE_CHANNEL_ID = "kiosk_persistence";
    public static final String UPDATES_CHANNEL_ID = "kiosk_updates";
    
    // Notification IDs
    public static final int KIOSK_SERVICE_NOTIFICATION_ID = 1001;
    public static final int PERSISTENCE_NOTIFICATION_ID = 1002;
    public static final int UPDATE_NOTIFICATION_ID = 1003;
    
    private final Context context;
    private final NotificationManager notificationManager;
    
    public NotificationChannelManager(Context context) {
        this.context = context.getApplicationContext();
        this.notificationManager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        
        createNotificationChannels();
    }
    
    /**
     * Create all notification channels with OEM-friendly settings
     */
    private void createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Log.d(TAG, "Creating notification channels for Android 8+");
            
            // Main kiosk system channel - minimal importance, silent
            NotificationChannel kioskChannel = new NotificationChannel(
                    KIOSK_CHANNEL_ID,
                    "Kiosk System",
                    NotificationManager.IMPORTANCE_MIN  // Minimal importance - won't disturb user
            );
            kioskChannel.setDescription("Background kiosk system operations");
            kioskChannel.setSound(null, null);  // Silent notifications
            kioskChannel.setShowBadge(false);   // No badge count
            kioskChannel.enableLights(false);   // No LED light
            kioskChannel.enableVibration(false); // No vibration
            kioskChannel.setLockscreenVisibility(Notification.VISIBILITY_SECRET); // Hidden on lockscreen
            
            // Persistence channel - for keeping services alive
            NotificationChannel persistenceChannel = new NotificationChannel(
                    PERSISTENCE_CHANNEL_ID,
                    "Service Persistence",
                    NotificationManager.IMPORTANCE_MIN
            );
            persistenceChannel.setDescription("Maintains kiosk service connectivity");
            persistenceChannel.setSound(null, null);
            persistenceChannel.setShowBadge(false);
            persistenceChannel.enableLights(false);
            persistenceChannel.enableVibration(false);
            persistenceChannel.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
            
            // Updates channel - for app updates and maintenance
            NotificationChannel updatesChannel = new NotificationChannel(
                    UPDATES_CHANNEL_ID,
                    "System Updates",
                    NotificationManager.IMPORTANCE_LOW  // Slightly higher for important updates
            );
            updatesChannel.setDescription("App updates and maintenance notifications");
            updatesChannel.setSound(null, null);
            updatesChannel.setShowBadge(false);
            updatesChannel.enableLights(false);
            updatesChannel.enableVibration(false);
            updatesChannel.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
            
            // Create channels
            notificationManager.createNotificationChannel(kioskChannel);
            notificationManager.createNotificationChannel(persistenceChannel);
            notificationManager.createNotificationChannel(updatesChannel);
            
            Log.i(TAG, "Notification channels created successfully");
        } else {
            Log.d(TAG, "Pre-Android 8 - notification channels not needed");
        }
    }
    
    /**
     * Create persistent foreground service notification
     */
    public Notification createKioskServiceNotification() {
        boolean isLoggedIn = SessionManager.getInstance(context).isLoggedIn();
        Class<?> target = isLoggedIn ? ModernLauncherActivity.class : LoginActivity.class;
        Intent mainIntent = new Intent(context, target);
        mainIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context, 0, mainIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        
        return new NotificationCompat.Builder(context, KIOSK_CHANNEL_ID)
                .setContentTitle("Kiosk Mode Active")
                .setContentText("System is running in kiosk mode")
                .setSmallIcon(R.drawable.ic_launcher_foreground) // You may need to adjust this
                .setContentIntent(pendingIntent)
                .setOngoing(true)  // Cannot be dismissed by user
                .setSilent(true)   // No sound/vibration
                .setPriority(NotificationCompat.PRIORITY_MIN)  // Lowest priority
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)  // Hidden on lockscreen
                .setShowWhen(false)  // Don't show timestamp
                .build();
    }
    
    /**
     * Create periodic persistence notification to reset OEM idle timers
     */
    public Notification createPersistenceNotification(String status) {
        return new NotificationCompat.Builder(context, PERSISTENCE_CHANNEL_ID)
                .setContentTitle("System Active")
                .setContentText(status != null ? status : "Monitoring system status")
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .setShowWhen(false)
                .setAutoCancel(true)  // Can be dismissed
                .build();
    }
    
    /**
     * Create update notification
     */
    public Notification createUpdateNotification(String title, String message, boolean ongoing) {
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, UPDATES_CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(message)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)  // Low priority for updates
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .setShowWhen(true);
        
        if (ongoing) {
            builder.setOngoing(true);
        } else {
            builder.setAutoCancel(true);
        }
        
        return builder.build();
    }
    
    /**
     * Post persistent notification to reset OEM idle timer
     * Should be called every ≤30 seconds to prevent Chinese ROMs from killing service
     */
    public void postPersistenceHeartbeat(String status) {
        Notification notification = createPersistenceNotification(status);
        notificationManager.notify(PERSISTENCE_NOTIFICATION_ID, notification);
        
        // Auto-cancel after short delay to avoid notification spam
        android.os.Handler handler = new android.os.Handler(context.getMainLooper());
        handler.postDelayed(() -> {
            try {
                notificationManager.cancel(PERSISTENCE_NOTIFICATION_ID);
            } catch (Exception e) {
                Log.w(TAG, "Could not cancel persistence notification", e);
            }
        }, 2000); // Cancel after 2 seconds
        
        Log.d(TAG, "Persistence heartbeat posted: " + status);
    }
    
    /**
     * Post update notification
     */
    public void postUpdateNotification(String title, String message, boolean ongoing) {
        Notification notification = createUpdateNotification(title, message, ongoing);
        notificationManager.notify(UPDATE_NOTIFICATION_ID, notification);
        Log.d(TAG, "Update notification posted: " + title);
    }
    
    /**
     * Cancel update notification
     */
    public void cancelUpdateNotification() {
        notificationManager.cancel(UPDATE_NOTIFICATION_ID);
        Log.d(TAG, "Update notification cancelled");
    }
    
    /**
     * Cancel all notifications
     */
    public void cancelAllNotifications() {
        notificationManager.cancelAll();
        Log.d(TAG, "All notifications cancelled");
    }
    
    /**
     * Check if notification channels exist
     */
    public boolean areChannelsCreated() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return notificationManager.getNotificationChannel(KIOSK_CHANNEL_ID) != null &&
                   notificationManager.getNotificationChannel(PERSISTENCE_CHANNEL_ID) != null &&
                   notificationManager.getNotificationChannel(UPDATES_CHANNEL_ID) != null;
        }
        return true; // Pre-O devices don't need channels
    }
    
    /**
     * Get notification channel status for debugging
     */
    public String getChannelStatus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            StringBuilder status = new StringBuilder("Notification Channels:\n");
            
            NotificationChannel kioskChannel = notificationManager.getNotificationChannel(KIOSK_CHANNEL_ID);
            status.append("• Kiosk: ").append(kioskChannel != null ? "✅" : "❌").append("\n");
            
            NotificationChannel persistenceChannel = notificationManager.getNotificationChannel(PERSISTENCE_CHANNEL_ID);
            status.append("• Persistence: ").append(persistenceChannel != null ? "✅" : "❌").append("\n");
            
            NotificationChannel updatesChannel = notificationManager.getNotificationChannel(UPDATES_CHANNEL_ID);
            status.append("• Updates: ").append(updatesChannel != null ? "✅" : "❌");
            
            return status.toString();
        } else {
            return "Notification channels not required (Android < 8)";
        }
    }
    
    /**
     * Static helper to create notification channel manager
     */
    public static NotificationChannelManager getInstance(Context context) {
        return new NotificationChannelManager(context);
    }
    
    /**
     * Check if OEM likely uses aggressive power management
     */
    public static boolean isAggressivePowerManagementOEM() {
        String manufacturer = Build.MANUFACTURER.toLowerCase();
        return manufacturer.contains("xiaomi") || 
               manufacturer.contains("oppo") || 
               manufacturer.contains("realme") ||
               manufacturer.contains("vivo") ||
               manufacturer.contains("huawei") ||
               manufacturer.contains("honor") ||
               manufacturer.contains("oneplus");
    }
    
    /**
     * Get recommended heartbeat interval based on OEM
     */
    public static long getRecommendedHeartbeatInterval() {
        if (isAggressivePowerManagementOEM()) {
            return 20 * 1000; // 20 seconds for aggressive OEMs
        } else {
            return 30 * 1000; // 30 seconds for standard Android
        }
    }
}