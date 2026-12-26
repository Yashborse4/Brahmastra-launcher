package com.example.brahmastra.managers;

import android.Manifest;
import android.app.admin.DevicePolicyManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;

/**
 * Centralized System Control Manager for Wi-Fi and Bluetooth policy enforcement.
 * Uses AppConfig.PREF_NAME (KEY_ALLOW_USER_WIFI / KEY_ALLOW_USER_BLUETOOTH, default false)
 * as the single source of truth for Device Owner, Device Admin, and standard kiosk modes.
 */
public class SystemControlManager {

    private static final String TAG = "SystemControlManager";
    private static final int MAX_RETRY_ATTEMPTS = 3;

    public enum RadioApplyResult {
        APPLIED,
        BLOCKED_BY_RESTRICTION,
        NEEDS_USER_ACTION,
        UNSUPPORTED,
        MISSING_PERMISSION
    }

    private final Context context;
    private final WifiManager wifiManager;
    private final BluetoothAdapter bluetoothAdapter;

    public SystemControlManager(Context context) {
        this.context = context.getApplicationContext();
        this.wifiManager = (WifiManager) this.context.getSystemService(Context.WIFI_SERVICE);
        this.bluetoothAdapter = getBluetoothAdapter(this.context);
    }

    public static boolean isWifiAllowed(Context context) {
        if (context == null) return false;
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(AppConfig.KEY_ALLOW_USER_WIFI, false);
    }

    public static boolean isBluetoothAllowed(Context context) {
        if (context == null) return false;
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(AppConfig.KEY_ALLOW_USER_BLUETOOTH, false);
    }

