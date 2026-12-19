# Pixel Launcher & Material 3 (Material You) Technical Research Report — Brahmastra Launcher

**Target Codebase:** `D:\HAL Project\My Final Brahm\Brahm\Brahmastra`  
**Build Profile:** Android Gradle Plugin `8.13.0` | `compileSdk = 35` | `minSdk = 29` (Android 10) | `targetSdk = 35` (Android 15) | Java 11 (`kotlin-android` plugin currently commented out in `app/build.gradle.kts`)  
**Existing UI Libraries:** `com.google.android.material:material:1.12.0`, `androidx.appcompat:appcompat:1.6.1`, `androidx.activity:activity:1.8.0`, `androidx.constraintlayout:constraintlayout:2.1.4`, `androidx.recyclerview:recyclerview:1.3.2`, `androidx.core:core-ktx:1.16.0`, `com.airbnb.android:lottie:6.4.0`

---

## 1. Executive Summary & Current Codebase Audit

Brahmastra already has a strong foundation in `ModernLauncherActivity.java`, `AdvancedAnimationUtils.java` (including `PIXEL_SPATIAL_*` and `PIXEL_EFFECTS_*` spring constants), `UiPolishUtils.java` (`RenderEffect` blur, `WindowCompat.setDecorFitsSystemWindows`, haptics), and `IconCache.java`. However, an inspection of the current source and XML reveals key gaps preventing authentic Pixel Launcher & Material 3 (Material You) behavior:

1. **Theme & Color Hardcoding Breaks Light Mode and Dynamic Color:**
   - `res/values/colors.xml` contains the **same dark hex values** (`#131316`, `#1E1F22`, `#E3E3E3`) as `res/values-night/colors.xml`, so `Theme.Material3.DayNight.NoActionBar` has no true Light theme palette.
   - `activity_login.xml`, `activity_admin_dashboard.xml`, `activity_whitelist_apps.xml`, `item_app_modern.xml`, and `activity_modern_launcher.xml` hardcode `#131316`, `#1E1F22`, `#282A2E`, `#FFFFFF`, and `#94A3B8` instead of M3 theme attributes (`?attr/colorSurface`, `?attr/colorSurfaceContainer`, `?attr/colorOnSurface`, `?attr/colorPrimaryContainer`).
   - `DynamicColors.applyToActivitiesIfAvailable` / `DynamicColors.applyToActivityIfAvailable` is not called anywhere yet.
2. **Home Screen & Dock Structural Gaps:**
   - Single static `RecyclerView` (`quickAccessRecyclerView`) inside `homeContentArea` with no `ViewPager2` multi-page canvas, no widget slots, and no long-press home menu (customization currently lives in a toolbar 3-dot overflow menu).
   - `item_dock_app.xml` uses `android:layout_width="0dp"` + `android:layout_weight="1"` inside a `RecyclerView` using `LinearLayoutManager(HORIZONTAL)` — `layout_weight` is ignored by `RecyclerView`, risking zero-width or uneven dock slots.
   - `ModernAppAdapter` and `ModernDockAdapter` pass `32f` dp to `UiPolishUtils.applySquircleClip(container, 32f)` on a `52dp`/`56dp` box, which clips to a circle rather than a true squircle or selectable icon shape, and has no monochrome/themed icon support.
3. **App Drawer Gaps:**
   - `ModernLauncherActivity` already uses an in-activity `BottomSheetBehavior` (`appDrawerContainer` inside `appDrawerCoordinator`) with `RenderEffect` blur on `wallpaperImageView` (good — avoid launching `AppDrawerActivity`!).
   - Missing Pixel features in the drawer: Suggested/Frequent Apps strip, A–Z fast-scroller rail + floating letter bubble, customizable grid density (`4x4`, `4x5`, `5x5`, `5x6`), labels toggle, and long-press app context sheet.
4. **Legacy Components on Secondary Screens:**
   - `AdminDashboardActivity` and `WhitelistAppsActivity` use legacy `SwitchMaterial` instead of M3 `MaterialSwitch`, lack `UiPolishUtils.enableEdgeToEdge` + `WindowInsetsCompat` padding, and `AdminDashboardActivity` injects views programmatically alongside hardcoded card styling.
