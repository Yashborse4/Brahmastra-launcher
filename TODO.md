# Known Issues & Engineering TODO

This document tracks verified technical debt, security issues, and upcoming improvements across the **Brahmastra Launcher** codebase (currently 78 main Java files).

---

## 1. Critical / Security & Correctness Issues

- [ ] **Remove Temporary Hardcoded Auth Bypasses** (`LoginActivity.java`, `BaseKioskActivity.java`):
  - `LoginActivity.authenticateLocalCredentials()` (line 803) and `BaseKioskActivity.java:368-373` still contain temporary `14428` fallback/testing bypass logic. Restore strict `SecureCredentialManager.verifyAdminPassword()` for admin and SQLite lookup for users, and enforce first-time admin password setup without hardcoded values.
- [ ] **Remove Root Shell Execution (`su -c`) Path** (`LoginActivity.java:1275,1333`):
  - `directCopyDatabaseWithRoot()` builds an unquoted shell command and executes `Runtime.getRuntime().exec(new String[]{"su", "-c", copyCommand})`. Remove the `su` path and use `FileInputStream`/`FileOutputStream` or Storage Access Framework (`ACTION_OPEN_DOCUMENT`).
- [ ] **Add User-Credential Hashing / Encryption for SQLite Databases**:
  - Local SQLite databases (`Su.db`, `AeroPara.db`, `wireharness.db`, `manufacturing.db`, `PoDocumentview.db`) are queried directly by `LoginActivity`; enforce salted password hashing or encrypted database support (`SQLCipher`).
- [x] **Remove Plaintext `AppConfig.ADMIN_PASSWORD` Constant**:
  - Removed from `AppConfig.java` (only `ADMIN_USERNAME = "14428"` remains at line 129).
- [x] **Centralize OEM Settings Package Checks (`AppConfig.isSettingsPackage()`)**:
  - Added `AppConfig.isSettingsPackage()` (line 180) and reused it across kiosk guardrails (`BaseKioskActivity`, `LockScreenProtectorService`, `KioskPersistenceService`).
- [x] **Harden `MdmPolicySyncManager` and `SilentUpdateManager`**:
  - Tightened remote policy sync and silent APK update handling.
- [x] **Guard Direct Boot Storage Access**:
  - Updated `BootInitializer` / `BootReceiver` handling for Direct Boot safety.
- [x] **Admin Password Change UI**:
  - Added **Change Admin Password** dialog in `AdminDashboardActivity` backed by `SecureCredentialManager.setAdminPassword(...)`.
- [x] **Remove Unused `DummyAccessibilityService`**:
  - Removed `DummyAccessibilityService.java`, `res/xml/dummy_accessibility.xml`, and its manifest declaration.

---

## 2. Code Structure & Cleanup Issues

- [x] **Consolidate Legacy Launcher Stack & Dead Code**:
  - Removed legacy `HomeScreenActivity`, `AppDrawerActivity`, `AppListActivity`, `ThemeManager`, `HomeScreenGridManager`, `gesture/*`, and orphaned `.kt` files (`ItemGlowEffect.kt`, `AppInitializer.kt`). `ModernLauncherActivity` is now the single launcher.
- [x] **Move Custom Wallpaper Decoding Off the UI Thread**:
  - `WallpaperManager.loadCustomWallpaperBitmapOffThread()` decodes and crops bitmaps off the main thread.
- [x] **Consolidate `docs/` Specs into `docs/DESIGN_NOTES.md`**:
  - Replaced five verbose research/spec markdown files (~135 KB) with a single concise `docs/DESIGN_NOTES.md`.
- [x] **Strip Commented-Out Blocks & Loose Root Scratch Files**:
  - Cleaned `NetworkMonitorService.java` and removed loose backup files from the project root.
- [ ] **Split Remaining Monolithic Classes**:
  - `ModernLauncherActivity.java` (2,396 lines) — extract drawer, widget host, and animation helpers.
  - `LoginActivity.java` (2,170 lines) — extract SQLite auth repository into a dedicated `AuthRepository`.
  - `receivers/BrahmastraDeviceAdminReceiver.java` (1,121 lines) — separate OEM-specific policy helpers.
  - `WallpaperStyleActivity.java` (1,039 lines) — extract section adapters/controllers.
  - `AdminDashboardActivity.java` (930 lines) — split policy toggle binding and dialog helpers.
  - `utils/AdvancedAnimationUtils.java` (903 lines) — prune unused animations.
  - `MainActivity.java` (728 lines) — continue streamlining permission onboarding.

---

## 3. Build, Testing & Quality Tooling

- [x] **Narrow `app/proguard-rules.pro`**:
  - Trimmed ProGuard/R8 keep rules down to 43 lines.
- [x] **Convert Launcher Logo to Vector XML (`ic_launcher_logo.xml`)**:
  - Replaced raster logo with pure `<vector>` XML drawable.
- [x] **Add JVM Unit Tests**:
  - `BrahmastraUnitTest.java` (6 tests: `AppInfoDiffCallback`, `AppConfig`, `SecureCredentialManager`, 12-hour clock formats, `SystemControlManager`) and `MonetColorEngineTest.java` (6 tests: WCAG contrast, monochrome, hue separation, hex, cache keys).
- [ ] **Clean Up Remaining Lint Warnings & Unused Resources**:
  - Resolve remaining warnings in `app/lint-baseline.xml` (including `UnusedResources`, `HardcodedText`, `InlinedApi`, `UnspecifiedRegisterReceiverFlag`, and `ProtectedPermissions`), remove duplicate `abortOnError` in `app/build.gradle.kts`, and re-enable `checkReleaseBuilds = true`.
- [ ] **Configure Release Signing (`app/build.gradle.kts`)**:
  - Add a `signingConfigs.release` block sourced from environment variables or a gitignored `keystore.properties` file.
- [ ] **Expand Automated Test Coverage**:
  - Replace template `ExampleUnitTest.java` / `ExampleInstrumentedTest.java`, add JVM tests for `SecurityAuditLogger`, `MdmPolicySyncManager`, `LockScreenProtectorService` matchers, and `AuthRepository`, and add Espresso UI tests for Login, Home, and Admin Dashboard.
- [ ] **Evaluate AGP / `targetSdk` Upgrade & Unused Lottie Dependency**:
  - Consider bumping `agp` patch (`8.13.0` → `8.13.2`), testing `targetSdk = 36`, and removing `lottie` (`LottieAnimationUtils.java`) if no longer used after `AppDrawerActivity` removal.

---

## 4. Planned Feature Enhancements

- [x] **Material 3 / Monet Dynamic Color & Wallpaper Hub**: Implemented `MonetColorScheme`, `MonetColorExtractor`, `DynamicColorApplier`, `ThemeHelper`, `WallpaperStyleActivity`, and 5 built-in widgets.
- [x] **Audit Logging**: Implemented `SecurityAuditLogger` (`security_audit.log`) with Admin viewer.
- [x] **Remote MDM Policy Sync**: Implemented `MdmPolicySyncManager` supporting Managed Configurations and HTTPS JSON policy sync.
- [ ] **Hardened SQLite / Offline Auth Provisioning**: Migrate employee credential verification to salted hashes and/or encrypted DB storage.
