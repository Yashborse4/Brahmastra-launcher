package com.example.brahmastra.adapters;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.R;
import com.example.brahmastra.models.AppInfo;
import com.example.brahmastra.utils.AdvancedAnimationUtils;
import com.example.brahmastra.utils.IconCache;
import com.example.brahmastra.utils.IconShapeHelper;
import com.example.brahmastra.utils.LauncherPreferences;
import com.example.brahmastra.utils.ThemedIconHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class ModernDockAdapter extends RecyclerView.Adapter<ModernDockAdapter.DockAppViewHolder> {

    private List<AppInfo> dockApps;
    private final OnAppClickListener onAppClickListener;
    @Nullable
    private OnAppLongClickListener onAppLongClickListener;
    private int lastAnimatedPosition = -1;
    private int recyclerWidthPx = 0;
    @Nullable
    private Context attachedContext;
    @Nullable
    private RecyclerView attachedRecyclerView;

    private final View.OnLayoutChangeListener layoutChangeListener =
            (v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                int newWidth = (right - left) - v.getPaddingLeft() - v.getPaddingRight();
                if (newWidth > 0 && newWidth != recyclerWidthPx) {
                    recyclerWidthPx = newWidth;
                    v.post(() -> {
                        int count = getItemCount();
                        if (count > 0) {
                            notifyItemRangeChanged(0, count);
                        }
                    });
                }
            };

    public interface OnAppClickListener {
        void onAppClick(AppInfo appInfo);
    }

    public interface OnAppLongClickListener {
        void onAppLongClick(AppInfo appInfo, View anchorView);
    }

    public ModernDockAdapter(List<AppInfo> dockApps, OnAppClickListener listener) {
        this.dockApps = dockApps != null ? new ArrayList<>(dockApps) : new ArrayList<>();
        this.onAppClickListener = listener;
    }

    public void setOnAppLongClickListener(@Nullable OnAppLongClickListener listener) {
        this.onAppLongClickListener = listener;
    }

    public void refreshAppearance() {
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public DockAppViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        this.attachedContext = parent.getContext();
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_dock_app, parent, false);
        applyEvenSlotWidth(view, parent);
        return new DockAppViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull DockAppViewHolder holder, int position) {
        if (attachedRecyclerView != null) {
            applyEvenSlotWidth(holder.itemView, attachedRecyclerView);
        }
        AppInfo app = dockApps.get(position);
        holder.bind(app, position);
    }

    @Override
    public void onAttachedToRecyclerView(@NonNull RecyclerView recyclerView) {
        super.onAttachedToRecyclerView(recyclerView);
        this.attachedRecyclerView = recyclerView;
        this.attachedContext = recyclerView.getContext();
        int available = recyclerView.getWidth() - recyclerView.getPaddingLeft() - recyclerView.getPaddingRight();
        if (available > 0) {
            recyclerWidthPx = available;
        }
        recyclerView.addOnLayoutChangeListener(layoutChangeListener);
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView recyclerView) {
        recyclerView.removeOnLayoutChangeListener(layoutChangeListener);
        this.attachedRecyclerView = null;
        super.onDetachedFromRecyclerView(recyclerView);
    }

    @Override
    public void onViewRecycled(@NonNull DockAppViewHolder holder) {
        holder.cancelAnimations();
        super.onViewRecycled(holder);
    }

    @Override
    public int getItemCount() {
        return dockApps.size();
    }

    public void updateDockApps(List<AppInfo> newDockApps) {
        final List<AppInfo> oldList = this.dockApps != null ? new ArrayList<>(this.dockApps) : new ArrayList<>();
        final List<AppInfo> newList = new ArrayList<>();
        if (newDockApps != null) {
            boolean filterByWhitelist = attachedContext != null && !AppConfig.isShowAllAppsEnabled(attachedContext);
            Set<String> allowed = filterByWhitelist ? AppConfig.getEffectiveAllowedPackages(attachedContext) : null;
            String selfPkg = attachedContext != null ? attachedContext.getPackageName() : null;
            for (AppInfo app : newDockApps) {
                if (app == null) continue;
                String pkg = app.getPackageName();
                if (!filterByWhitelist || (pkg != null && (pkg.equals(selfPkg) || (allowed != null && allowed.contains(pkg))))) {
                    newList.add(app);
                    if (newList.size() >= LauncherPreferences.MAX_DOCK_SLOTS) {
                        break;
                    }
                }
            }
        }
        DiffUtil.DiffResult diffResult = DiffUtil.calculateDiff(new AppInfoDiffCallback(oldList, newList));
        this.dockApps = newList;
        diffResult.dispatchUpdatesTo(this);
    }

    private void applyEvenSlotWidth(@NonNull View itemView, @NonNull ViewGroup parent) {
        int count = Math.max(1, getItemCount());
        int parentWidth = recyclerWidthPx > 0
                ? recyclerWidthPx
                : parent.getWidth() - parent.getPaddingLeft() - parent.getPaddingRight();
        if (parentWidth <= 0) {
            parentWidth = parent.getResources().getDisplayMetrics().widthPixels
                    - Math.round(64f * parent.getResources().getDisplayMetrics().density);
        }
        int minWidth = Math.round(56f * itemView.getResources().getDisplayMetrics().density);
        int slotWidth = Math.max(minWidth, parentWidth / count);

        ViewGroup.LayoutParams lp = itemView.getLayoutParams();
        if (lp == null) {
            lp = new RecyclerView.LayoutParams(slotWidth, ViewGroup.LayoutParams.MATCH_PARENT);
            itemView.setLayoutParams(lp);
        } else if (lp.width != slotWidth) {
            lp.width = slotWidth;
            itemView.setLayoutParams(lp);
        }
    }

    class DockAppViewHolder extends RecyclerView.ViewHolder {
        private final FrameLayout dockIconContainer;
        private final ImageView dockAppIcon;
        private final TextView badgeCount;
        private final View itemContainer;
        private SpringAnimation scaleXSpring;
        private SpringAnimation scaleYSpring;
        private SpringAnimation translationYSpring;
        private SpringAnimation alphaSpring;
        private Runnable pendingEntranceRunnable;
        private String lastAppliedShape = "";

        public DockAppViewHolder(@NonNull View itemView) {
            super(itemView);
            itemContainer = itemView;
            dockIconContainer = itemView.findViewById(R.id.dockIconContainer);
            dockAppIcon = itemView.findViewById(R.id.dockAppIcon);
            badgeCount = itemView.findViewById(R.id.badgeCount);

            setupClickListener();
            setupLongClickListener();
            setupTouchAnimation();
            applyCurrentShape();
        }

        private void applyCurrentShape() {
            String shape = LauncherPreferences.getInstance(itemContainer.getContext()).getIconShape();
            if (!shape.equals(lastAppliedShape)) {
                lastAppliedShape = shape;
                IconShapeHelper.applyIconShape(dockIconContainer, shape);
            }
        }

        private void setupClickListener() {
            itemContainer.setOnClickListener(v -> {
                int position = getBindingAdapterPosition();
                if (position != RecyclerView.NO_POSITION && position < dockApps.size() && onAppClickListener != null) {
                    AppInfo app = dockApps.get(position);
                    AdvancedAnimationUtils.performReleaseConfirmHaptic(v);
                    animateScale(1.0f, false);
                    onAppClickListener.onAppClick(app);
                }
            });
        }

        private void setupLongClickListener() {
            itemContainer.setOnLongClickListener(v -> {
                int position = getBindingAdapterPosition();
                if (position != RecyclerView.NO_POSITION && position < dockApps.size() && onAppLongClickListener != null) {
                    v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    animateScale(1.0f, false);
                    onAppLongClickListener.onAppLongClick(dockApps.get(position), dockIconContainer);
                    return true;
                }
                return false;
            });
        }

        @SuppressLint("ClickableViewAccessibility")
        private void setupTouchAnimation() {
            itemContainer.setOnTouchListener((v, event) -> {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        AdvancedAnimationUtils.performPressHaptic(v);
                        animateScale(AdvancedAnimationUtils.PIXEL_PRESS_SCALE, true);
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        animateScale(1.0f, false);
                        break;
                }
                return false;
            });
        }

        private void animateScale(float targetScale, boolean isPress) {
            float speedMultiplier = LauncherPreferences.getInstance(itemContainer.getContext())
                    .getAnimationSpeedMultiplier();
            if (speedMultiplier <= 0.01f) {
                dockIconContainer.setScaleX(targetScale);
                dockIconContainer.setScaleY(targetScale);
                return;
            }
            float stiffness = isPress
                    ? AdvancedAnimationUtils.PIXEL_SPATIAL_PRESS_STIFFNESS
                    : AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_STIFFNESS;
            float damping = isPress
                    ? AdvancedAnimationUtils.PIXEL_SPATIAL_PRESS_DAMPING
                    : AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_DAMPING;

            scaleXSpring = AdvancedAnimationUtils.animateSpringTo(
                    scaleXSpring, dockIconContainer, DynamicAnimation.SCALE_X, targetScale, stiffness, damping);
            scaleYSpring = AdvancedAnimationUtils.animateSpringTo(
                    scaleYSpring, dockIconContainer, DynamicAnimation.SCALE_Y, targetScale, stiffness, damping);
        }

        private void cancelAnimations() {
            if (pendingEntranceRunnable != null) {
                dockIconContainer.removeCallbacks(pendingEntranceRunnable);
                pendingEntranceRunnable = null;
            }
            dockIconContainer.animate().cancel();
            if (scaleXSpring != null) scaleXSpring.cancel();
            if (scaleYSpring != null) scaleYSpring.cancel();
            if (translationYSpring != null) translationYSpring.cancel();
            if (alphaSpring != null) alphaSpring.cancel();
        }

        public void bind(AppInfo app, int position) {
            cancelAnimations();
            applyCurrentShape();

            Context ctx = itemContainer.getContext();
            Drawable rawIcon = IconCache.get(app.getPackageName());
            if (rawIcon == null && app.getIcon() != null) {
                rawIcon = app.getIcon();
                IconCache.put(app.getPackageName(), rawIcon);
            }
            Drawable displayIcon = ThemedIconHelper.getThemedOrStandardIcon(ctx, app.getPackageName(), rawIcon);
            if (displayIcon != null) {
                dockAppIcon.setImageDrawable(displayIcon);
                dockAppIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            } else {
                dockAppIcon.setImageResource(R.drawable.ic_default_app);
                dockAppIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            }

            badgeCount.setVisibility(View.GONE);
            animateEntrance(position);
        }

        private void animateEntrance(int position) {
            float speedMultiplier = LauncherPreferences.getInstance(itemContainer.getContext())
                    .getAnimationSpeedMultiplier();
            if (speedMultiplier <= 0.01f || position <= lastAnimatedPosition) {
                lastAnimatedPosition = Math.max(lastAnimatedPosition, position);
                dockIconContainer.setAlpha(1f);
                dockIconContainer.setTranslationY(0f);
                dockIconContainer.setScaleX(1f);
                dockIconContainer.setScaleY(1f);
                return;
            }
            lastAnimatedPosition = position;

            float density = dockIconContainer.getResources().getDisplayMetrics().density;
            dockIconContainer.setAlpha(0f);
            dockIconContainer.setTranslationY(24f * density);
            dockIconContainer.setScaleX(AdvancedAnimationUtils.PIXEL_PRESS_SCALE);
            dockIconContainer.setScaleY(AdvancedAnimationUtils.PIXEL_PRESS_SCALE);

            long delayMs = Math.round(Math.min(position * 22L, 180L) * speedMultiplier);
            pendingEntranceRunnable = () -> {
                pendingEntranceRunnable = null;
                alphaSpring = AdvancedAnimationUtils.animateSpringTo(
                        alphaSpring, dockIconContainer, DynamicAnimation.ALPHA, 1f,
                        AdvancedAnimationUtils.PIXEL_EFFECTS_DEFAULT_STIFFNESS,
                        AdvancedAnimationUtils.PIXEL_EFFECTS_DAMPING);
                translationYSpring = AdvancedAnimationUtils.animateSpringTo(
                        translationYSpring, dockIconContainer, DynamicAnimation.TRANSLATION_Y, 0f,
                        AdvancedAnimationUtils.PIXEL_SPATIAL_DEFAULT_STIFFNESS,
                        AdvancedAnimationUtils.PIXEL_SPATIAL_DEFAULT_DAMPING);
                scaleXSpring = AdvancedAnimationUtils.animateSpringTo(
                        scaleXSpring, dockIconContainer, DynamicAnimation.SCALE_X, 1f,
                        AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_STIFFNESS,
                        AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_DAMPING);
                scaleYSpring = AdvancedAnimationUtils.animateSpringTo(
                        scaleYSpring, dockIconContainer, DynamicAnimation.SCALE_Y, 1f,
                        AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_STIFFNESS,
                        AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_DAMPING);
            };
            dockIconContainer.postDelayed(pendingEntranceRunnable, delayMs);
        }

        public void animateRemoval(Runnable onComplete) {
            cancelAnimations();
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
            cancelAnimations();
            dockIconContainer.setAlpha(0f);
            dockIconContainer.setScaleX(0.6f);
            dockIconContainer.setScaleY(0.6f);

            alphaSpring = AdvancedAnimationUtils.animateSpringTo(
                    alphaSpring, dockIconContainer, DynamicAnimation.ALPHA, 1f,
                    AdvancedAnimationUtils.PIXEL_EFFECTS_DEFAULT_STIFFNESS,
                    AdvancedAnimationUtils.PIXEL_EFFECTS_DAMPING);
            scaleXSpring = AdvancedAnimationUtils.animateSpringTo(
                    scaleXSpring, dockIconContainer, DynamicAnimation.SCALE_X, 1f,
                    AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_STIFFNESS,
                    AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_DAMPING);
            scaleYSpring = AdvancedAnimationUtils.animateSpringTo(
                    scaleYSpring, dockIconContainer, DynamicAnimation.SCALE_Y, 1f,
                    AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_STIFFNESS,
                    AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_DAMPING);
        }
    }
}