5. **Kotlin Plugin Status:**
   - `alias(libs.plugins.kotlin.android)` is commented out in `app/build.gradle.kts`. **All new code should be written in Java 11 + XML** to guarantee clean compilation without altering the build toolchain.

---

## 2. Kiosk Security Invariants (MUST NOT BE BROKEN)

Every UI, widget, drawer, and customization feature **must preserve** Brahmastra's enterprise kiosk protections:

| Security Invariant | Where Enforced | Required Constraint for New UI/Features |
|---|---|---|
| **Sole HOME Launcher & Back/Key Lock** | `AndroidManifest.xml`, `BaseKioskActivity`, `ModernLauncherActivity` | `ModernLauncherActivity` remains the sole `HOME`/`LAUNCHER` activity (`isKioskRootActivity() == true`, `allowBackExit() == false`). Back press in `ModernLauncherActivity` only collapses open sheets/drawers (`BottomSheetBehavior.STATE_HIDDEN`), never exits the app. |
| **Whitelist Enforcement** | `AppConfig.isAppAllowed`, `getEffectiveAllowedPackages`, `isShowAllAppsEnabled`, `getAppConfigSignature` | Home tiles, Dock apps, Suggested/Frequent apps, App Drawer grid, Search results, Quick Actions widget shortcuts, and Pin-to-Home / Add-to-Dock actions **must filter strictly** through `AppConfig` and re-sync when `ACTION_REFRESH_APP_LIST` / `ACTION_APP_CHANGED` or `getAppConfigSignature()` changes. |
| **Settings & App-Info Lock** | `ModernLauncherActivity.promptAdminPasswordForSettings`, `LockScreenProtectorService` | `LockScreenProtectorService` blocks `com.android.settings` for non-admin users unless `KEY_ALLOW_USER_SETTINGS` is true or `KEY_SETTINGS_UNLOCKED_UNTIL` is active. **Do NOT launch `ACTION_APPLICATION_DETAILS_SETTINGS` directly for non-admins** from the app long-press menu! Instead, show an in-app M3 App Details sheet (label, package, version, kiosk status) and gate "System App Info" behind `promptAdminPassword(...)`. Never expose "Uninstall" to non-admins. |
| **Watchdog Foreground Guard (`KioskPersistenceService`)** | `KioskPersistenceService.enforceKioskWatchdog()` (polls every 3s via `UsageStatsManager`) | For non-admin users, any external foreground package not in the whitelist is force-returned to `ModernLauncherActivity` within 3 seconds. **Implication:** A system Photo Picker (`PickVisualMedia` / `DocumentsUI`) opened by a non-admin user would be killed by the watchdog! Solve this by implementing an **in-app `MediaStore.Images.Media` gallery picker sheet** (using already-declared `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE`), plus curated built-in wallpapers, and gating external system picker fallback to Admins. |
| **Device Owner & LockTask Mode** | `BrahmastraDeviceAdminReceiver`, `ModernLauncherActivity.onResumeKiosk()` | `startLockTask()` is active when Device Owner permits. Custom widgets **must be in-process custom Views**, NOT external `AppWidgetHost` system widgets (which require `BIND_APPWIDGET` grants and break out of LockTask). |
| **Admin Auth & Logout Gate** | `SecureCredentialManager`, `SessionManager`, `AdminDashboardActivity.enforceAdminAccess()` | Logout from launcher and access to `AdminDashboardActivity` / `WhitelistAppsActivity` remain gated by Admin session / `promptAdminPassword`. Wallpaper & Style customization on the home screen can be user-accessible (configurable if admin wants to lock layout later via an optional pref), without exposing system Settings, ADB, Wi-Fi/BT overrides, or kiosk exit. |

---

## 3. Recommended Gradle Dependency Additions

Add cleanly to `gradle/libs.versions.toml` and `app/build.gradle.kts` (all stable AndroidX artifacts compatible with `compileSdk = 35`, `minSdk = 29`, Java 11, and AGP `8.13.0`):

