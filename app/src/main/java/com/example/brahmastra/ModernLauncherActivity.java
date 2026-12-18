package com.example.brahmastra;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.ActivityManager;
// import android.app.WallpaperManager; // Replaced with custom implementation
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.content.ContextCompat;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.brahmastra.adapters.ModernAppAdapter;
import com.example.brahmastra.adapters.ModernDockAdapter;
import com.example.brahmastra.models.AppInfo;
import com.example.brahmastra.utils.AdvancedAnimationUtils;
import com.example.brahmastra.utils.ThemeManager;
import com.example.brahmastra.utils.SecureCredentialManager;
import com.example.brahmastra.utils.SecurityIntegrityChecker;
import com.example.brahmastra.utils.UiPolishUtils;
import com.example.brahmastra.utils.WallpaperUtils;
import com.example.brahmastra.utils.SessionManager;
import com.example.brahmastra.utils.StatusBarController;
import com.example.brahmastra.services.OverlayService;
import com.example.brahmastra.utils.PermissionUtils;
import com.example.brahmastra.utils.StoragePermissionHelper;
import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.net.Uri;
import android.provider.Settings;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import android.view.Menu;
import android.view.MenuItem;
import java.util.Set;
import java.util.HashSet;
import androidx.appcompat.widget.Toolbar;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ModernLauncherActivity extends AppCompatActivity {

    private static final String TAG = "ModernLauncherActivity";
    private static final String PREF_NAME = "BrahmastraPrefs";
    private static final String KEY_WALLPAPER_URI = "wallpaper_uri";
    private static final String KEY_IS_LOGGED_IN = "isLoggedIn";
    private static final String KEY_IS_ADMIN = "isUser";
    
    // Only show these specific apps in the launcher
    // TO ADD NEW APPS: Simply add the package name to this array
    // Example: "com.example.newapp"
    private static final String[] ALLOWED_PACKAGES = {
            "com.fighterchecks",  // Anudarshan app
            "com.anudarshan",     // Alternative package name for Anudarshan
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

    // Views
    private CoordinatorLayout coordinatorLayout;
    private ImageView wallpaperImageView;
    private View scrimView;
    private TextView dayDisplay;
    private TextView timeDisplay;
    private TextView dateDisplay;
    private TextView textAtAGlanceBadge;
    private TextView textShieldAdminStatus;
    private TextView textShieldProtectorStatus;
    private TextView textTelemetryBattery;
    private TextView textTelemetryWifi;
    private TextView textTelemetryBluetooth;
    private View atAGlancePill;
    private View bentoHeroRow;
    private View shieldBentoCard;
    private View telemetryPill;
    private View homeSearchPill;
    private TextView timeText;
    private TextView dateText;
    private RecyclerView dockRecyclerView;
    private RecyclerView quickAccessRecyclerView;
    private RecyclerView appsRecyclerView;
    private EditText appDrawerSearchEditText;
    private View dragHandle;
    private BottomSheetBehavior<View> bottomSheetBehavior;

    // Data
    private List<AppInfo> allApps;
    private List<AppInfo> filteredApps;
    private List<AppInfo> dockApps;
    private ModernAppAdapter appsAdapter;
    private ModernAppAdapter homeTilesAdapter;
    private ModernDockAdapter dockAdapter;
    private List<AppInfo> homeTileApps = new ArrayList<>();
    private String lastAppsConfigSignature = "";

    // Animation and gesture handling
    private GestureDetector gestureDetector;
    private ExecutorService backgroundExecutor;
    private Handler mainHandler;
    
    // Theme management
    private ThemeManager themeManager;
    
    
    // Session management
    private SessionManager sessionManager;
    
    // Toolbar for menu
    private Toolbar toolbar;
    
    // Overlay permission launcher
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

    // Animation properties
    private static final float SPRING_STIFFNESS = 400f;
    private static final float SPRING_DAMPING = 0.8f;
    private static final int ANIMATION_DURATION = 300;
    private static final int MENU_ID_WALLPAPERS = 9001;
    private static final int MENU_ID_HOME_TILES = 9002;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        UiPolishUtils.enableEdgeToEdge(this);
        super.onCreate(savedInstanceState);
        
        try {
            // Initialize session manager
            sessionManager = SessionManager.getInstance(this);
            
            // Validate session before proceeding
            if (!sessionManager.validateSessionAndLogoutIfExpired(this)) {
                // Session expired, user will be redirected to login
                return;
            }
            
            // FIX: Add try-catch for ResourceNotFoundException
            try {
                setContentView(R.layout.activity_modern_launcher);
            } catch (android.content.res.Resources.NotFoundException e) {
                Log.e(TAG, "Layout resource not found", e);
                Toast.makeText(this, "Failed to load launcher layout", Toast.LENGTH_LONG).show();
                navigateToLoginWithError("Layout resource not found");
                return;
            }
            
            // Now hide status bar - DecorView exists
            StatusBarController.hideWhenReady(this);
            
            // Initialize components with crash protection
            if (!initializeComponentsSafely()) {
                Log.e(TAG, "Failed to initialize components safely");
                navigateToLoginWithError("Failed to initialize launcher");
                return;
            }
            
            initializeViews();
            setupToolbar();
            setupBottomSheet();
            setupGestureHandling();
            setupSearch();
            setupTimeAndDate();
            initializeTheme();
            loadWallpaper();
            loadApps();
            
            // Check and request storage permission for wallpaper
            checkAndRequestStoragePermission();

            // Predictive-back & kiosk back-lock: collapse drawer if open, never exit launcher
            getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
                @Override
                public void handleOnBackPressed() {
                    if (bottomSheetBehavior != null
                            && bottomSheetBehavior.getState() != BottomSheetBehavior.STATE_COLLAPSED) {
                        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
                    }
                }
            });
            
            // ✅ Fix: Check and start overlay service if permission is already granted
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Settings.canDrawOverlays(this)) {
                startOverlayService();
                Log.d(TAG, "Overlay service started on launcher creation");
            } else {
                Log.d(TAG, "Overlay permission not granted, will request when needed");
            }
            
        } catch (Exception e) {
            Log.e(TAG, "Critical error in onCreate", e);
            navigateToLoginWithError("Launcher initialization failed: " + e.getMessage());
        }
    }

    // setupImmersiveMode() method removed - replaced with StatusBarController.hideWhenReady()
    
    
    
    
    
    
    
    
    
    

    private void initializeComponents() {
        allApps = new ArrayList<>();
        filteredApps = new ArrayList<>();
        dockApps = new ArrayList<>();
        backgroundExecutor = Executors.newCachedThreadPool();
        mainHandler = new Handler(Looper.getMainLooper());
    }
    
    /**
     * Safe initialization with comprehensive error handling
     */
    private boolean initializeComponentsSafely() {
        try {
            allApps = new ArrayList<>();
            filteredApps = new ArrayList<>();
            dockApps = new ArrayList<>();
            backgroundExecutor = Executors.newCachedThreadPool();
            mainHandler = new Handler(Looper.getMainLooper());
            
            // Test critical resources exist
            if (!validateCriticalResources()) {
                Log.e(TAG, "Critical resources validation failed");
                return false;
            }
            
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error in safe component initialization", e);
            return false;
        }
    }
    
    /**
     * Validate that critical resources exist to prevent crashes
     */
    private boolean validateCriticalResources() {
        try {
            // Check layout exists
            getResources().getLayout(R.layout.activity_modern_launcher);
            
            // Check critical dimensions exist
            getResources().getDimension(R.dimen.bottom_sheet_peek_height_small);
            
            // Check critical strings exist
            getString(R.string.logout_title);
            getString(R.string.logout_confirmation);
            
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Critical resource validation failed", e);
            return false;
        }
    }
    
    /**
     * Navigate back to login with error message
     */
    private void navigateToLoginWithError(String errorMessage) {
        try {
            Toast.makeText(this, errorMessage, Toast.LENGTH_LONG).show();
            
            Intent intent = new Intent(this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            intent.putExtra("error_message", errorMessage);
            intent.putExtra("should_logout", true);
            startActivity(intent);
            finish();
        } catch (Exception e) {
            Log.e(TAG, "Failed to navigate to login with error", e);
            // Last resort - just finish the activity
            finish();
        }
    }

    private void initializeViews() {
        coordinatorLayout = findViewById(R.id.coordinatorLayout);
        wallpaperImageView = findViewById(R.id.wallpaperImageView);
        scrimView = findViewById(R.id.scrimView);
        dayDisplay = findViewById(R.id.dayDisplay);
        timeDisplay = findViewById(R.id.timeDisplay);
        dateDisplay = findViewById(R.id.dateDisplay);
        textAtAGlanceBadge = findViewById(R.id.textAtAGlanceBadge);
        textShieldAdminStatus = findViewById(R.id.textShieldAdminStatus);
        textShieldProtectorStatus = findViewById(R.id.textShieldProtectorStatus);
        textTelemetryBattery = findViewById(R.id.textTelemetryBattery);
        textTelemetryWifi = findViewById(R.id.textTelemetryWifi);
        textTelemetryBluetooth = findViewById(R.id.textTelemetryBluetooth);
        atAGlancePill = findViewById(R.id.atAGlancePill);
        bentoHeroRow = findViewById(R.id.bentoHeroRow);
        shieldBentoCard = findViewById(R.id.shieldBentoCard);
        telemetryPill = findViewById(R.id.telemetryPill);
        homeSearchPill = findViewById(R.id.homeSearchPill);
        timeText = findViewById(R.id.timeText);
        dateText = findViewById(R.id.dateText);
        dockRecyclerView = findViewById(R.id.dockRecyclerView);
        quickAccessRecyclerView = findViewById(R.id.quickAccessRecyclerView);
        appsRecyclerView = findViewById(R.id.appsRecyclerView);
        appDrawerSearchEditText = findViewById(R.id.appDrawerSearchEditText);
        dragHandle = findViewById(R.id.dragHandle);
        toolbar = findViewById(R.id.toolbar);

        // Setup RecyclerViews
        setupDockRecyclerView();
        setupHomeTilesRecyclerView();
        setupAppsRecyclerView();

        // Setup click listeners for home screen
        // Time display click to open app drawer
        if (timeDisplay != null) {
            timeDisplay.setOnClickListener(v -> openAppDrawer());
        }
        if (shieldBentoCard != null) {
            shieldBentoCard.setOnClickListener(v -> {
                UiPolishUtils.performTapHaptic(v);
                showCustomizeHomeTilesDialog();
            });
        }
        if (homeSearchPill != null) {
            homeSearchPill.setOnClickListener(v -> {
                UiPolishUtils.performTapHaptic(v);
                openAppDrawer();
                if (appDrawerSearchEditText != null) {
                    appDrawerSearchEditText.requestFocus();
                }
            });
        }
        updateDeviceTelemetry();
        String currentSig = buildAppsConfigSignature();
        if (!currentSig.equals(lastAppsConfigSignature)) {
            lastAppsConfigSignature = currentSig;
            loadApps();
        }
    }
    
    private void setupToolbar() {
        if (toolbar != null) {
            setSupportActionBar(toolbar);
            if (getSupportActionBar() != null) {
                getSupportActionBar().setTitle("Brahmastra Launcher");
                getSupportActionBar().setDisplayShowTitleEnabled(false); // Hide title for cleaner look
            }
        }
    }
    
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_app_drawer, menu);
        menu.add(Menu.NONE, MENU_ID_WALLPAPERS, Menu.NONE, "Material Wallpapers")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        menu.add(Menu.NONE, MENU_ID_HOME_TILES, Menu.NONE, "Customize Home Tiles")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        return true;
    }
    
    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_logout) {
            showLogoutConfirmationDialog();
            return true;
        }
        if (item.getItemId() == MENU_ID_WALLPAPERS) {
            showMaterialWallpaperPicker();
            return true;
        }
        if (item.getItemId() == MENU_ID_HOME_TILES) {
            showCustomizeHomeTilesDialog();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void showMaterialWallpaperPicker() {
        final String[] names = {
                "Material Aurora",
                "Material Sunset",
                "Material Ocean",
                "Material Lavender",
                "Material Obsidian"
        };
        final int[] drawables = {
                R.drawable.wallpaper_material_aurora,
                R.drawable.wallpaper_material_sunset,
                R.drawable.wallpaper_material_ocean,
                R.drawable.wallpaper_material_lavender,
                R.drawable.wallpaper_material_obsidian
        };

        new MaterialAlertDialogBuilder(this)
                .setTitle("Material UI Wallpapers")
                .setItems(names, (dialog, which) -> {
                    getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE)
                            .edit()
                            .putInt(AppConfig.KEY_SELECTED_WALLPAPER, drawables[which])
                            .apply();
                    if (wallpaperImageView != null) {
                        wallpaperImageView.setAlpha(0.3f);
                        wallpaperImageView.setImageResource(drawables[which]);
                        wallpaperImageView.animate().alpha(1.0f).setDuration(300).start();
                    }
                    Toast.makeText(this, names[which] + " applied", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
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
    
    private void checkAndRequestStoragePermission() {
        if (!StoragePermissionHelper.hasStoragePermission(this)) {
            new MaterialAlertDialogBuilder(this)
                .setTitle("Storage Permission Required")
                .setMessage(StoragePermissionHelper.getPermissionExplanation())
                .setPositiveButton("Grant Permission", (dialog, which) -> {
                    StoragePermissionHelper.requestStoragePermission(this);
                })
                .setNegativeButton("Skip", (dialog, which) -> {
                    Toast.makeText(this, "Custom wallpapers will not be available without storage permission", Toast.LENGTH_LONG).show();
                })
                .show();
        } else {
            Log.d(TAG, "Storage permission already granted");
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

    private void setupDockRecyclerView() {
        dockRecyclerView.setHasFixedSize(true);
        dockRecyclerView.setItemViewCacheSize(12);
        dockRecyclerView.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        dockAdapter = new ModernDockAdapter(dockApps, this::launchApp);
        dockRecyclerView.setAdapter(dockAdapter);
        
        // Add spring animation to dock
        addSpringAnimationToView(dockRecyclerView);
    }

    private void setupHomeTilesRecyclerView() {
        if (quickAccessRecyclerView == null) {
            return;
        }
        quickAccessRecyclerView.setHasFixedSize(true);
        quickAccessRecyclerView.setItemViewCacheSize(16);
        quickAccessRecyclerView.setLayoutManager(new GridLayoutManager(this, calculateOptimalSpanCount()));
        homeTilesAdapter = new ModernAppAdapter(homeTileApps, this::launchApp);
        quickAccessRecyclerView.setAdapter(homeTilesAdapter);
        quickAccessRecyclerView.setVisibility(View.VISIBLE);
    }

    private void refreshHomeTilesFromPrefs() {
        if (allApps == null || homeTilesAdapter == null) {
            return;
        }
        SharedPreferences prefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
        Set<String> savedTiles = prefs.getStringSet(AppConfig.KEY_HOME_TILE_PACKAGES, null);
        List<AppInfo> updated = new ArrayList<>();
        if (savedTiles == null) {
            int limit = Math.min(allApps.size(), 8);
            for (int i = 0; i < limit; i++) {
                updated.add(allApps.get(i));
            }
        } else {
            for (AppInfo app : allApps) {
                if (savedTiles.contains(app.getPackageName())) {
                    updated.add(app);
                }
            }
        }
        homeTileApps = updated;
        homeTilesAdapter.updateApps(homeTileApps);
    }

    private void showCustomizeHomeTilesDialog() {
        if (allApps == null || allApps.isEmpty()) {
            Toast.makeText(this, "No apps available to pin", Toast.LENGTH_SHORT).show();
            return;
        }
        SharedPreferences prefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
        Set<String> current = new HashSet<>();
        for (AppInfo app : homeTileApps) {
            current.add(app.getPackageName());
        }

        String[] labels = new String[allApps.size()];
        boolean[] checked = new boolean[allApps.size()];
        for (int i = 0; i < allApps.size(); i++) {
            labels[i] = allApps.get(i).getLabel();
            checked[i] = current.contains(allApps.get(i).getPackageName());
        }

        new MaterialAlertDialogBuilder(this)
                .setTitle("Customize Home Screen Tiles")
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> {
                    String pkg = allApps.get(which).getPackageName();
                    if (isChecked) {
                        current.add(pkg);
                    } else {
                        current.remove(pkg);
                    }
                })
                .setPositiveButton("Save", (dialog, which) -> {
                    prefs.edit().putStringSet(AppConfig.KEY_HOME_TILE_PACKAGES, new HashSet<>(current)).apply();
                    refreshHomeTilesFromPrefs();
                    Toast.makeText(this, "Home screen tiles updated", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void setupAppsRecyclerView() {
        appsRecyclerView.setHasFixedSize(true);
        appsRecyclerView.setItemViewCacheSize(24);
        int spanCount = calculateOptimalSpanCount();
        GridLayoutManager gridLayoutManager = new GridLayoutManager(this, spanCount);
        appsRecyclerView.setLayoutManager(gridLayoutManager);
        
        appsAdapter = new ModernAppAdapter(filteredApps, this::launchApp);
        appsRecyclerView.setAdapter(appsAdapter);
    }

    private int calculateOptimalSpanCount() {
        android.content.res.Configuration config = getResources().getConfiguration();
        int widthDp = config.screenWidthDp;
        boolean isLandscape = config.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        if (widthDp >= 840) {
            return isLandscape ? 8 : 6;
        } else if (widthDp >= 600) {
            return isLandscape ? 7 : 5;
        } else {
            return isLandscape ? 6 : 4;
        }
    }

    @Override
    public void onConfigurationChanged(@NonNull android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        int span = calculateOptimalSpanCount();
        if (appsRecyclerView != null && appsRecyclerView.getLayoutManager() instanceof GridLayoutManager) {
            ((GridLayoutManager) appsRecyclerView.getLayoutManager()).setSpanCount(span);
        }
        if (quickAccessRecyclerView != null && quickAccessRecyclerView.getLayoutManager() instanceof GridLayoutManager) {
            ((GridLayoutManager) quickAccessRecyclerView.getLayoutManager()).setSpanCount(span);
        }
    }

    private void setupBottomSheet() {
        View appDrawerContainer = findViewById(R.id.appDrawerContainer);
        if (scrimView != null) {
            UiPolishUtils.applyFrostedGlass(scrimView, 20f, 0.85f);
        }
        bottomSheetBehavior = BottomSheetBehavior.from(appDrawerContainer);
        
        // ✅ Fix #1: Don't hide completely, use small peek height instead
        bottomSheetBehavior.setHideable(false);   // <- do NOT hide completely
        int peekHeight = (int) getResources().getDimension(R.dimen.bottom_sheet_peek_height_small);
        bottomSheetBehavior.setPeekHeight(peekHeight);    // 16dp is enough for the drag-handle
        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
        
        // ✅ Fix #3: Remove setSkipCollapsed to avoid unreachable state
        // bottomSheetBehavior.setSkipCollapsed(true); // <- REMOVED
        
        // Enable smooth dragging and improve performance
        bottomSheetBehavior.setDraggable(true);
        bottomSheetBehavior.setSaveFlags(BottomSheetBehavior.SAVE_ALL);
        
        // Add enhanced animation callbacks
        bottomSheetBehavior.addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback() {
            @Override
            public void onStateChanged(@NonNull View bottomSheet, int newState) {
                handleBottomSheetStateChange(newState);
                animateBottomSheetStateTransition(bottomSheet, newState);
            }

            @Override
            public void onSlide(@NonNull View bottomSheet, float slideOffset) {
                handleBottomSheetSlide(slideOffset);
                animateBottomSheetSlide(bottomSheet, slideOffset);
                float clamped = Math.max(0f, Math.min(1f, slideOffset));
                if (wallpaperImageView != null) {
                    float zoom = 1.0f + (0.06f * clamped);
                    wallpaperImageView.setScaleX(zoom);
                    wallpaperImageView.setScaleY(zoom);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        float radius = clamped * 32f;
                        if (radius > 0.5f) {
                            wallpaperImageView.setRenderEffect(
                                    android.graphics.RenderEffect.createBlurEffect(
                                            radius, radius, android.graphics.Shader.TileMode.CLAMP));
                        } else {
                            wallpaperImageView.setRenderEffect(null);
                        }
                    }
                }
                float clockAlpha = Math.max(0f, 1.0f - (clamped * 1.15f));
                float clockScale = 1.0f - (0.04f * clamped);
                if (bentoHeroRow != null) {
                    bentoHeroRow.setAlpha(clockAlpha);
                    bentoHeroRow.setScaleX(clockScale);
                    bentoHeroRow.setScaleY(clockScale);
                }
                if (atAGlancePill != null) {
                    atAGlancePill.setAlpha(clockAlpha);
                }
                if (telemetryPill != null) {
                    telemetryPill.setAlpha(clockAlpha);
                }
                if (homeSearchPill != null) {
                    homeSearchPill.setAlpha(clockAlpha);
                }
            }
        });
    }

    private void setupGestureHandling() {
        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            
            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                if (e1 != null && e2 != null) {
                    float deltaY = e2.getY() - e1.getY();
                    float deltaX = Math.abs(e2.getX() - e1.getX());
                    float velocityThreshold = Math.min(Math.abs(velocityY) / 1000f * 300f, 1000f);
                    
                    // Enhanced swipe up to open app drawer with velocity-based sensitivity
                    if (deltaY < -80 && deltaX < 250 && Math.abs(velocityY) > velocityThreshold) {
                        openAppDrawerWithVelocity(velocityY);
                        return true;
                    }
                    
                    // Enhanced swipe down to close app drawer with velocity-based sensitivity
                    if (deltaY > 80 && deltaX < 250 && Math.abs(velocityY) > velocityThreshold) {
                        closeAppDrawerWithVelocity(velocityY);
                        return true;
                    }
                }
                return false;
            }
            
            @Override
            public boolean onScroll(MotionEvent e1, MotionEvent e2, float distanceX, float distanceY) {
                // Handle smooth scroll gestures for finer control
                if (e1 != null && e2 != null && Math.abs(distanceX) < Math.abs(distanceY)) {
                    float deltaY = e2.getY() - e1.getY();
                    
                    // Provide visual feedback during scroll
                    if (bottomSheetBehavior != null) {
                        int currentState = bottomSheetBehavior.getState();
                        
                        // Only apply scroll resistance if appropriate
                        if (currentState == BottomSheetBehavior.STATE_COLLAPSED && deltaY < -50) {
                            // Subtle preview animation when starting to pull up
                            animatePreviewPullUp(Math.abs(deltaY));
                        } else if (currentState == BottomSheetBehavior.STATE_EXPANDED && deltaY > 50) {
                            // Subtle preview animation when starting to pull down
                            animatePreviewPullDown(deltaY);
                        }
                    }
                }
                return false;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                // Double tap to toggle wallpaper scrim
                toggleScrim();
                return true;
            }
            
            private int tapCount = 0;
            private long lastTapTime = 0;
            
            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                long currentTime = System.currentTimeMillis();
                if (currentTime - lastTapTime < 300) {
                    tapCount++;
                } else {
                    tapCount = 1;
                }
                lastTapTime = currentTime;
                
                // Triple tap to toggle theme
                if (tapCount >= 3) {
                    tapCount = 0;
                    themeManager.toggleTheme(ModernLauncherActivity.this, coordinatorLayout);
                    return true;
                }
                return false;
            }
        });

        // ✅ Fix #2: Let the BottomSheet see the event first
        coordinatorLayout.setOnTouchListener((v, event) -> {
            // 1. Give BottomSheet a chance first
            View sheet = findViewById(R.id.appDrawerContainer);
            if (sheet != null && bottomSheetBehavior.onTouchEvent(coordinatorLayout, sheet, event)) {
                return true;
            }
            // 2. Fall back to our own fling-to-open
            return gestureDetector.onTouchEvent(event);
        });
    }

    private void setupSearch() {
        appDrawerSearchEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                filterApps(s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private void setupTimeAndDate() {
        updateTimeAndDate();
        
        // Update time every minute
        mainHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                updateTimeAndDate();
                mainHandler.postDelayed(this, 60000);
            }
        }, 60000);
    }

    private void initializeTheme() {
        themeManager = ThemeManager.getInstance(this);
        
        themeManager.setThemeChangeListener((newTheme, isDark) -> {
            // Apply theme-aware animations after theme change
            mainHandler.postDelayed(() -> {
                applyThemeAwareAnimations();
            }, 500);
        });
        
        // Apply initial theme animations
        mainHandler.postDelayed(() -> {
            applyThemeAwareAnimations();
        }, 1000);
    }
    
    private void applyThemeAwareAnimations() {
        if (coordinatorLayout != null) {
            boolean isDark = themeManager.isDarkTheme();
            
            // Apply subtle glow to time display
            if (timeDisplay != null) {
                AdvancedAnimationUtils.animateGlowEffect(timeDisplay, 
                    themeManager.getPrimaryColor(), isDark);
            }
            
            // Apply shimmer to dock
            if (dockRecyclerView != null) {
                AdvancedAnimationUtils.animateShimmerEffect(dockRecyclerView.getParent() instanceof View ? 
                    (View) dockRecyclerView.getParent() : dockRecyclerView, isDark);
            }
            
            // Apply pulse effect to drag handle
            if (dragHandle != null) {
                AdvancedAnimationUtils.animatePulseEffect(dragHandle, 0.9f, 1.1f, 2000);
            }
        }
    }

    private void updateTimeAndDate() {
        Date currentDate = new Date();
        SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());
        SimpleDateFormat dayFormat = new SimpleDateFormat("EEEE", Locale.getDefault());
        SimpleDateFormat dateFormat = new SimpleDateFormat("MMMM dd, yyyy", Locale.getDefault());
        
        // Update new time/date displays
        if (dayDisplay != null) {
            dayDisplay.setText(dayFormat.format(currentDate).toUpperCase());
        }
        if (timeDisplay != null) {
            timeDisplay.setText(timeFormat.format(currentDate));
        }
        if (dateDisplay != null) {
            dateDisplay.setText(dateFormat.format(currentDate));
        }
        
        // Update legacy time/date displays if they exist
        if (timeText != null) {
            timeText.setText(timeFormat.format(currentDate));
        }
        if (dateText != null) {
            dateText.setText(new SimpleDateFormat("EEEE, MMMM dd", Locale.getDefault()).format(currentDate));
        }
    }

    private void updateDeviceTelemetry() {
        try {
            SharedPreferences prefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
            boolean adminActive = BrahmastraDeviceAdminReceiver.isAdminActive(this);
            boolean protectorActive = com.example.brahmastra.services.LockScreenProtectorService.isServiceEnabled(this);
            boolean allowWifi = prefs.getBoolean(AppConfig.KEY_ALLOW_USER_WIFI, false);
            boolean allowBt = prefs.getBoolean(AppConfig.KEY_ALLOW_USER_BLUETOOTH, false);

            if (textShieldAdminStatus != null) {
                textShieldAdminStatus.setText("• Device Admin: " + (adminActive ? "Active" : "Inactive"));
            }
            if (textShieldProtectorStatus != null) {
                textShieldProtectorStatus.setText("• Lock Guard: " + (protectorActive ? "Active" : "Off"));
            }
            if (textAtAGlanceBadge != null) {
                textAtAGlanceBadge.setText(adminActive ? "Kiosk Locked" : "Standard Mode");
            }
            if (textTelemetryWifi != null) {
                textTelemetryWifi.setText("Wi-Fi: " + (allowWifi ? "Allowed" : "Locked"));
                textTelemetryWifi.setTextColor(allowWifi ? 0xFFA7F3D0 : 0xFFFCA5A5);
            }
            if (textTelemetryBluetooth != null) {
                textTelemetryBluetooth.setText("BT: " + (allowBt ? "Allowed" : "Locked"));
                textTelemetryBluetooth.setTextColor(allowBt ? 0xFFA7F3D0 : 0xFFFCA5A5);
            }
            if (textTelemetryBattery != null) {
                android.os.BatteryManager bm = (android.os.BatteryManager) getSystemService(Context.BATTERY_SERVICE);
                int level = bm != null ? bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY) : -1;
                textTelemetryBattery.setText(level >= 0 ? ("Battery " + level + "%") : "Battery --%");
            }
        } catch (Exception e) {
            Log.w(TAG, "Error updating device telemetry", e);
        }
    }

    private void loadWallpaper() {
        // FIX: Validate wallpaperImageView before loading
        if (wallpaperImageView == null) {
            Log.e(TAG, "wallpaperImageView is null, cannot load wallpaper!");
            return;
        }
        
        // Ensure visibility before starting load
        wallpaperImageView.setVisibility(View.VISIBLE);
        wallpaperImageView.setAlpha(1.0f);
        wallpaperImageView.setScaleType(ImageView.ScaleType.CENTER_CROP);

        int selectedMaterialWallpaper = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE)
                .getInt(AppConfig.KEY_SELECTED_WALLPAPER, 0);
        if (selectedMaterialWallpaper != 0) {
            wallpaperImageView.setAlpha(0f);
            wallpaperImageView.setImageResource(selectedMaterialWallpaper);
            wallpaperImageView.animate().alpha(1.0f).setDuration(300).start();
            return;
        }
        
        backgroundExecutor.execute(() -> {
            try {
                // Use our custom WallpaperManager instead of system WallpaperManager
                com.example.brahmastra.utils.WallpaperManager customWallpaperManager = 
                    new com.example.brahmastra.utils.WallpaperManager(this);
                
                mainHandler.post(() -> {
                    try {
                        // Load wallpaper with fade animation
                        customWallpaperManager.loadWallpaperWithAnimation(wallpaperImageView, "fade");
                        Log.d(TAG, "Custom wallpaper loaded with animation successfully");
                    } catch (Exception e) {
                        Log.e(TAG, "Error in wallpaper animation", e);
                        // Fallback to direct load
                        try {
                            wallpaperImageView.setImageResource(R.drawable.custom_wallpaper);
                            wallpaperImageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                            animateWallpaperLoad();
                        } catch (Exception ex) {
                            Log.e(TAG, "Failed to set fallback wallpaper", ex);
                        }
                    }
                });
                
            } catch (Exception e) {
                Log.e(TAG, "Error loading custom wallpaper", e);
                // Fallback to default drawable
                mainHandler.post(() -> {
                    try {
                        wallpaperImageView.setImageResource(R.drawable.custom_wallpaper);
                        wallpaperImageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        animateWallpaperLoad();
                    } catch (Exception ex) {
                        Log.e(TAG, "Failed to set fallback wallpaper in catch block", ex);
                    }
                });
            }
        });
    }

    private void animateWallpaperLoad() {
        if (wallpaperImageView == null) {
            Log.e(TAG, "Cannot animate wallpaper load - ImageView is null");
            return;
        }
        
        // Ensure visibility and proper configuration
        wallpaperImageView.setVisibility(View.VISIBLE);
        wallpaperImageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        
        ObjectAnimator fadeIn = ObjectAnimator.ofFloat(wallpaperImageView, "alpha", 0f, 1f);
        fadeIn.setDuration(ANIMATION_DURATION);
        fadeIn.setInterpolator(new DecelerateInterpolator());
        fadeIn.start();
        
        Log.d(TAG, "Wallpaper load animation started");
    }

    private String buildAppsConfigSignature() {
        SharedPreferences prefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
        boolean showAll = prefs.getBoolean(AppConfig.KEY_SHOW_ALL_APPS, false);
        Set<String> custom = prefs.getStringSet(AppConfig.KEY_WHITELISTED_APPS, null);
        return showAll + "|" + (custom != null ? custom.hashCode() : 0);
    }

    private void loadApps() {
        lastAppsConfigSignature = buildAppsConfigSignature();
        backgroundExecutor.execute(() -> {
            List<AppInfo> apps = getWhitelistedApps();
            
            mainHandler.post(() -> {
                allApps.clear();
                allApps.addAll(apps);
                
                filteredApps.clear();
                filteredApps.addAll(apps);
                
                setupDockApps();
                
                appsAdapter.updateApps(filteredApps);
                dockAdapter.updateDockApps(dockApps);
                refreshHomeTilesFromPrefs();
                
                animateAppsLoad();
            });
        });
    }
    
    private List<AppInfo> getWhitelistedApps() {
        List<AppInfo> apps = new ArrayList<>();
        PackageManager pm = getPackageManager();
        SharedPreferences prefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
        boolean showAllApps = prefs.getBoolean(AppConfig.KEY_SHOW_ALL_APPS, false);

        if (showAllApps) {
            Intent mainIntent = new Intent(Intent.ACTION_MAIN);
            mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> resolveInfos = pm.queryIntentActivities(mainIntent, 0);
            Set<String> seen = new HashSet<>();
            for (ResolveInfo ri : resolveInfos) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(getPackageName()) || seen.contains(pkg)) continue;
                seen.add(pkg);
                try {
                    String label = resolveCustomAppLabel(pkg, ri.loadLabel(pm).toString());
                    Drawable icon = com.example.brahmastra.utils.IconCache.getOrLoad(pm, pkg);
                    if (icon == null) icon = ri.loadIcon(pm);
                    apps.add(new AppInfo(pkg, label, icon));
                } catch (Exception e) {
                    Log.w(TAG, "Error loading app " + pkg, e);
                }
            }
        } else {
            Set<String> customWhitelist = prefs.getStringSet(AppConfig.KEY_WHITELISTED_APPS, null);
            List<String> targetPackages = new ArrayList<>();
            if (customWhitelist != null) {
                targetPackages.addAll(customWhitelist);
            } else {
                Collections.addAll(targetPackages, ALLOWED_PACKAGES);
            }

            for (String packageName : targetPackages) {
                if (packageName.equals(getPackageName())) continue;
                try {
                    ApplicationInfo appInfo = pm.getApplicationInfo(packageName, 0);
                    Drawable appIcon = com.example.brahmastra.utils.IconCache.getOrLoad(pm, packageName);
                    if (appIcon == null) appIcon = pm.getApplicationIcon(appInfo);
                    String appLabel = resolveCustomAppLabel(packageName, pm.getApplicationLabel(appInfo).toString());
                    apps.add(new AppInfo(packageName, appLabel, appIcon));
                } catch (PackageManager.NameNotFoundException e) {
                    Log.d(TAG, "App not installed, skipping: " + packageName);
                } catch (Exception e) {
                    Log.e(TAG, "Error loading app info for " + packageName, e);
                }
            }
        }

        Collections.sort(apps, (a, b) -> a.getLabel().compareToIgnoreCase(b.getLabel()));
        return apps;
    }

    private String resolveCustomAppLabel(String packageName, String fallbackLabel) {
        switch (packageName) {
            case "com.fighterchecks":
            case "com.anudarshan":
                return "Anudarshan";
            case "com.loomswire":
                return "LoomsWire";
            case "com.su30":
                return "SU30";
            case "com.sec.android.app.popupcalculator":
                return "Calculator";
            case "com.sec.android.app.clockpackage":
                return "Clock";
            case "com.petrol":
                return "Petrol";
            case "com.podocument":
                return "PO Documents";
            default:
                return fallbackLabel;
        }
    }
    
    private String getDisplayName(String packageName) {
        switch (packageName) {
            case "com.fighterchecks":
                return "Anudarshan";
            case "com.loomswire":
                return "LoomsWire";
            case "com.su30":
                return "SU30";
            case "com.sec.android.app.popupcalculator":
                return "Calculator";
            case "com.sec.android.app.clockpackage":
                return "Clock";
            case "com.petrol":
                return "Petrol";
            case "com.podocument":
                return "PO Documents";
            default:
                return packageName;
        }
    }

    private List<AppInfo> getInstalledApps() {
        List<AppInfo> apps = new ArrayList<>();
        PackageManager pm = getPackageManager();
        
        Intent intent = new Intent(Intent.ACTION_MAIN, null);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolveInfos = pm.queryIntentActivities(intent, 0);
        
        for (ResolveInfo resolveInfo : resolveInfos) {
            ApplicationInfo appInfo = resolveInfo.activityInfo.applicationInfo;
            
            // Skip system apps if needed
            if ((appInfo.flags & ApplicationInfo.FLAG_SYSTEM) == 0 || isEssentialSystemApp(appInfo.packageName)) {
                String appName = resolveInfo.loadLabel(pm).toString();
                Drawable appIcon = resolveInfo.loadIcon(pm);
                String packageName = appInfo.packageName;
                
                apps.add(new AppInfo(packageName, appName, appIcon));
            }
        }
        
        Collections.sort(apps, (a, b) -> a.getLabel().compareToIgnoreCase(b.getLabel()));
        return apps;
    }

    private boolean isEssentialSystemApp(String packageName) {
        return packageName.equals("com.android.settings") ||
               packageName.equals("com.android.camera2") ||
               packageName.equals("com.android.gallery3d") ||
               packageName.equals("com.android.contacts") ||
               packageName.equals("com.android.dialer");
    }

    private void setupDockApps() {
        dockApps.clear();
        
        // Add most used apps or predefined apps to dock
        String[] dockPackages = {
            "com.android.dialer",
            "com.android.mms",
            "com.android.camera2",
            "com.android.settings",
            "com.android.gallery3d"
        };
        
        for (String packageName : dockPackages) {
            for (AppInfo app : allApps) {
                if (app.getPackageName().equals(packageName)) {
                    dockApps.add(app);
                    break;
                }
            }
            if (dockApps.size() >= 5) break; // Limit dock to 5 apps
        }
    }

    private void filterApps(String query) {
        filteredApps.clear();
        
        if (query.trim().isEmpty()) {
            filteredApps.addAll(allApps);
        } else {
            String lowerQuery = query.toLowerCase();
            for (AppInfo app : allApps) {
                if (app.getLabel().toLowerCase().contains(lowerQuery)) {
                    filteredApps.add(app);
                }
            }
        }
        
        appsAdapter.updateApps(filteredApps);
        animateAppsFilter();
    }

    private void animateAppsFilter() {
        appsRecyclerView.animate()
            .scaleX(0.95f)
            .scaleY(0.95f)
            .setDuration(100)
            .withEndAction(() -> {
                appsRecyclerView.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(200)
                    .setInterpolator(new OvershootInterpolator(1.2f))
                    .start();
            })
            .start();
    }

    private void animateAppsLoad() {
        appsRecyclerView.setAlpha(0f);
        appsRecyclerView.setTranslationY(50f);
        
        appsRecyclerView.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(ANIMATION_DURATION)
            .setInterpolator(new DecelerateInterpolator())
            .start();
            
        dockRecyclerView.setAlpha(0f);
        dockRecyclerView.setTranslationY(100f);
        
        dockRecyclerView.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(ANIMATION_DURATION)
            .setStartDelay(100)
            .setInterpolator(new DecelerateInterpolator())
            .start();
    }

    private void openAppDrawer() {
        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        animateScrimInWithSpring();
    }

    private void closeAppDrawer() {
        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
        animateScrimOutWithSpring();
    }
    
    /**
     * Close app drawer with enhanced animation
     */
    private void closeAppDrawerWithAnimation() {
        // Add smooth closing animation
        View appDrawerContainer = findViewById(R.id.appDrawerContainer);
        if (appDrawerContainer != null) {
            // Animate the drawer sliding down with spring physics
            SpringAnimation slideDown = new SpringAnimation(appDrawerContainer, DynamicAnimation.TRANSLATION_Y, 100f);
            SpringForce springForce = new SpringForce(100f)
                    .setStiffness(SPRING_STIFFNESS * 0.8f)
                    .setDampingRatio(SPRING_DAMPING * 1.2f);
            slideDown.setSpring(springForce);
            
            // Add scale animation for more visual appeal
            SpringAnimation scaleDown = new SpringAnimation(appDrawerContainer, DynamicAnimation.SCALE_Y, 0.95f);
            scaleDown.setSpring(springForce);
            
            slideDown.addEndListener((animation, canceled, value, velocity) -> {
                if (!canceled) {
                // Actually close the bottom sheet
                    bottomSheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
                    // Reset position
                    appDrawerContainer.setTranslationY(0f);
                    appDrawerContainer.setScaleY(1.0f);
                }
            });
            
            slideDown.start();
            scaleDown.start();
            
            // Animate scrim out
            animateScrimOutWithSpring();
        } else {
            // Fallback to regular close
            closeAppDrawer();
        }
    }

    private void handleBottomSheetStateChange(int newState) {
        switch (newState) {
            case BottomSheetBehavior.STATE_EXPANDED:
                appDrawerSearchEditText.requestFocus();
                break;
            case BottomSheetBehavior.STATE_COLLAPSED:
                appDrawerSearchEditText.clearFocus();
                appDrawerSearchEditText.setText("");
                break;
        }
    }

    private void handleBottomSheetSlide(float slideOffset) {
        // Animate scrim opacity based on slide offset
        scrimView.setAlpha(slideOffset * 0.5f);
        scrimView.setVisibility(slideOffset > 0 ? View.VISIBLE : View.GONE);
        
        // Animate drag handle
        float rotation = slideOffset * 180f;
        dragHandle.setRotation(rotation);
    }

    private void animateScrimIn() {
        scrimView.setVisibility(View.VISIBLE);
        scrimView.animate()
            .alpha(0.5f)
            .setDuration(ANIMATION_DURATION)
            .setInterpolator(new DecelerateInterpolator())
            .start();
    }

    private void animateScrimOut() {
        scrimView.animate()
            .alpha(0f)
            .setDuration(ANIMATION_DURATION)
            .setInterpolator(new DecelerateInterpolator())
            .withEndAction(() -> scrimView.setVisibility(View.GONE))
            .start();
    }

    private void toggleScrim() {
        if (scrimView.getVisibility() == View.VISIBLE && scrimView.getAlpha() > 0) {
            animateScrimOut();
        } else {
            animateScrimIn();
        }
    }

    private void addSpringAnimationToView(View view) {
        view.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    createSpringAnimation(v, DynamicAnimation.SCALE_X, 0.95f).start();
                    createSpringAnimation(v, DynamicAnimation.SCALE_Y, 0.95f).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    createSpringAnimation(v, DynamicAnimation.SCALE_X, 1f).start();
                    createSpringAnimation(v, DynamicAnimation.SCALE_Y, 1f).start();
                    break;
            }
            return false;
        });
    }

    private SpringAnimation createSpringAnimation(View view, DynamicAnimation.ViewProperty property, float finalPosition) {
        SpringAnimation animation = new SpringAnimation(view, property, finalPosition);
        SpringForce springForce = new SpringForce(finalPosition);
        springForce.setStiffness(SPRING_STIFFNESS);
        springForce.setDampingRatio(SPRING_DAMPING);
        animation.setSpring(springForce);
        return animation;
    }

    private void launchApp(AppInfo appInfo) {
        boolean allowUserSettings = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE)
                .getBoolean(AppConfig.KEY_ALLOW_USER_SETTINGS, false);
        if ("com.android.settings".equals(appInfo.getPackageName())
                && !allowUserSettings
                && (sessionManager == null || !sessionManager.isAdmin())) {
            promptAdminPasswordForSettings(appInfo);
            return;
        }
        launchAppInternal(appInfo);
    }

    private void promptAdminPasswordForSettings(AppInfo settingsApp) {
        EditText passwordInput = new EditText(this);
        passwordInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passwordInput.setHint("Admin Password");
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        passwordInput.setPadding(pad, pad, pad, pad);

        new MaterialAlertDialogBuilder(this)
                .setTitle("Settings Locked")
                .setMessage("Enter Admin password to access Device Settings:")
                .setView(passwordInput)
                .setPositiveButton("Unlock", (dialog, which) -> {
                    String entered = passwordInput.getText() != null ? passwordInput.getText().toString().trim() : "";
                    if (SecureCredentialManager.verifyAdminPassword(this, entered)) {
                        getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE)
                                .edit()
                                .putLong(AppConfig.KEY_SETTINGS_UNLOCKED_UNTIL,
                                        System.currentTimeMillis() + AppConfig.SETTINGS_UNLOCK_DURATION_MS)
                                .apply();
                        launchAppInternal(settingsApp);
                    } else {
                        com.example.brahmastra.utils.SecurityAuditLogger.log(this, "SETTINGS_UNLOCK_FAILED", "Incorrect Admin password");
                        Toast.makeText(this, "Incorrect Admin password", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void launchAppInternal(AppInfo appInfo) {
        try {
            PackageManager pm = getPackageManager();
            Intent intent = pm.getLaunchIntentForPackage(appInfo.getPackageName());
            
            if (intent != null) {
                startActivity(intent);
                
                // Add launch animation
                overridePendingTransition(R.anim.slide_up_fade_in, android.R.anim.fade_out);
                
                // Close app drawer if open with animation
                if (bottomSheetBehavior.getState() == BottomSheetBehavior.STATE_EXPANDED) {
                    closeAppDrawerWithAnimation();
                }
                
                Toast.makeText(this, "Launching " + appInfo.getLabel(), Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Cannot launch " + appInfo.getLabel(), Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error launching app: " + appInfo.getPackageName(), e);
            Toast.makeText(this, "Error launching app", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onBackPressed() {
        if (bottomSheetBehavior.getState() == BottomSheetBehavior.STATE_EXPANDED) {
            closeAppDrawerWithAnimation();
        } else {
            // Animate back to home screen
            animateBackToHome();
        }
    }
    
    @Override
    public boolean onKeyDown(int keyCode, android.view.KeyEvent event) {
        return super.onKeyDown(keyCode, event);
    }

    // Track if overlay permission warning has been shown
    private static boolean overlayPermissionWarningShown = false;
    private static boolean guidedPermissionWizardShown = false;
    
    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        
        if (requestCode == StoragePermissionHelper.PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "Storage permission granted, reloading wallpaper");
                Toast.makeText(this, "Permission granted! Loading wallpaper...", Toast.LENGTH_SHORT).show();
                // Reload wallpaper now that we have permission
                loadWallpaper();
            } else {
                Log.w(TAG, "Storage permission denied");
                Toast.makeText(this, "Permission denied. Custom wallpapers won't be available.", Toast.LENGTH_LONG).show();
            }
        }
    }
    
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        
        if (requestCode == StoragePermissionHelper.MANAGE_STORAGE_REQUEST_CODE) {
            if (StoragePermissionHelper.hasStoragePermission(this)) {
                Log.d(TAG, "Manage storage permission granted, reloading wallpaper");
                Toast.makeText(this, "Permission granted! Loading wallpaper...", Toast.LENGTH_SHORT).show();
                loadWallpaper();
            } else {
                Log.w(TAG, "Manage storage permission denied");
                Toast.makeText(this, "Permission denied. Custom wallpapers won't be available.", Toast.LENGTH_LONG).show();
            }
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
        updateDeviceTelemetry();
        String currentSig = buildAppsConfigSignature();
        if (!currentSig.equals(lastAppsConfigSignature)) {
            lastAppsConfigSignature = currentSig;
            loadApps();
        }

        // Runtime root/debugger integrity check
        if (SecurityIntegrityChecker.isDeviceCompromised(this)) {
            Log.e(TAG, "Device integrity compromise detected");
            com.example.brahmastra.utils.SecurityAuditLogger.log(this, "TAMPER_DETECTED", "Root or debugger detected");
            if (BrahmastraDeviceAdminReceiver.isAdminActive(this)) {
                BrahmastraDeviceAdminReceiver.lockDevice(this);
                return;
            }
        }
        com.example.brahmastra.managers.MdmPolicySyncManager.applyManagedRestrictions(this);
        if (!guidedPermissionWizardShown) {
            guidedPermissionWizardShown = true;
            com.example.brahmastra.managers.PermissionManager pm = new com.example.brahmastra.managers.PermissionManager(this);
            com.example.brahmastra.managers.PermissionManager.PermissionCheckResult check = pm.checkFullPermissions();
            if (!check.hasAllPermissions()) {
                pm.showGuidedPermissionWizard(this);
            }
        }

        // Enter OS-level Lock Task mode when permitted (Device Owner)
        try {
            DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
            if (dpm != null && dpm.isLockTaskPermitted(getPackageName())) {
                startLockTask();
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not start LockTask mode: " + e.getMessage());
        }
        
        // ✅ Fix: Only check and warn about overlay permission once per session, not on every resume
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            // Only show warning once per app session to avoid annoying the user
            if (!overlayPermissionWarningShown) {
                overlayPermissionWarningShown = true;
                Log.w(TAG, "Overlay permission not granted - kiosk mode may be limited");
                
                // Show dialog instead of toast for better UX
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    checkAndRequestOverlayPermission();
                }, 1000);
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Settings.canDrawOverlays(this)) {
            // Permission was granted, reset the flag and start service if needed
            overlayPermissionWarningShown = false;
            startOverlayService();
        }
        
        StatusBarController.hideWhenReady(this);
        updateTimeAndDate();
        
        // Check and refresh wallpaper if changed
        refreshWallpaperIfChanged();
    }
    
    @Override
    protected void onPause() {
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        
        if (backgroundExecutor != null) {
            backgroundExecutor.shutdown();
        }
        if (mainHandler != null) {
            mainHandler.removeCallbacksAndMessages(null);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            StatusBarController.hideWhenReady(this);
        }
    }
    
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
    }
    
    /**
     * Enhanced animation for bottom sheet state transitions
     */
    private void animateBottomSheetStateTransition(View bottomSheet, int newState) {
        boolean isDark = themeManager != null && themeManager.isDarkTheme();
        
        switch (newState) {
            case BottomSheetBehavior.STATE_EXPANDED:
                // Add spring animations when fully expanded
                createSpringAnimation(bottomSheet, DynamicAnimation.SCALE_X, 1.0f).start();
                createSpringAnimation(bottomSheet, DynamicAnimation.SCALE_Y, 1.0f).start();
                
                // Animate apps with stagger effect
                if (appsRecyclerView != null) {
                    AdvancedAnimationUtils.animateWaveEffect(
                        new View[]{appsRecyclerView, appDrawerSearchEditText}, 100, 50
                    );
                }
                break;
                
            case BottomSheetBehavior.STATE_COLLAPSED:
                // Gentle bounce effect when collapsed
                bottomSheet.animate()
                    .scaleY(0.98f)
                    .setDuration(150)
                    .withEndAction(() -> {

                        
                        bottomSheet.animate()
                            .scaleY(1.0f)
                            .setDuration(150)
                            .setInterpolator(new OvershootInterpolator(1.2f))
                            .start();
                    })
                    .start();
                break;
        }
    }
    
    /**
     * Animate back to home screen
     */
    private void animateBackToHome() {
        try {
            // Create a smooth transition back to home screen
            Intent intent = new Intent(this, HomeScreenActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            
            startActivity(intent);
            overridePendingTransition(R.anim.fade_in, R.anim.morph_transition);
            
            Log.d(TAG, "Animated back to home screen");
        } catch (Exception e) {
            Log.e(TAG, "Error animating back to home", e);
            finish();
        }
    }
    
    /**
     * Enhanced animation for bottom sheet state transitions
     */
    private void animateBottomSheetSlide(View bottomSheet, float slideOffset) {
        // Enhanced scrim with blur simulation
        View appDrawerScrim = findViewById(R.id.appDrawerScrim);
        if (appDrawerScrim != null) {
            float scrimAlpha = Math.min(slideOffset * 0.6f, 0.6f);
            appDrawerScrim.setAlpha(scrimAlpha);
            appDrawerScrim.setVisibility(slideOffset > 0 ? View.VISIBLE : View.GONE);
        }
        
        // Dynamic corner radius effect simulation
        float cornerScale = 1.0f - (slideOffset * 0.1f);
        bottomSheet.setScaleX(Math.max(cornerScale, 0.9f));
        
        // Note: BottomSheetDragHandleView handles its own animations
        // Smooth drag handle rotation with easing (if using custom handle)
        if (dragHandle != null) {
            // Light animation effects that work well with Material drag handle
            float handleAlpha = 0.6f + (slideOffset * 0.4f); // Fade in as drawer opens
            dragHandle.setAlpha(handleAlpha);
        }
        
        // Parallax effect for background elements
        if (wallpaperImageView != null && slideOffset > 0) {
            float parallaxOffset = slideOffset * 20f;
            wallpaperImageView.setTranslationY(-parallaxOffset);
            wallpaperImageView.setScaleX(1.0f + slideOffset * 0.05f);
            wallpaperImageView.setScaleY(1.0f + slideOffset * 0.05f);
        }
        
        // Dynamic content opacity
        if (appsRecyclerView != null) {
            float contentAlpha = Math.max(0.3f, slideOffset);
            appsRecyclerView.setAlpha(contentAlpha);
        }
        
        // Search bar transformation
        if (appDrawerSearchEditText != null) {
            float searchScale = 0.9f + (slideOffset * 0.1f);
            appDrawerSearchEditText.setScaleX(searchScale);
            appDrawerSearchEditText.setScaleY(searchScale);
        }
    }
    
    /**
     * Enhanced scrim animation with spring physics for app drawer opening
     */
    private void animateScrimInWithSpring() {
        scrimView.setVisibility(View.VISIBLE);
        
        // Use spring animation for smoother scrim fade-in
        SpringAnimation scrimSpringAnimation = new SpringAnimation(scrimView, DynamicAnimation.ALPHA, 0.6f);
        SpringForce springForce = new SpringForce(0.6f);
        springForce.setStiffness(SPRING_STIFFNESS * 0.7f); // Slightly softer for scrim
        springForce.setDampingRatio(SPRING_DAMPING * 1.2f); // More damping for smoother fade
        scrimSpringAnimation.setSpring(springForce);
        scrimSpringAnimation.start();
        
        // Add backdrop blur simulation with scale animation
        View appDrawerScrim = findViewById(R.id.appDrawerScrim);
        if (appDrawerScrim != null) {
            appDrawerScrim.setVisibility(View.VISIBLE);
            SpringAnimation blurScrimAnimation = new SpringAnimation(appDrawerScrim, DynamicAnimation.ALPHA, 0.7f);
            SpringForce blurSpring = new SpringForce(0.7f);
            blurSpring.setStiffness(SPRING_STIFFNESS * 0.6f);
            blurSpring.setDampingRatio(SPRING_DAMPING);
            blurScrimAnimation.setSpring(blurSpring);
            blurScrimAnimation.start();
        }
        
        // Animate wallpaper with subtle zoom for depth effect
        if (wallpaperImageView != null) {
            SpringAnimation wallpaperScale = new SpringAnimation(wallpaperImageView, DynamicAnimation.SCALE_X, 1.05f);
            SpringForce wallpaperSpring = new SpringForce(1.05f);
            wallpaperSpring.setStiffness(SPRING_STIFFNESS * 0.5f);
            wallpaperSpring.setDampingRatio(SPRING_DAMPING * 1.5f);
            wallpaperScale.setSpring(wallpaperSpring);
            wallpaperScale.start();
            
            SpringAnimation wallpaperScaleY = new SpringAnimation(wallpaperImageView, DynamicAnimation.SCALE_Y, 1.05f);
            wallpaperScaleY.setSpring(wallpaperSpring);
            wallpaperScaleY.start();
        }
    }
    
    /**
     * Enhanced scrim animation with spring physics for app drawer closing
     */
    private void animateScrimOutWithSpring() {
        // Spring animation for scrim fade-out
        SpringAnimation scrimSpringAnimation = new SpringAnimation(scrimView, DynamicAnimation.ALPHA, 0f);
        SpringForce springForce = new SpringForce(0f);
        springForce.setStiffness(SPRING_STIFFNESS);
        springForce.setDampingRatio(SPRING_DAMPING);
        scrimSpringAnimation.setSpring(springForce);
        
        scrimSpringAnimation.addEndListener((animation, canceled, value, velocity) -> {
            if (!canceled) {
                scrimView.setVisibility(View.GONE);
            }
        });
        
        scrimSpringAnimation.start();
        
        // Animate backdrop blur scrim out
        View appDrawerScrim = findViewById(R.id.appDrawerScrim);
        if (appDrawerScrim != null) {
            SpringAnimation blurScrimAnimation = new SpringAnimation(appDrawerScrim, DynamicAnimation.ALPHA, 0f);
            SpringForce blurSpring = new SpringForce(0f);
            blurSpring.setStiffness(SPRING_STIFFNESS);
            blurSpring.setDampingRatio(SPRING_DAMPING);
            blurScrimAnimation.setSpring(blurSpring);
            
            blurScrimAnimation.addEndListener((animation, canceled, value, velocity) -> {
                if (!canceled) {
                    appDrawerScrim.setVisibility(View.GONE);
                }
            });
            
            blurScrimAnimation.start();
        }
        
        // Reset wallpaper scale
        if (wallpaperImageView != null) {
            SpringAnimation wallpaperScaleReset = new SpringAnimation(wallpaperImageView, DynamicAnimation.SCALE_X, 1.0f);
            SpringForce wallpaperSpring = new SpringForce(1.0f);
            wallpaperSpring.setStiffness(SPRING_STIFFNESS * 0.8f);
            wallpaperSpring.setDampingRatio(SPRING_DAMPING);
            wallpaperScaleReset.setSpring(wallpaperSpring);
            wallpaperScaleReset.start();
            
            SpringAnimation wallpaperScaleYReset = new SpringAnimation(wallpaperImageView, DynamicAnimation.SCALE_Y, 1.0f);
            wallpaperScaleYReset.setSpring(wallpaperSpring);
            wallpaperScaleYReset.start();
        }
    }
    
    /**
     * Opens app drawer with velocity-based animation for more natural feel
     */
    private void openAppDrawerWithVelocity(float velocityY) {
        // Calculate animation speed based on velocity
        float velocityFactor = Math.min(Math.abs(velocityY) / 2000f, 2.0f);
        
        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        
        // Animate with velocity-aware timing
        animateScrimInWithVelocity(velocityFactor);
        
        // BottomSheetDragHandleView handles its own momentum effects
    }
    
    /**
     * Closes app drawer with velocity-based animation
     */
    private void closeAppDrawerWithVelocity(float velocityY) {
        // Calculate animation speed based on velocity
        float velocityFactor = Math.min(Math.abs(velocityY) / 2000f, 2.0f);
        
        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);
        
        // Animate with velocity-aware timing
        animateScrimOutWithVelocity(velocityFactor);
        
        // BottomSheetDragHandleView handles its own momentum effects
    }
    
    /**
     * Velocity-aware scrim in animation
     */
    private void animateScrimInWithVelocity(float velocityFactor) {
        scrimView.setVisibility(View.VISIBLE);
        
        SpringAnimation scrimAnimation = new SpringAnimation(scrimView, DynamicAnimation.ALPHA, 0.6f);
        SpringForce spring = new SpringForce(0.6f);
        spring.setStiffness(SPRING_STIFFNESS * 0.7f * velocityFactor);
        spring.setDampingRatio(SPRING_DAMPING * (2.0f - velocityFactor));
        scrimAnimation.setSpring(spring);
        scrimAnimation.start();
        
        // Backdrop scrim
        View appDrawerScrim = findViewById(R.id.appDrawerScrim);
        if (appDrawerScrim != null) {
            appDrawerScrim.setVisibility(View.VISIBLE);
            SpringAnimation blurAnimation = new SpringAnimation(appDrawerScrim, DynamicAnimation.ALPHA, 0.7f);
            SpringForce blurSpring = new SpringForce(0.7f);
            blurSpring.setStiffness(SPRING_STIFFNESS * 0.6f * velocityFactor);
            blurSpring.setDampingRatio(SPRING_DAMPING);
            blurAnimation.setSpring(blurSpring);
            blurAnimation.start();
        }
    }
    
    /**
     * Velocity-aware scrim out animation
     */
    private void animateScrimOutWithVelocity(float velocityFactor) {
        SpringAnimation scrimAnimation = new SpringAnimation(scrimView, DynamicAnimation.ALPHA, 0f);
        SpringForce spring = new SpringForce(0f);
        spring.setStiffness(SPRING_STIFFNESS * velocityFactor);
        spring.setDampingRatio(SPRING_DAMPING);
        scrimAnimation.setSpring(spring);
        
        scrimAnimation.addEndListener((animation, canceled, value, velocity) -> {
            if (!canceled) scrimView.setVisibility(View.GONE);
        });
        
        scrimAnimation.start();
        
        // Backdrop scrim
        View appDrawerScrim = findViewById(R.id.appDrawerScrim);
        if (appDrawerScrim != null) {
            SpringAnimation blurAnimation = new SpringAnimation(appDrawerScrim, DynamicAnimation.ALPHA, 0f);
            SpringForce blurSpring = new SpringForce(0f);
            blurSpring.setStiffness(SPRING_STIFFNESS * velocityFactor);
            blurSpring.setDampingRatio(SPRING_DAMPING);
            blurAnimation.setSpring(blurSpring);
            
            blurAnimation.addEndListener((animation, canceled, value, velocity) -> {
                if (!canceled) appDrawerScrim.setVisibility(View.GONE);
            });
            
            blurAnimation.start();
        }
    }
    
    /**
     * Preview animation when user starts pulling up
     */
    private void animatePreviewPullUp(float pullDistance) {
        if (dragHandle != null) {
            float previewScale = 1.0f + Math.min(pullDistance / 300f, 0.3f);
            float previewRotation = Math.min(pullDistance / 2f, 45f);
            
            dragHandle.animate()
                .scaleX(previewScale)
                .scaleY(previewScale)
                .rotation(previewRotation)
                .setDuration(50)
                .setInterpolator(new DecelerateInterpolator())
                .start();
        }
        
        // Subtle scrim preview
        if (scrimView != null) {
            float previewAlpha = Math.min(pullDistance / 500f * 0.2f, 0.2f);
            scrimView.setVisibility(View.VISIBLE);
            scrimView.setAlpha(previewAlpha);
        }
    }
    
    /**
     * Preview animation when user starts pulling down
     */
    private void animatePreviewPullDown(float pullDistance) {
        if (dragHandle != null) {
            float previewScale = 1.2f - Math.min(pullDistance / 300f, 0.2f);
            float previewRotation = 180f - Math.min(pullDistance / 2f, 45f);
            
            dragHandle.animate()
                .scaleX(previewScale)
                .scaleY(previewScale)
                .rotation(previewRotation)
                .setDuration(50)
                .setInterpolator(new DecelerateInterpolator())
                .start();
        }
        
        // Reduce scrim opacity as preview
        if (scrimView != null && scrimView.getAlpha() > 0) {
            float previewAlpha = Math.max(scrimView.getAlpha() - pullDistance / 500f * 0.1f, 0f);
            scrimView.setAlpha(previewAlpha);
        }
    }
    
    /**
     * Refresh wallpaper if it has changed in Downloads folder
     */
    private void refreshWallpaperIfChanged() {
        backgroundExecutor.execute(() -> {
            try {
                com.example.brahmastra.utils.WallpaperManager customWallpaperManager = 
                    new com.example.brahmastra.utils.WallpaperManager(this);
                
                if (customWallpaperManager.hasWallpaperChanged()) {
                    Log.d(TAG, "Wallpaper has changed, refreshing...");
                    mainHandler.post(() -> {
                        customWallpaperManager.loadWallpaperWithAnimation(wallpaperImageView, "fade");
                        Toast.makeText(this, "Wallpaper updated", Toast.LENGTH_SHORT).show();
                    });
                }
            } catch (Exception e) {
                Log.e(TAG, "Error checking wallpaper changes", e);
            }
        });
    }
    
}
