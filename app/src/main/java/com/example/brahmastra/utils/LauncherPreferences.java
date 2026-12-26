package com.example.brahmastra.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import androidx.annotation.NonNull;

import com.example.brahmastra.AppConfig;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Centralized typed preference store for Pixel Material 3 customization,
 * home layout, dock slots, widgets, drawer physics, and motion settings.
 */
public final class LauncherPreferences {

    public static final int THEME_LIGHT = 0;
    public static final int THEME_DARK = 1;
    public static final int THEME_SYSTEM = 2;

    public static final String COLOR_SOURCE_WALLPAPER = "wallpaper";
    public static final String COLOR_SOURCE_PRESET = "preset";
    public static final String COLOR_SOURCE_CUSTOM = "custom";

    public static final String PALETTE_BLUE = "blue";
    public static final String PALETTE_SAGE = "sage";
    public static final String PALETTE_TERRACOTTA = "terracotta";
    public static final String PALETTE_LAVENDER = "lavender";
    public static final String PALETTE_MONOCHROME = "monochrome";
    public static final String PALETTE_OCEAN = "ocean";
    public static final String PALETTE_AMBER = "amber";
    public static final String PALETTE_ROSE = "rose";
    public static final String PALETTE_FOREST = "forest";

    public static final String STYLE_TONAL_SPOT = MonetColorScheme.STYLE_TONAL_SPOT;
    public static final String STYLE_VIBRANT = MonetColorScheme.STYLE_VIBRANT;
    public static final String STYLE_EXPRESSIVE = MonetColorScheme.STYLE_EXPRESSIVE;
    public static final String STYLE_NEUTRAL = MonetColorScheme.STYLE_NEUTRAL;
    public static final String STYLE_MONOCHROME = MonetColorScheme.STYLE_MONOCHROME;

    public static final String CONTRAST_STANDARD = MonetColorScheme.CONTRAST_STANDARD;
    public static final String CONTRAST_MEDIUM = MonetColorScheme.CONTRAST_MEDIUM;
    public static final String CONTRAST_HIGH = MonetColorScheme.CONTRAST_HIGH;

    public static final String WALLPAPER_TYPE_PRESET = "preset";
    public static final String WALLPAPER_TYPE_CUSTOM_FILE = "custom_file";
    public static final String WALLPAPER_TYPE_DOWNLOADS = "downloads";

    public static final String SHAPE_SQUIRCLE = "squircle";
    public static final String SHAPE_CIRCLE = "circle";
    public static final String SHAPE_ROUNDED_SQUARE = "rounded_square";
    public static final String SHAPE_TEARDROP = "teardrop";
    public static final String SHAPE_PEBBLE = "pebble";

    public static final String GRID_4X4 = "4x4";
    public static final String GRID_4X5 = "4x5";
    public static final String GRID_5X5 = "5x5";
    public static final String GRID_5X6 = "5x6";

    public static final String CLOCK_STACKED = "stacked";
    public static final String CLOCK_COMPACT = "compact";
    public static final String CLOCK_ANALOG = "analog";
    public static final String CLOCK_IOS_GLASS = "ios_glass";
    public static final String CLOCK_EDITORIAL_SERIF = "editorial_serif";
    public static final String CLOCK_DIGITAL_MONO = "digital_mono";

    public static final String SPEED_STANDARD = "standard";
    public static final String SPEED_SNAPPY = "snappy";
    public static final String SPEED_REDUCED = "reduced";

