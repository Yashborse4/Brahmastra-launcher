# Brahmastra Launcher — Pixel Material 3 (Material You) Design & Customization Specification

**Target Codebase:** `D:\HAL Project\My Final Brahm\Brahm\Brahmastra`  
**Tech Baseline:** Java 11 + XML (`kotlin-android` disabled), AGP `8.13.0`, `compileSdk = 35`, `minSdk = 29`, `targetSdk = 35`, Material Components `1.12.0`, AndroidX `viewpager2:1.1.0`, `palette:1.1.0`, `dynamicanimation:1.1.0`.  
**Companion Research:** [`PIXEL_M3_RESEARCH.md`](PIXEL_M3_RESEARCH.md)

---

## 1. Existing UI/UX Audit (Verified Against Current Codebase)

Inspection of `docs/images/*`, `app/src/main/res/layout/*`, `app/src/main/res/values/*`, `app/src/main/res/drawable/*`, `ModernLauncherActivity.java`, `AppDrawerActivity.java`, `LoginActivity.java`, `AdminDashboardActivity.java`, and `WhitelistAppsActivity.java` reveals the following visual, structural, and UX gaps:

### 1.1 Color & Theme System Flaws
1. **No Light Theme Parity:** `res/values/colors.xml` defines the exact same dark surfaces (`surface=#131316`, `surfaceVariant=#282A2E`, `onSurface=#E3E3E3`) as `res/values-night/colors.xml`. Switching `ThemeManager` to `THEME_LIGHT` leaves the app dark with broken contrast.
2. **Missing M3 Surface Container Hierarchy:** Neither `colors.xml` nor `themes.xml` defines `colorSurfaceContainerLowest` through `colorSurfaceContainerHighest`, forcing cards and sheets to hardcode `#1E1F22` and `#282A2E`.
3. **Hardcoded Hex Colors in Layouts & Code:** `activity_login.xml`, `activity_admin_dashboard.xml`, `activity_whitelist_apps.xml`, `item_app_modern.xml`, `activity_modern_launcher.xml`, and `AdminDashboardActivity.injectExitKioskButton()` (`0xFFD32F2F`) hardcode colors instead of `?attr/colorSurface*`, `?attr/colorOnSurface*`, and `?attr/colorError`.
4. **No Dynamic Color (`DynamicColors`):** `DynamicColors.applyToActivityIfAvailable` is unused; wallpaper changes do not drive Material You UI accents.
5. **Inconsistent Admin Theme:** `Theme.Brahmastra.Admin` uses orange (`#FF6B47`) in `values/themes.xml` but dark grey (`#282A2E`) in `values-night/themes.xml`.
6. **Legacy Theme Parents:** `styles_modern.xml` defines `LauncherTheme` extending `Theme.AppCompat.DayNight.NoActionBar` and styles extending `Widget.AppCompat.Button`, `CardView`, and `Widget.MaterialComponents.*` instead of `Theme.Material3.*` and `Widget.Material3.*`.

### 1.2 Home Screen, Dock & Icon Flaws
1. **Cluttered Toolbar on Home Canvas:** `activity_modern_launcher.xml` places an `AppCompat.Toolbar` with a 3-dot overflow menu over the top of the wallpaper instead of a pure edge-to-edge Pixel canvas with a Home long-press popup/sheet.
2. **Single-Page Static Grid:** `homeContentArea` holds a single `quickAccessRecyclerView` (`RecyclerView`) with no `ViewPager2` multi-page canvas, no widget slots, and no page indicator.
3. **Dock Layout Bug (`item_dock_app.xml`):** `item_dock_app.xml` uses `android:layout_width="0dp"` + `android:layout_weight="1"` inside a `RecyclerView` (`LinearLayoutManager.HORIZONTAL`), where `layout_weight` is ignored by `RecyclerView` and can collapse or misalign dock slots. Dock items are also non-customizable.
4. **Fake Squircle Clipping:** `ModernAppAdapter` and `ModernDockAdapter` pass `32f` dp to `UiPolishUtils.applySquircleClip(container, 32f)` on `52dp`/`56dp` boxes—which produces a circle (`radius >= width/2`), not a squircle, and offers no user-selectable icon shape or themed monochrome icons.
5. **Background-Clobbering Animations (`ModernLauncherActivity` + `AdvancedAnimationUtils`):** `applyThemeAwareAnimations()` triggers `animateShimmerEffect()` on `dockRecyclerView.getParent()` (calling `view.setBackground(gradient)` in an infinite loop, wiping out any dock surface drawable) and `animateGlowEffect()` on `timeDisplay` (`setBackgroundTintList`). Meanwhile `dragHandle` rotates `0°..180°` during `onSlide()`, which looks awkward on a horizontal pill handle.
6. **Redundant Dual Scrims:** `activity_modern_launcher.xml` has both `scrimView` and `appDrawerScrim` animated by two overlapping code paths (`handleBottomSheetSlide` + `onSlide` + `animateScrimInWithSpring`).

### 1.3 App Drawer & Customization Gaps
1. **Legacy Orphaned Screens:** `AppDrawerActivity.java` (inflates `activity_app_list.xml`), `HomeScreenActivity.java`, and `layout_app_drawer_overlay.xml` are legacy overlapping screens. `ModernLauncherActivity` is already the sole `HOME` activity and owns an in-place `BottomSheetBehavior` drawer.
2. **Missing Pixel Drawer Features:** `appDrawerContainer` lacks a Suggested/Frequent Apps strip, an alphabetical A–Z fast-scroll rail with floating letter bubble, customizable grid presets (`4x4`, `4x5`, `5x5`, `5x6`), home label toggle, IME (`WindowInsetsCompat.Type.ime()`) bottom inset handling, and an app long-press context sheet.
3. **Fragmented Customization:** Wallpapers live in a basic `MaterialAlertDialogBuilder.setItems` list; home tiles live in a raw `setMultiChoiceItems` dialog; there is no unified **Wallpaper & Style** hub, no live preview, no custom in-app gallery picker, no icon shape/themed icon controls, and no widget picker.

