package com.example.brahmastra.utils;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Debug;
import android.util.Log;

import java.io.File;

/**
 * Runtime integrity and tamper detection utility.
 * Detects root binaries, Magisk/root-management packages, test-keys builds,
 * and active debuggers.
 */
public final class SecurityIntegrityChecker {

    private static final String TAG = "SecurityIntegrity";

    private static final String[] SU_PATHS = {
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/system/sd/xbin/su",
            "/system/bin/failsafe/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/data/local/su",
            "/su/bin/su"
    };

    private static final String[] ROOT_PACKAGES = {
            "com.topjohnwu.magisk",
            "eu.chainfire.supersu",
            "com.koushikdutta.superuser",
            "com.noshufou.android.su",
            "com.thirdparty.superuser"
    };

    private SecurityIntegrityChecker() {
    }

    public static boolean isDeviceCompromised(Context context) {
        if (hasSuBinary()) {
            Log.w(TAG, "Root su binary detected");
            return true;
        }
        if (hasRootManagementApp(context)) {
            Log.w(TAG, "Root management package detected");
            return true;
        }
        if (Debug.isDebuggerConnected() || Debug.waitingForDebugger()) {
            Log.w(TAG, "Debugger attached");
            return true;
        }
        return false;
    }

    public static boolean isTestKeysBuild() {
        String tags = Build.TAGS;
        return tags != null && tags.contains("test-keys");
    }

    private static boolean hasSuBinary() {
        for (String path : SU_PATHS) {
            if (new File(path).exists()) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasRootManagementApp(Context context) {
        if (context == null) {
            return false;
        }
        PackageManager pm = context.getPackageManager();
        for (String pkg : ROOT_PACKAGES) {
            try {
                pm.getPackageInfo(pkg, 0);
                return true;
            } catch (PackageManager.NameNotFoundException ignored) {
                // Not installed
            }
        }
        return false;
    }
}
