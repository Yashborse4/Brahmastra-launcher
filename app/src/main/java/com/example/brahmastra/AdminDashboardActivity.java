package com.example.brahmastra;

import android.annotation.SuppressLint;
import android.app.admin.DevicePolicyManager;
import android.bluetooth.BluetoothAdapter;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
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
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.activity.OnBackPressedCallback;

import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;
import com.example.brahmastra.services.LockScreenProtectorService;
import com.example.brahmastra.utils.SessionManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.switchmaterial.SwitchMaterial;

import java.util.HashSet;
import java.util.Set;

public class AdminDashboardActivity extends AppCompatActivity {

    private static final String TAG = "AdminDashboardActivity";
    private SwitchMaterial switchWifi;
    private SwitchMaterial switchBluetooth;
    private SwitchMaterial switchAllowUserSettings;
    private SwitchMaterial switchShowAllApps;
    private SwitchMaterial switchLockProtector;
    private SwitchMaterial switchBlockQuickSettings;
    private LinearLayout layoutPowerOffMenuText;
    private TextView textViewPowerOffMenuValues;
    private MaterialButton buttonEnableLockProtectorAccessibility;
    private MaterialButton buttonEnableAdmin;
    private MaterialButton buttonSetupPermissions;
    private MaterialButton buttonWhitelistApps;
    private MaterialButton buttonChangeAdminPassword;
    private MaterialButton buttonViewAuditLog;
    private MaterialButton buttonExitAdmin;

    // Launcher controls
    private RadioGroup radioGroupLauncher;
    private MaterialRadioButton radioMainLauncher;
    private MaterialRadioButton radioModernLauncher;
    private MaterialButton buttonApplyLauncher;
    
    private WifiManager wifiManager;
    private BluetoothAdapter bluetoothAdapter;
    private DevicePolicyManager devicePolicyManager;
    private ComponentName adminComponentName;
    
    // Session manager for handling session timeouts
    private SessionManager sessionManager;
    private boolean isUpdatingUi = false;

    private static final String PREF_NAME = "BrahmastraPrefs";
    private static final String KEY_IS_LOGGED_IN = "isLoggedIn";
    private static final String KEY_IS_ADMIN = "isAdmin";
    private static final boolean KEY_EXPIRE=false;
    private static final int REQUEST_CODE_ENABLE_ADMIN = 1;

    // Preferences for launcher
    private static final String KEY_LAUNCHER_SELECTION = "launcher_selection"; // values: "classic" or "modern"
    
    // Permission request codes
    private static final int REQUEST_CODE_QUERY_ALL_PACKAGES = 200;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        try {
            setContentView(R.layout.activity_admin_dashboard);
            
            // Initialize session manager
            sessionManager = SessionManager.getInstance(this);
            
            // Validate session before proceeding
            if (!sessionManager.validateSessionAndLogoutIfExpired(this)) {
                // Session expired, user will be redirected to login
                return;
            }
            
            // Set up toolbar
            Toolbar toolbar = findViewById(R.id.toolbar);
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

            // Initialize launcher UI state
            initLauncherUIState();
            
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
    protected void onResume() {
        super.onResume();
        
        // Validate session on resume to catch timeouts when user returns
        if (sessionManager != null && !sessionManager.validateSessionAndLogoutIfExpired(this)) {
            // Session expired, user will be redirected to login
            return;
        }
        updateLockProtectorUI();
    }
    
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        try {
            getMenuInflater().inflate(R.menu.menu_admin_dashboard, menu);
            // Add logout menu item
            menu.add(Menu.NONE, R.id.action_logout, Menu.NONE, R.string.action_logout)
                .setIcon(android.R.drawable.ic_lock_power_off)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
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
            bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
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
            buttonChangeAdminPassword = findViewById(R.id.buttonChangeAdminPassword);
            buttonViewAuditLog = findViewById(R.id.buttonViewAuditLog);
            buttonExitAdmin = findViewById(R.id.buttonExitAdmin);

            // Launcher UI
            radioGroupLauncher = findViewById(R.id.radioGroupLauncher);
            radioMainLauncher = findViewById(R.id.radioMainLauncher);
            radioModernLauncher = findViewById(R.id.radioModernLauncher);
            buttonApplyLauncher = findViewById(R.id.buttonApplyLauncher);
        } catch (Exception e) {
            Log.e(TAG, "Error initializing views", e);
        }
    }
    
