package com.example.brahmastra.utils;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.BounceInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.OvershootInterpolator;

import androidx.annotation.NonNull;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/**
 * Enhanced RecyclerView animator with custom animations for app icons and interactions
 */
public class EnhancedRecyclerViewAnimator extends DefaultItemAnimator {

    private static final String TAG = "EnhancedRecyclerAnimator";

    // Animation durations
    private static final long DEFAULT_ADD_DURATION = 300;
    private static final long DEFAULT_REMOVE_DURATION = 250;
    private static final long DEFAULT_MOVE_DURATION = 400;
    private static final long DEFAULT_CHANGE_DURATION = 300;

    // Spring animation constants
    private static final float SPRING_STIFFNESS = 400f;
    private static final float SPRING_DAMPING = 0.7f;

    // Animation types
    public enum AnimationType {
        FADE_SCALE,
        SLIDE_FROM_BOTTOM,
        SLIDE_FROM_TOP,
        SLIDE_FROM_LEFT,
        SLIDE_FROM_RIGHT,
        BOUNCE_IN,
        SPRING_IN,
        ROTATE_IN,
        FLIP_IN,
        MORPH_IN,
        WAVE_IN
    }

    private AnimationType addAnimationType = AnimationType.SPRING_IN;
    private AnimationType removeAnimationType = AnimationType.FADE_SCALE;
    private boolean useStaggeredAnimation = true;
    private long staggerDelay = 50;

    // Running animations tracking
    private List<RecyclerView.ViewHolder> pendingAdditions = new ArrayList<>();
    private List<RecyclerView.ViewHolder> pendingRemovals = new ArrayList<>();

    public EnhancedRecyclerViewAnimator() {
        setAddDuration(DEFAULT_ADD_DURATION);
        setRemoveDuration(DEFAULT_REMOVE_DURATION);
        setMoveDuration(DEFAULT_MOVE_DURATION);
        setChangeDuration(DEFAULT_CHANGE_DURATION);
    }

    /**
     * Sets the animation type for adding items
     */
    public void setAddAnimationType(AnimationType type) {
        this.addAnimationType = type;
    }

    /**
     * Sets the animation type for removing items
     */
    public void setRemoveAnimationType(AnimationType type) {
        this.removeAnimationType = type;
    }

    /**
     * Enables or disables staggered animations
     */
    public void setStaggeredAnimation(boolean enabled, long delay) {
        this.useStaggeredAnimation = enabled;
        this.staggerDelay = delay;
    }

    @Override
    public boolean animateAdd(RecyclerView.ViewHolder holder) {
        resetAnimation(holder);
        prepareAnimateAdd(holder);
        pendingAdditions.add(holder);
        return true;
    }

    @Override
    public boolean animateRemove(RecyclerView.ViewHolder holder) {
        resetAnimation(holder);
        pendingRemovals.add(holder);
        return true;
    }

    @Override
    public void runPendingAnimations() {
        boolean removalsPending = !pendingRemovals.isEmpty();
        boolean additionsPending = !pendingAdditions.isEmpty();

        if (!removalsPending && !additionsPending) {
            return;
        }

        // Run removals first
        if (removalsPending) {
            for (int i = 0; i < pendingRemovals.size(); i++) {
                RecyclerView.ViewHolder holder = pendingRemovals.get(i);
                long delay = useStaggeredAnimation ? i * staggerDelay : 0;
                animateRemoveImpl(holder, delay);
            }
            pendingRemovals.clear();
        }

        // Then run additions
        if (additionsPending) {
            for (int i = 0; i < pendingAdditions.size(); i++) {
                RecyclerView.ViewHolder holder = pendingAdditions.get(i);
                long delay = useStaggeredAnimation ? i * staggerDelay : 0;
                if (removalsPending) {
                    delay += getRemoveDuration();
                }
                animateAddImpl(holder, delay);
            }
            pendingAdditions.clear();
        }
    }

    private void resetAnimation(RecyclerView.ViewHolder holder) {
        View view = holder.itemView;
        view.setAlpha(1f);
        view.setScaleX(1f);
        view.setScaleY(1f);
        view.setTranslationX(0f);
        view.setTranslationY(0f);
        view.setRotation(0f);
        view.setRotationX(0f);
        view.setRotationY(0f);
    }

