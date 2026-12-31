package com.example.brahmastra.widgets;

import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.utils.LauncherPreferences;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Manages the single {@link AppWidgetHost} instance for hosting third-party Android app widgets
 * (e.g., Google Pay QR, Calendar, Clock, Music) alongside Brahmastra's built-in Material 3 widgets.
 *
 * External widgets are tracked in {@link WidgetRegistry} and {@link LauncherPreferences} using
 * the canonical ID format {@code appwidget:<appWidgetId>}.
 */
public final class AppWidgetHostManager {

    private static final String TAG = "AppWidgetHostMgr";
    public static final int HOST_ID = 1024;
    public static final String EXTERNAL_WIDGET_PREFIX = "appwidget:";
    private static final int DEFAULT_ROW_HEIGHT_DP = 72;

    private static volatile AppWidgetHostManager instance;

    private final Context appContext;
    private final AppWidgetHost appWidgetHost;
    private final AppWidgetManager appWidgetManager;
    private boolean listening = false;

    public static final class ProviderItem {
        @NonNull public final AppWidgetProviderInfo info;
        @NonNull public final String appLabel;
        @NonNull public final String widgetLabel;
        @NonNull public final String searchTextLower;
        @NonNull public final String packageName;
        public final int spanCols;
        public final int spanRows;

        public ProviderItem(
                @NonNull AppWidgetProviderInfo info,
                @NonNull String appLabel,
                @NonNull String widgetLabel,
                @NonNull String packageName,
                int spanCols,
                int spanRows) {
            this.info = info;
            this.appLabel = appLabel;
            this.widgetLabel = widgetLabel;
            this.packageName = packageName;
            this.searchTextLower = (appLabel + " " + widgetLabel + " " + packageName).toLowerCase(Locale.ROOT);
            this.spanCols = Math.max(1, spanCols);
            this.spanRows = Math.max(1, spanRows);
        }
    }

    private AppWidgetHostManager(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.appWidgetHost = new AppWidgetHost(this.appContext, HOST_ID);
        this.appWidgetManager = AppWidgetManager.getInstance(this.appContext);
    }

