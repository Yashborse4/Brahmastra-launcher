package com.example.brahmastra.managers;

import android.Manifest;
import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;
import com.example.brahmastra.services.OverlayService;
import com.example.brahmastra.utils.PermissionUtils;
import com.example.brahmastra.utils.StoragePermissionHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Comprehensive Permission Manager for Brahmastra Launcher.
 * Handles all runtime, admin, launcher, and special system permissions consistently.
 */
public class PermissionManager {

    private static final String TAG = "PermissionManager";
    public static final int REQUEST_CODE_RUNTIME_PERMISSIONS = 9050;
    public static final int REQUEST_CODE_DEFAULT_LAUNCHER = 9051;

    // Permission categories
    public static class PermissionCategory {
        public static final String BASIC_RUNTIME = "basic_runtime";
        public static final String STORAGE = "storage";
        public static final String ADMIN = "admin";
        public static final String LAUNCHER = "launcher";
        public static final String KIOSK = "kiosk";
        public static final String SYSTEM = "system";
    }

    private static final String[] BASIC_RUNTIME_PERMISSIONS = {
            Manifest.permission.READ_PHONE_STATE
    };

    private static final String[] LEGACY_READ_STORAGE_PERMISSIONS = {
            Manifest.permission.READ_EXTERNAL_STORAGE
    };

    private static final String[] LEGACY_WRITE_STORAGE_PERMISSIONS = {
            Manifest.permission.WRITE_EXTERNAL_STORAGE
    };

    private static final String[] BLUETOOTH_PERMISSIONS_OLD = {
            Manifest.permission.BLUETOOTH,
            Manifest.permission.BLUETOOTH_ADMIN
    };

    private static final String[] BLUETOOTH_PERMISSIONS_NEW = {
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN
    };

    private static final String[] MEDIA_PERMISSIONS_13_PLUS = {
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.POST_NOTIFICATIONS
    };

    private final Context context;
    private final DevicePolicyManager devicePolicyManager;
    private final ComponentName deviceAdminComponent;
    private PermissionCallback permissionCallback;
    private AlertDialog activeWizardDialog;

    public PermissionManager(Context context) {
        this.context = context;
        this.devicePolicyManager = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        this.deviceAdminComponent = new ComponentName(context, BrahmastraDeviceAdminReceiver.class);
    }

    /**
     * Callback interface for permission operations
     */
    public interface PermissionCallback {
        void onPermissionsGranted(List<String> grantedPermissions);
        void onPermissionsDenied(List<String> deniedPermissions);
        void onDeviceAdminEnabled();
        void onDeviceAdminDisabled();
        void onSpecialPermissionGranted(String permission);
        void onSpecialPermissionDenied(String permission);
    }

    /**
     * Set permission callback
     */
    public void setPermissionCallback(PermissionCallback callback) {
        this.permissionCallback = callback;
    }

    /**
     * Check all runtime and special permissions consistently.
     */
    public PermissionCheckResult checkAllPermissions() {
        PermissionCheckResult result = new PermissionCheckResult();

        result.missingBasicPermissions = checkPermissions(BASIC_RUNTIME_PERMISSIONS);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            result.missingBluetoothPermissions = checkPermissions(BLUETOOTH_PERMISSIONS_NEW);
        } else {
            result.missingBluetoothPermissions = checkPermissions(BLUETOOTH_PERMISSIONS_OLD);
        }

