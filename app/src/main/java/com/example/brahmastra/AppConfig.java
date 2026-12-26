package com.example.brahmastra;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Centralized application configuration
 * Eliminates code duplication and prevents configuration drift between files
 */
public class AppConfig {
    
    /**
     * Allowed packages that can be launched in kiosk mode
     * This list is used by AppDrawerActivity and ModernLauncherActivity
     * 
     * IMPORTANT: Keep this list synchronized across the app
     * Add or remove packages here only
     */
    public static final String[] ALLOWED_PACKAGES = {
            // Organization-specific apps
            "com.su30",
            "com.fighterchecks",
            "com.loomswire",
            "com.petrol",
            "com.podocument",
            "com.anudarshan",
            
            // System utilities (Samsung)
            "com.sec.android.app.popupcalculator",
            "com.sec.android.app.clockpackage",
            
            // Standard Android apps
            "com.android.calculator2",
            "com.android.deskclock",
            "com.android.chrome",
            "com.android.settings",
            
            // Generic calculator packages (various OEMs)
            "com.google.android.calculator",
            "com.miui.calculator",
            "com.oneplus.calculator",
            
            // Clock packages (various OEMs)
            "com.google.android.deskclock",
            "com.android.alarmclock",

            // Camera packages (stock & OEMs)
            "com.android.camera",
            "com.android.camera2",
            "com.google.android.GoogleCamera",
            "com.sec.android.app.camera",
            "com.oneplus.camera",
            "com.oplus.camera",
            "com.coloros.camera",
            "com.miui.camera",
            "com.vivo.camera",
            "com.motorola.camera3",

            // Gallery / Photos packages (stock & OEMs)
            "com.android.gallery3d",
            "com.google.android.apps.photos",
            "com.sec.android.gallery3d",
            "com.oneplus.gallery",
            "com.coloros.gallery3d",
            "com.miui.gallery",
            "com.vivo.gallery"
    };
    
    /**
     * Session configuration
     */
    public static final String PREF_NAME = "BrahmastraPrefs";
    public static final String PREFS_NAME = PREF_NAME;
    public static final String KEY_IS_LOGGED_IN = "isLoggedIn";
    public static final String KEY_IS_ADMIN = "isAdmin";
    public static final String KEY_EMPLOYEE_NAME = "employeeName";
    public static final String KEY_SESSION_START_TIME = "sessionStartTime";
    public static final String KEY_LAST_ACTIVITY_TIME = "lastActivityTime";

    /**
     * Lock Screen Protector configuration
     */
    public static final String KEY_LOCK_PROTECTOR_ENABLED = "lock_protector_enabled";
    public static final String KEY_BLOCK_QUICK_SETTINGS = "block_quick_settings";
    public static final String KEY_POWER_OFF_MENU_TEXTS = "power_off_menu_texts";
    public static final String KEY_SETTINGS_UNLOCKED_UNTIL = "settings_unlocked_until";
    public static final String KEY_ALLOW_USER_WIFI = "allow_user_wifi";
    public static final String KEY_ALLOW_USER_BLUETOOTH = "allow_user_bluetooth";
    public static final String KEY_ALLOW_USER_SETTINGS = "allow_user_settings";
    public static final String KEY_SELECTED_WALLPAPER = "selected_material_wallpaper";
    public static final String KEY_HOME_TILE_PACKAGES = "home_tile_packages";
    public static final String KEY_WHITELISTED_APPS = "whitelisted_apps";
    public static final String KEY_SHOW_ALL_APPS = "show_all_apps";
    public static final long SETTINGS_UNLOCK_DURATION_MS = 2 * 60 * 1000L; // 2 minutes
    public static final String DEFAULT_POWER_OFF_MENU_TEXTS = "Power off, Restart, Emergency";
    
    /**
     * Database configuration
     * Add new database file names here - the app will check these in order
     */
    public static final String[] POSSIBLE_DB_NAMES = {
            "Su.db",                    // Main Su database
            "AeroPara.db",              // AeroPara database
            "wireharness.db",           // Wire harness database
            "manufacturing.db",         // Manufacturing database
            "PoDocumentview.db"         // PO Document view database
            // Add new database names here as needed
    };
    
    public static final String[] POSSIBLE_TABLE_NAMES = {
            "looms_user", 
            "irs_employees"
    };
    
    public static final String DB_DIR = "App";
    public static final String DB_SUBDIR = "AeroPara";
    
