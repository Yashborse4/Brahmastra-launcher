package com.example.brahmastra.utils;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Environment;
import android.util.Log;
import androidx.core.app.ActivityCompat;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

/**
 * WallpaperManager - Handles wallpaper loading, customization, and animations
 * Features:
 * - Load wallpapers from internal storage (Downloads/Wallpaper.jpg/png)
 * - Smooth fade-in and slide animations
 * - Automatic wallpaper detection and loading
 * - Fallback to default backgrounds
 * - Memory-efficient bitmap handling
 */
public class WallpaperManager {
    
    private static final String TAG = "WallpaperManager";
    private static final String PREFS_NAME = "WallpaperPrefs";
    private static final String KEY_LAST_WALLPAPER_PATH = "last_wallpaper_path";
    private static final String KEY_WALLPAPER_TIMESTAMP = "wallpaper_timestamp";
    
    // Wallpaper file locations
    private static final String WALLPAPER_DIR = "Download";
    private static final String[] WALLPAPER_FILENAMES = {
        "wallpaper.jpg",
        "wallpaper.png",
        "wallpaper.jpeg",
        "wallpaper.webp",
        "wallpaper.bmp",
        "Wallpaper.jpg",
        "Wallpaper.png",
        "Wallpaper.jpeg",
        "Wallpaper.webp",
        "Wallpaper.bmp",
        "WALLPAPER.JPG",
        "WALLPAPER.PNG",
        "WALLPAPER.JPEG",
        "WALLPAPER.WEBP",
        "WALLPAPER.BMP"
    };
    
    // Animation constants
    private static final int FADE_DURATION = 280;
    private static final int SLIDE_DURATION = 600;
    
    private Context context;
    private SharedPreferences preferences;

    // Single-entry in-memory decoded wallpaper cache keyed by path + timestamp + screen dimensions
    private static volatile String cachedWallpaperKey = null;
    private static volatile java.lang.ref.SoftReference<Bitmap> cachedWallpaperRef = null;

    public static void clearCache() {
        cachedWallpaperKey = null;
        cachedWallpaperRef = null;
    }

    public static void trimMemory(int level) {
        if (IconCache.shouldEvictAll(level)) {
            clearCache();
        }
    }

    /**
     * Asynchronously mirrors a preset Home wallpaper to Android's system wallpaper
     * (FLAG_SYSTEM) so System Recents / Overview displays the exact same wallpaper.
     * Skips redundant writes using a persisted signature.
     */
    public static void syncSystemWallpaperFromPresetAsync(Context context, String presetResName, int drawableRes) {
        if (context == null || drawableRes == 0) {
            return;
        }
        final Context appCtx = context.getApplicationContext();
        final String sig = "preset:" + (presetResName != null ? presetResName : drawableRes);
        syncSystemWallpaperAsync(appCtx, sig, null, drawableRes);
    }

    /**
     * Asynchronously mirrors a custom Home wallpaper file to Android's system wallpaper
     * (FLAG_SYSTEM) so System Recents / Overview displays the exact same wallpaper.
     */
    public static void syncSystemWallpaperFromFileAsync(Context context, String customPath) {
        if (context == null || customPath == null || customPath.trim().isEmpty()) {
            return;
        }
        final Context appCtx = context.getApplicationContext();
        File file = new File(customPath);
        if (!file.exists()) {
            return;
        }
        final String sig = "file:" + file.getAbsolutePath() + ":" + file.lastModified();
        syncSystemWallpaperAsync(appCtx, sig, file.getAbsolutePath(), 0);
    }

