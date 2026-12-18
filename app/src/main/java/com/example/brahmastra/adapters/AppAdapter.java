package com.example.brahmastra.adapters;

import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.brahmastra.R;
import com.example.brahmastra.models.AppInfo;

import java.util.List;
import java.util.ArrayList;

/**
 * Adapter for displaying app icons and names in a RecyclerView
 */
public class AppAdapter extends RecyclerView.Adapter<AppAdapter.AppViewHolder> {
    private static final String TAG = "AppAdapter";
    private List<AppInfo> appList;
    private OnAppClickListener listener;
    
    /**
     * Interface for handling app click events
     */
    public interface OnAppClickListener {
        void onAppClick(String packageName);
    }
    
    /**
     * Constructor for AppAdapter
     * @param appList The list of apps to display
     * @param listener The click listener
     */
    public AppAdapter(List<AppInfo> appList, OnAppClickListener listener) {
        this.appList = appList != null ? appList : new ArrayList<>();
        this.listener = listener;
    }
    
    /**
     * Updates the app list with new data
     * @param newAppList The new list of apps
     */
    public void updateApps(List<AppInfo> newAppList) {
        this.appList = newAppList != null ? newAppList : new ArrayList<>();
        notifyDataSetChanged();
    }
    @NonNull
    @Override
    public AppViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        try {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_app, parent, false);
            return new AppViewHolder(view);
        } catch (Exception e) {
            Log.e(TAG, "Error creating view holder", e);
            // Fallback - create an empty view to avoid crashes
            View emptyView = new View(parent.getContext());
            emptyView.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            return new AppViewHolder(emptyView);
        }
    }
    
    @Override
    public void onBindViewHolder(@NonNull AppViewHolder holder, int position) {
        try {
            if (position < 0 || position >= appList.size()) {
                Log.e(TAG, "Invalid position: " + position + ", list size: " + appList.size());
                return;
            }
            
            AppInfo app = appList.get(position);
            
            if (app != null) {
                // Set app name
                if (holder.appNameTextView != null) {
                    holder.appNameTextView.setText(app.getAppName());
                    Log.d(TAG, "Setting app name: " + app.getAppName() + " for position " + position);
                }
                
                // Set app icon
                if (holder.appIconImageView != null) {
                    Drawable iconDrawable = app.getAppIcon();
                    
                    if (iconDrawable != null) {
                        Log.d(TAG, "Setting app icon from AppInfo for " + app.getAppName());
                        holder.appIconImageView.setImageDrawable(iconDrawable);
                    } else {
                        Log.w(TAG, "App icon is null for " + app.getAppName() + ", using fallback");
                        
                        // Use ic_apps as fallback
                        try {
                            Context context = holder.itemView.getContext();
                            Drawable appsIcon = ContextCompat.getDrawable(context, R.drawable.ic_apps);
                            if (appsIcon != null) {
                                Log.d(TAG, "Using ic_apps for " + app.getAppName());
                                holder.appIconImageView.setImageDrawable(appsIcon);
                            } else {
                                // Use ic_launcher_foreground as fallback
                                Drawable foreground = ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground);
                                if (foreground != null) {
                                    Log.d(TAG, "Using ic_launcher_foreground for " + app.getAppName());
                                    holder.appIconImageView.setImageDrawable(foreground);
                                } else {
                                    // Final fallback - colored square
                                    Log.d(TAG, "Using colored square for " + app.getAppName());
                                    holder.appIconImageView.setImageDrawable(new ColorDrawable(0xFF5C6BC0));
                                }
                            }
                        } catch (Exception e) {
                            Log.e(TAG, "Error setting fallback icon", e);
                            holder.appIconImageView.setImageDrawable(new ColorDrawable(0xFF5C6BC0));
                        }
                    }
                    
                    // Ensure proper scaling and visibility of the icon
                    holder.appIconImageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    holder.appIconImageView.setVisibility(View.VISIBLE);
                }
                
                // Set click listener
                if (holder.itemView != null) {
                    holder.itemView.setOnClickListener(v -> {
                        if (listener != null) {
                            listener.onAppClick(app.getPackageName());
                        }
                    });
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error binding view holder at position " + position, e);
        }
    }
    
    @Override
    public int getItemCount() {
        return appList != null ? appList.size() : 0;
    }
    
    /**
     * ViewHolder for app items
     */
    static class AppViewHolder extends RecyclerView.ViewHolder {
        TextView appNameTextView;
        ImageView appIconImageView;
        
        AppViewHolder(@NonNull View itemView) {
            super(itemView);
            try {
                appNameTextView = itemView.findViewById(R.id.appNameTextView);
                appIconImageView = itemView.findViewById(R.id.appIconImageView);
            } catch (Exception e) {
                Log.e(TAG, "Error initializing ViewHolder views", e);
            }
        }
    }
    
    /**
     * Clears all resources held by this adapter
     * This is called when the activity is being destroyed to prevent memory leaks
     */
    public void clearResources() {
        // Release any references
        if (appList != null) {
            appList.clear();
        }
        listener = null;
    }
} 