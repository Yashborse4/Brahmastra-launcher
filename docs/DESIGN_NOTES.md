# Brahmastra Launcher — Design Notes

Concise summary of the Material 3 / Monet dynamic color and Pixel-inspired launcher architecture. Replaces five earlier research and specification drafts.

## 1. Dynamic Color (Monet) Engine

- **Pure-Java tonal math (`utils/MonetColorScheme.java`)**: Generates Material 3 Light and Dark palettes across API 29–35 using zero `@RestrictTo` Material internal APIs and zero reflection, so it runs identically on-device and in JVM unit tests (`MonetColorEngineTest`).
- **5 color style variants**: `tonal_spot`, `vibrant`, `expressive`, `neutral`, `monochrome`.
- **3 contrast levels**: `standard` (≥ 4.5:1 text, ≥ 3.0:1 UI), `medium` (≥ 5.5:1 text, ≥ 3.0:1 UI), `high` (≥ 7.0:1 text, ≥ 4.5:1 UI).
- **4-seed wallpaper extraction (`utils/MonetColorExtractor.java`)**: Extracts up to 4 hue-diverse seeds (≥ 28° circular hue separation) from the active wallpaper; falls back to 4 distinct synthesized tones for monochrome/low-chroma wallpapers.
- **9 basic preset palettes (`utils/LauncherPreferences.java`)**: `blue`, `sage`, `terracotta`, `lavender`, `monochrome`, `ocean`, `amber`, `rose`, `forest` — plus custom HSL/Hex picker (`sheets/CustomColorPickerBottomSheet.java`).
- **Color sources**: `wallpaper` (auto-extracted), `preset`, or `custom`. All selections persist in `LauncherPreferences` and apply at runtime via `utils/DynamicColorApplier.java` and `utils/ThemeHelper.java`.
- **Monochrome themed icons (`utils/ThemedIconHelper.java`)**: Optional toggle tints launcher icons to the active tonal accent scheme.

## 2. Home Screen & App Drawer

- **Single launcher activity (`ModernLauncherActivity.java`)**: Edge-to-edge Pixel-style canvas with `ViewPager2` (`adapters/HomePagerAdapter.java`), trailing **+ Customize** page, drag-and-drop home tile reordering, translucent dock (up to 5 slots), and page indicator (`views/PageIndicatorView.java`).
- **In-place frosted-glass app drawer**: Interactive bottom sheet with real-time `RenderEffect` blur (`API 31+`), configurable opacity, suggested apps strip (`adapters/SuggestedAppsAdapter.java` + `utils/AppUsageTracker.java`), search pill, and alphabet fast scroller (`views/AlphabetFastScrollerView.java`).
- **Built-in Material 3 widgets (`widgets/WidgetRegistry.java`, `widgets/WidgetSlotHost.java`)**:
  - `views/AtAGlanceView.java` — Date, status & quick summary
  - `views/PixelClockWidgetView.java` — `stacked`, `compact`, and `analog` clock styles
  - `views/DeviceHealthWidgetView.java` — Battery & storage card
  - `views/QuickActionsWidgetView.java` — Kiosk-safe quick shortcuts
  - `views/SessionShiftWidgetView.java` — Active user session & shift note
- **Icon shapes (`utils/IconShapeHelper.java`)**: `squircle`, `circle`, `rounded_square`, `teardrop`, `pebble`.
- **Grid presets**: `4x4`, `4x5`, `5x5`, `5x6`, plus optional home tile labels.
- **Long-press sheets (`sheets/`)**: `HomeOptionsBottomSheet`, `AppContextBottomSheet`, `WidgetPickerBottomSheet`, `GalleryPickerBottomSheet`, and `CustomColorPickerBottomSheet`.

## 3. Wallpaper & Style Hub

- **`WallpaperStyleActivity.java`**: Unified customization screen for wallpaper presets (`utils/WallpaperPresetRegistry.java`), gallery/custom file wallpapers (`utils/WallpaperManager.java` with off-thread bitmap decoding), Light/Dark/System theme mode, 2-tab Monet swatch selector (`views/MonetSwatchView.java`), color style & contrast controls, icon shape, themed icons, grid preset, clock style, drawer blur/opacity, and animation speed (`standard`, `snappy`, `reduced`).
- **Built-in presets**: Material mesh gradients (`aurora`, `sunset`, `ocean`, `lavender`, `obsidian`) and M3 tonal presets (`pixel_bloom`, `sage`, `terracotta`, `monochrome`).

## 4. Kiosk Security Invariants

UI and theming work must never weaken:
- Persistent `HOME` lock and Lock Task mode (`BrahmastraDeviceAdminReceiver`).
- Settings package blocking via centralized `AppConfig.isSettingsPackage()`.
- Power Off / Quick Settings / Settings Accessibility interception (`LockScreenProtectorService`).
- Mandatory unlock authentication (`UnlockReceiver`, `BootReceiver`, `SessionManager`).
- Whitelist enforcement via `AppConfig.isAppAllowed()`.

## 5. Key Dependencies

- `androidx.viewpager2:viewpager2` (multi-page home canvas)
- `androidx.palette:palette` (color quantization fallback)
- `androidx.dynamicanimation:dynamicanimation` (spring physics & drawer motion)
- `com.google.android.material:material` (Material 3 components & theming)
- `com.airbnb.android:lottie` (legacy transition utility)
