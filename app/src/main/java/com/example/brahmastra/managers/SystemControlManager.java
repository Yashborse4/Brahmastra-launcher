package com.example.brahmastra.managers;

import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.util.Log;

import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;

/**
 * System Control Manager for permanent Wi-Fi and Bluetooth disabling
 * Works with device owner privileges to completely disable system radios
 */
public class SystemControlManager {
    
    private static final String TAG = "SystemControlManager";
    
    private final Context context;
    private final WifiManager wifiManager;
    private BluetoothAdapter bluetoothAdapter;
    
    public SystemControlManager(Context context) {
        this.context = context.getApplicationContext();
        this.wifiManager = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
        
        try {
            this.bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        } catch (Exception e) {
            Log.w(TAG, "Bluetooth adapter not available: " + e.getMessage());
            this.bluetoothAdapter = null;
        }
    }
    
    /**
     * Permanently disable Wi-Fi (device owner only)
     */
    public boolean disableWifiPermanently() {
        if (!BrahmastraDeviceAdminReceiver.isAdminActive(context)) {
            Log.w(TAG, "Device admin not active - cannot disable Wi-Fi permanently");
            return false;
        }
        
        try {
            if (wifiManager != null) {
                // Disable Wi-Fi
                boolean success = wifiManager.setWifiEnabled(false);
                
                if (success) {
                    Log.i(TAG, "Wi-Fi disabled successfully");
                    
                    // Try additional methods for permanent disable
                    try {
                        // Some devices support direct policy setting
                        android.app.admin.DevicePolicyManager dpm = BrahmastraDeviceAdminReceiver.getDevicePolicyManager(context);
                        android.content.ComponentName admin = BrahmastraDeviceAdminReceiver.getAdminComponent(context);
                        
                        if (dpm != null && dpm.isDeviceOwnerApp(context.getPackageName())) {
                            // Try to set Wi-Fi policy disabled (varies by Android version)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                                try {
                                    // Some Android versions support this
                                    dpm.setGlobalSetting(admin, android.provider.Settings.Global.WIFI_ON, "0");
                                    Log.d(TAG, "Wi-Fi global setting disabled");
                                } catch (Exception e) {
                                    Log.d(TAG, "Global Wi-Fi setting not available: " + e.getMessage());
                                }
                            }
                        }
                    } catch (Exception e) {
                        Log.d(TAG, "Additional Wi-Fi disable methods failed: " + e.getMessage());
                    }
                    
                    return true;
                } else {
                    Log.w(TAG, "Wi-Fi disable failed");
                    return false;
                }
            } else {
                Log.e(TAG, "WifiManager is null");
                return false;
            }
        } catch (SecurityException e) {
            Log.e(TAG, "Security exception disabling Wi-Fi: " + e.getMessage());
            return false;
        } catch (Exception e) {
            Log.e(TAG, "Error disabling Wi-Fi: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Permanently disable Bluetooth (device owner only)
     */
    public boolean disableBluetoothPermanently() {
        if (!BrahmastraDeviceAdminReceiver.isAdminActive(context)) {
            Log.w(TAG, "Device admin not active - cannot disable Bluetooth permanently");
            return false;
        }
        
        try {
            if (bluetoothAdapter != null) {
                // Disable Bluetooth
                boolean success = bluetoothAdapter.disable();
                
                if (success) {
                    Log.i(TAG, "Bluetooth disabled successfully");
                    
                    // Try additional methods for permanent disable
                    try {
                        android.app.admin.DevicePolicyManager dpm = BrahmastraDeviceAdminReceiver.getDevicePolicyManager(context);
                        android.content.ComponentName admin = BrahmastraDeviceAdminReceiver.getAdminComponent(context);
                        
                        if (dpm != null && dpm.isDeviceOwnerApp(context.getPackageName())) {
                            // Try to set Bluetooth policy disabled
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                                try {
                                    dpm.setGlobalSetting(admin, android.provider.Settings.Global.BLUETOOTH_ON, "0");
                                    Log.d(TAG, "Bluetooth global setting disabled");
                                } catch (Exception e) {
                                    Log.d(TAG, "Global Bluetooth setting not available: " + e.getMessage());
                                }
                            }
                        }
                    } catch (Exception e) {
                        Log.d(TAG, "Additional Bluetooth disable methods failed: " + e.getMessage());
                    }
                    
                    return true;
                } else {
                    Log.w(TAG, "Bluetooth disable failed");
                    return false;
                }
            } else {
                Log.w(TAG, "Bluetooth adapter not available");
                return false;
            }
        } catch (SecurityException e) {
            Log.e(TAG, "Security exception disabling Bluetooth: " + e.getMessage());
            return false;
        } catch (Exception e) {
            Log.e(TAG, "Error disabling Bluetooth: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Enable Wi-Fi (for restoration)
     */
    public boolean enableWifi() {
        try {
            if (wifiManager != null) {
                boolean success = wifiManager.setWifiEnabled(true);
                Log.i(TAG, "Wi-Fi enable result: " + success);
                return success;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error enabling Wi-Fi: " + e.getMessage());
        }
        return false;
    }
    
    /**
     * Enable Bluetooth (for restoration)
     */
    public boolean enableBluetooth() {
        try {
            if (bluetoothAdapter != null) {
                boolean success = bluetoothAdapter.enable();
                Log.i(TAG, "Bluetooth enable result: " + success);
                return success;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error enabling Bluetooth: " + e.getMessage());
        }
        return false;
    }
    
    /**
     * Get Wi-Fi state
     */
    public String getWifiState() {
        if (wifiManager != null) {
            int state = wifiManager.getWifiState();
            switch (state) {
                case WifiManager.WIFI_STATE_DISABLED:
                    return "Disabled";
                case WifiManager.WIFI_STATE_DISABLING:
                    return "Disabling...";
                case WifiManager.WIFI_STATE_ENABLED:
                    return "Enabled";
                case WifiManager.WIFI_STATE_ENABLING:
                    return "Enabling...";
                case WifiManager.WIFI_STATE_UNKNOWN:
                default:
                    return "Unknown";
            }
        }
        return "Not Available";
    }
    
    /**
     * Get Bluetooth state
     */
    public String getBluetoothState() {
        if (bluetoothAdapter != null) {
            int state = bluetoothAdapter.getState();
            switch (state) {
                case BluetoothAdapter.STATE_OFF:
                    return "Disabled";
                case BluetoothAdapter.STATE_TURNING_OFF:
                    return "Disabling...";
                case BluetoothAdapter.STATE_ON:
                    return "Enabled";
                case BluetoothAdapter.STATE_TURNING_ON:
                    return "Enabling...";
                default:
                    return "Unknown";
            }
        }
        return "Not Available";
    }
    
    /**
     * Get comprehensive system radio status
     */
    public String getSystemRadioStatus() {
        StringBuilder status = new StringBuilder("System Radio Status:\n");
        status.append("• Wi-Fi: ").append(getWifiState()).append("\n");
        status.append("• Bluetooth: ").append(getBluetoothState()).append("\n");
        status.append("• Device Admin: ").append(BrahmastraDeviceAdminReceiver.isAdminActive(context) ? "✅" : "❌");
        
        return status.toString();
    }
    
    /**
     * Disable all system radios permanently
     */
    public boolean disableAllRadiosPermanently() {
        boolean wifiResult = disableWifiPermanently();
        boolean bluetoothResult = disableBluetoothPermanently();
        
        boolean success = wifiResult && bluetoothResult;
        Log.i(TAG, "All radios disable result: " + success + " (Wi-Fi: " + wifiResult + ", Bluetooth: " + bluetoothResult + ")");
        
        return success;
    }
    
    /**
     * Enable all system radios (for restoration)
     */
    public boolean enableAllRadios() {
        boolean wifiResult = enableWifi();
        boolean bluetoothResult = enableBluetooth();
        
        boolean success = wifiResult && bluetoothResult;
        Log.i(TAG, "All radios enable result: " + success + " (Wi-Fi: " + wifiResult + ", Bluetooth: " + bluetoothResult + ")");
        
        return success;
    }
    
    /**
     * Static helper to create system control manager
     */
    public static SystemControlManager getInstance(Context context) {
        return new SystemControlManager(context);
    }
}