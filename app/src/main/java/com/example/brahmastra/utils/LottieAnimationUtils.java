package com.example.brahmastra.utils;

import android.content.Context;
import android.content.res.AssetManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import com.airbnb.lottie.LottieAnimationView;
import com.airbnb.lottie.LottieDrawable;

import java.io.IOException;

/**
 * Utility class for managing Lottie animations throughout the application
 */
public class LottieAnimationUtils {

    private static final String TAG = "LottieAnimationUtils";

    // Animation file names (to be placed in assets/lottie/ folder)
    public static final String LOADING_ANIMATION = "lottie/loading_dots.json";
    public static final String APP_LAUNCH_ANIMATION = "lottie/app_launch.json";
    public static final String BUTTON_PRESS_ANIMATION = "lottie/button_press.json";
    public static final String SWIPE_INDICATOR_ANIMATION = "lottie/swipe_indicator.json";
    public static final String SUCCESS_ANIMATION = "lottie/success_checkmark.json";
    public static final String ERROR_ANIMATION = "lottie/error_shake.json";
    public static final String ICON_GLOW_ANIMATION = "lottie/icon_glow.json";
    public static final String PAGE_TRANSITION_ANIMATION = "lottie/page_transition.json";

    /**
     * Creates a Lottie animation view for loading states
     */
    public static LottieAnimationView createLoadingAnimation(Context context) {
        // FIX: Check if asset exists before attempting to load
        if (!assetExists(context, LOADING_ANIMATION)) {
            android.util.Log.w(TAG, "Loading animation asset not found: " + LOADING_ANIMATION);
            return null;
        }
        
        try {
            LottieAnimationView animationView = new LottieAnimationView(context);
            animationView.setAnimation(LOADING_ANIMATION);
            animationView.setRepeatCount(LottieDrawable.INFINITE);
            animationView.setRepeatMode(LottieDrawable.RESTART);
            return animationView;
        } catch (Exception e) {
            // Return null if animation asset is missing - caller should handle gracefully
            android.util.Log.w(TAG, "Failed to create loading animation: " + e.getMessage());
            return null;
        }
    }

    /**
     * Creates a Lottie animation view for app launch effects
     */
    public static LottieAnimationView createAppLaunchAnimation(Context context) {
        LottieAnimationView animationView = new LottieAnimationView(context);
        animationView.setAnimation(APP_LAUNCH_ANIMATION);
        animationView.setRepeatCount(0); // Play once
        return animationView;
    }

    /**
     * Creates a button press animation with custom scale
     */
    public static LottieAnimationView createButtonPressAnimation(Context context, float scale) {
        LottieAnimationView animationView = new LottieAnimationView(context);
        animationView.setAnimation(BUTTON_PRESS_ANIMATION);
        animationView.setScaleX(scale);
        animationView.setScaleY(scale);
        animationView.setRepeatCount(0);
        return animationView;
    }

    /**
     * Creates a swipe indicator animation
     */
    public static LottieAnimationView createSwipeIndicator(Context context) {
        LottieAnimationView animationView = new LottieAnimationView(context);
        animationView.setAnimation(SWIPE_INDICATOR_ANIMATION);
        animationView.setRepeatCount(LottieDrawable.INFINITE);
        animationView.setRepeatMode(LottieDrawable.RESTART);
        return animationView;
    }

    /**
     * Creates success feedback animation
     */
    public static LottieAnimationView createSuccessAnimation(Context context) {
        LottieAnimationView animationView = new LottieAnimationView(context);
        animationView.setAnimation(SUCCESS_ANIMATION);
        animationView.setRepeatCount(0);
        return animationView;
    }

    /**
     * Creates error feedback animation
     */
    public static LottieAnimationView createErrorAnimation(Context context) {
        LottieAnimationView animationView = new LottieAnimationView(context);
        animationView.setAnimation(ERROR_ANIMATION);
        animationView.setRepeatCount(2);
        return animationView;
    }

    /**
     * Creates icon glow effect animation
     */
    public static LottieAnimationView createIconGlowAnimation(Context context) {
        LottieAnimationView animationView = new LottieAnimationView(context);
        animationView.setAnimation(ICON_GLOW_ANIMATION);
        animationView.setRepeatCount(LottieDrawable.INFINITE);
        animationView.setRepeatMode(LottieDrawable.REVERSE);
        return animationView;
    }

    /**
     * Adds a Lottie overlay animation to a ViewGroup
     */
    public static void addOverlayAnimation(ViewGroup parent, LottieAnimationView animationView) {
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        animationView.setLayoutParams(layoutParams);
        parent.addView(animationView);
    }

    /**
     * Removes overlay animation from parent
     */
    public static void removeOverlayAnimation(ViewGroup parent, LottieAnimationView animationView) {
        if (animationView != null && animationView.getParent() == parent) {
            animationView.cancelAnimation();
            parent.removeView(animationView);
        }
    }

    /**
     * Plays a one-time animation with completion callback
     */
    public static void playOneTimeAnimation(LottieAnimationView animationView, Runnable onComplete) {
        animationView.addAnimatorUpdateListener(animation -> {
            if (animation.getAnimatedFraction() == 1.0f) {
                if (onComplete != null) {
                    onComplete.run();
                }
                animationView.removeAllUpdateListeners();
            }
        });
        animationView.playAnimation();
    }

