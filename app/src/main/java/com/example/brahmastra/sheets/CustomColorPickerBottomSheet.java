package com.example.brahmastra.sheets;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import com.example.brahmastra.R;
import com.example.brahmastra.utils.DynamicColorApplier;
import com.example.brahmastra.utils.LauncherPreferences;
import com.example.brahmastra.utils.MonetColorScheme;
import com.example.brahmastra.utils.UiPolishUtils;
import com.example.brahmastra.views.MonetSwatchView;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * In-app Material 3 Custom Color Picker bottom sheet.
 * Provides a rainbow Hue bar, Saturation & Lightness sliders, two-way synced #RRGGBB hex input
 * with inline validation, and live Light/Dark tonal preview pills with WCAG contrast badges.
 */
public class CustomColorPickerBottomSheet extends BottomSheetDialogFragment {

    public interface OnColorSelectedListener {
        void onColorSelected(int argbColor);
    }

    private static final String ARG_INITIAL_COLOR = "arg_initial_color";
    private static final String ARG_STYLE_ID = "arg_style_id";
    private static final String ARG_CONTRAST_ID = "arg_contrast_id";
    private static final Pattern HEX_PATTERN = Pattern.compile("^#[0-9A-Fa-f]{6}$");

    private final float[] hsl = new float[]{215f, 0.78f, 0.50f};
    private String styleId = MonetColorScheme.STYLE_TONAL_SPOT;
    private String contrastId = MonetColorScheme.CONTRAST_STANDARD;

    private boolean updatingFromSliders = false;
    private boolean updatingFromHex = false;

    @Nullable
    private OnColorSelectedListener listener;

    private MonetSwatchView previewSwatch;
    private MaterialCardView cardLightPreview;
    private TextView textLightPreviewTitle;
    private View lightDotPrimary;
    private View lightDotSecondary;
    private View lightDotTertiary;
    private TextView lightContrastBadge;

    private MaterialCardView cardDarkPreview;
    private TextView textDarkPreviewTitle;
    private View darkDotPrimary;
    private View darkDotSecondary;
    private View darkDotTertiary;
    private TextView darkContrastBadge;

    private SeekBar seekBarHue;
    private TextView textHueValue;
    private Slider sliderSaturation;
    private TextView textSaturationValue;
    private Slider sliderLightness;
    private TextView textLightnessValue;
    private TextInputLayout hexInputLayout;
    private TextInputEditText editTextHexColor;
    private MaterialButton btnApplyColor;

    public static CustomColorPickerBottomSheet newInstance(int initialColor,
                                                           @NonNull String styleId,
                                                           @NonNull String contrastId) {
        CustomColorPickerBottomSheet sheet = new CustomColorPickerBottomSheet();
        Bundle args = new Bundle();
        args.putInt(ARG_INITIAL_COLOR, 0xFF000000 | initialColor);
        args.putString(ARG_STYLE_ID, styleId);
        args.putString(ARG_CONTRAST_ID, contrastId);
        sheet.setArguments(args);
        return sheet;
    }

    public void setOnColorSelectedListener(@Nullable OnColorSelectedListener listener) {
        this.listener = listener;
    }

    @Override
    public int getTheme() {
        return R.style.ThemeOverlay_Brahmastra_BottomSheetDialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.bottom_sheet_custom_color_picker, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        bindViews(view);

        Bundle args = getArguments();
        int initialColor = 0xFF1A73E8;
        if (args != null) {
            initialColor = args.getInt(ARG_INITIAL_COLOR, initialColor);
            styleId = args.getString(ARG_STYLE_ID, MonetColorScheme.STYLE_TONAL_SPOT);
            contrastId = args.getString(ARG_CONTRAST_ID, MonetColorScheme.CONTRAST_STANDARD);
        } else {
            LauncherPreferences prefs = LauncherPreferences.getInstance(requireContext());
            initialColor = prefs.getCustomSeedColor();
            styleId = prefs.getColorStyle();
            contrastId = prefs.getContrastLevel();
        }

        ColorUtils.colorToHSL(0xFF000000 | initialColor, hsl);
        hsl[2] = Math.max(0.15f, Math.min(0.85f, hsl[2]));

        setupHueSpectrumBackground(view.findViewById(R.id.hueSpectrumBar));
        setupListeners(view);
        syncSlidersFromHsl();
        updateHexFromHsl();
        updateLivePreview();
    }