    public static final String KEY_THEME_MODE = "pref_theme_mode";
    public static final String KEY_COLOR_SOURCE = "pref_color_source";
    public static final String KEY_PALETTE_ID = "pref_palette_id";
    public static final String KEY_EXTRACTED_SEED_COLOR = "pref_extracted_seed_color";
    public static final String KEY_CUSTOM_SEED_COLOR = "pref_custom_seed_color";
    public static final String KEY_WALLPAPER_SEED_INDEX = "pref_wallpaper_seed_index";
    public static final String KEY_EXTRACTED_SEEDS_CSV = "pref_extracted_seeds_csv";
    public static final String KEY_COLOR_STYLE = "pref_color_style";
    public static final String KEY_CONTRAST_LEVEL = "pref_contrast_level";
    public static final String KEY_AUTO_COLOR_ON_WALLPAPER = "pref_auto_color_on_wallpaper";
    public static final String KEY_WALLPAPER_TYPE = "pref_wallpaper_type";
    public static final String KEY_WALLPAPER_PRESET_RES = "pref_wallpaper_preset_res";
    public static final String KEY_WALLPAPER_CUSTOM_PATH = "pref_wallpaper_custom_path";
    public static final String KEY_WALLPAPER_IS_LIGHT = "pref_wallpaper_is_light";
    public static final String KEY_THEMED_ICONS = "pref_themed_icons";
    public static final String KEY_ICON_SHAPE = "pref_icon_shape";
    public static final String KEY_GRID_PRESET = "pref_grid_preset";
    public static final String KEY_SHOW_HOME_LABELS = "pref_show_home_labels";
    public static final String KEY_CLOCK_STYLE = "pref_clock_style";
    public static final String KEY_CLOCK_FONT = "pref_clock_font";
    public static final String KEY_CLOCK_SIZE = "pref_clock_size";
    public static final String KEY_CLOCK_ALIGNMENT = "pref_clock_alignment";
    public static final String KEY_CLOCK_24H = "pref_clock_24h";
    public static final String KEY_CLOCK_SECONDS = "pref_clock_seconds";
    public static final String KEY_CLOCK_DATE_FORMAT = "pref_clock_date_format";
    public static final String KEY_WIDGET_SURFACE = "pref_widget_surface";
    public static final String KEY_WIDGET_CORNER_RADIUS = "pref_widget_corner_radius";
    public static final String KEY_ICON_SIZE = "pref_icon_size";
    public static final String KEY_LABEL_FONT = "pref_label_font";
    public static final String KEY_ENABLED_WIDGETS = "pref_enabled_widgets";
    public static final String KEY_DRAWER_BLUR_RADIUS = "pref_drawer_blur_radius";
    public static final String KEY_DRAWER_OPACITY = "pref_drawer_opacity";
    public static final String KEY_ANIMATION_SPEED = "pref_animation_speed";
    public static final String KEY_DOCK_PACKAGES = "pref_dock_packages";
    public static final String KEY_HOME_TILE_PACKAGES = "pref_home_tile_packages";
    public static final String KEY_HOME_PAGES_LAYOUT = "pref_home_pages_layout";
    public static final String KEY_HOME_LAYOUT_MODE = "pref_home_layout_mode";
    public static final String KEY_DEFAULT_HOME_PAGE = "pref_default_home_page";
    public static final String HOME_MODE_DRAWER = "drawer";
    public static final String HOME_MODE_STANDARD = "standard";
    public static final String KEY_SHIFT_NOTE = "pref_shift_note";

    public static final int DEFAULT_SEED_COLOR = 0xFF1A73E8;
    public static final String DEFAULT_WALLPAPER_PRESET = "wallpaper_material_aurora";
    public static final int MAX_DOCK_SLOTS = 5;

    private static volatile LauncherPreferences instance;
    private final SharedPreferences prefs;
    private final boolean lowRamDevice;

