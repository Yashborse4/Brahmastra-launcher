package com.example.brahmastra;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.brahmastra.sheets.CustomColorPickerBottomSheet;
import com.example.brahmastra.sheets.GalleryPickerBottomSheet;
import com.example.brahmastra.utils.DynamicColorApplier;
import com.example.brahmastra.utils.IconShapeHelper;
import com.example.brahmastra.utils.LauncherPreferences;
import com.example.brahmastra.utils.MonetColorExtractor;
import com.example.brahmastra.utils.MonetColorScheme;
import com.example.brahmastra.utils.ThemeHelper;
import com.example.brahmastra.utils.ThemedIconHelper;
import com.example.brahmastra.utils.UiPolishUtils;
import com.example.brahmastra.utils.WallpaperPresetRegistry;
import com.example.brahmastra.views.MonetSwatchView;
import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pixel-inspired Material 3 Wallpaper & Style customization hub.
 * Supports 4-seed wallpaper extraction, 9 basic palettes + custom HSL/Hex picker,
 * 5 Monet style variants, and 3 contrast levels with zero-flicker animated live previews.
 */
public class WallpaperStyleActivity extends BaseKioskActivity {

    private static final String STATE_SCROLL_Y = "state_scroll_y";

    private LauncherPreferences prefs;
    private View rootView;
    private AppBarLayout appBar;
    private MaterialToolbar toolbar;
    private NestedScrollView scrollView;

    // Live Preview Views
    private MaterialCardView livePreviewCard;
    private ImageView previewWallpaperImage;
    private TextView previewClockDate;
    private TextView previewClockTime;
    private FrameLayout previewAnalogDial;
    private TextView previewAnalogText;
    private TextView previewConfigChip;
    private final FrameLayout[] previewIconSlots = new FrameLayout[4];
    private final ImageView[] previewIconImages = new ImageView[4];
    private final TextView[] previewIconLabels = new TextView[4];

    // Category Filter & Sections
    private ChipGroup chipGroupStyleCategory;
    private View cardSectionWallpaper;
    private View cardSectionIconsGridClock;
    private View cardSectionDrawerMotion;

    // Section 1: Wallpaper
    private RecyclerView wallpaperPresetRecycler;

    // Section 2: Color & Theme (Modular Include)
    private MaterialCardView cardColorTheme;
    private MaterialButton btnApplyBestColor;
    private MaterialButtonToggleGroup toggleThemeMode;
    private MaterialButtonToggleGroup toggleColorTab;
    private LinearLayout containerWallpaperSwatches;
    private final MonetSwatchView[] wallpaperSwatches = new MonetSwatchView[4];
    private RecyclerView basicColorSwatchRecycler;
    private ChipGroup chipGroupColorStyle;
    private MaterialButtonToggleGroup toggleContrastLevel;
    private MaterialSwitch switchThemedIcons;

    // Section 3 & 4 Controls
    private ChipGroup chipGroupIconShape;
    private MaterialButtonToggleGroup toggleGridPreset;
    private ChipGroup chipGroupClockStyle;
    private MaterialSwitch switchHomeLabels;
    private Slider sliderDrawerBlur;
    private TextView textBlurValue;
    private TextView textBlurApiNote;
    private Slider sliderDrawerOpacity;
    private TextView textOpacityValue;
    private MaterialButtonToggleGroup toggleAnimationSpeed;

    private WallpaperAdapter wallpaperAdapter;
    private BasicSwatchAdapter basicSwatchAdapter;
    private boolean bindingControls = false;
    private final ExecutorService previewExecutor = Executors.newSingleThreadExecutor();
    private final Handler previewMainHandler = new Handler(Looper.getMainLooper());
    private String lastDecodedCustomPath = "";
    @Nullable
    private Bitmap cachedCustomPreviewBitmap;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiPolishUtils.enableEdgeToEdge(this);
        if (!enforceAdminAccess()) {
            return;
        }
        setContentView(R.layout.activity_wallpaper_style);

        prefs = LauncherPreferences.getInstance(this);
        bindViews();
        applyEdgeToEdgeInsets();
        setupToolbar();
        setupWallpaperList();
        setupCategoryFilter();
        setupColorSwatches();
        setupControls();
        bindCurrentValues();
        updateColorSwatches(false);
        updateLivePreview(false);

