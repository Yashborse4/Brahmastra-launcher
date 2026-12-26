package com.example.brahmastra;

import android.app.ActivityOptions;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.BackEventCompat;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.CompositePageTransformer;
import androidx.viewpager2.widget.MarginPageTransformer;
import androidx.viewpager2.widget.ViewPager2;

import com.example.brahmastra.adapters.HomePagerAdapter;
import com.example.brahmastra.adapters.ModernAppAdapter;
import com.example.brahmastra.adapters.ModernDockAdapter;
import com.example.brahmastra.adapters.SuggestedAppsAdapter;
import com.example.brahmastra.managers.MdmPolicySyncManager;
import com.example.brahmastra.managers.PermissionManager;
import com.example.brahmastra.models.AppInfo;
import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;
import com.example.brahmastra.services.KioskPersistenceService;
import com.example.brahmastra.services.OverlayService;
import com.example.brahmastra.sheets.AppContextBottomSheet;
import com.example.brahmastra.sheets.HomeOptionsBottomSheet;
import com.example.brahmastra.sheets.WidgetPickerBottomSheet;
import com.example.brahmastra.utils.AdvancedAnimationUtils;
import com.example.brahmastra.utils.AppUsageTracker;
import com.example.brahmastra.utils.DynamicColorApplier;
import com.example.brahmastra.utils.IconCache;
import com.example.brahmastra.utils.LauncherPreferences;
import com.example.brahmastra.utils.MonetColorScheme;
import com.example.brahmastra.utils.PermissionUtils;
import com.example.brahmastra.utils.SecurityAuditLogger;
import com.example.brahmastra.utils.SecurityIntegrityChecker;
import com.example.brahmastra.utils.SessionManager;
import com.example.brahmastra.utils.StatusBarController;
import com.example.brahmastra.utils.StoragePermissionHelper;
import com.example.brahmastra.utils.ThemeHelper;
import com.example.brahmastra.utils.ThemedIconHelper;
import com.example.brahmastra.utils.UiPolishUtils;
import com.example.brahmastra.utils.WallpaperPresetRegistry;
import com.example.brahmastra.views.AlphabetFastScrollerView;
import com.example.brahmastra.views.AtAGlanceView;
import com.example.brahmastra.views.PageIndicatorView;
import com.example.brahmastra.widgets.WidgetRegistry;
import com.example.brahmastra.widgets.WidgetSlotHost;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ModernLauncherActivity extends BaseKioskActivity {

    private static final String TAG = "ModernLauncherActivity";
    private static final String KEY_HOME_TILE_KNOWN_PACKAGES = "home_tile_known_packages";

    // Views - Home
    private CoordinatorLayout coordinatorLayout;
    private ImageView wallpaperImageView;
    private View wallpaperScrim;
    private View mainContentContainer;
    private AtAGlanceView atAGlanceView;
    private ViewPager2 homeViewPager;
    private PageIndicatorView homePageIndicator;
    private View homeSearchPill;
    private ImageButton btnWallpaperShortcut;
    private View dockContainer;
    private RecyclerView dockRecyclerView;

    // Views - App Drawer
    private View appDrawerScrim;
    private View appDrawerContainer;
    private View dragHandle;
    private View appDrawerSearchContainer;
    private EditText appDrawerSearchEditText;
    private ImageButton btnClearDrawerSearch;
    private TextView drawerAppCountText;
    private TextView suggestedAppsHeader;
    private RecyclerView suggestedAppsRecyclerView;
    private View suggestedAppsDivider;
    private TextView allAppsHeader;
    private ImageButton btnDrawerLogout;
    private RecyclerView appsRecyclerView;
    private TextView drawerEmptyStateText;
    private AlphabetFastScrollerView alphabetFastScroller;
    private TextView fastScrollBubble;
    private BottomSheetBehavior<View> bottomSheetBehavior;

    // Adapters & Data
    private final List<AppInfo> allApps = new ArrayList<>();
    private final List<AppInfo> filteredApps = new ArrayList<>();
    private final List<AppInfo> dockApps = new ArrayList<>();
    private final List<AppInfo> homeTileApps = new ArrayList<>();
    private HomePagerAdapter homePagerAdapter;
    private ModernDockAdapter dockAdapter;
    private SuggestedAppsAdapter suggestedAppsAdapter;
    private ModernAppAdapter appsAdapter;
    private String lastAppsConfigSignature = "";

    // Preferences & Theme Tracking
    private LauncherPreferences launcherPrefs;
    private int appliedThemeMode;
    private String appliedColorCacheKey = "";
    private boolean pendingThemeRecreate = false;
    private SharedPreferences.OnSharedPreferenceChangeListener prefChangeListener;

    // Threading & Gestures
    private ExecutorService backgroundExecutor;
    private Handler mainHandler;
    private int touchSlop;
    private float swipeDownX;
    private float swipeDownY;
    private boolean swipeUpHandled;
    private boolean pendingFocusSearchOnExpand = false;
    private SpringAnimation scrimAlphaSpring;

    // Broadcast receiver
    private BroadcastReceiver appRefreshReceiver;
    private boolean appRefreshReceiverRegistered = false;
    private final Runnable pendingAppRefreshRunnable = this::loadApps;

    // Session prompt flags
    private static boolean overlayPermissionWarningShown = false;
    private static boolean guidedPermissionWizardShown = false;
    private static boolean defaultLauncherPromptShownThisSession = false;

    private final ActivityResultLauncher<Intent> defaultLauncherResultLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        if (PermissionUtils.isDefaultLauncher(this)) {
                            Toast.makeText(this, "Brahmastra set as default Home launcher", Toast.LENGTH_SHORT).show();
                        }
                    });

    private final ActivityResultLauncher<Intent> overlayPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        if (Settings.canDrawOverlays(this)) {
                            startOverlayService();
                            Toast.makeText(this, "Kiosk mode enabled", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(this, "Overlay permission is required for kiosk mode.", Toast.LENGTH_LONG).show();
                        }
                    });

    @Override
    protected boolean isKioskRootActivity() {
        return true;
    }

    @Override
    protected boolean allowBackExit() {
        return false;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        // ThemeHelper.applyLauncherTheme(this) runs once inside BaseKioskActivity.onCreate()
        super.onCreate(savedInstanceState);
        UiPolishUtils.enableEdgeToEdge(this);

        try {
            if (!getSharedPreferences("SetupPrefs", MODE_PRIVATE).getBoolean("isSetupComplete", false)) {
                authorizeKioskExit();
                startActivity(new Intent(this, MainActivity.class));
                finish();
                return;
            }

            if (sessionManager == null) {
                sessionManager = SessionManager.getInstance(this);
            }
            if (!sessionManager.validateSessionAndLogoutIfExpired(this)) {
                authorizeKioskExit();
                finish();
                return;
            }

            try {
                setContentView(R.layout.activity_modern_launcher);
            } catch (android.content.res.Resources.NotFoundException e) {
                Log.e(TAG, "Layout resource not found", e);
                navigateToLoginWithError("Layout resource not found");
                return;
            }

            StatusBarController.hideWhenReady(this);

            launcherPrefs = LauncherPreferences.getInstance(this);
            snapshotThemeState();

            if (!initializeComponentsSafely()) {
                navigateToLoginWithError("Failed to initialize launcher");
                return;
            }

            initializeViews();
            applyEdgeToEdgeInsets();
            setupHomeCanvas();
            setupDockRecyclerView();
            setupBottomSheet();
            setupDrawerLists();
            setupSearch();
            setupPredictiveBack();
            applySurfaceTranslucentStyling();
            applyActiveDynamicColors();
            updateWallpaperContrastUi();
            loadWallpaper();
            loadApps();
            registerPreferenceListener();
            registerAppRefreshReceiver();

            if (BrahmastraDeviceAdminReceiver.isKioskModeActive(this)) {
                try {
                    KioskPersistenceService.startService(this);
                } catch (Exception e) {
                    Log.w(TAG, "Could not start KioskPersistenceService: " + e.getMessage());
                }
            }

            checkAndRequestStoragePermission();

            if (Settings.canDrawOverlays(this)) {
                startOverlayService();
            }
        } catch (Exception e) {
            Log.e(TAG, "Critical error in onCreate", e);
            navigateToLoginWithError("Launcher initialization failed: " + e.getMessage());
        }
    }

    private void snapshotThemeState() {
        appliedThemeMode = launcherPrefs.getThemeMode();
        appliedColorCacheKey = MonetColorScheme.fromPreferences(this).cacheKey();
    }

    private boolean hasThemeModeChanged() {
        return appliedThemeMode != launcherPrefs.getThemeMode();
    }

    private boolean hasDynamicColorChanged() {
        return !TextUtils.equals(appliedColorCacheKey, MonetColorScheme.fromPreferences(this).cacheKey());
    }

    private void applyActiveDynamicColors() {
        MonetColorScheme scheme = MonetColorScheme.fromPreferences(this);
        appliedColorCacheKey = scheme.cacheKey();
        boolean isLightWallpaper = launcherPrefs.isWallpaperLight();

        if (wallpaperScrim != null) {
            int scrimColor = DynamicColorApplier.buildAdaptiveWallpaperScrim(
                    scheme, isLightWallpaper, launcherPrefs.getContrastLevel());
            wallpaperScrim.setBackgroundColor(scrimColor);
            wallpaperScrim.setAlpha(1f);
        }

        if (homeSearchPill != null) {
            homeSearchPill.setBackgroundTintList(
                    ColorStateList.valueOf(DynamicColorApplier.withAlpha(scheme.surfaceContainerHigh, 0.88f)));
        }
        if (btnWallpaperShortcut != null) {
            btnWallpaperShortcut.setColorFilter(scheme.onSurfaceVariant);
        }
        if (btnDrawerLogout != null) {
            btnDrawerLogout.setColorFilter(scheme.onSurfaceVariant);
        }
        if (dockContainer != null) {
            dockContainer.setBackgroundTintList(
                    ColorStateList.valueOf(DynamicColorApplier.withAlpha(scheme.surfaceContainerHigh, 0.84f)));
        }
        if (appDrawerContainer != null) {
            float opacity = launcherPrefs.getDrawerOpacity();
            appDrawerContainer.setBackgroundTintList(
                    ColorStateList.valueOf(DynamicColorApplier.withAlpha(scheme.surfaceContainerLow, opacity)));
        }
        if (appDrawerSearchContainer != null) {
            appDrawerSearchContainer.setBackgroundTintList(ColorStateList.valueOf(scheme.surfaceContainerHighest));
        }
        if (homePageIndicator != null) {
            int active = isLightWallpaper ? scheme.primary : 0xFFFFFFFF;
            int inactive = isLightWallpaper
                    ? DynamicColorApplier.withAlpha(scheme.onSurfaceVariant, 0.35f)
                    : 0x66FFFFFF;
            homePageIndicator.setIndicatorColors(active, inactive);
        }
        if (atAGlanceView != null) {
            atAGlanceView.refreshThemeColors();
        }
        if (homePagerAdapter != null) {
            homePagerAdapter.refreshThemeColors();
        }
        if (alphabetFastScroller != null) {
            alphabetFastScroller.refreshThemeColors();
        }
        if (fastScrollBubble != null) {
            fastScrollBubble.setTextColor(scheme.onPrimaryContainer);
        }
        ThemedIconHelper.clearCache();
        refreshAllIconAdapters();
    }

    private boolean initializeComponentsSafely() {
        try {
            backgroundExecutor = Executors.newFixedThreadPool(2);
            mainHandler = new Handler(Looper.getMainLooper());
            touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();

            getResources().getLayout(R.layout.activity_modern_launcher);
            getString(R.string.logout_title);
            getString(R.string.logout_confirmation);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Error in safe component initialization", e);
            return false;
        }
    }

    private void initializeViews() {
        coordinatorLayout = findViewById(R.id.coordinatorLayout);
        wallpaperImageView = findViewById(R.id.wallpaperImageView);
        wallpaperScrim = findViewById(R.id.wallpaperScrim);
        mainContentContainer = findViewById(R.id.mainContentContainer);
        atAGlanceView = findViewById(R.id.atAGlanceView);
        homeViewPager = findViewById(R.id.homeViewPager);
        homePageIndicator = findViewById(R.id.homePageIndicator);
        homeSearchPill = findViewById(R.id.homeSearchPill);
        btnWallpaperShortcut = findViewById(R.id.btnWallpaperShortcut);
        dockContainer = findViewById(R.id.dockContainer);
        dockRecyclerView = findViewById(R.id.dockRecyclerView);

        appDrawerScrim = findViewById(R.id.appDrawerScrim);
        appDrawerContainer = findViewById(R.id.appDrawerContainer);
        dragHandle = findViewById(R.id.dragHandle);
        appDrawerSearchContainer = findViewById(R.id.appDrawerSearchContainer);
        appDrawerSearchEditText = findViewById(R.id.appDrawerSearchEditText);
        btnClearDrawerSearch = findViewById(R.id.btnClearDrawerSearch);
        drawerAppCountText = findViewById(R.id.drawerAppCountText);
        suggestedAppsHeader = findViewById(R.id.suggestedAppsHeader);
        suggestedAppsRecyclerView = findViewById(R.id.suggestedAppsRecyclerView);
        suggestedAppsDivider = findViewById(R.id.suggestedAppsDivider);
        allAppsHeader = findViewById(R.id.allAppsHeader);
        btnDrawerLogout = findViewById(R.id.btnDrawerLogout);
        appsRecyclerView = findViewById(R.id.appsRecyclerView);
        drawerEmptyStateText = findViewById(R.id.drawerEmptyStateText);
        alphabetFastScroller = findViewById(R.id.alphabetFastScroller);
        fastScrollBubble = findViewById(R.id.fastScrollBubble);

        if (homeSearchPill != null) {
            homeSearchPill.setOnClickListener(v -> {
                UiPolishUtils.performKeyboardTapHaptic(v);
                openAppDrawerAndFocusSearch();
            });
            homeSearchPill.setOnLongClickListener(v -> {
                UiPolishUtils.performLongPressHaptic(v);
                openHomeOptionsSheet();
                return true;
            });
        }

        if (btnWallpaperShortcut != null) {
            btnWallpaperShortcut.setOnClickListener(v -> {
                UiPolishUtils.performTapHaptic(v);
                openWallpaperStyle();
            });
        }

        if (btnDrawerLogout != null) {
            btnDrawerLogout.setOnClickListener(v -> {
                UiPolishUtils.performTapHaptic(v);
                showSwitchUserLogoutDialog();
            });
        }

        if (dockContainer != null) {
            dockContainer.setClipToOutline(true);
            dockContainer.setOnLongClickListener(v -> {
                UiPolishUtils.performLongPressHaptic(v);
                openHomeOptionsSheet();
                return true;
            });
        }

        if (appDrawerContainer != null) {
            appDrawerContainer.setClipToOutline(true);
        }
    }

    private void applySurfaceTranslucentStyling() {
        if (homeSearchPill != null && homeSearchPill.getBackground() != null) {
            homeSearchPill.getBackground().mutate().setAlpha(224);
        }
        if (dockContainer != null && dockContainer.getBackground() != null) {
            dockContainer.getBackground().mutate().setAlpha(212);
        }
        updateDrawerSurfaceOpacity();
    }

    private void updateDrawerSurfaceOpacity() {
        if (appDrawerContainer != null && appDrawerContainer.getBackground() != null) {
            float opacity = launcherPrefs.getDrawerOpacity();
            int alpha = Math.max(180, Math.min(255, Math.round(opacity * 255f)));
            appDrawerContainer.getBackground().mutate().setAlpha(alpha);
        }
    }

    private void applyEdgeToEdgeInsets() {
        if (mainContentContainer != null) {
            final int baseLeft = mainContentContainer.getPaddingLeft();
            final int baseTop = mainContentContainer.getPaddingTop();
            final int baseRight = mainContentContainer.getPaddingRight();
            final int baseBottom = mainContentContainer.getPaddingBottom();
            ViewCompat.setOnApplyWindowInsetsListener(mainContentContainer, (v, windowInsets) -> {
                Insets bars = windowInsets.getInsets(
                        WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
                v.setPadding(baseLeft + bars.left, baseTop + bars.top,
                        baseRight + bars.right, baseBottom + bars.bottom);
                return windowInsets;
            });
            ViewCompat.requestApplyInsets(mainContentContainer);
        }

        if (appDrawerContainer != null) {
            final int drawerTop = appDrawerContainer.getPaddingTop();
            final int drawerLeft = appDrawerContainer.getPaddingLeft();
            final int drawerRight = appDrawerContainer.getPaddingRight();
            final int baseGridBottom = appsRecyclerView != null ? appsRecyclerView.getPaddingBottom() : 0;
            final int baseGridLeft = appsRecyclerView != null ? appsRecyclerView.getPaddingLeft() : 0;
            final int baseGridTop = appsRecyclerView != null ? appsRecyclerView.getPaddingTop() : 0;
            final int baseGridRight = appsRecyclerView != null ? appsRecyclerView.getPaddingRight() : 0;

            ViewCompat.setOnApplyWindowInsetsListener(appDrawerContainer, (v, windowInsets) -> {
                Insets bars = windowInsets.getInsets(
                        WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
                Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
                v.setPadding(drawerLeft + bars.left, drawerTop + bars.top, drawerRight + bars.right, 0);

                int bottomInset = Math.max(bars.bottom, ime.bottom);
                if (appsRecyclerView != null) {
                    appsRecyclerView.setPadding(baseGridLeft, baseGridTop, baseGridRight, baseGridBottom + bottomInset);
                }
                if (alphabetFastScroller != null) {
                    int railPadTop = Math.round(12 * getResources().getDisplayMetrics().density);
                    alphabetFastScroller.setPadding(
                            alphabetFastScroller.getPaddingLeft(),
                            railPadTop,
                            alphabetFastScroller.getPaddingRight(),
                            railPadTop + bottomInset
                    );
                }
                return windowInsets;
            });
            ViewCompat.requestApplyInsets(appDrawerContainer);
        }
    }

    private void setupHomeCanvas() {
        if (atAGlanceView != null) {
            atAGlanceView.setVariant(WidgetRegistry.getAtAGlanceVariant(this));
            atAGlanceView.setOnAtAGlanceActionListener(new AtAGlanceView.OnAtAGlanceActionListener() {
                @Override
                public void onDateClicked() {
                    UiPolishUtils.performTapHaptic(atAGlanceView);
                    String targetPkg = AtAGlanceView.findAllowedDateTargetPackage(ModernLauncherActivity.this);
                    if (targetPkg != null) {
                        AppInfo match = findAllowedAppByPackage(targetPkg);
                        if (match != null) {
                            launchApp(match);
                            return;
                        }
                    }
                    openHomeOptionsSheet();
                }

                @Override
                public void onShieldClicked() {
                    UiPolishUtils.performTapHaptic(atAGlanceView);
                    showKioskShieldStatusDialog();
                }

                @Override
                public void onLongPress() {
                    UiPolishUtils.performLongPressHaptic(atAGlanceView);
                    showWidgetQuickActionsDialog(WidgetRegistry.WIDGET_AT_A_GLANCE);
                }
            });
        }

        homePagerAdapter = new HomePagerAdapter(this);
        homePagerAdapter.setGridConfig(getResponsiveHomeColumns(), launcherPrefs.getGridRows());
        homePagerAdapter.setShowLabels(launcherPrefs.isShowHomeLabels());
        homePagerAdapter.setCanvasListener(new HomePagerAdapter.HomeCanvasListener() {
            @Override
            public void onAppClick(@NonNull AppInfo appInfo) {
                launchApp(appInfo);
            }

            @Override
            public void onAppLongClick(@NonNull AppInfo appInfo, @NonNull View anchor) {
                showAppContextSheet(appInfo);
            }

            @Override
            public void onLongPressCanvas() {
                UiPolishUtils.performLongPressHaptic(homeViewPager);
                openHomeOptionsSheet();
            }

            @Override
            public void onHomeTilesReordered(@NonNull List<String> orderedPackages) {
                Map<String, AppInfo> byPkg = new HashMap<>();
                for (AppInfo app : homeTileApps) {
                    byPkg.put(app.getPackageName(), app);
                }
                List<AppInfo> reordered = new ArrayList<>();
                for (String pkg : orderedPackages) {
                    AppInfo match = byPkg.get(pkg);
                    if (match != null) {
                        reordered.add(match);
                    }
                }
                if (reordered.size() == homeTileApps.size()) {
                    homeTileApps.clear();
                    homeTileApps.addAll(reordered);
                }
            }
        });
        homePagerAdapter.setCustomizePageListener(new HomePagerAdapter.CustomizePageListener() {
            @Override
            public void onAddAppsToHome() {
                showCustomizeHomeTilesDialog();
            }

            @Override
            public void onOpenWidgetPicker() {
                openWidgetPickerSheet();
            }

            @Override
            public void onOpenWallpaperStyle() {
                openWallpaperStyle();
            }

            @Override
            public void onOpenGridAndIconShape() {
                showGridAndIconShapeDialog();
            }

            @Override
            public void onShowHomeLabelsChanged(boolean showLabels) {
                launcherPrefs.setShowHomeLabels(showLabels);
                if (homePagerAdapter != null) {
                    homePagerAdapter.setShowLabels(showLabels);
                }
            }

            @Override
            public void onGridPresetChanged(@NonNull String gridPreset) {
                launcherPrefs.setGridPreset(gridPreset);
                applyGridConfigToAdapters();
            }
        });
        homePagerAdapter.setWidgetHostInteractionListener(new WidgetSlotHost.OnWidgetHostInteractionListener() {
            @Override
            public void onLongPressCanvas() {
                UiPolishUtils.performLongPressHaptic(homeViewPager);
                openHomeOptionsSheet();
            }

            @Override
            public void onLongPressWidget(@NonNull String widgetId, @NonNull View anchor) {
                UiPolishUtils.performLongPressHaptic(anchor);
                showWidgetQuickActionsDialog(widgetId);
            }

            @Override
            public void onQuickActionsThemeToggle() {
                UiPolishUtils.performTapHaptic(homeViewPager);
                int current = launcherPrefs.getThemeMode();
                int next;
                if (current == LauncherPreferences.THEME_SYSTEM) {
                    next = ThemeHelper.isDarkTheme(ModernLauncherActivity.this)
                            ? LauncherPreferences.THEME_LIGHT
                            : LauncherPreferences.THEME_DARK;
                } else {
                    next = (current == LauncherPreferences.THEME_DARK)
                            ? LauncherPreferences.THEME_LIGHT
                            : LauncherPreferences.THEME_DARK;
                }
                launcherPrefs.setThemeMode(next);
                pendingThemeRecreate = false;
                ThemeHelper.applyNightMode(ModernLauncherActivity.this);
                ThemedIconHelper.clearCache();
                recreateSmoothly();
            }

            @Override
            public void onQuickActionsOpenStyle() {
                UiPolishUtils.performTapHaptic(homeViewPager);
                openWallpaperStyle();
            }

            @Override
            public void onQuickActionsOpenSearch() {
                UiPolishUtils.performTapHaptic(homeViewPager);
                openAppDrawerAndFocusSearch();
            }

            @Override
            public void onQuickActionsOpenAdmin() {
                UiPolishUtils.performTapHaptic(homeViewPager);
                openAdminDashboardOrPrompt();
            }

            @Override
            public void onQuickActionsLaunchPackage(@NonNull String packageName) {
                AppInfo match = findAllowedAppByPackage(packageName);
                if (match != null) {
                    launchApp(match);
                } else {
                    Toast.makeText(ModernLauncherActivity.this, "App is not available", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onAtAGlanceDateClicked() {
                String targetPkg = AtAGlanceView.findAllowedDateTargetPackage(ModernLauncherActivity.this);
                if (targetPkg != null) {
                    AppInfo match = findAllowedAppByPackage(targetPkg);
                    if (match != null) {
                        launchApp(match);
                        return;
                    }
                }
                openHomeOptionsSheet();
            }

            @Override
            public void onAtAGlanceShieldClicked() {
                showKioskShieldStatusDialog();
            }
        });

        if (homeViewPager != null) {
            homeViewPager.setAdapter(homePagerAdapter);
            homeViewPager.setOffscreenPageLimit(2);
            int pageMarginPx = Math.round(16f * getResources().getDisplayMetrics().density);
            CompositePageTransformer transformer = new CompositePageTransformer();
            transformer.addTransformer(new MarginPageTransformer(pageMarginPx));
            transformer.addTransformer((page, position) -> {
                float absPos = Math.abs(position);
                float scale = 1.0f - (0.04f * Math.min(1f, absPos));
                page.setScaleX(scale);
                page.setScaleY(scale);
                page.setAlpha(1.0f - (0.18f * Math.min(1f, absPos)));
            });
            homeViewPager.setPageTransformer(transformer);

            if (homePageIndicator != null) {
                homePageIndicator.attachToViewPager2(homeViewPager);
            }
        }
    }

    private void setupDockRecyclerView() {
        dockRecyclerView.setHasFixedSize(false);
        dockRecyclerView.setItemViewCacheSize(10);
        dockRecyclerView.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        dockAdapter = new ModernDockAdapter(dockApps, this::launchApp);
        dockAdapter.setOnAppLongClickListener((app, anchor) -> showAppContextSheet(app));
        dockRecyclerView.setAdapter(dockAdapter);
    }

    private void setupDrawerLists() {
        int spanCount = getResponsiveDrawerColumns();

        if (suggestedAppsRecyclerView != null) {
            suggestedAppsRecyclerView.setHasFixedSize(false);
            suggestedAppsRecyclerView.setLayoutManager(new GridLayoutManager(this, spanCount));
            suggestedAppsAdapter = new SuggestedAppsAdapter(new ArrayList<>(), this::launchApp);
            suggestedAppsAdapter.setOnAppLongClickListener((app, anchor) -> showAppContextSheet(app));
            suggestedAppsRecyclerView.setAdapter(suggestedAppsAdapter);
        }

        if (appsRecyclerView != null) {
            appsRecyclerView.setHasFixedSize(false);
            appsRecyclerView.setItemViewCacheSize(24);
            appsRecyclerView.setLayoutManager(new GridLayoutManager(this, spanCount));
            appsAdapter = new ModernAppAdapter(filteredApps, this::launchApp);
            appsAdapter.setShowLabels(true);
            appsAdapter.setUseWallpaperOverlayText(false, false);
            appsAdapter.setOnAppLongClickListener((app, anchor) -> showAppContextSheet(app));
            appsRecyclerView.setAdapter(appsAdapter);
        }

        if (alphabetFastScroller != null) {
            alphabetFastScroller.attachToRecyclerView(appsRecyclerView);
            alphabetFastScroller.setFloatingBubbleView(fastScrollBubble);
            alphabetFastScroller.setAnimationSpeedMultiplier(launcherPrefs.getAnimationSpeedMultiplier());
        }
    }

    private void setupBottomSheet() {
        bottomSheetBehavior = BottomSheetBehavior.from(appDrawerContainer);
        bottomSheetBehavior.setHideable(true);
        bottomSheetBehavior.setPeekHeight(0);
        bottomSheetBehavior.setDraggable(true);
        bottomSheetBehavior.setSaveFlags(BottomSheetBehavior.SAVE_ALL);
        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);

        if (appDrawerScrim != null) {
            appDrawerScrim.setOnClickListener(v -> {
                UiPolishUtils.performTapHaptic(v);
                closeAppDrawer();
            });
        }

        bottomSheetBehavior.addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback() {
            @Override
            public void onStateChanged(@NonNull View bottomSheet, int newState) {
                handleBottomSheetStateChange(newState);
            }

            @Override
            public void onSlide(@NonNull View bottomSheet, float slideOffset) {
                applyDrawerSlideEffects(slideOffset);
            }
        });
    }

    private void applyDrawerSlideEffects(float slideOffset) {
        float clamped = Math.max(0f, Math.min(1f, slideOffset));
        float maxScrimAlpha = launcherPrefs != null ? launcherPrefs.getDrawerOpacity() : 0.90f;

        if (appDrawerScrim != null) {
            appDrawerScrim.setVisibility(clamped > 0.01f ? View.VISIBLE : View.GONE);
            appDrawerScrim.setAlpha(clamped * maxScrimAlpha);
        }

        if (wallpaperImageView != null) {
            float zoom = 1.0f + (0.05f * clamped);
            wallpaperImageView.setScaleX(zoom);
            wallpaperImageView.setScaleY(zoom);
            wallpaperImageView.setTranslationY(-clamped * 16f);

            float maxBlurDp = launcherPrefs != null ? launcherPrefs.getDrawerBlurRadius() : 24f;
            UiPolishUtils.applyDrawerBlur(wallpaperImageView, maxBlurDp, clamped);
        }

        if (mainContentContainer != null) {
            float homeAlpha = Math.max(0f, 1.0f - (clamped / 0.45f));
            mainContentContainer.setAlpha(homeAlpha);
        }

        if (dragHandle != null) {
            dragHandle.setAlpha(0.55f + (clamped * 0.30f));
        }

        if (appDrawerSearchContainer != null) {
            float searchScale = 0.94f + (0.06f * clamped);
            appDrawerSearchContainer.setScaleX(searchScale);
            appDrawerSearchContainer.setScaleY(searchScale);
        }
    }

    private void handleBottomSheetStateChange(int newState) {
        switch (newState) {
            case BottomSheetBehavior.STATE_EXPANDED:
                if (mainContentContainer != null) {
                    mainContentContainer.setAlpha(0f);
                    mainContentContainer.setImportantForAccessibility(
                            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                }
                if (appDrawerScrim != null) {
                    appDrawerScrim.setVisibility(View.VISIBLE);
                    scrimAlphaSpring = AdvancedAnimationUtils.animateDrawerScrimSpring(
                            appDrawerScrim, scrimAlphaSpring, launcherPrefs.getDrawerOpacity(), null);
                }
                if (pendingFocusSearchOnExpand) {
                    pendingFocusSearchOnExpand = false;
                    focusDrawerSearchAndShowIme();
                }
                break;

            case BottomSheetBehavior.STATE_HIDDEN:
                pendingFocusSearchOnExpand = false;
                UiPolishUtils.resetPredictiveBackTransform(appDrawerContainer, false);
                UiPolishUtils.clearBlur(wallpaperImageView);
                if (wallpaperImageView != null) {
                    wallpaperImageView.setScaleX(1f);
                    wallpaperImageView.setScaleY(1f);
                    wallpaperImageView.setTranslationY(0f);
                }
                if (mainContentContainer != null) {
                    mainContentContainer.setAlpha(1f);
                    mainContentContainer.setImportantForAccessibility(
                            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
                }
                if (appDrawerScrim != null) {
                    if (scrimAlphaSpring != null) scrimAlphaSpring.cancel();
                    appDrawerScrim.setAlpha(0f);
                    appDrawerScrim.setVisibility(View.GONE);
                }
                clearDrawerSearchAndHideIme();
                break;

            case BottomSheetBehavior.STATE_COLLAPSED:
                if (bottomSheetBehavior != null) {
                    bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);
                }
                break;
        }
    }

    private void setupSearch() {
        if (appDrawerSearchEditText != null) {
            appDrawerSearchEditText.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    String query = s != null ? s.toString() : "";
                    if (btnClearDrawerSearch != null) {
                        btnClearDrawerSearch.setVisibility(query.trim().isEmpty() ? View.GONE : View.VISIBLE);
                    }
                    filterApps(query);
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });

            appDrawerSearchEditText.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    hideIme();
                    if (filteredApps.size() == 1) {
                        launchApp(filteredApps.get(0));
                    }
                    return true;
                }
                return false;
            });
        }

        if (btnClearDrawerSearch != null) {
            btnClearDrawerSearch.setOnClickListener(v -> {
                UiPolishUtils.performKeyboardTapHaptic(v);
                if (appDrawerSearchEditText != null) {
                    appDrawerSearchEditText.setText("");
                }
            });
        }
    }

    private void setupPredictiveBack() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackStarted(@NonNull BackEventCompat backEvent) {
                if (isDrawerOpen()) {
                    UiPolishUtils.performGestureStartHaptic(appDrawerContainer);
                }
            }

            @Override
            public void handleOnBackProgressed(@NonNull BackEventCompat backEvent) {
                if (isDrawerOpen()) {
                    UiPolishUtils.applyPredictiveBackTransform(appDrawerContainer, backEvent.getProgress());
                }
            }

            @Override
            public void handleOnBackCancelled() {
                if (isDrawerOpen()) {
                    UiPolishUtils.resetPredictiveBackTransform(appDrawerContainer, true);
                }
            }

            @Override
            public void handleOnBackPressed() {
                if (isDrawerOpen()) {
                    UiPolishUtils.performGestureEndHaptic(appDrawerContainer);
                    UiPolishUtils.resetPredictiveBackTransform(appDrawerContainer, false);
                    closeAppDrawer();
                }
            }
        });
    }

    private boolean isDrawerOpen() {
        return bottomSheetBehavior != null && bottomSheetBehavior.getState() != BottomSheetBehavior.STATE_HIDDEN;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (bottomSheetBehavior != null && bottomSheetBehavior.getState() == BottomSheetBehavior.STATE_HIDDEN) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    swipeDownX = ev.getX();
                    swipeDownY = ev.getY();
                    swipeUpHandled = false;
                    break;

                case MotionEvent.ACTION_MOVE:
                    if (!swipeUpHandled) {
                        float dx = ev.getX() - swipeDownX;
                        float dy = ev.getY() - swipeDownY;
                        if (dy < -touchSlop && Math.abs(dy) > Math.abs(dx) * 1.25f) {
                            boolean inLowerControls = homeSearchPill != null && swipeDownY >= homeSearchPill.getTop();
                            if (inLowerControls || !canCurrentHomePageScrollDown()) {
                                swipeUpHandled = true;
                                UiPolishUtils.performGestureStartHaptic(coordinatorLayout);
                                openAppDrawer();
                                MotionEvent cancel = MotionEvent.obtain(ev);
                                cancel.setAction(MotionEvent.ACTION_CANCEL);
                                super.dispatchTouchEvent(cancel);
                                cancel.recycle();
                                return true;
                            }
                        }
                    }
                    break;

                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (swipeUpHandled) {
                        swipeUpHandled = false;
                        return true;
                    }
                    break;
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    private boolean canCurrentHomePageScrollDown() {
        if (homeViewPager == null) {
            return false;
        }
        View pagerChild = homeViewPager.getChildAt(0);
        if (pagerChild instanceof RecyclerView) {
            RecyclerView.ViewHolder vh = ((RecyclerView) pagerChild)
                    .findViewHolderForAdapterPosition(homeViewPager.getCurrentItem());
            if (vh != null && vh.itemView.canScrollVertically(1)) {
                return true;
            }
        }
        return false;
    }

    private void openAppDrawer() {
        pendingFocusSearchOnExpand = false;
        if (bottomSheetBehavior != null && bottomSheetBehavior.getState() != BottomSheetBehavior.STATE_EXPANDED) {
            if (appDrawerScrim != null) {
                appDrawerScrim.setVisibility(View.VISIBLE);
                scrimAlphaSpring = AdvancedAnimationUtils.animateDrawerScrimSpring(
                        appDrawerScrim, scrimAlphaSpring, launcherPrefs.getDrawerOpacity(), null);
            }
            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        }
    }

    private void openAppDrawerAndFocusSearch() {
        if (isDrawerOpen()) {
            focusDrawerSearchAndShowIme();
            return;
        }
        pendingFocusSearchOnExpand = true;
        if (bottomSheetBehavior != null) {
            if (appDrawerScrim != null) {
                appDrawerScrim.setVisibility(View.VISIBLE);
                scrimAlphaSpring = AdvancedAnimationUtils.animateDrawerScrimSpring(
                        appDrawerScrim, scrimAlphaSpring, launcherPrefs.getDrawerOpacity(), null);
            }
            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        }
    }

    private void closeAppDrawer() {
        pendingFocusSearchOnExpand = false;
        clearDrawerSearchAndHideIme();
        if (appDrawerScrim != null && appDrawerScrim.getVisibility() == View.VISIBLE) {
            scrimAlphaSpring = AdvancedAnimationUtils.animateDrawerScrimSpring(
                    appDrawerScrim, scrimAlphaSpring, 0f, () -> {
                        if (!isDrawerOpen() && appDrawerScrim != null) {
                            appDrawerScrim.setVisibility(View.GONE);
                        }
                    });
        }
        if (bottomSheetBehavior != null && bottomSheetBehavior.getState() != BottomSheetBehavior.STATE_HIDDEN) {
            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);
        }
    }

    private void focusDrawerSearchAndShowIme() {
        if (appDrawerSearchEditText == null) {
            return;
        }
        appDrawerSearchEditText.post(() -> {
            appDrawerSearchEditText.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(appDrawerSearchEditText, InputMethodManager.SHOW_IMPLICIT);
            }
        });
    }

    private void clearDrawerSearchAndHideIme() {
        if (appDrawerSearchEditText != null) {
            if (appDrawerSearchEditText.getText() != null && appDrawerSearchEditText.getText().length() > 0) {
                appDrawerSearchEditText.setText("");
            }
            appDrawerSearchEditText.clearFocus();
        }
        hideIme();
    }

    private void hideIme() {
        View focus = appDrawerSearchEditText != null ? appDrawerSearchEditText : getCurrentFocus();
        if (focus != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
            }
        }
    }

    // --- Live Preference Listening ---

    private void registerPreferenceListener() {
        if (prefChangeListener != null) {
            return;
        }
        prefChangeListener = (sharedPreferences, key) -> {
            if (key == null || isFinishing() || isDestroyed()) {
                return;
            }
            if (Looper.myLooper() != Looper.getMainLooper()) {
                if (mainHandler != null) {
                    mainHandler.post(() -> handlePreferenceChanged(key));
                }
                return;
            }
            handlePreferenceChanged(key);
        };
        launcherPrefs.registerListener(prefChangeListener);
    }

    private void handlePreferenceChanged(@NonNull String key) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (LauncherPreferences.KEY_THEME_MODE.equals(key)) {
            pendingThemeRecreate = true;
            return;
        }
        if (LauncherPreferences.KEY_COLOR_SOURCE.equals(key)
                || LauncherPreferences.KEY_PALETTE_ID.equals(key)
                || LauncherPreferences.KEY_EXTRACTED_SEED_COLOR.equals(key)
                || LauncherPreferences.KEY_EXTRACTED_SEEDS_CSV.equals(key)
                || LauncherPreferences.KEY_WALLPAPER_SEED_INDEX.equals(key)
                || LauncherPreferences.KEY_CUSTOM_SEED_COLOR.equals(key)
                || LauncherPreferences.KEY_COLOR_STYLE.equals(key)
                || LauncherPreferences.KEY_CONTRAST_LEVEL.equals(key)) {
            applyActiveDynamicColors();
            return;
        }
        if (LauncherPreferences.KEY_WALLPAPER_TYPE.equals(key)
                || LauncherPreferences.KEY_WALLPAPER_PRESET_RES.equals(key)
                || LauncherPreferences.KEY_WALLPAPER_CUSTOM_PATH.equals(key)
                || LauncherPreferences.KEY_WALLPAPER_IS_LIGHT.equals(key)) {
            loadWallpaper();
            updateWallpaperContrastUi();
            return;
        }
        if (LauncherPreferences.KEY_THEMED_ICONS.equals(key)
                || LauncherPreferences.KEY_ICON_SHAPE.equals(key)) {
            ThemedIconHelper.clearCache();
            refreshAllIconAdapters();
            return;
        }
        if (LauncherPreferences.KEY_GRID_PRESET.equals(key)) {
            applyGridConfigToAdapters();
            return;
        }
        if (LauncherPreferences.KEY_SHOW_HOME_LABELS.equals(key)) {
            if (homePagerAdapter != null) {
                homePagerAdapter.setShowLabels(launcherPrefs.isShowHomeLabels());
            }
            return;
        }
        if (LauncherPreferences.KEY_CLOCK_STYLE.equals(key)
                || LauncherPreferences.KEY_ENABLED_WIDGETS.equals(key)
                || "pref_widget_pages".equals(key)
                || "pref_at_a_glance_variant".equals(key)) {
            refreshWidgetsAndPages();
            return;
        }
        if (LauncherPreferences.KEY_DRAWER_BLUR_RADIUS.equals(key)
                || LauncherPreferences.KEY_DRAWER_OPACITY.equals(key)) {
            updateDrawerSurfaceOpacity();
            if (isDrawerOpen()) {
                applyDrawerSlideEffects(1.0f);
            }
            return;
        }
        if (LauncherPreferences.KEY_ANIMATION_SPEED.equals(key)) {
            if (alphabetFastScroller != null) {
                alphabetFastScroller.setAnimationSpeedMultiplier(launcherPrefs.getAnimationSpeedMultiplier());
            }
            return;
        }
        if (LauncherPreferences.KEY_DOCK_PACKAGES.equals(key)) {
            setupDockApps();
            if (dockAdapter != null) {
                dockAdapter.updateDockApps(new ArrayList<>(dockApps));
            }
            return;
        }
        if (LauncherPreferences.KEY_HOME_TILE_PACKAGES.equals(key)) {
            List<String> saved = launcherPrefs.getHomeTilePackages();
            List<String> current = new ArrayList<>();
            for (AppInfo app : homeTileApps) {
                current.add(app.getPackageName());
            }
            if (!saved.equals(current)) {
                refreshHomeTilesFromPrefs();
            }
            return;
        }
        if (AppConfig.KEY_WHITELISTED_APPS.equals(key)
                || AppConfig.KEY_SHOW_ALL_APPS.equals(key)
                || "whitelisted_apps_csv".equals(key)) {
            loadApps();
        }
    }

    private void refreshAllIconAdapters() {
        if (appsAdapter != null) appsAdapter.refreshAppearance();
        if (suggestedAppsAdapter != null) suggestedAppsAdapter.refreshAppearance();
        if (dockAdapter != null) dockAdapter.refreshAppearance();
        if (homePagerAdapter != null) homePagerAdapter.notifyDataSetChanged();
    }

    private void refreshWidgetsAndPages() {
        if (atAGlanceView != null) {
            atAGlanceView.setVariant(WidgetRegistry.getAtAGlanceVariant(this));
            atAGlanceView.refresh();
        }
        if (homePagerAdapter != null) {
            homePagerAdapter.refreshWidgets();
        }
        if (homePageIndicator != null && homeViewPager != null) {
            homePageIndicator.syncFromPagerAdapter(homeViewPager);
        }
    }

    private void applyGridConfigToAdapters() {
        int drawerCols = getResponsiveDrawerColumns();
        int homeCols = getResponsiveHomeColumns();
        int homeRows = launcherPrefs.getGridRows();

        if (appsRecyclerView != null && appsRecyclerView.getLayoutManager() instanceof GridLayoutManager) {
            ((GridLayoutManager) appsRecyclerView.getLayoutManager()).setSpanCount(drawerCols);
        }
        if (suggestedAppsRecyclerView != null && suggestedAppsRecyclerView.getLayoutManager() instanceof GridLayoutManager) {
            ((GridLayoutManager) suggestedAppsRecyclerView.getLayoutManager()).setSpanCount(drawerCols);
        }
        if (homePagerAdapter != null) {
            homePagerAdapter.setGridConfig(homeCols, homeRows);
        }
        refreshSuggestedApps();
        if (homePageIndicator != null && homeViewPager != null) {
            homePageIndicator.syncFromPagerAdapter(homeViewPager);
        }
    }

    private void updateWallpaperContrastUi() {
        boolean lightText = !launcherPrefs.isWallpaperLight();
        if (wallpaperScrim != null) {
            MonetColorScheme scheme = MonetColorScheme.fromPreferences(this);
            int scrimColor = DynamicColorApplier.buildAdaptiveWallpaperScrim(
                    scheme, !lightText, launcherPrefs.getContrastLevel());
            wallpaperScrim.setBackgroundColor(scrimColor);
            wallpaperScrim.setAlpha(1f);
        }
        if (atAGlanceView != null) {
            atAGlanceView.setUseLightTextOnWallpaper(lightText);
        }
        if (homePagerAdapter != null) {
            homePagerAdapter.setUseLightTextOnWallpaper(lightText);
        }
        if (homePageIndicator != null) {
            MonetColorScheme scheme = MonetColorScheme.fromPreferences(this);
            int active = lightText ? 0xFFFFFFFF : scheme.primary;
            int inactive = lightText
                    ? 0x66FFFFFF
                    : DynamicColorApplier.withAlpha(scheme.onSurfaceVariant, 0.35f);
            homePageIndicator.setIndicatorColors(active, inactive);
        }
    }

    private int getResponsiveHomeColumns() {
        return calculateResponsiveColumns(launcherPrefs.getGridColumns());
    }

    private int getResponsiveDrawerColumns() {
        return calculateResponsiveColumns(launcherPrefs.getGridColumns());
    }

    private int calculateResponsiveColumns(int basePortraitCols) {
        Configuration config = getResources().getConfiguration();
        int widthDp = config.screenWidthDp;
        boolean isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE;
        int bonus = 0;
        if (widthDp >= 840) {
            bonus = isLandscape ? 3 : 2;
        } else if (widthDp >= 600) {
            bonus = isLandscape ? 2 : 1;
        } else if (isLandscape) {
            bonus = 2;
        }
        return Math.max(3, Math.min(8, basePortraitCols + bonus));
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyGridConfigToAdapters();
    }

    // --- Wallpaper Loading ---

    private void loadWallpaper() {
        if (wallpaperImageView == null) {
            return;
        }
        wallpaperImageView.animate().cancel();
        wallpaperImageView.setVisibility(View.VISIBLE);
        wallpaperImageView.setAlpha(1.0f);

        String wallpaperType = launcherPrefs.getWallpaperType();
        if (LauncherPreferences.WALLPAPER_TYPE_CUSTOM_FILE.equals(wallpaperType)) {
            String path = launcherPrefs.getWallpaperCustomPath();
            if (!TextUtils.isEmpty(path)) {
                File customFile = new File(path);
                if (customFile.exists() && customFile.canRead()) {
                    loadCustomWallpaperFileAsync(customFile);
                    return;
                }
            }
        } else if (LauncherPreferences.WALLPAPER_TYPE_DOWNLOADS.equals(wallpaperType)) {
            if (backgroundExecutor != null && !backgroundExecutor.isShutdown()) {
                wallpaperImageView.setBackground(null);
                wallpaperImageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                backgroundExecutor.execute(() -> {
                    com.example.brahmastra.utils.WallpaperManager wm =
                            new com.example.brahmastra.utils.WallpaperManager(getApplicationContext());
                    Bitmap prepared = wm.loadCustomWallpaperBitmapOffThread();
                    int fallbackRes = wm.getDefaultWallpaperDrawableRes();
                    if (mainHandler != null) {
                        mainHandler.post(() -> {
                            if (!isFinishing() && !isDestroyed() && wallpaperImageView != null) {
                                wm.applyPreparedWallpaperWithFade(wallpaperImageView, prepared, fallbackRes);
                            } else if (prepared != null && !prepared.isRecycled()) {
                                prepared.recycle();
                            }
                        });
                    } else if (prepared != null && !prepared.isRecycled()) {
                        prepared.recycle();
                    }
                });
                return;
            }
        }

        // Preset XML drawables: resolve strictly by string name (never raw legacy R.drawable int IDs)
        SharedPreferences legacyPrefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
        if (legacyPrefs.contains(AppConfig.KEY_SELECTED_WALLPAPER)) {
            legacyPrefs.edit().remove(AppConfig.KEY_SELECTED_WALLPAPER).apply();
        }
        String presetName = launcherPrefs.getWallpaperPresetResName();
        int resolvedRes = WallpaperPresetRegistry.resolveDrawableRes(this, presetName);
        applyPresetWallpaperFullBleed(resolvedRes);
        animateWallpaperFadeIn();
    }

    private void applyPresetWallpaperFullBleed(int resolvedRes) {
        if (wallpaperImageView == null) {
            return;
        }
        wallpaperImageView.setImageDrawable(null);
        wallpaperImageView.setBackgroundResource(resolvedRes);
        if (coordinatorLayout != null) {
            coordinatorLayout.setBackgroundResource(resolvedRes);
        }
    }

    private void loadCustomWallpaperFileAsync(@NonNull File customFile) {
        if (backgroundExecutor == null || backgroundExecutor.isShutdown()) {
            return;
        }
        backgroundExecutor.execute(() -> {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(customFile.getAbsolutePath(), bounds);

            int targetW = Math.max(720, getResources().getDisplayMetrics().widthPixels);
            int targetH = Math.max(1280, getResources().getDisplayMetrics().heightPixels);
            int inSample = 1;
            while ((bounds.outHeight / (inSample * 2)) >= targetH
                    && (bounds.outWidth / (inSample * 2)) >= targetW) {
                inSample *= 2;
            }

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = inSample;
            Bitmap bmp = BitmapFactory.decodeFile(customFile.getAbsolutePath(), opts);

            if (mainHandler != null) {
                mainHandler.post(() -> {
                    if (isFinishing() || isDestroyed() || wallpaperImageView == null) {
                        return;
                    }
                    if (bmp != null) {
                        wallpaperImageView.setBackground(null);
                        wallpaperImageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        wallpaperImageView.setImageBitmap(bmp);
                        animateWallpaperFadeIn();
                    } else {
                        applyPresetWallpaperFullBleed(
                                WallpaperPresetRegistry.resolveDrawableRes(this, launcherPrefs.getWallpaperPresetResName()));
                    }
                });
            }
        });
    }

    private void animateWallpaperFadeIn() {
        if (wallpaperImageView == null) {
            return;
        }
        int duration = AdvancedAnimationUtils.getScaledDuration(this, 240);
        if (duration <= 0) {
            wallpaperImageView.setAlpha(1.0f);
            return;
        }
        wallpaperImageView.setAlpha(0.4f);
        wallpaperImageView.animate()
                .alpha(1.0f)
                .setDuration(duration)
                .start();
    }

    // --- App Loading, Filtering, Dock, Home Tiles & Suggested Strip ---

    private String buildAppsConfigSignature() {
        return AppConfig.getAppConfigSignature(this);
    }

    private void loadApps() {
        lastAppsConfigSignature = buildAppsConfigSignature();
        if (backgroundExecutor == null || backgroundExecutor.isShutdown()) {
            return;
        }
        backgroundExecutor.execute(() -> {
            List<AppInfo> apps = getWhitelistedApps();
            for (AppInfo app : apps) {
                ThemedIconHelper.prewarmIcon(this, app.getPackageName(), app.getIcon());
            }
            if (mainHandler == null) {
                return;
            }
            mainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                allApps.clear();
                allApps.addAll(apps);

                String query = appDrawerSearchEditText != null && appDrawerSearchEditText.getText() != null
                        ? appDrawerSearchEditText.getText().toString().trim()
                        : "";
                applyFilterInternal(query);

                setupDockApps();
                if (dockAdapter != null) {
                    dockAdapter.updateDockApps(new ArrayList<>(dockApps));
                }
                refreshHomeTilesFromPrefs();
                refreshSuggestedApps();
                updateAppCountLabel();
            });
        });
    }

    private void filterApps(@Nullable String query) {
        applyFilterInternal(query != null ? query.trim() : "");
        updateAppCountLabel();
        updateSuggestedSectionVisibility(query != null ? query.trim() : "");
    }

    private void applyFilterInternal(@NonNull String query) {
        filteredApps.clear();
        if (query.isEmpty()) {
            filteredApps.addAll(allApps);
        } else {
            String lowerQuery = query.toLowerCase(Locale.ROOT);
            for (AppInfo app : allApps) {
                if (app.getLabel().toLowerCase(Locale.ROOT).contains(lowerQuery)
                        || app.getPackageName().toLowerCase(Locale.ROOT).contains(lowerQuery)) {
                    filteredApps.add(app);
                }
            }
        }

        if (appsAdapter != null) {
            appsAdapter.updateApps(new ArrayList<>(filteredApps));
        }
        if (alphabetFastScroller != null) {
            alphabetFastScroller.setApps(filteredApps);
        }
        if (drawerEmptyStateText != null) {
            drawerEmptyStateText.setVisibility(filteredApps.isEmpty() ? View.VISIBLE : View.GONE);
        }
        updateSuggestedSectionVisibility(query);
    }

    private void refreshSuggestedApps() {
        if (suggestedAppsAdapter == null) {
            return;
        }
        int maxCount = getResponsiveDrawerColumns();
        List<AppInfo> suggested = AppUsageTracker.getSuggestedApps(this, allApps, maxCount);
        suggestedAppsAdapter.updateApps(suggested);
        String query = appDrawerSearchEditText != null && appDrawerSearchEditText.getText() != null
                ? appDrawerSearchEditText.getText().toString().trim()
                : "";
        updateSuggestedSectionVisibility(query);
    }

    private void updateSuggestedSectionVisibility(@NonNull String query) {
        boolean show = query.isEmpty()
                && suggestedAppsAdapter != null
                && suggestedAppsAdapter.getItemCount() > 0;
        int vis = show ? View.VISIBLE : View.GONE;
        if (suggestedAppsHeader != null) suggestedAppsHeader.setVisibility(vis);
        if (suggestedAppsRecyclerView != null) suggestedAppsRecyclerView.setVisibility(vis);
        if (suggestedAppsDivider != null) suggestedAppsDivider.setVisibility(vis);
        if (allAppsHeader != null) {
            allAppsHeader.setVisibility(query.isEmpty() ? View.VISIBLE : View.GONE);
        }
    }

    private void updateAppCountLabel() {
        if (drawerAppCountText == null) {
            return;
        }
        int count = filteredApps.size();
        drawerAppCountText.setText(count == 1 ? "1 app" : count + " apps");
    }

    private List<AppInfo> getWhitelistedApps() {
        List<AppInfo> apps = new ArrayList<>();
        PackageManager pm = getPackageManager();
        boolean showAllApps = AppConfig.isShowAllAppsEnabled(this);

        if (showAllApps) {
            Intent mainIntent = new Intent(Intent.ACTION_MAIN);
            mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> resolveInfos = pm.queryIntentActivities(mainIntent, 0);
            Set<String> seen = new HashSet<>();
            for (ResolveInfo ri : resolveInfos) {
                if (ri.activityInfo == null) continue;
                if (!ri.activityInfo.enabled
                        || (ri.activityInfo.applicationInfo != null && !ri.activityInfo.applicationInfo.enabled)) {
                    continue;
                }
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(getPackageName()) || seen.contains(pkg)) continue;
                seen.add(pkg);
                try {
                    String label = AppConfig.resolveCustomAppLabel(pkg, ri.loadLabel(pm).toString());
                    Drawable icon = IconCache.getOrLoad(pm, pkg);
                    if (icon == null) icon = ri.loadIcon(pm);
                    apps.add(new AppInfo(pkg, label, icon));
                } catch (Exception e) {
                    Log.w(TAG, "Error loading app " + pkg, e);
                }
            }
        } else {
            Set<String> targetPackages = AppConfig.getEffectiveAllowedPackages(this);
            for (String packageName : targetPackages) {
                if (packageName == null || packageName.equals(getPackageName())) continue;
                try {
                    ApplicationInfo appInfo = pm.getApplicationInfo(packageName, 0);
                    if (!appInfo.enabled) {
                        continue;
                    }
                    Intent launchIntent = pm.getLaunchIntentForPackage(packageName);
                    if (launchIntent == null) {
                        Intent queryIntent = new Intent(Intent.ACTION_MAIN).setPackage(packageName);
                        List<ResolveInfo> activities = pm.queryIntentActivities(queryIntent, 0);
                        if (activities == null || activities.isEmpty()) {
                            continue;
                        }
                    }
                    Drawable appIcon = IconCache.getOrLoad(pm, packageName);
                    if (appIcon == null) appIcon = pm.getApplicationIcon(appInfo);
                    String appLabel = AppConfig.resolveCustomAppLabel(packageName, pm.getApplicationLabel(appInfo).toString());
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

    private void setupDockApps() {
        dockApps.clear();
        if (allApps.isEmpty()) {
            return;
        }

        Map<String, AppInfo> byPackage = new HashMap<>();
        for (AppInfo app : allApps) {
            byPackage.put(app.getPackageName(), app);
        }

        List<String> savedDock = launcherPrefs.getDockPackages();
        if (!savedDock.isEmpty()) {
            List<String> prunedDock = new ArrayList<>();
            for (String pkg : savedDock) {
                AppInfo match = byPackage.get(pkg);
                if (match != null && AppConfig.isAppAllowed(this, pkg) && !dockApps.contains(match)) {
                    dockApps.add(match);
                    prunedDock.add(pkg);
                    if (dockApps.size() >= LauncherPreferences.MAX_DOCK_SLOTS) {
                        break;
                    }
                }
            }
            if (prunedDock.size() != savedDock.size()) {
                launcherPrefs.setDockPackages(prunedDock);
            }
            if (!dockApps.isEmpty()) {
                return;
            }
        }

        // Seed default dock from allowed apps (up to 5 slots)
        String[] preferred = {
                "com.android.dialer",
                "com.android.mms",
                "com.android.camera2",
                "com.android.settings",
                "com.android.gallery3d"
        };
        for (String pkg : preferred) {
            AppInfo match = byPackage.get(pkg);
            if (match != null && !dockApps.contains(match)) {
                dockApps.add(match);
                if (dockApps.size() >= LauncherPreferences.MAX_DOCK_SLOTS) {
                    break;
                }
            }
        }
        for (AppInfo app : allApps) {
            if (!dockApps.contains(app)) {
                dockApps.add(app);
                if (dockApps.size() >= LauncherPreferences.MAX_DOCK_SLOTS) {
                    break;
                }
            }
        }
        List<String> seeded = new ArrayList<>();
        for (AppInfo app : dockApps) {
            seeded.add(app.getPackageName());
        }
        if (!seeded.isEmpty()) {
            launcherPrefs.setDockPackages(seeded);
        }
    }

    private void refreshHomeTilesFromPrefs() {
        if (homePagerAdapter == null) {
            return;
        }
        Map<String, AppInfo> byPackage = new HashMap<>();
        for (AppInfo app : allApps) {
            byPackage.put(app.getPackageName(), app);
        }

        SharedPreferences rawPrefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
        Set<String> knownPackages = rawPrefs.getStringSet(KEY_HOME_TILE_KNOWN_PACKAGES, null);
        Set<String> allAllowedSet = byPackage.keySet();

        List<String> savedTiles = launcherPrefs.getHomeTilePackages();
        List<AppInfo> updated = new ArrayList<>();
        if (savedTiles.isEmpty()) {
            int limit = Math.min(allApps.size(), 8);
            List<String> seeded = new ArrayList<>();
            for (int i = 0; i < limit; i++) {
                AppInfo app = allApps.get(i);
                updated.add(app);
                seeded.add(app.getPackageName());
            }
            if (!seeded.isEmpty()) {
                launcherPrefs.setHomeTilePackages(seeded);
            }
        } else {
            List<String> pruned = new ArrayList<>();
            for (String pkg : savedTiles) {
                AppInfo match = byPackage.get(pkg);
                if (match != null && AppConfig.isAppAllowed(this, pkg) && !updated.contains(match)) {
                    updated.add(match);
                    pruned.add(pkg);
                }
            }
            if (knownPackages != null) {
                for (AppInfo app : allApps) {
                    String pkg = app.getPackageName();
                    if (!knownPackages.contains(pkg) && !pruned.contains(pkg)) {
                        updated.add(app);
                        pruned.add(pkg);
                    }
                }
            }
            if (pruned.size() != savedTiles.size() || updated.size() != savedTiles.size()) {
                launcherPrefs.setHomeTilePackages(pruned);
            }
        }

        if (!allAllowedSet.isEmpty()) {
            rawPrefs.edit().putStringSet(KEY_HOME_TILE_KNOWN_PACKAGES, new HashSet<>(allAllowedSet)).apply();
        }

        homeTileApps.clear();
        homeTileApps.addAll(updated);
        homePagerAdapter.updateHomeApps(new ArrayList<>(homeTileApps));
        if (homePageIndicator != null && homeViewPager != null) {
            homePageIndicator.syncFromPagerAdapter(homeViewPager);
        }
    }

    @Nullable
    private AppInfo findAllowedAppByPackage(@NonNull String packageName) {
        if (!AppConfig.isAppAllowed(this, packageName)) {
            return null;
        }
        for (AppInfo app : allApps) {
            if (packageName.equals(app.getPackageName())) {
                return app;
            }
        }
        return null;
    }

    // --- Interactive Sheets & Customization ---

    private void openHomeOptionsSheet() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        try {
            HomeOptionsBottomSheet.show(this, new HomeOptionsBottomSheet.HomeOptionsListener() {
                @Override
                public void onOpenWallpaperStyle() {
                    openWallpaperStyle();
                }

                @Override
                public void onOpenWidgets() {
                    openWidgetPickerSheet();
                }

                @Override
                public void onCustomizeHomeTiles() {
                    showCustomizeHomeTilesDialog();
                }

                @Override
                public void onShowHomeLabelsChanged(boolean showLabels) {
                    if (homePagerAdapter != null) {
                        homePagerAdapter.setShowLabels(showLabels);
                    }
                }

                @Override
                public void onOpenAdminDashboard() {
                    openAdminDashboardOrPrompt();
                }

                @Override
                public void onSignOutRequested() {
                    showLogoutConfirmationDialog();
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Unable to open home options", e);
            Toast.makeText(this, "Unable to open Home options", Toast.LENGTH_SHORT).show();
        }
    }

    private void openWidgetPickerSheet() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        try {
            WidgetPickerBottomSheet.show(this, this::refreshWidgetsAndPages);
        } catch (Exception e) {
            Log.e(TAG, "Unable to open widget picker", e);
            Toast.makeText(this, "Unable to open Widgets", Toast.LENGTH_SHORT).show();
        }
    }

    private void showWidgetQuickActionsDialog(@NonNull String widgetId) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        WidgetRegistry.WidgetSpec spec = WidgetRegistry.getWidgetSpec(widgetId);
        String title = spec != null ? spec.title : "Widget";
        boolean isHeader = WidgetRegistry.WIDGET_AT_A_GLANCE.equals(widgetId);

        List<String> actions = new ArrayList<>();
        actions.add("Remove widget");
        if (!isHeader) {
            int currentPage = WidgetRegistry.getWidgetPage(this, widgetId);
            int targetPage = currentPage == 0 ? 1 : 0;
            actions.add("Move to Page " + (targetPage + 1));
        }
        actions.add("Add / Customize widgets");
        actions.add("Home options");

        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setItems(actions.toArray(new String[0]), (dialog, which) -> {
                    String choice = actions.get(which);
                    if ("Remove widget".equals(choice)) {
                        WidgetRegistry.setWidgetEnabled(this, widgetId, false);
                        refreshWidgetsAndPages();
                        Toast.makeText(this, title + " removed", Toast.LENGTH_SHORT).show();
                    } else if (choice.startsWith("Move to Page ")) {
                        int currentPage = WidgetRegistry.getWidgetPage(this, widgetId);
                        int targetPage = currentPage == 0 ? 1 : 0;
                        WidgetRegistry.setWidgetPage(this, widgetId, targetPage);
                        refreshWidgetsAndPages();
                        Toast.makeText(this, "Moved to Page " + (targetPage + 1), Toast.LENGTH_SHORT).show();
                    } else if ("Add / Customize widgets".equals(choice)) {
                        openWidgetPickerSheet();
                    } else {
                        openHomeOptionsSheet();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showGridAndIconShapeDialog() {
        if (isFinishing() || isDestroyed() || launcherPrefs == null) {
            return;
        }
        String[] options = {
                "Icon Shape: Squircle",
                "Icon Shape: Circle",
                "Icon Shape: Rounded Square",
                "Icon Shape: Teardrop",
                "Icon Shape: Pebble",
                "Grid Size: 4×4",
                "Grid Size: 4×5",
                "Grid Size: 5×5",
                "Grid Size: 5×6"
        };
        new MaterialAlertDialogBuilder(this)
                .setTitle("Grid & Icon Shape")
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            launcherPrefs.setIconShape(LauncherPreferences.SHAPE_SQUIRCLE);
                            break;
                        case 1:
                            launcherPrefs.setIconShape(LauncherPreferences.SHAPE_CIRCLE);
                            break;
                        case 2:
                            launcherPrefs.setIconShape(LauncherPreferences.SHAPE_ROUNDED_SQUARE);
                            break;
                        case 3:
                            launcherPrefs.setIconShape(LauncherPreferences.SHAPE_TEARDROP);
                            break;
                        case 4:
                            launcherPrefs.setIconShape(LauncherPreferences.SHAPE_PEBBLE);
                            break;
                        case 5:
                            launcherPrefs.setGridPreset(LauncherPreferences.GRID_4X4);
                            applyGridConfigToAdapters();
                            break;
                        case 6:
                            launcherPrefs.setGridPreset(LauncherPreferences.GRID_4X5);
                            applyGridConfigToAdapters();
                            break;
                        case 7:
                            launcherPrefs.setGridPreset(LauncherPreferences.GRID_5X5);
                            applyGridConfigToAdapters();
                            break;
                        case 8:
                            launcherPrefs.setGridPreset(LauncherPreferences.GRID_5X6);
                            applyGridConfigToAdapters();
                            break;
                    }
                    refreshAllIconAdapters();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showAppContextSheet(@NonNull AppInfo appInfo) {
        AppContextBottomSheet.show(this, appInfo, new AppContextBottomSheet.AppContextListener() {
            @Override
            public void onPinStateChanged(@NonNull AppInfo app, boolean isPinnedToHome) {
                refreshHomeTilesFromPrefs();
            }

            @Override
            public void onDockStateChanged(@NonNull AppInfo app, boolean isInDock) {
                setupDockApps();
                if (dockAdapter != null) {
                    dockAdapter.updateDockApps(new ArrayList<>(dockApps));
                }
            }

            @Override
            public void onRequestSystemAppInfo(@NonNull AppInfo app) {
                promptAdminPassword(
                        "Admin Verification",
                        "Enter Admin password to open System App Info for " + app.getLabel() + ":",
                        "Open",
                        () -> openSystemAppInfo(app.getPackageName())
                );
            }
        });
    }

    private void openSystemAppInfo(@NonNull String packageName) {
        try {
            getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE)
                    .edit()
                    .putLong(AppConfig.KEY_SETTINGS_UNLOCKED_UNTIL,
                            System.currentTimeMillis() + AppConfig.SETTINGS_UNLOCK_DURATION_MS)
                    .apply();
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.fromParts("package", packageName, null));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            Log.e(TAG, "Unable to open system app info", e);
            Toast.makeText(this, R.string.could_not_open_settings, Toast.LENGTH_SHORT).show();
        }
    }

    private void openWallpaperStyle() {
        try {
            Intent intent = new Intent(this, WallpaperStyleActivity.class);
            startActivity(intent);
            if (!AdvancedAnimationUtils.isReducedMotion(this)) {
                overridePendingTransition(R.anim.slide_up_fade_in, android.R.anim.fade_out);
            }
        } catch (Exception e) {
            Log.e(TAG, "Unable to open Wallpaper & style", e);
            Toast.makeText(this, "Unable to open Wallpaper & style", Toast.LENGTH_SHORT).show();
        }
    }

    private void openAdminDashboardOrPrompt() {
        if (sessionManager != null && sessionManager.isAdmin()) {
            startActivity(new Intent(this, AdminDashboardActivity.class));
            return;
        }
        promptAdminPassword(
                "Admin Access",
                "Enter Admin password to open Admin Dashboard:",
                "Continue",
                () -> startActivity(new Intent(this, AdminDashboardActivity.class))
        );
    }

    private void showKioskShieldStatusDialog() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        boolean isAdmin = sessionManager != null && sessionManager.isAdmin();
        String user = sessionManager != null ? sessionManager.getEmployeeName() : "";
        boolean kioskActive = BrahmastraDeviceAdminReceiver.isKioskModeActive(this);

        StringBuilder msg = new StringBuilder();
        msg.append("Kiosk Enforcement: ").append(kioskActive ? "Active" : "Standby");
        if (!TextUtils.isEmpty(user)) {
            msg.append("\nOperator: ").append(user);
        }
        msg.append("\nAllowed Apps: ").append(allApps.size());

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                .setTitle("Brahmastra Kiosk Shield")
                .setMessage(msg.toString())
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(R.string.logout, (d, w) -> showLogoutConfirmationDialog());

        if (isAdmin) {
            builder.setNeutralButton(R.string.admin_dashboard_title, (d, w) -> openAdminDashboardOrPrompt());
        }
        if (isFinishing() || isDestroyed()) {
            return;
        }
        builder.show();
    }

    private void showCustomizeHomeTilesDialog() {
        if (isFinishing() || isDestroyed() || launcherPrefs == null) {
            return;
        }
        List<AppInfo> snapshot = new ArrayList<>(allApps);
        if (snapshot.isEmpty()) {
            Toast.makeText(this, "No apps available to pin", Toast.LENGTH_SHORT).show();
            return;
        }
        List<String> current = new ArrayList<>(launcherPrefs.getHomeTilePackages());
        String[] labels = new String[snapshot.size()];
        boolean[] checked = new boolean[snapshot.size()];
        for (int i = 0; i < snapshot.size(); i++) {
            labels[i] = snapshot.get(i).getLabel();
            checked[i] = current.contains(snapshot.get(i).getPackageName());
        }

        new MaterialAlertDialogBuilder(this)
                .setTitle("Customize Home Screen Tiles")
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> {
                    String pkg = snapshot.get(which).getPackageName();
                    if (isChecked) {
                        if (!current.contains(pkg)) {
                            current.add(pkg);
                        }
                    } else {
                        current.remove(pkg);
                    }
                })
                .setPositiveButton("Save", (dialog, which) -> {
                    launcherPrefs.setHomeTilePackages(current);
                    refreshHomeTilesFromPrefs();
                    Toast.makeText(this, "Home screen tiles updated", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showSwitchUserLogoutDialog() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle("Switch User / Sign Out")
                .setMessage("Sign out of the current session and return to the login screen to switch accounts?")
                .setPositiveButton("Sign Out", (dialog, which) -> performLogout())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showLogoutConfirmationDialog() {
        promptAdminPassword(
                getString(R.string.logout_title),
                "Enter Admin password to sign out of Brahmastra Launcher:",
                getString(R.string.logout),
                this::performLogout
        );
    }

    private void performLogout() {
        authorizeKioskExit();

        if (sessionManager != null) {
            sessionManager.clearSession();
        }

        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        intent.putExtra("should_logout", true);
        startActivity(intent);
        finish();
    }

    // --- App Launch & Admin Password Verification ---

    private void launchApp(@NonNull AppInfo appInfo) {
        handleAppLaunchWithSettingsGate(appInfo.getPackageName(), () -> launchAppInternal(appInfo));
    }

    private void launchAppInternal(@Nullable AppInfo appInfo) {
        if (appInfo == null || !AppConfig.isAppAllowed(this, appInfo.getPackageName())) {
            Toast.makeText(this, "App is not permitted by Administrator", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            PackageManager pm = getPackageManager();
            Intent intent = pm.getLaunchIntentForPackage(appInfo.getPackageName());
            if (intent == null) {
                Intent queryIntent = new Intent(Intent.ACTION_MAIN).setPackage(appInfo.getPackageName());
                List<ResolveInfo> activities = pm.queryIntentActivities(queryIntent, 0);
                if (activities != null && !activities.isEmpty() && activities.get(0).activityInfo != null) {
                    intent = new Intent(Intent.ACTION_MAIN);
                    intent.setComponent(new ComponentName(
                            appInfo.getPackageName(), activities.get(0).activityInfo.name));
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                }
            }

            if (intent != null) {
                AppUsageTracker.recordLaunch(this, appInfo.getPackageName());
                refreshSuggestedApps();

                if (AdvancedAnimationUtils.isReducedMotion(this)) {
                    startActivity(intent);
                } else {
                    ActivityOptions options = ActivityOptions.makeCustomAnimation(
                            this, R.anim.slide_up_fade_in, android.R.anim.fade_out);
                    startActivity(intent, options.toBundle());
                }

                if (isDrawerOpen()) {
                    closeAppDrawer();
                }
            } else {
                Toast.makeText(this, "Cannot launch " + appInfo.getLabel(), Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error launching app: " + appInfo.getPackageName(), e);
            Toast.makeText(this, R.string.error_launching_app, Toast.LENGTH_SHORT).show();
        }
    }

    // --- Kiosk Lifecycle, Permissions & Receivers ---

    @Override
    protected void onResumeKiosk() {
        if (sessionManager != null && !sessionManager.validateSessionAndLogoutIfExpired(this)) {
            authorizeKioskExit();
            finish();
            return;
        }

        if (pendingThemeRecreate || hasThemeModeChanged()) {
            pendingThemeRecreate = false;
            ThemedIconHelper.clearCache();
            recreateSmoothly();
            return;
        }
        if (hasDynamicColorChanged()) {
            applyActiveDynamicColors();
        }

        if (backgroundExecutor != null && !backgroundExecutor.isShutdown()) {
            backgroundExecutor.execute(() -> {
                boolean compromised = SecurityIntegrityChecker.isDeviceCompromised(getApplicationContext());
                if (compromised) {
                    mainHandler.post(() -> {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        Log.e(TAG, "Device integrity compromise detected");
                        SecurityAuditLogger.log(this, "TAMPER_DETECTED", "Root or debugger detected");
                        if (BrahmastraDeviceAdminReceiver.isAdminActive(this)) {
                            BrahmastraDeviceAdminReceiver.lockDevice(this);
                        }
                    });
                }
            });
        }

        MdmPolicySyncManager.applyManagedRestrictions(this);

        String currentSig = buildAppsConfigSignature();
        if (!currentSig.equals(lastAppsConfigSignature)) {
            lastAppsConfigSignature = currentSig;
            loadApps();
        }

        try {
            DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(Context.DEVICE_POLICY_SERVICE);
            if (dpm != null && dpm.isLockTaskPermitted(getPackageName())) {
                startLockTask();
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not start LockTask mode: " + e.getMessage());
        }

        if (BrahmastraDeviceAdminReceiver.isKioskModeActive(this)) {
            try {
                KioskPersistenceService.startService(this);
            } catch (Exception e) {
                Log.w(TAG, "Could not ensure KioskPersistenceService: " + e.getMessage());
            }
        }

        if (!guidedPermissionWizardShown && sessionManager != null && sessionManager.isAdmin()) {
            guidedPermissionWizardShown = true;
            PermissionManager pm = new PermissionManager(this);
            PermissionManager.PermissionCheckResult check = pm.checkFullPermissions();
            if (!check.hasAllPermissions()) {
                pm.showGuidedPermissionWizard(this);
            }
        } else if (!defaultLauncherPromptShownThisSession && !PermissionUtils.isDefaultLauncher(this)) {
            defaultLauncherPromptShownThisSession = true;
            promptSetDefaultLauncher();
        } else if (!Settings.canDrawOverlays(this)) {
            if (!overlayPermissionWarningShown) {
                overlayPermissionWarningShown = true;
                mainHandler.postDelayed(this::checkAndRequestOverlayPermission, 1000);
            }
        }

        if (Settings.canDrawOverlays(this)) {
            overlayPermissionWarningShown = false;
            startOverlayService();
        }

        refreshWidgetsAndPages();
        refreshAllIconAdapters();
        applySurfaceTranslucentStyling();
        updateWallpaperContrastUi();
        loadWallpaper();
        refreshWallpaperIfChanged();
    }

    private void recreateSmoothly() {
        recreate();
        if (!AdvancedAnimationUtils.isReducedMotion(this)) {
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK
                || keyCode == KeyEvent.KEYCODE_HOME
                || keyCode == KeyEvent.KEYCODE_APP_SWITCH) {
            if (keyCode == KeyEvent.KEYCODE_BACK && isDrawerOpen()) {
                closeAppDrawer();
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void checkAndRequestStoragePermission() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (!StoragePermissionHelper.hasStoragePermission(this)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Storage Permission Required")
                    .setMessage(StoragePermissionHelper.getPermissionExplanation())
                    .setPositiveButton("Grant Permission", (dialog, which) ->
                            StoragePermissionHelper.requestStoragePermission(this))
                    .setNegativeButton("Skip", (dialog, which) ->
                            Toast.makeText(this, "Custom wallpapers will not be available without storage permission", Toast.LENGTH_LONG).show())
                    .show();
        }
    }

    private void checkAndRequestOverlayPermission() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle("Kiosk Mode Permission")
                    .setMessage("To enable secure kiosk mode and block the status bar, please grant the 'Display over other apps' permission.")
                    .setPositiveButton("Grant Permission", (dialog, which) -> {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName()));
                        overlayPermissionLauncher.launch(intent);
                    })
                    .setNegativeButton("Skip", (dialog, which) ->
                            Toast.makeText(this, "Kiosk mode will be limited without overlay permission", Toast.LENGTH_LONG).show())
                    .show();
        } else {
            startOverlayService();
        }
    }

    private void startOverlayService() {
        if (Settings.canDrawOverlays(this)) {
            OverlayService.startOverlayService(this);
        }
    }

    private void promptSetDefaultLauncher() {
        try {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.admin_default_launcher_title)
                    .setMessage("Set Brahmastra as the default Home launcher to keep kiosk mode active when Home is pressed.")
                    .setPositiveButton("Set Default", (dialog, which) -> {
                        try {
                            Intent intent = PermissionUtils.createDefaultLauncherIntent(this);
                            defaultLauncherResultLauncher.launch(intent);
                        } catch (Exception e) {
                            Log.e(TAG, "Error launching default launcher prompt", e);
                        }
                    })
                    .setNegativeButton("Later", null)
                    .show();
        } catch (Exception e) {
            Log.w(TAG, "Error showing default launcher dialog", e);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == StoragePermissionHelper.PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                loadWallpaper();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == StoragePermissionHelper.MANAGE_STORAGE_REQUEST_CODE
                && StoragePermissionHelper.hasStoragePermission(this)) {
            loadWallpaper();
        }
    }

    private void registerAppRefreshReceiver() {
        if (appRefreshReceiverRegistered) {
            return;
        }
        appRefreshReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                Log.d(TAG, "Received app refresh broadcast: " + (intent != null ? intent.getAction() : "null"));
                if (mainHandler != null) {
                    mainHandler.removeCallbacks(pendingAppRefreshRunnable);
                    mainHandler.postDelayed(pendingAppRefreshRunnable, 250L);
                } else {
                    loadApps();
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(AppConfig.ACTION_REFRESH_APP_LIST);
        filter.addAction(AppConfig.ACTION_APP_CHANGED);
        ContextCompat.registerReceiver(this, appRefreshReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
        appRefreshReceiverRegistered = true;
    }

    private void refreshWallpaperIfChanged() {
        if (!LauncherPreferences.WALLPAPER_TYPE_DOWNLOADS.equals(launcherPrefs.getWallpaperType())) {
            return;
        }
        if (backgroundExecutor == null || backgroundExecutor.isShutdown()) {
            return;
        }
        backgroundExecutor.execute(() -> {
            try {
                com.example.brahmastra.utils.WallpaperManager wm =
                        new com.example.brahmastra.utils.WallpaperManager(getApplicationContext());
                if (wm.hasWallpaperChanged()) {
                    Bitmap prepared = wm.loadCustomWallpaperBitmapOffThread();
                    int fallbackRes = wm.getDefaultWallpaperDrawableRes();
                    if (mainHandler != null) {
                        mainHandler.post(() -> {
                            if (!isFinishing() && !isDestroyed() && wallpaperImageView != null) {
                                wm.applyPreparedWallpaperWithFade(wallpaperImageView, prepared, fallbackRes);
                            } else if (prepared != null && !prepared.isRecycled()) {
                                prepared.recycle();
                            }
                        });
                    } else if (prepared != null && !prepared.isRecycled()) {
                        prepared.recycle();
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Error checking wallpaper changes", e);
            }
        });
    }

    private void navigateToLoginWithError(String errorMessage) {
        try {
            Toast.makeText(this, errorMessage, Toast.LENGTH_LONG).show();
            authorizeKioskExit();
            Intent intent = new Intent(this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            intent.putExtra("error_message", errorMessage);
            intent.putExtra("should_logout", true);
            startActivity(intent);
            finish();
        } catch (Exception e) {
            Log.e(TAG, "Failed to navigate to login with error", e);
            authorizeKioskExit();
            finish();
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
    protected void onDestroyKiosk() {
        if (launcherPrefs != null && prefChangeListener != null) {
            launcherPrefs.unregisterListener(prefChangeListener);
            prefChangeListener = null;
        }
        if (appRefreshReceiverRegistered && appRefreshReceiver != null) {
            try {
                unregisterReceiver(appRefreshReceiver);
            } catch (Exception e) {
                Log.w(TAG, "Error unregistering app refresh receiver", e);
            }
            appRefreshReceiverRegistered = false;
        }
        if (backgroundExecutor != null) {
            backgroundExecutor.shutdown();
        }
        if (mainHandler != null) {
            mainHandler.removeCallbacksAndMessages(null);
        }
    }
}
