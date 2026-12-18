package com.example.brahmastra.utils;

import android.content.Context;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * Enhanced gesture detector that provides comprehensive gesture handling
 * including swipes, long presses, and custom interactions
 */
public class EnhancedGestureDetector {

    private static final String TAG = "EnhancedGestureDetector";
    
    // Swipe thresholds
    private static final int SWIPE_THRESHOLD = 100;
    private static final int SWIPE_VELOCITY_THRESHOLD = 100;
    private static final int LONG_PRESS_TIMEOUT = 500;
    
    private GestureDetector gestureDetector;
    private Context context;
    private EnhancedGestureListener enhancedListener;
    private View targetView;
    
    // Touch tracking
    private float downX, downY;
    private long downTime;
    private boolean isLongPressing = false;

    public interface EnhancedGestureListener {
        void onSwipeLeft(float velocity);
        void onSwipeRight(float velocity);
        void onSwipeUp(float velocity);
        void onSwipeDown(float velocity);
        void onLongPress(float x, float y);
        void onDoubleTap(float x, float y);
        void onSingleTap(float x, float y);
        void onPinchStart(float scale);
        void onPinchScale(float scale);
        void onPinchEnd();
        void onRotationStart(float rotation);
        void onRotation(float rotation);
        void onRotationEnd();
    }

    public static abstract class SimpleEnhancedGestureListener implements EnhancedGestureListener {
        @Override
        public void onSwipeLeft(float velocity) {}
        @Override
        public void onSwipeRight(float velocity) {}
        @Override
        public void onSwipeUp(float velocity) {}
        @Override
        public void onSwipeDown(float velocity) {}
        @Override
        public void onLongPress(float x, float y) {}
        @Override
        public void onDoubleTap(float x, float y) {}
        @Override
        public void onSingleTap(float x, float y) {}
        @Override
        public void onPinchStart(float scale) {}
        @Override
        public void onPinchScale(float scale) {}
        @Override
        public void onPinchEnd() {}
        @Override
        public void onRotationStart(float rotation) {}
        @Override
        public void onRotation(float rotation) {}
        @Override
        public void onRotationEnd() {}
    }

    public EnhancedGestureDetector(Context context, View targetView, EnhancedGestureListener listener) {
        this.context = context;
        this.targetView = targetView;
        this.enhancedListener = listener;
        
        setupGestureDetector();
        setupTouchListener();
    }

