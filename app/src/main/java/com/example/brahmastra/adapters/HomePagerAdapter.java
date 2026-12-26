package com.example.brahmastra.adapters;

import android.content.Context;
import android.view.GestureDetector;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.SimpleItemAnimator;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.R;
import com.example.brahmastra.models.AppInfo;
import com.example.brahmastra.utils.HomePagesLayoutHelper;
import com.example.brahmastra.utils.LauncherPreferences;
import com.example.brahmastra.views.DeviceHealthWidgetView;
import com.example.brahmastra.views.PixelClockWidgetView;
import com.example.brahmastra.views.QuickActionsWidgetView;
import com.example.brahmastra.views.SessionShiftWidgetView;
import com.example.brahmastra.widgets.WidgetRegistry;
import com.example.brahmastra.widgets.WidgetSlotHost;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ViewPager2 adapter powering Brahmastra's multi-page Pixel Home canvas.
 * Contains ONLY real home slides (customization lives in WallpaperStyleActivity).
 * Supports per-page app placement, dynamic temporary slide creation during drag,
 * and automatic empty-slide pruning.
 */
public class HomePagerAdapter extends RecyclerView.Adapter<HomePagerAdapter.HomePageViewHolder> {

    public interface HomeCanvasListener {
        void onAppClick(@NonNull AppInfo appInfo);
        void onAppLongClick(@NonNull AppInfo appInfo, @NonNull View anchor);
        void onLongPressCanvas();
        default void onDoubleTapCanvas() {}
        default void onAppDragStart(@NonNull AppInfo appInfo, @NonNull View iconView, int sourcePage) {}
    }

    private final Context context;
    private final RecyclerView.RecycledViewPool sharedViewPool = new RecyclerView.RecycledViewPool();
    private final List<PageModel> pages = new ArrayList<>();
    private final Map<String, AppInfo> appsByPackage = new HashMap<>();
    private List<List<String>> currentLayout = new ArrayList<>();

    private int spanCount = 4;
    private int rowsPerPage = 5;
    private boolean showLabels = true;
    private boolean useLightTextOnWallpaper = true;

    @Nullable
    private HomeCanvasListener canvasListener;
    @Nullable
    private WidgetSlotHost.OnWidgetHostInteractionListener widgetHostListener;

    public static final class PageModel {
        public final int pageIndex;
        @NonNull public final List<String> widgetIds;
        @NonNull public final List<AppInfo> apps;

        PageModel(int pageIndex, @NonNull List<String> widgetIds, @NonNull List<AppInfo> apps) {
            this.pageIndex = pageIndex;
            this.widgetIds = widgetIds;
            this.apps = apps;
        }
    }

    public HomePagerAdapter(@NonNull Context context) {
        this.context = context;
        LauncherPreferences prefs = LauncherPreferences.getInstance(context);
        this.spanCount = Math.max(2, prefs.getGridColumns());
        this.rowsPerPage = Math.max(2, prefs.getGridRows());
        this.showLabels = prefs.isShowHomeLabels();
        this.useLightTextOnWallpaper = !prefs.isWallpaperLight();
        this.currentLayout.add(new ArrayList<>());
        this.sharedViewPool.setMaxRecycledViews(0, 24);
        rebuildPages();
    }

    public void setCanvasListener(@Nullable HomeCanvasListener listener) {
        if (this.canvasListener != listener) {
            this.canvasListener = listener;
            if (!pages.isEmpty()) {
                notifyItemRangeChanged(0, pages.size());
            }
        }
    }

    public void setWidgetHostInteractionListener(@Nullable WidgetSlotHost.OnWidgetHostInteractionListener listener) {
        if (this.widgetHostListener != listener) {
            this.widgetHostListener = listener;
            if (!pages.isEmpty()) {
                notifyItemRangeChanged(0, pages.size());
            }
        }
    }

    public void setGridConfig(int spanCount, int rowsPerPage) {
        int newSpan = Math.max(2, spanCount);
        int newRows = Math.max(2, rowsPerPage);
        if (this.spanCount != newSpan || this.rowsPerPage != newRows) {
            this.spanCount = newSpan;
            this.rowsPerPage = newRows;
            rebuildPages();
        }
    }