        result.missingStoragePermissions = new ArrayList<>();
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
            result.missingStoragePermissions.addAll(checkPermissions(LEGACY_READ_STORAGE_PERMISSIONS));
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
            result.missingStoragePermissions.addAll(checkPermissions(LEGACY_WRITE_STORAGE_PERMISSIONS));
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            result.missingMediaPermissions = checkPermissions(MEDIA_PERMISSIONS_13_PLUS);
        }

        result.missingLauncherPermissions = new ArrayList<>();

        result.isDeviceAdminActive = isDeviceAdminActive();
        result.hasOverlayPermission = hasOverlayPermission();
        result.hasWriteSettingsPermission = hasWriteSettingsPermission();
        result.hasAllFilesAccess = hasAllFilesAccessPermission();
        result.isDefaultLauncher = isDefaultLauncher();
        result.hasAccessibilityService = hasAccessibilityService();
        result.hasBatteryOptimizationExemption = hasBatteryOptimizationExemption();
        result.hasUsageStatsPermission = hasUsageStatsPermission();

        logPermissionSummary(result);
        return result;
    }

    /**
     * Alias kept for compatibility; returns full runtime + special permission check.
     */
    public PermissionCheckResult checkFullPermissions() {
        return checkAllPermissions();
    }

    private List<String> checkPermissions(String[] permissions) {
        List<String> missing = new ArrayList<>();
        for (String permission : permissions) {
            try {
                if (ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED) {
                    missing.add(permission);
                }
            } catch (Exception e) {
                Log.w(TAG, "Error checking permission: " + permission, e);
                missing.add(permission);
            }
        }
        return missing;
    }

    public boolean isDeviceAdminActive() {
        try {
            return devicePolicyManager != null && devicePolicyManager.isAdminActive(deviceAdminComponent);
        } catch (Exception e) {
            Log.e(TAG, "Error checking device admin status", e);
            return false;
        }
    }

    public boolean isDeviceAdmin() {
        return isDeviceAdminActive();
    }

    public boolean hasOverlayPermission() {
        return PermissionUtils.hasOverlayPermission(context);
    }

    public boolean hasWriteSettingsPermission() {
        return PermissionUtils.hasWriteSettingsPermission(context);
    }

    public boolean hasAllFilesAccessPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return PermissionUtils.hasAllFilesAccess();
        }
        return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    public boolean hasUsageStatsPermission() {
        return PermissionUtils.isUsageStatsGranted(context);
    }

    public boolean hasBatteryOptimizationExemption() {
        return PermissionUtils.isBatteryOptimizationIgnored(context);
    }

    public boolean hasAccessibilityService() {
        return PermissionUtils.isAccessibilityServiceEnabled(context);
    }

    public boolean isDefaultLauncher() {
        return PermissionUtils.isDefaultLauncher(context);
    }

    /**
     * Request device admin activation.
     * Immediately notifies callback if already device owner or active admin.
     */
    public void requestDeviceAdmin(ActivityResultLauncher<Intent> launcher) {
        try {
            boolean isOwner = devicePolicyManager != null
                    && devicePolicyManager.isDeviceOwnerApp(context.getPackageName());
            if (isOwner || isDeviceAdminActive()) {
                Log.i(TAG, "Device admin/owner already active - skipping admin prompt");
                if (permissionCallback != null) {
                    permissionCallback.onDeviceAdminEnabled();
                }
                return;
            }

            OverlayService.stopOverlayService(context);

            Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, deviceAdminComponent);
            intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Grant administrator privileges to enable secure launcher functionality, " +
                            "device locking, kiosk mode, and enhanced security features.");
            launcher.launch(intent);
        } catch (Exception e) {
            Log.e(TAG, "Error requesting device admin", e);
            Toast.makeText(context, "Failed to request device admin", Toast.LENGTH_LONG).show();
            if (permissionCallback != null) {
                permissionCallback.onDeviceAdminDisabled();
            }
        }
    }

    /**
     * Request default launcher role / home selection.
     */
    public void requestDefaultLauncher(ActivityResultLauncher<Intent> launcher) {
        try {
            Intent intent = PermissionUtils.createDefaultLauncherIntent(context);
            new Handler(Looper.getMainLooper()).post(() -> {
                try {
                    if (context instanceof Activity) {
                        Activity act = (Activity) context;
                        if (act.isFinishing() || act.isDestroyed()) {
                            return;
                        }
                    }
                    launcher.launch(intent);
                } catch (Exception e) {
                    Log.e(TAG, "Error launching default launcher intent", e);
                    Toast.makeText(context, "Failed to open Home app settings", Toast.LENGTH_LONG).show();
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Error requesting default launcher", e);
            Toast.makeText(context, "Failed to request default launcher", Toast.LENGTH_LONG).show();
        }
    }

    public void requestOverlayPermission(ActivityResultLauncher<Intent> launcher) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + context.getPackageName()));
                launcher.launch(intent);
            } catch (Exception e) {
                Log.e(TAG, "Error requesting overlay permission", e);
                Toast.makeText(context, "Failed to request overlay permission", Toast.LENGTH_LONG).show();
            }
        }
    }

    public void requestWriteSettingsPermission(ActivityResultLauncher<Intent> launcher) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                Intent intent = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        Uri.parse("package:" + context.getPackageName()));
                launcher.launch(intent);
            } catch (Exception e) {
                Log.e(TAG, "Error requesting write settings permission", e);
                Toast.makeText(context, "Failed to request write settings permission", Toast.LENGTH_LONG).show();
            }
        }
    }

    public void requestAllFilesAccess(ActivityResultLauncher<Intent> launcher) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                launcher.launch(StoragePermissionHelper.createAllFilesAccessIntent(context));
            } catch (Exception e) {
                Log.e(TAG, "Error requesting all files access", e);
                Toast.makeText(context, "Failed to request all files access", Toast.LENGTH_LONG).show();
            }
        }
    }

    public void requestUsageStatsPermission(ActivityResultLauncher<Intent> launcher) {
        try {
            launcher.launch(PermissionUtils.createUsageStatsIntent(context));
        } catch (Exception e) {
            Log.e(TAG, "Error requesting usage stats permission", e);
            Toast.makeText(context, "Failed to open Usage Access settings", Toast.LENGTH_LONG).show();
        }
    }

    public void requestBatteryOptimizationExemption(ActivityResultLauncher<Intent> launcher) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + context.getPackageName()));
                launcher.launch(intent);
            } catch (Exception e) {
                try {
                    launcher.launch(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                } catch (Exception ex) {
                    Log.e(TAG, "Error requesting battery optimization exemption", ex);
                    Toast.makeText(context, "Failed to open Battery settings", Toast.LENGTH_LONG).show();
                }
            }
        }
    }

    /**
     * Get all missing runtime permissions as a single array.
     */
    public String[] getAllMissingRuntimePermissions(PermissionCheckResult result) {
        List<String> allMissing = new ArrayList<>();
        allMissing.addAll(result.missingBasicPermissions);
        allMissing.addAll(result.missingBluetoothPermissions);
        allMissing.addAll(result.missingStoragePermissions);
        allMissing.addAll(result.missingMediaPermissions);
        allMissing.addAll(result.missingLauncherPermissions);
        allMissing.addAll(result.missingForegroundServicePermissions);
        return allMissing.toArray(new String[0]);
    }

    /**
     * Request all missing runtime permissions using ActivityCompat.
     */
    public void requestRuntimePermissions(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        String[] missing = getAllMissingRuntimePermissions(checkAllPermissions());
        if (missing.length == 0) {
            if (permissionCallback != null) {
                permissionCallback.onPermissionsGranted(Collections.emptyList());
            }
            return;
        }
        ActivityCompat.requestPermissions(activity, missing, REQUEST_CODE_RUNTIME_PERMISSIONS);
    }

    /**
     * Request the next missing special permission via Settings/System dialog.
     */
    public void requestSpecialPermissions(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        PermissionCheckResult status = checkAllPermissions();
        if (!status.isDefaultLauncher) {
            launchSafely(activity, PermissionUtils.createDefaultLauncherIntent(activity), REQUEST_CODE_DEFAULT_LAUNCHER);
        } else if (!status.isDeviceAdminActive) {
            launchDeviceAdminSettings(activity);
        } else if (!status.hasOverlayPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            launchSafely(activity, new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + activity.getPackageName())), -1);
        } else if (!status.hasAllFilesAccess && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            launchSafely(activity, StoragePermissionHelper.createAllFilesAccessIntent(activity), -1);
        } else if (!status.hasUsageStatsPermission) {
            launchSafely(activity, PermissionUtils.createUsageStatsIntent(activity), -1);
        } else if (!status.hasAccessibilityService) {
            launchSafely(activity, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), -1);
        } else if (!status.hasWriteSettingsPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            launchSafely(activity, new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:" + activity.getPackageName())), -1);
        } else if (!status.hasBatteryOptimizationExemption && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            launchBatteryOptimizationSettings(activity);
        } else if (permissionCallback != null) {
            permissionCallback.onSpecialPermissionGranted("all");
        }
    }

    public boolean canDrawOverlays() {
        return hasOverlayPermission();
    }

    public boolean canWriteSettings() {
        return hasWriteSettingsPermission();
    }

    public boolean areStoragePermissionsGranted() {
        return hasAllFilesAccessPermission();
    }

    private void logPermissionSummary(PermissionCheckResult result) {
        Log.d(TAG, "=== PERMISSION CHECK SUMMARY ===");
        Log.d(TAG, "Device Admin Active: " + result.isDeviceAdminActive);
        Log.d(TAG, "Default Launcher: " + result.isDefaultLauncher);
        Log.d(TAG, "Overlay Permission: " + result.hasOverlayPermission);
        Log.d(TAG, "Write Settings Permission: " + result.hasWriteSettingsPermission);
        Log.d(TAG, "All Files Access: " + result.hasAllFilesAccess);
        Log.d(TAG, "Usage Stats Access: " + result.hasUsageStatsPermission);
        Log.d(TAG, "Accessibility Service: " + result.hasAccessibilityService);
        Log.d(TAG, "Battery Exemption: " + result.hasBatteryOptimizationExemption);
        Log.d(TAG, "Total Missing: " + result.getTotalMissingPermissions());
        Log.d(TAG, "=== END PERMISSION SUMMARY ===");
    }

    public static class PermissionCheckResult {
        public List<String> missingBasicPermissions = new ArrayList<>();
        public List<String> missingBluetoothPermissions = new ArrayList<>();
        public List<String> missingStoragePermissions = new ArrayList<>();
        public List<String> missingMediaPermissions = new ArrayList<>();
        public List<String> missingLauncherPermissions = new ArrayList<>();
        public List<String> missingForegroundServicePermissions = new ArrayList<>();

        public boolean isDeviceAdminActive = false;
        public boolean hasOverlayPermission = false;
        public boolean hasWriteSettingsPermission = false;
        public boolean hasAllFilesAccess = false;
        public boolean isDefaultLauncher = false;
        public boolean hasAccessibilityService = false;
        public boolean hasBatteryOptimizationExemption = false;
        public boolean hasUsageStatsPermission = false;

        public boolean hasAllRuntimePermissions() {
            return missingBasicPermissions.isEmpty() &&
                    missingBluetoothPermissions.isEmpty() &&
                    missingStoragePermissions.isEmpty() &&
                    missingMediaPermissions.isEmpty() &&
                    missingLauncherPermissions.isEmpty() &&
                    missingForegroundServicePermissions.isEmpty();
        }

        public boolean hasAllSpecialPermissions() {
            return isDeviceAdminActive &&
                    hasOverlayPermission &&
                    hasWriteSettingsPermission &&
                    hasAllFilesAccess &&
                    isDefaultLauncher &&
                    hasAccessibilityService &&
                    hasBatteryOptimizationExemption &&
                    hasUsageStatsPermission;
        }

        public boolean hasAllPermissions() {
            return hasAllRuntimePermissions() && hasAllSpecialPermissions();
        }

        public int getTotalMissingPermissions() {
            int count = missingBasicPermissions.size() +
                    missingBluetoothPermissions.size() +
                    missingStoragePermissions.size() +
                    missingMediaPermissions.size() +
                    missingLauncherPermissions.size() +
                    missingForegroundServicePermissions.size();

            if (!isDeviceAdminActive) count++;
            if (!hasOverlayPermission) count++;
            if (!hasWriteSettingsPermission) count++;
            if (!hasAllFilesAccess) count++;
            if (!isDefaultLauncher) count++;
            if (!hasAccessibilityService) count++;
            if (!hasBatteryOptimizationExemption) count++;
            if (!hasUsageStatsPermission) count++;

            return count;
        }
    }

    /**
     * Requests all missing runtime permissions (Bluetooth, Notifications, Media/Storage, Phone).
     */
    public void requestMissingRuntimePermissions(Activity activity, int requestCode) {
        if (activity == null || activity.isFinishing()) return;
        String[] missing = getAllMissingRuntimePermissions(checkAllPermissions());
        if (missing.length > 0) {
            ActivityCompat.requestPermissions(activity, missing, requestCode);
        }
    }

    /**
     * Displays a guided Material 3 checklist for every missing runtime & special permission.
     * Never fires ActivityCompat.requestPermissions() concurrently with the dialog; refreshes
     * once on resume after the user returns from a Settings/Role screen.
     */
    public void showGuidedPermissionWizard(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (activeWizardDialog != null && activeWizardDialog.isShowing()) {
            activeWizardDialog.dismiss();
        }

        PermissionCheckResult status = checkFullPermissions();
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        if (!status.hasAllRuntimePermissions()) {
            int missingCount = getAllMissingRuntimePermissions(status).length;
            labels.add("○ Basic, Bluetooth & Notifications (" + missingCount + ")");
            actions.add(() -> requestMissingRuntimePermissions(activity, REQUEST_CODE_RUNTIME_PERMISSIONS));
        }
        if (!status.isDefaultLauncher) {
            labels.add("○ Default Home Launcher (Lock Home button)");
            actions.add(() -> launchSafely(activity, PermissionUtils.createDefaultLauncherIntent(activity), REQUEST_CODE_DEFAULT_LAUNCHER));
        }
        if (!status.isDeviceAdminActive) {
            labels.add("○ Device Administrator (Lock screen & policies)");
            actions.add(() -> launchDeviceAdminSettings(activity));
        }
        if (!status.hasOverlayPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            labels.add("○ Display Over Other Apps (Kiosk overlay)");
            actions.add(() -> launchSafely(activity, new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + activity.getPackageName())), -1));
        }
        if (!status.hasAllFilesAccess && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            labels.add("○ All Files Access (Database & wallpapers)");
            actions.add(() -> launchSafely(activity, StoragePermissionHelper.createAllFilesAccessIntent(activity), -1));
        }
        if (!status.hasUsageStatsPermission) {
            labels.add("○ Usage Access (Kiosk foreground watchdog)");
            actions.add(() -> launchSafely(activity, PermissionUtils.createUsageStatsIntent(activity), -1));
        }
        if (!status.hasAccessibilityService) {
            labels.add("○ Accessibility Lock Protector (Power menu & QS guard)");
            actions.add(() -> launchSafely(activity, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), -1));
        }
        if (!status.hasWriteSettingsPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            labels.add("○ Modify System Settings");
            actions.add(() -> launchSafely(activity, new Intent(
                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:" + activity.getPackageName())), -1));
        }
        if (!status.hasBatteryOptimizationExemption && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            labels.add("○ Unrestricted Battery (Keep watchdog alive)");
            actions.add(() -> launchBatteryOptimizationSettings(activity));
        }

        if (labels.isEmpty()) {
            Toast.makeText(activity, "All required permissions are granted!", Toast.LENGTH_SHORT).show();
            return;
        }

        activeWizardDialog = new MaterialAlertDialogBuilder(activity)
                .setTitle("Permissions Setup (" + labels.size() + " remaining)")
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    scheduleOneShotRefreshOnResume(activity);
                    actions.get(which).run();
                })
                .setPositiveButton("Grant Next", (dialog, which) -> {
                    scheduleOneShotRefreshOnResume(activity);
                    actions.get(0).run();
                })
                .setNegativeButton("Later", null)
                .show();
    }

    private void scheduleOneShotRefreshOnResume(Activity activity) {
        if (!(activity instanceof LifecycleOwner)) {
            return;
        }
        LifecycleOwner owner = (LifecycleOwner) activity;
        owner.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            private boolean leftResume = false;

            @Override
            public void onPause(@NonNull LifecycleOwner source) {
                leftResume = true;
            }

            @Override
            public void onResume(@NonNull LifecycleOwner source) {
                if (!leftResume) {
                    return;
                }
                source.getLifecycle().removeObserver(this);
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    PermissionCheckResult updated = checkFullPermissions();
                    if (!updated.hasAllPermissions()) {
                        new Handler(Looper.getMainLooper()).post(() -> showGuidedPermissionWizard(activity));
                    } else {
                        Toast.makeText(activity, "All required permissions are granted!", Toast.LENGTH_SHORT).show();
                    }
                }
            }

            @Override
            public void onDestroy(@NonNull LifecycleOwner source) {
                source.getLifecycle().removeObserver(this);
            }
        });
    }

    private void launchDeviceAdminSettings(Activity activity) {
        try {
            if (devicePolicyManager != null && devicePolicyManager.isDeviceOwnerApp(activity.getPackageName())) {
                Toast.makeText(activity, "Already device owner - admin active", Toast.LENGTH_SHORT).show();
                return;
            }
            OverlayService.stopOverlayService(activity);
            Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, deviceAdminComponent);
            i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Required for kiosk lock screen protection.");
            activity.startActivity(i);
        } catch (Exception e) {
            Log.e(TAG, "Error opening device admin screen", e);
            openAppDetailsFallback(activity);
        }
    }

    private void launchBatteryOptimizationSettings(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                activity.startActivity(new Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + activity.getPackageName())));
            } catch (Exception e) {
                try {
                    activity.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                } catch (Exception ex) {
                    openAppDetailsFallback(activity);
                }
            }
        }
    }

    private void launchSafely(Activity activity, Intent intent, int requestCode) {
        try {
            if (requestCode >= 0) {
                activity.startActivityForResult(intent, requestCode);
            } else {
                activity.startActivity(intent);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error opening permission settings", e);
            openAppDetailsFallback(activity);
        }
    }

    private void openAppDetailsFallback(Activity activity) {
        try {
            activity.startActivity(new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + activity.getPackageName())));
        } catch (Exception e) {
            Log.e(TAG, "Error opening app details fallback", e);
        }
    }
}
