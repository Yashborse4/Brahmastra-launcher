package com.example.brahmastra.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.brahmastra.R;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Registry of curated Material You wallpaper presets with 4-seed palettes
 * and backward-compatible wrappers delegating extraction to {@link MonetColorExtractor}.
 */
public final class WallpaperPresetRegistry {

    public static final class PresetWallpaper {
        public final String resName;
        public final String title;
        @DrawableRes
        public final int drawableRes;
        public final int seedColor;
        public final boolean isLight;
        @NonNull
        public final int[] candidateSeeds;

        public PresetWallpaper(@NonNull String resName,
                               @NonNull String title,
                               @DrawableRes int drawableRes,
                               int seedColor,
                               boolean isLight) {
            this(resName, title, drawableRes, seedColor, isLight,
                    MonetColorExtractor.selectFourDistinctFromColors(
                            new int[]{seedColor}, seedColor, 0, 0, seedColor));
        }

        public PresetWallpaper(@NonNull String resName,
                               @NonNull String title,
                               @DrawableRes int drawableRes,
                               int seedColor,
                               boolean isLight,
                               @NonNull int[] candidateSeeds) {
            this.resName = resName;
            this.title = title;
            this.drawableRes = drawableRes;
            this.seedColor = seedColor;
            this.isLight = isLight;
            this.candidateSeeds = candidateSeeds;
        }
    }

    public interface SeedExtractionCallback {
        void onSeedExtracted(int seedColor, boolean isLightWallpaper);
    }

    private static final List<PresetWallpaper> PRESETS = Collections.unmodifiableList(Arrays.asList(
            new PresetWallpaper("wallpaper_material_aurora", "Aurora",
                    R.drawable.wallpaper_material_aurora, 0xFF00BFA5, false,
                    new int[]{0xFF00BFA5, 0xFF00796B, 0xFF5C6BC0, 0xFF26C6DA}),
            new PresetWallpaper("wallpaper_material_sunset", "Sunset",
                    R.drawable.wallpaper_material_sunset, 0xFFFF7043, false,
                    new int[]{0xFFFF7043, 0xFFC2185B, 0xFFFFB300, 0xFF7E57C2}),
            new PresetWallpaper("wallpaper_material_ocean", "Ocean",
                    R.drawable.wallpaper_material_ocean, 0xFF0288D1, false,
                    new int[]{0xFF0288D1, 0xFF00838F, 0xFF3949AB, 0xFF26A69A}),
            new PresetWallpaper("wallpaper_material_lavender", "Lavender",
                    R.drawable.wallpaper_material_lavender, 0xFF7E57C2, false,
                    new int[]{0xFF7E57C2, 0xFF5E35B1, 0xFFEC407A, 0xFF5C6BC0}),
            new PresetWallpaper("wallpaper_material_obsidian", "Obsidian",
                    R.drawable.wallpaper_material_obsidian, 0xFFF59E0B, false,
                    new int[]{0xFFF59E0B, 0xFF5F6368, 0xFF78909C, 0xFFD97706}),
            new PresetWallpaper("wallpaper_m3_sage", "Sage Bloom",
                    R.drawable.wallpaper_m3_sage, 0xFF386A20, false,
                    new int[]{0xFF386A20, 0xFF558B2F, 0xFF00695C, 0xFF8D6E63}),
            new PresetWallpaper("wallpaper_m3_terracotta", "Terracotta Wave",
                    R.drawable.wallpaper_m3_terracotta, 0xFF9C4146, false,
                    new int[]{0xFF9C4146, 0xFFBF360C, 0xFF8D6E63, 0xFFAD1457}),
            new PresetWallpaper("wallpaper_m3_monochrome", "Monochrome Slate",
                    R.drawable.wallpaper_m3_monochrome, 0xFF5F6368, false,
                    new int[]{0xFF5F6368, 0xFF37474F, 0xFF78909C, 0xFF455A64}),
            new PresetWallpaper("wallpaper_m3_pixel_bloom", "Pixel Bloom",
                    R.drawable.wallpaper_m3_pixel_bloom, 0xFF1A73E8, false,
                    new int[]{0xFF1A73E8, 0xFF00897B, 0xFF7B1FA2, 0xFFE65100})
    ));

    private WallpaperPresetRegistry() {
    }

    @NonNull
    public static List<PresetWallpaper> getPresets() {
        return PRESETS;
    }

    @NonNull
    public static PresetWallpaper findByResName(@Nullable String resName) {
        if (resName != null) {
            for (PresetWallpaper preset : PRESETS) {
                if (preset.resName.equals(resName)) {
                    return preset;
                }
            }
        }
        return PRESETS.get(0);
    }

