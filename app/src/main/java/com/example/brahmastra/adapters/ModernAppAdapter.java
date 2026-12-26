package com.example.brahmastra.adapters;

import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Point;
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
import com.example.brahmastra.services.LauncherNotificationListenerService;
import com.example.brahmastra.utils.AdvancedAnimationUtils;
import com.example.brahmastra.utils.IconCache;
import com.example.brahmastra.utils.IconShapeHelper;
import com.example.brahmastra.utils.LauncherPreferences;
import com.example.brahmastra.utils.ThemeHelper;
import com.example.brahmastra.utils.ThemedIconHelper;
import com.example.brahmastra.utils.WidgetStyleHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public class ModernAppAdapter extends RecyclerView.Adapter<ModernAppAdapter.AppViewHolder> {

    private List<AppInfo> apps;
    private final OnAppClickListener onAppClickListener;
    @Nullable
    private OnAppLongClickListener onAppLongClickListener;
    @Nullable
    private OnAppDragStartListener onAppDragStartListener;

    private int lastAnimatedPosition = -1;
    private boolean isScrolling = false;
    private boolean hasUserScrolled = false;
    private boolean showLabels = true;
    private boolean useWallpaperOverlayText = false;
    private boolean useLightOverlayText = true;
    private int itemVerticalPaddingDp = 8;
    private int itemHorizontalPaddingDp = 6;
    @Nullable
    private Context attachedContext;
    private float cachedDensity = 0f;
    private int cachedOnSurfaceColor = 0;
    private boolean hasCachedOnSurface = false;
    private String cachedIconShape = "";
    private int cachedIconSizePx = 0;
    @Nullable
    private android.graphics.Typeface cachedLabelTypeface;
    private float cachedSpeedMultiplier = 1.0f;

    private final RecyclerView.OnScrollListener scrollListener = new RecyclerView.OnScrollListener() {
        @Override
        public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
            isScrolling = (newState != RecyclerView.SCROLL_STATE_IDLE);
            if (isScrolling) {
                hasUserScrolled = true;
            }
        }
    };

    public interface OnAppClickListener {
        void onAppClick(AppInfo appInfo);
    }

    public interface OnAppLongClickListener {
        void onAppLongClick(AppInfo appInfo, View anchorView);
    }

    public interface OnAppDragStartListener {
        void onAppDragStart(@NonNull AppInfo appInfo, @NonNull View iconView);
    }

    /**
     * Lightweight drag payload carrying no View or Activity references.
     */
    public static final class DragPayload {
        @NonNull public final String packageName;
        public final boolean fromDrawer;
        public final int sourcePage;

        public DragPayload(@NonNull String packageName, boolean fromDrawer, int sourcePage) {
            this.packageName = packageName;
            this.fromDrawer = fromDrawer;
            this.sourcePage = sourcePage;
        }
    }

    /**
     * Scaled icon drag shadow so the lifted icon floats cleanly above the home canvas.
     */
    public static final class ScaledIconShadowBuilder extends View.DragShadowBuilder {
        private static final float SHADOW_SCALE = 1.15f;

        public ScaledIconShadowBuilder(@NonNull View view) {
            super(view);
        }

        @Override
        public void onProvideShadowMetrics(@NonNull Point outShadowSize, @NonNull Point outShadowTouchPoint) {
            View v = getView();
            if (v == null) {
                super.onProvideShadowMetrics(outShadowSize, outShadowTouchPoint);
                return;
            }
            int w = Math.max(1, Math.round(v.getWidth() * SHADOW_SCALE));
            int h = Math.max(1, Math.round(v.getHeight() * SHADOW_SCALE));
            outShadowSize.set(w, h);
            outShadowTouchPoint.set(w / 2, h / 2);
        }

        @Override
        public void onDrawShadow(@NonNull Canvas canvas) {
            canvas.save();
            canvas.scale(SHADOW_SCALE, SHADOW_SCALE);
            super.onDrawShadow(canvas);
            canvas.restore();
        }
    }

    public ModernAppAdapter(List<AppInfo> apps, OnAppClickListener listener) {
        this.apps = apps != null ? new ArrayList<>(apps) : new ArrayList<>();
        this.onAppClickListener = listener;
        setHasStableIds(true);
    }

    @Override
    public long getItemId(int position) {
        if (position < 0 || position >= apps.size()) {
            return RecyclerView.NO_ID;
        }
        String pkg = apps.get(position).getPackageName();
        return pkg != null ? (pkg.hashCode() & 0xffffffffL) : RecyclerView.NO_ID;
    }

    public void setOnAppLongClickListener(@Nullable OnAppLongClickListener listener) {
        this.onAppLongClickListener = listener;
    }

    public void setOnAppDragStartListener(@Nullable OnAppDragStartListener listener) {
        this.onAppDragStartListener = listener;
    }

    public void setShowLabels(boolean showLabels) {
        if (this.showLabels != showLabels) {
            this.showLabels = showLabels;
            if (!apps.isEmpty()) {
                notifyItemRangeChanged(0, apps.size());
            }
        }
    }

    public void setUseWallpaperOverlayText(boolean onWallpaper, boolean useLightText) {
        if (this.useWallpaperOverlayText != onWallpaper || this.useLightOverlayText != useLightText) {
            this.useWallpaperOverlayText = onWallpaper;
            this.useLightOverlayText = useLightText;
            if (!apps.isEmpty()) {
                notifyItemRangeChanged(0, apps.size());
            }
        }
    }

    public void setGridItemPaddingDp(int horizontalDp, int verticalDp) {
        int newH = Math.max(2, horizontalDp);
        int newV = Math.max(4, verticalDp);
        if (this.itemHorizontalPaddingDp != newH || this.itemVerticalPaddingDp != newV) {
            this.itemHorizontalPaddingDp = newH;
            this.itemVerticalPaddingDp = newV;
            if (!apps.isEmpty()) {
                notifyItemRangeChanged(0, apps.size());
            }
        }
    }

    public void refreshAppearance() {
        refreshCachedMetrics(attachedContext);
        if (!apps.isEmpty()) {
            notifyItemRangeChanged(0, apps.size());
        }
    }

    /**
     * Applies all appearance flags in one call, notifying only when any flag changed.
     */
    public void configureAppearance(boolean onWallpaper, boolean useLightText, boolean showLabels) {
        boolean changed = this.useWallpaperOverlayText != onWallpaper
                || this.useLightOverlayText != useLightText
                || this.showLabels != showLabels;
        this.useWallpaperOverlayText = onWallpaper;
        this.useLightOverlayText = useLightText;
        this.showLabels = showLabels;
        refreshCachedMetrics(attachedContext);
        if (changed && !apps.isEmpty()) {
            notifyItemRangeChanged(0, apps.size());
        }
    }

    private void refreshCachedMetrics(@Nullable Context ctx) {
        if (ctx == null) {
            return;
        }
        cachedDensity = ctx.getResources().getDisplayMetrics().density;
        cachedOnSurfaceColor = ThemeHelper.resolveColorAttr(
                ctx, com.google.android.material.R.attr.colorOnSurface, 0xFFE3E3E3);
        hasCachedOnSurface = true;
        LauncherPreferences prefs = LauncherPreferences.getInstance(ctx);
        cachedIconShape = prefs.getIconShape();
        cachedIconSizePx = Math.round(52f * cachedDensity * WidgetStyleHelper.resolveIconSizeScale(prefs.getIconSize()));
        cachedLabelTypeface = WidgetStyleHelper.resolveTypeface(prefs.getLabelFont());
        cachedSpeedMultiplier = prefs.getAnimationSpeedMultiplier();
    }

    @NonNull
    @Override
    public AppViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        this.attachedContext = parent.getContext();
        if (cachedDensity <= 0f || !hasCachedOnSurface) {
            refreshCachedMetrics(this.attachedContext);
        }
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
    public void onAttachedToRecyclerView(@NonNull RecyclerView recyclerView) {
        super.onAttachedToRecyclerView(recyclerView);
        this.attachedContext = recyclerView.getContext();
        refreshCachedMetrics(this.attachedContext);
        recyclerView.addOnScrollListener(scrollListener);
    }

    @Override
    public void onDetachedFromRecyclerView(@NonNull RecyclerView recyclerView) {
        recyclerView.removeOnScrollListener(scrollListener);
        super.onDetachedFromRecyclerView(recyclerView);
    }

    @Override
    public void onViewRecycled(@NonNull AppViewHolder holder) {
        holder.cancelAnimations();
        holder.itemView.setScaleX(1f);
        holder.itemView.setScaleY(1f);
        holder.itemView.setAlpha(1f);
        holder.itemView.setTranslationY(0f);
        super.onViewRecycled(holder);
    }

    @Override
    public int getItemCount() {
        return apps.size();
    }

    /**
     * Returns a snapshot of the exact apps currently displayed by this adapter.
     */
    @NonNull
    public List<AppInfo> getDisplayedApps() {
        return new ArrayList<>(apps);
    }

    public void updateApps(List<AppInfo> newApps) {
        final List<AppInfo> oldList = this.apps != null ? new ArrayList<>(this.apps) : new ArrayList<>();
        final List<AppInfo> newList = new ArrayList<>();
        if (newApps != null) {
            boolean filterByWhitelist = attachedContext != null && !AppConfig.isShowAllAppsEnabled(attachedContext);
            Set<String> allowed = filterByWhitelist ? AppConfig.getEffectiveAllowedPackages(attachedContext) : null;
            String selfPkg = attachedContext != null ? attachedContext.getPackageName() : null;
            for (AppInfo app : newApps) {
                if (app == null) continue;
                String pkg = app.getPackageName();
                if (!filterByWhitelist || (pkg != null && (pkg.equals(selfPkg) || (allowed != null && allowed.contains(pkg))))) {
                    newList.add(app);
                }
            }
        }
        DiffUtil.DiffResult diffResult = DiffUtil.calculateDiff(new AppInfoDiffCallback(oldList, newList));
        this.apps = newList;
        diffResult.dispatchUpdatesTo(this);
    }

    public boolean moveItem(int fromPosition, int toPosition) {
        if (fromPosition < 0 || toPosition < 0
                || fromPosition >= apps.size() || toPosition >= apps.size()
                || fromPosition == toPosition) {
            return false;
        }
        if (fromPosition < toPosition) {
            for (int i = fromPosition; i < toPosition; i++) {
                Collections.swap(apps, i, i + 1);
            }
        } else {
            for (int i = fromPosition; i > toPosition; i--) {
                Collections.swap(apps, i, i - 1);
            }
        }
        notifyItemMoved(fromPosition, toPosition);
        return true;
    }

    @NonNull
    public List<AppInfo> getAppsSnapshot() {
        return new ArrayList<>(apps);
    }

    class AppViewHolder extends RecyclerView.ViewHolder {
        private final FrameLayout iconContainer;
        private final ImageView appIcon;
        private final View notificationBadgeDot;
        private final TextView appName;
        private final View itemContainer;
        private SpringAnimation scaleXSpring;
        private SpringAnimation scaleYSpring;
        private SpringAnimation translationYSpring;
        private SpringAnimation alphaSpring;
        private Runnable pendingEntranceRunnable;
        private String lastAppliedShape = "";

        public AppViewHolder(@NonNull View itemView) {
            super(itemView);
            itemContainer = itemView;
            iconContainer = itemView.findViewById(R.id.iconContainer);
            appIcon = itemView.findViewById(R.id.appIcon);
            notificationBadgeDot = itemView.findViewById(R.id.notificationBadgeDot);
            appName = itemView.findViewById(R.id.appName);

            setupClickListener();
            setupLongClickListener();
            setupTouchAnimation();
            applyCurrentShape();
        }

        private void applyCurrentShape() {
            String shape = !cachedIconShape.isEmpty()
                    ? cachedIconShape
                    : LauncherPreferences.getInstance(itemContainer.getContext()).getIconShape();
            if (!shape.equals(lastAppliedShape)) {
                lastAppliedShape = shape;
                IconShapeHelper.applyIconShape(iconContainer, shape);
            }
        }

        private void setupClickListener() {
            itemContainer.setOnClickListener(v -> {
                int position = getBindingAdapterPosition();
                if (position != RecyclerView.NO_POSITION && position < apps.size() && onAppClickListener != null) {
                    AppInfo app = apps.get(position);
                    AdvancedAnimationUtils.performReleaseConfirmHaptic(v);
                    animateScale(1.0f, false);
                    onAppClickListener.onAppClick(app);
                }
            });
        }

        private void setupLongClickListener() {
            itemContainer.setOnLongClickListener(v -> {
                int position = getBindingAdapterPosition();
                if (position == RecyclerView.NO_POSITION || position >= apps.size()) {
                    return false;
                }
                AppInfo app = apps.get(position);
                if (onAppDragStartListener != null) {
                    v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    animateScale(1.0f, false);
                    onAppDragStartListener.onAppDragStart(app, iconContainer);
                    return true;
                }
                if (onAppLongClickListener != null) {
                    v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    animateScale(1.0f, false);
                    onAppLongClickListener.onAppLongClick(app, iconContainer);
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
            float speedMultiplier = cachedSpeedMultiplier;
            if (speedMultiplier <= 0.01f) {
                itemContainer.setScaleX(targetScale);
                itemContainer.setScaleY(targetScale);
                return;
            }
            float stiffness = isPress
                    ? AdvancedAnimationUtils.PIXEL_SPATIAL_PRESS_STIFFNESS
                    : AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_STIFFNESS;
            float damping = isPress
                    ? AdvancedAnimationUtils.PIXEL_SPATIAL_PRESS_DAMPING
                    : AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_DAMPING;

            scaleXSpring = AdvancedAnimationUtils.animateSpringTo(
                    scaleXSpring, itemContainer, DynamicAnimation.SCALE_X, targetScale, stiffness, damping);
            scaleYSpring = AdvancedAnimationUtils.animateSpringTo(
                    scaleYSpring, itemContainer, DynamicAnimation.SCALE_Y, targetScale, stiffness, damping);
        }

        private void cancelAnimations() {
            if (pendingEntranceRunnable != null) {
                itemContainer.removeCallbacks(pendingEntranceRunnable);
                pendingEntranceRunnable = null;
            }
            itemContainer.animate().cancel();
            if (scaleXSpring != null) scaleXSpring.cancel();
            if (scaleYSpring != null) scaleYSpring.cancel();
            if (translationYSpring != null) translationYSpring.cancel();
            if (alphaSpring != null) alphaSpring.cancel();
        }

        private void bind(AppInfo app, int position) {
            cancelAnimations();
            applyCurrentShape();

            Context ctx = itemContainer.getContext();
            float density = cachedDensity > 0f ? cachedDensity : ctx.getResources().getDisplayMetrics().density;
            int hPad = Math.round(itemHorizontalPaddingDp * density);
            int vPad = Math.round(itemVerticalPaddingDp * density);
            if (itemContainer.getPaddingLeft() != hPad || itemContainer.getPaddingTop() != vPad) {
                itemContainer.setPadding(hPad, vPad, hPad, vPad);
            }

            appName.setText(app.getLabel());
            if (notificationBadgeDot != null) {
                boolean hasBadge = app.getPackageName() != null
                        && LauncherNotificationListenerService.hasBadge(app.getPackageName());
                notificationBadgeDot.setVisibility(hasBadge ? View.VISIBLE : View.GONE);
            }
            if (cachedLabelTypeface != null && appName.getTypeface() != cachedLabelTypeface) {
                appName.setTypeface(cachedLabelTypeface);
            }
            if (cachedIconSizePx > 0) {
                ViewGroup.LayoutParams lp = iconContainer.getLayoutParams();
                if (lp != null && (lp.width != cachedIconSizePx || lp.height != cachedIconSizePx)) {
                    lp.width = cachedIconSizePx;
                    lp.height = cachedIconSizePx;
                    iconContainer.setLayoutParams(lp);
                }
            }
            appName.setVisibility(showLabels ? View.VISIBLE : View.GONE);
            if (useWallpaperOverlayText) {
                appName.setTextColor(useLightOverlayText ? Color.WHITE : 0xFF1F1F1F);
                appName.setShadowLayer(
                        useLightOverlayText ? 3f : 0f,
                        0f,
                        useLightOverlayText ? 1f : 0f,
                        useLightOverlayText ? 0x80000000 : Color.TRANSPARENT
                );
            } else {
                int onSurface = hasCachedOnSurface
                        ? cachedOnSurfaceColor
                        : ThemeHelper.resolveColorAttr(
                                ctx, com.google.android.material.R.attr.colorOnSurface, 0xFFE3E3E3);
                appName.setTextColor(onSurface);
                appName.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
            }

            Drawable rawIcon = IconCache.get(app.getPackageName());
            if (rawIcon == null && app.getIcon() != null) {
                rawIcon = app.getIcon();
                IconCache.put(app.getPackageName(), rawIcon);
            }
            Drawable displayIcon = ThemedIconHelper.getThemedOrStandardIcon(ctx, app.getPackageName(), rawIcon);
            if (displayIcon != null) {
                appIcon.setImageDrawable(displayIcon);
                appIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            } else {
                appIcon.setImageResource(R.drawable.ic_default_app);
                appIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            }

            animateEntrance(position);
        }

        private void animateEntrance(int position) {
            float speedMultiplier = cachedSpeedMultiplier;
            if (speedMultiplier <= 0.01f
                    || position <= lastAnimatedPosition
                    || hasUserScrolled
                    || isScrolling
                    || position >= 12) {
                lastAnimatedPosition = Math.max(lastAnimatedPosition, position);
                itemContainer.setAlpha(1f);
                itemContainer.setTranslationY(0f);
                itemContainer.setScaleX(1f);
                itemContainer.setScaleY(1f);
                return;
            }
            lastAnimatedPosition = position;

            float density = itemContainer.getResources().getDisplayMetrics().density;
            itemContainer.setAlpha(0f);
            itemContainer.setTranslationY(24f * density);
            itemContainer.setScaleX(AdvancedAnimationUtils.PIXEL_PRESS_SCALE);
            itemContainer.setScaleY(AdvancedAnimationUtils.PIXEL_PRESS_SCALE);

            long delayMs = Math.round(Math.min(position * 22L, 180L) * speedMultiplier);
            pendingEntranceRunnable = () -> {
                pendingEntranceRunnable = null;
                alphaSpring = AdvancedAnimationUtils.animateSpringTo(
                        alphaSpring, itemContainer, DynamicAnimation.ALPHA, 1f,
                        AdvancedAnimationUtils.PIXEL_EFFECTS_DEFAULT_STIFFNESS,
                        AdvancedAnimationUtils.PIXEL_EFFECTS_DAMPING);
                translationYSpring = AdvancedAnimationUtils.animateSpringTo(
                        translationYSpring, itemContainer, DynamicAnimation.TRANSLATION_Y, 0f,
                        AdvancedAnimationUtils.PIXEL_SPATIAL_DEFAULT_STIFFNESS,
                        AdvancedAnimationUtils.PIXEL_SPATIAL_DEFAULT_DAMPING);
                scaleXSpring = AdvancedAnimationUtils.animateSpringTo(
                        scaleXSpring, itemContainer, DynamicAnimation.SCALE_X, 1f,
                        AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_STIFFNESS,
                        AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_DAMPING);
                scaleYSpring = AdvancedAnimationUtils.animateSpringTo(
                        scaleYSpring, itemContainer, DynamicAnimation.SCALE_Y, 1f,
                        AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_STIFFNESS,
                        AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_DAMPING);
            };
            itemContainer.postDelayed(pendingEntranceRunnable, delayMs);
        }

        public void animateRemoval(Runnable onComplete) {
            cancelAnimations();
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
