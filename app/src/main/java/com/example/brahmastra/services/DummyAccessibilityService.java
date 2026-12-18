package com.example.brahmastra.services;

import android.accessibilityservice.AccessibilityService;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;

/**
 * Dummy accessibility service for Android 14 protection
 * 
 * Android 14 kills overlays if you declare BIND_ACCESSIBILITY_SERVICE permission
 * but don't export an accessibility service. This dummy service prevents that issue.
 * 
 * This service is NEVER actually enabled by users - it exists solely to prevent
 * the system from killing overlays due to the permission declaration.
 */
public class DummyAccessibilityService extends AccessibilityService {
    
    private static final String TAG = "DummyAccessibilityService";
    
    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // This method will never be called since the service is never enabled
        // But we need to implement it because it's abstract
        Log.d(TAG, "onAccessibilityEvent (should never be called)");
    }
    
    @Override
    public void onInterrupt() {
        // This method will never be called since the service is never enabled
        // But we need to implement it because it's abstract
        Log.d(TAG, "onInterrupt (should never be called)");
    }
    
    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "DummyAccessibilityService created (but should never be enabled)");
    }
    
    @Override
    public void onDestroy() {
        Log.d(TAG, "DummyAccessibilityService destroyed");
        super.onDestroy();
    }
    
    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        Log.w(TAG, "DummyAccessibilityService connected - this should not happen!");
        
        // If somehow this service gets enabled, disable it immediately
        disableSelf();
    }
    
    /**
     * Check if this dummy service is (incorrectly) enabled
     */
    public static boolean isDummyServiceEnabled(android.content.Context context) {
        try {
            android.provider.Settings.Secure.getString(
                context.getContentResolver(),
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            );
            
            String enabledServices = android.provider.Settings.Secure.getString(
                context.getContentResolver(),
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            );
            
            if (enabledServices != null) {
                return enabledServices.contains(DummyAccessibilityService.class.getName());
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not check if dummy service is enabled", e);
        }
        
        return false;
    }
    
    /**
     * Get warning message if dummy service is enabled
     */
    public static String getWarningMessage(android.content.Context context) {
        if (isDummyServiceEnabled(context)) {
            return "⚠️ WARNING: Dummy accessibility service is enabled. This is not intended for production use. Please disable it in Settings → Accessibility.";
        }
        return null;
    }
}