    private static void syncSystemWallpaperAsync(Context appCtx, String sig, String filePath, int drawableRes) {
        SharedPreferences wpPrefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (sig.equals(wpPrefs.getString("last_synced_system_wp_sig", ""))) {
            return;
        }
        Thread t = new Thread(() -> {
            try {
                android.app.WallpaperManager sysWm = android.app.WallpaperManager.getInstance(appCtx);
                if (sysWm == null) {
                    return;
                }
                if (filePath != null) {
                    BitmapFactory.Options bounds = new BitmapFactory.Options();
                    bounds.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(filePath, bounds);
                    int sample = 1;
                    int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
                    while (maxDim / sample > 2048) {
                        sample *= 2;
                    }
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inSampleSize = sample;
                    Bitmap bmp = BitmapFactory.decodeFile(filePath, opts);
                    if (bmp != null) {
                        try {
                            sysWm.setBitmap(bmp, null, true, android.app.WallpaperManager.FLAG_SYSTEM);
                            wpPrefs.edit().putString("last_synced_system_wp_sig", sig).apply();
                        } finally {
                            if (!bmp.isRecycled()) {
                                bmp.recycle();
                            }
                        }
                    }
                } else if (drawableRes != 0) {
                    sysWm.setResource(drawableRes, android.app.WallpaperManager.FLAG_SYSTEM);
                    wpPrefs.edit().putString("last_synced_system_wp_sig", sig).apply();
                }
            } catch (Throwable ignored) {
                // Never crash or block UI if OEM ROM restricts programmatic wallpaper updates
            }
        }, "brahmastra-wp-sync");
        t.setDaemon(true);
        t.start();
    }
    
    public WallpaperManager(Context context) {
        this.context = context.getApplicationContext();
        this.preferences = this.context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    /**
     * Decode and center-crop the custom Downloads wallpaper bitmap.
     * Safe to call on a background thread (performs disk I/O and bitmap decoding).
     * Returns null if no custom wallpaper exists or decoding fails.
     */
    public Bitmap loadCustomWallpaperBitmapOffThread() {
        File wallpaperFile = findWallpaperFile();
        if (wallpaperFile == null || !wallpaperFile.exists()) {
            clearCache();
            return null;
        }
        android.util.DisplayMetrics dm = context.getResources().getDisplayMetrics();
        String cacheKey = wallpaperFile.getAbsolutePath() + "|"
                + wallpaperFile.lastModified() + "|"
                + dm.widthPixels + "x" + dm.heightPixels;
        java.lang.ref.SoftReference<Bitmap> ref = cachedWallpaperRef;
        Bitmap cached = ref != null ? ref.get() : null;
        if (cacheKey.equals(cachedWallpaperKey) && cached != null && !cached.isRecycled()) {
            return cached;
        }
        Bitmap raw = loadBitmapFromFile(wallpaperFile);
        if (raw == null) {
            return null;
        }
        Bitmap cropped = centerCropToScreen(raw);
        if (cropped != null && cropped != raw && !raw.isRecycled()) {
            raw.recycle();
        }
        Bitmap result = cropped != null ? cropped : raw;
        if (result != null && !result.isRecycled()) {
            cachedWallpaperKey = cacheKey;
            cachedWallpaperRef = new java.lang.ref.SoftReference<>(result);
        }
        return result;
    }

    /**
     * Resolve the configured default wallpaper drawable resource ID.
     */
    public int getDefaultWallpaperDrawableRes() {
        SharedPreferences prefs = context.getSharedPreferences("BrahmastraPrefs", Context.MODE_PRIVATE);
        String defaultType = prefs.getString("background_image", "default");
        switch (defaultType) {
            case "dark":
                return com.example.brahmastra.R.drawable.home_bg_dark;
            case "light":
                return com.example.brahmastra.R.drawable.home_bg_light;
            default:
                return com.example.brahmastra.R.drawable.wallpaper_material_aurora;
        }
    }

    /**
     * Apply a pre-decoded wallpaper bitmap (or default drawable when bitmap is null)
     * with a fade-in animation. Must be called on the UI thread.
     */
    public void applyPreparedWallpaperWithFade(ImageView imageView, Bitmap preparedBitmap, int fallbackDrawableRes) {
        if (imageView == null) {
            return;
        }
        ensureImageViewConfiguration(imageView);
        imageView.animate().cancel();
        imageView.setVisibility(android.view.View.VISIBLE);
        if (preparedBitmap != null && !preparedBitmap.isRecycled()) {
            imageView.setImageBitmap(preparedBitmap);
        } else {
            imageView.setImageResource(fallbackDrawableRes);
        }
        imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        imageView.setAlpha(0.15f);
        imageView.invalidate();
        imageView.requestLayout();

        imageView.animate()
                .alpha(1.0f)
                .setDuration(FADE_DURATION)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> imageView.setAlpha(1.0f))
                .start();
    }
    
