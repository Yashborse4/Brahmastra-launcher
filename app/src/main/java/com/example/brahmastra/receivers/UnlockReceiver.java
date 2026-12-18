package com.example.brahmastra.receivers;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.brahmastra.LoginActivity;

import java.lang.ref.WeakReference;

/**
 * BroadcastReceiver that listens for screen unlock events and launches the login screen
 * if the user is not authenticated.
 */
public class UnlockReceiver extends BroadcastReceiver {
    private static final String TAG = "UnlockReceiver";
    private static final String PREF_NAME = "BrahmastraPrefs";
    private static final String KEY_IS_LOGGED_IN = "isLoggedIn";
    
    // Using WeakReference to prevent memory leaks
    private WeakReference<Context> weakContext;
    // Flag to prevent multiple simultaneous launches
    private static boolean isLaunching = false;
    // Synchronization lock object
    private static final Object LAUNCH_LOCK = new Object();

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
        
        // Store context in WeakReference to prevent memory leaks
        weakContext = new WeakReference<>(context);
        String action = intent.getAction();
        
        if (action != null && action.equals(Intent.ACTION_USER_PRESENT)) {
            Log.d(TAG, "Screen unlocked, checking login state");
            checkAndLaunchLoginIfNeeded();
        }
    }
    
    /**
     * Checks if user is logged in, and launches login activity if needed
     */
    private void checkAndLaunchLoginIfNeeded() {
        Context context = weakContext.get();
        if (context == null) {
            Log.e(TAG, "Context is null in checkAndLaunchLoginIfNeeded");
            return;
        }
        
        // Prevent multiple launches by using synchronized block and flag
        synchronized (LAUNCH_LOCK) {
            if (isLaunching) {
                Log.d(TAG, "Launch already in progress, skipping");
                return;
            }
            isLaunching = true;
        }
        
        try {
            // Check if device is unlocked
            KeyguardManager keyguardManager = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
            if (keyguardManager != null && !keyguardManager.isKeyguardLocked()) {
                // Check login state
                if (!isUserLoggedIn(context)) {
                    Log.d(TAG, "User not logged in, launching LoginActivity");
                    launchLoginActivity(context);
                } else {
                    Log.d(TAG, "User already logged in, not launching LoginActivity");
                }
            } else {
                Log.d(TAG, "Device is still locked or keyguard manager is null");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in checkAndLaunchLoginIfNeeded", e);
        } finally {
            // Reset flag after a delay to prevent rapid consecutive attempts
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                synchronized (LAUNCH_LOCK) {
                    isLaunching = false;
                }
            }, 1000);
        }
    }
    
    /**
     * Check if user is logged in by reading SharedPreferences
     */
    private boolean isUserLoggedIn(Context context) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            return prefs.getBoolean(KEY_IS_LOGGED_IN, false);
        } catch (Exception e) {
            Log.e(TAG, "Error checking login state", e);
            return false;
        }
    }
    
    /**
     * Launch the login activity with appropriate flags
     */
    private void launchLoginActivity(Context context) {
        try {
            // Clear login state first
            clearLoginState(context);
            
            // Create intent with appropriate flags
            Intent loginIntent = new Intent(context, LoginActivity.class);
            loginIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | 
                                Intent.FLAG_ACTIVITY_CLEAR_TOP | 
                                Intent.FLAG_ACTIVITY_CLEAR_TASK);
            loginIntent.putExtra("from_unlock", true);
            
            // Post to main thread with slight delay to prevent ANRs
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                try {
                    context.startActivity(loginIntent);
                    Log.d(TAG, "LoginActivity launched successfully");
                } catch (Exception e) {
                    Log.e(TAG, "Failed to launch LoginActivity", e);
                }
            }, 300);
        } catch (Exception e) {
            Log.e(TAG, "Error launching LoginActivity", e);
            synchronized (LAUNCH_LOCK) {
                isLaunching = false;
            }
        }
    }
    
    /**
     * Clear login state to force login screen
     */
    private void clearLoginState(Context context) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
            SharedPreferences.Editor editor = prefs.edit();
            editor.putBoolean(KEY_IS_LOGGED_IN, false);
            editor.apply();
            Log.d(TAG, "Login state cleared");
        } catch (Exception e) {
            Log.e(TAG, "Error clearing login state", e);
        }
    }
} 