    private void prepareAnimateAdd(RecyclerView.ViewHolder holder) {
        View view = holder.itemView;
        
        switch (addAnimationType) {
            case FADE_SCALE:
                view.setAlpha(0f);
                view.setScaleX(0.5f);
                view.setScaleY(0.5f);
                break;
            case SLIDE_FROM_BOTTOM:
                view.setTranslationY(view.getHeight());
                view.setAlpha(0f);
                break;
            case SLIDE_FROM_TOP:
                view.setTranslationY(-view.getHeight());
                view.setAlpha(0f);
                break;
            case SLIDE_FROM_LEFT:
                view.setTranslationX(-view.getWidth());
                view.setAlpha(0f);
                break;
            case SLIDE_FROM_RIGHT:
                view.setTranslationX(view.getWidth());
                view.setAlpha(0f);
                break;
            case BOUNCE_IN:
                view.setScaleX(0f);
                view.setScaleY(0f);
                view.setAlpha(0f);
                break;
            case SPRING_IN:
                view.setScaleX(0f);
                view.setScaleY(0f);
                view.setAlpha(0f);
                break;
            case ROTATE_IN:
                view.setRotation(180f);
                view.setScaleX(0f);
                view.setScaleY(0f);
                view.setAlpha(0f);
                break;
            case FLIP_IN:
                view.setRotationY(90f);
                view.setAlpha(0f);
                break;
            case MORPH_IN:
                view.setScaleX(2f);
                view.setScaleY(0.1f);
                view.setAlpha(0f);
                break;
            case WAVE_IN:
                view.setTranslationY(view.getHeight() / 2);
                view.setScaleX(0.8f);
                view.setAlpha(0f);
                break;
        }
    }

    private void animateAddImpl(RecyclerView.ViewHolder holder, long delay) {
        View view = holder.itemView;
        
        switch (addAnimationType) {
            case FADE_SCALE:
                animateFadeScale(view, true, delay, () -> dispatchAddFinished(holder));
                break;
            case SLIDE_FROM_BOTTOM:
                animateSlideFromBottom(view, delay, () -> dispatchAddFinished(holder));
                break;
            case SLIDE_FROM_TOP:
                animateSlideFromTop(view, delay, () -> dispatchAddFinished(holder));
                break;
            case SLIDE_FROM_LEFT:
                animateSlideFromLeft(view, delay, () -> dispatchAddFinished(holder));
                break;
            case SLIDE_FROM_RIGHT:
                animateSlideFromRight(view, delay, () -> dispatchAddFinished(holder));
                break;
            case BOUNCE_IN:
                animateBounceIn(view, delay, () -> dispatchAddFinished(holder));
                break;
            case SPRING_IN:
                animateSpringIn(view, delay, () -> dispatchAddFinished(holder));
                break;
            case ROTATE_IN:
                animateRotateIn(view, delay, () -> dispatchAddFinished(holder));
                break;
            case FLIP_IN:
                animateFlipIn(view, delay, () -> dispatchAddFinished(holder));
                break;
            case MORPH_IN:
                animateMorphIn(view, delay, () -> dispatchAddFinished(holder));
                break;
            case WAVE_IN:
                animateWaveIn(view, delay, () -> dispatchAddFinished(holder));
                break;
        }
    }

    private void animateRemoveImpl(RecyclerView.ViewHolder holder, long delay) {
        View view = holder.itemView;
        
        switch (removeAnimationType) {
            case FADE_SCALE:
                animateFadeScale(view, false, delay, () -> dispatchRemoveFinished(holder));
                break;
            case SLIDE_FROM_BOTTOM:
                animateSlideToBottom(view, delay, () -> dispatchRemoveFinished(holder));
                break;
            case SLIDE_FROM_TOP:
                animateSlideToTop(view, delay, () -> dispatchRemoveFinished(holder));
                break;
            default:
                animateFadeScale(view, false, delay, () -> dispatchRemoveFinished(holder));
                break;
        }
    }

