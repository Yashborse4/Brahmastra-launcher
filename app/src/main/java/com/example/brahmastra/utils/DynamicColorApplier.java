package com.example.brahmastra.utils;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

import com.example.brahmastra.R;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;

import java.util.Locale;

/**
 * Runtime helper that paints Android & Material 3 views cleanly from a {@link MonetColorScheme},
 * with optional ARGB transition animations scaled by the user's animation speed multiplier.
 */
public final class DynamicColorApplier {

    private static final long BASE_ANIM_MS = 220L;
    private static final DecelerateInterpolator INTERPOLATOR = new DecelerateInterpolator();

    private DynamicColorApplier() {
    }

    /**
     * Animates (or sets immediately if multiplier <= 0) view background color or tint.
     */
    public static void tintBackground(@Nullable View view,
                                      int targetColor,
                                      boolean animate,
                                      float speedMultiplier) {
        if (view == null) {
            return;
        }
        cancelAnimator(view, "bg_anim");
        int fromColor = resolveCurrentBackgroundColor(view, targetColor);
        long duration = computeDuration(animate, speedMultiplier);
        if (duration <= 0L || fromColor == targetColor) {
            applyBackgroundColorImmediate(view, targetColor);
            return;
        }
        ValueAnimator animator = ValueAnimator.ofArgb(fromColor, targetColor);
        animator.setDuration(duration);
        animator.setInterpolator(INTERPOLATOR);
        animator.addUpdateListener(a -> applyBackgroundColorImmediate(view, (int) a.getAnimatedValue()));
        animator.addListener(clearTagOnFinish(view, R.id.dynamic_bg_animator, animator));
        view.setTag(R.id.dynamic_bg_animator, animator);
        animator.start();
    }

    /**
     * Animates or sets ImageView tint.
     */
    public static void tintImage(@Nullable ImageView view,
                                 int targetColor,
                                 boolean animate,
                                 float speedMultiplier) {
        if (view == null) {
            return;
        }
        cancelAnimator(view, "img_anim");
        ColorStateList current = view.getImageTintList();
        int fromColor = current != null ? current.getDefaultColor() : targetColor;
        long duration = computeDuration(animate, speedMultiplier);
        if (duration <= 0L || fromColor == targetColor) {
            view.setImageTintList(ColorStateList.valueOf(targetColor));
            return;
        }
        ValueAnimator animator = ValueAnimator.ofArgb(fromColor, targetColor);
        animator.setDuration(duration);
        animator.setInterpolator(INTERPOLATOR);
        animator.addUpdateListener(a -> view.setImageTintList(ColorStateList.valueOf((int) a.getAnimatedValue())));
        animator.addListener(clearTagOnFinish(view, R.id.dynamic_img_animator, animator));
        view.setTag(R.id.dynamic_img_animator, animator);
        animator.start();
    }

    /**
     * Animates or sets TextView text color.
     */
    public static void tintText(@Nullable TextView view,
                                int targetColor,
                                boolean animate,
                                float speedMultiplier) {
        if (view == null) {
            return;
        }
        cancelAnimator(view, "txt_anim");
        int fromColor = view.getCurrentTextColor();
        long duration = computeDuration(animate, speedMultiplier);
        if (duration <= 0L || fromColor == targetColor) {
            view.setTextColor(targetColor);
            return;
        }
        ValueAnimator animator = ValueAnimator.ofArgb(fromColor, targetColor);
        animator.setDuration(duration);
        animator.setInterpolator(INTERPOLATOR);
        animator.addUpdateListener(a -> view.setTextColor((int) a.getAnimatedValue()));
        animator.addListener(clearTagOnFinish(view, R.id.dynamic_txt_animator, animator));
        view.setTag(R.id.dynamic_txt_animator, animator);
        animator.start();
    }

    /**
     * Applies active scheme colors to a MaterialCardView fill and stroke.
     */
    public static void applyCard(@Nullable MaterialCardView card,
                                 int bgColor,
                                 int strokeColor,
                                 int strokeWidthPx) {
        if (card == null) {
            return;
        }
        card.setCardBackgroundColor(bgColor);
        card.setStrokeColor(strokeColor);
        card.setStrokeWidth(strokeWidthPx);
    }

