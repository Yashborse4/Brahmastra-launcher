package com.example.brahmastra.adapters;

import android.animation.ObjectAnimator;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import android.widget.FrameLayout;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.example.brahmastra.R;
import com.example.brahmastra.models.AppInfo;
import com.example.brahmastra.utils.AdvancedAnimationUtils;
import com.example.brahmastra.utils.IconCache;
import com.example.brahmastra.utils.ThemeManager;
import com.example.brahmastra.utils.UiPolishUtils;

import java.util.ArrayList;
import java.util.List;

public class ModernAppAdapter extends RecyclerView.Adapter<ModernAppAdapter.AppViewHolder> {

    private List<AppInfo> apps;
    private OnAppClickListener onAppClickListener;
    private int lastAnimatedPosition = -1;
    private static final float SPRING_STIFFNESS = 400f;
    private static final float SPRING_DAMPING = 0.7f;

    public interface OnAppClickListener {
        void onAppClick(AppInfo appInfo);
    }

    public ModernAppAdapter(List<AppInfo> apps, OnAppClickListener listener) {
        this.apps = apps;
        this.onAppClickListener = listener;
    }

    @NonNull
    @Override
    public AppViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_app_modern, parent, false);
        return new AppViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull AppViewHolder holder, int position) {
        AppInfo app = apps.get(position);
        holder.bind(app, position);
    }

    @Override
    public int getItemCount() {
        return apps.size();
    }

    public void updateApps(List<AppInfo> newApps) {
        final List<AppInfo> oldList = this.apps != null ? this.apps : new ArrayList<>();
        final List<AppInfo> newList = newApps != null ? newApps : new ArrayList<>();
        DiffUtil.DiffResult diffResult = DiffUtil.calculateDiff(new AppInfoDiffCallback(oldList, newList));
        this.apps = new ArrayList<>(newList);
        diffResult.dispatchUpdatesTo(this);
    }

    class AppViewHolder extends RecyclerView.ViewHolder {
        private FrameLayout iconContainer;
        private ImageView appIcon;
        private TextView appName;
        private View itemContainer;

        public AppViewHolder(@NonNull View itemView) {
            super(itemView);
            itemContainer = itemView;
            iconContainer = itemView.findViewById(R.id.iconContainer);
            appIcon = itemView.findViewById(R.id.appIcon);
            appName = itemView.findViewById(R.id.appName);

            setupClickListener();
            setupTouchAnimation();
            UiPolishUtils.applySquircleClip(iconContainer, 18f);
        }

        private void setupClickListener() {
            itemContainer.setOnClickListener(v -> {
                int position = getAdapterPosition();
                if (position != RecyclerView.NO_POSITION && onAppClickListener != null) {
                    AppInfo app = apps.get(position);
                    UiPolishUtils.performTapHaptic(v);
                    // Add click animation
                    animateClick(() -> onAppClickListener.onAppClick(app));
                }
            });
        }

        private void setupTouchAnimation() {
            itemContainer.setOnTouchListener((v, event) -> {
                switch (event.getAction()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        animateScale(0.95f);
                        break;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        animateScale(1.0f);
                        break;
                }
                return false;
            });
        }

        private void animateScale(float scale) {
            boolean isDark = AdvancedAnimationUtils.isDarkTheme(itemContainer);
            
            SpringAnimation scaleXAnimation = AdvancedAnimationUtils.createThemeAwareSpringAnimation(
                itemContainer, DynamicAnimation.SCALE_X, scale, isDark);
            SpringAnimation scaleYAnimation = AdvancedAnimationUtils.createThemeAwareSpringAnimation(
                itemContainer, DynamicAnimation.SCALE_Y, scale, isDark);
            
            scaleXAnimation.start();
            scaleYAnimation.start();
            
            // Add subtle glow effect on press
            if (scale < 1.0f) {
                ThemeManager themeManager = ThemeManager.getInstance(itemContainer.getContext());
                AdvancedAnimationUtils.animateGlowEffect(iconContainer, 
                    themeManager.getAccentColor(), isDark);
            } else {
                AdvancedAnimationUtils.stopGlowEffect(iconContainer);
            }
        }

        private void animateClick(Runnable onComplete) {
            // Scale down animation
            SpringAnimation scaleDownX = new SpringAnimation(itemContainer, DynamicAnimation.SCALE_X, 0.9f);
            SpringAnimation scaleDownY = new SpringAnimation(itemContainer, DynamicAnimation.SCALE_Y, 0.9f);
            
            SpringForce springForce = new SpringForce(0.9f)
                    .setStiffness(SPRING_STIFFNESS * 1.5f)
                    .setDampingRatio(SPRING_DAMPING);
            
            scaleDownX.setSpring(springForce);
            scaleDownY.setSpring(springForce);
            
            scaleDownX.addEndListener((animation, canceled, value, velocity) -> {
                if (!canceled) {
                    // Scale back up animation
                    SpringAnimation scaleUpX = new SpringAnimation(itemContainer, DynamicAnimation.SCALE_X, 1.0f);
                    SpringAnimation scaleUpY = new SpringAnimation(itemContainer, DynamicAnimation.SCALE_Y, 1.0f);
                    
                    SpringForce restoreSpringForce = new SpringForce(1.0f)
                            .setStiffness(SPRING_STIFFNESS)
                            .setDampingRatio(SPRING_DAMPING * 0.8f);
                    
                    scaleUpX.setSpring(restoreSpringForce);
                    scaleUpY.setSpring(restoreSpringForce);
                    
                    scaleUpX.addEndListener((anim, cancelled, val, vel) -> {
                        if (!cancelled && onComplete != null) {
                            onComplete.run();
                        }
                    });
                    
                    scaleUpX.start();
                    scaleUpY.start();
                }
            });
            
            scaleDownX.start();
            scaleDownY.start();
        }

        private void bind(AppInfo app, int position) {
            appName.setText(app.getLabel());
            
            // Use LRU-cached icon when available
            android.graphics.drawable.Drawable icon = IconCache.get(app.getPackageName());
            if (icon == null && app.getIcon() != null) {
                icon = app.getIcon();
                IconCache.put(app.getPackageName(), icon);
            }
            if (icon != null) {
                appIcon.setImageDrawable(icon);
                appIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            } else {
                appIcon.setImageResource(R.drawable.ic_default_app);
                appIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            }

            // Add staggered entrance animation
            animateEntrance(position);
        }

        private void animateEntrance(int position) {
            if (position <= lastAnimatedPosition) {
                itemContainer.setAlpha(1f);
                itemContainer.setTranslationY(0f);
                itemContainer.setScaleX(1f);
                itemContainer.setScaleY(1f);
                return;
            }
            lastAnimatedPosition = position;

            // Reset initial state
            itemContainer.setAlpha(0f);
            itemContainer.setTranslationY(40f);
            itemContainer.setScaleX(0.85f);
            itemContainer.setScaleY(0.85f);

            // Staggered animation capped for snappy scroll performance
            int delay = Math.min(position, 8) * 35;
            
            itemContainer.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(260)
                    .setStartDelay(delay)
                    .setInterpolator(new OvershootInterpolator(1.08f))
                    .start();
        }

        public void animateRemoval(Runnable onComplete) {
            itemContainer.animate()
                    .alpha(0f)
                    .scaleX(0.8f)
                    .scaleY(0.8f)
                    .translationY(-50f)
                    .setDuration(200)
                    .withEndAction(onComplete)
                    .start();
        }
    }
}