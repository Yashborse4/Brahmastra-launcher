package com.example.brahmastra.managers;

import android.Manifest;
import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.app.role.RoleManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.core.content.ContextCompat;

import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;
import com.example.brahmastra.utils.PermissionUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Comprehensive Permission Manager for Brahmastra Launcher
 * Handles all admin permissions, system permissions, and special permissions
 */
public class PermissionManager {
    
    private static final String TAG = "PermissionManager";
    
    // Permission categories
    public static class PermissionCategory {
        public static final String BASIC_RUNTIME = "basic_runtime";
        public static final String STORAGE = "storage";
        public static final String ADMIN = "admin";
        public static final String LAUNCHER = "launcher";
        public static final String KIOSK = "kiosk";
        public static final String SYSTEM = "system";
    }
    
    // All required permissions categorized
    private static final String[] BASIC_RUNTIME_PERMISSIONS = {
            Manifest.permission.ACCESS_NETWORK_STATE,
            Manifest.permission.CHANGE_WIFI_STATE,
            Manifest.permission.CHANGE_NETWORK_STATE,
            Manifest.permission.ACCESS_WIFI_STATE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.RECEIVE_BOOT_COMPLETED,
            Manifest.permission.FOREGROUND_SERVICE,
            Manifest.permission.WAKE_LOCK,
            Manifest.permission.REORDER_TASKS,
            Manifest.permission.GET_TASKS,
            Manifest.permission.SET_WALLPAPER,
            Manifest.permission.SET_WALLPAPER_HINTS,
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
    };
    
    private static final String[] BLUETOOTH_PERMISSIONS_OLD = {
            Manifest.permission.BLUETOOTH,
            Manifest.permission.BLUETOOTH_ADMIN
    };
    
    private static final String[] BLUETOOTH_PERMISSIONS_NEW = {
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE
    };
    
    private static final String[] STORAGE_PERMISSIONS_11_PLUS = {
            Manifest.permission.MANAGE_EXTERNAL_STORAGE
    };
    
    private static final String[] MEDIA_PERMISSIONS_13_PLUS = {
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.POST_NOTIFICATIONS
    };
    
    private static final String[] LAUNCHER_SPECIFIC_PERMISSIONS = {
            Manifest.permission.QUERY_ALL_PACKAGES,
            Manifest.permission.REQUEST_INSTALL_PACKAGES
    };
    
    // Admin permissions (these are declared in manifest but checked differently)
    private static final String[] ADMIN_MANIFEST_PERMISSIONS = {
            "android.permission.BIND_DEVICE_ADMIN",
            "android.permission.MANAGE_DEVICE_ADMINS",
            "android.permission.LOCK_TASK",
            "android.permission.START_ACTIVITIES_FROM_BACKGROUND",
            "android.permission.STOP_APP_SWITCHES"
    };
    
    // System permissions that require special handling
    private static final String[] SYSTEM_PERMISSIONS = {
            Manifest.permission.SYSTEM_ALERT_WINDOW,
            Manifest.permission.WRITE_SETTINGS,
            Manifest.permission.DISABLE_KEYGUARD
    };
    
    // Foreground service permissions for Android 13+
    private static final String[] FOREGROUND_SERVICE_PERMISSIONS = {
            "android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE",
            "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
            "android.permission.FOREGROUND_SERVICE_SPECIAL_USE"
    };
    
    private final Context context;
    private final DevicePolicyManager devicePolicyManager;
    private final ComponentName deviceAdminComponent;
    private PermissionCallback permissionCallback;
    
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
     * Check all permissions and return missing ones
     */
    public PermissionCheckResult checkAllPermissions() {
        PermissionCheckResult result = new PermissionCheckResult();
        
        // Check basic runtime permissions
        result.missingBasicPermissions = checkPermissions(BASIC_RUNTIME_PERMISSIONS);
        
        // Check Bluetooth permissions based on Android version
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            result.missingBluetoothPermissions = checkPermissions(BLUETOOTH_PERMISSIONS_NEW);
        } else {
            result.missingBluetoothPermissions = checkPermissions(BLUETOOTH_PERMISSIONS_OLD);
        }
        
