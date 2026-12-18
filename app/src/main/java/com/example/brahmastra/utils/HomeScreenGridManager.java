package com.example.brahmastra.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.example.brahmastra.R;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;

/**
 * HomeScreenGridManager - Manages the grid layout for home screen icons
 * Features:
 * - Dynamic grid sizing based on user preferences
 * - Vector-based icons with scalability
 * - Card-based layout with rounded corners and shadows
 * - Quick access shortcuts
 * - Clean, minimal design
 */
public class HomeScreenGridManager {
    
    private static final String TAG = "HomeScreenGridManager";
    private static final String PREFS_NAME = "HomeScreenPrefs";
    private static final String KEY_ICON_SIZE = "icon_size";
    private static final String KEY_GRID_COLUMNS = "grid_columns";
    
    // Default values
    private static final int DEFAULT_ICON_SIZE = 48; // dp
    private static final int DEFAULT_GRID_COLUMNS = 3;
    
    private Context context;
    private SharedPreferences preferences;
    private GridLayout gridLayout;
    private PackageManager packageManager;
    
    // Quick access items
    private static final QuickAccessItem[] QUICK_ACCESS_ITEMS = {
        new QuickAccessItem("Apps", R.drawable.ic_apps, "open_drawer"),
        new QuickAccessItem("Settings", R.drawable.ic_settings, "open_settings"),
        new QuickAccessItem("Admin", R.drawable.ic_admin_panel, "open_admin")
    };
    
    public interface OnItemClickListener {
        void onItemClick(String action);
    }
    
    private OnItemClickListener onItemClickListener;
    
    public HomeScreenGridManager(Context context, GridLayout gridLayout) {
        this.context = context;
        this.gridLayout = gridLayout;
        this.preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        this.packageManager = context.getPackageManager();
    }
    
    public void setOnItemClickListener(OnItemClickListener listener) {
        this.onItemClickListener = listener;
    }
    
    /**
     * Setup the grid with quick access items
     */
    public void setupQuickAccessGrid() {
        gridLayout.removeAllViews();
        
        int iconSize = getIconSize();
        int columns = getGridColumns();
        
        // Set grid properties
        gridLayout.setColumnCount(columns);
        
        // Add quick access items
        for (QuickAccessItem item : QUICK_ACCESS_ITEMS) {
            View itemView = createGridItem(item, iconSize);
            gridLayout.addView(itemView);
        }
        
        Log.d(TAG, "Quick access grid setup completed with " + QUICK_ACCESS_ITEMS.length + " items");
    }
    
    /**
     * Create a grid item view
     */
    private View createGridItem(QuickAccessItem item, int iconSizeDp) {
        LayoutInflater inflater = LayoutInflater.from(context);
        MaterialCardView cardView = (MaterialCardView) inflater.inflate(R.layout.home_grid_item, null);
        
        // Configure card properties
        int cardSizePx = dpToPx(80); // Fixed card size
        GridLayout.LayoutParams layoutParams = new GridLayout.LayoutParams();
        layoutParams.width = cardSizePx;
        layoutParams.height = cardSizePx;
        layoutParams.setMargins(dpToPx(4), dpToPx(4), dpToPx(4), dpToPx(4));
        cardView.setLayoutParams(layoutParams);
        
        // Set card properties
        cardView.setCardBackgroundColor(ContextCompat.getColor(context, R.color.glass_surface));
        cardView.setCardElevation(dpToPx(4));
        cardView.setRadius(dpToPx(12));
        
        // Find views
        ImageView iconView = cardView.findViewById(R.id.gridItemIcon);
        TextView labelView = cardView.findViewById(R.id.gridItemLabel);
        
        // Set icon
        int iconSizePx = dpToPx(iconSizeDp);
        iconView.getLayoutParams().width = iconSizePx;
        iconView.getLayoutParams().height = iconSizePx;
        iconView.setImageResource(item.iconRes);
        iconView.setColorFilter(ContextCompat.getColor(context, android.R.color.white));
        
        // Set label
        labelView.setText(item.label);
        
        // Set click listener
        cardView.setOnClickListener(v -> {
            if (onItemClickListener != null) {
                onItemClickListener.onItemClick(item.action);
            }
            
            // Add click animation
            v.animate()
                .scaleX(0.95f)
                .scaleY(0.95f)
                .setDuration(100)
                .withEndAction(() -> {
                    v.animate()
                        .scaleX(1.0f)
                        .scaleY(1.0f)
                        .setDuration(100)
                        .start();
                })
                .start();
        });
        
        return cardView;
    }
    
    /**
     * Update grid with custom icon size
     */
    public void updateIconSize(int iconSizeDp) {
        preferences.edit().putInt(KEY_ICON_SIZE, iconSizeDp).apply();
        setupQuickAccessGrid();
        Log.d(TAG, "Icon size updated to: " + iconSizeDp + "dp");
    }
    
    /**
     * Update grid column count
     */
    public void updateGridColumns(int columns) {
        preferences.edit().putInt(KEY_GRID_COLUMNS, columns).apply();
        setupQuickAccessGrid();
        Log.d(TAG, "Grid columns updated to: " + columns);
    }
    
    /**
     * Get current icon size from preferences
     */
    public int getIconSize() {
        return preferences.getInt(KEY_ICON_SIZE, DEFAULT_ICON_SIZE);
    }
    
    /**
     * Get current grid columns from preferences
     */
    public int getGridColumns() {
        return preferences.getInt(KEY_GRID_COLUMNS, DEFAULT_GRID_COLUMNS);
    }
    
    /**
     * Convert dp to pixels
     */
    private int dpToPx(int dp) {
        float density = context.getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
    }
    
    /**
     * Add custom app shortcut to grid
     */
    public void addCustomShortcut(String packageName, String label) {
        try {
            // This method can be extended to add custom app shortcuts
            // For now, we'll use the predefined quick access items
            Log.d(TAG, "Custom shortcut support not implemented yet: " + packageName);
        } catch (Exception e) {
            Log.e(TAG, "Error adding custom shortcut", e);
        }
    }
    
    /**
     * Refresh grid layout
     */
    public void refreshGrid() {
        setupQuickAccessGrid();
    }
    
    /**
     * Quick access item data class
     */
    private static class QuickAccessItem {
        final String label;
        final int iconRes;
        final String action;
        
        QuickAccessItem(String label, int iconRes, String action) {
            this.label = label;
            this.iconRes = iconRes;
            this.action = action;
        }
    }
}