    private void bindViews(@NonNull View view) {
        previewSwatch = view.findViewById(R.id.customPreviewSwatch);
        cardLightPreview = view.findViewById(R.id.cardLightPreview);
        textLightPreviewTitle = view.findViewById(R.id.textLightPreviewTitle);
        lightDotPrimary = view.findViewById(R.id.lightDotPrimary);
        lightDotSecondary = view.findViewById(R.id.lightDotSecondary);
        lightDotTertiary = view.findViewById(R.id.lightDotTertiary);
        lightContrastBadge = view.findViewById(R.id.lightContrastBadge);

        cardDarkPreview = view.findViewById(R.id.cardDarkPreview);
        textDarkPreviewTitle = view.findViewById(R.id.textDarkPreviewTitle);
        darkDotPrimary = view.findViewById(R.id.darkDotPrimary);
        darkDotSecondary = view.findViewById(R.id.darkDotSecondary);
        darkDotTertiary = view.findViewById(R.id.darkDotTertiary);
        darkContrastBadge = view.findViewById(R.id.darkContrastBadge);

        seekBarHue = view.findViewById(R.id.seekBarHue);
        textHueValue = view.findViewById(R.id.textHueValue);
        sliderSaturation = view.findViewById(R.id.sliderSaturation);
        textSaturationValue = view.findViewById(R.id.textSaturationValue);
        sliderLightness = view.findViewById(R.id.sliderLightness);
        textLightnessValue = view.findViewById(R.id.textLightnessValue);
        hexInputLayout = view.findViewById(R.id.hexInputLayout);
        editTextHexColor = view.findViewById(R.id.editTextHexColor);
        btnApplyColor = view.findViewById(R.id.btnApplyColor);
    }

