package com.example.brahmastra.utils;

import android.content.Context;
import android.graphics.Outline;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.PathShape;
import android.os.Build;
import android.view.View;
import android.view.ViewOutlineProvider;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Provides selectable Material 3 Expressive icon shapes with true superellipse squircle geometry.
 */
public final class IconShapeHelper {

    public static final String SHAPE_SQUIRCLE = LauncherPreferences.SHAPE_SQUIRCLE;
    public static final String SHAPE_CIRCLE = LauncherPreferences.SHAPE_CIRCLE;
    public static final String SHAPE_ROUNDED_SQUARE = LauncherPreferences.SHAPE_ROUNDED_SQUARE;
    public static final String SHAPE_TEARDROP = LauncherPreferences.SHAPE_TEARDROP;
    public static final String SHAPE_PEBBLE = LauncherPreferences.SHAPE_PEBBLE;

    private IconShapeHelper() {
    }

    public static void applyIconShape(@Nullable View view) {
        if (view == null) {
            return;
        }
        String shapeId = LauncherPreferences.getInstance(view.getContext()).getIconShape();
        applyIconShape(view, shapeId);
    }

    public static void applyIconShape(@Nullable View view, @NonNull String shapeId) {
        if (view == null) {
            return;
        }
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                int w = v.getWidth();
                int h = v.getHeight();
                if (w <= 0 || h <= 0) {
                    return;
                }
                if (SHAPE_CIRCLE.equals(shapeId)) {
                    outline.setOval(0, 0, w, h);
                    return;
                }
                if (SHAPE_ROUNDED_SQUARE.equals(shapeId)) {
                    float radius = Math.min(w, h) * 0.26f;
                    outline.setRoundRect(0, 0, w, h, radius);
                    return;
                }
                Path path = buildShapePath(shapeId, w, h);
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        outline.setPath(path);
                    } else {
                        outline.setConvexPath(path);
                    }
                } catch (IllegalArgumentException e) {
                    outline.setRoundRect(0, 0, w, h, Math.min(w, h) * 0.28f);
                }
            }
        });
        view.setClipToOutline(true);
        view.invalidateOutline();
    }

    @NonNull
    public static Path buildShapePath(@NonNull String shapeId, float width, float height) {
        Path path = new Path();
        if (width <= 0f || height <= 0f) {
            return path;
        }
        float size = Math.min(width, height);
        RectF rect = new RectF(0f, 0f, width, height);

        switch (shapeId) {
            case SHAPE_CIRCLE:
                path.addOval(rect, Path.Direction.CW);
                break;

            case SHAPE_ROUNDED_SQUARE: {
                float r = size * 0.26f;
                path.addRoundRect(rect, r, r, Path.Direction.CW);
                break;
            }

            case SHAPE_TEARDROP: {
                float big = size * 0.50f;
                float small = size * 0.14f;
                float[] radii = new float[]{
                        big, big,
                        big, big,
                        small, small,
                        big, big
                };
                path.addRoundRect(rect, radii, Path.Direction.CW);
                break;
            }

            case SHAPE_PEBBLE: {
                float[] radii = new float[]{
                        size * 0.46f, size * 0.46f,
                        size * 0.32f, size * 0.32f,
                        size * 0.48f, size * 0.48f,
                        size * 0.28f, size * 0.28f
                };
                path.addRoundRect(rect, radii, Path.Direction.CW);
                break;
            }

            case SHAPE_SQUIRCLE:
            default: {
                // Continuous n ≈ 4 superellipse cubic-Bezier path
                float rx = width * 0.5f;
                float ry = height * 0.5f;
                float cx = rx;
                float cy = ry;
                float k = 0.909f; // superellipse curvature handle
                float dx = rx * k;
                float dy = ry * k;

                path.moveTo(cx, 0f);
                path.cubicTo(cx + dx, 0f, width, cy - dy, width, cy);
                path.cubicTo(width, cy + dy, cx + dx, height, cx, height);
                path.cubicTo(cx - dx, height, 0f, cy + dy, 0f, cy);
                path.cubicTo(0f, cy - dy, cx - dx, 0f, cx, 0f);
                path.close();
                break;
            }
        }
        return path;
    }

    @NonNull
    public static Drawable createShapeBackground(@NonNull Context context,
                                                 @NonNull String shapeId,
                                                 int fillColor) {
        final float ref = 100f;
        Path path = buildShapePath(shapeId, ref, ref);
        ShapeDrawable drawable = new ShapeDrawable(new PathShape(path, ref, ref));
        drawable.getPaint().setColor(fillColor);
        drawable.getPaint().setAntiAlias(true);
        return drawable;
    }

    @NonNull
    public static String getShapeDisplayName(@NonNull String shapeId) {
        switch (shapeId) {
            case SHAPE_CIRCLE:
                return "Circle";
            case SHAPE_ROUNDED_SQUARE:
                return "Rounded";
            case SHAPE_TEARDROP:
                return "Teardrop";
            case SHAPE_PEBBLE:
                return "Pebble";
            case SHAPE_SQUIRCLE:
            default:
                return "Squircle";
        }
    }
}
