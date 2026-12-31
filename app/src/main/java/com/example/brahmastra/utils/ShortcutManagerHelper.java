package com.example.brahmastra.utils;

import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Process;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.brahmastra.AppConfig;
import com.example.brahmastra.models.AppInfo;

import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Helper for querying, launching, and pinning Android App Shortcuts (dynamic, manifest, pinned)
 * via {@link LauncherApps}.
 *
 * Pinned shortcuts are represented as canonical home-page tokens:
 * {@code shortcut:<packageName>/<shortcutId>} so they integrate seamlessly with
 * {@link HomePagesLayoutHelper}, drag-and-drop, and multi-page persistence.
 */
public final class ShortcutManagerHelper {

    private static final String TAG = "ShortcutManagerHelper";
    public static final String SHORTCUT_PREFIX = "shortcut:";
    private static final String SHORTCUT_SEP = "/";

    private ShortcutManagerHelper() {
    }

    public static boolean isShortcutKey(@Nullable String key) {
        return key != null && key.startsWith(SHORTCUT_PREFIX) && key.indexOf(SHORTCUT_SEP, SHORTCUT_PREFIX.length()) > SHORTCUT_PREFIX.length();
    }

    @NonNull
    public static String makeShortcutKey(@NonNull String packageName, @NonNull String shortcutId) {
        return SHORTCUT_PREFIX + packageName.trim() + SHORTCUT_SEP + shortcutId.trim();
    }

    @Nullable
    public static String parsePackageName(@Nullable String key) {
        if (!isShortcutKey(key)) {
            return null;
        }
        String rest = key.substring(SHORTCUT_PREFIX.length());
        int sep = rest.indexOf(SHORTCUT_SEP);
        if (sep <= 0) {
            return null;
        }
        String pkg = rest.substring(0, sep).trim();
        return pkg.isEmpty() ? null : pkg;
    }

    @Nullable
    public static String parseShortcutId(@Nullable String key) {
        if (!isShortcutKey(key)) {
            return null;
        }
        String rest = key.substring(SHORTCUT_PREFIX.length());
        int sep = rest.indexOf(SHORTCUT_SEP);
        if (sep <= 0 || sep >= rest.length() - 1) {
            return null;
        }
        String id = rest.substring(sep + 1).trim();
        return id.isEmpty() ? null : id;
    }

    /**
     * Returns the underlying real package name for a regular app or a {@code shortcut:...} token.
     */
    @Nullable
    public static String unwrapPackageName(@Nullable String token) {
        if (token == null) {
            return null;
        }
        return isShortcutKey(token) ? parsePackageName(token) : token;
    }

