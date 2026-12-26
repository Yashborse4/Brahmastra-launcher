package com.example.brahmastra.managers;

import android.app.ActivityManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.receivers.BrahmastraDeviceAdminReceiver;
import com.example.brahmastra.utils.SecurityAuditLogger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Strict whitelist-only app enforcement and background-process cleanup helper.
 *
 * <p><b>OS platform limits (Android 10–15 / API 29–35):</b>
 * <ul>
 *   <li><b>Device Owner:</b> {@code LockTask} (with Recents disabled) combined with
 *       {@link DevicePolicyManager#setPackagesSuspended} provides true OS-level prevention.</li>
 *   <li><b>Non-Device Owner:</b> Third-party apps cannot invoke {@code forceStopPackage()} or
 *       {@code removeTask()} on other apps' Recents cards. Instant {@code AccessibilityService}
 *       BACK + home redirect combined with {@link ActivityManager#killBackgroundProcesses}
 *       provides best-effort defense-in-depth (may not stop foreground services of offending apps).</li>
 * </ul>
 */
public final class KioskAppEnforcer {

    private static final String TAG = "KioskAppEnforcer";
    public static final long ENFORCE_COOLDOWN_MS = 500L;

    private static final ConcurrentHashMap<String, Long> LAST_ENFORCE_MS = new ConcurrentHashMap<>();

    private KioskAppEnforcer() {
    }

    /**
     * Atomically checks and updates the per-package enforcement cooldown ({@link #ENFORCE_COOLDOWN_MS}).
     * Returns {@code true} if enforcement should fire now, {@code false} if still cooling down.
     */
    public static boolean shouldEnforceNow(@Nullable String packageName) {
        if (packageName == null || packageName.trim().isEmpty()) {
            return false;
        }
        long now = System.currentTimeMillis();
        while (true) {
            Long prev = LAST_ENFORCE_MS.get(packageName);
            if (prev != null && (now - prev) < ENFORCE_COOLDOWN_MS) {
                return false;
            }
            if (prev == null) {
                if (LAST_ENFORCE_MS.putIfAbsent(packageName, now) == null) {
                    return true;
                }
            } else {
                if (LAST_ENFORCE_MS.replace(packageName, prev, now)) {
                    return true;
                }
            }
        }
    }

    /**
     * Clears cooldown tracking (for unit tests or teardown).
     */
    public static void clearCooldowns() {
        LAST_ENFORCE_MS.clear();
    }

    /**
     * Audits and kills a disallowed foreground package if permitted by the per-package cooldown.
     *
     * @return {@code true} if enforcement fired (caller should perform BACK/home redirect),
     *         {@code false} if skipped (allowed, invalid, or still within cooldown).
     */
    public static boolean enforceDisallowedForeground(@Nullable Context context, @Nullable String packageName) {
        if (context == null || packageName == null || packageName.trim().isEmpty()) {
            return false;
        }
        if (AppConfig.isAppAllowed(context, packageName)) {
            return false;
        }
        if (!shouldEnforceNow(packageName)) {
            return false;
        }
        SecurityAuditLogger.log(context, "APP_BLOCKED", "Blocked disallowed app: " + packageName);
        killDisallowedApp(context, packageName);
        return true;
    }

    /**
     * Best-effort background process kill for a single disallowed package.
     * Double-guards against killing self, essential system packages, or allowed apps.
     */
    public static void killDisallowedApp(@Nullable Context context, @Nullable String packageName) {
        if (context == null || packageName == null || packageName.trim().isEmpty()) {
            return;
        }
        if (AppConfig.isAppAllowed(context, packageName)) {
            return;
        }
        try {
            ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                am.killBackgroundProcesses(packageName);
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed killing background process for " + packageName + ": " + e.getMessage());
        }
    }

    /**
     * Iterates installed launchable apps and calls {@link #killDisallowedApp} on every package
     * not permitted by {@link AppConfig#isAppAllowed}.
     *
     * <p><b>Must be called on a background thread.</b></p>
     *
     * @return number of disallowed launchable packages targeted.
     */
    public static int killAllDisallowedBackgroundApps(@Nullable Context context) {
        if (context == null) {
            return 0;
        }
        Set<String> launchable = getInstalledLaunchablePackages(context);
        int killed = 0;
        for (String pkg : launchable) {
            if (!AppConfig.isAppAllowed(context, pkg)) {
                killDisallowedApp(context, pkg);
                killed++;
            }
        }
        Log.i(TAG, "Background cleanup targeted " + killed + " disallowed launchable app(s)");
        return killed;
    }

    /**
     * Synchronizes Device Owner package suspension and LockTask allowlist with the active whitelist.
     * Safe no-op for package suspension on non-Device-Owner devices.
     * Always exempts self, essential system packages (IME, SystemUI, phone/emergency, etc.),
     * and Settings packages (which stay controlled by the admin Settings unlock gate).
     */
    public static void syncDeviceOwnerSuspension(@Nullable Context context) {
        if (context == null) {
            return;
        }
        BrahmastraDeviceAdminReceiver.syncLockTaskPackages(context);

        DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
            return;
        }
        ComponentName admin = BrahmastraDeviceAdminReceiver.getAdminComponent(context);
        String selfPkg = context.getPackageName();
        boolean showAll = AppConfig.isShowAllAppsEnabled(context);

        Set<String> launchable = getInstalledLaunchablePackages(context);
        List<String> toSuspend = new ArrayList<>();
        List<String> toUnsuspend = new ArrayList<>();

        for (String pkg : launchable) {
            if (pkg.equals(selfPkg)
                    || AppConfig.isEssentialSystemPackage(context, pkg)
                    || AppConfig.isSettingsPackage(pkg)) {
                toUnsuspend.add(pkg);
                continue;
            }
            if (showAll || AppConfig.isAppAllowed(context, pkg)) {
                toUnsuspend.add(pkg);
            } else {
                toSuspend.add(pkg);
            }
        }

        if (!toUnsuspend.isEmpty()) {
            try {
                dpm.setPackagesSuspended(admin, toUnsuspend.toArray(new String[0]), false);
            } catch (Exception e) {
                Log.w(TAG, "Failed unsuspending allowed packages: " + e.getMessage());
            }
        }
        if (!toSuspend.isEmpty()) {
            try {
                dpm.setPackagesSuspended(admin, toSuspend.toArray(new String[0]), true);
            } catch (Exception e) {
                Log.w(TAG, "Failed suspending disallowed packages: " + e.getMessage());
            }
        }
        Log.i(TAG, "Device Owner suspension synced (suspended=" + toSuspend.size()
                + ", unsuspended=" + toUnsuspend.size() + ")");
    }

    /**
     * Unsuspends all installed launchable packages on authenticated Admin exit from kiosk mode.
     */
    public static void unsuspendAllLaunchableApps(@Nullable Context context) {
        if (context == null) {
            return;
        }
        DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        if (dpm == null || !dpm.isDeviceOwnerApp(context.getPackageName())) {
            return;
        }
        ComponentName admin = BrahmastraDeviceAdminReceiver.getAdminComponent(context);
        Set<String> launchable = getInstalledLaunchablePackages(context);
        if (launchable.isEmpty()) {
            return;
        }
        try {
            dpm.setPackagesSuspended(admin, launchable.toArray(new String[0]), false);
            Log.i(TAG, "Unsuspended " + launchable.size() + " launchable app(s)");
        } catch (Exception e) {
            Log.w(TAG, "Failed unsuspending all launchable packages: " + e.getMessage());
        }
    }

    @NonNull
    private static Set<String> getInstalledLaunchablePackages(@NonNull Context context) {
        PackageManager pm = context.getPackageManager();
        if (pm == null) {
            return Collections.emptySet();
        }
        Set<String> pkgs = new LinkedHashSet<>();
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> resolved = pm.queryIntentActivities(intent, 0);
            if (resolved != null) {
                for (ResolveInfo ri : resolved) {
                    if (ri != null && ri.activityInfo != null && ri.activityInfo.packageName != null) {
                        pkgs.add(ri.activityInfo.packageName);
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed querying launchable apps: " + e.getMessage());
        }
        return pkgs;
    }
}
