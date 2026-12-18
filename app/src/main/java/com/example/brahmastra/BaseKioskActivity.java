package com.example.brahmastra;

import android.os.Bundle;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.brahmastra.utils.SessionManager;
import com.example.brahmastra.utils.StatusBarController;

/**
 * Base activity for all kiosk-mode activities
 * Provides common functionality:
 * - Status bar hiding
 * - Session management
 * - Full-screen mode
 * - Common lifecycle handling
 * 
 * This eliminates 90% of code duplication across activities
 */
public abstract class BaseKioskActivity extends AppCompatActivity {
    
    private static final String TAG = "BaseKioskActivity";
    protected SessionManager sessionManager;
    
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        try {
            // Initialize session manager for all activities
            sessionManager = SessionManager.getInstance(this);
            
            // Log activity creation
            Log.d(TAG, getClass().getSimpleName() + " created");
            
        } catch (Exception e) {
            Log.e(TAG, "Error in BaseKioskActivity onCreate", e);
        }
    }
    
    @Override
    protected void onResume() {
        super.onResume();
        
        try {
            // Hide status bar when activity resumes
            // This is done in onResume to handle all cases:
            // - Activity first start
            // - Returning from another activity
            // - Unlocking device
            StatusBarController.hideWhenReady(this);
            
            // Let child classes perform additional resume operations
            onResumeKiosk();
            
        } catch (Exception e) {
            Log.e(TAG, "Error in BaseKioskActivity onResume", e);
        }
    }
    
    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        
        try {
            if (hasFocus) {
                // Re-apply status bar hiding when window regains focus
                // This handles cases like:
                // - Notification shade was pulled down
                // - System dialog was dismissed
                StatusBarController.hideWhenReady(this);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in BaseKioskActivity onWindowFocusChanged", e);
        }
    }
    
    @Override
    protected void onDestroy() {
        try {
            // Let child classes perform cleanup
            onDestroyKiosk();
            
            Log.d(TAG, getClass().getSimpleName() + " destroyed");
        } catch (Exception e) {
            Log.e(TAG, "Error in BaseKioskActivity onDestroy", e);
        }
        
        super.onDestroy();
    }
    
    /**
     * Validate session and redirect to login if expired
     * Call this in child activity's onResume() if session validation is needed
     * 
     * @return true if session is valid, false if expired (and redirected to login)
     */
    protected boolean validateSessionOrLogout() {
        if (sessionManager != null) {
            return sessionManager.validateSessionAndLogoutIfExpired(this);
        }
        return true; // If session manager is null, allow activity to continue
    }
    
    /**
     * Override this in child classes for additional resume operations
     * Called after status bar is hidden
     */
    protected void onResumeKiosk() {
        // Default: do nothing
        // Child classes can override
    }
    
    /**
     * Override this in child classes for cleanup operations
     * Called before super.onDestroy()
     */
    protected void onDestroyKiosk() {
        // Default: do nothing
        // Child classes can override
    }
    
    /**
     * Helper method to check if this activity requires admin privileges
     * Override in admin-only activities
     */
    protected boolean requiresAdminPrivileges() {
        return false; // Default: no admin required
    }
    
    /**
     * Helper method to check if this activity requires user login
     * Override in activities that need authentication
     */
    protected boolean requiresAuthentication() {
        return false; // Default: no authentication required
    }
}
