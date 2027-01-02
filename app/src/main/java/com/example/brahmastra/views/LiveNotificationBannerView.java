package com.example.brahmastra.views;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.R;
import com.example.brahmastra.services.LauncherNotificationListenerService;
import com.example.brahmastra.utils.IconCache;
import com.example.brahmastra.utils.MonetColorScheme;

/**
 * Floating notification overlay with modern Pixel / One UI / Dynamic Island styling.
 *
 * <ul>
 *   <li><b>Ring mode ({@link AudioManager#RINGER_MODE_NORMAL})</b>: Displays a frosted Material 3
 *       banner card with app icon, sender/title, message preview, "now" indicator, dismiss button,
 *       and swipe-up gesture. Auto-dismisses after 4.2s.</li>
 *   <li><b>Vibrate / Silent / other modes</b>: Privacy-friendly compact floating capsule pill showing
 *       only the app icon and a subtle "New" indicator (no message text). Auto-dismisses after 2.2s.</li>
 * </ul>
 */
public class LiveNotificationBannerView extends FrameLayout {

    private static final long RING_DISPLAY_DURATION_MS = 4500L;
    private static final long COMPACT_DISPLAY_DURATION_MS = 2600L;

    private final float density;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable autoDismissRunnable = this::hide;

    private final FrameLayout fullCard;
    private final FrameLayout fullIconFrame;
    private final ImageView fullIcon;
    private final TextView fullTitle;
    private final TextView fullBody;
    private final TextView fullAppLabel;
    private final TextView fullNowLabel;
    private final TextView fullCountBadge;
    private final ImageView fullCloseBtn;
    private final View accentDot;

    private final LinearLayout compactPill;
    private final ImageView compactIcon;
    private final TextView compactLabel;
    private final View compactDot;

    @Nullable
    private String currentPackage;
    private float touchStartY = 0f;
    private boolean showing = false;

    public LiveNotificationBannerView(@NonNull Context context) {
        super(context);
        this.density = context.getResources().getDisplayMetrics().density;
        setClipChildren(false);
        setClipToPadding(false);
        setVisibility(GONE);

        // --- Full Ring-Mode Floating Card ---
        fullCard = new FrameLayout(context);
        int maxCardWidth = Math.min(
                context.getResources().getDisplayMetrics().widthPixels - Math.round(28f * density),
                Math.round(420f * density));
        LayoutParams fullLp = new LayoutParams(maxCardWidth, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        fullLp.topMargin = Math.round(8f * density);
        fullCard.setElevation(14f * density);
        fullCard.setClickable(true);
        fullCard.setFocusable(true);

        LinearLayout fullRow = new LinearLayout(context);
        fullRow.setOrientation(LinearLayout.HORIZONTAL);
        fullRow.setGravity(Gravity.CENTER_VERTICAL);
        int padH = Math.round(14f * density);
        int padV = Math.round(12f * density);
        fullRow.setPadding(padH, padV, padH, padV);

        fullIconFrame = new FrameLayout(context);
        int iconFrameSize = Math.round(44f * density);
        int iconPad = Math.round(6f * density);
        fullIconFrame.setPadding(iconPad, iconPad, iconPad, iconPad);
        fullIcon = new ImageView(context);
        fullIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        fullIconFrame.addView(fullIcon, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        fullRow.addView(fullIconFrame, new LinearLayout.LayoutParams(iconFrameSize, iconFrameSize));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textColLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textColLp.setMarginStart(Math.round(12f * density));
        textColLp.setMarginEnd(Math.round(8f * density));

        LinearLayout metaRow = new LinearLayout(context);
        metaRow.setOrientation(LinearLayout.HORIZONTAL);
        metaRow.setGravity(Gravity.CENTER_VERTICAL);

        accentDot = new View(context);
        int dotSize = Math.round(6f * density);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dotSize, dotSize);
        dotLp.setMarginEnd(Math.round(6f * density));
        metaRow.addView(accentDot, dotLp);

        fullAppLabel = new TextView(context);
        fullAppLabel.setTextSize(11.5f);
        fullAppLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        fullAppLabel.setSingleLine(true);
        fullAppLabel.setEllipsize(TextUtils.TruncateAt.END);
        metaRow.addView(fullAppLabel);

        fullNowLabel = new TextView(context);
        fullNowLabel.setText(" · now");
        fullNowLabel.setTextSize(11f);
        fullNowLabel.setAlpha(0.75f);
        metaRow.addView(fullNowLabel);

        fullCountBadge = new TextView(context);
        fullCountBadge.setTextSize(10.5f);
        fullCountBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        fullCountBadge.setPadding(
                Math.round(7f * density), Math.round(1f * density),
                Math.round(7f * density), Math.round(1f * density));
        fullCountBadge.setVisibility(GONE);
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.setMarginStart(Math.round(8f * density));
        metaRow.addView(fullCountBadge, badgeLp);
        textCol.addView(metaRow);

        fullTitle = new TextView(context);
        fullTitle.setTextSize(15f);
        fullTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        fullTitle.setSingleLine(true);
        fullTitle.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = Math.round(1f * density);
        textCol.addView(fullTitle, titleLp);

        fullBody = new TextView(context);
        fullBody.setTextSize(12.8f);
        fullBody.setMaxLines(2);
        fullBody.setEllipsize(TextUtils.TruncateAt.END);
        fullBody.setAlpha(0.88f);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = Math.round(1f * density);
        textCol.addView(fullBody, bodyLp);

        fullRow.addView(textCol, textColLp);

        fullCloseBtn = new ImageView(context);
        fullCloseBtn.setImageResource(android.R.drawable.ic_menu_close_clear_cancel);
        int closeSize = Math.round(28f * density);
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(closeSize, closeSize);
        fullCloseBtn.setAlpha(0.72f);
        fullCloseBtn.setPadding(Math.round(5f * density), Math.round(5f * density),
                Math.round(5f * density), Math.round(5f * density));
        fullCloseBtn.setContentDescription("Dismiss notification");
        fullCloseBtn.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            hide();
        });
        fullRow.addView(fullCloseBtn, closeLp);

