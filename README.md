<div align="center">

# 🛡️ Brahmastra Launcher

**Enterprise-grade, kiosk-locked Android Home Screen with Material 3 UI, Lock Screen Protection, and Device Owner Security**

[![Android](https://img.shields.io/badge/Android-10%20to%2015%20(API%2029--35)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Material 3](https://img.shields.io/badge/Material%203-UI%20%26%20Glassmorphism-6750A4?logo=materialdesign&logoColor=white)](https://m3.material.io)
[![Non-Rooted](https://img.shields.io/badge/Non--Rooted-Android%2012%2B%20Ready-0EA5E9)](#non-rooted-android-12-compatibility)
[![Build](https://img.shields.io/badge/Build-Gradle%208.13%20%7C%20Java%2011-02303A?logo=gradle&logoColor=white)](app/build.gradle.kts)

</div>

---

## 📸 Visual Preview

| Home Screen & App Tiles | Frosted-Glass App Drawer | Admin Security Dashboard |
| :---: | :---: | :---: |
| <img src="docs/images/launcher_home.jpg" width="240" alt="Home Screen & App Tiles" /> | <img src="docs/images/glass_drawer.jpg" width="240" alt="Frosted-Glass App Drawer" /> | <img src="docs/images/admin_dashboard.jpg" width="240" alt="Admin Security Dashboard" /> |
| *Customizable squircle tiles, digital clock & translucent dock* | *Real-time `RenderEffect` blur & spring physics* | *Wi-Fi/Bluetooth overrides, Lock Protector & Power Menu guard* |

---

## ✨ Key Features

### 🔒 Kiosk Security & Anti-Tamper
- **Mandatory Unlock Authentication**: `UnlockReceiver` and `BootReceiver` enforce login on startup, screen unlock, and after force-restarts (`BOOT_COMPLETED`, `LOCKED_BOOT_COMPLETED`, `REBOOT`, `QUICKBOOT_POWERON`).
- **Role-Based & SQLite Login**: Supports local SQLite databases (`Su.db`, `AeroPara.db`, `wireharness.db`, `manufacturing.db`, `PoDocumentview.db`) and Keystore-encrypted Admin credentials (`SecureCredentialManager` using PBKDF2-HMAC-SHA256 + `AndroidKeyStore` AES-GCM).
- **Lock Screen Protector (`LockScreenProtectorService`)**:
  - Detects **Power Off / Restart** dialogs and **Quick Settings** on the lock screen, immediately dismissing them and locking the device (`DevicePolicyManager.lockNow()`).
  - Customizable **Text of Power Off Menu** in the Admin Dashboard for OEM-specific shutdown labels (with an alarm/timer warning).
  - Blocks non-admin access to Device Settings, uninstall screens, Device Admin deactivation, and Default Home app changes unless unlocked via Admin password or Admin override.
- **Device Owner Lockdown (`BrahmastraDeviceAdminReceiver`)**:
  - Prevents uninstallation (`setUninstallBlocked`, `DISALLOW_UNINSTALL_APPS`, `DISALLOW_APPS_CONTROL`).
  - Permanently locks `ModernLauncherActivity` as the default `HOME` launcher (`addPersistentPreferredActivity`).
  - Blocks Safe Boot, Factory Reset, Adding Users, ADB Debugging, and USB File Transfer (`DISALLOW_SAFE_BOOT`, `DISALLOW_FACTORY_RESET`, `DISALLOW_ADD_USER`, `DISALLOW_DEBUGGING_FEATURES`, `DISALLOW_USB_FILE_TRANSFER`).
  - Enforces OS-level Lock Task mode (`setLockTaskPackages`) and Android 11+ Factory Reset Protection (`FactoryResetProtectionPolicy`).
- **Watchdog & Integrity Checks**: `KioskPersistenceService` auto-restarts if its task is removed (`onTaskRemoved`), and `SecurityIntegrityChecker` detects `su` binaries, root managers, and attached debuggers.

### 📶 Network & Settings Controls (With Admin Overrides)
- **Strict Wi-Fi & Bluetooth Blocking**: `NetworkMonitorService`, `NetworkLockReceiver`, `BrahmastraDeviceAdminReceiver`, and `LockScreenProtectorService` block Wi-Fi and Bluetooth from Settings and the top-down Quick Settings drawer.
- **Admin Override Toggles**: Admins can selectively grant users access to **Wi-Fi**, **Bluetooth**, or **Settings** from `AdminDashboardActivity`—or unlock Settings temporarily (2 minutes) with the Admin password.

### 🎨 Material 3 UI & Flagship Smoothness
- **Material 3 Theme**: `Theme.Material3.DayNight.NoActionBar` and `Widget.Material3.*` components (`styles.xml`).
- **5 Built-in Material Mesh Wallpapers**: `Aurora`, `Sunset`, `Ocean`, `Lavender`, and `Obsidian` (`wallpaper_material_*.xml`), selectable from the launcher menu and persisted across restarts.
- **Apple / One UI Fluidity**: Real-time `RenderEffect` frosted-glass blur (`0px → 32px` on Android 12+) with wallpaper depth zoom (`1.0x → 1.06x`), spring-physics icon animations, uniform squircle icon clipping (`UiPolishUtils`), tactile haptics, edge-to-edge rendering, and predictive back gestures.
- **Performance Optimized**: In-memory `LruCache` for app icons (`IconCache`), `DiffUtil` adapters (`AppInfoDiffCallback`), `RecyclerView` view caching, and R8 code/resource shrinking for release builds.
- **Responsive Phone & Tablet Layouts**: Automatically adapts app & home-tile grids (`4–8` columns) across phones, foldables, and `sw600dp` / `sw720dp` tablets in portrait and landscape.
- **Customizable Home Screen Tiles**: Pin or unpin any whitelisted app directly onto the home screen via **Customize Home Tiles**.

---

## 📱 Non-Rooted Android 12+ Compatibility

All features work on **non-rooted Android 12+ (API 31–35)** devices:
- **Standard Installation**: Role-based login, Keystore credential encryption, Settings Password Gate, Lock Screen Protector Accessibility Service, watchdog restart, root detection, Material 3 UI, wallpapers, and home tiles.
- **With Device Owner Provisioning (no root required)**: Anti-uninstall, permanent default launcher lock, Safe Boot / Factory Reset / ADB / USB restrictions, Wi-Fi / Bluetooth OS restrictions, Lock Task mode, and Factory Reset Protection.

---

## 🏗️ Project Architecture

```text
app/src/main/java/com/example/brahmastra/
├── MainActivity.java                  # Setup & permission flow
├── LoginActivity.java                 # Role-based & SQLite/Keystore authentication
├── ModernLauncherActivity.java        # Primary kiosk launcher, glass drawer & home tiles
├── AdminDashboardActivity.java        # Admin controls, overrides & Lock Protector config
├── WhitelistAppsActivity.java         # Manage allowed packages
├── AppConfig.java                     # Central configuration (packages, DBs, keys, timeouts)
├── adapters/
│   ├── AppInfoDiffCallback.java       # Shared DiffUtil callback
│   ├── ModernAppAdapter.java          # App grid & home tile adapter
│   └── ModernDockAdapter.java         # Translucent dock adapter
├── receivers/
│   ├── BootReceiver.java              # Auto-start on boot & force-restart
│   ├── UnlockReceiver.java            # Enforces login on device unlock
│   ├── NetworkLockReceiver.java       # Runtime Wi-Fi/Bluetooth lock enforcement
│   └── BrahmastraDeviceAdminReceiver.java
├── services/
│   ├── LockScreenProtectorService.java # Accessibility guard (Power Off, QS, Settings)
│   ├── NetworkMonitorService.java     # Foreground Wi-Fi/Bluetooth monitor
│   └── KioskPersistenceService.java   # Foreground kiosk watchdog
└── utils/
    ├── IconCache.java                 # LRU icon cache
    ├── SecureCredentialManager.java   # PBKDF2 + AndroidKeyStore AES-GCM
    ├── SecurityIntegrityChecker.java  # Root & debugger detection
    └── UiPolishUtils.java             # Squircle clip, blur, edge-to-edge & haptics
```

---

## 🚀 Setup & Installation

### 1. Build with Android Studio / Gradle
1. Open `Brahm/Brahmastra` in **Android Studio**.
2. In **Tools → SDK Manager**, install **Android 15.0 (API 35)** and **Android SDK Build-Tools 35.0.0** (accepting licenses).
3. Build from Android Studio or CLI:
   ```powershell
   .\gradlew.bat assembleDebug
   ```

### 2. Provision Device Owner (Recommended for Full Lockdown)
On a freshly reset, non-rooted Android device (with **no Google/work accounts added** and **USB Debugging enabled**):
```powershell
adb shell dpm set-device-owner com.example.brahmastra/.receivers.BrahmastraDeviceAdminReceiver
```

### 3. Activate Lock Screen Protector
1. Sign in as **Admin** (`14428` / `14428`).
2. Tap **Enable Lock Protector Service** in the Admin Dashboard and turn on **Brahmastra — Lock Screen Protector** in Android Accessibility Settings.
3. Set **Brahmastra** as the default Home app.

---

## 🔑 Default Credentials

| Role | Username | Password |
| :--- | :--- | :--- |
| **User** | `14427` | `14427` |
| **Admin** | `14428` | `14428` |

---

## 🧩 Guide: Adding New Features

1. **Whitelist a New App**: Add its package ID to `ALLOWED_PACKAGES` in `AppConfig.java` and inside `<queries>` in `AndroidManifest.xml`.
2. **Add a SQLite Auth Database**: Add the `.db` filename to `POSSIBLE_DB_NAMES` (and table name to `POSSIBLE_TABLE_NAMES`) in `AppConfig.java`.
3. **Add an Admin Policy**: Add a toggle in `res/layout/activity_admin_dashboard.xml`, wire it in `AdminDashboardActivity.java`, and enforce via `BrahmastraDeviceAdminReceiver` or `LockScreenProtectorService`.

---

## 📋 Known Issues & TODO

For a full list of verified technical debt, monolithic-class refactoring targets, testing gaps, and planned enhancements, see **[TODO.md](TODO.md)**.
