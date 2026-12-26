package com.example.brahmastra.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.palette.graphics.Palette;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Off-main-thread 4-seed wallpaper color extraction engine with hue diversity filtering,
 * monochrome synthesis fallback, and LruCache keyed by preset ID or file metadata.
 */
public final class MonetColorExtractor {

    public static final int SEED_COUNT = 4;
    public static final String[] DEFAULT_LABELS = {"Vibrant", "Dominant", "Muted", "Accent"};

    private static final int THUMB_SIZE_PX = 112;
    private static final int MAX_PALETTE_COLORS = 16;
    private static final int CACHE_CAPACITY = 24;
    private static final double LIGHT_LUMINANCE_THRESHOLD = 0.62;
    private static final float MIN_HUE_DISTANCE_DEG = 28f;
    private static final float MIN_LOW_CHROMA_LIGHTNESS_DELTA = 0.22f;

    public static final class ExtractionResult {
        @NonNull
        public final String cacheKey;
        @NonNull
        public final int[] seeds;
        @NonNull
        public final String[] labels;
        public final boolean isLightWallpaper;
        public final double averageTopLuminance;

        public ExtractionResult(@NonNull String cacheKey,
                                @NonNull int[] seeds,
                                @NonNull String[] labels,
                                boolean isLightWallpaper,
                                double averageTopLuminance) {
            this.cacheKey = cacheKey;
            this.seeds = ensureFourSeeds(seeds, LauncherPreferences.DEFAULT_SEED_COLOR);
            this.labels = labels.length == SEED_COUNT ? labels : DEFAULT_LABELS.clone();
            this.isLightWallpaper = isLightWallpaper;
            this.averageTopLuminance = averageTopLuminance;
        }
    }

    public interface Callback {
        void onExtracted(@NonNull ExtractionResult result);
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "monet-extractor");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    private static volatile Handler mainHandler;
    private static volatile LruCache<String, ExtractionResult> cache;

    private static Handler getMainHandler() {
        if (mainHandler == null) {
            synchronized (MonetColorExtractor.class) {
                if (mainHandler == null) {
                    mainHandler = new Handler(Looper.getMainLooper());
                }
            }
        }
        return mainHandler;
    }

    private static LruCache<String, ExtractionResult> getCache() {
        if (cache == null) {
            synchronized (MonetColorExtractor.class) {
                if (cache == null) {
                    cache = new LruCache<>(CACHE_CAPACITY);
                }
            }
        }
        return cache;
    }

    private MonetColorExtractor() {
    }

    @NonNull
    public static String buildPresetCacheKey(@NonNull String resName) {
        return "preset:" + resName;
    }

    @NonNull
    public static String buildFileCacheKey(@NonNull String absPath) {
        File file = new File(absPath);
        if (file.exists()) {
            return "file:" + absPath + ":" + file.lastModified() + ":" + file.length();
        }
        return "file:" + absPath + ":0:0";
    }

    @Nullable
    public static ExtractionResult getCached(@NonNull String cacheKey) {
        synchronized (MonetColorExtractor.class) {
            return getCache().get(cacheKey);
        }
    }

    public static void clearCache() {
        synchronized (MonetColorExtractor.class) {
            if (cache != null) {
                cache.evictAll();
            }
        }
    }

