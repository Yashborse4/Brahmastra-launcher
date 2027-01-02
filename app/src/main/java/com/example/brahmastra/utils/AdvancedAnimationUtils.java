package com.example.brahmastra.utils;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ArgbEvaluator;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.AnticipateOvershootInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import com.example.brahmastra.R;

public class AdvancedAnimationUtils {

    // Enhanced animation constants
    public static final int DURATION_ULTRA_FAST = 100;
    public static final int DURATION_FAST = 200;
    public static final int DURATION_NORMAL = 300;
    public static final int DURATION_SLOW = 500;
    public static final int DURATION_THEME_TRANSITION = 800;

    // Spring animation constants
    public static final float SPRING_STIFFNESS_ULTRA_HIGH = 1000f;
    public static final float SPRING_STIFFNESS_HIGH = 800f;
    public static final float SPRING_STIFFNESS_MEDIUM = 400f;
    public static final float SPRING_STIFFNESS_LOW = 200f;

    public static final float SPRING_DAMPING_ULTRA_HIGH = 1.0f;
    public static final float SPRING_DAMPING_HIGH = 0.8f;
    public static final float SPRING_DAMPING_MEDIUM = 0.6f;
    public static final float SPRING_DAMPING_LOW = 0.4f;

    // Pixel Expressive Spatial Springs (scale, translation, elevation)
    public static final float PIXEL_PRESS_SCALE = 0.92f;
    public static final float PIXEL_SPATIAL_FAST_STIFFNESS = 650f;
    public static final float PIXEL_SPATIAL_FAST_DAMPING = 0.78f;
    public static final float PIXEL_SPATIAL_PRESS_STIFFNESS = 900f;
    public static final float PIXEL_SPATIAL_PRESS_DAMPING = 0.82f;
    public static final float PIXEL_SPATIAL_RELEASE_STIFFNESS = 650f;
    public static final float PIXEL_SPATIAL_RELEASE_DAMPING = 0.65f;
    public static final float PIXEL_SPATIAL_DEFAULT_STIFFNESS = 650f;
    public static final float PIXEL_SPATIAL_DEFAULT_DAMPING = 0.78f;
    public static final float PIXEL_SPATIAL_SLOW_STIFFNESS = 300f;
    public static final float PIXEL_SPATIAL_SLOW_DAMPING = 0.80f;

    // Fast-scroller bubble spatial spring
    public static final float PIXEL_BUBBLE_STIFFNESS = 750f;
    public static final float PIXEL_BUBBLE_DAMPING = 0.72f;

    // Pixel Effects Springs (alpha, scrim - critically damped, zero overshoot)
    public static final float PIXEL_EFFECTS_FAST_STIFFNESS = 1200f;
    public static final float PIXEL_EFFECTS_DEFAULT_STIFFNESS = 450f;
    public static final float PIXEL_EFFECTS_DAMPING = 1.0f;

    // --- Animation Speed Scaling ---

    public static float getAnimationSpeedMultiplier(@Nullable Context context) {
        if (context == null) {
            return 1.0f;
        }
        try {
            return LauncherPreferences.getInstance(context).getAnimationSpeedMultiplier();
        } catch (Exception ignored) {
            return 1.0f;
        }
    }

    public static boolean isReducedMotion(@Nullable Context context) {
        return getAnimationSpeedMultiplier(context) <= 0.01f;
    }

    public static int getScaledDuration(@Nullable Context context, int baseDurationMs) {
        float multiplier = getAnimationSpeedMultiplier(context);
        if (multiplier <= 0.01f) {
            return 0;
        }
        return Math.max(0, Math.round(baseDurationMs * multiplier));
    }

    public static float getScaledSpringStiffness(@Nullable Context context, float baseStiffness) {
        float multiplier = getAnimationSpeedMultiplier(context);
        if (multiplier <= 0.01f) {
            return baseStiffness;
        }
        // Spring settling period scales inversely with sqrt(stiffness), so k' = k / m^2 gives m*T
        float clamped = Math.max(0.5f, Math.min(1.5f, multiplier));
        return baseStiffness / (clamped * clamped);
    }