```toml
# gradle/libs.versions.toml [versions]
viewpager2 = "1.1.0"
palette = "1.1.0"
dynamicanimation = "1.1.0"

# [libraries]
viewpager2 = { group = "androidx.viewpager2", name = "viewpager2", version.ref = "viewpager2" }
palette = { group = "androidx.palette", name = "palette", version.ref = "palette" }
dynamicanimation = { group = "androidx.dynamicanimation", name = "dynamicanimation", version.ref = "dynamicanimation" }
```

```kotlin
// app/build.gradle.kts dependencies
implementation(libs.viewpager2)
implementation(libs.palette)
implementation(libs.dynamicanimation)
```

*(Note: `dynamicanimation` is currently resolved transitively; declaring `1.1.0` explicitly guarantees `SpringAnimation` API stability. Material `1.12.0` already provides `DynamicColors`, `DynamicColorsOptions`, `MaterialSwitch`, `MaterialCardView`, `BottomSheetBehavior`, `BottomSheetDialog`, `ExtendedFloatingActionButton`, `MaterialShapeDrawable`, `ShapeAppearanceModel`, `ChipGroup`, and `MaterialAlertDialogBuilder`.)*

---

## 4. Feature & Implementation Blueprint

### 4.1 Material You Dynamic Color & Light/Dark Theme System

- **True Light & Dark M3 Tokens:**
  - Update `res/values/colors.xml` to a complete **Light** Material 3 tonal palette (`primary`, `onPrimary`, `primaryContainer`, `surface`, `surfaceContainerLowest..Highest`, `onSurface`, `onSurfaceVariant`, `outline`, `outlineVariant`) and keep `res/values-night/colors.xml` as the **Dark** Material 3 tonal palette.
  - Replace all hardcoded hex colors in layouts (`activity_login.xml`, `activity_admin_dashboard.xml`, `activity_whitelist_apps.xml`, `item_app_modern.xml`, `activity_modern_launcher.xml`) with `?attr/colorSurface`, `?attr/colorSurfaceContainer`, `?attr/colorSurfaceContainerHigh`, `?attr/colorOnSurface`, `?attr/colorOnSurfaceVariant`, and `?attr/colorOutlineVariant`.
- **Dynamic Color Extraction & Seed Palettes (Java + Material 1.12.0):**
  - On **API 31+ (Android 12+)**, use `DynamicColors.applyToActivityIfAvailable(activity, options)` **before** `super.onCreate` / `setContentView()`:
    - *Wallpaper mode:* Extract dominant/vibrant seed color off the main thread using `androidx.palette.graphics.Palette.from(wallpaperBitmap).generate()` (or pass scaled `Bitmap` directly to `new DynamicColorsOptions.Builder().setContentBasedSource(bitmap).build()`). Using an `int` seed color cached in `LauncherPreferences` makes Activity startup instantaneous with zero main-thread bitmap decoding!
    - *Preset Swatch mode:* Pass the chosen preset seed ARGB int (e.g., Pixel Blue `#1A73E8`, Sage `#386A20`, Terracotta `#9C4146`, Lavender `#6750A4`, Monochrome `#5F6368`) to `.setContentBasedSource(seedColor)`.
    - *System Wallpaper mode (API 31+):* Call `DynamicColors.applyToActivityIfAvailable(activity)` with no content source to follow OS wallpaper colors.
  - On **API 29–30 (Android 10–11):** `DynamicColors.applyToActivityIfAvailable(...)` safely no-ops. Provide 5 lightweight `<style name="ThemeOverlay.Brahmastra.Palette.*" parent="">` overlays defining `colorPrimary`, `colorPrimaryContainer`, `colorSecondaryContainer`, etc., and apply `setTheme(overlayResId)` before `setContentView()` so preset color palettes work identically on Android 10 & 11.
- **Live Re-theming:** Changing theme mode (Light / Dark / Follow System), Dynamic Color source, or Seed Palette in Wallpaper & Style updates `LauncherPreferences` / `ThemeManager` and calls `recreate()` cleanly (with a smooth crossfade via `overrideActivityTransition` on API 34+ or window fade).

---

### 4.2 Pixel Home Screen (`ModernLauncherActivity`)

