package com.example.brahmastra.receivers;

import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import com.example.brahmastra.managers.SystemControlManager;

/**
 * Network Lock Receiver - Runtime enforcement for Wi-Fi/Bluetooth disabling
 * 
 * This receiver instantly re-disables Wi-Fi/Bluetooth if they're turned on by:
 * - Voice assistants (Hey Google, turn on Wi-Fi)
 * - External keyboards with shortcut keys
 * - Other apps or system processes
 * - Manual hardware switches (if any)
 * 
 * Belt-and-suspenders approach: Even if user finds a way to enable radios,
 * this receiver will instantly disable them again.
 */
public class NetworkLockReceiver extends BroadcastReceiver {
    
    private static final String TAG = "NetworkLockReceiver";
    
    // SharedPreferences for enforcement settings
    private static final String PREFS_NAME = "brahmastra_network_lock";
    private static final String PREF_ENFORCEMENT_ENABLED = "enforcement_enabled";
    private static final String PREF_WIFI_LOCK_ENABLED = "wifi_lock_enabled";
    private static final String PREF_BLUETOOTH_LOCK_ENABLED = "bluetooth_lock_enabled";
    
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        
        // Only enforce if we're device owner
        if (!BrahmastraDeviceAdminReceiver.isAdminActive(context)) {
            Log.d(TAG, "Not device admin - skipping network lock enforcement");
            return;
        }
        
