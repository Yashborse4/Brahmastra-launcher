package com.example.brahmastra;

import android.Manifest;
import android.app.admin.DevicePolicyManager;
import android.app.role.RoleManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.constraintlayout.widget.ConstraintSet;

import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;
import com.example.brahmastra.services.NetworkMonitorService;
import com.example.brahmastra.services.OverlayService;
import com.example.brahmastra.utils.StatusBarController;
import com.example.brahmastra.utils.PermissionUtils;
import com.example.brahmastra.managers.PermissionManager;
import com.example.brahmastra.initializers.BootInitializer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class MainActivity extends AppCompatActivity {
    
    private static final String PREFS_NAME = "SetupPrefs";
    private static final String SETUP_COMPLETE_KEY = "isSetupComplete";
    
    private static final String TAG = "MainActivity";
    private static final int REQUEST_CODE_ENABLE_ADMIN = 1;
    
    // All required permissions for launcher and kiosk functionality
    private static final String[] REQUIRED_PERMISSIONS = {
            Manifest.permission.ACCESS_NETWORK_STATE,
            Manifest.permission.CHANGE_WIFI_STATE,
            Manifest.permission.CHANGE_NETWORK_STATE,
            Manifest.permission.BLUETOOTH_ADMIN,
            Manifest.permission.BLUETOOTH,
            Manifest.permission.RECEIVE_BOOT_COMPLETED,
            Manifest.permission.ACCESS_WIFI_STATE,
            Manifest.permission.USE_FULL_SCREEN_INTENT,
            Manifest.permission.QUERY_ALL_PACKAGES,        // Essential for launcher to see all apps
            Manifest.permission.READ_PHONE_STATE,          // Device identification
    };

    // Android 12+ specific permissions
    private static final String[] BLUETOOTH_PERMISSIONS_31 = {
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN
    };

    // Android 13+ specific permissions
    private static final String[] NOTIFICATION_PERMISSIONS_33 = {
            Manifest.permission.POST_NOTIFICATIONS
    };

    // Android 11+ (API 30+) Storage permissions
    private static final String[] STORAGE_PERMISSIONS_30 = {
            Manifest.permission.MANAGE_EXTERNAL_STORAGE
    };
    
    // Launcher-specific permissions that may require special handling
    private static final String[] LAUNCHER_SPECIAL_PERMISSIONS = {
            "android.permission.STATUS_BAR",               // Hide status bar (system-level)
            "android.permission.EXPAND_STATUS_BAR",        // Prevent status bar expansion
            "android.permission.DISABLE_KEYGUARD",         // Disable lock screen
            "android.permission.BIND_ACCESSIBILITY_SERVICE",// Accessibility services
            "android.permission.SYSTEM_ALERT_WINDOW"       // System overlay windows
    };
    
    private ProgressBar progressBar;
    private TextView textViewLoading;
    private DevicePolicyManager devicePolicyManager;
    private ComponentName deviceAdminComponentName;
    private List<String> permissionsToRequest = new ArrayList<>();
    
    // Enhanced permission management
    // FIX: Lazy initialization to prevent NPE crashes
    private PermissionManager permissionManager;
    private PermissionManager.PermissionCheckResult permissionCheckResult;
    
    private PermissionManager getPermissionManager() {
        if (permissionManager == null) {
            permissionManager = new PermissionManager(this);
        }
        return permissionManager;
    }
    private int currentPermissionStep = 0;
    
    // Boot initialization
    private BootInitializer bootInitializer;
    private boolean isFromBoot = false;
    
    // Use ActivityResultLauncher instead of deprecated requestPermissions
    private final ActivityResultLauncher<String[]> permissionLauncher = 
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), 
                    this::handlePermissionResult);
                    
    // Register a launcher for device admin activation
    private final ActivityResultLauncher<Intent> deviceAdminLauncher = 
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        if (result.getResultCode() == RESULT_OK) {
                            updateLoadingText(getString(R.string.device_admin_enabled));
                            // ✅ Fix: Continue with permission flow instead of launcher prompt
                            new Handler(Looper.getMainLooper()).postDelayed(this::performComprehensivePermissionCheck, 800);
                        } else {
                            Toast.makeText(this, R.string.device_admin_not_enabled, Toast.LENGTH_LONG).show();
                            // Still proceed with permission flow
                            new Handler(Looper.getMainLooper()).postDelayed(this::performComprehensivePermissionCheck, 1000);
                        }
                    });
                    
    // Register a launcher for default launcher (role) request
    private final ActivityResultLauncher<Intent> homeLauncherLauncher = 
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        if (result.getResultCode() == RESULT_OK) {
                            updateLoadingText(getString(R.string.default_launcher_success));
                        } else {
                            updateLoadingText(getString(R.string.default_launcher_failure));
                        }
                // Proceed to next permission step
                new Handler(Looper.getMainLooper()).postDelayed(this::proceedToNextPermissionStep, 800);
                    });
                    
    // Register a launcher for overlay permission request
    private final ActivityResultLauncher<Intent> overlayPermissionLauncher = 
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            if (Settings.canDrawOverlays(this)) {
                                updateLoadingText("Overlay permission granted ✓");
                                // Start the overlay service
                                OverlayService.startOverlayService(this);
                                Log.d(TAG, "Overlay service started after permission granted");
                            } else {
                                updateLoadingText("Overlay permission denied");
                                Log.w(TAG, "Overlay permission was denied");
                            }
                        }
                        // Proceed to next permission step
                        new Handler(Looper.getMainLooper()).postDelayed(this::proceedToNextPermissionStep, 800);
                    });
                    
    // Register a launcher for all files access permission request
    private final ActivityResultLauncher<Intent> allFilesAccessLauncher = 
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && PermissionUtils.hasAllFilesAccess()) {
                            updateLoadingText("All files access granted ✓");
                            Log.d(TAG, "All files access permission granted");
                        } else {
                            updateLoadingText("All files access denied");
                            Log.w(TAG, "All files access permission was denied");
                        }
                        // Proceed to login regardless of all files access result
                        new Handler(Looper.getMainLooper()).postDelayed(this::checkPermissionsAndProceed, 800);
                    });
    
    // Register a generic launcher for write settings and other special permissions
    private final ActivityResultLauncher<Intent> writeSettingsLauncher = 
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        Log.d(TAG, "Write settings permission request completed");
                        proceedToNextPermissionStep();
                    });

    // BroadcastReceiver to handle requests from NetworkMonitorService
    private final BroadcastReceiver networkActionReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (action == null) return;

            // Check for Wi-Fi disable request (Panel available from API 29)
            if (NetworkMonitorService.ACTION_REQUEST_WIFI_DISABLE.equals(action)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Log.d(TAG, "Received request to show Wi-Fi disable panel.");
                    Intent panelIntent = new Intent(Settings.Panel.ACTION_WIFI);
                    panelIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try {
                        startActivity(panelIntent);
                    } catch (Exception e) {
                        Log.e(TAG, "Error starting Wi-Fi Settings Panel", e);
                        Toast.makeText(context, "Could not open Wi-Fi settings panel", Toast.LENGTH_SHORT).show();
                    }
                } else {
                    Log.w(TAG, "Wi-Fi Settings Panel API not available on this Android version.");
                    Toast.makeText(context, "Please disable Wi-Fi manually", Toast.LENGTH_LONG).show();
                }
            }
            // Check for Bluetooth disable request (Panel available from API 30)
            else if (NetworkMonitorService.ACTION_REQUEST_BLUETOOTH_DISABLE.equals(action)) {
                Log.d(TAG, "Received request to show Bluetooth settings.");
                // Use standard settings intent instead of panel
                Intent bluetoothIntent = new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
                bluetoothIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    startActivity(bluetoothIntent);
                    Toast.makeText(context, "Please disable Bluetooth", Toast.LENGTH_LONG).show();
                } catch (Exception e) {
                    Log.e(TAG, "Error starting Bluetooth Settings", e);
                    Toast.makeText(context, "Could not open Bluetooth settings", Toast.LENGTH_SHORT).show();
                }
            }
        }
    };

    private void setupFullScreenMode() {
        StatusBarController.setupFullScreenMode(this);
    }
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        
        // Check if this activity was started from boot initialization
        Intent intent = getIntent();
        if (intent != null) {
            isFromBoot = intent.getBooleanExtra("from_boot_initialization", false) ||
                        intent.getBooleanExtra("from_boot_fallback", false);
            Log.d(TAG, "MainActivity started from boot: " + isFromBoot);
        }
        
        // Initialize boot initializer
        bootInitializer = new BootInitializer(this);
        
        // If not from boot, perform launch initialization
        if (!isFromBoot) {
            bootInitializer.initializeOnLaunch();
        }
        
        // Initialize Device Policy Manager early
        devicePolicyManager = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
        deviceAdminComponentName = new ComponentName(this, BrahmastraDeviceAdminReceiver.class);
        
        // ✅ Fix: Check and request admin permission immediately on app launch
        if (!isDeviceAdminActive() && !getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getBoolean(SETUP_COMPLETE_KEY, false)) {
            // Request admin permission early in the flow
            Log.d(TAG, "Device admin not active, will request during setup");
        }

        // Check if user is already logged in
        SharedPreferences loginPrefs = getSharedPreferences("BrahmastraPrefs", MODE_PRIVATE);
        if (loginPrefs.getBoolean("isLoggedIn", false)) {
            // User is already logged in, redirect to appropriate screen
            boolean isAdmin = loginPrefs.getBoolean("isAdmin", false);
            Intent redirectIntent;
            if (isAdmin) {
                redirectIntent = new Intent(this, AdminDashboardActivity.class);
            } else {
                redirectIntent = new Intent(this, ModernLauncherActivity.class);
            }
            redirectIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
            redirectIntent.putExtra("from_main_redirect", true);
            startActivity(redirectIntent);
            finish();
            return;
        }

        // Check if setup is already complete
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (prefs.getBoolean(SETUP_COMPLETE_KEY, false)) {
            // Check if permissions are already granted to skip them
            if (areAllPermissionsGranted()) {
                proceedToLogin();
            } else {
                // Still need to check permissions
                checkPermissionsAndProceed();
            }
            return; // Skip the rest of the setup
        }
        
        // Make the splash screen fullscreen and hide status bar for Android 13+
        getWindow().setFlags(
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        );
        
        EdgeToEdge.enable(this);
        
        try {
            setContentView(R.layout.activity_main);
        } catch (Exception e) {
            // Fallback to a simple layout if the main layout has resource issues
            Log.e(TAG, "Error inflating main layout", e);
            
            // Create a simple layout programmatically to avoid crash
            ConstraintLayout rootLayout = new ConstraintLayout(this);
            rootLayout.setBackgroundColor(Color.BLACK);
            
            ProgressBar progressBar = new ProgressBar(this);
            progressBar.setId(View.generateViewId());
            
            TextView textView = new TextView(this);
            textView.setId(View.generateViewId());
            textView.setText("Loading...");
            textView.setTextColor(Color.WHITE);
            
            // Add views to the layout
            ConstraintLayout.LayoutParams progressParams = new ConstraintLayout.LayoutParams(
                    ConstraintLayout.LayoutParams.WRAP_CONTENT,
                    ConstraintLayout.LayoutParams.WRAP_CONTENT);
            rootLayout.addView(progressBar, progressParams);
            
            ConstraintLayout.LayoutParams textParams = new ConstraintLayout.LayoutParams(
                    ConstraintLayout.LayoutParams.WRAP_CONTENT,
                    ConstraintLayout.LayoutParams.WRAP_CONTENT);
            rootLayout.addView(textView, textParams);
            
            // Set constraints
            ConstraintSet constraintSet = new ConstraintSet();
            constraintSet.clone(rootLayout);
            
            // Center the progress bar
            constraintSet.connect(progressBar.getId(), ConstraintSet.TOP, ConstraintSet.PARENT_ID, ConstraintSet.TOP);
            constraintSet.connect(progressBar.getId(), ConstraintSet.BOTTOM, ConstraintSet.PARENT_ID, ConstraintSet.BOTTOM);
            constraintSet.connect(progressBar.getId(), ConstraintSet.LEFT, ConstraintSet.PARENT_ID, ConstraintSet.LEFT);
            constraintSet.connect(progressBar.getId(), ConstraintSet.RIGHT, ConstraintSet.PARENT_ID, ConstraintSet.RIGHT);
            
            // Place the text below the progress bar
            constraintSet.connect(textView.getId(), ConstraintSet.TOP, progressBar.getId(), ConstraintSet.BOTTOM, 50);
            constraintSet.connect(textView.getId(), ConstraintSet.LEFT, ConstraintSet.PARENT_ID, ConstraintSet.LEFT);
            constraintSet.connect(textView.getId(), ConstraintSet.RIGHT, ConstraintSet.PARENT_ID, ConstraintSet.RIGHT);
            
            constraintSet.applyTo(rootLayout);
            
            // Save references to views
            this.progressBar = progressBar;
            this.textViewLoading = textView;
            
            setContentView(rootLayout);
        }
        
        // Device Policy Manager already initialized above
        
        // Initialize comprehensive permission manager
        permissionManager = new PermissionManager(this);
        
        // Setup fullscreen mode and ensure status bar is hidden for Android 13+
        setupFullScreenMode();
        
        // Ensure status bar is hidden for Android 13+ with enhanced approach
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Use the enhanced force hide method for guaranteed Android 13+ status bar hiding
            boolean success = StatusBarController.forceHideStatusBarAndroid13Plus(this);
            Log.d(TAG, "Android 13+ status bar hiding: " + (success ? "SUCCESS" : "FAILED"));
        } else {
            // Use standard approach for older versions
            int statusBarResult = StatusBarController.hideStatusBar(this);
            String resultDescription = StatusBarController.getResultDescription(statusBarResult);
            
            if (statusBarResult > 0) {
                Log.d(TAG, "Status bar hiding successful: " + resultDescription);
            } else {
                Log.w(TAG, "Status bar hiding failed: " + resultDescription);
                
                // Show error message if device owner status is required
                if (statusBarResult == StatusBarController.FAILURE_NOT_DEVICE_OWNER) {
                    Toast.makeText(this, "Device owner status required for full status bar control", Toast.LENGTH_LONG).show();
                }
            }
        }
        

        if (progressBar == null) {
            progressBar = findViewById(R.id.progressBar);
        }

        if (textViewLoading == null) {
            textViewLoading = findViewById(R.id.textViewLoading);
        }

        // Apply window insets - only if main layout is used
        View mainLayout = findViewById(R.id.main);
        if (mainLayout != null) {
            ViewCompat.setOnApplyWindowInsetsListener(mainLayout, (v, insets) -> {
                Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
                return insets;
            });
        }

        // Apply animations only if we have the expected views
        try {
            applyAnimations();
        } catch (Exception e) {
            Log.e(TAG, "Error applying animations", e);
        }

        // Use post to ensure UI is fully created before checking permissions
        new Handler(Looper.getMainLooper()).post(this::performComprehensivePermissionCheck);
    }

    /**
     * Apply animations to UI elements
     */
    private void applyAnimations() {
        Animation fadeIn = AnimationUtils.loadAnimation(this, R.anim.fade_in);
        if (textViewLoading != null) {
            textViewLoading.startAnimation(fadeIn);
        }
    }

    /**
     * Perform comprehensive permission check using the enhanced PermissionManager
     */
    private void performComprehensivePermissionCheck() {
        updateLoadingText("Initializing permission system...");
        
        // ✅ Fix: Skip permission checks if setup is complete
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (prefs.getBoolean(SETUP_COMPLETE_KEY, false)) {
            Log.d(TAG, "Setup already complete, proceeding to login");
            proceedToLogin();
            return;
        }
        
        try {
            // Set up permission callback
            permissionManager.setPermissionCallback(new PermissionManager.PermissionCallback() {
                @Override
                public void onPermissionsGranted(List<String> grantedPermissions) {
                    Log.d(TAG, "Permissions granted: " + grantedPermissions.size());
                    updateLoadingText("Permissions granted: " + grantedPermissions.size());
                }
                
                @Override
                public void onPermissionsDenied(List<String> deniedPermissions) {
                    Log.w(TAG, "Permissions denied: " + deniedPermissions.size());
                    updateLoadingText("Some permissions denied: " + deniedPermissions.size());
                    
                    // Show dialog for critical permissions
                    showPermissionDeniedDialog(deniedPermissions);
                }
                
                @Override
                public void onDeviceAdminEnabled() {
                    Log.d(TAG, "Device admin enabled successfully");
                    updateLoadingText("Device admin enabled ✓");
                    
                    // Continue with launcher setup
                    new Handler(Looper.getMainLooper()).postDelayed(() -> {
                        setupDefaultLauncher();
                    }, 1000);
                }
                
                @Override
                public void onDeviceAdminDisabled() {
                    Log.w(TAG, "Device admin not enabled");
                    updateLoadingText("Device admin not enabled ⚠");
                    
                    // Continue anyway but with limited functionality
                    new Handler(Looper.getMainLooper()).postDelayed(() -> {
                        setupDefaultLauncher();
                    }, 1000);
                }
                
                @Override
                public void onSpecialPermissionGranted(String permission) {
                    Log.d(TAG, "Special permission granted: " + permission);
                    updateLoadingText("Special permission granted: " + getPermissionDisplayName(permission));
                }
                
                @Override
                public void onSpecialPermissionDenied(String permission) {
                    Log.w(TAG, "Special permission denied: " + permission);
                    updateLoadingText("Special permission denied: " + getPermissionDisplayName(permission));
                }
            });
            
            // Perform comprehensive permission check
            updateLoadingText("Checking all required permissions...");
            permissionCheckResult = permissionManager.checkAllPermissions();
            
            // Log the results
            Log.d(TAG, "Permission check complete: " + permissionCheckResult.toString());
            
            if (permissionCheckResult.hasAllPermissions()) {
                updateLoadingText("All permissions granted ✓");
                
                // All permissions are granted, proceed directly
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    markSetupComplete();
                    proceedToLogin();
                }, 1500);
            } else {
                // Start requesting missing permissions in a structured flow
                updateLoadingText("Setting up permissions...");
                currentPermissionStep = 0;
                new Handler(Looper.getMainLooper()).postDelayed(this::requestNextPermissionBatch, 500);
            }
            
        } catch (Exception e) {
            Log.e(TAG, "Error during comprehensive permission check", e);
            updateLoadingText("Permission check failed - proceeding anyway");
            
            // Fallback to basic permission check
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                checkPermissionsAndProceed();
            }, 2000);
        }
    }
    
    /**
     * Request missing permissions using the enhanced PermissionManager
     */
    private void requestMissingPermissions() {
        if (permissionCheckResult == null) {
            Log.e(TAG, "Permission check result is null");
            return;
        }
        
        // Start with runtime permissions
        String[] missingRuntimePermissions = permissionManager.getAllMissingRuntimePermissions(permissionCheckResult);
        if (missingRuntimePermissions.length > 0) {
            Log.d(TAG, "Requesting " + missingRuntimePermissions.length + " runtime permissions");
            
            // Use the enhanced PermissionManager to request permissions
            permissionManager.requestRuntimePermissions(this);
        } else {
            // No runtime permissions missing, proceed to special permissions
            requestSpecialPermissions();
        }
    }
    
    /**
     * Request special permissions using the PermissionManager
     */
    private void requestSpecialPermissions() {
        if (permissionManager != null) {
            permissionManager.requestSpecialPermissions(this);
        }
    }
    
    /**
     * Setup default launcher
     */
    private void setupDefaultLauncher() {
        if (permissionCheckResult != null && !permissionCheckResult.isDefaultLauncher) {
            updateLoadingText("Setting up default launcher...");
            
            // Show dialog asking user to set as default launcher
            new AlertDialog.Builder(this)
                .setTitle("Set as Default Launcher")
                .setMessage("To provide the best experience, please set Brahmastra as your default launcher.")
                .setPositiveButton("Set Default", (dialog, which) -> {
                    if (permissionManager != null) {
                        permissionManager.requestDefaultLauncher(homeLauncherLauncher);
                    }
                })
                .setNegativeButton("Skip", (dialog, which) -> {
                    updateLoadingText("Default launcher skipped");
                    proceedToNextStep();
                })
                .setCancelable(false)
                .show();
        } else {
            // Already default launcher or permission check failed
            proceedToNextStep();
        }
    }
    
    /**
     * Proceed to next step in setup process
     */
    private void proceedToNextStep() {
        markSetupComplete();
        proceedToLogin();
    }
    
    /**
     * Mark setup as complete
     */
    private void markSetupComplete() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        editor.putBoolean(SETUP_COMPLETE_KEY, true);
        editor.apply();
        
        Log.d(TAG, "Setup marked as complete");
    }
    
    /**
     * Show dialog for denied permissions
     */
    private void showPermissionDeniedDialog(List<String> deniedPermissions) {
        if (deniedPermissions.isEmpty()) return;
        
        StringBuilder message = new StringBuilder("The following permissions were denied:\n\n");
        for (String permission : deniedPermissions) {
            message.append("• ").append(getPermissionDisplayName(permission)).append("\n");
        }
        message.append("\nSome features may not work properly without these permissions.");
        
        new AlertDialog.Builder(this)
            .setTitle("Permissions Denied")
            .setMessage(message.toString())
            .setPositiveButton("Continue", (dialog, which) -> {
                // Continue with setup despite denied permissions
                setupDefaultLauncher();
            })
            .setNegativeButton("Retry", (dialog, which) -> {
                // Retry permission request
                requestMissingPermissions();
            })
            .setCancelable(false)
            .show();
    }
    
    /**
     * Get user-friendly display name for permission
     */
    private String getPermissionDisplayName(String permission) {
        switch (permission) {
            case "SYSTEM_ALERT_WINDOW":
                return "Display over other apps";
            case "WRITE_SETTINGS":
                return "Modify system settings";
            case "MANAGE_EXTERNAL_STORAGE":
                return "All files access";
            case "REQUEST_INSTALL_PACKAGES":
                return "Install unknown apps";
            case Manifest.permission.POST_NOTIFICATIONS:
                return "Notifications";
            case Manifest.permission.ACCESS_NETWORK_STATE:
                return "Network access";
            case Manifest.permission.CAMERA:
                return "Camera";
            case Manifest.permission.RECORD_AUDIO:
                return "Microphone";
            case Manifest.permission.READ_EXTERNAL_STORAGE:
                return "Storage access";
            default:
                // Clean up permission name for display
                String displayName = permission.replace("android.permission.", "")
                                              .replace("_", " ")
                                              .toLowerCase();
                return displayName.substring(0, 1).toUpperCase() + displayName.substring(1);
        }
    }
    
    @Override
    protected void onResume() {
        super.onResume();
        
        // Register network action receiver
        IntentFilter filter = new IntentFilter();
        filter.addAction(NetworkMonitorService.ACTION_REQUEST_WIFI_DISABLE);
        filter.addAction(NetworkMonitorService.ACTION_REQUEST_BLUETOOTH_DISABLE);
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(networkActionReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(networkActionReceiver, filter);
        }
        
        // Check if we're returning from permission settings
        if (permissionManager != null && permissionCheckResult != null) {
            // Re-check special permissions that might have been granted
            boolean overlayGranted = permissionManager.canDrawOverlays();
            boolean writeSettingsGranted = permissionManager.canWriteSettings();
            boolean storageGranted = permissionManager.areStoragePermissionsGranted();
            
            if (overlayGranted && !permissionCheckResult.hasOverlayPermission) {
                Log.d(TAG, "Overlay permission was granted in settings");
                updateLoadingText("Overlay permission granted ✓");
            }
            
            if (writeSettingsGranted && !permissionCheckResult.hasWriteSettingsPermission) {
                Log.d(TAG, "Write settings permission was granted in settings");
                updateLoadingText("Write settings permission granted ✓");
            }
            
            if (storageGranted && !permissionCheckResult.hasAllFilesAccess) {
                Log.d(TAG, "Storage permission was granted in settings");
                updateLoadingText("Storage permission granted ✓");
            }
        }
    }
    
    @Override
    protected void onPause() {
        super.onPause();
        
        // Unregister network action receiver safely
        try {
            unregisterReceiver(networkActionReceiver);
        } catch (Exception e) {
            Log.w(TAG, "Error unregistering network action receiver", e);
        }
        
        // Don't start permission requests in onPause - this should happen in onResume or when needed
        // The permission check should only happen when explicitly requested, not automatically
    }
    
    /**
     * Request permissions in a logical order
     */
    private void requestNextPermissionBatch() {
        switch (currentPermissionStep) {
            case 0:
                requestRuntimePermissions();
                break;
            case 1:
                requestDeviceAdminPermission();
                break;
            case 2:
                requestDefaultLauncherPermission();
                break;
            case 3:
                requestOverlayPermission();
                break;
            case 4:
                requestWriteSettingsPermission();
                break;
            case 5:
                requestAllFilesAccessPermission();
                break;
            default:
                // All permissions processed, proceed to login
                completePermissionSetup();
                break;
        }
    }
    
    /**
     * Request runtime permissions
     */
    private void requestRuntimePermissions() {
        String[] missingPermissions = permissionManager.getAllMissingRuntimePermissions(permissionCheckResult);
        
        if (missingPermissions.length > 0) {
            updateLoadingText("Requesting runtime permissions... (" + missingPermissions.length + " permissions)");
            
            // Show explanation if many permissions are missing
            if (missingPermissions.length > 5) {
                showPermissionBatchDialog(
                    "Runtime Permissions Required",
                    "Brahmastra Launcher needs several permissions to function properly:\n\n" +
                    "• Network access for updates\n" +
                    "• Storage access for files\n" +
                    "• Camera and microphone for security\n" +
                    "• System access for launcher functionality\n\n" +
                    "Please grant all permissions for the best experience.",
                    () -> {
                        // Safety check before launching
                        if (!isFinishing() && !isDestroyed()) {
                            try {
                                permissionLauncher.launch(missingPermissions);
                            } catch (IllegalStateException e) {
                                Log.e(TAG, "Failed to launch permission request - launcher not registered", e);
                                Toast.makeText(this, "Permission request failed. Restarting setup...", Toast.LENGTH_LONG).show();
                                // Retry after a delay
                                new Handler(Looper.getMainLooper()).postDelayed(this::performComprehensivePermissionCheck, 1000);
                            }
                        }
                    }
                );
            } else {
                try {
                    permissionLauncher.launch(missingPermissions);
                } catch (IllegalStateException e) {
                    Log.e(TAG, "Failed to launch permission request - launcher not registered", e);
                    Toast.makeText(this, "Permission request failed. Please try again.", Toast.LENGTH_LONG).show();
                    proceedToNextPermissionStep();
                }
            }
        } else {
            updateLoadingText("Runtime permissions granted ✓");
            proceedToNextPermissionStep();
        }
    }
    
    /**
     * Request device admin permission
     */
    private void requestDeviceAdminPermission() {
        if (!permissionCheckResult.isDeviceAdminActive) {
            updateLoadingText("Setting up device administration...");
            
            showPermissionBatchDialog(
                "🔒 Device Administrator Access",
                "Grant administrator privileges to enable:\n\n" +
                "• Secure device locking\n" +
                "• Kiosk mode functionality\n" +
                "• Enhanced security features\n" +
                "• Prevent unauthorized changes\n\n" +
                "This is essential for secure launcher operation.",
                () -> permissionManager.requestDeviceAdmin(deviceAdminLauncher)
            );
        } else {
            updateLoadingText("Device admin active ✓");
            proceedToNextPermissionStep();
        }
    }
    
    /**
     * Request default launcher permission
     */
    private void requestDefaultLauncherPermission() {
        if (!permissionCheckResult.isDefaultLauncher) {
            updateLoadingText("Setting up default launcher...");
            
            showPermissionBatchDialog(
                "🏠 Set as Default Launcher",
                "Set Brahmastra as your default launcher to:\n\n" +
                "• Access launcher from home button\n" +
                "• Enable seamless app switching\n" +
                "• Provide consistent user experience\n" +
                "• Enable advanced launcher features\n\n" +
                "This ensures the launcher works as intended.",
                () -> permissionManager.requestDefaultLauncher(homeLauncherLauncher)
            );
        } else {
            updateLoadingText("Default launcher set ✓");
            proceedToNextPermissionStep();
        }
    }
    
    /**
     * Request overlay permission
     */
    private void requestOverlayPermission() {
        if (!permissionCheckResult.hasOverlayPermission) {
            updateLoadingText("Setting up overlay access...");
            
            showPermissionBatchDialog(
                "🎭 Display Over Other Apps",
                "Grant overlay permission to enable:\n\n" +
                "• Kiosk mode functionality\n" +
                "• Status bar hiding\n" +
                "• Prevent unauthorized access\n" +
                "• Enhanced security features\n\n" +
                "This creates a secure, controlled environment.",
                () -> permissionManager.requestOverlayPermission(overlayPermissionLauncher)
            );
        } else {
            updateLoadingText("Overlay permission granted ✓");
            proceedToNextPermissionStep();
        }
    }
    
    /**
     * Request write settings permission
     */
    private void requestWriteSettingsPermission() {
        if (!permissionCheckResult.hasWriteSettingsPermission) {
            updateLoadingText("Setting up system access...");
            
            showPermissionBatchDialog(
                "⚙️ System Settings Access",
                "Grant system settings permission to:\n\n" +
                "• Manage wallpapers and themes\n" +
                "• Configure system preferences\n" +
                "• Enable launcher customization\n" +
                "• Optimize device settings\n\n" +
                "This enhances launcher functionality.",
                () -> permissionManager.requestWriteSettingsPermission(writeSettingsLauncher)
            );
        } else {
            updateLoadingText("System settings access granted ✓");
            proceedToNextPermissionStep();
        }
    }
    
    /**
     * Request all files access permission
     */
    private void requestAllFilesAccessPermission() {
        if (!permissionCheckResult.hasAllFilesAccess) {
            updateLoadingText("Setting up file access...");
            
            showPermissionBatchDialog(
                "📁 All Files Access",
                "Grant all files access permission to:\n\n" +
                "• Access app data and configurations\n" +
                "• Import/export settings\n" +
                "• Manage launcher resources\n" +
                "• Enable backup and restore\n\n" +
                "This allows full launcher functionality.",
                () -> permissionManager.requestAllFilesAccess(allFilesAccessLauncher)
            );
        } else {
            updateLoadingText("File access granted ✓");
            proceedToNextPermissionStep();
        }
    }
    
    /**
     * Show permission batch dialog
     */
    private void showPermissionBatchDialog(String title, String message, Runnable onGrant) {
        // Safety check: ensure activity is not finishing or destroyed
        if (isFinishing() || isDestroyed()) {
            Log.w(TAG, "Cannot show dialog - activity is finishing or destroyed");
            proceedToNextPermissionStep();
            return;
        }
        
        new AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Grant Permission", (dialog, which) -> {
                // Safety check before running the grant action
                if (isFinishing() || isDestroyed()) {
                    Log.w(TAG, "Cannot grant permission - activity is finishing or destroyed");
                    proceedToNextPermissionStep();
                    return;
                }
                if (onGrant != null) {
                    try {
                        onGrant.run();
                    } catch (IllegalStateException e) {
                        Log.e(TAG, "Error launching permission request - launcher may be unregistered", e);
                        Toast.makeText(this, "Permission request failed. Please try again.", Toast.LENGTH_LONG).show();
                        proceedToNextPermissionStep();
                    }
                }
            })
            .setNegativeButton("Skip for Now", (dialog, which) -> {
                Log.w(TAG, "User skipped permission: " + title);
                Toast.makeText(this, "Some features may be limited without this permission", Toast.LENGTH_LONG).show();
                proceedToNextPermissionStep();
            })
            .setCancelable(false)
            .show();
    }
    
    /**
     * Proceed to next permission step
     */
    private void proceedToNextPermissionStep() {
        currentPermissionStep++;
        // Add a small delay for better UX
        new Handler(Looper.getMainLooper()).postDelayed(this::requestNextPermissionBatch, 500);
    }
    
    /**
     * Complete permission setup
     */
    private void completePermissionSetup() {
        // Re-check all permissions to get final status
        permissionCheckResult = permissionManager.checkAllPermissions();
        
        // Log final status
        int totalMissing = permissionCheckResult.getTotalMissingPermissions();
        Log.i(TAG, "Permission setup complete. Missing permissions: " + totalMissing);
        
        if (totalMissing == 0) {
            updateLoadingText("All permissions granted! ✓");
        } else {
            updateLoadingText("Setup complete (" + totalMissing + " permissions skipped)");
        }
        
        // Proceed to login after a brief display of status
        new Handler(Looper.getMainLooper()).postDelayed(this::proceedToLogin, 1500);
    }
    
    
    /**
     * Legacy method - kept for backward compatibility
     */
    private void checkAndRequestPermissions() {
        // Redirect to new comprehensive method
        performComprehensivePermissionCheck();
    }
    
    private boolean shouldShowPermissionRationale(List<String> permissions) {
        for (String permission : permissions) {
            if (ActivityCompat.shouldShowRequestPermissionRationale(this, permission)) {
                return true;
            }
        }
        return false;
    }
    
    private void updateLoadingText(String text) {
        if (textViewLoading != null) {
            textViewLoading.setText(text);
        }
    }
    
    private void handlePermissionResult(Map<String, Boolean> results) {
        // Guard against null results
        if (results == null) {
            Log.e(TAG, "Permission results are null");
            // Proceed anyway
            new Handler(Looper.getMainLooper()).postDelayed(this::promptDeviceAdminSetup, 800);
            return;
        }
        
        boolean allGranted = true;
        
        for (Map.Entry<String, Boolean> entry : results.entrySet()) {
            if (!entry.getValue()) {
                allGranted = false;
                break;
            }
        }
        
        if (allGranted) {
            // All permissions granted
            if (textViewLoading != null) {
                updateLoadingText(getString(R.string.loading_permissions) + " ✓");
            } else {
                Log.w(TAG, "textViewLoading is null when updating loading text");
            }
        } else {
            // Some permissions denied, log it but proceed anyway
            Log.w(TAG, "Some permissions were denied, but proceeding anyway");
        }
        
        // Proceed to next permission step
        proceedToNextPermissionStep();
    }
    
    private boolean isDeviceAdminActive() {
        return devicePolicyManager != null && 
               devicePolicyManager.isAdminActive(deviceAdminComponentName);
    }
    
    private void promptDeviceAdminSetup() {
        // Check if device admin is already active
        if (isDeviceAdminActive()) {
            updateLoadingText(getString(R.string.device_admin_enabled));
            new Handler(Looper.getMainLooper()).postDelayed(this::promptDefaultLauncher, 800);
            return;
        }
        
        // Show prompt to enable device admin
        updateLoadingText(getString(R.string.setting_up_device_admin));
        
        new AlertDialog.Builder(this)
            .setTitle(R.string.device_admin_prompt_title)
            .setMessage(R.string.device_admin_prompt_message)
            .setPositiveButton(R.string.device_admin_enable, (dialog, which) -> {
                // Safety check before launching
                if (!isFinishing() && !isDestroyed()) {
                    try {
                        // ✅ Fix #5: Check if already device owner
                        if (devicePolicyManager.isDeviceOwnerApp(getPackageName())) {
                            Log.i(TAG, "Already device-owner – skipping admin dialog");
                            promptDefaultLauncher();
                            return;
                        }
                        
                        // ✅ Fix #4: Stop overlays before admin request
                        OverlayService.stopOverlayService(this);
                        
                        Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
                        intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, deviceAdminComponentName);
                        // ✅ Fix #3: Use DevicePolicyManager.EXTRA_ADD_EXPLANATION instead
                        intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, 
                                getString(R.string.device_admin_description));
                        deviceAdminLauncher.launch(intent);
                    } catch (Exception e) {
                        Log.e(TAG, "Error launching device admin setup", e);
                        promptDefaultLauncher();
                    }
                } else {
                    promptDefaultLauncher();
                }
            })
            .setNegativeButton(R.string.continue_anyway, (dialog, which) -> {
                Toast.makeText(this, R.string.device_admin_not_enabled, Toast.LENGTH_LONG).show();
                new Handler(Looper.getMainLooper()).postDelayed(this::promptDefaultLauncher, 1000);
            })
            .setCancelable(false)
            .show();
    }
    
    private boolean isDefaultLauncher() {
        try {
            final Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_HOME);
            
            final ResolveInfo resolveInfo = getPackageManager()
                    .resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
            
            if (resolveInfo != null) {
                final String currentHomePackage = resolveInfo.activityInfo.packageName;
                return getPackageName().equals(currentHomePackage);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking default launcher status", e);
        }
        return false;
    }
    
    private void promptDefaultLauncher() {
        // Check if already default launcher
        if (isDefaultLauncher()) {
            updateLoadingText(getString(R.string.default_launcher_success));
            new Handler(Looper.getMainLooper()).postDelayed(this::promptOverlayPermission, 800);
            return;
        }
        
        // Show prompt to set as default launcher
        updateLoadingText(getString(R.string.set_default_launcher));
        
        new AlertDialog.Builder(this)
            .setTitle(R.string.default_launcher_title)
            .setMessage(R.string.default_launcher_message)
            .setPositiveButton(R.string.set_default, (dialog, which) -> {
                // Safety check before launching
                if (!isFinishing() && !isDestroyed()) {
                    try {
                        setAsDefaultLauncher();
                    } catch (Exception e) {
                        Log.e(TAG, "Error setting as default launcher", e);
                        fallbackToDefaultLauncherSettings();
                    }
                } else {
                    promptOverlayPermission();
                }
            })
            .setNegativeButton(R.string.continue_anyway, (dialog, which) -> {
                Toast.makeText(this, R.string.default_launcher_recommendation, Toast.LENGTH_LONG).show();
                new Handler(Looper.getMainLooper()).postDelayed(this::promptOverlayPermission, 1000);
            })
            .setCancelable(false)
            .show();
    }
    
    private void setAsDefaultLauncher() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // For Android 10 and above, use the Role system
                RoleManager roleManager = (RoleManager) getSystemService(ROLE_SERVICE);
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    Intent roleRequestIntent = roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME);
                    // ✅ Fix #6: Post RoleManager intent to next frame with safety check
                    new Handler(Looper.getMainLooper()).post(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            try {
                                homeLauncherLauncher.launch(roleRequestIntent);
                            } catch (IllegalStateException e) {
                                Log.e(TAG, "Failed to launch role request", e);
                                fallbackToDefaultLauncherSettings();
                            }
                        } else {
                            fallbackToDefaultLauncherSettings();
                        }
                    });
                } else {
                    fallbackToDefaultLauncherSettings();
                }
            } else {
                fallbackToDefaultLauncherSettings();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error setting default launcher", e);
            fallbackToDefaultLauncherSettings();
        }
    }
    
    private void fallbackToDefaultLauncherSettings() {
        try {
            // For older Android versions, open home app settings
            Intent intent = new Intent(Settings.ACTION_HOME_SETTINGS);
            if (intent.resolveActivity(getPackageManager()) != null) { 
                startActivity(intent);
                Toast.makeText(this, R.string.default_launcher_select, Toast.LENGTH_LONG).show();
                // Proceed to login after delay
                new Handler(Looper.getMainLooper()).postDelayed(this::proceedToLogin, 5000);
            } else {
                // If direct settings are not available, try with chooser
                Intent chooserIntent = Intent.createChooser(new Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_HOME), getString(R.string.default_launcher_chooser));
                startActivity(chooserIntent);
                // Proceed to login after delay
                new Handler(Looper.getMainLooper()).postDelayed(this::proceedToLogin, 5000);
            }
        } catch (Exception e) {
            Log.e(TAG, "No activity found to handle default launcher setting", e);
            Toast.makeText(this, R.string.unable_to_open_settings, Toast.LENGTH_LONG).show();
            // Proceed directly to login
            proceedToLogin();
        }
    }
    
    /**
     * Prompts for overlay permission to enable kiosk mode
     */
    private void promptOverlayPermission() {
        // Check if overlay permission is already granted
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (Settings.canDrawOverlays(this)) {
                updateLoadingText("Overlay permission granted ✓");
                // Start the overlay service
                OverlayService.startOverlayService(this);
                Log.d(TAG, "Overlay service started - permission already granted");
                // Proceed to next permission step
                new Handler(Looper.getMainLooper()).postDelayed(this::proceedToNextPermissionStep, 800);
                return;
            }
        } else {
            // For older Android versions, overlay permission is not required
            Log.d(TAG, "Overlay permission not required for this Android version");
            new Handler(Looper.getMainLooper()).postDelayed(this::proceedToNextPermissionStep, 100);
            return;
        }
        
        // Show prompt to grant overlay permission
        updateLoadingText("Setting up kiosk mode");
        
        new AlertDialog.Builder(this)
            .setTitle("Kiosk Mode Setup")
            .setMessage("To enable secure kiosk mode, please grant the 'Display over other apps' permission. This will prevent users from accessing the status bar and notifications.")
            .setPositiveButton("Grant Permission", (dialog, which) -> {
                // Safety check before launching
                if (!isFinishing() && !isDestroyed()) {
                    try {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName()));
                        overlayPermissionLauncher.launch(intent);
                    } catch (Exception e) {
                        Log.e(TAG, "Error launching overlay permission setup", e);
                        proceedToNextPermissionStep();
                    }
                } else {
                    proceedToNextPermissionStep();
                }
            })
            .setNegativeButton("Skip", (dialog, which) -> {
                updateLoadingText("Kiosk mode disabled");
                Toast.makeText(this, "Kiosk mode will be limited without overlay permission", Toast.LENGTH_LONG).show();
                new Handler(Looper.getMainLooper()).postDelayed(this::proceedToNextPermissionStep, 1000);
            })
            .setCancelable(false)
            .show();
    }
    
    /**
     * Prompts for all files access permission for Android 11+
     */
    private void promptAllFilesAccess() {
        // Check if all files access permission is already granted
        if (PermissionUtils.hasAllFilesAccess()) {
            updateLoadingText("All files access granted ✓");
            Log.d(TAG, "All files access - permission already granted");
            new Handler(Looper.getMainLooper()).postDelayed(this::checkPermissionsAndProceed, 800);
            return;
        }
        
        // For Android 10 and below, all files access is not required
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Log.d(TAG, "All files access not required for this Android version");
            new Handler(Looper.getMainLooper()).postDelayed(this::checkPermissionsAndProceed, 100);
            return;
        }
        
        // Show prompt to grant all files access permission
        updateLoadingText("Setting up file access");
        
        new AlertDialog.Builder(this)
            .setTitle("File Access Permission")
            .setMessage("To allow database import and file management, please grant the 'All files access' permission.")
            .setPositiveButton("Grant Permission", (dialog, which) -> {
                // Safety check before launching
                if (!isFinishing() && !isDestroyed()) {
                    try {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                        intent.setData(Uri.parse("package:" + getPackageName()));
                        allFilesAccessLauncher.launch(intent);
                    } catch (Exception e) {
                        Log.e(TAG, "Error launching all files access permission setup", e);
                        // Try fallback
                        try {
                            Intent intent = new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
                            allFilesAccessLauncher.launch(intent);
                        } catch (Exception ex) {
                            Log.e(TAG, "Error launching fallback all files access setup", ex);
                            checkPermissionsAndProceed();
                        }
                    }
                } else {
                    checkPermissionsAndProceed();
                }
            })
            .setNegativeButton("Skip", (dialog, which) -> {
                updateLoadingText("File access limited");
                Toast.makeText(this, "File access will be limited without this permission", Toast.LENGTH_LONG).show();
                new Handler(Looper.getMainLooper()).postDelayed(this::checkPermissionsAndProceed, 1000);
            })
            .setCancelable(false)
            .show();
    }
    
    /**
     * Check permissions before proceeding to login
     */
    private void checkPermissionsAndProceed() {
        // Check if we still need to handle additional permissions
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !PermissionUtils.hasAllFilesAccess()) {
            promptAllFilesAccess();
            return;
        }
        
        // All permissions handled, proceed to login
        proceedToLogin();
    }
    
    private void proceedToLogin() {
        // Mark setup as complete
        SharedPreferences.Editor editor = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit();
        editor.putBoolean(SETUP_COMPLETE_KEY, true);
        editor.apply();
        try {
            updateLoadingText(getString(R.string.launching_app));
            
            // Check if user is already logged in
            SharedPreferences prefs = getSharedPreferences("BrahmastraPrefs", Context.MODE_PRIVATE);
            boolean isLoggedIn = prefs.getBoolean("isLoggedIn", false);
            boolean isAdmin = prefs.getBoolean("isAdmin", false);
            
            Log.d(TAG, "Checking login state: isLoggedIn=" + isLoggedIn + ", isAdmin=" + isAdmin);
            
            // Start network monitoring service
            startNetworkMonitorService();
            
            // Apply fade out animation if available
            if (textViewLoading != null && progressBar != null) {
                Animation fadeOut = AnimationUtils.loadAnimation(this, android.R.anim.fade_out);
                fadeOut.setDuration(500);
                textViewLoading.startAnimation(fadeOut);
                progressBar.startAnimation(fadeOut);
            }
            
            // If already logged in, go directly to the appropriate screen
            if (isLoggedIn) {
                Log.d(TAG, "User already logged in, skipping login screen");
                
                // Determine which screen to show based on admin status
                if (isAdmin) {
                    Log.d(TAG, "Admin user, navigating to admin dashboard");
                    Intent intent = new Intent(MainActivity.this, AdminDashboardActivity.class);
                    startActivity(intent);
                } else {
                    Log.d(TAG, "Regular user, navigating to app drawer");
                    Intent intent = new Intent(MainActivity.this, AppDrawerActivity.class);
                    startActivity(intent);
                }
            } else {
                // Not logged in, proceed to login screen
                Log.d(TAG, "User not logged in, proceeding to login screen");
                Intent intent = new Intent(MainActivity.this, LoginActivity.class);
                startActivity(intent);
            }
            
            // Finish the splash activity
            finish();
        } catch (Exception e) {
            Log.e(TAG, "Error proceeding to login", e);
            
            // Fallback to LoginActivity if anything goes wrong
            try {
                startActivity(new Intent(MainActivity.this, LoginActivity.class));
                finish();
            } catch (Exception ex) {
                Log.e(TAG, "Fatal error launching app", ex);
                Toast.makeText(this, "Error launching app", Toast.LENGTH_LONG).show();
            }
        }
    }
    
    /**
     * Start the NetworkMonitorService as a foreground service
     */
    private void startNetworkMonitorService() {
        try {
            // Import package
            Intent serviceIntent = new Intent(this, com.example.brahmastra.services.NetworkMonitorService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Log.d(TAG, "Starting NetworkMonitorService as foreground service");
                startForegroundService(serviceIntent);
            } else {
                Log.d(TAG, "Starting NetworkMonitorService");
                startService(serviceIntent);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error starting NetworkMonitorService", e);
        }
    }
    
    
    /**
     * Quick permission recheck on app resume
     */
    private void quickPermissionRecheck() {
        try {
            PermissionManager.PermissionCheckResult currentStatus = permissionManager.checkAllPermissions();
            int missingCount = currentStatus.getTotalMissingPermissions();
            
            if (missingCount > 0) {
                Log.w(TAG, "Detected " + missingCount + " missing permissions on resume");
                
                // Show notification to user
                Toast.makeText(this, 
                    "Some permissions have been revoked. Please re-grant them for full functionality.", 
                    Toast.LENGTH_LONG).show();
                
                // Update the cached result
                permissionCheckResult = currentStatus;
                
                // Optionally restart permission setup
                showPermissionRevokedDialog(missingCount);
            } else {
                Log.d(TAG, "All permissions still active on resume");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error during permission recheck", e);
        }
    }
    
    /**
     * Show dialog when permissions have been revoked
     */
    private void showPermissionRevokedDialog(int missingCount) {
        new AlertDialog.Builder(this)
            .setTitle("⚠️ Permissions Revoked")
            .setMessage("Some permissions have been revoked (" + missingCount + " missing).\n\n" +
                       "Would you like to re-grant them now for full launcher functionality?")
            .setPositiveButton("Re-grant Permissions", (dialog, which) -> {
                // Restart permission setup from current missing permissions
                currentPermissionStep = 0;
                requestNextPermissionBatch();
            })
            .setNegativeButton("Continue Anyway", (dialog, which) -> {
                Toast.makeText(this, "Some features may be limited", Toast.LENGTH_SHORT).show();
            })
            .setCancelable(true)
            .show();
    }


    /**
     * Checks if all required permissions (including platform-specific ones) are granted
     * @return true if all permissions are granted, false otherwise
     */
    private boolean areAllPermissionsGranted() {
        // Check basic permissions
        for (String permission : REQUIRED_PERMISSIONS) {
            if (ContextCompat.checkSelfPermission(this, permission) != 
                    PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        
        // Check Android 12+ Bluetooth permissions
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            for (String permission : BLUETOOTH_PERMISSIONS_31) {
                if (ContextCompat.checkSelfPermission(this, permission) != 
                        PackageManager.PERMISSION_GRANTED) {
                    return false;
                }
            }
        }
        
        // Check Android 11+ Storage permissions
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            for (String permission : STORAGE_PERMISSIONS_30) {
                if (ContextCompat.checkSelfPermission(this, permission) != 
                        PackageManager.PERMISSION_GRANTED) {
                    return false;
                }
            }
        }
        
        // Check Android 13+ Notification permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            for (String permission : NOTIFICATION_PERMISSIONS_33) {
                if (ContextCompat.checkSelfPermission(this, permission) != 
                        PackageManager.PERMISSION_GRANTED) {
                    return false;
                }
            }
        }
        
        return true;
    }
    
    /**
     * Check if a permission can be requested by the app
     */
    private boolean canRequestPermission(String permission) {
        try {
            PackageManager pm = getPackageManager();
            return pm.getPermissionInfo(permission, 0) != null;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }
    
    /**
     * Request additional launcher-specific permissions
     */
    private void requestLauncherSpecificPermissions() {
        Log.d(TAG, "Checking launcher-specific permissions...");
        
        // Check QUERY_ALL_PACKAGES permission first (most critical for launcher)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!hasQueryAllPackagesPermission()) {
                promptQueryAllPackagesPermission();
                return;
            }
        }
        
        // Check WRITE_SETTINGS permission
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!Settings.System.canWrite(this)) {
                promptWriteSettingsPermission();
                return;
            }
        }
        
        // Check if device admin is enabled
        if (!isDeviceAdminActive()) {
            promptEnhancedDeviceAdminSetup(); // Use enhanced version
            return;
        }
        
        // All launcher-specific permissions handled, proceed to default launcher setup
        promptDefaultLauncher();
    }
    
    /**
     * Check if QUERY_ALL_PACKAGES permission is granted
     */
    private boolean hasQueryAllPackagesPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return true; // Not needed on older versions
        }
        
        return ContextCompat.checkSelfPermission(this, Manifest.permission.QUERY_ALL_PACKAGES) 
                == PackageManager.PERMISSION_GRANTED;
    }
    
    /**
     * Prompt for QUERY_ALL_PACKAGES permission with detailed explanation
     */
    private void promptQueryAllPackagesPermission() {
        updateLoadingText("Setting up app discovery...");
        
        new AlertDialog.Builder(this)
            .setTitle("App Discovery Permission")
            .setMessage("Brahmastra Launcher needs permission to see all installed apps to function as your launcher.\n\n" +
                       "This permission allows the launcher to:\n" +
                       "• Display all your installed apps\n" +
                       "• Organize apps into categories\n" +
                       "• Provide search functionality\n" +
                       "• Show app usage statistics\n\n" +
                       "Without this permission, the launcher cannot display your apps properly.")
            .setPositiveButton("Grant Permission", (dialog, which) -> {
                try {
                    // Note: QUERY_ALL_PACKAGES cannot be requested at runtime
                    // It must be declared in manifest and approved by Play Store
                    Toast.makeText(this, "Please enable 'Query All Packages' in app permissions settings", 
                                 Toast.LENGTH_LONG).show();
                    
                    // Open app settings
                    Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                    
                    // Continue with setup after a delay
                    new Handler(Looper.getMainLooper()).postDelayed(() -> {
                        if (hasQueryAllPackagesPermission()) {
                            updateLoadingText("App discovery enabled ✓");
                        } else {
                            updateLoadingText("App discovery limited");
                        }
                        requestLauncherSpecificPermissions();
                    }, 3000);
                } catch (Exception e) {
                    Log.e(TAG, "Error opening app settings", e);
                    continueWithoutQueryAllPackages();
                }
            })
            .setNegativeButton("Continue Anyway", (dialog, which) -> {
                continueWithoutQueryAllPackages();
            })
            .setCancelable(false)
            .show();
    }
    
    /**
     * Continue setup without QUERY_ALL_PACKAGES permission
     */
    private void continueWithoutQueryAllPackages() {
        Toast.makeText(this, "Launcher will have limited app visibility", Toast.LENGTH_LONG).show();
        updateLoadingText("Proceeding with limited app discovery...");
        
        // Continue with the rest of the permission setup
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            requestLauncherSpecificPermissions();
        }, 1000);
    }
    
    /**
     * Prompt for WRITE_SETTINGS permission
     */
    private void promptWriteSettingsPermission() {
        updateLoadingText("Setting up system access...");
        
        new AlertDialog.Builder(this)
            .setTitle("System Settings Access")
            .setMessage("Brahmastra Launcher needs permission to modify system settings for:\n\n" +
                       "• Setting wallpapers\n" +
                       "• Adjusting system preferences\n" +
                       "• Configuring launcher behavior\n" +
                       "• Managing device settings\n\n" +
                       "This enhances the launcher's functionality.")
            .setPositiveButton("Grant Permission", (dialog, which) -> {
                try {
                    Intent intent = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                    
                    // Continue after delay
                    new Handler(Looper.getMainLooper()).postDelayed(() -> {
                        if (Settings.System.canWrite(this)) {
                            updateLoadingText("System access granted ✓");
                        } else {
                            updateLoadingText("System access limited");
                        }
                        requestLauncherSpecificPermissions();
                    }, 3000);
                } catch (Exception e) {
                    Log.e(TAG, "Error opening write settings", e);
                    continueWithoutWriteSettings();
                }
            })
            .setNegativeButton("Skip", (dialog, which) -> {
                continueWithoutWriteSettings();
            })
            .setCancelable(false)
            .show();
    }
    
    /**
     * Continue setup without WRITE_SETTINGS permission
     */
    private void continueWithoutWriteSettings() {
        Toast.makeText(this, "Some system features will be limited", Toast.LENGTH_SHORT).show();
        requestLauncherSpecificPermissions();
    }
    
    /**
     * Show permission explanation dialog
     */
    private void showPermissionExplanationDialog(String title, String message, String[] permissions) {
        // Safety check: ensure activity is not finishing or destroyed
        if (isFinishing() || isDestroyed()) {
            Log.w(TAG, "Cannot show permission dialog - activity is finishing or destroyed");
            promptDeviceAdminSetup();
            return;
        }
        
        new AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Grant Permission", (dialog, which) -> {
                // Safety check before launching
                if (!isFinishing() && !isDestroyed()) {
                    try {
                        permissionLauncher.launch(permissions);
                    } catch (IllegalStateException e) {
                        Log.e(TAG, "Failed to launch permission request", e);
                        Toast.makeText(this, "Permission request failed", Toast.LENGTH_SHORT).show();
                        promptDeviceAdminSetup();
                    }
                } else {
                    promptDeviceAdminSetup();
                }
            })
            .setNegativeButton("Skip", (dialog, which) -> {
                Log.w(TAG, "User skipped permission: " + java.util.Arrays.toString(permissions));
                promptDeviceAdminSetup();
            })
            .setCancelable(false)
            .show();
    }
    
    /**
     * Enhanced device admin setup with better explanations
     */
    private void promptEnhancedDeviceAdminSetup() {
        // Check if device admin is already active
        if (isDeviceAdminActive()) {
            updateLoadingText("Device admin enabled ✓");
            // Continue with the next step - mark as complete and proceed
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                markSetupComplete();
                proceedToLogin();
            }, 800);
            return;
        }
        
        updateLoadingText("Setting up device administration...");
        
        new AlertDialog.Builder(this)
            .setTitle("Device Administrator Access")
            .setMessage("Brahmastra Launcher requires device administrator privileges to:\n\n" +
                       "• Lock the device when needed\n" +
                       "• Prevent unauthorized settings changes\n" +
                       "• Enable kiosk mode functionality\n" +
                       "• Ensure secure launcher operation\n\n" +
                       "This is essential for a secure launcher experience.")
            .setPositiveButton("Enable Admin", (dialog, which) -> {
                // Safety check before launching
                if (!isFinishing() && !isDestroyed()) {
                    try {
                        // ✅ Fix #5: Check if already device owner
                        if (devicePolicyManager.isDeviceOwnerApp(getPackageName())) {
                            Log.i(TAG, "Already device-owner – skipping admin dialog");
                            promptDefaultLauncher();
                            return;
                        }
                        
                        // ✅ Fix #4: Stop overlays before admin request
                        OverlayService.stopOverlayService(this);
                        
                        Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
                        intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, deviceAdminComponentName);
                        intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, 
                                "Grant administrator access to enable secure launcher functionality");
                        deviceAdminLauncher.launch(intent);
                    } catch (Exception e) {
                        Log.e(TAG, "Error launching device admin setup", e);
                        Toast.makeText(this, "Failed to launch device admin setup", Toast.LENGTH_LONG).show();
                        // Continue with marking complete and proceeding to login
                        markSetupComplete();
                        proceedToLogin();
                    }
                } else {
                    markSetupComplete();
                    proceedToLogin();
                }
            })
            .setNegativeButton("Continue Without Admin", (dialog, which) -> {
                Toast.makeText(this, "Some launcher features may be limited", Toast.LENGTH_LONG).show();
                // Continue with marking complete and proceeding to login
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    markSetupComplete();
                    proceedToLogin();
                }, 1000);
            })
            .setCancelable(false)
            .show();
    }
    
    /**
     * Check and request accessibility service if needed
     */
    private void checkAccessibilityService() {
        // This would typically check if accessibility service is enabled
        // For now, we'll just log and proceed
        Log.d(TAG, "Accessibility service check - placeholder for future implementation");
    }
    
    /**
     * Request additional storage permissions for Android 11+
     */
    private void requestStoragePermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!PermissionUtils.hasAllFilesAccess()) {
                promptAllFilesAccess();
                return;
            }
        }
        
        // All storage permissions handled, continue setup
        checkAccessibilityService();
    }
}
