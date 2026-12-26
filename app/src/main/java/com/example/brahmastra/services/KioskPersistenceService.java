package com.example.brahmastra.services;

import android.app.ActivityManager;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.admin.DevicePolicyManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.LoginActivity;
import com.example.brahmastra.ModernLauncherActivity;
import com.example.brahmastra.activities.TrampolineActivity;
import com.example.brahmastra.managers.NotificationChannelManager;
import com.example.brahmastra.managers.SilentUpdateManager;
import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Foreground service for maintaining kiosk app lifecycle
 * Uses notification channel squatting to prevent OEM power managers from killing the app
 */
public class KioskPersistenceService extends Service {
    
    private static final String TAG = "KioskPersistenceService";
    private static final long WATCHDOG_INTERVAL_MS = 3000L;
    private static final List<String> STOCK_LAUNCHER_PACKAGES = Arrays.asList(
            "com.google.android.apps.nexuslauncher",
            "com.android.launcher3",
            "com.android.launcher",
            "com.sec.android.app.launcher",
            "com.miui.home",
            "com.oppo.launcher",
            "com.oneplus.launcher",
            "com.huawei.android.launcher"
    );

    private NotificationChannelManager notificationManager;
    private SilentUpdateManager updateManager;

    // Service lifecycle
    private final AtomicBoolean isRunning = new AtomicBoolean(false);
    private final AtomicBoolean isScreenInteractive = new AtomicBoolean(true);
    private Handler mainHandler;
    private ExecutorService watchdogExecutor;
    private Runnable heartbeatRunnable;
    private Runnable watchdogRunnable;

