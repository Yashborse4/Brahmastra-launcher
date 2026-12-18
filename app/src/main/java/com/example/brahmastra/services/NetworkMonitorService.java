package com.example.brahmastra.services;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.app.admin.DevicePolicyManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.BroadcastReceiver;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.content.res.Resources;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.res.ResourcesCompat;

import com.example.brahmastra.MainActivity;
import com.example.brahmastra.R;
import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A foreground service that monitors and controls network connectivity (Wi-Fi/Bluetooth)
 * to enforce network policies of the Brahmastra launcher.
 */
public class NetworkMonitorService extends Service {
    
    // Custom actions for broadcasting requests to Activities
    public static final String ACTION_REQUEST_WIFI_DISABLE = "com.example.brahmastra.REQUEST_WIFI_DISABLE";
    public static final String ACTION_REQUEST_BLUETOOTH_DISABLE = "com.example.brahmastra.REQUEST_BLUETOOTH_DISABLE";
    
    private static final String TAG = "NetworkMonitorService";
    private static final String CHANNEL_ID = "NetworkMonitorChannel";
    private static final int NOTIFICATION_ID = 1001;
    private static final long CHECK_INTERVAL_MS = 5000; // 5 seconds for more frequent checks
    private static final String PREF_NAME = "NetworkMonitorPrefs";
    private static final String KEY_RESTART_COUNT = "restart_count";
    private static final int MAX_RESTART_COUNT = 5; // Maximum number of quick restarts
    
    private WifiManager wifiManager;
    private BluetoothAdapter bluetoothAdapter;
    private DevicePolicyManager devicePolicyManager;
    private ComponentName adminComponentName;
    private Handler handler;
    private PowerManager.WakeLock wakeLock;
    private ScheduledExecutorService executor;
    private AtomicBoolean isServiceRunning = new AtomicBoolean(false);
    private AtomicBoolean isDestroying = new AtomicBoolean(false);
    private AtomicInteger consecutiveFailures = new AtomicInteger(0);
    
