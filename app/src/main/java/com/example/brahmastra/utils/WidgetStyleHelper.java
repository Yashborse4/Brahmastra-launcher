package com.example.brahmastra.utils;

import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.card.MaterialCardView;

import java.util.HashMap;
import java.util.Map;

/**
 * Centralized iOS 18 + Pixel Material 3 Expressive styling helper for clocks, widgets, and labels.
 * Pure mapping/clamping methods have zero Android dependencies so they run directly on the JVM.
 */
public final class WidgetStyleHelper {

    public static final String SURFACE_TONAL = "tonal";
    public static final String SURFACE_GLASS = "glass";
    public static final String SURFACE_OUTLINE = "outline";
    public static final String SURFACE_CLEAR = "clear";

    public static final String FONT_SANS = "sans";
    public static final String FONT_LIGHT = "light";
    public static final String FONT_BOLD = "bold";
    public static final String FONT_CONDENSED = "condensed";
    public static final String FONT_SERIF = "serif";
    public static final String FONT_MONO = "mono";
    public static final String FONT_MEDIUM = "medium";

    public static final String SIZE_COMPACT = "compact";
    public static final String SIZE_REGULAR = "regular";
    public static final String SIZE_DEFAULT = "default";
    public static final String SIZE_LARGE = "large";

    public static final String ALIGN_LEFT = "left";
    public static final String ALIGN_CENTER = "center";
    public static final String ALIGN_RIGHT = "right";

    public static final String DATE_FULL = "full";
    public static final String DATE_SHORT = "short";
    public static final String DATE_HIDDEN = "hidden";

    public static final int MIN_CORNER_RADIUS_DP = 12;
    public static final int DEFAULT_CORNER_RADIUS_DP = 22;
    public static final int MAX_CORNER_RADIUS_DP = 32;

    private static final Map<String, Typeface> TYPEFACE_CACHE = new HashMap<>();

    private WidgetStyleHelper() {
    }

    // --- Pure JVM-testable helpers ---

    public static float resolveClockSizeScale(@Nullable String sizeId) {
        if (SIZE_COMPACT.equals(sizeId)) {
            return 0.85f;
        }
        if (SIZE_LARGE.equals(sizeId)) {
            return 1.18f;
        }
        return 1.0f;
    }

    public static float resolveIconSizeScale(@Nullable String sizeId) {
        if (SIZE_COMPACT.equals(sizeId)) {
            return 0.88f;
        }
        if (SIZE_LARGE.equals(sizeId)) {
            return 1.12f;
        }
        return 1.0f;
    }

    public static int clampCornerRadiusDp(int dp) {
        return Math.max(MIN_CORNER_RADIUS_DP, Math.min(MAX_CORNER_RADIUS_DP, dp));
    }

    @NonNull
    public static String resolveDatePattern(@Nullable String dateFormatId) {
        if (DATE_HIDDEN.equals(dateFormatId)) {
            return "";
        }
        if (DATE_SHORT.equals(dateFormatId)) {
            return "EEE, MMM d";
        }
        return "EEEE, MMMM d";
    }

    @NonNull
    public static String resolveTimePattern(boolean use24Hour, boolean showSeconds) {
        if (use24Hour) {
            return showSeconds ? "HH:mm:ss" : "HH:mm";
        }
        return showSeconds ? "h:mm:ss a" : "h:mm a";
    }

    @NonNull
    public static String resolveStackedHourPattern(boolean use24Hour) {
        return use24Hour ? "HH" : "hh";
    }

    @NonNull
    public static String resolveFontFamilyName(@Nullable String fontId) {
        if (fontId == null) {
            return "sans-serif";
        }
        switch (fontId) {
            case FONT_LIGHT:
                return "sans-serif-light";
            case FONT_BOLD:
                return "sans-serif-black";
            case FONT_CONDENSED:
                return "sans-serif-condensed";
            case FONT_SERIF:
                return "serif";
            case FONT_MONO:
                return "monospace";
            case FONT_MEDIUM:
                return "sans-serif-medium";
            case FONT_SANS:
            default:
                return "sans-serif";
        }
    }

    public static int resolveGravity(@Nullable String alignment) {
        if (ALIGN_LEFT.equals(alignment)) {
            return Gravity.START;
        }
        if (ALIGN_RIGHT.equals(alignment)) {
            return Gravity.END;
        }
        return Gravity.CENTER_HORIZONTAL;
    }

    // --- Android UI appliers ---

    @NonNull
    public static Typeface resolveTypeface(@Nullable String fontId) {
        String key = resolveFontFamilyName(fontId);
        synchronized (TYPEFACE_CACHE) {
            Typeface cached = TYPEFACE_CACHE.get(key);
            if (cached != null) {
                return cached;
            }
            Typeface created = Typeface.create(key, Typeface.NORMAL);
            TYPEFACE_CACHE.put(key, created);
            return created;
        }
    }

    public static void applyWidgetSurface(
            @Nullable MaterialCardView card,
            @NonNull MonetColorScheme scheme,
            @Nullable String surfaceStyle,
            int cornerRadiusDp) {
        if (card == null) {
            return;
        }
        float density = card.getResources().getDisplayMetrics().density;
        card.setRadius(clampCornerRadiusDp(cornerRadiusDp) * density);

        String style = surfaceStyle != null ? surfaceStyle : SURFACE_TONAL;
        switch (style) {
            case SURFACE_GLASS: {
                int alpha = scheme.isDark ? 148 : 180;
                int bg = Color.argb(alpha, Color.red(scheme.surfaceContainerHigh),
                        Color.green(scheme.surfaceContainerHigh), Color.blue(scheme.surfaceContainerHigh));
                int stroke = Color.argb(72, 255, 255, 255);
                card.setCardBackgroundColor(bg);
                card.setStrokeWidth(Math.max(1, Math.round(1f * density)));
                card.setStrokeColor(stroke);
                break;
            }
            case SURFACE_OUTLINE: {
                int stroke = Color.argb(130, Color.red(scheme.outlineVariant),
                        Color.green(scheme.outlineVariant), Color.blue(scheme.outlineVariant));
                card.setCardBackgroundColor(Color.TRANSPARENT);
                card.setStrokeWidth(Math.max(1, Math.round(1.2f * density)));
                card.setStrokeColor(stroke);
                break;
            }
            case SURFACE_CLEAR:
                card.setCardBackgroundColor(Color.TRANSPARENT);
                card.setStrokeWidth(0);
                break;
            case SURFACE_TONAL:
            default: {
                int stroke = Color.argb(60, Color.red(scheme.outlineVariant),
                        Color.green(scheme.outlineVariant), Color.blue(scheme.outlineVariant));
                card.setCardBackgroundColor(scheme.surfaceContainer);
                card.setStrokeWidth(Math.max(1, Math.round(1f * density)));
                card.setStrokeColor(stroke);
                break;
            }
        }
    }

    public static void applyCardCornersOnly(@Nullable MaterialCardView card, int cornerRadiusDp) {
        if (card == null) {
            return;
        }
        float density = card.getResources().getDisplayMetrics().density;
        card.setRadius(clampCornerRadiusDp(cornerRadiusDp) * density);
    }
}
