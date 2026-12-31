package com.example.brahmastra.utils;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import com.example.brahmastra.BuildConfig;

/**
 * SessionManager handles user session lifecycle including login state,
 * session timeout, and automatic logout after 30 minutes of inactivity.
 */
public class SessionManager {
    
    private static final String TAG = "SessionManager";
    
    // SharedPreferences constants
    private static final String PREF_NAME = "BrahmastraPrefs";
    private static final String KEY_IS_LOGGED_IN = "isLoggedIn";
    private static final String KEY_IS_ADMIN = "isAdmin"; // FIX: Changed from "isUser" to match all other files
    private static final String KEY_EMPLOYEE_NAME = "employee_name";
    private static final String KEY_LOGIN_TIMESTAMP = "login_timestamp";
    private static final String KEY_LAST_ACTIVITY_TIMESTAMP = "last_activity_timestamp";
    
    // Session timeout constants
    private static final long SESSION_TIMEOUT_MS = 30 * 60 * 1000L; // 30 minutes of inactivity
    private static final long ACTIVITY_UPDATE_THRESHOLD_MS = 15_000L; // Throttle activity writes to 15s

    private Context context;
    private SharedPreferences prefs;
    private volatile long lastWrittenActivityMs = 0L;
    private volatile boolean logoutInProgress = false;
    
    // Singleton instance
    private static SessionManager instance;
    
    private SessionManager(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }
    
    /**
     * Get singleton instance of SessionManager
     * @param context Application context
     * @return SessionManager instance
     */
    public static synchronized SessionManager getInstance(Context context) {
        if (instance == null) {
            instance = new SessionManager(context);
        }
        return instance;
    }
    
    /**
     * Create a new user session
     * @param isAdmin Whether the user is an admin
     * @param employeeName Name of the employee
     */
    public void createSession(boolean isAdmin, String employeeName) {
        try {
            long currentTime = System.currentTimeMillis();
            
            SharedPreferences.Editor editor = prefs.edit();
            editor.putBoolean(KEY_IS_LOGGED_IN, true);
            editor.putBoolean(KEY_IS_ADMIN, isAdmin);
            editor.putString(KEY_EMPLOYEE_NAME, employeeName);
            editor.putLong(KEY_LOGIN_TIMESTAMP, currentTime);
            editor.putLong(KEY_LAST_ACTIVITY_TIMESTAMP, currentTime);
            editor.apply();
            lastWrittenActivityMs = currentTime;
            logoutInProgress = false;
            
            Log.i(TAG, "Session created for user: " + employeeName + " (Admin: " + isAdmin + ")");
            Log.d(TAG, "Session will expire at: " + new java.util.Date(currentTime + SESSION_TIMEOUT_MS));
        } catch (Exception e) {
            Log.e(TAG, "Error creating session", e);
        }
    }
    
    /**
     * Check if user is currently logged in with a valid session
     * @return true if logged in and session is valid, false otherwise
     */
    public boolean isLoggedIn() {
        try {
            boolean isLoggedIn = prefs.getBoolean(KEY_IS_LOGGED_IN, false);
            
            if (!isLoggedIn) {
                return false;
            }
            
            // Check if session has expired
            if (isSessionExpired()) {
                Log.i(TAG, "Session has expired, clearing login state");
                clearSession();
                return false;
            }
            
            // Update last activity timestamp if enough time has passed
            updateLastActivity();
            
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error checking login state", e);
            return false;
        }
    }
    
    /**
     * Check if the current session has expired
     * @return true if session has expired, false otherwise
     */
    public boolean isSessionExpired() {
        try {
            long loginTimestamp = prefs.getLong(KEY_LOGIN_TIMESTAMP, 0);
            long lastActivityTimestamp = prefs.getLong(KEY_LAST_ACTIVITY_TIMESTAMP, 0);
            
            if (loginTimestamp == 0 || lastActivityTimestamp == 0) {
                Log.w(TAG, "No session timestamps found");
                return true;
            }
            
            long currentTime = System.currentTimeMillis();
            long timeSinceLastActivity = currentTime - lastActivityTimestamp;
            
            boolean isExpired = timeSinceLastActivity > SESSION_TIMEOUT_MS;
            
            if (isExpired) {
                Log.i(TAG, "Session expired. Time since last activity: " + 
                      (timeSinceLastActivity / (60 * 1000)) + " minutes");
            }
            
            return isExpired;
        } catch (Exception e) {
            Log.e(TAG, "Error checking session expiration", e);
            return true; // Assume expired if error occurs
        }
    }
    