        fullCard.addView(fullRow);
        addView(fullCard, fullLp);

        // --- Compact Silent / Vibrate Dynamic Pill ---
        compactPill = new LinearLayout(context);
        compactPill.setOrientation(LinearLayout.HORIZONTAL);
        compactPill.setGravity(Gravity.CENTER_VERTICAL);
        compactPill.setElevation(10f * density);
        compactPill.setPadding(
                Math.round(12f * density), Math.round(7f * density),
                Math.round(14f * density), Math.round(7f * density));
        compactPill.setClickable(true);
        compactPill.setFocusable(true);

        compactIcon = new ImageView(context);
        int compactIconSize = Math.round(20f * density);
        compactIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        compactPill.addView(compactIcon, new LinearLayout.LayoutParams(compactIconSize, compactIconSize));

        compactLabel = new TextView(context);
        compactLabel.setTextSize(12.5f);
        compactLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        compactLabel.setSingleLine(true);
        compactLabel.setEllipsize(TextUtils.TruncateAt.END);
        compactLabel.setMaxWidth(Math.round(180f * density));
        LinearLayout.LayoutParams compactLabelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        compactLabelLp.setMarginStart(Math.round(8f * density));
        compactLabelLp.setMarginEnd(Math.round(8f * density));
        compactPill.addView(compactLabel, compactLabelLp);

        compactDot = new View(context);
        int cDotSize = Math.round(7f * density);
        compactPill.addView(compactDot, new LinearLayout.LayoutParams(cDotSize, cDotSize));

        LayoutParams compactLp = new LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        compactLp.topMargin = Math.round(8f * density);
        addView(compactPill, compactLp);

