package com.example.brahmastra.views;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.brahmastra.models.AppInfo;
import com.example.brahmastra.utils.AdvancedAnimationUtils;
import com.example.brahmastra.utils.MonetColorScheme;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pixel-style A-Z fast-scroller rail for the App Drawer.
 * Highlights letters present in the filtered app list, dispatches instant scroll offsets,
 * triggers CLOCK_TICK haptics on letter change, and animates a floating M3 letter bubble
 * with Spatial Spring physics (stiffness = 750f, damping = 0.72f).
 */
public class AlphabetFastScrollerView extends View {

    private static final String[] SECTIONS = {
            "#", "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L", "M",
            "N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z"
    };

    private static final float BUBBLE_SPRING_STIFFNESS = 750f;
    private static final float BUBBLE_SPRING_DAMPING = 0.72f;

    public interface OnLetterSelectedListener {
        void onLetterSelected(@NonNull String letter, int targetPosition, float touchY);
        void onScrubFinished();
    }

    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activePillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Map<String, Integer> letterIndexMap = new HashMap<>();

    private int availableColor;
    private int unavailableColor;
    private int activeColor;
    private int activePillColor;

    private int activeSectionIndex = -1;
    private boolean isDragging = false;
    private float animationSpeedMultiplier = 1.0f;

    private RecyclerView attachedRecyclerView;
    private TextView floatingBubbleView;
    private OnLetterSelectedListener listener;

    private SpringAnimation bubbleScaleX;
    private SpringAnimation bubbleScaleY;
    private SpringAnimation bubbleAlpha;

    public AlphabetFastScrollerView(Context context) {
        super(context);
        init(context);
    }

