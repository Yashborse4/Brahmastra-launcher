package com.brahmastra.bluetooth;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

public class BluetoothController {
    private static final String TAG = "BluetoothController";
    private Context context;
    private BluetoothAdapter bluetoothAdapter;

    public BluetoothController(Context context) {
        this.context = context;
        BluetoothManager bluetoothManager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        if (bluetoothManager != null) {
            this.bluetoothAdapter = bluetoothManager.getAdapter();
        }
    }

    /**
     * Disable Bluetooth directly without showing Settings Panel
     * Works for Android 12+ with proper permissions
     */
    public boolean disableBluetoothDirectly() {
        if (bluetoothAdapter == null) {
            Log.e(TAG, "Bluetooth adapter not available");
            return false;
        }

        // Check if Bluetooth is currently enabled
        if (!bluetoothAdapter.isEnabled()) {
            Log.i(TAG, "Bluetooth is already disabled");
            return true;
        }

        // Check permissions for Android 12+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!hasBluetoothPermissions()) {
                Log.e(TAG, "Missing required Bluetooth permissions for Android 12+");
                // TODO: Callers should request permissions before invoking this.
                return false;
            }
        }

        try {
            // Disable Bluetooth directly
            boolean result;
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // For Android 12+ (API 31+), use the new permission model
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) 
                    == PackageManager.PERMISSION_GRANTED) {
                    result = bluetoothAdapter.disable();
                } else {
                    Log.e(TAG, "BLUETOOTH_CONNECT permission not granted");
                    return false;
                }
            } else {
                // For older Android versions
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADMIN) 
                    == PackageManager.PERMISSION_GRANTED) {
                    result = bluetoothAdapter.disable();
                } else {
                    Log.e(TAG, "BLUETOOTH_ADMIN permission not granted");
                    return false;
                }
            }

            if (result) {
                Log.i(TAG, "Bluetooth disable request sent successfully");
                return true;
            } else {
                Log.e(TAG, "Failed to send Bluetooth disable request");
                return false;
            }

        } catch (SecurityException e) {
            Log.e(TAG, "Security exception when trying to disable Bluetooth: " + e.getMessage());
            return false;
        } catch (Exception e) {
            Log.e(TAG, "Unexpected error when disabling Bluetooth: " + e.getMessage());
            return false;
        }
    }

    /**
     * Check if all required Bluetooth permissions are granted for Android 12+
     */
    private boolean hasBluetoothPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // FIX: Include BLUETOOTH_SCAN for Play policy and completeness
            return ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) 
                   == PackageManager.PERMISSION_GRANTED &&
                   ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) 
                   == PackageManager.PERMISSION_GRANTED;
        } else {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) 
                   == PackageManager.PERMISSION_GRANTED &&
                   ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADMIN) 
                   == PackageManager.PERMISSION_GRANTED;
        }
    }

    /**
     * Get current Bluetooth state
     */
    public boolean isBluetoothEnabled() {
        return bluetoothAdapter != null && bluetoothAdapter.isEnabled();
    }

    /**
     * Get Bluetooth adapter state
     */
    public int getBluetoothState() {
        if (bluetoothAdapter == null) {
            return BluetoothAdapter.STATE_OFF;
        }
        return bluetoothAdapter.getState();
    }

    /**
     * Force disable Bluetooth using reflection (Advanced method - may not work on all devices)
     * This is a fallback method for cases where normal disable() doesn't work
     */
    public boolean forceDisableBluetooth() {
        if (bluetoothAdapter == null) {
            return false;
        }

        try {
            // Try reflection method as fallback
            java.lang.reflect.Method method = BluetoothAdapter.class.getDeclaredMethod("disable");
            method.setAccessible(true);
            return (Boolean) method.invoke(bluetoothAdapter);
        } catch (SecurityException se) {
            Log.e(TAG, "Security exception in forceDisableBluetooth: " + se.getMessage());
            return false;
        } catch (Exception e) {
            Log.e(TAG, "Reflection method failed: " + e.getMessage());
            return disableBluetoothDirectly(); // Fall back to standard method
        }
    }
}
