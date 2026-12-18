package com.example.brahmastra.gesture;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.util.Log;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/**
 * Advanced gesture listener for app drawer with smooth animations
 * Provides responsive swipe-up gesture detection from bottom of screen
 */
public class AppDrawerGestureListener extends GestureDetector.SimpleOnGestureListener {
    
    private static final String TAG = "AppDrawerGesture";
    
    // Gesture thresholds
    private static final int SWIPE_MIN_DISTANCE = 120; // Minimum distance for swipe
    private static final int SWIPE_THRESHOLD_VELOCITY = 200; // Minimum velocity
    private static final int SWIPE_MAX_OFF_PATH = 250; // Maximum deviation from vertical
    private static final float BOTTOM_ZONE_HEIGHT_RATIO = 0.25f; // Bottom 25% of screen
    
    // Animation constants
    private static final int ANIMATION_DURATION = 300;
    private static final int ANIMATION_OVERSHOOT_DURATION = 350;
    
    private final Context context;
    private final OnDrawerGestureListener listener;
    private final int screenHeight;
    private final int bottomZoneHeight;
    private VelocityTracker velocityTracker;
    
    // Touch tracking
    private float initialY;
    private float initialX;
    private boolean isTrackingGesture = false;
    private boolean isDrawerOpen = false;
    
    // Drawer view reference
    private View drawerView;
    private View backgroundDim;
    
    public interface OnDrawerGestureListener {
        void onDrawerOpen();
        void onDrawerClose();
        void onDrawerSlide(float slideOffset); // 0.0 = closed, 1.0 = open
        void onGestureStart();
        void onGestureEnd();
    }
    
    public AppDrawerGestureListener(Context context, OnDrawerGestureListener listener, int screenHeight) {
        this.context = context;
        this.listener = listener;
        this.screenHeight = screenHeight;
        this.bottomZoneHeight = (int) (screenHeight * BOTTOM_ZONE_HEIGHT_RATIO);
    }
    
    public void setDrawerView(View drawerView) {
        this.drawerView = drawerView;
    }
    
    public void setBackgroundDim(View backgroundDim) {
        this.backgroundDim = backgroundDim;
    }
    
    @Override
    public boolean onDown(MotionEvent e) {
        // Reset tracking
        initialY = e.getY();
        initialX = e.getX();
        
        // Check if touch started in bottom zone
        if (initialY > screenHeight - bottomZoneHeight) {
            isTrackingGesture = true;
            if (listener != null) {
                listener.onGestureStart();
            }
            
            // Initialize velocity tracker
            if (velocityTracker == null) {
                velocityTracker = VelocityTracker.obtain();
            } else {
                velocityTracker.clear();
            }
            velocityTracker.addMovement(e);
            
            Log.d(TAG, "Gesture tracking started from bottom zone");
            return true;
        }
        
        return false;
    }
    
    @Override
    public boolean onScroll(MotionEvent e1, MotionEvent e2, float distanceX, float distanceY) {
        if (!isTrackingGesture || e1 == null || e2 == null) {
            return false;
        }
        
        // Add movement to velocity tracker
        if (velocityTracker != null) {
            velocityTracker.addMovement(e2);
        }
        
        float deltaY = e2.getY() - e1.getY();
        float deltaX = e2.getX() - e1.getX();
        
        // Check if movement is mostly vertical
        if (Math.abs(deltaX) < Math.abs(deltaY)) {
            // Calculate slide offset (0 to 1)
            float slideOffset = Math.min(1.0f, Math.max(0.0f, -deltaY / (screenHeight * 0.5f)));
            
            // Provide real-time feedback during scroll
            if (listener != null && deltaY < 0) {
                listener.onDrawerSlide(slideOffset);
            }
            
            // If drawer view is set, animate it in real-time
            if (drawerView != null && deltaY < 0) {
                float translationY = Math.max(0, screenHeight + deltaY);
                drawerView.setTranslationY(translationY);
                
                // Update background dim alpha
                if (backgroundDim != null) {
                    float alpha = Math.min(0.7f, slideOffset * 0.7f);
                    backgroundDim.setAlpha(alpha);
                }
            }
            
            return true;
        }
        
        return false;
    }
    
    @Override
    public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
        if (!isTrackingGesture || e1 == null || e2 == null) {
            return false;
        }
        
        try {
            float deltaY = e2.getY() - e1.getY();
            float deltaX = e2.getX() - e1.getX();
            
            // Check if swipe is vertical enough
            if (Math.abs(deltaX) > SWIPE_MAX_OFF_PATH) {
                Log.d(TAG, "Swipe too horizontal, ignoring");
                return false;
            }
            
            // Check for upward swipe
            if (deltaY < -SWIPE_MIN_DISTANCE && Math.abs(velocityY) > SWIPE_THRESHOLD_VELOCITY) {
                Log.d(TAG, "Valid upward swipe detected - opening drawer");
                openDrawerWithAnimation();
                return true;
            }
            
            // Check for downward swipe (if drawer is open)
            if (isDrawerOpen && deltaY > SWIPE_MIN_DISTANCE && Math.abs(velocityY) > SWIPE_THRESHOLD_VELOCITY) {
                Log.d(TAG, "Valid downward swipe detected - closing drawer");
                closeDrawerWithAnimation();
                return true;
            }
            
        } catch (Exception e) {
            Log.e(TAG, "Error in onFling", e);
        } finally {
            isTrackingGesture = false;
            if (listener != null) {
                listener.onGestureEnd();
            }
            
            // Clean up velocity tracker
            if (velocityTracker != null) {
                velocityTracker.recycle();
                velocityTracker = null;
            }
        }
        
