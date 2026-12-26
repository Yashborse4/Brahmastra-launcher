package com.example.brahmastra;

import android.app.ActivityOptions;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ClipData;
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
import android.view.DragEvent;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.Display;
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
import androidx.recyclerview.widget.SimpleItemAnimator;
import androidx.viewpager2.widget.CompositePageTransformer;
import androidx.viewpager2.widget.MarginPageTransformer;
import androidx.viewpager2.widget.ViewPager2;

import com.example.brahmastra.adapters.HomePagerAdapter;
import com.example.brahmastra.adapters.ModernAppAdapter;
import com.example.brahmastra.adapters.ModernDockAdapter;
import com.example.brahmastra.managers.MdmPolicySyncManager;
import com.example.brahmastra.managers.PermissionManager;
import com.example.brahmastra.managers.SystemControlManager;
import com.example.brahmastra.models.AppInfo;
import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;
import com.example.brahmastra.services.KioskPersistenceService;
import com.example.brahmastra.services.OverlayService;
import com.example.brahmastra.sheets.AppContextBottomSheet;
import com.example.brahmastra.sheets.HomeOptionsBottomSheet;
import com.example.brahmastra.sheets.WidgetPickerBottomSheet;
import com.example.brahmastra.utils.AdvancedAnimationUtils;
import com.example.brahmastra.utils.DynamicColorApplier;
import com.example.brahmastra.utils.HomePagesLayoutHelper;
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
import java.lang.ref.WeakReference;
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
import java.util.concurrent.atomic.AtomicInteger;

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
    private ModernAppAdapter appsAdapter;
    private String lastAppsConfigSignature = "";

    // Preferences & Theme Tracking
    private LauncherPreferences launcherPrefs;
    private int appliedThemeMode;
    private String appliedColorCacheKey = "";
    private boolean pendingThemeRecreate = false;
    private SharedPreferences.OnSharedPreferenceChangeListener prefChangeListener;

    // Zone-based Gesture Constants & State
    private static final float EDGE_GESTURE_EXCLUSION_DP = 28f;
    private static final float DRAWER_OPEN_ZONE_FRACTION = 0.28f;
    private static final float DRAWER_OPEN_MIN_DISTANCE_DP = 56f;
    private static final float DRAWER_OPEN_MIN_VELOCITY_DP_S = 350f;
    private static final float DRAWER_CLOSE_HEADER_ZONE_DP = 96f;
    private static final float DRAWER_CLOSE_MIN_DISTANCE_DP = 56f;
    private static final float DRAWER_CLOSE_MIN_VELOCITY_DP_S = 350f;
    private static final float VERTICAL_ANGLE_RATIO = 1.5f;

    private static final int GESTURE_NONE = 0;
    private static final int GESTURE_HOME_OPEN_DRAWER = 1;
    private static final int GESTURE_DRAWER_CLOSE = 2;

    // Threading & Gestures
    private ExecutorService backgroundExecutor;
    private Handler mainHandler;
    private final AtomicInteger filterGeneration = new AtomicInteger(0);
    private int touchSlop;
    private float edgeExclusionPx;
    private float openMinDistancePx;
    private float openMinVelocityPxPerSec;
    private float closeHeaderZonePx;
    private float closeMinDistancePx;
    private float closeMinVelocityPxPerSec;
    private float swipeDownX;
    private float swipeDownY;
    private int activeGestureMode = GESTURE_NONE;
    private boolean gestureTriggered = false;
    private VelocityTracker velocityTracker;
    private boolean pendingFocusSearchOnExpand = false;
    private SpringAnimation scrimAlphaSpring;

    // Broadcast receiver
    private BroadcastReceiver appRefreshReceiver;
    private boolean appRefreshReceiverRegistered = false;
    private boolean jumpedToDefaultHomePage = false;
    private final Runnable pendingAppRefreshRunnable = this::loadApps;

    // Session prompt flags
    private static boolean overlayPermissionWarningShown = false;
    private static boolean guidedPermissionWizardShown = false;
    private static boolean defaultLauncherPromptShownThisSession = false;

    // Drag-and-Drop Constants & State
    private static final float DRAG_EDGE_ZONE_DP = 48f;
    private static final long DRAG_EDGE_DWELL_MS = 420L;
    private static final int MAX_HOME_PAGES = HomePagesLayoutHelper.DEFAULT_MAX_PAGES;

    private View dragEdgeLeft;
    private View dragEdgeRight;
    private float dragEdgeZonePx;
    private Handler dragHandler;
    private int activeEdgeDirection = 0; // -1 left, 0 none, +1 right
    private boolean tempSlideCreatedForDrag = false;
    private float dragStartX = 0f;
    private float dragStartY = 0f;
    private boolean dragMovedPastSlop = false;
    @Nullable
    private AppInfo lastDraggedApp = null;
    @Nullable
    private WeakReference<View> draggedViewRef = null;
    private final Runnable leftEdgeDwellRunnable = () -> {
        if (homeViewPager == null) return;
        int current = homeViewPager.getCurrentItem();
        if (current > 0) {
            UiPolishUtils.performClockTickHaptic(homeViewPager);
            homeViewPager.setCurrentItem(current - 1, true);
        }
    };
    private final Runnable rightEdgeDwellRunnable = () -> {
        if (homeViewPager == null || homePagerAdapter == null) return;
        int current = homeViewPager.getCurrentItem();
        int count = homePagerAdapter.getItemCount();
        if (current < count - 1) {
            UiPolishUtils.performClockTickHaptic(homeViewPager);
            homeViewPager.setCurrentItem(current + 1, true);
        } else if (current == count - 1 && !tempSlideCreatedForDrag && count < MAX_HOME_PAGES) {
            tempSlideCreatedForDrag = true;
            int newIndex = homePagerAdapter.appendTemporaryEmptyPage();
            if (homePageIndicator != null) {
                homePageIndicator.syncFromPagerAdapter(homeViewPager);
            }
            UiPolishUtils.performClockTickHaptic(homeViewPager);
            homeViewPager.setCurrentItem(newIndex, true);
        }
    };

    private final ActivityResultLauncher<Intent> wallpaperStyleLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    String action = result.getData().getStringExtra(WallpaperStyleActivity.EXTRA_ACTION);
                    if (WallpaperStyleActivity.ACTION_CUSTOMIZE_HOME_TILES.equals(action)) {
                        showCustomizeHomeTilesDialog();
                    } else if (WallpaperStyleActivity.ACTION_MANAGE_WIDGETS.equals(action)) {
                        openWidgetPickerSheet();
                    }
                }
            });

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
        enableHighRefreshRate();
        IconCache.configureForDevice(this);
        ThemedIconHelper.configureForDevice(this);

        try {
            if (BuildConfig.REQUIRE_LOGIN) {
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
            } else {
                // Mobile edition: no login screen, show all installed apps by default
                SharedPreferences prefs = getSharedPreferences(AppConfig.PREF_NAME, MODE_PRIVATE);
                if (!prefs.contains(AppConfig.KEY_SHOW_ALL_APPS)) {
                    prefs.edit().putBoolean(AppConfig.KEY_SHOW_ALL_APPS, true).apply();
                }
                getSharedPreferences("SetupPrefs", MODE_PRIVATE)
                        .edit()
                        .putBoolean("isSetupComplete", true)
                        .apply();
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
            float density = getResources().getDisplayMetrics().density;
            edgeExclusionPx = EDGE_GESTURE_EXCLUSION_DP * density;
            openMinDistancePx = DRAWER_OPEN_MIN_DISTANCE_DP * density;
            openMinVelocityPxPerSec = DRAWER_OPEN_MIN_VELOCITY_DP_S * density;
            closeHeaderZonePx = DRAWER_CLOSE_HEADER_ZONE_DP * density;
            closeMinDistancePx = DRAWER_CLOSE_MIN_DISTANCE_DP * density;
            closeMinVelocityPxPerSec = DRAWER_CLOSE_MIN_VELOCITY_DP_S * density;
            dragEdgeZonePx = DRAG_EDGE_ZONE_DP * density;
            dragHandler = new Handler(Looper.getMainLooper());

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
        allAppsHeader = findViewById(R.id.allAppsHeader);
        btnDrawerLogout = findViewById(R.id.btnDrawerLogout);
        appsRecyclerView = findViewById(R.id.appsRecyclerView);
        drawerEmptyStateText = findViewById(R.id.drawerEmptyStateText);
        alphabetFastScroller = findViewById(R.id.alphabetFastScroller);
        fastScrollBubble = findViewById(R.id.fastScrollBubble);
        dragEdgeLeft = findViewById(R.id.dragEdgeLeft);
        dragEdgeRight = findViewById(R.id.dragEdgeRight);

        setupHomeDropTarget();

        if (homeSearchPill != null) {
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
            public void onDoubleTapCanvas() {
                if (BrahmastraDeviceAdminReceiver.isAdminActive(ModernLauncherActivity.this)) {
                    UiPolishUtils.performTapHaptic(coordinatorLayout);
                    BrahmastraDeviceAdminReceiver.lockDevice(ModernLauncherActivity.this);
                } else {
                    Toast.makeText(ModernLauncherActivity.this,
                            "Enable Device Admin to double-tap lock", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onAppDragStart(@NonNull AppInfo appInfo, @NonNull View iconView, int sourcePage) {
                startAppDrag(appInfo, iconView, false, sourcePage);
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
            homeViewPager.setOffscreenPageLimit(1);
            homeViewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
                @Override
                public void onPageScrollStateChanged(int state) {
                    View inner = homeViewPager != null ? homeViewPager.getChildAt(0) : null;
                    if (inner == null) {
                        return;
                    }
                    if (state == ViewPager2.SCROLL_STATE_DRAGGING
                            || state == ViewPager2.SCROLL_STATE_SETTLING) {
                        if (inner.getLayerType() != View.LAYER_TYPE_HARDWARE) {
                            inner.setLayerType(View.LAYER_TYPE_HARDWARE, null);
                        }
                    } else if (inner.getLayerType() != View.LAYER_TYPE_NONE) {
                        inner.setLayerType(View.LAYER_TYPE_NONE, null);
                    }
                }
            });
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
        updateDockVisibility();
    }

    private void updateDockVisibility() {
        if (dockContainer != null) {
            dockContainer.setVisibility(View.GONE);
        }
    }

    private void setupDrawerLists() {
        int spanCount = getResponsiveDrawerColumns();

        if (appsRecyclerView != null) {
            appsRecyclerView.setHasFixedSize(true);
            appsRecyclerView.setItemViewCacheSize(24);
            if (appsRecyclerView.getItemAnimator() instanceof SimpleItemAnimator) {
                ((SimpleItemAnimator) appsRecyclerView.getItemAnimator()).setSupportsChangeAnimations(false);
            }
            appsRecyclerView.setLayoutManager(new GridLayoutManager(this, spanCount));
            appsAdapter = new ModernAppAdapter(filteredApps, this::launchApp);
            appsAdapter.setShowLabels(true);
            appsAdapter.setUseWallpaperOverlayText(false, false);
            appsAdapter.setOnAppLongClickListener((app, anchor) -> showAppContextSheet(app));
            appsAdapter.setOnAppDragStartListener((app, iconView) -> startAppDrag(app, iconView, true, -1));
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
            case BottomSheetBehavior.STATE_DRAGGING:
            case BottomSheetBehavior.STATE_SETTLING:
                if (appDrawerContainer != null
                        && appDrawerContainer.getLayerType() != View.LAYER_TYPE_HARDWARE) {
                    appDrawerContainer.setLayerType(View.LAYER_TYPE_HARDWARE, null);
                }
                break;

            case BottomSheetBehavior.STATE_EXPANDED:
                if (appDrawerContainer != null
                        && appDrawerContainer.getLayerType() != View.LAYER_TYPE_NONE) {
                    appDrawerContainer.setLayerType(View.LAYER_TYPE_NONE, null);
                }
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
                if (appDrawerContainer != null
                        && appDrawerContainer.getLayerType() != View.LAYER_TYPE_NONE) {
                    appDrawerContainer.setLayerType(View.LAYER_TYPE_NONE, null);
                }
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
        if (bottomSheetBehavior == null || coordinatorLayout == null) {
            return super.dispatchTouchEvent(ev);
        }

        int state = bottomSheetBehavior.getState();
        int action = ev.getActionMasked();

        if (action == MotionEvent.ACTION_DOWN) {
            swipeDownX = ev.getX();
            swipeDownY = ev.getY();
            gestureTriggered = false;
            activeGestureMode = GESTURE_NONE;

            if (velocityTracker == null) {
                velocityTracker = VelocityTracker.obtain();
            } else {
                velocityTracker.clear();
            }
            velocityTracker.addMovement(ev);

            float rootW = coordinatorLayout.getWidth();
            float rootH = coordinatorLayout.getHeight();
            boolean inCenterX = swipeDownX >= edgeExclusionPx && swipeDownX <= (rootW - edgeExclusionPx);

            if (inCenterX && rootH > 0f) {
                if (state == BottomSheetBehavior.STATE_HIDDEN) {
                    if (swipeDownY >= rootH * (1f - DRAWER_OPEN_ZONE_FRACTION)) {
                        activeGestureMode = GESTURE_HOME_OPEN_DRAWER;
                    }
                } else if (state == BottomSheetBehavior.STATE_EXPANDED && appDrawerContainer != null) {
                    float drawerTop = appDrawerContainer.getTop();
                    boolean inHeaderZone = swipeDownY >= drawerTop
                            && swipeDownY <= drawerTop + closeHeaderZonePx;
                    boolean appsAtTop = appsRecyclerView == null || !appsRecyclerView.canScrollVertically(-1);
                    if (inHeaderZone || appsAtTop) {
                        activeGestureMode = GESTURE_DRAWER_CLOSE;
                    }
                }
            }
            return super.dispatchTouchEvent(ev);
        }

        if (velocityTracker != null) {
            velocityTracker.addMovement(ev);
        }

        if (action == MotionEvent.ACTION_MOVE && activeGestureMode != GESTURE_NONE && !gestureTriggered) {
            float dx = ev.getX() - swipeDownX;
            float dy = ev.getY() - swipeDownY;
            float absDx = Math.abs(dx);
            float absDy = Math.abs(dy);

            if (activeGestureMode == GESTURE_HOME_OPEN_DRAWER) {
                if (absDx > touchSlop && absDx > absDy) {
                    activeGestureMode = GESTURE_NONE;
                } else if (dy < 0f && absDy > absDx * VERTICAL_ANGLE_RATIO && absDy >= openMinDistancePx) {
                    gestureTriggered = true;
                    UiPolishUtils.performGestureStartHaptic(coordinatorLayout);
                    openAppDrawer();
                    ev.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(ev);
                    return true;
                }
            } else if (activeGestureMode == GESTURE_DRAWER_CLOSE) {
                if (absDx > touchSlop && absDx > absDy) {
                    activeGestureMode = GESTURE_NONE;
                } else if (dy > 0f && absDy > absDx * VERTICAL_ANGLE_RATIO && absDy >= closeMinDistancePx) {
                    gestureTriggered = true;
                    UiPolishUtils.performGestureEndHaptic(appDrawerContainer);
                    closeAppDrawer();
                    ev.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(ev);
                    return true;
                }
            }
            return super.dispatchTouchEvent(ev);
        }

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            boolean consume = gestureTriggered;
            if (!gestureTriggered && action == MotionEvent.ACTION_UP && activeGestureMode != GESTURE_NONE) {
                float dx = ev.getX() - swipeDownX;
                float dy = ev.getY() - swipeDownY;
                float absDx = Math.abs(dx);
                float absDy = Math.abs(dy);
                float vy = 0f;
                if (velocityTracker != null) {
                    velocityTracker.computeCurrentVelocity(1000);
                    vy = velocityTracker.getYVelocity();
                }

                if (activeGestureMode == GESTURE_HOME_OPEN_DRAWER
                        && dy < 0f
                        && absDy > absDx * VERTICAL_ANGLE_RATIO
                        && absDy >= touchSlop * 2f
                        && vy <= -openMinVelocityPxPerSec) {
                    UiPolishUtils.performGestureStartHaptic(coordinatorLayout);
                    openAppDrawer();
                    consume = true;
                } else if (activeGestureMode == GESTURE_DRAWER_CLOSE
                        && dy > 0f
                        && absDy > absDx * VERTICAL_ANGLE_RATIO
                        && absDy >= touchSlop * 2f
                        && vy >= closeMinVelocityPxPerSec) {
                    UiPolishUtils.performGestureEndHaptic(appDrawerContainer);
                    closeAppDrawer();
                    consume = true;
                }
            }

            activeGestureMode = GESTURE_NONE;
            gestureTriggered = false;
            if (velocityTracker != null) {
                velocityTracker.recycle();
                velocityTracker = null;
            }
            if (consume) {
                ev.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(ev);
                return true;
            }
        }

        return super.dispatchTouchEvent(ev);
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
                || LauncherPreferences.KEY_ICON_SHAPE.equals(key)
                || LauncherPreferences.KEY_ICON_SIZE.equals(key)
                || LauncherPreferences.KEY_LABEL_FONT.equals(key)) {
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
                || LauncherPreferences.KEY_CLOCK_FONT.equals(key)
                || LauncherPreferences.KEY_CLOCK_SIZE.equals(key)
                || LauncherPreferences.KEY_CLOCK_ALIGNMENT.equals(key)
                || LauncherPreferences.KEY_CLOCK_24H.equals(key)
                || LauncherPreferences.KEY_CLOCK_SECONDS.equals(key)
                || LauncherPreferences.KEY_CLOCK_DATE_FORMAT.equals(key)
                || LauncherPreferences.KEY_WIDGET_SURFACE.equals(key)
                || LauncherPreferences.KEY_WIDGET_CORNER_RADIUS.equals(key)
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
            updateDockVisibility();
            return;
        }
        if (LauncherPreferences.KEY_HOME_TILE_PACKAGES.equals(key)
                || LauncherPreferences.KEY_HOME_PAGES_LAYOUT.equals(key)
                || LauncherPreferences.KEY_HOME_LAYOUT_MODE.equals(key)) {
            refreshHomeTilesFromPrefs();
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
        if (dockAdapter != null) dockAdapter.refreshAppearance();
        if (homePagerAdapter != null && homePagerAdapter.getItemCount() > 0) {
            homePagerAdapter.notifyItemRangeChanged(0, homePagerAdapter.getItemCount());
        }
    }

    private void refreshWidgetsAndPages() {
        if (atAGlanceView != null) {
            atAGlanceView.setVariant(WidgetRegistry.getAtAGlanceVariant(this));
            atAGlanceView.refresh();
        }
        rebalanceAndPersistHomeLayout();
    }

    private void applyGridConfigToAdapters() {
        int drawerCols = getResponsiveDrawerColumns();
        int homeCols = getResponsiveHomeColumns();
        int homeRows = launcherPrefs.getGridRows();

        if (appsRecyclerView != null && appsRecyclerView.getLayoutManager() instanceof GridLayoutManager) {
            ((GridLayoutManager) appsRecyclerView.getLayoutManager()).setSpanCount(drawerCols);
        }
        if (homePagerAdapter != null) {
            homePagerAdapter.setGridConfig(homeCols, homeRows);
        }
        rebalanceAndPersistHomeLayout();
        if (homePageIndicator != null && homeViewPager != null) {
            homePageIndicator.syncFromPagerAdapter(homeViewPager);
        }
    }

    private int[] buildPageCapacities(int minPageCount) {
        int count = Math.max(minPageCount, MAX_HOME_PAGES);
        int cols = getResponsiveHomeColumns();
        int rows = launcherPrefs != null ? launcherPrefs.getGridRows() : 5;
        int[] capacities = new int[count];
        for (int i = 0; i < count; i++) {
            int widgetRows = WidgetRegistry.getCanvasWidgetRowCostForPage(this, i);
            capacities[i] = WidgetRegistry.getPageAppCapacity(rows, cols, widgetRows);
        }
        return capacities;
    }

    private void rebalanceAndPersistHomeLayout() {
        if (launcherPrefs == null || homePagerAdapter == null || allApps.isEmpty()) {
            return;
        }
        List<List<String>> current = launcherPrefs.getHomePagesLayout();
        int[] capacities = buildPageCapacities(current.size());
        HomePagesLayoutHelper.CascadeResult result = HomePagesLayoutHelper.rebalancePages(
                current, MAX_HOME_PAGES, capacities, getPagesWithWidgets());
        if (!HomePagesLayoutHelper.encode(result.pages).equals(HomePagesLayoutHelper.encode(current))) {
            launcherPrefs.setHomePagesLayout(result.pages);
        }
        applyPagesToAdapter(result.pages);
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
            Bitmap decoded = BitmapFactory.decodeFile(customFile.getAbsolutePath(), opts);
            if (decoded != null && decoded.getWidth() > 0 && decoded.getHeight() > 0) {
                float scale = Math.max((float) targetW / decoded.getWidth(), (float) targetH / decoded.getHeight());
                int sw = Math.max(1, Math.round(decoded.getWidth() * scale));
                int sh = Math.max(1, Math.round(decoded.getHeight() * scale));
                Bitmap scaled = Bitmap.createScaledBitmap(decoded, sw, sh, true);
                int cx = Math.max(0, (sw - targetW) / 2);
                int cy = Math.max(0, (sh - targetH) / 2);
                int cw = Math.min(targetW, sw - cx);
                int ch = Math.min(targetH, sh - cy);
                Bitmap cropped = Bitmap.createBitmap(scaled, cx, cy, cw, ch);
                if (scaled != decoded && scaled != cropped && !scaled.isRecycled()) {
                    scaled.recycle();
                }
                if (cropped != decoded && !decoded.isRecycled()) {
                    decoded.recycle();
                }
                decoded = cropped;
            }
            final Bitmap bmp = decoded;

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
        int duration = AdvancedAnimationUtils.getScaledDuration(this, 180);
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
            android.content.Context appCtx = getApplicationContext();
            for (AppInfo app : apps) {
                ThemedIconHelper.prewarmIcon(appCtx, app.getPackageName(), app.getIcon());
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
                // Keep allApps aligned with the exact count rendered in the drawer when unfiltered
                if (query.isEmpty() && appsAdapter != null) {
                    allApps.clear();
                    allApps.addAll(appsAdapter.getDisplayedApps());
                }

                setupDockApps();
                if (dockAdapter != null) {
                    dockAdapter.updateDockApps(new ArrayList<>(dockApps));
                }
                updateDockVisibility();
                refreshHomeTilesFromPrefs();
                updateAppCountLabel();
            });
        });
    }

    private void filterApps(@Nullable String query) {
        applyFilterInternal(query != null ? query.trim() : "");
        updateAppCountLabel();
    }

    private void applyFilterInternal(@NonNull String query) {
        final int gen = filterGeneration.incrementAndGet();
        if (allApps.size() > 40 && !query.isEmpty()
                && backgroundExecutor != null && !backgroundExecutor.isShutdown()
                && mainHandler != null) {
            final List<AppInfo> snapshot = new ArrayList<>(allApps);
            final String lowerQuery = query.toLowerCase(Locale.ROOT);
            backgroundExecutor.execute(() -> {
                final List<AppInfo> matched = new ArrayList<>();
                for (AppInfo app : snapshot) {
                    if (app.getLabel().toLowerCase(Locale.ROOT).contains(lowerQuery)
                            || app.getPackageName().toLowerCase(Locale.ROOT).contains(lowerQuery)) {
                        matched.add(app);
                    }
                }
                mainHandler.post(() -> {
                    if (gen != filterGeneration.get() || isFinishing() || isDestroyed()) {
                        return;
                    }
                    applyFilteredResultsOnMain(query, matched);
                });
            });
            return;
        }

        List<AppInfo> matched = new ArrayList<>();
        if (query.isEmpty()) {
            matched.addAll(allApps);
        } else {
            String lowerQuery = query.toLowerCase(Locale.ROOT);
            for (AppInfo app : allApps) {
                if (app.getLabel().toLowerCase(Locale.ROOT).contains(lowerQuery)
                        || app.getPackageName().toLowerCase(Locale.ROOT).contains(lowerQuery)) {
                    matched.add(app);
                }
            }
        }
        applyFilteredResultsOnMain(query, matched);
    }

    private void applyFilteredResultsOnMain(@NonNull String query, @NonNull List<AppInfo> matched) {
        filteredApps.clear();
        filteredApps.addAll(matched);
        List<AppInfo> displayed = filteredApps;
        if (appsAdapter != null) {
            appsAdapter.updateApps(new ArrayList<>(filteredApps));
            displayed = appsAdapter.getDisplayedApps();
            filteredApps.clear();
            filteredApps.addAll(displayed);
        }
        if (alphabetFastScroller != null) {
            alphabetFastScroller.setApps(displayed);
        }
        if (drawerEmptyStateText != null) {
            drawerEmptyStateText.setVisibility(displayed.isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (allAppsHeader != null) {
            allAppsHeader.setVisibility(query.isEmpty() ? View.VISIBLE : View.GONE);
        }
        updateAppCountLabel();
    }

    private void updateAppCountLabel() {
        if (drawerAppCountText == null) {
            return;
        }
        int count = appsAdapter != null ? appsAdapter.getItemCount() : filteredApps.size();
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
        // Bottom dock row below Search bar is intentionally disabled for a clean home screen
        dockApps.clear();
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
        Set<String> allAllowedSet = byPackage.keySet();
        Set<Integer> widgetPages = getPagesWithWidgets();

        // One-time cleanup: clear legacy auto-dumped home tiles so apps start in the App Drawer only
        final String keyCleanEmptyV2 = "home_clean_empty_v2";
        if (!rawPrefs.getBoolean(keyCleanEmptyV2, false)) {
            List<List<String>> empty = new ArrayList<>();
            empty.add(new ArrayList<>());
            launcherPrefs.setHomePagesLayout(empty);
            rawPrefs.edit().putBoolean(keyCleanEmptyV2, true).apply();
        }

        // Mobile-only Standard Mode: display ALL apps across balanced 5x5 pages without overwriting saved Drawer layout
        if (!BuildConfig.KIOSK_ENABLED
                && LauncherPreferences.HOME_MODE_STANDARD.equals(launcherPrefs.getHomeLayoutMode())) {
            List<List<String>> standardPages = new ArrayList<>();
            List<String> allPkgs = new ArrayList<>();
            for (AppInfo app : allApps) {
                allPkgs.add(app.getPackageName());
            }
            standardPages.add(allPkgs);
            int[] capacities = buildPageCapacities(MAX_HOME_PAGES);
            HomePagesLayoutHelper.CascadeResult balanced = HomePagesLayoutHelper.rebalancePages(
                    standardPages, MAX_HOME_PAGES, capacities, widgetPages);
            homeTileApps.clear();
            for (String pkg : HomePagesLayoutHelper.flatten(balanced.pages)) {
                AppInfo match = byPackage.get(pkg);
                if (match != null) {
                    homeTileApps.add(match);
                }
            }
            homePagerAdapter.setPages(balanced.pages, byPackage);
            clampHomeCurrentPage();
            if (homePageIndicator != null && homeViewPager != null) {
                homePageIndicator.syncFromPagerAdapter(homeViewPager);
            }
            return;
        }

        List<List<String>> layout = launcherPrefs.getHomePagesLayout();
        if (!HomePagesLayoutHelper.flatten(layout).isEmpty()) {
            List<List<String>> cleaned = new ArrayList<>();
            for (List<String> page : layout) {
                List<String> kept = new ArrayList<>();
                for (String pkg : page) {
                    if (byPackage.containsKey(pkg) && AppConfig.isAppAllowed(this, pkg)) {
                        kept.add(pkg);
                    }
                }
                cleaned.add(kept);
            }
            // Rebalance strictly against each page's grid & widget capacity so nothing clips behind the search bar
            int[] capacities = buildPageCapacities(Math.max(cleaned.size(), MAX_HOME_PAGES));
            HomePagesLayoutHelper.CascadeResult rebalanced = HomePagesLayoutHelper.rebalancePages(
                    cleaned, MAX_HOME_PAGES, capacities, widgetPages);
            cleaned = rebalanced.pages;
            if (!HomePagesLayoutHelper.encode(cleaned).equals(HomePagesLayoutHelper.encode(layout))) {
                launcherPrefs.setHomePagesLayout(cleaned);
            }
            layout = cleaned;
        } else {
            layout = HomePagesLayoutHelper.pruneEmptyPages(layout, widgetPages);
        }

        if (!allAllowedSet.isEmpty()) {
            rawPrefs.edit().putStringSet(KEY_HOME_TILE_KNOWN_PACKAGES, new HashSet<>(allAllowedSet)).apply();
        }

        homeTileApps.clear();
        for (String pkg : HomePagesLayoutHelper.flatten(layout)) {
            AppInfo match = byPackage.get(pkg);
            if (match != null) {
                homeTileApps.add(match);
            }
        }
        homePagerAdapter.setPages(layout, byPackage);
        clampHomeCurrentPage();
        if (!jumpedToDefaultHomePage && homeViewPager != null && homePagerAdapter != null && homePagerAdapter.getItemCount() > 0) {
            jumpedToDefaultHomePage = true;
            int defaultIdx = Math.max(0, Math.min(launcherPrefs.getDefaultHomePage(), homePagerAdapter.getItemCount() - 1));
            homeViewPager.setCurrentItem(defaultIdx, false);
        }
        if (homePageIndicator != null && homeViewPager != null) {
            homePageIndicator.syncFromPagerAdapter(homeViewPager);
        }
    }

    private Set<Integer> getPagesWithWidgets() {
        Set<Integer> result = new HashSet<>();
        for (String widgetId : WidgetRegistry.getEnabledWidgetIds(this)) {
            if (WidgetRegistry.WIDGET_AT_A_GLANCE.equals(widgetId)) {
                continue;
            }
            result.add(WidgetRegistry.getWidgetPage(this, widgetId));
        }
        return result;
    }

    private void clampHomeCurrentPage() {
        if (homeViewPager == null || homePagerAdapter == null) {
            return;
        }
        int count = Math.max(1, homePagerAdapter.getItemCount());
        int current = homeViewPager.getCurrentItem();
        if (current >= count) {
            homeViewPager.setCurrentItem(count - 1, false);
        }
    }

    // --- Cross-slide Drag & Drop ---

    private void startAppDrag(@NonNull AppInfo appInfo, @NonNull View iconView, boolean fromDrawer, int sourcePage) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        lastDraggedApp = appInfo;
        dragMovedPastSlop = false;
        tempSlideCreatedForDrag = false;
        activeEdgeDirection = 0;

        ModernAppAdapter.DragPayload payload =
                new ModernAppAdapter.DragPayload(appInfo.getPackageName(), fromDrawer, sourcePage);
        ClipData clip = ClipData.newPlainText("app_pkg", appInfo.getPackageName());
        View.DragShadowBuilder shadow = new ModernAppAdapter.ScaledIconShadowBuilder(iconView);

        if (fromDrawer) {
            closeAppDrawer();
        } else {
            iconView.setAlpha(0.35f);
            draggedViewRef = new WeakReference<>(iconView);
        }

        try {
            iconView.startDragAndDrop(clip, shadow, payload, View.DRAG_FLAG_OPAQUE);
        } catch (Exception e) {
            Log.w(TAG, "startDragAndDrop failed", e);
            restoreDraggedViewAlpha();
            showAppContextSheet(appInfo);
        }
    }

    private void setupHomeDropTarget() {
        if (coordinatorLayout == null) {
            return;
        }
        coordinatorLayout.setOnDragListener((v, event) -> {
            Object local = event.getLocalState();
            if (!(local instanceof ModernAppAdapter.DragPayload)) {
                return false;
            }
            ModernAppAdapter.DragPayload payload = (ModernAppAdapter.DragPayload) local;
            switch (event.getAction()) {
                case DragEvent.ACTION_DRAG_STARTED:
                    dragStartX = -1f;
                    dragStartY = -1f;
                    dragMovedPastSlop = false;
                    return true;

                case DragEvent.ACTION_DRAG_LOCATION: {
                    float x = event.getX();
                    float y = event.getY();
                    if (dragStartX < 0f || dragStartY < 0f) {
                        dragStartX = x;
                        dragStartY = y;
                    } else if (!dragMovedPastSlop
                            && Math.hypot(x - dragStartX, y - dragStartY) > touchSlop) {
                        dragMovedPastSlop = true;
                    }
                    handleDragEdgeDwell(x, v.getWidth());
                    return true;
                }

                case DragEvent.ACTION_DRAG_EXITED:
                    cancelEdgeDwell();
                    return true;

                case DragEvent.ACTION_DROP: {
                    cancelEdgeDwell();
                    if (!AppConfig.isAppAllowed(this, payload.packageName)) {
                        return false;
                    }
                    int targetPage = homeViewPager != null ? homeViewPager.getCurrentItem() : 0;
                    List<List<String>> currentPages = launcherPrefs.getHomePagesLayout();
                    int[] capacities = buildPageCapacities(Math.max(currentPages.size(), targetPage + 1));
                    HomePagesLayoutHelper.CascadeResult result = HomePagesLayoutHelper.insertAndCascadeOverflow(
                            currentPages,
                            payload.packageName,
                            targetPage,
                            MAX_HOME_PAGES,
                            capacities,
                            getPagesWithWidgets()
                    );
                    if (result.overflowDropped) {
                        Toast.makeText(this,
                                "Home pages are full (max " + MAX_HOME_PAGES + " pages)",
                                Toast.LENGTH_SHORT).show();
                        return false;
                    }
                    if (result.overflowedToNextSlide && result.firstOverflowTargetPage >= 0) {
                        Toast.makeText(this,
                                "Moved overflow app to page " + (result.firstOverflowTargetPage + 1),
                                Toast.LENGTH_SHORT).show();
                    }
                    launcherPrefs.setHomePagesLayout(result.pages);
                    applyPagesToAdapter(result.pages);
                    return true;
                }

                case DragEvent.ACTION_DRAG_ENDED: {
                    cancelEdgeDwell();
                    tempSlideCreatedForDrag = false;
                    restoreDraggedViewAlpha();
                    List<List<String>> pruned = HomePagesLayoutHelper.pruneEmptyPages(
                            launcherPrefs.getHomePagesLayout(), getPagesWithWidgets());
                    launcherPrefs.setHomePagesLayout(pruned);
                    applyPagesToAdapter(pruned);

                    if (!event.getResult() && !dragMovedPastSlop && lastDraggedApp != null) {
                        AppInfo target = lastDraggedApp;
                        lastDraggedApp = null;
                        showAppContextSheet(target);
                    } else {
                        lastDraggedApp = null;
                    }
                    return true;
                }

                default:
                    return false;
            }
        });
    }

    private void handleDragEdgeDwell(float x, int width) {
        if (homeViewPager == null || homePagerAdapter == null || dragHandler == null || width <= 0) {
            return;
        }
        int current = homeViewPager.getCurrentItem();
        int count = homePagerAdapter.getItemCount();

        if (x < dragEdgeZonePx && current > 0) {
            if (activeEdgeDirection != -1) {
                cancelEdgeDwell();
                activeEdgeDirection = -1;
                showDragEdgeIndicator(dragEdgeLeft, true);
                dragHandler.postDelayed(leftEdgeDwellRunnable, DRAG_EDGE_DWELL_MS);
            }
        } else if (x > width - dragEdgeZonePx
                && (current < count - 1 || (!tempSlideCreatedForDrag && count < MAX_HOME_PAGES))) {
            if (activeEdgeDirection != 1) {
                cancelEdgeDwell();
                activeEdgeDirection = 1;
                showDragEdgeIndicator(dragEdgeRight, true);
                dragHandler.postDelayed(rightEdgeDwellRunnable, DRAG_EDGE_DWELL_MS);
            }
        } else {
            cancelEdgeDwell();
        }
    }

    private void cancelEdgeDwell() {
        activeEdgeDirection = 0;
        if (dragHandler != null) {
            dragHandler.removeCallbacks(leftEdgeDwellRunnable);
            dragHandler.removeCallbacks(rightEdgeDwellRunnable);
        }
        showDragEdgeIndicator(dragEdgeLeft, false);
        showDragEdgeIndicator(dragEdgeRight, false);
    }

    private void showDragEdgeIndicator(@Nullable View indicator, boolean show) {
        if (indicator == null) {
            return;
        }
        indicator.animate().cancel();
        if (show) {
            indicator.setVisibility(View.VISIBLE);
            indicator.animate().alpha(0.85f).setDuration(140L).start();
        } else {
            indicator.animate().alpha(0f).setDuration(120L)
                    .withEndAction(() -> indicator.setVisibility(View.GONE))
                    .start();
        }
    }

    private void restoreDraggedViewAlpha() {
        if (draggedViewRef != null) {
            View v = draggedViewRef.get();
            if (v != null) {
                v.setAlpha(1f);
            }
            draggedViewRef = null;
        }
    }

    private void applyPagesToAdapter(@NonNull List<List<String>> layout) {
        if (homePagerAdapter == null) {
            return;
        }
        Map<String, AppInfo> byPkg = new HashMap<>();
        for (AppInfo app : allApps) {
            byPkg.put(app.getPackageName(), app);
        }
        homeTileApps.clear();
        for (String pkg : HomePagesLayoutHelper.flatten(layout)) {
            AppInfo match = byPkg.get(pkg);
            if (match != null) {
                homeTileApps.add(match);
            }
        }
        homePagerAdapter.setPages(layout, byPkg);
        clampHomeCurrentPage();
        if (!jumpedToDefaultHomePage && homeViewPager != null && homePagerAdapter != null && homePagerAdapter.getItemCount() > 0) {
            jumpedToDefaultHomePage = true;
            int defaultIdx = Math.max(0, Math.min(launcherPrefs.getDefaultHomePage(), homePagerAdapter.getItemCount() - 1));
            homeViewPager.setCurrentItem(defaultIdx, false);
        }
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
                public void onOpenApps() {
                    openAppDrawer();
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
        if (!isHeader) {
            int currentSpan = WidgetRegistry.getWidgetRowSpan(this, widgetId);
            actions.add("Resize: 1 Row" + (currentSpan == 1 ? " ✓" : ""));
            actions.add("Resize: 2 Rows" + (currentSpan == 2 ? " ✓" : ""));
            actions.add("Resize: 3 Rows" + (currentSpan == 3 ? " ✓" : ""));

            int currentPage = WidgetRegistry.getWidgetPage(this, widgetId);
            List<String> onPage = WidgetRegistry.getCanvasWidgetsForPage(this, currentPage);
            int idx = onPage.indexOf(widgetId);
            if (idx > 0) actions.add("Move Up");
            if (idx >= 0 && idx < onPage.size() - 1) actions.add("Move Down");
            if (currentPage > 0) actions.add("Move to Page " + currentPage);
            if (currentPage < MAX_HOME_PAGES - 1) actions.add("Move to Page " + (currentPage + 2));
        }
        actions.add("Manage pages & default home");
        actions.add("Remove widget");
        actions.add("Add / Customize widgets");
        actions.add("Home options");

        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setItems(actions.toArray(new String[0]), (dialog, which) -> {
                    String choice = actions.get(which);
                    if (choice.startsWith("Resize: ")) {
                        int span = choice.contains("1") ? 1 : (choice.contains("3") ? 3 : 2);
                        WidgetRegistry.setWidgetRowSpan(this, widgetId, span);
                        refreshWidgetsAndPages();
                        Toast.makeText(this, title + " resized to " + span + (span == 1 ? " row" : " rows"), Toast.LENGTH_SHORT).show();
                    } else if ("Move Up".equals(choice)) {
                        int currentPage = WidgetRegistry.getWidgetPage(this, widgetId);
                        if (WidgetRegistry.moveWidgetOnPage(this, currentPage, widgetId, -1)) {
                            refreshWidgetsAndPages();
                        }
                    } else if ("Move Down".equals(choice)) {
                        int currentPage = WidgetRegistry.getWidgetPage(this, widgetId);
                        if (WidgetRegistry.moveWidgetOnPage(this, currentPage, widgetId, 1)) {
                            refreshWidgetsAndPages();
                        }
                    } else if (choice.startsWith("Move to Page ")) {
                        int targetPage = Integer.parseInt(choice.replace("Move to Page ", "").trim()) - 1;
                        WidgetRegistry.setWidgetPage(this, widgetId, targetPage);
                        refreshWidgetsAndPages();
                        if (homeViewPager != null) {
                            homeViewPager.setCurrentItem(Math.min(targetPage, Math.max(0, homePagerAdapter.getItemCount() - 1)), true);
                        }
                        Toast.makeText(this, "Moved to Page " + (targetPage + 1), Toast.LENGTH_SHORT).show();
                    } else if ("Manage pages & default home".equals(choice)) {
                        showManagePagesDialog();
                    } else if ("Remove widget".equals(choice)) {
                        WidgetRegistry.setWidgetEnabled(this, widgetId, false);
                        refreshWidgetsAndPages();
                        Toast.makeText(this, title + " removed", Toast.LENGTH_SHORT).show();
                    } else if ("Add / Customize widgets".equals(choice)) {
                        openWidgetPickerSheet();
                    } else {
                        openHomeOptionsSheet();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showManagePagesDialog() {
        if (isFinishing() || isDestroyed() || homePagerAdapter == null || homeViewPager == null) {
            return;
        }
        int current = homeViewPager.getCurrentItem();
        int count = Math.max(1, homePagerAdapter.getItemCount());
        int defaultPage = launcherPrefs.getDefaultHomePage();

        List<String> options = new ArrayList<>();
        options.add("Set Page " + (current + 1) + " as default home" + (current == defaultPage ? " ✓" : ""));
        if (current > 0) options.add("Move Page " + (current + 1) + " left");
        if (current < count - 1) options.add("Move Page " + (current + 1) + " right");
        if (count > 1) options.add("Delete Page " + (current + 1) + " (if blank)");

        new MaterialAlertDialogBuilder(this)
                .setTitle("Manage Home Pages (" + (current + 1) + "/" + count + ")")
                .setItems(options.toArray(new String[0]), (dialog, which) -> {
                    String choice = options.get(which);
                    List<List<String>> pages = HomePagesLayoutHelper.copy(launcherPrefs.getHomePagesLayout());
                    if (choice.startsWith("Set Page ")) {
                        launcherPrefs.setDefaultHomePage(current);
                        Toast.makeText(this, "Page " + (current + 1) + " set as default home", Toast.LENGTH_SHORT).show();
                    } else if (choice.endsWith(" left") && current > 0 && current < pages.size()) {
                        Collections.swap(pages, current, current - 1);
                        launcherPrefs.setHomePagesLayout(pages);
                        refreshHomeTilesFromPrefs();
                        homeViewPager.setCurrentItem(current - 1, true);
                    } else if (choice.endsWith(" right") && current + 1 < pages.size()) {
                        Collections.swap(pages, current, current + 1);
                        launcherPrefs.setHomePagesLayout(pages);
                        refreshHomeTilesFromPrefs();
                        homeViewPager.setCurrentItem(current + 1, true);
                    } else if (choice.startsWith("Delete Page ")) {
                        Set<Integer> widgetPages = getPagesWithWidgets();
                        boolean hasApps = current < pages.size() && !pages.get(current).isEmpty();
                        if (hasApps || widgetPages.contains(current)) {
                            Toast.makeText(this, "Page " + (current + 1) + " is not empty", Toast.LENGTH_SHORT).show();
                        } else if (current < pages.size() && pages.size() > 1) {
                            pages.remove(current);
                            launcherPrefs.setHomePagesLayout(pages);
                            if (launcherPrefs.getDefaultHomePage() >= pages.size()) {
                                launcherPrefs.setDefaultHomePage(Math.max(0, pages.size() - 1));
                            }
                            refreshHomeTilesFromPrefs();
                            Toast.makeText(this, "Deleted blank page", Toast.LENGTH_SHORT).show();
                        }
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
                List<List<String>> layout = launcherPrefs.getHomePagesLayout();
                List<List<String>> updated;
                if (isPinnedToHome) {
                    int target = homeViewPager != null ? homeViewPager.getCurrentItem() : 0;
                    updated = HomePagesLayoutHelper.moveAppToPage(
                            layout, app.getPackageName(), target, MAX_HOME_PAGES, getPagesWithWidgets());
                } else {
                    updated = HomePagesLayoutHelper.removeApp(
                            layout, app.getPackageName(), getPagesWithWidgets());
                }
                launcherPrefs.setHomePagesLayout(updated);
                applyPagesToAdapter(updated);
            }

            @Override
            public void onDockStateChanged(@NonNull AppInfo app, boolean isInDock) {
                setupDockApps();
                if (dockAdapter != null) {
                    dockAdapter.updateDockApps(new ArrayList<>(dockApps));
                }
                updateDockVisibility();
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
            wallpaperStyleLauncher.launch(intent);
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
                    Set<String> selected = new HashSet<>(current);
                    List<List<String>> layout = launcherPrefs.getHomePagesLayout();
                    List<List<String>> updated = new ArrayList<>();
                    Set<String> kept = new HashSet<>();
                    for (List<String> page : layout) {
                        List<String> newPage = new ArrayList<>();
                        for (String pkg : page) {
                            if (selected.contains(pkg) && kept.add(pkg)) {
                                newPage.add(pkg);
                            }
                        }
                        updated.add(newPage);
                    }
                    for (String pkg : current) {
                        if (kept.add(pkg)) {
                            updated.get(0).add(pkg);
                        }
                    }
                    HomePagesLayoutHelper.CascadeResult rebalanced = HomePagesLayoutHelper.rebalancePages(
                            updated, MAX_HOME_PAGES, buildPageCapacities(updated.size()), getPagesWithWidgets());
                    launcherPrefs.setHomePagesLayout(rebalanced.pages);
                    applyPagesToAdapter(rebalanced.pages);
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
        SystemControlManager.enforceCurrentPolicies(this);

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
                String action = intent != null ? intent.getAction() : null;
                Log.d(TAG, "Received app refresh broadcast: " + action);
                if (AppConfig.ACTION_NOTIFICATION_BADGES_CHANGED.equals(action)) {
                    refreshAllIconAdapters();
                    return;
                }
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
        filter.addAction(AppConfig.ACTION_NOTIFICATION_BADGES_CHANGED);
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
    protected void onPause() {
        cancelEdgeDwell();
        restoreDraggedViewAlpha();
        super.onPause();
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        IconCache.trimMemory(level);
        ThemedIconHelper.trimMemory(level);
    }

    private void enableHighRefreshRate() {
        try {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Display display = getDisplay();
                if (display != null) {
                    Display.Mode current = display.getMode();
                    Display.Mode best = current;
                    for (Display.Mode mode : display.getSupportedModes()) {
                        if (mode.getPhysicalWidth() == current.getPhysicalWidth()
                                && mode.getPhysicalHeight() == current.getPhysicalHeight()
                                && mode.getRefreshRate() > best.getRefreshRate()) {
                            best = mode;
                        }
                    }
                    if (best.getModeId() != current.getModeId()) {
                        lp.preferredDisplayModeId = best.getModeId();
                        getWindow().setAttributes(lp);
                    }
                }
            } else {
                Display display = getWindowManager().getDefaultDisplay();
                if (display != null) {
                    float bestRate = 60f;
                    for (Display.Mode mode : display.getSupportedModes()) {
                        if (mode.getRefreshRate() > bestRate) {
                            bestRate = mode.getRefreshRate();
                        }
                    }
                    lp.preferredRefreshRate = bestRate;
                    getWindow().setAttributes(lp);
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Unable to set high refresh rate: " + e.getMessage());
        }
    }

    @Override
    protected void onDestroyKiosk() {
        if (homeViewPager != null && homeViewPager.getChildAt(0) != null
                && homeViewPager.getChildAt(0).getLayerType() != View.LAYER_TYPE_NONE) {
            homeViewPager.getChildAt(0).setLayerType(View.LAYER_TYPE_NONE, null);
        }
        if (appDrawerContainer != null
                && appDrawerContainer.getLayerType() != View.LAYER_TYPE_NONE) {
            appDrawerContainer.setLayerType(View.LAYER_TYPE_NONE, null);
        }
        cancelEdgeDwell();
        if (dragHandler != null) {
            dragHandler.removeCallbacksAndMessages(null);
            dragHandler = null;
        }
        restoreDraggedViewAlpha();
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
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
        if (backgroundExecutor != null) {
            backgroundExecutor.shutdown();
        }
        if (mainHandler != null) {
            mainHandler.removeCallbacksAndMessages(null);
        }
    }
}
