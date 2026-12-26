package com.example.brahmastra.managers;

import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Manages silent APK updates for device-owner apps
 * Provides silent installation without user interaction
 */
public class SilentUpdateManager {
    
    private static final String TAG = "SilentUpdateManager";
    private static final String INSTALL_ACTION = "com.example.brahmastra.INSTALL_APK";
    private static final long MAX_APK_BYTES = 250L * 1024L * 1024L; // 250 MB safety cap
    
    private final Context context;
    private final PackageInstaller packageInstaller;
    private final DevicePolicyManager devicePolicyManager;
    
    public interface UpdateCallback {
        void onUpdateStarted();
        void onUpdateProgress(int progress);
        void onUpdateSuccess();
        void onUpdateFailed(String error);
        void onDeviceOwnerRequired();
    }
    
    public SilentUpdateManager(Context context) {
        this.context = context.getApplicationContext();
        this.packageInstaller = context.getPackageManager().getPackageInstaller();
        this.devicePolicyManager = BrahmastraDeviceAdminReceiver.getDevicePolicyManager(context);
    }
    
    /**
     * Install APK silently (device-owner only) after validating path, package name,
     * and signing certificate compatibility.
     */
    public void installApkSilently(String apkFilePath, UpdateCallback callback) {
        installApkSilently(apkFilePath, null, callback);
    }

