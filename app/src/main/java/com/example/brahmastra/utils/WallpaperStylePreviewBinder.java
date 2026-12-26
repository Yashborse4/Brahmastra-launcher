package com.example.brahmastra.utils;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.brahmastra.R;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Pure UI-binding helper extracted from {@code WallpaperStyleActivity}.
 * Renders the live preview (clock, analog dial, 4 preview icons, summary chip)
 * and applies the active Monet color scheme across all customization controls.
 */
public final class WallpaperStylePreviewBinder {

    private WallpaperStylePreviewBinder() {
    }

    /**
     * Renders the live clock preview, 4 sample app icons, and summary chip.
     */
    public static void bindLivePreview(
            @NonNull Context context,
            @NonNull LauncherPreferences prefs,
            @NonNull MonetColorScheme scheme,
            boolean animate,
            float speedMult,
            @NonNull TextView previewClockDate,
            @NonNull TextView previewClockTime,
            @NonNull FrameLayout previewAnalogDial,
            @Nullable TextView previewAnalogText,
            @NonNull TextView previewConfigChip,
            @NonNull FrameLayout[] previewIconSlots,
            @NonNull ImageView[] previewIconImages,
            @NonNull TextView[] previewIconLabels) {
        Date now = new Date();
        String clockStyle = prefs.getClockStyle();
        String datePattern = WidgetStyleHelper.resolveDatePattern(prefs.getClockDateFormat());
        if (datePattern.isEmpty()) {
            previewClockDate.setVisibility(View.GONE);
        } else {
            previewClockDate.setVisibility(View.VISIBLE);
            previewClockDate.setText(new SimpleDateFormat(datePattern, Locale.getDefault()).format(now));
        }
        boolean isLightWall = WallpaperPresetRegistry.isWallpaperLight(context);
        int textColor = isLightWall ? 0xFF1F1F1F : Color.WHITE;
        previewClockDate.setTextColor(textColor);
        previewClockTime.setTextColor(textColor);

        String clockFontId = prefs.getClockFont();
        if (LauncherPreferences.CLOCK_EDITORIAL_SERIF.equals(clockStyle)
                && WidgetStyleHelper.FONT_SANS.equals(clockFontId)) {
            clockFontId = WidgetStyleHelper.FONT_SERIF;
        } else if (LauncherPreferences.CLOCK_DIGITAL_MONO.equals(clockStyle)
                && WidgetStyleHelper.FONT_SANS.equals(clockFontId)) {
            clockFontId = WidgetStyleHelper.FONT_MONO;
        }
        Typeface clockTf = WidgetStyleHelper.resolveTypeface(clockFontId);
        float clockScale = WidgetStyleHelper.resolveClockSizeScale(prefs.getClockSize());
        int clockGravity = WidgetStyleHelper.resolveGravity(prefs.getClockAlignment());
        String timePattern = WidgetStyleHelper.resolveTimePattern(
                prefs.isUse24HourClock(), prefs.isShowClockSeconds());

        previewAnalogDial.setBackgroundTintList(ColorStateList.valueOf(scheme.primaryContainer));
        if (previewAnalogText != null) {
            previewAnalogText.setTextColor(scheme.onPrimaryContainer);
        }

        if (LauncherPreferences.CLOCK_ANALOG.equals(clockStyle)) {
            previewClockTime.setVisibility(View.GONE);
            previewAnalogDial.setVisibility(View.VISIBLE);
        } else {
            previewAnalogDial.setVisibility(View.GONE);
            previewClockTime.setVisibility(View.VISIBLE);
            previewClockTime.setTypeface(clockTf);
            previewClockTime.setGravity(clockGravity);
            previewClockDate.setGravity(clockGravity);
            boolean compactStyle = LauncherPreferences.CLOCK_COMPACT.equals(clockStyle)
                    || LauncherPreferences.CLOCK_IOS_GLASS.equals(clockStyle)
                    || LauncherPreferences.CLOCK_DIGITAL_MONO.equals(clockStyle);
            previewClockTime.setTextSize((compactStyle ? 28f : 38f) * clockScale);
            previewClockTime.setText(new SimpleDateFormat(timePattern, Locale.getDefault()).format(now));
        }

        String shapeId = prefs.getIconShape();
        boolean themed = prefs.isThemedIconsEnabled();
        boolean showLabels = prefs.isShowHomeLabels();
        float iconScale = WidgetStyleHelper.resolveIconSizeScale(prefs.getIconSize());
        Typeface labelTf = WidgetStyleHelper.resolveTypeface(prefs.getLabelFont());
        int[] defaultFills = {
                context.getColor(R.color.accent_blue),
                context.getColor(R.color.accent_green),
                context.getColor(R.color.accent_yellow),
                context.getColor(R.color.palette_lavender_seed)
        };

        for (int i = 0; i < 4; i++) {
            FrameLayout slot = previewIconSlots[i];
            ImageView icon = previewIconImages[i];
            TextView label = previewIconLabels[i];

            slot.setScaleX(iconScale);
            slot.setScaleY(iconScale);
            if (themed) {
                DynamicColorApplier.tintBackground(slot, scheme.primaryContainer, animate, speedMult);
                DynamicColorApplier.tintImage(icon, scheme.onPrimaryContainer, animate, speedMult);
            } else {
                DynamicColorApplier.tintBackground(slot, defaultFills[i], animate, speedMult);
                DynamicColorApplier.tintImage(icon, Color.WHITE, animate, speedMult);
            }
            IconShapeHelper.applyIconShape(slot, shapeId);

            label.setTypeface(labelTf);
            label.setVisibility(showLabels ? View.VISIBLE : View.INVISIBLE);
            label.setTextColor(textColor);
        }

        String clockLabel = LauncherPreferences.CLOCK_ANALOG.equals(clockStyle)
                ? context.getString(R.string.preview_clock_analog)
                : (LauncherPreferences.CLOCK_COMPACT.equals(clockStyle)
                        ? context.getString(R.string.preview_clock_compact)
                        : context.getString(R.string.preview_clock_stacked));
        previewConfigChip.setText(
                prefs.getGridPreset().replace("x", "×")
                        + " • " + IconShapeHelper.getShapeDisplayName(shapeId)
                        + " • " + clockLabel
        );
    }