    /**
     * Applies active scheme colors to a MaterialSwitch track and thumb.
     */
    public static void applySwitch(@Nullable MaterialSwitch sw, @NonNull MonetColorScheme scheme) {
        if (sw == null) {
            return;
        }
        int[][] states = {
                {android.R.attr.state_checked},
                {-android.R.attr.state_checked}
        };
        ColorStateList trackTint = new ColorStateList(states, new int[]{
                scheme.primary,
                scheme.surfaceContainerHighest
        });
        ColorStateList thumbTint = new ColorStateList(states, new int[]{
                scheme.onPrimary,
                scheme.outline
        });
        ColorStateList trackDecoration = new ColorStateList(states, new int[]{
                scheme.primary,
                scheme.outline
        });
        sw.setTrackTintList(trackTint);
        sw.setThumbTintList(thumbTint);
        sw.setTrackDecorationTintList(trackDecoration);
    }

    /**
     * Applies active scheme colors to a Slider active/inactive track and thumb.
     */
    public static void applySlider(@Nullable Slider slider, @NonNull MonetColorScheme scheme) {
        if (slider == null) {
            return;
        }
        ColorStateList primary = ColorStateList.valueOf(scheme.primary);
        slider.setThumbTintList(primary);
        slider.setTrackActiveTintList(primary);
        slider.setTrackInactiveTintList(ColorStateList.valueOf(scheme.surfaceContainerHighest));
        slider.setHaloTintList(ColorStateList.valueOf(withAlpha(scheme.primary, 0.16f)));
    }