1. **Pixel At a Glance Header (Top Canvas):**
   - Clean, borderless floating typography (or subtle tonal pill on bright wallpapers using dynamic contrast text shadow / scrim).
   - Displays: `EEE, MMM d` (e.g., `Fri, Dec 18`), time-of-day greeting or active employee/kiosk status (`Good morning • Kiosk Protected` or battery/network micro-chip), and tap action (opens Clock / Calendar if whitelisted, or Date/Shift info sheet).
   - Styleable in Wallpaper & Style (Compact Pixel line vs. Bold Material You Clock + Date).
2. **Multi-Page Home Canvas (`ViewPager2` + Page Indicator):**
   - Replace static `quickAccessRecyclerView` inside `homeContentArea` with a `ViewPager2` (`HomePagerAdapter`) hosting 1–N home pages, plus a minimal pill/dot page indicator (`PageIndicatorView` or custom animated dots) directly above the Search Pill.
   - **Page 0 (Primary):** At a Glance + configurable Widget Slot(s) + pinned Home App Tiles grid.
   - **Page 1+ (Optional / Auto-created when tiles/widgets overflow):** Additional widget or pinned app pages.
   - *Gesture Coexistence:* Configure `ViewPager2` (`HORIZONTAL`) so horizontal swipes paginate home screens smoothly while vertical upward swipes anywhere on the canvas drive `BottomSheetBehavior` to open the App Drawer.
3. **Bottom Pixel Search Pill:**
   - Positioned between the page indicator and the floating dock (`28dp` corner radius, `?attr/colorSurfaceContainerHigh` at ~90% alpha or frosted surface).
   - Left: Search icon + `"Search apps & tools"` hint (opens App Drawer & focuses `appDrawerSearchEditText` with keyboard).
   - Right micro-actions inside pill: Quick Filter / App Shortcut or Theme/Wallpaper shortcut (strictly local—no external Google Search/Lens activity launch that would break kiosk LockTask).
4. **Floating / Translucent Dock (4–5 Slots):**
   - Fix `item_dock_app.xml` width issue: use `GridLayoutManager(this, dockApps.size())` (or `LinearLayoutManager` with computed `itemWidth = parentWidth / slotCount`) so 4 or 5 dock icons distribute evenly with Pixel spacing.
   - Support user-customizable pinned dock slots (`KEY_DOCK_PACKAGES` in `LauncherPreferences`), falling back to preferred whitelisted defaults and always validating against `AppConfig.isAppAllowed`.
   - Long-press a dock icon to unpin from dock, view App Details, or pin to Home.
5. **Grid Customization & Icon Styling:**
   - Support grid presets: `4x4`, `4x5`, `5x5`, `5x6` (for phone portrait; automatically scale +1/+2 columns on `sw600dp`/`sw720dp` tablets and landscape).
   - **Icon Shapes (`IconShapeHelper`):** Clip/mask icon containers using `ShapeAppearanceModel` + `MaterialShapeDrawable` or custom `ViewOutlineProvider` / Canvas `Path`:
     - *Circle* (`50%` corner), *Squircle* (cubic-Bezier superellipse path / ~`28%` continuous curve — fixing the current `32f` dp radius bug), *Rounded Square* (`26%` corner), *Teardrop* (`50%` three corners + `12%` bottom-right), *Pebble* (asymmetric organic corners).
   - **Themed Monochrome Icons (`ThemedIconHelper`):**
     - Toggleable in Wallpaper & Style (`KEY_THEMED_ICONS_ENABLED`).
     - **API 33+:** If `icon instanceof AdaptiveIconDrawable`, call `((AdaptiveIconDrawable) icon).getMonochrome()`. When non-null, tint with `?attr/colorOnPrimaryContainer` and composite centered inside a `?attr/colorPrimaryContainer` shape background.
     - **API 29–32 or missing `<monochrome>` layer:** Extract `AdaptiveIconDrawable.getForeground()` (or base `Drawable`), apply a `ColorMatrix` (`setSaturation(0f)`) + `PorterDuffColorFilter` / `setTint` (`?attr/colorOnPrimaryContainer`) over `?attr/colorPrimaryContainer` (always calling `.mutate()` so `IconCache` raw drawables are never corrupted; store themed bitmaps/drawables in a separate cache key).