    public AlphabetFastScrollerView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public AlphabetFastScrollerView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        float scaledDensity = context.getResources().getDisplayMetrics().scaledDensity;

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(10.5f * scaledDensity);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));

        refreshThemeColors();
        setMinimumWidth(Math.round(24f * density));
    }

    public void refreshThemeColors() {
        MonetColorScheme scheme = MonetColorScheme.fromPreferences(getContext());
        int onSurfaceVariant = scheme.onSurfaceVariant;
        int primary = scheme.primary;
        int primaryContainer = scheme.primaryContainer;

        availableColor = onSurfaceVariant;
        unavailableColor = Color.argb(77, Color.red(onSurfaceVariant), Color.green(onSurfaceVariant), Color.blue(onSurfaceVariant));
        activeColor = primary;
        activePillColor = Color.argb(56, Color.red(primaryContainer), Color.green(primaryContainer), Color.blue(primaryContainer));
        activePillPaint.setColor(activePillColor);
        if (floatingBubbleView != null) {
            float density = getResources().getDisplayMetrics().density;
            float r = 32f * density;
            GradientDrawable teardrop = new GradientDrawable();
            teardrop.setColor(primaryContainer);
            teardrop.setCornerRadii(new float[]{r, r, r, r, 8f * density, 8f * density, r, r});
            floatingBubbleView.setBackground(teardrop);
            floatingBubbleView.setTextColor(scheme.onPrimaryContainer);
        }
        invalidate();
    }

    public void setApps(@Nullable List<AppInfo> apps) {
        letterIndexMap.clear();
        if (apps != null) {
            for (int i = 0; i < apps.size(); i++) {
                AppInfo app = apps.get(i);
                if (app == null || app.getLabel() == null) {
                    continue;
                }
                String section = sectionForLabel(app.getLabel());
                if (!letterIndexMap.containsKey(section)) {
                    letterIndexMap.put(section, i);
                }
            }
        }
        setVisibility(apps != null && apps.size() >= 8 ? VISIBLE : GONE);
        invalidate();
    }

    public void attachToRecyclerView(@Nullable RecyclerView recyclerView) {
        this.attachedRecyclerView = recyclerView;
    }

    public void setFloatingBubbleView(@Nullable TextView bubbleView) {
        this.floatingBubbleView = bubbleView;
        if (bubbleView != null) {
            refreshThemeColors();
            bubbleView.setVisibility(GONE);
        }
    }

    public void setOnLetterSelectedListener(@Nullable OnLetterSelectedListener listener) {
        this.listener = listener;
    }

    public void setAnimationSpeedMultiplier(float multiplier) {
        this.animationSpeedMultiplier = Math.max(0f, multiplier);
    }

    @NonNull
    public static String sectionForLabel(@Nullable String label) {
        if (label == null || label.trim().isEmpty()) {
            return "#";
        }
        char first = Character.toUpperCase(label.trim().charAt(0));
        if (first >= 'A' && first <= 'Z') {
            return String.valueOf(first);
        }
        return "#";
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight() - getPaddingTop() - getPaddingBottom();
        if (width <= 0 || height <= 0) {
            return;
        }

        float rowHeight = (float) height / SECTIONS.length;
        float centerX = width / 2f;
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textCenterOffset = -(fm.ascent + fm.descent) / 2f;

        for (int i = 0; i < SECTIONS.length; i++) {
            String letter = SECTIONS[i];
            boolean available = letterIndexMap.containsKey(letter);
            boolean isActive = (i == activeSectionIndex);
            float centerY = getPaddingTop() + rowHeight * (i + 0.5f);

            if (isActive) {
                float pillRadius = Math.min(width * 0.42f, rowHeight * 0.55f);
                canvas.drawCircle(centerX, centerY, pillRadius, activePillPaint);
                textPaint.setColor(activeColor);
                textPaint.setFakeBoldText(true);
            } else {
                textPaint.setColor(available ? availableColor : unavailableColor);
                textPaint.setFakeBoldText(false);
            }
            canvas.drawText(letter, centerX, centerY + textCenterOffset, textPaint);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (getVisibility() != VISIBLE || letterIndexMap.isEmpty()) {
            return false;
        }

        int action = event.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                isDragging = true;
                ViewParent parent = getParent();
                if (parent != null) {
                    parent.requestDisallowInterceptTouchEvent(true);
                }
                handleTouchY(event.getY());
                return true;

            case MotionEvent.ACTION_MOVE:
                if (isDragging) {
                    handleTouchY(event.getY());
                    return true;
                }
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                isDragging = false;
                ViewParent p = getParent();
                if (p != null) {
                    p.requestDisallowInterceptTouchEvent(false);
                }
                activeSectionIndex = -1;
                invalidate();
                hideBubble();
                if (listener != null) {
                    listener.onScrubFinished();
                }
                return true;
        }
        return super.onTouchEvent(event);
    }

    private void handleTouchY(float y) {
        int contentHeight = Math.max(1, getHeight() - getPaddingTop() - getPaddingBottom());
        float normalized = (y - getPaddingTop()) / contentHeight;
        int index = Math.max(0, Math.min(SECTIONS.length - 1, (int) (normalized * SECTIONS.length)));

        String letter = SECTIONS[index];
        int targetPosition = resolveNearestTargetPosition(index);

        boolean sectionChanged = index != activeSectionIndex;
        activeSectionIndex = index;

        if (sectionChanged) {
            performHapticFeedback(
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP
                            ? HapticFeedbackConstants.CLOCK_TICK
                            : HapticFeedbackConstants.VIRTUAL_KEY
            );
            invalidate();
        }

        if (targetPosition >= 0 && attachedRecyclerView != null) {
            RecyclerView.LayoutManager lm = attachedRecyclerView.getLayoutManager();
            if (lm instanceof GridLayoutManager) {
                ((GridLayoutManager) lm).scrollToPositionWithOffset(targetPosition, 0);
            } else if (lm instanceof LinearLayoutManager) {
                ((LinearLayoutManager) lm).scrollToPositionWithOffset(targetPosition, 0);
            } else {
                attachedRecyclerView.scrollToPosition(targetPosition);
            }
        }

        showAndPositionBubble(letter, y);

        if (listener != null) {
            listener.onLetterSelected(letter, targetPosition, y);
        }
    }

    private int resolveNearestTargetPosition(int index) {
        Integer exact = letterIndexMap.get(SECTIONS[index]);
        if (exact != null) {
            return exact;
        }
        for (int offset = 1; offset < SECTIONS.length; offset++) {
            if (index + offset < SECTIONS.length) {
                Integer next = letterIndexMap.get(SECTIONS[index + offset]);
                if (next != null) {
                    return next;
                }
            }
            if (index - offset >= 0) {
                Integer prev = letterIndexMap.get(SECTIONS[index - offset]);
                if (prev != null) {
                    return prev;
                }
            }
        }
        return -1;
    }

    private void showAndPositionBubble(@NonNull String letter, float touchY) {
        if (floatingBubbleView == null) {
            return;
        }
        floatingBubbleView.setText(letter.toUpperCase(Locale.ROOT));

        View bubbleParent = floatingBubbleView.getParent() instanceof View
                ? (View) floatingBubbleView.getParent()
                : null;
        float parentHeight = bubbleParent != null ? bubbleParent.getHeight() : getHeight();
        float bubbleHeight = floatingBubbleView.getHeight() > 0
                ? floatingBubbleView.getHeight()
                : 64f * getResources().getDisplayMetrics().density;

        float rawCenterY = getTop() + touchY;
        float minTop = 8f * getResources().getDisplayMetrics().density;
        float maxTop = Math.max(minTop, parentHeight - bubbleHeight - minTop);
        float targetTop = Math.max(minTop, Math.min(maxTop, rawCenterY - bubbleHeight / 2f));
        floatingBubbleView.setTranslationY(targetTop - floatingBubbleView.getTop());

        if (floatingBubbleView.getVisibility() != VISIBLE) {
            floatingBubbleView.setVisibility(VISIBLE);
            if (animationSpeedMultiplier <= 0.01f) {
                floatingBubbleView.setAlpha(1f);
                floatingBubbleView.setScaleX(1f);
                floatingBubbleView.setScaleY(1f);
                return;
            }
            floatingBubbleView.setAlpha(0f);
            floatingBubbleView.setScaleX(0.6f);
            floatingBubbleView.setScaleY(0.6f);

            bubbleScaleX = AdvancedAnimationUtils.animateSpringTo(
                    bubbleScaleX, floatingBubbleView, DynamicAnimation.SCALE_X, 1f,
                    BUBBLE_SPRING_STIFFNESS, BUBBLE_SPRING_DAMPING);
            bubbleScaleY = AdvancedAnimationUtils.animateSpringTo(
                    bubbleScaleY, floatingBubbleView, DynamicAnimation.SCALE_Y, 1f,
                    BUBBLE_SPRING_STIFFNESS, BUBBLE_SPRING_DAMPING);
            bubbleAlpha = AdvancedAnimationUtils.animateSpringTo(
                    bubbleAlpha, floatingBubbleView, DynamicAnimation.ALPHA, 1f,
                    AdvancedAnimationUtils.PIXEL_EFFECTS_DEFAULT_STIFFNESS,
                    AdvancedAnimationUtils.PIXEL_EFFECTS_DAMPING);
        }
    }

    private void hideBubble() {
        if (floatingBubbleView == null || floatingBubbleView.getVisibility() != VISIBLE) {
            return;
        }
        if (animationSpeedMultiplier <= 0.01f) {
            floatingBubbleView.setVisibility(GONE);
            return;
        }
        if (bubbleScaleX != null) bubbleScaleX.cancel();
        if (bubbleScaleY != null) bubbleScaleY.cancel();
        if (bubbleAlpha != null) bubbleAlpha.cancel();

        floatingBubbleView.animate()
                .alpha(0f)
                .scaleX(0.6f)
                .scaleY(0.6f)
                .setDuration(Math.round(140 * animationSpeedMultiplier))
                .withEndAction(() -> {
                    if (!isDragging && floatingBubbleView != null) {
                        floatingBubbleView.setVisibility(GONE);
                    }
                })
                .start();
    }
}