### 1.4 Secondary Screen Flaws (`Login`, `AdminDashboard`, `WhitelistApps`)
1. **Legacy Switches & Drawables:** `AdminDashboardActivity` and `WhitelistAppsActivity` use `SwitchMaterial` instead of M3 `MaterialSwitch`. `LoginActivity` uses dated `@android:drawable/ic_menu_myplaces` and `@android:drawable/ic_lock_lock`.
2. **Dated Card Layout:** `AdminDashboardActivity` packs all controls into one giant scrolling `MaterialCardView` with `android:textStyle="italic"` hints and a raw `LinearLayout` for Power Off Menu text. `WhitelistAppsActivity` uses `8dp` card corners (`item_whitelist_app.xml`) and hides the Save action inside the top filter card instead of an M3 `ExtendedFloatingActionButton`.
3. **Missing Edge-to-Edge & Insets:** `AdminDashboardActivity` and `WhitelistAppsActivity` lack `UiPolishUtils.enableEdgeToEdge` and `WindowInsetsCompat` padding.

---

## 2. Kiosk Security Invariants (Non-Negotiable Constraints)

All visual upgrades must strictly preserve these enterprise kiosk boundaries:
1. **Sole HOME & Key Lock:** `ModernLauncherActivity` remains the sole `HOME`/`LAUNCHER` activity (`BaseKioskActivity`: `isKioskRootActivity() == true`, `allowBackExit() == false`). Back gestures collapse open drawer/sheets; they never exit the launcher.
2. **Whitelist Enforcement Everywhere:** Home grid, multi-page shortcuts, Dock, Suggested/Frequent Apps, App Drawer grid, Search results, and Quick Actions widget shortcuts **must** filter through `AppConfig.isAppAllowed()` / `AppConfig.getEffectiveAllowedPackages()` and refresh on `ACTION_REFRESH_APP_LIST` / `ACTION_APP_CHANGED` / `getAppConfigSignature()`.
3. **No External System Breakout for Non-Admins:** `KioskPersistenceService` polls foreground apps every 3 seconds and `LockScreenProtectorService` blocks `com.android.settings`. Therefore:
   - **Custom Gallery Picker** must be an **in-app `MediaStore.Images.Media` bottom sheet** (never an external `PickVisualMedia` / `DocumentsUI` intent for non-admins).
   - **App Long-Press -> App Info** must show an **in-app M3 App Details card** (label, package, version, kiosk status) and gate `"System App Info"` behind `promptAdminPassword(...)`. Never expose Uninstall to non-admins.
   - **Widgets** must be **in-process custom Material 3 Views** (never `AppWidgetHost`).
4. **Admin Gating Preserved:** Logout, `AdminDashboardActivity`, `WhitelistAppsActivity`, and `com.android.settings` remain gated by `SessionManager.isAdmin()` or `promptAdminPassword(...)`.

---

## 3. Color System & Material You Tokens

### 3.1 Full Light & Dark Tonal Surface Hierarchy
Update `res/values/colors.xml` (Light) and `res/values-night/colors.xml` (Dark) with complete M3 tonal tokens, using Pixel Blue (`#1A73E8` / `#0B57D0`) as the default fallback seed when Dynamic Color is unavailable or set to Pixel Blue:

| Token | Light (`values/colors.xml`) | Dark (`values-night/colors.xml`) | Usage |
|---|---|---|---|
| `primary` | `#0B57D0` | `#A8C7FA` | Primary buttons, active switches, accents |
| `onPrimary` | `#FFFFFF` | `#062E6F` | Text/icons on `primary` |
| `primaryContainer` | `#D3E3FD` | `#0842A0` | Themed icon fill, active chips, FAB, bubble |
| `onPrimaryContainer` | `#041E49` | `#D3E3FD` | Themed icon glyph, bubble text, FAB icon |
| `secondary` | `#444746` | `#C4C7C5` | Secondary icons, subtle badges |
| `secondaryContainer` | `#E1E3E1` | `#2E3136` | Tonal buttons, secondary pills |
| `onSecondaryContainer` | `#1F1F1F` | `#E3E3E3` | Text/icons on `secondaryContainer` |
| `tertiary` | `#00639B` | `#7FCFFF` | Kiosk shield / shift accent highlights |
| `tertiaryContainer` | `#C2E7FF` | `#004A77` | Status badges, live clock accent |
| `onTertiaryContainer` | `#001D35` | `#C2E7FF` | Content inside `tertiaryContainer` |
| `surface` | `#F8F9FA` | `#111318` | Base window background (`Login`, `Admin`, `Whitelist`) |
| `surfaceContainerLowest` | `#FFFFFF` | `#0C0E13` | Elevated preview frame, input inner fill |
| `surfaceContainerLow` | `#F1F3F4` | `#191B20` | Secondary grouped section cards |
| `surfaceContainer` | `#E9EEF6` | `#1F2127` | Default cards (`Admin`, `Whitelist`, `Widgets`) |
| `surfaceContainerHigh` | `#DFE5EF` | `#282A31` | Search pill, App Drawer sheet base, Bottom sheets |
| `surfaceContainerHighest` | `#D4DCE8` | `#33353D` | Drawer search bar, pressed states, selected tiles |
| `onSurface` | `#1F1F1F` | `#E3E3E3` | Primary titles, body text, drawer app labels |
| `onSurfaceVariant` | `#444746` | `#C4C7C5` | Subtitles, hints, section headers, drag handle |
| `outline` | `#747775` | `#8E918F` | Outlined button strokes, focused input strokes |
| `outlineVariant` | `#C4C7C5` | `#444746` | Dividers, subtle `1dp` card borders |
| `error` | `#B3261E` | `#F2B8B5` | Warnings, Exit Kiosk destructive action |
| `errorContainer` | `#F9DEDC` | `#8C1D18` | Error banners, lockout alert cards |
| `onErrorContainer` | `#410E0B` | `#F9DEDC` | Text inside error banners |

