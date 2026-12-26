package com.example.brahmastra.sheets;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;
import android.util.Size;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.brahmastra.R;
import com.example.brahmastra.utils.LauncherPreferences;
import com.example.brahmastra.utils.MonetColorExtractor;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.progressindicator.CircularProgressIndicator;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Kiosk-safe in-app MediaStore photo gallery bottom sheet.
 * Avoids launching external PickVisualMedia / DocumentsUI intents that would trigger the kiosk watchdog.
 */
public class GalleryPickerBottomSheet extends BottomSheetDialogFragment {

    public interface OnWallpaperPickedListener {
        void onWallpaperPicked(@NonNull String savedPath, @NonNull int[] extractedSeeds, boolean isLight);
    }

    private static final String TAG = "GalleryPickerSheet";
    private static final int MAX_GALLERY_ITEMS = 120;
    private static final int MAX_WALLPAPER_DIM_PX = 1920;

    private final ExecutorService ioExecutor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private RecyclerView recyclerView;
    private LinearLayout emptyState;
    private TextView emptyMessage;
    private CircularProgressIndicator progressIndicator;
    @Nullable
    private OnWallpaperPickedListener listener;

    public static GalleryPickerBottomSheet newInstance() {
        return new GalleryPickerBottomSheet();
    }

    public void setOnWallpaperPickedListener(@Nullable OnWallpaperPickedListener listener) {
        this.listener = listener;
    }

    @Override
    public int getTheme() {
        return R.style.ThemeOverlay_Brahmastra_BottomSheetDialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_gallery_picker, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        recyclerView = view.findViewById(R.id.galleryRecyclerView);
        emptyState = view.findViewById(R.id.galleryEmptyState);
        emptyMessage = view.findViewById(R.id.galleryEmptyMessage);
        progressIndicator = view.findViewById(R.id.galleryProgress);

        recyclerView.setLayoutManager(new GridLayoutManager(requireContext(), 3));
        loadGalleryImages();
    }

