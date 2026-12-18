package com.example.brahmastra.models;

import android.graphics.drawable.Drawable;

/**
 * Model class for storing app information in the app drawer
 */
public class AppInfo {
    private String packageName;
    private String appName;
    private Drawable appIcon;

    /**
     * Constructor for AppInfo
     *
     * @param packageName The package name of the app (e.g., "com.example.app")
     * @param appName The display name of the app
     * @param appIcon The app icon drawable
     */
    public AppInfo(String packageName, String appName, Drawable appIcon) {
        this.packageName = packageName;
        this.appName = appName;
        this.appIcon = appIcon;
    }

    /**
     * Get the package name of the app
     * @return The package name
     */
    public String getPackageName() {
        return packageName;
    }

    /**
     * Get the display name of the app
     * @return The app name
     */
    public String getAppName() {
        return appName;
    }

    /**
     * Get the app icon drawable
     * @return The app icon
     */
    public Drawable getAppIcon() {
        return appIcon;
    }
    
    /**
     * Get the display name of the app (alias for getAppName for compatibility)
     * @return The app name
     */
    public String getLabel() {
        return appName;
    }
    
    /**
     * Get the app icon drawable (alias for getAppIcon for compatibility)
     * @return The app icon
     */
    public Drawable getIcon() {
        return appIcon;
    }
}