*Note on Home Wallpaper Overlay Text:* Text floating directly over user wallpapers (`AtAGlanceView` date/greeting, `PixelClockWidgetView`, Home app labels when shown) defaults to crisp `#FFFFFF` with subtle `2dp` drop shadow (`#80000000`) when wallpaper luminance is dark/mixed, or switches to `#1F1F1F` (no harsh shadow) if `WallpaperPresetRegistry` / `Palette` reports a light wallpaper (`luminance > 0.62`).

### 3.2 Dynamic Color & Preset Seed Palettes
Managed by `ThemeHelper` + `LauncherPreferences`:
- **Mode 0 — Wallpaper Colors (Default):**
  - On **API 31+**: Uses `Palette.from(scaledWallpaperBitmap).generate()` off the main thread to cache `KEY_EXTRACTED_SEED_COLOR` (int ARGB) in `LauncherPreferences`, then applies `DynamicColors.applyToActivityIfAvailable(activity, new DynamicColorsOptions.Builder().setContentBasedSource(seedColor).build())` before `super.onCreate()` / `setContentView()`. If system wallpaper mode is selected with no custom seed, falls back to `DynamicColors.applyToActivityIfAvailable(activity)`.
  - On **API 29–30**: Maps the extracted `Palette` hue to the nearest of the 5 `ThemeOverlay.Brahmastra.Palette.*` overlays.
- **Modes 1–5 — Curated Material You Seed Palettes** (available as 2-tone circular swatches in Wallpaper & Style):
  1. **Pixel Blue** (`seed = #1A73E8`, `ThemeOverlay.Brahmastra.Palette.Blue`)
  2. **Sage Green** (`seed = #386A20`, `ThemeOverlay.Brahmastra.Palette.Sage`)
  3. **Terracotta** (`seed = #9C4146`, `ThemeOverlay.Brahmastra.Palette.Terracotta`)
  4. **Lavender** (`seed = #6750A4`, `ThemeOverlay.Brahmastra.Palette.Lavender`)
  5. **Monochrome** (`seed = #5F6368`, `ThemeOverlay.Brahmastra.Palette.Monochrome` — neutral grayscale surfaces + crisp high-contrast primary)

---

## 4. Typography & Shape Scale

### 4.1 M3 Typography Ramp (`TextAppearance.Brahmastra.*` in `styles.xml`)
All styles inherit from `TextAppearance.Material3.*` (no `sans-serif-thin` legacy shadows on app UI):

| Role | Size / Line Height | Weight / Tracking | Where Used |
|---|---|---|---|
| `DisplayLarge` | `57sp` / `64sp` | Regular (`400`), `-0.02em` | Hero Pixel Stacked Clock |
| `DisplayMedium` | `45sp` / `52sp` | Regular (`400`), `-0.01em` | Compact Clock / Live Preview Clock |
| `HeadlineLarge` | `32sp` / `40sp` | Medium (`500`), `0em` | `Wallpaper & Style` / `Login` Hero Title |
| `HeadlineMedium` | `28sp` / `36sp` | Medium (`500`), `0em` | Fast-Scroller Floating Letter Bubble |
| `TitleLarge` | `22sp` / `28sp` | Medium (`500`), `0em` | Top App Bars (`Admin`, `Whitelist`, `Wallpaper & Style`) |
| `TitleMedium` | `16sp` / `24sp` | Medium (`500`), `0.01em` | Card Section Headers, Bottom Sheet Titles, App Context Header |
| `BodyLarge` | `16sp` / `24sp` | Regular (`400`) | Switch labels, Input text, At a Glance primary line |
| `BodyMedium` | `14sp` / `20sp` | Regular (`400`) | Search bar hint/input, card descriptions, settings rows |
| `LabelLarge` | `14sp` / `20sp` | Medium (`500`), `0.01em` | Buttons, Chips, Suggested Apps header, Action rows |
| `LabelMedium` | `12sp` / `16sp` | Medium (`500`), `0.02em` | App Grid & Drawer icon labels, Badges, A–Z rail letters |
| `LabelSmall` | `11sp` / `16sp` | Medium (`500`), `0.04em` | Kiosk status pill, package subtitles |

### 4.2 Shape Scale & Selectable Icon Shapes
- **Cards (Expressive M3):** `24dp` (`Admin` section cards, widgets, `Whitelist` summary card), `28dp` (`Login` main card, `Wallpaper & Style` live preview card).
- **Modal & Persistent Bottom Sheets:** `28dp` top-left & top-right corners (`appDrawerContainer`, `HomeOptionsBottomSheet`, `WidgetPickerBottomSheet`, `AppContextBottomSheet`, `GalleryPickerBottomSheet`).
- **Search Pills & Buttons:** `28dp` / `999dp` full pill (`homeSearchPill`, `appDrawerSearchContainer`, `MaterialButton` primary/tonal/outlined, `ExtendedFloatingActionButton` `16dp` or `28dp` pill).
- **Dock Container:** Floating translucent rounded pill (`28dp` corner radius, `?attr/colorSurfaceContainerHigh` at `82%` alpha on dark / `88%` on light, `1dp` `?attr/outlineVariant` hairline at `25%` alpha).
- **Selectable App Icon Shapes (`IconShapeHelper`):** Replaces the broken `32f` dp circle clip. Masks icon containers via custom `ViewOutlineProvider` / `ShapeAppearanceModel` / `Path`:
  1. `SQUIRCLE` *(Default)*: Continuous superellipse cubic-Bezier path (`n ≈ 4` curvature) — authentic Pixel/Android expressive squircle.
  2. `CIRCLE`: `50%` corner radius.
  3. `ROUNDED_SQUARE`: `26%` (`~14dp` on `52dp` container) corner radius.
  4. `TEARDROP`: `50%` top-left, top-right, bottom-left; `14%` bottom-right.
  5. `PEBBLE`: Asymmetric organic corners (`46%` TL, `32%` TR, `48%` BR, `28%` BL).

---

## 5. Home Screen & Multi-Page / Widget Canvas

