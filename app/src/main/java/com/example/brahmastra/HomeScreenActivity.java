package com.example.brahmastra;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GestureDetectorCompat;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import com.example.brahmastra.services.OverlayService;
import com.example.brahmastra.utils.StatusBarController;
import com.example.brahmastra.utils.SessionManager;
import com.example.brahmastra.utils.WallpaperManager;
import com.example.brahmastra.utils.AdvancedAnimationUtils;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;

import com.example.brahmastra.gesture.AppDrawerGestureListener;
import com.example.brahmastra.gesture.WallpaperGestureHandler;
import com.example.brahmastra.gesture.GestureVisualFeedback;
import android.view.ViewGroup;
import android.view.LayoutInflater;
import android.widget.FrameLayout;
import android.util.DisplayMetrics;
import android.graphics.PointF;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * HomeScreenActivity - Main home screen with gesture support
 * Features:
 * - Custom background image support
 * - Swipe gestures to open app drawer
 * - Session management
 * - Fullscreen mode
 * - Touch feedback
 */
public class HomeScreenActivity extends AppCompatActivity {
    
    private static final String TAG = "HomeScreenActivity";
    private static final String PREF_NAME = "BrahmastraPrefs";
    private static final String KEY_BACKGROUND_IMAGE = "background_image";
    
    // Gesture detection
    private GestureDetectorCompat gestureDetector;
    private AppDrawerGestureListener appDrawerGestureListener;
    private WallpaperGestureHandler wallpaperGestureHandler;
    private GestureVisualFeedback gestureVisualFeedback;
    private static final int MIN_SWIPE_DISTANCE = 80;  // Reduced for easier gestures
    private static final int MAX_OFF_PATH = 300;
    private static final int MIN_SWIPE_VELOCITY = 150; // Reduced for easier gestures
    
    // Enhanced gesture constants
    private static final int EDGE_SWIPE_WIDTH = 100;   // Width of edge for edge swipes
    private static final int DOUBLE_TAP_TIMEOUT = 300;  // Double tap timeout
    private static final int LONG_PRESS_TIMEOUT = 500;  // Long press timeout
    
    // Gesture state tracking
    private boolean isGestureInProgress = false;
    private long lastTapTime = 0;
    private float lastTapX = 0;
    private float lastTapY = 0;
    private int tapCount = 0;
    
    // App drawer overlay
    private View appDrawerOverlay;
    private View backgroundDim;
    private View appDrawerContainer;
    private boolean isDrawerOverlaySetup = false;
    
    // UI Components
    private ImageView backgroundImageView;
    private View gestureHintCard;  // Changed from MaterialCardView to View (it's a FrameLayout in XML)
    private TextView welcomeText;
    private TextView gestureHintText;
    private TextView timeDisplay;
    private TextView dateDisplay;
    private TextView dayDisplay;
    private View statusIndicator;
    private ExtendedFloatingActionButton floatingActionButton;
    private View gradientOverlay;
    private View timeContainer;
    // private MaterialCardView quickSettingsCard;
    // private MaterialCardView adminPanelCard;
    // private TextView subtitleText;
    
    // Managers
    // FIX: Null-safe handlers to prevent crash
    private SessionManager sessionManager;
    private WallpaperManager wallpaperManager;
    
    private SessionManager getSessionManager() {
        if (sessionManager == null) {
            sessionManager = SessionManager.getInstance(this);
        }
        return sessionManager;
    }
    
    // Animation and timing
    private Handler mainHandler;
    private Runnable timeUpdateRunnable;
    private Runnable wallpaperRefreshRunnable;
    
