package com.example.brahmastra.widgets;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.brahmastra.views.AtAGlanceView;
import com.example.brahmastra.views.DeviceHealthWidgetView;
import com.example.brahmastra.views.PixelClockWidgetView;
import com.example.brahmastra.views.QuickActionsWidgetView;
import com.example.brahmastra.views.SessionShiftWidgetView;

import java.util.ArrayList;
import java.util.List;

/**
 * Container view on each Home page that dynamically inflates and hosts all enabled
 * built-in Material 3 widgets assigned to that page.
 */
public class WidgetSlotHost extends LinearLayout {

    public interface OnWidgetHostInteractionListener {
        void onLongPressCanvas();
        default void onLongPressWidget(@NonNull String widgetId, @NonNull View anchor) {
            onLongPressCanvas();
        }
        void onQuickActionsThemeToggle();
        void onQuickActionsOpenStyle();
        void onQuickActionsOpenSearch();
        void onQuickActionsOpenAdmin();
        void onQuickActionsLaunchPackage(@NonNull String packageName);
        void onAtAGlanceDateClicked();
        void onAtAGlanceShieldClicked();
    }

    private int pageIndex = 0;
    private boolean useLightTextOnWallpaper = true;
    private OnWidgetHostInteractionListener hostListener;
    private final List<String> boundWidgetIds = new ArrayList<>();

    public WidgetSlotHost(Context context) {
        super(context);
        init();
    }

    public WidgetSlotHost(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public WidgetSlotHost(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setOrientation(VERTICAL);
    }

    public void setHostInteractionListener(@Nullable OnWidgetHostInteractionListener listener) {
        this.hostListener = listener;
    }

    public void setUseLightTextOnWallpaper(boolean lightText) {
        this.useLightTextOnWallpaper = lightText;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child instanceof PixelClockWidgetView) {
                ((PixelClockWidgetView) child).setUseLightTextOnWallpaper(lightText);
            } else if (child instanceof AtAGlanceView) {
                ((AtAGlanceView) child).setUseLightTextOnWallpaper(lightText);
            }
        }
    }

    public void bindWidgetsForPage(int pageIndex, @Nullable List<String> widgetIds) {
        this.pageIndex = pageIndex;
        List<String> incoming = widgetIds != null ? widgetIds : java.util.Collections.emptyList();
        if (boundWidgetIds.equals(incoming) && getChildCount() == incoming.size()) {
            setVisibility(incoming.isEmpty() ? GONE : VISIBLE);
            return;
        }
        boundWidgetIds.clear();
        boundWidgetIds.addAll(incoming);
        removeAllViews();

        if (incoming.isEmpty()) {
            setVisibility(GONE);
            return;
        }
        setVisibility(VISIBLE);

        float density = getResources().getDisplayMetrics().density;
        int verticalGap = Math.round(10f * density);
        Context ctx = getContext();

        for (int i = 0; i < incoming.size(); i++) {
            String widgetId = incoming.get(i);
            View widgetView = createWidgetView(ctx, widgetId, false);
            if (widgetView == null) {
                continue;
            }
            LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            if (i > 0) {
                lp.topMargin = verticalGap;
            }
            widgetView.setOnLongClickListener(v -> {
                if (hostListener != null) {
                    hostListener.onLongPressWidget(widgetId, v);
                    return true;
                }
                return false;
            });
            addView(widgetView, lp);
        }
    }

    @Nullable
    public View createWidgetView(@NonNull Context ctx, @NonNull String widgetId, boolean previewMode) {
        switch (widgetId) {
            case WidgetRegistry.WIDGET_AT_A_GLANCE: {
                AtAGlanceView view = new AtAGlanceView(ctx);
                view.setVariant(WidgetRegistry.getAtAGlanceVariant(ctx));
                view.setUseLightTextOnWallpaper(!previewMode && useLightTextOnWallpaper);
                view.setOnAtAGlanceActionListener(new AtAGlanceView.OnAtAGlanceActionListener() {
                    @Override
                    public void onDateClicked() {
                        if (hostListener != null) hostListener.onAtAGlanceDateClicked();
                    }

                    @Override
                    public void onShieldClicked() {
                        if (hostListener != null) hostListener.onAtAGlanceShieldClicked();
                    }

                    @Override
                    public void onLongPress() {
                        if (hostListener != null) hostListener.onLongPressWidget(widgetId, view);
                    }
                });
                return view;
            }
            case WidgetRegistry.WIDGET_M3_CLOCK: {
                PixelClockWidgetView view = new PixelClockWidgetView(ctx);
                view.setPreviewMode(previewMode);
                view.setClockStyle(WidgetRegistry.getClockStyle(ctx));
                view.setUseLightTextOnWallpaper(!previewMode && useLightTextOnWallpaper);
                return view;
            }
            case WidgetRegistry.WIDGET_DEVICE_HEALTH: {
                return new DeviceHealthWidgetView(ctx);
            }
            case WidgetRegistry.WIDGET_QUICK_ACTIONS: {
                QuickActionsWidgetView view = new QuickActionsWidgetView(ctx);
                view.setOnQuickActionListener(new QuickActionsWidgetView.OnQuickActionListener() {
                    @Override
                    public void onToggleTheme() {
                        if (hostListener != null) hostListener.onQuickActionsThemeToggle();
                    }

                    @Override
                    public void onOpenWallpaperStyle() {
                        if (hostListener != null) hostListener.onQuickActionsOpenStyle();
                    }

                    @Override
                    public void onOpenSearchDrawer() {
                        if (hostListener != null) hostListener.onQuickActionsOpenSearch();
                    }

                    @Override
                    public void onOpenAdminDashboard() {
                        if (hostListener != null) hostListener.onQuickActionsOpenAdmin();
                    }

                    @Override
                    public void onLaunchPackage(@NonNull String packageName) {
                        if (hostListener != null) hostListener.onQuickActionsLaunchPackage(packageName);
                    }
                });
                return view;
            }
            case WidgetRegistry.WIDGET_SESSION_SHIFT: {
                return new SessionShiftWidgetView(ctx);
            }
            default:
                return null;
        }
    }

    public int getPageIndex() {
        return pageIndex;
    }
}
