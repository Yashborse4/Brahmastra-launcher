package com.example.brahmastra.utils;

import android.app.ActivityManager;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.LruCache;

/**
 * Thread-safe in-memory LRU cache for application icons to avoid repeated
 * PackageManager Binder/disk lookups during scrolling and drawer animations.
 */
public final class IconCache {

    private static final int DEFAULT_MAX_CACHE_KB = 16 * 1024; // 16 MB cap
    private static final int LOW_RAM_MAX_CACHE_KB = 6 * 1024;  // 6 MB cap on low-RAM devices
    private static volatile int currentMaxKb = DEFAULT_MAX_CACHE_KB;
    private static final LruCache<String, Drawable> CACHE = new LruCache<String, Drawable>(DEFAULT_MAX_CACHE_KB) {
        @Override
        protected int sizeOf(String key, Drawable value) {
            if (value instanceof BitmapDrawable) {
                Bitmap bmp = ((BitmapDrawable) value).getBitmap();
                if (bmp != null && !bmp.isRecycled()) {
                    return Math.max(1, bmp.getAllocationByteCount() / 1024);
                }
            }
            return 16; // nominal estimate for AdaptiveIconDrawable / VectorDrawable
        }
    };

    private IconCache() {
    }

    public static Drawable get(String packageName) {
        if (packageName == null) {
            return null;
        }
        return CACHE.get(packageName);
    }

    public static void put(String packageName, Drawable icon) {
        if (packageName != null && icon != null) {
            CACHE.put(packageName, icon);
        }
    }

    public static Drawable getOrLoad(PackageManager pm, String packageName) {
        if (packageName == null || pm == null) {
            return null;
        }
        Drawable cached = CACHE.get(packageName);
        if (cached != null) {
            return cached;
        }
        try {
            Drawable loaded = pm.getApplicationIcon(packageName);
            if (loaded != null) {
                CACHE.put(packageName, loaded);
            }
            return loaded;
        } catch (PackageManager.NameNotFoundException ignored) {
            return null;
        }
    }

    public static void invalidate(String packageName) {
        if (packageName != null) {
            CACHE.remove(packageName);
        }
    }

    public static void removeIcon(String packageName) {
        invalidate(packageName);
    }

    /**
     * Scales the icon cache budget based on whether the device reports low RAM.
     */
    public static void configureForDevice(Context context) {
        if (context == null) {
            return;
        }
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            int targetKb = (am != null && am.isLowRamDevice())
                    ? LOW_RAM_MAX_CACHE_KB
                    : DEFAULT_MAX_CACHE_KB;
            if (targetKb != currentMaxKb) {
                currentMaxKb = targetKb;
                CACHE.resize(targetKb);
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Responds to Android memory trim signals to free cached icons under pressure.
     */
    public static void trimMemory(int level) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
                || level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
                || level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE) {
            CACHE.evictAll();
        } else if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
                || level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            CACHE.trimToSize(Math.max(1, currentMaxKb / 2));
        }
    }

    public static void clear() {
        CACHE.evictAll();
    }
}
