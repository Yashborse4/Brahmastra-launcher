package com.example.brahmastra.gesture;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.PointF;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/**
 * Enhanced wallpaper gesture handler that provides comprehensive gesture detection
 * across the entire screen surface with intelligent zone-based sensitivity
 */
public class WallpaperGestureHandler {
    
    private static final String TAG = "WallpaperGestureHandler";
    
    // Gesture sensitivity constants
    private static final int MIN_SWIPE_DISTANCE = 80;
    private static final int MIN_EDGE_SWIPE_DISTANCE = 60;
    private static final int MIN_VELOCITY = 120;
    private static final int EDGE_WIDTH = 120;
    private static final int CORNER_SIZE = 200;
    
    // Multi-tap detection
    private static final int DOUBLE_TAP_TIMEOUT = 400;
    private static final int TRIPLE_TAP_TIMEOUT = 600;
    private static final int MAX_TAP_DISTANCE = 80;
    
    // Long press detection
    private static final int LONG_PRESS_TIMEOUT = 600;
    
    // Gesture zones
    public enum GestureZone {
        LEFT_EDGE, RIGHT_EDGE, BOTTOM_EDGE, TOP_EDGE,
        LEFT_BOTTOM_CORNER, RIGHT_BOTTOM_CORNER,
        LEFT_TOP_CORNER, RIGHT_TOP_CORNER,
        CENTER, ANYWHERE
    }
    
    // Gesture types
    public enum GestureType {
        SWIPE_UP, SWIPE_DOWN, SWIPE_LEFT, SWIPE_RIGHT,
        DOUBLE_TAP, TRIPLE_TAP, LONG_PRESS,
        EDGE_SWIPE_UP, EDGE_SWIPE_RIGHT, EDGE_SWIPE_LEFT
    }
    
    private final Context context;
    private final WallpaperGestureListener listener;
    private final int screenWidth;
    private final int screenHeight;
    
    // Touch tracking
    private VelocityTracker velocityTracker;
    private PointF initialTouch = new PointF();
    private PointF currentTouch = new PointF();
    private long gestureStartTime;
    private boolean isGestureInProgress = false;
    
    // Multi-tap tracking
    private int tapCount = 0;
    private long lastTapTime = 0;
    private PointF lastTapLocation = new PointF();
    
    // Long press detection
    private Handler longPressHandler = new Handler(Looper.getMainLooper());
    private Runnable longPressRunnable;
    private boolean longPressTriggered = false;
    
    // Visual feedback
    private View targetView;
    private ValueAnimator rippleAnimator;
    
    public interface WallpaperGestureListener {
        void onGestureDetected(GestureType gestureType, GestureZone zone, float velocity, PointF location);
        void onGestureStart(GestureZone zone, PointF location);
        void onGestureProgress(float progress, PointF currentLocation);
        void onGestureEnd(PointF location);
        void onGestureCancelled();
        
        // Visual feedback callbacks
        void onShowRippleEffect(PointF location, int intensity);
        void onShowEdgeHighlight(GestureZone edge, float intensity);
        void onHideVisualFeedback();
    }
    
    public WallpaperGestureHandler(Context context, View targetView, int screenWidth, int screenHeight, WallpaperGestureListener listener) {
        this.context = context;
        this.targetView = targetView;
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        this.listener = listener;
    }
    