    /**
     * Creates a theme transition animation respecting LauncherPreferences animation speed.
     */
    public static void animateThemeTransition(ViewGroup rootView, boolean toDarkTheme, Runnable onComplete) {
        if (rootView == null) {
            if (onComplete != null) onComplete.run();
            return;
        }
        int duration = getScaledDuration(rootView.getContext(), DURATION_NORMAL);
        if (duration <= 0) {
            if (onComplete != null) onComplete.run();
            return;
        }

        View overlay = new View(rootView.getContext());
        overlay.setBackgroundColor(toDarkTheme ? Color.BLACK : Color.WHITE);
        overlay.setAlpha(0f);

        ViewGroup.LayoutParams params = new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        );
        rootView.addView(overlay, params);

        ObjectAnimator fadeIn = ObjectAnimator.ofFloat(overlay, "alpha", 0f, 0.8f);
        fadeIn.setDuration(duration);
        fadeIn.setInterpolator(new AccelerateInterpolator());

        ObjectAnimator fadeOut = ObjectAnimator.ofFloat(overlay, "alpha", 0.8f, 0f);
        fadeOut.setDuration(duration);
        fadeOut.setInterpolator(new DecelerateInterpolator());
        fadeOut.setStartDelay(getScaledDuration(rootView.getContext(), 80));

        AnimatorSet transition = new AnimatorSet();
        transition.playSequentially(fadeIn, fadeOut);

