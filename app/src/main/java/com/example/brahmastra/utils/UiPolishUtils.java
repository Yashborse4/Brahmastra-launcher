package com.example.brahmastra.utils;

import android.app.Activity;
import android.graphics.Outline;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;

import androidx.annotation.Nullable;
import androidx.core.view.WindowCompat;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Material 3 UI polish helpers for Brahmastra Launcher:
 * - Uniform squircle / shape clipping
 * - Configurable real-time RenderEffect blur (0..32dp) on Android 12+ with API 29-30 fallback
 * - Edge-to-edge window setup
 * - M3 tactile haptic helpers
 * - Predictive back drawer progress transforms
 */
public final class UiPolishUtils {

    public static final float MAX_DRAWER_BLUR_DP = 32f;
    private static final float PREDICTIVE_BACK_MIN_SCALE = 0.94f;
    private static final float PREDICTIVE_BACK_MAX_TRANSLATION_DP = 48f;

    private UiPolishUtils() {
    }

    /**
     * Clips a view (such as an icon container) to a smooth squircle/rounded-square shape.
     */
    public static void applySquircleClip(View view, float cornerRadiusDp) {
        if (view == null) {
            return;
        }
        final float radiusPx = cornerRadiusDp * view.getResources().getDisplayMetrics().density;
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radiusPx);
            }
        });
        view.setClipToOutline(true);
    }

    /**
     * Applies real-time RenderEffect blur on Android 12+ (API 31+) and falls back to
     * translucent alpha on older versions.
     */
    public static void applyFrostedGlass(View targetView, float blurRadiusPx, float fallbackAlpha) {
        if (targetView == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (blurRadiusPx <= 0.01f) {
                targetView.setRenderEffect(null);
            } else {
                float clampedPx = Math.max(0.5f, blurRadiusPx);
                targetView.setRenderEffect(
                        RenderEffect.createBlurEffect(clampedPx, clampedPx, Shader.TileMode.CLAMP)
                );
            }
        } else {
            targetView.setAlpha(fallbackAlpha);
        }
    }

    private static final Map<Integer, RenderEffect> BLUR_CACHE = new HashMap<>();
    private static final WeakHashMap<View, Integer> LAST_BLUR_BUCKET = new WeakHashMap<>();

    /**
     * Applies configurable RenderEffect blur (0..32dp from {@link LauncherPreferences#getDrawerBlurRadius()})
     * scaled by drawer expansion {@code progress} (0..1), quantized to 2dp buckets with cached
     * {@link RenderEffect} instances so {@code setRenderEffect} only runs when the bucket changes.
     */
    public static void applyDrawerBlur(@Nullable View targetView, float maxBlurRadiusDp, float progress) {
        if (targetView == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            float clampedDp = Math.max(0f, Math.min(MAX_DRAWER_BLUR_DP, maxBlurRadiusDp));
            float clampedProgress = Math.max(0f, Math.min(1f, progress));
            float effectiveDp = clampedDp * clampedProgress;
            int bucketDp = effectiveDp <= 0.5f ? 0 : Math.round(effectiveDp / 2f) * 2;
            Integer lastBucket = LAST_BLUR_BUCKET.get(targetView);
            if (lastBucket != null && lastBucket == bucketDp) {
                return;
            }
            LAST_BLUR_BUCKET.put(targetView, bucketDp);
            if (bucketDp <= 0) {
                targetView.setRenderEffect(null);
            } else {
                RenderEffect cached = BLUR_CACHE.get(bucketDp);
                if (cached == null) {
                    float density = targetView.getResources().getDisplayMetrics().density;
                    float radiusPx = Math.max(0.5f, bucketDp * density);
                    cached = RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP);
                    BLUR_CACHE.put(bucketDp, cached);
                }
                targetView.setRenderEffect(cached);
            }
        }
    }

    /**
     * Convenience overload reading {@link LauncherPreferences#getDrawerBlurRadius()} directly.
     */
    public static void applyDrawerBlurFromPrefs(@Nullable View targetView, float progress) {
        if (targetView == null) {
            return;
        }
        float blurDp = LauncherPreferences.getInstance(targetView.getContext()).getDrawerBlurRadius();
        applyDrawerBlur(targetView, blurDp, progress);
    }

    /**
     * Clears any RenderEffect blur on API 31+ safely.
     */
    public static void clearBlur(@Nullable View targetView) {
        if (targetView != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Integer lastBucket = LAST_BLUR_BUCKET.get(targetView);
            if (lastBucket == null || lastBucket != 0) {
                LAST_BLUR_BUCKET.put(targetView, 0);
                targetView.setRenderEffect(null);
            }
        }
    }

    /**
     * Enables edge-to-edge rendering so content flows smoothly behind system bars
     * and display cutouts (punch-hole cameras / notches) with no black strip.
     */
    public static void enableEdgeToEdge(Activity activity) {
        if (activity == null) {
            return;
        }
        Window window = activity.getWindow();
        if (window != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false);
            applyShortEdgesCutoutMode(window);
        }
    }

    /**
     * Ensures the window extends into short-edge display cutout areas (API 28+)
     * so punch-hole cameras never trigger a black letterbox strip.
     */
    public static void applyShortEdgesCutoutMode(@Nullable Window window) {
        if (window == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return;
        }
        WindowManager.LayoutParams lp = window.getAttributes();
        if (lp != null && lp.layoutInDisplayCutoutMode
                != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES) {
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(lp);
        }
    }

    /**
     * Applies predictive back swipe progress transform to an open drawer:
     * {@code scaleX/Y: 1.0 -> 0.94}, {@code translationY: 0 -> 48dp}.
     */
    public static void applyPredictiveBackTransform(@Nullable View drawerView, float progress) {
        if (drawerView == null) {
            return;
        }
        float clamped = Math.max(0f, Math.min(1f, progress));
        float scale = 1.0f - ((1.0f - PREDICTIVE_BACK_MIN_SCALE) * clamped);
        float density = drawerView.getResources().getDisplayMetrics().density;
        float translationY = PREDICTIVE_BACK_MAX_TRANSLATION_DP * density * clamped;

        drawerView.setPivotX(drawerView.getWidth() * 0.5f);
        drawerView.setPivotY(drawerView.getHeight() * 0.25f);
        drawerView.setScaleX(scale);
        drawerView.setScaleY(scale);
        drawerView.setTranslationY(translationY);
    }

    /**
     * Resets predictive back transform on cancel or completion.
     */
    public static void resetPredictiveBackTransform(@Nullable View drawerView, boolean animate) {
        if (drawerView == null) {
            return;
        }
        float speed = LauncherPreferences.getInstance(drawerView.getContext()).getAnimationSpeedMultiplier();
        if (!animate || speed <= 0.01f) {
            drawerView.setScaleX(1.0f);
            drawerView.setScaleY(1.0f);
            drawerView.setTranslationY(0f);
            return;
        }
        SpringForce resetForce = new SpringForce(1.0f)
                .setStiffness(AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_STIFFNESS)
                .setDampingRatio(0.85f);
        SpringAnimation sx = new SpringAnimation(drawerView, DynamicAnimation.SCALE_X, 1.0f);
        sx.setSpring(resetForce);
        sx.start();

        SpringAnimation sy = new SpringAnimation(drawerView, DynamicAnimation.SCALE_Y, 1.0f);
        sy.setSpring(new SpringForce(1.0f)
                .setStiffness(AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_STIFFNESS)
                .setDampingRatio(0.85f));
        sy.start();

        SpringAnimation ty = new SpringAnimation(drawerView, DynamicAnimation.TRANSLATION_Y, 0f);
        ty.setSpring(new SpringForce(0f)
                .setStiffness(AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_STIFFNESS)
                .setDampingRatio(0.85f));
        ty.start();
    }

    // --- Material 3 Haptic Feedback Helpers ---

    /**
     * Triggers subtle micro-haptic feedback on tactile interactions.
     */
    public static void performTapHaptic(View view) {
        performConfirmHaptic(view);
    }

    public static void performKeyboardTapHaptic(@Nullable View view) {
        if (view == null || !view.isHapticFeedbackEnabled()) {
            return;
        }
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    }

    public static void performLongPressHaptic(@Nullable View view) {
        if (view == null || !view.isHapticFeedbackEnabled()) {
            return;
        }
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
    }

    public static void performClockTickHaptic(@Nullable View view) {
        if (view == null || !view.isHapticFeedbackEnabled()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
    }

    public static void performConfirmHaptic(@Nullable View view) {
        if (view == null || !view.isHapticFeedbackEnabled()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
    }

    public static void performGestureStartHaptic(@Nullable View view) {
        if (view == null || !view.isHapticFeedbackEnabled()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.GESTURE_START);
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
    }

    public static void performGestureEndHaptic(@Nullable View view) {
        if (view == null || !view.isHapticFeedbackEnabled()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.GESTURE_END);
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
    }
}