    /**
     * Handle touch events with comprehensive gesture detection
     */
    public boolean onTouchEvent(MotionEvent event) {
        // Initialize velocity tracker
        if (velocityTracker == null) {
            velocityTracker = VelocityTracker.obtain();
        }
        velocityTracker.addMovement(event);
        
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                return handleActionDown(event);
                
            case MotionEvent.ACTION_MOVE:
                return handleActionMove(event);
                
            case MotionEvent.ACTION_UP:
                return handleActionUp(event);
                
            case MotionEvent.ACTION_CANCEL:
                return handleActionCancel(event);
                
            default:
                return false;
        }
    }
    
    private boolean handleActionDown(MotionEvent event) {
        // Reset state
        initialTouch.set(event.getX(), event.getY());
        currentTouch.set(event.getX(), event.getY());
        gestureStartTime = System.currentTimeMillis();
        isGestureInProgress = true;
        longPressTriggered = false;
        
        // Determine gesture zone
        GestureZone zone = determineGestureZone(initialTouch);
        
        // Notify gesture start
        if (listener != null) {
            listener.onGestureStart(zone, new PointF(initialTouch.x, initialTouch.y));
        }
        
        // Handle multi-tap detection
        handleMultiTapDetection(event);
        
        // Setup long press detection
        setupLongPressDetection(event);
        
        // Show visual feedback for edge zones
        if (isEdgeZone(zone)) {
            showEdgeHighlight(zone, 0.3f);
        }
        
        Log.d(TAG, "Gesture started in zone: " + zone + " at (" + initialTouch.x + ", " + initialTouch.y + ")");
        return true;
    }
    
    private boolean handleActionMove(MotionEvent event) {
        if (!isGestureInProgress) {
            return false;
        }
        
        currentTouch.set(event.getX(), event.getY());
        
        // Calculate movement distance
        float deltaX = currentTouch.x - initialTouch.x;
        float deltaY = currentTouch.y - initialTouch.y;
        float distance = (float) Math.sqrt(deltaX * deltaX + deltaY * deltaY);
        
        // Cancel long press if user moved too much
        if (distance > MAX_TAP_DISTANCE) {
            cancelLongPress();
        }
        
        // Provide progress feedback
        if (listener != null) {
            float progress = Math.min(1.0f, distance / MIN_SWIPE_DISTANCE);
            listener.onGestureProgress(progress, new PointF(currentTouch.x, currentTouch.y));
        }
        
        // Check for gesture completion during move (for immediate response)
        if (distance > MIN_SWIPE_DISTANCE) {
            GestureZone zone = determineGestureZone(initialTouch);
            if (checkGestureCompletion(deltaX, deltaY, zone)) {
                isGestureInProgress = false;
                return true;
            }
        }
        
        return true;
    }
    
    private boolean handleActionUp(MotionEvent event) {
        if (!isGestureInProgress) {
            return false;
        }
        
        boolean handled = false;
        
        try {
            // Calculate final movement
            float deltaX = event.getX() - initialTouch.x;
            float deltaY = event.getY() - initialTouch.y;
            float distance = (float) Math.sqrt(deltaX * deltaX + deltaY * deltaY);
            
            // Calculate velocity
            velocityTracker.computeCurrentVelocity(1000);
            float velocityX = velocityTracker.getXVelocity();
            float velocityY = velocityTracker.getYVelocity();
            float totalVelocity = (float) Math.sqrt(velocityX * velocityX + velocityY * velocityY);
            
            GestureZone zone = determineGestureZone(initialTouch);
            
            Log.d(TAG, "Gesture ended - Distance: " + distance + ", Velocity: " + totalVelocity + ", Zone: " + zone);
            
            // Check for swipe gestures first
            if (distance > getMinSwipeDistance(zone) && totalVelocity > MIN_VELOCITY) {
                handled = handleSwipeGesture(deltaX, deltaY, totalVelocity, zone, event);
            }
            // Check for tap gestures if no swipe detected
            else if (distance < MAX_TAP_DISTANCE) {
                handled = handleTapGesture(event);
            }
            
            // Notify gesture end
            if (listener != null) {
                listener.onGestureEnd(new PointF(event.getX(), event.getY()));
                listener.onHideVisualFeedback();
            }
            
        } finally {
            // Cleanup
            isGestureInProgress = false;
            cancelLongPress();
            cleanupVelocityTracker();
        }
        
        return handled;
    }
    
    private boolean handleActionCancel(MotionEvent event) {
        isGestureInProgress = false;
        cancelLongPress();
        cleanupVelocityTracker();
        
        if (listener != null) {
            listener.onGestureCancelled();
            listener.onHideVisualFeedback();
        }
        
        return false;
    }
    
    private boolean handleSwipeGesture(float deltaX, float deltaY, float velocity, GestureZone zone, MotionEvent event) {
        GestureType gestureType;
        PointF location = new PointF(event.getX(), event.getY());
        
        // Determine swipe direction with zone-specific logic
        if (Math.abs(deltaY) > Math.abs(deltaX)) {
            // Vertical swipe
            if (deltaY < 0) {
                gestureType = isEdgeZone(zone) ? GestureType.EDGE_SWIPE_UP : GestureType.SWIPE_UP;
            } else {
                gestureType = GestureType.SWIPE_DOWN;
            }
        } else {
            // Horizontal swipe
            if (deltaX > 0) {
                gestureType = zone == GestureZone.LEFT_EDGE ? GestureType.EDGE_SWIPE_RIGHT : GestureType.SWIPE_RIGHT;
            } else {
                gestureType = zone == GestureZone.RIGHT_EDGE ? GestureType.EDGE_SWIPE_LEFT : GestureType.SWIPE_LEFT;
            }
        }
        
        // Provide haptic feedback
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        
        // Show ripple effect
        if (listener != null) {
            int intensity = velocity > MIN_VELOCITY * 2 ? 100 : 60;
            listener.onShowRippleEffect(location, intensity);
            listener.onGestureDetected(gestureType, zone, velocity, location);
        }
        
        Log.d(TAG, "Swipe gesture detected: " + gestureType + " in zone: " + zone + " with velocity: " + velocity);
        return true;
    }
    
    private boolean handleTapGesture(MotionEvent event) {
        long currentTime = System.currentTimeMillis();
        PointF location = new PointF(event.getX(), event.getY());
        
        // Check if this could be part of a multi-tap sequence
        if (currentTime - lastTapTime < DOUBLE_TAP_TIMEOUT && 
            getDistance(location, lastTapLocation) < MAX_TAP_DISTANCE) {
            tapCount++;
        } else {
            tapCount = 1;
        }
        
        lastTapTime = currentTime;
        lastTapLocation.set(location.x, location.y);
        
        // Handle multi-tap with delay to detect higher tap counts
        if (tapCount == 1) {
            // Wait to see if more taps are coming
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (tapCount == 1 && currentTime == lastTapTime) {
                    // Single tap confirmed
                    handleSingleTap(location);
                }
            }, DOUBLE_TAP_TIMEOUT);
        } else if (tapCount == 2) {
            // Wait to see if triple tap is coming
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (tapCount == 2) {
                    // Double tap confirmed
                    handleDoubleTap(location);
                    tapCount = 0;
                }
            }, TRIPLE_TAP_TIMEOUT - DOUBLE_TAP_TIMEOUT);
        } else if (tapCount >= 3) {
            // Triple tap or higher
            handleTripleTap(location);
            tapCount = 0;
        }
        
        return true;
    }
    
    private void handleSingleTap(PointF location) {
        // Single tap just provides visual feedback
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        if (listener != null) {
            listener.onShowRippleEffect(location, 30);
        }
        Log.d(TAG, "Single tap at (" + location.x + ", " + location.y + ")");
    }
    
    private void handleDoubleTap(PointF location) {
        GestureZone zone = determineGestureZone(location);
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        
        if (listener != null) {
            listener.onShowRippleEffect(location, 60);
            listener.onGestureDetected(GestureType.DOUBLE_TAP, zone, 0, location);
        }
        
        Log.d(TAG, "Double tap detected in zone: " + zone + " at (" + location.x + ", " + location.y + ")");
    }
    
    private void handleTripleTap(PointF location) {
        GestureZone zone = determineGestureZone(location);
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        
        if (listener != null) {
            listener.onShowRippleEffect(location, 80);
            listener.onGestureDetected(GestureType.TRIPLE_TAP, zone, 0, location);
        }
        
        Log.d(TAG, "Triple tap detected in zone: " + zone + " at (" + location.x + ", " + location.y + ")");
    }
    
    private void setupLongPressDetection(MotionEvent event) {
        cancelLongPress();
        
        longPressRunnable = () -> {
            if (isGestureInProgress && !longPressTriggered) {
                longPressTriggered = true;
                PointF location = new PointF(event.getX(), event.getY());
                GestureZone zone = determineGestureZone(location);
                
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                
                if (listener != null) {
                    listener.onShowRippleEffect(location, 90);
                    listener.onGestureDetected(GestureType.LONG_PRESS, zone, 0, location);
                }
                
                Log.d(TAG, "Long press detected in zone: " + zone + " at (" + location.x + ", " + location.y + ")");
            }
        };
        
        longPressHandler.postDelayed(longPressRunnable, LONG_PRESS_TIMEOUT);
    }
    
    private void cancelLongPress() {
        if (longPressRunnable != null) {
            longPressHandler.removeCallbacks(longPressRunnable);
            longPressRunnable = null;
        }
    }
    
    private void handleMultiTapDetection(MotionEvent event) {
        long currentTime = System.currentTimeMillis();
        PointF location = new PointF(event.getX(), event.getY());
        
        // Reset tap count if too much time has passed or location is too different
        if (currentTime - lastTapTime > DOUBLE_TAP_TIMEOUT ||
            getDistance(location, lastTapLocation) > MAX_TAP_DISTANCE) {
            tapCount = 0;
        }
    }
    
    private boolean checkGestureCompletion(float deltaX, float deltaY, GestureZone zone) {
        float distance = (float) Math.sqrt(deltaX * deltaX + deltaY * deltaY);
        
        // Check for immediate gesture completion for responsive feedback
        if (distance > MIN_SWIPE_DISTANCE * 1.5f) {
            // Calculate velocity
            velocityTracker.computeCurrentVelocity(1000);
            float totalVelocity = (float) Math.sqrt(
                Math.pow(velocityTracker.getXVelocity(), 2) + 
                Math.pow(velocityTracker.getYVelocity(), 2)
            );
            
            if (totalVelocity > MIN_VELOCITY * 1.2f) {
                // Trigger gesture immediately for very fast swipes
                return handleSwipeGesture(deltaX, deltaY, totalVelocity, zone, null);
            }
        }
        
        return false;
    }
    
    private GestureZone determineGestureZone(PointF point) {
        float x = point.x;
        float y = point.y;
        
        // Check corners first (they have priority)
        if (x < CORNER_SIZE && y < CORNER_SIZE) {
            return GestureZone.LEFT_TOP_CORNER;
        } else if (x > screenWidth - CORNER_SIZE && y < CORNER_SIZE) {
            return GestureZone.RIGHT_TOP_CORNER;
        } else if (x < CORNER_SIZE && y > screenHeight - CORNER_SIZE) {
            return GestureZone.LEFT_BOTTOM_CORNER;
        } else if (x > screenWidth - CORNER_SIZE && y > screenHeight - CORNER_SIZE) {
            return GestureZone.RIGHT_BOTTOM_CORNER;
        }
        
        // Check edges
        if (x < EDGE_WIDTH) {
            return GestureZone.LEFT_EDGE;
        } else if (x > screenWidth - EDGE_WIDTH) {
            return GestureZone.RIGHT_EDGE;
        } else if (y < EDGE_WIDTH) {
            return GestureZone.TOP_EDGE;
        } else if (y > screenHeight - EDGE_WIDTH) {
            return GestureZone.BOTTOM_EDGE;
        }
        
        // Default to center
        return GestureZone.CENTER;
    }
    
    private boolean isEdgeZone(GestureZone zone) {
        return zone == GestureZone.LEFT_EDGE || zone == GestureZone.RIGHT_EDGE || 
               zone == GestureZone.BOTTOM_EDGE || zone == GestureZone.TOP_EDGE ||
               zone == GestureZone.LEFT_BOTTOM_CORNER || zone == GestureZone.RIGHT_BOTTOM_CORNER ||
               zone == GestureZone.LEFT_TOP_CORNER || zone == GestureZone.RIGHT_TOP_CORNER;
    }
    
    private int getMinSwipeDistance(GestureZone zone) {
        return isEdgeZone(zone) ? MIN_EDGE_SWIPE_DISTANCE : MIN_SWIPE_DISTANCE;
    }
    
    private void showEdgeHighlight(GestureZone edge, float intensity) {
        if (listener != null) {
            listener.onShowEdgeHighlight(edge, intensity);
        }
    }
    
    private float getDistance(PointF point1, PointF point2) {
        float dx = point1.x - point2.x;
        float dy = point1.y - point2.y;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }
    
    private void performHapticFeedback(int feedbackType) {
        try {
            if (targetView != null) {
                targetView.performHapticFeedback(feedbackType, 
                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            }
        } catch (Exception e) {
            Log.w(TAG, "Haptic feedback failed", e);
        }
    }
    
    private void cleanupVelocityTracker() {
        // Fix crash #5: Prevent double recycle by setting to null immediately
        if (velocityTracker != null) {
            try {
                velocityTracker.recycle();
            } catch (IllegalStateException e) {
                Log.w(TAG, "VelocityTracker already recycled", e);
            } finally {
                velocityTracker = null;
            }
        }
    }
    
    /**
     * Update sensitivity settings
     */
    public void updateSensitivity(float swipeMultiplier, float velocityMultiplier) {
        // These could be used to adjust the constants dynamically
        // For now, keeping the implementation simple with fixed constants
        Log.d(TAG, "Sensitivity updated - Swipe: " + swipeMultiplier + ", Velocity: " + velocityMultiplier);
    }
    
    /**
     * Enable or disable specific gesture types
     */
    public void setGestureEnabled(GestureType gestureType, boolean enabled) {
        // Implementation for enabling/disabling specific gestures
        Log.d(TAG, "Gesture " + gestureType + " set to: " + enabled);
    }
    
    /**
     * Get current gesture state
     */
    public boolean isGestureInProgress() {
        return isGestureInProgress;
    }
    
    /**
     * Reset gesture state
     */
    public void reset() {
        isGestureInProgress = false;
        longPressTriggered = false;
        tapCount = 0;
        cancelLongPress();
        cleanupVelocityTracker();
        
        if (listener != null) {
            listener.onHideVisualFeedback();
        }
    }
}