    @NonNull
    public static List<ShortcutInfo> getAppShortcuts(
            @NonNull Context context,
            @NonNull String packageName,
            int maxCount) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) {
            return Collections.emptyList();
        }
        try {
            LauncherApps launcherApps = (LauncherApps) context.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            if (launcherApps == null || !launcherApps.hasShortcutHostPermission()) {
                return Collections.emptyList();
            }
            LauncherApps.ShortcutQuery query = new LauncherApps.ShortcutQuery();
            query.setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
                            | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                            | LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
            query.setPackage(packageName);
            List<ShortcutInfo> shortcuts = launcherApps.getShortcuts(query, Process.myUserHandle());
            if (shortcuts == null || shortcuts.isEmpty()) {
                return Collections.emptyList();
            }
            if (maxCount > 0 && shortcuts.size() > maxCount) {
                return shortcuts.subList(0, maxCount);
            }
            return shortcuts;
        } catch (RuntimeException e) {
            Log.w(TAG, "Unable to query shortcuts for " + packageName, e);
            return Collections.emptyList();
        }
    }

    /**
     * Finds a specific {@link ShortcutInfo} for the given package and shortcut ID.
     */
    @Nullable
    public static ShortcutInfo findShortcut(
            @NonNull Context context,
            @NonNull String packageName,
            @NonNull String shortcutId) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) {
            return null;
        }
        try {
            LauncherApps launcherApps = (LauncherApps) context.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            if (launcherApps == null || !launcherApps.hasShortcutHostPermission()) {
                return null;
            }
            LauncherApps.ShortcutQuery query = new LauncherApps.ShortcutQuery();
            query.setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
                            | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                            | LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED);
            query.setPackage(packageName);
            query.setShortcutIds(Collections.singletonList(shortcutId));
            List<ShortcutInfo> shortcuts = launcherApps.getShortcuts(query, Process.myUserHandle());
            return (shortcuts != null && !shortcuts.isEmpty()) ? shortcuts.get(0) : null;
        } catch (RuntimeException e) {
            Log.w(TAG, "Unable to find shortcut " + packageName + "/" + shortcutId, e);
            return null;
        }
    }

    /**
     * Launches a pinned or dynamic shortcut safely (enforcing kiosk allowlist on the owning app).
     */
    public static boolean launchShortcutKey(@NonNull Context context, @NonNull String shortcutKey) {
        String pkg = parsePackageName(shortcutKey);
        String id = parseShortcutId(shortcutKey);
        if (pkg == null || id == null) {
            return false;
        }
        return launchShortcut(context, pkg, id);
    }

    public static boolean launchShortcut(
            @NonNull Context context,
            @NonNull String packageName,
            @NonNull String shortcutId) {
        if (!AppConfig.isAppAllowed(context, packageName)) {
            return false;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) {
            return false;
        }
        try {
            LauncherApps launcherApps = (LauncherApps) context.getSystemService(Context.LAUNCHER_APPS_SERVICE);
            if (launcherApps == null || !launcherApps.hasShortcutHostPermission()) {
                return false;
            }
            launcherApps.startShortcut(packageName, shortcutId, null, null, Process.myUserHandle());
            return true;
        } catch (SecurityException | IllegalStateException e) {
            Log.w(TAG, "Failed to launch shortcut " + packageName + "/" + shortcutId, e);
            return false;
        }
    }

    /**
     * Resolves a {@code shortcut:<pkg>/<id>} token into an {@link AppInfo} ready for home-grid rendering.
     */
    @Nullable
    public static AppInfo loadPinnedShortcutAppInfo(@NonNull Context context, @NonNull String shortcutKey) {
        String pkg = parsePackageName(shortcutKey);
        String id = parseShortcutId(shortcutKey);
        if (pkg == null || id == null || !AppConfig.isAppAllowed(context, pkg)) {
            return null;
        }
        ShortcutInfo info = findShortcut(context, pkg, id);
        if (info == null) {
            return null;
        }
        CharSequence labelCs = !TextUtils.isEmpty(info.getShortLabel())
                ? info.getShortLabel()
                : info.getLongLabel();
        String label = !TextUtils.isEmpty(labelCs) ? labelCs.toString() : id;

        Drawable icon = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            try {
                LauncherApps launcherApps = (LauncherApps) context.getSystemService(Context.LAUNCHER_APPS_SERVICE);
                if (launcherApps != null) {
                    int dpi = context.getResources().getDisplayMetrics().densityDpi;
                    icon = launcherApps.getShortcutIconDrawable(info, dpi);
                }
            } catch (RuntimeException ignored) {
            }
        }
        if (icon == null) {
            icon = IconCache.getOrLoad(context.getPackageManager(), pkg);
        } else {
            IconCache.put(shortcutKey, icon);
        }
        return new AppInfo(shortcutKey, label, icon);
    }

    /**
     * Pins a shortcut directly to the specified home page and persists the updated layout.
     */
    public static boolean pinShortcutToHome(
            @NonNull Context context,
            @NonNull String packageName,
            @NonNull String shortcutId,
            int targetPage,
            int maxPages,
            @NonNull Set<Integer> pagesWithWidgets) {
        if (!AppConfig.isAppAllowed(context, packageName)) {
            return false;
        }
        String key = makeShortcutKey(packageName, shortcutId);
        LauncherPreferences prefs = LauncherPreferences.getInstance(context);
        List<List<String>> layout = prefs.getHomePagesLayout();
        List<List<String>> updated = HomePagesLayoutHelper.moveAppToPage(
                layout, key, targetPage, maxPages, pagesWithWidgets);
        prefs.setHomePagesLayout(updated);
        return true;
    }

    /**
     * Removes a pinned shortcut from the home screen layout and invalidates its cached icon.
     */
    public static void unpinShortcutFromHome(
            @NonNull Context context,
            @NonNull String shortcutKey,
            @NonNull Set<Integer> pagesWithWidgets) {
        IconCache.invalidate(shortcutKey);
        LauncherPreferences prefs = LauncherPreferences.getInstance(context);
        List<List<String>> updated = HomePagesLayoutHelper.removeApp(
                prefs.getHomePagesLayout(), shortcutKey, pagesWithWidgets);
        prefs.setHomePagesLayout(updated);
    }
}
