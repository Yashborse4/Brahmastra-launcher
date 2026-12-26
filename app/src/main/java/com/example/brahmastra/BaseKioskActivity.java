package com.example.brahmastra;

import android.annotation.SuppressLint;
import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.util.Log;
import android.view.KeyEvent;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;
import com.example.brahmastra.services.KioskPersistenceService;
import com.example.brahmastra.services.OverlayService;
import com.example.brahmastra.utils.SecureCredentialManager;
import com.example.brahmastra.utils.SecurityAuditLogger;
import com.example.brahmastra.utils.SessionManager;
import com.example.brahmastra.utils.StatusBarController;
import com.example.brahmastra.utils.ThemeHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * Base activity for all kiosk-mode activities.
 * Provides common functionality:
 * - Status bar & navigation bar hiding
 * - Session management
 * - Back/Home/App-Switch hardware key suppression
 * - Root finish() protection & password-gated kiosk exit
 */
public abstract class BaseKioskActivity extends AppCompatActivity {

    private static final String TAG = "BaseKioskActivity";
    private static final String KEY_PWD_ATTEMPTS = "kiosk_pwd_failed_attempts";
    private static final String KEY_PWD_LOCKOUT_UNTIL = "kiosk_pwd_lockout_until";
    private static final int MAX_PASSWORD_ATTEMPTS = 5;
    private static final long LOCKOUT_DURATION_MS = 30_000L;

