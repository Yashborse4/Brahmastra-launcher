package com.example.brahmastra.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.util.Log;

import com.example.brahmastra.managers.SystemControlManager;
import com.example.brahmastra.services.NetworkMonitorService;

/**
 * BroadcastReceiver that listens for network connectivity changes,
 * immediately enforces radio policies, and ensures NetworkMonitorService is running.
 */
public class NetworkChangeReceiver extends BroadcastReceiver {

    private static final String TAG = "NetworkChangeReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            return;
        }

        String action = intent.getAction();
        if (ConnectivityManager.CONNECTIVITY_ACTION.equals(action)) {
            Context appCtx = context.getApplicationContext();
            Log.d(TAG, "Network connectivity changed - enforcing radio policies");
            SystemControlManager.enforceCurrentPolicies(appCtx);
            handleNetworkChange(appCtx);
        }
    }

    private void handleNetworkChange(Context appCtx) {
        try {
            ConnectivityManager connectivityManager =
                    (ConnectivityManager) appCtx.getSystemService(Context.CONNECTIVITY_SERVICE);
            boolean isConnected = false;
            if (connectivityManager != null) {
                Network activeNetwork = connectivityManager.getActiveNetwork();
                NetworkCapabilities caps = activeNetwork != null
                        ? connectivityManager.getNetworkCapabilities(activeNetwork)
                        : null;
                isConnected = caps != null
                        && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            }

            if (isConnected) {
                ensureNetworkMonitorServiceRunning(appCtx);
            }
            broadcastNetworkStatusChange(appCtx, isConnected);
        } catch (Exception e) {
            Log.e(TAG, "Error handling network change", e);
        }
    }

    private void ensureNetworkMonitorServiceRunning(Context appCtx) {
        try {
            Intent serviceIntent = new Intent(appCtx, NetworkMonitorService.class);
            serviceIntent.putExtra("restart_reason", "network_available");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appCtx.startForegroundService(serviceIntent);
            } else {
                appCtx.startService(serviceIntent);
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not start NetworkMonitorService from receiver", e);
        }
    }

    private void broadcastNetworkStatusChange(Context appCtx, boolean isConnected) {
        try {
            Intent broadcastIntent = new Intent("com.example.brahmastra.NETWORK_STATUS_CHANGED");
            broadcastIntent.setPackage(appCtx.getPackageName());
            broadcastIntent.putExtra("is_connected", isConnected);
            broadcastIntent.putExtra("timestamp", System.currentTimeMillis());
            appCtx.sendBroadcast(broadcastIntent);
        } catch (Exception e) {
            Log.e(TAG, "Error broadcasting network status change", e);
        }
    }
}
