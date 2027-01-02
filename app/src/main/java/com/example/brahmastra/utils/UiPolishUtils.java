package com.example.brahmastra.utils;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.WindowCompat;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import com.google.android.material.snackbar.Snackbar;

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
     * scaled by drawer expansion {@code progress} (0..1), quantized to 6dp buckets with cached
     * {@link RenderEffect} instances so {@code setRenderEffect} rebuilds infrequently for 60/120fps drag smoothness.
     */
    public static void applyDrawerBlur(@Nullable View targetView, float maxBlurRadiusDp, float progress) {
        if (targetView == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            float clampedDp = Math.max(0f, Math.min(MAX_DRAWER_BLUR_DP, maxBlurRadiusDp));
            float clampedProgress = Math.max(0f, Math.min(1f, progress));
            float effectiveDp = clampedDp * clampedProgress;
            int bucketDp = effectiveDp <= 1.0f ? 0 : Math.round(effectiveDp / 6f) * 6;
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

    // --- Material 3 Feedback Helpers (replacing legacy Toast) ---

    /**
     * Plays a subtle tactile spring pulse on the dock when an app is dropped/replaced,
     * giving clear visual confirmation without popping up a legacy Toast.
     */
    public static void playDockBounceFeedback(@Nullable View dockView) {
        if (dockView == null) {
            return;
        }
        performConfirmHaptic(dockView);
        dockView.animate().cancel();
        dockView.setScaleX(1.0f);
        dockView.setScaleY(1.0f);
        dockView.animate()
                .scaleX(1.035f)
                .scaleY(1.035f)
                .setDuration(90L)
                .withEndAction(() -> dockView.animate()
                        .scaleX(1.0f)
                        .scaleY(1.0f)
                        .setDuration(180L)
                        .start())
                .start();
    }

    public static void showMaterialSnackbar(@Nullable View rootView,
                                            @Nullable View anchorView,
                                            @NonNull CharSequence message) {
        showMaterialSnackbar(rootView, anchorView, message, false, null, null);
    }

    public static void showMaterialSnackbar(@Nullable View rootView,
                                            @Nullable View anchorView,
                                            @NonNull CharSequence message,
                                            boolean isError) {
        showMaterialSnackbar(rootView, anchorView, message, isError, null, null);
    }

    /**
     * Lightweight adaptive Material 3 feedback helper for call sites that only have a {@link Context}.
     * Uses the floating Material 3 pill Snackbar when given a live {@link Activity}, and falls back
     * safely to a standard {@link Toast} otherwise.
     */
    public static void showMaterialToast(@NonNull Context context, @NonNull CharSequence message) {
        showMaterialToast(context, message, false);
    }

    public static void showMaterialToast(@NonNull Context context, @NonNull CharSequence message, boolean isError) {
        if (context instanceof Activity) {
            Activity activity = (Activity) context;
            if (!activity.isFinishing() && !activity.isDestroyed()) {
                View content = activity.findViewById(android.R.id.content);
                if (content != null && content.isAttachedToWindow()) {
                    showMaterialSnackbar(content, null, message, isError);
                    return;
                }
            }
        }
        try {
            Toast.makeText(
                    context.getApplicationContext(),
                    message,
                    isError ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT
            ).show();
        } catch (RuntimeException ignored) {
        }
    }

    /**
     * Displays a sleek floating Material 3 pill Snackbar anchored cleanly above {@code anchorView}
     * (e.g., the transparent bottom dock) with adaptive Monet / Material 3 colors and guaranteed
     * >= 4.5:1 text contrast across both Light and Dark themes.
     */
    public static void showMaterialSnackbar(@Nullable View rootView,
                                            @Nullable View anchorView,
                                            @NonNull CharSequence message,
                                            boolean isError,
                                            @Nullable String actionLabel,
                                            @Nullable Runnable action) {
        if (rootView == null) {
            return;
        }
        try {
            Context ctx = rootView.getContext();
            if (ctx instanceof Activity) {
                Activity activity = (Activity) ctx;
                if (activity.isFinishing() || activity.isDestroyed()) {
                    return;
                }
            }

            int duration = (isError || action != null) ? Snackbar.LENGTH_LONG : Snackbar.LENGTH_SHORT;
            Snackbar snackbar = Snackbar.make(rootView, message, duration);

            if (anchorView != null && anchorView.getVisibility() == View.VISIBLE && anchorView.isAttachedToWindow()) {
                snackbar.setAnchorView(anchorView);
            } else {
                snackbar.setAnchorView((View) null);
            }

            View sbView = snackbar.getView();
            float density = rootView.getResources().getDisplayMetrics().density;
            MonetColorScheme scheme = MonetColorScheme.fromPreferences(ctx);

            int bgColor;
            int textColor;
            int actionColor;
            int strokeColor;

            if (isError) {
                int rawBg = resolveThemeColor(
                        ctx,
                        com.google.android.material.R.attr.colorErrorContainer,
                        scheme.isDark ? Color.rgb(147, 0, 10) : Color.rgb(186, 26, 26));
                bgColor = withAlpha(rawBg, 248);
                int rawText = resolveThemeColor(
                        ctx,
                        com.google.android.material.R.attr.colorOnErrorContainer,
                        Color.WHITE);
                textColor = ensureReadableText(rawText, bgColor, Color.WHITE, Color.rgb(65, 0, 2));
                int preferredAction = scheme.isDark ? Color.rgb(255, 218, 214) : Color.rgb(105, 0, 5);
                actionColor = ensureReadableText(preferredAction, bgColor, Color.WHITE, Color.rgb(65, 0, 2));
                strokeColor = withAlpha(textColor, 64);
            } else {
                int rawBg = resolveThemeColor(
                        ctx,
                        com.google.android.material.R.attr.colorSurfaceInverse,
                        scheme.isDark ? Color.rgb(228, 230, 236) : Color.rgb(44, 47, 54));
                bgColor = withAlpha(rawBg, 245);
                int rawText = resolveThemeColor(
                        ctx,
                        com.google.android.material.R.attr.colorOnSurfaceInverse,
                        scheme.isDark ? Color.rgb(26, 28, 34) : Color.rgb(244, 245, 250));
                textColor = ensureReadableText(rawText, bgColor, Color.WHITE, Color.rgb(24, 26, 32));
                int rawAction = resolveThemeColor(
                        ctx,
                        com.google.android.material.R.attr.colorPrimaryInverse,
                        scheme.isDark ? scheme.primary : scheme.primaryContainer);
                actionColor = ensureReadableText(rawAction, bgColor, Color.rgb(168, 199, 250), Color.rgb(11, 87, 208));
                strokeColor = withAlpha(textColor, scheme.isDark ? 36 : 46);
            }

            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(24f * density);
            bg.setColor(bgColor);
            bg.setStroke(Math.max(1, Math.round(density)), strokeColor);
            sbView.setBackground(bg);
            sbView.setElevation(10f * density);
            sbView.setPadding(
                    Math.round(16f * density),
                    Math.round(6f * density),
                    Math.round(16f * density),
                    Math.round(6f * density)
            );

            ViewGroup.LayoutParams rawLp = sbView.getLayoutParams();
            if (rawLp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) rawLp;
                int horiz = Math.round(18f * density);
                int bottom = Math.round(12f * density);
                mlp.setMargins(horiz, mlp.topMargin, horiz, bottom);
                sbView.setLayoutParams(mlp);
            }

            TextView textView = sbView.findViewById(com.google.android.material.R.id.snackbar_text);
            if (textView != null) {
                textView.setTextColor(textColor);
                textView.setTextSize(14f);
                textView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                textView.setMaxLines(3);
                textView.setEllipsize(TextUtils.TruncateAt.END);
            }

            if (actionLabel != null && action != null) {
                snackbar.setAction(actionLabel, v -> {
                    performTapHaptic(v);
                    action.run();
                });
                snackbar.setActionTextColor(actionColor);
                Button actionBtn = sbView.findViewById(com.google.android.material.R.id.snackbar_action);
                if (actionBtn != null) {
                    actionBtn.setAllCaps(false);
                    actionBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                }
            }

            snackbar.setAnimationMode(Snackbar.ANIMATION_MODE_FADE);
            snackbar.show();
        } catch (Exception ignored) {
            // Avoid crashing if view is detaching during teardown.
        }
    }

    private static int resolveThemeColor(@NonNull Context ctx, int attrRes, int fallback) {
        TypedValue tv = new TypedValue();
        if (ctx.getTheme() != null && ctx.getTheme().resolveAttribute(attrRes, tv, true)) {
            return tv.data;
        }
        return fallback;
    }

    private static int withAlpha(int color, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return (color & 0x00FFFFFF) | (clamped << 24);
    }

    private static int ensureReadableText(int preferred, int bg, int lightFallback, int darkFallback) {
        if (contrastRatio(preferred, bg) >= 4.5) {
            return preferred;
        }
        double lightRatio = contrastRatio(lightFallback, bg);
        double darkRatio = contrastRatio(darkFallback, bg);
        return lightRatio >= darkRatio ? lightFallback : darkFallback;
    }

    private static double contrastRatio(int fg, int bg) {
        double l1 = relativeLuminance(fg);
        double l2 = relativeLuminance(bg);
        double lighter = Math.max(l1, l2);
        double darker = Math.min(l1, l2);
        return (lighter + 0.05) / (darker + 0.05);
    }

    private static double relativeLuminance(int color) {
        double r = linearizeChannel(Color.red(color) / 255.0);
        double g = linearizeChannel(Color.green(color) / 255.0);
        double b = linearizeChannel(Color.blue(color) / 255.0);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    private static double linearizeChannel(double c) {
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