    private LauncherPreferences(@NonNull Context context) {
        Context appContext = context.getApplicationContext();
        this.prefs = appContext.getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE);
        boolean lowRam = false;
        try {
            android.app.ActivityManager am =
                    (android.app.ActivityManager) appContext.getSystemService(Context.ACTIVITY_SERVICE);
            lowRam = am != null && am.isLowRamDevice();
        } catch (Exception ignored) {
        }
        this.lowRamDevice = lowRam;
        migrateLegacyPreferences(appContext);
    }

    public static LauncherPreferences getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (LauncherPreferences.class) {
                if (instance == null) {
                    instance = new LauncherPreferences(context);
                }
            }
        }
        return instance;
    }

    private void migrateLegacyPreferences(@NonNull Context appContext) {
        if (!prefs.contains(KEY_THEME_MODE)) {
            SharedPreferences legacyThemePrefs =
                    appContext.getSharedPreferences("theme_preferences", Context.MODE_PRIVATE);
            if (legacyThemePrefs.contains("theme_mode")) {
                int legacyMode = legacyThemePrefs.getInt("theme_mode", THEME_SYSTEM);
                prefs.edit().putInt(KEY_THEME_MODE, legacyMode).apply();
            }
        }
        if (!prefs.contains(KEY_HOME_TILE_PACKAGES) && prefs.contains(AppConfig.KEY_HOME_TILE_PACKAGES)) {
            Set<String> legacyTiles = prefs.getStringSet(AppConfig.KEY_HOME_TILE_PACKAGES, null);
            if (legacyTiles != null && !legacyTiles.isEmpty()) {
                setHomeTilePackages(new ArrayList<>(legacyTiles));
            }
        }
    }

    public SharedPreferences getRawPrefs() {
        return prefs;
    }

    public void registerListener(@NonNull SharedPreferences.OnSharedPreferenceChangeListener listener) {
        prefs.registerOnSharedPreferenceChangeListener(listener);
    }

    public void unregisterListener(@NonNull SharedPreferences.OnSharedPreferenceChangeListener listener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener);
    }

    // --- Theme & Dynamic Color ---

    public int getThemeMode() {
        return prefs.getInt(KEY_THEME_MODE, THEME_SYSTEM);
    }

    public void setThemeMode(int themeMode) {
        int clamped = (themeMode == THEME_LIGHT || themeMode == THEME_DARK) ? themeMode : THEME_SYSTEM;
        prefs.edit().putInt(KEY_THEME_MODE, clamped).apply();
    }

    @NonNull
    public String getColorSource() {
        return prefs.getString(KEY_COLOR_SOURCE, COLOR_SOURCE_WALLPAPER);
    }

    public void setColorSource(@NonNull String source) {
        String normalized;
        if (COLOR_SOURCE_PRESET.equals(source)) {
            normalized = COLOR_SOURCE_PRESET;
        } else if (COLOR_SOURCE_CUSTOM.equals(source)) {
            normalized = COLOR_SOURCE_CUSTOM;
        } else {
            normalized = COLOR_SOURCE_WALLPAPER;
        }
        prefs.edit().putString(KEY_COLOR_SOURCE, normalized).apply();
    }

    @NonNull
    public String getPaletteId() {
        return prefs.getString(KEY_PALETTE_ID, PALETTE_BLUE);
    }

    public void setPaletteId(@NonNull String paletteId) {
        prefs.edit().putString(KEY_PALETTE_ID, paletteId).apply();
    }

    public int getExtractedSeedColor() {
        return prefs.getInt(KEY_EXTRACTED_SEED_COLOR, DEFAULT_SEED_COLOR);
    }

    public void setExtractedSeedColor(int argbColor) {
        prefs.edit().putInt(KEY_EXTRACTED_SEED_COLOR, 0xFF000000 | argbColor).apply();
    }

    public int getCustomSeedColor() {
        return prefs.getInt(KEY_CUSTOM_SEED_COLOR, DEFAULT_SEED_COLOR);
    }

    public void setCustomSeedColor(int argbColor) {
        prefs.edit().putInt(KEY_CUSTOM_SEED_COLOR, 0xFF000000 | argbColor).apply();
    }

    public int getWallpaperSeedIndex() {
        int raw = prefs.getInt(KEY_WALLPAPER_SEED_INDEX, 0);
        return Math.max(0, Math.min(MonetColorExtractor.SEED_COUNT - 1, raw));
    }

    public void setWallpaperSeedIndex(int index) {
        int clamped = Math.max(0, Math.min(MonetColorExtractor.SEED_COUNT - 1, index));
        int[] seeds = getExtractedSeeds();
        prefs.edit()
                .putInt(KEY_WALLPAPER_SEED_INDEX, clamped)
                .putInt(KEY_EXTRACTED_SEED_COLOR, seeds[clamped])
                .apply();
    }

    @NonNull
    public int[] getExtractedSeeds() {
        String csv = prefs.getString(KEY_EXTRACTED_SEEDS_CSV, "");
        if (!TextUtils.isEmpty(csv)) {
            String[] parts = csv.split(",");
            if (parts.length >= MonetColorExtractor.SEED_COUNT) {
                int[] parsed = new int[MonetColorExtractor.SEED_COUNT];
                boolean ok = true;
                for (int i = 0; i < MonetColorExtractor.SEED_COUNT; i++) {
                    try {
                        String token = parts[i].trim();
                        int color = token.startsWith("#")
                                ? (int) Long.parseLong(token.substring(1), 16)
                                : Integer.parseInt(token);
                        parsed[i] = 0xFF000000 | color;
                    } catch (NumberFormatException e) {
                        ok = false;
                        break;
                    }
                }
                if (ok) {
                    return parsed;
                }
            }
        }
        if (WALLPAPER_TYPE_PRESET.equals(getWallpaperType())) {
            WallpaperPresetRegistry.PresetWallpaper preset =
                    WallpaperPresetRegistry.findByResName(getWallpaperPresetResName());
            if (preset.candidateSeeds != null && preset.candidateSeeds.length >= MonetColorExtractor.SEED_COUNT) {
                return preset.candidateSeeds.clone();
            }
        }
        int fallback = prefs.getInt(KEY_EXTRACTED_SEED_COLOR, DEFAULT_SEED_COLOR);
        return MonetColorExtractor.selectFourDistinctFromColors(
                new int[]{fallback}, fallback, 0, 0, DEFAULT_SEED_COLOR);
    }

    public void setExtractedSeeds(@NonNull int[] seeds) {
        int[] normalized = new int[MonetColorExtractor.SEED_COUNT];
        int fallback = getExtractedSeedColor();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < MonetColorExtractor.SEED_COUNT; i++) {
            int c = 0xFF000000 | (i < seeds.length ? seeds[i] : fallback);
            normalized[i] = c;
            if (i > 0) {
                sb.append(',');
            }
            sb.append(DynamicColorApplier.toHexString(c));
        }
        int clampedIdx = getWallpaperSeedIndex();
        prefs.edit()
                .putString(KEY_EXTRACTED_SEEDS_CSV, sb.toString())
                .putInt(KEY_EXTRACTED_SEED_COLOR, normalized[clampedIdx])
                .apply();
    }

    @NonNull
    public String getColorStyle() {
        return MonetColorScheme.normalizeStyle(prefs.getString(KEY_COLOR_STYLE, STYLE_TONAL_SPOT));
    }

    public void setColorStyle(@NonNull String styleId) {
        prefs.edit().putString(KEY_COLOR_STYLE, MonetColorScheme.normalizeStyle(styleId)).apply();
    }

    @NonNull
    public String getContrastLevel() {
        return MonetColorScheme.normalizeContrast(prefs.getString(KEY_CONTRAST_LEVEL, CONTRAST_STANDARD));
    }

    public void setContrastLevel(@NonNull String contrastId) {
        prefs.edit().putString(KEY_CONTRAST_LEVEL, MonetColorScheme.normalizeContrast(contrastId)).apply();
    }

    public boolean isAutoColorOnWallpaperEnabled() {
        return prefs.getBoolean(KEY_AUTO_COLOR_ON_WALLPAPER, true);
    }

    public void setAutoColorOnWallpaperEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_COLOR_ON_WALLPAPER, enabled).apply();
    }

    public int getActiveSeedColor() {
        String source = getColorSource();
        if (COLOR_SOURCE_CUSTOM.equals(source)) {
            return getCustomSeedColor();
        }
        if (COLOR_SOURCE_PRESET.equals(source)) {
            return ThemeHelper.getSeedColorForPalette(getPaletteId());
        }
        int[] seeds = getExtractedSeeds();
        return seeds[getWallpaperSeedIndex()];
    }

    public void applyBestWallpaperColor() {
        int[] seeds = getExtractedSeeds();
        prefs.edit()
                .putString(KEY_COLOR_SOURCE, COLOR_SOURCE_WALLPAPER)
                .putInt(KEY_WALLPAPER_SEED_INDEX, 0)
                .putInt(KEY_EXTRACTED_SEED_COLOR, seeds[0])
                .putString(KEY_COLOR_STYLE, STYLE_TONAL_SPOT)
                .putString(KEY_CONTRAST_LEVEL, CONTRAST_STANDARD)
                .apply();
    }

    // --- Wallpaper ---

    @NonNull
    public String getWallpaperType() {
        return prefs.getString(KEY_WALLPAPER_TYPE, WALLPAPER_TYPE_PRESET);
    }

    public void setWallpaperType(@NonNull String wallpaperType) {
        prefs.edit().putString(KEY_WALLPAPER_TYPE, wallpaperType).apply();
    }

    @NonNull
    public String getWallpaperPresetResName() {
        return prefs.getString(KEY_WALLPAPER_PRESET_RES, DEFAULT_WALLPAPER_PRESET);
    }

    public void setWallpaperPresetResName(@NonNull String resName) {
        prefs.edit()
                .putString(KEY_WALLPAPER_TYPE, WALLPAPER_TYPE_PRESET)
                .putString(KEY_WALLPAPER_PRESET_RES, resName)
                .apply();
    }

    @NonNull
    public String getWallpaperCustomPath() {
        return prefs.getString(KEY_WALLPAPER_CUSTOM_PATH, "");
    }

    public void setWallpaperCustomPath(@NonNull String absolutePath) {
        prefs.edit()
                .putString(KEY_WALLPAPER_TYPE, WALLPAPER_TYPE_CUSTOM_FILE)
                .putString(KEY_WALLPAPER_CUSTOM_PATH, absolutePath)
                .apply();
    }

    public boolean isWallpaperLight() {
        return prefs.getBoolean(KEY_WALLPAPER_IS_LIGHT, false);
    }

    public void setWallpaperLight(boolean isLight) {
        prefs.edit().putBoolean(KEY_WALLPAPER_IS_LIGHT, isLight).apply();
    }

    // --- Icons & Grid ---

    public boolean isThemedIconsEnabled() {
        return prefs.getBoolean(KEY_THEMED_ICONS, false);
    }

    public void setThemedIconsEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_THEMED_ICONS, enabled).apply();
    }

    @NonNull
    public String getIconShape() {
        return prefs.getString(KEY_ICON_SHAPE, SHAPE_CIRCLE);
    }

    public void setIconShape(@NonNull String shapeId) {
        prefs.edit().putString(KEY_ICON_SHAPE, shapeId).apply();
    }

    @NonNull
    public String getGridPreset() {
        return prefs.getString(KEY_GRID_PRESET, GRID_5X5);
    }

    public void setGridPreset(@NonNull String gridPreset) {
        prefs.edit().putString(KEY_GRID_PRESET, gridPreset).apply();
    }

    public int getGridColumns() {
        String preset = getGridPreset();
        if (GRID_5X5.equals(preset) || GRID_5X6.equals(preset)) {
            return 5;
        }
        return 4;
    }

    public int getGridRows() {
        String preset = getGridPreset();
        if (GRID_4X4.equals(preset)) {
            return 4;
        }
        if (GRID_5X6.equals(preset)) {
            return 6;
        }
        return 5;
    }

    public boolean isShowHomeLabels() {
        return prefs.getBoolean(KEY_SHOW_HOME_LABELS, true);
    }

    public void setShowHomeLabels(boolean show) {
        prefs.edit().putBoolean(KEY_SHOW_HOME_LABELS, show).apply();
    }

    // --- Clock & Widgets ---

    @NonNull
    public String getClockStyle() {
        return prefs.getString(KEY_CLOCK_STYLE, CLOCK_STACKED);
    }

    public void setClockStyle(@NonNull String clockStyle) {
        prefs.edit().putString(KEY_CLOCK_STYLE, clockStyle).apply();
    }

    @NonNull
    public String getClockFont() {
        return prefs.getString(KEY_CLOCK_FONT, WidgetStyleHelper.FONT_SANS);
    }

    public void setClockFont(@NonNull String fontId) {
        prefs.edit().putString(KEY_CLOCK_FONT, fontId).apply();
    }

    @NonNull
    public String getClockSize() {
        return prefs.getString(KEY_CLOCK_SIZE, WidgetStyleHelper.SIZE_REGULAR);
    }

    public void setClockSize(@NonNull String sizeId) {
        prefs.edit().putString(KEY_CLOCK_SIZE, sizeId).apply();
    }

    @NonNull
    public String getClockAlignment() {
        return prefs.getString(KEY_CLOCK_ALIGNMENT, WidgetStyleHelper.ALIGN_CENTER);
    }

    public void setClockAlignment(@NonNull String alignment) {
        prefs.edit().putString(KEY_CLOCK_ALIGNMENT, alignment).apply();
    }

    public boolean isUse24HourClock() {
        return prefs.getBoolean(KEY_CLOCK_24H, false);
    }

    public void setUse24HourClock(boolean use24h) {
        prefs.edit().putBoolean(KEY_CLOCK_24H, use24h).apply();
    }

    public boolean isShowClockSeconds() {
        return prefs.getBoolean(KEY_CLOCK_SECONDS, false);
    }

    public void setShowClockSeconds(boolean showSeconds) {
        prefs.edit().putBoolean(KEY_CLOCK_SECONDS, showSeconds).apply();
    }

    @NonNull
    public String getClockDateFormat() {
        return prefs.getString(KEY_CLOCK_DATE_FORMAT, WidgetStyleHelper.DATE_FULL);
    }

    public void setClockDateFormat(@NonNull String dateFormat) {
        prefs.edit().putString(KEY_CLOCK_DATE_FORMAT, dateFormat).apply();
    }

    @NonNull
    public String getWidgetSurface() {
        return prefs.getString(KEY_WIDGET_SURFACE, WidgetStyleHelper.SURFACE_TONAL);
    }

    public void setWidgetSurface(@NonNull String surface) {
        prefs.edit().putString(KEY_WIDGET_SURFACE, surface).apply();
    }

    public int getWidgetCornerRadius() {
        return WidgetStyleHelper.clampCornerRadiusDp(
                prefs.getInt(KEY_WIDGET_CORNER_RADIUS, WidgetStyleHelper.DEFAULT_CORNER_RADIUS_DP));
    }

    public void setWidgetCornerRadius(int radiusDp) {
        prefs.edit().putInt(KEY_WIDGET_CORNER_RADIUS, WidgetStyleHelper.clampCornerRadiusDp(radiusDp)).apply();
    }

    @NonNull
    public String getIconSize() {
        return prefs.getString(KEY_ICON_SIZE, WidgetStyleHelper.SIZE_DEFAULT);
    }

    public void setIconSize(@NonNull String sizeId) {
        prefs.edit().putString(KEY_ICON_SIZE, sizeId).apply();
    }

    @NonNull
    public String getLabelFont() {
        return prefs.getString(KEY_LABEL_FONT, WidgetStyleHelper.FONT_SANS);
    }

    public void setLabelFont(@NonNull String fontId) {
        prefs.edit().putString(KEY_LABEL_FONT, fontId).apply();
    }

    @NonNull
    public Set<String> getEnabledWidgets() {
        Set<String> stored = prefs.getStringSet(KEY_ENABLED_WIDGETS, null);
        if (stored == null) {
            return new HashSet<>(Arrays.asList("at_a_glance", "m3_clock"));
        }
        Set<String> filtered = new HashSet<>(stored);
        filtered.remove("quick_actions");
        return filtered;
    }

    public void setEnabledWidgets(@NonNull Set<String> widgetIds) {
        prefs.edit().putStringSet(KEY_ENABLED_WIDGETS, new HashSet<>(widgetIds)).apply();
    }

    public boolean isWidgetEnabled(@NonNull String widgetId) {
        return getEnabledWidgets().contains(widgetId);
    }

    public void setWidgetEnabled(@NonNull String widgetId, boolean enabled) {
        Set<String> current = getEnabledWidgets();
        if (enabled) {
            current.add(widgetId);
        } else {
            current.remove(widgetId);
        }
        setEnabledWidgets(current);
    }

    // --- Drawer & Motion ---

    @NonNull
    public String getPrefsName() {
        return AppConfig.PREF_NAME;
    }

    public int getDefaultHomePage() {
        return Math.max(0, prefs.getInt(KEY_DEFAULT_HOME_PAGE, 0));
    }

    public void setDefaultHomePage(int pageIndex) {
        prefs.edit().putInt(KEY_DEFAULT_HOME_PAGE, Math.max(0, pageIndex)).apply();
    }

    @NonNull
    public String getHomeLayoutMode() {
        return prefs.getString(KEY_HOME_LAYOUT_MODE, HOME_MODE_DRAWER);
    }

    public void setHomeLayoutMode(@NonNull String mode) {
        String normalized = HOME_MODE_STANDARD.equals(mode) ? HOME_MODE_STANDARD : HOME_MODE_DRAWER;
        prefs.edit().putString(KEY_HOME_LAYOUT_MODE, normalized).apply();
    }

    public float getDrawerBlurRadius() {
        return prefs.getFloat(KEY_DRAWER_BLUR_RADIUS, 24f);
    }

    public void setDrawerBlurRadius(float radiusPx) {
        float clamped = Math.max(0f, Math.min(32f, radiusPx));
        prefs.edit().putFloat(KEY_DRAWER_BLUR_RADIUS, clamped).apply();
    }

    public float getDrawerOpacity() {
        return prefs.getFloat(KEY_DRAWER_OPACITY, 0.90f);
    }

    public void setDrawerOpacity(float opacity) {
        float clamped = Math.max(0.75f, Math.min(0.98f, opacity));
        prefs.edit().putFloat(KEY_DRAWER_OPACITY, clamped).apply();
    }

    @NonNull
    public String getAnimationSpeed() {
        String defaultSpeed = isLowRamDevice() ? SPEED_SNAPPY : SPEED_STANDARD;
        return prefs.getString(KEY_ANIMATION_SPEED, defaultSpeed);
    }

    private boolean isLowRamDevice() {
        return lowRamDevice;
    }

    public void setAnimationSpeed(@NonNull String speed) {
        prefs.edit().putString(KEY_ANIMATION_SPEED, speed).apply();
    }

    public float getAnimationSpeedMultiplier() {
        String speed = getAnimationSpeed();
        if (SPEED_SNAPPY.equals(speed)) {
            return 0.7f;
        }
        if (SPEED_REDUCED.equals(speed)) {
            return 0.0f;
        }
        return 1.0f;
    }

    // --- Ordered Dock & Home Tile Lists ---

    @NonNull
    public List<String> getDockPackages() {
        return parseCsv(prefs.getString(KEY_DOCK_PACKAGES, ""));
    }

    public void setDockPackages(@NonNull List<String> packages) {
        List<String> trimmed = new ArrayList<>();
        for (String pkg : packages) {
            if (!TextUtils.isEmpty(pkg) && !trimmed.contains(pkg)) {
                trimmed.add(pkg);
                if (trimmed.size() >= MAX_DOCK_SLOTS) {
                    break;
                }
            }
        }
        prefs.edit().putString(KEY_DOCK_PACKAGES, TextUtils.join(",", trimmed)).apply();
    }

    public boolean isInDock(@NonNull String packageName) {
        return getDockPackages().contains(packageName);
    }

    public boolean addDockPackage(@NonNull String packageName) {
        List<String> current = getDockPackages();
        if (current.contains(packageName)) {
            return true;
        }
        if (current.size() >= MAX_DOCK_SLOTS) {
            return false;
        }
        current.add(packageName);
        setDockPackages(current);
        return true;
    }

    public void removeDockPackage(@NonNull String packageName) {
        List<String> current = getDockPackages();
        if (current.remove(packageName)) {
            setDockPackages(current);
        }
    }

    @NonNull
    public List<String> getHomeTilePackages() {
        return parseCsv(prefs.getString(KEY_HOME_TILE_PACKAGES, ""));
    }

    public void setHomeTilePackages(@NonNull List<String> packages) {
        Set<String> ordered = new LinkedHashSet<>();
        for (String pkg : packages) {
            if (!TextUtils.isEmpty(pkg)) {
                ordered.add(pkg);
            }
        }
        prefs.edit()
                .putString(KEY_HOME_TILE_PACKAGES, TextUtils.join(",", ordered))
                .putStringSet(AppConfig.KEY_HOME_TILE_PACKAGES, new HashSet<>(ordered))
                .apply();
    }

    @NonNull
    public List<List<String>> getHomePagesLayout() {
        String raw = prefs.getString(KEY_HOME_PAGES_LAYOUT, null);
        if (raw != null) {
            return HomePagesLayoutHelper.decode(raw);
        }
        List<List<String>> migrated = new ArrayList<>();
        migrated.add(new ArrayList<>(getHomeTilePackages()));
        return migrated;
    }

    public void setHomePagesLayout(@NonNull List<List<String>> pages) {
        String encoded = HomePagesLayoutHelper.encode(pages);
        List<String> flat = HomePagesLayoutHelper.flatten(pages);
        prefs.edit()
                .putString(KEY_HOME_PAGES_LAYOUT, encoded)
                .putString(KEY_HOME_TILE_PACKAGES, TextUtils.join(",", flat))
                .putStringSet(AppConfig.KEY_HOME_TILE_PACKAGES, new HashSet<>(flat))
                .apply();
    }

    public boolean isPinnedToHome(@NonNull String packageName) {
        return getHomeTilePackages().contains(packageName);
    }

    public void addHomeTilePackage(@NonNull String packageName) {
        List<String> current = getHomeTilePackages();
        if (!current.contains(packageName)) {
            current.add(packageName);
            setHomeTilePackages(current);
        }
    }

    public void removeHomeTilePackage(@NonNull String packageName) {
        List<String> current = getHomeTilePackages();
        if (current.remove(packageName)) {
            setHomeTilePackages(current);
        }
    }

    // --- Shift Note ---

    @NonNull
    public String getShiftNote() {
        return prefs.getString(KEY_SHIFT_NOTE, "");
    }

    public void setShiftNote(@NonNull String note) {
        prefs.edit().putString(KEY_SHIFT_NOTE, note).apply();
    }

    @NonNull
    private static List<String> parseCsv(String raw) {
        if (TextUtils.isEmpty(raw)) {
            return new ArrayList<>();
        }
        String[] parts = raw.split(",");
        List<String> result = new ArrayList<>();
        for (String part : parts) {
            String trimmed = part != null ? part.trim() : "";
            if (!trimmed.isEmpty() && !result.contains(trimmed)) {
                result.add(trimmed);
            }
        }
        return result;
    }
}