        transition.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                rootView.removeView(overlay);
                if (onComplete != null) onComplete.run();
            }
        });

        fadeIn.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                animateViewsReappearance(rootView);
            }
        });

        transition.start();
    }

    private static void animateViewsReappearance(ViewGroup parent) {
        int duration = getScaledDuration(parent.getContext(), DURATION_NORMAL);
        if (duration <= 0) {
            return;
        }
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child.getVisibility() == View.VISIBLE) {
                child.setAlpha(0.3f);
                child.setScaleX(0.95f);
                child.setScaleY(0.95f);

                child.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(duration)
                        .setStartDelay(getScaledDuration(parent.getContext(), i * 40))
                        .setInterpolator(new DecelerateInterpolator(1.5f))
                        .start();
            }
        }
    }

    /**
     * Disabled: retained only as a safe compatibility stub so legacy callers never overwrite M3 background tints.
     */
    public static void animateGlowEffect(View view, int glowColor, boolean isDarkTheme) {
        // Intentionally disabled: M3 surfaces manage their own tonal backgrounds.
    }

    /**
     * Safely cancels any legacy glow animator tag if present.
     */
    public static void stopGlowEffect(View view) {
        if (view == null) {
            return;
        }
        Object tag = view.getTag(R.id.glow_animator);
        if (tag instanceof ValueAnimator) {
            ((ValueAnimator) tag).cancel();
            view.setTag(R.id.glow_animator, null);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                view.setBackgroundTintList(null);
            }
        }
    }

    /**
     * Disabled: retained only as a safe compatibility stub so legacy callers never clobber dock pill drawables.
     */
    public static void animateShimmerEffect(View view, boolean isDarkTheme) {
        // Intentionally disabled: prevents background-clobbering infinite ValueAnimator on M3 dock/cards.
    }

    /**
     * Safely cancels any legacy shimmer animator tag if present without wiping M3 backgrounds.
     */
    public static void stopShimmerEffect(View view) {
        if (view == null) {
            return;
        }
        Object tag = view.getTag(R.id.shimmer_animator);
        if (tag instanceof ValueAnimator) {
            ((ValueAnimator) tag).cancel();
            view.setTag(R.id.shimmer_animator, null);
            view.setAlpha(1f);
        }
    }

    /**
     * Creates an enhanced spring animation with theme-aware Pixel spatial parameters.
     */
    public static SpringAnimation createThemeAwareSpringAnimation(
            View view, DynamicAnimation.ViewProperty property, float finalPosition, boolean isDarkTheme) {

        float stiffness = isDarkTheme ? PIXEL_SPATIAL_FAST_STIFFNESS : PIXEL_SPATIAL_DEFAULT_STIFFNESS;
        float damping = isDarkTheme ? PIXEL_SPATIAL_FAST_DAMPING : PIXEL_SPATIAL_DEFAULT_DAMPING;

        return createSpatialSpring(view, property, finalPosition, stiffness, damping);
    }

    /**
     * Creates a Pixel spatial spring (supports bouncy overshoot for scale/position).
     */
    public static SpringAnimation createSpatialSpring(
            View view, DynamicAnimation.ViewProperty property, float finalPosition,
            float stiffness, float damping) {
        float scaledStiffness = getScaledSpringStiffness(view != null ? view.getContext() : null, stiffness);
        SpringAnimation animation = new SpringAnimation(view, property, finalPosition);
        SpringForce spring = new SpringForce(finalPosition);
        spring.setStiffness(scaledStiffness);
        spring.setDampingRatio(damping);
        animation.setSpring(spring);
        return animation;
    }

    /**
     * Creates a Pixel effects spring (critically damped, zero overshoot for alpha/scrim).
     */
    public static SpringAnimation createEffectsSpring(
            View view, DynamicAnimation.ViewProperty property, float finalPosition) {
        return createSpatialSpring(view, property, finalPosition,
                PIXEL_EFFECTS_DEFAULT_STIFFNESS, PIXEL_EFFECTS_DAMPING);
    }

    /**
     * Reuses an existing SpringAnimation when present so velocity carries seamlessly across
     * interruptions (e.g. 120Hz press-to-release), or creates and starts a new one.
     * Snaps immediately when Reduced Motion is enabled in {@link LauncherPreferences}.
     */
    public static SpringAnimation animateSpringTo(
            SpringAnimation existing, View view, DynamicAnimation.ViewProperty property,
            float finalPosition, float stiffness, float damping) {
        if (view == null) {
            return existing;
        }
        if (isReducedMotion(view.getContext())) {
            if (existing != null) {
                existing.cancel();
            }
            applyPropertyValueImmediately(view, property, finalPosition);
            return existing;
        }
        float scaledStiffness = getScaledSpringStiffness(view.getContext(), stiffness);
        if (existing != null) {
            SpringForce spring = existing.getSpring();
            if (spring == null) {
                spring = new SpringForce(finalPosition);
                existing.setSpring(spring);
            }
            spring.setStiffness(scaledStiffness);
            spring.setDampingRatio(damping);
            existing.animateToFinalPosition(finalPosition);
            return existing;
        }
        SpringAnimation created = new SpringAnimation(view, property, finalPosition);
        SpringForce spring = new SpringForce(finalPosition);
        spring.setStiffness(scaledStiffness);
        spring.setDampingRatio(damping);
        created.setSpring(spring);
        created.start();
        return created;
    }

    private static void applyPropertyValueImmediately(
            @NonNull View view, @NonNull DynamicAnimation.ViewProperty property, float value) {
        if (property == DynamicAnimation.SCALE_X) {
            view.setScaleX(value);
        } else if (property == DynamicAnimation.SCALE_Y) {
            view.setScaleY(value);
        } else if (property == DynamicAnimation.ALPHA) {
            view.setAlpha(value);
        } else if (property == DynamicAnimation.TRANSLATION_Y) {
            view.setTranslationY(value);
        } else if (property == DynamicAnimation.TRANSLATION_X) {
            view.setTranslationX(value);
        } else if (property == DynamicAnimation.ROTATION) {
            view.setRotation(value);
        }
    }

    /**
     * Animates icon press (`stiffness = 900f, damping = 0.82f -> 0.92f` scale).
     */
    public static SpringAnimation[] animateIconPress(
            @Nullable View view,
            @Nullable SpringAnimation existingX,
            @Nullable SpringAnimation existingY) {
        if (view == null) {
            return new SpringAnimation[]{existingX, existingY};
        }
        SpringAnimation sx = animateSpringTo(
                existingX, view, DynamicAnimation.SCALE_X, PIXEL_PRESS_SCALE,
                PIXEL_SPATIAL_PRESS_STIFFNESS, PIXEL_SPATIAL_PRESS_DAMPING);
        SpringAnimation sy = animateSpringTo(
                existingY, view, DynamicAnimation.SCALE_Y, PIXEL_PRESS_SCALE,
                PIXEL_SPATIAL_PRESS_STIFFNESS, PIXEL_SPATIAL_PRESS_DAMPING);
        return new SpringAnimation[]{sx, sy};
    }

    /**
     * Animates icon release (`stiffness = 650f, damping = 0.65f -> 1.0f` scale).
     */
    public static SpringAnimation[] animateIconRelease(
            @Nullable View view,
            @Nullable SpringAnimation existingX,
            @Nullable SpringAnimation existingY) {
        if (view == null) {
            return new SpringAnimation[]{existingX, existingY};
        }
        SpringAnimation sx = animateSpringTo(
                existingX, view, DynamicAnimation.SCALE_X, 1.0f,
                PIXEL_SPATIAL_RELEASE_STIFFNESS, PIXEL_SPATIAL_RELEASE_DAMPING);
        SpringAnimation sy = animateSpringTo(
                existingY, view, DynamicAnimation.SCALE_Y, 1.0f,
                PIXEL_SPATIAL_RELEASE_STIFFNESS, PIXEL_SPATIAL_RELEASE_DAMPING);
        return new SpringAnimation[]{sx, sy};
    }

    /**
     * Animates the drawer scrim or surface alpha with critically damped Pixel Effects Spring
     * (`stiffness = 450f, damping = 1.0f`).
     */
    public static SpringAnimation animateDrawerScrimSpring(
            @Nullable View scrimView,
            @Nullable SpringAnimation existingAlpha,
            float targetAlpha,
            @Nullable Runnable onEnd) {
        if (scrimView == null) {
            if (onEnd != null) onEnd.run();
            return existingAlpha;
        }
        if (targetAlpha > 0f && scrimView.getVisibility() != View.VISIBLE) {
            scrimView.setVisibility(View.VISIBLE);
        }
        if (isReducedMotion(scrimView.getContext())) {
            if (existingAlpha != null) existingAlpha.cancel();
            scrimView.setAlpha(targetAlpha);
            if (onEnd != null) onEnd.run();
            return existingAlpha;
        }
        SpringAnimation anim = animateSpringTo(
                existingAlpha, scrimView, DynamicAnimation.ALPHA, targetAlpha,
                PIXEL_EFFECTS_DEFAULT_STIFFNESS, PIXEL_EFFECTS_DAMPING);
        if (anim != null && onEnd != null) {
            anim.addEndListener(new DynamicAnimation.OnAnimationEndListener() {
                @Override
                public void onAnimationEnd(DynamicAnimation animation, boolean canceled, float value, float velocity) {
                    animation.removeEndListener(this);
                    if (!canceled) {
                        onEnd.run();
                    }
                }
            });
        }
        return anim;
    }

    /**
     * Animates the fast-scroller floating letter bubble (`stiffness = 750f, damping = 0.72f`).
     */
    public static void animateFastScrollerBubble(
            @Nullable View bubbleView,
            boolean show,
            @Nullable Runnable onHidden) {
        if (bubbleView == null) {
            return;
        }
        if (show) {
            if (bubbleView.getVisibility() != View.VISIBLE) {
                bubbleView.setAlpha(0f);
                bubbleView.setScaleX(0.6f);
                bubbleView.setScaleY(0.6f);
                bubbleView.setVisibility(View.VISIBLE);
            }
            animateSpringTo(null, bubbleView, DynamicAnimation.SCALE_X, 1.0f,
                    PIXEL_BUBBLE_STIFFNESS, PIXEL_BUBBLE_DAMPING);
            animateSpringTo(null, bubbleView, DynamicAnimation.SCALE_Y, 1.0f,
                    PIXEL_BUBBLE_STIFFNESS, PIXEL_BUBBLE_DAMPING);
            animateSpringTo(null, bubbleView, DynamicAnimation.ALPHA, 1.0f,
                    PIXEL_EFFECTS_DEFAULT_STIFFNESS, PIXEL_EFFECTS_DAMPING);
        } else {
            if (isReducedMotion(bubbleView.getContext())) {
                bubbleView.setVisibility(View.GONE);
                if (onHidden != null) onHidden.run();
                return;
            }
            animateSpringTo(null, bubbleView, DynamicAnimation.SCALE_X, 0.6f,
                    PIXEL_BUBBLE_STIFFNESS, PIXEL_BUBBLE_DAMPING);
            animateSpringTo(null, bubbleView, DynamicAnimation.SCALE_Y, 0.6f,
                    PIXEL_BUBBLE_STIFFNESS, PIXEL_BUBBLE_DAMPING);
            SpringAnimation alphaAnim = animateSpringTo(null, bubbleView, DynamicAnimation.ALPHA, 0f,
                    PIXEL_EFFECTS_DEFAULT_STIFFNESS, PIXEL_EFFECTS_DAMPING);
            if (alphaAnim != null) {
                alphaAnim.addEndListener((animation, canceled, value, velocity) -> {
                    if (!canceled) {
                        bubbleView.setVisibility(View.GONE);
                        if (onHidden != null) onHidden.run();
                    }
                });
            }
        }
    }

    /**
     * Plays a subtle bouncy Material 3 Expressive spring pop on scale (respects Reduced Motion).
     */
    public static void applyExpressiveSpringPop(@Nullable View view) {
        if (view == null) {
            return;
        }
        if (isReducedMotion(view.getContext())) {
            view.setScaleX(1f);
            view.setScaleY(1f);
            return;
        }
        view.setScaleX(0.94f);
        view.setScaleY(0.94f);
        animateSpringTo(null, view, DynamicAnimation.SCALE_X, 1.0f,
                SpringForce.STIFFNESS_MEDIUM, SpringForce.DAMPING_RATIO_LOW_BOUNCY);
        animateSpringTo(null, view, DynamicAnimation.SCALE_Y, 1.0f,
                SpringForce.STIFFNESS_MEDIUM, SpringForce.DAMPING_RATIO_LOW_BOUNCY);
    }

    /**
     * Plays a bouncy Material 3 Expressive spring entrance on a bottom sheet container.
     */
    public static void applyExpressiveSheetEntrance(@Nullable View sheetView) {
        if (sheetView == null) {
            return;
        }
        if (isReducedMotion(sheetView.getContext())) {
            sheetView.setTranslationY(0f);
            sheetView.setScaleY(1f);
            sheetView.setAlpha(1f);
            return;
        }
        float density = sheetView.getResources().getDisplayMetrics().density;
        sheetView.setTranslationY(36f * density);
        sheetView.setScaleY(0.96f);
        sheetView.setAlpha(0.92f);
        animateSpringTo(null, sheetView, DynamicAnimation.TRANSLATION_Y, 0f,
                SpringForce.STIFFNESS_MEDIUM, SpringForce.DAMPING_RATIO_LOW_BOUNCY);
        animateSpringTo(null, sheetView, DynamicAnimation.SCALE_Y, 1.0f,
                SpringForce.STIFFNESS_MEDIUM, SpringForce.DAMPING_RATIO_LOW_BOUNCY);
        animateSpringTo(null, sheetView, DynamicAnimation.ALPHA, 1.0f,
                PIXEL_EFFECTS_FAST_STIFFNESS, PIXEL_EFFECTS_DAMPING);
    }

    /**
     * Attaches a non-consuming bouncy press spring effect to any clickable view (respects Reduced Motion).
     */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    public static void attachBouncyPressEffect(@NonNull View view) {
        final SpringAnimation[] springs = new SpringAnimation[2];
        view.setOnTouchListener((v, event) -> {
            if (isReducedMotion(v.getContext())) {
                return false;
            }
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    springs[0] = animateSpringTo(springs[0], v, DynamicAnimation.SCALE_X, 0.94f,
                            PIXEL_SPATIAL_PRESS_STIFFNESS, PIXEL_SPATIAL_PRESS_DAMPING);
                    springs[1] = animateSpringTo(springs[1], v, DynamicAnimation.SCALE_Y, 0.94f,
                            PIXEL_SPATIAL_PRESS_STIFFNESS, PIXEL_SPATIAL_PRESS_DAMPING);
                    break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    springs[0] = animateSpringTo(springs[0], v, DynamicAnimation.SCALE_X, 1.0f,
                            SpringForce.STIFFNESS_MEDIUM, SpringForce.DAMPING_RATIO_LOW_BOUNCY);
                    springs[1] = animateSpringTo(springs[1], v, DynamicAnimation.SCALE_Y, 1.0f,
                            SpringForce.STIFFNESS_MEDIUM, SpringForce.DAMPING_RATIO_LOW_BOUNCY);
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    /**
     * Triggers a crisp, subtle tactile tap on initial press (ACTION_DOWN).
     */
    public static void performPressHaptic(View view) {
        if (view == null || !view.isHapticFeedbackEnabled()) {
            return;
        }
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    }

    /**
     * Triggers a crisp confirmation haptic on tap/launch.
     */
    public static void performReleaseConfirmHaptic(View view) {
        if (view == null || !view.isHapticFeedbackEnabled()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
    }

    /**
     * Animates color transitions smoothly
     */
    public static void animateColorTransition(View view, int fromColor, int toColor, int duration) {
        int scaled = getScaledDuration(view != null ? view.getContext() : null, duration);
        if (view == null) {
            return;
        }
        if (scaled <= 0) {
            if (view.getBackground() instanceof ColorDrawable) {
                ((ColorDrawable) view.getBackground()).setColor(toColor);
            } else {
                view.setBackgroundColor(toColor);
            }
            return;
        }
        ValueAnimator colorAnimator = ValueAnimator.ofObject(new ArgbEvaluator(), fromColor, toColor);
        colorAnimator.setDuration(scaled);
        colorAnimator.setInterpolator(new AccelerateDecelerateInterpolator());

        colorAnimator.addUpdateListener(animation -> {
            int color = (int) animation.getAnimatedValue();
            if (view.getBackground() instanceof ColorDrawable) {
                ((ColorDrawable) view.getBackground()).setColor(color);
            } else {
                view.setBackgroundColor(color);
            }
        });

        colorAnimator.start();
    }

    /**
     * Creates a sophisticated card flip animation
     */
    public static void animateCardFlip(View frontView, View backView, Runnable onMiddle) {
        int duration = getScaledDuration(frontView != null ? frontView.getContext() : null, DURATION_FAST);
        if (duration <= 0) {
            frontView.setVisibility(View.GONE);
            backView.setVisibility(View.VISIBLE);
            if (onMiddle != null) onMiddle.run();
            return;
        }

        ObjectAnimator flipFront = ObjectAnimator.ofFloat(frontView, "rotationY", 0f, 90f);
        flipFront.setDuration(duration);
        flipFront.setInterpolator(new AccelerateInterpolator());

        ObjectAnimator flipBack = ObjectAnimator.ofFloat(backView, "rotationY", -90f, 0f);
        flipBack.setDuration(duration);
        flipBack.setInterpolator(new DecelerateInterpolator());

        AnimatorSet flipAnimation = new AnimatorSet();
        flipAnimation.playSequentially(flipFront, flipBack);

        flipFront.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                frontView.setVisibility(View.GONE);
                backView.setVisibility(View.VISIBLE);
                if (onMiddle != null) onMiddle.run();
            }
        });

        flipAnimation.start();
    }

    /**
     * Creates an elegant morphing animation between two views
     */
    public static void animateMorphTransition(View fromView, View toView, int duration) {
        int scaled = getScaledDuration(fromView != null ? fromView.getContext() : null, duration);
        if (scaled <= 0) {
            fromView.setVisibility(View.GONE);
            toView.setVisibility(View.VISIBLE);
            toView.setScaleX(1f);
            toView.setScaleY(1f);
            toView.setAlpha(1f);
            return;
        }

        AnimatorSet fromAnimations = new AnimatorSet();
        fromAnimations.playTogether(
                ObjectAnimator.ofFloat(fromView, "scaleX", 1f, 0.8f),
                ObjectAnimator.ofFloat(fromView, "scaleY", 1f, 0.8f),
                ObjectAnimator.ofFloat(fromView, "alpha", 1f, 0f)
        );
        fromAnimations.setDuration(scaled / 2);
        fromAnimations.setInterpolator(new AccelerateInterpolator());

        AnimatorSet toAnimations = new AnimatorSet();
        toView.setScaleX(1.2f);
        toView.setScaleY(1.2f);
        toView.setAlpha(0f);
        toView.setVisibility(View.VISIBLE);

        toAnimations.playTogether(
                ObjectAnimator.ofFloat(toView, "scaleX", 1.2f, 1f),
                ObjectAnimator.ofFloat(toView, "scaleY", 1.2f, 1f),
                ObjectAnimator.ofFloat(toView, "alpha", 0f, 1f)
        );
        toAnimations.setDuration(scaled / 2);
        toAnimations.setStartDelay(scaled / 4);
        toAnimations.setInterpolator(new OvershootInterpolator(1.1f));

        AnimatorSet morphAnimation = new AnimatorSet();
        morphAnimation.playTogether(fromAnimations, toAnimations);

        fromAnimations.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                fromView.setVisibility(View.GONE);
            }
        });

        morphAnimation.start();
    }

    /**
     * Creates a pulsing animation for attention-grabbing effects
     */
    public static void animatePulseEffect(View view, float minScale, float maxScale, int duration) {
        if (view == null || isReducedMotion(view.getContext())) {
            return;
        }
        int scaled = getScaledDuration(view.getContext(), duration);
        if (scaled <= 0) {
            return;
        }
        AnimatorSet pulseAnimation = new AnimatorSet();

        ObjectAnimator scaleUpX = ObjectAnimator.ofFloat(view, "scaleX", minScale, maxScale);
        ObjectAnimator scaleUpY = ObjectAnimator.ofFloat(view, "scaleY", minScale, maxScale);
        ObjectAnimator scaleDownX = ObjectAnimator.ofFloat(view, "scaleX", maxScale, minScale);
        ObjectAnimator scaleDownY = ObjectAnimator.ofFloat(view, "scaleY", maxScale, minScale);

        AnimatorSet scaleUp = new AnimatorSet();
        scaleUp.playTogether(scaleUpX, scaleUpY);
        scaleUp.setDuration(scaled / 2);
        scaleUp.setInterpolator(new AccelerateDecelerateInterpolator());

        AnimatorSet scaleDown = new AnimatorSet();
        scaleDown.playTogether(scaleDownX, scaleDownY);
        scaleDown.setDuration(scaled / 2);
        scaleDown.setInterpolator(new AccelerateDecelerateInterpolator());

        pulseAnimation.playSequentially(scaleUp, scaleDown);
        pulseAnimation.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (view.getTag(R.id.pulse_animator) == animation) {
                    animation.start();
                }
            }
        });

        view.setTag(R.id.pulse_animator, pulseAnimation);
        pulseAnimation.start();
    }

    /**
     * Stops pulse animation
     */
    public static void stopPulseEffect(View view) {
        if (view == null) {
            return;
        }
        Object tag = view.getTag(R.id.pulse_animator);
        if (tag instanceof AnimatorSet) {
            view.setTag(R.id.pulse_animator, null);
            ((AnimatorSet) tag).cancel();
            view.setScaleX(1f);
            view.setScaleY(1f);
        }
    }

    /**
     * Creates a wave-like animation effect
     */
    public static void animateWaveEffect(View[] views, int baseDelay, int staggerDelay) {
        if (views == null) {
            return;
        }
        for (int i = 0; i < views.length; i++) {
            View view = views[i];
            if (view == null) {
                continue;
            }
            int duration = getScaledDuration(view.getContext(), DURATION_NORMAL);
            if (duration <= 0) {
                view.setTranslationY(0f);
                view.setAlpha(1f);
                continue;
            }
            int delay = getScaledDuration(view.getContext(), baseDelay + (i * staggerDelay));

            view.setTranslationY(20f);
            view.setAlpha(0.7f);

            view.animate()
                    .translationY(0f)
                    .alpha(1f)
                    .setDuration(duration)
                    .setStartDelay(delay)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }
    }

    /**
     * Determines if current theme is dark
     */
    public static boolean isDarkTheme(View view) {
        int nightModeFlags = view.getContext().getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return nightModeFlags == Configuration.UI_MODE_NIGHT_YES;
    }

    // ========================================
    // Basic Animation Methods
    // ========================================

    public static SpringAnimation createSpringAnimation(View view, DynamicAnimation.ViewProperty property,
                                                        float finalPosition, float stiffness, float damping) {
        return createSpatialSpring(view, property, finalPosition, stiffness, damping);
    }

    public static void scaleView(View view, float scale, float stiffness, float damping) {
        if (view == null) return;
        animateSpringTo(null, view, DynamicAnimation.SCALE_X, scale, stiffness, damping);
        animateSpringTo(null, view, DynamicAnimation.SCALE_Y, scale, stiffness, damping);
    }

    public static void bounceView(View view, Runnable onComplete) {
        if (view == null) return;
        if (isReducedMotion(view.getContext())) {
            view.setScaleX(1f);
            view.setScaleY(1f);
            if (onComplete != null) onComplete.run();
            return;
        }
        int fast = getScaledDuration(view.getContext(), DURATION_FAST);
        int normal = getScaledDuration(view.getContext(), DURATION_NORMAL);
        view.animate()
                .scaleX(0.92f)
                .scaleY(0.92f)
                .setDuration(fast)
                .setInterpolator(new AccelerateDecelerateInterpolator())
                .withEndAction(() -> view.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(normal)
                        .setInterpolator(new OvershootInterpolator(1.2f))
                        .withEndAction(onComplete)
                        .start())
                .start();
    }

    public static void fadeInWithScale(View view, int duration, int delay) {
        if (view == null) return;
        int scaled = getScaledDuration(view.getContext(), duration);
        int scaledDelay = getScaledDuration(view.getContext(), delay);
        if (scaled <= 0) {
            view.setAlpha(1f);
            view.setScaleX(1f);
            view.setScaleY(1f);
            return;
        }
        view.setAlpha(0f);
        view.setScaleX(0.8f);
        view.setScaleY(0.8f);

        view.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(scaled)
                .setStartDelay(scaledDelay)
                .setInterpolator(new OvershootInterpolator(1.1f))
                .start();
    }

    public static void fadeOutWithScale(View view, int duration, Runnable onComplete) {
        if (view == null) return;
        int scaled = getScaledDuration(view.getContext(), duration);
        if (scaled <= 0) {
            view.setAlpha(0f);
            view.setScaleX(0.8f);
            view.setScaleY(0.8f);
            if (onComplete != null) onComplete.run();
            return;
        }
        view.animate()
                .alpha(0f)
                .scaleX(0.8f)
                .scaleY(0.8f)
                .setDuration(scaled)
                .setInterpolator(new AccelerateDecelerateInterpolator())
                .withEndAction(onComplete)
                .start();
    }

    public static void slideUp(View view, int duration, int delay) {
        if (view == null) return;
        int scaled = getScaledDuration(view.getContext(), duration);
        int scaledDelay = getScaledDuration(view.getContext(), delay);
        if (scaled <= 0) {
            view.setTranslationY(0f);
            return;
        }
        view.setTranslationY(view.getHeight());
        view.animate()
                .translationY(0f)
                .setDuration(scaled)
                .setStartDelay(scaledDelay)
                .setInterpolator(new DecelerateInterpolator(1.5f))
                .start();
    }

    public static void slideDown(View view, int duration, Runnable onComplete) {
        if (view == null) return;
        int scaled = getScaledDuration(view.getContext(), duration);
        if (scaled <= 0) {
            view.setTranslationY(view.getHeight());
            if (onComplete != null) onComplete.run();
            return;
        }
        view.animate()
                .translationY(view.getHeight())
                .setDuration(scaled)
                .setInterpolator(new AccelerateDecelerateInterpolator())
                .withEndAction(onComplete)
                .start();
    }

    public static ValueAnimator createMorphAnimation(float from, float to, int duration,
                                                     ValueAnimator.AnimatorUpdateListener updateListener) {
        ValueAnimator animator = ValueAnimator.ofFloat(from, to);
        animator.setDuration(duration);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(updateListener);
        return animator;
    }

    public static void animateElevation(View view, float targetElevation, int duration) {
        if (view == null) return;
        int scaled = getScaledDuration(view.getContext(), duration);
        if (scaled <= 0) {
            view.setElevation(targetElevation);
            return;
        }
        ObjectAnimator elevationAnimator = ObjectAnimator.ofFloat(view, "elevation", targetElevation);
        elevationAnimator.setDuration(scaled);
        elevationAnimator.setInterpolator(new DecelerateInterpolator());
        elevationAnimator.start();
    }

    public static void rippleEffect(View view, float maxScale, int duration) {
        if (view == null) return;
        int scaled = getScaledDuration(view.getContext(), duration);
        if (scaled <= 0) {
            return;
        }
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(view, "scaleX", 1f, maxScale, 1f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(view, "scaleY", 1f, maxScale, 1f);
        ObjectAnimator alpha = ObjectAnimator.ofFloat(view, "alpha", 1f, 0.7f, 1f);

        scaleX.setDuration(scaled);
        scaleY.setDuration(scaled);
        alpha.setDuration(scaled);

        scaleX.setInterpolator(new AccelerateDecelerateInterpolator());
        scaleY.setInterpolator(new AccelerateDecelerateInterpolator());
        alpha.setInterpolator(new AccelerateDecelerateInterpolator());

        scaleX.start();
        scaleY.start();
        alpha.start();
    }

    public static void staggeredAnimation(View[] views, int baseDelay, int staggerDelay,
                                          AnimationType animationType) {
        if (views == null) return;
        for (int i = 0; i < views.length; i++) {
            int delay = baseDelay + (i * staggerDelay);
            switch (animationType) {
                case SLIDE_UP:
                    slideUp(views[i], DURATION_NORMAL, delay);
                    break;
                case FADE_IN:
                default:
                    fadeInWithScale(views[i], DURATION_NORMAL, delay);
                    break;
            }
        }
    }

    public enum AnimationType {
        FADE_IN, SLIDE_UP, SCALE_IN
    }

    public static class SimpleAnimationListener extends AnimatorListenerAdapter {
        private Runnable onStart;
        private Runnable onEnd;

        public SimpleAnimationListener(Runnable onEnd) {
            this.onEnd = onEnd;
        }

        public SimpleAnimationListener(Runnable onStart, Runnable onEnd) {
            this.onStart = onStart;
            this.onEnd = onEnd;
        }

        @Override
        public void onAnimationStart(Animator animation) {
            if (onStart != null) onStart.run();
        }

        @Override
        public void onAnimationEnd(Animator animation) {
            if (onEnd != null) onEnd.run();
        }
    }

    public static boolean areAnimationsEnabled() {
        return true;
    }

    public static int getScaledDuration(int baseDuration) {
        return areAnimationsEnabled() ? baseDuration : 0;
    }
}
