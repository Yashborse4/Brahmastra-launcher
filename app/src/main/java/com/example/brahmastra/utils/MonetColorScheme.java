package com.example.brahmastra.utils;

import android.content.Context;

import androidx.annotation.NonNull;

/**
 * Pure-Java Material 3 tonal palette engine delivering API 29-35 parity across
 * 5 styles (tonal_spot, vibrant, expressive, neutral, monochrome) and
 * 3 contrast levels (standard, medium, high) for both Light and Dark themes.
 *
 * Uses zero @RestrictTo Material internal APIs and pure-Java ARGB/HSL/WCAG math
 * so it runs identically on Android API 29-35 and inside JVM unit tests.
 */
public final class MonetColorScheme {

    public static final String STYLE_TONAL_SPOT = "tonal_spot";
    public static final String STYLE_VIBRANT = "vibrant";
    public static final String STYLE_EXPRESSIVE = "expressive";
    public static final String STYLE_NEUTRAL = "neutral";
    public static final String STYLE_MONOCHROME = "monochrome";

    public static final String CONTRAST_STANDARD = "standard";
    public static final String CONTRAST_MEDIUM = "medium";
    public static final String CONTRAST_HIGH = "high";

    public static final String[] ALL_STYLES = {
            STYLE_TONAL_SPOT,
            STYLE_VIBRANT,
            STYLE_EXPRESSIVE,
            STYLE_NEUTRAL,
            STYLE_MONOCHROME
    };

    public static final String[] ALL_CONTRASTS = {
            CONTRAST_STANDARD,
            CONTRAST_MEDIUM,
            CONTRAST_HIGH
    };

    private static final int BLACK = 0xFF000000;
    private static final int WHITE = 0xFFFFFFFF;
    private static final float LOW_CHROMA_THRESHOLD = 0.08f;

    // Source metadata
    public final int seedColor;
    @NonNull
    public final String styleId;
    @NonNull
    public final String contrastId;
    public final boolean isDark;

    // Accent roles
    public final int primary;
    public final int onPrimary;
    public final int primaryContainer;
    public final int onPrimaryContainer;

    public final int secondary;
    public final int onSecondary;
    public final int secondaryContainer;
    public final int onSecondaryContainer;

    public final int tertiary;
    public final int onTertiary;
    public final int tertiaryContainer;
    public final int onTertiaryContainer;

    // Neutral / surface roles
    public final int surface;
    public final int surfaceContainerLowest;
    public final int surfaceContainerLow;
    public final int surfaceContainer;
    public final int surfaceContainerHigh;
    public final int surfaceContainerHighest;
    public final int onSurface;
    public final int onSurfaceVariant;
    public final int outline;
    public final int outlineVariant;

    private MonetColorScheme(
            int seedColor,
            @NonNull String styleId,
            @NonNull String contrastId,
            boolean isDark,
            int primary,
            int onPrimary,
            int primaryContainer,
            int onPrimaryContainer,
            int secondary,
            int onSecondary,
            int secondaryContainer,
            int onSecondaryContainer,
            int tertiary,
            int onTertiary,
            int tertiaryContainer,
            int onTertiaryContainer,
            int surface,
            int surfaceContainerLowest,
            int surfaceContainerLow,
            int surfaceContainer,
            int surfaceContainerHigh,
            int surfaceContainerHighest,
            int onSurface,
            int onSurfaceVariant,
            int outline,
            int outlineVariant) {
        this.seedColor = seedColor;
        this.styleId = styleId;
        this.contrastId = contrastId;
        this.isDark = isDark;
        this.primary = primary;
        this.onPrimary = onPrimary;
        this.primaryContainer = primaryContainer;
        this.onPrimaryContainer = onPrimaryContainer;
        this.secondary = secondary;
        this.onSecondary = onSecondary;
        this.secondaryContainer = secondaryContainer;
        this.onSecondaryContainer = onSecondaryContainer;
        this.tertiary = tertiary;
        this.onTertiary = onTertiary;
        this.tertiaryContainer = tertiaryContainer;
        this.onTertiaryContainer = onTertiaryContainer;
        this.surface = surface;
        this.surfaceContainerLowest = surfaceContainerLowest;
        this.surfaceContainerLow = surfaceContainerLow;
        this.surfaceContainer = surfaceContainer;
        this.surfaceContainerHigh = surfaceContainerHigh;
        this.surfaceContainerHighest = surfaceContainerHighest;
        this.onSurface = onSurface;
        this.onSurfaceVariant = onSurfaceVariant;
        this.outline = outline;
        this.outlineVariant = outlineVariant;
    }

