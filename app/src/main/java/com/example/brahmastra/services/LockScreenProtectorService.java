package com.example.brahmastra.services;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import com.example.brahmastra.AppConfig;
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

    private static final List<String> SENSITIVE_SETTINGS_KEYWORDS = Collections.unmodifiableList(
            Arrays.asList("brahmastra", "device admin", "default home", "home app",
                    "uninstall", "wi-fi", "wifi", "bluetooth", "network & internet", "connected devices"));
    private static final List<String> WIFI_KEYWORDS = Collections.unmodifiableList(
            Arrays.asList("wi-fi", "wifi", "internet"));
    private static final List<String> BLUETOOTH_KEYWORDS = Collections.singletonList("bluetooth");

    private long lastLockTimestamp = 0L;
    private String cachedRawKeywords = null;
    private List<String> cachedKeywords = Collections.emptyList();

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) {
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

        SharedPreferences prefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
        boolean isAdmin = prefs.getBoolean(AppConfig.KEY_IS_ADMIN, false);

        // Block unauthorized Settings access (and sensitive uninstall/admin/default-home screens)
        if ("com.android.settings".equals(pkgName)) {
            boolean allowUserSettings = prefs.getBoolean(AppConfig.KEY_ALLOW_USER_SETTINGS, false);
            long unlockedUntil = prefs.getLong(AppConfig.KEY_SETTINGS_UNLOCKED_UNTIL, 0L);
            boolean settingsUnlocked = isAdmin || allowUserSettings || System.currentTimeMillis() < unlockedUntil;
            if (!settingsUnlocked || (!isAdmin && isSensitiveSettingsScreen(event))) {
                Log.w(TAG, "Blocked unauthorized Settings access");
                com.example.brahmastra.utils.SecurityAuditLogger.log(this, "SETTINGS_BLOCKED", "Blocked unauthorized Settings access");
                performGlobalAction(GLOBAL_ACTION_BACK);
                performGlobalAction(GLOBAL_ACTION_HOME);
            }
            return;
        }

        if (!SYSTEM_UI_PACKAGE.equals(pkgName)) {
            return;
        }
        boolean protectorEnabled = prefs.getBoolean(AppConfig.KEY_LOCK_PROTECTOR_ENABLED, true);
        if (!protectorEnabled) {
            return;
        }

        KeyguardManager keyguardManager = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        boolean isLocked = keyguardManager != null && keyguardManager.isKeyguardLocked();
        boolean isLoggedIn = prefs.getBoolean(AppConfig.KEY_IS_LOGGED_IN, false);

        // Enforce when device is on the lock screen or user is not authenticated
        if (!isLocked && isLoggedIn) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastLockTimestamp < LOCK_COOLDOWN_MS) {
            return;
        }

        boolean blockQuickSettings = prefs.getBoolean(AppConfig.KEY_BLOCK_QUICK_SETTINGS, true);
        if (blockQuickSettings && (isLocked || !isAdmin) && isQuickSettingsEvent(event)) {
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
            boolean allowWifi = prefs.getBoolean(AppConfig.KEY_ALLOW_USER_WIFI, false);
            boolean allowBt = prefs.getBoolean(AppConfig.KEY_ALLOW_USER_BLUETOOTH, false);
            boolean blockedNetworkPanel = (!allowWifi && matchesAnyPowerMenuText(event, WIFI_KEYWORDS))
                    || (!allowBt && matchesAnyPowerMenuText(event, BLUETOOTH_KEYWORDS));
            if (blockedNetworkPanel) {
                Log.w(TAG, "SystemUI Wi-Fi/Bluetooth panel blocked for non-admin");
                dismissSystemUiOnly(false);
                return;
            }
        }

        List<String> powerMenuKeywords = getPowerOffKeywords(prefs);
        if (!powerMenuKeywords.isEmpty() && matchesAnyPowerMenuText(event, powerMenuKeywords)) {
            Log.w(TAG, "Power Off / Restart menu detected - dismissing and locking");
            com.example.brahmastra.utils.SecurityAuditLogger.log(this, "POWER_MENU_BLOCKED", "Dismissed shutdown menu and locked device");
            dismissAndLock(false);
        }
    }

    private boolean isSensitiveSettingsScreen(AccessibilityEvent event) {
        return matchesAnyPowerMenuText(event, SENSITIVE_SETTINGS_KEYWORDS);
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

        List<AccessibilityWindowInfo> windows = getWindows();
        if (windows != null) {
            for (AccessibilityWindowInfo window : windows) {
                AccessibilityNodeInfo root = window.getRoot();
                if (root != null) {
                    try {
                        CharSequence pkg = root.getPackageName();
                        if (pkg != null && SYSTEM_UI_PACKAGE.equals(pkg.toString())) {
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

    private List<String> getPowerOffKeywords(SharedPreferences prefs) {
        String raw = prefs.getString(AppConfig.KEY_POWER_OFF_MENU_TEXTS, AppConfig.DEFAULT_POWER_OFF_MENU_TEXTS);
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
        try {
            String enabledServices = Settings.Secure.getString(
                    context.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            );
            if (enabledServices != null) {
                return enabledServices.contains(LockScreenProtectorService.class.getName());
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not check accessibility service status", e);
        }
        return false;
    }
}
