package com.example.brahmastra.sheets;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.R;
import com.example.brahmastra.models.AppInfo;
import com.example.brahmastra.utils.IconCache;
import com.example.brahmastra.utils.IconShapeHelper;
import com.example.brahmastra.utils.LauncherPreferences;
import com.example.brahmastra.utils.ThemedIconHelper;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

/**
 * Kiosk-safe App Long-Press Context Bottom Sheet.
 * Supports Pin/Unpin Home, Add/Remove Dock (max 5 slots), in-app M3 App Info card,
 * and Admin-gated System App Info without ever exposing Uninstall or raw Settings to non-admins.
 */
public class AppContextBottomSheet extends BottomSheetDialog {

    public interface AppContextListener {
        void onPinStateChanged(@NonNull AppInfo appInfo, boolean isPinnedToHome);
        void onDockStateChanged(@NonNull AppInfo appInfo, boolean isInDock);
        void onRequestSystemAppInfo(@NonNull AppInfo appInfo);
    }

    private final AppInfo appInfo;
    @Nullable
    private final AppContextListener listener;

    public AppContextBottomSheet(
            @NonNull Context context,
            @NonNull AppInfo appInfo,
            @Nullable AppContextListener listener) {
        super(context, R.style.ThemeOverlay_Brahmastra_BottomSheetDialog);
        this.appInfo = appInfo;
        this.listener = listener;
    }

    public static AppContextBottomSheet show(
            @NonNull Context context,
            @NonNull AppInfo appInfo,
            @Nullable AppContextListener listener) {
        if (context instanceof android.app.Activity) {
            android.app.Activity act = (android.app.Activity) context;
            if (act.isFinishing() || act.isDestroyed()) {
                return null;
            }
        }
        AppContextBottomSheet sheet = new AppContextBottomSheet(context, appInfo, listener);
        sheet.show();
        return sheet;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.bottom_sheet_app_context);

        Context ctx = getContext();
        LauncherPreferences prefs = LauncherPreferences.getInstance(ctx);
        String pkg = appInfo.getPackageName();

        FrameLayout iconContainer = findViewById(R.id.contextIconContainer);
        ImageView appIcon = findViewById(R.id.contextAppIcon);
        TextView appName = findViewById(R.id.contextAppName);
        TextView packageNameView = findViewById(R.id.contextPackageName);

        View actionPinHome = findViewById(R.id.actionPinHome);
        TextView actionPinHomeText = findViewById(R.id.actionPinHomeText);
        View actionToggleDock = findViewById(R.id.actionToggleDock);
        TextView actionToggleDockText = findViewById(R.id.actionToggleDockText);
        View actionAppInfo = findViewById(R.id.actionAppInfo);
        LinearLayout inAppInfoSection = findViewById(R.id.inAppInfoSection);
        TextView infoVersionText = findViewById(R.id.infoVersionText);
        TextView infoKioskStatusText = findViewById(R.id.infoKioskStatusText);
        View btnSystemAppInfo = findViewById(R.id.btnSystemAppInfoAdmin);

        if (iconContainer != null) {
            IconShapeHelper.applyIconShape(iconContainer);
        }
        if (appIcon != null) {
            Drawable raw = IconCache.get(pkg);
            if (raw == null) raw = appInfo.getIcon();
            Drawable display = ThemedIconHelper.getThemedOrStandardIcon(ctx, pkg, raw);
            if (display != null) {
                appIcon.setImageDrawable(display);
            } else {
                appIcon.setImageResource(R.drawable.ic_default_app);
            }
        }
        if (appName != null) {
            appName.setText(appInfo.getLabel());
        }
        if (packageNameView != null) {
            packageNameView.setText(pkg);
        }

        boolean allowed = AppConfig.isAppAllowed(ctx, pkg);
        boolean pinnedHome = prefs.isPinnedToHome(pkg);
        boolean inDock = prefs.isInDock(pkg);

