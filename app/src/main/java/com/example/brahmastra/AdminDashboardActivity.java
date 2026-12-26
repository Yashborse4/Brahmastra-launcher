package com.example.brahmastra;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.admin.DevicePolicyManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.util.Log;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.activity.OnBackPressedCallback;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.brahmastra.managers.SystemControlManager;
import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;
import com.example.brahmastra.services.KioskPersistenceService;
import com.example.brahmastra.services.LockScreenProtectorService;
import com.example.brahmastra.services.NetworkMonitorService;
import com.example.brahmastra.services.OverlayService;
import com.example.brahmastra.utils.SecurityAuditLogger;
import com.example.brahmastra.utils.SessionManager;
import com.example.brahmastra.utils.UiPolishUtils;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class AdminDashboardActivity extends BaseKioskActivity {

    private static final String TAG = "AdminDashboardActivity";
    private MaterialSwitch switchWifi;
    private MaterialSwitch switchBluetooth;
    private TextView textRadioEnforcementMode;
    private TextView textWifiStatusDetail;
    private TextView textBluetoothStatusDetail;
    private boolean radioPolicyReceiverRegistered = false;
    private final BroadcastReceiver radioPolicyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            updateSwitchStates();
        }
    };
    private MaterialSwitch switchAllowUserSettings;
    private MaterialSwitch switchShowAllApps;
    private MaterialSwitch switchLockProtector;
    private MaterialSwitch switchBlockQuickSettings;
    private LinearLayout layoutPowerOffMenuText;
    private TextView textViewPowerOffMenuValues;
    private MaterialButton buttonEnableLockProtectorAccessibility;
    private MaterialButton buttonEnableAdmin;
    private MaterialButton buttonSetupPermissions;
    private MaterialButton buttonWhitelistApps;
    private MaterialButton buttonWallpaperStyle;
    private MaterialButton buttonChangeAdminPassword;
    private MaterialButton buttonViewAuditLog;
    private MaterialButton buttonExitKioskMode;
    private MaterialButton buttonExitAdmin;
    private android.view.View cardKioskStatusWarning;
    private TextView textKioskStatusWarning;
    private MaterialButton buttonFixKioskStatus;

    // Launcher controls
    private MaterialButton buttonApplyLauncher;
    
    private WifiManager wifiManager;
    private BluetoothAdapter bluetoothAdapter;
    private DevicePolicyManager devicePolicyManager;
    private ComponentName adminComponentName;
    
    // Session manager for handling session timeouts
    private SessionManager sessionManager;
    private boolean isUpdatingUi = false;
    private boolean pendingBluetoothPolicyState = false;

    private final ActivityResultLauncher<String> bluetoothConnectPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    applyBluetoothToggle(pendingBluetoothPolicyState);
                } else {
                    Toast.makeText(this, "Bluetooth permission required to control Bluetooth", Toast.LENGTH_SHORT).show();
                    updateSwitchStates();
                }
            });

    private final ActivityResultLauncher<Intent> radioSettingsFallbackLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> updateSwitchStates());

    private static final String KEY_IS_LOGGED_IN = "isLoggedIn";
    private static final String KEY_IS_ADMIN = "isAdmin";
    private static final boolean KEY_EXPIRE=false;
    private static final int REQUEST_CODE_ENABLE_ADMIN = 1;

    // ModernLauncherActivity is the sole HOME activity
    
    // Permission request codes
    private static final int REQUEST_CODE_QUERY_ALL_PACKAGES = 200;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        try {
            UiPolishUtils.enableEdgeToEdge(this);
            setContentView(R.layout.activity_admin_dashboard);

            AppBarLayout appBar = findViewById(R.id.adminAppBar);
            LinearLayout content = findViewById(R.id.adminContentContainer);
            if (findViewById(R.id.adminRoot) != null && appBar != null && content != null) {
                final int baseBottom = content.getPaddingBottom();
                ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.adminRoot), (v, insets) -> {
                    Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                    appBar.setPadding(sys.left, sys.top, sys.right, 0);
                    content.setPadding(
                            content.getPaddingLeft(),
                            content.getPaddingTop(),
                            content.getPaddingRight(),
                            baseBottom + sys.bottom
                    );
                    return insets;
                });
            }
            
            // Initialize session manager
            sessionManager = SessionManager.getInstance(this);

            // Validate session AND enforce Admin role before proceeding
            if (!enforceAdminAccess()) {
                return;
            }
            
            // Set up toolbar
            MaterialToolbar toolbar = findViewById(R.id.toolbar);
            setSupportActionBar(toolbar);
            if (getSupportActionBar() != null) {
                getSupportActionBar().setDisplayShowTitleEnabled(true);
                getSupportActionBar().setTitle(R.string.admin_dashboard_title);
            }
            
            // Initialize services and managers
            initializeManagers();
            
            // Initialize views
            initializeViews();
            
            // Update switch states
            updateSwitchStates();

            // Initialize default whitelist if needed
            initializeDefaultWhitelist();
            
            // Set up click listeners
            setupClickListeners();
            
            // Setup back button handling
            setupBackButtonHandling();
        } catch (Exception e) {
            Log.e(TAG, "Error in onCreate", e);
        }
    }
    
    @Override
    protected void onResumeKiosk() {
        // Validate session AND enforce Admin role on resume
        if (!enforceAdminAccess()) {
            return;
        }
        if (!radioPolicyReceiverRegistered) {
            IntentFilter filter = new IntentFilter(AppConfig.ACTION_RADIO_POLICY_CHANGED);
            ContextCompat.registerReceiver(this, radioPolicyReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
            radioPolicyReceiverRegistered = true;
        }
        updateSwitchStates();
        updateKioskProtectionStatusBanner();
    }

    private void updateKioskProtectionStatusBanner() {
        if (cardKioskStatusWarning == null || textKioskStatusWarning == null) {
            return;
        }
        StringBuilder missing = new StringBuilder();
        boolean isDeviceOwner = devicePolicyManager != null
                && devicePolicyManager.isDeviceOwnerApp(getPackageName());
        if (!isDeviceOwner) {
            missing.append("• Device Owner not provisioned (full OS LockTask unavailable)\n");
        }
        if (!com.example.brahmastra.utils.PermissionUtils.isDefaultLauncher(this)) {
            missing.append("• Not set as Default Home Launcher\n");
        }
        if (!com.example.brahmastra.utils.PermissionUtils.isUsageStatsGranted(this)) {
            missing.append("• Usage Access missing (foreground watchdog degraded)\n");
        }
        if (!com.example.brahmastra.utils.PermissionUtils.isAccessibilityServiceEnabled(this)) {
            missing.append("• Accessibility Lock Protector disabled\n");
        }
        if (missing.length() > 0) {
            textKioskStatusWarning.setText(missing.toString().trim());
            cardKioskStatusWarning.setVisibility(android.view.View.VISIBLE);
        } else {
            cardKioskStatusWarning.setVisibility(android.view.View.GONE);
        }
    }

    private boolean enforceAdminAccess() {
        if (sessionManager == null || !sessionManager.validateSessionAndLogoutIfExpired(this)) {
            return false;
        }
        if (!sessionManager.isAdmin()) {
            Log.w(TAG, "Non-admin access attempt to AdminDashboardActivity blocked");
            SecurityAuditLogger.log(this, "UNAUTHORIZED_ADMIN_ACCESS", "Non-admin user blocked from AdminDashboard");
            Toast.makeText(this, "Admin access required", Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(this, ModernLauncherActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
            return false;
        }
        return true;
    }
    
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        try {
            getMenuInflater().inflate(R.menu.menu_admin_dashboard, menu);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error creating menu", e);
            return false;
        }
    }
    
    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_logout) {
            logout();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
    
    /**
     * Logout the user and navigate back to login screen
     */
    private void logout() {
        try {
            // Show confirmation dialog
            new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.logout_title)
                .setMessage(R.string.logout_message)
                .setPositiveButton(R.string.btn_yes, (dialog, which) -> {
                    // Clear login state
                    clearLoginState();
                    // Navigate to login screen
                    Intent intent = new Intent(this, LoginActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    intent.putExtra("should_logout", true);
                    startActivity(intent);
                    finish();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
        } catch (Exception e) {
            Log.e(TAG, "Error during logout", e);
            
            // Fallback if dialog fails
            clearLoginState();
            Intent intent = new Intent(this, LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            intent.putExtra("should_logout", true);
            startActivity(intent);
            finish();
        }
    }
    
    private void initializeManagers() {
        try {
            wifiManager = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            BluetoothManager bluetoothManager = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
            bluetoothAdapter = bluetoothManager != null ? bluetoothManager.getAdapter() : null;
            devicePolicyManager = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
            adminComponentName = new ComponentName(this, BrahmastraDeviceAdminReceiver.class);
        } catch (Exception e) {
            Log.e(TAG, "Error initializing managers", e);
        }
    }
    
    private void initializeViews() {
        try {
            switchWifi = findViewById(R.id.switchWifi);
            switchBluetooth = findViewById(R.id.switchBluetooth);
            textRadioEnforcementMode = findViewById(R.id.textRadioEnforcementMode);
            textWifiStatusDetail = findViewById(R.id.textWifiStatusDetail);
            textBluetoothStatusDetail = findViewById(R.id.textBluetoothStatusDetail);
            switchAllowUserSettings = findViewById(R.id.switchAllowUserSettings);
            switchShowAllApps = findViewById(R.id.switchShowAllApps);
            switchLockProtector = findViewById(R.id.switchLockProtector);
            switchBlockQuickSettings = findViewById(R.id.switchBlockQuickSettings);
            layoutPowerOffMenuText = findViewById(R.id.layoutPowerOffMenuText);
            textViewPowerOffMenuValues = findViewById(R.id.textViewPowerOffMenuValues);
            buttonEnableLockProtectorAccessibility = findViewById(R.id.buttonEnableLockProtectorAccessibility);
            buttonEnableAdmin = findViewById(R.id.buttonEnableAdmin);
            buttonSetupPermissions = findViewById(R.id.buttonSetupPermissions);
            buttonWhitelistApps = findViewById(R.id.buttonWhitelistApps);
            buttonWallpaperStyle = findViewById(R.id.buttonWallpaperStyle);
            buttonChangeAdminPassword = findViewById(R.id.buttonChangeAdminPassword);
            buttonViewAuditLog = findViewById(R.id.buttonViewAuditLog);
            buttonExitKioskMode = findViewById(R.id.buttonExitKioskMode);
            buttonExitAdmin = findViewById(R.id.buttonExitAdmin);
            cardKioskStatusWarning = findViewById(R.id.cardKioskStatusWarning);
            textKioskStatusWarning = findViewById(R.id.textKioskStatusWarning);
            buttonFixKioskStatus = findViewById(R.id.buttonFixKioskStatus);
            if (buttonFixKioskStatus != null) {
                buttonFixKioskStatus.setOnClickListener(v ->
                        new com.example.brahmastra.managers.PermissionManager(this)
                                .showGuidedPermissionWizard(this));
            }

            // Launcher UI
            buttonApplyLauncher = findViewById(R.id.buttonApplyLauncher);
        } catch (Exception e) {
            Log.e(TAG, "Error initializing views", e);
        }
    }
    
    private void setupClickListeners() {
        try {
            if (switchWifi != null) {
                switchWifi.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    if (isUpdatingUi) return;
                    applyWifiToggle(isChecked);
                });
            }

            if (switchBluetooth != null) {
                switchBluetooth.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    if (isUpdatingUi) return;
                    applyBluetoothToggle(isChecked);
                });
            }
            
            if (buttonEnableAdmin != null) {
                buttonEnableAdmin.setOnClickListener(v -> {
                    // ✅ Fix #5: Check if already device owner
                    if (devicePolicyManager != null && devicePolicyManager.isDeviceOwnerApp(getPackageName())) {
                        Log.i(TAG, "Already device-owner – skipping admin dialog");
                        Toast.makeText(this, "Already device owner - admin access granted", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    
                    // ✅ Fix #4: Stop overlays before admin request
                    com.example.brahmastra.services.OverlayService.stopOverlayService(this);
                    
                    Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
                    intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponentName);
                    // ✅ Fix #3: Use Intent.EXTRA_ADD_EXPLANATION instead
                    intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.device_admin_description));
                    startActivityForResult(intent, REQUEST_CODE_ENABLE_ADMIN);
                });
            }
            
            
            if (buttonSetupPermissions != null) {
                buttonSetupPermissions.setOnClickListener(v ->
                        new com.example.brahmastra.managers.PermissionManager(this).showGuidedPermissionWizard(this));
            }

            if (buttonWhitelistApps != null) {
                buttonWhitelistApps.setOnClickListener(v -> {
                    if (checkAndRequestQueryAllPackagesPermission()) {
                        openWhitelistAppsActivity();
                    }
                });
            }

            if (buttonWallpaperStyle != null) {
                buttonWallpaperStyle.setOnClickListener(v ->
                        startActivity(new Intent(this, WallpaperStyleActivity.class)));
            }

            if (buttonChangeAdminPassword != null) {
                buttonChangeAdminPassword.setOnClickListener(v -> showChangeAdminPasswordDialog());
            }

            if (buttonViewAuditLog != null) {
                buttonViewAuditLog.setOnClickListener(v -> showSecurityAuditLogDialog());
            }
            
            if (buttonExitAdmin != null) {
                buttonExitAdmin.setOnClickListener(v -> logout());
            }

            if (buttonExitKioskMode != null) {
                buttonExitKioskMode.setOnClickListener(v ->
                        promptPasswordForKioskExit(this::performExitKioskMode));
            }

            if (buttonApplyLauncher != null) {
                buttonApplyLauncher.setOnClickListener(v -> applyLauncherSelection());
            }

            setupLockProtectorListeners();
        } catch (Exception e) {
            Log.e(TAG, "Error setting up click listeners", e);
        }
    }
    
    private void applyWifiToggle(boolean allow) {
        SystemControlManager.RadioApplyResult result = SystemControlManager.applyWifiPolicy(this, allow);
        ensureNetworkMonitorServiceRunning();
        if (result == SystemControlManager.RadioApplyResult.APPLIED) {
            Toast.makeText(this, "Wi-Fi " + (allow ? "enabled (Admin granted)" : "disabled & locked"), Toast.LENGTH_SHORT).show();
        } else {
            offerWifiManualActionDialog(allow);
        }
    }

    private void applyBluetoothToggle(boolean allow) {
        SystemControlManager.RadioApplyResult result = SystemControlManager.applyBluetoothPolicy(this, allow);
        ensureNetworkMonitorServiceRunning();
        switch (result) {
            case APPLIED:
                Toast.makeText(this, "Bluetooth " + (allow ? "enabled (Admin granted)" : "disabled & locked"), Toast.LENGTH_SHORT).show();
                break;
            case MISSING_PERMISSION:
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    pendingBluetoothPolicyState = allow;
                    bluetoothConnectPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT);
                } else {
                    offerBluetoothManualActionDialog(allow);
                }
                break;
            case UNSUPPORTED:
                Toast.makeText(this, "Bluetooth adapter not available", Toast.LENGTH_SHORT).show();
                updateSwitchStates();
                break;
            case NEEDS_USER_ACTION:
            case BLOCKED_BY_RESTRICTION:
            default:
                offerBluetoothManualActionDialog(allow);
                break;
        }
    }

    private void offerWifiManualActionDialog(boolean allow) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(allow ? "Enable Wi-Fi" : "Disable Wi-Fi")
                .setMessage("Wi-Fi policy saved (" + (allow ? "Allowed" : "Blocked")
                        + "). On non-Device-Owner Android 10+ devices, tap Open Wi-Fi Panel to toggle Wi-Fi.")
                .setPositiveButton("Open Wi-Fi Panel", (dialog, which) -> {
                    try {
                        grantTemporarySettingsUnlock();
                        Intent intent = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                                ? new Intent(Settings.Panel.ACTION_WIFI)
                                : new Intent(Settings.ACTION_WIFI_SETTINGS);
                        if (intent.resolveActivity(getPackageManager()) == null) {
                            intent = new Intent(Settings.ACTION_WIFI_SETTINGS);
                        }
                        radioSettingsFallbackLauncher.launch(intent);
                    } catch (Exception e) {
                        Log.w(TAG, "Unable to open Wi-Fi panel", e);
                        Toast.makeText(this, "Unable to open Wi-Fi settings", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(android.R.string.ok, null)
                .show();
    }

    private void offerBluetoothManualActionDialog(boolean allow) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(allow ? "Enable Bluetooth" : "Disable Bluetooth")
                .setMessage("Bluetooth policy saved (" + (allow ? "Allowed" : "Blocked")
                        + "). On non-Device-Owner Android 13+ devices, tap Open Bluetooth to toggle Bluetooth.")
                .setPositiveButton("Open Bluetooth", (dialog, which) -> {
                    try {
                        grantTemporarySettingsUnlock();
                        Intent intent = allow
                                ? new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                                : new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
                        if (intent.resolveActivity(getPackageManager()) == null) {
                            intent = new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
                        }
                        radioSettingsFallbackLauncher.launch(intent);
                    } catch (Exception e) {
                        Log.w(TAG, "Unable to open Bluetooth settings", e);
                        Toast.makeText(this, "Unable to open Bluetooth settings", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(android.R.string.ok, null)
                .show();
    }

    private void grantTemporarySettingsUnlock() {
        getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE)
                .edit()
                .putLong(AppConfig.KEY_SETTINGS_UNLOCKED_UNTIL, System.currentTimeMillis() + 60_000L)
                .apply();
    }

    private void ensureNetworkMonitorServiceRunning() {
        try {
            Intent serviceIntent = new Intent(this, NetworkMonitorService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
        } catch (Exception e) {
            Log.w(TAG, "Unable to start NetworkMonitorService: " + e.getMessage());
            Toast.makeText(this, "Warning: Network watchdog service could not start", Toast.LENGTH_LONG).show();
        }
    }

    private void updateSwitchStates() {
        boolean previousUpdatingState = isUpdatingUi;
        isUpdatingUi = true;
        try {
            if (switchWifi != null) {
                switchWifi.setChecked(SystemControlManager.isWifiAllowed(this));
            }

            if (switchBluetooth != null) {
                switchBluetooth.setChecked(SystemControlManager.isBluetoothAllowed(this));
            }

            updateRadioEnforcementStatusUi();

            if (devicePolicyManager != null && adminComponentName != null && buttonEnableAdmin != null) {
                boolean isAdminActive = devicePolicyManager.isAdminActive(adminComponentName);
                buttonEnableAdmin.setText(isAdminActive ? R.string.device_admin_disable : R.string.device_admin_enable);
            }
            updateLockProtectorUI();
        } catch (Exception e) {
            Log.e(TAG, "Error updating switch states", e);
        } finally {
            isUpdatingUi = previousUpdatingState;
        }
    }

    private void updateRadioEnforcementStatusUi() {
        SystemControlManager.EnforcementSnapshot snapshot = SystemControlManager.getCurrentSnapshot(this);
        if (textRadioEnforcementMode != null) {
            textRadioEnforcementMode.setText(snapshot.isDeviceOwner
                    ? "Device Owner: Hard OS Lock"
                    : "Standard Mode: Best-Effort Watchdog");
        }
        applyRadioDetail(textWifiStatusDetail, snapshot.wifiState);
        applyRadioDetail(textBluetoothStatusDetail, snapshot.bluetoothState);
    }

    private void applyRadioDetail(TextView tv, SystemControlManager.EnforcementState state) {
        if (tv == null) {
            return;
        }
        switch (state) {
            case VIOLATION_RADIO_ON:
                tv.setText("Policy: Blocked · Hardware: ON");
                tv.setTextColor(com.example.brahmastra.utils.ThemeHelper.resolveColorAttr(
                        this, androidx.appcompat.R.attr.colorError, 0xFFB3261E));
                tv.setVisibility(android.view.View.VISIBLE);
                break;
            case PERMISSION_MISSING:
                tv.setText("Bluetooth permission missing");
                tv.setTextColor(com.example.brahmastra.utils.ThemeHelper.resolveColorAttr(
                        this, androidx.appcompat.R.attr.colorError, 0xFFB3261E));
                tv.setVisibility(android.view.View.VISIBLE);
                break;
            case LOCKED_OS_ENFORCED:
                tv.setText("Policy: Blocked · Locked");
                tv.setTextColor(com.example.brahmastra.utils.ThemeHelper.resolveColorAttr(
                        this, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF5F6368));
                tv.setVisibility(android.view.View.VISIBLE);
                break;
            case UNSUPPORTED:
                tv.setText("Hardware unavailable");
                tv.setTextColor(com.example.brahmastra.utils.ThemeHelper.resolveColorAttr(
                        this, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF5F6368));
                tv.setVisibility(android.view.View.VISIBLE);
                break;
            case ALLOWED:
            default:
                tv.setVisibility(android.view.View.GONE);
                break;
        }
    }
    
    private void resetCredentials() {
        // In a real implementation, this would reset credentials to defaults or open a dialog
        // to set new credentials that would be securely stored
    }

    private void applyLauncherSelection() {
        try {
            ComponentName modern = new ComponentName(this, ModernLauncherActivity.class);
            setComponentEnabled(modern, true);

            Toast.makeText(this, R.string.launcher_updated_message, Toast.LENGTH_SHORT).show();

            Intent homeIntent = new Intent(Intent.ACTION_MAIN);
            homeIntent.addCategory(Intent.CATEGORY_HOME);
            homeIntent.addCategory(Intent.CATEGORY_DEFAULT);
            homeIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(homeIntent);

        } catch (Exception e) {
            Log.e(TAG, "Error setting default launcher", e);
            Toast.makeText(this, getString(R.string.launcher_update_failed) + ": " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void performExitKioskMode() {
        try {
            try {
                stopLockTask();
            } catch (Exception e) {
                Log.w(TAG, "stopLockTask failed or not in LockTask mode: " + e.getMessage());
            }

            BrahmastraDeviceAdminReceiver.removeKioskPolicies(this);
            KioskPersistenceService.stopService(this);
            OverlayService.stopOverlayService(this);
            SecurityAuditLogger.log(this, "KIOSK_EXITED_BY_ADMIN", "Admin exited kiosk mode");
            clearLoginState();
            Toast.makeText(this, "Kiosk mode disabled. You can now switch launchers.", Toast.LENGTH_LONG).show();

            try {
                Intent homeSettings = new Intent(Settings.ACTION_HOME_SETTINGS);
                startActivity(homeSettings);
            } catch (Exception e) {
                Log.w(TAG, "Could not open home settings: " + e.getMessage());
            }
            finish();
        } catch (Exception e) {
            Log.e(TAG, "Error exiting kiosk mode", e);
            Toast.makeText(this, "Error exiting kiosk mode: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void setComponentEnabled(ComponentName componentName, boolean enabled) {
        try {
            int newState = enabled ?
                    android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED :
                    android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
            getPackageManager().setComponentEnabledSetting(
                    componentName,
                    newState,
                    android.content.pm.PackageManager.DONT_KILL_APP
            );
        } catch (Exception e) {
            Log.e(TAG, "Error setting component state for " + componentName, e);
        }
    }
    
    private void clearLoginState() {
        try {
            SessionManager.getInstance(this).clearSession();
            Log.d(TAG, "Login session cleared via SessionManager");
        } catch (Exception e) {
            Log.e(TAG, "Error clearing login state", e);
        }
    }
    
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CODE_ENABLE_ADMIN) {
            updateSwitchStates();
        } else if (requestCode == REQUEST_CODE_QUERY_ALL_PACKAGES) {
            // Check if permission was granted after returning from settings
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (checkSelfPermission(android.Manifest.permission.QUERY_ALL_PACKAGES) == PackageManager.PERMISSION_GRANTED) {
                    openWhitelistAppsActivity();
                } else {
                    Toast.makeText(this, "Permission required to manage app whitelist", Toast.LENGTH_LONG).show();
                }
            }
        }
    }
    
    /**
     * Setup back button handling for all Android versions
     */
    private void setupBackButtonHandling() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                // Show logout confirmation instead of navigating back
                logout();
            }
        });
    }
    
    @Override
    @SuppressLint("MissingSuperCall")
    public void onBackPressed() {
        // This method only gets called on older Android versions
        // For newer versions, we use the OnBackPressedCallback
        // Don't call super to avoid navigating back
        logout();
    }
    
    // Also clear login state when the app is paused
    @Override
    protected void onPause() {
        if (radioPolicyReceiverRegistered) {
            try {
                unregisterReceiver(radioPolicyReceiver);
            } catch (Exception ignored) {
            }
            radioPolicyReceiverRegistered = false;
        }
        super.onPause();
        // Don't clear login state when app is paused, only when explicitly logging out
    }
    
    // Also clear login state when the app is stopped
    @Override
    protected void onStop() {
        super.onStop();
        // Don't clear login state when app is stopped, only when explicitly logging out
    }
    
    /**
     * Checks if all required permissions are granted
     * @return true if all permissions are granted, false otherwise
     */
    private boolean areAllPermissionsGranted() {
        // Check basic permissions
        String[] REQUIRED_PERMISSIONS = {
            android.Manifest.permission.ACCESS_NETWORK_STATE,
            android.Manifest.permission.CHANGE_WIFI_STATE,
            android.Manifest.permission.CHANGE_NETWORK_STATE,
            android.Manifest.permission.BLUETOOTH_ADMIN,
            android.Manifest.permission.BLUETOOTH,
            android.Manifest.permission.RECEIVE_BOOT_COMPLETED
        };
        
        for (String permission : REQUIRED_PERMISSIONS) {
            if (checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        
        // Check Android 12+ Bluetooth permissions
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            String[] BLUETOOTH_PERMISSIONS_31 = {
                android.Manifest.permission.BLUETOOTH_CONNECT,
                android.Manifest.permission.BLUETOOTH_SCAN
            };
            
            for (String permission : BLUETOOTH_PERMISSIONS_31) {
                if (checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    return false;
                }
            }
        }
        
        // Check Android 13+ Notification permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != 
                    android.content.pm.PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        
        // Check Android 11+ Package Query permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (checkSelfPermission(android.Manifest.permission.QUERY_ALL_PACKAGES) != 
                    android.content.pm.PackageManager.PERMISSION_GRANTED) {
                Log.w(TAG, "QUERY_ALL_PACKAGES permission not granted");
                // Don't fail startup for this permission, just log it
                // Admin can grant it when trying to use whitelist feature
            }
        }
        
        return true;
    }
    
    /**
     * Initialize default whitelist apps on first run
     */
    private void initializeDefaultWhitelist() {
        try {
            SharedPreferences prefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
            boolean whitelistInitialized = prefs.getBoolean("whitelist_initialized", false);

            if (!whitelistInitialized && !prefs.contains(AppConfig.KEY_WHITELISTED_APPS)) {
                Set<String> defaultWhitelist = new HashSet<>(Arrays.asList(AppConfig.ALLOWED_PACKAGES));
                SharedPreferences.Editor editor = prefs.edit();
                editor.putStringSet(AppConfig.KEY_WHITELISTED_APPS, defaultWhitelist);
                editor.putBoolean("whitelist_initialized", true);
                editor.apply();

                Log.d(TAG, "Initialized default whitelist from AppConfig.ALLOWED_PACKAGES");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error initializing default whitelist", e);
        }
    }
    
    /**
     * Check and request QUERY_ALL_PACKAGES permission for Android 11+
     */
    private boolean checkAndRequestQueryAllPackagesPermission() {
        // QUERY_ALL_PACKAGES is a manifest-declared permission, not a runtime/settings toggle.
        return true;
    }
    
    /**
     * Open the WhitelistAppsActivity
     */
    private void openWhitelistAppsActivity() {
        try {
            Intent intent = new Intent(this, WhitelistAppsActivity.class);
            startActivity(intent);
        } catch (Exception e) {
            Log.e(TAG, "Error opening whitelist apps activity", e);
            Toast.makeText(this, "Error opening app whitelist", Toast.LENGTH_SHORT).show();
        }
    }

    private void setupLockProtectorListeners() {
        SharedPreferences prefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);

        if (switchLockProtector != null) {
            switchLockProtector.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isUpdatingUi) return;
                prefs.edit().putBoolean(AppConfig.KEY_LOCK_PROTECTOR_ENABLED, isChecked).apply();
                Toast.makeText(this,
                        "Lock Screen Protector " + (isChecked ? "enabled" : "disabled"),
                        Toast.LENGTH_SHORT).show();
            });
        }

        if (switchBlockQuickSettings != null) {
            switchBlockQuickSettings.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isUpdatingUi) return;
                prefs.edit().putBoolean(AppConfig.KEY_BLOCK_QUICK_SETTINGS, isChecked).apply();
                Toast.makeText(this,
                        "Quick Settings lock protection " + (isChecked ? "enabled" : "disabled"),
                        Toast.LENGTH_SHORT).show();
            });
        }

        if (switchAllowUserSettings != null) {
            switchAllowUserSettings.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isUpdatingUi) return;
                prefs.edit().putBoolean(AppConfig.KEY_ALLOW_USER_SETTINGS, isChecked).apply();
                Toast.makeText(this,
                        "User Settings access " + (isChecked ? "granted by Admin" : "locked"),
                        Toast.LENGTH_SHORT).show();
            });
        }

        if (switchShowAllApps != null) {
            switchShowAllApps.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isUpdatingUi) return;
                prefs.edit().putBoolean(AppConfig.KEY_SHOW_ALL_APPS, isChecked).apply();
                BrahmastraDeviceAdminReceiver.syncLockTaskPackages(this);
                Intent refreshIntent = new Intent(AppConfig.ACTION_REFRESH_APP_LIST);
                refreshIntent.setPackage(getPackageName());
                sendBroadcast(refreshIntent);
                Toast.makeText(this,
                        isChecked ? "Launcher will show ALL installed apps" : "Launcher will show only selected apps",
                        Toast.LENGTH_SHORT).show();
            });
        }

        if (layoutPowerOffMenuText != null) {
            layoutPowerOffMenuText.setOnClickListener(v -> showEditPowerOffMenuTextDialog());
        }

        if (buttonEnableLockProtectorAccessibility != null) {
            buttonEnableLockProtectorAccessibility.setOnClickListener(v -> {
                try {
                    Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
                    startActivity(intent);
                } catch (Exception e) {
                    Log.e(TAG, "Error opening accessibility settings", e);
                    Toast.makeText(this, "Unable to open Accessibility Settings", Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    private void updateLockProtectorUI() {
        isUpdatingUi = true;
        try {
            SharedPreferences prefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
            if (switchAllowUserSettings != null) {
                switchAllowUserSettings.setChecked(prefs.getBoolean(AppConfig.KEY_ALLOW_USER_SETTINGS, false));
            }
            if (switchShowAllApps != null) {
                switchShowAllApps.setChecked(prefs.getBoolean(AppConfig.KEY_SHOW_ALL_APPS, false));
            }
            if (switchLockProtector != null) {
                switchLockProtector.setChecked(prefs.getBoolean(AppConfig.KEY_LOCK_PROTECTOR_ENABLED, true));
            }
            if (switchBlockQuickSettings != null) {
                switchBlockQuickSettings.setChecked(prefs.getBoolean(AppConfig.KEY_BLOCK_QUICK_SETTINGS, true));
            }
            if (textViewPowerOffMenuValues != null) {
                String texts = prefs.getString(AppConfig.KEY_POWER_OFF_MENU_TEXTS, AppConfig.DEFAULT_POWER_OFF_MENU_TEXTS);
                textViewPowerOffMenuValues.setText(texts);
            }
            if (buttonEnableLockProtectorAccessibility != null) {
                boolean active = LockScreenProtectorService.isServiceEnabled(this);
                buttonEnableLockProtectorAccessibility.setText(
                        active ? R.string.lock_protector_accessibility_active : R.string.lock_protector_accessibility_enable
                );
            }
        } finally {
            isUpdatingUi = false;
        }
    }

    private void showChangeAdminPasswordDialog() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad, pad, pad);

        EditText currentInput = new EditText(this);
        currentInput.setHint("Current Password");
        currentInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        container.addView(currentInput);

        EditText newInput = new EditText(this);
        newInput.setHint("New Password (min 4 chars)");
        newInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        container.addView(newInput);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Change Admin Password")
                .setView(container)
                .setPositiveButton("Update", (dialog, which) -> {
                    String currentPwd = currentInput.getText() != null ? currentInput.getText().toString().trim() : "";
                    String newPwd = newInput.getText() != null ? newInput.getText().toString().trim() : "";
                    if (!verifyAdminPasswordWithLockout(currentPwd)) {
                        return;
                    }
                    if (newPwd.length() < 4) {
                        Toast.makeText(this, "New password must be at least 4 characters", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    com.example.brahmastra.utils.SecureCredentialManager.setAdminPassword(this, newPwd);
                    com.example.brahmastra.utils.SecurityAuditLogger.log(this, "ADMIN_PASSWORD_CHANGED", "Admin updated password");
                    Toast.makeText(this, "Admin password updated securely", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void showSecurityAuditLogDialog() {
        String logs = com.example.brahmastra.utils.SecurityAuditLogger.readRecentLogs(this, 50);
        new MaterialAlertDialogBuilder(this)
                .setTitle("Security Audit Log")
                .setMessage(logs)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void showEditPowerOffMenuTextDialog() {
        SharedPreferences prefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
        String current = prefs.getString(AppConfig.KEY_POWER_OFF_MENU_TEXTS, AppConfig.DEFAULT_POWER_OFF_MENU_TEXTS);

        EditText input = new EditText(this);
        input.setText(current);
        input.setHint(R.string.power_off_menu_dialog_hint);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad, pad, pad);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.power_off_menu_dialog_title)
                .setMessage(R.string.power_off_menu_text_warning)
                .setView(input)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String updated = input.getText() != null ? input.getText().toString().trim() : "";
                    if (updated.isEmpty()) {
                        updated = AppConfig.DEFAULT_POWER_OFF_MENU_TEXTS;
                    }
                    prefs.edit().putString(AppConfig.KEY_POWER_OFF_MENU_TEXTS, updated).apply();
                    updateLockProtectorUI();
                    Toast.makeText(this, "Power Off menu text updated", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }
} 