    protected SessionManager sessionManager;
    private boolean kioskExitAuthorized = false;
    private final Handler inactivityHandler = new Handler(Looper.getMainLooper());
    private final Runnable inactivityCheckRunnable = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || isDestroyed() || BaseKioskActivity.this instanceof LoginActivity) {
                return;
            }
            if (sessionManager == null) {
                return;
            }
            long remainingMs = sessionManager.getRemainingSessionTimeMs();
            if (remainingMs <= 0L) {
                Log.i(TAG, "Inactivity timeout reached in " + getClass().getSimpleName() + "; logging out");
                authorizeKioskExit();
                sessionManager.forceLogout(BaseKioskActivity.this);
                finish();
            } else {
                inactivityHandler.postDelayed(this, remainingMs);
            }
        }
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        try {
            ThemeHelper.applyLauncherTheme(this);
        } catch (Exception e) {
            Log.w(TAG, "ThemeHelper failed in BaseKioskActivity", e);
        }
        super.onCreate(savedInstanceState);

        try {
            sessionManager = SessionManager.getInstance(this);

            getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
                @Override
                public void handleOnBackPressed() {
                    if (handleKioskBackPress()) {
                        return;
                    }
                    if (isKioskRootActivity() && !allowBackExit()) {
                        Log.d(TAG, "Back press blocked on kiosk root activity: " + getClass().getSimpleName());
                        return;
                    }
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                    setEnabled(true);
                }
            });

            Log.d(TAG, getClass().getSimpleName() + " created");
        } catch (Exception e) {
            Log.e(TAG, "Error in BaseKioskActivity onCreate", e);
        }
    }

    /**
     * Hook for child root activities (e.g. collapsing an open app drawer) on Back press.
     *
     * @return true if the child handled the back press and no further navigation should occur.
     */
    protected boolean handleKioskBackPress() {
        return false;
    }

    @Override
    protected void onResume() {
        super.onResume();

        try {
            StatusBarController.hideWhenReady(this);
            scheduleInactivityCheck();
            onResumeKiosk();
        } catch (Exception e) {
            Log.e(TAG, "Error in BaseKioskActivity onResume", e);
        }
    }

    @Override
    protected void onPause() {
        cancelInactivityCheck();
        super.onPause();
    }

    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        if (!(this instanceof LoginActivity) && sessionManager != null && sessionManager.getRemainingSessionTimeMs() > 0L) {
            sessionManager.updateLastActivity();
        }
    }

    private void scheduleInactivityCheck() {
        cancelInactivityCheck();
        if (this instanceof LoginActivity || sessionManager == null) {
            return;
        }
        long remainingMs = sessionManager.getRemainingSessionTimeMs();
        if (remainingMs > 0L) {
            inactivityHandler.postDelayed(inactivityCheckRunnable, remainingMs);
        }
    }

    private void cancelInactivityCheck() {
        inactivityHandler.removeCallbacks(inactivityCheckRunnable);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);

        try {
            if (hasFocus) {
                StatusBarController.hideWhenReady(this);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in BaseKioskActivity onWindowFocusChanged", e);
        }
    }

    @Override
    @SuppressLint("MissingSuperCall")
    public void onBackPressed() {
        if (handleKioskBackPress()) {
            return;
        }
        if (isKioskRootActivity() && !allowBackExit()) {
            Log.d(TAG, "Legacy onBackPressed blocked on kiosk root activity: " + getClass().getSimpleName());
            return;
        }
        super.onBackPressed();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (isKioskRootActivity() && !kioskExitAuthorized && isKioskEnforcementActive()) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                handleKioskBackPress();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_APP_SWITCH
                    || keyCode == KeyEvent.KEYCODE_HOME
                    || keyCode == KeyEvent.KEYCODE_MENU
                    || keyCode == KeyEvent.KEYCODE_ASSIST) {
                Log.d(TAG, "Blocked hardware/system key in kiosk mode: " + keyCode);
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        cancelInactivityCheck();
        try {
            onDestroyKiosk();
            Log.d(TAG, getClass().getSimpleName() + " destroyed");
        } catch (Exception e) {
            Log.e(TAG, "Error in BaseKioskActivity onDestroy", e);
        }

        super.onDestroy();
    }

    protected boolean validateSessionOrLogout() {
        if (sessionManager != null) {
            return sessionManager.validateSessionAndLogoutIfExpired(this);
        }
        return true;
    }

    protected void onResumeKiosk() {
        // Default: do nothing
    }

    protected void onDestroyKiosk() {
        // Default: do nothing
    }

    /**
     * Checks whether kiosk enforcement is currently active (Device Owner or software kiosk mode).
     */
    protected boolean isKioskEnforcementActive() {
        return BrahmastraDeviceAdminReceiver.isKioskModeActive(this);
    }

    /**
     * Enters OS-level LockTask mode if permitted by DevicePolicyManager.
     */
    protected void enterLockTaskIfPermitted() {
        try {
            if (!isKioskEnforcementActive()) {
                return;
            }
            DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
            if (dpm != null && dpm.isLockTaskPermitted(getPackageName())) {
                startLockTask();
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not start LockTask mode: " + e.getMessage());
        }
    }

    /**
     * Ensures KioskPersistenceService and OverlayService are running while kiosk mode is active.
     */
    protected void ensureKioskServicesRunning() {
        if (!isKioskEnforcementActive()) {
            return;
        }
        try {
            if (!KioskPersistenceService.isServiceRunning(this)) {
                KioskPersistenceService.startService(this);
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not start KioskPersistenceService: " + e.getMessage());
        }
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)) {
                OverlayService.startOverlayService(this);
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not start OverlayService: " + e.getMessage());
        }
    }

    @Override
    public void finish() {
        if (isKioskRootActivity() && !kioskExitAuthorized && isKioskEnforcementActive()) {
            Log.w(TAG, "Blocked unauthorized finish() on kiosk root activity: " + getClass().getSimpleName());
            return;
        }
        super.finish();
    }

    /**
     * Authorizes finishing this kiosk root activity only after verifying the Admin password.
     */
    protected boolean authorizeKioskExitWithPassword(String adminPassword) {
        if (SecureCredentialManager.verifyAdminPassword(this, adminPassword)) {
            kioskExitAuthorized = true;
            return true;
        }
        Log.w(TAG, "Denied kiosk exit authorization: invalid Admin password");
        return false;
    }

    /**
     * Authorizes finishing this kiosk root activity for internal post-verification transitions.
     */
    protected void authorizeKioskExit() {
        kioskExitAuthorized = true;
    }

    /**
     * Prompts for the Admin password with failed-attempt lockout before running an authorized action.
     */
    protected void promptPasswordForKioskExit(Runnable onAuthorized) {
        promptAdminPassword(
                "Admin Verification Required",
                "Enter the Admin password to proceed:",
                "Verify",
                () -> {
                    authorizeKioskExit();
                    if (onAuthorized != null) {
                        onAuthorized.run();
                    }
                }
        );
    }

    /**
     * Gates Device Settings behind Admin password verification when user settings access is locked.
     */
    protected void handleAppLaunchWithSettingsGate(String packageName, Runnable launchAction) {
        if (launchAction == null) {
            return;
        }
        SharedPreferences prefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
        boolean allowUserSettings = prefs.getBoolean(AppConfig.KEY_ALLOW_USER_SETTINGS, false);
        if (isSettingsPackage(packageName) && !allowUserSettings) {
            promptAdminPassword(
                    "Settings Locked",
                    "Enter Admin password to access Device Settings:",
                    "Unlock",
                    () -> {
                        prefs.edit()
                                .putLong(AppConfig.KEY_SETTINGS_UNLOCKED_UNTIL,
                                        System.currentTimeMillis() + AppConfig.SETTINGS_UNLOCK_DURATION_MS)
                                .apply();
                        launchAction.run();
                    }
            );
            return;
        }
        launchAction.run();
    }

    private static boolean isSettingsPackage(@Nullable String packageName) {
        return AppConfig.isSettingsPackage(packageName);
    }

    /**
     * Verifies an Admin password with persistent 5-attempt / 30s lockout and audit logging.
     *
     * @return true if verified, false otherwise (showing appropriate Toast).
     */
    protected boolean verifyAdminPasswordWithLockout(String candidate) {
        SharedPreferences prefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
        long checkTime = System.currentTimeMillis();
        long activeLockout = prefs.getLong(KEY_PWD_LOCKOUT_UNTIL, 0L);
        if (checkTime < activeLockout) {
            long remainingSec = Math.max(1L, (activeLockout - checkTime + 999L) / 1000L);
            Toast.makeText(this, "Too many failed attempts. Try again in " + remainingSec + "s.", Toast.LENGTH_LONG).show();
            return false;
        }

        String trimmed = candidate != null ? candidate.trim() : "";
        if (!trimmed.isEmpty() && SecureCredentialManager.verifyAdminPassword(this, trimmed)) {
            prefs.edit()
                    .putInt(KEY_PWD_ATTEMPTS, 0)
                    .putLong(KEY_PWD_LOCKOUT_UNTIL, 0L)
                    .apply();
            SecurityAuditLogger.log(this, "KIOSK_ADMIN_VERIFIED", getClass().getSimpleName());
            return true;
        }

        int attempts = prefs.getInt(KEY_PWD_ATTEMPTS, 0) + 1;
        SharedPreferences.Editor editor = prefs.edit().putInt(KEY_PWD_ATTEMPTS, attempts);
        if (attempts >= MAX_PASSWORD_ATTEMPTS) {
            editor.putLong(KEY_PWD_LOCKOUT_UNTIL, checkTime + LOCKOUT_DURATION_MS);
            editor.putInt(KEY_PWD_ATTEMPTS, 0);
            SecurityAuditLogger.log(this, "KIOSK_ADMIN_LOCKOUT", "Too many failed attempts in " + getClass().getSimpleName());
            Toast.makeText(this, "Too many failed attempts. Locked for 30 seconds.", Toast.LENGTH_LONG).show();
        } else {
            SecurityAuditLogger.log(this, "KIOSK_ADMIN_FAILED", "Attempt " + attempts + " in " + getClass().getSimpleName());
            Toast.makeText(this, "Incorrect Admin password (" + (MAX_PASSWORD_ATTEMPTS - attempts) + " attempts left)", Toast.LENGTH_SHORT).show();
        }
        editor.apply();
        return false;
    }

    /**
     * Reusable password prompt with rate limiting and audit logging.
     */
    protected void promptAdminPassword(String title, String message, String positiveLabel, Runnable onAuthorized) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        SharedPreferences prefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
        long now = System.currentTimeMillis();
        long lockoutUntil = prefs.getLong(KEY_PWD_LOCKOUT_UNTIL, 0L);
        if (now < lockoutUntil) {
            long remainingSec = Math.max(1L, (lockoutUntil - now + 999L) / 1000L);
            Toast.makeText(this, "Too many failed attempts. Try again in " + remainingSec + "s.", Toast.LENGTH_LONG).show();
            return;
        }

        EditText passwordInput = new EditText(this);
        passwordInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passwordInput.setHint("Admin Password");
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        passwordInput.setPadding(pad, pad, pad, pad);

        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(message)
                .setView(passwordInput)
                .setPositiveButton(positiveLabel, (dialog, which) -> {
                    String entered = passwordInput.getText() != null ? passwordInput.getText().toString().trim() : "";
                    if (verifyAdminPasswordWithLockout(entered) && onAuthorized != null) {
                        onAuthorized.run();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    protected boolean isKioskRootActivity() {
        return false;
    }

    protected boolean allowBackExit() {
        return !isKioskRootActivity();
    }

    protected boolean requiresAdminPrivileges() {
        return false;
    }

    protected boolean requiresAuthentication() {
        return false;
    }
}
