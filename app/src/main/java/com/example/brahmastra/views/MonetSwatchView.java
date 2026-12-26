package com.example.brahmastra.views;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.OvershootInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.drawable.DrawableCompat;

import com.example.brahmastra.R;
import com.example.brahmastra.utils.MonetColorScheme;

/**
 * Authentic Pixel 3-segment circular Material You color swatch.
 * Renders top semicircle (primary), bottom-left quadrant (secondary),
 * and bottom-right quadrant (primaryContainer), with an animated outer
 * selection ring and centered checkmark badge.
 */
public class MonetSwatchView extends View {

    private static final float DEFAULT_SIZE_DP = 56f;
    private static final float RING_STROKE_DP = 2.5f;
    private static final float RING_GAP_DP = 2.5f;
    private static final float BADGE_SIZE_DP = 24f;
    private static final float ICON_SIZE_DP = 16f;
    private static final float ADD_ICON_SIZE_DP = 24f;
    private static final long SELECTION_ANIM_MS = 180L;

    private final Paint segmentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF circleBounds = new RectF();
    private final RectF ringBounds = new RectF();

    private int primaryColor = 0xFF1A73E8;
    private int secondaryColor = 0xFF535F70;
    private int containerColor = 0xFFD3E3FD;
    private int ringColor = 0xFF0B57D0;
    private int checkTintColor = Color.WHITE;
    private int addTileBgColor = 0xFFE9EEF6;
    private int addTileIconColor = 0xFF1F1F1F;

    private boolean isSelectedState = false;
    private boolean isCustomAddTile = false;
    private int activeCustomColor = 0;

    private float selectionProgress = 0f;
    @Nullable
    private ValueAnimator selectionAnimator;

    @Nullable
    private Drawable checkDrawable;
    @Nullable
    private Drawable addDrawable;
    @Nullable
    private Drawable editDrawable;

    private final float density;

    public MonetSwatchView(@NonNull Context context) {
        this(context, null);
    }

    public MonetSwatchView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public MonetSwatchView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        density = context.getResources().getDisplayMetrics().density;

        segmentPaint.setStyle(Paint.Style.FILL);

        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(RING_STROKE_DP * density);
        ringPaint.setColor(ringColor);

