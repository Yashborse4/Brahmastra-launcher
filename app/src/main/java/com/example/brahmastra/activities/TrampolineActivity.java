package com.example.brahmastra.activities;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;

import com.example.brahmastra.AdminDashboardActivity;
import com.example.brahmastra.BuildConfig;
import com.example.brahmastra.utils.AuthNavigator;
import com.example.brahmastra.MainActivity;
import com.example.brahmastra.ModernLauncherActivity;
import com.example.brahmastra.utils.SessionManager;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Transparent trampoline activity for Android 14+ background launch workaround
 * 
 * Android 14 introduced BackgroundActivityStartException when starting activities
 * from background (e.g., ACTION_BOOT_COMPLETED). This transparent activity serves
 * as a trampoline - it starts briefly, then immediately finishes, allowing the
 * next startActivity() call to succeed.
 * 
 * Usage:
 * 1. Start this activity from background context
 * 2. This activity finishes immediately (0ms lifetime)
 * 3. Next startActivity() call works without exception
 */
public class TrampolineActivity extends Activity {
    
    private static final String TAG = "TrampolineActivity";
    private static final Set<String> ALLOWED_TARGET_ACTIVITIES = new HashSet<>(Arrays.asList(
            ModernLauncherActivity.class.getName(),
            MainActivity.class.getName(),
            AdminDashboardActivity.class.getName()
    ));
    