    private void setupHueSpectrumBackground(@Nullable View spectrumBar) {
        if (spectrumBar == null) return;
        int[] rainbow = new int[]{
                Color.RED,
                Color.YELLOW,
                Color.GREEN,
                Color.CYAN,
                Color.BLUE,
                Color.MAGENTA,
                Color.RED
        };
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, rainbow);
        gd.setCornerRadius(12f * getResources().getDisplayMetrics().density);
        spectrumBar.setBackground(gd);
    }

    private void setupListeners(@NonNull View root) {
        ImageButton btnClose = root.findViewById(R.id.btnCloseColorPicker);
        if (btnClose != null) {
            btnClose.setOnClickListener(v -> {
                UiPolishUtils.performTapHaptic(v);
                dismissAllowingStateLoss();
            });
        }

        MaterialButton btnCancel = root.findViewById(R.id.btnCancelColor);
        if (btnCancel != null) {
            btnCancel.setOnClickListener(v -> {
                UiPolishUtils.performTapHaptic(v);
                dismissAllowingStateLoss();
            });
        }

        if (btnApplyColor != null) {
            btnApplyColor.setOnClickListener(v -> {
                UiPolishUtils.performTapHaptic(v);
                if (listener != null) {
                    listener.onColorSelected(getCurrentSeedColor());
                }
                dismissAllowingStateLoss();
            });
        }

        seekBarHue.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || updatingFromHex) return;
                hsl[0] = Math.max(0f, Math.min(360f, progress));
                textHueValue.setText(progress + "°");
                updateHexFromHsl();
                updateLivePreview();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });

        sliderSaturation.addOnChangeListener((slider, value, fromUser) -> {
            textSaturationValue.setText(Math.round(value) + "%");
            if (!fromUser || updatingFromHex) return;
            hsl[1] = Math.max(0f, Math.min(1f, value / 100f));
            updateHexFromHsl();
            updateLivePreview();
        });

        sliderLightness.addOnChangeListener((slider, value, fromUser) -> {
            textLightnessValue.setText(Math.round(value) + "%");
            if (!fromUser || updatingFromHex) return;
            hsl[2] = Math.max(0.15f, Math.min(0.85f, value / 100f));
            updateHexFromHsl();
            updateLivePreview();
        });

        editTextHexColor.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                if (updatingFromSliders) return;
                String raw = s != null ? s.toString().trim() : "";
                if (!raw.startsWith("#") && raw.length() == 6) {
                    raw = "#" + raw;
                }
                if (HEX_PATTERN.matcher(raw).matches()) {
                    hexInputLayout.setError(null);
                    try {
                        int parsed = Color.parseColor(raw);
                        updatingFromHex = true;
                        ColorUtils.colorToHSL(parsed, hsl);
                        hsl[2] = Math.max(0.15f, Math.min(0.85f, hsl[2]));
                        syncSlidersFromHsl();
                        updateLivePreview();
                    } catch (IllegalArgumentException e) {
                        hexInputLayout.setError(getString(R.string.custom_color_hex_error));
                    } finally {
                        updatingFromHex = false;
                    }
                } else if (raw.isEmpty()) {
                    hexInputLayout.setError(null);
                } else {
                    hexInputLayout.setError(getString(R.string.custom_color_hex_error));
                }
            }
        });
    }

    private void syncSlidersFromHsl() {
        updatingFromSliders = true;
        try {
            int hueDeg = Math.round(hsl[0]);
            int satPct = Math.round(hsl[1] * 100f);
            int litPct = Math.max(15, Math.min(85, Math.round(hsl[2] * 100f)));

            seekBarHue.setProgress(Math.max(0, Math.min(360, hueDeg)));
            textHueValue.setText(hueDeg + "°");

            sliderSaturation.setValue(Math.max(0f, Math.min(100f, satPct)));
            textSaturationValue.setText(satPct + "%");

            sliderLightness.setValue(Math.max(15f, Math.min(85f, litPct)));
            textLightnessValue.setText(litPct + "%");
        } finally {
            updatingFromSliders = false;
        }
    }

    private void updateHexFromHsl() {
        if (updatingFromHex) return;
        updatingFromSliders = true;
        try {
            hexInputLayout.setError(null);
            String hex = DynamicColorApplier.toHexString(getCurrentSeedColor());
            editTextHexColor.setText(hex);
            editTextHexColor.setSelection(hex.length());
        } finally {
            updatingFromSliders = false;
        }
    }

    private int getCurrentSeedColor() {
        return 0xFF000000 | ColorUtils.HSLToColor(hsl);
    }

    private void updateLivePreview() {
        if (getContext() == null) return;
        int seed = getCurrentSeedColor();
        MonetColorScheme light = MonetColorScheme.generate(seed, styleId, contrastId, false);
        MonetColorScheme dark = MonetColorScheme.generate(seed, styleId, contrastId, true);
        boolean isNight = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        MonetColorScheme active = isNight ? dark : light;

        previewSwatch.setScheme(active);
        previewSwatch.setRingColor(active.primary);

        int strokePx = Math.round(getResources().getDisplayMetrics().density);
        DynamicColorApplier.applyCard(cardLightPreview, light.surfaceContainer, light.outlineVariant, strokePx);
        textLightPreviewTitle.setTextColor(light.onSurface);
        setDotColor(lightDotPrimary, light.primary);
        setDotColor(lightDotSecondary, light.secondary);
        setDotColor(lightDotTertiary, light.tertiary);
        applyContrastBadge(lightContrastBadge, light);

        DynamicColorApplier.applyCard(cardDarkPreview, dark.surfaceContainer, dark.outlineVariant, strokePx);
        textDarkPreviewTitle.setTextColor(dark.onSurface);
        setDotColor(darkDotPrimary, dark.primary);
        setDotColor(darkDotSecondary, dark.secondary);
        setDotColor(darkDotTertiary, dark.tertiary);
        applyContrastBadge(darkContrastBadge, dark);

        DynamicColorApplier.applySlider(sliderSaturation, active);
        DynamicColorApplier.applySlider(sliderLightness, active);
        seekBarHue.setThumbTintList(ColorStateList.valueOf(seed));
        btnApplyColor.setBackgroundTintList(ColorStateList.valueOf(active.primary));
        btnApplyColor.setTextColor(active.onPrimary);
    }

    private void setDotColor(@Nullable View dot, int color) {
        if (dot == null) return;
        dot.setBackgroundTintList(ColorStateList.valueOf(color));
    }

    private void applyContrastBadge(@NonNull TextView badge, @NonNull MonetColorScheme scheme) {
        double ratio = scheme.getMinTextContrast();
        String formatted = String.format(Locale.US, "%.1f", ratio);
        if (ratio >= 7.0) {
            badge.setText(getString(R.string.custom_color_contrast_aaa, formatted));
        } else if (ratio >= 4.5) {
            badge.setText(getString(R.string.custom_color_contrast_aa, formatted));
        } else {
            badge.setText(getString(R.string.custom_color_contrast_format, formatted));
        }
        badge.setBackgroundTintList(ColorStateList.valueOf(scheme.primaryContainer));
        badge.setTextColor(scheme.onPrimaryContainer);
    }
}