    private void setupClickListeners() {
        try {
            if (switchWifi != null) {
                switchWifi.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE)
                            .edit()
                            .putBoolean(AppConfig.KEY_ALLOW_USER_WIFI, isChecked)
                            .apply();
                    BrahmastraDeviceAdminReceiver.setWifiRestricted(this, !isChecked);
                    if (wifiManager != null) {
                        wifiManager.setWifiEnabled(isChecked);
                        Toast.makeText(this, "Wi-Fi " + (isChecked ? "enabled (Admin granted)" : "disabled & locked"), Toast.LENGTH_SHORT).show();
                    }
                });
            }
            
            if (switchBluetooth != null) {
                switchBluetooth.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    if (bluetoothAdapter != null) {
                        try {
                            if (isChecked) {
                                // Check for Bluetooth permissions based on Android version
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    // For Android 12+ (API 31+), we need explicit BLUETOOTH_CONNECT permission
                                    if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == 
                                            android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                        bluetoothAdapter.enable();
                                    } else {
                                        Toast.makeText(this, "Bluetooth permission not granted", Toast.LENGTH_SHORT).show();
                                        // Reset the switch state since we couldn't perform the action
                                        buttonView.setChecked(false);
                                        return;
                                    }
                                } else {
                                    // For Android 11 and below
                                    bluetoothAdapter.enable();
                                }
                            } else {
                                // Same permission check for disabling
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == 
                                            android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                        bluetoothAdapter.disable();
                                    } else {
                                        Toast.makeText(this, "Bluetooth permission not granted", Toast.LENGTH_SHORT).show();
                                        // Reset the switch state since we couldn't perform the action
                                        buttonView.setChecked(true);
                                        return;
                                    }
                                } else {
                                    bluetoothAdapter.disable();
                                }
                            }
                            getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE)
                                    .edit()
                                    .putBoolean(AppConfig.KEY_ALLOW_USER_BLUETOOTH, isChecked)
                                    .apply();
                            BrahmastraDeviceAdminReceiver.setBluetoothRestricted(this, !isChecked);
                            Toast.makeText(this, "Bluetooth " + (isChecked ? "enabled (Admin granted)" : "disabled & locked"), Toast.LENGTH_SHORT).show();
                        } catch (SecurityException e) {
                            Log.e(TAG, "Permission denied for Bluetooth operation", e);
                            Toast.makeText(this, "Permission denied: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                            // Reset the switch to its previous state
                            buttonView.setChecked(!isChecked);
                        }
                    }
                });
            }
            
            if (buttonEnableAdmin != null) {
                buttonEnableAdmin.setOnClickListener(v -> {
                    // ✅ Fix #5: Check if already device owner
                    if (devicePolicyManager.isDeviceOwnerApp(getPackageName())) {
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

            if (buttonChangeAdminPassword != null) {
                buttonChangeAdminPassword.setOnClickListener(v -> showChangeAdminPasswordDialog());
            }

            if (buttonViewAuditLog != null) {
                buttonViewAuditLog.setOnClickListener(v -> showSecurityAuditLogDialog());
            }
            
            if (buttonExitAdmin != null) {
                buttonExitAdmin.setOnClickListener(v -> logout());
            }

            if (buttonApplyLauncher != null) {
                buttonApplyLauncher.setOnClickListener(v -> applyLauncherSelection());
            }

            setupLockProtectorListeners();
        } catch (Exception e) {
            Log.e(TAG, "Error setting up click listeners", e);
        }
    }
    
    private void updateSwitchStates() {
        try {
            if (wifiManager != null && switchWifi != null) {
                switchWifi.setChecked(wifiManager.isWifiEnabled());
            }
            
            if (bluetoothAdapter != null && switchBluetooth != null) {
                switchBluetooth.setChecked(bluetoothAdapter.isEnabled());
            }
            
            if (devicePolicyManager != null && adminComponentName != null && buttonEnableAdmin != null) {
                boolean isAdminActive = devicePolicyManager.isAdminActive(adminComponentName);
                buttonEnableAdmin.setText(isAdminActive ? R.string.device_admin_disable : R.string.device_admin_enable);
            }
            updateLockProtectorUI();
        } catch (Exception e) {
            Log.e(TAG, "Error updating switch states", e);
        }
    }
    
    private void resetCredentials() {
        // In a real implementation, this would reset credentials to defaults or open a dialog
        // to set new credentials that would be securely stored
    }

    private void initLauncherUIState() {
        try {
            String current = detectCurrentLauncherVariant();
            if ("modern".equals(current)) {
                if (radioModernLauncher != null) radioModernLauncher.setChecked(true);
            } else {
                if (radioMainLauncher != null) radioMainLauncher.setChecked(true);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error initializing launcher UI state", e);
        }
    }

    private String detectCurrentLauncherVariant() {
        try {
            // Determine which of our activities is currently enabled as HOME
            ComponentName classic = new ComponentName(this, MainActivity.class);
            ComponentName modern = new ComponentName(this, ModernLauncherActivity.class);
            int classicState = getPackageManager().getComponentEnabledSetting(classic);
            int modernState = getPackageManager().getComponentEnabledSetting(modern);

            // Default state for components not explicitly set is COMPONENT_ENABLED_STATE_DEFAULT
            // Both have HOME intent filters; pick the one enabled, or fallback by resolving HOME intent
            if (modernState == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED &&
                classicState != android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return "modern";
            }
            if (classicState == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED &&
                modernState != android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return "classic";
            }

            // Resolve current HOME to check which is used
            Intent homeIntent = new Intent(Intent.ACTION_MAIN);
            homeIntent.addCategory(Intent.CATEGORY_HOME);
            homeIntent.addCategory(Intent.CATEGORY_DEFAULT);
            android.content.pm.ResolveInfo info = getPackageManager().resolveActivity(homeIntent, 0);
            if (info != null && info.activityInfo != null) {
                String name = info.activityInfo.name;
                if (name != null && name.endsWith("ModernLauncherActivity")) return "modern";
                if (name != null && name.endsWith("MainActivity")) return "classic";
            }
        } catch (Exception e) {
            Log.e(TAG, "Error detecting current launcher", e);
        }
        // Fallback to preference
        SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
        return prefs.getString(KEY_LAUNCHER_SELECTION, "modern");
    }

    private void applyLauncherSelection() {
        try {
            boolean chooseModern = radioModernLauncher != null && radioModernLauncher.isChecked();
            String selection = chooseModern ? "modern" : "classic";

            SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
            prefs.edit().putString(KEY_LAUNCHER_SELECTION, selection).apply();

            ComponentName classic = new ComponentName(this, MainActivity.class);
            ComponentName modern = new ComponentName(this, ModernLauncherActivity.class);

            // Enable chosen, disable the other
            if (chooseModern) {
                setComponentEnabled(modern, true);
                setComponentEnabled(classic, false);
            } else {
                setComponentEnabled(classic, true);
                setComponentEnabled(modern, false);
            }

            Toast.makeText(this, R.string.launcher_updated_message, Toast.LENGTH_SHORT).show();

            // Optionally trigger HOME to apply immediately
            Intent homeIntent = new Intent(Intent.ACTION_MAIN);
            homeIntent.addCategory(Intent.CATEGORY_HOME);
            homeIntent.addCategory(Intent.CATEGORY_DEFAULT);
            homeIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(homeIntent);

        } catch (Exception e) {
            Log.e(TAG, "Error applying launcher selection", e);
            Toast.makeText(this, getString(R.string.launcher_update_failed) + ": " + e.getMessage(), Toast.LENGTH_LONG).show();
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
            if (sessionManager != null) {
                sessionManager.clearSession();
                Log.d(TAG, "Login session cleared via SessionManager");
            } else {
                // Fallback to direct SharedPreferences if SessionManager is not available
                SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
                if (prefs != null) {
                    SharedPreferences.Editor editor = prefs.edit();
                    editor.putBoolean(KEY_IS_LOGGED_IN, false);
                    editor.putBoolean(KEY_IS_ADMIN, false);
                    editor.apply();
                    Log.d(TAG, "Login state cleared via SharedPreferences fallback");
                }
            }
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
            SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
            boolean whitelistInitialized = prefs.getBoolean("whitelist_initialized", false);
            
            if (!whitelistInitialized) {
                // Add default legacy apps to whitelist on first run
                Set<String> defaultWhitelist = new HashSet<>();
                defaultWhitelist.add("com.fighterchecks");
                defaultWhitelist.add("com.loomswire");
                defaultWhitelist.add("com.su30");
                
                SharedPreferences.Editor editor = prefs.edit();
                editor.putStringSet(WhitelistAppsActivity.getWhitelistKey(), defaultWhitelist);
                editor.putBoolean("whitelist_initialized", true);
                editor.apply();
                
                Log.d(TAG, "Initialized default whitelist with legacy apps");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error initializing default whitelist", e);
        }
    }
    
    /**
     * Check and request QUERY_ALL_PACKAGES permission for Android 11+
     */
    private boolean checkAndRequestQueryAllPackagesPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // For Android 11+, we need QUERY_ALL_PACKAGES permission
            if (checkSelfPermission(android.Manifest.permission.QUERY_ALL_PACKAGES) != PackageManager.PERMISSION_GRANTED) {
                // Show explanation dialog
                new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.package_query_permission_title)
                    .setMessage(R.string.package_query_permission_message)
                    .setPositiveButton(R.string.open_settings, (dialog, which) -> {
                        try {
                            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                            Uri uri = Uri.fromParts("package", getPackageName(), null);
                            intent.setData(uri);
                            startActivityForResult(intent, REQUEST_CODE_QUERY_ALL_PACKAGES);
                        } catch (Exception e) {
                            Log.e(TAG, "Error opening app settings", e);
                            Toast.makeText(this, "Unable to open settings", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton(R.string.btn_cancel, null)
                    .show();
                return false;
            }
        }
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
                    if (!com.example.brahmastra.utils.SecureCredentialManager.verifyAdminPassword(this, currentPwd)) {
                        Toast.makeText(this, "Current password is incorrect", Toast.LENGTH_SHORT).show();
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