### 5.1 Edge-to-Edge Pixel Layout (`activity_modern_launcher.xml`)
Top-to-bottom vertical architecture inside `CoordinatorLayout` (with `WindowInsetsCompat` system bar padding applied cleanly to `mainContentContainer`):
1. **Wallpaper Layer:** `ImageView#wallpaperImageView` (`centerCrop`, full-bleed behind status & nav bars) + subtle adaptive contrast `View#wallpaperScrim` (user-invisible `0%–15%` gradient at top/bottom for legibility, separate from drawer blur scrim).
2. **At a Glance Header (`AtAGlanceView`):**
   - Replaces the old `Toolbar` + `atAGlancePill` + `timeDisplay` clutter.
   - Displays Day & Date (`Fri, Dec 18`), dynamic time-of-day greeting or employee name (`SessionManager`), and compact Kiosk Shield + Battery/Network micro-status pill (tappable to toggle Clock/Kiosk summary or launch Clock/Calendar if whitelisted).
   - Long-press on empty header/canvas opens the **Home Options Bottom Sheet**.
3. **Multi-Page Home Canvas (`ViewPager2#homeViewPager`):**
   - Hosts 1..N `page_home_canvas.xml` pages via `HomePagerAdapter`.
   - **Page 0 (Primary):** Configurable top Widget Slot(s) (e.g., `PixelClockWidgetView` or `DeviceHealthWidgetView`) + pinned Home App Tiles grid (`GridLayoutManager`, dynamic columns from `LauncherPreferences`).
   - **Page 1+ (Secondary):** Additional enabled Widget cards (`DeviceHealthWidgetView`, `QuickActionsWidgetView`, `SessionShiftWidgetView`) + overflow pinned apps. Pages auto-prune if empty, or user can add/reorder widgets via Widget Picker.
   - **Gesture Rule:** `ViewPager2` handles horizontal swipes cleanly; vertical upward swipes (`|dy| > |dx|` & `dy < 0`) anywhere on the home canvas or dock delegate directly to `BottomSheetBehavior` to drag-open the App Drawer.
4. **Page Indicator (`PageIndicatorView`):**
   - Compact pill dots centered between `homeViewPager` and `homeSearchPill` (`6dp` inactive dot at `40%` alpha, `18dp` active pill in `?attr/colorPrimary` or `#FFFFFF`, hidden automatically when only 1 page exists).
5. **Pixel Search Pill (`52dp` height, `28dp` corner radius):**
   - Surface: `?attr/colorSurfaceContainerHigh` (`88%` alpha) + subtle `1dp` `?attr/colorOutlineVariant` border (`25%` alpha).
   - Leading search icon (`?attr/colorOnSurfaceVariant`) + `"Search apps"` label (tap opens App Drawer & focuses search + shows IME).
   - Trailing local quick-action icon button (`ic_tune_24` / `ic_palette_24`): opens **Wallpaper & Style** directly (zero external Google app intents that would trip kiosk watchdog).
6. **Floating Pixel Dock (`76dp` height, `28dp` corner, `16dp` horizontal margin):**
   - Holds **4 or 5 pinned whitelisted apps** (`KEY_DOCK_PACKAGES`, synced via `AppConfig.isAppAllowed`).
   - Fixes `item_dock_app.xml` by removing `0dp`/`layout_weight` and setting `itemWidth = recyclerWidth / slotCount` in `ModernDockAdapter` / `GridLayoutManager(this, slotCount)` so icons distribute evenly across phones and tablets.
   - **Admin Entry Point:** Since the 3-dot `Toolbar` is removed for an authentic Pixel home screen, **Home Options -> Home Settings** provides **Admin Dashboard** (when `sessionManager.isAdmin()`) and **Sign Out (Admin Password)**, and long-pressing the `AtAGlanceView` kiosk shield badge also offers quick Admin/Logout access.

### 5.2 Long-Press Home Screen Popup / Bottom Sheet (`HomeOptionsBottomSheet`)
Long-pressing empty wallpaper/canvas space triggers `HapticFeedbackConstants.LONG_PRESS` and opens a compact M3 modal bottom sheet (`28dp` top corners, `?attr/colorSurfaceContainerHigh`) with tonal list cards:
1. **Wallpaper & style** (`ic_palette_24`) → Launches `WallpaperStyleActivity`
2. **Widgets** (`ic_widgets_24`) → Opens `WidgetPickerBottomSheet`
3. **Customize Home Tiles** (`ic_apps_24`) → Opens M3 multi-select pinned tiles sheet (or user pins directly via app long-press)
4. **Home settings** (`ic_tune_24`) → Opens inline expandable/sub-sheet for Grid Size, Labels, Drawer Blur, Animation Speed, plus **Admin Dashboard** (if admin) & **Sign Out** (Admin password gated).

### 5.3 Built-In Interactive Material 3 Widgets (`WidgetRegistry`)
All widgets are native, in-process M3 cards (`24dp` corner, `?attr/colorSurfaceContainer` at `90%` alpha, `1dp` `?attr/colorOutlineVariant` at `30%` alpha) safe inside LockTask mode:

| Widget ID | Component | Features & Variants |
|---|---|---|
| `at_a_glance` | `AtAGlanceView` | Borderless or subtle tonal header: Date, greeting + employee name, Kiosk Shield status badge, battery/network indicator. Variants: `Compact`, `Expressive`. |
| `m3_clock` | `PixelClockWidgetView` | 3 selectable Pixel clock styles: **Stacked Expressive Digital**, **Minimal Pill Digital**, and **Scalloped Material You Analog** (custom `Canvas` `View` drawing scalloped M3 12-lobe dial in `?attr/colorPrimaryContainer` + hour/minute/second hands in `?attr/colorOnPrimaryContainer` / `?attr/colorTertiary`). |
| `device_health_kiosk` | `DeviceHealthWidgetView` | Live `BatteryManager` % + charging pill, Wi-Fi & Bluetooth policy chips (`KEY_ALLOW_USER_WIFI`, `KEY_ALLOW_USER_BLUETOOTH`), Lock Screen Protector badge, and free internal storage bar. |
| `quick_actions` | `QuickActionsWidgetView` | 4-button tonal tile strip: Light/Dark Theme toggle, Wallpaper & Style, Search Drawer, and 1 pinned whitelisted utility shortcut (or Admin Dashboard when `isAdmin()`). |
| `kiosk_shift_notes` | `SessionShiftWidgetView` | Live remaining session countdown (4-hour `SessionManager` window), signed-in user badge, and local editable shift note / admin banner. |