        if (actionPinHomeText != null) {
            actionPinHomeText.setText(pinnedHome ? "Unpin from Home" : "Pin to Home");
        }
        if (actionPinHome != null) {
            actionPinHome.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                if (!allowed) {
                    Toast.makeText(ctx, "App is not allowed by Administrator", Toast.LENGTH_SHORT).show();
                    dismiss();
                    return;
                }
                boolean nowPinned = !pinnedHome;
                if (nowPinned) {
                    prefs.addHomeTilePackage(pkg);
                    Toast.makeText(ctx, "Pinned " + appInfo.getLabel() + " to Home", Toast.LENGTH_SHORT).show();
                } else {
                    prefs.removeHomeTilePackage(pkg);
                    Toast.makeText(ctx, "Unpinned " + appInfo.getLabel() + " from Home", Toast.LENGTH_SHORT).show();
                }
                if (listener != null) {
                    listener.onPinStateChanged(appInfo, nowPinned);
                }
                dismiss();
            });
        }

        if (actionToggleDockText != null) {
            actionToggleDockText.setText(inDock ? "Remove from Dock" : "Add to Dock");
        }
        if (actionToggleDock != null) {
            actionToggleDock.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                if (!allowed) {
                    Toast.makeText(ctx, "App is not allowed by Administrator", Toast.LENGTH_SHORT).show();
                    dismiss();
                    return;
                }
                if (inDock) {
                    prefs.removeDockPackage(pkg);
                    Toast.makeText(ctx, "Removed from Dock", Toast.LENGTH_SHORT).show();
                    if (listener != null) {
                        listener.onDockStateChanged(appInfo, false);
                    }
                    dismiss();
                } else {
                    boolean added = prefs.addDockPackage(pkg);
                    if (added) {
                        Toast.makeText(ctx, "Added " + appInfo.getLabel() + " to Dock", Toast.LENGTH_SHORT).show();
                        if (listener != null) {
                            listener.onDockStateChanged(appInfo, true);
                        }
                        dismiss();
                    } else {
                        Toast.makeText(ctx,
                                "Dock is full (max " + LauncherPreferences.MAX_DOCK_SLOTS + " apps). Remove one first.",
                                Toast.LENGTH_SHORT).show();
                    }
                }
            });
        }

        // Populate in-app version & kiosk status
        populateInAppInfo(ctx, pkg, allowed, infoVersionText, infoKioskStatusText);

        if (actionAppInfo != null && inAppInfoSection != null) {
            actionAppInfo.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                boolean show = inAppInfoSection.getVisibility() != View.VISIBLE;
                inAppInfoSection.setVisibility(show ? View.VISIBLE : View.GONE);
            });
        }

        if (btnSystemAppInfo != null) {
            btnSystemAppInfo.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                dismiss();
                if (listener != null) {
                    listener.onRequestSystemAppInfo(appInfo);
                }
            });
        }
    }

    private void populateInAppInfo(
            @NonNull Context ctx,
            @NonNull String pkg,
            boolean allowed,
            @Nullable TextView versionText,
            @Nullable TextView kioskStatusText) {
        if (versionText != null) {
            try {
                PackageInfo pi = ctx.getPackageManager().getPackageInfo(pkg, 0);
                long versionCode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                        ? pi.getLongVersionCode()
                        : pi.versionCode;
                String vName = pi.versionName != null ? pi.versionName : "1.0";
                versionText.setText("Version " + vName + " (" + versionCode + ")");
            } catch (PackageManager.NameNotFoundException e) {
                versionText.setText("Version unavailable");
            }
        }
        if (kioskStatusText != null) {
            if (AppConfig.isShowAllAppsEnabled(ctx)) {
                kioskStatusText.setText("Kiosk Status: Allowed (Show All Apps Active)");
            } else {
                kioskStatusText.setText(allowed
                        ? "Kiosk Status: Allowed by Admin"
                        : "Kiosk Status: Restricted");
            }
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