    /**
     * Generates a complete Light or Dark Material 3 tonal scheme for the given tuple.
     */
    @NonNull
    public static MonetColorScheme generate(int seedArgb,
                                            @NonNull String styleId,
                                            @NonNull String contrastId,
                                            boolean isDark) {
        final int opaqueSeed = 0xFF000000 | seedArgb;
        final String normStyle = normalizeStyle(styleId);
        final String normContrast = normalizeContrast(contrastId);

        float[] hsl = new float[3];
        colorToHsl(opaqueSeed, hsl);
        float baseHue = hsl[0];
        float baseSat = hsl[1];

        // Avoid exploding random hues for near-achromatic seeds
        boolean lowChromaSeed = baseSat < LOW_CHROMA_THRESHOLD;
        if (lowChromaSeed) {
            baseHue = 0f;
            baseSat = Math.min(baseSat, 0.04f);
        }

        float pHue = baseHue;
        float sHue;
        float tHue;
        float pSat;
        float sSat;
        float tSat;
        float nSat;

        switch (normStyle) {
            case STYLE_VIBRANT:
                pSat = clamp(baseSat * 1.18f, 0.52f, 0.95f);
                sHue = wrapHue(baseHue + 18f);
                sSat = clamp(pSat * 0.62f, 0.26f, 0.52f);
                tHue = wrapHue(baseHue + 36f);
                tSat = clamp(pSat * 0.78f, 0.34f, 0.68f);
                nSat = clamp(pSat * 0.18f, 0.05f, 0.13f);
                break;
            case STYLE_EXPRESSIVE:
                pSat = clamp(baseSat * 0.95f, 0.38f, 0.80f);
                sHue = wrapHue(baseHue + 115f);
                sSat = clamp(pSat * 0.45f, 0.16f, 0.36f);
                tHue = wrapHue(baseHue + 240f);
                tSat = clamp(pSat * 0.75f, 0.28f, 0.62f);
                nSat = clamp(pSat * 0.16f, 0.04f, 0.11f);
                break;
            case STYLE_NEUTRAL:
                pSat = clamp(baseSat * 0.35f, 0.08f, 0.22f);
                sHue = baseHue;
                sSat = clamp(pSat * 0.55f, 0.05f, 0.14f);
                tHue = wrapHue(baseHue + 45f);
                tSat = clamp(pSat * 0.85f, 0.10f, 0.22f);
                nSat = 0.03f;
                break;
            case STYLE_MONOCHROME:
                pHue = 0f;
                sHue = 0f;
                tHue = 0f;
                pSat = 0f;
                sSat = 0f;
                tSat = 0f;
                nSat = 0f;
                break;
            case STYLE_TONAL_SPOT:
            default:
                pSat = clamp(baseSat * 0.90f, 0.28f, 0.72f);
                sHue = baseHue;
                sSat = clamp(pSat * 0.38f, 0.10f, 0.28f);
                tHue = wrapHue(baseHue + 60f);
                tSat = clamp(pSat * 0.62f, 0.20f, 0.50f);
                nSat = clamp(pSat * 0.12f, 0.03f, 0.09f);
                break;
        }

        if (lowChromaSeed && !STYLE_MONOCHROME.equals(normStyle)) {
            pSat = Math.min(pSat, 0.08f);
            sSat = Math.min(sSat, 0.05f);
            tSat = Math.min(tSat, 0.06f);
            nSat = Math.min(nSat, 0.02f);
        }

        final int cIdx = CONTRAST_HIGH.equals(normContrast) ? 2 : (CONTRAST_MEDIUM.equals(normContrast) ? 1 : 0);
        final double minTextContrast = cIdx == 2 ? 7.0 : (cIdx == 1 ? 5.5 : 4.5);
        final double minUiContrast = cIdx == 2 ? 4.5 : 3.0;

        // Target lightness ramps matching Section 2.1 table
        final float primaryL = isDark ? pick(cIdx, 0.78f, 0.83f, 0.89f) : pick(cIdx, 0.40f, 0.33f, 0.24f);
        final float primaryContainerL = isDark ? pick(cIdx, 0.26f, 0.32f, 0.38f) : pick(cIdx, 0.90f, 0.84f, 0.76f);
        final float secondaryL = isDark ? pick(cIdx, 0.76f, 0.81f, 0.87f) : pick(cIdx, 0.40f, 0.33f, 0.25f);
        final float secondaryContainerL = isDark ? pick(cIdx, 0.26f, 0.31f, 0.37f) : pick(cIdx, 0.91f, 0.85f, 0.78f);
        final float tertiaryL = isDark ? pick(cIdx, 0.79f, 0.84f, 0.90f) : pick(cIdx, 0.42f, 0.35f, 0.26f);
        final float tertiaryContainerL = isDark ? pick(cIdx, 0.27f, 0.33f, 0.39f) : pick(cIdx, 0.90f, 0.84f, 0.76f);

        final float surfaceL = isDark ? pick(cIdx, 0.08f, 0.07f, 0.05f) : pick(cIdx, 0.98f, 0.98f, 0.99f);
        final float surfaceLowestL = isDark ? pick(cIdx, 0.05f, 0.04f, 0.02f) : 1.00f;
        final float surfaceLowL = isDark ? pick(cIdx, 0.11f, 0.10f, 0.08f) : pick(cIdx, 0.96f, 0.95f, 0.94f);
        final float surfaceContainerL = isDark ? pick(cIdx, 0.13f, 0.12f, 0.10f) : pick(cIdx, 0.94f, 0.92f, 0.90f);
        final float surfaceHighL = isDark ? pick(cIdx, 0.17f, 0.16f, 0.14f) : pick(cIdx, 0.91f, 0.88f, 0.85f);
        final float surfaceHighestL = isDark ? pick(cIdx, 0.21f, 0.20f, 0.18f) : pick(cIdx, 0.88f, 0.84f, 0.80f);

        final float onSurfaceL = isDark ? pick(cIdx, 0.92f, 0.95f, 0.98f) : pick(cIdx, 0.11f, 0.07f, 0.03f);
        final float onSurfaceVariantL = isDark ? pick(cIdx, 0.74f, 0.81f, 0.89f) : pick(cIdx, 0.31f, 0.23f, 0.14f);
        final float outlineL = isDark ? pick(cIdx, 0.56f, 0.66f, 0.76f) : pick(cIdx, 0.48f, 0.37f, 0.25f);
        final float outlineVariantL = isDark ? pick(cIdx, 0.28f, 0.38f, 0.50f) : pick(cIdx, 0.78f, 0.66f, 0.50f);

        // Build neutral surfaces
        int surface = hslToColor(pHue, nSat, surfaceL);
        int surfaceLowest = hslToColor(pHue, nSat, surfaceLowestL);
        int surfaceLow = hslToColor(pHue, nSat, surfaceLowL);
        int surfaceContainer = hslToColor(pHue, nSat, surfaceContainerL);
        int surfaceHigh = hslToColor(pHue, nSat, surfaceHighL);
        int surfaceHighest = hslToColor(pHue, nSat, surfaceHighestL);

        // Build accents with UI contrast guard against surface AND text headroom against pure white/black
        int primary = ensureContrast(
                ensureContrast(hslToColor(pHue, pSat, primaryL), surface, minUiContrast, !isDark),
                isDark ? BLACK : WHITE, minTextContrast, !isDark);
        int primaryContainer = ensureContrast(
                hslToColor(pHue, pSat * (isDark ? 0.80f : 0.92f), primaryContainerL),
                isDark ? WHITE : BLACK, minTextContrast, isDark);
        int onPrimary = ensureContrast(
                hslToColor(pHue, Math.min(pSat, 0.35f), isDark ? 0.12f : 0.99f),
                primary, minTextContrast, isDark);
        int onPrimaryContainer = ensureContrast(
                hslToColor(pHue, Math.min(pSat, 0.45f), isDark ? 0.92f : 0.12f),
                primaryContainer, minTextContrast, !isDark);

        int secondary = ensureContrast(
                ensureContrast(hslToColor(sHue, sSat, secondaryL), surface, minUiContrast, !isDark),
                isDark ? BLACK : WHITE, minTextContrast, !isDark);
        int secondaryContainer = ensureContrast(
                hslToColor(sHue, sSat * (isDark ? 0.82f : 0.90f), secondaryContainerL),
                isDark ? WHITE : BLACK, minTextContrast, isDark);
        int onSecondary = ensureContrast(
                hslToColor(sHue, Math.min(sSat, 0.28f), isDark ? 0.12f : 0.99f),
                secondary, minTextContrast, isDark);
        int onSecondaryContainer = ensureContrast(
                hslToColor(sHue, Math.min(sSat, 0.38f), isDark ? 0.92f : 0.12f),
                secondaryContainer, minTextContrast, !isDark);

        int tertiary = ensureContrast(
                ensureContrast(hslToColor(tHue, tSat, tertiaryL), surface, minUiContrast, !isDark),
                isDark ? BLACK : WHITE, minTextContrast, !isDark);
        int tertiaryContainer = ensureContrast(
                hslToColor(tHue, tSat * (isDark ? 0.80f : 0.90f), tertiaryContainerL),
                isDark ? WHITE : BLACK, minTextContrast, isDark);
        int onTertiary = ensureContrast(
                hslToColor(tHue, Math.min(tSat, 0.32f), isDark ? 0.12f : 0.99f),
                tertiary, minTextContrast, isDark);
        int onTertiaryContainer = ensureContrast(
                hslToColor(tHue, Math.min(tSat, 0.42f), isDark ? 0.92f : 0.12f),
                tertiaryContainer, minTextContrast, !isDark);

        int onSurface = ensureContrast(
                hslToColor(pHue, nSat, onSurfaceL), surface, minTextContrast, !isDark);
        int onSurfaceVariant = ensureContrast(
                hslToColor(pHue, nSat * 1.4f, onSurfaceVariantL), surfaceContainer, minTextContrast, !isDark);
        int outline = ensureContrast(
                hslToColor(pHue, nSat * 1.2f, outlineL), surface, minUiContrast, !isDark);
        int outlineVariant = hslToColor(pHue, nSat, outlineVariantL);

        return new MonetColorScheme(
                opaqueSeed, normStyle, normContrast, isDark,
                primary, onPrimary, primaryContainer, onPrimaryContainer,
                secondary, onSecondary, secondaryContainer, onSecondaryContainer,
                tertiary, onTertiary, tertiaryContainer, onTertiaryContainer,
                surface, surfaceLowest, surfaceLow, surfaceContainer,
                surfaceHigh, surfaceHighest, onSurface, onSurfaceVariant,
                outline, outlineVariant
        );
    }