    // BroadcastReceiver to listen for WiFi and Bluetooth state changes
    private final BroadcastReceiver stateChangeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            
            // Immediate reaction to state changes
            if (WifiManager.WIFI_STATE_CHANGED_ACTION.equals(action)) {
                int wifiState = intent.getIntExtra(WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN);
                if (wifiState == WifiManager.WIFI_STATE_ENABLING || 
                    wifiState == WifiManager.WIFI_STATE_ENABLED) {
                    Log.d(TAG, "IMMEDIATE ACTION: WiFi state change detected - WiFi being enabled, disabling it");
                    disableWifi();
                }
            } 
            else if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(action)) {
                int btState = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_OFF);
                if (btState == BluetoothAdapter.STATE_TURNING_ON || 
                    btState == BluetoothAdapter.STATE_ON) {
                    Log.d(TAG, "IMMEDIATE ACTION: Bluetooth state change detected - Bluetooth being enabled, disabling it");
                    disableBluetooth();
                }
            }
            else if (Intent.ACTION_SCREEN_ON.equals(action)) {
                // When screen turns on, immediately check network states
                Log.d(TAG, "Screen turned on - checking network states immediately");
                checkAndDisableNetworks();
            }
        }
    };
    
    // The monitoring runnable
    private final Runnable monitorRunnable = new Runnable() {
        @Override
        public void run() {
            // Skip if service is being destroyed
            if (isDestroying.get()) {
                Log.d(TAG, "Service is being destroyed, stopping monitoring");
                return;
            }
            
            try {
                checkAndDisableNetworks();
                // Reset consecutive failures counter on success
                consecutiveFailures.set(0);
            } catch (Exception e) {
                Log.e(TAG, "Error in monitoring networks", e);
                // Increment failure counter
                int failures = consecutiveFailures.incrementAndGet();
                if (failures > 5) {
                    // After 5 consecutive failures, try to restart the service
                    Log.w(TAG, "Too many consecutive failures (" + failures + "), attempting service restart");
                    tryRestartService();
                    consecutiveFailures.set(0);
                }
            } finally {
                // Schedule next check if service is still running
                if (isServiceRunning.get() && !isDestroying.get() && handler != null) {
                    handler.postDelayed(this, CHECK_INTERVAL_MS);
                }
            }
        }
    };
    
    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "NetworkMonitorService onCreate");
        
        try {
            // Wake lock acquisition removed - Foreground service status should suffice
            // acquireWakeLock(); 
            
            // Initialize managers
            initializeManagers();
            
            // Create notification channel for foreground service
            createNotificationChannel();
            
            // Initialize handler on main thread
            handler = new Handler(Looper.getMainLooper());
            
            // Create background executor for additional checks
            executor = Executors.newSingleThreadScheduledExecutor();
            
            // Register broadcast receivers for state changes
            registerNetworkStateReceivers();
            
            isServiceRunning.set(true);
            isDestroying.set(false);
            
            // Reset restart count on successful creation
            resetRestartCount();
        } catch (Exception e) {
            Log.e(TAG, "Error in onCreate", e);
        }
    }
    
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.d(TAG, "NetworkMonitorService onStartCommand");
        
        try {
            // Create notification channel and start foreground IMMEDIATELY
            createNotificationChannel();
            startForeground();
            
            // Check for required permissions after starting foreground
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                Log.w(TAG, "Missing notification permission for Android 13+, but service is running");
                // Don't stop the service, just log the warning
            }

            if (checkSelfPermission(Manifest.permission.FOREGROUND_SERVICE) != PackageManager.PERMISSION_GRANTED) {
                Log.w(TAG, "Missing foreground service permission, but service is running");
                // Don't stop the service, just log the warning
            }
            
            // Start network monitoring
            startMonitoring();
            
            // Return sticky to ensure service restarts if killed
            return START_STICKY;
        } catch (SecurityException e) {
            Log.e(TAG, "SecurityException in onStartCommand - foreground service type permission likely missing or misconfigured in Manifest", e);
            // Show a notification to inform about the error
            try {
                NotificationManager notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                if (notificationManager != null) {
                    // Try to find a suitable icon with multiple fallbacks
                    int notificationIcon;
                    try {
                        notificationIcon = R.drawable.ic_notification;
                        ResourcesCompat.getDrawable(getResources(), notificationIcon, getTheme());
                    } catch (Exception iconEx) {
                        try {
                            notificationIcon = R.drawable.ic_app_logo;
                            ResourcesCompat.getDrawable(getResources(), notificationIcon, getTheme());
                        } catch (Exception iconEx2) {
                            try {
                                notificationIcon = R.drawable.ic_launcher_foreground;
                                ResourcesCompat.getDrawable(getResources(), notificationIcon, getTheme());
                            } catch (Exception iconEx3) {
                                notificationIcon = android.R.drawable.ic_dialog_alert;
                            }
                        }
                    }
                    
                    Notification errorNotification = new NotificationCompat.Builder(this, CHANNEL_ID)
                        .setContentTitle("Brahmastra Service Error")
                        .setContentText("Permission issues with service - please check app settings")
                        .setSmallIcon(notificationIcon)
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .build();
                    notificationManager.notify(1002, errorNotification);
                }
            } catch (Exception notifError) {
                Log.e(TAG, "Error showing error notification", notifError);
            }
            // Stop the service gracefully if we can't start foreground due to security reasons
            stopSelf(); 
            return START_NOT_STICKY; // Service couldn't start properly
        } catch (Exception e) {
            Log.e(TAG, "Error in onStartCommand", e);
            // Still try to return sticky so system might restart us,
            // but log the error. If this causes loops, investigate further.
            return START_STICKY; 
        }
    }
    
    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null; // Not a bound service
    }
    
    @Override
    public void onDestroy() {
        Log.d(TAG, "NetworkMonitorService onDestroy");
        
        try {
            // Signal that the service is being destroyed
            isDestroying.set(true);
            isServiceRunning.set(false);
            
            // Stop monitoring
            stopMonitoring();
            
            // Unregister receivers
            try {
                unregisterReceiver(stateChangeReceiver);
            } catch (Exception e) {
                Log.e(TAG, "Error unregistering receiver", e);
            }
            
            // Shutdown executor
            if (executor != null && !executor.isShutdown()) {
                executor.shutdownNow();
            }
            
            // Wake lock release removed
            // releaseWakeLock();
            
            // Remove automatic restart attempt from onDestroy
            // Rely on START_STICKY for system restarts if needed
            /*
            if (!isServiceRunning.get() && getRestartCount() < MAX_RESTART_COUNT) {
                tryRestartService();
            }
            */
            
        } catch (Exception e) {
            Log.e(TAG, "Error in onDestroy", e);
        } finally {
            super.onDestroy();
        }
    }
    
    /**
     * Acquire a partial wake lock to keep service running
     */
    private void acquireWakeLock() {
        try {
            PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
            if (powerManager != null) {
                // Wake lock logic is kept in case needed for specific short operations later
                wakeLock = powerManager.newWakeLock(
                        PowerManager.PARTIAL_WAKE_LOCK,
                        "Brahmastra:NetworkMonitorWakeLock");
                // Do not acquire persistently here
                // wakeLock.acquire(10*60*1000L); 
                Log.d(TAG, "Wake lock object created");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error acquiring wake lock", e);
        }
    }
    
    /**
     * Release wake lock
     */
    private void releaseWakeLock() {
        try {
            // Only release if wake lock is held
            if (wakeLock != null && wakeLock.isHeld()) { 
                wakeLock.release();
                Log.d(TAG, "Wake lock released");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error releasing wake lock", e);
        }
    }
    
    /**
     * Initialize WifiManager and BluetoothAdapter
     */
    private void initializeManagers() {
        try {
            // Get WifiManager
            wifiManager = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            
            // Get BluetoothAdapter using BluetoothManager (preferred way since API 18)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2) {
                BluetoothManager bluetoothManager = (BluetoothManager) getApplicationContext()
                        .getSystemService(Context.BLUETOOTH_SERVICE);
                if (bluetoothManager != null) {
                    bluetoothAdapter = bluetoothManager.getAdapter();
                }
            } else {
                // Fallback for older versions
                bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
            }
            
            // Get DevicePolicyManager for additional control methods
            devicePolicyManager = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
            adminComponentName = new ComponentName(this, BrahmastraDeviceAdminReceiver.class);
            
            if (wifiManager == null) {
                Log.e(TAG, "WifiManager is null");
            }
            
            if (bluetoothAdapter == null) {
                Log.e(TAG, "BluetoothAdapter is null");
            }
            
            if (devicePolicyManager == null) {
                Log.e(TAG, "DevicePolicyManager is null");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error initializing managers", e);
        }
    }
    
    /**
     * Register broadcast receivers for state changes
     */
    private void registerNetworkStateReceivers() {
        try {
            IntentFilter filter = new IntentFilter();
            filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
            filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
            filter.addAction(Intent.ACTION_SCREEN_ON); // Add screen on event
            
            // Add more intent actions for Android 13+
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                filter.addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
                filter.addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);
            }
            
            registerReceiver(stateChangeReceiver, filter);
            Log.d(TAG, "Network state receivers registered");
        } catch (Exception e) {
            Log.e(TAG, "Error registering network state receivers", e);
        }
    }
    
    /**
     * Create notification channel for Android O and above
     */
    private void createNotificationChannel() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID,
                        "Network Monitor Service",
                        NotificationManager.IMPORTANCE_LOW); // Low importance to minimize visibility
                
                channel.setDescription("Monitors and controls network connectivity");
                channel.setShowBadge(false);
                
                NotificationManager notificationManager = getSystemService(NotificationManager.class);
                if (notificationManager != null) {
                    notificationManager.createNotificationChannel(channel);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error creating notification channel", e);
        }
    }
    
    /**
     * Start as a foreground service with proper notification
     */
    private void startForeground() {
        try {
            // Build the notification
            Notification notification = buildNotification();
            
            // Start as foreground service with appropriate foregroundServiceType
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Log.d(TAG, "Starting as foreground service with Android 10+ APIs");
                startForeground(NOTIFICATION_ID, notification, 
                              ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE | 
                              ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                Log.d(TAG, "Starting as foreground service with pre-Android 10 APIs");
                startForeground(NOTIFICATION_ID, notification);
            }
        } catch (SecurityException e) {
            Log.e(TAG, "SecurityException in startForeground - possible missing permission", e);
            throw e; // Rethrow to be caught in onStartCommand
        } catch (Exception e) {
            Log.e(TAG, "Error in startForeground", e);
            throw e; // Rethrow to be caught in onStartCommand
        }
    }
    
    /**
     * Build the notification used for the foreground service
     * @return The notification object
     */
    private Notification buildNotification() {
        // Ensure notification channel exists
        createNotificationChannel();
        
        try {
            // Create intent for notification click
            Intent notificationIntent = new Intent(this, MainActivity.class);
            notificationIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            PendingIntent pendingIntent = PendingIntent.getActivity(
                    this, 0, notificationIntent, PendingIntent.FLAG_IMMUTABLE);
            
            // Get appropriate icon with multiple fallbacks
            int notificationIcon;
            try {
                // First try our custom notification icon
                notificationIcon = R.drawable.ic_notification;
                // Verify resource exists by attempting to resolve it
                ResourcesCompat.getDrawable(getResources(), notificationIcon, getTheme());
            } catch (Exception e) {
                Log.w(TAG, "Custom notification icon not available, trying app logo", e);
                try {
                    // Try app logo next
                    notificationIcon = R.drawable.ic_app_logo;
                    ResourcesCompat.getDrawable(getResources(), notificationIcon, getTheme());
                } catch (Exception e2) {
                    Log.w(TAG, "App logo not available, trying launcher foreground", e2);
                    try {
                        // Try launcher foreground next
                        notificationIcon = R.drawable.ic_launcher_foreground;
                        ResourcesCompat.getDrawable(getResources(), notificationIcon, getTheme());
                    } catch (Exception e3) {
                        Log.w(TAG, "All custom icons failed, using Android system icon", e3);
                        // Fall back to Android system icon
                        notificationIcon = android.R.drawable.ic_lock_idle_alarm;
                    }
                }
            }
            
            // Build and return the notification
            return new NotificationCompat.Builder(this, CHANNEL_ID)
                    .setContentTitle(getString(R.string.network_monitor_service))
                    .setContentText(getString(R.string.network_monitor_notification))
                    .setSmallIcon(notificationIcon)
                    .setContentIntent(pendingIntent)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setCategory(NotificationCompat.CATEGORY_SERVICE)
                    .setOngoing(true)
                    .build();
        } catch (Exception e) {
            Log.e(TAG, "Error building notification, using a basic fallback", e);
            
            // If there's an error, use a very basic notification as fallback
            return new NotificationCompat.Builder(this, CHANNEL_ID)
                    .setContentTitle("Brahmastra Service")
                    .setContentText("Network monitoring active")
                    .setSmallIcon(android.R.drawable.ic_menu_manage)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setCategory(NotificationCompat.CATEGORY_SERVICE)
                    .setOngoing(true)
                    .build();
        }
    }
    
    /**
     * Start monitoring networks
     */
    private void startMonitoring() {
        try {
            Log.d(TAG, "Starting network monitoring (Handler loop)");
            
            // Immediately check once
            checkAndDisableNetworks();
            
            // Schedule periodic checks via Handler
            if (handler != null && isServiceRunning.get()) {
                // Ensure no previous callbacks are lingering
                handler.removeCallbacks(monitorRunnable);
                handler.postDelayed(monitorRunnable, CHECK_INTERVAL_MS);
            }
            
            // Remove the redundant Executor check
            /*
            if (executor != null && !executor.isShutdown()) {
                executor.scheduleAtFixedRate(() -> {
                    if (!isDestroying.get()) {
                        checkAndDisableNetworks();
                    }
                }, 500, 1500, TimeUnit.MILLISECONDS); // 0.5 second initial delay, then every 1.5 seconds
            }
            */
        } catch (Exception e) {
            Log.e(TAG, "Error starting monitoring", e);
        }
    }
    
    /**
     * Stop monitoring networks
     */
    private void stopMonitoring() {
        try {
            Log.d(TAG, "Stopping network monitoring");
            
            // Remove callbacks
            if (handler != null) {
                handler.removeCallbacks(monitorRunnable);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error stopping monitoring", e);
        }
    }
    
    /**
     * Check and disable Wi-Fi and Bluetooth if enabled
     */
    private void checkAndDisableNetworks() {
        try {
            // Check and disable Wi-Fi
            if (wifiManager != null && wifiManager.isWifiEnabled()) {
                disableWifi();
            }
            
            // Check and disable Bluetooth
            if (bluetoothAdapter != null && bluetoothAdapter.isEnabled()) {
                disableBluetooth();
            }
            
            // Additional checks for Android 13+
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // Check WiFi state via Settings for some devices where wifiManager.isWifiEnabled() might not work
                try {
                    int wifiState = Settings.Global.getInt(getContentResolver(), Settings.Global.WIFI_ON);
                    if (wifiState != 0) {
                        Log.d(TAG, "WiFi detected as ON through Settings.Global, attempting to disable");
                        disableWifi();
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error checking WiFi state through Settings", e);
                }
                
                // Check Bluetooth state via Settings
                try {
                    int bluetoothState = Settings.Global.getInt(getContentResolver(), Settings.Global.BLUETOOTH_ON);
                    if (bluetoothState != 0) {
                        Log.d(TAG, "Bluetooth detected as ON through Settings.Global, attempting to disable");
                        disableBluetooth();
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error checking Bluetooth state through Settings", e);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking/disabling networks", e);
        }
    }
    
    /**
     * Disable WiFi using all available methods
     */
    private void disableWifi() {
        try {
            SharedPreferences appPrefs = getSharedPreferences(com.example.brahmastra.AppConfig.PREF_NAME, MODE_PRIVATE);
            if (appPrefs.getBoolean(com.example.brahmastra.AppConfig.KEY_ALLOW_USER_WIFI, false)) {
                return;
            }

            if (devicePolicyManager != null && devicePolicyManager.isDeviceOwnerApp(getPackageName())
                    && wifiManager != null) {
                boolean disabled = wifiManager.setWifiEnabled(false);
                if (disabled) {
                    Log.i(TAG, "Wi-Fi disabled via Device Owner");
                    return;
                }
            }

            Log.d(TAG, "Wi-Fi is enabled, requesting user to disable via Settings Panel.");
            Intent intent = new Intent(ACTION_REQUEST_WIFI_DISABLE);
            sendBroadcast(intent);

            // Remove previous attempts (direct, DPM, Settings.Global)
            /*
            // Try direct method first (deprecated in Android 10+)
            try {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    boolean success = wifiManager.setWifiEnabled(false);
                    Log.d(TAG, "Wi-Fi direct disable result: " + success);
                } else {
                    Log.d(TAG, "Direct WiFi control not available on Android 10+");
                }
            } catch (SecurityException se) {
                Log.e(TAG, "Security exception disabling Wi-Fi directly", se);
            }
            
            // Try using device policy manager for enterprise control
            if (devicePolicyManager != null && devicePolicyManager.isAdminActive(adminComponentName)) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) { // Android 11+
                        Log.d(TAG, "Attempting to use DevicePolicyManager for WiFi control");
                        // For Android 11+, try using device policy
                        devicePolicyManager.setGlobalSetting(adminComponentName, 
                                Settings.Global.WIFI_ON, "0");
                                
                        // Additional settings that might help on some devices
                        devicePolicyManager.setGlobalSetting(adminComponentName,
                                "wifi_networks_available_notification_on", "0");
                    }
                } catch (SecurityException se) {
                    Log.e(TAG, "Security exception using device policy for Wi-Fi", se);
                }
            }
            
            // For Android 13+ (API 33+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Log.d(TAG, "Using Android 13+ specific approaches for WiFi control (Removed - Now Broadcasting)");
                
                // Try an alternative approach with Settings (Removed)
                // ... Settings.Global attempts removed ...
                
                // Remove service restart logic here
                // ... service restart removed ... 
            }
            */
        } catch (Exception e) {
            Log.e(TAG, "Error in disableWifi (now broadcasting)", e);
        }
    }
    
    /**
     * Disable Bluetooth using all available methods
     */
    private void disableBluetooth() {
        try {
            SharedPreferences appPrefs = getSharedPreferences(com.example.brahmastra.AppConfig.PREF_NAME, MODE_PRIVATE);
            if (appPrefs.getBoolean(com.example.brahmastra.AppConfig.KEY_ALLOW_USER_BLUETOOTH, false)) {
                return;
            }

            if (bluetoothAdapter != null) {
                boolean canControl = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                        || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
                if (canControl && bluetoothAdapter.disable()) {
                    Log.i(TAG, "Bluetooth disabled directly");
                    return;
                }
            }

            Log.d(TAG, "Bluetooth is enabled, requesting user to disable via Settings Panel.");
            Intent intent = new Intent(ACTION_REQUEST_BLUETOOTH_DISABLE);
            sendBroadcast(intent);

             // Remove previous attempts (direct, DPM, Settings.Global)
            /*
            // Try direct method first
            try {
                boolean success = bluetoothAdapter.disable();
                Log.d(TAG, "Bluetooth direct disable result: " + success);
            } catch (SecurityException se) {
                Log.e(TAG, "Security exception disabling Bluetooth directly", se);
            }
            
            // Try using device policy manager for enterprise control
            if (devicePolicyManager != null && devicePolicyManager.isAdminActive(adminComponentName)) {
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) { // Android 11+
                        Log.d(TAG, "Attempting to use DevicePolicyManager for Bluetooth control");
                        // On some enterprise devices, this might work
                        devicePolicyManager.setGlobalSetting(adminComponentName, 
                                Settings.Global.BLUETOOTH_ON, "0");
                                
                        // Try additional settings that might help on some devices
                        devicePolicyManager.setGlobalSetting(adminComponentName,
                                "bluetooth_disabled_profiles", "255"); // Disable all profiles
                    }
                } catch (SecurityException se) {
                    Log.e(TAG, "Security exception using device policy for Bluetooth", se);
                }
            }
            
            // For Android 13+ (API 33+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Log.d(TAG, "Using Android 13+ specific approaches for Bluetooth control (Removed - Now Broadcasting)");
                
                // Try alternative approach with Settings (Removed)
                // ... Settings.Global attempts removed ...
                
                // Remove service restart logic here
                // ... service restart removed ...
            }
            */
        } catch (Exception e) {
            Log.e(TAG, "Error in disableBluetooth (now broadcasting)", e);
        }
    }
    
    /**
     * Try to restart the service (with throttling to avoid excessive restarts)
     */
    private void tryRestartService() {
        try {
            int restartCount = incrementRestartCount();
            
            if (restartCount <= MAX_RESTART_COUNT) {
                Log.d(TAG, "Attempting to restart service (attempt " + restartCount + ")");
                
                Intent intent = new Intent(this, NetworkMonitorService.class);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent);
                } else {
                    startService(intent);
                }
            } else {
                Log.w(TAG, "Too many restart attempts (" + restartCount + "), giving up for now");
                // Reset count after a period of time
                handler.postDelayed(this::resetRestartCount, 60000); // 1 minute
            }
        } catch (Exception e) {
            Log.e(TAG, "Error trying to restart service", e);
        }
    }
    
    /**
     * Get the current restart count
     */
    private int getRestartCount() {
        SharedPreferences prefs = getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return prefs.getInt(KEY_RESTART_COUNT, 0);
    }
    
    /**
     * Increment and return the restart count
     */
    private int incrementRestartCount() {
        SharedPreferences prefs = getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        int count = prefs.getInt(KEY_RESTART_COUNT, 0) + 1;
        prefs.edit().putInt(KEY_RESTART_COUNT, count).apply();
        return count;
    }
    
    /**
     * Reset the restart count
     */
    private void resetRestartCount() {
        getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_RESTART_COUNT, 0)
            .apply();
    }
} 