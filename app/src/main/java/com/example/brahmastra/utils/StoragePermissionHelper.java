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
 * Helper class for managing media and all-files storage permissions across Android versions.
 */
public class StoragePermissionHelper {

    private static final String TAG = "StoragePermissionHelper";
    public static final int PERMISSION_REQUEST_CODE = 1001;
    public static final int MANAGE_STORAGE_REQUEST_CODE = 1002;

    /**
     * Check if the app has media/image access (used for wallpapers & gallery access).
     */
    public static boolean hasMediaPermission(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(context,
                    Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
                    || Environment.isExternalStorageManager();
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()) {
            return true;
        }
        return ContextCompat.checkSelfPermission(context,
                Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Check if the app has full file access (needed for Downloads/App/*.db on Android 11+).
     */
    public static boolean hasAllFilesAccess(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }
        return ContextCompat.checkSelfPermission(context,
                Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Check if the app has the storage permission required for its current Android version.
     * On Android 11-12 (API 30-32), MANAGE_EXTERNAL_STORAGE is required (fixes prior OR bug).
     */
    public static boolean hasStoragePermission(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            boolean hasImages = ContextCompat.checkSelfPermission(context,
                    Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
                    || Environment.isExternalStorageManager();
            Log.d(TAG, "Android 13+ media/storage permission: " + hasImages);
            return hasImages;
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            boolean hasManageStorage = Environment.isExternalStorageManager();
            Log.d(TAG, "Android 11-12 MANAGE_EXTERNAL_STORAGE: " + hasManageStorage);
            return hasManageStorage;
        } else {
            boolean hasPermission = ContextCompat.checkSelfPermission(context,
                    Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
            Log.d(TAG, "Android 10- READ_EXTERNAL_STORAGE permission: " + hasPermission);
            return hasPermission;
        }
    }

    /**
     * Create an Intent to open the All Files Access settings screen (Android 11+).
     */
    public static Intent createAllFilesAccessIntent(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent appIntent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + context.getPackageName()));
            if (appIntent.resolveActivity(context.getPackageManager()) != null) {
                return appIntent;
            }
            return new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
        }
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + context.getPackageName()));
    }

    /**
     * Request media-only runtime permission (READ_MEDIA_IMAGES on API 33+, READ_EXTERNAL_STORAGE below).
     */
    public static void requestMediaPermission(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.requestPermissions(activity,
                    new String[]{Manifest.permission.READ_MEDIA_IMAGES},
                    PERMISSION_REQUEST_CODE);
        } else {
            ActivityCompat.requestPermissions(activity,
                    new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},
                    PERMISSION_REQUEST_CODE);
        }
    }

    /**
     * Request All Files Access via system Settings (Android 11+) or legacy storage permissions (Android 10-).
     */
    public static void requestAllFilesAccess(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                activity.startActivityForResult(createAllFilesAccessIntent(activity), MANAGE_STORAGE_REQUEST_CODE);
            } catch (Exception e) {
                Log.e(TAG, "Failed to open MANAGE_EXTERNAL_STORAGE settings", e);
                openAppSettings(activity);
            }
        } else {
            ActivityCompat.requestPermissions(activity,
                    new String[]{
                            Manifest.permission.READ_EXTERNAL_STORAGE,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                    },
                    PERMISSION_REQUEST_CODE);
        }
    }

    /**
     * Request storage permissions based on Android version.
     */
    public static void requestStoragePermission(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestMediaPermission(activity);
            Log.d(TAG, "Requesting READ_MEDIA_IMAGES permission for Android 13+");
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            requestAllFilesAccess(activity);
            Log.d(TAG, "Requesting MANAGE_EXTERNAL_STORAGE permission for Android 11-12");
        } else {
            requestAllFilesAccess(activity);
            Log.d(TAG, "Requesting storage permissions for Android 10-");
        }
    }

    /**
     * Check if runtime permission rationale should be shown (only applicable to runtime permissions).
     */
    public static boolean shouldRequestPermission(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ActivityCompat.shouldShowRequestPermissionRationale(activity,
                    Manifest.permission.READ_MEDIA_IMAGES);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // MANAGE_EXTERNAL_STORAGE is a Settings toggle, not a runtime permission
            return false;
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
            return "This app needs All Files Access to read database configurations and custom wallpapers from your Downloads folder.";
        } else {
            return "This app needs storage permission to access database files and custom wallpapers from your Downloads folder.";
        }
    }
}
