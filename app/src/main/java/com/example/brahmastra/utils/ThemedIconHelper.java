package com.example.brahmastra.utils;

import android.app.ActivityManager;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.LruCache;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Generates Material You monochrome/themed app icons without mutating raw cached icons.
 */
public final class ThemedIconHelper {

    private static final int ICON_RENDER_PX = 128;
    private static final int DEFAULT_MAX_THEMED_CACHE_KB = 16 * 1024; // 16 MB cap
    private static final int LOW_RAM_MAX_THEMED_CACHE_KB = 6 * 1024;  // 6 MB cap on low-RAM devices
    private static volatile int currentMaxKb = DEFAULT_MAX_THEMED_CACHE_KB;
    private static final LruCache<String, Drawable> THEMED_CACHE = new LruCache<String, Drawable>(DEFAULT_MAX_THEMED_CACHE_KB) {
        @Override
        protected int sizeOf(String key, Drawable value) {
            if (value instanceof BitmapDrawable) {
                Bitmap bmp = ((BitmapDrawable) value).getBitmap();
                if (bmp != null && !bmp.isRecycled()) {
                    return Math.max(1, bmp.getAllocationByteCount() / 1024);
                }
            }
            return 64;
        }
    };

    private static volatile Boolean cachedThemedEnabled;
    private static volatile MonetColorScheme cachedScheme;
    private static volatile String cachedShapeId;

    private ThemedIconHelper() {
    }