    // Animation implementations
    private void animateFadeScale(View view, boolean fadeIn, long delay, Runnable onComplete) {
        float targetAlpha = fadeIn ? 1f : 0f;
        float targetScale = fadeIn ? 1f : 0.5f;
        
        view.animate()
                .alpha(targetAlpha)
                .scaleX(targetScale)
                .scaleY(targetScale)
                .setDuration(fadeIn ? getAddDuration() : getRemoveDuration())
                .setStartDelay(delay)
                .setInterpolator(new AccelerateDecelerateInterpolator())
                .withEndAction(onComplete)
                .start();
    }

    private void animateSlideFromBottom(View view, long delay, Runnable onComplete) {
        view.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(getAddDuration())
                .setStartDelay(delay)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(onComplete)
                .start();
    }

    private void animateSlideFromTop(View view, long delay, Runnable onComplete) {
        view.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(getAddDuration())
                .setStartDelay(delay)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(onComplete)
                .start();
    }

    private void animateSlideFromLeft(View view, long delay, Runnable onComplete) {
        view.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(getAddDuration())
                .setStartDelay(delay)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(onComplete)
                .start();
    }

    private void animateSlideFromRight(View view, long delay, Runnable onComplete) {
        view.animate()
                .translationX(0f)
                .alpha(1f)
                .setDuration(getAddDuration())
                .setStartDelay(delay)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(onComplete)
                .start();
    }

    private void animateSlideToBottom(View view, long delay, Runnable onComplete) {
        view.animate()
                .translationY(view.getHeight())
                .alpha(0f)
                .setDuration(getRemoveDuration())
                .setStartDelay(delay)
                .setInterpolator(new AccelerateDecelerateInterpolator())
                .withEndAction(onComplete)
                .start();
    }

    private void animateSlideToTop(View view, long delay, Runnable onComplete) {
        view.animate()
                .translationY(-view.getHeight())
                .alpha(0f)
                .setDuration(getRemoveDuration())
                .setStartDelay(delay)
                .setInterpolator(new AccelerateDecelerateInterpolator())
                .withEndAction(onComplete)
                .start();
    }

