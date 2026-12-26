package com.example.brahmastra.views;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.R;
import com.example.brahmastra.utils.MonetColorScheme;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.Locale;

/**
 * In-process Material 3 Device Health & Kiosk Status widget.
 * Displays live battery %, Wi-Fi & Bluetooth policy states, Lock Protector badge,
 * and free internal storage bar without requiring AppWidgetHost.
 */
public class DeviceHealthWidgetView extends FrameLayout {

    private MaterialCardView rootCard;
    private MaterialCardView batteryCard;
    private MaterialCardView wifiCard;
    private MaterialCardView btCard;
    private MaterialCardView lockCard;
    private TextView batteryChip;
    private TextView wifiChip;
    private TextView btChip;
    private TextView lockChip;
    private TextView storageText;
    private LinearProgressIndicator storageBar;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refreshRunnable = new Runnable() {
        @Override
        public void run() {
            refreshStatus();
            handler.postDelayed(this, 60_000L);
        }
    };

    public DeviceHealthWidgetView(Context context) {
        super(context);
        init(context);
    }

    public DeviceHealthWidgetView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public DeviceHealthWidgetView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        LayoutInflater.from(context).inflate(R.layout.widget_device_health, this, true);
        rootCard = findViewById(R.id.deviceHealthCard);
        batteryCard = findViewById(R.id.deviceHealthBatteryCard);
        wifiCard = findViewById(R.id.deviceHealthWifiCard);
        btCard = findViewById(R.id.deviceHealthBtCard);
        lockCard = findViewById(R.id.deviceHealthLockCard);
        batteryChip = findViewById(R.id.deviceHealthBatteryChip);
        wifiChip = findViewById(R.id.deviceHealthWifiChip);
        btChip = findViewById(R.id.deviceHealthBtChip);
        lockChip = findViewById(R.id.deviceHealthLockChip);
        storageText = findViewById(R.id.deviceHealthStorageText);
        storageBar = findViewById(R.id.deviceHealthStorageBar);

        setOnClickListener(v -> refreshStatus());
        refreshThemeColors();
        refreshStatus();
    }

    public void refreshThemeColors() {
        Context ctx = getContext();
        if (ctx == null) return;
        MonetColorScheme scheme = MonetColorScheme.fromPreferences(ctx);
        if (rootCard != null) {
            rootCard.setCardBackgroundColor(scheme.surfaceContainer);
            rootCard.setStrokeColor(scheme.outlineVariant);
        }
        applyChipCardColors(batteryCard, batteryChip, scheme.primaryContainer, scheme.onPrimaryContainer);
        applyChipCardColors(wifiCard, wifiChip, scheme.secondaryContainer, scheme.onSecondaryContainer);
        applyChipCardColors(btCard, btChip, scheme.secondaryContainer, scheme.onSecondaryContainer);
        applyChipCardColors(lockCard, lockChip, scheme.primaryContainer, scheme.onPrimaryContainer);
        if (storageText != null) {
            storageText.setTextColor(scheme.onSurfaceVariant);
        }
        if (storageBar != null) {
            storageBar.setIndicatorColor(scheme.primary);
            storageBar.setTrackColor(scheme.surfaceContainerHighest);
        }
    }

    private static void applyChipCardColors(@Nullable MaterialCardView card,
                                            @Nullable TextView label,
                                            int bgColor,
                                            int fgColor) {
        if (card != null) {
            card.setCardBackgroundColor(bgColor);
            card.setStrokeWidth(0);
        }
        if (label != null) {
            label.setBackgroundTintList(null);
            label.setTextColor(fgColor);
        }
    }

    public void refreshStatus() {
        Context ctx = getContext();
        if (ctx == null) {
            return;
        }
        SharedPreferences prefs = ctx.getSharedPreferences(AppConfig.PREF_NAME, Context.MODE_PRIVATE);

        // Battery
        if (batteryChip != null) {
            Intent status = null;
            try {
                status = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            } catch (Exception ignored) {
            }
            if (status != null) {
                int level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                int plugged = status.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                int pct = (level >= 0 && scale > 0) ? Math.round((level * 100f) / scale) : 0;
                boolean charging = plugged == BatteryManager.BATTERY_STATUS_CHARGING
                        || plugged == BatteryManager.BATTERY_STATUS_FULL;
                batteryChip.setText(pct + "% • " + (charging ? "Charging" : "Battery"));
            } else {
                batteryChip.setText("Battery OK");
            }
        }

        // Wi-Fi status + policy
        if (wifiChip != null) {
            boolean allowWifi = prefs.getBoolean(AppConfig.KEY_ALLOW_USER_WIFI, false);
            boolean wifiConnected = isWifiConnected(ctx);
            if (!allowWifi) {
                wifiChip.setText("Wi-Fi: Locked");
            } else {
                wifiChip.setText(wifiConnected ? "Wi-Fi: Online" : "Wi-Fi: Ready");
            }
        }

        // Bluetooth policy
        if (btChip != null) {
            boolean allowBt = prefs.getBoolean(AppConfig.KEY_ALLOW_USER_BLUETOOTH, false);
            btChip.setText(allowBt ? "BT: Allowed" : "BT: Restricted");
        }

        // Lock Screen Protector
        if (lockChip != null) {
            boolean lockGuard = prefs.getBoolean(AppConfig.KEY_LOCK_PROTECTOR_ENABLED, true);
            lockChip.setText(lockGuard ? "Guard: Active" : "Guard: Off");
        }

        // Storage
        try {
            StatFs statFs = new StatFs(Environment.getDataDirectory().getPath());
            long totalBytes = statFs.getTotalBytes();
            long availBytes = statFs.getAvailableBytes();
            double availGb = availBytes / (1024.0 * 1024.0 * 1024.0);
            int usedPercent = totalBytes > 0
                    ? (int) Math.round(((double) (totalBytes - availBytes) / totalBytes) * 100.0)
                    : 0;
            if (storageText != null) {
                storageText.setText(String.format(Locale.US, "%.1f GB free", availGb));
            }
            if (storageBar != null) {
                storageBar.setProgress(Math.max(0, Math.min(100, usedPercent)));
            }
        } catch (Exception e) {
            if (storageText != null) {
                storageText.setText("Storage OK");
            }
        }
    }

    private static boolean isWifiConnected(@NonNull Context context) {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            Network net = cm.getActiveNetwork();
            if (net == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(net);
            return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        } catch (Exception ignored) {
            return false;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        handler.removeCallbacks(refreshRunnable);
        handler.postDelayed(refreshRunnable, 60_000L);
        refreshStatus();
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(refreshRunnable);
        super.onDetachedFromWindow();
    }
}
