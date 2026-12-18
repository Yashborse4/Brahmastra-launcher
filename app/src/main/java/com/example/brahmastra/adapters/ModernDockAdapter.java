package com.example.brahmastra.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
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

public class ModernDockAdapter extends RecyclerView.Adapter<ModernDockAdapter.DockAppViewHolder> {

    private List<AppInfo> dockApps;
    private OnAppClickListener onAppClickListener;
    private static final float SPRING_STIFFNESS = 500f;
    private static final float SPRING_DAMPING = 0.6f;

    public interface OnAppClickListener {
        void onAppClick(AppInfo appInfo);
    }

    public ModernDockAdapter(List<AppInfo> dockApps, OnAppClickListener listener) {
        this.dockApps = dockApps;
        this.onAppClickListener = listener;
    }

    @NonNull
    @Override
    public DockAppViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_dock_app, parent, false);
        return new DockAppViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull DockAppViewHolder holder, int position) {
        AppInfo app = dockApps.get(position);
        holder.bind(app, position);
    }

    @Override
    public int getItemCount() {
        return dockApps.size();
    }

    public void updateDockApps(List<AppInfo> newDockApps) {
        final List<AppInfo> oldList = this.dockApps != null ? this.dockApps : new ArrayList<>();
        final List<AppInfo> newList = newDockApps != null ? newDockApps : new ArrayList<>();
        DiffUtil.DiffResult diffResult = DiffUtil.calculateDiff(new AppInfoDiffCallback(oldList, newList));
        this.dockApps = new ArrayList<>(newList);
        diffResult.dispatchUpdatesTo(this);
    }

    class DockAppViewHolder extends RecyclerView.ViewHolder {
        private CardView dockIconContainer;
        private ImageView dockAppIcon;
        private TextView badgeCount;
        private View itemContainer;

        public DockAppViewHolder(@NonNull View itemView) {
            super(itemView);
            itemContainer = itemView;
            dockIconContainer = itemView.findViewById(R.id.dockIconContainer);
            dockAppIcon = itemView.findViewById(R.id.dockAppIcon);
            badgeCount = itemView.findViewById(R.id.badgeCount);

            setupClickListener();
            setupTouchAnimation();
            UiPolishUtils.applySquircleClip(dockIconContainer, 18f);
        }

        private void setupClickListener() {
            itemContainer.setOnClickListener(v -> {
                int position = getAdapterPosition();
                if (position != RecyclerView.NO_POSITION && onAppClickListener != null) {
                    AppInfo app = dockApps.get(position);
                    UiPolishUtils.performTapHaptic(v);
                    // Add click animation with more bounce for dock items
                    animateClick(() -> onAppClickListener.onAppClick(app));
                }
            });
        }

        private void setupTouchAnimation() {
            itemContainer.setOnTouchListener((v, event) -> {
                switch (event.getAction()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        animateScale(0.9f);
                        animateElevation(12f);
                        break;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        animateScale(1.0f);
                        animateElevation(3f);
                        break;
                }
                return false;
            });
        }

        private void animateScale(float scale) {
            boolean isDark = AdvancedAnimationUtils.isDarkTheme(dockIconContainer);
            
            SpringAnimation scaleXAnimation = AdvancedAnimationUtils.createThemeAwareSpringAnimation(
                dockIconContainer, DynamicAnimation.SCALE_X, scale, isDark);
            SpringAnimation scaleYAnimation = AdvancedAnimationUtils.createThemeAwareSpringAnimation(
                dockIconContainer, DynamicAnimation.SCALE_Y, scale, isDark);
            
            scaleXAnimation.start();
            scaleYAnimation.start();
            
            // Enhanced glow effect for dock items
            if (scale < 1.0f) {
                ThemeManager themeManager = ThemeManager.getInstance(dockIconContainer.getContext());
                int glowColor = isDark ? themeManager.getThemeColor(R.color.primary, R.color.neon_accent) : 
                                        themeManager.getPrimaryColor();
                AdvancedAnimationUtils.animateGlowEffect(dockIconContainer, glowColor, isDark);
            } else {
                AdvancedAnimationUtils.stopGlowEffect(dockIconContainer);
            }
        }

        private void animateElevation(float elevation) {
            // Fix crash #4: TRANSLATION_Z requires API 28+
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                SpringAnimation elevationAnimation = new SpringAnimation(dockIconContainer, DynamicAnimation.TRANSLATION_Z, elevation);
                SpringForce springForce = new SpringForce(elevation)
                        .setStiffness(SPRING_STIFFNESS * 0.8f)
                        .setDampingRatio(SPRING_DAMPING);
                
                elevationAnimation.setSpring(springForce);
                elevationAnimation.start();
            } else {
                // Fallback for API < 28: use standard elevation
                dockIconContainer.setCardElevation(elevation);
            }
        }

        private void animateClick(Runnable onComplete) {
            // More pronounced click animation for dock items
            SpringAnimation scaleDownX = new SpringAnimation(dockIconContainer, DynamicAnimation.SCALE_X, 0.85f);
            SpringAnimation scaleDownY = new SpringAnimation(dockIconContainer, DynamicAnimation.SCALE_Y, 0.85f);
            
            SpringForce springForce = new SpringForce(0.85f)
                    .setStiffness(SPRING_STIFFNESS * 2f)
                    .setDampingRatio(SPRING_DAMPING);
            
            scaleDownX.setSpring(springForce);
            scaleDownY.setSpring(springForce);
            
            scaleDownX.addEndListener((animation, canceled, value, velocity) -> {
                if (!canceled) {
                    // Scale back up with overshoot
                    SpringAnimation scaleUpX = new SpringAnimation(dockIconContainer, DynamicAnimation.SCALE_X, 1.0f);
                    SpringAnimation scaleUpY = new SpringAnimation(dockIconContainer, DynamicAnimation.SCALE_Y, 1.0f);
                    
                    SpringForce restoreSpringForce = new SpringForce(1.0f)
                            .setStiffness(SPRING_STIFFNESS)
                            .setDampingRatio(SPRING_DAMPING * 0.6f); // Lower damping for more bounce
                    
                    scaleUpX.setSpring(restoreSpringForce);
                    scaleUpY.setSpring(restoreSpringForce);
                    
                    scaleUpX.addEndListener((anim, cancelled, val, vel) -> {
                        if (!cancelled && onComplete != null) {
                            // Add a small delay for better visual feedback
                            itemContainer.postDelayed(onComplete, 100);
                        }
                    });
                    
                    scaleUpX.start();
                    scaleUpY.start();
                }
            });
            
            scaleDownX.start();
            scaleDownY.start();
        }

        public void bind(AppInfo app, int position) {
            if (app.getIcon() != null) {
                dockAppIcon.setImageDrawable(app.getIcon());
            } else {
                dockAppIcon.setImageResource(R.drawable.ic_default_app);
            }

            // Hide badge for now (can be implemented later for notification counts)
            badgeCount.setVisibility(View.GONE);

            // Add staggered entrance animation for dock items
            animateEntrance(position);
        }

        private void animateEntrance(int position) {
            // Reset initial state
            dockIconContainer.setAlpha(0f);
            dockIconContainer.setTranslationY(100f);
            dockIconContainer.setScaleX(0.5f);
            dockIconContainer.setScaleY(0.5f);

            // Staggered animation with shorter delay for dock items
            int delay = position * 80; // 80ms delay between dock items
            
            dockIconContainer.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(400)
                    .setStartDelay(delay)
                    .setInterpolator(new OvershootInterpolator(1.5f)) // More bounce for dock items
                    .start();
        }

        public void animateRemoval(Runnable onComplete) {
            dockIconContainer.animate()
                    .alpha(0f)
                    .scaleX(0.5f)
                    .scaleY(0.5f)
                    .translationY(100f)
                    .setDuration(250)
                    .withEndAction(onComplete)
                    .start();
        }

        public void animateAddition() {
            // Special animation for when new items are added to dock
            dockIconContainer.setAlpha(0f);
            dockIconContainer.setScaleX(0.3f);
            dockIconContainer.setScaleY(0.3f);
            
            dockIconContainer.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(350)
                    .setInterpolator(new OvershootInterpolator(2.0f))
                    .start();
        }
    }
}