    /**
     * Install APK silently (device-owner only) with optional expected SHA-256 verification.
     */
    public void installApkSilently(String apkFilePath, String expectedSha256, UpdateCallback callback) {
        if (!isDeviceOwner()) {
            Log.w(TAG, "Silent APK installation requires device owner privileges");
            if (callback != null) {
                callback.onDeviceOwnerRequired();
            }
            return;
        }

        if (apkFilePath == null || apkFilePath.trim().isEmpty()) {
            if (callback != null) callback.onUpdateFailed("APK path is empty");
            return;
        }

        PackageInstaller.Session session = null;
        boolean committed = false;
        try {
            File apkFile = new File(apkFilePath).getCanonicalFile();
            if (!apkFile.exists() || !apkFile.isFile()) {
                if (callback != null) callback.onUpdateFailed("APK file does not exist");
                return;
            }
            if (!isAllowedApkDirectory(apkFile)) {
                Log.w(TAG, "Blocked APK install outside app-private storage: " + apkFile.getPath());
                if (callback != null) callback.onUpdateFailed("APK must reside in app-private storage");
                return;
            }
            long fileLength = apkFile.length();
            if (fileLength <= 0 || fileLength > MAX_APK_BYTES) {
                if (callback != null) callback.onUpdateFailed("Invalid APK file size");
                return;
            }
            if (expectedSha256 != null && !expectedSha256.trim().isEmpty()
                    && !verifyFileSha256(apkFile, expectedSha256)) {
                Log.w(TAG, "APK SHA-256 verification failed");
                if (callback != null) callback.onUpdateFailed("APK checksum verification failed");
                return;
            }
            if (!verifyApkPackageAndSignature(apkFile.getAbsolutePath())) {
                if (callback != null) callback.onUpdateFailed("APK package or signature verification failed");
                return;
            }

            if (callback != null) {
                callback.onUpdateStarted();
            }

            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                    PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
                Log.d(TAG, "Set USER_ACTION_NOT_REQUIRED for silent installation (API 31+)");
            }

            int sessionId = packageInstaller.createSession(params);
            session = packageInstaller.openSession(sessionId);
            Log.d(TAG, "Created installation session: " + sessionId);

            try (InputStream inputStream = new FileInputStream(apkFile);
                 OutputStream outputStream = session.openWrite("package", 0, fileLength)) {

                byte[] buffer = new byte[8192];
                int bytesRead;
                long totalBytes = 0;

                while ((bytesRead = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, bytesRead);
                    totalBytes += bytesRead;
                    if (callback != null) {
                        int progress = (int) ((totalBytes * 100) / fileLength);
                        callback.onUpdateProgress(Math.min(progress, 90));
                    }
                }
                session.fsync(outputStream);
                Log.d(TAG, "APK data streamed successfully: " + totalBytes + " bytes");
            } catch (IOException e) {
                Log.e(TAG, "Error streaming APK data", e);
                if (callback != null) {
                    callback.onUpdateFailed("Failed to read APK file: " + e.getMessage());
                }
                return;
            }

            Intent installIntent = new Intent(INSTALL_ACTION);
            installIntent.setPackage(context.getPackageName());

            IntentSender statusReceiver = android.app.PendingIntent.getBroadcast(
                    context, sessionId, installIntent,
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT |
                    android.app.PendingIntent.FLAG_MUTABLE).getIntentSender();

            session.commit(statusReceiver);
            committed = true;
            Log.i(TAG, "Installation session committed for silent update");

        } catch (Exception e) {
            Log.e(TAG, "Silent APK installation failed", e);
            if (callback != null) {
                callback.onUpdateFailed("Installation failed: " + e.getMessage());
            }
        } finally {
            if (session != null) {
                if (!committed) {
                    try {
                        session.abandon();
                    } catch (Exception ignored) {
                    }
                }
                try {
                    session.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    /**
     * Install APK from URI (content:// or file://) by staging into app-private cache,
     * verifying checksum/signature, and delegating to {@link #installApkSilently}.
     */
    public void installApkFromUri(Uri apkUri, UpdateCallback callback) {
        installApkFromUri(apkUri, null, callback);
    }

    /**
     * Install APK from URI with optional expected SHA-256 verification.
     */
    public void installApkFromUri(Uri apkUri, String expectedSha256, UpdateCallback callback) {
        if (!isDeviceOwner()) {
            Log.w(TAG, "Silent APK installation requires device owner privileges");
            if (callback != null) {
                callback.onDeviceOwnerRequired();
            }
            return;
        }
        if (apkUri == null) {
            if (callback != null) callback.onUpdateFailed("APK URI is null");
            return;
        }

        File stagedApk = new File(context.getCacheDir(), "staged_update_" + System.currentTimeMillis() + ".apk");
        try (InputStream inputStream = context.getContentResolver().openInputStream(apkUri);
             OutputStream outputStream = new java.io.FileOutputStream(stagedApk)) {
            if (inputStream == null) {
                if (callback != null) callback.onUpdateFailed("Cannot open APK URI");
                return;
            }
            byte[] buffer = new byte[8192];
            int bytesRead;
            long totalBytes = 0;
            while ((bytesRead = inputStream.read(buffer)) != -1) {
                totalBytes += bytesRead;
                if (totalBytes > MAX_APK_BYTES) {
                    if (callback != null) callback.onUpdateFailed("APK exceeds maximum allowed size");
                    return;
                }
                outputStream.write(buffer, 0, bytesRead);
            }
            installApkSilently(stagedApk.getAbsolutePath(), expectedSha256, callback);
        } catch (Exception e) {
            Log.e(TAG, "Silent APK installation from URI failed", e);
            if (callback != null) {
                callback.onUpdateFailed("Installation failed: " + e.getMessage());
            }
        } finally {
            if (stagedApk.exists()) {
                //noinspection ResultOfMethodCallIgnored
                stagedApk.delete();
            }
        }
    }

    private boolean isAllowedApkDirectory(File canonicalApk) throws IOException {
        File[] allowedRoots = {
                context.getFilesDir(),
                context.getCacheDir(),
                context.getExternalFilesDir(null)
        };
        String apkPath = canonicalApk.getPath();
        for (File root : allowedRoots) {
            if (root != null) {
                String rootPath = root.getCanonicalPath() + File.separator;
                if (apkPath.startsWith(rootPath)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean verifyFileSha256(File file, String expectedHex) {
        try (InputStream in = new FileInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                md.update(buffer, 0, read);
            }
            byte[] digest = md.digest();
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format(Locale.ROOT, "%02x", b));
            }
            return MessageDigest.isEqual(
                    sb.toString().getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                    expectedHex.trim().toLowerCase(Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        } catch (Exception e) {
            Log.w(TAG, "SHA-256 computation failed", e);
            return false;
        }
    }

    private boolean verifyApkPackageAndSignature(String apkPath) {
        try {
            PackageManager pm = context.getPackageManager();
            int flags = PackageManager.GET_SIGNING_CERTIFICATES;
            PackageInfo archiveInfo = pm.getPackageArchiveInfo(apkPath, flags);
            if (archiveInfo == null || archiveInfo.packageName == null) {
                Log.w(TAG, "Unable to parse APK archive metadata");
                return false;
            }
            // If updating an already-installed package, require matching signing certificate
            PackageInfo installedInfo;
            try {
                installedInfo = pm.getPackageInfo(archiveInfo.packageName, flags);
            } catch (PackageManager.NameNotFoundException e) {
                // New package install: require at least one valid signing certificate
                return archiveInfo.signingInfo != null
                        && archiveInfo.signingInfo.getApkContentsSigners() != null
                        && archiveInfo.signingInfo.getApkContentsSigners().length > 0;
            }
            if (archiveInfo.signingInfo == null || installedInfo.signingInfo == null) {
                return false;
            }
            Signature[] archiveSigs = archiveInfo.signingInfo.getApkContentsSigners();
            Signature[] installedSigs = installedInfo.signingInfo.getApkContentsSigners();
            if (archiveSigs == null || installedSigs == null || archiveSigs.length == 0) {
                return false;
            }
            for (Signature installedSig : installedSigs) {
                for (Signature archiveSig : archiveSigs) {
                    if (installedSig.equals(archiveSig)) {
                        return true;
                    }
                }
            }
            Log.w(TAG, "APK signing certificate does not match installed package: " + archiveInfo.packageName);
            return false;
        } catch (Exception e) {
            Log.w(TAG, "APK signature verification error", e);
            return false;
        }
    }
    
    /**
     * Check if app is device owner
     */
    private boolean isDeviceOwner() {
        return devicePolicyManager != null && 
               devicePolicyManager.isDeviceOwnerApp(context.getPackageName());
    }
    
    /**
     * Get current app version info
     */
    public String getCurrentVersionInfo() {
        try {
            PackageManager pm = context.getPackageManager();
            android.content.pm.PackageInfo packageInfo = pm.getPackageInfo(context.getPackageName(), 0);
            return "v" + packageInfo.versionName + " (" + packageInfo.versionCode + ")";
        } catch (PackageManager.NameNotFoundException e) {
            Log.w(TAG, "Could not get version info", e);
            return "Unknown";
        }
    }
    
    /**
     * Check if device supports silent installation
     */
    public boolean isSilentInstallSupported() {
        return isDeviceOwner() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP;
    }
    
    /**
     * Get installation capabilities description
     */
    public String getInstallationCapabilities() {
        if (!isDeviceOwner()) {
            return "Device owner required for silent installation";
        }
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return "Full silent installation supported (API 31+)";
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            return "Limited silent installation supported (API 21+)";
        } else {
            return "Silent installation not supported";
        }
    }
    
    /**
     * Static helper to create update manager instance
     */
    public static SilentUpdateManager getInstance(Context context) {
        return new SilentUpdateManager(context);
    }
}