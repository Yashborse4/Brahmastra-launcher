package com.example.brahmastra.managers;

import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Manages silent APK updates for device-owner apps
 * Provides silent installation without user interaction
 */
public class SilentUpdateManager {
    
    private static final String TAG = "SilentUpdateManager";
    private static final String INSTALL_ACTION = "com.example.brahmastra.INSTALL_APK";
    
    private final Context context;
    private final PackageInstaller packageInstaller;
    private final DevicePolicyManager devicePolicyManager;
    
    public interface UpdateCallback {
        void onUpdateStarted();
        void onUpdateProgress(int progress);
        void onUpdateSuccess();
        void onUpdateFailed(String error);
        void onDeviceOwnerRequired();
    }
    
    public SilentUpdateManager(Context context) {
        this.context = context.getApplicationContext();
        this.packageInstaller = context.getPackageManager().getPackageInstaller();
        this.devicePolicyManager = BrahmastraDeviceAdminReceiver.getDevicePolicyManager(context);
    }
    
    /**
     * Install APK silently (device-owner only)
     */
    public void installApkSilently(String apkFilePath, UpdateCallback callback) {
        if (!isDeviceOwner()) {
            Log.w(TAG, "Silent APK installation requires device owner privileges");
            if (callback != null) {
                callback.onDeviceOwnerRequired();
            }
            return;
        }
        
        try {
            if (callback != null) {
                callback.onUpdateStarted();
            }
            
            // Create installation session with no user action required
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                    PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            
            // Fix crash #6: USER_ACTION_NOT_REQUIRED is API 31+ (not 30+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
                Log.d(TAG, "Set USER_ACTION_NOT_REQUIRED for silent installation (API 31+)");
            }
            
            // Create session
            int sessionId = packageInstaller.createSession(params);
            PackageInstaller.Session session = packageInstaller.openSession(sessionId);
            
            Log.d(TAG, "Created installation session: " + sessionId);
            
            // Stream APK data into session
            try (InputStream inputStream = new FileInputStream(apkFilePath);
                 OutputStream outputStream = session.openWrite("package", 0, -1)) {
                
                byte[] buffer = new byte[8192];
                int bytesRead;
                long totalBytes = 0;
                
                while ((bytesRead = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, bytesRead);
                    totalBytes += bytesRead;
                    
                    // Report progress (approximate)
                    if (callback != null) {
                        int progress = (int) ((totalBytes * 100) / new java.io.File(apkFilePath).length());
                        callback.onUpdateProgress(Math.min(progress, 90)); // Reserve 10% for installation
                    }
                }
                
                session.fsync(outputStream);
                Log.d(TAG, "APK data streamed successfully: " + totalBytes + " bytes");
                
            } catch (IOException e) {
                session.abandon();
                Log.e(TAG, "Error streaming APK data", e);
                if (callback != null) {
                    callback.onUpdateFailed("Failed to read APK file: " + e.getMessage());
                }
                return;
            }
            
            // Create install status receiver intent
            Intent installIntent = new Intent(INSTALL_ACTION);
            installIntent.setPackage(context.getPackageName());
            
            IntentSender statusReceiver = android.app.PendingIntent.getBroadcast(
                    context, sessionId, installIntent,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT | 
                    android.app.PendingIntent.FLAG_MUTABLE).getIntentSender();
            
            // Commit the session
            session.commit(statusReceiver);
            session.close();
            
            Log.i(TAG, "Installation session committed for silent update");
            
        } catch (Exception e) {
            Log.e(TAG, "Silent APK installation failed", e);
            if (callback != null) {
                callback.onUpdateFailed("Installation failed: " + e.getMessage());
            }
        }
    }
    
    /**
     * Install APK from URI (content:// or file://)
     */
    public void installApkFromUri(Uri apkUri, UpdateCallback callback) {
        if (!isDeviceOwner()) {
            Log.w(TAG, "Silent APK installation requires device owner privileges");
            if (callback != null) {
                callback.onDeviceOwnerRequired();
            }
            return;
        }
        
        try {
            if (callback != null) {
                callback.onUpdateStarted();
            }
            
            // Create installation session
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                    PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
            }
            
            int sessionId = packageInstaller.createSession(params);
            PackageInstaller.Session session = packageInstaller.openSession(sessionId);
            
            // Stream from URI
            try (InputStream inputStream = context.getContentResolver().openInputStream(apkUri);
                 OutputStream outputStream = session.openWrite("package", 0, -1)) {
                
                if (inputStream == null) {
                    throw new IOException("Cannot open APK URI: " + apkUri);
                }
                
                byte[] buffer = new byte[8192];
                int bytesRead;
                long totalBytes = 0;
                
                while ((bytesRead = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, bytesRead);
                    totalBytes += bytesRead;
                    
                    if (callback != null && totalBytes % (64 * 1024) == 0) { // Report every 64KB
                        callback.onUpdateProgress(50); // Approximate progress
                    }
                }
                
                session.fsync(outputStream);
                Log.d(TAG, "APK URI data streamed successfully: " + totalBytes + " bytes");
                
            } catch (IOException e) {
                session.abandon();
                Log.e(TAG, "Error streaming APK from URI", e);
                if (callback != null) {
                    callback.onUpdateFailed("Failed to read APK from URI: " + e.getMessage());
                }
                return;
            }
            
            // Create install status receiver intent
            Intent installIntent = new Intent(INSTALL_ACTION);
            installIntent.setPackage(context.getPackageName());
            
            IntentSender statusReceiver = android.app.PendingIntent.getBroadcast(
                    context, sessionId, installIntent,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT | 
                    android.app.PendingIntent.FLAG_MUTABLE).getIntentSender();
            
            // Commit session
            session.commit(statusReceiver);
            session.close();
            
            Log.i(TAG, "Installation session committed for URI-based update");
            
        } catch (Exception e) {
            Log.e(TAG, "Silent APK installation from URI failed", e);
            if (callback != null) {
                callback.onUpdateFailed("Installation failed: " + e.getMessage());
            }
        }
    }
    
    /**
     * Check if app is device owner
     */
    private boolean isDeviceOwner() {
        return devicePolicyManager != null && 
               devicePolicyManager.isDeviceOwnerApp(context.getPackageName());
    }
    
    /**
     * Get current app version info
     */
    public String getCurrentVersionInfo() {
        try {
            PackageManager pm = context.getPackageManager();
            android.content.pm.PackageInfo packageInfo = pm.getPackageInfo(context.getPackageName(), 0);
            return "v" + packageInfo.versionName + " (" + packageInfo.versionCode + ")";
        } catch (PackageManager.NameNotFoundException e) {
            Log.w(TAG, "Could not get version info", e);
            return "Unknown";
        }
    }
    
    /**
     * Check if device supports silent installation
     */
    public boolean isSilentInstallSupported() {
        return isDeviceOwner() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP;
    }
    
    /**
     * Get installation capabilities description
     */
    public String getInstallationCapabilities() {
        if (!isDeviceOwner()) {
            return "Device owner required for silent installation";
        }
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return "Full silent installation supported (API 31+)";
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            return "Limited silent installation supported (API 21+)";
        } else {
            return "Silent installation not supported";
        }
    }
    
    /**
     * Static helper to create update manager instance
     */
    public static SilentUpdateManager getInstance(Context context) {
        return new SilentUpdateManager(context);
    }
}