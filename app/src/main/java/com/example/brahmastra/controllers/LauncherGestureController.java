package com.example.brahmastra.controllers;

import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.example.brahmastra.utils.UiPolishUtils;
import com.google.android.material.bottomsheet.BottomSheetBehavior;

/**
 * Zone-based gesture controller for opening and closing the Brahmastra App Drawer.
 * Reuses a single {@link VelocityTracker} with zero per-frame allocations and
 * leaves the top 72% of the home canvas unobstructed for ViewPager2 paging and scrolling.
 */
public final class LauncherGestureController {

    public interface Callbacks {
        void onOpenDrawerRequested();
        void onCloseDrawerRequested();
    }

    private static final float EDGE_GESTURE_EXCLUSION_DP = 28f;
    private static final float DRAWER_OPEN_ZONE_FRACTION = 0.28f;
    private static final float DRAWER_OPEN_MIN_DISTANCE_DP = 56f;
    private static final float DRAWER_OPEN_MIN_VELOCITY_DP_S = 350f;
    private static final float DRAWER_CLOSE_HEADER_ZONE_DP = 96f;
    private static final float DRAWER_CLOSE_MIN_DISTANCE_DP = 56f;
    private static final float DRAWER_CLOSE_MIN_VELOCITY_DP_S = 350f;
    private static final float VERTICAL_ANGLE_RATIO = 1.5f;

    private static final int GESTURE_NONE = 0;
    private static final int GESTURE_HOME_OPEN_DRAWER = 1;
    private static final int GESTURE_DRAWER_CLOSE = 2;

    private final int touchSlop;
    private final float edgeExclusionPx;
    private final float openMinDistancePx;
    private final float openMinVelocityPxPerSec;
    private final float closeHeaderZonePx;
    private final float closeMinDistancePx;
    private final float closeMinVelocityPxPerSec;
    private final Callbacks callbacks;

    private float swipeDownX;
    private float swipeDownY;
    private int activeGestureMode = GESTURE_NONE;
    private boolean gestureTriggered = false;
    @Nullable
    private VelocityTracker velocityTracker;

    public LauncherGestureController(int touchSlop, float density, @NonNull Callbacks callbacks) {
        this.touchSlop = touchSlop;
        this.edgeExclusionPx = EDGE_GESTURE_EXCLUSION_DP * density;
        this.openMinDistancePx = DRAWER_OPEN_MIN_DISTANCE_DP * density;
        this.openMinVelocityPxPerSec = DRAWER_OPEN_MIN_VELOCITY_DP_S * density;
        this.closeHeaderZonePx = DRAWER_CLOSE_HEADER_ZONE_DP * density;
        this.closeMinDistancePx = DRAWER_CLOSE_MIN_DISTANCE_DP * density;
        this.closeMinVelocityPxPerSec = DRAWER_CLOSE_MIN_VELOCITY_DP_S * density;
        this.callbacks = callbacks;
    }

