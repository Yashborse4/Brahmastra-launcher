package com.example.brahmastra.managers;

import android.app.admin.DevicePolicyManager;
import android.app.admin.FactoryResetProtectionPolicy;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.os.BatteryManager;
import android.os.Build;
import android.os.UserManager;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.ModernLauncherActivity;
import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;

import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * Centralized static policy helpers for Device Owner and kiosk mode enforcement.
 * Extracted from {@link BrahmastraDeviceAdminReceiver} with zero behavior change.
 */
public final class DeviceOwnerPolicyManager {

    private static final String TAG = "BrahmastraDeviceAdmin";

    // SharedPreferences constants for policy caching
    public static final String PREFS_NAME = "brahmastra_device_admin";
    public static final String PREF_OWNER_POLICIES_APPLIED = "owner_policies_applied";
    public static final String PREF_SAFE_MODE_DISABLED = "safe_mode_disabled";
    public static final String PREF_STATUS_BAR_DISABLED = "status_bar_disabled";
    public static final String PREF_KIOSK_LOCKDOWN_APPLIED = "kiosk_lockdown_applied";
    public static final String PREF_SETTINGS_APP_HIDDEN = "settings_app_hidden";
    public static final String PREF_NETWORK_ENFORCEMENT_ENABLED = "network_enforcement_enabled";
    public static final String PREF_KIOSK_EXITED_BY_ADMIN = "kiosk_exited_by_admin";
    public static final String PREF_LAST_POLICY_VERSION = "last_policy_version";
    public static final int CURRENT_POLICY_VERSION = 5; // Increment when policies change

    // System app package names
    public static final String SETTINGS_PACKAGE = "com.android.settings";

    private DeviceOwnerPolicyManager() {
    }

    /**
     * Handles Device Owner policy initialization/update when device admin is enabled.
     */
    public static void handleAdminEnabled(Context context) {
        setKioskActiveState(context, true);
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);

