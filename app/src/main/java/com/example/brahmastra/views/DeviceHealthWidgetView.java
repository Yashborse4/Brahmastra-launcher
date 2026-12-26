package com.example.brahmastra.views;

import android.content.BroadcastReceiver;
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
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.transition.AutoTransition;
import androidx.transition.TransitionManager;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.R;
import com.example.brahmastra.managers.SystemControlManager;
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
    private LinearLayout detailsContainer;
    private ImageView expandChevron;
    private boolean expanded = false;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean radioReceiverRegistered = false;
    private final BroadcastReceiver radioPolicyReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshStatus();
        }
    };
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
        detailsContainer = findViewById(R.id.deviceHealthDetailsContainer);
        expandChevron = findViewById(R.id.deviceHealthExpandChevron);

        if (rootCard != null) {
            rootCard.setOnClickListener(v -> toggleExpanded());
        } else {
            setOnClickListener(v -> toggleExpanded());
        }
        refreshThemeColors();
        refreshStatus();
    }

    private void toggleExpanded() {
        expanded = !expanded;
        if (detailsContainer != null) {
            if (rootCard != null) {
                AutoTransition transition = new AutoTransition();
                transition.setDuration(180L);
                TransitionManager.beginDelayedTransition(rootCard, transition);
            }
            detailsContainer.setVisibility(expanded ? View.VISIBLE : View.GONE);
        }
        if (expandChevron != null) {
            expandChevron.animate()
                    .rotation(expanded ? 90f : 270f)
                    .setDuration(180L)
                    .start();
        }
        if (expanded) {
            refreshStatus();
        }
    }

    public void refreshThemeColors() {
        Context ctx = getContext();
        if (ctx == null) return;
        MonetColorScheme scheme = MonetColorScheme.fromPreferences(ctx);
        if (rootCard != null) {
            com.example.brahmastra.utils.LauncherPreferences prefs =
                    com.example.brahmastra.utils.LauncherPreferences.getInstance(ctx);
            com.example.brahmastra.utils.WidgetStyleHelper.applyWidgetSurface(
                    rootCard, scheme, prefs.getWidgetSurface(), prefs.getWidgetCornerRadius());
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
        if (expandChevron != null) {
            expandChevron.setImageTintList(ColorStateList.valueOf(scheme.onSurfaceVariant));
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

        // Live Wi-Fi & Bluetooth policy + hardware enforcement status
        MonetColorScheme scheme = MonetColorScheme.fromPreferences(ctx);
        SystemControlManager.EnforcementSnapshot snapshot = SystemControlManager.getCurrentSnapshot(ctx);

        int errorBg = com.example.brahmastra.utils.ThemeHelper.resolveColorAttr(
                ctx, com.google.android.material.R.attr.colorErrorContainer,
                scheme.isDark ? 0xFF93000A : 0xFFFFDAD6);
        int errorFg = com.example.brahmastra.utils.ThemeHelper.resolveColorAttr(
                ctx, com.google.android.material.R.attr.colorOnErrorContainer,
                scheme.isDark ? 0xFFFFDAD6 : 0xFF410002);

        if (wifiChip != null) {
            if (snapshot.wifiState == SystemControlManager.EnforcementState.VIOLATION_RADIO_ON) {
                wifiChip.setText("Wi-Fi: ON (!)");
                applyChipCardColors(wifiCard, wifiChip, errorBg, errorFg);
            } else if (snapshot.wifiState == SystemControlManager.EnforcementState.LOCKED_OS_ENFORCED) {
                wifiChip.setText("Wi-Fi: Locked");
                applyChipCardColors(wifiCard, wifiChip, scheme.secondaryContainer, scheme.onSecondaryContainer);
            } else {
                boolean wifiConnected = isWifiConnected(ctx);
                wifiChip.setText(wifiConnected ? "Wi-Fi: Online" : "Wi-Fi: Ready");
                applyChipCardColors(wifiCard, wifiChip, scheme.secondaryContainer, scheme.onSecondaryContainer);
            }
        }

        if (btChip != null) {
            if (snapshot.bluetoothState == SystemControlManager.EnforcementState.VIOLATION_RADIO_ON) {
                btChip.setText("BT: ON (!)");
                applyChipCardColors(btCard, btChip, errorBg, errorFg);
            } else if (snapshot.bluetoothState == SystemControlManager.EnforcementState.PERMISSION_MISSING) {
                btChip.setText("BT: No Perm");
                applyChipCardColors(btCard, btChip, errorBg, errorFg);
            } else if (snapshot.bluetoothState == SystemControlManager.EnforcementState.LOCKED_OS_ENFORCED) {
                btChip.setText("BT: Restricted");
                applyChipCardColors(btCard, btChip, scheme.secondaryContainer, scheme.onSecondaryContainer);
            } else {
                btChip.setText("BT: Allowed");
                applyChipCardColors(btCard, btChip, scheme.secondaryContainer, scheme.onSecondaryContainer);
            }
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
        if (!radioReceiverRegistered) {
            try {
                IntentFilter filter = new IntentFilter(AppConfig.ACTION_RADIO_POLICY_CHANGED);
                ContextCompat.registerReceiver(getContext(), radioPolicyReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
                radioReceiverRegistered = true;
            } catch (Exception ignored) {
            }
        }
        handler.removeCallbacks(refreshRunnable);
        handler.postDelayed(refreshRunnable, 60_000L);
        refreshStatus();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (radioReceiverRegistered) {
            try {
                getContext().unregisterReceiver(radioPolicyReceiver);
            } catch (Exception ignored) {
            }
            radioReceiverRegistered = false;
        }
        handler.removeCallbacks(refreshRunnable);
        super.onDetachedFromWindow();
    }
}