    /**
     * Load wallpaper with smooth animation
     * @param backgroundImageView The ImageView to apply wallpaper to
     * @param animationType Animation type: "fade" or "slide"
     */
    public void loadWallpaperWithAnimation(ImageView backgroundImageView, String animationType) {
        if (backgroundImageView == null) {
            Log.e(TAG, "ImageView is null, cannot load wallpaper");
            return;
        }
        
        // Ensure ImageView is visible and properly configured
        ensureImageViewConfiguration(backgroundImageView);
        
        // First try to load custom wallpaper
        File wallpaperFile = findWallpaperFile();
        
        if (wallpaperFile != null && wallpaperFile.exists()) {
            Log.d(TAG, "Loading custom wallpaper: " + wallpaperFile.getPath());
            loadCustomWallpaper(backgroundImageView, wallpaperFile, animationType);
        } else {
            Log.d(TAG, "No custom wallpaper found, using default");
            loadDefaultWallpaper(backgroundImageView, animationType);
        }
    }
    
    /**
     * Load wallpaper without animation (for initial load)
     */
    public void loadWallpaper(ImageView backgroundImageView) {
        if (backgroundImageView == null) {
            Log.e(TAG, "ImageView is null, cannot load wallpaper");
            return;
        }
        
        // Ensure ImageView is visible and properly configured
        ensureImageViewConfiguration(backgroundImageView);
        
        File wallpaperFile = findWallpaperFile();
        
        if (wallpaperFile != null && wallpaperFile.exists()) {
            loadCustomWallpaperDirect(backgroundImageView, wallpaperFile);
        } else {
            loadDefaultWallpaperDirect(backgroundImageView);
        }
    }
    
    /**
     * Check if wallpaper has changed since last load
     */
    public boolean hasWallpaperChanged() {
        File wallpaperFile = findWallpaperFile();
        
        if (wallpaperFile == null || !wallpaperFile.exists()) {
            // No wallpaper file exists, check if we had one before
            String lastPath = preferences.getString(KEY_LAST_WALLPAPER_PATH, "");
            return !lastPath.isEmpty();
        }
        
        String currentPath = wallpaperFile.getAbsolutePath();
        long currentTimestamp = wallpaperFile.lastModified();
        
        String lastPath = preferences.getString(KEY_LAST_WALLPAPER_PATH, "");
        long lastTimestamp = preferences.getLong(KEY_WALLPAPER_TIMESTAMP, 0);
        
        boolean changed = !currentPath.equals(lastPath) || currentTimestamp != lastTimestamp;
        
        if (changed) {
            // Update preferences
            preferences.edit()
                .putString(KEY_LAST_WALLPAPER_PATH, currentPath)
                .putLong(KEY_WALLPAPER_TIMESTAMP, currentTimestamp)
                .apply();
        }
        
        return changed;
    }
    
    /**
     * Find wallpaper file in Downloads directory
     */
    private File findWallpaperFile() {
        // FIX: Use StoragePermissionHelper for proper Android version handling
        if (!StoragePermissionHelper.hasStoragePermission(context)) {
            Log.w(TAG, "Storage permission not granted - cannot access wallpaper files");
            return null;
        }
        
        try {
            File downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            
            if (!downloadDir.exists()) {
                Log.w(TAG, "Downloads directory does not exist");
                return null;
            }
            
            // Try each possible filename
            for (String filename : WALLPAPER_FILENAMES) {
                File wallpaperFile = new File(downloadDir, filename);
                if (wallpaperFile.exists() && wallpaperFile.canRead()) {
                    Log.d(TAG, "Found wallpaper: " + wallpaperFile.getPath());
                    return wallpaperFile;
                }
            }
            
            Log.d(TAG, "No wallpaper file found in Downloads directory");
            return null;
            
        } catch (Exception e) {
            Log.e(TAG, "Error finding wallpaper file", e);
            return null;
        }
    }
    
