package com.example.brahmastra.sheets;

import android.content.Context;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;

import com.example.brahmastra.R;
import com.example.brahmastra.utils.LauncherPreferences;
import com.example.brahmastra.utils.SessionManager;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.materialswitch.MaterialSwitch;

/**
 * Pixel-style Home Screen long-press modal bottom sheet.
 * Provides quick access to Wallpaper & style, Widgets, Customize home tiles,
 * and inline Home settings (labels, Grid & Motion shortcut, Admin Panel, Admin-gated Sign Out).
 */
public class HomeOptionsBottomSheet extends BottomSheetDialog {

    public interface HomeOptionsListener {
        void onOpenWallpaperStyle();
        void onOpenApps();
        void onOpenWidgets();
        void onCustomizeHomeTiles();
        void onShowHomeLabelsChanged(boolean showLabels);
        void onOpenAdminDashboard();
        void onSignOutRequested();
    }

    private final HomeOptionsListener listener;

    public HomeOptionsBottomSheet(@NonNull Context context, @NonNull HomeOptionsListener listener) {
        super(context, R.style.ThemeOverlay_Brahmastra_BottomSheetDialog);
        this.listener = listener;
    }

    public static HomeOptionsBottomSheet show(@NonNull Context context, @NonNull HomeOptionsListener listener) {
        if (context instanceof android.app.Activity) {
            android.app.Activity act = (android.app.Activity) context;
            if (act.isFinishing() || act.isDestroyed()) {
                return null;
            }
        }
        HomeOptionsBottomSheet sheet = new HomeOptionsBottomSheet(context, listener);
        sheet.show();
        return sheet;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.bottom_sheet_home_options);

        View optionWallpaperStyle = findViewById(R.id.optionWallpaperStyle);
        View optionOpenApps = findViewById(R.id.optionOpenApps);
        View optionWidgets = findViewById(R.id.optionWidgets);
        View optionCustomizeTiles = findViewById(R.id.optionCustomizeTiles);
        View optionHomeSettings = findViewById(R.id.optionHomeSettings);
        LinearLayout settingsSection = findViewById(R.id.homeSettingsExpandedSection);
        MaterialSwitch switchHomeLabels = findViewById(R.id.switchHomeLabels);
        View btnOpenStyleDetails = findViewById(R.id.btnHomeOpenStyleDetails);
        View btnAdminDashboard = findViewById(R.id.btnHomeAdminDashboard);
        View btnSignOut = findViewById(R.id.btnHomeSignOut);

        if (optionWallpaperStyle != null) {
            optionWallpaperStyle.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                dismiss();
                listener.onOpenWallpaperStyle();
            });
        }

        if (optionOpenApps != null) {
            optionOpenApps.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                dismiss();
                if (listener != null) {
                    listener.onOpenApps();
                }
            });
        }

        if (optionWidgets != null) {
            optionWidgets.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                dismiss();
                listener.onOpenWidgets();
            });
        }

        if (optionCustomizeTiles != null) {
            optionCustomizeTiles.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                dismiss();
                listener.onCustomizeHomeTiles();
            });
        }

        if (optionHomeSettings != null && settingsSection != null) {
            optionHomeSettings.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                boolean show = settingsSection.getVisibility() != View.VISIBLE;
                settingsSection.setVisibility(show ? View.VISIBLE : View.GONE);
            });
        }

        if (switchHomeLabels != null) {
            LauncherPreferences prefs = LauncherPreferences.getInstance(getContext());
            switchHomeLabels.setChecked(prefs.isShowHomeLabels());
            switchHomeLabels.setOnCheckedChangeListener((buttonView, isChecked) -> {
                buttonView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                prefs.setShowHomeLabels(isChecked);
                listener.onShowHomeLabelsChanged(isChecked);
            });
        }

        if (btnOpenStyleDetails != null) {
            btnOpenStyleDetails.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                dismiss();
                listener.onOpenWallpaperStyle();
            });
        }

        boolean isAdmin = false;
        try {
            isAdmin = SessionManager.getInstance(getContext()).isAdmin();
        } catch (Exception ignored) {
        }
        if (btnAdminDashboard != null) {
            btnAdminDashboard.setVisibility(isAdmin ? View.VISIBLE : View.GONE);
            btnAdminDashboard.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                dismiss();
                listener.onOpenAdminDashboard();
            });
        }

        if (btnSignOut != null) {
            btnSignOut.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                dismiss();
                listener.onSignOutRequested();
            });
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        FrameLayout bottomSheet = findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if (bottomSheet != null) {
            bottomSheet.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(bottomSheet);
            behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            behavior.setSkipCollapsed(true);
        }
    }
}
