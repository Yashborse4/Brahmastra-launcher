package com.example.brahmastra.utils;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;

/**
 * Comprehensive Status Bar Controller for Android 13+ devices
 * Implements multiple approaches for hiding the status bar with proper error handling
 */
public class StatusBarController {
    private static final String TAG = "StatusBarController";
    
    // Status bar hiding result constants
    public static final int SUCCESS_DEVICE_POLICY = 1;
    public static final int SUCCESS_IMMERSIVE_MODE = 2;
    public static final int SUCCESS_WINDOW_INSETS = 3;
    public static final int FAILURE_NOT_DEVICE_OWNER = -1;
    public static final int FAILURE_SECURITY_EXCEPTION = -2;
    public static final int FAILURE_UNSUPPORTED_VERSION = -3;
    public static final int FAILURE_GENERIC_ERROR = -4;
    
    /**
     * Attempts to hide the status bar using the most appropriate method
     * @param activity The activity context
     * @return Result code indicating success or failure type
     */
    public static int hideStatusBar(Activity activity) {
        if (activity == null) {
            Log.e(TAG, "Activity is null");
            return FAILURE_GENERIC_ERROR;
        }
        
        Log.d(TAG, "Attempting to hide status bar on Android " + Build.VERSION.SDK_INT);
        
        // Try comprehensive approach that combines multiple methods
        return hideStatusBarComprehensive(activity);
    }
    
    /**
     * Force hide status bar for Android 13+ with multiple fallback methods
     * This method ensures the status bar is hidden regardless of device state
     * @param activity The activity context
     * @return true if successful, false otherwise
     */
    public static boolean forceHideStatusBarAndroid13Plus(Activity activity) {
        if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return false;
        }
        
        try {
            Window window = activity.getWindow();
            if (window != null) {
                UiPolishUtils.applyShortEdgesCutoutMode(window);
                // Method 1: WindowInsetsController (Android 11+) with null checks
                try {
                    WindowInsetsController insetsController = window.getInsetsController();
                    if (insetsController != null) {
                        insetsController.hide(WindowInsets.Type.statusBars());
                        insetsController.setSystemBarsBehavior(
                            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        );
                        Log.d(TAG, "Status bar hidden using WindowInsetsController");
                        return true;
                    }
                } catch (Exception e) {
                    Log.w(TAG, "WindowInsetsController method failed, trying fallback", e);
                }
                
                // Method 2: Window flags
                window.setFlags(
                    WindowManager.LayoutParams.FLAG_FULLSCREEN,
                    WindowManager.LayoutParams.FLAG_FULLSCREEN
                );
                window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
                
                // Method 3: Decor view system UI visibility
                View decorView = window.getDecorView();
                if (decorView != null) {
                    decorView.setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN |
                        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
                        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    );
                }
                
                // Method 4: Window insets
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    window.setDecorFitsSystemWindows(false);
                }
                