---

## 6. Proper Pixel App Drawer Specification

Keep the single-activity `BottomSheetBehavior` in `ModernLauncherActivity` (`STATE_HIDDEN` ↔ `STATE_EXPANDED`) with full Pixel polish:

1. **Interactive Expansion, Blur & Scrim:**
   - Single unified scrim (`appDrawerScrim`) fading `0f -> drawerOpacity` (`0.75f–0.95f` configurable).
   - On **API 31+**, `wallpaperImageView` smoothly applies `RenderEffect.createBlurEffect(r, r, TileMode.CLAMP)` where `r = clampedOffset * maxBlurRadiusPx` (default `24px`, user-adjustable `0–32px`), resetting to `null` when `clampedOffset <= 0.01f`, paired with `1.0f -> 1.05f` depth zoom and `mainContentContainer` fading `1.0f -> 0.0f` by `slideOffset = 0.45f`.
   - On **API 29–30**, modulates scrim alpha cleanly without `RenderEffect`.
2. **Drag Handle & Pinned Search Bar:**
   - `BottomSheetDragHandleView` centered at top (`36dp x 4dp`, `?attr/colorOnSurfaceVariant` at `40%` alpha, **no 180° rotation**).
   - Pinned M3 search pill (`52dp` height, `28dp` corner, `?attr/colorSurfaceContainerHighest`): search icon, `EditText`, clear button (`ic_close_24`), and live count pill (`"24 apps"`).
   - **Keyboard Rule:** Swiping up to open the drawer does **not** force-open the keyboard; tapping the Home Search Pill or tapping the drawer search bar focuses `appDrawerSearchEditText` and opens IME. `WindowInsetsCompat` (`systemBars() | ime()`) pads the bottom of `appsRecyclerView` so bottom rows remain scrollable above the keyboard.
3. **Suggested / Frequent Apps Strip:**
   - Shown below the search bar when search query is empty (`4` or `5` columns matching current grid width, separated from `"All Apps"` by a `1dp` `?attr/colorOutlineVariant` hairline).
   - Backed by `AppUsageTracker` (stores launch counts + timestamps in `LauncherPreferences`), strictly filtered through `AppConfig.isAppAllowed()` on every bind.
4. **Alphabetical A–Z Fast-Scroll Rail & Floating Bubble (`AlphabetFastScrollerView`):**
   - `24dp` wide touch strip docked to `end` edge of `appsRecyclerView` showing `#`, `A`..`Z` (highlighting available letters in `?attr/colorOnSurfaceVariant`, active letter in `?attr/colorPrimary`).
   - Dragging/tapping computes the first matching app index in `filteredApps`, calls `GridLayoutManager.scrollToPositionWithOffset(index, 0)`, fires `HapticFeedbackConstants.CLOCK_TICK` on letter change, and reveals a `64dp` M3 **Teardrop / Circle Floating Bubble** (`?attr/colorPrimaryContainer` fill, `?attr/colorOnPrimaryContainer` `HeadlineMedium` letter) anchored beside the finger using `SpringAnimation`.
5. **Customizable Grid & Labels:**
   - Portrait phone presets: `4x4`, `4x5` *(default)*, `5x5`, `5x6`. Tablet/landscape automatically adds `+1` / `+2` columns via `calculateOptimalSpanCount()`.
   - `show_home_labels` toggle hides/shows labels on the Home Grid (`page_home_canvas`), while App Drawer labels remain visible for rapid scanning.
6. **Long-Press App Context Sheet (`AppContextBottomSheet`):**
   - Triggered on long-press of any app in Drawer, Suggested Strip, Home Grid, or Dock (`HapticFeedbackConstants.LONG_PRESS`):
     - Header: Shaped/themed icon + App Label + Package name
     - **Pin to Home** / **Unpin from Home** (`KEY_HOME_TILE_PACKAGES`)
     - **Add to Dock** / **Remove from Dock** (`KEY_DOCK_PACKAGES`, max 5 slots)
     - **App Info (In-App):** Version name/code, Kiosk Whitelist badge (`Allowed by Admin`), and **"Open System App Info (Admin)"** button gated behind `promptAdminPassword(...)`.

---

## 7. Wallpaper & Style Customization Hub (`WallpaperStyleActivity`)

Launched from Home long-press (`Wallpaper & style`) or the Search Pill trailing palette button. Extends `BaseKioskActivity` (`isKioskRootActivity() == false`, `allowBackExit() == true`, `ThemeHelper.applyLauncherTheme(this)`).

### 7.1 Visual Layout Structure
1. **Top App Bar:** `MaterialToolbar` (`Widget.Material3.Toolbar`) with Back button (`←`), title `"Wallpaper & style"`, and `"Apply"` / live auto-save indicator.
2. **Live Mini Home Preview Card (`MaterialCardView`, `28dp` corner, `220dp` height):**
   - Renders a live scaled replica of the user's current Wallpaper, Clock widget style, Dynamic Color tint, Icon Shape, Themed Icons state, and Grid density. Updates instantaneously as the user taps swatches or toggles controls.
