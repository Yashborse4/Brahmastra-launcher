package com.example.brahmastra.gesture;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PointF;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;

import androidx.core.content.ContextCompat;

/**
 * Visual feedback system for wallpaper gestures with ripple effects, edge highlights,
 * and gesture preview animations
 */
public class GestureVisualFeedback {
    
    private static final String TAG = "GestureVisualFeedback";
    
    // Animation constants
    private static final int RIPPLE_DURATION = 400;
    private static final int EDGE_HIGHLIGHT_DURATION = 300;
    private static final int GESTURE_PREVIEW_DURATION = 250;
    private static final int FADE_OUT_DURATION = 200;
    
    // Visual constants
    private static final float MAX_RIPPLE_RADIUS = 200f;
    private static final float EDGE_HIGHLIGHT_WIDTH = 8f;
    private static final int RIPPLE_ALPHA = 120;
    private static final int EDGE_ALPHA = 100;
    
    private final Context context;
    private final ViewGroup parentView;
    private RippleOverlay rippleOverlay;
    private EdgeHighlightOverlay edgeHighlightOverlay;
    private GesturePreviewOverlay gesturePreviewOverlay;
    
    // Color scheme
    private int primaryColor;
    private int accentColor;
    private int backgroundColor;
    
    public GestureVisualFeedback(Context context, ViewGroup parentView) {
        this.context = context;
        this.parentView = parentView;
        
        initializeColors();
        setupOverlays();
    }
    
    private void initializeColors() {
        // Initialize colors based on theme
        try {
            primaryColor = Color.parseColor("#2196F3"); // Blue
            accentColor = Color.parseColor("#FFC107");  // Amber
            backgroundColor = Color.parseColor("#FFFFFF");
        } catch (Exception e) {
            Log.w(TAG, "Failed to parse colors, using defaults", e);
            primaryColor = Color.BLUE;
            accentColor = Color.YELLOW;
            backgroundColor = Color.WHITE;
        }
    }
    
    private void setupOverlays() {
        // Create ripple overlay
        rippleOverlay = new RippleOverlay(context);
        FrameLayout.LayoutParams rippleParams = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        );
        parentView.addView(rippleOverlay, rippleParams);
        