    /**
     * Plays animation with custom speed
     */
    public static void playAnimationWithSpeed(LottieAnimationView animationView, float speed) {
        animationView.setSpeed(speed);
        animationView.playAnimation();
    }

    /**
     * Creates a page transition animation overlay
     */
    public static LottieAnimationView createPageTransitionAnimation(Context context, ViewGroup container) {
        try {
            LottieAnimationView animationView = new LottieAnimationView(context);
            animationView.setAnimation(PAGE_TRANSITION_ANIMATION);
            animationView.setRepeatCount(0);
            
            FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            );
            animationView.setLayoutParams(layoutParams);
            
            if (container instanceof FrameLayout) {
                container.addView(animationView);
            }
            
            return animationView;
        } catch (Exception e) {
            android.util.Log.w(TAG, "Failed to create page transition animation: " + e.getMessage());
            // Return null if animation asset is missing - caller should handle gracefully
            return null;
        }
    }

    /**
     * Checks if an asset exists in the assets folder
     */
    private static boolean assetExists(Context context, String assetPath) {
        AssetManager assetManager = context.getAssets();
        try {
            String[] files = assetManager.list(assetPath.substring(0, assetPath.lastIndexOf('/')));
            if (files != null) {
                String fileName = assetPath.substring(assetPath.lastIndexOf('/') + 1);
                for (String file : files) {
                    if (file.equals(fileName)) {
                        return true;
                    }
                }
            }
        } catch (IOException e) {
            android.util.Log.w(TAG, "Error checking asset existence: " + e.getMessage());
        }
        return false;
    }
    
    /**
     * Animates view entrance with Lottie backdrop
     */
    public static void animateViewEntranceWithLottie(View view, Context context, String animationAsset) {
        // FIX: Check if asset exists before attempting to load
        if (!assetExists(context, animationAsset)) {
            android.util.Log.w(TAG, "Animation asset not found: " + animationAsset);
            return;
        }
        
        LottieAnimationView backdropAnimation = new LottieAnimationView(context);
        backdropAnimation.setAnimation(animationAsset);
        backdropAnimation.setRepeatCount(0);
        
        // Position backdrop behind the view
        if (view.getParent() instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) view.getParent();
            FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(
                    view.getWidth(), view.getHeight()
            );
            layoutParams.leftMargin = (int) view.getX();
            layoutParams.topMargin = (int) view.getY();
            backdropAnimation.setLayoutParams(layoutParams);
            
            parent.addView(backdropAnimation, 0); // Add behind the view
            backdropAnimation.playAnimation();
            
            // Remove backdrop after animation completes
            backdropAnimation.addAnimatorUpdateListener(animation -> {
                if (animation.getAnimatedFraction() == 1.0f) {
                    parent.removeView(backdropAnimation);
                    backdropAnimation.removeAllUpdateListeners();
                }
            });
        }
        
        // Animate the view itself
        view.setAlpha(0f);
        view.setScaleX(0.5f);
        view.setScaleY(0.5f);
        
        view.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(600)
                .setStartDelay(200)
                .start();
    }

    /**
     * Creates a morphing icon animation between two states
     */
    public static void createMorphingIconAnimation(Context context, View targetView, 
                                                 String fromIcon, String toIcon, 
                                                 boolean isExpanded, Runnable onComplete) {
        LottieAnimationView morphAnimation = new LottieAnimationView(context);
        
        // Choose animation based on state
        String animationAsset = isExpanded ? toIcon : fromIcon;
        morphAnimation.setAnimation(animationAsset);
        morphAnimation.setRepeatCount(0);
        
        // Position over target view
        if (targetView.getParent() instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) targetView.getParent();
            FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(
                    targetView.getWidth(), targetView.getHeight()
            );
            layoutParams.leftMargin = (int) targetView.getX();
            layoutParams.topMargin = (int) targetView.getY();
            morphAnimation.setLayoutParams(layoutParams);
            
            parent.addView(morphAnimation);
            targetView.setVisibility(View.INVISIBLE); // Hide original while animating
            
            morphAnimation.addAnimatorUpdateListener(animation -> {
                if (animation.getAnimatedFraction() == 1.0f) {
                    targetView.setVisibility(View.VISIBLE); // Show original
                    parent.removeView(morphAnimation);
                    morphAnimation.removeAllUpdateListeners();
                    if (onComplete != null) {
                        onComplete.run();
                    }
                }
            });
            
            morphAnimation.playAnimation();
        }
    }

    /**
     * Creates a floating action button style animation
     */
    public static void animateFABStyle(Context context, View fabView, boolean show) {
        if (show) {
            fabView.setVisibility(View.VISIBLE);
            fabView.setScaleX(0f);
            fabView.setScaleY(0f);
            fabView.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(300)
                    .setStartDelay(100)
                    .start();
        } else {
            fabView.animate()
                    .scaleX(0f)
                    .scaleY(0f)
                    .setDuration(200)
                    .withEndAction(() -> fabView.setVisibility(View.GONE))
                    .start();
        }
    }
}