3. **Scrollable Customization Sections (`NestedScrollView`):**
   - **Section 1 — Wallpaper:**
     - Horizontal `RecyclerView` of **9 curated Material You wallpapers**: existing 5 (`Aurora`, `Sunset`, `Ocean`, `Lavender`, `Obsidian`) + 4 new M3 vector/gradient presets (`Sage Bloom`, `Terracotta Wave`, `Monochrome Slate`, `Pixel Bloom`), plus a leading **"My Photos"** card that opens the kiosk-safe `GalleryPickerBottomSheet` (`MediaStore.Images.Media` grid, copies selection to `filesDir/wallpapers/active_wallpaper.jpg`).
   - **Section 2 — Color & Theme:**
     - **Theme Mode Segmented Button Group (`MaterialButtonToggleGroup`):** `Light` | `Dark` | `System`.
     - **Color Source Tabs / Swatch Row:** `"Wallpaper colors"` (auto-extracted via `Palette`) + 5 preset two-tone circular M3 swatches (`Pixel Blue`, `Sage`, `Terracotta`, `Lavender`, `Monochrome`).
     - **Themed Icons (`MaterialSwitch`):** Monochrome `?attr/colorOnPrimaryContainer` icons over `?attr/colorPrimaryContainer` containers.
   - **Section 3 — Icons, Grid & Clock:**
     - **Icon Shape (`ChipGroup` / visual mini-shape cards):** `Squircle`, `Circle`, `Rounded Square`, `Teardrop`, `Pebble`.
     - **App Grid (`MaterialButtonToggleGroup`):** `4×4`, `4×5`, `5×5`, `5×6`.
     - **Clock Style (`ChipGroup`):** `Stacked`, `Compact`, `Analog Scallop`.
     - **Show Home App Labels (`MaterialSwitch`):** On / Off.
   - **Section 4 — Drawer & Motion:**
     - **Drawer Blur Intensity (`Slider`):** `0dp–32dp` (disabled with note on API 29–30).
     - **Drawer Surface Opacity (`Slider`):** `75%–98%`.
     - **Animation Speed (`MaterialButtonToggleGroup`):** `Standard (1.0×)`, `Snappy (0.7×)`, `Reduced`.

### 7.2 Persistence Schema (`LauncherPreferences.java`)
Stored in `AppConfig.PREF_NAME` (`"BrahmastraPrefs"`) or dedicated `"brahmastra_launcher_prefs"` with clear typed getters/setters and `SharedPreferences.OnSharedPreferenceChangeListener` support:
- `pref_theme_mode` (`int`: `0=Light`, `1=Dark`, `2=System`)
- `pref_color_source` (`String`: `"wallpaper"` | `"preset"`)
- `pref_palette_id` (`String`: `"blue"` | `"sage"` | `"terracotta"` | `"lavender"` | `"monochrome"`)
- `pref_extracted_seed_color` (`int` ARGB)
- `pref_wallpaper_type` (`String`: `"preset"` | `"custom_file"` | `"downloads"`)
- `pref_wallpaper_preset_res` (`String` resource entry name, resilient across rebuilds, unlike raw `R.drawable.*` int IDs!)
- `pref_wallpaper_custom_path` (`String`)
- `pref_themed_icons` (`boolean`, default `false`)
- `pref_icon_shape` (`String`: `"squircle"` | `"circle"` | `"rounded_square"` | `"teardrop"` | `"pebble"`)
- `pref_grid_preset` (`String`: `"4x5"` default, `"4x4"`, `"5x5"`, `"5x6"`)
- `pref_show_home_labels` (`boolean`, default `true`)
- `pref_clock_style` (`String`: `"stacked"` | `"compact"` | `"analog"`)
- `pref_enabled_widgets` (`Set<String>`: default `{"at_a_glance", "m3_clock"}`)
- `pref_drawer_blur_radius` (`float`: `24f`)
- `pref_drawer_opacity` (`float`: `0.90f`)
- `pref_animation_speed` (`String`: `"standard"` | `"snappy"` | `"reduced"`)
- `pref_dock_packages` (`String` ordered CSV so slot order is preserved!)
- `pref_home_tile_packages` (`String` ordered CSV)
- `pref_app_usage_counts` (`String` JSON/CSV map of `pkg -> count:lastUsedMs`)

---

## 8. Motion, Physics & Haptics Specification

All motion obeys `LauncherPreferences.getAnimationSpeedMultiplier()` (`1.0f` Standard, `0.7f` Snappy, `0.0f` Reduced):

| Interaction | Spring / Curve Parameters | Visual Choreography | Haptics |
|---|---|---|---|
| **Icon Press (`ACTION_DOWN`)** | Spatial Spring: `stiffness = 900f`, `dampingRatio = 0.82f` | `scaleX/Y -> 0.92f` | `HapticFeedbackConstants.KEYBOARD_TAP` |
| **Icon Release / Launch** | Spatial Spring: `stiffness = 650f`, `dampingRatio = 0.65f` | `scaleX/Y -> 1.0f` + subtle bounce; `ActivityOptions.makeScaleUpAnimation` (or `makeClipRevealAnimation`) on launch | `CONFIRM` (API 30+) / `VIRTUAL_KEY` |
| **App Drawer Slide & Settle** | `BottomSheetBehavior` 1:1 finger tracking; Effects Spring `stiffness = 450f, damping = 1.0f` for scrim | `slideOffset 0..1`: `wallpaper` scale `1.0 -> 1.05`, `RenderEffect` blur `0 -> maxBlurPx`, `mainContent` alpha `1 -> 0` by `0.45`, `appDrawerScrim` alpha `0 -> drawerOpacity`, search pill scale `0.94 -> 1.0` | Subtle `GESTURE_START` / `CONFIRM` on snap |
| **Fast-Scroller Bubble** | Spatial Spring: `stiffness = 750f`, `dampingRatio = 0.72f` | Bubble scales `0.6f -> 1.0f`, `alpha 0 -> 1`, tracks finger Y clamped inside drawer bounds | `CLOCK_TICK` on each letter change |
| **Home Page / Widget Settle** | `ViewPager2` `MarginPageTransformer(16dp)` + subtle parallax | Neighboring page scales `0.96f -> 1.0f` | None |
| **Long-Press Context Sheet** | Spatial Spring on pressed icon (`0.92f -> 1.0f`) + M3 bottom sheet enter (`EmphasizedDecelerate`) | Sheet rises with `28dp` rounded top; scrim fades smoothly | `LONG_PRESS` |
| **Predictive Back (Drawer Open)** | `OnBackPressedCallback` / `OnBackAnimationCallback` (API 34+) | During back swipe progress `0..1`, `appDrawerContainer` scales `1.0 -> 0.94` and translates down `0 -> 48dp` before collapsing to `STATE_HIDDEN` | `GESTURE_END` on commit |
| **Cleanup Mandate** | **Remove** `animateShimmerEffect()` and `animateGlowEffect()` from `ModernLauncherActivity.applyThemeAwareAnimations()` | Prevents infinite `ValueAnimator` from overwriting dock backgrounds or tinting clock text backgrounds | — |