    // Animation constants
    private static final int ANIMATION_DURATION = 300;
    private static final int LONG_ANIMATION_DURATION = 800;
    private static final float SPRING_STIFFNESS = 400f;
    private static final float SPRING_DAMPING = 0.8f;
    
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home_screen);
        
        // Initialize session manager
        sessionManager = SessionManager.getInstance(this);
        
        // Validate session
        if (!sessionManager.validateSessionAndLogoutIfExpired(this)) {
            return; // Session expired, redirected to login
        }
        
        initializeViews();
        initializeManagers();
        setupFullScreen();
        setupAppDrawerOverlay();
        setupEnhancedGestureDetection();
        setupBackButtonHandling();
        loadWallpaperWithAnimation();
        setupTimeAndDate();
        setupWelcomeMessage();
        setupFloatingActionButton();
        setupQuickActionCards();
        animateEntrance();
        startOverlayServiceIfNeeded();
        startPeriodicUpdates();
        
        // Show gesture tutorial for first-time users
        showGestureTutorialIfNeeded();
    }
    
    @Override
    protected void onResume() {
        super.onResume();
        
        // Validate session on resume
        if (sessionManager != null && !sessionManager.validateSessionAndLogoutIfExpired(this)) {
            return; // Session expired, redirected to login
        }
        
        // Ensure fullscreen mode is maintained
        setupFullScreen();
        
        // Refresh wallpaper if needed
        if (wallpaperManager != null && backgroundImageView != null) {
            wallpaperManager.refreshWallpaperIfChanged(backgroundImageView);
        }
    }
    
    @Override
    protected void onPause() {
        super.onPause();
        
        // Stop wallpaper refresh timer to save resources
        if (mainHandler != null && wallpaperRefreshRunnable != null) {
            mainHandler.removeCallbacks(wallpaperRefreshRunnable);
        }
    }
    
    @Override
    protected void onDestroy() {
        super.onDestroy();
        
        // Cleanup resources
        if (mainHandler != null && wallpaperRefreshRunnable != null) {
            mainHandler.removeCallbacks(wallpaperRefreshRunnable);
            wallpaperRefreshRunnable = null;
        }
        
        // Cleanup gesture components
        if (wallpaperGestureHandler != null) {
            wallpaperGestureHandler.reset();
            wallpaperGestureHandler = null;
        }
        
        if (gestureVisualFeedback != null) {
            gestureVisualFeedback.cleanup();
            gestureVisualFeedback = null;
        }
        
        wallpaperManager = null;
        mainHandler = null;
    }
    
    private void initializeViews() {
        backgroundImageView = findViewById(R.id.backgroundImage);
        gestureHintCard = findViewById(R.id.gestureHintCard);
        welcomeText = findViewById(R.id.welcomeText);
        gestureHintText = findViewById(R.id.gestureHintText);
        timeDisplay = findViewById(R.id.timeDisplay);
        dateDisplay = findViewById(R.id.dateDisplay);
        dayDisplay = findViewById(R.id.dayDisplay);
        statusIndicator = findViewById(R.id.statusIndicatorCard);
        floatingActionButton = findViewById(R.id.floatingActionButton);
        gradientOverlay = findViewById(R.id.gradientOverlay);
        timeContainer = findViewById(R.id.timeContainer);
        
        // FIX: Ensure background ImageView is properly configured
        if (backgroundImageView != null) {
            backgroundImageView.setVisibility(View.VISIBLE);
            backgroundImageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            backgroundImageView.setAlpha(1.0f);
            Log.d(TAG, "Background ImageView initialized and configured");
        } else {
            Log.e(TAG, "Background ImageView is null after findViewById!");
        }
        
        // Optional views - commented out for now
        // quickSettingsCard = findViewById(R.id.quickSettingsCard);
        // adminPanelCard = findViewById(R.id.adminPanelCard);
        // subtitleText = findViewById(R.id.subtitleText);
    }
    
    private void initializeManagers() {
        // Initialize wallpaper manager
        wallpaperManager = new WallpaperManager(this);
        
        // Initialize handler for background tasks
        mainHandler = new Handler(Looper.getMainLooper());
        
        Log.d(TAG, "Managers initialized successfully");
    }
    
    private void loadWallpaperAndSetupGrid() {
        try {
            // Load wallpaper with initial load (no animation)
            wallpaperManager.loadWallpaper(backgroundImageView);
            
            // Setup grid if available (TODO: implement gridManager)
            // if (gridManager != null) {
            //     gridManager.setupQuickAccessGrid();
            // }
            
            Log.d(TAG, "Wallpaper and grid setup completed");
        } catch (Exception e) {
            Log.e(TAG, "Error loading wallpaper and setting up grid", e);
            // Fallback to old method
            loadBackgroundImage();
        }
    }
    
    private void startWallpaperRefreshTimer() {
        // Create runnable for periodic wallpaper refresh
        wallpaperRefreshRunnable = new Runnable() {
            @Override
            public void run() {
                try {
                    if (wallpaperManager != null) {
                        wallpaperManager.refreshWallpaperIfChanged(backgroundImageView);
                    }
                    // Schedule next check in 5 seconds
                    mainHandler.postDelayed(this, 5000);
                } catch (Exception e) {
                    Log.e(TAG, "Error in wallpaper refresh timer", e);
                }
            }
        };
        
        // Start the timer
        mainHandler.postDelayed(wallpaperRefreshRunnable, 5000);
        Log.d(TAG, "Wallpaper refresh timer started");
    }
    
    private void handleGridItemClick(String action) {
        try {
            switch (action) {
                case "open_drawer":
                    openAppDrawer();
                    break;
                case "open_settings":
                    // For now, this could open app drawer or settings
                    openAppDrawer();
                    break;
                case "open_admin":
                    openAdminDashboard();
                    break;
                default:
                    Log.w(TAG, "Unknown grid item action: " + action);
                    break;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error handling grid item click", e);
        }
    }
    
    private void setupFullScreen() {
        try {
            // Make the activity fullscreen
            getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN
            );
            
            // Set up full screen mode using StatusBarController
            StatusBarController.setupFullScreenMode(this);
            
            // Hide status bar
            int result = StatusBarController.hideStatusBar(this);
            if (result <= 0) {
                // Try force method for Android 13+
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    StatusBarController.forceHideStatusBarAndroid13Plus(this);
                }
            }
            
            Log.d(TAG, "Fullscreen mode setup completed");
        } catch (Exception e) {
            Log.e(TAG, "Error setting up fullscreen mode", e);
        }
    }
    
    private void setupGestureDetection() {
        gestureDetector = new GestureDetectorCompat(this, new GestureListener());
        
        // Set touch listener on the main view
        View mainView = findViewById(R.id.main_home);
        if (mainView != null) {
            mainView.setOnTouchListener((v, event) -> {
                gestureDetector.onTouchEvent(event);
                return true;
            });
        }
    }
    
    /**
     * Setup enhanced gesture detection with wallpaper gesture handler and visual feedback
     */
    private void setupEnhancedGestureDetection() {
        // Get screen dimensions for gesture detection
        DisplayMetrics displayMetrics = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getMetrics(displayMetrics);
        int screenWidth = displayMetrics.widthPixels;
        int screenHeight = displayMetrics.heightPixels;
        
        // Get main view for gesture detection
        View mainView = findViewById(R.id.main_home);
        if (mainView == null) {
            Log.e(TAG, "Main view not found, gesture detection setup failed");
            return;
        }
        
        // Setup visual feedback system
        ViewGroup rootView = findViewById(android.R.id.content);
        if (rootView != null) {
            gestureVisualFeedback = new GestureVisualFeedback(this, rootView);
            Log.d(TAG, "Visual feedback system initialized");
        }
        
        // Create wallpaper gesture handler
        wallpaperGestureHandler = new WallpaperGestureHandler(
            this, 
            mainView, 
            screenWidth, 
            screenHeight,
            new WallpaperGestureHandler.WallpaperGestureListener() {
                @Override
                public void onGestureDetected(WallpaperGestureHandler.GestureType gestureType, 
                                            WallpaperGestureHandler.GestureZone zone, 
                                            float velocity, PointF location) {
                    handleWallpaperGesture(gestureType, zone, velocity, location);
                }
                
                @Override
                public void onGestureStart(WallpaperGestureHandler.GestureZone zone, PointF location) {
                    // Show visual feedback based on zone
                    if (gestureVisualFeedback != null) {
                        gestureVisualFeedback.showEdgeHighlight(zone, 0.6f);
                    }
                    
                    // Show gesture hint card
                    if (gestureHintCard != null && gestureHintCard.getVisibility() != View.VISIBLE) {
                        gestureHintCard.setVisibility(View.VISIBLE);
                        gestureHintCard.setAlpha(0f);
                        gestureHintCard.animate()
                            .alpha(0.9f)
                            .setDuration(200)
                            .start();
                    }
                    
                    Log.d(TAG, "Wallpaper gesture started in zone: " + zone + " at (" + location.x + ", " + location.y + ")");
                }
                
                @Override
                public void onGestureProgress(float progress, PointF currentLocation) {
                    // Update visual feedback based on progress
                    if (gestureHintCard != null) {
                        float scale = 1.0f + (progress * 0.1f);
                        gestureHintCard.setScaleX(scale);
                        gestureHintCard.setScaleY(scale);
                    }
                }
                
                @Override
                public void onGestureEnd(PointF location) {
                    // Hide gesture hint card
                    if (gestureHintCard != null) {
                        gestureHintCard.animate()
                            .alpha(0f)
                            .scaleX(1.0f)
                            .scaleY(1.0f)
                            .setDuration(300)
                            .withEndAction(() -> gestureHintCard.setVisibility(View.GONE))
                            .start();
                    }
                    
                    // Hide all visual feedback
                    if (gestureVisualFeedback != null) {
                        gestureVisualFeedback.hideAllFeedback();
                    }
                }
                
                @Override
                public void onGestureCancelled() {
                    // Hide all feedback on cancellation
                    if (gestureHintCard != null) {
                        gestureHintCard.animate()
                            .alpha(0f)
                            .scaleX(1.0f)
                            .scaleY(1.0f)
                            .setDuration(150)
                            .withEndAction(() -> gestureHintCard.setVisibility(View.GONE))
                            .start();
                    }
                    
                    if (gestureVisualFeedback != null) {
                        gestureVisualFeedback.hideAllFeedback();
                    }
                }
                
                @Override
                public void onShowRippleEffect(PointF location, int intensity) {
                    if (gestureVisualFeedback != null) {
                        gestureVisualFeedback.showRippleEffect(location, intensity);
                    }
                }
                
                @Override
                public void onShowEdgeHighlight(WallpaperGestureHandler.GestureZone edge, float intensity) {
                    if (gestureVisualFeedback != null) {
                        gestureVisualFeedback.showEdgeHighlight(edge, intensity);
                    }
                }
                
                @Override
                public void onHideVisualFeedback() {
                    if (gestureVisualFeedback != null) {
                        gestureVisualFeedback.hideAllFeedback();
                    }
                }
            }
        );
        
        // Setup legacy gesture detection for compatibility
        setupLegacyGestureDetection(screenHeight);
        
        // Set combined touch listener on main view
        mainView.setOnTouchListener((v, event) -> {
            boolean handled = false;
            
            // Try wallpaper gesture handler first (highest priority)
            if (wallpaperGestureHandler != null) {
                handled = wallpaperGestureHandler.onTouchEvent(event);
            }
            
            // Fall back to enhanced touch gestures if not handled
            if (!handled) {
                handled = handleEnhancedTouchGestures(event);
            }
            
            // Fall back to legacy gesture detector
            if (!handled && gestureDetector != null) {
                handled = gestureDetector.onTouchEvent(event);
            }
            
            return handled || true;
        });
        
        Log.d(TAG, "Enhanced wallpaper gesture detection setup completed");
    }
    
    /**
     * Setup legacy gesture detection for backward compatibility
     */
    private void setupLegacyGestureDetection(int screenHeight) {
        // Create gesture listener with drawer callback
        appDrawerGestureListener = new AppDrawerGestureListener(
            this,
            new AppDrawerGestureListener.OnDrawerGestureListener() {
                @Override
                public void onDrawerOpen() {
                    Log.d(TAG, "App drawer opened via legacy gesture");
                    performHapticFeedback();
                }
                
                @Override
                public void onDrawerClose() {
                    Log.d(TAG, "App drawer closed via legacy gesture");
                }
                
                @Override
                public void onDrawerSlide(float slideOffset) {
                    // Handle drawer sliding for visual feedback
                }
                
                @Override
                public void onGestureStart() {
                    // Legacy gesture start handling
                }
                
                @Override
                public void onGestureEnd() {
                    // Legacy gesture end handling
                }
            },
            screenHeight
        );
        
        // Set drawer views if overlay is setup
        if (appDrawerContainer != null) {
            appDrawerGestureListener.setDrawerView(appDrawerContainer);
        }
        if (backgroundDim != null) {
            appDrawerGestureListener.setBackgroundDim(backgroundDim);
        }
        
        // Setup basic gesture detector
        gestureDetector = new GestureDetectorCompat(this, new GestureListener());
        
        Log.d(TAG, "Legacy gesture detection setup completed");
    }
    
    /**
     * Handle wallpaper gestures and route them to appropriate actions
     */
    private void handleWallpaperGesture(WallpaperGestureHandler.GestureType gestureType, 
                                       WallpaperGestureHandler.GestureZone zone, 
                                       float velocity, PointF location) {
        Log.d(TAG, "Handling wallpaper gesture: " + gestureType + " in zone: " + zone + " with velocity: " + velocity);
        
        // Show gesture preview for visual feedback
        if (gestureVisualFeedback != null) {
            gestureVisualFeedback.showGesturePreview(gestureType, location);
        }
        
        switch (gestureType) {
            case SWIPE_UP:
            case EDGE_SWIPE_UP:
                // Swipe up from anywhere opens app drawer
                Log.d(TAG, "Opening app drawer for upward swipe");
                openAppDrawerWithFeedback();
                break;
                
            case SWIPE_RIGHT:
            case EDGE_SWIPE_RIGHT:
                // Right swipe opens app drawer (alternative method)
                Log.d(TAG, "Opening app drawer for right swipe");
                openAppDrawerWithFeedback();
                break;
                
            case DOUBLE_TAP:
                // Double tap in center area opens app drawer, elsewhere shows admin if available
                if (zone == WallpaperGestureHandler.GestureZone.CENTER) {
                    Log.d(TAG, "Opening app drawer for center double tap");
                    openAppDrawerWithFeedback();
                } else {
                    Log.d(TAG, "Opening admin dashboard for edge double tap");
                    openAdminDashboard();
                }
                break;
                
            case TRIPLE_TAP:
                // Triple tap anywhere opens app drawer with emphasis
                Log.d(TAG, "Opening app drawer for triple tap");
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                openAppDrawerWithFeedback();
                break;
                
            case LONG_PRESS:
                // Long press shows context options or opens app drawer based on zone
                if (zone == WallpaperGestureHandler.GestureZone.CENTER) {
                    Log.d(TAG, "Opening app drawer for center long press");
                    openAppDrawerWithFeedback();
                } else {
                    Log.d(TAG, "Showing gesture instructions for edge long press");
                    showGestureInstructions();
                }
                break;
                
            case SWIPE_DOWN:
                // Swipe down shows gesture instructions or closes drawer if open
                if (appDrawerGestureListener != null && appDrawerGestureListener.isDrawerOpen()) {
                    Log.d(TAG, "Closing app drawer for downward swipe");
                    appDrawerGestureListener.closeDrawer();
                } else {
                    Log.d(TAG, "Showing gesture instructions for downward swipe");
                    showGestureInstructions();
                }
                break;
                
            case SWIPE_LEFT:
            case EDGE_SWIPE_LEFT:
                // Left swipe shows gesture help
                Log.d(TAG, "Showing gesture instructions for left swipe");
                showGestureInstructions();
                break;
                
            default:
                Log.w(TAG, "Unhandled gesture type: " + gestureType);
                break;
        }
    }
    
    /**
     * Show comprehensive gesture instructions
     */
    private void showGestureInstructions() {
        String instructions = "👆 Swipe up from anywhere\n" +
                            "👉 Swipe right from anywhere\n" +
                            "👆 Swipe up from bottom edge\n" +
                            "👉 Swipe from left/right edges\n" +
                            "🔄 Double tap center area\n" +
                            "🔄 Triple tap anywhere\n" +
                            "⏳ Long press anywhere";
        
        Toast.makeText(this, instructions, Toast.LENGTH_LONG).show();
        
        // Also provide visual feedback
        provideTouchFeedback(getResources().getDisplayMetrics().widthPixels / 2f, 
                           getResources().getDisplayMetrics().heightPixels / 2f);
    }
    
    /**
     * Setup app drawer overlay that will slide up from bottom
     */
    private void setupAppDrawerOverlay() {
        try {
            // Inflate the app drawer overlay layout
            LayoutInflater inflater = LayoutInflater.from(this);
            appDrawerOverlay = inflater.inflate(R.layout.layout_app_drawer_overlay, null);
            
            // Get references to drawer components
            backgroundDim = appDrawerOverlay.findViewById(R.id.backgroundDim);
            appDrawerContainer = appDrawerOverlay.findViewById(R.id.appDrawerContainer);
            
            // Add the overlay to the activity's root view
            ViewGroup rootView = findViewById(android.R.id.content);
            if (rootView != null) {
                FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                );
                rootView.addView(appDrawerOverlay, params);
                
                // Setup click listeners for overlay components
                setupDrawerOverlayListeners();
                
                isDrawerOverlaySetup = true;
                Log.d(TAG, "App drawer overlay setup completed");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error setting up app drawer overlay", e);
            isDrawerOverlaySetup = false;
        }
    }
    
    /**
     * Setup listeners for drawer overlay components
     */
    private void setupDrawerOverlayListeners() {
        if (backgroundDim != null) {
            backgroundDim.setOnClickListener(v -> {
                // Close drawer when background is clicked
                if (appDrawerGestureListener != null && appDrawerGestureListener.isDrawerOpen()) {
                    appDrawerGestureListener.closeDrawer();
                }
            });
        }
        
        // Setup drag handle for manual closing
        View dragHandle = appDrawerOverlay.findViewById(R.id.dragHandle);
        if (dragHandle != null) {
            dragHandle.setOnTouchListener((v, event) -> {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    // Provide feedback
                    v.animate().scaleX(1.2f).scaleY(1.2f).setDuration(100).start();
                } else if (event.getAction() == MotionEvent.ACTION_UP) {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
                    // Close drawer
                    if (appDrawerGestureListener != null) {
                        appDrawerGestureListener.closeDrawer();
                    }
                }
                return true;
            });
        }
    }
    
    /**
     * Perform haptic feedback
     */
    private void performHapticFeedback() {
        performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
    }
    
    /**
     * Perform specific haptic feedback
     */
    private void performHapticFeedback(int feedbackType) {
        try {
            View mainView = findViewById(R.id.main_home);
            if (mainView != null) {
                mainView.performHapticFeedback(
                    feedbackType,
                    android.view.HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
                );
            }
        } catch (Exception e) {
            Log.w(TAG, "Haptic feedback failed", e);
        }
    }
    
    /**
     * Enhanced touch gesture handler for multiple gesture types
     */
    private boolean handleEnhancedTouchGestures(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                return handleActionDown(x, y);
                
            case MotionEvent.ACTION_MOVE:
                return handleActionMove(x, y);
                
            case MotionEvent.ACTION_UP:
                return handleActionUp(x, y);
                
            case MotionEvent.ACTION_CANCEL:
                isGestureInProgress = false;
                return false;
                
            default:
                return false;
        }
    }
    
    /**
     * Handle ACTION_DOWN with multiple gesture detection
     */
    private boolean handleActionDown(float x, float y) {
        DisplayMetrics displayMetrics = getResources().getDisplayMetrics();
        int screenWidth = displayMetrics.widthPixels;
        int screenHeight = displayMetrics.heightPixels;
        
        // Check for edge swipes (left, right, bottom edges)
        boolean isBottomEdge = y > screenHeight - EDGE_SWIPE_WIDTH;
        boolean isLeftEdge = x < EDGE_SWIPE_WIDTH;
        boolean isRightEdge = x > screenWidth - EDGE_SWIPE_WIDTH;
        
        if (isBottomEdge || isLeftEdge || isRightEdge) {
            isGestureInProgress = true;
            // Provide subtle feedback for edge touch
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            
            // Show visual hint for edge gesture
            showEdgeGestureHint(x, y);
            
            Log.d(TAG, "Edge gesture detected at (" + x + ", " + y + ")");
            return true;
        }
        
        // Handle multi-tap detection
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastTapTime < DOUBLE_TAP_TIMEOUT && 
            Math.abs(x - lastTapX) < 100 && Math.abs(y - lastTapY) < 100) {
            tapCount++;
        } else {
            tapCount = 1;
        }
        
        lastTapTime = currentTime;
        lastTapX = x;
        lastTapY = y;
        
        return false;
    }
    
    /**
     * Handle ACTION_MOVE for drag gestures
     */
    private boolean handleActionMove(float x, float y) {
        if (!isGestureInProgress) {
            return false;
        }
        
        // Calculate movement from initial touch
        float deltaY = y - lastTapY;
        float deltaX = x - lastTapX;
        
        // Check for upward swipe from bottom edge
        if (deltaY < -MIN_SWIPE_DISTANCE) {
            Log.d(TAG, "Upward swipe detected from edge - opening app drawer");
            openAppDrawerWithFeedback();
            isGestureInProgress = false;
            return true;
        }
        
        // Check for right swipe from left edge
        if (deltaX > MIN_SWIPE_DISTANCE && lastTapX < EDGE_SWIPE_WIDTH) {
            Log.d(TAG, "Right swipe detected from left edge - opening app drawer");
            openAppDrawerWithFeedback();
            isGestureInProgress = false;
            return true;
        }
        
        // Check for left swipe from right edge
        if (deltaX < -MIN_SWIPE_DISTANCE) {
            DisplayMetrics displayMetrics = getResources().getDisplayMetrics();
            int screenWidth = displayMetrics.widthPixels;
            if (lastTapX > screenWidth - EDGE_SWIPE_WIDTH) {
                Log.d(TAG, "Left swipe detected from right edge - opening app drawer");
                openAppDrawerWithFeedback();
                isGestureInProgress = false;
                return true;
            }
        }
        
        return false;
    }
    
    /**
     * Handle ACTION_UP for tap gestures
     */
    private boolean handleActionUp(float x, float y) {
        isGestureInProgress = false;
        
        // Handle multi-tap gestures
        if (tapCount >= 3) {
            // Triple tap to open app drawer
            Log.d(TAG, "Triple tap detected - opening app drawer");
            openAppDrawerWithFeedback();
            tapCount = 0;
            return true;
        }
        
        // Handle double tap in center area
        if (tapCount == 2) {
            DisplayMetrics displayMetrics = getResources().getDisplayMetrics();
            int screenWidth = displayMetrics.widthPixels;
            int screenHeight = displayMetrics.heightPixels;
            
            // Check if double tap is in center 50% of screen
            if (x > screenWidth * 0.25f && x < screenWidth * 0.75f &&
                y > screenHeight * 0.25f && y < screenHeight * 0.75f) {
                
                Log.d(TAG, "Center double tap detected - opening app drawer");
                openAppDrawerWithFeedback();
                tapCount = 0;
                return true;
            }
        }
        
        return false;
    }
    
    /**
     * Show visual hint for edge gesture
     */
    private void showEdgeGestureHint(float x, float y) {
        try {
            if (gestureHintCard != null) {
                gestureHintCard.setVisibility(View.VISIBLE);
                gestureHintCard.setAlpha(0f);
                
                // Position hint near the touch point
                gestureHintCard.setTranslationX(x - gestureHintCard.getWidth() / 2);
                gestureHintCard.setTranslationY(y - 100); // Slightly above touch point
                
                // Animate hint appearance
                gestureHintCard.animate()
                    .alpha(0.9f)
                    .scaleX(1.1f)
                    .scaleY(1.1f)
                    .setDuration(200)
                    .withEndAction(() -> {
                        // Fade out after delay
                        gestureHintCard.postDelayed(() -> {
                            gestureHintCard.animate()
                                .alpha(0f)
                                .scaleX(1f)
                                .scaleY(1f)
                                .setDuration(300)
                                .withEndAction(() -> {
                                    gestureHintCard.setVisibility(View.GONE);
                                    gestureHintCard.setTranslationX(0);
                                    gestureHintCard.setTranslationY(0);
                                })
                                .start();
                        }, 1500);
                    })
                    .start();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error showing edge gesture hint", e);
        }
    }
    
    /**
     * Open app drawer with enhanced feedback
     */
    private void openAppDrawerWithFeedback() {
        // Provide haptic feedback
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        
        // Show success animation
        showDrawerOpenAnimation();
        
        // Open the drawer
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            openAppDrawer();
        }, 100); // Small delay for feedback
    }
    
    /**
     * Show success animation for drawer opening
     */
    private void showDrawerOpenAnimation() {
        try {
            if (floatingActionButton != null) {
                // Pulse animation on FAB
                floatingActionButton.animate()
                    .scaleX(1.2f)
                    .scaleY(1.2f)
                    .setDuration(100)
                    .withEndAction(() -> {
                        floatingActionButton.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(100)
                            .start();
                    })
                    .start();
            }
            
            // Flash animation on gesture hint
            if (gestureHintCard != null && gestureHintCard.getVisibility() == View.VISIBLE) {
                gestureHintCard.animate()
                    .alpha(1f)
                    .setDuration(100)
                    .start();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error showing drawer open animation", e);
        }
    }
    
    private void setupBackButtonHandling() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                // Disable back button in kiosk mode
                Toast.makeText(HomeScreenActivity.this, "Back button disabled in kiosk mode", Toast.LENGTH_SHORT).show();
            }
        });
    }
    
    private void loadBackgroundImage() {
        try {
            SharedPreferences prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
            String backgroundImagePath = prefs.getString(KEY_BACKGROUND_IMAGE, "default");
            
            // Set background image based on preference
            switch (backgroundImagePath) {
                case "dark":
                    backgroundImageView.setImageResource(R.drawable.home_bg_dark);
                    break;
                case "light":
                    backgroundImageView.setImageResource(R.drawable.home_bg_light);
                    break;
                case "custom":
                    // TODO: Load custom image from storage
                    backgroundImageView.setImageResource(R.drawable.home_bg_default);
                    break;
                default:
                    backgroundImageView.setImageResource(R.drawable.home_bg_default);
                    break;
            }
            
            backgroundImageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Log.d(TAG, "Background image loaded: " + backgroundImagePath);
        } catch (Exception e) {
            Log.e(TAG, "Error loading background image", e);
            // Fallback to solid color background
            backgroundImageView.setBackgroundColor(Color.parseColor("#1a1a1a"));
        }
    }
    
    private void setupWelcomeMessage() {
        try {
            SharedPreferences loginPrefs = getSharedPreferences("BrahmastraPrefs", MODE_PRIVATE);
            String username = loginPrefs.getString("username", "User");
            boolean isAdmin = loginPrefs.getBoolean("isAdmin", false);
            
            String welcomeMessage = "Welcome, " + username;
            if (isAdmin) {
                welcomeMessage += " (Admin)";
            }
            
            welcomeText.setText(welcomeMessage);
            
            // Set comprehensive gesture hint text
            setupGestureHints();
            
            Log.d(TAG, "Welcome message set for user: " + username);
        } catch (Exception e) {
            Log.e(TAG, "Error setting up welcome message", e);
            welcomeText.setText("Welcome to Brahmastra");
            if (gestureHintText != null) {
                gestureHintText.setText("Touch anywhere to see gesture options");
            }
        }
    }
    
    /**
     * Setup comprehensive gesture hints with rotation
     */
    private void setupGestureHints() {
        if (gestureHintText == null) return;
        
        // Array of gesture hints to rotate through
        String[] hints = {
            "👆 Swipe up from anywhere",
            "👉 Swipe right for quick access", 
            "👆 Swipe up from bottom edge",
            "👉 Swipe from side edges",
            "👆 Double tap center area",
            "👆 Triple tap anywhere",
            "👆 Long press anywhere",
            "🎯 Tap the floating button"
        };
        
        // Start with the first hint
        int currentHintIndex = 0;
        gestureHintText.setText(hints[currentHintIndex]);
        
        // Create a rotating hint system
        Runnable hintRotator = new Runnable() {
            int hintIndex = 0;
            
            @Override
            public void run() {
                if (gestureHintText != null && gestureHintText.getVisibility() == View.VISIBLE) {
                    // Fade out current hint
                    gestureHintText.animate()
                        .alpha(0.3f)
                        .setDuration(300)
                        .withEndAction(() -> {
                            // Update text and fade back in
                            hintIndex = (hintIndex + 1) % hints.length;
                            gestureHintText.setText(hints[hintIndex]);
                            gestureHintText.animate()
                                .alpha(0.8f)
                                .setDuration(300)
                                .start();
                        })
                        .start();
                }
                
                // Schedule next rotation in 4 seconds
                if (mainHandler != null) {
                    mainHandler.postDelayed(this, 4000);
                }
            }
        };
        
        // Start hint rotation after 3 seconds
        if (mainHandler != null) {
            mainHandler.postDelayed(hintRotator, 3000);
        }
    }
    
    private void startOverlayServiceIfNeeded() {
        try {
            // Start overlay service to maintain kiosk mode
            OverlayService.startOverlayService(this);
            Log.d(TAG, "Overlay service started");
        } catch (Exception e) {
            Log.e(TAG, "Error starting overlay service", e);
        }
    }
    
    /**
     * Open the app drawer
     */
    private void openAppDrawer() {
        // First try to use the overlay drawer if available
        if (isDrawerOverlaySetup && appDrawerGestureListener != null) {
            appDrawerGestureListener.openDrawer();
            Log.d(TAG, "App drawer overlay opened");
            return;
        }
        
        // Fallback to activity-based drawer
        try {
            // First try to open ModernLauncherActivity
            Intent intent = new Intent(this, ModernLauncherActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            overridePendingTransition(R.anim.slide_up_in, R.anim.slide_up_out);
            
            Log.d(TAG, "App drawer opened - ModernLauncherActivity");
        } catch (Exception e) {
            Log.e(TAG, "Error opening ModernLauncherActivity, trying AppDrawerActivity", e);
            try {
                // Fallback to AppDrawerActivity if ModernLauncherActivity doesn't work
                Intent fallbackIntent = new Intent(this, AppDrawerActivity.class);
                fallbackIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(fallbackIntent);
                overridePendingTransition(R.anim.slide_up_in, R.anim.slide_up_out);
                
                Log.d(TAG, "Fallback: App drawer opened - AppDrawerActivity");
            } catch (Exception fallbackError) {
                Log.e(TAG, "Error opening any app drawer", fallbackError);
                Toast.makeText(this, "Error opening app drawer", Toast.LENGTH_SHORT).show();
            }
        }
    }
    
    /**
     * Open admin dashboard if user is admin
     */
    private void openAdminDashboard() {
        try {
            SharedPreferences prefs = getSharedPreferences("BrahmastraPrefs", MODE_PRIVATE);
            boolean isAdmin = prefs.getBoolean("isAdmin", false);
            
            if (isAdmin) {
                Intent intent = new Intent(this, AdminDashboardActivity.class);
                startActivity(intent);
                overridePendingTransition(R.anim.slide_up_in, R.anim.slide_up_out);
                Log.d(TAG, "Admin dashboard opened");
            } else {
                Toast.makeText(this, "Admin access required", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error opening admin dashboard", e);
        }
    }
    
    /**
     * Provide visual feedback for touch
     */
    private void provideTouchFeedback(float x, float y) {
        try {
            // Show hint card briefly if it's hidden
            if (gestureHintCard != null && gestureHintCard.getVisibility() == View.GONE) {
                gestureHintCard.setVisibility(View.VISIBLE);
                gestureHintCard.setAlpha(0f);
                
                // Position near touch point if coordinates provided
                if (x > 0 && y > 0) {
                    // Calculate safe position within screen bounds
                    DisplayMetrics displayMetrics = getResources().getDisplayMetrics();
                    float safeX = Math.max(100, Math.min(x, displayMetrics.widthPixels - 300));
                    float safeY = Math.max(100, Math.min(y, displayMetrics.heightPixels - 200));
                    
                    gestureHintCard.setTranslationX(safeX - gestureHintCard.getWidth() / 2);
                    gestureHintCard.setTranslationY(safeY - 150);
                }
                
                gestureHintCard.animate()
                    .alpha(1.0f)
                    .scaleX(1.05f)
                    .scaleY(1.05f)
                    .setDuration(200)
                    .withEndAction(() -> {
                        // Pulse effect
                        gestureHintCard.animate()
                            .scaleX(1.0f)
                            .scaleY(1.0f)
                            .setDuration(100)
                            .withEndAction(() -> {
                                // Hide after 3 seconds
                                gestureHintCard.postDelayed(() -> {
                                    gestureHintCard.animate()
                                        .alpha(0.0f)
                                        .setDuration(300)
                                        .withEndAction(() -> {
                                            gestureHintCard.setVisibility(View.GONE);
                                            gestureHintCard.setTranslationX(0);
                                            gestureHintCard.setTranslationY(0);
                                        })
                                        .start();
                                }, 3000);
                            })
                            .start();
                    })
                    .start();
            }
        } catch (Exception e) {
            Log.e(TAG, "Error providing touch feedback", e);
        }
    }
    
    /**
     * Show quick gesture tutorial on first launch
     */
    private void showGestureTutorialIfNeeded() {
        try {
            SharedPreferences prefs = getSharedPreferences("BrahmastraPrefs", MODE_PRIVATE);
            boolean tutorialShown = prefs.getBoolean("gesture_tutorial_shown", false);
            
            if (!tutorialShown) {
                // Mark tutorial as shown
                prefs.edit().putBoolean("gesture_tutorial_shown", true).apply();
                
                // Show tutorial after a delay
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    showGestureTutorialDialog();
                }, 2000);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error checking gesture tutorial", e);
        }
    }
    
    /**
     * Show gesture tutorial dialog
     */
    private void showGestureTutorialDialog() {
        try {
            new android.app.AlertDialog.Builder(this)
                .setTitle("🚀 Quick Start Guide")
                .setMessage("Multiple ways to open your apps:\n\n" +
                           "👆 Swipe up from anywhere\n" +
                           "👉 Swipe right from anywhere\n" +
                           "🎯 Tap the floating action button\n" +
                           "👆 Swipe up from bottom edge\n" +
                           "👉 Swipe from left/right edges\n" +
                           "🔄 Double tap center area\n" +
                           "🔄 Triple tap anywhere\n" +
                           "⏳ Long press anywhere\n\n" +
                           "Try any of these gestures now!")
                .setPositiveButton("Got it!", (dialog, which) -> {
                    // Provide a gentle hint by showing the gesture card
                    if (gestureHintCard != null) {
                        provideTouchFeedback(-1, -1);
                    }
                })
                .setCancelable(true)
                .show();
        } catch (Exception e) {
            Log.e(TAG, "Error showing gesture tutorial", e);
        }
    }
    
    /**
     * Gesture listener class
     */
    private class GestureListener extends GestureDetector.SimpleOnGestureListener {
        
        @Override
        public boolean onDown(MotionEvent e) {
            return true;
        }
        
        @Override
        public boolean onSingleTapUp(@NonNull MotionEvent e) {
            // Provide visual feedback on tap
            provideTouchFeedback(e.getX(), e.getY());
            return true;
        }
        
        @Override
        public boolean onDoubleTap(@NonNull MotionEvent e) {
            // Double tap to open admin dashboard (if admin)
            openAdminDashboard();
            return true;
        }
        
        @Override
        public boolean onFling(@NonNull MotionEvent e1, @NonNull MotionEvent e2, float velocityX, float velocityY) {
            try {
                // Calculate the distance and velocity
                float diffX = e2.getX() - e1.getX();
                float diffY = e2.getY() - e1.getY();
                
                Log.d(TAG, "Fling detected: diffX=" + diffX + ", diffY=" + diffY + 
                      ", velocityX=" + velocityX + ", velocityY=" + velocityY);
                
                // Check if it's a vertical swipe (prioritize vertical gestures)
                if (Math.abs(diffY) > Math.abs(diffX) * 0.7f) { // More lenient vertical detection
                    // Vertical swipe
                    if (Math.abs(diffY) > MIN_SWIPE_DISTANCE && Math.abs(velocityY) > MIN_SWIPE_VELOCITY) {
                        if (diffY < 0) {
                            // Swipe up - open app drawer with feedback
                            Log.d(TAG, "Vertical swipe up detected - opening app drawer");
                            openAppDrawerWithFeedback();
                            return true;
                        } else if (diffY > MIN_SWIPE_DISTANCE * 1.5f) {
                            // Significant swipe down - close drawer if open
                            if (appDrawerGestureListener != null && appDrawerGestureListener.isDrawerOpen()) {
                                Log.d(TAG, "Swipe down detected - closing app drawer");
                                appDrawerGestureListener.closeDrawer();
                                return true;
                            } else {
                                // Show gesture hint
                                provideTouchFeedback(e2.getX(), e2.getY());
                                showGestureInstructions();
                                return true;
                            }
                        }
                    }
                }
                
                // Check for horizontal swipes (less restrictive)
                else if (Math.abs(diffX) > MIN_SWIPE_DISTANCE && Math.abs(velocityX) > MIN_SWIPE_VELOCITY) {
                    if (diffX > 0) {
                        // Swipe right - alternative gesture to open drawer
                        Log.d(TAG, "Right swipe detected - opening app drawer");
                        openAppDrawerWithFeedback();
                        return true;
                    } else {
                        // Swipe left - could be used for other actions
                        Log.d(TAG, "Left swipe detected - showing gesture help");
                        showGestureInstructions();
                        return true;
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Error handling fling gesture", e);
            }
            return false;
        }
        
        
        @Override
        public void onLongPress(@NonNull MotionEvent e) {
            // Long press to open app drawer (alternative method)
            Log.d(TAG, "Long press detected - opening app drawer");
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            openAppDrawerWithFeedback();
        }
    }
    
    /**
     * Load wallpaper with smooth animation
     */
    private void loadWallpaperWithAnimation() {
        try {
            if (backgroundImageView == null) {
                Log.e(TAG, "backgroundImageView is null, cannot load wallpaper!");
                loadBackgroundImage();
                return;
            }
            
            if (wallpaperManager == null) {
                Log.e(TAG, "WallpaperManager is null, initializing...");
                wallpaperManager = new WallpaperManager(this);
            }
            
            // Ensure ImageView is visible before loading
            backgroundImageView.setVisibility(View.VISIBLE);
            backgroundImageView.setAlpha(1.0f);
            
            // Load wallpaper with fade animation
            wallpaperManager.loadWallpaperWithAnimation(backgroundImageView, "fade");
            Log.d(TAG, "Wallpaper loaded with animation successfully");
        } catch (Exception e) {
            Log.e(TAG, "Error loading wallpaper with animation", e);
            loadBackgroundImage();
        }
    }
    
    /**
     * Setup time and date display with live updates
     */
    private void setupTimeAndDate() {
        updateTimeAndDate();
        
        // Create runnable for time updates
        timeUpdateRunnable = new Runnable() {
            @Override
            public void run() {
                updateTimeAndDate();
                // Schedule next update in 1 second
                mainHandler.postDelayed(this, 1000);
            }
        };
        
        // Start the timer
        mainHandler.post(timeUpdateRunnable);
        Log.d(TAG, "Time and date setup completed");
    }
    
    /**
     * Update time and date display
     */
    private void updateTimeAndDate() {
        try {
            Date currentDate = new Date();
            SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());
            SimpleDateFormat dateFormat = new SimpleDateFormat("MMMM dd, yyyy", Locale.getDefault());
            SimpleDateFormat dayFormat = new SimpleDateFormat("EEEE", Locale.getDefault());
            
            if (timeDisplay != null) {
                timeDisplay.setText(timeFormat.format(currentDate));
            }
            if (dateDisplay != null) {
                dateDisplay.setText(dateFormat.format(currentDate));
            }
            if (dayDisplay != null) {
                dayDisplay.setText(dayFormat.format(currentDate).toUpperCase());
            }
        } catch (Exception e) {
            Log.e(TAG, "Error updating time and date", e);
        }
    }
    
    /**
     * Setup floating action button with animations
     */
    private void setupFloatingActionButton() {
        if (floatingActionButton != null) {
            floatingActionButton.setOnClickListener(v -> {
                // Animate FAB press
                animateFABPress(() -> openModernLauncher());
            });
            
            // Add spring animation on touch
            floatingActionButton.setOnTouchListener((v, event) -> {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        animateFABScale(0.9f);
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        animateFABScale(1.0f);
                        break;
                }
                return false;
            });
            
            Log.d(TAG, "Floating action button setup completed");
        }
    }
    
    /**
     * Animate FAB press with spring animation
     */
    private void animateFABPress(Runnable onComplete) {
        if (floatingActionButton == null) return;
        
        SpringAnimation scaleDown = new SpringAnimation(floatingActionButton, DynamicAnimation.SCALE_X, 0.85f);
        SpringForce springForce = new SpringForce(0.85f)
                .setStiffness(SPRING_STIFFNESS * 1.5f)
                .setDampingRatio(SPRING_DAMPING);
        
        scaleDown.setSpring(springForce);
        scaleDown.addEndListener((animation, canceled, value, velocity) -> {
            if (!canceled) {
                SpringAnimation scaleUp = new SpringAnimation(floatingActionButton, DynamicAnimation.SCALE_X, 1.0f);
                SpringForce restoreSpring = new SpringForce(1.0f)
                        .setStiffness(SPRING_STIFFNESS)
                        .setDampingRatio(SPRING_DAMPING * 0.7f);
                
                scaleUp.setSpring(restoreSpring);
                scaleUp.addEndListener((anim, cancelled, val, vel) -> {
                    if (!cancelled && onComplete != null) {
                        onComplete.run();
                    }
                });
                
                scaleUp.start();
            }
        });
        
        // Also animate Y scale
        SpringAnimation scaleDownY = new SpringAnimation(floatingActionButton, DynamicAnimation.SCALE_Y, 0.85f);
        scaleDownY.setSpring(springForce);
        scaleDownY.addEndListener((animation, canceled, value, velocity) -> {
            if (!canceled) {
                SpringAnimation scaleUpY = new SpringAnimation(floatingActionButton, DynamicAnimation.SCALE_Y, 1.0f);
                SpringForce restoreSpring = new SpringForce(1.0f)
                        .setStiffness(SPRING_STIFFNESS)
                        .setDampingRatio(SPRING_DAMPING * 0.7f);
                scaleUpY.setSpring(restoreSpring);
                scaleUpY.start();
            }
        });
        
        scaleDown.start();
        scaleDownY.start();
    }
    
    /**
     * Animate FAB scale for touch feedback
     */
    private void animateFABScale(float scale) {
        if (floatingActionButton == null) return;
        
        SpringAnimation scaleX = AdvancedAnimationUtils.createThemeAwareSpringAnimation(
            floatingActionButton, DynamicAnimation.SCALE_X, scale, true);
        SpringAnimation scaleY = AdvancedAnimationUtils.createThemeAwareSpringAnimation(
            floatingActionButton, DynamicAnimation.SCALE_Y, scale, true);
        
        scaleX.start();
        scaleY.start();
    }
    
    /**
     * Open modern launcher with smooth transition
     */
    private void openModernLauncher() {
        // Just call openAppDrawer since it handles both activities
        openAppDrawer();
    }
    
    /**
     * Animate entrance with staggered effects
     */
    private void animateEntrance() {
        // Set initial states
        if (timeContainer != null) {
            timeContainer.setAlpha(0f);
            timeContainer.setTranslationY(-100f);
        }
        
        if (welcomeText != null) {
            welcomeText.setAlpha(0f);
            welcomeText.setTranslationY(50f);
        }
        
        if (floatingActionButton != null) {
            floatingActionButton.setAlpha(0f);
            floatingActionButton.setScaleX(0.5f);
            floatingActionButton.setScaleY(0.5f);
        }
        
        if (gestureHintCard != null) {
            gestureHintCard.setAlpha(0f);
            gestureHintCard.setTranslationY(100f);
        }
        
        // Animate entrance
        AnimatorSet entranceAnimation = new AnimatorSet();
        
        // Time container animation
        ObjectAnimator timeAlpha = ObjectAnimator.ofFloat(timeContainer, "alpha", 0f, 1f);
        ObjectAnimator timeTranslation = ObjectAnimator.ofFloat(timeContainer, "translationY", -100f, 0f);
        AnimatorSet timeSet = new AnimatorSet();
        timeSet.playTogether(timeAlpha, timeTranslation);
        timeSet.setDuration(LONG_ANIMATION_DURATION);
        timeSet.setInterpolator(new DecelerateInterpolator());
        
        // Welcome text animation
        ObjectAnimator welcomeAlpha = ObjectAnimator.ofFloat(welcomeText, "alpha", 0f, 1f);
        ObjectAnimator welcomeTranslation = ObjectAnimator.ofFloat(welcomeText, "translationY", 50f, 0f);
        AnimatorSet welcomeSet = new AnimatorSet();
        welcomeSet.playTogether(welcomeAlpha, welcomeTranslation);
        welcomeSet.setDuration(ANIMATION_DURATION);
        welcomeSet.setStartDelay(200);
        welcomeSet.setInterpolator(new OvershootInterpolator(1.1f));
        
        // FAB animation
        ObjectAnimator fabAlpha = ObjectAnimator.ofFloat(floatingActionButton, "alpha", 0f, 1f);
        ObjectAnimator fabScaleX = ObjectAnimator.ofFloat(floatingActionButton, "scaleX", 0.5f, 1f);
        ObjectAnimator fabScaleY = ObjectAnimator.ofFloat(floatingActionButton, "scaleY", 0.5f, 1f);
        AnimatorSet fabSet = new AnimatorSet();
        fabSet.playTogether(fabAlpha, fabScaleX, fabScaleY);
        fabSet.setDuration(ANIMATION_DURATION);
        fabSet.setStartDelay(400);
        fabSet.setInterpolator(new OvershootInterpolator(1.3f));
        
        // Gesture hint animation
        ObjectAnimator hintAlpha = ObjectAnimator.ofFloat(gestureHintCard, "alpha", 0f, 0.8f);
        ObjectAnimator hintTranslation = ObjectAnimator.ofFloat(gestureHintCard, "translationY", 100f, 0f);
        AnimatorSet hintSet = new AnimatorSet();
        hintSet.playTogether(hintAlpha, hintTranslation);
        hintSet.setDuration(ANIMATION_DURATION);
        hintSet.setStartDelay(600);
        hintSet.setInterpolator(new DecelerateInterpolator());
        
        // Play all animations
        entranceAnimation.playTogether(timeSet, welcomeSet, fabSet, hintSet);
        entranceAnimation.start();
        
        Log.d(TAG, "Entrance animation started");
    }
    
    /**
     * Setup quick action cards click handlers
     */
    private void setupQuickActionCards() {
        // Temporarily disabled until views are properly generated
        Log.d(TAG, "Quick action cards setup skipped - views not available");
    }
    
    /**
     * Animate card press with scale effect
     */
    private void animateCardPress(View card, Runnable onComplete) {
        if (card == null) return;
        
        // Scale down animation
        card.animate()
            .scaleX(0.95f)
            .scaleY(0.95f)
            .setDuration(100)
            .setInterpolator(new AccelerateInterpolator())
            .withEndAction(() -> {
                // Scale back up
                card.animate()
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .setDuration(100)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> {
                        if (onComplete != null) {
                            onComplete.run();
                        }
                    })
                    .start();
            })
            .start();
    }
    
    /**
     * Start periodic updates (wallpaper refresh and time update)
     */
    private void startPeriodicUpdates() {
        // Start wallpaper refresh timer
        wallpaperRefreshRunnable = new Runnable() {
            @Override
            public void run() {
                try {
                    if (wallpaperManager != null && backgroundImageView != null) {
                        wallpaperManager.refreshWallpaperIfChanged(backgroundImageView);
                    }
                    // Schedule next check in 5 seconds
                    mainHandler.postDelayed(this, 5000);
                } catch (Exception e) {
                    Log.e(TAG, "Error in wallpaper refresh timer", e);
                }
            }
        };
        
        // Start the wallpaper refresh timer
        mainHandler.postDelayed(wallpaperRefreshRunnable, 5000);
        Log.d(TAG, "Periodic updates started");
    }
}
