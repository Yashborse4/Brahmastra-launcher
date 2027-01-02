package com.example.brahmastra.utils;

import android.Manifest;
import android.app.AppOpsManager;
import android.app.admin.DevicePolicyManager;
import android.app.role.RoleManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;

import com.example.brahmastra.managers.PermissionManager;
import com.example.brahmastra.services.LockScreenProtectorService;

/**
 * Utility class for managing various permissions required by the Brahmastra launcher
 */
public class PermissionUtils {
    private static final String TAG = "PermissionUtils";

    /**
     * Check if device administrator permission is enabled
     */
    public static boolean isDeviceAdminEnabled(Context context, ComponentName adminReceiver) {
        try {
            DevicePolicyManager devicePolicyManager =
                    (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
            return devicePolicyManager != null && devicePolicyManager.isAdminActive(adminReceiver);
        } catch (Exception e) {
            Log.e(TAG, "Error checking device admin status", e);
            return false;
        }
    }

    /**
     * Check if the app has "All Files Access" permission (Android 11+)
     */
    public static boolean hasAllFilesAccess() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                return Environment.isExternalStorageManager();
            } else {
                return Environment.getExternalStorageState().equals(Environment.MEDIA_MOUNTED);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking all files access", e);
            return false;
        }
    }

    /**
     * Check if the app has system alert window (overlay) permission
     */
    public static boolean hasOverlayPermission(Context context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                return Settings.canDrawOverlays(context);
            } else {
                return true;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking overlay permission", e);
            return false;
        }
    }

    /**
     * Check if WRITE_SETTINGS permission is granted
     */
    public static boolean hasWriteSettingsPermission(Context context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                return Settings.System.canWrite(context);
            }
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error checking write settings permission", e);
            return false;
        }
    }

    /**
     * Check if the app is exempted from battery optimizations
     */
    public static boolean isBatteryOptimizationIgnored(Context context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
                return pm != null && pm.isIgnoringBatteryOptimizations(context.getPackageName());
            }
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error checking battery optimization status", e);
            return false;
        }
    }

    /**
     * Check if LockScreenProtectorService is enabled in Accessibility Settings.
     * Uses ComponentName.unflattenFromString to handle both full and shortened component names.
     */
    public static boolean isAccessibilityServiceEnabled(Context context) {
        try {
            ComponentName expected = new ComponentName(context, LockScreenProtectorService.class);
            String enabledServices = Settings.Secure.getString(
                    context.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            );
            if (enabledServices != null && !enabledServices.isEmpty()) {
                TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
                splitter.setString(enabledServices);
                while (splitter.hasNext()) {
                    ComponentName enabled = ComponentName.unflattenFromString(splitter.next());
                    if (expected.equals(enabled)) {
                        return true;
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking accessibility service status", e);
        }
        return false;
    }

    /**
     * Check if Usage Stats (PACKAGE_USAGE_STATS) permission is granted
     */
    public static boolean isUsageStatsGranted(Context context) {
        try {
            AppOpsManager appOps = (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
            if (appOps == null) {
                return false;
            }
            int mode;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                mode = appOps.unsafeCheckOpNoThrow(
                        AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(),
                        context.getPackageName()
                );
            } else {
                mode = appOps.checkOpNoThrow(
                        AppOpsManager.OPSTR_GET_USAGE_STATS,
                        Process.myUid(),
                        context.getPackageName()
                );
            }
            if (mode == AppOpsManager.MODE_DEFAULT) {
                return context.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS)
                        == PackageManager.PERMISSION_GRANTED;
            }
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            Log.e(TAG, "Error checking usage stats permission", e);
            return false;
        }
    }

    /**
     * Create an Intent to open Usage Access Settings for this app (or general Usage Access screen)
     */
    public static Intent createUsageStatsIntent(Context context) {
        Intent packageIntent = new Intent(
                Settings.ACTION_USAGE_ACCESS_SETTINGS,
                Uri.parse("package:" + context.getPackageName())
        );
        if (packageIntent.resolveActivity(context.getPackageManager()) != null) {
            return packageIntent;
        }
        return new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
    }

    /**
     * Check if the app is currently set as the default launcher.
     * Verifies both RoleManager.ROLE_HOME (API 29+) and PackageManager HOME resolution.
     */
    public static boolean isDefaultLauncher(Context context) {
        if (context == null) {
            return false;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                RoleManager roleManager = (RoleManager) context.getSystemService(Context.ROLE_SERVICE);
                if (roleManager != null
                        && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)
                        && roleManager.isRoleHeld(RoleManager.ROLE_HOME)) {
                    return true;
                }
            }

            Intent homeIntent = new Intent(Intent.ACTION_MAIN);
            homeIntent.addCategory(Intent.CATEGORY_HOME);
            ResolveInfo resolveInfo = context.getPackageManager()
                    .resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY);
            if (resolveInfo != null && resolveInfo.activityInfo != null) {
                return context.getPackageName().equals(resolveInfo.activityInfo.packageName);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking default launcher status", e);
        }
        return false;
    }

    /**
     * Create the best Intent to prompt the user to set Brahmastra as the default Home/Launcher app.
     */
    public static Intent createDefaultLauncherIntent(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            RoleManager roleManager = (RoleManager) context.getSystemService(Context.ROLE_SERVICE);
            if (roleManager != null
                    && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)
                    && !roleManager.isRoleHeld(RoleManager.ROLE_HOME)) {
                return roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME);
            }
        }

        Intent homeSettingsIntent = new Intent(Settings.ACTION_HOME_SETTINGS);
        if (homeSettingsIntent.resolveActivity(context.getPackageManager()) != null) {
            return homeSettingsIntent;
        }

        return Intent.createChooser(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                "Select Home App"
        );
    }

    /**
     * Check if all runtime and special permissions are granted
     */
    public static boolean hasAllPermissions(Context context) {
        try {
            return new PermissionManager(context).checkFullPermissions().hasAllPermissions();
        } catch (Exception e) {
            Log.e(TAG, "Error checking all permissions", e);
            return false;
        }
    }

    /**
     * Get a summary of all permission statuses
     */
    public static String getPermissionSummary(Context context, ComponentName adminReceiver) {
        StringBuilder summary = new StringBuilder();
        summary.append("Permission Status:\n");
        summary.append("Device Admin: ").append(isDeviceAdminEnabled(context, adminReceiver) ? "✓" : "✗").append("\n");
        summary.append("All Files Access: ").append(hasAllFilesAccess() ? "✓" : "✗").append("\n");
        summary.append("Overlay Permission: ").append(hasOverlayPermission(context) ? "✓" : "✗").append("\n");
        summary.append("Write Settings: ").append(hasWriteSettingsPermission(context) ? "✓" : "✗").append("\n");
        summary.append("Usage Stats: ").append(isUsageStatsGranted(context) ? "✓" : "✗").append("\n");
        summary.append("Accessibility Protector: ").append(isAccessibilityServiceEnabled(context) ? "✓" : "✗").append("\n");
        summary.append("Battery Unrestricted: ").append(isBatteryOptimizationIgnored(context) ? "✓" : "✗").append("\n");
        summary.append("Default Launcher: ").append(isDefaultLauncher(context) ? "✓" : "✗").append("\n");
        return summary.toString();
    }

    /**
     * Check if all critical permissions are granted
     */
    public static boolean areAllCriticalPermissionsGranted(Context context, ComponentName adminReceiver) {
        return isDeviceAdminEnabled(context, adminReceiver)
                && hasAllFilesAccess()
                && hasOverlayPermission(context)
                && isDefaultLauncher(context);
    }
}
