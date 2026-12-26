package com.example.brahmastra.utils;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.os.Build;
import android.util.TypedValue;

import androidx.annotation.AttrRes;
import androidx.annotation.NonNull;
import androidx.annotation.StyleRes;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.ColorUtils;

import com.example.brahmastra.R;
import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.DynamicColorsOptions;

/**
 * Material You theme & Dynamic Color engine for all Brahmastra activities.
 * Call {@link #applyLauncherTheme(Activity)} before {@code super.onCreate(savedInstanceState)}.
 */
public final class ThemeHelper {

    public static final String PALETTE_BLUE = LauncherPreferences.PALETTE_BLUE;
    public static final String PALETTE_SAGE = LauncherPreferences.PALETTE_SAGE;
    public static final String PALETTE_TERRACOTTA = LauncherPreferences.PALETTE_TERRACOTTA;
    public static final String PALETTE_LAVENDER = LauncherPreferences.PALETTE_LAVENDER;
    public static final String PALETTE_MONOCHROME = LauncherPreferences.PALETTE_MONOCHROME;
    public static final String PALETTE_OCEAN = LauncherPreferences.PALETTE_OCEAN;
    public static final String PALETTE_AMBER = LauncherPreferences.PALETTE_AMBER;
    public static final String PALETTE_ROSE = LauncherPreferences.PALETTE_ROSE;
    public static final String PALETTE_FOREST = LauncherPreferences.PALETTE_FOREST;

    private ThemeHelper() {
    }

    public static void applyNightMode(@NonNull Context context) {
        int mode = LauncherPreferences.getInstance(context).getThemeMode();
        int targetNightMode;
        switch (mode) {
            case LauncherPreferences.THEME_LIGHT:
                targetNightMode = AppCompatDelegate.MODE_NIGHT_NO;
                break;
            case LauncherPreferences.THEME_DARK:
                targetNightMode = AppCompatDelegate.MODE_NIGHT_YES;
                break;
            case LauncherPreferences.THEME_SYSTEM:
            default:
                targetNightMode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
                break;
        }
        if (AppCompatDelegate.getDefaultNightMode() != targetNightMode) {
            AppCompatDelegate.setDefaultNightMode(targetNightMode);
        }
    }

    /**
     * Applies DayNight mode, preset ThemeOverlay, and Material You DynamicColors (API 31+).
     * Must be invoked before {@code super.onCreate(savedInstanceState)} and {@code setContentView}.
     */
    public static void applyLauncherTheme(@NonNull Activity activity) {
        applyNightMode(activity);

        LauncherPreferences prefs = LauncherPreferences.getInstance(activity);
        String source = prefs.getColorSource();
        String paletteId = prefs.getPaletteId();
        String styleId = prefs.getColorStyle();
        int seedColor = prefs.getActiveSeedColor();

        boolean isMonochrome = MonetColorScheme.STYLE_MONOCHROME.equals(styleId)
                || (LauncherPreferences.COLOR_SOURCE_PRESET.equals(source)
                && PALETTE_MONOCHROME.equals(paletteId));

        String overlayPaletteId;
        if (isMonochrome) {
            overlayPaletteId = PALETTE_MONOCHROME;
        } else if (LauncherPreferences.COLOR_SOURCE_PRESET.equals(source)) {
            overlayPaletteId = paletteId;
        } else {
            overlayPaletteId = mapSeedColorToPaletteId(seedColor);
        }

        // Apply base ThemeOverlay for API 29-30 parity and Monochrome neutral surfaces
        activity.getTheme().applyStyle(getOverlayResForPalette(overlayPaletteId), true);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !isMonochrome) {
            DynamicColorsOptions options = new DynamicColorsOptions.Builder()
                    .setContentBasedSource(seedColor)
                    .build();
            DynamicColors.applyToActivityIfAvailable(activity, options);
        }
    }

    /**
     * Convenience delegate returning the active {@link MonetColorScheme} for the current mode.
     */
    @NonNull
    public static MonetColorScheme getActiveScheme(@NonNull Context context) {
        return MonetColorScheme.fromPreferences(context);
    }

    public static int getSeedColorForPalette(@NonNull String paletteId) {
        switch (paletteId) {
            case PALETTE_SAGE:
                return 0xFF386A20;
            case PALETTE_TERRACOTTA:
                return 0xFF9C4146;
            case PALETTE_LAVENDER:
                return 0xFF6750A4;
            case PALETTE_MONOCHROME:
                return 0xFF5F6368;
            case PALETTE_OCEAN:
                return 0xFF006E8C;
            case PALETTE_AMBER:
                return 0xFFB06D00;
            case PALETTE_ROSE:
                return 0xFFAD2E62;
            case PALETTE_FOREST:
                return 0xFF006A52;
            case PALETTE_BLUE:
            default:
                return 0xFF1A73E8;
        }
    }

    @StyleRes
    public static int getOverlayResForPalette(@NonNull String paletteId) {
        switch (paletteId) {
            case PALETTE_SAGE:
            case PALETTE_FOREST:
                return R.style.ThemeOverlay_Brahmastra_Palette_Sage;
            case PALETTE_TERRACOTTA:
            case PALETTE_AMBER:
            case PALETTE_ROSE:
                return R.style.ThemeOverlay_Brahmastra_Palette_Terracotta;
            case PALETTE_LAVENDER:
                return R.style.ThemeOverlay_Brahmastra_Palette_Lavender;
            case PALETTE_MONOCHROME:
                return R.style.ThemeOverlay_Brahmastra_Palette_Monochrome;
            case PALETTE_OCEAN:
            case PALETTE_BLUE:
            default:
                return R.style.ThemeOverlay_Brahmastra_Palette_Blue;
        }
    }

    @NonNull
    public static String mapSeedColorToPaletteId(int seedColor) {
        float[] hsl = new float[3];
        ColorUtils.colorToHSL(seedColor, hsl);
        float hue = hsl[0];
        float sat = hsl[1];
        if (sat < 0.14f) {
            return PALETTE_MONOCHROME;
        }
        if (hue < 28f || hue >= 335f) {
            return PALETTE_TERRACOTTA;
        }
        if (hue < 165f) {
            return PALETTE_SAGE;
        }
        if (hue < 250f) {
            return PALETTE_BLUE;
        }
        return PALETTE_LAVENDER;
    }

    public static boolean isDarkTheme(@NonNull Context context) {
        int mode = LauncherPreferences.getInstance(context).getThemeMode();
        if (mode == LauncherPreferences.THEME_DARK) {
            return true;
        }
        if (mode == LauncherPreferences.THEME_LIGHT) {
            return false;
        }
        int nightFlags = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return nightFlags == Configuration.UI_MODE_NIGHT_YES;
    }

    public static int resolveColorAttr(@NonNull Context context, @AttrRes int attrResId, int fallbackColor) {
        TypedValue typedValue = new TypedValue();
        if (context.getTheme().resolveAttribute(attrResId, typedValue, true)) {
            if (typedValue.resourceId != 0) {
                return context.getColor(typedValue.resourceId);
            }
            return typedValue.data;
        }
        TypedArray ta = context.obtainStyledAttributes(new int[]{attrResId});
        try {
            return ta.getColor(0, fallbackColor);
        } finally {
            ta.recycle();
        }
    }
}
