package com.example.brahmastra.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.brahmastra.R;
import com.example.brahmastra.utils.LauncherPreferences;
import com.example.brahmastra.utils.MonetColorScheme;
import com.example.brahmastra.utils.WidgetStyleHelper;
import com.example.brahmastra.widgets.WidgetRegistry;
import com.google.android.material.card.MaterialCardView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Built-in Pixel Material You Clock widget supporting 3 selectable styles:
 * - "stacked": Expressive 2-line Stacked Digital clock
 * - "compact": Minimal M3 Pill Digital clock
 * - "analog": Scalloped Material You 12-lobe Analog Canvas clock
 */
public class PixelClockWidgetView extends FrameLayout {

    public static final String STYLE_STACKED = LauncherPreferences.CLOCK_STACKED;
    public static final String STYLE_COMPACT = LauncherPreferences.CLOCK_COMPACT;
    public static final String STYLE_ANALOG = LauncherPreferences.CLOCK_ANALOG;
    public static final String STYLE_IOS_GLASS = LauncherPreferences.CLOCK_IOS_GLASS;
    public static final String STYLE_EDITORIAL_SERIF = LauncherPreferences.CLOCK_EDITORIAL_SERIF;
    public static final String STYLE_DIGITAL_MONO = LauncherPreferences.CLOCK_DIGITAL_MONO;

    private LinearLayout stackedContainer;
    private TextView stackedHour;
    private TextView stackedMinute;
    private TextView stackedDate;

    private MaterialCardView compactContainer;
    private TextView compactTime;
    private TextView compactDay;
    private TextView compactDate;

    private FrameLayout analogContainer;
    private ScallopedAnalogClockView analogClockView;

    private String currentStyle = STYLE_STACKED;
    private boolean previewMode = false;
    private boolean showDate = true;
    private boolean showDateExplicitlySet = false;

    private final Handler tickerHandler = new Handler(Looper.getMainLooper());
    private final Runnable tickerRunnable = new Runnable() {
        @Override
        public void run() {
            refreshTime();
            tickerHandler.postDelayed(this, getTickDelayMs());
        }
    };

    private long getTickDelayMs() {
        if (previewMode) {
            return 30_000L;
        }
        boolean showSec = getContext() != null && LauncherPreferences.getInstance(getContext()).isShowClockSeconds();
        return (STYLE_ANALOG.equals(currentStyle) || showSec) ? 1000L : 30_000L;
    }

    public PixelClockWidgetView(Context context) {
        super(context);
        init(context);
    }

    public PixelClockWidgetView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public PixelClockWidgetView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        LayoutInflater.from(context).inflate(R.layout.widget_pixel_clock, this, true);

        stackedContainer = findViewById(R.id.clockStackedContainer);
        stackedHour = findViewById(R.id.clockStackedHour);
        stackedMinute = findViewById(R.id.clockStackedMinute);
        stackedDate = findViewById(R.id.clockStackedDate);

        compactContainer = findViewById(R.id.clockCompactContainer);
        compactTime = findViewById(R.id.clockCompactTime);
        compactDay = findViewById(R.id.clockCompactDay);
        compactDate = findViewById(R.id.clockCompactDate);

        analogContainer = findViewById(R.id.clockAnalogContainer);
        analogClockView = new ScallopedAnalogClockView(context);
        int sizePx = Math.round(168f * getResources().getDisplayMetrics().density);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(sizePx, sizePx, Gravity.CENTER);
        analogContainer.addView(analogClockView, lp);

