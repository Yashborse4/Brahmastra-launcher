package com.example.brahmastra.managers;

import android.Manifest;
import android.app.admin.DevicePolicyManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.BuildConfig;
import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;

/**
 * Centralized System Control Manager for Wi-Fi and Bluetooth policy enforcement.
 * Uses AppConfig.PREF_NAME (KEY_ALLOW_USER_WIFI / KEY_ALLOW_USER_BLUETOOTH, default false)
 * as the single source of truth for Device Owner, Device Admin, and standard kiosk modes.
 */
public class SystemControlManager {

    private static final String TAG = "SystemControlManager";
    private static final long[] RETRY_BACKOFF_MS = {1_000L, 2_000L, 4_000L, 15_000L, 30_000L};

    public enum RadioApplyResult {
        APPLIED,
        BLOCKED_BY_RESTRICTION,
        NEEDS_USER_ACTION,
        UNSUPPORTED,
        MISSING_PERMISSION
    }

    public enum EnforcementState {
        ALLOWED,
        LOCKED_OS_ENFORCED,
        VIOLATION_RADIO_ON,
        PERMISSION_MISSING,
        UNSUPPORTED
    }

    public static final class EnforcementSnapshot {
        public final EnforcementState wifiState;
        public final EnforcementState bluetoothState;
        public final boolean isDeviceOwner;

        public EnforcementSnapshot(EnforcementState wifiState, EnforcementState bluetoothState, boolean isDeviceOwner) {
            this.wifiState = wifiState;
            this.bluetoothState = bluetoothState;
            this.isDeviceOwner = isDeviceOwner;
        }

        public boolean hasViolation() {
            return wifiState == EnforcementState.VIOLATION_RADIO_ON
                    || bluetoothState == EnforcementState.VIOLATION_RADIO_ON
                    || bluetoothState == EnforcementState.PERMISSION_MISSING;
        }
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
        if (!BuildConfig.RADIO_LOCK_ENABLED) return true;
        if (context == null) return false;
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(AppConfig.KEY_ALLOW_USER_WIFI, false);
    }

