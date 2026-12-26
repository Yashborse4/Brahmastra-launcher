package com.example.brahmastra.initializers;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.UserManager;
import android.util.Log;

import com.example.brahmastra.LoginActivity;
import com.example.brahmastra.ModernLauncherActivity;
import com.example.brahmastra.activities.TrampolineActivity;
import com.example.brahmastra.managers.PermissionManager;
import com.example.brahmastra.managers.SystemControlManager;
import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;
import com.example.brahmastra.services.KioskPersistenceService;
import com.example.brahmastra.services.NetworkMonitorService;
import com.example.brahmastra.services.OverlayService;
import com.example.brahmastra.utils.SessionManager;

/**
 * Centralized boot initializer that handles all startup tasks,
 * service initialization, and permission verification
 */
public class BootInitializer {
    
    private static final String TAG = "BootInitializer";
    private static final String PREF_NAME = "BrahmastraPrefs";
    private static final String KEY_FIRST_BOOT = "first_boot_completed";
    private static final String KEY_LAST_BOOT_TIME = "last_boot_time";
    
    // Startup delays
    private static final long PERMISSION_CHECK_DELAY = 2000; // 2 seconds
    private static final long SERVICE_START_DELAY = 3000;    // 3 seconds
    private static final long LAUNCHER_START_DELAY = 5000;   // 5 seconds
    
    private final Context context;
    private final SharedPreferences preferences;
    private final PermissionManager permissionManager;
    
    // Initialization tracking
    private boolean permissionsChecked = false;
    private boolean servicesStarted = false;
    private boolean launcherStarted = false;
    private boolean initializationComplete = false;
    
    public BootInitializer(Context context) {
        this.context = context.getApplicationContext();
        this.preferences = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        this.permissionManager = new PermissionManager(context);
    }
    
    /**
     * Initialize all boot-time components
     */
    public void initializeOnBoot() {
        UserManager userManager = (UserManager) context.getSystemService(Context.USER_SERVICE);
        if (userManager != null && !userManager.isUserUnlocked()) {
            Log.w(TAG, "Skipping boot initialization while CE storage is locked");
            return;
        }
        Log.i(TAG, "Starting boot initialization process...");
        
        // Record boot time
        recordBootTime();
        
        // Step 1: Check if this is first boot
        boolean isFirstBoot = isFirstBoot();
        if (isFirstBoot) {
            Log.i(TAG, "First boot detected - performing initial setup");
            performFirstBootSetup();
        }
        
        // Enforce Wi-Fi/BT policies immediately on unlocked boot (no 3s delay)
        SystemControlManager.enforceCurrentPolicies(context);

        // Step 2: Check permissions (with delay)
        checkPermissionsDelayed();
        
        // Step 3: Start services (with delay)
        startServicesDelayed();
        
        // Step 4: Start launcher activity (with delay)
        startLauncherDelayed();
        
        Log.d(TAG, "Boot initialization sequence started");
    }
    
    /**
     * Initialize when app is launched normally (not from boot)
     */
    public void initializeOnLaunch() {
        Log.i(TAG, "Starting normal launch initialization...");

        // Immediate permission check for normal launch
        checkPermissions();

        // Delay starting foreground/kiosk services until setup onboarding is complete
        boolean setupComplete = context.getSharedPreferences("SetupPrefs", Context.MODE_PRIVATE)
                .getBoolean("isSetupComplete", false);
        if (setupComplete) {
            startEssentialServices();
        } else {
            Log.d(TAG, "Deferring essential services until permission onboarding completes");
        }

        Log.d(TAG, "Launch initialization completed");
    }
    
    /**
     * Check if this is the first boot after installation
     */
    private boolean isFirstBoot() {
        return !preferences.getBoolean(KEY_FIRST_BOOT, false);
    }
    
    /**
     * Mark first boot as completed
     */
    private void markFirstBootCompleted() {
        preferences.edit().putBoolean(KEY_FIRST_BOOT, true).apply();
        Log.d(TAG, "First boot marked as completed");
    }
    
    /**
     * Record boot time for tracking
     */
    private void recordBootTime() {
        long bootTime = System.currentTimeMillis();
        preferences.edit().putLong(KEY_LAST_BOOT_TIME, bootTime).apply();
        Log.d(TAG, "Boot time recorded: " + bootTime);
    }
    