    private void setupGestureDetector() {
        GestureDetector.SimpleOnGestureListener gestureListener = new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                downX = e.getX();
                downY = e.getY();
                downTime = System.currentTimeMillis();
                isLongPressing = false;
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                enhancedListener.onSingleTap(e.getX(), e.getY());
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                enhancedListener.onDoubleTap(e.getX(), e.getY());
                // Provide haptic feedback for double tap
                targetView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                isLongPressing = true;
                enhancedListener.onLongPress(e.getX(), e.getY());
                // Provide haptic feedback for long press
                targetView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                if (e1 == null || e2 == null) return false;
                
                float diffX = e2.getX() - e1.getX();
                float diffY = e2.getY() - e1.getY();
                
                if (Math.abs(diffX) > Math.abs(diffY)) {
                    // Horizontal swipe
                    if (Math.abs(diffX) > SWIPE_THRESHOLD && Math.abs(velocityX) > SWIPE_VELOCITY_THRESHOLD) {
                        if (diffX > 0) {
                            enhancedListener.onSwipeRight(velocityX);
                        } else {
                            enhancedListener.onSwipeLeft(velocityX);
                        }
                        return true;
                    }
                } else {
                    // Vertical swipe
                    if (Math.abs(diffY) > SWIPE_THRESHOLD && Math.abs(velocityY) > SWIPE_VELOCITY_THRESHOLD) {
                        if (diffY > 0) {
                            enhancedListener.onSwipeDown(velocityY);
                        } else {
                            enhancedListener.onSwipeUp(velocityY);
                        }
                        return true;
                    }
                }
                return false;
            }
        };
        
        gestureDetector = new GestureDetector(context, gestureListener);
    }

    private void setupTouchListener() {
        targetView.setOnTouchListener(new View.OnTouchListener() {
            private EnhancedScaleGestureDetector scaleDetector = new EnhancedScaleGestureDetector();
            private RotationGestureDetector rotationDetector = new RotationGestureDetector();
            
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                boolean handled = false;
                
                // Handle multi-touch gestures
                if (event.getPointerCount() > 1) {
                    handled |= scaleDetector.onTouchEvent(event);
                    handled |= rotationDetector.onTouchEvent(event);
                }
                
                // Handle single-touch gestures
                handled |= gestureDetector.onTouchEvent(event);
                
                // Custom long press detection for better control
                if (event.getAction() == MotionEvent.ACTION_UP) {
                    long pressDuration = System.currentTimeMillis() - downTime;
                    if (pressDuration >= LONG_PRESS_TIMEOUT && !isLongPressing) {
                        enhancedListener.onLongPress(event.getX(), event.getY());
                        targetView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    }
                }
                
                return handled;
            }
        });
    }

    /**
     * Custom scale gesture detector for pinch-to-zoom
     * FIX: Renamed from ScaleGestureDetector to avoid collision with android.view.ScaleGestureDetector
     */
    private class EnhancedScaleGestureDetector {
        private float initialSpan;
        private boolean isScaling = false;

        public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_POINTER_DOWN:
                    if (event.getPointerCount() == 2) {
                        initialSpan = getSpan(event);
                        isScaling = true;
                        enhancedListener.onPinchStart(1.0f);
                        return true;
                    }
                    break;
                    
                case MotionEvent.ACTION_MOVE:
                    if (isScaling && event.getPointerCount() == 2) {
                        float currentSpan = getSpan(event);
                        float scale = currentSpan / initialSpan;
                        enhancedListener.onPinchScale(scale);
                        return true;
                    }
                    break;
                    
                case MotionEvent.ACTION_POINTER_UP:
                case MotionEvent.ACTION_UP:
                    if (isScaling) {
                        isScaling = false;
                        enhancedListener.onPinchEnd();
                        return true;
                    }
                    break;
            }
            return false;
        }

        private float getSpan(MotionEvent event) {
            if (event.getPointerCount() < 2) return 0;
            
            float x = event.getX(0) - event.getX(1);
            float y = event.getY(0) - event.getY(1);
            return (float) Math.sqrt(x * x + y * y);
        }
    }

    /**
     * Custom rotation gesture detector
     */
    private class RotationGestureDetector {
        private float initialAngle;
        private boolean isRotating = false;

        public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_POINTER_DOWN:
                    if (event.getPointerCount() == 2) {
                        initialAngle = getAngle(event);
                        isRotating = true;
                        enhancedListener.onRotationStart(0f);
                        return true;
                    }
                    break;
                    
                case MotionEvent.ACTION_MOVE:
                    if (isRotating && event.getPointerCount() == 2) {
                        float currentAngle = getAngle(event);
                        float rotation = currentAngle - initialAngle;
                        enhancedListener.onRotation(rotation);
                        return true;
                    }
                    break;
                    
                case MotionEvent.ACTION_POINTER_UP:
                case MotionEvent.ACTION_UP:
                    if (isRotating) {
                        isRotating = false;
                        enhancedListener.onRotationEnd();
                        return true;
                    }
                    break;
            }
            return false;
        }

        private float getAngle(MotionEvent event) {
            if (event.getPointerCount() < 2) return 0;
            
            float deltaX = event.getX(1) - event.getX(0);
            float deltaY = event.getY(1) - event.getY(0);
            return (float) Math.toDegrees(Math.atan2(deltaY, deltaX));
        }
    }

    /**
     * Factory method for creating app drawer specific gestures
     */
    public static EnhancedGestureDetector createForAppDrawer(Context context, View view, 
                                                           AppDrawerGestureListener listener) {
        return new EnhancedGestureDetector(context, view, new SimpleEnhancedGestureListener() {
            @Override
            public void onSwipeLeft(float velocity) {
                listener.onSwipeToNextPage(velocity);
            }

            @Override
            public void onSwipeRight(float velocity) {
                listener.onSwipeToPreviousPage(velocity);
            }

            @Override
            public void onSwipeUp(float velocity) {
                listener.onSwipeToSearch(velocity);
            }

            @Override
            public void onSwipeDown(float velocity) {
                listener.onSwipeToClose(velocity);
            }

            @Override
            public void onLongPress(float x, float y) {
                listener.onAppLongPress(x, y);
            }

            @Override
            public void onDoubleTap(float x, float y) {
                listener.onAppDoubleTap(x, y);
            }

            @Override
            public void onPinchScale(float scale) {
                listener.onZoomScale(scale);
            }
        });
    }

    public interface AppDrawerGestureListener {
        void onSwipeToNextPage(float velocity);
        void onSwipeToPreviousPage(float velocity);
        void onSwipeToSearch(float velocity);
        void onSwipeToClose(float velocity);
        void onAppLongPress(float x, float y);
        void onAppDoubleTap(float x, float y);
        void onZoomScale(float scale);
    }

    /**
     * Factory method for creating navigation specific gestures
     */
    public static EnhancedGestureDetector createForNavigation(Context context, View view, 
                                                            NavigationGestureListener listener) {
        return new EnhancedGestureDetector(context, view, new SimpleEnhancedGestureListener() {
            @Override
            public void onSwipeLeft(float velocity) {
                listener.onNavigateForward();
            }

            @Override
            public void onSwipeRight(float velocity) {
                listener.onNavigateBack();
            }

            @Override
            public void onSwipeUp(float velocity) {
                listener.onShowMenu();
            }

            @Override
            public void onSwipeDown(float velocity) {
                listener.onHideMenu();
            }

            @Override
            public void onLongPress(float x, float y) {
                listener.onShowContextMenu(x, y);
            }
        });
    }

    public interface NavigationGestureListener {
        void onNavigateForward();
        void onNavigateBack();
        void onShowMenu();
        void onHideMenu();
        void onShowContextMenu(float x, float y);
    }

    /**
     * Enable or disable gesture detection
     */
    public void setEnabled(boolean enabled) {
        if (enabled) {
            setupTouchListener();
        } else {
            targetView.setOnTouchListener(null);
        }
    }

    /**
     * Update sensitivity settings
     */
    public void updateSensitivity(int swipeThreshold, int velocityThreshold) {
        // These would be instance variables if we wanted runtime adjustment
        // For now, they're constants at the class level
    }
}