    public static boolean isBluetoothAllowed(Context context) {
        if (!BuildConfig.RADIO_LOCK_ENABLED) return true;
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

    public static boolean isDeviceOwner(Context context) {
        if (context == null) return false;
        try {
            DevicePolicyManager dpm = BrahmastraDeviceAdminReceiver.getDevicePolicyManager(context.getApplicationContext());
            return dpm != null && dpm.isDeviceOwnerApp(context.getApplicationContext().getPackageName());
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Distinguishes ON, OFF, PERMISSION_MISSING, and UNSUPPORTED for Bluetooth.
     */
    public static String getBluetoothStatus(Context context) {
        if (context == null) return "UNSUPPORTED";
        BluetoothAdapter adapter = getBluetoothAdapter(context);
        if (adapter == null) return "UNSUPPORTED";
        if (!hasBluetoothConnectPermission(context)) return "PERMISSION_MISSING";
        try {
            return adapter.isEnabled() ? "ON" : "OFF";
        } catch (SecurityException e) {
            return "PERMISSION_MISSING";
        } catch (Exception e) {
            return "UNSUPPORTED";
        }
    }

    /**
     * Pure JVM-testable evaluation of radio enforcement compliance state.
     */
    public static EnforcementState evaluateEnforcementState(
            boolean allowed,
            boolean radioOn,
            boolean permissionMissing,
            boolean unsupported,
            boolean isDeviceOwner
    ) {
        if (unsupported) {
            return EnforcementState.UNSUPPORTED;
        }
        if (allowed) {
            return EnforcementState.ALLOWED;
        }
        if (permissionMissing) {
            return isDeviceOwner ? EnforcementState.LOCKED_OS_ENFORCED : EnforcementState.PERMISSION_MISSING;
        }
        if (radioOn) {
            return EnforcementState.VIOLATION_RADIO_ON;
        }
        return EnforcementState.LOCKED_OS_ENFORCED;
    }

    public static boolean shouldScheduleRetry(boolean allowed, boolean currentlyEnabled, int attempt) {
        return attempt >= 0 && currentlyEnabled != allowed;
    }

    public static long computeRetryDelayMs(int attempt) {
        if (attempt <= 0) {
            return RETRY_BACKOFF_MS[0];
        }
        int idx = Math.min(attempt, RETRY_BACKOFF_MS.length - 1);
        return RETRY_BACKOFF_MS[idx];
    }

    public static RadioApplyResult applyWifiPolicy(Context context, boolean allow) {
        if (context == null) return RadioApplyResult.UNSUPPORTED;
        Context appCtx = context.getApplicationContext();

        appCtx.getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(AppConfig.KEY_ALLOW_USER_WIFI, allow)
                .apply();

        RadioApplyResult result = applyWifiHardwareAndRestrictions(appCtx, allow);
        broadcastRadioPolicyChanged(appCtx, getCurrentSnapshot(appCtx));
        return result;
    }

    public static RadioApplyResult applyBluetoothPolicy(Context context, boolean allow) {
        if (context == null) return RadioApplyResult.UNSUPPORTED;
        Context appCtx = context.getApplicationContext();

        appCtx.getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(AppConfig.KEY_ALLOW_USER_BLUETOOTH, allow)
                .apply();

        RadioApplyResult result = applyBluetoothHardwareAndRestrictions(appCtx, allow);
        broadcastRadioPolicyChanged(appCtx, getCurrentSnapshot(appCtx));
        return result;
    }

    public static EnforcementSnapshot getCurrentSnapshot(Context context) {
        if (context == null) {
            return new EnforcementSnapshot(EnforcementState.UNSUPPORTED, EnforcementState.UNSUPPORTED, false);
        }
        Context appCtx = context.getApplicationContext();
        boolean doMode = isDeviceOwner(appCtx);

        boolean allowWifi = isWifiAllowed(appCtx);
        WifiManager wm = (WifiManager) appCtx.getSystemService(Context.WIFI_SERVICE);
        boolean wifiUnsupported = (wm == null);
        boolean wifiOn = !wifiUnsupported && wm.isWifiEnabled();
        EnforcementState wifiState = evaluateEnforcementState(allowWifi, wifiOn, false, wifiUnsupported, doMode);

        boolean allowBt = isBluetoothAllowed(appCtx);
        String btStatus = getBluetoothStatus(appCtx);
        boolean btUnsupported = "UNSUPPORTED".equals(btStatus);
        boolean btPermMissing = "PERMISSION_MISSING".equals(btStatus);
        boolean btOn = "ON".equals(btStatus);
        EnforcementState btState = evaluateEnforcementState(allowBt, btOn, btPermMissing, btUnsupported, doMode);

        return new EnforcementSnapshot(wifiState, btState, doMode);
    }

    /**
     * Enforces saved Wi-Fi and Bluetooth policies without overwriting SharedPreferences.
     * Returns an {@link EnforcementSnapshot} describing live compliance state.
     */
    public static EnforcementSnapshot enforceCurrentPolicies(Context context) {
        if (!BuildConfig.RADIO_LOCK_ENABLED) {
            return new EnforcementSnapshot(EnforcementState.ALLOWED, EnforcementState.ALLOWED, false);
        }
        if (context == null) {
            return new EnforcementSnapshot(EnforcementState.UNSUPPORTED, EnforcementState.UNSUPPORTED, false);
        }
        Context appCtx = context.getApplicationContext();

        boolean allowWifi = isWifiAllowed(appCtx);
        BrahmastraDeviceAdminReceiver.setWifiRestricted(appCtx, !allowWifi);
        WifiManager wm = (WifiManager) appCtx.getSystemService(Context.WIFI_SERVICE);
        if (wm != null) {
            int state = wm.getWifiState();
            boolean activeOrTurningOn = wm.isWifiEnabled() || state == WifiManager.WIFI_STATE_ENABLING;
            boolean offOrTurningOff = !wm.isWifiEnabled() && state != WifiManager.WIFI_STATE_ENABLING;
            if ((!allowWifi && activeOrTurningOn) || (allowWifi && offOrTurningOff)) {
                RadioApplyResult wifiResult = applyWifiHardwareAndRestrictions(appCtx, allowWifi);
                if (wifiResult != RadioApplyResult.APPLIED) {
                    Log.w(TAG, "Wi-Fi enforcement result: " + wifiResult + " (allow=" + allowWifi + ")");
                }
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
                        RadioApplyResult btResult = applyBluetoothHardwareAndRestrictions(appCtx, allowBt);
                        if (btResult != RadioApplyResult.APPLIED) {
                            Log.w(TAG, "Bluetooth enforcement result: " + btResult + " (allow=" + allowBt + ")");
                        }
                    }
                } catch (SecurityException e) {
                    Log.w(TAG, "Bluetooth state check denied", e);
                }
            }
        }

        EnforcementSnapshot snapshot = getCurrentSnapshot(appCtx);
        broadcastRadioPolicyChanged(appCtx, snapshot);
        return snapshot;
    }

    private static void broadcastRadioPolicyChanged(Context appCtx, EnforcementSnapshot snapshot) {
        try {
            Intent intent = new Intent(AppConfig.ACTION_RADIO_POLICY_CHANGED);
            intent.setPackage(appCtx.getPackageName());
            intent.putExtra("wifi_state", snapshot.wifiState.name());
            intent.putExtra("bluetooth_state", snapshot.bluetoothState.name());
            intent.putExtra("is_device_owner", snapshot.isDeviceOwner);
            appCtx.sendBroadcast(intent);
        } catch (Exception e) {
            Log.w(TAG, "Failed broadcasting radio policy change", e);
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