    private final BroadcastReceiver screenStateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                isScreenInteractive.set(false);
                if (mainHandler != null && watchdogRunnable != null) {
                    mainHandler.removeCallbacks(watchdogRunnable);
                }
            } else if (Intent.ACTION_SCREEN_ON.equals(action) || Intent.ACTION_USER_PRESENT.equals(action)) {
                isScreenInteractive.set(true);
                if (isRunning.get() && mainHandler != null && watchdogRunnable != null) {
                    mainHandler.removeCallbacks(watchdogRunnable);
                    mainHandler.post(watchdogRunnable);
                }
            }
        }
    };
    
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
        
        // Initialize handlers & background watchdog executor
        mainHandler = new Handler(Looper.getMainLooper());
        watchdogExecutor = Executors.newSingleThreadExecutor();

        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null) {
            isScreenInteractive.set(pm.isInteractive());
        }

        IntentFilter screenFilter = new IntentFilter();
        screenFilter.addAction(Intent.ACTION_SCREEN_OFF);
        screenFilter.addAction(Intent.ACTION_SCREEN_ON);
        screenFilter.addAction(Intent.ACTION_USER_PRESENT);
        ContextCompat.registerReceiver(this, screenStateReceiver, screenFilter, ContextCompat.RECEIVER_EXPORTED);

        startTime = System.currentTimeMillis();
        lastHeartbeat = startTime;
    }
    
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.d(TAG, "KioskPersistenceService started");
        
        if (!isRunning.get()) {
            if (!startForegroundService()) {
                return START_NOT_STICKY;
            }
            startHeartbeatLoop();
            startWatchdogLoop();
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
            int piFlags = PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_IMMUTABLE;
            AlarmManager alarmManager = (AlarmManager) getSystemService(ALARM_SERVICE);

            boolean canScheduleFgs = Build.VERSION.SDK_INT < Build.VERSION_CODES.S;
            if (!canScheduleFgs) {
                DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
                PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                canScheduleFgs = (dpm != null && dpm.isDeviceOwnerApp(getPackageName()))
                        || (pm != null && pm.isIgnoringBatteryOptimizations(getPackageName()));
            }

            if (canScheduleFgs && alarmManager != null) {
                try {
                    Intent restartIntent = new Intent(getApplicationContext(), KioskPersistenceService.class);
                    restartIntent.setPackage(getPackageName());
                    PendingIntent pendingIntent = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                            ? PendingIntent.getForegroundService(getApplicationContext(), 1001, restartIntent, piFlags)
                            : PendingIntent.getService(getApplicationContext(), 1001, restartIntent, piFlags);
                    alarmManager.set(
                            AlarmManager.ELAPSED_REALTIME_WAKEUP,
                            SystemClock.elapsedRealtime() + 500,
                            pendingIntent
                    );
                } catch (Exception fgsEx) {
                    Log.w(TAG, "Could not schedule FGS restart on task removal: " + fgsEx.getMessage());
                }
            }

            // If kiosk mode is active for a non-admin, also relaunch the kiosk activity
            SharedPreferences prefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
            boolean isAdmin = prefs.getBoolean(AppConfig.KEY_IS_ADMIN, false);
            if (!isAdmin && BrahmastraDeviceAdminReceiver.isKioskModeActive(this) && alarmManager != null) {
                boolean isLoggedIn = com.example.brahmastra.utils.SessionManager.getInstance(this).isLoggedIn();
                Class<?> target = isLoggedIn ? ModernLauncherActivity.class : LoginActivity.class;
                Intent relaunchIntent = new Intent(getApplicationContext(), target);
                relaunchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                Intent launchIntent = TrampolineActivity.isTrampolineNeeded()
                        ? TrampolineActivity.createTrampolineIntent(getApplicationContext(), relaunchIntent)
                        : relaunchIntent;
                PendingIntent activityPi = PendingIntent.getActivity(
                        getApplicationContext(), 1002, launchIntent, piFlags);
                alarmManager.set(
                        AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        SystemClock.elapsedRealtime() + 650,
                        activityPi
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
        if (watchdogRunnable != null && mainHandler != null) {
            mainHandler.removeCallbacks(watchdogRunnable);
        }
        if (watchdogExecutor != null && !watchdogExecutor.isShutdown()) {
            watchdogExecutor.shutdownNow();
        }
        try {
            unregisterReceiver(screenStateReceiver);
        } catch (Exception ignored) {
        }
        
        if (notificationManager != null) {
            notificationManager.cancelAllNotifications();
        }
        
        super.onDestroy();
    }
    
    private boolean startForegroundService() {
        try {
            android.app.Notification notification = notificationManager.createKioskServiceNotification();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                        NotificationChannelManager.KIOSK_SERVICE_NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                );
            } else {
                startForeground(NotificationChannelManager.KIOSK_SERVICE_NOTIFICATION_ID, notification);
            }

            Log.i(TAG, "Foreground service started with persistent notification");
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Failed to start foreground service", e);
            stopSelf();
            return false;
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

    private void startWatchdogLoop() {
        watchdogRunnable = new Runnable() {
            @Override
            public void run() {
                if (!isRunning.get() || !isScreenInteractive.get()) {
                    return;
                }
                if (BrahmastraDeviceAdminReceiver.isKioskModeActive(KioskPersistenceService.this)
                        && watchdogExecutor != null && !watchdogExecutor.isShutdown()) {
                    try {
                        watchdogExecutor.execute(KioskPersistenceService.this::enforceKioskWatchdog);
                    } catch (RejectedExecutionException e) {
                        Log.d(TAG, "Watchdog task rejected during shutdown");
                    }
                }
                if (mainHandler != null) {
                    mainHandler.postDelayed(this, WATCHDOG_INTERVAL_MS);
                }
            }
        };
        if (isScreenInteractive.get()) {
            mainHandler.postDelayed(watchdogRunnable, WATCHDOG_INTERVAL_MS);
        }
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

    private void enforceKioskWatchdog() {
        try {
            if (!isRunning.get() || !isScreenInteractive.get()) {
                return;
            }
            SharedPreferences prefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
            boolean isAdmin = prefs.getBoolean(AppConfig.KEY_IS_ADMIN, false);
            if (isAdmin || !BrahmastraDeviceAdminReceiver.isKioskModeActive(this)) {
                return;
            }

            String foregroundPkg = getRecentForegroundPackage();
            if (foregroundPkg == null) {
                // Without UsageStats permission, only relaunch if our own app has no active task
                ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
                List<ActivityManager.AppTask> tasks = am != null ? am.getAppTasks() : null;
                if (tasks == null || tasks.isEmpty()) {
                    relaunchKioskHome(prefs);
                }
                return;
            }

            if (getPackageName().equals(foregroundPkg)) {
                // User is inside Brahmastra (LoginActivity, AdminDashboardActivity, WhitelistAppsActivity, or Launcher)
                return;
            }

            if (AppConfig.isSettingsPackage(foregroundPkg)) {
                boolean allowSettings = prefs.getBoolean(AppConfig.KEY_ALLOW_USER_SETTINGS, false);
                long unlockedUntil = prefs.getLong(AppConfig.KEY_SETTINGS_UNLOCKED_UNTIL, 0L);
                if (allowSettings || System.currentTimeMillis() < unlockedUntil) {
                    return;
                }
                Log.w(TAG, "Kiosk watchdog blocking unauthorized Settings access");
                relaunchKioskHome(prefs);
                return;
            }

            if (STOCK_LAUNCHER_PACKAGES.contains(foregroundPkg)) {
                Log.w(TAG, "Kiosk watchdog blocking escape to stock launcher: " + foregroundPkg);
                relaunchKioskHome(prefs);
                return;
            }

            boolean showAllApps = prefs.getBoolean(AppConfig.KEY_SHOW_ALL_APPS, false);
            if (showAllApps) {
                return;
            }

            Set<String> customWhitelist = prefs.getStringSet(AppConfig.KEY_WHITELISTED_APPS, null);
            boolean allowed = customWhitelist != null
                    ? customWhitelist.contains(foregroundPkg)
                    : AppConfig.isPackageAllowed(foregroundPkg);
            if (allowed) {
                return;
            }

            Log.w(TAG, "Kiosk watchdog restoring foreground from non-allowed package: " + foregroundPkg);
            relaunchKioskHome(prefs);
        } catch (Exception e) {
            Log.w(TAG, "Kiosk watchdog check failed safely", e);
        }
    }

    @Nullable
    private String getRecentForegroundPackage() {
        UsageStatsManager usm = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
        if (usm == null) {
            return null;
        }
        long end = System.currentTimeMillis();
        long begin = end - 10_000L;
        UsageEvents events = usm.queryEvents(begin, end);
        if (events == null) {
            return null;
        }
        UsageEvents.Event event = new UsageEvents.Event();
        String lastPkg = null;
        while (events.hasNextEvent()) {
            events.getNextEvent(event);
            if (event.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED) {
                lastPkg = event.getPackageName();
            }
        }
        return lastPkg;
    }

    private void relaunchKioskHome(SharedPreferences prefs) {
        boolean isLoggedIn = com.example.brahmastra.utils.SessionManager.getInstance(this).isLoggedIn();
        Class<?> target = isLoggedIn ? ModernLauncherActivity.class : LoginActivity.class;
        Intent intent = new Intent(getApplicationContext(), target);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_SINGLE_TOP
                | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        if (mainHandler != null) {
            mainHandler.post(() -> TrampolineActivity.launchActivitySafely(getApplicationContext(), intent));
        } else {
            TrampolineActivity.launchActivitySafely(getApplicationContext(), intent);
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
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent);
            } else {
                context.startService(serviceIntent);
            }
            Log.d(TAG, "Persistence service start requested");
        } catch (Exception e) {
            Log.w(TAG, "Could not start persistence service: " + e.getMessage());
        }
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