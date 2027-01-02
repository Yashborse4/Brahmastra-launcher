# Known Issues & Engineering TODO

This document tracks verified engineering status, completed hardening/refactors, and remaining improvements across the **Brahmastra Launcher** codebase (currently **75** main Java files across `mobile` and `military` product flavors).

---

## 1. Security & Kiosk Enforcement

- [x] **Remove Hardcoded Auth Bypasses & `su -c` Execution**: Removed temporary `14428` bypass/fallback logic in `LoginActivity` and `BaseKioskActivity` and removed `su -c` shell DB copying; `AuthRepository` uses standard Java file I/O.
- [x] **Remove Plaintext `AppConfig.ADMIN_PASSWORD` Constant**: Removed from `AppConfig.java` (only `ADMIN_USERNAME = "14428"` remains; admin password stored via `SecureCredentialManager`).
- [x] **Centralize OEM Settings Package Checks**: Added `AppConfig.isSettingsPackage()` and reused it across `BaseKioskActivity`, `LockScreenProtectorService`, `KioskPersistenceService`, and `DeviceOwnerPolicyManager`.
- [x] **Strict Whitelist-Only App Enforcement (`KioskAppEnforcer`)**: Added `KILL_BACKGROUND_PROCESSES`, `AppConfig.isEssentialSystemPackage()`, `KioskAppEnforcer` (`enforceDisallowedForeground`, `killDisallowedApp`, `killAllDisallowedBackgroundApps`, `syncDeviceOwnerSuspension`), instant `LockScreenProtectorService` redirects with per-package cooldown, and `WhitelistAppsActivity` sync.
- [x] **Wi-Fi & Bluetooth Enforcement Hardening**: Removed dead `NetworkLockReceiver`, expanded Device Owner `UserManager` restrictions (`DISALLOW_CONFIG_TETHERING`, `DISALLOW_NETWORK_RESET`, `DISALLOW_AIRPLANE_MODE`, API 33+ Wi-Fi restrictions, `DISALLOW_BLUETOOTH_SHARING`), added `EnforcementState` + backoff + persistent compliance alert notification.
- [x] **Harden `MdmPolicySyncManager`, `SilentUpdateManager`, and Direct Boot**: Added origin/payload guards, safer session cleanup, and Direct Boot CE storage protection.
- [x] **Async `SecurityAuditLogger` & Admin Password Change UI**: Moved audit log writes off the calling thread and wired password changes through `SecureCredentialManager`.
- [x] **Resolve `ProtectedPermissions` Lint Errors**: Reduced `ProtectedPermissions` from **7 → 0** by removing invalid privileged `<uses-permission>` entries from `AndroidManifest.xml`.
- [x] **Bump `PBKDF2_ITERATIONS` (`12000 → 100000`) & Password Buffer Hygiene**: Added backward-compatible `admin_iterations` preference with transparent re-hash on login, bounds checks in `verifyStoredPassword`, `Arrays.fill` / `spec.clearPassword()`, and `Locale.ROOT` formatting in `SecureCredentialManager`.
- [x] **Admin-Gated App Uninstall (`mobile` & `military`)**: Strictly gated app uninstalls from Drawer/Home/Dock behind active Admin login or Admin PIN (`runWithAdminPinOrLogin`), with first-time PIN setup when unconfigured, `ActivityResultLauncher` instant cleanup (cache, dock, home, shortcuts, folders), and audit logging.
- [ ] **SQLite Employee Credential Hashing / Encryption**: Migrate local employee SQLite databases (`Su.db`, `AeroPara.db`, `wireharness.db`, `manufacturing.db`, `PoDocumentview.db`) to salted hashes or encrypted DB storage (`SQLCipher`) *(requires external DB producer coordination)*.
- [x] **Fix `SessionManager.getSessionTimeoutHours()` Integer Division**: Changed return type to `double` (`0.5` for 30 min), added `getSessionTimeoutMinutes()`, and fixed `Locale.ROOT` formatting.

---

## 2. Architecture, Refactoring & Dead Code Cleanup

- [x] **Single-Launcher Consolidation & Dead Code Removal**: Removed legacy `HomeScreenActivity`, `AppDrawerActivity`, `AppListActivity`, `ThemeManager`, `HomeScreenGridManager`, `DummyAccessibilityService`, `gesture/*`, orphaned `.kt` files, `SuggestedAppsAdapter` / `AppUsageTracker`, `LottieAnimationUtils` (+ `libs.lottie`), and 7 additional dead Java files (`EnhancedRecyclerViewAnimator`, `OEMKioskManager`, `EnhancedGestureDetector`, `WallpaperUtils`, `OEMOverlayManager`, `AppAdapter`, `GridSpacingItemDecoration`). Switched `libs.core.ktx` → `libs.core`.
- [x] **`mobile` & `military` Product Flavors**: Configured `edition` flavor dimension (`com.example.brahmastra.mobile` with kiosk/login/radio-lock disabled vs `com.example.brahmastra.military` with full lockdown).
- [x] **Refactored 4 Monolithic Classes**:
  - `LoginActivity.java` (**1,190 lines**) ← extracted `repositories/AuthRepository.java` (**534 lines**).
  - `receivers/BrahmastraDeviceAdminReceiver.java` (**244 lines**) ← extracted `managers/DeviceOwnerPolicyManager.java` (**831 lines**).
  - `ModernLauncherActivity.java` (**2,691 lines**) ← extracted `controllers/LauncherGestureController.java` (**199 lines**) and `controllers/LauncherDragController.java` (**285 lines**).
  - `WallpaperStyleActivity.java` (**1,228 lines**) ← extracted `utils/WallpaperStylePreviewBinder.java` (**203 lines**).