    /**
     * Returns the active scheme configured in LauncherPreferences for the current dark/light mode.
     */
    @NonNull
    public static MonetColorScheme fromPreferences(@NonNull Context context) {
        return fromPreferences(context, ThemeHelper.isDarkTheme(context));
    }

    /**
     * Explicit dark/light override (used by CustomColorPickerBottomSheet dual Light/Dark preview).
     */
    @NonNull
    public static MonetColorScheme fromPreferences(@NonNull Context context, boolean isDark) {
        LauncherPreferences prefs = LauncherPreferences.getInstance(context);
        return generate(
                prefs.getActiveSeedColor(),
                prefs.getColorStyle(),
                prefs.getContrastLevel(),
                isDark
        );
    }

    /**
     * Returns a compact 3-color triad for MonetSwatchView: [primary, secondary/tertiary, container].
     */
    @NonNull
    public int[] toSwatchTriad() {
        int accent = STYLE_EXPRESSIVE.equals(styleId) ? tertiary : secondary;
        return new int[]{primary, accent, primaryContainer};
    }

    /**
     * Computes minimum WCAG contrast ratio across critical text pairs.
     */
    public double getMinTextContrast() {
        double min = calculateContrast(onPrimary, primary);
        min = Math.min(min, calculateContrast(onPrimaryContainer, primaryContainer));
        min = Math.min(min, calculateContrast(onSecondary, secondary));
        min = Math.min(min, calculateContrast(onSecondaryContainer, secondaryContainer));
        min = Math.min(min, calculateContrast(onTertiary, tertiary));
        min = Math.min(min, calculateContrast(onTertiaryContainer, tertiaryContainer));
        min = Math.min(min, calculateContrast(onSurface, surface));
        min = Math.min(min, calculateContrast(onSurfaceVariant, surfaceContainer));
        return min;
    }