    private void animateBounceIn(View view, long delay, Runnable onComplete) {
        AnimatorSet set = new AnimatorSet();
        
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(view, "scaleX", 0f, 1f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(view, "scaleY", 0f, 1f);
        ObjectAnimator alpha = ObjectAnimator.ofFloat(view, "alpha", 0f, 1f);
        
        set.playTogether(scaleX, scaleY, alpha);
        set.setDuration(getAddDuration());
        set.setStartDelay(delay);
        set.setInterpolator(new BounceInterpolator());
        set.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                onComplete.run();
            }
        });
        set.start();
    }

    private void animateSpringIn(View view, long delay, Runnable onComplete) {
        SpringAnimation springX = new SpringAnimation(view, DynamicAnimation.SCALE_X, 1f);
        SpringAnimation springY = new SpringAnimation(view, DynamicAnimation.SCALE_Y, 1f);
        SpringAnimation springAlpha = new SpringAnimation(view, DynamicAnimation.ALPHA, 1f);
        
        SpringForce springForce = new SpringForce(1f)
                .setStiffness(SPRING_STIFFNESS)
                .setDampingRatio(SPRING_DAMPING);
        
        springX.setSpring(springForce);
        springY.setSpring(springForce);
        springAlpha.setSpring(springForce);
        
        springX.addEndListener((animation, canceled, value, velocity) -> {
            if (!canceled) {
                onComplete.run();
            }
        });
        
        // Use Handler to delay the start since SpringAnimation doesn't support setStartDelay
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            springX.start();
            springY.start();
            springAlpha.start();
        }, delay);
    }

    private void animateRotateIn(View view, long delay, Runnable onComplete) {
        AnimatorSet set = new AnimatorSet();
        
        ObjectAnimator rotation = ObjectAnimator.ofFloat(view, "rotation", 180f, 0f);
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(view, "scaleX", 0f, 1f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(view, "scaleY", 0f, 1f);
        ObjectAnimator alpha = ObjectAnimator.ofFloat(view, "alpha", 0f, 1f);
        
        set.playTogether(rotation, scaleX, scaleY, alpha);
        set.setDuration(getAddDuration());
        set.setStartDelay(delay);
        set.setInterpolator(new OvershootInterpolator());
        set.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                onComplete.run();
            }
        });
        set.start();
    }

    private void animateFlipIn(View view, long delay, Runnable onComplete) {
        AnimatorSet set = new AnimatorSet();
        
        ObjectAnimator rotationY = ObjectAnimator.ofFloat(view, "rotationY", 90f, 0f);
        ObjectAnimator alpha = ObjectAnimator.ofFloat(view, "alpha", 0f, 1f);
        
        set.playTogether(rotationY, alpha);
        set.setDuration(getAddDuration());
        set.setStartDelay(delay);
        set.setInterpolator(new DecelerateInterpolator());
        set.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                onComplete.run();
            }
        });
        set.start();
    }

    private void animateMorphIn(View view, long delay, Runnable onComplete) {
        AnimatorSet set = new AnimatorSet();
        
        ObjectAnimator scaleX = ObjectAnimator.ofFloat(view, "scaleX", 2f, 1f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(view, "scaleY", 0.1f, 1f);
        ObjectAnimator alpha = ObjectAnimator.ofFloat(view, "alpha", 0f, 1f);
        
        set.playTogether(scaleX, scaleY, alpha);
        set.setDuration(getAddDuration());
        set.setStartDelay(delay);
        set.setInterpolator(new OvershootInterpolator());
        set.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                onComplete.run();
            }
        });
        set.start();
    }

    private void animateWaveIn(View view, long delay, Runnable onComplete) {
        ValueAnimator waveAnimator = ValueAnimator.ofFloat(0f, 1f);
        waveAnimator.setDuration(getAddDuration());
        waveAnimator.setStartDelay(delay);
        waveAnimator.setInterpolator(new LinearInterpolator());
        
        waveAnimator.addUpdateListener(animation -> {
            float progress = (float) animation.getAnimatedValue();
            
            // Wave effect
            double wave = Math.sin(progress * Math.PI * 4) * 20 * (1 - progress);
            view.setTranslationY((float) wave);
            
            // Scale and alpha
            view.setScaleX(0.8f + 0.2f * progress);
            view.setAlpha(progress);
        });
        
        waveAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                view.setTranslationY(0f);
                view.setScaleX(1f);
                view.setAlpha(1f);
                onComplete.run();
            }
        });
        
        waveAnimator.start();
    }

    @Override
    public void endAnimation(@NonNull RecyclerView.ViewHolder item) {
        super.endAnimation(item);
        resetAnimation(item);
    }

    @Override
    public void endAnimations() {
        super.endAnimations();
        
        for (RecyclerView.ViewHolder holder : pendingAdditions) {
            resetAnimation(holder);
        }
        for (RecyclerView.ViewHolder holder : pendingRemovals) {
            resetAnimation(holder);
        }
        
        pendingAdditions.clear();
        pendingRemovals.clear();
    }

    /**
     * Creates a preset animator for app drawer icons
     */
    public static EnhancedRecyclerViewAnimator createForAppDrawer() {
        EnhancedRecyclerViewAnimator animator = new EnhancedRecyclerViewAnimator();
        animator.setAddAnimationType(AnimationType.SPRING_IN);
        animator.setRemoveAnimationType(AnimationType.FADE_SCALE);
        animator.setStaggeredAnimation(true, 75);
        return animator;
    }

    /**
     * Creates a preset animator for dock icons
     */
    public static EnhancedRecyclerViewAnimator createForDock() {
        EnhancedRecyclerViewAnimator animator = new EnhancedRecyclerViewAnimator();
        animator.setAddAnimationType(AnimationType.BOUNCE_IN);
        animator.setRemoveAnimationType(AnimationType.SLIDE_FROM_BOTTOM);
        animator.setStaggeredAnimation(true, 100);
        return animator;
    }

    /**
     * Creates a preset animator for list views
     */
    public static EnhancedRecyclerViewAnimator createForListView() {
        EnhancedRecyclerViewAnimator animator = new EnhancedRecyclerViewAnimator();
        animator.setAddAnimationType(AnimationType.SLIDE_FROM_RIGHT);
        animator.setRemoveAnimationType(AnimationType.SLIDE_FROM_LEFT);
        animator.setStaggeredAnimation(true, 50);
        return animator;
    }
}