        OnClickListener openClick = v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            openCurrentNotification();
        };
        fullCard.setOnClickListener(openClick);
        compactPill.setOnClickListener(openClick);

        // Swipe up to dismiss gesture
        OnTouchListener swipeDismiss = (v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    touchStartY = event.getRawY();
                    return false;
                case MotionEvent.ACTION_MOVE:
                    float dy = event.getRawY() - touchStartY;
                    if (dy < -18f * density) {
                        hide();
                        return true;
                    }
                    return false;
                default:
                    return false;
            }
        };
        fullCard.setOnTouchListener(swipeDismiss);
        compactPill.setOnTouchListener(swipeDismiss);

        applyThemeStyling(context);
    }

    private void applyThemeStyling(@NonNull Context ctx) {
        MonetColorScheme scheme = MonetColorScheme.fromPreferences(ctx);
        boolean dark = scheme.isDark;
        int surfaceColor = dark ? Color.argb(238, 28, 30, 38) : Color.argb(245, 252, 252, 255);
        int strokeColor = dark ? Color.argb(46, 255, 255, 255) : Color.argb(28, 0, 0, 0);
        int onSurface = resolveThemeColor(ctx, com.google.android.material.R.attr.colorOnSurface,
                dark ? Color.WHITE : Color.rgb(24, 26, 32));
        int onSurfaceVar = resolveThemeColor(ctx, com.google.android.material.R.attr.colorOnSurfaceVariant,
                dark ? Color.rgb(198, 202, 212) : Color.rgb(82, 86, 96));
        int accent = scheme.primary;

        GradientDrawable fullBg = new GradientDrawable();
        fullBg.setColor(surfaceColor);
        fullBg.setCornerRadius(24f * density);
        fullBg.setStroke(Math.max(1, Math.round(1f * density)), strokeColor);
        fullCard.setBackground(fullBg);

        GradientDrawable compactBg = new GradientDrawable();
        compactBg.setColor(dark ? Color.argb(242, 22, 24, 30) : Color.argb(246, 248, 249, 252));
        compactBg.setCornerRadius(999f * density);
        compactBg.setStroke(Math.max(1, Math.round(1f * density)), strokeColor);
        compactPill.setBackground(compactBg);

        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(accent);
        accentDot.setBackground(dotBg);

        GradientDrawable cDotBg = new GradientDrawable();
        cDotBg.setShape(GradientDrawable.OVAL);
        cDotBg.setColor(accent);
        compactDot.setBackground(cDotBg);

        fullAppLabel.setTextColor(onSurfaceVar);
        fullNowLabel.setTextColor(onSurfaceVar);
        fullTitle.setTextColor(onSurface);
        fullBody.setTextColor(onSurfaceVar);
        fullCloseBtn.setColorFilter(onSurfaceVar);
        compactLabel.setTextColor(onSurface);

        GradientDrawable iconFrameBg = new GradientDrawable();
        iconFrameBg.setColor(dark ? Color.argb(110, 255, 255, 255) : Color.argb(18, 0, 0, 0));
        iconFrameBg.setCornerRadius(14f * density);
        fullIconFrame.setBackground(iconFrameBg);

        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(scheme.primaryContainer);
        badgeBg.setCornerRadius(999f * density);
        fullCountBadge.setBackground(badgeBg);
        fullCountBadge.setTextColor(scheme.onPrimaryContainer);
    }

    /**
     * Displays the notification banner or compact pill based on the current device ringer mode.
     */
    public void showNotification(
            @NonNull String packageName,
            @Nullable String title,
            @Nullable String text) {
        Context ctx = getContext();
        if (!AppConfig.isAppAllowed(ctx, packageName)) {
            return;
        }
        handler.removeCallbacks(autoDismissRunnable);
        applyThemeStyling(ctx);
        this.currentPackage = packageName;

        AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
        boolean isRingMode = am != null && am.getRingerMode() == AudioManager.RINGER_MODE_NORMAL;

        Drawable appIcon = IconCache.getOrLoad(ctx.getPackageManager(), packageName);
        String appName = resolveAppName(ctx, packageName);

        int badgeCount = LauncherNotificationListenerService.getBadgeCount(packageName);
        String cleanTitle = title != null ? title.trim() : "";
        String cleanText = text != null ? text.trim() : "";
        boolean hasDistinctTitle = !cleanTitle.isEmpty() && !cleanTitle.equalsIgnoreCase(appName);

        long durationMs;
        if (isRingMode) {
            fullCard.setVisibility(VISIBLE);
            compactPill.setVisibility(GONE);
            fullAppLabel.setText(appName);
            if (badgeCount > 1) {
                fullCountBadge.setText(badgeCount > 99 ? "99+ new" : badgeCount + " new");
                fullCountBadge.setVisibility(VISIBLE);
            } else {
                fullCountBadge.setVisibility(GONE);
            }
            fullTitle.setText(hasDistinctTitle ? cleanTitle : appName);
            if (!cleanText.isEmpty()) {
                fullBody.setText(cleanText);
                fullBody.setVisibility(VISIBLE);
            } else if (!hasDistinctTitle && !cleanTitle.isEmpty()) {
                fullBody.setText("New notification");
                fullBody.setVisibility(VISIBLE);
            } else {
                fullBody.setVisibility(GONE);
            }
            if (appIcon != null) {
                fullIcon.setImageDrawable(appIcon);
            } else {
                fullIcon.setImageResource(R.drawable.ic_apps_24);
            }
            durationMs = RING_DISPLAY_DURATION_MS;
        } else {
            fullCard.setVisibility(GONE);
            compactPill.setVisibility(VISIBLE);
            // Show who/what the notification is for without exposing full private message body
            String shortWho = hasDistinctTitle ? cleanTitle : (badgeCount > 1 ? badgeCount + " new" : "New");
            if (shortWho.length() > 18) {
                shortWho = shortWho.substring(0, 17).trim() + "…";
            }
            compactLabel.setText(appName + " · " + shortWho);
            if (appIcon != null) {
                compactIcon.setImageDrawable(appIcon);
            } else {
                compactIcon.setImageResource(R.drawable.ic_apps_24);
            }
            durationMs = COMPACT_DISPLAY_DURATION_MS;
        }

        animate().cancel();
        setVisibility(VISIBLE);
        if (!showing) {
            setAlpha(0f);
            setScaleX(0.94f);
            setScaleY(0.94f);
            setTranslationY(-96f * density);
        }
        showing = true;
        animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setDuration(isRingMode ? 320L : 240L)
                .setInterpolator(new OvershootInterpolator(1.08f))
                .start();

        handler.postDelayed(autoDismissRunnable, durationMs);
    }

    public void hide() {
        handler.removeCallbacks(autoDismissRunnable);
        if (!showing && getVisibility() == GONE) {
            return;
        }
        showing = false;
        animate().cancel();
        animate()
                .alpha(0f)
                .scaleX(0.95f)
                .scaleY(0.95f)
                .translationY(-72f * density)
                .setDuration(190L)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    if (!showing) {
                        setVisibility(GONE);
                    }
                })
                .start();
    }

    public void hideImmediately() {
        handler.removeCallbacks(autoDismissRunnable);
        animate().cancel();
        showing = false;
        setVisibility(GONE);
    }

    private void openCurrentNotification() {
        String pkg = currentPackage;
        hide();
        if (TextUtils.isEmpty(pkg)) {
            return;
        }
        Context ctx = getContext();
        if (!AppConfig.isAppAllowed(ctx, pkg)) {
            return;
        }
        LauncherNotificationListenerService.NotificationPreview preview =
                LauncherNotificationListenerService.getLatestNotificationPreview(pkg);
        if (preview != null && preview.contentIntent != null) {
            try {
                preview.contentIntent.send();
                return;
            } catch (PendingIntent.CanceledException | RuntimeException ignored) {
            }
        }
        try {
            Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(launch);
            }
        } catch (RuntimeException ignored) {
        }
    }

    @NonNull
    private static String resolveAppName(@NonNull Context ctx, @NonNull String pkg) {
        try {
            PackageManager pm = ctx.getPackageManager();
            CharSequence cs = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
            if (!TextUtils.isEmpty(cs)) {
                return cs.toString();
            }
        } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
        }
        return pkg;
    }

    private static int resolveThemeColor(@NonNull Context ctx, int attrRes, int fallback) {
        TypedValue tv = new TypedValue();
        return ctx.getTheme().resolveAttribute(attrRes, tv, true) ? tv.data : fallback;
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(autoDismissRunnable);
        animate().cancel();
        super.onDetachedFromWindow();
    }
}
