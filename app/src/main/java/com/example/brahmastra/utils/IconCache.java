package com.example.brahmastra.utils;

import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.util.LruCache;

/**
 * Thread-safe in-memory LRU cache for application icons to avoid repeated
 * PackageManager Binder/disk lookups during scrolling and drawer animations.
 */
public final class IconCache {

    private static final int MAX_CACHED_ICONS = 128;
    private static final LruCache<String, Drawable> CACHE = new LruCache<>(MAX_CACHED_ICONS);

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

    public static void clear() {
        CACHE.evictAll();
    }
}