---

## 9. Secondary Screens Material 3 Expressive Polish

### 9.1 `LoginActivity` (`activity_login.xml`)
- Edge-to-edge (`UiPolishUtils.enableEdgeToEdge`) with `WindowInsetsCompat.Type.systemBars() | ime()` padding on the scrollable container so the keyboard never obscures the login button.
- Background bound to `?attr/colorSurface` (subtle radial tonal accent using `?attr/colorPrimaryContainer` at `12%` alpha behind logo).
- Logo badge: `MaterialCardView` (`24dp` corner, `?attr/colorPrimaryContainer` fill) hosting vector `ic_launcher_logo`.
- Kiosk badge pill: `bg_tonal_chip` (`?attr/colorSecondaryContainer` fill, `?attr/colorOnSecondaryContainer` text).
- Login card: `MaterialCardView` (`28dp` corner, `?attr/colorSurfaceContainer`, `0dp` elevation, `1dp` `?attr/colorOutlineVariant` stroke).
- Inputs: `Widget.Material3.TextInputLayout.OutlinedBox` (`16dp` corners, `?attr/colorSurfaceContainerLow` box fill, crisp vector `ic_person_24` and `ic_lock_24` start icons instead of Holo `@android:drawable/*`).
- Primary CTA: `MaterialButton` (`56dp` height, `28dp` corner, `?attr/colorPrimary` / `?attr/colorOnPrimary`).

### 9.2 `AdminDashboardActivity` (`activity_admin_dashboard.xml`)
- Edge-to-edge + `WindowInsetsCompat` padding + `MaterialToolbar` (`Widget.Material3.Toolbar`, `?attr/colorSurface`, centered or Pixel-left `TitleLarge` title, clean logout action).
- Replace single giant card with **4 grouped M3 tonal section cards** (`24dp` corner, `?attr/colorSurfaceContainer`, `16dp` vertical spacing, `20dp` padding):
  1. **Device Controls:** `MaterialSwitch` rows (`Wi-Fi`, `Bluetooth`, `Allow User Settings`) with leading `24dp` tinted icons.
  2. **Security & Lock Protector:** `MaterialSwitch` (`Lock Screen Protector`, `Block Quick Settings`), interactive `MaterialCardView` (`?attr/colorSurfaceContainerHigh`, `16dp` corner) for Power Off Menu text with trailing `ic_edit_24` + M3 `colorErrorContainer` warning banner, and `Grant Accessibility` tonal button.
  3. **Kiosk Apps & Launcher:** `MaterialSwitch` (`Show All Installed Apps`), `Select Whitelisted Apps` filled/tonal button, `Wallpaper & Style` quick-launch button, `Grant Permissions`, `Change Admin Password`, `Security Audit Log`, and clean Launcher setting card.
  4. **Session & Kiosk Exit:** `Exit Kiosk Mode (Admin)` declared cleanly in XML (`Widget.Material3.Button.OutlinedButton` with `?attr/colorError` text/stroke — removing `injectExitKioskButton()`), plus `Exit Admin` button.

### 9.3 `WhitelistAppsActivity` (`activity_whitelist_apps.xml` & `item_whitelist_app.xml`)
- Edge-to-edge + `WindowInsetsCompat` + `MaterialToolbar` (`?attr/colorSurface`) + `ThemeHelper.applyLauncherTheme(this)`.
- Top Summary Card (`24dp` corner, `?attr/colorSurfaceContainer`): `MaterialSwitch` (`Show All Installed Apps`), live selected count chip, and `Select All` / `Clear` M3 outlined/tonal chips.
- M3 Search Pill (`28dp` corner, `?attr/colorSurfaceContainerHigh` filled box, `ic_search_24`, clear button).
- App List Rows (`item_whitelist_app.xml`): `MaterialCardView` (`20dp` corner, `?attr/colorSurfaceContainerLow`, `0dp` elevation), shaped app icon (`44dp`), `TitleMedium` name (`?attr/colorOnSurface`), `BodySmall` package (`?attr/colorOnSurfaceVariant`), and `MaterialSwitch`.
- Primary Save Action: `ExtendedFloatingActionButton` (`id/fabSaveWhitelist`, anchored `bottom|end`, `16dp` margin + nav-bar inset, `shrink()` on scroll down / `extend()` on scroll up). Keep `buttonSaveWhitelist` alias or migrate click binding cleanly in `WhitelistAppsActivity`.

---

## 10. Parallel Implementation Plan & Strict File Ownership Split

Three implementation workers (`ui-builder`, `drawer-widgets`, `motion-integrator`) can execute in parallel with **zero file overlap** by adhering to these boundaries:

### 10.1 Worker 1 — `ui-builder` (Tokens, Themes, Preferences, Wallpaper & Style, Secondary Screens)
- **Gradle & Manifest:**
  - `gradle/libs.versions.toml` (add `viewpager2 = "1.1.0"`, `palette = "1.1.0"`, `dynamicanimation = "1.1.0"`)
  - `app/build.gradle.kts` (implement `libs.viewpager2`, `libs.palette`, `libs.dynamicanimation`)
  - `app/src/main/AndroidManifest.xml` (declare non-exported `WallpaperStyleActivity`)
- **Preferences, Theme & Icon Helpers (New + Refactored):**
  - `utils/LauncherPreferences.java` *(new)*
  - `utils/ThemeHelper.java` *(new)*
  - `utils/ThemeManager.java` *(update to delegate to `LauncherPreferences`/`ThemeHelper`)*
  - `utils/WallpaperPresetRegistry.java` *(new)*
  - `utils/IconShapeHelper.java` *(new)*
  - `utils/ThemedIconHelper.java` *(new)*