6. **Home Screen Long-Press Menu:**
   - Long-pressing empty wallpaper/canvas space triggers haptic feedback (`LONG_PRESS`) and opens a compact M3 modal bottom sheet (or anchored Pixel-style card popup):
     - **Wallpaper & style**
     - **Widgets**
     - **Customize Home Tiles**
     - **Home settings** (grid, labels, blur, animation speed, plus Admin Dashboard shortcut if `sessionManager.isAdmin()`).
   - Remove the cluttered 3-dot `Toolbar` from the Home Screen (or keep Admin/Logout accessible via Home Settings / subtle profile chip when needed) so the Pixel canvas is truly edge-to-edge and wallpaper-first.

---

### 4.3 Pixel App Drawer (In-Place Interactive Sheet)

Keep the single-activity `BottomSheetBehavior` architecture in `ModernLauncherActivity` (no jarring `AppDrawerActivity` jump) and upgrade it to authentic Pixel fidelity:

1. **Smooth Drag-to-Expand & Real-Time Blur:**
   - Route upward drag/fling smoothly to `BottomSheetBehavior` (`STATE_HIDDEN` ↔ `STATE_EXPANDED`).
   - On **API 31+**, modulate `RenderEffect.createBlurEffect(r, r, TileMode.CLAMP)` on `wallpaperImageView` (scaling `0 → maxBlurPx` from `Wallpaper & Style` preference, clearing to `null` at `slideOffset <= 0.01f`) + `1.0f → 1.05f` wallpaper depth scale.
   - On **API 29–30**, interpolate scrim alpha (`0 → drawerOpacity`) cleanly without `RenderEffect`.
   - Use `BottomSheetDragHandleView` (`?attr/colorOnSurfaceVariant` at 40% alpha) and apply `WindowInsetsCompat` (`systemBars()` + `ime()`) so the drawer grid clears the software keyboard when searching.
2. **Pinned Material 3 Search Bar:**
   - Docked cleanly at the top of `appDrawerContainer` with `?attr/colorSurfaceContainerHighest` pill (`28dp` radius), search icon, live `TextWatcher` filter (matching label & package), clear button, and empty-state M3 illustration/message.
   - Use `InputMethodManager` cleanly only when the user taps the search bar (avoid auto-popping the keyboard on every swipe-up unless the user tapped the Home Search Pill!).
3. **Suggested / Frequent Apps Row:**
   - A horizontal 4–5 column strip between the Search Bar and the `"All Apps"` list, hidden automatically while typing a search query.
   - Backed by a lightweight `AppUsageTracker` in `SharedPreferences` (recording launch count + recency decay), **always filtered against `AppConfig.isAppAllowed`** before display.
4. **A–Z Fast Scroller Rail & Floating Letter Bubble:**
   - Add a custom `AlphabetFastScrollerView` aligned to the `end` edge of the drawer `RecyclerView` (letters `A–Z`, `#`).
   - Touching/dragging along the rail computes the target app index from `filteredApps`, calls `gridLayoutManager.scrollToPositionWithOffset(pos, 0)`, triggers subtle `CLOCK_TICK` haptic on letter change, and pops a M3 floating letter bubble (`?attr/colorPrimaryContainer` circle/teardrop with `?attr/colorOnPrimaryContainer` `HeadlineMedium` letter) animated via `SpringAnimation` (`SCALE_X`, `SCALE_Y`, `ALPHA`).
5. **Long-Press App Context Bottom Sheet:**
   - Long-pressing any app in the Drawer, Suggested row, Home Grid, or Dock opens a clean M3 `BottomSheetDialog` showing:
     - App icon + label + package subtitle
     - **Pin to Home** / **Unpin from Home** (updates `KEY_HOME_TILE_PACKAGES`)
     - **Add to Dock** / **Remove from Dock** (updates `KEY_DOCK_PACKAGES`, max 5)
     - **App Info** -> opens a kiosk-safe in-app info section (version name/code, whitelisted status), plus an **"Open System App Info (Admin)"** row gated by `promptAdminPassword(...)` so `LockScreenProtectorService` is never tripped accidentally.

---

### 4.4 Built-In Interactive Widgets & Widget Picker

