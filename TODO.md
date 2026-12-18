# Known Issues & Engineering TODO

This document tracks verified technical debt, structural issues, and upcoming improvements across the **Brahmastra Launcher** codebase.

---

## 1. Critical / Security & Correctness Issues

- [ ] **Remove Plaintext Fallback Seed in `AppConfig.java` (Line 95)**:
  - `AppConfig.ADMIN_PASSWORD` (`"14428"`) is still used as the initial seed for `SecureCredentialManager` on first launch. Add an in-app **Change Admin Password** flow in `AdminDashboardActivity` and provision initial credentials via MDM/setup rather than a compiled constant.
- [ ] **Add User-Credential Hashing / Encryption for SQLite Databases**:
  - Local SQLite databases (`Su.db`, `AeroPara.db`, `wireharness.db`, `manufacturing.db`, `PoDocumentview.db`) are queried directly by `LoginActivity`; add salted password hashing or encrypted database support (`SQLCipher`).
- [ ] **Remove Unused `DummyAccessibilityService`**:
  - `LockScreenProtectorService` is now the real active `AccessibilityService`. Remove `DummyAccessibilityService` and `res/xml/dummy_accessibility.xml` once verified on Android 14/15 devices.

---

## 2. Code Structure & Cleanup Issues

- [ ] **Remove Loose Scratch/Backup Files in Project Root**:
  - Clean up unused root-level files outside `app/`: `BluetoothController.java`, `AndroidManifest.xml`, `AndroidManifest_Bluetooth.xml`, `AndroidManifest_DeviceOwner.xml`, `activity_main.xml`, `strings.xml`, `build.gradle`, `drawable/`, `CLEANUP_SUMMARY.md`, `Progress.md`, `Requirement.md`, and `COMPREHENSIVE_PROJECT_DOCUMENTATION.md`.
- [ ] **Split Monolithic Activities & Services**:
  - Several core classes exceed 1,000 lines and mix UI, database, permission, and animation logic:
    - `LoginActivity.java` (2,174 lines) — extract SQLite repository into a dedicated `AuthRepository`.
    - `ModernLauncherActivity.java` (1,967 lines) — extract wallpaper, gesture, and telemetry helpers.
    - `MainActivity.java` (1,813 lines) — streamline permission onboarding.
    - `BrahmastraDeviceAdminReceiver.java` (1,027 lines) — separate OEM-specific policy helpers.
- [ ] **Retire Overlapping Legacy Launcher Activities**:
  - Consolidate or remove `HomeScreenActivity.java` (1,690 lines, including unimplemented `TODO`s at lines 266 and 1019), `AppDrawerActivity.java` (902 lines), and `AppListActivity.java` in favor of `ModernLauncherActivity`.
- [ ] **Strip Commented-Out Blocks & Emoji Log Strings**:
  - Remove large commented-out legacy blocks in `NetworkMonitorService.java` (lines 620–680+) and `// ✅ Fix #...` / emoji log tags across older classes.

---

## 3. Build, Testing & Quality Tooling

- [ ] **Re-enable Strict Lint Checks (`app/build.gradle.kts`)**:
  - `lint` currently sets `abortOnError = false`, `checkReleaseBuilds = false`, and disables `MissingPermission`, `ObsoleteSdkInt`, `Deprecated`, and `MissingSuperCall`. Resolve baseline warnings and re-enable release lint checks.
- [ ] **Add Unit & Instrumentation Tests**:
  - `ExampleUnitTest.java` and `ExampleInstrumentedTest.java` are still default template stubs. Add unit tests for `SecureCredentialManager`, `AppInfoDiffCallback`, `IconCache`, and `LockScreenProtectorService` keyword matching, plus Espresso UI tests for `LoginActivity` and `AdminDashboardActivity`.
- [ ] **Convert Launcher Logo to Vector XML (`ic_launcher_logo.xml`)**:
  - Replace raster `res/drawable/ic_launcher_logo.png` with a pure `<vector>` XML drawable for smaller APK size and lossless scaling at all DPIs.
- [ ] **Remove Unused `WALLPAPER_REFRESH_INTERVAL_MS` Constant**:
  - `AppConfig.WALLPAPER_REFRESH_INTERVAL_MS` (line 136) is unused and can be removed.

---

## 4. Planned Feature Enhancements

- [ ] **Admin Password Change UI**: Allow Admins to rotate the Admin password in `AdminDashboardActivity` via `SecureCredentialManager.setAdminPassword(...)`.
- [ ] **Audit Logging**: Record login attempts, failed Settings unlock attempts, and Power Off / Quick Settings lock triggers with timestamps.
- [ ] **Remote MDM Policy Sync**: Support syncing `ALLOWED_PACKAGES`, `KEY_SHOW_ALL_APPS`, and `KEY_POWER_OFF_MENU_TEXTS` from a central server.
- [ ] **Kotlin + Coroutines Migration**: Re-enable `kotlin-android` in `app/build.gradle.kts` and migrate async `ExecutorService` / `Handler` tasks to Kotlin Coroutines.
