package com.example.brahmastra;

import android.annotation.SuppressLint;
import android.app.ActivityOptions;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.brahmastra.adapters.AppAdapter;
import com.example.brahmastra.adapters.ModernAppAdapter;
import com.example.brahmastra.models.AppInfo;
import com.example.brahmastra.services.OverlayService;
import com.example.brahmastra.utils.GridSpacingItemDecoration;
import com.example.brahmastra.utils.StatusBarController;
import com.example.brahmastra.utils.SessionManager;
import com.example.brahmastra.utils.EnhancedGestureDetector;
import com.example.brahmastra.utils.EnhancedRecyclerViewAnimator;
import com.example.brahmastra.utils.LottieAnimationUtils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.snackbar.Snackbar;
import com.airbnb.lottie.LottieAnimationView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public class AppDrawerActivity extends AppCompatActivity implements AppAdapter.OnAppClickListener, 
        EnhancedGestureDetector.AppDrawerGestureListener {

    private static final String TAG = "AppDrawerActivity";
    private RecyclerView recyclerView;
    private ProgressBar progressBar;
    private TextView emptyView;
    private AppAdapter adapter;
    private ModernAppAdapter modernAdapter;
    private List<AppInfo> appList;
    
    // Enhanced UI components
    private FloatingActionButton fabSearch;
    private BottomNavigationView bottomNavigation;
    private EnhancedGestureDetector gestureDetector;
    private EnhancedRecyclerViewAnimator recyclerAnimator;
    
    // Session manager for handling session timeouts
    private SessionManager sessionManager;
    
    // Animation and interaction state
    private boolean useModernAdapter = true;
    private boolean showEnhancedAnimations = true;

    private static final String PREF_NAME = "BrahmastraPrefs";
    private static final String KEY_IS_LOGGED_IN = "isLoggedIn";
    private static final String KEY_IS_ADMIN = "isAdmin";

    // Only show these specific apps in the app drawer
    // TO ADD NEW APPS: Simply add the package name to this array
    // Example: "com.example.newapp"
    private static final String[] ALLOWED_PACKAGES = {
            "com.fighterchecks",
            "com.loomswire",
            "com.su30",
            "com.sec.android.app.popupcalculator",
            "com.sec.android.app.clockpackage",
            "com.petrol",
            "com.podocument"
            // Add new package names here, separated by commas
            // "com.example.newapp",
            // "com.another.app"
    };

    private final ActivityResultLauncher<Intent> overlayPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            if (Settings.canDrawOverlays(this)) {
                                startOverlayService();
                                Toast.makeText(this, "Kiosk mode enabled", Toast.LENGTH_SHORT).show();
                            } else {
                                Toast.makeText(this, "Overlay permission is required for kiosk mode.", Toast.LENGTH_LONG).show();
                            }
                        }
                    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_app_list);
        
        // Initialize session manager
        sessionManager = SessionManager.getInstance(this);
        
        // Validate session before proceeding
        if (!sessionManager.validateSessionAndLogoutIfExpired(this)) {
            // Session expired, user will be redirected to login
            return;
        }

        initializeViews();
        setupToolbar();
        setupRecyclerView();
        setupBackButtonHandling();
        hideStatusBar();
        loadApps();
        checkAndRequestOverlayPermission();
    }
    
    @Override
    protected void onResume() {
        super.onResume();
        
        // Validate session on resume to catch timeouts when user returns
        if (sessionManager != null && !sessionManager.validateSessionAndLogoutIfExpired(this)) {
            // Session expired, user will be redirected to login
            return;
        }
    }

    private void initializeViews() {
        recyclerView = findViewById(R.id.recyclerViewApps);
        progressBar = findViewById(R.id.progressBar);
        emptyView = findViewById(R.id.emptyView);
    }

    private void setupToolbar() {
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(R.string.app_drawer_title);

        }
    }

    private void setupRecyclerView() {
        recyclerView.setHasFixedSize(true);
        int spanCount = isTablet() ? 4 : 3;
        recyclerView.setLayoutManager(new GridLayoutManager(this, spanCount));
        int spacingInPixels = getResources().getDimensionPixelSize(R.dimen.grid_spacing);
        recyclerView.addItemDecoration(new GridSpacingItemDecoration(spanCount, spacingInPixels, true));
        
        // Setup enhanced animations
        if (showEnhancedAnimations) {
            recyclerAnimator = EnhancedRecyclerViewAnimator.createForAppDrawer();
            recyclerView.setItemAnimator(recyclerAnimator);
        }
        
        // Setup gesture detection
        gestureDetector = EnhancedGestureDetector.createForAppDrawer(this, recyclerView, this);
    }

    private void setupBackButtonHandling() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                Toast.makeText(AppDrawerActivity.this, R.string.back_button_disabled, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void hideStatusBar() {
        try {
            // First, set up full screen mode
            StatusBarController.setupFullScreenMode(this);
            
            // Then hide the status bar
            int result = StatusBarController.hideStatusBar(this);
            if (result > 0) {
                Log.d(TAG, "Status bar hiding successful: " + StatusBarController.getResultDescription(result));
            } else {
                Log.w(TAG, "Status bar hiding failed: " + StatusBarController.getResultDescription(result));
                // Try the force method for Android 13+
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    boolean forced = StatusBarController.forceHideStatusBarAndroid13Plus(this);
                    Log.d(TAG, "Force hide status bar result: " + forced);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error hiding status bar", e);
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_app_drawer, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_logout) {
            showLogoutConfirmationDialog();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void showLogoutConfirmationDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.logout_title)
                .setMessage(R.string.logout_confirmation)
                .setPositiveButton(R.string.logout, (dialog, which) -> performLogout())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void performLogout() {
        // Stop overlay service
        OverlayService.stopOverlayService(this);
        
        // Clear session using SessionManager
        if (sessionManager != null) {
            sessionManager.clearSession();
        }

        // Navigate to login
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        intent.putExtra("should_logout", true);
        startActivity(intent);
        finish();
    }

    private boolean isTablet() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.DONUT) {
            return (getResources().getConfiguration().screenLayout & Configuration.SCREENLAYOUT_SIZE_MASK) >= Configuration.SCREENLAYOUT_SIZE_LARGE;
        }
        return false; // Default to false for older Android versions
    }

    /**
     * Debug method to list all activities for a given package
     * This method helps in debugging by showing what activities are available
     * for a specific app package, which is useful for troubleshooting launch issues
     */
    private void debugListActivities(String packageName, PackageManager pm) {
        try {
            Log.d(TAG, "=== DEBUG: Listing all activities for " + packageName + " ===");
            
            // Method 1: Query launchable activities (with LAUNCHER category)
            Intent launcherIntent = new Intent(Intent.ACTION_MAIN, null);
            launcherIntent.addCategory(Intent.CATEGORY_LAUNCHER);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.DONUT) {
                launcherIntent.setPackage(packageName);
            }
            List<ResolveInfo> launchableActivities = pm.queryIntentActivities(launcherIntent, 0);

            if (launchableActivities != null && !launchableActivities.isEmpty()) {
                Log.d(TAG, "Launchable activities (CATEGORY_LAUNCHER) for " + packageName + ":");
                for (ResolveInfo info : launchableActivities) {
                    String activityName = info.activityInfo.name;
                    Log.d(TAG, "  - " + activityName);
                }
            } else {
                Log.d(TAG, "No launchable activities found for " + packageName);
            }
            
            // Method 2: Query all activities with ACTION_MAIN (without LAUNCHER category)
            Intent mainIntent = new Intent(Intent.ACTION_MAIN);
            mainIntent.setPackage(packageName);
            List<ResolveInfo> allMainActivities = pm.queryIntentActivities(mainIntent, 0);
            
            if (allMainActivities != null && !allMainActivities.isEmpty()) {
                Log.d(TAG, "All ACTION_MAIN activities for " + packageName + ":");
                for (ResolveInfo info : allMainActivities) {
                    String activityName = info.activityInfo.name;
                    Log.d(TAG, "  - " + activityName);
                }
            } else {
                Log.d(TAG, "No ACTION_MAIN activities found for " + packageName);
            }
            
            // Method 3: Check if package has a default launch intent
            Intent launchIntent = pm.getLaunchIntentForPackage(packageName);
            if (launchIntent != null && launchIntent.getComponent() != null) {
                Log.d(TAG, "Default launch activity: " + launchIntent.getComponent().getClassName());
            } else {
                Log.d(TAG, "No default launch intent found for " + packageName);
            }
            
            // Method 4: Try to get application info for additional debugging
            try {
                ApplicationInfo appInfo = pm.getApplicationInfo(packageName, 0);
                Log.d(TAG, "App info - enabled: " + appInfo.enabled + ", flags: " + Integer.toHexString(appInfo.flags));
            } catch (Exception e) {
                Log.d(TAG, "Could not get application info: " + e.getMessage());
            }
            
            Log.d(TAG, "=== END DEBUG for " + packageName + " ===");
            
        } catch (Exception e) {
            Log.e(TAG, "Error listing activities for " + packageName, e);
        }
    }

    private void loadApps() {
        if (progressBar != null) progressBar.setVisibility(View.VISIBLE);
        if (recyclerView != null) recyclerView.setVisibility(View.GONE);
        if (emptyView != null) emptyView.setVisibility(View.GONE);

        Log.d(TAG, "Loading allowed apps");

        new Thread(() -> {
            final List<AppInfo> filteredApps = new ArrayList<>();
            PackageManager pm = getPackageManager();
            
            Log.d(TAG, "Loading only ALLOWED_PACKAGES apps: " + ALLOWED_PACKAGES.length);

            // Only load apps from ALLOWED_PACKAGES array that are actually installed
            for (String packageName : ALLOWED_PACKAGES) {
                try {
                    // First check if the app is installed by getting its ApplicationInfo
                    ApplicationInfo appInfo = pm.getApplicationInfo(packageName, 0);
                    
                    // Additional check: verify the app is enabled
                    if (!appInfo.enabled) {
                        Log.d(TAG, "App is disabled, skipping: " + packageName);
                        continue;
                    }
                    
                    // Verify the app has a valid launch intent or at least one activity we can launch
                    Intent launchIntent = pm.getLaunchIntentForPackage(packageName);
                    boolean hasLaunchableActivity = (launchIntent != null);
                    
                    // If no standard launch intent, check for any main activities
                    if (!hasLaunchableActivity) {
                        Intent queryIntent = new Intent(Intent.ACTION_MAIN);
                        queryIntent.setPackage(packageName);
                        List<ResolveInfo> activities = pm.queryIntentActivities(queryIntent, 0);
                        hasLaunchableActivity = (activities != null && !activities.isEmpty());
                    }
                    
                    // Only add the app if it's installed, enabled, AND has launchable activities
                    if (hasLaunchableActivity) {
                        // Debug: List all activities for debugging (only for legacy packages)
                        if (packageName.equals("com.fighterchecks") || packageName.equals("com.loomswire") || packageName.equals("com.su30") ||packageName.equals("com.sec.android.app.popupcalculator")) {
                            debugListActivities(packageName, pm);
                        }
                        
                        // Get app icon from the system package manager
                        Drawable appIcon = pm.getApplicationIcon(appInfo);
                        
                        // Set custom display names for all allowed apps
                        String appLabel;
                        if (packageName.equals("com.fighterchecks") || packageName.equals("com.fighterchecks-4Ns8-FcaX200-jgWbpG1OA==")) {
                            appLabel = "Anudarshan";
                        } else if (packageName.equals("com.loomswire")) {
                            appLabel = "LoomsWire";
                        } else if (packageName.equals("com.su30")) {
                            appLabel = "SU30";
                        } else if (packageName.equals("com.sec.android.app.popupcalculator")) {
                            appLabel = "Calculator";
                        } else if (packageName.equals("com.sec.android.app.clockpackage")) {
                            appLabel = "Clock";
                        } else if (packageName.equals("com.petrol")) {
                            appLabel = "Petrol";
                        } else if (packageName.equals("com.podocument")) {
                            appLabel = "PO Documents";
                        } else {
                            // Use system label for other apps
                            appLabel = pm.getApplicationLabel(appInfo).toString();
                        }

                        // Add app to the list only if it's installed, enabled, and launchable
                        filteredApps.add(new AppInfo(packageName, appLabel, appIcon));
                        Log.d(TAG, "Added installed and launchable app: " + packageName + " as " + appLabel);
                    } else {
                        // App is installed but has no launchable activities
                        Log.d(TAG, "App is installed but not launchable, skipping: " + packageName);
                    }
                    
                } catch (PackageManager.NameNotFoundException e) {
                    // App not installed - skip it completely, no placeholder or "not available" message
                    Log.d(TAG, "App not installed, skipping: " + packageName);
                } catch (Exception e) {
                    // Any other error loading app info - skip it to avoid showing broken entries
                    Log.e(TAG, "Error loading app info for " + packageName + ", skipping: " + e.getMessage());
                }
            }

            // Sort apps alphabetically
            Collections.sort(filteredApps, (a1, a2) -> a1.getLabel().compareToIgnoreCase(a2.getLabel()));

            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) {
                    Log.w(TAG, "Activity destroyed, skipping UI update");
                    return;
                }

                if (progressBar != null) progressBar.setVisibility(View.GONE);

                appList = filteredApps;
                
                if (useModernAdapter) {
                    modernAdapter = new ModernAppAdapter(appList, appInfo -> {
                        onAppClick(appInfo.getPackageName());
                    });
                    recyclerView.setAdapter(modernAdapter);
                } else {
                    adapter = new AppAdapter(appList, this);
                    recyclerView.setAdapter(adapter);
                }

                if (appList.isEmpty()) {
                    recyclerView.setVisibility(View.GONE);
                    emptyView.setVisibility(View.VISIBLE);
                    Log.d(TAG, "No allowed apps found");
                } else {
                    recyclerView.setVisibility(View.VISIBLE);
                    emptyView.setVisibility(View.GONE);
                    Log.d(TAG, "Loaded " + appList.size() + " apps");
                }
            });
        }).start();
    }

    @Override
    public void onAppClick(String packageName) {
        try {
            // Verify package is in the ALLOWED_PACKAGES array
            boolean isAllowed = false;
            for (String allowedPackage : ALLOWED_PACKAGES) {
                if (allowedPackage.equals(packageName)) {
                    isAllowed = true;
                    break;
                }
            }

            if (isAllowed) {
                Log.d(TAG, "Launching allowed app: " + packageName);
                saveLoginState(); // Preserve login state
                launchApp(packageName);
            } else {
                Log.w(TAG, "Attempt to launch non-allowed package: " + packageName);
                Toast.makeText(this, "App not allowed", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error handling app click: " + packageName, e);
            Toast.makeText(this, "Error launching app", Toast.LENGTH_SHORT).show();
        }
    }

    private void checkAndRequestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!Settings.canDrawOverlays(this)) {
                new MaterialAlertDialogBuilder(this)
                    .setTitle("Kiosk Mode Permission")
                    .setMessage("To enable secure kiosk mode and block the status bar, please grant the 'Display over other apps' permission.")
                    .setPositiveButton("Grant Permission", (dialog, which) -> {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName()));
                        overlayPermissionLauncher.launch(intent);
                    })
                    .setNegativeButton("Skip", (dialog, which) -> {
                        Toast.makeText(this, "Kiosk mode will be limited without overlay permission", Toast.LENGTH_LONG).show();
                    })
                    .show();
            } else {
                startOverlayService();
            }
        }
    }

    private void startOverlayService() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Settings.canDrawOverlays(this)) {
            OverlayService.startOverlayService(this);
            Log.d(TAG, "Overlay service started");
        } else {
            Log.w(TAG, "Cannot start overlay service - permission not granted");
        }
    }

    private void launchApp(String packageName) {
        Log.d(TAG, "Attempting to launch: " + packageName);
        PackageManager pm = getPackageManager();
        
        // Special handling for com.fighterchecks - try MainActivity specifically
        if (packageName.equals("com.fighterchecks")) {
            try {
                Log.d(TAG, "Launching com.fighterchecks.MainActivity specifically");
                Intent intent = new Intent();
                intent.setComponent(new ComponentName(packageName, "com.fighterchecks.MainActivity"));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(intent);
                Log.d(TAG, "Successfully launched com.fighterchecks.MainActivity");
              
                return;
            } catch (Exception e) {
                Log.w(TAG, "Direct MainActivity launch failed for com.fighterchecks, trying other methods: " + e.getMessage());
            }
        }
        
        // Special handling for com.loomswire - try MainActivity specifically
        if (packageName.equals("com.loomswire")) {
            try {
                Log.d(TAG, "Launching com.loomswire.MainActivity specifically");
                Intent intent = new Intent();
                intent.setComponent(new ComponentName(packageName, "com.loomswire.MainActivity"));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(intent);
                Log.d(TAG, "Successfully launched com.loomswire.MainActivity");
              
                return;
            } catch (Exception e) {
                Log.w(TAG, "Direct MainActivity launch failed for com.loomswire, trying other methods: " + e.getMessage());
            }
        }
        
        // Try standard launch intent first
        Intent launchIntent = pm.getLaunchIntentForPackage(packageName);
        if (launchIntent != null) {
            try {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(launchIntent);
                Log.d(TAG, "Successfully launched using standard intent");
                String displayName = getDisplayName(packageName);
                Toast.makeText(this, "Launching " + displayName + "...", Toast.LENGTH_SHORT).show();
                return;
            } catch (Exception e) {
                Log.e(TAG, "Standard launch failed", e);
            }
        }

        // Fallback: Try to find any launchable activity
        try {
            Intent queryIntent = new Intent(Intent.ACTION_MAIN);
            queryIntent.setPackage(packageName);
            List<ResolveInfo> activities = pm.queryIntentActivities(queryIntent, 0);

            if (activities != null && !activities.isEmpty()) {
                // For specific packages, prioritize MainActivity if found
                ResolveInfo targetInfo = null;
                if (packageName.equals("com.fighterchecks")) {
                    for (ResolveInfo info : activities) {
                        if ("com.fighterchecks.MainActivity".equals(info.activityInfo.name)) {
                            targetInfo = info;
                            Log.d(TAG, "Found MainActivity in activity list for com.fighterchecks");
                            break;
                        }
                    }
                } else if (packageName.equals("com.loomswire")) {
                    for (ResolveInfo info : activities) {
                        if ("com.loomswire.MainActivity".equals(info.activityInfo.name)) {
                            targetInfo = info;
                            Log.d(TAG, "Found MainActivity in activity list for com.loomswire");
                            break;
                        }
                    }
                }
                
                // If MainActivity not found, use first available
                if (targetInfo == null) {
                    targetInfo = activities.get(0);
                }
                
                String activityName = targetInfo.activityInfo.name;
                Log.d(TAG, "Found activity: " + activityName);

                Intent intent = new Intent();
                intent.setComponent(new ComponentName(packageName, activityName));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                Log.d(TAG, "Successfully launched using component: " + activityName);
                
                String displayName = getDisplayName(packageName);
                Toast.makeText(this, "Launching " + displayName + "...", Toast.LENGTH_SHORT).show();
                return;
            }
        } catch (Exception e) {
            Log.e(TAG, "Component launch failed", e);
        }

        // Final fallback: Try alternative activity names
        if (packageName.equals("com.fighterchecks")) {
            String[] possibleActivities = {
                "com.fighterchecks.MainActivity",
                "com.fighterchecks.SplashActivity",
                "com.fighterchecks.LoginActivity",
                "com.fighterchecks.activity.MainActivity",
                "com.fighterchecks.ui.MainActivity"
            };
            
            for (String activityName : possibleActivities) {
                try {
                    Log.d(TAG, "Trying alternative activity: " + activityName);
                    Intent intent = new Intent();
                    intent.setComponent(new ComponentName(packageName, activityName));
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(intent);
                    Log.d(TAG, "Successfully launched alternative activity: " + activityName);
                    Toast.makeText(this, "Launching Anudarshan...", Toast.LENGTH_SHORT).show();
                    return;
                } catch (Exception e) {
                    Log.d(TAG, "Alternative activity failed: " + activityName + " - " + e.getMessage());
                }
            }
        } else if (packageName.equals("com.loomswire")) {
            String[] possibleActivities = {
                "com.loomswire.MainActivity",
                "com.loomswire.SplashActivity",
                "com.loomswire.LoginActivity",
                "com.loomswire.activity.MainActivity",
                "com.loomswire.ui.MainActivity"
            };
            
            for (String activityName : possibleActivities) {
                try {
                    Log.d(TAG, "Trying alternative activity: " + activityName);
                    Intent intent = new Intent();
                    intent.setComponent(new ComponentName(packageName, activityName));
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(intent);
                    Log.d(TAG, "Successfully launched alternative activity: " + activityName);
                    Toast.makeText(this, "Launching LoomsWire...", Toast.LENGTH_SHORT).show();
                    return;
                } catch (Exception e) {
                    Log.d(TAG, "Alternative activity failed: " + activityName + " - " + e.getMessage());
                }
            }
        } else if (packageName.equals("com.su30")) {
            String[] possibleActivities = {
                "com.su30.MainActivity",
                "com.su30.SplashActivity",
                "com.su30.LauncherActivity",
                "com.su30.ui.MainActivity",
                "com.su30.activity.MainActivity"
            };
            
            
            for (String activityName : possibleActivities) {
                try {
                    Log.d(TAG, "Trying alternative activity: " + activityName);
                    Intent intent = new Intent();
                    intent.setComponent(new ComponentName(packageName, activityName));
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(intent);
                    Log.d(TAG, "Successfully launched alternative activity: " + activityName);
                    Toast.makeText(this, "Launching SU30...", Toast.LENGTH_SHORT).show();
                    return;
                } catch (Exception e) {
                    Log.d(TAG, "Alternative activity failed: " + activityName + " - " + e.getMessage());
                }
            }
        }

        // If all methods fail - app is likely not installed
        Log.e(TAG, "All launch attempts failed for: " + packageName + " - app may not be installed");
        // Don't show error toast - just silently fail since we only show installed apps
    }

    private String getDisplayName(String packageName) {
        if (packageName.equals("com.fighterchecks") || packageName.equals("com.fighterchecks-4Ns8-FcaX200-jgWbpG1OA==")) {
            return "Anudarshan";
        } else if (packageName.equals("com.loomswire")) {
            return "LoomsWire";
        } else if (packageName.equals("com.su30")) {
            return "SU30";
        } else if (packageName.equals("com.sec.android.app.popupcalculator")) {
            return "Calculator";
        } else if (packageName.equals("com.sec.android.app.clockpackage")) {
            return "Clock";
        } else if (packageName.equals("com.petrol")) {
            return "Petrol";
        } else if (packageName.equals("com.podocument")) {
            return "PO Documents";
        } else {
            return packageName;
        }
    }

    private void saveLoginState() {
        try {
            SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
            SharedPreferences.Editor editor = prefs.edit();
            
            editor.putBoolean(KEY_IS_LOGGED_IN, true);
            boolean isAdmin = prefs.getBoolean(KEY_IS_ADMIN, false);
            editor.putBoolean(KEY_IS_ADMIN, isAdmin);
            
            editor.apply();
            Log.d(TAG, "Login state saved (isAdmin=" + isAdmin + ")");
        } catch (Exception e) {
            Log.e(TAG, "Error saving login state", e);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            Toast.makeText(this, R.string.back_button_disabled, Toast.LENGTH_SHORT).show();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    
    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            // Re-hide status bar when window gains focus
            hideStatusBar();
            Log.d(TAG, "Window focus gained, re-hiding status bar");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        
        // Clean up resources
        if (recyclerView != null) {
            recyclerView.setAdapter(null);
        }
        
        if (adapter != null) {
            // Clear adapter if it has a cleanup method
            try {
                adapter.clearResources();
            } catch (Exception e) {
                // Ignore if method doesn't exist
            }
            adapter = null;
        }
        
        if (appList != null) {
            appList.clear();
            appList = null;
        }
        
        // Clean up gesture detector
        if (gestureDetector != null) {
            gestureDetector.setEnabled(false);
        }
        
        // Clean up modern adapter
        if (modernAdapter != null) {
            modernAdapter = null;
        }
        
        Log.d(TAG, "Activity destroyed, resources cleaned up");
    }
    
    // Enhanced Gesture Handling Implementation
    @Override
    public void onSwipeToNextPage(float velocity) {
        // Handle swipe to next page
        Snackbar.make(recyclerView, "Swipe to next page detected", Snackbar.LENGTH_SHORT).show();
    }
    
    @Override
    public void onSwipeToPreviousPage(float velocity) {
        // Handle swipe to previous page
        Snackbar.make(recyclerView, "Swipe to previous page detected", Snackbar.LENGTH_SHORT).show();
    }
    
    @Override
    public void onSwipeToSearch(float velocity) {
        // Handle swipe up to search
        showSearchDialog();
    }
    
    @Override
    public void onSwipeToClose(float velocity) {
        // Handle swipe down to close/minimize
        showLogoutConfirmationDialog();
    }
    
    @Override
    public void onAppLongPress(float x, float y) {
        // Handle long press on app
        Snackbar.make(recyclerView, "Long press detected - App options", Snackbar.LENGTH_LONG)
                .setAction("Settings", v -> {
                    // Open app settings or show context menu
                    Toast.makeText(this, "App settings coming soon", Toast.LENGTH_SHORT).show();
                })
                .show();
    }
    
    @Override
    public void onAppDoubleTap(float x, float y) {
        // Handle double tap
        Toast.makeText(this, "Double tap detected", Toast.LENGTH_SHORT).show();
    }
    
    @Override
    public void onZoomScale(float scale) {
        // Handle pinch to zoom
        if (scale > 1.2f && !useModernAdapter) {
            switchToModernView();
        } else if (scale < 0.8f && useModernAdapter) {
            switchToStandardView();
        }
    }
    
    private void showSearchDialog() {
        // Show search functionality
        new MaterialAlertDialogBuilder(this)
                .setTitle("Search Apps")
                .setMessage("Search functionality will be available in a future update")
                .setPositiveButton("OK", null)
                .show();
    }
    
    private void switchToModernView() {
        if (!useModernAdapter && appList != null) {
            useModernAdapter = true;
            modernAdapter = new ModernAppAdapter(appList, appInfo -> {
                onAppClick(appInfo.getPackageName());
            });
            
            // Try to animate transition with Lottie (graceful fallback if animation fails)
            try {
                LottieAnimationView transitionAnimation = LottieAnimationUtils.createPageTransitionAnimation(this, 
                        findViewById(android.R.id.content));
                
                if (transitionAnimation != null) {
                    LottieAnimationUtils.playOneTimeAnimation(transitionAnimation, () -> {
                        recyclerView.setAdapter(modernAdapter);
                        LottieAnimationUtils.removeOverlayAnimation(
                                findViewById(android.R.id.content), transitionAnimation);
                    });
                } else {
                    // Fallback: switch without animation
                    recyclerView.setAdapter(modernAdapter);
                }
            } catch (Exception e) {
                Log.w(TAG, "Animation failed, switching without transition: " + e.getMessage());
                // Fallback: switch without animation
                recyclerView.setAdapter(modernAdapter);
            }
            
            Snackbar.make(recyclerView, "Switched to Modern View", Snackbar.LENGTH_SHORT).show();
        }
    }
    
    private void switchToStandardView() {
        if (useModernAdapter && appList != null) {
            useModernAdapter = false;
            adapter = new AppAdapter(appList, this);
            
            // Try to animate transition with Lottie (graceful fallback if animation fails)
            try {
                LottieAnimationView transitionAnimation = LottieAnimationUtils.createPageTransitionAnimation(this, 
                        findViewById(android.R.id.content));
                
                if (transitionAnimation != null) {
                    LottieAnimationUtils.playOneTimeAnimation(transitionAnimation, () -> {
                        recyclerView.setAdapter(adapter);
                        LottieAnimationUtils.removeOverlayAnimation(
                                findViewById(android.R.id.content), transitionAnimation);
                    });
                } else {
                    // Fallback: switch without animation
                    recyclerView.setAdapter(adapter);
                }
            } catch (Exception e) {
                Log.w(TAG, "Animation failed, switching without transition: " + e.getMessage());
                // Fallback: switch without animation
                recyclerView.setAdapter(adapter);
            }
            
            Snackbar.make(recyclerView, "Switched to Standard View", Snackbar.LENGTH_SHORT).show();
        }
    }
    
    @Override
    @SuppressLint("MissingSuperCall")
    public void onBackPressed() {
        // Don't allow back navigation in kiosk mode
        // In a real kiosk, you might want to do nothing or show a message
        Toast.makeText(this, "Back navigation disabled in kiosk mode", Toast.LENGTH_SHORT).show();
    }
}
