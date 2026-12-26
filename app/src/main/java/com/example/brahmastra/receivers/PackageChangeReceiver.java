package com.example.brahmastra.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.utils.IconCache;

/**
 * BroadcastReceiver that listens for package installation, removal, and update events
 * to keep the app launcher synchronized with system changes
 */
public class PackageChangeReceiver extends BroadcastReceiver {
    
    private static final String TAG = "PackageChangeReceiver";
    
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            Log.e(TAG, "Context or Intent is null in onReceive");
            return;
        }
        
        String action = intent.getAction();
        Uri data = intent.getData();
        
        if (action == null) {
            Log.w(TAG, "Action is null in intent");
            return;
        }
        
        Log.d(TAG, "Package change detected - Action: " + action);
        
        // Get package name from intent data
        String packageName = null;
        if (data != null) {
            packageName = data.getSchemeSpecificPart();
            Log.d(TAG, "Package name: " + packageName);
        }
        
        switch (action) {
            case Intent.ACTION_PACKAGE_ADDED:
                handlePackageAdded(context, packageName, intent);
                break;
                
            case Intent.ACTION_PACKAGE_REMOVED:
                handlePackageRemoved(context, packageName, intent);
                break;
                
            case Intent.ACTION_PACKAGE_REPLACED:
            case Intent.ACTION_PACKAGE_CHANGED:
                handlePackageUpdated(context, packageName, intent);
                break;
                
            case Intent.ACTION_PACKAGE_FULLY_REMOVED:
                handlePackageFullyRemoved(context, packageName, intent);
                break;
                
            case Intent.ACTION_PACKAGE_DATA_CLEARED:
                handlePackageDataCleared(context, packageName, intent);
                break;
                
            case Intent.ACTION_EXTERNAL_APPLICATIONS_AVAILABLE:
                handleExternalAppsAvailable(context, intent);
                break;
                
            case Intent.ACTION_EXTERNAL_APPLICATIONS_UNAVAILABLE:
                handleExternalAppsUnavailable(context, intent);
                break;
                
            default:
                Log.d(TAG, "Unhandled package action: " + action);
                break;
        }
    }
    
    /**
     * Handle package installation
     */
    private void handlePackageAdded(Context context, String packageName, Intent intent) {
        if (packageName == null) return;
        IconCache.removeIcon(packageName);
        
        boolean isReplacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false);
        
        Log.d(TAG, "Package added: " + packageName + " (replacing: " + isReplacing + ")");
        
        if (!isReplacing) {
            // New app installed
            broadcastAppChange(context, "PACKAGE_ADDED", packageName);
            
            // Check if it's one of our monitored apps
            checkMonitoredApp(context, packageName, true);
        }
        
        // Refresh app lists in launcher
        refreshLauncherAppList(context);
    }
    
    /**
     * Handle package removal
     */
    private void handlePackageRemoved(Context context, String packageName, Intent intent) {
        if (packageName == null) return;
        IconCache.removeIcon(packageName);
        
        boolean isReplacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false);
        
        Log.d(TAG, "Package removed: " + packageName + " (replacing: " + isReplacing + ")");
        
        if (!isReplacing) {
            // App actually removed
            broadcastAppChange(context, "PACKAGE_REMOVED", packageName);
            
            // Check if it's one of our monitored apps
            checkMonitoredApp(context, packageName, false);
        }
        
        // Refresh app lists in launcher
        refreshLauncherAppList(context);
    }
    
    /**
     * Handle package update/replacement
     */
    private void handlePackageUpdated(Context context, String packageName, Intent intent) {
        if (packageName == null) return;
        IconCache.removeIcon(packageName);
        
        Log.d(TAG, "Package updated: " + packageName);
        
        broadcastAppChange(context, "PACKAGE_UPDATED", packageName);
        
        // Refresh app lists in launcher
        refreshLauncherAppList(context);
    }
    
    /**
     * Handle package fully removed (including data)
     */
    private void handlePackageFullyRemoved(Context context, String packageName, Intent intent) {
        if (packageName == null) return;
        IconCache.removeIcon(packageName);
        
        Log.d(TAG, "Package fully removed: " + packageName);
        
        broadcastAppChange(context, "PACKAGE_FULLY_REMOVED", packageName);
        
        // Check if it's one of our monitored apps
        checkMonitoredApp(context, packageName, false);
        
        // Refresh app lists in launcher
        refreshLauncherAppList(context);
    }
    
    /**
     * Handle package data cleared
     */
    private void handlePackageDataCleared(Context context, String packageName, Intent intent) {
        if (packageName == null) return;
        IconCache.removeIcon(packageName);
        
        Log.d(TAG, "Package data cleared: " + packageName);
        
        broadcastAppChange(context, "PACKAGE_DATA_CLEARED", packageName);
        
        // Refresh app lists in launcher
        refreshLauncherAppList(context);
    }
    
    /**
     * Handle external apps becoming available (e.g., SD card mounted)
     */
    private void handleExternalAppsAvailable(Context context, Intent intent) {
        String[] packages = intent.getStringArrayExtra(Intent.EXTRA_CHANGED_PACKAGE_LIST);
        
        Log.d(TAG, "External applications available");
        
        if (packages != null) {
            for (String packageName : packages) {
                IconCache.removeIcon(packageName);
                Log.d(TAG, "External app available: " + packageName);
                broadcastAppChange(context, "EXTERNAL_APP_AVAILABLE", packageName);
            }
        }
        
        // Refresh app lists in launcher
        refreshLauncherAppList(context);
    }
    
    /**
     * Handle external apps becoming unavailable (e.g., SD card unmounted)
     */
    private void handleExternalAppsUnavailable(Context context, Intent intent) {
        String[] packages = intent.getStringArrayExtra(Intent.EXTRA_CHANGED_PACKAGE_LIST);
        
        Log.d(TAG, "External applications unavailable");
        
        if (packages != null) {
            for (String packageName : packages) {
                IconCache.removeIcon(packageName);
                Log.d(TAG, "External app unavailable: " + packageName);
                broadcastAppChange(context, "EXTERNAL_APP_UNAVAILABLE", packageName);
            }
        }
        
        // Refresh app lists in launcher
        refreshLauncherAppList(context);
    }
    
    /**
     * Check if the changed package is one of our monitored apps
     */
    private void checkMonitoredApp(Context context, String packageName, boolean isInstalled) {
        // Check for specific apps we monitor
        String[] monitoredApps = {
            "com.su30",
            "com.fighterchecks", 
            "com.loomswire"
        };
        
        for (String monitoredApp : monitoredApps) {
            if (monitoredApp.equals(packageName)) {
                Log.i(TAG, "Monitored app " + (isInstalled ? "installed" : "removed") + ": " + packageName);
                
                // Send specific package-scoped broadcast for monitored apps
                Intent broadcastIntent = new Intent("com.example.brahmastra.MONITORED_APP_CHANGED");
                broadcastIntent.setPackage(context.getPackageName());
                broadcastIntent.putExtra("package_name", packageName);
                broadcastIntent.putExtra("is_installed", isInstalled);
                broadcastIntent.putExtra("timestamp", System.currentTimeMillis());

                context.sendBroadcast(broadcastIntent);
                break;
            }
        }
    }
    
    /**
     * Refresh launcher app list
     */
    private void refreshLauncherAppList(Context context) {
        // Delay to ensure package manager has updated
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            Intent refreshIntent = new Intent(AppConfig.ACTION_REFRESH_APP_LIST);
            refreshIntent.setPackage(context.getPackageName());
            refreshIntent.putExtra("timestamp", System.currentTimeMillis());
            context.sendBroadcast(refreshIntent);
            
            Log.d(TAG, "App list refresh broadcast sent");
        }, 1000); // 1 second delay
    }
    
    /**
     * Broadcast app change to interested components
     */
    private void broadcastAppChange(Context context, String changeType, String packageName) {
        try {
            Intent broadcastIntent = new Intent(AppConfig.ACTION_APP_CHANGED);
            broadcastIntent.setPackage(context.getPackageName());
            broadcastIntent.putExtra("change_type", changeType);
            broadcastIntent.putExtra("package_name", packageName);
            broadcastIntent.putExtra("timestamp", System.currentTimeMillis());
            
            context.sendBroadcast(broadcastIntent);
            
            Log.d(TAG, "App change broadcast sent - Type: " + changeType + ", Package: " + packageName);
        } catch (Exception e) {
            Log.e(TAG, "Error broadcasting app change", e);
        }
    }
}