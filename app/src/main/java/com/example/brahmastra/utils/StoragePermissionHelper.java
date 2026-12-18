package com.example.brahmastra.utils;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import android.util.Log;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

/**
 * Helper class for managing storage permissions across different Android versions
 */
public class StoragePermissionHelper {
    
    private static final String TAG = "StoragePermissionHelper";
    public static final int PERMISSION_REQUEST_CODE = 1001;
    public static final int MANAGE_STORAGE_REQUEST_CODE = 1002;
    
    /**
     * Check if the app has storage permission
     */
    public static boolean hasStoragePermission(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android 13+ (API 33+) - Check for READ_MEDIA_IMAGES
            boolean hasImages = ContextCompat.checkSelfPermission(context,
                    Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED;
            Log.d(TAG, "Android 13+ READ_MEDIA_IMAGES permission: " + hasImages);
            return hasImages;
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11-12 (API 30-32) - Check both external storage and manage storage
            boolean hasReadExternal = ContextCompat.checkSelfPermission(context,
                    Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
            boolean hasManageStorage = Environment.isExternalStorageManager();
            Log.d(TAG, "Android 11-12 READ_EXTERNAL_STORAGE: " + hasReadExternal + ", MANAGE_EXTERNAL_STORAGE: " + hasManageStorage);
            return hasReadExternal || hasManageStorage;
        } else {
            // Android 10 and below (API 29-) - Check READ_EXTERNAL_STORAGE
            boolean hasPermission = ContextCompat.checkSelfPermission(context,
                    Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
            Log.d(TAG, "Android 10- READ_EXTERNAL_STORAGE permission: " + hasPermission);
            return hasPermission;
        }
    }
    
    /**
     * Request storage permissions based on Android version
     */
    public static void requestStoragePermission(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android 13+ (API 33+) - Request READ_MEDIA_IMAGES
            String[] permissions = {
                Manifest.permission.READ_MEDIA_IMAGES
            };
            ActivityCompat.requestPermissions(activity, permissions, PERMISSION_REQUEST_CODE);
            Log.d(TAG, "Requesting READ_MEDIA_IMAGES permission for Android 13+");
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11+ (API 30+) - Try to request MANAGE_EXTERNAL_STORAGE
            try {
                Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                intent.setData(Uri.parse("package:" + activity.getPackageName()));
                activity.startActivityForResult(intent, MANAGE_STORAGE_REQUEST_CODE);
                Log.d(TAG, "Requesting MANAGE_EXTERNAL_STORAGE permission for Android 11+");
            } catch (Exception e) {
                Log.e(TAG, "Failed to open MANAGE_EXTERNAL_STORAGE settings", e);
                // Fallback to normal READ_EXTERNAL_STORAGE
                String[] permissions = {Manifest.permission.READ_EXTERNAL_STORAGE};
                ActivityCompat.requestPermissions(activity, permissions, PERMISSION_REQUEST_CODE);
            }
        } else {
            // Android 10 and below - Request READ_EXTERNAL_STORAGE
            String[] permissions = {
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            };
            ActivityCompat.requestPermissions(activity, permissions, PERMISSION_REQUEST_CODE);
            Log.d(TAG, "Requesting storage permissions for Android 10-");
        }
    }
    
    /**
     * Check if permission should be requested (not permanently denied)
     */
    public static boolean shouldRequestPermission(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ActivityCompat.shouldShowRequestPermissionRationale(activity,
                    Manifest.permission.READ_MEDIA_IMAGES);
        } else {
            return ActivityCompat.shouldShowRequestPermissionRationale(activity,
                    Manifest.permission.READ_EXTERNAL_STORAGE);
        }
    }
    
    /**
     * Open app settings for manual permission grant
     */
    public static void openAppSettings(Context context) {
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + context.getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            Log.d(TAG, "Opening app settings for manual permission grant");
        } catch (Exception e) {
            Log.e(TAG, "Failed to open app settings", e);
        }
    }
    
    /**
     * Get permission explanation message based on Android version
     */
    public static String getPermissionExplanation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return "This app needs permission to access your photos and images to display custom wallpapers from your Downloads folder.";
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return "This app needs permission to access your files to display custom wallpapers from your Downloads folder.";
        } else {
            return "This app needs storage permission to display custom wallpapers from your Downloads folder.";
        }
    }
}