    // Intent extras
    public static final String EXTRA_TARGET_ACTIVITY = "target_activity";
    public static final String EXTRA_TARGET_INTENT = "target_intent";
    public static final String EXTRA_FINISH_TASK = "finish_task";
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        Log.d(TAG, "TrampolineActivity created (Android " + Build.VERSION.SDK_INT + ")");

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    this::finishAndRemoveTask
            );
        }

        // Handle different trampoline modes
        handleTrampolineMode();
        
        // Note: finishTrampoline() is now called inside launch methods after startActivity()
    }
    
    private void handleTrampolineMode() {
        Intent intent = getIntent();
        if (intent == null) {
            Log.d(TAG, "Basic trampoline mode - no specific action");
            return;
        }
        
        // Check if we should launch a specific target activity
        String targetActivity = intent.getStringExtra(EXTRA_TARGET_ACTIVITY);
        Intent targetIntent = intent.getParcelableExtra(EXTRA_TARGET_INTENT);
        
        if (targetIntent != null) {
            Log.d(TAG, "Launching target intent from trampoline");
            launchTargetIntent(targetIntent);
        } else if (targetActivity != null) {
            Log.d(TAG, "Launching target activity: " + targetActivity);
            launchTargetActivity(targetActivity);
        } else {
            Log.d(TAG, "Default trampoline - launching main activity");
            launchMainActivity();
        }
    }
    
    private void launchTargetIntent(Intent targetIntent) {
        try {
            if (targetIntent.getComponent() == null
                    || !getPackageName().equals(targetIntent.getComponent().getPackageName())
                    || !ALLOWED_TARGET_ACTIVITIES.contains(targetIntent.getComponent().getClassName())) {
                Log.w(TAG, "Blocked disallowed trampoline target intent: " + targetIntent.getComponent());
                launchMainActivity();
                return;
            }
            // Ensure proper flags for activity launch
            targetIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

            // Launch on next frame to ensure trampoline effect
            runOnUiThread(() -> {
                try {
                    startActivity(targetIntent);
                    Log.d(TAG, "Target intent launched successfully");
                    // Finish after starting activity to prevent IllegalStateException
                    finishTrampoline();
                } catch (Exception e) {
                    Log.e(TAG, "Failed to launch target intent", e);
                    // Fallback to main activity
                    launchMainActivity();
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Error preparing target intent launch", e);
            launchMainActivity();
        }
    }

    private void launchTargetActivity(String targetActivity) {
        if (!ALLOWED_TARGET_ACTIVITIES.contains(targetActivity)
                && !AuthNavigator.isLoginActivityClassName(targetActivity)) {
            Log.w(TAG, "Blocked disallowed trampoline target activity: " + targetActivity);
            launchMainActivity();
            return;
        }
        try {
            Class<?> activityClass = Class.forName(targetActivity);
            Intent intent = new Intent(this, activityClass);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

            // Launch on next frame
            runOnUiThread(() -> {
                try {
                    startActivity(intent);
                    Log.d(TAG, "Target activity launched: " + targetActivity);
                    // Finish after starting activity to prevent IllegalStateException
                    finishTrampoline();
                } catch (Exception e) {
                    Log.e(TAG, "Failed to launch target activity: " + targetActivity, e);
                    launchMainActivity();
                }
            });
        } catch (ClassNotFoundException e) {
            Log.e(TAG, "Target activity class not found: " + targetActivity, e);
            launchMainActivity();
        }
    }

    private void launchMainActivity() {
        try {
            boolean setupComplete = getSharedPreferences("SetupPrefs", MODE_PRIVATE)
                    .getBoolean("isSetupComplete", false);
            Class<?> target;
            if (!AuthNavigator.isLoginRequired()) {
                target = ModernLauncherActivity.class;
            } else if (!setupComplete) {
                target = MainActivity.class;
            } else {
                target = AuthNavigator.getLoginOrLauncherClass(this);
            }
            Intent mainIntent = new Intent(this, target);
            mainIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            
            // Launch on next frame
            runOnUiThread(() -> {
                try {
                    startActivity(mainIntent);
                    Log.d(TAG, "Target kiosk activity launched from trampoline: " + target.getSimpleName());
                    // Finish after starting activity to prevent IllegalStateException
                    finishTrampoline();
                } catch (Exception e) {
                    Log.e(TAG, "Failed to launch target activity from trampoline", e);
                    // Still finish even on failure
                    finishTrampoline();
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Error launching kiosk activity", e);
            // Finish on error
            finishTrampoline();
        }
    }
    
    private void finishTrampoline() {
        boolean finishTask = getIntent().getBooleanExtra(EXTRA_FINISH_TASK, true);
        
        if (finishTask) {
            // Remove from recent tasks list
            finishAndRemoveTask();
            Log.d(TAG, "Trampoline finished and removed from task");
        } else {
            // Just finish normally
            finish();
            Log.d(TAG, "Trampoline finished");
        }
    }
    
    @Override
    protected void onResume() {
        super.onResume();
        // Ensure we finish even if onCreate didn't complete properly
        if (!isFinishing()) {
            Log.w(TAG, "Trampoline still running in onResume - forcing finish");
            finishAndRemoveTask();
        }
    }
    
    /**
     * Static helper to create trampoline intent for main activity
     */
    public static Intent createTrampolineIntent(android.content.Context context) {
        Intent intent = new Intent(context, TrampolineActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        return intent;
    }
    
    /**
     * Static helper to create trampoline intent for specific target
     */
    public static Intent createTrampolineIntent(android.content.Context context, Intent targetIntent) {
        Intent trampolineIntent = new Intent(context, TrampolineActivity.class);
        trampolineIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        trampolineIntent.putExtra(EXTRA_TARGET_INTENT, targetIntent);
        return trampolineIntent;
    }
    
    /**
     * Static helper to create trampoline intent for specific activity class
     */
    public static Intent createTrampolineIntent(android.content.Context context, String targetActivityClass) {
        Intent trampolineIntent = new Intent(context, TrampolineActivity.class);
        trampolineIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        trampolineIntent.putExtra(EXTRA_TARGET_ACTIVITY, targetActivityClass);
        return trampolineIntent;
    }
    
    /**
     * Check if trampoline is needed for current Android version
     */
    public static boolean isTrampolineNeeded() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE; // Android 14+
    }
    
    /**
     * Enhanced check considering background restrictions
     */
    public static boolean isTrampolineNeededEnhanced(android.content.Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Android 14+ always needs trampoline for background launches
            return true;
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Android 10+ may need trampoline depending on background restrictions
            try {
                android.app.ActivityManager am = (android.app.ActivityManager) 
                    context.getSystemService(android.content.Context.ACTIVITY_SERVICE);
                if (am != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    // Check if app is in background
                    android.app.ActivityManager.RunningAppProcessInfo myProcess = 
                        new android.app.ActivityManager.RunningAppProcessInfo();
                    android.app.ActivityManager.getMyMemoryState(myProcess);
                    return myProcess.importance != android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND;
                }
            } catch (Exception e) {
                Log.w(TAG, "Could not check background state", e);
                return true; // Err on the side of caution
            }
        }
        return false;
    }
    
    /**
     * Launch activity with automatic trampoline handling
     */
    public static void launchActivitySafely(android.content.Context context, Intent targetIntent) {
        if (isTrampolineNeeded()) {
            Log.d(TAG, "Using trampoline for Android 14+ background launch");
            Intent trampolineIntent = createTrampolineIntent(context, targetIntent);
            context.startActivity(trampolineIntent);
        } else {
            Log.d(TAG, "Direct activity launch (pre-Android 14)");
            targetIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(targetIntent);
        }
    }
    
    /**
     * Enhanced activity launching with retry mechanism
     */
    public static boolean launchActivitySafelyEnhanced(android.content.Context context, Intent targetIntent, int maxRetries) {
        for (int attempt = 0; attempt < maxRetries; attempt++) {
            try {
                if (isTrampolineNeededEnhanced(context)) {
                    Log.d(TAG, "Using enhanced trampoline (attempt " + (attempt + 1) + ")");
                    Intent trampolineIntent = createTrampolineIntent(context, targetIntent);
                    
                    // Add additional flags for robustness
                    trampolineIntent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
                    trampolineIntent.addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
                    
                    context.startActivity(trampolineIntent);
                } else {
                    Log.d(TAG, "Direct activity launch with enhanced flags");
                    targetIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    targetIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    context.startActivity(targetIntent);
                }
                
                Log.i(TAG, "Activity launch successful on attempt " + (attempt + 1));
                return true;
                
            } catch (android.content.ActivityNotFoundException e) {
                Log.e(TAG, "Activity not found on attempt " + (attempt + 1), e);
                return false; // Don't retry for missing activities
                
            } catch (SecurityException e) {
                Log.w(TAG, "Security exception on attempt " + (attempt + 1) + ": " + e.getMessage());
                if (attempt == maxRetries - 1) {
                    return false;
                }
                
                // Wait briefly before retry
                try {
                    Thread.sleep(100 * (attempt + 1)); // Increasing delay
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return false;
                }
                
            } catch (Exception e) {
                Log.w(TAG, "General exception on attempt " + (attempt + 1) + ": " + e.getMessage());
                if (attempt == maxRetries - 1) {
                    return false;
                }
            }
        }
        
        return false;
    }
    
    /**
     * Special method for boot receiver launches
     */
    public static void launchFromBootReceiver(android.content.Context context, Intent targetIntent) {
        Log.d(TAG, "Boot receiver launch requested (Android " + Build.VERSION.SDK_INT + ")");
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Android 14+ requires trampoline for boot receiver
            Intent trampolineIntent = createTrampolineIntent(context, targetIntent);
            
            // Add boot-specific flags
            trampolineIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            trampolineIntent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
            trampolineIntent.addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
            trampolineIntent.putExtra(EXTRA_FINISH_TASK, true);
            
            try {
                context.startActivity(trampolineIntent);
                Log.i(TAG, "Boot receiver trampoline launched successfully");
            } catch (Exception e) {
                Log.e(TAG, "Boot receiver trampoline launch failed", e);
                // Fallback: try to start a service instead
                tryServiceFallback(context);
            }
        } else {
            // Pre-Android 14: direct launch should work
            try {
                targetIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(targetIntent);
                Log.i(TAG, "Direct boot receiver launch successful");
            } catch (Exception e) {
                Log.e(TAG, "Direct boot receiver launch failed", e);
                tryServiceFallback(context);
            }
        }
    }
    
    /**
     * Fallback to service start if activity launch fails
     */
    private static void tryServiceFallback(android.content.Context context) {
        try {
            // Try to start persistence service as fallback
            Class<?> serviceClass = Class.forName("com.example.brahmastra.services.KioskPersistenceService");
            Intent serviceIntent = new Intent(context, serviceClass);
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent);
            } else {
                context.startService(serviceIntent);
            }
            
            Log.i(TAG, "Service fallback successful");
        } catch (Exception e) {
            Log.e(TAG, "Service fallback also failed", e);
        }
    }
    
    /**
     * Get debug information about trampoline usage
     */
    public static String getTrampolineDebugInfo(android.content.Context context) {
        StringBuilder info = new StringBuilder("Trampoline Debug Info:\n");
        info.append("• Android Version: ").append(Build.VERSION.SDK_INT).append("\n");
        info.append("• Trampoline Needed: ").append(isTrampolineNeeded() ? "Yes" : "No").append("\n");
        info.append("• Enhanced Check: ").append(isTrampolineNeededEnhanced(context) ? "Yes" : "No").append("\n");
        info.append("• Manufacturer: ").append(Build.MANUFACTURER).append("\n");
        info.append("• Model: ").append(Build.MODEL);
        
        return info.toString();
    }
}