Because Brahmastra runs in Device Owner / LockTask kiosk mode, system `AppWidgetHost` widgets from third-party packages are fragile and restricted. Instead, implement **5 native, interactive Material 3 widget views** hosted inside Brahmastra's `ViewPager2` home pages and configurable via a **Widget Picker Bottom Sheet**:

| Widget ID | Name | Features & Interactivity |
|---|---|---|
| `at_a_glance` | **At a Glance** | Date, day, greeting/user name (`SessionManager`), live kiosk shield badge, battery %, network badge. Compact or Expanded mode. |
| `m3_clock` | **Material You Clock** | 3 selectable Pixel clock styles: *Expressive Stacked Digital*, *Minimal Pill Digital*, and *Material You Scalloped/Circle Analog Clock* (custom `Canvas` `View` drawing hour/minute/second hands with dynamic `?attr/colorPrimaryContainer` dial). |
| `device_health_kiosk` | **Device Health & Kiosk Status** | Live `BatteryManager` % + charging state, Wi-Fi/BT admin-policy state (`KEY_ALLOW_USER_WIFI`, `KEY_ALLOW_USER_BLUETOOTH`), Lock Screen Protector status, storage free space. |
| `quick_actions` | **Quick Actions / Whitelisted Shortcuts** | 2x2 or 4x1 M3 tonal icon buttons: Dark/Light theme toggle, Wallpaper & Style, Search Drawer, and up to 2–3 pinned whitelisted utility apps (e.g. Calculator, Clock, or Admin Dashboard if `isAdmin()`). |
| `kiosk_shift_notes` | **Session & Shift Countdown** | Displays remaining session time (from `SessionManager` 4-hour timeout), current shift/employee badge, and customizable local quick-note / admin notice banner. |

- **Widget Picker Bottom Sheet:** Triggered from Home long-press -> *Widgets*. Shows live mini-previews of each widget card in a vertical `RecyclerView`, toggle/add button, and style variant chip selector (`ChipGroup`). Persists active widget IDs + page assignments + clock style in `LauncherPreferences`.

---

### 4.5 Wallpaper & Style Customization Hub

Implement as a dedicated `WallpaperStyleActivity` (or full-height M3 `BottomSheetDialogFragment` launched from Home long-press / Home Settings) styled after Pixel's **Wallpaper & Style**:

1. **Live Mini Home Preview Card:** Top `MaterialCardView` (`28dp` corner) rendering a scaled live preview of the selected wallpaper, dynamic colors, clock style, icon shape, themed icon tint, and grid density before/as changes are applied.
2. **Wallpaper Picker:**
   - *Curated Material You Presets:* Existing 5 drawables (`wallpaper_material_aurora`, `sunset`, `ocean`, `lavender`, `obsidian`) + 4 new M3 tonal geometric/mesh vector drawables (`wallpaper_m3_sage`, `wallpaper_m3_terracotta`, `wallpaper_m3_monochrome`, `wallpaper_m3_pixel_bloom`).
   - *Custom Gallery Picker (Kiosk-Safe):* Launches an **in-app M3 Gallery Grid Bottom Sheet** querying `MediaStore.Images.Media` via `ContentResolver` (with `BitmapFactory.Options` `inSampleSize` downsampling on a background `ExecutorService`), copying the chosen image to `filesDir/wallpapers/active_wallpaper.jpg` so it persists across reboots without needing external URI permissions. Also preserves compatibility with `WallpaperManager`'s `Downloads/wallpaper.*` auto-detection.
3. **Color & Theme Controls:**
   - **Theme Mode Segmented Control (`MaterialButtonToggleGroup`):** Light / Dark / System.
   - **Dynamic Color Source:** "Wallpaper Colors" (extracts seed color via `Palette` from active wallpaper) vs. 5 curated Material You seed swatches (`Pixel Blue`, `Sage`, `Terracotta`, `Lavender`, `Monochrome`).
   - **Themed Icons Toggle (`MaterialSwitch`):** Enables/disables monochrome tinted app icons.
