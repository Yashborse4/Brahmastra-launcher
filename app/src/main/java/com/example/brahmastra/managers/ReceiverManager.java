package com.example.brahmastra.managers;

import android.content.Context;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.os.BatteryManager;
import android.util.Log;

import com.example.brahmastra.receivers.NetworkChangeReceiver;
import com.example.brahmastra.receivers.PackageChangeReceiver;
import com.example.brahmastra.receivers.SystemChangeReceiver;

/**
 * Manager class to coordinate all broadcast receivers used by the app
 * Provides centralized control over receiver registration and management
 */
public class ReceiverManager {
    
    private static final String TAG = "ReceiverManager";
    
    // Receiver instances
    private NetworkChangeReceiver networkChangeReceiver;
    private PackageChangeReceiver packageChangeReceiver;
    private SystemChangeReceiver systemChangeReceiver;
    
    private Context context;
    private boolean receiversRegistered = false;
    
    public ReceiverManager(Context context) {
        this.context = context.getApplicationContext();
        initializeReceivers();
    }
    
    /**
     * Initialize all receiver instances
     */
    private void initializeReceivers() {
        networkChangeReceiver = new NetworkChangeReceiver();
        packageChangeReceiver = new PackageChangeReceiver();
        systemChangeReceiver = new SystemChangeReceiver();
        
        Log.d(TAG, "All receivers initialized");
    }
    
    /**
     * Register all dynamic receivers
     * Note: Static receivers (Boot, Unlock, DeviceAdmin) are registered in manifest
     */
    public void registerDynamicReceivers() {
        if (receiversRegistered) {
            Log.w(TAG, "Receivers already registered");
            return;
        }
        
        try {
            // Register network change receiver
            IntentFilter networkFilter = new IntentFilter();
            networkFilter.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(networkChangeReceiver, networkFilter, Context.RECEIVER_EXPORTED);
            } else {
                context.registerReceiver(networkChangeReceiver, networkFilter);
            }
            
            // Register package change receiver
            IntentFilter packageFilter = new IntentFilter();
            packageFilter.addAction(android.content.Intent.ACTION_PACKAGE_ADDED);
            packageFilter.addAction(android.content.Intent.ACTION_PACKAGE_REMOVED);
            packageFilter.addAction(android.content.Intent.ACTION_PACKAGE_REPLACED);
            packageFilter.addAction(android.content.Intent.ACTION_PACKAGE_CHANGED);
            packageFilter.addAction(android.content.Intent.ACTION_PACKAGE_FULLY_REMOVED);
            packageFilter.addAction(android.content.Intent.ACTION_PACKAGE_DATA_CLEARED);
            packageFilter.addAction(android.content.Intent.ACTION_EXTERNAL_APPLICATIONS_AVAILABLE);
            packageFilter.addAction(android.content.Intent.ACTION_EXTERNAL_APPLICATIONS_UNAVAILABLE);
            packageFilter.addDataScheme("package");
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(packageChangeReceiver, packageFilter, Context.RECEIVER_EXPORTED);
            } else {
                context.registerReceiver(packageChangeReceiver, packageFilter);
            }
            
            // Register system change receiver
            IntentFilter systemFilter = new IntentFilter();
            systemFilter.addAction(android.content.Intent.ACTION_TIME_CHANGED);
            systemFilter.addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED);
            systemFilter.addAction(android.content.Intent.ACTION_DATE_CHANGED);
            systemFilter.addAction(android.content.Intent.ACTION_LOCALE_CHANGED);
            systemFilter.addAction(android.content.Intent.ACTION_BATTERY_CHANGED);
            systemFilter.addAction(android.content.Intent.ACTION_BATTERY_LOW);
            systemFilter.addAction(android.content.Intent.ACTION_BATTERY_OKAY);
            systemFilter.addAction(android.content.Intent.ACTION_POWER_CONNECTED);
            systemFilter.addAction(android.content.Intent.ACTION_POWER_DISCONNECTED);
            systemFilter.addAction(android.content.Intent.ACTION_CONFIGURATION_CHANGED);
            systemFilter.addAction(android.content.Intent.ACTION_SCREEN_OFF);
            systemFilter.addAction(android.content.Intent.ACTION_SCREEN_ON);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(systemChangeReceiver, systemFilter, Context.RECEIVER_EXPORTED);
            } else {
                context.registerReceiver(systemChangeReceiver, systemFilter);
            }
            
            receiversRegistered = true;
            Log.d(TAG, "All dynamic receivers registered successfully");
            
        } catch (Exception e) {
            Log.e(TAG, "Error registering dynamic receivers", e);
        }
    }
    
    /**
     * Unregister all dynamic receivers
     */
    public void unregisterDynamicReceivers() {
        if (!receiversRegistered) {
            Log.w(TAG, "No receivers to unregister");
            return;
        }
        
        try {
            context.unregisterReceiver(networkChangeReceiver);
            context.unregisterReceiver(packageChangeReceiver);
            context.unregisterReceiver(systemChangeReceiver);
            
            receiversRegistered = false;
            Log.d(TAG, "All dynamic receivers unregistered successfully");
            
        } catch (Exception e) {
            Log.e(TAG, "Error unregistering dynamic receivers", e);
        }
    }
    
    /**
     * Check if receivers are registered
     */
    public boolean areReceiversRegistered() {
        return receiversRegistered;
    }
    
    /**
     * Get status of all receivers
     */
    public String getReceiverStatus() {
        StringBuilder status = new StringBuilder();
        status.append("=== RECEIVER STATUS ===\n");
        status.append("Dynamic Receivers Registered: ").append(receiversRegistered).append("\n");
        status.append("Network Change Receiver: ").append(networkChangeReceiver != null ? "Initialized" : "Not Initialized").append("\n");
        status.append("Package Change Receiver: ").append(packageChangeReceiver != null ? "Initialized" : "Not Initialized").append("\n");
        status.append("System Change Receiver: ").append(systemChangeReceiver != null ? "Initialized" : "Not Initialized").append("\n");
        status.append("Static Receivers (Boot, Unlock, DeviceAdmin): Managed by Manifest\n");
        status.append("======================");
        
        return status.toString();
    }
    
    /**
     * Reinitialize all receivers (useful for recovery scenarios)
     */
    public void reinitialize() {
        Log.d(TAG, "Reinitializing ReceiverManager");
        
        // Unregister if needed
        if (receiversRegistered) {
            unregisterDynamicReceivers();
        }
        
        // Reinitialize
        initializeReceivers();
        
        // Register again
        registerDynamicReceivers();
        
        Log.d(TAG, "ReceiverManager reinitialized successfully");
    }
}