    /**
     * Async extraction from a preset wallpaper (uses curated seeds immediately when available).
     */
    public static void extractFromPresetAsync(@NonNull Context context,
                                              @NonNull WallpaperPresetRegistry.PresetWallpaper preset,
                                              @Nullable Callback callback) {
        final String cacheKey = buildPresetCacheKey(preset.resName);
        ExtractionResult cached = getCached(cacheKey);
        if (cached != null) {
            dispatchResult(cached, callback);
            return;
        }

        if (preset.candidateSeeds != null && preset.candidateSeeds.length >= SEED_COUNT) {
            ExtractionResult curated = new ExtractionResult(
                    cacheKey,
                    preset.candidateSeeds.clone(),
                    DEFAULT_LABELS.clone(),
                    preset.isLight,
                    preset.isLight ? 0.72 : 0.25
            );
            putCached(curated);
            dispatchResult(curated, callback);
            return;
        }

        final Context appContext = context.getApplicationContext();
        EXECUTOR.execute(() -> {
            try {
                Drawable drawable = ContextCompat.getDrawable(appContext, preset.drawableRes);
                if (drawable == null) {
                    ExtractionResult fallback = buildFallbackResult(cacheKey, preset.seedColor, preset.isLight);
                    putCached(fallback);
                    dispatchResult(fallback, callback);
                    return;
                }
                Bitmap thumb = Bitmap.createBitmap(THUMB_SIZE_PX, THUMB_SIZE_PX, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(thumb);
                drawable.setBounds(0, 0, THUMB_SIZE_PX, THUMB_SIZE_PX);
                drawable.draw(canvas);
                ExtractionResult result = extractFromBitmapSync(cacheKey, thumb);
                if (!thumb.isRecycled()) {
                    thumb.recycle();
                }
                dispatchResult(result, callback);
            } catch (Throwable ignored) {
                ExtractionResult fallback = buildFallbackResult(cacheKey, preset.seedColor, preset.isLight);
                putCached(fallback);
                dispatchResult(fallback, callback);
            }
        });
    }

    /**
     * Async extraction from a local image file (MediaStore copy or Downloads wallpaper).
     */
    public static void extractFromFileAsync(@NonNull Context context,
                                            @NonNull String absolutePath,
                                            @Nullable Callback callback) {
        final String cacheKey = buildFileCacheKey(absolutePath);
        ExtractionResult cached = getCached(cacheKey);
        if (cached != null) {
            dispatchResult(cached, callback);
            return;
        }

        EXECUTOR.execute(() -> {
            Bitmap decoded = decodeDownsampledBitmap(absolutePath, THUMB_SIZE_PX * 2);
            if (decoded == null) {
                ExtractionResult fallback = buildFallbackResult(
                        cacheKey, LauncherPreferences.DEFAULT_SEED_COLOR, false);
                dispatchResult(fallback, callback);
                return;
            }
            ExtractionResult result = extractFromBitmapSync(cacheKey, decoded);
            if (!decoded.isRecycled()) {
                decoded.recycle();
            }
            dispatchResult(result, callback);
        });
    }

    /**
     * Async extraction from an in-memory Bitmap (scaled safely off the main thread).
     */
    public static void extractFromBitmapAsync(@NonNull Context context,
                                              @NonNull String cacheKey,
                                              @Nullable Bitmap bitmap,
                                              @Nullable Callback callback) {
        ExtractionResult cached = getCached(cacheKey);
        if (cached != null) {
            dispatchResult(cached, callback);
            return;
        }
        if (bitmap == null || bitmap.isRecycled()) {
            ExtractionResult fallback = buildFallbackResult(
                    cacheKey, LauncherPreferences.DEFAULT_SEED_COLOR, false);
            dispatchResult(fallback, callback);
            return;
        }
        EXECUTOR.execute(() -> {
            ExtractionResult result = extractFromBitmapSync(cacheKey, bitmap);
            dispatchResult(result, callback);
        });
    }

    /**
     * Synchronous extraction on a worker thread (used by GalleryPickerBottomSheet).
     */
    @NonNull
    public static ExtractionResult extractFromBitmapSync(@NonNull String cacheKey,
                                                         @NonNull Bitmap source) {
        ExtractionResult cached = getCached(cacheKey);
        if (cached != null) {
            return cached;
        }

        if (source.isRecycled() || source.getWidth() <= 0 || source.getHeight() <= 0) {
            return buildFallbackResult(cacheKey, LauncherPreferences.DEFAULT_SEED_COLOR, false);
        }

        Bitmap thumb = source;
        boolean createdScaled = false;
        if (source.getWidth() != THUMB_SIZE_PX || source.getHeight() != THUMB_SIZE_PX) {
            thumb = Bitmap.createScaledBitmap(source, THUMB_SIZE_PX, THUMB_SIZE_PX, true);
            createdScaled = (thumb != source);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && thumb.getConfig() == Bitmap.Config.HARDWARE) {
            Bitmap softwareThumb = thumb.copy(Bitmap.Config.ARGB_8888, false);
            if (createdScaled && !thumb.isRecycled()) {
                thumb.recycle();
            }
            if (softwareThumb == null) {
                return buildFallbackResult(cacheKey, LauncherPreferences.DEFAULT_SEED_COLOR, false);
            }
            thumb = softwareThumb;
            createdScaled = true;
        }

        double avgTopLum = computeAverageTopLuminance(thumb);
        boolean isLight = avgTopLum > LIGHT_LUMINANCE_THRESHOLD;

        Palette palette = Palette.from(thumb)
                .maximumColorCount(MAX_PALETTE_COLORS)
                .clearFilters()
                .generate();

        int fallbackSeed = palette.getDominantColor(LauncherPreferences.DEFAULT_SEED_COLOR);
        int[] seeds = selectFourDistinctSeeds(palette, fallbackSeed);

        if (createdScaled && !thumb.isRecycled()) {
            thumb.recycle();
        }

        ExtractionResult result = new ExtractionResult(
                cacheKey, seeds, DEFAULT_LABELS.clone(), isLight, avgTopLum);
        putCached(result);
        return result;
    }

    /**
     * Persists extracted seeds + primary seed + luminance to LauncherPreferences.
     */
    public static void persistResult(@NonNull Context context, @NonNull ExtractionResult result) {
        LauncherPreferences prefs = LauncherPreferences.getInstance(context);
        prefs.setExtractedSeeds(result.seeds);
        prefs.setWallpaperLight(result.isLightWallpaper);
    }

    /**
     * Pure-Java hue-diverse 4-seed selector exposed publicly for unit tests.
     */
    @NonNull
    public static int[] selectFourDistinctSeeds(@NonNull Palette palette, int fallbackSeed) {
        List<int[]> weightedCandidates = new ArrayList<>(); // {argb, weight}
        int vibrant = palette.getVibrantColor(0);
        int dominant = palette.getDominantColor(0);
        int muted = palette.getMutedColor(0);

        addSwatchCandidate(weightedCandidates, palette.getVibrantSwatch(), 4);
        addSwatchCandidate(weightedCandidates, palette.getDominantSwatch(), 3);
        addSwatchCandidate(weightedCandidates, palette.getMutedSwatch(), 3);
        addSwatchCandidate(weightedCandidates, palette.getDarkVibrantSwatch(), 2);
        addSwatchCandidate(weightedCandidates, palette.getLightVibrantSwatch(), 2);
        addSwatchCandidate(weightedCandidates, palette.getDarkMutedSwatch(), 1);
        addSwatchCandidate(weightedCandidates, palette.getLightMutedSwatch(), 1);

        List<Palette.Swatch> all = new ArrayList<>(palette.getSwatches());
        Collections.sort(all, new Comparator<Palette.Swatch>() {
            @Override
            public int compare(Palette.Swatch a, Palette.Swatch b) {
                return Integer.compare(scoreSwatch(b), scoreSwatch(a));
            }
        });
        for (Palette.Swatch sw : all) {
            addSwatchCandidate(weightedCandidates, sw, 1);
        }

        int[] rawColors = new int[weightedCandidates.size()];
        for (int i = 0; i < weightedCandidates.size(); i++) {
            rawColors[i] = weightedCandidates.get(i)[0];
        }

        return selectFourDistinctFromColors(
                rawColors,
                vibrant != 0 ? (0xFF000000 | vibrant) : 0,
                dominant != 0 ? (0xFF000000 | dominant) : 0,
                muted != 0 ? (0xFF000000 | muted) : 0,
                0xFF000000 | fallbackSeed
        );
    }

    /**
     * Pure-Java helper taking raw ARGB colors (no Android runtime dependency, unit-testable).
     */
    @NonNull
    public static int[] selectFourDistinctFromColors(@NonNull int[] candidates,
                                                       int preferredVibrant,
                                                       int preferredDominant,
                                                       int preferredMuted,
                                                       int fallbackSeed) {
        final int safeFallback = 0xFF000000 | fallbackSeed;
        List<Integer> usable = new ArrayList<>();
        List<Integer> backup = new ArrayList<>();
        float[] hsl = new float[3];

        for (int raw : candidates) {
            int argb = 0xFF000000 | raw;
            if (!backup.contains(argb)) {
                backup.add(argb);
            }
            MonetColorScheme.colorToHsl(argb, hsl);
            if (hsl[2] >= 0.12f && hsl[2] <= 0.92f && !usable.contains(argb)) {
                usable.add(argb);
            }
        }

        List<Integer> pool = usable.size() >= SEED_COUNT ? usable : backup;
        int[] selected = new int[SEED_COUNT];
        int count = 0;

        // Slot 0: Best vibrant (or first chromatic usable)
        int slot0 = pickDistinct(pool, selected, count, preferredVibrant);
        if (slot0 == 0) {
            slot0 = !pool.isEmpty() ? pool.get(0) : safeFallback;
        }
        selected[count++] = slot0;

        // Slot 1: Best dominant distinct from slot 0
        int slot1 = pickDistinct(pool, selected, count, preferredDominant);
        if (slot1 != 0) {
            selected[count++] = slot1;
        }

        // Slot 2: Best muted distinct from slots 0..1
        int slot2 = pickDistinct(pool, selected, count, preferredMuted);
        if (slot2 != 0) {
            selected[count++] = slot2;
        }

        // Fill remaining distinct slots greedily from pool
        for (int candidate : pool) {
            if (count >= SEED_COUNT) {
                break;
            }
            if (isDistinctFromAll(candidate, selected, count)) {
                selected[count++] = candidate;
            }
        }

        // Synthesize remaining slots for monochrome or solid-color wallpapers
        if (count < SEED_COUNT) {
            float[] baseHsl = new float[3];
            MonetColorScheme.colorToHsl(selected[0], baseHsl);
            boolean isGrayscale = baseHsl[1] < 0.15f;
            float[] hueOffsets = {42f, 90f, 150f, 210f, 255f, 305f};
            float[] lightOffsets = {0.18f, -0.18f, 0.34f, -0.34f, 0.26f, -0.26f};
            int synthIdx = 0;
            while (count < SEED_COUNT && synthIdx < hueOffsets.length) {
                int synthetic;
                if (isGrayscale) {
                    float targetL = Math.max(0.22f, Math.min(0.78f, baseHsl[2] + lightOffsets[synthIdx]));
                    if (Math.abs(targetL - baseHsl[2]) < 0.14f) {
                        targetL = baseHsl[2] > 0.5f ? 0.32f + (synthIdx % 3) * 0.12f : 0.68f - (synthIdx % 3) * 0.12f;
                    }
                    synthetic = MonetColorScheme.hslToColor(0f, baseHsl[1] * 0.5f, targetL);
                } else {
                    float targetHue = (baseHsl[0] + hueOffsets[synthIdx]) % 360f;
                    float targetSat = synthIdx >= 4 ? Math.max(0.20f, baseHsl[1] * 0.55f) : baseHsl[1];
                    float targetLit = Math.max(0.28f, Math.min(0.68f, baseHsl[2]));
                    synthetic = MonetColorScheme.hslToColor(targetHue, targetSat, targetLit);
                }
                if (isGrayscale || isDistinctFromAll(synthetic, selected, count)) {
                    selected[count++] = synthetic;
                }
                synthIdx++;
            }
            // Final safety fill if all candidate offsets collided
            float extraHue = 30f;
            while (count < SEED_COUNT) {
                selected[count++] = MonetColorScheme.hslToColor(
                        (baseHsl[0] + extraHue) % 360f,
                        isGrayscale ? 0f : Math.max(0.25f, baseHsl[1]),
                        Math.max(0.28f, Math.min(0.68f, baseHsl[2] + (count * 0.08f))));
                extraHue += 45f;
            }
        }

        return ensureFourSeeds(selected, safeFallback);
    }

    private static int pickDistinct(@NonNull List<Integer> pool,
                                    @NonNull int[] chosen,
                                    int chosenCount,
                                    int preferred) {
        if (preferred != 0 && isDistinctFromAll(preferred, chosen, chosenCount)) {
            return 0xFF000000 | preferred;
        }
        for (int candidate : pool) {
            if (isDistinctFromAll(candidate, chosen, chosenCount)) {
                return candidate;
            }
        }
        return 0;
    }

    private static boolean isDistinctFromAll(int candidate, @NonNull int[] chosen, int chosenCount) {
        if (chosenCount == 0) {
            return true;
        }
        float[] cHsl = new float[3];
        float[] eHsl = new float[3];
        MonetColorScheme.colorToHsl(candidate, cHsl);
        for (int i = 0; i < chosenCount; i++) {
            MonetColorScheme.colorToHsl(chosen[i], eHsl);
            if (cHsl[1] < 0.15f && eHsl[1] < 0.15f) {
                if (Math.abs(cHsl[2] - eHsl[2]) < MIN_LOW_CHROMA_LIGHTNESS_DELTA) {
                    return false;
                }
            } else {
                float diff = Math.abs(cHsl[0] - eHsl[0]);
                float circularDist = Math.min(diff, 360f - diff);
                if (circularDist < MIN_HUE_DISTANCE_DEG) {
                    return false;
                }
            }
        }
        return true;
    }

    private static void addSwatchCandidate(@NonNull List<int[]> list,
                                           @Nullable Palette.Swatch swatch,
                                           int weight) {
        if (swatch == null) {
            return;
        }
        list.add(new int[]{0xFF000000 | swatch.getRgb(), weight});
    }

    private static int scoreSwatch(@NonNull Palette.Swatch swatch) {
        float[] hsl = swatch.getHsl();
        float chromaWeight = 0.5f + hsl[1] * 1.5f;
        return Math.round(swatch.getPopulation() * chromaWeight);
    }

    private static double computeAverageTopLuminance(@NonNull Bitmap thumb) {
        int w = thumb.getWidth();
        int h = Math.max(1, thumb.getHeight() / 2);
        double totalLum = 0.0;
        int count = 0;
        for (int y = 0; y < h; y += 4) {
            for (int x = 0; x < w; x += 4) {
                int pixel = thumb.getPixel(x, y);
                totalLum += MonetColorScheme.calculateLuminance(pixel);
                count++;
            }
        }
        return count > 0 ? totalLum / count : 0.0;
    }

    @Nullable
    private static Bitmap decodeDownsampledBitmap(@NonNull String path, int targetSize) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null;
            }
            int sampleSize = 1;
            int halfW = bounds.outWidth / 2;
            int halfH = bounds.outHeight / 2;
            while ((halfW / sampleSize) >= targetSize && (halfH / sampleSize) >= targetSize) {
                sampleSize *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sampleSize;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(path, opts);
        } catch (Throwable ignored) {
            return null;
        }
    }

    @NonNull
    private static ExtractionResult buildFallbackResult(@NonNull String cacheKey,
                                                        int baseSeed,
                                                        boolean isLight) {
        int[] seeds = selectFourDistinctFromColors(
                new int[]{baseSeed}, baseSeed, 0, 0, baseSeed);
        return new ExtractionResult(cacheKey, seeds, DEFAULT_LABELS.clone(), isLight, isLight ? 0.72 : 0.25);
    }

    @NonNull
    private static int[] ensureFourSeeds(@NonNull int[] seeds, int fallbackSeed) {
        int[] out = new int[SEED_COUNT];
        for (int i = 0; i < SEED_COUNT; i++) {
            out[i] = 0xFF000000 | (i < seeds.length ? seeds[i] : fallbackSeed);
        }
        return out;
    }

    private static void putCached(@NonNull ExtractionResult result) {
        synchronized (MonetColorExtractor.class) {
            getCache().put(result.cacheKey, result);
        }
    }

    private static void dispatchResult(@NonNull ExtractionResult result, @Nullable Callback callback) {
        if (callback != null) {
            getMainHandler().post(() -> callback.onExtracted(result));
        }
    }
}