    /**
     * Admin username identifier. The password is never hardcoded in the APK;
     * it is set on first-time Admin login and stored as a Keystore-sealed PBKDF2 hash.
     */
    public static final String ADMIN_USERNAME = "14428";
    
    /**
     * Request codes
     */
    public static final int REQUEST_CODE_ENABLE_ADMIN = 1;
    public static final int REQUEST_STORAGE_PERMISSION = 2;
    public static final int REQUEST_MANAGE_EXTERNAL_STORAGE = 3;
    public static final int REQUEST_CODE_QUERY_ALL_PACKAGES = 200;
    
    /**
     * Intent actions
     */
    public static final String ACTION_INSTALL_APK = "com.example.brahmastra.INSTALL_APK";
    public static final String ACTION_REFRESH_APP_LIST = "com.example.brahmastra.REFRESH_APP_LIST";
    public static final String ACTION_APP_CHANGED = "com.example.brahmastra.APP_CHANGED";
    public static final String ACTION_REQUEST_WIFI_DISABLE = "com.example.brahmastra.REQUEST_WIFI_DISABLE";
    public static final String ACTION_REQUEST_BLUETOOTH_DISABLE = "com.example.brahmastra.REQUEST_BLUETOOTH_DISABLE";
    public static final String ACTION_RADIO_POLICY_CHANGED = "com.example.brahmastra.RADIO_POLICY_CHANGED";
    public static final String ACTION_NOTIFICATION_BADGES_CHANGED = "com.example.brahmastra.NOTIFICATION_BADGES_CHANGED";
    
    /**
     * Session timeout (in milliseconds)
     * Default: 4 hours
     */
    public static final long SESSION_TIMEOUT_MS = 4 * 60 * 60 * 1000;
    
    /**
     * Animation durations (in milliseconds)
     */
    public static final int ANIMATION_DURATION_SHORT = 100;
    public static final int ANIMATION_DURATION_MEDIUM = 300;
    public static final int ANIMATION_DURATION_LONG = 500;
    
    /**
     * UI throttle delays (in milliseconds)
     */
    public static final long APP_LAUNCH_THROTTLE_MS = 500;
    public static final long GESTURE_THROTTLE_MS = 300;
    
    /**
     * Notification IDs
     */
    public static final int NOTIFICATION_ID_NETWORK_MONITOR = 1001;
    public static final int NOTIFICATION_ID_KIOSK_PERSISTENCE = 2001;
    
    /**
     * Notification channel IDs
     */
    public static final String CHANNEL_ID_NETWORK_MONITOR = "network_monitor_channel";
    public static final String CHANNEL_ID_KIOSK = "kiosk_persistence_channel";
    
