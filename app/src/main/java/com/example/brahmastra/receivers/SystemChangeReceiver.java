package com.example.brahmastra.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.BatteryManager;
import android.util.Log;

/**
 * BroadcastReceiver that listens for various system-level events
 * like time changes, timezone changes, battery status, etc.
 */
public class SystemChangeReceiver extends BroadcastReceiver {
    
    private static final String TAG = "SystemChangeReceiver";
    
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            Log.e(TAG, "Context or Intent is null in onReceive");
            return;
        }
        
        String action = intent.getAction();
        if (action == null) {
            Log.w(TAG, "Action is null in intent");
            return;
        }
        
        Log.d(TAG, "System change detected - Action: " + action);
        
        switch (action) {
            case Intent.ACTION_TIME_CHANGED:
                handleTimeChanged(context);
                break;
                
            case Intent.ACTION_TIMEZONE_CHANGED:
                handleTimezoneChanged(context);
                break;
                
            case Intent.ACTION_DATE_CHANGED:
                handleDateChanged(context);
                break;
                
            case Intent.ACTION_LOCALE_CHANGED:
                handleLocaleChanged(context);
                break;
                
            case Intent.ACTION_BATTERY_CHANGED:
                handleBatteryChanged(context, intent);
                break;
                
            case Intent.ACTION_BATTERY_LOW:
                handleBatteryLow(context);
                break;
                
            case Intent.ACTION_BATTERY_OKAY:
                handleBatteryOkay(context);
                break;
                
            case Intent.ACTION_POWER_CONNECTED:
                handlePowerConnected(context);
                break;
                
            case Intent.ACTION_POWER_DISCONNECTED:
                handlePowerDisconnected(context);
                break;
                
            case Intent.ACTION_CONFIGURATION_CHANGED:
                handleConfigurationChanged(context);
                break;
                
            case Intent.ACTION_SCREEN_OFF:
                handleScreenOff(context);
                break;
                
            case Intent.ACTION_SCREEN_ON:
                handleScreenOn(context);
                break;
                
            default:
                Log.d(TAG, "Unhandled system action: " + action);
                break;
        }
    }
    
    /**
     * Handle time changed event
     */
    private void handleTimeChanged(Context context) {
        Log.d(TAG, "System time changed");
        
        // Broadcast to update time displays
        broadcastTimeUpdate(context, "TIME_CHANGED");
    }
    
    /**
     * Handle timezone changed event
     */
    private void handleTimezoneChanged(Context context) {
        Log.d(TAG, "System timezone changed");
        
        // Broadcast to update time displays
        broadcastTimeUpdate(context, "TIMEZONE_CHANGED");
    }
    
    /**
     * Handle date changed event
     */
    private void handleDateChanged(Context context) {
        Log.d(TAG, "System date changed");
        
        // Broadcast to update date displays
        broadcastTimeUpdate(context, "DATE_CHANGED");
    }
    
    /**
     * Handle locale changed event
     */
    private void handleLocaleChanged(Context context) {
        Log.d(TAG, "System locale changed");
        
        // Broadcast to update UI with new locale (package-scoped)
        Intent broadcastIntent = new Intent("com.example.brahmastra.LOCALE_CHANGED");
        broadcastIntent.setPackage(context.getPackageName());
        broadcastIntent.putExtra("timestamp", System.currentTimeMillis());
        context.sendBroadcast(broadcastIntent);
    }
    
    /**
     * Handle battery status changed
     */
    private void handleBatteryChanged(Context context, Intent intent) {
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        int health = intent.getIntExtra(BatteryManager.EXTRA_HEALTH, -1);
        int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1);
        int temperature = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
        int voltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
        
        float batteryPercent = level * 100 / (float) scale;
        
        boolean isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                           status == BatteryManager.BATTERY_STATUS_FULL;
        
        Log.d(TAG, String.format("Battery changed - Level: %.1f%%, Charging: %s", 
              batteryPercent, isCharging));
        
        // Broadcast battery status (package-scoped)
        Intent broadcastIntent = new Intent("com.example.brahmastra.BATTERY_CHANGED");
        broadcastIntent.setPackage(context.getPackageName());
        broadcastIntent.putExtra("level", level);
        broadcastIntent.putExtra("scale", scale);
        broadcastIntent.putExtra("percentage", batteryPercent);
        broadcastIntent.putExtra("status", status);
        broadcastIntent.putExtra("health", health);
        broadcastIntent.putExtra("plugged", plugged);
        broadcastIntent.putExtra("temperature", temperature);
        broadcastIntent.putExtra("voltage", voltage);
        broadcastIntent.putExtra("is_charging", isCharging);
        broadcastIntent.putExtra("timestamp", System.currentTimeMillis());
        
        context.sendBroadcast(broadcastIntent);
    }
    
    /**
     * Handle battery low event
     */
    private void handleBatteryLow(Context context) {
        Log.w(TAG, "Battery low warning received");
        
        Intent broadcastIntent = new Intent("com.example.brahmastra.BATTERY_LOW");
        broadcastIntent.setPackage(context.getPackageName());
        broadcastIntent.putExtra("timestamp", System.currentTimeMillis());
        context.sendBroadcast(broadcastIntent);
    }
    
    /**
     * Handle battery okay event
     */
    private void handleBatteryOkay(Context context) {
        Log.d(TAG, "Battery okay status received");
        
        Intent broadcastIntent = new Intent("com.example.brahmastra.BATTERY_OKAY");
        broadcastIntent.setPackage(context.getPackageName());
        broadcastIntent.putExtra("timestamp", System.currentTimeMillis());
        context.sendBroadcast(broadcastIntent);
    }
    
    /**
     * Handle power connected event
     */
    private void handlePowerConnected(Context context) {
        Log.d(TAG, "Power connected");
        
        Intent broadcastIntent = new Intent("com.example.brahmastra.POWER_CONNECTED");
        broadcastIntent.setPackage(context.getPackageName());
        broadcastIntent.putExtra("timestamp", System.currentTimeMillis());
        context.sendBroadcast(broadcastIntent);
    }
    
    /**
     * Handle power disconnected event
     */
    private void handlePowerDisconnected(Context context) {
        Log.d(TAG, "Power disconnected");
        
        Intent broadcastIntent = new Intent("com.example.brahmastra.POWER_DISCONNECTED");
        broadcastIntent.setPackage(context.getPackageName());
        broadcastIntent.putExtra("timestamp", System.currentTimeMillis());
        context.sendBroadcast(broadcastIntent);
    }
    
    /**
     * Handle configuration changed event
     */
    private void handleConfigurationChanged(Context context) {
        Log.d(TAG, "Configuration changed");
        
        Intent broadcastIntent = new Intent("com.example.brahmastra.CONFIGURATION_CHANGED");
        broadcastIntent.setPackage(context.getPackageName());
        broadcastIntent.putExtra("timestamp", System.currentTimeMillis());
        context.sendBroadcast(broadcastIntent);
    }
    
    /**
     * Handle screen off event
     */
    private void handleScreenOff(Context context) {
        Log.d(TAG, "Screen turned off");
        
        Intent broadcastIntent = new Intent("com.example.brahmastra.SCREEN_OFF");
        broadcastIntent.setPackage(context.getPackageName());
        broadcastIntent.putExtra("timestamp", System.currentTimeMillis());
        context.sendBroadcast(broadcastIntent);
    }
    
    /**
     * Handle screen on event
     */
    private void handleScreenOn(Context context) {
        Log.d(TAG, "Screen turned on");
        
        Intent broadcastIntent = new Intent("com.example.brahmastra.SCREEN_ON");
        broadcastIntent.setPackage(context.getPackageName());
        broadcastIntent.putExtra("timestamp", System.currentTimeMillis());
        context.sendBroadcast(broadcastIntent);
    }
    
    /**
     * Broadcast time-related updates
     */
    private void broadcastTimeUpdate(Context context, String changeType) {
        Intent broadcastIntent = new Intent("com.example.brahmastra.TIME_UPDATE");
        broadcastIntent.setPackage(context.getPackageName());
        broadcastIntent.putExtra("change_type", changeType);
        broadcastIntent.putExtra("timestamp", System.currentTimeMillis());
        context.sendBroadcast(broadcastIntent);
        
        Log.d(TAG, "Time update broadcast sent - Type: " + changeType);
    }
}