        if (savedInstanceState != null) {
            int savedScroll = savedInstanceState.getInt(STATE_SCROLL_Y, 0);
            if (savedScroll > 0) {
                scrollView.post(() -> scrollView.scrollTo(0, savedScroll));
            }
        }
    }

    @Override
    protected void onResumeKiosk() {
        enforceAdminAccess();
    }

    @Override
    protected void onDestroyKiosk() {
        previewMainHandler.removeCallbacksAndMessages(null);
        if (!previewExecutor.isShutdown()) {
            previewExecutor.shutdownNow();
        }
        cachedCustomPreviewBitmap = null;
    }

    private boolean enforceAdminAccess() {
        // Allow any authenticated user (both User and Admin) to customize wallpaper & style;
        // admin-only security controls remain gated inside AdminDashboardActivity.
        return sessionManager == null || sessionManager.validateSessionAndLogoutIfExpired(this);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (scrollView != null) {
            outState.putInt(STATE_SCROLL_Y, scrollView.getScrollY());
        }
    }

    private void bindViews() {
        rootView = findViewById(R.id.wallpaperStyleRoot);
        appBar = findViewById(R.id.wallpaperStyleAppBar);
        toolbar = findViewById(R.id.wallpaperStyleToolbar);
        scrollView = findViewById(R.id.wallpaperStyleScrollView);

        livePreviewCard = findViewById(R.id.livePreviewCard);
        previewWallpaperImage = findViewById(R.id.previewWallpaperImage);
        previewClockDate = findViewById(R.id.previewClockDate);
        previewClockTime = findViewById(R.id.previewClockTime);
        previewAnalogDial = findViewById(R.id.previewAnalogDial);
        previewAnalogText = findViewById(R.id.previewAnalogText);
        previewConfigChip = findViewById(R.id.previewConfigChip);

        previewIconSlots[0] = findViewById(R.id.previewIconSlot1);
        previewIconSlots[1] = findViewById(R.id.previewIconSlot2);
        previewIconSlots[2] = findViewById(R.id.previewIconSlot3);
        previewIconSlots[3] = findViewById(R.id.previewIconSlot4);
        previewIconImages[0] = findViewById(R.id.previewIconImage1);
        previewIconImages[1] = findViewById(R.id.previewIconImage2);
        previewIconImages[2] = findViewById(R.id.previewIconImage3);
        previewIconImages[3] = findViewById(R.id.previewIconImage4);
        previewIconLabels[0] = findViewById(R.id.previewIconLabel1);
        previewIconLabels[1] = findViewById(R.id.previewIconLabel2);
        previewIconLabels[2] = findViewById(R.id.previewIconLabel3);
        previewIconLabels[3] = findViewById(R.id.previewIconLabel4);

        chipGroupStyleCategory = findViewById(R.id.chipGroupStyleCategory);
        cardSectionWallpaper = findViewById(R.id.cardSectionWallpaper);
        cardSectionIconsGridClock = findViewById(R.id.cardSectionIconsGridClock);
        cardSectionDrawerMotion = findViewById(R.id.cardSectionDrawerMotion);
        wallpaperPresetRecycler = findViewById(R.id.wallpaperPresetRecycler);

        cardColorTheme = findViewById(R.id.cardColorTheme);
        btnApplyBestColor = findViewById(R.id.btnApplyBestColor);
        toggleThemeMode = findViewById(R.id.toggleThemeMode);
        toggleColorTab = findViewById(R.id.toggleColorTab);
        containerWallpaperSwatches = findViewById(R.id.containerWallpaperSwatches);
        wallpaperSwatches[0] = findViewById(R.id.swatchWallpaper0);
        wallpaperSwatches[1] = findViewById(R.id.swatchWallpaper1);
        wallpaperSwatches[2] = findViewById(R.id.swatchWallpaper2);
        wallpaperSwatches[3] = findViewById(R.id.swatchWallpaper3);
        basicColorSwatchRecycler = findViewById(R.id.basicColorSwatchRecycler);
        chipGroupColorStyle = findViewById(R.id.chipGroupColorStyle);
        toggleContrastLevel = findViewById(R.id.toggleContrastLevel);
        switchThemedIcons = findViewById(R.id.switchThemedIcons);

        chipGroupIconShape = findViewById(R.id.chipGroupIconShape);
        toggleGridPreset = findViewById(R.id.toggleGridPreset);
        chipGroupClockStyle = findViewById(R.id.chipGroupClockStyle);
        switchHomeLabels = findViewById(R.id.switchHomeLabels);
        sliderDrawerBlur = findViewById(R.id.sliderDrawerBlur);
        textBlurValue = findViewById(R.id.textBlurValue);
        textBlurApiNote = findViewById(R.id.textBlurApiNote);
        sliderDrawerOpacity = findViewById(R.id.sliderDrawerOpacity);
        textOpacityValue = findViewById(R.id.textOpacityValue);
        toggleAnimationSpeed = findViewById(R.id.toggleAnimationSpeed);
    }

    private void applyEdgeToEdgeInsets() {
        LinearLayout content = findViewById(R.id.wallpaperStyleContent);
        final int baseBottomPad = content.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, insets) -> {
            Insets sys = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            appBar.setPadding(sys.left, sys.top, sys.right, 0);
            content.setPadding(
                    content.getPaddingLeft(),
                    content.getPaddingTop(),
                    content.getPaddingRight(),
                    baseBottomPad + sys.bottom
            );
            return insets;
        });
    }

    private void setupToolbar() {
        toolbar.setNavigationOnClickListener(v -> {
            UiPolishUtils.performTapHaptic(v);
            finish();
        });
    }

    private void setupCategoryFilter() {
        if (chipGroupStyleCategory == null) {
            return;
        }
        chipGroupStyleCategory.setOnCheckedStateChangeListener((group, checkedIds) -> {
            int id = checkedIds.isEmpty() ? R.id.chipCatAll : checkedIds.get(0);
            boolean showAll = (id == R.id.chipCatAll);
            if (cardSectionWallpaper != null) {
                cardSectionWallpaper.setVisibility(showAll || id == R.id.chipCatWallpaper ? View.VISIBLE : View.GONE);
            }
            if (cardColorTheme != null) {
                cardColorTheme.setVisibility(showAll || id == R.id.chipCatColors ? View.VISIBLE : View.GONE);
            }
            if (cardSectionIconsGridClock != null) {
                cardSectionIconsGridClock.setVisibility(showAll || id == R.id.chipCatIconsGrid ? View.VISIBLE : View.GONE);
            }
            if (cardSectionDrawerMotion != null) {
                cardSectionDrawerMotion.setVisibility(showAll || id == R.id.chipCatMotion ? View.VISIBLE : View.GONE);
            }
        });
    }

    private void setupWallpaperList() {
        wallpaperPresetRecycler.setLayoutManager(
                new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        wallpaperAdapter = new WallpaperAdapter(WallpaperPresetRegistry.getPresets());
        wallpaperPresetRecycler.setAdapter(wallpaperAdapter);
    }

    private void setupColorSwatches() {
        for (int i = 0; i < wallpaperSwatches.length; i++) {
            final int slotIndex = i;
            wallpaperSwatches[i].setOnClickListener(v -> {
                UiPolishUtils.performTapHaptic(v);
                prefs.setColorSource(LauncherPreferences.COLOR_SOURCE_WALLPAPER);
                prefs.setWallpaperSeedIndex(slotIndex);
                ThemedIconHelper.clearCache();
                updateColorSwatches(true);
                updateLivePreview(true);
            });
        }

        List<BasicSwatchItem> basicItems = new ArrayList<>();
        basicItems.add(new BasicSwatchItem(false, LauncherPreferences.PALETTE_BLUE,
                getString(R.string.palette_blue), getColor(R.color.palette_blue_seed)));
        basicItems.add(new BasicSwatchItem(false, LauncherPreferences.PALETTE_SAGE,
                getString(R.string.palette_sage), getColor(R.color.palette_sage_seed)));
        basicItems.add(new BasicSwatchItem(false, LauncherPreferences.PALETTE_TERRACOTTA,
                getString(R.string.palette_terracotta), getColor(R.color.palette_terracotta_seed)));
        basicItems.add(new BasicSwatchItem(false, LauncherPreferences.PALETTE_LAVENDER,
                getString(R.string.palette_lavender), getColor(R.color.palette_lavender_seed)));
        basicItems.add(new BasicSwatchItem(false, LauncherPreferences.PALETTE_MONOCHROME,
                getString(R.string.palette_monochrome), getColor(R.color.palette_monochrome_seed)));
        basicItems.add(new BasicSwatchItem(false, LauncherPreferences.PALETTE_OCEAN,
                getString(R.string.palette_ocean), getColor(R.color.palette_ocean_seed)));
        basicItems.add(new BasicSwatchItem(false, LauncherPreferences.PALETTE_AMBER,
                getString(R.string.palette_amber), getColor(R.color.palette_amber_seed)));
        basicItems.add(new BasicSwatchItem(false, LauncherPreferences.PALETTE_ROSE,
                getString(R.string.palette_rose), getColor(R.color.palette_rose_seed)));
        basicItems.add(new BasicSwatchItem(false, LauncherPreferences.PALETTE_FOREST,
                getString(R.string.palette_forest), getColor(R.color.palette_forest_seed)));
        basicItems.add(new BasicSwatchItem(true, LauncherPreferences.COLOR_SOURCE_CUSTOM,
                getString(R.string.palette_custom), prefs.getCustomSeedColor()));

        basicColorSwatchRecycler.setLayoutManager(
                new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        basicSwatchAdapter = new BasicSwatchAdapter(basicItems);
        basicColorSwatchRecycler.setAdapter(basicSwatchAdapter);
    }

    private void setupControls() {
        btnApplyBestColor.setOnClickListener(v -> {
            UiPolishUtils.performTapHaptic(v);
            prefs.applyBestWallpaperColor();
            ThemedIconHelper.clearCache();
            bindCurrentValues();
            updateColorSwatches(true);
            updateLivePreview(true);
        });

        toggleThemeMode.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (bindingControls || !isChecked) return;
            UiPolishUtils.performTapHaptic(group);
            int targetMode = LauncherPreferences.THEME_SYSTEM;
            if (checkedId == R.id.btnThemeLight) {
                targetMode = LauncherPreferences.THEME_LIGHT;
            } else if (checkedId == R.id.btnThemeDark) {
                targetMode = LauncherPreferences.THEME_DARK;
            }
            if (targetMode != prefs.getThemeMode()) {
                prefs.setThemeMode(targetMode);
                ThemeHelper.applyNightMode(this);
                ThemedIconHelper.clearCache();
                recreateSmoothly();
            }
        });

        toggleColorTab.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            if (!bindingControls) {
                UiPolishUtils.performTapHaptic(group);
            }
            boolean showWallpaperTab = checkedId == R.id.btnTabWallpaperColors;
            containerWallpaperSwatches.setVisibility(showWallpaperTab ? View.VISIBLE : View.GONE);
            basicColorSwatchRecycler.setVisibility(showWallpaperTab ? View.GONE : View.VISIBLE);
        });

        chipGroupColorStyle.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (bindingControls || checkedIds.isEmpty()) return;
            UiPolishUtils.performTapHaptic(group);
            int id = checkedIds.get(0);
            String styleId = MonetColorScheme.STYLE_TONAL_SPOT;
            if (id == R.id.chipStyleVibrant) {
                styleId = MonetColorScheme.STYLE_VIBRANT;
            } else if (id == R.id.chipStyleExpressive) {
                styleId = MonetColorScheme.STYLE_EXPRESSIVE;
            } else if (id == R.id.chipStyleNeutral) {
                styleId = MonetColorScheme.STYLE_NEUTRAL;
            } else if (id == R.id.chipStyleMonochrome) {
                styleId = MonetColorScheme.STYLE_MONOCHROME;
            }
            prefs.setColorStyle(styleId);
            ThemedIconHelper.clearCache();
            updateColorSwatches(true);
            updateLivePreview(true);
        });

        toggleContrastLevel.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (bindingControls || !isChecked) return;
            UiPolishUtils.performTapHaptic(group);
            String contrastId = MonetColorScheme.CONTRAST_STANDARD;
            if (checkedId == R.id.btnContrastMedium) {
                contrastId = MonetColorScheme.CONTRAST_MEDIUM;
            } else if (checkedId == R.id.btnContrastHigh) {
                contrastId = MonetColorScheme.CONTRAST_HIGH;
            }
            prefs.setContrastLevel(contrastId);
            ThemedIconHelper.clearCache();
            updateColorSwatches(true);
            updateLivePreview(true);
        });

        switchThemedIcons.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (bindingControls) return;
            UiPolishUtils.performTapHaptic(buttonView);
            prefs.setThemedIconsEnabled(isChecked);
            ThemedIconHelper.clearCache();
            updateLivePreview(true);
        });

        chipGroupIconShape.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (bindingControls || checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            UiPolishUtils.performTapHaptic(group);
            String shape = LauncherPreferences.SHAPE_SQUIRCLE;
            if (id == R.id.chipShapeCircle) {
                shape = LauncherPreferences.SHAPE_CIRCLE;
            } else if (id == R.id.chipShapeRounded) {
                shape = LauncherPreferences.SHAPE_ROUNDED_SQUARE;
            } else if (id == R.id.chipShapeTeardrop) {
                shape = LauncherPreferences.SHAPE_TEARDROP;
            } else if (id == R.id.chipShapePebble) {
                shape = LauncherPreferences.SHAPE_PEBBLE;
            }
            prefs.setIconShape(shape);
            ThemedIconHelper.clearCache();
            updateLivePreview(false);
        });

        toggleGridPreset.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (bindingControls || !isChecked) return;
            UiPolishUtils.performTapHaptic(group);
            String grid = LauncherPreferences.GRID_4X5;
            if (checkedId == R.id.btnGrid4x4) {
                grid = LauncherPreferences.GRID_4X4;
            } else if (checkedId == R.id.btnGrid5x5) {
                grid = LauncherPreferences.GRID_5X5;
            } else if (checkedId == R.id.btnGrid5x6) {
                grid = LauncherPreferences.GRID_5X6;
            }
            prefs.setGridPreset(grid);
            updateLivePreview(false);
        });

        chipGroupClockStyle.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (bindingControls || checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            UiPolishUtils.performTapHaptic(group);
            String style = LauncherPreferences.CLOCK_STACKED;
            if (id == R.id.chipClockCompact) {
                style = LauncherPreferences.CLOCK_COMPACT;
            } else if (id == R.id.chipClockAnalog) {
                style = LauncherPreferences.CLOCK_ANALOG;
            }
            prefs.setClockStyle(style);
            updateLivePreview(false);
        });

        switchHomeLabels.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (bindingControls) return;
            UiPolishUtils.performTapHaptic(buttonView);
            prefs.setShowHomeLabels(isChecked);
            updateLivePreview(false);
        });

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            sliderDrawerBlur.setEnabled(false);
            textBlurApiNote.setVisibility(View.VISIBLE);
        } else {
            sliderDrawerBlur.addOnChangeListener((slider, value, fromUser) -> {
                textBlurValue.setText(Math.round(value) + "dp");
                if (fromUser) {
                    prefs.setDrawerBlurRadius(value);
                }
            });
        }

        sliderDrawerOpacity.addOnChangeListener((slider, value, fromUser) -> {
            int percent = Math.round(value);
            textOpacityValue.setText(percent + "%");
            if (fromUser) {
                prefs.setDrawerOpacity(percent / 100f);
            }
        });

        toggleAnimationSpeed.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (bindingControls || !isChecked) return;
            UiPolishUtils.performTapHaptic(group);
            String speed = LauncherPreferences.SPEED_STANDARD;
            if (checkedId == R.id.btnSpeedSnappy) {
                speed = LauncherPreferences.SPEED_SNAPPY;
            } else if (checkedId == R.id.btnSpeedReduced) {
                speed = LauncherPreferences.SPEED_REDUCED;
            }
            prefs.setAnimationSpeed(speed);
        });
    }

    private void bindCurrentValues() {
        bindingControls = true;
        try {
            int mode = prefs.getThemeMode();
            if (mode == LauncherPreferences.THEME_LIGHT) {
                toggleThemeMode.check(R.id.btnThemeLight);
            } else if (mode == LauncherPreferences.THEME_DARK) {
                toggleThemeMode.check(R.id.btnThemeDark);
            } else {
                toggleThemeMode.check(R.id.btnThemeSystem);
            }

            boolean isWallpaperSource = LauncherPreferences.COLOR_SOURCE_WALLPAPER.equals(prefs.getColorSource());
            toggleColorTab.check(isWallpaperSource ? R.id.btnTabWallpaperColors : R.id.btnTabBasicColors);
            containerWallpaperSwatches.setVisibility(isWallpaperSource ? View.VISIBLE : View.GONE);
            basicColorSwatchRecycler.setVisibility(isWallpaperSource ? View.GONE : View.VISIBLE);

            String styleId = prefs.getColorStyle();
            if (MonetColorScheme.STYLE_VIBRANT.equals(styleId)) {
                chipGroupColorStyle.check(R.id.chipStyleVibrant);
            } else if (MonetColorScheme.STYLE_EXPRESSIVE.equals(styleId)) {
                chipGroupColorStyle.check(R.id.chipStyleExpressive);
            } else if (MonetColorScheme.STYLE_NEUTRAL.equals(styleId)) {
                chipGroupColorStyle.check(R.id.chipStyleNeutral);
            } else if (MonetColorScheme.STYLE_MONOCHROME.equals(styleId)) {
                chipGroupColorStyle.check(R.id.chipStyleMonochrome);
            } else {
                chipGroupColorStyle.check(R.id.chipStyleTonalSpot);
            }

            String contrastId = prefs.getContrastLevel();
            if (MonetColorScheme.CONTRAST_MEDIUM.equals(contrastId)) {
                toggleContrastLevel.check(R.id.btnContrastMedium);
            } else if (MonetColorScheme.CONTRAST_HIGH.equals(contrastId)) {
                toggleContrastLevel.check(R.id.btnContrastHigh);
            } else {
                toggleContrastLevel.check(R.id.btnContrastStandard);
            }

            switchThemedIcons.setChecked(prefs.isThemedIconsEnabled());

            String shape = prefs.getIconShape();
            if (LauncherPreferences.SHAPE_CIRCLE.equals(shape)) {
                chipGroupIconShape.check(R.id.chipShapeCircle);
            } else if (LauncherPreferences.SHAPE_ROUNDED_SQUARE.equals(shape)) {
                chipGroupIconShape.check(R.id.chipShapeRounded);
            } else if (LauncherPreferences.SHAPE_TEARDROP.equals(shape)) {
                chipGroupIconShape.check(R.id.chipShapeTeardrop);
            } else if (LauncherPreferences.SHAPE_PEBBLE.equals(shape)) {
                chipGroupIconShape.check(R.id.chipShapePebble);
            } else {
                chipGroupIconShape.check(R.id.chipShapeSquircle);
            }

            String grid = prefs.getGridPreset();
            if (LauncherPreferences.GRID_4X4.equals(grid)) {
                toggleGridPreset.check(R.id.btnGrid4x4);
            } else if (LauncherPreferences.GRID_5X5.equals(grid)) {
                toggleGridPreset.check(R.id.btnGrid5x5);
            } else if (LauncherPreferences.GRID_5X6.equals(grid)) {
                toggleGridPreset.check(R.id.btnGrid5x6);
            } else {
                toggleGridPreset.check(R.id.btnGrid4x5);
            }

            String clockStyle = prefs.getClockStyle();
            if (LauncherPreferences.CLOCK_COMPACT.equals(clockStyle)) {
                chipGroupClockStyle.check(R.id.chipClockCompact);
            } else if (LauncherPreferences.CLOCK_ANALOG.equals(clockStyle)) {
                chipGroupClockStyle.check(R.id.chipClockAnalog);
            } else {
                chipGroupClockStyle.check(R.id.chipClockStacked);
            }

            switchHomeLabels.setChecked(prefs.isShowHomeLabels());

            float blur = Math.max(0f, Math.min(32f, Math.round(prefs.getDrawerBlurRadius() / 2f) * 2f));
            sliderDrawerBlur.setValue(blur);
            textBlurValue.setText(Math.round(blur) + "dp");

            int opacityPct = Math.max(75, Math.min(98, Math.round(prefs.getDrawerOpacity() * 100f)));
            sliderDrawerOpacity.setValue(opacityPct);
            textOpacityValue.setText(opacityPct + "%");

            String speed = prefs.getAnimationSpeed();
            if (LauncherPreferences.SPEED_SNAPPY.equals(speed)) {
                toggleAnimationSpeed.check(R.id.btnSpeedSnappy);
            } else if (LauncherPreferences.SPEED_REDUCED.equals(speed)) {
                toggleAnimationSpeed.check(R.id.btnSpeedReduced);
            } else {
                toggleAnimationSpeed.check(R.id.btnSpeedStandard);
            }
        } finally {
            bindingControls = false;
        }
    }

    private void updateColorSwatches(boolean animate) {
        MonetColorScheme active = MonetColorScheme.fromPreferences(this);
        String styleId = prefs.getColorStyle();
        String contrastId = prefs.getContrastLevel();
        boolean isDark = active.isDark;
        boolean isWallpaperSource = LauncherPreferences.COLOR_SOURCE_WALLPAPER.equals(prefs.getColorSource());
        int activeSeedIndex = prefs.getWallpaperSeedIndex();

        int[] seeds = prefs.getExtractedSeeds();
        for (int i = 0; i < wallpaperSwatches.length; i++) {
            int seed = (i < seeds.length) ? seeds[i] : active.seedColor;
            MonetColorScheme swatchScheme = MonetColorScheme.generate(seed, styleId, contrastId, isDark);
            wallpaperSwatches[i].setScheme(swatchScheme);
            wallpaperSwatches[i].setRingColor(active.primary);
            wallpaperSwatches[i].setSelectedState(isWallpaperSource && i == activeSeedIndex, animate);
        }

        if (basicSwatchAdapter != null) {
            basicSwatchAdapter.refresh(active, styleId, contrastId, isDark);
        }
    }

    private void updateLivePreview(boolean animate) {
        MonetColorScheme scheme = MonetColorScheme.fromPreferences(this);
        float speedMult = prefs.getAnimationSpeedMultiplier();

        // 1. Apply active Monet scheme to page chrome & controls smoothly
        applyActiveSchemeToUi(scheme, animate, speedMult);

        // 2. Preview wallpaper (async downsampled decode for custom files)
        String wallpaperType = prefs.getWallpaperType();
        if (LauncherPreferences.WALLPAPER_TYPE_CUSTOM_FILE.equals(wallpaperType)) {
            String customPath = prefs.getWallpaperCustomPath();
            if (customPath.equals(lastDecodedCustomPath) && cachedCustomPreviewBitmap != null && !cachedCustomPreviewBitmap.isRecycled()) {
                previewWallpaperImage.setImageBitmap(cachedCustomPreviewBitmap);
            } else {
                previewWallpaperImage.setImageDrawable(
                        WallpaperPresetRegistry.createWallpaperDrawable(this, prefs.getWallpaperPresetResName()));
                loadCustomPreviewAsync(customPath);
            }
        } else {
            lastDecodedCustomPath = "";
            cachedCustomPreviewBitmap = null;
            previewWallpaperImage.setImageDrawable(
                    WallpaperPresetRegistry.createWallpaperDrawable(this, prefs.getWallpaperPresetResName()));
        }

        // 3. Preview clock style & adaptive contrast
        Date now = new Date();
        previewClockDate.setText(new SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(now));
        String clockStyle = prefs.getClockStyle();
        boolean isLightWall = WallpaperPresetRegistry.isWallpaperLight(this);
        int textColor = isLightWall ? 0xFF1F1F1F : Color.WHITE;
        previewClockDate.setTextColor(textColor);
        previewClockTime.setTextColor(textColor);

        previewAnalogDial.setBackgroundTintList(ColorStateList.valueOf(scheme.primaryContainer));
        if (previewAnalogText != null) {
            previewAnalogText.setTextColor(scheme.onPrimaryContainer);
        }

        if (LauncherPreferences.CLOCK_ANALOG.equals(clockStyle)) {
            previewClockTime.setVisibility(View.GONE);
            previewAnalogDial.setVisibility(View.VISIBLE);
        } else if (LauncherPreferences.CLOCK_COMPACT.equals(clockStyle)) {
            previewAnalogDial.setVisibility(View.GONE);
            previewClockTime.setVisibility(View.VISIBLE);
            previewClockTime.setTextSize(28f);
            previewClockTime.setText(new SimpleDateFormat("h:mm a", Locale.getDefault()).format(now));
        } else {
            previewAnalogDial.setVisibility(View.GONE);
            previewClockTime.setVisibility(View.VISIBLE);
            previewClockTime.setTextSize(40f);
            previewClockTime.setText(new SimpleDateFormat("h:mm a", Locale.getDefault()).format(now));
        }

        // 4. Preview icon shape, themed tint, and home labels
        String shapeId = prefs.getIconShape();
        boolean themed = prefs.isThemedIconsEnabled();
        boolean showLabels = prefs.isShowHomeLabels();
        int[] defaultFills = {
                getColor(R.color.accent_blue),
                getColor(R.color.accent_green),
                getColor(R.color.accent_yellow),
                getColor(R.color.palette_lavender_seed)
        };

        for (int i = 0; i < 4; i++) {
            FrameLayout slot = previewIconSlots[i];
            ImageView icon = previewIconImages[i];
            TextView label = previewIconLabels[i];

            if (themed) {
                DynamicColorApplier.tintBackground(slot, scheme.primaryContainer, animate, speedMult);
                DynamicColorApplier.tintImage(icon, scheme.onPrimaryContainer, animate, speedMult);
            } else {
                DynamicColorApplier.tintBackground(slot, defaultFills[i], animate, speedMult);
                DynamicColorApplier.tintImage(icon, Color.WHITE, animate, speedMult);
            }
            IconShapeHelper.applyIconShape(slot, shapeId);

            label.setVisibility(showLabels ? View.VISIBLE : View.INVISIBLE);
            label.setTextColor(textColor);
        }

        // 5. Summary chip
        String clockLabel = LauncherPreferences.CLOCK_ANALOG.equals(clockStyle)
                ? getString(R.string.preview_clock_analog)
                : (LauncherPreferences.CLOCK_COMPACT.equals(clockStyle)
                    ? getString(R.string.preview_clock_compact)
                    : getString(R.string.preview_clock_stacked));
        previewConfigChip.setText(
                prefs.getGridPreset().replace("x", "×")
                        + " • " + IconShapeHelper.getShapeDisplayName(shapeId)
                        + " • " + clockLabel
        );
    }

    private void applyActiveSchemeToUi(@NonNull MonetColorScheme scheme, boolean animate, float speedMult) {
        int strokePx = Math.round(getResources().getDisplayMetrics().density);
        DynamicColorApplier.tintBackground(rootView, scheme.surface, animate, speedMult);
        DynamicColorApplier.tintBackground(appBar, scheme.surface, animate, speedMult);
        DynamicColorApplier.applyToolbar(toolbar, scheme);
        DynamicColorApplier.applyCard(livePreviewCard, scheme.surfaceContainerLowest, scheme.outlineVariant, strokePx);
        DynamicColorApplier.applyCard(cardColorTheme, scheme.surfaceContainer, scheme.outlineVariant, 0);

        btnApplyBestColor.setBackgroundTintList(ColorStateList.valueOf(scheme.secondaryContainer));
        btnApplyBestColor.setTextColor(scheme.onSecondaryContainer);
        btnApplyBestColor.setIconTint(ColorStateList.valueOf(scheme.onSecondaryContainer));

        DynamicColorApplier.applyToggleGroup(toggleThemeMode, scheme);
        DynamicColorApplier.applyToggleGroup(toggleColorTab, scheme);
        DynamicColorApplier.applyToggleGroup(toggleContrastLevel, scheme);
        DynamicColorApplier.applyToggleGroup(toggleGridPreset, scheme);
        DynamicColorApplier.applyToggleGroup(toggleAnimationSpeed, scheme);

        DynamicColorApplier.applyChipGroup(chipGroupColorStyle, scheme);
        DynamicColorApplier.applyChipGroup(chipGroupIconShape, scheme);
        DynamicColorApplier.applyChipGroup(chipGroupClockStyle, scheme);

        DynamicColorApplier.applySwitch(switchThemedIcons, scheme);
        DynamicColorApplier.applySwitch(switchHomeLabels, scheme);

        DynamicColorApplier.applySlider(sliderDrawerBlur, scheme);
        DynamicColorApplier.applySlider(sliderDrawerOpacity, scheme);
        DynamicColorApplier.tintText(textBlurValue, scheme.primary, animate, speedMult);
        DynamicColorApplier.tintText(textOpacityValue, scheme.primary, animate, speedMult);
    }

    private void loadCustomPreviewAsync(@NonNull String customPath) {
        if (customPath.isEmpty() || previewExecutor.isShutdown()) {
            return;
        }
        previewExecutor.execute(() -> {
            Bitmap decoded = null;
            File custom = new File(customPath);
            if (custom.exists()) {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(custom.getAbsolutePath(), bounds);
                int sampleSize = 1;
                int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
                while (maxDim / sampleSize > 720) {
                    sampleSize *= 2;
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sampleSize;
                opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                decoded = BitmapFactory.decodeFile(custom.getAbsolutePath(), opts);
            }
            final Bitmap finalBitmap = decoded;
            previewMainHandler.post(() -> {
                if (isFinishing() || isDestroyed()) {
                    if (finalBitmap != null && !finalBitmap.isRecycled()) {
                        finalBitmap.recycle();
                    }
                    return;
                }
                if (finalBitmap != null && LauncherPreferences.WALLPAPER_TYPE_CUSTOM_FILE.equals(prefs.getWallpaperType())
                        && customPath.equals(prefs.getWallpaperCustomPath())) {
                    lastDecodedCustomPath = customPath;
                    cachedCustomPreviewBitmap = finalBitmap;
                    previewWallpaperImage.setImageBitmap(finalBitmap);
                }
            });
        });
    }

    private void openGalleryPicker() {
        if (isFinishing() || isDestroyed() || getSupportFragmentManager().isStateSaved()) {
            return;
        }
        GalleryPickerBottomSheet sheet = GalleryPickerBottomSheet.newInstance();
        sheet.setOnWallpaperPickedListener((savedPath, extractedSeeds, isLight) -> {
            Toast.makeText(this, R.string.wallpaper_applied, Toast.LENGTH_SHORT).show();
            ThemedIconHelper.clearCache();
            wallpaperAdapter.notifyDataSetChanged();
            updateColorSwatches(true);
            updateLivePreview(true);
        });
        sheet.show(getSupportFragmentManager(), "gallery_picker");
    }

    private void openCustomColorPicker() {
        if (isFinishing() || isDestroyed() || getSupportFragmentManager().isStateSaved()) {
            return;
        }
        CustomColorPickerBottomSheet sheet = CustomColorPickerBottomSheet.newInstance(
                prefs.getCustomSeedColor(),
                prefs.getColorStyle(),
                prefs.getContrastLevel()
        );
        sheet.setOnColorSelectedListener(argbColor -> {
            prefs.setCustomSeedColor(argbColor);
            prefs.setColorSource(LauncherPreferences.COLOR_SOURCE_CUSTOM);
            ThemedIconHelper.clearCache();
            updateColorSwatches(true);
            updateLivePreview(true);
        });
        sheet.show(getSupportFragmentManager(), "custom_color_picker");
    }

    private void recreateSmoothly() {
        recreate();
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private final class WallpaperAdapter extends RecyclerView.Adapter<WallpaperAdapter.VH> {
        private static final int TYPE_PHOTOS = 0;
        private static final int TYPE_PRESET = 1;
        private final List<WallpaperPresetRegistry.PresetWallpaper> presets;

        WallpaperAdapter(@NonNull List<WallpaperPresetRegistry.PresetWallpaper> presets) {
            this.presets = presets;
        }

        @Override
        public int getItemViewType(int position) {
            return position == 0 ? TYPE_PHOTOS : TYPE_PRESET;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_wallpaper_preset, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            MonetColorScheme active = MonetColorScheme.fromPreferences(WallpaperStyleActivity.this);
            float density = getResources().getDisplayMetrics().density;

            if (getItemViewType(position) == TYPE_PHOTOS) {
                boolean isCustomSelected = LauncherPreferences.WALLPAPER_TYPE_CUSTOM_FILE.equals(prefs.getWallpaperType());
                holder.image.setImageDrawable(null);
                holder.photosOverlay.setVisibility(View.VISIBLE);
                holder.title.setText(R.string.my_photos);
                holder.selectedBadge.setVisibility(isCustomSelected ? View.VISIBLE : View.GONE);
                holder.card.setStrokeWidth(Math.round((isCustomSelected ? 2.5f : 1f) * density));
                holder.card.setStrokeColor(isCustomSelected ? active.primary : active.outlineVariant);
                holder.itemView.setOnClickListener(v -> {
                    UiPolishUtils.performTapHaptic(v);
                    openGalleryPicker();
                });
                return;
            }

            WallpaperPresetRegistry.PresetWallpaper preset = presets.get(position - 1);
            boolean isSelected = LauncherPreferences.WALLPAPER_TYPE_PRESET.equals(prefs.getWallpaperType())
                    && preset.resName.equals(prefs.getWallpaperPresetResName());

            holder.photosOverlay.setVisibility(View.GONE);
            holder.image.setImageDrawable(
                    WallpaperPresetRegistry.createWallpaperDrawable(WallpaperStyleActivity.this, preset.resName));
            holder.title.setText(preset.title);
            holder.selectedBadge.setVisibility(isSelected ? View.VISIBLE : View.GONE);
            holder.card.setStrokeWidth(Math.round((isSelected ? 2.5f : 1f) * density));
            holder.card.setStrokeColor(isSelected ? active.primary : active.outlineVariant);

            holder.itemView.setOnClickListener(v -> {
                UiPolishUtils.performTapHaptic(v);
                WallpaperPresetRegistry.applyPresetSelection(WallpaperStyleActivity.this, preset);
                ThemedIconHelper.clearCache();
                if (!wallpaperPresetRecycler.isComputingLayout()) {
                    notifyItemRangeChanged(0, getItemCount());
                } else {
                    wallpaperPresetRecycler.post(() -> notifyItemRangeChanged(0, getItemCount()));
                }
                updateColorSwatches(true);
                updateLivePreview(true);
                MonetColorExtractor.extractFromPresetAsync(WallpaperStyleActivity.this, preset, result -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (preset.resName.equals(prefs.getWallpaperPresetResName())
                            && LauncherPreferences.WALLPAPER_TYPE_PRESET.equals(prefs.getWallpaperType())) {
                        if (!Arrays.equals(result.seeds, prefs.getExtractedSeeds())
                                || result.isLightWallpaper != prefs.isWallpaperLight()) {
                            MonetColorExtractor.persistResult(WallpaperStyleActivity.this, result);
                            updateColorSwatches(true);
                            updateLivePreview(true);
                        }
                    }
                });
            });
        }

        @Override
        public int getItemCount() {
            return presets.size() + 1;
        }

        final class VH extends RecyclerView.ViewHolder {
            final MaterialCardView card;
            final ImageView image;
            final LinearLayout photosOverlay;
            final View selectedBadge;
            final TextView title;

            VH(@NonNull View itemView) {
                super(itemView);
                card = itemView.findViewById(R.id.wallpaperPresetCard);
                image = itemView.findViewById(R.id.wallpaperPresetImage);
                photosOverlay = itemView.findViewById(R.id.wallpaperPhotosOverlay);
                selectedBadge = itemView.findViewById(R.id.wallpaperSelectedBadge);
                title = itemView.findViewById(R.id.wallpaperPresetTitle);
            }
        }
    }

    private static final class BasicSwatchItem {
        final boolean isCustomTile;
        final String paletteId;
        final String label;
        final int seedColor;

        BasicSwatchItem(boolean isCustomTile, String paletteId, String label, int seedColor) {
            this.isCustomTile = isCustomTile;
            this.paletteId = paletteId;
            this.label = label;
            this.seedColor = seedColor;
        }
    }

    private final class BasicSwatchAdapter extends RecyclerView.Adapter<BasicSwatchAdapter.VH> {
        private final List<BasicSwatchItem> items;
        private MonetColorScheme activeScheme;
        private String styleId;
        private String contrastId;
        private boolean isDark;

        BasicSwatchAdapter(@NonNull List<BasicSwatchItem> items) {
            this.items = items;
            this.activeScheme = MonetColorScheme.fromPreferences(WallpaperStyleActivity.this);
            this.styleId = prefs.getColorStyle();
            this.contrastId = prefs.getContrastLevel();
            this.isDark = activeScheme.isDark;
        }

        void refresh(@NonNull MonetColorScheme active, @NonNull String styleId,
                     @NonNull String contrastId, boolean isDark) {
            this.activeScheme = active;
            this.styleId = styleId;
            this.contrastId = contrastId;
            this.isDark = isDark;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_color_swatch, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            BasicSwatchItem item = items.get(position);
            String colorSource = prefs.getColorSource();
            boolean isCustomSource = LauncherPreferences.COLOR_SOURCE_CUSTOM.equals(colorSource);
            boolean isPresetSource = LauncherPreferences.COLOR_SOURCE_PRESET.equals(colorSource);

            holder.label.setText(item.label);
            holder.label.setTextColor(activeScheme.onSurfaceVariant);
            holder.swatch.setRingColor(activeScheme.primary);

            if (item.isCustomTile) {
                int customColor = prefs.getCustomSeedColor();
                holder.swatch.setCustomAddTileColors(activeScheme.surfaceContainerHigh, activeScheme.onSurface);
                holder.swatch.setCustomAddMode(true, isCustomSource ? customColor : 0);
                if (isCustomSource) {
                    holder.swatch.setScheme(MonetColorScheme.generate(customColor, styleId, contrastId, isDark));
                }
                holder.swatch.setSelectedState(isCustomSource, false);
                holder.swatch.setOnClickListener(v -> {
                    UiPolishUtils.performTapHaptic(v);
                    openCustomColorPicker();
                });
                return;
            }

            boolean selected = isPresetSource && item.paletteId.equals(prefs.getPaletteId());
            MonetColorScheme swatchScheme = MonetColorScheme.generate(item.seedColor, styleId, contrastId, isDark);
            holder.swatch.setCustomAddMode(false, 0);
            holder.swatch.setScheme(swatchScheme);
            holder.swatch.setSelectedState(selected, false);
            holder.swatch.setOnClickListener(v -> {
                UiPolishUtils.performTapHaptic(v);
                prefs.setColorSource(LauncherPreferences.COLOR_SOURCE_PRESET);
                prefs.setPaletteId(item.paletteId);
                ThemedIconHelper.clearCache();
                updateColorSwatches(true);
                updateLivePreview(true);
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        final class VH extends RecyclerView.ViewHolder {
            final MonetSwatchView swatch;
            final TextView label;

            VH(@NonNull View itemView) {
                super(itemView);
                swatch = itemView.findViewById(R.id.swatchView);
                label = itemView.findViewById(R.id.swatchLabel);
            }
        }
    }
}