    /**
     * Returns a deterministic cache key string suitable for ThemedIconHelper & animations.
     */
    @NonNull
    public String cacheKey() {
        return (seedColor & 0xFFFFFF) + "|" + styleId + "|" + contrastId + "|" + (isDark ? "D" : "L");
    }

    /**
     * Nudges foreground lightness toward black or white until WCAG contrast meets {@code minRatio}.
     */
    public static int ensureContrast(int fgColor, int bgColor, double minRatio, boolean preferDark) {
        int fg = 0xFF000000 | fgColor;
        int bg = 0xFF000000 | bgColor;
        if (calculateContrast(fg, bg) >= minRatio) {
            return fg;
        }
        float[] hsl = new float[3];
        colorToHsl(fg, hsl);
        float step = preferDark ? -0.04f : 0.04f;
        for (int i = 0; i < 16; i++) {
            hsl[2] = clamp(hsl[2] + step, 0f, 1f);
            fg = hslToColor(hsl[0], hsl[1], hsl[2]);
            if (calculateContrast(fg, bg) >= minRatio) {
                return fg;
            }
        }
        double contrastBlack = calculateContrast(BLACK, bg);
        double contrastWhite = calculateContrast(WHITE, bg);
        return contrastBlack >= contrastWhite ? BLACK : WHITE;
    }

