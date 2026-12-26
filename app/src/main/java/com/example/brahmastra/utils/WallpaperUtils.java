package com.example.brahmastra.utils;

import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.brahmastra.R;

import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class WallpaperUtils {
    
    private static final String TAG = "WallpaperUtils";
    private static ExecutorService executor = Executors.newCachedThreadPool();
    private static Handler mainHandler = new Handler(Looper.getMainLooper());

    public interface WallpaperCallback {
        void onWallpaperLoaded(Drawable wallpaper);
        void onWallpaperError(Exception error);
    }

    /**
     * Loads the current system wallpaper asynchronously
     */
    public static void loadSystemWallpaper(Context context, WallpaperCallback callback) {
        executor.execute(() -> {
            try {
                WallpaperManager wallpaperManager = WallpaperManager.getInstance(context);
                Drawable wallpaper = wallpaperManager.getDrawable();
                
                mainHandler.post(() -> {
                    if (wallpaper != null) {
                        callback.onWallpaperLoaded(wallpaper);
                    } else {
                        // Fallback to default wallpaper
                        Drawable defaultWallpaper = ContextCompat.getDrawable(context, R.drawable.default_wallpaper);
                        callback.onWallpaperLoaded(defaultWallpaper);
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Error loading system wallpaper", e);
                mainHandler.post(() -> callback.onWallpaperError(e));
            }
        });
    }

    /**
     * Loads wallpaper from URI asynchronously
     */
    public static void loadWallpaperFromUri(Context context, Uri uri, WallpaperCallback callback) {
        executor.execute(() -> {
            try {
                final int maxDimension = 1920;
                BitmapFactory.Options boundsOptions = new BitmapFactory.Options();
                boundsOptions.inJustDecodeBounds = true;

                try (InputStream boundsStream = context.getContentResolver().openInputStream(uri)) {
                    if (boundsStream == null) {
                        mainHandler.post(() -> callback.onWallpaperError(
                                new Exception("Unable to open wallpaper URI stream")));
                        return;
                    }
                    BitmapFactory.decodeStream(boundsStream, null, boundsOptions);
                }

                BitmapFactory.Options decodeOptions = new BitmapFactory.Options();
                int inSampleSize = 1;
                int srcWidth = boundsOptions.outWidth;
                int srcHeight = boundsOptions.outHeight;
                if (srcWidth > maxDimension || srcHeight > maxDimension) {
                    int halfWidth = srcWidth / 2;
                    int halfHeight = srcHeight / 2;
                    while ((halfWidth / inSampleSize) >= maxDimension
                            || (halfHeight / inSampleSize) >= maxDimension) {
                        inSampleSize *= 2;
                    }
                }
                decodeOptions.inSampleSize = inSampleSize;

                Bitmap bitmap;
                try (InputStream decodeStream = context.getContentResolver().openInputStream(uri)) {
                    if (decodeStream == null) {
                        mainHandler.post(() -> callback.onWallpaperError(
                                new Exception("Unable to open wallpaper URI stream")));
                        return;
                    }
                    bitmap = BitmapFactory.decodeStream(decodeStream, null, decodeOptions);
                }

                if (bitmap != null) {
                    Drawable wallpaper = new BitmapDrawable(context.getResources(), bitmap);
                    mainHandler.post(() -> callback.onWallpaperLoaded(wallpaper));
                } else {
                    mainHandler.post(() -> callback.onWallpaperError(
                        new Exception("Failed to decode wallpaper from URI")));
                }
            } catch (Exception e) {
                Log.e(TAG, "Error loading wallpaper from URI", e);
                mainHandler.post(() -> callback.onWallpaperError(e));
            }
        });
    }

    /**
     * Creates a gradient wallpaper
     */
    public static Drawable createGradientWallpaper(Context context, int startColor, int endColor, 
            float angle, int width, int height) {
        int safeWidth = Math.max(1, width);
        int safeHeight = Math.max(1, height);
        Bitmap bitmap = Bitmap.createBitmap(safeWidth, safeHeight, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        
        // Calculate gradient coordinates based on angle
        float angleRad = (float) Math.toRadians(angle);
        float x0 = (float) (safeWidth * 0.5 - Math.cos(angleRad) * safeWidth * 0.5);
        float y0 = (float) (safeHeight * 0.5 - Math.sin(angleRad) * safeHeight * 0.5);
        float x1 = (float) (safeWidth * 0.5 + Math.cos(angleRad) * safeWidth * 0.5);
        float y1 = (float) (safeHeight * 0.5 + Math.sin(angleRad) * safeHeight * 0.5);
        
        LinearGradient gradient = new LinearGradient(x0, y0, x1, y1, 
                startColor, endColor, Shader.TileMode.CLAMP);
        
        Paint paint = new Paint();
        paint.setShader(gradient);
        
        canvas.drawRect(0, 0, safeWidth, safeHeight, paint);
        
        return new BitmapDrawable(context.getResources(), bitmap);
    }

    /**
     * Creates a blur effect on wallpaper
     */
    public static Drawable createBlurredWallpaper(Context context, Drawable originalWallpaper, 
            float blurRadius) {
        if (originalWallpaper == null) {
            return null;
        }

        try {
            // Convert drawable to bitmap
            Bitmap originalBitmap = drawableToBitmap(originalWallpaper);
            
            if (originalBitmap == null) {
                return originalWallpaper;
            }

            // Scale down for performance
            int scaledWidth = Math.max(1, originalBitmap.getWidth() / 4);
            int scaledHeight = Math.max(1, originalBitmap.getHeight() / 4);
            Bitmap scaledBitmap = Bitmap.createScaledBitmap(originalBitmap, 
                    scaledWidth, scaledHeight, false);

            // Apply blur effect (simplified version)
            Bitmap blurredBitmap = applyGaussianBlur(scaledBitmap, blurRadius);
            
            // Scale back up
            Bitmap finalBitmap = Bitmap.createScaledBitmap(blurredBitmap, 
                    originalBitmap.getWidth(), originalBitmap.getHeight(), true);

            return new BitmapDrawable(context.getResources(), finalBitmap);
            
        } catch (Exception e) {
            Log.e(TAG, "Error creating blurred wallpaper", e);
            return originalWallpaper;
        }
    }

    /**
     * Converts drawable to bitmap
     */
    private static Bitmap drawableToBitmap(Drawable drawable) {
        if (drawable == null) {
            return null;
        }
        if (drawable instanceof BitmapDrawable) {
            BitmapDrawable bitmapDrawable = (BitmapDrawable) drawable;
            Bitmap bmp = bitmapDrawable.getBitmap();
            if (bmp != null && !bmp.isRecycled() && bmp.getWidth() > 0 && bmp.getHeight() > 0) {
                return bmp;
            }
        }

        int width = drawable.getIntrinsicWidth() > 0 ? Math.min(drawable.getIntrinsicWidth(), 512) : 256;
        int height = drawable.getIntrinsicHeight() > 0 ? Math.min(drawable.getIntrinsicHeight(), 512) : 256;
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);

        Canvas canvas = new Canvas(bitmap);
        drawable.setBounds(0, 0, canvas.getWidth(), canvas.getHeight());
        drawable.draw(canvas);
        
        return bitmap;
    }

    /**
     * Applies a simple Gaussian blur effect
     */
    private static Bitmap applyGaussianBlur(Bitmap bitmap, float radius) {
        // Simplified blur implementation
        // In a real app, you might want to use RenderScript or a more sophisticated blur algorithm
        
        Bitmap.Config copyConfig = getMutableCopyConfig(bitmap);
        Bitmap blurred = bitmap.copy(copyConfig, true);
        if (blurred == null) {
            return bitmap;
        }
        int width = blurred.getWidth();
        int height = blurred.getHeight();
        
        int[] pixels = new int[width * height];
        blurred.getPixels(pixels, 0, width, 0, 0, width, height);
        
        // Apply a simple box blur (simplified)
        int kernelSize = Math.max(1, (int) (radius / 2));
        int[] blurredPixels = new int[width * height];
        
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int pixel = getAveragePixel(pixels, x, y, width, height, kernelSize);
                blurredPixels[y * width + x] = pixel;
            }
        }
        
        blurred.setPixels(blurredPixels, 0, width, 0, 0, width, height);
        return blurred;
    }

    /**
     * Gets average pixel color for blur effect
     */
    private static int getAveragePixel(int[] pixels, int x, int y, int width, int height, int kernelSize) {
        int totalR = 0, totalG = 0, totalB = 0, totalA = 0;
        int count = 0;
        
        for (int dy = -kernelSize; dy <= kernelSize; dy++) {
            for (int dx = -kernelSize; dx <= kernelSize; dx++) {
                int nx = x + dx;
                int ny = y + dy;
                
                if (nx >= 0 && nx < width && ny >= 0 && ny < height) {
                    int pixel = pixels[ny * width + nx];
                    totalA += (pixel >> 24) & 0xFF;
                    totalR += (pixel >> 16) & 0xFF;
                    totalG += (pixel >> 8) & 0xFF;
                    totalB += pixel & 0xFF;
                    count++;
                }
            }
        }
        
        if (count > 0) {
            totalA /= count;
            totalR /= count;
            totalG /= count;
            totalB /= count;
        }
        
        return (totalA << 24) | (totalR << 16) | (totalG << 8) | totalB;
    }

    /**
     * Creates a dynamic color tint overlay
     */
    public static Drawable createTintedWallpaper(Context context, Drawable originalWallpaper, 
            int tintColor, float alpha) {
        if (originalWallpaper == null) {
            return null;
        }

        Bitmap originalBitmap = drawableToBitmap(originalWallpaper);
        if (originalBitmap == null) {
            return originalWallpaper;
        }

        Bitmap.Config copyConfig = getMutableCopyConfig(originalBitmap);
        Bitmap tintedBitmap = originalBitmap.copy(copyConfig, true);
        if (tintedBitmap == null) {
            return originalWallpaper;
        }
        Canvas canvas = new Canvas(tintedBitmap);
        
        Paint tintPaint = new Paint();
        tintPaint.setColor(tintColor);
        tintPaint.setAlpha((int) (255 * alpha));
        
        canvas.drawRect(0, 0, tintedBitmap.getWidth(), tintedBitmap.getHeight(), tintPaint);
        
        return new BitmapDrawable(context.getResources(), tintedBitmap);
    }

    private static Bitmap.Config getMutableCopyConfig(Bitmap bitmap) {
        Bitmap.Config config = bitmap.getConfig();
        if (config == null || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && config == Bitmap.Config.HARDWARE)) {
            return Bitmap.Config.ARGB_8888;
        }
        return config;
    }

    /**
     * Preloads wallpapers for better performance
     */
    public static void preloadWallpapers(Context context) {
        executor.execute(() -> {
            try {
                // Pre-cache system wallpaper
                WallpaperManager wallpaperManager = WallpaperManager.getInstance(context);
                wallpaperManager.getDrawable();
                
                // Pre-cache default wallpaper
                ContextCompat.getDrawable(context, R.drawable.default_wallpaper);
                
                Log.d(TAG, "Wallpapers preloaded successfully");
            } catch (Exception e) {
                Log.e(TAG, "Error preloading wallpapers", e);
            }
        });
    }

    /**
     * Cleanup resources
     * FIX: Removed executor shutdown to avoid IllegalStateException
     * Static executor should remain active for app lifetime
     */
    public static void cleanup() {
        // Executor cleanup removed - static executors should not be shut down
        // as they may be used by multiple components throughout app lifecycle
        Log.d(TAG, "WallpaperUtils cleanup called (executor kept active)");
    }
}