    public void setShowLabels(boolean showLabels) {
        if (this.showLabels != showLabels) {
            this.showLabels = showLabels;
            notifyItemRangeChanged(0, getItemCount());
        }
    }

    public void setUseLightTextOnWallpaper(boolean lightText) {
        if (this.useLightTextOnWallpaper != lightText) {
            this.useLightTextOnWallpaper = lightText;
            notifyItemRangeChanged(0, getItemCount());
        }
    }

    /**
     * Updates the adapter with an explicit per-page package layout and lookup map of allowed apps.
     */
    public void setPages(@NonNull List<List<String>> layout, @NonNull Map<String, AppInfo> allowedByPkg) {
        this.appsByPackage.clear();
        for (Map.Entry<String, AppInfo> entry : allowedByPkg.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null
                    && AppConfig.isAppAllowed(context, entry.getKey())) {
                this.appsByPackage.put(entry.getKey(), entry.getValue());
            }
        }
        this.currentLayout = HomePagesLayoutHelper.copy(layout);
        rebuildPages();
    }

    /**
     * Appends a single temporary empty slide (used during right-edge drag dwell)
     * with a granular {@code notifyItemInserted} so ViewPager2 animates smoothly.
     *
     * @return index of the newly appended slide.
     */
    public int appendTemporaryEmptyPage() {
        int newIndex = pages.size();
        pages.add(new PageModel(newIndex, Collections.emptyList(), new ArrayList<>()));
        notifyItemInserted(newIndex);
        return newIndex;
    }

    public void refreshWidgets() {
        rebuildPages();
    }

    public void refreshThemeColors() {
        notifyDataSetChanged();
    }

    private static void applyThemeColorsRecursively(@NonNull View view) {
        if (view instanceof PixelClockWidgetView) {
            ((PixelClockWidgetView) view).refreshThemeColors();
        } else if (view instanceof DeviceHealthWidgetView) {
            ((DeviceHealthWidgetView) view).refreshThemeColors();
        } else if (view instanceof QuickActionsWidgetView) {
            ((QuickActionsWidgetView) view).refreshThemeColors();
        } else if (view instanceof SessionShiftWidgetView) {
            ((SessionShiftWidgetView) view).refreshThemeColors();
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                applyThemeColorsRecursively(vg.getChildAt(i));
            }
        }
    }

    private void rebuildPages() {
        pages.clear();

        int highestWidgetPage = WidgetRegistry.getHighestAssignedCanvasWidgetPage(context);
        int pageCount = Math.max(1, Math.max(currentLayout.size(), highestWidgetPage + 1));
        pageCount = Math.min(pageCount, HomePagesLayoutHelper.DEFAULT_MAX_PAGES);

        for (int i = 0; i < pageCount; i++) {
            List<String> widgetsOnPage = WidgetRegistry.getCanvasWidgetsForPage(context, i);
            List<AppInfo> pageApps = new ArrayList<>();
            if (i < currentLayout.size()) {
                for (String pkg : currentLayout.get(i)) {
                    AppInfo info = appsByPackage.get(pkg);
                    if (info != null && AppConfig.isAppAllowed(context, pkg)) {
                        pageApps.add(info);
                    }
                }
            }
            if (i > 0 && widgetsOnPage.isEmpty() && pageApps.isEmpty()) {
                continue;
            }
            pages.add(new PageModel(pages.size(), widgetsOnPage, pageApps));
        }

        if (pages.isEmpty()) {
            pages.add(new PageModel(0, Collections.emptyList(), new ArrayList<>()));
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public HomePageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.page_home_canvas, parent, false);
        return new HomePageViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull HomePageViewHolder holder, int position) {
        if (position >= 0 && position < pages.size()) {
            holder.bind(pages.get(position));
        }
    }

    @Override
    public int getItemCount() {
        return pages.size();
    }

    class HomePageViewHolder extends RecyclerView.ViewHolder {
        final View pageRoot;
        final WidgetSlotHost widgetSlotHost;
        final RecyclerView appsRecyclerView;
        final TextView emptyHint;
        final ModernAppAdapter tileAdapter;
        final GridLayoutManager gridLayoutManager;
        private int boundPageIndex = 0;

        HomePageViewHolder(@NonNull View itemView) {
            super(itemView);
            pageRoot = itemView.findViewById(R.id.homePageRoot);
            widgetSlotHost = itemView.findViewById(R.id.pageWidgetHost);
            appsRecyclerView = itemView.findViewById(R.id.pageAppsRecyclerView);
            emptyHint = itemView.findViewById(R.id.pageEmptyHint);

            gridLayoutManager = new GridLayoutManager(itemView.getContext(), spanCount);
            appsRecyclerView.setLayoutManager(gridLayoutManager);
            appsRecyclerView.setHasFixedSize(false);
            appsRecyclerView.setRecycledViewPool(sharedViewPool);
            if (appsRecyclerView.getItemAnimator() instanceof SimpleItemAnimator) {
                ((SimpleItemAnimator) appsRecyclerView.getItemAnimator()).setSupportsChangeAnimations(false);
            }

            tileAdapter = new ModernAppAdapter(new ArrayList<>(), app -> {
                if (canvasListener != null) {
                    canvasListener.onAppClick(app);
                }
            });
            tileAdapter.setOnAppLongClickListener((app, anchor) -> {
                if (canvasListener != null) {
                    canvasListener.onAppLongClick(app, anchor);
                }
            });
            tileAdapter.setOnAppDragStartListener((app, iconView) -> {
                if (canvasListener != null) {
                    canvasListener.onAppDragStart(app, iconView, boundPageIndex);
                }
            });
            appsRecyclerView.setAdapter(tileAdapter);

            View.OnLongClickListener canvasLongPress = v -> {
                if (canvasListener != null) {
                    canvasListener.onLongPressCanvas();
                    return true;
                }
                return false;
            };
            GestureDetector canvasDoubleTapDetector = new GestureDetector(
                    itemView.getContext(),
                    new GestureDetector.SimpleOnGestureListener() {
                        @Override
                        public boolean onDoubleTap(@NonNull MotionEvent e) {
                            if (canvasListener != null) {
                                canvasListener.onDoubleTapCanvas();
                                return true;
                            }
                            return false;
                        }
                    }
            );
            View.OnTouchListener canvasTouchListener = (v, event) -> {
                canvasDoubleTapDetector.onTouchEvent(event);
                return false;
            };
            itemView.setOnLongClickListener(canvasLongPress);
            itemView.setOnTouchListener(canvasTouchListener);
            if (pageRoot != null) {
                pageRoot.setOnLongClickListener(canvasLongPress);
                pageRoot.setOnTouchListener(canvasTouchListener);
            }
        }

        void bind(@NonNull PageModel model) {
            this.boundPageIndex = model.pageIndex;
            if (gridLayoutManager.getSpanCount() != spanCount) {
                gridLayoutManager.setSpanCount(spanCount);
            }

            widgetSlotHost.setUseLightTextOnWallpaper(useLightTextOnWallpaper);
            widgetSlotHost.setHostInteractionListener(widgetHostListener);
            widgetSlotHost.bindWidgetsForPage(model.pageIndex, model.widgetIds);
            applyThemeColorsRecursively(widgetSlotHost);

            tileAdapter.configureAppearance(true, useLightTextOnWallpaper, showLabels);
            tileAdapter.updateApps(model.apps);

            appsRecyclerView.setVisibility(model.apps.isEmpty() ? View.GONE : View.VISIBLE);

            if (emptyHint != null) {
                boolean isEmpty = model.widgetIds.isEmpty() && model.apps.isEmpty();
                emptyHint.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
                emptyHint.setTextColor(useLightTextOnWallpaper ? 0xCCFFFFFF : 0xCC1F1F1F);
            }
        }
    }
}
