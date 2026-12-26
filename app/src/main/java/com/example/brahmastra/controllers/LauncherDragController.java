package com.example.brahmastra.controllers;

import android.content.ClipData;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.DragEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.viewpager2.widget.ViewPager2;

import com.example.brahmastra.adapters.HomePagerAdapter;
import com.example.brahmastra.adapters.ModernAppAdapter;
import com.example.brahmastra.models.AppInfo;
import com.example.brahmastra.utils.UiPolishUtils;
import com.example.brahmastra.views.PageIndicatorView;

import java.lang.ref.WeakReference;

/**
 * Controller encapsulating cross-slide drag-and-drop, edge-zone dwell paging,
 * dynamic temporary slide creation, and safe view/handler cleanup.
 */
public final class LauncherDragController {

    private static final String TAG = "LauncherDragController";
    private static final float DRAG_EDGE_ZONE_DP = 48f;
    private static final long DRAG_EDGE_DWELL_MS = 420L;

    public interface Callbacks {
        boolean isActivityActive();
        void onCloseDrawerForDrag();
        boolean onAppDropped(@NonNull String packageName, int targetPage);
        void onDragEndedPrune();
        void onStationaryLongPressFallback(@NonNull AppInfo appInfo);
    }

    private final int touchSlop;
    private final float dragEdgeZonePx;
    private final int maxHomePages;
    private final Callbacks callbacks;

    @Nullable
    private View dragEdgeLeft;
    @Nullable
    private View dragEdgeRight;
    @Nullable
    private ViewPager2 homeViewPager;
    @Nullable
    private HomePagerAdapter homePagerAdapter;
    @Nullable
    private PageIndicatorView homePageIndicator;

    private Handler dragHandler = new Handler(Looper.getMainLooper());
    private int activeEdgeDirection = 0; // -1 left, 0 none, +1 right
    private boolean tempSlideCreatedForDrag = false;
    private float dragStartX = -1f;
    private float dragStartY = -1f;
    private boolean dragMovedPastSlop = false;
    @Nullable
    private AppInfo lastDraggedApp = null;
    @Nullable
    private WeakReference<View> draggedViewRef = null;

    private final Runnable leftEdgeDwellRunnable = () -> {
        if (homeViewPager == null) return;
        int current = homeViewPager.getCurrentItem();
        if (current > 0) {
            UiPolishUtils.performClockTickHaptic(homeViewPager);
            homeViewPager.setCurrentItem(current - 1, true);
        }
    };

    private final Runnable rightEdgeDwellRunnable;

    public LauncherDragController(int touchSlop, float density, int maxHomePages, @NonNull Callbacks callbacks) {
        this.touchSlop = touchSlop;
        this.dragEdgeZonePx = DRAG_EDGE_ZONE_DP * density;
        this.maxHomePages = maxHomePages;
        this.callbacks = callbacks;
        this.rightEdgeDwellRunnable = () -> {
            if (homeViewPager == null || homePagerAdapter == null) return;
            int current = homeViewPager.getCurrentItem();
            int count = homePagerAdapter.getItemCount();
            if (current < count - 1) {
                UiPolishUtils.performClockTickHaptic(homeViewPager);
                homeViewPager.setCurrentItem(current + 1, true);
            } else if (current == count - 1 && !tempSlideCreatedForDrag && count < this.maxHomePages) {
                tempSlideCreatedForDrag = true;
                int newIndex = homePagerAdapter.appendTemporaryEmptyPage();
                if (homePageIndicator != null) {
                    homePageIndicator.syncFromPagerAdapter(homeViewPager);
                }
                UiPolishUtils.performClockTickHaptic(homeViewPager);
                homeViewPager.setCurrentItem(newIndex, true);
            }
        };
    }

    public void attachViews(
            @Nullable View dropTarget,
            @Nullable View dragEdgeLeft,
            @Nullable View dragEdgeRight,
            @Nullable ViewPager2 homeViewPager,
            @Nullable HomePagerAdapter homePagerAdapter,
            @Nullable PageIndicatorView homePageIndicator) {
        this.dragEdgeLeft = dragEdgeLeft;
        this.dragEdgeRight = dragEdgeRight;
        this.homeViewPager = homeViewPager;
        this.homePagerAdapter = homePagerAdapter;
        this.homePageIndicator = homePageIndicator;

        if (dropTarget == null) {
            return;
        }
        dropTarget.setOnDragListener((v, event) -> onDragEvent(v, event));
    }

    public void startAppDrag(@NonNull AppInfo appInfo, @NonNull View iconView, boolean fromDrawer, int sourcePage) {
        if (!callbacks.isActivityActive()) {
            return;
        }
        lastDraggedApp = appInfo;
        dragMovedPastSlop = false;
        tempSlideCreatedForDrag = false;
        activeEdgeDirection = 0;

        ModernAppAdapter.DragPayload payload =
                new ModernAppAdapter.DragPayload(appInfo.getPackageName(), fromDrawer, sourcePage);
        ClipData clip = ClipData.newPlainText("app_pkg", appInfo.getPackageName());
        View.DragShadowBuilder shadow = new ModernAppAdapter.ScaledIconShadowBuilder(iconView);

        if (fromDrawer) {
            callbacks.onCloseDrawerForDrag();
        } else {
            iconView.setAlpha(0.35f);
            draggedViewRef = new WeakReference<>(iconView);
        }

        try {
            iconView.startDragAndDrop(clip, shadow, payload, View.DRAG_FLAG_OPAQUE);
        } catch (Exception e) {
            Log.w(TAG, "startDragAndDrop failed", e);
            restoreDraggedViewAlpha();
            callbacks.onStationaryLongPressFallback(appInfo);
        }
    }

