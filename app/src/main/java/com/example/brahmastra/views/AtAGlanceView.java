package com.example.brahmastra.views;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.R;
import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;
import com.example.brahmastra.utils.MonetColorScheme;
import com.example.brahmastra.utils.SessionManager;
import com.example.brahmastra.widgets.WidgetRegistry;
import com.google.android.material.card.MaterialCardView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Pixel At a Glance header widget.
 * Shows day/date, dynamic greeting + employee name, and a compact Kiosk Shield + battery/network pill.
 * Adapts wallpaper overlay text contrast for dark vs light wallpapers.
 */
public class AtAGlanceView extends LinearLayout {

    public static final String VARIANT_COMPACT = "compact";
    public static final String VARIANT_EXPRESSIVE = "expressive";

    public interface OnAtAGlanceActionListener {
        void onDateClicked();
        void onShieldClicked();
        void onLongPress();
    }

    private TextView dateText;
    private TextView greetingText;
    private MaterialCardView statusPill;
    private ImageView shieldIcon;
    private TextView microStatusText;

    private String variant = VARIANT_EXPRESSIVE;
    private boolean useLightOverlayText = true;
    private boolean showBatteryInPill = true;
    private OnAtAGlanceActionListener listener;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable minuteTicker = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 60_000L);
        }
    };

    public AtAGlanceView(Context context) {
        super(context);
        init(context);
    }

    public AtAGlanceView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public AtAGlanceView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        setOrientation(VERTICAL);
        LayoutInflater.from(context).inflate(R.layout.widget_at_a_glance, this, true);

        dateText = findViewById(R.id.atAGlanceDateText);
        greetingText = findViewById(R.id.atAGlanceGreetingText);
        statusPill = findViewById(R.id.atAGlanceStatusPill);
        shieldIcon = findViewById(R.id.atAGlanceShieldIcon);
        microStatusText = findViewById(R.id.atAGlanceMicroStatus);

        View dateGroup = findViewById(R.id.atAGlanceDateGroup);
        if (dateGroup != null) {
            dateGroup.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onDateClicked();
                }
            });
            dateGroup.setOnLongClickListener(v -> {
                if (listener != null) {
                    listener.onLongPress();
                    return true;
                }
                return false;
            });
        }

        if (statusPill != null) {
            statusPill.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onShieldClicked();
                }
            });
            statusPill.setOnLongClickListener(v -> {
                if (listener != null) {
                    listener.onLongPress();
                    return true;
                }
                return false;
            });
        }

        setOnLongClickListener(v -> {
            if (listener != null) {
                listener.onLongPress();
                return true;
            }
            return false;
        });

        refreshThemeColors();
        refresh();
    }

    public void refreshThemeColors() {
        Context ctx = getContext();
        if (ctx == null) return;
        MonetColorScheme scheme = MonetColorScheme.fromPreferences(ctx);
        if (statusPill != null) {
            statusPill.setCardBackgroundColor(scheme.primaryContainer);
            statusPill.setStrokeColor(scheme.outlineVariant);
            com.example.brahmastra.utils.WidgetStyleHelper.applyCardCornersOnly(
                    statusPill,
                    com.example.brahmastra.utils.LauncherPreferences.getInstance(ctx).getWidgetCornerRadius());
        }
        if (shieldIcon != null) {
            shieldIcon.setColorFilter(scheme.onPrimaryContainer);
        }
        if (microStatusText != null) {
            microStatusText.setTextColor(scheme.onPrimaryContainer);
        }
    }

    public void setOnAtAGlanceActionListener(@Nullable OnAtAGlanceActionListener listener) {
        this.listener = listener;
    }

    public void setVariant(@Nullable String variant) {
        this.variant = VARIANT_COMPACT.equals(variant) ? VARIANT_COMPACT : VARIANT_EXPRESSIVE;
        if (dateText != null) {
            dateText.setTextSize(VARIANT_COMPACT.equals(this.variant) ? 18f : 22f);
        }
        if (greetingText != null) {
            greetingText.setVisibility(VARIANT_COMPACT.equals(this.variant) ? GONE : VISIBLE);
        }
        refresh();
    }

    public void setShowBatteryInPill(boolean showBattery) {
        this.showBatteryInPill = showBattery;
        refresh();
    }

    public void setUseLightTextOnWallpaper(boolean useLightText) {
        this.useLightOverlayText = useLightText;
        if (dateText != null) {
            dateText.setTextColor(useLightText ? Color.WHITE : 0xFF1F1F1F);
            dateText.setShadowLayer(useLightText ? 4f : 0f, 0f, useLightText ? 1f : 0f,
                    useLightText ? 0x80000000 : Color.TRANSPARENT);
        }
        if (greetingText != null) {
            greetingText.setTextColor(useLightText ? 0xE6FFFFFF : 0xCC1F1F1F);
            greetingText.setShadowLayer(useLightText ? 3f : 0f, 0f, useLightText ? 1f : 0f,
                    useLightText ? 0x80000000 : Color.TRANSPARENT);
        }
    }

    public void refresh() {
        Context ctx = getContext();
        if (ctx == null) {
            return;
        }
        Date now = new Date();
        SimpleDateFormat df = new SimpleDateFormat("EEE, MMM d", Locale.getDefault());
        if (dateText != null) {
            dateText.setText(df.format(now));
        }

        if (greetingText != null) {
            String greeting = resolveGreeting();
            String userName = "";
            try {
                userName = SessionManager.getInstance(ctx).getEmployeeName();
            } catch (Exception ignored) {
            }
            if (!TextUtils.isEmpty(userName)) {
                greetingText.setText(greeting + " • " + userName);
            } else {
                greetingText.setText(greeting);
            }
        }

        if (microStatusText != null) {
            boolean healthOnPage0 = WidgetRegistry.isWidgetEnabled(ctx, WidgetRegistry.WIDGET_DEVICE_HEALTH)
                    && WidgetRegistry.getWidgetPage(ctx, WidgetRegistry.WIDGET_DEVICE_HEALTH) == 0;
            int batteryPct = (showBatteryInPill && !healthOnPage0) ? readBatteryPercent(ctx) : -1;
            boolean kiosk = BrahmastraDeviceAdminReceiver.isKioskModeActive(ctx);
            StringBuilder sb = new StringBuilder();
            sb.append(kiosk ? "Kiosk" : "Ready");
            if (batteryPct >= 0) {
                sb.append(" • ").append(batteryPct).append("%");
            }
            microStatusText.setText(sb.toString());
        }
    }

    /**
     * Returns the preferred whitelisted Clock or Calendar package name if allowed by Admin,
     * or null when none is available.
     */
    @Nullable
    public static String findAllowedDateTargetPackage(@NonNull Context context) {
        String[] candidates = {
                "com.google.android.deskclock",
                "com.android.deskclock",
                "com.sec.android.app.clockpackage",
                "com.android.alarmclock",
                "com.google.android.calendar",
                "com.android.calendar"
        };
        for (String pkg : candidates) {
            if (AppConfig.isAppAllowed(context, pkg)
                    && context.getPackageManager().getLaunchIntentForPackage(pkg) != null) {
                return pkg;
            }
        }
        return null;
    }

    @NonNull
    private static String resolveGreeting() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour < 12) {
            return "Good morning";
        } else if (hour < 17) {
            return "Good afternoon";
        } else {
            return "Good evening";
        }
    }

    private static int readBatteryPercent(@NonNull Context context) {
        try {
            Intent status = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (status == null) {
                return -1;
            }
            int level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level >= 0 && scale > 0) {
                return Math.round((level * 100f) / scale);
            }
        } catch (Exception ignored) {
        }
        return -1;
    }

    private static boolean isNetworkConnected(@NonNull Context context) {
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return false;
            }
            Network network = cm.getActiveNetwork();
            if (network == null) {
                return false;
            }
            NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            return caps != null && (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET));
        } catch (Exception ignored) {
            return false;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        handler.removeCallbacks(minuteTicker);
        handler.postDelayed(minuteTicker, 60_000L);
        refresh();
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(minuteTicker);
        super.onDetachedFromWindow();
    }
}
