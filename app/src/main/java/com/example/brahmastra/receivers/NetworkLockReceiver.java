package com.example.brahmastra.receivers;

import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.wifi.WifiManager;
import android.util.Log;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.managers.SystemControlManager;

/**
 * Network Lock Receiver - Runtime enforcement for Wi-Fi/Bluetooth policy.
 * Delegates to SystemControlManager.enforceCurrentPolicies() using AppConfig.PREF_NAME
 * as the single source of truth across Device Owner and standard kiosk modes.
 */
public class NetworkLockReceiver extends BroadcastReceiver {

    private static final String TAG = "NetworkLockReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null || intent.getAction() == null) return;

        String action = intent.getAction();
        if (WifiManager.WIFI_STATE_CHANGED_ACTION.equals(action)
                || BluetoothAdapter.ACTION_STATE_CHANGED.equals(action)) {
            Log.d(TAG, "Radio state change detected (" + action + ") - enforcing policy");
            SystemControlManager.enforceCurrentPolicies(context.getApplicationContext());
        }
    }

    /**
     * Enable enforcement (sets default blocked radio policy if unconfigured).
     */
    public static void enableNetworkLockEnforcement(Context context) {
        if (context == null) return;
        SystemControlManager.enforceCurrentPolicies(context.getApplicationContext());
        Log.i(TAG, "Network lock enforcement ENABLED");
    }

    /**
     * Disable enforcement by allowing user Wi-Fi and Bluetooth.
     */
    public static void disableNetworkLockEnforcement(Context context) {
        if (context == null) return;
        Context appCtx = context.getApplicationContext();
        SystemControlManager.applyWifiPolicy(appCtx, true);
        SystemControlManager.applyBluetoothPolicy(appCtx, true);
        Log.i(TAG, "Network lock enforcement DISABLED");
    }

    public static void enableWifiLock(Context context) {
        if (context == null) return;
        SystemControlManager.applyWifiPolicy(context.getApplicationContext(), false);
        Log.i(TAG, "Wi-Fi lock enforcement ENABLED");
    }

    public static void enableBluetoothLock(Context context) {
        if (context == null) return;
        SystemControlManager.applyBluetoothPolicy(context.getApplicationContext(), false);
        Log.i(TAG, "Bluetooth lock enforcement ENABLED");
    }

    public static boolean isNetworkLockEnforcementEnabled(Context context) {
        if (context == null) return false;
        return !SystemControlManager.isWifiAllowed(context)
                || !SystemControlManager.isBluetoothAllowed(context);
    }

    public static String getNetworkLockStatus(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE);
        boolean wifiAllowed = prefs.getBoolean(AppConfig.KEY_ALLOW_USER_WIFI, false);
        boolean btAllowed = prefs.getBoolean(AppConfig.KEY_ALLOW_USER_BLUETOOTH, false);

        return "Network Lock Enforcement:\n" +
                "• Wi-Fi Lock: " + (!wifiAllowed ? "✅" : "❌") + "\n" +
                "• Bluetooth Lock: " + (!btAllowed ? "✅" : "❌");
    }
}