    /**
     * Update the last activity timestamp to extend the session.
     * Throttled with an in-memory timestamp so continuous usage does not hammer SharedPreferences.
     */
    public void updateLastActivity() {
        try {
            if (!prefs.getBoolean(KEY_IS_LOGGED_IN, false)) {
                return;
            }
            long currentTime = System.currentTimeMillis();
            long lastActivityTime = lastWrittenActivityMs;
            if (lastActivityTime == 0L) {
                lastActivityTime = prefs.getLong(KEY_LAST_ACTIVITY_TIMESTAMP, 0L);
                lastWrittenActivityMs = lastActivityTime;
            }

            // Only update if enough time has passed to avoid excessive writes
            if (currentTime - lastActivityTime >= ACTIVITY_UPDATE_THRESHOLD_MS) {
                lastWrittenActivityMs = currentTime;
                SharedPreferences.Editor editor = prefs.edit();
                editor.putLong(KEY_LAST_ACTIVITY_TIMESTAMP, currentTime);
                editor.apply();

                Log.d(TAG, "Last activity timestamp updated");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error updating last activity", e);
        }
    }

    /**
     * Non-mutating helper for timer scheduling. Does not update activity or clear session.
     *
     * @return Remaining session time in milliseconds, or 0 if not logged in or expired
     */
    public long getRemainingSessionTimeMs() {
        try {
            if (!prefs.getBoolean(KEY_IS_LOGGED_IN, false)) {
                return 0L;
            }
            long loginTimestamp = prefs.getLong(KEY_LOGIN_TIMESTAMP, 0L);
            long lastActivityTimestamp = Math.max(
                    prefs.getLong(KEY_LAST_ACTIVITY_TIMESTAMP, 0L),
                    lastWrittenActivityMs
            );
            if (loginTimestamp == 0L || lastActivityTimestamp == 0L) {
                return 0L;
            }
            long remaining = SESSION_TIMEOUT_MS - (System.currentTimeMillis() - lastActivityTimestamp);
            return Math.max(0L, remaining);
        } catch (Exception e) {
            Log.e(TAG, "Error calculating remaining session time (non-mutating)", e);
            return 0L;
        }
    }
    
    /**
     * Get the current user's role
     * @return true if admin, false if regular user
     */
    public boolean isAdmin() {
        return prefs.getBoolean(KEY_IS_ADMIN, false);
    }
    
    /**
     * Get the current user's employee name
     * @return Employee name or empty string if not set
     */
    public String getEmployeeName() {
        return prefs.getString(KEY_EMPLOYEE_NAME, "");
    }
    
    /**
     * Get remaining session time in milliseconds
     * @return Remaining time in milliseconds, or 0 if session expired
     */
    public long getRemainingSessionTime() {
        try {
            if (!isLoggedIn()) {
                return 0;
            }
            
            long lastActivityTimestamp = prefs.getLong(KEY_LAST_ACTIVITY_TIMESTAMP, 0);
            long currentTime = System.currentTimeMillis();
            long timeSinceLastActivity = currentTime - lastActivityTimestamp;
            
            long remainingTime = SESSION_TIMEOUT_MS - timeSinceLastActivity;
            return Math.max(0, remainingTime);
        } catch (Exception e) {
            Log.e(TAG, "Error calculating remaining session time", e);
            return 0;
        }
    }
    
    /**
     * Get remaining session time in minutes
     * @return Remaining time in minutes
     */
    public long getRemainingSessionTimeInMinutes() {
        return getRemainingSessionTime() / (60 * 1000);
    }
    
    /**
     * Clear the current session and logout the user
     */
    public void clearSession() {
        try {
            SharedPreferences.Editor editor = prefs.edit();
            editor.putBoolean(KEY_IS_LOGGED_IN, false);
            editor.putBoolean(KEY_IS_ADMIN, false);
            editor.remove(KEY_EMPLOYEE_NAME);
            editor.remove(KEY_LOGIN_TIMESTAMP);
            editor.remove(KEY_LAST_ACTIVITY_TIMESTAMP);
            editor.apply();
            lastWrittenActivityMs = 0L;
            
            Log.i(TAG, "Session cleared");
        } catch (Exception e) {
            Log.e(TAG, "Error clearing session", e);
        }
    }
    
    /**
     * Force logout the user and redirect to login screen.
     * Guards against duplicate concurrent logout redirects.
     * @param currentContext Current activity context
     */
    public synchronized void forceLogout(Context currentContext) {
        if (!BuildConfig.REQUIRE_LOGIN) {
            Log.d(TAG, "forceLogout skipped: login not required for this build flavor");
            return;
        }
        if (logoutInProgress) {
            Log.d(TAG, "forceLogout skipped: logout already in progress");
            return;
        }
        logoutInProgress = true;
        try {
            Log.i(TAG, "Forcing logout due to session expiration");

            // Clear session data
            clearSession();

            // Redirect to login screen (no-op on mobile edition)
            AuthNavigator.redirectToLogin(currentContext, true, true, null);
        } catch (Exception e) {
            logoutInProgress = false;
            Log.e(TAG, "Error forcing logout", e);
        }
    }
    
    /**
     * Check if session is valid and force logout if expired
     * This method should be called from onResume() of protected activities
     * @param currentContext Current activity context
     * @return true if session is valid, false if user was logged out
     */
    public boolean validateSessionAndLogoutIfExpired(Context currentContext) {
        if (!BuildConfig.REQUIRE_LOGIN) {
            return true;
        }
        try {
            if (!isLoggedIn()) {
                Log.i(TAG, "Session validation failed, redirecting to login");
                forceLogout(currentContext);
                return false;
            }
            
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error validating session", e);
            forceLogout(currentContext);
            return false;
        }
    }
    
    /**
     * Get session timeout duration in milliseconds
     * @return Session timeout duration
     */
    public static long getSessionTimeoutMs() {
        return SESSION_TIMEOUT_MS;
    }
    
    /**
     * Get session timeout duration in minutes
     * @return Session timeout in minutes
     */
    public static int getSessionTimeoutMinutes() {
        return (int) (SESSION_TIMEOUT_MS / (60 * 1000L));
    }

    /**
     * Get session timeout duration in hours
     * @return Session timeout in hours (fractional for sub-hour timeouts)
     */
    public static double getSessionTimeoutHours() {
        return SESSION_TIMEOUT_MS / (60.0 * 60.0 * 1000.0);
    }
    
    /**
     * Get formatted session info for debugging
     * @return Formatted session information
     */
    public String getSessionInfo() {
        try {
            if (!prefs.getBoolean(KEY_IS_LOGGED_IN, false)) {
                return "No active session";
            }
            
            long loginTime = prefs.getLong(KEY_LOGIN_TIMESTAMP, 0);
            long lastActivityTime = prefs.getLong(KEY_LAST_ACTIVITY_TIMESTAMP, 0);
            String employeeName = getEmployeeName();
            boolean isAdmin = isAdmin();
            long remainingMinutes = getRemainingSessionTimeInMinutes();
            
            return String.format(
                java.util.Locale.ROOT,
                "Session Info:\n" +
                "User: %s (%s)\n" +
                "Login Time: %s\n" +
                "Last Activity: %s\n" +
                "Remaining Time: %d minutes\n" +
                "Status: %s",
                employeeName,
                isAdmin ? "Admin" : "User",
                loginTime > 0 ? new java.util.Date(loginTime).toString() : "Unknown",
                lastActivityTime > 0 ? new java.util.Date(lastActivityTime).toString() : "Unknown",
                remainingMinutes,
                isSessionExpired() ? "EXPIRED" : "ACTIVE"
            );
        } catch (Exception e) {
            Log.e(TAG, "Error getting session info", e);
            return "Error retrieving session info";
        }
    }
}