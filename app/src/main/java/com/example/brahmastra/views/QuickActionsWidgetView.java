package com.example.brahmastra.views;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.R;
import com.example.brahmastra.utils.MonetColorScheme;
import com.example.brahmastra.utils.SessionManager;
import com.google.android.material.card.MaterialCardView;

import java.util.Set;

/**
 * 4-tile Material 3 Quick Actions widget:
 * 1. Light/Dark Theme toggle
 * 2. Wallpaper & Style
 * 3. Search Drawer
 * 4. Admin Dashboard (if admin) OR first whitelisted utility app
 */
public class QuickActionsWidgetView extends FrameLayout {

    public interface OnQuickActionListener {
        void onToggleTheme();
        void onOpenWallpaperStyle();
        void onOpenSearchDrawer();
        void onOpenAdminDashboard();
        void onLaunchPackage(@NonNull String packageName);
    }

    private android.widget.ImageView utilityIcon;
    private TextView utilityLabel;
    private String utilityPackageName;
    private boolean utilityIsAdminDashboard = false;
    private OnQuickActionListener listener;

    public QuickActionsWidgetView(Context context) {
        super(context);
        init(context);
    }

    public QuickActionsWidgetView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public QuickActionsWidgetView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        LayoutInflater.from(context).inflate(R.layout.widget_quick_actions, this, true);
        utilityIcon = findViewById(R.id.quickActionUtilityIcon);
        utilityLabel = findViewById(R.id.quickActionUtilityLabel);

        findViewById(R.id.quickActionThemeTile).setOnClickListener(v -> {
            if (listener != null) listener.onToggleTheme();
        });
        findViewById(R.id.quickActionStyleTile).setOnClickListener(v -> {
            if (listener != null) listener.onOpenWallpaperStyle();
        });
        findViewById(R.id.quickActionSearchTile).setOnClickListener(v -> {
            if (listener != null) listener.onOpenSearchDrawer();
        });
        findViewById(R.id.quickActionUtilityTile).setOnClickListener(v -> {
            if (listener == null) return;
            if (utilityIsAdminDashboard) {
                listener.onOpenAdminDashboard();
            } else if (utilityPackageName != null && AppConfig.isAppAllowed(getContext(), utilityPackageName)) {
                listener.onLaunchPackage(utilityPackageName);
            } else {
                listener.onOpenSearchDrawer();
            }
        });

        refreshThemeColors();
        refreshActions();
    }

    public void refreshThemeColors() {
        Context ctx = getContext();
        if (ctx == null) return;
        MonetColorScheme scheme = MonetColorScheme.fromPreferences(ctx);
        MaterialCardView rootCard = findViewById(R.id.quickActionsCard);
        if (rootCard != null) {
            rootCard.setCardBackgroundColor(scheme.surfaceContainer);
            rootCard.setStrokeColor(scheme.outlineVariant);
        }
        TextView titleView = findViewById(R.id.quickActionsTitle);
        if (titleView != null) {
            titleView.setTextColor(scheme.onSurfaceVariant);
        }
        int[] tileIds = {
                R.id.quickActionThemeTile,
                R.id.quickActionStyleTile,
                R.id.quickActionSearchTile,
                R.id.quickActionUtilityTile
        };
        for (int id : tileIds) {
            View tile = findViewById(id);
            if (tile instanceof MaterialCardView) {
                MaterialCardView card = (MaterialCardView) tile;
                card.setCardBackgroundColor(scheme.primaryContainer);
                card.setStrokeWidth(0);
                applyContentColorRecursive(card, scheme.onPrimaryContainer);
            } else if (tile != null) {
                tile.setBackgroundTintList(ColorStateList.valueOf(scheme.primaryContainer));
                applyContentColorRecursive(tile, scheme.onPrimaryContainer);
            }
        }
    }

    private static void applyContentColorRecursive(@NonNull View view, int fgColor) {
        if (view instanceof ImageView) {
            ImageView iv = (ImageView) view;
            iv.setImageTintList(ColorStateList.valueOf(fgColor));
            iv.setColorFilter(fgColor);
        } else if (view instanceof TextView) {
            ((TextView) view).setTextColor(fgColor);
        } else if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup vg = (android.view.ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                applyContentColorRecursive(vg.getChildAt(i), fgColor);
            }
        }
    }

    public void setOnQuickActionListener(@Nullable OnQuickActionListener listener) {
        this.listener = listener;
    }

    public void refreshActions() {
        Context ctx = getContext();
        if (ctx == null || utilityLabel == null) {
            return;
        }
        boolean isAdmin = false;
        try {
            isAdmin = SessionManager.getInstance(ctx).isAdmin();
        } catch (Exception ignored) {
        }

        if (isAdmin) {
            utilityIsAdminDashboard = true;
            utilityPackageName = null;
            utilityLabel.setText("Admin");
            if (utilityIcon != null) {
                utilityIcon.setImageResource(R.drawable.ic_admin_panel_24);
            }
            refreshThemeColors();
            return;
        }

        utilityIsAdminDashboard = false;
        if (utilityIcon != null) {
            utilityIcon.setImageResource(R.drawable.ic_apps_24);
        }
        utilityPackageName = resolveFirstAllowedUtility(ctx);
        if (utilityPackageName != null) {
            String label = AppConfig.resolveCustomAppLabel(utilityPackageName, null);
            if (label == null || label.equals(utilityPackageName)) {
                try {
                    PackageManager pm = ctx.getPackageManager();
                    label = pm.getApplicationLabel(pm.getApplicationInfo(utilityPackageName, 0)).toString();
                } catch (Exception ignored) {
                    label = "Utility";
                }
            }
            utilityLabel.setText(label);
        } else {
            utilityLabel.setText("Apps");
        }
        refreshThemeColors();
    }

    @Nullable
    private static String resolveFirstAllowedUtility(@NonNull Context context) {
        String[] preferred = {
                "com.google.android.calculator",
                "com.android.calculator2",
                "com.sec.android.app.popupcalculator",
                "com.google.android.deskclock",
                "com.android.deskclock",
                "com.sec.android.app.clockpackage"
        };
        PackageManager pm = context.getPackageManager();
        for (String pkg : preferred) {
            if (AppConfig.isAppAllowed(context, pkg) && pm.getLaunchIntentForPackage(pkg) != null) {
                return pkg;
            }
        }
        Set<String> allowed = AppConfig.getEffectiveAllowedPackages(context);
        for (String pkg : allowed) {
            if (!pkg.equals(context.getPackageName())
                    && AppConfig.isAppAllowed(context, pkg)
                    && pm.getLaunchIntentForPackage(pkg) != null) {
                return pkg;
            }
        }
        return null;
    }
}