    private boolean hasMediaReadPermission(@NonNull Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES)
                    == PackageManager.PERMISSION_GRANTED) {
                return true;
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()) {
            return true;
        }
        return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void loadGalleryImages() {
        Context context = getContext();
        if (context == null) {
            return;
        }
        if (!hasMediaReadPermission(context)) {
            progressIndicator.setVisibility(View.GONE);
            emptyState.setVisibility(View.VISIBLE);
            emptyMessage.setText(R.string.gallery_permission_needed);
            return;
        }

        final Context appContext = context.getApplicationContext();
        if (ioExecutor.isShutdown()) {
            return;
        }
        ioExecutor.execute(() -> {
            List<Uri> uris = new ArrayList<>();
            String[] projection = {MediaStore.Images.Media._ID};
            String sortOrder = MediaStore.Images.Media.DATE_ADDED + " DESC";
            try (Cursor cursor = appContext.getContentResolver().query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    null,
                    null,
                    sortOrder
            )) {
                if (cursor != null) {
                    int idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID);
                    while (cursor.moveToNext() && uris.size() < MAX_GALLERY_ITEMS) {
                        long id = cursor.getLong(idCol);
                        Uri uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
                        uris.add(uri);
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Failed querying MediaStore images", e);
            }

            mainHandler.post(() -> {
                if (!isAdded() || getView() == null) {
                    return;
                }
                progressIndicator.setVisibility(View.GONE);
                if (uris.isEmpty()) {
                    emptyState.setVisibility(View.VISIBLE);
                    emptyMessage.setText(R.string.gallery_empty);
                } else {
                    emptyState.setVisibility(View.GONE);
                    recyclerView.setAdapter(new GalleryAdapter(appContext, uris));
                }
            });
        });
    }

    private void importSelectedImage(@NonNull Uri imageUri) {
        Context context = getContext();
        if (context == null) {
            return;
        }
        final Context appContext = context.getApplicationContext();
        if (ioExecutor.isShutdown()) {
            return;
        }
        progressIndicator.setVisibility(View.VISIBLE);

        ioExecutor.execute(() -> {
            try {
                Bitmap sampled = decodeDownsampledBitmap(appContext.getContentResolver(), imageUri);
                if (sampled == null) {
                    mainHandler.post(() -> showImportError());
                    return;
                }

                File wallpaperDir = new File(appContext.getFilesDir(), "wallpapers");
                if (!wallpaperDir.exists()) {
                    wallpaperDir.mkdirs();
                }
                File destFile = new File(wallpaperDir, "active_wallpaper.jpg");
                try (FileOutputStream fos = new FileOutputStream(destFile)) {
                    sampled.compress(Bitmap.CompressFormat.JPEG, 92, fos);
                    fos.flush();
                }

                LauncherPreferences prefs = LauncherPreferences.getInstance(appContext);
                prefs.setWallpaperCustomPath(destFile.getAbsolutePath());
                String cacheKey = MonetColorExtractor.buildFileCacheKey(destFile.getAbsolutePath());
                MonetColorExtractor.ExtractionResult result =
                        MonetColorExtractor.extractFromBitmapSync(cacheKey, sampled);
                MonetColorExtractor.persistResult(appContext, result);
                if (prefs.isAutoColorOnWallpaperEnabled()
                        && LauncherPreferences.COLOR_SOURCE_WALLPAPER.equals(prefs.getColorSource())) {
                    prefs.setWallpaperSeedIndex(0);
                }
                if (!sampled.isRecycled()) {
                    sampled.recycle();
                }
                mainHandler.post(() -> {
                    if (!isAdded() || getView() == null) {
                        return;
                    }
                    progressIndicator.setVisibility(View.GONE);
                    if (listener != null) {
                        listener.onWallpaperPicked(
                                destFile.getAbsolutePath(),
                                result.seeds,
                                result.isLightWallpaper
                        );
                    }
                    dismissAllowingStateLoss();
                });
            } catch (Exception e) {
                Log.e(TAG, "Error importing selected wallpaper", e);
                mainHandler.post(this::showImportError);
            }
        });
    }

    private void showImportError() {
        if (!isAdded() || getView() == null) {
            return;
        }
        progressIndicator.setVisibility(View.GONE);
        Toast.makeText(requireContext(), R.string.wallpaper_load_failed, Toast.LENGTH_SHORT).show();
    }

    @Nullable
    private static Bitmap decodeDownsampledBitmap(@NonNull ContentResolver resolver, @NonNull Uri uri) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = resolver.openInputStream(uri)) {
                if (is == null) return null;
                BitmapFactory.decodeStream(is, null, bounds);
            }

            int sampleSize = 1;
            int maxSide = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxSide / sampleSize > MAX_WALLPAPER_DIM_PX) {
                sampleSize *= 2;
            }

            BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
            decodeOpts.inSampleSize = sampleSize;
            decodeOpts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            try (InputStream is = resolver.openInputStream(uri)) {
                if (is == null) return null;
                return BitmapFactory.decodeStream(is, null, decodeOpts);
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed decoding bitmap from URI", e);
            return null;
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        mainHandler.removeCallbacksAndMessages(null);
        ioExecutor.shutdownNow();
    }

    private final class GalleryAdapter extends RecyclerView.Adapter<GalleryAdapter.ViewHolder> {
        private final Context appContext;
        private final List<Uri> items;

        GalleryAdapter(@NonNull Context appContext, @NonNull List<Uri> items) {
            this.appContext = appContext;
            this.items = items;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_gallery_image, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            Uri uri = items.get(position);
            holder.boundUri = uri;
            holder.imageView.setImageDrawable(null);

            if (ioExecutor.isShutdown()) {
                return;
            }
            ioExecutor.execute(() -> {
                Bitmap thumb = null;
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        thumb = appContext.getContentResolver().loadThumbnail(uri, new Size(256, 256), null);
                    }
                } catch (Exception ignored) {
                    // Thumbnail load failure is handled gracefully
                }
                final Bitmap finalThumb = thumb;
                mainHandler.post(() -> {
                    if (isAdded() && uri.equals(holder.boundUri) && finalThumb != null) {
                        holder.imageView.setImageBitmap(finalThumb);
                    }
                });
            });

            holder.itemView.setOnClickListener(v -> importSelectedImage(uri));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        final class ViewHolder extends RecyclerView.ViewHolder {
            final ImageView imageView;
            Uri boundUri;

            ViewHolder(@NonNull View itemView) {
                super(itemView);
                imageView = itemView.findViewById(R.id.galleryThumbnailImage);
            }
        }
    }
}