        if (dpm != null && dpm.isDeviceOwnerApp(context.getPackageName())) {
            SharedPreferences prefs = getDeviceAdminPrefs(context);
            boolean policiesApplied = prefs.getBoolean(PREF_OWNER_POLICIES_APPLIED, false);
            int lastPolicyVersion = prefs.getInt(PREF_LAST_POLICY_VERSION, 0);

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
                SystemControlManager.enforceCurrentPolicies(context);
                Log.d(TAG, "Device owner policies already applied (v" + lastPolicyVersion + "), synced lock task & radios");
                Toast.makeText(context, "Brahmastra Kiosk Mode Ready", Toast.LENGTH_SHORT).show();
            }
        } else {
            Log.i(TAG, "Regular admin mode - device owner policies not available");
            Toast.makeText(context, "Brahmastra Device Admin Enabled", Toast.LENGTH_SHORT).show();
        }
    }

    public static boolean isAdminActive(Context context) {
        DevicePolicyManager devicePolicyManager =
                (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        ComponentName adminComponent = getAdminComponent(context);
        return devicePolicyManager != null && devicePolicyManager.isAdminActive(adminComponent);
    }

    public static DevicePolicyManager getDevicePolicyManager(Context context) {
        return (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
    }

    public static ComponentName getAdminComponent(Context context) {
        return new ComponentName(context, BrahmastraDeviceAdminReceiver.class);
    }

    public static boolean isDeviceOwner(Context context) {
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        return dpm != null && dpm.isDeviceOwnerApp(context.getPackageName());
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
        applyRestriction(dpm, admin, UserManager.DISALLOW_CONFIG_WIFI, restricted);
        applyRestriction(dpm, admin, UserManager.DISALLOW_CONFIG_TETHERING, restricted);
        applyRestriction(dpm, admin, UserManager.DISALLOW_NETWORK_RESET, restricted);
        applyRestriction(dpm, admin, UserManager.DISALLOW_AIRPLANE_MODE, restricted);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            applyRestriction(dpm, admin, UserManager.DISALLOW_CHANGE_WIFI_STATE, restricted);
            applyRestriction(dpm, admin, UserManager.DISALLOW_WIFI_DIRECT, restricted);
            applyRestriction(dpm, admin, UserManager.DISALLOW_WIFI_TETHERING, restricted);
            applyRestriction(dpm, admin, UserManager.DISALLOW_ADD_WIFI_CONFIG, restricted);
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
        applyRestriction(dpm, admin, UserManager.DISALLOW_CONFIG_BLUETOOTH, restricted);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            applyRestriction(dpm, admin, UserManager.DISALLOW_BLUETOOTH, restricted);
            applyRestriction(dpm, admin, UserManager.DISALLOW_BLUETOOTH_SHARING, restricted);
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
        SharedPreferences prefs = appCtx.getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE);
        boolean allowWifi = prefs.getBoolean(AppConfig.KEY_ALLOW_USER_WIFI, false);
        boolean allowBt = prefs.getBoolean(AppConfig.KEY_ALLOW_USER_BLUETOOTH, false);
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
     * Apply full kiosk mode policies (device owner only).
     */
    public static boolean applyKioskPolicies(Context context) {
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);

        if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
            Log.w(TAG, "Cannot apply kiosk policies - not device owner");
            return false;
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                dpm.setStatusBarDisabled(admin, true);
                dpm.setKeyguardDisabled(admin, true);
            }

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
     * Remove kiosk mode policies (restore normal operation on authenticated Admin exit).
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                try {
                    dpm.setStatusBarDisabled(admin, false);
                } catch (Exception e) {
                    Log.w(TAG, "Could not re-enable status bar: " + e.getMessage());
                }
                try {
                    dpm.setKeyguardDisabled(admin, false);
                } catch (Exception e) {
                    Log.w(TAG, "Could not re-enable keyguard: " + e.getMessage());
                }
            }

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
                KioskAppEnforcer.unsuspendAllLaunchableApps(context);
                applyRestriction(dpm, admin, UserManager.DISALLOW_UNINSTALL_APPS, false);
                applyRestriction(dpm, admin, UserManager.DISALLOW_APPS_CONTROL, false);
                applyRestriction(dpm, admin, UserManager.DISALLOW_SAFE_BOOT, false);
                applyRestriction(dpm, admin, UserManager.DISALLOW_FACTORY_RESET, false);
                applyRestriction(dpm, admin, UserManager.DISALLOW_ADD_USER, false);
                applyRestriction(dpm, admin, UserManager.DISALLOW_DEBUGGING_FEATURES, false);
                applyRestriction(dpm, admin, UserManager.DISALLOW_USB_FILE_TRANSFER, false);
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
            LinkedHashSet<String> lockTaskList = new LinkedHashSet<>();
            lockTaskList.add(context.getPackageName());

            SharedPreferences appPrefs = context.getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE);
            boolean showAllApps = appPrefs.getBoolean(AppConfig.KEY_SHOW_ALL_APPS, false);
            boolean allowUserSettings = appPrefs.getBoolean(AppConfig.KEY_ALLOW_USER_SETTINGS, false);
            if (showAllApps) {
                Intent mainIntent = new Intent(Intent.ACTION_MAIN);
                mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> resolved =
                        context.getPackageManager().queryIntentActivities(mainIntent, 0);
                if (resolved != null) {
                    for (ResolveInfo ri : resolved) {
                        if (ri.activityInfo != null && ri.activityInfo.packageName != null) {
                            lockTaskList.add(ri.activityInfo.packageName);
                        }
                    }
                }
            } else {
                lockTaskList.addAll(AppConfig.getEffectiveAllowedPackages(context));
            }
            if (!allowUserSettings) {
                lockTaskList.removeIf(AppConfig::isSettingsPackage);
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
     * Apply device owner policies (separated for caching).
     */
    public static void applyDeviceOwnerPolicies(Context context, DevicePolicyManager dpm, ComponentName admin) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                dpm.setStatusBarDisabled(admin, true);
                Log.i(TAG, "STATUS BAR PERMANENTLY DISABLED - No pull-down, no quick settings, no notifications");

                SharedPreferences prefs = getDeviceAdminPrefs(context);
                prefs.edit().putBoolean(PREF_STATUS_BAR_DISABLED, true).apply();

                disableStatusBarKnox(context);
                dpm.setKeyguardDisabled(admin, true);
                Log.d(TAG, "Keyguard disabled");
            }

            disableSafeModeEnhanced(context, dpm, admin);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                try {
                    dpm.setUninstallBlocked(admin, context.getPackageName(), true);
                    dpm.addUserRestriction(admin, UserManager.DISALLOW_UNINSTALL_APPS);
                    dpm.addUserRestriction(admin, UserManager.DISALLOW_APPS_CONTROL);
                    dpm.addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT);
                    dpm.addUserRestriction(admin, UserManager.DISALLOW_FACTORY_RESET);
                    dpm.addUserRestriction(admin, UserManager.DISALLOW_ADD_USER);
                    dpm.addUserRestriction(admin, UserManager.DISALLOW_DEBUGGING_FEATURES);
                    dpm.addUserRestriction(admin, UserManager.DISALLOW_USB_FILE_TRANSFER);
                    setWifiRestricted(context, !SystemControlManager.isWifiAllowed(context));
                    setBluetoothRestricted(context, !SystemControlManager.isBluetoothAllowed(context));

                    syncLockTaskPackages(context);

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        try {
                            FactoryResetProtectionPolicy frp =
                                    new FactoryResetProtectionPolicy.Builder()
                                            .setFactoryResetProtectionEnabled(true)
                                            .build();
                            dpm.setFactoryResetProtectionPolicy(admin, frp);
                            Log.i(TAG, "Factory Reset Protection (FRP) enabled");
                        } catch (Exception frpEx) {
                            Log.w(TAG, "Could not set FRP policy: " + frpEx.getMessage());
                        }
                    }

                    IntentFilter homeFilter = new IntentFilter(Intent.ACTION_MAIN);
                    homeFilter.addCategory(Intent.CATEGORY_HOME);
                    homeFilter.addCategory(Intent.CATEGORY_DEFAULT);
                    ComponentName launcherComponent = new ComponentName(context, ModernLauncherActivity.class);
                    dpm.addPersistentPreferredActivity(admin, homeFilter, launcherComponent);
                    Log.i(TAG, "Anti-uninstall & permanent default launcher lock applied");
                } catch (Exception e) {
                    Log.w(TAG, "Could not apply anti-uninstall/default launcher lock: " + e.getMessage());
                }
            }

            dpm.setCameraDisabled(admin, false);
            Log.d(TAG, "Camera enabled");

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                try {
                    String stayOnValue = String.valueOf(
                            BatteryManager.BATTERY_PLUGGED_AC | BatteryManager.BATTERY_PLUGGED_USB);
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
     * Enhanced safe mode disabling with DISALLOW_SAFE_BOOT and OEM fallback.
     */
    public static void disableSafeModeEnhanced(Context context, DevicePolicyManager dpm, ComponentName admin) {
        SharedPreferences prefs = getDeviceAdminPrefs(context);

        if (dpm != null && dpm.isDeviceOwnerApp(context.getPackageName())) {
            try {
                dpm.addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT);
                prefs.edit().putBoolean(PREF_SAFE_MODE_DISABLED, true).apply();
                Log.d(TAG, "Safe mode disabled via UserManager.DISALLOW_SAFE_BOOT");
            } catch (Exception e) {
                Log.w(TAG, "DISALLOW_SAFE_BOOT failed: " + e.getMessage());
            }
        }

        try {
            disableSafeModeOEM(context);
        } catch (Exception e) {
            Log.d(TAG, "OEM safe mode disable not available: " + e.getMessage());
        }
    }

    private static void disableSafeModeOEM(Context context) {
        try {
            Class<?> knoxClass = Class.forName("com.samsung.android.knox.EnterpriseDeviceManager");
            Method getInstance = knoxClass.getMethod("getInstance", Context.class);
            Object edm = getInstance.invoke(null, context);
            Method setSafeModeMethod = knoxClass.getMethod("setSafeModeEnabled", boolean.class);
            setSafeModeMethod.invoke(edm, false);
            Log.d(TAG, "Safe mode disabled (Samsung Knox)");
            return;
        } catch (Exception e) {
            // Samsung Knox not available
        }

        try {
            Class<?> lgClass = Class.forName("com.lge.gate.LGEDeviceManager");
            Method getInstance = lgClass.getMethod("getInstance", Context.class);
            Object lgm = getInstance.invoke(null, context);
            Method setSafeModeMethod = lgClass.getMethod("setSafeModeDisabled", boolean.class);
            setSafeModeMethod.invoke(lgm, true);
            Log.d(TAG, "Safe mode disabled (LG Gate)");
            return;
        } catch (Exception e) {
            // LG Gate not available
        }

        Log.d(TAG, "No OEM-specific safe mode disable methods available");
    }

    private static void disableStatusBarKnox(Context context) {
        try {
            Class<?> knoxClass = Class.forName("com.samsung.android.knox.KnoxEnterpriseDeviceAdmin");
            Method getInstance = knoxClass.getMethod("getInstance", Context.class);
            Object keda = getInstance.invoke(null, context);

            if (keda != null) {
                Method setStatusBarHidden = knoxClass.getMethod("setStatusBarHidden", boolean.class);
                setStatusBarHidden.invoke(keda, true);
                Log.i(TAG, "Samsung Knox status bar disabled");
                return;
            }
        } catch (Exception e) {
            // Knox not available or method failed
        }

        try {
            Class<?> knoxClass = Class.forName("com.samsung.android.knox.EnterpriseDeviceManager");
            Method getInstance = knoxClass.getMethod("getInstance", Context.class);
            Object edm = getInstance.invoke(null, context);

            if (edm != null) {
                Method setStatusBarHidden = knoxClass.getMethod("setStatusBarHidden", boolean.class);
                setStatusBarHidden.invoke(edm, true);
                Log.i(TAG, "Samsung Knox Enterprise status bar disabled");
                return;
            }
        } catch (Exception e) {
            Log.d(TAG, "Samsung Knox status bar disable not available: " + e.getMessage());
        }
    }

    private static void restoreStatusBarKnox(Context context) {
        try {
            Class<?> knoxClass = Class.forName("com.samsung.android.knox.KnoxEnterpriseDeviceAdmin");
            Method getInstance = knoxClass.getMethod("getInstance", Context.class);
            Object keda = getInstance.invoke(null, context);

            if (keda != null) {
                Method setStatusBarHidden = knoxClass.getMethod("setStatusBarHidden", boolean.class);
                setStatusBarHidden.invoke(keda, false);
                Log.i(TAG, "Samsung Knox status bar restored");
            }
        } catch (Exception e) {
            Log.d(TAG, "Samsung Knox status bar restore not available");
        }
    }

    public static SharedPreferences getDeviceAdminPrefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static void clearPolicyCache(Context context) {
        SharedPreferences prefs = getDeviceAdminPrefs(context);
        prefs.edit().clear().apply();
        Log.i(TAG, "Device admin policy cache cleared");
    }

    public static boolean arePoliciesCached(Context context) {
        return getDeviceAdminPrefs(context).getBoolean(PREF_OWNER_POLICIES_APPLIED, false);
    }

    public static int getCachedPolicyVersion(Context context) {
        return getDeviceAdminPrefs(context).getInt(PREF_LAST_POLICY_VERSION, 0);
    }

    /**
     * Comprehensive kiosk lockdown - permanently disables escape routes until Device Owner is removed.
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

        applyDeviceOwnerPolicies(context, dpm, admin);
        SystemControlManager.enforceCurrentPolicies(context);

        if (lockdownApplied && lastVersion >= CURRENT_POLICY_VERSION) {
            Log.i(TAG, "Comprehensive kiosk lockdown already applied");
            return true;
        }

        try {
            Log.i(TAG, "APPLYING COMPREHENSIVE KIOSK LOCKDOWN");

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                dpm.setStatusBarDisabled(admin, true);
                dpm.setKeyguardDisabled(admin, true);
            }

            disableSafeModeEnhanced(context, dpm, admin);
            disableStatusBarKnox(context);

            try {
                SystemControlManager.enforceCurrentPolicies(context);
            } catch (Exception e) {
                Log.w(TAG, "Could not enforce radio policies: " + e.getMessage());
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                try {
                    String stayOnValue = String.valueOf(
                            BatteryManager.BATTERY_PLUGGED_AC | BatteryManager.BATTERY_PLUGGED_USB);
                    dpm.setGlobalSetting(admin, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, stayOnValue);
                } catch (Exception e) {
                    Log.w(TAG, "Could not set stay-on setting: " + e.getMessage());
                }
            }

            dpm.setCameraDisabled(admin, false);
            boolean settingsHidden = hideSettingsApp(context);

            prefs.edit()
                    .putBoolean(PREF_KIOSK_LOCKDOWN_APPLIED, true)
                    .putBoolean(PREF_STATUS_BAR_DISABLED, true)
                    .putBoolean(PREF_SAFE_MODE_DISABLED, true)
                    .putBoolean(PREF_SETTINGS_APP_HIDDEN, settingsHidden)
                    .putLong("lockdown_timestamp", System.currentTimeMillis())
                    .apply();

            Log.i(TAG, "COMPREHENSIVE KIOSK LOCKDOWN COMPLETE");
            Toast.makeText(context, "MAXIMUM SECURITY KIOSK MODE ACTIVATED", Toast.LENGTH_LONG).show();
            return true;

        } catch (Exception e) {
            Log.e(TAG, "Error applying comprehensive kiosk lockdown", e);
            return false;
        }
    }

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
                getDeviceAdminPrefs(context).edit().putBoolean(PREF_STATUS_BAR_DISABLED, false).apply();
                restoreStatusBarKnox(context);
                return true;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error restoring status bar", e);
        }

        return false;
    }

    public static boolean isComprehensiveKioskLockdownActive(Context context) {
        return getDeviceAdminPrefs(context).getBoolean(PREF_KIOSK_LOCKDOWN_APPLIED, false);
    }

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
                    .append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date(timestamp)));
        }

        return status.toString();
    }

    public static boolean hideSettingsApp(Context context) {
        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);

        if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
            Log.w(TAG, "Cannot hide Settings app - not device owner");
            return false;
        }

        try {
            dpm.setApplicationHidden(admin, SETTINGS_PACKAGE, true);
            Log.i(TAG, "SETTINGS APP COMPLETELY HIDDEN - No launcher access, no deep links");
            getDeviceAdminPrefs(context).edit().putBoolean(PREF_SETTINGS_APP_HIDDEN, true).apply();
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error hiding Settings app", e);
            return false;
        }
    }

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
            getDeviceAdminPrefs(context).edit().putBoolean(PREF_SETTINGS_APP_HIDDEN, false).apply();
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error showing Settings app", e);
            return false;
        }
    }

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

    public static boolean isSettingsAppHidden(Context context) {
        return getDeviceAdminPrefs(context).getBoolean(PREF_SETTINGS_APP_HIDDEN, false);
    }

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

    public static String[] getCommonSystemApps() {
        return new String[]{
                SETTINGS_PACKAGE,
                "com.android.chrome",
                "com.google.android.apps.maps",
                "com.google.android.youtube",
                "com.android.vending",
                "com.android.gm",
                "com.google.android.googlequicksearchbox",
                "com.android.calculator2",
                "com.android.calendar",
                "com.android.contacts",
        };
    }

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

    public static void setKioskActiveState(Context context, boolean active) {
        if (context == null) {
            return;
        }
        getDeviceAdminPrefs(context).edit()
                .putBoolean(PREF_KIOSK_EXITED_BY_ADMIN, !active)
                .apply();
        context.getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean("kiosk_mode_enabled", active)
                .apply();
    }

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
        SharedPreferences appPrefs = context.getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE);
        return appPrefs.getBoolean("kiosk_mode_enabled", true);
    }
}