    /**
     * Load custom wallpaper with animation
     */
    private void loadCustomWallpaper(ImageView imageView, File wallpaperFile, String animationType) {
        try {
            // Load bitmap efficiently
            Bitmap wallpaperBitmap = loadBitmapFromFile(wallpaperFile);
            
            if (wallpaperBitmap != null) {
                if ("slide".equals(animationType)) {
                    applyWallpaperWithSlideAnimation(imageView, wallpaperBitmap);
                } else {
                    applyWallpaperWithFadeAnimation(imageView, wallpaperBitmap);
                }
            } else {
                Log.w(TAG, "Failed to load bitmap from file");
                loadDefaultWallpaper(imageView, animationType);
            }
            
        } catch (Exception e) {
            Log.e(TAG, "Error loading custom wallpaper", e);
            loadDefaultWallpaper(imageView, animationType);
        }
    }
    
    /**
     * Load custom wallpaper without animation
     */
    private void loadCustomWallpaperDirect(ImageView imageView, File wallpaperFile) {
        try {
            Bitmap wallpaperBitmap = loadBitmapFromFile(wallpaperFile);
            
            if (wallpaperBitmap != null) {
                // Center-crop to screen before applying
                Bitmap cropped = centerCropToScreen(wallpaperBitmap);
                imageView.setImageBitmap(cropped != null ? cropped : wallpaperBitmap);
                imageView.setScaleType(ImageView.ScaleType.CENTER_CROP); // Crop from center to fill screen
                imageView.setAlpha(1.0f); // Ensure full opacity
                imageView.setVisibility(android.view.View.VISIBLE);
                imageView.invalidate(); // Force redraw
                imageView.requestLayout(); // Force layout update
                Log.d(TAG, "Custom wallpaper applied directly - Size: " + wallpaperBitmap.getWidth() + "x" + wallpaperBitmap.getHeight());
            } else {
                Log.w(TAG, "Failed to load bitmap, using default");
                loadDefaultWallpaperDirect(imageView);
            }
            
        } catch (Exception e) {
            Log.e(TAG, "Error loading custom wallpaper directly", e);
            loadDefaultWallpaperDirect(imageView);
        }
    }
    
    /**
     * Load default wallpaper with animation
     */
    private void loadDefaultWallpaper(ImageView imageView, String animationType) {
        // Get default wallpaper from preferences or use built-in default
        SharedPreferences prefs = context.getSharedPreferences("BrahmastraPrefs", Context.MODE_PRIVATE);
        String defaultType = prefs.getString("background_image", "default");
        
        int drawableRes;
        switch (defaultType) {
            case "dark":
                drawableRes = com.example.brahmastra.R.drawable.home_bg_dark;
                break;
            case "light":
                drawableRes = com.example.brahmastra.R.drawable.home_bg_light;
                break;
            default:
                drawableRes = com.example.brahmastra.R.drawable.wallpaper_material_aurora;
                break;
        }
        
        if ("slide".equals(animationType)) {
            applyDefaultWallpaperWithSlideAnimation(imageView, drawableRes);
        } else {
            applyDefaultWallpaperWithFadeAnimation(imageView, drawableRes);
        }
    }
    
    /**
     * Load default wallpaper without animation
     */
    private void loadDefaultWallpaperDirect(ImageView imageView) {
        SharedPreferences prefs = context.getSharedPreferences("BrahmastraPrefs", Context.MODE_PRIVATE);
        String defaultType = prefs.getString("background_image", "default");
        
        int drawableRes;
        switch (defaultType) {
            case "dark":
                drawableRes = com.example.brahmastra.R.drawable.home_bg_dark;
                break;
            case "light":
                drawableRes = com.example.brahmastra.R.drawable.home_bg_light;
                break;
            default:
                drawableRes = com.example.brahmastra.R.drawable.wallpaper_material_aurora;
                break;
        }
        
        imageView.setImageResource(drawableRes);
        imageView.setScaleType(ImageView.ScaleType.CENTER_CROP); // Crop from center to fill screen
        imageView.setAlpha(1.0f); // Ensure full opacity
        imageView.setVisibility(android.view.View.VISIBLE);
        imageView.invalidate(); // Force redraw
        imageView.requestLayout(); // Force layout update
        Log.d(TAG, "Default wallpaper applied: " + defaultType);
    }
    
