package com.example.brahmastra.services;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.Nullable;

import com.example.brahmastra.managers.NotificationChannelManager;
import com.example.brahmastra.managers.SilentUpdateManager;
import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Foreground service for maintaining kiosk app lifecycle
 * Uses notification channel squatting to prevent OEM power managers from killing the app
 */
public class KioskPersistenceService extends Service {
    
    private static final String TAG = "KioskPersistenceService";
    
    private NotificationChannelManager notificationManager;
    private SilentUpdateManager updateManager;
    
    // Service lifecycle
    private final AtomicBoolean isRunning = new AtomicBoolean(false);
    private Handler mainHandler;
    private Runnable heartbeatRunnable;
    
    // Service state
    private long startTime;
    private long lastHeartbeat;
    private int heartbeatCount = 0;
    
    // Binder for activity communication
    private final IBinder binder = new KioskPersistenceBinder();
    
    public class KioskPersistenceBinder extends Binder {
        public KioskPersistenceService getService() {
            return KioskPersistenceService.this;
        }
    }
    
    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "KioskPersistenceService created");
        
        // Initialize managers
        notificationManager = NotificationChannelManager.getInstance(this);
        updateManager = SilentUpdateManager.getInstance(this);
        
        // Initialize handlers
        mainHandler = new Handler(Looper.getMainLooper());
        
        startTime = System.currentTimeMillis();
        lastHeartbeat = startTime;
    }
    
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.d(TAG, "KioskPersistenceService started");
        
        if (!isRunning.get()) {
            startForegroundService();
            startHeartbeatLoop();
            isRunning.set(true);
        }
        
        // Return STICKY to ensure service restarts if killed by system
        return START_STICKY;
    }
    
    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        Log.d(TAG, "Service bound");
        return binder;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        Log.w(TAG, "Task removed - scheduling watchdog restart for KioskPersistenceService");
        try {
            Intent restartIntent = new Intent(getApplicationContext(), KioskPersistenceService.class);
            restartIntent.setPackage(getPackageName());
            int piFlags = android.app.PendingIntent.FLAG_ONE_SHOT | android.app.PendingIntent.FLAG_IMMUTABLE;
            android.app.PendingIntent pendingIntent = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O
                    ? android.app.PendingIntent.getForegroundService(getApplicationContext(), 1001, restartIntent, piFlags)
                    : android.app.PendingIntent.getService(getApplicationContext(), 1001, restartIntent, piFlags);
            android.app.AlarmManager alarmManager =
                    (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
            if (alarmManager != null) {
                alarmManager.set(
                        android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        android.os.SystemClock.elapsedRealtime() + 500,
                        pendingIntent
                );
            }
        } catch (Exception e) {
            Log.e(TAG, "Error scheduling watchdog restart", e);
        }
        super.onTaskRemoved(rootIntent);
    }
    
    @Override
    public void onDestroy() {
        Log.d(TAG, "KioskPersistenceService destroyed");
        
        isRunning.set(false);
        
        if (heartbeatRunnable != null && mainHandler != null) {
            mainHandler.removeCallbacks(heartbeatRunnable);
        }
        
        if (notificationManager != null) {
            notificationManager.cancelAllNotifications();
        }
        
        super.onDestroy();
    }
    
    private void startForegroundService() {
        try {
            // Create and start foreground notification
            android.app.Notification notification = notificationManager.createKioskServiceNotification();
            startForeground(NotificationChannelManager.KIOSK_SERVICE_NOTIFICATION_ID, notification);
            
            Log.i(TAG, "Foreground service started with persistent notification");
        } catch (Exception e) {
            Log.e(TAG, "Failed to start foreground service", e);
        }
    }
    
    private void startHeartbeatLoop() {
        long heartbeatInterval = NotificationChannelManager.getRecommendedHeartbeatInterval();
        
        heartbeatRunnable = new Runnable() {
            @Override
            public void run() {
                if (isRunning.get()) {
                    performHeartbeat();
                    
                    // Schedule next heartbeat
                    mainHandler.postDelayed(this, heartbeatInterval);
                }
            }
        };
        
        // Start first heartbeat
        mainHandler.post(heartbeatRunnable);
        
        Log.i(TAG, "Heartbeat loop started with interval: " + heartbeatInterval + "ms");
    }
    
    private void performHeartbeat() {
        try {
            heartbeatCount++;
            lastHeartbeat = System.currentTimeMillis();
            
            String status = getServiceStatus();
            
            // Post persistence notification to reset OEM idle timer
            notificationManager.postPersistenceHeartbeat(status);
            
            // Log heartbeat for debugging
            Log.d(TAG, "Heartbeat #" + heartbeatCount + ": " + status);
            
            // Perform additional maintenance tasks periodically
            if (heartbeatCount % 10 == 0) { // Every 10th heartbeat
                performMaintenanceTasks();
            }
            
        } catch (Exception e) {
            Log.e(TAG, "Error during heartbeat", e);
        }
    }
    
    private void performMaintenanceTasks() {
        try {
            // Check device admin status
            boolean isAdminActive = BrahmastraDeviceAdminReceiver.isAdminActive(this);
            
            // Check kiosk mode status
            boolean isKioskModeActive = BrahmastraDeviceAdminReceiver.isKioskModeActive(this);
            
            // Log system status
            Log.i(TAG, "Maintenance check - Admin: " + (isAdminActive ? "✅" : "❌") + 
                       ", Kiosk: " + (isKioskModeActive ? "✅" : "❌"));
            
            // Check for updates (if configured)
            checkForUpdates();
            
        } catch (Exception e) {
            Log.e(TAG, "Error during maintenance tasks", e);
        }
    }
    
    private void checkForUpdates() {
        // This is a placeholder for update checking logic
        // In a real implementation, you might check a server for new APK versions
        
        if (updateManager.isSilentInstallSupported()) {
            String capabilities = updateManager.getInstallationCapabilities();
            Log.d(TAG, "Update capabilities: " + capabilities);
        }
    }
    
    private String getServiceStatus() {
        long uptime = System.currentTimeMillis() - startTime;
        long uptimeMinutes = uptime / (1000 * 60);
        
        SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());
        String currentTime = timeFormat.format(new Date());
        
        if (uptimeMinutes < 60) {
            return "Active " + uptimeMinutes + "m - " + currentTime;
        } else {
            long uptimeHours = uptimeMinutes / 60;
            long remainingMinutes = uptimeMinutes % 60;
            return "Active " + uptimeHours + "h " + remainingMinutes + "m - " + currentTime;
        }
    }
    
    // Public methods for service interaction
    
    /**
     * Get service uptime in milliseconds
     */
    public long getUptime() {
        return System.currentTimeMillis() - startTime;
    }
    
    /**
     * Get last heartbeat timestamp
     */
    public long getLastHeartbeat() {
        return lastHeartbeat;
    }
    
    /**
     * Get total heartbeat count
     */
    public int getHeartbeatCount() {
        return heartbeatCount;
    }
    
    /**
     * Get service running status
     */
    public boolean isServiceRunning() {
        return isRunning.get();
    }
    
    /**
     * Get detailed service status
     */
    public String getDetailedStatus() {
        StringBuilder status = new StringBuilder("Kiosk Persistence Service:\n");
        status.append("• Running: ").append(isRunning.get() ? "✅" : "❌").append("\n");
        status.append("• Uptime: ").append(getServiceStatus()).append("\n");
        status.append("• Heartbeats: ").append(heartbeatCount).append("\n");
        status.append("• Device Admin: ").append(BrahmastraDeviceAdminReceiver.isAdminActive(this) ? "✅" : "❌").append("\n");
        status.append("• OEM: ").append(NotificationChannelManager.isAggressivePowerManagementOEM() ? "⚠️ Aggressive" : "✅ Standard").append("\n");
        
        if (notificationManager != null) {
            status.append("\n").append(notificationManager.getChannelStatus());
        }
        
        return status.toString();
    }
    
    /**
     * Trigger immediate heartbeat
     */
    public void triggerHeartbeat() {
        if (isRunning.get()) {
            performHeartbeat();
        }
    }
    
    /**
     * Post update notification
     */
    public void postUpdateNotification(String title, String message, boolean ongoing) {
        if (notificationManager != null) {
            notificationManager.postUpdateNotification(title, message, ongoing);
        }
    }
    
    /**
     * Cancel update notification
     */
    public void cancelUpdateNotification() {
        if (notificationManager != null) {
            notificationManager.cancelUpdateNotification();
        }
    }
    
    // Static helpers
    
    /**
     * Start the persistence service
     */
    public static void startService(android.content.Context context) {
        Intent serviceIntent = new Intent(context, KioskPersistenceService.class);
        
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent);
        } else {
            context.startService(serviceIntent);
        }
        
        Log.d(TAG, "Persistence service start requested");
    }
    
    /**
     * Stop the persistence service
     */
    public static void stopService(android.content.Context context) {
        Intent serviceIntent = new Intent(context, KioskPersistenceService.class);
        context.stopService(serviceIntent);
        
        Log.d(TAG, "Persistence service stop requested");
    }
    
    /**
     * Check if service is likely running (basic check)
     */
    public static boolean isServiceRunning(android.content.Context context) {
        android.app.ActivityManager manager = (android.app.ActivityManager) context.getSystemService(android.content.Context.ACTIVITY_SERVICE);
        if (manager != null) {
            for (android.app.ActivityManager.RunningServiceInfo service : manager.getRunningServices(Integer.MAX_VALUE)) {
                if (KioskPersistenceService.class.getName().equals(service.service.getClassName())) {
                    return true;
                }
            }
        }
        return false;
    }
}