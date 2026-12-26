package com.example.brahmastra.receivers;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;
import android.widget.Toast;

import com.example.brahmastra.managers.DeviceOwnerPolicyManager;

/**
 * Device Admin Receiver for Brahmastra app.
 * Handles device administration lifecycle events and delegates policy logic to
 * {@link DeviceOwnerPolicyManager} while keeping existing static signatures intact.
 */
public class BrahmastraDeviceAdminReceiver extends DeviceAdminReceiver {

    private static final String TAG = "BrahmastraDeviceAdmin";

    @Override
    public void onEnabled(Context context, Intent intent) {
        super.onEnabled(context, intent);
        Log.d(TAG, "Device admin enabled for Brahmastra");
        DeviceOwnerPolicyManager.handleAdminEnabled(context);
    }

    @Override
    public void onDisabled(Context context, Intent intent) {
        super.onDisabled(context, intent);
        Log.d(TAG, "Device admin disabled for Brahmastra");

        DevicePolicyManager dpm = getDevicePolicyManager(context);
        ComponentName admin = getAdminComponent(context);

        if (dpm != null) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    try {
                        dpm.setStatusBarDisabled(admin, false);
                        Log.d(TAG, "Status bar re-enabled");
                    } catch (Exception e) {
                        Log.w(TAG, "Could not re-enable status bar: " + e.getMessage());
                    }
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

    @Override
    public void onPasswordChanged(Context context, Intent intent) {
        super.onPasswordChanged(context, intent);
        Log.d(TAG, "Password changed");
    }

    @Override
    public void onPasswordFailed(Context context, Intent intent) {
        super.onPasswordFailed(context, intent);
        Log.d(TAG, "Password failed");
    }

    @Override
    public void onPasswordSucceeded(Context context, Intent intent) {
        super.onPasswordSucceeded(context, intent);
        Log.d(TAG, "Password succeeded");
    }

    @Override
    public CharSequence onDisableRequested(Context context, Intent intent) {
        Log.d(TAG, "Device admin disable requested");
        return "Disabling device admin will remove kiosk mode protection. Are you sure?";
    }

    // --- Thin delegating static wrappers (preserve all external caller signatures) ---

    public static boolean isAdminActive(Context context) {
        return DeviceOwnerPolicyManager.isAdminActive(context);
    }

    public static DevicePolicyManager getDevicePolicyManager(Context context) {
        return DeviceOwnerPolicyManager.getDevicePolicyManager(context);
    }

    public static ComponentName getAdminComponent(Context context) {
        return DeviceOwnerPolicyManager.getAdminComponent(context);
    }

    public static void setWifiRestricted(Context context, boolean restricted) {
        DeviceOwnerPolicyManager.setWifiRestricted(context, restricted);
    }

    public static void setBluetoothRestricted(Context context, boolean restricted) {
        DeviceOwnerPolicyManager.setBluetoothRestricted(context, restricted);
    }

    public static void syncRadioRestrictions(Context context) {
        DeviceOwnerPolicyManager.syncRadioRestrictions(context);
    }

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

    public static boolean applyKioskPolicies(Context context) {
        return DeviceOwnerPolicyManager.applyKioskPolicies(context);
    }

    public static boolean removeKioskPolicies(Context context) {
        return DeviceOwnerPolicyManager.removeKioskPolicies(context);
    }

    public static void syncLockTaskPackages(Context context) {
        DeviceOwnerPolicyManager.syncLockTaskPackages(context);
    }

    public static void clearPolicyCache(Context context) {
        DeviceOwnerPolicyManager.clearPolicyCache(context);
    }

    public static boolean arePoliciesCached(Context context) {
        return DeviceOwnerPolicyManager.arePoliciesCached(context);
    }

    public static int getCachedPolicyVersion(Context context) {
        return DeviceOwnerPolicyManager.getCachedPolicyVersion(context);
    }

    public static boolean applyComprehensiveKioskLockdown(Context context) {
        return DeviceOwnerPolicyManager.applyComprehensiveKioskLockdown(context);
    }

    public static boolean restoreStatusBar(Context context) {
        return DeviceOwnerPolicyManager.restoreStatusBar(context);
    }

    public static boolean isComprehensiveKioskLockdownActive(Context context) {
        return DeviceOwnerPolicyManager.isComprehensiveKioskLockdownActive(context);
    }

    public static String getKioskLockdownStatus(Context context) {
        return DeviceOwnerPolicyManager.getKioskLockdownStatus(context);
    }

    public static boolean hideSettingsApp(Context context) {
        return DeviceOwnerPolicyManager.hideSettingsApp(context);
    }

    public static boolean showSettingsApp(Context context) {
        return DeviceOwnerPolicyManager.showSettingsApp(context);
    }

    public static boolean hideSystemApp(Context context, String packageName) {
        return DeviceOwnerPolicyManager.hideSystemApp(context, packageName);
    }

    public static boolean showSystemApp(Context context, String packageName) {
        return DeviceOwnerPolicyManager.showSystemApp(context, packageName);
    }

    public static boolean isSettingsAppHidden(Context context) {
        return DeviceOwnerPolicyManager.isSettingsAppHidden(context);
    }

    public static boolean isAppHidden(Context context, String packageName) {
        return DeviceOwnerPolicyManager.isAppHidden(context, packageName);
    }

    public static String[] getCommonSystemApps() {
        return DeviceOwnerPolicyManager.getCommonSystemApps();
    }

    public static int hideMultipleSystemApps(Context context, String[] packageNames) {
        return DeviceOwnerPolicyManager.hideMultipleSystemApps(context, packageNames);
    }

    public static void setKioskActiveState(Context context, boolean active) {
        DeviceOwnerPolicyManager.setKioskActiveState(context, active);
    }

    public static boolean isKioskModeActive(Context context) {
        return DeviceOwnerPolicyManager.isKioskModeActive(context);
    }
}