- [x] **Consolidate `docs/` Specs**: Replaced five large markdown drafts (~135 KB) with concise `docs/DESIGN_NOTES.md`.
- [ ] **Further Decompose Remaining Large Classes** *(optional)*:
  - `ModernLauncherActivity.java` (2,691 lines)
  - `WallpaperStyleActivity.java` (1,228 lines)
  - `LoginActivity.java` (1,190 lines)
  - `AdminDashboardActivity.java` (1,019 lines)
  - `utils/AdvancedAnimationUtils.java` (903 lines)
  - `MainActivity.java` (728 lines)
  - `services/LockScreenProtectorService.java` (656 lines)
  - `services/KioskPersistenceService.java` (599 lines)
  - `WhitelistAppsActivity.java` (515 lines)
  - `managers/SystemControlManager.java` (510 lines)

---

## 3. Build, Release Signing, Lint & Testing

- [x] **Conditional Release Signing Config (`app/build.gradle.kts`)**: Added `keystore.properties` / env-var signing block and `keystore.properties.example` template.
- [x] **Narrow `app/proguard-rules.pro`**: Trimmed down to **43 lines**.
- [x] **Enable Release Lint Checks**: Enabled `checkReleaseBuilds = true` and removed duplicate `abortOnError` in `app/build.gradle.kts`.
- [x] **Low-RAM Memory Optimization**: Tuned `IconCache` / `ThemedIconHelper` caching and added `onTrimMemory()` handling.
- [ ] **Provision Real Release Keystore Outside Git**: Generate a local release `.jks` and create gitignored `keystore.properties` (see `keystore.properties.example`) before publishing signed release builds.
- [ ] **Full On-Device Espresso & Device Owner Testing**: Run instrumented tests and end-to-end Device Owner verification (persistent HOME lock, Lock Task, Wi-Fi/BT restrictions, Power Off/QS guard, drag-and-drop slides) across real Android 10–15 devices.
- [ ] **Continue Trimming Deferred Lint Checks**: Progressively fix remaining warnings in `app/lint-baseline.xml` and re-enable deferred checks (`MissingPermission`, `ObsoleteSdkInt`, `Deprecated`, `MissingSuperCall`).

---

## 4. Launcher Features & UX

- [x] **Strict 5×5 Home Grid & Cascade Overflow**: Default `GRID_5X5` (`25` slots), centralized `WidgetRegistry.getWidgetRowCost()`, `HomePagesLayoutHelper.insertAndCascadeOverflow()` / `rebalancePages()`, dynamic right-edge slide creation, and auto-pruning empty slides.
- [x] **Zone-Based Gestures & Clean Home Screen**: Removed empty dark dock bar and click-to-open-drawer, removed Quick Actions card, added "Apps" to long-press `HomeOptionsBottomSheet`, and implemented zero-allocation zone-based gestures.
- [x] **12-Option iOS + Pixel Customization Suite**: Added `WidgetStyleHelper` supporting 6 clock styles, font, size, alignment, 12h/24h, seconds, date format, widget surface/radius, icon shapes/size, and label font with live preview.
- [x] **Widget Resize/Reorder, Page Manager & Notification Badges**: Added interactive widget management, slide overview, and badge broadcasts (`ACTION_NOTIFICATION_BADGES_CHANGED`).
- [x] **Third-Party `AppWidgetHost` Widgets & Interactive Resize Handles**: Added `AppWidgetHostManager`, searchable async `AppWidgetPickerBottomSheet`, `WidgetResizeFrame` (top/bottom drag handles, haptic row snapping, live row badge, `updateHostViewOptions`), and `PinItemRequestActivity` for incoming `CONFIRM_PIN_SHORTCUT` / `CONFIRM_PIN_APPWIDGET` requests.
- [x] **Pinnable App Shortcuts, Drag-to-Create Home Folders & Hide Apps**: Added `ShortcutManagerHelper` (`shortcut:<pkg>/<id>` with label+icon caching), `HomeCanvasFolderHelper` (`folder:<id>` with drag-merge, rename, ungroup), and Admin-PIN-gated Hide/Unhide Apps synced with `ProtectionStatusActivity.PREF_HIDDEN_APPS`.
- [x] **Unified Caching & Memory Trim Optimization**: Added `WallpaperManager` `SoftReference` bitmap cache, `MonetColorExtractor.trimMemory()`, write-through caches in `LauncherPreferences` and `HomePagerAdapter` slot positions, `ShortcutManagerHelper` label cache, and coordinated `onTrimMemory()` eviction.
- [x] **Home Screen Launch & Adapter Fixes**: Fixed empty-slot listener leaks in `ModernAppAdapter`, added `CATEGORY_LAUNCHER` / `exported` fallback and non-animated `startActivity` retry in `ModernLauncherActivity`, optimized `WhitelistAppsActivity` search with `Locale.ROOT` + `DiffUtil`, and cleaned up deprecated `onBackPressed()` overrides.
