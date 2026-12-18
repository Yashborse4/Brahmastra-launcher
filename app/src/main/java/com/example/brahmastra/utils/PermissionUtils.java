package com.example.brahmastra.utils;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.util.Log;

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
                // For Android 10 and below, assume we have access if external storage is available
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
                // For Android versions below Marshmallow, this permission is granted by default
                return true;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking overlay permission", e);
            return false;
        }
    }
    
    /**
     * Check if the app is currently set as the default launcher
     */
    public static boolean isDefaultLauncher(Context context) {
        try {
            // This is a complex check and not always reliable
            // For simplicity, we'll return true for now since it's hard to detect reliably
            // In a real implementation, you might want to use more sophisticated detection
            return false; // Always show the launcher setting step
        } catch (Exception e) {
            Log.e(TAG, "Error checking default launcher status", e);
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
        summary.append("Default Launcher: ").append(isDefaultLauncher(context) ? "✓" : "?").append("\n");
        return summary.toString();
    }
    
    /**
     * Check if all critical permissions are granted
     */
    public static boolean areAllCriticalPermissionsGranted(Context context, ComponentName adminReceiver) {
        return isDeviceAdminEnabled(context, adminReceiver) 
            && hasAllFilesAccess() 
            && hasOverlayPermission(context);
    }
}
