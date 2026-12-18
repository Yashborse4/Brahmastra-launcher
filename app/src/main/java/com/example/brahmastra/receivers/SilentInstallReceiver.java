package com.example.brahmastra.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.util.Log;
import android.widget.Toast;

import com.example.brahmastra.managers.SilentUpdateManager;

/**
 * Broadcast receiver for handling silent APK installation status
 */
public class SilentInstallReceiver extends BroadcastReceiver {
    
    private static final String TAG = "SilentInstallReceiver";
    
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999);
        String packageName = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME);
        
        Log.d(TAG, "Installation status received: " + status + " for package: " + packageName);
        
        switch (status) {
            case PackageInstaller.STATUS_PENDING_USER_ACTION:
                Log.i(TAG, "Installation pending user action");
                handlePendingUserAction(context, intent);
                break;
                
            case PackageInstaller.STATUS_SUCCESS:
                Log.i(TAG, "Installation successful for: " + packageName);
                handleInstallationSuccess(context, packageName);
                break;
                
            case PackageInstaller.STATUS_FAILURE:
            case PackageInstaller.STATUS_FAILURE_ABORTED:
            case PackageInstaller.STATUS_FAILURE_BLOCKED:
            case PackageInstaller.STATUS_FAILURE_CONFLICT:
            case PackageInstaller.STATUS_FAILURE_INCOMPATIBLE:
            case PackageInstaller.STATUS_FAILURE_INVALID:
            case PackageInstaller.STATUS_FAILURE_STORAGE:
                String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                Log.e(TAG, "Installation failed: " + message + " (status: " + status + ")");
                handleInstallationFailure(context, packageName, status, message);
                break;
                
            default:
                Log.w(TAG, "Unknown installation status: " + status);
                break;
        }
    }
    
    private void handlePendingUserAction(Context context, Intent intent) {
        // This should not happen with USER_ACTION_NOT_REQUIRED, but handle it
        Intent confirmIntent = intent.getParcelableExtra(Intent.EXTRA_INTENT);
        if (confirmIntent != null) {
            Log.w(TAG, "User action required despite USER_ACTION_NOT_REQUIRED setting");
            Toast.makeText(context, "Installation requires user confirmation", Toast.LENGTH_LONG).show();
            
            // Try to start the confirmation intent
            try {
                confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(confirmIntent);
            } catch (Exception e) {
                Log.e(TAG, "Could not start user action intent", e);
            }
        }
    }
    
    private void handleInstallationSuccess(Context context, String packageName) {
        Toast.makeText(context, "App updated successfully", Toast.LENGTH_SHORT).show();
        
        // If this is our own app being updated, we might want to restart
        if (context.getPackageName().equals(packageName)) {
            Log.i(TAG, "Own app updated successfully - considering restart");
            
            // Post a delayed restart
            android.os.Handler handler = new android.os.Handler(context.getMainLooper());
            handler.postDelayed(() -> {
                try {
                    // Restart the app
                    Intent restartIntent = context.getPackageManager()
                            .getLaunchIntentForPackage(context.getPackageName());
                    if (restartIntent != null) {
                        restartIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        context.startActivity(restartIntent);
                        
                        // Fix crash #7: Kill process on background thread to avoid DeadObjectException
                        new Thread(() -> {
                            try {
                                Thread.sleep(500);
                                System.exit(0);
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                            }
                        }).start();
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error restarting app after update", e);
                }
            }, 2000); // 2 second delay
        }
    }
    
    private void handleInstallationFailure(Context context, String packageName, int status, String message) {
        String errorMessage = getInstallationErrorMessage(status, message);
        Toast.makeText(context, "Installation failed: " + errorMessage, Toast.LENGTH_LONG).show();
        
        // Log detailed failure information
        Log.e(TAG, "Installation failure details:");
        Log.e(TAG, "  Package: " + packageName);
        Log.e(TAG, "  Status: " + status + " (" + getStatusName(status) + ")");
        Log.e(TAG, "  Message: " + message);
    }
    
    private String getInstallationErrorMessage(int status, String message) {
        switch (status) {
            case PackageInstaller.STATUS_FAILURE_ABORTED:
                return "Installation was aborted";
            case PackageInstaller.STATUS_FAILURE_BLOCKED:
                return "Installation was blocked";
            case PackageInstaller.STATUS_FAILURE_CONFLICT:
                return "Installation conflicts with existing app";
            case PackageInstaller.STATUS_FAILURE_INCOMPATIBLE:
                return "APK is incompatible with this device";
            case PackageInstaller.STATUS_FAILURE_INVALID:
                return "APK is invalid or corrupted";
            case PackageInstaller.STATUS_FAILURE_STORAGE:
                return "Insufficient storage space";
            case PackageInstaller.STATUS_FAILURE:
            default:
                return message != null ? message : "Unknown error";
        }
    }
    
    private String getStatusName(int status) {
        switch (status) {
            case PackageInstaller.STATUS_PENDING_USER_ACTION:
                return "PENDING_USER_ACTION";
            case PackageInstaller.STATUS_SUCCESS:
                return "SUCCESS";
            case PackageInstaller.STATUS_FAILURE:
                return "FAILURE";
            case PackageInstaller.STATUS_FAILURE_ABORTED:
                return "FAILURE_ABORTED";
            case PackageInstaller.STATUS_FAILURE_BLOCKED:
                return "FAILURE_BLOCKED";
            case PackageInstaller.STATUS_FAILURE_CONFLICT:
                return "FAILURE_CONFLICT";
            case PackageInstaller.STATUS_FAILURE_INCOMPATIBLE:
                return "FAILURE_INCOMPATIBLE";
            case PackageInstaller.STATUS_FAILURE_INVALID:
                return "FAILURE_INVALID";
            case PackageInstaller.STATUS_FAILURE_STORAGE:
                return "FAILURE_STORAGE";
            default:
                return "UNKNOWN(" + status + ")";
        }
    }
}