        android.app.admin.DevicePolicyManager dpm = BrahmastraDeviceAdminReceiver.getDevicePolicyManager(context);
        if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
            Log.d(TAG, "Not device owner - skipping network lock enforcement");
            return;
        }
        
        SharedPreferences prefs = getNetworkLockPrefs(context);
        boolean enforcementEnabled = prefs.getBoolean(PREF_ENFORCEMENT_ENABLED, true);
        
        if (!enforcementEnabled) {
            Log.d(TAG, "Network lock enforcement is disabled");
            return;
        }
        
        String action = intent.getAction();
        Log.d(TAG, "Network state change detected: " + action);
        
        // Handle Wi-Fi state changes
        if (WifiManager.WIFI_STATE_CHANGED_ACTION.equals(action)) {
            handleWifiStateChange(context, intent, prefs);
        }
        
        // Handle Bluetooth state changes  
        else if (BluetoothAdapter.ACTION_STATE_CHANGED.equals(action)) {
            handleBluetoothStateChange(context, intent, prefs);
        }
    }
    
    private void handleWifiStateChange(Context context, Intent intent, SharedPreferences prefs) {
        SharedPreferences appPrefs = context.getSharedPreferences(com.example.brahmastra.AppConfig.PREF_NAME, Context.MODE_PRIVATE);
        if (appPrefs.getBoolean(com.example.brahmastra.AppConfig.KEY_ALLOW_USER_WIFI, false)) {
            return;
        }
        if (!prefs.getBoolean(PREF_WIFI_LOCK_ENABLED, true)) {
            return;
        }
        
        int wifiState = intent.getIntExtra(WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN);
        
        Log.d(TAG, "Wi-Fi state change: " + getWifiStateName(wifiState));
        
        if (wifiState == WifiManager.WIFI_STATE_ENABLED || wifiState == WifiManager.WIFI_STATE_ENABLING) {
            Log.w(TAG, "🚨 Wi-Fi was enabled - ENFORCING DISABLE 🚨");
            
            // Instant re-disable with slight delay to ensure state change is processed
            Handler handler = new Handler(Looper.getMainLooper());
            handler.postDelayed(() -> {
                try {
                    WifiManager wifiManager = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
                    if (wifiManager != null) {
                        boolean disabled = wifiManager.setWifiEnabled(false);
                        Log.i(TAG, "🔒 Wi-Fi FORCE DISABLED: " + disabled);
                        
                        if (disabled) {
                            showEnforcementToast(context, "Wi-Fi automatically disabled by security policy");
                        }
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error force-disabling Wi-Fi", e);
                }
            }, 100); // 100ms delay
        }
    }
    
    private void handleBluetoothStateChange(Context context, Intent intent, SharedPreferences prefs) {
        SharedPreferences appPrefs = context.getSharedPreferences(com.example.brahmastra.AppConfig.PREF_NAME, Context.MODE_PRIVATE);
        if (appPrefs.getBoolean(com.example.brahmastra.AppConfig.KEY_ALLOW_USER_BLUETOOTH, false)) {
            return;
        }
        if (!prefs.getBoolean(PREF_BLUETOOTH_LOCK_ENABLED, true)) {
            return;
        }
        
        int bluetoothState = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR);
        
        Log.d(TAG, "Bluetooth state change: " + getBluetoothStateName(bluetoothState));
        
        if (bluetoothState == BluetoothAdapter.STATE_ON || bluetoothState == BluetoothAdapter.STATE_TURNING_ON) {
            Log.w(TAG, "🚨 Bluetooth was enabled - ENFORCING DISABLE 🚨");
            
            // Instant re-disable with slight delay
            Handler handler = new Handler(Looper.getMainLooper());
            handler.postDelayed(() -> {
                try {
                    BluetoothAdapter bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
                    if (bluetoothAdapter != null) {
                        boolean disabled = bluetoothAdapter.disable();
                        Log.i(TAG, "🔒 Bluetooth FORCE DISABLED: " + disabled);
                        
                        if (disabled) {
                            showEnforcementToast(context, "Bluetooth automatically disabled by security policy");
                        }
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error force-disabling Bluetooth", e);
                }
            }, 100); // 100ms delay
        }
    }
    
    private void showEnforcementToast(Context context, String message) {
        try {
            Toast.makeText(context, "🔒 " + message, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            // Toast might fail in some contexts - don't crash
            Log.d(TAG, "Could not show enforcement toast: " + e.getMessage());
        }
    }
    
    private String getWifiStateName(int state) {
        switch (state) {
            case WifiManager.WIFI_STATE_DISABLED:
                return "DISABLED";
            case WifiManager.WIFI_STATE_DISABLING:
                return "DISABLING";
            case WifiManager.WIFI_STATE_ENABLED:
                return "ENABLED";
            case WifiManager.WIFI_STATE_ENABLING:
                return "ENABLING";
            case WifiManager.WIFI_STATE_UNKNOWN:
            default:
                return "UNKNOWN(" + state + ")";
        }
    }
    
    private String getBluetoothStateName(int state) {
        switch (state) {
            case BluetoothAdapter.STATE_OFF:
                return "OFF";
            case BluetoothAdapter.STATE_TURNING_OFF:
                return "TURNING_OFF";
            case BluetoothAdapter.STATE_ON:
                return "ON";
            case BluetoothAdapter.STATE_TURNING_ON:
                return "TURNING_ON";
            case BluetoothAdapter.ERROR:
            default:
                return "ERROR(" + state + ")";
        }
    }
    
    private SharedPreferences getNetworkLockPrefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
    
    // Static management methods
    
    /**
     * Enable network lock enforcement
     */
    public static void enableNetworkLockEnforcement(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
            .putBoolean(PREF_ENFORCEMENT_ENABLED, true)
            .putBoolean(PREF_WIFI_LOCK_ENABLED, true)
            .putBoolean(PREF_BLUETOOTH_LOCK_ENABLED, true)
            .apply();
        
        Log.i(TAG, "Network lock enforcement ENABLED");
    }
    
    /**
     * Disable network lock enforcement
     */
    public static void disableNetworkLockEnforcement(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
            .putBoolean(PREF_ENFORCEMENT_ENABLED, false)
            .apply();
        
        Log.i(TAG, "Network lock enforcement DISABLED");
    }
    
    /**
     * Enable Wi-Fi lock only
     */
    public static void enableWifiLock(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
            .putBoolean(PREF_ENFORCEMENT_ENABLED, true)
            .putBoolean(PREF_WIFI_LOCK_ENABLED, true)
            .apply();
        
        Log.i(TAG, "Wi-Fi lock enforcement ENABLED");
    }
    
    /**
     * Enable Bluetooth lock only
     */
    public static void enableBluetoothLock(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
            .putBoolean(PREF_ENFORCEMENT_ENABLED, true)
            .putBoolean(PREF_BLUETOOTH_LOCK_ENABLED, true)
            .apply();
        
        Log.i(TAG, "Bluetooth lock enforcement ENABLED");
    }
    
    /**
     * Check if network lock enforcement is enabled
     */
    public static boolean isNetworkLockEnforcementEnabled(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(PREF_ENFORCEMENT_ENABLED, true);
    }
    
    /**
     * Get network lock enforcement status
     */
    public static String getNetworkLockStatus(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        
        StringBuilder status = new StringBuilder("Network Lock Enforcement:\n");
        status.append("• Enforcement Enabled: ")
              .append(prefs.getBoolean(PREF_ENFORCEMENT_ENABLED, true) ? "✅" : "❌")
              .append("\n");
        status.append("• Wi-Fi Lock: ")
              .append(prefs.getBoolean(PREF_WIFI_LOCK_ENABLED, true) ? "✅" : "❌")
              .append("\n");
        status.append("• Bluetooth Lock: ")
              .append(prefs.getBoolean(PREF_BLUETOOTH_LOCK_ENABLED, true) ? "✅" : "❌");
        
        return status.toString();
    }
}