        setClockStyle(STYLE_STACKED);
        refreshThemeColors();
        refreshTime();
    }

    public void refreshThemeColors() {
        Context ctx = getContext();
        if (ctx == null) return;
        MonetColorScheme scheme = MonetColorScheme.fromPreferences(ctx);
        LauncherPreferences prefs = LauncherPreferences.getInstance(ctx);
        String surface = STYLE_IOS_GLASS.equals(currentStyle)
                ? WidgetStyleHelper.SURFACE_GLASS
                : (STYLE_DIGITAL_MONO.equals(currentStyle)
                    ? WidgetStyleHelper.SURFACE_OUTLINE
                    : prefs.getWidgetSurface());
        WidgetStyleHelper.applyWidgetSurface(compactContainer, scheme, surface, prefs.getWidgetCornerRadius());
        boolean isIosGlass = STYLE_IOS_GLASS.equals(currentStyle);
        if (compactTime != null) {
            compactTime.setTextColor(isIosGlass ? Color.WHITE : scheme.onSurface);
            compactTime.setShadowLayer(
                    isIosGlass ? 4f : 0f,
                    0f,
                    isIosGlass ? 1.5f : 0f,
                    isIosGlass ? 0x66000000 : Color.TRANSPARENT);
        }
        if (compactDay != null) {
            compactDay.setTextColor(scheme.primary);
        }
        if (compactDate != null) {
            compactDate.setTextColor(isIosGlass ? 0xE6FFFFFF : scheme.onSurfaceVariant);
            compactDate.setShadowLayer(
                    isIosGlass ? 2f : 0f,
                    0f,
                    isIosGlass ? 1f : 0f,
                    isIosGlass ? 0x55000000 : Color.TRANSPARENT);
        }
        if (analogClockView != null) {
            analogClockView.refreshThemeColors();
        }
        applyTypographyAndAlignment();
    }

    public void setClockStyle(@Nullable String style) {
        if (STYLE_COMPACT.equals(style)
                || STYLE_ANALOG.equals(style)
                || STYLE_IOS_GLASS.equals(style)
                || STYLE_EDITORIAL_SERIF.equals(style)
                || STYLE_DIGITAL_MONO.equals(style)) {
            currentStyle = style;
        } else {
            currentStyle = STYLE_STACKED;
        }

        boolean showStacked = STYLE_STACKED.equals(currentStyle) || STYLE_EDITORIAL_SERIF.equals(currentStyle);
        boolean showCompact = STYLE_COMPACT.equals(currentStyle)
                || STYLE_IOS_GLASS.equals(currentStyle)
                || STYLE_DIGITAL_MONO.equals(currentStyle);
        boolean showAnalog = STYLE_ANALOG.equals(currentStyle);

        if (stackedContainer != null) {
            stackedContainer.setVisibility(showStacked ? VISIBLE : GONE);
        }
        if (compactContainer != null) {
            compactContainer.setVisibility(showCompact ? VISIBLE : GONE);
        }
        if (analogContainer != null) {
            analogContainer.setVisibility(showAnalog ? VISIBLE : GONE);
        }
        refreshThemeColors();
        refreshTime();
        rescheduleTicker();
    }

    private void applyTypographyAndAlignment() {
        Context ctx = getContext();
        if (ctx == null) return;
        LauncherPreferences prefs = LauncherPreferences.getInstance(ctx);
        String fontId = prefs.getClockFont();
        if (STYLE_EDITORIAL_SERIF.equals(currentStyle) && WidgetStyleHelper.FONT_SANS.equals(fontId)) {
            fontId = WidgetStyleHelper.FONT_SERIF;
        } else if (STYLE_DIGITAL_MONO.equals(currentStyle) && WidgetStyleHelper.FONT_SANS.equals(fontId)) {
            fontId = WidgetStyleHelper.FONT_MONO;
        }
        android.graphics.Typeface tf = WidgetStyleHelper.resolveTypeface(fontId);
        float scale = WidgetStyleHelper.resolveClockSizeScale(prefs.getClockSize());
        int gravity = WidgetStyleHelper.resolveGravity(prefs.getClockAlignment());

        if (stackedContainer != null) {
            stackedContainer.setGravity(gravity);
        }
        if (stackedHour != null) {
            stackedHour.setTypeface(tf);
            stackedHour.setGravity(gravity);
            stackedHour.setTextSize((previewMode ? 34f : 52f) * scale);
        }
        if (stackedMinute != null) {
            stackedMinute.setTypeface(tf);
            stackedMinute.setGravity(gravity);
            stackedMinute.setTextSize((previewMode ? 34f : 52f) * scale);
        }
        if (stackedDate != null) {
            stackedDate.setGravity(gravity);
        }
        if (compactTime != null) {
            compactTime.setTypeface(tf);
            compactTime.setGravity(gravity);
            compactTime.setTextSize((previewMode ? 26f : 38f) * scale);
        }
        if (compactDay != null) {
            compactDay.setGravity(gravity);
        }
        if (compactDate != null) {
            compactDate.setGravity(gravity);
        }
        if (analogClockView != null && !previewMode) {
            int sizePx = Math.round(168f * scale * getResources().getDisplayMetrics().density);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(sizePx, sizePx, gravity | Gravity.CENTER_VERTICAL);
            analogClockView.setLayoutParams(lp);
        }
    }

    @NonNull
    public String getClockStyle() {
        return currentStyle;
    }

    public void setUseLightTextOnWallpaper(boolean lightText) {
        int primaryText = lightText ? Color.WHITE : 0xFF1F1F1F;
        int secondaryText = lightText ? 0xE6FFFFFF : 0xCC1F1F1F;
        int shadowColor = lightText ? 0x80000000 : 0x33FFFFFF;
        float shadowRadius = lightText ? 6f : 2f;
        float shadowDy = lightText ? 2f : 0.5f;

        if (stackedHour != null) {
            stackedHour.setTextColor(primaryText);
            stackedHour.setShadowLayer(shadowRadius, 0f, shadowDy, shadowColor);
        }
        if (stackedMinute != null) {
            stackedMinute.setTextColor(secondaryText);
            stackedMinute.setShadowLayer(shadowRadius, 0f, shadowDy, shadowColor);
        }
        if (stackedDate != null) {
            stackedDate.setTextColor(secondaryText);
            stackedDate.setShadowLayer(lightText ? 3f : 2f, 0f, lightText ? 1f : 0.5f, shadowColor);
        }
    }

    public void setShowDate(boolean show) {
        this.showDate = show;
        this.showDateExplicitlySet = true;
        applyDateVisibility();
    }

    private void applyDateVisibility() {
        String dateFormat = getContext() != null
                ? LauncherPreferences.getInstance(getContext()).getClockDateFormat()
                : WidgetStyleHelper.DATE_FULL;
        boolean hiddenByUser = WidgetStyleHelper.DATE_HIDDEN.equals(dateFormat);
        boolean effectiveShow = !hiddenByUser && (previewMode || showDate);
        if (!hiddenByUser && !previewMode && !showDateExplicitlySet && getContext() != null) {
            boolean atAGlanceOnPage0 = WidgetRegistry.isWidgetEnabled(getContext(), WidgetRegistry.WIDGET_AT_A_GLANCE)
                    && WidgetRegistry.getWidgetPage(getContext(), WidgetRegistry.WIDGET_AT_A_GLANCE) == 0;
            effectiveShow = !atAGlanceOnPage0;
        }
        if (stackedDate != null) {
            stackedDate.setVisibility(effectiveShow ? VISIBLE : GONE);
        }
        if (compactDate != null) {
            compactDate.setVisibility(hiddenByUser ? GONE : VISIBLE);
        }
    }

    public void setPreviewMode(boolean preview) {
        this.previewMode = preview;
        applyDateVisibility();
        if (analogClockView != null && preview) {
            int sizePx = Math.round(112f * getResources().getDisplayMetrics().density);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(sizePx, sizePx, Gravity.CENTER);
            analogClockView.setLayoutParams(lp);
        }
        applyTypographyAndAlignment();
        rescheduleTicker();
    }

    public void refreshTime() {
        Context ctx = getContext();
        LauncherPreferences prefs = ctx != null ? LauncherPreferences.getInstance(ctx) : null;
        boolean use24h = prefs != null && prefs.isUse24HourClock();
        boolean showSeconds = prefs != null && prefs.isShowClockSeconds();
        String datePattern = WidgetStyleHelper.resolveDatePattern(
                prefs != null ? prefs.getClockDateFormat() : WidgetStyleHelper.DATE_FULL);

        Date now = new Date();
        SimpleDateFormat hourFmt = new SimpleDateFormat(WidgetStyleHelper.resolveStackedHourPattern(use24h), Locale.getDefault());
        SimpleDateFormat minFmt = new SimpleDateFormat("mm", Locale.getDefault());
        SimpleDateFormat timeFmt = new SimpleDateFormat(WidgetStyleHelper.resolveTimePattern(use24h, showSeconds), Locale.getDefault());
        SimpleDateFormat dayFmt = new SimpleDateFormat("EEEE", Locale.getDefault());
        SimpleDateFormat dateFmt = datePattern.isEmpty() ? null : new SimpleDateFormat(datePattern, Locale.getDefault());

        if (stackedHour != null) {
            stackedHour.setText(hourFmt.format(now));
        }
        if (stackedMinute != null) {
            stackedMinute.setText(minFmt.format(now));
        }
        if (stackedDate != null && dateFmt != null) {
            stackedDate.setText(dateFmt.format(now));
        }
        applyDateVisibility();
        if (compactTime != null) {
            compactTime.setText(timeFmt.format(now));
        }
        if (compactDay != null) {
            compactDay.setText(dayFmt.format(now).toUpperCase(Locale.getDefault()));
        }
        if (compactDate != null && dateFmt != null) {
            compactDate.setText(dateFmt.format(now));
        }
        if (analogClockView != null && analogContainer != null && analogContainer.getVisibility() == VISIBLE) {
            analogClockView.invalidate();
        }
    }

    private void rescheduleTicker() {
        tickerHandler.removeCallbacks(tickerRunnable);
        if (isAttachedToWindow() && getVisibility() == VISIBLE) {
            tickerHandler.postDelayed(tickerRunnable, getTickDelayMs());
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        refreshTime();
        rescheduleTicker();
    }

    @Override
    protected void onDetachedFromWindow() {
        tickerHandler.removeCallbacks(tickerRunnable);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE) {
            refreshTime();
            rescheduleTicker();
        } else {
            tickerHandler.removeCallbacks(tickerRunnable);
        }
    }

    /**
     * Custom Canvas View rendering a Material You 12-lobe Scalloped Analog Clock
     * using dynamic Material 3 theme color attributes.
     */
    public static class ScallopedAnalogClockView extends View {

        private final Paint dialPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dialStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint hourHandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint minuteHandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint secondHandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint centerCapPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path scallopPath = new Path();

        private float cachedSize = -1f;

        public ScallopedAnalogClockView(Context context) {
            super(context);
            init();
        }

        public ScallopedAnalogClockView(Context context, @Nullable AttributeSet attrs) {
            super(context, attrs);
            init();
        }

        private void init() {
            dialPaint.setStyle(Paint.Style.FILL);
            dialStrokePaint.setStyle(Paint.Style.STROKE);
            tickPaint.setStyle(Paint.Style.FILL);
            hourHandPaint.setStyle(Paint.Style.STROKE);
            hourHandPaint.setStrokeCap(Paint.Cap.ROUND);
            minuteHandPaint.setStyle(Paint.Style.STROKE);
            minuteHandPaint.setStrokeCap(Paint.Cap.ROUND);
            secondHandPaint.setStyle(Paint.Style.STROKE);
            secondHandPaint.setStrokeCap(Paint.Cap.ROUND);
            centerCapPaint.setStyle(Paint.Style.FILL);
            refreshThemeColors();
        }

        public void refreshThemeColors() {
            MonetColorScheme scheme = MonetColorScheme.fromPreferences(getContext());

            dialPaint.setColor(scheme.primaryContainer);
            dialStrokePaint.setColor(Color.argb(90, Color.red(scheme.outlineVariant),
                    Color.green(scheme.outlineVariant), Color.blue(scheme.outlineVariant)));
            tickPaint.setColor(Color.argb(120, Color.red(scheme.onPrimaryContainer),
                    Color.green(scheme.onPrimaryContainer), Color.blue(scheme.onPrimaryContainer)));
            hourHandPaint.setColor(scheme.onPrimaryContainer);
            minuteHandPaint.setColor(scheme.primary);
            secondHandPaint.setColor(scheme.tertiary);
            centerCapPaint.setColor(scheme.tertiary);
            invalidate();
        }

        private void buildScallopPath(float cx, float cy, float baseRadius) {
            scallopPath.reset();
            final int lobes = 12;
            final float amplitude = baseRadius * 0.062f;
            final int steps = 180;
            for (int i = 0; i <= steps; i++) {
                double angle = (2.0 * Math.PI * i) / steps;
                double r = baseRadius + amplitude * Math.cos(lobes * angle);
                float x = (float) (cx + r * Math.cos(angle));
                float y = (float) (cy + r * Math.sin(angle));
                if (i == 0) {
                    scallopPath.moveTo(x, y);
                } else {
                    scallopPath.lineTo(x, y);
                }
            }
            scallopPath.close();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            float minDim = Math.min(w, h);
            if (minDim <= 0f) {
                return;
            }

            float cx = w / 2f;
            float cy = h / 2f;
            float baseRadius = (minDim / 2f) * 0.88f;

            if (Math.abs(cachedSize - minDim) > 0.5f) {
                cachedSize = minDim;
                buildScallopPath(cx, cy, baseRadius);
            }

            dialStrokePaint.setStrokeWidth(Math.max(1.5f, minDim * 0.01f));
            canvas.drawPath(scallopPath, dialPaint);
            canvas.drawPath(scallopPath, dialStrokePaint);

            // 12 subtle hour markers
            float tickOrbit = baseRadius * 0.78f;
            float tickRadius = Math.max(1.8f, minDim * 0.015f);
            for (int i = 0; i < 12; i++) {
                double angle = Math.toRadians(i * 30.0 - 90.0);
                float tx = (float) (cx + tickOrbit * Math.cos(angle));
                float ty = (float) (cy + tickOrbit * Math.sin(angle));
                canvas.drawCircle(tx, ty, (i % 3 == 0) ? tickRadius * 1.35f : tickRadius, tickPaint);
            }

            Calendar cal = Calendar.getInstance();
            int hour = cal.get(Calendar.HOUR);
            int minute = cal.get(Calendar.MINUTE);
            int second = cal.get(Calendar.SECOND);

            double hourAngle = Math.toRadians(((hour + minute / 60.0) * 30.0) - 90.0);
            double minuteAngle = Math.toRadians(((minute + second / 60.0) * 6.0) - 90.0);
            double secondAngle = Math.toRadians((second * 6.0) - 90.0);

            // Hour hand (thick, rounded)
            hourHandPaint.setStrokeWidth(Math.max(4f, minDim * 0.055f));
            float hourLen = baseRadius * 0.48f;
            canvas.drawLine(
                    cx, cy,
                    (float) (cx + hourLen * Math.cos(hourAngle)),
                    (float) (cy + hourLen * Math.sin(hourAngle)),
                    hourHandPaint
            );

            // Minute hand (medium, longer)
            minuteHandPaint.setStrokeWidth(Math.max(3f, minDim * 0.038f));
            float minLen = baseRadius * 0.68f;
            canvas.drawLine(
                    cx, cy,
                    (float) (cx + minLen * Math.cos(minuteAngle)),
                    (float) (cy + minLen * Math.sin(minuteAngle)),
                    minuteHandPaint
            );

            // Second hand (slender with short tail)
            secondHandPaint.setStrokeWidth(Math.max(1.5f, minDim * 0.015f));
            float secLen = baseRadius * 0.74f;
            float tailLen = baseRadius * 0.16f;
            canvas.drawLine(
                    (float) (cx - tailLen * Math.cos(secondAngle)),
                    (float) (cy - tailLen * Math.sin(secondAngle)),
                    (float) (cx + secLen * Math.cos(secondAngle)),
                    (float) (cy + secLen * Math.sin(secondAngle)),
                    secondHandPaint
            );

            // Center pivot cap
            canvas.drawCircle(cx, cy, Math.max(4f, minDim * 0.038f), centerCapPaint);
        }
    }
}