    @NonNull
    public static String normalizeStyle(@NonNull String styleId) {
        switch (styleId) {
            case STYLE_VIBRANT:
            case STYLE_EXPRESSIVE:
            case STYLE_NEUTRAL:
            case STYLE_MONOCHROME:
            case STYLE_TONAL_SPOT:
                return styleId;
            default:
                return STYLE_TONAL_SPOT;
        }
    }

    @NonNull
    public static String normalizeContrast(@NonNull String contrastId) {
        switch (contrastId) {
            case CONTRAST_MEDIUM:
            case CONTRAST_HIGH:
            case CONTRAST_STANDARD:
                return contrastId;
            default:
                return CONTRAST_STANDARD;
        }
    }

    // --- Pure-Java color space & WCAG math (compatible with JVM unit tests) ---

    public static void colorToHsl(int argbColor, @NonNull float[] outHsl) {
        float rf = ((argbColor >> 16) & 0xFF) / 255f;
        float gf = ((argbColor >> 8) & 0xFF) / 255f;
        float bf = (argbColor & 0xFF) / 255f;

        float max = Math.max(rf, Math.max(gf, bf));
        float min = Math.min(rf, Math.min(gf, bf));
        float delta = max - min;

        float h;
        float s;
        float l = (max + min) / 2f;

        if (max == min) {
            h = 0f;
            s = 0f;
        } else {
            if (max == rf) {
                h = ((gf - bf) / delta) % 6f;
            } else if (max == gf) {
                h = ((bf - rf) / delta) + 2f;
            } else {
                h = ((rf - gf) / delta) + 4f;
            }
            s = delta / (1f - Math.abs(2f * l - 1f));
        }

        h = (h * 60f) % 360f;
        if (h < 0f) {
            h += 360f;
        }

        outHsl[0] = clamp(h, 0f, 360f);
        outHsl[1] = clamp(s, 0f, 1f);
        outHsl[2] = clamp(l, 0f, 1f);
    }

