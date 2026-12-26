package com.example.brahmastra.services;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.BuildConfig;
import com.example.brahmastra.LoginActivity;
import com.example.brahmastra.ModernLauncherActivity;
import com.example.brahmastra.activities.TrampolineActivity;
import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * AccessibilityService that protects the lock screen by detecting Power Off / Restart
 * dialogs and Quick Settings panels in SystemUI, dismissing them immediately, and
 * locking the device / turning off the screen via DevicePolicyManager.lockNow().
 */
public class LockScreenProtectorService extends AccessibilityService {

    private static final String TAG = "LockScreenProtector";
    private static final String SYSTEM_UI_PACKAGE = "com.android.systemui";
    private static final long LOCK_COOLDOWN_MS = 800L;
    private static final long WINDOW_SCAN_THROTTLE_MS = 350L;

    private static final List<String> SENSITIVE_SETTINGS_KEYWORDS = Collections.unmodifiableList(
            Arrays.asList("brahmastra", "device admin", "default home", "home app", "uninstall"));
    private static final List<String> SENSITIVE_SETTINGS_CLASS_HINTS = Collections.unmodifiableList(
            Arrays.asList("deviceadmin", "manageapplications", "installedappdetails",
                    "appinfodashboard", "homesettings", "defaultapps",
                    "accessibilitysettings"));
    private static final List<String> WIFI_SETTINGS_KEYWORDS = Collections.unmodifiableList(
            Arrays.asList("wi-fi", "wifi", "internet", "network & internet"));
    private static final List<String> WIFI_SETTINGS_CLASS_HINTS = Collections.unmodifiableList(
            Arrays.asList("wifisettings", "networkdashboard", "wifi", "network", "internet", "tether", "hotspot"));
    private static final List<String> BLUETOOTH_SETTINGS_KEYWORDS = Collections.unmodifiableList(
            Arrays.asList("bluetooth", "connected devices"));
    private static final List<String> BLUETOOTH_SETTINGS_CLASS_HINTS = Collections.unmodifiableList(
            Arrays.asList("bluetoothsettings", "connecteddevicedashboard", "bluetooth"));
    private static final List<String> WIFI_KEYWORDS = Collections.unmodifiableList(
            Arrays.asList("wi-fi", "wifi", "internet"));
    private static final List<String> BLUETOOTH_KEYWORDS = Collections.singletonList("bluetooth");
    private static final List<String> WIFI_VIEW_ID_HINTS = Collections.unmodifiableList(
            Arrays.asList("wifi", "internet"));
    private static final List<String> BLUETOOTH_VIEW_ID_HINTS = Collections.unmodifiableList(
            Arrays.asList("bluetooth", "bt_"));
    private static final List<String> STOCK_LAUNCHER_PACKAGES = Collections.unmodifiableList(
            Arrays.asList(
                    "com.google.android.apps.nexuslauncher",
                    "com.android.launcher3",
                    "com.android.launcher",
                    "com.sec.android.app.launcher",
                    "com.miui.home",
                    "com.oppo.launcher",
                    "com.oneplus.launcher",
                    "com.huawei.android.launcher"
            ));

    private long lastLockTimestamp = 0L;
    private long lastWindowScanTimestamp = 0L;
    private String cachedRawKeywords = null;
    private List<String> cachedKeywords = Collections.emptyList();

    private SharedPreferences cachedPrefs;
    private volatile boolean cachedIsAdmin = false;
    private volatile boolean cachedIsLoggedIn = false;
    private volatile boolean cachedAllowUserSettings = false;
    private volatile long cachedSettingsUnlockedUntil = 0L;
    private volatile boolean cachedProtectorEnabled = true;
    private volatile boolean cachedBlockQuickSettings = true;
    private volatile boolean cachedAllowWifi = false;
    private volatile boolean cachedAllowBt = false;
    private volatile String cachedPowerOffMenuTexts = AppConfig.DEFAULT_POWER_OFF_MENU_TEXTS;