- **Wallpaper & Style Hub:**
  - `WallpaperStyleActivity.java` *(new)* + `res/layout/activity_wallpaper_style.xml` *(new)*
  - `sheets/GalleryPickerBottomSheet.java` *(new)* + `res/layout/bottom_sheet_gallery_picker.xml` *(new)* + `res/layout/item_gallery_image.xml` *(new)* + `res/layout/item_wallpaper_preset.xml` *(new)* + `res/layout/item_color_swatch.xml` *(new)*
- **Resources & Drawables:**
  - `res/values/colors.xml`, `res/values-night/colors.xml`
  - `res/values/themes.xml`, `res/values-night/themes.xml`, `res/values/styles.xml`, `res/values/styles_modern.xml`, `res/values/launcher_styles.xml`, `res/values/dimens.xml`, `res/values/strings.xml`
  - `res/drawable/wallpaper_m3_*.xml` *(4 new presets)*
  - `res/drawable/ic_*.xml` & `res/drawable/bg_*.xml` *(M3 vector icons + pill/dock/drawer/bubble/card shapes)*
- **Secondary Screens:**
  - `BaseKioskActivity.java`
  - `LoginActivity.java` + `res/layout/activity_login.xml`
  - `AdminDashboardActivity.java` + `res/layout/activity_admin_dashboard.xml`
  - `WhitelistAppsActivity.java` + `res/layout/activity_whitelist_apps.xml` + `res/layout/item_whitelist_app.xml`

### 10.2 Worker 2 — `drawer-widgets` (Multi-Page Home, Widgets, Sheets, Drawer Rail & Adapters)
- **Home Canvas, Pager & Built-In Widgets:**
  - `adapters/HomePagerAdapter.java` *(new)* + `res/layout/page_home_canvas.xml` *(new)*
  - `views/PageIndicatorView.java` *(new)*
  - `views/AtAGlanceView.java` *(new)* + `res/layout/widget_at_a_glance.xml` *(new)*
  - `views/PixelClockWidgetView.java` *(new)* + `res/layout/widget_pixel_clock.xml` *(new)*
  - `views/DeviceHealthWidgetView.java` *(new)* + `res/layout/widget_device_health.xml` *(new)*
  - `views/QuickActionsWidgetView.java` *(new)* + `res/layout/widget_quick_actions.xml` *(new)*
  - `views/SessionShiftWidgetView.java` *(new)* + `res/layout/widget_session_shift.xml` *(new)*
  - `widgets/WidgetRegistry.java` *(new)* + `widgets/WidgetSlotHost.java` *(new)*
- **Interactive Sheets:**
  - `sheets/HomeOptionsBottomSheet.java` *(new)* + `res/layout/bottom_sheet_home_options.xml` *(new)*
  - `sheets/WidgetPickerBottomSheet.java` *(new)* + `res/layout/bottom_sheet_widget_picker.xml` *(new)* + `res/layout/item_widget_picker.xml` *(new)*
  - `sheets/AppContextBottomSheet.java` *(new)* + `res/layout/bottom_sheet_app_context.xml` *(new)*
- **App Drawer Controls & Adapters:**
  - `views/AlphabetFastScrollerView.java` *(new)*
  - `utils/AppUsageTracker.java` *(new)*
  - `adapters/SuggestedAppsAdapter.java` *(new)* + `res/layout/item_suggested_app.xml` *(new)*
  - `adapters/ModernAppAdapter.java` + `res/layout/item_app_modern.xml`
  - `adapters/ModernDockAdapter.java` + `res/layout/item_dock_app.xml`
  - `res/layout/item_quick_access_app.xml`

### 10.3 Worker 3 — `motion-integrator` (Launcher Assembly, Spring/Blur Physics, Predictive Back, Haptics)
- **Primary Launcher Activity & Layout:**
  - `res/layout/activity_modern_launcher.xml` (clean edge-to-edge Pixel Home with `AtAGlanceView`, `ViewPager2`, `PageIndicatorView`, M3 `homeSearchPill`, floating tonal `dockContainer`, and upgraded `appDrawerContainer` with `SuggestedApps` strip, `AlphabetFastScrollerView`, `fastScrollBubble`, and single `appDrawerScrim`)
  - `ModernLauncherActivity.java` (wires `ThemeHelper`, `LauncherPreferences`, `HomePagerAdapter`, `AppUsageTracker`, `AlphabetFastScrollerView`, `HomeOptionsBottomSheet`, `WidgetPickerBottomSheet`, `AppContextBottomSheet`, `WallpaperStyleActivity`, IME + system bar `WindowInsetsCompat`, and removes `animateShimmerEffect`/`animateGlowEffect` bugs)
- **Motion, Blur & Haptics Core:**
  - `utils/AdvancedAnimationUtils.java` (animation speed scaling from `LauncherPreferences`, drawer/bubble/container spring helpers, cleanup of background-clobbering shimmer/glow helpers)
  - `utils/UiPolishUtils.java` (configurable `RenderEffect` blur + API 29–30 fallback, predictive back progress transform helper, unified M3 haptic helpers)
  - `res/anim/*.xml` (tune drawer/activity transitions to M3 emphasized easing if needed)

### 10.4 Execution Order & Interface Contract
1. **Phase 1 (Parallel Foundation):** `ui-builder` lands Gradle deps, `colors.xml`, `LauncherPreferences`, `ThemeHelper`, `IconShapeHelper`, `ThemedIconHelper`, and drawable/icon resource names first (or alongside `drawer-widgets` and `motion-integrator` building against the agreed signatures above).
2. **Phase 2 (Parallel Assembly):** `drawer-widgets` finishes widgets, sheets, fast scroller, and adapters; `ui-builder` finishes `WallpaperStyleActivity` and `Login`/`Admin`/`Whitelist` polish.
3. **Phase 3 (Final Integration & Build Check):** `motion-integrator` wires everything cleanly into `ModernLauncherActivity` + `activity_modern_launcher.xml`, applies spring/blur/predictive-back physics, and verifies full Gradle compilation (`./gradlew assembleDebug` + `./gradlew testDebugUnitTest`).