4. **Layout, Shapes & Motion Controls:**
   - **Icon Shape Selector:** Horizontal chip/preview cards (`Circle`, `Squircle`, `Rounded Square`, `Teardrop`, `Pebble`).
   - **App Grid Selector:** `4x4`, `4x5`, `5x5`, `5x6`.
   - **Clock Style Selector:** `Stacked`, `Compact`, `Analog Scallop`.
   - **App Labels Toggle (`MaterialSwitch`):** Show/hide icon labels on Home Grid (kept visible in App Drawer for usability).
   - **Drawer Blur & Opacity Slider (`Slider`):** Adjusts `RenderEffect` blur radius (`0–32px`) and drawer surface alpha (`75%–98%`).
   - **Animation Speed Selector:** `Standard (1.0x)`, `Snappy (0.7x)`, `Reduced (Off)` (scales `SpringForce` stiffness & animator durations, respecting accessibility reduced motion).

---

### 4.6 Material 3 Polish Across Secondary Screens

Audit findings across `LoginActivity`, `AdminDashboardActivity`, `WhitelistAppsActivity`, and `MainActivity`:

- **Theme Binding:** Remove hardcoded `#131316` / `#1E1F22` / `#282A2E` backgrounds in XML; bind to `?attr/colorSurface`, `?attr/colorSurfaceContainerLow`, `?attr/colorSurfaceContainer`, `?attr/colorSurfaceContainerHigh`, `?attr/colorOnSurface`, `?attr/colorOnSurfaceVariant`, and `?attr/colorOutlineVariant`.
- **Component Upgrades:**
  - Replace `com.google.android.material.switchmaterial.SwitchMaterial` with `com.google.android.material.materialswitch.MaterialSwitch` in `activity_admin_dashboard.xml`, `activity_whitelist_apps.xml`, and `item_whitelist_app.xml` (and update Java field types in `AdminDashboardActivity.java` and `WhitelistAppsActivity.java`).
  - Use `MaterialCardView` with `style="@style/Widget.Material3.CardView.Filled"` or `.Outlined` (`24dp`–`28dp` corner radius) and tonal surface hierarchy.
  - Upgrade "Save Whitelist" in `WhitelistAppsActivity` (or primary quick-save action) to an M3 `ExtendedFloatingActionButton` that shrinks on scroll (`RecyclerView.OnScrollListener`).
  - Ensure `AdminDashboardActivity` uses a clean `NestedScrollView` + `MaterialToolbar` (`Widget.Material3.Toolbar`) + grouped tonal section cards (Device Controls, Security & Lock Protector, Kiosk Apps & Launcher, Audit & Session) and respects `UiPolishUtils.enableEdgeToEdge` + `WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime()` padding.
  - Apply `DynamicColors.applyToActivityIfAvailable(...)` in `BaseKioskActivity` (or a shared `ThemeHelper.applyLauncherTheme(Activity)`) so `LoginActivity`, `AdminDashboardActivity`, `WhitelistAppsActivity`, and `ModernLauncherActivity` share one cohesive Material You identity.

---

## 5. Motion, Physics & Haptics Reference

- **Spatial Springs (`androidx.dynamicanimation:dynamicanimation:1.1.0`):** Leverage existing `AdvancedAnimationUtils.PIXEL_SPATIAL_*` (`stiffness = 650f–900f`, `damping = 0.65f–0.82f`) for icon press/release scale, floating fast-scroller letter bubble, and drawer/sheet settle.
- **Effects Springs:** Leverage `PIXEL_EFFECTS_*` (`damping = 1.0f` critically damped, zero overshoot) for scrim alpha, blur interpolation, and label crossfades.
- **Predictive Back (`android:enableOnBackInvokedCallback="true"` already enabled in `AndroidManifest.xml`):**
  - In `ModernLauncherActivity`, register `OnBackPressedCallback` (or `OnBackAnimationCallback` on API 34+) so back-swipe while the App Drawer is open scales/translates the drawer smoothly down before hiding, while never exiting the kiosk launcher.
- **Haptics:** Use `KEYBOARD_TAP` / `CLOCK_TICK` for fast-scroller letter changes and switches, `LONG_PRESS` for icon/home-canvas context menus, and `CONFIRM` (`API 30+` with `VIRTUAL_KEY` fallback) on app launches and saves.