    /**
     * Applies the active Monet color scheme to chrome, cards, buttons, toggles, chips, switches, and sliders.
     */
    public static void applySchemeToControls(
            @NonNull Context context,
            @NonNull MonetColorScheme scheme,
            boolean animate,
            float speedMult,
            @NonNull View rootView,
            @NonNull AppBarLayout appBar,
            @NonNull MaterialToolbar toolbar,
            @NonNull MaterialCardView livePreviewCard,
            @NonNull MaterialCardView cardColorTheme,
            @NonNull MaterialButton btnApplyBestColor,
            @NonNull MaterialButtonToggleGroup[] toggleGroups,
            @NonNull ChipGroup[] chipGroups,
            @NonNull MaterialSwitch[] switches,
            @NonNull Slider sliderDrawerBlur,
            @NonNull Slider sliderDrawerOpacity,
            @NonNull TextView textBlurValue,
            @NonNull TextView textOpacityValue) {
        int strokePx = Math.round(context.getResources().getDisplayMetrics().density);
        DynamicColorApplier.tintBackground(rootView, scheme.surface, animate, speedMult);
        DynamicColorApplier.tintBackground(appBar, scheme.surface, animate, speedMult);
        DynamicColorApplier.applyToolbar(toolbar, scheme);
        DynamicColorApplier.applyCard(livePreviewCard, scheme.surfaceContainerLowest, scheme.outlineVariant, strokePx);
        DynamicColorApplier.applyCard(cardColorTheme, scheme.surfaceContainer, scheme.outlineVariant, 0);

        btnApplyBestColor.setBackgroundTintList(ColorStateList.valueOf(scheme.secondaryContainer));
        btnApplyBestColor.setTextColor(scheme.onSecondaryContainer);
        btnApplyBestColor.setIconTint(ColorStateList.valueOf(scheme.onSecondaryContainer));

        for (MaterialButtonToggleGroup group : toggleGroups) {
            if (group != null) {
                DynamicColorApplier.applyToggleGroup(group, scheme);
            }
        }
        for (ChipGroup group : chipGroups) {
            if (group != null) {
                DynamicColorApplier.applyChipGroup(group, scheme);
            }
        }
        for (MaterialSwitch sw : switches) {
            if (sw != null) {
                DynamicColorApplier.applySwitch(sw, scheme);
            }
        }

        DynamicColorApplier.applySlider(sliderDrawerBlur, scheme);
        DynamicColorApplier.applySlider(sliderDrawerOpacity, scheme);
        DynamicColorApplier.tintText(textBlurValue, scheme.primary, animate, speedMult);
        DynamicColorApplier.tintText(textOpacityValue, scheme.primary, animate, speedMult);
    }
}