        return false;
    }
    
    @Override
    public boolean onSingleTapUp(MotionEvent e) {
        // If drawer is open and tap is outside drawer content, close it
        if (isDrawerOpen && drawerView != null) {
            // Check if tap is on background dim
            if (e.getY() < drawerView.getTop()) {
                closeDrawerWithAnimation();
                return true;
            }
        }
        return super.onSingleTapUp(e);
    }
    
    /**
     * Open drawer with smooth animation
     */
    private void openDrawerWithAnimation() {
        if (drawerView == null || isDrawerOpen) {
            if (listener != null) {
                listener.onDrawerOpen();
            }
            return;
        }
        
        // Make drawer visible
        drawerView.setVisibility(View.VISIBLE);
        if (backgroundDim != null) {
            backgroundDim.setVisibility(View.VISIBLE);
        }
        
        // Animate drawer sliding up
        ObjectAnimator slideUp = ObjectAnimator.ofFloat(
            drawerView, "translationY", drawerView.getHeight(), 0
        );
        slideUp.setDuration(ANIMATION_DURATION);
        slideUp.setInterpolator(new DecelerateInterpolator());
        
        // Animate background dim
        if (backgroundDim != null) {
            ObjectAnimator dimIn = ObjectAnimator.ofFloat(
                backgroundDim, "alpha", 0f, 0.7f
            );
            dimIn.setDuration(ANIMATION_DURATION);
            dimIn.start();
        }
        
        slideUp.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationStart(Animator animation) {
                isDrawerOpen = true;
            }
            
            @Override
            public void onAnimationEnd(Animator animation) {
                if (listener != null) {
                    listener.onDrawerOpen();
                }
                
                // Add subtle bounce effect
                addBounceEffect(drawerView);
            }
        });
        
        slideUp.start();
    }
    
    /**
     * Close drawer with smooth animation
     */
    private void closeDrawerWithAnimation() {
        if (drawerView == null || !isDrawerOpen) {
            return;
        }
        
        // Animate drawer sliding down
        ObjectAnimator slideDown = ObjectAnimator.ofFloat(
            drawerView, "translationY", 0, drawerView.getHeight()
        );
        slideDown.setDuration(ANIMATION_DURATION);
        slideDown.setInterpolator(new DecelerateInterpolator());
        
        // Animate background dim
        if (backgroundDim != null) {
            ObjectAnimator dimOut = ObjectAnimator.ofFloat(
                backgroundDim, "alpha", 0.7f, 0f
            );
            dimOut.setDuration(ANIMATION_DURATION);
            dimOut.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    backgroundDim.setVisibility(View.GONE);
                }
            });
            dimOut.start();
        }
        
        slideDown.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                drawerView.setVisibility(View.GONE);
                isDrawerOpen = false;
                if (listener != null) {
                    listener.onDrawerClose();
                }
            }
        });
        
        slideDown.start();
    }
    
    /**
     * Add subtle bounce effect to view
     */
    private void addBounceEffect(View view) {
        if (view == null) return;
        
        ObjectAnimator bounce = ObjectAnimator.ofFloat(
            view, "translationY", 0, -20, 0
        );
        bounce.setDuration(200);
        bounce.setInterpolator(new OvershootInterpolator(1.5f));
        bounce.start();
    }
    
    /**
     * Check if drawer is currently open
     */
    public boolean isDrawerOpen() {
        return isDrawerOpen;
    }
    
    /**
     * Manually open the drawer
     */
    public void openDrawer() {
        openDrawerWithAnimation();
    }
    
    /**
     * Manually close the drawer
     */
    public void closeDrawer() {
        closeDrawerWithAnimation();
    }
    
    /**
     * Handle touch events for drag-to-open functionality
     */
    public boolean onTouchEvent(MotionEvent event) {
        if (velocityTracker != null) {
            velocityTracker.addMovement(event);
        }
        
        switch (event.getAction()) {
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                // Check if drawer should snap open or closed
                if (isTrackingGesture && drawerView != null) {
                    float currentY = drawerView.getTranslationY();
                    float threshold = drawerView.getHeight() * 0.5f;
                    
                    if (currentY < threshold) {
                        openDrawerWithAnimation();
                    } else {
                        closeDrawerWithAnimation();
                    }
                }
                
                isTrackingGesture = false;
                if (listener != null) {
                    listener.onGestureEnd();
                }
                
                // Clean up velocity tracker
                if (velocityTracker != null) {
                    velocityTracker.recycle();
                    velocityTracker = null;
                }
                break;
        }
        
        return false;
    }
}