    private boolean onDragEvent(@NonNull View v, @NonNull DragEvent event) {
        Object local = event.getLocalState();
        if (!(local instanceof ModernAppAdapter.DragPayload)) {
            return false;
        }
        ModernAppAdapter.DragPayload payload = (ModernAppAdapter.DragPayload) local;
        switch (event.getAction()) {
            case DragEvent.ACTION_DRAG_STARTED:
                dragStartX = -1f;
                dragStartY = -1f;
                dragMovedPastSlop = false;
                return true;

            case DragEvent.ACTION_DRAG_LOCATION: {
                float x = event.getX();
                float y = event.getY();
                if (dragStartX < 0f || dragStartY < 0f) {
                    dragStartX = x;
                    dragStartY = y;
                } else if (!dragMovedPastSlop
                        && Math.hypot(x - dragStartX, y - dragStartY) > touchSlop) {
                    dragMovedPastSlop = true;
                }
                handleDragEdgeDwell(x, v.getWidth());
                return true;
            }

            case DragEvent.ACTION_DRAG_EXITED:
                cancelEdgeDwell();
                return true;

            case DragEvent.ACTION_DROP: {
                cancelEdgeDwell();
                int targetPage = homeViewPager != null ? homeViewPager.getCurrentItem() : 0;
                return callbacks.onAppDropped(payload.packageName, targetPage);
            }

            case DragEvent.ACTION_DRAG_ENDED: {
                cancelEdgeDwell();
                tempSlideCreatedForDrag = false;
                restoreDraggedViewAlpha();
                callbacks.onDragEndedPrune();

                if (!event.getResult() && !dragMovedPastSlop && lastDraggedApp != null) {
                    AppInfo target = lastDraggedApp;
                    lastDraggedApp = null;
                    callbacks.onStationaryLongPressFallback(target);
                } else {
                    lastDraggedApp = null;
                }
                return true;
            }

            default:
                return false;
        }
    }

    private void handleDragEdgeDwell(float x, int width) {
        if (homeViewPager == null || homePagerAdapter == null || dragHandler == null || width <= 0) {
            return;
        }
        int current = homeViewPager.getCurrentItem();
        int count = homePagerAdapter.getItemCount();

        if (x < dragEdgeZonePx && current > 0) {
            if (activeEdgeDirection != -1) {
                cancelEdgeDwell();
                activeEdgeDirection = -1;
                showDragEdgeIndicator(dragEdgeLeft, true);
                dragHandler.postDelayed(leftEdgeDwellRunnable, DRAG_EDGE_DWELL_MS);
            }
        } else if (x > width - dragEdgeZonePx
                && (current < count - 1 || (!tempSlideCreatedForDrag && count < maxHomePages))) {
            if (activeEdgeDirection != 1) {
                cancelEdgeDwell();
                activeEdgeDirection = 1;
                showDragEdgeIndicator(dragEdgeRight, true);
                dragHandler.postDelayed(rightEdgeDwellRunnable, DRAG_EDGE_DWELL_MS);
            }
        } else {
            cancelEdgeDwell();
        }
    }

    public void cancelEdgeDwell() {
        activeEdgeDirection = 0;
        if (dragHandler != null) {
            dragHandler.removeCallbacks(leftEdgeDwellRunnable);
            dragHandler.removeCallbacks(rightEdgeDwellRunnable);
        }
        showDragEdgeIndicator(dragEdgeLeft, false);
        showDragEdgeIndicator(dragEdgeRight, false);
    }

    private void showDragEdgeIndicator(@Nullable View indicator, boolean show) {
        if (indicator == null) {
            return;
        }
        indicator.animate().cancel();
        if (show) {
            indicator.setVisibility(View.VISIBLE);
            indicator.animate().alpha(0.85f).setDuration(140L).start();
        } else {
            indicator.animate().alpha(0f).setDuration(120L)
                    .withEndAction(() -> indicator.setVisibility(View.GONE))
                    .start();
        }
    }

    public void restoreDraggedViewAlpha() {
        if (draggedViewRef != null) {
            View v = draggedViewRef.get();
            if (v != null) {
                v.setAlpha(1f);
            }
            draggedViewRef = null;
        }
    }

    public void cleanup() {
        cancelEdgeDwell();
        if (dragHandler != null) {
            dragHandler.removeCallbacksAndMessages(null);
            dragHandler = null;
        }
        restoreDraggedViewAlpha();
        dragEdgeLeft = null;
        dragEdgeRight = null;
        homeViewPager = null;
        homePagerAdapter = null;
        homePageIndicator = null;
        lastDraggedApp = null;
    }
}