    public static boolean hasBluetoothConnectPermission(Context context) {
        if (context == null) return false;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true;
        }
        return ContextCompat.checkSelfPermission(
                context.getApplicationContext(),
                Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean isWifiEnabled(Context context) {
        if (context == null) return false;
        try {
            WifiManager wm = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            return wm != null && wm.isWifiEnabled();
        } catch (Exception e) {
            Log.w(TAG, "Error reading Wi-Fi state", e);
            return false;
        }
    }

    public static boolean isBluetoothEnabled(Context context) {
        if (context == null || !hasBluetoothConnectPermission(context)) {
            return false;
        }
        try {
            BluetoothAdapter adapter = getBluetoothAdapter(context);
            return adapter != null && adapter.isEnabled();
        } catch (SecurityException e) {
            Log.w(TAG, "Missing permission reading Bluetooth state", e);
            return false;
        } catch (Exception e) {
            Log.w(TAG, "Error reading Bluetooth state", e);
            return false;
        }
    }

    public static boolean shouldScheduleRetry(boolean allowed, boolean currentlyEnabled, int attempt) {
        return attempt >= 0 && attempt < MAX_RETRY_ATTEMPTS && currentlyEnabled != allowed;
    }

    public static long computeRetryDelayMs(int attempt) {
        int clamped = Math.max(0, Math.min(attempt, MAX_RETRY_ATTEMPTS - 1));
        return 1000L << clamped; // 1000ms, 2000ms, 4000ms
    }

    public static RadioApplyResult applyWifiPolicy(Context context, boolean allow) {
        if (context == null) return RadioApplyResult.UNSUPPORTED;
        Context appCtx = context.getApplicationContext();

        appCtx.getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(AppConfig.KEY_ALLOW_USER_WIFI, allow)
                .apply();

        return applyWifiHardwareAndRestrictions(appCtx, allow);
    }

    public static RadioApplyResult applyBluetoothPolicy(Context context, boolean allow) {
        if (context == null) return RadioApplyResult.UNSUPPORTED;
        Context appCtx = context.getApplicationContext();

        appCtx.getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(AppConfig.KEY_ALLOW_USER_BLUETOOTH, allow)
                .apply();

        return applyBluetoothHardwareAndRestrictions(appCtx, allow);
    }

    /**
     * Enforces saved Wi-Fi and Bluetooth policies without overwriting SharedPreferences.
     */
    public static void enforceCurrentPolicies(Context context) {
        if (context == null) return;
        Context appCtx = context.getApplicationContext();

        boolean allowWifi = isWifiAllowed(appCtx);
        BrahmastraDeviceAdminReceiver.setWifiRestricted(appCtx, !allowWifi);
        WifiManager wm = (WifiManager) appCtx.getSystemService(Context.WIFI_SERVICE);
        if (wm != null) {
            int state = wm.getWifiState();
            boolean activeOrTurningOn = wm.isWifiEnabled() || state == WifiManager.WIFI_STATE_ENABLING;
            boolean offOrTurningOff = !wm.isWifiEnabled() && state != WifiManager.WIFI_STATE_ENABLING;
            if ((!allowWifi && activeOrTurningOn) || (allowWifi && offOrTurningOff)) {
                applyWifiHardwareAndRestrictions(appCtx, allowWifi);
            }
        }

        boolean allowBt = isBluetoothAllowed(appCtx);
        BrahmastraDeviceAdminReceiver.setBluetoothRestricted(appCtx, !allowBt);
        BluetoothAdapter adapter = getBluetoothAdapter(appCtx);
        if (adapter != null) {
            if (!hasBluetoothConnectPermission(appCtx)) {
                tryDeviceOwnerGlobalSetting(appCtx, Settings.Global.BLUETOOTH_ON, allowBt ? "1" : "0");
            } else {
                try {
                    int state = adapter.getState();
                    boolean activeOrTurningOn = adapter.isEnabled() || state == BluetoothAdapter.STATE_TURNING_ON;
                    boolean offOrTurningOff = !adapter.isEnabled() && state != BluetoothAdapter.STATE_TURNING_ON;
                    if ((!allowBt && activeOrTurningOn) || (allowBt && offOrTurningOff)) {
                        applyBluetoothHardwareAndRestrictions(appCtx, allowBt);
                    }
                } catch (SecurityException e) {
                    Log.w(TAG, "Bluetooth state check denied", e);
                }
            }
        }
    }

    private static RadioApplyResult applyWifiHardwareAndRestrictions(Context appCtx, boolean allow) {
        BrahmastraDeviceAdminReceiver.setWifiRestricted(appCtx, !allow);

        WifiManager wm = (WifiManager) appCtx.getSystemService(Context.WIFI_SERVICE);
        if (wm == null) {
            Log.e(TAG, "WifiManager is null");
            return RadioApplyResult.UNSUPPORTED;
        }

        boolean primaryOk = false;
        try {
            primaryOk = wm.setWifiEnabled(allow);
        } catch (SecurityException e) {
            Log.w(TAG, "SecurityException setting Wi-Fi=" + allow + ": " + e.getMessage());
        } catch (Exception e) {
            Log.w(TAG, "Error setting Wi-Fi=" + allow + ": " + e.getMessage());
        }

        int state = wm.getWifiState();
        boolean matches = (allow && (wm.isWifiEnabled() || state == WifiManager.WIFI_STATE_ENABLING))
                || (!allow && (!wm.isWifiEnabled() && state != WifiManager.WIFI_STATE_ENABLING));

        boolean doFallbackOk = false;
        if (!primaryOk || !matches) {
            doFallbackOk = tryDeviceOwnerGlobalSetting(appCtx, Settings.Global.WIFI_ON, allow ? "1" : "0");
        }

        if (primaryOk || matches || doFallbackOk) {
            Log.i(TAG, "Wi-Fi policy applied (allow=" + allow + ")");
            return RadioApplyResult.APPLIED;
        }

        Log.w(TAG, "Wi-Fi toggle restricted on this OS/privilege level (allow=" + allow + ")");
        return RadioApplyResult.NEEDS_USER_ACTION;
    }

    private static RadioApplyResult applyBluetoothHardwareAndRestrictions(Context appCtx, boolean allow) {
        BrahmastraDeviceAdminReceiver.setBluetoothRestricted(appCtx, !allow);

        BluetoothAdapter adapter = getBluetoothAdapter(appCtx);
        if (adapter == null) {
            Log.w(TAG, "Bluetooth adapter not available");
            return RadioApplyResult.UNSUPPORTED;
        }

        if (!hasBluetoothConnectPermission(appCtx)) {
            tryDeviceOwnerGlobalSetting(appCtx, Settings.Global.BLUETOOTH_ON, allow ? "1" : "0");
            Log.w(TAG, "BLUETOOTH_CONNECT missing when applying Bluetooth policy");
            return RadioApplyResult.MISSING_PERMISSION;
        }

        boolean primaryOk = false;
        try {
            primaryOk = allow ? adapter.enable() : adapter.disable();
        } catch (SecurityException e) {
            Log.w(TAG, "SecurityException setting Bluetooth=" + allow + ": " + e.getMessage());
            tryDeviceOwnerGlobalSetting(appCtx, Settings.Global.BLUETOOTH_ON, allow ? "1" : "0");
            return RadioApplyResult.MISSING_PERMISSION;
        } catch (Exception e) {
            Log.w(TAG, "Error setting Bluetooth=" + allow + ": " + e.getMessage());
        }

        boolean matches = false;
        try {
            int state = adapter.getState();
            matches = (allow && (adapter.isEnabled() || state == BluetoothAdapter.STATE_TURNING_ON))
                    || (!allow && (!adapter.isEnabled() && state != BluetoothAdapter.STATE_TURNING_ON));
        } catch (SecurityException ignored) {
        }

        boolean doFallbackOk = false;
        if (!primaryOk || !matches) {
            doFallbackOk = tryDeviceOwnerGlobalSetting(appCtx, Settings.Global.BLUETOOTH_ON, allow ? "1" : "0");
        }

        if (primaryOk || matches || doFallbackOk) {
            Log.i(TAG, "Bluetooth policy applied (allow=" + allow + ")");
            return RadioApplyResult.APPLIED;
        }

        Log.w(TAG, "Bluetooth toggle restricted on this OS/privilege level (allow=" + allow + ")");
        return RadioApplyResult.NEEDS_USER_ACTION;
    }

    private static boolean tryDeviceOwnerGlobalSetting(Context appCtx, String settingKey, String value) {
        try {
            DevicePolicyManager dpm = BrahmastraDeviceAdminReceiver.getDevicePolicyManager(appCtx);
            ComponentName admin = BrahmastraDeviceAdminReceiver.getAdminComponent(appCtx);
            if (dpm != null && dpm.isDeviceOwnerApp(appCtx.getPackageName())) {
                dpm.setGlobalSetting(admin, settingKey, value);
                Log.d(TAG, "Device Owner global setting updated: " + settingKey + "=" + value);
                return true;
            }
        } catch (Exception e) {
            Log.d(TAG, "Device Owner global setting " + settingKey + " unavailable: " + e.getMessage());
        }
        return false;
    }

    private static BluetoothAdapter getBluetoothAdapter(Context context) {
        try {
            BluetoothManager bm = (BluetoothManager) context.getApplicationContext()
                    .getSystemService(Context.BLUETOOTH_SERVICE);
            return bm != null ? bm.getAdapter() : null;
        } catch (Exception e) {
            Log.w(TAG, "BluetoothManager unavailable: " + e.getMessage());
            return null;
        }
    }

    public boolean disableWifiPermanently() {
        return applyWifiPolicy(context, false) == RadioApplyResult.APPLIED;
    }

    public boolean disableBluetoothPermanently() {
        return applyBluetoothPolicy(context, false) == RadioApplyResult.APPLIED;
    }

    public boolean enableWifi() {
        return applyWifiPolicy(context, true) == RadioApplyResult.APPLIED;
    }

    public boolean enableBluetooth() {
        return applyBluetoothPolicy(context, true) == RadioApplyResult.APPLIED;
    }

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

    public String getBluetoothState() {
        if (bluetoothAdapter == null) {
            return "Not Available";
        }
        if (!hasBluetoothConnectPermission(context)) {
            return "Permission Required";
        }
        try {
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
        } catch (SecurityException e) {
            return "Permission Required";
        }
    }

    public String getSystemRadioStatus() {
        StringBuilder status = new StringBuilder("System Radio Status:\n");
        status.append("• Wi-Fi: ").append(getWifiState()).append("\n");
        status.append("• Bluetooth: ").append(getBluetoothState()).append("\n");
        status.append("• Device Admin: ").append(BrahmastraDeviceAdminReceiver.isAdminActive(context) ? "✅" : "❌");
        return status.toString();
    }

    public boolean disableAllRadiosPermanently() {
        boolean wifiResult = disableWifiPermanently();
        boolean bluetoothResult = disableBluetoothPermanently();
        return wifiResult && bluetoothResult;
    }

    public boolean enableAllRadios() {
        boolean wifiResult = enableWifi();
        boolean bluetoothResult = enableBluetooth();
        return wifiResult && bluetoothResult;
    }

    public static SystemControlManager getInstance(Context context) {
        return new SystemControlManager(context);
    }
}