                Log.d(TAG, "Status bar hidden using comprehensive Android 13+ approach");
                return true;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in forceHideStatusBarAndroid13Plus", e);
        }
        
        return false;
    }
    
    /**
     * Android 13+ specific status bar hiding
     */
    @RequiresApi(api = Build.VERSION_CODES.TIRAMISU)
    private static int hideStatusBarAndroid13Plus(Activity activity) {
        try {
            Window window = activity.getWindow();
            if (window == null) {
                return FAILURE_GENERIC_ERROR;
            }
            
            // Use WindowInsetsController for Android 13+
            WindowInsetsController insetsController = window.getDecorView().getWindowInsetsController();
            if (insetsController != null) {
                insetsController.setSystemBarsBehavior(
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                );
                insetsController.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                return SUCCESS_WINDOW_INSETS;
            }
            
            // Fallback to existing legacy methods
            return hideStatusBarLegacy(activity);
            
        } catch (Exception e) {
            Log.e(TAG, "Error hiding status bar on Android 13+", e);
            return FAILURE_GENERIC_ERROR;
        }
    }
    
    /**
     * Android 11-12 specific status bar hiding
     */
    @RequiresApi(api = Build.VERSION_CODES.R)
    private static int hideStatusBarAndroid11Plus(Activity activity) {
        try {
            Window window = activity.getWindow();
            if (window == null) {
                return FAILURE_GENERIC_ERROR;
            }
            
            // Use WindowInsetsControllerCompat for consistent behavior
            WindowInsetsControllerCompat insetsController = 
                new WindowInsetsControllerCompat(window, window.getDecorView());
            
            insetsController.setSystemBarsBehavior(
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            );
            insetsController.hide(WindowInsetsCompat.Type.statusBars() | 
                                WindowInsetsCompat.Type.navigationBars());
            
            return SUCCESS_WINDOW_INSETS;
            
        } catch (Exception e) {
            Log.e(TAG, "Error hiding status bar on Android 11-12", e);
            return FAILURE_GENERIC_ERROR;
        }
    }
    
    /**
     * Legacy status bar hiding for older Android versions
     */
    private static int hideStatusBarLegacy(Activity activity) {
        // Try Device Policy Manager first (most robust for Android 13+)
        int devicePolicyResult = tryDevicePolicyStatusBarHiding(activity);
        if (devicePolicyResult > 0) {
            Log.i(TAG, "Successfully hid status bar using Device Policy Manager");
            return devicePolicyResult;
        }
        
        // Try WindowInsetsController for Android 11+ (API 30+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            int windowInsetsResult = tryWindowInsetsController(activity);
            if (windowInsetsResult > 0) {
                Log.i(TAG, "Successfully hid status bar using WindowInsetsController");
                return windowInsetsResult;
            }
        }
        
        // Try WindowInsetsControllerCompat (AndroidX compatibility)
        int windowInsetsCompatResult = tryWindowInsetsControllerCompat(activity);
        if (windowInsetsCompatResult > 0) {
            Log.i(TAG, "Successfully hid status bar using WindowInsetsControllerCompat");
            return windowInsetsCompatResult;
        }
        
        // Fallback to legacy immersive mode
        int immersiveResult = tryLegacyImmersiveMode(activity);
        if (immersiveResult > 0) {
            Log.i(TAG, "Successfully hid status bar using legacy immersive mode");
            return immersiveResult;
        }
        
        Log.w(TAG, "All status bar hiding methods failed");
        return FAILURE_GENERIC_ERROR;
    }
    
    /**
     * Comprehensive approach that combines multiple methods for maximum effectiveness
     */
    private static int hideStatusBarComprehensive(Activity activity) {
        try {
            Window window = activity.getWindow();
            if (window == null) {
                Log.e(TAG, "Window is null");
                return FAILURE_GENERIC_ERROR;
            }
            UiPolishUtils.applyShortEdgesCutoutMode(window);
            
            // Step 1: Set up window flags for fullscreen
            window.setFlags(
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN
            );
            window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            
            // Step 2: For Android 11+ (API 30+), use WindowInsetsController
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    window.setDecorFitsSystemWindows(false);
                    WindowInsetsController insetsController = window.getInsetsController();
                    if (insetsController != null) {
                        insetsController.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                        insetsController.setSystemBarsBehavior(
                            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        );
                        Log.d(TAG, "WindowInsetsController applied");
                    }
                } catch (Exception e) {
                    Log.w(TAG, "WindowInsetsController failed: " + e.getMessage());
                }
            }
            
            // Step 3: Use WindowInsetsControllerCompat as fallback
            try {
                View decorView = window.getDecorView();
                WindowInsetsControllerCompat compatController = ViewCompat.getWindowInsetsController(decorView);
                if (compatController != null) {
                    compatController.hide(WindowInsetsCompat.Type.statusBars() | WindowInsetsCompat.Type.navigationBars());
                    compatController.setSystemBarsBehavior(
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    );
                    Log.d(TAG, "WindowInsetsControllerCompat applied");
                }
            } catch (Exception e) {
                Log.w(TAG, "WindowInsetsControllerCompat failed: " + e.getMessage());
            }
            
            // Step 4: Apply legacy immersive flags (works on all versions)
            try {
                View decorView = window.getDecorView();
                if (decorView != null) {
                    int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
                    
                    decorView.setSystemUiVisibility(flags);
                    Log.d(TAG, "Legacy immersive flags applied");
                    
                    // Set up system UI visibility change listener to reapply flags
                    decorView.setOnSystemUiVisibilityChangeListener(visibility -> {
                        if ((visibility & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0) {
                            // Status bar is visible, hide it again
                            decorView.setSystemUiVisibility(flags);
                            Log.d(TAG, "Reapplied immersive flags after system UI change");
                        }
                    });
                }
            } catch (Exception e) {
                Log.w(TAG, "Legacy immersive mode failed: " + e.getMessage());
            }
            
            // Step 5: Try Device Policy Manager if we're device owner (Android 13+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                try {
                    DevicePolicyManager dpm = (DevicePolicyManager) activity.getSystemService(Context.DEVICE_POLICY_SERVICE);
                    if (dpm != null && dpm.isDeviceOwnerApp(activity.getPackageName())) {
                        ComponentName adminComponent = new ComponentName(activity, BrahmastraDeviceAdminReceiver.class);
                        dpm.setStatusBarDisabled(adminComponent, true);
                        Log.d(TAG, "DevicePolicyManager status bar disabled");
                        return SUCCESS_DEVICE_POLICY;
                    }
                } catch (Exception e) {
                    Log.w(TAG, "DevicePolicyManager failed: " + e.getMessage());
                }
            }
            
            Log.d(TAG, "Comprehensive status bar hiding applied");
            return SUCCESS_IMMERSIVE_MODE;
            
        } catch (Exception e) {
            Log.e(TAG, "Error in comprehensive status bar hiding", e);
            return FAILURE_GENERIC_ERROR;
        }
    }
    
    /**
     * Attempts to hide status bar using DevicePolicyManager.setStatusBarDisabled()
     * This is the most robust method for Android 13+ but requires device owner status
     */
    private static int tryDevicePolicyStatusBarHiding(Context context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) { // Android 13+
                DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
                
                if (dpm == null) {
                    Log.w(TAG, "DevicePolicyManager is null");
                    return FAILURE_GENERIC_ERROR;
                }
                
                if (!dpm.isDeviceOwnerApp(context.getPackageName())) {
                    Log.w(TAG, "App is not the device owner - cannot use DevicePolicyManager.setStatusBarDisabled()");
                    return FAILURE_NOT_DEVICE_OWNER;
                }
                
                ComponentName adminComponent = new ComponentName(context, BrahmastraDeviceAdminReceiver.class);
                
                // Hide the status bar
                dpm.setStatusBarDisabled(adminComponent, true);
                Log.d(TAG, "Status bar successfully disabled using DevicePolicyManager");
                return SUCCESS_DEVICE_POLICY;
                
            } else {
                Log.d(TAG, "DevicePolicyManager.setStatusBarDisabled() not supported on this Android version");
                return FAILURE_UNSUPPORTED_VERSION;
            }
        } catch (SecurityException e) {
            Log.e(TAG, "SecurityException when trying to hide status bar with DevicePolicyManager: " + e.getMessage());
            return FAILURE_SECURITY_EXCEPTION;
        } catch (Exception e) {
            Log.e(TAG, "Error hiding status bar with DevicePolicyManager: " + e.getMessage(), e);
            return FAILURE_GENERIC_ERROR;
        }
    }
    
    /**
     * Attempts to hide status bar using WindowInsetsController (Android 11+)
     */
    private static int tryWindowInsetsController(Activity activity) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Window window = activity.getWindow();
                if (window == null) {
                    Log.e(TAG, "Window is null");
                    return FAILURE_GENERIC_ERROR;
                }
                
                window.setDecorFitsSystemWindows(false);
                WindowInsetsController controller = window.getInsetsController();
                
                if (controller != null) {
                    controller.hide(WindowInsets.Type.statusBars());
                    controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    Log.d(TAG, "Status bar hidden using WindowInsetsController");
                    return SUCCESS_WINDOW_INSETS;
                } else {
                    Log.w(TAG, "WindowInsetsController is null");
                    return FAILURE_GENERIC_ERROR;
                }
            } else {
                return FAILURE_UNSUPPORTED_VERSION;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error hiding status bar with WindowInsetsController: " + e.getMessage(), e);
            return FAILURE_GENERIC_ERROR;
        }
    }
    
    /**
     * Attempts to hide status bar using WindowInsetsControllerCompat (AndroidX)
     */
    private static int tryWindowInsetsControllerCompat(Activity activity) {
        try {
            Window window = activity.getWindow();
            View decorView = window.getDecorView();
            
            if (decorView == null) {
                Log.e(TAG, "DecorView is null");
                return FAILURE_GENERIC_ERROR;
            }
            
            WindowInsetsControllerCompat controller = ViewCompat.getWindowInsetsController(decorView);
            
            if (controller != null) {
                controller.hide(WindowInsetsCompat.Type.statusBars());
                controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                Log.d(TAG, "Status bar hidden using WindowInsetsControllerCompat");
                return SUCCESS_WINDOW_INSETS;
            } else {
                Log.w(TAG, "WindowInsetsControllerCompat is null");
                return FAILURE_GENERIC_ERROR;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error hiding status bar with WindowInsetsControllerCompat: " + e.getMessage(), e);
            return FAILURE_GENERIC_ERROR;
        }
    }
    
    /**
     * Fallback method using legacy immersive mode
     */
    @SuppressWarnings("deprecation")
    private static int tryLegacyImmersiveMode(Activity activity) {
        try {
            Window window = activity.getWindow();
            View decorView = window.getDecorView();
            
            if (decorView == null) {
                Log.e(TAG, "DecorView is null for legacy immersive mode");
                return FAILURE_GENERIC_ERROR;
            }
            
            // Set full screen flags
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            
            decorView.setSystemUiVisibility(flags);
            Log.d(TAG, "Status bar hidden using legacy immersive mode");
            return SUCCESS_IMMERSIVE_MODE;
            
        } catch (Exception e) {
            Log.e(TAG, "Error hiding status bar with legacy immersive mode: " + e.getMessage(), e);
            return FAILURE_GENERIC_ERROR;
        }
    }
    
    /**
     * Attempts to show the status bar (reverses hiding)
     */
    public static boolean showStatusBar(Activity activity) {
        if (activity == null) {
            Log.e(TAG, "Activity is null");
            return false;
        }
        
        boolean success = false;
        
        // Try Device Policy Manager first
        if (tryShowStatusBarDevicePolicy(activity)) {
            success = true;
        }
        
        // Try WindowInsetsController for Android 11+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (tryShowStatusBarWindowInsets(activity)) {
                success = true;
            }
        }
        
        // Try legacy method
        if (tryShowStatusBarLegacy(activity)) {
            success = true;
        }
        
        return success;
    }
    
    private static boolean tryShowStatusBarDevicePolicy(Context context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
                
                if (dpm != null && dpm.isDeviceOwnerApp(context.getPackageName())) {
                    ComponentName adminComponent = new ComponentName(context, BrahmastraDeviceAdminReceiver.class);
                    dpm.setStatusBarDisabled(adminComponent, false);
                    Log.d(TAG, "Status bar enabled using DevicePolicyManager");
                    return true;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error showing status bar with DevicePolicyManager: " + e.getMessage(), e);
        }
        return false;
    }
    
    private static boolean tryShowStatusBarWindowInsets(Activity activity) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Window window = activity.getWindow();
                window.setDecorFitsSystemWindows(true);
                WindowInsetsController controller = window.getInsetsController();
                
                if (controller != null) {
                    controller.show(WindowInsets.Type.statusBars());
                    Log.d(TAG, "Status bar shown using WindowInsetsController");
                    return true;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error showing status bar with WindowInsetsController: " + e.getMessage(), e);
        }
        return false;
    }
    
    @SuppressWarnings("deprecation")
    private static boolean tryShowStatusBarLegacy(Activity activity) {
        try {
            Window window = activity.getWindow();
            View decorView = window.getDecorView();
            
            if (decorView != null) {
                int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
                
                decorView.setSystemUiVisibility(flags);
                Log.d(TAG, "Status bar shown using legacy method");
                return true;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error showing status bar with legacy method: " + e.getMessage(), e);
        }
        return false;
    }
    
    /**
     * Checks if the app is the device owner
     */
    public static boolean isDeviceOwner(Context context) {
        try {
            DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
            return dpm != null && dpm.isDeviceOwnerApp(context.getPackageName());
        } catch (Exception e) {
            Log.e(TAG, "Error checking device owner status: " + e.getMessage(), e);
            return false;
        }
    }
    
    /**
     * RECOMMENDED: DecorView-aware status bar hiding that waits for view hierarchy to be ready
     * This is the permanent fix that should be used instead of the old methods
     * @param activity The activity context
     */
    public static void hideWhenReady(@NonNull Activity activity) {
        if (activity == null) {
            Log.e(TAG, "Activity is null");
            return;
        }

        // Enforce Device Owner status bar disable when available and kiosk is active
        if (BrahmastraDeviceAdminReceiver.isKioskModeActive(activity)) {
            tryDevicePolicyStatusBarHiding(activity);
        }

        // Post to the DecorView's message queue to ensure view hierarchy is ready
        activity.getWindow().getDecorView().post(() -> {
            try {
                Log.d(TAG, "Hiding status and navigation bars after DecorView is ready on Android " + Build.VERSION.SDK_INT);

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    // Android 11+ (API 30+): Use WindowInsetsController to hide both status & navigation bars
                    Window window = activity.getWindow();
                    window.setDecorFitsSystemWindows(false);
                    WindowInsetsController wic = window.getInsetsController();
                    if (wic != null) {
                        wic.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                        wic.setSystemBarsBehavior(
                            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                        Log.d(TAG, "Status and navigation bars hidden using WindowInsetsController (DecorView ready)");
                    } else {
                        Log.w(TAG, "WindowInsetsController is null even after DecorView ready");
                    }
                } else {
                    // Legacy method for older Android versions
                    Window window = activity.getWindow();
                    window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

                    View decorView = window.getDecorView();
                    if (decorView != null) {
                        decorView.setSystemUiVisibility(
                              View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
                        Log.d(TAG, "Status and navigation bars hidden using legacy flags (DecorView ready)");
                    }
                }

                // Apply additional window flags for better fullscreen experience
                Window window = activity.getWindow();
                UiPolishUtils.applyShortEdgesCutoutMode(window);
                window.setFlags(
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                );
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

            } catch (Exception e) {
                Log.e(TAG, "Error in hideWhenReady after DecorView ready", e);
            }
        });
    }
    
    /**
     * Sets up full screen mode with proper window flags
     */
    public static void setupFullScreenMode(Activity activity) {
        try {
            if (activity == null) {
                Log.e(TAG, "Activity is null in setupFullScreenMode");
                return;
            }
            
            Window window = activity.getWindow();
            if (window == null) {
                Log.e(TAG, "Window is null in setupFullScreenMode");
                return;
            }
            
            // Set window flags for full screen
            window.setFlags(
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            );
            
            // Additional flags for better full screen experience
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            
            Log.d(TAG, "Full screen mode setup completed");
        } catch (Exception e) {
            Log.e(TAG, "Error setting up full screen mode: " + e.getMessage(), e);
        }
    }
    
    /**
     * Gets a human-readable description of the result code
     */
    public static String getResultDescription(int resultCode) {
        switch (resultCode) {
            case SUCCESS_DEVICE_POLICY:
                return "Successfully hidden using Device Policy Manager";
            case SUCCESS_IMMERSIVE_MODE:
                return "Successfully hidden using Immersive Mode";
            case SUCCESS_WINDOW_INSETS:
                return "Successfully hidden using Window Insets Controller";
            case FAILURE_NOT_DEVICE_OWNER:
                return "Failed: App is not the device owner";
            case FAILURE_SECURITY_EXCEPTION:
                return "Failed: Security exception (insufficient permissions)";
            case FAILURE_UNSUPPORTED_VERSION:
                return "Failed: Android version does not support this method";
            case FAILURE_GENERIC_ERROR:
                return "Failed: Generic error occurred";
            default:
                return "Unknown result code: " + resultCode;
        }
    }
}