    /**
     * Perform first boot setup tasks
     */
    private void performFirstBootSetup() {
        try {
            Log.d(TAG, "Performing first boot setup...");
            
            // Reset any previous login state
            clearLoginState();
            
            // Initialize default preferences
            initializeDefaultPreferences();
            
            // Mark first boot as completed
            markFirstBootCompleted();
            
            Log.d(TAG, "First boot setup completed");
        } catch (Exception e) {
            Log.e(TAG, "Error during first boot setup", e);
        }
    }
    
    /**
     * Clear login state on boot
     */
    private void clearLoginState() {
        try {
            SessionManager.getInstance(context).clearSession();
            Log.d(TAG, "Login state cleared via SessionManager");
        } catch (Exception e) {
            Log.e(TAG, "Error clearing login state", e);
        }
    }
    
    /**
     * Initialize default preferences
     */
    private void initializeDefaultPreferences() {
        try {
            SharedPreferences.Editor editor = preferences.edit();
            
            // Set default values if not already set
            if (!preferences.contains("gesture_tutorial_shown")) {
                editor.putBoolean("gesture_tutorial_shown", false);
            }
            
            if (!preferences.contains("kiosk_mode_enabled")) {
                editor.putBoolean("kiosk_mode_enabled", true);
            }

            if (!preferences.contains("auto_start_services")) {
                editor.putBoolean("auto_start_services", true);
            }
            
            editor.apply();
            Log.d(TAG, "Default preferences initialized");
        } catch (Exception e) {
            Log.e(TAG, "Error initializing default preferences", e);
        }
    }
    