    /**
     * Evaluates a touch event from {@code Activity.dispatchTouchEvent()}.
     *
     * @return {@code true} if the gesture consumed the event (caller should return {@code true}
     *         after cancelling downstream touch dispatch).
     */
    public boolean handleTouchEvent(
            @NonNull MotionEvent ev,
            @Nullable BottomSheetBehavior<View> bottomSheetBehavior,
            @Nullable View coordinatorLayout,
            @Nullable View appDrawerContainer,
            @Nullable RecyclerView appsRecyclerView) {
        if (bottomSheetBehavior == null || coordinatorLayout == null) {
            return false;
        }

        int state = bottomSheetBehavior.getState();
        int action = ev.getActionMasked();

        if (action == MotionEvent.ACTION_DOWN) {
            swipeDownX = ev.getX();
            swipeDownY = ev.getY();
            gestureTriggered = false;
            activeGestureMode = GESTURE_NONE;

            if (velocityTracker == null) {
                velocityTracker = VelocityTracker.obtain();
            } else {
                velocityTracker.clear();
            }
            velocityTracker.addMovement(ev);

            float rootW = coordinatorLayout.getWidth();
            float rootH = coordinatorLayout.getHeight();
            boolean inCenterX = swipeDownX >= edgeExclusionPx && swipeDownX <= (rootW - edgeExclusionPx);

            if (inCenterX && rootH > 0f) {
                if (state == BottomSheetBehavior.STATE_HIDDEN) {
                    if (swipeDownY >= rootH * (1f - DRAWER_OPEN_ZONE_FRACTION)) {
                        activeGestureMode = GESTURE_HOME_OPEN_DRAWER;
                    }
                } else if (state == BottomSheetBehavior.STATE_EXPANDED && appDrawerContainer != null) {
                    float drawerTop = appDrawerContainer.getTop();
                    boolean inHeaderZone = swipeDownY >= drawerTop
                            && swipeDownY <= drawerTop + closeHeaderZonePx;
                    boolean appsAtTop = appsRecyclerView == null || !appsRecyclerView.canScrollVertically(-1);
                    if (inHeaderZone || appsAtTop) {
                        activeGestureMode = GESTURE_DRAWER_CLOSE;
                    }
                }
            }
            return false;
        }

        if (velocityTracker != null) {
            velocityTracker.addMovement(ev);
        }

        if (action == MotionEvent.ACTION_MOVE && activeGestureMode != GESTURE_NONE && !gestureTriggered) {
            float dx = ev.getX() - swipeDownX;
            float dy = ev.getY() - swipeDownY;
            float absDx = Math.abs(dx);
            float absDy = Math.abs(dy);

            if (activeGestureMode == GESTURE_HOME_OPEN_DRAWER) {
                if (absDx > touchSlop && absDx > absDy) {
                    activeGestureMode = GESTURE_NONE;
                } else if (dy < 0f && absDy > absDx * VERTICAL_ANGLE_RATIO && absDy >= openMinDistancePx) {
                    gestureTriggered = true;
                    UiPolishUtils.performGestureStartHaptic(coordinatorLayout);
                    callbacks.onOpenDrawerRequested();
                    return true;
                }
            } else if (activeGestureMode == GESTURE_DRAWER_CLOSE) {
                if (absDx > touchSlop && absDx > absDy) {
                    activeGestureMode = GESTURE_NONE;
                } else if (dy > 0f && absDy > absDx * VERTICAL_ANGLE_RATIO && absDy >= closeMinDistancePx) {
                    gestureTriggered = true;
                    UiPolishUtils.performGestureEndHaptic(appDrawerContainer);
                    callbacks.onCloseDrawerRequested();
                    return true;
                }
            }
            return false;
        }

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            boolean consume = gestureTriggered;
            if (!gestureTriggered && action == MotionEvent.ACTION_UP && activeGestureMode != GESTURE_NONE) {
                float dx = ev.getX() - swipeDownX;
                float dy = ev.getY() - swipeDownY;
                float absDx = Math.abs(dx);
                float absDy = Math.abs(dy);
                float vy = 0f;
                if (velocityTracker != null) {
                    velocityTracker.computeCurrentVelocity(1000);
                    vy = velocityTracker.getYVelocity();
                }

                if (activeGestureMode == GESTURE_HOME_OPEN_DRAWER
                        && dy < 0f
                        && absDy > absDx * VERTICAL_ANGLE_RATIO
                        && absDy >= touchSlop * 2f
                        && vy <= -openMinVelocityPxPerSec) {
                    UiPolishUtils.performGestureStartHaptic(coordinatorLayout);
                    callbacks.onOpenDrawerRequested();
                    consume = true;
                } else if (activeGestureMode == GESTURE_DRAWER_CLOSE
                        && dy > 0f
                        && absDy > absDx * VERTICAL_ANGLE_RATIO
                        && absDy >= touchSlop * 2f
                        && vy >= closeMinVelocityPxPerSec) {
                    UiPolishUtils.performGestureEndHaptic(appDrawerContainer);
                    callbacks.onCloseDrawerRequested();
                    consume = true;
                }
            }

            activeGestureMode = GESTURE_NONE;
            gestureTriggered = false;
            recycle();
            return consume;
        }

        return false;
    }

    public void recycle() {
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
    }
}
