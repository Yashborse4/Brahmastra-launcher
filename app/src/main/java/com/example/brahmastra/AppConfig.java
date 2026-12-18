package com.example.brahmastra;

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
            "com.android.alarmclock"
    };
    
    /**
     * Session configuration
     */
    public static final String PREF_NAME = "BrahmastraPrefs";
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
     * Admin credentials
     * TODO: Move to encrypted storage or server-side authentication
     */
    public static final String ADMIN_USERNAME = "14428";
    public static final String ADMIN_PASSWORD = "14428";
    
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
     * Wallpaper refresh interval (in milliseconds)
     * Default: 5 seconds
     */
    public static final long WALLPAPER_REFRESH_INTERVAL_MS = 5000;
    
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
    
    // Private constructor to prevent instantiation
    private AppConfig() {
        throw new AssertionError("AppConfig is a utility class and should not be instantiated");
    }
}