        badgePaint.setStyle(Paint.Style.FILL);
        badgePaint.setColor(ringColor);

        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1f * density);
        borderPaint.setColor(0x28000000);

        checkDrawable = loadTintedDrawable(context, R.drawable.ic_check_24);
        addDrawable = loadTintedDrawable(context, R.drawable.ic_add_24);
        editDrawable = loadTintedDrawable(context, R.drawable.ic_edit_24);

        setClickable(true);
        setFocusable(true);
    }

    @Nullable
    private static Drawable loadTintedDrawable(@NonNull Context context, int resId) {
        Drawable d = ContextCompat.getDrawable(context, resId);
        if (d == null) return null;
        return DrawableCompat.wrap(d.mutate());
    }

    /** Updates the 3-segment triad colors (top, bottom-left, bottom-right). */
    public void setColors(int primary, int secondary, int container) {
        this.primaryColor = 0xFF000000 | primary;
        this.secondaryColor = 0xFF000000 | secondary;
        this.containerColor = 0xFF000000 | container;
        invalidate();
    }

    /** Convenience method to bind colors directly from a {@link MonetColorScheme}. */
    public void setScheme(@NonNull MonetColorScheme scheme) {
        int[] triad = scheme.toSwatchTriad();
        setColors(triad[0], triad[1], triad[2]);
    }

    /** Updates the outer selection ring color (and badge fill color). */
    public void setRingColor(int color) {
        this.ringColor = color;
        ringPaint.setColor(color);
        badgePaint.setColor(color);
        double whiteContrast = ColorUtils.calculateContrast(Color.WHITE, color);
        double darkContrast = ColorUtils.calculateContrast(0xFF1F1F1F, color);
        checkTintColor = whiteContrast >= darkContrast ? Color.WHITE : 0xFF1F1F1F;
        invalidate();
    }

    /** Sets colors for the "+ Custom" tonal placeholder circle. */
    public void setCustomAddTileColors(int bgColor, int iconColor) {
        this.addTileBgColor = bgColor;
        this.addTileIconColor = iconColor;
        invalidate();
    }

    /**
     * Switches this swatch into "+ Custom" add/edit mode.
     * If {@code activeCustomColor == 0}, renders a tonal circle with a centered '+' icon.
     * Otherwise renders the active color triad with a subtle edit badge (or checkmark when selected).
     */
    public void setCustomAddMode(boolean isAddTile, int activeCustomColor) {
        this.isCustomAddTile = isAddTile;
        this.activeCustomColor = activeCustomColor == 0 ? 0 : (0xFF000000 | activeCustomColor);
        invalidate();
    }

    /** Animates or snaps the selection ring and checkmark badge. */
    public void setSelectedState(boolean selected, boolean animate) {
        if (this.isSelectedState == selected && selectionAnimator == null) {
            float target = selected ? 1f : 0f;
            if (Math.abs(selectionProgress - target) < 0.001f) {
                return;
            }
        }
        this.isSelectedState = selected;
        if (selectionAnimator != null) {
            selectionAnimator.cancel();
            selectionAnimator = null;
        }
        float target = selected ? 1f : 0f;
        if (!animate || Math.abs(selectionProgress - target) < 0.001f) {
            selectionProgress = target;
            invalidate();
            return;
        }
        selectionAnimator = ValueAnimator.ofFloat(selectionProgress, target);
        selectionAnimator.setDuration(SELECTION_ANIM_MS);
        selectionAnimator.setInterpolator(new OvershootInterpolator(selected ? 1.4f : 0.6f));
        selectionAnimator.addUpdateListener(anim -> {
            selectionProgress = (float) anim.getAnimatedValue();
            invalidate();
        });
        selectionAnimator.start();
    }

    public boolean isSelectedState() {
        return isSelectedState;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (selectionAnimator != null) {
            selectionAnimator.cancel();
            selectionAnimator = null;
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int defaultPx = Math.round(DEFAULT_SIZE_DP * density);
        int width = resolveSize(defaultPx, widthMeasureSpec);
        int height = resolveSize(defaultPx, heightMeasureSpec);
        int size = Math.min(width, height);
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float cx = w / 2f;
        float cy = h / 2f;
        float outerRadius = Math.min(w, h) / 2f;

        float ringStrokePx = RING_STROKE_DP * density;
        float ringGapPx = RING_GAP_DP * density;
        float innerInset = ringStrokePx + ringGapPx;

        float clampedProgress = Math.max(0f, Math.min(1f, selectionProgress));
        float swatchRadius = outerRadius - (innerInset * clampedProgress) - (1f * density);
        if (swatchRadius <= 0f) return;

        circleBounds.set(cx - swatchRadius, cy - swatchRadius, cx + swatchRadius, cy + swatchRadius);

        if (isCustomAddTile && activeCustomColor == 0) {
            segmentPaint.setColor(addTileBgColor);
            canvas.drawOval(circleBounds, segmentPaint);
            canvas.drawOval(circleBounds, borderPaint);
            drawCenteredIcon(canvas, addDrawable, cx, cy, ADD_ICON_SIZE_DP * density, addTileIconColor, 1f);
        } else {
            // Top semicircle (180..360): primary
            segmentPaint.setColor(primaryColor);
            canvas.drawArc(circleBounds, 180f, 180f, true, segmentPaint);

            // Bottom-left quadrant (90..180): secondary
            segmentPaint.setColor(secondaryColor);
            canvas.drawArc(circleBounds, 90f, 90f, true, segmentPaint);

            // Bottom-right quadrant (0..90): container
            segmentPaint.setColor(containerColor);
            canvas.drawArc(circleBounds, 0f, 90f, true, segmentPaint);

            // Subtle hairline border for light swatches
            canvas.drawOval(circleBounds, borderPaint);

            if (isCustomAddTile && selectionProgress < 0.25f) {
                float editBadgeRadius = (10f * density);
                badgePaint.setColor(0xD9000000);
                canvas.drawCircle(cx, cy, editBadgeRadius, badgePaint);
                badgePaint.setColor(ringColor);
                drawCenteredIcon(canvas, editDrawable, cx, cy, 13f * density, Color.WHITE, 1f);
            }
        }

        // Outer animated selection ring
        if (selectionProgress > 0.01f) {
            float ringRadius = outerRadius - (ringStrokePx / 2f);
            ringBounds.set(cx - ringRadius, cy - ringRadius, cx + ringRadius, cy + ringRadius);
            ringPaint.setAlpha(Math.round(255f * clampedProgress));
            canvas.drawOval(ringBounds, ringPaint);
            ringPaint.setAlpha(255);

            // Centered checkmark badge
            float badgeScale = Math.max(0f, selectionProgress);
            float badgeRadius = (BADGE_SIZE_DP * density / 2f) * badgeScale;
            badgePaint.setColor(ringColor);
            badgePaint.setAlpha(Math.round(255f * clampedProgress));
            canvas.drawCircle(cx, cy, badgeRadius, badgePaint);
            badgePaint.setAlpha(255);

            drawCenteredIcon(canvas, checkDrawable, cx, cy, ICON_SIZE_DP * density * badgeScale,
                    checkTintColor, clampedProgress);
        }
    }

    private void drawCenteredIcon(@NonNull Canvas canvas,
                                  @Nullable Drawable drawable,
                                  float cx,
                                  float cy,
                                  float sizePx,
                                  int tintColor,
                                  float alphaFraction) {
        if (drawable == null || sizePx <= 0.5f) return;
        int half = Math.round(sizePx / 2f);
        drawable.setBounds(Math.round(cx) - half, Math.round(cy) - half,
                Math.round(cx) + half, Math.round(cy) + half);
        DrawableCompat.setTint(drawable, tintColor);
        drawable.setAlpha(Math.round(255f * Math.max(0f, Math.min(1f, alphaFraction))));
        drawable.draw(canvas);
    }
}
