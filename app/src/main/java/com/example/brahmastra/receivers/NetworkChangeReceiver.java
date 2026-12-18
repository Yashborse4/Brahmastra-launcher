package com.example.brahmastra.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.brahmastra.services.NetworkMonitorService;

/**
 * BroadcastReceiver that listens for network connectivity changes
 * and updates the NetworkMonitorService accordingly
 */
public class NetworkChangeReceiver extends BroadcastReceiver {
    
    private static final String TAG = "NetworkChangeReceiver";
    private static final long SERVICE_RESTART_DELAY = 2000; // 2 seconds delay
    
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            Log.e(TAG, "Context or Intent is null in onReceive");
            return;
        }
        
        String action = intent.getAction();
        if (ConnectivityManager.CONNECTIVITY_ACTION.equals(action)) {
            Log.d(TAG, "Network connectivity changed");
            handleNetworkChange(context);
        }
    }
    
    /**
     * Handle network connectivity changes
     */
    private void handleNetworkChange(Context context) {
        try {
            ConnectivityManager connectivityManager = 
                (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            
            if (connectivityManager != null) {
                NetworkInfo activeNetworkInfo = connectivityManager.getActiveNetworkInfo();
                boolean isConnected = activeNetworkInfo != null && activeNetworkInfo.isConnected();
                
                Log.d(TAG, "Network status - Connected: " + isConnected);
                
                if (isConnected) {
                    // Network is available - ensure NetworkMonitorService is running
                    ensureNetworkMonitorServiceRunning(context);
                } else {
                    // Network is disconnected
                    Log.d(TAG, "Network disconnected - NetworkMonitorService will handle internally");
                }
                
                // Broadcast network status change to other components
                broadcastNetworkStatusChange(context, isConnected);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error handling network change", e);
        }
    }
    
    /**
     * Ensure NetworkMonitorService is running when network becomes available
     */
    private void ensureNetworkMonitorServiceRunning(Context context) {
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                Intent serviceIntent = new Intent(context, NetworkMonitorService.class);
                serviceIntent.putExtra("restart_reason", "network_available");
                
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent);
                } else {
                    context.startService(serviceIntent);
                }
                
                Log.d(TAG, "NetworkMonitorService restart requested due to network availability");
            } catch (Exception e) {
                Log.e(TAG, "Failed to restart NetworkMonitorService", e);
            }
        }, SERVICE_RESTART_DELAY);
    }
    
    /**
     * Broadcast network status change to other app components
     */
    private void broadcastNetworkStatusChange(Context context, boolean isConnected) {
        try {
            Intent broadcastIntent = new Intent("com.example.brahmastra.NETWORK_STATUS_CHANGED");
            broadcastIntent.putExtra("is_connected", isConnected);
            broadcastIntent.putExtra("timestamp", System.currentTimeMillis());
            
            // Send local broadcast to avoid security issues
            context.sendBroadcast(broadcastIntent);
            
            Log.d(TAG, "Network status broadcast sent - Connected: " + isConnected);
        } catch (Exception e) {
            Log.e(TAG, "Error broadcasting network status change", e);
        }
    }
}