    /**
     * Check permissions with delay for boot scenario
     */
    private void checkPermissionsDelayed() {
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            checkPermissions();
        }, PERMISSION_CHECK_DELAY);
    }
    
    /**
     * Check permissions immediately
     */
    private void checkPermissions() {
        try {
            Log.d(TAG, "Checking permissions...");
            
            PermissionManager.PermissionCheckResult result = permissionManager.checkAllPermissions();
            
            if (result.hasAllRuntimePermissions()) {
                Log.d(TAG, "All runtime permissions granted");
            } else {
                Log.w(TAG, "Missing runtime permissions: " + result.getTotalMissingPermissions());
            }
            
            if (result.hasAllSpecialPermissions()) {
                Log.d(TAG, "All special permissions granted");
            } else {
                Log.w(TAG, "Missing special permissions - Admin: " + result.isDeviceAdminActive + 
                     ", Overlay: " + result.hasOverlayPermission + 
                     ", WriteSettings: " + result.hasWriteSettingsPermission);
            }
            
            permissionsChecked = true;
            checkInitializationComplete();
            
        } catch (Exception e) {
            Log.e(TAG, "Error checking permissions", e);
            permissionsChecked = true; // Don't block initialization
            checkInitializationComplete();
        }
    }
    
    /**
     * Start services with delay for boot scenario
     */
    private void startServicesDelayed() {
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            startEssentialServices();
        }, SERVICE_START_DELAY);
    }
    
    /**
     * Start essential services
     */
    private void startEssentialServices() {
        try {
            Log.d(TAG, "Starting essential services...");
            
            // Always start NetworkMonitorService & enforce current Wi-Fi/BT policies
            startNetworkMonitorService();
            SystemControlManager.enforceCurrentPolicies(context);
            
            // Start OverlayService & KioskPersistenceService for kiosk mode if enabled
            if (preferences.getBoolean("kiosk_mode_enabled", true)
                    && BrahmastraDeviceAdminReceiver.isKioskModeActive(context)) {
                startOverlayService();
                startKioskPersistenceService();
            }
            
            servicesStarted = true;
            checkInitializationComplete();
            
        } catch (Exception e) {
            Log.e(TAG, "Error starting essential services", e);
            servicesStarted = true; // Don't block initialization
            checkInitializationComplete();
        }
    }
    
    /**
     * Start NetworkMonitorService
     */
    private void startNetworkMonitorService() {
        Intent serviceIntent = new Intent(context, NetworkMonitorService.class);
        serviceIntent.putExtra("start_reason", "boot_initialization");
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent);
            } else {
                context.startService(serviceIntent);
            }
            Log.d(TAG, "NetworkMonitorService started");
        } catch (Exception e) {
            Log.e(TAG, "Failed to start NetworkMonitorService on first attempt; scheduling single retry", e);
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(serviceIntent);
                    } else {
                        context.startService(serviceIntent);
                    }
                    Log.d(TAG, "NetworkMonitorService started on retry");
                } catch (Exception retryEx) {
                    Log.e(TAG, "Retry failed to start NetworkMonitorService", retryEx);
                }
            }, 2000L);
        }
    }
    
    /**
     * Start OverlayService for kiosk mode
     */
    private void startOverlayService() {
        try {
            OverlayService.startOverlayService(context);
            Log.d(TAG, "OverlayService started");
        } catch (Exception e) {
            Log.e(TAG, "Failed to start OverlayService", e);
        }
    }

    private void startKioskPersistenceService() {
        try {
            KioskPersistenceService.startService(context);
            Log.d(TAG, "KioskPersistenceService started");
        } catch (Exception e) {
            Log.e(TAG, "Failed to start KioskPersistenceService", e);
        }
    }
    
    /**
     * Start launcher activity with delay for boot scenario
     */
    private void startLauncherDelayed() {
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            startLauncherActivity();
        }, LAUNCHER_START_DELAY);
    }
    
    /**
     * Start appropriate launcher activity
     */
    private void startLauncherActivity() {
        try {
            Log.d(TAG, "Starting launcher activity...");
            
            boolean isLoggedIn = SessionManager.getInstance(context).isLoggedIn();
            
            Intent launcherIntent;
            if (isLoggedIn) {
                // User is logged in, go to main launcher
                launcherIntent = new Intent(context, ModernLauncherActivity.class);
                launcherIntent.putExtra("from_boot_initialization", true);
            } else {
                // User not logged in, go to login screen
                launcherIntent = new Intent(context, LoginActivity.class);
                launcherIntent.putExtra("from_boot_initialization", true);
            }
            
            launcherIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK |
                                   Intent.FLAG_ACTIVITY_CLEAR_TASK);

            TrampolineActivity.launchFromBootReceiver(context, launcherIntent);
            
            launcherStarted = true;
            checkInitializationComplete();
            
            Log.d(TAG, "Launcher activity started: " + (isLoggedIn ? "ModernLauncher" : "Login"));
            
        } catch (Exception e) {
            Log.e(TAG, "Error starting launcher activity", e);
            launcherStarted = true; // Don't block initialization
            checkInitializationComplete();
        }
    }
    
    /**
     * Check if initialization is complete and broadcast result
     */
    private void checkInitializationComplete() {
        if (permissionsChecked && servicesStarted && launcherStarted && !initializationComplete) {
            initializationComplete = true;
            
            Log.i(TAG, "Boot initialization completed successfully");
            
            // Broadcast initialization complete (package-scoped)
            Intent broadcastIntent = new Intent("com.example.brahmastra.BOOT_INITIALIZATION_COMPLETE");
            broadcastIntent.setPackage(context.getPackageName());
            broadcastIntent.putExtra("timestamp", System.currentTimeMillis());
            broadcastIntent.putExtra("permissions_checked", permissionsChecked);
            broadcastIntent.putExtra("services_started", servicesStarted);
            broadcastIntent.putExtra("launcher_started", launcherStarted);

            context.sendBroadcast(broadcastIntent);
        }
    }
    
    /**
     * Get initialization status
     */
    public InitializationStatus getStatus() {
        InitializationStatus status = new InitializationStatus();
        status.permissionsChecked = this.permissionsChecked;
        status.servicesStarted = this.servicesStarted;
        status.launcherStarted = this.launcherStarted;
        status.initializationComplete = this.initializationComplete;
        status.lastBootTime = preferences.getLong(KEY_LAST_BOOT_TIME, 0);
        status.isFirstBoot = !preferences.getBoolean(KEY_FIRST_BOOT, false);
        return status;
    }
    
    /**
     * Force complete initialization (for debugging or manual trigger)
     */
    public void forceCompleteInitialization() {
        Log.w(TAG, "Force completing initialization...");
        
        if (!permissionsChecked) {
            checkPermissions();
        }
        
        if (!servicesStarted) {
            startEssentialServices();
        }
        
        if (!launcherStarted) {
            startLauncherActivity();
        }
    }
    
    /**
     * Initialization status data class
     */
    public static class InitializationStatus {
        public boolean permissionsChecked;
        public boolean servicesStarted;
        public boolean launcherStarted;
        public boolean initializationComplete;
        public long lastBootTime;
        public boolean isFirstBoot;
        
        @Override
        public String toString() {
            return "InitializationStatus{" +
                    "permissionsChecked=" + permissionsChecked +
                    ", servicesStarted=" + servicesStarted +
                    ", launcherStarted=" + launcherStarted +
                    ", initializationComplete=" + initializationComplete +
                    ", lastBootTime=" + lastBootTime +
                    ", isFirstBoot=" + isFirstBoot +
                    '}';
        }
    }
}