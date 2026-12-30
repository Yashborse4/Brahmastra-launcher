package com.example.brahmastra.utils;

/**
 * Pure-Java helper for scheduled Night Wallpaper Dimming (zero Android dependencies for JVM testing).
 */
public final class NightDimHelper {

    public static final int DEFAULT_START_HOUR = 19; // 7:00 PM
    public static final int DEFAULT_END_HOUR = 7;    // 7:00 AM
    public static final int DEFAULT_INTENSITY_PCT = 35;
    public static final int MIN_INTENSITY_PCT = 10;
    public static final int MAX_INTENSITY_PCT = 75;

    private NightDimHelper() {
    }

    /**
     * Returns {@code true} when {@code hourOfDay} falls within {@code [startHour, endHour)},
     * handling midnight wraparound (e.g. {@code 19 -> 7}).
     */
    public static boolean isNightTime(int hourOfDay, int startHour, int endHour) {
        int h = normalizeHour(hourOfDay);
        int start = normalizeHour(startHour);
        int end = normalizeHour(endHour);
        if (start == end) {
            return false;
        }
        if (start < end) {
            return h >= start && h < end;
        }
        return h >= start || h < end;
    }

    public static int clampIntensityPct(int pct) {
        return Math.max(MIN_INTENSITY_PCT, Math.min(MAX_INTENSITY_PCT, pct));
    }

    public static String formatHour(int hour) {
        int h = normalizeHour(hour);
        if (h == 0) return "12 AM";
        if (h < 12) return h + " AM";
        if (h == 12) return "12 PM";
        return (h - 12) + " PM";
    }

    /**
     * Composites a subtle dark night-dim overlay over {@code baseScrimColor} using SRC_OVER blending.
     */
    public static int computeCombinedScrimColor(int baseScrimColor, boolean nightDimActive, boolean isLightWallpaper) {
        return computeCombinedScrimColor(baseScrimColor, nightDimActive, isLightWallpaper,
                isLightWallpaper ? 36 : 24);
    }

    /**
     * Composites a dark night-dim overlay with user-configured {@code intensityPct} ({@code 10..75})
     * over {@code baseScrimColor} using SRC_OVER blending.
     */
    public static int computeCombinedScrimColor(
            int baseScrimColor,
            boolean nightDimActive,
            boolean isLightWallpaper,
            int intensityPct) {
        if (!nightDimActive) {
            return baseScrimColor;
        }
        float overlayAlpha = clampIntensityPct(intensityPct) / 100f;
        if (isLightWallpaper) {
            overlayAlpha = Math.min(0.80f, overlayAlpha + 0.08f);
        }
        float baseAlpha = ((baseScrimColor >>> 24) & 0xFF) / 255f;
        int baseR = (baseScrimColor >>> 16) & 0xFF;
        int baseG = (baseScrimColor >>> 8) & 0xFF;
        int baseB = baseScrimColor & 0xFF;

        float remaining = 1f - overlayAlpha;
        float outAlpha = overlayAlpha + (baseAlpha * remaining);
        if (outAlpha <= 0f) {
            return 0;
        }
        int outA = clampByte(Math.round(outAlpha * 255f));
        int outR = clampByte(Math.round((baseR * baseAlpha * remaining) / outAlpha));
        int outG = clampByte(Math.round((baseG * baseAlpha * remaining) / outAlpha));
        int outB = clampByte(Math.round((baseB * baseAlpha * remaining) / outAlpha));
        return (outA << 24) | (outR << 16) | (outG << 8) | outB;
    }

    private static int normalizeHour(int hour) {
        return ((hour % 24) + 24) % 24;
    }

    private static int clampByte(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
