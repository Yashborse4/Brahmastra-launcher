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

/**
 * Adapter for the Pixel App Drawer "Suggested apps" strip.
 * Strictly filters items through {@link AppConfig#isAppAllowed} and renders
 * user-selected icon shapes and themed icons.
 */
public class SuggestedAppsAdapter extends RecyclerView.Adapter<SuggestedAppsAdapter.SuggestedViewHolder> {

    public interface OnAppClickListener {
        void onAppClick(@NonNull AppInfo appInfo);
    }

    public interface OnAppLongClickListener {
        void onAppLongClick(@NonNull AppInfo appInfo, @NonNull View anchorView);
    }

    private List<AppInfo> suggestedApps = new ArrayList<>();
    @Nullable
    private final OnAppClickListener clickListener;
    @Nullable
    private OnAppLongClickListener longClickListener;
    @Nullable
    private Context attachedContext;

    public SuggestedAppsAdapter(
            @Nullable List<AppInfo> apps,
            @Nullable OnAppClickListener clickListener) {
        if (apps != null) {
            this.suggestedApps = new ArrayList<>(apps);
        }
        this.clickListener = clickListener;
    }

    public void setOnAppLongClickListener(@Nullable OnAppLongClickListener listener) {
        this.longClickListener = listener;
    }

    public void refreshAppearance() {
        notifyDataSetChanged();
    }

    public void updateApps(@Nullable List<AppInfo> newApps) {
        List<AppInfo> oldList = new ArrayList<>(this.suggestedApps);
        List<AppInfo> newList = new ArrayList<>();
        if (newApps != null) {
            for (AppInfo app : newApps) {
                if (app != null && (attachedContext == null
                        || AppConfig.isAppAllowed(attachedContext, app.getPackageName()))) {
                    newList.add(app);
                }
            }
        }
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new AppInfoDiffCallback(oldList, newList));
        this.suggestedApps = newList;
        diff.dispatchUpdatesTo(this);
    }

    @Override
    public void onAttachedToRecyclerView(@NonNull RecyclerView recyclerView) {
        super.onAttachedToRecyclerView(recyclerView);
        this.attachedContext = recyclerView.getContext();
    }

    @NonNull
    @Override
    public SuggestedViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        this.attachedContext = parent.getContext();
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_suggested_app, parent, false);
        return new SuggestedViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull SuggestedViewHolder holder, int position) {
        holder.bind(suggestedApps.get(position));
    }

    @Override
    public int getItemCount() {
        return suggestedApps.size();
    }

    class SuggestedViewHolder extends RecyclerView.ViewHolder {
        private final FrameLayout iconContainer;
        private final ImageView appIcon;
        private final TextView appName;
        private SpringAnimation scaleXSpring;
        private SpringAnimation scaleYSpring;
        private String lastShape = "";

        SuggestedViewHolder(@NonNull View itemView) {
            super(itemView);
            iconContainer = itemView.findViewById(R.id.suggestedIconContainer);
            appIcon = itemView.findViewById(R.id.suggestedAppIcon);
            appName = itemView.findViewById(R.id.suggestedAppName);

            itemView.setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && pos < suggestedApps.size() && clickListener != null) {
                    AdvancedAnimationUtils.performReleaseConfirmHaptic(v);
                    animateScale(1.0f, false);
                    clickListener.onAppClick(suggestedApps.get(pos));
                }
            });

            itemView.setOnLongClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && pos < suggestedApps.size() && longClickListener != null) {
                    v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    animateScale(1.0f, false);
                    longClickListener.onAppLongClick(suggestedApps.get(pos), iconContainer);
                    return true;
                }
                return false;
            });

            setupTouchAnimation(itemView);
        }

        @SuppressLint("ClickableViewAccessibility")
        private void setupTouchAnimation(View v) {
            v.setOnTouchListener((view, event) -> {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        AdvancedAnimationUtils.performPressHaptic(view);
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
            float speed = LauncherPreferences.getInstance(itemView.getContext()).getAnimationSpeedMultiplier();
            if (speed <= 0.01f) {
                itemView.setScaleX(targetScale);
                itemView.setScaleY(targetScale);
                return;
            }
            float stiffness = isPress
                    ? AdvancedAnimationUtils.PIXEL_SPATIAL_PRESS_STIFFNESS
                    : AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_STIFFNESS;
            float damping = isPress
                    ? AdvancedAnimationUtils.PIXEL_SPATIAL_PRESS_DAMPING
                    : AdvancedAnimationUtils.PIXEL_SPATIAL_RELEASE_DAMPING;

            scaleXSpring = AdvancedAnimationUtils.animateSpringTo(
                    scaleXSpring, itemView, DynamicAnimation.SCALE_X, targetScale, stiffness, damping);
            scaleYSpring = AdvancedAnimationUtils.animateSpringTo(
                    scaleYSpring, itemView, DynamicAnimation.SCALE_Y, targetScale, stiffness, damping);
        }

        void bind(@NonNull AppInfo app) {
            Context ctx = itemView.getContext();
            String shape = LauncherPreferences.getInstance(ctx).getIconShape();
            if (!shape.equals(lastShape)) {
                lastShape = shape;
                IconShapeHelper.applyIconShape(iconContainer, shape);
            }

            appName.setText(app.getLabel());
            Drawable rawIcon = IconCache.get(app.getPackageName());
            if (rawIcon == null && app.getIcon() != null) {
                rawIcon = app.getIcon();
                IconCache.put(app.getPackageName(), rawIcon);
            }
            Drawable displayIcon = ThemedIconHelper.getThemedOrStandardIcon(ctx, app.getPackageName(), rawIcon);
            if (displayIcon != null) {
                appIcon.setImageDrawable(displayIcon);
            } else {
                appIcon.setImageResource(R.drawable.ic_default_app);
            }
        }
    }
}