    @DrawableRes
    public static int resolveDrawableRes(@NonNull Context context, @Nullable String resName) {
        if (resName == null) {
            return R.drawable.wallpaper_material_aurora;
        }
        switch (resName) {
            case "wallpaper_material_sunset":
                return R.drawable.wallpaper_material_sunset;
            case "wallpaper_material_ocean":
                return R.drawable.wallpaper_material_ocean;
            case "wallpaper_material_lavender":
                return R.drawable.wallpaper_material_lavender;
            case "wallpaper_material_obsidian":
                return R.drawable.wallpaper_material_obsidian;
            case "wallpaper_m3_sage":
                return R.drawable.wallpaper_m3_sage;
            case "wallpaper_m3_terracotta":
                return R.drawable.wallpaper_m3_terracotta;
            case "wallpaper_m3_monochrome":
                return R.drawable.wallpaper_m3_monochrome;
            case "wallpaper_m3_pixel_bloom":
                return R.drawable.wallpaper_m3_pixel_bloom;
            case "wallpaper_material_aurora":
            default:
                return R.drawable.wallpaper_material_aurora;
        }
    }

    /**
     * Loads a preset wallpaper drawable safely with a vibrant programmatic gradient fallback.
     */
    @NonNull
    public static Drawable createWallpaperDrawable(@NonNull Context context, @Nullable String resName) {
        int resId = resolveDrawableRes(context, resName);
        Drawable drawable = null;
        try {
            drawable = ContextCompat.getDrawable(context, resId);
        } catch (RuntimeException ignored) {
            drawable = null;
        }
        if (drawable != null) {
            return drawable;
        }
        PresetWallpaper preset = findByResName(resName);
        int start = preset.candidateSeeds.length > 0 ? preset.candidateSeeds[0] : preset.seedColor;
        int end = preset.candidateSeeds.length > 1 ? preset.candidateSeeds[1] : 0xFF0B1E3D;
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{start, end});
    }

    /**
     * Applies a preset wallpaper selection and updates cached Material You 4-seed palette & luminance.
     */
    public static void applyPresetSelection(@NonNull Context context, @NonNull PresetWallpaper preset) {
        LauncherPreferences prefs = LauncherPreferences.getInstance(context);
        prefs.setWallpaperType(LauncherPreferences.WALLPAPER_TYPE_PRESET);
        prefs.setWallpaperPresetResName(preset.resName);
        prefs.setExtractedSeeds(preset.candidateSeeds);
        if (prefs.isAutoColorOnWallpaperEnabled()) {
            prefs.setWallpaperSeedIndex(0);
        }
        prefs.setWallpaperLight(preset.isLight);
        WallpaperManager.syncSystemWallpaperFromPresetAsync(context, preset.resName, preset.drawableRes);
    }

    /**
     * Legacy wrapper delegating preset drawable seed extraction to {@link MonetColorExtractor}.
     */
    public static void extractFromDrawableAsync(@NonNull Context context,
                                                @DrawableRes int drawableRes,
                                                @Nullable SeedExtractionCallback callback) {
        PresetWallpaper target = PRESETS.get(0);
        for (PresetWallpaper preset : PRESETS) {
            if (preset.drawableRes == drawableRes) {
                target = preset;
                break;
            }
        }
        final Context appContext = context.getApplicationContext();
        MonetColorExtractor.extractFromPresetAsync(appContext, target, result -> {
            MonetColorExtractor.persistResult(appContext, result);
            if (callback != null) {
                callback.onSeedExtracted(result.seeds[0], result.isLightWallpaper);
            }
        });
    }

    /**
     * Legacy wrapper delegating bitmap seed extraction to {@link MonetColorExtractor}.
     */
    public static void extractFromBitmapAsync(@NonNull Context context,
                                              @Nullable Bitmap sourceBitmap,
                                              @Nullable SeedExtractionCallback callback) {
        final Context appContext = context.getApplicationContext();
        String cacheKey = "bitmap:" + (sourceBitmap != null ? sourceBitmap.getGenerationId() : 0);
        MonetColorExtractor.extractFromBitmapAsync(appContext, cacheKey, sourceBitmap, result -> {
            MonetColorExtractor.persistResult(appContext, result);
            if (callback != null) {
                callback.onSeedExtracted(result.seeds[0], result.isLightWallpaper);
            }
        });
    }

    public static boolean isWallpaperLight(@NonNull Context context) {
        return LauncherPreferences.getInstance(context).isWallpaperLight();
    }
}