        // Create edge highlight overlay
        edgeHighlightOverlay = new EdgeHighlightOverlay(context);
        FrameLayout.LayoutParams edgeParams = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        );
        parentView.addView(edgeHighlightOverlay, edgeParams);
        
        // Create gesture preview overlay
        gesturePreviewOverlay = new GesturePreviewOverlay(context);
        FrameLayout.LayoutParams previewParams = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        );
        parentView.addView(gesturePreviewOverlay, previewParams);
    }
    
    /**
     * Show ripple effect at specified location
     */
    public void showRippleEffect(PointF location, int intensity) {
        if (rippleOverlay != null) {
            rippleOverlay.showRipple(location, intensity);
        }
    }
    
    /**
     * Show edge highlight for specified zone
     */
    public void showEdgeHighlight(WallpaperGestureHandler.GestureZone zone, float intensity) {
        if (edgeHighlightOverlay != null) {
            edgeHighlightOverlay.showEdgeHighlight(zone, intensity);
        }
    }
    
    /**
     * Show gesture preview animation
     */
    public void showGesturePreview(WallpaperGestureHandler.GestureType gestureType, PointF startLocation) {
        if (gesturePreviewOverlay != null) {
            gesturePreviewOverlay.showGesturePreview(gestureType, startLocation);
        }
    }
    
    /**
     * Hide all visual feedback
     */
    public void hideAllFeedback() {
        if (rippleOverlay != null) {
            rippleOverlay.hideRipple();
        }
        if (edgeHighlightOverlay != null) {
            edgeHighlightOverlay.hideEdgeHighlight();
        }
        if (gesturePreviewOverlay != null) {
            gesturePreviewOverlay.hideGesturePreview();
        }
    }
    
    /**
     * Update colors for theme changes
     */
    public void updateColors(int primary, int accent, int background) {
        this.primaryColor = primary;
        this.accentColor = accent;
        this.backgroundColor = background;
        
        if (rippleOverlay != null) {
            rippleOverlay.updateColors(primary, accent);
        }
        if (edgeHighlightOverlay != null) {
            edgeHighlightOverlay.updateColors(primary, accent);
        }
        if (gesturePreviewOverlay != null) {
            gesturePreviewOverlay.updateColors(primary, accent);
        }
    }
    
    /**
     * Ripple overlay view for touch feedback
     */
    private class RippleOverlay extends View {
        
        private Paint ripplePaint;
        private PointF rippleCenter = new PointF();
        private float rippleRadius = 0f;
        private int rippleAlpha = 0;
        private ValueAnimator rippleAnimator;
        
        public RippleOverlay(Context context) {
            super(context);
            setupPaint();
            setVisibility(View.GONE);
        }
        
        private void setupPaint() {
            ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            ripplePaint.setStyle(Paint.Style.FILL);
            updateColors(primaryColor, accentColor);
        }
        
        public void updateColors(int primary, int accent) {
            ripplePaint.setColor(primary);
        }
        
        public void showRipple(PointF location, int intensity) {
            rippleCenter.set(location.x, location.y);
            
            // Cancel any existing animation
            if (rippleAnimator != null && rippleAnimator.isRunning()) {
                rippleAnimator.cancel();
            }
            
            setVisibility(View.VISIBLE);
            
            // Calculate max radius based on intensity
            float maxRadius = MAX_RIPPLE_RADIUS * (intensity / 100f);
            int maxAlpha = Math.min(RIPPLE_ALPHA, intensity * 2);
            
            // Create ripple animation
            rippleAnimator = ValueAnimator.ofFloat(0f, 1f);
            rippleAnimator.setDuration(RIPPLE_DURATION);
            rippleAnimator.setInterpolator(new DecelerateInterpolator());
            
            rippleAnimator.addUpdateListener(animation -> {
                float progress = (float) animation.getAnimatedValue();
                rippleRadius = maxRadius * progress;
                rippleAlpha = (int) (maxAlpha * (1f - progress * 0.8f)); // Fade out gradually
                
                // Create gradient effect
                RadialGradient gradient = new RadialGradient(
                    rippleCenter.x, rippleCenter.y, rippleRadius,
                    new int[]{Color.argb(rippleAlpha, Color.red(primaryColor), Color.green(primaryColor), Color.blue(primaryColor)),
                             Color.argb(rippleAlpha / 3, Color.red(primaryColor), Color.green(primaryColor), Color.blue(primaryColor)),
                             Color.TRANSPARENT},
                    new float[]{0f, 0.7f, 1f},
                    Shader.TileMode.CLAMP
                );
                ripplePaint.setShader(gradient);
                
                invalidate();
            });
            
            rippleAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    setVisibility(View.GONE);
                    rippleRadius = 0f;
                    rippleAlpha = 0;
                }
            });
            
            rippleAnimator.start();
        }
        
        public void hideRipple() {
            if (rippleAnimator != null && rippleAnimator.isRunning()) {
                rippleAnimator.cancel();
            }
            setVisibility(View.GONE);
        }
        
        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            
            if (rippleRadius > 0 && rippleAlpha > 0) {
                canvas.drawCircle(rippleCenter.x, rippleCenter.y, rippleRadius, ripplePaint);
            }
        }
    }
    
    /**
     * Edge highlight overlay for gesture zones
     */
    private class EdgeHighlightOverlay extends View {
        
        private Paint edgePaint;
        private WallpaperGestureHandler.GestureZone currentZone;
        private float highlightIntensity = 0f;
        private ValueAnimator highlightAnimator;
        
        public EdgeHighlightOverlay(Context context) {
            super(context);
            setupPaint();
            setVisibility(View.GONE);
        }
        
        private void setupPaint() {
            edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            edgePaint.setStyle(Paint.Style.FILL);
            updateColors(primaryColor, accentColor);
        }
        
        public void updateColors(int primary, int accent) {
            edgePaint.setColor(accent);
        }
        
        public void showEdgeHighlight(WallpaperGestureHandler.GestureZone zone, float intensity) {
            currentZone = zone;
            
            // Cancel any existing animation
            if (highlightAnimator != null && highlightAnimator.isRunning()) {
                highlightAnimator.cancel();
            }
            
            setVisibility(View.VISIBLE);
            
            // Animate highlight intensity
            highlightAnimator = ValueAnimator.ofFloat(0f, intensity, 0f);
            highlightAnimator.setDuration(EDGE_HIGHLIGHT_DURATION);
            highlightAnimator.setInterpolator(new OvershootInterpolator(1.2f));
            
            highlightAnimator.addUpdateListener(animation -> {
                highlightIntensity = (float) animation.getAnimatedValue();
                invalidate();
            });
            
            highlightAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    setVisibility(View.GONE);
                    highlightIntensity = 0f;
                }
            });
            
            highlightAnimator.start();
        }
        
        public void hideEdgeHighlight() {
            if (highlightAnimator != null && highlightAnimator.isRunning()) {
                highlightAnimator.cancel();
            }
            setVisibility(View.GONE);
        }
        
        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            
            if (currentZone == null || highlightIntensity <= 0) {
                return;
            }
            
            int alpha = (int) (EDGE_ALPHA * highlightIntensity);
            edgePaint.setAlpha(alpha);
            
            int width = getWidth();
            int height = getHeight();
            
            switch (currentZone) {
                case LEFT_EDGE:
                case LEFT_BOTTOM_CORNER:
                case LEFT_TOP_CORNER:
                    canvas.drawRect(0, 0, EDGE_HIGHLIGHT_WIDTH, height, edgePaint);
                    break;
                case RIGHT_EDGE:
                case RIGHT_BOTTOM_CORNER:
                case RIGHT_TOP_CORNER:
                    canvas.drawRect(width - EDGE_HIGHLIGHT_WIDTH, 0, width, height, edgePaint);
                    break;
                case TOP_EDGE:
                    canvas.drawRect(0, 0, width, EDGE_HIGHLIGHT_WIDTH, edgePaint);
                    break;
                case BOTTOM_EDGE:
                    canvas.drawRect(0, height - EDGE_HIGHLIGHT_WIDTH, width, height, edgePaint);
                    break;
            }
        }
    }
    
    /**
     * Gesture preview overlay for showing gesture direction
     */
    private class GesturePreviewOverlay extends View {
        
        private Paint previewPaint;
        private Paint arrowPaint;
        private PointF startPoint = new PointF();
        private PointF endPoint = new PointF();
        private float animationProgress = 0f;
        private ValueAnimator previewAnimator;
        
        public GesturePreviewOverlay(Context context) {
            super(context);
            setupPaint();
            setVisibility(View.GONE);
        }
        
        private void setupPaint() {
            previewPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            previewPaint.setStyle(Paint.Style.STROKE);
            previewPaint.setStrokeWidth(6f);
            previewPaint.setStrokeCap(Paint.Cap.ROUND);
            
            arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            arrowPaint.setStyle(Paint.Style.FILL);
            
            updateColors(primaryColor, accentColor);
        }
        
        public void updateColors(int primary, int accent) {
            previewPaint.setColor(primary);
            arrowPaint.setColor(primary);
        }
        
        public void showGesturePreview(WallpaperGestureHandler.GestureType gestureType, PointF startLocation) {
            startPoint.set(startLocation.x, startLocation.y);
            calculateEndPoint(gestureType);
            
            // Cancel any existing animation
            if (previewAnimator != null && previewAnimator.isRunning()) {
                previewAnimator.cancel();
            }
            
            setVisibility(View.VISIBLE);
            
            // Animate gesture preview
            previewAnimator = ValueAnimator.ofFloat(0f, 1f);
            previewAnimator.setDuration(GESTURE_PREVIEW_DURATION);
            previewAnimator.setInterpolator(new AccelerateInterpolator());
            
            previewAnimator.addUpdateListener(animation -> {
                animationProgress = (float) animation.getAnimatedValue();
                
                // Update alpha based on progress
                int alpha = (int) (255 * (1f - animationProgress * 0.3f));
                previewPaint.setAlpha(alpha);
                arrowPaint.setAlpha(alpha);
                
                invalidate();
            });
            
            previewAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    new Handler(Looper.getMainLooper()).postDelayed(() -> {
                        setVisibility(View.GONE);
                        animationProgress = 0f;
                    }, 100);
                }
            });
            
            previewAnimator.start();
        }
        
        private void calculateEndPoint(WallpaperGestureHandler.GestureType gestureType) {
            float distance = 120f;
            
            switch (gestureType) {
                case SWIPE_UP:
                case EDGE_SWIPE_UP:
                    endPoint.set(startPoint.x, startPoint.y - distance);
                    break;
                case SWIPE_DOWN:
                    endPoint.set(startPoint.x, startPoint.y + distance);
                    break;
                case SWIPE_LEFT:
                case EDGE_SWIPE_LEFT:
                    endPoint.set(startPoint.x - distance, startPoint.y);
                    break;
                case SWIPE_RIGHT:
                case EDGE_SWIPE_RIGHT:
                    endPoint.set(startPoint.x + distance, startPoint.y);
                    break;
                default:
                    endPoint.set(startPoint.x, startPoint.y - distance);
                    break;
            }
        }
        
        public void hideGesturePreview() {
            if (previewAnimator != null && previewAnimator.isRunning()) {
                previewAnimator.cancel();
            }
            setVisibility(View.GONE);
        }
        
        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            
            if (animationProgress <= 0) {
                return;
            }
            
            // Calculate current end point based on animation progress
            float currentEndX = startPoint.x + (endPoint.x - startPoint.x) * animationProgress;
            float currentEndY = startPoint.y + (endPoint.y - startPoint.y) * animationProgress;
            
            // Draw gesture line
            canvas.drawLine(startPoint.x, startPoint.y, currentEndX, currentEndY, previewPaint);
            
            // Draw arrow head
            if (animationProgress > 0.5f) {
                drawArrowHead(canvas, startPoint.x, startPoint.y, currentEndX, currentEndY);
            }
        }
        
        private void drawArrowHead(Canvas canvas, float startX, float startY, float endX, float endY) {
            float angle = (float) Math.atan2(endY - startY, endX - startX);
            float arrowLength = 20f;
            float arrowAngle = (float) Math.PI / 6; // 30 degrees
            
            // Calculate arrow points
            float arrowX1 = endX - arrowLength * (float) Math.cos(angle - arrowAngle);
            float arrowY1 = endY - arrowLength * (float) Math.sin(angle - arrowAngle);
            float arrowX2 = endX - arrowLength * (float) Math.cos(angle + arrowAngle);
            float arrowY2 = endY - arrowLength * (float) Math.sin(angle + arrowAngle);
            
            // Draw arrow head
            canvas.drawLine(endX, endY, arrowX1, arrowY1, arrowPaint);
            canvas.drawLine(endX, endY, arrowX2, arrowY2, arrowPaint);
        }
    }
    
    /**
     * Cleanup resources
     */
    public void cleanup() {
        if (rippleOverlay != null) {
            rippleOverlay.hideRipple();
            parentView.removeView(rippleOverlay);
        }
        if (edgeHighlightOverlay != null) {
            edgeHighlightOverlay.hideEdgeHighlight();
            parentView.removeView(edgeHighlightOverlay);
        }
        if (gesturePreviewOverlay != null) {
            gesturePreviewOverlay.hideGesturePreview();
            parentView.removeView(gesturePreviewOverlay);
        }
    }
}