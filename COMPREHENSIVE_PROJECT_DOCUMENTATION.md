# Brahmastra Launcher - Comprehensive Project Documentation

**Last Updated:** January 24, 2025  
**Version:** 2.0

---

## Table of Contents
1. [Project Overview](#project-overview)
2. [Latest Updates - Stability Fixes](#latest-updates)
3. [Core Features](#core-features)
4. [Technical Architecture](#technical-architecture)
5. [All Applied Fixes Summary](#all-applied-fixes-summary)
6. [Setup Instructions](#setup-instructions)
7. [Testing Guide](#testing-guide)
8. [Troubleshooting](#troubleshooting)

---

## Project Overview

Brahmastra Launcher is a custom Android home screen app designed for enhanced device security and control. It functions as a kiosk-style launcher that enforces security policies such as network restrictions and mandatory user authentication.

### Key Objectives
- Secure, locked-down Android launcher
- Mandatory authentication on device unlock
- Network control (Wi-Fi/Bluetooth management)
- Restricted app access
- Enterprise-grade device management

---

## Latest Updates - Stability Fixes

### Database Configuration (January 24, 2025)
**Fixed database file names to match actual files:**
- `Su.db` - Main Su database
- `AeroPara.db` - AeroPara database
- `wireharness.db` - Wire harness database
- `manufacturing.db` - Manufacturing database
- `PoDocumentview.db` - PO Document view database

**Easy Database Management:**
To add new database files, simply update `POSSIBLE_DB_NAMES` array in:
- `AppConfig.java` (lines 59-65)
- `LoginActivity.java` (lines 86-92)

### Comprehensive Error Handling

#### 1. SQLite Operations
- ✅ Null checks for all inputs
- ✅ File existence and readability validation
- ✅ Empty file detection
- ✅ Proper cursor cleanup in finally blocks
- ✅ Specific exception handling for SQLite errors
- ✅ Safe column reading with individual try-catch blocks

#### 2. Permission Handling
- ✅ Wrapped all permission operations in try-catch
- ✅ Fallback mechanisms for failed permission requests
- ✅ "Don't ask again" scenario handling
- ✅ Enhanced logging for debugging
- ✅ User-friendly error messages

#### 3. File Import Operations
- ✅ Null checks for directories
- ✅ Source file validation before copying
- ✅ Proper stream cleanup
- ✅ Flush operations for data integrity
- ✅ Specific error messages for failure scenarios

#### 4. Memory Leak Prevention
- ✅ Handler callback cleanup in onDestroy
- ✅ ExecutorService force shutdown
- ✅ UI reference clearing
- ✅ Each cleanup wrapped in try-catch
- ✅ Guaranteed super.onDestroy() execution

#### 5. Animation Safety
- ✅ Activity state checks before animations
- ✅ Null checks for all views
- ✅ Graceful degradation on failure
- ✅ Animation loading wrapped in try-catch

---

## Core Features

### Authentication & Security
- **Mandatory Login:** Device unlock triggers login screen
- **Role-Based Access:** User (14427/14427) and Admin (14428/14428)
- **Session Management:** Auto-logout after inactivity
- **Secure Database Access:** SQLite with proper error handling

### Network Control
- **Wi-Fi Management:** Automatic disable or user prompt
- **Bluetooth Control:** Automatic disable or user prompt
- **Foreground Service:** Continuous monitoring with self-healing
- **Android 13+ Compatible:** Uses Settings Panel on modern Android

### App Management
- **Restricted App Drawer:** Only authorized apps visible
- **Package Whitelisting:** Configurable allowed packages
- **Custom App Labels:** Display name customization (e.g., FighterChecks as "Anudarshan")
- **Robust Launching:** Multiple fallback mechanisms

### UI/UX
- **Modern Material Design:** Consistent theming
- **Immersive Fullscreen:** Edge-to-edge display
- **Smooth Animations:** Fade, slide, scale effects
- **Responsive Layouts:** Tablet support
- **Glassmorphism Effects:** Modern visual design

---

## Technical Architecture

### Activities
1. **LoginActivity** - Authentication screen
2. **ModernLauncherActivity** - Main app drawer
3. **AppDrawerActivity** - Legacy app drawer
4. **AdminDashboardActivity** - Admin control panel
5. **TrampolineActivity** - Launch coordination

### Services
1. **NetworkMonitorService** - Foreground service for Wi-Fi/Bluetooth monitoring
2. **KioskPersistenceService** - Ensures kiosk mode persistence
3. **OverlayService** - UI overlay management

### Receivers
1. **UnlockReceiver** - Detects device unlock (ACTION_USER_PRESENT)
2. **BootReceiver** - Handles device boot
3. **NetworkChangeReceiver** - Monitors network state changes
4. **PackageChangeReceiver** - Detects app installs/uninstalls
5. **BrahmastraDeviceAdminReceiver** - Device admin events

### Utilities
1. **SessionManager** - Manages user sessions and timeouts
2. **StatusBarController** - Controls status bar visibility
3. **AppInitializer** - Application initialization
4. **PermissionManager** - Centralized permission handling
5. **ThemeManager** - Theme and styling management
6. **WallpaperManager** - Wallpaper handling

---

## All Applied Fixes Summary

### Critical Stability Fixes (Latest)
✅ **Database File Names** - Corrected to match actual files  
✅ **NULL Pointer Prevention** - Comprehensive null checks throughout  
✅ **SQLite Error Handling** - Proper exception handling and resource cleanup  
✅ **Permission Robustness** - Graceful handling of permission failures  
✅ **Memory Leak Prevention** - Proper cleanup in lifecycle methods  
✅ **File Import Safety** - Validated file operations with error handling  
✅ **Animation Safety** - Activity state checks before animations  

### Previous Fixes Applied

#### Session Management
✅ 4-hour auto-logout implementation  
✅ Session timeout tracking  
✅ Proper session cleanup on logout  
✅ Session restoration on app restart  

#### Status Bar Control
✅ Immersive fullscreen mode  
✅ Android 11+ edge-to-edge support  
✅ Proper status bar hiding  
✅ Window insets controller implementation  

#### Network Monitoring
✅ Android 13+ foreground service compatibility  
✅ Proper service type declarations  
✅ Self-healing service mechanism  
✅ Settings Panel integration for user prompts  
✅ BroadcastReceiver for instant state detection  

#### Permission System
✅ Flexible permission handling  
✅ App works without all permissions  
✅ No forced permission requests  
✅ Android 12+ Bluetooth permissions  
✅ Android 13+ notification permissions  

#### App Drawer
✅ Package whitelist system  
✅ Custom app labeling  
✅ Robust app detection  
✅ Multiple launch fallbacks  
✅ Placeholder handling for uninstalled apps  

#### Device Admin
✅ DeviceAdminReceiver implementation  
✅ Policy enforcement  
✅ Admin privilege management  
✅ Default launcher control  

#### UI/UX Improvements
✅ Material Design 3 components  
✅ Glassmorphism effects  
✅ Smooth animations  
✅ Responsive layouts  
✅ Dark theme support  
✅ Gesture-based interactions  

#### Crash Fixes
✅ ActivityResultLauncher implementation  
✅ Manifest permission declarations  
✅ Resource availability checks  
✅ Notification icon fallbacks  
✅ Drawable resource fixes  
✅ Layout inflation error handling  
✅ Window surface management  

#### Code Quality
✅ Removed duplicate code  
✅ Centralized configuration (AppConfig)  
✅ Consistent naming conventions  
✅ Improved code organization  
✅ Enhanced logging  
✅ Better error messages  

---

## Setup Instructions

### Prerequisites
- Android Studio Arctic Fox or later
- Android SDK 29+ (Android 10+)
- Minimum 2GB RAM
- Java 8 or higher

### Installation Steps

1. **Clone and Build**
   ```bash
   git clone <repository-url>
   cd Brahmastra
   ./gradlew clean build
   ```

2. **Install APK**
   - Connect Android device via ADB
   - Enable Developer Options and USB Debugging
   - Run: `adb install app/build/outputs/apk/debug/app-debug.apk`

3. **Initial Setup**
   - Launch app
   - Grant permissions (optional - app works without them)
   - Set as default launcher (optional)
   - Enable Device Administrator (optional)

4. **Database Setup**
   - Place database files in `/storage/emulated/0/Download/App/`
   - Supported files: Su.db, AeroPara.db, wireharness.db, manufacturing.db, PoDocumentview.db
   - Use import function in login screen if needed

### Default Credentials
- **User:** 14427 / 14427
- **Admin:** 14428 / 14428

---

## Testing Guide

### Critical Test Scenarios

#### 1. Database Access
- [ ] Test with all 5 database file names
- [ ] Test with missing database files
- [ ] Test with corrupted database files
- [ ] Test with permission denied scenarios
- [ ] Test database import functionality

#### 2. Authentication
- [ ] Test user login with valid credentials
- [ ] Test admin login with valid credentials
- [ ] Test invalid credentials
- [ ] Test session timeout after 4 hours
- [ ] Test logout functionality

#### 3. Permissions
- [ ] Test permission grant scenario
- [ ] Test permission deny scenario
- [ ] Test "Don't ask again" scenario
- [ ] Test on Android 11+ (MANAGE_EXTERNAL_STORAGE)
- [ ] Test on Android 12+ (Bluetooth permissions)
- [ ] Test on Android 13+ (Notification permissions)

#### 4. Network Control
- [ ] Test Wi-Fi disable functionality
- [ ] Test Bluetooth disable functionality
- [ ] Test Settings Panel prompts on Android 10+
- [ ] Test foreground service stability
- [ ] Test service self-healing

#### 5. App Management
- [ ] Test app drawer with all whitelisted apps
- [ ] Test app launching
- [ ] Test handling of uninstalled apps
- [ ] Test custom app labels
- [ ] Test app detection after install/uninstall

#### 6. Lifecycle
- [ ] Test rapid activity transitions
- [ ] Test back button behavior
- [ ] Test home button behavior
- [ ] Test app backgrounding/foregrounding
- [ ] Test device unlock behavior
- [ ] Test device reboot behavior

#### 7. Memory & Performance
- [ ] Test for memory leaks (Android Profiler)
- [ ] Test long-running sessions (8+ hours)
- [ ] Test low memory scenarios
- [ ] Test battery consumption

### Logging & Debugging
```bash
# Monitor all logs
adb logcat | findstr /i "brahmastra"

# Monitor login activity
adb logcat | findstr "LoginActivity"

# Monitor network service
adb logcat | findstr "NetworkMonitorService"

# Monitor errors only
adb logcat *:E | findstr "brahmastra"
```

---

## Troubleshooting

### Common Issues & Solutions

#### App Crashes on Startup
**Solution:**
1. Check logcat for specific error
2. Ensure all required resources exist
3. Verify AndroidManifest.xml is valid
4. Clean and rebuild project

#### Database Not Found
**Solution:**
1. Check file location: `/storage/emulated/0/Download/App/`
2. Verify file names match exactly (case-sensitive)
3. Check file permissions (must be readable)
4. Use database import function in login screen

#### Login Fails
**Solution:**
1. Verify credentials: 14427/14427 (user) or 14428/14428 (admin)
2. Check database table exists (looms_user, irs_employees, or login_user)
3. Check database columns: PBNumber, Password, Role, EmpName
4. Review logcat for specific error

#### Network Control Not Working
**Solution:**
1. On Android 10+, manual user action required via Settings Panel
2. Check NetworkMonitorService is running: `adb shell dumpsys activity services`
3. Verify permissions granted for network state access
4. Check foreground service notification is visible

#### Permissions Denied
**Solution:**
1. App will work without permissions (flexible design)
2. For full functionality, grant permissions in Settings
3. For Android 11+, use "All files access" in Settings
4. Restart app after granting permissions

#### Memory Leaks
**Solution:**
1. Leaks should be prevented by latest fixes
2. Check for proper cleanup in onDestroy
3. Use Android Profiler to identify leaks
4. Verify Handler callbacks are removed

#### Service Crashes
**Solution:**
1. Check foreground service type in AndroidManifest
2. Verify notification is properly created
3. Check for resource availability issues
4. Review service self-healing logs

---

## Development Notes

### Adding New Database Files
1. Add database name to `POSSIBLE_DB_NAMES` in `AppConfig.java`
2. Add same name to `POSSIBLE_DB_NAMES` in `LoginActivity.java`
3. Add descriptive comment
4. Rebuild project

### Adding New Whitelisted Apps
1. Add package name to `ALLOWED_PACKAGES` in `AppConfig.java`
2. Optionally add custom label in adapter
3. Test app detection and launching

### Modifying Permissions
1. Update `AndroidManifest.xml`
2. Update `PermissionManager.java`
3. Handle runtime permission requests
4. Test on multiple Android versions

### Code Style Guidelines
- Use try-catch for all risky operations
- Always null-check before dereferencing
- Close resources in finally blocks
- Log errors with appropriate tags
- Add comments for complex logic

---

## Version History

### v2.0 (January 24, 2025)
- ✅ Fixed database file names
- ✅ Comprehensive error handling
- ✅ Memory leak prevention
- ✅ Enhanced stability

### v1.38 (December 2024)
- ✅ Robust app launching
- ✅ Window management fixes
- ✅ Lifecycle improvements

### v1.37 (December 2024)
- ✅ Custom app labeling
- ✅ Package whitelist system

### v1.0 - v1.36
- See Progress.md for detailed version history

---

## Contact & Support

For issues, questions, or contributions:
- Review logcat output
- Check this documentation
- Refer to individual fix MD files for specific issue details

---

## License

[Add your license information here]

---

**Document Status:** ✅ Consolidated and Up-to-Date  
**Next Review Date:** February 2025
