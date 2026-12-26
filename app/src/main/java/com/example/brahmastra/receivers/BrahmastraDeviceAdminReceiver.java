package com.example.brahmastra.receivers;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

/**
 * Device Admin Receiver for Brahmastra app
 * Handles device administration events and policies
 */
public class BrahmastraDeviceAdminReceiver extends DeviceAdminReceiver {
    
    private static final String TAG = "BrahmastraDeviceAdmin";
    
    // SharedPreferences constants for policy caching
    private static final String PREFS_NAME = "brahmastra_device_admin";
    private static final String PREF_OWNER_POLICIES_APPLIED = "owner_policies_applied";
    private static final String PREF_SAFE_MODE_DISABLED = "safe_mode_disabled";
    private static final String PREF_STATUS_BAR_DISABLED = "status_bar_disabled";
    private static final String PREF_KIOSK_LOCKDOWN_APPLIED = "kiosk_lockdown_applied";
    private static final String PREF_SETTINGS_APP_HIDDEN = "settings_app_hidden";
    private static final String PREF_NETWORK_ENFORCEMENT_ENABLED = "network_enforcement_enabled";
    private static final String PREF_KIOSK_EXITED_BY_ADMIN = "kiosk_exited_by_admin";
    private static final String PREF_LAST_POLICY_VERSION = "last_policy_version";
    private static final int CURRENT_POLICY_VERSION = 5; // Increment when policies change
    
    // System app package names
    private static final String SETTINGS_PACKAGE = "com.android.settings";
    private static final String SYSTEM_UI_PACKAGE = "com.android.systemui";
    private static final String DIALER_PACKAGE = "com.android.dialer";
    
    /**
     * Called when device admin is enabled
     */
    @Override
    public void onEnabled(Context context, Intent intent) {
        super.onEnabled(context, intent);
        Log.d(TAG, "Device admin enabled for Brahmastra");
        
        // 🔒 Apply device owner policies if we are the device owner (with caching)
        setKioskActiveState(context, true);
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);

        if (dpm != null && dpm.isDeviceOwnerApp(context.getPackageName())) {
            SharedPreferences prefs = getDeviceAdminPrefs(context);
            boolean policiesApplied = prefs.getBoolean(PREF_OWNER_POLICIES_APPLIED, false);
            int lastPolicyVersion = prefs.getInt(PREF_LAST_POLICY_VERSION, 0);

            // Apply policies if never applied before or policy version changed
            if (!policiesApplied || lastPolicyVersion < CURRENT_POLICY_VERSION) {
                Log.i(TAG, "Device owner detected - applying/updating owner-only policies (v" + CURRENT_POLICY_VERSION + ")");

                applyDeviceOwnerPolicies(context, dpm, admin);
                applyComprehensiveKioskLockdown(context);

                prefs.edit()
                    .putBoolean(PREF_OWNER_POLICIES_APPLIED, true)
                    .putInt(PREF_LAST_POLICY_VERSION, CURRENT_POLICY_VERSION)
                    .apply();

                Log.i(TAG, "Device owner policies applied and cached successfully");
            } else {
                syncLockTaskPackages(context);
                com.example.brahmastra.managers.SystemControlManager.enforceCurrentPolicies(context);
                Log.d(TAG, "Device owner policies already applied (v" + lastPolicyVersion + "), synced lock task & radios");
                Toast.makeText(context, "Brahmastra Kiosk Mode Ready", Toast.LENGTH_SHORT).show();
            }
        } else {
            Log.i(TAG, "Regular admin mode - device owner policies not available");
            Toast.makeText(context, "Brahmastra Device Admin Enabled", Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Called when device admin is disabled
     */
    @Override
    public void onDisabled(Context context, Intent intent) {
        super.onDisabled(context, intent);
        Log.d(TAG, "Device admin disabled for Brahmastra");
        
        // Clean up device owner policies if we were the device owner
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);
        
        if (dpm != null) {
            try {
                // Re-enable status bar if it was disabled
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    try {
                        dpm.setStatusBarDisabled(admin, false);
                        Log.d(TAG, "Status bar re-enabled");
                    } catch (Exception e) {
                        Log.w(TAG, "Could not re-enable status bar: " + e.getMessage());
                    }
                }
                
                // Re-enable keyguard if it was disabled
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    try {
                        dpm.setKeyguardDisabled(admin, false);
                        Log.d(TAG, "Keyguard re-enabled");
                    } catch (Exception e) {
                        Log.w(TAG, "Could not re-enable keyguard: " + e.getMessage());
                    }
                }
                
                Log.i(TAG, "Device admin policies cleaned up");
                
            } catch (Exception e) {
                Log.e(TAG, "Error cleaning up device admin policies: " + e.getMessage(), e);
            }
        }
        
