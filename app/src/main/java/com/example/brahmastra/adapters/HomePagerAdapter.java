package com.example.brahmastra.adapters;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.R;
import com.example.brahmastra.models.AppInfo;
import com.example.brahmastra.utils.DynamicColorApplier;
import com.example.brahmastra.utils.LauncherPreferences;
import com.example.brahmastra.utils.MonetColorScheme;
import com.example.brahmastra.views.DeviceHealthWidgetView;
import com.example.brahmastra.views.PixelClockWidgetView;
import com.example.brahmastra.views.QuickActionsWidgetView;
import com.example.brahmastra.views.SessionShiftWidgetView;
import com.example.brahmastra.widgets.WidgetRegistry;
import com.example.brahmastra.widgets.WidgetSlotHost;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * ViewPager2 adapter powering Brahmastra's multi-page Pixel Home canvas.
 * Each home page renders assigned in-process M3 widgets via {@link WidgetSlotHost}
 * plus a drag-reorderable grid of whitelisted pinned Home app tiles.
 * A trailing "Customize &amp; Add Tiles" page provides one-swipe access to launcher personalization.
 */
public class HomePagerAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private static final int VIEW_TYPE_HOME_PAGE = 0;
    private static final int VIEW_TYPE_CUSTOMIZE = 1;

    public interface HomeCanvasListener {
        void onAppClick(@NonNull AppInfo appInfo);
        void onAppLongClick(@NonNull AppInfo appInfo, @NonNull View anchor);
        void onLongPressCanvas();
        default void onHomeTilesReordered(@NonNull List<String> orderedPackages) {}
    }

    public interface CustomizePageListener {
        void onAddAppsToHome();
        void onOpenWidgetPicker();
        void onOpenWallpaperStyle();
        void onOpenGridAndIconShape();
        void onShowHomeLabelsChanged(boolean showLabels);
        void onGridPresetChanged(@NonNull String gridPreset);
    }

    private final Context context;
    private final List<PageModel> pages = new ArrayList<>();
    private final List<AppInfo> sourceHomeApps = new ArrayList<>();

    private int spanCount = 4;
    private int rowsPerPage = 5;
    private boolean showLabels = true;
    private boolean useLightTextOnWallpaper = true;

    @Nullable
    private HomeCanvasListener canvasListener;
    @Nullable
    private CustomizePageListener customizePageListener;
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
        com.example.brahmastra.utils.LauncherPreferences prefs =
                com.example.brahmastra.utils.LauncherPreferences.getInstance(context);
        this.spanCount = Math.max(2, prefs.getGridColumns());
        this.rowsPerPage = Math.max(2, prefs.getGridRows());
        this.showLabels = prefs.isShowHomeLabels();
        this.useLightTextOnWallpaper = !prefs.isWallpaperLight();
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

    public void setCustomizePageListener(@Nullable CustomizePageListener listener) {
        if (this.customizePageListener != listener) {
            this.customizePageListener = listener;
            notifyItemChanged(pages.size());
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

    public void updateHomeApps(@Nullable List<AppInfo> homeTileApps) {
        sourceHomeApps.clear();
        if (homeTileApps != null) {
            for (AppInfo app : homeTileApps) {
                if (app != null && AppConfig.isAppAllowed(context, app.getPackageName())) {
                    sourceHomeApps.add(app);
                }
            }
        }
        rebuildPages();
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
        List<AppInfo> remaining = new ArrayList<>(sourceHomeApps);

        int pageIndex = 0;
        while (pageIndex == 0 || pageIndex <= highestWidgetPage || !remaining.isEmpty()) {
            List<String> widgetsOnPage = WidgetRegistry.getCanvasWidgetsForPage(context, pageIndex);

            // Reserve 2 grid rows per widget present on the page
            int widgetRowCost = widgetsOnPage.size() * 2;
            int availableRows = Math.max(1, rowsPerPage - widgetRowCost);
            int capacity = availableRows * spanCount;

            List<AppInfo> pageApps = new ArrayList<>();
            int take = Math.min(capacity, remaining.size());
            for (int i = 0; i < take; i++) {
                pageApps.add(remaining.remove(0));
            }

            // Auto-prune completely empty trailing pages beyond page 0
            if (pageIndex > 0 && widgetsOnPage.isEmpty() && pageApps.isEmpty()) {
                if (pageIndex > highestWidgetPage && remaining.isEmpty()) {
                    break;
                }
                pageIndex++;
                continue;
            }

            pages.add(new PageModel(pageIndex, widgetsOnPage, pageApps));
            pageIndex++;

            if (pageIndex >= 6) {
                // Safety cap: dump remaining into last page
                if (!remaining.isEmpty()) {
                    pages.get(pages.size() - 1).apps.addAll(remaining);
                    remaining.clear();
                }
                break;
            }
        }

        if (pages.isEmpty()) {
            pages.add(new PageModel(0, Collections.emptyList(), Collections.emptyList()));
        }
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return position == pages.size() ? VIEW_TYPE_CUSTOMIZE : VIEW_TYPE_HOME_PAGE;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == VIEW_TYPE_CUSTOMIZE) {
            View view = inflater.inflate(R.layout.page_home_customize, parent, false);
            return new CustomizePageViewHolder(view);
        }
        View view = inflater.inflate(R.layout.page_home_canvas, parent, false);
        return new HomePageViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof CustomizePageViewHolder) {
            ((CustomizePageViewHolder) holder).bind();
        } else if (holder instanceof HomePageViewHolder && position < pages.size()) {
            ((HomePageViewHolder) holder).bind(pages.get(position));
        }
    }

    @Override
    public int getItemCount() {
        return pages.size() + 1;
    }

    private void persistReorderedTiles() {
        List<AppInfo> reordered = new ArrayList<>();
        List<String> orderedPackages = new ArrayList<>();
        for (PageModel page : pages) {
            for (AppInfo app : page.apps) {
                if (app != null && app.getPackageName() != null) {
                    reordered.add(app);
                    orderedPackages.add(app.getPackageName());
                }
            }
        }
        sourceHomeApps.clear();
        sourceHomeApps.addAll(reordered);
        LauncherPreferences.getInstance(context).setHomeTilePackages(orderedPackages);
        if (canvasListener != null) {
            canvasListener.onHomeTilesReordered(orderedPackages);
        }
    }

    class HomePageViewHolder extends RecyclerView.ViewHolder {
        final View pageRoot;
        final WidgetSlotHost widgetSlotHost;
        final RecyclerView appsRecyclerView;
        final TextView emptyHint;
        final ModernAppAdapter tileAdapter;
        final GridLayoutManager gridLayoutManager;
        private PageModel boundModel;
        private boolean movedDuringDrag = false;

        HomePageViewHolder(@NonNull View itemView) {
            super(itemView);
            pageRoot = itemView.findViewById(R.id.homePageRoot);
            widgetSlotHost = itemView.findViewById(R.id.pageWidgetHost);
            appsRecyclerView = itemView.findViewById(R.id.pageAppsRecyclerView);
            emptyHint = itemView.findViewById(R.id.pageEmptyHint);

            gridLayoutManager = new GridLayoutManager(itemView.getContext(), spanCount);
            appsRecyclerView.setLayoutManager(gridLayoutManager);
            appsRecyclerView.setHasFixedSize(false);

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
            appsRecyclerView.setAdapter(tileAdapter);

            attachDragAndDrop();

            View.OnLongClickListener canvasLongPress = v -> {
                if (canvasListener != null) {
                    canvasListener.onLongPressCanvas();
                    return true;
                }
                return false;
            };
            itemView.setOnLongClickListener(canvasLongPress);
            if (pageRoot != null) {
                pageRoot.setOnLongClickListener(canvasLongPress);
            }
        }

        private void attachDragAndDrop() {
            ItemTouchHelper.SimpleCallback callback = new ItemTouchHelper.SimpleCallback(
                    ItemTouchHelper.UP | ItemTouchHelper.DOWN | ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT,
                    0) {
                @Override
                public boolean isLongPressDragEnabled() {
                    return true;
                }

                @Override
                public boolean isItemViewSwipeEnabled() {
                    return false;
                }

                @Override
                public boolean onMove(@NonNull RecyclerView recyclerView,
                                      @NonNull RecyclerView.ViewHolder viewHolder,
                                      @NonNull RecyclerView.ViewHolder target) {
                    int from = viewHolder.getBindingAdapterPosition();
                    int to = target.getBindingAdapterPosition();
                    if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION || from == to) {
                        return false;
                    }
                    if (tileAdapter.moveItem(from, to)) {
                        if (boundModel != null && from < boundModel.apps.size() && to < boundModel.apps.size()) {
                            if (from < to) {
                                for (int i = from; i < to; i++) {
                                    Collections.swap(boundModel.apps, i, i + 1);
                                }
                            } else {
                                for (int i = from; i > to; i--) {
                                    Collections.swap(boundModel.apps, i, i - 1);
                                }
                            }
                        }
                        movedDuringDrag = true;
                        viewHolder.itemView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        return true;
                    }
                    return false;
                }

                @Override
                public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                    // Swipe unused
                }

                @Override
                public void onSelectedChanged(@Nullable RecyclerView.ViewHolder viewHolder, int actionState) {
                    super.onSelectedChanged(viewHolder, actionState);
                    if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                        movedDuringDrag = false;
                        float density = viewHolder.itemView.getResources().getDisplayMetrics().density;
                        viewHolder.itemView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                        viewHolder.itemView.animate()
                                .scaleX(1.08f)
                                .scaleY(1.08f)
                                .alpha(0.92f)
                                .translationZ(10f * density)
                                .setDuration(120)
                                .start();
                    }
                }

                @Override
                public void clearView(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
                    super.clearView(recyclerView, viewHolder);
                    viewHolder.itemView.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .alpha(1f)
                            .translationZ(0f)
                            .setDuration(140)
                            .start();
                    if (movedDuringDrag) {
                        movedDuringDrag = false;
                        persistReorderedTiles();
                    }
                }
            };
            new ItemTouchHelper(callback).attachToRecyclerView(appsRecyclerView);
        }

        void bind(@NonNull PageModel model) {
            this.boundModel = model;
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

    class CustomizePageViewHolder extends RecyclerView.ViewHolder {
        private final MaterialCardView headerBadge;
        private final ImageView headerIcon;
        private final TextView pageTitle;
        private final TextView pageSubtitle;

        private final MaterialCardView cardAddApps;
        private final MaterialCardView cardManageWidgets;
        private final MaterialCardView cardWallpaperStyle;
        private final MaterialCardView cardGridIconShape;
        private final MaterialCardView cardQuickLayout;

        private final MaterialCardView iconBgAddApps;
        private final ImageView iconAddApps;
        private final TextView titleAddApps;
        private final TextView descAddApps;
        private final ImageView chevronAddApps;

        private final MaterialCardView iconBgManageWidgets;
        private final ImageView iconManageWidgets;
        private final TextView titleManageWidgets;
        private final TextView descManageWidgets;
        private final ImageView chevronManageWidgets;

        private final MaterialCardView iconBgWallpaperStyle;
        private final ImageView iconWallpaperStyle;
        private final TextView titleWallpaperStyle;
        private final TextView descWallpaperStyle;
        private final ImageView chevronWallpaperStyle;

        private final MaterialCardView iconBgGridIconShape;
        private final ImageView iconGridIconShape;
        private final TextView titleGridIconShape;
        private final TextView descGridIconShape;
        private final ImageView chevronGridIconShape;

        private final TextView labelShowHomeLabels;
        private final MaterialSwitch switchShowHomeLabels;
        private final Chip chipGrid4x4;
        private final Chip chipGrid4x5;
        private final Chip chipGrid5x5;
        private final Chip chipGrid5x6;

        private boolean bindingControls = false;

        CustomizePageViewHolder(@NonNull View itemView) {
            super(itemView);
            headerBadge = itemView.findViewById(R.id.customizeHeaderBadge);
            headerIcon = itemView.findViewById(R.id.customizeHeaderIcon);
            pageTitle = itemView.findViewById(R.id.customizePageTitle);
            pageSubtitle = itemView.findViewById(R.id.customizePageSubtitle);

            cardAddApps = itemView.findViewById(R.id.cardAddApps);
            cardManageWidgets = itemView.findViewById(R.id.cardManageWidgets);
            cardWallpaperStyle = itemView.findViewById(R.id.cardWallpaperStyle);
            cardGridIconShape = itemView.findViewById(R.id.cardGridIconShape);
            cardQuickLayout = itemView.findViewById(R.id.cardQuickLayout);

            iconBgAddApps = itemView.findViewById(R.id.iconBgAddApps);
            iconAddApps = itemView.findViewById(R.id.iconAddApps);
            titleAddApps = itemView.findViewById(R.id.titleAddApps);
            descAddApps = itemView.findViewById(R.id.descAddApps);
            chevronAddApps = itemView.findViewById(R.id.chevronAddApps);

            iconBgManageWidgets = itemView.findViewById(R.id.iconBgManageWidgets);
            iconManageWidgets = itemView.findViewById(R.id.iconManageWidgets);
            titleManageWidgets = itemView.findViewById(R.id.titleManageWidgets);
            descManageWidgets = itemView.findViewById(R.id.descManageWidgets);
            chevronManageWidgets = itemView.findViewById(R.id.chevronManageWidgets);

            iconBgWallpaperStyle = itemView.findViewById(R.id.iconBgWallpaperStyle);
            iconWallpaperStyle = itemView.findViewById(R.id.iconWallpaperStyle);
            titleWallpaperStyle = itemView.findViewById(R.id.titleWallpaperStyle);
            descWallpaperStyle = itemView.findViewById(R.id.descWallpaperStyle);
            chevronWallpaperStyle = itemView.findViewById(R.id.chevronWallpaperStyle);

            iconBgGridIconShape = itemView.findViewById(R.id.iconBgGridIconShape);
            iconGridIconShape = itemView.findViewById(R.id.iconGridIconShape);
            titleGridIconShape = itemView.findViewById(R.id.titleGridIconShape);
            descGridIconShape = itemView.findViewById(R.id.descGridIconShape);
            chevronGridIconShape = itemView.findViewById(R.id.chevronGridIconShape);

            labelShowHomeLabels = itemView.findViewById(R.id.labelShowHomeLabels);
            switchShowHomeLabels = itemView.findViewById(R.id.switchShowHomeLabels);
            chipGrid4x4 = itemView.findViewById(R.id.chipGrid4x4);
            chipGrid4x5 = itemView.findViewById(R.id.chipGrid4x5);
            chipGrid5x5 = itemView.findViewById(R.id.chipGrid5x5);
            chipGrid5x6 = itemView.findViewById(R.id.chipGrid5x6);

            cardAddApps.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (customizePageListener != null) customizePageListener.onAddAppsToHome();
            });
            cardManageWidgets.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (customizePageListener != null) customizePageListener.onOpenWidgetPicker();
            });
            cardWallpaperStyle.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (customizePageListener != null) customizePageListener.onOpenWallpaperStyle();
            });
            cardGridIconShape.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (customizePageListener != null) customizePageListener.onOpenGridAndIconShape();
            });

            switchShowHomeLabels.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (bindingControls) return;
                if (customizePageListener != null) {
                    customizePageListener.onShowHomeLabelsChanged(isChecked);
                }
            });

            bindGridChip(chipGrid4x4, LauncherPreferences.GRID_4X4);
            bindGridChip(chipGrid4x5, LauncherPreferences.GRID_4X5);
            bindGridChip(chipGrid5x5, LauncherPreferences.GRID_5X5);
            bindGridChip(chipGrid5x6, LauncherPreferences.GRID_5X6);

            itemView.setOnLongClickListener(v -> {
                if (canvasListener != null) {
                    canvasListener.onLongPressCanvas();
                    return true;
                }
                return false;
            });
        }

        private void bindGridChip(@Nullable Chip chip, @NonNull String preset) {
            if (chip == null) return;
            chip.setOnClickListener(v -> {
                if (bindingControls) return;
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if (customizePageListener != null) {
                    customizePageListener.onGridPresetChanged(preset);
                }
            });
        }

        void bind() {
            Context ctx = itemView.getContext();
            MonetColorScheme scheme = MonetColorScheme.fromPreferences(ctx);
            LauncherPreferences prefs = LauncherPreferences.getInstance(ctx);

            int cardBg = DynamicColorApplier.withAlpha(scheme.surfaceContainerHigh, 0.88f);
            int quickBg = DynamicColorApplier.withAlpha(scheme.surfaceContainer, 0.86f);
            int strokeColor = DynamicColorApplier.withAlpha(scheme.outlineVariant, 0.45f);

            headerBadge.setCardBackgroundColor(scheme.primaryContainer);
            headerIcon.setImageTintList(ColorStateList.valueOf(scheme.onPrimaryContainer));

            if (useLightTextOnWallpaper) {
                pageTitle.setTextColor(0xFFFFFFFF);
                pageSubtitle.setTextColor(0xCCFFFFFF);
                pageTitle.setShadowLayer(4f, 0f, 1f, 0x80000000);
                pageSubtitle.setShadowLayer(3f, 0f, 1f, 0x66000000);
            } else {
                pageTitle.setTextColor(0xFF1A1C1E);
                pageSubtitle.setTextColor(0xB81A1C1E);
                pageTitle.setShadowLayer(0f, 0f, 0f, 0);
                pageSubtitle.setShadowLayer(0f, 0f, 0f, 0);
            }

            styleCard(cardAddApps, cardBg, strokeColor,
                    iconBgAddApps, iconAddApps, scheme.primaryContainer, scheme.onPrimaryContainer,
                    titleAddApps, descAddApps, chevronAddApps, scheme);
            styleCard(cardManageWidgets, cardBg, strokeColor,
                    iconBgManageWidgets, iconManageWidgets, scheme.secondaryContainer, scheme.onSecondaryContainer,
                    titleManageWidgets, descManageWidgets, chevronManageWidgets, scheme);
            styleCard(cardWallpaperStyle, cardBg, strokeColor,
                    iconBgWallpaperStyle, iconWallpaperStyle, scheme.tertiaryContainer, scheme.onTertiaryContainer,
                    titleWallpaperStyle, descWallpaperStyle, chevronWallpaperStyle, scheme);
            styleCard(cardGridIconShape, cardBg, strokeColor,
                    iconBgGridIconShape, iconGridIconShape, scheme.primaryContainer, scheme.onPrimaryContainer,
                    titleGridIconShape, descGridIconShape, chevronGridIconShape, scheme);

            cardQuickLayout.setCardBackgroundColor(quickBg);
            cardQuickLayout.setStrokeColor(strokeColor);
            labelShowHomeLabels.setTextColor(scheme.onSurface);

            bindingControls = true;
            switchShowHomeLabels.setChecked(prefs.isShowHomeLabels());
            String activeGrid = prefs.getGridPreset();
            if (chipGrid4x4 != null) chipGrid4x4.setChecked(LauncherPreferences.GRID_4X4.equals(activeGrid));
            if (chipGrid4x5 != null) chipGrid4x5.setChecked(LauncherPreferences.GRID_4X5.equals(activeGrid));
            if (chipGrid5x5 != null) chipGrid5x5.setChecked(LauncherPreferences.GRID_5X5.equals(activeGrid));
            if (chipGrid5x6 != null) chipGrid5x6.setChecked(LauncherPreferences.GRID_5X6.equals(activeGrid));
            bindingControls = false;
        }

        private void styleCard(@NonNull MaterialCardView card, int cardBg, int strokeColor,
                               @NonNull MaterialCardView iconBg, @NonNull ImageView icon,
                               int iconBgColor, int iconTintColor,
                               @NonNull TextView title, @NonNull TextView desc,
                               @NonNull ImageView chevron, @NonNull MonetColorScheme scheme) {
            card.setCardBackgroundColor(cardBg);
            card.setStrokeColor(strokeColor);
            iconBg.setCardBackgroundColor(iconBgColor);
            icon.setImageTintList(ColorStateList.valueOf(iconTintColor));
            title.setTextColor(scheme.onSurface);
            desc.setTextColor(scheme.onSurfaceVariant);
            chevron.setImageTintList(ColorStateList.valueOf(scheme.onSurfaceVariant));
        }
    }
}