    @NonNull
    public static AppWidgetHostManager getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (AppWidgetHostManager.class) {
                if (instance == null) {
                    instance = new AppWidgetHostManager(context);
                }
            }
        }
        return instance;
    }

    public static boolean isExternalWidgetId(@Nullable String widgetId) {
        return widgetId != null && widgetId.startsWith(EXTERNAL_WIDGET_PREFIX);
    }

    @NonNull
    public static String makeExternalWidgetId(int appWidgetId) {
        return EXTERNAL_WIDGET_PREFIX + appWidgetId;
    }

    public static int parseAppWidgetId(@Nullable String widgetId) {
        if (!isExternalWidgetId(widgetId)) {
            return AppWidgetManager.INVALID_APPWIDGET_ID;
        }
        try {
            return Integer.parseInt(widgetId.substring(EXTERNAL_WIDGET_PREFIX.length()).trim());
        } catch (NumberFormatException e) {
            return AppWidgetManager.INVALID_APPWIDGET_ID;
        }
    }

    @NonNull
    public AppWidgetHost getHost() {
        return appWidgetHost;
    }

    @NonNull
    public AppWidgetManager getManager() {
        return appWidgetManager;
    }

    public synchronized void startListening() {
        if (!listening) {
            try {
                appWidgetHost.startListening();
                listening = true;
            } catch (RuntimeException e) {
                Log.w(TAG, "Failed to start AppWidgetHost listening", e);
            }
        }
    }

    public synchronized void stopListening() {
        if (listening) {
            try {
                appWidgetHost.stopListening();
            } catch (RuntimeException e) {
                Log.w(TAG, "Failed to stop AppWidgetHost listening", e);
            } finally {
                listening = false;
            }
        }
    }

    public int allocateAppWidgetId() {
        return appWidgetHost.allocateAppWidgetId();
    }

    public void deleteAppWidgetId(int appWidgetId) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            return;
        }
        try {
            appWidgetHost.deleteAppWidgetId(appWidgetId);
        } catch (RuntimeException e) {
            Log.w(TAG, "Error deleting appWidgetId " + appWidgetId, e);
        }
    }

    public boolean bindAppWidgetIfAllowed(int appWidgetId, @NonNull ComponentName provider) {
        try {
            return appWidgetManager.bindAppWidgetIdIfAllowed(appWidgetId, provider);
        } catch (RuntimeException e) {
            Log.w(TAG, "bindAppWidgetIdIfAllowed failed for " + provider, e);
            return false;
        }
    }

    @Nullable
    public AppWidgetProviderInfo getProviderInfo(int appWidgetId) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            return null;
        }
        try {
            return appWidgetManager.getAppWidgetInfo(appWidgetId);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * Resolves a human-readable title for an external widget ID (e.g., "Google Pay").
     */
    @NonNull
    public String getExternalWidgetTitle(@NonNull String widgetId) {
        int id = parseAppWidgetId(widgetId);
        AppWidgetProviderInfo info = getProviderInfo(id);
        if (info == null) {
            return "App Widget";
        }
        try {
            CharSequence label = info.loadLabel(appContext.getPackageManager());
            if (label != null && label.length() > 0) {
                return label.toString();
            }
        } catch (RuntimeException ignored) {
        }
        return "App Widget";
    }

    /**
     * Persists a successfully bound external widget on the given home page.
     */
    public void registerExternalWidget(@NonNull Context context, int appWidgetId, int pageIndex) {
        String widgetId = makeExternalWidgetId(appWidgetId);
        AppWidgetProviderInfo info = getProviderInfo(appWidgetId);
        int rowSpan = computeRowSpanForProvider(context, info);
        WidgetRegistry.setWidgetPage(context, widgetId, pageIndex);
        WidgetRegistry.setWidgetRowSpan(context, widgetId, rowSpan);
        WidgetRegistry.setWidgetEnabled(context, widgetId, true);
    }

    /**
     * Unregisters an external widget and permanently frees its {@code appWidgetId}.
     */
    public void removeExternalWidget(@NonNull Context context, @NonNull String widgetId) {
        WidgetRegistry.setWidgetEnabled(context, widgetId, false);
        int id = parseAppWidgetId(widgetId);
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
            deleteAppWidgetId(id);
        }
    }

    public static int computeRowSpanForProvider(@NonNull Context context, @Nullable AppWidgetProviderInfo info) {
        if (info == null) {
            return 2;
        }
        float density = context.getResources().getDisplayMetrics().density;
        int minHeightDp = density > 0f ? Math.round(info.minHeight / density) : 140;
        int rows = Math.max(1, (int) Math.ceil(minHeightDp / (double) DEFAULT_ROW_HEIGHT_DP));
        return Math.max(WidgetRegistry.MIN_WIDGET_ROW_SPAN, Math.min(WidgetRegistry.MAX_WIDGET_ROW_SPAN, rows));
    }

    public static int computeColSpanForProvider(@NonNull Context context, @Nullable AppWidgetProviderInfo info) {
        if (info == null) {
            return 4;
        }
        float density = context.getResources().getDisplayMetrics().density;
        int minWidthDp = density > 0f ? Math.round(info.minWidth / density) : 250;
        int cols = Math.max(1, (int) Math.ceil(minWidthDp / 72.0));
        return Math.min(5, cols);
    }

    /**
     * Returns all installed app widgets filtered by the active kiosk allowlist.
     * Safe to call on a background thread.
     */
    @NonNull
    public List<ProviderItem> getInstalledProviders(@NonNull Context context) {
        List<ProviderItem> items = new ArrayList<>();
        PackageManager pm = context.getPackageManager();
        List<AppWidgetProviderInfo> providers;
        try {
            providers = appWidgetManager.getInstalledProviders();
        } catch (RuntimeException e) {
            Log.w(TAG, "Unable to query installed widget providers", e);
            return items;
        }
        if (providers == null) {
            return items;
        }

        for (AppWidgetProviderInfo info : providers) {
            if (info == null || info.provider == null) {
                continue;
            }
            String pkg = info.provider.getPackageName();
            if (!AppConfig.isAppAllowed(context, pkg)) {
                continue;
            }
            String appLabel = pkg;
            try {
                CharSequence cs = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
                if (cs != null && cs.length() > 0) {
                    appLabel = cs.toString();
                }
            } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
            }
            String widgetLabel = appLabel;
            try {
                CharSequence cs = info.loadLabel(pm);
                if (cs != null && cs.length() > 0) {
                    widgetLabel = cs.toString();
                }
            } catch (RuntimeException ignored) {
            }
            items.add(new ProviderItem(
                    info,
                    appLabel,
                    widgetLabel,
                    pkg,
                    computeColSpanForProvider(context, info),
                    computeRowSpanForProvider(context, info)));
        }

        items.sort(Comparator
                .comparing((ProviderItem p) -> p.appLabel.toLowerCase(Locale.ROOT))
                .thenComparing(p -> p.widgetLabel.toLowerCase(Locale.ROOT)));
        return items;
    }

    /**
     * Loads a lightweight preview drawable or app icon for a widget provider.
     */
    @Nullable
    public Drawable loadProviderPreviewOrIcon(@NonNull Context context, @NonNull AppWidgetProviderInfo info) {
        int dpi = context.getResources().getDisplayMetrics().densityDpi;
        try {
            Drawable preview = info.loadPreviewImage(context, dpi);
            if (preview != null) {
                return preview;
            }
        } catch (RuntimeException ignored) {
        }
        try {
            Drawable icon = info.loadIcon(context, dpi);
            if (icon != null) {
                return icon;
            }
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    /**
     * Creates a hosted {@link AppWidgetHostView} wrapped in a lightweight container that forwards
     * long-press gestures to the launcher's widget quick-actions dialog without blocking widget clicks.
     */
    @Nullable
    public View createHostView(
            @NonNull Context context,
            @NonNull String widgetId,
            @Nullable Runnable onLongPress) {
        int appWidgetId = parseAppWidgetId(widgetId);
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            return null;
        }
        AppWidgetProviderInfo info = getProviderInfo(appWidgetId);
        if (info == null) {
            return null;
        }
        String pkg = info.provider != null ? info.provider.getPackageName() : null;
        if (pkg != null && !AppConfig.isAppAllowed(context, pkg)) {
            return null;
        }

        try {
            AppWidgetHostView hostView = appWidgetHost.createView(appContext, appWidgetId, info);
            hostView.setAppWidget(appWidgetId, info);

            float density = context.getResources().getDisplayMetrics().density;
            int rowSpan = WidgetRegistry.getWidgetRowSpan(context, widgetId);
            int targetHeightPx = Math.round(rowSpan * DEFAULT_ROW_HEIGHT_DP * density);
            int minWidthDp = Math.max(200, Math.round(context.getResources().getDisplayMetrics().widthPixels / density) - 32);
            int heightDp = Math.max(DEFAULT_ROW_HEIGHT_DP, rowSpan * DEFAULT_ROW_HEIGHT_DP);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Bundle options = new Bundle();
                options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, minWidthDp);
                options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minWidthDp);
                options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp);
                options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp);
                hostView.updateAppWidgetOptions(options);
            } else {
                hostView.updateAppWidgetSize(null, minWidthDp, heightDp, minWidthDp, heightDp);
            }

            hostView.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, targetHeightPx));

            // Intercept only long-press so normal widget taps (e.g. GPay QR button) pass straight through
            FrameLayout wrapper = new FrameLayout(context) {
                private final GestureDetector longPressDetector = new GestureDetector(context,
                        new GestureDetector.SimpleOnGestureListener() {
                            @Override
                            public void onLongPress(@NonNull MotionEvent e) {
                                if (onLongPress != null) {
                                    onLongPress.run();
                                }
                            }
                        });

                @Override
                public boolean onInterceptTouchEvent(MotionEvent ev) {
                    if (onLongPress != null) {
                        longPressDetector.onTouchEvent(ev);
                    }
                    return false;
                }
            };
            wrapper.setClipChildren(true);
            wrapper.addView(hostView);
            return wrapper;
        } catch (RuntimeException e) {
            Log.w(TAG, "Failed to inflate AppWidgetHostView for id=" + appWidgetId, e);
            return null;
        }
    }

    /**
     * Notifies a hosted {@link AppWidgetHostView} of its new size options after interactive resizing
     * so third-party widgets (e.g., Google Pay, Calendar, Clock) reflow their layout cleanly.
     */
    public static void updateHostViewOptions(
            @NonNull Context context,
            @NonNull AppWidgetHostView hostView,
            int rowSpan) {
        try {
            float density = context.getResources().getDisplayMetrics().density;
            int minWidthDp = Math.max(200, Math.round(context.getResources().getDisplayMetrics().widthPixels / density) - 32);
            int heightDp = Math.max(DEFAULT_ROW_HEIGHT_DP, rowSpan * DEFAULT_ROW_HEIGHT_DP);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Bundle options = new Bundle();
                options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, minWidthDp);
                options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minWidthDp);
                options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp);
                options.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp);
                hostView.updateAppWidgetOptions(options);
            } else {
                hostView.updateAppWidgetSize(null, minWidthDp, heightDp, minWidthDp, heightDp);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Unable to update AppWidgetHostView size options", e);
        }
    }
}