        Toast.makeText(context, "Brahmastra Device Admin Disabled", Toast.LENGTH_SHORT).show();
    }

    /**
     * Called when password changed
     */
    @Override
    public void onPasswordChanged(Context context, Intent intent) {
        super.onPasswordChanged(context, intent);
        Log.d(TAG, "Password changed");
    }

    /**
     * Called when password failed
     */
    @Override
    public void onPasswordFailed(Context context, Intent intent) {
        super.onPasswordFailed(context, intent);
        Log.d(TAG, "Password failed");
    }

    /**
     * Called when password succeeded
     */
    @Override
    public void onPasswordSucceeded(Context context, Intent intent) {
        super.onPasswordSucceeded(context, intent);
        Log.d(TAG, "Password succeeded");
    }

    /**
     * Called when device admin disable is requested
     */
    @Override
    public CharSequence onDisableRequested(Context context, Intent intent) {
        Log.d(TAG, "Device admin disable requested");
        return "Disabling device admin will remove kiosk mode protection. Are you sure?";
    }

    /**
     * Utility method to check if device admin is active
     */
    public static boolean isAdminActive(Context context) {
        DevicePolicyManager devicePolicyManager = 
            (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        ComponentName adminComponent = new ComponentName(context, BrahmastraDeviceAdminReceiver.class);
        return devicePolicyManager != null && devicePolicyManager.isAdminActive(adminComponent);
    }

    /**
     * Utility method to get DevicePolicyManager
     */
    public static DevicePolicyManager getDevicePolicyManager(Context context) {
        return (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
    }

    /**
     * Utility method to get admin component name
     */
    public static ComponentName getAdminComponent(Context context) {
        return new ComponentName(context, BrahmastraDeviceAdminReceiver.class);
    }

    /**
     * Toggle Wi-Fi configuration/state restrictions when running as Device Owner.
     */
    public static void setWifiRestricted(Context context, boolean restricted) {
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);
        if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
            Log.w(TAG, "Cannot enforce OS-level Wi-Fi restrictions (restricted=" + restricted + "): not Device Owner");
            return;
        }
        applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_CONFIG_WIFI, restricted);
        applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_CONFIG_TETHERING, restricted);
        applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_NETWORK_RESET, restricted);
        applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_AIRPLANE_MODE, restricted);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_CHANGE_WIFI_STATE, restricted);
            applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_WIFI_DIRECT, restricted);
            applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_WIFI_TETHERING, restricted);
            applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_ADD_WIFI_CONFIG, restricted);
        }
    }

    /**
     * Toggle Bluetooth configuration/state restrictions when running as Device Owner.
     */
    public static void setBluetoothRestricted(Context context, boolean restricted) {
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);
        if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
            Log.w(TAG, "Cannot enforce OS-level Bluetooth restrictions (restricted=" + restricted + "): not Device Owner");
            return;
        }
        applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_CONFIG_BLUETOOTH, restricted);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_BLUETOOTH, restricted);
            applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_BLUETOOTH_SHARING, restricted);
        }
    }

    /**
     * Synchronizes both Wi-Fi and Bluetooth UserManager restrictions from AppConfig.PREF_NAME.
     */
    public static void syncRadioRestrictions(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(
                com.example.brahmastra.AppConfig.PREF_NAME, Context.MODE_PRIVATE);
        boolean allowWifi = prefs.getBoolean(com.example.brahmastra.AppConfig.KEY_ALLOW_USER_WIFI, false);
        boolean allowBt = prefs.getBoolean(com.example.brahmastra.AppConfig.KEY_ALLOW_USER_BLUETOOTH, false);
        setWifiRestricted(appCtx, !allowWifi);
        setBluetoothRestricted(appCtx, !allowBt);
    }

    private static void applyRestriction(DevicePolicyManager dpm, ComponentName admin,
                                         String restriction, boolean restricted) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            try {
                if (restricted) {
                    dpm.addUserRestriction(admin, restriction);
                } else {
                    dpm.clearUserRestriction(admin, restriction);
                }
            } catch (Exception e) {
                Log.w(TAG, "Failed to apply restriction " + restriction + " (" + restricted + "): " + e.getMessage());
            }
        }
    }

    /**
     * Utility method to lock the device
     */
    public static void lockDevice(Context context) {
        if (isAdminActive(context)) {
            DevicePolicyManager dpm = getDevicePolicyManager(context);
            if (dpm != null) {
                dpm.lockNow();
                Log.d(TAG, "Device locked");
            }
        } else {
            Log.w(TAG, "Cannot lock device - admin not active");
        }
    }

    /**
     * Utility method to wipe device data
     */
    public static void wipeDeviceData(Context context, boolean wipeExternalStorage) {
        if (isAdminActive(context)) {
            DevicePolicyManager dpm = getDevicePolicyManager(context);
            if (dpm != null) {
                int flags = 0;
                if (wipeExternalStorage) {
                    flags |= DevicePolicyManager.WIPE_EXTERNAL_STORAGE;
                }
                dpm.wipeData(flags);
                Log.d(TAG, "Device data wipe initiated");
            }
        } else {
            Log.w(TAG, "Cannot wipe device - admin not active");
        }
    }

    /**
     * Utility method to set camera disabled
     */
    public static void setCameraDisabled(Context context, boolean disabled) {
        if (isAdminActive(context)) {
            DevicePolicyManager dpm = getDevicePolicyManager(context);
            ComponentName adminComponent = getAdminComponent(context);
            if (dpm != null) {
                dpm.setCameraDisabled(adminComponent, disabled);
                Log.d(TAG, "Camera " + (disabled ? "disabled" : "enabled"));
            }
        } else {
            Log.w(TAG, "Cannot set camera state - admin not active");
        }
    }

    /**
     * Utility method to check if camera is disabled
     */
    public static boolean isCameraDisabled(Context context) {
        if (isAdminActive(context)) {
            DevicePolicyManager dpm = getDevicePolicyManager(context);
            ComponentName adminComponent = getAdminComponent(context);
            if (dpm != null) {
                return dpm.getCameraDisabled(adminComponent);
            }
        }
        return false;
    }
    
    /**
     * Apply full kiosk mode policies (device owner only)
     */
    public static boolean applyKioskPolicies(Context context) {
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);
        
        if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
            Log.w(TAG, "Cannot apply kiosk policies - not device owner");
            return false;
        }
        
        try {
            // Disable status bar
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                dpm.setStatusBarDisabled(admin, true);
            }
            
            // Disable keyguard
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                dpm.setKeyguardDisabled(admin, true);
            }
            
            // Disable safe mode
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                try {
                    dpm.getClass().getMethod("setSafeModeDisabled", ComponentName.class, boolean.class)
                        .invoke(dpm, admin, true);
                    Log.d(TAG, "Safe mode disabled via reflection");
                } catch (Exception e) {
                    Log.w(TAG, "Could not disable safe mode: " + e.getMessage());
                }
            }
            
            Log.i(TAG, "Kiosk policies applied successfully");
            return true;
            
        } catch (Exception e) {
            Log.e(TAG, "Error applying kiosk policies", e);
            return false;
        }
    }
    
    /**
     * Remove kiosk mode policies (restore normal operation on authenticated Admin exit)
     */
    public static boolean removeKioskPolicies(Context context) {
        setKioskActiveState(context, false);
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);

        if (dpm == null || !isAdminActive(context)) {
            Log.w(TAG, "Device admin not active - cleared software kiosk state");
            return true;
        }

        try {
            // Re-enable status bar
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                try {
                    dpm.setStatusBarDisabled(admin, false);
                } catch (Exception e) {
                    Log.w(TAG, "Could not re-enable status bar: " + e.getMessage());
                }
            }

            // Re-enable keyguard
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                try {
                    dpm.setKeyguardDisabled(admin, false);
                } catch (Exception e) {
                    Log.w(TAG, "Could not re-enable keyguard: " + e.getMessage());
                }
            }

            // Re-enable safe mode
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                try {
                    dpm.getClass().getMethod("setSafeModeDisabled", ComponentName.class, boolean.class)
                        .invoke(dpm, admin, false);
                    Log.d(TAG, "Safe mode re-enabled");
                } catch (Exception e) {
                    Log.w(TAG, "Could not re-enable safe mode: " + e.getMessage());
                }
            }

            if (dpm.isDeviceOwnerApp(context.getPackageName())) {
                try {
                    dpm.setLockTaskPackages(admin, new String[0]);
                } catch (Exception e) {
                    Log.w(TAG, "Could not clear LockTask packages: " + e.getMessage());
                }
                try {
                    dpm.clearPackagePersistentPreferredActivities(admin, context.getPackageName());
                } catch (Exception e) {
                    Log.w(TAG, "Could not clear persistent HOME activity: " + e.getMessage());
                }
                try {
                    dpm.setUninstallBlocked(admin, context.getPackageName(), false);
                } catch (Exception e) {
                    Log.w(TAG, "Could not unblock uninstall: " + e.getMessage());
                }
                showSettingsApp(context);
                com.example.brahmastra.managers.KioskAppEnforcer.unsuspendAllLaunchableApps(context);
                applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_UNINSTALL_APPS, false);
                applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_APPS_CONTROL, false);
                applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_SAFE_BOOT, false);
                applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_FACTORY_RESET, false);
                applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_ADD_USER, false);
                applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_DEBUGGING_FEATURES, false);
                applyRestriction(dpm, admin, android.os.UserManager.DISALLOW_USB_FILE_TRANSFER, false);
                setWifiRestricted(context, false);
                setBluetoothRestricted(context, false);
                restoreStatusBarKnox(context);
            }

            getDeviceAdminPrefs(context).edit()
                    .putBoolean(PREF_KIOSK_LOCKDOWN_APPLIED, false)
                    .putBoolean(PREF_STATUS_BAR_DISABLED, false)
                    .apply();

            Log.i(TAG, "Kiosk policies removed successfully");
            return true;

        } catch (Exception e) {
            Log.e(TAG, "Error removing kiosk policies", e);
            return false;
        }
    }

    /**
     * Synchronizes OS LockTask allowed packages and features with admin whitelist settings.
     */
    public static void syncLockTaskPackages(Context context) {
        if (context == null) {
            return;
        }
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);
        if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
            return;
        }
        try {
            java.util.LinkedHashSet<String> lockTaskList = new java.util.LinkedHashSet<>();
            lockTaskList.add(context.getPackageName());

            SharedPreferences appPrefs = context.getSharedPreferences(
                    com.example.brahmastra.AppConfig.PREF_NAME, Context.MODE_PRIVATE);
            boolean showAllApps = appPrefs.getBoolean(com.example.brahmastra.AppConfig.KEY_SHOW_ALL_APPS, false);
            boolean allowUserSettings = appPrefs.getBoolean(com.example.brahmastra.AppConfig.KEY_ALLOW_USER_SETTINGS, false);
            if (showAllApps) {
                Intent mainIntent = new Intent(Intent.ACTION_MAIN);
                mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
                java.util.List<android.content.pm.ResolveInfo> resolved =
                        context.getPackageManager().queryIntentActivities(mainIntent, 0);
                if (resolved != null) {
                    for (android.content.pm.ResolveInfo ri : resolved) {
                        if (ri.activityInfo != null && ri.activityInfo.packageName != null) {
                            lockTaskList.add(ri.activityInfo.packageName);
                        }
                    }
                }
            } else {
                lockTaskList.addAll(com.example.brahmastra.AppConfig.getEffectiveAllowedPackages(context));
            }
            if (!allowUserSettings) {
                lockTaskList.removeIf(com.example.brahmastra.AppConfig::isSettingsPackage);
            }

            dpm.setLockTaskPackages(admin, lockTaskList.toArray(new String[0]));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_NONE);
            }
            Log.i(TAG, "Synchronized LockTask packages (" + lockTaskList.size() + " packages)");
        } catch (Exception e) {
            Log.w(TAG, "Failed to sync LockTask packages: " + e.getMessage());
        }
    }
    
    /**
     * Apply device owner policies (separated for caching)
     */
    private static void applyDeviceOwnerPolicies(Context context, DevicePolicyManager dpm, ComponentName admin) {
        try {
            // 🔒 PERMANENT STATUS BAR DISABLE - Cannot be re-enabled from any UI
            // This removes the entire notification area permanently until device owner is removed
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                dpm.setStatusBarDisabled(admin, true);
                Log.i(TAG, "🔒 STATUS BAR PERMANENTLY DISABLED - No pull-down, no quick settings, no notifications");
                
                // Cache the status bar disabled state
                SharedPreferences prefs = getDeviceAdminPrefs(context);
                prefs.edit().putBoolean(PREF_STATUS_BAR_DISABLED, true).apply();
                
                // Try Samsung Knox for additional robustness
                disableStatusBarKnox(context);
            }
            
            // Disable keyguard (lock screen) for kiosk mode
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                dpm.setKeyguardDisabled(admin, true);
                Log.d(TAG, "Keyguard disabled");
            }
            
            // Disable safe mode to prevent bypassing kiosk (with enhanced support)
            disableSafeModeEnhanced(context, dpm, admin);

            // Hardened anti-uninstall & permanent default launcher lock (Device Owner)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                try {
                    dpm.setUninstallBlocked(admin, context.getPackageName(), true);
                    dpm.addUserRestriction(admin, android.os.UserManager.DISALLOW_UNINSTALL_APPS);
                    dpm.addUserRestriction(admin, android.os.UserManager.DISALLOW_APPS_CONTROL);
                    dpm.addUserRestriction(admin, android.os.UserManager.DISALLOW_SAFE_BOOT);
                    dpm.addUserRestriction(admin, android.os.UserManager.DISALLOW_FACTORY_RESET);
                    dpm.addUserRestriction(admin, android.os.UserManager.DISALLOW_ADD_USER);
                    dpm.addUserRestriction(admin, android.os.UserManager.DISALLOW_DEBUGGING_FEATURES);
                    dpm.addUserRestriction(admin, android.os.UserManager.DISALLOW_USB_FILE_TRANSFER);
                    setWifiRestricted(context, !com.example.brahmastra.managers.SystemControlManager.isWifiAllowed(context));
                    setBluetoothRestricted(context, !com.example.brahmastra.managers.SystemControlManager.isBluetoothAllowed(context));

                    // Whitelist launcher & allowed apps for OS-level Lock Task mode
                    syncLockTaskPackages(context);

                    // Enable Factory Reset Protection (Android 11+ / API 30+)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        try {
                            android.app.admin.FactoryResetProtectionPolicy frp =
                                    new android.app.admin.FactoryResetProtectionPolicy.Builder()
                                            .setFactoryResetProtectionEnabled(true)
                                            .build();
                            dpm.setFactoryResetProtectionPolicy(admin, frp);
                            Log.i(TAG, "Factory Reset Protection (FRP) enabled");
                        } catch (Exception frpEx) {
                            Log.w(TAG, "Could not set FRP policy: " + frpEx.getMessage());
                        }
                    }

                    android.content.IntentFilter homeFilter = new android.content.IntentFilter(Intent.ACTION_MAIN);
                    homeFilter.addCategory(Intent.CATEGORY_HOME);
                    homeFilter.addCategory(Intent.CATEGORY_DEFAULT);
                    ComponentName launcherComponent = new ComponentName(
                            context, com.example.brahmastra.ModernLauncherActivity.class);
                    dpm.addPersistentPreferredActivity(admin, homeFilter, launcherComponent);
                    Log.i(TAG, "Anti-uninstall & permanent default launcher lock applied");
                } catch (Exception e) {
                    Log.w(TAG, "Could not apply anti-uninstall/default launcher lock: " + e.getMessage());
                }
            }
            
            // Allow camera (set to false to enable, true to disable)
            dpm.setCameraDisabled(admin, false);
            Log.d(TAG, "Camera enabled");
            
            // Keep screen on while plugged in (USB/AC power)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                try {
                    String stayOnValue = String.valueOf(
                            BatteryManager.BATTERY_PLUGGED_AC | 
                            BatteryManager.BATTERY_PLUGGED_USB
                    );
                    dpm.setGlobalSetting(admin, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, stayOnValue);
                    Log.d(TAG, "Screen stay-on configured for AC/USB power");
                } catch (Exception e) {
                    Log.w(TAG, "Could not set stay-on setting: " + e.getMessage());
                }
            }
            
            Toast.makeText(context, "Brahmastra Kiosk Mode Activated", Toast.LENGTH_LONG).show();
            Log.i(TAG, "All device owner policies applied successfully");
            
        } catch (SecurityException e) {
            Log.e(TAG, "SecurityException applying device owner policies: " + e.getMessage(), e);
            Toast.makeText(context, "Some kiosk features may be limited", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Log.e(TAG, "Error applying device owner policies: " + e.getMessage(), e);
            Toast.makeText(context, "Device admin enabled with basic features", Toast.LENGTH_SHORT).show();
        }
    }
    
    /**
     * Enhanced safe mode disabling with OEM support
     */
    private static void disableSafeModeEnhanced(Context context, DevicePolicyManager dpm, ComponentName admin) {
        SharedPreferences prefs = getDeviceAdminPrefs(context);

        if (dpm != null && dpm.isDeviceOwnerApp(context.getPackageName())) {
            try {
                dpm.addUserRestriction(admin, android.os.UserManager.DISALLOW_SAFE_BOOT);
                prefs.edit().putBoolean(PREF_SAFE_MODE_DISABLED, true).apply();
                Log.d(TAG, "Safe mode disabled via UserManager.DISALLOW_SAFE_BOOT");
            } catch (Exception e) {
                Log.w(TAG, "DISALLOW_SAFE_BOOT failed: " + e.getMessage());
            }
        }
        
        // Try OEM-specific methods (Samsung, LG, etc.)
        try {
            disableSafeModeOEM(context);
        } catch (Exception e) {
            Log.d(TAG, "OEM safe mode disable not available: " + e.getMessage());
        }
    }
    
    /**
     * OEM-specific safe mode disable methods
     */
    private static void disableSafeModeOEM(Context context) {
        // Samsung Knox safe mode disable
        try {
            Class<?> knoxClass = Class.forName("com.samsung.android.knox.EnterpriseDeviceManager");
            java.lang.reflect.Method getInstance = knoxClass.getMethod("getInstance", Context.class);
            Object edm = getInstance.invoke(null, context);
            
            java.lang.reflect.Method setSafeModeMethod = knoxClass.getMethod("setSafeModeEnabled", boolean.class);
            setSafeModeMethod.invoke(edm, false);
            Log.d(TAG, "Safe mode disabled (Samsung Knox)");
            return;
        } catch (Exception e) {
            // Samsung Knox not available
        }
        
        // LG Gate safe mode disable
        try {
            Class<?> lgClass = Class.forName("com.lge.gate.LGEDeviceManager");
            java.lang.reflect.Method getInstance = lgClass.getMethod("getInstance", Context.class);
            Object lgm = getInstance.invoke(null, context);
            
            java.lang.reflect.Method setSafeModeMethod = lgClass.getMethod("setSafeModeDisabled", boolean.class);
            setSafeModeMethod.invoke(lgm, true);
            Log.d(TAG, "Safe mode disabled (LG Gate)");
            return;
        } catch (Exception e) {
            // LG Gate not available
        }
        
        Log.d(TAG, "No OEM-specific safe mode disable methods available");
    }
    
    /**
     * Samsung Knox status bar disable
     */
    private static void disableStatusBarKnox(Context context) {
        try {
            // Knox 3.x status bar disable
            Class<?> knoxClass = Class.forName("com.samsung.android.knox.KnoxEnterpriseDeviceAdmin");
            java.lang.reflect.Method getInstance = knoxClass.getMethod("getInstance", Context.class);
            Object keda = getInstance.invoke(null, context);
            
            if (keda != null) {
                java.lang.reflect.Method setStatusBarHidden = knoxClass.getMethod("setStatusBarHidden", boolean.class);
                setStatusBarHidden.invoke(keda, true);
                Log.i(TAG, "Samsung Knox status bar disabled");
                return;
            }
        } catch (Exception e) {
            // Knox not available or method failed
        }
        
        // Try older Knox Enterprise Device Manager
        try {
            Class<?> knoxClass = Class.forName("com.samsung.android.knox.EnterpriseDeviceManager");
            java.lang.reflect.Method getInstance = knoxClass.getMethod("getInstance", Context.class);
            Object edm = getInstance.invoke(null, context);
            
            if (edm != null) {
                java.lang.reflect.Method setStatusBarHidden = knoxClass.getMethod("setStatusBarHidden", boolean.class);
                setStatusBarHidden.invoke(edm, true);
                Log.i(TAG, "Samsung Knox Enterprise status bar disabled");
                return;
            }
        } catch (Exception e) {
            Log.d(TAG, "Samsung Knox status bar disable not available: " + e.getMessage());
        }
    }
    
    /**
     * Get SharedPreferences for device admin settings
     */
    private static SharedPreferences getDeviceAdminPrefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
    
    /**
     * Clear cached policies (for testing or policy reset)
     */
    public static void clearPolicyCache(Context context) {
        SharedPreferences prefs = getDeviceAdminPrefs(context);
        prefs.edit().clear().apply();
        Log.i(TAG, "Device admin policy cache cleared");
    }
    
    /**
     * Check if policies are cached as applied
     */
    public static boolean arePoliciesCached(Context context) {
        SharedPreferences prefs = getDeviceAdminPrefs(context);
        return prefs.getBoolean(PREF_OWNER_POLICIES_APPLIED, false);
    }
    
    /**
     * Get cached policy version
     */
    public static int getCachedPolicyVersion(Context context) {
        SharedPreferences prefs = getDeviceAdminPrefs(context);
        return prefs.getInt(PREF_LAST_POLICY_VERSION, 0);
    }
    
    /**
     * COMPREHENSIVE KIOSK LOCKDOWN - Permanently disables all escape routes
     * This is the "nuclear option" - only removable by removing device owner or factory reset
     */
    public static boolean applyComprehensiveKioskLockdown(Context context) {
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);
        
        if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
            Log.w(TAG, "Cannot apply comprehensive lockdown - not device owner");
            return false;
        }
        
        SharedPreferences prefs = getDeviceAdminPrefs(context);
        boolean lockdownApplied = prefs.getBoolean(PREF_KIOSK_LOCKDOWN_APPLIED, false);
        int lastVersion = prefs.getInt(PREF_LAST_POLICY_VERSION, 0);

        // Always apply Device Owner policies (LockTask, persistent HOME, anti-uninstall, restrictions)
        applyDeviceOwnerPolicies(context, dpm, admin);
        com.example.brahmastra.managers.SystemControlManager.enforceCurrentPolicies(context);

        if (lockdownApplied && lastVersion >= CURRENT_POLICY_VERSION) {
            Log.i(TAG, "Comprehensive kiosk lockdown already applied");
            return true;
        }
        
        try {
            Log.i(TAG, "🔒🔒🔒 APPLYING COMPREHENSIVE KIOSK LOCKDOWN 🔒🔒🔒");
            
            // 1. PERMANENT STATUS BAR DISABLE (Android 9-14)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                dpm.setStatusBarDisabled(admin, true);
                Log.i(TAG, "✅ Status bar PERMANENTLY disabled - No notification shade, no quick settings");
            }
            
            // 2. DISABLE KEYGUARD (Lock screen)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                dpm.setKeyguardDisabled(admin, true);
                Log.i(TAG, "✅ Keyguard disabled - No lock screen");
            }
            
            // 3. DISABLE SAFE MODE (Prevent bypass)
            disableSafeModeEnhanced(context, dpm, admin);
            Log.i(TAG, "✅ Safe mode disabled - No bypass possible");
            
            // 4. SAMSUNG KNOX ADDITIONAL LOCKDOWN
            disableStatusBarKnox(context);
            Log.i(TAG, "✅ Samsung Knox status bar disabled (if available)");
            
            // 5. ENFORCE WI-FI AND BLUETOOTH POLICIES (from AppConfig.KEY_ALLOW_USER_WIFI / BLUETOOTH, default false)
            try {
                com.example.brahmastra.managers.SystemControlManager.enforceCurrentPolicies(context);
                Log.i(TAG, "✅ Wi-Fi and Bluetooth policies enforced");
            } catch (Exception e) {
                Log.w(TAG, "Could not enforce radio policies: " + e.getMessage());
            }
            
            // 6. SET SCREEN STAY-ON
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                try {
                    String stayOnValue = String.valueOf(
                            BatteryManager.BATTERY_PLUGGED_AC | 
                            BatteryManager.BATTERY_PLUGGED_USB
                    );
                    dpm.setGlobalSetting(admin, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, stayOnValue);
                    Log.i(TAG, "✅ Screen stay-on configured for AC/USB power");
                } catch (Exception e) {
                    Log.w(TAG, "Could not set stay-on setting: " + e.getMessage());
                }
            }
            
            // 7. ENABLE CAMERA (Ensure camera works for app)
            dpm.setCameraDisabled(admin, false);
            Log.i(TAG, "✅ Camera enabled for app use");
            
            // 8. NUCLEAR OPTION - HIDE SETTINGS APP COMPLETELY
            boolean settingsHidden = hideSettingsApp(context);
            Log.i(TAG, settingsHidden ? "✅ Settings app COMPLETELY HIDDEN" : "⚠️ Settings app hide failed");
            
            // 9. MARK RUNTIME NETWORK POLICY ACTIVE
            Log.i(TAG, "✅ Runtime radio policy enforcement active");

            // Cache that comprehensive lockdown is applied
            prefs.edit()
                .putBoolean(PREF_KIOSK_LOCKDOWN_APPLIED, true)
                .putBoolean(PREF_STATUS_BAR_DISABLED, true)
                .putBoolean(PREF_SAFE_MODE_DISABLED, true)
                .putBoolean(PREF_SETTINGS_APP_HIDDEN, settingsHidden)
                .putLong("lockdown_timestamp", System.currentTimeMillis())
                .apply();
                
            Log.i(TAG, "🔒🔒🔒 COMPREHENSIVE KIOSK LOCKDOWN COMPLETE 🔒🔒🔒");
            Log.i(TAG, "Device is now in MAXIMUM SECURITY KIOSK MODE");
            Log.i(TAG, "Only way to restore: Remove device owner or factory reset");
            
            Toast.makeText(context, "🔒 MAXIMUM SECURITY KIOSK MODE ACTIVATED", Toast.LENGTH_LONG).show();
            
            return true;
            
        } catch (Exception e) {
            Log.e(TAG, "Error applying comprehensive kiosk lockdown", e);
            return false;
        }
    }
    
    /**
     * STATUS BAR RESTORATION (for development/testing only)
     * This only works if device owner is still active
     */
    public static boolean restoreStatusBar(Context context) {
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);
        
        if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
            Log.w(TAG, "Cannot restore status bar - not device owner");
            return false;
        }
        
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                dpm.setStatusBarDisabled(admin, false);
                Log.i(TAG, "Status bar restored (development mode)");
                
                // Update cache
                SharedPreferences prefs = getDeviceAdminPrefs(context);
                prefs.edit().putBoolean(PREF_STATUS_BAR_DISABLED, false).apply();
                
                // Try to restore Knox status bar
                restoreStatusBarKnox(context);
                
                return true;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error restoring status bar", e);
        }
        
        return false;
    }
    
    /**
     * Samsung Knox status bar restoration
     */
    private static void restoreStatusBarKnox(Context context) {
        try {
            Class<?> knoxClass = Class.forName("com.samsung.android.knox.KnoxEnterpriseDeviceAdmin");
            java.lang.reflect.Method getInstance = knoxClass.getMethod("getInstance", Context.class);
            Object keda = getInstance.invoke(null, context);
            
            if (keda != null) {
                java.lang.reflect.Method setStatusBarHidden = knoxClass.getMethod("setStatusBarHidden", boolean.class);
                setStatusBarHidden.invoke(keda, false);
                Log.i(TAG, "Samsung Knox status bar restored");
            }
        } catch (Exception e) {
            Log.d(TAG, "Samsung Knox status bar restore not available");
        }
    }
    
    /**
     * Check if comprehensive kiosk lockdown is applied
     */
    public static boolean isComprehensiveKioskLockdownActive(Context context) {
        SharedPreferences prefs = getDeviceAdminPrefs(context);
        return prefs.getBoolean(PREF_KIOSK_LOCKDOWN_APPLIED, false);
    }
    
    /**
     * Get kiosk lockdown status information
     */
    public static String getKioskLockdownStatus(Context context) {
        SharedPreferences prefs = getDeviceAdminPrefs(context);
        StringBuilder status = new StringBuilder("Kiosk Lockdown Status:\n");
        
        status.append("• Comprehensive Lockdown: ")
              .append(prefs.getBoolean(PREF_KIOSK_LOCKDOWN_APPLIED, false) ? "✅" : "❌")
              .append("\n");
              
        status.append("• Status Bar Disabled: ")
              .append(prefs.getBoolean(PREF_STATUS_BAR_DISABLED, false) ? "✅" : "❌")
              .append("\n");
              
        status.append("• Safe Mode Disabled: ")
              .append(prefs.getBoolean(PREF_SAFE_MODE_DISABLED, false) ? "✅" : "❌")
              .append("\n");
              
        status.append("• Settings App Hidden: ")
              .append(prefs.getBoolean(PREF_SETTINGS_APP_HIDDEN, false) ? "✅" : "❌")
              .append("\n");
              
        status.append("• Network Enforcement: ")
              .append(prefs.getBoolean(PREF_NETWORK_ENFORCEMENT_ENABLED, false) ? "✅" : "❌")
              .append("\n");
              
        status.append("• Device Owner: ")
              .append(isDeviceOwner(context) ? "✅" : "❌")
              .append("\n");
              
        long timestamp = prefs.getLong("lockdown_timestamp", 0);
        if (timestamp > 0) {
            status.append("• Lockdown Applied: ")
                  .append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()).format(new java.util.Date(timestamp)));
        }
        
        return status.toString();
    }
    
    /**
     * Check if device owner
     */
    private static boolean isDeviceOwner(Context context) {
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        return dpm != null && dpm.isDeviceOwnerApp(context.getPackageName());
    }
    
    /**
     * NUCLEAR OPTION - Hide Settings app completely
     * This removes ALL access to Settings app - no launcher icon, no deep links
     * Only way to restore: programmatic unhide or remove device owner
     */
    public static boolean hideSettingsApp(Context context) {
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);
        
        if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
            Log.w(TAG, "Cannot hide Settings app - not device owner");
            return false;
        }
        
        try {
            // NUCLEAR OPTION: Hide Settings app completely
            dpm.setApplicationHidden(admin, SETTINGS_PACKAGE, true);
            Log.i(TAG, "💣 SETTINGS APP COMPLETELY HIDDEN - No launcher access, no deep links");
            
            // Cache the hidden state
            SharedPreferences prefs = getDeviceAdminPrefs(context);
            prefs.edit().putBoolean(PREF_SETTINGS_APP_HIDDEN, true).apply();
            
            return true;
            
        } catch (Exception e) {
            Log.e(TAG, "Error hiding Settings app", e);
            return false;
        }
    }
    
    /**
     * RESTORE Settings app (for admin authentication)
     */
    public static boolean showSettingsApp(Context context) {
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);
        
        if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
            Log.w(TAG, "Cannot show Settings app - not device owner");
            return false;
        }
        
        try {
            dpm.setApplicationHidden(admin, SETTINGS_PACKAGE, false);
            Log.i(TAG, "Settings app restored (admin access)");
            
            // Update cache
            SharedPreferences prefs = getDeviceAdminPrefs(context);
            prefs.edit().putBoolean(PREF_SETTINGS_APP_HIDDEN, false).apply();
            
            return true;
            
        } catch (Exception e) {
            Log.e(TAG, "Error showing Settings app", e);
            return false;
        }
    }
    
    /**
     * Hide any system app by package name
     */
    public static boolean hideSystemApp(Context context, String packageName) {
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);
        
        if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
            Log.w(TAG, "Cannot hide system app - not device owner");
            return false;
        }
        
        try {
            dpm.setApplicationHidden(admin, packageName, true);
            Log.i(TAG, "System app hidden: " + packageName);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error hiding system app: " + packageName, e);
            return false;
        }
    }
    
    /**
     * Show any system app by package name
     */
    public static boolean showSystemApp(Context context, String packageName) {
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);
        
        if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
            Log.w(TAG, "Cannot show system app - not device owner");
            return false;
        }
        
        try {
            dpm.setApplicationHidden(admin, packageName, false);
            Log.i(TAG, "System app shown: " + packageName);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error showing system app: " + packageName, e);
            return false;
        }
    }
    
    /**
     * Check if Settings app is hidden
     */
    public static boolean isSettingsAppHidden(Context context) {
        SharedPreferences prefs = getDeviceAdminPrefs(context);
        return prefs.getBoolean(PREF_SETTINGS_APP_HIDDEN, false);
    }
    
    /**
     * Check if any app is hidden
     */
    public static boolean isAppHidden(Context context, String packageName) {
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);
        
        if (dpm != null && dpm.isDeviceOwnerApp(context.getPackageName())) {
            try {
                return dpm.isApplicationHidden(admin, packageName);
            } catch (Exception e) {
                Log.w(TAG, "Could not check if app is hidden: " + packageName, e);
            }
        }
        
        return false;
    }
    
    /**
     * Get list of commonly hidden system apps
     */
    public static String[] getCommonSystemApps() {
        return new String[] {
            SETTINGS_PACKAGE,       // Settings
            "com.android.chrome",   // Chrome browser
            "com.google.android.apps.maps",  // Google Maps
            "com.google.android.youtube",    // YouTube
            "com.android.vending",           // Play Store
            "com.google.android.gm",         // Gmail
            "com.google.android.googlequicksearchbox", // Google Search
            "com.android.calculator2",       // Calculator
            "com.android.calendar",          // Calendar
            "com.android.contacts",          // Contacts
        };
    }
    
    /**
     * Hide multiple system apps at once
     */
    public static int hideMultipleSystemApps(Context context, String[] packageNames) {
        int hiddenCount = 0;
        
        for (String packageName : packageNames) {
            if (hideSystemApp(context, packageName)) {
                hiddenCount++;
            }
        }
        
        Log.i(TAG, "Hidden " + hiddenCount + "/" + packageNames.length + " system apps");
        return hiddenCount;
    }
    
    /**
     * Explicitly enable or disable software kiosk enforcement state.
     */
    public static void setKioskActiveState(Context context, boolean active) {
        if (context == null) {
            return;
        }
        getDeviceAdminPrefs(context).edit()
                .putBoolean(PREF_KIOSK_EXITED_BY_ADMIN, !active)
                .apply();
        context.getSharedPreferences(com.example.brahmastra.AppConfig.PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean("kiosk_mode_enabled", active)
                .apply();
    }

    /**
     * Check if device is in kiosk mode (supports both Device Owner and software kiosk mode).
     */
    public static boolean isKioskModeActive(Context context) {
        if (context == null) {
            return false;
        }
        SharedPreferences adminPrefs = getDeviceAdminPrefs(context);
        if (adminPrefs.getBoolean(PREF_KIOSK_EXITED_BY_ADMIN, false)) {
            return false;
        }
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        if (dpm != null && dpm.isDeviceOwnerApp(context.getPackageName())) {
            return true;
        }
        SharedPreferences appPrefs = context.getSharedPreferences(
                com.example.brahmastra.AppConfig.PREF_NAME, Context.MODE_PRIVATE);
        return appPrefs.getBoolean("kiosk_mode_enabled", true);
    }
}