    /**
     * Load bitmap from file with memory efficiency
     */
    private Bitmap loadBitmapFromFile(File file) {
        try {
            // First decode with inJustDecodeBounds=true to check dimensions
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;

            try (FileInputStream boundsStream = new FileInputStream(file)) {
                BitmapFactory.decodeStream(boundsStream, null, options);
            }

            // Calculate inSampleSize for memory efficiency using actual screen size
            int reqWidth = context.getResources().getDisplayMetrics().widthPixels;
            int reqHeight = context.getResources().getDisplayMetrics().heightPixels;
            options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight);

            // Decode bitmap with inSampleSize set
            options.inJustDecodeBounds = false;
            options.inPreferredConfig = Bitmap.Config.RGB_565; // Use less memory

            try (FileInputStream decodeStream = new FileInputStream(file)) {
                return BitmapFactory.decodeStream(decodeStream, null, options);
            }
            
        } catch (IOException | OutOfMemoryError e) {
            Log.e(TAG, "Error loading bitmap from file", e);
            return null;
        }
    }
    
    /**
     * Calculate sample size for bitmap loading
     */
    private int calculateInSampleSize(BitmapFactory.Options options, int reqWidth, int reqHeight) {
        final int height = options.outHeight;
        final int width = options.outWidth;
        int inSampleSize = 1;
        
        if (height > reqHeight || width > reqWidth) {
            final int halfHeight = height / 2;
            final int halfWidth = width / 2;
            
            while ((halfHeight / inSampleSize) >= reqHeight
                    && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2;
            }
        }
        
        return inSampleSize;
    }
    
    /**
     * Center-crop a bitmap to match the current screen size
     */
    private Bitmap centerCropToScreen(Bitmap src) {
        try {
            if (src == null || src.isRecycled() || src.getWidth() <= 0 || src.getHeight() <= 0) return null;
            int sw = context.getResources().getDisplayMetrics().widthPixels;
            int sh = context.getResources().getDisplayMetrics().heightPixels;
            if (sw <= 0 || sh <= 0) return src;
            float scale = Math.max((float) sw / src.getWidth(), (float) sh / src.getHeight());
            int newW = Math.max(1, Math.round(src.getWidth() * scale));
            int newH = Math.max(1, Math.round(src.getHeight() * scale));
            Bitmap scaled = Bitmap.createScaledBitmap(src, newW, newH, true);
            int x = Math.max(0, (newW - sw) / 2);
            int y = Math.max(0, (newH - sh) / 2);
            int cropW = Math.min(sw, newW - x);
            int cropH = Math.min(sh, newH - y);
            Bitmap cropped = Bitmap.createBitmap(scaled, x, y, cropW, cropH);
            if (scaled != src && scaled != cropped && !scaled.isRecycled()) {
                scaled.recycle();
            }
            return cropped;
        } catch (OutOfMemoryError e) {
            Log.e(TAG, "OOM during centerCropToScreen", e);
            return src;
        } catch (Exception e) {
            Log.e(TAG, "Error during centerCropToScreen", e);
            return src;
        }
    }
    
    /**
     * Apply wallpaper with fade animation
     */
    private void applyWallpaperWithFadeAnimation(ImageView imageView, Bitmap bitmap) {
        imageView.animate().cancel();
        imageView.setVisibility(android.view.View.VISIBLE);
        Bitmap cropped = centerCropToScreen(bitmap);
        imageView.setImageBitmap(cropped != null ? cropped : bitmap);
        imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        imageView.setAlpha(0.15f);
        imageView.invalidate();
        imageView.requestLayout();

        imageView.animate()
                .alpha(1.0f)
                .setDuration(FADE_DURATION)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> imageView.setAlpha(1.0f))
                .start();

        Log.d(TAG, "Wallpaper fade animation started");
    }

    /**
     * Apply default wallpaper with fade animation
     */
    private void applyDefaultWallpaperWithFadeAnimation(ImageView imageView, int drawableRes) {
        imageView.animate().cancel();
        imageView.setVisibility(android.view.View.VISIBLE);
        imageView.setImageResource(drawableRes);
        imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        imageView.setAlpha(0.15f);
        imageView.invalidate();
        imageView.requestLayout();

        imageView.animate()
                .alpha(1.0f)
                .setDuration(FADE_DURATION)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> imageView.setAlpha(1.0f))
                .start();

        Log.d(TAG, "Default wallpaper fade animation started");
    }
    
    /**
     * Apply wallpaper with slide animation
     */
    private void applyWallpaperWithSlideAnimation(ImageView imageView, Bitmap bitmap) {
        // Slide current wallpaper out to the left
        ObjectAnimator slideOut = ObjectAnimator.ofFloat(imageView, "translationX", 0f, -imageView.getWidth());
        slideOut.setDuration(SLIDE_DURATION);
        slideOut.setInterpolator(new AccelerateInterpolator());
        
        slideOut.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                // Set new wallpaper and position it off-screen to the right
                Bitmap cropped = centerCropToScreen(bitmap);
                imageView.setImageBitmap(cropped != null ? cropped : bitmap);
                imageView.setScaleType(ImageView.ScaleType.CENTER_CROP); // Crop from center to fill screen
                imageView.setTranslationX(imageView.getWidth());
                
                // Slide new wallpaper in from the right
                ObjectAnimator slideIn = ObjectAnimator.ofFloat(imageView, "translationX", imageView.getWidth(), 0f);
                slideIn.setDuration(SLIDE_DURATION);
                slideIn.setInterpolator(new DecelerateInterpolator());
                slideIn.start();
            }
        });
        
        slideOut.start();
    }
    
    /**
     * Apply default wallpaper with slide animation
     */
    private void applyDefaultWallpaperWithSlideAnimation(ImageView imageView, int drawableRes) {
        ObjectAnimator slideOut = ObjectAnimator.ofFloat(imageView, "translationX", 0f, -imageView.getWidth());
        slideOut.setDuration(SLIDE_DURATION);
        slideOut.setInterpolator(new AccelerateInterpolator());
        
        slideOut.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                imageView.setImageResource(drawableRes);
                imageView.setScaleType(ImageView.ScaleType.CENTER_CROP); // Crop from center to fill screen
                imageView.setTranslationX(imageView.getWidth());
                
                ObjectAnimator slideIn = ObjectAnimator.ofFloat(imageView, "translationX", imageView.getWidth(), 0f);
                slideIn.setDuration(SLIDE_DURATION);
                slideIn.setInterpolator(new DecelerateInterpolator());
                slideIn.start();
            }
        });
        
        slideOut.start();
    }
    
    /**
     * Refresh wallpaper if changed
     */
    public void refreshWallpaperIfChanged(ImageView imageView) {
        if (hasWallpaperChanged()) {
            Log.d(TAG, "Wallpaper changed, refreshing with fade animation");
            loadWallpaperWithAnimation(imageView, "fade");
        }
    }
    
    /**
     * Ensure ImageView is properly configured for wallpaper display
     */
    private void ensureImageViewConfiguration(ImageView imageView) {
        try {
            imageView.animate().cancel();
            imageView.setVisibility(android.view.View.VISIBLE);
            imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            imageView.setAlpha(1.0f);

            Log.d(TAG, "ImageView configuration ensured - Visibility: VISIBLE, ScaleType: CENTER_CROP, Alpha: 1.0");
        } catch (Exception e) {
            Log.e(TAG, "Error ensuring ImageView configuration", e);
        }
    }
}