    /**
     * Applies active scheme colors to a ChipGroup's checked and unchecked chips.
     */
    public static void applyChipGroup(@Nullable ChipGroup group, @NonNull MonetColorScheme scheme) {
        if (group == null) {
            return;
        }
        int[][] states = {
                {android.R.attr.state_checked},
                {-android.R.attr.state_checked}
        };
        ColorStateList bgTint = new ColorStateList(states, new int[]{
                scheme.primaryContainer,
                scheme.surfaceContainerHigh
        });
        ColorStateList textTint = new ColorStateList(states, new int[]{
                scheme.onPrimaryContainer,
                scheme.onSurfaceVariant
        });
        ColorStateList strokeTint = new ColorStateList(states, new int[]{
                scheme.primary,
                scheme.outlineVariant
        });
        ColorStateList iconTint = new ColorStateList(states, new int[]{
                scheme.onPrimaryContainer,
                scheme.onSurfaceVariant
        });
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof Chip) {
                Chip chip = (Chip) child;
                chip.setChipBackgroundColor(bgTint);
                chip.setTextColor(textTint);
                chip.setChipStrokeColor(strokeTint);
                chip.setCheckedIconTint(iconTint);
                chip.setChipIconTint(iconTint);
            }
        }
    }

    /**
     * Applies active scheme colors to a MaterialButtonToggleGroup.
     */
    public static void applyToggleGroup(@Nullable MaterialButtonToggleGroup group,
                                        @NonNull MonetColorScheme scheme) {
        if (group == null) {
            return;
        }
        int[][] states = {
                {android.R.attr.state_checked},
                {-android.R.attr.state_checked}
        };
        ColorStateList bgTint = new ColorStateList(states, new int[]{
                scheme.secondaryContainer,
                Color.TRANSPARENT
        });
        ColorStateList textTint = new ColorStateList(states, new int[]{
                scheme.onSecondaryContainer,
                scheme.onSurfaceVariant
        });
        ColorStateList strokeTint = ColorStateList.valueOf(scheme.outlineVariant);
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof MaterialButton) {
                MaterialButton btn = (MaterialButton) child;
                btn.setBackgroundTintList(bgTint);
                btn.setTextColor(textTint);
                btn.setIconTint(textTint);
                btn.setStrokeColor(strokeTint);
            }
        }
    }

    /**
     * Applies active scheme colors to a MaterialToolbar background, title, subtitle, and nav icon.
     */
    public static void applyToolbar(@Nullable MaterialToolbar toolbar, @NonNull MonetColorScheme scheme) {
        if (toolbar == null) {
            return;
        }
        toolbar.setBackgroundColor(scheme.surface);
        toolbar.setTitleTextColor(scheme.onSurface);
        toolbar.setSubtitleTextColor(scheme.onSurfaceVariant);
        toolbar.setNavigationIconTint(scheme.onSurface);
    }

    /**
     * Builds a subtle wallpaper-tinted scrim color blended from scheme.surface & scheme.primaryContainer.
     */
    public static int buildAdaptiveWallpaperScrim(@NonNull MonetColorScheme scheme,
                                                  boolean isLightWallpaper,
                                                  @NonNull String contrastId) {
        int base = MonetColorScheme.blendArgb(scheme.surface, scheme.primaryContainer, 0.20f);
        float alpha;
        if (MonetColorScheme.CONTRAST_HIGH.equals(contrastId)) {
            alpha = scheme.isDark ? 0.40f : 0.30f;
        } else if (MonetColorScheme.CONTRAST_MEDIUM.equals(contrastId)) {
            alpha = scheme.isDark ? 0.28f : 0.20f;
        } else {
            alpha = isLightWallpaper
                    ? (scheme.isDark ? 0.24f : 0.14f)
                    : (scheme.isDark ? 0.16f : 0.10f);
        }
        return withAlpha(base, alpha);
    }

    /**
     * Formats an ARGB integer as uppercase "#RRGGBB".
     */
    @NonNull
    public static String toHexString(int argbColor) {
        return String.format(Locale.US, "#%06X", argbColor & 0xFFFFFF);
    }

    public static int withAlpha(int color, float alphaRatio) {
        int alpha = Math.max(0, Math.min(255, Math.round(alphaRatio * 255f)));
        return (alpha << 24) | (color & 0xFFFFFF);
    }

    private static long computeDuration(boolean animate, float speedMultiplier) {
        if (!animate || speedMultiplier <= 0f) {
            return 0L;
        }
        return Math.max(60L, Math.round(BASE_ANIM_MS * speedMultiplier));
    }

    private static int resolveCurrentBackgroundColor(@NonNull View view, int fallback) {
        ColorStateList tint = ViewCompat.getBackgroundTintList(view);
        if (tint != null) {
            return tint.getDefaultColor();
        }
        Drawable bg = view.getBackground();
        if (bg instanceof ColorDrawable) {
            return ((ColorDrawable) bg).getColor();
        }
        if (bg instanceof GradientDrawable) {
            ColorStateList solid = ((GradientDrawable) bg).getColor();
            if (solid != null) {
                return solid.getDefaultColor();
            }
        }
        return fallback;
    }

    private static void applyBackgroundColorImmediate(@NonNull View view, int color) {
        Drawable bg = view.getBackground();
        if (bg instanceof ColorDrawable) {
            view.setBackgroundColor(color);
        } else if (bg instanceof GradientDrawable) {
            Drawable mutated = bg.mutate();
            if (mutated instanceof GradientDrawable) {
                ((GradientDrawable) mutated).setColor(color);
            }
        } else {
            ViewCompat.setBackgroundTintList(view, ColorStateList.valueOf(color));
        }
    }

    private static void cancelAnimator(@NonNull View view, @NonNull String kind) {
        int tagId;
        switch (kind) {
            case "img_anim":
                tagId = R.id.dynamic_img_animator;
                break;
            case "txt_anim":
                tagId = R.id.dynamic_txt_animator;
                break;
            case "bg_anim":
            default:
                tagId = R.id.dynamic_bg_animator;
                break;
        }
        Object existing = view.getTag(tagId);
        if (existing instanceof ValueAnimator) {
            ((ValueAnimator) existing).cancel();
        }
        view.setTag(tagId, null);
    }

    @NonNull
    private static AnimatorListenerAdapter clearTagOnFinish(@NonNull View view,
                                                             int tagId,
                                                             @NonNull ValueAnimator animator) {
        return new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (view.getTag(tagId) == animator) {
                    view.setTag(tagId, null);
                }
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                if (view.getTag(tagId) == animator) {
                    view.setTag(tagId, null);
                }
            }
        };
    }
}
