package com.example.brahmastra.widgets;

import android.appwidget.AppWidgetHostView;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Interactive Material 3 resize frame with draggable top/bottom handles, live row-span badge,
 * rounded highlight border, and haptic row snapping.
 * Works for both third-party {@link AppWidgetHostView}s and built-in Brahmastra widgets.
 */
public class WidgetResizeFrame extends FrameLayout {

    public static final int ROW_HEIGHT_DP = 72;

    public interface OnResizeListener {
        void onResizeCommitted(@NonNull String widgetId, int newRowSpan);
        void onResizeDone(@NonNull String widgetId);
        default void onMoveWidget(@NonNull String widgetId, int verticalDelta, int pageDelta) {}
    }

    @NonNull private final String widgetId;
    @NonNull private final View contentView;
    @Nullable private OnResizeListener resizeListener;

    private final float density;
    private final float rowHeightPx;
    private final float minHeightPx;
    private final float maxHeightPx;
    private final float borderRadiusPx;
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF borderRect = new RectF();

    private final TextView sizeBadge;
    private final TextView doneButton;
    private final android.widget.LinearLayout moveBar;

    private boolean resizeModeActive = false;
    private int currentRowSpan = 2;
    private int lastHapticRowSpan = 2;
    private int activeDragEdge = 0; // -1 = top, +1 = bottom, 0 = none
    private float dragStartRawY = 0f;
    private float dragStartHeightPx = 0f;

    public WidgetResizeFrame(
            @NonNull Context context,
            @NonNull String widgetId,
            @NonNull View contentView,
            int initialRowSpan) {
        super(context);
        this.widgetId = widgetId;
        this.contentView = contentView;
        this.density = context.getResources().getDisplayMetrics().density;
        this.rowHeightPx = ROW_HEIGHT_DP * density;
        this.minHeightPx = WidgetRegistry.MIN_WIDGET_ROW_SPAN * rowHeightPx;
        this.maxHeightPx = WidgetRegistry.MAX_WIDGET_ROW_SPAN * rowHeightPx;
        this.borderRadiusPx = 18f * density;
        this.currentRowSpan = Math.max(WidgetRegistry.MIN_WIDGET_ROW_SPAN,
                Math.min(WidgetRegistry.MAX_WIDGET_ROW_SPAN, initialRowSpan));
        this.lastHapticRowSpan = this.currentRowSpan;

        int accentColor = resolveThemeColor(context,
                androidx.appcompat.R.attr.colorPrimary, Color.rgb(103, 80, 164));
        int onAccentColor = resolveThemeColor(context,
                com.google.android.material.R.attr.colorOnPrimary, Color.WHITE);

        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(2.5f * density);
        borderPaint.setColor(accentColor);

        handleFillPaint.setStyle(Paint.Style.FILL);
        handleFillPaint.setColor(accentColor);

        handleStrokePaint.setStyle(Paint.Style.STROKE);
        handleStrokePaint.setStrokeWidth(2f * density);
        handleStrokePaint.setColor(Color.WHITE);

        setClipChildren(false);
        setClipToPadding(false);
        setWillNotDraw(false);

        int initialHeight = Math.round(currentRowSpan * rowHeightPx);
        LayoutParams contentLp = new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                contentView instanceof AppWidgetHostView ? initialHeight : ViewGroup.LayoutParams.WRAP_CONTENT);
        if (!(contentView instanceof AppWidgetHostView)) {
            contentView.setMinimumHeight(initialHeight);
        }
        addView(contentView, contentLp);

        // Live row-span pill badge
        sizeBadge = new TextView(context);
        sizeBadge.setText(formatRowLabel(currentRowSpan));
        sizeBadge.setTextSize(11f);
        sizeBadge.setTextColor(onAccentColor);
        sizeBadge.setPadding(
                Math.round(10f * density), Math.round(3f * density),
                Math.round(10f * density), Math.round(3f * density));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(accentColor);
        badgeBg.setCornerRadius(12f * density);
        sizeBadge.setBackground(badgeBg);
        sizeBadge.setVisibility(GONE);
        LayoutParams badgeLp = new LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        badgeLp.setMargins(Math.round(10f * density), Math.round(8f * density), 0, 0);
        addView(sizeBadge, badgeLp);

