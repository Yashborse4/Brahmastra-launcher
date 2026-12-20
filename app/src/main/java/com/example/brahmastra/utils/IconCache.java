package com.example.brahmastra.utils;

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

    private static final int MAX_CACHE_KB = 16 * 1024; // 16 MB cap
    private static final LruCache<String, Drawable> CACHE = new LruCache<String, Drawable>(MAX_CACHE_KB) {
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

    public static void clear() {
        CACHE.evictAll();
    }
}
