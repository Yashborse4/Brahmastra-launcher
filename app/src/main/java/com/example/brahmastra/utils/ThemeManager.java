package com.example.brahmastra.utils;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;

import com.example.brahmastra.R;

public class ThemeManager {
    
    private static final String THEME_PREFS = "theme_preferences";
    private static final String KEY_THEME_MODE = "theme_mode";
    private static final String KEY_AUTO_THEME = "auto_theme";
    private static final String KEY_ACCENT_COLOR = "accent_color";
    
    public static final int THEME_LIGHT = 0;
    public static final int THEME_DARK = 1;
    public static final int THEME_AUTO = 2;
    
    private static ThemeManager instance;
    private Context context;
    private SharedPreferences preferences;
    private ThemeChangeListener themeChangeListener;
    
    public interface ThemeChangeListener {
        void onThemeChanged(int newTheme, boolean isDark);
    }
    
    public static ThemeManager getInstance(Context context) {
        if (instance == null) {
            instance = new ThemeManager(context.getApplicationContext());
        }
        return instance;
    }
    
    private ThemeManager(Context context) {
        this.context = context;
        this.preferences = context.getSharedPreferences(THEME_PREFS, Context.MODE_PRIVATE);
        applyTheme();
    }
    
    /**
     * Sets the theme change listener
     */
    public void setThemeChangeListener(ThemeChangeListener listener) {
        this.themeChangeListener = listener;
    }
    
    /**
     * Gets the current theme mode
     */
    public int getCurrentTheme() {
        return preferences.getInt(KEY_THEME_MODE, THEME_AUTO);
    }
    
    /**
     * Checks if current theme is dark
     */
    public boolean isDarkTheme() {
        int currentTheme = getCurrentTheme();
        if (currentTheme == THEME_AUTO) {
            int nightModeFlags = context.getResources().getConfiguration().uiMode 
                    & Configuration.UI_MODE_NIGHT_MASK;
            return nightModeFlags == Configuration.UI_MODE_NIGHT_YES;
        }
        return currentTheme == THEME_DARK;
    }
    
    /**
     * Sets the theme with smooth animation
     */
    public void setTheme(int theme, Activity activity, ViewGroup rootView) {
        if (theme == getCurrentTheme()) {
            return; // No change needed
        }
        
        boolean willBeDark = (theme == THEME_DARK) || 
                           (theme == THEME_AUTO && isSystemDarkTheme());
        
        // Save theme preference
        preferences.edit().putInt(KEY_THEME_MODE, theme).apply();
        
        // Animate theme transition
        if (rootView != null) {
            AdvancedAnimationUtils.animateThemeTransition(rootView, willBeDark, () -> {
                // Apply the new theme
                applyTheme();
                
                // Recreate activity for theme change
                if (activity != null) {
                    activity.recreate();
                }
                
                // Notify listener
                if (themeChangeListener != null) {
                    themeChangeListener.onThemeChanged(theme, willBeDark);
                }
            });
        } else {
            // Apply theme without animation
            applyTheme();
            if (activity != null) {
                activity.recreate();
            }
            if (themeChangeListener != null) {
                themeChangeListener.onThemeChanged(theme, willBeDark);
            }
        }
    }
    
    /**
     * Toggles between light and dark theme
     */
    public void toggleTheme(Activity activity, ViewGroup rootView) {
        int currentTheme = getCurrentTheme();
        int newTheme;
        
        if (currentTheme == THEME_AUTO) {
            // If auto, switch to opposite of current system theme
            newTheme = isSystemDarkTheme() ? THEME_LIGHT : THEME_DARK;
        } else {
            // Toggle between light and dark
            newTheme = (currentTheme == THEME_LIGHT) ? THEME_DARK : THEME_LIGHT;
        }
        
        setTheme(newTheme, activity, rootView);
    }
    
    /**
     * Applies the current theme setting
     */
    private void applyTheme() {
        int theme = getCurrentTheme();
        
        switch (theme) {
            case THEME_LIGHT:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
                break;
            case THEME_DARK:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
                break;
            case THEME_AUTO:
            default:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
                break;
        }
    }
    
