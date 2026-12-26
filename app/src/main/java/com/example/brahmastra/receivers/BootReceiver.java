package com.example.brahmastra.receivers;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.UserManager;
import android.util.Log;

import com.example.brahmastra.ModernLauncherActivity;
import com.example.brahmastra.services.NetworkMonitorService;
import com.example.brahmastra.initializers.BootInitializer;

import java.lang.ref.WeakReference;

/**
 * BroadcastReceiver that listens for boot completed events and starts
 * necessary services and activities when the device boots up.
 */
public class BootReceiver extends BroadcastReceiver {
    private static final String TAG = "BootReceiver";
    private static final String PREF_NAME = "BrahmastraPrefs";
    private static final String KEY_IS_LOGGED_IN = "isLoggedIn";
    private static final String KEY_IS_ADMIN = "isAdmin";
    
    // Delay before starting services/activities to ensure system is ready
    private static final long SERVICE_START_DELAY = 1000; // 3 seconds
    private static final long LOGIN_START_DELAY = 400; // 5 seconds
    
    // Flag to prevent multiple starts
    private static boolean isStartingServices = false;
    private static final Object START_LOCK = new Object();

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null) {
            Log.e(TAG, "Context is null in onReceive");
            return;
        }
        
        if (intent == null) {
            Log.e(TAG, "Intent is null in onReceive");
            return;
        }
        
        String action = intent.getAction();
        
        // Process boot completed / quickboot / reboot / package replaced intents
        if (action != null && (action.equals(Intent.ACTION_BOOT_COMPLETED)
                || action.equals(Intent.ACTION_REBOOT)
                || action.equals("android.intent.action.QUICKBOOT_POWERON")
                || action.equals(Intent.ACTION_MY_PACKAGE_REPLACED))) {
            Log.d(TAG, "Boot/restart completed detected: " + action);

            UserManager userManager = (UserManager) context.getSystemService(Context.USER_SERVICE);
            if (userManager != null && !userManager.isUserUnlocked()) {
                Log.w(TAG, "User credential-encrypted storage is locked; deferring boot initialization until unlock");
                return;
            }

            // Start services and activities with proper delays
            handleBootCompleted(context);
        }
    }
    
    /**
     * Handle boot completed by using BootInitializer for comprehensive initialization
     */
    private void handleBootCompleted(Context context) {
        synchronized (START_LOCK) {
            if (isStartingServices) {
                Log.d(TAG, "Already starting services, ignoring duplicate request");
                return;
            }
            isStartingServices = true;
        }
        
        try {
            Log.d(TAG, "Starting comprehensive boot initialization...");
            
            // Use BootInitializer for comprehensive initialization
            BootInitializer bootInitializer = new BootInitializer(context);
            bootInitializer.initializeOnBoot();
            
            Log.d(TAG, "Boot initialization handed over to BootInitializer");
            
        } catch (Exception e) {
            Log.e(TAG, "Error during boot initialization", e);
            
            // Fallback to basic initialization
            try {
                Log.w(TAG, "Attempting fallback initialization...");
                fallbackBootInitialization(context);
            } catch (Exception fallbackError) {
                Log.e(TAG, "Fallback initialization also failed", fallbackError);
            }
        } finally {
            synchronized (START_LOCK) {
                isStartingServices = false;
            }
        }
    }
    
    /**
     * Fallback boot initialization if BootInitializer fails
     */
    private void fallbackBootInitialization(Context context) {
        try {
            // Clear login state
            SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            SharedPreferences.Editor editor = prefs.edit();
            editor.putBoolean(KEY_IS_LOGGED_IN, false);
            editor.putBoolean(KEY_IS_ADMIN, false);
            editor.apply();
            
            // Start launcher activity with delay
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                try {
                    Intent launcherIntent = new Intent(context, ModernLauncherActivity.class);
                    launcherIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | 
                                        Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    launcherIntent.putExtra("from_boot_fallback", true);
                    context.startActivity(launcherIntent);
                    Log.d(TAG, "Fallback launcher started");
                } catch (Exception e) {
                    Log.e(TAG, "Failed to start fallback launcher", e);
                }
            }, LOGIN_START_DELAY);
            
        } catch (Exception e) {
            Log.e(TAG, "Error in fallback initialization", e);
        }
    }
} 