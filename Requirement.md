only show this app com.fighterchecks

### **Brahmastra Launcher: Detailed Requirements**

---

#### **1. Core Functionality Overview**
- **Primary Goal**: A custom Android launcher that enforces strict access control, device management, and network restrictions.
- **Key Features**:
  - Mandatory login on device unlock.
  - Role-based access (Normal User vs. Admin).
  - Automatic disabling of Wi-Fi and Bluetooth.
  - Restricted app drawer (only Brahmastra visible).

---

#### **2. Detailed Requirements**

---

##### **A. Authentication Workflow**
1. **Device Unlock Detection**:
   - **Mechanism**: Register a `BroadcastReceiver` to listen for `ACTION_USER_PRESENT` (triggered when the device is unlocked).
   - **Action**: Launch the `LoginActivity` immediately after unlocking, overriding the default launcher behavior.

2. **Login Screen**:
   - **Two Login Options**:
     - **Normal User Login**: Navigate to the restricted app drawer.
     - **Admin Login**: Unlock additional privileges (e.g., default launcher settings).
   - **Authentication**:
     - Local credential storage (e.g., SQLite, SharedPreferences) or integrate a secure authentication service.
     - Use Android Keystore to encrypt sensitive data (e.g., passwords).

3. **Role-Based Navigation**:
   - **Normal User**: Redirect to `AppDrawerActivity` (only Brahmastra visible).
   - **Admin User**: Redirect to `AdminDashboardActivity` with device control options.

---

##### **B. App Drawer Restrictions**
1. **Filtering Installed Apps**:
   - Query the `PackageManager` to list all installed apps.
   - Apply a filter to display **only Brahmastra** (e.g., match apps by package name or allowlist specific apps).

2. **UI Implementation**:
   - Use a `RecyclerView` to display filtered apps.
   - Block access to system settings (e.g., disable app info menus).

---

##### **C. Admin Privileges**
1. **Device Administrator Permissions**:
   - Implement a `DeviceAdminReceiver` to enable device policy control.
   - Request the user to activate Brahmastra as a **device administrator** (required for critical actions like changing the default launcher).

2. **Default Launcher Control**:
   - Use `DevicePolicyManager.setApplicationHidden()` to hide other launchers.
   - Programmatically set Brahmastra as the default launcher via `Intent.ACTION_SET_HOME_ACTIVITY` (requires device owner privileges, typically configured via ADB for testing).

3. **Admin Dashboard**:
   - Options to toggle Wi-Fi/Bluetooth policies, reset credentials, or whitelist apps.

---

##### **D. Wi-Fi/Bluetooth Enforcement**
1. **Background Monitoring**:
   - Create a `ForegroundService` to continuously check Wi-Fi/Bluetooth status.
   - Use `WifiManager` and `BluetoothAdapter` to detect enabled states.
   - **Immediate Action**: Disable automatically if enabled:
     - Wi-Fi: `wifiManager.setWifiEnabled(false)`.
     - Bluetooth: `bluetoothAdapter.disable()`.

2. **Permissions**:
   - Declare `CHANGE_WIFI_STATE`, `CHANGE_BLUETOOTH_STATE`, and `BLUETOOTH_ADMIN` in the manifest.
   - Handle runtime permissions for Bluetooth on Android 12+.

3. **Device Policy Integration**:
   - For enterprise-level control, use `DevicePolicyManager` APIs like `setWifiDisabled()` (requires device owner role).

---

##### **E. Security & Permissions**
1. **Mandatory Permissions**:
   - `android.permission.BIND_DEVICE_ADMIN` (for device policies).
   - `android.permission.RECEIVE_BOOT_COMPLETED` (restart service on reboot).
   - `android.permission.ACCESS_NETWORK_STATE` (monitor network status).

2. **Secure Storage**:
   - Store credentials using `EncryptedSharedPreferences` or the Android Keystore.

---

##### **F. System Integration**
1. **Default Launcher Setup**:
   - Declare the home screen intent filter in the manifest:
     ```xml
     <intent-filter>
         <action android:name="android.intent.action.MAIN" />
         <category android:name="android.intent.category.HOME" />
         <category android:name="android.intent.category.DEFAULT" />
     </intent-filter>
     ```
   - Override `onKeyDown()` to block the home button unless unlocked.

2. **Foreground Service**:
   - Show a persistent notification to avoid termination by the OS.
   - Monitor device unlock and network states in real time.

---

#### **3. Non-Functional Requirements**
1. **Compatibility**: Target Android 8.0+ (API 26+).
2. **Performance**: Optimize background service to minimize battery drain.
3. **Security**: Prevent unauthorized exit (e.g., disable recent apps menu).
4. **Testing**: Validate on rooted devices or via ADB for device owner workflows.

---

#### **4. Challenges & Considerations**
- **Wi-Fi/Bluetooth Restrictions**: Modern Android versions limit programmatic control. Workarounds:
  - Use `Settings.Panel` to prompt users to disable manually.
  - Target older Android versions or use system-level privileges.
- **Default Launcher**: Users must manually set Brahmastra as the default launcher unless the app has device owner status.
- **Enterprise Use Case**: Suitable for kiosk mode or corporate devices managed via MDM (Mobile Device Management).

---

#### **5. Architecture Components**
1. **Activities**:
   - `LoginActivity`
   - `AppDrawerActivity`
   - `AdminDashboardActivity`
2. **Services**:
   - `NetworkMonitorService` (foreground service).
3. **Receivers**:
   - `UnlockReceiver` (for `ACTION_USER_PRESENT`).
   - `BrahmastraDeviceAdminReceiver` (for device policies).
4. **Manifest Declarations**: Device admin metadata, permissions, and intent filters.

---

This design ensures Brahmastra operates as a locked-down launcher with enterprise-grade device control. Let me know if you need further refinement!