    /**
     * Essential system packages exempted from blocking/killing/suspension so keyboards,
     * emergency/phone calls, SystemUI, permission dialogs, and package installers stay functional.
     */
    public static final Set<String> ESSENTIAL_SYSTEM_PACKAGES = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(
                    "android",
                    "com.android.systemui",
                    "com.android.phone",
                    "com.android.server.telecom",
                    "com.android.emergency",
                    "com.android.permissioncontroller",
                    "com.google.android.permissioncontroller",
                    "com.android.packageinstaller",
                    "com.google.android.packageinstaller",
                    "com.android.gms"
            ))
    );

    /**
     * Pure JVM-testable check for static essential system package names.
     */
    public static boolean isEssentialSystemPackageName(String packageName) {
        return packageName != null && ESSENTIAL_SYSTEM_PACKAGES.contains(packageName);
    }

    /**
     * Context-aware check for essential system packages, including self and the active default IME.
     */
    public static boolean isEssentialSystemPackage(Context context, String packageName) {
        if (packageName == null || packageName.trim().isEmpty()) {
            return false;
        }
        if (isEssentialSystemPackageName(packageName)) {
            return true;
        }
        if (context == null) {
            return false;
        }
        if (packageName.equals(context.getPackageName())) {
            return true;
        }
        try {
            String imeFlat = Settings.Secure.getString(
                    context.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            if (imeFlat != null && !imeFlat.isEmpty()) {
                ComponentName cn = ComponentName.unflattenFromString(imeFlat);
                if (cn != null && packageName.equals(cn.getPackageName())) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    /**
     * Returns true if the given package name corresponds to Android or OEM Settings.
     */
    public static boolean isSettingsPackage(String packageName) {
        if (packageName == null) {
            return false;
        }
        return "com.android.settings".equals(packageName)
                || "com.samsung.android.settings".equals(packageName)
                || "com.coloros.settings".equals(packageName)
                || "com.oplus.settings".equals(packageName)
                || "com.miui.settings".equals(packageName)
                || "com.vivo.settings".equals(packageName);
    }

    /**
     * Check if a package is allowed to be launched
     */
    public static boolean isPackageAllowed(String packageName) {
        if (packageName == null) return false;
        
        for (String allowedPackage : ALLOWED_PACKAGES) {
            if (allowedPackage.equals(packageName)) {
                return true;
            }
        }
        return false;
    }
    
    /**
     * Get the number of allowed packages
     */
    public static int getAllowedPackageCount() {
        return ALLOWED_PACKAGES.length;
    }

    /**
     * Returns true if admin enabled "Show All Installed Apps" mode.
     */
    public static boolean isShowAllAppsEnabled(Context context) {
        if (context == null) {
            return false;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_SHOW_ALL_APPS, !BuildConfig.KIOSK_ENABLED);
    }

    /**
     * Returns the effective set of allowed packages from SharedPreferences,
     * falling back to {@link #ALLOWED_PACKAGES} when no custom whitelist is saved.
     */
    public static Set<String> getEffectiveAllowedPackages(Context context) {
        if (context == null) {
            return new HashSet<>(Arrays.asList(ALLOWED_PACKAGES));
        }
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        Set<String> customWhitelist = prefs.getStringSet(KEY_WHITELISTED_APPS, null);
        if (customWhitelist != null) {
            return new HashSet<>(customWhitelist);
        }
        String csv = prefs.getString("whitelisted_apps_csv", null);
        if (csv != null) {
            Set<String> parsed = new HashSet<>();
            for (String token : csv.split(",")) {
                String trimmed = token.trim();
                if (!trimmed.isEmpty()) {
                    parsed.add(trimmed);
                }
            }
            return parsed;
        }
        return new HashSet<>(Arrays.asList(ALLOWED_PACKAGES));
    }

    /**
     * Checks whether a package is allowed under the current admin whitelist configuration.
     * Single source of truth across launcher, AccessibilityService, watchdog, and Device Owner sync.
     */
    public static boolean isAppAllowed(Context context, String packageName) {
        if (packageName == null || packageName.trim().isEmpty()) {
            return false;
        }
        if (context == null) {
            return isPackageAllowed(packageName);
        }
        if (packageName.equals(context.getPackageName())) {
            return true;
        }
        if (isEssentialSystemPackage(context, packageName)) {
            return true;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        if (isSettingsPackage(packageName)) {
            return prefs.getBoolean(KEY_IS_ADMIN, false)
                    || prefs.getBoolean(KEY_ALLOW_USER_SETTINGS, false)
                    || System.currentTimeMillis() < prefs.getLong(KEY_SETTINGS_UNLOCKED_UNTIL, 0L);
        }
        if (isShowAllAppsEnabled(context)) {
            return true;
        }
        return getEffectiveAllowedPackages(context).contains(packageName);
    }

    /**
     * Returns a deterministic signature string for the current whitelist configuration.
     */
    public static String getAppConfigSignature(Context context) {
        if (context == null) {
            return "false|default";
        }
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        boolean showAll = prefs.getBoolean(KEY_SHOW_ALL_APPS, false);
        Set<String> custom = prefs.getStringSet(KEY_WHITELISTED_APPS, null);
        if (custom == null) {
            return showAll + "|default";
        }
        List<String> sorted = new ArrayList<>(custom);
        Collections.sort(sorted);
        StringBuilder sb = new StringBuilder();
        sb.append(showAll).append('|');
        for (int i = 0; i < sorted.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(sorted.get(i));
        }
        return sb.toString();
    }

    /**
     * Resolves friendly display labels for organization and utility apps.
     */
    public static String resolveCustomAppLabel(String packageName, String fallbackLabel) {
        if (packageName == null) {
            return fallbackLabel != null ? fallbackLabel : "";
        }
        switch (packageName) {
            case "com.fighterchecks":
            case "com.anudarshan":
                return "Anudarshan";
            case "com.loomswire":
                return "LoomsWire";
            case "com.su30":
                return "SU30";
            case "com.sec.android.app.popupcalculator":
                return "Calculator";
            case "com.sec.android.app.clockpackage":
                return "Clock";
            case "com.petrol":
                return "Petrol";
            case "com.podocument":
                return "PO Documents";
            default:
                return fallbackLabel != null ? fallbackLabel : packageName;
        }
    }
    
    // Private constructor to prevent instantiation
    private AppConfig() {
        throw new AssertionError("AppConfig is a utility class and should not be instantiated");
    }
}