    public static int hslToColor(float h, float s, float l) {
        float hue = wrapHue(h);
        float sat = clamp(s, 0f, 1f);
        float lit = clamp(l, 0f, 1f);

        float c = (1f - Math.abs(2f * lit - 1f)) * sat;
        float m = lit - 0.5f * c;
        float x = c * (1f - Math.abs(((hue / 60f) % 2f) - 1f));

        int hueSegment = (int) (hue / 60f);
        float r = 0f, g = 0f, b = 0f;
        switch (hueSegment) {
            case 0:
                r = c + m; g = x + m; b = m;
                break;
            case 1:
                r = x + m; g = c + m; b = m;
                break;
            case 2:
                r = m; g = c + m; b = x + m;
                break;
            case 3:
                r = m; g = x + m; b = c + m;
                break;
            case 4:
                r = x + m; g = m; b = c + m;
                break;
            case 5:
            case 6:
            default:
                r = c + m; g = m; b = x + m;
                break;
        }

        int ri = clampInt(Math.round(r * 255f), 0, 255);
        int gi = clampInt(Math.round(g * 255f), 0, 255);
        int bi = clampInt(Math.round(b * 255f), 0, 255);
        return 0xFF000000 | (ri << 16) | (gi << 8) | bi;
    }

    public static double calculateLuminance(int argbColor) {
        double r = linearize(((argbColor >> 16) & 0xFF) / 255.0);
        double g = linearize(((argbColor >> 8) & 0xFF) / 255.0);
        double b = linearize((argbColor & 0xFF) / 255.0);
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    public static double calculateContrast(int foreground, int background) {
        double l1 = calculateLuminance(foreground);
        double l2 = calculateLuminance(background);
        double lighter = Math.max(l1, l2);
        double darker = Math.min(l1, l2);
        return (lighter + 0.05) / (darker + 0.05);
    }

    public static int blendArgb(int color1, int color2, float ratio) {
        float t = clamp(ratio, 0f, 1f);
        float inv = 1f - t;
        int a = Math.round(((color1 >>> 24) & 0xFF) * inv + ((color2 >>> 24) & 0xFF) * t);
        int r = Math.round(((color1 >> 16) & 0xFF) * inv + ((color2 >> 16) & 0xFF) * t);
        int g = Math.round(((color1 >> 8) & 0xFF) * inv + ((color2 >> 8) & 0xFF) * t);
        int b = Math.round((color1 & 0xFF) * inv + (color2 & 0xFF) * t);
        return (clampInt(a, 0, 255) << 24)
                | (clampInt(r, 0, 255) << 16)
                | (clampInt(g, 0, 255) << 8)
                | clampInt(b, 0, 255);
    }

    private static double linearize(double srgbChannel) {
        return srgbChannel <= 0.04045
                ? srgbChannel / 12.92
                : Math.pow((srgbChannel + 0.055) / 1.055, 2.4);
    }

    private static float pick(int index, float standard, float medium, float high) {
        if (index == 2) return high;
        if (index == 1) return medium;
        return standard;
    }

    private static float wrapHue(float hue) {
        float h = hue % 360f;
        return h < 0f ? h + 360f : h;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
