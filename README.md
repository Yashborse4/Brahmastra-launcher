<div align="center">

# 🛡️ Brahmastra Launcher

**Enterprise-grade, kiosk-locked Android Home Screen with Material 3 / Monet Dynamic Color, Lock Screen Protection, and Device Owner Security**

[![Android](https://img.shields.io/badge/Android-10%20to%2015%20(API%2029--35)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Material 3](https://img.shields.io/badge/Material%203-Monet%20Dynamic%20Color-6750A4?logo=materialdesign&logoColor=white)](https://m3.material.io)
[![Non-Rooted](https://img.shields.io/badge/Non--Rooted-Android%2012%2B%20Ready-0EA5E9)](#non-rooted-android-12-compatibility)
[![Build](https://img.shields.io/badge/Build-Gradle%208.13%20%7C%20Java%2011-02303A?logo=gradle&logoColor=white)](app/build.gradle.kts)

</div>

---

## 📸 Visual Preview

| Home Screen & App Tiles | Frosted-Glass App Drawer | Admin Security Dashboard |
| :---: | :---: | :---: |
| <img src="docs/images/launcher_home.jpg" width="240" alt="Home Screen & App Tiles" /> | <img src="docs/images/glass_drawer.jpg" width="240" alt="Frosted-Glass App Drawer" /> | <img src="docs/images/admin_dashboard.jpg" width="240" alt="Admin Security Dashboard" /> |
| *Minimal multi-page canvas, collapsible health & widgets* | *Real-time `RenderEffect` blur, fast scroll & spring physics* | *Wi-Fi/Bluetooth overrides, Lock Protector & Power Menu guard* |

---

## ✨ Key Features

### 🔒 Kiosk Security & Anti-Tamper
- **Mandatory Unlock Authentication**: `UnlockReceiver` and `BootReceiver` enforce login on startup, screen unlock, and after force-restarts (`BOOT_COMPLETED`, `REBOOT`, `QUICKBOOT_POWERON`, `MY_PACKAGE_REPLACED`). `BootReceiver` and `BootInitializer` guard Direct Boot CE storage access with `UserManager.isUserUnlocked()`.
- **Role-Based & SQLite Login**: Supports local SQLite databases (`Su.db`, `AeroPara.db`, `wireharness.db`, `manufacturing.db`, `PoDocumentview.db`) imported via standard Java file I/O (no `su`/shell execution) and Keystore-encrypted Admin credentials (`SecureCredentialManager` using PBKDF2-HMAC-SHA256 + `AndroidKeyStore` AES-GCM). Hardcoded auth bypasses are removed; first-time admin login prompts for password setup.
- **Strict Whitelist-Only App Enforcement (`KioskAppEnforcer`)**:
  - Unified `AppConfig.isAppAllowed()` source of truth across `ModernLauncherActivity`, `LockScreenProtectorService`, `KioskPersistenceService`, and `BrahmastraDeviceAdminReceiver.syncLockTaskPackages()` (with `whitelisted_apps_csv` fallback and OEM Settings checks).
  - Essential system exemptions (`android`, `com.android.systemui`, dynamic default IME/keyboard, phone/emergency, permission controller, package installer, `com.google.android.gms`, and self).
  - Blocks disallowed foreground apps immediately with a 500 ms per-package anti-loop cooldown (`GLOBAL_ACTION_BACK` + home redirect + `ActivityManager.killBackgroundProcesses()`).
  - On **Device Owner**, syncs `LockTask` packages and calls `DevicePolicyManager.setPackagesSuspended()` on disallowed launchable apps (auto-unsuspending when allowed or on authenticated Admin kiosk exit).
- **Lock Screen Protector (`LockScreenProtectorService`)**:
  - Detects **Power Off / Restart** dialogs and **Quick Settings** on the lock screen, immediately dismissing them and locking the device (`DevicePolicyManager.lockNow()`).
  - Customizable **Text of Power Off Menu** in the Admin Dashboard for OEM-specific shutdown labels.
  - Blocks non-admin access to Device Settings (centralized across OEMs via `AppConfig.isSettingsPackage()`), uninstall screens, Device Admin deactivation, and Default Home app changes unless unlocked via Admin password or override.
- **Device Owner Lockdown (`BrahmastraDeviceAdminReceiver`)**:
  - Prevents uninstallation (`setUninstallBlocked`, `DISALLOW_UNINSTALL_APPS`, `DISALLOW_APPS_CONTROL`).
  - Permanently locks `ModernLauncherActivity` as the default `HOME` launcher (`addPersistentPreferredActivity`).
  - Blocks Safe Boot, Factory Reset, Adding Users, ADB Debugging, and USB File Transfer.
  - Enforces OS-level Lock Task mode (`setLockTaskPackages`) and Android 11+ Factory Reset Protection (`FactoryResetProtectionPolicy`).
- **Watchdog, MDM & Silent Updates**: `KioskPersistenceService` auto-restarts on task removal, `SecurityIntegrityChecker` detects root/debuggers, `SecurityAuditLogger` records tamper/auth events, `MdmPolicySyncManager` syncs Managed Configurations / allowlisted HTTPS JSON policies (64 KB cap, optional Bearer token & HMAC-SHA256 verification), and `SilentUpdateManager` handles Device Owner silent APK installs (app-private path check, 250 MB cap, optional SHA-256 & signing-cert verification).
- **Package-Scoped Broadcasts**: Internal `com.example.brahmastra.*` broadcasts in `PackageChangeReceiver` and `SystemChangeReceiver` are scoped via `setPackage(...)`.

### 📶 Network & Settings Controls (With Admin Overrides)
- **Strict Wi-Fi & Bluetooth Blocking**: `NetworkMonitorService`, `NetworkLockReceiver`, `SystemControlManager`, `BrahmastraDeviceAdminReceiver`, and `LockScreenProtectorService` enforce radio policies silently without popups.
- **Admin Override Toggles**: Admins can selectively grant users access to **Wi-Fi**, **Bluetooth**, or **Settings** from `AdminDashboardActivity`—or unlock Settings temporarily with the Admin password.

### 🎨 Material 3 / Monet Dynamic Color & Pixel Customization
- **Pure-Java Monet Engine (`MonetColorScheme`, `MonetColorExtractor`)**: API 29–35 parity with 4-seed hue-diverse extraction, 5 styles (`tonal_spot`, `vibrant`, `expressive`, `neutral`, `monochrome`), and 3 WCAG contrast levels (`standard`, `medium`, `high`). See **[docs/DESIGN_NOTES.md](docs/DESIGN_NOTES.md)**.
- **Wallpaper & Style Hub (`WallpaperStyleActivity`)**: All home customization lives here (no trailing customize slide on the home screen) — built-in mesh & M3 tonal presets (`WallpaperPresetRegistry`), custom gallery wallpapers (off-thread decoding in `WallpaperManager`), Light/Dark/System theme mode (`ThemeHelper`), 9 preset palettes, custom HSL/Hex picker, selectable icon shapes, themed icons, grid presets (`4x4`–`5x6`), clock styles, drawer blur/opacity, animation speed controls, plus shortcuts for **Add / Pin Apps to Home** and **Manage Widgets**.
- **Clean Multi-Page Home, Dynamic Drag-and-Drop & Widgets**:
  - `ViewPager2` canvas (`HomePagerAdapter`, `HomePagesLayoutHelper`) with per-page persistence (migrates legacy flat tile lists onto page 0) and **zero duplicates** across slides.
  - **Drag-and-Drop with Dynamic Slides**: Drag apps from the **App Drawer** (auto-closes drawer on drag start) or across home slides. Dwelling at the **left edge** (`48dp`, `420 ms`) flips back; dwelling at the **right edge** (`48dp`, `420 ms`) advances or **creates a new slide** (up to 8 pages) with a smooth slide animation and haptic tick. Empty non-widget slides auto-delete on drop, drag end, or app removal — always keeping at least 1 slide (page 0).
  - **Decluttered Home & Collapsible Kiosk Health**: Empty bottom dock pill is hidden (`GONE`, no dark tint bar), **Quick Actions** widget is removed, and **Kiosk Health** (`DeviceHealthWidgetView`) collapses to a single slim row (`Kiosk Health` + battery pill + chevron) that smoothly expands on tap to reveal Wi-Fi, Bluetooth, Guard chips, and storage.
  - Built-in widgets: `AtAGlance`, `PixelClock`, `DeviceHealth` (collapsible), and `SessionShift`.
- **Zone-Based App Drawer Gestures (No Click-to-Open)**:
  - Tapping the search pill or dock does **not** open the app drawer. Use the swipe gesture zones or long-press the home screen → **Apps** (`HomeOptionsBottomSheet`).
  - **Open drawer:** Swipe UP in the **bottom 28%** of the home screen (`28dp` left/right edge exclusion, `|dy| > 1.5 * |dx|`, `>= 56dp` drag or `>= 350dp/s` fling).
  - **Close drawer:** Swipe DOWN in the **top 96dp** drawer header or when the app list is scrolled to the top (`28dp` edge exclusion, `>= 56dp` drag or `>= 350dp/s` fling).
  - **Top 72%** stays unobstructed for `ViewPager2` paging, scrolling, widget taps, and long-press menus.

---

## 📱 Non-Rooted Android 12+ Compatibility

All features work on **non-rooted Android 12+ (API 31–35)** devices:
- **Standard Installation**: Role-based login, Keystore credential encryption, Settings Password Gate, Lock Screen Protector Accessibility Service, watchdog restart, root detection, Monet theming, wallpapers, widgets, and customizable home tiles.
- **With Device Owner Provisioning (no root required)**: Anti-uninstall, permanent default launcher lock, Safe Boot / Factory Reset / ADB / USB restrictions, Wi-Fi / Bluetooth OS restrictions, Lock Task mode, silent APK updates, and Factory Reset Protection.

---

## 🏗️ Project Architecture

```text
app/src/main/java/com/example/brahmastra/
├── MainActivity.java                  # Guided setup & permission wizard
├── BaseKioskActivity.java             # Shared kiosk guardrails & settings gate
├── LoginActivity.java                 # Role-based & SQLite/Keystore authentication
├── LoginResult.java                   # Auth result model
├── ModernLauncherActivity.java        # Single launcher: multi-page canvas, dock & drawer
├── WallpaperStyleActivity.java        # Wallpaper, Monet color, icon & grid customization
├── AdminDashboardActivity.java        # Admin controls, overrides, audit log & policies
├── WhitelistAppsActivity.java         # Manage allowed packages
├── AppConfig.java                     # Central config (packages, DBs, OEM settings, keys)
├── activities/
│   └── TrampolineActivity.java        # Safe boot/background activity launch trampoline
├── adapters/                          # HomePager, ModernApp, ModernDock, SuggestedApps, DiffUtil
├── initializers/                      # BootInitializer (Direct Boot aware)
├── managers/                          # KioskAppEnforcer, MdmPolicySync, NotificationChannel,
│                                      # OEMKiosk, OEMOverlay, Permission, Receiver,
│                                      # SilentUpdate, SystemControl
├── models/                            # AppInfo
├── receivers/                         # Boot, Unlock, NetworkChange, NetworkLock, PackageChange,
│                                      # SilentInstall, SystemChange, BrahmastraDeviceAdminReceiver
├── services/                          # KioskPersistence, LockScreenProtector, NetworkMonitor, Overlay
├── sheets/                            # AppContext, CustomColorPicker, GalleryPicker,
│                                      # HomeOptions, WidgetPicker BottomSheets
├── utils/                             # HomePagesLayoutHelper, MonetColorScheme, MonetColorExtractor,
│                                      # DynamicColorApplier, ThemeHelper, ThemedIconHelper,
│                                      # LauncherPreferences, WallpaperManager, WallpaperPresetRegistry,
│                                      # IconCache, IconShapeHelper, AppUsageTracker,
│                                      # SecureCredentialManager, SecurityAuditLogger,
│                                      # SecurityIntegrityChecker, SessionManager, StatusBarController,
│                                      # UiPolishUtils, animations & helpers
├── views/                             # AlphabetFastScroller, AtAGlance, DeviceHealth (collapsible),
│                                      # MonetSwatch, PageIndicator, PixelClock, SessionShift
└── widgets/                           # WidgetRegistry, WidgetSlotHost
```

---

## 🚀 Setup & Installation

### 1. Build with Android Studio / Gradle
1. Open `Brahm/Brahmastra` in **Android Studio**.
2. In **Tools → SDK Manager**, install **Android 15.0 (API 35)** and **Android SDK Build-Tools 35.0.0** (accepting licenses).
3. Build and run unit tests:
   ```powershell
   .\gradlew.bat assembleDebug testDebugUnitTest
   ```
4. **Release Signing (Optional)**: Configure `keystore.properties` (gitignored) or set `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD` environment variables before running `assembleRelease`.

### 2. Provision Device Owner (Recommended for Full Lockdown)
On a freshly reset, non-rooted Android device (with **no Google/work accounts added** and **USB Debugging enabled**):
```powershell
adb shell dpm set-device-owner com.example.brahmastra/.receivers.BrahmastraDeviceAdminReceiver
```

### 3. Activate Lock Screen Protector
1. Sign in with the **Admin** account (username `14428`). On first login with no password configured, the app prompts you to set an Admin password stored securely via `SecureCredentialManager` (no hardcoded password or bypass exists).
2. Tap **Enable Lock Protector Service** in the Admin Dashboard and turn on **Brahmastra — Lock Screen Protector** in Android Accessibility Settings.
3. Set **Brahmastra** as the default Home app.

---

## 🧩 Guide: Adding New Features

1. **Whitelist a New App**: Add its package ID to `ALLOWED_PACKAGES` in `AppConfig.java` and inside `<queries>` in `AndroidManifest.xml`.
2. **Add a SQLite Auth Database**: Add the `.db` filename to `POSSIBLE_DB_NAMES` (and table name to `POSSIBLE_TABLE_NAMES`) in `AppConfig.java`.
3. **Add an Admin Policy**: Add a toggle in `res/layout/activity_admin_dashboard.xml`, wire it in `AdminDashboardActivity.java`, and enforce via `BrahmastraDeviceAdminReceiver`, `SystemControlManager`, or `LockScreenProtectorService`.
4. **Add a Built-in Widget**: Register a definition in `widgets/WidgetRegistry.java` and add the view in `views/`.

---

## 📋 Known Issues & TODO

For verified technical debt, security hardening tasks, refactoring targets, and testing gaps, see **[TODO.md](TODO.md)**. For Material 3 / Monet architecture details, see **[docs/DESIGN_NOTES.md](docs/DESIGN_NOTES.md)**.
