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

import androidx.core.view.WindowCompat;

/**
 * UI polish helpers for flagship Apple/Samsung-grade visual fluidity:
 * - Uniform squircle icon clipping
 * - Real-time frosted glass blur on Android 12+ (API 31+)
 * - Edge-to-edge window setup
 * - Subtle tactile haptics
 */
public final class UiPolishUtils {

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
            targetView.setRenderEffect(
                    RenderEffect.createBlurEffect(blurRadiusPx, blurRadiusPx, Shader.TileMode.CLAMP)
            );
        } else {
            targetView.setAlpha(fallbackAlpha);
        }
    }

    /**
     * Enables edge-to-edge rendering so content flows smoothly behind system bars.
     */
    public static void enableEdgeToEdge(Activity activity) {
        if (activity == null) {
            return;
        }
        Window window = activity.getWindow();
        if (window != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false);
        }
    }

    /**
     * Triggers subtle micro-haptic feedback on tactile interactions.
     */
    public static void performTapHaptic(View view) {
        if (view == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
    }
}
