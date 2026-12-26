package com.example.brahmastra;

import android.Manifest;
import android.app.admin.DevicePolicyManager;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.brahmastra.initializers.BootInitializer;
import com.example.brahmastra.managers.PermissionManager;
import com.example.brahmastra.managers.SystemControlManager;
import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;
import com.example.brahmastra.services.NetworkMonitorService;
import com.example.brahmastra.services.OverlayService;
import com.example.brahmastra.utils.PermissionUtils;
import com.example.brahmastra.utils.SessionManager;
import com.example.brahmastra.utils.StatusBarController;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Startup & Permission Setup Activity.
 * Presents an easy one-screen permission checklist with direct launch & live status refresh,
 * never looping on denied permissions, and guarantees Default Launcher is reachable.
 */
public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "SetupPrefs";
    private static final String SETUP_COMPLETE_KEY = "isSetupComplete";
    private static final String TAG = "MainActivity";

    private View splashContainer;
    private View setupChecklistContainer;
    private ProgressBar progressBar;
    private TextView textViewLoading;
    private TextView textSetupProgress;
    private LinearLayout checklistItemsContainer;
    private MaterialButton buttonContinueSetup;
    private MaterialButton buttonGrantNext;

    private DevicePolicyManager devicePolicyManager;
    private ComponentName deviceAdminComponentName;
    private PermissionManager permissionManager;
    private PermissionManager.PermissionCheckResult permissionCheckResult;
    private BootInitializer bootInitializer;
    private boolean isFromBoot = false;
    private boolean servicesInitialized = false;
    private boolean defaultLauncherContinuePromptShown = false;
    private boolean autoProceedScheduled = false;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final Set<String> attemptedThisRun = new HashSet<>();
    private final List<ChecklistStep> checklistSteps = new ArrayList<>();

    private static class ChecklistStep {
        final String key;
        final String title;
        final String subtitle;
        final boolean granted;
        final Runnable action;

        ChecklistStep(String key, String title, String subtitle, boolean granted, Runnable action) {
            this.key = key;
            this.title = title;
            this.subtitle = subtitle;
            this.granted = granted;
            this.action = action;
        }
    }

    private PermissionManager getPermissionManager() {
        if (permissionManager == null) {
            permissionManager = new PermissionManager(this);
        }
        return permissionManager;
    }

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(),
                    results -> refreshChecklistAndNotify("Runtime permissions updated"));

    private final ActivityResultLauncher<Intent> deviceAdminLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        if (isDeviceAdminActive()) {
                            Toast.makeText(this, R.string.device_admin_enabled, Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(this, R.string.device_admin_not_enabled, Toast.LENGTH_SHORT).show();
                        }
                        refreshChecklistAndNotify(null);
                    });

    private final ActivityResultLauncher<Intent> homeLauncherLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        if (PermissionUtils.isDefaultLauncher(this)) {
                            Toast.makeText(this, R.string.default_launcher_success, Toast.LENGTH_SHORT).show();
                        }
                        refreshChecklistAndNotify(null);
                    });

    private final ActivityResultLauncher<Intent> overlayPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Settings.canDrawOverlays(this)) {
                            OverlayService.startOverlayService(this);
                        }
                        refreshChecklistAndNotify(null);
                    });

    private final ActivityResultLauncher<Intent> allFilesAccessLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> refreshChecklistAndNotify(null));

    private final ActivityResultLauncher<Intent> usageStatsLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> refreshChecklistAndNotify(null));

    private final ActivityResultLauncher<Intent> writeSettingsLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> refreshChecklistAndNotify(null));

    private final ActivityResultLauncher<Intent> batteryOptLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> refreshChecklistAndNotify(null));

    private final ActivityResultLauncher<Intent> accessibilityLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> refreshChecklistAndNotify(null));

    private final BroadcastReceiver networkActionReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if (action == null) return;

            if (NetworkMonitorService.ACTION_REQUEST_WIFI_DISABLE.equals(action)) {
                SystemControlManager.applyWifiPolicy(context, false);
            } else if (NetworkMonitorService.ACTION_REQUEST_BLUETOOTH_DISABLE.equals(action)) {
                SystemControlManager.applyBluetoothPolicy(context, false);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Intent intent = getIntent();
        if (intent != null) {
            isFromBoot = intent.getBooleanExtra("from_boot_initialization", false)
                    || intent.getBooleanExtra("from_boot_fallback", false);
        }

        bootInitializer = new BootInitializer(this);
        devicePolicyManager = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
        deviceAdminComponentName = new ComponentName(this, BrahmastraDeviceAdminReceiver.class);
        permissionManager = new PermissionManager(this);

        // Kiosk guard: prevent backing out of setup/startup activity
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                Log.d(TAG, "Back press blocked during setup");
            }
        });

        SharedPreferences setupPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        boolean isSetupComplete = setupPrefs.getBoolean(SETUP_COMPLETE_KEY, false);
        SessionManager sessionManager = SessionManager.getInstance(this);
        boolean isLoggedIn = sessionManager.isLoggedIn();

        // If setup already completed and user has a valid session, route directly to target screen
        if (isSetupComplete && isLoggedIn) {
            startBootServicesIfNeeded();
            boolean isAdmin = sessionManager.isAdmin();
            Intent redirectIntent = new Intent(this,
                    isAdmin ? AdminDashboardActivity.class : ModernLauncherActivity.class);
            redirectIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
            redirectIntent.putExtra("from_main_redirect", true);
            startActivity(redirectIntent);
            finish();
            return;
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        StatusBarController.setupFullScreenMode(this);

        splashContainer = findViewById(R.id.splashContainer);
        setupChecklistContainer = findViewById(R.id.setupChecklistContainer);
        progressBar = findViewById(R.id.progressBar);
        textViewLoading = findViewById(R.id.textViewLoading);
        textSetupProgress = findViewById(R.id.textSetupProgress);
        checklistItemsContainer = findViewById(R.id.checklistItemsContainer);
        buttonContinueSetup = findViewById(R.id.buttonContinueSetup);
        buttonGrantNext = findViewById(R.id.buttonGrantNext);

        View mainLayout = findViewById(R.id.main);
        if (mainLayout != null) {
            ViewCompat.setOnApplyWindowInsetsListener(mainLayout, (v, insets) -> {
                Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
                return insets;
            });
        }

        try {
            if (textViewLoading != null) {
                Animation fadeIn = AnimationUtils.loadAnimation(this, R.anim.fade_in);
                textViewLoading.startAnimation(fadeIn);
            }
        } catch (Exception e) {
            Log.w(TAG, "Error applying splash animation", e);
        }

        if (buttonContinueSetup != null) {
            buttonContinueSetup.setOnClickListener(v -> handleContinueClick());
        }
        if (buttonGrantNext != null) {
            buttonGrantNext.setOnClickListener(v -> launchNextUngrantedPermission());
        }

        // If setup already complete and all permissions granted, proceed smoothly
        if (isSetupComplete && areAllPermissionsGranted()) {
            updateLoadingText("All permissions granted ✓");
            mainHandler.postDelayed(this::completeSetupAndProceed, 350);
            return;
        }

        mainHandler.post(this::evaluateInitialStartupState);
    }

    private void evaluateInitialStartupState() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        permissionCheckResult = getPermissionManager().checkFullPermissions();
        if (permissionCheckResult.hasAllPermissions()) {
            updateLoadingText("All permissions granted ✓");
            mainHandler.postDelayed(this::completeSetupAndProceed, 400);
        } else {
            showSetupChecklist();
        }
    }

    private void showSetupChecklist() {
        if (splashContainer != null) {
            splashContainer.setVisibility(View.GONE);
        }
        if (setupChecklistContainer != null) {
            setupChecklistContainer.setVisibility(View.VISIBLE);
        }
        rebuildChecklistUI();
    }

    private void refreshChecklistAndNotify(String statusMessage) {
        if (statusMessage != null) {
            updateLoadingText(statusMessage);
        }
        if (setupChecklistContainer != null && setupChecklistContainer.getVisibility() == View.VISIBLE) {
            rebuildChecklistUI();
            if (permissionCheckResult != null && permissionCheckResult.hasAllPermissions() && !autoProceedScheduled) {
                autoProceedScheduled = true;
                Toast.makeText(this, "All permissions granted!", Toast.LENGTH_SHORT).show();
                mainHandler.postDelayed(this::completeSetupAndProceed, 500);
            }
        }
    }

    private void rebuildChecklistUI() {
        if (checklistItemsContainer == null) {
            return;
        }
        permissionCheckResult = getPermissionManager().checkFullPermissions();
        checklistSteps.clear();

        boolean runtimeGranted = permissionCheckResult.hasAllRuntimePermissions();
        String[] missingRuntime = getPermissionManager().getAllMissingRuntimePermissions(permissionCheckResult);

        checklistSteps.add(new ChecklistStep(
                "default_launcher",
                "Default Home Launcher",
                "Set Brahmastra as the device Home screen",
                permissionCheckResult.isDefaultLauncher,
                () -> {
                    attemptedThisRun.add("default_launcher");
                    launchDefaultLauncherIntent();
                }
        ));

        checklistSteps.add(new ChecklistStep(
                "runtime",
                "Core, Bluetooth & Notifications",
                runtimeGranted
                        ? "All runtime permissions granted"
                        : missingRuntime.length + " permission(s) needed for device & alerts",
                runtimeGranted,
                () -> {
                    attemptedThisRun.add("runtime");
                    String[] toAsk = getPermissionManager().getAllMissingRuntimePermissions(
                            getPermissionManager().checkFullPermissions());
                    if (toAsk.length > 0) {
                        permissionLauncher.launch(toAsk);
                    } else {
                        rebuildChecklistUI();
                    }
                }
        ));

        checklistSteps.add(new ChecklistStep(
                "device_admin",
                "Device Administrator",
                "Lock screen & enforce device security policies",
                permissionCheckResult.isDeviceAdminActive,
                () -> {
                    attemptedThisRun.add("device_admin");
                    getPermissionManager().setPermissionCallback(new SimpleAdminCallback());
                    getPermissionManager().requestDeviceAdmin(deviceAdminLauncher);
                }
        ));

        checklistSteps.add(new ChecklistStep(
                "overlay",
                "Display Over Other Apps",
                "Kiosk overlay & status bar guard",
                permissionCheckResult.hasOverlayPermission,
                () -> {
                    attemptedThisRun.add("overlay");
                    getPermissionManager().requestOverlayPermission(overlayPermissionLauncher);
                }
        ));

        checklistSteps.add(new ChecklistStep(
                "all_files",
                "All Files Access",
                "Read database files & wallpapers in Downloads",
                permissionCheckResult.hasAllFilesAccess,
                () -> {
                    attemptedThisRun.add("all_files");
                    getPermissionManager().requestAllFilesAccess(allFilesAccessLauncher);
                }
        ));

        checklistSteps.add(new ChecklistStep(
                "usage_stats",
                "Usage Access",
                "Monitor foreground app for kiosk watchdog",
                permissionCheckResult.hasUsageStatsPermission,
                () -> {
                    attemptedThisRun.add("usage_stats");
                    getPermissionManager().requestUsageStatsPermission(usageStatsLauncher);
                }
        ));

        checklistSteps.add(new ChecklistStep(
                "accessibility",
                "Accessibility Lock Protector",
                "Block power menu & quick settings on lock screen",
                permissionCheckResult.hasAccessibilityService,
                () -> {
                    attemptedThisRun.add("accessibility");
                    try {
                        accessibilityLauncher.launch(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                    } catch (Exception e) {
                        Log.e(TAG, "Failed to open Accessibility settings", e);
                    }
                }
        ));

        checklistSteps.add(new ChecklistStep(
                "write_settings",
                "Modify System Settings",
                "Configure device preferences & display behavior",
                permissionCheckResult.hasWriteSettingsPermission,
                () -> {
                    attemptedThisRun.add("write_settings");
                    getPermissionManager().requestWriteSettingsPermission(writeSettingsLauncher);
                }
        ));

        checklistSteps.add(new ChecklistStep(
                "battery",
                "Unrestricted Battery",
                "Keep kiosk watchdog running reliably",
                permissionCheckResult.hasBatteryOptimizationExemption,
                () -> {
                    attemptedThisRun.add("battery");
                    getPermissionManager().requestBatteryOptimizationExemption(batteryOptLauncher);
                }
        ));

        checklistItemsContainer.removeAllViews();
        int grantedCount = 0;
        for (ChecklistStep step : checklistSteps) {
            if (step.granted) {
                grantedCount++;
            }
            checklistItemsContainer.addView(createChecklistRowView(step));
        }

        if (textSetupProgress != null) {
            textSetupProgress.setText(grantedCount + " / " + checklistSteps.size());
        }

        int remaining = checklistSteps.size() - grantedCount;
        if (buttonGrantNext != null) {
            if (remaining == 0) {
                buttonGrantNext.setText("Finish Setup");
            } else {
                buttonGrantNext.setText("Grant Next (" + remaining + ")");
            }
        }
    }

    private View createChecklistRowView(ChecklistStep step) {
        MaterialCardView card = new MaterialCardView(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        cardParams.bottomMargin = dpToPx(10);
        card.setLayoutParams(cardParams);
        card.setRadius(dpToPx(16));
        card.setCardElevation(0);
        card.setStrokeWidth(dpToPx(1));
        card.setStrokeColor(ContextCompat.getColor(this, step.granted ? R.color.success : R.color.outline));
        card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.card_background));
        card.setClickable(!step.granted);
        card.setFocusable(!step.granted);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dpToPx(14);
        row.setPadding(pad, pad, pad, pad);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
        );
        textParams.setMarginEnd(dpToPx(12));
        textCol.setLayoutParams(textParams);

        TextView titleView = new TextView(this);
        titleView.setText(step.title);
        titleView.setTextColor(ContextCompat.getColor(this, R.color.onSurface));
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        titleView.setTypeface(null, Typeface.BOLD);

        TextView subView = new TextView(this);
        subView.setText(step.subtitle);
        subView.setTextColor(ContextCompat.getColor(this, R.color.secondary));
        subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        subView.setPadding(0, dpToPx(2), 0, 0);

        textCol.addView(titleView);
        textCol.addView(subView);

        TextView badge = new TextView(this);
        badge.setText(step.granted ? "✓ Granted" : "Tap to Grant");
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setTextColor(ContextCompat.getColor(this, step.granted ? R.color.success : R.color.primary));
        badge.setPadding(dpToPx(10), dpToPx(6), dpToPx(10), dpToPx(6));
        badge.setBackgroundColor(ContextCompat.getColor(this, R.color.surfaceVariant));

        row.addView(textCol);
        row.addView(badge);
        card.addView(row);

        if (!step.granted) {
            card.setOnClickListener(v -> {
                try {
                    step.action.run();
                } catch (Exception e) {
                    Log.e(TAG, "Error launching permission step: " + step.key, e);
                    Toast.makeText(this, "Unable to open permission screen", Toast.LENGTH_SHORT).show();
                }
            });
        }
        return card;
    }

    private void launchNextUngrantedPermission() {
        ChecklistStep nextUnattempted = null;
        ChecklistStep firstMissing = null;
        for (ChecklistStep step : checklistSteps) {
            if (!step.granted) {
                if (firstMissing == null) {
                    firstMissing = step;
                }
                if (!attemptedThisRun.contains(step.key)) {
                    nextUnattempted = step;
                    break;
                }
            }
        }

        if (firstMissing == null) {
            completeSetupAndProceed();
            return;
        }

        ChecklistStep target = nextUnattempted != null ? nextUnattempted : firstMissing;
        if (nextUnattempted == null) {
            // All remaining missing items were attempted once; clear tracker for a fresh pass
            attemptedThisRun.clear();
        }
        try {
            target.action.run();
        } catch (Exception e) {
            Log.e(TAG, "Error running next permission action", e);
            Toast.makeText(this, "Unable to open permission screen", Toast.LENGTH_SHORT).show();
        }
    }

    private void handleContinueClick() {
        if (!PermissionUtils.isDefaultLauncher(this) && !defaultLauncherContinuePromptShown) {
            defaultLauncherContinuePromptShown = true;
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.default_launcher_title)
                    .setMessage(R.string.default_launcher_message)
                    .setPositiveButton(R.string.set_default, (dialog, which) -> launchDefaultLauncherIntent())
                    .setNegativeButton(R.string.continue_anyway, (dialog, which) -> completeSetupAndProceed())
                    .show();
            return;
        }
        completeSetupAndProceed();
    }

    private void launchDefaultLauncherIntent() {
        try {
            Intent launcherIntent = PermissionUtils.createDefaultLauncherIntent(this);
            if (launcherIntent != null) {
                homeLauncherLauncher.launch(launcherIntent);
            } else {
                Toast.makeText(this, R.string.unable_to_open_settings, Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error launching default launcher prompt", e);
            Toast.makeText(this, R.string.unable_to_open_settings, Toast.LENGTH_SHORT).show();
        }
    }

    private void completeSetupAndProceed() {
        markSetupComplete();
        startBootServicesIfNeeded();
        proceedToLogin();
    }

    private void startBootServicesIfNeeded() {
        if (!servicesInitialized) {
            servicesInitialized = true;
            if (!isFromBoot && bootInitializer != null) {
                bootInitializer.initializeOnLaunch();
            }
        }
    }

    private void markSetupComplete() {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putBoolean(SETUP_COMPLETE_KEY, true)
                .apply();
        Log.d(TAG, "Setup marked as complete");
    }

    private void updateLoadingText(String text) {
        if (textViewLoading != null) {
            textViewLoading.setText(text);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();

        IntentFilter filter = new IntentFilter();
        filter.addAction(NetworkMonitorService.ACTION_REQUEST_WIFI_DISABLE);
        filter.addAction(NetworkMonitorService.ACTION_REQUEST_BLUETOOTH_DISABLE);
        ContextCompat.registerReceiver(this, networkActionReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);

        if (setupChecklistContainer != null && setupChecklistContainer.getVisibility() == View.VISIBLE) {
            rebuildChecklistUI();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(networkActionReceiver);
        } catch (Exception e) {
            Log.w(TAG, "Error unregistering network action receiver", e);
        }
    }

    @Override
    protected void onDestroy() {
        mainHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private boolean isDeviceAdminActive() {
        return devicePolicyManager != null && devicePolicyManager.isAdminActive(deviceAdminComponentName);
    }

    private void proceedToLogin() {
        markSetupComplete();
        try {
            updateLoadingText(getString(R.string.launching_app));

            SessionManager sessionManager = SessionManager.getInstance(this);
            boolean isLoggedIn = sessionManager.isLoggedIn();
            boolean isAdmin = isLoggedIn && sessionManager.isAdmin();

            startNetworkMonitorService();

            if (isLoggedIn) {
                Intent intent = new Intent(MainActivity.this,
                        isAdmin ? AdminDashboardActivity.class : ModernLauncherActivity.class);
                startActivity(intent);
            } else {
                startActivity(new Intent(MainActivity.this, LoginActivity.class));
            }
            finish();
        } catch (Exception e) {
            Log.e(TAG, "Error proceeding to login", e);
            try {
                startActivity(new Intent(MainActivity.this, LoginActivity.class));
                finish();
            } catch (Exception ex) {
                Log.e(TAG, "Fatal error launching app", ex);
                Toast.makeText(this, "Error launching app", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void startNetworkMonitorService() {
        try {
            Intent serviceIntent = new Intent(this, NetworkMonitorService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error starting NetworkMonitorService", e);
        }
    }

    /**
     * Checks if all required runtime and special permissions are granted via PermissionManager.
     */
    private boolean areAllPermissionsGranted() {
        return getPermissionManager().checkFullPermissions().hasAllPermissions();
    }

    private int dpToPx(int dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, getResources().getDisplayMetrics()));
    }

    private class SimpleAdminCallback implements PermissionManager.PermissionCallback {
        @Override
        public void onPermissionsGranted(List<String> grantedPermissions) {}

        @Override
        public void onPermissionsDenied(List<String> deniedPermissions) {}

        @Override
        public void onDeviceAdminEnabled() {
            refreshChecklistAndNotify(getString(R.string.device_admin_enabled));
        }

        @Override
        public void onDeviceAdminDisabled() {
            refreshChecklistAndNotify(getString(R.string.device_admin_not_enabled));
        }

        @Override
        public void onSpecialPermissionGranted(String permission) {}

        @Override
        public void onSpecialPermissionDenied(String permission) {}
    }
}