        // Done pill button
        doneButton = new TextView(context);
        doneButton.setText("Done");
        doneButton.setTextSize(11.5f);
        doneButton.setTextColor(onAccentColor);
        doneButton.setPadding(
                Math.round(12f * density), Math.round(4f * density),
                Math.round(12f * density), Math.round(4f * density));
        GradientDrawable doneBg = new GradientDrawable();
        doneBg.setColor(accentColor);
        doneBg.setCornerRadius(14f * density);
        doneButton.setBackground(doneBg);
        doneButton.setVisibility(GONE);
        doneButton.setClickable(true);
        doneButton.setFocusable(true);
        doneButton.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            setResizeModeActive(false);
            if (resizeListener != null) {
                resizeListener.onResizeDone(widgetId);
            }
        });
        LayoutParams doneLp = new LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        doneLp.setMargins(0, Math.round(6f * density), Math.round(10f * density), 0);
        addView(doneButton, doneLp);

        // Quick move & cross-slide shift bar shown during resize/edit mode
        moveBar = new android.widget.LinearLayout(context);
        moveBar.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        moveBar.setGravity(Gravity.CENTER_VERTICAL);
        moveBar.setPadding(Math.round(6f * density), Math.round(3f * density),
                Math.round(6f * density), Math.round(3f * density));
        GradientDrawable moveBg = new GradientDrawable();
        moveBg.setColor(accentColor);
        moveBg.setCornerRadius(16f * density);
        moveBar.setBackground(moveBg);
        moveBar.setElevation(4f * density);
        moveBar.setVisibility(GONE);

        moveBar.addView(createMoveButton(context, "←", "Previous slide", onAccentColor, () -> {
            if (resizeListener != null) resizeListener.onMoveWidget(widgetId, 0, -1);
        }));
        moveBar.addView(createMoveButton(context, "↑", "Move up", onAccentColor, () -> {
            if (resizeListener != null) resizeListener.onMoveWidget(widgetId, -1, 0);
        }));
        moveBar.addView(createMoveButton(context, "↓", "Move down", onAccentColor, () -> {
            if (resizeListener != null) resizeListener.onMoveWidget(widgetId, 1, 0);
        }));
        moveBar.addView(createMoveButton(context, "→", "Next slide", onAccentColor, () -> {
            if (resizeListener != null) resizeListener.onMoveWidget(widgetId, 0, 1);
        }));

        LayoutParams moveLp = new LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        moveLp.setMargins(0, 0, 0, Math.round(8f * density));
        addView(moveBar, moveLp);
    }

    private TextView createMoveButton(
            @NonNull Context context,
            @NonNull String glyph,
            @NonNull String description,
            int textColor,
            @NonNull Runnable action) {
        TextView btn = new TextView(context);
        btn.setText(glyph);
        btn.setTextSize(14f);
        btn.setTextColor(textColor);
        btn.setContentDescription(description);
        btn.setGravity(Gravity.CENTER);
        int padH = Math.round(10f * density);
        int padV = Math.round(3f * density);
        btn.setPadding(padH, padV, padH, padV);
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            action.run();
        });
        return btn;
    }

    @NonNull
    public String getWidgetId() {
        return widgetId;
    }

    @NonNull
    public View getContentView() {
        return contentView;
    }

    public boolean isResizeModeActive() {
        return resizeModeActive;
    }

    public void setOnResizeListener(@Nullable OnResizeListener listener) {
        this.resizeListener = listener;
    }

    public void setResizeModeActive(boolean active) {
        if (this.resizeModeActive == active) {
            return;
        }
        this.resizeModeActive = active;
        sizeBadge.setText(formatRowLabel(currentRowSpan));
        sizeBadge.setVisibility(active ? VISIBLE : GONE);
        doneButton.setVisibility(active ? VISIBLE : GONE);
        moveBar.setVisibility(active ? VISIBLE : GONE);
        invalidate();
    }

    /**
     * Synchronizes the hosted widget's height when resized externally (e.g., via picker or quick actions).
     */
    public void syncRowSpan(int rowSpan) {
        int clamped = clampRowSpan(rowSpan);
        if (clamped == currentRowSpan) {
            return;
        }
        currentRowSpan = clamped;
        lastHapticRowSpan = clamped;
        int heightPx = Math.round(clamped * rowHeightPx);
        applyHeightPx(heightPx);
        sizeBadge.setText(formatRowLabel(clamped));
        AppWidgetHostView hostView = findAppWidgetHostView(contentView);
        if (hostView != null) {
            AppWidgetHostManager.updateHostViewOptions(getContext(), hostView, clamped);
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (!resizeModeActive) {
            return false;
        }
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            int edge = hitTestHandle(ev.getX(), ev.getY());
            if (edge != 0) {
                startHandleDrag(edge, ev.getRawY());
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (!resizeModeActive || activeDragEdge == 0) {
            return super.onTouchEvent(ev);
        }
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_MOVE: {
                float deltaY = ev.getRawY() - dragStartRawY;
                float newHeight = activeDragEdge > 0
                        ? dragStartHeightPx + deltaY
                        : dragStartHeightPx - deltaY;
                newHeight = Math.max(minHeightPx, Math.min(maxHeightPx, newHeight));
                applyHeightPx(Math.round(newHeight));

                int snappedRow = clampRowSpan(Math.round(newHeight / rowHeightPx));
                sizeBadge.setText(formatRowLabel(snappedRow));
                if (snappedRow != lastHapticRowSpan) {
                    lastHapticRowSpan = snappedRow;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                float finalHeight = getCurrentContentHeightPx();
                int snappedRow = clampRowSpan(Math.round(finalHeight / rowHeightPx));
                currentRowSpan = snappedRow;
                lastHapticRowSpan = snappedRow;
                applyHeightPx(Math.round(snappedRow * rowHeightPx));
                sizeBadge.setText(formatRowLabel(snappedRow));
                activeDragEdge = 0;
                requestParentDisallowIntercept(false);

                AppWidgetHostView hostView = findAppWidgetHostView(contentView);
                if (hostView != null) {
                    AppWidgetHostManager.updateHostViewOptions(getContext(), hostView, snappedRow);
                }
                if (resizeListener != null) {
                    resizeListener.onResizeCommitted(widgetId, snappedRow);
                }
                return true;
            }
            default:
                return true;
        }
    }

    @Nullable
    private static AppWidgetHostView findAppWidgetHostView(@Nullable View view) {
        if (view instanceof AppWidgetHostView) {
            return (AppWidgetHostView) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                AppWidgetHostView found = findAppWidgetHostView(vg.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        super.dispatchDraw(canvas);
        if (!resizeModeActive) {
            return;
        }
        float inset = 1.5f * density;
        borderRect.set(inset, inset, getWidth() - inset, getHeight() - inset);
        canvas.drawRoundRect(borderRect, borderRadiusPx, borderRadiusPx, borderPaint);

        float cx = getWidth() / 2f;
        float handleRadius = 7f * density;
        // Top handle dot
        canvas.drawCircle(cx, inset, handleRadius, handleFillPaint);
        canvas.drawCircle(cx, inset, handleRadius, handleStrokePaint);
        // Bottom handle dot
        canvas.drawCircle(cx, getHeight() - inset, handleRadius, handleFillPaint);
        canvas.drawCircle(cx, getHeight() - inset, handleRadius, handleStrokePaint);
    }

    private int hitTestHandle(float x, float y) {
        float touchBand = 24f * density;
        float cx = getWidth() / 2f;
        float handleHalfWidth = Math.max(48f * density, getWidth() * 0.25f);
        boolean inCenterX = Math.abs(x - cx) <= handleHalfWidth;
        if (!inCenterX) {
            return 0;
        }
        if (y <= touchBand) {
            return -1; // top handle
        }
        if (y >= getHeight() - touchBand) {
            return 1; // bottom handle
        }
        return 0;
    }

    private void startHandleDrag(int edge, float rawY) {
        activeDragEdge = edge;
        dragStartRawY = rawY;
        dragStartHeightPx = getCurrentContentHeightPx();
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        requestParentDisallowIntercept(true);
    }

    private float getCurrentContentHeightPx() {
        int h = contentView.getHeight();
        return h > 0 ? h : currentRowSpan * rowHeightPx;
    }

    private void applyHeightPx(int heightPx) {
        ViewGroup.LayoutParams lp = contentView.getLayoutParams();
        if (lp != null) {
            contentView.setMinimumHeight(heightPx);
            lp.height = heightPx;
            contentView.setLayoutParams(lp);
            AppWidgetHostView hostView = findAppWidgetHostView(contentView);
            if (hostView != null && hostView != contentView) {
                ViewGroup.LayoutParams hostLp = hostView.getLayoutParams();
                if (hostLp != null) {
                    hostLp.height = heightPx;
                    hostView.setLayoutParams(hostLp);
                }
            }
        }
        requestLayout();
        invalidate();
    }

    private void requestParentDisallowIntercept(boolean disallow) {
        ViewParent p = getParent();
        while (p != null) {
            p.requestDisallowInterceptTouchEvent(disallow);
            p = p.getParent();
        }
    }

    private static int clampRowSpan(int rows) {
        return Math.max(WidgetRegistry.MIN_WIDGET_ROW_SPAN,
                Math.min(WidgetRegistry.MAX_WIDGET_ROW_SPAN, rows));
    }

    @NonNull
    private static String formatRowLabel(int rows) {
        return rows == 1 ? "1 row" : rows + " rows";
    }

    private static int resolveThemeColor(@NonNull Context ctx, int attrRes, int fallback) {
        TypedValue tv = new TypedValue();
        return ctx.getTheme().resolveAttribute(attrRes, tv, true) ? tv.data : fallback;
    }
}