    private final SharedPreferences.OnSharedPreferenceChangeListener prefChangeListener =
            (prefs, key) -> refreshCachedPrefs(prefs);

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        cachedPrefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
        refreshCachedPrefs(cachedPrefs);
        cachedPrefs.registerOnSharedPreferenceChangeListener(prefChangeListener);
    }

    @Override
    public void onDestroy() {
        if (cachedPrefs != null) {
            cachedPrefs.unregisterOnSharedPreferenceChangeListener(prefChangeListener);
        }
        super.onDestroy();
    }

    private void refreshCachedPrefs(SharedPreferences prefs) {
        if (prefs == null) return;
        cachedIsAdmin = prefs.getBoolean(AppConfig.KEY_IS_ADMIN, false);
        cachedIsLoggedIn = prefs.getBoolean(AppConfig.KEY_IS_LOGGED_IN, false);
        cachedAllowUserSettings = prefs.getBoolean(AppConfig.KEY_ALLOW_USER_SETTINGS, false);
        cachedSettingsUnlockedUntil = prefs.getLong(AppConfig.KEY_SETTINGS_UNLOCKED_UNTIL, 0L);
        cachedProtectorEnabled = prefs.getBoolean(AppConfig.KEY_LOCK_PROTECTOR_ENABLED, true);
        cachedBlockQuickSettings = prefs.getBoolean(AppConfig.KEY_BLOCK_QUICK_SETTINGS, true);
        cachedAllowWifi = prefs.getBoolean(AppConfig.KEY_ALLOW_USER_WIFI, false);
        cachedAllowBt = prefs.getBoolean(AppConfig.KEY_ALLOW_USER_BLUETOOTH, false);
        cachedPowerOffMenuTexts = prefs.getString(AppConfig.KEY_POWER_OFF_MENU_TEXTS, AppConfig.DEFAULT_POWER_OFF_MENU_TEXTS);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) {
            return;
        }
        int eventType = event.getEventType();
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            return;
        }
        try {
            handleAccessibilityEvent(event);
        } catch (Exception e) {
            Log.w(TAG, "Handled accessibility event error safely", e);
        }
    }

    private void handleAccessibilityEvent(AccessibilityEvent event) {

        CharSequence pkg = event.getPackageName();
        if (pkg == null) {
            return;
        }
        String pkgName = pkg.toString();

        if (cachedPrefs == null) {
            cachedPrefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
            refreshCachedPrefs(cachedPrefs);
            cachedPrefs.registerOnSharedPreferenceChangeListener(prefChangeListener);
        }
        // Mobile flavor: ONLY block software Power Off / Restart menu while the lock screen is locked.
        // Never block apps, Settings, Wi-Fi/BT, Recents, or power menu once unlocked.
        if (!BuildConfig.KIOSK_ENABLED) {
            if (!cachedProtectorEnabled || !SYSTEM_UI_PACKAGE.equals(pkgName)) {
                return;
            }
            KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            boolean locked = km != null && km.isKeyguardLocked();
            if (!locked) {
                return;
            }
            long nowMobile = System.currentTimeMillis();
            if (nowMobile - lastLockTimestamp < LOCK_COOLDOWN_MS) {
                return;
            }
            List<String> keywords = getPowerOffKeywords(cachedPowerOffMenuTexts);
            if (!keywords.isEmpty() && matchesAnyPowerMenuText(event, keywords)) {
                Log.w(TAG, "Lock-screen Power Off / Restart menu blocked (mobile flavor)");
                com.example.brahmastra.utils.SecurityAuditLogger.log(
                        this, "POWER_MENU_BLOCKED", "Dismissed lock-screen shutdown menu (mobile)");
                dismissAndLock(false);
            }
            return;
        }

        boolean isAdmin = cachedIsAdmin;
        boolean isLoggedIn = cachedIsLoggedIn;
        boolean kioskActive = BrahmastraDeviceAdminReceiver.isKioskModeActive(this);

        if (!kioskActive) {
            return;
        }

        // Block unauthorized escape to stock launchers while kiosk mode is active
        if (!isAdmin && STOCK_LAUNCHER_PACKAGES.contains(pkgName)) {
            long now = System.currentTimeMillis();
            if (now - lastLockTimestamp >= LOCK_COOLDOWN_MS) {
                lastLockTimestamp = now;
                Log.w(TAG, "Blocked stock launcher escape (" + pkgName + ") while kiosk active");
                com.example.brahmastra.utils.SecurityAuditLogger.log(
                        this, "LAUNCHER_ESCAPE_BLOCKED", "Blocked stock launcher: " + pkgName);
                returnToKioskForeground(isLoggedIn);
            }
            return;
        }

        // Block unauthorized Settings access (and sensitive uninstall/admin/default-home screens)
        if (AppConfig.isSettingsPackage(pkgName)) {
            boolean settingsUnlocked = isAdmin || cachedAllowUserSettings
                    || System.currentTimeMillis() < cachedSettingsUnlockedUntil;
            if (!settingsUnlocked || (!isAdmin && isSensitiveSettingsScreen(event))) {
                Log.w(TAG, "Blocked unauthorized Settings access");
                com.example.brahmastra.utils.SecurityAuditLogger.log(this, "SETTINGS_BLOCKED", "Blocked unauthorized Settings access");
                performGlobalAction(GLOBAL_ACTION_BACK);
                returnToKioskForeground(isLoggedIn);
            }
            return;
        }

        if (!SYSTEM_UI_PACKAGE.equals(pkgName)) {
            if (!isAdmin && event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                    && !AppConfig.isAppAllowed(this, pkgName)) {
                if (com.example.brahmastra.managers.KioskAppEnforcer.enforceDisallowedForeground(this, pkgName)) {
                    Log.w(TAG, "Blocked non-whitelisted app: " + pkgName);
                    performGlobalAction(GLOBAL_ACTION_BACK);
                    returnToKioskForeground(isLoggedIn);
                }
            }
            return;
        }
        if (!cachedProtectorEnabled) {
            return;
        }

        // Dismiss Recents / Overview when kiosk mode is active for non-admin users
        CharSequence cls = event.getClassName();
        if (!isAdmin && cls != null) {
            String className = cls.toString().toLowerCase(java.util.Locale.ROOT);
            if (className.contains("recents") || className.contains("overview")) {
                Log.w(TAG, "Blocked Recents/Overview in kiosk mode");
                returnToKioskForeground(isLoggedIn);
                return;
            }
        }

        KeyguardManager keyguardManager = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        boolean isLocked = keyguardManager != null && keyguardManager.isKeyguardLocked();

        // Guard against unauthorized Recents / Task Switcher escapes when kiosk is active
        if (!isAdmin && !isLocked && isRecentsEvent(event)) {
            long now = System.currentTimeMillis();
            if (now - lastLockTimestamp >= LOCK_COOLDOWN_MS) {
                lastLockTimestamp = now;
                Log.w(TAG, "Blocked Recents/Task Switcher escape for non-admin");
                com.example.brahmastra.utils.SecurityAuditLogger.log(
                        this, "RECENTS_BLOCKED", "Dismissed task switcher during active kiosk");
                returnToKioskForeground(isLoggedIn);
            }
            return;
        }

        // Only allow SystemUI panels/power menu when an authenticated admin has unlocked the device
        if (isAdmin && !isLocked) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastLockTimestamp < LOCK_COOLDOWN_MS) {
            return;
        }

        if (cachedBlockQuickSettings && (isLocked || !isAdmin) && isQuickSettingsEvent(event)) {
            Log.w(TAG, "Quick Settings / top-down drawer blocked for non-admin");
            com.example.brahmastra.utils.SecurityAuditLogger.log(this, "QUICK_SETTINGS_BLOCKED", isLocked ? "Lock screen" : "Unlocked non-admin");
            if (isLocked) {
                dismissAndLock(true);
            } else {
                dismissSystemUiOnly(true);
            }
            return;
        }

        // Block SystemUI Wi-Fi / Bluetooth / Internet panels for non-admins unless Admin granted permission
        if (!isAdmin) {
            boolean blockedNetworkPanel = (!cachedAllowWifi && matchesNetworkTileOrPanel(event, WIFI_KEYWORDS, WIFI_VIEW_ID_HINTS))
                    || (!cachedAllowBt && matchesNetworkTileOrPanel(event, BLUETOOTH_KEYWORDS, BLUETOOTH_VIEW_ID_HINTS));
            if (blockedNetworkPanel) {
                Log.w(TAG, "SystemUI Wi-Fi/Bluetooth panel blocked for non-admin");
                dismissSystemUiOnly(false);
                return;
            }
        }

        List<String> powerMenuKeywords = getPowerOffKeywords(cachedPowerOffMenuTexts);
        if (!powerMenuKeywords.isEmpty() && matchesAnyPowerMenuText(event, powerMenuKeywords)) {
            Log.w(TAG, "Power Off / Restart menu detected - dismissing and locking");
            com.example.brahmastra.utils.SecurityAuditLogger.log(this, "POWER_MENU_BLOCKED", "Dismissed shutdown menu and locked device");
            dismissAndLock(false);
        }
    }

    private boolean isSensitiveSettingsScreen(AccessibilityEvent event) {
        if (matchesSettingsScreen(event, SENSITIVE_SETTINGS_CLASS_HINTS, SENSITIVE_SETTINGS_KEYWORDS)) {
            return true;
        }
        if (!cachedAllowWifi && matchesSettingsScreen(event, WIFI_SETTINGS_CLASS_HINTS, WIFI_SETTINGS_KEYWORDS)) {
            return true;
        }
        if (!cachedAllowBt && matchesSettingsScreen(event, BLUETOOTH_SETTINGS_CLASS_HINTS, BLUETOOTH_SETTINGS_KEYWORDS)) {
            return true;
        }
        return false;
    }

    private boolean matchesSettingsScreen(AccessibilityEvent event, List<String> classHints, List<String> keywords) {
        CharSequence classNameSeq = event.getClassName();
        if (classNameSeq != null) {
            String lowerClass = classNameSeq.toString().toLowerCase(Locale.US);
            for (String hint : classHints) {
                if (lowerClass.contains(hint)) {
                    return true;
                }
            }
        }
        return matchesAnyPowerMenuText(event, keywords);
    }

    private boolean matchesNetworkTileOrPanel(AccessibilityEvent event, List<String> keywords, List<String> idHints) {
        CharSequence cls = event.getClassName();
        if (cls != null) {
            String lowerClass = cls.toString().toLowerCase(Locale.US);
            if (lowerClass.contains("qs_tile") || lowerClass.contains("qstile")) {
                for (String hint : idHints) {
                    if (lowerClass.contains(hint)) {
                        return true;
                    }
                }
            }
            for (String hint : idHints) {
                if (lowerClass.contains(hint)) {
                    return true;
                }
            }
        }
        AccessibilityNodeInfo source = event.getSource();
        if (source != null) {
            try {
                if (scanNodeTreeForViewIds(source, idHints, 0)) {
                    return true;
                }
            } finally {
                source.recycle();
            }
        }
        return matchesAnyPowerMenuText(event, keywords);
    }

    private boolean scanNodeTreeForViewIds(AccessibilityNodeInfo node, List<String> idHints, int depth) {
        if (node == null || depth > 8) {
            return false;
        }
        String viewId = node.getViewIdResourceName();
        if (viewId != null) {
            String lowerId = viewId.toLowerCase(Locale.US);
            for (String hint : idHints) {
                if (lowerId.contains(hint) && (lowerId.contains("qs") || lowerId.contains("tile")
                        || lowerId.contains("panel") || lowerId.contains("dialog") || lowerId.contains("toggle"))) {
                    return node.isVisibleToUser();
                }
            }
        }
        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                try {
                    if (scanNodeTreeForViewIds(child, idHints, depth + 1)) {
                        return true;
                    }
                } finally {
                    child.recycle();
                }
            }
        }
        return false;
    }

    private boolean isRecentsEvent(AccessibilityEvent event) {
        CharSequence classNameSeq = event.getClassName();
        if (classNameSeq != null) {
            String className = classNameSeq.toString().toLowerCase(Locale.US);
            if (className.contains("recents")
                    || className.contains("overview")
                    || className.contains("recentapps")
                    || className.contains("taskswitcher")) {
                return true;
            }
        }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null) {
            try {
                String viewId = root.getViewIdResourceName();
                if (viewId != null) {
                    String lowerId = viewId.toLowerCase(Locale.US);
                    if (lowerId.contains("recents_view") || lowerId.contains("overview_panel")) {
                        return true;
                    }
                }
            } finally {
                root.recycle();
            }
        }
        return false;
    }

    private void returnToKioskForeground(boolean isLoggedIn) {
        try {
            Class<?> target = isLoggedIn ? ModernLauncherActivity.class : LoginActivity.class;
            Intent intent = new Intent(this, target);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP
                    | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            TrampolineActivity.launchActivitySafely(this, intent);
        } catch (Exception e) {
            Log.w(TAG, "Failed to return to kiosk foreground", e);
        }
    }

    private boolean isQuickSettingsEvent(AccessibilityEvent event) {
        CharSequence classNameSeq = event.getClassName();
        if (classNameSeq != null) {
            String className = classNameSeq.toString().toLowerCase(Locale.US);
            if (className.contains("quicksettings")
                    || className.contains("qsfragment")
                    || className.contains("qspanel")
                    || className.contains("notificationshade")) {
                return true;
            }
        }

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null) {
            try {
                if (hasQuickSettingsNode(root, 0)) {
                    return true;
                }
            } finally {
                root.recycle();
            }
        }
        return false;
    }

    private boolean hasQuickSettingsNode(AccessibilityNodeInfo node, int depth) {
        if (node == null || depth > 8) {
            return false;
        }
        String viewId = node.getViewIdResourceName();
        if (viewId != null) {
            String lowerId = viewId.toLowerCase(Locale.US);
            if (lowerId.contains("quick_settings")
                    || lowerId.contains("qs_panel")
                    || lowerId.contains("qs_container")
                    || lowerId.contains("qs_footer")) {
                return node.isVisibleToUser();
            }
        }
        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                try {
                    if (hasQuickSettingsNode(child, depth + 1)) {
                        return true;
                    }
                } finally {
                    child.recycle();
                }
            }
        }
        return false;
    }

    private boolean matchesAnyPowerMenuText(AccessibilityEvent event, List<String> keywords) {
        if (event.getText() != null) {
            for (CharSequence cs : event.getText()) {
                if (cs != null && containsKeyword(cs.toString(), keywords)) {
                    return true;
                }
            }
        }

        AccessibilityNodeInfo source = event.getSource();
        if (source != null) {
            try {
                if (scanNodeTreeForKeywords(source, keywords, 0)) {
                    return true;
                }
            } finally {
                source.recycle();
            }
        }

        long now = System.currentTimeMillis();
        if (now - lastWindowScanTimestamp < WINDOW_SCAN_THROTTLE_MS) {
            return false;
        }
        lastWindowScanTimestamp = now;

        List<AccessibilityWindowInfo> windows = getWindows();
        if (windows != null) {
            for (AccessibilityWindowInfo window : windows) {
                AccessibilityNodeInfo root = window.getRoot();
                if (root != null) {
                    try {
                        CharSequence pkg = root.getPackageName();
                        if (pkg != null && (SYSTEM_UI_PACKAGE.equals(pkg.toString())
                                || "com.android.settings".equals(pkg.toString()))) {
                            if (scanNodeTreeForKeywords(root, keywords, 0)) {
                                return true;
                            }
                        }
                    } finally {
                        root.recycle();
                    }
                }
            }
        }
        return false;
    }

    private boolean scanNodeTreeForKeywords(AccessibilityNodeInfo node, List<String> keywords, int depth) {
        if (node == null || depth > 12) {
            return false;
        }
        CharSequence text = node.getText();
        if (text != null && containsKeyword(text.toString(), keywords)) {
            return true;
        }
        CharSequence desc = node.getContentDescription();
        if (desc != null && containsKeyword(desc.toString(), keywords)) {
            return true;
        }
        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                try {
                    if (scanNodeTreeForKeywords(child, keywords, depth + 1)) {
                        return true;
                    }
                } finally {
                    child.recycle();
                }
            }
        }
        return false;
    }

    private boolean containsKeyword(String text, List<String> keywords) {
        String normalized = text.trim().toLowerCase(Locale.US);
        if (normalized.isEmpty()) {
            return false;
        }
        for (String kw : keywords) {
            if (normalized.equals(kw) || normalized.contains(kw)) {
                return true;
            }
        }
        return false;
    }

    private List<String> getPowerOffKeywords(String raw) {
        if (raw == null) {
            raw = "";
        }
        if (raw.equals(cachedRawKeywords)) {
            return cachedKeywords;
        }
        if (TextUtils.isEmpty(raw)) {
            cachedRawKeywords = raw;
            cachedKeywords = Collections.emptyList();
            return cachedKeywords;
        }
        List<String> list = new ArrayList<>();
        String[] parts = raw.split("[,\\n]+");
        for (String part : parts) {
            String trimmed = part.trim().toLowerCase(Locale.US);
            if (!trimmed.isEmpty()) {
                list.add(trimmed);
            }
        }
        cachedRawKeywords = raw;
        cachedKeywords = Collections.unmodifiableList(list);
        return cachedKeywords;
    }

    private void dismissSystemUiOnly(boolean isQuickSettings) {
        lastLockTimestamp = System.currentTimeMillis();
        try {
            if (isQuickSettings && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
            } else {
                performGlobalAction(GLOBAL_ACTION_BACK);
            }
        } catch (Exception e) {
            Log.w(TAG, "Error dismissing SystemUI panel", e);
        }
    }

    private void dismissAndLock(boolean isQuickSettings) {
        lastLockTimestamp = System.currentTimeMillis();
        try {
            if (isQuickSettings && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE);
            } else {
                performGlobalAction(GLOBAL_ACTION_BACK);
            }
        } catch (Exception e) {
            Log.w(TAG, "Error dismissing system UI dialog", e);
        }

        if (BrahmastraDeviceAdminReceiver.isAdminActive(this)) {
            BrahmastraDeviceAdminReceiver.lockDevice(this);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
        }
    }

    @Override
    public void onInterrupt() {
        Log.d(TAG, "LockScreenProtectorService interrupted");
    }

    /**
     * Check whether LockScreenProtectorService is enabled in Android Accessibility Settings.
     */
    public static boolean isServiceEnabled(Context context) {
        if (context == null) {
            return false;
        }
        try {
            String enabledServices = Settings.Secure.getString(
                    context.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            );
            if (TextUtils.isEmpty(enabledServices)) {
                return false;
            }
            ComponentName expected = new ComponentName(context, LockScreenProtectorService.class);
            TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
            splitter.setString(enabledServices);
            while (splitter.hasNext()) {
                ComponentName enabledComponent = ComponentName.unflattenFromString(splitter.next());
                if (expected.equals(enabledComponent)) {
                    return true;
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not check accessibility service status", e);
        }
        return false;
    }
}
