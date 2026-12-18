# Known Issues & Engineering TODO

This document tracks verified technical debt, structural issues, and upcoming improvements across the **Brahmastra Launcher** codebase.

---

## 1. Critical / Security & Correctness Issues

- [x] **Admin Password Change UI**: Added **Change Admin Password** dialog in `AdminDashboardActivity` backed by `SecureCredentialManager.setAdminPassword(...)` (verifying current password first).
- [ ] **Remove Plaintext Fallback Seed in `AppConfig.java`**:
  - `AppConfig.ADMIN_PASSWORD` is still used to seed `SecureCredentialManager` on first launch; provision initial credentials via MDM/onboarding in production.
- [ ] **Add User-Credential Hashing / Encryption for SQLite Databases**:
  - Local SQLite databases (`Su.db`, `AeroPara.db`, `wireharness.db`, `manufacturing.db`, `PoDocumentview.db`) are queried directly by `LoginActivity`; add salted password hashing or encrypted database support (`SQLCipher`).
- [x] **Remove Unused `DummyAccessibilityService`**:
  - Removed `DummyAccessibilityService.java`, `res/xml/dummy_accessibility.xml`, and its manifest declaration; `LockScreenProtectorService` is the active `AccessibilityService`.

---

## 2. Code Structure & Cleanup Issues

- [x] **Remove Loose Scratch/Backup Files in Project Root**:
  - Removed unused root-level files (`BluetoothController.java`, `AndroidManifest*.xml`, `activity_main.xml`, `strings.xml`, `build.gradle`, `drawable/`, and legacy `.md` duplicates).
- [ ] **Split Monolithic Activities & Services**:
  - Several core classes exceed 1,000 lines and mix UI, database, permission, and animation logic:
    - `LoginActivity.java` (2,174 lines) — extract SQLite repository into a dedicated `AuthRepository`.
    - `ModernLauncherActivity.java` (1,967 lines) — extract wallpaper, gesture, and telemetry helpers.
    - `MainActivity.java` (1,813 lines) — streamline permission onboarding.
    - `BrahmastraDeviceAdminReceiver.java` (1,027 lines) — separate OEM-specific policy helpers.
- [ ] **Retire Overlapping Legacy Launcher Activities**:
  - Consolidate or remove `HomeScreenActivity.java` (1,690 lines, including unimplemented `TODO`s at lines 266 and 1019), `AppDrawerActivity.java` (902 lines), and `AppListActivity.java` in favor of `ModernLauncherActivity`.
- [x] **Strip Commented-Out Blocks in `NetworkMonitorService.java`**:
  - Removed legacy commented-out blocks in `NetworkMonitorService.java`.

---

## 3. Build, Testing & Quality Tooling

- [ ] **Re-enable Strict Lint Checks (`app/build.gradle.kts`)**:
  - `lint` currently sets `abortOnError = false`, `checkReleaseBuilds = false`, and disables `MissingPermission`, `ObsoleteSdkInt`, `Deprecated`, and `MissingSuperCall`. Resolve baseline warnings and re-enable release lint checks.
- [x] **Add Unit Tests (`BrahmastraUnitTest.java`)**:
  - Added JUnit tests for `AppInfoDiffCallback` and `AppConfig` invariants. (Espresso UI tests remain future work.)
- [x] **Convert Launcher Logo to Vector XML (`ic_launcher_logo.xml`)**:
  - Replaced raster `ic_launcher_logo.png` with a pure `<vector>` XML drawable (`res/drawable/ic_launcher_logo.xml`).
- [x] **Remove Unused `WALLPAPER_REFRESH_INTERVAL_MS` Constant**:
  - Removed unused `AppConfig.WALLPAPER_REFRESH_INTERVAL_MS`.

---

## 4. Planned Feature Enhancements

- [x] **Admin Password Change UI**: Added **Change Admin Password** dialog in `AdminDashboardActivity` via `SecureCredentialManager.setAdminPassword(...)`.
- [x] **Audit Logging**: Implemented `SecurityAuditLogger` (`security_audit.log`) recording login/settings/power-menu/QS/tamper events with an Admin **View Security Audit Log** viewer.
- [x] **Remote MDM Policy Sync**: Implemented `MdmPolicySyncManager` supporting Android Managed Configurations (`RestrictionsManager`) and HTTPS JSON policy sync.
- [ ] **Kotlin + Coroutines Migration**: Re-enable `kotlin-android` in `app/build.gradle.kts` and migrate async `ExecutorService` / `Handler` tasks to Kotlin Coroutines.
