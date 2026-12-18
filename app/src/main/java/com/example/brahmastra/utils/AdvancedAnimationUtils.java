package com.example.brahmastra.utils;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ArgbEvaluator;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.AnticipateOvershootInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

import androidx.core.content.ContextCompat;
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

    /**
     * Creates a sophisticated theme transition animation
     */
    public static void animateThemeTransition(ViewGroup rootView, boolean toDarkTheme, Runnable onComplete) {
        // Create a color overlay for smooth transition
        View overlay = new View(rootView.getContext());
        overlay.setBackgroundColor(toDarkTheme ? Color.BLACK : Color.WHITE);
        overlay.setAlpha(0f);
        
        ViewGroup.LayoutParams params = new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        );
        rootView.addView(overlay, params);

        // Phase 1: Fade in overlay
        ObjectAnimator fadeIn = ObjectAnimator.ofFloat(overlay, "alpha", 0f, 0.8f);
        fadeIn.setDuration(DURATION_NORMAL);
        fadeIn.setInterpolator(new AccelerateInterpolator());

        // Phase 2: Apply theme changes and fade out overlay
        ObjectAnimator fadeOut = ObjectAnimator.ofFloat(overlay, "alpha", 0.8f, 0f);
        fadeOut.setDuration(DURATION_NORMAL);
        fadeOut.setInterpolator(new DecelerateInterpolator());
        fadeOut.setStartDelay(100);

        AnimatorSet transition = new AnimatorSet();
        transition.playSequentially(fadeIn, fadeOut);
        
        transition.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                rootView.removeView(overlay);
                if (onComplete != null) onComplete.run();
            }
        });

        // Apply theme change at the midpoint
        fadeIn.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                // Theme change happens here - handled by system
                animateViewsReappearance(rootView);
            }
        });

        transition.start();
    }

    /**
     * Animates views reappearing after theme change with staggered effect
     */
    private static void animateViewsReappearance(ViewGroup parent) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child.getVisibility() == View.VISIBLE) {
                child.setAlpha(0.3f);
                child.setScaleX(0.9f);
                child.setScaleY(0.9f);
                
                child.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(DURATION_NORMAL)
                    .setStartDelay(i * 50L)
                    .setInterpolator(new OvershootInterpolator(1.1f))
                    .start();
            }
        }
    }

    /**
     * Creates a mesmerizing glow effect animation
     */
    public static void animateGlowEffect(View view, int glowColor, boolean isDarkTheme) {
        ValueAnimator glowAnimator = ValueAnimator.ofFloat(0f, 1f);
        glowAnimator.setDuration(2000);
        glowAnimator.setRepeatMode(ValueAnimator.REVERSE);
        glowAnimator.setRepeatCount(ValueAnimator.INFINITE);
        glowAnimator.setInterpolator(new AccelerateDecelerateInterpolator());

        glowAnimator.addUpdateListener(animation -> {
            float progress = (float) animation.getAnimatedValue();
            float alpha = 0.1f + (progress * (isDarkTheme ? 0.3f : 0.2f));
            
            // Apply glow effect (API 21+ only)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                view.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    Color.argb((int) (alpha * 255), 
                        Color.red(glowColor), 
                        Color.green(glowColor), 
                        Color.blue(glowColor))
                ));
            }
        });

        view.setTag(R.id.glow_animator, glowAnimator);
        glowAnimator.start();
    }

    /**
     * Stops glow effect animation
     */
    public static void stopGlowEffect(View view) {
        ValueAnimator animator = (ValueAnimator) view.getTag(R.id.glow_animator);
        if (animator != null) {
            animator.cancel();
            view.setTag(R.id.glow_animator, null);
            // Clear tint list (API 21+ only)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                view.setBackgroundTintList(null);
            }
        }
    }

    /**
     * Creates a sophisticated shimmer effect
     */
    public static void animateShimmerEffect(View view, boolean isDarkTheme) {
        int shimmerColor = isDarkTheme ? 
            ContextCompat.getColor(view.getContext(), R.color.shimmer_highlight) :
            Color.argb(50, 0, 0, 0);
            
        ValueAnimator shimmerAnimator = ValueAnimator.ofFloat(-1f, 2f);
        shimmerAnimator.setDuration(1500);
        shimmerAnimator.setRepeatMode(ValueAnimator.RESTART);
        shimmerAnimator.setRepeatCount(ValueAnimator.INFINITE);
        shimmerAnimator.setInterpolator(new AccelerateDecelerateInterpolator());

        shimmerAnimator.addUpdateListener(animation -> {
            float progress = (float) animation.getAnimatedValue();
            
            // Create gradient drawable with shimmer effect
            GradientDrawable gradient = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{
                    Color.TRANSPARENT,
                    shimmerColor,
                    Color.TRANSPARENT
                }
            );
            
            // Apply shimmer positioning
            if (progress >= 0f && progress <= 1f) {
                view.setBackground(gradient);
                view.setAlpha(0.7f + (progress * 0.3f));
            }
        });

        view.setTag(R.id.shimmer_animator, shimmerAnimator);
        shimmerAnimator.start();
    }

    /**
     * Stops shimmer effect
     */
    public static void stopShimmerEffect(View view) {
        ValueAnimator animator = (ValueAnimator) view.getTag(R.id.shimmer_animator);
        if (animator != null) {
            animator.cancel();
            view.setTag(R.id.shimmer_animator, null);
            view.setBackground(null);
            view.setAlpha(1f);
        }
    }

    /**
     * Creates an enhanced spring animation with theme-aware parameters
     */
    public static SpringAnimation createThemeAwareSpringAnimation(
            View view, DynamicAnimation.ViewProperty property, float finalPosition, boolean isDarkTheme) {
        
        SpringAnimation animation = new SpringAnimation(view, property, finalPosition);
        
        // Adjust spring parameters based on theme
        float stiffness = isDarkTheme ? SPRING_STIFFNESS_HIGH : SPRING_STIFFNESS_MEDIUM;
        float damping = isDarkTheme ? SPRING_DAMPING_HIGH : SPRING_DAMPING_MEDIUM;
        
        SpringForce spring = new SpringForce(finalPosition);
        spring.setStiffness(stiffness);
        spring.setDampingRatio(damping);
        animation.setSpring(spring);
        
        return animation;
    }

    /**
     * Animates color transitions smoothly
     */
    public static void animateColorTransition(View view, int fromColor, int toColor, int duration) {
        ValueAnimator colorAnimator = ValueAnimator.ofObject(new ArgbEvaluator(), fromColor, toColor);
        colorAnimator.setDuration(duration);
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
        // First half - flip front view
        ObjectAnimator flipFront = ObjectAnimator.ofFloat(frontView, "rotationY", 0f, 90f);
        flipFront.setDuration(DURATION_FAST);
        flipFront.setInterpolator(new AccelerateInterpolator());

        // Second half - flip back view
        ObjectAnimator flipBack = ObjectAnimator.ofFloat(backView, "rotationY", -90f, 0f);
        flipBack.setDuration(DURATION_FAST);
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
        // Scale and fade out the from view
        AnimatorSet fromAnimations = new AnimatorSet();
        fromAnimations.playTogether(
            ObjectAnimator.ofFloat(fromView, "scaleX", 1f, 0.8f),
            ObjectAnimator.ofFloat(fromView, "scaleY", 1f, 0.8f),
            ObjectAnimator.ofFloat(fromView, "alpha", 1f, 0f)
        );
        fromAnimations.setDuration(duration / 2);
        fromAnimations.setInterpolator(new AccelerateInterpolator());

        // Scale and fade in the to view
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
        toAnimations.setDuration(duration / 2);
        toAnimations.setStartDelay(duration / 4);
        toAnimations.setInterpolator(new OvershootInterpolator(1.1f));

        // Play both animations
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
        AnimatorSet pulseAnimation = new AnimatorSet();
        
        ObjectAnimator scaleUpX = ObjectAnimator.ofFloat(view, "scaleX", minScale, maxScale);
        ObjectAnimator scaleUpY = ObjectAnimator.ofFloat(view, "scaleY", minScale, maxScale);
        ObjectAnimator scaleDownX = ObjectAnimator.ofFloat(view, "scaleX", maxScale, minScale);
        ObjectAnimator scaleDownY = ObjectAnimator.ofFloat(view, "scaleY", maxScale, minScale);
        
        AnimatorSet scaleUp = new AnimatorSet();
        scaleUp.playTogether(scaleUpX, scaleUpY);
        scaleUp.setDuration(duration / 2);
        scaleUp.setInterpolator(new AccelerateDecelerateInterpolator());
        
        AnimatorSet scaleDown = new AnimatorSet();
        scaleDown.playTogether(scaleDownX, scaleDownY);
        scaleDown.setDuration(duration / 2);
        scaleDown.setInterpolator(new AccelerateDecelerateInterpolator());
        
        pulseAnimation.playSequentially(scaleUp, scaleDown);
        pulseAnimation.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                // Repeat the animation
                animation.start();
            }
        });
        
        view.setTag(R.id.pulse_animator, pulseAnimation);
        pulseAnimation.start();
    }

    /**
     * Stops pulse animation
     */
    public static void stopPulseEffect(View view) {
        AnimatorSet animator = (AnimatorSet) view.getTag(R.id.pulse_animator);
        if (animator != null) {
            animator.cancel();
            view.setTag(R.id.pulse_animator, null);
            view.setScaleX(1f);
            view.setScaleY(1f);
        }
    }

    /**
     * Creates a wave-like animation effect
     */
    public static void animateWaveEffect(View[] views, int baseDelay, int staggerDelay) {
        for (int i = 0; i < views.length; i++) {
            View view = views[i];
            int delay = baseDelay + (i * staggerDelay);
            
            view.setTranslationY(20f);
            view.setAlpha(0.7f);
            
            view.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(DURATION_NORMAL)
                .setStartDelay(delay)
                .setInterpolator(new AnticipateOvershootInterpolator(1.2f))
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
    // Basic Animation Methods (from AnimationUtils)
    // ========================================
    
    /**
     * Creates a spring animation with common settings
     */
    public static SpringAnimation createSpringAnimation(View view, DynamicAnimation.ViewProperty property, 
            float finalPosition, float stiffness, float damping) {
        SpringAnimation animation = new SpringAnimation(view, property, finalPosition);
        SpringForce spring = new SpringForce(finalPosition);
        spring.setStiffness(stiffness);
        spring.setDampingRatio(damping);
        animation.setSpring(spring);
        return animation;
    }

    /**
     * Animates view scale with spring animation
     */
    public static void scaleView(View view, float scale, float stiffness, float damping) {
        SpringAnimation scaleX = createSpringAnimation(view, DynamicAnimation.SCALE_X, scale, stiffness, damping);
        SpringAnimation scaleY = createSpringAnimation(view, DynamicAnimation.SCALE_Y, scale, stiffness, damping);
        
        scaleX.start();
        scaleY.start();
    }

    /**
     * Animates view with bounce effect
     */
    public static void bounceView(View view, Runnable onComplete) {
        view.animate()
            .scaleX(0.9f)
            .scaleY(0.9f)
            .setDuration(DURATION_FAST)
            .setInterpolator(new AccelerateDecelerateInterpolator())
            .withEndAction(() -> {
                view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(DURATION_NORMAL)
                    .setInterpolator(new OvershootInterpolator(1.2f))
                    .withEndAction(onComplete)
                    .start();
            })
            .start();
    }

    /**
     * Fade in animation with scale
     */
    public static void fadeInWithScale(View view, int duration, int delay) {
        view.setAlpha(0f);
        view.setScaleX(0.8f);
        view.setScaleY(0.8f);
        
        view.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(duration)
            .setStartDelay(delay)
            .setInterpolator(new OvershootInterpolator(1.1f))
            .start();
    }

    /**
     * Fade out animation with scale
     */
    public static void fadeOutWithScale(View view, int duration, Runnable onComplete) {
        view.animate()
            .alpha(0f)
            .scaleX(0.8f)
            .scaleY(0.8f)
            .setDuration(duration)
            .setInterpolator(new AccelerateDecelerateInterpolator())
            .withEndAction(onComplete)
            .start();
    }

    /**
     * Slide up animation
     */
    public static void slideUp(View view, int duration, int delay) {
        view.setTranslationY(view.getHeight());
        view.animate()
            .translationY(0f)
            .setDuration(duration)
            .setStartDelay(delay)
            .setInterpolator(new DecelerateInterpolator())
            .start();
    }

    /**
     * Slide down animation
     */
    public static void slideDown(View view, int duration, Runnable onComplete) {
        view.animate()
            .translationY(view.getHeight())
            .setDuration(duration)
            .setInterpolator(new AccelerateDecelerateInterpolator())
            .withEndAction(onComplete)
            .start();
    }

    /**
     * Creates a morphing animation between two states
     */
    public static ValueAnimator createMorphAnimation(float from, float to, int duration, 
            ValueAnimator.AnimatorUpdateListener updateListener) {
        ValueAnimator animator = ValueAnimator.ofFloat(from, to);
        animator.setDuration(duration);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(updateListener);
        return animator;
    }

    /**
     * Animates elevation change
     */
    public static void animateElevation(View view, float targetElevation, int duration) {
        ObjectAnimator elevationAnimator = ObjectAnimator.ofFloat(view, "elevation", targetElevation);
        elevationAnimator.setDuration(duration);
        elevationAnimator.setInterpolator(new DecelerateInterpolator());
        elevationAnimator.start();
    }

    /**
     * Creates a ripple-like scale animation
     */
    public static void rippleEffect(View view, float maxScale, int duration) {
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(view, "scaleX", 1f, maxScale, 1f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(view, "scaleY", 1f, maxScale, 1f);
        ObjectAnimator alpha = ObjectAnimator.ofFloat(view, "alpha", 1f, 0.7f, 1f);
        
        scaleX.setDuration(duration);
        scaleY.setDuration(duration);
        alpha.setDuration(duration);
        
        scaleX.setInterpolator(new AccelerateDecelerateInterpolator());
        scaleY.setInterpolator(new AccelerateDecelerateInterpolator());
        alpha.setInterpolator(new AccelerateDecelerateInterpolator());
        
        scaleX.start();
        scaleY.start();
        alpha.start();
    }

    /**
     * Staggered animation for multiple views
     */
    public static void staggeredAnimation(View[] views, int baseDelay, int staggerDelay, 
            AnimationType animationType) {
        for (int i = 0; i < views.length; i++) {
            int delay = baseDelay + (i * staggerDelay);
            switch (animationType) {
                case FADE_IN:
                    fadeInWithScale(views[i], DURATION_NORMAL, delay);
                    break;
                case SLIDE_UP:
                    slideUp(views[i], DURATION_NORMAL, delay);
                    break;
                default:
                    fadeInWithScale(views[i], DURATION_NORMAL, delay);
                    break;
            }
        }
    }

    /**
     * Animation types for staggered animations
     */
    public enum AnimationType {
        FADE_IN, SLIDE_UP, SCALE_IN
    }

    /**
     * Performance-optimized animation listener
     */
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

    /**
     * Checks if animations are enabled on the device
     */
    public static boolean areAnimationsEnabled() {
        return true; // Can be extended to check system settings
    }

    /**
     * Gets scaled duration based on system animation settings
     */
    public static int getScaledDuration(int baseDuration) {
        // Can be extended to scale based on system animation scale
        return areAnimationsEnabled() ? baseDuration : 0;
    }
}