    public static void configureForDevice(@NonNull Context context) {
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            int targetKb = (am != null && am.isLowRamDevice())
                    ? LOW_RAM_MAX_THEMED_CACHE_KB
                    : DEFAULT_MAX_THEMED_CACHE_KB;
            if (targetKb != currentMaxKb) {
                currentMaxKb = targetKb;
                THEMED_CACHE.resize(targetKb);
            }
        } catch (Exception ignored) {
        }
    }

    public static void trimMemory(int level) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
                || level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
                || level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE) {
            THEMED_CACHE.evictAll();
        } else if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
                || level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            THEMED_CACHE.trimToSize(Math.max(1, currentMaxKb / 2));
        }
    }

    public static void clearCache() {
        THEMED_CACHE.evictAll();
        cachedThemedEnabled = null;
        cachedScheme = null;
        cachedShapeId = null;
    }

    @Nullable
    public static Drawable getThemedOrStandardIcon(@NonNull Context context,
                                                   @NonNull String packageName,
                                                   @Nullable Drawable rawIcon) {
        if (rawIcon == null) {
            return null;
        }
        Boolean enabled = cachedThemedEnabled;
        if (enabled == null) {
            LauncherPreferences prefs = LauncherPreferences.getInstance(context);
            enabled = prefs.isThemedIconsEnabled();
            cachedThemedEnabled = enabled;
        }
        if (!enabled) {
            return rawIcon;
        }

        MonetColorScheme scheme = cachedScheme;
        String shapeId = cachedShapeId;
        if (scheme == null || shapeId == null) {
            LauncherPreferences prefs = LauncherPreferences.getInstance(context);
            scheme = MonetColorScheme.fromPreferences(context);
            shapeId = prefs.getIconShape();
            cachedScheme = scheme;
            cachedShapeId = shapeId;
        }
        int containerColor = scheme.primaryContainer;
        int glyphColor = scheme.onPrimaryContainer;

        String cacheKey = packageName + "|" + shapeId + "|" + scheme.cacheKey();
        Drawable cached = THEMED_CACHE.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        Drawable generated = createThemedDrawable(context, rawIcon, shapeId, containerColor, glyphColor);
        THEMED_CACHE.put(cacheKey, generated);
        Drawable.ConstantState cs = generated.getConstantState();
        return cs != null ? cs.newDrawable(context.getResources()).mutate() : generated;
    }

    /**
     * Pre-warms the themed icon cache on a background thread when themed icons are enabled.
     */
    public static void prewarmIcon(@NonNull Context context,
                                   @NonNull String packageName,
                                   @Nullable Drawable rawIcon) {
        if (rawIcon == null) {
            return;
        }
        LauncherPreferences prefs = LauncherPreferences.getInstance(context);
        if (!prefs.isThemedIconsEnabled()) {
            return;
        }
        MonetColorScheme scheme = MonetColorScheme.fromPreferences(context);
        int containerColor = scheme.primaryContainer;
        int glyphColor = scheme.onPrimaryContainer;
        String shapeId = prefs.getIconShape();
        String cacheKey = packageName + "|" + shapeId + "|" + scheme.cacheKey();
        if (THEMED_CACHE.get(cacheKey) == null) {
            THEMED_CACHE.put(cacheKey, createThemedDrawable(context, rawIcon, shapeId, containerColor, glyphColor));
        }
    }

    @NonNull
    private static Drawable createThemedDrawable(@NonNull Context context,
                                                 @NonNull Drawable rawIcon,
                                                 @NonNull String shapeId,
                                                 int containerColor,
                                                 int glyphColor) {
        Bitmap output = Bitmap.createBitmap(ICON_RENDER_PX, ICON_RENDER_PX, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);

        // Clip and fill shaped Material You container background
        Path clipPath = IconShapeHelper.buildShapePath(shapeId, ICON_RENDER_PX, ICON_RENDER_PX);
        canvas.save();
        canvas.clipPath(clipPath);
        canvas.drawColor(containerColor);

        int inset = Math.round(ICON_RENDER_PX * 0.20f);
        int left = inset;
        int top = inset;
        int right = ICON_RENDER_PX - inset;
        int bottom = ICON_RENDER_PX - inset;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && rawIcon instanceof AdaptiveIconDrawable) {
            AdaptiveIconDrawable adaptive = (AdaptiveIconDrawable) rawIcon;
            Drawable monochrome = adaptive.getMonochrome();
            if (monochrome != null && monochrome.getConstantState() != null) {
                Drawable monoCopy = monochrome.getConstantState().newDrawable(context.getResources()).mutate();
                monoCopy.setColorFilter(new PorterDuffColorFilter(glyphColor, PorterDuff.Mode.SRC_IN));
                // Adaptive monochrome layers carry internal 1/6 inset padding; expand slightly to fill cleanly
                int adaptiveInset = Math.round(ICON_RENDER_PX * 0.04f);
                monoCopy.setBounds(adaptiveInset, adaptiveInset,
                        ICON_RENDER_PX - adaptiveInset, ICON_RENDER_PX - adaptiveInset);
                monoCopy.draw(canvas);
                canvas.restore();
                return new BitmapDrawable(context.getResources(), output);
            }
        }

        // Fallback for API 29-32 or icons without <monochrome> layer
        Drawable glyphSource = rawIcon;
        if (rawIcon instanceof AdaptiveIconDrawable) {
            Drawable fg = ((AdaptiveIconDrawable) rawIcon).getForeground();
            if (fg != null) {
                glyphSource = fg;
                left = Math.round(ICON_RENDER_PX * 0.06f);
                top = Math.round(ICON_RENDER_PX * 0.06f);
                right = ICON_RENDER_PX - left;
                bottom = ICON_RENDER_PX - top;
            }
        }

        Drawable copy = glyphSource.getConstantState() != null
                ? glyphSource.getConstantState().newDrawable(context.getResources()).mutate()
                : glyphSource.mutate();

        // Render source to temporary bitmap, then apply luminance-preserving monochrome tint
        Bitmap temp = Bitmap.createBitmap(ICON_RENDER_PX, ICON_RENDER_PX, Bitmap.Config.ARGB_8888);
        Canvas tempCanvas = new Canvas(temp);
        copy.setBounds(left, top, right, bottom);
        copy.draw(tempCanvas);

        Paint monoPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (hasTransparency(temp)) {
            monoPaint.setColorFilter(new PorterDuffColorFilter(glyphColor, PorterDuff.Mode.SRC_IN));
        } else {
            // Non-adaptive opaque icon: grayscale + gentle tint blend so internal artwork stays legible
            ColorMatrix gray = new ColorMatrix();
            gray.setSaturation(0f);
            float r = Color.red(glyphColor) / 255f;
            float g = Color.green(glyphColor) / 255f;
            float b = Color.blue(glyphColor) / 255f;
            ColorMatrix tint = new ColorMatrix(new float[]{
                    r, 0, 0, 0, 0,
                    0, g, 0, 0, 0,
                    0, 0, b, 0, 0,
                    0, 0, 0, 1, 0
            });
            gray.postConcat(tint);
            monoPaint.setColorFilter(new ColorMatrixColorFilter(gray));
        }
        canvas.drawBitmap(temp, 0f, 0f, monoPaint);
        temp.recycle();

        canvas.restore();
        return new BitmapDrawable(context.getResources(), output);
    }

    private static boolean hasTransparency(@NonNull Bitmap bmp) {
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        int transparentCount = 0;
        int totalSamples = 0;
        for (int y = h / 4; y < (h * 3) / 4; y += 8) {
            for (int x = w / 4; x < (w * 3) / 4; x += 8) {
                totalSamples++;
                if (Color.alpha(bmp.getPixel(x, y)) < 200) {
                    transparentCount++;
                }
            }
        }
        return totalSamples > 0 && transparentCount > totalSamples / 6;
    }
}