        // Check Android 11+ storage permissions
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            result.missingStoragePermissions = checkPermissions(STORAGE_PERMISSIONS_11_PLUS);
        }
        
        // Check Android 13+ media and notification permissions
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            result.missingMediaPermissions = checkPermissions(MEDIA_PERMISSIONS_13_PLUS);
            result.missingForegroundServicePermissions = checkPermissions(FOREGROUND_SERVICE_PERMISSIONS);
        }
        
        // Check launcher-specific permissions
        result.missingLauncherPermissions = checkPermissions(LAUNCHER_SPECIFIC_PERMISSIONS);
        
        // Check admin permissions (device admin status)
        result.isDeviceAdminActive = isDeviceAdminActive();
        
        // Check special system permissions
        result.hasOverlayPermission = hasOverlayPermission();
        result.hasWriteSettingsPermission = hasWriteSettingsPermission();
        result.hasAllFilesAccess = hasAllFilesAccessPermission();
        result.isDefaultLauncher = isDefaultLauncher();
        
        // Log summary
        logPermissionSummary(result);
        
        return result;
    }
    
    /**
     * Check if specific permissions are granted
     */
    private List<String> checkPermissions(String[] permissions) {
        List<String> missing = new ArrayList<>();
        
        for (String permission : permissions) {
            try {
                if (ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED) {
                    missing.add(permission);
                }
            } catch (Exception e) {
                Log.w(TAG, "Error checking permission: " + permission, e);
                // Add to missing if we can't check it
                missing.add(permission);
            }
        }
        
        return missing;
    }
    
    /**
     * Check if device admin is active
     */
    public boolean isDeviceAdminActive() {
        try {
            return devicePolicyManager != null && devicePolicyManager.isAdminActive(deviceAdminComponent);
        } catch (Exception e) {
            Log.e(TAG, "Error checking device admin status", e);
            return false;
        }
    }
    
    /**
     * Check if overlay permission is granted
     */
    public boolean hasOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return Settings.canDrawOverlays(context);
        }
        return true; // Not needed on older versions
    }
    
    /**
     * Check if write settings permission is granted
     */
    public boolean hasWriteSettingsPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return Settings.System.canWrite(context);
        }
        return true; // Not needed on older versions
    }
    
    /**
     * Check if all files access permission is granted
     */
    public boolean hasAllFilesAccessPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return PermissionUtils.hasAllFilesAccess();
        }
        return true; // Not needed on older versions
    }
    
    /**
     * Check if app is set as default launcher
     */
    public boolean isDefaultLauncher() {
        try {
            final Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_HOME);
            
            final PackageManager pm = context.getPackageManager();
            final ComponentName resolveInfo = intent.resolveActivity(pm);
            
            if (resolveInfo != null) {
                return context.getPackageName().equals(resolveInfo.getPackageName());
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking default launcher status", e);
        }
        return false;
    }
    
    /**
     * Request device admin activation
     */
    public void requestDeviceAdmin(ActivityResultLauncher<Intent> launcher) {
        try {
            // ✅ Fix #5: Check if already device owner
            if (devicePolicyManager.isDeviceOwnerApp(context.getPackageName())) {
                Log.i(TAG, "Already device-owner – skipping admin dialog");
                // Notify callback that admin is already enabled
                return;
            }
            
            // ✅ Fix #4: Stop overlays before admin request
            com.example.brahmastra.services.OverlayService.stopOverlayService(context);
            
            Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, deviceAdminComponent);
            // ✅ Fix #3: Use DevicePolicyManager.EXTRA_ADD_EXPLANATION instead
            intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Grant administrator privileges to enable secure launcher functionality, " +
                    "device locking, kiosk mode, and enhanced security features.");
            launcher.launch(intent);
        } catch (Exception e) {
            Log.e(TAG, "Error requesting device admin", e);
            Toast.makeText(context, "Failed to request device admin", Toast.LENGTH_LONG).show();
        }
    }
    
    /**
     * Request default launcher role
     */
    public void requestDefaultLauncher(ActivityResultLauncher<Intent> launcher) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                RoleManager roleManager = (RoleManager) context.getSystemService(Context.ROLE_SERVICE);
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    Intent roleRequestIntent = roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME);
                    // ✅ Fix #6: Post RoleManager intent to next frame to ensure activity is resumed
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                            launcher.launch(roleRequestIntent));
                    return;
                }
            }
            
            // Fallback to home settings
            Intent intent = new Intent(Settings.ACTION_HOME_SETTINGS);
            if (intent.resolveActivity(context.getPackageManager()) != null) {
                launcher.launch(intent);
            } else {
                // Last resort - home chooser
                Intent chooserIntent = Intent.createChooser(
                        new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                        "Select Home App"
                );
                launcher.launch(chooserIntent);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error requesting default launcher", e);
            Toast.makeText(context, "Failed to request default launcher", Toast.LENGTH_LONG).show();
        }
    }
    
    /**
     * Request overlay permission
     */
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
    
    /**
     * Request write settings permission
     */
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
    
    /**
     * Request all files access permission
     */
    public void requestAllFilesAccess(ActivityResultLauncher<Intent> launcher) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                intent.setData(Uri.parse("package:" + context.getPackageName()));
                launcher.launch(intent);
            } catch (Exception e) {
                try {
                    // Fallback
                    Intent fallbackIntent = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
                    launcher.launch(fallbackIntent);
                } catch (Exception ex) {
                    Log.e(TAG, "Error requesting all files access", ex);
                    Toast.makeText(context, "Failed to request all files access", Toast.LENGTH_LONG).show();
                }
            }
        }
    }
    
    /**
     * Get all missing runtime permissions as a single array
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
     * Request runtime permissions using the activity
     */
    public void requestRuntimePermissions(Activity activity) {
        Log.d(TAG, "Requesting runtime permissions via activity");
        // This would typically request permissions using ActivityCompat.requestPermissions
        // For now, we'll just log a placeholder
        if (permissionCallback != null) {
            permissionCallback.onPermissionsGranted(new ArrayList<>());
        }
    }
    
    /**
     * Request special permissions using the activity
     */
    public void requestSpecialPermissions(Activity activity) {
        Log.d(TAG, "Requesting special permissions via activity");
        // This would typically handle special permissions like overlay, write settings, etc.
        // For now, we'll just log a placeholder
        if (permissionCallback != null) {
            permissionCallback.onSpecialPermissionGranted("placeholder");
        }
    }
    
    /**
     * Check if overlay permission can be drawn
     */
    public boolean canDrawOverlays() {
        return hasOverlayPermission();
    }
    
    /**
     * Check if write settings permission is available
     */
    public boolean canWriteSettings() {
        return hasWriteSettingsPermission();
    }
    
    /**
     * Check if storage permissions are granted
     */
    public boolean areStoragePermissionsGranted() {
        return hasAllFilesAccessPermission();
    }
    
    /**
     * Log permission summary
     */
    private void logPermissionSummary(PermissionCheckResult result) {
        Log.d(TAG, "=== PERMISSION CHECK SUMMARY ===");
        Log.d(TAG, "Device Admin Active: " + result.isDeviceAdminActive);
        Log.d(TAG, "Default Launcher: " + result.isDefaultLauncher);
        Log.d(TAG, "Overlay Permission: " + result.hasOverlayPermission);
        Log.d(TAG, "Write Settings Permission: " + result.hasWriteSettingsPermission);
        Log.d(TAG, "All Files Access: " + result.hasAllFilesAccess);
        
        Log.d(TAG, "Missing Basic Permissions: " + result.missingBasicPermissions.size());
        Log.d(TAG, "Missing Bluetooth Permissions: " + result.missingBluetoothPermissions.size());
        Log.d(TAG, "Missing Storage Permissions: " + result.missingStoragePermissions.size());
        Log.d(TAG, "Missing Media Permissions: " + result.missingMediaPermissions.size());
        Log.d(TAG, "Missing Launcher Permissions: " + result.missingLauncherPermissions.size());
        Log.d(TAG, "Missing Foreground Service Permissions: " + result.missingForegroundServicePermissions.size());
        
        int totalMissing = result.missingBasicPermissions.size() + 
                          result.missingBluetoothPermissions.size() + 
                          result.missingStoragePermissions.size() + 
                          result.missingMediaPermissions.size() + 
                          result.missingLauncherPermissions.size() +
                          result.missingForegroundServicePermissions.size();
        
        Log.d(TAG, "Total Missing Runtime Permissions: " + totalMissing);
        Log.d(TAG, "=== END PERMISSION SUMMARY ===");
    }
    
    /**
     * Result class for permission check
     */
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
                   hasBatteryOptimizationExemption;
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
            
            // Add special permissions
            if (!isDeviceAdminActive) count++;
            if (!hasOverlayPermission) count++;
            if (!hasWriteSettingsPermission) count++;
            if (!hasAllFilesAccess) count++;
            if (!isDefaultLauncher) count++;
            if (!hasAccessibilityService) count++;
            if (!hasBatteryOptimizationExemption) count++;
            
            return count;
        }
    }

    /**
     * Checks all runtime + special permissions including Accessibility and Battery Optimization.
     */
    public PermissionCheckResult checkFullPermissions() {
        PermissionCheckResult result = checkAllPermissions();
        result.hasAccessibilityService = com.example.brahmastra.services.LockScreenProtectorService.isServiceEnabled(context);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            android.os.PowerManager pm = (android.os.PowerManager) context.getSystemService(Context.POWER_SERVICE);
            result.hasBatteryOptimizationExemption = pm != null && pm.isIgnoringBatteryOptimizations(context.getPackageName());
        } else {
            result.hasBatteryOptimizationExemption = true;
        }
        return result;
    }

    /**
     * Requests all missing runtime permissions (Bluetooth, Notifications, Media/Storage, Phone).
     */
    public void requestMissingRuntimePermissions(Activity activity, int requestCode) {
        if (activity == null) return;
        List<String> toRequest = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            addIfMissing(toRequest, Manifest.permission.BLUETOOTH_CONNECT);
            addIfMissing(toRequest, Manifest.permission.BLUETOOTH_SCAN);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            addIfMissing(toRequest, Manifest.permission.POST_NOTIFICATIONS);
            addIfMissing(toRequest, Manifest.permission.READ_MEDIA_IMAGES);
        } else {
            addIfMissing(toRequest, Manifest.permission.READ_EXTERNAL_STORAGE);
        }
        addIfMissing(toRequest, Manifest.permission.READ_PHONE_STATE);
        if (!toRequest.isEmpty()) {
            androidx.core.app.ActivityCompat.requestPermissions(
                    activity, toRequest.toArray(new String[0]), requestCode);
        }
    }

    private void addIfMissing(List<String> list, String permission) {
        if (ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED) {
            list.add(permission);
        }
    }

    /**
     * Displays a guided Material 3 checklist for every missing runtime & special permission,
     * redirecting directly to the exact Android Settings screen when tapped.
     */
    public void showGuidedPermissionWizard(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        requestMissingRuntimePermissions(activity, 9050);

        PermissionCheckResult status = checkFullPermissions();
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        if (!status.isDeviceAdminActive) {
            labels.add("Device Administrator (Required to lock screen)");
            actions.add(() -> {
                Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
                i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, deviceAdminComponent);
                i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Required for kiosk lock screen protection.");
                activity.startActivity(i);
            });
        }
        if (!status.hasAccessibilityService) {
            labels.add("Accessibility Lock Protector (Power menu & QS guard)");
            actions.add(() -> activity.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        }
        if (!status.hasOverlayPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            labels.add("Display Over Other Apps (Kiosk overlay)");
            actions.add(() -> activity.startActivity(new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + activity.getPackageName()))));
        }
        if (!status.hasWriteSettingsPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            labels.add("Modify System Settings");
            actions.add(() -> activity.startActivity(new Intent(
                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:" + activity.getPackageName()))));
        }
        if (!status.hasAllFilesAccess && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            labels.add("All Files Access (Database & wallpaper storage)");
            actions.add(() -> activity.startActivity(new Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + activity.getPackageName()))));
        }
        if (!status.isDefaultLauncher) {
            labels.add("Default Home Launcher");
            actions.add(() -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    RoleManager rm = (RoleManager) activity.getSystemService(Context.ROLE_SERVICE);
                    if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                        activity.startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), 9051);
                        return;
                    }
                }
                activity.startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
            });
        }
        if (!status.hasBatteryOptimizationExemption && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            labels.add("Unrestricted Battery (Keep watchdog alive)");
            actions.add(() -> activity.startActivity(new Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + activity.getPackageName()))));
        }

        if (labels.isEmpty()) {
            Toast.makeText(activity, "All required permissions are granted!", Toast.LENGTH_SHORT).show();
            return;
        }

        new com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
                .setTitle("Permissions Required (" + labels.size() + " remaining)")
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    try {
                        actions.get(which).run();
                    } catch (Exception e) {
                        Log.e(TAG, "Error opening permission settings", e);
                        activity.startActivity(new Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + activity.getPackageName())));
                    }
                })
                .setPositiveButton("Grant Next", (dialog, which) -> {
                    try {
                        actions.get(0).run();
                    } catch (Exception e) {
                        Log.e(TAG, "Error launching next permission", e);
                    }
                })
                .setNegativeButton("Later", null)
                .show();
    }
}