    /**
     * Checks if system is in dark theme
     */
    private boolean isSystemDarkTheme() {
        int nightModeFlags = context.getResources().getConfiguration().uiMode 
                & Configuration.UI_MODE_NIGHT_MASK;
        return nightModeFlags == Configuration.UI_MODE_NIGHT_YES;
    }
    
    /**
     * Gets theme-appropriate color
     */
    public int getThemeColor(int lightColorRes, int darkColorRes) {
        if (isDarkTheme()) {
            return ContextCompat.getColor(context, darkColorRes);
        } else {
            return ContextCompat.getColor(context, lightColorRes);
        }
    }
    
    /**
     * Gets surface color for current theme
     */
    public int getSurfaceColor() {
        return ContextCompat.getColor(context, R.color.surface);
    }
    
    /**
     * Gets primary color for current theme
     */
    public int getPrimaryColor() {
        return ContextCompat.getColor(context, R.color.primary);
    }
    
    /**
     * Gets accent color for current theme
     */
    public int getAccentColor() {
        return ContextCompat.getColor(context, R.color.accent);
    }
    
    /**
     * Applies theme-aware animations to views
     */
    public void applyThemeAwareAnimations(ViewGroup viewGroup) {
        if (viewGroup == null) return;
        
        boolean isDark = isDarkTheme();
        
        // Apply glow effects to key UI elements
        for (int i = 0; i < viewGroup.getChildCount(); i++) {
            View child = viewGroup.getChildAt(i);
            
            if (child.getId() == R.id.timeDisplay) {
                // Add subtle glow to time display
                AdvancedAnimationUtils.animateGlowEffect(child, 
                    getThemeColor(R.color.primary, R.color.neon_accent), isDark);
            } else if (child.getId() == R.id.dockContainer) {
                // Add elegant shimmer to dock
                AdvancedAnimationUtils.animateShimmerEffect(child, isDark);
            }
            
            // Recursively apply to child views
            if (child instanceof ViewGroup) {
                applyThemeAwareAnimations((ViewGroup) child);
            }
        }
    }
    
    /**
     * Removes theme-aware animations
     */
    public void removeThemeAwareAnimations(ViewGroup viewGroup) {
        if (viewGroup == null) return;
        
        for (int i = 0; i < viewGroup.getChildCount(); i++) {
            View child = viewGroup.getChildAt(i);
            
            AdvancedAnimationUtils.stopGlowEffect(child);
            AdvancedAnimationUtils.stopShimmerEffect(child);
            AdvancedAnimationUtils.stopPulseEffect(child);
            
            if (child instanceof ViewGroup) {
                removeThemeAwareAnimations((ViewGroup) child);
            }
        }
    }
    
    /**
     * Creates theme transition with staggered view animations
     */
    public void animateThemeTransitionWithStagger(ViewGroup rootView, View[] views, 
                                                 boolean toDarkTheme, Runnable onComplete) {
        
        // First, fade out all views
        for (int i = 0; i < views.length; i++) {
            View view = views[i];
            view.animate()
                .alpha(0.3f)
                .scaleX(0.95f)
                .scaleY(0.95f)
                .setDuration(AdvancedAnimationUtils.DURATION_FAST)
                .setStartDelay(i * 50L)
                .start();
        }
        
        // After fade out, apply theme change and animate back in
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            // Theme change happens here
            if (onComplete != null) {
                onComplete.run();
            }
            
            // Animate views back in with theme-aware animations
            AdvancedAnimationUtils.animateWaveEffect(views, 100, 50);
        }, AdvancedAnimationUtils.DURATION_FAST + (views.length * 50L));
    }
    
    /**
     * Gets theme name as string
     */
    public String getThemeName() {
        switch (getCurrentTheme()) {
            case THEME_LIGHT:
                return "Light Theme";
            case THEME_DARK:
                return "Dark Theme";
            case THEME_AUTO:
            default:
                return "Auto Theme";
        }
    }
    
    /**
     * Gets theme name for display
     */
    public String getThemeName(int theme) {
        switch (theme) {
            case THEME_LIGHT:
                return "Light";
            case THEME_DARK:
                return "Dark";
            case THEME_AUTO:
            default:
                return "Auto";
        }
    }
}